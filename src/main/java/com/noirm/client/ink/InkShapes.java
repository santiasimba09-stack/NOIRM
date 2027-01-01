package com.noirm.client.ink;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Random;

/** The shapes at rest every drawn jutsu is made of (docs/WAVE_CHAKRA_LOOKS.md). Made once, on first use. */
public final class InkShapes {
    private static final float TAU = Mth.TWO_PI;

    /** Balls, round and smooth: a rough one for small things, a fine one for big lumpy ones. */
    public static final InkMesh BALL = ball(3), BIG_BALL = ball(5);
    /** A tube to lay along a spine (1 long, 1 round), closed at both ends. */
    public static final InkMesh TUBE = tube(96, 14);
    /** Fins standing on a tube's back, all along it. */
    public static final InkMesh FINS = fins(34);
    /** Clouds of soft lumps, of rough stones and of slivers, thrown out from the middle. */
    public static final InkMesh PUFFS = pieces(44, 2, 11, true), FEW_PUFFS = pieces(9, 2, 12, true), STONES = pieces(22, 0, 13, false), SLIVERS = slivers(34, 14);
    /** The same thrown up from the ground only. */
    public static final InkMesh SKIRT = skirt(40, 15);
    /** Crystals, slabs and stakes standing in the ground: a bunch, a ring, a line. */
    public static final InkMesh CRYSTALS = crystals(15, 0, 21), CRYSTAL_RING = crystals(20, 1, 22), CRYSTAL_LINE = crystals(18, 2, 23), ONE_CRYSTAL = crystal();
    public static final InkMesh SLABS = slabs(13, 0, 24), SLAB_RING = slabs(18, 1, 25), SLAB_LINE = slabs(9, 2, 26), ROCK = rock(27);
    /** A wave: x across -1..1, rolling on z. */
    public static final InkMesh WAVE = wave(56, 26);
    /** Strokes: a few and many. */
    public static final InkMesh LINES = lines(26, 31), MANY_LINES = lines(64, 32);
    /** Flames on the ground: over a disc, round a ring, over a strip x -1..1. */
    public static final InkMesh FLAMES = flames(46, 0, 41), FLAME_RING = flames(44, 1, 42), FLAME_ROW = flames(54, 2, 43), ONE_FLAME = flames(1, 3, 44);
    public static final InkMesh BOLT = bolt(56, 7);
    public static final InkMesh WHIRL = whirl(28, 26);
    /** A blade of wind: a thick crescent lying flat, its edge forward on z. */
    public static final InkMesh CRESCENT = crescent(30, 0.34f, 0.10f), DISC = disc(48), RING = ring(56, 0.13f, 0.16f), DOME = dome(9, 32);
    /** Four big blades round a hub (the Rasenshuriken). */
    public static final InkMesh STAR = star();
    /** Links along the spine, every second one standing across. */
    public static final InkMesh LINKS = links(22);
    public static final InkMesh SHEET = sheet(), CUBE = cube(), CONE = cone(20, 8), DROP = drop();

    private InkShapes() {}

    // ------------------------------------------------------------------ round things

    /** Has every shape made (any thread). */
    static void ready() {}

    static InkMesh ball(int fine) {
        InkMesh m = new InkMesh();
        sphere(m, fine, (p, n) -> {});
        return m;
    }

    private interface Bend {
        void bend(Vector3f place, Vector3f normal);
    }

    /** A cube blown up to a ball: even triangles everywhere. */
    private static void sphere(InkMesh m, int fine, Bend bend) {
        int cut = 1 << fine;
        cut = cut < 4 ? 2 : cut < 8 ? 3 : cut < 16 ? 5 : cut < 32 ? 8 : 15;
        Vector3f[] axes = {new Vector3f(1, 0, 0), new Vector3f(-1, 0, 0), new Vector3f(0, 1, 0), new Vector3f(0, -1, 0), new Vector3f(0, 0, 1), new Vector3f(0, 0, -1)};
        for (Vector3f w : axes) {
            Vector3f u = Math.abs(w.y) > 0.5f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
            Vector3f v = new Vector3f(w).cross(u);
            for (int i = 0; i < cut; i++) {
                for (int j = 0; j < cut; j++) {
                    Vector3f a = onBall(w, u, v, i, j, cut), b = onBall(w, u, v, i + 1, j, cut), c = onBall(w, u, v, i + 1, j + 1, cut), d = onBall(w, u, v, i, j + 1, cut);
                    round(m, bend, a, b, c);
                    round(m, bend, a, c, d);
                }
            }
        }
    }

