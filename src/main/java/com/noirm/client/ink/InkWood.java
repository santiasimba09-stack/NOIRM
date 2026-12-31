package com.noirm.client.ink;

import com.noirm.jutsu.WoodColossus;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static com.noirm.client.ink.InkKinds.INK;
import static com.noirm.client.ink.InkKinds.hash;
import static com.noirm.client.ink.InkPass.*;

/** The two great living things of Wood Release: the dragon and the Thousand-Arm Colossus. */
public final class InkWood {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** Green light in its eyes. */
    private static final InkTones SAP = new InkTones(0xF4FFD8, 0xC8FF7A, 0x8FE048, 0x4E9A24, 0x142A08);

    private InkWood() {}

    /** A long body of plaited wood along {@code path} (its head first), scales of bark standing on its back, a horned head. */
    public static void dragon(List<Vec3> path, float s, float age, float seed) {
        InkTones t = InkLooks.tones(InkLook.WOOD);
        int parts = Mth.clamp(path.size() / 14, 1, 6), last = path.size() - 1;
        for (int j = 0; j < parts; j++) {
            Body b = body(InkShapes.TUBE, SPINE, WOOD, t), f = body(InkShapes.FINS, SPINE, WOOD, t), v = body(InkShapes.TUBE, SPINE, WOOD, new InkTones(t.core(), t.core(), t.light(), t.mid(), t.ink()));
            double len = 0;
            Vec3 before = null;
            for (int i = 0; i < 12; i++) { // from the tail end of this part to its front
                double k = (j + 1 - i / 11.0) / parts * last;
                int at = Math.min(last - 1, (int) k);
                Vec3 p = path.get(at).lerp(path.get(at + 1), k - at), way = path.get(at).subtract(path.get(at + 1));
                float along = (float) (k / last), thick = s * 0.52f * (1 - 0.45f * along) * (0.86f + 0.14f * Math.min(1, (float) k * 0.5f));
                len += before == null ? 0 : p.distanceTo(before);
                before = p;
                b.spine(i, p.x, p.y, p.z, thick);
                f.spine(i, p.x, p.y, p.z, thick * 1.1f);
                Vec3 side = way.cross(UP);
                side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
                double g = k * 0.55 + seed;
                Vec3 q = p.add(side.scale(Math.cos(g) * thick)).add(side.cross(way.normalize()).scale(Math.sin(g) * thick));
                v.spine(i, q.x, q.y, q.z, thick * 0.3f);
            }
            b.size(1, 1, (float) len).p(0, 1, 0.13f, 0).ink(INK * 1.3f).seed(seed + j);
            f.size(1, 1, (float) len).p(0, 1, 0, 0).ink(INK).seed(seed + j).bothSides();
            v.size(1, 1, (float) len).p(0, 1, 0.1f, 0).ink(INK * 0.8f).seed(seed + j + 9);
        }
        Vec3 nose = path.get(0), way = nose.subtract(path.get(1));
        float open = 0.55f + 0.2f * Mth.sin(age * 0.21f);
        InkHeads.dragon(q -> q.at(nose).facing(way), WOOD, t, InkLooks.BONE, SAP, s * 0.92f, open, WOOD, INK, 0, seed);
        InkKinds.whiskers(t, WOOD, nose, way.normalize(), s * 0.92f, age, 0, seed);
    }

    private static void strand(InkTones t, Vec3 a, Vec3 bend, Vec3 b, float from, float to, float knots, float seed) {
        Body q = body(InkShapes.TUBE, SPINE, WOOD, t);
        for (int i = 0; i < 12; i++) {
            float k = i / 11f, u = 1 - k;
            Vec3 p = a.scale(u * u).add(bend.scale(2 * u * k)).add(b.scale(k * k));
            q.spine(i, p.x, p.y, p.z, Mth.lerp(k, from, to) * (1 + 0.1f * Mth.sin(k * 11 + seed)));
        }
        q.size(1, 1, (float) a.distanceTo(b)).p(0, 1, knots, 0).ink(INK * 1.3f).seed(seed);
    }

