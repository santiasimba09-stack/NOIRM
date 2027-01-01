package com.noirm.client.ink;

import com.noirm.Noirm;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static com.noirm.client.ink.InkKinds.INK;
import static com.noirm.client.ink.InkKinds.dust;
import static com.noirm.client.ink.InkKinds.ease;
import static com.noirm.client.ink.InkKinds.flat;
import static com.noirm.client.ink.InkKinds.hash;
import static com.noirm.client.ink.InkKinds.smooth;
import static com.noirm.client.ink.InkPass.*;

/** How shadows, seals, barriers and the shapes of plain chakra are drawn (docs/WAVE_CHAKRA_LOOKS.md). */
public final class InkSpirit {
    private static final ResourceLocation STRIP = Noirm.id("textures/vfx/seal_strip.png"), SPIRAL = Noirm.id("textures/vfx/seal_mark.png");
    private static final InkTones BLACK = new InkTones(0x55535E, 0x1C1A22, 0x0B0A10, 0x020204, 0xF2F0FF);
    private static final InkTones PLANKS = new InkTones(0x9A8460, 0x8A6A48, 0x5E4430, 0x38281C, 0x140C06);
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private InkSpirit() {}

    static void draw(InkWorld.Fx fx, InkTones t, int stuff, Vec3 at, Vec3 to, float age, float end, Minecraft mc) {
        Ink a = fx.ask;
        float s = a.size, w = a.wide, seed = a.seed * 0.37f % 97f, life = Math.max(1, a.life), u = Mth.clamp(age / life, 0, 1);
        float broken = fx.kept ? Mth.clamp(end / InkKinds.ending(fx), 0, 1) : smooth(life - Math.min(10, life * 0.3f), life, age);
        switch (a.kind) {
            case GRIP -> grip(t, at, s, w, a.power, age, broken, seed);
            case NEEDLES -> needles(t, at, s, w, age, broken, seed, mc);
            case BARRIER -> barrier(t, at, s, w, a.power > 0, age, broken, seed);
            case MARK -> body(InkShapes.DISC, LUMP, SEAL, written(t)).at(at).facing(to.subtract(at)).turn(Mth.HALF_PI, 0, 0).turn(0, a.power > 0 ? 0 : age * 0.02f, 0)
                    .size(s * (1.6f - 0.6f * ease(age / 5f))).life(1, broken).picture(a.power > 0 ? SPIRAL : InkKinds.SEALS).seed(seed).bothSides();
            case SCRIPT -> script(t, at, to, s, w < 0, Math.round(a.power), age, life, seed, mc);
            case ORBS -> orbs(at, InkWorld.body(a.on), s, Math.round(a.power), age, broken, seed);
            case RASENGAN -> rasengan(t, at, s * ease(age / 4f), a.power, age, broken, seed);
            case CORKSCREW -> corkscrew(t, stuff, at, to.subtract(at), s, w, age, broken, seed);
            case WINGS -> wings(t, at, InkWorld.body(a.on), s, age, broken, seed);
            case FAN -> fan(t, stuff, at, to.subtract(at), s, age, broken, seed);
            case TIGER -> tiger(t, at, to, s, age, life, seed);
            case GULLET -> gullet(t, stuff, at, s, w, age, broken, seed);
            case COFFIN -> coffin(at, to.subtract(at), s, age, life, seed);
            case MIRE -> mire(t, stuff, at, s, age, broken, seed);
            case PUSH -> push(t, at, s, u, age, seed);
            case STREAK -> streak(t, at, to, s, age, life, seed);
            default -> { }
        }
    }

    /** Written marks take the look's own colour, not its white. */
    static InkTones written(InkTones t) {
        return new InkTones(t.light(), t.light(), t.mid(), t.dark(), t.ink());
    }

    /** The ground under a point close to its height, or the point itself. */
    private static double floor(Minecraft mc, double x, double y, double z) {
        if (InkWorld.stage != null) {
            return Math.abs(y - InkWorld.stage.floor()) < 1.3 ? InkWorld.stage.floor() : y;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 1; i >= -4; i--) {
            p.set(Mth.floor(x), Mth.floor(y + 0.01) + i, Mth.floor(z));
            var shape = mc.level.getBlockState(p).getCollisionShape(mc.level, p);
            if (!shape.isEmpty()) {
                double top = p.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
                if (top <= y + 1.3) {
                    return top;
                }
            }
        }
        return y;
    }

    private static Vec3 way(Entity body, float partial) {
        float yaw = (body instanceof LivingEntity l ? Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot) : body.getYRot()) * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    // ------------------------------------------------------------------ shadow