    private static Vector3f onBall(Vector3f w, Vector3f u, Vector3f v, int i, int j, int cut) {
        float s = (float) Math.tan((i / (float) cut * 2 - 1) * Mth.PI / 4), t = (float) Math.tan((j / (float) cut * 2 - 1) * Mth.PI / 4);
        return new Vector3f(w).add(new Vector3f(u).mul(s)).add(new Vector3f(v).mul(t)).normalize();
    }

    private static void round(InkMesh m, Bend bend, Vector3f... corners) {
        for (Vector3f c : corners) {
            Vector3f p = new Vector3f(c), n = new Vector3f(c);
            bend.bend(p, n);
            m.corner(p.x, p.y, p.z, n.x, n.y, n.z, (float) Math.atan2(c.z, c.x) / TAU + 0.5f, c.y * 0.5f + 0.5f);
        }
    }

    static InkMesh tube(int long_, int sides) {
        InkMesh m = new InkMesh();
        for (int i = 0; i < long_; i++) {
            float a = i / (float) long_, b = (i + 1) / (float) long_;
            for (int s = 0; s < sides; s++) {
                float u = s / (float) sides, w = (s + 1) / (float) sides;
                around(m, u, a);
                around(m, w, a);
                around(m, w, b);
                around(m, u, a);
                around(m, w, b);
                around(m, u, b);
            }
        }
        for (int end = 0; end < 2; end++) {
            for (int s = 0; s < sides; s++) {
                float u = (s + (end == 0 ? 1 : 0)) / (float) sides, w = (s + (end == 0 ? 0 : 1)) / (float) sides;
                m.corner(0, 0, 0, 0, 0, end * 2 - 1, u, end);
                m.corner(Mth.cos(u * TAU), Mth.sin(u * TAU), 0, 0, 0, end * 2 - 1, u, end);
                m.corner(Mth.cos(w * TAU), Mth.sin(w * TAU), 0, 0, 0, end * 2 - 1, w, end);
            }
        }
        return m;
    }

    /** Chain links: rounded loops of square iron, for {@code InkPass.SPINE}; x and y are in thicknesses, how far along stands in v. */
    static InkMesh links(int n) {
        InkMesh m = new InkMesh();
        int round = 14;
        float half = 0.72f / n, rod = 0.3f;
        for (int i = 0; i < n; i++) {
            float mid = (i + 0.5f) / n;
            boolean across = i % 2 == 1;
            float[][] c = new float[round][];
            for (int k = 0; k < round; k++) {
                float a = k / (float) round * TAU, cos = Mth.cos(a), sin = Mth.sin(a);
                c[k] = new float[] {Math.signum(cos) * (float) Math.pow(Math.abs(cos), 0.7), Math.signum(sin) * (float) Math.pow(Math.abs(sin), 0.7)};
            }
            for (int k = 0; k < round; k++) {
                float[] a = c[k], b = c[(k + 1) % round];
                for (int f = 0; f < 4; f++) { // the four faces of the rod: outer, one side, inner, other side
                    float[] o = {1, 1, 1 - rod, 1 - rod}, h = {rod * 0.5f, -rod * 0.5f, -rod * 0.5f, rod * 0.5f};
                    int g = (f + 1) % 4;
                    float[][] q = {{a[0], a[1], o[f], h[f]}, {b[0], b[1], o[f], h[f]}, {b[0], b[1], o[g], h[g]}, {a[0], a[1], o[f], h[f]}, {b[0], b[1], o[g], h[g]}, {a[0], a[1], o[g], h[g]}};
                    for (float[] p : q) {
                        float x = p[0] * p[2], v = mid + p[1] * p[2] * half, y = p[3];
                        float nx = f == 0 ? p[0] : f == 2 ? -p[0] : 0, ny = f == 1 ? -1 : f == 3 ? 1 : 0;
                        if (across) {
                            m.corner(-y, x, 0, -ny, nx, 0, 0, v);
                        } else {
                            m.corner(x, y, 0, nx, ny, 0, 0, v);
                        }
                    }
                }
            }
        }
        return m;
    }

