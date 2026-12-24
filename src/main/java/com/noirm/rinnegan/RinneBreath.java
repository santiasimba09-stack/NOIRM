package com.noirm.rinnegan;

import com.noirm.combat.CombatSystem;
import com.noirm.genjutsu.GazePower;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.sound.NoirmSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What the husk breathes out: a long pale thing of wind with a face, that goes through walls and people alike. Whoever it goes through
 * loses their chakra, and whoever has none left loses their life; then it turns and goes home, and one of the husk's eyes opens.
 */
public class RinneBreath extends Entity implements Kin.Called {
    /** Ticks it hunts, and how many it takes before it is full. */
    private static final int HUNTS = 130, HOME = 90, FULL = 3;
    static final float SPEED = 0.95f, HARM = 13f, DRAINS = 0.4f;
    /** The way it came, newest first (client: where its body lies). */
    public final Deque<Vec3> way = new ArrayDeque<>();
    public static final int LONG = 34;

    private RinneHusk from;
    private LivingEntity caller, prey;
    private Vec3 goal, heading = new Vec3(0, 0, 1);
    private float power = 1f;
    private int meals, met;
    private boolean home;
    private final Map<UUID, Integer> gone = new HashMap<>();

    public RinneBreath(EntityType<? extends RinneBreath> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        noCulling = true;
    }

    static RinneBreath fly(RinneHusk from, LivingEntity caller, LivingEntity prey, Vec3 at, Vec3 way, float power) {
        ServerLevel level = (ServerLevel) from.level();
        RinneBreath breath = RinneThings.BREATH.get().create(level);
        breath.from = from;
        breath.caller = caller;
        breath.prey = prey;
        breath.power = power;
        breath.heading = way.normalize();
        breath.setPos(at);
        breath.setDeltaMovement(breath.heading.scale(SPEED));
        level.addFreshEntity(breath);
        RinneArts.sound(level, at, NoirmSounds.RINNE_BEAST_VOICE.get(), 3f, 0.5f);
        return breath;
    }

    void toward(Vec3 at) {
        goal = at;
    }

    @Override
    public UUID caller() {
        return caller == null ? null : caller.getUUID();
    }

    @Override
    protected void defineSynchedData() {}

    @Override
    protected AABB makeBoundingBox() {
        return super.makeBoundingBox().move(0, -1.5, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            way.addFirst(position());
            while (way.size() > LONG) {
                way.removeLast();
            }
            return;
        }
        if (from == null || caller == null || from.isRemoved() || from.leaves() > 0 || tickCount > HUNTS + HOME) {
            discard();
            return;
        }
        if (!home && (tickCount > HUNTS || met >= FULL)) {
            home = true;
        }
        if (!home && (prey == null || !prey.isAlive() || gone.containsKey(prey.getUUID())) && goal == null) {
            prey = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(40), e -> !gone.containsKey(e.getUUID()) && RinneBells.against(caller, e))
                    .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(this))).orElse(null);
            if (prey == null && tickCount > 30) {
                home = true;
            }
        }
        Vec3 to = home ? from.mouth() : prey != null ? prey.getBoundingBox().getCenter() : goal != null ? goal : position().add(heading.scale(10));
        Vec3 off = to.subtract(position());
        double far = off.length();
        if (home && far < 4) {
            from.fed(meals);
            discard();
            return;
        }
        if (goal != null && prey == null && far < 4) {
            goal = null;
        }
        float bends = Mth.clamp(0.10f + tickCount * 0.002f + (float) (3 / Math.max(6, far)), 0.10f, 0.42f);
        heading = heading.scale(1 - bends).add(off.normalize().scale(bends)).normalize();
        Vec3 side = heading.cross(new Vec3(0, 1, 0)).normalize(); // it swims
        double swims = Math.min(1, far / 14);
        Vec3 step = heading.scale(SPEED + tickCount * 0.004).add(side.scale(Mth.sin(tickCount * 0.42f) * 0.30 * swims)).add(0, Mth.cos(tickCount * 0.31f) * 0.16 * swims, 0);
        setDeltaMovement(step);
        setPos(position().add(step));
        for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, new AABB(position(), position()).inflate(1.8), e -> e != caller && e.isAlive() && !gone.containsKey(e.getUUID())
                && (e == prey || RinneBells.against(caller, e)))) {
            through(level, body);
        }
    }

    private void through(ServerLevel level, LivingEntity body) {
        gone.put(body.getUUID(), tickCount);
        met++;
        float took = RinneBell.drain(body, DRAINS);
        RinneArts.sound(level, body.position(), NoirmSounds.RINNE_SOUL.get(), 1.6f, 0.8f);
        Rinnegan.ripple(level, body.getBoundingBox().getCenter(), 0.4f, 3.4f, 12, 0.9f, 0.6f, 0xDCE4FF, 0);
        boolean great = GazePower.fortress(body);
        JutsuEffects.hit(caller, body, HARM * power * (took > 0.05f ? 0.5f : 1.3f), 0f, 26f, 0, Vec3.ZERO);
        if (body.isAlive()) {
            CombatSystem.stun(body, great ? 6 : 16);
        }
        if (!body.isAlive() || took <= 0.05f || great) {
            meals++;
        } else if (level.random.nextInt(2) == 0) {
            meals++;
        }
        if (body == prey) {
            prey = null;
        }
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
