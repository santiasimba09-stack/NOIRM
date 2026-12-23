package com.noirm.client.flow;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.client.SpaceTimeDraw;
import com.noirm.client.impact.SceneCamera;
import com.noirm.combat.HiddenMist;
import com.noirm.network.MistPackets;
import com.noirm.network.MistPackets.View;
import com.noirm.vfx.Vfx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Your share of a Hidden Mist (combat.HiddenMist says what that is): the fog that closes in while you stand in one, its
 * grey bank seen from outside, and the ripples of what you hear, drawn through the fog.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class MistClient {
    /** How far you see in a mist (blocks): blind in it, at home in it, through it, and while a paired scene plays. */
    private static final float BLIND = 5.5f, SIDE = 13f, THROUGH = 40f, SCENE = 16f;
    private static final float[] GREY = {0.74f, 0.77f, 0.83f};
    private static final int RIPPLE_LIFE = 16, MAX_RIPPLES = 96, FOE = 0xB8B0FF, ALLY = 0x90D8C0;
    private static final RenderType LIGHT = RenderType.eyes(SpaceTimeDraw.WHITE);

    private static final class Bank {
        MistPackets.Mist mist;
        long at;

        /** How thick it is now, 0-1. */
        float thick(float partial) {
            float age = mist.age() + (clock - at) + partial, left = mist.left() - (clock - at) - partial;
            float in = mist.rise() == 0 ? 1f : age / mist.rise();
            return Mth.clamp(Math.min(in, left / 20f), 0f, 1f);
        }

        boolean holds(Vec3 p) {
            return p.distanceToSqr(mist.centre()) <= mist.radius() * mist.radius();
        }
    }

    private record Ripple(Vec3 at, float loud, int colour, long born) {}

    private static final Map<Integer, Bank> BANKS = new HashMap<>();
    private static final List<Ripple> RIPPLES = new ArrayList<>();
    private static ClientLevel world;
    private static long clock;
    private static float felt, feltO, far = SIDE;

    private MistClient() {}

    public static void mist(MistPackets.Mist mist) {
        fresh();
        if (mist.left() <= 0) {
            BANKS.remove(mist.id());
            return;
        }
        Bank bank = BANKS.computeIfAbsent(mist.id(), i -> new Bank());
        bank.mist = mist;
        bank.at = clock;
    }

    public static void ripple(MistPackets.Ripple r) {
        fresh();
        if (RIPPLES.size() < MAX_RIPPLES) {
            RIPPLES.add(new Ripple(r.at().add(0, 0.06, 0), r.loud(), r.foe() ? FOE : ALLY, clock));
        }
    }

    /** Whether you have lost {@code entity} in a mist: no lock-on, no health bar, no name. */
    public static boolean hides(Entity entity) {
        Minecraft mc = Minecraft.getInstance();
        if (BANKS.isEmpty() || mc.player == null || entity == mc.player || entity.level() != world
                || entity.distanceToSqr(mc.player) <= HiddenMist.SEE * HiddenMist.SEE) {
            return false;
        }
        for (Bank bank : BANKS.values()) {
            if (bank.mist.view() == View.BLIND && bank.thick(0) >= 0.95f && (bank.holds(mc.player.position()) || bank.holds(entity.position()))) {
                return true;
            }
        }
        return false;
    }

    private static void fresh() {
        ClientLevel level = Minecraft.getInstance().level;
        if (world != level) {
            world = level;
            BANKS.clear();
            RIPPLES.clear();
            felt = feltO = 0;
        }
    }

    @SubscribeEvent
    public static void mistClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        fresh();
        clock++;
        BANKS.values().removeIf(b -> clock - b.at >= b.mist.left());
        RIPPLES.removeIf(r -> clock - r.born >= RIPPLE_LIFE);
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        float thickest = 0f, see = SIDE;
        RandomSource random = mc.level.getRandom();
        for (Bank bank : BANKS.values()) {
            float thick = bank.thick(0);
            if (bank.holds(eye) && thick > thickest) {
                thickest = thick;
                see = switch (bank.mist.view()) {
                    case BLIND -> BLIND;
                    case SIDE -> SIDE;
                    case THROUGH -> THROUGH;
                };
            }
            // the bank itself: slow grey billows, thickest along the ground
            boolean through = bank.mist.view() == View.THROUGH;
            int puffs = Math.round(bank.mist.radius() * (through ? 0.15f : 0.5f) * thick);
            for (int i = 0; i < puffs; i++) {
                double a = random.nextDouble() * Math.PI * 2, r = Math.sqrt(random.nextDouble()) * bank.mist.radius();
                Vec3 at = bank.mist.centre().add(Math.cos(a) * r, random.nextDouble() * random.nextDouble() * 3.5, Math.sin(a) * r);
                if (at.distanceToSqr(eye) > 4) { // never a wall of smoke on the lens
                    mc.level.addParticle(Vfx.smoke(0xC4CCD8, 1.5f, 36), true, at.x, at.y, at.z,
                            (random.nextDouble() - 0.5) * 0.02, 0.003, (random.nextDouble() - 0.5) * 0.02);
                }
            }
        }
        feltO = felt;
        felt += (thickest - felt) * 0.25f;
        if (thickest > 0f) {
            far += ((SceneCamera.playing() ? SCENE : see) - far) * 0.25f;
        }
    }

    private static float felt(double partial) {
        return Mth.lerp((float) partial, feltO, felt);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void mistFog(ViewportEvent.RenderFog event) {
        float k = felt(event.getPartialTick());
        if (k < 0.01f) {
            return;
        }
        float end = Math.min(event.getFarPlaneDistance(), Mth.lerp((float) Math.sqrt(k), Math.min(64f, event.getFarPlaneDistance()), far));
        event.setFarPlaneDistance(end);
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), event.getMode() == FogRenderer.FogMode.FOG_SKY ? 0f : end * 0.15f));
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void mistColour(ViewportEvent.ComputeFogColor event) {
        float k = felt(event.getPartialTick());
        if (k < 0.01f || world == null) {
            return;
        }
        float day = 0.25f + 0.75f * Mth.clamp(Mth.cos(world.getTimeOfDay((float) event.getPartialTick()) * Mth.TWO_PI) * 2f + 0.5f, 0f, 1f);
        event.setRed(Mth.lerp(k, event.getRed(), GREY[0] * day));
        event.setGreen(Mth.lerp(k, event.getGreen(), GREY[1] * day));
        event.setBlue(Mth.lerp(k, event.getBlue(), GREY[2] * day));
    }

    /** The ripples: rings opening on the ground, the louder the wider, drawn as if the fog weren't there. */
    @SubscribeEvent
    public static void ripples(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || RIPPLES.isEmpty() || mc.level != world) {
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(LIGHT);
        boolean blind = com.noirm.client.eyes.ClientEyeArts.blindLevel() > 0; // with nothing else to go by, they stand out more
        for (Ripple ripple : RIPPLES) {
            for (int ring = 0; ring < 2; ring++) {
                float t = (clock - ripple.born + event.getPartialTick() - ring * 4) / (RIPPLE_LIFE - 4);
                if (t <= 0f || t >= 1f) {
                    continue;
                }
                double r = 0.15 + (0.5 + 1.5 * ripple.loud) * (1 - (1 - t) * (1 - t)), w = (0.05 + 0.05 * ripple.loud) * (blind ? 1.7 : 1);
                int c = scaled(ripple.colour, (1 - t) * Math.min(1f, (blind ? 0.45f : 0.15f) + ripple.loud) * (ring == 0 ? 1f : 0.6f));
                Vec3 at = ripple.at.subtract(cam);
                int steps = 28;
                for (int i = 0; i < steps; i++) {
                    double a = i * Math.PI * 2 / steps, b = (i + 1) * Math.PI * 2 / steps;
                    Vec3 da = new Vec3(Math.cos(a), 0, Math.sin(a)), db = new Vec3(Math.cos(b), 0, Math.sin(b));
                    Vec3[] quad = {at.add(da.scale(r)), at.add(da.scale(r + w)), at.add(db.scale(r + w)), at.add(db.scale(r))};
                    for (int k = 0; k < 8; k++) { // both faces
                        Vec3 p = quad[k < 4 ? k : 7 - k];
                        out.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, 255).uv(0.5f, 0.5f)
                                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(n, 0f, 1f, 0f).endVertex();
                    }
                }
            }
        }
        float start = RenderSystem.getShaderFogStart(), end = RenderSystem.getShaderFogEnd();
        FogRenderer.setupNoFog();
        buffers.endBatch(LIGHT);
        RenderSystem.setShaderFogStart(start);
        RenderSystem.setShaderFogEnd(end);
    }

    private static int scaled(int rgb, float k) {
        return (int) ((rgb >> 16 & 0xFF) * k) << 16 | (int) ((rgb >> 8 & 0xFF) * k) << 8 | (int) ((rgb & 0xFF) * k);
    }
}
