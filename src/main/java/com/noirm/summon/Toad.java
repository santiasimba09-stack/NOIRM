package com.noirm.summon;

import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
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
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

/**
 * A toad of Mount Myōboku (wave "Jiraiya", docs/WAVE_JIRAIYA.md and docs/entities/toad.md). One entity, several kinds
 * ({@link Kind}): the rare wild toads of the mountain, the elder sages at the elders' seat, the summoned ones (a
 * messenger, your permanent partner, a battle toad, the giant chief), each with its own size and strength.
 * <ul>
 *   <li>Summoned toads fight for their summoner ({@link Summoned}): a tongue lash in reach (a 6-tick wind-up you can
 *       read), and a gob of toad oil at range that a fire jutsu sets alight ({@link ToadOil}).</li>
 *   <li>The partner grows with its level (size ×0.8 → ×2.0, health 20 → 119), has a mood (fed, praised, knocked out),
 *       never dies (it's knocked home to the mountain instead) and is managed by {@link Summons}.</li>
 *   <li>The chief stomps: a shockwave that throws enemies back.</li>
 * </ul>
 * Client: {@code client/toad/ToadRenderer} draws them from the Blockbench model {@code models/bb/toad.bbmodel}.
 */
public class Toad extends TamableAnimal implements Summoned {
    public enum Kind {
        WILD(1.0f, 20, 3, 0), PARTNER(1.0f, 20, 4, 0), ELDER_M(0.45f, 60, 0, 4), ELDER_F(0.42f, 60, 0, 4),
        MESSENGER(0.55f, 8, 1, 0), BATTLE(2.4f, 80, 10, 8), CHIEF(6.0f, 420, 26, 12);

        public final float scale;
        public final float health;
        public final float attack;
        public final float armour;

        Kind(float scale, float health, float attack, float armour) {
            this.scale = scale;
            this.health = health;
            this.attack = attack;
            this.armour = armour;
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

        public boolean summoned() {
            return this == PARTNER || this == MESSENGER || this == BATTLE || this == CHIEF;
        }

        public boolean elder() {
            return this == ELDER_M || this == ELDER_F;
        }
    }

