package com.noirm.client.wear;

import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.ScreenMotion;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.network.NoirmNetwork;
import com.noirm.sound.NoirmSounds;
import com.noirm.weapon.Smithing;
import com.noirm.weapon.WeaponCare;
import com.noirm.weapon.WeaponPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The forge: pick one of your weapons on the left, then heat it (hold, let go at the right glow), hammer it (six blows, each as the ring closes on
 * the spot) and quench it (when the colour has run far enough). Beside it, the colours of wrap, guard and cord, and a line for the steel.
 */
public class ForgeScreen extends Screen implements NoirmStyled {
    private enum Step { PICK, HEAT, HAMMER, COOL, DONE }

    private static final int BLOWS = 6, RING = 26, ROW = 22;
    /** The right heat: between these (of the bar), best in the middle. */
    private static final float HOT = 0.70f, TOO_HOT = 0.86f;

    private final ScreenMotion motion = new ScreenMotion();
    private final List<Integer> slots = new ArrayList<>();
    private final int[] colours = {-1, -1, -1};
    private final Random random = new Random();
    private Step step = Step.PICK;
    private int px, py, pw, ph, chosen = -1, blow, ticks, scroll;
    private float heat, heatScore, hammerScore, coolScore, cool, spotX, spotY, spark;
    private boolean heating, heatDone;
    private EditBox engraving;

