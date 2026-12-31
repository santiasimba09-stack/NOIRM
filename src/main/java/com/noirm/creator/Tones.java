package com.noirm.creator;

/**
 * The flat tones one colour is painted in, like a drawn cel: a light, the colour itself, two shadows, a line and the ink. Shadows
 * don't just get darker, they turn warmer (skin) or deeper (hair, cloth), which is what keeps them from looking like dirt.
 *
 * <p>Part images hold no colours of their own but these tones, as grays: {@link #GRAY_LIGHT} to {@link #GRAY_INK}, with everything
 * between two tones a mix of them ({@link #table}). {@code tools/skingen/look_kit.py} paints with the same grays.
 */
public final class Tones {
    public static final int LIGHT = 0;
    public static final int BASE = 1;
    public static final int SHADE = 2;
    public static final int DARK = 3;
    public static final int LINE = 4;
    public static final int INK = 5;
    /** The grays of the six tones in a part image, from the light to the ink. */
    private static final int STEP = 51;

    private Tones() {}

    /** A skin colour's six tones. */
    public static int[] skin(int rgb) {
        double r = (rgb >> 16 & 255) / 255.0;
        double g = (rgb >> 8 & 255) / 255.0;
        double b = (rgb & 255) / 255.0;
        double luma = r * 0.299 + g * 0.587 + b * 0.114;
        return new int[] {
                pack(r * 0.5 + 0.5, g * 0.5 + 0.47, b * 0.5 + 0.44),
                rgb & 0xFFFFFF,
                pack(r * (0.58 + 0.27 * luma), g * (0.56 + 0.18 * luma), b * (0.53 + 0.17 * luma)),
                pack(r * (0.31 + 0.285 * luma), g * (0.31 + 0.14 * luma), b * 0.41),
                pack(r * (0.135 + 0.125 * luma), g * 0.138, b * 0.165),
                0x1B1018};
    }

    /** Hair's six tones (also brows and beards). Black hair is lifted to a dark blue-grey, or its shape would be lost. */
    public static int[] hair(int rgb) {
        double[] c = {(rgb >> 16 & 255) / 255.0, (rgb >> 8 & 255) / 255.0, (rgb & 255) / 255.0};
        double luma = c[0] * 0.299 + c[1] * 0.587 + c[2] * 0.114;
        double lift = Math.max(0, 1 - luma / 0.22) * 0.8;
        double[] dark = {0.225, 0.215, 0.27};
        double top = 1e-3;
        double least = 1;
        for (int k = 0; k < 3; k++) {
            c[k] += (dark[k] - c[k]) * lift;
            top = Math.max(top, c[k]);
            least = Math.min(least, c[k]);
        }
        double sat = (top - least) / top;
        double[] white = {0.5, 0.49, 0.48};
        double[] shadowGrey = {0.66, 0.66, 0.70};
        double[] shadowWarm = {0.72, 0.60, 0.62};
        double[] darkGrey = {0.38, 0.38, 0.42};
        double[] darkWarm = {0.44, 0.32, 0.36};
        double[] inks = {0.14, 0.11, 0.13};
        double[] black = {8 / 255.0, 5 / 255.0, 8 / 255.0};
        double[][] out = new double[6][3];
        for (int k = 0; k < 3; k++) {
            out[0][k] = c[k] + (c[k] / top * 0.5 + white[k] - c[k]) * (0.52 + 0.2 * luma);
            out[1][k] = c[k];
            out[2][k] = c[k] * (shadowGrey[k] * (1 - sat) + shadowWarm[k] * sat);
            out[3][k] = c[k] * (darkGrey[k] * (1 - sat) + darkWarm[k] * sat);
            out[4][k] = c[k] * inks[k];
            out[5][k] = out[4][k] * 0.4 + black[k] * 0.6;
        }
        int[] tones = new int[6];
        for (int i = 0; i < 6; i++) {
            tones[i] = pack(out[i][0], out[i][1], out[i][2]);
        }
        return tones;
    }

    /** Cloth's six tones: worn and washed out rather than fresh, with no shine, and shadows that turn to earth instead of to violet. */
    public static int[] cloth(int rgb) {
        double r = (rgb >> 16 & 255) / 255.0, g = (rgb >> 8 & 255) / 255.0, b = (rgb & 255) / 255.0;
        double luma = r * 0.299 + g * 0.587 + b * 0.114;
        double[] c = {r, g, b};
        double[] dust = {0.30, 0.28, 0.25}; // black cloth is never black
        double lift = Math.max(0, 1 - luma / 0.16) * 0.35;
        double[] shade = {0.67, 0.63, 0.59}, dark = {0.40, 0.35, 0.31}, line = {0.17, 0.14, 0.12};
        double[][] out = new double[6][3];
        for (int k = 0; k < 3; k++) {
            double v = luma + (c[k] - luma) * 0.80;
            v = (v + (dust[k] - v) * lift) * 0.95;
            out[LIGHT][k] = v * 0.80 + (0.90 - 0.03 * k) * 0.20;
            out[BASE][k] = v;
            out[SHADE][k] = v * shade[k];
            out[DARK][k] = v * dark[k];
            out[LINE][k] = v * line[k];
            out[INK][k] = v * 0.07 + 0.018;
        }
        int[] tones = new int[6];
        for (int i = 0; i < 6; i++) {
            tones[i] = pack(out[i][0], out[i][1], out[i][2]);
        }
        return tones;
    }

    /** An iris' four rings from its colour, the bright foot first: light, colour, dark, rim. */
    public static int[] iris(int rgb) {
        double r = (rgb >> 16 & 255) / 255.0;
        double g = (rgb >> 8 & 255) / 255.0;
        double b = (rgb & 255) / 255.0;
        double luma = r * 0.299 + g * 0.587 + b * 0.114;
        double lift = Math.max(0, 1 - luma / 0.34) * 0.24; // a dark eye still has a colour to see
        double top = Math.max(1e-3, Math.max(r, Math.max(g, b)));
        r += (r / top * 0.62 - r) * lift * 1.6;
        g += (g / top * 0.62 - g) * lift * 1.6;
        b += (b / top * 0.62 - b) * lift * 1.6;
        return new int[] {pack(r + (1 - r) * 0.62, g + (1 - g) * 0.62, b + (1 - b) * 0.62), pack(r, g, b),
                pack(r * 0.52, g * 0.54, b * 0.60), pack(r * 0.16 + 0.02, g * 0.15 + 0.01, b * 0.2 + 0.03)};
    }

    /** The colour of every gray a part image can hold, for these six tones. */
    public static int[] table(int[] tones) {
        int[] out = new int[256];
        for (int gray = 0; gray < 256; gray++) {
            out[gray] = tone(tones, (255 - gray) / (float) STEP);
        }
        return out;
    }

    /** A tone between two others: 0 the light, 1 the colour, 2 its shadow ... 5 ink. */
    public static int tone(int[] tones, float t) {
        int i = Math.max(0, Math.min(4, (int) t));
        return mix(tones[i], tones[i + 1], Math.max(0f, Math.min(1f, t - i)));
    }

    public static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t);
        int g = Math.round((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | bl;
    }

    private static int pack(double r, double g, double b) {
        return channel(r) << 16 | channel(g) << 8 | channel(b);
    }

    private static int channel(double v) {
        return (int) Math.round(Math.max(0, Math.min(1, v)) * 255);
    }
}
