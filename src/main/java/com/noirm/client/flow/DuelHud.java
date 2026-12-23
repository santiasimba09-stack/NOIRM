package com.noirm.client.flow;

import com.noirm.Noirm;
import com.noirm.client.ClientCombat;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HudKit;
import com.noirm.client.ui.Smooth;
import com.noirm.client.ui.Theme;
import com.noirm.impact.FeelSettings;
import com.noirm.network.DuelPackets;
import com.noirm.network.NoirmNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The shared fight core on your screen (combat.FightCore): a thin heat bar with your vanish pips as dots at its right
 * end, one line when a finisher or the ultimate is there to be thrown, and a soft drum on the fight's beat
 * ({@code /noirm feel drum}). Middle mouse held in combat mode throws the ultimate.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class DuelHud {
    /** Ticks the middle mouse button is held before the ultimate goes: long enough that a slip of the wheel doesn't. */
    public static final int HOLD = 6;
    private static final Smooth HEAT = new Smooth(Anim.BAR_TAU_MS);
    private static final int PIPS = 3;
    private static final float MAX_HEAT = 5f;

    private static DuelPackets.Sync state;
    private static int finisherLeft;
    private static long lastBeat = Long.MIN_VALUE;
    private static int held;

    private DuelHud() {}

    public static void sync(DuelPackets.Sync sync) {
        if (state == null || state.beatFrom() != sync.beatFrom()) {
            lastBeat = Long.MIN_VALUE;
        }
        state = sync;
        finisherLeft = sync.finisher();
    }

    /** The last state the server sent, or null. */
    public static DuelPackets.Sync state() {
        return state;
    }

    /** Draws the rows at {@code x, y}; returns the y below them. */
    public static int draw(GuiGraphics g, Font font, int x, int y, int w) {
        DuelPackets.Sync s = state;
        if (s == null) {
            return y;
        }
        HEAT.update(Math.max(0f, Math.min(1f, s.heat() / MAX_HEAT)));
        String pips = "●".repeat(Math.max(0, Math.min(PIPS, s.pips()))) + "○".repeat(Math.max(0, PIPS - s.pips()));
        String label = Component.translatable("hud.noirm.duel.heat").getString() + (s.initiative() ? " ▲" : "");
        y = HudKit.barRow(g, font, x, y, w, label, pips, 1f, HEAT, s.ultimate() ? 0xFFFFC040 : 0xFFE07830);
        boolean blink = (System.currentTimeMillis() / 160) % 2 == 0;
        if (finisherLeft > 0) {
            HudKit.text(g, font, Component.translatable("hud.noirm.duel.finisher"), x, y, blink ? 0xFFFFFFFF : 0xFFFFC040, 1f);
            y += Theme.LINE + 2;
        } else if (s.ultimate()) {
            HudKit.text(g, font, Component.translatable("hud.noirm.duel.ultimate"), x, y, 0xFFFFC040, blink ? 1f : 0.75f);
            y += Theme.LINE + 2;
        }
        return y;
    }

    @SubscribeEvent
    public static void duelTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.player == null || mc.level == null || mc.isPaused()) {
            return;
        }
        if (finisherLeft > 0) {
            finisherLeft--;
        }
        DuelPackets.Sync s = state;
        if (s != null && s.beat() > 1f && ClientCombat.isCombatMode() && FeelSettings.drum() > 0f) {
            long beat = (long) Math.floor((mc.level.getGameTime() - s.beatFrom()) / s.beat());
            if (lastBeat != Long.MIN_VALUE && beat > lastBeat) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), beat % 4 == 0 ? 0.62f : 0.55f,
                        FeelSettings.drum() * 0.6f));
            }
            lastBeat = beat;
        }
        boolean down = ClientCombat.isCombatMode() && mc.screen == null && mc.options.keyPickItem.isDown();
        held = down ? held + 1 : 0;
        if (held == HOLD) {
            NoirmNetwork.sendToServer(new DuelPackets.Ultimate());
        }
    }

    /** The middle mouse button is the ultimate's in combat mode: no block picking. */
    @SubscribeEvent
    public static void pick(InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isPickBlock() && ClientCombat.isCombatMode()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void duelLoggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        state = null;
        finisherLeft = held = 0;
    }
}
