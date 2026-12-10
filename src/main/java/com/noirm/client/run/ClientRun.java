package com.noirm.client.run;

import com.noirm.run.RunPackets;
import com.noirm.run.RunSettings;
import net.minecraft.client.Minecraft;

/** The client's copy of the world's run settings, and the run card's opener (docs/WAVE_UNIQUE_RUNS.md). */
public final class ClientRun {
    private static RunSettings settings = RunSettings.classic();

    private ClientRun() {}

    /** The connected world's settings (the classic numbers until the server sends them). */
    public static RunSettings settings() {
        return settings;
    }

    public static void sync(RunSettings s) {
        settings = s == null ? RunSettings.classic() : s;
    }

    public static void card(RunPackets.Card card) {
        settings = card.settings();
        Minecraft.getInstance().setScreen(new RunCardScreen(card));
    }
}
