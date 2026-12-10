package com.noirm.client.impact;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Cracks in the ground under a heavy hit (docs/WAVE_UNIQUE_RUNS.md wave 2): a flat decal from
 * {@code textures/entity/impact/cracks.png} (four patterns, {@code tools/impactgen/gen_cracks.py}) laid on the block
 * top below the target, sized by the hit's weight, fading out over {@link #LIFE} ticks. Client only and never touches
 * the world; the newest {@link #CAPACITY} are kept. Built like {@link com.noirm.client.GoreDecals}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class CrackDecals {
    public static final int LIFE = 160;
    public static final int CAPACITY = 48;
    public static final double DISTANCE = 40;
    private static final RenderType TYPE = RenderType.entityTranslucent(Noirm.id("textures/entity/impact/cracks.png"));
    private static final float[] CORNER_X = {-1f, -1f, 1f, 1f};
    private static final float[] CORNER_Z = {-1f, 1f, 1f, -1f};

    private static final double[] X = new double[CAPACITY], Y = new double[CAPACITY], Z = new double[CAPACITY];
    private static final float[] SIZE = new float[CAPACITY], COS = new float[CAPACITY], SIN = new float[CAPACITY];
    private static final int[] VARIANT = new int[CAPACITY];
    private static final long[] BORN = new long[CAPACITY];
    private static int next;
    private static int count;
    private static ClientLevel world;

    static {
        java.util.Arrays.fill(BORN, Long.MIN_VALUE);
    }

    private static final Vector3f POS = new Vector3f();
    private static final Vector3f NORMAL = new Vector3f();
    private static final BlockPos.MutableBlockPos LIGHT_POS = new BlockPos.MutableBlockPos();

    private CrackDecals() {}

    /** Cracks the first solid block top at most 3 blocks below {@code x/y/z}, sized by {@code weight}. */
    public static boolean add(ClientLevel level, double x, double y, double z, float weight) {
        if (level != world) {
            world = level;
            count = 0;
            java.util.Arrays.fill(BORN, Long.MIN_VALUE);
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(Mth.floor(x), Mth.floor(y + 0.5), Mth.floor(z));
        for (int i = 0; i < 4; i++, pos.move(Direction.DOWN)) {
            BlockState state = level.getBlockState(pos);
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (!shape.isEmpty() && state.isFaceSturdy(level, pos, Direction.UP)) {
                double top = pos.getY() + shape.max(Direction.Axis.Y);
                int k = next;
                next = (next + 1) % CAPACITY;
                count = Math.min(CAPACITY, count + 1);
                X[k] = x;
                Y[k] = top + 0.012;
                Z[k] = z;
                SIZE[k] = 0.7f + 1.5f * weight;
                float ang = level.random.nextFloat() * Mth.TWO_PI;
                COS[k] = Mth.cos(ang);
                SIN[k] = Mth.sin(ang);
                VARIANT[k] = level.random.nextInt(4);
                BORN[k] = level.getGameTime();
                return true;
            }
        }
        return false;
    }

    /** How many cracks show now (client checks). */
    public static int live(long now) {
        int n = 0;
        for (int i = 0; i < CAPACITY; i++) {
            if (BORN[i] != Long.MIN_VALUE && now - BORN[i] < LIFE) {
                n++;
            }
        }
        return n;
    }

    private static float alpha(int i, long now, float partial) {
        if (BORN[i] == Long.MIN_VALUE) {
            return 0f;
        }
        float age = now - BORN[i] + partial;
        if (age < 0 || age >= LIFE) {
            return 0f;
        }
        float u = age / LIFE;
        return u < 0.6f ? 1f : 1f - (u - 0.6f) / 0.4f;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS || count == 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || level != world) {
            return;
        }
        long now = level.getGameTime();
        float partial = event.getPartialTick();
        Vec3 eye = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        Matrix4f pose = poseStack.last().pose();
        Matrix3f normalMat = poseStack.last().normal();
        NORMAL.set(0f, 1f, 0f);
        normalMat.transform(NORMAL);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer consumer = null;
        double max = DISTANCE * DISTANCE;
        for (int i = 0; i < CAPACITY; i++) {
            float a = alpha(i, now, partial);
            if (a <= 0f) {
                continue;
            }
            double dx = X[i] - eye.x, dy = Y[i] - eye.y, dz = Z[i] - eye.z;
            if (dx * dx + dy * dy + dz * dz > max) {
                continue;
            }
            if (consumer == null) {
                consumer = buffers.getBuffer(TYPE);
            }
            LIGHT_POS.set(Mth.floor(X[i]), Mth.floor(Y[i] + 0.1), Mth.floor(Z[i]));
            int light = LevelRenderer.getLightColor(level, LIGHT_POS);
            // the crack opens over the first few ticks
            float open = Math.min(1f, (now - BORN[i] + partial) / 3f);
            float size = SIZE[i] * (0.6f + 0.4f * open);
            float cos = COS[i] * size, sin = SIN[i] * size;
            int v = VARIANT[i];
            float u0 = (v & 1) * 0.5f, v0 = (v >> 1) * 0.5f;
            for (int k = 0; k < 4; k++) {
                float lx = CORNER_X[k], lz = CORNER_Z[k];
                POS.set((float) dx + lx * cos - lz * sin, (float) dy, (float) dz + lx * sin + lz * cos);
                pose.transformPosition(POS);
                consumer.vertex(POS.x, POS.y, POS.z, 1f, 1f, 1f, a, u0 + (lx + 1f) * 0.25f, v0 + (lz + 1f) * 0.25f,
                        OverlayTexture.NO_OVERLAY, light, NORMAL.x, NORMAL.y, NORMAL.z);
            }
        }
        if (consumer != null) {
            buffers.endBatch(TYPE);
        }
    }
}
