package com.noirm.client.ink;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.clan.Nature;
import com.noirm.jutsu.JutsuProjectile;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;

import static com.noirm.client.ink.InkPass.*;

/** Jutsu that fly: the fireball, the dragon with its body behind it, bullets, blades, spears, clay birds, each a solid drawn thing. */
public final class JutsuBallRenderer extends EntityRenderer<JutsuProjectile> {
    private static final float INK = 0.07f;
    private static final InkTones BEAST = new InkTones(0xFF7A9A, 0x8A1C50, 0x2A0626, 0x08000A, 0xD02040);

    public JutsuBallRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(JutsuProjectile ball, Frustum frustum, double x, double y, double z) {
        return ball.distanceToSqr(x, y, z) < 220 * 220 && frustum.isVisible(ball.getBoundingBox().inflate(ball.size() * 4 + 6));
    }

    @Override
    public void render(JutsuProjectile ball, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        Vec3 at = ball.getPosition(partial), way = ball.getDeltaMovement();
        if (way.lengthSqr() < 1e-6) {
            way = ball.past.isEmpty() ? new Vec3(0, 0, 1) : at.subtract(ball.past.getLast());
            if (way.lengthSqr() < 1e-6) {
                way = new Vec3(0, 0, 1);
            }
        }
        float age = ball.tickCount + partial, s = ball.size(), seed = ball.getId() * 0.71f % 97, up = Math.min(1, 0.45f + age * 0.14f);
        Nature nature = ball.nature();
        if (ball.isBeastChakra()) {
            beast(at, way, s * up, age, seed);
            return;
        }
        InkTones t = InkLooks.tones(InkLook.of(nature));
        JutsuProjectile.Look look = ball.look();
        if (look == JutsuProjectile.Look.DRAGON) {
            dragon(ball, InkLook.of(nature), t, at, way, s, age, partial, seed);
            return;
        }
        if (look == JutsuProjectile.Look.TIGER) {
            InkSpirit.tigerHead(InkLooks.tones(InkLook.WHITE), at, way.normalize(), s * 0.8f * up, Math.min(s * 4, age * (float) way.length()), 0.35f + 0.65f * Math.min(1, age / 10), 0, age, seed);
            return;
        }
        if (look == JutsuProjectile.Look.BEES) {
            for (int i = 0; i < 9; i++) {
                float g = seed + i * 2.4f + age * (0.5f + 0.1f * i), far = 0.12f + 0.3f * InkKinds.hash(seed + i);
                Vec3 q = at.add(Mth.cos(g) * far, Mth.sin(g * 1.7f + i) * far * 0.8, Mth.sin(g) * far), to = way;
                body(InkShapes.BALL, LUMP, SAND, InkLooks.tones(i % 3 == 0 ? InkLook.BUGS : InkLook.BEES)).at(q).facing(to).size(0.05f, 0.05f, 0.09f).ink(0.018f).seed(seed + i);
                body(InkShapes.SHEET, LUMP, PLAIN, InkLooks.tones(InkLook.WHITE)).at(q.add(0, 0.05, 0)).turn(1.2f, g, 0).size(0.075f, 0.03f, 1).solid(0.6f).seed(seed).bothSides();
            }
            return;
        }
        if (look == JutsuProjectile.Look.BONE) {
            InkTones bone = InkLooks.BONE;
            body(InkShapes.ONE_CRYSTAL, LUMP, MUD, bone).at(at).facing(way).turn(Mth.HALF_PI, 0, age * 1.4f).size(0.09f, 0.62f, 0.09f).ink(0.022f).seed(seed);
            body(InkShapes.BALL, LUMP, MUD, bone).at(at).facing(way).size(0.075f, 0.075f, 0.06f).p(0.02f, 3, 0, 0).ink(0.022f).seed(seed);
            speed(t, at, way, 0.16f, age, seed);
            return;
        }
        if (nature == Nature.YIN_YANG) {
            InkSpirit.orb(at, s * 0.42f * up, seed, 0.03f);
            speed(InkLooks.tones(InkLook.WHITE), at, way, s * 0.5f, age, seed);
            return;
        }
        if (nature == null) {
            orb(t, CHAKRA, at, way, s * 0.6f * up, age, seed);
            return;
        }
        if (look == JutsuProjectile.Look.LANCE) {
            InkLook what = InkLook.of(nature);
            InkKekkei.spear(t, InkLooks.stuff(what), at, way, s * 4.6f, 1, age * 3, 0, seed);
            speed(t, at, way, s * 0.8f, age, seed);
            return;
        }
        if (look == JutsuProjectile.Look.SWALLOW) {
            Vec3 to = way;
            InkHeads.bird(b -> b.at(at).facing(to), InkLooks.stuff(InkLook.of(nature)), t, Math.max(0.42f, s) * up, Mth.sin(age * 1.3f + seed) * 0.8f, 0.035f, 0, seed);
            speed(t, at, way, s * 0.5f, age, seed);
            return;
        }
        switch (nature) {
            case FIRE -> {
                if (look == JutsuProjectile.Look.OIL) {
                    drop(InkLooks.tones(InkLook.LAVA), LAVA, at, way, s * 0.5f * up, seed);
                    fire(t, FIRE, at, way, s * 0.55f * up, age, seed);
                } else {
                    fire(t, FIRE, at, way, s * (look == JutsuProjectile.Look.BULLET || look == JutsuProjectile.Look.NAILS ? 0.5f : 0.62f) * up, age, seed);
                    if (look == JutsuProjectile.Look.NAILS) { // four blades of dark steel spinning in it
                        InkTones steel = InkLooks.tones(InkLook.IRON_SAND);
                        for (int i = 0; i < 2; i++) {
                            body(InkShapes.ONE_CRYSTAL, LUMP, METAL, steel).at(at).facing(way).turn(Mth.HALF_PI + 0.35f, 0, age * 0.9f + i * Mth.HALF_PI).turn(0, 0, 0).size(s * 0.5f, s * 1.5f, s * 0.2f).ink(0.03f).seed(seed + i);
                        }
                    }
                }
            }
            case SCORCH -> InkKekkei.sun(t, at, s * 0.62f * up, age, 0, seed);
            case WATER -> {
                if (look == JutsuProjectile.Look.NEEDLE) {
                    spear(t, at, way, s * 5.5f * up, s * 0.42f, age, seed);
                } else {
                    drop(t, WATER, at, way, s * 0.55f * up, seed);
                }
            }
            case LAVA, BOIL -> drop(t, InkLooks.stuff(InkLook.of(nature)), at, way, s * 0.55f * up, seed);
            case WIND -> {
                InkKinds.blade(t, WIND, at, way, s * 2.1f, (ball.getId() % 2 == 0 ? 1 : -1) * (0.5f + 0.5f * Math.abs(Mth.sin(seed))), age, 0, seed);
            }
            case EARTH -> {
                InkTones g = InkKinds.ground(at, t);
                body(InkShapes.ROCK, LUMP, STONE, t).at(at).facing(way).turn(age * 0.32f, 0, age * 0.11f).size(s * 0.6f * up, s * 0.55f * up, s * 0.62f * up).ink(INK).seed(seed);
                body(InkShapes.STONES, PIECES, STONE, t).at(at).facing(way).turn(Mth.HALF_PI, 0, 0).size(s * 0.6f, -s * 1.8f, s * 0.6f).p(s * 0.12f, 1, 0, 0.7f).q(0, 2, 0, 1).life(age / 12 % 1, 0).ink(0.02f).seed(seed);
                speed(g, at, way, s, age, seed);
            }
            case ICE -> lance(t, ICE, at, way, look == JutsuProjectile.Look.NEEDLE ? s * 2.2f : s * 2.8f, look == JutsuProjectile.Look.NEEDLE ? 0.5f : 1.1f, age, seed);
            case MAGNET -> lance(InkLooks.tones(InkLook.IRON_SAND), SAND, at, way, s * 2.4f, 0.7f, age, seed);
            case WOOD -> lance(t, WOOD, at, way, s * 3f, 0.7f, age, seed);
            case LIGHTNING, STORM -> {
                if (look == JutsuProjectile.Look.NEEDLE) {
                    Vec3 d = way.normalize().scale(-Math.min(2.6, 0.6 + age * 0.4));
                    body(InkShapes.BOLT, BOLT, LIGHTNING, t).at(at).p(0.035f + s * 0.07f, 0.28f, 0.25f, 1).q((float) d.x, (float) d.y, (float) d.z, 1).ink(0.04f).seed(seed);
                } else {
                    InkKinds.ball(t, LIGHTNING, at, s * 0.5f * up, age, 0, seed);
                    Vec3 d = way.normalize().scale(-Math.min(3.5, 0.6 + age * 0.4));
                    body(InkShapes.BOLT, BOLT, LIGHTNING, t).at(at).p(s * 0.16f, s * 0.6f, 0.4f, 1).q((float) d.x, (float) d.y, (float) d.z, 1).ink(0.06f).seed(seed);
                }
                speed(t, at, way, s, age, seed);
            }
            case EXPLOSION -> {
                Vec3 to = way;
                float size = Math.max(0.4f, s * 0.75f) * up;
                InkHeads.bird(b -> b.at(at).facing(to), MUD, InkLooks.tones(InkLook.CLAY), size, Mth.sin(age * 1.1f) * 0.7f, 0.035f, 0, seed);
            }
            case DUST -> {
                body(InkShapes.CUBE, LUMP, PLAIN, t).at(at).facing(way).turn(age * 0.1f, age * 0.14f, 0).size(s * 0.45f * up).solid(0.45f).ink(0.04f).bothSides().seed(seed);
                body(InkShapes.BALL, LUMP, CHAKRA, InkLooks.tones(InkLook.CHAKRA)).at(at).size(s * 0.18f * up).ink(0.03f).seed(seed);
            }
            default -> orb(t, InkLooks.stuff(InkLook.of(nature)), at, way, s * 0.55f * up, age, seed);
        }
    }

