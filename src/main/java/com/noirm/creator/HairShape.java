package com.noirm.creator;

import com.noirm.creator.HairStyles.Cover;
import com.noirm.creator.HairStyles.Line;
import com.noirm.creator.HairStyles.Lock;

import java.util.List;

/**
 * Turns a hairstyle into something to draw: every lock becomes a tapered three-sided shape (left edge, ridge, right edge) along its
 * smoothed middle line, with a slightly bigger copy of itself around it that is drawn from behind in ink, the outline. The same
 * sums as {@code tools/skingen/hair_kit.py}, so what the generator draws is what the game shows.
 *
 * <p>All the choices that change the shape are worked in here, once: volume, length, what is worn on the head, and how far
 * away it will be seen from. No client code, so the game tests can build every style.
 */
public final class HairShape {
    /** Half the size of the rounded cap the hair lies on, and how far the ink stands out, in model pixels. */
    public static final float CAP = 4.70f;
    static final float OUTLINE = 0.11f;
    /** Numbers per point: x y z in blocks, how freely it moves, the point it moves around, how far along its lock it is. */
    public static final int POINT = 8;
    /** Paint cells of one plain tone (hair_kit.py): the outline's ink. */
    private static final int INK_CELL = 5;

    /**
     * The shape: points, and faces of four points each.
     *
     * @param faces   4 point numbers per face
     * @param uv      4 × (u, v) per face, 0..1 on the hair atlas
     * @param normals one per face
     * @param moves   whether any point moves freely enough to be worth it
     */
    public record Mesh(float[] points, int[] faces, float[] uv, float[] normals, boolean moves) {
        public int count() {
            return faces.length / 4;
        }

        /** The same hair combed to the other side. */
        public Mesh mirrored() {
            float[] p = points.clone();
            for (int i = 0; i < p.length; i += POINT) {
                p[i] = -p[i];
                p[i + 4] = -p[i + 4];
            }
            int[] f = new int[faces.length];
            float[] t = new float[uv.length];
            for (int i = 0; i < f.length; i += 4) { // the corners the other way round, or every face would look inward
                for (int v = 0; v < 4; v++) {
                    f[i + v] = faces[i + 3 - v];
                    t[(i + v) * 2] = uv[(i + 3 - v) * 2];
                    t[(i + v) * 2 + 1] = uv[(i + 3 - v) * 2 + 1];
                }
            }
            float[] n = normals.clone();
            for (int i = 0; i < n.length; i += 3) {
                n[i] = -n[i];
            }
            return new Mesh(p, f, t, n, moves);
        }
    }

    public static final Mesh EMPTY = new Mesh(new float[0], new int[0], new float[0], new float[0], false);

    /** How closely it is seen. */
    public enum Detail {
        /** Everything, with the outline. */
        NEAR,
        /** No outline and no thin side locks, half the pieces. */
        MID,
        /** The big shapes only. */
        FAR,
        /** Somebody across a field (from about 40 blocks): the scalp and the few locks that make the outline. */
        TINY
    }

    private float[] points = new float[4096];
    private int pointCount;
    private int[] faces = new int[4096];
    private float[] uv = new float[8192];
    private float[] normals = new float[4096];
    private int faceCount;
    private boolean moves;
    private final Cover cover;
    private final Detail detail;
    private final float volume;
    private final float length;

    private HairShape(Cover cover, Detail detail, float volume, float length) {
        this.cover = cover;
        this.detail = detail;
        this.volume = volume;
        this.length = length;
    }

