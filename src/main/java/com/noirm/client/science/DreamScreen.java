package com.noirm.client.science;

import com.noirm.Noirm;
import com.noirm.bounty.NinjaClass;
import com.noirm.client.ui.Theme;
import com.noirm.entity.SparringNinja;
import com.noirm.network.NoirmNetwork;
import com.noirm.registry.NoirmEntities;
import com.noirm.science.SciencePackets;
import com.noirm.science.Simulator;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;

/**
 * The scroll of remembered fights, unrolled: the ninjas you fought on the left (newest first), the chosen one standing under the moon in the middle, and on the right how you
 * want to dream of them: where, how many, how strong, with your crew or without.
 */
public class DreamScreen extends Screen {
    private static final ResourceLocation SCROLL = Noirm.id("textures/gui/gym/scroll.png");
    private static final int W = 384, H = 236, ROW = 21;
    private static final Simulator.Arena[] PLACES = Simulator.Arena.values();
    /** How they last dreamt. */
    private static int place, count = 1, level = 1;
    private static boolean crew;

    private final Paper paper = new Paper();
    private SciencePackets.SimMenu menu;
    private int selected, scroll, x0, y0;
    private float age;
    private SparringNinja preview;
    private String previewId = "";

    public DreamScreen(SciencePackets.SimMenu menu) {
        super(Component.translatable("screen.noirm.sim"));
        this.menu = menu;
    }

    /** After a pin or a forget: the same one stays chosen where possible. */
    public void refresh(SciencePackets.SimMenu fresh) {
        SciencePackets.Entry was = current();
        menu = fresh;
        selected = 0;
        for (int i = 0; was != null && i < fresh.entries().size(); i++) {
            if (fresh.entries().get(i).id().equals(was.id())) {
                selected = i;
            }
        }
    }

    @Override
    protected void init() {
        x0 = (width - W) / 2;
        y0 = Math.max(2, (height - H) / 2);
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
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        paper.begin(mouseX, mouseY);
        float t = age + partial, open = Mth.clamp(t / 9f, 0f, 1f);
        open = 1f - (1f - open) * (1f - open);
        g.fill(0, 0, width, height, Theme.alpha(0xFF07070C, 0.6f * open));
        int half = Math.round((W / 2 - 16) * open); // it rolls open from the middle
        int cx = x0 + W / 2;
        g.enableScissor(cx - half, 0, cx + half, height);
        g.blit(SCROLL, x0, y0, 0, 0, W, H, W, H);
        if (open > 0.98f) {
            paper.write(g, title, x0 + 26, y0 + 19, 0xFFDAD4CC);
            String tally = Component.translatable("screen.noirm.sim.totals", menu.wins(), menu.losses()).getString();
            paper.write(g, tally, x0 + W - 26 - font.width(tally), y0 + 19, 0xFFA9A6AE);
            people(g, x0 + 24, y0 + 72, 118);
            who(g, cx + 4, y0 + H - 64, t);
            how(g, x0 + W - 122, y0 + 62, 98);
        }
        g.disableScissor();
        g.blit(SCROLL, cx - half - 16, y0, 0, 0, 16, H, W, H);
        g.blit(SCROLL, cx + half, y0, W - 16, 0, 16, H, W, H);
        super.render(g, mouseX, mouseY, partial);
    }

    private int perPage() {
        return (H - 72 - 16) / ROW;
    }

    private void people(GuiGraphics g, int x, int y, int w) {
        List<SciencePackets.Entry> all = menu.entries();
        if (all.isEmpty()) {
            for (var line : font.split(Component.translatable("screen.noirm.sim.empty"), w)) {
                g.drawString(font, line, x, y, Paper.FADED, false);
                y += 10;
            }
            return;
        }
        int per = perPage();
        scroll = Mth.clamp(scroll, 0, Math.max(0, all.size() - per));
        for (int i = scroll; i < Math.min(all.size(), scroll + per); i++) {
            SciencePackets.Entry e = all.get(i);
            int row = y + (i - scroll) * ROW;
            boolean on = i == selected, over = paper.over(x - 3, row - 2, w + 6, ROW - 1);
            if (on || over) {
                g.fill(x - 3, row - 2, x + w + 3, row + ROW - 3, on ? 0x30302430 : 0x18302430);
            }
            String rank = NinjaClass.tag(e.classCode()).getString();
            paper.write(g, paper.fit(Paper.who(e.name().getString()), w - font.width(rank) - 6), x, row, on ? Paper.RED : Paper.INK);
            paper.write(g, rank, x + w - font.width(rank), row, e.pinned() ? Paper.GOLD : Paper.FADED);
            g.pose().pushPose();
            g.pose().translate(x, row + 9, 0);
            g.pose().scale(0.75f, 0.75f, 1f);
            paper.write(g, Component.translatable("screen.noirm.sim.row", e.wins(), e.losses()).getString() + (e.pinned() ? "  ★" : ""), 0, 0, Paper.FADED);
            g.pose().popPose();
            int to = i;
            paper.spots.add(new Paper.Spot(x - 3, row - 2, w + 6, ROW - 1, () -> selected = to));
        }
        if (all.size() > per) {
            int h = per * ROW, bar = Math.max(8, h * per / all.size());
            g.fill(x + w + 6, y, x + w + 7, y + h, 0x30402E22);
            int at = y + (h - bar) * scroll / (all.size() - per);
            g.fill(x + w + 6, at, x + w + 7, at + bar, Paper.FADED);
        }
    }

