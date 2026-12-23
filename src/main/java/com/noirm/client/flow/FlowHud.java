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
 * (Garou's Hunger, in red, darker in Monster Mode; Water Stream's Flow, silver-blue, white when full) and a line with the position you stand in, the live string as pips
 * ("◆ Feral  ●●○○ ✧", the star lighting up with "FINISHER" when the next press throws it) and the mode, when it's on. Nothing at all with an old style.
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
        int colour = 0xFF000000 | barColour(s.resourceName(), s.stage(), s.colour());
        if (!s.resourceName().isEmpty()) {
            RESOURCE.update(Math.max(0f, Math.min(1f, s.resource() / 100f)));
            String label = Component.translatable("flow.noirm.resource." + s.resourceName()).getString();
            y = HudKit.barRow(g, font, x, y, w, label, Math.round(s.resource()) + "", 0.8f, RESOURCE, colour);
        }
        String line = "◆ " + Component.translatable("flow.noirm.position." + s.position()).getString() + "  ";
        HudKit.text(g, font, line, x, y, Theme.TEXT, 0.9f);
        int px = x + font.width(line);
        // The string: one pip per hit before the finisher, filled as you land them, then the finisher's star, lit
        // (gold, with its name) when the next press throws it.
        int before = Math.max(0, s.length() - 1);
        for (int i = 0; i < before; i++) {
            String pip = i < s.hits() ? "●" : "○";
            HudKit.text(g, font, pip, px, y, i < s.hits() ? colour : Theme.TEXT_DIM, 0.9f);
            px += font.width(pip) + 1;
        }
        boolean ready = s.length() > 0 && s.hits() >= before;
        if (s.length() > 0) {
            String star = ready ? "✦ " + Component.translatable("flow.noirm.finisher").getString() : "✧";
            HudKit.text(g, font, star, px + 2, y, ready ? 0xFFFFC040 : Theme.TEXT_DIM, ready ? 1f : 0.9f);
            px += font.width(star) + 2;
        }
        String mode = modeKey(s.resourceName(), s.stage());
        if (mode != null) {
            HudKit.text(g, font, Component.translatable(mode), px + Theme.S4, y, 0xFF000000 | modeColour(s.resourceName()), 1f);
        }
        return y + Theme.LINE + 2;
    }

    /** The bar's colour: the style's own, changed by the mode (Garou's Hunger darkens; Water Stream's Flow turns white). */
    static int barColour(String resource, int stage, int base) {
        return switch (resource) {
            case "hunger" -> stage >= 2 ? 0x5A0010 : stage == 1 ? 0xC0101A : base;
            case "flow" -> stage >= 1 ? 0xE8F6FF : base;
            case "trigram" -> stage >= 1 ? 0xFFFFFF : base;
            default -> base;
        };
    }

    /** The mode's label after the string (null when off): MONSTER / AWAKENED for Hunger, FULL FLOW for Flow. */
    static String modeKey(String resource, int stage) {
        if (stage <= 0) {
            return null;
        }
        return switch (resource) {
            case "hunger" -> stage >= 2 ? "flow.noirm.mode.awakened" : "flow.noirm.mode.monster";
            case "flow" -> "flow.noirm.mode.full_flow";
            default -> null;
        };
    }

    static int modeColour(String resource) {
        return "flow".equals(resource) || "trigram".equals(resource) ? 0xBFE8FF : 0xE03030;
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