    /** A shadow that leaves its owner's feet: a wide pool, a neck, a band that winds over the ground and up and down its steps, a head and two hands at its tip. */
    static void shadow(InkTones t, Vec3 at, Vec3 to, float s, float age, float broken, float seed, Minecraft mc) {
        Vec3 way = to.subtract(at);
        float len = (float) way.horizontalDistance(), shut = 1 - broken * broken;
        Vec3 ahead = flat(way), side = new Vec3(-ahead.z, 0, ahead.x);
        blot(t, at, ahead, s * 1.35f * shut, s * 1.2f * shut, seed, mc);
        if (len < 0.3f) {
            return;
        }
        int n = Mth.clamp(Math.round(len / 0.55f), 3, 34);
        Vec3 last = at;
        for (int i = 1; i <= n; i++) {
            float k = i / (float) n, bend = Mth.sin(k * len * 0.75f - age * 0.16f + seed) * 0.32f * Mth.sin(k * Mth.PI) * Math.min(1, len / 5);
            Vec3 next = at.add(ahead.scale(k * len)).add(side.scale(bend));
            Vec3 mid = last.lerp(next, 0.5), leg = next.subtract(last);
            float wide = s * (1.05f - 0.35f * Mth.sin(k * Mth.PI)) * (0.9f + 0.14f * Mth.sin(k * len * 2.6f + age * 0.3f)) * shut;
            blot(t, new Vec3(mid.x, Mth.lerp(k, at.y, to.y), mid.z), leg, wide, (float) leg.length() * 0.95f, seed + i, mc);
            last = next;
        }
        blot(t, to.add(ahead.scale(s * 0.7)), ahead, s * 0.85f * shut, s * 0.95f * shut, seed + 50, mc); // the head
        for (int c = -1; c <= 1; c += 2) { // arms thrown forward
            Vec3 arm = ahead.add(side.scale(c * 0.75)).normalize();
            for (int j = 1; j <= 3; j++) {
                blot(t, to.add(side.scale(c * s * 0.9)).add(arm.scale(s * 0.55 * j)), arm, s * (0.42f - 0.09f * j) * shut, s * 0.5f * shut, seed + 60 + j * c, mc);
            }
        }
    }

    private static void blot(InkTones t, Vec3 at, Vec3 way, float wide, float half, float seed, Minecraft mc) {
        if (wide > 0.02f) {
            body(InkShapes.DISC, LUMP, SHADOW, t).at(at.x, floor(mc, at.x, at.y, at.z) + 0.035 + 0.0007 * (seed % 9), at.z).facing(flat(way)).size(wide, 1, half).p(0.05f, 2.8f, 0, 0).seed(seed);
        }
    }

    /** Two arms of shadow crawl up the body, flat on it, and close round its throat. */
    private static void grip(InkTones t, Vec3 at, float r, float h, float climbed, float age, float broken, float seed) {
        float up = Mth.clamp(climbed, 0.05f, 1) * (1 - broken);
        for (int j = 0; j < 4; j++) {
            float from = seed + j * Mth.HALF_PI, turn = (j % 2 == 0 ? 1 : -1) * (1.1f + 0.3f * j), high = h * (j < 2 ? 0.86f : 0.55f) * up, thick = r * (j < 2 ? 0.2f : 0.15f);
            Body b = body(InkShapes.TUBE, SPINE, SHADOW, t);
            Vec3 tip = at, before = at;
            for (int i = 0; i < 12; i++) {
                float k = i / 11f, g = from + turn * k * (0.6f + 0.4f * up) + 0.12f * Mth.sin(k * 7 - age * 0.35f + j), out = r * (1.02f + 0.7f * (1 - k) * (1 - k));
                Vec3 p = new Vec3(at.x + Mth.cos(g) * out, at.y + 0.02 + k * high, at.z + Mth.sin(g) * out);
                b.spine(i, p.x, p.y, p.z, thick * (1.5f - 0.8f * k));
                before = tip;
                tip = p;
            }
            b.size(1, 1, h * 1.5f).p(0, 1, 0.1f, 3).ink(0.02f).seed(seed + j);
            if (j < 2) { // the hand: a flat palm, four long fingers closing
                Vec3 grow = tip.subtract(before).normalize(), out = new Vec3(tip.x - at.x, 0, tip.z - at.z).normalize(), across = out.cross(UP);
                body(InkShapes.BALL, LUMP, SHADOW, t).at(tip).facing(grow).size(thick * 1.3f, thick * 0.8f, thick * 1.5f).ink(0.02f).seed(seed + j);
                for (int f = 0; f < 4; f++) {
                    float open = (f - 1.5f) * 0.42f * (1 - 0.5f * smooth(0.8f, 1, up));
                    Vec3 d = grow.add(across.scale(open)).add(out.scale(-0.5 * smooth(0.75f, 1, up))).normalize();
                    body(InkShapes.ONE_CRYSTAL, LUMP, SHADOW, t).at(tip.add(d.scale(thick * 0.7))).facing(d).turn(Mth.HALF_PI, 0, 0).size(thick * 0.9f, r * 0.62f, thick * 0.9f).ink(0.016f).seed(seed + f);
                }
            }
        }
    }

    /** Threads stand up out of the shadow on the ground, hang a moment, and go in. */
    private static void needles(InkTones t, Vec3 at, float r, float h, float age, float broken, float seed, Minecraft mc) {
        double ground = floor(mc, at.x, at.y - 0.4, at.z);
        for (int j = 0; j < 9; j++) {
            float g = seed + j * Mth.TWO_PI / 9 + hash(seed + j) * 0.4f, far = r * (0.75f + 0.5f * hash(seed + j * 3)), rise = ease((age - j % 3) / 5f), stab = ease((age - 5 - j % 3) / 3f), top = h * (0.85f + 0.4f * hash(seed + j * 5));
            if (rise <= 0) {
                continue;
            }
            Vec3 root = new Vec3(at.x + Mth.cos(g) * far, ground, at.z + Mth.sin(g) * far), high = new Vec3(at.x + Mth.cos(g) * far * 1.15, ground + top * rise, at.z + Mth.sin(g) * far * 1.15);
            Vec3 hung = high.add(new Vec3(-Mth.sin(g), 0.1, Mth.cos(g)).scale(0.3)), in = at.add(at.subtract(high).normalize().scale(0.55)), tip = hung.lerp(in, stab);
            Body b = body(InkShapes.TUBE, SPINE, SHADOW, t);
            for (int i = 0; i < 12; i++) {
                float k = i / 11f, v = 1 - k;
                Vec3 p = root.scale(v * v * v).add(high.scale(3 * v * v * k)).add(high.lerp(tip, 0.35).scale(3 * v * k * k)).add(tip.scale(k * k * k));
                b.spine(i, p.x, p.y, p.z, 0.02f + 0.075f * v * (1 - broken));
            }
            b.size(1, 1, h * 2).p(broken, 1, 0.05f, 0).ink(0.02f).seed(seed + j);
            blot(t, root, new Vec3(Mth.cos(g), 0, Mth.sin(g)), 0.2f * (1 - broken), 0.24f * (1 - broken), seed + j, mc);
        }
        blot(t, at, UP.add(1, 0, 0), r * 0.9f * (1 - broken) * ease(age / 4f), r * 0.9f * (1 - broken) * ease(age / 4f), seed + 20, mc);
    }

