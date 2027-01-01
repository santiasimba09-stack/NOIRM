package com.noirm.combat;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

import java.util.HashSet;
import java.util.Set;

/**
 * One fighter's moment-to-moment combat state. Server-side only and not saved: it resets when
 * the entity unloads. Rules live in {@link CombatSystem}; this class just holds the data.
 */
public final class CombatState {
    public static final float DEFAULT_MAX_POSTURE = 100f;

    // Mode and current action
    boolean combatMode;
    CombatPhase phase = CombatPhase.IDLE;
    ResourceLocation moveId;
    /** Mirror strike: how hard the move thrown back lands (1: any other move). */
    float mirrorPower = 1f;
    CombatMove move;
    /** Ticks elapsed in the current phase (fractional while slowed). */
    float phaseTime;
    float phaseLength;
    /** The move that just finished, used to pick the next move of a combo route. */
    ResourceLocation comboFrom;
    int comboResetTicks;
    final Set<Integer> hitThisSwing = new HashSet<>();

    // Input buffer: a press that arrives while busy is remembered briefly
    AttackInput bufferedAttack;
    boolean bufferedDodge;
    float bufferedForward;
    float bufferedStrafe;
    boolean bufferedBackHeld;
    int bufferTicks;

    // Defence
    boolean wantsGuard;
    boolean guarding;
    long guardStartTick;
    /**
     * The guard's history, for styles that judge its rhythm (Water Stream's tap lock): when the last guard went down
     * (-1: never), whether the guard now up has met a blow (parried, blocked, or turned a shot), and whether the last
     * one did.
     */
    long guardDownTick = -1;
    boolean guardMet, lastGuardMet;
    boolean perfectDodgeUsed;
    float posture;
    float maxPosture = DEFAULT_MAX_POSTURE;
    int postureRegenDelay;
    /** Game time of the last posture break (masters count them in a spar). */
    long lastPostureBreak = Long.MIN_VALUE;
    /** Who last shook this fighter's balance with a blow (an entity id; -1: nobody in particular). */
    int shakenBy = -1;

    // Clinch (grappling): who this fighter holds, or who holds them
    net.minecraft.world.entity.LivingEntity clinchTarget;
    ResourceLocation clinchMove;
    int clinchTicks;
    net.minecraft.world.entity.LivingEntity clinchedBy;
    /** Hits taken in the air since last landing (juggles float less and hurt less each hit). */
    int juggleHits;

    // Time
    int hitstop;
    /** 1 = normal speed. Below 1 while caught in someone's focus moment. */
    float timeScale = 1f;
    int timeScaleTicks;

    // Perception focus and the just-frame parry
    /** Entity id of the defender whose perception is slowing this fighter's current attack (-1 = none). */
    int perceivedBy = -1;
    /** How much slower that attack plays for them (0.2 = 20% slower). */
    float perceivedSlowdown;
    /** After a just-frame parry: ticks left in which an attack you start becomes a counter. */
    int counterTicks;
    /** The attack in progress was started inside the counter window: its next hit is a counter. */
    boolean counterArmed;

    // Sub-stance (picked automatically, see CombatSystem.pickSubStance) and the stance it shows
    SubStance subStance = SubStance.NEUTRAL;
    ResourceLocation stanceAnimation;
    int stanceSwitch = 2;
    /** "Never happened", far enough back that game-time differences can't overflow. */
    static final long NEVER = Long.MIN_VALUE / 4;
    /** Game time this fighter last took / landed a hit (sub-stances). */
    long lastHitTaken = NEVER;
    long lastHitDealt = NEVER;
    /** Turned away by a blow (a perfect Redirect, River Turn): an NPC holds this facing, not its target, until then. */
    long turnedUntil = NEVER;
    float turnedYaw;
    /**
     * The parried blow as it was thrown, read before the parry staggers and drains its thrower (so a Redirect turns the
     * blow they threw, not what is left of them after the parry): its whole force and the
     * weapon's part of it ({@link CombatSystem#blowForce}, {@link CombatSystem#weaponForce}). -1 outside a parry.
     */
    float parriedBlow = -1f;
    float parriedEdge;
    /** Whether the parried blow was a light one as thrown (a jab, bare or bladed), kept with {@link #parriedBlow}. */
    boolean parriedLight;
    /** Hits of the current string so far (0 = an opener). */
    int comboDepth;
    /** Ticks in the air (the air stance waits for a real jump, not a step). */
    int airTicks;

