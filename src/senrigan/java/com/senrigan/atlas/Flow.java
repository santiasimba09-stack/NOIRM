package com.senrigan.atlas;

import java.util.Arrays;

/**
 * Rain on a grid of heights: which neighbour each cell's water runs to ({@link #route}), how much comes through each cell
 * ({@link #gather}), and what it wears away ({@link #cut}, {@link #slump}).
 */
final class Flow {
    private static final int LEVELS = 1 << 14;
    private static final double PER = 24; // buckets a block
    final int n;
    /** Where each cell's water goes (itself at the sea), the cells from the sea upwards, and the water through each. */
    final int[] to, order;
    final float[] sum, far;
    int count;
    private final int[] next, head = new int[LEVELS];
    private final byte[] seen;

    Flow(int n) {
        this.n = n;
        to = new int[n * n];
        order = new int[n * n];
        sum = new float[n * n];
        far = new float[n * n];
        next = new int[n * n];
        seen = new byte[n * n];
    }

    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1}, DZ = {0, 0, 1, -1, 1, -1, 1, -1};

    /**
     * Floods the land from the sea up, lowest first, so every cell finds a way down and hollows fill to their lip.
     * Hollows are filled in {@code h} (a hair higher at each step, so water still runs).
     */
    void route(float[] h, double sea) {
        Arrays.fill(head, -1);
        Arrays.fill(seen, (byte) 0);
        count = 0;
        int cur = LEVELS;
        for (int k = 0; k < h.length; k++) {
            int x = k % n, z = k / n;
            if (x == 0 || z == 0 || x == n - 1 || z == n - 1) {
                seen[k] = 1;
                to[k] = k;
                far[k] = 1;
                push(k, 0);
            } else if (h[k] <= sea) {
                // only the sea's rim needs to flood
                boolean rim = false;
                for (int d = 0; d < 8; d++) {
                    rim |= h[k + DX[d] + DZ[d] * n] > sea;
                }
                seen[k] = 1;
                to[k] = k;
                far[k] = 1;
                if (rim) {
                    push(k, 0);
                }
            }
        }
        cur = 0;
        while (cur < LEVELS) {
            int k = head[cur];
            if (k < 0) {
                cur++;
                continue;
            }
            head[cur] = next[k];
            order[count++] = k;
            int x = k % n, z = k / n;
            for (int d = 0; d < 8; d++) {
                int i = x + DX[d], j = z + DZ[d];
                if (i < 0 || j < 0 || i >= n || j >= n) {
                    continue;
                }
                int q = j * n + i;
                if (seen[q] != 0) {
                    continue;
                }
                seen[q] = 1;
                if (h[q] <= h[k] + .02f) {
                    h[q] = Math.max(h[q], h[k] + .02f);
                }
                to[q] = k;
                far[q] = d < 4 ? 1 : 1.4142f;
                push(q, Math.max(cur, (int) ((h[q] - sea) * PER)));
            }
        }
        // The steepest way down instead of the first one found, wherever there is one. (Each cell looks at heights only, so many can look at once.)
        int[] level = new int[h.length];
        java.util.stream.IntStream.range(0, n).parallel().forEach(j -> {
            for (int k = j * n; k < (j + 1) * n; k++) {
                level[k] = rank(h[k], sea);
            }
        });
        int part = 1 << 14;
        java.util.stream.IntStream.range(0, (count + part - 1) / part).parallel().forEach(p -> {
            for (int c = p * part, end = Math.min(count, c + part); c < end; c++) {
                steepest(h, level, order[c]);
            }
        });
    }

    private void steepest(float[] h, int[] level, int k) {
        if (to[k] == k) {
            return;
        }
        int x = k % n, z = k / n, best = to[k], mine = level[k];
        float high = h[k], len = far[k], steep = (high - h[best]) / len;
        for (int d = 0; d < 8; d++) {
            int i = x + DX[d], j = z + DZ[d];
            if (i < 0 || j < 0 || i >= n || j >= n) {
                continue;
            }
            int q = j * n + i;
            float l = d < 4 ? 1 : 1.4142f, s = (high - h[q]) / l;
            if (s > steep + 1e-4f && level[q] < mine) {
                steep = s;
                best = q;
                len = l;
            }
        }
        to[k] = best;
        far[k] = len;
    }

    private static int rank(float h, double sea) {
        return h <= sea ? 0 : (int) ((h - sea) * PER);
    }

    private void push(int k, int level) {
        level = Math.max(0, Math.min(LEVELS - 1, level));
        next[k] = head[level];
        head[level] = k;
    }

    void gather(float[] rain) {
        System.arraycopy(rain, 0, sum, 0, sum.length);
        for (int c = count - 1; c >= 0; c--) {
            int k = order[c];
            if (to[k] != k) {
                sum[to[k]] += sum[k];
            }
        }
    }

    /** Water wears the ground down toward the cell it runs to, the more the more of it there is. */
    void cut(float[] h, float strength, double sea) {
        for (int c = 0; c < count; c++) {
            int k = order[c], t = to[k];
            if (t == k || h[k] <= sea) {
                continue;
            }
            float f = strength * (float) Math.sqrt(sum[k]) / far[k];
            float down = Math.max(h[t], (float) sea);
            h[k] = Math.max((h[k] + f * down) / (1 + f), down + .01f);
        }
    }

    /** The same, with a strength for each cell. */
    void cut(float[] h, float[] strength, double sea) {
        for (int c = 0; c < count; c++) {
            int k = order[c], t = to[k];
            if (t == k || h[k] <= sea) {
                continue;
            }
            float f = strength[k] * (float) Math.sqrt(sum[k]) / far[k];
            float down = Math.max(h[t], (float) sea);
            h[k] = Math.max((h[k] + f * down) / (1 + f), down + .01f);
        }
    }

    /** Slopes steeper than {@code most} (blocks a cell) slide. */
    void slump(float[] h, float most, double sea) {
        for (int c = 0; c < count; c++) {
            int k = order[c], t = to[k];
            if (t != k && h[k] - h[t] > most * far[k]) {
                h[k] = Math.max(h[t], (float) sea) + most * far[k];
            }
        }
    }
}
