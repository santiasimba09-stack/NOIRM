package com.noirm.vfx;

import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.clan.Nature;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The spirit and body natures and medical ninjutsu (docs/CHAKRA_WAVE.md, "Yin, Yang, Yin-Yang,
 * Medical"), each with its own look:
 * <ul>
 *   <li><b>Yin</b>: dark violet-black. Ink (solid, unlit near-black puffs) with violet light at its
 *       rim: shadows that run over the ground, tendrils that wind up a body, phantoms and illusions
 *       that shatter like glass when broken.</li>
 *   <li><b>Yang</b>: warm golden-white. A bright, solid body glow: a white-hot core, gold body,
 *       light rising off the outline.</li>
 *   <li><b>Yin-Yang</b>: white light and black ink swirled together, never mixed into grey.</li>
 *   <li><b>Medical</b>: soft green, slow and calm: motes rising gently, nothing violent. Poisons
 *       are the exception: sickly violet mist with green specks.</li>
 * </ul>
 * Works on both sides like {@link Vfx}. Counts stay small; the client thins them with distance.
 */
public final class SpiritVfx {
    public static final Vfx.Palette YIN = Vfx.palette(Nature.YIN);
    public static final Vfx.Palette YANG = Vfx.palette(Nature.YANG);
    public static final Vfx.Palette YIN_YANG = new Vfx.Palette(0xFFFFFF, 0xE8E4FF, 0x08060E, 0xFFFFFF);
    public static final Vfx.Palette MEDICAL = new Vfx.Palette(0xF2FFF4, 0x5CE08A, 0x0E4A2A, 0xC8FFE0);
    public static final Vfx.Palette POISON = new Vfx.Palette(0xF0D8FF, 0x7A3AA8, 0x1A0A24, 0x9ACD32);
    /** Ink: almost black with a violet cast. */
    public static final int INK = 0x0A0612;
    private static final int LIFE_RED = 0xC0102A;

    private SpiritVfx() {}

    // ---------------------------------------------------------------- building blocks

    /** A solid ink puff (not a light: it reads dark against anything). */
    public static VfxOptions ink(float size, int life) {
        return new VfxOptions(VfxKind.SOOT, INK, 0x000000, size, size * 1.4f, life, -0.002f, 0.86f);
    }

    /** The same for one caster's shadow ({@code which} of several), its owner's until it lets go. */
    public static void shadow(Level level, Entity caster, int which, Vec3 from, Vec3 to, float width) {
        Ink.of(InkKind.SHADOW, InkLook.SHADOW).at(from).to(to).size(width).life(7).key(caster, 22 + which).send(level);
    }

    /** Everything thrown back from a point: air only, no fire in it. */
    public static void push(Level level, Vec3 at, double radius) {
        Ink.of(InkKind.PUSH, InkLook.WIND).at(at).size(radius).life((int) (12 + radius)).send(level);
        Ink.of(InkKind.SKIRT, InkLook.EARTH).at(at.add(0, -0.8, 0)).size(radius * 0.9).wide(1.1).life(26).send(level);
        Ink.of(InkKind.STONES, InkLook.EARTH).at(at.add(0, -0.8, 0)).size(radius * 0.5).life(24).send(level);
    }

    /** A violet rim light for ink. */
    public static VfxOptions rim(float size, int life) {
        return Vfx.glow(YIN.mid(), YIN.edge(), size, size * 0.3f, life);
    }

    private static Vec3 jitter(RandomSource random, double scale) {
        return new Vec3(random.nextGaussian() * scale, random.nextGaussian() * scale, random.nextGaussian() * scale);
    }

    // ---------------------------------------------------------------- Yin

    /**
     * A shadow running over the ground from {@code from} to {@code to}: a solid ink band with violet
     * light flickering along its edges and a flare at its tip.
     */
    public static void shadowPath(Level level, Vec3 from, Vec3 to, float width) {
        Ink.of(InkKind.SHADOW, InkLook.SHADOW).at(from).to(to).size(width).life(6).near().send(level);
    }

    /**
     * Ink tendrils winding up {@code target}: three strands climbing to {@code progress} (0..1) of
     * its height, a violet glint at each tip.
     */
    public static void inkWrap(Level level, Entity target, float progress) {
        Ink.of(InkKind.GRIP, InkLook.SHADOW).on(target).size(target.getBbWidth() * 0.5).wide(target.getBbHeight()).power(progress).life(7).key(target, 15).send(level);
    }

    /** A spike of ink bursting up out of the ground at {@code base}, {@code height} tall, tipped with violet. */
    public static void inkSpike(Level level, Vec3 base, float height) {
        Ink.of(InkKind.NEEDLES, InkLook.SHADOW).at(base.add(0, height * 0.42, 0)).size(1.15).wide(height).life(40).near().send(level);
    }

    /**
     * A phantom body of ink and violet light at {@code feet}: a false image of someone (False
     * Surroundings' decoy, the genjutsu phantom behind a bound victim).
     */
    public static void phantom(Level level, Vec3 feet, float height, float yawRad) {
        Ink.of(InkKind.AURA, InkLook.SHADOW).at(feet).size(0.5).wide(0.7).power(0.4).life(6).near().send(level);
    }

    /**
     * The phantom tree of Tree Binding Death around {@code feet}: a dark trunk grows up just behind
     * the victim ({@code back}: the flat direction away from the caster, so the victim stays in
     * view; {@code progress} 0..1), branches wrap their arms, violet light hangs in the crown.
     */
    public static void illusionTree(Level level, Vec3 feet, Vec3 back, float height, float progress) {
        Vec3 root = feet.add(back.scale(0.9)), top = root.add(0, height * 2.2 * Math.max(0.15, progress), 0);
        Ink.of(InkKind.ARM, InkLook.WOOD).at(root).to(top).size(0.42).life(6).near().send(level);
        if (progress > 0.4) {
            Vec3 side = new Vec3(-back.z, 0, back.x);
            for (int k = -1; k <= 1; k += 2) {
                Ink.of(InkKind.ARM, k < 0 ? InkLook.WOOD : InkLook.LEAVES).at(root.add(0, height * 0.7, 0)).to(feet.add(side.scale(k * 0.8)).add(0, height * 0.75, 0)).size(0.17).wide(0.5).life(6).near().send(level);
            }
        }
    }

    /** A genjutsu taking hold of {@code target}: an ink ring closing in, a violet spiral, the light dimming. */
    public static void takeHold(Level level, Entity target) {
        Ink.of(InkKind.LINES_IN, InkLook.YIN).at(target.position().add(0, target.getBbHeight() * 0.85, 0)).size(1.1).life(12).send(level);
        for (int i = 0; i < 3; i++) { // leaves out of nowhere, turning round them
            Ink.of(InkKind.SLIVERS, InkLook.LEAVES).at(target.position().add(0, 0.5 + i * 0.6, 0)).size(0.55 + i * 0.12).life(26 + i * 5).send(level);
        }
    }

    /** A genjutsu breaking: the false world shatters into violet shards, with a crisp white ring. */
    public static void shatter(Level level, Vec3 at) {
        Ink.of(InkKind.SLIVERS, InkLook.YIN).at(at).size(0.9).life(16).near().send(level);
        Ink.of(InkKind.FLASH, InkLook.YIN).at(at).size(0.7).life(6).near().send(level);
    }

    // ---------------------------------------------------------------- Yang

    /** A solid golden glow over a body: a white-hot core at the chest, gold light rising off the outline. */
    public static void yangGlow(Level level, Entity body, int count) {
        Ink.of(InkKind.AURA, InkLook.YANG).on(body).size(0.25 + count * 0.12).power(0.4).life(8).key(body, 16).send(level);
    }

    /** A burst of life: a white-gold flash and gold motes flying out, a ring at the feet. */
    public static void yangBurst(Level level, Vec3 feet, float height, float radius) {
        Ink.of(InkKind.FLASH, InkLook.YANG).at(feet.add(0, height * 0.5, 0)).size(radius).life(8).near().send(level);
        Ink.of(InkKind.SHOCK, InkLook.YANG).at(feet).size(radius * 1.6).life(12).near().send(level);
        Ink.of(InkKind.LINES_UP, InkLook.YANG).at(feet).size(height).wide(radius).life(14).near().send(level);
    }

    /**
     * A giant fist of solid golden chakra, {@code size} across, at {@code at} facing {@code dir}:
     * a dense core, a gold shell, four knuckles on its front.
     */
    public static void fist(Level level, Vec3 at, Vec3 dir, float size) {
        Ink.of(InkKind.FIST, InkLook.YANG).at(at).along(dir).size(size).life(4).near().send(level);
    }

    /** Life drawn out of a body: red wisps flowing into the chest, turning gold there. */
    public static void lifeWisps(Level level, Entity body) {
        Ink.of(InkKind.LINES_IN, InkLook.BLOOD).at(body.position().add(0, body.getBbHeight() * 0.65, 0)).size(1.4).life(14).near().send(level);
    }

    // ---------------------------------------------------------------- Yin-Yang

    /**
     * White light and black ink swirling up together around {@code feet}: two strands, one white
     * glow, one ink, wound {@code turns} times over {@code height}.
     */
    public static void swirl(Level level, Vec3 feet, float radius, float height, float turns) {
        Ink.of(InkKind.LINES_ROUND, InkLook.YIN_YANG).at(feet).size(height).wide(radius).life(14).near().send(level);
    }

    /** A turning ball of yin and yang at {@code at}: a white half and a black half chasing each other. */
    public static void taiji(Level level, Vec3 at, float size) {
        Ink.of(InkKind.BALL, InkLook.YIN_YANG).at(at).size(size * 0.6).life(4).near().send(level);
    }

    /** Everything pulled into {@code at}: shrinking rings, white and black motes falling inward. */
    public static void implode(Level level, Vec3 at, float radius, int count) {
        Ink.of(InkKind.LINES_IN, InkLook.YIN_YANG).at(at).size(radius).life(12).near().send(level);
    }

    /** Everything thrown out of {@code at}: a white flash, an ink ring and a white ring racing out, black and white shards. */
    public static void explode(Level level, Vec3 at, float radius) {
        Ink.of(InkKind.BLAST, InkLook.YIN_YANG).at(at).size(Math.max(0.8, radius)).life((int) (22 + radius * 6)).near().send(level);
    }

    /**
     * A chakra hawk at {@code at} flying along {@code dir}: a white body with an ink-black head and
     * tail, wings flapping (one white, one black).
     */
    public static void hawk(Level level, Vec3 at, Vec3 dir, int seed) {
        Ink.of(InkKind.BIRD, InkLook.YIN_YANG).at(at).along(dir).size(0.75).seed(seed).life(4).key(seed * 37 + 5000000).send(level);
    }

    // ---------------------------------------------------------------- Medical

    /** Soft green light on a patient: motes rising slowly off them, a glow at the hands of the healer. */
    public static void mend(Level level, Entity patient, Vec3 hands, int count) {
        if (hands != null) {
            Ink.of(InkKind.FLAMES, InkLook.HEAL).at(hands.add(0, -0.12, 0)).size(0.16).power(0.42).life(5).near().send(level);
            Ink.of(InkKind.BALL, InkLook.HEAL).at(hands).size(0.17).life(5).near().send(level);
        }
        if (level.getGameTime() % 4 == 0 || count > 4) {
            Ink.of(InkKind.AURA, InkLook.HEAL).on(patient).size(count > 4 ? 0.5 : 0.25).power(0.15).life(10).key(patient, 17).send(level);
        }
    }

    /** A slow, calm green ring: a medic's circle or a healing pulse. */
    public static void pulse(Level level, Vec3 feet, float radius) {
        // one body mended: strokes of it rise, no ring
        Ink.of(InkKind.LINES_UP, InkLook.HEAL).at(feet).size(1.6).wide(radius > 2.5f ? radius * 0.9 : radius * 0.45).life(14).near().send(level);
    }

    /** A poison cloud of {@code radius}: violet mist rolling slowly, sickly green specks hanging in it. */
    public static void mist(Level level, Vec3 center, float radius, int count) {
        if (level.getGameTime() % 5 == 0) {
            Ink.of(InkKind.PUFF, InkLook.POISON).at(center).size(radius).life(32).send(level);
        }
    }

    /**
     * A medic's field on the ground around {@code center}: a slowly turning ring of green lights at
     * its rim, a soft pool in its middle, motes rising.
     */
    public static void field(Level level, Vec3 center, float radius, int lights) {
        Ink.of(InkKind.SEAL, InkLook.HEAL).at(center).size(radius).life(8).near().send(level);
        if (level.getGameTime() % 8 == 0) {
            Ink.of(InkKind.LINES_UP, InkLook.HEAL).at(center).size(1.6).wide(radius).life(16).send(level);
        }
    }

    /** The Hundred Healings seal: a violet diamond on the forehead and green lines spreading down from it. */
    public static void seal(Level level, Entity body, boolean opening) {
        Ink.of(InkKind.AURA, InkLook.PURPLE_LIGHTNING).on(body).size(opening ? 0.8 : 0.35).power(0.3).life(opening ? 26 : 12).key(body, 18).send(level);
        if (opening) {
            Ink.of(InkKind.SEAL, InkLook.HEAL).at(body.position()).size(2).life(30).near().send(level);
        }
    }
}
