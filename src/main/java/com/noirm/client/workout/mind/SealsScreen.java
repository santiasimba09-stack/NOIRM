package com.noirm.client.workout.mind;

import com.noirm.Noirm;
import com.noirm.client.ui.HudKit;
import com.noirm.client.ui.Theme;
import com.noirm.client.workout.GymView;
import com.noirm.workout.Exercise;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** Hand seals faster and faster: every seal has its own key, always the same. It begins with four of them; more come as the hands learn. Your own hands make them. */
final class SealsScreen extends MindScreen {
    private static final ResourceLocation SIGNS = Noirm.id("textures/gui/gym/seals.png");
    static final String[] NAMES = {"rat", "ox", "tiger", "hare", "dragon", "snake", "horse", "ram", "monkey", "bird", "dog", "boar"};
    /** The rows of the keyboard, the middle one first (that is where the fingers lie). */
    private static final int[] KEYS = {GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_F, GLFW.GLFW_KEY_Q, GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_E, GLFW.GLFW_KEY_R,
            GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_V};
    /** Which seal lies under which key, so that the first four are ones that fire and lightning use a lot. */
    private static final int[] SEAL = {2, 5, 7, 11, 1, 8, 3, 6, 0, 9, 10, 4};
    private final ArrayDeque<Integer> next = new ArrayDeque<>();
    private float left = 1f;
    private long hitAt;
    private int last = -1;

    SealsScreen() {
        super("seals");
    }

    private int known() {
        return Math.min(12, 4 + points / 8);
    }

    /** Ticks they have for one. */
    private float time() {
        return Math.max(6f, 40f * (float) Math.pow(0.965, points));
    }

    private int deal() {
        int k;
        do {
            k = random.nextInt(known());
        } while (!next.isEmpty() && k == next.peekLast());
        return k;
    }

    @Override
    void play() {
        while (next.size() < 5) {
            next.add(deal());
        }
        if (ticks < 30) {
            return;
        }
        left -= 1f / time();
        if (left <= 0f) {
            next.poll();
            left = 1f;
            wrong();
        }
        GymView.Shown s = GymView.of(minecraft.player);
        if (s != null && last >= 0) {
            s.rate = 0f;
            s.phase = s.phaseBefore = (SEAL[last] + 0.5f) / 12f;
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        for (int i = 0; i < KEYS.length; i++) {
            if (KEYS[i] == key) {
                if (overAt == 0 && ticks >= 24 && !next.isEmpty()) {
                    if (next.peek() == i) {
                        last = next.poll();
                        left = 1f;
                        hitAt = System.currentTimeMillis();
                        right(1);
                        sound(SoundEvents.WOODEN_BUTTON_CLICK_ON, 0.7f, 0.8f + 0.05f * i);
                        sound(SoundEvents.PLAYER_ATTACK_WEAK, 0.35f, 1.5f);
                        if (points % 8 == 0) {
                            sound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 0.8f + points * 0.01f);
                        }
                    } else {
                        wrong();
                    }
                }
                return true;
            }
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
        int y = height - 84;
        g.fillGradient(0, height - 150, width, height, 0x000A0706, 0xC00A0706);
        List<Integer> row = new ArrayList<>(next);
        float slide = Mth.clamp((System.currentTimeMillis() - hitAt) / 110f, 0f, 1f);
        for (int i = row.size() - 1; i >= 0; i--) {
            float at = i + 1f - slide, size = i == 0 ? Mth.lerp(slide, 40f, 62f) : 40f;
            float x = width / 2f + (at == 0 ? 0 : at * 56f);
            float alpha = i == 0 ? 1f : Math.max(0.15f, 0.75f - i * 0.17f);
            int key = row.get(i);
            cell(g, SIGNS, x + 1.5f, y + 1.5f, size, size, SEAL[key], 96, 96, 12, SHADE, alpha * 0.8f);
            cell(g, SIGNS, x, y, size, size, SEAL[key], 96, 96, 12, i == 0 && left < 0.35f ? BLOOD : INK, alpha);
            String letter = String.valueOf(GLFW.glfwGetKeyName(KEYS[key], 0)).toUpperCase(java.util.Locale.ROOT);
            HudKit.text(g, font, letter, Math.round(x - font.width(letter) / 2f), Math.round(y + size / 2f + 3), i == 0 ? GOLD : Theme.TEXT_DIM, alpha);
        }
        if (!row.isEmpty()) {
            Component name = Component.translatable("seal.noirm." + NAMES[SEAL[row.get(0)]]);
            HudKit.text(g, font, name, Math.round(width / 2f - 44 - font.width(name)), y - 4, Theme.TEXT_DIM, 1f);
            int w = Math.round(76 * Mth.clamp(left, 0f, 1f));
            g.fill(width / 2 - w / 2, y + 47, width / 2 + w / 2, y + 49, left < 0.35f ? BLOOD : INK);
        }
    }
}
