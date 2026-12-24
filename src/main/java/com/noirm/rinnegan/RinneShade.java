package com.noirm.rinnegan;

import com.noirm.jutsu.JutsuEffects;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/**
 * An unseen shadow (docs/WAVE_RINNEGAN.md, "The shadows"): one of the figures that stand beside whoever wears two ringed eyes, in a
 * world of their own. Only eyes with the same rings see it and only their hands touch it. Everybody else has the footprints, the rain
 * that stops on something, the animals that back away, and half a second of silence before it strikes.
 */
public class RinneShade extends Entity {
    public enum Mood { STANDS, RUNS, WINDS, STRIKES, FALLS }

    /** The silence before a blow, the blow itself, and the breath after it (ticks). */
    public static final int WINDS = 10, STRIKES = 8, BREATH = 26;
    public static final double REACH = 2.1, SPEED = 0.62;
    public static final float DAMAGE = 9f, HEALTH = 30f;
    /** Who wears it: the client says whether these eyes see it (set there). */
    public static Predicate<RinneShade> seen = shade -> false;
    /** On the client: one is gone, and what was drawn of it can go too (set there). */
    public static java.util.function.Consumer<RinneShade> left = shade -> {};

    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(RinneShade.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MOOD = SynchedEntityData.defineId(RinneShade.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PLACE = SynchedEntityData.defineId(RinneShade.class, EntityDataSerializers.INT);

    /** How far from a place they were told to keep they go for somebody. */
    static final double GUARDS = 12;

    private LivingEntity owner, prey;
    /** The place it was told to keep, or null: it stays with its owner. */
    private Vec3 post;
    private float power = 1f, health = HEALTH;
    private int moodFor, lives = 600;
    private long rests;
    /** On the client: ticks of the mood it is in, how far it has run, and what is to be drawn of it ({@code ShadeView}). */
    public int moodAge;
    public float run, runBefore;
    public Object drawn;
    /** On the client: the copy of its owner it is drawn as ({@code Doubles}). */
    public Object drawnAs;

    public RinneShade(EntityType<? extends RinneShade> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    static RinneShade rises(LivingEntity owner, int place, int of, float power, int lives) {
        ServerLevel level = (ServerLevel) owner.level();
        RinneShade shade = RinneThings.SHADE.get().create(level);
        if (shade == null) {
            return null;
        }
        shade.owner = owner;
        shade.power = power;
        shade.lives = lives;
        shade.health = HEALTH * power;
        shade.entityData.set(OWNER, owner.getId());
        shade.entityData.set(PLACE, place * 16 + of);
        shade.setPos(owner.position());
        shade.setYRot(owner.getYRot());
        level.addFreshEntity(shade);
        return shade;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(OWNER, 0);
        entityData.define(MOOD, 0);
        entityData.define(PLACE, 1);
    }

    public Mood mood() {
        return Mood.values()[Mth.clamp(entityData.get(MOOD), 0, Mood.values().length - 1)];
    }

    /** Whose it is, by entity id. */
    public int ownerId() {
        return entityData.get(OWNER);
    }

    public LivingEntity owner() {
        return owner;
    }

    LivingEntity prey() {
        return prey;
    }

    /** At this one, whatever else there is; null: whoever is worth it. */
    void at(LivingEntity prey) {
        this.prey = prey;
        post = null;
    }

    /** It stands guard round {@code place}, whoever comes near is its business. */
    void keep(Vec3 place) {
        prey = null;
        post = place;
    }

    Vec3 post() {
        return post;
    }

    private void mood(Mood mood) {
        if (mood != mood()) {
            entityData.set(MOOD, mood.ordinal());
            moodFor = 0;
        }
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MOOD.equals(key)) {
            moodAge = 0;
        }
    }

    // ---------------------------------------------------------------- what it does

    @Override
    public void tick() {
        super.tick();
        moodAge++;
        if (!(level() instanceof ServerLevel level)) {
            runBefore = run;
            run += (float) position().subtract(xo, yo, zo).horizontalDistance();
            return;
        }
        if (owner == null || !owner.isAlive() || owner.level() != level || --lives <= 0 || !Rinnegan.isOpen(owner)) {
            fades(level);
            return;
        }
        moodFor++;
        if (mood() == Mood.WINDS || mood() == Mood.STRIKES) {
            strikes(level);
            return;
        }
        if (prey != null && (!prey.isAlive() || prey.level() != level || prey.distanceTo(owner) > 90 || post != null && prey.position().distanceTo(post) > GUARDS * 1.8)) {
            prey = null;
        }
        if (prey == null && tickCount % 6 == 0) {
            prey = RinneShades.worth(this);
        }
        boolean goes = prey != null && level.getGameTime() >= rests;
        Vec3 to = goes ? behind(prey) : beside();
        double far = position().multiply(1, 0, 1).distanceTo(to.multiply(1, 0, 1));
        if (goes && position().distanceTo(prey.position()) < REACH + prey.getBbWidth() / 2 && far < 1.4) {
            mood(Mood.WINDS);
            face(prey.position());
            RinneShades.hush(prey);
            return;
        }
        if (position().distanceTo(owner.position()) > 110) {
            post = null;
            setPos(owner.position());
        }
        if (far > 0.35) {
            double step = Math.min(far, Math.min(SPEED * (goes ? 1.0 : Math.min(1.0, 0.35 + far * 0.12)), far * 0.6 + 0.08));
            Vec3 way = to.subtract(position()).multiply(1, 0, 1).normalize();
            // they don't run into each other
            for (RinneShade other : level.getEntitiesOfClass(RinneShade.class, getBoundingBox().inflate(0.9), s -> s != this && s.owner == owner)) {
                way = way.add(position().subtract(other.position()).multiply(1, 0, 1).normalize().scale(0.5));
            }
            walk(way.normalize().scale(step));
            face(position().add(way));
            mood(step > 0.06 ? Mood.RUNS : Mood.STANDS);
        } else {
            walk(Vec3.ZERO);
            mood(Mood.STANDS);
            setYRot(Mth.rotLerp(0.3f, getYRot(), post == null ? owner.getYHeadRot() : (float) (Mth.atan2(getZ() - post.z, getX() - post.x) * Mth.RAD_TO_DEG) - 90f));
        }
        traces(level);
    }

    /** A wing on each side of its owner, never right behind: from there one looks at the fight. */
    private Vec3 beside() {
        int at = entityData.get(PLACE), place = at / 16, of = Math.max(1, at % 16);
        if (post != null) { // round what they keep, their backs to it
            float q = Mth.TWO_PI * place / of + level().getGameTime() * 0.004f;
            return post.add(Mth.cos(q) * 3.2, 0, Mth.sin(q) * 3.2);
        }
        float yaw = owner.getYHeadRot() * Mth.DEG_TO_RAD, side = place % 2 == 0 ? 1 : -1, row = place / 2;
        float out = side * (1.7f + 1.45f * row), back = -0.35f + 0.55f * row;
        return owner.position().add(Mth.cos(yaw) * out + Mth.sin(yaw) * back, 0, Mth.sin(yaw) * out - Mth.cos(yaw) * back);
    }

    /** Where it wants to stand for its blow: at their back, each a little to another side. */
    private Vec3 behind(LivingEntity body) {
        int at = entityData.get(PLACE), place = at / 16, of = Math.max(1, at % 16);
        float a = (body.yBodyRot + 180f + (place - (of - 1) / 2f) * 46f) * Mth.DEG_TO_RAD;
        double far = 1.0 + body.getBbWidth() / 2;
        return body.position().add(-Mth.sin(a) * far, 0, Mth.cos(a) * far);
    }

    private void face(Vec3 at) {
        Vec3 to = at.subtract(position());
        if (to.horizontalDistanceSqr() > 1e-4) {
            setYRot((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f);
        }
    }

    /** One step, on whatever ground there is; walls are nothing in its world. */
    private void walk(Vec3 step) {
        Vec3 to = position().add(step);
        double high = post != null && prey == null ? post.y : Math.max(owner.getY(), prey == null ? -1000 : prey.getY());
        HitResult ground = level().clip(new ClipContext(to.add(0, 1.3, 0), to.add(0, -5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
        double y = ground.getType() == HitResult.Type.MISS ? Mth.approach((float) getY(), (float) high, 0.4f) : ground.getLocation().y;
        setPos(to.x, Mth.approach((float) getY(), (float) y, 0.7f), to.z);
    }

    private void strikes(ServerLevel level) {
        if (prey == null || !prey.isAlive()) {
            mood(Mood.STANDS);
            return;
        }
        if (mood() == Mood.WINDS) {
            if (position().distanceTo(prey.position()) > REACH * 1.9 + prey.getBbWidth() / 2) { // they got away from what they couldn't see
                mood(Mood.RUNS);
                return;
            }
            face(prey.position());
            Vec3 to = behind(prey).subtract(position()).multiply(1, 0, 1);
            walk(to.scale(0.3));
            if (moodFor >= WINDS) {
                mood(Mood.STRIKES);
                RinneShades.blow(this, prey, DAMAGE * power);
            }
        } else if (moodFor >= STRIKES) {
            rests = level.getGameTime() + BREATH + random.nextInt(16);
            mood(Mood.STANDS);
        }
    }

    /** What the world shows of it: dust under its steps, rain that stops on it, animals that go. */
    private void traces(ServerLevel level) {
        BlockPos under = BlockPos.containing(getX(), getY() - 0.2, getZ());
        BlockState ground = level.getBlockState(under);
        if (mood() == Mood.RUNS && tickCount % 4 == 0 && !ground.isAir()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX(), getY() + 0.05, getZ(), 3, 0.12, 0.02, 0.12, 0.03);
        }
        if (tickCount % 3 == 0 && level.isRainingAt(blockPosition().above(2))) {
            level.sendParticles(ParticleTypes.RAIN, getX(), getY() + 1.85, getZ(), 3, 0.16, 0.02, 0.16, 0);
            level.sendParticles(ParticleTypes.RAIN, getX(), getY() + 1.45, getZ(), 3, 0.3, 0.02, 0.3, 0);
        }
        if (tickCount % 20 == entityData.get(PLACE) % 20) {
            for (Animal animal : level.getEntitiesOfClass(Animal.class, getBoundingBox().inflate(7), a -> a.isAlive() && !(a instanceof net.minecraft.world.entity.TamableAnimal t && t.isOwnedBy(owner)))) {
                Vec3 away = animal.position().subtract(position()).multiply(1, 0, 1);
                away = away.lengthSqr() < 0.1 ? new Vec3(1, 0, 0) : away.normalize();
                Vec3 to = animal.position().add(away.scale(6));
                animal.getNavigation().moveTo(to.x, to.y, to.z, 1.2);
                animal.getLookControl().setLookAt(getX(), getEyeY(), getZ());
            }
        }
    }

    /** Back into its owner's shade. */
    void fades(ServerLevel level) {
        if (!isRemoved()) {
            level.sendParticles(ParticleTypes.WHITE_ASH, getX(), getY() + 1, getZ(), 12, 0.2, 0.6, 0.2, 0.01);
            discard();
        }
    }

    /** It took a blow that wasn't meant for it, and everybody sees that something stood there. */
    void breaks(ServerLevel level) {
        Rinnegan.ripple(level, position().add(0, 1, 0), 0.2f, 3.6f, 14, 0.9f, 0.5f, 0xCDBEFF, 0);
        Vfx.radial(level, Vfx.shard(0xCDBEFF, 0.3f, 26), position().add(0, 1, 0), 22, 0.32);
        level.playSound(null, getX(), getY(), getZ(), NoirmSounds.RINNE_UNSEEN.get(), SoundSource.PLAYERS, 1.2f, 0.7f);
        discard();
    }

    // ---------------------------------------------------------------- only the same eyes touch it

    @Override
    public boolean isPickable() {
        return !isRemoved() && level().isClientSide() && seen.test(this);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isRemoved() || !(level() instanceof ServerLevel level) || !(source.getEntity() instanceof LivingEntity by) || by == owner || !Rinnegan.seesUnseen(by)) {
            return false;
        }
        health -= amount;
        if (health <= 0) {
            breaks(level);
        } else {
            Rinnegan.ripple(level, position().add(0, 1, 0), 0.2f, 1.6f, 8, 0.5f, 0.3f, 0xCDBEFF, 0);
        }
        return true;
    }

    @Override
    public boolean isInvisibleTo(net.minecraft.world.entity.player.Player player) {
        return !Rinnegan.seesUnseen(player);
    }

    @Override
    public boolean broadcastToPlayer(ServerPlayer player) {
        return true; // (everybody's world has to know where the footprints are)
    }

    @Override
    public void onClientRemoval() {
        super.onClientRemoval();
        left.accept(this);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
