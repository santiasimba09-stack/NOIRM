package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.bounty.NinjaClass;
import com.noirm.dojutsu.EyeFear;
import com.noirm.entity.SparringNinja;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Everybody under a sky that is about to fall: a great push that gathers, a moon, a star. They stop and look up. Then they run, and whoever is grown
 * picks up a child on the way. A few of the best try to stop it. And they say what one says when one is about to die.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneDread {
    /** Ticks they stand and stare before their legs remember, and how long they go on running once it is over. */
    private static final int STARES = 46, AFTER = 140;
    /** The same under something that falls: there is far less time. */
    private static final int BLINKS = 20;
    private static final int LINES = 8, FEW = 5;

    private static final class Panic {
        final LivingEntity by;
        final Vec3 at;
        final double safe;
        final long since;
        long until;
        final boolean brave;
        /** What they look up at (null: whoever does it). */
        java.util.function.Supplier<Vec3> sight;
        LivingEntity carries;
        /** Where they run to now. */
        Vec3 goes;

        Panic(LivingEntity by, Vec3 at, double safe, long since, long until, boolean brave) {
            this.by = by;
            this.at = at;
            this.safe = safe;
            this.since = since;
            this.until = until;
            this.brave = brave;
        }

        int stares() {
            return sight == null ? STARES : BLINKS;
        }
    }

    private static final Map<LivingEntity, Panic> PANIC = Rinnegan.bodies();

    private RinneDread() {}

    /** Something terrible gathers over {@code at}, and whoever is nearer than {@code safe} knows it. Called again and again while it does. */
    public static void under(ServerLevel level, LivingEntity by, Vec3 at, double safe, int ticks) {
        under(level, by, at, safe, ticks, null);
    }

    /** The same, and what falls is seen at {@code sight}: there is nobody to stop, so even the best only run. */
    static void under(ServerLevel level, LivingEntity by, Vec3 at, double safe, int ticks, java.util.function.Supplier<Vec3> sight) {
        long now = level.getGameTime();
        for (PathfinderMob body : level.getEntitiesOfClass(PathfinderMob.class, new AABB(at, at).inflate(safe, 60, safe), b -> b.isAlive() && fears(b, by))) {
            Panic there = PANIC.get(body);
            if (there != null) {
                there.until = Math.max(there.until, now + ticks);
                continue;
            }
            boolean brave = sight == null && body instanceof SparringNinja ninja && !ninja.isBaby() && (NinjaClass.of(ninja).ordinal() >= NinjaClass.B.ordinal() || !ninja.isResident() && EyeFear.brave(ninja));
            Panic panic = new Panic(by, at, safe, now - body.getRandom().nextInt(16), now + ticks, brave);
            panic.sight = sight;
            PANIC.put(body, panic);
            body.getNavigation().stop();
            if (body instanceof SparringNinja || body instanceof AbstractVillager) {
                RinneArts.pose(body, "look_up", panic.stares() + 10);
            }
        }
    }

    private static boolean fears(PathfinderMob body, LivingEntity by) {
        if (by != null && (Kin.with(by, body) || body == by)) {
            return false;
        }
        if (body instanceof SparringNinja ninja) {
            return !ninja.isYielded() && !ninja.isNoAi() && !RinneNpcs.has(ninja) && !RinneSix.is(ninja) && !(ninja instanceof com.noirm.entity.MasterNinja) && !com.noirm.regent.Regent.isHe(ninja);
        }
        return body instanceof AbstractVillager || body instanceof Animal && !body.isVehicle();
    }

    /** It is over, one way or the other. */
    public static void over(LivingEntity by) {
        PANIC.values().forEach(p -> {
            if (p.by == by) {
                p.until = Math.min(p.until, by.level().getGameTime() + AFTER);
            }
        });
    }

    /** Has {@code body} seen what is coming? */
    static boolean knows(LivingEntity body) {
        return PANIC.containsKey(body);
    }

    /** Where {@code body} runs from right now, or null ({@link EyeFear.Run} does the running of a ninja). */
    public static Vec3 from(LivingEntity body) {
        Panic panic = PANIC.isEmpty() ? null : PANIC.get(body);
        return panic == null || panic.brave || body.level().getGameTime() - panic.since < panic.stares() ? null : panic.at;
    }

    /** How many may look for a way in one tick, and how many did in this one. */
    private static final int AT_ONCE = 5;
    private static int looking;

    @SubscribeEvent
    public static void dreadTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || PANIC.isEmpty()) {
            return;
        }
        List<LivingEntity> over = new ArrayList<>();
        looking = 0;
        PANIC.forEach((body, panic) -> {
            if (!body.isAlive() || body.isRemoved() || body.level().getGameTime() > panic.until || !(body instanceof PathfinderMob mob)) {
                over.add(body);
                return;
            }
            fear((ServerLevel) mob.level(), mob, panic);
        });
        for (LivingEntity body : over) {
            Panic panic = PANIC.remove(body);
            if (panic.carries != null && panic.carries.getVehicle() == body) {
                panic.carries.stopRiding();
            }
        }
    }

    private static void fear(ServerLevel level, PathfinderMob body, Panic panic) {
        long age = level.getGameTime() - panic.since;
        boolean speaks = body instanceof AbstractVillager || body instanceof SparringNinja;
        Vec3 up = panic.sight != null ? panic.sight.get() : panic.by != null && panic.by.isAlive() ? panic.by.getEyePosition() : panic.at.add(0, 40, 0);
        if (age < panic.stares()) { // for a moment nobody can do anything but look
            body.getNavigation().stop();
            if (body.getBrain().hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET)) {
                body.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET);
            }
            body.getLookControl().setLookAt(up.x, up.y, up.z, 60, 60);
            if (speaks && age == (panic.sight == null ? 14 + body.getId() % 20 : 4 + body.getId() % 14) && body.getRandom().nextInt(3) == 0) {
                Voices.say(body, panic.sight != null ? "dread.noirm.star" : body.isBaby() ? "dread.noirm.child" : "dread.noirm.look", panic.sight == null && body.isBaby() ? FEW : LINES, 54);
            }
            return;
        }
        if (panic.brave && body instanceof SparringNinja ninja) { // somebody has to
            if (panic.by != null && panic.by.isAlive() && ninja.getTarget() != panic.by && RinneArts.gathering(panic.by)) {
                ninja.setTarget(panic.by);
                Voices.say(ninja, "dread.noirm.brave", FEW, 60);
            }
            return;
        }
        if (speaks && (age + body.getId() * 7L) % 90 == 0 && body.getRandom().nextInt(4) == 0) {
            Voices.say(body, body.isBaby() ? "dread.noirm.child" : "dread.noirm.run", body.isBaby() ? FEW : LINES, 54);
        }
        if (panic.carries == null && speaks && !body.isBaby() && age % 10 == 0 && !body.isVehicle()) { // no child is left standing there
            LivingEntity child = level.getEntitiesOfClass(PathfinderMob.class, body.getBoundingBox().inflate(5), c -> c.isBaby() && c.isAlive() && !c.isPassenger() && (c instanceof SparringNinja || c instanceof AbstractVillager)).stream()
                    .min(java.util.Comparator.comparingDouble(c -> c.distanceToSqr(body))).orElse(null);
            if (child != null && (child.distanceTo(body) < 2.2 || age % 20 == 0 && !body.getNavigation().moveTo(child, 1.4))) {
                if (child.distanceTo(body) < 2.2 && child.startRiding(body, true)) {
                    panic.carries = child;
                    if (PANIC.containsKey(child)) {
                        PANIC.get(child).until = panic.until;
                    }
                }
            } else if (child != null) {
                return; // on their way to them
            }
        }
        double far = Math.sqrt(body.distanceToSqr(panic.at.x, body.getY(), panic.at.z));
        if (body.isPassenger() || body instanceof SparringNinja || far > panic.safe + 12) {
            return;
        }
        // (finding a way is the dearest thing there is, and a whole village runs at once: nobody looks for the way they are already on, and only a few do in one tick)
        boolean lost = body.getNavigation().isDone();
        boolean anew = panic.goes == null || body.position().distanceTo(panic.goes) < 2.5 || lost && age % 10 == 0;
        if (!anew && !(lost && age % 8 == 0) && (age + body.getId()) % 60 != 0 || looking >= AT_ONCE) {
            return;
        }
        looking++;
        if (anew) {
            panic.goes = DefaultRandomPos.getPosAway(body, 18, 7, panic.at);
            if (panic.goes == null) {
                return;
            }
        }
        float fast = body instanceof Animal ? 1.6f : 0.95f + 0.25f * Math.floorMod(body.getUUID().hashCode(), 8) / 8f;
        if (body instanceof AbstractVillager) { // (their own head has other plans: it has to want this)
            body.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET, new net.minecraft.world.entity.ai.memory.WalkTarget(panic.goes, fast, 1));
        }
        body.getNavigation().moveTo(panic.goes.x, panic.goes.y, panic.goes.z, fast);
    }

    @SubscribeEvent
    public static void dreadStopped(ServerStoppedEvent event) {
        PANIC.clear();
    }
}
