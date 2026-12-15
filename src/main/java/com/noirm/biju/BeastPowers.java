package com.noirm.biju;

import com.noirm.player.ShinobiCapability;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.player.Player;

/**
 * Each beast's own power (docs/POWERS_DESIGN.md "The beast system"; canon: every beast grants its host its own
 * nature, Gaara's sand, Yugito's blue fire, Rōshi's lava, Killer Bee's ink and tentacles). One row per beast, the
 * numbers in one place ({@link #ROWS}); the cloak, the tails and the guard ask here.
 *
 * <ol>
 *   <li>Shukaku: sand. The tails guard more often and take more of the hit; tail hits slow.</li>
 *   <li>Matatabi: blue fire. Tail hits set enemies on fire.</li>
 *   <li>Isobu: the shell. You take less damage in the cloak.</li>
 *   <li>Son Gokū: lava. Tail hits burn and hit harder.</li>
 *   <li>Kokuō: steam and speed. You run faster in the cloak; tail hits knock enemies far.</li>
 *   <li>Saiken: acid. Tail hits poison.</li>
 *   <li>Chōmei: wings. You fall softly and jump high in the cloak.</li>
 *   <li>Gyūki: ink and tentacles. The tails reach further, grab more often and blind.</li>
 *   <li>Kurama: the sensing and the sea of chakra. Monsters after you glow; the pool refills fastest.</li>
 * </ol>
 */
public final class BeastPowers {
    /**
     * One beast's numbers. {@code guard}: added to the tails' chance to guard; {@code guardShare}: the share of a
     * guarded hit the tails take (0 = the usual {@link TailGuard#GUARD_SHARE}); {@code shell}: taken off the damage you
     * take in the cloak; {@code damage}, {@code knockback}: tail hits ×; {@code reach}: blocks added; {@code grab}: the
     * chance a strike is a grab; {@code refill}: the pool refills ×; {@code speed}: added to the cloak's speed.
     */
    public record Row(float guard, float guardShare, float shell, float damage, float knockback, float reach,
                      float grab, float refill, float speed) {}

    private static final Row PLAIN = new Row(0f, 0f, 0f, 1f, 1f, 0f, TailLash.GRAB_CHANCE, 1f, 0f);
    /** Index = tails (1 … 9); 0 is no beast. */
    private static final Row[] ROWS = {
            PLAIN,
            new Row(0.2f, 0.85f, 0f, 1f, 1f, 0f, TailLash.GRAB_CHANCE, 1f, 0f),   // 1 Shukaku
            PLAIN,                                                                 // 2 Matatabi (fire on hit)
            new Row(0f, 0f, 0.1f, 1f, 1f, 0f, TailLash.GRAB_CHANCE, 1f, 0f),      // 3 Isobu
            new Row(0f, 0f, 0f, 1.2f, 1f, 0f, TailLash.GRAB_CHANCE, 1f, 0f),      // 4 Son Gokū (lava on hit)
            new Row(0f, 0f, 0f, 1f, 1.6f, 0f, TailLash.GRAB_CHANCE, 1f, 0.15f),   // 5 Kokuō
            PLAIN,                                                                 // 6 Saiken (acid on hit)
            PLAIN,                                                                 // 7 Chōmei (wings while cloaked)
            new Row(0f, 0f, 0f, 1f, 1f, 1f, 0.35f, 1f, 0f),                       // 8 Gyūki
            new Row(0f, 0f, 0f, 1f, 1f, 0f, TailLash.GRAB_CHANCE, 1.5f, 0f),      // 9 Kurama
    };
    /** Seconds of fire from Matatabi's and Son Gokū's tails. */
    public static final int MATATABI_FIRE = 4, SON_FIRE = 3;
    /** Ticks of Shukaku's sand (slowness), Saiken's acid (poison II) and Gyūki's ink (blindness). */
    public static final int SAND_TICKS = 40, ACID_TICKS = 60, INK_TICKS = 30;
    /** Kurama senses monsters after you this far away (blocks). */
    public static final float SENSING_RANGE = 24f;

    private BeastPowers() {}

    public static Row row(int beast) {
        return ROWS[Mth.clamp(beast, 0, BijuData.MAX_TAILS)];
    }

    /** The power's name and what it does ({@code biju.noirm.<n>.power}). */
    public static String key(int beast) {
        return "biju.noirm." + Mth.clamp(beast, 1, BijuData.MAX_TAILS) + ".power";
    }

    public static float refill(int beast) {
        return row(beast).refill();
    }

    public static float extraReach(int beast) {
        return row(beast).reach();
    }

    public static float grabChance(int beast) {
        return row(beast).grab();
    }

    public static float damage(int beast) {
        return row(beast).damage();
    }

    public static float knockback(int beast) {
        return row(beast).knockback();
    }

    public static float guardBonus(int beast) {
        return row(beast).guard();
    }

    /** The share of a guarded hit the tails take (0: the usual share). */
    public static float guardShare(int beast) {
        return row(beast).guardShare();
    }

    public static float shell(int beast) {
        return row(beast).shell();
    }

    public static float speed(int beast) {
        return row(beast).speed();
    }

    /** A tail hit {@code target}: the beast's nature comes with it. */
    public static void onTailHit(LivingEntity owner, LivingEntity target, int beast) {
        if (!target.isAlive()) {
            return;
        }
        switch (beast) {
            case 1 -> target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SAND_TICKS, 1), owner);
            case 2 -> target.setSecondsOnFire(MATATABI_FIRE);
            case 4 -> target.setSecondsOnFire(SON_FIRE);
            // Poison can't touch the undead, so Saiken's acid eats them as Wither instead.
            case 6 -> target.addEffect(new MobEffectInstance(target.getMobType() == MobType.UNDEAD
                    ? MobEffects.WITHER : MobEffects.POISON, ACID_TICKS, 1), owner);
            case 8 -> target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, INK_TICKS, 0), owner);
            default -> { }
        }
    }

    /** Once a second while {@code host} is cloaked: the powers that last (Chōmei's wings, Kurama's sensing). */
    public static void tickCloaked(Player host, BijuData biju) {
        switch (biju.tails()) {
            case 7 -> {
                host.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 30, 0, false, false, true));
                host.addEffect(new MobEffectInstance(MobEffects.JUMP, 30, 1, false, false, true));
            }
            case 9 -> host.level().getEntitiesOfClass(Mob.class, host.getBoundingBox().inflate(SENSING_RANGE),
                            m -> m.getTarget() == host)
                    .forEach(m -> m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false)));
            default -> { }
        }
    }

    /** The beast sealed in {@code entity} (0: none, or not a player). */
    static int beastOf(LivingEntity entity) {
        return entity instanceof Player player ? ShinobiCapability.get(player).map(d -> d.biju().tails()).orElse(0) : 0;
    }
}