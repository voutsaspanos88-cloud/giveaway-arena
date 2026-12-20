package com.giveawayarena.game;

import com.giveawayarena.scenario.Scenario;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** Holds the entrant list and drives a round: countdown -> running -> ending. */
public final class GiveawayManager {
    public enum Phase { IDLE, COUNTDOWN, RUNNING, ENDING }
    public enum JoinResult { ADDED, UPDATED, NAME_TAKEN, INVALID_NAME, CLOSED }

    /** source is "minecraft", "admin" or "twitch:<login>". */
    public record Entrant(String mcName, String source) {}

    private static final Pattern MC_NAME = Pattern.compile("^[A-Za-z0-9_]{3,16}$");
    private static final int COUNTDOWN_TICKS = 100; // 5 s
    private static final int ENDING_TICKS = 200;    // 10 s to celebrate

    private static String prize = "Mystery prize";
    private static boolean entriesOpen = false;
    /** key = lower-case Minecraft name. */
    private static final Map<String, Entrant> entrants = new LinkedHashMap<>();
    /** twitch login -> lower-case Minecraft name (one entry per viewer). */
    private static final Map<String, String> twitchEntries = new HashMap<>();

    private static Phase phase = Phase.IDLE;
    private static Scenario scenario;
    private static GameContext game;
    private static ServerLevel level;
    private static BlockPos origin;
    private static int timer;

    private GiveawayManager() {}

    // ---- settings ----
    public static String prize() { return prize; }
    public static void setPrize(String p) { prize = p; }
    public static Phase phase() { return phase; }
    public static boolean entriesOpen() { return entriesOpen; }
    public static void setEntriesOpen(boolean open) { entriesOpen = open; }

    // ---- entrants ----
    public static List<Entrant> entrants() { return new ArrayList<>(entrants.values()); }
    public static int entrantCount() { return entrants.size(); }
    public static boolean isValidName(String name) { return MC_NAME.matcher(name).matches(); }

    /** In-game /giveaway join. Respects open/closed. */
    public static JoinResult joinMinecraft(String name) {
        if (!entriesOpen || phase != Phase.IDLE) return JoinResult.CLOSED;
        return put(name, "minecraft");
    }

    /** Admin add: works any time the round is idle, even when entries are closed. */
    public static JoinResult addByAdmin(String name) {
        if (phase != Phase.IDLE) return JoinResult.CLOSED;
        return put(name, "admin");
    }

    private static JoinResult put(String name, String source) {
        if (!isValidName(name)) return JoinResult.INVALID_NAME;
        String key = name.toLowerCase(Locale.ROOT);
        if (entrants.containsKey(key)) return JoinResult.NAME_TAKEN;
        entrants.put(key, new Entrant(name, source));
        return JoinResult.ADDED;
    }

    /** Twitch !join <mcname>. One entry per viewer; joining again changes their name. */
    public static JoinResult joinFromTwitch(String twitchLogin, String name) {
        if (!entriesOpen || phase != Phase.IDLE) return JoinResult.CLOSED;
        if (!isValidName(name)) return JoinResult.INVALID_NAME;

        String login = twitchLogin.toLowerCase(Locale.ROOT);
        String source = "twitch:" + login;
        String key = name.toLowerCase(Locale.ROOT);

        Entrant existing = entrants.get(key);
        if (existing != null && !existing.source().equals(source)) return JoinResult.NAME_TAKEN;

        String previous = twitchEntries.get(login);
        boolean changed = previous != null && !previous.equals(key);
        if (changed) entrants.remove(previous);

        entrants.put(key, new Entrant(name, source));
        twitchEntries.put(login, key);
        return changed ? JoinResult.UPDATED : JoinResult.ADDED;
    }

    public static boolean leaveTwitch(String twitchLogin) {
        String key = twitchEntries.remove(twitchLogin.toLowerCase(Locale.ROOT));
        return key != null && entrants.remove(key) != null;
    }

    public static boolean leave(String name) {
        Entrant e = entrants.remove(name.toLowerCase(Locale.ROOT));
        if (e == null) return false;
        if (e.source().startsWith("twitch:")) twitchEntries.remove(e.source().substring(7));
        return true;
    }

    public static void clearEntrants() {
        entrants.clear();
        twitchEntries.clear();
    }

    public static List<ServerPlayer> onlineEntrants(MinecraftServer server) {
        List<ServerPlayer> out = new ArrayList<>();
        for (String key : entrants.keySet()) {
            ServerPlayer p = server.getPlayerList().getPlayerByName(key);
            if (p != null) out.add(p);
        }
        return out;
    }

