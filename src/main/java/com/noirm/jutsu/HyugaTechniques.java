package com.noirm.jutsu;

import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.dojutsu.Byakugan;
import com.noirm.dojutsu.HyugaPackets;
import com.noirm.dojutsu.HyugaPackets.Kind;
import com.noirm.dojutsu.Tenketsu;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.world.Destruction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

/**
 * The Hyūga's Byakugan jutsu (docs/WAVE_BOTH_EYES.md).
 * <ul>
 *   <li><b>Eight Trigrams Palm Rotation</b> ({@code rotation}): the body spins and a dome of chakra stands round it. It
 *       throws back everyone within {@code radius}, turns projectiles round and no attack gets through. A tap is one quick
 *       spin; <b>held</b>, the dome stays while chakra drains and wears a round bowl into the ground, which heals later.</li>
 *   <li><b>Eight Trigrams 64 Palms</b> ({@code palms}): six waves (2, 4, 8, 16, 32, 64 palms), and a player <b>presses each
 *       one in rhythm</b> as the trigram lights up ring by ring. Dead on the beat closes more points; a missed beat ends the
 *       technique, but the points already closed stay closed. {@code count} 7 is <b>128 Palms</b>.</li>
 *   <li><b>Protective 64 Palms</b> ({@code protective_palms}): held, thin blades of chakra draw a net round you: arrows and
 *       thrown jutsu are cut out of the air, and whoever steps into it is cut too.</li>
 *   <li><b>Air Palm</b> ({@code air_palm}): a blast of compressed chakra at the first enemy in {@code range}.</li>
 *   <li><b>Twin Lion Fists</b> ({@code lion_fists}): two lion heads of chakra fire over the fists for {@code duration} ticks.
 *       Every palm closes more points and strikes deeper, and a heavy hit <b>bites</b>: it tears chakra out of them.</li>
 * </ul>
 * Every palm also strikes inside the body (internal damage, {@link Byakugan#INTERNAL_DAMAGE}).
 */
public final class HyugaTechniques {
    private static final int[] WAVES = {2, 4, 8, 16, 32, 64, 128, 256};
    /** Waves when the JSON gives no {@code count} (it defaults to 1): 6, up to 64 palms. */
    private static final int DEFAULT_WAVES = 6;

    // ---------------------------------------------------------------- wave "Hyūga": tunable numbers (docs/TUNING.md)

    /** Byakugan → Gentle Fist accuracy: the eye guides the palm, so 64/128 Palms lock on in this wide a cone (was 25°)… */
    public static final float PALMS_AIM_DEGREES = 40f;
    /** …and the Air Palm in this one (was 20°). */
    public static final float AIR_PALM_AIM_DEGREES = 32f;
    /** Per mastery level (up to Lv 10): Rotation's radius grows this many blocks (3.5 → 5.5)… */
    public static final float ROTATION_RADIUS_PER_LEVEL = 0.2f;
    /** …and it spins this many ticks longer (16 → 26). */
    public static final int ROTATION_TICKS_PER_LEVEL = 1;
    /** Per level: 64/128 Palms close this much more of each wave's points (Lv 10 = ×1.6: a master's 64 Palms can close them all). */
    public static final float PALMS_POINTS_PER_LEVEL = 0.06f;
    /** Per level: the Air Palm reaches this much further (10 → 22 blocks) and closes one more point every this many levels. */
    public static final float AIR_PALM_RANGE_PER_LEVEL = 1.2f;
    public static final int AIR_PALM_LEVELS_PER_POINT = 2;
    /** Per level: the Twin Lion Fists burn this many ticks longer (15 s → 25 s). */
    public static final int LION_TICKS_PER_LEVEL = 20;