    // Dodge into counter, dash strike
    /** After a perfect dodge: ticks left in which your next attack becomes a dodge counter. */
    int dodgeCounterTicks;
    /** Whose attack was dodged (the counter lands behind or beside them). */
    net.minecraft.world.entity.LivingEntity dodgeCounterFrom;
    /** The last dodge's sideways direction (-1..1, + = left): a side dodge counters from the side. */
    float dodgeStrafe;
    /** The attack in progress is a dodge counter / a dash strike. */
    boolean dodgeCountering;
    boolean dashStrike;

    // Fighting styles (the styles wave): what the style's identity changed for this fighter
    /** The guard button as last sent (raised or not), to see a fresh press (feints and sways happen on the press). */
    boolean guardHeld;

    /** The guard key is down (whatever the body is doing about it). */
    public boolean isGuardHeld() {
        return guardHeld;
    }
    /** The current dodge's invulnerable start and perfect-dodge ticks (the style's dodge sets them). */
    int dodgeIframes = CombatSystem.DODGE_IFRAMES;
    int dodgePerfect = CombatSystem.PERFECT_DODGE_TICKS;
    /** After a feint: ticks left in which the next attack comes out fast and slips through a guard. */
    int feintTicks;
    /** The attack in progress follows a feint (its hit pierces a guard, see {@link StyleIdentity.Feint}). */
    boolean feintArmed;
    /** A counter stance's parry just answered: the next attack is the style's counter, thrown at once. */
    boolean riposte;
    /** The combat-mode speed the style set on this fighter (1 = none), so it's only re-applied when it changes. */
    float styleSpeed = 1f;
    /** Feints thrown and sways made (tests and the masters' spars can count them). */
    int feints;
    int sways;

    // Evasions (the evasion wave): the evasion in progress and the follow-ups it opened
    /** The evasion in progress (or the last one), its id, and its own timing as performed. */
    Evasion evasion;
    ResourceLocation evasionId;
    /** Game time each evasion is ready again (their own cooldowns). */
    final java.util.Map<ResourceLocation, Long> evasionReadyAt = new java.util.HashMap<>();
    /** One air evasion per jump (reset on landing or by a wall kick). */
    boolean airEvasionUsed;
    /** The evasion's push direction (world, horizontal unit) and speed, for a curve or an orbit. */
    double evasionDirX, evasionDirZ, evasionSpeed;
    /** An orbit: who around, which way (+1 = left), and the angle step per tick (radians). */
    net.minecraft.world.entity.LivingEntity orbitAround;
    float orbitSign;
    double orbitStep;
    /** Follow-up windows, in game time (open..close inclusive); the chain's targets. */
    long dashFollowOpen = NEVER, dashFollowClose = NEVER;
    long fastFollowOpen = NEVER, fastFollowClose = NEVER;
    long jutsuFollowOpen = NEVER, jutsuFollowClose = NEVER;
    long chainFollowOpen = NEVER, chainFollowClose = NEVER;
    java.util.List<ResourceLocation> chainInto = java.util.List.of();
    /** The game time as of this fighter's last tick (for windows checked without the entity). */
    long clock;
    /** The move the attack in progress followed in a string (null for an opener): pattern memory's key. */
    ResourceLocation patternFrom;
    /** The attack in progress showed a red (unblockable) tell: guard and parry can't stop it. */
    boolean unblockable;
    /** Evasions made (tests and the masters' spars can count them). */
    int evasions;

    // Flow (the combat redesign's positions and strings, FlowSystem)
    /** The position the fighter stands in (null = the style's first), and the style it belongs to (a switch resets it). */
    String flowPosition;
    ResourceLocation flowStyle;
    /** Hits thrown in the current flow string: 0 = none yet, the opener is 1, the finisher the string's last. */
    int flowString;
    /**
     * Which palm of a many-palm move ({@link MoveFlow#palms}) the active frames are on: each new palm may hit the
     * same target again ({@code CombatSystem.sweep}). 0 for the first palm, and for every one-hit move.
     */
    int palmBeat;
    /**
     * Who this move has touched so far (entity ids): a many-palm move is one blow for everything outside the fight, so
     * wear, training, mastery and Garou's Hunger count a target's first contact only, whichever palm it was.
     */
    final Set<Integer> struckThisMove = new HashSet<>();
    /** Counts the moves this fighter has started: tells one throw of a move from the next throw of the same move. */
    int moveSerial;
    /**
     * Who this move slid off (a Water Stream Stone took its first touch: entity ids), and which throw that was
     * ({@link #moveSerial}): the rest of that flood pours past them too. Kept with the attacker, so a second attacker's
     * blow can't undo it.
     */
    private final Set<Integer> slidOff = new HashSet<>();
    private int slidSerial = -1;
    /**
     * Game time this player last pressed sneak, and whether sneak was down last tick. Garou's Eat It wants sneak pressed
     * after the guard went up, so sneak held for a third-slot move doesn't turn the next guard into an Eat It.
     */
    long sneakPressedAt = NEVER;
    boolean wasSneaking;
    /** The move an Eat It counter throws back (a copy of the one that hit), or null for the style's counter. */
    ResourceLocation riposteMove;
    /** The fight in progress (exchanges, Garou's Hunger and learning); made on first use, dropped when the fight ends. */
    FlowFight fight;
    /** The shared fight core's part: pips, chase, beat, heat, the finisher window. */
    final Duel duel = new Duel();
    /** What the flow HUD was last sent (a hash), so it only syncs on change. */
    int flowSyncHash;