    /**
     * Builds a hairstyle.
     *
     * @param dyed which locks are painted in the second colour (the atlas' lower half), or null for a plain atlas
     */
    public static Mesh build(List<Lock> locks, Line cap, float volume, float length, Cover cover, Detail detail, java.util.BitSet dyed) {
        if (cover == Cover.ALL && detail != Detail.NEAR) {
            return EMPTY; // what shows out of a hood is only worth it up close
        }
        HairShape shape = new HairShape(cover, detail, volume, length);
        if (cap != null && cover != Cover.ALL && cover != Cover.CROWN) {
            shape.cap(cap, dyed != null);
        }
        float least = detail == Detail.TINY ? shape.biggest(locks) : 0f;
        for (int i = 0; i < locks.size(); i++) {
            Lock lock = locks.get(i);
            if (least > 0f && size(lock) < least) {
                continue;
            }
            if (detail != Detail.NEAR && lock.shard() || cover == Cover.ALL && !lock.front()) {
                continue;
            }
            if (cover == Cover.CROWN && lock.lowest() < BRIM) {
                continue; // all of it is inside the hat
            }
            shape.lock(lock, dyed != null, dyed != null && dyed.get(i));
        }
        return shape.done();
    }

    private Mesh done() {
        return new Mesh(java.util.Arrays.copyOf(points, pointCount * POINT), java.util.Arrays.copyOf(faces, faceCount * 4),
                java.util.Arrays.copyOf(uv, faceCount * 8), java.util.Arrays.copyOf(normals, faceCount * 3), moves);
    }

    /** The most locks somebody far away keeps. */
    private static final int TINY_LOCKS = 14;

    /** About how much of the outline a lock makes. */
    private static float size(Lock lock) {
        float[] p = lock.pts();
        float length = 0f;
        for (int i = 3; i + 2 < p.length; i += 3) {
            length += len(p[i] - p[i - 3], p[i + 1] - p[i - 2], p[i + 2] - p[i - 1]);
        }
        return length * (0.5f + lock.width()) * (lock.shard() ? 0f : 1f);
    }

    /** The size a lock needs to be one of the {@link #TINY_LOCKS} biggest. */
    private float biggest(List<Lock> locks) {
        return locks.stream().map(HairShape::size).sorted(java.util.Comparator.reverseOrder()).skip(TINY_LOCKS - 1).findFirst().orElse(0f);
    }

    // ------------------------------------------------------------ the scalp

    private void cap(Line cap, boolean twoColours) {
        int rows = detail == Detail.NEAR ? 6 : detail == Detail.TINY ? 2 : 3;
        int step = detail == Detail.TINY ? 3 : detail == Detail.FAR ? 2 : 1;
        int columns = 24 / step;
        float[] cell = HairStyles.cells()[cap.tone()];
        int first = pointCount;
        float[] p = new float[3];
        for (int i = 0; i < columns; i++) {
            float azimuth = i * step * 15f;
            float low = cap.line()[i * step];
            for (int k = 0; k <= rows; k++) {
                onCap(azimuth, 90f - (90f - low) * k / rows, cap.lift() + (volume - 1f) * 0.6f, p);
                point(p[0], p[1], p[2], 0f, 0f, 0f, 0f, 0f);
            }
        }
        for (int i = 0; i < columns; i++) {
            int a = first + i * (rows + 1);
            int b = first + (i + 1) % columns * (rows + 1);
            for (int k = 0; k < rows; k++) {
                face(a + k, b + k, b + k + 1, a + k + 1, 0f, -4f, 0f, false);
                plain(cell, twoColours);
            }
        }
    }

    /** A point of the rounded cap by angles (0 the face, 90 their left; 90 up is the top), h above it. */
    public static void onCap(float azimuth, float elevation, float h, float[] out) {
        double a = Math.toRadians(azimuth);
        double e = Math.toRadians(elevation);
        double x = Math.sin(a) * Math.cos(e);
        double y = -Math.sin(e);
        double z = -Math.cos(a) * Math.cos(e);
        double r = capRadius(x, y, z) + h;
        out[0] = (float) (x * r);
        out[1] = (float) (y * r - 4);
        out[2] = (float) (z * r);
    }

    private static double capRadius(double x, double y, double z) {
        return CAP / Math.pow(pow8(x) + pow8(y) + pow8(z), 0.125);
    }

    private static double pow8(double v) {
        double s = v * v;
        s *= s;
        return s * s;
    }

    // ------------------------------------------------------------ a lock