    /** A held Rotation: the longest it stands (ticks), its chakra a tick, and how long it must stand to dig its bowl. */
    public static final int ROTATION_MAX_HOLD = 200;
    public static final float ROTATION_DRAIN = 0.8f;
    public static final int BOWL_AFTER = 24;
    /** The bowl's radius: this much at once, more per held second, never past this share of the dome. */
    public static final float BOWL_START = 1.6f, BOWL_PER_SECOND = 0.4f, BOWL_SHARE = 0.85f;
    /** The Protective Palms' chakra a tick, what a blade takes every {@value #NET_BEAT} ticks, and the points it closes. */
    public static final float NET_DRAIN = 0.7f, NET_POINTS = 0.5f;
    public static final int NET_BEAT = 5;
    /** 64 Palms: points each wave closes, before mastery (the chest takes {@value #CHEST_SHARE} of them). */
    static final float[] WAVE_POINTS = {1f, 1.5f, 2f, 3f, 4.5f, 6f, 8f, 10f};
    public static final float CHEST_SHARE = 0.4f;
    /** Ticks from one beat to the next: the rhythm quickens. A press this close to the beat counts, this close is dead on. */
    static final int[] BEATS = {18, 14, 13, 12, 11, 10, 10, 10};
    public static final int BEAT_WINDOW = 5, BEAT_TRUE = 2;
    /** What a press dead on the beat is worth, and how often a class-C ninja finds the beat (more for better ones). */
    public static final float BEAT_BONUS = 1.25f, NPC_BEAT = 0.9f;
    /** A lion's bite: internal damage, chakra torn out of a player, and what the biter gets of it. */
    public static final float BITE_DAMAGE = 3f, BITE_CHAKRA = 18f, BITE_SHARE = 0.5f;

    /** The caster's mastery level of this technique (players: their book; NPC ninjas: their own practice). */
    static int mastery(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        if (caster instanceof Player player) {
            return com.noirm.player.ShinobiCapability.get(player).map(d -> d.jutsu().masteryLevel(ctx.id())).orElse(0);
        }
        return caster instanceof com.noirm.entity.SparringNinja ninja ? ninja.jutsuMastery(ctx.id()) : 0;
    }

    /** Rotation's radius at this mastery level. */
    public static float rotationRadius(float base, int level) {
        return base + ROTATION_RADIUS_PER_LEVEL * level;
    }

    /** The Air Palm's reach at this mastery level. */
    public static float airPalmRange(float base, int level) {
        return base + AIR_PALM_RANGE_PER_LEVEL * level;
    }

    /** How much each palm wave's closed points are multiplied at this mastery level. */
    public static float palmsPoints(int level) {
        return 1f + PALMS_POINTS_PER_LEVEL * level;
    }

    private static final Map<LivingEntity, Spin> SPINS = BodyMaps.weak();
    private static final Map<LivingEntity, Net> NETS = BodyMaps.weak();
    private static final Map<LivingEntity, Palms> PALMS = BodyMaps.weak();
    private static final Map<LivingEntity, Long> LIONS = BodyMaps.weak();

    private HyugaTechniques() {}

    /** Is {@code caster} still holding what started {@code id}: its key, or for a Rotation out of a guard, the guard? */
    private static boolean holding(LivingEntity caster, ResourceLocation id) {
        if (caster instanceof Player player) {
            com.noirm.combat.CombatState state = com.noirm.combat.CombatStates.getIfPresent(player);
            return JutsuCaster.keyHeld(player, id) || state != null && state.isGuarding(); // or the guard it came out of
        }
        return false;
    }