    public static boolean isOnline(MinecraftServer server, String name) {
        return server.getPlayerList().getPlayerByName(name.toLowerCase(Locale.ROOT)) != null;
    }

    // ---- round control ----

    /** Returns an error message, or null on success. */
    public static String start(MinecraftServer server, ServerLevel lvl, BlockPos pos, Scenario s) {
        if (phase != Phase.IDLE) return "A round is already running. Use /giveaway stop first.";
        if (onlineEntrants(server).isEmpty()) {
            return "None of the entrants are online on this server (" + entrants.size() + " entered).";
        }

        scenario = s;
        level = lvl;
        origin = pos;
        timer = COUNTDOWN_TICKS;
        phase = Phase.COUNTDOWN;
        entriesOpen = false;

        Msg.broadcast(server, Msg.gold("=== GIVEAWAY: " + s.displayName() + " ==="));
        Msg.broadcast(server, Msg.gray(s.description()));
        Msg.broadcast(server, Msg.gold("Prize: " + prize));

        List<String> missing = new ArrayList<>();
        for (Entrant e : entrants.values()) {
            if (!isOnline(server, e.mcName())) missing.add(e.mcName());
        }
        if (!missing.isEmpty()) {
            String shown = String.join(", ", missing.subList(0, Math.min(missing.size(), 15)));
            Msg.broadcast(server, Msg.gray("Not online, skipped (" + missing.size() + "): " + shown
                    + (missing.size() > 15 ? ", ..." : "")));
        }
        return null;
    }

    public static void stop(MinecraftServer server) {
        if (phase == Phase.IDLE) return;
        if (phase == Phase.RUNNING || phase == Phase.ENDING) endRound(server);
        else reset();
        Msg.broadcast(server, Msg.red("The giveaway round was stopped."));
    }

    public static void tick(MinecraftServer server) {
        switch (phase) {
            case IDLE -> { }
            case COUNTDOWN -> {
                if (timer > 0 && timer % 20 == 0) {
                    Msg.broadcast(server, Msg.gold("Starting in " + (timer / 20) + "..."));
                }
                if (--timer <= 0) begin(server);
            }
            case RUNNING -> {
                scenario.tick(game);
                game.advance();
                if (game.tickCount() % 10 == 0) hud(server);
                if (game.isFinished()) finish(server);
            }
            case ENDING -> {
                if (--timer <= 0) endRound(server);
            }
        }
    }

    private static void begin(MinecraftServer server) {
        List<UUID> ids = new ArrayList<>();
        for (ServerPlayer p : onlineEntrants(server)) ids.add(p.getUUID());
        if (ids.isEmpty()) {
            Msg.broadcast(server, Msg.red("Everyone left - round cancelled."));
            reset();
            return;
        }
        game = new GameContext(server, level, origin, ids);
        scenario.start(game);
        phase = Phase.RUNNING;
        Msg.broadcast(server, Msg.green("GO!"));
    }

    private static void finish(MinecraftServer server) {
        phase = Phase.ENDING;
        timer = ENDING_TICKS;
        String winner = game.winnerName();
        if (winner == null) {
            Msg.broadcast(server, Msg.red("No winner this time."));
            return;
        }
        Msg.broadcast(server, Msg.gold("*** WINNER: " + winner + " ***"));
        Msg.broadcast(server, Msg.gold("Prize: " + prize));
        Entrant e = entrants.get(winner.toLowerCase(Locale.ROOT));
        if (e != null && e.source().startsWith("twitch:")) {
            Msg.broadcast(server, Msg.gold("Twitch: " + e.source().substring(7)));
        }
    }

    private static void hud(MinecraftServer server) {
        long seconds = game.tickCount() / 20;
        Component bar = Component.literal(
                "Remaining " + game.aliveCount() + "/" + game.startCount()
                        + "   " + String.format("%02d:%02d", seconds / 60, seconds % 60));
        for (UUID id : game.players()) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) p.displayClientMessage(bar, true);
        }
    }

    private static void endRound(MinecraftServer server) {
        if (game != null) {
            scenario.cleanup(game);
            for (UUID id : game.players()) {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p == null) continue;
                p.setGameMode(GameType.SURVIVAL); // note: restores to survival, not the previous mode
                p.teleportTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5);
            }
        }
        reset();
    }

    private static void reset() {
        phase = Phase.IDLE;
        scenario = null;
        game = null;
        level = null;
        origin = null;
        timer = 0;
    }
}
