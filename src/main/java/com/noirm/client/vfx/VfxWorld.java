package com.noirm.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.biju.CloakLooks;
import com.noirm.vfx.VfxSettings;
import com.noirm.vfx.fx.CloakDef;
import com.noirm.vfx.fx.EffectDef;
import com.noirm.vfx.fx.Tones;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Map;

/**
 * The world half of NOIRM's effects (docs/WAVE_UNIQUE_RUNS.md wave 4), drawn after particles: the cloak's tails (tubes
 * along the {@link TailRig} chains, thick or thin by the beast's tail style, inked), its soft halo, and the rings and
 * halos of effect files playing ({@link VfxClient}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class VfxWorld {
    private static final int MAX_LINKS = Tubes.MAX_POINTS - 1;
    private static final float[] CX = new float[MAX_LINKS + 1], CY = new float[MAX_LINKS + 1], CZ = new float[MAX_LINKS + 1];
    private static final float[] CR = new float[MAX_LINKS + 1];

    private VfxWorld() {}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Camera camera = event.getCamera();
        Vec3 eye = camera.getPosition();
        float partial = event.getPartialTick();
        float time = (mc.level.getGameTime() % 24000L + partial) / 20f;
        PoseStack poseStack = event.getPoseStack();
        Matrix4f pose = poseStack.last().pose();
        Matrix3f normal = poseStack.last().normal();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        boolean drewShell = false, drewGlow = false;
        for (Map.Entry<Integer, ClientCloaks.State> entry : ClientCloaks.states()) {
            ClientCloaks.State state = entry.getValue();
            CloakLooks.Look look = state.look;
            if (!look.cloaked()) {
                continue;
            }
            Entity entity = mc.level.getEntity(entry.getKey());
            if (!(entity instanceof LivingEntity living) || entity.isInvisible()) {
                continue;
            }
            VfxSettings.Intensity level = VfxSettings.at(entity.distanceToSqr(eye));
            CloakDef def = VfxDefs.cloak(look.beast());
            Tones tones = ClientCloaks.tones(look);
            int row = Chakra.row(tones);
            float pop = VfxClient.pop(entry.getKey(), mc.level.getGameTime() + partial);
            TailRig rig = state.rig;
            if (rig.tails() > 0) {
                VertexConsumer vc = buffers.getBuffer(Chakra.SHELL);
                drewShell = true;
                float alpha = look.version() >= 2 ? 0.86f : look.full() ? 0.8f : Math.min(0.9f, def.shell().alpha() + 0.12f);
                float thick = def.tail().thickness() * living.getBbHeight() / 1.8f * pop;
                int sides = level == VfxSettings.Intensity.LOW ? 5 : level == VfxSettings.Intensity.HIGH ? 7 : 10;
                for (int t = 0; t < rig.tails(); t++) {
                    tail(vc, pose, normal, rig, t, partial, eye, thick, def.tail().style(), sides, row, alpha,
                            def.shell().bubble(), level.ink ? Chakra.INK : 0, state.seed + t * 31);
                }
            }
            boolean self = entity == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
            if (level.glow && !self) {
                VertexConsumer vc = buffers.getBuffer(Chakra.GLOW);
                drewGlow = true;
                double x = Mth.lerp(partial, entity.xo, entity.getX()) - eye.x;
                double y = Mth.lerp(partial, entity.yo, entity.getY()) + entity.getBbHeight() * 0.5 - eye.y;
                double z = Mth.lerp(partial, entity.zo, entity.getZ()) - eye.z;
                float size = entity.getBbHeight() * (look.full() ? 1.2f : 0.95f + 0.05f * look.tails()) * pop;
                float a = look.full() ? 0.5f : look.version() >= 2 ? 0.3f : 0.34f;
                billboard(vc, pose, camera, (float) x, (float) y, (float) z, size, row, Chakra.HALO, 0f, a, state.seed);
            }
        }
        // effect files: rings on the ground, halos
        long now = mc.level.getGameTime();
        for (VfxClient.Active a : VfxClient.ACTIVE) {
            float age = now - a.start + partial;
            Entity e = a.entity >= 0 ? mc.level.getEntity(a.entity) : null;
            double ax = a.x, ay = a.y, az = a.z;
            if (e != null && a.def.follow()) {
                ax = Mth.lerp(partial, e.xo, e.getX());
                ay = Mth.lerp(partial, e.yo, e.getY());
                az = Mth.lerp(partial, e.zo, e.getZ());
            }
            float height = e == null ? 1.8f : e.getBbHeight();
            for (EffectDef.Layer layer : a.def.layers()) {
                float p = a.progress(layer, age);
                if (p < 0) {
                    continue;
                }
                int row = Chakra.row(a.tones(layer));
                if (layer.type().equals("ring")) {
                    VertexConsumer vc = buffers.getBuffer(Chakra.GLOW);
                    drewGlow = true;
                    float ease = 1f - (1f - p) * (1f - p);
                    float radius = Math.max(0.2f, layer.size() * ease);
                    ring(vc, pose, (float) (ax - eye.x), (float) (ay + 0.06 - eye.y), (float) (az - eye.z), radius, row,
                            layer.alpha() * (1f - p), 0.12f + 0.2f * (1f - p), a.hashCode() & 0x7FFF);
                } else if (layer.type().equals("glow")) {
                    VertexConsumer vc = buffers.getBuffer(Chakra.GLOW);
                    drewGlow = true;
                    float size = layer.size() * (0.7f + 0.5f * p);
                    billboard(vc, pose, camera, (float) (ax - eye.x), (float) (ay + height * 0.5 - eye.y), (float) (az - eye.z), size, row,
                            Chakra.HALO, 0f, layer.alpha() * (1f - p), a.hashCode() & 0x7FFF);
                }
            }
        }
        if (drewShell) {
            buffers.endBatch(Chakra.SHELL);
        }
        if (drewGlow) {
            buffers.endBatch(Chakra.GLOW);
        }
    }

    /** One tail as a tapered tube along its chain. */
    static void tail(VertexConsumer vc, Matrix4f pose, Matrix3f normal, TailRig rig, int t, float partial, Vec3 eye, float thick,
                     String style, int sides, int row, float alpha, float bubble, int flags, int seed) {
        int n = Math.min(rig.links(), MAX_LINKS);
        for (int s = 0; s <= n; s++) {
            CX[s] = (float) (rig.x(t, s, partial) - eye.x);
            CY[s] = (float) (rig.y(t, s, partial) - eye.y);
            CZ[s] = (float) (rig.z(t, s, partial) - eye.z);
            CR[s] = Math.max(0.01f, thick * TailRig.profile(style, s / (float) n));
        }
        Tubes.draw(vc, pose, normal, CX, CY, CZ, CR, n + 1, sides, row, Chakra.TUBE, bubble, alpha, flags, seed);
    }

    /** A camera-facing square of {@code size} blocks centred on {@code x/y/z} (camera-relative). */
    static void billboard(VertexConsumer vc, Matrix4f pose, Camera camera, float x, float y, float z, float size, int row, int mode,
                          float param, float alpha, int seed) {
        Vector3f left = camera.getLeftVector(), up = camera.getUpVector();
        float h = size / 2;
        float lx = left.x() * h, ly = left.y() * h, lz = left.z() * h;
        float ux = up.x() * h, uy = up.y() * h, uz = up.z() * h;
        Chakra.vertex(vc, pose, null, x + lx - ux, y + ly - uy, z + lz - uz, 0, 1, 0, 0, 1, row, mode, param, alpha, 0, seed);
        Chakra.vertex(vc, pose, null, x - lx - ux, y - ly - uy, z - lz - uz, 1, 1, 0, 0, 1, row, mode, param, alpha, 0, seed);
        Chakra.vertex(vc, pose, null, x - lx + ux, y - ly + uy, z - lz + uz, 1, 0, 0, 0, 1, row, mode, param, alpha, 0, seed);
        Chakra.vertex(vc, pose, null, x + lx + ux, y + ly + uy, z + lz + uz, 0, 0, 0, 0, 1, row, mode, param, alpha, 0, seed);
    }

    /** A flat ring lying on the ground, {@code radius} blocks out, the band {@code width} of the radius. */
    static void ring(VertexConsumer vc, Matrix4f pose, float x, float y, float z, float radius, int row, float alpha, float width, int seed) {
        Chakra.vertex(vc, pose, null, x - radius, y, z - radius, 0, 0, 0, 1, 0, row, Chakra.RING, width, alpha, 0, seed);
        Chakra.vertex(vc, pose, null, x - radius, y, z + radius, 0, 1, 0, 1, 0, row, Chakra.RING, width, alpha, 0, seed);
        Chakra.vertex(vc, pose, null, x + radius, y, z + radius, 1, 1, 0, 1, 0, row, Chakra.RING, width, alpha, 0, seed);
        Chakra.vertex(vc, pose, null, x + radius, y, z - radius, 1, 0, 0, 1, 0, row, Chakra.RING, width, alpha, 0, seed);
    }
}