    private void lock(Lock lock, boolean twoColours, boolean second) {
        int n = switch (detail) {
            case NEAR -> lock.segments();
            case MID -> Math.max(2, Math.round(lock.segments() * 0.5f));
            case FAR -> Math.max(2, Math.round(lock.segments() * 0.3f));
            case TINY -> 2;
        };
        float[][] line = spline(shaped(lock), n);
        float[] along = new float[n + 1];
        for (int i = 1; i <= n; i++) {
            along[i] = along[i - 1] + dist(line[i - 1], line[i]);
        }
        float total = Math.max(along[n], 1e-4f);
        float thick = (0.4f + 0.6f * volume) * (detail == Detail.TINY ? 1.2f : 1f); // wild hair is fuller too, but not as much as it is bigger
        float swing = lock.swing();
        moves |= swing > 0f;
        boolean inked = detail == Detail.NEAR;
        int first = pointCount;
        float[] facing = null;
        float[] d = new float[3];
        float[] o = new float[3];
        float[][] corner = new float[3][3];
        for (int i = 0; i <= n; i++) {
            float[] c = line[i];
            float[] before = line[Math.max(i - 1, 0)];
            float[] after = line[Math.min(i + 1, n)];
            for (int k = 0; k < 3; k++) {
                d[k] = after[k] - before[k];
            }
            unit(d);
            // which way it faces here: away from the head (level with it below the ears), or as the style says
            if (lock.up() != null) {
                System.arraycopy(lock.up(), 0, o, 0, 3);
            } else if (lock.centre() != null) {
                for (int k = 0; k < 3; k++) {
                    o[k] = c[k] - lock.centre()[k];
                }
            } else {
                o[0] = c[0];
                o[1] = c[1] < -2f ? c[1] + 4f : 0f;
                o[2] = c[2];
            }
            unit(o);
            across(o, d);
            float size = len(o[0], o[1], o[2]);
            if (size < 0.45f && facing != null) {
                System.arraycopy(facing, 0, o, 0, 3);
                across(o, d);
            } else if (size < 0.2f) {
                o[0] = 0f;
                o[1] = -1f;
                o[2] = 0.3f;
                across(o, d);
            }
            unit(o);
            if (facing != null) {
                float dot = facing[0] * d[0] + facing[1] * d[1] + facing[2] * d[2];
                for (int k = 0; k < 3; k++) {
                    o[k] = o[k] * 0.6f + (facing[k] - d[k] * dot) * 0.4f;
                }
                unit(o);
                across(o, d);
                unit(o);
            } else {
                facing = new float[3];
            }
            System.arraycopy(o, 0, facing, 0, 3);
            float sx = d[1] * o[2] - d[2] * o[1];
            float sy = d[2] * o[0] - d[0] * o[2];
            float sz = d[0] * o[1] - d[1] * o[0];
            float size1 = profile((float) i / n, lock.bulge(), lock.base(), lock.tip());
            if (i == n) {
                size1 = Math.max(size1, 0.02f);
            }
            float w = lock.width() * thick * size1 / 2f;
            float t = lock.ridge() * thick * (size1 * 0.8f + (i < n ? 0.2f : 0f));
            set(corner[0], c[0] - sx * w, c[1] - sy * w, c[2] - sz * w);
            set(corner[1], c[0] + o[0] * t, c[1] + o[1] * t, c[2] + o[2] * t);
            set(corner[2], c[0] + sx * w, c[1] + sy * w, c[2] + sz * w);
            float f = along[i] / total;
            float free = swing * f * (0.35f + 0.65f * f);
            for (int ink = 0; ink < (inked ? 2 : 1); ink++) {
                for (float[] q : corner) {
                    float x = q[0];
                    float y = q[1];
                    float z = q[2];
                    if (ink == 1) {
                        float ex = x - c[0];
                        float ey = y - c[1];
                        float ez = z - c[2];
                        float el = Math.max(1e-6f, len(ex, ey, ez));
                        float past = i == n ? OUTLINE * 1.5f : 0f;
                        x += ex / el * OUTLINE + d[0] * past;
                        y += ey / el * OUTLINE + d[1] * past;
                        z += ez / el * OUTLINE + d[2] * past;
                    }
                    pressed(x, y, z, free, lock.pivot(), f, ink == 1);
                }
            }
        }
        float[] cell = HairStyles.cells()[lock.cell()];
        int row = inked ? 6 : 3;
        for (int i = 0; i < n; i++) {
            int a = first + i * row;
            // the middle of the piece itself (its middle line runs along its flat underside, which would have no outside)
            float mx = 0f;
            float my = 0f;
            float mz = 0f;
            for (int j = 0; j < 3; j++) {
                mx += (points[(a + j) * POINT] + points[(a + row + j) * POINT]) * 16f / 6f;
                my += (points[(a + j) * POINT + 1] + points[(a + row + j) * POINT + 1]) * 16f / 6f;
                mz += (points[(a + j) * POINT + 2] + points[(a + row + j) * POINT + 2]) * 16f / 6f;
            }
            for (int j = 0; j < 3; j++) {
                if (detail == Detail.TINY && j == 2) {
                    continue; // the flat underside lies on the head
                }
                int k = (j + 1) % 3;
                if (face(a + j, a + k, a + row + k, a + row + j, mx, my, mz, false)) {
                    painted(cell, j, along[i] / total, along[i + 1] / total, twoColours, second);
                }
                if (inked && face(a + 3 + j, a + 3 + k, a + row + 3 + k, a + row + 3 + j, mx, my, mz, true)) {
                    plain(HairStyles.cells()[INK_CELL], twoColours);
                }
            }
        }
    }

