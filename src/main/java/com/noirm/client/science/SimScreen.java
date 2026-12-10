package com.noirm.client.science;

import com.noirm.bounty.NinjaClass;
import com.noirm.entity.SparringNinja;
import com.noirm.network.NoirmNetwork;
import com.noirm.registry.NoirmEntities;
import com.noirm.science.SciencePackets;
import com.noirm.science.Simulator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The simulator pod's console (docs/WAVE_SCIENCE.md): the ninjas you've recorded on the left (newest first: class,
 * clan, power, wins and losses, best time, a pin), the chosen one turning as a hologram in the middle, and the run's
 * settings on the right: arena, how many copies, their strength, whether your crew comes. "Enter" lies you down.
 */
public class SimScreen extends Screen {
    private static final String[] ARENAS = {"grid", "forest", "lake", "ruins"};

    private SciencePackets.SimMenu menu;
    private int selected;
    private int scroll;
    private int arena;
    private int count = 1;
    private int level = 1;
    private boolean crew;
    private float age;
    private float selectAt;
    private SparringNinja preview;
    private String previewId = "";
    private final List<Hit> hits = new ArrayList<>();

    private record Hit(int x0, int y0, int x1, int y1, Runnable action) {}

    public SimScreen(SciencePackets.SimMenu menu) {
        super(Component.translatable("screen.noirm.sim"));
        this.menu = menu;
    }

    /** New records (after a pin or a forget): keep the choice where possible. */
    public void refresh(SciencePackets.SimMenu fresh) {
        String id = selected < menu.entries().size() ? menu.entries().get(selected).id() : "";
        this.menu = fresh;
        selected = 0;
        for (int i = 0; i < fresh.entries().size(); i++) {
            if (fresh.entries().get(i).id().equals(id)) {
                selected = i;
            }
        }
    }

