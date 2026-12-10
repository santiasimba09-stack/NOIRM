package com.noirm.science;

import com.noirm.living.LivingData;
import com.noirm.living.history.WorldHistory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

import java.util.Locale;

/**
 * The world's tech age (docs/WAVE_SCIENCE.md), rolled with its history: {@link #CLASSIC} (the Naruto era: science is
 * rare, found in labs and built at the tool bench) or {@link #MODERN} (the Boruto era: village shops sell gauges,
 * training gear, drugs and lab machines). Weights: {@code tech.classic_weight} and {@code tech.modern_weight} in
 * {@code data/noirm/living/tuning.json}.
 */
public enum TechAge {
    CLASSIC, MODERN;

    /** Mixed into the history seed so the tech roll has its own random numbers (older history rolls stay the same). */
    private static final long SALT = 0x7EC4A6E5L;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static TechAge byKey(String key) {
        for (TechAge age : values()) {
            if (age.key().equals(key)) {
                return age;
            }
        }
        return null;
    }

    /** The age a history seed rolls (as its key). */
    public static String roll(long seed) {
        TechAge forced = com.noirm.run.RunSettings.current().era().techAge(); // the run's era decides (docs/WAVE_UNIQUE_RUNS.md)
        if (forced != null) {
            return forced.key();
        }
        RandomSource r = RandomSource.create(seed ^ SALT);
        float modern = Math.max(0f, LivingData.num("tech.modern_weight", 40f));
        float classic = Math.max(0f, LivingData.num("tech.classic_weight", 60f));
        float total = modern + classic;
        return total <= 0f || r.nextFloat() * total >= modern ? CLASSIC.key() : MODERN.key();
    }

    /** This world's age, rolled now from its seed if it never was (worlds made before 0.41.0). */
    public static TechAge of(MinecraftServer server) {
        WorldHistory h = WorldHistory.get(server);
        TechAge age = byKey(h.techAge);
        if (age == null) {
            h.techAge = roll(h.rolled ? h.seed : server.overworld().getSeed());
            h.setDirty();
            age = byKey(h.techAge);
        }
        return age == null ? CLASSIC : age;
    }

    public static TechAge of(Level level) {
        MinecraftServer server = level.getServer();
        return server == null ? CLASSIC : of(server);
    }

    public static boolean modern(Level level) {
        return of(level) == MODERN;
    }

    public static void set(MinecraftServer server, TechAge age) {
        WorldHistory h = WorldHistory.get(server);
        h.techAge = age.key();
        h.setDirty();
    }
}
