package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.rinnegan.RinnePackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Pieces of the land in the air: only a picture (the server has already taken the blocks). Three ways to fly: thrown outward by a
 * push, drawn up in a turning stream to the little moon, or hanging round somebody who is about to let go.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class BlockFlight {
    private static final int MOST = 1500;
    private static final List<Piece> PIECES = new ArrayList<>();

    private enum Way {THROWN, DRAWN, HANGING}

    private static final class Piece {
        final Way way;
        final BlockState state;
        final Vec3 from, to;
        final float spin, tilt, size, turn;
        final int life;
        Vec3 at, before, speed = Vec3.ZERO;
        int age, light, rests;

        Piece(Way way, BlockState state, Vec3 from, Vec3 to, float size, int life, RandomSource random) {
            this.way = way;
            this.state = state;
            this.from = from;
            this.to = to;
            this.size = size;
            this.life = life;
            this.at = this.before = from;
            this.spin = (random.nextFloat() - 0.5f) * 26f;
            this.tilt = random.nextFloat() * 360f;
            this.turn = random.nextFloat();
        }
    }

    private BlockFlight() {}

    public static void accept(RinnePackets.Blocks packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        RandomSource random = mc.level.random;
        for (int i = 0; i < packet.from().size() && PIECES.size() < MOST; i++) {
            BlockState state = packet.what().get(i);
            if (state.getRenderShape() != RenderShape.MODEL) {
                continue;
            }
            if (packet.goes().isEmpty() && random.nextFloat() > com.noirm.client.speed.Speed.rubble()) {
                continue; // a big fight on a slow day: less rubble
            }
            Vec3 from = Vec3.atCenterOf(packet.from().get(i));
            if (i < packet.goes().size()) {
                Piece piece = new Piece(Way.DRAWN, state, from, Vec3.atCenterOf(packet.goes().get(i)), 1f, 24 + random.nextInt(14), random);
                piece.light = open(mc.level, from);
                PIECES.add(piece);
            } else {
                Vec3 away = from.subtract(packet.at()).add(0, 0.4, 0);
                double far = Math.max(1, away.length());
                float force = packet.force() * (0.55f + 0.7f * random.nextFloat());
                Piece piece = new Piece(Way.THROWN, state, from, from, 0.55f + 0.45f * random.nextFloat(), 60 + random.nextInt(60), random);
                piece.speed = away.scale(1 / far).multiply(1, 0.35, 1).scale(force).add((random.nextFloat() - 0.5) * 0.2, 0.28 + 0.62 * force * random.nextFloat(), (random.nextFloat() - 0.5) * 0.2);
                piece.light = open(mc.level, from);
                PIECES.add(piece);
            }
        }
    }

    /** The light at {@code at}, or over the ground there while it is still inside it. */
    private static int open(ClientLevel level, Vec3 at) {
        BlockPos pos = BlockPos.containing(at);
        return LevelRenderer.getLightColor(level, level.getBlockState(pos).canOcclude() || level.getMaxLocalRawBrightness(pos) == 0
                ? pos.atY(Math.max(pos.getY(), level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) + 1)) : pos);
    }

    /** Pebbles leave the ground round somebody who gathers a push ({@code much} 0-1), and hang there. */
    static void hover(net.minecraft.world.entity.LivingEntity who, float much) {
        ClientLevel level = (ClientLevel) who.level();
        RandomSource random = level.random;
        if (random.nextFloat() > 0.25f + 0.6f * much || PIECES.size() > 260) {
            return;
        }
        float a = random.nextFloat() * Mth.TWO_PI, d = 1.4f + random.nextFloat() * (2f + 7f * much);
        double x = who.getX() + Mth.cos(a) * d, z = who.getZ() + Mth.sin(a) * d;
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
        BlockState state = level.getBlockState(new BlockPos(Mth.floor(x), top - 1, Mth.floor(z)));
        if (Math.abs(top - who.getY()) > 9 || state.isAir() || state.getRenderShape() != RenderShape.MODEL || !state.getFluidState().isEmpty()) {
            return;
        }
        float size = 0.10f + 0.26f * random.nextFloat() * (0.5f + 0.5f * much);
        Vec3 from = new Vec3(x, top, z);
        Piece piece = new Piece(Way.HANGING, state, from, from.add(0, 0.8 + random.nextFloat() * (1.5 + 4 * much), 0), size, 220, random);
        piece.light = LevelRenderer.getLightColor(level, BlockPos.containing(from));
        PIECES.add(piece);
    }

    /** What hung in the air goes with the push. */
    static void loose(Vec3 heart, float force) {
        for (Piece piece : PIECES) {
            if (piece.way == Way.HANGING && piece.rests == 0) {
                piece.rests = 1;
                Vec3 away = piece.at.subtract(heart);
                piece.speed = away.normalize().multiply(1, 0.5, 1).scale(force).add(0, 0.12, 0);
            }
        }
    }

    @SubscribeEvent
    public static void flightTick(TickEvent.ClientTickEvent event) {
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
        boolean held = ClientRinne.holding() == 0;
        PIECES.removeIf(piece -> {
            piece.age++;
            piece.before = piece.at;
            switch (piece.way) {
                case DRAWN -> piece.at = drawn(piece, piece.age / (float) piece.life);
                case HANGING -> {
                    if (piece.rests == 0 && !held) {
                        piece.rests = 1; // it was let go of
                    }
                    if (piece.rests == 0) {
                        float t = Math.min(1f, piece.age / 34f), ease = 1 - (1 - t) * (1 - t);
                        piece.at = piece.from.lerp(piece.to, ease).add(0, 0.09 * Mth.sin(piece.age * 0.11f + piece.tilt), 0);
                    } else {
                        fall(mc.level, piece);
                    }
                }
                default -> fall(mc.level, piece);
            }
            if (piece.age % 6 == piece.life % 6) {
                piece.light = open(mc.level, piece.at);
            }
            return piece.age >= piece.life;
        });
    }

    private static void fall(ClientLevel level, Piece piece) {
        if (piece.rests > 1) { // lying there
            piece.age = Math.max(piece.age, piece.life - 14);
            return;
        }
        piece.speed = piece.speed.scale(0.985).add(0, -0.052, 0);
        Vec3 next = piece.at.add(piece.speed);
        BlockPos pos = BlockPos.containing(next);
        if (piece.speed.y < 0 && piece.age > 6 && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
            if (piece.speed.lengthSqr() > 0.16 && piece.size > 0.3f) { // it bounces once and breaks up
                for (int i = 0; i < 3; i++) {
                    level.addParticle(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, piece.state),
                            piece.at.x, piece.at.y + 0.3, piece.at.z, piece.speed.x * 0.4, 0.2, piece.speed.z * 0.4);
                }
                piece.speed = piece.speed.multiply(0.45, -0.3, 0.45);
                piece.at = piece.at.add(piece.speed);
            } else {
                piece.rests = 2;
            }
            return;
        }
        piece.at = next;
    }

    /** From the ground to its place: it lets go slowly, then the stream takes it, turning round the seed. */
    private static Vec3 drawn(Piece piece, float t) {
        t = Mth.clamp(t, 0f, 1f);
        float lift = t * t * (3 - 2 * t), pull = t * t * t;
        double x = Mth.lerp(pull, piece.from.x, piece.to.x), z = Mth.lerp(pull, piece.from.z, piece.to.z), y = Mth.lerp(lift * (0.35 + 0.65 * t), piece.from.y, piece.to.y);
        double dx = x - piece.to.x, dz = z - piece.to.z;
        float a = 2.6f * lift * (0.8f + 0.4f * piece.turn);
        return new Vec3(piece.to.x + dx * Mth.cos(a) - dz * Mth.sin(a), y, piece.to.z + dx * Mth.sin(a) + dz * Mth.cos(a));
    }

    @SubscribeEvent
    public static void flightDraw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || PIECES.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        PoseStack stack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        BlockRenderDispatcher blocks = mc.getBlockRenderer();
        Vec3 eye = event.getCamera().getPosition();
        float partial = event.getPartialTick();
        for (Piece piece : PIECES) {
            Vec3 at = piece.before.lerp(piece.at, partial).subtract(eye);
            float age = piece.age + partial, out = piece.way == Way.DRAWN ? 1f : Mth.clamp((piece.life - age) / 12f, 0f, 1f);
            float size = piece.size * out, roll = piece.way == Way.DRAWN ? (1 - age / piece.life) : piece.way == Way.HANGING && piece.rests == 0 ? 0.12f : piece.rests > 1 ? 0f : 1f;
            if (size <= 0.01f || !event.getFrustum().isVisible(new net.minecraft.world.phys.AABB(at.add(eye), at.add(eye)).inflate(1))) {
                continue;
            }
            stack.pushPose();
            stack.translate(at.x, at.y, at.z);
            if (piece.way != Way.DRAWN || roll > 0) {
                stack.mulPose(Axis.YP.rotationDegrees((piece.tilt + piece.spin * Math.min(age, 60)) * roll));
                stack.mulPose(Axis.XP.rotationDegrees((piece.tilt * 0.7f + piece.spin * 0.8f * Math.min(age, 60)) * roll));
            }
            stack.scale(size, size, size);
            stack.translate(-0.5, -0.5, -0.5);
            blocks.renderSingleBlock(piece.state, stack, buffers, piece.light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            stack.popPose();
        }
        buffers.endBatch();
    }
}
