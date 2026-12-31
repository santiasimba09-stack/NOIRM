package com.noirm.weapon;

import com.noirm.Noirm;
import net.minecraft.resources.ResourceLocation;

/**
 * How a throwable ninja tool flies and hits. One per weapon; the numbers are explained in
 * {@code docs/WEAPONS.md}.
 *
 * @param damage     damage on a hit (before the thrower's stats and Sharpness)
 * @param speed      launch speed in blocks per tick (an arrow from a full bow is 3)
 * @param gravity    how fast it drops, per tick (an arrow drops 0.05)
 * @param cooldown   ticks before the same weapon can be thrown again
 * @param spin       degrees it turns per tick in flight
 * @param flat       true = spins flat like a disc (stars); false = flies point first (kunai, needles)
 * @param pierce     how many bodies it cuts through before it drops (the fūma's big blades)
 * @param fuse       ticks from sticking to the blast, 0 = no explosive tag
 * @param slowTicks  senbon: how long a hit numbs the target (Slowness II)
 * @param animation  the thrower's animation
 * @param scale      how big the renderer draws it
 * @param burst      a bomb: what comes out when it lands
 */
public record ThrowStats(float damage, float speed, float gravity, int cooldown, float spin, boolean flat,
                         int pierce, int fuse, int slowTicks, ResourceLocation animation, float scale, Burst burst) {
    /** What a thrown thing does where it lands, instead of sticking there. */
    public enum Burst {
        NONE,
        /** A thick cloud nobody sees through ({@link SmokeCloud}). */
        SMOKE,
        /** A white flash that blinds whoever looks at it. */
        FLASH
    }

    public ThrowStats(float damage, float speed, float gravity, int cooldown, float spin, boolean flat, int pierce, int fuse, int slowTicks,
                      ResourceLocation animation, float scale) {
        this(damage, speed, gravity, cooldown, spin, flat, pierce, fuse, slowTicks, animation, scale, Burst.NONE);
    }

    public static final ResourceLocation THROW_KUNAI = Noirm.id("throw_kunai");
    public static final ResourceLocation THROW_SHURIKEN = Noirm.id("throw_shuriken");
    public static final ResourceLocation THROW_FUMA = Noirm.id("throw_fuma");

    public static final ThrowStats KUNAI = new ThrowStats(5f, 2.0f, 0.04f, 10, 0f, false, 0, 0, 0, THROW_KUNAI, 0.75f);
    public static final ThrowStats SHURIKEN = new ThrowStats(3f, 2.4f, 0.025f, 6, 50f, true, 0, 0, 0, THROW_SHURIKEN, 0.55f);
    public static final ThrowStats FUMA_SHURIKEN = new ThrowStats(10f, 1.6f, 0.012f, 30, 35f, true, 3, 0, 0, THROW_FUMA, 1.5f);
    public static final ThrowStats SENBON = new ThrowStats(1.5f, 2.7f, 0.02f, 4, 0f, false, 0, 0, 60, THROW_SHURIKEN, 0.6f);
    public static final ThrowStats EXPLOSIVE_KUNAI = new ThrowStats(3f, 1.8f, 0.045f, 20, 0f, false, 0, 30, 0, THROW_KUNAI, 0.75f);

    public static final ThrowStats SMOKE_BOMB = new ThrowStats(0f, 1.1f, 0.05f, 30, 18f, true, 0, 0, 0, THROW_KUNAI, 0.5f, Burst.SMOKE);
    public static final ThrowStats FLASH_BOMB = new ThrowStats(0f, 1.2f, 0.05f, 40, 18f, true, 0, 0, 0, THROW_KUNAI, 0.5f, Burst.FLASH);
    /** The war bow's arrow at a full draw, and a matchlock's ball (ninjas see it coming: {@link GunItem}). */
    public static final ThrowStats WAR_ARROW = new ThrowStats(14f, 3.4f, 0.012f, 20, 0f, false, 1, 0, 0, THROW_KUNAI, 1.15f);
    public static final ThrowStats BULLET = new ThrowStats(9f, 5.0f, 0.004f, 50, 0f, false, 0, 0, 0, THROW_KUNAI, 0.12f);

    /** An explosive tag slapped onto a block: it barely flies, it sticks, it burns for 3 seconds. */
    public static final ThrowStats PLACED_TAG = new ThrowStats(0f, 0.35f, 0.03f, 0, 0f, false, 0, 60, 0, THROW_KUNAI, 0.5f);

    /** How hard an explosive tag goes off (vanilla TNT is 4). */
    public static final float TAG_BLAST = 2.2f;

    /** Animation length (ticks) for the thrower. */
    public int animationTicks() {
        return animation.equals(THROW_FUMA) ? 14 : 10;
    }
}
