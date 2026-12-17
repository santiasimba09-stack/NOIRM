package com.noirm.orochimaru;

import com.noirm.entity.MasterNinja;
import com.noirm.master.Apprentices;
import com.noirm.master.ApprenticeRecord;
import com.noirm.player.ShinobiCapability;
import com.noirm.summon.Summoned;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;
import java.util.UUID;

/**
 * Orochimaru's snakes (wave "Orochimaru", docs/WAVE_OROCHIMARU.md): one entity, one Blockbench model
 * ({@code models/bb/snake.bbmodel}, {@code tools/beastgen/gen_snake.py}), five kinds. A summon from the snake contract
 * ({@code data/noirm/summons/snakes.json}), a wild snake in his labs and his trials, his battle snake and the White
 * Snake of his true form (a boss part: hitting it hurts him). Bites poison; the bigger ones coil round their prey
 * (rooted and squeezed); the giant sweeps its tail.
 */
public class Snake extends TamableAnimal implements Summoned {
    public enum Kind {
        WILD(0.6f, 10f, 3f, 0f, 0x6E8A4E), PARTNER(1.0f, 24f, 4f, 2f, 0x6A7480), BATTLE(2.2f, 90f, 9f, 6f, 0x5A6A48),
        GIANT(6.0f, 420f, 22f, 12f, 0x6A4A8A), WHITE(5.0f, 600f, 18f, 10f, 0xF4F0EA);

        public final float scale, health, attack, armour;
        /** The tint the renderer puts on the pale texture. */
        public final int tint;

        Kind(float scale, float health, float attack, float armour, int tint) {
            this.scale = scale;
            this.health = health;
            this.attack = attack;
            this.armour = armour;
            this.tint = tint;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Kind of(String id) {
            for (Kind k : values()) {
                if (k.id().equals(id)) {
                    return k;
                }
            }
            return WILD;
        }
    }

