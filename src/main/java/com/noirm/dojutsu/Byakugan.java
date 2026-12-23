package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.jutsu.JutsuUser;
import com.noirm.network.NoirmNetwork;
import com.noirm.network.PowerPackets;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector3f;

import java.util.List;

/**
 * The Byakugan, the Hyūga's eye. Hyūga are born with it; G opens it (it drains a little chakra).
 * While open:
 * <ul>
 *   <li>you see everyone nearby as chakra silhouettes, through walls, with their chakra points
 *       (tenketsu) lit up, and a 360° radar of chakra signatures (client side);</li>
 *   <li>no blind spot: attacks from behind show up like attacks from the front, and you can
 *       guard in any direction. It does <em>not</em> predict or copy: that's the Sharingan;</li>
 *   <li><b>Gentle Fist</b>: your taijutsu hits strike chakra points. Extra posture damage, no guard keeps
 *       them out, and each hit closes points behind one of the body's four gates ({@link Tenketsu}): chest, head, arms,
 *       legs. The style itself is {@code combat.GentleFistStyle}.</li>
 * </ul>
 * Hyūga learn Eight Trigrams Palm Rotation and 64 Palms (see {@code HyugaTechniques}), then 128 Palms, the Air Palm
 * and the Twin Lion Fists.
 *
 * <p><b>Wave "clones" (2026-11-26): a better eye, a broken fist.</b>
 * <ul>
 *   <li><b>Range</b> grows with chakra control (CTL): {@link #SIGHT_RANGE} at the start, up to {@link #MAX_SIGHT}.</li>
 *   <li><b>The blind spot</b>: a narrow cone right behind the neck ({@link #BLIND_SPOT_DEGREES}) that the eye doesn't
 *       cover. Attacks from there get no warning and slip past an any-direction guard. It narrows as CTL grows and is
 *       gone at {@link #BLIND_SPOT_CLOSED_AT}.</li>
 *   <li><b>X-ray</b> (client): ores and containers through walls, close by ({@code ByakuganVision}).</li>
 *   <li><b>Gentle Fist</b> is overpowered, as in the show: a guard doesn't help ({@link #GENTLE_FIST_GUARD}) and every
 *       hit also deals <b>internal damage</b> that ignores armour ({@link #INTERNAL_DAMAGE}).</li>
 * </ul>
 */
public final class Byakugan {
    public static final ResourceLocation ROTATION = Noirm.id("byakugan/rotation");
    public static final ResourceLocation SIXTY_FOUR_PALMS = Noirm.id("byakugan/sixty_four_palms");
    public static final ResourceLocation HUNDRED_TWENTY_EIGHT_PALMS = Noirm.id("byakugan/hundred_twenty_eight_palms");
    public static final ResourceLocation AIR_PALM = Noirm.id("byakugan/air_palm");
    public static final ResourceLocation TWIN_LION_FISTS = Noirm.id("byakugan/twin_lion_fists");
    /** What a Hyūga starts with (the rest unlock through mastery, see their JSON). */
    /** What everyone with the eyes can do from the first day; the rest is taught, or found alone (clanlife/HouseLessons). */
    public static final List<ResourceLocation> BORN_WITH = List.of(AIR_PALM);
    public static final List<ResourceLocation> JUTSU = List.of(ROTATION, SIXTY_FOUR_PALMS);

