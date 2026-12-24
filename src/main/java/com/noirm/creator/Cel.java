package com.noirm.creator;

import java.util.Arrays;

/**
 * A small canvas painted like a manga cel: flat shapes with hard edges, drawn {@link #FINE} times finer than its pixels and then
 * averaged down. Coordinates are model pixels, y down. The Java twin of {@code Pane} in {@code tools/skingen/look_kit.py}.
 */
public final class Cel {
    static final int FINE = 4;

    private final int width;
    private final int height;
    private final int wide;
    private final int high;
    private final float scale;
    private final int[] paint;
    /** The rows of the fine canvas painted since {@link #base}: only those need averaging. */
    private int top;
    private int bottom;
    private float[] cross = new float[64];
    private int[] turn = new int[64];

    /** @param perUnit pixels per model pixel */
    public Cel(int width, int height, int perUnit) {
        this.width = width;
        this.height = height;
        wide = width * FINE;
        high = height * FINE;
        scale = perUnit * FINE;
        paint = new int[wide * high];
    }

    /** Starts from a finished picture (ARGB, one per pixel). */
    public void base(int[] picture) {
        for (int y = 0; y < height; y++) {
            int row = y * FINE * wide;
            for (int x = 0; x < width; x++) {
                Arrays.fill(paint, row + x * FINE, row + (x + 1) * FINE, picture[y * width + x] & 0xFFFFFF);
            }
            for (int k = 1; k < FINE; k++) {
                System.arraycopy(paint, row, paint, row + k * wide, wide);
            }
        }
        top = high;
        bottom = 0;
    }

    /** The picture with everything painted, written over {@code picture} (only where something was painted). */
    public void finish(int[] picture) {
        int first = top / FINE;
        int last = Math.min(height, (bottom + FINE - 1) / FINE);
        int n = FINE * FINE;
        for (int y = first; y < last; y++) {
            for (int x = 0; x < width; x++) {
                int r = 0;
                int g = 0;
                int b = 0;
                for (int j = 0; j < FINE; j++) {
                    int at = (y * FINE + j) * wide + x * FINE;
                    for (int i = 0; i < FINE; i++) {
                        int c = paint[at + i];
                        r += c >> 16 & 255;
                        g += c >> 8 & 255;
                        b += c & 255;
                    }
                }
                picture[y * width + x] = 0xFF000000 | (r + n / 2) / n << 16 | (g + n / 2) / n << 8 | (b + n / 2) / n;
            }
        }
    }

    /** A place to paint in: which fine pixels a shape covers. */
    public boolean[] mask(float... points) {
        boolean[] out = new boolean[paint.length];
        scan(points, (from, to) -> Arrays.fill(out, from, to, true));
        return out;
    }

    /** A flat shape through (x, y) pairs. {@code clip} may be null. */
    public void shape(int rgb, boolean[] clip, float... points) {
        scan(points, (from, to) -> {
            top = Math.min(top, from / wide);
            bottom = Math.max(bottom, from / wide + 1);
            if (clip == null) {
                Arrays.fill(paint, from, to, rgb);
            } else {
                for (int i = from; i < to; i++) {
                    if (clip[i]) {
                        paint[i] = rgb;
                    }
                }
            }
        });
    }

    public void ellipse(int rgb, boolean[] clip, float x, float y, float rx, float ry) {
        float[] points = new float[48];
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12;
            points[i * 2] = x + rx * (float) Math.cos(a);
            points[i * 2 + 1] = y + ry * (float) Math.sin(a);
        }
        shape(rgb, clip, points);
    }

    /** A brush line through (x, y) pairs, smoothed: how wide it starts, is in the middle, and ends. */
    public void stroke(int rgb, boolean[] clip, float start, float middle, float end, float... points) {
        int m = points.length / 2 - 1;
        int n = 16;
        float[] flat = new float[(m + 1) * 3];
        for (int i = 0; i <= m; i++) {
            flat[i * 3] = points[i * 2];
            flat[i * 3 + 1] = points[i * 2 + 1];
        }
        float[][] line = HairShape.spline(flat, n);
        float[] outline = new float[(n + 1) * 4];
        for (int i = 0; i <= n; i++) {
            float[] before = line[Math.max(0, i - 1)];
            float[] after = line[Math.min(n, i + 1)];
            float dx = after[0] - before[0];
            float dy = after[1] - before[1];
            float l = Math.max(1e-6f, (float) Math.sqrt(dx * dx + dy * dy));
            float t = (float) i / n;
            float w = ((t < 0.5f ? start : end) + (middle - (t < 0.5f ? start : end)) * (float) Math.sin(t * Math.PI)) / 2f;
            outline[i * 2] = line[i][0] - dy / l * w;
            outline[i * 2 + 1] = line[i][1] + dx / l * w;
            int k = (n * 2 + 1 - i) * 2;
            outline[k] = line[i][0] + dy / l * w;
            outline[k + 1] = line[i][1] - dx / l * w;
        }
        shape(rgb, clip, outline);
    }

    // ------------------------------------------------------------

    private interface Span {
        void fill(int from, int to);
    }

    /** Runs over a shape row by row (non-zero winding, so a line that crosses itself has no holes). */
    private void scan(float[] p, Span span) {
        int n = p.length / 2;
        float least = Float.MAX_VALUE;
        float most = -Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            least = Math.min(least, p[i * 2 + 1]);
            most = Math.max(most, p[i * 2 + 1]);
        }
        int y0 = Math.max(0, (int) Math.floor(least * scale));
        int y1 = Math.min(high - 1, (int) Math.ceil(most * scale));
        for (int y = y0; y <= y1; y++) {
            float cy = y + 0.5f;
            int found = 0;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                float ay = p[i * 2 + 1] * scale;
                float by = p[j * 2 + 1] * scale;
                if (ay <= cy == by <= cy) {
                    continue;
                }
                float ax = p[i * 2] * scale;
                float bx = p[j * 2] * scale;
                if (found == cross.length) {
                    cross = Arrays.copyOf(cross, found * 2);
                    turn = Arrays.copyOf(turn, found * 2);
                }
                float x = ax + (cy - ay) / (by - ay) * (bx - ax);
                int k = found++;
                while (k > 0 && cross[k - 1] > x) {
                    cross[k] = cross[k - 1];
                    turn[k] = turn[k - 1];
                    k--;
                }
                cross[k] = x;
                turn[k] = by > ay ? 1 : -1;
            }
            int winding = 0;
            for (int k = 0; k + 1 < found; k++) {
                winding += turn[k];
                if (winding != 0) {
                    int from = Math.max(0, Math.round(cross[k]));
                    int to = Math.min(wide, Math.round(cross[k + 1]));
                    if (to > from) {
                        span.fill(y * wide + from, y * wide + to);
                    }
                }
            }
        }
    }
}
