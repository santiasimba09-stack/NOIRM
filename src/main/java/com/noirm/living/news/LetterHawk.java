package com.noirm.living.news;

import com.noirm.sound.NoirmSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The messenger hawk: a real bird. It cries far up, comes down round you in a wide turn, lands in front of you and waits there, turning its
 * head after you. Use it and the letter is in your hand; leave it standing long enough and it drops the letter at your feet. Then it
 * climbs away.
 */
public class LetterHawk extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> FLYING = SynchedEntityData.defineId(LetterHawk.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CARRIES = SynchedEntityData.defineId(LetterHawk.class, EntityDataSerializers.BOOLEAN);
    private static final byte CRY = 72;
    /** Ticks: the way down; how long it waits on the ground; how long it can be seen leaving. */
    public static final int DOWN = 130, WAITS = 20 * 75, AWAY = 130;
    /** Where it starts: blocks off and up. It follows when you go further than this from where it sits. */
    private static final double WIDE = 40, HIGH = 26, FOLLOWS = 8;

    private final List<ItemStack> letters = new ArrayList<>();
    private ServerPlayer to;
    private Vec3 seat;
    private double from, turn;
    private int coming, sitting, leaving;
    /** Client: when it last cried. */
    public int cryAt = -100;

    public LetterHawk(EntityType<? extends LetterHawk> type, Level level) {
        super(type, level);
        setNoGravity(true);
        setPersistenceRequired();
        noPhysics = true;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.3);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(FLYING, true);
        entityData.define(CARRIES, true);
    }

    public boolean isAirborne() {
        return entityData.get(FLYING);
    }

    public boolean carries() {
        return entityData.get(CARRIES);
    }

    void carry(ServerPlayer player, List<ItemStack> brought) {
        to = player;
        letters.addAll(brought);
        from = Math.toRadians(player.getYRot()) + Math.PI / 2 + (random.nextDouble() - 0.5) * 1.2; // it starts where you look
        turn = random.nextBoolean() ? 1 : -1;
        Vec3 p = way(0);
        moveTo(p.x, p.y, p.z, 0, 0);
    }

    /** The point of its way down at {@code t} (0-1): a narrowing turn round whoever it looks for. */
    private Vec3 way(double t) {
        double wide = Mth.lerp(t, WIDE, 5), a = from + turn * t * (Math.PI * 2 + 0.5), high = Mth.lerp(t * t * (3 - 2 * t), HIGH, 3);
        return to.position().add(Math.cos(a) * wide, high, Math.sin(a) * wide);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!(level() instanceof ServerLevel level) || isNoAi()) {
            return;
        }
        if (leaving > 0) {
            leave();
            return;
        }
        if (to == null || to.isRemoved() || to.level() != level || distanceToSqr(to) > 90 * 90) {
            if (to != null) {
                handOver(to); // gone through a portal or far away: nobody loses a letter
            } else {
                discard();
            }
            return;
        }
        if (coming < DOWN) {
            if (coming == 4 || coming == 84) {
                cry(3.2f);
            }
            if (coming++ % 11 == 0) {
                playSound(NoirmSounds.NEWS_BIRD_WINGS.get(), 0.5f, 1f);
            }
            fly(way(coming / (double) DOWN), 0.34, 1.05);
            return;
        }
        if (seat == null || seat.distanceTo(to.position()) > FOLLOWS || !isAirborne() && tickCount % 20 == 0 && !solid(level, BlockPos.containing(seat.add(0, -0.3, 0)))) {
            seat = seat(level);
        }
        double far = position().distanceTo(seat);
        if (far > 0.3) {
            if (!isAirborne()) {
                entityData.set(FLYING, true);
                playSound(NoirmSounds.NEWS_BIRD_WINGS.get(), 0.6f, 1.1f);
            }
            fly(seat.add(0, far > 3 ? 1.1 : 0, 0), far < 2 ? 0.5 : 0.22, Mth.clamp(far * 0.16, 0.12, 0.7));
            return;
        }
        if (isAirborne()) {
            entityData.set(FLYING, false);
            playSound(SoundEvents.WOOL_STEP, 0.5f, 1.3f);
            if (sitting == 0) {
                to.displayClientMessage(Component.translatable("message.noirm.letter.hawk"), true);
            }
        }
        setDeltaMovement(Vec3.ZERO);
        setPos(seat.x, seat.y, seat.z);
        Vec3 d = to.position().subtract(position());
        face((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, 9);
        if (++sitting % 220 == 60) {
            cry(0.7f);
        }
        if (sitting > WAITS) {
            drop();
        }
    }

    /** A free, firm place some three blocks in front of them; the air before their chest when there is none. */
    private Vec3 seat(ServerLevel level) {
        Vec3 home = to.position(), best = null;
        double most = -99, ahead = Math.toRadians(to.getYRot()) + Math.PI / 2;
        for (int i = 0; i < 24; i++) {
            double a = ahead + (random.nextDouble() - 0.5) * (i < 12 ? 0.9 : 3), r = 2.5 + random.nextDouble() * 1.3;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(Mth.floor(home.x + Math.cos(a) * r), Mth.floor(home.y) + 2, Mth.floor(home.z + Math.sin(a) * r));
            for (int down = 0; down < 6; down++, p.move(0, -1, 0)) {
                if (solid(level, p) && !solid(level, p.above()) && level.getFluidState(p.above()).isEmpty()) {
                    double top = p.getY() + level.getBlockState(p).getCollisionShape(level, p).max(Direction.Axis.Y), high = top - home.y;
                    double good = (high > 0.5 && high < 1.8 ? 1.5 : 0) - Math.abs(Mth.wrapDegrees(Math.toDegrees(a - ahead))) / 40 - Math.abs(high) * 0.4;
                    if (good > most) {
                        most = good;
                        best = new Vec3(p.getX() + 0.5, top, p.getZ() + 0.5);
                    }
                    break;
                }
            }
        }
        return best == null ? home.add(Math.cos(ahead) * 1.8, 1, Math.sin(ahead) * 1.8) : best;
    }

    private static boolean solid(ServerLevel level, BlockPos p) {
        return !level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }

    private void fly(Vec3 goal, double firm, double most) {
        Vec3 want = goal.subtract(position());
        double far = want.length();
        want = far > most ? want.scale(most / far) : want;
        Vec3 v = getDeltaMovement().lerp(want, firm);
        setDeltaMovement(v);
        setPos(position().add(v));
        if (v.horizontalDistanceSqr() > 4e-4) {
            face((float) (Mth.atan2(v.z, v.x) * Mth.RAD_TO_DEG) - 90, 15);
        }
    }

    private void face(float yaw, float step) {
        setYRot(Mth.approachDegrees(getYRot(), yaw, step));
        yBodyRot = yHeadRot = getYRot();
    }

    private void leave() {
        if (--leaving <= 0) {
            discard();
            return;
        }
        if (leaving % 11 == 0) {
            playSound(NoirmSounds.NEWS_BIRD_WINGS.get(), 0.5f, 1.05f);
        }
        if (leaving == AWAY - 45) {
            cry(2.6f);
        }
        double a = from + turn * (AWAY - leaving) * 0.012;
        fly(position().add(Math.cos(a) * 9, leaving > AWAY - 12 ? 9 : 5, Math.sin(a) * 9), 0.13, 0.85);
    }

    private void off() {
        entityData.set(CARRIES, false);
        entityData.set(FLYING, true);
        leaving = AWAY;
        from = Math.atan2(getZ() - to.getZ(), getX() - to.getX()) + 0.5;
        playSound(NoirmSounds.NEWS_BIRD_WINGS.get(), 0.9f, 1.1f);
    }

    /** Nobody took it: at their feet. */
    private void drop() {
        for (ItemStack letter : letters) {
            ItemEntity item = new ItemEntity(level(), getX(), getY() + 0.4, getZ(), letter);
            Vec3 d = to.position().subtract(position()).normalize().scale(0.16);
            item.setDeltaMovement(d.x, 0.16, d.z);
            item.setPickUpDelay(10);
            level().addFreshEntity(item);
        }
        letters.clear();
        off();
    }

    /** Straight into their things, and the hawk is gone. */
    void handOver(ServerPlayer player) {
        letters.forEach(l -> player.getInventory().placeItemBackInInventory(l));
        letters.clear();
        discard();
    }

    public int letters() {
        return letters.size();
    }

    public boolean isLeaving() {
        return leaving > 0;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer sp && !letters.isEmpty()) {
            if (sp != to) {
                sp.displayClientMessage(Component.translatable("message.noirm.letter.not_yours"), true);
                cry(0.6f);
                return InteractionResult.CONSUME;
            }
            for (ItemStack letter : letters) {
                if (sp.getMainHandItem().isEmpty()) {
                    sp.setItemInHand(InteractionHand.MAIN_HAND, letter);
                } else {
                    sp.getInventory().placeItemBackInInventory(letter);
                }
            }
            letters.clear();
            level().playSound(null, blockPosition(), NoirmSounds.NEWS_SCROLL.get(), SoundSource.NEUTRAL, 0.8f, 1.15f);
            sp.displayClientMessage(Component.translatable("message.noirm.letter.taken"), true);
            off();
        }
        return InteractionResult.sidedSuccess(level().isClientSide());
    }

    private void cry(float volume) {
        level().broadcastEntityEvent(this, CRY);
        level().playSound(null, getX(), getY(), getZ(), NoirmSounds.NEWS_BIRD_CRY.get(), SoundSource.NEUTRAL, volume, 0.95f + random.nextFloat() * 0.1f);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == CRY) {
            cryAt = tickCount;
        } else {
            super.handleEntityEvent(id);
        }
    }

    /** Struck, it lets the letter fall and flees: nobody kills the messenger. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurt(source, amount);
        }
        if (!level().isClientSide() && leaving == 0 && to != null && source.getEntity() != null) {
            cry(1.5f);
            drop();
        }
        return false;
    }

    @Override
    public void travel(Vec3 input) {
        // it moves itself
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {}

    @Override
    protected void doPush(Entity other) {}

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }
}