    private static void lump(InkTones t, int stuff, Vec3 at, Vec3 face, double x, double y, double z, float a, float b, float c, float lean, float rough, float seed) {
        Body q = body(InkShapes.BIG_BALL, LUMP, stuff, t).at(at).facing(face);
        q.place.translate((float) x, (float) y, (float) z).rotateZ(lean);
        q.size(a, b, c).p(rough, 1.7f, 0, 0).ink(INK * 1.3f).seed(seed);
    }

    /** A figure grown out of the ground: roots for a lap, a body of plaited trunks, a calm face under a crown of branches, and behind it the arms. */
    public static void colossus(WoodColossus c, float age) {
        InkTones t = InkLooks.tones(InkLook.WOOD), dark = InkLooks.tones(InkLook.SHADOW);
        float partial = age - (int) age, seed = c.getId() * 0.71f % 97;
        Vec3 f = c.forward(), r = c.right(), base = c.getPosition(partial).subtract(0, c.sunk(age), 0);
        for (int i = 0; i < 9; i++) { // the lap
            double g = i * Math.PI * 2 / 9 + 0.3;
            Vec3 out = r.scale(Math.cos(g)).add(f.scale(Math.sin(g)));
            strand(t, base.add(out.scale(1.6)).add(0, 4.4, 0), base.add(out.scale(5.4)).add(0, 4.2, 0), base.add(out.scale(8.2 + hash(i) * 2)).add(0, -1.4, 0), 1.6f, 0.5f, 0.2f, seed + i);
        }
        for (int i = 0; i < 6; i++) { // the body
            double g = i * Math.PI / 3, w = 1.8;
            Vec3 a = r.scale(Math.cos(g) * w * 1.2).add(f.scale(Math.sin(g) * w * 0.9)), b = r.scale(Math.cos(g + 1.2) * w * 1.35).add(f.scale(Math.sin(g + 1.2) * w * 0.75 + 0.5));
            strand(t, base.add(a), base.add(a.add(b).scale(0.72)).add(0, 6, 0), base.add(b).add(0, 11.4, 0), 1.75f, 1.3f, 0.16f, seed + 20 + i);
        }
        lump(t, WOOD, base, f, 0, 9.2, 0.9, 3.5f, 2.7f, 1.9f, 0, 0.12f, seed + 30); // the chest
        for (int k = -1; k <= 1; k += 2) {
            lump(t, WOOD, base, f, k * 3.7, 11.1, 0.4, 1.75f, 1.45f, 1.6f, k * 0.3f, 0.16f, seed + 32 + k);
        }
        strand(t, base.add(0, 10.8, 0).add(f.scale(0.5)), base.add(0, 12, 0).add(f.scale(0.7)), base.add(0, 13.4, 0).add(f.scale(1.1)), 1.15f, 0.95f, 0.1f, seed + 35);
        Vec3 head = base.add(0, 14.6, 0).add(f.scale(1.25));
        lump(t, WOOD, head, f, 0, 0, 0, 1.55f, 1.95f, 1.5f, 0, 0.03f, seed + 40);
        lump(t, WOOD, head, f, 0, -1.25, 0.35, 0.95f, 0.75f, 0.95f, 0, 0.03f, seed + 41); // chin
        lump(t, WOOD, head, f, 0, 0.0, 1.42, 0.2f, 0.52f, 0.26f, 0, 0.02f, seed + 42); // nose
        lump(dark, PLAIN, head, f, 0, -0.86, 1.36, 0.42f, 0.07f, 0.12f, 0, 0, seed);
        for (int k = -1; k <= 1; k += 2) {
            lump(t, WOOD, head, f, k * 0.6, 0.62, 1.16, 0.62f, 0.2f, 0.4f, -k * 0.24f, 0.04f, seed + 44 + k); // a heavy brow
            lump(dark, PLAIN, head, f, k * 0.58, 0.26, 1.3, 0.42f, 0.1f, 0.12f, -k * 0.12f, 0, seed);
            lump(SAP, PLAIN, head, f, k * 0.56, 0.24, 1.37, 0.24f, 0.05f, 0.1f, -k * 0.12f, 0, seed);
            lump(t, WOOD, head, f, k * 1.55, -0.3, -0.1, 0.2f, 0.95f, 0.38f, k * 0.08f, 0.03f, seed + 47 + k); // long ears
        }
        for (int i = 0; i < 9; i++) { // the crown
            double g = Math.toRadians(-72 + i * 18);
            Vec3 out = r.scale(Math.sin(g)).add(UP.scale(Math.cos(g))).subtract(f.scale(0.35)).normalize(), from = head.add(0, 0.9, 0).add(out.scale(1.2)).subtract(f.scale(0.3));
            float long_ = 2.2f + (i % 2) * 1.6f;
            strand(t, from, from.add(out.scale(long_ * 0.5)).add(0, 0.5, 0), from.add(out.scale(long_)).add(0, 0.4, 0), 0.3f, 0.06f, 0.1f, seed + 50 + i);
            InkKekkei.leaves(InkLooks.tones(InkLook.LEAVES), from.add(out.scale(long_)).add(0, 0.5, 0), 0.55f + 0.25f * (i % 2), 0, seed + 60 + i);
        }
        for (int k = -1; k <= 1; k += 2) { // its own two arms, palm on palm before the chest
            Vec3 shoulder = base.add(0, 11.2, 0).add(r.scale(k * 4.2)).add(f.scale(0.6)), elbow = base.add(0, 6.4, 0).add(r.scale(k * 5.4)).add(f.scale(2.6)), wrist = base.add(0, 8.0, 0).add(r.scale(k * 0.55)).add(f.scale(4.2));
            strand(t, shoulder, shoulder.add(elbow).scale(0.5).add(r.scale(k * 0.7)), elbow, 1.35f, 0.95f, 0.12f, seed + 70 + k);
            InkKekkei.hand(t, WOOD, wrist, UP, r.scale(-k), elbow, 3.1f, 4, 0, 0, seed + 74 + k);
        }
        Vec3 hub = c.hub(age);
        lump(t, WOOD, hub, f, 0, 0, 0, 2.1f, 2.1f, 1.1f, 0, 0.25f, seed + 80);
        Integer[] striking = new Integer[WoodColossus.ARMS];
        for (int i = 0; i < c.strikes(); i++) {
            if (c.strikeHand(i, age) != null) {
                striking[WoodColossus.strikeArm(i)] = i;
            }
        }
        for (int arm = 0; arm < WoodColossus.ARMS; arm++) {
            Vec3 dir = c.armDirection(arm), root = hub.add(dir.scale(1.3));
            boolean strikes = striking[arm] != null, inner = arm < WoodColossus.INNER_ARMS;
            Vec3 hand = strikes ? c.strikeHand(striking[arm], age) : c.idleHand(arm, age), elbow = root.lerp(hand, 0.55).add(dir.scale(strikes ? 3 : 0.4)).add(0, strikes ? 1.5 : 0.7, 0);
            float w = strikes ? 0.95f : inner ? 0.55f : 0.5f;
            if (strikes) {
                Vec3 along = hand.subtract(elbow);
                strand(t, root, elbow, hand, w, w * 0.85f, 0.14f, seed + arm * 3);
                InkKinds.stoneFist(t, WOOD, hand, along, 2.1f, 0, seed + arm);
            } else {
                strand(t, root, elbow, hand, w, w * 0.62f, 0.14f, seed + arm * 3);
                Vec3 along = hand.subtract(elbow).normalize();
                InkKekkei.hand(t, WOOD, hand, along, f, elbow, inner ? 2.1f : 1.9f, 0, 0.04f + 0.05f * Mth.sin(age * 0.08f + arm), 0, seed + arm * 5);
            }
        }
    }
}
