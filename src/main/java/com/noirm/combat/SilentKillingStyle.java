package com.noirm.combat;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.data.BodyMaps;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.TrainingDummy;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterPerks;
import com.noirm.vfx.Vfx;
import com.noirm.weapon.NinjaWeapons;
import com.noirm.weapon.ThrownWeapon;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

/**
 * Silent Killing (docs/WAVE_SILENT_KILLING.md), the fourth of the five flow styles: Zabuza's way of killing in the mist by
 * sound alone. You are never where they swing.
 * <ul>
 *   <li><b>Behind</b> isn't a move's end but a fact: standing behind the one you fight, within {@value #BEHIND_REACH}
 *       blocks, is the position; it ends when you no longer do ({@link #follow}).</li>
 *   <li><b>Shadow</b> (0-100): {@value #SHADOW_HIT} per clean hit from behind or unseen (once per move, never on a dummy),
 *       {@value #SHADOW_VANISH} per vanish from a blow still coming. On water in your own mist x{@value #WATER}, in full
 *       daylight outside it x{@value #DAYLIGHT}. {@value #SHADOW_HOLD} ticks out of the mist and it drains.</li>
 *   <li><b>Substitution Strike</b>: the vanish leaves a water clone that weaker foes go on fighting for
 *       {@value #CLONE_TICKS} ticks, and you come out already throwing Fade's jab. It costs a dot, or {@value #VANISH_SHADOW}
 *       Shadow with none left; in your own mist every second one is free.</li>
 *   <li><b>Hidden Mist</b> ({@link HiddenMist}): sneak and guard, held {@link HiddenMist#HOLD_TICKS} ticks.</li>
 *   <li><b>Quiet End</b>: a heavy press from behind on someone who hasn't noticed you, or from above ({@link #takedown}).</li>
 *   <li>Three moves and the ultimate are lessons (masters/zabuza.json, masters/mist_swordsman.json).</li>
 * </ul>
 */
public final class SilentKillingStyle {
    public static final ResourceLocation STYLE = Noirm.id("silent_killing");
    public static final Vfx.Palette PALETTE = new Vfx.Palette(0xE4E8F4, 0x6058B0, 0x1C1838, 0xA8A0E8);
    public static final String VEIL = "veil", FADE = "fade", BEHIND = "behind";
    public static final ResourceLocation NEEDLE_STEP = move("needle_step"), SMOKE_PALM = move("smoke_palm"), GHOST_CUT = move("ghost_cut"),
            WIRE_TRIP = move("wire_trip"), COLLAR_THROW = move("collar_throw");

    public static final String PERK_SMOKE = "silent_killing_smoke_palm", PERK_WIRE = "silent_killing_wire_trip",
            PERK_THROW = "silent_killing_collar_throw", PERK_EIGHT_POINTS = "silent_killing_eight_points";
    /** What the lessons' drills count: clean hits from behind or unseen, Substitution Strikes, Quiet Ends. */
    public static final String EVENT_UNSEEN = "unseen_hit", EVENT_SUBSTITUTION = "substitution_strike", EVENT_QUIET_END = "quiet_end";

    public static final float SHADOW_MAX = 100f, SHADOW_HIT = 15f, SHADOW_VANISH = 25f, VANISH_SHADOW = 40f;
    public static final int SHADOW_HOLD = 100;
    /** Two a second. */
    public static final float SHADOW_DRAIN = 0.1f;
    public static final float WATER = 1.25f, DAYLIGHT = 0.75f;
    public static final double BEHIND_REACH = 3.5;
    /** Shadow and the fight's memory outlast a quiet spell this long (ticks). */
    public static final int FIGHT_MEMORY = 600;
    /** How long the water clone holds a weaker foe's eye, and up to which rank (class C). */
    public static final int CLONE_TICKS = 20, CLONE_FOOLS = 1;
    /** Wire Trip: this many of your kunai lying or stuck within this many blocks of them. */
    public static final int WIRE_KUNAI = 2;
    public static final double WIRE_REACH = 6;
    /** Quiet End: how close, how far a drop has to be, and how sturdy a beast can still go in one. */
    public static final double TAKEDOWN_REACH = 2.8, DROP_REACH = 3.5;
    public static final float DROP_HEIGHT = 2.5f, COMMON_HEALTH = 40f;
    /** How long after noticing you (or being hit by you) someone still counts as aware. */
    public static final int AWARE_TICKS = 100;
    /** An NPC of the style, class B or better: raises the mist this often a second, and strikes out of it every so many ticks. */
    public static final float NPC_MIST = 0.12f;
    public static final int NPC_AMBUSH_MIN = 110, NPC_AMBUSH_SPREAD = 80, NPC_AMBUSH_TELL = 14;

