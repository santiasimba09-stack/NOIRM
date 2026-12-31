package com.noirm.vfx;

import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.clan.Nature;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The look of five combined natures (the chakra wave, share A). Each has its own palette and its
 * own sprite, so they never read as each other:
 * <ul>
 *   <li><b>Ice</b>: crystalline, cold and glinting. Faceted {@link VfxKind#CRYSTAL} clusters, white
 *       glints, pale frost mist and frost light on the ground.</li>
 *   <li><b>Lava</b>: glowing cellular {@link VfxKind#MAGMA} plates with black crust, a deep orange
 *       heat glow, black smoke and dripping lava.</li>
 *   <li><b>Boil</b>: thick white-grey {@link VfxKind#STEAM} billows that roll and rise, with a
 *       faint hot-pink heat shimmer under them.</li>
 *   <li><b>Storm</b>: dark blue-black thunderclouds (soot) with blue-black lasers: a white-hot core
 *       inside a deep blue sheath and black flecks, crackling with bolts.</li>
 *   <li><b>Explosion</b>: a white flash, then fire, then smoke rings rolling out along the ground
 *       and up the column. Clay is pale and chalky.</li>
 * </ul>
 * Every big effect follows the house rule: a strong first frame, then a slower decay. Works on
 * both sides like {@link Vfx} (projectile trails run on the client, impacts on the server).
 */
public final class KekkeiVfxA {
    // Ice
    public static final int ICE_WHITE = 0xF4FDFF;
    public static final int ICE_PALE = 0xBDEEFF;
    public static final int ICE_BLUE = 0x4FC4F0;
    public static final int ICE_DEEP = 0x0E3A80;
    // Lava
    public static final int LAVA_HOT = 0xFFE890;
    public static final int LAVA_ORANGE = 0xFF5A08;
    public static final int LAVA_COOLED = 0x2A0E08;
    public static final int LAVA_SMOKE = 0x140C0A;
    // Quicklime (the Lava user's cement)
    public static final int LIME = 0xE6E2D6;
    public static final int LIME_SHADE = 0x8C887E;
    // Boil
    public static final int STEAM_WHITE = 0xF6F6F4;
    public static final int STEAM_GREY = 0xA8A4A4;
    public static final int STEAM_HEAT = 0xFFB8A0;
    public static final int ACID = 0xE8F0B0;
    // Storm
    public static final int STORM_CORE = 0xF2FAFF;
    public static final int STORM_BLUE = 0x2A6CFF;
    public static final int STORM_DEEP = 0x0A1A6A;
    public static final int STORM_BLACK = 0x060818;
    public static final int CLOUD_DARK = 0x1A1E2E;
    // Explosion
    public static final int BLAST_WHITE = 0xFFFFF4;
    public static final int BLAST_SMOKE = 0x3A3634;
    public static final int CLAY = 0xEDE4D2;
    public static final int CLAY_SHADE = 0xB0A48C;

    private KekkeiVfxA() {}

    // ================================================================ building blocks

    /**
     * The biggest single sprite we draw. Larger ones look blocky, and the client drops a sprite
     * that would swallow the camera, so a self-centred blast would vanish: big flashes are built
     * from several of these instead ({@link #flashCloud}).
     */
    public static final float MAX_SPRITE = 3.5f;

    public static float big(float size) {
        return Math.min(size, MAX_SPRITE);
    }

    /** A flash of light filling a sphere of {@code r}: several capped glows instead of one huge one. */
    public static void flashCloud(Level level, Vec3 at, int color, int end, float r, int life) {
        Vfx.burst(level, Vfx.glow(color, end, Math.max(0.9f, r * 1.4f), r, life), at, 1, 0, 0);
    }


    public static VfxOptions crystal(float size, float endSize, int life, float gravity) {
        return new VfxOptions(VfxKind.CRYSTAL, 0xFFFFFF, 0xCFEFFF, size, endSize, life, gravity, 0.94f);
    }

    public static VfxOptions magma(float size, float endSize, int life, float gravity) {
        return new VfxOptions(VfxKind.MAGMA, 0xFFFFFF, 0x7A3A24, size, endSize, life, gravity, 0.93f);
    }

    public static VfxOptions steam(int color, float size, int life) {
        return new VfxOptions(VfxKind.STEAM, color, STEAM_GREY, size, size * 2.0f, life, -0.012f, 0.9f);
    }

    public static VfxOptions frost(float size, int life) {
        return new VfxOptions(VfxKind.SMOKE, ICE_PALE, 0xE8F8FF, size, size * 2.2f, life, -0.002f, 0.9f);
    }

    public static VfxOptions glint(float size, int life) {
        return new VfxOptions(VfxKind.SPARK, 0xFFFFFF, ICE_PALE, size, size * 0.3f, life, 0.01f, 0.9f);
    }

    public static VfxOptions heat(float size, int life) {
        return new VfxOptions(VfxKind.GLOW, LAVA_HOT, LAVA_ORANGE, size, size * 0.6f, life, 0f, 0.9f);
    }

    public static VfxOptions blackSmoke(float size, int life) {
        return new VfxOptions(VfxKind.SOOT, LAVA_SMOKE, 0x3A302C, size, size * 2f, life, -0.008f, 0.92f);
    }

    public static VfxOptions stormCloud(float size, int life) {
        return new VfxOptions(VfxKind.SOOT, CLOUD_DARK, STORM_BLACK, size, size * 1.3f, life, 0f, 0.9f);
    }

    public static VfxOptions clay(float size, int life) {
        return new VfxOptions(VfxKind.STEAM, CLAY, CLAY_SHADE, size, size, life, 0f, 1f);
    }

    /** Light lying on the ground. */
    public static void groundLight(Level level, Vec3 at, int color, int end, float radius, int life) {
        Vfx.burst(level, new VfxOptions(VfxKind.GROUND_GLOW, color, end, radius, radius * 1.2f, life, 0f, 1f), FireVfx.floorBelow(level, at, 4), 1, 0, 0);
    }


    /** A projectile's impact in one of these natures; false = not ours. */
    public static boolean impact(ServerLevel level, Nature nature, Vec3 at, float radius) {
        if (nature == null) {
            return false;
        }
        switch (nature) {
            case ICE -> iceShatter(level, at, Math.max(0.7f, radius));
            case LAVA -> lavaSplash(level, at, Math.max(0.7f, radius));
            case BOIL -> steamBurst(level, at, Math.max(0.8f, radius));
            case EXPLOSION -> blast(level, at, Math.max(0.9f, radius));
            default -> {
                return false;
            }
        }
        return true;
    }

    // ================================================================ ice




    /**
     * Ice shattering on impact: a white flash, crystals bursting outward and falling, a pale frost
     * ring on the ground, glints, then a cold mist settling.
     */
    public static void iceShatter(Level level, Vec3 at, float r) {
        Ink.of(InkKind.SLIVERS, InkLook.ICE).at(at).size(r).life(22).near().send(level);
        Ink.of(InkKind.FLASH, InkLook.ICE).at(at).size(r * 0.8).life(7).near().send(level);
        if (r < 1.5f) {
            Ink.of(InkKind.PUFF, InkLook.COLOR).edge(0xDCF2FF).at(at).size(r * 0.45).life(20).near().send(level);
            return;
        }
        Vec3 floor = FireVfx.floorBelow(level, at, 4);
        Ink.of(InkKind.SPIKES, InkLook.ICE).at(floor).size(r * 1.15).wide(r * 0.7).power(1).life(46).near().send(level);
        Ink.of(InkKind.SPIKE_RING, InkLook.ICE).at(floor).size(r * 0.6).wide(r * 1.1).life(40).near().send(level);
        Ink.of(InkKind.MIST, InkLook.WHITE).at(floor).size(r * 1.2).wide(0.9).life(34).near().send(level);
        if (r >= 2.5f) {
            Vfx.quake(level, at, Math.min(1f, r * 0.12f), r * 5);
        }
    }

    /** One tick of ground freezing over in a ring from {@code inner} to {@code outer}: frost light, crystals sprouting, mist. */
    public static void frostRing(Level level, Vec3 center, float inner, float outer) {
        Ink.of(InkKind.SPIKE_RING, InkLook.ICE).at(center).size(0.8 + outer * 0.26).wide(outer).life(54).near().send(level);
        Ink.of(InkKind.POOL, InkLook.ICE).at(center).size(outer).life(60).near().send(level);
    }

    /**
     * One tick of an ice mirror: a tall pane of crystal, white glints running down its face. The
     * pane faces {@code normal} (toward the dome's centre).
     */
    public static void mirror(Level level, Vec3 base, Vec3 normal, float width, float height, boolean flash) {
        Ink.of(InkKind.PANE, InkLook.ICE).at(base).along(normal).size(height).wide(width).life(12).near().key(0x4600000 + (BlockPos.containing(base.scale(4)).hashCode() & 0xFFFFF)).send(level);
        if (flash) {
            Ink.of(InkKind.FLASH, InkLook.ICE).at(base.add(normal.scale(0.5)).add(0, height * 0.5, 0)).size(0.9).life(6).near().send(level);
        }
    }

    // ================================================================ lava


    /**
     * Lava splashing on impact: a deep orange flash (never white), magma plates flung out and
     * falling, a pool of glow on the ground, a column of black smoke.
     */
    public static void lavaSplash(Level level, Vec3 at, float r) {
        Ink.of(InkKind.SPLASH, InkLook.LAVA).at(at).size(r).life(26).near().send(level);
        Ink.of(InkKind.BLAST, InkLook.LAVA).at(at).size(r * 0.75).life((int) (22 + r * 6)).near().send(level);
        if (level instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LAVA, at.x, at.y, at.z, (int) (3 + r * 2), r * 0.4, 0.2, r * 0.4, 0);
        }
        if (r >= 2.5f) {
            Vfx.quake(level, at, Math.min(1.2f, r * 0.15f), r * 6);
        }
    }

    /** One tick of molten ground: magma plates bubbling up, heat light, smoke. */
    public static void moltenGround(Level level, Vec3 center, float radius) {
        Ink.of(InkKind.POOL, InkLook.LAVA).at(center).size(radius).life(8).near().send(level);
        if (level.random.nextInt(4) == 0) {
            Vfx.one(level, FireVfx.ember(24), center.add(level.random.nextGaussian() * radius * 0.5, 0.2, level.random.nextGaussian() * radius * 0.5), new Vec3(0, 0.07, 0));
        }
    }

    /** One tick of an erupting vent: a fountain of magma thrown up, a glowing throat, a pillar of black smoke. */
    public static void eruption(Level level, Vec3 vent, float power) {
        Ink.of(InkKind.PILLAR, InkLook.LAVA).at(vent).size(2.6 * power).wide(0.55 * power).life(14).near().send(level);
        if (level.getGameTime() % 5 == 0) {
            Ink.of(InkKind.SPLASH, InkLook.LAVA).at(vent).size(1.1 * power).life(20).send(level);
            Ink.of(InkKind.PUFF, InkLook.SMOKE).at(vent.add(0, 3 * power, 0)).size(1.2 * power).life(40).send(level);
        }
    }

    /** Quicklime in flight: a grey-white glob of setting cement. */
    public static void limeGlob(Level level, Vec3 at, Vec3 motion, float size) {
        Ink.of(InkKind.BALL, InkLook.CLAY).at(at).size(size * 1.1).life(3).near().send(level);
    }

    /** A body set in quicklime: grey cement climbing it, hardening chips, white dust. */
    public static void limeEncase(Level level, Entity body, float progress) {
        Ink.of(InkKind.ENCASE, InkLook.CLAY).on(body).size(body.getBbWidth() * 0.62).wide(body.getBbHeight()).life(6).key(body, 11).send(level);
    }

    /** Lava armour: magma plates crawling over the body, heat haze and smoke rising off it. */
    public static void lavaArmor(Level level, Entity body, int tick) {
        if (tick % 3 == 0) {
            Ink.of(InkKind.AURA, InkLook.LAVA).on(body).size(0.5).power(0.45).life(8).key(body, 12).send(level);
        }
        if (level.random.nextInt(3) == 0) {
            Vfx.one(level, FireVfx.ember(18), body.position().add(level.random.nextGaussian() * 0.3, body.getBbHeight() * level.random.nextDouble(), level.random.nextGaussian() * 0.3), new Vec3(0, 0.05, 0));
        }
    }

    // ================================================================ boil

    /** Unrivalled Strength: jets of steam out of shoulders and back, harder with every stride; the body glows with heat. */
    public static void vents(Level level, Entity body, int tick) {
        Vec3 back = Vec3.directionFromRotation(0, body.getYRot()).scale(-1), side = new Vec3(-back.z, 0, back.x);
        double hard = 1 + Math.min(1.5, body.getDeltaMovement().horizontalDistance() * 4) + 0.35 * Math.sin(tick * 0.4);
        for (int k = 0; k < 4 && tick % 4 == 0; k++) {
            int s = k % 2 == 0 ? 1 : -1;
            Vec3 at = new Vec3(0, body.getBbHeight() * (k < 2 ? 0.8 : 0.58), 0).add(side.scale(s * body.getBbWidth() * (k < 2 ? 0.42 : 0.3))).add(back.scale(body.getBbWidth() * 0.3));
            Ink.of(InkKind.JET, InkLook.STEAM).on(body).at(at).to(at.add(back.scale(0.8 * hard)).add(side.scale(s * 0.55 * hard)).add(0, (k < 2 ? 0.75 : 0.15) * hard, 0)).size(0.24 * hard).life(7).key(body, 11 + k).send(level);
        }
        if (tick % 8 == 0) {
            Ink.of(InkKind.AURA, InkLook.BOIL).on(body).size(0.35).power(0.7).life(12).key(body, 15).send(level);
        }
    }

    /** A burst of boiling steam: a hot flash under thick billows rolling outward and up. */
    public static void steamBurst(Level level, Vec3 at, float r) {
        Ink.of(InkKind.BLAST, InkLook.STEAM).at(at).size(r).power(-1).life((int) (20 + r * 5)).near().send(level);
    }

    /** One tick of a cone of steam along {@code dir} ({@code color} tints it: acid is faintly yellow). */
    public static void steamCone(Level level, Vec3 from, Vec3 dir, double range, int color) {
        boolean acid = color == ACID; // acid: the colour of bile
        Ink.of(InkKind.JET, acid ? InkLook.ACID : InkLook.STEAM).at(from.add(dir.scale(0.4))).to(from.add(dir.scale(range))).size(0.8 + range * 0.24).life(16).near().key(0x4700000 + (BlockPos.containing(from.scale(8)).hashCode() & 0xFFFFF)).send(level);
    }

    /** One tick of a geyser column {@code height} tall: a scalding jet of water and steam. */
    public static void geyser(Level level, Vec3 base, float height, float width) {
        Ink.of(InkKind.WHIRL, InkLook.WATER).at(base).size(Math.max(0.5, height)).wide(width * 0.7).life(5).near().send(level);
        if (level.getGameTime() % 5 == 0) {
            Ink.of(InkKind.PUFF, InkLook.STEAM).at(base.add(0, height * 0.9, 0)).size(width * 1.2).life(26).send(level);
            Ink.of(InkKind.SPLASH, InkLook.WATER).at(base).size(width).life(14).send(level);
        }
    }

    /** The ground hissing before a geyser: thin wisps and bubbles, a small warm glow. */
    public static void hiss(Level level, Vec3 base, float width) {
        if (level.getGameTime() % 4 == 0) {
            Ink.of(InkKind.PUFF, InkLook.STEAM).at(base.add(0, 0.2, 0)).size(width * 0.45).life(16).send(level);
        }
    }

    /** Boiling vapour armour: steam pouring off the body, thickest at the shoulders, a wake behind. */
    public static void vapourArmor(Level level, Entity body, Vec3 motion) {
        if (level.getGameTime() % 3 == 0) {
            Ink.of(InkKind.AURA, InkLook.STEAM).on(body).size(0.7).power(0.8).life(8).key(body, 13).send(level);
            Vec3 way = motion.horizontalDistanceSqr() > 0.01 ? motion.normalize() : body.getLookAngle().multiply(1, 0, 1).normalize(), side = new Vec3(-way.z, 0, way.x);
            for (int k = -1; k <= 1; k += 2) { // steam shot out of its elbows, backwards
                Vec3 elbow = new Vec3(0, body.getBbHeight() * 0.62, 0).add(side.scale(k * body.getBbWidth() * 0.6));
                Ink.of(InkKind.JET, InkLook.STEAM).on(body).at(elbow).to(elbow.subtract(way.scale(1.6)).add(side.scale(k * 0.7)).add(0, 0.5, 0)).size(0.34).life(6).key(body, 15 + (k + 1) / 2).send(level);
            }
        }
    }

    /** One tick of a pressure dome: steam swirling on a hemisphere of {@code radius}, tighter and hotter as it builds. */
    public static void pressureDome(Level level, Vec3 center, float radius, float progress, int tick) {
        for (int i = 0; i < 2; i++) { // a wall of steam running round and round
            double a = tick * 0.5 + i * Math.PI;
            Ink.of(InkKind.PUFF, InkLook.BOIL).at(center.add(Math.cos(a) * radius * 0.85, 0.4 + radius * progress * 0.7, Math.sin(a) * radius * 0.85)).size(radius * 0.5).life(16).send(level);
        }
        if (tick % 4 == 0) {
            Ink.of(InkKind.PUFF, InkLook.BOIL).at(center.add(0, radius * (0.5 + 0.5 * progress), 0)).size(radius * 0.8).life(20).send(level);
        }
        Ink.of(InkKind.LINES_ROUND, InkLook.WHITE).at(center.add(0, 0.3, 0)).size(radius * 1.15).wide(radius).life(6).near().send(level);
    }

    // ================================================================ storm

    /** A dark thundercloud of {@code radius}: blue-black billows, a flicker of light inside. */
    public static void cloud(Level level, Vec3 center, float radius, boolean flicker) {
        cloud(level, center, radius, 9);
    }

    /** The same for one that stands by itself for {@code life} ticks. */
    public static void cloud(Level level, Vec3 center, float radius, int life) {
        Ink.of(InkKind.THUNDERHEAD, InkLook.STORM).at(center).size(radius).life(life).near().send(level);
    }

    /** A ray that swings {@code bend} out of its way, to the side {@code round} (turns). */
    public static void ray(Level level, Vec3 from, Vec3 to, float width, double bend, double round, int life) {
        Ink.of(InkKind.RAY, InkLook.STORM).at(from).to(to).size(width).wide(bend).power(round).life(life).send(level);
    }

    /**
     * A laser of the Storm release from {@code from} to {@code to}: a white-hot core inside a deep
     * blue sheath, black flecks spinning round it, bolts crackling along it, a burst at the end.
     */
    public static void laser(Level level, Vec3 from, Vec3 to, float width) {
        Ink.of(InkKind.BEAM, InkLook.STORM).at(from).to(to).size(width * 0.95).power(1).life(5).near().send(level);
        Ink.of(InkKind.FLASH, InkLook.STORM).at(to).size(width * 4).life(6).near().send(level);
    }

    /** A dark cloud gathering in the hands before a laser fires (the anticipation). */
    public static void laserCharge(Level level, Vec3 hands, float progress) {
        Ink.of(InkKind.GATHER, InkLook.STORM).at(hands).size(0.3 + 0.5 * progress).wide(8).life(5).near().send(level);
    }

    /** One slice of a crackling storm tide: dark charged water, arcs running over its crest. */
    public static void tideSlice(Level level, Vec3 base, double height, Vec3 dir) {
        Ink.of(InkKind.FLAME_ROW, InkLook.WATER).at(base).along(dir).size(1.2).wide(2.6).power(height).life(6).near().send(level);
        if (level.random.nextInt(3) == 0) {
            Ink.of(InkKind.ARCS, InkLook.STORM).at(base).size(1.1).wide(3).power(height).life(5).near().send(level);
        }
    }

    // ================================================================ explosion


    /**
     * An explosion the Explosion release's way: a <b>white flash</b> that fills the eye first, then
     * <b>fire</b> (flame cells and a hot core), then <b>smoke rings</b>: a ring rolling out along
     * the ground and one rising up the smoke column. Returns true.
     */
    public static boolean blast(Level level, Vec3 at, float r) {
        Ink.of(InkKind.BLAST, InkLook.EXPLOSION).at(at).size(r).life((int) (26 + r * 9)).near().send(level);
        if (r >= 2.5f) {
            Vfx.quake(level, at, Math.min(1.4f, r * 0.18f), r * 6);
        }
        return true;
    }

    /**
     * A ring of smoke puffs at height {@code at}: {@code count} puffs on a circle of {@code radius},
     * each flying outward at {@code speed} (and rising at {@code rise}).
     */
    public static void smokeRing(Level level, Vec3 at, float radius, float speed, int count, float puff, float rise) {
        Ink.of(InkKind.SKIRT, InkLook.SMOKE).at(at).size(radius + speed * 8).wide(Math.min(1, puff * 0.6)).life(34).near().send(level);
    }

    /** The charge before a self-centred blast: light leaking through cracks in the body, the air pulled in. */
    public static void bodyCracks(Level level, Entity body, float progress) {
        Ink.of(InkKind.AURA, InkLook.EXPLOSION).on(body).size(0.3 + 0.8 * progress).power(progress).life(6).key(body, 14).send(level);
        Ink.of(InkKind.LINES_IN, InkLook.EXPLOSION).at(body.position().add(0, body.getBbHeight() * 0.5, 0)).size(1.2 + progress).life(8).near().send(level);
    }
}