    /** What it's doing (synced, for the renderer's clips): idle, tongue lash, oil spit, stomp, croak, hop. */
    public static final byte ACT_NONE = 0, ACT_TONGUE = 1, ACT_SPIT = 2, ACT_STOMP = 3, ACT_CROAK = 4, ACT_SMOKE = 5;
    /** Moods as the client sees them. */
    public static final byte MOOD_SULKING = 0, MOOD_GRUMPY = 1, MOOD_CONTENT = 2, MOOD_HAPPY = 3;
    public static final int MAX_LEVEL = 10;
    /** Wind-ups before the blow lands (readable tells). */
    public static final int TONGUE_WINDUP = 6, SPIT_WINDUP = 8, STOMP_WINDUP = 14;
    public static final int TONGUE_COOLDOWN = 24, SPIT_COOLDOWN = 160, STOMP_COOLDOWN = 120;

    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(Toad.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> LEVEL = SynchedEntityData.defineId(Toad.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> MOOD = SynchedEntityData.defineId(Toad.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> ACTION = SynchedEntityData.defineId(Toad.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> ACTION_START = SynchedEntityData.defineId(Toad.class, EntityDataSerializers.INT);

    /** Summons go home at this game time (0 = never). */
    private long expiresAt;
    private long nextTongue, nextSpit, nextStomp;
    /** The pending blow: what it is and when it lands. */
    private byte pending = ACT_NONE;
    private long pendingAt;
    private LivingEntity pendingTarget;
    private boolean bound;

    public Toad(EntityType<? extends TamableAnimal> type, Level level) {
        super(type, level);
        setMaxUpStep(1.0f);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return TamableAnimal.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.ARMOR, 2).add(Attributes.FOLLOW_RANGE, 32)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.2);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(KIND, (byte) Kind.WILD.ordinal());
        entityData.define(LEVEL, 1);
        entityData.define(MOOD, MOOD_CONTENT);
        entityData.define(ACTION, ACT_NONE);
        entityData.define(ACTION_START, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new FightGoal());
        goalSelector.addGoal(5, new FollowOwnerGoal(this, 1.2, 8f, 3f, false) {
            @Override
            public boolean canUse() {
                return kind().summoned() && super.canUse();
            }
        });
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.8) {
            @Override
            public boolean canUse() {
                return kind() == Kind.WILD && super.canUse();
            }
        });
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 10f));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this) {
            @Override
            public boolean canUse() {
                return !kind().elder() && super.canUse();
            }
        });
        targetSelector.addGoal(1, new OwnerHurtByTargetGoal(this));
        targetSelector.addGoal(2, new OwnerHurtTargetGoal(this));
        targetSelector.addGoal(3, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                return !kind().elder() && super.canUse();
            }
        });
    }

    // ================================================================ kind, level, size

    public Kind kind() {
        int i = entityData.get(KIND);
        return i >= 0 && i < Kind.values().length ? Kind.values()[i] : Kind.WILD;
    }

    public int toadLevel() {
        return Math.max(1, entityData.get(LEVEL));
    }

    public byte mood() {
        return entityData.get(MOOD);
    }

    public byte action() {
        return entityData.get(ACTION);
    }

    public int actionStart() {
        return entityData.get(ACTION_START);
    }

    /** How big it's drawn and its hitbox: the kind's size, and for the partner its level. */
    public static float scaleFor(Kind kind, int level) {
        if (kind == Kind.PARTNER) {
            return 0.8f + 1.2f * (Math.min(MAX_LEVEL, Math.max(1, level)) - 1) / (MAX_LEVEL - 1f);
        }
        return kind.scale;
    }

    public float scale() {
        return scaleFor(kind(), toadLevel());
    }

    /** The partner's health at a level: 20 → 119. */
    public static float partnerHealth(int level) {
        return 20f + 11f * (Math.min(MAX_LEVEL, Math.max(1, level)) - 1);
    }

    public void setKind(Kind kind) {
        entityData.set(KIND, (byte) kind.ordinal());
        applyStats();
    }

    public void setToadLevel(int level) {
        entityData.set(LEVEL, Math.max(1, Math.min(MAX_LEVEL, level)));
        applyStats();
    }

    public void setMood(float mood) {
        entityData.set(MOOD, moodOf(mood));
    }

    public static byte moodOf(float mood) {
        return mood >= 75 ? MOOD_HAPPY : mood >= 45 ? MOOD_CONTENT : mood >= 20 ? MOOD_GRUMPY : MOOD_SULKING;
    }

    public static String moodName(byte mood) {
        return switch (mood) {
            case MOOD_HAPPY -> "happy";
            case MOOD_CONTENT -> "content";
            case MOOD_GRUMPY -> "grumpy";
            default -> "sulking";
        };
    }

    /** Health, damage and armour for its kind (and its level, for the partner). */
    private void applyStats() {
        Kind kind = kind();
        float health = kind == Kind.PARTNER ? partnerHealth(toadLevel()) : kind.health;
        float attack = kind == Kind.PARTNER ? 3f + 1.2f * (toadLevel() - 1) : kind.attack;
        set(Attributes.MAX_HEALTH, health);
        set(Attributes.ATTACK_DAMAGE, attack);
        set(Attributes.ARMOR, kind.armour + (kind == Kind.PARTNER ? toadLevel() * 0.5f : 0));
        set(Attributes.MOVEMENT_SPEED, kind == Kind.CHIEF ? 0.22 : kind.elder() ? 0.0 : 0.27);
        set(Attributes.KNOCKBACK_RESISTANCE, Math.min(1.0, 0.2 + scale() * 0.12));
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
        if (KIND.equals(key) || LEVEL.equals(key)) {
            refreshDimensions();
        }
    }

    // ================================================================ summoning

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
        setKind(Kind.of(variant));
        tame(owner);
        ownerRef = new java.lang.ref.WeakReference<>(owner);
        setPersistenceRequired();
        expiresAt = ticks > 0 ? level().getGameTime() + ticks : 0;
        setHealth(getMaxHealth());
        playAction(ACT_SMOKE);
    }

    /**
     * A toad on a master's side, not a player's (Jiraiya's tadpoles in his test, his battle toad as a boss): no owner,
     * a fixed target, gone after {@code ticks}.
     */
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

    /** Gone home in a puff of smoke. */
    public void poof() {
        if (level() instanceof ServerLevel server) {
            float s = scale();
            server.sendParticles(ParticleTypes.CLOUD, getX(), getY() + getBbHeight() * 0.5, getZ(), (int) (14 * Math.max(1, s)),
                    getBbWidth() * 0.5, getBbHeight() * 0.4, getBbWidth() * 0.5, 0.04);
            server.playSound(null, blockPosition(), SoundEvents.PUFFER_FISH_BLOW_OUT, SoundSource.NEUTRAL, 1f, 0.6f / Math.max(0.6f, s * 0.4f));
        }
        discard();
    }

    public boolean isOwnedBy(Entity entity) {
        return entity != null && entity.getUUID().equals(getOwnerUUID());
    }

    // ================================================================ ticking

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
        if (pending != ACT_NONE && now >= pendingAt) {
            land(pending, pendingTarget);
            pending = ACT_NONE;
            pendingTarget = null;
        }
        if (action() != ACT_NONE && tickCount - actionStart() > 30) {
            entityData.set(ACTION, ACT_NONE);
        }
        if (kind().elder()) {
            setDeltaMovement(0, getDeltaMovement().y, 0);
        }
        if (kind() == Kind.PARTNER && tickCount % 40 == 0) {
            Summons.checkPartner(this);
        }
        if (kind().summoned() && kind() != Kind.PARTNER && !bound && getOwner() == null && tickCount > 40) {
            poof(); // the summoner is gone
            return;
        }
        if (kind() == Kind.WILD && tickCount % 200 == 0 && random.nextFloat() < 0.3f) {
            playAction(ACT_CROAK);
            playSound(SoundEvents.FROG_AMBIENT, 1f, 0.6f);
        }
    }

    public void playAction(byte action) {
        entityData.set(ACTION, action);
        entityData.set(ACTION_START, tickCount);
    }

    /** Starts a blow that lands after its wind-up. */
    private void windUp(byte action, LivingEntity target, int windup) {
        pending = action;
        pendingAt = level().getGameTime() + windup;
        pendingTarget = target;
        playAction(action);
        getNavigation().stop();
    }

    private void land(byte action, LivingEntity target) {
        switch (action) {
            case ACT_TONGUE -> {
                if (target != null && target.isAlive() && distanceToSqr(target) <= reachSqr(target) * 1.4) {
                    float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
                    // blow: the tongue, within its reach
                    if (target.hurt(damageSources().mobAttack(this), damage)) {
                        Vec3 pull = position().subtract(target.position()).normalize().scale(0.35);
                        target.push(pull.x, 0.15, pull.z);
                        Summons.onPartnerHit(this, target);
                    }
                    playSound(SoundEvents.SLIME_ATTACK, 1f, 1.4f / Math.max(0.7f, scale() * 0.5f));
                }
            }
            case ACT_SPIT -> {
                if (target != null && target.isAlive()) {
                    ToadOil.spit(this, target.position(), getOwnerUUID(), kind() == Kind.PARTNER || kind() == Kind.CHIEF);
                }
            }
            case ACT_STOMP -> stomp();
            default -> { }
        }
    }

    private void stomp() {
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        double radius = 3 + scale();
        List<LivingEntity> hit = server.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius, 2, radius),
                e -> e != this && e.isAlive() && !isAlly(e));
        for (LivingEntity e : hit) {
            com.noirm.combat.CombatSystem.techniqueHurt(e, damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.6f);
            Vec3 away = e.position().subtract(position()).normalize().scale(1.4);
            e.push(away.x, 0.6, away.z);
        }
        server.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.2, getZ(), 4, radius * 0.4, 0.1, radius * 0.4, 0);
        server.playSound(null, blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 1.2f, 0.6f);
    }

    /** Its summoner, its summoner's other summons and clones, and anything tame to the same owner. */
    public boolean isAlly(Entity e) {
        if (e == null) {
            return false;
        }
        if (isOwnedBy(e)) {
            return true;
        }
        if (e instanceof TamableAnimal tame && getOwnerUUID() != null && getOwnerUUID().equals(tame.getOwnerUUID())) {
            return true;
        }
        return e instanceof com.noirm.entity.ShadowClone clone && getOwner() instanceof Player p && clone.isOwnedBy(p);
    }

    private double reachSqr(LivingEntity target) {
        double reach = getBbWidth() * 0.5 + target.getBbWidth() * 0.5 + 1.2 + scale() * 0.6;
        return reach * reach;
    }

    /** Whether its mood lets it fight (a sulking partner sits it out). */
    public boolean willingToFight() {
        return kind() != Kind.PARTNER || mood() != MOOD_SULKING;
    }

    /** Whether it'll spit oil on its own when its summoner casts fire (the combo). */
    public boolean willingToCombo() {
        return kind() != Kind.PARTNER || mood() >= MOOD_CONTENT;
    }

    /** Spits oil at {@code target} now (the summoner's fire combo; no wind-up wait beyond the spit's own). */
    public boolean spitAt(LivingEntity target) {
        if (target == null || pending != ACT_NONE || !willingToCombo()) {
            return false;
        }
        windUp(ACT_SPIT, target, 4);
        nextSpit = level().getGameTime() + SPIT_COOLDOWN / 2;
        return true;
    }

    /** Approach, lash with the tongue in reach, spit oil at range, stomp if it's the chief. */
    private final class FightGoal extends Goal {
        FightGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = getTarget();
            return t != null && t.isAlive() && !kind().elder() && kind() != Kind.WILD && willingToFight() && !isAlly(t);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }

        @Override
        public void tick() {
            LivingEntity t = getTarget();
            if (t == null) {
                return;
            }
            getLookControl().setLookAt(t, 30f, 30f);
            long now = level().getGameTime();
            if (pending != ACT_NONE) {
                return;
            }
            double d = distanceToSqr(t);
            if (kind() == Kind.CHIEF && now >= nextStomp && d < Math.pow(4 + scale(), 2)) {
                nextStomp = now + STOMP_COOLDOWN;
                windUp(ACT_STOMP, t, STOMP_WINDUP);
                return;
            }
            if (d <= reachSqr(t)) {
                if (now >= nextTongue) {
                    nextTongue = now + TONGUE_COOLDOWN;
                    windUp(ACT_TONGUE, t, TONGUE_WINDUP);
                }
                getNavigation().stop();
                return;
            }
            if (now >= nextSpit && d > 16 && d < 196 && kind() != Kind.MESSENGER && hasLineOfSight(t)) {
                nextSpit = now + SPIT_COOLDOWN;
                windUp(ACT_SPIT, t, SPIT_WINDUP);
                return;
            }
            if (tickCount % 10 == 0) {
                getNavigation().moveTo(t, 1.3);
            }
        }
    }

    // ================================================================ damage

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (kind().elder() && !(source.getEntity() instanceof Player p && p.getAbilities().instabuild)) {
            return false; // the elders are sages: nobody lays a hand on them
        }
        if (isOwnedBy(source.getEntity()) && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (kind() == Kind.PARTNER && source.getEntity() instanceof ServerPlayer owner) {
                Summons.changeMood(owner, -15f);
            }
            return false; // your own toad won't take your stray blows (it sulks instead)
        }
        if (kind() == Kind.PARTNER && !level().isClientSide() && getHealth() - amount <= 1f) {
            Summons.knockOut(this);
            return true;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource source) {
        if (kind().summoned() && level() instanceof ServerLevel) {
            super.die(source);
            poof();
            return;
        }
        super.die(source);
    }

    @Override
    public int getExperienceReward() {
        return kind() == Kind.WILD ? 1 : 0;
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        // no loot from toads
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        return super.doHurtTarget(target);
    }

    // ================================================================ talking to it

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (level().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer sp)) {
            return InteractionResult.PASS;
        }
        if (kind().elder()) {
            com.noirm.jiraiya.ToadSage.talkToElder(sp, this);
            return InteractionResult.CONSUME;
        }
        if (kind() == Kind.PARTNER && isOwnedBy(player)) {
            ItemStack held = player.getItemInHand(hand);
            if (Summons.isToadFood(held)) {
                Summons.feed(sp, this, held);
            } else if (player.isShiftKeyDown() && held.isEmpty()) {
                Summons.praise(sp, this);
            } else {
                Summons.status(sp, this);
            }
            return InteractionResult.CONSUME;
        }
        if (kind() == Kind.WILD && player.getItemInHand(hand).is(Items.SPIDER_EYE)) {
            player.getItemInHand(hand).shrink(player.getAbilities().instabuild ? 0 : 1);
            playAction(ACT_CROAK);
            playSound(SoundEvents.FROG_EAT, 1f, 0.8f);
            player.displayClientMessage(Component.translatable("message.noirm.toad.wild_fed").withStyle(ChatFormatting.GREEN), true);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false; // no breeding
    }

    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        return null;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return kind().elder() ? null : SoundEvents.FROG_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.FROG_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.FROG_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() / Math.max(0.5f, (float) Math.sqrt(scale()));
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions dims) {
        return dims.height * 0.75f;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false; // toads land on their feet
    }

    /** Hops: a toad doesn't walk, it jumps (a small leap whenever it moves on the ground). */
    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide() && kind().summoned() && !kind().elder() && !isVehicle() && getTarget() == null
                && getOwner() instanceof net.minecraft.world.entity.player.Player owner) {
            com.noirm.movement.NinjaRun.escort(this, owner, 4);
        }
        if (!level().isClientSide() && onGround() && !kind().elder() && getNavigation().isInProgress() && tickCount % 12 == 0) {
            Vec3 m = getDeltaMovement();
            setDeltaMovement(m.x * 1.6, 0.32 + 0.04 * scale(), m.z * 1.6);
        }
    }

    // ================================================================ saving

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Kind", kind().id());
        tag.putInt("ToadLevel", toadLevel());
        tag.putLong("Expires", expiresAt);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Kind")) {
            entityData.set(KIND, (byte) Kind.of(tag.getString("Kind")).ordinal());
        }
        entityData.set(LEVEL, Math.max(1, tag.getInt("ToadLevel")));
        expiresAt = tag.getLong("Expires");
        applyStats();
    }

    /** All toads in {@code box}. */
    public static List<Toad> around(Level level, AABB box) {
        return level.getEntitiesOfClass(Toad.class, box);
    }
}
