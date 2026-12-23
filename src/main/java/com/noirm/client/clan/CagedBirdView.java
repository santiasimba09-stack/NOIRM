package com.noirm.client.clan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.Noirm;
import com.noirm.clanlife.CagedSeal;
import com.noirm.clanlife.ClanPackets;
import com.noirm.client.eyes.EyeVolume;
import com.noirm.client.heart.FlameArt;
import com.noirm.impact.FeelSettings;
import com.noirm.sound.NoirmSounds;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The caged bird, seen by the one who carries it and by everyone near (docs/WAVE_BOTH_EYES.md "Hyūga life"). The knees give
 * way, someone stands over you, a hand comes down over your forehead and shuts out the light. Then only the mark, drawn on
 * the inside of your eyes, and a note that won't stop. The other two scenes are the same dark: the day it was put there, and
 * the day it comes off.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class CagedBirdView {
    /** Its light: a sick green, white where it is hottest; and the clear blue it leaves with. */
    private static final int GREEN = 0x4FD68A, PALE = 0xE4FFF0, DEEP = 0x0C3A26, FREE = 0xBFD8FF;
    /** The one who feels it (ms): the fall, the face above, the hand, the dark, the look from outside, your own eyes again. */
    private static final int KNEES = 640, HAND = 1250, SHUTS = 2050, OUTSIDE = 3450, BACK = 4750;
    private static final int[] PULSES = {2530, 3250, 3970};
    private static final float EYE = 1.62f;

    private record Shown(CagedSeal.Kind kind, int by, long since, int length) {
        float at(long now) {
            return (now - since) / (float) length;
        }
    }

    private static final Int2ObjectOpenHashMap<Shown> SHOWN = new Int2ObjectOpenHashMap<>();
    private static Shown mine;
    private static Component[] words = {};
    private static Lens lens;
    private static CameraType before;
    private static float fromYaw, fromPitch;
    private static int struck;

    private static final class Lens extends Marker {
        Lens(ClientLevel level) {
            super(EntityType.MARKER, level);
        }

        @Override
        protected float getEyeHeight(Pose pose, EntityDimensions dimensions) {
            return EYE;
        }
    }

    private CagedBirdView() {}

    private static long now() {
        return System.currentTimeMillis();
    }

    public static void accept(ClanPackets.Seal packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        Shown shown = new Shown(packet.kind(), packet.by(), now(), packet.ticks() * 50);
        SHOWN.put(packet.victim(), shown);
        if (packet.victim() != mc.player.getId() || packet.ticks() < CagedSeal.SCENE) {
            return;
        }
        release();
        mine = shown;
        words = packet.words().toArray(new Component[0]);
        struck = 0;
        fromYaw = mc.player.getYRot();
        fromPitch = mc.player.getXRot();
        if (FeelSettings.sceneCamera() && mc.getCameraEntity() == mc.player && !mc.player.isSleeping() && shown.kind == CagedSeal.Kind.CLOSES) {
            lens = new Lens(mc.level);
            before = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            aim(mc, 1f, 0);
            mc.setCameraEntity(lens);
        }
        if (shown.kind == CagedSeal.Kind.BURNS) {
            play(NoirmSounds.SEAL_OPENS.get(), 1f, 1f);
        }
    }

    private static void play(net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        LocalPlayer me = Minecraft.getInstance().player;
        if (me != null) {
            me.playSound(sound, volume * EyeVolume.scale(), pitch);
        }
    }

    private static void release() {
        Minecraft mc = Minecraft.getInstance();
        if (lens != null) {
            if (mc.getCameraEntity() == lens && mc.player != null) {
                mc.setCameraEntity(mc.player);
            }
            if (before != null) {
                mc.options.setCameraType(before);
            }
        }
        lens = null;
        before = null;
    }

    // ================================================================ what a body does

    private static Shown of(int entity) {
        Shown s = SHOWN.isEmpty() ? null : SHOWN.get(entity);
        if (s != null && s.at(now()) >= 1f) {
            SHOWN.remove(entity);
            return null;
        }
        return s;
    }

    /** Is this body on its knees under the mark? */
    public static boolean kneels(int entity) {
        Shown s = of(entity);
        return s != null && s.kind != CagedSeal.Kind.GIVEN;
    }

    /** …with both hands on its head: once the other hand is gone, or when there never was one (it closes from afar). */
    public static boolean holdsHead(int entity) {
        Shown s = of(entity);
        return s != null && s.kind == CagedSeal.Kind.CLOSES && s.at(now()) > 0.12f && (s.by < 0 || s.at(now()) > 0.88f);
    }

    /** The mark burning through whatever is worn over it. {@code stack} is in the head's space. */
    public static void forehead(PoseStack stack, MultiBufferSource buffers, LivingEntity entity) {
        Shown s = of(entity.getId());
        if (s == null) {
            return;
        }
        float t = s.at(now()), alpha = Mth.clamp(Math.min(t * 7f, (1 - t) * 4f), 0, 1) * (0.75f + 0.25f * Mth.sin(now() * 0.02f));
        int colour = s.kind == CagedSeal.Kind.BURNS ? FREE : GREEN;
        var out = buffers.getBuffer(RenderType.lightning());
        for (int glow = 0; glow < 3; glow++) {
            BirdMark.face(stack.last().pose(), out, 0, -6.1f, -4.62f - glow * 0.03f, 1.35f + glow * 0.16f, 1f, glow == 0 ? PALE : colour, alpha * (glow == 0 ? 0.9f : 0.35f));
        }
    }

    // ================================================================ the camera of the one it happens to

    private static long age() {
        return mine == null ? Long.MAX_VALUE : now() - mine.since;
    }

    public static boolean playing() {
        return mine != null && age() < mine.length;
    }

    private static void aim(Minecraft mc, float partial, long t) {
        LocalPlayer me = mc.player;
        Entity by = mc.level.getEntity(mine.by);
        Vec3 feet = me.getPosition(partial);
        Vec3 at;
        Vec3 look;
        if (t >= OUTSIDE && t < BACK) { // from outside: who kneels, who stands
            Vec3 other = by == null ? feet.add(Vec3.directionFromRotation(0, fromYaw)) : by.getPosition(partial);
            Vec3 mid = feet.add(other).scale(0.5).add(0, 1.05, 0), along = other.subtract(feet).multiply(1, 0, 1).normalize();
            float u = (t - OUTSIDE) / (float) (BACK - OUTSIDE);
            Vec3 aside = along.yRot(Mth.HALF_PI + 0.28f - 0.16f * u);
            double far = 2.65 - 0.35 * u;
            HitResult wall = mc.level.clip(new ClipContext(mid, mid.add(aside.scale(far + 0.2)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, me));
            if (wall.getType() != HitResult.Type.MISS) {
                HitResult over = mc.level.clip(new ClipContext(mid, mid.subtract(aside.scale(far + 0.2)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, me));
                if (over.getType() == HitResult.Type.MISS || over.getLocation().distanceTo(mid) > wall.getLocation().distanceTo(mid)) {
                    aside = aside.scale(-1);
                    wall = over;
                }
                far = wall.getType() == HitResult.Type.MISS ? far : Math.max(1.1, wall.getLocation().distanceTo(mid) - 0.2);
            }
            at = mid.add(aside.scale(far)).add(0, -0.12, 0);
            look = mid.subtract(at);
        } else { // your own eyes: the knees go, then you look up
            float fall = Mth.clamp(t / (float) KNEES, 0, 1), down = fall * fall;
            float jolt = t > KNEES ? (float) Math.exp(-(t - KNEES) / 130f) * Mth.sin((t - KNEES) * 0.035f) * 0.09f : 0;
            double high = Mth.lerp(down, me.getEyeHeight(), 1.02) - jolt;
            float up = Mth.clamp((t - KNEES - 180) / 520f, 0, 1);
            up = up * up * (3 - 2 * up);
            Vec3 face = by == null ? null : by.getPosition(partial).add(0, by.getBbHeight() * 0.86, 0).subtract(feet.add(0, 1.02, 0));
            float yaw = face == null ? fromYaw : (float) Math.toDegrees(Math.atan2(-face.x, face.z));
            float pitch = face == null ? -14 : (float) -Math.toDegrees(Math.atan2(face.y, face.horizontalDistance())) * 0.8f;
            float low = 48 * down;
            float turn = Mth.clamp(t / 420f, 0, 1);
            if (turn >= 1 && face != null) { // the body turns too, so whoever looks on sees you kneel to them
                me.setYRot(yaw);
                me.yRotO = yaw;
                me.setYBodyRot(yaw);
                me.setYHeadRot(yaw);
            }
            Vec3 way = Vec3.directionFromRotation(Mth.lerp(up, Mth.lerp(turn, fromPitch, low), pitch), Mth.rotLerp(turn, fromYaw, yaw));
            at = feet.add(0, high, 0).add(Vec3.directionFromRotation(0, yaw).scale(0.12 - 0.17 * down)); // back a little: the hand comes close
            look = way;
        }
        lens.setPos(at.x, at.y - EYE, at.z);
        lens.xo = lens.xOld = lens.getX();
        lens.yo = lens.yOld = lens.getY();
        lens.zo = lens.zOld = lens.getZ();
        lens.setYRot((float) Math.toDegrees(Math.atan2(-look.x, look.z)));
        lens.setXRot((float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())));
        lens.yRotO = lens.getYRot();
        lens.xRotO = lens.getXRot();
    }

    @SubscribeEvent
    public static void cagedFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || mine == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        long t = age();
        if (mc.player == null || mc.level == null || !mc.player.isAlive() || t >= mine.length || lens != null && lens.level() != mc.level) {
            release();
            mine = null;
            return;
        }
        if (mine.kind == CagedSeal.Kind.CLOSES) {
            beat(t, 0, KNEES, () -> play(SoundEvents.PLAYER_BIG_FALL, 0.8f, 0.7f));
            beat(t, 1, SHUTS - 420, () -> play(NoirmSounds.SEAL_CLOSES.get(), 1.2f, 1f));
        } else if (mine.kind == CagedSeal.Kind.GIVEN) {
            beat(t, 0, 200, () -> play(SoundEvents.WARDEN_HEARTBEAT, 1f, 0.6f));
            beat(t, 1, 1900, () -> play(SoundEvents.WARDEN_HEARTBEAT, 1f, 0.6f));
            beat(t, 2, givenShuts() - 420, () -> play(NoirmSounds.SEAL_CLOSES.get(), 1.2f, 0.94f));
        }
        if (lens != null) {
            if (t >= BACK) {
                release();
            } else if (mc.getCameraEntity() == lens) {
                aim(mc, event.renderTickTime, t);
            }
        }
    }

    private static void beat(long t, int index, int at, Runnable what) {
        if (struck == index && t >= at) {
            struck++;
            what.run();
        }
    }

    @SubscribeEvent
    public static void cagedHud(RenderGuiOverlayEvent.Pre event) {
        if (playing()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void cagedHand(RenderHandEvent event) {
        if (lens != null) {
            event.setCanceled(true);
        }
    }

    /** Through your own eyes you don't see your own back. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void cagedBody(RenderPlayerEvent.Pre event) {
        if (lens != null && event.getEntity() == Minecraft.getInstance().player && (age() < OUTSIDE || age() >= BACK)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void cagedLeft(ClientPlayerNetworkEvent.LoggingOut event) {
        SHOWN.clear();
        release();
        mine = null;
    }

    // ================================================================ the dark

    @SubscribeEvent
    public static void cagedDraw(RenderGuiEvent.Post event) {
        if (!playing()) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        switch (mine.kind) {
            case CLOSES -> closes(g, w, h, age());
            case GIVEN -> given(g, w, h, age());
            case BURNS -> burns(g, w, h, age());
        }
        g.pose().popPose();
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static void dark(GuiGraphics g, int w, int h, float a) {
        if (a > 0.004f) {
            g.fill(0, 0, w, h, (int) (255 * Mth.clamp(a, 0, 1)) << 24);
        }
    }

    /** The edges of the sight going, {@code much} 0 (nothing) to 1 (a hole the size of a coin). */
    private static void closeIn(GuiGraphics g, int w, int h, float much, int colour) {
        if (much <= 0) {
            return;
        }
        BirdMark.Batch b = new BirdMark.Batch(g, false);
        float open = Mth.lerp(much, 0.95f, 0.1f), soft = Mth.lerp(much, 0.9f, 0.42f), rx = w * 0.6f, ry = h * 0.75f;
        for (int i = 0; i < 48; i++) {
            float p = Mth.TWO_PI * i / 48, q = Mth.TWO_PI * (i + 1) / 48;
            float cp = Mth.cos(p), sp = Mth.sin(p), cq = Mth.cos(q), sq = Mth.sin(q), a = Math.min(1f, much * 1.6f);
            for (int k = 0; k < 4; k++) {
                float r0 = open + soft * k / 4f, r1 = open + soft * (k + 1) / 4f, a0 = a * k * k / 16f, a1 = a * (k + 1) * (k + 1) / 16f;
                b.quad(w / 2f + cp * rx * r0, h / 2f + sp * ry * r0, w / 2f + cp * rx * r1, h / 2f + sp * ry * r1, w / 2f + cq * rx * r1, h / 2f + sq * ry * r1,
                        w / 2f + cq * rx * r0, h / 2f + sq * ry * r0, colour, a0, a1, a1, a0);
            }
            float r1 = open + soft;
            b.quad(w / 2f + cp * rx * r1, h / 2f + sp * ry * r1, w / 2f + cp * rx * 4, h / 2f + sp * ry * 4, w / 2f + cq * rx * 4, h / 2f + sq * ry * 4,
                    w / 2f + cq * rx * r1, h / 2f + sq * ry * r1, colour, a, a, a, a);
        }
        b.end();
    }

    /** Fingers (x of the root, x of the tip, how far up), as parts of the hand's width. */
    private static final float[][] FINGERS = {{-0.33f, -0.52f, -0.98f, 0.115f}, {-0.12f, -0.17f, -1.2f, 0.125f}, {0.1f, 0.15f, -1.17f, 0.125f}, {0.31f, 0.46f, -0.95f, 0.115f}};

    /** An open palm coming at you, black against whatever light there is; {@code size}: half a hand's width in pixels. */
    private static void hand(GuiGraphics g, float cx, float cy, float size, float alpha, float rim) {
        for (int pass = 0; pass < 2; pass++) {
            boolean light = pass == 0;
            BirdMark.Batch b = new BirdMark.Batch(g, light);
            float wide = light ? 0.05f : 0, soft = size * (light ? 0.2f : 0.015f), a = light ? rim * 0.5f : alpha;
            int colour = light ? GREEN : 0x050807;
            for (float[] f : FINGERS) {
                float mx = (f[0] + f[1]) / 2 * 1.02f, my = f[2] * 0.55f, r = f[3] + wide;
                b.limb(cx + f[0] * size, cy - 0.1f * size, r * 1.1f * size, cx + mx * size, cy + my * size, r * size, colour, a, soft);
                b.limb(cx + mx * size, cy + my * size, r * size, cx + f[1] * size, cy + f[2] * size, r * 0.8f * size, colour, a, soft);
            }
            b.limb(cx + 0.3f * size, cy + 0.42f * size, (0.2f + wide) * size, cx + 0.66f * size, cy + 0.04f * size, (0.14f + wide) * size, colour, a, soft);
            b.limb(cx + 0.66f * size, cy + 0.04f * size, (0.14f + wide) * size, cx + 0.86f * size, cy - 0.3f * size, (0.1f + wide) * size, colour, a, soft);
            for (float y = -0.02f; y < 0.6f; y += 0.2f) {
                b.limb(cx - 0.2f * size, cy + y * size, (0.27f + wide) * size, cx + 0.2f * size, cy + y * size, (0.27f + wide) * size, colour, a, soft);
            }
            b.limb(cx, cy + 0.6f * size, (0.3f + wide) * size, cx + 0.03f * size, cy + 2.6f * size, (0.42f + wide) * size, colour, a, soft);
            b.end();
        }
        // the lines of the palm, only just there
        BirdMark.Batch b = new BirdMark.Batch(g, false);
        float[][] lines = {{-0.4f, 0.1f, 0.1f, -0.02f, 0.38f, -0.1f}, {-0.42f, 0.26f, -0.05f, 0.14f, 0.3f, 0.2f}, {0.36f, 0.02f, -0.02f, 0.12f, -0.04f, 0.6f}};
        for (float[] l : lines) {
            for (int i = 0; i < 8; i++) {
                float t0 = i / 8f, t1 = (i + 1) / 8f;
                b.limb(cx + bend(l[0], l[2], l[4], t0) * size, cy + bend(l[1], l[3], l[5], t0) * size, size * 0.012f, cx + bend(l[0], l[2], l[4], t1) * size, cy + bend(l[1], l[3], l[5], t1) * size,
                        size * 0.012f, 0x23483A, alpha * 0.8f, size * 0.01f);
            }
        }
        b.end();
    }

    private static float bend(float a, float c, float b, float t) {
        return (1 - t) * (1 - t) * a + 2 * t * (1 - t) * c + t * t * b;
    }

    /** The mark burnt into the dark: black ink over its own light. {@code pulse}: 0-1, a beat of it. */
    private static void burning(GuiGraphics g, float cx, float cy, float size, float progress, float pulse, float alpha, int colour) {
        float shake = pulse * size * 0.05f;
        cx += Mth.sin(now() * 0.13f) * shake;
        cy += Mth.cos(now() * 0.17f) * shake;
        size *= 1 + 0.07f * pulse;
        FlameArt.light(g, cx, cy, size * (1.9f + 0.6f * pulse), 1f, DEEP, alpha * (0.6f + 0.4f * pulse) * progress, true);
        BirdMark.screen(g, cx, cy, size, progress, size * 0.16f, colour, alpha * (0.4f + 0.5f * pulse), size * (0.16f + 0.16f * pulse), true);
        BirdMark.screen(g, cx, cy, size, progress, size * 0.13f, colour, alpha, size * 0.015f, false);
        BirdMark.screen(g, cx, cy, size, progress, size * 0.05f, PALE, alpha * (0.55f + 0.45f * pulse), size * 0.03f, true);
    }

    /** Splinters of light shooting out from behind the eyes. */
    private static void splinters(GuiGraphics g, float cx, float cy, float from, float to, float alpha, int seed) {
        BirdMark.Batch b = new BirdMark.Batch(g, true);
        for (int i = 0; i < 26; i++) {
            float a = i * 2.399f + seed * 1.7f, k = Mth.frac(Mth.sin(i * 91.7f + seed * 13.1f) * 437.5f), in = from * (0.7f + 0.6f * k), out = in + (to - from) * (0.35f + 0.9f * k);
            float x0 = cx + Mth.cos(a) * in, y0 = cy + Mth.sin(a) * in, bent = a + 0.09f * (k - 0.5f);
            b.limb(x0, y0, 0.6f + 1.6f * k, cx + Mth.cos(bent) * out, cy + Mth.sin(bent) * out, 0.1f, PALE, alpha * (0.35f + 0.65f * k), 1.6f);
        }
        b.end();
    }

    private static float pulse(long t, int[] at) {
        float most = 0;
        for (int p : at) {
            if (t >= p) {
                most = Math.max(most, (float) Math.exp(-(t - p) / 170f));
            }
        }
        return most;
    }

    private static void closes(GuiGraphics g, int w, int h, long t) {
        float pulse = pulse(t, PULSES);
        if (t < 170) {
            dark(g, w, h, 1 - t / 170f); // (whoever does it stands in front of you now)
        }
        if (t < SHUTS) {
            closeIn(g, w, h, 0.25f + 0.55f * ease((t - 200) / 1700f), 0x020403);
            if (t > HAND) {
                float u = (t - HAND) / (float) (SHUTS - HAND), near = u * u * u;
                hand(g, w / 2f, h * (0.62f - 0.1f * u), h * (0.13f + 1.5f * near), Mth.clamp(u * 4f, 0, 1), 1 - near);
            }
            dark(g, w, h, ease((t - SHUTS + 160) / 160f));
        } else if (t < OUTSIDE) {
            dark(g, w, h, 1);
            burning(g, w / 2f, h * 0.46f, h * 0.27f, Mth.clamp((t - SHUTS - 60) / 620f, 0, 1), pulse, Mth.clamp((OUTSIDE - t) / 120f, 0, 1), GREEN);
            for (int i = 0; i < PULSES.length; i++) {
                float s = (t - PULSES[i]) / 420f;
                if (s > 0 && s < 1) {
                    splinters(g, w / 2f, h * 0.46f, h * (0.2f + 0.5f * s), h * (0.4f + 1.1f * s), (1 - s) * (1 - s), i);
                }
            }
        } else if (t < BACK) {
            float bar = h * 0.13f;
            g.fill(0, 0, w, h, 0x66000A06);
            closeIn(g, w, h, 0.34f + 0.12f * pulse, 0x020403);
            g.fill(0, 0, w, Math.round(bar), 0xFF000000);
            g.fill(0, Math.round(h - bar), w, h, 0xFF000000);
            if (FeelSettings.flashes()) {
                g.fill(0, 0, w, h, (int) (130 * pulse) << 24 | 0xD8FFE8);
            }
            dark(g, w, h, Math.max(1 - (t - OUTSIDE) / 90f, ease((t - BACK + 220) / 220f)));
        } else { // your own eyes, opening twice before they stay open
            float u = (t - BACK) / (float) (mine.length - BACK);
            float open = u < 0.22f ? ease(u / 0.22f) * 0.45f : u < 0.4f ? 0.45f * (1 - ease((u - 0.22f) / 0.18f)) : ease((u - 0.4f) / 0.6f);
            int lid = Math.round(h * 0.5f * (1 - open));
            g.fill(0, 0, w, lid, 0xFF000000);
            g.fill(0, h - lid, w, h, 0xFF000000);
            closeIn(g, w, h, 0.6f * (1 - u), 0x020403);
            BirdMark.screen(g, w / 2f, h * 0.46f, h * 0.27f, 1f, h * 0.03f, GREEN, 0.35f * (1 - u) * (1 - u), h * 0.03f, true);
        }
        sentences(g, w, h, t, OUTSIDE + 100, BACK - 100);
    }

    /** When the brush is done with the mark of the day it was given, and it shuts. */
    private static int givenShuts() {
        return Math.round(mine.length * 0.72f);
    }

    /** The day it was put there: nothing but a brush, and what was said. */
    private static void given(GuiGraphics g, int w, int h, long t) {
        int shuts = givenShuts();
        float in = ease(t / 700f), out = ease((mine.length - t) / 900f), pulse = pulse(t, new int[] {shuts, shuts + 720});
        dark(g, w, h, in * out);
        float size = h * 0.25f, cx = w / 2f, cy = h * 0.42f, p = Mth.clamp((t - 900) / (float) (shuts - 1300), 0, 1);
        if (t < shuts) {
            // wet ink, black on the skin a lamp lights, a hand that doesn't hurry
            float lamp = in * (0.92f + 0.05f * Mth.sin(t * 0.011f) + 0.03f * Mth.sin(t * 0.037f));
            FlameArt.light(g, cx, cy, h * 0.72f, 1f, 0x4A3A2C, lamp * 0.8f, true);
            FlameArt.light(g, cx - h * 0.05f, cy - h * 0.06f, h * 0.44f, 0.95f, 0x9A7A5C, lamp * 0.75f, true);
            BirdMark.screen(g, cx, cy, size, p, size * 0.15f, 0x05140D, in, size * 0.025f, false);
            int s = Math.min(BirdMark.STROKES - 1, (int) (p * BirdMark.STROKES));
            float at = BirdMark.stands(s, p);
            if (p > 0) { // still wet where the brush has just been
                BirdMark.Batch b = new BirdMark.Batch(g, true);
                float lx = 0, ly = 0;
                int last = -1;
                for (float back = 0; back < 1.6f; back += 0.04f) {
                    float q = p * BirdMark.STROKES - back;
                    int ws = Math.min(BirdMark.STROKES - 1, (int) q);
                    if (q <= 0) {
                        break;
                    }
                    float wx = cx + BirdMark.x(ws, q - ws) * size - size * 0.02f, wy = cy + BirdMark.y(ws, q - ws) * size - size * 0.02f;
                    if (ws == last) {
                        b.limb(lx, ly, size * 0.008f, wx, wy, size * 0.008f, 0x9FE8C8, 0.2f * (1 - back / 1.6f) * in, size * 0.02f);
                    }
                    lx = wx;
                    ly = wy;
                    last = ws;
                }
                b.end();
            }
            float lifts = ease((p - 0.985f) / 0.015f) + ease((t - (shuts - 380)) / 380f);
            if (p > 0) {
                brush(g, cx + BirdMark.x(s, at) * size + size * 0.5f * lifts, cy + BirdMark.y(s, at) * size - size * 1.4f * lifts, size, in * Mth.clamp(p * 40f, 0, 1));
            }
        } else {
            burning(g, cx, cy, size, 1f, pulse, out, GREEN);
            float s = (t - shuts) / 420f;
            if (s < 1) {
                splinters(g, cx, cy, h * (0.2f + 0.5f * s), h * (0.4f + 1.1f * s), (1 - s) * (1 - s), 5);
                if (FeelSettings.flashes()) {
                    g.fill(0, 0, w, h, (int) (150 * (1 - s) * (1 - s)) << 24 | 0xD8FFE8);
                }
            }
        }
        sentences(g, w, h, t, 700, Math.round(mine.length - 700));
    }

    /** A brush held upright between three fingers, its tip at {@code x}, {@code y}. */
    private static void brush(GuiGraphics g, float x, float y, float size, float alpha) {
        BirdMark.Batch b = new BirdMark.Batch(g, false);
        float dx = 0.3f, dy = -0.954f; // how it leans
        b.limb(x + 0.05f * size, y + 0.05f * size, size * 0.06f, x + (dx * 1.3f + 0.25f) * size, y + dy * 1.0f * size, size * 0.1f, 0x000000, alpha * 0.28f, size * 0.1f); // its shadow
        for (int i = 0; i < 5; i++) { // bristles: a point that swells and narrows into the ferrule
            float k0 = i / 5f, k1 = (i + 1) / 5f, r0 = 0.012f + 0.075f * Mth.sin(k0 * 2.2f), r1 = 0.012f + 0.075f * Mth.sin(k1 * 2.2f);
            b.limb(x + dx * 0.3f * k0 * size, y + dy * 0.3f * k0 * size, r0 * size, x + dx * 0.3f * k1 * size, y + dy * 0.3f * k1 * size, r1 * size, i < 3 ? 0x06140E : 0x1C1712, alpha, 0.7f);
        }
        b.limb(x + dx * 0.31f * size, y + dy * 0.31f * size, size * 0.062f, x + dx * 0.42f * size, y + dy * 0.42f * size, size * 0.056f, 0x8A6A34, alpha, 0.7f);
        b.limb(x + dx * 0.45f * size, y + dy * 0.45f * size, size * 0.05f, x + dx * 3.4f * size, y + dy * 3.4f * size, size * 0.055f, 0x3A2418, alpha, 0.7f);
        b.limb(x + (dx * 0.5f - 0.018f) * size, y + dy * 0.5f * size, size * 0.012f, x + (dx * 3.4f - 0.018f) * size, y + dy * 3.4f * size, size * 0.012f, 0x7A5638, alpha * 0.8f, 1f);
        // the hand: a sleeve in the dark, and the fingers that close round the shaft
        float hx = x + dx * 1.18f * size, hy = y + dy * 1.18f * size;
        int skin = 0x6E5038, shade = 0x3E2C20;
        b.limb(hx + 0.62f * size, hy - 0.1f * size, 0.3f * size, hx + 2.6f * size, hy - 0.9f * size, 0.62f * size, 0x15181A, alpha, size * 0.02f);
        b.limb(hx + 0.42f * size, hy - 0.1f * size, 0.22f * size, hx + 0.72f * size, hy - 0.18f * size, 0.21f * size, shade, alpha, size * 0.02f);
        for (int i = 0; i < 3; i++) {
            float fy = hy + (0.16f - 0.19f * i) * size, kx = hx + (0.26f + 0.03f * i) * size;
            b.limb(hx + 0.5f * size, fy - 0.03f * size, 0.105f * size, kx, fy - 0.1f * size, 0.1f * size, shade, alpha, 1f);
            b.limb(kx, fy - 0.1f * size, 0.092f * size, hx - 0.07f * size, fy + 0.03f * size, 0.07f * size, skin, alpha, 1f);
        }
        b.limb(hx + 0.4f * size, hy + 0.24f * size, 0.1f * size, hx + 0.02f * size, hy + 0.3f * size, 0.075f * size, skin, alpha, 1f);
        b.end();
    }

    /** The day it comes off: the light turns clear, the strokes let go of each other, and the bird isn't in there any more. */
    private static void burns(GuiGraphics g, int w, int h, long t) {
        float u = t / (float) mine.length, in = ease(t / 500f), out = ease((mine.length - t) / 1100f), cx = w / 2f, cy = h * 0.44f, size = h * 0.26f;
        dark(g, w, h, 0.94f * in * out);
        float breaks = 1150, gone = Mth.clamp((t - breaks) / (mine.length - breaks - 500), 0, 1);
        int colour = gone > 0 ? FREE : GREEN;
        FlameArt.light(g, cx, cy, h * (0.4f + 0.9f * gone), 1f, gone > 0 ? 0x5A78B8 : DEEP, in * out * (0.7f + 0.3f * Mth.sin(t * 0.01f)), true);
        if (gone <= 0) {
            burning(g, cx, cy, size, 1f, t / breaks, in, colour);
        } else {
            for (int pass = 0; pass < 2; pass++) {
                BirdMark.Batch b = new BirdMark.Batch(g, pass == 0);
                for (int s = 0; s < BirdMark.STROKES; s++) {
                    if (s >= 3 && s <= 5) {
                        continue; // the bird itself
                    }
                    int pieces = s < 2 || s > 5 ? 6 : 2;
                    for (int k = 0; k < pieces; k++) {
                        float seed = Mth.frac(Mth.sin(s * 37.1f + k * 71.3f) * 951.1f), late = Mth.clamp(gone * 1.5f - 0.3f * seed, 0, 1);
                        float mx = BirdMark.x(s, (k + 0.5f) / pieces), drift = size * late * (0.5f + 0.9f * seed);
                        float px = cx + (mx + 0.2f * (seed - 0.5f)) * drift * 1.1f + Mth.sin(t * 0.0021f + seed * 9) * late * size * 0.16f;
                        float py = cy + late * late * size * (1.1f + seed) - late * size * 0.25f;
                        BirdMark.stroke(b, s, k / (float) pieces, (k + 1) / (float) pieces, px, py, size, late * (seed - 0.5f) * 5f, size * (pass == 0 ? 0.13f : 0.07f), pass == 0 ? FREE : 0xF4F8FF,
                                (1 - late) * out * (pass == 0 ? 0.5f : 0.95f), size * 0.04f);
                    }
                }
                b.end();
            }
            bird(g, cx, cy, size, t, gone, out);
        }
        if (Math.abs(t - breaks) < 160 && FeelSettings.flashes()) {
            g.fill(0, 0, w, h, (int) (200 * (1 - Math.abs(t - breaks) / 160f)) << 24 | 0xF0F6FF);
        }
        sentences(g, w, h, t, Math.round(breaks + 500), mine.length - 500);
    }

    /** It beats its wings a few times, unsure of them, and goes up and away. */
    private static void bird(GuiGraphics g, float cx, float cy, float size, long t, float gone, float alpha) {
        float up = gone * gone, x = cx + Mth.sin(gone * 5f) * size * 0.35f + up * size * 1.4f, y = cy - up * size * 3.4f, s = size * (1 - 0.45f * gone);
        float flap = Mth.sin(t * 0.021f) * (0.35f + 0.65f * Math.min(1, gone * 3));
        for (int pass = 0; pass < 2; pass++) {
            BirdMark.Batch b = new BirdMark.Batch(g, pass == 0);
            float wide = pass == 0 ? 0.1f : 0.045f;
            for (int side = -1; side <= 1; side += 2) {
                float px = x, py = y + 0.1f * s;
                for (int i = 1; i <= 8; i++) {
                    float k = i / 8f, qx = x + side * s * 0.62f * k, qy = y + 0.1f * s - s * (0.42f * Mth.sin(k * 2.2f) * flap + 0.12f * k);
                    b.limb(px, py, wide * s * (1.1f - 0.85f * (k - 0.125f)), qx, qy, wide * s * (1.1f - 0.85f * k), pass == 0 ? FREE : 0xFFFFFF, alpha * (pass == 0 ? 0.4f : 1f), s * 0.03f);
                    px = qx;
                    py = qy;
                }
            }
            b.limb(x, y + 0.02f * s, wide * s * 1.3f, x, y + 0.42f * s, wide * s * 0.4f, pass == 0 ? FREE : 0xFFFFFF, alpha * (pass == 0 ? 0.4f : 1f), s * 0.03f);
            b.end();
        }
    }

    /** What is said, one line after the other, low on the screen. */
    private static void sentences(GuiGraphics g, int w, int h, long t, int from, int to) {
        if (words.length == 0 || t < from || t > to) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        float each = (to - from) / (float) words.length;
        int i = Math.min(words.length - 1, (int) ((t - from) / each));
        float local = (t - from) - i * each, a = Mth.clamp(Math.min(local / 260f, (each - local) / 260f), 0, 1);
        if (a < 0.03f) {
            return;
        }
        int y = Math.round(h * 0.8f);
        for (FormattedCharSequence line : font.split(words[i], Math.min(w - 60, 320))) {
            g.drawString(font, line, (w - font.width(line)) / 2, y, (int) (a * 255) << 24 | (mine.kind == CagedSeal.Kind.BURNS ? 0xEAF2FF : 0xC4D8CC), true);
            y += 12;
        }
    }
}