    // ------------------------------------------------------------------ seals

    /** Four walls and a lid of clear light, bright at the edges, flames of it running up the corners, writing along its foot. */
    private static void barrier(InkTones t, Vec3 at, float r, float h, boolean writing, float age, float broken, float seed) {
        float up = ease(age / 9f), high = h * up, e = 0.03f + r * 0.004f;
        InkTones pane = new InkTones(t.mid(), t.mid(), t.mid(), t.mid(), t.ink()), frame = new InkTones(t.light(), t.light(), t.mid(), t.dark(), t.ink());
        for (int i = 0; i < 4; i++) {
            float g = i * Mth.HALF_PI;
            Vec3 out = new Vec3(Mth.sin(g), 0, Mth.cos(g)), side = new Vec3(out.z, 0, -out.x), mid = at.add(out.scale(r));
            body(InkShapes.SHEET, LUMP, PLAIN, pane).at(mid.add(0, high / 2, 0)).facing(out).size(r, high / 2, 1).p(0, 0, 0, 0).solid(0.34f).life(1, broken).seed(seed + i).bothSides();
            Vec3 corner = mid.add(side.scale(r));
            Body post = body(InkShapes.CUBE, LUMP, PLAIN, frame).at(corner.add(0, high / 2, 0));
            post.size(e, high / 2, e).life(1, broken).ink(e).seed(seed + i);
            for (int k = 0; k < 2; k++) { // its top and bottom edge
                body(InkShapes.CUBE, LUMP, PLAIN, frame).at(mid.add(0, k * high, 0)).facing(out).size(r, e, e).life(1, broken).ink(e).seed(seed + i + k * 4);
            }
            for (int k = 0; k < 3; k++) { // light climbing the wall
                float f = (age / 26f + k / 3f + hash(seed + i) * 0.3f) % 1f;
                body(InkShapes.CUBE, LUMP, PLAIN, frame).at(mid.add(0, f * high, 0)).facing(out).size(r, e * 0.8f * (1 - f), e * 0.3f).life(1, broken).solid(0.4f).seed(seed + k);
            }
            body(InkShapes.FLAME_ROW, FLAMES, com.noirm.client.ink.InkPass.AURA, t).at(mid).facing(out).size(r, 1, 0.2f).p(0.2f + r * 0.03f, 1.4f, 0.2f, 1.6f).life(up, Math.max(broken, 0.3f)).seed(seed + i * 3);
            if (writing) {
                int n = Math.max(2, Math.round(r / 0.9f));
                for (int k = 0; k < n; k++) {
                    double x = ((k + 0.5) / n * 2 - 1) * r;
                    body(InkShapes.SHEET, LUMP, SEAL, written(t)).at(mid.add(side.scale(x)).add(out.scale(0.03)).add(0, high * 0.5, 0)).facing(out).turn(0, 0, Mth.HALF_PI).size(0.42f, r / n, 1).life(1, broken).picture(STRIP).seed(seed + k).bothSides();
                }
            }
        }
        body(InkShapes.SHEET, LUMP, PLAIN, pane).at(at.add(0, high, 0)).turn(Mth.HALF_PI, 0, 0).size(r, r, 1).p(0, 0, 0, 0).solid(0.28f).life(1, broken).seed(seed + 9).bothSides();
        if (age < 16) {
            dust(at, r * 1.1f, age, 16, seed, 0.6f);
        }
    }

    private static void script(InkTones t, Vec3 at, Vec3 to, float s, boolean inward, int arms, float age, float life, float seed, Minecraft mc) {
        Vec3 way = flat(to.subtract(at));
        float len = (float) to.subtract(at).horizontalDistance(), part = s * 2, out = ease(age / Math.min(life * 0.4f, 4 + len)), gone = smooth(life * 0.7f, life, age);
        int n = Math.max(1, Math.round(len / part));
        for (int j = 0; j < Math.max(1, arms); j++) {
            Vec3 d = way.yRot(j * Mth.TWO_PI / Math.max(1, arms));
            for (int i = 0; i < n; i++) {
                float k = (i + 0.5f) / n;
                if (inward ? 1 - k > out || k > 1 - gone : k > out || k < gone) {
                    continue;
                }
                Vec3 p = at.add(d.scale(k * len + (arms > 1 ? s : 0)));
                body(InkShapes.SHEET, LUMP, SEAL, written(t)).at(p.x, floor(mc, p.x, p.y, p.z) + 0.05, p.z).facing(d).turn(Mth.HALF_PI, 0, 0).size(s, len / n / 2, 1).picture(STRIP).seed(seed + i).bothSides();
            }
        }
    }