    /** A real ball of fire, its back torn into tongues. */
    static void fire(InkTones t, int stuff, Vec3 at, Vec3 way, float r, float age, float seed) {
        body(r > 0.5f ? InkShapes.BIG_BALL : InkShapes.BALL, LUMP, stuff, t).at(at).facing(way).size(r).p(0.13f, 2.1f, 3.6f, 0.75f).q(2.3f, 0, 0, 0).ink(INK).seed(seed);
        // a hotter heart that shows where the outside tears
        body(InkShapes.BALL, LUMP, stuff, new InkTones(t.core(), t.core(), t.light(), t.mid(), t.dark())).at(at.add(way.normalize().scale(r * 0.1))).facing(way).size(r * 0.8f).p(0.1f, 2.6f, 5, 0.8f).q(1.2f, 0, 0, 0).seed(seed + 4);
        if (r > 0.45f) {
            Body lick = body(InkShapes.FLAME_RING, FLAMES, stuff, t).at(at).facing(way).turn(-Mth.HALF_PI, 0, 0); // up is backwards here
            lick.size(r * 0.82f, 1, r * 0.82f).p(r * 0.62f, 2.4f, 0.4f, 2.4f).q(0, -0.8f, 0, 0).ink(0.035f).seed(seed);
        }
        speed(t, at, way, r * 1.5f, age, seed);
    }

