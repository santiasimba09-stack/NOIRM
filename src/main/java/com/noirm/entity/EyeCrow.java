package com.noirm.entity;

import com.noirm.ally.Crew;
import com.noirm.clanlife.NakaHall;
import com.noirm.combat.CombatSystem;
import com.noirm.config.NoirmConfig;
import com.noirm.dojutsu.EyeArtPackets;
import com.noirm.dojutsu.Mangekyo;
import com.noirm.dojutsu.MangekyoAbilities;
import com.noirm.dojutsu.MangekyoAbility;
import com.noirm.dojutsu.MangekyoTransplant.EyeInfo;
import com.noirm.dojutsu.Sharingan;
import com.noirm.genjutsu.GazePower;
import com.noirm.genjutsu.GenjutsuMinds;
import com.noirm.genjutsu.PlantedThought;
import com.noirm.heart.Asks;
import com.noirm.network.NoirmNetwork;
import com.noirm.registry.NoirmEntities;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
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
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * A real crow with somebody's eye in its head (docs/WAVE_BOTH_EYES.md). You give it a Sharingan or a Mangekyō and tell it when
 * to look: when you are about to fall, or when an enemy comes to the place it guards. It sits near you, follows you from perch
 * to perch, and when the moment comes it looks once, and the eye has to rest. It can be killed; the eye drops.
 */
