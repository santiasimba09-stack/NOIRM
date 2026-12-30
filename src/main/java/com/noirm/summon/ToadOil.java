package com.noirm.summon;

import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.world.Land;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Toad oil (wave "Jiraiya", docs/WAVE_JIRAIYA.md): a slick patch on the ground. Anyone in it is slowed and slips;
 * fire (a fire jutsu cast near it, a burning entity or a fire block in it) sets it alight: a burning field that sets
 * everything in it on fire and hurts them. Oil spat by your toad and lit by your fire is the <b>Toad Oil Flame
 * Bullet</b> combo: the fire hits half again as hard ({@link #COMBO_BONUS}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class ToadOil {
    public static final float RADIUS = 2.5f;
    public static final int SLICK_TICKS = 20 * 8;
    public static final int BURN_TICKS = 20 * 5;
    public static final float BURN_RADIUS = 4f;
    /** Burn damage every half second. */
    public static final float BURN_DAMAGE = 2.5f;
    public static final float COMBO_BONUS = 1.5f;
    /** A fire jutsu cast within this many blocks of a slick lights it. */
    public static final double FIRE_REACH = 14;
    private static final DustParticleOptions OIL = new DustParticleOptions(new Vector3f(0.55f, 0.42f, 0.12f), 1.2f);

    /** One patch of oil. */
    public static final class Patch {
        public final ServerLevel level;
        public final Vec3 centre;
        public final UUID owner;
        /** Spat by a summoner's toad: lit by the summoner's fire, it's the combo. */
        public final boolean toad;
        public long expires;
        public long burningUntil;
        public boolean combo;
        public float radius = RADIUS;

        Patch(ServerLevel level, Vec3 centre, UUID owner, boolean toad, long expires) {
            this.level = level;
            this.centre = centre;
            this.owner = owner;
            this.toad = toad;
            this.expires = expires;
        }

        public boolean burning() {
            return burningUntil > level.getGameTime();
        }

        AABB box() {
            return new AABB(centre.x - radius, centre.y - 1, centre.z - radius, centre.x + radius, centre.y + 2.5, centre.z + radius);
        }
    }

    private static final List<Patch> PATCHES = new ArrayList<>();

    private ToadOil() {}

    public static List<Patch> patches() {
        return PATCHES;
    }

    /** A gob of oil lands at {@code at} (from {@code shooter}, its owner's oil). */
    public static Patch spit(Entity shooter, Vec3 at, UUID owner, boolean toad) {
        if (!(shooter.level() instanceof ServerLevel level)) {
            return null;
        }
        Vec3 ground = groundAt(level, at);
        // The gob flies: a short arc of particles from the mouth to the ground.
        Vec3 from = shooter.position().add(0, shooter.getBbHeight() * 0.6, 0);
        for (int i = 0; i <= 10; i++) {
            double t = i / 10.0;
            Vec3 p = from.lerp(ground, t).add(0, Math.sin(t * Math.PI) * 1.2, 0);
            level.sendParticles(OIL, p.x, p.y, p.z, 2, 0.05, 0.05, 0.05, 0);
        }
        level.playSound(null, BlockPos.containing(from), SoundEvents.SLIME_SQUISH, SoundSource.NEUTRAL, 1f, 0.6f);
        Patch patch = new Patch(level, ground, owner, toad, level.getGameTime() + SLICK_TICKS);
        PATCHES.add(patch);
        return patch;
    }

    /** Oil poured along a line (the oil bullet jutsu): patches every few blocks. */
    public static List<Patch> stream(LivingEntity caster, Vec3 dir, double length, boolean toad) {
        List<Patch> made = new ArrayList<>();
        for (double d = 2; d <= length; d += RADIUS * 1.5) {
            Patch p = spit(caster, caster.position().add(dir.scale(d)), caster.getUUID(), toad);
            if (p != null) {
                made.add(p);
            }
        }
        return made;
    }

    private static Vec3 groundAt(ServerLevel level, Vec3 at) {
        BlockPos pos = BlockPos.containing(at);
        for (int i = 0; i < 6 && level.getBlockState(pos.below()).isAir(); i++) {
            pos = pos.below();
        }
        return new Vec3(at.x, pos.getY(), at.z);
    }

    /** Lights every unlit patch within {@code reach} of {@code at}. {@code by} is whoever brought the fire. Returns how many. */
    public static int ignite(ServerLevel level, Vec3 at, double reach, Entity by) {
        int lit = 0;
        for (Patch p : PATCHES) {
            if (p.level == level && !p.burning() && p.centre.distanceTo(at) <= reach) {
                light(p, by);
                lit++;
            }
        }
        return lit;
    }

    private static void light(Patch p, Entity by) {
        p.burningUntil = p.level.getGameTime() + BURN_TICKS;
        p.expires = Math.max(p.expires, p.burningUntil);
        p.radius = BURN_RADIUS;
        p.combo = p.toad && by != null && by.getUUID().equals(p.owner);
        p.level.playSound(null, BlockPos.containing(p.centre), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.2f, 0.7f);
        p.level.sendParticles(ParticleTypes.FLAME, p.centre.x, p.centre.y + 0.5, p.centre.z, 60, p.radius * 0.5, 0.4, p.radius * 0.5, 0.05);
        if (p.combo && by instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable("message.noirm.toad.flame_bullet").withStyle(ChatFormatting.GOLD), true);
            com.noirm.master.Apprentices.progress(player, "oil_flame", 1f);
        }
    }

    /**
     * A jutsu went off ({@code JutsuCaster}): a fire jutsu lights oil around the caster and where they look; if the
     * caster's toad is out and in the mood, it spits oil on the caster's target first, so the fire finds it (the combo).
     */
    public static void onJutsuCast(LivingEntity caster, ResourceLocation id, JutsuDefinition def) {
        if (!(caster.level() instanceof ServerLevel level) || def == null || def.nature().orElse(null) != Nature.FIRE) {
            return;
        }
        if (caster instanceof Player player) {
            LivingEntity target = Summons.targetOf(player);
            for (Toad toad : level.getEntitiesOfClass(Toad.class, caster.getBoundingBox().inflate(24), t -> t.isOwnedBy(caster))) {
                if (target != null && toad.spitAt(target)) {
                    break;
                }
            }
        }
        Vec3 aim = caster.getEyePosition().add(caster.getViewVector(1f).scale(8));
        int lit = ignite(level, caster.position(), FIRE_REACH, caster) + ignite(level, aim, 6, caster);
        if (lit == 0) {
            // The toad's gob is still in the air: light it as it lands.
            pendingFire.add(new PendingFire(level, caster.getUUID(), level.getGameTime() + 16, caster.position()));
        }
    }

    private record PendingFire(ServerLevel level, UUID by, long until, Vec3 at) {}

    private static final List<PendingFire> pendingFire = new ArrayList<>();

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || PATCHES.isEmpty() && pendingFire.isEmpty()) {
            return;
        }
        pendingFire.removeIf(f -> f.level.getGameTime() > f.until || lightPending(f));
        for (Iterator<Patch> it = PATCHES.iterator(); it.hasNext(); ) {
            Patch p = it.next();
            long now = p.level.getGameTime();
            if (now >= p.expires || !Land.ready(p.level, BlockPos.containing(p.centre))) {
                it.remove();
                continue;
            }
            if (now % 5 == 0) {
                tickPatch(p, now);
            }
        }
    }

    private static boolean lightPending(PendingFire f) {
        Entity by = f.level.getEntity(f.by);
        return ignite(f.level, f.at, FIRE_REACH, by) > 0;
    }

    private static void tickPatch(Patch p, long now) {
        ServerLevel level = p.level;
        List<LivingEntity> inside = level.getEntitiesOfClass(LivingEntity.class, p.box(),
                e -> e.isAlive() && e.position().distanceTo(p.centre) <= p.radius + 0.5);
        if (p.burning()) {
            level.sendParticles(ParticleTypes.FLAME, p.centre.x, p.centre.y + 0.3, p.centre.z, 10, p.radius * 0.45, 0.3, p.radius * 0.45, 0.03);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, p.centre.x, p.centre.y + 1, p.centre.z, 2, p.radius * 0.3, 0.4, p.radius * 0.3, 0.01);
            if (now % 10 == 0) {
                Entity owner = level.getEntity(p.owner);
                float damage = BURN_DAMAGE * (p.combo ? COMBO_BONUS : 1f);
                for (LivingEntity e : inside) {
                    if (e.getUUID().equals(p.owner) || e instanceof Toad t && t.isOwnedBy(owner)) {
                        continue; // the summoner and their toads step clear of their own fire
                    }
                    e.setSecondsOnFire(4);
                    e.hurt(owner instanceof LivingEntity l ? level.damageSources().indirectMagic(l, l) : level.damageSources().inFire(), damage);
                }
            }
            return;
        }
        level.sendParticles(OIL, p.centre.x, p.centre.y + 0.1, p.centre.z, 4, p.radius * 0.45, 0.02, p.radius * 0.45, 0);
        boolean fire = false;
        for (LivingEntity e : inside) {
            if (e.isOnFire()) {
                fire = true;
            }
            if (e.getUUID().equals(p.owner) || e instanceof Toad) {
                continue;
            }
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2, false, false));
            if (e.onGround() && e.getRandom().nextFloat() < 0.25f) {
                Vec3 m = e.getDeltaMovement();
                e.setDeltaMovement(m.x * 1.8 + (e.getRandom().nextDouble() - 0.5) * 0.3, m.y, m.z * 1.8 + (e.getRandom().nextDouble() - 0.5) * 0.3);
                e.hurtMarked = true;
                if (e instanceof Mob mob) {
                    mob.getNavigation().stop();
                }
            }
        }
        BlockPos c = BlockPos.containing(p.centre);
        for (BlockPos b : BlockPos.betweenClosed(c.offset(-2, -1, -2), c.offset(2, 1, 2))) {
            var state = level.getBlockState(b);
            if (state.is(Blocks.FIRE) || state.is(Blocks.LAVA) || state.is(Blocks.CAMPFIRE) && state.getValue(net.minecraft.world.level.block.CampfireBlock.LIT)) {
                fire = true;
                break;
            }
        }
        if (fire) {
            light(p, null);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PATCHES.clear();
        pendingFire.clear();
    }
}
