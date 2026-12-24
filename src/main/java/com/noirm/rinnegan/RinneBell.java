package com.noirm.rinnegan;

import com.noirm.combat.CombatSystem;
import com.noirm.dna.HashiramaCells;
import com.noirm.entity.SparringNinja;
import com.noirm.genjutsu.GazePower;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The judge of the dead: a temple bell of bronze with a face. Three knocks, a shadow that opens its eyes over somebody, and it comes
 * down over them, rings once, and hums: first their chakra goes, then their life. It has a crack, somewhere else every time, and one
 * very heavy blow there breaks all of it. The same bell can come down over the crew, and then everything runs backwards: the hum
 * swells, and on the clean strike at the end all wounds close.
 *
 * <p>The entity stands where the bell will stand; how high it hangs is a matter of its age ({@link #lift}).
 */
public class RinneBell extends Entity {
    /** Ticks of its life when it judges: the place is fixed (until then it follows them), it comes down, it rings, it fades, it is gone. */
    public static final int LOCK = 14, FALLS = 21, RINGS = 31, FADES = 104, GONE = 142;
    /** And when it mends: it is down, it rings, it fades, it is gone. */
    public static final int M_FALLS = 2, M_DOWN = 18, M_RINGS = 58, M_FADES = 74, M_GONE = 104;
    /** How long the pieces lie about. */
    public static final int PIECES = 70;
    /** How much higher than wide (half its width) it is, how high it hangs before it comes down, and how thick its wall is. */
    public static final float TALL = 2.75f, HANGS = 2.2f, WALL = 0.09f;
    /** A blow this heavy breaks it at the crack (within {@link #NEAR} degrees); anywhere else it takes far more. */
    public static final float BREAKS = 15f, BREAKS_ANYWHERE = 45f, NEAR = 55f;
    /** What the strike and the hum take: shares of all the chakra somebody can hold, then of their life (of a great one's). */
    public static final float TEARS = 0.45f, HUMS = 0.10f, LIFE = 0.075f, GREAT_LIFE = 0.012f;
    private static final int HUM = 10;

    private static final EntityDataAccessor<Boolean> MENDS = SynchedEntityData.defineId(RinneBell.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(RinneBell.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> FACE = SynchedEntityData.defineId(RinneBell.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> CRACK = SynchedEntityData.defineId(RinneBell.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Long> BORN = SynchedEntityData.defineId(RinneBell.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> BROKEN = SynchedEntityData.defineId(RinneBell.class, EntityDataSerializers.LONG);

    /** While it asks "guilty?": the id of whoever may answer (0: it doesn't ask), and what it heard in them. Its hour stands still so long. */
    private static final EntityDataAccessor<Integer> ASKS = SynchedEntityData.defineId(RinneBell.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HEARS = SynchedEntityData.defineId(RinneBell.class, EntityDataSerializers.INT);
    /** The word that was said: 0 none, 1 guilty, 2 not. And whether it is one that hangs at home for good. */
    private static final EntityDataAccessor<Byte> WORD = SynchedEntityData.defineId(RinneBell.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> HOME = SynchedEntityData.defineId(RinneBell.class, EntityDataSerializers.BOOLEAN);
    /** How big the one at home is, and how high it hangs in its frame. */
    public static final float AT_HOME = 0.44f, HOME_LIFT = 0.92f;

    /** All that hang or stand anywhere (server side), for whoever strikes one. */
    private static final Set<RinneBell> ALL = new LinkedHashSet<>();

    private LivingEntity caller, prey;
    private UUID callerId;
    private float power = 1f;
    private final List<LivingEntity> caught = new ArrayList<>();
    private int asked;

    public RinneBell(EntityType<? extends RinneBell> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        noCulling = true;
    }

    // ---------------------------------------------------------------- it is called

    /** A bell for {@code prey} (it follows them until it is sure), or for whoever stands at {@code at}. */
    public static RinneBell judge(LivingEntity caller, LivingEntity prey, Vec3 at, float power) {
        float size = prey == null ? 2.6f : Mth.clamp(prey.getBbWidth() * 0.62f + 1.9f, 2.4f, 16f);
        size = Math.max(size, prey == null ? 0 : prey.getBbHeight() / (TALL * 0.8f));
        RinneBell bell = make(caller, prey == null ? at : prey.position(), size * (0.92f + 0.08f * power), power);
        bell.prey = prey;
        RinneArts.sound((ServerLevel) caller.level(), bell.position(), NoirmSounds.RINNE_BELL_LOWER.get(), 1.4f + size * 0.2f, 1f);
        return bell;
    }

    /** A bell that mends {@code body} and whoever of the same crew stands under it. */
    public static RinneBell mend(LivingEntity caller, LivingEntity body, float power) {
        RinneBell bell = make(caller, body.position(), Mth.clamp(body.getBbWidth() * 0.62f + 1.7f, 2.1f, 12f), power);
        bell.entityData.set(MENDS, true);
        bell.prey = body;
        RinneArts.sound((ServerLevel) caller.level(), bell.position(), NoirmSounds.RINNE_BELL_MEND.get(), 1.5f, 1f);
        return bell;
    }

    /** The one that hangs at home. */
    static RinneBell home(LivingEntity caller, Vec3 at, float face) {
        ServerLevel level = (ServerLevel) caller.level();
        RinneBell bell = RinneThings.BELL.get().create(level);
        bell.callerId = caller.getUUID();
        bell.entityData.set(MENDS, true);
        bell.entityData.set(HOME, true);
        bell.entityData.set(SIZE, AT_HOME);
        bell.entityData.set(FACE, Math.round(face / 90f) * 90f);
        bell.setPos(at);
        bell.refreshDimensions();
        bell.setPos(at);
        level.addFreshEntity(bell);
        bell.ring(level);
        return bell;
    }

    private static RinneBell make(LivingEntity caller, Vec3 at, float size, float power) {
        ServerLevel level = (ServerLevel) caller.level();
        RinneBell bell = RinneThings.BELL.get().create(level);
        bell.caller = caller;
        bell.callerId = caller.getUUID();
        bell.power = power;
        bell.setPos(at);
        Vec3 to = caller.position().subtract(at);
        float face = to.horizontalDistanceSqr() < 1 ? caller.getYRot() + 180 : (float) Math.toDegrees(Mth.atan2(-to.x, to.z));
        bell.entityData.set(SIZE, size);
        bell.entityData.set(FACE, face); // it looks at whoever called it
        bell.entityData.set(CRACK, Mth.wrapDegrees(face + (level.random.nextBoolean() ? 1 : -1) * (70 + level.random.nextFloat() * 95))); // never in the face
        bell.entityData.set(BORN, level.getGameTime());
        bell.refreshDimensions();
        bell.setPos(at);
        level.addFreshEntity(bell);
        ALL.add(bell);
        return bell;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(MENDS, false);
        entityData.define(SIZE, 2.4f);
        entityData.define(FACE, 0f);
        entityData.define(CRACK, 0f);
        entityData.define(BORN, 0L);
        entityData.define(BROKEN, 0L);
        entityData.define(ASKS, 0);
        entityData.define(HEARS, 0);
        entityData.define(WORD, (byte) 0);
        entityData.define(HOME, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SIZE.equals(key) || HOME.equals(key)) {
            refreshDimensions();
        }
    }

    @Override
    public net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) {
        return isHome() ? net.minecraft.world.entity.EntityDimensions.scalable(1.5f, 2.7f) : net.minecraft.world.entity.EntityDimensions.scalable(size() * 2, size() * TALL);
    }

    // ---------------------------------------------------------------- what it is

    public boolean mends() {
        return entityData.get(MENDS);
    }

    /** Half its width. */
    public float size() {
        return entityData.get(SIZE);
    }

    /** Which way the face looks, and the crack. */
    public float face() {
        return entityData.get(FACE);
    }

    public float crack() {
        return entityData.get(CRACK);
    }

    /** It hangs at home, for good. */
    public boolean isHome() {
        return entityData.get(HOME);
    }

    /** It waits for the word: whose (an entity's id), or 0. */
    public int asks() {
        return entityData.get(ASKS);
    }

    public int hears() {
        return entityData.get(HEARS);
    }

    /** It was told to let them go. */
    public boolean lets() {
        return entityData.get(WORD) == 2;
    }

    public float age(float partial) {
        return asks() != 0 ? RINGS - 1 : entityData.get(BORN) == 0L ? 0f : level().getGameTime() - entityData.get(BORN) + partial;
    }

    /** Ticks since it broke, or -1. */
    public float broken(float partial) {
        return entityData.get(BROKEN) == 0L ? -1f : level().getGameTime() - entityData.get(BROKEN) + partial;
    }

    /** How far over the ground its lip hangs, in blocks. */
    public float lift(float age) {
        float high = size() * HANGS + 3f, down;
        if (mends()) {
            float t = Mth.clamp((age - M_FALLS) / (M_DOWN - M_FALLS), 0f, 1f);
            down = 1 - (1 - t) * (1 - t) * (1 - t); // laid over them like a blanket
        } else {
            float t = Mth.clamp((age - FALLS) / (RINGS - 1f - FALLS), 0f, 1f);
            down = t * t * (3 - 2 * t); // lowered, not dropped
            if (lets()) { // and drawn up again
                t = Mth.clamp((age - FADES) / 26f, 0f, 1f);
                down = 1 - t * t * (3 - 2 * t);
            }
        }
        return Mth.lerp(down, high, 0.06f);
    }

    /** It stands on the ground and holds whoever is in it. */
    public boolean stands() {
        float age = age(0);
        return !isHome() && !lets() && broken(0) < 0 && (mends() ? age >= M_DOWN && age < M_FADES + 6 : age >= RINGS - 1 && age < FADES + 10);
    }

    public boolean holds(Entity body) {
        return caught.contains(body);
    }

    private boolean inside(Vec3 at, double more) {
        double dx = at.x - getX(), dz = at.z - getZ(), r = size() + more;
        return dx * dx + dz * dz < r * r && at.y > getY() - 2.5 && at.y < getY() + size() * TALL;
    }

    // ---------------------------------------------------------------- its hour

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        if (isHome()) {
            if (tickCount % 100 == 20 && !HomeBells.stillThe(this, level)) {
                discard();
            }
            return;
        }
        ALL.add(this);
        int age = (int) age(0);
        if (caller == null || broken(0) > PIECES || age > (mends() ? M_GONE : GONE) && broken(0) < 0) {
            discard();
            return;
        }
        if (broken(0) >= 0) {
            return;
        }
        if (mends()) {
            mending(level, age);
        } else {
            judging(level, age);
        }
        if (stands()) {
            walls(level);
        }
    }

    private void judging(ServerLevel level, int age) {
        float size = size();
        if (age < LOCK && prey != null) {
            if (!prey.isAlive() || prey.level() != level) {
                prey = null;
            } else {
                setPos(prey.position());
            }
        }
        if (age <= 8 && age % 4 == 0) { // three knocks on wood, and a ring round them for each
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.NOTE_BLOCK_BASEDRUM.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1.6f, 0.5f + age * 0.02f);
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.WOOD_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 1.2f, 0.5f);
            float r = size * (2.2f - age * 0.13f);
            Rinnegan.ripple(level, position().add(0, 0.12, 0), r * 1.3f, r, 26 - age, 0.8f, 0.45f, RinnePath.NARAKA.color(), RinnePackets.Ripple.FLAT);
        }
        if (age == RINGS - 3) { // the air under it has to go somewhere
            Rinnegan.ripple(level, position().add(0, 0.2, 0), size, size * 3.5f, 16, 0.7f, 1.2f, 0xD8D0C0, RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
            for (Entity e : level.getEntities(this, new AABB(position(), position()).inflate(size * 1.7, 4, size * 1.7), e -> e.isPushable() && !inside(e.position(), 0.2))) {
                Vec3 out = e.position().subtract(position()).multiply(1, 0, 1).normalize();
                e.setDeltaMovement(out.scale(0.55).add(0, 0.25, 0));
                e.hurtMarked = true;
            }
        }
        if (age == RINGS - 1 && asking(level)) {
            return;
        }
        if (lets()) {
            return;
        }
        if (age == RINGS) {
            if (asked == 0) {
                shut(level);
            }
            boolean earned = asked != 0 && entityData.get(WORD) == 1 && RinneVerdict.wicked(hears());
            RinneArts.sound(level, position(), NoirmSounds.RINNE_BELL_STRIKE.get(), 3f + size * 0.6f, Mth.clamp(1.12f - size * 0.05f, 0.6f, 1f));
            Vfx.quake(level, position(), 0.9f, 30 + size * 5);
            Vec3 heart = position().add(0, size * 1.1, 0);
            Rinnegan.ripple(level, heart, size, size * 9 + 14, 34, 1.5f, 2.2f, 0xE8C890, 0);
            Rinnegan.ripple(level, position().add(0, 0.1, 0), size, size * 7 + 8, 40, 1.1f, 1.6f, 0xD8D0C0, RinnePackets.Ripple.FLAT);
            if (!caught.isEmpty()) {
                RinneDeed.did(caller, RinneDeed.BELLS, 1);
            }
            for (LivingEntity body : List.copyOf(caught)) {
                CombatSystem.stun(body, 26);
                JutsuEffects.hit(caller, body, (earned && body == prey ? Math.max(18f, body.getMaxHealth() * 0.35f) : 7f) * power, 0f, 40f, 0, Vec3.ZERO);
                drain(body, TEARS * Math.min(1.5f, power));
            }
        } else if (age > RINGS && age < FADES && (age - RINGS) % HUM == 0) {
            float left = 1f - (age - RINGS) / (float) (FADES - RINGS);
            Rinnegan.ripple(level, position().add(0, size, 0), size * 1.02f, size * 3f, 20, 0.35f + 0.55f * left, 0.8f, 0xE8C890, 0);
            Vfx.quake(level, position(), 0.12f + 0.2f * left, size * 6);
            for (LivingEntity body : List.copyOf(caught)) {
                hum(level, body);
            }
            if (age > RINGS + 28 && caught.stream().anyMatch(b -> b.isAlive() && !(b instanceof Player) && GazePower.fortress(b)) && random.nextFloat() < 0.3f) {
                shatter(level); // the great ones find the crack by themselves
            }
        } else if (age == FADES + 10) {
            if (RinneMastery.has(caller, RinnePath.NARAKA, 4)) { // the fourth ring: whoever comes out of it comes out on their knees
                caught.stream().filter(LivingEntity::isAlive).forEach(b -> CombatSystem.stun(b, 70));
            }
            caught.clear();
        }
    }

    /** It stands over somebody with a name, and waits for the word. */
    private boolean asking(ServerLevel level) {
        if (asked == 0 && RinneVerdict.asks(caller, prey)) {
            shut(level);
            if (!caught.contains(prey)) {
                caught.clear(); // they were quicker; it rings over whoever is there
                return false;
            }
            asked = 1;
            entityData.set(HEARS, RinneVerdict.hears(prey));
            entityData.set(ASKS, caller.getId());
            level.playSound(null, getX(), getY(), getZ(), NoirmSounds.RINNE_BELL_LOWER.get(), net.minecraft.sounds.SoundSource.PLAYERS, 1.6f, 0.62f);
            Rinnegan.ripple(level, position().add(0, 0.12, 0), size() * 3f, size() * 1.1f, 26, 0.8f, 0.5f, RinnePath.NARAKA.color(), RinnePackets.Ripple.FLAT);
        }
        if (asks() == 0) {
            return false;
        }
        asked++;
        if (asked == 14) {
            RinneVerdict.pleads(prey, hears());
        }
        if (asked % 26 == 0) { // it breathes
            Rinnegan.ripple(level, position().add(0, 0.1, 0), size() * 2.2f, size() * 1.05f, 22, 0.45f, 0.4f, RinnePath.NARAKA.color(), RinnePackets.Ripple.FLAT);
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.WARDEN_HEARTBEAT, net.minecraft.sounds.SoundSource.PLAYERS, 1.2f, 0.6f);
        }
        if (caller.isRemoved() || !caller.isAlive() || !prey.isAlive() || asked > RinneVerdict.WAITS) {
            word(RinneVerdict.silence(prey, hears(), caller));
        }
        return asks() != 0;
    }

    /** The word is said (or it finds its own): it rings, or it is drawn up again and leaves them standing there. */
    void word(boolean guilty) {
        if (asks() == 0 || !(level() instanceof ServerLevel level)) {
            return;
        }
        entityData.set(ASKS, 0);
        entityData.set(WORD, (byte) (guilty ? 1 : 2));
        entityData.set(BORN, level.getGameTime() - (guilty ? RINGS - 1 : FADES));
        if (guilty) {
            power *= RinneVerdict.wicked(hears()) ? RinneVerdict.HEAVIER : 1f;
        } else {
            caught.clear();
            RinneArts.sound(level, position(), NoirmSounds.RINNE_BELL_MEND.get(), 1.4f, 1.2f);
            Rinnegan.ripple(level, position().add(0, 0.1, 0), size() * 0.6f, size() * 4f, 30, 0.8f, 0.8f, 0xFFE3A0, RinnePackets.Ripple.FLAT);
        }
        if (caller instanceof ServerPlayer player) {
            RinneVerdict.said(player, prey, hears(), guilty);
        }
    }

    /** The bell that waits for {@code player}'s word. */
    static RinneBell waiting(ServerPlayer player) {
        for (RinneBell bell : ALL) {
            if (!bell.isRemoved() && bell.asks() == player.getId() && bell.level() == player.level()) {
                return bell;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- at home

    /** Somebody touches it. */
    void ring(ServerLevel level) {
        entityData.set(BORN, level.getGameTime());
        level.playSound(null, getX(), getY() + 1.4, getZ(), NoirmSounds.RINNE_BELL_STRIKE.get(), net.minecraft.sounds.SoundSource.BLOCKS, 0.55f, 1.5f);
        Rinnegan.ripple(level, position().add(0, 1.5, 0), 0.5f, 6f, 26, 0.5f, 0.35f, 0xFFE3A0, 0);
        Rinnegan.ripple(level, position().add(0, 0.08, 0), 0.4f, 4.5f, 30, 0.5f, 0.35f, 0xFFE3A0, RinnePackets.Ripple.FLAT);
    }

    @Override
    public net.minecraft.world.InteractionResult interact(Player player, net.minecraft.world.InteractionHand hand) {
        if (!isHome() || hand != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return super.interact(player, hand);
        }
        if (level() instanceof ServerLevel level) {
            if (player.isSecondaryUseActive() && player.getUUID().equals(callerId)) { // its owner takes it down
                RinneArts.sound(level, position(), NoirmSounds.RINNE_BELL_MEND.get(), 0.6f, 1.4f);
                RinneData rinne = player instanceof ServerPlayer owner ? Rinnegan.data(owner) : null;
                if (rinne != null) {
                    rinne.setHomeBell(null);
                }
                discard();
            } else {
                ring(level);
            }
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** Whoever stands under it now is in it. */
    private void shut(ServerLevel level) {
        for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.4), e -> e.isAlive() && !e.isSpectator())) {
            boolean kin = body == caller || Kin.with(caller, body);
            if (inside(body.position(), body.getBbWidth() * 0.3) && !kin && !(body instanceof Player p && p.isCreative())) {
                caught.add(body);
                body.stopRiding();
            } else if (kin && inside(body.position(), 0.4)) { // it lets its own step out
                Vec3 out = body.position().subtract(position()).multiply(1, 0, 1);
                out = out.lengthSqr() < 0.01 ? caller.getLookAngle().multiply(-1, 0, -1) : out;
                Vec3 at = position().add(out.normalize().scale(size() + 1.2));
                body.teleportTo(at.x, body.getY() + 0.2, at.z);
            }
        }
    }

    /** The hum: chakra first, and when there is none, life. */
    private void hum(ServerLevel level, LivingEntity body) {
        if (!body.isAlive()) {
            return;
        }
        body.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false, false));
        if (drain(body, HUMS * power) < 0.02f) {
            float share = GazePower.fortress(body) || body.getMaxHealth() > 200 ? GREAT_LIFE : LIFE;
            JutsuEffects.hit(caller, body, Math.max(1f, body.getMaxHealth() * share * power), 0f, 0f, 0, Vec3.ZERO);
        }
        Vfx.burst(level, Vfx.spark(0xCDBBFF, 0.08f, 16), body.getBoundingBox().getCenter(), 5, body.getBbWidth() * 0.4, 0.05);
    }

    /** Takes up to {@code share} of all the chakra {@code body} can hold; returns the share it got. */
    static float drain(LivingEntity body, float share) {
        if (body instanceof SparringNinja ninja) {
            float takes = Math.min(ninja.chakra(), ninja.maxChakra() * share);
            ninja.setChakra(ninja.chakra() - takes);
            return takes / Math.max(1f, ninja.maxChakra());
        }
        ShinobiData data = body instanceof ServerPlayer player ? ShinobiCapability.get(player).orElse(null) : null;
        if (data == null) {
            return 0f;
        }
        float takes = Math.min(data.getChakra(), data.getMaxChakra() * share);
        data.setChakra(data.getChakra() - takes);
        return takes / Math.max(1f, data.getMaxChakra());
    }

    private void mending(ServerLevel level, int age) {
        float size = size();
        if (age < M_DOWN && prey != null && prey.isAlive() && prey.level() == level) {
            setPos(prey.position());
        }
        if (age == M_DOWN) {
            for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.4), e -> e.isAlive() && !e.isSpectator() && inside(e.position(), 0.3))) {
                if (body == caller || Kin.with(caller, body)) {
                    caught.add(body);
                }
            }
        }
        if (age >= 4 && age < M_RINGS && age % 9 == 4) { // the sound comes home from far away, closer and closer
            float t = age / (float) M_RINGS;
            Rinnegan.ripple(level, position().add(0, size, 0), size * Mth.lerp(t, 8f, 2.4f), size * 0.9f, 18, 0.35f + 0.6f * t, 1f, 0xFFE3A0, 0);
        }
        if (age == M_RINGS) {
            Vec3 heart = position().add(0, size, 0);
            Rinnegan.ripple(level, heart, 0.4f, size * 6, 26, 1.1f, 1.4f, 0xFFF0C8, 0);
            Rinnegan.ripple(level, position().add(0, 0.1, 0), 0.4f, size * 5, 30, 0.9f, 1f, 0xFFE3A0, RinnePackets.Ripple.FLAT);
            Vfx.quake(level, position(), 0.25f, 16);
            caught.forEach(body -> whole(level, body));
        } else if (age == M_FADES + 6) {
            caught.clear();
        }
    }

    /** Everything back: life, chakra, balance, and what was cut off. */
    static void whole(ServerLevel level, LivingEntity body) {
        body.setHealth(body.getMaxHealth());
        body.clearFire();
        com.noirm.dojutsu.BlackFire.douse(body); // what no water puts out
        com.noirm.dojutsu.Tenketsu.clear(body); // every point open
        com.noirm.aburame.BugBite.cure(body);
        com.noirm.aburame.RotTouch.cure(body);
        if (com.noirm.clanlife.CagedSeal.sealed(body)) { // no house's seal is older than this
            com.noirm.clanlife.CagedSeal.free(body);
        }
        if (body instanceof Player marked) { // the mark stays; what whispers in it is quiet for a while
            com.noirm.orochimaru.CurseMark.addHatred(marked, -100f);
        }
        body.setTicksFrozen(0);
        body.setAirSupply(body.getMaxAirSupply());
        for (MobEffect effect : body.getActiveEffects().stream().map(MobEffectInstance::getEffect).filter(e -> e.getCategory() == MobEffectCategory.HARMFUL).toList()) {
            body.removeEffect(effect);
        }
        for (int i = 0; i < 6 && HashiramaCells.regrowOne(body) != null; i++) { // one after the other until nothing is missing
        }
        if (body instanceof SparringNinja ninja) {
            ninja.setChakra(ninja.maxChakra());
        } else if (body instanceof ServerPlayer player) {
            ShinobiCapability.get(player).ifPresent(data -> data.setChakra(Math.max(data.getChakra(), data.getMaxChakra())));
            player.getFoodData().eat(20, 1f);
        }
        Vfx.burst(level, Vfx.spark(0xFFE3A0, 0.14f, 26), body.getBoundingBox().getCenter(), 26, body.getBbWidth() * 0.6, 0.12);
    }

    /** Nobody walks through bronze: those inside stay, everybody else and everything that flies stays out. */
    private void walls(ServerLevel level) {
        float size = size();
        caught.removeIf(b -> b.isRemoved() || b.level() != level || b.distanceToSqr(this) > (size + 24) * (size + 24)); // some powers do lead out of it
        if (!mends()) {
            for (LivingEntity body : caught) {
                double most = Math.max(0.15, size * (1 - WALL) - body.getBbWidth() * 0.5);
                Vec3 off = body.position().subtract(position());
                double far = off.horizontalDistance();
                if (far > most || off.y > size * TALL * 0.7) {
                    Vec3 back = off.multiply(1, 0, 1).scale(far < 1e-3 ? 0 : most * 0.96 / far);
                    body.teleportTo(getX() + back.x, Mth.clamp(body.getY(), getY() - 2, getY() + size * TALL * 0.5), getZ() + back.z);
                    body.setDeltaMovement(back.scale(-0.05));
                    body.hurtMarked = true;
                }
            }
        }
        for (Entity e : level.getEntities(this, getBoundingBox().inflate(1.2))) {
            if (e instanceof Projectile shot && !(shot.getOwner() != null && caught.contains(shot.getOwner()))) {
                Vec3 off = shot.position().subtract(position()).multiply(1, 0, 1), way = shot.getDeltaMovement();
                if (off.length() < size + 0.8 && way.dot(off) < 0) {
                    shot.setDeltaMovement(way.subtract(off.normalize().scale(1.4 * way.dot(off.normalize()))).scale(0.35));
                    shot.hurtMarked = true;
                    level.playSound(null, shot.getX(), shot.getY(), shot.getZ(), SoundEvents.BELL_BLOCK, net.minecraft.sounds.SoundSource.PLAYERS, 0.7f, 0.7f);
                }
            } else if (e instanceof LivingEntity body && !caught.contains(body) && !mends() && body != caller && body.isPushable()) {
                Vec3 off = body.position().subtract(position()).multiply(1, 0, 1);
                if (off.length() < size + body.getBbWidth() * 0.5 && off.lengthSqr() > 1e-3) {
                    body.push(off.normalize().x * 0.2, 0, off.normalize().z * 0.2);
                    body.hurtMarked = true;
                }
            }
        }
    }

    // ---------------------------------------------------------------- how it is broken

    /** A blow of {@code force} from {@code from}, inside or out. True: that was the end of it. */
    public boolean struck(LivingEntity by, Vec3 from, float force) {
        if (!stands() || !(level() instanceof ServerLevel level) || by == caller || by != null && Kin.with(caller, by)) {
            return false;
        }
        Vec3 way = from.subtract(position());
        float at = way.horizontalDistance() < size() * 0.25 && by != null ? by.getYHeadRot() : (float) Math.toDegrees(Mth.atan2(-way.x, way.z));
        if (by != null && holds(by)) {
            at = by.getYHeadRot(); // from inside it is where they strike that counts
        }
        float off = Math.abs(Mth.wrapDegrees(at - crack()));
        if (force >= BREAKS * Math.max(1f, power * 0.8f) && off < NEAR || force >= BREAKS_ANYWHERE * power) {
            shatter(level);
            if (by != null && caller instanceof Player player) {
                Rinnegan.tell(player, "message.noirm.rinnegan.bell_broken", by.getDisplayName());
            }
            return true;
        }
        level.playSound(null, getX(), getY() + 1, getZ(), SoundEvents.BELL_BLOCK, net.minecraft.sounds.SoundSource.PLAYERS, 1.6f, 0.55f + Math.min(0.4f, force * 0.02f));
        Rinnegan.ripple(level, position().add(0, size(), 0), size(), size() * 2f, 10, 0.4f, 0.5f, off < NEAR ? 0xCDBBFF : 0xE8C890, 0);
        if (by instanceof ServerPlayer player && holds(by)) {
            Rinnegan.tell(player, off < NEAR ? "message.noirm.rinnegan.bell_harder" : "message.noirm.rinnegan.bell_crack");
        }
        return false;
    }

    private void shatter(ServerLevel level) {
        entityData.set(BROKEN, level.getGameTime());
        caught.clear();
        float size = size();
        RinneArts.sound(level, position(), NoirmSounds.RINNE_BELL_BREAK.get(), 3f, 1f);
        Rinnegan.ripple(level, position().add(0, size, 0), size, size * 6, 18, 1.5f, 1.6f, 0xCDBBFF, 0);
        Vfx.quake(level, position(), 0.8f, 30);
        if (caller != null) { // whoever breaks the judge is felt by the one who sent it
            CombatSystem.stun(caller, 24);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isHome()) {
            if (level() instanceof ServerLevel level && source.getEntity() instanceof LivingEntity) {
                ring(level);
            }
            return false;
        }
        return !level().isClientSide && source.getEntity() instanceof LivingEntity by && struck(by, by.position(), amount);
    }

    @Override
    public boolean isPickable() {
        return isHome() || stands() && !mends();
    }

    /** A swing of {@code by}'s that would reach {@code range} blocks ({@code CombatSystem}'s blows look for bodies, and this is none). */
    public static void swing(LivingEntity by, float range, float force) {
        for (RinneBell bell : near(by)) {
            Vec3 way = bell.position().subtract(by.position()).multiply(1, 0, 1);
            boolean in = bell.holds(by);
            if (in || way.length() < bell.size() + range + 0.4 && way.normalize().dot(Vec3.directionFromRotation(0, by.getYHeadRot())) > 0.4) {
                bell.struck(by, by.position(), force);
                return;
            }
        }
    }

    /** A jutsu that leaves {@code by}'s hands: at a bell, it counts as a blow as heavy as its chakra. */
    public static void jutsu(LivingEntity by, float chakra) {
        for (RinneBell bell : near(by)) {
            Vec3 way = bell.position().subtract(by.position()).multiply(1, 0, 1);
            double far = way.length();
            if (bell.holds(by) || far < 28 && way.normalize().dot(by.getLookAngle().multiply(1, 0, 1).normalize()) > Math.cos(Math.atan2(bell.size(), far))) {
                RinneClock.later((ServerLevel) by.level(), 1 + (int) (bell.holds(by) ? 2 : far * 0.5), () -> bell.struck(by, by.position(), chakra * 0.6f));
                return;
            }
        }
    }

    private static List<RinneBell> near(LivingEntity by) {
        if (ALL.isEmpty() || by.level().isClientSide) {
            return List.of();
        }
        ALL.removeIf(Entity::isRemoved);
        return ALL.stream().filter(b -> b.level() == by.level() && b.stands() && !b.mends()).toList();
    }

    /** Does bronze stand between them? Then the blow is the bell's ({@link RinneBells}). */
    static RinneBell between(LivingEntity body, Entity by) {
        if (ALL.isEmpty() || by == null || by == body) {
            return null;
        }
        for (RinneBell bell : ALL) {
            if (!bell.isRemoved() && bell.level() == body.level() && bell.stands() && bell.holds(body) != bell.holds(by) && by != bell.caller) {
                return bell;
            }
        }
        return null;
    }

    static void forgetAll() {
        ALL.clear();
    }

    public UUID caller() {
        return callerId;
    }

    /** Those who are in it. */
    public List<LivingEntity> caught() {
        return List.copyOf(caught);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        ALL.remove(this);
    }

    @Override
    public boolean shouldBeSaved() {
        return isHome() && super.shouldBeSaved();
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 200 * 200;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) { // only the one at home is ever saved
            callerId = tag.getUUID("Owner");
            entityData.set(HOME, true);
            entityData.set(MENDS, true);
            entityData.set(SIZE, AT_HOME);
            entityData.set(FACE, tag.getFloat("Face"));
            refreshDimensions();
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (isHome() && callerId != null) {
            tag.putUUID("Owner", callerId);
            tag.putFloat("Face", face());
        }
    }
}