    static InkMesh fins(int n) {
        InkMesh m = new InkMesh();
        for (int i = 0; i < n; i++) {
            float v = (i + 0.7f) / n, d = 0.55f / n, high = 1.5f + (i % 3 == 0 ? 0.42f : i % 3 == 1 ? 0.12f : 0);
            for (int k = -1; k <= 1; k += 2) {
                m.corner(0.16f * k, 0.8f, 0, k, 0.2f, 0, 0, v + d * 1.2f);
                m.corner(0.16f * k, 0.8f, 0, k, 0.2f, 0, 0.2f, v - d);
                m.corner(0, high, 0, k, 0.4f, 0, 0.1f, Math.max(0, v - d * 2.6f));
            }
        }
        return m;
    }

    private static void around(InkMesh m, float u, float v) {
        float x = Mth.cos(u * TAU), y = Mth.sin(u * TAU);
        m.corner(x, y, 0, x, y, 0, u, v);
    }

    static InkMesh whirl(int high, int sides) {
        InkMesh m = new InkMesh();
        for (int i = 0; i < high; i++) {
            float a = i / (float) high, b = (i + 1) / (float) high;
            for (int s = 0; s < sides; s++) {
                float u = s / (float) sides, w = (s + 1) / (float) sides;
                float[][] c = {{u, a}, {w, b}, {w, a}, {u, a}, {u, b}, {w, b}};
                for (float[] k : c) {
                    float x = Mth.cos(k[0] * TAU), z = Mth.sin(k[0] * TAU);
                    m.corner(x, k[1], z, x, -0.25f, z, k[0], k[1]);
                }
            }
        }
        return m;
    }

    static InkMesh dome(int rows, int sides) {
        InkMesh m = new InkMesh();
        for (int i = 0; i < rows; i++) {
            float a = i / (float) rows * Mth.HALF_PI, b = (i + 1) / (float) rows * Mth.HALF_PI;
            for (int s = 0; s < sides; s++) {
                float u = s / (float) sides * TAU, w = (s + 1) / (float) sides * TAU;
                float[][] c = {{u, a}, {w, b}, {w, a}, {u, a}, {u, b}, {w, b}};
                for (float[] k : c) {
                    float x = Mth.cos(k[0]) * Mth.cos(k[1]), y = Mth.sin(k[1]), z = Mth.sin(k[0]) * Mth.cos(k[1]);
                    m.corner(x, y, z, x, y, z, k[0] / TAU, k[1] / Mth.HALF_PI);
                }
            }
        }
        return m;
    }

    /** A round sheet lying flat (y up): x and z -1..1, along 0 in the middle to 1 at the rim. */
    static InkMesh disc(int sides) {
        InkMesh m = new InkMesh();
        for (int s = 0; s < sides; s++) {
            float u = s / (float) sides * TAU, w = (s + 1) / (float) sides * TAU;
            m.corner(0, 0, 0, 0, 1, 0, 0.5f, 0.5f);
            m.corner(Mth.cos(w), 0, Mth.sin(w), 0, 1, 0, Mth.cos(w) / 2 + 0.5f, Mth.sin(w) / 2 + 0.5f);
            m.corner(Mth.cos(u), 0, Mth.sin(u), 0, 1, 0, Mth.cos(u) / 2 + 0.5f, Mth.sin(u) / 2 + 0.5f);
        }
        return m;
    }

    /** A low ridge in a circle: steep outside, long inside (a shock running over the ground). */
    static InkMesh ring(int sides, float high, float deep) {
        InkMesh m = new InkMesh();
        float[][] profile = {{1f, 0}, {1.01f, high * 0.55f}, {0.985f, high}, {1 - deep * 0.45f, high * 0.4f}, {1 - deep, 0}};
        for (int s = 0; s < sides; s++) {
            float u = s / (float) sides * TAU, w = (s + 1) / (float) sides * TAU;
            for (int i = 0; i + 1 < profile.length; i++) {
                float[] a = profile[i], b = profile[i + 1];
                float nr = b[1] - a[1], ny = a[0] - b[0], len = Mth.sqrt(nr * nr + ny * ny);
                nr /= len;
                ny /= len;
                float[][] c = {{u, a[0], a[1], i}, {w, b[0], b[1], i + 1}, {w, a[0], a[1], i}, {u, a[0], a[1], i}, {u, b[0], b[1], i + 1}, {w, b[0], b[1], i + 1}};
                for (float[] k : c) {
                    m.corner(Mth.cos(k[0]) * k[1], k[2], Mth.sin(k[0]) * k[1], Mth.cos(k[0]) * nr, ny, Mth.sin(k[0]) * nr, k[0] / TAU, k[3] / (profile.length - 1));
                }
            }
        }
        return m;
    }

