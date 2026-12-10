package com.noirm.client.science;

import com.noirm.science.ChakraGauge;
import com.noirm.science.PotentialScan;
import com.noirm.science.SciencePackets;
import net.minecraft.client.Minecraft;

/**
 * The client's side of science (docs/WAVE_SCIENCE.md): where the science packets land. Holds the HUD states (the
 * simulation, the reflex trainer, the chakra press) and opens the hologram screens.
 */
public final class ScienceClient {
    private static SciencePackets.SimState sim = SciencePackets.SimState.NONE;
    /** Client tick the sim state arrived on (to count down between packets). */
    private static long simAt;
    private static SciencePackets.ReflexState reflex;
    private static long reflexAt;
    private static SciencePackets.PressState press;
    private static long pressAt;
    private static SciencePackets.SimResult result;
    private static long resultAt;
    private static long hitAt = -100;

    private ScienceClient() {}

    static long now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime();
    }

    public static void gauge(ChakraGauge.Reading reading) {
        Minecraft.getInstance().setScreen(new GaugeScreen(reading));
    }

    public static void scan(PotentialScan.Result result) {
        Minecraft.getInstance().setScreen(new ScanScreen(result));
    }

    public static void simMenu(SciencePackets.SimMenu menu) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof SimScreen screen) {
            screen.refresh(menu);
        } else {
            mc.setScreen(new SimScreen(menu));
        }
    }

    public static void simState(SciencePackets.SimState state) {
        if (state.active() && sim.active() && state.copiesLeft() < sim.copiesLeft()) {
            hitAt = now(); // a copy broke: the HUD glitches
        }
        if (state.active() && !sim.active()) {
            DataRush.start(true);
        } else if (!state.active() && sim.active()) {
            DataRush.start(false);
        }
        sim = state;
        simAt = now();
    }

    public static void simResult(SciencePackets.SimResult r) {
        result = r;
        resultAt = now();
    }

    public static void reflex(SciencePackets.ReflexState state) {
        reflex = state.running() ? state : null;
        reflexAt = now();
    }

    public static void press(SciencePackets.PressState state) {
        press = state.running() ? state : null;
        pressAt = now();
        if (state.result() != 0) {
            PressHud.flash(state.result());
        }
    }

    public static SciencePackets.SimState sim() {
        return sim;
    }

    public static long simAge() {
        return now() - simAt;
    }

    public static SciencePackets.ReflexState reflexState() {
        return reflex;
    }

    public static long reflexAge() {
        return now() - reflexAt;
    }

    public static SciencePackets.PressState pressState() {
        return press;
    }

    public static long pressAge() {
        return now() - pressAt;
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

    /** Ticks since a copy broke or the player was hit hard (the HUD's glitch). */
    public static long sinceGlitch() {
        return now() - hitAt;
    }

    public static void glitch() {
        hitAt = now();
    }

    /** Leaving the world clears everything. */
    public static void reset() {
        sim = SciencePackets.SimState.NONE;
        reflex = null;
        press = null;
        result = null;
    }
}
