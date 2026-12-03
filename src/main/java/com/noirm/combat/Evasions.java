package com.noirm.combat;

import com.noirm.Noirm;
import com.noirm.bounty.NinjaClass;
import com.noirm.data.CodecJsonLoader;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuProjectile;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.TrainingSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The evasions ({@code data/noirm/combat/evasions/*.json}, see {@link Evasion}): which ones a fighter may use, what the
 * server sees when they ask to evade, and which one goes off. {@link CombatSystem} performs it.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Evasions {
    /** The fallback: the style's own dodge. Always there, even if the data is missing. */
    public static final ResourceLocation ROLL = Noirm.id("roll");
    /** S held this many ticks (or more) is "holding back", not a tap. */
    public static final int BACK_HELD_TICKS = 5;
    /** An enemy's hit is "landing now" in its last this-many wind-up ticks and its active frames. */
    public static final int INCOMING_TICKS = 4;
    /** ...and when you stand within its reach plus this much. */
    public static final double INCOMING_REACH_PAD = 1.0;
    /** A jutsu projectile this close and flying at you counts as an incoming hit too. */
    public static final double INCOMING_PROJECTILE_RANGE = 4.0;
    /** How far past the body a wall still counts as "right there". */
    public static final double WALL_PROBE = 0.45;
    /** Off the ground this many ticks counts as airborne (a step down doesn't). */
    public static final int AIRBORNE_TICKS = 3;

    private static Map<ResourceLocation, Evasion> evasions = Map.of();

    private Evasions() {}

    public static Evasion get(ResourceLocation id) {
        return evasions.get(id);
    }

    public static Map<ResourceLocation, Evasion> all() {
        return evasions;
    }

    // ---------------------------------------------------------------- the context

    /** What {@code entity} is doing right now, steering {@code forward}/{@code strafe}. */
    public static EvasionContext context(LivingEntity entity, float forward, float strafe, boolean backHeld) {
        CombatState state = CombatStates.get(entity);
        String direction = EvasionContext.direction(forward, strafe);
        LivingEntity lock = com.noirm.hiraishin.SpaceTimeInput.lockTarget(entity);
        boolean airborne = !entity.onGround() && !entity.isInWater() && state.airTicks >= AIRBORNE_TICKS;
        Vec3 wall = wallNormal(entity, forward, strafe, airborne);
        boolean crouching = entity.isShiftKeyDown();
        boolean guarding = state.guardHeld || state.guarding;
        LivingEntity incoming = null;
        int incomingTicks = 0;
        Incoming hit = incoming(entity);
        if (hit != null) {
            incoming = hit.enemy;
            incomingTicks = hit.ticks;
        }
        return new EvasionContext(direction, forward, strafe, backHeld, lock, airborne, wall, incoming, incomingTicks, crouching, guarding);
    }

    private record Incoming(LivingEntity enemy, int ticks) {}

    /** The enemy whose hit lands on {@code entity} right now (melee or a jutsu projectile), or null. */
    private static Incoming incoming(LivingEntity entity) {
        AABB area = entity.getBoundingBox().inflate(6);
        Incoming best = null;
        for (LivingEntity enemy : entity.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> e != entity && e.isAlive() && !e.isAlliedTo(entity) && !com.noirm.ally.Crew.sameSide(e, entity))) {
            CombatState s = CombatStates.getIfPresent(enemy);
            if (s == null || s.move == null) {
                continue;
            }
            int left;
            if (s.phase == CombatPhase.WINDUP) {
                left = Mth.ceil(s.phaseLength - s.phaseTime);
                if (left > INCOMING_TICKS) {
                    continue;
                }
                left += s.move.timing().active();
            } else if (s.phase == CombatPhase.ACTIVE) {
                left = Mth.ceil(s.phaseLength - s.phaseTime);
            } else {
                continue;
            }
            double reach = s.move.hit().range() + INCOMING_REACH_PAD + entity.getBbWidth() / 2;
            if (enemy.distanceTo(entity) > reach || !CombatSystem.isFacing(enemy, entity)) {
                continue;
            }
            if (best == null || left < best.ticks) {
                best = new Incoming(enemy, Math.max(1, left));
            }
        }
        if (best != null) {
            return best;
        }
        for (JutsuProjectile ball : entity.level().getEntitiesOfClass(JutsuProjectile.class, entity.getBoundingBox().inflate(INCOMING_PROJECTILE_RANGE))) {
            if (ball.getOwner() instanceof LivingEntity owner && owner != entity && !com.noirm.ally.Crew.sameSide(owner, entity)) {
                Vec3 toMe = entity.position().add(0, entity.getBbHeight() / 2, 0).subtract(ball.position());
                Vec3 v = ball.getDeltaMovement();
                if (v.lengthSqr() > 1e-4 && v.normalize().dot(toMe.normalize()) > 0.8) {
                    return new Incoming(owner, Math.max(1, (int) Math.ceil(toMe.length() / Math.sqrt(v.lengthSqr()))));
                }
            }
        }
        return null;
    }

    /**
     * The way out from a wall {@code entity} is dodging into ({@code forward}/{@code strafe}), or (in the air) any wall
     * beside them; null if there's none.
     */
    static Vec3 wallNormal(LivingEntity entity, float forward, float strafe, boolean airborne) {
        float yaw = entity.getYRot() * Mth.DEG_TO_RAD;
        Vec3 dodge = null;
        if (forward != 0 || strafe != 0) {
            dodge = new Vec3(strafe * Mth.cos(yaw) - forward * Mth.sin(yaw), 0, forward * Mth.cos(yaw) + strafe * Mth.sin(yaw)).normalize();
        } else {
            dodge = new Vec3(Mth.sin(yaw), 0, -Mth.cos(yaw)); // no steering: a step back
        }
        Vec3[] sides = {new Vec3(1, 0, 0), new Vec3(-1, 0, 0), new Vec3(0, 0, 1), new Vec3(0, 0, -1)};
        Vec3 best = null;
        double bestDot = airborne ? -2 : 0.5;
        for (Vec3 side : sides) {
            double dot = side.dot(dodge);
            if (dot <= bestDot || !solidAt(entity, side)) {
                continue;
            }
            bestDot = dot;
            best = side.scale(-1);
        }
        return best;
    }

    private static boolean solidAt(LivingEntity entity, Vec3 side) {
        AABB box = entity.getBoundingBox();
        double reach = entity.getBbWidth() / 2 + WALL_PROBE;
        double x = entity.getX() + side.x * reach, z = entity.getZ() + side.z * reach;
        for (double y : new double[]{box.minY + 0.5, box.minY + 1.2}) {
            BlockPos pos = BlockPos.containing(x, y, z);
            if (!entity.level().getBlockState(pos).getCollisionShape(entity.level(), pos).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- who

    /** May {@code entity} use {@code evasion} now: allowed, the jutsu known and ready, its own cooldown over. */
    public static boolean mayUse(LivingEntity entity, ResourceLocation id, Evasion evasion) {
        Evasion.Who who = evasion.who();
        if (!who.styles().isEmpty() && !who.styles().contains(CombatSystem.styleFor(entity))) {
            return false;
        }
        if (!who.clans().isEmpty() && !who.clans().contains(clanOf(entity))) {
            return false;
        }
        if (who.minClass().isPresent() && NinjaClass.of(entity).ordinal() < NinjaClass.byName(who.minClass().get()).ordinal()) {
            return false;
        }
        if (who.minTaijutsu() > 0 && stat(entity, TrainingSystem.Stat.TAIJUTSU) < who.minTaijutsu()
                || who.minSpeed() > 0 && stat(entity, TrainingSystem.Stat.SPEED) < who.minSpeed()) {
            return false;
        }
        CombatState state = CombatStates.get(entity);
        Long ready = state.evasionReadyAt.get(id);
        if (ready != null && ready > entity.level().getGameTime()) {
            return false;
        }
        if (evasion.when().airborne().orElse(false) && state.airEvasionUsed) {
            return false; // one air evasion per jump
        }
        return evasion.jutsu().isEmpty() || JutsuCaster.readyAsEvasion(entity, evasion.jutsu().get());
    }

    /**
     * The evasion {@code entity} would do in context {@code c}: the highest priority one they may use that matches
     * (and that {@code filter} allows); the roll if nothing else does.
     */
    public static ResourceLocation choose(LivingEntity entity, EvasionContext c, Predicate<ResourceLocation> filter) {
        return evasions.entrySet().stream()
                .filter(e -> filter.test(e.getKey()) && e.getValue().when().matches(c) && mayUse(entity, e.getKey(), e.getValue()))
                .max(Comparator.<Map.Entry<ResourceLocation, Evasion>>comparingInt(e -> e.getValue().priority())
                        .thenComparing(e -> e.getKey().toString(), Comparator.reverseOrder()))
                .map(Map.Entry::getKey)
                .orElse(filter.test(ROLL) ? ROLL : null);
    }

    public static ResourceLocation choose(LivingEntity entity, EvasionContext c) {
        return choose(entity, c, id -> true);
    }

    /**
     * An NPC's pick: like {@link #choose}, but a weighted draw ({@code npc_weight}) among every evasion that matches,
     * so ninjas mix their slips, circle steps and rolls. Ninja techniques (crouch) are left to the AI's own calls.
     */
    public static ResourceLocation npcChoose(LivingEntity entity, EvasionContext c) {
        float total = 0f;
        java.util.List<Map.Entry<ResourceLocation, Evasion>> pool = new java.util.ArrayList<>();
        for (Map.Entry<ResourceLocation, Evasion> e : evasions.entrySet()) {
            Evasion ev = e.getValue();
            if (ev.npcWeight() > 0 && ev.jutsu().isEmpty() && ev.when().matches(c) && mayUse(entity, e.getKey(), ev)) {
                pool.add(e);
                total += ev.npcWeight();
            }
        }
        if (pool.isEmpty()) {
            return ROLL;
        }
        pool.sort(Map.Entry.comparingByKey());
        float pick = entity.getRandom().nextFloat() * total;
        for (Map.Entry<ResourceLocation, Evasion> e : pool) {
            pick -= e.getValue().npcWeight();
            if (pick <= 0) {
                return e.getKey();
            }
        }
        return pool.get(pool.size() - 1).getKey();
    }

    /** The roll's data, or a built-in one if the data pack has none. */
    static Evasion orRoll(ResourceLocation id) {
        Evasion e = evasions.get(id);
        if (e != null) {
            return e;
        }
        return new Evasion(0, true, Evasion.Action.MOVE, java.util.Optional.empty(), Evasion.Motion.DEFAULT, Evasion.Timing.DEFAULT,
                Evasion.Cost.DEFAULT, Map.of(), Evasion.When.ANY, Evasion.Who.ANYONE,
                List.of(new Evasion.FollowUp(Evasion.FollowUp.Kind.COUNTER, CombatSystem.DODGE_COUNTER_WINDOW, -1, List.of())), 1f);
    }

    static String clanOf(LivingEntity entity) {
        if (entity instanceof Player player) {
            return ShinobiCapability.get(player).map(d -> d.identity().clanId()).orElse("");
        }
        if (entity instanceof SparringNinja ninja) {
            String clan = ninja.clanId();
            return clan == null ? "" : clan;
        }
        return "";
    }

    static float stat(LivingEntity entity, TrainingSystem.Stat stat) {
        if (entity instanceof Player player) {
            ShinobiData d = ShinobiCapability.get(player).orElse(null);
            return d == null ? 10f : stat == TrainingSystem.Stat.SPEED ? d.getSpeed() : d.getTaijutsu();
        }
        if (entity instanceof SparringNinja ninja) {
            return ninja.stat(stat);
        }
        return 10f;
    }

    @SubscribeEvent
    public static void addReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new CodecJsonLoader<>("combat/evasions", Evasion.CODEC, loaded -> evasions = loaded));
    }
}
