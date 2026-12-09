package com.noirm.living.news;

/** How big a piece of world news is, and so how loud its popup (docs/WAVE_UNIQUE.md, "World news"). */
public enum NewsTier {
    /** A village raided nearby: a small banner at the top. */
    LOCAL,
    /** A beast sighted, a clan feud: an ink scroll unrolling, with a paper sound. */
    REGIONAL,
    /** A Great War, a beast rampage, a Kage dies: a full-screen brush-stroke title with a drum hit. */
    WORLD;

    public static NewsTier byName(String name) {
        for (NewsTier t : values()) {
            if (t.name().equalsIgnoreCase(name)) {
                return t;
            }
        }
        return LOCAL;
    }
}