    static void speed(InkTones t, Vec3 at, Vec3 way, float s, float age, float seed) {
        body(InkShapes.LINES, LINES, STROKE, t).at(at).facing(way).p(s * 0.95f, s * 1.8f, 0.012f + s * 0.026f, s * 4).life(age / 7, 0).seed(seed);
    }

    private static void drop(InkTones t, int stuff, Vec3 at, Vec3 way, float r, float seed) {
        body(InkShapes.BIG_BALL, LUMP, stuff, t).at(at).facing(way).size(r).p(0.08f, 2.2f, 3, 1.6f).q(0.9f, 0, 0, 0).ink(INK).seed(seed);
        body(InkShapes.FEW_PUFFS, PIECES, stuff, t).at(at).facing(way).turn(Mth.HALF_PI, 0, 0).size(r * 0.7f, -r * 3.6f, r * 0.7f).p(r * 0.26f, 1.2f, 0, 0.6f).q(0, 0, 0, 1).life((InkPass.seconds(0) * 1.7f + seed) % 1, 0).ink(0.025f).seed(seed);
        speed(t, at, way, r * 1.6f, InkPass.seconds(0) * 20, seed);
    }

    /** A long spear of water, its shaft twisting and its end torn off in drops. */
    private static void spear(InkTones t, Vec3 at, Vec3 way, float long_, float thick, float age, float seed) {
        Vec3 ahead = way.normalize(), side = ahead.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(ahead);
        for (int strand = 0; strand < 3; strand++) {
            Body b = body(InkShapes.TUBE, SPINE, WATER, t);
            for (int i = 0; i < 12; i++) {
                float k = i / 11f, g = strand * 2.0944f + k * 9 - age * 0.8f, r = strand == 0 ? 0 : thick * 1.25f * Mth.sin(k * 2.9f);
                Vec3 p = at.add(ahead.scale(long_ * (k - 0.8))).add(side.scale(Math.cos(g) * r)).add(up.scale(Math.sin(g) * r));
                b.spine(i, p.x, p.y, p.z, thick * (strand == 0 ? 1 : 0.45f) * (k > 0.8f ? (1 - k) * 5 + 0.04f : 0.35f + 0.65f * k));
            }
            b.size(1, 1, long_).p(0, 1, 0.12f, 6).ink(strand == 0 ? INK : 0.025f).seed(seed + strand);
        }
        body(InkShapes.FEW_PUFFS, PIECES, WATER, t).at(at.subtract(ahead.scale(long_ * 0.5))).facing(way).turn(Mth.HALF_PI, 0, 0).size(thick, -long_ * 0.8f, thick).p(thick * 0.5f, 1.2f, 0, 0.6f).q(0, 0, 0, 1).life((InkPass.seconds(0) * 2.1f + seed) % 1, 0).ink(0.02f).seed(seed);
        speed(t, at, way, thick * 3, age, seed);
    }