    private void who(GuiGraphics g, int x, int y, float t) {
        SciencePackets.Entry e = current();
        if (e == null) {
            return;
        }
        for (int i = 0; i < 5; i++) { // a pool of ink they stand in
            g.fill(x - 30 + i * i, y - 2 + i, x + 30 - i * i, y - 1 + i, Theme.alpha(Paper.INK, 0.5f - i * 0.09f));
        }
        renderPreview(g, e, x, y, t);
        paper.middle(g, paper.fit(Paper.who(e.name().getString()), 116), x, y + 8, Paper.INK);
        paper.middle(g, Component.translatable("screen.noirm.sim.record", Math.round(e.power()), e.bestTicks() > 0 ? Simulator.formatTime(e.bestTicks()) : "–").getString(), x, y + 19, Paper.FADED);
        paper.button(g, Component.translatable(e.pinned() ? "screen.noirm.sim.unpin" : "screen.noirm.sim.pin"), x - 54, y + 32, 52, e.pinned(), Paper.GOLD, () -> send(e, e.pinned() ? "unpin" : "pin"));
        paper.button(g, Component.translatable("screen.noirm.sim.forget"), x + 2, y + 32, 52, false, Paper.FADED, () -> send(e, "forget"));
    }

    private void how(GuiGraphics g, int x, int y, int w) {
        paper.write(g, Component.translatable("screen.noirm.sim.arena"), x, y, Paper.FADED);
        for (int i = 0; i < PLACES.length; i++) {
            int to = i;
            paper.button(g, Component.translatable("sim.noirm.arena." + PLACES[i].key()), x + i % 2 * (w / 2 + 1), y + 10 + i / 2 * 16, w / 2 - 1, i == place, Paper.INK, () -> place = to);
        }
        y = choice(g, "count", x, y + 47, w, Simulator.MAX_COPIES, count - 1, i -> Component.literal(String.valueOf(i + 1)), i -> count = i + 1);
        y = choice(g, "level", x, y, w, Simulator.LEVELS.length, level, i -> Component.translatable("screen.noirm.sim.level." + i), i -> level = i);
        y = choice(g, "crew", x, y, w, 2, crew ? 1 : 0, i -> Component.translatable(i == 1 ? "screen.noirm.sim.crew.on" : "screen.noirm.sim.crew.off"), i -> crew = i == 1);
        SciencePackets.Entry e = current();
        paper.button(g, Component.translatable("screen.noirm.sim.enter"), x, y0 + H - 32, w, e != null, e == null ? Paper.FADED : Paper.RED, e == null ? null : () -> sleep(e));
    }

    private int choice(GuiGraphics g, String key, int x, int y, int w, int n, int now, IntFunction<Component> label, IntConsumer pick) {
        paper.write(g, Component.translatable("screen.noirm.sim." + key), x, y, Paper.FADED);
        int each = (w - (n - 1) * 2) / n;
        for (int i = 0; i < n; i++) {
            int to = i;
            paper.button(g, label.apply(i), x + i * (each + 2), y + 10, each, i == now, Paper.INK, () -> pick.accept(to));
        }
        return y + 29;
    }

    private void send(SciencePackets.Entry e, String what) {
        NoirmNetwork.sendToServer(new SciencePackets.SimRecordAction(e.id(), what));
    }

    private void sleep(SciencePackets.Entry e) {
        NoirmNetwork.sendToServer(new SciencePackets.SimStart(e.id(), PLACES[place].key(), count, level, crew));
        minecraft.player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.8f, 0.7f);
        onClose();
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
        float yaw = 20f + 16f * Mth.sin(t * 0.03f); // half turned to you, breathing
        Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf camera = new Quaternionf().rotateX(-6f * Mth.DEG_TO_RAD);
        pose.mul(camera);
        preview.yBodyRot = 180f + yaw;
        preview.setYRot(180f + yaw);
        preview.setXRot(0f);
        preview.yHeadRot = preview.getYRot();
        preview.yHeadRotO = preview.getYRot();
        int scale = 40;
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

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        return paper.clicked(x, y) || super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double delta) {
        scroll -= (int) Math.signum(delta);
        return true;
    }
}
