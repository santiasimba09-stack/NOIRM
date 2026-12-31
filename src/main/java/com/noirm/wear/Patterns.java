package com.noirm.wear;

/** The patterns cloth can be printed with, over its main colour. Each says where it is, in model pixels of the garment's picture. */
public final class Patterns {
    public static final String[] NAMES = {"plain", "stripes", "bands", "dots", "check", "diamonds", "waves", "scales", "arrows", "leaf_star", "crosses", "patches", "rain"};
    public static final int COUNT = NAMES.length;

    private Patterns() {}

    /** Is the pattern's own colour here? */
    public static boolean at(int pattern, float x, float y) {
        return switch (pattern) {
            case 1 -> wrap(x, 1.6f) < 0.6f;
            case 2 -> wrap(y, 2.4f) < 0.9f;
            case 3 -> dot(x, y, 2f, 0.42f) || dot(x + 1f, y + 1f, 2f, 0.42f);
            case 4 -> wrap(x, 2f) < 1f != wrap(y, 2f) < 1f;
            case 5 -> Math.abs(wrap(x, 2f) - 1f) + Math.abs(wrap(y, 3f) - 1.5f) / 1.5f < 0.62f;
            case 6 -> waves(x, y);
            case 7 -> wrap(y, 1.4f) / 1.4f > Math.abs(wrap(x + ((int) Math.floor(y / 1.4f) & 1) * 0.8f, 1.6f) - 0.8f) / 0.8f; // rows of triangles
            case 8 -> wrap(y + Math.abs(wrap(x, 2f) - 1f) * 1.2f, 2.4f) < 0.8f;
            case 9 -> star(x, y);
            case 10 -> cross(x, y, 0f) || cross(x, y, 1.5f);
            case 11 -> blot(x, y);
            case 12 -> wrap(x + y * 0.35f, 1.3f) < 0.22f && wrap(y + (float) Math.floor((x + y * 0.35f) / 1.3f) * 1.7f, 3.1f) < 1.7f;
            default -> false;
        };
    }

    private static float wrap(float v, float by) {
        return v - (float) Math.floor(v / by) * by;
    }

    private static boolean dot(float x, float y, float step, float r) {
        float dx = wrap(x, step) - step / 2f, dy = wrap(y, step) - step / 2f;
        return dx * dx + dy * dy < r * r;
    }

    /** Overlapping wave crests: rings of a fan in every scale. */
    private static boolean waves(float x, float y) {
        float w = 2f, h = 0.5f;
        int row = (int) Math.floor(y / h);
        for (int k = 0; k <= 2; k++) { // the lowest row that covers this point lies on top
            int r = row + 2 - k;
            float cx = wrap(x + (r & 1) * w / 2f, w) - w / 2f, cy = (r + 1) * h - y;
            float d = (float) Math.sqrt(cx * cx + cy * cy);
            if (cy >= 0f && d <= 1f) {
                return d > 0.86f || d > 0.5f && d < 0.66f || d < 0.24f;
            }
        }
        return false;
    }

    private static boolean star(float x, float y) {
        float w = 3f, a = wrap(x, w) - w / 2f, b = wrap(y, w) - w / 2f;
        float d = (float) Math.sqrt(a * a + b * b);
        double turn = Math.atan2(b, a) / (Math.PI / 3);
        double off = Math.abs(turn - Math.rint(turn));
        return d < 1.45f && off * d < 0.1f || Math.abs(d - 0.9f) < 0.09f && off > 0.2 || Math.abs(d - 1.45f) < 0.07f;
    }

    private static boolean cross(float x, float y, float o) {
        float a = Math.abs(wrap(x + o, 3f) - 1.5f), b = Math.abs(wrap(y + o, 3f) - 1.5f);
        return a < 0.6f && b < 0.2f || b < 0.6f && a < 0.2f;
    }

    /** Soft patches of a second colour. */
    private static boolean blot(float x, float y) {
        double v = Math.sin(x * 1.9 + Math.sin(y * 1.3) * 1.4) + Math.sin(y * 1.7 + Math.cos(x * 1.1) * 1.6) + 0.5 * Math.sin((x + y) * 3.1);
        return v > 0.55;
    }
}
