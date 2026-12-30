package com.senrigan.atlas;

/** A place there is only one of (or a scar of an old war): what it is, its middle (tile blocks), radius, ground height and turn. */
public final class Wonder {
    public enum Kind {
        /** The stump of a tree that once held up the sky. */
        STUMP(150),
        /** A round hole where a city stood, and what is left of it. */
        CRATER(330),
        /** Two giants of stone facing each other over a waterfall. */
        STATUES(230),
        /** The sea turning round a hole in itself. */
        SPIRAL(210),
        /** Water falling from a cliff higher than the clouds. */
        SKYFALL(260),
        /** Two armies and their last techniques, frozen where they stood. */
        FROZEN(240),
        /** Mount Myoboku: a hidden land of leaf plants and oil. */
        MYOBOKU(700),
        /** A battlefield nothing has grown over yet. */
        SCAR(260);

        public final int radius;

        Kind(int radius) {
            this.radius = radius;
        }
    }

    public final Kind kind;
    public final double x, z, radius;
    public final int y;
    /** Radians; its own meaning for each kind (the way the water runs, the way the cliff faces). */
    public final double turn;
    public final long seed;

    Wonder(Kind kind, double x, double z, double radius, int y, double turn, long seed) {
        this.kind = kind;
        this.x = x;
        this.z = z;
        this.radius = radius;
        this.y = y;
        this.turn = turn;
        this.seed = seed;
    }
}
