package com.noirm.client.mind;

import com.noirm.Noirm;
import com.noirm.mind.MindPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * What the client knows of its mindscape session (docs/WAVE_SCIENCE.md S2): the last {@link MindPackets.State}, when it
 * came, and the mood colour the sky, the fog and the HUD ease towards (each trial has its own).
 */
public final class ClientMind {
    private static MindPackets.State state = MindPackets.State.NONE;
    private static long ticks, receivedAt, startedAt, overAt = -1;
    private static String lastTrial = "";
    /** The mood colour now (eased) and its target, 0..1 RGB. */
    private static final float[] mood = {0.05f, 0.35f, 0.42f}, target = {0.05f, 0.35f, 0.42f};

    private ClientMind() {}

    public static void state(MindPackets.State s) {
        if (s.active() && !state.active()) {
            startedAt = ticks;
        }
        if (!s.trial().equals(lastTrial)) {
            lastTrial = s.trial();
            startedAt = ticks;
            overAt = -1;
        }
        if (s.over() && !state.over()) {
            overAt = ticks;
        }
        state = s;
        receivedAt = ticks;
        int c = moodOf(s.trial());
        target[0] = (c >> 16 & 255) / 255f;
        target[1] = (c >> 8 & 255) / 255f;
        target[2] = (c & 255) / 255f;
    }

    public static MindPackets.State state() {
        return state;
    }

    public static boolean active() {
        return state.active();
    }

    /** Client ticks since the state came (for counting down between packets). */
    public static long sinceState() {
        return ticks - receivedAt;
    }

    /** Client ticks since the hall or this trial began. */
    public static long sinceStart() {
        return ticks - startedAt;
    }

    /** Client ticks since the trial ended, or -1. */
    public static long sinceOver() {
        return overAt < 0 ? -1 : ticks - overAt;
    }

    public static long now() {
        return ticks;
    }

    /** The eased mood colour, 0..1 RGB (don't keep the array). */
    public static float[] mood() {
        return mood;
    }

    /** Each trial's mood colour: the hall teal, the past amber, fear violet, the rival steel... */
    public static int moodOf(String trial) {
        return switch (trial) {
            case "past" -> 0xC08A3A;
            case "fear" -> 0x7A2AA8;
            case "rival" -> 0x6F8FB0;
            case "dark_self" -> 0x4A1060;
            case "beast" -> 0xE0501A;
            case "kama" -> 0xB01030;
            case "curse" -> 0x6A2AC0;
            case "cells" -> 0x4AA040;
            default -> 0x1AA0B0;
        };
    }

    static void reset() {
        state = MindPackets.State.NONE;
        lastTrial = "";
        overAt = -1;
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class MindClientEvents {
        private MindClientEvents() {}

        @SubscribeEvent
        public static void mindClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || Minecraft.getInstance().isPaused()) {
                return;
            }
            ticks++;
            for (int i = 0; i < 3; i++) {
                mood[i] = Mth.lerp(0.04f, mood[i], target[i]);
            }
        }

        @SubscribeEvent
        public static void mindLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            reset();
        }
    }
}
