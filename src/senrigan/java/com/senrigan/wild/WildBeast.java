package com.senrigan.wild;

import com.senrigan.SenriganSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WallClimberNavigation;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/**
 * One of the new land's animals ({@link WildKind}). What sets them apart from vanilla's is that they have a day: they feed,
 * lie down, groom each other, sleep at their hours and wake when somebody comes running. What it is doing is one number
 * ({@link #act}) with the tick it began, which the client turns into a body ({@code client.wild.WildRig}).
 */
public class WildBeast extends Animal {
    public static final byte STAND = 0, EAT = 1, SIT = 2, SLEEP = 3, GROOM = 4, PLAY = 5, DEAD = 6, CLING = 7, WARN = 8, CHARGE = 9, BITE = 10, YAWN = 11;

    private static final EntityDataAccessor<Byte> ACT = SynchedEntityData.defineId(WildBeast.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> SINCE = SynchedEntityData.defineId(WildBeast.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> CLIMBS = SynchedEntityData.defineId(WildBeast.class, EntityDataSerializers.BOOLEAN);

    private final WildKind kind;
    /** Game time it was last hurt or frightened, and when a monkey will trade again. */
    private long alarmed = -10000, trades;

    public WildBeast(EntityType<? extends WildBeast> type, Level level, WildKind kind) {
        super(type, level);
        this.kind = kind;
        setMaxUpStep(1);
        if (wades()) {
            setPathfindingMalus(BlockPathTypes.WATER, 0);
            moveControl = new SmoothSwimmingMoveControl(this, 85, 10, .12f, 1f, false);
        }
        if (kind == WildKind.GIANT_CENTIPEDE) {
            xpReward = 12;
        }
        if (level != null && !level.isClientSide) {
            goals();
        }
    }

    public static AttributeSupplier.Builder attributes(WildKind kind) {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, kind.health).add(Attributes.MOVEMENT_SPEED, kind.pace)
                .add(Attributes.ATTACK_DAMAGE, kind.attack).add(Attributes.ARMOR, kind.armour).add(Attributes.FOLLOW_RANGE, 24)
                .add(Attributes.KNOCKBACK_RESISTANCE, kind.health > 50 ? .8 : kind == WildKind.BOAR ? .35 : 0).add(Attributes.ATTACK_KNOCKBACK, kind == WildKind.BOAR ? 1.2 : .3);
    }

    public WildKind kind() {
        return kind;
    }

    private boolean wades() {
        return kind == WildKind.GIANT_SALAMANDER;
    }

    private boolean fierce() {
        return kind == WildKind.GIANT_CENTIPEDE;
    }

    // ------------------------------------------------------------------ what it does

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(ACT, STAND);
        entityData.define(SINCE, 0);
        entityData.define(CLIMBS, false);
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte("Act", act());
        tag.putLong("Trades", trades);
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // Only what it can wake from by itself is kept (a climber lets go).
        byte act = tag.getByte("Act");
        act(act == CLING && !isNoAi() ? STAND : act);
        if (act == CLING && !isNoAi()) {
            setNoGravity(false);
        }
        trades = tag.getLong("Trades");
    }

    public byte act() {
        return entityData.get(ACT);
    }

    /** The tick count (of the level) at which it began. */
    public int since() {
        return entityData.get(SINCE);
    }

    public void act(byte act) {
        if (act() != act) {
            entityData.set(ACT, act);
            entityData.set(SINCE, (int) level().getGameTime());
        }
    }

    public boolean still() {
        byte a = act();
        return a != STAND && a != CHARGE && a != BITE;
    }

    /** Hurt, chased or startled a moment ago. */
    public boolean uneasy() {
        return level().getGameTime() - alarmed < 200 || getTarget() != null;
    }

    public void alarm() {
        alarmed = level().getGameTime();
        if (act() == SLEEP || act() == SIT || act() == EAT || act() == GROOM || act() == PLAY || act() == CLING) {
            act(STAND);
        }
    }

