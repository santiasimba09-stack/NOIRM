package com.noirm.rinnegan;

import com.noirm.combat.CombatSystem;
import com.noirm.genjutsu.BorrowedBody;
import com.noirm.genjutsu.GazePackets;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.world.Destruction;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * One of the eight animals of the wheel ({@link BeastKind}). It comes up out of a floor that has turned to water, hunts what
 * its caller's eyes hunt, and is a pair of those eyes itself: its caller can look through it and move it
 * ({@link BorrowedBody}). It never stays when its caller is gone, and one that falls is only water again: call it anew.
 *
 * <p>Each has one trick of its own. The chameleon isn't seen, and its tongue fetches; the dog becomes two when it is struck;
 * the bird goes through what it dives at; the rhinoceros runs through walls; the ox throws people into the air; the centipede
 * comes up under you and winds itself round; the lobster's foam holds feet; the panda stands where the blow was going.
 */
public class RinneBeast extends PathfinderMob implements Kin.Called, BorrowedBody.Lent {
    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(RinneBeast.class, EntityDataSerializers.BYTE);
    /** What it is doing (low byte) and how many things it has done (so that doing the same again is told too). */
    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(RinneBeast.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PREY = SynchedEntityData.defineId(RinneBeast.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> CALLER = SynchedEntityData.defineId(RinneBeast.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(RinneBeast.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> UNSEEN = SynchedEntityData.defineId(RinneBeast.class, EntityDataSerializers.BOOLEAN);
    /** How many heads the dog has, and who hangs in the bird's feet or the lobster's claw (an entity's number, -1 nobody). */
    private static final EntityDataAccessor<Integer> HEADS = SynchedEntityData.defineId(RinneBeast.class, EntityDataSerializers.INT), HELD = SynchedEntityData.defineId(RinneBeast.class, EntityDataSerializers.INT);

    /** Doing nothing, coming up, going down, a bite, winding up its own trick, the trick itself, standing in the way of a blow, and the same two for its second trick. */
    public static final int NONE = 0, RISE = 1, SINK = 2, BITE = 3, READY = 4, ART = 5, GUARD = 6, READY2 = 7, ART2 = 8;
    public static final int RISES = 26, SINKS = 18;
    static final int BITES = 12;
    /** This many rings of the path, and they know a second trick each. */
    public static final int SECOND = 2;
    /** Ticks the bird holds somebody, and how far (blocks) from its caller it fetches instead. */
    static final int HOLDS = 130, FETCH = 13;
    /** The one that stays at your side: this large while nothing happens, and ticks of quiet before it is small again. */
    private static final float SMALL = 0.8f;
    private static final int CALM = 140;

    /** How many times larger than its kind's own measure it comes: for a beginner, for a master, and what the fifth ring adds. */
    private static final float CALLED = 2.0f, GROWN = 3.0f, TALLER = 1.5f;

    private int left, artRest = 40, biteRest, stuck, splitRest, dry, calm, heldLeft, trick;
    private int lost;
    private float full = 1, stride;
    private boolean stays, two, broughtBack;
    private Vec3 lifted;
    private double nearest = Double.MAX_VALUE;
    private Vec3 aim = Vec3.ZERO;
    private final List<Integer> met = new ArrayList<>();
    private int ours, begun;

    public RinneBeast(EntityType<? extends RinneBeast> type, Level level) {
        super(type, level);
        setMaxUpStep(1.6f);
        xpReward = 0;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 200).add(Attributes.MOVEMENT_SPEED, 0.34).add(Attributes.ATTACK_DAMAGE, 10).add(Attributes.FOLLOW_RANGE, 64)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8).add(Attributes.ARMOR, 8);
    }

    /** Called: it comes up at {@code at}. */
    static RinneBeast call(ServerLevel level, LivingEntity caller, BeastKind kind, Vec3 at, float power, float grown) {
        RinneBeast beast = RinneThings.BEAST.get().create(level);
        if (beast == null) {
            return null;
        }
        beast.entityData.set(CALLER, Optional.of(caller.getUUID()));
        beast.shape(kind, size(grown), power);
        beast.two = RinneMastery.rings(grown) >= SECOND;
        beast.moveTo(at.x, at.y, at.z, caller.getYRot(), 0);
        beast.setYBodyRot(caller.getYRot());
        beast.setYHeadRot(caller.getYRot());
        level.addFreshEntity(beast);
        beast.act(RISE, RISES);
        return beast;
    }

    static float size(float grown) {
        return Mth.lerp(grown, CALLED, GROWN) * (RinneMastery.rings(grown) >= RinneMastery.RINGS.length ? TALLER : 1f);
    }

    /** How tall one of {@code kind} stands (blocks) for somebody who has come so far. */
    public static float tall(BeastKind kind, float grown) {
        return kind.height * size(grown);
    }

    /** It is the one that stays: small while nothing happens. */
    RinneBeast stay() {
        stays = true;
        calm = CALM;
        grow(SMALL);
        return this;
    }

    boolean stays() {
        return stays;
    }

    /** Large again, for a while (its caller asked for it). */
    void wake() {
        calm = -1200;
    }

    private void grow(float size) {
        if (Math.abs(size - size()) > 1e-3) {
            entityData.set(SIZE, size);
            refreshDimensions();
            setMaxUpStep(Math.max(1.1f, 0.4f + 0.75f * size));
        }
    }

    private void shape(BeastKind kind, float size, float power) {
        full = size;
        entityData.set(KIND, (byte) kind.ordinal());
        entityData.set(SIZE, size);
        refreshDimensions();
        setMaxUpStep(Math.max(1.1f, 0.4f + 0.75f * size));
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(kind.life * power * size);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(kind.bite * power * (0.8f + 0.2f * size));
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(kind.pace * (0.85f + 0.15f * size));
        setHealth(getMaxHealth());
        setNoGravity(kind == BeastKind.BIRD);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(KIND, (byte) 0);
        entityData.define(ACT, 0);
        entityData.define(PREY, -1);
        entityData.define(CALLER, Optional.empty());
        entityData.define(SIZE, 1f);
        entityData.define(UNSEEN, false);
        entityData.define(HEADS, 1);
        entityData.define(HELD, -1);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (KIND.equals(key) || SIZE.equals(key)) {
            refreshDimensions();
        } else if (ACT.equals(key)) {
            begun = tickCount;
        }
    }

    public BeastKind kind() {
        return BeastKind.byId(entityData.get(KIND));
    }

    /** Twice its kind's own measure for a beginner, more than four times for a master; the one that stays is small in peace. */
    public float size() {
        return entityData.get(SIZE);
    }

    public int act() {
        return entityData.get(ACT) & 255;
    }

    /** The tick of its life at which that began. */
    public int since() {
        return begun;
    }

    /** What it is after (an entity's number, -1 nothing). */
    public int prey() {
        return entityData.get(PREY);
    }

    public boolean unseen() {
        return entityData.get(UNSEEN);
    }

    @Override
    public UUID caller() {
        return entityData.get(CALLER).orElse(null);
    }

    public int heads() {
        return entityData.get(HEADS);
    }

    /** Who hangs in its feet, or in its claw. */
    public Entity held() {
        int id = entityData.get(HELD);
        return id < 0 ? null : level().getEntity(id);
    }

    private void act(int what, int ticks) {
        left = ticks;
        begun = tickCount;
        entityData.set(ACT, what | (entityData.get(ACT) + 256 & 0x7FFFFF00));
    }

    private LivingEntity owner() {
        return caller() != null && level() instanceof ServerLevel level && level.getEntity(caller()) instanceof LivingEntity body && body.isAlive() ? body : null;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        BeastKind kind = kind();
        return EntityDimensions.scalable(kind.width * size(), kind.height * size());
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions size) {
        return size.height * 0.82f;
    }

    // ---------------------------------------------------------------- it isn't one of the world's animals

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public MobType getMobType() {
        return MobType.UNDEFINED;
    }

    @Override
    public boolean canBeLeashed(Player player) {
        return false;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return !isVehicle() && act() != ART && act() != ART2 && size() < 1.5f;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return NoirmSounds.RINNE_BEAST_VOICE.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return NoirmSounds.RINNE_DROP.get();
    }

    @Override
    public float getVoicePitch() {
        return Math.max(0.42f, kind().voice * (1.15f - 0.15f * size())) * (0.94f + random.nextFloat() * 0.12f);
    }

    @Override
    protected float getSoundVolume() {
        return 1.2f + 0.5f * size();
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        return other != null && caller() != null && caller().equals(Kin.head(other)) || super.isAlliedTo(other);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {}

    // ---------------------------------------------------------------- a mind that is somebody else's

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel level = (ServerLevel) level();
        LivingEntity owner = owner();
        artRest = Math.max(0, artRest - 1);
        biteRest = Math.max(0, biteRest - 1);
        splitRest = Math.max(0, splitRest - 1);
        if (act() == SINK) {
            if (--left <= 0) {
                discard();
            }
            return;
        }
        if (owner == null || owner.level() != level) {
            sink();
            return;
        }
        if (act() == RISE) {
            getNavigation().stop();
            setDeltaMovement(0, 0, 0);
            if (--left <= 0) {
                act(NONE, 0);
                RinneArts.sound(level, position(), NoirmSounds.RINNE_BEAST_VOICE.get(), 1.8f, getVoicePitch());
                Vfx.shockwave(level, position(), PALE, 2.5f * size());
                if (size() > 1.4f) { // whoever lives here has never seen anything like it
                    Vfx.quake(level, position(), 0.35f, 40);
                    RinneDread.under(level, owner, position(), 14 + 6 * size(), 160);
                }
            }
            return;
        }
        clearing(level);
        steps(level);
        holding(level, owner);
        boolean lent = BorrowedBody.isBorrowed(this), ridden = getControllingPassenger() != null;
        if (act() != NONE) {
            if (left > 0) {
                left--;
                during(level, owner);
            }
            if (left <= 0) {
                ended(level, owner);
            }
            return;
        }
        hide(lent, ridden);
        LivingEntity prey = RinneBeasts.prey(owner, this);
        breath(prey != null || ridden || lent || held() != null);
        if (lent || ridden) {
            rams(level);
            entityData.set(PREY, -1);
            LivingEntity said = ridden ? RinneBeasts.said(owner) : null;
            if (said != null && artRest == 0 && held() == null && distanceTo(said) < 60) { // the word of whoever sits on it: it goes there with them on its back
                begin(level, said, kind() == BeastKind.BIRD);
            }
            return;
        }
        if (kind() == BeastKind.BIRD && isVehicle()) { // the crew is still up there: down with them first
            if (onGround()) {
                ejectPassengers();
            } else {
                land(level, owner);
            }
            return;
        }
        entityData.set(PREY, prey == null ? -1 : prey.getId());
        if (held() != null) {
            carry(level, owner);
        } else if (prey != null) {
            hunt(level, prey);
        } else {
            follow(level, owner);
        }
    }

    /** Larger for a fight, smaller after it (if it stays), and one head again when there is nothing left to bite. */
    private void breath(boolean busy) {
        calm = busy ? Math.min(0, calm) : calm + 1;
        float to = !stays || calm < CALM ? full : SMALL;
        if (Math.abs(to - size()) > 0.01f) {
            grow(Mth.approach(size(), to, full * 0.05f));
            if (tickCount % 5 == 0) {
                Rinnegan.ripple((ServerLevel) level(), position().add(0, 0.1, 0), 0.3f, getBbWidth() * 1.4f, 12, 0.6f, 0.4f, kind().color, RinnePackets.Ripple.FLAT);
            }
        }
        if (calm == 50 && heads() > 1) {
            entityData.set(HEADS, 1);
            RinneArts.sound((ServerLevel) level(), position(), NoirmSounds.RINNE_BEAST_SPLIT.get(), 1f, 0.6f);
        }
    }

    /** What weighs this much is felt before it is seen. */
    private void steps(ServerLevel level) {
        if (size() < 1.5f || kind() == BeastKind.BIRD && !onGround() || !onGround() || unseen()) {
            return;
        }
        stride += (float) Math.sqrt(Mth.square(getX() - xo) + Mth.square(getZ() - zo));
        float far = switch (kind()) {
            case CENTIPEDE, LOBSTER -> 1.4f;
            case PANDA -> 1.7f;
            default -> 1.1f;
        } * getBbWidth();
        if (stride > far) {
            stride = 0;
            boolean heavy = kind() == BeastKind.RHINO || kind() == BeastKind.OX || kind() == BeastKind.PANDA;
            RinneArts.sound(level, position(), NoirmSounds.RINNE_HUSK_STEP.get(), (heavy ? 0.55f : 0.25f) * Math.min(2, size() * 0.6f), 1.9f - 0.25f * size());
            Vfx.quake(level, position(), (heavy ? 0.10f : 0.04f) * size() * 0.5f, 10 + 6 * size());
            Vfx.burst(level, Vfx.smoke(0xB8AA98, 0.5f + 0.2f * size(), 18), position().add(0, 0.2, 0), heavy ? 7 : 3, getBbWidth() * 0.4, 0.05);
        }
    }

    /** Back into the floor. */
    void sink() {
        if (act() != SINK && isAlive()) {
            ejectPassengers();
            letGo(false);
            act(SINK, SINKS);
            setDeltaMovement(0, 0, 0);
            getNavigation().stop();
            RinneBeasts.water((ServerLevel) level(), position(), kind().width * size(), false);
        }
    }

    private double gap(Entity other) {
        AABB a = getBoundingBox(), b = other.getBoundingBox();
        double x = Math.max(0, Math.max(b.minX - a.maxX, a.minX - b.maxX)), y = Math.max(0, Math.max(b.minY - a.maxY, a.minY - b.maxY)), z = Math.max(0, Math.max(b.minZ - a.maxZ, a.minZ - b.maxZ));
        return Math.sqrt(x * x + y * y + z * z);
    }

    private void hunt(ServerLevel level, LivingEntity prey) {
        double gap = gap(prey), bites = kind().reach * size() * 0.62;
        getLookControl().setLookAt(prey, 60, 60);
        boolean sees = hasLineOfSight(prey);
        if (artRest == 0) { // its two tricks, one after the other
            boolean second = two && trick % 2 == 1 && fits2(gap, sees, prey);
            if (second || fits(gap, sees, prey) || two && fits2(gap, sees, prey)) {
                begin(level, prey, second || !fits(gap, sees, prey));
                return;
            }
        }
        if (gap <= bites && sees) {
            getNavigation().stop();
            if (kind() == BeastKind.BIRD) {
                circle(prey.position().add(0, 5, 0), 5);
            }
            if (biteRest == 0) {
                turnTo(prey.position());
                aim = prey.position();
                act(BITE, BITES);
                biteRest = 26;
                if (random.nextInt(3) == 0) {
                    RinneArts.sound(level, position(), NoirmSounds.RINNE_BEAST_VOICE.get(), 1f, getVoicePitch());
                }
            }
            return;
        }
        if (kind() == BeastKind.BIRD) {
            circle(prey.position().add(0, 7, 0), 7);
            return;
        }
        boolean wide = getBbWidth() > 2.4f; // there is no way round for something this large, only through
        if (wide && gap < 40) {
            getNavigation().stop();
            getMoveControl().setWantedPosition(prey.getX(), prey.getY(), prey.getZ(), 1);
        } else if (tickCount % 6 == 0 && !getNavigation().moveTo(prey, 1)) {
            getMoveControl().setWantedPosition(prey.getX(), prey.getY(), prey.getZ(), 1);
        }
        if (horizontalCollision && tickCount % 3 == 0) {
            plough(level, prey.position().subtract(position()).multiply(1, 0, 1).normalize());
        }
        closing(level, prey.position(), gap);
    }

    /** What stands in its way stops standing there. */
    private void plough(ServerLevel level, Vec3 dir) {
        if (!Destruction.enabled(level) || size() < 1.4f || dir.lengthSqr() < 0.1) {
            return;
        }
        float half = getBbWidth() * 0.5f + 0.35f, low = Math.min(1.6f, getStepHeight());
        Vec3 front = position().add(dir.scale(half * 0.75));
        List<BlockPos> gone = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(front.x - half, getY() + low - 0.4, front.z - half), BlockPos.containing(front.x + half, getY() + getBbHeight() + 0.5, front.z + half))) {
            if (!level.getBlockState(p).isAir() && Destruction.uproot(level, p, 2.4f)) {
                gone.add(p.immutable());
            }
        }
        if (!gone.isEmpty()) {
            Destruction.settle(level, gone);
            Vec3 at = front.add(0, getBbHeight() * 0.4, 0);
            Vfx.explosion(level, at, DUST, 1.4f + Math.min(3.2f, gone.size() * 0.04f));
            RinneArts.sound(level, at, NoirmSounds.RINNE_HUSK_STEP.get(), 1.1f, 1.3f);
            Vfx.quake(level, at, 0.22f, 28);
            setDeltaMovement(getDeltaMovement().add(dir.scale(0.25)));
        }
    }

