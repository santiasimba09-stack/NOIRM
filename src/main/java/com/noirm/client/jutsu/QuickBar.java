package com.noirm.client.jutsu;

import com.mojang.blaze3d.platform.InputConstants;
import com.noirm.Noirm;
import com.noirm.client.ClientCombat;
import com.noirm.client.ClientJutsuCatalog;
import com.noirm.client.ClientPowers;
import com.noirm.client.CombatKeys;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HudKit;
import com.noirm.client.ui.HudLayout;
import com.noirm.client.ui.Smooth;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.client.ui.UiSounds;
import com.noirm.jutsu.CastType;
import com.noirm.jutsu.JutsuBook;
import com.noirm.network.JutsuCatalogPacket;
import com.noirm.network.NoirmNetwork;
import com.noirm.network.PowerPackets;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * The jutsu in reach: sixteen slots on four pages. In combat mode keys 1-4 cast the page on top; the wheel key turns the page with a tap and opens
 * {@link JutsuWheel} over all sixteen when held. The page lives here only, the server is told which slot of the sixteen.
 */
public final class QuickBar {
    public static final KeyMapping WHEEL = key("jutsu_wheel", GLFW.GLFW_KEY_TAB);
    /** For those with more buttons: the page before, and each page by itself. */
    public static final KeyMapping BACK = key("jutsu_page_back", GLFW.GLFW_KEY_UNKNOWN);
    public static final KeyMapping[] PAGES = new KeyMapping[JutsuBook.PAGES];
    private static final String[] SIGNS = {"壱", "弐", "参", "肆"};
    private static final int TAP = 4, NAMES_MS = 2300, TILE = 27, GAP = 3;

    static {
        for (int i = 0; i < PAGES.length; i++) {
            PAGES[i] = key("jutsu_page_" + (i + 1), GLFW.GLFW_KEY_UNKNOWN);
        }
    }

    private static final boolean[] HELD = new boolean[JutsuBook.SLOTS];
    private static int page, down;
    private static boolean opened;
    /** The slot the wheel set going: its key is nobody's finger, so it is let go of here. */
    private static int free = -1, freeTicks;
    private static long turned = Long.MIN_VALUE / 2;
    private static final Smooth SLIDE = new Smooth(70f), CAST = new Smooth(40f);
    private static final float[] SPARK = new float[JutsuBook.SLOTS];
    private static final int[] WAS = new int[JutsuBook.SLOTS];

    private QuickBar() {}

    private static KeyMapping key(String name, int key) {
        return new KeyMapping("key.noirm." + name, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, key, CombatKeys.CATEGORY);
    }

    public static int page() {
        return page;
    }

    public static String sign(int page) {
        return SIGNS[page];
    }

    public static void turnTo(int to) {
        int p = Math.floorMod(to, JutsuBook.PAGES);
        if (p != page) {
            page = p;
            UiSounds.tab();
        }
        turned = Anim.now();
    }

    /** On to the next page that has something on it. */
    private static void turn(int by) {
        for (int i = 1; i <= JutsuBook.PAGES; i++) {
            int p = Math.floorMod(page + by * i, JutsuBook.PAGES);
            if (!empty(p) || i == JutsuBook.PAGES) {
                turnTo(p);
                return;
            }
        }
    }

    public static ResourceLocation slot(int slot) {
        PowerPackets.SyncPowers powers = ClientPowers.get();
        String id = powers == null || slot >= powers.loadout().size() ? "" : powers.loadout().get(slot);
        return id.isEmpty() ? null : ResourceLocation.tryParse(id);
    }

