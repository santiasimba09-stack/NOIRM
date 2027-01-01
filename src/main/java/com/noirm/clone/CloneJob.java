package com.noirm.clone;

import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.Map;

/**
 * What a shadow clone does while you do something else (docs/WAVE_CLONES.md). What one learns in a minute is written here, by the same
 * keys training uses ({@code workout.Gains}). A clone's memories are knowledge: craft, seals, chakra and natures come back whole, but it
 * takes its muscles with it, so work of the body brings back only what the body learnt about moving ({@link #STRENGTH}, {@link #RUN}).
 */
public enum CloneJob {
    /** Beside you: fights who you fight, trains along with you. What every clone does until told otherwise. */
    FOLLOW("伴", 0xFFB9A68A, Map.of()),
    /** Stays where it was told to and fights whatever comes near. */
    GUARD("守", 0xFFE05A5A, Map.of()),
    /** Goes round far out and remembers who is there. */
    SCOUT("探", 0xFF8FE0D0, Map.of("speed", 4f, "perception", 6f)),
    STRENGTH("力", 0xFFE07A4A, Map.of("strength", 8f, "stamina", 3f, "arms", 4f, "core", 4f, "legs", 3f)),
    RUN("走", 0xFF8FD060, Map.of("speed", 11f, "stamina", 6f, "legs", 3f, "lungs", 5f)),
    /** Alone against the air or a dummy; two of them spar. */
    TAIJUTSU("体", 0xFFF0D070, Map.of("taijutsu", 20f, "speed", 5f, "perception", 3f)),
    CONTROL("気", 0xFF6FB3E8, Map.of("control", 14f, "seals", 7f)),
    /** One jutsu of yours, again and again. */
    JUTSU("術", 0xFF4A90F0, Map.of("ninjutsu", 9f, "seals", 4f, "reserves", 5f)),
    /** The nature you are learning, or the two you are bringing together. */
    NATURE("性", 0xFF7FD36A, Map.of("control", 3f)),
    /** Sits still and gathers nature energy for you. */
    SENJUTSU("仙", 0xFFE8A050, Map.of("reserves", 4f));

    public final String glyph;
    public final int color;
    /** Experience a minute, by key. */
    public final Map<String, Float> minute;

    CloneJob(String glyph, int color, Map<String, Float> minute) {
        this.glyph = glyph;
        this.color = color;
        this.minute = minute;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component label() {
        return Component.translatable("clone.noirm.job." + key());
    }

    /** It has something to do of its own, and holds together much longer for it. */
    public boolean works() {
        return this != FOLLOW;
    }

    /** It keeps to a spot of its own in the group. */
    public boolean stays() {
        return this != FOLLOW && this != SCOUT && this != RUN;
    }

    public static CloneJob byKey(String key) {
        for (CloneJob job : values()) {
            if (job.key().equals(key)) {
                return job;
            }
        }
        return FOLLOW;
    }

    /** A job with what it is about: {@code jutsu|noirm:universal/rasengan}, {@code strength}. */
    public record Order(CloneJob job, String about) {
        public static final Order NONE = new Order(FOLLOW, "");

        public String code() {
            return about.isEmpty() ? job.key() : job.key() + "|" + about;
        }

        public static Order of(String code) {
            int cut = code.indexOf('|');
            return new Order(byKey(cut < 0 ? code : code.substring(0, cut)), cut < 0 ? "" : code.substring(cut + 1));
        }

        /** "Practise: Rasengan". */
        public Component label() {
            if (job == NATURE && !about.isEmpty()) {
                return about.equals(CloneOrders.FUSION) ? Component.translatable("clone.noirm.job.nature.fusion") : Component.translatable(CloneOrders.nature(this) == null ? "clone.noirm.job.nature" : CloneOrders.nature(this).translationKey());
            }
            net.minecraft.resources.ResourceLocation id = job == JUTSU ? net.minecraft.resources.ResourceLocation.tryParse(about) : null;
            return id == null || about.isEmpty() ? job.label() : Component.translatable("jutsu." + id.getNamespace() + "." + id.getPath().replace('/', '.'));
        }
    }
}