    // ------------------------------------------------------------------ black orbs

    private static void orbs(Vec3 at, Entity body, float r, int n, float age, float broken, float seed) {
        Vec3 ahead = body == null ? new Vec3(0, 0, 1) : way(body, 1), side = new Vec3(ahead.z, 0, -ahead.x);
        float h = body == null ? 1.8f : body.getBbHeight();
        for (int i = 0; i < n; i++) {
            float g = i * Mth.TWO_PI / n + Mth.HALF_PI, up = ease((age - i) / 7f) * (1 - broken), bob = 0.05f * Mth.sin(age * 0.11f + i * 1.7f);
            Vec3 p = at.add(ahead.scale(-0.62 - 0.05 * Mth.sin(age * 0.07f + i))).add(side.scale(Mth.cos(g) * r * up)).add(0, h * 0.62 + Mth.sin(g) * r * up + bob, 0);
            orb(p, 0.145f * up, seed + i, 0.026f);
        }
    }

    /** One black orb: nothing in it but a thin edge of light. */
    static void orb(Vec3 at, float r, float seed, float line) {
        if (r > 0.01f) {
            body(r > 0.5f ? InkShapes.BIG_BALL : InkShapes.BALL, LUMP, SHADOW, BLACK).at(at).size(r).ink(line).seed(seed);
            body(InkShapes.BALL, LUMP, PLAIN, new InkTones(0xFFFFFF, 0xFFFFFF, 0xD8D4F0, 0xD8D4F0, 0)).at(at.add(InkPass.eye().subtract(at).normalize().scale(r * 0.9)).add(-r * 0.25, r * 0.36, 0)).size(r * 0.13f).seed(seed);
        }
    }

    // ------------------------------------------------------------------ the spiralling sphere

    /** Chakra that turns every way at once inside a clear shell: a white heart, bands wound round it at all angles, strokes thrown off its rim. */
    static void rasengan(InkTones t, Vec3 at, float r, float loose, float age, float broken, float seed) {
        if (r < 0.02f) {
            return;
        }
        float shake = loose * 0.22f * r;
        Vec3 c = at.add((hash(seed + (int) age) - 0.5) * shake * 2, (hash(seed + 3 + (int) age) - 0.5) * shake * 2, (hash(seed + 7 + (int) age) - 0.5) * shake * 2);
        InkTones white = new InkTones(0xFFFFFF, 0xFFFFFF, t.core(), t.light(), t.mid());
        body(InkShapes.BIG_BALL, LUMP, PLAIN, white).at(c).size(r * 0.5f).p(0.1f + loose * 0.2f, 3, 9, 0).life(1, broken).seed(seed);
        body(InkShapes.BIG_BALL, LUMP, CHAKRA, t).at(c).turn(0, age * 0.9f, 0).size(r).p(0.03f + loose * 0.2f, 2.4f, 8, 0).solid(0.42f).life(1, broken).ink(Math.min(INK, r * 0.12f)).seed(seed).bothSides();
        for (int j = 0; j < 5; j++) { // the bands
            float tilt = j * 0.63f + 0.2f, spin = age * (1.15f + 0.17f * j) * (j % 2 == 0 ? 1 : -1);
            Vec3 x = new Vec3(Mth.cos(j * 1.3f), 0, Mth.sin(j * 1.3f)), y = x.cross(UP).scale(Mth.sin(tilt)).add(0, Mth.cos(tilt), 0).normalize();
            Body b = body(InkShapes.TUBE, SPINE, PLAIN, white);
            for (int i = 0; i < 12; i++) {
                float k = i / 11f, g = spin + k * 3.6f, far = r * (0.62f + 0.4f * k) * (1 + loose * 0.35f * Mth.sin(age * 1.3f + j * 2 + k * 4));
                Vec3 p = c.add(x.scale(Mth.cos(g) * far)).add(y.scale(Mth.sin(g) * far));
                b.spine(i, p.x, p.y, p.z, r * 0.075f * Mth.sin((k * 0.92f + 0.04f) * Mth.PI));
            }
            b.size(1, 1, r * 4).p(0, 1, 0, 0).life(1, broken).ink(Math.min(0.03f, r * 0.05f)).seed(seed + j);
        }
        body(InkShapes.LINES, LINES, STROKE, t).at(c).turn(age * 0.2f, 0, 0.5f).size(1, r * 0.4f, 1).p(r * (1.25f + loose * 0.5f), 1, 0.012f + r * 0.035f, 1.6f).q(3, 0, 0, 0).life(age / 6f % 1, 0).seed(seed + (int) (age / 6));
        body(InkShapes.LINES, LINES, STROKE, t).at(c).turn(1.2f, age * 0.3f, 0).size(1, r * 0.4f, 1).p(r * 1.2f, 1, 0.01f + r * 0.03f, 1.6f).q(3, 0, 0, 0).life((age / 5f + 0.4f) % 1, 0).seed(seed + 40 + (int) (age / 5));
    }

