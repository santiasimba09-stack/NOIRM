package com.noirm.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.ui.HudKit;
import com.noirm.client.ui.Theme;
import com.noirm.sound.NoirmSounds;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * News from the land comes by bird: an ink hawk flies in over the top of the screen, cries, lets a letter fall and is gone. The letter
 * waits a while; a key opens it (the same news stands in the chat and the chronicle, so a letter left closed loses nothing). It is a
 * picture, not a creature. Drawn by {@link NewsPopups}, painted by tools/uigen/gen_message_bird.py.
 */
final class MessageBird {
    static final KeyMapping OPEN = new KeyMapping("key.noirm.open_letter", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_ENTER, CombatKeys.CATEGORY);

    private static final ResourceLocation BIRD = Noirm.id("textures/gui/news/bird.png"), SCROLL = Noirm.id("textures/gui/news/scroll.png");
    /** Seconds: the bird reaches the middle; it is out of sight; a closed letter waits; an open one stays. */
    private static final float DROP = 1.25f, GONE = 2.9f, WAITS = 10, STAYS = 12, UNROLL = .45f;
    private static final int W = 192, H = 208, BEATS = 12, REST = 60;

    private final Component title, text;
    private final int from = Math.random() < .5 ? 1 : -1;
    private final long started = System.currentTimeMillis();
    private long opened, closed;
    private boolean cried, flapped, landed, left;

    MessageBird(Component title, Component text) {
        this.title = title;
        this.text = text;
        while (OPEN.consumeClick()) {
            // a press from before the bird came doesn't count
        }
    }

