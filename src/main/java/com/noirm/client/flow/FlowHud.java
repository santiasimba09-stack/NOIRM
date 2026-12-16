package com.noirm.client.flow;

import com.noirm.Noirm;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HudKit;
import com.noirm.client.ui.Smooth;
import com.noirm.client.ui.Theme;
import com.noirm.network.FlowPackets;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The flow styles' HUD (combat.FlowSystem), drawn in combat mode under the posture bar: the style's one resource bar
 * (Garou's Hunger, in red, darker in Monster Mode) and a line with the position you stand in ("◆ Prowl 1/4") and the
 * mode, when it's on. Nothing at all with an old style.
 */
public final class FlowHud {
    private static final Smooth RESOURCE = new Smooth(Anim.BAR_TAU_MS);
    private static volatile FlowPackets.Sync state;

    private FlowHud() {}

    public static void sync(FlowPackets.Sync sync) {
        state = sync;
    }

    /** The last state the server sent (tests, other HUD parts), or null. */
    public static FlowPackets.Sync state() {
        return state;
    }

    /** Draws the rows at {@code x, y} ({@code w} wide); returns the y below them. */
    public static int draw(GuiGraphics g, Font font, int x, int y, int w, boolean combat) {
        FlowPackets.Sync s = state;
        if (!combat || s == null || s.style().isEmpty()) {
            return y;
        }
        int colour = 0xFF000000 | (s.stage() >= 2 ? 0x5A0010 : s.stage() == 1 ? 0xC0101A : s.colour());
        if (!s.resourceName().isEmpty()) {
            RESOURCE.update(Math.max(0f, Math.min(1f, s.resource() / 100f)));
            String label = Component.translatable("flow.noirm.resource." + s.resourceName()).getString();
            y = HudKit.barRow(g, font, x, y, w, label, Math.round(s.resource()) + "", 0.8f, RESOURCE, colour);
        }
        String line = "◆ " + Component.translatable("flow.noirm.position." + s.position()).getString()
                + "  " + (s.index() + 1) + "/" + s.count();
        HudKit.text(g, font, line, x, y, Theme.TEXT, 0.9f);
        if (s.stage() > 0) {
            Component mode = Component.translatable(s.stage() >= 2 ? "flow.noirm.mode.awakened" : "flow.noirm.mode.monster");
            HudKit.text(g, font, mode, x + font.width(line) + Theme.S4, y, 0xFFE03030, 1f);
        }
        return y + Theme.LINE + 2;
    }

    /** Clears the state when leaving a world. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class FlowHudReset {
        private FlowHudReset() {}

        @SubscribeEvent
        public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
            state = null;
        }
    }
}