    /** How wide a lock is at t (0 root to 1 tip) against its widest. */
    static float profile(float t, float bulge, float base, float tip) {
        if (t < bulge) {
            return base + (1 - base) * (float) Math.sin(t / bulge * Math.PI / 2);
        }
        return (float) Math.pow(Math.max(0, Math.cos((t - bulge) / (1 - bulge) * Math.PI / 2)), 1.05) * (1 - tip) + tip;
    }

    /** The lock's middle line with the look's volume and length worked in. */
    private float[] shaped(Lock lock) {
        float[] p = lock.pts();
        if (volume == 1f && length == 1f) {
            return p;
        }
        p = p.clone();
        for (int i = 0; i < p.length; i += 3) {
            if (length != 1f && p[i + 1] > 0f) {
                p[i + 1] *= length; // what hangs below the chin gets longer or shorter
            }
            float y = Math.min(p[i + 1], 0f) + 4f;
            float r = len(p[i], y, p[i + 2]);
            if (volume != 1f && r > 1e-3f) {
                float over = r - (float) capRadius(p[i] / r, y / r, p[i + 2] / r);
                float k = over > 0f ? 1f + (over * (volume - 1f) + Math.max(0f, volume - 1f) * 0.8f) / r : 1f;
                p[i] *= k;
                p[i + 2] *= k;
                if (p[i + 1] < 0f) {
                    p[i + 1] = y * k - 4f;
                }
            }
        }
        return p;
    }

    /** A smooth line through the points, as n + 1 points (Catmull-Rom). */
    static float[][] spline(float[] p, int n) {
        int m = p.length / 3 - 1;
        float[][] out = new float[n + 1][3];
        for (int i = 0; i <= n; i++) {
            float t = (float) i / n * m;
            int k = Math.min((int) t, m - 1);
            float u = t - k;
            for (int c = 0; c < 3; c++) {
                float p1 = p[k * 3 + c];
                float p2 = p[(k + 1) * 3 + c];
                float p0 = k > 0 ? p[(k - 1) * 3 + c] : 2 * p1 - p2;
                float p3 = k + 2 <= m ? p[(k + 2) * 3 + c] : 2 * p2 - p1;
                out[i][c] = 0.5f * (2 * p1 + (-p0 + p2) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u * u + (-p0 + 3 * p1 - 3 * p2 + p3) * u * u * u);
            }
        }
        return out;
    }