    /** Chakra per tick while open. Wave "Hyūga": 0 (was 0.03 = 0.6/s): the eye is the clan's birthright, not a jutsu. */
    public static final float DRAIN_PER_TICK = 0f;
    /** How far the eye sees at CTL 10 (chakra silhouettes, the radar). */
    public static final double SIGHT_RANGE = 64; // wave "Hyūga": was 40
    /** Blocks of sight per CTL point above 10, up to {@link #MAX_SIGHT}. */
    public static final double SIGHT_PER_CONTROL = 3; // was 1.5
    public static final double MAX_SIGHT = 256; // was 120
    /** X-ray (ores, containers) radius at CTL 10, per CTL point above 10, and at most. */
    public static final double XRAY_RANGE = 12; // was 8
    public static final double XRAY_PER_CONTROL = 0.3; // was 0.2
    public static final double MAX_XRAY = 32; // was 20
    /** The blind spot: half-angle of the cone right behind you that the eye misses, at CTL 10. */
    public static final float BLIND_SPOT_DEGREES = 20f;
    /** CTL at which the blind spot is closed for good (it narrows evenly until then). */
    public static final float BLIND_SPOT_CLOSED_AT = 45f; // was 60 (the blind spot itself stays: a canon cost)
    public static final float GENTLE_FIST_POSTURE = 2.2f; // was 1.8
    /** Gentle Fist hurts through a guard: all of it gets through (was 90%; the usual is 25%). It strikes inside the body. */
    public static final float GENTLE_FIST_GUARD = 1.0f;
    /** Every Gentle Fist hit also deals this share of its damage again as internal damage that ignores armour. */
    public static final float INTERNAL_DAMAGE = 0.8f; // was 0.6
    /** Chakra a palm pushes out of a player, per point it closes. */
    public static final float GENTLE_FIST_CHAKRA = 6f;
    /** Points a jab, a break and a finisher close behind the gate they land on, between equals ({@link Tenketsu#resistance}). */
    public static final float JAB_POINTS = 1.1f, BREAK_POINTS = 2.2f, FINISHER_POINTS = 3.2f;
    /** A trained eye strikes true: this much more per CTL point above 10. */
    public static final float POINTS_PER_CONTROL = 1f / 60f;
    /** Twin Lion Fists: internal damage and points closed are multiplied by these while they burn. */
    public static final float LION_FISTS_MULTIPLIER = 3f, LION_FISTS_POINTS = 2f;
    /** The colour of a chakra that was never chosen: the Hyūga's pale blue. */
    public static final int PALE_BLUE = 0xBFE8FF;

    private static final DustParticleOptions CHAKRA = new DustParticleOptions(new Vector3f(0.55f, 0.75f, 1f), 0.9f);

    private Byakugan() {}

    /** Is the Byakugan open (players and NPCs)? */
    public static boolean isActive(LivingEntity entity) {
        if (entity instanceof Player player) {
            return ShinobiCapability.get(player).map(d -> d.eyes().isByakuganActive()).orElse(false);
        }
        return entity instanceof JutsuUser user && user.byakuganActive();
    }

