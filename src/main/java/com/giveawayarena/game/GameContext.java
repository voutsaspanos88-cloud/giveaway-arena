package com.giveawayarena.game;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Per-round state shared between the manager and the active scenario. */
public final class GameContext {
    private final MinecraftServer server;
    private final ServerLevel level;
    private final BlockPos origin;
    private final List<UUID> players;
    private final Set<UUID> alive = new LinkedHashSet<>();
    private final int startCount;

    private long tick;
    private boolean finished;
    private String winnerName;
    private UUID lastEliminated;
    private String lastEliminatedName;
    private Vec3 spectatorSpot;

    public GameContext(MinecraftServer server, ServerLevel level, BlockPos origin, List<UUID> players) {
        this.server = server;
        this.level = level;
        this.origin = origin;
        this.players = List.copyOf(players);
        this.alive.addAll(players);
        this.startCount = players.size();
    }

    public MinecraftServer server() { return server; }
    public ServerLevel level() { return level; }
    public BlockPos origin() { return origin; }
    public List<UUID> players() { return players; }
    public long tickCount() { return tick; }
    public int aliveCount() { return alive.size(); }
    public int startCount() { return startCount; }
    public boolean isFinished() { return finished; }
    public String winnerName() { return winnerName; }

    public void setSpectatorSpot(Vec3 spot) { this.spectatorSpot = spot; }

    public List<ServerPlayer> aliveOnline() {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID id : alive) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) out.add(p);
        }
        return out;
    }

    public void eliminate(ServerPlayer p, String reason) {
        if (finished || !alive.remove(p.getUUID())) return;
        String name = p.getName().getString();
        lastEliminated = p.getUUID();
        lastEliminatedName = name;

        p.setGameMode(GameType.SPECTATOR);
        if (spectatorSpot != null) {
            p.teleportTo(spectatorSpot.x, spectatorSpot.y, spectatorSpot.z);
        }
        Msg.broadcast(server, Msg.red(name + " " + reason + "  (" + alive.size() + " left)"));
    }

    public void win(ServerPlayer p) {
        if (finished) return;
        finished = true;
        winnerName = p.getName().getString();
    }

    /** Called by the manager once per tick, after the scenario's own tick. */
    void advance() {
        tick++;
        if (finished) return;

        alive.removeIf(id -> server.getPlayerList().getPlayer(id) == null);

        if (startCount >= 2 && alive.size() == 1) {
            List<ServerPlayer> last = aliveOnline();
            if (!last.isEmpty()) {
                win(last.get(0));
                return;
            }
        }
        if (alive.isEmpty()) {
            finished = true;
            winnerName = lastEliminatedName; // last one standing (may be null)
        }
    }
}