    // ------------------------------------------------------------ what is worn over it

    /** The rows a forehead protector covers and how far out it sits; where a hat's brim is. */
    private static final float BAND_TOP = -7.9f;
    private static final float BAND_BOTTOM = -4.5f;
    private static final float BAND = 4.86f;
    private static final float BRIM = -5.0f;

    /** Adds a point after pressing it under what is worn on the head. */
    private void pressed(float x, float y, float z, float free, float[] pivot, float along, boolean ink) {
        float reach = Math.max(Math.abs(x), Math.abs(z));
        switch (cover) {
            case SQUASH -> { // a band: tight under it, free above and below
                float off = Math.max(0f, Math.max(BAND_TOP - y, y - BAND_BOTTOM));
                float most = BAND + (ink ? 0.04f : 0f) + off * off * 1.6f + off * 0.35f;
                if (off < 1.6f && reach > most) {
                    x *= most / reach;
                    z *= most / reach;
                }
            }
            case CROWN -> { // a hat: whatever is above its brim is inside it
                if (y < BRIM) {
                    float most = 3.7f;
                    if (reach > most) {
                        x *= most / reach;
                        z *= most / reach;
                    }
                    y = Math.max(y, -7.7f);
                } else if (y < BRIM + 1f && reach > 3.7f + (y - BRIM) * 3f) {
                    float most = 3.7f + (y - BRIM) * 3f;
                    x *= most / reach;
                    z *= most / reach;
                }
            }
            case ALL -> { // a hood: the fringe looks out of its opening
                x = Math.max(-3.9f, Math.min(3.9f, x));
                y = Math.max(y, -7.5f);
                z = Math.max(z, -4.95f);
            }
            default -> { }
        }
        point(x, y, z, free, pivot[0], pivot[1], pivot[2], along);
    }

    // ------------------------------------------------------------ writing it down

    private void point(float x, float y, float z, float free, float px, float py, float pz, float along) {
        if ((pointCount + 1) * POINT > points.length) {
            points = java.util.Arrays.copyOf(points, points.length * 2);
        }
        int i = pointCount++ * POINT;
        points[i] = x / 16f;
        points[i + 1] = y / 16f;
        points[i + 2] = z / 16f;
        points[i + 3] = free;
        points[i + 4] = px / 16f;
        points[i + 5] = py / 16f;
        points[i + 6] = pz / 16f;
        points[i + 7] = along;
    }

    /**
     * Adds a face, turned so its front looks away from (mx, my, mz); ink faces look the other way, so only the ones behind the
     * lock are drawn. False (and nothing added) if it has no size.
     */
    private boolean face(int a, int b, int c, int d, float mx, float my, float mz, boolean ink) {
        float[] p = points;
        int ia = a * POINT;
        int ib = b * POINT;
        int ic = c * POINT;
        int id = d * POINT;
        float ux = p[ic] - p[ia];
        float uy = p[ic + 1] - p[ia + 1];
        float uz = p[ic + 2] - p[ia + 2];
        float vx = p[id] - p[ib];
        float vy = p[id + 1] - p[ib + 1];
        float vz = p[id + 2] - p[ib + 2];
        float nx = uy * vz - uz * vy;
        float ny = uz * vx - ux * vz;
        float nz = ux * vy - uy * vx;
        float nl = len(nx, ny, nz);
        if (nl < 1e-9f) {
            return false;
        }
        float ox = (p[ia] + p[ib] + p[ic] + p[id]) / 4f - mx / 16f;
        float oy = (p[ia + 1] + p[ib + 1] + p[ic + 1] + p[id + 1]) / 4f - my / 16f;
        float oz = (p[ia + 2] + p[ib + 2] + p[ic + 2] + p[id + 2]) / 4f - mz / 16f;
        boolean out = nx * ox + ny * oy + nz * oz > 0;
        float side = out ? 1f : -1f;
        if ((faceCount + 1) * 8 > uv.length) {
            faces = java.util.Arrays.copyOf(faces, faces.length * 2);
            uv = java.util.Arrays.copyOf(uv, uv.length * 2);
            normals = java.util.Arrays.copyOf(normals, normals.length * 2);
        }
        int f = faceCount++;
        flipped = out == ink;
        faces[f * 4] = a;
        faces[f * 4 + 1] = flipped ? d : b;
        faces[f * 4 + 2] = c;
        faces[f * 4 + 3] = flipped ? b : d;
        // Minecraft lights people from above: every face looks up a little, or the front of the hair is grey. Ink is never lit.
        float lift = ink ? 0f : 0.25f;
        nx = ink ? 0f : nx / nl * side;
        ny = ink ? -1f : ny / nl * side - lift;
        nz = ink ? 0f : nz / nl * side;
        nl = Math.max(1e-6f, len(nx, ny, nz));
        normals[f * 3] = nx / nl;
        normals[f * 3 + 1] = ny / nl;
        normals[f * 3 + 2] = nz / nl;
        return true;
    }