    // ------------------------------------------------------------------ pieces

    private static Vector3f anywhere(Random r, float squash) {
        Vector3f p;
        do {
            p = new Vector3f(r.nextFloat() * 2 - 1, r.nextFloat() * 2 - 1, r.nextFloat() * 2 - 1);
        } while (p.lengthSquared() > 1 || p.lengthSquared() < 0.05f);
        p.y *= squash;
        return p;
    }

    static InkMesh pieces(int n, int kind, long seed, boolean soft) {
        Random r = new Random(seed);
        InkMesh m = new InkMesh();
        for (int i = 0; i < n; i++) {
            Vector3f p = anywhere(r, 1f);
            if (soft) {
                m.part(p.x, p.y, p.z, i / (float) n);
                sphere(m, 4, (a, b) -> {});
            } else {
                p.y = Math.abs(p.y) * 1.2f + 0.15f;
                m.add(rock(r.nextLong()), new Matrix4f().scale(0.7f + r.nextFloat() * 0.5f, 0.5f + r.nextFloat() * 0.5f, 0.7f + r.nextFloat() * 0.5f), new float[] {p.x, p.y, p.z, i / (float) n});
            }
        }
        return m;
    }

    static InkMesh skirt(int n, long seed) {
        Random r = new Random(seed);
        InkMesh m = new InkMesh();
        for (int i = 0; i < n; i++) {
            float a = (i + r.nextFloat() * 0.8f) / n * TAU, d = 0.72f + r.nextFloat() * 0.5f;
            m.part(Mth.cos(a) * d, 0.02f + r.nextFloat() * 0.16f, Mth.sin(a) * d, r.nextFloat());
            sphere(m, 4, (p, q) -> {});
        }
        return m;
    }

    static InkMesh slivers(int n, long seed) {
        Random r = new Random(seed);
        InkMesh m = new InkMesh();
        for (int i = 0; i < n; i++) {
            Vector3f p = anywhere(r, 1f);
            m.part(p.x, p.y, p.z, i / (float) n);
            Vector3f a = new Vector3f(0, 1.6f, 0), b = new Vector3f(0, -1.2f, 0), c = new Vector3f(0.42f, 0, 0.1f), d = new Vector3f(-0.35f, 0.1f, 0.25f), e = new Vector3f(0, -0.05f, -0.4f);
            Vector3f[] round = {c, d, e};
            m.inside = new Vector3f();
            for (int k = 0; k < 3; k++) {
                Vector3f f = round[k], g = round[(k + 1) % 3];
                m.flat(a, g, f, 0, 1, 1, 0.5f, 0, 0.5f);
                m.flat(b, f, g, 0, 0, 0, 0.5f, 1, 0.5f);
            }
        }
        return m;
    }

    /** One rough stone, about 1 round. */
    static InkMesh rock(long seed) {
        Random r = new Random(seed);
        InkMesh m = new InkMesh();
        m.inside = new Vector3f();
        // a cube with its corners cut and shoved about
        Vector3f[][] ring = new Vector3f[4][6];
        float[] high = {-0.95f, -0.45f, 0.4f, 0.95f}, wide = {0.5f, 0.95f, 0.9f, 0.45f};
        for (int i = 0; i < 4; i++) {
            for (int k = 0; k < 6; k++) {
                float a = (k + (i % 2) * 0.25f + (r.nextFloat() - 0.5f) * 0.45f) / 6f * TAU, d = wide[i] * (0.82f + r.nextFloat() * 0.3f);
                ring[i][k] = new Vector3f(Mth.cos(a) * d, high[i] + (r.nextFloat() - 0.5f) * 0.3f, Mth.sin(a) * d);
            }
        }
        for (int i = 0; i < 3; i++) {
            for (int k = 0; k < 6; k++) {
                int l = (k + 1) % 6;
                m.flat(ring[i][k], ring[i + 1][k], ring[i + 1][l], 0, 0, 0, 1, 1, 1);
                m.flat(ring[i][k], ring[i + 1][l], ring[i][l], 0, 0, 1, 1, 1, 0);
            }
        }
        for (int k = 1; k < 5; k++) {
            m.flat(ring[3][0], ring[3][k + 1], ring[3][k], 0, 1, 1, 1, 1, 0);
            m.flat(ring[0][0], ring[0][k], ring[0][k + 1], 0, 1, 1, 0, 1, 1);
        }
        return m;
    }

