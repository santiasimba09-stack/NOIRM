package com.noirm.regent;

import com.noirm.jutsu.JutsuEffects;
import com.noirm.vfx.Vfx;
import com.noirm.world.Destruction;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;
import java.util.UUID;

/**
 * A stone pulled down from the sky. Where it will strike is marked on the ground from the start; its way there is worked out
 * from its age on both sides, so it never stutters. It can be broken in the air (the big one only by something big), and
 * whoever has a roof over them takes little of it, but the roof goes.
 */
public class FallingStar extends Entity {
    private static final EntityDataAccessor<Vector3f> TARGET = SynchedEntityData.defineId(FallingStar.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> FROM = SynchedEntityData.defineId(FallingStar.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(FallingStar.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> FALLS = SynchedEntityData.defineId(FallingStar.class, EntityDataSerializers.INT);
    /** The small ones and the great one: how wide the stone, how far its blast, how much it hurts, how much it takes to break. */
    public static final float SMALL = 1.3f, GREAT = 7f;
    public static final float SMALL_BLAST = 3.6f, GREAT_BLAST = 13f, SMALL_DAMAGE = 13f, GREAT_DAMAGE = 46f, SMALL_HEALTH = 12f, GREAT_HEALTH = 150f;
    /** What reaches somebody with a roof between them and it. */
    public static final float SHELTERED = 0.12f;

    private float health = SMALL_HEALTH;
    private UUID owner;

    public FallingStar(EntityType<? extends FallingStar> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        noCulling = true;
    }

    /** Sends one down on {@code at} (its x and z; it strikes whatever is highest there) in {@code ticks}. */
    public static FallingStar call(ServerLevel level, LivingEntity owner, Vec3 at, boolean great, int ticks) {
        FallingStar star = Ash.FALLING_STAR.get().create(level);
        if (star == null) {
            return null;
        }
        Vec3 down = roof(level, owner, at);
        double turn = level.random.nextDouble() * Math.PI * 2, aside = great ? 34 : 14 + level.random.nextInt(14);
        Vec3 from = down.add(Math.cos(turn) * aside, great ? 96 : 60, Math.sin(turn) * aside);
        star.entityData.set(TARGET, down.toVector3f());
        star.entityData.set(FROM, from.toVector3f());
        star.entityData.set(SIZE, great ? GREAT : SMALL * (0.8f + level.random.nextFloat() * 0.5f));
        star.entityData.set(FALLS, ticks);
        star.health = great ? GREAT_HEALTH : SMALL_HEALTH;
        star.owner = owner == null ? null : owner.getUUID();
        star.setPos(from);
        level.addFreshEntity(star);
        return star;
    }

    /** What it will strike over {@code at}: the first thing under the sky there. Deep under the ground, the roof over that cave. */
    private static Vec3 roof(ServerLevel level, LivingEntity owner, Vec3 at) {
        double from = 46;
        if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(at.x), Mth.floor(at.z)) - at.y > from) {
            BlockPos foot = BlockPos.containing(at);
            int rock = 0;
            for (int up = 1; up < 12 && rock < 4; up++) {
                boolean solid = !level.getBlockState(foot.above(up)).getCollisionShape(level, foot.above(up)).isEmpty();
                rock = solid ? rock + 1 : 0;
                from = solid ? from : up;
            }
        }
        Entity asks = owner != null ? owner : new net.minecraft.world.entity.Marker(EntityType.MARKER, level);
        var hit = level.clip(new ClipContext(at.add(0, from, 0), at.add(0, -40, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, asks));
        return hit.getType() == HitResult.Type.MISS ? at : hit.getLocation();
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(TARGET, new Vector3f());
        entityData.define(FROM, new Vector3f());
        entityData.define(SIZE, SMALL);
        entityData.define(FALLS, 30);
    }

    public float size() {
        return entityData.get(SIZE);
    }

    public boolean great() {
        return size() > 4;
    }

    public Vec3 target() {
        return new Vec3(entityData.get(TARGET));
    }

    /** 0 up there, 1 on the ground. */
    public float fallen(float partial) {
        return Mth.clamp((tickCount + partial) / Math.max(1, entityData.get(FALLS)), 0f, 1f);
    }

    /** Where it is, that far down: slow at first, far off, then very fast. */
    public Vec3 at(float fallen) {
        return new Vec3(entityData.get(FROM)).lerp(target(), fallen * (0.35 + 0.65 * fallen));
    }

    public Vec3 heading() {
        return target().subtract(new Vec3(entityData.get(FROM))).normalize();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return EntityDimensions.scalable(size(), size());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        if (SIZE.equals(key)) {
            refreshDimensions();
        }
        super.onSyncedDataUpdated(key);
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 now = at(fallen(0f));
        setPos(now.x, now.y, now.z);
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        if (tickCount % (great() ? 1 : 2) == 0) {
            Vfx.one(level, Vfx.smoke(0x2A2422, size() * 0.55f, great() ? 46 : 26), now.subtract(heading().scale(size() * 0.6)), Vec3.ZERO);
        }
        if (great() && tickCount % 10 == 0) {
            level.playSound(null, target().x, target().y, target().z, SoundEvents.FIRE_AMBIENT, SoundSource.HOSTILE, 3f, 0.4f + 0.3f * fallen(0f));
        }
        if (tickCount == Math.max(1, entityData.get(FALLS) - 18)) {
            level.playSound(null, target().x, target().y, target().z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.HOSTILE, great() ? 4f : 1.4f, great() ? 0.4f : 0.6f);
        }
        if (fallen(0f) >= 1f) {
            strike(level, target());
            discard();
        }
    }

    // ---------------------------------------------------------------- it comes down

    private void strike(ServerLevel level, Vec3 at) {
        boolean great = great();
        float far = great ? GREAT_BLAST : SMALL_BLAST;
        LivingEntity by = owner != null && level.getEntity(owner) instanceof LivingEntity l ? l : null;
        List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(far, far, far), e -> e.isAlive() && e != by && !Regent.isHe(e)
                && e.distanceToSqr(at) < far * far);
        for (LivingEntity e : near) {
            if (by != null && !JutsuEffects.isTarget(by, e)) {
                continue;
            }
            float close = 1f - 0.75f * (float) (Math.sqrt(e.distanceToSqr(at)) / far);
            float seen = Explosion.getSeenPercent(at.add(0, 0.6, 0), e);
            float harm = (great ? GREAT_DAMAGE : SMALL_DAMAGE) * close * Mth.lerp(seen, SHELTERED, 1f);
            Vec3 away = e.position().subtract(at).multiply(1, 0, 1);
            if (by != null) {
                JutsuEffects.hit(by, e, harm, (great ? 1.6f : 0.7f) * seen * close, 40f * seen * close, 0, away);
            } else {
                e.hurt(level.damageSources().explosion(this, null), harm);
            }
            if (seen > 0.3f) {
                e.setSecondsOnFire(great ? 4 : 2);
            }
        }
        if (great) {
            Destruction.great(level, at, 6.5f, 45f);
        } else {
            Destruction.crater(level, at, 1.9f, 45f);
        }
        Regent.landed(level, at, great ? 9 : 2);
        Vfx.Palette fire = new Vfx.Palette(0xFFF0C0, 0xFF7A20, 0x2A1810);
        Vfx.explosion(level, at.add(0, 0.6, 0), fire, great ? 9f : 2.4f);
        Vfx.shockwave(level, at, fire, far);
        Vfx.quake(level, at, great ? 1.6f : 0.35f, great ? 70 : 14);
        Vfx.radial(level, Vfx.smoke(0x4A4440, great ? 2.6f : 1f, great ? 60 : 28), at.add(0, 0.5, 0), great ? 46 : 12, great ? 0.6 : 0.22);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, great ? 8f : 1.6f, great ? 0.45f : 0.8f);
    }

