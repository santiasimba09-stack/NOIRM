package com.noirm.client.workout.mind;

import com.noirm.client.ui.HudKit;
import com.noirm.registry.NoirmItems;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Things on a cloth. The light goes out for a moment, and one of them lies somewhere else. Which? */
final class MatScreen extends MindScreen {
    private static final int LOOK = 70, DARK = 14, ACROSS = 6, DOWN = 4;
    private final List<ItemStack> things = new ArrayList<>();
    private int[] at = new int[0];
    private int moved = -1, clock, answered = -1;

    MatScreen() {
        super("mat");
    }

    @Override
    boolean front() {
        return false;
    }

    private void lay() {
        List<Item> all = new ArrayList<>(List.of(Items.APPLE, Items.BOOK, Items.CLOCK, Items.COMPASS, Items.FEATHER, Items.FLINT, Items.LANTERN, Items.SHEARS, Items.BELL, Items.BONE, Items.KELP,
                Items.GOLDEN_CARROT, Items.PAPER, Items.STRING, Items.BOWL, NoirmItems.RUN_FLAG.get()));
        for (String id : new String[] {"kunai", "shuriken", "senbon", "onigiri", "dango", "soldier_pill"}) {
            Item it = BuiltInRegistries.ITEM.get(new ResourceLocation("noirm", id));
            if (it != Items.AIR) {
                all.add(it);
            }
        }
        Collections.shuffle(all, random);
        int n = Math.min(14, 4 + points);
        things.clear();
        List<Integer> places = new ArrayList<>();
        for (int i = 0; i < ACROSS * DOWN; i++) {
            places.add(i);
        }
        Collections.shuffle(places, random);
        at = new int[n];
        for (int i = 0; i < n; i++) {
            things.add(new ItemStack(all.get(i)));
            at[i] = places.get(i);
        }
        moved = random.nextInt(n);
        clock = 0;
        answered = -1;
    }

    private int free() {
        while (true) {
            int p = random.nextInt(ACROSS * DOWN);
            boolean taken = false;
            for (int a : at) {
                taken |= a == p;
            }
            if (!taken) {
                return p;
            }
        }
    }

    @Override
    void play() {
        if (things.isEmpty()) {
            lay();
        }
        clock++;
        int look = Math.max(40, LOOK + things.size() * 4 - points * 5);
        if (clock == look) {
            sound(SoundEvents.CANDLE_EXTINGUISH, 1f, 0.8f);
        } else if (clock == look + DARK) {
            at[moved] = free();
            sound(SoundEvents.FLINTANDSTEEL_USE, 0.6f, 1.2f);
        } else if (clock > look + DARK) {
            if (answered >= 0 && clock > 100000 + 22) {
                things.clear();
            } else if (answered < 0 && clock > look + DARK + 160) {
                answer(-2);
            }
        }
        dark = clock >= look && clock < look + DARK;
        open = clock >= look + DARK;
    }

    private boolean dark, open;

    private void answer(int i) {
        if (i == moved) {
            right(1);
            sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 1f + points * 0.05f);
        } else {
            wrong();
        }
        answered = Math.max(0, i);
        clock = 100000;
    }

    private float px(int place) {
        return width / 2f + (place % ACROSS - (ACROSS - 1) / 2f) * 38f;
    }

    private float py(int place) {
        return height / 2f + 14 + (place / ACROSS - (DOWN - 1) / 2f) * 34f;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (overAt == 0 && open && answered < 0) {
            for (int i = 0; i < things.size(); i++) {
                if (Math.abs(mx - px(at[i])) < 17 && Math.abs(my - py(at[i])) < 16) {
                    answer(i);
                    break;
                }
            }
        }
        return true;
    }

    @Override
    void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0x900A0706);
        int w = ACROSS * 38 + 26, h = DOWN * 34 + 24, x = (width - w) / 2, y = Math.round(height / 2f + 14 - h / 2f);
        g.fill(x + 3, y + 3, x + w + 3, y + h + 3, 0x90000000);
        g.fill(x, y, x + w, y + h, 0xFF20140F);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xFF7A2A22);
        g.fill(x + 6, y + 6, x + w - 6, y + h - 6, 0xFFB9A583);
        for (int i = 0; i < h - 14; i += 3) { // the weave
            g.fill(x + 7, y + 7 + i, x + w - 7, y + 8 + i, 0x18000000);
        }
        if (dark) {
            g.fill(0, 0, width, height, 0xFF050304);
            return;
        }
        for (int i = 0; i < things.size() && i < at.length; i++) {
            float cx = px(at[i]), cy = py(at[i]);
            boolean on = open && answered < 0 && Math.abs(mouseX - cx) < 17 && Math.abs(mouseY - cy) < 16;
            float size = on ? 1.9f : 1.65f;
            if (answered >= 0 && i == moved) {
                g.fill(Math.round(cx) - 16, Math.round(cy) - 15, Math.round(cx) + 16, Math.round(cy) + 15, good ? 0x80FFC94A : 0x80C23A2C);
            }
            g.pose().pushPose();
            g.pose().translate(cx - 8 * size, cy - 8 * size, 0);
            g.pose().scale(size, size, 1f);
            g.renderItem(things.get(i), 0, 0);
            g.pose().popPose();
        }
        if (open && answered < 0) {
            Component q = Component.translatable("mind.noirm.mat.which");
            HudKit.text(g, font, q, (width - font.width(q)) / 2, y - 14, GOLD, Mth.clamp(1f, 0f, 1f));
        }
    }
}
