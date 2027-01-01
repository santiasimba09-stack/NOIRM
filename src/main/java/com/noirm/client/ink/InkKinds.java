package com.noirm.client.ink;

import com.noirm.client.vfx.Chakra;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import static com.noirm.client.ink.InkPass.*;

/**
 * How each {@link com.noirm.vfx.ink.InkKind} is drawn: which bodies, how they grow, how they come apart. Ages are in ticks. Everything
 * strikes fast, holds a moment and breaks up; nothing fades (docs/WAVE_CHAKRA_LOOKS.md, "Timing").
 */
final class InkKinds {
    /** The ink line round big bodies, in blocks at most. */
    static final float INK = 0.075f;

    private InkKinds() {}

    static InkTones tones(Ink ask) {
        InkTones t = InkLooks.tones(ask.look);
        if (ask.look == InkLook.COLOR) {
            return ask.kind == com.noirm.vfx.ink.InkKind.PUFF || ask.kind == com.noirm.vfx.ink.InkKind.SKIRT ? InkLooks.smoke(ask.edge) : InkAura.of(ask.edge);
        }
        if (ask.look == InkLook.HAIR) {
            Minecraft mc = Minecraft.getInstance();
            int hair = mc.level == null ? 0 : com.noirm.client.HairLayer.colour(InkWorld.body(ask.on));
            if (hair == 0) {
                return t;
            }
            hair &= 0xFFFFFF;
            return new InkTones(com.noirm.client.vfx.Chakra.lerp(hair, 0xFFFFFF, 0.42f), com.noirm.client.vfx.Chakra.lerp(hair, 0xFFFFFF, 0.2f), hair, com.noirm.client.vfx.Chakra.lerp(hair, 0x000000, 0.45f), com.noirm.client.vfx.Chakra.lerp(hair, 0x000000, 0.82f));
        }
        if (ask.look == InkLook.EARTH) {
            t = ground(ask.at, t);
        }
        return t.edged(ask.edge, 0.55f);
    }