    /** Wind and grit wound round somebody who spins on their way. */
    private static void corkscrew(InkTones t, int stuff, Vec3 at, Vec3 way, float r, float len, float age, float broken, float seed) {
        int what = stuff == LIGHTNING ? WIND : stuff == STONE ? SAND : stuff;
        Vec3 dir = way.normalize(), from = at.subtract(dir.scale(len * 0.72));
        for (int i = 0; i < 2; i++) { // the drill's own point goes ahead, so the funnel stands open behind
            body(InkShapes.WHIRL, WHIRL, what, t).at(at.add(dir.scale(len * 0.5))).facing(dir.scale(-1)).turn(Mth.HALF_PI, 0, 0).size(r * (i == 0 ? 1 : 0.7f), len * (i == 0 ? 1.1f : 1.25f), r * (i == 0 ? 1 : 0.7f)).p(1, 3.2f + i, 0.1f, 0.05f).life(1, Math.max(broken, i == 0 ? 0.25f : 0)).ink(i == 0 ? 0.035f : 0).seed(seed + i * 5).bothSides();
        }
        Vec3 side = dir.cross(UP);
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(dir);
        for (int j = 0; j < 3; j++) { // long cuts wound round it
            Body b = body(InkShapes.TUBE, SPINE, PLAIN, new InkTones(0xFFFFFF, 0xFFFFFF, t.core(), t.light(), t.ink()));
            for (int i = 0; i < 12; i++) {
                float k = i / 11f, g = j * 2.094f + age * 1.5f - k * 6.5f, far = r * (0.08f + 0.95f * k);
                Vec3 p = at.add(dir.scale(len * (0.5 - k * 1.05))).add(side.scale(Mth.cos(g) * far)).add(up.scale(Mth.sin(g) * far));
                b.spine(i, p.x, p.y, p.z, 0.055f * r * (1 + k) * (1 - 0.8f * k * k));
            }
            b.size(1, 1, len * 2).p(0, 1, 0, 0).life(1, broken).ink(0.025f).seed(seed + j);
        }
        body(InkShapes.LINES, LINES, STROKE, t).at(from).facing(way.scale(-1)).p(r * 1.1f, len * 0.6f, 0.03f, len * 1.4f).life(age / 7f % 1, 0).seed(seed + (int) (age / 7));
    }

    // ------------------------------------------------------------------ wings, fire, beasts

    private static void wings(InkTones t, Vec3 at, Entity body, float s, float age, float broken, float seed) {
        Vec3 ahead = body == null ? new Vec3(0, 0, 1) : way(body, 1);
        float h = body == null ? 1.8f : body.getBbHeight(), open = ease(age / 14f), beat = 0.32f * Mth.sin(age * 0.33f) + 0.25f;
        Vec3 back = at.add(ahead.scale(-0.3)).add(0, h * 0.68, 0);
        InkTones film = new InkTones(t.light(), t.light(), t.mid(), t.mid(), t.ink()), rim = new InkTones(t.mid(), t.mid(), t.dark(), t.dark(), t.ink());
        float[][] scallops = {{1.12f, 0.8f}, {0.86f, 1}, {0.58f, 0.98f}, {0.3f, 0.82f}, {0.06f, 0.6f}, {-0.3f, 0.5f}, {-0.58f, 0.64f}, {-0.86f, 0.7f}, {-1.12f, 0.58f}};
        for (int c = -1; c <= 1; c += 2) {
            for (int i = 0; i < scallops.length; i++) { // each a long petal out of the shoulder; together they are the wing
                float len = s * scallops[i][1] * open, turn = c * (scallops[i][0] - Mth.HALF_PI);
                for (int j = 0; j < 2; j++) {
                    Body b = body(InkShapes.BALL, LUMP, PLAIN, j == 0 ? rim : film).at(back).facing(ahead.scale(-1));
                    b.place.rotateY(c * (0.2f + beat)).rotateZ(turn).translate(0, len * 0.52f, 0.008f * j + 0.002f * i);
                    b.size(len * (j == 0 ? 0.2f : 0.15f), len * (j == 0 ? 0.52f : 0.47f), 0.012f).p(0.02f, 2, 0.6f, 0).solid(j == 0 ? 0.85f : 0.6f).life(1, broken).ink(j == 0 ? 0.03f : 0).seed(seed + i);
                }
                Body vein = body(InkShapes.ONE_CRYSTAL, LUMP, PLAIN, t).at(back).facing(ahead.scale(-1));
                vein.place.rotateY(c * (0.2f + beat)).rotateZ(turn).translate(0, 0, 0.03f);
                vein.size(0.028f * s, len * 0.96f, 0.012f).life(1, broken).seed(seed + i);
            }
        }
        body(InkShapes.LINES, LINES, STROKE, t).at(back.add(0, -0.4, 0)).p(s * 0.8f, 0.5f, 0.014f, 1.3f).q(2, 0, 0, 0).life(age / 14f % 1, 0).seed(seed + (int) (age / 14));
    }