    private void goals() {
        if (!wades()) {
            goalSelector.addGoal(0, new FloatGoal(this));
        }
        switch (kind) {
            case BOAR -> {
                goalSelector.addGoal(1, new WildGoals.Charge(this));
                goalSelector.addGoal(1, new PanicGoal(this, 1.5) {
                    @Override
                    protected boolean shouldPanic() {
                        return isBaby() && super.shouldPanic();
                    }
                });
                targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers());
                targetSelector.addGoal(2, new WildGoals.Mother(this));
            }
            case TANUKI -> {
                goalSelector.addGoal(1, new WildGoals.PlayDead(this));
                goalSelector.addGoal(2, new PanicGoal(this, 1.7));
                goalSelector.addGoal(3, new WildGoals.Shy(this, 1.5));
            }
            case MONKEY -> {
                goalSelector.addGoal(1, new PanicGoal(this, 1.7));
                goalSelector.addGoal(4, new WildGoals.Bathe(this));
                goalSelector.addGoal(5, new WildGoals.Climb(this));
            }
            case GIANT_SALAMANDER -> {
                goalSelector.addGoal(2, new WildGoals.Bite(this, 1.6, 12));
                targetSelector.addGoal(1, new HurtByTargetGoal(this));
                targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, AbstractFish.class, 120, true, false, e -> !kind.sleepy(level().getDayTime())));
                targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Frog.class, 200, true, false, e -> !kind.sleepy(level().getDayTime())));
                goalSelector.addGoal(4, new WildGoals.Bathe(this));
            }
            case GIANT_CENTIPEDE -> {
                goalSelector.addGoal(2, new WildGoals.Bite(this, 1.25, 9));
                targetSelector.addGoal(1, new HurtByTargetGoal(this));
                targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 20, true, false, e -> bold(e)));
                targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Animal.class, 300, true, false, e -> !(e instanceof WildBeast w && w.fierce()) && !kind.sleepy(level().getDayTime())));
            }
        }
        if (!fierce()) {
            goalSelector.addGoal(3, new BreedGoal(this, 1));
            goalSelector.addGoal(4, new TemptGoal(this, 1.1, food(), kind == WildKind.TANUKI));
            goalSelector.addGoal(5, new FollowParentGoal(this, 1.15));
        }
        goalSelector.addGoal(6, new WildGoals.Day(this));
        if (kind == WildKind.BOAR || kind == WildKind.MONKEY) {
            goalSelector.addGoal(7, new WildGoals.Herd(this));
        }
        goalSelector.addGoal(8, wades() ? new RandomStrollGoal(this, 1, 140) : new WaterAvoidingRandomStrollGoal(this, fierce() ? .8 : 1));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 8));
    }

    /** It hunts what walks in the dark: by night anywhere, by day only under the thick of the forest. */
    private boolean bold(LivingEntity prey) {
        return !kind.sleepy(level().getDayTime()) || level().getBrightness(LightLayer.SKY, prey.blockPosition()) < 8 || prey.distanceToSqr(this) < 25;
    }

    private Ingredient food() {
        return switch (kind) {
            case BOAR -> Ingredient.of(Items.CARROT, Items.POTATO, Items.BEETROOT, Items.APPLE, Items.BROWN_MUSHROOM);
            case TANUKI -> Ingredient.of(Items.SWEET_BERRIES, Items.COD, Items.CHICKEN, Items.APPLE);
            case MONKEY -> Ingredient.of(Items.APPLE, Items.SWEET_BERRIES, Items.MELON_SLICE, Items.GLOW_BERRIES, Items.CARROT);
            default -> Ingredient.of(Items.COD, Items.SALMON, Items.TROPICAL_FISH);
        };
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return !fierce() && food().test(stack);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        // (Called before the kind is set.)
        EntityType<?> t = getType();
        if (t == WildRegistry.GIANT_SALAMANDER.get()) {
            return new AmphibiousPathNavigation(this, level);
        }
        return t == WildRegistry.GIANT_CENTIPEDE.get() ? new WallClimberNavigation(this, level) : super.createNavigation(level);
    }

    // ------------------------------------------------------------------ every tick

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        if (fierce()) {
            entityData.set(CLIMBS, horizontalCollision);
        }
        byte a = act();
        if (a == BITE && level().getGameTime() - since() > 12 || a == YAWN && level().getGameTime() - since() > 60) {
            act(STAND);
        }
        if (tickCount % 10 == 0 && still() && a != DEAD && a != WARN) {
            // Somebody running up, or a fight, wakes everything.
            Player near = level().getNearestPlayer(this, a == SLEEP ? 5 : 7);
            if (near != null && !near.isSpectator() && !near.isCreative() && near.isSprinting() && !near.isShiftKeyDown()) {
                alarm();
            }
        }
        if (a == EAT && kind == WildKind.BOAR && tickCount % 7 == 0 && level() instanceof ServerLevel server) {
            BlockState under = level().getBlockState(getOnPos());
            if (!under.isAir()) {
                Vec3 nose = position().add(calculateViewVector(0, yBodyRot).scale(getBbWidth() * .9));
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, under), nose.x, getY() + .1, nose.z, 4, .15, .05, .15, .05);
            }
        }
    }

    @Override
    public boolean onClimbable() {
        return fierce() && entityData.get(CLIMBS) || super.onClimbable();
    }

    @Override
    public void travel(Vec3 way) {
        if (wades() && isControlledByLocalInstance() && isInWater()) {
            moveRelative(getSpeed(), way);
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(.86).add(0, getTarget() == null ? -.004 : 0, 0));
        } else {
            super.travel(way);
        }
    }

    @Override
    public boolean canBreatheUnderwater() {
        return wades();
    }

    @Override
    public boolean isPushedByFluid() {
        return !wades();
    }

    @Override
    public MobType getMobType() {
        return fierce() ? MobType.ARTHROPOD : super.getMobType();
    }

    @Override
    public boolean causeFallDamage(float far, float much, DamageSource source) {
        return kind != WildKind.MONKEY && !fierce() && super.causeFallDamage(far, much, source);
    }

    @Override
    public boolean hurt(DamageSource source, float much) {
        boolean was = act() == DEAD;
        boolean hurt = super.hurt(source, much);
        if (hurt && !level().isClientSide) {
            alarm();
            for (WildBeast other : level().getEntitiesOfClass(WildBeast.class, getBoundingBox().inflate(12), o -> o != this && o.kind == kind)) {
                other.alarm();
            }
            if (kind == WildKind.TANUKI && !was && isAlive() && random.nextInt(3) > 0) {
                act(DEAD);
                playSound(SenriganSounds.TANUKI_FLOP.get(), 1, getVoicePitch());
                for (Mob mob : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(16), m -> m.getTarget() == this)) {
                    mob.setTarget(null);
                }
            }
        }
        return hurt;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        act(BITE);
        boolean hit = super.doHurtTarget(target);
        if (hit && fierce() && target instanceof LivingEntity living) {
            living.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0), this);
        }
        return hit;
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        return act() != DEAD && super.canBeSeenAsEnemy();
    }

    // ------------------------------------------------------------------ a monkey's trade

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (kind == WildKind.MONKEY && !isBaby() && isFood(stack) && !uneasy() && level().getGameTime() >= trades) {
            if (level() instanceof ServerLevel server) {
                usePlayerItem(player, hand, stack);
                trades = level().getGameTime() + 3600 + random.nextInt(2400);
                act(SIT);
                lookAt(player, 90, 90);
                playSound(SenriganSounds.MONKEY_COO.get(), 1, getVoicePitch());
                server.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY(1), getZ(), 5, .3, .2, .3, 0);
                var table = server.getServer().getLootData().getLootTable(com.senrigan.Senrigan.id("gameplay/monkey_gift"));
                for (ItemStack gift : table.getRandomItems(new LootParams.Builder(server).withParameter(LootContextParams.ORIGIN, position())
                        .withParameter(LootContextParams.THIS_ENTITY, this).create(LootContextParamSets.GIFT))) {
                    net.minecraft.world.entity.ai.behavior.BehaviorUtils.throwItem(this, gift, player.position().add(0, 1, 0));
                }
                if (player instanceof ServerPlayer) {
                    player.displayClientMessage(net.minecraft.network.chat.Component.translatable("senrigan.monkey.trade"), true);
                }
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    // ------------------------------------------------------------------ young, size, spawning

    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        return (AgeableMob) getType().create(level);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, SpawnGroupData group, net.minecraft.nbt.CompoundTag tag) {
        // A herd comes with its young.
        return super.finalizeSpawn(level, difficulty, reason, group == null ? new AgeableMobGroupData(fierce() || wades() ? 0 : kind == WildKind.BOAR ? .4f : .25f) : group, tag);
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions size) {
        return size.height * (kind == WildKind.MONKEY ? .85f : .7f);
    }

    /** Land animals like vanilla's, salamanders in shallow water, centipedes in the dark. */
    public static boolean spawns(EntityType<? extends WildBeast> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (type == WildRegistry.GIANT_CENTIPEDE.get()) {
            return level.getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL && Mob.checkMobSpawnRules(type, level, reason, pos, random)
                    && (Monster.isDarkEnoughToSpawn(level, pos, random) || level.getBrightness(LightLayer.SKY, pos) < 6 && level.getBrightness(LightLayer.BLOCK, pos) == 0);
        }
        if (type == WildRegistry.GIANT_SALAMANDER.get()) {
            return level.getFluidState(pos).is(FluidTags.WATER) || level.getFluidState(pos.below()).is(FluidTags.WATER) || Animal.checkAnimalSpawnRules(type, level, reason, pos, random);
        }
        return level.getBlockState(pos.below()).isValidSpawn(level, pos.below(), type) && level.getRawBrightness(pos, 0) > 7;
    }

    @Override
    public float getWalkTargetValue(BlockPos pos, LevelReader level) {
        return wades() ? level.getFluidState(pos).is(FluidTags.WATER) ? 6 : 0 : fierce() ? -level.getPathfindingCostFromLightLevels(pos) : super.getWalkTargetValue(pos, level);
    }

    @Override
    public boolean removeWhenFarAway(double far) {
        return fierce() && !hasCustomName();
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return fierce();
    }

    // ------------------------------------------------------------------ voices

    @Override
    protected SoundEvent getAmbientSound() {
        if (act() == SLEEP || act() == DEAD) {
            return null;
        }
        return switch (kind) {
            case BOAR -> SoundEvents.PIG_AMBIENT;
            case TANUKI -> SoundEvents.FOX_SNIFF;
            case MONKEY -> SenriganSounds.MONKEY_COO.get();
            case GIANT_SALAMANDER -> SoundEvents.FROG_AMBIENT;
            case GIANT_CENTIPEDE -> SoundEvents.SPIDER_AMBIENT;
        };
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return switch (kind) {
            case BOAR -> SoundEvents.HOGLIN_HURT;
            case TANUKI -> SoundEvents.FOX_HURT;
            case MONKEY -> SenriganSounds.MONKEY_CRY.get();
            case GIANT_SALAMANDER -> SoundEvents.FROG_HURT;
            case GIANT_CENTIPEDE -> SoundEvents.SPIDER_HURT;
        };
    }

    @Override
    protected SoundEvent getDeathSound() {
        return switch (kind) {
            case BOAR -> SoundEvents.PIG_DEATH;
            case TANUKI -> SoundEvents.FOX_DEATH;
            case MONKEY -> SenriganSounds.MONKEY_CRY.get();
            case GIANT_SALAMANDER -> SoundEvents.FROG_DEATH;
            case GIANT_CENTIPEDE -> SoundEvents.SPIDER_DEATH;
        };
    }

    @Override
    public float getVoicePitch() {
        float p = super.getVoicePitch();
        return switch (kind) {
            case BOAR -> p * .68f;
            case TANUKI -> p * 1.1f;
            case MONKEY -> p;
            case GIANT_SALAMANDER -> p * .42f;
            case GIANT_CENTIPEDE -> p * .55f;
        };
    }

    @Override
    public int getAmbientSoundInterval() {
        return kind == WildKind.MONKEY ? 260 : 200;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        if (fierce()) {
            playSound(SoundEvents.SILVERFISH_STEP, .35f, .6f);
        } else {
            super.playStepSound(pos, state);
        }
    }
}
