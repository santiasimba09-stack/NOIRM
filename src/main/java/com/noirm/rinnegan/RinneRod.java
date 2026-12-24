package com.noirm.rinnegan;

import com.noirm.jutsu.JutsuEffects;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A rod of hardened chakra out of a palm: black, dull, one violet line inside. It stays in whatever it goes into ({@link RinneRods}). */
public class RinneRod extends Projectile {
    static final float SPEED = 3.2f, HARM = 5f;
    /** Ticks in the air at most, and how long one stands in the ground. */
    private static final int FLIES = 40, STANDS = 200;
    private static final EntityDataAccessor<Boolean> STUCK = SynchedEntityData.defineId(RinneRod.class, EntityDataSerializers.BOOLEAN);
    private float power = 1f;
    private int stuckFor;

    public RinneRod(EntityType<? extends RinneRod> type, Level level) {
        super(type, level);
        noCulling = true;
    }

    static RinneRod fly(LivingEntity by, Vec3 from, Vec3 way, float power) {
        RinneRod rod = RinneThings.ROD.get().create(by.level());
        rod.setOwner(by);
        rod.power = power;
        rod.setPos(from);
        rod.shoot(way.x, way.y, way.z, SPEED, 0.15f);
        by.level().addFreshEntity(rod);
        return rod;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(STUCK, false);
    }

    public boolean stuck() {
        return entityData.get(STUCK);
    }

    /** 0-1: how much of one that stands in the ground is still there. */
    public float left(float partial) {
        return !stuck() ? 1f : Math.min(1f, (STANDS - stuckFor - partial) / 16f);
    }

    @Override
    public void tick() {
        super.tick();
        if (stuck()) {
            if (++stuckFor > STANDS && !level().isClientSide) {
                discard();
            }
            return;
        }
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, e -> canHitEntity(e) && !(getOwner() instanceof LivingEntity by && Kin.with(by, e)));
        if (hit.getType() != HitResult.Type.MISS && !net.minecraftforge.event.ForgeEventFactory.onProjectileImpact(this, hit)) {
            onHit(hit);
        }
        if (stuck() || isRemoved()) {
            return;
        }
        Vec3 way = getDeltaMovement();
        setPos(position().add(way));
        ProjectileUtil.rotateTowardsMovement(this, 1f);
        if (tickCount > 14) {
            setDeltaMovement(way.x, way.y - 0.06, way.z);
        }
        if (!level().isClientSide && tickCount > FLIES) {
            discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        Entity owner = getOwner();
        if (hit.getEntity() instanceof LivingEntity body && owner instanceof LivingEntity by && body.isAlive()) {
            JutsuEffects.hit(by, body, HARM * power, 0f, 4f, 4, Vec3.ZERO);
            RinneRods.stick(body, by);
            Vfx.burst(level, Vfx.spark(0xB48CFF, 0.10f, 10), position(), 8, 0.1, 0.18);
        }
        discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        Vec3 way = getDeltaMovement().normalize();
        setPos(hit.getLocation().subtract(way.scale(0.35)));
        setDeltaMovement(way.scale(0.001)); // which way it points
        if (level() instanceof ServerLevel level) {
            entityData.set(STUCK, true);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(hit.getBlockPos())), getX(), getY(), getZ(), 10, 0.1, 0.1, 0.1, 0.1);
            RinneArts.sound(level, position(), NoirmSounds.RINNE_ROD.get(), 0.6f, 0.8f + random.nextFloat() * 0.2f);
        }
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 128 * 128;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
