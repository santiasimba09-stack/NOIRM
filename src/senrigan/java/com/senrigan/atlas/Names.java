package com.senrigan.atlas;

/** What people call the places of a tile: every region and every great peak gets a word of its own (the words are in the lang files, tools/landgen/gen_names.py). */
public final class Names {
    /** Words there are (senrigan.name.0 and on). */
    public static final int WORDS = 50;

    private Names() {}

    /** The word of the {@code n}th named thing of a tile: no word comes twice before all have been used. */
    public static int word(Atlas a, int n) {
        int[] deck = new int[WORDS];
        for (int i = 0; i < WORDS; i++) {
            deck[i] = i;
        }
        long h = Rand.hash(a.seed, a.tx, a.tz, 77);
        for (int i = WORDS - 1; i > 0; i--) {
            h = Rand.mix(h + i);
            int j = (int) Math.floorMod(h, (long) (i + 1)), t = deck[i];
            deck[i] = deck[j];
            deck[j] = t;
        }
        return deck[n % WORDS];
    }

    /** Peaks take their words from the other end of the deck. */
    public static int peak(Atlas a, int n) {
        return word(a, WORDS - 1 - n % WORDS);
    }
}
