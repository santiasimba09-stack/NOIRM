package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.rinnegan.RinnePackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** Whole pieces of the world in the air ({@code rinnegan/RinneLift}): they come loose, turn slowly round whoever holds them there, and then they fly, or fall back. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class LiftView {
    private static final int RISE = 70, BACK = 16;
    private static final List<Piece> PIECES = new ArrayList<>();
    /** The turning of everything that hangs, and how fast: it stops when there is no sound any more. */
    private static float turned, turnedBefore, pace;

    private enum Way { HANGS, FLIES, FALLS, OVER }

    private static final class Piece {
        final int whose;
        final Vec3 from, to, middle;
        final List<BlockPos> where;
        final List<BlockState> what;
        final boolean[] shown;
        final float size, tilt, lean, seed;
        final boolean burns;
        Way way;
        Vec3 at, before, speed = Vec3.ZERO, left;
        float roll, rollBefore, since;
        int age, went, ticks, light;

        Piece(RinnePackets.Hang packet, RandomSource random) {
            whose = packet.whose();
            middle = packet.middle();
            from = Vec3.atCenterOf(packet.pivot());
            to = packet.to();
            where = packet.where();
            what = packet.what();
            way = packet.how() == RinnePackets.Hang.OVER ? Way.OVER : Way.HANGS;
            ticks = packet.ticks();
            burns = packet.how() == RinnePackets.Hang.OVER && packet.force() > 0;
            at = before = left = from;
            size = Mth.sqrt(where.size());
            tilt = (random.nextFloat() - 0.5f) * 2f;
            lean = random.nextFloat() * 360f;
            seed = random.nextFloat() * 100f;
            since = turned;
            shown = new boolean[where.size()];
            java.util.Set<BlockPos> all = new java.util.HashSet<>(where);
            for (int i = 0; i < shown.length; i++) { // what lies inside a piece is never seen
                boolean inside = true;
                for (Direction side : Direction.values()) {
                    inside &= all.contains(where.get(i).relative(side));
                }
                shown[i] = !inside;
            }
        }
    }

    private LiftView() {}

    public static void accept(RinnePackets.Hang packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        if (packet.how() != RinnePackets.Hang.ENDS) {
            Piece piece = new Piece(packet, mc.level.random);
            piece.light = light(mc.level, piece.from.add(0, 1.5, 0));
            PIECES.add(piece);
            return;
        }
        for (Piece piece : PIECES) {
            if (piece.way == Way.HANGS && piece.whose == packet.whose()) {
                piece.went = piece.age;
                piece.left = piece.at;
                if (packet.force() > 0) {
                    piece.way = Way.FLIES;
                    Vec3 away = piece.at.subtract(packet.middle().add(0, 4, 0));
                    piece.speed = away.normalize().multiply(1, 0.55, 1).scale(packet.force() * (0.75 + 0.5 * mc.level.random.nextFloat())).add(0, 0.25 + 0.3 * mc.level.random.nextFloat(), 0);
                } else {
                    piece.way = Way.FALLS;
                }
            }
        }
    }

    /** Does anything hang round {@code body}? */
    static boolean round(int body) {
        for (Piece piece : PIECES) {
            if (piece.way == Way.HANGS && piece.whose == body) {
                return true;
            }
        }
        return false;
    }

    /** A push that gathers somewhere: for how many ticks things have hung there, and how far from the ear it is. */
    record Gathering(int age, double far) {}

    /** The nearest of them, or null. */
    static Gathering gathering(Vec3 ear) {
        Piece best = null;
        double far = 0;
        for (Piece piece : PIECES) {
            if (piece.way == Way.HANGS) {
                double d = piece.middle.distanceTo(ear);
                if (best == null || (best.whose == piece.whose ? piece.age > best.age : d < far)) {
                    best = piece;
                    far = d;
                }
            }
        }
        return best == null ? null : new Gathering(best.age, far);
    }

    private static int light(ClientLevel level, Vec3 at) {
        BlockPos pos = BlockPos.containing(at);
        return LevelRenderer.getLightColor(level, pos.atY(Math.max(pos.getY(), level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) + 1)));
    }

    @SubscribeEvent
    public static void liftTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || PIECES.isEmpty()) {
            return;
        }
        if (mc.level == null) {
            PIECES.clear();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        pace += ((ClientRinne.silent() ? 0f : 0.0055f) - pace) * 0.2f;
        turnedBefore = turned;
        turned += pace;
        PIECES.removeIf(piece -> tick(mc.level, piece));
    }

    private static boolean tick(ClientLevel level, Piece piece) {
        piece.age++;
        piece.before = piece.at;
        piece.rollBefore = piece.roll;
        int since = piece.age - piece.went;
        switch (piece.way) {
            case HANGS -> {
                float t = Mth.clamp(piece.age / (float) (RISE - Math.min(34, piece.where.size() < 3 ? 34 : 0)), 0f, 1f), ease = t * t * (3 - 2 * t);
                Vec3 spot = piece.to.subtract(piece.middle).yRot(piece.since - turned).add(piece.middle);
                piece.at = piece.from.lerp(spot, ease).add(0, 0.25 * Mth.sin(piece.age * 0.045f + piece.seed) * ease, 0);
                piece.roll += piece.tilt * (0.15f + 1.1f * (1 - ease)) * (pace / 0.0055f) * (piece.where.size() < 3 ? 2.2f : 0.55f);
                if (piece.age < 26 && piece.where.size() > 3 && level.random.nextInt(3) == 0) { // earth and splinters fall out of it
                    crumbs(level, piece, 2, 0.02);
                }
                if (piece.age > 700) {
                    return true; // (whoever held it is gone, and nobody said so)
                }
            }
            case FLIES -> {
                piece.speed = piece.speed.scale(0.992).add(0, -0.045, 0);
                piece.at = piece.at.add(piece.speed);
                piece.roll += piece.tilt * 7f;
                BlockPos pos = BlockPos.containing(piece.at.add(0, -piece.size * 0.12, 0));
                if (since > 8 && piece.speed.y < 0 && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() || since > 160) { // it bursts where it comes down
                    crumbs(level, piece, Math.min(40, 6 + piece.where.size()), 0.35);
                    return true;
                }
                if (since % 3 == 0 && piece.where.size() > 3) {
                    crumbs(level, piece, 1, 0.05);
                }
            }
            case FALLS -> {
                float t = Mth.clamp(since / (float) BACK, 0f, 1f);
                piece.at = piece.left.lerp(piece.from, t * t);
                piece.roll *= 0.8f;
                return since > BACK + 2;
            }
            case OVER -> {
                float t = Mth.clamp(piece.age / (float) piece.ticks, 0f, 1f);
                double flat = piece.to.subtract(piece.from).horizontalDistance();
                piece.at = piece.burns ? new Vec3(Mth.lerp(t, piece.from.x, piece.to.x), Mth.lerp(t * t, piece.from.y, piece.to.y) + (3 + flat * 0.12) * 4 * t * (1 - t), Mth.lerp(t, piece.from.z, piece.to.z))
                        : piece.from.lerp(piece.to, t).add(0, (6 + flat * 0.42) * 4 * t * (1 - t) * 0.6, 0);
                if (piece.burns) { // it drags its fire and its smoke behind it
                    Vec3 back = piece.before.subtract(piece.at);
                    for (int i = 0; i < 3; i++) {
                        Vec3 by = piece.at.add(back.scale(0.4 * i)).add(level.random.nextGaussian() * 0.14 * piece.size, level.random.nextGaussian() * 0.14 * piece.size, level.random.nextGaussian() * 0.14 * piece.size);
                        level.addParticle(i == 0 ? com.noirm.vfx.Vfx.smoke(0x4A4038, 0.32f * piece.size, 40) : com.noirm.vfx.Vfx.glow(0xFFE2A0, 0xD8401A, 0.17f * piece.size, 0.05f, 16), true, by.x, by.y, by.z, back.x * 0.05, back.y * 0.05, back.z * 0.05);
                    }
                }
                piece.roll = piece.tilt * 420f * (1 - t);
                if (piece.age % 2 == 0) {
                    level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, piece.at.x, piece.at.y, piece.at.z, 0, 0.01, 0);
                }
                return piece.age > piece.ticks + 1;
            }
        }
        if (piece.age % 8 == 0) {
            piece.light = light(level, piece.at);
        }
        return false;
    }

    private static void crumbs(ClientLevel level, Piece piece, int many, double fast) {
        for (int i = 0; i < many; i++) {
            int k = level.random.nextInt(piece.what.size());
            BlockPos p = piece.where.get(k);
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, piece.what.get(k)), true, piece.at.x + p.getX(), piece.at.y + p.getY() - 0.4, piece.at.z + p.getZ(),
                    level.random.nextGaussian() * fast, Math.abs(level.random.nextGaussian()) * fast, level.random.nextGaussian() * fast);
        }
    }

    @SubscribeEvent
    public static void liftDraw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || PIECES.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        PoseStack stack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Vec3 eye = event.getCamera().getPosition();
        float partial = event.getPartialTick();
        for (Piece piece : PIECES) {
            Vec3 at = piece.before.lerp(piece.at, partial);
            if (!event.getFrustum().isVisible(new AABB(at, at).inflate(piece.where.size() < 3 ? 1 : 7))) {
                continue;
            }
            float roll = Mth.lerp(partial, piece.rollBefore, piece.roll);
            stack.pushPose();
            stack.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
            stack.mulPose(Axis.YP.rotationDegrees(piece.lean));
            stack.mulPose(Axis.XP.rotationDegrees(roll));
            stack.mulPose(Axis.ZP.rotationDegrees(roll * 0.45f));
            stack.mulPose(Axis.YP.rotationDegrees(roll * 0.3f - piece.lean));
            stack.translate(-0.5, -0.5, -0.5);
            for (int i = 0; i < piece.where.size(); i++) {
                if (piece.shown[i]) {
                    BlockPos p = piece.where.get(i);
                    stack.pushPose();
                    stack.translate(p.getX(), p.getY(), p.getZ());
                    mc.getBlockRenderer().renderSingleBlock(piece.what.get(i), stack, buffers, piece.light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
                    stack.popPose();
                }
            }
            stack.popPose();
        }
        buffers.endBatch();
    }
}