    private static boolean empty(int p) {
        for (int i = 0; i < JutsuBook.PAGE; i++) {
            if (slot(p * JutsuBook.PAGE + i) != null) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- the keys

    /** Before vanilla handles keys, so in combat mode the 1-4 presses are taken for jutsu and don't also switch the hotbar. */
    public static void before(Minecraft mc) {
        boolean active = ClientCombat.isCombatMode() && mc.screen == null && !com.noirm.client.rinnegan.CentreView.on(); // (there they are the paths)
        for (int i = 0; i < JutsuBook.PAGE; i++) {
            KeyMapping hotbar = mc.options.keyHotbarSlots[i];
            int slot = page * JutsuBook.PAGE + i;
            while (active && hotbar.consumeClick()) {
                letGo();
                if (!HELD[slot]) {
                    press(slot, true);
                }
            }
            if (!hotbar.isDown() || !active) {
                for (int s = i; s < HELD.length; s += JutsuBook.PAGE) { // whichever page it was pressed on
                    if (HELD[s] && s != free) {
                        press(s, false);
                    }
                }
            }
        }
        if (free >= 0) {
            follow(mc);
        }
        keys(mc, ClientCombat.isCombatMode());
    }

    private static void press(int slot, boolean on) {
        HELD[slot] = on;
        NoirmNetwork.sendToServer(new PowerPackets.JutsuKey(slot, on));
    }

    /** The wheel's choice: pressed for you, and let go of when it's full, or at the next touch of the wheel key or 1-4. */
    static void cast(int slot) {
        letGo();
        ResourceLocation id = slot(slot);
        if (id == null) {
            return;
        }
        press(slot, true);
        free = slot;
        freeTicks = 0;
    }

    private static boolean letGo() {
        if (free < 0) {
            return false;
        }
        int slot = free;
        free = -1;
        if (HELD[slot]) {
            press(slot, false);
        }
        return true;
    }

    private static void follow(Minecraft mc) {
        freeTicks++;
        JutsuCatalogPacket.Entry e = slot(free) == null ? null : ClientJutsuCatalog.get(slot(free).toString());
        PowerPackets.SyncPowers powers = ClientPowers.get();
        boolean running = powers != null && powers.castingSlot() == free;
        if (e == null || e.cast() == CastType.TAP.ordinal() ? freeTicks > 2 : freeTicks > 12 && !running) {
            letGo();
        } else if (running && powers.castingIsCharge() && powers.castingTicks() + ClientPowers.ticksSinceSync() >= powers.castingMax()) {
            letGo();
        }
    }

    private static void keys(Minecraft mc, boolean combat) {
        for (int i = 0; i < PAGES.length; i++) {
            while (PAGES[i].consumeClick()) {
                turnTo(i);
            }
        }
        while (BACK.consumeClick()) {
            turn(-1);
        }
        boolean pressed = false;
        while (WHEEL.consumeClick()) {
            pressed = true;
        }
        if (mc.screen != null || !combat) {
            down = 0;
            opened = false;
            return;
        }
        if (pressed && letGo()) {
            opened = true; // this press was only to let go
            return;
        }
        if (WHEEL.isDown()) {
            if (++down > TAP && !opened) {
                opened = true;
                mc.setScreen(new JutsuWheel());
            }
        } else {
            if ((down > 0 || pressed) && !opened) {
                turn(1);
            }
            down = 0;
            opened = false;
        }
    }

    /** The wheel closed: its key may still be down. */
    static void closed() {
        opened = true;
        down = 0;
    }

    // ---------------------------------------------------------------- on the screen

    /** Bottom right: four tiles, the pages over them, and for a moment after turning one its names. */
    public static void draw(GuiGraphics g, Font font, PowerPackets.SyncPowers powers, int width, int height, long combatSince) {
        int w = JutsuBook.PAGE * (TILE + GAP) - GAP;
        int right = width - HudLayout.MARGIN, x = right - w, y = height - HudLayout.MARGIN - TILE;
        if (x < HudLayout.bottomRightMinX(width)) {
            y -= 22; // a narrow window: over the hotbar's end
        }
        float slide = SLIDE.update(page);
        float names = Math.max(Anim.holdThenFade(turned, NAMES_MS, 500), Anim.holdThenFade(combatSince, NAMES_MS + 1500, 500));
        g.pose().pushPose();
        g.pose().translate(0f, 0f, 100f); // over the chat (which draws at 50)
        for (int i = 0; i < JutsuBook.PAGE; i++) {
            int slot = page * JutsuBook.PAGE + i, tx = x + i * (TILE + GAP);
            float off = Math.min(1, Math.abs(slide - page));
            int ty = y + Math.round(off * 9 * Math.signum(page - slide));
            tile(g, font, powers, slot, tx, ty, 1 - 0.6f * off, String.valueOf(i + 1));
        }
        // the pages
        int py = y - 9;
        for (int p = 0; p < JutsuBook.PAGES; p++) {
            boolean on = p == page;
            int px = right - (JutsuBook.PAGES - p) * 11 + 2;
            g.fill(px, py + 3, px + 8, py + 5, on ? Theme.GOLD : Theme.alpha(empty(p) ? 0xFF3A3436 : 0xFFB8AEA0, 0.7f));
        }
        HudKit.text(g, font, SIGNS[page], x, py - 1, Theme.GOLD, 0.9f);
        // what is being cast: a bar over the tiles, with its name
        int casting = powers.castingSlot();
        float shown = CAST.update(casting >= 0 && powers.castingMax() > 0 ? progress(powers) : 0);
        if (casting >= 0 && powers.castingMax() > 0 && slot(casting) != null) {
            int c = JutsuIcon.color(slot(casting));
            Component name = name(slot(casting));
            HudKit.text(g, font, name, right - font.width(name), py - 15, Theme.mix(c, 0xFFFFFFFF, 0.35f), 1);
            Ui.bar(g, x, py - 4, w, 3, shown, shown, shown > 0.98f && powers.castingIsCharge() ? 0xFFFFFFFF : c, Theme.alpha(0xFF000000, 0.6f));
        } else if (names > 0.03f) {
            int ly = py - 12;
            for (int i = JutsuBook.PAGE - 1; i >= 0; i--) {
                ResourceLocation id = slot(page * JutsuBook.PAGE + i);
                if (id == null) {
                    continue;
                }
                Component line = Component.literal((i + 1) + "  ").append(name(id));
                HudKit.text(g, font, line, right - font.width(line), ly, Theme.mix(JutsuIcon.color(id), 0xFFFFFFFF, 0.3f), names);
                ly -= 10;
            }
            Component hint = Component.translatable("hud.noirm.jutsu.wheel_hint", WHEEL.getTranslatedKeyMessage());
            float early = Anim.holdThenFade(combatSince, NAMES_MS + 1500, 500);
            HudKit.text(g, font, hint, right - font.width(hint), ly, Theme.TEXT_DIM, early);
        }
        g.pose().popPose();
    }

    private static float progress(PowerPackets.SyncPowers powers) {
        float t = Math.min(1f, (powers.castingTicks() + ClientPowers.ticksSinceSync()) / (float) powers.castingMax());
        return powers.castingIsCharge() ? t : 1f - t;
    }

    static Component name(ResourceLocation id) {
        return com.noirm.client.PowerHud.shortName(com.noirm.dojutsu.Sharingan.jutsuName(id));
    }

    private static void tile(GuiGraphics g, Font font, PowerPackets.SyncPowers powers, int slot, int x, int y, float alpha, String key) {
        ResourceLocation id = slot(slot);
        PowerPackets.JutsuEntry known = id == null ? null : ClientPowers.entry(id.toString());
        int rest = ClientPowers.cooldown(slot);
        if (WAS[slot] > 0 && rest <= 0) {
            SPARK[slot] = 1f; // rested: it lights up once
        }
        WAS[slot] = rest;
        SPARK[slot] = Math.max(0, SPARK[slot] - Minecraft.getInstance().getDeltaFrameTime() * 0.07f);
        boolean on = powers.castingSlot() == slot;
        boolean paid = known == null || affordable(known);
        JutsuIcon.tile(g, known == null ? null : id, x, y, TILE, known == null || rest <= 0 ? 0 : rest / (float) Math.max(1, known.maxCooldown()), paid ? 1f : 0.4f, on ? 1f : SPARK[slot], alpha);
        if (rest > 0) {
            String left = rest >= 200 ? String.valueOf(rest / 20) : String.format(java.util.Locale.ROOT, "%.1f", rest / 20f);
            HudKit.text(g, font, left, x + (TILE - font.width(left)) / 2 + 1, y + TILE / 2 - 4, 0xFFF0E6D8, alpha);
        }
        HudKit.text(g, font, key, x + 2, y + 2, known == null ? Theme.TEXT_FAINT : paid ? Theme.TEXT : 0xFF5A78C0, alpha * 0.9f);
    }

    static boolean affordable(PowerPackets.JutsuEntry known) {
        var mine = com.noirm.client.ClientShinobiData.get();
        LocalPlayer me = Minecraft.getInstance().player;
        return mine == null || me == null || me.getAbilities().instabuild || mine.chakra() >= known.cost();
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class QuickBarKeys {
        private QuickBarKeys() {}

        @SubscribeEvent
        public static void quickBarTick(TickEvent.ClientTickEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (event.phase == TickEvent.Phase.START && mc.player != null) {
                before(mc);
            }
        }

        @SubscribeEvent
        public static void quickBarLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            java.util.Arrays.fill(HELD, false);
            free = -1;
            page = 0;
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class QuickBarRegistration {
        private QuickBarRegistration() {}

        @SubscribeEvent
        public static void registerQuickBarKeys(RegisterKeyMappingsEvent event) {
            event.register(WHEEL);
            event.register(BACK);
            for (KeyMapping k : PAGES) {
                event.register(k);
            }
        }
    }
}
