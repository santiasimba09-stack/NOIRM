package com.noirm.client.jutsu;

import com.noirm.clan.Nature;
import com.noirm.client.ClientJutsuCatalog;
import com.noirm.client.ClientPowers;
import com.noirm.client.eyes.IrisArt;
import com.noirm.client.eyes.MangekyoWheel;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.UiSounds;
import com.noirm.jutsu.JutsuBook;
import com.noirm.network.JutsuCatalogPacket;
import com.noirm.network.PowerPackets;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * All sixteen jutsu at once, while the wheel key is held: each page is a quarter, clockwise from the top. Letting go over one casts it; 1-4 cast of the
 * quarter pointed at; a right click puts that quarter on the quick bar instead. Alone, the world slows down meanwhile.
 */
public final class JutsuWheel extends Screen {
    private static final float QUARTER = Mth.HALF_PI, GAP = 0.05f, SLOT = (QUARTER - GAP * 2) / JutsuBook.PAGE;
    private final long born = Anim.now();
    private final HoverTracker hover = new HoverTracker();
    private int picked = -1, quarter = QuickBar.page();

    JutsuWheel() {
        super(Component.translatable("key.noirm.jutsu_wheel"));
        UiSounds.open();
    }

    private float outer() {
        return Math.min(Math.min(width * 0.32f, height * 0.36f), 190);
    }

    private float cy() {
        return height * 0.42f;
    }

    /** Where a slot's slice begins; the first page starts at the top left so that its middle is straight up. */
    private static float from(int slot) {
        return -Mth.HALF_PI - QUARTER / 2 + slot / JutsuBook.PAGE * QUARTER + GAP + slot % JutsuBook.PAGE * SLOT;
    }

    private void point(double mx, double my) {
        float dx = (float) mx - width / 2f, dy = (float) my - cy();
        picked = -1;
        if (dx * dx + dy * dy < outer() * outer() * 0.11f) {
            return;
        }
        float at = Mth.positiveModulo((float) Mth.atan2(dy, dx) + Mth.HALF_PI + QUARTER / 2, Mth.TWO_PI);
        quarter = Math.min(JutsuBook.PAGES - 1, (int) (at / QUARTER));
        int in = Mth.clamp((int) ((at - quarter * QUARTER - GAP) / SLOT), 0, JutsuBook.PAGE - 1);
        picked = quarter * JutsuBook.PAGE + in;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        com.noirm.time.TimeFlow.set(0.4f); // playing alone, the fight waits a little while you choose
        point(mouseX, mouseY);
        PowerPackets.SyncPowers powers = ClientPowers.get();
        if (powers == null) {
            return;
        }
        float t = Anim.clamp01((Anim.now() - born) / 170f), alpha = Anim.easeOutCubic(t);
        float cx = width / 2f, cy = cy(), r = outer() * (0.6f + 0.4f * Anim.easeOutBack(t));
        g.fill(0, 0, width, height, Theme.alpha(0xFF07060A, 0.45f * alpha));
        ResourceLocation at = picked < 0 ? null : QuickBar.slot(picked);
        int tint = at == null ? 0xFFCDBE9E : JutsuIcon.color(at);
        IrisArt.halo(g, cx, cy, r * 0.8f, r * 1.35f, Theme.alpha(tint, 0.16f), tint & 0xFFFFFF, alpha);
        for (int p = 0; p < JutsuBook.PAGES; p++) {
            float on = hover.get(100 + p, p == quarter && picked >= 0);
            float mid = -Mth.HALF_PI + p * QUARTER;
            float a0 = mid - QUARTER / 2 + GAP * 0.6f, a1 = mid + QUARTER / 2 - GAP * 0.6f;
            boolean top = p == QuickBar.page();
            int rim = top ? Theme.GOLD : 0xFF8A7F72;
            IrisArt.wedge(g, cx, cy, r * 0.36f, r * 0.385f, a0, a1, Theme.mix(rim, 0xFFFFFFFF, on * 0.4f), rim, alpha * (0.5f + 0.5f * on));
            MangekyoWheel.glyph(g, font, QuickBar.sign(p), cx + Mth.cos(mid) * r * 0.27f, cy + Mth.sin(mid) * r * 0.27f, 1f + 0.35f * on, Theme.mix(rim, 0xFFFFFFFF, on * 0.5f), alpha);
        }
        for (int slot = 0; slot < JutsuBook.SLOTS; slot++) {
            slice(g, powers, slot, cx, cy, r, alpha);
        }
        middle(g, powers, at, cx, cy, r, alpha);
    }