    // Sync
    private boolean dirty = true;
    int lastSyncedPosture = -1;

    public boolean isCombatMode() {
        return combatMode;
    }

    public CombatPhase phase() {
        return phase;
    }

    public ResourceLocation moveId() {
        return moveId;
    }

    /** Ticks into the current phase. */
    public float phaseTime() {
        return phaseTime;
    }

    public float phaseLength() {
        return phaseLength;
    }

    /** The attack in progress (or just finished), or null. */
    public CombatMove currentMove() {
        return move;
    }

    /** Who this fighter has in a clinch, or null. */
    public net.minecraft.world.entity.LivingEntity clinchTarget() {
        return clinchTarget;
    }

    /** Who holds this fighter in a clinch, or null. */
    public net.minecraft.world.entity.LivingEntity clinchedBy() {
        return clinchedBy;
    }

    public boolean isGuarding() {
        return guarding;
    }

    /** Whether a blow has turned this fighter away and it is still held facing {@link #turnedYaw()} at {@code now}. */
    public boolean turnedAway(long now) {
        return now < turnedUntil;
    }

    /** The facing a turned fighter is held to while {@link #turnedAway} lasts. */
    public float turnedYaw() {
        return turnedYaw;
    }

    /** Game time the last guard was dropped, or -1 if none has been. */
    public long guardDownTick() {
        return guardDownTick;
    }

    /** The guard now up met something (a shot turned back outside the parry path). */
    void markGuardMet() {
        guardMet = true;
    }

    /** Whether the guard up now (or the last one, once down) has met a blow: parried, blocked or turned something. */
    public boolean guardMet() {
        return guardMet;
    }

    /** Whether the last guard (the one before this) met a blow before it was dropped. */
    public boolean lastGuardMet() {
        return lastGuardMet;
    }

    /** Game time the guard was last raised (the parry window counts from here). */
    public long guardStartTick() {
        return guardStartTick;
    }

    public float posture() {
        return posture;
    }

    public float maxPosture() {
        return maxPosture;
    }

    /** Takes {@code amount} off the posture meter (foods and pills that steady you; never below 0). */
    public void recoverPosture(float amount) {
        if (amount > 0f && posture > 0f) {
            posture = Math.max(0f, posture - amount);
        }
    }

    public float timeScale() {
        return timeScale;
    }

    /** Runs this fighter's moves at {@code scale} for {@code ticks} ticks (tests: a fast fighter). */
    public void setTimeScale(float scale, int ticks) {
        timeScale = scale;
        timeScaleTicks = ticks;
    }

    /** Entity id of the defender who sees this fighter's attack slowed (perception focus), or -1. */
    public int perceivedBy() {
        return perceivedBy;
    }

    /** Ticks left in this fighter's counter window (after a just-frame parry). */
    public int counterTicks() {
        return counterTicks;
    }

    /** True while the next hit of this fighter's attack is a counter (bonus damage, can't be guarded). */
    public boolean hasCounter() {
        return counterTicks > 0 || counterArmed;
    }

    /** The sub-stance the fighter is in (it changes the idle pose and which variant of a move comes out). */
    public SubStance subStance() {
        return subStance;
    }

    /** The stance animation the sub-stance shows (null = the client picks the style's own). */
    public ResourceLocation stanceAnimation() {
        return stanceAnimation;
    }

    /** Ticks the switch into the current sub-stance snaps over. */
    public int stanceSwitch() {
        return stanceSwitch;
    }

    /** Hits so far in the current string (0 = the opener). */
    public int comboDepth() {
        return comboDepth;
    }

    /** Ticks left in the window a perfect dodge opened (the next attack is a dodge counter). */
    public int dodgeCounterTicks() {
        return dodgeCounterTicks;
    }

