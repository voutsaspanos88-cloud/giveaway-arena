package com.giveawayarena.scenario;

import com.giveawayarena.game.GameContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Cross a bridge of glass pairs. In each pair one pane is safe, the other shatters.
 * First to reach the gold line wins; if everyone falls, the last to fall wins.
 */
public final class GlassBridgeScenario implements Scenario {
    private static final int PAIRS = 7;
    private static final int FIRST_ROW_OFFSET = 6;   // blocks from origin to first pair
    private static final int ROW_SPACING = 3;        // pane is 2 deep + 1 gap
    private static final int HEIGHT_ABOVE_ORIGIN = 8;
    private static final int BREAK_DELAY_TICKS = 6;

    /** A fake pane: 4 blocks that vanish shortly after someone steps on it. */
    private static final class Pane {
        final List<BlockPos> blocks = new ArrayList<>();
    }

    private final Map<Long, Pane> fakeByBlock = new HashMap<>();
    private final Map<Pane, Integer> breaking = new HashMap<>();
    private final List<BlockPos> built = new ArrayList<>();
    private int baseY;
    private int finishZ;

    @Override public String id() { return "glass_bridge"; }
    @Override public String displayName() { return "Glass Bridge"; }
    @Override public String description() { return "Find the safe pane in each pair. Reach the gold line first!"; }

    @Override
    public void start(GameContext ctx) {
        ServerLevel level = ctx.level();
        BlockPos o = ctx.origin();
        baseY = o.getY() + HEIGHT_ABOVE_ORIGIN;
        int y = baseY - 1; // block layer players stand on

        BlockState stone = Blocks.SMOOTH_STONE.defaultBlockState();
        BlockState glass = Blocks.GLASS.defaultBlockState();
        BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();

        // Start platform
        fill(level, o.getX() - 4, y, o.getZ(), o.getX() + 4, y, o.getZ() + 4, stone);

        // Glass pairs
        RandomSource rnd = level.getRandom();
        for (int i = 0; i < PAIRS; i++) {
            int z0 = o.getZ() + FIRST_ROW_OFFSET + i * ROW_SPACING;
            boolean leftIsSafe = rnd.nextBoolean();
            pane(level, o.getX() - 2, y, z0, !leftIsSafe, glass); // left lane
            pane(level, o.getX() + 1, y, z0, leftIsSafe, glass);  // right lane
        }

        // Finish platform with a gold line at its start
        int endZ = o.getZ() + FIRST_ROW_OFFSET + PAIRS * ROW_SPACING;
        fill(level, o.getX() - 4, y, endZ, o.getX() + 4, y, endZ + 4, stone);
        fill(level, o.getX() - 4, y, endZ, o.getX() + 4, y, endZ, gold);
        finishZ = endZ;

        // Spectators watch from above the start
        ctx.setSpectatorSpot(new Vec3(o.getX() + 0.5, baseY + 4, o.getZ() + 2.5));

        // Place players on the start platform
        List<ServerPlayer> players = ctx.aliveOnline();
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer p = players.get(i);
            p.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
            double x = o.getX() + 0.5 + (i % 9) - 4;
            double z = o.getZ() + 0.5 + ((i / 9) % 5);
            p.teleportTo(x, baseY, z);
        }
    }

    @Override
    public void tick(GameContext ctx) {
        ServerLevel level = ctx.level();

        for (ServerPlayer p : ctx.aliveOnline()) {
            if (p.getY() < baseY - 3) {
                ctx.eliminate(p, "fell!");
                continue;
            }
            if (p.getZ() >= finishZ && p.getY() >= baseY - 0.5) {
                ctx.win(p);
                return;
            }
            if (p.onGround()) {
                BlockPos below = BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ());
                Pane pane = fakeByBlock.get(below.asLong());
                if (pane != null && !breaking.containsKey(pane)) {
                    breaking.put(pane, BREAK_DELAY_TICKS);
                }
            }
        }

        Iterator<Map.Entry<Pane, Integer>> it = breaking.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Pane, Integer> e = it.next();
            int left = e.getValue() - 1;
            if (left <= 0) {
                for (BlockPos pos : e.getKey().blocks) level.destroyBlock(pos, false);
                it.remove();
            } else {
                e.setValue(left);
            }
        }
    }

    @Override
    public void cleanup(GameContext ctx) {
        BlockState air = Blocks.AIR.defaultBlockState();
        for (BlockPos pos : built) ctx.level().setBlock(pos, air, 3);
        built.clear();
        fakeByBlock.clear();
        breaking.clear();
    }

    // ---- helpers ----

    private void pane(ServerLevel level, int xMin, int y, int zMin, boolean fake, BlockState state) {
        Pane pane = fake ? new Pane() : null;
        for (int x = xMin; x < xMin + 2; x++) {
            for (int z = zMin; z < zMin + 2; z++) {
                BlockPos pos = new BlockPos(x, y, z);
                place(level, pos, state);
                if (fake) {
                    pane.blocks.add(pos);
                    fakeByBlock.put(pos.asLong(), pane);
                }
            }
        }
    }

    private void fill(ServerLevel level, int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
        for (int x = x1; x <= x2; x++)
            for (int y = y1; y <= y2; y++)
                for (int z = z1; z <= z2; z++)
                    place(level, new BlockPos(x, y, z), state);
    }

    private void place(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, 3);
        built.add(pos);
    }
}