    private void slice(GuiGraphics g, PowerPackets.SyncPowers powers, int slot, float cx, float cy, float r, float alpha) {
        ResourceLocation id = QuickBar.slot(slot);
        PowerPackets.JutsuEntry known = id == null ? null : ClientPowers.entry(id.toString());
        float hv = hover.get(slot, slot == picked && known != null), push = r * 0.05f * hv;
        float a0 = from(slot) + 0.012f, a1 = from(slot) + SLOT - 0.012f, in = r * 0.41f, out = r + push;
        int rest = ClientPowers.cooldown(slot), color = known == null ? 0xFF5A5258 : JutsuIcon.color(id);
        boolean ready = known != null && rest <= 0 && QuickBar.affordable(known);
        int dark = 0xFF100D12;
        IrisArt.wedge(g, cx, cy, in, out, a0, a1, Theme.alpha(Theme.mix(dark, color, known == null ? 0.02f : ready ? 0.10f + 0.25f * hv : 0.05f), 0.86f),
                Theme.alpha(Theme.mix(dark, color, known == null ? 0.05f : ready ? 0.30f + 0.35f * hv : 0.10f), 0.86f), alpha);
        if (known == null) {
            return;
        }
        IrisArt.wedge(g, cx, cy, out - r * 0.022f, out, a0, a1, Theme.mix(color, 0xFFFFFFFF, 0.5f * hv), Theme.mix(color, 0xFFFFFFFF, 0.5f * hv), alpha * (ready ? 1f : 0.4f));
        float mid = (a0 + a1) / 2, d = r * 0.735f + push, x = cx + Mth.cos(mid) * d, y = cy + Mth.sin(mid) * d;
        float size = Math.min(r * 0.29f, SLOT * d * 0.98f) * (1 + 0.22f * hv);
        JutsuIcon.draw(g, id, x - size / 2, y - size / 2, size, ready ? 1f : 0.45f, alpha);
        if (rest > 0) {
            IrisArt.wedge(g, cx, cy, in, in + (out - in) * Math.min(1, rest / (float) Math.max(1, known.maxCooldown())), a0, a1, 0xA0000000, 0xA0000000, alpha);
            MangekyoWheel.glyph(g, font, String.valueOf(Mth.ceil(rest / 20f)), x, y, 1f, 0xFFF0E6D8, alpha);
        }
        float kd = r * 0.465f;
        MangekyoWheel.glyph(g, font, String.valueOf(slot % JutsuBook.PAGE + 1), cx + Mth.cos(mid) * kd, cy + Mth.sin(mid) * kd, 1f, Theme.mix(0xFF9A8F84, 0xFFFFFFFF, hv), alpha * 0.8f);
    }

    /** Under the wheel: what is pointed at. */
    private void middle(GuiGraphics g, PowerPackets.SyncPowers powers, ResourceLocation id, float cx, float cy, float r, float alpha) {
        JutsuCatalogPacket.Entry e = id == null ? null : ClientJutsuCatalog.get(id.toString());
        PowerPackets.JutsuEntry known = id == null ? null : ClientPowers.entry(id.toString());
        int y = Math.round(cy + outer() * 1.1f + 6);
        if (e == null || known == null) {
            Component hint = Component.translatable("screen.noirm.jutsu_wheel.hint", QuickBar.WHEEL.getTranslatedKeyMessage());
            g.drawString(font, hint, Math.round(cx - font.width(hint) / 2f), y, Theme.alpha(Theme.TEXT_DIM, alpha), true);
            return;
        }
        int color = JutsuIcon.color(id);
        Component name = com.noirm.dojutsu.Sharingan.jutsuName(id);
        Component kind = e.nature() < 0 ? Component.translatable("screen.noirm.jutsu.filter.universal") : Component.translatable(Nature.values()[e.nature()].translationKey());
        String stars = "★".repeat(Math.min(5, known.mastery())) + "☆".repeat(Math.max(0, 5 - known.mastery()));
        int rest = ClientPowers.cooldown(picked);
        Component line = Component.literal(e.rank() + "  ").append(kind).append("  " + stars + "  ").append(Component.translatable("screen.noirm.jutsu_wheel.cost", Math.round(known.cost())))
                .append(rest > 0 ? "  " + String.format(Locale.ROOT, "%.1fs", rest / 20f) : "");
        int w = Math.max(Math.round(font.width(name) * 1.3f), font.width(line));
        IrisArt.plate(g, Math.round(cx - w / 2f) - 10, y - 6, w + 20, 32, color, alpha);
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(1.3f, 1.3f, 1);
        g.drawString(font, name, -font.width(name) / 2, 0, Theme.alpha(Theme.mix(color, 0xFFFFFFFF, 0.55f), alpha), true);
        g.pose().popPose();
        g.drawString(font, line, Math.round(cx - font.width(line) / 2f), y + 14, Theme.alpha(QuickBar.affordable(known) ? Theme.TEXT_DIM : 0xFFE05048, alpha), true);
    }

    // ---------------------------------------------------------------- choosing

    private void leave() {
        QuickBar.closed();
        Minecraft.getInstance().setScreen(null);
    }

    private void choose(int slot) {
        leave();
        if (slot >= 0 && QuickBar.slot(slot) != null) {
            UiSounds.click();
            QuickBar.cast(slot);
        }
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (QuickBar.WHEEL.matches(key, scan)) {
            choose(picked);
            return true;
        }
        return super.keyReleased(key, scan, mods);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (QuickBar.WHEEL.matchesMouse(button)) {
            choose(picked);
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key >= GLFW.GLFW_KEY_1 && key < GLFW.GLFW_KEY_1 + JutsuBook.PAGE) {
            choose(quarter * JutsuBook.PAGE + key - GLFW.GLFW_KEY_1);
            return true;
        }
        if (com.noirm.client.PowerKeys.JUTSU_SCREEN.matches(key, scan)) {
            QuickBar.closed();
            Minecraft.getInstance().setScreen(new com.noirm.client.arts.ArtsScreen(-1));
            return true;
        }
        return QuickBar.WHEEL.matches(key, scan) || super.keyPressed(key, scan, mods); // (Tab must not walk through buttons)
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        point(x, y);
        if (picked >= 0) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                QuickBar.turnTo(quarter);
            } else {
                choose(picked);
            }
        }
        return true;
    }

    @Override
    public void onClose() {
        leave();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