    /** What walls and roofs keep it from it goes over: a leap when it has come no nearer for a while. */
    private void closing(ServerLevel level, Vec3 to, double gap) {
        if (gap < nearest - 0.4) {
            nearest = gap;
            stuck = 0;
        } else if (++stuck > 45) {
            stuck = 0;
            nearest = Double.MAX_VALUE;
            if (onGround()) {
                Vec3 way = to.subtract(position());
                double flat = Math.min(14, way.horizontalDistance());
                Vec3 dir = new Vec3(way.x, 0, way.z).normalize();
                double up = Mth.clamp(0.72 + way.y * 0.06, 0.6, 1.5);
                setDeltaMovement(dir.x * flat * 0.085, up, dir.z * flat * 0.085);
                hasImpulse = true;
                Vfx.shockwave(level, position(), DUST, 2.2f * size());
            }
        }
    }

    private void follow(ServerLevel level, LivingEntity owner) {
        nearest = Double.MAX_VALUE;
        Vec3 spot = RinneBeasts.spot(owner);
        Vec3 to = spot != null ? RinneBeasts.place(owner, this, spot) : kind() == BeastKind.BIRD ? owner.position() : RinneBeasts.place(owner, this, null);
        double far = position().distanceTo(to);
        lost = far > 14 + getBbWidth() && horizontalCollision ? lost + 1 : Math.max(0, lost - 1);
        if (spot == null && (far > 52 || lost > 60)) {
            lost = 0; // too far to run: down here, up there
            Vec3 near = RinneBeasts.footing(level, owner, this, 5);
            RinneBeasts.water(level, position(), kind().width * size(), false);
            teleportTo(near.x, near.y, near.z);
            RinneBeasts.water(level, near, kind().width * size(), true);
            act(RISE, RISES);
            return;
        }
        float room = 1.8f + 0.3f * getBbWidth();
        if (kind() == BeastKind.BIRD) {
            boolean rests = spot == null && owner.getDeltaMovement().horizontalDistanceSqr() < 0.002 && far < 14 && owner.onGround();
            dry = rests ? dry + 1 : 0;
            if (dry > 70) {
                land(level, owner);
            } else {
                circle(to.add(0, 9, 0), 8);
            }
            return;
        }
        if (far > room + 1.6 || far > room && !getNavigation().isDone()) {
            if (tickCount % 10 == 0) {
                getNavigation().moveTo(to.x, to.y, to.z, far > 14 ? 1.15 : 0.6);
            }
        } else {
            getNavigation().stop();
            if (random.nextInt(90) == 0) {
                getLookControl().setLookAt(getX() + random.nextGaussian() * 8, getEyeY() + random.nextGaussian(), getZ() + random.nextGaussian() * 8);
            } else if (tickCount % 80 < 30) {
                getLookControl().setLookAt(owner, 20, 20);
            }
        }
    }

