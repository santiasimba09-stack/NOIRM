package com.noirm.rinnegan;

import com.noirm.combat.CombatSystem;
import com.noirm.genjutsu.GazePower;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.world.Destruction;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Utsuro, the Hollow: forty blocks of dead wood that come up out of the ground behind whoever calls, and sit there for a minute. Its
 * nine eyes are shut. What it breathes out flies through whoever is against its caller, takes their chakra and then their life, and
 * comes home into its mouth: and one more eye opens. Whoever comes too near is under its hands; whoever is too great to be breathed
 * away is held by its chains. With all nine open it lets everything go at once.
 */
public class RinneHusk extends Entity implements Kin.Called {
    /** The model's pixels in blocks. */
    public static final float SCALE = 2.5f, PIXEL = SCALE / 16f;
    /** Ticks of its life: the ground swells, one hand, the other, the head is out, the eye opens; and how long it sits and takes to sink. */
    public static final int HAND = 26, OTHER = 42, HEAD = 112, WAKES = 132, SITS = 1200, SINKS = 90;
    public static final int EYES = 9;
    /** What it is doing. */
    public static final int STILL = 0, BREATHES = 1, SLAMS_RIGHT = 2, SLAMS_LEFT = 3, CHAINS = 4, LETS_GO = 5;
    /** Into each of them: when the breath leaves, the palm lands, the chains bite. */
    public static final int OUT = 16, LANDS = 18, BITE = 10, HOLDS = 130;
    private static final float LIFE = 420f;
    private static final double SIGHT = 76;

