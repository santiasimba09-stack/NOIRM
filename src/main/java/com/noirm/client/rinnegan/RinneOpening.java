package com.noirm.client.rinnegan;

import com.noirm.Noirm;
import com.noirm.client.MangekyoEffects;
import com.noirm.client.anim.HumanoidAnimator;
import com.noirm.client.eyes.ClientEyes;
import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.Theme;
import com.noirm.impact.FeelSettings;
import com.noirm.network.NoirmNetwork;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.sound.NoirmSounds;
import com.noirm.time.TimeFlow;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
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
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The dawn the Rinnegan opens, the way the owner told it: everything stops. Every sound ends, the colour goes, and the body leaves the
 * ground. In the eyes one drop falls, the old pattern dissolves, and ring after ring forms on the pupils, each with the note of a bowl.
 * Then the hands go to the face, and the body sinks slowly back to the ground; where the feet touch it a last ring leaves for the
 * horizon and brings the colour back. In the middle of a fight nobody sinks: the arms fly open up there, and everything is pushed away.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class RinneOpening {
    /** How much of the colour is held back while no ring carries it. */
    record Grey(float much) {}

    /** Before the view leaves your eyes: the colour goes over this long; the sound stops at {@link #SILENCE} (ms). */
    private static final int DRAINS = 1500, SILENCE = 700;
    /** The scene (ms): off the ground, at the face, the eye fills the view, the drop lets go, lands, and the view is back at the face. */
    private static final int RISES = 3400, FACE = 4400, FILLS = 4300, DROP = 5150, LANDS = 5800, LEAVES = 7900, PUPILS = 8700;
    /** When each ring forms: three inside the eye, the last two on the face. */
    private static final int[] RINGS = {LANDS, 6600, 7350, 8950, 9850};
    /** The hands come up, the body begins to sink, the feet touch, the view is yours again, and the title is gone. */
    private static final int HANDS = 10600, SINKS = 12900, FEET = 16000, BACK = 17300, TITLE = 20500;
    /** In a fight it ends here instead: the arms fly open, and the view comes back. */
    private static final int BURST = 12700, BURST_BACK = 14500;
    /** How far off the ground (blocks). */
    private static final float HIGH = 2.6f;
    private static final float EYE = 1.62f;

    private static long startedAt = -1, before;
    private static boolean fight, silent, away, told;
    private static int rung;
    /** Ticks the body has gone on moving while the world stood still, over the whole session: its animation never jumps back. */
    private static float own;

    private static Lens lens;
    private static CameraType view;
    private static Vec3 ground, faceAt, faceLook;
    private static float yaw, high;

    private static final class Lens extends Marker {
        Lens(ClientLevel level) {
            super(EntityType.MARKER, level);
        }

        @Override
        protected float getEyeHeight(Pose pose, EntityDimensions dimensions) {
            return EYE;
        }
    }

    private RinneOpening() {}

    public static void start(boolean inFight) {
        release();
        startedAt = before = System.currentTimeMillis();
        Minecraft.getInstance().getToasts().clear(); // (what they said is in the chat too)
        fight = inFight;
        silent = away = told = false;
        rung = 0;
        ground = null;
    }

    /** Ms into the scene; below 0 while the colour still drains (and long gone when nothing runs). */
    private static long at() {
        return startedAt < 0 ? Long.MIN_VALUE / 2 : System.currentTimeMillis() - startedAt - DRAINS;
    }

    private static boolean runs() {
        return startedAt >= 0;
    }

    private static int back() {
        return fight ? BURST_BACK : BACK;
    }

    /** The world without colour, until the ring brings it back. */
    static Grey grey() {
        return !runs() || away ? null : new Grey(Mth.clamp((at() + DRAINS) / (float) DRAINS, 0f, 1f));
    }

    /** The rings on the local player's own face stand, though the server hasn't given them yet. */
    public static boolean ringsOnFace() {
        return runs() && at() >= RINGS[4] + 500 || ClientRinne.state().choosing() && !ClientRinne.has() && !runs();
    }

    /** The rings growing out of the local player's pupils, 0-1; below 0 when they aren't. */
    public static float forming() {
        long t = at();
        return !runs() || t < LANDS || ringsOnFace() ? -1f : Mth.clamp(rings(t) / 5f, 0f, 1f);
    }

    /** How many rings have come, the last one a fraction. */
    private static float rings(long t) {
        float n = 0f;
        for (int from : RINGS) {
            n += Anim.easeInOutCubic(Mth.clamp((t - from) / 700f, 0f, 1f));
        }
        return n;
    }

    /** Whether the view is outside the player, on the body. */
    public static boolean filming() {
        return lens != null;
    }

    /** The scene runs (or its title still stands). */
    public static boolean running() {
        return runs();
    }

    /** Where the eyes are that keep their colour while the world has none; null outside the shot. */
    static Vec3 eyes() {
        return lens == null ? null : faceAt;
    }

    /** The head's own space, as it is being drawn: keeps the shot on the eyes. */
    public static void face(Matrix4f head) {
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 eyes = world(camera, head, -4f / 16), ahead = world(camera, head, -20f / 16);
        faceAt = faceAt == null ? eyes : faceAt.lerp(eyes, 0.5);
        faceLook = ahead.subtract(eyes).normalize();
    }

    private static Vec3 world(Camera camera, Matrix4f m, float z) {
        Vector3f v = m.transformPosition(0, -3.5f / 16, z, new Vector3f()); // view space: right, up, towards you
        v.set(-v.x, v.y, -v.z).rotate(camera.rotation());
        return camera.getPosition().add(v.x, v.y, v.z);
    }

    // ---------------------------------------------------------------- the body

    /** The clock {@code body} is animated by: while the world stands still, the one who wakes goes on moving. */
    public static float clock(LivingEntity body, float time) {
        return body == Minecraft.getInstance().player ? time + own : time;
    }

    /** How far above the place it stands on the local player's body is drawn. */
    public static float lift(LivingEntity body, float partial) {
        if (!runs() || ground == null || body != Minecraft.getInstance().player) {
            return 0f;
        }
        long t = at();
        float up = high * Anim.easeInOutCubic(Mth.clamp((t - 150) / (float) (RISES - 150), 0f, 1f));
        if (!fight) {
            up *= 1f - Anim.easeInOutCubic(Mth.clamp((t - SINKS) / (float) (FEET - SINKS), 0f, 1f));
        } else if (t >= BURST) { // the server lifts the real body there: what it has done already isn't drawn twice
            up = Math.max(0f, up - (float) (body.getPosition(partial).y - ground.y)) * Mth.clamp(1f - (t - BURST) / 900f, 0f, 1f);
        }
        return up + 0.05f * Mth.sin(t / 620f) * Mth.clamp(up / HIGH, 0f, 1f);
    }

    // ---------------------------------------------------------------- the camera

    private static float smooth(long t, int from, int to) {
        float f = Mth.clamp((t - from) / (float) (to - from), 0f, 1f);
        return f * f * f * (f * (f * 6 - 15) + 10);
    }

    private static Vec3 around(float off) {
        return Vec3.directionFromRotation(0, yaw + off);
    }

    private static void aim(Minecraft mc, float partial) {
        LocalPlayer me = mc.player;
        long t = at();
        float up = lift(me, partial);
        Vec3 feet = me.getPosition(partial).add(0, up, 0);
        // from low in front of them, round and up with the body
        float rise = smooth(t, -200, RISES + 500);
        Vec3 at = ground.add(around(Mth.lerp(rise, 66f, 12f)).scale(Mth.lerp(rise, 4.8f, 2.4f))).add(0, Mth.lerp(rise, 0.30f, high + 1.5f), 0);
        Vec3 to = feet.add(0, Mth.lerp(rise, 1.0f, 1.5f), 0);
        // the face
        Vec3 face = faceAt != null ? faceAt : feet.add(0, EYE, 0);
        Vec3 look = faceLook != null ? faceLook : around(0);
        float near = smooth(t, RISES, FACE), hands = smooth(t, RINGS[4] + 500, HANDS + 500);
        at = at.lerp(face.add(look.scale(t < LEAVES ? 0.62 : 0.60 - 0.13 * smooth(t, LEAVES, RINGS[4] + 600))), near);
        to = to.lerp(face, near);
        // the hands go to it, and the view backs away
        at = at.lerp(feet.add(around(-24f).scale(2.5)).add(0, 1.15, 0), hands);
        to = to.lerp(feet.add(0, 1.32, 0), hands);
        if (!fight) { // down with them, slowly round
            float sink = smooth(t, SINKS, FEET);
            at = at.lerp(ground.add(around(-24f - 34f * sink).scale(3.5)).add(0, 0.75 + up * 0.55, 0), smooth(t, SINKS - 300, SINKS + 1700));
            to = to.lerp(feet.add(0, 0.95, 0), sink);
        } else {
            float wide = smooth(t, BURST, BURST + 420);
            at = at.lerp(ground.add(around(-30f).scale(8.5)).add(0, 3.6, 0), wide);
            to = to.lerp(ground.add(0, high * 0.7 + 1, 0), wide);
        }
        Vec3 way = at.subtract(to);
        var wall = mc.level.clip(new ClipContext(to, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, me));
        if (wall.getType() != HitResult.Type.MISS) {
            at = to.add(way.normalize().scale(Math.max(0.42, wall.getLocation().distanceTo(to) - 0.15)));
        }
        Vec3 back = to.subtract(at);
        lens.setPos(at.x, at.y - EYE, at.z);
        lens.xo = lens.xOld = lens.getX();
        lens.yo = lens.yOld = lens.getY();
        lens.zo = lens.zOld = lens.getZ();
        lens.setYRot((float) Math.toDegrees(Math.atan2(-back.x, back.z)));
        lens.setXRot((float) -Math.toDegrees(Math.atan2(back.y, back.horizontalDistance())));
        lens.yRotO = lens.getYRot();
        lens.xRotO = lens.getXRot();
    }

    private static void leave(Minecraft mc) {
        LocalPlayer me = mc.player;
        ground = me.position();
        yaw = me.yBodyRot;
        HitResult roof = mc.level.clip(new ClipContext(ground.add(0, me.getBbHeight(), 0), ground.add(0, me.getBbHeight() + HIGH + 0.3, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, me));
        high = roof.getType() == HitResult.Type.MISS ? HIGH : (float) Math.max(0, roof.getLocation().y - ground.y - me.getBbHeight() - 0.3);
        faceAt = faceLook = null;
        me.noCulling = true; // it is drawn far above where the game thinks it is
        HumanoidAnimator.playOnPlayer(me.getId(), Noirm.id("rinne_wake"), 360, mc.level.getGameTime());
        if (FeelSettings.sceneCamera() && mc.getCameraEntity() == me && !me.isSleeping()) {
            lens = new Lens(mc.level);
            view = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            aim(mc, 1f);
            mc.setCameraEntity(lens);
        }
    }

    private static void release() {
        Minecraft mc = Minecraft.getInstance();
        if (lens != null) {
            if (mc.getCameraEntity() == lens && mc.player != null) {
                mc.setCameraEntity(mc.player);
            }
            if (view != null) {
                mc.options.setCameraType(view);
            }
        }
        if (mc.player != null) {
            mc.player.noCulling = false;
        }
        lens = null;
        view = null;
    }

    // ---------------------------------------------------------------- every frame

    static boolean canStop(Minecraft mc) {
        return mc.hasSingleplayerServer() && mc.getSingleplayerServer() != null && !mc.getSingleplayerServer().isPublished();
    }

    @SubscribeEvent
    public static void openingFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !runs()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.player.isAlive() || lens != null && lens.level() != mc.level) {
            end(mc);
            return;
        }
        long now = System.currentTimeMillis(), t = at();
        if (mc.isPaused()) { // the scene waits
            startedAt += now - before;
            before = now;
            return;
        }
        own += (now - before) / 50f * (1f - TimeFlow.scale());
        before = now;
        if (t + DRAINS >= SILENCE && !silent) {
            silent = true;
            mc.getSoundManager().pause();
        }
        if (t < 0) {
            return;
        }
        if (ground == null) {
            leave(mc);
        }
        int moves = fight ? BURST : FEET;
        if (canStop(mc)) {
            float speed = Mth.clamp((t - moves) / (fight ? 260f : 2200f), 0f, 1f);
            if (speed < 1f) {
                TimeFlow.set(t < moves ? 0f : 0.05f + 0.95f * speed * speed);
            }
        }
        if (t >= DROP && rung == 0) {
            rung = 1;
            play(mc, NoirmSounds.RINNE_DROP.get(), 1f, 1f);
        }
        for (int i = 0; i < RINGS.length; i++) {
            if (t >= RINGS[i] && rung == i + 1) {
                rung = i + 2;
                play(mc, NoirmSounds.RINNE_BOWL.get(), 0.75f + 0.05f * i, new float[] {0.5f, 0.595f, 0.667f, 0.75f, 0.5f}[i] * 1.5f);
            }
        }
        if (t >= moves && !away) { // the last ring takes the colour back out into the world
            away = true;
            mc.getSoundManager().resume();
            RippleView.add(new RinnePackets.Ripple(mc.player.position().add(0, fight ? high + 1 : 0.4, 0), 0.6f, 260f, fight ? 60 : 110, 1.25f, 3.4f, 0xC9B8FF, RinnePackets.Ripple.COLOUR));
            play(mc, NoirmSounds.RINNE_OPEN.get(), 1f, 1f);
        }
        if (!told && (fight ? t >= BURST : t >= FEET + 200)) {
            told = true;
            NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.WOKEN, 0));
        }
        if (lens != null) {
            if (t >= back()) {
                release();
            } else if (mc.getCameraEntity() == lens) {
                aim(mc, event.renderTickTime);
            }
        }
        if (t >= TITLE - (fight ? BACK - BURST_BACK : 0)) {
            end(mc);
        }
    }

    private static void end(Minecraft mc) {
        if (silent && !away) {
            mc.getSoundManager().resume();
        }
        release();
        startedAt = -1;
    }

    private static void play(Minecraft mc, SoundEvent sound, float volume, float pitch) {
        mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    /** While the world is silent only the rings are heard. */
    @SubscribeEvent
    public static void onlyRings(PlaySoundEvent event) {
        if (silent && !away && runs() && event.getSound() != null && !event.getSound().getLocation().getPath().startsWith("rinne.")) {
            event.setSound(null);
        }
    }

    @SubscribeEvent
    public static void openingHud(RenderGuiOverlayEvent.Pre event) {
        if (runs() && at() >= 0 && at() < back()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void openingHand(RenderHandEvent event) {
        if (lens != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void openingLeft(ClientPlayerNetworkEvent.LoggingOut event) {
        end(Minecraft.getInstance());
        own = 0f;
    }

    // ---------------------------------------------------------------- the eye, the bars and the title

    @SubscribeEvent
    public static void openingDraw(RenderGuiEvent.Post event) {
        long t = at();
        if (!runs() || t < 0) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        Minecraft mc = Minecraft.getInstance();
        int w = g.guiWidth(), h = g.guiHeight();
        float shut = Mth.clamp(t / 500f, 0f, 1f) * Mth.clamp((back() + 400 - t) / 400f, 0f, 1f);
        if (shut > 0f) {
            int bar = Math.round(h * 0.11f * Anim.easeOutCubic(shut));
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
        }
        if (t >= FILLS && t < PUPILS) {
            eye(g, w, h, t);
        }
        int title = back() - 700, gone = title + 3900;
        if (t >= title && t < gone) {
            float a = Mth.clamp(Math.min((t - title) / 700f, (gone - t) / 700f), 0f, 1f);
            if (a > 0.05f) {
                Component name = Component.translatable("title.noirm.rinnegan").withStyle(ChatFormatting.BOLD);
                g.pose().pushPose();
                g.pose().translate(w / 2f, h * 0.24f, 0);
                g.pose().scale(2.6f, 2.6f, 1f);
                g.drawString(mc.font, name, -mc.font.width(name) / 2, 0, (int) (a * 255) << 24 | 0xCDBEFF, true);
                g.pose().popPose();
                Component why = Component.translatable("title.noirm.rinnegan.why");
                g.drawString(mc.font, why, (w - mc.font.width(why)) / 2, Math.round(h * 0.24f) + 28, (int) (a * 255) << 24 | 0xECE6F8, true);
            }
        }
    }

    /** One eye, as wide as the view: a pond a drop falls into. Then it sinks back into the face it belongs to. */
    private static void eye(GuiGraphics g, int w, int h, long t) {
        float cx = w / 2f, cy = h / 2f, time = t / 1000f, rings = rings(t);
        float in = Anim.easeInOutCubic(Mth.clamp((t - FILLS) / 900f, 0f, 1f)), out = Anim.easeInOutCubic(Mth.clamp((t - LEAVES) / (float) (PUPILS - LEAVES), 0f, 1f));
        float r = h * Mth.lerp(out, 0.20f + 0.22f * in + 0.018f * rings, 0.10f), alpha = in * (1 - out);
        g.fill(0, 0, w, h, Theme.alpha(0xFF07050C, 0.80f * in * (1 - out)));
        float sink = t < LANDS ? 0f : Mth.clamp((t - LANDS) / 900f, 0f, 1f);
        if (sink < 1f) { // what the eye was: it dissolves outward from where the drop fell
            MangekyoEffects.drawPattern(g, cx, cy, Math.round(r * 2), Math.max(0, ClientEyes.state().pattern()), time * 4f, alpha * (1 - sink * sink));
        }
        if (sink > 0f) {
            RinneArt.eye(g, cx, cy, r * (0.10f + 0.90f * Anim.easeOutCubic(sink)), rings, 0f, time * 0.05f, null, time, alpha * Math.min(1f, sink * 3f));
        }
        for (int from : RINGS) { // each ring goes on past the eye's edge, thinner and thinner
            float past = (t - from) / 1400f;
            if (past > 0f && past < 1.6f) {
                float far = r * (0.2f + 1.35f * past), thin = Mth.clamp(1.6f - past, 0f, 1f);
                RinneArt.ring(g, cx, cy, far, h * 0.0035f * thin, from, time * 0.1f, 0xFFE9E0FF, alpha * thin * 0.55f);
            }
        }
        drop(g, cx, cy, h, t);
    }

    /** One drop, falling the whole height of the view without a sound. */
    private static void drop(GuiGraphics g, float cx, float cy, int h, long t) {
        if (t < DROP || t >= LANDS + 260) {
            return;
        }
        float f = Mth.clamp((t - DROP) / (float) (LANDS - DROP), 0f, 1f);
        if (f < 1f) {
            float y = Mth.lerp(f * f, -h * 0.05f, cy), size = h * 0.011f;
            for (int i = 0; i < 9; i++) { // drawn out as it gathers speed
                float back = i / 8f, tail = size * (1f - back) * (1f - 0.25f * back);
                IrisArt.halo(g, cx, y - back * h * 0.075f * (0.3f + f), 0, Math.max(0.6f, tail), 0xF0FFFFFF, 0x70CFC2FF, 1f);
            }
        } else {
            float s = (t - LANDS) / 260f;
            IrisArt.halo(g, cx, cy, 0, h * (0.02f + 0.16f * s), Theme.alpha(0xFFFFFFFF, 1 - s), 0x00FFFFFF, 1f);
        }
    }
}
