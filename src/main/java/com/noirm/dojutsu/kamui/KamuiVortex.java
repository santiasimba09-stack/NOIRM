package com.noirm.dojutsu.kamui;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The left eye's vortex: a spiral that grows on its target while the eye charges (the barrier that takes it,
 * ch. 276), then either swallows it or snaps shut. Drawn by {@code client/eyes/KamuiVortexRenderer}; the target
 * itself twists toward the centre as the vortex fills ({@code client/eyes/KamuiTwist}). Never saved.
 */
public class KamuiVortex extends Entity {
    private static final EntityDataAccessor<Integer> TARGET = SynchedEntityData.defineId(KamuiVortex.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> PROGRESS = SynchedEntityData.defineId(KamuiVortex.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(KamuiVortex.class, EntityDataSerializers.FLOAT);
    /**
     * 0 growing, 1 ready (big enough to take it whole), 2 snapping shut, 3 a flash (the right eye's swirl,
     * {@link #flash}), 4 a veil (a faint ripple that stays on the right eye's user while they're intangible, {@link #veil}).
     */
    private static final EntityDataAccessor<Byte> MODE = SynchedEntityData.defineId(KamuiVortex.class, EntityDataSerializers.BYTE);

    /** Ticks it closes over. */
    public static final int CLOSE_TICKS = 8;
    /** With no word from the eye for this long, it closes by itself (the caster stopped). */
    public static final int STARVE_TICKS = 8;
    /** How long a flash lasts: the body twists in and back out. */
    public static final int FLASH_TICKS = 10;

    private int fedAt;
    private int closingAt = -1;
    /** Client: the tick it was first seen closing (for the snap-shut animation). */
    private int closingSeen = -1;

    public KamuiVortex(EntityType<? extends KamuiVortex> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    /** A new vortex on {@code target}, sized to cover it. */
    public static KamuiVortex on(ServerLevel level, LivingEntity caster, LivingEntity target) {
        KamuiVortex vortex = new KamuiVortex(KamuiRegistry.KAMUI_VORTEX.get(), level);
        vortex.entityData.set(TARGET, target.getId());
        vortex.entityData.set(SIZE, Math.max(0.8f, Math.max(target.getBbWidth(), target.getBbHeight()) * 0.75f));
        vortex.follow(target);
        vortex.fedAt = 0;
        level.addFreshEntity(vortex);
        return vortex;
    }

    /**
     * A short swirl around {@code who} (the right eye: warping in or out, turning intangible or solid). The body
     * twists and untwists with it ({@code client/eyes/KamuiTwist}); it closes by itself after {@link #FLASH_TICKS}.
     */
    public static KamuiVortex flash(ServerLevel level, LivingEntity who) {
        KamuiVortex vortex = new KamuiVortex(KamuiRegistry.KAMUI_VORTEX.get(), level);
        vortex.entityData.set(TARGET, who.getId());
        vortex.entityData.set(SIZE, Math.max(0.8f, Math.max(who.getBbWidth(), who.getBbHeight()) * 0.75f));
        vortex.entityData.set(PROGRESS, 0.7f);
        vortex.entityData.set(MODE, (byte) 3);
        vortex.follow(who);
        level.addFreshEntity(vortex);
        return vortex;
    }

    /**
     * A faint, slow ripple that stays on {@code who} while they're intangible, so everyone can see the body is
     * half in the other side (blows pass through it). It goes once they're solid again.
     */
    public static KamuiVortex veil(ServerLevel level, LivingEntity who) {
        KamuiVortex vortex = new KamuiVortex(KamuiRegistry.KAMUI_VORTEX.get(), level);
        vortex.entityData.set(TARGET, who.getId());
        vortex.entityData.set(SIZE, Math.max(0.8f, Math.max(who.getBbWidth(), who.getBbHeight()) * 0.75f));
        vortex.entityData.set(MODE, (byte) 4);
        vortex.follow(who);
        level.addFreshEntity(vortex);
        return vortex;
    }

    /** True for a veil ({@link #veil}). */
    public boolean isVeil() {
        return mode() == 4;
    }

    /** 0-1-0 over a flash's life (0 for any other vortex). */
    public float flashWave(float partialTick) {
        if (mode() != 3) {
            return 0f;
        }
        float age = Math.min(1f, (tickCount + partialTick) / FLASH_TICKS);
        return net.minecraft.util.Mth.sin(age * (float) Math.PI);
    }

    /** The eye's latest charge: {@code progress} 0-1 of what's needed; {@code ready} when it would take it whole. */
    public void feed(float progress, boolean ready) {
        entityData.set(PROGRESS, progress);
        entityData.set(MODE, (byte) (ready ? 1 : 0));
        fedAt = tickCount;
    }

    /** Snaps shut (the target was taken, torn, or the eye let go). */
    public void collapse() {
        if (closingAt < 0) {
            closingAt = tickCount;
            entityData.set(MODE, (byte) 2);
        }
    }

    public int targetId() {
        return entityData.get(TARGET);
    }

    public float progress() {
        return entityData.get(PROGRESS);
    }

    public float size() {
        return entityData.get(SIZE);
    }

    /** Client: 0-1 of the way shut (0 while open). */
    public float closing(float partialTick) {
        return closingSeen < 0 ? 0f : Math.min(1f, (tickCount - closingSeen + partialTick) / CLOSE_TICKS);
    }

    public int mode() {
        return entityData.get(MODE);
    }

    private void follow(Entity target) {
        Vec3 at = target.position().add(0, target.getBbHeight() * 0.5, 0);
        setPos(at.x, at.y, at.z);
    }

    @Override
    public void tick() {
        super.tick();
        Entity target = level().getEntity(targetId());
        if (target != null && target.isAlive() && mode() != 2) {
            follow(target);
        }
        if (level().isClientSide()) {
            if (mode() == 2 && closingSeen < 0) {
                closingSeen = tickCount;
            }
            return;
        }
        if (mode() == 3) {
            if (tickCount >= FLASH_TICKS || target == null) {
                discard();
            }
            return;
        }
        if (mode() == 4) {
            if (target == null || !target.isAlive() || !com.noirm.dojutsu.MangekyoAbilities.isPhased(target)) {
                discard();
            }
            return;
        }
        if (closingAt < 0 && (tickCount - fedAt > STARVE_TICKS || target == null || !target.isAlive())) {
            collapse();
        }
        if (closingAt >= 0 && tickCount - closingAt >= CLOSE_TICKS) {
            discard();
        }
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(TARGET, -1);
        entityData.define(PROGRESS, 0f);
        entityData.define(SIZE, 1f);
        entityData.define(MODE, (byte) 0);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public boolean isPickable() {
        return false;
    }

    /** The spiral reaches well past the entity's own small box; cull by the drawn size, not the box. */
    @Override
    public net.minecraft.world.phys.AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(size() * 1.5f);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 96 * 96;
    }
}