    // ------------------------------------------------------------------ things that stand in the ground

    /** One six-sided crystal, 1 high, its foot at 0. */
    static InkMesh crystal() {
        InkMesh m = new InkMesh();
        crystal(m, 0.2f, 1f, 0.72f, new Matrix4f(), new Random(5));
        return m;
    }

    private static void crystal(InkMesh m, float wide, float high, float shoulder, Matrix4f place, Random r) {
        int sides = 6;
        Vector3f[] low = new Vector3f[sides], mid = new Vector3f[sides];
        Vector3f tip = place.transformPosition(new Vector3f((r.nextFloat() - 0.5f) * wide * 0.7f, high, (r.nextFloat() - 0.5f) * wide * 0.7f));
        float twist = r.nextFloat();
        m.inside = place.transformPosition(new Vector3f(0, high * 0.4f, 0));
        for (int k = 0; k < sides; k++) {
            float a = (k + twist) / sides * TAU, d = wide * (0.8f + 0.4f * r.nextFloat());
            low[k] = place.transformPosition(new Vector3f(Mth.cos(a) * d * 0.8f, -0.12f, Mth.sin(a) * d * 0.8f));
            mid[k] = place.transformPosition(new Vector3f(Mth.cos(a) * d, high * (shoulder + (r.nextFloat() - 0.5f) * 0.16f), Mth.sin(a) * d));
        }
        for (int k = 0; k < sides; k++) {
            int l = (k + 1) % sides;
            m.flat(low[k], mid[k], mid[l], k + 0.001f, 0, k + 0.001f, shoulder, k + 0.999f, shoulder);
            m.flat(low[k], mid[l], low[l], k + 0.001f, 0, k + 0.999f, shoulder, k + 0.999f, 0);
            m.flat(mid[k], tip, mid[l], k + 0.001f, shoulder, k + 0.5f, 1, k + 0.999f, shoulder);
        }
    }

    /** Where the {@code i}th of {@code n} stands: a bunch with the tallest in the middle, a ring, or a line on z. */
    private static float[] stand(int i, int n, int how, Random r) {
        if (how == 0) {
            float d = Mth.sqrt(i / (float) n), a = i * 2.39996f + r.nextFloat() * 0.5f;
            return new float[] {Mth.cos(a) * d, Mth.sin(a) * d, i / (float) n, 1.15f - d * 0.75f, a, 0.18f + d * 0.55f};
        }
        if (how == 1) {
            float a = (i + r.nextFloat() * 0.6f) / n * TAU;
            return new float[] {Mth.cos(a), Mth.sin(a), r.nextFloat(), 0.6f + r.nextFloat() * 0.5f, a, 0.3f + r.nextFloat() * 0.35f};
        }
        float z = i / (float) (n - 1);
        return new float[] {(r.nextFloat() - 0.5f) * 0.9f * (0.4f + z), z, z, 0.45f + 0.55f * z + (r.nextFloat() - 0.5f) * 0.3f, r.nextFloat() * TAU, r.nextFloat() * 0.45f};
    }

    static InkMesh crystals(int n, int how, long seed) {
        Random r = new Random(seed);
        InkMesh m = new InkMesh();
        for (int i = 0; i < n; i++) {
            float[] s = stand(i, n, how, r);
            m.part(s[0], 0, s[1], s[2]);
            Matrix4f lean = new Matrix4f().rotateY(-s[4]).rotateZ(-s[5]);
            crystal(m, 0.11f + 0.1f * s[3], s[3], 0.55f + r.nextFloat() * 0.25f, lean, r);
        }
        return m;
    }

