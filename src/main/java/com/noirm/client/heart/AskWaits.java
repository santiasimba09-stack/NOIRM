package com.noirm.client.heart;

import com.noirm.Noirm;
import com.noirm.client.rinnegan.ClientRinne;
import com.noirm.client.ui.Theme;
import com.noirm.heart.HeartPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Whoever has a question waits until you have a moment: as long as you walk, fly, strike or hold a power, no page opens over what you are doing. A line says
 * who is waiting; stand still and they ask. After fifteen seconds they ask anyway.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class AskWaits {
    private static final int STILL = 8, LONGEST = 300, TALKING = 40;

    private static HeartPackets.Ask waiting;
    private static int waited, still, talked = TALKING;

    private AskWaits() {}

    static void ask(HeartPackets.Ask ask) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof AskScreen || talked < TALKING || still >= STILL && mc.screen == null) { // in the middle of a talk, or standing there with time
            AskScreen.show(ask);
            waiting = null;
        } else {
            waiting = ask;
            waited = 0;
        }
    }

    private static boolean busy(Minecraft mc) {
        Options keys = mc.options;
        return keys.keyUp.isDown() || keys.keyDown.isDown() || keys.keyLeft.isDown() || keys.keyRight.isDown() || keys.keyJump.isDown() || keys.keyAttack.isDown() || keys.keyUse.isDown()
                || mc.player.hurtTime > 0 || ClientRinne.holding() >= 0;
    }

    @SubscribeEvent
    public static void askTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.player == null || mc.isPaused()) {
            return;
        }
        still = busy(mc) ? 0 : Math.min(STILL, still + 1);
        talked = mc.screen instanceof AskScreen ? 0 : Math.min(TALKING, talked + 1);
        if (waiting != null && mc.screen == null && (++waited > LONGEST || still >= STILL)) {
            AskScreen.show(waiting);
            waiting = null;
        }
    }

    @SubscribeEvent
    public static void askGone(ClientPlayerNetworkEvent.LoggingOut event) {
        waiting = null;
    }

    private static void draw(GuiGraphics g, float partial, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (waiting == null || mc.options.hideGui || mc.screen != null) {
            return;
        }
        float in = Mth.clamp((waited + partial - 6) / 10f, 0, 1);
        int alpha = Math.round(in * (200 + 55 * Mth.sin((waited + partial) * 0.2f)));
        if (alpha < 8) {
            return;
        }
        Component line = Component.translatable("hud.noirm.ask.waits", waiting.title());
        int w = mc.font.width(line), x = (width - w) / 2, y = height - 82;
        g.fill(x - 6, y - 4, x + w + 6, y + 12, Math.round(in * 130) << 24 | 0x0A0610);
        g.fill(x - 6, y + 11, x + w + 6, y + 12, alpha << 24 | Theme.SEAL & 0xFFFFFF);
        g.drawString(mc.font, line, x, y, alpha << 24 | 0xF4EBDD, true);
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class AskWaitsRegistration {
        private AskWaitsRegistration() {}

        @SubscribeEvent
        public static void registerAskLine(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("ask_waits", (gui, g, partial, width, height) -> draw(g, partial, width, height));
        }
    }
}
