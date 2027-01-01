package com.noirm.jiraiya;

import com.noirm.Noirm;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.jutsu.JutsuContext;
import com.noirm.master.Apprentices;
import com.noirm.summon.Summons;
import com.noirm.summon.Toad;
import com.noirm.summon.ToadOil;
import com.noirm.traits.PerkEffects;
import com.noirm.world.Land;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Jiraiya's techniques (wave "Jiraiya", docs/WAVE_JIRAIYA.md), as jutsu behaviours:
 * <ul>
 *   <li>{@code oil_bullet}: Toad Oil Bullet, a stream of oil patches ahead ({@link ToadOil}); fire lights them.</li>
 *   <li>{@code oil_flame_bullet}: Toad Oil Flame Bullet: oil and fire together. With your toad out it spits the oil
 *       (the combo: +50 % fire).</li>
 *   <li>{@code lions_mane}: Wild Lion's Mane: your hair grows into a hardened guard: melee blows on you are blunted
 *       ({@link #MANE_GUARD}) and the needles prick the attacker back.</li>
 *   <li>{@code toad_mouth}: Toad Mouth Trap: the ground ahead becomes a toad's gullet: everything in it is held (no
 *       jumping, slowed to a crawl) and slowly digested.</li>
 *   <li>{@code swamp}: Swamp of the Underworld: a mud swamp ahead pulls everything in toward its middle and down.</li>
 *   <li>{@code barrier_dome}: Barrier Encampment: a sensing dome around you; whoever's inside glows for you and
 *       anyone hostile who walks in is announced.</li>
 *   <li>{@code five_seal} / {@code five_unseal}: the Five-Elements Seal on whoever you touch (no jutsu while it
 *       lasts: {@code noirm:chakra_seal}), and the Unseal that lifts it from you and your friends.</li>
 *   <li>{@code frog_kata} ({@link FrogKata}) and {@code toad_sage_mode} ({@link ToadSage}).</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class JiraiyaTechniques {
    public static final float MANE_GUARD = 0.55f;
    public static final float MANE_THORNS = 3f;
    public static final int SEAL_TICKS_PLAYER = 20 * 20, SEAL_TICKS_NPC = 20 * 30;

    /** Lion's Mane: guarded until this game time. */
    private static final Map<UUID, Long> MANE = new HashMap<>();

    /** A lasting area: the toad's gullet, the swamp, the barrier. */
    public static final class Zone {
        public final String kind;
        public final ServerLevel level;
        public Vec3 centre;
        public final float radius;
        public final long until;
        public final UUID owner;
        final Set<UUID> caught = new HashSet<>();

        Zone(String kind, ServerLevel level, Vec3 centre, float radius, long until, UUID owner) {
            this.kind = kind;
            this.level = level;
            this.centre = centre;
            this.radius = radius;
            this.until = until;
            this.owner = owner;
        }
    }

    private static final List<Zone> ZONES = new ArrayList<>();

    private JiraiyaTechniques() {}

    public static List<Zone> zones() {
        return ZONES;
    }

    // ================================================================ aiming

    /** Where the caster aims: an NPC at its target, a player at the block they look at (within {@code range}). */
    public static Vec3 aim(LivingEntity caster, double range) {
        if (caster instanceof Mob mob && mob.getTarget() != null) {
            return mob.getTarget().position();
        }
        Vec3 eye = caster.getEyePosition();
        Vec3 end = eye.add(caster.getViewVector(1f).scale(range));
        BlockHitResult hit = caster.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        Vec3 at = hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
        BlockPos pos = BlockPos.containing(at);
        for (int i = 0; i < 8 && caster.level().getBlockState(pos.below()).isAir(); i++) {
            pos = pos.below();
        }
        return new Vec3(at.x, pos.getY(), at.z);
    }

    /** The living thing in front of the caster within {@code range} (an NPC's target), or null. */
    public static LivingEntity touched(LivingEntity caster, double range) {
        if (caster instanceof Mob mob && mob.getTarget() != null && mob.getTarget().distanceTo(caster) <= range + 1) {
            return mob.getTarget();
        }
        Vec3 eye = caster.getEyePosition();
        Vec3 look = caster.getViewVector(1f);
        LivingEntity best = null;
        double bestDot = 0.9;
        for (LivingEntity e : caster.level().getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(range),
                e -> e != caster && e.isAlive())) {
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(eye);
            if (to.length() > range + e.getBbWidth()) {
                continue;
            }
            double dot = to.normalize().dot(look);
            if (dot > bestDot) {
                bestDot = dot;
                best = e;
            }
        }
        return best;
    }

    /** Friends of the caster: themselves, their toads, clones, tame animals, crew. */
    public static boolean friendly(LivingEntity caster, Entity e) {
        if (e == caster) {
            return true;
        }
        if (e instanceof Toad toad && (toad.isOwnedBy(caster) || toad.bound() && caster instanceof Mob)) {
            return true;
        }
        if (e instanceof TamableAnimal tame && tame.isOwnedBy(caster)) {
            return true;
        }
        if (e instanceof com.noirm.entity.ShadowClone clone && clone.isOwnedBy(caster)) {
            return true;
        }
        return caster instanceof Player player && e instanceof LivingEntity l && player.getUUID().equals(com.noirm.ally.Crew.sideOf(l));
    }

    // ================================================================ oil

    public static void oilBullet(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        Vec3 dir = aim(caster, 12).subtract(caster.position()).multiply(1, 0, 1);
        dir = dir.lengthSqr() < 0.01 ? ctx.flatLook() : dir.normalize();
        ToadOil.stream(caster, dir, ctx.params().range(), false);
    }

    public static void oilFlameBullet(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 aim = aim(caster, 14);
        Vec3 dir = aim.subtract(caster.position()).multiply(1, 0, 1);
        dir = dir.lengthSqr() < 0.01 ? ctx.flatLook() : dir.normalize();
        Toad toad = caster instanceof ServerPlayer sp ? Summons.partner(sp) : null;
        boolean combo = toad != null && toad.willingToCombo() && toad.distanceTo(caster) < 20;
        if (combo) {
            toad.playAction(Toad.ACT_SPIT);
        }
        List<ToadOil.Patch> patches = ToadOil.stream(combo ? toad : caster, dir, ctx.params().range(), combo);
        // the flame rides the oil out: a burst of fire along the line, then every patch goes up
        Vec3 mouth = caster.getEyePosition().add(dir.scale(0.5)).add(0, -0.15, 0), far = caster.position().add(dir.scale(ctx.params().range())).add(0, 0.8, 0);
        int[] age = {0};
        com.noirm.jutsu.JutsuBehaviors.goOn(t -> {
            Ink.of(InkKind.JET, InkLook.FIRE).at(mouth).to(far).size(combo ? 2.6 : 1.9).life(5).key(caster, 9).send(level);
            return ++age[0] > 14;
        });
        level.playSound(null, caster.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.2f, 0.7f);
        for (ToadOil.Patch p : patches) {
            ToadOil.ignite(level, p.centre, 0.5, caster);
        }
        float hit = ctx.params().damage() * ctx.power() * (combo ? ToadOil.COMBO_BONUS : 1f);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(caster.position(), caster.position().add(dir.scale(12)))
                .inflate(2), e -> !friendly(caster, e) && e.isAlive())) {
            e.setSecondsOnFire(5);
            e.hurt(level.damageSources().indirectMagic(caster, caster), hit);
        }
    }

    // ================================================================ Wild Lion's Mane

    public static void lionsMane(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        int ticks = ctx.params().duration();
        MANE.put(caster.getUUID(), caster.level().getGameTime() + ticks);
        long until = caster.level().getGameTime() + ticks;
        com.noirm.jutsu.JutsuBehaviors.goOn(t -> { // the hair grows, winds round its owner and stands on end
            if (!caster.isAlive() || caster.level() != ctx.level() || caster.level().getGameTime() >= until) {
                return true;
            }
            if (caster.level().getGameTime() % 3 == 0) {
                Ink.of(InkKind.COIL, InkLook.HAIR).at(Vec3.ZERO).on(caster).size(caster.getBbWidth() * 0.85).wide(caster.getBbHeight() * 1.02).power(0.17).life(6).key(caster, 9).send(caster.level());
            }
            return false;
        });
        ctx.level().playSound(null, caster.blockPosition(), SoundEvents.ARMOR_EQUIP_CHAIN, SoundSource.PLAYERS, 1f, 0.6f);
        if (caster instanceof Player p) {
            p.displayClientMessage(Component.translatable("message.noirm.jiraiya.mane_on", ticks / 20).withStyle(ChatFormatting.GRAY), true);
        }
    }

    public static boolean maneUp(LivingEntity entity) {
        Long until = MANE.get(entity.getUUID());
        return until != null && until > entity.level().getGameTime();
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || !maneUp(victim)) {
            return;
        }
        Entity attacker = event.getSource().getDirectEntity();
        if (attacker instanceof LivingEntity hitter && attacker == event.getSource().getEntity() && hitter.distanceTo(victim) < 5) {
            event.setAmount(event.getAmount() * MANE_GUARD);
            hitter.hurt(victim.damageSources().thorns(victim), MANE_THORNS);
            Vec3 away = hitter.position().subtract(victim.position()).normalize().scale(0.6);
            hitter.push(away.x, 0.2, away.z);
            Ink.of(InkKind.SPIKE_RING, InkLook.HAIR).at(victim.position()).size(1.5).wide(1.1).life(14).send(victim.level());
            if (victim instanceof Player p) {
                Apprentices.progress(p, "lion_mane", 1f);
            }
        }
    }

    // ================================================================ areas

    public static void toadMouth(JutsuContext ctx) {
        Vec3 at = aim(ctx.caster(), ctx.params().range());
        zone("toad_mouth", ctx, at, ctx.params().radius(), ctx.params().duration());
        ctx.level().playSound(null, BlockPos.containing(at), SoundEvents.SLIME_BLOCK_PLACE, SoundSource.PLAYERS, 1.5f, 0.5f);
        ctx.level().playSound(null, BlockPos.containing(at), SoundEvents.FROG_AMBIENT, SoundSource.PLAYERS, 1.5f, 0.4f);
    }

    public static void swamp(JutsuContext ctx) {
        Vec3 at = aim(ctx.caster(), ctx.params().range());
        zone("swamp", ctx, at, ctx.params().radius(), ctx.params().duration());
        ctx.level().playSound(null, BlockPos.containing(at), SoundEvents.MUD_PLACE, SoundSource.PLAYERS, 1.5f, 0.5f);
    }

    public static void barrier(JutsuContext ctx) {
        Zone z = zone("barrier", ctx, ctx.caster().position(), ctx.params().radius(), ctx.params().duration());
        z.caught.add(ctx.caster().getUUID());
        Ink.of(InkKind.SCRIPT, InkLook.WRITING).at(ctx.caster().position()).along(new Vec3(4, 0, 0)).size(0.36).power(8).life(44).send(ctx.level());
        ctx.level().playSound(null, ctx.caster().blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1f, 1.4f);
    }

    private static Zone zone(String kind, JutsuContext ctx, Vec3 at, float radius, int ticks) {
        Zone z = new Zone(kind, ctx.level(), at, radius * Math.max(1f, (float) Math.sqrt(ctx.power())), ctx.level().getGameTime() + ticks,
                ctx.caster().getUUID());
        ZONES.add(z);
        return z;
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ZONES.isEmpty()) {
            return;
        }
        for (Iterator<Zone> it = ZONES.iterator(); it.hasNext(); ) {
            Zone z = it.next();
            long now = z.level.getGameTime();
            if (now >= z.until || !Land.ready(z.level, BlockPos.containing(z.centre))) {
                it.remove();
                continue;
            }
            Entity ownerEntity = z.level.getEntity(z.owner);
            LivingEntity owner = ownerEntity instanceof LivingEntity l ? l : null;
            if ("barrier".equals(z.kind) && owner != null) {
                z.centre = owner.position(); // the dome moves with you
            }
            if (now % 4 == 0) {
                tickZone(z, owner, now);
            }
        }
    }

    /** A zone made directly (tests and boss phases): {@code kind} is toad_mouth, swamp or barrier. */
    public static Zone zoneAt(String kind, ServerLevel level, Vec3 centre, float radius, int ticks, UUID owner) {
        Zone z = new Zone(kind, level, centre, radius, level.getGameTime() + ticks, owner);
        ZONES.add(z);
        return z;
    }

    /** One step of a zone with its owner given (tests: their player isn't in the level). */
    public static void tickZone(Zone z, LivingEntity owner) {
        tickZone(z, owner, z.level.getGameTime() - z.level.getGameTime() % 20);
    }

    private static void tickZone(Zone z, LivingEntity owner, long now) {
        ServerLevel level = z.level;
        AABB box = new AABB(z.centre, z.centre).inflate(z.radius, "barrier".equals(z.kind) ? z.radius : 2.5, z.radius);
        List<LivingEntity> inside = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && e.position().distanceTo(z.centre) <= z.radius && (owner == null ? !e.getUUID().equals(z.owner) : !friendly(owner, e)));
        switch (z.kind) {
            case "toad_mouth" -> {
                Ink.of(InkKind.GULLET, InkLook.FLESH).at(z.centre).size(z.radius).wide(z.radius * 0.72).life(9).near().send(level);
                for (LivingEntity e : inside) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 4, false, false));
                    Vec3 m = e.getDeltaMovement();
                    e.setDeltaMovement(m.x * 0.3, Math.min(0, m.y), m.z * 0.3);
                    e.hurtMarked = true;
                    if (now % 20 == 0) {
                        e.hurt(owner == null ? level.damageSources().magic() : level.damageSources().indirectMagic(owner, owner), 1.5f);
                    }
                    if (z.caught.add(e.getUUID()) && owner instanceof Player p && !(e instanceof Player)) {
                        Apprentices.progress(p, "toad_mouth", 1f);
                        p.displayClientMessage(Component.translatable("message.noirm.jiraiya.swallowed", e.getDisplayName())
                                .withStyle(ChatFormatting.GOLD), true);
                    }
                }
            }
            case "swamp" -> {
                Ink.of(InkKind.MIRE, InkLook.MUD).at(z.centre).size(z.radius).life(9).near().send(level);
                for (LivingEntity e : inside) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 3, false, false));
                    e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 20, 0, false, false));
                    Vec3 pull = z.centre.subtract(e.position()).multiply(1, 0, 1).scale(0.06);
                    e.setDeltaMovement(e.getDeltaMovement().multiply(0.5, 1, 0.5).add(pull.x, -0.08, pull.z));
                    e.hurtMarked = true;
                    if (now % 20 == 0) {
                        e.hurt(owner == null ? level.damageSources().magic() : level.damageSources().indirectMagic(owner, owner), 1f);
                    }
                }
            }
            case "barrier" -> {
                for (LivingEntity e : inside) {
                    e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false));
                    if (z.caught.add(e.getUUID()) && owner instanceof Player p && e instanceof Mob mob && (mob.getTarget() == p || e instanceof net.minecraft.world.entity.monster.Enemy
                            || e instanceof com.noirm.entity.SparringNinja)) {
                        p.displayClientMessage(Component.translatable("message.noirm.jiraiya.barrier_alert", e.getDisplayName())
                                .withStyle(ChatFormatting.YELLOW), true);
                        level.playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 1f, 1.6f);
                    }
                }
            }
            default -> { }
        }
    }

    // ================================================================ the Five-Elements Seal

    public static void fiveSeal(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        LivingEntity target = touched(caster, ctx.params().range());
        if (target == null || friendly(caster, target)) {
            if (caster instanceof Player p) {
                p.displayClientMessage(Component.translatable("message.noirm.jiraiya.seal_miss").withStyle(ChatFormatting.GRAY), true);
            }
            return;
        }
        seal(target, caster);
    }

    /** The five fingertips of the seal: no jutsu for a while. */
    public static void seal(LivingEntity target, LivingEntity by) {
        int ticks = target instanceof Player ? SEAL_TICKS_PLAYER : SEAL_TICKS_NPC;
        target.addEffect(new MobEffectInstance(PerkEffects.CHAKRA_SEAL.get(), ticks, 0));
        com.noirm.jutsu.JutsuCaster.cancel(target);
        ServerLevel level = (ServerLevel) target.level();
        Vec3 way = by == null ? target.getLookAngle() : by.position().subtract(target.position());
        way = way.multiply(1, 0, 1).lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : way.multiply(1, 0, 1).normalize();
        Vec3 belly = new Vec3(0, target.getBbHeight() * 0.5, 0).add(way.scale(target.getBbWidth() * 0.5 + 0.1));
        Ink.of(InkKind.MARK, InkLook.VIOLET).at(belly).along(way).on(target).size(0.62).power(1).life(50).send(level);
        Ink.of(InkKind.FLASH, InkLook.VIOLET).at(target.position().add(belly)).size(1).life(7).send(level);
        Ink.of(InkKind.RINGS, InkLook.VIOLET).at(target.position().add(belly)).along(way).size(1.5).wide(0.3).life(12).send(level);
        for (int i = 0; i < 5; i++) { // a flame at each of the five fingertips
            double g = i * Math.PI * 2 / 5;
            Vec3 side = new Vec3(-way.z, 0, way.x);
            Ink.of(InkKind.FLAMES, InkLook.VIOLET).at(target.position().add(belly).add(way.scale(0.1)).add(side.scale(Math.cos(g) * 0.34)).add(0, Math.sin(g) * 0.34, 0)).size(0.07).power(0.3).life(14).send(level);
        }
        level.playSound(null, target.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1f, 0.6f);
        if (by instanceof Player p) {
            Apprentices.progress(p, "seal", 1f);
            p.displayClientMessage(Component.translatable("message.noirm.jiraiya.sealed", target.getDisplayName(), ticks / 20)
                    .withStyle(ChatFormatting.GOLD), true);
        }
        if (target instanceof Player p) {
            p.displayClientMessage(Component.translatable("message.noirm.jiraiya.sealed_you", ticks / 20).withStyle(ChatFormatting.RED), true);
        }
    }

    public static void fiveUnseal(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        int freed = 0;
        for (LivingEntity e : ctx.level().getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(4), e -> friendly(caster, e))) {
            if (e.hasEffect(PerkEffects.CHAKRA_SEAL.get())) {
                e.removeEffect(PerkEffects.CHAKRA_SEAL.get());
                freed++;
            }
        }
        Vec3 way = ctx.flatLook();
        Ink.of(InkKind.MARK, InkLook.HEAL).at(new Vec3(0, caster.getBbHeight() * 0.5, 0).add(way.scale(0.45))).along(way).on(caster).size(0.6).power(1).life(16).send(ctx.level());
        Ink.of(InkKind.SLIVERS, InkLook.WRITING).at(caster.position().add(0, 1, 0).add(way.scale(0.45))).size(0.6).life(20).send(ctx.level());
        if (caster instanceof Player p) {
            Apprentices.progress(p, "unseal", 1f);
            p.displayClientMessage(Component.translatable("message.noirm.jiraiya.unsealed", freed).withStyle(ChatFormatting.AQUA), true);
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ZONES.clear();
        MANE.clear();
    }
}