    private static void orb(InkTones t, int stuff, Vec3 at, Vec3 way, float r, float age, float seed) {
        body(InkShapes.BIG_BALL, LUMP, stuff, t).at(at).facing(way).size(r).p(0.05f, 3, 5, 0.4f).q(0.8f, 0, 0, 0).ink(INK).seed(seed);
        speed(t, at, way, r * 1.6f, age, seed);
    }

    private static void beast(Vec3 at, Vec3 way, float s, float age, float seed) {
        body(InkShapes.BIG_BALL, LUMP, SHADOW, BEAST).at(at).size(s * 0.62f).p(0.05f, 3, 8, 0).ink(0.09f).seed(seed);
        body(InkShapes.LINES, LINES, STROKE, BEAST).at(at).size(1, s * 0.4f, 1).p(s * 0.9f, 1, 0.06f, 2).q(3, 0, 0, 0).life(age / 8, 0).seed(seed);
        speed(BEAST, at, way, s, age, seed);
    }

    static void lance(InkTones t, int stuff, Vec3 at, Vec3 way, float long_, float thick, float age, float seed) {
        Body b = body(InkShapes.ONE_CRYSTAL, LUMP, stuff, t).at(at).facing(way).turn(Mth.HALF_PI, 0, 0);
        b.place.rotateY(age * 0.5f).translate(0, -long_ * 0.6f, 0);
        b.size(long_ * 0.55f * thick, long_, long_ * 0.55f * thick).ink(0.05f).seed(seed);
        speed(t, at, way, long_ * 0.3f, age, seed);
    }

    /** A head in front, its body laid along the way it came, winding. */
    private static void dragon(JutsuProjectile ball, InkLook look, InkTones t, Vec3 at, Vec3 way, float s, float age, float partial, float seed) {
        int stuff = InkLooks.stuff(look);
        float r = s * 0.62f;
        Vec3 ahead = way.normalize(), side = ahead.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(ahead);
        Vec3[] line = new Vec3[12];
        line[0] = at;
        Iterator<Vec3> past = ball.past.iterator();
        Vec3 last = at, next = past.hasNext() ? past.next() : at.subtract(way);
        double long_ = r * 13, step = long_ / 11, left = step;
        int i = 1;
        while (i < 12) { // walk back along where it was, a step at a time
            double gap = last.distanceTo(next);
            if (gap >= left && gap > 1e-6) {
                last = last.lerp(next, left / gap);
                line[i++] = last;
                left = step;
            } else {
                left -= gap;
                last = next;
                if (!past.hasNext()) {
                    break;
                }
                next = past.next();
            }
        }
        int known = i;
        double have = (known - 1) * step;
        Body b = body(InkShapes.TUBE, SPINE, stuff, t), f = body(InkShapes.FINS, SPINE, stuff, t);
        for (int k = 0; k < 12; k++) { // as much of it as has come out yet, tail first
            double want = have * (11 - k) / 11 / step;
            int lo = Math.min(known - 1, (int) want);
            Vec3 p = line[lo].lerp(line[Math.min(known - 1, lo + 1)], want - lo);
            float along = k / 11f;
            double wind = Math.sin(want * 0.9 - age * 0.38) * r * 1.15 * (1 - along) * Math.min(1, (11 - k) * 0.5), lift = Math.cos(want * 0.75 - age * 0.3) * r * 0.55 * (1 - along);
            p = p.add(side.scale(wind)).add(up.scale(lift));
            float thick = r * 0.62f * (0.16f + 0.84f * (float) Math.pow(along, 0.5));
            b.spine(k, p.x, p.y, p.z, thick);
            f.spine(k, p.x, p.y, p.z, thick);
        }
        b.size(1, 1, (float) Math.max(1, have)).p(0, 1, stuff == FIRE ? 0.16f : 0.08f, 5).ink(INK).seed(seed);
        f.size(1, 1, (float) Math.max(1, have)).p(0, 1, 0, 0).ink(INK).seed(seed + 3).bothSides();
        float open = 0.62f + 0.3f * Mth.sin(age * 0.35f);
        InkHeads.dragon(q -> q.at(at).facing(way), stuff, t, InkLooks.BONE, stuff == FIRE ? InkLooks.BONE : InkLooks.EYES, r * 1.25f, open, stuff == ICE ? 0 : stuff, INK, 0, seed);
        InkKinds.whiskers(t, stuff, at, ahead, r * 1.25f, age, 0, seed);
        speed(t, at, way, r * 1.6f, age, seed);
    }

    @Override
    public ResourceLocation getTextureLocation(JutsuProjectile ball) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
