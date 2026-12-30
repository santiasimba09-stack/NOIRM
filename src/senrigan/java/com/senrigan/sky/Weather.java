package com.senrigan.sky;

import com.senrigan.atlas.Noise2;

/**
 * The six weathers of the new land, worked out from the game time and the place alone: great patches of weather drift across
 * the country on the wind, and everyone standing in one spot sees the same thing. A look and a sound only: nothing here
 * hurts, slows or wets anybody, and nothing is sent over the network. How much of each a country gets is in {@link Climate}.
 */
public final class Weather {
    public enum Kind {
        /** A black wall of cloud, then hard rain and thunder. */
        STORM(1700, 3.2, 0.37, 1.15),
        /** Sand on the wind, thick enough to lose the horizon. */
        SAND(1500, 4.2, .34, 1.05),
        /** A white bank rolling over low ground, thickest around dawn. */
        FOG(1100, 1.1, .30, .95),
        /** Snow driven sideways. */
        SNOW(1600, 3.4, .33, 1.05),
        /** Rain with the sun out, and a rainbow. */
        SUN_SHOWER(800, 2.0, .36, 1.3),
        /** Wind that carries leaves. */
        LEAVES(900, 3.0, .12, .95);

        /** Size of a patch (blocks), its speed (blocks a second), where in the noise it begins, and how far to its heart. */
        final double size, speed, edge, soft;

        Kind(double size, double speed, double edge, double soft) {
            this.size = size;
            this.speed = speed;
            this.edge = edge;
            this.soft = (soft - edge) * .35;
        }
    }

    public static final Kind[] KINDS = Kind.values();
    private static final Noise2[] FIELDS = new Noise2[KINDS.length];

    static {
        for (int i = 0; i < FIELDS.length; i++) {
            FIELDS[i] = new Noise2(0x5E11L * 7919 + i * 104729L);
        }
    }

    private Weather() {}

    /** Which way the wind blows (radians): it wanders slowly, half a turn in about an hour. */
    public static double heading(double time, long salt) {
        return .6 + (salt & 7) * .7 + Math.sin(time / 26000.0) * .9 + Math.sin(time / 9100.0 + 2) * .25;
    }

    /**
     * How strong this weather is here, 0 (none) to 1 (its heart).
     *
     * @param share what the country's climate gives it: 0 never, 1 usual, 2 very often
     */
    public static float at(Kind kind, double x, double z, double time, long salt, double share) {
        if (share <= 0) {
            return 0;
        }
        // The patches travel along one line for good (a wind that turned would fling far patches about).
        double way = .6 + (salt & 7) * .7, gone = time / 20.0 * kind.speed;
        double u = (x - Math.cos(way) * gone) / kind.size + (salt >>> 8 & 1023), v = (z - Math.sin(way) * gone) / kind.size + (salt >>> 20 & 1023);
        Noise2 n = FIELDS[kind.ordinal()];
        double f = n.at(u, v) * .8 + n.at(u * 2.7 + 9, v * 2.7) * .2;
        double s = (f - kind.edge + (share - 1) * .3) / kind.soft;
        if (s <= 0) {
            return 0;
        }
        s = Math.min(1, s);
        return (float) (s * s * (3 - 2 * s));
    }

    /** Fog likes the morning: 1 around dawn, a third at noon. {@code day} is the time of day, 0 to 24000 (0 is sunrise). */
    public static float dawn(long day) {
        double h = Math.cos((Math.floorMod(day, 24000L) - 500) / 24000.0 * Math.PI * 2);
        return (float) (.66 + .34 * h);
    }
}
