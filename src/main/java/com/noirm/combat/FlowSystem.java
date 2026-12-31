package com.noirm.combat;

import com.noirm.network.FlowPackets;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.weapon.WeaponMoves;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * The combat redesign's shared core (docs/COMBAT_DESIGN.md "Flow styles"). A flow style ({@link FlowStyle}) has four
 * positions; each gives three deck slots (light, heavy, third = sneak + left click) and a standing finisher. Every
 * move says which position it starts from and ends in ({@link MoveFlow}), so a string walks the fighter from position
 * to position, and the {@code string_length}th hit of a string is the position's finisher. Being hit, or leaving
 * combat, puts you back in the first position.
 *
 * <p>Around that: blocked <b>breaks</b> let half the damage through ({@link #BREAK_GUARD_KEEP}); each style beats the
 * next in the circle (+{@link #CIRCLE_POSTURE} posture damage); <b>move mastery</b> grows with every hit a move lands
 * (B22: more damage and posture, a shorter recovery, a brighter trail); and <b>exchanges</b> (N5) count the bursts
 * of trading blows between two fighters, closing after {@link #EXCHANGE_GAP} quiet ticks or a finisher.
 *
 * <p>Old styles have no {@code flow} block and are untouched: {@link #resolve} returns null for them.
 */
public final class FlowSystem {
    /** The share of a blocked break's (and finisher's) damage that goes through the guard (jabs keep the style's own, 0.25). */
    public static final float BREAK_GUARD_KEEP = 0.5f;
    /** The starter style (W1). */
    public static final ResourceLocation UNTRAINED = com.noirm.Noirm.id("untrained");
    /** Extra posture damage against the style yours beats in the circle (T21: 5%). */
    public static final float CIRCLE_POSTURE = 0.05f;
    /** Quiet ticks (no hit between the two) that close an exchange. */
    public static final int EXCHANGE_GAP = 30;
    /** Ticks with no hit landed or taken that end the fight (Hunger, learning, exchanges are dropped). */
    public static final int FIGHT_END_TICKS = 200;
    /** How far a finisher's attacker slides back as the exchange closes (blocks per tick, horizontal). */
    public static final double FINISHER_SLIDE = 0.45;
    /** Hits a move needs to land to reach mastery level 1..5. */
    public static final int[] MASTERY_HITS = {8, 25, 60, 120, 250};
    /** Per mastery level: extra damage and posture. Recovery gets a tick shorter every two levels. */
    public static final float MASTERY_DAMAGE = 0.04f, MASTERY_POSTURE = 0.05f;

    private FlowSystem() {}

    // ---------------------------------------------------------------- lookup

    /** The flow block of the style {@code entity} fights with, or null (an old style, a weapon). */
    public static FlowStyle flowOf(LivingEntity entity) {
        CombatStyle style = CombatData.style(CombatSystem.styleFor(entity));
        return style == null ? null : style.flow().orElse(null);
    }

    /**
     * Each flow style's own rules ({@link FlowHooks}), by style id. A style missing here plays with positions and decks
     * alone. The next four styles each add one line.
     */
    public static final java.util.Map<ResourceLocation, FlowHooks> HOOKS = java.util.Map.of(GarouStyle.STYLE, GarouStyle.HOOKS,
            WaterStreamStyle.STYLE, WaterStreamStyle.HOOKS, VoidFistStyle.STYLE, VoidFistStyle.HOOKS, SilentKillingStyle.STYLE, SilentKillingStyle.HOOKS,
            GentleFistStyle.STYLE, GentleFistStyle.HOOKS);

    /** The hooks of the style {@code entity} fights with ({@link FlowHooks#NONE} for none). */
    public static FlowHooks hooks(LivingEntity entity) {
        return HOOKS.getOrDefault(CombatSystem.styleFor(entity), FlowHooks.NONE);
    }

    /** Damage {@code target} takes, as a multiplier (CombatSystem's hit). */
    public static float damageTaken(LivingEntity target, CombatState state) {
        return hooks(target).damageTaken(state);
    }

    /** Whether {@code target} guards a clean hit with {@code moveId} by reflex (CombatSystem's hit). */
    public static boolean autoGuard(LivingEntity target, CombatState state, LivingEntity attacker, ResourceLocation moveId) {
        return hooks(target).autoGuard(target, state, attacker, moveId);
    }

    /** How much more an eaten blow rocks {@code target}'s balance than a guarded one would (Garou's Eat It). */
    public static float eatItPosture(LivingEntity target) {
        return hooks(target).eatItPosture();
    }

    /** Whether {@code target} takes the hit on purpose (Eat It), and how much of it then gets through. */
    public static boolean canEatIt(LivingEntity target, CombatState state) {
        return hooks(target).canEatIt(target, state);
    }

    public static float eatItShare(LivingEntity target) {
        return hooks(target).eatItShare();
    }

    /** An Eat It happened ({@code damageTaken} got through): the style pays for it. */
    public static void ateIt(LivingEntity target, CombatState state, float damageTaken, boolean broke) {
        hooks(target).ateIt(target, state, damageTaken, broke);
    }

    /** Extra parry-window ticks {@code defender}'s style gives against {@code attacker} (CombatSystem.classify). */
    public static int parryBonus(LivingEntity defender, Entity attacker) {
        return attacker == null ? 0 : hooks(defender).parryBonus(defender, attacker);
    }

    /** A parry happened ({@code justFrame}: the perception just-frame one): the defender's style answers it. */
    static void parried(LivingEntity defender, CombatState state, LivingEntity attacker, CombatState attackerState, boolean justFrame) {
        FlowHooks hooks = hooks(defender);
        if (hooks == FlowHooks.NONE) {
            return;
        }
        int perfect = hooks.perfectWindow(defender, attacker);
        long since = defender.level().getGameTime() - state.guardStartTick;
        boolean isPerfect = justFrame || (perfect >= 0 && state.guarding && since <= perfect);
        hooks.onParried(defender, state, attacker, attackerState, isPerfect);
    }

    /** Whether {@code attacker}'s blow, landing now, breaks a guard by its style's word (CombatSystem's hit). */
    static boolean breaksGuard(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
        return moveId != null && hooks(attacker).breaksGuard(attacker, state, moveId);
    }

    /** Whether {@code attacker}'s {@code moveId} may be learned or thrown back by another fighter (Garou's Mimic, Eat It). */
    static boolean copyable(LivingEntity attacker, ResourceLocation moveId) {
        return moveId == null || hooks(attacker).copyable(moveId);
    }

    /** The last word on a finished hit, after the engine's knockback (CombatSystem's hit). */
    static void afterHit(LivingEntity attacker, CombatState state, LivingEntity target, CombatState targetState,
                         ResourceLocation moveId, boolean guarded, float damage) {
        hooks(attacker).afterHit(attacker, state, target, targetState, moveId, guarded, damage);
    }

    /** Whether {@code defender}'s guard may parry at all right now (its style's {@link FlowHooks#parryAllowed}). */
    static boolean parryAllowed(LivingEntity defender, CombatState state) {
        return hooks(defender).parryAllowed(defender, state);
    }

    /** Whether anything could slide off {@code target} right now (its style's {@link FlowHooks#slipReady}). */
    static boolean slipReady(LivingEntity target, CombatState state) {
        return hooks(target).slipReady(target, state);
    }

    /** Whether a clean hit on {@code target} slides off and misses (Water Stream's Stone in the Stream). */
    static boolean slipsOff(LivingEntity target, CombatState state, LivingEntity attacker, CombatState attackerState) {
        return hooks(target).slipsOff(target, state, attacker, attackerState);
    }

    /** {@code defender} parried a shot from {@code shooter} (no blow, no one in reach): its style's small share of it. */
    static void shotParried(LivingEntity defender, CombatState state, Entity shooter) {
        hooks(defender).onShotParried(defender, state, shooter);
    }

    /** A many-palm move throws its next palm ({@code state.palmBeat}), whether or not it reaches anyone. */
    static void palm(LivingEntity attacker, CombatState state) {
        hooks(attacker).onPalm(attacker, state, state.moveId, state.palmBeat);
    }

    /** {@code attacker}'s blow was parried by {@code defender} (CombatSystem's parry, after its stagger). */
    static void blowParried(LivingEntity attacker, CombatState attackerState, LivingEntity defender) {
        hooks(attacker).onBlowParried(attacker, attackerState, defender);
    }

    /** The share of a guarded blow that still reaches {@code defender}'s guard (1 = all of it). */
    static float guardGlance(LivingEntity defender, CombatState state, LivingEntity attacker) {
        return hooks(defender).guardGlance(defender, state, attacker);
    }

    /** The deck slot an input fills: light, heavy or third; null for the grab (which keeps the old routing). */
    public static String slotOf(AttackInput input) {
        return switch (input) {
            case LIGHT, FORWARD_LIGHT, BACK_LIGHT -> "light";
            case HEAVY, FORWARD_HEAVY, BACK_HEAVY, LAUNCHER -> "heavy";
            case THIRD -> "third";
            case GRAB -> null;
        };
    }

    /** The position {@code entity} stands in (the style's first if none, or if it switched style). */
    public static FlowStyle.Position position(LivingEntity entity, CombatState state, FlowStyle flow) {
        ResourceLocation style = CombatSystem.styleFor(entity);
        if (state == null || state.flowPosition == null || (state.flowStyle != null && !style.equals(state.flowStyle))) {
            return flow.positions().get(0);
        }
        return flow.position(state.flowPosition);
    }

    /** True while the fighter's mode is on (Garou's Monster Mode): the positions' {@code mode} loadouts apply. */
    public static boolean modeOn(LivingEntity entity, CombatState state) {
        return state != null && hooks(entity).modeOn(state);
    }

    /** True if {@code entity} fights with empty hands: no weapon moveset in the main hand, and not a weapon style. */
    public static boolean bareHanded(LivingEntity entity) {
        if (entity == null || WeaponMoves.styleFor(entity) != null) {
            return false;
        }
        CombatStyle style = CombatData.style(CombatSystem.styleFor(entity));
        return style == null || !style.isWeaponStyle();
    }

    /**
     * Whether {@code id} belongs to {@code entity}'s own style's flow: it starts from one of the style's positions and is
     * the style's own move or one its hooks lend (an Eat It riposte with another style's move doesn't count).
     */
    static boolean ownMove(LivingEntity entity, CombatState state, ResourceLocation id, MoveFlow flow, FlowStyle own) {
        boolean borrowed = id != null && state != null && !styleMove(entity, id) && hooks(entity).borrowedFlow(entity, state, id) != null;
        return (styleMove(entity, id) || borrowed) && own.positions().stream().anyMatch(p -> p.id().equals(flow.from()));
    }

    /** True if {@code id} is one of {@code entity}'s current style's own moves ({@code noirm:garou/...} for Garou). */
    static boolean styleMove(LivingEntity entity, ResourceLocation id) {
        ResourceLocation style = CombatSystem.styleFor(entity);
        return id != null && id.getNamespace().equals(style.getNamespace()) && id.getPath().startsWith(style.getPath() + "/");
    }

    /** The flow {@code move} plays with for {@code entity}: its own, or one its style lends it (Garou's Mimic), or null. */
    public static MoveFlow flowFor(LivingEntity entity, CombatState state, ResourceLocation id, CombatMove move) {
        if (move == null) {
            return null;
        }
        if (id != null && state != null && !styleMove(entity, id)) {
            // another style's move (Garou's copied ones, Untrained moves and fragments included): the style may lend
            // it a flow of its own, so it chains like the style's own moves
            MoveFlow lent = hooks(entity).borrowedFlow(entity, state, id);
            if (lent != null) {
                return lent;
            }
        }
        return move.flow().orElse(null);
    }

    /**
     * How heavy {@code move} is as {@code entity} throws it: the weight of the flow it plays with ({@link #flowFor}), so a
     * copied finisher on one of Mimic's buttons weighs a jab. Null for a move with no flow (the old styles).
     */
    public static MoveFlow.Weight weight(LivingEntity entity, CombatState state, ResourceLocation id, CombatMove move) {
        MoveFlow flow = flowFor(entity, state, id, move);
        return flow == null ? null : flow.weight();
    }

    /**
     * True if {@code from} (the move just thrown) continues into a string: it was a flow move (or a borrowed one), and
     * not a finisher (a finisher closes its string, so the next press opens a fresh one and may be a dash opener).
     */
    private static boolean midString(LivingEntity entity, CombatState state, ResourceLocation from) {
        MoveFlow flow = from == null ? null : flowFor(entity, state, from, CombatData.move(from));
        return flow != null && flow.weight() != MoveFlow.Weight.FINISHER;
    }

    // ---------------------------------------------------------------- routing

    /**
     * The move {@code input} throws for a flow style, or null to fall back to the old routing (old styles, the grab,
     * a slot with no move). {@code flowString} counts the hits already thrown in this string, so the
     * {@code string_length}th press is the position's finisher (5 for Garou: 4 hits, then the finisher); outside a string
     * the running inputs throw the style's dash opener (C16).
     */
    public static ResourceLocation resolve(LivingEntity entity, CombatState state, ResourceLocation from, AttackInput input) {
        FlowStyle flow = flowOf(entity);
        String slot = slotOf(input);
        if (flow == null || slot == null) {
            return null;
        }
        boolean mid = midString(entity, state, from);
        FlowStyle.Position position = position(entity, state, flow);
        boolean mode = modeOn(entity, state);
        FlowStyle.Loadout loadout = position.loadout(mode);
        ResourceLocation finisher = state == null ? null : hooks(entity).finisherOverride(entity, state, position);
        if (finisher == null) {
            finisher = loadout.finisher().orElse(null);
        }
        if (mid && state != null && state.flowString >= flow.stringLength() - 1 && finisher != null
                && CombatData.move(finisher) != null) {
            return finisher;
        }
        // in the mode the mode's own moves are thrown: no dash opener, no picked deck, no Mimic copy
        if (!mid && !mode && (input == AttackInput.FORWARD_LIGHT || input == AttackInput.FORWARD_HEAVY)) {
            CombatStyle style = CombatData.style(CombatSystem.styleFor(entity));
            ResourceLocation dash = style == null ? null : style.openers().get(input);
            if (dash != null && CombatData.move(dash) != null) {
                return dash;
            }
        }
        ResourceLocation id = mode ? null : hooks(entity).deckOverride(entity, state, position, slot);
        if (id == null && !mode) {
            id = playerDeck(entity, position.id(), slot);
        }
        if (id == null) {
            id = loadout.deck().get(slot);
            if (id == null && "third".equals(slot)) {
                id = loadout.deck().get("light");
            }
        }
        return id != null && CombatData.move(id) != null ? id : null;
    }

    /**
     * What {@code slot} of {@code position} throws for {@code entity} outside Monster Mode: the player's own pick, else
     * the style's deck (the third slot falls back to the light one). For {@code /noirm flow}.
     */
    public static ResourceLocation deckMove(LivingEntity entity, FlowStyle flow, FlowStyle.Position position, String slot) {
        ResourceLocation id = playerDeck(entity, position.id(), slot);
        if (id == null) {
            FlowStyle.Loadout loadout = position.loadout(false);
            id = loadout.deck().get(slot);
            if (id == null && "third".equals(slot)) {
                id = loadout.deck().get("light");
            }
        }
        return id != null && CombatData.move(id) != null ? id : null;
    }

    /**
     * Whether a player may put {@code id} in a deck slot of {@code styleId}: one of the style's own flow moves, not a
     * finisher (the string's last press is the position's), not a mode-only move (Monster Mode's come with the mode),
     * and not a dash opener or the counter (they come from running and parrying). The plain light and heavy openers are
     * ordinary deck moves (they are also the first position's defaults), so they may be picked.
     */
    public static boolean deckable(ResourceLocation styleId, ResourceLocation id) {
        CombatStyle style = CombatData.style(styleId);
        CombatMove move = id == null ? null : CombatData.move(id);
        if (style == null || style.flow().isEmpty() || move == null || move.flow().isEmpty()
                || !id.getNamespace().equals(styleId.getNamespace()) || !id.getPath().startsWith(styleId.getPath() + "/")
                || move.flow().get().weight() == MoveFlow.Weight.FINISHER
                || id.equals(style.openers().get(AttackInput.FORWARD_LIGHT)) || id.equals(style.openers().get(AttackInput.FORWARD_HEAVY))
                || style.counter().map(id::equals).orElse(false)
                || !HOOKS.getOrDefault(styleId, FlowHooks.NONE).pickable(id)) {
            return false;
        }
        boolean inMode = false, inBase = false;
        for (FlowStyle.Position p : style.flow().get().positions()) {
            inBase |= p.base().deck().containsValue(id);
            inMode |= p.mode().map(m -> m.deck().containsValue(id)).orElse(false);
        }
        return inBase || !inMode;
    }

    /** The move the player put in {@code slot} of this position, if it starts from this position. */
    static ResourceLocation playerDeck(LivingEntity entity, String position, String slot) {
        if (!(entity instanceof Player player)) {
            return null;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return null;
        }
        String picked = data.flow().deckMove(CombatSystem.styleFor(entity).toString(), position, slot);
        ResourceLocation id = picked.isEmpty() ? null : ResourceLocation.tryParse(picked);
        CombatMove move = id == null ? null : CombatData.move(id);
        return move != null && move.flow().map(f -> f.from().equals(position)).orElse(false)
                && deckable(CombatSystem.styleFor(entity), id) ? id : null;
    }

    /** An attack started ({@code CombatSystem.startAttack}): the string count and the position move on. */
    static void onStart(LivingEntity entity, CombatState state, ResourceLocation id, CombatMove move, ResourceLocation from) {
        FlowStyle own = flowOf(entity);
        MoveFlow flow = flowFor(entity, state, id, move);
        if (flow == null || own == null || !ownMove(entity, state, id, flow, own)) {
            if (own != null) {
                state.flowString = 0; // a grab, a counter or another style's move breaks the string
                hooks(entity).onMoveStart(entity, state, id, flow); // the style still sees it start (flow may be null)
            }
            return;
        }
        // flowString = hits thrown in this string: the opener is hit 1, the finisher the string's last (the HUD shows
        // it); a finisher isn't "mid string", so the press after it opens a fresh string at 1.
        state.flowString = midString(entity, state, from) ? state.flowString + 1 : 1;
        state.comboDepth = Math.max(0, state.flowString - 1);
        // A mode deck (Monster Mode) plays from any position, so its moves that don't travel ("to" unset) leave you
        // where you stood instead of snapping you to the position the move file names.
        boolean stays = flow.to().isEmpty() && modeOn(entity, state) && state.flowPosition != null;
        state.flowPosition = stays ? state.flowPosition : flow.end();
        state.flowStyle = CombatSystem.styleFor(entity);
        hooks(entity).onMoveStart(entity, state, id, flow);
        strikeFx(entity, state, id, move, own);
    }

    /**
     * The stance animation {@code entity}'s position shows, or null (an old style, or in the air where the style has
     * an air stance). Garou's Mimic position copies the opponent's own stance.
     */
    static ResourceLocation stance(LivingEntity entity, CombatState state, SubStance sub) {
        FlowStyle flow = flowOf(entity);
        if (flow == null) {
            return null;
        }
        CombatStyle style = CombatData.style(CombatSystem.styleFor(entity));
        if (sub == SubStance.AIR && style != null && style.stances().containsKey(SubStance.AIR)) {
            return null;
        }
        FlowStyle.Position position = position(entity, state, flow);
        ResourceLocation copied = hooks(entity).stanceOverride(entity, state, position);
        if (copied != null) {
            return copied;
        }
        return position.loadout(modeOn(entity, state)).stance();
    }

    /** The trail a flow strike leaves: the style's colour (dark red for Garou's mastered moves), brighter with mastery. */
    private static void strikeFx(LivingEntity entity, CombatState state, ResourceLocation moveId, CombatMove move, FlowStyle flow) {
        if (flow == null || "none".equals(flow.trail().kind()) || entity.level().isClientSide) {
            return;
        }
        int colour = hooks(entity).trailColour(entity, state, moveId, flow.trail().color());
        float intensity = 0.35f + 0.65f * Math.min(1f, mastery(entity, moveId) / 3f);
        if (modeOn(entity, state)) {
            intensity = 1f;
        }
        int ticks = Math.round(move.timing().windup() + move.timing().active()) + 3;
        NoirmNetwork.sendToTrackingAndSelf(entity, new FlowPackets.StrikeFx(entity.getId(), colour, flow.trail().kind(), intensity, ticks));
    }

    /** Out of combat: back to the first position, the string gone. */
    static void reset(CombatState state) {
        state.flowString = 0;
        state.flowPosition = null;
    }

    /** Hit: the string is gone and you're back in the first position, unless your style keeps you somewhere (Remnant). */
    static void resetAfterHit(LivingEntity entity, CombatState state) {
        state.flowString = 0;
        state.flowPosition = flowOf(entity) == null ? null : hooks(entity).positionAfterHit(entity, state);
    }

    // ---------------------------------------------------------------- numbers

    /** Mastery level 0-5 of {@code move} for {@code entity} (players only; NPCs fight at 0). */
    public static int mastery(LivingEntity entity, ResourceLocation move) {
        if (move == null || !(entity instanceof Player player)) {
            return 0;
        }
        FlowStyle flow = flowOf(entity);
        if (flow != null && flow.untrained()) {
            return 0; // the starter style has nothing to master
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        return data == null ? 0 : masteryLevel(data.flow().hits(move.toString()));
    }

    /**
     * A brand-new character starts in the Untrained style (W1): no style picked yet, not a Hyūga (they grow up with the
     * Gentle Fist), and the style exists. The Academy and everything else stay a press of H away.
     */
    public static void startUntrained(ShinobiData data) {
        if (data.getCombatStyle().isEmpty() && !data.identity().hasByakugan() && CombatData.style(UNTRAINED) != null) {
            data.setCombatStyle(UNTRAINED.toString());
        }
    }

    public static int masteryLevel(int hits) {
        int level = 0;
        for (int need : MASTERY_HITS) {
            if (hits >= need) {
                level++;
            }
        }
        return level;
    }

    /** True if {@code a}'s style beats {@code b}'s in the circle. */
    public static boolean beats(LivingEntity a, LivingEntity b) {
        FlowStyle flow = flowOf(a);
        return flow != null && !flow.beats().isEmpty() && flow.beats().equals(CombatSystem.styleFor(b).toString());
    }

    /**
     * The attacker's damage multiplier: spent (any style, any weapon), then for a flow move mastery and the style's own
     * (Garou: exchanges, the mode, practice).
     */
    public static float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId, CombatMove move) {
        return damageMultiplier(attacker, state, moveId, move, null);
    }

    /** As above, against {@code target} (null: the fight's partner). */
    public static float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId, CombatMove move,
                                         LivingEntity target) {
        float spent = (state.fight == null ? 1f : state.fight.spent(attacker.level().getGameTime())) * state.mirrorPower;
        if (move.flow().isEmpty() && hooks(attacker) == FlowHooks.NONE) {
            return spent;
        }
        float m = 1f + MASTERY_DAMAGE * mastery(attacker, moveId);
        return spent * m * hooks(attacker).damageMultiplier(attacker, state, moveId, target);
    }

    /** The attacker's posture multiplier: mastery, the circle, Monster Mode. */
    public static float postureMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId, CombatMove move, LivingEntity target) {
        float m = 1f;
        if (move.flow().isPresent()) {
            m *= 1f + MASTERY_POSTURE * mastery(attacker, moveId);
        }
        if (beats(attacker, target)) {
            m *= 1f + CIRCLE_POSTURE;
        }
        return m * hooks(attacker).postureMultiplier(state);
    }

    /** What a guard lets through of {@code move}: breaks and finishers at least {@link #BREAK_GUARD_KEEP}. */
    public static float guardKeep(CombatMove move, float kept) {
        return guardKeep(move.weight(), kept);
    }

    /** What a guard lets through of a blow of this weight (null: a move with no flow). */
    public static float guardKeep(MoveFlow.Weight weight, float kept) {
        return weight == MoveFlow.Weight.BREAK || weight == MoveFlow.Weight.FINISHER ? Math.max(kept, BREAK_GUARD_KEEP) : kept;
    }

    /** Ticks mastery cuts off {@code move}'s recovery (one per two levels; the wind-up never changes, to keep the look). */
    public static int recoveryCut(LivingEntity entity, ResourceLocation moveId, CombatMove move) {
        return Math.max(StyleSkill.recoveryCut(entity), move.flow().isEmpty() ? 0 : mastery(entity, moveId) / 2);
    }

    // ---------------------------------------------------------------- events

    /** A flow-aware hit landed ({@code guarded}: it hit a guard). Counts mastery and exchanges, feeds Garou. */
    static void onHitLanded(LivingEntity attacker, CombatState attackerState, LivingEntity target, CombatState targetState,
                            ResourceLocation moveId, CombatMove move, boolean guarded) {
        long now = attacker.level().getGameTime();
        if (attacker instanceof Player player && !guarded && attackerState.firstContact(target) && worthMastering(target)) {
            StyleSkill.practise(player, CombatSystem.styleFor(player), 1f);
        }
        FlowStyle own = flowOf(attacker);
        // flow mastery is for the style's own moves; a borrowed move (Garou's Mimic) trains by its own practice count
        boolean firstPalm = attackerState.firstContact(target); // a many-palm move counts once, on its first contact
        if (!guarded && firstPalm && styleMove(attacker, moveId) && move.flow().isPresent() && own != null
                && ownMove(attacker, attackerState, moveId, move.flow().get(), own) && worthMastering(target)
                && attacker instanceof Player player) {
            ShinobiCapability.get(player).ifPresent(d -> d.flow().addHit(moveId.toString()));
        }
        boolean opens = attackerState.fight == null || !attackerState.fight.exchangeOpen || attackerState.fight.partner != target.getId();
        exchangeHit(attacker, attackerState, target, now);
        exchangeHit(target, targetState, attacker, now);
        if (opens) {
            FightCore.exchangeOpened(attacker, attackerState, targetState, now);
        }
        MoveFlow played = flowFor(attacker, attackerState, moveId, move);
        if (!guarded && played != null && played.pull() > 0f) {
            pull(attacker, target, played.pull());
        }
        hooks(attacker).onHitLanded(attacker, attackerState, target, moveId, guarded);
        hooks(target).onHitTaken(target, targetState, attacker, attackerState, moveId, move, guarded);
        boolean lastPalm = attackerState.onLastPalm(played);
        if (weight(attacker, attackerState, moveId, move) == MoveFlow.Weight.FINISHER && !guarded && lastPalm) {
            closeExchange(attackerState);
            closeExchange(targetState);
            attackerState.duel.crowded = targetState.duel.crowded = 0; // a finisher draws them apart by itself
            Vec3 back = Vec3.directionFromRotation(0, attacker.getYHeadRot()).scale(-FINISHER_SLIDE);
            attacker.setDeltaMovement(back.x, Math.max(attacker.getDeltaMovement().y, 0.05), back.z);
            attacker.hurtMarked = true;
        }
    }

    /**
     * Drags {@code target} about {@code blocks} toward {@code attacker} (Silver Hook), stopping short of walking into
     * them: a horizontal shove the ground's friction spends over a few ticks.
     */
    static void pull(LivingEntity attacker, LivingEntity target, float blocks) {
        Vec3 to = attacker.position().subtract(target.position()).multiply(1, 0, 1);
        double room = Math.max(0, to.length() - 1.2);
        double dist = Math.min(blocks, room);
        if (dist <= 0.05) {
            return;
        }
        // ground friction keeps ~0.55 of the speed each tick, so a shove of v covers about v / 0.45 blocks
        Vec3 shove = to.normalize().scale(dist * 0.45);
        target.setDeltaMovement(shove.x, Math.max(target.getDeltaMovement().y, 0.08), shove.z);
        target.hurtMarked = true;
    }

    /** Mastery grows only on someone who fights back (players, ninjas, monsters), not on a cow or a training dummy. */
    static boolean worthMastering(LivingEntity target) {
        return target instanceof Player || target instanceof net.minecraft.world.entity.monster.Enemy
                || target instanceof CombatListener;
    }

    private static void exchangeHit(LivingEntity self, CombatState state, LivingEntity other, long now) {
        FlowFight fight = state.fight();
        if (fight.partner != other.getId()) {
            if (fight.partner >= 0) {
                fight.exchangesWith.put(fight.partner, fight.exchanges); // kept for when the focus comes back
            }
            fight.partner = other.getId();
            fight.exchanges = fight.exchangesWith.getOrDefault(other.getId(), 0);
            fight.exchangeOpen = false;
        }
        fight.exchangeOpen = true;
        fight.lastExchangeHit = now;
    }

    /** Both are in this fight now, though no blow landed (a clash, a paired scene). */
    static void touch(LivingEntity a, CombatState as, LivingEntity b, CombatState bs) {
        long now = a.level().getGameTime();
        as.fight().touched = bs.fight().touched = now;
        if (as.fight.partner < 0 || bs.fight.partner < 0) {
            exchangeHit(a, as, b, now);
            exchangeHit(b, bs, a, now);
        }
    }

    /** The exchange is over for this fighter (a clash, a separation, a paired scene). */
    static void endExchange(CombatState state) {
        closeExchange(state);
    }

    private static void closeExchange(CombatState state) {
        FlowFight fight = state.fight;
        if (fight != null && fight.exchangeOpen) {
            fight.exchangeOpen = false;
            fight.exchanges++;
            FightCore.exchangeClosed(state);
        }
    }

    /**
     * Any style with a part in this fight can keep it alive, not only the style in hand: drawing a sword mustn't end
     * Garou's fight early and hand back his once-a-fight limits.
     */
    private static boolean keepFightAlive(CombatState state, long quiet, long now) {
        for (FlowHooks h : HOOKS.values()) {
            if (h.keepFightAlive(state, quiet, now)) {
                return true;
            }
        }
        return false;
    }

    /** The opponent this fighter trades with now, or null. */
    public static LivingEntity partner(LivingEntity entity, CombatState state) {
        if (state == null || state.fight == null || state.fight.partner < 0) {
            return null;
        }
        Entity e = entity.level().getEntity(state.fight.partner);
        return e instanceof LivingEntity living && living.isAlive() ? living : null;
    }

    /** Every tick ({@code CombatSystem.tick}): exchanges close, fights end, the style's own tick runs, the HUD syncs. */
    static void tick(LivingEntity entity, CombatState state) {
        hooks(entity).everyTick(entity, state, entity.level().getGameTime());
        FlowFight fight = state.fight;
        if (fight != null) {
            long now = entity.level().getGameTime();
            if (fight.exchangeOpen && now - fight.lastExchangeHit > EXCHANGE_GAP) {
                closeExchange(state);
            }
            if (fight.touched == 0) {
                fight.touched = now;
            }
            ResourceLocation style = CombatSystem.styleFor(entity);
            if (fight.hooksStyle != null && !fight.hooksStyle.equals(style)) {
                // switched style mid-fight (a weapon, the style menu): the old style winds down by its own rules
                HOOKS.getOrDefault(fight.hooksStyle, FlowHooks.NONE).onStyleLeft(entity, state, fight);
            }
            fight.hooksStyle = style;
            FlowHooks hooks = hooks(entity);
            long quiet = now - Math.max(fight.touched, Math.max(state.lastHitDealt, state.lastHitTaken));
            if (quiet > FIGHT_END_TICKS && !keepFightAlive(state, quiet, now)) {
                state.fight = null; // the fight is over
            } else {
                hooks.tick(entity, state, fight, now);
            }
        }
        if (entity instanceof ServerPlayer player) {
            sync(player, state);
        }
    }

    /** Sends the HUD what changed: the style, the position, the live string, the resource bar and the mode stage. */
    private static void sync(ServerPlayer player, CombatState state) {
        FlowStyle flow = flowOf(player);
        String style = flow == null ? "" : CombatSystem.styleFor(player).toString();
        String position = flow == null ? "" : position(player, state, flow).id();
        int hits = flow == null ? 0 : liveHits(state);
        FlowHooks hooks = hooks(player);
        float resource = flow == null ? 0f : hooks.resource(state);
        int stage = flow == null ? 0 : hooks.modeStage(state);
        int hash = java.util.Objects.hash(style, position, hits, Math.round(resource), stage, state.combatMode);
        if (hash == state.flowSyncHash) {
            return;
        }
        state.flowSyncHash = hash;
        NoirmNetwork.sendToPlayer(player, new FlowPackets.Sync(style, position, hits, flow == null ? 0 : flow.stringLength(),
                resource, stage, flow == null ? 0 : flow.trail().color(), flow == null ? "" : flow.resource()));
    }

    /**
     * Hits thrown in the string that is still live (the next press would continue it), else 0: the HUD's pips. A
     * string stays live while the move plays and through its combo window after.
     */
    public static int liveHits(CombatState state) {
        boolean live = state.phase == CombatPhase.WINDUP || state.phase == CombatPhase.ACTIVE
                || state.phase == CombatPhase.RECOVERY || state.comboFrom != null;
        return live ? Math.max(0, state.flowString) : 0;
    }
}
