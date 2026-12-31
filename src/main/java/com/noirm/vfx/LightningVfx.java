package com.noirm.vfx;

import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Lightning release, the way the owner's references draw it (docs/ART_STYLE.md, "Jutsu effects"):
 * blue-white, jagged and branching, never smooth. Arcs crawl over bodies (Lightning Armor), bolts
 * fork along the ground and between targets, sharp spark bursts flare at every contact point, and
 * a pale blue light pools on the ground under it all.
 *
 * <p>Bolts are drawn by the client ({@code client/BoltRenderer}); the style flags below ride in the
 * bolt packet's fork count (same wire format). Server side only for bolts; particles work on both.
 */
public final class LightningVfx {
    /** Bow the bolt sideways: an arc wrapping around a body. */
    public static final int ARC = 1 << 8;
    /** Keep it flat: forking along the ground. */
    public static final int GROUND = 1 << 9;
    /** Spark burst and a pool of light where it lands. */
    public static final int IMPACT = 1 << 10;
    /** Forks fork again. */
    public static final int FORKY = 1 << 11;

    /** Blue-white: the glow of the bolts. */
    public static final int BLUE_WHITE = 0x9FD4FF;
    /** The deeper blue of lesser arcs. */
    public static final int BLUE = Vfx.LIGHTNING;
    private static final int POOL = 0x2E5C9E;

    private LightningVfx() {}

    /** A crackling bolt with style {@code flags} (see the constants). */
    public static void bolt(Level level, Vec3 from, Vec3 to, int color, float width, int life, int branches, int flags) {
        Vfx.bolt(level, from, to, color, width, life, Math.min(8, branches) | flags);
    }

    /** A sharp spark burst at a contact point: shards of light and sparks flying. */
    public static void contact(Level level, Vec3 at, float size) {
        Ink.of(InkKind.FLASH, InkLook.LIGHTNING).at(at).size(size * 0.9).life(6).near().send(level);
        Vfx.burst(level, new VfxOptions(VfxKind.SPARK, 0xFFFFFF, BLUE_WHITE, 0.13f, 0.03f, 8, 0.04f, 0.86f), at, 5 + (int) (size * 4), size * 0.1, 0.3);
    }

    /** A pool of pale blue light on the ground (the glow lightning throws on its surroundings). */
    public static void pool(Level level, Vec3 ground, float radius, int life) {
        Vfx.burst(level, new VfxOptions(VfxKind.GROUND_GLOW, POOL, 0x0A1430, radius, radius * 1.2f, life, 0f, 1f),
                FireVfx.floorBelow(level, ground, 3), 1, 0, 0);
    }

    /**
     * Lightning Armor, every other tick: two or three arcs wrapping around the body at different
     * heights, one crawling from the feet up, a flickering blue-white shell of light, a pool of light
     * underfoot, and sparks snapping off the feet while moving.
     */
    public static void armor(Level level, Entity body, int tick, boolean full) {
        Ink.of(InkKind.AURA, InkLook.LIGHTNING).on(body).size(full ? 1 : 0.55).wide(full ? 1.15 : 0.8).power(full ? 0.9 : 0.35).life(6).key(body, 11).send(level);
        if (full && tick % 10 == 0) { // at its fullest the ground under it can't hold it
            Ink.of(InkKind.FORKS, InkLook.LIGHTNING).at(body.position()).size(2.4).wide(5).life(6).send(level);
        }
        Ink.of(InkKind.ARCS, InkLook.LIGHTNING).on(body).size(body.getBbWidth() * 0.75 + 0.15).wide(full ? 7 : 4).power(body.getBbHeight()).life(8).key(body, 7).send(level);
        Vec3 motion = body.getDeltaMovement();
        if (tick % 6 == 0 && motion.x * motion.x + motion.z * motion.z > 0.004) {
            Ink.of(InkKind.FORKS, InkLook.LIGHTNING).at(body.position()).size(1.6).wide(3).life(5).send(level);
        }
    }

    /**
     * Bolts racing outward from {@code center} along the ground, forking as they go, each ending
     * in a spark burst (Chidori Current, Kirin's landing, lightning blasts).
     */
    public static void groundForks(Level level, Vec3 center, float radius, int count) {
        Vec3 ground = new Vec3(center.x, Math.floor(center.y) + 0.1, center.z);
        Ink.of(InkKind.FORKS, InkLook.LIGHTNING).at(ground).size(radius).wide(count).life(12).near().send(level);
        Ink.of(InkKind.SKIRT, InkLook.SMOKE).at(ground).size(radius * 0.6).wide(0.6).life(18).near().send(level);
    }

    /**
     * Lightning bindings (Thunder Snare): three rings of short arcs snapped shut around the body
     * (ankles, waist, shoulders), arcs running between the rings, and a flicker of sparks.
     * {@code tick} staggers the rings so they crawl.
     */
    public static void shackle(Level level, Entity body, int tick) {
        Ink.of(InkKind.ARCS, InkLook.LIGHTNING).on(body).size(body.getBbWidth() * 0.7 + 0.15).wide(5).power(body.getBbHeight()).life(8).key(body, 8).send(level);
        Ink.of(InkKind.HOOP, InkLook.LIGHTNING).on(body).at(new Vec3(0, body.getBbHeight() * 0.5, 0)).size(body.getBbWidth() * 0.8 + 0.2).wide(0.07).life(8).key(body, 9).send(level);
    }

    /** A forking bolt between two points with a spark burst at the far end (chains, beams, strikes). */
    public static void forked(Level level, Vec3 from, Vec3 to, float width, int life) {
        bolt(level, from, to, BLUE_WHITE, width, life, 4, FORKY | IMPACT);
    }
}
