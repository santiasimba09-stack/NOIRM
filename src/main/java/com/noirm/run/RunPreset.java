package com.noirm.run;

import com.noirm.run.RunSettings.CanonLevel;
import com.noirm.run.RunSettings.Era;
import com.noirm.run.RunSettings.Storyteller;

/**
 * One-click run setups (docs/WAVE_UNIQUE_RUNS.md). The tier multipliers run Civilian, Genin, Chūnin, Jōnin, Kage, Sage.
 * Canon story is the default: more rerolls than before 0.43.0, canon odds. Pity starts off in all of them (pure luck).
 */
public enum RunPreset {
    /** Rerolls 6/6/4/4 + 3 shared, canon odds, Mixed canon, the present, the Patient Sage. */
    CANON_STORY,
    /** 8/8/6/6 + 5, rare things common (up to ×10), 10 % jinchūriki, Original, the Wandering Bard, a quirk always. */
    CHAOS,
    /** 1/1/1/1, rare things rarer (down to ×0.25), 1 % jinchūriki, the War God. */
    HARD_LIFE,
    /** 10/10/6/6 + 10, rare things likelier (up to ×4), 8 % jinchūriki. */
    LEGEND_RUN,
    /** Whatever you set: changing any number turns a run Custom. */
    CUSTOM;

    public static final float[] CANON_TIERS = {1f, 1f, 1f, 1f, 1f, 1f};
    public static final float[] CHAOS_TIERS = {0.5f, 0.75f, 1.5f, 3f, 6f, 10f};
    public static final float[] HARD_TIERS = {1.5f, 1.2f, 1f, 0.6f, 0.4f, 0.25f};
    public static final float[] LEGEND_TIERS = {0.6f, 0.8f, 1.2f, 2f, 3f, 4f};

    public String key() {
        return RunSettings.keyOf(this);
    }

    /** Sets every value this preset decides (Custom only marks the settings Custom). */
    public void apply(RunSettings s) {
        switch (this) {
            case CANON_STORY -> s.presetValues(6, 6, 4, 4, 3, CANON_TIERS, RunSettings.DEFAULT_JINCHURIKI, 1f, 1f,
                    RunSettings.DEFAULT_QUIRK, CanonLevel.MIXED, Era.PRESENT, Storyteller.PATIENT_SAGE);
            case CHAOS -> s.presetValues(8, 8, 6, 6, 5, CHAOS_TIERS, 0.10f, 2f, 2f, 1f, CanonLevel.ORIGINAL, Era.PRESENT,
                    Storyteller.WANDERING_BARD);
            case HARD_LIFE -> s.presetValues(1, 1, 1, 1, 0, HARD_TIERS, 0.01f, 0.5f, 0.5f, RunSettings.DEFAULT_QUIRK,
                    CanonLevel.MIXED, Era.PRESENT, Storyteller.WAR_GOD);
            case LEGEND_RUN -> s.presetValues(10, 10, 6, 6, 10, LEGEND_TIERS, 0.08f, 1.5f, 1.5f, RunSettings.DEFAULT_QUIRK,
                    CanonLevel.MIXED, Era.PRESENT, Storyteller.PATIENT_SAGE);
            case CUSTOM -> { }
        }
        switch (this) { // gifts and flaws (wave 3): base gifts, most flaws, hidden share
            case CANON_STORY -> s.presetGifts(RunSettings.DEFAULT_GIFTS, RunSettings.DEFAULT_FLAWS, RunSettings.DEFAULT_HIDDEN);
            case CHAOS -> s.presetGifts(3, 3, 0.4f);
            case HARD_LIFE -> s.presetGifts(2, 2, 0.35f);
            case LEGEND_RUN -> s.presetGifts(3, 1, 0.2f);
            case CUSTOM -> { }
        }
        s.setPresetOnly(this);
    }
}