    private SilentKillingStyle() {}

    static ResourceLocation move(String path) {
        return Noirm.id("silent_killing/" + path);
    }

    static final class Fight {
        float shadow;
        long outside = Long.MIN_VALUE;
        int paidSerial = -1, smokeSerial = -1;
    }

    /** What outlives a fight: the mist's rest, the guard held for it, every second vanish, an NPC's next ambush. */
    private static final class Own {
        int held;
        boolean asked, nextFree;
        long mistReadyAt = Long.MIN_VALUE, ambushAt = Long.MIN_VALUE;
        Vec3 ambushFrom;
    }

    private static final Map<LivingEntity, Own> OWN = BodyMaps.weak();

    private static Own own(LivingEntity entity) {
        return OWN.computeIfAbsent(entity, e -> new Own());
    }

    private static Fight fight(CombatState state) {
        return state.fight().styleState(Fight.class, Fight::new);
    }

    private static Fight fightIfPresent(CombatState state) {
        return state == null || state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
    }

    public static float shadow(CombatState state) {
        Fight f = fightIfPresent(state);
        return f == null ? 0f : f.shadow;
    }

    /** Sets the bar (tests, {@code /noirm duel shadow}). */
    public static void setShadow(LivingEntity entity, float shadow) {
        fight(CombatStates.get(entity)).shadow = Mth.clamp(shadow, 0f, SHADOW_MAX);
    }

    /** A lesson: a player needs it, an NPC of the style has it. */
    public static boolean knows(LivingEntity entity, String perk) {
        return !(entity instanceof Player) || MasterPerks.has(entity, perk);
    }

    /** What {@code gain} Shadow is worth where {@code entity} stands. */
    static float gain(LivingEntity entity, float gain) {
        if (HiddenMist.own(entity) != null) {
            boolean water = entity.isInWater() || !entity.level().getFluidState(entity.blockPosition().below()).isEmpty();
            return water ? gain * WATER : gain;
        }
        boolean sun = entity.level().isDay() && !entity.level().isRaining() && entity.level().canSeeSky(entity.blockPosition().above());
        return sun ? gain * DAYLIGHT : gain;
    }

    private static void addShadow(LivingEntity entity, CombatState state, float amount) {
        Fight f = fight(state);
        f.shadow = Math.min(SHADOW_MAX, f.shadow + gain(entity, amount));
    }

    // ---------------------------------------------------------------- hooks