    /** True while the attack in progress is a dodge counter. */
    public boolean isDodgeCounter() {
        return dodgeCountering;
    }

    /** True while the attack in progress is a dash strike (sprinting into an attack). */
    public boolean isDashStrike() {
        return dashStrike;
    }

    /** Ticks left after a feint in which the next attack is a fast, guard-piercing follow-up. */
    public int feintTicks() {
        return feintTicks;
    }

    /** True while the attack in progress follows a feint. */
    public boolean isFeintFollowUp() {
        return feintArmed;
    }

    /** How many feints / evasive sways this fighter has made. */
    public int feints() {
        return feints;
    }

    public int sways() {
        return sways;
    }

    /** The current dodge's invulnerable ticks (the style's dodge). */
    public int dodgeIframes() {
        return dodgeIframes;
    }

    /** The evasion in progress or the last one made (null before the first). */
    public ResourceLocation evasionId() {
        return evasionId;
    }

    public int evasionCount() {
        return evasions;
    }

    /** The current dodge's perfect window. */
    public int dodgePerfect() {
        return dodgePerfect;
    }

    /** The attack in progress showed an unblockable tell. */
    public boolean isUnblockable() {
        return unblockable;
    }

    /** Game time {@code id} is ready again (0 if it never was used). */
    public long evasionReadyAt(ResourceLocation id) {
        return evasionReadyAt.getOrDefault(id, 0L);
    }

    /** Puts the fighter in a flow style's position (commands, tests); null = the style's first. */
    public void setFlowPosition(String position) {
        flowPosition = position;
    }

    /** Ticks the fighter is held still by a blow landing (hitstop). */
    public int hitstop() {
        return hitstop;
    }

    /** Which palm of a many-palm move is landing now (0: the first, or a one-palm move). */
    public int palmBeat() {
        return palmBeat;
    }

    /** Sets it (tests). */
    public void setPalmBeat(int beat) {
        palmBeat = beat;
    }

    /** How many moves this fighter has started (each throw its own number, for telling throws apart). */
    public int moveSerial() {
        return moveSerial;
    }

    /** Whether this move hasn't touched {@code target} yet: the blow landing now is its first contact with them. */
    public boolean firstContact(Entity target) {
        return !struckThisMove.contains(target.getId());
    }

    /** This throw slid off {@code target}: its later palms slide off them too ({@link #slidOff(Entity)}). */
    public void markSlid(Entity target) {
        if (slidSerial != moveSerial) {
            slidOff.clear();
            slidSerial = moveSerial;
        }
        slidOff.add(target.getId());
    }

    /** Whether this throw already slid off {@code target}. */
    public boolean slidOff(Entity target) {
        return slidSerial == moveSerial && slidOff.contains(target.getId());
    }

    /** Whether the palm landing now is the move's last (always, for a one-palm move). */
    public boolean onLastPalm(MoveFlow flow) {
        return flow == null || flow.lastBeat(palmBeat);
    }

    /** Sets how far into a string the fighter is (commands, tests). */
    public void setFlowString(int hits) {
        flowString = hits;
    }

    /** The flow position the fighter stands in (null = the style's first). */
    public String flowPosition() {
        return flowPosition;
    }

    /** Hits so far in the current flow string. */
    public int flowString() {
        return flowString;
    }

    /** The shared fight core's state (vanish pips, beat, heat, the finisher window). */
    public Duel duel() {
        return duel;
    }

    /** The fight in progress, made if there is none. */
    /** Exchanges closed with {@code other} in the fight going on, or -1 if there is none with them. */
    public int exchangesWith(net.minecraft.world.entity.Entity other) {
        return fight == null || fight.partner != other.getId() ? -1 : fight.exchanges;
    }

    public FlowFight fight() {
        if (fight == null) {
            fight = new FlowFight();
        }
        return fight;
    }

    /** The fight in progress, or null outside one. */
    public FlowFight fightIfPresent() {
        return fight;
    }

    static boolean open(long now, long from, long to) {
        return now >= from && now <= to;
    }

    public void setMaxPosture(float value) {
        maxPosture = Math.max(1f, value);
    }

    void markDirty() {
        dirty = true;
    }

    /** True if the owner's HUD needs an update; clears the flag. Posture syncs per whole point. */
    boolean consumeDirty() {
        int roundedPosture = Math.round(posture);
        boolean wasDirty = dirty || roundedPosture != lastSyncedPosture;
        dirty = false;
        lastSyncedPosture = roundedPosture;
        return wasDirty;
    }
}
