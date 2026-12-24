package com.noirm.rinnegan;

import com.noirm.combat.CombatSystem;
import com.noirm.entity.SparringNinja;
import com.noirm.regent.FallingStar;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.world.Destruction;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;
import java.util.UUID;

/**
 * A star called down by two ringed eyes (docs/WAVE_RINNEGAN.md, "The falling stars"): a stone as big as a hill with rings cut into
 * the side that looks at the ground. First there is only its light, a second sun; it is silent all the way, and it is silent when it
 * lands; the sound comes after it, later the farther away you stand. It can be broken in the air, by the biggest things there are.
 */
public class RinneStar extends Entity {
    /** Ticks from the raised hand to the ground, and between one star and the next. */
    public static final int FALLS = 150, NEXT = 64;
    /** How far the sound of it runs in a tick (blocks), and how far away it is heard at all. */
    public static final float SOUND = 5f, HEARD = 520f;
    public static final float HEALTH = 260f;
    /** How big the stone is for the hole it makes. */
    public static final float WIDE = 0.58f;

    private static final EntityDataAccessor<Vector3f> FROM = SynchedEntityData.defineId(RinneStar.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> TO = SynchedEntityData.defineId(RinneStar.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(RinneStar.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> LANDS = SynchedEntityData.defineId(RinneStar.class, EntityDataSerializers.INT);
    /** The game time it was called at (as an int: enough to count from). */
    private static final EntityDataAccessor<Integer> BORN = SynchedEntityData.defineId(RinneStar.class, EntityDataSerializers.INT);

    private float health = HEALTH, power = 1f;
    private UUID owner;

    public RinneStar(EntityType<? extends RinneStar> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        noCulling = true;
    }

    /** How wide a hole a star leaves (its radius): it grows with practice, and the second and third are each a little bigger. */
    public static float crater(float grown, int nth) {
        return (25f + 20f * grown) * (1f + 0.12f * nth);
    }

    /** How many come. */
    public static int count(float grown) {
        return grown < 0.30f ? 1 : grown < 0.62f ? 2 : 3;
    }

    /** All of them, on {@code at}. */
    public static void call(LivingEntity owner, Vec3 at, float power, float grown) {
        if (!(owner.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 way = at.subtract(owner.position()).multiply(1, 0, 1);
        way = way.lengthSqr() < 1 ? owner.getLookAngle().multiply(1, 0, 1) : way;
        way = way.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : way.normalize();
        for (int i = 0; i < count(grown); i++) {
            RinneStar star = RinneThings.STAR.get().create(level);
            if (star == null) {
                return;
            }
            float ground = crater(grown, i);
            // each comes from beyond the place, a little to another side, and from higher the more the eyes have grown
            Vec3 from = at.add(way.yRot((i == 0 ? 0f : i == 1 ? 0.75f : -0.75f)).scale(64 + 14 * i)).add(0, 200 + 110 * grown + 24 * i, 0);
            star.entityData.set(FROM, from.toVector3f());
            star.entityData.set(TO, at.toVector3f());
            star.entityData.set(RADIUS, ground * WIDE);
            star.entityData.set(LANDS, FALLS + NEXT * i);
            star.entityData.set(BORN, (int) (level.getGameTime() & 0x3FFFFFFF));
            star.owner = owner.getUUID();
            star.power = power;
            star.health = HEALTH * (0.8f + 0.7f * grown);
            star.follow(0f);
            level.addFreshEntity(star);
            Rinnegan.near(level, at, HEARD, new RinnePackets.StarComes(from, at, ground * WIDE, FALLS + NEXT * i, star.entityData.get(BORN)));
            star.falls(level);
        }
    }

    /** One that falls beyond the land this client is told about: only to be looked at. */
    public static RinneStar afar(Level level, Vec3 from, Vec3 to, float radius, int lands, int born) {
        RinneStar star = new RinneStar(RinneThings.STAR.get(), level);
        star.entityData.set(FROM, from.toVector3f());
        star.entityData.set(TO, to.toVector3f());
        star.entityData.set(RADIUS, radius);
        star.entityData.set(LANDS, lands);
        star.entityData.set(BORN, born);
        star.follow(0f);
        return star;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(FROM, new Vector3f());
        entityData.define(TO, new Vector3f());
        entityData.define(RADIUS, 8f);
        entityData.define(LANDS, FALLS);
        entityData.define(BORN, 0);
    }

    public float radius() {
        return entityData.get(RADIUS);
    }

    public Vec3 to() {
        return new Vec3(entityData.get(TO));
    }

    public Vec3 from() {
        return new Vec3(entityData.get(FROM));
    }

    public Vec3 heading() {
        return to().subtract(from()).normalize();
    }

    /** Ticks since the hand went up. */
    public float age(float partial) {
        return Math.max(0f, (int) (level().getGameTime() & 0x3FFFFFFF) - entityData.get(BORN) + partial);
    }

    /** Ticks until it lands. */
    public float left(float partial) {
        return entityData.get(LANDS) - age(partial);
    }

    /** Is there anything of it to see yet? (The second comes out of the dust of the first.) */
    public float shows(float partial) {
        return Mth.clamp((FALLS - left(partial)) / 26f, 0f, 1f);
    }

    /** 0 far up there, 1 on the ground. */
    public float fallen(float partial) {
        return Mth.clamp(1f - left(partial) / FALLS, 0f, 1f);
    }

    /** The middle of it: for a long while it only seems to hang there. */
    public Vec3 middle(float partial) {
        float t = fallen(partial);
        return new Vec3(entityData.get(FROM)).lerp(to(), 0.12f * t + 0.88f * t * t * t);
    }

    private void follow(float partial) {
        Vec3 at = middle(partial);
        if (!level().isClientSide() && fallen(partial) < 0.8f) { // it starts beyond the land that is sent to anybody: so they'd not be told of it
            at = new Vec3(to().x, at.y, to().z);
        }
        setPos(at.x, at.y - radius(), at.z);
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return EntityDimensions.scalable(radius() * 2, radius() * 2);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        if (RADIUS.equals(key)) {
            refreshDimensions();
        }
        super.onSyncedDataUpdated(key);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            follow(0f);
        }
    }

    /** One tick of its way. (Not in {@link #tick}: it often comes down where the land is seen but nothing in it moves by itself.) */
    private void falls(ServerLevel level) {
        if (isRemoved()) {
            return;
        }
        follow(0f);
        int left = Math.round(left(0f));
        LittleMoon moon = left > 0 && fallen(0f) > 0.1f ? LittleMoon.met(level, middle(0f), radius()) : null;
        if (moon != null) {
            LivingEntity by = owner != null && level.getEntity(owner) instanceof LivingEntity l ? l : null;
            discard();
            moon.shattered(level, by, heading(), radius());
            return;
        }
        Vec3 at = to();
        float ground = radius() / WIDE;
        if (left <= FALLS && left % 24 == 0 && left > 10) { // rings close in on the place, faster and faster
            float t = left / (float) FALLS;
            Rinnegan.ripple(level, at.add(0, 0.3, 0), ground * (0.5f + 1.3f * t), ground * 0.12f, 22, 0.35f + 0.4f * (1 - t), 1.2f, 0xFFE9C0, RinnePackets.Ripple.FLAT);
        }
        if (left == FALLS - 60 || left == FALLS / 3) {
            level.players().stream().filter(p -> p.position().distanceTo(at) < 260).forEach(p ->
                    p.playNotifySound(NoirmSounds.RINNE_STAR_TONE.get(), net.minecraft.sounds.SoundSource.PLAYERS, left == FALLS / 3 ? 1f : 0.5f, left == FALLS / 3 ? 1f : 0.8f));
        }
        if (left > 0 && left <= FALLS - 26 && left % 10 == 0) {
            looksUp(level, at, ground);
        }
        if (left <= 0) {
            lands(level, at, ground);
            discard();
            return;
        }
        RinneClock.later(level, 1, () -> falls(level));
    }

    /** Whoever can run from it runs; the others stand and look. In a village somebody rings the bells, and nobody stays where its light falls. */
    private void looksUp(ServerLevel level, Vec3 at, float ground) {
        Vec3 star = middle(0f);
        AlarmBells.ring(level, at, 110, 16);
        RinneDread.under(level, owner != null && level.getEntity(owner) instanceof LivingEntity l ? l : null, at, 24 + ground * 3, 90, () -> middle(0f)); // (wider than it is: nobody waits to see where it ends)
        for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(at, at).inflate(ground * 2.4, 40, ground * 2.4), m -> m.isAlive() && !m.getUUID().equals(owner) && RinneDread.from(m) == null && !RinneDread.knows(m))) {
            boolean near = mob.position().distanceTo(at) < ground * 1.5, stares = Math.floorMod(mob.getUUID().hashCode(), 3) == 0;
            if (near && !stares && !(mob instanceof SparringNinja ninja && RinneSix.is(ninja))) {
                Vec3 away = mob.position().subtract(at).multiply(1, 0, 1);
                away = away.lengthSqr() < 0.1 ? new Vec3(1, 0, 0) : away.normalize();
                Vec3 to = mob.position().add(away.scale(18));
                mob.getNavigation().moveTo(to.x, to.y, to.z, 1.5);
            } else {
                if (mob.getTarget() == null) {
                    mob.getNavigation().stop();
                }
                mob.getLookControl().setLookAt(star.x, star.y, star.z, 40, 80);
            }
        }
    }

    // ---------------------------------------------------------------- it lands

    private void lands(ServerLevel level, Vec3 at, float ground) {
        LivingEntity by = owner != null && level.getEntity(owner) instanceof LivingEntity l ? l : null;
        Rinnegan.near(level, at, HEARD, new RinnePackets.Star(at, radius(), RinnePackets.Star.LANDS));
        GroundWave.star(level, by, at, ground, power);
        Vfx.quake(level, at, 1.2f, ground * 3.4);
        Vfx.radial(level, Vfx.smoke(0x4A4038, 4.2f, 90), at.add(0, 2, 0), 70, 1.3);
        Vfx.radial(level, Vfx.glow(0xFFE2A0, 0xE0501A, 1.4f, 0.1f, 50), at.add(0, 2, 0), 80, 1.7);
        RinneClock.later(level, 44, () -> heart(level, at, ground));
        for (ServerPlayer player : level.players()) { // the blast walks over the land; glass breaks where it comes by
            double far = player.position().distanceTo(at);
            if (far < HEARD) {
                RinneClock.later(level, Math.max(1, Math.round((float) far / SOUND)), () -> {
                    if (far < 240 && Destruction.enabled(level) && player.level() == level) {
                        Destruction.shatterFragile(level, player.blockPosition(), 7);
                    }
                });
            }
        }
    }

    /** What is left of a star: a hot stone in the middle of the last ring, with star metal in its heart ({@link com.noirm.star.StarMetal}). */
    private static void heart(ServerLevel level, Vec3 at, float ground) {
        if (!Destruction.enabled(level)) {
            return;
        }
        BlockPos.MutableBlockPos p = BlockPos.containing(at).mutable();
        while (p.getY() > level.getMinBuildHeight() + 2 && level.getBlockState(p).getCollisionShape(level, p).isEmpty()) {
            p.move(0, -1, 0);
        }
        BlockPos middle = p.immutable();
        int r = 2 + Math.round(ground / 24f);
        for (BlockPos q : BlockPos.betweenClosed(middle.offset(-r, -1, -r), middle.offset(r, r, r))) {
            double d = Math.sqrt(q.distSqr(middle)) + level.random.nextFloat() * 0.8;
            if (d <= r && level.getBlockState(q).getDestroySpeed(level, q) >= 0) {
                BlockState what = q.equals(middle) || d < r * 0.55 && level.random.nextInt(9) < 4 ? com.noirm.star.StarMetal.HEART.get().defaultBlockState()
                        : d < r * 0.55 ? Blocks.CRYING_OBSIDIAN.defaultBlockState() : (level.random.nextInt(3) == 0 ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState();
                level.setBlock(q, what, 3);
            }
        }
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, middle.getX() + 0.5, middle.getY() + r, middle.getZ() + 0.5, 30, r * 0.4, 0.6, r * 0.4, 0.02);
    }

    // ---------------------------------------------------------------- or it doesn't

    @Override
    public boolean isPickable() {
        return !isRemoved() && fallen(0f) > 0.4f;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isRemoved() || level().isClientSide() || source.getEntity() != null && source.getEntity().getUUID().equals(owner) || amount < 8f) { // (a small blow is nothing to it)
            return false;
        }
        health -= amount;
        Vec3 at = middle(0f);
        if (health <= 0) {
            bursts((ServerLevel) level(), at);
        } else {
            Vfx.radial(level(), Vfx.shard(0x3A3038, 0.9f, 30), at.add(heading().scale(radius())), 14, 0.7);
        }
        return true;
    }

    /** Broken in the air: it comes down as a rain of small ones. */
    void bursts(ServerLevel level, Vec3 at) {
        if (isRemoved()) {
            return;
        }
        LivingEntity by = owner != null && level.getEntity(owner) instanceof LivingEntity l ? l : null;
        Rinnegan.near(level, at, HEARD, new RinnePackets.Star(at, radius(), RinnePackets.Star.BREAKS));
        level.playSound(null, at.x, at.y, at.z, NoirmSounds.RINNE_STAR_BLAST.get(), net.minecraft.sounds.SoundSource.PLAYERS, 9f, 1.35f);
        Vfx.radial(level, Vfx.shard(0x3A2E34, 1.6f, 60), at, 90, 1.5);
        Vfx.radial(level, Vfx.glow(0xFFE2A0, 0xE0501A, 1.6f, 0.1f, 44), at, 60, 1.2);
        Vec3 to = to();
        for (int i = 0; i < 7; i++) {
            float a = i * Mth.TWO_PI / 7 + level.random.nextFloat();
            double far = radius() * (0.6 + 2.2 * level.random.nextFloat());
            FallingStar.call(level, by, to.add(Math.cos(a) * far, 0, Math.sin(a) * far), false, 26 + level.random.nextInt(30));
        }
        discard();
    }

    /** A giant's blow, or a storm out of the war fan, reaches it where it falls. Returns how many it met. */
    public static int meet(LivingEntity by, Vec3 look, double reach, float force) {
        if (!(by.level() instanceof ServerLevel level)) {
            return 0;
        }
        List<RinneStar> stars = level.getEntitiesOfClass(RinneStar.class, by.getBoundingBox().inflate(reach + 24), s -> {
            Vec3 to = s.middle(0f).subtract(by.getEyePosition());
            return to.length() - s.radius() < reach && to.normalize().dot(look) > 0.2;
        });
        // blow: a giant's fist (or the fan's storm) meets the stone itself
        stars.forEach(s -> s.hurt(level.damageSources().mobAttack(by), force));
        return stars.size();
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return true;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