    /** Thousands of them round one body: ropes of insects crossing each other and single ones in the air. */
    static void swarm(InkTones t, Vec3 at, float r, float h, float age, float broken, float seed) {
        float up = ease(age / 10f);
        for (int i = 0; i < 11; i++) {
            float lean = (hash(seed + i) - 0.5f) * 1.5f, turn = seed + i * 0.9f + age * (0.16f + 0.05f * hash(seed + i * 3)) * (i % 2 == 0 ? 1 : -1), far = r * (0.5f + 0.4f * hash(seed + i * 7)), high = h * ((i + 0.5f) / 11 * 1.9f - 0.9f);
            Body b = body(InkShapes.TUBE, SPINE, SAND, t);
            for (int k = 0; k < 12; k++) {
                float f = k / 11f, g = turn + f * 4.4f, y = high + Mth.sin(g + i) * lean * far * 0.6f + Mth.sin(f * 9 + age * 0.4f) * 0.06f;
                b.spine(k, (float) at.x + Mth.cos(g) * far * up, (float) at.y + y * up, (float) at.z + Mth.sin(g) * far * up, Math.min(0.2f, r * 0.13f) * Mth.sin(Mth.PI * (0.06f + 0.88f * f)) * (0.8f + 0.4f * Mth.sin(f * 14 - age)));
            }
            b.size(1, 1, far * 4.4f).p(0, 1, 0.3f, 3).life(1, broken).ink(INK * 0.7f).seed(seed + i);
        }
        int n = Math.min(60, 26 + Math.round(r * 14));
        for (int i = 0; i < n; i++) {
            float g = seed + i * 2.399f + age * (0.12f + 0.16f * hash(seed + i)), far = r * (0.5f + 0.75f * hash(seed + i * 5)), y = h * (hash(seed + i * 11) * 2 - 1) * 1.05f + 0.12f * Mth.sin(age * 0.5f + i);
            body(InkShapes.BALL, LUMP, SAND, t).at(at.x + Mth.cos(g) * far * up, at.y + y * up, at.z + Mth.sin(g) * far * up).turn(0, -g, 0).size(0.035f, 0.03f, 0.055f).life(1, broken).ink(0.014f).seed(seed + i);
        }
    }

    /** Tongues of flame standing open like a peacock's tail. */
    private static void fan(InkTones t, int stuff, Vec3 at, Vec3 way, float s, float age, float broken, float seed) {
        for (int j = 0; j < 2; j++) {
            int n = j == 0 ? 11 : 8;
            for (int i = 0; i < n; i++) {
                float g = ((i + 0.5f) / n - 0.5f) * 3.5f, up = ease((age - Math.abs(i - n / 2f) * 0.5f) / 5f), len = s * (j == 0 ? 1 : 0.66f) * (0.86f + 0.14f * Mth.sin(age * 0.8f + i * 2));
                Vec3 ahead = way.normalize(), side = ahead.cross(UP).normalize(), d = UP.scale(Mth.cos(g)).add(side.scale(Mth.sin(g))).add(ahead.scale(j * 0.2)).normalize();
                Body b = body(InkShapes.TUBE, SPINE, stuff, t);
                for (int k = 0; k < 12; k++) {
                    float f = k / 11f, wave = Mth.sin(f * 5 - age * 0.9f + i) * 0.09f * f * s;
                    Vec3 p = at.add(d.scale(0.2 + f * len * up)).add(d.cross(ahead).scale(wave)).add(ahead.scale(-0.25 * f * f * s));
                    b.spine(k, p.x, p.y, p.z, s * (j == 0 ? 0.13f : 0.1f) * (float) Math.pow(Math.max(0, Mth.sin((f * 0.86f + 0.14f) * Mth.PI)), 0.7f) * up);
                }
                b.size(1, 1, len * 1.4f).p(0, 1, 0.2f, 9).life(1, broken).ink(j == 0 ? 0.05f : 0.02f).seed(seed + i + j * 20);
            }
        }
    }

    /** Air struck so hard that it has a face. */
    private static void tiger(InkTones t, Vec3 at, Vec3 to, float s, float age, float life, float seed) {
        float u = Mth.clamp(age / (life * 0.7f), 0, 1);
        Vec3 way = to.subtract(at);
        tigerHead(t, at.lerp(to, u), way.normalize(), s * (0.45f + 0.55f * ease(u * 2)), Math.min((float) way.length() * u, s * 3.4f), 0.35f + 0.65f * smooth(0.15f, 0.6f, u), smooth(life * 0.7f, life, age), age, seed);
    }

    /** {@code back}: how long a neck of torn air it pulls behind it. */
    static void tigerHead(InkTones t, Vec3 p, Vec3 dir, float grown, float back, float open, float gone, float age, float seed) {
        InkHeads.hound(b -> b.at(p).facing(dir), CHAKRA, t, InkLooks.BONE, InkLooks.EYES, grown, open, true, INK, gone, seed);
        for (int i = 0; i < 6; i++) { // stripes over its brow and cheeks
            float x = (i % 2 * 2 - 1) * (0.2f + 0.16f * (i / 2)), z = 0.1f - 0.26f * (i / 2);
            Body b = body(InkShapes.ONE_CRYSTAL, LUMP, SHADOW, BLACK).at(p).facing(dir);
            b.place.translate(x * grown, (0.5f - 0.1f * (i / 2)) * grown, z * grown).rotateZ((i % 2 * 2 - 1) * -0.9f).rotateX(0.3f);
            b.size(grown * 0.12f, grown * 0.42f, grown * 0.08f).life(1, gone).seed(seed + i);
        }
        Body neck = body(InkShapes.TUBE, SPINE, WIND, t);
        for (int i = 0; i < 12; i++) {
            float k = i / 11f;
            Vec3 q = p.subtract(dir.scale(back * (1 - k)));
            neck.spine(i, q.x, q.y, q.z, grown * (0.12f + 0.6f * k) * (0.9f + 0.14f * Mth.sin(k * 9 - age)));
        }
        neck.size(1, 1, back).p(0, 1, 0.25f, 9).life(1, Math.max(0.15f, gone)).ink(0.04f).seed(seed);
        body(InkShapes.MANY_LINES, LINES, STROKE, t).at(p.subtract(dir.scale(back * 0.4))).facing(dir.scale(-1)).p(grown * 1.5f, grown * 2, 0.05f + grown * 0.02f, grown * 5).life(age / 8f, 0).seed(seed);
        for (int i = 0; i < 3; i++) {
            float k = (age / 9f + i / 3f) % 1f;
            Body b = body(InkShapes.RING, LUMP, WIND, t).at(p.subtract(dir.scale(k * back))).facing(dir);
            b.place.rotateX(Mth.HALF_PI);
            b.size(grown * (0.9f + 0.8f * k), grown * 0.3f, grown * (0.9f + 0.8f * k)).p(0.05f, 3.4f, 4, 0).life(1, Math.max(gone, k)).seed(seed + i).bothSides();
        }
    }

