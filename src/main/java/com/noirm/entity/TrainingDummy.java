package com.noirm.entity;

import com.noirm.combat.CombatSystem;
import com.noirm.registry.NoirmItems;
import com.noirm.training.TrainingSystem;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * A straw training dummy. It never fights back, never dies (it patches itself up when beaten
 * down) and stays where it was placed. Hitting it trains taijutsu up to
 * {@link TrainingSystem#DRILL_CAP}, and it shows your combo and its damage above the hotbar.
 * Crouch and punch it outside combat mode to pick it back up.
 */
public class TrainingDummy extends Mob {
    /** What it is made of, how far it hardens the hands of who trains on it, and how much it bites them. */
    public enum Stuff {
        STRAW(25, 0f, "post"), WOOD(70, 14f, "post"), STONE(130, 55f, "post"), IRON(200, 110f, "post"), MAN(60, 10f, "wooden_man"), PUPPET(40, 6f, "post"), LOG(0, 0f, "dodge"),
        TARGET(0, 0f, "");

        /** Hands get this hard on it; below {@code bites} they bleed; {@code exercise}: what it is for. */
        public final int hardens;
        public final float bites;
        public final String exercise;

        Stuff(int hardens, float bites, String exercise) {
            this.hardens = hardens;
            this.bites = bites;
            this.exercise = exercise;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public ItemStack item() {
            return new ItemStack(this == STRAW ? NoirmItems.TRAINING_DUMMY.get() : NoirmItems.DUMMIES.get(this).get());
        }
    }

    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> STUFF =
            net.minecraft.network.syncher.SynchedEntityData.defineId(TrainingDummy.class, net.minecraft.network.syncher.EntityDataSerializers.INT);
    /** The puppet's turning: degrees a tick, and where it is; drawn by the client from {@link #spun}. */
    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> SPUN =
            net.minecraft.network.syncher.SynchedEntityData.defineId(TrainingDummy.class, net.minecraft.network.syncher.EntityDataSerializers.INT);
    /** Ticks between a blow on the puppet and its arm coming round. */
    public static final int ANSWERS = 11;
    private int answer = -1, spunBefore;
    public float turn, turnBefore, turning;

    /** Hits closer together than this (ticks) count as one combo. */
    public static final int COMBO_GAP = 30;

    private long lastHitTick = -100;
    private int combo;
    private float comboDamage;

    public TrainingDummy(EntityType<? extends TrainingDummy> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(STUFF, 0);
        entityData.define(SPUN, 0);
    }

    public Stuff stuff() {
        return Stuff.values()[Math.floorMod(entityData.get(STUFF), Stuff.values().length)];
    }

    public TrainingDummy madeOf(Stuff stuff) {
        entityData.set(STUFF, stuff.ordinal());
        return this;
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Stuff", stuff().key());
        if (slide != 0 && slideHome != null) {
            tag.putInt("Slide", slide);
            tag.putDouble("SlideX", slideHome.x);
            tag.putDouble("SlideZ", slideHome.z);
        }
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        for (Stuff s : Stuff.values()) {
            if (s.key().equals(tag.getString("Stuff"))) {
                madeOf(s);
            }
        }
        slide(tag.getInt("Slide"));
        if (slide != 0 && tag.contains("SlideX")) {
            slideHome = new net.minecraft.world.phys.Vec3(tag.getDouble("SlideX"), getY(), tag.getDouble("SlideZ"));
        }
    }

    /** With nothing in the hand: train on it. */
    @Override
    protected net.minecraft.world.InteractionResult mobInteract(Player player, net.minecraft.world.InteractionHand hand) {
        if (stuff() == Stuff.TARGET && hand == net.minecraft.world.InteractionHand.MAIN_HAND && player.getMainHandItem().isEmpty()) {
            if (player instanceof ServerPlayer p) {
                slide(slide + 1);
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.noirm.target.slide." + slide), true);
                playSound(SoundEvents.WOODEN_BUTTON_CLICK_ON, 0.8f, 0.8f + 0.2f * slide);
            }
            return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide());
        }
        if (hand != net.minecraft.world.InteractionHand.MAIN_HAND || !player.getMainHandItem().isEmpty() || stuff().exercise.isEmpty()) {
            return super.mobInteract(player, hand);
        }
        if (player instanceof ServerPlayer p) {
            com.noirm.workout.Posts.begin(p, this);
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide());
    }

    /** A target slides from side to side: 0 still, 1 slow, 2 fast (an empty hand changes it). */
    private int slide;
    private float slideAt;
    private net.minecraft.world.phys.Vec3 slideHome;

    public int sliding() {
        return slide;
    }

    public void slide(int how) {
        if (slideHome != null) {
            setPos(slideHome);
        }
        slide = how % 3;
        slideHome = slide == 0 ? null : position();
        slideAt = 0f;
    }

    private void slides() {
        if (slide == 0 || slideHome == null) {
            return;
        }
        slideAt += slide == 1 ? 0.045f : 0.1f;
        net.minecraft.world.phys.Vec3 side = net.minecraft.world.phys.Vec3.directionFromRotation(0, getYRot() + 90), to = slideHome.add(side.scale(2.4 * Math.sin(slideAt)));
        if (level().noCollision(this, getBoundingBox().move(to.subtract(position())))) {
            setPos(to.x, getY(), to.z);
        } else {
            slideAt = (float) Math.PI - slideAt; // back the way it came
        }
    }

    /** The puppet was struck: it turns, and its arm comes round. */
    public void answers() {
        if (stuff() == Stuff.PUPPET && !level().isClientSide()) {
            entityData.set(SPUN, entityData.get(SPUN) + 1);
            if (answer < 0) {
                answer = ANSWERS;
            }
        }
    }

    private void puppet() {
        if (level().isClientSide()) {
            if (spunBefore != entityData.get(SPUN)) {
                spunBefore = entityData.get(SPUN);
                turning = Math.min(46f, turning + 24f);
            }
            turnBefore = turn;
            turn += turning;
            turning *= 0.9f;
            if (turning < 0.6f) { // it comes to rest facing its front again
                turning = 0f;
                turn = net.minecraft.util.Mth.rotLerp(0.15f, turn, 0f);
            }
            return;
        }
        if (answer >= 0 && answer-- == 0) {
            playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.7f);
            for (net.minecraft.world.entity.LivingEntity e : level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, getBoundingBox().inflate(1.35, 0, 1.35),
                    e -> e != this && !(e instanceof TrainingDummy) && e.isAlive() && e.distanceToSqr(this) < 3.6)) {
                if (e.isCrouching() || e.getY() > getY() + 1.1) {
                    if (e instanceof ServerPlayer p) {
                        com.noirm.workout.Gains.work(p, "perception", 1.2f); // it went over them
                    }
                } else if (e.hurt(damageSources().mobAttack(this), 2f)) { // blow: its turning arms
                    e.knockback(0.45, getX() - e.getX(), getZ() - e.getZ());
                }
            }
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 100)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.MOVEMENT_SPEED, 0);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide() || isRemoved()) {
            return false;
        }
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, amount); // /kill and the void still work
        }
        if (source.getEntity() instanceof Player player && player.isShiftKeyDown() && !CombatSystem.isApplyingHit()) {
            pickUp(player);
            return false;
        }
        // Never dies: the hit can bring it down to 1 health at most, then it patches itself up.
        float capped = Math.min(amount, getHealth() - 1f);
        boolean hurt = super.hurt(source, Math.max(0f, capped));
        if (hurt && getHealth() <= getMaxHealth() * 0.25f) {
            setHealth(getMaxHealth());
        }
        if (hurt) {
            answers();
        }
        if (hurt && stuff() == Stuff.TARGET && source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile shot && source.getEntity() instanceof ServerPlayer player) {
            com.noirm.workout.Posts.target(player, this, shot);
        } else if (hurt && source.getEntity() instanceof ServerPlayer player) {
            if (player.getMainHandItem().isEmpty()) {
                com.noirm.workout.Posts.struck(player, stuff(), 0.35f);
            }
            showCombo(player, amount);
        }
        return hurt;
    }

    private void showCombo(ServerPlayer player, float damage) {
        long now = level().getGameTime();
        if (now - lastHitTick > COMBO_GAP) {
            combo = 0;
            comboDamage = 0;
        }
        lastHitTick = now;
        combo++;
        comboDamage += damage;
        Component text = Component.translatable("message.noirm.dummy.combo", combo,
                String.format(Locale.ROOT, "%.1f", comboDamage));
        player.displayClientMessage(text, true);
    }

    private void pickUp(Player player) {
        if (!player.getAbilities().instabuild) {
            spawnAtLocation(stuff().item());
        }
        playSound(SoundEvents.ARMOR_STAND_BREAK, 1f, 1f);
        discard();
    }

    /** How long ago it was last hit (ticks), for the wobble on the client. */
    public int ticksSinceHit() {
        return hurtTime;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (stuff() == Stuff.PUPPET) {
            puppet();
        }
        if (stuff() == Stuff.TARGET && !level().isClientSide()) {
            slides();
        }
        // Planted in the ground: no sliding, no launching.
        Vec3 motion = getDeltaMovement();
        setDeltaMovement(0, Math.min(0, motion.y), 0);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(net.minecraft.world.entity.Entity entity) {
    }

    @Override
    public void knockback(double strength, double x, double z) {
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return switch (stuff()) {
            case STONE -> SoundEvents.STONE_HIT;
            case IRON -> SoundEvents.COPPER_HIT;
            case WOOD, MAN, PUPPET, LOG -> SoundEvents.WOOD_HIT;
            default -> SoundEvents.ARMOR_STAND_HIT;
        };
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ARMOR_STAND_BREAK;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }
}
