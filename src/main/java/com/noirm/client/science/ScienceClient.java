package com.noirm.client.science;

import com.noirm.science.ChakraGauge;
import com.noirm.science.PotentialScan;
import com.noirm.science.SciencePackets;
import net.minecraft.client.Minecraft;

/**
 * The client's side of science (docs/WAVE_SCIENCE.md): where the science packets land. Holds the dream's state
 * and opens the screens.
 */
public final class ScienceClient {
    private static SciencePackets.SimState sim = SciencePackets.SimState.NONE;
    /** Client tick the sim state arrived on (to count down between packets). */
    private static long simAt;
    private static SciencePackets.SimResult result;
    private static long resultAt;

    private ScienceClient() {}

    static long now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime();
    }

    public static void gauge(ChakraGauge.Reading reading) {
        Minecraft.getInstance().setScreen(new GaugeScreen(reading));
    }

    public static void scan(PotentialScan.Result result) {
        Minecraft.getInstance().setScreen(new BloodScreen(result));
    }

    public static void simMenu(SciencePackets.SimMenu menu) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof DreamScreen screen) {
            screen.refresh(menu);
        } else {
            mc.setScreen(new DreamScreen(menu));
        }
    }

    public static void simState(SciencePackets.SimState state) {
        if (state.active() && !sim.active()) {
            DreamVeil.start(true);
        } else if (!state.active() && sim.active()) {
            DreamVeil.start(false);
        }
        sim = state;
        simAt = now();
    }

    public static void simResult(SciencePackets.SimResult r) {
        result = r;
        resultAt = now();
    }

    public static SciencePackets.SimState sim() {
        return sim;
    }

    public static long simAge() {
        return now() - simAt;
    }

    public static SciencePackets.SimResult result() {
        return result;
    }

    public static long resultAge() {
        return now() - resultAt;
    }

    public static void dismissResult() {
        result = null;
    }

    /** Leaving the world clears everything. */
    public static void reset() {
        sim = SciencePackets.SimState.NONE;
        result = null;
    }
}