    private static float since(long then) {
        return (System.currentTimeMillis() - then) / 1000f;
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    /** Draws it. False once it is over. */
    boolean draw(GuiGraphics g, Font font, int width) {
        float t = since(started);
        if (!cried && t > .12f) {
            cried = true;
            play(NoirmSounds.NEWS_BIRD_CRY.get(), 1, .55f);
        }
        if (!flapped && t > .3f) {
            flapped = true;
            play(NoirmSounds.NEWS_BIRD_WINGS.get(), 1, .8f);
        }
        while (OPEN.consumeClick()) {
            if (t > DROP + .3f && opened == 0) {
                opened = System.currentTimeMillis();
                play(NoirmSounds.NEWS_SCROLL.get(), 1, .9f);
            } else if (opened != 0 && closed == 0 && since(opened) > UNROLL) {
                closed = System.currentTimeMillis();
                play(NoirmSounds.NEWS_SCROLL.get(), 1.25f, .6f);
            }
        }
        if (closed == 0 && (opened == 0 ? t > DROP + WAITS : since(opened) > STAYS)) {
            closed = System.currentTimeMillis();
        }
        float end = closed == 0 ? 1 : 1 - Mth.clamp(since(closed) / .5f, 0, 1);
        if (end <= 0) {
            return false;
        }
        int cx = width / 2;
        if (t > DROP * .8f && t < 5.5f) {
            feathers(g, cx, t - DROP * .8f);
        }
        if (t > DROP) {
            letter(g, font, cx, width, t - DROP, end);
        }
        if (t < GONE) {
            bird(g, cx, width, t);
        }
        return true;
    }

    /** Down from one side in a long swoop, a check in the air over the middle, and up and out on the other. */
    private void bird(GuiGraphics g, int cx, int width, float t) {
        float x, y, tilt, size;
        if (t < DROP) {
            float a = t / DROP, e = 1 - (1 - a) * (1 - a);
            x = Mth.lerp(e, -(cx + 90), 0);
            y = 34 - 74 * (1 - a) * (1 - a) + 14 * Mth.sin(a * Mth.PI);
            tilt = Mth.lerp(a, 24, -14);
            size = Mth.lerp(e, .72f, .56f);
        } else {
            float a = (t - DROP) / (GONE - DROP), e = a * a * (1.6f - .6f * a);
            x = e * (cx + 110);
            y = 34 - 96 * a * a;
            tilt = Mth.lerp(Math.min(1, a * 2.5f), -14, -24);
            size = Mth.lerp(a, .56f, .7f);
        }
        float speed = t < DROP * .55f ? 1.6f : t < DROP + .5f ? 3.4f : 2.6f; // it glides in, beats hard to stand still, then climbs
        float beat = t < DROP * .55f ? t * 1.6f : DROP * .55f * 1.6f + Math.min(t - DROP * .55f, DROP * .45f + .5f) * 3.4f + Math.max(0, t - DROP - .5f) * 2.6f;
        int n = Mth.floor(Mth.frac(beat) * BEATS) + (t < DROP ? 0 : BEATS);
        g.pose().pushPose();
        g.pose().translate(cx + x * from, y, 60);
        g.pose().scale(from * size, size, 1);
        g.pose().mulPose(Axis.ZP.rotationDegrees(tilt));
        RenderSystem.enableBlend();
        RenderSystem.disableCull(); // mirrored when it comes from the right
        g.setColor(0, 0, 0, .22f);
        g.blit(BIRD, -W / 2 - 5, -H / 2 + 9, n % 6 * W, n / 6 * H, W, H, W * 6, H * 4); // its shadow on the picture
        g.setColor(1, 1, 1, 1);
        g.blit(BIRD, -W / 2, -H / 2, n % 6 * W, n / 6 * H, W, H, W * 6, H * 4);
        for (int i = 0; i < 4 && speed < 2; i++) { // ink lines of its speed
            g.fill(-150 - i * 13, -14 + i * 11, -84 - i * 5, -13 + i * 11, 0x50100C10);
        }
        RenderSystem.enableCull();
        g.pose().popPose();
    }

    private void feathers(GuiGraphics g, int cx, float t) {
        for (int i = 0; i < 3; i++) {
            float s = t - i * .12f, a = Mth.clamp(s * 5, 0, 1) * Mth.clamp((4 - s) * .8f, 0, 1);
            if (a <= 0) {
                continue;
            }
            g.pose().pushPose();
            g.pose().translate(cx + (i * 46 - 50) * from + 13 * Mth.sin(s * 2.6f + i * 2), 34 + s * (17 + i * 4), 5);
            g.pose().mulPose(Axis.ZP.rotationDegrees(34 * Mth.cos(s * 2.6f + i * 2) + i * 70));
            g.pose().scale(.42f, .42f, 1);
            RenderSystem.enableBlend();
            g.setColor(1, 1, 1, a);
            g.blit(SCROLL, -16, -16, i * 32, 168, 32, 32, 256, 256);
            g.setColor(1, 1, 1, 1);
            g.pose().popPose();
        }
    }

    private void letter(GuiGraphics g, Font font, int cx, int width, float t, float end) {
        float fall = Math.min(1, t / .38f), y = Mth.lerp(fall * fall, 50, REST);
        if (fall >= 1) { // two small hops
            float b = t - .38f;
            y -= b < .22f ? 7 * Mth.sin(b / .22f * Mth.PI) : b < .36f ? 2.5f * Mth.sin((b - .22f) / .14f * Mth.PI) : 0;
            if (!landed) {
                landed = true;
                play(net.minecraft.sounds.SoundEvents.BAMBOO_WOOD_HIT, 1.3f, .35f);
            }
        }
        float open = opened == 0 ? 0 : Mth.clamp(since(opened) / UNROLL, 0, 1);
        open = (1 - (1 - open) * (1 - open)) * (opened == 0 ? 1 : end);
        RenderSystem.enableBlend();
        if (open <= 0) {
            float a = opened == 0 ? end : 1, up = (1 - end) * 24;
            g.pose().pushPose();
            g.pose().translate(cx, y - up + 8, 40);
            g.pose().mulPose(Axis.ZP.rotationDegrees(fall < 1 ? (1 - fall) * -12 * from : 1.4f * Mth.sin(t * 2.2f)));
            g.pose().scale(.75f, .75f, 1);
            g.setColor(0, 0, 0, .3f * a);
            g.blit(SCROLL, -54, -13, 0, 128, 112, 32, 256, 256);
            g.setColor(1, 1, 1, a);
            g.blit(SCROLL, -56, -16, 0, 128, 112, 32, 256, 256);
            g.setColor(1, 1, 1, 1);
            g.pose().popPose();
            float say = Mth.clamp((t - .5f) * 3, 0, 1) * a;
            if (say > .03f) {
                Component hint = Component.translatable("gui.noirm.letter.open", OPEN.getTranslatedKeyMessage());
                int w = Math.max(font.width(title), font.width(hint)) + 14, ty = Math.round(REST + 24 - up);
                g.fill(cx - w / 2, ty - 3, cx + w / 2, ty + 21, Theme.fade(0xA0100C0C, say));
                g.fill(cx - w / 2, ty + 20, cx + w / 2, ty + 21, Theme.fade(Theme.SEAL, say));
                HudKit.text(g, font, title, cx - font.width(title) / 2, ty, Theme.GOLD, say);
                HudKit.text(g, font, hint, cx - font.width(hint) / 2, ty + 10, Theme.TEXT_DIM, say * (.75f + .25f * Mth.sin(t * 4)));
            }
            return;
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 40);
        int full = Math.min(310, width - 40), w = Math.max(8, Math.round(full * open)), x = cx - w / 2, top = REST - 4;
        List<FormattedCharSequence> lines = font.split(text, full - 36);
        int n = Math.min(6, lines.size()), h = 34 + n * 10, u = Math.round(128 * (1 - open));
        g.fill(x + 3, top + 4, x + w + 4, top + h + 4, 0x50000000);
        g.blit(SCROLL, x, top, w, h, u, 0, 256 - 2 * u, 128, 256, 256);
        g.blit(SCROLL, x - 5, top - 6, 9, h + 12, 240, 128, 16, 128, 256, 256);
        g.blit(SCROLL, x + w - 4, top - 6, 9, h + 12, 240, 128, 16, 128, 256, 256);
        float ink = Mth.clamp((open - .8f) * 5, 0, 1);
        if (ink > .05f) {
            int a = Mth.clamp(Math.round(ink * 255), 5, 255) << 24, tw = font.width(title);
            g.drawString(font, title, cx - tw / 2, top + 9, a | 0x8A1E18, false);
            g.fill(cx - tw / 2 - 8, top + 20, cx + tw / 2 + 8, top + 21, Theme.fade(0xB08A1E18, ink));
            for (int i = 0; i < n; i++) {
                g.drawString(font, lines.get(i), cx - font.width(lines.get(i)) / 2, top + 25 + i * 10, a | 0x1A1410, false);
            }
        }
        g.pose().popPose();
    }

    /** Registers the key while the game loads. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    static final class LetterKeyRegistration {
        private LetterKeyRegistration() {}

        @SubscribeEvent
        public static void registerLetterKey(RegisterKeyMappingsEvent event) {
            event.register(OPEN);
        }
    }
}
