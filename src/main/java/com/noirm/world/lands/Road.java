package com.noirm.world.lands;

/**
 * A road: a line of points (a few dozen blocks apart, gently winding) from one place to another,
 * {@code width} blocks wide. {@code from} and {@code to} are the places it links.
 */
public class Road {
    public final int[] xs, zs;
    public final int width;
    public final Settlement from, to;
    public final int minX, minZ, maxX, maxZ;

    public Road(int[] xs, int[] zs, int width, Settlement from, Settlement to) {
        this.xs = xs;
        this.zs = zs;
        this.width = width;
        this.from = from;
        this.to = to;
        int a = Integer.MAX_VALUE, b = Integer.MAX_VALUE, c = Integer.MIN_VALUE, d = Integer.MIN_VALUE;
        for (int i = 0; i < xs.length; i++) {
            a = Math.min(a, xs[i]);
            b = Math.min(b, zs[i]);
            c = Math.max(c, xs[i]);
            d = Math.max(d, zs[i]);
        }
        minX = a;
        minZ = b;
        maxX = c;
        maxZ = d;
    }

    /** Whether the road's box, grown by {@code margin}, touches the box from (x0, z0) to (x1, z1). */
    public boolean touches(int x0, int z0, int x1, int z1, int margin) {
        return maxX + margin >= x0 && minX - margin <= x1 && maxZ + margin >= z0 && minZ - margin <= z1;
    }

    /** Distance from (x, z) to the road's middle line. */
    public double distance(double x, double z) {
        double best = Double.MAX_VALUE;
        for (int i = 0; i + 1 < xs.length; i++) {
            best = Math.min(best, segment(x, z, xs[i], zs[i], xs[i + 1], zs[i + 1]));
        }
        return Math.sqrt(best);
    }

    /** The pieces of the road that come within {@code reach} of a box: the number each starts at. */
    int[] pieces(int x0, int z0, int x1, int z1, double reach) {
        int[] out = new int[8];
        int n = 0;
        for (int i = 0; i + 1 < xs.length; i++) {
            if (Math.max(xs[i], xs[i + 1]) + reach >= x0 && Math.min(xs[i], xs[i + 1]) - reach <= x1
                    && Math.max(zs[i], zs[i + 1]) + reach >= z0 && Math.min(zs[i], zs[i + 1]) - reach <= z1) {
                if (n == out.length) {
                    out = java.util.Arrays.copyOf(out, n * 2);
                }
                out[n++] = i;
            }
        }
        return java.util.Arrays.copyOf(out, n);
    }

    /** Distance from (x, z) to the middle line of some {@link #pieces}. */
    double distance(double x, double z, int[] pieces) {
        double best = Double.MAX_VALUE;
        for (int i : pieces) {
            best = Math.min(best, segment(x, z, xs[i], zs[i], xs[i + 1], zs[i + 1]));
        }
        return Math.sqrt(best);
    }

    /** The point on the road nearest (x, z): {x, z, index of the segment, fraction along it}. */
    public double[] nearest(double x, double z) {
        double best = Double.MAX_VALUE;
        double[] out = new double[4];
        for (int i = 0; i + 1 < xs.length; i++) {
            double ax = xs[i], az = zs[i], bx = xs[i + 1], bz = zs[i + 1];
            double dx = bx - ax, dz = bz - az;
            double len = dx * dx + dz * dz;
            double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (z - az) * dz) / len));
            double px = ax + t * dx, pz = az + t * dz;
            double d = (x - px) * (x - px) + (z - pz) * (z - pz);
            if (d < best) {
                best = d;
                out[0] = px;
                out[1] = pz;
                out[2] = i;
                out[3] = t;
            }
        }
        return out;
    }

    /** Squared distance from (x, z) to the segment (ax, az)-(bx, bz). */
    static double segment(double x, double z, double ax, double az, double bx, double bz) {
        double dx = bx - ax, dz = bz - az;
        double len = dx * dx + dz * dz;
        double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (z - az) * dz) / len));
        double px = ax + t * dx - x, pz = az + t * dz - z;
        return px * px + pz * pz;
    }

    public double length() {
        double sum = 0;
        for (int i = 0; i + 1 < xs.length; i++) {
            sum += Math.hypot(xs[i + 1] - xs[i], zs[i + 1] - zs[i]);
        }
        return sum;
    }
}