    /** Rough slabs of ground pushed up. */
    static InkMesh slabs(int n, int how, long seed) {
        Random r = new Random(seed);
        InkMesh m = new InkMesh();
        for (int i = 0; i < n; i++) {
            float[] s = how == 2 ? new float[] {(i + 0.5f) / n * 2 - 1, (r.nextFloat() - 0.5f) * 0.12f, r.nextFloat() * 0.6f + Math.abs((i + 0.5f) / n * 2 - 1) * 0.4f, 0.82f + r.nextFloat() * 0.32f, 0, (r.nextFloat() - 0.5f) * 0.12f} : stand(i, n, how, r);
            m.part(s[0], 0, s[1], s[2]);
            Matrix4f lean = new Matrix4f().rotateY(-s[4]).rotateZ(-s[5]);
            float w = how == 2 ? 1.28f / n : 0.24f, d = how == 2 ? 0.16f : 0.13f, h = s[3];
            m.inside = lean.transformPosition(new Vector3f(0, h * 0.4f, 0));
            Vector3f[] low = new Vector3f[5], top = new Vector3f[5];
            float[][] foot = {{-1, -0.8f}, {-0.2f, -1.1f}, {1, -0.7f}, {0.9f, 0.9f}, {-0.9f, 1}};
            for (int k = 0; k < 5; k++) {
                float x = foot[k][0] * w * (0.9f + r.nextFloat() * 0.25f), z = foot[k][1] * d * (0.85f + r.nextFloat() * 0.4f);
                low[k] = lean.transformPosition(new Vector3f(x * 1.12f, -0.25f, z * 1.2f));
                top[k] = lean.transformPosition(new Vector3f(x * (how == 2 ? 0.96f : 0.7f), h * (0.86f + r.nextFloat() * 0.2f), z * 0.75f));
            }
            for (int k = 0; k < 5; k++) {
                int l = (k + 1) % 5;
                m.flat(low[k], top[k], top[l], 0, 0, 0, 1, 1, 1);
                m.flat(low[k], top[l], low[l], 0, 0, 1, 1, 1, 0);
            }
            for (int k = 1; k < 4; k++) {
                m.flat(top[0], top[k + 1], top[k], 0, 1, 1, 1, 1, 0.9f);
            }
        }
        return m;
    }

    // ------------------------------------------------------------------ waves, strokes, flames

    /** The section of a breaking wave: up its back, over the crest, down the hollow front. */
    private static float[] section(float s) {
        float[][] p = {{-1.15f, 0}, {-0.62f, 0.34f}, {-0.2f, 0.72f}, {0.12f, 0.97f}, {0.46f, 1.0f}, {0.74f, 0.83f}, {0.6f, 0.72f}, {0.24f, 0.62f}, {0.12f, 0.36f}, {0.26f, 0.12f}, {0.55f, 0}};
        float at = s * (p.length - 1);
        int i = Math.min(p.length - 2, (int) at);
        float f = at - i;
        float[] a = p[Math.max(0, i - 1)], b = p[i], c = p[i + 1], d = p[Math.min(p.length - 1, i + 2)];
        float[] o = new float[2];
        for (int k = 0; k < 2; k++) {
            o[k] = 0.5f * (2 * b[k] + (c[k] - a[k]) * f + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * f * f + (3 * b[k] - a[k] - 3 * c[k] + d[k]) * f * f * f);
        }
        return o;
    }

    static InkMesh wave(int across, int over) {
        InkMesh m = new InkMesh();
        for (int i = 0; i < across; i++) {
            float x0 = i / (float) across * 2 - 1, x1 = (i + 1) / (float) across * 2 - 1;
            for (int j = 0; j < over; j++) {
                float a = j / (float) over, b = (j + 1) / (float) over;
                float[][] c = {{x0, a}, {x1, b}, {x1, a}, {x0, a}, {x0, b}, {x1, b}};
                for (float[] k : c) {
                    float[] at = section(k[1]), lo = section(Math.max(0, k[1] - 0.02f)), hi = section(Math.min(1, k[1] + 0.02f));
                    float tz = hi[0] - lo[0], ty = hi[1] - lo[1], len = Mth.sqrt(tz * tz + ty * ty);
                    m.corner(k[0], at[1], at[0], 0, tz / len, -ty / len, k[0] * 0.5f + 0.5f, k[1]);
                }
            }
        }
        return m;
    }