    public ForgeScreen() {
        super(Component.translatable("screen.noirm.forge"));
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new ForgeScreen());
    }

    @Override
    protected void init() {
        pw = Math.min(width - 16, 420);
        ph = Math.min(height - 8, 236);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        list();
        String text = engraving == null ? "" : engraving.getValue();
        engraving = addRenderableWidget(new EditBox(font, rx() + 2, py + ph - 26, rw() - 74, 16, Component.translatable("screen.noirm.forge.engraving")));
        engraving.setMaxLength(Smithing.ENGRAVING);
        engraving.setHint(Component.translatable("screen.noirm.forge.engraving").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        engraving.setValue(text);
        if (chosen < 0 && !slots.isEmpty()) {
            choose(slots.contains(minecraft.player.getInventory().selected) ? minecraft.player.getInventory().selected : slots.get(0));
        }
        if (!motion.started()) {
            motion.open();
        }
    }

    private void list() {
        slots.clear();
        var inventory = minecraft.player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (WeaponCare.isWeapon(inventory.getItem(i))) {
                slots.add(i);
            }
        }
    }

    private void choose(int slot) {
        chosen = slot;
        for (int i = 0; i < 3; i++) {
            colours[i] = Smithing.colour(weapon(), i + 1);
        }
        engraving.setValue(Smithing.engraving(weapon()));
        step = Step.PICK;
    }

    private ItemStack weapon() {
        return chosen < 0 ? ItemStack.EMPTY : minecraft.player.getInventory().getItem(chosen);
    }

    private int lx() {
        return px + 10;
    }

    private int lw() {
        return 116;
    }

    private int rx() {
        return lx() + lw() + 10;
    }

    private int rw() {
        return px + pw - 10 - rx();
    }

    private int top() {
        return py + 30;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        motion.close(super::onClose);
    }

    private void play(SoundEvent sound, float pitch, float volume) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ------------------------------------------------------------------ the game

    @Override
    public void tick() {
        motion.tick();
        engraving.tick();
        ticks++;
        spark = Math.max(0, spark - 0.12f);
        if (step == Step.HEAT && !heatDone) {
            if (heating) {
                heat = Math.min(1f, heat + 0.013f + heat * 0.012f);
                if (heat >= 1f) {
                    heatOver();
                }
            }
        } else if (step == Step.HAMMER) {
            if (ticks > RING + 4) { // missed it
                strike(0f);
            }
        } else if (step == Step.COOL) {
            cool = Math.min(1f, cool + 0.017f);
            if (cool >= 1f) {
                quench();
            }
        }
    }

    private void begin() {
        if (weapon().isEmpty() || !Smithing.canPay(minecraft.player, weapon()) || Smithing.quality(weapon()) >= 0 && Smithing.step(weapon()) >= Smithing.TOP) {
            return;
        }
        step = Step.HEAT;
        heat = 0;
        heating = heatDone = false;
        hammerScore = 0;
        blow = 0;
        cool = 0;
    }

    private void heatOver() {
        heatDone = true;
        heating = false;
        float mid = (HOT + TOO_HOT) / 2, off = Math.abs(heat - mid) / ((TOO_HOT - HOT) / 2);
        heatScore = off <= 0.35f ? 1f : off <= 1f ? 1f - (off - 0.35f) * 0.5f : Mth.clamp(0.62f - (off - 1f) * 0.22f, 0f, 1f);
        play(NoirmSounds.WEAPON_FORGE.get(), 0.7f, 0.5f);
        step = Step.HAMMER;
        nextSpot();
    }

    private void nextSpot() {
        ticks = 0;
        spotX = 0.12f + random.nextFloat() * 0.76f;
        spotY = 0.35f + random.nextFloat() * 0.3f;
    }

    private void strike(float score) {
        hammerScore += score / BLOWS;
        spark = 0.4f + score * 0.6f;
        play(NoirmSounds.WEAPON_FORGE.get(), 0.8f + score * 0.35f, 0.5f + score * 0.5f);
        if (++blow >= BLOWS) {
            step = Step.COOL;
            cool = 0;
        } else {
            nextSpot();
        }
    }

    private static float best() {
        return 0.68f;
    }

    private void quench() {
        float off = Math.abs(cool - best());
        coolScore = off < 0.045f ? 1f : Mth.clamp(1f - (off - 0.045f) * 3.2f, 0f, 1f);
        step = Step.DONE;
        ticks = 0;
        NoirmNetwork.sendToServer(new WeaponPackets.Work(chosen, heatScore, hammerScore, coolScore));
    }

    // ------------------------------------------------------------------ the hands

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        int by = top();
        for (int i = scroll; i < slots.size() && by + ROW <= py + ph - 8; i++, by += ROW) {
            if (Ui.in(mx, my, lx(), by, lw(), ROW - 2) && (step == Step.PICK || step == Step.DONE)) {
                choose(slots.get(i));
                return true;
            }
        }
        int ax = rx(), aw = rw(), ay = top() + 26;
        switch (step) {
            case PICK, DONE -> {
                if (Ui.in(mx, my, ax + aw / 2 - 50, ay + 42, 100, 18)) {
                    begin();
                    return true;
                }
            }
            case HEAT -> {
                heating = true;
                return true;
            }
            case HAMMER -> {
                float left = Math.abs(ticks + minecraft.getFrameTime() - RING) / 6f;
                float far = (float) (Math.hypot(mx - (ax + spotX * aw), my - (ay + spotY * 64)) / 13);
                strike(Mth.clamp(1.15f - left * 0.55f, 0f, 1f) * Mth.clamp(1.6f - far, 0f, 1f));
                return true;
            }
            case COOL -> {
                quench();
                return true;
            }
        }
        for (int part = 0; part < 3; part++) {
            int cy = dyes() + part * 13;
            for (int c = -1; c < 16; c++) {
                if (Ui.in(mx, my, swatch(c), cy, 9, 9)) {
                    colours[part] = c < 0 ? -1 : colour(c);
                    dress();
                    return true;
                }
            }
        }
        if (Ui.in(mx, my, ax + aw - 68, py + ph - 27, 68, 18)) {
            dress();
            return true;
        }
        return false;
    }

    private void dress() {
        if (!weapon().isEmpty()) {
            play(NoirmSounds.WEAPON_SHEATHE.get(), 1.4f, 0.4f);
            NoirmNetwork.sendToServer(new WeaponPackets.Dress(chosen, colours[0], colours[1], colours[2], engraving.getValue()));
        }
    }

    private static int colour(int dye) {
        float[] c = DyeColor.byId(dye).getTextureDiffuseColors();
        return (int) (c[0] * 255) << 16 | (int) (c[1] * 255) << 8 | (int) (c[2] * 255);
    }

    private int dyes() {
        return top() + 102;
    }

    private int swatch(int c) {
        return rx() + 44 + (c + 1) * Math.min(11, (rw() - 46) / 17);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (step == Step.HEAT && heating) {
            heatOver();
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double by) {
        scroll = Mth.clamp(scroll - (int) Math.signum(by), 0, Math.max(0, slots.size() - (ph - 40) / ROW));
        return true;
    }

    // ------------------------------------------------------------------ the picture

    private static int glow(float heat) {
        int[] stops = {0x4A4E58, 0x6A2A22, 0xB8361C, 0xF07A20, 0xFFD070, 0xFFFBE8};
        float t = Mth.clamp(heat, 0, 0.999f) * (stops.length - 1);
        int i = (int) t;
        float k = t - i;
        int out = 0xFF000000;
        for (int s = 0; s <= 16; s += 8) {
            out |= Math.round(Mth.lerp(k, stops[i] >> s & 255, stops[i + 1] >> s & 255)) << s;
        }
        return out;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        Ui.panel(g, px, py, pw, ph);
        Ui.header(g, font, px + 10, py + 6, pw - 20, "鍛", Theme.SEAL, title, null, Theme.TEXT_DIM);
        int y = top();
        for (int i = scroll; i < slots.size() && y + ROW <= py + ph - 8; i++, y += ROW) {
            ItemStack s = minecraft.player.getInventory().getItem(slots.get(i));
            boolean over = Ui.in(mx, my, lx(), y, lw(), ROW - 2);
            Ui.row(g, lx(), y, lw(), ROW - 2, over ? 1 : 0, slots.get(i) == chosen, Theme.GOLD);
            g.renderItem(s, lx() + 2, y + 2);
            Ui.text(g, font, s.getHoverName(), lx() + 21, y + 2, lw() - 24, Theme.TEXT);
            Ui.small(g, font, Smithing.quality(s) < 0 ? Component.translatable("screen.noirm.forge.unworked") : Smithing.label(s), lx() + 21, y + 12, 0.75f, Theme.TEXT_DIM);
        }
        int ax = rx(), aw = rw(), ay = top() + 26;
        if (slots.isEmpty()) {
            Ui.wrap(g, font, Component.translatable("screen.noirm.forge.nothing"), ax, top(), aw, py + ph, Theme.TEXT_DIM);
        }
        Component line = switch (step) {
            case PICK -> Component.translatable("screen.noirm.forge.pick");
            case HEAT -> Component.translatable("screen.noirm.forge.heat");
            case HAMMER -> Component.translatable("screen.noirm.forge.hammer", BLOWS - blow);
            case COOL -> Component.translatable("screen.noirm.forge.cool");
            case DONE -> Component.translatable("screen.noirm.forge.done", Math.round((heatScore + hammerScore + coolScore) / 3 * 100));
        };
        Ui.wrap(g, font, line, ax, top(), aw, top() + 24, Theme.TEXT);
        Ui.well(g, ax, ay, aw, 66);
        g.enableScissor(ax + 1, ay + 1, ax + aw - 1, ay + 65);
        work(g, ax, ay, aw, mx, my, partial);
        g.disableScissor();
        for (int part = 0; part < 3; part++) {
            int cy = dyes() + part * 13;
            Ui.small(g, font, Component.translatable("screen.noirm.forge.part." + (part + 1)), ax, cy + 1, 0.85f, Theme.TEXT_DIM);
            for (int c = -1; c < 16; c++) {
                int x = swatch(c), tone = c < 0 ? Theme.RAISED : 0xFF000000 | colour(c);
                boolean on = colours[part] == (c < 0 ? -1 : colour(c));
                g.fill(x, cy, x + 9, cy + 9, on ? Theme.GOLD : Theme.HAIRLINE);
                g.fill(x + 1, cy + 1, x + 8, cy + 8, tone);
                if (c < 0) {
                    g.fill(x + 2, cy + 4, x + 7, cy + 5, Theme.TEXT_DIM);
                }
            }
        }
        boolean over = Ui.in(mx, my, ax + aw - 68, py + ph - 27, 68, 18);
        Ui.button(g, font, ax + aw - 68, py + ph - 27, 68, 18, Component.translatable("screen.noirm.forge.engrave"), over ? 1 : 0, !weapon().isEmpty(), Theme.GOLD, false);
        super.render(g, mx, my, partial);
        if (mx >= lx() && mx < lx() + 20) {
            int i = scroll + (my - top()) / ROW;
            if (my >= top() && i < slots.size()) {
                g.renderTooltip(font, minecraft.player.getInventory().getItem(slots.get(i)), mx, my);
            }
        }
    }

    private void work(GuiGraphics g, int ax, int ay, int aw, int mx, int my, float partial) {
        ItemStack weapon = weapon();
        if (step == Step.PICK || step == Step.DONE) {
            if (weapon.isEmpty()) {
                return;
            }
            big(g, weapon, ax + 34, ay + 32, 3f);
            boolean top = Smithing.quality(weapon) >= 0 && Smithing.step(weapon) >= Smithing.TOP;
            int x = ax + 74;
            Ui.text(g, font, weapon.getHoverName(), x, ay + 6, aw - 78, Theme.TEXT);
            Ui.text(g, font, Smithing.quality(weapon) < 0 ? Component.translatable("screen.noirm.forge.unworked") : Smithing.label(weapon), x, ay + 17, aw - 78, Theme.TEXT_DIM);
            if (top) {
                return;
            }
            for (ItemStack ask : Smithing.cost(weapon)) {
                int have = minecraft.player.getInventory().countItem(ask.getItem());
                g.renderItem(ask, x - 2, ay + 26);
                boolean ok = have >= ask.getCount() || minecraft.player.getAbilities().instabuild;
                g.drawString(font, Math.min(have, 99) + "/" + ask.getCount(), x + 16, ay + 31, ok ? Theme.GREEN : Theme.RED);
                x += 48;
            }
            boolean over = Ui.in(mx, my, ax + aw / 2 - 50, ay + 42, 100, 18);
            Ui.button(g, font, ax + aw / 2 - 50, ay + 44, 100, 18, Component.translatable(Smithing.quality(weapon) < 0 ? "screen.noirm.forge.start" : "screen.noirm.forge.next", Smithing.step(weapon) + 1),
                    over ? 1 : 0, Smithing.canPay(minecraft.player, weapon), Theme.GOLD, true);
            return;
        }
        float now = step == Step.HEAT ? heat + (heating ? partial * 0.02f : 0) : step == Step.HAMMER ? Math.max(0.45f, heat - blow * 0.05f) : Mth.lerp(cool, heat * 0.75f, 0.02f);
        // coals, and the bar of steel on them
        for (int i = 0; i < aw; i += 5) {
            float f = 0.35f + 0.25f * Mth.sin(i * 0.7f + ticks * 0.13f) + (heating ? 0.25f : 0);
            g.fill(ax + i, ay + 58 - (i * 7 % 5), ax + i + 6, ay + 66, glow(f * (step == Step.COOL ? 0.2f : 0.8f)));
        }
        int bx = ax + 14, bw = aw - 28, cy = ay + 30;
        int tone = glow(now);
        for (int i = 0; i < bw; i++) { // the blade: straight back, a point at the end
            float t = i / (float) bw, half = t < 0.88f ? 8 : 8 * (1 - (t - 0.88f) / 0.12f);
            float local = step == Step.COOL ? now + 0.12f * Mth.sin(t * 9 + ticks * 0.05f) : now - Math.abs(t - 0.5f) * 0.22f;
            g.fill(bx + i, cy - 8 + Math.round(8 - half) / 2, bx + i + 1, cy + Math.round(half), glow(local));
            g.fill(bx + i, cy + Math.round(half) - 2, bx + i + 1, cy + Math.round(half), glow(Math.min(1, local + 0.15f)));
        }
        g.fill(ax + 4, cy - 3, bx, cy + 4, 0xFF3A2A1C);
        switch (step) {
            case HEAT -> {
                int barY = ay + 6;
                g.fill(bx, barY, bx + bw, barY + 5, Theme.WELL);
                g.fill(bx + Math.round(bw * HOT), barY, bx + Math.round(bw * TOO_HOT), barY + 5, 0xFF8A5A20);
                g.fill(bx, barY + 1, bx + Math.round(bw * now), barY + 4, tone);
                g.fill(bx + Math.round(bw * now) - 1, barY - 1, bx + Math.round(bw * now) + 1, barY + 6, Theme.TEXT);
            }
            case HAMMER -> {
                int sx = ax + Math.round(spotX * aw), sy = ay + Math.round(spotY * 64);
                float r = Math.max(0, RING - ticks - partial) * 1.1f + 7;
                circle(g, sx, sy, 7, 0xFFFFF0C0);
                circle(g, sx, sy, r, Math.abs(ticks + partial - RING) < 3 ? Theme.GREEN : Theme.GOLD);
                if (spark > 0) {
                    Random s = new Random(blow);
                    for (int i = 0; i < 26; i++) {
                        double a = s.nextDouble() * Math.PI * 2, d = (1 - spark) * (14 + s.nextInt(40));
                        int x = (int) (ax + aw / 2f + Math.cos(a) * d * 1.8), y = (int) (cy + Math.sin(a) * d);
                        g.fill(x, y, x + 2, y + 1, glow(0.6f + spark * 0.4f));
                    }
                }
            }
            case COOL -> {
                int barY = ay + 6, good = bx + Math.round(bw * best());
                g.fill(bx, barY, bx + bw, barY + 5, Theme.WELL);
                g.fill(good - Math.round(bw * 0.045f), barY, good + Math.round(bw * 0.045f), barY + 5, 0xFF2C7F9F);
                int x = bx + Math.round(bw * Math.min(1f, cool + partial * 0.017f));
                g.fill(x - 1, barY - 1, x + 1, barY + 6, Theme.TEXT);
            }
            default -> { }
        }
    }

    private void big(GuiGraphics g, ItemStack stack, int cx, int cy, float k) {
        g.pose().pushPose();
        g.pose().translate(cx - 8 * k, cy - 8 * k, 0);
        g.pose().scale(k, k, 1);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    private static void circle(GuiGraphics g, int cx, int cy, float r, int tone) {
        int n = Math.max(16, Math.round(r * 5));
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            int x = (int) Math.round(cx + Math.cos(a) * r), y = (int) Math.round(cy + Math.sin(a) * r);
            g.fill(x, y, x + 1, y + 1, tone);
        }
    }
}