    static void onOpened(ServerPlayer player) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1f, 1.6f);
        player.displayClientMessage(Component.translatable("message.noirm.byakugan.open"), true);
    }

    /** Every server tick for players: the open eye drains chakra. */
    public static void tick(ServerPlayer player, ShinobiData data) {
        SunsEye.tick(player);
        if (data.eyes().isByakuganActive()) {
            ByakuganSight.tick(player, data);
            SightReport.tick(player, data);
        }
        if (DRAIN_PER_TICK <= 0f || !data.eyes().isByakuganActive() || data.awakening().isLockedIn() || player.getAbilities().instabuild) {
            return;
        }
        if (!data.tryConsumeChakra(DRAIN_PER_TICK)) {
            Sharingan.setActive(player, data, false);
            player.displayClientMessage(Component.translatable("message.noirm.byakugan.exhausted"), true);
        }
    }

    /**
     * Someone winds up an attack at {@code target}. The Byakugan doesn't predict: it just has no
     * blind spot, so a wind-up <em>behind</em> you shows up like one in front would.
     */
    public static void onAttackWindup(LivingEntity attacker, LivingEntity target, int windupTicks) {
        if (attacker != target && target instanceof ServerPlayer player && isActive(player) && Sharingan.activeStage(player) == 0
                && ThreatSense.isBehind(player, attacker) && !inBlindSpot(player, attacker)) {
            NoirmNetwork.sendToPlayer(player, new PowerPackets.Precognition(attacker.getId(), windupTicks));
        }
    }

    // ---------------------------------------------------------------- Gentle Fist

    /** The colour {@code entity}'s chakra shows in: their own, or the pale blue of a chakra that was never chosen. */
    public static int colour(LivingEntity entity) {
        int own = com.noirm.chakra.ChakraIdentity.displayColor(entity);
        return own == 0 ? PALE_BLUE : own;
    }

    /** A plain Gentle Fist hit landed (tests, arts without a move). */
    public static void gentleFist(LivingEntity attacker, LivingEntity target, boolean heavy) {
        gentleFist(attacker, target, heavy, 0f);
    }

    public static void gentleFist(LivingEntity attacker, LivingEntity target, boolean heavy, float damage) {
        gentleFist(attacker, target, null, heavy, damage);
    }

    /**
     * A Gentle Fist hit of {@code damage} landed with {@code move} (null: no move of the style): internal damage that
     * ignores armour, then the points behind the gate it struck (more with CTL and while the Twin Lions burn).
     */
    public static void gentleFist(LivingEntity attacker, LivingEntity target, ResourceLocation move, boolean heavy, float damage) {
        // the Hyūga's own art; its root, or two strings would close a whole body
        float art = net.minecraft.util.Mth.sqrt(com.noirm.traits.Perks.mult(attacker, com.noirm.traits.Perk.GENTLE_FIST));
        boolean lions = com.noirm.jutsu.HyugaTechniques.lionFistsActive(attacker);
        if (damage > 0f) {
            internalDamage(attacker, target, damage * INTERNAL_DAMAGE * (lions ? LION_FISTS_MULTIPLIER : 1f));
        }
        Tenketsu.Gate gate = GentleFistArts.onGentleFist(attacker, target, move, heavy, damage);
        com.noirm.combat.GentleFistStyle.Blow blow = com.noirm.combat.GentleFistStyle.blow(move, heavy);
        float points = blow.points() * art * controlFactor(attacker) * com.noirm.jutsu.GentleGates.points(attacker)
                * (lions ? LION_FISTS_POINTS : 1f) * Tenketsu.resistance(attacker, target);
        if (lions && heavy) {
            com.noirm.jutsu.HyugaTechniques.bite(attacker, target);
        }
        NoirmNetwork.sendToTrackingAndSelf(target, new HyugaPackets.Palm(attacker.getId(), target.getId(),
                GentleFistArts.heightOf(gate), blow.power(), colour(attacker)));
        points *= SunsEye.spotFactor(attacker, target, gate);
        strike(attacker, target, gate, points);
        SunsEye.palm(attacker, target, gate);
        ByakuganSight.train(attacker, ByakuganSight.XP_PALM);
    }

    /** Closes {@code points} behind {@code gate} and pushes that much chakra out of a player. */
    public static void strike(LivingEntity attacker, LivingEntity target, Tenketsu.Gate gate, float points) {
        if (target instanceof Player player) {
            ShinobiCapability.get(player).ifPresent(d -> d.setChakra(d.getChakra() - points * GENTLE_FIST_CHAKRA));
        }
        Tenketsu.close(attacker, target, gate, points);
    }

    /** Chakra control guides the palm: 1 for a beginner, 2.5 at 100. */
    public static float controlFactor(LivingEntity attacker) {
        return 1f + Math.max(0f, controlOf(attacker) - ShinobiData.DEFAULT_STAT) * POINTS_PER_CONTROL;
    }

    /** Damage straight to the organs: ignores armour and guards (a magic-type hit from the attacker). */
    public static void internalDamage(LivingEntity attacker, LivingEntity target, float amount) {
        if (amount <= 0f || !target.isAlive() || target.level().isClientSide()) {
            return;
        }
        target.invulnerableTime = 0;
        // No guard or parry stops it (the palm already landed), and no vanilla shove: 64 Palms holds its target.
        com.noirm.combat.CombatSystem.unblockable(
                () -> target.hurt(target.damageSources().indirectMagic(attacker, attacker), amount));
        if (target.level() instanceof ServerLevel level) {
            level.sendParticles(CHAKRA, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), 6, 0.15, 0.2, 0.15, 0.08);
        }
    }

    // ---------------------------------------------------------------- the eye: range, blind spot

    /** Chakra control (CTL) of {@code entity}: players' stat; NPCs count as a trained Hyūga by their taijutsu. */
    public static float controlOf(LivingEntity entity) {
        if (entity instanceof Player player) {
            return ShinobiCapability.get(player).map(ShinobiData::getControl).orElse(ShinobiData.DEFAULT_STAT);
        }
        if (entity instanceof com.noirm.entity.SparringNinja ninja) {
            return ninja.combatTaijutsu();
        }
        return ShinobiData.DEFAULT_STAT;
    }

    /** How far the eye sees at this CTL. */
    public static double sightRange(float control) {
        return Math.min(MAX_SIGHT, SIGHT_RANGE + Math.max(0f, control - ShinobiData.DEFAULT_STAT) * SIGHT_PER_CONTROL);
    }

    /** The x-ray radius (ores, containers) at this CTL. */
    public static double xrayRange(float control) {
        return Math.min(MAX_XRAY, XRAY_RANGE + Math.max(0f, control - ShinobiData.DEFAULT_STAT) * XRAY_PER_CONTROL);
    }

    /** Half-angle of the blind spot behind the neck at this CTL (0 = closed). */
    public static float blindSpotDegrees(float control) {
        float span = BLIND_SPOT_CLOSED_AT - ShinobiData.DEFAULT_STAT;
        float left = 1f - Math.max(0f, control - ShinobiData.DEFAULT_STAT) / span;
        return Math.max(0f, BLIND_SPOT_DEGREES * left);
    }

    /** True if {@code threat} stands in {@code viewer}'s blind spot: right behind the neck. */
    public static boolean inBlindSpot(LivingEntity viewer, net.minecraft.world.entity.Entity threat) {
        if (SunsEye.stage(viewer) >= 2) {
            return false; // the Sun's Eye has none
        }
        float degrees = blindSpotDegrees(controlOf(viewer));
        if (degrees <= 0f) {
            return false;
        }
        net.minecraft.world.phys.Vec3 offset = threat.position().subtract(viewer.position());
        net.minecraft.world.phys.Vec3 flat = new net.minecraft.world.phys.Vec3(offset.x, 0, offset.z);
        if (flat.lengthSqr() < 0.01) {
            return false;
        }
        net.minecraft.world.phys.Vec3 back = net.minecraft.world.phys.Vec3.directionFromRotation(0, viewer.getYHeadRot()).scale(-1);
        return back.dot(flat.normalize()) > Math.cos(Math.toRadians(degrees));
    }

    /** The open eye sees {@code threat} (it's open, and they're not in the blind spot). */
    public static boolean sees(LivingEntity viewer, net.minecraft.world.entity.Entity threat) {
        return isActive(viewer) && !inBlindSpot(viewer, threat);
    }

    /** How freely chakra flows: 1 with every point open, falling with each one closed, 0 while the chest is shut. */
    public static float chakraFlow(LivingEntity entity) {
        return isSealed(entity) ? 0f : Math.max(0f, 1f - closedPoints(entity) / Tenketsu.ALL);
    }

    /** Closes {@code points} points over the whole body and pushes {@code chakra} out of a player. */
    public static void closePoints(LivingEntity attacker, LivingEntity target, float points, float chakra) {
        if (target instanceof Player player) {
            ShinobiCapability.get(player).ifPresent(d -> d.setChakra(d.getChakra() - chakra));
        }
        Tenketsu.closeAll(attacker, target, points);
    }

    /** How many chakra points are closed right now (0-24). */
    public static float closedPoints(LivingEntity entity) {
        return Tenketsu.closed(entity);
    }

    /** True while the gate of the chest is shut: no chakra, no jutsu. */
    public static boolean isSealed(LivingEntity entity) {
        return Tenketsu.shut(entity, Tenketsu.Gate.CHEST);
    }

    /** True while {@code entity}'s arms hang: they can't make a hand seal. */
    public static boolean armsHang(LivingEntity entity) {
        return Tenketsu.shut(entity, Tenketsu.Gate.ARMS);
    }
}