    // ---------------------------------------------------------------- or it doesn't

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public float getPickRadius() {
        return 0.6f;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isRemoved() || level().isClientSide() || Regent.isHe(source.getEntity())) {
            return false;
        }
        health -= amount;
        if (health <= 0) {
            burst();
        } else {
            Vfx.burst(level(), Vfx.shard(0x4A3A30, 0.4f, 18), position().add(0, size() / 2, 0), 8, size() * 0.3, 0.2);
        }
        return true;
    }

    /** Broken in the air: it rains gravel. */
    public void burst() {
        if (!(level() instanceof ServerLevel level) || isRemoved()) {
            return;
        }
        Vec3 at = position().add(0, size() / 2, 0);
        Vfx.explosion(level, at, new Vfx.Palette(0xFFE0A0, 0xFF7A20, 0x2A2422), size() * 1.2f);
        Vfx.radial(level, Vfx.shard(0x3A2E28, 0.3f + size() * 0.08f, 40), at, great() ? 70 : 18, great() ? 0.9 : 0.4);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, great() ? 5f : 1.4f, 1.1f);
        discard();
    }

    /** A giant's blow, or a storm out of the war fan, reaches whatever falls before {@code by}. Returns how many it met. */
    public static int meet(LivingEntity by, Vec3 look, double reach, float force) {
        if (!(by.level() instanceof ServerLevel level) || Regent.isHe(by)) {
            return 0;
        }
        List<FallingStar> stars = level.getEntitiesOfClass(FallingStar.class, by.getBoundingBox().inflate(reach + GREAT), s -> {
            Vec3 to = s.position().add(0, s.size() / 2, 0).subtract(by.getEyePosition());
            return to.length() - s.size() / 2 < reach && to.normalize().dot(look) > 0.2;
        });
        // blow: a strike on the falling rock itself, which has no guard
        stars.forEach(s -> s.hurt(level.damageSources().mobAttack(by), force));
        return stars.size() + com.noirm.rinnegan.RinneStar.meet(by, look, reach, force);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 220 * 220;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    /** (for whoever stands under it) */
    public BlockPos mark() {
        return BlockPos.containing(target());
    }
}
