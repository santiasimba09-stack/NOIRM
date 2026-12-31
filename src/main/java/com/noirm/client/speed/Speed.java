package com.noirm.client.speed;

import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import com.noirm.speed.SlowWatch;
import com.noirm.speed.SpeedSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * How much detail things far away get (docs/WAVE_SENRIGAN_1.md), and what gives way when a big fight gets heavy. The order is the
 * owner's: first the detail of far ninjas, then far sparks and smoke, then flying rubble; never a jutsu of yours, never how many ninjas there are.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class Speed {
    /** Frames a second the game should never fall under, and when it is well again. */
    private static final float FLOOR = 60f, WELL = 74f;
    /** What an upright view of 70 degrees has in its projection: a spyglass or a zoom key has more. */
    private static final float PLAIN_VIEW = 1.428f;

    /** For the test bench: null as it is, true everybody simple, false everybody whole. */
    public static Boolean force;

    private static float frame = 1f / 60f;
    private static float strain;
    private static long last, lately;
    private static MethodHandle shadows, pack;
    private static boolean lookedForShadows;

    private Speed() {}

    // ---------------------------------------------------------------- how far is far

    /** Whether {@code entity} is far enough to be drawn simply (or only its shadow is being drawn). */
    public static boolean simple(Entity entity) {
        if (force != null) {
            return force;
        }
        Minecraft mc = Minecraft.getInstance();
        if (entity == mc.player) {
            return false;
        }
        Matrix4f view = RenderSystem.getProjectionMatrix();
        if (view.m33() != 0f) { // a flat picture on a screen (or the shader's view from the sun)
            return inShadowPass();
        }
        if (inShadowPass()) {
            return true;
        }
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        float from = simpleFrom() * Math.max(1f, view.m11() / PLAIN_VIEW);
        float tall = Math.max(1f, entity.getBbHeight() / 2f); // somebody huge is still big over there
        from *= tall;
        return entity.distanceToSqr(eye) > from * from;
    }

    /** The distance from which ninjas are drawn simply, in blocks: the level's, less while the game struggles. */
    public static float simpleFrom() {
        return Mth.lerp(Mth.clamp(strain, 0f, 1f), SpeedSettings.level().simple, SpeedSettings.ALWAYS_WHOLE);
    }

    /** The share of small sparks and smoke {@code distance} blocks away that is drawn (1: as made). */
    public static float sparks(double distance) {
        if (distance < SpeedSettings.ALWAYS_WHOLE) {
            return 1f;
        }
        return SpeedSettings.level().sparks * Mth.lerp(Mth.clamp(strain - 1f, 0f, 1f), 1f, 0.2f);
    }

    /** The share of flying rubble that is drawn. */
    public static float rubble() {
        return Mth.lerp(Mth.clamp(strain - 2f, 0f, 1f), 1f, 0.3f);
    }

    /** 0: nothing gives way. 1: far ninjas have; 2: far sparks too; 3: rubble too. */
    public static float strain() {
        return strain;
    }

    /** Frames a second, evened out over about a second. */
    public static float fps() {
        return 1f / frame;
    }

    // ---------------------------------------------------------------- the watch over the frames

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void speedFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            SlowWatch.PICTURE.rest(); // (opening a world is slow, but not a slow moment)
        } else {
            SlowWatch.PICTURE.step();
        }
        long now = System.nanoTime();
        float took = (now - last) / 1e9f;
        last = now;
        if (mc.level == null || mc.isPaused() || mc.screen != null || !mc.isWindowActive() || took <= 0f || took > 1f) {
            lately = now;
            return;
        }
        frame += (took - frame) * Math.min(1f, took * 1.5f);
        if (Rest.resting()) { // few frames on purpose
            lately = now;
            return;
        }
        if (now - lately < 3_000_000_000L) { // (the first seconds after a screen or a pause say nothing)
            return;
        }
        if (!SpeedSettings.giveWay() || SpeedTest.running()) {
            strain = 0f;
            return;
        }
        int cap = mc.options.enableVsync().get() ? 60 : mc.options.framerateLimit().get(); // somebody who asks for 30 has 30
        float floor = Math.min(FLOOR, cap) * 0.93f, well = Math.min(WELL, cap * 0.985f);
        float fps = 1f / frame;
        if (fps < floor) {
            strain = Math.min(3f, strain + took * (fps < floor * 0.7f ? 1f : 0.4f));
        } else if (fps > well) {
            strain = Math.max(0f, strain - took * 0.12f); // back slowly: no flicker between the two
        }
    }

    // ---------------------------------------------------------------- shaders

    /** Whether a shader pack is drawing its shadows right now (Oculus). */
    public static boolean inShadowPass() {
        lookForShaders();
        try {
            return shadows != null && (boolean) shadows.invokeExact();
        } catch (Throwable e) {
            shadows = null;
            return false;
        }
    }

    /** Whether a shader pack draws the world (Oculus). */
    public static boolean shaderPack() {
        lookForShaders();
        try {
            return pack != null && (boolean) pack.invokeExact();
        } catch (Throwable e) {
            pack = null;
            return false;
        }
    }

    private static void lookForShaders() {
        if (lookedForShadows) {
            return;
        }
        lookedForShadows = true;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object it = MethodHandles.publicLookup().findStatic(api, "getInstance", MethodType.methodType(api)).invoke();
            MethodType yes = MethodType.methodType(boolean.class);
            shadows = MethodHandles.publicLookup().findVirtual(api, "isRenderingShadowPass", yes).bindTo(it);
            pack = MethodHandles.publicLookup().findVirtual(api, "isShaderPackInUse", yes).bindTo(it);
        } catch (Throwable e) {
            shadows = pack = null; // no shader mod here
        }
    }
}