    /** Pays {@code chakra} for a tick of something held. False when there is none left. */
    private static boolean pay(LivingEntity caster, float chakra) {
        return !(caster instanceof Player player) || player.getAbilities().instabuild
                || ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(chakra)).orElse(false);
    }

    // ---------------------------------------------------------------- Rotation

    static void rotation(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        int level = mastery(ctx);
        long now = caster.level().getGameTime();
        Spin spin = new Spin(ctx.id(), now, rotationRadius(p.radius(), level), p.knockback(), p.posture() * ctx.power(), p.damage() * ctx.power());
        spin.until = now + p.duration() + ROTATION_TICKS_PER_LEVEL * level;
        if (!(caster instanceof Player)) {
            int longer = caster.getRandom().nextInt(24); // an NPC keeps it up as long as it likes
            spin.until += longer;
            spin.held = longer > 12;
        }
        NETS.remove(caster);
        SPINS.put(caster, spin);
        caster.level().playSound(null, caster.getX(), caster.getY(), caster.getZ(), NoirmSounds.ROTATION.get(), SoundSource.PLAYERS, 1.2f, 1f);
        spin(caster, spin, 0);
    }

    public static boolean isSpinning(LivingEntity entity) {
        Spin spin = SPINS.get(entity);
        return spin != null && entity.level().getGameTime() <= spin.until;
    }

    /** While spinning, every attack is turned away (and the attacker thrown back). */
    public static boolean deflect(LivingEntity target, Entity attacker) {
        if (!isSpinning(target)) {
            return false;
        }
        if (attacker instanceof LivingEntity living && living != target && living.distanceTo(target) < 6) {
            push(target, living, SPINS.get(target).knockback);
        }
        return true;
    }

    private static void spin(LivingEntity caster, Spin spin, int age) {
        if (!(caster.level() instanceof ServerLevel level)) {
            return;
        }
        if (age % 6 == 0) {
            JutsuCaster.castAnimation(caster, "gentle_fist_rotation", 8);
            HyugaPackets.show(caster, Kind.DOME, 10, spin.radius, 0);
        }
        if (age > 0 && age % 26 == 0) {
            level.playSound(null, caster.getX(), caster.getY(), caster.getZ(), NoirmSounds.ROTATION.get(), SoundSource.PLAYERS, 1f, 1.05f);
        }
        caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 4, 5, false, false, false));
        AABB area = caster.getBoundingBox().inflate(spin.radius);
        for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, area,
                e -> JutsuEffects.isTarget(caster, e) && e.isAlive() && !e.isSpectator() && e.distanceTo(caster) <= spin.radius)) {
            if (spin.touched.add(other.getId())) {
                JutsuEffects.hit(caster, other, spin.damage, 0, spin.posture, 0, other.position().subtract(caster.position()));
            }
            push(caster, other, spin.knockback);
        }
        if (age % 12 == 11) {
            spin.touched.clear(); // whoever comes back is hurt again
        }
        for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, area.inflate(1),
                e -> e.getOwner() != caster && e.distanceTo(caster) <= spin.radius + 1)) {
            Vec3 away = projectile.position().subtract(caster.position()).normalize();
            projectile.setDeltaMovement(away.scale(Math.max(0.6, projectile.getDeltaMovement().length())));
            projectile.setOwner(caster);
            projectile.hurtMarked = true;
        }
        if (age % 3 == 0 && caster.onGround()) {
            // the dome's edge grinds the ground: dust runs round with it
            double a = level.getGameTime() * 1.1;
            for (int i = 0; i < 3; i++) {
                double at = a + i * Math.PI * 2 / 3;
                Vec3 edge = caster.position().add(Math.cos(at) * spin.radius, 0.15, Math.sin(at) * spin.radius);
                Vfx.one(level, Vfx.smoke(0xB8AE9C, 0.5f, 14), edge, new Vec3(-Math.sin(at) * 0.18, 0.05, Math.cos(at) * 0.18));
            }
        }
    }

    private static void tickSpin(LivingEntity caster, Spin spin) {
        long now = caster.level().getGameTime();
        int age = (int) (now - spin.start);
        if (!caster.isAlive()) {
            SPINS.remove(caster);
            return;
        }
        if (now >= spin.until && age < ROTATION_MAX_HOLD && holding(caster, spin.id) && pay(caster, ROTATION_DRAIN)) {
            spin.until = now + 1; // held: the dome stands
            spin.held = true;
        }
        if (now > spin.until) {
            SPINS.remove(caster);
            HyugaPackets.show(caster, Kind.DOME, 0, 0f, 0);
            if (spin.held && age >= BOWL_AFTER && caster.onGround() && caster.level() instanceof ServerLevel level) {
                float r = Math.min(spin.radius * BOWL_SHARE, BOWL_START + BOWL_PER_SECOND * age / 20f);
                // the cap of a ball that sits mostly above the ground: a round bowl, not a pit
                Destruction.crater(level, caster.position().add(0, r * 0.45, 0), r * 1.25f, 12f);
            }
            return;
        }
        spin(caster, spin, age);
    }

    private static void push(LivingEntity from, LivingEntity other, float strength) {
        Vec3 away = other.position().subtract(from.position());
        Vec3 flat = new Vec3(away.x, 0, away.z);
        if (flat.lengthSqr() < 1e-4) {
            flat = Vec3.directionFromRotation(0, from.getYRot());
        }
        flat = flat.normalize();
        other.knockback(strength, -flat.x, -flat.z);
        other.hurtMarked = true;
    }

    // ---------------------------------------------------------------- Protective 64 Palms

    static void protectivePalms(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        long now = caster.level().getGameTime();
        Net net = new Net(ctx.id(), now, p.radius() + 0.15f * mastery(ctx), p.damage() * ctx.power(), Math.max(40, ROTATION_MAX_HOLD + 10 * mastery(ctx)));
        net.until = now + p.duration() + (caster instanceof Player ? 0 : 30 + caster.getRandom().nextInt(40));
        SPINS.remove(caster);
        NETS.put(caster, net);
        tickNet(caster, net);
    }

    /** The net of blades stands round {@code entity}: what flies at it is cut out of the air. */
    public static boolean isNetted(LivingEntity entity) {
        return NETS.containsKey(entity);
    }

    private static void tickNet(LivingEntity caster, Net net) {
        long now = caster.level().getGameTime();
        int age = (int) (now - net.start);
        if (now >= net.until && age < net.longest && holding(caster, net.id) && pay(caster, NET_DRAIN)) {
            net.until = now + 1;
        }
        if (!caster.isAlive() || now > net.until || CombatSystem.isStaggered(caster)) {
            NETS.remove(caster);
            HyugaPackets.show(caster, Kind.NET, 0, 0f, 0);
            return;
        }
        if (!(caster.level() instanceof ServerLevel level)) {
            return;
        }
        if (age % 8 == 0) {
            JutsuCaster.castAnimation(caster, "gentle_fist_protective", 10);
            HyugaPackets.show(caster, Kind.NET, 14, net.radius, 0);
        }
        if (age % 7 == 0) {
            level.playSound(null, caster.getX(), caster.getY(), caster.getZ(), NoirmSounds.BLADES.get(), SoundSource.PLAYERS, 0.7f, 0.95f + level.random.nextFloat() * 0.15f);
        }
        caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 4, 2, false, false, false));
        AABB area = caster.getBoundingBox().inflate(net.radius);
        for (Projectile shot : level.getEntitiesOfClass(Projectile.class, area.inflate(1),
                e -> e.getOwner() != caster && !(e.getOwner() instanceof LivingEntity by && !JutsuEffects.isTarget(caster, by))
                        && e.distanceTo(caster) <= net.radius + 0.8)) {
            cut(level, caster, shot);
        }
        if (age % NET_BEAT == 0) {
            for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, area,
                    e -> JutsuEffects.isTarget(caster, e) && e.isAlive() && !e.isSpectator() && e.distanceTo(caster) <= net.radius)) {
                CombatSystem.withoutVanillaKnockback(() -> JutsuEffects.hit(caster, other, net.damage, 0.25f, 3f, 0,
                        other.position().subtract(caster.position())));
                Byakugan.closePoints(caster, other, NET_POINTS * Tenketsu.resistance(caster, other), 2f);
            }
        }
    }

    /** One blade meets one shot: it falls apart. */
    private static void cut(ServerLevel level, LivingEntity caster, Projectile shot) {
        Vec3 at = shot.position();
        Vfx.burst(level, Vfx.glow(0xFFFFFF, Byakugan.colour(caster), 0.35f, 0.05f, 5), at, 6, 0.1, 0.12);
        level.playSound(null, at.x, at.y, at.z, NoirmSounds.BLADES.get(), SoundSource.PLAYERS, 0.9f, 1.4f);
        shot.discard();
    }

    // ---------------------------------------------------------------- 64 Palms

    /** Is there someone for a technique that needs a body in reach? True for all the others. */
    static boolean hasTarget(LivingEntity caster, JutsuDefinition def) {
        return !"palms".equals(def.behavior()) || JutsuBehaviors.lookTarget(caster, def.params().range(), PALMS_AIM_DEGREES) != null;
    }

    static void palms(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        LivingEntity target = JutsuBehaviors.lookTarget(caster, p.range(), PALMS_AIM_DEGREES);
        if (target == null) {
            return;
        }
        int waves = p.count() > 1 ? Mth.clamp(p.count(), 1, WAVES.length) : DEFAULT_WAVES; // count defaults to 1: 64 Palms
        begin(caster, target, new Palms(target, p.damage() * ctx.power(), p.posture() * ctx.power(), p.knockback(), waves, palmsPoints(mastery(ctx))));
    }

    /** The style's full bar: the 64 Palms straight out of a finisher that opened the field. */
    public static void openField(LivingEntity caster, LivingEntity target) {
        JutsuDefinition def = JutsuData.get(Byakugan.SIXTY_FOUR_PALMS);
        if (def == null || PALMS.containsKey(caster)) {
            return;
        }
        JutsuContext ctx = JutsuCaster.context(caster, Byakugan.SIXTY_FOUR_PALMS, def);
        JutsuDefinition.Params p = def.params();
        begin(caster, target, new Palms(target, p.damage() * ctx.power(), p.posture() * ctx.power(), p.knockback(), DEFAULT_WAVES, palmsPoints(mastery(ctx))));
    }

    private static void begin(LivingEntity caster, LivingEntity target, Palms palms) {
        long now = caster.level().getGameTime();
        palms.beat = now + BEATS[0];
        PALMS.put(caster, palms);
        hold(target, BEATS[0] + BEAT_WINDOW + 6);
        caster.level().playSound(null, caster.getX(), caster.getY(), caster.getZ(), NoirmSounds.FIELD.get(), SoundSource.PLAYERS, 1f, 1f);
        HyugaPackets.show(caster, Kind.FIELD, BEATS[0] + 20, FIELD_RADIUS, 0);
        tellRhythm(caster, palms, BEATS[0], 0);
        if (caster instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.palms.start"), true);
        }
    }

    /** The field's radius on the ground, blocks. */
    public static final float FIELD_RADIUS = 3.2f;

    private static void hold(LivingEntity target, int ticks) {
        CombatSystem.stun(target, ticks);
        target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
        target.hurtMarked = true;
    }

    private static void tellRhythm(LivingEntity caster, Palms palms, int ticks, int how) {
        if (caster instanceof ServerPlayer player) {
            boolean over = palms.wave >= palms.waves || how == 3;
            NoirmNetwork.sendToPlayer(player, new HyugaPackets.Rhythm(over ? -1 : palms.wave, palms.waves, ticks, how, over ? 0 : WAVES[palms.wave]));
        }
    }

    /**
     * A press of the attack key in the middle of 64 Palms: near the beat it throws the wave; a stray press is forgiven once.
     * Returns true if {@code caster} is throwing them at all (the press belongs to them).
     */
    public static boolean press(LivingEntity caster) {
        Palms palms = PALMS.get(caster);
        if (palms == null) {
            return false;
        }
        long now = caster.level().getGameTime();
        long off = Math.abs(now - palms.beat);
        if (palms.pressed || off > BEAT_WINDOW) {
            // the press right after a wave is a hand that hasn't stopped yet; any other is out of time
            if (!palms.pressed && now - palms.lastWave > 4 && ++palms.strays > 1) {
                miss(caster, palms);
            }
            return true;
        }
        palms.pressed = true;
        wave(caster, palms, off <= BEAT_TRUE);
        return true;
    }

    private static void miss(LivingEntity caster, Palms palms) {
        PALMS.remove(caster);
        tellRhythm(caster, palms, 0, 3);
        HyugaPackets.show(caster, Kind.FIELD, 0, 0f, 0);
        if (palms.target.isAlive()) {
            push(caster, palms.target, 0.9f);
        }
        if (caster instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.palms.missed", palms.wave == 0 ? 0 : WAVES[palms.wave - 1]), true);
        }
    }

    // ---------------------------------------------------------------- Air Palm

    static void airPalm(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        Vec3 look = caster.getLookAngle();
        Vec3 from = caster.getEyePosition().add(look.scale(0.6));
        int stars = mastery(ctx);
        float range = airPalmRange(p.range(), stars);
        LivingEntity target = JutsuBehaviors.lookTarget(caster, range, AIR_PALM_AIM_DEGREES);
        double reach = target != null ? target.distanceTo(caster) : range;
        HyugaPackets.show(caster, Kind.AIR, 10, (float) reach, 1);
        JutsuCaster.castAnimation(caster, "gentle_fist_air_palm", 14);
        caster.level().playSound(null, caster.getX(), caster.getY(), caster.getZ(), NoirmSounds.PALM_HEAVY.get(), SoundSource.PLAYERS, 1f, 1.25f);
        if (target == null) {
            return;
        }
        JutsuEffects.hit(caster, target, p.damage() * ctx.power(), p.knockback(), p.posture() * ctx.power(), 0, target.position().subtract(caster.position()));
        Byakugan.internalDamage(caster, target, p.damage() * ctx.power() * Byakugan.INTERNAL_DAMAGE);
        float points = (Math.max(1, p.count()) + stars / (float) AIR_PALM_LEVELS_PER_POINT) * 0.6f * Tenketsu.resistance(caster, target);
        Byakugan.strike(caster, target, com.noirm.dojutsu.GentleFistArts.gateOf(caster, target), points);
        NoirmNetwork.sendToTrackingAndSelf(target, new HyugaPackets.Palm(caster.getId(), target.getId(), 0.68f, 1f, Byakugan.colour(caster)));
    }

    // ---------------------------------------------------------------- Twin Lion Fists

    static void lionFists(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        LIONS.put(caster, caster.level().getGameTime() + Math.max(20, ctx.params().duration()) + LION_TICKS_PER_LEVEL * mastery(ctx));
        caster.level().playSound(null, caster.getX(), caster.getY(), caster.getZ(), NoirmSounds.LIONS.get(), SoundSource.PLAYERS, 1f, 1f);
        JutsuCaster.castAnimation(caster, "gentle_fist_lions", 22);
        lionsShown(caster);
        if (caster instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.lion_fists.on"), true);
        }
    }

    /** True while the Twin Lion Fists burn on {@code entity}'s hands. */
    public static boolean lionFistsActive(LivingEntity entity) {
        Long until = LIONS.get(entity);
        return until != null && entity.level().getGameTime() <= until;
    }

    private static void lionsShown(LivingEntity entity) {
        Long until = LIONS.get(entity);
        int left = until == null ? 0 : (int) Math.max(0, until - entity.level().getGameTime());
        HyugaPackets.show(entity, Kind.LIONS, left, 1f, com.noirm.dojutsu.SunsEye.stage(entity));
    }

    private static void tickLions(LivingEntity entity) {
        if (!lionFistsActive(entity) || !entity.isAlive() || Byakugan.isSealed(entity)) {
            LIONS.remove(entity);
            lionsShown(entity);
        } else if (entity.tickCount % 40 == 0) {
            lionsShown(entity); // for whoever came near since
        }
    }

    /** A heavy hit with the lions burning: the jaws close, deep damage, and chakra torn out into the one who bites. */
    public static void bite(LivingEntity attacker, LivingEntity target) {
        HyugaPackets.show(attacker, Kind.BITE, 12, 1f, attacker.getRandom().nextInt(2));
        attacker.level().playSound(null, target.getX(), target.getY(), target.getZ(), NoirmSounds.LION_BITE.get(), SoundSource.PLAYERS, 1f, 1f);
        Byakugan.internalDamage(attacker, target, BITE_DAMAGE);
        float torn = BITE_CHAKRA;
        if (target instanceof Player player) {
            torn = ShinobiCapability.get(player).map(d -> {
                float had = d.getChakra();
                d.setChakra(had - BITE_CHAKRA);
                return Math.min(had, BITE_CHAKRA);
            }).orElse(0f);
        }
        if (attacker instanceof Player player) {
            float share = torn * BITE_SHARE;
            ShinobiCapability.get(player).ifPresent(d -> d.setChakra(d.getChakra() + share));
        }
    }

    /** Is {@code caster} in the middle of 64 Palms? */
    public static boolean isStriking(LivingEntity caster) {
        return PALMS.containsKey(caster);
    }

    // ---------------------------------------------------------------- ticking

    /** Called every server tick for every living entity. */
    public static void tick(LivingEntity entity) {
        Spin spin = SPINS.get(entity);
        if (spin != null) {
            tickSpin(entity, spin);
        }
        Net net = NETS.get(entity);
        if (net != null) {
            tickNet(entity, net);
        }
        Palms palms = PALMS.get(entity);
        if (palms != null) {
            tickPalms(entity, palms);
        }
        if (LIONS.containsKey(entity)) {
            tickLions(entity);
        }
        GentleGates.tick(entity);
        com.noirm.dojutsu.GentleFistArts.tick(entity); // internal bleeding, chakra points
    }

    private static void tickPalms(LivingEntity caster, Palms palms) {
        LivingEntity target = palms.target;
        long now = caster.level().getGameTime();
        if (!caster.isAlive() || !target.isAlive() || caster.distanceTo(target) > 6 || CombatSystem.isStaggered(caster)) {
            PALMS.remove(caster);
            HyugaPackets.show(caster, Kind.FIELD, 0, 0f, 0);
            tellRhythm(caster, palms, 0, 3);
            return;
        }
        caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 4, 5, false, false, false));
        if (caster instanceof ServerPlayer) {
            if (now > palms.beat + BEAT_WINDOW) {
                miss(caster, palms);
            }
        } else if (now >= palms.beat) {
            // an NPC finds the beat by its class; a ninja of the top classes never loses it
            float find = NPC_BEAT + (com.noirm.bounty.NinjaClass.power(caster) - 15f) / 300f;
            if (palms.wave >= 2 && caster instanceof com.noirm.entity.SparringNinja && caster.getRandom().nextFloat() > find) {
                miss(caster, palms);
            } else {
                wave(caster, palms, true);
            }
        }
    }

    /** One wave of palms lands. */
    private static void wave(LivingEntity caster, Palms palms, boolean deadOn) {
        LivingEntity target = palms.target;
        long now = caster.level().getGameTime();
        int index = palms.wave++;
        int count = WAVES[index];
        boolean last = palms.wave >= palms.waves;
        int next = last ? 0 : BEATS[palms.wave];
        palms.beat = now + next;
        palms.pressed = false;
        palms.lastWave = now;
        caster.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
        Vec3 direction = target.position().subtract(caster.position());
        if (last) {
            JutsuEffects.hit(caster, target, palms.damage, palms.knockback, palms.posture, 0, direction); // the last palm sends them flying
        } else {
            // The waves before it hold them in place: vanilla's push on every hit used to knock the
            // target out of reach after a few waves, so the technique rarely finished.
            CombatSystem.withoutVanillaKnockback(() -> JutsuEffects.hit(caster, target, palms.damage, 0, palms.posture, 0, direction));
        }
        Byakugan.internalDamage(caster, target, palms.damage * Byakugan.INTERNAL_DAMAGE); // every wave strikes inside
        float points = WAVE_POINTS[index] * palms.points * (deadOn ? BEAT_BONUS : 1f) * Tenketsu.resistance(caster, target);
        Byakugan.strike(caster, target, Tenketsu.Gate.CHEST, points * CHEST_SHARE);
        Byakugan.closePoints(caster, target, points * (1f - CHEST_SHARE), count * 0.6f);
        if (!last && target.isAlive()) {
            hold(target, next + BEAT_WINDOW + 6);
        }
        int show = last ? 14 : next + BEAT_WINDOW;
        JutsuCaster.castAnimation(caster, last ? "gentle_fist_falling_mountain" : "gentle_fist_wave", last ? 20 : Math.max(8, next));
        HyugaPackets.show(caster, Kind.FIELD, show + 14, FIELD_RADIUS, palms.wave);
        int flashes = Math.min(9, 2 + index * 2);
        for (int i = 0; i < flashes; i++) {
            float height = 0.25f + 0.65f * caster.getRandom().nextFloat();
            NoirmNetwork.sendToTrackingAndSelf(target, new HyugaPackets.Palm(caster.getId(), target.getId(), height,
                    last && i == 0 ? 1f : 0.1f, Byakugan.colour(caster)));
        }
        caster.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                last ? NoirmSounds.PALM_HEAVY.get() : NoirmSounds.PALM.get(), SoundSource.PLAYERS, 1f, Mth.clamp(0.85f + index * 0.07f, 0.85f, 1.4f));
        tellRhythm(caster, palms, next, deadOn ? 2 : 1);
        if (caster instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.palms.wave", count), true);
        }
        if (last) {
            PALMS.remove(caster);
        }
    }

    /** The Protective Palms and the Rotation: what is standing round someone. */
    private static final class Spin {
        final ResourceLocation id;
        final long start;
        final float radius, knockback, posture, damage;
        final java.util.Set<Integer> touched = new java.util.HashSet<>();
        long until;
        /** Kept up past its quick turn: only then does it wear a bowl into the ground. */
        boolean held;

        Spin(ResourceLocation id, long start, float radius, float knockback, float posture, float damage) {
            this.id = id;
            this.start = start;
            this.radius = radius;
            this.knockback = knockback;
            this.posture = posture;
            this.damage = damage;
        }
    }

    private static final class Net {
        final ResourceLocation id;
        final long start;
        final float radius, damage;
        final int longest;
        long until;

        Net(ResourceLocation id, long start, float radius, float damage, int longest) {
            this.id = id;
            this.start = start;
            this.radius = radius;
            this.damage = damage;
            this.longest = longest;
        }
    }

    private static final class Palms {
        final LivingEntity target;
        final float damage, posture, knockback;
        final int waves;
        /** Mastery: each wave's closed points are multiplied by this. */
        final float points;
        int wave, strays;
        /** The next beat, the last wave thrown, and whether this beat was already answered. */
        long beat, lastWave = Long.MIN_VALUE / 2;
        boolean pressed;

        Palms(LivingEntity target, float damage, float posture, float knockback, int waves, float points) {
            this.target = target;
            this.damage = damage;
            this.posture = posture;
            this.knockback = knockback;
            this.waves = waves;
            this.points = points;
        }
    }
}