    public static final FlowHooks HOOKS = new FlowHooks() {
        @Override
        public ResourceLocation deckOverride(LivingEntity entity, CombatState state, FlowStyle.Position position, String slot) {
            ResourceLocation id = FlowSystem.deckMove(entity, FlowSystem.flowOf(entity), position, slot);
            return id == null || ready(entity, state, id) ? null : position.base().deck().get("light");
        }

        @Override
        public void everyTick(LivingEntity entity, CombatState state, long now) {
            follow(entity, state);
            askForMist(entity, state, now);
            if (SMOKE_PALM.equals(state.moveId()) && state.phase() == CombatPhase.ACTIVE) {
                Fight f = fight(state);
                if (f.smokeSerial != state.moveSerial()) {
                    f.smokeSerial = state.moveSerial();
                    HiddenMist.smoke(entity, entity.position().add(Vec3.directionFromRotation(0, entity.getYRot()).scale(1.5)));
                }
            }
            if (entity instanceof SparringNinja ninja) {
                npcTick(ninja, state, now);
            }
        }

        @Override
        public void tick(LivingEntity entity, CombatState state, FlowFight fight, long now) {
            Fight f = fight.styleState(Fight.class, Fight::new);
            if (f.outside == Long.MIN_VALUE || HiddenMist.own(entity) != null) {
                f.outside = now;
            } else if (now - f.outside > SHADOW_HOLD) {
                f.shadow = Math.max(0f, f.shadow - SHADOW_DRAIN);
            }
        }

        @Override
        public void onHitLanded(LivingEntity attacker, CombatState state, LivingEntity target, ResourceLocation moveId, boolean guarded) {
            Fight f = fight(state);
            if (guarded || f.paidSerial == state.moveSerial() || !FlowSystem.worthMastering(target) || !unseen(attacker, target)) {
                return;
            }
            f.paidSerial = state.moveSerial();
            addShadow(attacker, state, SHADOW_HIT);
            if (attacker instanceof Player player) {
                Apprentices.progress(player, EVENT_UNSEEN, 1f);
            }
        }

        @Override
        public void afterHit(LivingEntity attacker, CombatState state, LivingEntity target, CombatState targetState,
                             ResourceLocation moveId, boolean guarded, float damage) {
            if (guarded || !target.isAlive()) {
                return;
            }
            if (NEEDLE_STEP.equals(moveId) && !CombatSystem.isBehind(attacker, target)) {
                Vec3 from = attacker.position(); // through them and out the other side
                if (FightCore.moveAround(attacker, target, true, 0.9f + (target.getBbWidth() + attacker.getBbWidth()) / 2)) {
                    Director.step(attacker, from, attacker.position());
                    CombatSystem.turnAway(target, 0f, 8);
                }
            } else if (WIRE_TRIP.equals(moveId)) {
                wires(attacker, target);
            }
        }

        @Override
        public float resource(CombatState state) {
            return shadow(state);
        }

        @Override
        public boolean keepFightAlive(CombatState state, long quiet, long now) {
            return quiet <= FIGHT_MEMORY && shadow(state) > 0f;
        }

        @Override
        public void onStyleLeft(LivingEntity entity, CombatState state, FlowFight fight) {
            Fight f = fight.styleStateIfPresent(Fight.class);
            if (f != null) {
                f.shadow = 0f;
            }
        }

        @Override
        public boolean copyable(ResourceLocation moveId) {
            return !SMOKE_PALM.equals(moveId) && !WIRE_TRIP.equals(moveId) && !COLLAR_THROW.equals(moveId);
        }

        // ---- the vanish

        @Override
        public boolean payVanish(LivingEntity entity, CombatState state, boolean pay) {
            Own own = own(entity);
            Fight f = fightIfPresent(state);
            if (HiddenMist.own(entity) != null) {
                if (own.nextFree) {
                    own.nextFree = !pay;
                    return true; // half a dot each: the second of two is already paid
                }
                if (pay) {
                    own.nextFree = true;
                }
            }
            if (state.duel.pips > 0) {
                state.duel.pips -= pay ? 1 : 0;
                return true;
            }
            if (f == null || f.shadow < VANISH_SHADOW) {
                own.nextFree &= !pay;
                return false;
            }
            f.shadow -= pay ? VANISH_SHADOW : 0f;
            return true;
        }

        @Override
        public void onVanish(LivingEntity entity, CombatState state, LivingEntity enemy, boolean clean) {
            if (clean) {
                addShadow(entity, state, SHADOW_VANISH);
            }
            if (FightCore.rank(enemy) <= CLONE_FOOLS) {
                CombatSystem.turnAway(enemy, 0f, CLONE_TICKS); // still busy with the water clone
            }
            // out behind them, already striking: Fade's jab, the Ghost Cut unless you chose another
            state.flowPosition = FADE;
            state.flowStyle = STYLE;
            if (CombatSystem.requestAttack(entity, AttackInput.LIGHT) && entity instanceof Player player && FlowSystem.worthMastering(enemy)) {
                Apprentices.progress(player, EVENT_SUBSTITUTION, 1f);
            }
        }

        // ---- the scenes

        @Override
        public boolean heavyPress(LivingEntity entity, CombatState state) {
            return takedown(entity, state);
        }

        @Override
        public String ultimateLocked(LivingEntity entity) {
            return knows(entity, PERK_EIGHT_POINTS) ? null : "message.noirm.silent_killing.eight_points_locked";
        }

        @Override
        public void onUltimate(LivingEntity entity, LivingEntity victim) {
            HiddenMist.raise(entity, true);
        }
    };

