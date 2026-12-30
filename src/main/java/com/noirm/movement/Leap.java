package com.noirm.movement;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The jump of a running ninja (docs/WAVE_SENRIGAN_1.md): from branch to branch and roof to roof. It looks where you look, finds
 * something to stand on there, and works out the jump that lands on it, with the game's own falling. The same sums carry crew
 * mates over what they can't walk round.
 */
public final class Leap {
    /** A jump: {@code motion} holds for {@code ticks}, sideways speed unchanged; then you stand at {@code land}. */
    public record Plan(Vec3 motion, int ticks, Vec3 land) {}

    private static final double DRAG = 0.98, MAX_UP = 1.15;
    /** How far off your line of sight a landing place may be (cosine), and how far up and down it looks. */
    private static final double CONE = 0.82;
    private static final int UP = 7, DOWN = 9;

    private Leap() {}

    /** The jump from {@code from} that comes down on {@code to}, no faster than {@code fastest} sideways, or null if it is too far. */
    public static Plan to(Vec3 from, Vec3 to, double gravity, double fastest) {
        double dx = to.x - from.x, dz = to.z - from.z, dy = to.y - from.y, flat = Math.sqrt(dx * dx + dz * dz);
        for (double up = Math.max(0.42, 0.3 + Math.max(0, dy) * 0.09); up <= MAX_UP; up += 0.05) {
            double y = 0, v = up;
            int ticks = 0;
            while (ticks < 90 && (v > 0 || y > dy)) {
                y += v;
                v = (v - gravity) * DRAG;
                ticks++;
                if (v <= 0 && y < dy) {
                    break;
                }
            }
            double top = peak(up, gravity);
            if (top < dy + 0.35) {
                continue;
            }
            double speed = flat / Math.max(1, ticks);
            if (speed <= fastest) {
                return new Plan(new Vec3(dx / Math.max(1, ticks), up, dz / Math.max(1, ticks)), ticks, to);
            }
        }
        return null;
    }

    private static double peak(double up, double gravity) {
        double y = 0;
        for (double v = up; v > 0; v = (v - gravity) * DRAG) {
            y += v;
        }
        return y;
    }

    /** Where {@code who} would come down with this speed, or null if nothing is there within four seconds. */
    static Vec3 lands(Level level, Entity who, Vec3 motion, double gravity) {
        AABB box = who.getBoundingBox().deflate(0.05, 0, 0.05);
        Vec3 at = who.position();
        double v = motion.y;
        for (int i = 0; i < 80; i++) {
            Vec3 step = new Vec3(motion.x, v, motion.z);
            if (!level.noCollision(who, box.move(at.subtract(who.position())).move(step))) {
                return at;
            }
            at = at.add(step);
            v = (v - gravity) * DRAG;
        }
        return null;
    }

    /**
     * Helps a running jump: null if the ordinary one is fine (level ground ahead), else the jump to the best place to stand in the
     * direction of {@code look}.
     */
    public static Plan find(Level level, Entity who, Vec3 look, double speed, double gravity) {
        Vec3 from = who.position(), flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1e-4) {
            return null;
        }
        flat = flat.normalize();
        Vec3 plain = lands(level, who, new Vec3(flat.x * speed, 0.45, flat.z * speed), gravity);
        boolean upward = look.y > 0.12;
        if (plain != null && Math.abs(plain.y - from.y) < 1.3 && plain.subtract(from).horizontalDistance() > speed * 7 && !upward) {
            return null;
        }
        double fastest = Math.max(0.55, speed * 1.35);
        int reach = Mth.clamp((int) (speed * 24), 7, 20);
        record Spot(Vec3 at, double score) {}
        List<Spot> spots = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Vec3 eye = who.getEyePosition(), aim = look.normalize();
        for (int d = 3; d <= reach; d++) {
            int wide = 1 + d / 5;
            for (int s = -wide; s <= wide; s++) {
                int x = Mth.floor(from.x + flat.x * d - flat.z * s), z = Mth.floor(from.z + flat.z * d + flat.x * s);
                double open = 0;
                for (int y = Mth.floor(from.y) + UP + 2; y >= Mth.floor(from.y) - DOWN; y--) {
                    pos.set(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    VoxelShape shape = state.getCollisionShape(level, pos);
                    if (shape.isEmpty()) {
                        open++;
                        continue;
                    }
                    double top = y + shape.max(net.minecraft.core.Direction.Axis.Y);
                    if (open >= 2) {
                        Vec3 at = new Vec3(x + 0.5, top, z + 0.5), way = at.add(0, 1, 0).subtract(eye);
                        double seen = way.normalize().dot(aim), dy = top - from.y;
                        if (seen > CONE && dy <= UP) {
                            double drop = plain == null ? 0 : Math.max(0, plain.y - top); // no better than falling
                            spots.add(new Spot(at, seen * 14 + Math.min(d, reach * 0.8) * 0.16 - Math.max(0, -dy) * 0.35 - drop * 0.4 - Math.abs(s) * 0.12));
                        }
                    }
                    open = 0;
                }
            }
        }
        spots.sort(Comparator.comparingDouble((Spot s) -> s.score()).reversed());
        for (int i = 0; i < Math.min(10, spots.size()); i++) {
            Plan plan = to(from, spots.get(i).at(), gravity, fastest);
            if (plan != null && clear(level, who, plan, gravity)) {
                return plan;
            }
        }
        return null;
    }

    /** Is the way free (all but the last steps, which touch down)? */
    static boolean clear(Level level, Entity who, Plan plan, double gravity) {
        AABB box = who.getBoundingBox().deflate(0.08, 0.02, 0.08);
        double x = 0, y = 0, z = 0, v = plan.motion().y;
        for (int i = 0; i < plan.ticks() - 2; i++) {
            x += plan.motion().x;
            y += v;
            z += plan.motion().z;
            v = (v - gravity) * DRAG;
            if (!level.noCollision(who, box.move(x, y, z))) {
                return false;
            }
        }
        return true;
    }
}
