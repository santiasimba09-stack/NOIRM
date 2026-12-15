package com.noirm.client.vfx;

import com.noirm.vfx.fx.CloakDef;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * The cloak's tails as physical chains (docs/WAVE_UNIQUE_RUNS.md wave 4: "tails are real moving parts"): each tail is
 * a verlet chain pinned at the lower back. Every tick the links are pulled toward a rest curve (fanned out behind,
 * floating up, curling at the tip, swaying), carry their own momentum (so they trail and swing when the body turns or
 * runs) and are held at their length. A lash bends one tail's outer half toward the target for a few ticks: the whip.
 * Positions are world coordinates; the previous tick's positions double as the verlet velocity and the interpolation
 * start ({@link #x(int, int, float)} etc.).
 */
public final class TailRig {
    /*
     * The owner, 2026-12-14: "the tails bigger, and don't move that much; the physics and how they look is awesome tho".
     * So: longer (LENGTH) and thicker (VfxWorld.TAIL_THICK), half the idle sway (SWAY), and the tips follow their rest
     * curve a little harder and carry a little less swing (STIFF_TIP, DAMPING). Lashes are unchanged.
     */
    static final float LENGTH = 1.3f;
    static final float SWAY = 0.5f;
    static final float STIFF_ROOT = 0.3f;
    static final float STIFF_TIP = 0.12f;
    static final float DAMPING = 0.79f;
    static final int ITERATIONS = 3;
    static final int LASH_TICKS = 7;

    private int tails;
    private int links;
    private float[][] px, py, pz, ox, oy, oz;
    private int lashTail = -1;
    private int lashLeft;
    private double lashX, lashY, lashZ;
    private boolean fresh = true;

    int tails() {
        return tails;
    }

    int links() {
        return links;
    }

    /** One tick: re-sizes for {@code count} tails of {@code linkCount} links, then steps the physics. */
    void update(LivingEntity e, CloakDef def, int count, int linkCount, float scale, float time) {
        if (count != tails || linkCount != links || px == null) {
            tails = count;
            links = linkCount;
            px = new float[count][linkCount + 1];
            py = new float[count][linkCount + 1];
            pz = new float[count][linkCount + 1];
            ox = new float[count][linkCount + 1];
            oy = new float[count][linkCount + 1];
            oz = new float[count][linkCount + 1];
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
        float seg = t.length() * LENGTH * scale / linkCount;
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
            boolean lashing = i == lashTail && lashLeft > 0;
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
                if (lashing && u > 0.35f) {
                    // the whip: the outer links reach for the target
                    double lx = lashX - x[0], ly = lashY - y[0], lz = lashZ - z[0];
                    double ll = Math.max(0.01, Math.sqrt(lx * lx + ly * ly + lz * lz));
                    float reach = seg * s * 1.1f;
                    tx = (float) (x[0] + lx / ll * reach);
                    ty = (float) (y[0] + ly / ll * reach);
                    tz = (float) (z[0] + lz / ll * reach);
                }
                if (fresh) {
                    x[s] = xo[s] = tx;
                    y[s] = yo[s] = ty;
                    z[s] = zo[s] = tz;
                    continue;
                }
                float stiff = lashing && u > 0.35f ? 0.5f : STIFF_ROOT + (STIFF_TIP - STIFF_ROOT) * u;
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
        if (lashLeft > 0) {
            lashLeft--;
        }
    }

    void lash(int tail, Vec3 target) {
        if (tails == 0) {
            return;
        }
        lashTail = Math.floorMod(tail, tails);
        lashLeft = LASH_TICKS;
        lashX = target.x;
        lashY = target.y;
        lashZ = target.z;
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
