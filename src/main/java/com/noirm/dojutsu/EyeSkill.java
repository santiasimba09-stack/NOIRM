package com.noirm.dojutsu;

import java.util.List;
import java.util.Locale;

/**
 * Everything the Sharingan can learn (docs/WAVE_BOTH_EYES.md): six paths that grow outwards from the pupil like the
 * fibres of an iris. {@code ring}: what the eyes must be (1-3 tomoe, 4 Mangekyō, 5 Eternal); {@code slot}: where on its
 * path's sixth of the eye it sits (-1 to 1). The order is saved and sent as bits: new ones only at the end.
 */
public enum EyeSkill {
    // Insight: reading what is
    FAR_HANDS(Path.INSIGHT, 1, 0f, 1),
    EARLY_WARNING(Path.INSIGHT, 2, -0.5f, 1, FAR_HANDS),
    CHAKRA_LEVEL(Path.INSIGHT, 2, 0.5f, 1, FAR_HANDS),
    OPENING(Path.INSIGHT, 3, 0f, 2, EARLY_WARNING, CHAKRA_LEVEL),
    TRUTH(Path.INSIGHT, 4, 0f, 2, OPENING),
    // Foresight: reading what is about to be
    AIM_LINES(Path.FORESIGHT, 2, 0f, 1),
    FAR_FUTURE(Path.FORESIGHT, 3, -0.6f, 1, AIM_LINES),
    ALREADY_GONE(Path.FORESIGHT, 3, 0.6f, 1, AIM_LINES),
    GLIMPSE(Path.FORESIGHT, 3, 0f, 2, AIM_LINES),
    LONG_GLIMPSE(Path.FORESIGHT, 4, 0f, 2, GLIMPSE),
    // Copy: making it yours
    STEADY_HANDS(Path.COPY, 1, 0f, 1),
    QUICK_STUDY(Path.COPY, 2, 0f, 1, STEADY_HANDS),
    TRUE_MIRROR(Path.COPY, 3, -0.5f, 1, QUICK_STUDY),
    SAME_SEALS(Path.COPY, 3, 0.5f, 2, QUICK_STUDY),
    BLOOD_SECRETS(Path.COPY, 4, 0f, 1, TRUE_MIRROR, SAME_SEALS),
    // Hypnosis: making them see it
    LONG_GAZE(Path.HYPNOSIS, 1, 0f, 1),
    DEEP_GAZE(Path.HYPNOSIS, 2, -0.5f, 1, LONG_GAZE),
    SILVER_TONGUE(Path.HYPNOSIS, 2, 0.5f, 1, LONG_GAZE),
    SECOND_MIND(Path.HYPNOSIS, 3, -0.5f, 1, DEEP_GAZE),
    PUPPETEER(Path.HYPNOSIS, 3, 0.5f, 2, SILVER_TONGUE),
    NO_ESCAPE(Path.HYPNOSIS, 4, -0.5f, 1, SECOND_MIND),
    DREAM_IN_DREAM(Path.HYPNOSIS, 4, 0.5f, 2, PUPPETEER, SECOND_MIND),
    // Body: keeping up with the eyes
    LIGHT_FEET(Path.BODY, 1, 0f, 1),
    SHARP_TIMING(Path.BODY, 2, -0.5f, 1, LIGHT_FEET),
    RED_TRAIL(Path.BODY, 2, 0.5f, 1, LIGHT_FEET),
    SPARE_BREATH(Path.BODY, 3, 0f, 1, SHARP_TIMING, RED_TRAIL),
    SLOW_WORLD(Path.BODY, 4, 0f, 1, SPARE_BREATH),
    // The Price: what a Mangekyō costs, and what it gives back
    DRY_EYES(Path.PRICE, 4, -0.72f, 1),
    FIRE_HANDS(Path.PRICE, 4, -0.24f, 1),
    GUARDIAN_BOND(Path.PRICE, 4, 0.24f, 1),
    SECOND_LIGHT(Path.PRICE, 4, 0.72f, 1),
    TWIN_GAZE(Path.PRICE, 5, -0.4f, 2, DRY_EYES, FIRE_HANDS),
    BOUNDLESS(Path.PRICE, 5, 0.4f, 2, GUARDIAN_BOND, SECOND_LIGHT);

    /** The six paths, clockwise from the top. */
    public enum Path {
        INSIGHT("見"), FORESIGHT("先"), COPY("写"), HYPNOSIS("幻"), BODY("体"), PRICE("代");

        private final String kanji;

        Path(String kanji) {
            this.kanji = kanji;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String kanji() {
            return kanji;
        }
    }

    public static final int RINGS = 5;

    private final Path path;
    private final int ring;
    private final float slot;
    private final int cost;
    private final List<EyeSkill> after;

    /** {@code after}: any one of these comes first (none: it grows from the pupil). */
    EyeSkill(Path path, int ring, float slot, int cost, EyeSkill... after) {
        this.path = path;
        this.ring = ring;
        this.slot = slot;
        this.cost = cost;
        this.after = List.of(after);
    }

    public Path path() {
        return path;
    }

    public int ring() {
        return ring;
    }

    public float slot() {
        return slot;
    }

    public int cost() {
        return cost;
    }

    public List<EyeSkill> after() {
        return after;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public long bit() {
        return 1L << ordinal();
    }

    public static EyeSkill byKey(String key) {
        for (EyeSkill skill : values()) {
            if (skill.key().equals(key)) {
                return skill;
            }
        }
        return null;
    }
}
