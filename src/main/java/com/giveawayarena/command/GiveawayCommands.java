package com.giveawayarena.command;

import com.giveawayarena.game.GiveawayManager;
import com.giveawayarena.game.GiveawayManager.Entrant;
import com.giveawayarena.game.GiveawayManager.JoinResult;
import com.giveawayarena.game.Msg;
import com.giveawayarena.scenario.Scenario;
import com.giveawayarena.scenario.ScenarioRegistry;
import com.giveawayarena.twitch.TwitchService;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

public final class GiveawayCommands {
    private GiveawayCommands() {}

    /** Admin-only literal. NOTE: the permission API changed in recent versions - see README. */
    private static LiteralArgumentBuilder<CommandSourceStack> admin(String name) {
        return Commands.literal(name).requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("giveaway")
                // --- everyone ---
                .then(Commands.literal("join").executes(c -> join(c.getSource())))
                .then(Commands.literal("leave").executes(c -> leave(c.getSource())))
                .then(Commands.literal("list").executes(c -> list(c.getSource())))
                .then(Commands.literal("scenarios").executes(c -> scenarios(c.getSource())))
                // --- admins ---
                .then(admin("prize")
                        .then(Commands.argument("text", StringArgumentType.greedyString())
                                .executes(c -> prize(c.getSource(), StringArgumentType.getString(c, "text")))))
                .then(admin("open").executes(c -> setOpen(c.getSource(), true)))
                .then(admin("close").executes(c -> setOpen(c.getSource(), false)))
                .then(admin("add")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(c -> add(c.getSource(), StringArgumentType.getString(c, "name")))))
                .then(admin("remove")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(c -> remove(c.getSource(), StringArgumentType.getString(c, "name")))))
                .then(admin("clear").executes(c -> clear(c.getSource())))
                .then(admin("start")
                        .executes(c -> start(c, "glass_bridge"))
                        .then(Commands.argument("scenario", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(ScenarioRegistry.ids(), b))
                                .executes(c -> start(c, StringArgumentType.getString(c, "scenario")))))
                .then(admin("stop").executes(c -> stop(c.getSource())))
                .then(admin("twitch")
                        .then(Commands.literal("connect")
                                .executes(c -> twitchConnect(c.getSource(), null))
                                .then(Commands.argument("channel", StringArgumentType.word())
                                        .executes(c -> twitchConnect(c.getSource(),
                                                StringArgumentType.getString(c, "channel")))))
                        .then(Commands.literal("disconnect").executes(c -> twitchDisconnect(c.getSource())))
                        .then(Commands.literal("status").executes(c -> twitchStatus(c.getSource())))));
    }

    // ---- everyone ----

    private static int join(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        JoinResult r = GiveawayManager.joinMinecraft(p.getName().getString());
        src.sendSuccess(() -> switch (r) {
            case ADDED, UPDATED -> Msg.green("You joined the giveaway!");
            case NAME_TAKEN -> Msg.gray("You already joined.");
            case CLOSED -> Msg.red("Entries are closed right now.");
            case INVALID_NAME -> Msg.red("Invalid name.");
        }, false);
        return 1;
    }

    private static int leave(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        boolean removed = GiveawayManager.leave(p.getName().getString());
        src.sendSuccess(() -> removed ? Msg.gray("You left the giveaway.") : Msg.gray("You weren't in it."), false);
        return 1;
    }

    private static int list(CommandSourceStack src) {
        List<Entrant> all = GiveawayManager.entrants();
        StringBuilder names = new StringBuilder();
        int shown = 0;
        for (Entrant e : all) {
            if (shown++ >= 30) { names.append(", ..."); break; }
            if (names.length() > 0) names.append(", ");
            names.append(e.mcName());
            if (!GiveawayManager.isOnline(src.getServer(), e.mcName())) names.append(" (offline)");
        }
        String body = all.isEmpty() ? "nobody yet" : names.toString();
        src.sendSuccess(() -> Msg.gold("Prize: " + GiveawayManager.prize()
                + "  |  Entries " + (GiveawayManager.entriesOpen() ? "OPEN" : "closed")
                + "  |  " + all.size() + " entered: " + body), false);
        return 1;
    }

    private static int scenarios(CommandSourceStack src) {
        src.sendSuccess(() -> Msg.gold("Scenarios: " + String.join(", ", ScenarioRegistry.ids())), false);
        return 1;
    }

    // ---- admins ----

    private static int prize(CommandSourceStack src, String text) {
        GiveawayManager.setPrize(text);
        src.sendSuccess(() -> Msg.green("Prize set to: " + text), true);
        return 1;
    }

    private static int setOpen(CommandSourceStack src, boolean open) {
        GiveawayManager.setEntriesOpen(open);
        src.sendSuccess(() -> open ? Msg.green("Entries are now OPEN (Twitch !join <mcname> and /giveaway join).")
                                   : Msg.gray("Entries are now closed."), true);
        return 1;
    }

    private static int add(CommandSourceStack src, String name) {
        JoinResult r = GiveawayManager.addByAdmin(name);
        switch (r) {
            case ADDED, UPDATED -> src.sendSuccess(() -> Msg.green("Added " + name + "."), true);
            case NAME_TAKEN -> src.sendFailure(Msg.gray(name + " is already entered."));
            case INVALID_NAME -> src.sendFailure(Msg.red(name + " is not a valid Minecraft name."));
            case CLOSED -> src.sendFailure(Msg.red("A round is running."));
        }
        return r == JoinResult.ADDED ? 1 : 0;
    }

    private static int remove(CommandSourceStack src, String name) {
        boolean ok = GiveawayManager.leave(name);
        if (ok) src.sendSuccess(() -> Msg.green("Removed " + name + "."), true);
        else src.sendFailure(Msg.gray(name + " wasn't entered."));
        return ok ? 1 : 0;
    }

    private static int clear(CommandSourceStack src) {
        GiveawayManager.clearEntrants();
        src.sendSuccess(() -> Msg.green("Entrant list cleared."), true);
        return 1;
    }

    private static int start(CommandContext<CommandSourceStack> c, String id) {
        CommandSourceStack src = c.getSource();
        Scenario s = ScenarioRegistry.create(id);
        if (s == null) {
            src.sendFailure(Msg.red("Unknown scenario '" + id + "'. Try /giveaway scenarios"));
            return 0;
        }
        String err = GiveawayManager.start(src.getServer(), src.getLevel(), BlockPos.containing(src.getPosition()), s);
        if (err != null) {
            src.sendFailure(Msg.red(err));
            return 0;
        }
        return 1;
    }

    private static int stop(CommandSourceStack src) {
        GiveawayManager.stop(src.getServer());
        return 1;
    }

    private static int twitchConnect(CommandSourceStack src, String channel) {
        String err = TwitchService.connect(src.getServer(), channel);
        if (err != null) {
            src.sendFailure(Msg.red(err));
            return 0;
        }
        src.sendSuccess(() -> Msg.green("Connecting to Twitch channel #" + TwitchService.channel() + "..."), true);
        return 1;
    }

    private static int twitchDisconnect(CommandSourceStack src) {
        TwitchService.disconnect();
        src.sendSuccess(() -> Msg.gray("Disconnected from Twitch."), true);
        return 1;
    }

    private static int twitchStatus(CommandSourceStack src) {
        src.sendSuccess(() -> TwitchService.isConnected()
                ? Msg.green("Twitch: connected to #" + TwitchService.channel())
                : Msg.gray("Twitch: not connected"), false);
        return 1;
    }
}