    /** Whether {@code id} can be thrown now: its lesson learned, and for Wire Trip the kunai in place. */
    static boolean ready(LivingEntity entity, CombatState state, ResourceLocation id) {
        if (SMOKE_PALM.equals(id)) {
            return knows(entity, PERK_SMOKE);
        }
        if (COLLAR_THROW.equals(id)) {
            return knows(entity, PERK_THROW);
        }
        if (WIRE_TRIP.equals(id)) {
            LivingEntity target = knows(entity, PERK_WIRE) ? CombatSystem.findTarget(entity, 4.5) : null;
            return target != null && kunai(entity, target).size() >= WIRE_KUNAI;
        }
        return true;
    }

    private static List<ThrownWeapon> kunai(LivingEntity thrower, LivingEntity target) {
        return target.level().getEntitiesOfClass(ThrownWeapon.class, target.getBoundingBox().inflate(WIRE_REACH),
                k -> k.getOwner() == thrower && (k.getItem().is(NinjaWeapons.KUNAI.get()) || k.getItem().is(NinjaWeapons.EXPLOSIVE_KUNAI.get())));
    }

    /** The wires pull tight: a line from each kunai to the ankles. */
    private static void wires(LivingEntity attacker, LivingEntity target) {
        if (target.level() instanceof ServerLevel level) {
            Vec3 ankles = target.position().add(0, 0.2, 0);
            for (ThrownWeapon k : kunai(attacker, target)) {
                Vfx.line(level, k.position(), ankles, PALETTE, 0.03f);
            }
        }
    }

    /** Struck without seeing it come: from behind, or from the side in a mist that blinds them. */
    static boolean unseen(LivingEntity attacker, LivingEntity target) {
        return CombatSystem.isBehind(attacker, target)
                || HiddenMist.own(attacker) != null && !CombatSystem.isFacing(target, attacker) && !com.noirm.dojutsu.Byakugan.isActive(target);
    }

    /** Keeps the position honest: Behind while you are behind them, Veil again once you aren't. */
    static void follow(LivingEntity entity, CombatState state) {
        LivingEntity target = FlowSystem.partner(entity, state);
        if (target == null && state.isCombatMode()) {
            target = CombatSystem.findTarget(entity, BEHIND_REACH);
        }
        boolean behind = target != null && entity.distanceTo(target) <= BEHIND_REACH && CombatSystem.isBehind(entity, target);
        if (behind && !BEHIND.equals(state.flowPosition)) {
            state.flowPosition = BEHIND;
            state.flowStyle = STYLE;
        } else if (!behind && BEHIND.equals(state.flowPosition)) {
            state.flowPosition = VEIL;
        }
    }

    // ---------------------------------------------------------------- the mist

    /** Sneak and guard, held a second: the hands form the seal behind the guard and the mist comes. */
    private static void askForMist(LivingEntity entity, CombatState state, long now) {
        if (!(entity instanceof Player)) {
            return;
        }
        Own own = own(entity);
        if (!state.isGuarding() || !entity.isShiftKeyDown()) {
            own.held = 0;
            own.asked = false;
            return;
        }
        if (own.asked || ++own.held < HiddenMist.HOLD_TICKS) {
            return;
        }
        own.asked = true; // once per hold
        if (HiddenMist.own(entity) != null) {
            return;
        }
        if (now < own.mistReadyAt) {
            Director.prompt(entity, "message.noirm.silent_killing.mist_rests", (own.mistReadyAt - now + 19) / 20);
        } else if (HiddenMist.raise(entity, false)) {
            own.mistReadyAt = now + HiddenMist.COOLDOWN;
            Director.prompt(entity, "message.noirm.silent_killing.mist");
        } else {
            Director.prompt(entity, "message.noirm.silent_killing.no_chakra", Math.round(HiddenMist.CHAKRA * 100));
        }
    }

    // ---------------------------------------------------------------- Quiet End

