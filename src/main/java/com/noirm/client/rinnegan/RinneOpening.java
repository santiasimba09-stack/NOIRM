package com.noirm.client.rinnegan;

import com.noirm.Noirm;
import com.noirm.client.MangekyoEffects;
import com.noirm.client.eyes.AwakeningScene;
import com.noirm.client.eyes.ClientEyes;
import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.Theme;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.sound.NoirmSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The dawn the Rinnegan opens. Every sound in the world stops and its colour goes. Your own eye fills the view, lying as still as
 * a pond; one drop falls into it, the old pattern dissolves, and ring after ring runs out from the middle, each with the note of a
 * bowl. Then you are back in the grey world, and a last ring leaves you for the horizon: where it passes the colour comes back.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class RinneOpening {
    /** How much of the colour is held back while no ring carries it. */
    record Grey(float much) {}

    /** Before the cut to the face: the colour goes over this long; the sound stops at {@link #SILENCE} (ms). */
    private static final int DRAINS = 1500, SILENCE = 700;
    /** Inside the scene: the drop lets go, it lands, and the time between two rings. */
    private static final int DROP = 1700, LANDS = 2350, EACH = 760;

    private static long startedAt = -1;
    private static boolean silent, cut, landed, away;
    private static int rung;

    private RinneOpening() {}

    public static void start() {
        startedAt = System.currentTimeMillis();
        silent = cut = landed = away = false;
        rung = 0;
    }

    private static long age() {
        return startedAt < 0 ? -1 : System.currentTimeMillis() - startedAt;
    }

    /** The world without colour, until the ring brings it back. */
    static Grey grey() {
        long t = age();
        return t < 0 || away ? null : new Grey(Mth.clamp(t / (float) DRAINS, 0f, 1f));
    }

    /** The local player's face shows the rings before anybody has decided how many eyes they are. */
    public static boolean ringsOnFace() {
        return startedAt >= 0 && landed || ClientRinne.state().choosing() && !ClientRinne.has();
    }

    @SubscribeEvent
    public static void openingFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || startedAt < 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            end(mc);
            return;
        }
        long t = age();
        if (t >= SILENCE && !silent) {
            silent = true;
            mc.getSoundManager().pause();
        }
        if (t >= DRAINS && !cut) {
            cut = true;
            AwakeningScene.startRings();
        }
        long scene = AwakeningScene.rings();
        if (cut && scene < 0) {
            end(mc);
            return;
        }
        if (scene >= DROP && rung == 0) {
            rung = 1;
            play(mc, NoirmSounds.RINNE_DROP.get(), 1f, 1f);
        }
        if (scene >= LANDS) {
            landed = true;
            int ring = (int) ((scene - LANDS) / EACH);
            if (ring < 5 && rung < ring + 2) {
                rung = ring + 2;
                play(mc, NoirmSounds.RINNE_BOWL.get(), 0.75f + 0.05f * ring, new float[] {0.5f, 0.595f, 0.667f, 0.75f, 0.5f}[ring] * 1.5f);
            }
        }
        if (scene >= 7600 && !away) { // back behind your own eyes: the last ring
            away = true;
            mc.getSoundManager().resume();
            RippleView.add(new RinnePackets.Ripple(mc.player.getEyePosition(), 0.6f, 260f, 110, 1.25f, 3.4f, 0xC9B8FF, RinnePackets.Ripple.COLOUR));
            play(mc, NoirmSounds.RINNE_OPEN.get(), 1f, 1f);
        }
    }

    private static void end(Minecraft mc) {
        if (silent && !away) {
            mc.getSoundManager().resume();
        }
        startedAt = -1;
        if (mc.level != null && ClientRinne.state().choosing() && mc.screen == null) {
            mc.setScreen(new RinneChoice());
        }
    }

    private static void play(Minecraft mc, SoundEvent sound, float volume, float pitch) {
        mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    /** While the world is silent only the rings are heard. */
    @SubscribeEvent
    public static void onlyRings(PlaySoundEvent event) {
        if (silent && !away && startedAt >= 0 && event.getSound() != null && !event.getSound().getLocation().getPath().startsWith("rinne.")) {
            event.setSound(null);
        }
    }

    // ---------------------------------------------------------------- the eye

    /** Drawn by {@link AwakeningScene} over the close-up ({@code t}: ms into the scene). */
    public static void draw(GuiGraphics g, int w, int h, long t, int bloom, int back, int length, int title) {
        Minecraft mc = Minecraft.getInstance();
        float cx = w / 2f, cy = h / 2f, time = t / 1000f;
        if (t >= bloom && t < length) {
            float in = Anim.easeInOutCubic(Mth.clamp((t - bloom) / 900f, 0f, 1f));
            float out = t < back ? 0f : (t - back) / (float) (length - back);
            float rings = t < LANDS ? 0f : (t - LANDS) / (float) EACH;
            float r = h * (0.20f + 0.22f * in + 0.018f * Math.min(rings, 5f) + 1.7f * out * out);
            float alpha = in * (1 - out * out);
            g.fill(0, 0, w, h, Theme.alpha(0xFF07050C, 0.80f * in * (1 - out)));
            float sink = t < LANDS ? 0f : Mth.clamp((t - LANDS) / 900f, 0f, 1f);
            if (sink < 1f) { // what the eye was: it dissolves outward from where the drop fell
                MangekyoEffects.drawPattern(g, cx, cy, Math.round(r * 2), Math.max(0, ClientEyes.state().pattern()), time * 4f, alpha * (1 - sink * sink));
            }
            if (sink > 0f) {
                RinneArt.eye(g, cx, cy, r * (0.10f + 0.90f * Anim.easeOutCubic(sink)), Math.min(rings, 5f), 0f, time * 0.05f, null, time, alpha * Math.min(1f, sink * 3f));
            }
            for (int i = 0; i < 5; i++) { // each ring goes on past the eye's edge, thinner and thinner
                float past = (rings - i) * 0.55f;
                if (past > 0f && past < 1.6f) {
                    float far = r * (0.2f + 1.35f * past), thin = Mth.clamp(1.6f - past, 0f, 1f);
                    RinneArt.ring(g, cx, cy, far, h * 0.0035f * thin, i, time * 0.1f, 0xFFE9E0FF, alpha * thin * 0.55f);
                }
            }
            drop(g, cx, cy, h, t);
        }
        if (t >= back + 500 && t < title) {
            float a = Mth.clamp(Math.min((t - back - 500) / 700f, (title - t) / 700f), 0f, 1f);
            if (a > 0.05f) {
                Component name = Component.translatable("title.noirm.rinnegan").withStyle(ChatFormatting.BOLD);
                g.pose().pushPose();
                g.pose().translate(cx, h * 0.24f, 0);
                g.pose().scale(2.6f, 2.6f, 1f);
                g.drawString(mc.font, name, -mc.font.width(name) / 2, 0, (int) (a * 255) << 24 | 0xCDBEFF, true);
                g.pose().popPose();
                Component why = Component.translatable("title.noirm.rinnegan.why");
                g.drawString(mc.font, why, (w - mc.font.width(why)) / 2, Math.round(h * 0.24f) + 28, (int) (a * 255) << 24 | 0xECE6F8, true);
            }
        }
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