    private static final EntityDataAccessor<Long> BORN = SynchedEntityData.defineId(RinneHusk.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> LEAVES = SynchedEntityData.defineId(RinneHusk.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> SINCE = SynchedEntityData.defineId(RinneHusk.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> FACE = SynchedEntityData.defineId(RinneHusk.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HURT = SynchedEntityData.defineId(RinneHusk.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> OPEN = SynchedEntityData.defineId(RinneHusk.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LOOKS = SynchedEntityData.defineId(RinneHusk.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(RinneHusk.class, EntityDataSerializers.INT);
    /** Where the palm comes down or the breath goes; whom the chains hold, and since when. */
    private static final EntityDataAccessor<org.joml.Vector3f> SPOT = SynchedEntityData.defineId(RinneHusk.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> HELD = SynchedEntityData.defineId(RinneHusk.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> HELD_AT = SynchedEntityData.defineId(RinneHusk.class, EntityDataSerializers.LONG);

    /** The client's own: how it looks from one picture to the next. */
    public Object seen;

    private LivingEntity caller, held;
    private UUID callerId;
    private float power = 1f, life = LIFE;
    private long rests, breathed, chained;
    private Vec3 told, palm;
    private LivingEntity toldAt;

    public RinneHusk(EntityType<? extends RinneHusk> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        noCulling = true;
    }

    // ---------------------------------------------------------------- it is called

    /** Where it would come up: behind {@code caller}, under open sky. Null: there is no room for it. */
    static Vec3 place(LivingEntity caller) {
        ServerLevel level = (ServerLevel) caller.level();
        Vec3 look = Vec3.directionFromRotation(0, caller.getYRot());
        for (float turn : new float[] {0, 0.6f, -0.6f, 1.2f, -1.2f}) {
            Vec3 at = caller.position().subtract(look.yRot(turn).scale(25));
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x), Mth.floor(at.z));
            if (y > level.getMinBuildHeight() + 2 && Math.abs(y - caller.getY()) < 24) {
                return new Vec3(at.x, y, at.z);
            }
        }
        return null;
    }

    public static RinneHusk call(LivingEntity caller, Vec3 at, float power) {
        ServerLevel level = (ServerLevel) caller.level();
        RinneHusk husk = RinneThings.HUSK.get().create(level);
        husk.caller = caller;
        husk.callerId = caller.getUUID();
        husk.power = power;
        husk.life = LIFE * power;
        husk.setPos(at);
        husk.entityData.set(FACE, caller.getYRot());
        husk.entityData.set(BORN, level.getGameTime());
        level.addFreshEntity(husk);
        RinneArts.pose(caller, "husk_up", 120);
        RinneArts.sound(level, at, NoirmSounds.RINNE_HUSK.get(), 6f, 1f);
        Rinnegan.ripple(level, at.add(0, 0.2, 0), 2f, 34f, 60, 1.2f, 2.2f, RinnePath.OUTER.color(), RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
        for (PathfinderMob animal : level.getEntitiesOfClass(PathfinderMob.class, new AABB(at, at).inflate(56), m -> m instanceof net.minecraft.world.entity.animal.Animal)) { // every animal knows
            Vec3 away = animal.position().subtract(at).multiply(1, 0, 1).normalize().scale(24).add(animal.position());
            animal.getNavigation().moveTo(away.x, away.y, away.z, 1.8);
        }
        return husk;
    }

    /** The one {@code caller} has out, or null. */
    public static RinneHusk of(LivingEntity caller) {
        return caller.level().getEntitiesOfClass(RinneHusk.class, caller.getBoundingBox().inflate(200), h -> h.isAlive() && h.leaves() == 0 && caller.getUUID().equals(h.callerId)).stream().findFirst().orElse(null);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(BORN, 0L);
        entityData.define(LEAVES, 0L);
        entityData.define(SINCE, 0L);
        entityData.define(FACE, 0f);
        entityData.define(HURT, 0f);
        entityData.define(OPEN, 0);
        entityData.define(LOOKS, -1);
        entityData.define(ACT, STILL);
        entityData.define(SPOT, new org.joml.Vector3f());
        entityData.define(HELD, -1);
        entityData.define(HELD_AT, 0L);
    }

    @Override
    public UUID caller() {
        return callerId;
    }

    public float age(float partial) {
        return level().getGameTime() - entityData.get(BORN) + partial;
    }

    public long leaves() {
        return entityData.get(LEAVES);
    }

    public float leaving(float partial) {
        return leaves() == 0 ? -1 : level().getGameTime() - leaves() + partial;
    }

    public float face() {
        return entityData.get(FACE);
    }

    /** How many of its eyes are open. */
    public int open() {
        return entityData.get(OPEN);
    }

    /** 0-1: how broken it is. */
    public float hurtShare() {
        return entityData.get(HURT);
    }

    public int looksAt() {
        return entityData.get(LOOKS);
    }

    public int act() {
        return entityData.get(ACT);
    }

    /** Ticks into what it does. */
    public float into(float partial) {
        return level().getGameTime() - entityData.get(SINCE) + partial;
    }

    private void act(int what, int rest) {
        entityData.set(ACT, what);
        entityData.set(SINCE, level().getGameTime());
        rests = level().getGameTime() + rest;
    }

    private Vec3 front() {
        return Vec3.directionFromRotation(0, face());
    }

    /** A place of the model (pixels: right, up, forward) in the world. */
    public Vec3 at(double right, double up, double forward) {
        Vec3 f = front();
        return position().add(f.yRot(-Mth.HALF_PI).scale(right * PIXEL)).add(f.scale(forward * PIXEL)).add(0, up * PIXEL, 0);
    }

    public Vec3 mouth() {
        return at(0, 176, 44);
    }

    // ---------------------------------------------------------------- it lives

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        long now = level.getGameTime();
        int age = (int) age(0);
        if (leaves() > 0) {
            if (now - leaves() > SINKS) {
                discard();
            } else if (now - leaves() < 60 && tickCount % 6 == 0) {
                shake(level, 0.5f);
            }
            return;
        }
        if (caller == null || !caller.isAlive() || caller.isRemoved() || caller.level() != level || caller.distanceTo(this) > 170 || age > WAKES + SITS) {
            sink();
            return;
        }
        if (age <= WAKES) {
            rises(level, age);
            return;
        }
        if (held != null) {
            holds(level, now);
        }
        int into = (int) into(0);
        switch (act()) {
            case BREATHES -> {
                if (into == OUT) {
                    breath(level);
                }
            }
            case SLAMS_RIGHT, SLAMS_LEFT -> {
                if (into == LANDS) {
                    lands(level);
                }
            }
            case CHAINS -> {
                if (into == BITE) {
                    bite(level);
                }
            }
            case LETS_GO -> {
                if (into >= 30 && into <= 62 && into % 4 == 2) {
                    LivingEntity prey = prey(level).stream().skip((into - 30) / 4).findFirst().orElse(null);
                    float turn = (into - 46) / 16f;
                    RinneBreath.fly(this, caller, prey, mouth(), front().yRot(turn * 1.4f).add(0, 0.25, 0), power * 1.4f);
                }
                if (into == 80) { // and is empty again
                    entityData.set(OPEN, 1);
                }
            }
            default -> { }
        }
        if (act() != STILL && now >= rests - 6) {
            entityData.set(ACT, STILL);
        }
        if (now >= rests) {
            decide(level, now);
        }
    }

    private void shake(ServerLevel level, float much) {
        Vfx.quake(level, position(), much, 10);
    }

    /** The ground swells, two hands, a head that looks at the horizon, one eye. */
    private void rises(ServerLevel level, int age) {
        if (age % 5 == 0 && age < HEAD) {
            shake(level, 0.35f + 0.5f * age / HEAD);
            for (int i = 0; i < 10; i++) {
                float a = level.random.nextFloat() * Mth.TWO_PI, r = 6 + level.random.nextFloat() * 14;
                BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(getX() + Mth.cos(a) * r, getY(), getZ() + Mth.sin(a) * r)).below();
                level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, level.getBlockState(p)), p.getX() + 0.5, p.getY() + 1.2, p.getZ() + 0.5, 14, 1.2, 0.5, 1.2, 0.25);
            }
        }
        if (age >= 8 && age < 8 + 40) { // what stands where it comes up goes, a ring at a time
            clear(level, (age - 8) * 0.44f, (age - 7) * 0.44f);
        }
        if (age == HAND + 12 || age == OTHER + 12) {
            int side = age == HAND + 12 ? 1 : -1;
            Vec3 palm = at(side * 58, 4, 92);
            RinneArts.sound(level, palm, NoirmSounds.RINNE_HUSK_STEP.get(), 5f, side > 0 ? 1f : 0.9f);
            slam(level, palm, 7f, 8f * power);
        }
        if (age == WAKES - 12) {
            entityData.set(OPEN, 1);
            RinneArts.sound(level, mouth(), NoirmSounds.RINNE_BOWL.get(), 5f, 0.5f);
            Rinnegan.ripple(level, at(0, 212, 36), 0.5f, 26f, 26, 1.1f, 1.8f, RinnePath.OUTER.color(), 0);
        }
        rests = level.getGameTime() + 20;
    }

    private void clear(ServerLevel level, float from, float to) {
        List<BlockPos> gone = new ArrayList<>();
        int r = Mth.ceil(to);
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d < from || d >= to) {
                    continue;
                }
                for (int y = 0; y < 26; y++) {
                    BlockPos p = blockPosition().offset(x, y, z);
                    if (!level.getBlockState(p).isAir() && Destruction.uproot(level, p, 6f)) {
                        gone.add(p);
                    }
                }
            }
        }
        Destruction.settle(level, gone);
    }

    /** Whoever it is after, the nearest to its caller first. */
    private List<LivingEntity> prey(ServerLevel level) {
        List<LivingEntity> all = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, new AABB(position(), position()).inflate(SIGHT, 60, SIGHT),
                e -> e.isAlive() && (RinneBells.against(caller, e) || e == caller.getLastHurtMob() && fair(e) && caller.tickCount - caller.getLastHurtMobTimestamp() < 400)));
        all.sort(Comparator.comparingDouble(e -> e.distanceToSqr(caller)));
        return all;
    }

    private boolean fair(LivingEntity e) {
        return e != null && e.isAlive() && e.level() == level() && !Kin.with(caller, e) && !(e instanceof Player p && (p.isCreative() || p.isSpectator()));
    }

    private void decide(ServerLevel level, long now) {
        List<LivingEntity> all = prey(level);
        LivingEntity first = fair(toldAt) ? toldAt : all.isEmpty() ? null : all.get(0);
        if (open() >= EYES) {
            act(LETS_GO, 150);
            RinneArts.sound(level, mouth(), NoirmSounds.RINNE_HUSK.get(), 6f, 1.25f);
            shake(level, 0.8f);
            return;
        }
        if (told != null) {
            entityData.set(LOOKS, toldAt == null ? -1 : toldAt.getId());
            act(BREATHES, 60);
            RinneArts.sound(level, mouth(), NoirmSounds.RINNE_SOUL.get(), 4f, 0.5f);
            return;
        }
        entityData.set(LOOKS, first == null ? -1 : first.getId());
        if (first == null) {
            rests = now + 10;
            return;
        }
        for (LivingEntity near : all) { // under its hands
            Vec3 off = near.position().subtract(position());
            double ahead = off.dot(front()), right = off.dot(front().yRot(-Mth.HALF_PI));
            if (ahead > 6 && ahead < 30 && Math.abs(right) < 22 && Math.abs(off.y) < 8) {
                palm = near.position();
                entityData.set(SPOT, palm.toVector3f());
                act(right > 0 ? SLAMS_RIGHT : SLAMS_LEFT, 52);
                RinneArts.sound(level, palm, NoirmSounds.RINNE_BELL_LOWER.get(), 3f, 0.6f);
                return;
            }
        }
        LivingEntity great = all.stream().filter(e -> GazePower.fortress(e) || e.getMaxHealth() >= 150).findFirst().orElse(null);
        if (great != null && held == null && now > chained + 320) {
            held = great;
            chained = now;
            entityData.set(HELD, great.getId());
            entityData.set(HELD_AT, now);
            entityData.set(LOOKS, great.getId());
            act(CHAINS, 40);
            RinneArts.sound(level, mouth(), SoundEvents.CHAIN_PLACE, 5f, 0.4f);
            return;
        }
        if (now > breathed + 70) {
            act(BREATHES, 60);
            RinneArts.sound(level, mouth(), NoirmSounds.RINNE_SOUL.get(), 4f, 0.5f);
        } else {
            rests = now + 10;
        }
    }

    /** What the caller wants: breathe there. */
    void tell(LivingEntity prey, Vec3 at) {
        toldAt = prey;
        told = at;
        rests = Math.min(rests, level().getGameTime() + 1);
    }

    private void breath(ServerLevel level) {
        breathed = level.getGameTime();
        List<LivingEntity> all = prey(level);
        if (fair(toldAt)) {
            all.remove(toldAt);
            all.add(0, toldAt);
        }
        int n = 1 + open() / 3;
        for (int i = 0; i < n; i++) {
            LivingEntity prey = i < all.size() ? all.get(i) : all.isEmpty() ? null : all.get(0);
            Vec3 to = prey != null ? prey.getEyePosition() : told != null ? told : at(0, 0, 200);
            Vec3 way = to.subtract(mouth()).normalize().yRot((i - (n - 1) / 2f) * 0.6f).add(0, 0.35, 0);
            RinneBreath fly = RinneBreath.fly(this, caller, prey, mouth(), way, power);
            if (prey == null) {
                fly.toward(to);
            }
        }
        told = null;
        toldAt = null;
        shake(level, 0.3f);
    }

    /** A palm comes down. */
    private void lands(ServerLevel level) {
        Vec3 at = palm == null ? at(act() == SLAMS_RIGHT ? 58 : -58, 0, 92) : palm;
        RinneArts.sound(level, at, NoirmSounds.RINNE_HUSK_STEP.get(), 5f, 1f);
        slam(level, at, 7.5f, 22f * power);
        Destruction.crater(level, at, 4.5f, 5f);
    }

    /** Where the last palm came down. */
    public Vec3 spot() {
        return new Vec3(entityData.get(SPOT));
    }

    private void slam(ServerLevel level, Vec3 at, float reach, float harm) {
        Rinnegan.ripple(level, at.add(0, 0.2, 0), 1f, reach * 1.6f, 14, 1.2f, 1.4f, 0xD8CCB0, RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
        shake(level, 0.9f);
        for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(reach, 5, reach), e -> e != caller && fair(e))) {
            double d = body.position().distanceTo(at);
            float share = (float) Mth.clamp(1.25 - d / reach, 0.2, 1);
            JutsuEffects.hit(caller, body, harm * share, 0f, 40f * share, 20, Vec3.ZERO);
            body.setDeltaMovement(body.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.7 * share).add(0, 0.75 * share, 0));
            body.hurtMarked = true;
        }
    }

    /** Chains out of both irons, round whoever is too great for anything else. */
    private void bite(ServerLevel level) {
        if (!fair(held)) {
            loose();
            return;
        }
        level.playSound(null, held.getX(), held.getY(), held.getZ(), SoundEvents.CHAIN_FALL, net.minecraft.sounds.SoundSource.PLAYERS, 5f, 0.5f);
        Rinnegan.ripple(level, held.getBoundingBox().getCenter(), held.getBbWidth() * 2f, 0.5f, 12, 1f, 1f, RinnePath.OUTER.color(), 0);
    }

    private void holds(ServerLevel level, long now) {
        if (!fair(held) || now > chained + BITE + HOLDS || held.distanceTo(this) > 120) {
            loose();
            return;
        }
        if (now < chained + BITE) {
            return;
        }
        held.setDeltaMovement(0, Math.min(0, held.getDeltaMovement().y), 0);
        if (held instanceof net.minecraft.world.entity.Mob mob) {
            mob.getNavigation().stop();
        }
        if (now % 20 == 0) {
            CombatSystem.stun(held, 24);
            RinneBell.drain(held, 0.06f);
        }
    }

    private void loose() {
        held = null;
        entityData.set(HELD, -1);
    }

    /** Whom its chains hold, or -1; and for how many ticks they have. */
    public int holds() {
        return entityData.get(HELD);
    }

    public float holdsFor(float partial) {
        return level().getGameTime() - entityData.get(HELD_AT) + partial;
    }

    /** What it breathed out has come home, full. */
    void fed(int meals) {
        if (leaves() == 0 && meals > 0 && level() instanceof ServerLevel level) {
            entityData.set(OPEN, Math.min(EYES, open() + meals));
            RinneArts.sound(level, mouth(), NoirmSounds.RINNE_BOWL.get(), 4f, 0.45f + 0.06f * open());
            Rinnegan.ripple(level, at(0, 84, 14), 0.5f, 9f, 18, 1f, 1.2f, RinnePath.OUTER.color(), 0);
            if (caller != null) {
                caller.heal(caller.getMaxHealth() * 0.08f * meals);
            }
        }
    }

    void sink() {
        if (leaves() == 0) {
            entityData.set(LEAVES, level().getGameTime());
            loose();
            if (level() instanceof ServerLevel level) {
                RinneArts.sound(level, position(), NoirmSounds.RINNE_HUSK.get(), 4f, 0.7f);
                Rinnegan.ripple(level, position().add(0, 0.2, 0), 30f, 2f, 50, 1f, 2f, RinnePath.OUTER.color(), RinnePackets.Ripple.FLAT);
            }
        }
    }

    // ---------------------------------------------------------------- it can be broken

    @Override
    public boolean isPickable() {
        return isAlive() && leaves() == 0;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!(level() instanceof ServerLevel level) || leaves() > 0 || age(0) < WAKES || source.getEntity() != null && callerId != null && Kin.head(source.getEntity()).equals(callerId)) {
            return false;
        }
        life -= amount;
        entityData.set(HURT, Mth.clamp(1f - life / (LIFE * power), 0f, 1f));
        level.playSound(null, getX(), getY() + 6, getZ(), SoundEvents.WOOD_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 3f, 0.45f);
        if (life <= 0) {
            RinneArts.sound(level, position(), NoirmSounds.RINNE_ARM_BREAK.get(), 5f, 0.45f);
            sink();
        }
        return true;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return true;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
