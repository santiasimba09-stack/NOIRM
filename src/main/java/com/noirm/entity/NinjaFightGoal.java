package com.noirm.entity;

import com.noirm.combat.AttackInput;
import com.noirm.combat.CombatPhase;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.combat.WaterStreamStyle;
import com.noirm.combat.Perception;
import com.noirm.dojutsu.Byakugan;
import com.noirm.jutsu.CastType;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.jutsu.ModeSystem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * How a ninja fights: close in, throw a combo, back off, and react to the opponent's wind-ups
 * with a guard, a dodge or a substitution (more often against weaker opponents, since their
 * attacks look slower to it: perception works both ways).
 *
 * <p><b>Jutsu</b> are picked by range: a mode or shadow clones to open a fight, projectiles and
 * binds at range, a Chidori-style dash in between, bursts and the Rasengan up close, a dome or
 * a wall when badly hurt. NPCs pay chakra like players (see {@code SparringNinja.chakra()}),
 * respect each jutsu's cooldown, keep a little chakra back for a Substitution, and never fire
 * through a crew mate. Crew mates cast what's in their loadout. All tuning is below.
 *
 * <p><b>Weapons:</b> a bow or crossbow in hand makes them keep their distance and shoot; a
 * shield makes them guard rather than dodge. Swords and the like just make their hits count
 * more (that's in {@code CombatSystem}).
 */
public class NinjaFightGoal extends Goal {
    private static final double ATTACK_RANGE = 2.7;
    private static final float BASE_REACTION_CHANCE = 0.25f;

    // ---------------------------------------------------------------- jutsu tuning
    /** Ticks between jutsu decisions. */
    static final int JUTSU_THINK_TICKS = 8;
    /** Rest after casting a jutsu before the next one (random in between). */
    static final int JUTSU_REST_MIN = 30;
    static final int JUTSU_REST_MAX = 70;
    /** The first jutsu of a fight can come this soon. */
    static final int JUTSU_FIRST_REST = 6;
    /** Chances per decision: a ranged jutsu at range, a close one up close, a dash or flicker in between. */
    static final float RANGED_CHANCE = 0.6f;
    static final float CLOSE_CHANCE = 0.3f;
    static final float DASH_CHANCE = 0.35f;
    /** Chance to open a fight with a mode (Lightning Armor…) or shadow clones, if they know one. */
    static final float OPENER_CHANCE = 0.8f;
    /** Below this share of health with the enemy close: chance of a defensive jutsu (dome, wall). */
    static final float DEFENSIVE_HEALTH = 0.5f;
    static final float DEFENSIVE_CHANCE = 0.4f;
    /** Range bands (blocks). */
    static final double CLOSE_RANGE = 4.0;
    static final double DASH_MIN = 3.5;
    static final double DASH_MAX = 9.0;
    static final double RANGED_MIN = 4.5;
    static final double RANGED_MAX = 20.0;
    /** Chakra kept back for a Substitution (offensive jutsu won't dip below it). */
    static final float CHAKRA_RESERVE = 15f;
    /** Village residents don't use S-rank jutsu at home (craters in their own streets). */
    static final String RESIDENT_BANNED_RANK = "S";

    // ---------------------------------------------------------------- weapon tuning
    /** With a bow or crossbow: the distance band they keep, draw / reload time, arrow speed and spread. */
    static final double ARCHER_MIN = 6;
    static final double ARCHER_MAX = 14;
    static final int BOW_DRAW_TICKS = 20;
    static final int CROSSBOW_RELOAD_TICKS = 32;
    static final float ARROW_SPEED = 2.4f;
    static final float ARROW_SPREAD = 3f;
    /** When the opponent winds up and they react: chance to guard (rather than dodge), with and without a shield. */
    static final float GUARD_CHANCE = 0.6f;
    static final float SHIELD_GUARD_CHANCE = 0.9f;

    // ---------------------------------------------------------------- style tuning (the styles wave)
    /** The style decides how a ninja defends: chance to guard (rather than dodge) by guard type. */
    static final float ARMOURED_GUARD_CHANCE = 0.9f;
    static final float COUNTER_GUARD_CHANCE = 0.85f;
    static final float PARRY_GUARD_CHANCE = 0.7f;
    /** A counter stance holds its guard this long, waiting to answer. */
    static final int COUNTER_GUARD_TICKS = 24;
    /** A feinting style feints this often per wind-up (then follows up at once). */
    static final float FEINT_CHANCE = 0.3f;
    /** A style with an aerial bonus jumps into its attack this often when a combo starts. */
    static final float AERIAL_JUMP_CHANCE = 0.35f;
    /** Light-footed styles (combat speed at least this) circle the opponent between combos. */
    static final float CIRCLE_SPEED = 1.1f;
    static final float CIRCLE_STRAFE = 0.55f;

    private static final List<List<AttackInput>> COMBOS = List.of(
            List.of(AttackInput.LIGHT, AttackInput.LIGHT, AttackInput.LIGHT),
            List.of(AttackInput.LIGHT, AttackInput.LIGHT, AttackInput.HEAVY),
            List.of(AttackInput.LIGHT, AttackInput.HEAVY),
            List.of(AttackInput.HEAVY),
            List.of(AttackInput.LAUNCHER, AttackInput.LIGHT),
            List.of(AttackInput.LIGHT, AttackInput.BACK_HEAVY),
            List.of(AttackInput.BACK_LIGHT, AttackInput.LIGHT, AttackInput.HEAVY),
            List.of(AttackInput.FORWARD_LIGHT, AttackInput.LIGHT),
            List.of(AttackInput.LIGHT, AttackInput.LIGHT, AttackInput.LAUNCHER, AttackInput.LIGHT, AttackInput.LIGHT),
            // The rebuild's long strings: the full light route to its ender, and its branches.
            List.of(AttackInput.LIGHT, AttackInput.LIGHT, AttackInput.LIGHT, AttackInput.LIGHT, AttackInput.LIGHT),
            List.of(AttackInput.LIGHT, AttackInput.LIGHT, AttackInput.LIGHT, AttackInput.LIGHT, AttackInput.HEAVY),
            List.of(AttackInput.LIGHT, AttackInput.LIGHT, AttackInput.LIGHT, AttackInput.HEAVY),
            List.of(AttackInput.BACK_LIGHT, AttackInput.LIGHT, AttackInput.LIGHT, AttackInput.LIGHT));
    /** Against a raised guard, pressing: a quick hit puts them in the aggressive sub-stance, whose heavy is often a guard break. */
    private static final List<AttackInput> GUARD_BREAK = List.of(AttackInput.LIGHT, AttackInput.HEAVY);
    /** Chance per tick (in dash range, between combos) of a dash strike: sprinting into an attack. */
    static final float DASH_STRIKE_CHANCE = 0.08f;
    static final double DASH_STRIKE_MIN = 3.2;
    static final double DASH_STRIKE_MAX = 6.0;
    /** Against a raised guard: grab (grabs beat guard), knee twice, then headbutt or throw. */
    private static final List<List<AttackInput>> GRAPPLES = List.of(
            List.of(AttackInput.GRAB, AttackInput.LIGHT, AttackInput.LIGHT, AttackInput.HEAVY),
            List.of(AttackInput.GRAB, AttackInput.LIGHT, AttackInput.BACK_HEAVY));

    /** A flow style's ninja (the redesign) throws whole strings this often, to reach the position's finisher. */
    static final float FLOW_FULL_STRING = 0.5f;
    /** Odds of each flow press after the first: heavy (a break that moves position) and third (the third deck slot). */
    static final float FLOW_HEAVY = 0.25f, FLOW_THIRD = 0.25f;

    private static final ResourceLocation SUBSTITUTION = com.noirm.Noirm.id("universal/substitution");
    /** The ninja evasions (data/noirm/combat/evasions) and how often a ninja who has them reaches for them. */
    private static final ResourceLocation EVADE_SUBSTITUTION = com.noirm.Noirm.id("substitution");
    private static final ResourceLocation EVADE_ROTATION = com.noirm.Noirm.id("rotation");
    static final float SUBSTITUTION_CHANCE = 0.25f;
    static final float ROTATION_CHANCE = 0.35f;
    /** A ninja evades when the hit is this many ticks away, plus 0..spread (a perfect slip needs 5 or fewer). */
    static final int EVADE_LEAD_MIN = 2;
    static final int EVADE_LEAD_SPREAD = 3;
    /** Jutsu behaviors by when they're used. */
    private static final Set<String> RANGED = union(Set.of("projectile", "genjutsu", "beam", "bind", "pillar", "rain", "cloud", "strike", "wave", "ash_cloud", "chain",
            "mirage", "tree_bind", "shadow_stitch", "attraction", "equilibrium", "poison_mist",
            "wood_roots", "wood_dragon", "deep_forest", "wood_colossus", "maelstrom",
            "phoenix", "net", "running_fire", "spiral", "rolling_blast", "water_prison", "water_whip", "pressure", "dust_cloud", "air_drill", "sickle_weasel", "rasenshuriken", "murder", "four_pillars", "lightning_beast", "kirin", "false_darkness", "earth_fist", "mud_swamp", "prison_dome", "opening_earth", "sandwich", "beast",
            "wood_binding", "wood_spears", "great_forest", "wooden_hands", "pillar_prison", "flowering_trees", "ice_lance", "ice_prison", "ice_whale", "molten_fists", "laser_circus", "storm_hounds", "landmine", "clay_spiders", "great_sun", "dust_cube", "dust_ray", "dust_grains", "sand_bind", "iron_gathering", "chains", "chain_lances", "chain_cage", "air_palm", "stream"),
            com.noirm.jutsu.KekkeiTechniquesA.NPC_RANGED, com.noirm.jutsu.KekkeiTechniquesB.NPC_RANGED);
    private static final Set<String> CLOSE = union(Set.of("burst", "nova", "rasengan", "palms", "susanoo",
            "giant_fist", "repulsion", "derangement", "scalpel_strike", "encampment"),
            com.noirm.jutsu.KekkeiTechniquesA.NPC_CLOSE);
    private static final Set<String> DASH = Set.of("dash_strike");
    private static final Set<String> FLICKER = Set.of("flicker");
    private static final Set<String> OPENERS = Set.of("mode", "shadow_clone", "wood_clone", "buff", "susanoo", "hawks", "hundred_healings");
    private static final Set<String> DEFENSIVE = union(Set.of("dome", "wall", "wood_dome", "ice_wall", "magma_wall", "susanoo", "regen_burst", "renewal", "healing_field", "great_barrier"),
            com.noirm.jutsu.KekkeiTechniquesB.NPC_DEFENSIVE);

    /** Two behaviour sets as one (each nature family lists its own, see e.g. KekkeiTechniquesA). */
    @SafeVarargs
    private static Set<String> union(Set<String>... sets) {
        java.util.Set<String> all = new java.util.HashSet<>();
        for (Set<String> set : sets) {
            all.addAll(set);
        }
        return Set.copyOf(all);
    }

    private final SparringNinja ninja;
    private final Deque<AttackInput> combo = new ArrayDeque<>();
    private int attackCooldown;
    private int jutsuRest;
    private boolean openerDone;
    private int guardTicks;
    private boolean reactedToCurrentWindup;
    /** A planned evasion: from whom, and how many ticks before their hit lands. */
    private LivingEntity evadeFrom;
    private int evadeLead;
    /** A counter guard waiting for a long wind-up: raised {@link #guardLead} ticks before the blow, so its window meets it. */
    private LivingEntity guardFrom;
    private int guardLead;
    /** Whether this wind-up was already considered for a feint. */
    private boolean feintConsidered;
    /** Which way it circles (1 or -1); flips now and then. */
    private float circleSide = 1f;
    /** Which way it listens, lost in a mist. */
    private float listenYaw;
    /** Bow drawn (or crossbow loading) for this many ticks. */
    private int drawTicks;

    public NinjaFightGoal(SparringNinja ninja) {
        this.ninja = ninja;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = ninja.getTarget();
        return target != null && target.isAlive() && !ninja.isYielded() && !com.noirm.downed.Carry.isCarried(ninja); // never while down
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        openerDone = false;
        jutsuRest = JUTSU_FIRST_REST;
        drawTicks = 0;
        guardFrom = evadeFrom = null; // a plan from an earlier fight is no plan for this one
    }

    @Override
    public void stop() {
        combo.clear();
        guardFrom = evadeFrom = null; // the fight is over: no planned guard or sway fires later
        CombatSystem.setGuard(ninja, false);
        ninja.setShiftKeyDown(false);
        ninja.getNavigation().stop();
        ninja.stopUsingItem();
        if (ModeSystem.activeMode(ninja) != null && !(ninja instanceof ShadowClone)) {
            ModeSystem.end(ninja); // the fight's over: power down
        }
    }

    @Override
    public void tick() {
        LivingEntity target = ninja.getTarget();
        if (target == null) {
            return;
        }
        CombatState self = CombatStates.get(ninja);
        // the timers run on whatever happens below (a turned ninja's rest isn't frozen while it's turned)
        if (attackCooldown > 0) {
            attackCooldown--;
        }
        if (jutsuRest > 0) {
            jutsuRest--;
        }
        if (com.noirm.combat.FightCore.npcTick(ninja, target)) {
            combo.clear(); // a vanish, a chase, a finisher, a step out of reach (or it is in a paired scene)
            attackCooldown = Math.max(attackCooldown, 4);
            guardFrom = evadeFrom = null;
            return;
        }
        if (com.noirm.combat.Scenes.inScene(target)) {
            combo.clear(); // someone else's finisher: wait for it to end (G4)
            ninja.getNavigation().stop();
            ninja.getLookControl().setLookAt(target, 30f, 30f);
            return;
        }
        if (self.turnedAway(ninja.level().getGameTime())) {
            // turned by a blow (a perfect Redirect, River Turn): hold that facing for its beat, back to the fight
            float yaw = self.turnedYaw();
            CombatSystem.holdTurn(ninja, yaw);
            Vec3 ahead = ninja.getEyePosition().add(Vec3.directionFromRotation(0f, yaw).scale(4.0));
            ninja.getLookControl().setLookAt(ahead.x, ahead.y, ahead.z, 60f, 60f);
            ninja.getNavigation().stop();
            guardFrom = evadeFrom = null; // a planned guard or sway was for a blow it no longer faces
            return;
        }
        if (com.noirm.combat.HiddenMist.hidden(ninja, target)) {
            listenFor(target, self);
            return;
        }
        ninja.getLookControl().setLookAt(target, 60f, 60f);
        double distance = ninja.distanceTo(target);
        payForMode();
        if (ninja.tickCount % 160 == 40 && distance > 2.5 && ninja.getMaxHealth() >= 40 && ninja.getRandom().nextInt(3) == 0 && !(ninja instanceof ShadowClone)) {
            com.noirm.weapon.WeaponCare.imbue(ninja, 0.6f + 0.4f * ninja.getRandom().nextFloat()); // a strong one fills the blade with their nature
        }

        if (self.phase() == CombatPhase.STAGGER) {
            combo.clear();
            guardFrom = evadeFrom = null; // staggered: the plan for the blow is gone with the stagger
            ninja.stopUsingItem();
            drawTicks = 0;
            // Held in a clinch: struggle free now and then.
            if (self.clinchedBy() != null && ninja.getRandom().nextFloat() < 0.04f) {
                CombatSystem.requestDodge(ninja, -1f, 0f);
            }
            return;
        }
        if (guardTicks > 0 && --guardTicks == 0) {
            CombatSystem.setGuard(ninja, false);
            ninja.setShiftKeyDown(false); // an Eat It guard drops with the guard
        }
        reactToOpponent(target, distance);
        if (com.noirm.combat.FightCore.npcClashTick(ninja)) {
            ninja.getNavigation().stop();
            return; // meeting the blow with one of its own
        }
        tickGuardPlan();
        int owed = com.noirm.combat.FightCore.npcAnswer(ninja, target);
        if (owed > 0 && distance <= ATTACK_RANGE + 0.5) {
            // call and response (K1): it blocked your string, now it's its turn, as long as yours was
            CombatSystem.setGuard(ninja, false);
            guardTicks = 0;
            attackCooldown = 0;
            combo.clear();
            combo.add(AttackInput.LIGHT);
            while (combo.size() < owed) {
                combo.add(combo.size() == owed - 1 && ninja.getRandom().nextBoolean() ? AttackInput.HEAVY : AttackInput.LIGHT);
            }
        }
        if (com.noirm.aburame.AburameFightGoal.tick(ninja, target, distance)) {
            return; // an Aburame fights at range, with insects (docs/ABURAME.md, 2.11)
        }
        if (com.noirm.dojutsu.EyeTactics.tick(ninja, target, distance)) {
            combo.clear();
            return; // the Mangekyō's powers, each in its moment
        }
        var giants = com.noirm.dojutsu.SusanooTactics.tick(ninja, target, distance);
        if (giants != com.noirm.dojutsu.SusanooTactics.Answer.NONE) { // a Susanoo on the field changes the fight
            combo.clear();
            if (giants == com.noirm.dojutsu.SusanooTactics.Answer.JUTSU) {
                thinkJutsu(target, distance, false);
            }
            return;
        }

        // Badly hurt crew mates back off to recover, guard up, and only throw jutsu from range.
        if (com.noirm.ally.AllyMind.shouldRetreat(ninja)) {
            combo.clear();
            if (distance < 8) {
                Vec3 away = ninja.position().subtract(target.position()).normalize().scale(6);
                ninja.getNavigation().moveTo(ninja.getX() + away.x, ninja.getY(), ninja.getZ() + away.z, 1.2);
            }
            if (distance < 3 && !self.isGuarding()) {
                CombatSystem.setGuard(ninja, true);
                guardTicks = 20;
            }
            thinkJutsu(target, distance, true);
            return;
        }
        if (holdsRangedWeapon() && distance > ATTACK_RANGE) {
            archer(target, distance, self);
            thinkJutsu(target, distance, false);
            return;
        }
        if (drawTicks > 0) {
            drawTicks = 0;
            ninja.stopUsingItem();
        }
        if (guardFrom != null || evadeFrom != null && WaterStreamStyle.isWaterStream(ninja)) {
            ninja.getNavigation().stop(); // waiting to raise the guard for a blow, or to sway: no string of its own meanwhile
            return;
        }
        boolean busy = self.phase() != CombatPhase.IDLE || self.isGuarding();
        if (!busy && combo.isEmpty() && WaterStreamStyle.npcHoldsStill(ninja, self, ninja.level().getGameTime())) {
            ninja.getNavigation().stop(); // Water Stream: still water between blows (it still guards and parries, above)
            return;
        }
        com.noirm.ally.Tactics.Range range = com.noirm.ally.Tactics.range(ninja);
        if (busy) {
            ninja.getNavigation().stop();
        } else if (range == com.noirm.ally.Tactics.Range.FAR || (range == com.noirm.ally.Tactics.Range.MID && attackCooldown > 0)) {
            holdBand(target, distance, range); // a crew mate's tactics: hang back (mid range only between combos)
        } else if (distance > ATTACK_RANGE - 0.2) {
            ninja.getNavigation().moveTo(target, 1.0);
        } else {
            ninja.getNavigation().stop();
        }

        thinkJutsu(target, distance, false);
        com.noirm.combat.StyleIdentity identity = com.noirm.combat.StyleSystem.identityOf(ninja);
        styleTactics(target, distance, self, identity, busy);
        CombatState opponent = CombatStates.getIfPresent(target);
        // A perfect dodge just opened a counter window: strike now (it lands from behind or beside them).
        if (self.dodgeCounterTicks() > 0 && !self.isGuarding() && CombatSystem.canAttackNow(ninja)) {
            combo.clear();
            if (CombatSystem.requestAttack(ninja, AttackInput.LIGHT)) {
                attackCooldown = 6;
                return;
            }
        }
        if (combo.isEmpty() && attackCooldown <= 0 && distance <= 2.2 && !self.isGuarding()
                && opponent != null && opponent.isGuarding() && ninja.getRandom().nextFloat() < 0.5f) {
            combo.addAll(ninja.getRandom().nextBoolean() ? GUARD_BREAK : GRAPPLES.get(ninja.getRandom().nextInt(GRAPPLES.size())));
        }
        if (combo.isEmpty() && attackCooldown <= 0 && distance > DASH_STRIKE_MIN && distance < DASH_STRIKE_MAX && !self.isGuarding()
                && ninja.getRandom().nextFloat() < DASH_STRIKE_CHANCE) {
            // A dash strike to close the gap: sprint in, then the forward attack (and maybe a follow-up).
            ninja.getNavigation().moveTo(target, 1.6);
            combo.add(ninja.getRandom().nextBoolean() ? AttackInput.FORWARD_HEAVY : AttackInput.FORWARD_LIGHT);
            if (ninja.getRandom().nextBoolean()) {
                combo.add(AttackInput.LIGHT);
            }
        }
        if (combo.isEmpty() && attackCooldown <= 0 && distance <= ATTACK_RANGE && !self.isGuarding()) {
            com.noirm.combat.FlowStyle flow = com.noirm.combat.FlowSystem.flowOf(ninja);
            combo.addAll(flow != null ? flowString(flow.stringLength()) : COMBOS.get(ninja.getRandom().nextInt(COMBOS.size())));
            if (identity.strike().aerial() > 1f && ninja.onGround() && ninja.getRandom().nextFloat() < AERIAL_JUMP_CHANCE) {
                ninja.getJumpControl().jump(); // the Crane, the Monkey: into the air, where they hit harder
            }
        }
        if (!combo.isEmpty() && CombatSystem.canAttackNow(ninja)) {
            boolean dashing = combo.peek() == AttackInput.FORWARD_HEAVY || combo.peek() == AttackInput.FORWARD_LIGHT;
            AttackInput press = WaterStreamStyle.ninjaPress(ninja, target, combo.peek());
            if (distance > (dashing ? DASH_STRIKE_MAX : ATTACK_RANGE + 1)) {
                combo.clear(); // target escaped: stop swinging at air
            } else if (CombatSystem.requestAttack(ninja, press)) {
                combo.poll();
                if (combo.isEmpty()) {
                    attackCooldown = 20 + ninja.getRandom().nextInt(25);
                }
            }
        }
    }

    // ---------------------------------------------------------------- lost in the mist

    /** Blind in a hidden mist: no strings at the empty air. It goes where it last heard them, and there stands and listens. */
    private void listenFor(LivingEntity target, CombatState self) {
        combo.clear();
        guardFrom = evadeFrom = null;
        ninja.stopUsingItem();
        drawTicks = 0;
        if (guardTicks > 0 && --guardTicks == 0) {
            CombatSystem.setGuard(ninja, false);
        }
        if (self.phase() == CombatPhase.STAGGER) {
            return;
        }
        Vec3 heard = com.noirm.combat.HiddenMist.heard(ninja, target);
        if (heard != null && ninja.position().distanceToSqr(heard) > 2.0) {
            ninja.getLookControl().setLookAt(heard.x, heard.y + 1.2, heard.z, 60f, 60f);
            ninja.getNavigation().moveTo(heard.x, heard.y, heard.z, 0.8);
            return;
        }
        ninja.getNavigation().stop();
        if (ninja.tickCount % 30 == 0) { // turning on the spot, guard up now and then
            listenYaw = ninja.getYRot() + 60 + ninja.getRandom().nextInt(180);
            if (guardTicks <= 0 && ninja.getRandom().nextFloat() < 0.35f) {
                CombatSystem.setGuard(ninja, true);
                guardTicks = 16;
            }
        }
        Vec3 ahead = ninja.getEyePosition().add(Vec3.directionFromRotation(0f, listenYaw).scale(4.0));
        ninja.getLookControl().setLookAt(ahead.x, ahead.y, ahead.z, 12f, 30f);
    }

    // ---------------------------------------------------------------- style tactics

    /**
     * What the style changes in how a ninja moves: a feinting style sometimes cancels its wind-up and
     * strikes at once; light-footed styles circle the opponent between combos (hit and run).
     */
    private void styleTactics(LivingEntity target, double distance, CombatState self, com.noirm.combat.StyleIdentity identity, boolean busy) {
        if (self.phase() != CombatPhase.WINDUP) {
            feintConsidered = false;
        } else if (!feintConsidered) {
            feintConsidered = true;
            if (identity.feint().isPresent() && self.feintTicks() == 0 && ninja.getRandom().nextFloat() < FEINT_CHANCE
                    && CombatSystem.tryFeint(ninja)) {
                combo.clear();
                combo.add(ninja.getRandom().nextBoolean() ? AttackInput.LIGHT : AttackInput.HEAVY); // the real blow, right after
                return;
            }
        }
        boolean blindSide = com.noirm.dojutsu.BlindSpot.study(ninja, target); // the best find out where a Byakugan doesn't look
        if (blindSide && !busy && combo.isEmpty() && distance < 5.5) {
            float round = com.noirm.dojutsu.BlindSpot.wayRound(ninja, target);
            if (round != 0f) {
                ninja.getNavigation().stop();
                ninja.getMoveControl().strafe(distance < 2.0 ? -0.3f : distance > 3 ? 0.4f : 0f, round * CIRCLE_STRAFE * 1.6f);
            } else {
                attackCooldown = Math.min(attackCooldown, 2);
            }
        } else if (!busy && attackCooldown > 0 && combo.isEmpty() && identity.moveSpeed() >= CIRCLE_SPEED && distance < 4.5) {
            if (ninja.getRandom().nextFloat() < 0.02f) {
                circleSide = -circleSide;
            }
            ninja.getNavigation().stop();
            ninja.getMoveControl().strafe(distance < 2.2 ? -0.5f : 0f, circleSide * CIRCLE_STRAFE);
        }
    }

    // ---------------------------------------------------------------- jutsu

    /** Keeps the distance band a crew mate's range tactic asks for. */
    private void holdBand(LivingEntity target, double distance, com.noirm.ally.Tactics.Range range) {
        boolean far = range == com.noirm.ally.Tactics.Range.FAR;
        double min = far ? com.noirm.ally.Tactics.FAR_MIN : com.noirm.ally.Tactics.MID_MIN;
        double max = far ? com.noirm.ally.Tactics.FAR_MAX : com.noirm.ally.Tactics.MID_MAX;
        if (distance > max) {
            ninja.getNavigation().moveTo(target, 1.0);
        } else if (distance < min) {
            Vec3 away = ninja.position().subtract(target.position()).normalize().scale(4);
            ninja.getNavigation().moveTo(ninja.getX() + away.x, ninja.getY(), ninja.getZ() + away.z, 1.15);
        } else {
            ninja.getNavigation().stop();
        }
    }

    /** Chakra kept back: the Substitution reserve, or half their chakra when told to conserve it. */
    private float chakraReserve() {
        return com.noirm.ally.Tactics.jutsuUse(ninja) == com.noirm.ally.Tactics.JutsuUse.CONSERVE
                ? Math.max(CHAKRA_RESERVE, ninja.maxChakra() * com.noirm.ally.Tactics.CONSERVE_RESERVE) : CHAKRA_RESERVE;
    }

    private boolean answered;

    /** Somebody lets a great jutsu go at this one: answer it with one of their own, so that they meet. The better the ninja, the more often. */
    private boolean answerJutsu(LivingEntity target, double distance) {
        JutsuDefinition coming = com.noirm.jutsu.JutsuMeeting.coming(target, ninja);
        if (coming == null) {
            answered = false;
            return false;
        }
        if (answered || distance < 4 || distance > 26 || !CombatSystem.canAct(ninja)) {
            return false;
        }
        answered = true;
        if (ninja.getRandom().nextFloat() > Math.min(0.75f, 0.25f + com.noirm.bounty.NinjaClass.power(ninja) * 0.004f)) {
            return false;
        }
        List<ResourceLocation> options = new java.util.ArrayList<>(ninja.castableJutsu().stream().filter(id -> {
            JutsuDefinition def = JutsuData.get(id);
            return def != null && com.noirm.jutsu.JutsuMeeting.front(def) && def.cast() != CastType.CHANNEL && JutsuCaster.npcReady(ninja, id) && JutsuCaster.checkRequirements(ninja, id, def) == JutsuCaster.Result.OK
                    && ninja.chakra() - JutsuCaster.cost(ninja, id, def) >= chakraReserve();
        }).toList());
        if (options.isEmpty()) {
            return false;
        }
        options.sort(java.util.Comparator.comparingInt(id -> com.noirm.jutsu.JutsuClash.beats(JutsuData.get(id).nature().orElse(null), coming.nature().orElse(null)) ? 0 : 1)); // what beats it, if they have it
        return cast(options.get(0), target, 1f, false);
    }

    /** Every few ticks, between combos: maybe use a jutsu that suits the range. */
    private void thinkJutsu(LivingEntity target, double distance, boolean retreating) {
        if (com.noirm.ally.Tactics.jutsuUse(ninja) != com.noirm.ally.Tactics.JutsuUse.NONE && answerJutsu(target, distance)) {
            jutsuRest = JUTSU_REST_MIN;
            return;
        }
        if (com.noirm.ally.Tactics.jutsuUse(ninja) == com.noirm.ally.Tactics.JutsuUse.NONE) {
            return; // told to fight without jutsu
        }
        if (jutsuRest > 0 || !combo.isEmpty() || ninja.tickCount % JUTSU_THINK_TICKS != 0 || !CombatSystem.canAct(ninja)) {
            return;
        }
        var random = ninja.getRandom();
        ResourceLocation pick = null;
        boolean away = false;
        if (!openerDone) {
            openerDone = true;
            if (!retreating && random.nextFloat() < OPENER_CHANCE) {
                pick = choose(OPENERS, distance, false);
            }
        }
        if (pick == null && distance < 6 && ninja.getHealth() < ninja.getMaxHealth() * DEFENSIVE_HEALTH && random.nextFloat() < DEFENSIVE_CHANCE) {
            pick = choose(DEFENSIVE, distance, false);
        }
        if (pick == null && retreating && distance < CLOSE_RANGE && random.nextFloat() < DASH_CHANCE) {
            pick = choose(FLICKER, distance, false);
            away = true; // a body flicker out of reach
        }
        if (pick == null && !retreating && distance <= CLOSE_RANGE && random.nextFloat() < CLOSE_CHANCE) {
            pick = choose(CLOSE, distance, false);
        }
        if (pick == null && !retreating && distance >= DASH_MIN && distance <= DASH_MAX && random.nextFloat() < DASH_CHANCE) {
            pick = choose(DASH, distance, false);
        }
        boolean clear = distance >= RANGED_MIN && ninja.hasLineOfSight(target) && clearShot(target);
        if (pick == null && clear && distance <= RANGED_MAX && com.noirm.prosthetic.Kote.npcShots(ninja) > 0
                && random.nextFloat() < RANGED_CHANCE * com.noirm.prosthetic.Kote.NPC_SHOT_CHANCE) {
            aim(target, false); // a Kote scroll: no chakra, no seals (docs/WAVE_GENETICS.md G2 part 2)
            if (com.noirm.prosthetic.Kote.npcFire(ninja)) {
                jutsuRest = JUTSU_REST_MIN + random.nextInt(JUTSU_REST_MAX - JUTSU_REST_MIN + 1);
                return;
            }
        }
        if (pick == null && clear && distance <= RANGED_MAX && random.nextFloat() < RANGED_CHANCE) {
            pick = choose(RANGED, distance, true);
        }
        if (pick == null && !retreating && distance > DASH_MAX && random.nextFloat() < DASH_CHANCE) {
            pick = choose(FLICKER, distance, false); // too far: flicker in
        }
        if (pick == null && distance >= RANGED_MIN && !clear && ninja.hasLineOfSight(target) && ninja.getNavigation().isDone()) {
            sidestep(target); // a crew mate in the way: find a clear line
        }
        if (pick != null && cast(pick, target, 0.5f + 0.5f * random.nextFloat(), away)) {
            jutsuRest = JUTSU_REST_MIN + random.nextInt(JUTSU_REST_MAX - JUTSU_REST_MIN + 1);
            if (com.noirm.ally.Tactics.jutsuUse(ninja) == com.noirm.ally.Tactics.JutsuUse.CONSERVE) {
                jutsuRest *= com.noirm.ally.Tactics.CONSERVE_REST_FACTOR;
            }
        }
    }

    /** A random castable jutsu with one of {@code behaviors} that's ready, affordable and in range, or null. */
    private ResourceLocation choose(Set<String> behaviors, double distance, boolean ranged) {
        List<ResourceLocation> options = ninja.castableJutsu().stream().filter(id -> {
            JutsuDefinition def = JutsuData.get(id);
            if (def == null || !behaviors.contains(def.behavior()) || def.cast() == CastType.CHANNEL || id.equals(SUBSTITUTION)) {
                return false;
            }
            if (ninja.isResident() && RESIDENT_BANNED_RANK.equals(def.rank())) {
                return false;
            }
            if (ranged && def.params().range() > 0 && distance > def.params().range() + 1) {
                return false; // out of its reach
            }
            if ("mode".equals(def.behavior()) && ModeSystem.groupOn(ninja, id, def)) {
                return false; // already powered up that way (casting it again would switch it off or swap it)
            }
            if (("shadow_clone".equals(def.behavior()) || "wood_clone".equals(def.behavior())) && (ninja instanceof ShadowClone || hasClones())) {
                return false;
            }
            return JutsuCaster.npcReady(ninja, id) && JutsuCaster.checkRequirements(ninja, id, def) == JutsuCaster.Result.OK
                    && ninja.chakra() - JutsuCaster.cost(ninja, id, def) >= chakraReserve();
        }).toList();
        return options.isEmpty() ? null : options.get(ninja.getRandom().nextInt(options.size()));
    }

    /** Faces the target (or away from it) and casts, paying the chakra. */
    private boolean cast(ResourceLocation id, LivingEntity target, float charge, boolean away) {
        JutsuDefinition def = JutsuData.get(id);
        if (def == null) {
            return false;
        }
        float cost = JutsuCaster.cost(ninja, id, def);
        if (ninja.chakra() < cost) {
            return false;
        }
        if (target != null) {
            aim(target, away);
        }
        if (!JutsuCaster.npcCast(ninja, id, charge)) {
            return false;
        }
        ninja.tryUseChakra(cost);
        return true;
    }

    /** Modes cost chakra every second while on; out of chakra, the mode ends. */
    private void payForMode() {
        if (ninja instanceof ShadowClone) {
            return;
        }
        for (ResourceLocation mode : ModeSystem.activeModes(ninja)) {
            JutsuDefinition def = JutsuData.get(mode);
            float drain = def == null ? 0f : def.mode().map(JutsuDefinition.Mode::drain).orElse(0f) / 20f;
            if (drain > 0 && !ninja.tryUseChakra(drain)) {
                ModeSystem.end(ninja, mode);
            }
        }
    }

    private boolean hasClones() {
        return !ninja.level().getEntitiesOfClass(ShadowClone.class, ninja.getBoundingBox().inflate(32), c -> c.isOwnedBy(ninja)).isEmpty();
    }

    /** Turns to face the target exactly (jutsu fly where the caster looks), or straight away from it. */
    private void aim(LivingEntity target, boolean away) {
        double dx = target.getX() - ninja.getX();
        double dz = target.getZ() - ninja.getZ();
        double dy = target.getY(0.5) - ninja.getEyeY();
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f + (away ? 180f : 0f);
        float pitch = away ? 0f : (float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
        ninja.setYRot(yaw);
        ninja.setYHeadRot(yaw);
        ninja.setYBodyRot(yaw);
        ninja.setXRot(pitch);
    }

    /** Nobody on their side stands in the line between them and the target. */
    private boolean clearShot(LivingEntity target) {
        Vec3 from = ninja.getEyePosition();
        Vec3 to = target.position().add(0, target.getBbHeight() * 0.5, 0);
        Vec3 line = to.subtract(from);
        double length = line.lengthSqr();
        if (length < 1e-4) {
            return true;
        }
        for (LivingEntity other : ninja.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(1.5),
                e -> e != ninja && e != target && e.isAlive() && (JutsuEffects.isFriendly(ninja, e) || ninja.isAlliedTo(e)))) {
            Vec3 center = other.position().add(0, other.getBbHeight() * 0.5, 0);
            double t = Mth.clamp(center.subtract(from).dot(line) / length, 0, 1);
            if (from.add(line.scale(t)).distanceTo(center) < other.getBbWidth() * 0.5 + 0.6) {
                return false;
            }
        }
        return true;
    }

    /** Steps a few blocks to the side to get a clear line on the target. */
    private void sidestep(LivingEntity target) {
        Vec3 toTarget = target.position().subtract(ninja.position());
        Vec3 side = new Vec3(-toTarget.z, 0, toTarget.x).normalize().scale(ninja.getRandom().nextBoolean() ? 3 : -3);
        ninja.getNavigation().moveTo(ninja.getX() + side.x, ninja.getY(), ninja.getZ() + side.z, 1.1);
    }

    // ---------------------------------------------------------------- bows and crossbows

    private boolean holdsRangedWeapon() {
        ItemStack weapon = ninja.getMainHandItem();
        return weapon.getItem() instanceof BowItem || weapon.getItem() instanceof CrossbowItem;
    }

    /** With a bow: keep a good distance and shoot whenever there's a clear line. */
    private void archer(LivingEntity target, double distance, CombatState self) {
        boolean sees = ninja.getSensing().hasLineOfSight(target);
        if (!sees || distance > ARCHER_MAX) {
            ninja.getNavigation().moveTo(target, 1.0);
        } else if (distance < ARCHER_MIN) {
            Vec3 away = ninja.position().subtract(target.position()).normalize().scale(4);
            ninja.getNavigation().moveTo(ninja.getX() + away.x, ninja.getY(), ninja.getZ() + away.z, 1.1);
        } else {
            ninja.getNavigation().stop();
        }
        ItemStack weapon = ninja.getMainHandItem();
        boolean crossbow = weapon.getItem() instanceof CrossbowItem;
        if (!sees || distance > ARCHER_MAX + 6 || self.isGuarding() || !CombatSystem.canAct(ninja) || !clearShot(target)) {
            if (drawTicks > 0) {
                drawTicks = 0;
                ninja.stopUsingItem();
            }
            return;
        }
        if (!crossbow && !ninja.isUsingItem()) {
            ninja.startUsingItem(InteractionHand.MAIN_HAND); // the bow visibly draws
        }
        if (++drawTicks >= (crossbow ? CROSSBOW_RELOAD_TICKS : BOW_DRAW_TICKS)) {
            aim(target, false);
            shoot(target, weapon, crossbow);
            drawTicks = 0;
            ninja.stopUsingItem();
        }
    }

    /**
     * Looses an arrow: from the off hand if they hold arrows there (tipped ones too; used up unless
     * the bow has Infinity), otherwise a plain one that can't be picked up. Power, Punch, Flame and
     * Piercing apply; the bow wears.
     */
    private void shoot(LivingEntity target, ItemStack weapon, boolean crossbow) {
        ItemStack offhand = ninja.getOffhandItem();
        boolean ownArrows = offhand.getItem() instanceof ArrowItem && !(ninja instanceof ShadowClone); // (a clone's are chakra copies)
        ItemStack ammo = ownArrows ? offhand : new ItemStack(Items.ARROW);
        float power = crossbow ? 1f : BowItem.getPowerForTime(drawTicks);
        AbstractArrow arrow = ProjectileUtil.getMobArrow(ninja, ammo, power);
        if (weapon.getItem() instanceof BowItem bow) {
            arrow = bow.customArrow(arrow);
        }
        if (crossbow) {
            arrow.setShotFromCrossbow(true);
            int piercing = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.PIERCING, weapon);
            if (piercing > 0) {
                arrow.setPierceLevel((byte) piercing);
            }
        }
        double dx = target.getX() - ninja.getX();
        double dy = target.getY(0.3333) - arrow.getY();
        double dz = target.getZ() - ninja.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        arrow.shoot(dx, dy + horizontal * 0.08, dz, ARROW_SPEED * (crossbow ? 1.3f : power), ARROW_SPREAD);
        if (ownArrows && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.INFINITY_ARROWS, weapon) == 0) {
            offhand.shrink(1);
            arrow.pickup = AbstractArrow.Pickup.ALLOWED; // a real arrow: it can be picked up again
        }
        ninja.playSound(crossbow ? SoundEvents.CROSSBOW_SHOOT : SoundEvents.ARROW_SHOOT, 1f, 1f / (ninja.getRandom().nextFloat() * 0.4f + 1.2f));
        ninja.level().addFreshEntity(arrow);
        weapon.hurtAndBreak(1, ninja, e -> e.broadcastBreakEvent(EquipmentSlot.MAINHAND));
    }

    // ---------------------------------------------------------------- reactions

    /** When the opponent winds up nearby, maybe guard or dodge — once per wind-up. */
    private void reactToOpponent(LivingEntity target, double distance) {
        CombatState opponent = CombatStates.getIfPresent(target);
        if (opponent == null || opponent.phase() != CombatPhase.WINDUP) {
            reactedToCurrentWindup = false;
            return;
        }
        if (reactedToCurrentWindup || distance > 4.5) {
            return;
        }
        reactedToCurrentWindup = true;
        CombatState self = CombatStates.get(ninja);
        if (self.phase() != CombatPhase.IDLE && self.phase() != CombatPhase.RECOVERY) {
            return;
        }
        if (com.noirm.combat.FightCore.npcPlansClash(ninja, target)) {
            combo.clear();
            return;
        }
        // Some styles are harder to read (the Drunken Fist's irregular timing).
        float read = com.noirm.combat.StyleSystem.identityOf(target).strike().read();
        float chance = Math.min(0.85f, BASE_REACTION_CHANCE * Perception.slowFactor(ninja, target) * read);
        // Pattern memory: a string or opener they've read, they see coming (and answer with a slip or a parry).
        float readBonus = com.noirm.combat.PatternMemory.readBonus(ninja, target);
        chance = Math.min(0.95f, chance + readBonus);
        if (ninja.getRandom().nextFloat() >= chance) {
            return;
        }
        boolean readIt = readBonus >= com.noirm.combat.PatternMemory.READ_REACT_BONUS * 0.99f;
        combo.clear();
        // Ninja evasions (the evasion system): the Substitution waits for the hit, the Rotation turns it away.
        int hitIn = Math.round(CombatSystem.phaseTicksLeft(target, opponent)) + (opponent.currentMove() == null ? 0 : opponent.currentMove().timing().active());
        com.noirm.combat.EvasionContext context = com.noirm.combat.Evasions.context(ninja, -1f, 0f, false).withIncoming(target, hitIn);
        if (ninja.getRandom().nextFloat() < SUBSTITUTION_CHANCE
                && CombatSystem.requestEvasion(ninja, EVADE_SUBSTITUTION, context.withFlags(false, true, false))) {
            return;
        }
        if (ninja.getRandom().nextFloat() < ROTATION_CHANCE
                && CombatSystem.requestEvasion(ninja, EVADE_ROTATION, context.withFlags(false, false, true))) {
            return;
        }
        boolean shield = !CombatSystem.heldShield(ninja).isEmpty();
        com.noirm.combat.StyleIdentity.Guard guard = com.noirm.combat.StyleSystem.identityOf(ninja).guard();
        float guardChance = shield ? SHIELD_GUARD_CHANCE : switch (guard.type()) {
            case "armoured" -> ARMOURED_GUARD_CHANCE;
            case "counter" -> COUNTER_GUARD_CHANCE;
            case "parry", "high" -> PARRY_GUARD_CHANCE;
            default -> GUARD_CHANCE;
        };
        if (readIt) {
            guardChance = ninja.getRandom().nextBoolean() ? 1f : 0f; // read: switch answers, a parry or a timed slip
        }
        boolean guards = guard.evasive() || ninja.getRandom().nextFloat() < guardChance;
        if (guards && !guard.evasive() && !shield && guard.counter() && WaterStreamStyle.isWaterStream(ninja)) {
            answerWindup(target, readIt);
            return;
        }
        if (guards) {
            raiseGuard(shield, guard);
        } else {
            // Evade when the hit is about to land (a slip, a circle step, a backflip, the roll: the evasion system picks).
            evadeLead = readIt ? EVADE_LEAD_MIN : EVADE_LEAD_MIN + ninja.getRandom().nextInt(EVADE_LEAD_SPREAD + 1);
            evadeFrom = target;
        }
    }

    /**
     * A string for a flow style: the whole {@code length} (its last press is the position's finisher) half the time,
     * else 2 or 3 presses; after a light opener the presses mix light, heavy (a break, often into another position)
     * and third.
     */
    private List<AttackInput> flowString(int length) {
        int n = ninja.getRandom().nextFloat() < FLOW_FULL_STRING ? Math.max(1, length) : 2 + ninja.getRandom().nextInt(2);
        List<AttackInput> out = new java.util.ArrayList<>();
        out.add(AttackInput.LIGHT);
        for (int i = 1; i < n; i++) {
            float roll = ninja.getRandom().nextFloat();
            out.add(roll < FLOW_HEAVY ? AttackInput.HEAVY : roll < FLOW_HEAVY + FLOW_THIRD ? AttackInput.THIRD : AttackInput.LIGHT);
        }
        return out;
    }

    /** How a Water Stream NPC answers a wind-up it has chosen to guard ({@link #planCounterGuard}). */
    public enum CounterPlan {
        /** Raise the guard now: the blow lands within half a window. */
        NOW,
        /** Raise it half a window before the blow lands ({@link #guardWhenItLands}). */
        LATER,
        /** The guard would come up tap locked (no window): sway out of the way instead. */
        SWAY,
        /** Keep the guard that is up: its window still meets the blow, or dropping it would be a flutter (it blocks). A
         *  guard up but tap locked sways instead ({@link #SWAY}): it could never parry. */
        HOLD
    }

    /**
     * Water Stream's counter guard against {@code target}'s wind-up. Its parry window is short, a guard pressed again
     * keeps the window it had, and a guard dropped without meeting a blow locks the next one (the tap lock), so the
     * guard is raised for the blow, not the wind-up: half a window before it lands. A guard already up is kept while
     * its window still meets the blow; past that it is dropped and raised again only if it met a blow (no flutter),
     * else kept as a plain block. It decides and readies the plan (a guard dropped to be raised again, the planned
     * guard's target); {@link #answerWindup} acts on it.
     */
    private CounterPlan planCounterGuard(LivingEntity target) {
        CombatState self = CombatStates.get(ninja);
        CombatState opponent = CombatStates.getIfPresent(target);
        if (opponent == null || opponent.phase() != CombatPhase.WINDUP) {
            return CounterPlan.HOLD;
        }
        int windupLeft = Math.round(CombatSystem.phaseTicksLeft(target, opponent)); // ticks, at the attacker's own speed
        int window = CombatSystem.parryWindow(ninja) + com.noirm.combat.FlowSystem.parryBonus(ninja, target);
        int lead = Math.max(1, window / 2);
        long now = ninja.level().getGameTime();
        if (self.isGuarding()) {
            if (WaterStreamStyle.tapLocked(ninja, self)) {
                return CounterPlan.SWAY; // a locked guard can't parry this: get out of the way (the sway clears the lock)
            }
            boolean meetsIt = now - self.guardStartTick() + windupLeft <= window;
            if (meetsIt || !self.guardMet()) {
                guardTicks = Math.max(guardTicks, windupLeft + 6); // held through the blow: a parry, or a plain block
                return CounterPlan.HOLD;
            }
            CombatSystem.setGuard(ninja, false); // it met a blow: down and up again is no flutter
            guardTicks = 0;
        }
        long raiseAt = now + Math.max(0, windupLeft - lead);
        if (WaterStreamStyle.wouldTapLock(ninja, self, raiseAt)) {
            return CounterPlan.SWAY;
        }
        if (windupLeft > lead) {
            guardFrom = target;
            guardLead = lead;
            return CounterPlan.LATER;
        }
        return CounterPlan.NOW;
    }

    /**
     * Acts on {@link #planCounterGuard}: raises the guard now, leaves it to {@link #guardWhenItLands} (later, or the
     * guard already up), or plans a timed sway ({@link #evadeWhenItLands}). Public for the game tests, which drive it
     * as the goal does (then {@link #tickGuardPlan} each tick).
     */
    public CounterPlan answerWindup(LivingEntity target, boolean readIt) {
        CounterPlan plan = planCounterGuard(target);
        switch (plan) {
            case NOW -> raiseGuard(false, com.noirm.combat.StyleSystem.identityOf(ninja).guard());
            case SWAY -> {
                evadeLead = readIt ? EVADE_LEAD_MIN : EVADE_LEAD_MIN + ninja.getRandom().nextInt(EVADE_LEAD_SPREAD + 1);
                evadeFrom = target;
            }
            case LATER, HOLD -> { }
        }
        return plan;
    }

    /**
     * Runs this tick's planned counter guard, then a planned sway ({@link #answerWindup}, and any style's timed
     * evasion): the goal's own tick runs exactly this, and so do the game tests.
     */
    public void tickGuardPlan() {
        guardWhenItLands();
        evadeWhenItLands();
    }

    private void raiseGuard(boolean shield, com.noirm.combat.StyleIdentity.Guard guard) {
        // (An evasive style's "guard" is a sway out of the way: setGuard does that.)
        ninja.stopUsingItem();
        drawTicks = 0;
        CombatSystem.setGuard(ninja, true);
        if (ninja.getRandom().nextFloat() < com.noirm.combat.FlowSystem.hooks(ninja).npcSneakGuardChance()) {
            ninja.setShiftKeyDown(true); // guard + sneak: Garou's Eat It, half the hit and the move thrown straight back
        }
        guardTicks = shield ? 25 : guard.counter() ? COUNTER_GUARD_TICKS : 15;
    }

    /** A planned counter guard goes up once the opponent's hit is {@link #guardLead} ticks away (or already out). */
    private void guardWhenItLands() {
        LivingEntity enemy = guardFrom;
        if (enemy == null) {
            return;
        }
        CombatState opponent = CombatStates.getIfPresent(enemy);
        if (opponent == null || !enemy.isAlive() || opponent.phase() != CombatPhase.WINDUP && opponent.phase() != CombatPhase.ACTIVE) {
            guardFrom = null; // the blow was called off: no guard, so nothing dropped for a flutter
            return;
        }
        // the lead is read again each tick: the window's bonus (Still Water, perception) is the one the blow will meet
        guardLead = Math.max(1, (CombatSystem.parryWindow(ninja) + com.noirm.combat.FlowSystem.parryBonus(ninja, enemy)) / 2);
        if (opponent.phase() == CombatPhase.WINDUP && CombatSystem.phaseTicksLeft(enemy, opponent) > guardLead) {
            return;
        }
        guardFrom = null;
        CombatState self = CombatStates.get(ninja);
        boolean free = self.phase() == CombatPhase.IDLE || self.phase() == CombatPhase.RECOVERY;
        if (!free || WaterStreamStyle.wouldTapLock(ninja, self, ninja.level().getGameTime())) {
            // a guard now would come up locked (the plan was made against an older raise time), or can't go up at all
            // (caught in a move): sway instead, on the usual sway's timing, a tick or two before the blow
            evadeLead = EVADE_LEAD_MIN;
            evadeFrom = enemy;
            return;
        }
        raiseGuard(false, com.noirm.combat.StyleSystem.identityOf(ninja).guard());
    }

    /** A planned evasion goes off once the opponent's hit is {@link #evadeLead} ticks away (or already out). */
    private void evadeWhenItLands() {
        LivingEntity enemy = evadeFrom;
        if (enemy == null) {
            return;
        }
        CombatState opponent = CombatStates.getIfPresent(enemy);
        if (opponent == null || !enemy.isAlive() || opponent.phase() != CombatPhase.WINDUP && opponent.phase() != CombatPhase.ACTIVE) {
            evadeFrom = null;
            return;
        }
        if (opponent.phase() == CombatPhase.WINDUP && CombatSystem.phaseTicksLeft(enemy, opponent) > evadeLead) {
            return;
        }
        evadeFrom = null;
        float roll = ninja.getRandom().nextFloat();
        float forward = roll < 0.45f ? 0f : -1f;
        float strafe = roll < 0.45f || roll >= 0.75f ? (ninja.getRandom().nextBoolean() ? 1f : -1f) * (forward == 0 ? 1f : 0.6f) : 0f;
        boolean backHeld = roll >= 0.45f && roll < 0.75f;
        com.noirm.combat.EvasionContext context = com.noirm.combat.Evasions.context(ninja, forward, strafe, backHeld);
        ResourceLocation id = com.noirm.combat.Evasions.npcChoose(ninja, context);
        if (id == null || !CombatSystem.requestEvasion(ninja, id, context)) {
            CombatSystem.requestDodge(ninja, forward, strafe);
        }
    }
}