    // ------------------------------------------------------------------ out of the ground

    /** Wet flesh: a floor that heaves, folds swelling up round it, their tops curling inward. */
    private static void gullet(InkTones t, int stuff, Vec3 at, float r, float h, float age, float broken, float seed) {
        float up = ease(age / 12f) * (1 - broken);
        body(InkShapes.DOME, LUMP, stuff, t).at(at.x, at.y - 0.05, at.z).size(r * 1.05f * ease(age / 8f), 0.16f + 0.05f * Mth.sin(age * 0.2f), r * 1.05f * ease(age / 8f)).p(0.16f, 1.7f, 0.5f, 0).life(1, broken).ink(0.03f).seed(seed);
        int n = Mth.clamp(Math.round(r * 3.2f), 9, 20);
        for (int i = 0; i < n; i++) {
            float g = seed + i * Mth.TWO_PI / n, beat = 0.06f * Mth.sin(age * 0.24f + i * 0.9f), high = h * (0.75f + 0.45f * hash(seed + i * 3)) * up, thick = r * Mth.PI / n * (1.05f + beat);
            Body b = body(InkShapes.TUBE, SPINE, stuff, t);
            for (int k = 0; k < 12; k++) {
                float f = k / 11f, out = r * (1.02f - 0.34f * f * f + 0.05f * Mth.sin(f * 6 + i));
                b.spine(k, at.x + Mth.cos(g + 0.12f * f) * out, at.y - 0.3 + Mth.sin(f * 1.35f) / 0.976f * (high + 0.3), at.z + Mth.sin(g + 0.12f * f) * out, thick * (1.15f - 0.75f * f * f));
            }
            b.size(1, 1, h * 1.6f).p(0, 1, 0.17f, 0.6f).life(1, broken).ink(INK).seed(seed + i * 3);
        }
        for (int i = 0; i < 7; i++) { // small wet lumps on the floor
            float g = seed + i * 2.4f, far = r * 0.8f * Mth.sqrt((i + 0.5f) / 7), big = r * 0.09f * (1 + 0.3f * Mth.sin(age * 0.3f + i));
            body(InkShapes.BALL, LUMP, stuff, t).at(at.x + Mth.cos(g) * far, at.y + 0.06, at.z + Mth.sin(g) * far).size(big * up, big * 0.7f * up, big * up).p(0.1f, 2, 1, 0).life(1, broken).ink(0.025f).seed(seed + i);
        }
    }

    /** A plain coffin of old boards comes up through the ground; its lid slides off and falls. */
    private static void coffin(Vec3 at, Vec3 way, float h, float age, float life, float seed) {
        float up = ease(age / 12f), sink = smooth(life - 14, life, age), w = h * 0.24f, d = h * 0.17f, slide = smooth(16, 25, age);
        double y = at.y - h * (1 - up) - h * sink * 1.1;
        Vec3 face = flat(way);
        for (int i = 0; i < 5; i++) { // back, two sides, head, foot
            Body b = body(InkShapes.CUBE, LUMP, WOOD, PLANKS).at(at.x, y + h / 2, at.z).facing(face);
            b.place.translate(i == 1 ? -w : i == 2 ? w : 0, i == 3 ? h * 0.48f : i == 4 ? -h * 0.48f : 0, i == 0 ? -d : 0);
            b.size(i == 1 || i == 2 ? 0.05f : w, i == 3 || i == 4 ? 0.05f : h * 0.5f, i == 0 ? 0.05f : d).p(0.012f, 3, 0, 0).ink(0.045f).seed(seed + i);
        }
        Body dark = body(InkShapes.CUBE, LUMP, SHADOW, BLACK).at(at.x, y + h / 2, at.z).facing(face);
        dark.place.translate(0, 0, -d * 0.86f);
        dark.size(w * 0.95f, h * 0.47f, 0.03f).seed(seed);
        if (sink <= 0 || slide < 1) {
            Body lid = body(InkShapes.CUBE, LUMP, WOOD, PLANKS).at(at.x, y + h / 2, at.z).facing(face);
            lid.place.translate(w * 1.5f * slide, 0, d + 0.05f).translate(0, -h / 2, 0).rotateX(slide * slide * 1.2f).translate(0, h / 2, 0).rotateZ(-0.12f * slide);
            lid.size(w * 1.08f, h * 0.52f, 0.055f).p(0.012f, 3, 0, 0).life(1, sink).ink(0.045f).seed(seed + 9);
            Body paper = body(InkShapes.SHEET, LUMP, SEAL, new InkTones(0x181014, 0x181014, 0x181014, 0, 0)).at(at.x, y + h / 2, at.z).facing(face);
            paper.place.translate(w * 1.5f * slide, 0, d + 0.05f).translate(0, -h / 2, 0).rotateX(slide * slide * 1.2f).translate(0, h / 2, 0.06f).rotateZ(-0.12f * slide);
            paper.size(w * 0.55f, h * 0.36f, 1).life(1, sink).picture(STRIP).seed(seed).bothSides();
        }
        if (age < 20) {
            dust(at, h * 0.6f, age, 20, seed, 0.9f);
        }
    }

