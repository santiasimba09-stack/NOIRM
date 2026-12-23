package com.noirm.client.eyes;

import com.noirm.Noirm;
import com.noirm.client.ClientPowers;
import com.noirm.client.MangekyoEffects;
import com.noirm.dojutsu.EyeSide;
import com.noirm.dojutsu.EyeSync;
import com.noirm.dojutsu.ForbiddenPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Izanagi and Izanami from inside (docs/WAVE_BOTH_EYES.md). While you dream, the eye that pays hangs at the top of the screen
 * and slowly closes. A death stops the picture, turns its colours over and runs it backwards for two seconds; at the end that
 * eye goes grey and its side of the world with it. Caught in Izanami, the same three seconds come round again.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class DreamView {
    /** The picture stands still, runs back, and the world comes through again (ms). */
    private static final int STILL = 420, RUNS = 1650, THROUGH = 420;
    private static final int CLOSING = 2600;

    private static long began, until, rewoundAt = -1, closedAt = -1;
    private static EyeSide side = EyeSide.RIGHT;
    private static int deaths;
    /** Izanami: when the loop began, how long one round is and how many there are (0: not in one). */
    private static long loopedAt;
    private static int lap, laps, seen;

    private DreamView() {}

    private static long ms() {
        return System.currentTimeMillis();
    }

    public static void accept(ForbiddenPackets.Dream packet) {
        long now = ms();
        side = EyeSide.values()[packet.side()];
        if (packet.ticks() <= 0) {
            if (until > 0) {
                closedAt = now;
            }
            until = 0;
            return;
        }
        if (packet.deaths() > deaths && until > 0) {
            rewoundAt = now;
            sound(SoundEvents.TOTEM_USE, 0.45f, 0.7f);
            sound(SoundEvents.WARDEN_SONIC_CHARGE, 1.6f, 0.5f);
        }
        if (until == 0) {
            began = now;
        }
        deaths = packet.deaths();
        until = now + packet.ticks() * 50L;
    }

    static void loop(int lapTicks, int ticks) {
        lap = lapTicks * 50;
        laps = ticks / Math.max(1, lapTicks);
        loopedAt = ticks <= 0 ? 0 : ms();
        seen = 0;
        if (ticks <= 0) {
            laps = 0;
        }
    }

    private static void sound(net.minecraft.sounds.SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    private static boolean rewinding(long now) {
        return rewoundAt >= 0 && now - rewoundAt < STILL + RUNS + THROUGH;
    }

    /** The world is drawn, the hud isn't yet: keep a picture of it. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void film(RenderGuiEvent.Pre event) {
        long now = ms();
        if (until > now && !rewinding(now) || laps > 0) {
            FilmReel.shoot();
        } else if (until <= now && laps == 0 && FilmReel.kept() > 0 && !rewinding(now)) {
            FilmReel.burn();
        }
    }

    private static void overlay(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        long now = ms();
        var m = g.pose().last().pose();
        if (rewinding(now)) {
            float t = now - rewoundAt, time = t / 1000f;
            float run = Mth.clamp((t - STILL) / RUNS, 0f, 1f), eased = run * run * (3 - 2 * run);
            float out = Mth.clamp((t - STILL - RUNS) / THROUGH, 0f, 1f);
            g.flush();
            FilmReel.show(m, width, height, eased * (FilmReel.kept() - 1), t < STILL ? 0.05f * (1 - t / STILL) : 0.018f + 0.05f * Mth.sin(run * Mth.PI), time, 1f - out);
            FilmReel.negative(m, width, height, Math.min(1f, t / 130f) * (1f - out));
            if (t < 90) {
                g.fill(0, 0, width, height, 0xE0FFFFFF);
            }
            // two thin bars of nothing roll down it, as on a film run the wrong way
            for (int i = 0; i < 2; i++) {
                int y = (int) (((1f - (time * (1.1f + 0.4f * i) + i * 0.4f) % 1f)) * (height + 30)) - 15;
                g.fill(0, y, width, y + 3 + 5 * i, ((int) (90 * (1f - out)) << 24) | 0xFFFFFF);
            }
        }
        if (laps > 0) {
            loopOverlay(g, width, height, now);
        }
        if (closedAt >= 0) {
            closing(g, width, height, now - closedAt);
        }
        if (until > now) {
            eye(g, width / 2f, 25, Mth.clamp((until - now) / (float) Math.max(1, until - began), 0f, 1f), now, Mth.clamp((now - began) / 400f, 0f, 1f), rewinding(now));
        }
    }

    /** The eye that pays: open at first, nearly shut at the end, paler with every death it has undone. */
    private static void eye(GuiGraphics g, float cx, float cy, float left, long now, float alpha, boolean strained) {
        float time = (now % 1000000) / 1000f, open = 0.12f + 0.88f * (float) Math.pow(left, 0.7);
        float pulse = left < 0.2f || strained ? 0.5f + 0.5f * Mth.sin(time * 9f) : 0f;
        IrisArt.halo(g, cx, cy, 0, 38 + 5 * pulse, strained ? 0x90FFFFFF : 0x70901018, 0x00901018, alpha);
        IrisArt.almond(g, cx, cy, 24, 12, open, 0xFFF0E8E0, alpha);
        g.enableScissor((int) cx - 24, (int) (cy - 12 * open), (int) cx + 24, (int) (cy + 10 * open) + 1);
        EyeSync.EyeState state = ClientEyes.state();
        var powers = ClientPowers.get();
        if (state.mangekyo() && powers != null) {
            MangekyoEffects.drawPattern(g, cx, cy, 21, powers.mangekyoPattern(), time * 60f, alpha);
        } else {
            IrisArt.sharingan(g, cx, cy, 10, 3, time * (strained ? -9f : 0.9f), alpha);
        }
        // the colour goes out of it, death by death
        float grey = Math.min(0.85f, deaths * 0.28f);
        IrisArt.halo(g, cx, cy, 0, 11, Mth.ceil(grey * 255) << 24 | 0xB8B4B4, Mth.ceil(grey * 255) << 24 | 0x8A8686, alpha);
        g.disableScissor();
        IrisArt.lids(g, cx, cy, 24, 12, open, 0x00000000, alpha);
    }

    /** One eye goes dark for good: a lid comes down over its half of the world and stays a moment. */
    private static void closing(GuiGraphics g, int width, int height, long t) {
        if (t > CLOSING) {
            closedAt = -1;
            return;
        }
        float shut = Mth.clamp(t / 700f, 0f, 1f), open = Mth.clamp((t - 1700) / 900f, 0f, 1f);
        shut = shut * shut * (3 - 2 * shut);
        boolean left = side == EyeSide.LEFT;
        int half = width / 2, soft = width / 6, a = (int) (255 * (1f - open));
        int lid = (int) (height * 0.62f * shut), low = (int) (height * 0.42f * shut);
        int x0 = left ? 0 : half, x1 = left ? half : width;
        for (int i = 0; i < 18; i++) {
            float f = i / 18f;
            int xa = left ? half + (int) (soft * f) : half - (int) (soft * (f + 1 / 18f)), xb = left ? half + (int) (soft * (f + 1 / 18f)) + 1 : half - (int) (soft * f);
            int c = (int) (a * (1 - f) * (1 - f)) << 24 | 0x060406;
            g.fill(xa, 0, xb, lid, c);
            g.fill(xa, height - low, xb, height, c);
        }
        g.fill(x0, 0, x1, lid, a << 24 | 0x060406);
        g.fill(x0, height - low, x1, height, a << 24 | 0x060406);
        g.fillGradient(x0, lid, x1, lid + 14, a << 24 | 0x060406, 0x060406);
        // the iris, greying, on the closed lid
        float seen = Mth.clamp((t - 200) / 300f, 0f, 1f) * (1f - Mth.clamp((t - 1500) / 500f, 0f, 1f)), grey = Mth.clamp((t - 500) / 700f, 0f, 1f);
        float cx = left ? width * 0.25f : width * 0.75f, cy = height * 0.5f;
        IrisArt.sharingan(g, cx, cy, height * 0.16f, 3, 1.2f * (1 - grey), seen);
        IrisArt.halo(g, cx, cy, 0, height * 0.165f, (int) (240 * grey) << 24 | 0xA09C9C, (int) (240 * grey) << 24 | 0x5C5858, seen);
    }

    /** The same three seconds again: at each turn the first picture flashes up, torn, and the edges close in a little more. */
    private static void loopOverlay(GuiGraphics g, int width, int height, long now) {
        long t = now - loopedAt;
        int round = (int) (t / Math.max(1, lap));
        if (round > laps) {
            laps = 0;
            return;
        }
        if (round > seen) {
            seen = round;
        }
        float since = (t % lap) / 1000f;
        if (round > 0 && since < 0.28f) {
            float a = 1f - since / 0.28f;
            g.flush();
            FilmReel.show(g.pose().last().pose(), width, height, FilmReel.kept() - 1 - (int) (since * 10), 0.06f * a, now % 100000 / 1000f, 0.85f * a);
            FilmReel.negative(g.pose().last().pose(), width, height, 0.7f * a);
        }
        float close = Math.min(1f, 0.25f + round * 0.11f);
        int edge = (int) (width * 0.30f * close), ink = (int) (215 * close) << 24 | 0x080406;
        for (int i = 0; i < 24; i++) {
            int xa = edge * i / 24, xb = edge * (i + 1) / 24, c = (int) ((ink >>> 24) * (1 - i / 24f) * (1 - i / 24f)) << 24 | 0x080406;
            g.fill(xa, 0, xb, height, c);
            g.fill(width - xb, 0, width - xa, height, c);
        }
        g.fillGradient(0, 0, width, height / 3, ink, 0x080406);
        g.fillGradient(0, height * 2 / 3, width, height, 0x080406, ink);
    }

    @SubscribeEvent
    public static void left(ClientPlayerNetworkEvent.LoggingOut event) {
        until = 0;
        deaths = 0;
        rewoundAt = -1;
        closedAt = -1;
        laps = 0;
        com.mojang.blaze3d.systems.RenderSystem.recordRenderCall(FilmReel::burn);
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class DreamViewRegistration {
        private DreamViewRegistration() {}

        @SubscribeEvent
        public static void registerDream(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("forbidden_dream", DreamView::overlay);
        }
    }
}