    static InkMesh lines(int n, long seed) {
        Random r = new Random(seed);
        InkMesh m = new InkMesh();
        int cuts = 7;
        for (int i = 0; i < n; i++) {
            m.part(r.nextFloat(), r.nextFloat(), r.nextFloat(), i / (float) n);
            for (int k = 0; k < cuts; k++) {
                float a = k / (float) cuts, b = (k + 1) / (float) cuts;
                m.corner(-1, a, 0, 0, 0, 1, 0, a);
                m.corner(1, a, 0, 0, 0, 1, 1, a);
                m.corner(1, b, 0, 0, 0, 1, 1, b);
                m.corner(-1, a, 0, 0, 0, 1, 0, a);
                m.corner(1, b, 0, 0, 0, 1, 1, b);
                m.corner(-1, b, 0, 0, 0, 1, 0, b);
            }
        }
        return m;
    }

    static InkMesh flames(int n, int how, long seed) {
        Random r = new Random(seed);
        InkMesh m = new InkMesh();
        int sides = 7, high = 7;
        for (int i = 0; i < n; i++) {
            float a = r.nextFloat() * TAU, d = Mth.sqrt((i + 0.5f) / n);
            switch (how) {
                case 0 -> m.part(Mth.cos(i * 2.39996f) * d, 0, Mth.sin(i * 2.39996f) * d, i / (float) n);
                case 1 -> m.part(Mth.cos((i + r.nextFloat() * 0.6f) / n * TAU), 0, Mth.sin((i + r.nextFloat() * 0.6f) / n * TAU), i / (float) n);
                case 2 -> m.part((i + r.nextFloat()) / n * 2 - 1, 0, r.nextFloat() * 2 - 1, i / (float) n);
                default -> m.part(0, 0, 0, 0);
            }
            for (int j = 0; j < high; j++) {
                float y0 = j / (float) high, y1 = (j + 1) / (float) high;
                for (int s = 0; s < sides; s++) {
                    float u = s / (float) sides, w = (s + 1) / (float) sides;
                    float[][] c = {{u, y0}, {w, y1}, {w, y0}, {u, y0}, {u, y1}, {w, y1}};
                    for (float[] k : c) {
                        float wide = 0.3f * (float) Math.pow(Mth.sin((float) Math.pow(k[1], 0.5f) * Mth.PI), 0.8f);
                        float x = Mth.cos(k[0] * TAU + a), z = Mth.sin(k[0] * TAU + a);
                        m.corner(x * wide, k[1], z * wide, x, 0.35f, z, k[0], k[1]);
                    }
                }
            }
        }
        return m;
    }

    static InkMesh bolt(int cuts, int branches) {
        InkMesh m = new InkMesh();
        Random r = new Random(77);
        for (int b = 0; b <= branches; b++) {
            m.part((b - 0.5f) / branches, r.nextFloat(), r.nextFloat(), b == 0 ? 0 : b / (float) branches);
            int n = b == 0 ? cuts : 12;
            for (int i = 0; i < n; i++) {
                float a = i / (float) n, c = (i + 1) / (float) n;
                for (int s = 0; s < 4; s++) {
                    float u = s / 4f, w = (s + 1) / 4f;
                    around(m, u, a);
                    around(m, w, a);
                    around(m, w, c);
                    around(m, u, a);
                    around(m, w, c);
                    around(m, u, c);
                }
            }
        }
        return m;
    }

    // ------------------------------------------------------------------ blades and others

    /** A crescent lying flat, 1 to each side, its edge on +z. */
    static InkMesh crescent(int cuts, float deep, float thick) {
        InkMesh m = new InkMesh();
        Vector3f[][] rows = new Vector3f[cuts + 1][4];
        for (int i = 0; i <= cuts; i++) {
            float s = i / (float) cuts * 2 - 1, a = s * 1.35f;
            float w = (1 - s * s);
            float x = Mth.sin(a) / Mth.sin(1.35f), z = (Mth.cos(a) - Mth.cos(1.35f)) / (1 - Mth.cos(1.35f)) * 0.62f;
            float dx = Mth.sin(a), dz = Mth.cos(a);
            rows[i][0] = new Vector3f(x, 0, z);
            rows[i][1] = new Vector3f(x - dx * deep * w * 0.4f, thick * w, z - dz * deep * w * 0.4f);
            rows[i][2] = new Vector3f(x - dx * deep * w, 0, z - dz * deep * w);
            rows[i][3] = new Vector3f(x - dx * deep * w * 0.4f, -thick * w, z - dz * deep * w * 0.4f);
        }
        for (int i = 0; i < cuts; i++) {
            float a = i / (float) cuts, b = (i + 1) / (float) cuts;
            m.inside = new Vector3f(rows[i][0]).add(rows[i][2]).add(rows[i + 1][0]).add(rows[i + 1][2]).mul(0.25f);
            for (int k = 0; k < 4; k++) {
                int l = (k + 1) % 4;
                m.flatQuad(rows[i][k], rows[i + 1][k], rows[i + 1][l], rows[i][l], k / 4f, (k + 1) / 4f, a, b);
            }
        }
        return m;
    }