    /** Thick mud, turning slowly inward, bubbles swelling out of it. */
    private static void mire(InkTones t, int stuff, Vec3 at, float r, float age, float broken, float seed) {
        float out = ease(age / 12f);
        body(InkShapes.DOME, LUMP, stuff, t).at(at.x, at.y - 0.03, at.z).turn(0, -age * 0.012f, 0).size(r * out, 0.12f + r * 0.012f, r * out).p(0.13f, 1.5f, 0.6f, 0).life(1, broken).ink(0.035f).seed(seed);
        for (int j = 0; j < 3; j++) { // folds drawn round into its middle
            Body b = body(InkShapes.TUBE, SPINE, stuff, t);
            for (int i = 0; i < 12; i++) {
                float k = i / 11f, g = seed + j * 2.094f + k * 2.6f - age * 0.03f, far = r * out * (0.92f - 0.8f * k);
                b.spine(i, at.x + Mth.cos(g) * far, at.y + 0.13 + 0.02 * Mth.sin(age * 0.2f + k * 5), at.z + Mth.sin(g) * far, r * 0.045f * Mth.sin((k * 0.9f + 0.05f) * Mth.PI) + 0.03f);
            }
            b.size(1, 1, r * 2.4f).p(0, 1, 0.25f, 0.8f).life(1, broken).ink(0.03f).seed(seed + j);
        }
        int n = Mth.clamp(Math.round(r * 2.2f), 5, 16);
        for (int i = 0; i < n; i++) {
            float cyc = age / (18f + 10 * hash(seed + i)) + hash(seed + i * 2), f = cyc % 1f, k = seed + i * 3 + (int) cyc * 5.7f, g = hash(k) * Mth.TWO_PI, far = r * out * 0.88f * Mth.sqrt(hash(k + 1)), big = (0.12f + 0.2f * hash(k + 2)) * (0.5f + 0.05f * r) * ease(f * 1.6f);
            body(InkShapes.BALL, LUMP, stuff, t).at(at.x + Mth.cos(g) * far, at.y + 0.1 + big * 0.25, at.z + Mth.sin(g) * far).size(big * (1 + smooth(0.85f, 1, f) * 0.5f), big * 0.8f, big * (1 + smooth(0.85f, 1, f) * 0.5f)).p(0.05f, 2, 0, 0).life(1, Math.max(broken, smooth(0.85f, 1, f))).ink(0.025f).seed(k);
        }
    }

    // ------------------------------------------------------------------ force

    /** Nothing to see but what it does: a clear skin of air bursting outward, rings, strokes, the ground's dust and stones running before it. */
    private static void push(InkTones t, Vec3 at, float s, float u, float age, float seed) {
        float r = s * ease(u * 1.3f), gone = smooth(0.25f, 0.85f, u);
        body(InkShapes.BIG_BALL, LUMP, WIND, t).at(at).size(r).p(0.04f, 1.2f, 3, 0).solid(0.3f).life(1, Math.max(0.15f, gone)).ink(INK).seed(seed).bothSides();
        for (int i = 0; i < 3; i++) {
            body(InkShapes.RING, LUMP, WIND, t).at(at).turn(0.5f + i * 1.1f, i * 2.1f, 0).size(r * (0.95f - 0.18f * i), s * 0.16f, r * (0.95f - 0.18f * i)).p(0.05f, 3.4f, 4, 0).life(1, gone).seed(seed + i).bothSides();
        }
        body(InkShapes.MANY_LINES, LINES, STROKE, t).at(at).p(s * 1.25f, s * 0.8f, 0.04f + s * 0.02f, 0).q(1, 0.6f, 0, 0).life(age / 9f, 0).ink(0.014f).seed(seed);
    }

    private static void streak(InkTones t, Vec3 at, Vec3 to, float s, float age, float life, float seed) {
        Vec3 way = to.subtract(at);
        float len = (float) way.length(), k = Mth.clamp(age / life, 0, 1);
        Vec3 dir = way.normalize(), side = dir.cross(UP);
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(dir);
        for (int i = 0; i < 15; i++) {
            float g = hash(seed + i) * Mth.TWO_PI, far = s * (0.15f + 0.85f * hash(seed + i * 3.3f)), from = smooth(0.1f + 0.5f * hash(seed + i * 5), 1, k), start = Math.max(from, 0.35f * hash(seed + i * 7)), stop = 1 - 0.22f * hash(seed + i * 11);
            if (start >= stop) {
                continue;
            }
            Vec3 off = side.scale(Mth.cos(g) * far * 0.7).add(up.scale(Mth.sin(g) * far)), a = at.add(way.scale(start)).add(off), b = at.add(way.scale(stop)).add(off.scale(0.7));
            Body q = body(InkShapes.ONE_CRYSTAL, LUMP, PLAIN, t).at(b).facing(dir.scale(-1)).turn(Mth.HALF_PI, 0, 0);
            float thick = s * (0.035f + 0.05f * hash(seed + i * 13)) * (1 - 0.7f * k);
            q.size(thick, (float) a.distanceTo(b), thick).ink(0.012f).seed(seed + i);
        }
        dust(at, s * 1.1f, age, 14, seed, 0.8f);
    }
}
