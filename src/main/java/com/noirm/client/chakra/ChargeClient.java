package com.noirm.client.chakra;

import com.noirm.Noirm;
import com.noirm.chakra.ChakraPackets;
import com.noirm.chakra.Charging;
import com.noirm.client.PowerKeys;
import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.HudKit;
import com.noirm.client.ui.Theme;
import com.noirm.network.NoirmNetwork;
import com.noirm.network.PowerPackets;
import com.noirm.vfx.Vfx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The meditation key: a tap sits you down, held it gathers chakra. A ring under the crosshair fills in three strokes and beats when it is time to let go. */
public final class ChargeClient {
    private static final int TAP = 5;
    private static int down, held = -1, stronger;
    private static boolean sent, perfect;
    private static float cast;

    private ChargeClient() {}

    public static void state(ChakraPackets.ChargeState s) {
        held = s.ticks();
        if (s.stronger() > 0) {
            stronger = s.stronger();
            perfect = s.perfect();
        }
    }

    public static boolean gathering() {
        return held >= 0;
    }

    /** Blocks the third-person camera goes further back: gathering, and while a big jutsu comes. */
    public static double stepBack() {
        return cast * 1.9;
    }

    private static void keys(Minecraft mc) {
        while (PowerKeys.MEDITATE.consumeClick()) {
            // told apart below: a tap from holding it
        }
        if (PowerKeys.MEDITATE.isDown() && mc.screen == null) {
            if (++down > TAP && !sent) {
                sent = true;
                NoirmNetwork.sendToServer(new ChakraPackets.ChargeKey(true));
            }
            return;
        }
        if (sent) {
            NoirmNetwork.sendToServer(new ChakraPackets.ChargeKey(false));
        } else if (down > 0) {
            NoirmNetwork.sendToServer(new PowerPackets.TogglePower(PowerPackets.Toggle.MEDITATE));
        }
        down = 0;
        sent = false;
    }

    private static void draw(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) {
            return;
        }
        int color = Vfx.chakraColor(mc.player), light = com.noirm.client.vfx.Chakra.lerp(color, 0xFFFFFF, 0.6f);
        float cx = width / 2f, cy = height / 2f + 26;
        if (held >= 0) {
            float t = held + partial;
            boolean beat = Charging.onPulse(held);
            float r = 9 + (beat ? 2.5f : 0), full = (float) (Math.PI * 2), gap = 0.12f;
            float[] parts = {t / Charging.FLAMES, (t - Charging.FLAMES) / (Charging.BURST - Charging.FLAMES), t >= Charging.BURST ? 1 : 0};
            for (int i = 0; i < 3; i++) {
                float a = (float) (-Math.PI / 2) + full / 3 * i + gap, b = a + full / 3 - gap * 2;
                IrisArt.wedge(g, cx, cy, r - 2.5f, r, a, b, 0xFF101014, 0xFF101014, 0.55f);
                float k = Mth.clamp(parts[i], 0, 1);
                if (k > 0) {
                    IrisArt.wedge(g, cx, cy, r - 2.5f, r, a, a + (b - a) * k, 0xFF000000 | (beat ? 0xFFFFFF : color), 0xFF000000 | (beat ? 0xFFFFFF : light), 1);
                }
            }
            if (held >= Charging.BURST) {
                float next = ((held - Charging.BURST) % Charging.PULSE + partial) / Charging.PULSE; // a second ring closing in on it: it touches when it beats
                float out = r + 9 * (1 - next);
                IrisArt.wedge(g, cx, cy, out, out + 0.9f, 0, full, 0xFF000000 | light, 0xFF000000 | light, 0.25f + 0.65f * next);
            }
        } else if (stronger > 0) {
            Font font = mc.font;
            Component line = Component.translatable(perfect ? "hud.noirm.charge.perfect" : "hud.noirm.charge.stronger", stronger / 20 + 1);
            HudKit.text(g, font, line, Math.round(cx - font.width(line) / 2f), height - 62, perfect ? Theme.GOLD : 0xFF000000 | light, Math.min(1, stronger / 20f));
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class ChargeTicks {
        private ChargeTicks() {}

        @SubscribeEvent
        public static void chargeTick(TickEvent.ClientTickEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (event.phase != TickEvent.Phase.END || mc.player == null || mc.isPaused()) {
                return;
            }
            keys(mc);
            if (held >= 0) {
                held++;
            }
            stronger = Math.max(0, stronger - 1);
            PowerPackets.SyncPowers powers = com.noirm.client.ClientPowers.get();
            boolean big = powers != null && powers.castingSlot() >= 0 && powers.castingSlot() < com.noirm.jutsu.JutsuBook.SLOTS && big(com.noirm.client.jutsu.QuickBar.slot(powers.castingSlot()));
            cast = Mth.lerp(big || held > Charging.FLAMES ? 0.16f : 0.07f, cast, big ? 1f : held > Charging.BURST ? 0.6f : 0f);
        }

        private static boolean big(net.minecraft.resources.ResourceLocation id) {
            var entry = id == null ? null : com.noirm.client.ClientPowers.entry(id.toString());
            return entry != null && ("A".equals(entry.rank()) || "S".equals(entry.rank()));
        }

        @SubscribeEvent
        public static void chargeLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            held = -1;
            down = stronger = 0;
            sent = false;
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ChargeOverlay {
        private ChargeOverlay() {}

        @SubscribeEvent
        public static void registerChargeOverlay(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("chakra_gathering", ChargeClient::draw);
        }
    }
}