    @Override
    public void tick() {
        age += 1;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private SciencePackets.Entry current() {
        return selected >= 0 && selected < menu.entries().size() ? menu.entries().get(selected) : null;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hits.clear();
        float t = age + partialTick;
        g.fill(0, 0, width, height, HoloUi.alpha(0xB0010408, HoloUi.ease(t, 0, 6)));
        int pw = Math.min(470, width - 16), ph = Math.min(270, height - 16);
        int px = (width - pw) / 2, py = (height - ph) / 2;
        float open = HoloUi.ease(t, 0, 10);
        HoloUi.panel(g, px, py, pw, ph, t, open);
        if (open < 0.95f) {
            return;
        }
        String head = Component.translatable("screen.noirm.sim.head").getString().toUpperCase(Locale.ROOT);
        HoloUi.glowText(g, font, HoloUi.decode(head, HoloUi.ease(t, 8, 20) * 1.4f, 9), px + 8, py + 6, HoloUi.CYAN);
        Component stats = Component.translatable("screen.noirm.sim.totals", menu.wins(), menu.losses(), menu.reflexBest(), menu.pressBest());
        g.drawString(font, stats, px + pw - 8 - font.width(stats), py + 6, HoloUi.CYAN_DIM, false);
        g.fill(px + 6, py + 17, px + pw - 6, py + 18, HoloUi.CYAN_FAINT);

        int listW = 150;
        list(g, px + 6, py + 22, listW, ph - 30, mouseX, mouseY, t);
        int midX = px + listW + 14, midW = pw - listW - 14 - 140;
        center(g, midX, py + 22, midW, ph - 30, t);
        options(g, px + pw - 136, py + 22, 130, ph - 30, mouseX, mouseY, t);
    }

    private void list(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float t) {
        List<SciencePackets.Entry> entries = menu.entries();
        if (entries.isEmpty()) {
            int ty = y + 10;
            for (var line : font.split(Component.translatable("screen.noirm.sim.empty"), w - 8)) {
                g.drawString(font, line, x + 4, ty, HoloUi.CYAN_DIM, false);
                ty += 10;
            }
            return;
        }
        int rowH = 24;
        int per = h / rowH;
        scroll = Mth.clamp(scroll, 0, Math.max(0, entries.size() - per));
        for (int i = scroll; i < Math.min(entries.size(), scroll + per); i++) {
            SciencePackets.Entry e = entries.get(i);
            int ry = y + (i - scroll) * rowH;
            float in = HoloUi.ease(t, 10 + (i - scroll) * 1.5f, 8);
            boolean sel = i == selected;
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= ry && mouseY < ry + rowH - 2;
            g.fill(x, ry, x + w, ry + rowH - 2, sel ? 0x402A9CFF : hover ? 0x201F84B0 : 0x10000000);
            if (sel) {
                g.fill(x, ry, x + 2, ry + rowH - 2, HoloUi.CYAN);
            }
            String name = font.plainSubstrByWidth(e.name().getString(), w - 30);
            g.drawString(font, HoloUi.decode(name, in, i), x + 5, ry + 2, HoloUi.alpha(sel ? HoloUi.WHITE : 0xFFB8E8F0, in), false);
            Component tag = NinjaClass.tag(e.classCode());
            g.drawString(font, tag, x + w - 4 - font.width(tag), ry + 2, HoloUi.alpha(HoloUi.GOLD, in), false);
            String sub = (e.clan().isEmpty() ? "" : e.clan() + " · ") + Math.round(e.power()) + " · " + e.wins() + "W " + e.losses() + "L";
            g.pose().pushPose();
            g.pose().translate(x + 5, ry + 12, 0);
            g.pose().scale(0.75f, 0.75f, 1f);
            g.drawString(font, font.plainSubstrByWidth(sub, (int) ((w - 16) / 0.75f)), 0, 0, HoloUi.alpha(HoloUi.CYAN_DIM, in), false);
            g.pose().popPose();
            if (e.pinned()) {
                HoloUi.diamond(g, x + w - 6, ry + 15, 2.5f, HoloUi.GOLD);
            }
            final int index = i;
            hits.add(new Hit(x, ry, x + w, ry + rowH - 2, () -> {
                selected = index;
                selectAt = age;
            }));
        }
        if (entries.size() > per) {
            int barH = Math.max(10, h * per / entries.size());
            int barY = y + (h - barH) * scroll / Math.max(1, entries.size() - per);
            g.fill(x + w + 2, y, x + w + 3, y + h, HoloUi.CYAN_FAINT);
            g.fill(x + w + 1, barY, x + w + 4, barY + barH, HoloUi.CYAN);
        }
    }

    private void center(GuiGraphics g, int x, int y, int w, int h, float t) {
        SciencePackets.Entry e = current();
        int cx = x + w / 2;
        if (e == null) {
            return;
        }
        // The pedestal: rings of light under the hologram.
        int baseY = y + h - 44;
        float spin = t * 0.05f;
        for (int k = 0; k < 3; k++) {
            float r = 30 + k * 9;
            float a0 = spin * (k % 2 == 0 ? 1 : -1.4f) + k;
            HoloUi.arc(g, cx, baseY, r, a0, a0 + Mth.PI * 1.3f, 1f, HoloUi.alpha(HoloUi.CYAN, 0.5f - k * 0.12f));
        }
        g.fillGradient(cx - 40, y + 8, cx + 40, baseY, 0x00000000, 0x184FE8FF);
        renderPreview(g, e, cx, baseY, t);
        float in = HoloUi.ease(t, selectAt, 12);
        String name = e.name().getString();
        HoloUi.glowText(g, font, HoloUi.decode(name, in * 1.2f, selected), cx - font.width(name) / 2, y + h - 30, HoloUi.WHITE);
        Component info = Component.translatable("screen.noirm.sim.record", Math.round(e.power()),
                e.bestTicks() > 0 ? Simulator.formatTime(e.bestTicks()) : "—");
        g.drawString(font, info, cx - font.width(info) / 2, y + h - 19, HoloUi.CYAN_DIM, false);
        Component src = Component.translatable("screen.noirm.sim.source." + (e.source().isEmpty() ? "fight" : e.source()));
        g.pose().pushPose();
        g.pose().translate(cx, y + h - 9, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(font, src, -font.width(src) / 2, 0, HoloUi.alpha(HoloUi.CYAN_DIM, 0.7f), false);
        g.pose().popPose();
    }

    private void renderPreview(GuiGraphics g, SciencePackets.Entry e, int x, int y, float t) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        if (preview == null || !previewId.equals(e.id())) {
            preview = new SparringNinja(NoirmEntities.SPARRING_NINJA.get(), mc.level);
            preview.previewFrom(e.preview(), e.clan());
            equip(preview, e.preview());
            previewId = e.id();
        }
        preview.tickCount = (int) t;
        float yaw = t * 2.2f;
        Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf camera = new Quaternionf().rotateX(-6f * Mth.DEG_TO_RAD);
        pose.mul(camera);
        preview.yBodyRot = 180f + yaw;
        preview.setYRot(180f + yaw);
        preview.setXRot(0f);
        preview.yHeadRot = preview.getYRot();
        preview.yHeadRotO = preview.getYRot();
        float in = HoloUi.ease(t, selectAt, 14);
        int scale = (int) (42 * (0.2f + 0.8f * in));
        try {
            InventoryScreen.renderEntityInInventory(g, x, y, scale, pose, camera, preview);
        } catch (RuntimeException ignored) {
            // A preview that can't draw just isn't shown.
        }
    }

    private static void equip(SparringNinja ninja, CompoundTag tag) {
        if (tag.contains("ArmorItems", Tag.TAG_LIST)) {
            ListTag armor = tag.getList("ArmorItems", Tag.TAG_COMPOUND);
            EquipmentSlot[] slots = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
            for (int i = 0; i < Math.min(4, armor.size()); i++) {
                ninja.setItemSlot(slots[i], ItemStack.of(armor.getCompound(i)));
            }
        }
        if (tag.contains("HandItems", Tag.TAG_LIST)) {
            ListTag hands = tag.getList("HandItems", Tag.TAG_COMPOUND);
            if (hands.size() > 0) {
                ninja.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.of(hands.getCompound(0)));
            }
            if (hands.size() > 1) {
                ninja.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.of(hands.getCompound(1)));
            }
        }
    }

    private void options(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY, float t) {
        SciencePackets.Entry e = current();
        int oy = y + 2;
        oy = choice(g, x, oy, w, "screen.noirm.sim.arena", ARENAS.length, arena, i -> Component.translatable("sim.noirm.arena." + ARENAS[i]),
                i -> arena = i, mouseX, mouseY);
        oy = choice(g, x, oy, w, "screen.noirm.sim.count", Simulator.MAX_COPIES, count - 1, i -> Component.literal(String.valueOf(i + 1)),
                i -> count = i + 1, mouseX, mouseY);
        oy = choice(g, x, oy, w, "screen.noirm.sim.level", Simulator.LEVELS.length, level,
                i -> Component.literal(Math.round(Simulator.LEVELS[i] * 100) + "%"), i -> level = i, mouseX, mouseY);
        oy = choice(g, x, oy, w, "screen.noirm.sim.crew", 2, crew ? 1 : 0,
                i -> Component.translatable(i == 1 ? "screen.noirm.sim.crew.on" : "screen.noirm.sim.crew.off"), i -> crew = i == 1, mouseX, mouseY);
        if (e != null) {
            int by = y + h - 50;
            boolean hoverPin = button(g, x, by, w / 2 - 2, 14, Component.translatable(e.pinned() ? "screen.noirm.sim.unpin" : "screen.noirm.sim.pin"),
                    HoloUi.GOLD, mouseX, mouseY);
            hits.add(new Hit(x, by, x + w / 2 - 2, by + 14, () -> action(e, e.pinned() ? "unpin" : "pin")));
            button(g, x + w / 2 + 2, by, w / 2 - 2, 14, Component.translatable("screen.noirm.sim.forget"), HoloUi.PINK, mouseX, mouseY);
            hits.add(new Hit(x + w / 2 + 2, by, x + w, by + 14, () -> action(e, "forget")));
            int ey = y + h - 30;
            float glow = 0.6f + 0.4f * Mth.sin(t * 0.25f);
            g.fill(x - 2, ey - 2, x + w + 2, ey + 26, HoloUi.alpha(HoloUi.CYAN, 0.12f * glow));
            button(g, x, ey, w, 22, Component.translatable("screen.noirm.sim.enter"), HoloUi.CYAN, mouseX, mouseY);
            hits.add(new Hit(x, ey, x + w, ey + 22, () -> enter(e)));
            if (hoverPin) {
                g.renderTooltip(font, Component.translatable("screen.noirm.sim.pin.tip"), mouseX, mouseY);
            }
        }
    }

    private interface Label {
        Component of(int i);
    }

    private interface Pick {
        void set(int i);
    }

    private int choice(GuiGraphics g, int x, int y, int w, String key, int n, int current, Label label, Pick pick, int mouseX, int mouseY) {
        g.drawString(font, Component.translatable(key), x, y, HoloUi.CYAN_DIM, false);
        int cellW = (w - (n - 1) * 2) / n;
        for (int i = 0; i < n; i++) {
            int cx = x + i * (cellW + 2), cy = y + 10;
            boolean on = i == current;
            boolean hover = mouseX >= cx && mouseX < cx + cellW && mouseY >= cy && mouseY < cy + 13;
            g.fill(cx, cy, cx + cellW, cy + 13, on ? 0x602A9CFF : hover ? 0x301F84B0 : 0x18000000);
            HoloUi.frame(g, cx, cy, cellW, 13, on ? HoloUi.CYAN : HoloUi.CYAN_DIM);
            Component text = label.of(i);
            String s = font.plainSubstrByWidth(text.getString(), cellW - 2);
            g.drawString(font, s, cx + (cellW - font.width(s)) / 2, cy + 3, on ? HoloUi.WHITE : 0xFF9ACCE0, false);
            final int index = i;
            hits.add(new Hit(cx, cy, cx + cellW, cy + 13, () -> pick.set(index)));
        }
        return y + 30;
    }

    private boolean button(GuiGraphics g, int x, int y, int w, int h, Component text, int color, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        g.fill(x, y, x + w, y + h, HoloUi.alpha(color, hover ? 0.35f : 0.15f));
        HoloUi.frame(g, x, y, w, h, color);
        HoloUi.brackets(g, x, y, w, h, color, 3);
        g.drawString(font, text, x + (w - font.width(text)) / 2, y + (h - 8) / 2, hover ? HoloUi.WHITE : color, false);
        return hover;
    }

    private void action(SciencePackets.Entry e, String what) {
        NoirmNetwork.sendToServer(new SciencePackets.SimRecordAction(menu.pod(), e.id(), what));
    }

    private void enter(SciencePackets.Entry e) {
        NoirmNetwork.sendToServer(new SciencePackets.SimStart(menu.pod(), e.id(), ARENAS[arena], count, level, crew));
        onClose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (Hit hit : hits) {
            if (mouseX >= hit.x0 && mouseX < hit.x1 && mouseY >= hit.y0 && mouseY < hit.y1) {
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.6f, 0.6f));
                hit.action.run();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        scroll = Math.max(0, scroll - (int) Math.signum(delta));
        return true;
    }
}