    // ---------------------------------------------------------------- on the wing

    private void fly(Vec3 want, double pull) {
        Vec3 v = getDeltaMovement().lerp(want, pull);
        setDeltaMovement(v);
        if (v.horizontalDistanceSqr() > 0.004) {
            float yaw = (float) (Mth.atan2(v.z, v.x) * Mth.RAD_TO_DEG) - 90;
            setYRot(Mth.approachDegrees(getYRot(), yaw, 14));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
        setXRot((float) -(Mth.atan2(v.y, Math.max(0.05, v.horizontalDistance())) * Mth.RAD_TO_DEG));
    }

    private void circle(Vec3 middle, double wide) {
        double a = Math.atan2(getZ() - middle.z, getX() - middle.x) + 0.55;
        Vec3 to = middle.add(Math.cos(a) * wide, Math.sin(tickCount * 0.05) * 0.8, Math.sin(a) * wide).subtract(position());
        double far = to.length(), pace = Mth.clamp(far * 0.12, 0.26, kind().pace * (far > 20 ? 1.9 : 1));
        fly(to.normalize().scale(pace), 0.16);
    }

    private void land(ServerLevel level, LivingEntity owner) {
        if (onGround()) {
            setDeltaMovement(0, -0.05, 0);
            setXRot(0);
            return;
        }
        Vec3 side = owner.position().add(owner.getLookAngle().multiply(1, 0, 1).normalize().yRot(1.2f).scale(4.5));
        Vec3 to = new Vec3(side.x, owner.getY(), side.z).subtract(position());
        fly(to.horizontalDistance() > 2 ? to.normalize().scale(Mth.clamp(to.length() * 0.1, 0.15, 0.45)) : new Vec3(to.x * 0.1, -0.22, to.z * 0.1), 0.25);
    }

    // ---------------------------------------------------------------- teeth, and each one's own trick

    private void turnTo(Vec3 at) {
        float yaw = (float) (Mth.atan2(at.z - getZ(), at.x - getX()) * Mth.RAD_TO_DEG) - 90;
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    private boolean fits(double gap, boolean sees, LivingEntity prey) {
        return switch (kind()) {
            case CHAMELEON -> sees && gap > 3 && gap < 17;
            case DOG -> sees && gap < 9;
            case BIRD -> sees && gap < 26;
            case RHINO -> gap > 4 && gap < 26 && Math.abs(prey.getY() - getY()) < 5;
            case OX -> sees && gap < 3.4 * size();
            case CENTIPEDE -> gap < 26 && prey.onGround();
            case LOBSTER -> sees && gap < 11;
            case PANDA -> gap < 4.5;
        };
    }

    /** Ticks the trick takes to get ready, and to do. */
    private int ready() {
        return switch (kind()) {
            case CHAMELEON -> 7;
            case DOG -> 6;
            case BIRD -> 14;
            case RHINO -> 18;
            case OX -> 10;
            case CENTIPEDE -> 14;
            case LOBSTER -> 10;
            case PANDA -> 12;
        };
    }

    private int lasts() {
        return switch (kind()) {
            case CHAMELEON -> 14;
            case DOG -> 26;
            case BIRD -> 30;
            case RHINO -> 30;
            case OX -> 14;
            case CENTIPEDE -> 66;
            case LOBSTER -> 44;
            case PANDA -> 14;
        };
    }

    private void begin(ServerLevel level, LivingEntity prey, boolean second) {
        ours = prey.getId();
        aim = prey.getBoundingBox().getCenter();
        met.clear();
        trick++;
        getNavigation().stop();
        turnTo(aim);
        act(second ? READY2 : READY, second ? ready2() : ready());
        artRest = kind().rest;
        RinneArts.sound(level, position(), NoirmSounds.RINNE_BEAST_VOICE.get(), 1.9f, getVoicePitch() * 0.9f);
        if (kind() == BeastKind.CENTIPEDE) {
            Rinnegan.ripple(level, prey.position(), second ? 9f : 3f, 0.2f, second ? ready2() : ready(), 0.8f, 0.6f, kind().color, RinnePackets.Ripple.FLAT);
        }
    }

    private LivingEntity target() {
        return level().getEntity(ours) instanceof LivingEntity body && body.isAlive() ? body : null;
    }

    /** Its caller in it: the trick, at what it looks at. */
    private void begin(ServerLevel level, Vec3 at) {
        ours = -1;
        aim = at;
        met.clear();
        turnTo(aim);
        act(READY, Math.max(3, ready() / 2));
        artRest = kind().rest / 2;
        RinneArts.sound(level, position(), NoirmSounds.RINNE_BEAST_VOICE.get(), 1.9f, getVoicePitch() * 0.9f);
    }

    /** Ends of an act: the wind-up becomes the trick, everything else is over. */
    private void ended(ServerLevel level, LivingEntity owner) {
        if (act() == READY) {
            act(ART, lasts());
            starts(level);
        } else if (act() == READY2) {
            act(ART2, lasts2());
            starts2(level, owner);
        } else {
            if (act() == ART2 && kind() == BeastKind.LOBSTER) {
                letGo(true);
            }
            if (act() == ART && kind() == BeastKind.RHINO && !met.isEmpty()) {
                Vfx.quake(level, position(), 0.3f, 24);
            }
            noPhysics = false;
            entityData.set(PREY, -1);
            act(NONE, 0);
        }
    }

    private float bite() {
        return (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
    }

    private void strikes(LivingEntity body, float share, double away, double up) {
        // technique: teeth, a horn or a claw as large as a man; no blade turns it
        body.invulnerableTime = 0;
        CombatSystem.techniqueHurt(body, damageSources().mobAttack(this), bite() * share);
        if (owner() instanceof Player player) {
            body.setLastHurtByPlayer(player);
        }
        Vec3 way = body.position().subtract(position()).multiply(1, 0, 1).normalize().scale(away);
        body.push(way.x, up, way.z);
        body.hurtMarked = true;
        Vfx.hit((ServerLevel) level(), body.getBoundingBox().getCenter(), Vfx.HIT, share >= 1);
        RinneArts.sound((ServerLevel) level(), body.position(), NoirmSounds.RINNE_ARM_HIT.get(), 0.8f, 0.7f);
    }

    /** Whoever stands before its mouth, within {@code reach} of its hide. */
    private List<LivingEntity> before(double reach, double wide) {
        Vec3 look = Vec3.directionFromRotation(0, getYRot());
        return level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(reach), b -> b.isAlive() && b != this && !Kin.with(this, b) && gap(b) <= reach && !(b instanceof Player p && p.isCreative())
                && b.position().subtract(position()).multiply(1, 0, 1).normalize().dot(look) > wide);
    }

    private void starts(ServerLevel level) {
        LivingEntity prey = target();
        if (prey != null) {
            aim = prey.getBoundingBox().getCenter();
        }
        switch (kind()) {
            case CHAMELEON -> {
                RinneArts.sound(level, position(), NoirmSounds.RINNE_PULL.get(), 0.8f, 1.7f);
                if (prey == null) {
                    prey = before(16, 0.96).stream().min(java.util.Comparator.comparingDouble(this::gap)).orElse(null);
                }
                if (prey != null) {
                    ours = prey.getId();
                    entityData.set(PREY, ours);
                }
            }
            case BIRD -> RinneArts.sound(level, position(), NoirmSounds.RINNE_CANNON_CHARGE.get(), 0.9f, 1.9f);
            case RHINO -> RinneArts.sound(level, position(), NoirmSounds.RINNE_HUSK_STEP.get(), 1.2f, 1.6f);
            case OX -> {
                for (LivingEntity body : before(3.4 * size(), 0.1)) {
                    strikes(body, 1.3f, 0.15, 1.25);
                    com.noirm.combat.CombatSystem.stun(body, 14);
                }
                Vfx.shockwave(level, position().add(getLookAngle().multiply(1, 0, 1).scale(2.5)), DUST, 3f * size());
                Vfx.quake(level, position(), 0.25f, 20);
            }
            case CENTIPEDE -> {
                LivingEntity body = prey;
                if (body == null) {
                    Vec3 near = position().add(aim.subtract(position()).normalize().scale(6));
                    body = level.getEntitiesOfClass(LivingEntity.class, new AABB(near, near).inflate(7), b -> b.isAlive() && b != this && !Kin.with(this, b)).stream()
                            .min(java.util.Comparator.comparingDouble(b -> b.distanceToSqr(near))).orElse(null);
                }
                if (body == null || body.getBbWidth() > 3.2f) {
                    left = 4;
                    return;
                }
                ours = body.getId();
                entityData.set(PREY, ours);
                RinneBeasts.water(level, position(), 2.5f, false);
                teleportTo(body.getX(), body.getY(), body.getZ());
                RinneBeasts.water(level, body.position(), 3f, true);
                Vfx.explosion(level, body.position(), DUST, 2.2f);
                strikes(body, 0.8f, 0, 0.2);
                RinneArts.sound(level, position(), NoirmSounds.RINNE_BEAST_SPLIT.get(), 1.4f, 0.7f);
            }
            case PANDA -> {
                for (LivingEntity body : before(4.2 * size(), -0.2)) {
                    strikes(body, 1.4f, 0.9, 0.45);
                    CombatSystem.knockDown(body, 24);
                }
                Vec3 at = position().add(getLookAngle().multiply(1, 0, 1).scale(2.4 * size()));
                Vfx.shockwave(level, at, DUST, 4f * size());
                Vfx.quake(level, at, 0.4f, 26);
                RinneArts.sound(level, at, NoirmSounds.RINNE_HUSK_STEP.get(), 1.4f, 1.1f);
            }
            default -> {}
        }
    }

    private void during(ServerLevel level, LivingEntity owner) {
        LivingEntity prey = target();
        if (act() == BITE) {
            if (left == BITES - 5 && kind() == BeastKind.DOG) {
                bites(kind().reach * size() * 0.7, 0.2, 1f, 0.35);
            } else if (left == BITES - 5) {
                for (LivingEntity body : before(kind().reach * size() * 0.7, 0.2)) {
                    strikes(body, 1f, 0.35, 0.12);
                    if (kind() == BeastKind.CHAMELEON) { // the snake at its other end is part of it
                        body.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1), this);
                    }
                }
            }
            return;
        }
        if (act() == READY || act() == READY2) {
            if (prey != null) {
                aim = prey.getBoundingBox().getCenter();
                turnTo(aim);
            }
            if (kind() == BeastKind.BIRD) { // up first
                fly(new Vec3(0, 0.42, 0).add(aim.subtract(position()).normalize().scale(-0.2)), 0.3);
            }
            return;
        }
        if (act() == ART2) {
            during2(level, owner, prey, lasts2() - left);
            return;
        }
        if (act() != ART) {
            return;
        }
        int age = lasts() - left;
        switch (kind()) {
            case CHAMELEON -> {
                if (prey == null) {
                    return;
                }
                if (age == 4) {
                    strikes(prey, 0.5f, 0, 0.1);
                }
                if (age >= 4 && age < 13) { // and back in
                    Vec3 mouth = position().add(Vec3.directionFromRotation(0, getYRot()).scale(getBbWidth() * 0.5 + 1.4)), way = mouth.subtract(prey.position());
                    prey.setDeltaMovement(way.normalize().scale(Math.min(way.length() * 0.45, 1.9)).add(0, 0.05, 0));
                    prey.fallDistance = 0;
                    prey.hurtMarked = true;
                }
                if (age == 13 && gap(prey) < 4) {
                    strikes(prey, 1.2f, 0, 0);
                    CombatSystem.stun(prey, 26);
                }
            }
            case DOG -> { // every mouth it has, one after another
                if (age % 6 == 2) {
                    if (prey != null) {
                        turnTo(prey.position());
                        Vec3 way = prey.position().subtract(position()).multiply(1, 0, 1);
                        if (gap(prey) > 1.4) {
                            setDeltaMovement(way.normalize().scale(0.55 + 0.12 * size()).add(0, 0.22, 0));
                        }
                    }
                    RinneArts.sound(level, position(), NoirmSounds.RINNE_BEAST_VOICE.get(), 1f, getVoicePitch() * 1.3f);
                }
                if (age % 6 == 5) {
                    bites(2.6 * size(), 0.1, 0.6f, 0.12);
                }
            }
            case BIRD -> dive(level, prey, age);
            case RHINO -> run(level);
            case CENTIPEDE -> {
                if (prey == null) {
                    left = 0;
                    return;
                }
                setPos(prey.getX(), prey.getY(), prey.getZ());
                setDeltaMovement(0, 0, 0);
                prey.setDeltaMovement(0, Math.min(0, prey.getDeltaMovement().y), 0);
                prey.hurtMarked = true;
                if (age % 8 == 1) {
                    CombatSystem.stun(prey, 12);
                }
                if (age % 11 == 10) {
                    strikes(prey, 0.45f, 0, 0);
                    RinneArts.sound(level, position(), NoirmSounds.RINNE_BEAST_SPLIT.get(), 0.7f, 1.4f);
                }
            }
            case LOBSTER -> foam(level, prey, age);
            default -> {}
        }
    }

