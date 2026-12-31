package com.noirm.client.workout.mind;

import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import com.noirm.client.ui.HudKit;
import com.noirm.client.ui.Theme;
import com.noirm.network.NoirmNetwork;
import com.noirm.workout.GymPackets;
import com.noirm.workout.GymWish;
import java.util.Random;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;

/** A game for the hands or the head, played over the world: when it began, three lives, the points, and what the server is told. */
abstract class MindScreen extends Screen {
    static final int INK = 0xFFF1EADB, GOLD = 0xFFFFC94A, BLOOD = 0xFFC23A2C, SHADE = 0xFF15100D;
    static final ResourceLocation SWEEP = Noirm.id("textures/gui/gym/sweep.png");
    final String game;
    final Random random = new Random();
    int points, lives = 3, ticks;
    long overAt, markAt;
    boolean good;
    private CameraType before;

    MindScreen(String game) {
        super(Component.translatable("mind.noirm." + game));
        this.game = game;
    }

    @Override
    protected void init() {
        if (before == null) {
            before = minecraft.options.getCameraType();
            if (front()) {
                minecraft.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
            NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.MIND, -1, game));
        }
    }

    /** Do they see their own face at it? */
    boolean front() {
        return true;
    }

    /** One tick of the game while it is on. */
    abstract void play();

    abstract void draw(GuiGraphics g, int mouseX, int mouseY, float partial);

    @Override
    public void tick() {
        if (minecraft.player == null || !minecraft.player.isAlive() || minecraft.player.hurtTime > 0) {
            onClose();
            return;
        }
        ticks++;
        if (ticks % 40 == 0) {
            NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.MIND, -2, game));
        }
        if (overAt == 0) {
            play();
        } else if (System.currentTimeMillis() - overAt > 2200) {
            onClose();
        }
    }

    void right(int worth) {
        points += worth;
        good = true;
        markAt = System.currentTimeMillis();
    }

    void wrong() {
        good = false;
        markAt = System.currentTimeMillis();
        sound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), 0.6f, 0.6f);
        if (--lives <= 0) {
            over();
        }
    }

    void over() {
        if (overAt == 0) {
            overAt = System.currentTimeMillis();
            sound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.2f, 0.6f);
        }
    }

    void sound(SoundEvent what, float loud, float pitch) {
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playSound(what, loud, pitch);
        }
    }

    @Override
    public void removed() {
        if (before != null) {
            minecraft.options.setCameraType(before);
        }
        NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.MIND, Math.max(0, score()), game));
    }

    int score() {
        return points;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        draw(g, mouseX, mouseY, partial);
        if (showsPoints()) {
            // the points on a pull of the brush, and three drops of ink for the lives
            number(g, points, width / 2f, 26, 26, good && System.currentTimeMillis() - markAt < 250 ? GOLD : INK, 1f);
            for (int i = 0; i < 3; i++) {
                int x = width / 2 - 18 + i * 15;
                int c = i < lives ? INK : Theme.alpha(BLOOD, 0.45f);
                g.fill(x, 45, x + 6, 47, c);
            }
        }
        if (overAt > 0) {
            float in = Mth.clamp((System.currentTimeMillis() - overAt) / 220f, 0f, 1f);
            cell(g, SWEEP, width / 2f, height / 2f, 260 * in, 74, 0, 512, 160, 1, SHADE, 0.9f);
            Component over = Component.translatable("mind.noirm.over", points);
            g.pose().pushPose();
            g.pose().translate(width / 2f, height / 2f - 6, 0);
            g.pose().scale(1.5f, 1.5f, 1f);
            HudKit.text(g, font, over, -font.width(over) / 2, 0, INK, in);
            g.pose().popPose();
        } else if (ticks < 80) {
            Component how = Component.translatable("mind.noirm." + game + ".how");
            HudKit.text(g, font, how, (width - font.width(how)) / 2, height - 24, INK, Mth.clamp((80 - ticks) / 15f, 0f, 1f));
        }
    }

    boolean showsPoints() {
        return true;
    }

    static void number(GuiGraphics g, int n, float cx, float cy, float h, int color, float alpha) {
        com.noirm.client.workout.GymHud.number(g, n, cx, cy, h, color, alpha);
    }

    /** One cell of a row of pictures, tinted. */
    static void cell(GuiGraphics g, ResourceLocation tex, float cx, float cy, float w, float h, int i, int cellW, int cellH, int cells, int color, float alpha) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, alpha);
        g.pose().pushPose();
        g.pose().translate(cx - w / 2f, cy - h / 2f, 0);
        g.pose().scale(w / cellW, h / cellH, 1f);
        g.blit(tex, 0, 0, i * cellW, 0, cellW, cellH, cellW * cells, cellH);
        g.pose().popPose();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }
}
