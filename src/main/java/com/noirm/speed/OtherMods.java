package com.noirm.speed;

import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.LoadingModList;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * NOIRM now does what several small speed mods did, in its own way. If one of them is still in the mods folder it keeps its job:
 * ours switches itself off so the two never fight, and the title screen says once in one line which mods can go.
 */
public final class OtherMods {
    public enum Job {
        /** Not drawing what is behind walls. */
        HIDE("entityculling"),
        /** Few frames in the background. */
        REST("dynamic_fps", "dynamicfps"),
        /** Entering a world sooner. */
        QUICK_START("fastload"),
        /** The light table, painted only on change. */
        LIGHT("badoptimizations"),
        /** Experience in clumps. */
        ORBS("clumps"),
        /** Saving without a stop. */
        SAVING("fastasyncworldsave", "fast_async_world_save");

        final String[] mods;

        Job(String... mods) {
            this.mods = mods;
        }
    }

    private static final Map<Job, String> FOUND = new EnumMap<>(Job.class);
    private static boolean looked;

    private OtherMods() {}

    private static synchronized void look() {
        LoadingModList list = LoadingModList.get(); // (known before the mods themselves are made)
        if (looked || list == null) {
            return;
        }
        looked = true;
        for (Job job : Job.values()) {
            for (String mod : job.mods) {
                if (list.getModFileById(mod) != null) {
                    FOUND.put(job, mod);
                    break;
                }
            }
        }
    }

    /** Whether another mod is here that does {@code job}. */
    public static boolean does(Job job) {
        if (!looked) {
            look();
        }
        return FOUND.containsKey(job);
    }

    /** The names of those mods, for the title screen. */
    public static List<String> names() {
        look();
        List<String> out = new ArrayList<>();
        for (String mod : FOUND.values()) {
            out.add(ModList.get().getModContainerById(mod).map(c -> c.getModInfo().getDisplayName()).orElse(mod));
        }
        return out;
    }
}
