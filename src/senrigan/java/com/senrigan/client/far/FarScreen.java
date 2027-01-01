package com.senrigan.client.far;

import com.noirm.client.speed.Speed;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.ScreenMotion;
import com.noirm.client.ui.Skin;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.client.ui.UiSounds;
import com.senrigan.SenriganClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.Locale;
import java.util.function.DoubleSupplier;

/** How far you see and how it looks: every choice shows at once in the land beside the page. */
public final class FarScreen extends Screen implements NoirmStyled {
    /** One row of choices. The names of the choices are in the lang files unless they are numbers. */
    private record Row(String key, double[] values, String[] names, DoubleSupplier now, java.util.function.DoubleConsumer set) {}

    private static final Row[] ROWS = {
            new Row("distance", new double[] {0, 2, 4, 8, 12, 16, 24}, null, () -> SenriganClientConfig.FAR.get(), v -> SenriganClientConfig.FAR.set((int) v)),
            row("fine", SenriganClientConfig.FAR_FINE, new double[] {6, 3.5, 2, 1.25}, "coarse", "plain", "fine", "finest"),
            row("ink", SenriganClientConfig.FAR_INK, new double[] {0, .5, 1}, "none", "some", "full"),
            row("tall", SenriganClientConfig.FAR_TALL, new double[] {0, 1.5, 3}, "true", "tall", "painting"),
            new Row("memory", new double[] {96, 192, 384, 768}, null, () -> SenriganClientConfig.FAR_MEMORY.get(), v -> SenriganClientConfig.FAR_MEMORY.set((int) v)),
    };
    private static final int STEP = 31;

    private final Screen back;
    private final ScreenMotion motion = new ScreenMotion();
    private final HoverTracker hover = new HoverTracker();
    private int px, py, pw, ph;

    public FarScreen(Screen back) {
        super(Component.translatable("senrigan.far.title"));
        this.back = back;
    }

    private static Row row(String key, ForgeConfigSpec.DoubleValue option, double[] values, String... names) {
        return new Row(key, values, names, option::get, option::set);
    }

    @Override
    protected void init() {
        pw = Math.min(width - 12, 250);
        ph = Math.min(height - 8, 36 + ROWS.length * STEP + 48);
        px = Math.min(16, (width - pw) / 2);
        py = (height - ph) / 2;
        if (!motion.started()) {
            motion.open();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int rowY(int i) {
        return py + 32 + i * STEP;
    }

    /** The choice nearest to what is set. */
    private static int chosen(Row r) {
        int best = 0;
        for (int i = 1; i < r.values.length; i++) {
            if (Math.abs(r.values[i] - r.now.getAsDouble()) < Math.abs(r.values[best] - r.now.getAsDouble())) {
                best = i;
            }
        }
        return best;
    }

    private static Component name(Row r, int i) {
        return r.names != null ? Component.translatable("senrigan.far." + r.key + "." + r.names[i])
                : r.values[i] == 0 ? Component.translatable("senrigan.far.off") : Component.literal(String.valueOf((int) r.values[i]));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        motion.tick();
        motion.begin(g);
        Skin.panel(g, px, py, pw, ph);
        Ui.header(g, font, px + 10, py + 8, pw - 20, "千", Theme.SEAL, title, null, Theme.TEXT_DIM);
        int x = px + 10, w = pw - 20;
        Component tip = null;
        for (int i = 0; i < ROWS.length; i++) {
            Row r = ROWS[i];
            int y = rowY(i), on = chosen(r);
            Ui.text(g, font, Component.translatable("senrigan.far." + r.key), x, y, w, Theme.TEXT);
            for (int k = 0; k < r.values.length; k++) {
                Ui.segment(g, font, x, y + 10, w, 15, k, r.values.length, name(r, k), k == on,
                        hover.get(i * 10 + k, mx, my, Ui.segX(x, w, k, r.values.length), y + 10, Ui.segW(w, k, r.values.length), 15), Theme.GOLD);
            }
            if (Ui.in(mx, my, x, y, w, 25)) {
                tip = Component.translatable("senrigan.far." + r.key + ".tip");
            }
        }
        int y = rowY(ROWS.length) + 2;
        Component now = FarView.on() ? Component.translatable("senrigan.far.now", Math.round(Speed.fps()), String.format(Locale.ROOT, "%.1f", FarView.tree().facesDrawn / 1e6), FarView.gpu().used() >> 20)
                : Component.translatable(SenriganClientConfig.FAR.get() == 0 ? "senrigan.far.now.off" : "senrigan.far.now.nowhere");
        Ui.text(g, font, now, x, y, w, Theme.TEXT_DIM);
        Ui.button(g, font, x, y + 14, w, 16, Component.translatable("gui.done"), hover.get(99, mx, my, x, y + 14, w, 16), true, Theme.GOLD, true);
        motion.end(g);
        super.render(g, mx, my, partial);
        if (tip != null) {
            g.renderTooltip(font, font.split(tip, 210), Math.max(mx, px + pw - 6), my);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = px + 10, w = pw - 20;
        for (int i = 0; button == 0 && i < ROWS.length; i++) {
            Row r = ROWS[i];
            for (int k = 0; k < r.values.length; k++) {
                if (Ui.in(mx, my, Ui.segX(x, w, k, r.values.length), rowY(i) + 10, Ui.segW(w, k, r.values.length), 15)) {
                    r.set.accept(r.values[k]);
                    UiSounds.click();
                    return true;
                }
            }
        }
        if (button == 0 && Ui.in(mx, my, x, rowY(ROWS.length) + 16, w, 16)) {
            onClose();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void onClose() {
        SenriganClientConfig.SPEC.save();
        motion.close(() -> Minecraft.getInstance().setScreen(back));
        UiSounds.close();
    }
}
