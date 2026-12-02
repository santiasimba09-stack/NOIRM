package com.noirm.client;

import com.noirm.Noirm;
import com.noirm.client.ui.HudKit;
import com.noirm.client.ui.Skin;
import com.noirm.client.ui.Theme;
import com.noirm.network.CombatClientPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The struggle bar (the evasion wave): while you're locked in a struggle, a shared meter above the crosshair. Your side
 * is on the left in your colour, theirs on the right; a notch marks where the push stands, and "MASH ATTACK" pulses
 * under it. The server ({@code combat.Struggle}) owns the meter; this only draws the last sync, eased.
 */
public final class StruggleHud {
    private static CombatClientPackets.StruggleSync last;
    private static float shown;
    private static long endedAt = Long.MIN_VALUE;

    private StruggleHud() {}

    public static void sync(CombatClientPackets.StruggleSync packet) {
        last = packet;
        if (!packet.active()) {
            endedAt = System.currentTimeMillis();
        }
    }

    /** The meter from the local player's side (+1 = they win), or NaN when not in one. */
    public static float mine() {
        Minecraft mc = Minecraft.getInstance();
        if (last == null || mc.player == null) {
            return Float.NaN;
        }
        int me = mc.player.getId();
        return me == last.a() ? last.meter() : me == last.b() ? -last.meter() : Float.NaN;
    }

    private static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        float target = mine();
        if (Float.isNaN(target)) {
            return;
        }
        boolean active = last.active();
        float fade = active ? 1f : 1f - Mth.clamp((System.currentTimeMillis() - endedAt) / 600f, 0f, 1f);
        if (fade <= 0f) {
            last = null;
            return;
        }
        shown += (target - shown) * 0.35f;
        Font font = Minecraft.getInstance().font;
        int w = 140, h = 5;
        int x = width / 2 - w / 2;
        int y = height / 2 - 46;
        Skin.stroke(g, x - 5, y - 2, w + 10, h + 4, 0xFF000000, 0.65f * fade);
        int mid = x + w / 2;
        int notch = x + Math.round((shown + 1f) / 2f * w);
        g.fill(x, y, notch, y + h, Theme.fade(Theme.CHAKRA_LIGHT, fade));
        g.fill(notch, y, x + w, y + h, Theme.fade(Theme.RED, fade));
        g.fill(mid, y - 2, mid + 1, y + h + 2, Theme.fade(Theme.TEXT_DIM, fade));
        g.fill(notch - 1, y - 3, notch + 2, y + h + 3, Theme.fade(Theme.TEXT, fade));
        Component title = Component.translatable(active ? "hud.noirm.struggle" : target > 0 ? "hud.noirm.struggle.won"
                : target < 0 ? "hud.noirm.struggle.lost" : "hud.noirm.struggle.tie");
        HudKit.text(g, font, title, width / 2 - font.width(title) / 2, y - 12, active ? Theme.GOLD : Theme.TEXT, fade);
        if (active) {
            float pulse = 0.55f + 0.45f * Mth.sin(System.currentTimeMillis() / 90f);
            Component hint = Component.translatable("hud.noirm.struggle.mash");
            HudKit.text(g, font, hint, width / 2 - font.width(hint) / 2, y + h + 4, Theme.TEXT_DIM, pulse * fade);
            int timeW = Math.round(w * (last.total() <= 0 ? 0f : last.left() / (float) last.total()));
            g.fill(mid - timeW / 2, y + h + 1, mid + timeW / 2, y + h + 2, Theme.fade(Theme.GOLD, 0.7f * fade));
        }
    }

    /** Registers the overlay while the game loads. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class StruggleHudRegistration {
        private StruggleHudRegistration() {}

        @SubscribeEvent
        public static void registerStruggleOverlay(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("struggle", StruggleHud::render);
        }
    }
}
