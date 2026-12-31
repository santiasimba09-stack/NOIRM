package com.noirm.client.workout.mind;

import com.noirm.Noirm;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** Catching leaves out of the air before they touch the ground; the red ones stay where they are. */
final class LeavesScreen extends MindScreen {
    private static final ResourceLocation LEAVES = Noirm.id("textures/gui/gym/leaves.png");

    private static final class Leaf {
        float x, y, yBefore, sway, speed, size, turn;
        int kind, age;
        long caught;
    }

    private final List<Leaf> leaves = new ArrayList<>();
    private float wait;

    LeavesScreen() {
        super("leaves");
    }

    @Override
    void play() {
        if (ticks < 20) {
            return;
        }
        float hard = 1f + ticks / 700f;
        wait -= hard;
        if (wait <= 0f) {
            wait = 16f + random.nextInt(10);
            Leaf l = new Leaf();
            l.x = 0.12f + random.nextFloat() * 0.76f;
            l.y = l.yBefore = -0.06f;
            l.sway = random.nextFloat() * 6f;
            l.speed = (0.0075f + random.nextFloat() * 0.005f) * hard;
            l.size = 24f + random.nextInt(9);
            l.turn = random.nextFloat() * 6f;
            l.kind = random.nextInt(5) == 0 ? 3 : random.nextInt(3);
            leaves.add(l);
        }
        leaves.removeIf(l -> {
            l.age++;
            l.yBefore = l.y;
            if (l.caught > 0) {
                return System.currentTimeMillis() - l.caught > 220;
            }
            l.y += l.speed * (0.65f + 0.6f * Math.abs(Mth.sin(l.age * 0.09f + l.sway)));
            if (l.y > 1.02f) {
                if (l.kind != 3) {
                    wrong();
                }
                return true;
            }
            return false;
        });
    }

    private float x(Leaf l, float partial) {
        return (l.x + 0.055f * Mth.sin((l.age + partial) * 0.09f + l.sway)) * width;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (overAt > 0) {
            return true;
        }
        Leaf best = null;
        double near = 0;
        for (Leaf l : leaves) {
            double d = Math.hypot(mx - x(l, 0), my - l.y * height);
            if (l.caught == 0 && d < l.size * 0.75 && (best == null || d < near)) {
                best = l;
                near = d;
            }
        }
        if (best == null) {
            return true;
        }
        best.caught = System.currentTimeMillis();
        if (best.kind == 3) {
            wrong();
        } else {
            right(best.y < 0.35f ? 2 : 1); // early: two
            sound(SoundEvents.AZALEA_LEAVES_BREAK, 0.9f, 1.1f);
            sound(SoundEvents.PLAYER_ATTACK_WEAK, 0.4f, 1.4f);
        }
        return true;
    }

    @Override
    void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
        for (Leaf l : leaves) {
            float gone = l.caught == 0 ? 0f : Mth.clamp((System.currentTimeMillis() - l.caught) / 220f, 0f, 1f), size = l.size * (1f + gone * 0.7f);
            g.pose().pushPose();
            g.pose().translate(x(l, partial), Mth.lerp(partial, l.yBefore, l.y) * height, 0);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotation(l.turn + 0.9f * Mth.sin((l.age + partial) * 0.09f + l.sway)));
            cell(g, LEAVES, 0, 0, size, size, l.kind, 64, 64, 4, l.caught > 0 && l.kind != 3 ? GOLD : 0xFFFFFFFF, 1f - gone);
            g.pose().popPose();
        }
    }
}
