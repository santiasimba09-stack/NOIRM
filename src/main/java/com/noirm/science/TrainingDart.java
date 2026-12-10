package com.noirm.science;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Optional;
import java.util.UUID;

/**
 * The reflex trainer's blunt dart ({@link Machines}): flies straight at one trainee and only at them. Dodged (inside a
 * dodge's invulnerable frames) it flies on; parried, blocked or landed it stops; past them untouched, it counts as
 * slipped. Drawn as a streak of light (particles; the renderer draws nothing). Never saved: a dart left over after a
 * reload has no round and vanishes.
 */
public class TrainingDart extends Projectile {
    private static final EntityDataAccessor<Optional<UUID>> TRAINEE = SynchedEntityData.defineId(TrainingDart.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final int MAX_LIFE = 50;
    private static final double SLIP_REACH = 2.5;
    private static final DustParticleOptions TRAIL = new DustParticleOptions(new Vector3f(0.45f, 0.95f, 1f), 0.7f);
    private static final DustParticleOptions TRAIL_DIM = new DustParticleOptions(new Vector3f(0.15f, 0.5f, 0.9f), 0.5f);

    private boolean counted;
    private boolean through;
    private int life;

    public TrainingDart(EntityType<? extends TrainingDart> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public void setup(ServerPlayer trainee, Vec3 velocity) {
        entityData.set(TRAINEE, Optional.of(trainee.getUUID()));
        setDeltaMovement(velocity);
    }

    public UUID trainee() {
        return entityData.get(TRAINEE).orElse(null);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(TRAINEE, Optional.empty());
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return !through && entity.getUUID().equals(trainee());
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 motion = getDeltaMovement();
        if (!level().isClientSide()) {
            UUID id = trainee();
            ServerPlayer player = id == null || getServer() == null ? null : getServer().getPlayerList().getPlayer(id);
            if (player == null) {
                player = Simulator.testPlayer(id) instanceof ServerPlayer sp ? sp : null;
            }
            if (player == null || !Machines.reflexRunning(player) || ++life > MAX_LIFE) {
                discard();
                return;
            }
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() == HitResult.Type.ENTITY && ((EntityHitResult) hit).getEntity() == player) {
                counted = true;
                if (Machines.dartReached(this, player)) {
                    through = true; // dodged: it flies on through where they were
                } else {
                    discard();
                    return;
                }
            } else if (hit.getType() == HitResult.Type.BLOCK) {
                slipCheck(player, true);
                discard();
                return;
            }
            slipCheck(player, false);
        } else {
            trail(motion);
        }
        setPos(getX() + motion.x, getY() + motion.y, getZ() + motion.z);
    }

    /** Once past the trainee (or stopped by a wall) without touching them, close enough to count: slipped. */
    private void slipCheck(ServerPlayer player, boolean stopped) {
        if (counted) {
            return;
        }
        Vec3 chest = player.position().add(0, player.getBbHeight() * 0.5, 0);
        Vec3 toward = chest.subtract(position());
        if (stopped || toward.dot(getDeltaMovement()) < 0) {
            counted = true;
            if (toward.length() < SLIP_REACH + (stopped ? 1.5 : 0)) {
                Machines.dartSlipped(player);
            }
        }
    }

    private void trail(Vec3 motion) {
        Level level = level();
        for (int i = 0; i < 3; i++) {
            double f = i / 3.0;
            level.addParticle(i == 0 ? TRAIL : TRAIL_DIM, getX() - motion.x * f, getY() - motion.y * f, getZ() - motion.z * f, 0, 0, 0);
        }
        if (tickCount % 2 == 0) {
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, getX(), getY(), getZ(), 0, 0, 0);
        }
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}
}
