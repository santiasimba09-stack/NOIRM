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
    private static final int LINES = 8, FEW = 5;

    private static final class Panic {
        final LivingEntity by;
        final Vec3 at;
        final double safe;
        final long since;
        long until;
        final boolean brave;
        LivingEntity carries;

        Panic(LivingEntity by, Vec3 at, double safe, long since, long until, boolean brave) {
            this.by = by;
            this.at = at;
            this.safe = safe;
            this.since = since;
            this.until = until;
            this.brave = brave;
        }
    }

    private static final Map<LivingEntity, Panic> PANIC = Rinnegan.bodies();

    private RinneDread() {}

    /** Something terrible gathers over {@code at}, and whoever is nearer than {@code safe} knows it. Called again and again while it does. */
    public static void under(ServerLevel level, LivingEntity by, Vec3 at, double safe, int ticks) {
        long now = level.getGameTime();
        for (PathfinderMob body : level.getEntitiesOfClass(PathfinderMob.class, new AABB(at, at).inflate(safe, 60, safe), b -> b.isAlive() && fears(b, by))) {
            Panic there = PANIC.get(body);
            if (there != null) {
                there.until = Math.max(there.until, now + ticks);
                continue;
            }
            boolean brave = body instanceof SparringNinja ninja && !ninja.isBaby() && (NinjaClass.of(ninja).ordinal() >= NinjaClass.B.ordinal() || !ninja.isResident() && EyeFear.brave(ninja));
            PANIC.put(body, new Panic(by, at, safe, now - body.getRandom().nextInt(16), now + ticks, brave));
            body.getNavigation().stop();
            if (body instanceof SparringNinja || body instanceof AbstractVillager) {
                RinneArts.pose(body, "look_up", STARES + 10);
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

    /** Where {@code body} runs from right now, or null ({@link EyeFear.Run} does the running of a ninja). */
    public static Vec3 from(LivingEntity body) {
        Panic panic = PANIC.isEmpty() ? null : PANIC.get(body);
        return panic == null || panic.brave || body.level().getGameTime() - panic.since < STARES ? null : panic.at;
    }

    @SubscribeEvent
    public static void dreadTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || PANIC.isEmpty()) {
            return;
        }
        List<LivingEntity> over = new ArrayList<>();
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
        Vec3 up = panic.by != null && panic.by.isAlive() ? panic.by.getEyePosition() : panic.at.add(0, 40, 0);
        if (age < STARES) { // for a moment nobody can do anything but look
            body.getNavigation().stop();
            if (body.getBrain().hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET)) {
                body.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET);
            }
            body.getLookControl().setLookAt(up.x, up.y, up.z, 60, 60);
            if (speaks && age == 14 + body.getId() % 20 && body.getRandom().nextInt(3) == 0) {
                Voices.say(body, body.isBaby() ? "dread.noirm.child" : "dread.noirm.look", body.isBaby() ? FEW : LINES, 54);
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
        if (body.isPassenger() || body instanceof SparringNinja || far > panic.safe + 12 || !body.getNavigation().isDone()) {
            return;
        }
        Vec3 to = DefaultRandomPos.getPosAway(body, 18, 7, panic.at);
        if (to != null) {
            body.getNavigation().moveTo(to.x, to.y, to.z, body instanceof Animal ? 1.6 : Mth.lerp(body.getRandom().nextFloat(), 0.9f, 1.1f));
        }
    }

    @SubscribeEvent
    public static void dreadStopped(ServerStoppedEvent event) {
        PANIC.clear();
    }
}
