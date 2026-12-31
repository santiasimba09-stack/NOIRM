package com.noirm.impact;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.network.NoirmNetwork;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/**
 * Hits that land (docs/WAVE_UNIQUE_RUNS.md, wave 2). Every hit gets an <b>impact weight</b> from 0 to 1: how much of
 * the target's health it took (against at least 20), with a nudge for heavy blows. Light taps stay quiet; from
 * {@link #MIN_WEIGHT} a hit is felt:
 * <ul>
 *   <li>the hit stop grows by up to {@link #MAX_HITSTOP_BONUS} ticks ({@link #hitstopBonus}, read by CombatSystem);</li>
 *   <li>everyone within {@link #SHAKE_RADIUS} blocks feels a gentle shake, and from {@link #ECHO_WEIGHT} hears it roll
 *       away (the echo) and sees cracks open in the ground under the target (client: {@code client/impact});</li>
 *   <li>jutsu, and blows thrown in a mode, burst in sparks of the attacker's own chakra colour;</li>
 *   <li>from {@link #CRATER_WEIGHT}, a grounded target is driven into a small crater (temporary; the terrain rules apply);</li>
 *   <li>a <b>finishing blow</b> (a kill, or an ender that leaves the target under 10 %) freezes the moment in an
 *       impact frame for everyone within {@link #FRAME_RADIUS} blocks.</li>
 * </ul>
 * All of this is feel only: no damage, health or timing (beyond the hit stop) changes here.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Impact {
    /** Below this a hit is a tap: none of the feel fires. */
    public static final float MIN_WEIGHT = 0.3f;
    /** From here a hit echoes and cracks the ground. */
    public static final float ECHO_WEIGHT = 0.5f;
    /** From here a grounded target is driven into a crater. */
    public static final float CRATER_WEIGHT = 0.85f;
    /** The most extra hit-stop ticks a full-weight hit adds. */
    public static final int MAX_HITSTOP_BONUS = 4;
    /** How far the shake (and the impact packet) reaches. */
    public static final double SHAKE_RADIUS = 16, SEND_RADIUS = 48;
    /** How far an impact frame is seen. */
    public static final double FRAME_RADIUS = 24;
    /** An ender that leaves the target under this share of health is a finisher. */
    public static final float FINISHER_HEALTH = 0.10f;
    /** Targets this frail (chickens, rabbits) never get a frame. */
    public static final float FRAME_MIN_HEALTH = 10f;
    /** Ticks between two craters under the same target. */
    public static final int CRATER_COOLDOWN = 40;
    /** The chakra sparks' colour when the attacker has none of their own. */
    public static final int DEFAULT_SPARK = 0x8FD0FF;

    /** The last weight each target took, and when (for the hit stop, read in the same tick). */
    private record Last(float weight, long at) {}

    private static final Map<LivingEntity, Last> LAST = com.noirm.data.BodyMaps.weak();
    private static final Map<LivingEntity, Long> CRATERED = com.noirm.data.BodyMaps.weak();
    private static final Map<LivingEntity, Long> FRAMED = com.noirm.data.BodyMaps.weak();
    /** Test hook: counts of what fired, so game tests can see the feel without a client. */
    private static int frames, craters, felt;

    private Impact() {}

    /** The impact weight of a hit of {@code damage} on a target with {@code maxHealth} (0–1). */
    public static float weight(float damage, float maxHealth, boolean heavy) {
        if (damage <= 0f) {
            return 0f;
        }
        return Mth.clamp(damage / Math.max(20f, maxHealth) * 1.6f + (heavy ? 0.1f : 0f), 0f, 1f);
    }

    /** The extra hit-stop ticks for the hit {@code target} took this tick (0 if none or too light). */
    public static int hitstopBonus(LivingEntity target) {
        Last last = target == null ? null : LAST.get(target);
        if (last == null || last.at() != target.level().getGameTime() || last.weight() < MIN_WEIGHT) {
            return 0;
        }
        return hitstopBonusFor(last.weight());
    }

    /** The extra hit-stop ticks a hit of weight {@code w} earns. */
    public static int hitstopBonusFor(float w) {
        return w < MIN_WEIGHT ? 0 : Math.round((w - MIN_WEIGHT) / (1f - MIN_WEIGHT) * MAX_HITSTOP_BONUS);
    }

    /** The weight of the last hit {@code target} took, or 0 (for tests and the command). */
    public static float lastWeight(LivingEntity target) {
        Last last = target == null ? null : LAST.get(target);
        return last == null ? 0f : last.weight();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel level) || event.getAmount() <= 0f) {
            return;
        }
        DamageSource source = event.getSource();
        LivingEntity attacker = source.getEntity() instanceof LivingEntity l ? l : null;
        if (attacker == null && !source.is(DamageTypeTags.IS_EXPLOSION)) {
            return; // falls, fire, drowning: not a blow
        }
        boolean heavy = CombatSystem.isApplyingHeavyHit();
        float w = weight(event.getAmount(), target.getMaxHealth(), heavy);
        LAST.put(target, new Last(w, level.getGameTime()));
        boolean lethal = event.getAmount() >= target.getHealth();
        land(level, attacker, target, w, jutsu(source), lethal);
        if (jutsu(source)) {
            com.noirm.combat.FightCore.jutsuHit(attacker, target); // sent flying by a jutsu: the chase may follow (F4)
        }
    }

    /** Is this a jutsu's damage (rather than a fist or a blade)? */
    public static boolean jutsu(DamageSource source) {
        return source.is(DamageTypes.INDIRECT_MAGIC) || source.is(DamageTypes.MAGIC)
                || source.getDirectEntity() instanceof com.noirm.jutsu.JutsuProjectile;
    }

    /**
     * The feel of a hit of weight {@code w} (also the {@code /noirm feel impact} test): sparks, a crater, the packet
     * that shakes, echoes and cracks on the clients near, and a frame if it finished them.
     */
    public static void land(ServerLevel level, LivingEntity attacker, LivingEntity target, float w, boolean jutsu, boolean lethal) {
        boolean dummy = target instanceof com.noirm.entity.TrainingDummy; // never dies, never moves: no frame, no crater
        if (lethal && attacker != null && !dummy) {
            finisher(attacker, target, w);
        }
        if (w < MIN_WEIGHT) {
            return;
        }
        felt++;
        Vec3 chest = target.position().add(0, target.getBbHeight() * 0.6, 0);
        int colour = sparkColour(attacker);
        boolean chakra = jutsu || (attacker != null && com.noirm.jutsu.ModeSystem.activeMode(attacker) != null);
        if (chakra) {
            Vfx.radial(level, Vfx.spark(colour, 0.12f + 0.1f * w, 8 + Math.round(6 * w)), chest, 6 + Math.round(14 * w), 0.25 + 0.35 * w);
            Vfx.burst(level, Vfx.glow(0xFFFFFF, colour, 0.5f + 0.6f * w, 0.1f, 5), chest, 1, 0, 0);
        }
        boolean grounded = target.onGround() || !level.getBlockState(target.blockPosition().below()).isAir();
        if (w >= CRATER_WEIGHT && grounded && !dummy && !lethal && target.isPushable()) { // planted things stay planted; whoever falls just falls
            crater(level, target, w);
        }
        int flags = (chakra ? ImpactPackets.Hit.CHAKRA : 0) | (grounded && !lethal ? ImpactPackets.Hit.GROUNDED : 0);
        NoirmNetwork.sendNear(level, chest, SEND_RADIUS, new ImpactPackets.Hit(target.getId(), attacker == null ? -1 : attacker.getId(),
                chest.x, target.getY(), chest.z, w, colour, flags));
    }

    /** Drives a grounded target into a small crater (temporary; Destruction honours the terrain rules). */
    private static void crater(ServerLevel level, LivingEntity target, float w) {
        long now = level.getGameTime();
        Long last = CRATERED.get(target);
        if (last != null && now - last < CRATER_COOLDOWN) {
            return;
        }
        CRATERED.put(target, now);
        craters++;
        float radius = 1.1f + (w - CRATER_WEIGHT) * 4f;
        com.noirm.world.ground.Craters.dig(level, target.position().add(0, -0.3, 0), radius, 0.6f + w * 0.5f, com.noirm.world.ground.Craters.Kind.SLAM);
        BlockPos below = target.blockPosition().below();
        var ground = level.getBlockState(below);
        if (!ground.isAir()) {
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, ground),
                    target.getX(), target.getY() + 0.2, target.getZ(), 26, radius * 0.5, 0.1, radius * 0.5, 0.3);
        }
        level.playSound(null, target.getX(), target.getY(), target.getZ(), NoirmSounds.IMPACT_GROUND.get(), SoundSource.PLAYERS, 1.2f, 0.9f + 0.2f * level.random.nextFloat());
    }

    /** A combo ender landed (CombatEffects.ender): if it leaves them under 10 %, that's a finisher too. */
    public static void enderLanded(LivingEntity attacker, LivingEntity target) {
        if (target.isAlive() && !(target instanceof com.noirm.entity.TrainingDummy) && target.getHealth() <= target.getMaxHealth() * FINISHER_HEALTH) {
            finisher(attacker, target, Math.max(lastWeight(target), ECHO_WEIGHT));
        }
    }

    /** The impact frame: the moment freezes, inked black and white, for everyone near. */
    public static void finisher(LivingEntity attacker, LivingEntity target, float w) {
        if (!(target.level() instanceof ServerLevel level) || target.getMaxHealth() < FRAME_MIN_HEALTH) {
            return;
        }
        if (!(attacker instanceof Player) && !(target instanceof Player) && w < 0.6f) {
            return; // two ninjas far from anyone's story: only the big ones
        }
        long now = level.getGameTime();
        Long last = FRAMED.get(target);
        if (last != null && now - last < 10) {
            return;
        }
        FRAMED.put(target, now);
        frames++;
        Vec3 chest = target.position().add(0, target.getBbHeight() * 0.6, 0);
        level.playSound(null, chest.x, chest.y, chest.z, NoirmSounds.IMPACT_FRAME.get(), SoundSource.PLAYERS, 0.5f, 1f);
        NoirmNetwork.sendNear(level, chest, FRAME_RADIUS, new ImpactPackets.Frame(target.getId(), attacker == null ? -1 : attacker.getId(),
                chest.x, chest.y, chest.z, sparkColour(attacker)));
    }

    /**
     * An impact frame for a duel's big moment (a melee clash, a broken posture, a paired scene's last blow), at
     * {@code at}. The weakest ninjas (class D) and mobs only get one with a player in it; frail things never.
     */
    public static void frameAt(LivingEntity attacker, LivingEntity target, Vec3 at) {
        if (!(target.level() instanceof ServerLevel level) || target.getMaxHealth() < FRAME_MIN_HEALTH
                || !(attacker instanceof Player) && !(target instanceof Player)) {
            return;
        }
        long now = level.getGameTime();
        Long last = FRAMED.get(target);
        if (last != null && now - last < 10) {
            return;
        }
        FRAMED.put(target, now);
        frames++;
        level.playSound(null, at.x, at.y, at.z, NoirmSounds.IMPACT_FRAME.get(), SoundSource.PLAYERS, 0.8f, 1.1f);
        NoirmNetwork.sendNear(level, at, FRAME_RADIUS, new ImpactPackets.Frame(target.getId(), attacker.getId(), at.x, at.y, at.z, sparkColour(attacker)));
    }

    /**
     * Two jutsu meet (JutsuClash): both colours burst, the ground cracks, everyone near feels it, and a burst (a tie)
     * freezes in an impact frame.
     */
    public static void clash(ServerLevel level, Vec3 at, Vfx.Palette a, Vfx.Palette b, boolean burst) {
        float w = burst ? 1f : 0.7f;
        Vfx.shockwave(level, at, a, burst ? 5f : 3f);
        Vfx.shockwave(level, at, b, burst ? 4f : 2.4f);
        Vfx.radial(level, Vfx.spark(a.accent(), 0.25f, 14), at, 20, 0.7);
        Vfx.radial(level, Vfx.spark(b.accent(), 0.25f, 14), at, 20, 0.7);
        Vfx.quake(level, at, burst ? 0.9f : 0.5f, 28);
        NoirmNetwork.sendNear(level, at, SEND_RADIUS, new ImpactPackets.Hit(-1, -1, at.x, at.y, at.z, w, a.accent(),
                ImpactPackets.Hit.CHAKRA | ImpactPackets.Hit.CLASH));
        if (burst) {
            frames++;
            level.playSound(null, at.x, at.y, at.z, NoirmSounds.IMPACT_FRAME.get(), SoundSource.PLAYERS, 1.3f, 0.8f);
            NoirmNetwork.sendNear(level, at, FRAME_RADIUS, new ImpactPackets.Frame(-1, -1, at.x, at.y, at.z, b.accent()));
        }
    }

    /** The attacker's own chakra colour, or a pale blue. */
    public static int sparkColour(Entity attacker) {
        if (attacker instanceof LivingEntity living) {
            int c = com.noirm.chakra.ChakraIdentity.displayColor(living); // shaded (wave 5)
            if (c != 0) {
                return c;
            }
        }
        return DEFAULT_SPARK;
    }

    // ---------------------------------------------------------------- tests

    /** How many frames, craters and felt hits fired since the last {@link #resetCounts()} (game tests). */
    public static int[] counts() {
        return new int[]{frames, craters, felt};
    }

    public static void resetCounts() {
        frames = 0;
        craters = 0;
        felt = 0;
    }
}
