package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.jutsu.JutsuContext;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.world.Land;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The eye arts of the Mangekyō wave (docs/WAVE_MANGEKYO.md). From canon: <b>Kagutsuchi</b> (Sasuke), <b>telekinesis</b>
 * (Shin Uchiha), <b>Ōhirume</b> (Sarada, Boruto: Two Blue Vortex). Our own: <b>Yatagarasu</b>, <b>Tokoyo</b>,
 * <b>Yasakani</b>. The older ones are in {@link MangekyoAbilities}. Server side; numbers are in each jutsu's JSON and here.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class MangekyoArts {
    /** Kagutsuchi: held this long (share of the full charge) it raises thorns instead of throwing a spear. */
    public static final float THORNS_CHARGE = 0.6f;
    public static final int THORNS_TICKS = 80;
    public static final double THORNS_REACH = 3.4;
    /** The share of a blow that gets past the thorns. */
    public static final float THORNS_TAKEN = 0.55f;
    public static final double SPEAR_SPEED = 1.9, SPEAR_REACH = 28;
    public static final float SPEAR_DAMAGE = 7f;
    /** Calling the flames: from how far they come, how many strike as spears (and how hard each), how many are used up. */
    public static final double CALL_REACH = 32;
    public static final int CALL_MOST = 10, CALL_USES = 40;
    public static final float CALL_SHARE = 0.6f;
    /** Ōhirume: how many spheres one pair of eyes holds, and their size (canon: 5 cm to 2.5 m). */
    public static final int MAX_SPHERES = 4;
    public static final float SPHERE_MIN = 0.5f, SPHERE_MAX = 2.5f;
    /** Riding one: blocks a tick, and chakra a tick. */
    public static final double RIDE_SPEED = 0.85;
    public static final float RIDE_COST = 0.8f;
    public static final int RIDE_TICKS = 160;
    /** Telekinesis: how many it can have marked, and how far it still holds them. */
    public static final int MAX_MARKS = 4;
    public static final double MARK_REACH = 48, LOOSE_REACH = 10;
    public static final double THROW_SPEED = 1.5;
    /** Yatagarasu: how long the crows wait, and how long the one who struck stands stunned. */
    public static final int CROW_STUN = 18;
    /** The world of crows they fall into: how long, how near they must be when you burst by choice, and how far you fly. */
    public static final int CROW_TICKS = 90;
    public static final double CROW_CATCH = 11, SCATTER_REACH = 16;
    /** Tokoyo with nobody in sight: everything this near stands still, for this share of the time. */
    public static final double STILL_REACH = 9;
    public static final float STILL_ALL_SHARE = 0.6f;
    /** Yasakani: the share of what one end suffers that the other suffers too. */
    public static final float CORD_SHARE = 0.5f;

    private static final Vfx.Palette GRAVITY = new Vfx.Palette(0xFFB0C0, 0x90102A, 0x050005, 0xFF3050);
    private static final Vfx.Palette CROW = new Vfx.Palette(0x303038, 0x101014, 0x000000, 0xC01020);
    private static final Vfx.Palette STILL = new Vfx.Palette(0xFFFFFF, 0xC8D0E0, 0x404858, 0xFFFFFF);
    private static final Vfx.Palette CORD = new Vfx.Palette(0xFFE0E0, 0xE02040, 0x300008, 0xFF6070);
    private static final Vfx.Palette GRIP = new Vfx.Palette(0xE8E8F0, 0x8890A8, 0x181820, 0xC01030);

    private static final class Spear {
        final ServerLevel level;
        final LivingEntity owner;
        final Vec3 step;
        final float damage, dps;
        final int burn;
        Vec3 at;
        int life, wait;

        Spear(ServerLevel level, LivingEntity owner, Vec3 at, Vec3 step, int life, float damage, float dps, int burn) {
            this.level = level;
            this.owner = owner;
            this.at = at;
            this.step = step;
            this.life = life;
            this.damage = damage;
            this.dps = dps;
            this.burn = burn;
        }
    }

    private static final class Sphere {
        static int next;
        final int id = ++next;
        final ServerLevel level;
        final LivingEntity owner;
        final float radius, damage;
        Vec3 at;
        int life, age;
        boolean ridden;

        Sphere(ServerLevel level, LivingEntity owner, Vec3 at, float radius, float damage, int life) {
            this.level = level;
            this.owner = owner;
            this.at = at;
            this.radius = radius;
            this.damage = damage;
            this.life = life;
        }
    }

    private record Thrown(Entity body, LivingEntity owner, Vec3 step, long until, float damage, java.util.Set<Integer> struck) {}

    private record Still(long until, Vec3 at, Vec3 speed, boolean weightless) {}

    private record Cord(LivingEntity other, long until) {}

    private static final List<Spear> SPEARS = new ArrayList<>();
    private static final List<Sphere> SPHERES = new ArrayList<>();
    private static final List<Thrown> THROWN = new ArrayList<>();
    private static final Map<LivingEntity, Long> THORNS = BodyMaps.weak();
    private static final Map<LivingEntity, List<Entity>> MARKS = BodyMaps.weak();
    private static final Map<LivingEntity, Long> CROWS = BodyMaps.weak();
    private static final Map<Entity, Still> STILLED = BodyMaps.weak();
    private static final Map<LivingEntity, Cord> CORDS = BodyMaps.weak();
    private static boolean passingOn;

    private MangekyoArts() {}

    private static float power(JutsuContext ctx) {
        return ctx.power() * Mangekyo.powerScale(ctx.caster());
    }

    // ---------------------------------------------------------------- the shapes of black fire (canon: Kagutsuchi, Sasuke's right eye)

    /** Gives black flame a shape. False when there is nothing to shape (nobody's flames burn near for {@link FlameShape#CALL}). */
    static boolean shape(JutsuContext ctx, FlameShape shape) {
        LivingEntity caster = ctx.caster();
        LivingEntity foe = caster instanceof Mob mob ? mob.getTarget() : null;
        switch (shape) {
            case THORNS -> raiseThorns(caster, Math.round(THORNS_TICKS * Mth.clamp(power(ctx), 0.6f, 1.5f)));
            case SPEAR -> {
                Vec3 from = caster.getEyePosition().add(ctx.look().scale(0.8)).add(0, -0.2, 0);
                Vec3 aim = foe != null ? foe.position().add(0, foe.getBbHeight() * 0.5, 0).subtract(from).normalize() : ctx.look();
                spear(ctx, from, aim, 1f, 0);
                MangekyoAbilities.sound(caster, NoirmSounds.EYE_BLACK_FIRE.get(), 1.2f, 1.2f);
            }
            case CALL -> {
                return call(ctx, foe != null ? foe : MangekyoAbilities.lookTarget(caster, SPEAR_REACH, 8));
            }
        }
        return true;
    }

    private static void spear(JutsuContext ctx, Vec3 from, Vec3 aim, float share, int wait) {
        Spear spear = new Spear(ctx.level(), ctx.caster(), from, aim.scale(SPEAR_SPEED), (int) Math.ceil(SPEAR_REACH / SPEAR_SPEED),
                SPEAR_DAMAGE * share * power(ctx), ctx.params().damage() * power(ctx), ctx.params().duration());
        spear.wait = wait;
        SPEARS.add(spear);
    }

    /** Every flame you lit round here rises, turns and strikes where you look, one after the other. They are used up. */
    private static boolean call(JutsuContext ctx, LivingEntity target) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 eye = caster.getEyePosition();
        Vec3 at = target != null ? target.position().add(0, target.getBbHeight() * 0.5, 0) : level.clip(new ClipContext(eye, eye.add(ctx.look().scale(SPEAR_REACH)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster)).getLocation();
        List<net.minecraft.core.BlockPos> near = new ArrayList<>();
        for (long each : FlameLedger.get(level).of(caster.getUUID())) {
            net.minecraft.core.BlockPos pos = net.minecraft.core.BlockPos.of(each);
            if (Land.ready(level, pos) && pos.closerToCenterThan(at, CALL_REACH)) {
                near.add(pos);
            }
        }
        if (near.isEmpty()) {
            return false;
        }
        java.util.Collections.shuffle(near, new java.util.Random(caster.getRandom().nextLong()));
        int spears = Math.min(CALL_MOST, near.size());
        for (int i = 0; i < near.size() && i < CALL_USES; i++) {
            net.minecraft.core.BlockPos pos = near.get(i);
            level.removeBlock(pos, false);
            Vec3 up = Vec3.atBottomCenterOf(pos).add(0, 1.9, 0);
            if (i < spears) {
                Vfx.line(level, Vec3.atBottomCenterOf(pos), up, BlackFire.PALETTE, 0.3f);
                spear(ctx, up, at.subtract(up).normalize(), CALL_SHARE, 8 + i * 2);
            }
        }
        MangekyoAbilities.sound(caster, NoirmSounds.EYE_BLACK_FIRE.get(), 1.5f, 0.7f);
        return true;
    }

    /** Thorns of black flame stand round {@code entity} for {@code ticks} (public for tests). */
    public static void raiseThorns(LivingEntity entity, int ticks) {
        THORNS.put(entity, entity.level().getGameTime() + ticks);
        NoirmNetwork.sendToTrackingAndSelf(entity, new EyeArtPackets.Body(EyeArtPackets.Hold.THORNS, entity.getId(), 0, ticks));
        MangekyoAbilities.sound(entity, NoirmSounds.EYE_BLACK_FIRE.get(), 1.3f, 0.85f);
        if (entity.level() instanceof ServerLevel level) {
            Vfx.shockwave(level, entity.position(), BlackFire.PALETTE, (float) THORNS_REACH);
        }
    }

    public static boolean hasThorns(LivingEntity entity) {
        Long until = THORNS.get(entity);
        return until != null && until >= entity.level().getGameTime();
    }

    private static void tickThorns(LivingEntity entity) {
        if (!hasThorns(entity)) {
            THORNS.remove(entity);
            return;
        }
        if (entity.tickCount % 8 == 0) {
            for (LivingEntity near : entity.level().getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(THORNS_REACH, 1, THORNS_REACH),
                    e -> e.isAlive() && JutsuEffects.isTarget(entity, e) && e.distanceTo(entity) < THORNS_REACH)) {
                pricked(entity, near);
            }
        }
    }

    private static void pricked(LivingEntity entity, LivingEntity near) {
        BlackFire.ignite(near, entity, 2.5f * Mangekyo.powerScale(entity), 80);
        Vec3 away = near.position().subtract(entity.position());
        near.knockback(0.7, -away.x, -away.z);
        near.hurtMarked = true;
    }

    private static boolean tickSpear(Spear spear) {
        if (spear.wait > 0) { // risen, and turning towards where it will strike
            if (--spear.wait % 3 == 0) {
                Vfx.line(spear.level, spear.at, spear.at.add(spear.step.scale(0.8)), BlackFire.PALETTE, 0.18f);
            }
            return false;
        }
        Vec3 to = spear.at.add(spear.step);
        BlockHitResult block = spear.level.clip(new ClipContext(spear.at, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, spear.owner));
        Vec3 end = block.getType() == HitResult.Type.MISS ? to : block.getLocation();
        Vfx.line(spear.level, spear.at, end, BlackFire.PALETTE, 0.24f);
        Vfx.burst(spear.level, Vfx.smoke(0x050008, 0.7f, 22), end, 3, 0.15, 0.02);
        for (LivingEntity hit : spear.level.getEntitiesOfClass(LivingEntity.class, new AABB(spear.at, end).inflate(0.9),
                e -> e.isAlive() && JutsuEffects.isTarget(spear.owner, e))) {
            if (hit.getBoundingBox().inflate(0.45).clip(spear.at, end).isPresent() || hit.getBoundingBox().inflate(0.45).contains(spear.at)) {
                JutsuEffects.hit(spear.owner, hit, spear.damage, 0.6f, 25, 0, spear.step);
                BlackFire.ignite(hit, spear.owner, spear.dps, spear.burn);
                Vfx.explosion(spear.level, hit.position().add(0, hit.getBbHeight() * 0.5, 0), BlackFire.PALETTE, 1.4f);
                return true;
            }
        }
        if (block.getType() != HitResult.Type.MISS) {
            BlackFire.light(spear.level, end.subtract(spear.step.normalize().scale(0.3)), 1.4f, spear.owner);
            Vfx.explosion(spear.level, end, BlackFire.PALETTE, 1.4f);
            return true;
        }
        spear.at = to;
        return --spear.life <= 0;
    }

    // ---------------------------------------------------------------- Ōhirume (canon: Sarada, Two Blue Vortex)

    /** A black sphere where you look: its weight drags everything in and crushes it. Hold: bigger. Crouching: it carries you. */
    public static void ohirume(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        JutsuDefinition.Params p = ctx.params();
        if (caster instanceof Player && EyeWheel.second(caster)) {
            Sphere ridden = ridden(caster);
            if (ridden != null) {
                ridden.life = 0;
                return;
            }
            Sphere sphere = new Sphere(ctx.level(), caster, caster.position().add(0, -0.4, 0), 0.6f, 0, RIDE_TICKS);
            sphere.ridden = true;
            add(sphere);
            caster.setDeltaMovement(caster.getDeltaMovement().add(0, 0.6, 0));
            caster.hurtMarked = true;
        } else {
            LivingEntity target = MangekyoAbilities.lookTarget(caster, p.range(), 6);
            Vec3 eye = caster.getEyePosition();
            Vec3 at = target != null ? target.position().add(0, target.getBbHeight() * 0.5, 0)
                    : ctx.level().clip(new ClipContext(eye, eye.add(ctx.look().scale(p.range())), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                    caster)).getLocation().add(0, 1, 0);
            float radius = Mth.lerp(Mth.clamp(ctx.charge(), 0f, 1f), SPHERE_MIN, SPHERE_MAX);
            openSphere(ctx.level(), caster, at, radius, p.damage() * power(ctx), p.duration());
        }
        MangekyoAbilities.glint(caster);
        Mangekyo.addStrain(caster, MangekyoAbility.OHIRUME.strain());
    }

    /** Opens a sphere {@code radius} blocks wide at {@code at} (public for tests). */
    public static void openSphere(ServerLevel level, LivingEntity owner, Vec3 at, float radius, float damage, int ticks) {
        List<Sphere> own = SPHERES.stream().filter(s -> s.owner == owner && s.life > 0).toList();
        if (own.size() >= MAX_SPHERES) {
            own.get(0).life = 0;
        }
        add(new Sphere(level, owner, at, radius, damage, ticks));
        Vfx.flash(level, at, GRAVITY, radius * 1.6f);
        Vfx.gather(level, at, GRAVITY, radius * 4, 30);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.WARDEN_SONIC_CHARGE, net.minecraft.sounds.SoundSource.PLAYERS, 1.4f, 0.5f);
    }

    private static void add(Sphere sphere) {
        SPHERES.add(sphere);
        show(sphere);
    }

    public static int spheres(LivingEntity owner) {
        return (int) SPHERES.stream().filter(s -> s.owner == owner && s.life > 0).count();
    }

    private static Sphere ridden(LivingEntity rider) {
        return SPHERES.stream().filter(s -> s.ridden && s.owner == rider && s.life > 0).findFirst().orElse(null);
    }

    public static boolean isRiding(LivingEntity entity) {
        return ridden(entity) != null;
    }

    private static void show(Sphere sphere) {
        NoirmNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(sphere.at.x, sphere.at.y, sphere.at.z, 96,
                sphere.level.dimension())), new EyeArtPackets.Orb(sphere.id, sphere.at, sphere.radius, Math.max(0, sphere.life)));
    }

    /** Returns true when the sphere is gone. */
    private static boolean tickSphere(Sphere sphere) {
        sphere.age++;
        if (!sphere.owner.isAlive() || sphere.owner.level() != sphere.level || sphere.life-- <= 0) {
            sphere.life = 0;
            show(sphere);
            if (!sphere.ridden) {
                Vfx.explosion(sphere.level, sphere.at, GRAVITY, sphere.radius * 1.6f);
                for (LivingEntity hit : near(sphere, sphere.radius + 1.6)) {
                    JutsuEffects.hit(sphere.owner, hit, sphere.damage, 0.4f, 20, 0, hit.position().subtract(sphere.at));
                }
            }
            return true;
        }
        if (sphere.ridden) {
            ride(sphere);
            return false;
        }
        double reach = 3.5 + sphere.radius * 3.2;
        AABB box = new AABB(sphere.at, sphere.at).inflate(reach);
        for (Entity pulled : sphere.level.getEntities(sphere.owner, box, e -> !e.isSpectator() && !(e instanceof LivingEntity l && !JutsuEffects.isTarget(sphere.owner, l)))) {
            Vec3 to = sphere.at.subtract(pulled.position().add(0, pulled.getBbHeight() * 0.5, 0));
            double distance = to.length();
            if (distance > reach || distance < 0.05) {
                continue;
            }
            if (pulled instanceof Projectile && distance < sphere.radius + 0.6) {
                pulled.discard(); // nothing that flies in comes out
                continue;
            }
            double weight = pulled instanceof LivingEntity l && l.getBbWidth() > 2 ? 0.25 : 1;
            double pull = 0.2 * weight * (1.15 - distance / reach) * (sphere.radius + 0.6);
            pulled.setDeltaMovement(pulled.getDeltaMovement().scale(0.8).add(to.scale(pull / distance)));
            pulled.hurtMarked = true;
            pulled.fallDistance = 0;
        }
        if (sphere.age % 10 == 0) {
            for (LivingEntity hit : near(sphere, sphere.radius + 0.7)) {
                JutsuEffects.hit(sphere.owner, hit, sphere.damage * 0.5f, 0, 8, 0, Vec3.ZERO);
                hit.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 15, 3, false, false));
            }
            Vfx.gather(sphere.level, sphere.at, GRAVITY, (float) reach * 0.6f, 6);
        }
        return false;
    }

    private static List<LivingEntity> near(Sphere sphere, double reach) {
        return sphere.level.getEntitiesOfClass(LivingEntity.class, new AABB(sphere.at, sphere.at).inflate(reach),
                e -> e.isAlive() && JutsuEffects.isTarget(sphere.owner, e) && e.getBoundingBox().distanceToSqr(sphere.at) < reach * reach);
    }

    private static void ride(Sphere sphere) {
        LivingEntity rider = sphere.owner;
        if (sphere.age > 12 && rider.onGround() || rider instanceof Player player && !player.getAbilities().instabuild
                && !ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(RIDE_COST)).orElse(false)) {
            sphere.life = 0;
            return;
        }
        Vec3 want = rider.getViewVector(1f).scale(RIDE_SPEED);
        rider.setDeltaMovement(rider.getDeltaMovement().scale(0.7).add(want.scale(0.3)).add(0, 0.05, 0));
        rider.hurtMarked = true;
        rider.fallDistance = 0;
        sphere.at = rider.position().add(rider.getDeltaMovement()).add(0, -0.5, 0);
        if (sphere.age % 2 == 0) {
            show(sphere);
        }
    }

    // ---------------------------------------------------------------- telekinesis (canon: Shin Uchiha)

    /**
     * Look at a body: it is marked. Look elsewhere: every marked body, and loose blades near you, fly to where you look and
     * break on whatever is there. Crouching lets go of all marks.
     */
    public static void telekinesis(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        JutsuDefinition.Params p = ctx.params();
        List<Entity> marks = MARKS.computeIfAbsent(caster, k -> new ArrayList<>());
        marks.removeIf(e -> !e.isAlive() || e.level() != caster.level() || e.distanceTo(caster) > MARK_REACH);
        if (caster instanceof Player && EyeWheel.second(caster)) {
            marks.forEach(e -> mark(e, 0));
            marks.clear();
            MangekyoAbilities.message(caster, Component.translatable("message.noirm.mangekyo.marks_gone"));
            return;
        }
        LivingEntity target = MangekyoAbilities.lookTarget(caster, p.range(), 6);
        if (target != null && !marks.contains(target)) {
            if (marks.size() >= MAX_MARKS) {
                mark(marks.remove(0), 0);
            }
            marks.add(target);
            mark(target, 20 * 60);
            MangekyoAbilities.sound(target, SoundEvents.CHAIN_PLACE, 1f, 0.6f);
            MangekyoAbilities.message(caster, Component.translatable("message.noirm.mangekyo.marked", target.getDisplayName(), marks.size(), MAX_MARKS));
            if (caster instanceof Player) {
                return;
            }
        }
        Vec3 eye = caster.getEyePosition();
        Vec3 to = ctx.level().clip(new ClipContext(eye, eye.add(ctx.look().scale(p.range())), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                caster)).getLocation();
        List<Entity> flying = new ArrayList<>(marks);
        flying.addAll(ctx.level().getEntitiesOfClass(ItemEntity.class, caster.getBoundingBox().inflate(LOOSE_REACH), MangekyoArts::isBlade));
        if (flying.isEmpty()) {
            MangekyoAbilities.message(caster, Component.translatable("message.noirm.mangekyo.nothing_marked"));
            return;
        }
        for (Entity body : flying) {
            hurl(body, caster, to, p.damage() * power(ctx));
        }
        MangekyoAbilities.sound(caster, NoirmSounds.EYE_GRAVITY.get(), 1.4f, 1f);
        MangekyoAbilities.glint(caster);
        Mangekyo.addStrain(caster, MangekyoAbility.TELEKINESIS.strain() * Math.min(3, flying.size()));
    }

    private static void mark(Entity body, int ticks) {
        NoirmNetwork.sendToTrackingAndSelf(body, new EyeArtPackets.Body(EyeArtPackets.Hold.MARK, body.getId(), 0, ticks));
    }

    private static boolean isBlade(ItemEntity item) {
        return item.getItem().getItem() instanceof SwordItem || item.getItem().getItem() instanceof TieredItem
                || net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(item.getItem().getItem()).getPath().matches(".*(kunai|shuriken|blade|sword).*");
    }

    public static int marks(LivingEntity caster) {
        List<Entity> marks = MARKS.get(caster);
        return marks == null ? 0 : marks.size();
    }

    /** {@code body} flies to {@code to} and breaks there (public for tests). */
    public static void hurl(Entity body, LivingEntity owner, Vec3 to, float damage) {
        Vec3 way = to.subtract(body.position().add(0, body.getBbHeight() * 0.5, 0));
        double distance = Math.max(1, way.length());
        double speed = THROW_SPEED * (body.getBbWidth() > 2 ? 0.5 : 1);
        THROWN.add(new Thrown(body, owner, way.scale(speed / distance), body.level().getGameTime() + (long) Math.min(30, distance / speed + 4), damage,
                new java.util.HashSet<>()));
        if (body.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.ring(0x8890A8, body.getBbWidth() + 0.8f, 10), body.position().add(0, body.getBbHeight() * 0.5, 0), 1, 0, 0);
        }
    }

    private static boolean tickThrown(Thrown thrown) {
        Entity body = thrown.body();
        if (!body.isAlive() || !(body.level() instanceof ServerLevel level) || level.getGameTime() > thrown.until()) {
            return true;
        }
        body.setDeltaMovement(thrown.step());
        body.hurtMarked = true;
        body.fallDistance = 0;
        Vfx.streak(level, body.position().add(0, body.getBbHeight() * 0.5, 0), body.position().add(thrown.step()), GRIP);
        boolean struck = false;
        for (LivingEntity hit : level.getEntitiesOfClass(LivingEntity.class, body.getBoundingBox().inflate(0.4),
                e -> e != body && e.isAlive() && JutsuEffects.isTarget(thrown.owner(), e))) {
            if (thrown.struck().add(hit.getId())) {
                JutsuEffects.hit(thrown.owner(), hit, thrown.damage(), 0.6f, 25, 0, thrown.step());
                struck = true;
            }
        }
        boolean wall = level.getGameTime() < thrown.until() - 1 && (body.horizontalCollision || body.verticalCollision && thrown.step().y < -0.3)
                && body.tickCount > 2;
        if ((struck || wall) && body instanceof LivingEntity living) {
            JutsuEffects.hit(thrown.owner(), living, thrown.damage(), 0, 30, 0, Vec3.ZERO);
            Vfx.hit(level, living.position().add(0, living.getBbHeight() * 0.5, 0), GRIP, true);
            return true;
        }
        return wall;
    }

    // ---------------------------------------------------------------- Yatagarasu (ours)

    /**
     * A genjutsu worn like a cloak: crows circle you, and the next blow that would land finds only them. Whoever struck
     * falls into the crows' own world, while you come together behind them. On the wheel's rim: burst now, take everyone
     * who is looking at you along, and come together where you look.
     */
    public static void yatagarasu(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        if (EyeWheel.use(caster).equals("scatter")) {
            scatter(ctx);
        } else {
            becomeCrows(caster, Math.round(ctx.params().duration() * Mth.clamp(power(ctx), 0.6f, 1.5f)));
        }
        Mangekyo.addStrain(caster, MangekyoAbility.YATAGARASU.strain());
        MangekyoAbilities.glint(caster);
        MangekyoAbilities.sound(caster, NoirmSounds.GENJUTSU_CROWS.get(), 0.6f, 0.9f);
    }

    public static void becomeCrows(LivingEntity entity, int ticks) {
        CROWS.put(entity, entity.level().getGameTime() + ticks);
        NoirmNetwork.sendToTrackingAndSelf(entity, new EyeArtPackets.Body(EyeArtPackets.Hold.CROWS, entity.getId(), 0, ticks));
        if (entity.level() instanceof ServerLevel level) {
            Vfx.radial(level, Vfx.smoke(0x101010, 0.35f, 24), entity.getEyePosition(), 10, 0.08);
        }
    }

    private static void scatter(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        Vec3 from = caster.position(), eye = caster.getEyePosition();
        Vec3 to = ctx.level().clip(new ClipContext(eye, eye.add(ctx.look().scale(SCATTER_REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster))
                .getLocation().subtract(ctx.look().scale(0.6));
        for (LivingEntity near : ctx.level().getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(CROW_CATCH),
                e -> e.isAlive() && JutsuEffects.isTarget(caster, e) && (e instanceof Player || e instanceof Mob mob && mob.getTarget() == caster)
                        && MangekyoAbilities.facing(e, caster) && caster.hasLineOfSight(e))) {
            catchInCrows(caster, near);
        }
        for (double down = 0; down <= 4; down += 0.5) { // where you look, or under it where a body fits
            Vec3 at = to.add(0, -caster.getEyeHeight() * 0.5 + 1 - down, 0);
            if (caster.level().noCollision(caster, caster.getDimensions(caster.getPose()).makeBoundingBox(at))) {
                caster.teleportTo(at.x, at.y, at.z);
                caster.fallDistance = 0;
                break;
            }
        }
        NoirmNetwork.sendToTrackingAndSelf(caster, new EyeArtPackets.Crows(from.add(0, 1, 0), caster.position().add(0, 1, 0), 60));
    }

    /** {@code victim} sees nothing but crows for a while; it can still be found out ({@link com.noirm.genjutsu.GenjutsuMinds}). */
    private static void catchInCrows(LivingEntity caster, LivingEntity victim) {
        if (com.noirm.gifts.GiftRules.blindTo(victim)) {
            CombatSystem.stun(victim, CROW_STUN);
            return;
        }
        com.noirm.genjutsu.GenjutsuMinds.enterScene(caster, victim, com.noirm.genjutsu.GenjutsuLook.CROWS.scene(), CROW_TICKS, caster.position());
        CombatSystem.stun(victim, victim instanceof Mob ? CROW_STUN * 2 : CROW_STUN);
    }

    public static boolean isCrows(LivingEntity entity) {
        Long until = CROWS.get(entity);
        return until != null && until >= entity.level().getGameTime();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void attacked(LivingAttackEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || CROWS.isEmpty() || !isCrows(entity) || event.getSource().getEntity() == null
                || event.getSource().getEntity() == entity || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        event.setCanceled(true);
        CROWS.remove(entity);
        Vec3 from = entity.position();
        if (event.getSource().getEntity() instanceof LivingEntity striker && striker.distanceTo(entity) < 40) {
            Vec3 back = new Vec3(striker.getViewVector(1f).x, 0, striker.getViewVector(1f).z);
            back = back.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : back.normalize();
            Vec3 to = striker.position().subtract(back.scale(1.6 + striker.getBbWidth() * 0.5));
            if (entity.level().noCollision(entity, entity.getDimensions(entity.getPose()).makeBoundingBox(to))) {
                entity.teleportTo(to.x, to.y, to.z);
            }
            Vec3 look = striker.getEyePosition().subtract(entity.getEyePosition());
            float yaw = (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90f;
            if (entity instanceof net.minecraft.server.level.ServerPlayer player) {
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), yaw, 0f);
            } else {
                entity.setYRot(yaw);
                entity.setYHeadRot(yaw);
            }
            catchInCrows(entity, striker);
        }
        NoirmNetwork.sendToTrackingAndSelf(entity, new EyeArtPackets.Body(EyeArtPackets.Hold.CROWS, entity.getId(), 0, 0));
        NoirmNetwork.sendToTrackingAndSelf(entity, new EyeArtPackets.Crows(from.add(0, 1, 0), entity.position().add(0, 1, 0), 60));
        MangekyoAbilities.sound(entity, NoirmSounds.GENJUTSU_CROWS.get(), 1.2f, 1f);
        if (entity.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.smoke(0x101014, 0.8f, 26), from.add(0, 1, 0), 14, 0.4, 0.05);
            Vfx.flash(level, entity.position().add(0, 1, 0), CROW, 1f);
        }
    }

    // ---------------------------------------------------------------- Tokoyo (ours)

    /** One moment, held still: whoever you look at, or, with nobody there, everything round you that isn't yours. */
    public static void tokoyo(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        JutsuDefinition.Params p = ctx.params();
        LivingEntity target = EyeWheel.second(caster) ? null : MangekyoAbilities.lookTarget(caster, p.range(), 7);
        int ticks = Math.round(p.duration() * Mth.clamp(power(ctx), 0.5f, 1.5f));
        if (target != null) {
            hold(target, Mangekyo.isActive(target) ? ticks / 2 : ticks);
            Vfx.line(ctx.level(), caster.getEyePosition(), target.getEyePosition(), STILL, 0.05f);
        } else {
            for (Entity near : ctx.level().getEntities(caster, caster.getBoundingBox().inflate(STILL_REACH), e ->
                    e instanceof Projectile projectile ? projectile.getOwner() != caster : e instanceof LivingEntity && e.isAlive() && JutsuEffects.isTarget(caster, e))) {
                hold(near, Math.round(ticks * STILL_ALL_SHARE));
            }
            Vfx.shockwave(ctx.level(), caster.position(), STILL, (float) STILL_REACH);
        }
        MangekyoAbilities.sound(caster, NoirmSounds.EYE_CLOCK.get(), 1.3f, 1f);
        MangekyoAbilities.glint(caster);
        Mangekyo.addStrain(caster, MangekyoAbility.TOKOYO.strain());
    }

    /** {@code body} stands still in time for {@code ticks} (public for tests). */
    public static void hold(Entity body, int ticks) {
        Still old = STILLED.get(body);
        Vec3 speed = old == null ? body.getDeltaMovement() : old.speed();
        STILLED.put(body, new Still(body.level().getGameTime() + ticks, body.position(), speed, old == null ? body.isNoGravity() : old.weightless()));
        if (body instanceof LivingEntity living) {
            CombatSystem.stun(living, ticks);
        } else {
            body.setNoGravity(true);
        }
        NoirmNetwork.sendToTrackingAndSelf(body, new EyeArtPackets.Body(EyeArtPackets.Hold.STILL, body.getId(), 0, ticks));
        if (body.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.ring(0xFFFFFF, body.getBbWidth() + 0.8f, 18), body.position().add(0, body.getBbHeight() * 0.5, 0), 1, 0, 0);
        }
    }

    public static boolean isHeld(Entity body) {
        Still still = STILLED.get(body);
        return still != null && still.until() >= body.level().getGameTime();
    }

    /** Everything but a player simply doesn't tick while it is held: no step, no swing, no healing. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void stillTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || STILLED.isEmpty()) {
            return;
        }
        Still still = STILLED.get(entity);
        if (still == null) {
            return;
        }
        if (!isHeld(entity) || !entity.isAlive()) {
            STILLED.remove(entity);
            return;
        }
        entity.setDeltaMovement(Vec3.ZERO);
        if (entity instanceof Player) {
            entity.teleportTo(still.at().x, still.at().y, still.at().z);
        } else {
            entity.setPos(still.at());
            entity.invulnerableTime = 0;
            event.setCanceled(true);
        }
    }

    private static void tickStillProjectiles() {
        for (Map.Entry<Entity, Still> entry : STILLED.entrySet()) {
            Entity body = entry.getKey();
            Still still = entry.getValue();
            if (body instanceof LivingEntity) {
                continue;
            }
            if (isHeld(body)) {
                body.setDeltaMovement(Vec3.ZERO);
                body.setPos(still.at());
            } else {
                STILLED.remove(body);
                body.setNoGravity(still.weightless());
                body.setDeltaMovement(still.speed());
            }
            body.hurtMarked = true;
        }
    }

    // ---------------------------------------------------------------- Yasakani (ours)

    /** A cord between you and the one you look at: half of what one of you suffers, the other suffers too. */
    public static void yasakani(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        LivingEntity target = MangekyoAbilities.lookTarget(caster, ctx.params().range(), 7);
        if (target == null) {
            MangekyoAbilities.message(caster, Component.translatable("message.noirm.genjutsu.no_target"));
            return;
        }
        tie(caster, target, Math.round(ctx.params().duration() * Mth.clamp(power(ctx), 0.6f, 1.5f)));
        MangekyoAbilities.glint(caster);
        MangekyoAbilities.sound(target, NoirmSounds.EYE_CORD.get(), 1.2f, 1f);
        Mangekyo.addStrain(caster, MangekyoAbility.YASAKANI.strain());
    }

    public static void tie(LivingEntity caster, LivingEntity target, int ticks) {
        CORDS.put(caster, new Cord(target, caster.level().getGameTime() + ticks));
        NoirmNetwork.sendToTrackingAndSelf(caster, new EyeArtPackets.Body(EyeArtPackets.Hold.CORD, caster.getId(), target.getId(), ticks));
        if (caster.level() instanceof ServerLevel level) {
            Vfx.line(level, caster.position().add(0, 1.1, 0), target.position().add(0, target.getBbHeight() * 0.6, 0), CORD, 0.08f);
        }
    }

    /** Who {@code caster} is tied to, or null. */
    public static LivingEntity tied(LivingEntity caster) {
        Cord cord = CORDS.get(caster);
        return cord != null && cord.until() >= caster.level().getGameTime() && cord.other().isAlive() && cord.other().level() == caster.level()
                ? cord.other() : null;
    }

    @SubscribeEvent
    public static void suffered(LivingDamageEvent event) {
        LivingEntity caster = event.getEntity();
        if (caster.level().isClientSide() || passingOn || CORDS.isEmpty() || event.getAmount() <= 0) {
            return;
        }
        LivingEntity other = tied(caster);
        if (other == null) {
            return;
        }
        float share = Math.min(event.getAmount(), caster.getHealth()) * CORD_SHARE;
        passingOn = true;
        try {
            other.invulnerableTime = 0;
            other.hurt(caster.damageSources().indirectMagic(caster, caster), share);
            if (caster.level() instanceof ServerLevel level) {
                Vfx.streak(level, caster.position().add(0, 1.1, 0), other.position().add(0, other.getBbHeight() * 0.6, 0), CORD);
            }
        } finally {
            passingOn = false;
        }
    }

    // ---------------------------------------------------------------- ticking

    /** Thorns blunt a blow, and burn whoever comes that near to deal it. */
    @SubscribeEvent
    public static void hurt(LivingHurtEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || THORNS.isEmpty() || !hasThorns(entity) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        event.setAmount(event.getAmount() * THORNS_TAKEN);
        if (event.getSource().getDirectEntity() instanceof LivingEntity striker && JutsuEffects.isTarget(entity, striker) && striker.distanceTo(entity) < 6) {
            pricked(entity, striker);
        }
    }

    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (!entity.level().isClientSide() && !THORNS.isEmpty() && THORNS.containsKey(entity)) {
            tickThorns(entity);
        }
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        SPEARS.removeIf(MangekyoArts::tickSpear);
        SPHERES.removeIf(MangekyoArts::tickSphere);
        THROWN.removeIf(MangekyoArts::tickThrown);
        if (!STILLED.isEmpty()) {
            tickStillProjectiles();
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        SPEARS.clear();
        SPHERES.clear();
        THROWN.clear();
    }

    /** Clears what lingers on {@code entity} (tests). */
    public static void reset(LivingEntity entity) {
        THORNS.remove(entity);
        CROWS.remove(entity);
        STILLED.remove(entity);
        CORDS.remove(entity);
        MARKS.remove(entity);
        SPHERES.removeIf(s -> s.owner == entity);
        SPEARS.removeIf(s -> s.owner == entity);
        THROWN.removeIf(t -> t.owner() == entity || t.body() == entity);
    }
}