    private boolean flipped;

    /** Paints the last face with one plain tone. */
    private void plain(float[] cell, boolean twoColours) {
        int[] size = HairStyles.atlasSize();
        float u = (cell[0] + cell[2] / 2f) / size[0];
        float v = (cell[1] + cell[3] / 2f) / size[1] * (twoColours ? 0.5f : 1f);
        int i = (faceCount - 1) * 8;
        for (int k = 0; k < 4; k++) {
            uv[i + k * 2] = u;
            uv[i + k * 2 + 1] = v;
        }
    }

    /** Paints the last face with side j of a lock (0 lit, 1 shadow, 2 underneath) from v0 to v1 along it. */
    private void painted(float[] cell, int j, float v0, float v1, boolean twoColours, boolean second) {
        int[] size = HairStyles.atlasSize();
        float w = cell[2];
        float left = switch (j) {
            case 0 -> 0.2f;
            case 1 -> 0.2f + 0.58f * (w - 0.4f);
            default -> w - 0.2f;
        };
        float right = switch (j) {
            case 0 -> 0.2f + 0.58f * (w - 0.4f);
            case 1 -> w - 0.2f;
            default -> 0.62f * w;
        };
        float half = twoColours ? 0.5f : 1f;
        float low = second ? 0.5f : 0f;
        float u0 = (cell[0] + left) / size[0];
        float u1 = (cell[0] + right) / size[0];
        float top = (cell[1] + 0.2f + v0 * (cell[3] - 0.4f)) / size[1] * half + low;
        float bottom = (cell[1] + 0.2f + v1 * (cell[3] - 0.4f)) / size[1] * half + low;
        int i = (faceCount - 1) * 8;
        // a: left top, b: right top, c: right bottom, d: left bottom (b and d change places in a turned face)
        uv[i] = u0;
        uv[i + 1] = top;
        uv[i + 2] = flipped ? u0 : u1;
        uv[i + 3] = flipped ? bottom : top;
        uv[i + 4] = u1;
        uv[i + 5] = bottom;
        uv[i + 6] = flipped ? u1 : u0;
        uv[i + 7] = flipped ? top : bottom;
    }

    // ------------------------------------------------------------ small sums

    private static void across(float[] v, float[] d) {
        float dot = v[0] * d[0] + v[1] * d[1] + v[2] * d[2];
        for (int k = 0; k < 3; k++) {
            v[k] -= d[k] * dot;
        }
    }

    private static void unit(float[] v) {
        float l = Math.max(1e-9f, len(v[0], v[1], v[2]));
        v[0] /= l;
        v[1] /= l;
        v[2] /= l;
    }

    private static void set(float[] v, float x, float y, float z) {
        v[0] = x;
        v[1] = y;
        v[2] = z;
    }

    private static float dist(float[] a, float[] b) {
        return len(a[0] - b[0], a[1] - b[1], a[2] - b[2]);
    }

    private static float len(float x, float y, float z) {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }
}
