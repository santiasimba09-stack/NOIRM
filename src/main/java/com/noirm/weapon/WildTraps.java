package com.noirm.weapon;

import com.noirm.entity.SparringNinja;
import com.noirm.living.LivingData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Rogues who mean harm lay wires round the place they wait at: from trunk to trunk, rock to rock, at shin height. */
public final class WildTraps {
    private static final int NEAR = 5, FAR = 14, TRIES = 60;

    private WildTraps() {}

    /** Maybe lays a few round {@code spot}. Returns how many. */
    public static int lay(ServerLevel level, SparringNinja by, BlockPos spot, RandomSource random) {
        return random.nextFloat() < LivingData.num("traps.chance", 0.3f) ? lay(level, by, spot, 1 + random.nextInt(3), random) : 0;
    }

    static int lay(ServerLevel level, SparringNinja by, BlockPos spot, int wanted, RandomSource random) {
        int laid = 0;
        for (int i = 0; i < TRIES && laid < wanted; i++) {
            double angle = random.nextDouble() * Math.PI * 2, far = NEAR + random.nextDouble() * (FAR - NEAR);
            int x = (int) Math.floor(spot.getX() + Math.cos(angle) * far), z = (int) Math.floor(spot.getZ() + Math.sin(angle) * far);
            BlockPos at = new BlockPos(x, spot.getY(), z);
            if (!level.isLoaded(at)) {
                continue;
            }
            at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
            for (int dy = 0; dy < 12 && !level.getBlockState(at.below()).isCollisionShapeFullBlock(level, at.below()); dy++) {
                at = at.below();
            }
            if (Math.abs(at.getY() - spot.getY()) > 6 || !free(level, at)) {
                continue;
            }
            if (across(level, by, at, Direction.Plane.HORIZONTAL.getRandomDirection(random), TripWire.Kind.values()[random.nextInt(TripWire.Kind.values().length)])) {
                laid++;
            }
        }
        return laid;
    }

    /** A wire through {@code at} from whatever stands on one side of it to whatever stands on the other. False if nothing does. */
    public static boolean across(ServerLevel level, SparringNinja by, BlockPos at, Direction to, TripWire.Kind kind) {
        BlockPos a = at, b = at;
        for (int n = 0; n < 6 && free(level, a.relative(to)); n++) {
            a = a.relative(to);
        }
        for (int n = 0; n < 6 && free(level, b.relative(to.getOpposite())); n++) {
            b = b.relative(to.getOpposite());
        }
        int wide = a.distManhattan(b) + 1;
        if (wide < 2 || wide > TripWire.LONGEST - 1 || !holds(level, a.relative(to)) || !holds(level, b.relative(to.getOpposite()))) {
            return false; // it needs something to hang on at both ends
        }
        Vec3 step = Vec3.atLowerCornerOf(to.getNormal()).scale(0.48);
        TripWire.place(level, by, Vec3.atBottomCenterOf(a).add(step).add(0, 0.35, 0), Vec3.atBottomCenterOf(b).subtract(step).add(0, 0.35, 0), kind);
        return true;
    }

    private static boolean free(ServerLevel level, BlockPos at) {
        return level.getBlockState(at).getCollisionShape(level, at).isEmpty() && level.getFluidState(at).isEmpty()
                && !level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty();
    }

    private static boolean holds(ServerLevel level, BlockPos at) {
        return level.getBlockState(at).isCollisionShapeFullBlock(level, at);
    }
}
