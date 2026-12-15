package com.noirm.client.vfx;

import com.noirm.vfx.fx.CloakDef;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * The cloak's tails as physical chains (docs/WAVE_UNIQUE_RUNS.md wave 4: "tails are real moving parts"): each tail is
 * a verlet chain pinned at the lower back. Every tick the links are pulled toward a rest curve (fanned out behind,
 * floating up, curling at the tip, swaying), carry their own momentum (so they trail and swing when the body turns or
 * runs) and are held at their length. A strike (biju.TailLash) first winds up for the ticks the server says (the tail
 * coils back and up, rears high for a slam, swings wide for a sweep), then its outer half reaches for the target: a
 * whip for a jab, a straight thrust for a stab, an arc for a sweep, a lift for a grab, a hammer for a slam. A guard
 * snaps a tail between the body and the blow and holds it there. Each tail moves on its own, so several can strike.
 * Positions are world coordinates; the previous tick's positions double as the verlet velocity and the interpolation
 * start ({@link #x(int, int, float)} etc.).
 */
public final class TailRig {
    /*
     * The owner, 2026-12-14: "the tails bigger, and don't move that much; the physics and how they look is awesome tho".
     * So: longer and thicker (biju.TailLash.lengthScale, thickScale), half the idle sway (SWAY), and the tips follow their rest
     * curve a little harder and carry a little less swing (STIFF_TIP, DAMPING). 2026-12-15 ("go with yours"): longer
     * again by stage (biju.TailLash.lengthScale: 1.4 in version 1, 1.6 in version 2 and full mode).
     */
    static final float SWAY = 0.5f;
    static final float STIFF_ROOT = 0.3f;
    static final float STIFF_TIP = 0.12f;
    static final float DAMPING = 0.79f;
    static final int ITERATIONS = 3;
    static final int LASH_TICKS = 7;
    static final int GUARD_TICKS = com.noirm.biju.TailLash.GUARD_TICKS;

    private int tails;
    private int links;
    private float[][] px, py, pz, ox, oy, oz;
    /** Per tail: what it's doing (-1 nothing; else TailLash.Kind's order), wind-up ticks left, strike ticks left. */
    private int[] kind, wind, strike, strikeLen;
    private double[] aimX, aimY, aimZ;
    private boolean fresh = true;

    int tails() {
        return tails;
    }

    int links() {
        return links;
    }

    /** One tick: re-sizes for {@code count} tails of {@code linkCount} links, then steps the physics. */
    void update(LivingEntity e, CloakDef def, int count, int linkCount, float scale, float length, float time) {
        if (count != tails || linkCount != links || px == null) {
            tails = count;
            links = linkCount;
            px = new float[count][linkCount + 1];
            py = new float[count][linkCount + 1];
            pz = new float[count][linkCount + 1];
            ox = new float[count][linkCount + 1];
            oy = new float[count][linkCount + 1];
            oz = new float[count][linkCount + 1];
            kind = new int[count];
            java.util.Arrays.fill(kind, -1);
            wind = new int[count];
            strike = new int[count];
            strikeLen = new int[count];
            aimX = new double[count];
            aimY = new double[count];
            aimZ = new double[count];
            fresh = true;
        }
        if (count == 0) {
            return;
        }
        CloakDef.Tail t = def.tail();
        double yaw = Math.toRadians(e.yBodyRot);
        float bx = (float) Math.sin(yaw), bz = (float) -Math.cos(yaw);   // behind the body
        float sx = -bz, sz = bx;                                          // to its side
        float crouch = e.isCrouching() ? 0.75f : 1f;
        double rootX = e.getX() + bx * 0.16 * scale;
        double rootY = e.getY() + 0.74 * scale * crouch;
        double rootZ = e.getZ() + bz * 0.16 * scale;
        float seg = t.length() * length * scale / linkCount;
        float fan = count == 1 ? 0f : t.spread() * Math.min(2.6f, 0.42f * (count - 1));
        for (int i = 0; i < count; i++) {
            float a = count == 1 ? 0f : -fan / 2 + fan * i / (count - 1);
            float ca = Mth.cos(a), sa = Mth.sin(a);
            float hx = bx * ca + sx * sa, hz = bz * ca + sz * sa;          // this tail's heading
            float elev0 = (float) Math.toRadians(15 + 45 * t.lift()) + (i % 2 == 0 ? 0.08f : -0.05f);
            float[] x = px[i], y = py[i], z = pz[i], xo = ox[i], yo = oy[i], zo = oz[i];
            xo[0] = fresh ? (float) rootX : x[0];
            yo[0] = fresh ? (float) rootY : y[0];
            zo[0] = fresh ? (float) rootZ : z[0];
            x[0] = (float) rootX;
            y[0] = (float) rootY;
            z[0] = (float) rootZ;
            // the rest curve
            float rx = x[0], ry = y[0], rz = z[0];
            boolean acting = kind[i] >= 0 && (wind[i] > 0 || strike[i] > 0);
            float full = seg * linkCount;
            for (int s = 1; s <= linkCount; s++) {
                float u = s / (float) linkCount;
                float elev = elev0 + t.curl() * 1.25f * (float) Math.pow(u, 1.3);
                float sway = Mth.sin(time * 1.25f + i * 1.9f + u * 2.2f) * t.sway() * SWAY * 0.6f * u;
                float bob = Mth.sin(time * 0.9f + i * 2.7f + u * 1.6f) * t.sway() * SWAY * 0.25f * u;
                float ce = Mth.cos(elev), se = Mth.sin(elev);
                float dx = hx * ce + sx * sway, dy = se + bob, dz = hz * ce + sz * sway;
                float dl = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                rx += dx / dl * seg;
                ry += dy / dl * seg;
                rz += dz / dl * seg;
                float tx = rx, ty = ry, tz = rz;
                if (acting && u > 0.3f) {
                    float[] p = pose(i, x[0], y[0], z[0], sx, sz, full, seg * s);
                    tx = p[0];
                    ty = p[1];
                    tz = p[2];
                }
                if (fresh) {
                    x[s] = xo[s] = tx;
                    y[s] = yo[s] = ty;
                    z[s] = zo[s] = tz;
                    continue;
                }
                float stiff = acting && u > 0.3f ? (wind[i] > 0 ? 0.3f : 0.55f) : STIFF_ROOT + (STIFF_TIP - STIFF_ROOT) * u;
                float vx = (x[s] - xo[s]) * DAMPING, vy = (y[s] - yo[s]) * DAMPING, vz = (z[s] - zo[s]) * DAMPING;
                xo[s] = x[s];
                yo[s] = y[s];
                zo[s] = z[s];
                x[s] += vx + (tx - x[s]) * stiff;
                y[s] += vy + (ty - y[s]) * stiff;
                z[s] += vz + (tz - z[s]) * stiff;
            }
            // hold every link at its length, from the root out
            for (int it = 0; it < ITERATIONS; it++) {
                for (int s = 1; s <= linkCount; s++) {
                    float dx = x[s] - x[s - 1], dy = y[s] - y[s - 1], dz = z[s] - z[s - 1];
                    float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d > 1.0E-4f) {
                        float k = seg / d;
                        x[s] = x[s - 1] + dx * k;
                        y[s] = y[s - 1] + dy * k;
                        z[s] = z[s - 1] + dz * k;
                    }
                }
            }
            if (fresh) {
                System.arraycopy(x, 0, xo, 0, x.length);
                System.arraycopy(y, 0, yo, 0, y.length);
                System.arraycopy(z, 0, zo, 0, z.length);
            }
        }
        fresh = false;
        for (int i = 0; i < count; i++) {
            if (wind[i] > 0) {
                wind[i]--;
            } else if (strike[i] > 0) {
                strike[i]--;
            } else {
                kind[i] = -1;
            }
        }
    }

    /**
     * Where tail {@code i}'s link at {@code dist} along it wants to be right now (its outer half, while it acts): the
     * wind-up pose, then the strike's path toward the aim.
     */
    private float[] pose(int i, float rootX, float rootY, float rootZ, float sx, float sz, float full, float dist) {
        double lx = aimX[i] - rootX, ly = aimY[i] - rootY, lz = aimZ[i] - rootZ;
        double ll = Math.max(0.01, Math.sqrt(lx * lx + ly * ly + lz * lz));
        float fx = (float) (lx / ll), fy = (float) (ly / ll), fz = (float) (lz / ll);   // toward the aim
        int k = kind[i];
        float gx, gy, gz;                                                                // the direction to take
        if (wind[i] > 0) {
            switch (k) {
                case 4 -> { gx = -fx * 0.2f; gy = 1f; gz = -fz * 0.2f; }                     // slam: rear straight up
                case 2 -> { gx = sx * 0.9f - fx * 0.3f; gy = 0.35f; gz = sz * 0.9f - fz * 0.3f; } // sweep: swing wide
                case 1 -> { gx = -fx; gy = 0.25f; gz = -fz; }                                 // stab: draw straight back
                default -> { gx = -fx * 0.6f; gy = 0.8f; gz = -fz * 0.6f; }                   // jab, grab: coil back and up
            }
        } else {
            float done = strikeLen[i] <= 0 ? 1f : 1f - strike[i] / (float) strikeLen[i];  // 0 → 1 through the strike
            switch (k) {
                case 2 -> {                                                                   // sweep: an arc across
                    float side = 0.9f * (1f - 2f * done);
                    gx = fx + sx * side; gy = fy; gz = fz + sz * side;
                }
                case 3 -> { gx = fx; gy = fy + (done > 0.5f ? (done - 0.5f) * 2.4f : 0f); gz = fz; } // grab: reach, then lift
                case 5 -> { gx = fx * 0.6f; gy = fy * 0.6f + 0.25f; gz = fz * 0.6f; }        // guard: across the blow
                default -> { gx = fx; gy = fy; gz = fz; }                                     // jab, stab, slam
            }
        }
        float ol = Math.max(0.01f, Mth.sqrt(gx * gx + gy * gy + gz * gz));
        float reach = dist * (wind[i] == 0 && k == 1 ? 1.25f : 1.1f);                    // a stab thrusts further
        if (wind[i] == 0 && k != 5) {
            reach = Math.min(reach, (float) ll * dist / full + 0.4f);                      // don't pass through the target
        }
        return new float[] {rootX + gx / ol * reach, rootY + gy / ol * reach, rootZ + gz / ol * reach};
    }

    /** Tail {@code tail} starts {@code kindIndex} (TailLash.Kind's order) toward {@code target}, after {@code windup} ticks. */
    void lash(int tail, Vec3 target, int kindIndex, int windup) {
        if (tails == 0) {
            return;
        }
        int i = Math.floorMod(tail, tails);
        kind[i] = kindIndex;
        wind[i] = Math.max(0, windup);
        strikeLen[i] = strike[i] = kindIndex == 5 ? GUARD_TICKS : kindIndex == 2 ? LASH_TICKS + 2 : LASH_TICKS;
        aimX[i] = target.x;
        aimY[i] = target.y;
        aimZ[i] = target.z;
    }

    float x(int tail, int link, float partial) {
        return ox[tail][link] + (px[tail][link] - ox[tail][link]) * partial;
    }

    float y(int tail, int link, float partial) {
        return oy[tail][link] + (py[tail][link] - oy[tail][link]) * partial;
    }

    float z(int tail, int link, float partial) {
        return oz[tail][link] + (pz[tail][link] - oz[tail][link]) * partial;
    }

    /** How thick a tail of {@code style} is at {@code u} (0 root … 1 tip), as a share of its thickness. */
    static float profile(String style, float u) {
        return switch (style) {
            case "fox", "horse" -> (0.55f + 0.7f * Mth.sin((float) Math.PI * Math.min(1f, u * 1.2f + 0.05f))) * (1f - 0.8f * u * u);
            case "cat" -> 0.85f * (float) Math.pow(1f - u, 0.7f) + 0.05f;
            case "raccoon" -> 1.25f * (1f - 0.55f * u) + 0.2f * Mth.sin(u * 3.1f);
            case "shell" -> 1.1f * (1f - 0.75f * u);
            case "monkey" -> 0.7f * (1f - 0.5f * u);
            case "slug" -> 0.95f * (1f - 0.65f * u) + 0.08f * Mth.sin(u * 9f);
            case "insect" -> 0.45f + (u > 0.75f ? 0.6f * Mth.sin((u - 0.75f) * 4f * (float) Math.PI) : 0f);
            case "ox" -> 1.2f * (float) Math.pow(1f - u, 0.6f) + 0.04f;
            default -> 1f - 0.7f * u;
        };
    }
}
