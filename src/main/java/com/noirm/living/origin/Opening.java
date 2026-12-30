package com.noirm.living.origin;

import com.noirm.network.NoirmNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Waking up before a great view. A land that knows its own views (Senrigan) sets {@link #finder}; {@link Birthplace} asks it for
 * one near the place the origin starts at, and the client plays that view's way of waking up ({@code client/creator/FirstSight}).
 */
public final class Opening {
    /** Sat on an edge with your legs over it, standing before the horizon, on your back in the grass, by last night's fire. */
    public enum Way { LEDGE, HORIZON, GRASS, FIRE }

    /** {@code land}: the land's id for its name; {@code ready}: whether enough of the land around is made. */
    public record View(BlockPos spot, float yaw, Way way, String land, BooleanSupplier ready) {}

    @FunctionalInterface
    public interface Finder {
        /** Looks for a view within a walk of {@code near}, beside the game; null when this world isn't its own. */
        CompletableFuture<View> find(ServerLevel level, BlockPos near, long salt);
    }

    public static volatile Finder finder;

    private Opening() {}

    /** Puts the player there for real: the best free look within a few steps, the fire, the hour. */
    static Seen settle(ServerLevel level, ServerPlayer player, View view) {
        Vec3 best = null;
        float yaw = view.yaw;
        double most = -1;
        for (int r = 0; r <= 8 && most < 60; r += 2) {
            for (int k = 0; k < (r == 0 ? 1 : 8) && most < 60; k++) {
                double a = k * Math.PI / 4;
                BlockPos at = Places.ground(level, view.spot.offset((int) Math.round(Math.cos(a) * r), 0, (int) Math.round(Math.sin(a) * r)));
                if (Math.abs(at.getY() - view.spot.getY()) > 7 || !Places.roomToStand(level, at)) {
                    continue;
                }
                float turn = view.yaw;
                if (view.way == Way.LEDGE) {
                    turn = edge(level, at, view.yaw);
                    if (Float.isNaN(turn)) {
                        continue;
                    }
                }
                double free = free(level, at, turn) - r;
                if (free > most) {
                    most = free;
                    best = Vec3.atBottomCenterOf(at);
                    yaw = turn;
                }
            }
        }
        Way way = view.way;
        if (best == null) { // no edge after all: stand before it instead
            best = Vec3.atBottomCenterOf(Places.standing(level, view.spot));
            way = way == Way.LEDGE ? Way.HORIZON : way;
        }
        Vec3 ahead = Vec3.directionFromRotation(0, yaw);
        if (way == Way.LEDGE) {
            best = best.add(ahead.scale(.28));
        } else if (way == Way.FIRE) {
            BlockPos fire = BlockPos.containing(best.add(ahead.scale(2.1)));
            fire = Places.ground(level, fire);
            if (Math.abs(fire.getY() - best.y) <= 1.01 && Places.roomToStand(level, fire)) {
                level.setBlockAndUpdate(fire, Blocks.CAMPFIRE.defaultBlockState());
            } else {
                way = Way.HORIZON;
            }
        }
        if (player.server.getPlayerCount() == 1 && level.getGameTime() < 48000) { // a new world: its first morning is this one
            long day = level.getDayTime() / 24000 * 24000, hour = switch (way) {
                case LEDGE -> 500;
                case HORIZON -> 1200;
                case GRASS -> 4000;
                case FIRE -> 23100;
            };
            level.setDayTime(day + hour < level.getDayTime() ? day + 24000 + hour : day + hour);
        }
        return new Seen(best.x, best.y, best.z, yaw, way, view.land);
    }

    /** The side nearest to {@code yaw} on which the ground falls away right in front of {@code at}, or NaN. */
    private static float edge(ServerLevel level, BlockPos at, float yaw) {
        int first = Math.round(Mth.wrapDegrees(yaw) / 90f);
        for (int turn : new int[] {0, 1, -1}) {
            float q = (first + turn) * 90f;
            Vec3 d = Vec3.directionFromRotation(0, q);
            BlockPos next = at.offset((int) Math.round(d.x), 0, (int) Math.round(d.z));
            boolean open = true;
            for (int y = -3; y <= 1 && open; y++) {
                open = level.getBlockState(next.above(y)).getCollisionShape(level, next.above(y)).isEmpty();
            }
            if (open) {
                return q;
            }
        }
        return Float.NaN;
    }

    /** How far one sees from here to the front, leaves and all. */
    private static double free(ServerLevel level, BlockPos at, float yaw) {
        Vec3 eye = Vec3.atBottomCenterOf(at).add(0, 1.6, 0);
        double sum = 0;
        for (int i = -2; i <= 2; i++) {
            Vec3 to = eye.add(Vec3.directionFromRotation(1, yaw + i * 16).scale(72));
            var hit = level.clip(new ClipContext(eye, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, null));
            sum += hit.getType() == HitResult.Type.MISS ? 72 : hit.getLocation().distanceTo(eye);
        }
        return sum / 5;
    }

    /** Server → client: how you will wake up; {@code here}: you are there now (before that, only that it will come). */
    public record Seen(double x, double y, double z, float yaw, Way way, String land) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeDouble(x).writeDouble(y).writeDouble(z).writeFloat(yaw);
            buf.writeEnum(way);
            buf.writeUtf(land);
        }

        public static Seen decode(FriendlyByteBuf buf) {
            return new Seen(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readEnum(Way.class), buf.readUtf(64));
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.ClientCreator.opening(this));
            context.get().setPacketHandled(true);
        }
    }

    /** Tells the client what is coming. */
    static void announce(ServerPlayer player, View view) {
        NoirmNetwork.sendToPlayer(player, new Seen(view.spot.getX() + .5, Double.NaN, view.spot.getZ() + .5, view.yaw, view.way, view.land));
    }
}
