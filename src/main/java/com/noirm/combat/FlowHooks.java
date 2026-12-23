package com.noirm.combat;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * What makes one flow style more than its positions and decks: its resource, its mode, its tricks. {@link FlowSystem}
 * asks the hooks of the fighter's own style (registered in {@link FlowSystem#HOOKS}) and never names a style itself, so
 * Water Stream, the Void Fist, Silent Killing and the Strong Fist each add one class, not branches in the engine.
 * Every method has a do-nothing default: a style overrides what it needs. Garou's are {@link GarouStyle#HOOKS}.
 */
public interface FlowHooks {
    /** A style with no hooks (Untrained, and any flow style before its own arrive). */
    FlowHooks NONE = new FlowHooks() {};

    /** Damage dealt with {@code moveId}, as a multiplier. */
    default float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
        return 1f;
    }

    /** As above, knowing who the blow lands on ({@code target} may be null: the fight's partner stands in). */
    default float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId, LivingEntity target) {
        return damageMultiplier(attacker, state, moveId);
    }

    /** Posture damage dealt, as a multiplier. */
    default float postureMultiplier(CombatState state) {
        return 1f;
    }

    /** Damage taken, as a multiplier (Monster Mode takes less). */
    default float damageTaken(CombatState state) {
        return 1f;
    }

    /** A move that replaces {@code slot} of {@code position}'s deck (Garou's Mimic copies), or null. */
    default ResourceLocation deckOverride(LivingEntity entity, CombatState state, FlowStyle.Position position, String slot) {
        return null;
    }

    /** A stance animation that replaces {@code position}'s own (Mimic copies the opponent's), or null. */
    default ResourceLocation stanceOverride(LivingEntity entity, CombatState state, FlowStyle.Position position) {
        return null;
    }

    /** The trail colour of a strike with {@code moveId}, given the style's own {@code base}. */
    default int trailColour(LivingEntity entity, CombatState state, ResourceLocation moveId, int base) {
        return base;
    }

    /** Once a tick while a fight is on: the resource, the mode. */
    default void tick(LivingEntity entity, CombatState state, FlowFight fight, long now) {}

    /** This fighter landed {@code moveId} on {@code target} ({@code guarded}: on a guard). */
    default void onHitLanded(LivingEntity attacker, CombatState state, LivingEntity target, ResourceLocation moveId, boolean guarded) {}

    /**
     * The whole hit is done (damage, knockback, juggle, stagger): a last word on where {@code target} ends up, after the
     * engine's own push (the Rock Smashing Fist's last palm carries them away). {@code damage}: what the blow dealt.
     */
    default void afterHit(LivingEntity attacker, CombatState state, LivingEntity target, CombatState targetState,
                          ResourceLocation moveId, boolean guarded, float damage) {}

    /**
     * Whether another fighter may learn or throw back this fighter's {@code moveId} (Garou's Mimic and his Eat It
     * riposte). False for a move its style pays for with a resource no one else has (Water Stream's Flow floods).
     */
    default boolean copyable(ResourceLocation moveId) {
        return true;
    }

    /** A move that replaces the style's own counter (the answer after a dodge or parry), or null (Void Fist's Legs Only kick). */
    default ResourceLocation counterOverride(LivingEntity entity, CombatState state) {
        return null;
    }

    /**
     * Whether a player may put this style's {@code moveId} in a deck slot of their own (the deck picker,
     * {@link FlowSystem#deckable}). False for a move a lesson swaps in by itself (Void Fist's Legs Only kicks).
     */
    default boolean pickable(ResourceLocation moveId) {
        return true;
    }

    /** Whether this fighter's blow with {@code moveId}, landing now, breaks a guard (the ultimate's last palm). */
    default boolean breaksGuard(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
        return false;
    }

    /** This fighter was hit by {@code attacker}'s {@code moveId}. */
    default void onHitTaken(LivingEntity target, CombatState state, LivingEntity attacker, CombatState attackerState,
                            ResourceLocation moveId, CombatMove move, boolean guarded) {}

    /**
     * A clean hit from {@code attacker} (null in tests) is coming: whether this fighter guards it by reflex (Garou's
     * learned moves).
     */
    default boolean autoGuard(LivingEntity target, CombatState state, LivingEntity attacker, ResourceLocation moveId) {
        return false;
    }

    /** Whether this fighter takes the hit coming in on purpose (Garou's Eat It); {@link #ateIt} then pays for it. */
    default boolean canEatIt(LivingEntity target, CombatState state) {
        return false;
    }

    /** The share of the hit an Eat It lets through. */
    default float eatItShare() {
        return 1f;
    }

    /** How much harder an eaten blow hits this fighter's balance than a guarded one. */
    default float eatItPosture() {
        return 1f;
    }

    /** An Eat It happened: {@code damageTaken} is what got through. */
    default void ateIt(LivingEntity target, CombatState state, float damageTaken) {}

    /** As above; {@code broke}: the eaten blow broke his posture (he lost the gamble, so it pays nothing). */
    default void ateIt(LivingEntity target, CombatState state, float damageTaken, boolean broke) {
        ateIt(target, state, damageTaken);
    }

    // ---------------------------------------------------------------- the mode and the resource

    /** True while the style's mode is on (Garou's Monster Mode): the positions' {@code mode} loadouts apply. */
    default boolean modeOn(CombatState state) {
        return false;
    }

    /** The mode's stage for the HUD (Garou: 1 Monster Mode, 2 Awakened), 0 when off. */
    default int modeStage(CombatState state) {
        return 0;
    }

    /** The style's resource for the HUD bar, 0-100 (Garou's Hunger). */
    default float resource(CombatState state) {
        return 0f;
    }

    /**
     * True while the fight must not end yet even though nobody has hit anyone for {@code quiet} ticks (a mode still
     * running, or once-a-fight limits that a short pause mustn't reset).
     */
    default boolean keepFightAlive(CombatState state, long quiet, long now) {
        return false;
    }

    /** The fighter switched to another style (a weapon, the style menu) while this one's fight was on. */
    default void onStyleLeft(LivingEntity entity, CombatState state, FlowFight fight) {}

    /** How often an NPC of this style adds sneak to a guard (Garou's Eat It), 0-1. */
    default float npcSneakGuardChance() {
        return 0f;
    }

    // ---------------------------------------------------------------- the guard (Water Stream's Redirect)

    /** Extra parry-window ticks against {@code attacker} (Water Stream: a guard raised in Still Water, and a slower eye). */
    default int parryBonus(LivingEntity defender, Entity attacker) {
        return 0;
    }

    /** A parry this many ticks after the guard went up counts as perfect for {@link #onParried}, or -1 for none. */
    default int perfectWindow(LivingEntity defender, LivingEntity attacker) {
        return -1;
    }

    /**
     * This fighter parried {@code attacker}'s blow ({@code perfect}: a just-frame parry, or inside
     * {@link #perfectWindow}). Runs after the parry's own stagger and before a counter stance's riposte.
     */
    default void onParried(LivingEntity defender, CombatState state, LivingEntity attacker, CombatState attackerState, boolean perfect) {}

    /**
     * The blow {@code attacker} is throwing is about to be parried by a fighter of this style: whether it turns as a light
     * one (read as thrown, before the parry staggers them; kept as {@code CombatState.parriedLight}). Water Stream sends a
     * single light blow back as a light answer, bare or bladed.
     */
    default boolean turnsLight(LivingEntity attacker, CombatState attackerState) {
        return false;
    }

    /**
     * Whether {@code defender}'s guard may parry at all right now (false: inside the window it only guards). Water Stream
     * shuts it for a tapped guard ({@link WaterStreamStyle#tapLocked}).
     */
    default boolean parryAllowed(LivingEntity defender, CombatState state) {
        return true;
    }

    /** Whether anything could slide off this fighter right now (the Stone is laid): checked before any blow is weighed. */
    default boolean slipReady(LivingEntity target, CombatState state) {
        return false;
    }

    /**
     * A clean hit from {@code attacker} is coming: whether it slides off this fighter and misses (Water Stream's Stone in
     * the Stream turns the next jab aside). Not a parry: the style pays out whatever it gives, nobody is staggered.
     */
    default boolean slipsOff(LivingEntity target, CombatState state, LivingEntity attacker, CombatState attackerState) {
        return false;
    }

    /** This fighter parried a shot (a projectile its guard didn't turn back): nobody is in reach to answer. */
    default void onShotParried(LivingEntity defender, CombatState state, net.minecraft.world.entity.Entity shooter) {}

    /** A many-palm move throws palm {@code beat} (0 first), landing or not: for what every palm shows. */
    default void onPalm(LivingEntity attacker, CombatState state, ResourceLocation moveId, int beat) {}

    /** This fighter's own blow was just parried (after the parry's stagger): a style's cost, kept or lost. */
    default void onBlowParried(LivingEntity attacker, CombatState state, LivingEntity defender) {}

    /**
     * A guarded blow is landing on this fighter (a guard up, outside the parry window): what share of the guarded
     * damage and posture still reaches it (1 = all of it). Water Stream's Still Water turns some of it aside.
     */
    default float guardGlance(LivingEntity defender, CombatState state, LivingEntity attacker) {
        return 1f;
    }

    // ---------------------------------------------------------------- positions

    /**
     * Any move started by a fighter of this style ({@code flow}: the flow it plays with, null for a move with none, such
     * as the counter a parry answers with or a grab): a cost, a set-up, a string extender.
     */
    default void onMoveStart(LivingEntity entity, CombatState state, ResourceLocation id, MoveFlow flow) {}

    /** A finisher that replaces {@code position}'s own right now (Water Stream's ultimate at full Flow), or null. */
    default ResourceLocation finisherOverride(LivingEntity entity, CombatState state, FlowStyle.Position position) {
        return null;
    }

    /** Every tick for the style in hand, fight or not (Water Stream counts quiet seconds in Still Water). */
    default void everyTick(LivingEntity entity, CombatState state, long now) {}

    /**
     * The flow a move without one plays with when this fighter throws it (Garou's learned moves thrown from Mimic chain
     * like Mimic's own jabs), or null.
     */
    default MoveFlow borrowedFlow(LivingEntity entity, CombatState state, ResourceLocation moveId) {
        return null;
    }

    // ---- the shared vanish and the paired scenes (Silent Killing)

    /** Whether this fighter can afford a vanish now; with {@code pay} it is paid. Everyone's price is a dot. */
    default boolean payVanish(LivingEntity entity, CombatState state, boolean pay) {
        if (state.duel.pips <= 0) {
            return false;
        }
        state.duel.pips -= pay ? 1 : 0;
        return true;
    }

    /** This fighter just vanished behind {@code enemy}. {@code clean}: before the blow landed, not out of a stagger. */
    default void onVanish(LivingEntity entity, CombatState state, LivingEntity enemy, boolean clean) {}

    /** A heavy press that isn't a posture finisher: true if the style made something else of it (Quiet End). */
    default boolean heavyPress(LivingEntity entity, CombatState state) {
        return false;
    }

    /** Why this fighter can't throw the style's ultimate at all (a lang key: a lesson missing), or null. */
    default String ultimateLocked(LivingEntity entity) {
        return null;
    }

    /** The style's ultimate begins on {@code victim}. */
    default void onUltimate(LivingEntity entity, LivingEntity victim) {}

    /** The position a clean hit puts this fighter in, or null for the style's first (Garou stays in Remnant while hurt). */
    default String positionAfterHit(LivingEntity entity, CombatState state) {
        return null;
    }
}