    static InkMesh star() {
        InkMesh m = new InkMesh(), blade = new InkMesh();
        Vector3f root0 = new Vector3f(0.2f, 0, 0.14f), root1 = new Vector3f(0.2f, 0, -0.2f), tip = new Vector3f(1f, 0, -0.52f), belly = new Vector3f(0.72f, 0, 0.12f), back = new Vector3f(0.56f, 0, -0.22f);
        Vector3f up = new Vector3f(0.45f, 0.07f, -0.02f), down = new Vector3f(0.45f, -0.07f, -0.02f);
        blade.inside = new Vector3f(0.45f, 0, -0.02f);
        Vector3f[] rim = {root0, belly, tip, back, root1};
        for (int k = 0; k < rim.length; k++) {
            Vector3f a = rim[k], b = rim[(k + 1) % rim.length];
            blade.flat(up, a, b, 0.5f, 0.5f, 0, 0, 1, 0);
            blade.flat(down, b, a, 0.5f, 0.5f, 1, 0, 0, 0);
        }
        for (int i = 0; i < 4; i++) {
            m.add(blade, new Matrix4f().rotateY(i * Mth.HALF_PI), null);
        }
        return m;
    }

    /** A sheet, x and y -1..1, its face on +z. */
    static InkMesh sheet() {
        InkMesh m = new InkMesh();
        m.flatQuad(new Vector3f(-1, -1, 0), new Vector3f(1, -1, 0), new Vector3f(1, 1, 0), new Vector3f(-1, 1, 0), 0, 1, 0, 1);
        return m;
    }

    static InkMesh cube() {
        InkMesh m = new InkMesh();
        m.inside = new Vector3f();
        Matrix4f[] sides = {new Matrix4f(), new Matrix4f().rotateY(Mth.HALF_PI), new Matrix4f().rotateY(Mth.PI), new Matrix4f().rotateY(-Mth.HALF_PI), new Matrix4f().rotateX(Mth.HALF_PI), new Matrix4f().rotateX(-Mth.HALF_PI)};
        for (Matrix4f s : sides) {
            m.flatQuad(s.transformPosition(new Vector3f(-1, -1, 1)), s.transformPosition(new Vector3f(1, -1, 1)), s.transformPosition(new Vector3f(1, 1, 1)), s.transformPosition(new Vector3f(-1, 1, 1)), 0, 1, 0, 1);
        }
        return m;
    }

    /** A cone: its point at 0, opening on +z to 1 wide at 1. */
    static InkMesh cone(int sides, int cuts) {
        InkMesh m = new InkMesh();
        for (int i = 0; i < cuts; i++) {
            float a = i / (float) cuts, b = (i + 1) / (float) cuts;
            for (int s = 0; s < sides; s++) {
                float u = s / (float) sides, w = (s + 1) / (float) sides;
                float[][] c = {{u, a}, {w, a}, {w, b}, {u, a}, {w, b}, {u, b}};
                for (float[] k : c) {
                    float x = Mth.cos(k[0] * TAU), y = Mth.sin(k[0] * TAU);
                    m.corner(x * k[1], y * k[1], k[1], x, y, -0.7f, k[0], k[1]);
                }
            }
        }
        return m;
    }

    /** A drop flying on +z: round before, drawn out behind. */
    static InkMesh drop() {
        InkMesh m = new InkMesh();
        sphere(m, 3, (p, n) -> {
            if (p.z < 0) {
                float k = 1 + p.z * 0.9f;
                p.x *= k;
                p.y *= k;
                p.z *= 2.4f;
            }
        });
        return m;
    }
}
