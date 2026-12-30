package com.noirm.living.origin;

import com.noirm.bounty.BingoBook;
import com.noirm.world.lands.LandMap;
import com.noirm.world.lands.LandPlan;
import com.noirm.world.lands.Settlement;
import com.noirm.world.lands.SettlementRole;
import com.noirm.world.village.BuiltVillages;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

/** Where an origin starts you (docs/WAVE_UNIQUE.md, "Origins"): near a village, a town, out in the wild, up high. */
public final class Places {
    private Places() {}

    /**
     * A start spot (x/z; y is a guess until the chunk loads) for {@code kind}: {@code village}, {@code town},
     * {@code wild}, {@code far_wild} or {@code mountain}, around {@code from}.
     */
    public static BlockPos start(ServerLevel level, String kind, BlockPos from, RandomSource r) {
        return switch (kind) {
            case "village" -> settlement(level, from, SettlementRole.CAPITAL, r);
            case "town" -> settlement(level, from, SettlementRole.TOWN, r);
            case "far_wild" -> BingoBook.pickArea(level, r, 700, 1100);
            case "mountain" -> mountain(level, r);
            default -> BingoBook.pickArea(level, r, 300, 600);
        };
    }

    /** The nearest planned settlement of {@code role} (a NOIRM world), else the nearest built village, else near spawn. */
    public static BlockPos settlement(ServerLevel level, BlockPos from, SettlementRole role, RandomSource r) {
        LandMap map = LandMap.forLevelSeed(level.getSeed());
        Settlement best = null;
        if (map != null) {
            for (LandPlan plan : map.plansAround(from.getX(), from.getZ())) {
                for (Settlement s : plan.settlements) {
                    if ((s.role() == role || role == SettlementRole.TOWN && s.role() == SettlementRole.CAPITAL)
                            && (best == null || s.distanceTo(from.getX(), from.getZ()) < best.distanceTo(from.getX(), from.getZ()))) {
                        best = s;
                    }
                }
            }
        }
        if (best != null) {
            // just outside the walls, so you walk in
            double a = r.nextDouble() * Math.PI * 2;
            int d = role == SettlementRole.CAPITAL ? 110 : 50;
            return new BlockPos(best.x() + (int) (Math.cos(a) * d), best.y(), best.z() + (int) (Math.sin(a) * d));
        }
        BuiltVillages.Entry v = BuiltVillages.of(level).nearest(from, 3000);
        if (v != null) {
            return v.centre().offset(v.radius() + 8, 0, 0);
        }
        return from;
    }

    /** The highest of a few spots 300–900 blocks out (asked of the world's plan: no land is made for it). */
    static BlockPos mountain(ServerLevel level, RandomSource r) {
        BlockPos best = null;
        int bestY = Integer.MIN_VALUE;
        for (int i = 0; i < 6; i++) {
            BlockPos p = BingoBook.pickArea(level, r, 300, 900);
            int y = planned(level, p.getX(), p.getZ());
            if (y > bestY) {
                bestY = y;
                best = new BlockPos(p.getX(), y, p.getZ());
            }
        }
        return best;
    }

    /** About how high the land will be at (x, z), without making it. */
    static int planned(ServerLevel level, int x, int z) {
        LandMap map = LandMap.forLevelSeed(level.getSeed());
        if (map != null) {
            return (int) map.column(x, z).height;
        }
        return level.getChunkSource().getGenerator().getBaseHeight(x, z, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,
                level, level.getChunkSource().randomState());
    }

    /**
     * The ground at (x, z). Loads the chunk first: an unloaded chunk's height reads as the bottom of the world, which
     * put far-start origins (a war refugee 300+ blocks out) in the bedrock, to fall out of the world.
     */
    public static BlockPos ground(ServerLevel level, BlockPos at) {
        level.getChunk(at.getX() >> 4, at.getZ() >> 4); // generate and load it
        int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
        return new BlockPos(at.getX(), y, at.getZ());
    }

    /**
     * The nearest spot to (x, z) where a grown body can stand up: dry ground with three free blocks over it. The ground alone
     * isn't enough: leaves don't count as ground, so a start under a low branch had you wake up crawling.
     */
    public static BlockPos standing(ServerLevel level, BlockPos at) {
        BlockPos first = ground(level, at);
        for (int r = 0; r <= 12; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == r) {
                        BlockPos p = ground(level, at.offset(dx, 0, dz));
                        if (Math.abs(p.getY() - first.getY()) <= 6 && roomToStand(level, p)) {
                            return p;
                        }
                    }
                }
            }
        }
        return first;
    }

    private static boolean roomToStand(ServerLevel level, BlockPos p) {
        if (!level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP)) {
            return false;
        }
        for (int i = 0; i < 3; i++) {
            BlockPos q = p.above(i);
            if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty() || !level.getFluidState(q).isEmpty()) {
                return false;
            }
        }
        return true;
    }
}