public class EyeCrow extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> FLYING = SynchedEntityData.defineId(EyeCrow.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> RESTS = SynchedEntityData.defineId(EyeCrow.class, EntityDataSerializers.BOOLEAN);
    private static final byte CAW = 71;
    /** You are "about to fall" under this share of your health; how far a guarded place reaches. */
    public static final float IN_NEED = 0.35f;
    public static final double GUARDS = 12, STAYS = 11, LOST = 44;
    /** What the look costs the eye: a plain Sharingan minutes, a Mangekyō a day; Kotoamatsukami its own long rest. */
    public static final int PLAIN_REST = 20 * 60 * 3, MANGEKYO_REST = 24000;
    /** Ticks of genjutsu: per tomoe, and from a Mangekyō. */
    public static final int PER_TOMOE = 50, MANGEKYO_DREAM = 260;
    private static final String MINE = "NoirmEyeCrow";

    private UUID owner;
    private EyeInfo eye;
    /** The place it guards, or null: it stays with its owner. */
    private BlockPos post;
    /** The day time from which the eye can look again. */
    private long restsUntil;
    private Vec3 seat;
    private int sits;
    /** Game tests' players aren't in the server's list. */
    public ServerPlayer testOwner;
    public int cawAt = -100;

    public EyeCrow(EntityType<? extends EyeCrow> type, Level level) {
        super(type, level);
        setNoGravity(true);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 14).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FOLLOW_RANGE, 32);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(FLYING, false);
        entityData.define(RESTS, false);
    }

    public boolean isAirborne() {
        return entityData.get(FLYING);
    }

    /** The eye has looked and is dark for now. */
    public boolean eyeRests() {
        return entityData.get(RESTS);
    }

    public UUID owner() {
        return owner;
    }

    public BlockPos post() {
        return post;
    }

    public void entrust(UUID owner, EyeInfo eye, BlockPos post) {
        this.owner = owner;
        this.eye = eye;
        this.post = post;
        seat = null;
    }

    // ================================================================ giving it an eye

    private static CompoundTag kept(Player player) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG)) {
            data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return data.getCompound(Player.PERSISTED_NBT_TAG);
    }

    public static boolean has(Player player) {
        return kept(player).contains(MINE);
    }

    /** {@code player} holds out an eye: a crow comes down for it. False when none does. */
    public static boolean call(ServerPlayer player, ItemStack stack) {
        EyeInfo eye = EyeInfo.of(stack);
        if (eye == null) {
            return false;
        }
        if (Sharingan.activeStage(player) < Sharingan.COPY_STAGE) {
            player.displayClientMessage(Component.translatable("crow.noirm.needs_eyes"), true);
            return false;
        }
        CompoundTag kept = kept(player);
        if (kept.contains(MINE)) {
            BlockPos at = BlockPos.of(kept.getCompound(MINE).getLong("At"));
            player.displayClientMessage(Component.translatable("crow.noirm.has_one", at.getX(), at.getZ()), true);
            return false;
        }
        Asks.ask(player, Asks.Mood.DARK, Component.translatable("crow.noirm.title"), List.of(Component.translatable("crow.noirm.ask.1"), Component.translatable("crow.noirm.ask.2")),
                List.of(Component.translatable("crow.noirm.stay"), Component.translatable("crow.noirm.guard"), Component.translatable("clan.noirm.not_now")), answer -> {
                    if ((answer == 0 || answer == 1) && !stack.isEmpty() && EyeInfo.of(stack) != null) {
                        EyeInfo given = EyeInfo.of(stack);
                        stack.shrink(1);
                        EyeCrow crow = fly(player, given, answer == 1 ? player.blockPosition() : null);
                        if (crow != null) {
                            crow.caw();
                        }
                    }
                });
        return true;
    }

    /** One comes out of the sky for {@code eye}. */
    public static EyeCrow fly(ServerPlayer player, EyeInfo eye, BlockPos post) {
        ServerLevel level = player.serverLevel();
        EyeCrow crow = NoirmEntities.EYE_CROW.get().create(level);
        if (crow == null) {
            return null;
        }
        Vec3 from = player.getEyePosition().add(player.getLookAngle().multiply(6, 0, 6)).add(0, 5, 0);
        crow.moveTo(from.x, from.y, from.z, player.getYRot() + 180, 0);
        crow.entrust(player.getUUID(), eye, post);
        level.addFreshEntity(crow);
        crow.remember(player);
        return crow;
    }

    private void remember(Player player) {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", getUUID());
        tag.putLong("At", blockPosition().asLong());
        kept(player).put(MINE, tag);
    }

    private ServerPlayer ownerHere() {
        if (owner == null || !(level() instanceof ServerLevel level)) {
            return null;
        }
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(owner);
        return p != null && p.level() == level ? p : testOwner != null && testOwner.getUUID().equals(owner) ? testOwner : null;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !player.getUUID().equals(level().isClientSide() ? player.getUUID() : owner)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer sp) {
            long left = Math.max(0, restsUntil - level().getDayTime());
            Component state = left <= 0 ? Component.translatable("crow.noirm.ready") : Component.translatable("crow.noirm.rests", com.noirm.genjutsu.Gaze.howLong(left));
            Asks.ask(sp, Asks.Mood.DARK, Component.translatable("crow.noirm.title"), List.of(state, Component.translatable(post == null ? "crow.noirm.with_you" : "crow.noirm.on_post")),
                    List.of(Component.translatable("crow.noirm.stay"), Component.translatable("crow.noirm.guard"), Component.translatable("crow.noirm.give_back"), Component.translatable("crow.noirm.fly_on")), answer -> {
                        if (!isAlive()) {
                            return;
                        }
                        if (answer == 0 || answer == 1) {
                            post = answer == 0 ? null : sp.blockPosition();
                            seat = null;
                            caw();
                        } else if (answer == 2) {
                            sp.getInventory().placeItemBackInInventory(eye.toStack());
                            kept(sp).remove(MINE);
                            burst();
                            discard();
                        }
                    });
        }
        return InteractionResult.sidedSuccess(level().isClientSide());
    }

    // ================================================================ from perch to perch

    @Override
    public void aiStep() {
        super.aiStep();
        if (!(level() instanceof ServerLevel level) || isNoAi()) {
            return;
        }
        ServerPlayer mine = ownerHere();
        Vec3 home = post != null ? Vec3.atBottomCenterOf(post) : mine != null ? mine.position() : position();
        double away = position().distanceTo(home);
        if (post == null && mine != null && away > LOST) {
            Vec3 behind = mine.position().subtract(mine.getLookAngle().multiply(9, 0, 9)).add(0, 6, 0);
            teleportTo(behind.x, behind.y, behind.z);
            seat = null;
        }
        if (seat != null && (seat.distanceTo(home) > STAYS || !isAirborne() && --sits <= 0 || tickCount % 20 == 0 && !solid(level, BlockPos.containing(seat.add(0, -0.3, 0))))) {
            seat = null;
        }
        if (seat == null) {
            seat = perch(level, home);
            sits = 500 + random.nextInt(900);
        }
        glide();
        if (tickCount % 10 == 3) {
            entityData.set(RESTS, restsUntil > level.getDayTime());
            if (restsUntil > level.getDayTime() && NakaHall.hallAt(level, blockPosition()) != null) {
                restsUntil -= 10; // the hall under the shrine is where eyes rest
            }
            if (mine != null && tickCount % 100 == 3) {
                remember(mine);
            }
            if (mine != null && restsUntil <= level.getDayTime()) {
                LivingEntity foe = foe(level, mine);
                if (foe != null) {
                    look(level, mine, foe);
                }
            }
        }
        if (!isAirborne() && random.nextInt(900) == 0) {
            caw();
        }
    }

    private static boolean solid(ServerLevel level, BlockPos p) {
        return !level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }

    /** Somewhere to sit round {@code home}: better a little above it than on the ground. */
    private Vec3 perch(ServerLevel level, Vec3 home) {
        Vec3 best = null;
        double most = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < 36; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = 2.2 + random.nextDouble() * 5;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(Mth.floor(home.x + Math.cos(a) * r), Mth.floor(home.y) + 6, Mth.floor(home.z + Math.sin(a) * r));
            for (int down = 0; down < 10; down++, p.move(0, -1, 0)) {
                if (solid(level, p) && !solid(level, p.above())) {
                    double top = p.getY() + Math.min(1.5, level.getBlockState(p).getCollisionShape(level, p).max(net.minecraft.core.Direction.Axis.Y)), high = top - home.y;
                    double good = (high > 0.8 ? 3 - Math.abs(high - 2) * 0.4 : 0) - r * 0.15 + random.nextDouble();
                    if (level.getFluidState(p.above()).isEmpty() && good > most) {
                        most = good;
                        best = new Vec3(p.getX() + 0.5, top, p.getZ() + 0.5);
                    }
                    break;
                }
            }
        }
        return best == null ? home.add(0, 2.5, 0) : best;
    }

    private void glide() {
        Vec3 to = seat.subtract(position());
        double far = to.length();
        if (far < 0.35) {
            if (isAirborne()) {
                entityData.set(FLYING, false);
                playSound(SoundEvents.PHANTOM_FLAP, 0.25f, 1.9f);
            }
            setPos(seat.x, seat.y, seat.z);
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        if (!isAirborne()) {
            entityData.set(FLYING, true);
            playSound(SoundEvents.PHANTOM_FLAP, 0.3f, 1.8f);
        }
        double speed = Mth.clamp(far * 0.14, 0.1, 0.62);
        Vec3 want = to.normalize().add(0, far > 5 ? 0.28 : 0, 0).normalize().scale(speed);
        Vec3 v = getDeltaMovement().lerp(want, far < 2 ? 0.45 : 0.16);
        noPhysics = far < 40; // a crow finds its way through leaves
        setDeltaMovement(v);
        setPos(position().add(v));
        if (v.horizontalDistanceSqr() > 1e-4) {
            float yaw = (float) (Mth.atan2(v.z, v.x) * Mth.RAD_TO_DEG) - 90f;
            setYRot(Mth.approachDegrees(getYRot(), yaw, 16f));
            yBodyRot = yHeadRot = getYRot();
        }
    }

    @Override
    public void travel(Vec3 input) {
        // it moves itself (glide)
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {}

    @Override
    public boolean isPushable() {
        return false;
    }

    // ================================================================ the moment it was told to wait for

    /** Who it should look at now, or null. */
    public LivingEntity foe(ServerLevel level, ServerPlayer mine) {
        if (post == null) {
            LivingEntity by = mine.getLastHurtByMob();
            boolean need = mine.isAlive() && mine.getHealth() <= mine.getMaxHealth() * IN_NEED && by != null && mine.tickCount - mine.getLastHurtByMobTimestamp() < 100;
            return need && fair(mine, by) && by.distanceTo(mine) < 24 ? by : null;
        }
        return level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(post).inflate(GUARDS), e -> fair(mine, e)
                        && (e instanceof Enemy && !(e instanceof SparringNinja) || e instanceof Mob m && m.getTarget() != null && Crew.sameSide(mine, m.getTarget()) || e == mine.getLastHurtByMob()))
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(this))).orElse(null);
    }

    private boolean fair(ServerPlayer mine, LivingEntity one) {
        return one != null && one != mine && one.isAlive() && !Crew.sameSide(mine, one) && !(one instanceof Player p && (p.isCreative() || p.isSpectator())) && !(one instanceof EyeCrow)
                && !GenjutsuMinds.inScene(one);
    }

    /** It looks: whatever the eye can do, once. */
    public void look(ServerLevel level, ServerPlayer mine, LivingEntity foe) {
        boolean koto = eye.left() == MangekyoAbility.KOTOAMATSUKAMI || eye.right() == MangekyoAbility.KOTOAMATSUKAMI, strong = GazePower.fortress(foe);
        caw();
        NoirmNetwork.sendNear(level, foe.position(), 48, new EyeArtPackets.Crows(position().add(0, 0.3, 0), foe.getEyePosition(), 22));
        level.playSound(null, foe.blockPosition(), NoirmSounds.GENJUTSU_CROWS.get(), SoundSource.PLAYERS, 1.2f, 1f);
        Vfx.burst(level, Vfx.glow(0xFF4030, 0x600008, 0.35f, 0.05f, 14), position().add(0, 0.4, 0), 4, 0.05, 0.01);
        long rest;
        String how;
        if (koto && !strong && (foe instanceof Mob || foe instanceof ServerPlayer && NoirmConfig.KOTO_PLAYERS.get())) {
            if (foe instanceof Mob mob) {
                MangekyoAbilities.rewrite(mob, mine);
            } else {
                PlantedThought.plant((ServerPlayer) foe, mine, PlantedThought.Rule.MERCY, null);
            }
            rest = NoirmConfig.KOTO_REST_DAYS.get() * 24000L;
            how = "koto";
        } else {
            int ticks = eye.mangekyo() ? MANGEKYO_DREAM : PER_TOMOE * eye.stage() + 40;
            ticks = strong ? ticks / 4 : foe instanceof Player p && Mangekyo.isActive(p) ? ticks / 3 : ticks;
            GenjutsuMinds.enterScene(mine, foe, com.noirm.Noirm.id("sharingan_crows"), ticks, null);
            CombatSystem.stun(foe, Math.min(60, ticks));
            rest = eye.mangekyo() ? MANGEKYO_REST : PLAIN_REST;
            how = "dream";
        }
        restsUntil = level.getDayTime() + rest;
        entityData.set(RESTS, true);
        mine.displayClientMessage(Component.translatable("crow.noirm.looked." + how, foe.getDisplayName()).withStyle(ChatFormatting.DARK_RED), true);
    }

    // ================================================================ its body

    public void caw() {
        if (level() instanceof ServerLevel level) {
            level.broadcastEntityEvent(this, CAW);
            playSound(SoundEvents.PARROT_IMITATE_PHANTOM, 0.5f, 0.62f + random.nextFloat() * 0.1f);
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == CAW) {
            cawAt = tickCount;
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() != null && owner != null && (source.getEntity().getUUID().equals(owner) || source.getEntity() instanceof LivingEntity one && Crew.sideOf(one).equals(owner))) {
            return false;
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && isAlive()) {
            seat = null; // off, somewhere else
        }
        return hurt;
    }

    private void burst() {
        if (level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.smoke(0x14141C, 0.3f, 24), position().add(0, 0.3, 0), 16, 0.2, 0.06);
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel level) {
            burst();
            if (eye != null) {
                spawnAtLocation(eye.toStack(), 0.2f);
            }
            ServerPlayer mine = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
            if (mine != null) {
                kept(mine).remove(MINE);
                mine.sendSystemMessage(Component.translatable("crow.noirm.died", blockPosition().getX(), blockPosition().getY(), blockPosition().getZ()).withStyle(ChatFormatting.RED));
            }
        }
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PARROT_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PARROT_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.6f;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
        if (eye != null) {
            tag.put("Eye", eye.save());
        }
        if (post != null) {
            tag.putLong("Post", post.asLong());
        }
        tag.putLong("RestsUntil", restsUntil);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        eye = tag.contains("Eye") ? EyeInfo.load(tag.getCompound("Eye")) : null;
        post = tag.contains("Post") ? BlockPos.of(tag.getLong("Post")) : null;
        restsUntil = tag.getLong("RestsUntil");
    }
}