    /** Stone takes the colour of the ground it comes out of. */
    static InkTones ground(Vec3 at, InkTones otherwise) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return otherwise;
        }
        if (InkWorld.stage != null) {
            return otherwise;
        }
        BlockPos.MutableBlockPos p = BlockPos.containing(at.x, at.y + 0.2, at.z).mutable();
        for (int i = 0; i < 6; i++) {
            BlockState b = mc.level.getBlockState(p);
            int c = b.isAir() || b.getFluidState().isSource() || b.is(net.minecraft.tags.BlockTags.LEAVES) || b.getCollisionShape(mc.level, p).isEmpty() ? 0 : b.getMapColor(mc.level, p).col;
            if (c != 0) {
                if (b.is(net.minecraft.tags.BlockTags.DIRT)) {
                    c = 0x80603E; // under the grass is earth
                }
                return new InkTones(Chakra.lerp(c, 0xFFF4DC, 0.55f), Chakra.lerp(c, 0xFFF0D8, 0.18f), Chakra.lerp(c, 0x201408, 0.22f), Chakra.lerp(c, 0x100A04, 0.55f), Chakra.lerp(c, 0x000000, 0.86f));
            }
            p.move(0, -1, 0);
        }
        return otherwise;
    }

    /** How long a kept one takes to go once nobody asks for it any more. */
    static int ending(InkWorld.Fx fx) {
        return switch (fx.ask.kind) {
            case JET -> 11;
            case BEAM -> 5;
            case CUBE -> 16;
            case WHIRL, FLAMES, FLAME_ROW, FLAME_RING, DOME, POOL, HOOP, SPIRAL -> 12;
            case MIST -> 40;
            case ROOT, RIBS -> 22;
            case THUNDERHEAD, ENCASE, COIL, HAND, MASS -> 14;
            case ARM, SURGE, GULLET, MIRE, BARRIER -> 14;
            case SHADOW, GRIP, WINGS, MARK, COAT, NECK -> 10;
            case CLASH, ECLIPSE -> 5;
            case VEIL -> 1;
            default -> 7;
        };
    }

    static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    static float smooth(float a, float b, float t) {
        t = Mth.clamp((t - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static boolean burns(int stuff) {
        return stuff == FIRE || stuff == BLACK_FIRE;
    }

    static void draw(InkWorld.Fx fx, Vec3 at, Vec3 to, float age, float end, Minecraft mc) {
        Ink a = fx.ask;
        InkTones t = fx.tones;
        int stuff = InkLooks.stuff(a.look);
        float s = a.size, w = a.wide, seed = a.seed * 0.37f % 97f, life = Math.max(1, a.life);
        float u = Mth.clamp(age / life, 0, 1);
        switch (a.kind) {
            case BLAST -> blast(a, t, stuff, at, s, age, life, seed);
            case FLASH -> flash(t, at, s, age, life, seed);
            case SHOCK -> shock(t, stuff, at, s, age, life, seed);
            case LINES_OUT -> body(InkShapes.MANY_LINES, LINES, STROKE, t).at(at).p(s, s * 0.55f, s * 0.045f, 0).q(1, 1, 0, 0).size(1).life(u, 0).ink(0.012f).seed(seed);
            case LINES_IN -> body(InkShapes.MANY_LINES, LINES, STROKE, t).at(at).p(s, s * 0.4f, s * 0.03f, 0).q(4, 0, 0, 0).life(age / 12f, 0).solid(1).seed(seed);
            case LINES_UP -> body(InkShapes.LINES, LINES, STROKE, t).at(at).p(w * 0.8f, s * 0.5f, 0.012f + s * 0.005f, s).q(2, 0, 0, 0).life(age / 14f, 0).seed(seed);
            case LINES_ROUND -> body(InkShapes.LINES, LINES, STROKE, t).at(at).size(1, s, 1).p(w, 1, 0.03f + s * 0.012f, 1.2f).q(3, 0, 0, 0).life(age / 14f, 0).seed(seed);
            case JET -> jet(a, t, stuff, at, to, s, age, end, seed);
            case BEAM -> beam(a, t, stuff, at, to, s, age, end, seed);
            case WAVE -> wave(a, t, stuff, at, to, s, w, age, life, seed);
            case DRAGON -> flyingBeast(a, t, stuff, at, to, s, age, life, seed, false);
            case SHARK -> flyingBeast(a, t, stuff, at, to, s, age, life, seed, true);
            case WHIRL -> {
                float broken = fx.kept ? end / 12f : smooth(life - 9, life, age);
                if (a.power < 0) { // no funnel: a wall standing round something
                    body(InkShapes.WHIRL, WHIRL, stuff, t).at(at).size(w, s, w).p(0.12f, 0.8f, 0.07f, 0.1f).life(ease(age / 7f), broken).ink(INK).seed(seed).bothSides();
                } else {
                    whirl(t, stuff, at, s, w, age, broken, seed);
                }
            }
            case BLADE -> thrownBlade(t, stuff, at, to, s, w, u, age, seed);
            case SPIKES, SPIKE_RING, SPIKE_LINE -> spikes(a, t, stuff, at, to, s, w, age, life, seed);
            case WALL -> {
                float broken = fx.kept ? end / 7f : smooth(life - 8, life, age);
                body(InkShapes.SLAB_LINE, GROWN, stuff, t).at(at).facing(flat(to.subtract(at))).size(w / 2, 1, 1).p(0.45f, 0.12f, 0, 0).q(0, s, 0, 0).life(age / 9f, broken).ink(INK).seed(seed);
                dust(at, w * 0.6f, age, 20, seed, 0.5f);
            }
            case STONES -> {
                body(InkShapes.STONES, PIECES, STONE, ground(at, t)).at(at).size(s, s * 0.9f, s).p(0.1f + s * 0.055f, 1.7f, s * 1.1f, 0.12f).q(1, 1.4f, 0, 1).life(u, smooth(0.8f, 1, u) * 0.8f).ink(0.03f).seed(seed);
            }
            case PUFF -> puff(t, stuff == SMOKE ? stuff : SMOKE, at, s, age, life, seed, w);
            case SPLASH -> splash(t, stuff, at, s, age, life, seed);
            case FLAMES, FLAME_ROW -> {
                float broken = fx.kept ? end / 12f : smooth(life * 0.7f, life, age), up = ease(age / 5f);
                InkMesh m = a.kind == com.noirm.vfx.ink.InkKind.FLAMES ? InkShapes.FLAMES : InkShapes.FLAME_ROW;
                Body b = body(m, FLAMES, stuff, t).at(at);
                if (a.kind == com.noirm.vfx.ink.InkKind.FLAME_ROW) {
                    b.facing(flat(to.subtract(at))).size(w / 2, 1, 0.5f);
                } else {
                    b.size(s, 1, s);
                }
                float f = a.power > 0 ? a.power : 0.75f + s * 0.12f;
                b.p(f, 1.9f, 0.28f, 1.7f).life(up, broken * 0.9f).ink(s > 2 ? 0.035f : 0).seed(seed);
            }
            case DOME -> {
                float broken = fx.kept ? end / 12f : smooth(life - 8, life, age), up = ease(age / 6f);
                body(InkShapes.DOME, LUMP, stuff, t).at(at).size(s * up, a.power > 0 ? w : s * up, s * up).p(stuff == STONE ? 0.05f : 0.03f, 2.5f, stuff == STONE ? 0 : 3, 0).life(1, broken).ink(INK).seed(seed).bothSides();
                if (a.power <= 0) {
                    dust(at, s, age, 16, seed, 0.6f);
                }
            }
            case BALL -> {
                float broken = fx.kept ? end / 7f : smooth(life - 5, life, age);
                if (a.power > 0) { // one with somebody inside: its wall is clear
                    body(InkShapes.BIG_BALL, LUMP, stuff, t).at(at).size(s).p(0.05f, 1.6f, 2.4f, 0).solid(0.5f).life(1, broken).ink(INK).seed(seed).bothSides();
                } else {
                    ball(t, stuff, at, s, age, broken, seed);
                }
            }
            case CONE -> {
                float broken = fx.kept ? end / 7f : smooth(life - 5, life, age);
                Vec3 way = to.subtract(at);
                float len = (float) way.length();
                body(InkShapes.CONE, LUMP, MUD, t).at(at).facing(way).size(s * ease(age / 4f), s * ease(age / 4f), len).solid(0.3f).life(1, broken).ink(0.05f).seed(seed).bothSides();
                body(InkShapes.LINES, LINES, STROKE, t).at(at.lerp(to, 0.5)).facing(way.scale(-1)).p(s * 0.6f, len * 0.3f, 0.05f, len).life(age / 8f, 0).seed(seed);
            }
            case PANE -> {
                float broken = fx.kept ? end / 7f : smooth(life - 5, life, age), up = ease(age / 8f);
                body(InkShapes.CUBE, LUMP, ICE, t).at(at.x, at.y + s * 0.5f * up, at.z).facing(flat(to.subtract(at))).size(w * 0.5f, s * 0.5f * up, 0.06f).p(0.02f, 2, 0, 0).life(1, broken).ink(0.045f).seed(seed);
            }
            case FIST -> {
                if (stuff == STONE || stuff == WOOD || stuff == LAVA || stuff == METAL || stuff == SAND || a.look == com.noirm.vfx.ink.InkLook.YANG) {
                    stoneFist(t, stuff, at, to.subtract(at), s, fx.kept ? end / 7f : smooth(life - 5, life, age), seed);
                    return;
                }
                Vec3 way = to.subtract(at);
                float broken = fx.kept ? end / 7f : smooth(life - 5, life, age);
                body(InkShapes.BIG_BALL, LUMP, stuff, t).at(at).facing(way).size(s * 0.5f, s * 0.42f, s * 0.44f).p(0.03f, 2, 5, 0).life(1, broken).ink(INK).seed(seed);
                for (int i = 0; i < 4; i++) {
                    Body b = body(InkShapes.BALL, LUMP, stuff, t).at(at).facing(way);
                    b.place.translate((i - 1.5f) * s * 0.23f, s * 0.1f, s * 0.36f);
                    b.size(s * 0.14f, s * 0.27f, s * 0.18f).p(0.02f, 2, 5, 0).life(1, broken).ink(INK).seed(seed + i);
                }
                Body thumb = body(InkShapes.BALL, LUMP, stuff, t).at(at).facing(way);
                thumb.place.translate(-s * 0.12f, -s * 0.22f, s * 0.42f).rotateZ(1.2f);
                thumb.size(s * 0.13f, s * 0.3f, s * 0.14f).p(0.02f, 2, 5, 0).life(1, broken).ink(INK).seed(seed + 9);
                body(InkShapes.LINES, LINES, STROKE, t).at(at).facing(way).p(s * 0.7f, s * 0.9f, 0.03f, s * 2.4f).life(age / 7f, 0).seed(seed);
            }
            case BIRD -> {
                Vec3 way = to.subtract(at);
                InkHeads.bird(b -> b.at(at).facing(way), stuff, t, s, Mth.sin(age * 1.1f + seed) * 0.75f, 0.03f, fx.kept ? end / 7f : smooth(life - 4, life, age), seed);
            }
            case POOL -> {
                float broken = fx.kept ? end / 12f : smooth(life - 12, life, age), out = ease(age / 9f);
                body(InkShapes.DOME, LUMP, stuff, t).at(at.x, at.y - 0.02, at.z).size(s * out, 0.07f + s * 0.02f, s * out).p(0.14f, 2.2f, 0.8f, 0).life(1, broken).ink(0.03f).seed(seed);
            }
            case BOLT -> bolt(t, at, to, s, w, age, life, seed, a.power);
            case FORKS -> {
                int n = Math.max(3, Math.round(w));
                for (int i = 0; i < n; i++) {
                    float g = (i + hash(seed + i) * 0.7f) / n * Mth.TWO_PI, far = s * (0.6f + 0.4f * hash(seed + i * 3.1f));
                    Vec3 foot = at.add(Mth.cos(g) * far, 0.05, Mth.sin(g) * far);
                    bolt(t, at.add(0, 0.1, 0), foot, 0.05f + s * 0.008f, 0.35f + s * 0.06f, age - i % 3, life, seed + i * 5, 0.6f);
                }
            }
            case SEAL -> {
                float broken = fx.kept ? end / 7f : smooth(life - 6, life, age);
                body(InkShapes.DISC, LUMP, SEAL, InkSpirit.written(t)).at(at.x, at.y + 0.04, at.z).turn(0, age * 0.01f, 0).size(s * ease(age / 7f)).life(1, broken).picture(SEALS).seed(seed);
            }
            case PILLAR -> {
                float broken = smooth(life * 0.6f, life, age), up = ease(age / 5f);
                body(InkShapes.WHIRL, WHIRL, stuff == STONE || stuff == LIGHTNING ? CHAKRA : stuff, t).at(at).size(w, s, w).p(0.15f, 0.5f, 0.16f, 0.03f).life(up, broken).ink(INK).seed(seed);
                splash(t, stuff, at, w * 1.7f, age, Math.min(20, life), seed + 3);
            }
            case ARCS -> {
                int step = (int) (age / 2.5f), n = Math.max(2, Math.round(w));
                for (int i = 0; i < n; i++) {
                    float k = seed + step * 13.7f + i * 5.3f, g = hash(k) * Mth.TWO_PI, h = hash(k + 1), l = g + 1.4f + hash(k + 2) * 2.4f, h2 = hash(k + 3);
                    Vec3 p = at.add(Mth.cos(g) * s, h * a.power, Mth.sin(g) * s), q = at.add(Mth.cos(l) * s, h2 * a.power, Mth.sin(l) * s);
                    body(InkShapes.BOLT, BOLT, LIGHTNING, t).at(p).p(0.018f + s * 0.012f, 0.3f + s * 0.18f, 0.4f, 0).q((float) (q.x - p.x), (float) (q.y - p.y), (float) (q.z - p.z), 0.6f).life(1, 0).ink(0.022f).seed(k);
                }
            }
            case HOOP -> {
                float broken = fx.kept ? end / 12f : smooth(life - 6, life, age), up = ease(age / 6f);
                for (int i = 0; i < 12; i++) {
                    double g = i / 11.0 * Math.PI * 1.75 + age * 0.22;
                    double lift = a.power > 0 ? (i / 11.0 - 0.5) * a.power : Math.sin(g * 2 + age * 0.1) * 0.12 * s;
                    spineOf(i == 0 ? (hoop = body(InkShapes.TUBE, SPINE, stuff, t)) : hoop, i, at.add(Math.cos(g) * s, lift, Math.sin(g) * s), w * Mth.sin((i + 0.6f) / 12.2f * Mth.PI) * up);
                }
                hoop.size(1, 1, s * 5).p(0, 1, 0.16f, 5).life(1, broken).ink(0.04f).seed(seed);
            }
            case CUBE -> cube(t, at, s, age, life, seed, fx.kept, end / 16f, a.power);
            case SKIRT -> dust(at, s, age, life, seed, w);
            case SLIVERS -> body(InkShapes.SLIVERS, PIECES, stuff, t).at(at).size(s).p(0.05f + s * 0.05f, 2.4f, s * 0.5f, 0.1f).q(0, 1.6f, 0, 1).life(u, 0).ink(0.02f).seed(seed);
            case CUT -> cut(t, stuff, at, to, s, u, seed);
            case GATHER -> {
                body(InkShapes.MANY_LINES, LINES, STROKE, t).at(at).p(s * 2.2f, s * 0.9f, s * 0.06f, 0).q(4, 0, 0, 0).life(age / 10f, 0).seed(seed);
                ball(t, stuff, at, s * 0.5f * ease(age / Math.max(4, w)) * (1 + 0.08f * Mth.sin(age * 1.9f)), age, fx.kept ? end / 7f : 0, seed);
            }
            case LANCE -> {
                Vec3 way = to.subtract(at), p = at.lerp(to, u);
                InkMesh m = stuff == STONE ? InkShapes.ONE_CRYSTAL : InkShapes.ONE_CRYSTAL;
                Body b = body(m, LUMP, stuff, t).at(p).facing(way).turn(Mth.HALF_PI, 0, 0);
                b.place.translate(0, -s * 0.5f, 0);
                b.size(w * 2.2f, s, w * 2.2f).life(1, smooth(0.92f, 1, u)).ink(INK).seed(seed);
                body(InkShapes.LINES, LINES, STROKE, t).at(p).facing(way).p(w * 1.6f, s, 0.03f, s * 2).life(age / 8f, 0).seed(seed);
            }
            case ARM -> arm(t, stuff, at, to, s, w, age, fx.kept ? end / 14f : smooth(life - 12, life, age), seed);
            case SHADOW -> InkSpirit.shadow(t, at, to, s, age, fx.kept ? end / 10f : smooth(life - 6, life, age), seed, mc);
            case AURA -> {
                if (a.on >= 0 && InkVeil.hides(InkWorld.body(a.on))) {
                    return;
                }
                net.minecraft.world.entity.Entity body = InkWorld.body(a.on);
                float up = ease(age / 8f) * (1 - (fx.kept ? end / 7f : smooth(life - 8, life, age)));
                InkAura.draw(t, at, body == null ? w : body.getBbWidth(), body == null ? 1.8f : body.getBbHeight(), s * up, a.power, seed, body == null ? 0 : Math.round(w) - 1);
            }
            case FLAME_RING -> {
                float broken = fx.kept ? end / 12f : smooth(life * 0.75f, life, age), up = ease(age / 6f);
                for (int i = 0; i < 2; i++) {
                    float r = s * (i == 0 ? 1 : 0.93f);
                    body(InkShapes.FLAME_RING, FLAMES, stuff, t).at(at).turn(0, i * 0.3f, 0).size(r, 1, r).p((a.power > 0 ? a.power : 1) * (i == 0 ? 1 : 0.7f), 1.9f, 0.24f, 1.9f).life(up, broken * 0.95f).ink(i == 0 ? 0.045f : 0).seed(seed + i * 4);
                }
            }
            case NET -> net(t, stuff, at, to, s, w, u, age, smooth(0.9f, 1, u), seed);
            case SPIRAL -> spiral(t, stuff, at, to, s, w, age, fx.kept ? end / 12f : smooth(life - 9, life, age), seed);
            case CRACK -> {
                Vec3 way = to.subtract(at);
                float len = (float) way.horizontalDistance(), out = ease(age / (4 + len * 0.4f)), shut = smooth(life - 8, life, age);
                Vec3 ahead = flat(way), right = new Vec3(-ahead.z, 0, ahead.x);
                int n = Math.max(4, Math.round(len / 2.2f));
                Vec3 last = at;
                float open = (1 - shut) * (1 - shut);
                for (int i = 1; i <= n && (i - 1f) / n < out; i++) { // it runs in jags: dark below, torn slabs standing up along both lips
                    float k = i / (float) n, thin = Mth.sin(Math.min(1, 0.22f + k * 0.92f) * Mth.PI * 0.9f) * 0.75f + 0.25f;
                    Vec3 next = at.add(way.scale(k)).add(right.scale((i % 2 == 0 ? 1 : -1) * w * (0.12 + 0.22 * hash(seed + i)) * (i == n ? 0 : 1)));
                    Vec3 leg = next.subtract(last), mid = last.lerp(next, 0.5), across = new Vec3(-flat(leg).z, 0, flat(leg).x);
                    float half = (float) leg.length() * 0.5f, big = w * 0.5f * thin * ease((out * n - i + 1) * 0.7f);
                    body(InkShapes.DISC, LUMP, SHADOW, InkLooks.tones(InkLook.SHADOW)).at(mid.x, at.y + 0.07 + 0.002 * i, mid.z).facing(leg).size(big * open, 1, half * 1.45f).p(0.05f, 2.6f, 0, 0).life(1, 0).ink(0.05f).seed(seed + i);
                    for (int c = -1; c <= 1; c += 2) {
                        for (int j = 0; j < 3; j++) { // the crust broken off and tipped outward
                            float h = hash(seed + i * 7 + c * 3 + j * 1.7f), up = ease((age - i * 0.8f - j * 0.7f) / 5f) * (0.4f + 0.6f * open), g = half * (0.36f + 0.14f * h);
                            Vec3 foot = mid.add(across.scale(c * (big * open * 0.96 + 0.16 * h))).add(flat(leg).scale((j - 1) * half * 0.72));
                            Body crust = body(InkShapes.CUBE, LUMP, stuff, ground(at, t)).at(foot.x, at.y + (0.1 + 0.16 * h) * up - 0.2 * (1 - up), foot.z).facing(across.scale(c)).turn(-(0.35f + 0.6f * h) * up * thin, (h - 0.5f) * 0.5f, (h - 0.4f) * 0.35f);
                            crust.place.translate(0, 0, w * 0.16f);
                            crust.size(g, 0.12f + 0.1f * h, w * (0.2f + 0.1f * h) * thin).p(0.07f, 2.3f, 0, 0).life(1, 0).ink(INK * 0.8f).seed(seed + i * 5 + c + j * 9);
                        }
                    }
                    last = next;
                }
                dust(at.lerp(to, out), w * 0.8f, age, 16, seed, 0.8f);
            }
            case MIST -> {
                float gone = fx.kept ? end / 40f : smooth(life - 30, life, age), much = a.power > 0 ? a.power : 1;
                int n = Math.max(4, Math.round((6 + s * 1.5f) * much));
                Vec3 eye = InkPass.eye();
                for (int i = 0; i < n; i++) { // bands drifting slowly round, one behind the other
                    float g = i * 2.39996f + seed + age * 0.0022f * (i % 2 == 0 ? 1 : -0.6f), far = s * (float) Math.sqrt((i + 0.4f) / n) * 0.92f, r = s * (0.34f + 0.22f * hash(seed + i)), h = w * (0.6f + 0.7f * hash(seed + i * 2.3f));
                    Vec3 q = at.add(Mth.cos(g) * far, -0.1, Mth.sin(g) * far), to_ = eye.subtract(q);
                    float thick = Math.min(1, Math.max(0, age - i * 1.2f) / 26f) * (1 - gone) * smooth(1.2f, 4.5f, (float) to_.horizontalDistance());
                    if (thick > 0.05f) {
                        Body b = body(InkShapes.SHEET, InkPass.CLOUD, SMOKE, t).at(q);
                        b.place.rotateY((float) Math.atan2(to_.x, to_.z));
                        b.size(r, h * 1.5f, 1).p(r, thick, 3, h).seed(seed + i * 3).bothSides();
                    }
                }
            }
            case SURGE -> {
                Vec3 way = flat(to.subtract(at));
                float broken = fx.kept ? end / 14f : smooth(life - 8, life, age), up = ease(age / 8f);
                body(InkShapes.WAVE, WAVE, stuff, t).at(at).facing(way).size(w / 2, s, s * 0.95f).p(s * 0.05f, 1.1f, s * 0.12f, 1).life(up, broken).ink(INK * 1.4f).seed(seed).bothSides();
                for (int i = -1; i <= 1; i++) {
                    float f = (age / 9f + i * 0.33f + 1) % 1f;
                    Vec3 q = at.add(way.scale(s * 0.55)).add(new Vec3(-way.z, 0, way.x).scale(i * w * 0.3));
                    body(InkShapes.SKIRT, PIECES, stuff, stuff == WATER ? InkLooks.FOAM : t).at(q).size(w * 0.17f, s * 2.2f, s * 0.35f).p(0.12f + s * 0.06f, 1.8f, s * 0.35f, 0.15f).q(0, 0.4f, 0, 1).life(f, broken).seed(seed + i + (int) (age / 9f));
                }
                body(InkShapes.LINES, LINES, STROKE, t).at(at.add(0, s * 0.6, 0)).facing(way.scale(-1)).p(w * 0.5f, s, 0.03f, s * 3).life(age / 8f, 0).seed(seed);
            }
            case STAR -> star(t, at, to, s, age, fx.kept ? end / 7f : smooth(life - 5, life, age), seed);
            case SLICES -> slices(t, stuff, at, s, age, fx.kept ? end / 7f : smooth(life - 5, life, age), seed);
            case HOUND -> hound(t, stuff, at, to, s, age, a.power > 0.5f, fx.kept ? end / 7f : smooth(life - 6, life, age), seed);
            case PRISM -> {
                float up = ease(age / 6f), broken = smooth(life - 8, life, age);
                Body b = body(InkShapes.CUBE, LUMP, stuff, t).at(at.x, at.y - s * 0.5f * (1 - up) * 2 + s * 0.42f, at.z).facing(flat(to.subtract(at))).turn(0.09f, 0, 0);
                b.size(w * 0.5f, s * 0.5f, w * 0.5f).p(0.06f, 2.2f, 0, 0).life(1, broken).ink(INK).seed(seed);
                Body cap = body(InkShapes.CUBE, LUMP, stuff, t).at(at.x, at.y + s * (up * 0.92 - 0.02), at.z).facing(flat(to.subtract(at))).turn(0.09f, 0.35f, 0.05f);
                cap.place.translate(0, 0, s * 0.045f * up);
                cap.size(w * 0.64f, w * 0.3f, w * 0.64f).p(0.08f, 2.2f, 0, 0).life(1, broken).ink(INK).seed(seed + 3);
                body(InkShapes.SLAB_RING, GROWN, stuff, t).at(at).size(w * 0.75f, 1, w * 0.75f).p(0.5f, 0.14f, 0, 0).q(0, w * 0.9f, 0, 0).life(age / 7f, broken).ink(INK).seed(seed);
                dust(at, w * 1.5f, age, 18, seed, 0.8f);
            }
            case SPEAR, ENCASE, COIL, SUN, THUNDERHEAD, RAY, MASS, EFFIGY, SPIDER, ROOT, RIBS, STAKES, HAND, WHALE, CHAIN, UNMAKE, FRAME -> InkKekkei.draw(fx, t, stuff, at, to, age, end, mc);
            case GRIP, NEEDLES, BARRIER, MARK, SCRIPT, ORBS, RASENGAN, CORKSCREW, WINGS, FAN, TIGER, GULLET, COFFIN, MIRE, PUSH, STREAK -> InkSpirit.draw(fx, t, stuff, at, to, age, end, mc);
            case VEIL -> InkVeil.draw(fx, at, age, seed);
            case CLASH, NECK, SPLIT, ECLIPSE -> InkMeet.draw(fx, t, stuff, at, to, age, end, mc);
            case RINGS -> {
                float r = Mth.lerp(ease(u), w, s);
                Body b = body(InkShapes.RING, LUMP, stuff == LIGHTNING || stuff == PLAIN ? WIND : stuff, t).at(at).facing(to.subtract(at));
                b.place.rotateX(Mth.HALF_PI);
                b.size(r, s * 0.3f * (1 - u * 0.6f), r).p(0.05f, 3.4f, 4, 0).life(1, smooth(0.3f, 1, u)).seed(seed).bothSides();
            }
            case DRILL -> {
                Vec3 way = to.subtract(at);
                body(InkShapes.CONE, LUMP, stuff, t).at(at).facing(way).turn(0, 0, age * 1.4f).size(s * 0.6f * ease(u * 3), s * 0.6f * ease(u * 3), s * 2.4f * ease(u * 2)).p(0.12f, 3, 8, 0).life(1, smooth(0.4f, 1, u)).ink(INK).seed(seed).bothSides();
                body(InkShapes.LINES, LINES, STROKE, t).at(at).facing(way).turn(Mth.HALF_PI, 0, 0).size(1, s * 2.4f, 1).p(s * 0.8f, 1, 0.05f, 2.4f).q(3, 0, 0, 0).life(age / 8f, 0).seed(seed);
            }
        }
    }

    /** A fist hewn from rock: forearm, back of the hand, four fingers folded over, the thumb across them. */
    static void stoneFist(InkTones t, int stuff, Vec3 at, Vec3 way, float s, float broken, float seed) {
        // x, y, z, half sizes, turn about x: across the hand, out of its back, along the punch
        float[][] parts = {{0, 0, -1.55f, 0.27f, 0.24f, 1.05f, 0}, {0, 0.02f, -0.68f, 0.34f, 0.29f, 0.2f, 0}, {0, 0.03f, 0, 0.5f, 0.36f, 0.42f, 0},
                {-0.38f, 0.13f, 0.5f, 0.115f, 0.2f, 0.17f, 0.12f}, {-0.13f, 0.15f, 0.54f, 0.118f, 0.21f, 0.18f, 0.12f}, {0.12f, 0.14f, 0.53f, 0.118f, 0.21f, 0.18f, 0.12f}, {0.37f, 0.11f, 0.48f, 0.112f, 0.19f, 0.16f, 0.12f},
                {-0.38f, -0.2f, 0.42f, 0.108f, 0.17f, 0.15f, -0.25f}, {-0.13f, -0.2f, 0.45f, 0.11f, 0.17f, 0.15f, -0.25f}, {0.12f, -0.2f, 0.44f, 0.11f, 0.17f, 0.15f, -0.25f}, {0.37f, -0.2f, 0.4f, 0.105f, 0.16f, 0.14f, -0.25f}, {-0.3f, -0.36f, 0.3f, 0.34f, 0.12f, 0.15f, 0.1f}};
        for (int i = 0; i < parts.length; i++) {
            float[] q = parts[i];
            Body b = body(InkShapes.CUBE, LUMP, stuff, t).at(at).facing(way);
            b.place.translate(q[0] * s, q[1] * s, q[2] * s).rotateX(q[6]).rotateZ((hash(seed + i) - 0.5f) * 0.08f);
            b.size(q[3] * s, q[4] * s, q[5] * s).p(0.03f, 2, 0, 0).life(1, broken).ink(i < 3 ? INK : INK * 0.8f).seed(seed + i * 3);
        }
        body(InkShapes.LINES, LINES, STROKE, t).at(at).facing(way).p(s * 0.7f, s * 0.9f, 0.03f, s * 2.4f).life(broken, 0).seed(seed);
    }

    /** Rasenshuriken: four great blades spinning so fast that a second set blurs behind them, a white ball in the middle, the air torn in rings. */
    private static void star(InkTones t, Vec3 at, Vec3 to, float s, float age, float broken, float seed) {
        Vec3 up = to.subtract(at);
        for (int i = 0; i < 3; i++) {
            Body b = body(InkShapes.STAR, LUMP, i == 0 ? PLAIN : WIND, t).at(at).facing(up);
            b.place.rotateX(Mth.HALF_PI).rotateY(age * 1.25f - i * 0.26f);
            b.size(s * (1 - 0.05f * i), s * (2.6f - 0.7f * i), s * (1 - 0.05f * i)).p(0.01f, 3, 6, 0).life(1, Math.max(broken, i * 0.32f)).ink(i == 0 ? INK * 1.3f : 0).seed(seed + i).bothSides();
        }
        ball(InkLooks.tones(InkLook.CHAKRA), CHAKRA, at, s * 0.2f * (1 + 0.06f * Mth.sin(age * 2.3f)), age, broken, seed);
        for (int i = 0; i < 2; i++) { // the threads winding round the ball
            Body b = body(InkShapes.RING, LUMP, PLAIN, t).at(at).turn(age * (0.7f + 0.2f * i) + i, age * 0.9f + i * 2, 0);
            b.size(s * 0.25f, s * 0.05f, s * 0.25f).p(0.02f, 3, 6, 0).life(1, Math.max(broken, 0.25f)).seed(seed + i).bothSides();
        }
        Body l = body(InkShapes.LINES, LINES, STROKE, t).at(at).facing(up);
        l.place.rotateX(Mth.HALF_PI);
        l.size(1, s * 0.12f, 1).p(s * 1.12f, 1, 0.02f + s * 0.006f, 1.5f).q(3, 0, 0, 0).life(age / 7f, 0).seed(seed);
    }

    /** Where the Rasenshuriken opened: a clear ball with a white heart, full of cuts that change every other tick. */
    private static void slices(InkTones t, int stuff, Vec3 at, float s, float age, float broken, float seed) {
        for (int i = 0; i < 2; i++) { // its skin: two torn shells turning against each other
            body(InkShapes.BIG_BALL, LUMP, i == 0 ? WIND : PLAIN, t).at(at).turn(0.3f * i, age * (i == 0 ? 0.5f : -0.7f), 0.2f).size(s * (1 - 0.06f * i)).p(0.05f, 3.2f, 6, 0).life(1, Math.max(broken, 0.5f + 0.12f * i)).ink(i == 0 ? INK : 0).seed(seed + i * 3).bothSides();
        }
        ball(InkLooks.tones(InkLook.CHAKRA), CHAKRA, at, s * (0.2f + 0.04f * Mth.sin(age * 2.1f)), age, broken, seed);
        for (int i = 0; i < 3; i++) {
            Body b = body(InkShapes.STAR, LUMP, WIND, t).at(at).turn(i * 1.05f + age * 0.05f, age * (0.9f + 0.13f * i), i * 0.8f);
            b.size(s * 0.96f, s * 0.3f, s * 0.96f).p(0.02f, 3, 6, 0).life(1, Math.max(broken, 0.3f)).seed(seed + i).bothSides();
        }
        int step = (int) (age / 1.6f);
        for (int i = 0; i < 22; i++) {
            float k = seed + (step + i % 3) / 3 * 17.3f + i * 4.7f, g = hash(k) * Mth.TWO_PI, h = hash(k + 1) * 2 - 1, r = s * (0.4f + 0.66f * hash(k + 2)), flat = Mth.sqrt(1 - h * h);
            Vec3 p = at.add(Mth.cos(g) * flat * r, h * r, Mth.sin(g) * flat * r), d = new Vec3(hash(k + 3) - 0.5, hash(k + 4) - 0.5, hash(k + 5) - 0.5).normalize().scale(s * (0.16 + 0.2 * hash(k + 6)));
            cut(t, stuff, p.subtract(d), p.add(d), 0.05f + s * 0.035f, 0.25f + ((age / 1.6f + i % 3) % 3) / 3 * 0.6f, k);
        }
        body(InkShapes.MANY_LINES, LINES, STROKE, t).at(at.add(0, -s * 0.8, 0)).size(1, s * 0.55f, 1).p(s * 1.06f, 1, 0.02f + s * 0.01f, 1.2f).q(3, 0, 0, 0).life(age / 8f, 0).seed(seed);
    }

    /**
     * A beast at full gallop: spine, four legs that reach and gather, neck, tail, head. Of lightning it crackles, of rock it is hewn. Its feet
     * are on {@code at}.
     */
    private static void hound(InkTones t, int stuff, Vec3 at, Vec3 to, float s, float age, boolean panther, float broken, float seed) {
        Vec3 way = flat(to.subtract(at)), side = new Vec3(-way.z, 0, way.x);
        float g = age * (panther ? 0.85f : 1.0f) + seed, bend = Mth.sin(g), hop = (0.5f + 0.5f * Mth.cos(g)) * 0.16f * s, long_ = panther ? 0.95f : 0.78f, slim = panther ? 0.88f : 1;
        Vec3 up = new Vec3(0, 1, 0), hip = at.add(way.scale(-long_ * s * (1 - 0.1 * bend))).add(0, s * 0.86 + hop * 1.2, 0), chest = at.add(way.scale(long_ * 0.72 * s * (1 - 0.1 * bend))).add(0, s * 0.84 + hop * 0.7, 0);
        int what = stuff == LIGHTNING ? CHAKRA : stuff;
        float bark = stuff == STONE ? 0.12f : 0.05f;
        Vec3 neck = chest.add(way.scale(s * 0.5)).add(0, s * (panther ? 0.16 : 0.42), 0);
        Body b = body(InkShapes.TUBE, SPINE, what, t);
        for (int i = 0; i < 12; i++) { // rump, belly, ribs, neck
            float k = i / 11f;
            Vec3 p = k < 0.72f ? hip.lerp(chest, k / 0.72f).add(0, Math.sin(k / 0.72f * Math.PI) * s * (0.05 + 0.13 * bend), 0) : chest.lerp(neck, (k - 0.72f) / 0.28f);
            float thick = k < 0.08f ? 0.17f : k < 0.3f ? 0.27f : k < 0.5f ? 0.24f : k < 0.78f ? 0.33f : 0.25f - (k - 0.78f) * 0.25f;
            b.spine(i, p.x, p.y, p.z, s * thick * slim);
        }
        b.size(1, 1, s * 2.6f).p(0, 1, bark, 5).life(1, broken).ink(INK).seed(seed);
        for (int leg = 0; leg < 4; leg++) {
            boolean fore = leg < 2;
            int hand = leg % 2 == 0 ? 1 : -1;
            float f = g + (fore ? 0.3f : 2.7f) + hand * 0.35f, reach = Mth.sin(f), lift = Math.max(0, Mth.cos(f));
            Vec3 root = (fore ? chest.add(0, -s * 0.06, 0) : hip.add(0, -s * 0.02, 0)).add(side.scale(hand * s * 0.2 * slim));
            Vec3 paw = new Vec3(root.x, at.y + s * 0.06 + lift * s * 0.34 + hop * 0.5, root.z).add(way.scale(reach * s * 0.62));
            Vec3 knee = root.lerp(paw, 0.5).add(way.scale(s * (fore ? 0.12 : -0.2) * (0.6 + 0.6 * lift)));
            Body l = body(InkShapes.TUBE, SPINE, what, t);
            for (int i = 0; i < 12; i++) {
                float k = i / 11f;
                Vec3 p = k < 0.92f ? root.scale((1 - k) * (1 - k)).add(knee.scale(2 * k * (1 - k))).add(paw.scale(k * k)) : paw.add(way.scale((k - 0.92f) * s * 1.6)).add(0, -s * 0.02, 0);
                l.spine(i, p.x, p.y, p.z, s * (k > 0.86f ? 0.085f : (fore ? 0.17f : 0.21f) * (1 - k * 0.68f)) * slim);
            }
            l.size(1, 1, s).p(0, 1, bark, 5).life(1, broken).ink(INK * 0.8f).seed(seed + leg * 3);
        }
        Body tail = body(InkShapes.TUBE, SPINE, what, t);
        for (int i = 0; i < 12; i++) {
            float k = i / 11f;
            Vec3 p = hip.add(way.scale(-s * (0.1 + k * (panther ? 1.35 : 0.85)))).add(0, s * (0.08 + (panther ? 0.1 : 0.34) * k + 0.16 * Math.sin(k * 4 - g)), 0).add(side.scale(Math.sin(k * 3 + g * 0.5) * s * 0.12 * k));
            tail.spine(i, p.x, p.y, p.z, s * (panther ? 0.075f * (1 - k * 0.5f) : 0.12f * Mth.sin((0.2f + k * 0.8f) * Mth.PI) + 0.01f));
        }
        tail.size(1, 1, s).p(0, 1, bark, 5).life(1, broken).ink(INK * 0.8f).seed(seed + 21);
        Vec3 look = way.add(0, panther ? -0.06 : -0.02 + 0.06 * bend, 0);
        InkHeads.hound(q -> q.at(neck.add(way.scale(s * 0.1))).facing(look), what, t, InkLooks.BONE, stuff == STONE ? InkLooks.RED_EYES : InkLooks.EYES, s * (panther ? 0.4f : 0.42f), 0.35f + 0.3f * bend, panther, INK * 0.9f, broken, seed);
        if (stuff == LIGHTNING) { // the current jumping off its back and legs
            int step = (int) (age / 2);
            for (int i = 0; i < 9; i++) {
                float k = seed + step * 9.1f + i * 3.7f;
                Vec3 p = hip.lerp(neck, hash(k)).add(side.scale((hash(k + 1) - 0.5) * s * 0.5)), q = i < 3 ? new Vec3(p.x, at.y, p.z).add(way.scale((hash(k + 2) - 0.5) * s)) : p.add(way.scale(-s * (0.4 + hash(k + 3)))).add(side.scale((hash(k + 4) - 0.5) * s * 1.3)).add(0, (hash(k + 5) - 0.1) * s * 0.7, 0);
                body(InkShapes.BOLT, BOLT, LIGHTNING, t).at(p).p(0.02f + s * 0.022f, s * 0.35f, 0.4f, 0).q((float) (q.x - p.x), (float) (q.y - p.y), (float) (q.z - p.z), 1).ink(0.03f).seed(k);
            }
        } else {
            dust(at.add(way.scale(-s * 0.6)), s * 0.7f, age % 8, 8, seed + (int) (age / 8), 0.6f);
        }
        body(InkShapes.LINES, LINES, STROKE, t).at(at.add(0, s * 0.8, 0)).facing(way).p(s * 0.8f, s * 1.4f, 0.03f, s * 3).life(age / 6f, 0).seed(seed);
    }

    private static Body hoop;
    static final net.minecraft.resources.ResourceLocation SEALS = com.noirm.Noirm.id("textures/vfx/seal_circle.png");

    static void spineOf(Body b, int i, Vec3 p, float thick) {
        b.spine(i, p.x, p.y, p.z, thick);
    }

    static float hash(float n) {
        double d = Math.sin(n * 91.3458 + 7.13) * 47453.5453;
        return (float) (d - Math.floor(d));
    }

    static Vec3 flat(Vec3 v) {
        Vec3 f = new Vec3(v.x, 0, v.z);
        return f.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : f.normalize();
    }

    // ------------------------------------------------------------------ the single things

    static void flash(InkTones t, Vec3 at, float s, float age, float life, float seed) {
        float k = age / life;
        if (age < 3) {
            body(InkShapes.BALL, LUMP, PLAIN, t).at(at).size(s * 0.55f * (1 - age / 4f)).p(0.2f, 3, 8, 0).seed(seed);
        }
        body(InkShapes.LINES, LINES, STROKE, t).at(at).p(s * 1.5f, s * 0.9f, s * 0.08f, 0).q(1, 1, 0, 0).life(k, 0).ink(0.014f).seed(seed);
    }

    static void shock(InkTones t, int stuff, Vec3 at, float s, float age, float life, float seed) {
        float k = Mth.clamp(age / life, 0, 1), r = s * (0.15f + 0.85f * ease(k));
        int what = stuff == STONE || stuff == LIGHTNING || stuff == ICE || stuff == WOOD || stuff == PLAIN ? WIND : stuff;
        body(InkShapes.RING, LUMP, what, t).at(at.x, at.y + 0.02, at.z).size(r, s * 1.0f * (1 - k * 0.7f), r).p(0.05f, 3.4f, 4, 0).life(1, smooth(0.35f, 1, k)).ink(what == WIND ? 0 : 0.035f).seed(seed).bothSides();
    }

    /** Dust of the ground's own colour rolling outward. {@code much} 0-1. */
    static void dust(Vec3 at, float r, float age, float life, float seed, float much) {
        if (age > life) {
            return;
        }
        InkTones g = ground(at, InkLooks.GREY);
        InkTones d = new InkTones(g.core(), Chakra.lerp(g.light(), 0xEDE4D2, 0.55f), Chakra.lerp(g.light(), 0xC8BCA4, 0.45f), Chakra.lerp(g.mid(), 0x8C8070, 0.4f), g.dark());
        float k = age / life;
        cloud(d, at, r * 1.25f, k, 1, 0.25f + r * 0.12f, 0, 0.75f + 0.5f * much, seed);
    }

    /**
     * A drawn cloud ({@code noirm_ink.fsh}, shape 10) on a sheet that always faces the eye. {@code way} 0 a ball, 1 a ring over the ground,
     * 2 a trail along x; {@code fire} 0-1 how much burns under it.
     */
    static void cloud(InkTones t, Vec3 at, float r, float grown, int way, float rise, float fire, float billows, float seed) {
        if (grown <= 0 || grown >= 1 || r < 0.05f) {
            return;
        }
        Vec3 eye = InkPass.eye().subtract(at);
        float yaw = (float) Math.atan2(eye.x, eye.z), down = (float) Math.atan2(eye.y, Math.sqrt(eye.x * eye.x + eye.z * eye.z));
        Body b = body(InkShapes.SHEET, InkPass.CLOUD, SMOKE, t).at(at);
        b.place.rotateY(yaw).rotateX(-down);
        float up = r * 1.7f + rise * 2;
        b.size(r * 1.95f, up, 1).p(r, grown, way, rise).q(fire, billows, yaw, down).seed(seed).bothSides();
    }

    private static void puff(InkTones t, int stuff, Vec3 at, float s, float age, float life, float seed, float hot) {
        float k = Mth.clamp(age / life, 0, 1);
        cloud(t, at, s * 1.15f, k, 0, s * 0.7f, 0, 1, seed);
    }

    static void splash(InkTones t, int stuff, Vec3 at, float s, float age, float life, float seed) {
        float k = Mth.clamp(age / life, 0, 1);
        int what = stuff == LIGHTNING ? CHAKRA : stuff;
        body(InkShapes.SKIRT, PIECES, what, t).at(at).size(s * 0.9f, s * 6f, s * 0.9f).p(0.1f + s * 0.12f, 1.8f, s * 1.1f, 0.12f).q(0, 0.4f, 0, 1).life(k, 0).ink(0.025f).seed(seed);
        body(InkShapes.FLAME_RING, FLAMES, what, t).at(at).size(s * (0.35f + 0.5f * ease(k * 1.5f)), 1, s * (0.35f + 0.5f * ease(k * 1.5f))).p(s * 0.8f * Mth.sin(Math.min(1, k * 1.5f) * Mth.PI), 1.4f, 0.12f, 0.9f).q(0, 0.7f, 0, 0).life(1, smooth(0.35f, 0.75f, k)).ink(0.03f).seed(seed);
    }

    static void ball(InkTones t, int stuff, Vec3 at, float s, float age, float broken, float seed) {
        if (s <= 0.01f) {
            return;
        }
        float lumps = burns(stuff) ? 0.16f : stuff == WATER ? 0.07f : stuff == STONE || stuff == LAVA ? 0.09f : 0.03f;
        body(s > 0.8f ? InkShapes.BIG_BALL : InkShapes.BALL, LUMP, stuff == LIGHTNING || stuff == WIND ? CHAKRA : stuff, t).at(at).size(s).p(lumps, 2.2f, 3.4f, 0).life(1, broken).ink(s > 0.35f ? INK : 0.02f).seed(seed);
        if (burns(stuff)) {
            body(InkShapes.FLAME_RING, FLAMES, stuff, t).at(at.x, at.y - s * 0.2, at.z).size(s * 0.6f, 1, s * 0.6f).p(s * 0.75f, 1.8f, 0.3f, 2f).life(1, broken).seed(seed);
        }
        if (stuff == LIGHTNING) {
            for (int i = 0; i < 3; i++) {
                float k = seed + (int) (age / 2) * 7.7f + i * 3.3f;
                Vec3 d = new Vec3(hash(k) - 0.5, hash(k + 1) - 0.5, hash(k + 2) - 0.5).normalize().scale(s * (1.7 + hash(k + 3)));
                body(InkShapes.BOLT, BOLT, LIGHTNING, t).at(at).p(0.02f + s * 0.05f, s * 0.7f, 0.4f, 0).q((float) d.x, (float) d.y, (float) d.z, 1).ink(0.03f).seed(k);
            }
        }
    }

    /** An explosion: white, then the ball bursting outward in lumps, stones and strokes, then its smoke. */
    private static void blast(Ink a, InkTones t, int stuff, Vec3 at, float s, float age, float life, float seed) {
        float k = Mth.clamp(age / life, 0, 1), fire = Mth.clamp(age / Math.min(life, 13 + s * 1.2f), 0, 1);
        boolean hot = burns(stuff) || stuff == LAVA;
        if (age < 2.5f) {
            body(InkShapes.BALL, LUMP, PLAIN, new InkTones(0xFFFFFF, 0xFFFFFF, t.core(), t.light(), t.ink())).at(at).size(s * (0.35f + 0.25f * age)).p(0.25f, 2.5f, 9, 0).seed(seed);
        }
        body(InkShapes.LINES, LINES, STROKE, t).at(at).size(1, 0.8f, 1).p(s * 1.9f, s * 1.1f, s * 0.07f, 0).q(1, 1, 0, 0).life(age / 9f, 0).ink(0.016f).seed(seed);
        if (age > 1 && fire < 1) {
            float f = Mth.clamp((age - 1) / (12 + s * 1.2f), 0, 1);
            if (stuff == LIGHTNING || stuff == WIND || stuff == STONE || stuff == SMOKE) {
                cloud(stuff == STONE ? dusty(at) : stuff == SMOKE ? t : InkLooks.STEAM, at, s * 0.95f, f, 0, s * 0.35f, 0, 1.1f, seed);
            } else if (stuff == WATER) {
                splash(t, stuff, at, s * 0.9f, age - 1, 12 + s * 1.2f, seed + 1);
            } else {
                body(InkShapes.PUFFS, PIECES, stuff, t).at(at).size(s * 0.8f, s * 0.75f, s * 0.8f).p(s * 0.46f, 3.4f, -s * 0.25f, 0.08f).q(1, 0.35f, 0.7f, 1).life(f, 0).ink(INK).seed(seed);
            }
        }
        if (hot && age > 5 && s >= 1.1f) { // what it leaves: its smoke, longer for bigger ones
            float g = Mth.clamp((age - 5) / Math.max(1, life - 5), 0, 1);
            cloud(InkLooks.SMOKE, new Vec3(at.x, at.y + s * 0.5, at.z), s * 1.25f, g, 0, s * 1.15f, 1, 1, seed + 7);
        }
        shock(hot ? t : new InkTones(0xFFFFFF, 0xF4F4F0, 0xD0D4D4, 0x90989A, 0x30383A), WIND, at, s * 2.1f, age, 12, seed);
        if (a.power >= 0 && s >= 1.1f) {
            body(InkShapes.STONES, PIECES, STONE, ground(at, InkLooks.tones(InkLook.EARTH))).at(at).size(s * 1.5f, s * 1.3f, s * 1.5f).p(0.05f + s * 0.05f, 1.6f, s * 1.6f, 0.08f).q(0, 1.6f, 0, 1).life(age / (16 + s * 2), 0).ink(0.03f).seed(seed);
            dust(at, s * 1.1f, age - 1, 18 + s * 3, seed, 0.9f);
        }
    }

    private static InkTones dusty(Vec3 at) {
        InkTones g = ground(at, InkLooks.GREY);
        return new InkTones(g.core(), Chakra.lerp(g.light(), 0xEDE4D2, 0.45f), Chakra.lerp(g.light(), 0xB8AC94, 0.35f), Chakra.lerp(g.mid(), 0x6C6050, 0.4f), g.ink());
    }

    /** Something poured out: narrow at the mouth, wide and lumpy at its end, its end torn into lumps. */
    private static void jet(Ink a, InkTones t, int stuff, Vec3 at, Vec3 to, float s, float age, float end, float seed) {
        Vec3 way = to.subtract(at);
        double len = Math.max(0.3, way.length());
        float out = ease(age / Math.max(4f, (float) len * 0.55f)), go = Mth.clamp(end / 9f, 0, 1);
        if (stuff == LIGHTNING) {
            bolt(t, at, to, s * 0.12f, s * 0.7f, age % 5, 6, seed + (int) (age / 5) * 3, 1);
            bolt(t, at, to, s * 0.07f, s * 1.1f, age % 4, 5, seed + 50 + (int) (age / 4) * 3, 1);
            return;
        }
        if (stuff == SMOKE) { // steam and gas: clouds shot out one behind the other, each bigger and slower
            int n = (int) Mth.clamp(4 + len * 0.9, 5, 12);
            for (int i = 0; i < n; i++) {
                float turn = age / 13f + i / (float) n, f = turn % 1f, k = 1 - (1 - f) * (1 - f);
                if (f * 13 > age || (1 - f) * 13 < end) { // not out yet; none follow once it has stopped
                    continue;
                }
                float g = hash(seed + i * 1.7f + (int) turn) * Mth.TWO_PI, off = s * 0.3f * k;
                Vec3 p = at.add(way.scale(k)).add(Math.cos(g) * off, Math.sin(g) * off * 0.7 + s * 0.25 * f, Math.sin(g + 1) * off);
                cloud(t, p, s * (0.16f + 0.85f * k), 0.12f + 0.75f * f, 0, s * 0.3f * k, 0, 1, seed + i + (int) turn * 7);
            }
            body(InkShapes.LINES, LINES, STROKE, t).at(at.add(way.scale(0.5))).facing(way.scale(-1)).p(s * 1.1f, (float) len * 0.35f, 0.02f + s * 0.02f, (float) len).life(age / 9f % 1, 0).seed(seed);
            return;
        }
        Body b = body(InkShapes.TUBE, SPINE, stuff == STONE ? MUD : stuff, t);
        Vec3 side = way.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        for (int i = 0; i < 12; i++) {
            float k = i / 11f;
            double sway = Math.sin(k * 5 - age * 0.55 + seed) * s * 0.16 * k, bob = Math.cos(k * 4.2 - age * 0.47 + seed) * s * 0.12 * k;
            Vec3 p = at.add(way.scale(k)).add(side.scale(sway)).add(0, bob, 0);
            float thick = s * (0.1f + 0.9f * (float) Math.pow(k, 0.85)) * (0.9f + 0.18f * Mth.sin(k * 9 - age * 0.9f));
            b.spine(i, p.x, p.y, p.z, thick);
        }
        b.size(1, 1, (float) len).p(go, Math.max(go + 0.01f, out), 0.24f, 10).life(1, go * 0.7f).ink(INK).seed(seed);
        Vec3 tip = at.add(way.scale(out));
        float cyc = age / 11f;
        for (int i = 0; i < 2; i++) { // lumps rolling off its end, one cloud after another
            float f = (cyc + i * 0.5f) % 1f;
            if (go < 0.5f && age > 3 && stuff != WIND && stuff != WATER && stuff != SMOKE) {
                body(InkShapes.FEW_PUFFS, PIECES, stuff == STONE ? MUD : stuff, t).at(tip).facing(way).size(s * 0.9f, s * 0.8f, s * 1.1f).p(s * 0.62f, 2, -s * 0.2f, 0.1f).q(1, 0.3f, 0, 1).life(f, 0).ink(0.04f).seed(seed + (int) (cyc + i * 0.5f) * 3 + i);
            }
        }
        if (stuff == WATER && go < 0.5f && age > 3) {
            splash(t, stuff, tip.subtract(0, s * 0.4, 0), s * 1.1f, age % 9, 9, seed + (int) (age / 9));
        }
        body(InkShapes.LINES, LINES, STROKE, t).at(at.add(way.scale(0.5 * out))).facing(way.scale(-1)).p(s * 1.1f, (float) len * 0.3f, 0.02f + s * 0.02f, (float) len).life(age / 9f, 0).seed(seed);
        if (burns(stuff) && out >= 0.8f) {
            float f = (age / 26f) % 1f;
            cloud(InkLooks.SMOKE, new Vec3(tip.x, tip.y + s * 0.6, tip.z), s * 1.3f, f, 0, s * 1.3f, 0.8f, 1, seed + (int) (age / 26f));
        }
    }

    private static void beam(Ink a, InkTones t, int stuff, Vec3 at, Vec3 to, float s, float age, float end, float seed) {
        Vec3 way = to.subtract(at);
        float len = (float) Math.max(0.3, way.length()), out = ease(age / 3f), thin = 1 - Mth.clamp(end / 5f, 0, 1);
        int what = stuff == LIGHTNING || stuff == PLAIN ? CHAKRA : stuff;
        Body b = body(InkShapes.TUBE, SPINE, stuff == PLAIN ? PLAIN : what, t);
        for (int i = 0; i < 12; i++) {
            Vec3 p = at.add(way.scale(i / 11.0));
            b.spine(i, p.x, p.y, p.z, s * thin * (i == 0 ? 0.6f : 1));
        }
        b.size(1, 1, len).p(0, out, 0.05f, 16).ink(INK).seed(seed);
        body(InkShapes.LINES, LINES, STROKE, t).at(at.add(way.scale(0.5))).facing(way.scale(-1)).p(s * 1.9f, len * 0.35f, 0.03f + s * 0.05f, len).life(age / 6f, 0).seed(seed);
        if (stuff == LIGHTNING) {
            for (int i = 0; i < 2; i++) {
                bolt(t, at, to, s * 0.16f, s * 1.5f, age % 4, 5, seed + i * 31 + (int) (age / 4) * 3, 0.5f);
            }
        }
    }

    private static void wave(Ink a, InkTones t, int stuff, Vec3 at, Vec3 to, float s, float w, float age, float life, float seed) {
        Vec3 way = flat(to.subtract(at));
        float k = Mth.clamp(age / (life * 0.82f), 0, 1), broken = smooth(life * 0.72f, life, age);
        Vec3 p = at.lerp(to, com.noirm.vfx.ink.InkPaths.wave(age, life));
        float up = ease(age / Math.min(9, life * 0.3f)) * (1 - 0.55f * smooth(life * 0.7f, life, age));
        boolean fire = burns(stuff);
        body(InkShapes.WAVE, WAVE, stuff, t).at(p).facing(way).size(w / 2, s, s * (fire ? 0.55f : 0.8f)).p(s * (fire ? 0.12f : 0.05f), fire ? 1.8f : 1.1f, s * (fire ? 0.34f : 0.12f), 1).life(up, broken).ink(INK * 1.4f).seed(seed).bothSides();
        if (fire) { // tongues along its crest, smoke behind it, longer the bigger it is
            body(InkShapes.FLAME_ROW, FLAMES, stuff, t).at(p.x, p.y + s * 0.5 * up, p.z).facing(way).size(w * 0.46f, 1, s * 0.25f).p(s * 0.36f * up, 1.9f, 0.4f, 1.8f).life(1, broken).ink(0.05f).seed(seed);
            body(InkShapes.FLAME_ROW, FLAMES, stuff, t).at(p).facing(way).size(w * 0.48f, 1, s * 0.7f).p(s * 0.3f * up, 1.7f, 0.35f, 1.9f).life(1, broken).ink(0.04f).seed(seed + 9);
            for (int i = 0; i < 3; i++) {
                float f = (age - 6 - i * life / 4) / (life * 0.6f);
                if (f > 0 && f < 1) {
                    Vec3 q = at.lerp(to, Mth.clamp((6 + i * life / 4) / life * 0.9f, 0, 1));
                    cloud(InkLooks.SMOKE, new Vec3(q.x, q.y + s * 0.9, q.z), Math.max(s * 0.8f, w * 0.32f), f, 0, s * 1.2f, 0.9f, 1, seed + i);
                }
            }
        } else if (stuff == WATER) {
            Vec3 front = p.add(way.scale(s * 0.5));
            for (int i = -1; i <= 1; i++) {
                Vec3 right = new Vec3(-way.z, 0, way.x).scale(i * w * 0.3);
                float f = (age / 9f + i * 0.33f + 1) % 1f;
                body(InkShapes.SKIRT, PIECES, WATER, InkLooks.FOAM).at(front.add(right)).size(w * 0.17f, s * 2.4f, s * 0.35f).p(0.12f + s * 0.06f, 1.8f, s * 0.35f, 0.15f).q(0, 0.4f, 0, 1).life(f, broken).seed(seed + i + (int) (age / 9f));
            }
        } else {
            dust(p.add(way.scale(s * 0.3)), w * 0.45f, age % 14, 14, seed + (int) (age / 14), 0.8f);
        }
    }

    /** A dragon or shark of water, fire or stone: rises out of the ground at {@code at}, bends over and flies at {@code to}. */
    static void flyingBeast(Ink a, InkTones t, int stuff, Vec3 at, Vec3 to, float s, float age, float life, float seed, boolean shark) {
        float u = Mth.clamp(age / (life * 0.7f), 0, 1), broken = smooth(life * 0.7f, life, age);
        Vec3 way = to.subtract(at);
        double len = Math.max(1, way.length());
        float head = com.noirm.vfx.ink.InkPaths.head(age, life), long_ = shark ? (float) (s * 5 / len) : 1f;
        boolean crackles = stuff == LIGHTNING;
        stuff = crackles ? CHAKRA : stuff; // lightning itself is all white: its shape would drown in it
        Body b = body(InkShapes.TUBE, SPINE, stuff, t);
        Vec3[] at_ = new Vec3[12];
        for (int i = 0; i < 12; i++) {
            float k = Math.max(0, Math.min(head, 1.0001f) - (1 - i / 11f) * Math.min(long_, Math.min(head, 1)));
            at_[i] = com.noirm.vfx.ink.InkPaths.beast(at, to, k, age, seed, s, shark);
            float along = i / 11f, thick = s * (shark ? (0.2f + 0.6f * Mth.sin((0.12f + along * 0.62f) * Mth.PI)) : 0.62f * (0.22f + 0.78f * (float) Math.pow(along, 0.45)));
            b.spine(i, at_[i].x, at_[i].y, at_[i].z, thick);
        }
        b.size(1, 1, (float) (len * Math.min(1, head))).p(0, 1, stuff == STONE ? 0.12f : 0.1f, stuff == STONE ? 0 : 5).life(1, broken).ink(INK * 1.3f).seed(seed);
        if (!shark) {
            Body f = body(InkShapes.FINS, SPINE, stuff, t);
            System.arraycopy(b.spine, 0, f.spine, 0, 48);
            f.hasSpine = true;
            f.far = b.far;
            f.size(1, 1, b.size[2]).p(0, 1, 0, 0).life(1, broken).ink(INK).seed(seed + 3).bothSides();
        }
        Vec3 nose = at_[11], neck = at_[10];
        Vec3 dir = nose.subtract(neck).normalize();
        float open = 0.45f + 0.55f * Mth.sin(Math.min(1, u * 1.15f) * Mth.PI * 0.55f);
        InkTones eyes = stuff == FIRE || stuff == LAVA ? InkLooks.BONE : InkLooks.EYES;
        if (shark) {
            InkHeads.shark(q -> q.at(nose).facing(dir), stuff, t, InkLooks.BONE, InkLooks.RED_EYES, s, open, INK, broken, seed);
        } else {
            InkHeads.dragon(q -> q.at(nose).facing(dir), stuff, t, InkLooks.BONE, eyes, s * 1.3f, open, stuff == STONE ? 0 : stuff, INK, broken, seed);
            whiskers(t, stuff, nose, dir, s * 1.3f, age, broken, seed);
        }
        if (crackles) {
            int step = (int) (age / 2);
            for (int i = 0; i < 12; i++) {
                float k = seed + step * 9.1f + i * 3.7f;
                Vec3 p = at_[Math.min(11, 3 + (int) (hash(k) * 9))], d = new Vec3(hash(k + 1) - 0.5, hash(k + 2) - 0.5, hash(k + 3) - 0.5).normalize().scale(s * (1.2 + 1.8 * hash(k + 4)));
                body(InkShapes.BOLT, BOLT, LIGHTNING, t).at(p).p(0.03f + s * 0.035f, s * 0.6f, 0.4f, 0).q((float) d.x, (float) d.y, (float) d.z, 1).ink(0.03f).seed(k);
            }
        }
        if (age < 16 && !burns(stuff)) {
            if (stuff == WATER) {
                splash(t, stuff, at, s * 1.8f, age, 16, seed);
            } else {
                dust(at, s * 1.6f, age, 16, seed, 0.9f);
            }
        }
        body(InkShapes.LINES, LINES, STROKE, t).at(nose).facing(dir).p(s * 1.5f, s * 2.4f, 0.04f + s * 0.03f, s * 5).life(age / 8f, 0).seed(seed);
    }

    /** Two long whiskers trailing from the nose. */
    static void whiskers(InkTones t, int stuff, Vec3 nose, Vec3 dir, float s, float age, float broken, float seed) {
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(dir);
        for (int k = -1; k <= 1; k += 2) {
            Body b = body(InkShapes.TUBE, SPINE, stuff, t);
            for (int i = 0; i < 12; i++) {
                float f = i / 11f;
                Vec3 p = nose.add(dir.scale(s * (1.25 - f * 3.4))).add(side.scale(k * s * (0.4 + 1.1 * Math.sin(f * 2.4)))).add(up.scale(s * (0.12 + 0.5 * f + 0.22 * Math.sin(f * 7 - age * 0.5 + k))));
                b.spine(i, p.x, p.y, p.z, s * 0.085f * (1 - f * 0.92f));
            }
            b.size(1, 1, s * 4).p(0, 1, 0, 0).life(1, broken).ink(0.03f).seed(seed);
        }
    }


    static void whirl(InkTones t, int stuff, Vec3 at, float s, float w, float age, float broken, float seed) {
        float up = ease(age / 9f);
        int what = stuff == STONE ? SAND : stuff == LIGHTNING ? WIND : stuff;
        body(InkShapes.WHIRL, WHIRL, what, t).at(at).size(w, s, w).p(1, 1.7f, 0.1f, 0.16f).life(up, broken).ink(what == WIND ? 0 : INK).seed(seed).bothSides();
        body(InkShapes.WHIRL, WHIRL, what, t).at(at).size(w * 0.62f, s * 0.96f, w * 0.62f).p(1, 2.4f, 0.1f, 0.2f).life(up, broken).seed(seed + 5).bothSides();
        body(InkShapes.MANY_LINES, LINES, STROKE, t).at(at).size(1, s * up, 1).p(w * 1.15f, 1, 0.03f + s * 0.009f, 1.5f).q(3, 0, 0, 0).life(age / 12f, 0).seed(seed);
        dust(at, w * 0.8f, age % 12, 12, seed + (int) (age / 12), 0.7f);
    }

    /** A net in the air, its middle bellying forward, open wider the farther it has flown. */
    private static void net(InkTones t, int stuff, Vec3 at, Vec3 to, float s, float w, float u, float age, float broken, float seed) {
        Vec3 way = to.subtract(at).normalize(), p = at.lerp(to, u), side = way.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(way);
        float open = w * 0.5f * (0.3f + 0.7f * ease(u * 2.2f));
        int most = 6;
        for (int d = 0; d < 2; d++) {
            for (int i = 0; i < most; i++) {
                float across = i / (most - 1f) * 2 - 1;
                Body b = body(InkShapes.TUBE, SPINE, stuff == LIGHTNING ? CHAKRA : stuff, t);
                for (int n = 0; n < 12; n++) {
                    float along = n / 11f * 2 - 1, x = d == 0 ? across : along, y = d == 0 ? along : across;
                    float x2 = x * (float) Math.sqrt(1 - y * y * 0.42f), y2 = y * (float) Math.sqrt(1 - x * x * 0.42f), belly = 1 - x2 * x2 - y2 * y2;
                    double shake = Math.sin(age * 0.9 + x * 5 + y * 4 + seed) * 0.05 * w;
                    Vec3 q = p.add(side.scale(x2 * open)).add(up.scale(y2 * open)).add(way.scale(-belly * w * 0.28 + shake * 0.5));
                    b.spine(n, q.x, q.y, q.z, s * (0.8f + 0.5f * hash(seed + i * 7 + n + (int) (age / 2))));
                }
                b.size(1, 1, open * 2).p(0, 1, stuff == FIRE ? 0.5f : 0.1f, 6).life(1, broken).ink(0.03f).seed(seed + i + d * 9);
            }
        }
        body(InkShapes.LINES, LINES, STROKE, t).at(p).facing(way).p(open * 1.1f, w * 0.4f, 0.03f, w * 1.6f).life(age / 7f, 0).seed(seed);
    }

    /** Strands wound round an axis, turning: fire blown in a spiral, a drill of wind or water. */
    private static void spiral(InkTones t, int stuff, Vec3 at, Vec3 to, float s, float w, float age, float broken, float seed) {
        Vec3 way = to.subtract(at), dir = way.normalize(), side = dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(dir);
        float len = (float) way.length(), out = ease(age / Math.max(5f, len * 0.7f));
        for (int k = 0; k < 3; k++) {
            Body b = body(InkShapes.TUBE, SPINE, stuff == LIGHTNING ? CHAKRA : stuff, t);
            for (int i = 0; i < 12; i++) {
                float f = i / 11f, g = k * Mth.TWO_PI / 3 + f * 7.5f - age * 0.62f, r = w * (0.06f + 0.94f * (float) Math.pow(f, 1.15));
                Vec3 q = at.add(way.scale(f)).add(side.scale(Mth.cos(g) * r)).add(up.scale(Mth.sin(g) * r));
                b.spine(i, q.x, q.y, q.z, s * (0.2f + 0.8f * f) * (1 - 0.35f * smooth(0.85f, 1, f)));
            }
            b.size(1, 1, len * 1.3f).p(broken, Math.max(broken + 0.01f, out), stuff == FIRE ? 0.3f : 0.12f, 9).life(1, broken * 0.6f).ink(stuff == WIND ? 0.03f : INK).seed(seed + k * 11);
        }
        body(InkShapes.MANY_LINES, LINES, STROKE, t).at(at.add(way.scale(0.5 * out))).facing(way.scale(-1)).p(w * 0.9f, len * 0.3f, 0.03f + s * 0.03f, len).life(age / 8f, 0).seed(seed);
    }

    private static void thrownBlade(InkTones t, int stuff, Vec3 at, Vec3 to, float s, float w, float u, float age, float seed) {
        Vec3 way = to.subtract(at), p = at.lerp(to, u);
        blade(t, stuff, p, way, w, (hash(seed) < 0.5f ? -1 : 1) * Mth.lerp(hash(seed + 1), 0.2f, 0.75f), age, smooth(0.85f, 1, u), seed);
    }

    /** One blade of wind (or water, fire) in the air: a crescent, two thinner ones close behind it and the strokes of its speed. */
    static void blade(InkTones t, int stuff, Vec3 p, Vec3 way, float w, float roll, float age, float broken, float seed) {
        float r = w / 2, open = 0.55f + 0.45f * ease(age / 4f);
        int what = stuff == WIND ? PLAIN : stuff;
        body(InkShapes.CRESCENT, LUMP, what, t).at(p).facing(way).turn(0, 0, roll).size(r * open, r * 1.7f, r * 1.6f).p(0.02f, 4, 5, 0).life(1, broken).ink(INK * 0.8f).seed(seed);
        for (int i = 1; i <= 2; i++) {
            Vec3 q = p.subtract(way.normalize().scale(r * 0.34 * i));
            body(InkShapes.CRESCENT, LUMP, stuff, t).at(q).facing(way).turn(0, 0, roll + 0.06f * i).size(r * open * (1 - 0.14f * i), r * 0.55f, r * 0.8f).p(0.03f, 4, 5, 0).life(1, Math.max(broken, 0.22f * i)).seed(seed + i);
        }
        body(InkShapes.LINES, LINES, STROKE, t).at(p).facing(way).turn(0, 0, roll).p(r * 0.85f, r * 1.2f, 0.012f + r * 0.012f, r * 2.6f).life(age / 6f, 0).seed(seed);
    }

    private static void spikes(Ink a, InkTones t, int stuff, Vec3 at, Vec3 to, float s, float w, float age, float life, float seed) {
        boolean slab = (stuff == STONE || stuff == MUD || stuff == LAVA) && a.power <= 0; // power 1: pointed ones
        float back = smooth(life - 7, life, age), broken = stuff == ICE || stuff == LAVA ? smooth(life - 6, life, age) : 0;
        InkMesh m = switch (a.kind) {
            case SPIKES -> slab ? InkShapes.SLABS : InkShapes.CRYSTALS;
            case SPIKE_RING -> slab ? InkShapes.SLAB_RING : InkShapes.CRYSTAL_RING;
            default -> InkShapes.CRYSTAL_LINE;
        };
        Body b = body(m, GROWN, stuff, t).at(at);
        float late = 0.5f, time = 7;
        if (a.kind == com.noirm.vfx.ink.InkKind.SPIKE_LINE) {
            Vec3 way = to.subtract(at);
            float len = (float) way.horizontalDistance();
            b.facing(flat(way)).size(w, 1, len);
            late = 0.85f;
            time = 5 + len * 0.6f;
        } else {
            b.size(w, 1, w);
        }
        b.p(late, 0.16f, 0, 0).q(broken > 0 ? 0 : back, s, 0, 0).life(age / time, broken).ink(INK).seed(seed);
        if (a.kind != com.noirm.vfx.ink.InkKind.SPIKE_LINE) {
            dust(at, w * 1.1f, age, 18, seed, 0.6f);
        }
    }

    static void bolt(InkTones t, Vec3 at, Vec3 to, float s, float wild, float age, float life, float seed, float forks) {
        if (age < 0 || age > life) {
            return;
        }
        // it leaps over in two ticks, stands, jumps to another shape twice, then thins out
        float k = age / life, thin = smooth(0.55f, 1, k);
        int step = k < 0.34f ? 0 : k < 0.6f ? 1 : 2;
        Vec3 d = to.subtract(at);
        body(InkShapes.BOLT, BOLT, LIGHTNING, t).at(at).p(s * (step == 0 ? 1.15f : 0.8f), wild, 0.5f * forks, 0).q((float) d.x, (float) d.y, (float) d.z, 0.35f).life(Math.min(1, age / 1.6f + 0.25f), thin).ink(0.02f + s * 0.5f).seed(seed + step * 7.3f);
        if (step == 0 && age < 3 && forks > 0.9f) {
            flash(t, to, s * 7 + 0.4f, age, 5, seed);
        }
    }

    /** The Particle Style's cube: clear walls round a hot point; at its end all of it goes white and comes apart into nothing. */
    private static void cube(InkTones t, Vec3 at, float s, float age, float life, float seed, boolean kept, float end, float shell) {
        float up = kept ? 1 : ease(age / 8f), turn = age * 0.02f;
        float white = shell > 0 ? 0 : kept ? smooth(0, 0.12f, end) : smooth(life * 0.55f, life * 0.62f, age), broken = kept ? smooth(0.3f, 1, end) : smooth(life * 0.66f, life, age);
        body(InkShapes.CUBE, LUMP, PLAIN, t).at(at).turn(0, turn, 0).size(s * 0.5f * up).solid(0.22f + 0.78f * white).life(1, broken).ink(0.03f + s * 0.012f).seed(seed).bothSides();
        body(InkShapes.CUBE, LUMP, PLAIN, t).at(at).turn(0, turn, 0).size(s * 0.42f * up).solid(0.12f).life(1, Math.max(broken, white)).seed(seed + 3).bothSides();
        if (shell <= 0) {
            body(InkShapes.BALL, LUMP, CHAKRA, t).at(at).size(s * 0.13f * up * (1 - white) * (1 + 0.1f * Mth.sin(age * 1.7f))).p(0.05f, 3, 6, 0).ink(0.03f).seed(seed);
            body(InkShapes.LINES, LINES, STROKE, t).at(at).p(s * 0.75f, s * 0.3f, 0.02f + s * 0.008f, 0).q(4, 0, 0, 0).life(age / 10f, 0).seed(seed);
        }
        if (broken > 0) {
            body(InkShapes.SLIVERS, PIECES, PLAIN, t).at(at).size(s * 0.7f, s * 1.1f, s * 0.7f).p(0.03f + s * 0.02f, 1.4f, -s * 0.6f, 0.3f).q(0, 0.6f, 0, 1).life(broken, 0).seed(seed);
        }
    }


    private static void cut(InkTones t, int stuff, Vec3 at, Vec3 to, float s, float u, float seed) {
        Vec3 d = to.subtract(at), mid = at.lerp(to, 0.5);
        float len = (float) d.length() / 2;
        body(InkShapes.CRESCENT, LUMP, stuff == WIND ? PLAIN : stuff, t).at(mid).facing(d.cross(new Vec3(0, 1, 0)).lengthSqr() < 1e-5 ? new Vec3(1, 0, 0) : d.cross(new Vec3(0, 1, 0))).size(len * ease(u * 4), s, len * 0.8f).life(1, smooth(0.3f, 1, u)).ink(0.03f).seed(seed);
    }

    private static void arm(InkTones t, int stuff, Vec3 at, Vec3 to, float s, float w, float age, float broken, float seed) {
        Vec3 way = to.subtract(at);
        Vec3 side = way.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Body b = body(InkShapes.TUBE, SPINE, stuff, t);
        float len = (float) way.length();
        for (int i = 0; i < 12; i++) {
            float k = i / 11f;
            double bend = Math.sin(k * Math.PI) * w, wave = Math.sin(k * 8 + seed - age * 0.12) * s * 0.7 * k * (1 - k) * 4;
            Vec3 p = at.add(way.scale(k)).add(0, bend, 0).add(side.scale(wave));
            b.spine(i, p.x, p.y, p.z, s * (1 - 0.62f * k));
        }
        b.size(1, 1, len).p(0, ease(age / 7f), 0.12f, stuff == WOOD || stuff == STONE ? 0 : 5).life(1, broken).ink(INK).seed(seed);
        if (age < 14) {
            dust(at, s * 2.6f, age, 14, seed, 0.7f);
        }
    }
}