    public static final byte ACT_NONE = 0, ACT_BITE = 1, ACT_COIL = 2, ACT_SWEEP = 3, ACT_HISS = 4, ACT_SMOKE = 5;
    public static final int COIL_TICKS = 40, COIL_COOLDOWN = 120, SWEEP_COOLDOWN = 100;
    /** Partner level from Orochimaru's interest: 1 + 2 × tier (1 … 9). */
    public static final int MAX_LEVEL = 9;

    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(Snake.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> ACTION = SynchedEntityData.defineId(Snake.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> ACTION_START = SynchedEntityData.defineId(Snake.class, EntityDataSerializers.INT);

    private long expiresAt;
    private boolean bound;
    private int level = 1;
    private long nextCoil, nextSweep;
    private LivingEntity coiled;
    private long coilUntil;
    /** The White Snake: whose true form it is (damage goes to him). */
    private UUID linkedMaster;

    public Snake(EntityType<? extends TamableAnimal> type, Level level) {
        super(type, level);
        setMaxUpStep(1.0f);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return TamableAnimal.createMobAttributes().add(Attributes.MAX_HEALTH, 10).add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.ARMOR, 0).add(Attributes.FOLLOW_RANGE, 32)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.1);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(KIND, (byte) Kind.WILD.ordinal());
        entityData.define(ACTION, ACT_NONE);
        entityData.define(ACTION_START, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.25, true));
        goalSelector.addGoal(5, new FollowOwnerGoal(this, 1.2, 8f, 3f, false) {
            @Override
            public boolean canUse() {
                return getOwnerUUID() != null && super.canUse();
            }
        });
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.8) {
            @Override
            public boolean canUse() {
                return kind() == Kind.WILD && !bound && super.canUse();
            }
        });
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 10f));
        targetSelector.addGoal(1, new OwnerHurtByTargetGoal(this));
        targetSelector.addGoal(2, new OwnerHurtTargetGoal(this));
        targetSelector.addGoal(3, new HurtByTargetGoal(this));
    }

    // ================================================================ kind and size

    public Kind kind() {
        int i = entityData.get(KIND);
        return i >= 0 && i < Kind.values().length ? Kind.values()[i] : Kind.WILD;
    }

    public byte action() {
        return entityData.get(ACTION);
    }

    public int actionStart() {
        return entityData.get(ACTION_START);
    }

    public int snakeLevel() {
        return level;
    }

    public float scale() {
        Kind k = kind();
        return k == Kind.PARTNER ? 0.8f + 0.12f * (level - 1) : k.scale;
    }

    public void setKind(Kind kind) {
        entityData.set(KIND, (byte) kind.ordinal());
        applyStats();
    }

    public void setSnakeLevel(int level) {
        this.level = Math.max(1, Math.min(MAX_LEVEL, level));
        applyStats();
    }

    private void applyStats() {
        Kind k = kind();
        boolean partner = k == Kind.PARTNER;
        set(Attributes.MAX_HEALTH, partner ? k.health + 10f * (level - 1) : k.health);
        set(Attributes.ATTACK_DAMAGE, partner ? k.attack + 1.1f * (level - 1) : k.attack);
        set(Attributes.ARMOR, partner ? k.armour + level * 0.5f : k.armour);
        set(Attributes.MOVEMENT_SPEED, k == Kind.GIANT || k == Kind.WHITE ? 0.24 : 0.3);
        set(Attributes.KNOCKBACK_RESISTANCE, Math.min(1.0, 0.1 + scale() * 0.15));
        if (getHealth() > getMaxHealth() || tickCount < 2) {
            setHealth(getMaxHealth());
        }
        refreshDimensions();
    }

    private void set(net.minecraft.world.entity.ai.attributes.Attribute attribute, double value) {
        AttributeInstance a = getAttribute(attribute);
        if (a != null) {
            a.setBaseValue(value);
        }
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return super.getDimensions(pose).scale(scale());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (KIND.equals(key)) {
            refreshDimensions();
        }
    }

    // ================================================================ summoning and binding

    /** The summoner as last seen (a summon knows who called it even before the level lists them). */
    private java.lang.ref.WeakReference<Player> ownerRef = new java.lang.ref.WeakReference<>(null);

    @Override
    public LivingEntity getOwner() {
        LivingEntity owner = super.getOwner();
        if (owner == null) {
            Player p = ownerRef.get();
            if (p != null && !p.isRemoved() && p.getUUID().equals(getOwnerUUID())) {
                return p;
            }
        }
        return owner;
    }

    @Override
    public void setupSummon(Player owner, String variant, int ticks) {
        ownerRef = new java.lang.ref.WeakReference<>(owner);
        Kind kind = Kind.of(variant);
        if (kind == Kind.PARTNER) {
            ApprenticeRecord rec = ShinobiCapability.get(owner).map(d -> d.masters().apprenticeIfAny(Orochimaru.ID.toString())).orElse(null);
            level = 1 + 2 * (rec == null ? 0 : Apprentices.tier(rec.bond));
        }
        setKind(kind);
        tame(owner);
        setPersistenceRequired();
        expiresAt = ticks > 0 ? level().getGameTime() + ticks : 0;
        setHealth(getMaxHealth());
        playAction(ACT_SMOKE);
    }

    /** On a master's side (his trial's ring, his boss phases): no owner, a fixed target, gone after {@code ticks}. */
    public void bindTo(LivingEntity target, int ticks) {
        bound = true;
        expiresAt = level().getGameTime() + ticks;
        setPersistenceRequired();
        setTarget(target);
        playAction(ACT_SMOKE);
    }

    public boolean bound() {
        return bound;
    }

    public long expiresAt() {
        return expiresAt;
    }

    /** The White Snake: its master (it shares his health). */
    public void linkTo(MasterNinja master) {
        linkedMaster = master.getUUID();
    }

    public MasterNinja linkedMaster() {
        if (linkedMaster == null || !(level() instanceof ServerLevel server)) {
            return null;
        }
        return server.getEntity(linkedMaster) instanceof MasterNinja m && m.isAlive() ? m : null;
    }

    public boolean isOwnedBy(Entity entity) {
        return entity != null && entity.getUUID().equals(getOwnerUUID());
    }

    /** Gone in a puff of smoke. */
    public void poof() {
        if (level() instanceof ServerLevel server) {
            float s = scale();
            server.sendParticles(ParticleTypes.CLOUD, getX(), getY() + getBbHeight() * 0.5, getZ(), (int) (14 * Math.max(1, s)),
                    getBbWidth() * 0.5, getBbHeight() * 0.4, getBbWidth() * 0.5, 0.04);
            server.playSound(null, blockPosition(), SoundEvents.PUFFER_FISH_BLOW_OUT, SoundSource.NEUTRAL, 1f, 0.7f);
        }
        discard();
    }

    public void playAction(byte act) {
        entityData.set(ACTION, act);
        entityData.set(ACTION_START, tickCount);
    }

    // ================================================================ ticking and fighting

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            return;
        }
        long now = level().getGameTime();
        if (expiresAt > 0 && now >= expiresAt) {
            poof();
            return;
        }
        if (action() != ACT_NONE && tickCount - actionStart() > 30) {
            entityData.set(ACTION, ACT_NONE);
        }
        if (getOwnerUUID() != null && !bound && getOwner() == null && tickCount > 40) {
            poof(); // the summoner is gone
            return;
        }
        if (kind() == Kind.WHITE && linkedMaster != null && linkedMaster() == null && tickCount > 40) {
            poof();
            return;
        }
        // the coil: held and squeezed
        if (coiled != null) {
            if (!coiled.isAlive() || now >= coilUntil || coiled.distanceTo(this) > 3 + scale() * 2) {
                coiled = null;
            } else {
                coiled.setDeltaMovement(0, Math.min(0, coiled.getDeltaMovement().y), 0);
                coiled.hurtMarked = true;
                if ((now - coilUntil) % 10 == 0) {
                    // blow: the squeeze of a coil wrapped round its target
                    coiled.hurt(damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.25f);
                }
            }
        }
        LivingEntity target = getTarget();
        if (target != null && target.isAlive()) {
            double d = distanceTo(target);
            Kind k = kind();
            if ((k == Kind.BATTLE || k == Kind.GIANT || k == Kind.WHITE) && now >= nextCoil && d < 2.5 + scale()) {
                nextCoil = now + COIL_COOLDOWN;
                coil(target, COIL_TICKS);
            }
            if ((k == Kind.GIANT || k == Kind.WHITE) && now >= nextSweep && d < 5 + scale()) {
                nextSweep = now + SWEEP_COOLDOWN;
                sweep();
            }
        }
        if (kind() == Kind.WILD && tickCount % 240 == 0 && random.nextFloat() < 0.3f) {
            playAction(ACT_HISS);
            playSound(SoundEvents.CAT_HISS, 0.6f, 0.6f);
        }
    }

    /** Wraps round {@code target}: rooted and squeezed for {@code ticks}. */
    public void coil(LivingEntity target, int ticks) {
        coiled = target;
        coilUntil = level().getGameTime() + ticks;
        playAction(ACT_COIL);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 4, false, true));
        playSound(SoundEvents.SLIME_SQUISH, 1f, 0.5f);
    }

    public LivingEntity coiled() {
        return coiled;
    }

    /** The giant's tail sweep: everyone close is thrown back. */
    private void sweep() {
        playAction(ACT_SWEEP);
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2f, 0.4f);
        double reach = 3 + scale() * 0.9;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(reach),
                e -> e != this && e.isAlive() && !isAlly(e))) {
            Vec3 push = e.position().subtract(position()).multiply(1, 0, 1).normalize().scale(1.4);
            e.push(push.x, 0.5, push.z);
            e.hurtMarked = true;
            com.noirm.combat.CombatSystem.techniqueHurt(e, damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.6f);
        }
    }

    /** Its own side: its owner and their friends, or (bound) the master's other snakes. */
    public boolean isAlly(Entity e) {
        if (e instanceof Snake other) {
            return bound == other.bound && (bound || java.util.Objects.equals(getOwnerUUID(), other.getOwnerUUID()));
        }
        if (e instanceof MasterNinja && (bound || kind() == Kind.WHITE)) {
            return true;
        }
        LivingEntity owner = getOwner();
        return owner != null && (e == owner || com.noirm.jutsu.JutsuEffects.isFriendly(owner, e));
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        playAction(ACT_BITE);
        boolean hit = super.doHurtTarget(target);
        if (hit && target instanceof LivingEntity living && kind() != Kind.WHITE) {
            living.addEffect(new MobEffectInstance(MobEffects.POISON, kind() == Kind.WILD ? 40 : 60, kind() == Kind.GIANT ? 1 : 0));
        }
        return hit;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (kind() == Kind.WHITE) {
            MasterNinja master = linkedMaster();
            if (master != null && !level().isClientSide()) {
                // the true form: the snakes are his body, so the blow lands on him
                if (source.getEntity() instanceof LivingEntity attacker && attacker != master) {
                    master.setLastHurtByMob(attacker);
                }
                master.invulnerableTime = 0;
                master.hurt(damageSources().generic(), amount);
                playSound(SoundEvents.CAT_HISS, 1.5f, 0.4f);
                return true;
            }
        }
        if (source.getEntity() instanceof Snake s && isAlly(s)) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return !isAlly(target) && super.canAttack(target);
    }

    @Override
    public int getExperienceReward() {
        return getOwnerUUID() != null || bound ? 0 : 3;
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        return null;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return getOwnerUUID() == null && !bound && kind() == Kind.WILD && !isPersistenceRequired();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Kind", kind().id());
        tag.putInt("SnakeLevel", level);
        tag.putLong("ExpiresAt", expiresAt);
        tag.putBoolean("Bound", bound);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        level = Math.max(1, tag.getInt("SnakeLevel"));
        setKind(Kind.of(tag.getString("Kind")));
        expiresAt = tag.getLong("ExpiresAt");
        bound = tag.getBoolean("Bound");
        if (bound) {
            discard(); // a bound snake is a fight's: it doesn't outlive a reload
        }
    }
}