    private void dive(ServerLevel level, LivingEntity prey, int age) {
        if (prey != null && met.isEmpty()) {
            aim = prey.getBoundingBox().getCenter();
        }
        Vec3 way = aim.subtract(position().add(0, getBbHeight() * 0.5, 0));
        if (met.isEmpty() && way.length() > 1.2 && age < 24) {
            fly(way.normalize().scale(1.75), 0.5);
        } else { // and out on the other side
            fly(getDeltaMovement().multiply(1, 0, 1).normalize().scale(1.1).add(0, 0.42, 0), 0.22);
        }
        Vec3 bill = position().add(0, getBbHeight() * 0.6, 0).add(getDeltaMovement().normalize().scale(2.2 * size()));
        drill(level, bill, 1.1f * size());
        for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().expandTowards(getDeltaMovement()).inflate(0.8),
                b -> b.isAlive() && b != this && !Kin.with(this, b) && !met.contains(b.getId()) && !(b instanceof Player p && p.isCreative()))) {
            met.add(body.getId());
            for (int i = 0; i < 3; i++) { // it turns while it is in there
                RinneClock.later(level, 1 + i * 2, () -> {
                    if (body.isAlive() && !isRemoved()) {
                        strikes(body, 0.6f, 0.2, 0.1);
                    }
                });
            }
            CombatSystem.stun(body, 16);
        }
        if (age > 6 && horizontalCollision) {
            left = Math.min(left, 3);
        }
    }

    private void drill(ServerLevel level, Vec3 at, float wide) {
        if (!Destruction.enabled(level)) {
            return;
        }
        List<BlockPos> gone = new ArrayList<>();
        int r = Mth.ceil(wide);
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(at.subtract(r, r, r)), BlockPos.containing(at.add(r, r, r)))) {
            if (p.distToCenterSqr(at) <= wide * wide + 0.3 && Destruction.uproot(level, p, 2f)) {
                gone.add(p.immutable());
            }
        }
        if (!gone.isEmpty()) {
            Destruction.settle(level, gone);
            Vfx.burst(level, new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()), at, 12, 0.6, 0.2);
        }
    }

    /** Straight on, whatever is there. */
    private void run(ServerLevel level) {
        Vec3 dir = Vec3.directionFromRotation(0, getYRot());
        setDeltaMovement(dir.x * 1.05, getDeltaMovement().y, dir.z * 1.05);
        hasImpulse = true;
        Vec3 front = position().add(dir.scale(getBbWidth() * 0.5 + 1.1)).add(0, 0.6, 0);
        if (Destruction.enabled(level)) {
            List<BlockPos> gone = new ArrayList<>();
            float half = getBbWidth() * 0.5f + 0.3f;
            for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(front.x - half, getY() + 0.6, front.z - half), BlockPos.containing(front.x + half, getY() + getBbHeight() + 0.4, front.z + half))) {
                BlockState state = level.getBlockState(p);
                if (!state.isAir() && Destruction.uproot(level, p, 2.5f)) {
                    gone.add(p.immutable());
                }
            }
            if (!gone.isEmpty()) {
                Destruction.settle(level, gone);
                Vfx.explosion(level, front.add(0, 1, 0), DUST, 1.6f + Math.min(2.5f, gone.size() * 0.08f));
                RinneArts.sound(level, front, NoirmSounds.RINNE_HUSK_STEP.get(), 0.9f, 1.5f);
                Vfx.quake(level, front, 0.18f, 22);
            }
        }
        for (LivingEntity body : before(1.6, 0.0)) {
            if (!met.contains(body.getId())) {
                met.add(body.getId());
                strikes(body, 1.7f, 1.7, 0.62);
                CombatSystem.knockDown(body, 26);
                Vfx.quake(level, front, 0.4f, 24);
            }
        }
        if (tickCount % 3 == 0) {
            Vfx.burst(level, Vfx.smoke(0xB8AA98, 0.9f, 16), position().add(0, 0.3, 0), 4, 0.9, 0.05);
        }
    }

    private void foam(ServerLevel level, LivingEntity prey, int age) {
        if (prey != null) {
            turnTo(prey.position());
            aim = prey.getBoundingBox().getCenter();
        }
        Vec3 mouth = position().add(Vec3.directionFromRotation(0, getYRot()).scale(getBbWidth() * 0.55)).add(0, getBbHeight() * 0.45, 0), way = aim.subtract(mouth).normalize();
        for (int i = 0; i < 7; i++) {
            Vec3 v = way.add(random.nextGaussian() * 0.13, 0.08 + random.nextGaussian() * 0.08, random.nextGaussian() * 0.13).scale(0.55 + random.nextFloat() * 0.3);
            Vfx.one(level, Vfx.smoke(i % 3 == 0 ? 0xD8F4FF : 0xFFFFFF, 0.55f + random.nextFloat() * 0.7f, 22 + random.nextInt(16)), mouth, v);
        }
        if (age % 8 == 0) {
            RinneArts.sound(level, mouth, NoirmSounds.RINNE_SWALLOW.get(), 0.7f, 1.5f);
        }
        if (age % 5 == 4) {
            for (LivingEntity body : before(10.5, 0.72)) {
                body.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 5), this); // it sets round their feet
                body.setDeltaMovement(body.getDeltaMovement().multiply(0.2, 1, 0.2));
                strikes(body, 0.12f, 0, 0);
                Vfx.burst(level, Vfx.smoke(0xF2FBFF, 0.8f, 30), body.position().add(0, 0.3, 0), 6, 0.5, 0.02);
            }
        }
    }

    /** Trees and fences give way to something this large. */
    private void clearing(ServerLevel level) {
        if (tickCount % 5 == 0 && kind().width * size() > 2 && getDeltaMovement().horizontalDistanceSqr() > 0.004) {
            Destruction.trample(level, position().add(0, 0.2, 0).add(getLookAngle().multiply(1, 0, 1).scale(1.2)), getBbWidth() * 0.55f, getBbHeight());
        }
    }

    /** What it runs into with its caller on its back. */
    private void rams(ServerLevel level) {
        if (kind() != BeastKind.BIRD && horizontalCollision && tickCount % 3 == 0 && getControllingPassenger() instanceof Player rider && rider.isSprinting()) {
            plough(level, Vec3.directionFromRotation(0, getYRot()));
        }
        if ((kind() == BeastKind.RHINO || kind() == BeastKind.OX) && biteRest == 0 && position().subtract(xo, yo, zo).horizontalDistance() > 0.24) {
            List<LivingEntity> hit = before(1.2, 0.3);
            hit.forEach(body -> strikes(body, 0.9f, 1.2, 0.4));
            if (!hit.isEmpty()) {
                biteRest = 10;
            }
        }
    }

    // ---------------------------------------------------------------- not seen

    private void hide(boolean lent, boolean ridden) {
        if (kind() != BeastKind.CHAMELEON) {
            return;
        }
        boolean hides = artRest < kind().rest - 44 && biteRest == 0 && tickCount - getLastHurtByMobTimestamp() > 50;
        if (hides != unseen()) {
            entityData.set(UNSEEN, hides);
            setInvisible(hides);
            RinneArts.sound((ServerLevel) level(), position(), NoirmSounds.RINNE_UNSEEN.get(), 0.5f, hides ? 1.5f : 1.1f);
        }
        if (hides && getFirstPassenger() instanceof LivingEntity rider && tickCount % 10 == 0) { // whoever it carries isn't there either
            rider.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 25, 0, false, false, false));
        }
    }

    // ---------------------------------------------------------------- struck

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return super.isInvulnerableTo(source) || (act() == RISE || act() == SINK) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(DamageTypeTags.IS_FALL)
                || source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL) || source.getEntity() != null && Kin.with(this, source.getEntity()) && source.getEntity() != this;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (kind() == BeastKind.PANDA) {
            amount *= source.is(DamageTypeTags.IS_PROJECTILE) ? 0.1f : 0.4f; // as hard as iron
        }
        if (kind() == BeastKind.DOG && level() instanceof ServerLevel level && source.getEntity() != null && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && amount >= 1 && !isInvulnerableTo(source)) {
            amount *= 0.55f;
            if (splitRest == 0) {
                split(level);
            }
            if (amount >= getHealth() && heads() > 1) { // it dies one half at a time
                entityData.set(HEADS, heads() / 2);
                setHealth(getMaxHealth() * 0.3f);
                RinneArts.sound(level, position(), NoirmSounds.RINNE_BEAST_SPLIT.get(), 1.4f, 0.7f);
                return true;
            }
        }
        return super.hurt(source, amount);
    }

    /** What strikes its head has two of them to deal with: one becomes two, two become four, for as long as somebody is that foolish. */
    private void split(ServerLevel level) {
        int was = heads(), now = was < 4 ? was * 2 : was + Math.min(4, was / 2);
        splitRest = 14;
        entityData.set(HEADS, now);
        heal(getMaxHealth() * 0.05f);
        calm = Math.min(0, calm);
        Vec3 face = position().add(Vec3.directionFromRotation(0, getYRot()).scale(getBbWidth() * 0.8)).add(0, getBbHeight() * 0.85, 0);
        RinneArts.sound(level, position(), NoirmSounds.RINNE_BEAST_SPLIT.get(), 1.7f, 1.1f - Math.min(0.4f, now * 0.02f));
        RinneArts.sound(level, position(), NoirmSounds.RINNE_BEAST_VOICE.get(), 1.4f, getVoicePitch() * 1.2f);
        Rinnegan.ripple(level, face, 0.3f, 3f + size(), 12, 0.8f, 0.5f, kind().color, 0);
        Vfx.burst(level, Vfx.spark(0xD8CCFF, 0.12f, 14), face, 16 + now, 0.4 * size(), 0.3);
    }

    /** Every head takes somebody: more of them than there are enemies, and they share. */
    private void bites(double reach, double wide, float share, double away) {
        List<LivingEntity> all = before(reach + 0.15 * Math.min(12, heads()), heads() > 4 ? -0.3 : wide);
        for (int i = 0; i < all.size(); i++) {
            int mouths = heads() / all.size() + (i < heads() % all.size() ? 1 : 0);
            if (mouths > 0 || i == 0) {
                strikes(all.get(i), share * (0.7f + 0.3f * Math.min(24, Math.max(1, mouths))), away, 0.12);
            }
        }
    }

    // ---------------------------------------------------------------- the second trick, for whoever has practised

    private boolean fits2(double gap, boolean sees, LivingEntity prey) {
        boolean small = prey.getBbWidth() < getBbWidth() * 0.8f && prey.getBbHeight() < getBbHeight() * 0.9f;
        return switch (kind()) {
            case CHAMELEON -> gap < 6 + 2 * size();
            case DOG -> gap < 14;
            case BIRD -> small && gap < 48;
            case RHINO -> sees && gap > 2 && gap < 20;
            case OX -> sees && gap < 16;
            case CENTIPEDE -> gap < 22 && prey.onGround();
            case LOBSTER -> small && sees && gap < 1.8 * size();
            case PANDA -> gap > 3 && gap < 24;
        };
    }

    private int ready2() {
        return switch (kind()) {
            case CHAMELEON -> 8;
            case DOG -> 10;
            case BIRD -> 8;
            case RHINO, LOBSTER -> 14;
            case OX, CENTIPEDE -> 16;
            case PANDA -> 12;
        };
    }

    private int lasts2() {
        return switch (kind()) {
            case CHAMELEON -> 18;
            case DOG -> 34;
            case BIRD -> 60;
            case RHINO -> 26;
            case OX -> 24;
            case CENTIPEDE -> 80;
            case LOBSTER -> 64;
            case PANDA -> 52;
        };
    }

    private Vec3 nose(double far) {
        return position().add(Vec3.directionFromRotation(0, getYRot()).scale(getBbWidth() * 0.5 + far));
    }

    private void starts2(ServerLevel level, LivingEntity owner) {
        LivingEntity prey = target();
        if (prey != null) {
            aim = prey.getBoundingBox().getCenter();
        }
        switch (kind()) {
            case DOG -> { // it howls, and every head it has howls with it
                RinneArts.sound(level, position(), NoirmSounds.RINNE_BEAST_VOICE.get(), 3f, getVoicePitch() * 0.7f);
                split(level);
            }
            case OX -> {
                RinneArts.sound(level, position(), NoirmSounds.RINNE_BELL_STRIKE.get(), 2.2f, 0.8f);
                Vfx.quake(level, position(), 0.35f, 30);
            }
            case RHINO -> {
                RinneArts.sound(level, position(), NoirmSounds.RINNE_HUSK_STEP.get(), 2f, 0.8f);
                Vfx.quake(level, position(), 0.5f, 36);
            }
            case CENTIPEDE -> {
                Vec3 at = prey == null ? nose(6) : prey.position();
                aim = at;
                RinneBeasts.water(level, position(), 2.5f, false);
                teleportTo(at.x, at.y - 1, at.z);
                RinneArts.sound(level, at, NoirmSounds.RINNE_BEAST_SPLIT.get(), 1.8f, 0.5f);
                com.noirm.world.ground.Craters.dig(level, at, 3.5f + size(), 1.6f, com.noirm.world.ground.Craters.Kind.SLAM);
                Vfx.explosion(level, at, DUST, 4f + size());
            }
            case PANDA -> {
                RinneArts.sound(level, position(), NoirmSounds.RINNE_ARM_CATCH.get(), 1.8f, 0.5f);
                turnTo(aim);
            }
            case LOBSTER -> {
                if (prey != null && gap(prey) < 2.6 * size() && prey.getBbWidth() < getBbWidth()) {
                    take(level, prey, lasts2());
                    strikes(prey, 0.8f, 0, 0);
                } else {
                    left = 6;
                }
            }
            default -> {}
        }
    }

    private void during2(ServerLevel level, LivingEntity owner, LivingEntity prey, int age) {
        switch (kind()) {
            case CHAMELEON -> { // the other end of it: over its back and down
                if (age == 6) {
                    RinneArts.sound(level, position(), NoirmSounds.RINNE_ARM_HIT.get(), 1.2f, 1.6f);
                    Vec3 at = prey != null ? prey.position() : nose(3);
                    for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(2 + size()), b -> b.isAlive() && b != this && !Kin.with(this, b) && !(b instanceof Player p && p.isCreative()))) {
                        strikes(body, body == prey ? 1.3f : 0.5f, 0.2, 0.1);
                        body.addEffect(new MobEffectInstance(MobEffects.POISON, 160, 2), this);
                        body.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0), this);
                    }
                    for (int i = 0; i < 26; i++) { // venom in the air
                        Vfx.one(level, Vfx.smoke(i % 3 == 0 ? 0xB8F07A : 0x5C9A3A, 0.8f + random.nextFloat() * 0.3f * size(), 34 + random.nextInt(20)), at.add(random.nextGaussian() * size() * 0.7, 0.4 + random.nextFloat() * size() * 0.7, random.nextGaussian() * size() * 0.7), new Vec3(random.nextGaussian() * 0.04, 0.02, random.nextGaussian() * 0.04));
                    }
                }
            }
            case DOG -> {
                if (age % 8 == 1) {
                    Rinnegan.ripple(level, position().add(0, getBbHeight(), 0), 1f, 16f, 18, 0.7f, 0.8f, kind().color, 0);
                    Vfx.quake(level, position(), 0.25f, 30);
                }
                if (age == 5) {
                    for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(16), b -> b.isAlive() && b != this && !Kin.with(this, b) && !(b instanceof Player p && p.isCreative()))) {
                        CombatSystem.stun(body, 22); // the oldest fear there is
                        body.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 0), this);
                        body.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1), this);
                    }
                }
            }
            case BIRD -> {
                if (prey == null || age > 50) {
                    left = 0;
                    return;
                }
                aim = prey.getBoundingBox().getCenter();
                Vec3 to = new Vec3(aim.x, prey.getY() + prey.getBbHeight() + 0.4, aim.z).subtract(position());
                fly(to.normalize().scale(Math.min(1.9, 0.3 + to.length() * 0.25)), 0.55);
                if (to.length() < 1.6 + 0.6 * size()) {
                    strikes(prey, 0.5f, 0, 0.2);
                    broughtBack = false;
                    lifted = prey.position();
                    take(level, prey, getControllingPassengerSeat() ? 600 : HOLDS);
                    setDeltaMovement(getDeltaMovement().multiply(0.4, 0, 0.4).add(0, 0.7, 0));
                    left = 0;
                }
            }
            case RHINO -> { // the horn goes into the ground there, and comes out of it here
                if (age % 2 == 0 && age < 24) {
                    double far = 1.5 + age * 0.45 * (1 + 0.2 * size());
                    Vec3 at = nose(far);
                    BlockPos top = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(at));
                    at = new Vec3(at.x, Math.abs(top.getY() - getY()) < 5 ? top.getY() : getY(), at.z);
                    Destruction.spikes(level, at, 0.8f + 0.35f * size(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2 + Math.round(size()));
                    Vfx.explosion(level, at, DUST, 1.5f + 0.5f * size());
                    Vfx.quake(level, at, 0.28f, 22);
                    RinneArts.sound(level, at, NoirmSounds.RINNE_HUSK_STEP.get(), 1f, 1.1f + age * 0.02f);
                    for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(1 + 0.6 * size(), 3, 1 + 0.6 * size()), b -> b.isAlive() && b != this && !Kin.with(this, b) && !met.contains(b.getId()) && !(b instanceof Player p && p.isCreative()))) {
                        met.add(body.getId());
                        strikes(body, 1.2f, 0.1, 1.15);
                        CombatSystem.stun(body, 20);
                    }
                }
            }
            case OX -> { // the rings on its horns, three times
                if (age % 8 == 2) {
                    RinneArts.sound(level, position(), NoirmSounds.RINNE_BELL_STRIKE.get(), 1.8f, 0.9f + age * 0.02f);
                    Vec3 face = nose(1).add(0, getBbHeight() * 0.6, 0);
                    Rinnegan.ripple(level, face, 0.6f, 9f + 2 * size(), 16, 1f, 0.9f, 0xF0C884, 0);
                    Vfx.shockwave(level, nose(2), DUST, 3f * size());
                    for (LivingEntity body : before(9 + 2 * size(), 0.25)) {
                        strikes(body, 0.35f, 1.5, 0.42);
                    }
                    Vec3 look = Vec3.directionFromRotation(0, getYRot());
                    for (net.minecraft.world.entity.projectile.Projectile shot : level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class, getBoundingBox().inflate(10), e -> e.getOwner() == null || !Kin.with(this, e.getOwner()))) {
                        shot.setDeltaMovement(look.scale(1.2));
                        shot.hurtMarked = true;
                    }
                }
            }
            case CENTIPEDE -> { // the floor is a funnel, and at the bottom of it are the jaws
                setDeltaMovement(0, 0, 0);
                double wide = 7 + 1.5 * size();
                for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, new AABB(aim, aim).inflate(wide, 5, wide), b -> b.isAlive() && b != this && !Kin.with(this, b) && !(b instanceof Player p && p.isCreative()))) {
                    Vec3 way = aim.subtract(body.position()).multiply(1, 0, 1);
                    double far = way.length();
                    if (far > 1) {
                        body.setDeltaMovement(way.normalize().scale(0.16 + 0.02 * size()).add(0, Math.min(0, body.getDeltaMovement().y), 0));
                    } else {
                        body.setDeltaMovement(0, -0.1, 0);
                    }
                    body.hurtMarked = true;
                    if (age % 10 == 9 && far < 2 + size()) {
                        strikes(body, 0.55f, 0, 0);
                        CombatSystem.stun(body, 10);
                    }
                }
                if (age % 6 == 0) {
                    Rinnegan.ripple(level, aim.add(0, 0.2, 0), (float) wide, 0.5f, 16, 0.7f, 0.6f, kind().color, RinnePackets.Ripple.FLAT);
                    Vfx.burst(level, Vfx.smoke(0xB8AA98, 1.1f, 24), aim.add(0, 0.5, 0), 10, wide * 0.4, 0.06);
                }
            }
            case LOBSTER -> {
                if (held() instanceof LivingEntity body && age % 9 == 8) { // it closes a little further
                    strikes(body, 0.4f, 0, 0);
                    RinneArts.sound(level, body.position(), NoirmSounds.RINNE_ARM_BREAK.get(), 0.8f, 1.2f);
                }
            }
            case PANDA -> { // a ball of iron as high as a house
                if (prey != null && age < 34) {
                    float yaw = (float) (Mth.atan2(prey.getZ() - getZ(), prey.getX() - getX()) * Mth.RAD_TO_DEG) - 90, now = Mth.approachDegrees(getYRot(), yaw, 7);
                    setYRot(now);
                    setYBodyRot(now);
                    setYHeadRot(now);
                }
                Vec3 dir = Vec3.directionFromRotation(0, getYRot());
                double pace = Math.min(1, age / 8.0) * (0.7 + 0.08 * size()) * (age > 42 ? (52 - age) / 10.0 : 1);
                setDeltaMovement(dir.x * pace, getDeltaMovement().y, dir.z * pace);
                hasImpulse = true;
                if (age % 2 == 0) {
                    plough(level, dir);
                }
                if (age % 5 == 0) {
                    RinneArts.sound(level, position(), NoirmSounds.RINNE_HUSK_STEP.get(), 1.2f, 1.2f);
                    Vfx.quake(level, position(), 0.25f, 26);
                    Vfx.burst(level, Vfx.smoke(0xB8AA98, 1.2f, 22), position().add(0, 0.3, 0), 8, getBbWidth() * 0.5, 0.06);
                }
                for (LivingEntity body : before(1.2, -0.2)) {
                    if (!met.contains(body.getId())) {
                        met.add(body.getId());
                        strikes(body, 1.5f, 0.8, 0.5);
                        CombatSystem.knockDown(body, 40);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- somebody in its feet, or in its claw

    private boolean getControllingPassengerSeat() {
        return getFirstPassenger() instanceof Player player && player.getUUID().equals(caller());
    }

    private void take(ServerLevel level, LivingEntity body, int ticks) {
        body.stopRiding();
        body.ejectPassengers();
        entityData.set(HELD, body.getId());
        heldLeft = ticks;
        RinneArts.sound(level, body.position(), NoirmSounds.RINNE_ARM_CATCH.get(), 1.4f, 0.8f);
    }

    /** It opens its feet, or its claw ({@code throwing}: and gives what was in it a swing). */
    void letGo(boolean throwing) {
        if (held() instanceof LivingEntity body) {
            Vec3 v = throwing ? Vec3.directionFromRotation(0, getYRot()).scale(1.5).add(0, 0.7, 0) : getDeltaMovement().add(0, -0.6, 0);
            body.setDeltaMovement(v);
            body.fallDistance = 0;
            body.hurtMarked = true;
            if (!throwing && !broughtBack && !body.onGround()) { // the way down is long
                body.fallDistance = 6 + 2 * size();
            }
            RinneArts.sound((ServerLevel) level(), body.position(), NoirmSounds.RINNE_ARMS_IN.get(), 1f, 1.2f);
        }
        entityData.set(HELD, -1);
        heldLeft = 0;
    }

    /** Where what it holds hangs. */
    public Vec3 grip(Entity body) {
        if (kind() == BeastKind.LOBSTER) {
            float out = kind().scale * size() / 16f;
            Vec3 look = Vec3.directionFromRotation(0, yBodyRot), side = Vec3.directionFromRotation(0, yBodyRot - 90);
            return position().add(look.scale(41 * out)).add(side.scale(16 * out)).add(0, 14.4 * out - body.getBbHeight() * 0.5, 0);
        }
        return position().add(0, -body.getBbHeight() * 0.85, 0);
    }

    private void holding(ServerLevel level, LivingEntity owner) {
        Entity in = held();
        if (in == null) {
            if (entityData.get(HELD) >= 0) {
                entityData.set(HELD, -1);
            }
            return;
        }
        if (!in.isAlive() || in.level() != level || --heldLeft <= 0) {
            letGo(kind() == BeastKind.LOBSTER);
            return;
        }
        Vec3 at = grip(in);
        if (in instanceof ServerPlayer) { // (players move themselves: they are drawn there)
            in.setDeltaMovement(at.subtract(in.position()).scale(0.6).add(getDeltaMovement()));
        } else {
            in.setPos(at);
            in.setDeltaMovement(Vec3.ZERO);
        }
        in.hurtMarked = true;
        in.fallDistance = 0;
        if (in instanceof LivingEntity body && tickCount % 4 == 0) {
            CombatSystem.stun(body, 8);
        }
    }

    /** The bird with somebody in its feet and nobody on its back: to its caller if that is far, else up, and there it stays. */
    private void carry(ServerLevel level, LivingEntity owner) {
        if (kind() != BeastKind.BIRD) {
            return;
        }
        if (lifted == null) {
            lifted = position();
        }
        if (broughtBack || lifted.distanceTo(owner.position()) > FETCH) {
            broughtBack = true;
            Vec3 there = owner.position().add(owner.getLookAngle().multiply(1, 0, 1).normalize().scale(5 + getBbWidth() * 0.5)).add(0, 2.6 + held().getBbHeight(), 0), to = there.subtract(position());
            boolean over = to.horizontalDistance() < 2.5;
            fly(to.normalize().scale(Math.min(over ? 0.5 : 1.5, 0.15 + to.length() * 0.14)).add(0, !over && to.horizontalDistance() > 14 ? 0.35 : 0, 0), 0.25);
            if (over && Math.abs(to.y) < 1.6) {
                LivingEntity body = held() instanceof LivingEntity l ? l : null;
                letGo(false);
                if (body != null) {
                    CombatSystem.knockDown(body, 50);
                    Vfx.shockwave(level, body.position(), DUST, 3f);
                }
                artRest = kind().rest;
            } else {
                heldLeft = Math.max(heldLeft, 20);
            }
            return;
        }
        Vec3 to = lifted.add(0, 9 + 2 * size(), 0).add(Math.cos(tickCount * 0.05) * 1.2, Math.sin(tickCount * 0.11) * 0.5, Math.sin(tickCount * 0.05) * 1.2).subtract(position());
        fly(to.scale(0.12), 0.2);
        turnTo(owner.position());
    }

    /** It steps into a blow that was meant for its caller. True: it took it. */
    boolean shields(LivingEntity owner, DamageSource source, float amount) {
        if (kind() != BeastKind.PANDA || !isAlive() || act() == RISE || act() == SINK || act() == READY || act() == ART || act() == READY2 || act() == ART2 || distanceTo(owner) > 6.5 + getBbWidth() || source.getEntity() == null) {
            return false;
        }
        ServerLevel level = (ServerLevel) level();
        Vec3 from = source.getSourcePosition() != null ? source.getSourcePosition() : source.getEntity().position();
        Vec3 way = from.subtract(owner.position()).multiply(1, 0, 1);
        double far = way.length();
        if (far > 0.1) { // there, between the two
            Vec3 at = owner.position().add(way.normalize().scale(Math.min(far * 0.5, getBbWidth() * 0.5 + 0.9)));
            if (level.noCollision(this, getBoundingBox().move(at.subtract(position())).deflate(0.4, 0, 0.4).move(0, 0.3, 0))) {
                teleportTo(at.x, owner.getY(), at.z);
            }
        }
        turnTo(from);
        act(GUARD, 14);
        hurt(source, amount);
        RinneArts.sound(level, position(), NoirmSounds.RINNE_ARM_CATCH.get(), 1.6f, 0.6f);
        Vfx.burst(level, Vfx.spark(0xFFE6B0, 0.12f, 9), position().add(0, getBbHeight() * 0.5, 0), 16, 0.5, 0.35);
        return true;
    }

    @Override
    protected void tickDeath() {
        if (deathTime == 0 && level() instanceof ServerLevel level) {
            RinneBeasts.water(level, position(), kind().width * size(), false);
            RinneArts.sound(level, position(), NoirmSounds.RINNE_BEAST_SPLIT.get(), 1.2f, 0.6f);
        }
        if (++deathTime >= SINKS && !level().isClientSide() && !isRemoved()) {
            remove(RemovalReason.KILLED);
        }
    }

    @Override
    protected void dropAllDeathLoot(DamageSource source) {}

    // ---------------------------------------------------------------- somebody on its back

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.getUUID().equals(caller()) && hand == InteractionHand.MAIN_HAND && act() != RISE && act() != SINK) {
            if (player.isShiftKeyDown()) {
                if (!level().isClientSide()) {
                    sink();
                }
                return InteractionResult.sidedSuccess(level().isClientSide());
            }
            if (kind().rides && !isVehicle()) {
                if (!level().isClientSide()) {
                    player.setYRot(getYRot());
                    calm = Math.min(0, calm);
                    player.startRiding(this);
                    if (kind() == BeastKind.BIRD) { // there is room for all of you
                        level().getEntitiesOfClass(com.noirm.entity.SparringNinja.class, getBoundingBox().inflate(12), n -> n.isAlive() && player.getUUID().equals(n.leaderId()) && !n.isPassenger()).stream()
                                .sorted(java.util.Comparator.comparingDouble(player::distanceToSqr)).limit(5).forEach(n -> n.startRiding(this, true));
                    }
                }
                return InteractionResult.sidedSuccess(level().isClientSide());
            }
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player player && player.getUUID().equals(caller()) && kind().rides && act() != READY2 && act() != ART2 && act() != READY && act() != ART ? player : null;
    }

    @Override
    protected boolean canAddPassenger(Entity body) {
        return getPassengers().size() < (kind() == BeastKind.BIRD ? 6 : kind().rides ? 1 : 0) && act() != SINK;
    }

    /** Where they sit, in the model's pixels: ahead of its middle, to its side, over its feet. The bird has room for five behind you. */
    private Vec3 seat(int n) {
        return switch (kind()) {
            case BIRD -> n == 0 ? new Vec3(1, 0, 23.6) : new Vec3(-2.5 - (n - 1) / 2 * 3.6, (n - 1) % 2 == 0 ? 2.6 : -2.6, 21.4 - (n - 1) / 2 * 1.6);
            case CHAMELEON -> new Vec3(5.6, 0, 22.2);
            case DOG -> new Vec3(0.5, 0, 24.0);
            case RHINO -> new Vec3(-2.0, 0, 28.0);
            default -> new Vec3(-7.0, 0, 27.6);
        };
    }

    @Override
    public double getPassengersRidingOffset() {
        return seat(0).z * kind().scale * size() / 16;
    }

    @Override
    protected void positionRider(Entity body, Entity.MoveFunction move) {
        int n = getPassengers().indexOf(body);
        if (n < 0) {
            return;
        }
        float k = kind().scale * size() / 16f;
        Vec3 seat = seat(n), look = Vec3.directionFromRotation(0, yBodyRot), side = Vec3.directionFromRotation(0, yBodyRot - 90);
        Vec3 at = position().add(look.scale(seat.x * k)).add(side.scale(seat.y * k)).add(0, seat.z * k + body.getMyRidingOffset(), 0);
        move.accept(body, at.x, at.y, at.z);
    }

    @Override
    protected void tickRidden(Player rider, Vec3 input) {
        super.tickRidden(rider, input);
        if (kind() != BeastKind.BIRD) {
            float yaw = Mth.approachDegrees(getYRot(), rider.getYRot(), 11);
            setRot(yaw, rider.getXRot() * 0.4f);
            yRotO = yBodyRot = yHeadRot = getYRot();
        } else {
            setRot(Mth.approachDegrees(getYRot(), rider.getYRot(), 7), getXRot());
            yBodyRot = yHeadRot = getYRot();
        }
        rider.fallDistance = 0;
    }

    @Override
    protected Vec3 getRiddenInput(Player rider, Vec3 input) {
        if (kind() == BeastKind.BIRD) {
            return Vec3.ZERO;
        }
        float ahead = rider.zza;
        return new Vec3(rider.xxa * 0.4f, 0, ahead > 0 ? ahead : ahead * 0.4f);
    }

    @Override
    protected float getRiddenSpeed(Player rider) {
        return kind().pace * (rider.isSprinting() ? 1.35f : 0.85f);
    }

    @Override
    public void travel(Vec3 input) {
        if (kind() == BeastKind.BIRD) {
            if (isControlledByLocalInstance() && getControllingPassenger() instanceof Player rider) { // it goes where you look
                Vec3 look = rider.getLookAngle(), want = rider.zza > 0 ? Vec3.directionFromRotation(rider.getXRot(), getYRot()).scale(rider.isSprinting() ? 1.35 : 0.85)
                        : onGround() ? Vec3.ZERO : new Vec3(look.x, 0, look.z).normalize().scale(0.12);
                if (rider.zza < 0) {
                    want = new Vec3(0, -0.3, 0);
                }
                Vec3 v = getDeltaMovement().lerp(want, 0.10);
                setDeltaMovement(v);
                setXRot((float) -(Mth.atan2(v.y, Math.max(0.05, v.horizontalDistance())) * Mth.RAD_TO_DEG));
            }
            if (isControlledByLocalInstance() || isEffectiveAi()) {
                move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
                setDeltaMovement(getDeltaMovement().scale(0.98));
            }
            calculateEntityAnimation(true);
            return;
        }
        super.travel(input);
    }

    @Override
    public boolean onClimbable() {
        return false;
    }

    // ---------------------------------------------------------------- its caller behind its eyes

    @Override
    public boolean lentTo(ServerPlayer player) {
        return player.getUUID().equals(caller()) && act() != SINK && act() != RISE;
    }

    @Override
    public boolean drive(GazePackets.Drive in) {
        if (act() == READY || act() == ART || act() == READY2 || act() == ART2) {
            return true;
        }
        if (kind() != BeastKind.BIRD) {
            return false;
        }
        Vec3 look = Vec3.directionFromRotation(in.pitch(), in.yaw()), side = Vec3.directionFromRotation(0, in.yaw() - 90);
        Vec3 want = look.scale(in.forward() * 0.95).add(side.scale(in.strafe() * 0.5)).add(0, in.jump() ? 0.5 : 0, 0);
        fly(want.lengthSqr() < 0.01 ? new Vec3(0, 0.01 * Math.sin(tickCount * 0.1), 0) : want, 0.2);
        setYRot(in.yaw());
        setYBodyRot(in.yaw());
        setYHeadRot(in.yaw());
        return true;
    }

    @Override
    public boolean strike(boolean heavy) {
        ServerLevel level = (ServerLevel) level();
        if (act() != NONE) {
            return true;
        }
        if (heavy && artRest <= kind().rest / 2) {
            begin(level, getEyePosition().add(getLookAngle().scale(24)));
        } else if (biteRest <= 10) {
            aim = getEyePosition().add(getLookAngle().scale(3));
            act(BITE, BITES);
            biteRest = 24;
            RinneArts.sound(level, position(), NoirmSounds.RINNE_BEAST_VOICE.get(), 1f, getVoicePitch());
        }
        return true;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("beast.noirm.wheel." + kind().key());
    }

    static final Vfx.Palette PALE = new Vfx.Palette(0xFFFFFF, 0xB9A4FF, 0x1A1030, 0xD9CCFF), DUST = new Vfx.Palette(0xE8DCC8, 0xA89880, 0x3A3228, 0xD8C8B0);
}