    /**
     * A heavy press that is really a takedown: behind someone who hasn't noticed you, or out of the air on top of anyone.
     * Class D ninjas and common mobs go in one; the rest take what a finisher does.
     */
    static boolean takedown(LivingEntity entity, CombatState state) {
        if (!(entity instanceof Player) || !CombatSystem.canAttack(state) || state.clinchTarget != null) {
            return false;
        }
        boolean drop = entity.fallDistance >= DROP_HEIGHT && !entity.onGround();
        LivingEntity victim = drop ? below(entity) : CombatSystem.findTarget(entity, TAKEDOWN_REACH);
        if (victim == null || !Scenes.fits(victim) || victim instanceof TrainingDummy || victim instanceof Player || victim instanceof MasterNinja
                || Crew.sameSide(entity, victim) || !FlowSystem.worthMastering(victim)
                || !drop && !(CombatSystem.isBehind(entity, victim) && unaware(victim, entity))) {
            return false;
        }
        if (!Scenes.takedown(entity, victim, Noirm.id(drop ? "silent_killing_drop" : "silent_killing_finisher"), common(victim))) {
            return false;
        }
        entity.fallDistance = 0;
        addShadow(entity, state, SHADOW_HIT);
        Apprentices.progress((Player) entity, EVENT_QUIET_END, 1f);
        return true;
    }

    private static LivingEntity below(LivingEntity entity) {
        return entity.level().getNearestEntity(entity.level().getEntitiesOfClass(LivingEntity.class,
                        entity.getBoundingBox().inflate(1.5, 0, 1.5).expandTowards(0, -DROP_REACH, 0), e -> e != entity && e.isAlive()),
                net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().ignoreLineOfSight().ignoreInvisibilityTesting(),
                entity, entity.getX(), entity.getY(), entity.getZ());
    }

    /** Hasn't noticed {@code by}: isn't after them and wasn't just hit by them, or has lost them in their mist. */
    static boolean unaware(LivingEntity victim, LivingEntity by) {
        if (HiddenMist.lostTrack(victim, by)) {
            return true;
        }
        boolean after = victim instanceof Mob mob && mob.getTarget() == by;
        boolean hit = victim.getLastHurtByMob() == by && victim.tickCount - victim.getLastHurtByMobTimestamp() < AWARE_TICKS;
        return !after && !hit;
    }

    static boolean common(LivingEntity victim) {
        int rank = FightCore.rank(victim);
        return rank == 0 || rank < 0 && victim.getMaxHealth() <= COMMON_HEALTH;
    }

    // ---------------------------------------------------------------- NPCs

    /** A jōnin of the style raises the mist, and strikes out of it: a ripple behind you, a breath later the blade. */
    private static void npcTick(SparringNinja ninja, CombatState state, long now) {
        LivingEntity target = ninja.getTarget();
        if (target == null || !target.isAlive() || FightCore.rank(ninja) < 2 || state.fight == null || Scenes.inScene(ninja) || Scenes.inScene(target)) {
            return;
        }
        Own own = own(ninja);
        if (HiddenMist.own(ninja) == null) {
            if (now >= own.mistReadyAt && now % 20 == 0 && ninja.getRandom().nextFloat() < NPC_MIST && HiddenMist.raise(ninja, false)) {
                own.mistReadyAt = now + HiddenMist.COOLDOWN;
                own.ambushAt = now + HiddenMist.RISE + NPC_AMBUSH_TELL + ninja.getRandom().nextInt(NPC_AMBUSH_SPREAD);
                own.ambushFrom = null;
            }
            return;
        }
        if (now < own.ambushAt - NPC_AMBUSH_TELL) {
            return;
        }
        if (own.ambushAt < now - NPC_AMBUSH_SPREAD) {
            next(ninja, own, now); // never planned one in this mist (a master's test raised it)
        } else if (own.ambushFrom == null && now < own.ambushAt) {
            own.ambushFrom = FightCore.roomBehind(ninja, target);
            if (own.ambushFrom != null) {
                HiddenMist.tell((ServerLevel) ninja.level(), ninja, own.ambushFrom);
            }
        } else if (now >= own.ambushAt) {
            if (own.ambushFrom != null && CombatSystem.canAttack(state) && ninja.distanceTo(target) <= HiddenMist.RADIUS
                    && FightCore.step(ninja, own.ambushFrom, target)) {
                state.flowPosition = FADE;
                state.flowStyle = STYLE;
                CombatSystem.requestAttack(ninja, AttackInput.LIGHT);
            }
            next(ninja, own, now);
        }
    }

    private static void next(SparringNinja ninja, Own own, long now) {
        own.ambushAt = now + NPC_AMBUSH_MIN + ninja.getRandom().nextInt(NPC_AMBUSH_SPREAD);
        own.ambushFrom = null;
    }
}
