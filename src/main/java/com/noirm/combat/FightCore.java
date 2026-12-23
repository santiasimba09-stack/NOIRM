package com.noirm.combat;

import com.noirm.bounty.NinjaClass;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * The fight core every style shares (docs/WAVE_FIGHT_CORE.md): strikes that clash (N11), the vanish and its pips (N7),
 * the chase after a launch (N8), the chakra extension (N4), the initiative (D9-D11) and the forced separations (D1, K2).
 * Its state is each fighter's {@link Duel}. Called from {@link CombatSystem} and {@link FlowSystem}; server only.
 *
 * <p>Between ninjas only: players, and NPC ninjas by their class ({@link #rank}). Mobs and beasts never clash, vanish or
 * chase; training partners of class D fight as plainly as they always did.
 */
public final class FightCore {
    // ---- vanish (N7)
    public static final int MAX_PIPS = 3;
    /** Ticks per pip in a fight; all of them come back once a fight has been quiet for {@link #PIP_REST}. */
    public static final int PIP_TICKS = 160, PIP_REST = 100;
    /** A strike this close to landing can be vanished from. */
    public static final int VANISH_WINDOW = 3;
    /** Being hit: a vanish gets you out this long after the blow. */
    public static final int VANISH_HURT = 12;
    /** Ticks the one left behind has to vanish back; the most vanishes in one back-and-forth. */
    public static final int VANISH_ANSWER = 6, VANISH_MAX = 6;
    public static final int VANISH_SAFE = 4;
    public static final double VANISH_RANGE = 5.0, VANISH_GAP = 1.1;

    // ---- chase (N8)
    public static final int CHASE_WINDOW = 10, CHASE_COOLDOWN = 50;
    public static final float CHASE_STAMINA = 15f;
    public static final double CHASE_RANGE = 16, CHASE_GAP = 1.2;
    /** A target thrown this fast counts as launched. */
    public static final double LAUNCH_LIFT = 0.42, LAUNCH_PUSH = 0.75;

    // ---- chakra extension (N4)
    public static final int MAX_EXTENSIONS = 2;
    public static final float EXTENSION_CHAKRA = 0.15f, EXTENSION_FALLOFF = 0.15f;
    public static final int EXTENSION_WINDOW = 12;

    // ---- clash (N11)
    public static final int CLASH_WINDOW = 3, CLASH_FREEZE = 6, CLASH_STUN = 4, CLASH_COOLDOWN = 40;
    /** Push of a slide that covers about a block on plain ground. */
    public static final double SLIDE_PER_BLOCK = 0.45;
    public static final double CLASH_SLIDE = 2.0;
    public static final float CLASH_FIST_DAMAGE = 1f;
    /** After a heavy clash's struggle: how long the winner's free break stays open. */
    public static final int CLASH_COUNTER = 20;

    // ---- exchanges, separations and initiative
    public static final int EXCHANGE_HITS = 6;
    public static final int CROWDED_EXCHANGES = 3, PARRY_CHAIN = 3;
    public static final double SEPARATION = 3.0, APART = 4.5;
    public static final float INITIATIVE_WINDUP = 1f;

    // ---- hit-stop by weight (ticks)
    public static final int JAB_HITSTOP = 1, BREAK_HITSTOP = 3, FINISHER_HITSTOP = 5, MAX_HITSTOP = 9;

    // ---- defence
    public static final float DODGED_POSTURE = 15f;
    public static final float BREAK_BLOCK_STAMINA = 10f;

    private FightCore() {}

    static int hitstop(MoveFlow.Weight weight) {
        return switch (weight) {
            case JAB -> JAB_HITSTOP;
            case BREAK -> BREAK_HITSTOP;
            case FINISHER -> FINISHER_HITSTOP;
        };
    }

    // ---------------------------------------------------------------- who

    /**
     * How good a duellist {@code entity} is: players 3 or more (their class if higher), NPC ninjas their class (D 0 genin,
     * C 1 chūnin, B 2 and A 3 jōnin, S 4 bosses and Kage), everything else -1.
     */
    public static int rank(LivingEntity entity) {
        if (entity instanceof Player) {
            return Math.max(3, NinjaClass.of(entity).ordinal());
        }
        return entity instanceof SparringNinja ? NinjaClass.of(entity).ordinal() : -1;
    }

    private static boolean duellists(LivingEntity a, LivingEntity b) {
        return rank(a) >= 1 && rank(b) >= 1;
    }

    // ---------------------------------------------------------------- the dodge key

    /**
     * The dodge key, best answer first: a vanish (sneaking, a pip left, and a blow about to land or just landed), a chase
     * (right after a launch), a chakra extension (a blow of yours just landed; standing still or pushing forward), or the
     * dodge as ever.
     */
    public static boolean dodgeKey(LivingEntity entity, float forward, float strafe, boolean backHeld) {
        CombatState state = CombatStates.get(entity);
        if (!Scenes.inScene(entity) && !Struggle.isStruggling(entity) && !com.noirm.aburame.Drain.isDrained(entity)
                && state.clinchedBy == null) {
            if (entity.isShiftKeyDown() && tryVanish(entity, state)) {
                return true;
            }
            boolean ahead = forward >= 0f && strafe == 0f;
            if (tryChase(entity, state) || ahead && tryExtend(entity, state)) {
                return true;
            }
        }
        return CombatSystem.requestDodge(entity, forward, strafe, backHeld);
    }

    // ---------------------------------------------------------------- vanish

    /** Vanishes behind whoever is about to land a blow on {@code entity} (or just did). False if there is nothing to vanish from. */
    public static boolean tryVanish(LivingEntity entity, CombatState state) {
        Duel duel = state.duel;
        if (state.clinchTarget != null || !FlowSystem.hooks(entity).payVanish(entity, state, false)) {
            return false;
        }
        LivingEntity enemy = threat(entity, state);
        return enemy != null && vanish(entity, state, enemy);
    }

    /** Whose blow {@code entity} would vanish from now, or null. */
    static LivingEntity threat(LivingEntity entity, CombatState state) {
        Duel duel = state.duel;
        long now = entity.level().getGameTime();
        if (near(entity, duel.vanishedBy) && now - duel.vanishedByAt <= VANISH_ANSWER) {
            return CombatStates.get(duel.vanishedBy).duel.vanishChain < VANISH_MAX ? duel.vanishedBy : null;
        }
        if (state.phase == CombatPhase.STAGGER) {
            // caught: out of a string, but not out of a broken posture
            boolean free = now - state.lastHitTaken <= VANISH_HURT && now - state.lastPostureBreak > CombatSystem.POSTURE_BREAK_STUN;
            return free && near(entity, duel.lastAttacker) ? duel.lastAttacker : null;
        }
        for (LivingEntity other : entity.level().getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(VANISH_RANGE),
                e -> e != entity && e.isAlive() && !com.noirm.ally.Crew.sameSide(e, entity))) {
            CombatState theirs = CombatStates.getIfPresent(other);
            if (theirs != null && theirs.move != null && landsWithin(other, theirs, VANISH_WINDOW)
                    && entity.distanceTo(other) <= theirs.move.hit().range() + 1.5f && CombatSystem.isFacing(other, entity)) {
                return other;
            }
        }
        return null;
    }

    private static boolean near(LivingEntity entity, LivingEntity other) {
        return other != null && other.isAlive() && other.level() == entity.level() && entity.distanceTo(other) <= CHASE_RANGE;
    }

    /** {@code entity}'s blow is out, or lands in at most {@code ticks}. */
    static boolean landsWithin(LivingEntity entity, CombatState state, int ticks) {
        return state.phase == CombatPhase.ACTIVE
                || state.phase == CombatPhase.WINDUP && CombatSystem.phaseTicksLeft(entity, state) <= ticks;
    }

    /** The vanish itself: gone, and behind {@code enemy} (beside them with a wall at their back). False with no room at all. */
    static boolean vanish(LivingEntity entity, CombatState state, LivingEntity enemy) {
        Vec3 from = entity.position();
        Vec3 spot = roomBehind(entity, enemy);
        if (spot == null) {
            return false;
        }
        long now = entity.level().getGameTime();
        Duel duel = state.duel;
        CombatState theirs = CombatStates.get(enemy);
        boolean answer = duel.vanishedBy == enemy && now - duel.vanishedByAt <= VANISH_ANSWER;
        FlowHooks hooks = FlowSystem.hooks(entity);
        boolean clean = state.phase != CombatPhase.STAGGER;
        hooks.payVanish(entity, state, true);
        CombatSystem.breakFree(entity, state);
        place(entity, spot, enemy.position());
        entity.fallDistance = 0;
        duel.safeUntil = now + VANISH_SAFE;
        duel.vanishChain = answer ? theirs.duel.vanishChain + 1 : 1;
        duel.vanishedOn = enemy;
        duel.vanishedAt = now;
        duel.vanishedBy = null;
        theirs.duel.vanishedBy = entity;
        theirs.duel.vanishedByAt = now;
        theirs.duel.vanishedOn = null; // answered: theirs won nothing
        duel.initiative = true;
        theirs.duel.initiative = false;
        StyleHeat.add(entity, duel, StyleHeat.VANISH);
        CombatSystem.turnAway(enemy, 0f, VANISH_ANSWER); // an NPC needs a moment to see where you went
        Director.vanish(entity, from, spot);
        hooks.onVanish(entity, state, enemy, clean);
        return true;
    }

    /** Out of sight and straight to {@code spot}, facing {@code enemy} (an ambush out of the mist). False with no room there. */
    static boolean step(LivingEntity entity, Vec3 spot, LivingEntity enemy) {
        if (!room(entity, spot)) {
            return false;
        }
        Vec3 from = entity.position();
        place(entity, spot, enemy.position());
        entity.fallDistance = 0;
        Director.step(entity, from, spot);
        return true;
    }

    /** Nobody answered the last vanish: whoever came out behind in a real back-and-forth gets a free break. */
    private static void settleVanish(LivingEntity entity, CombatState state, long now) {
        Duel duel = state.duel;
        if (duel.vanishedOn == null || now - duel.vanishedAt <= VANISH_ANSWER) {
            return;
        }
        if (duel.vanishChain >= 2) {
            state.counterTicks = CLASH_COUNTER;
            StyleHeat.add(entity, duel, StyleHeat.VANISH);
            Director.prompt(entity, "message.noirm.duel.free_break");
        }
        duel.vanishedOn = null;
        duel.vanishChain = 0;
    }

    /** A free spot right behind {@code enemy}, or at a side of them; null if there is none. */
    static Vec3 roomBehind(LivingEntity entity, LivingEntity enemy) {
        Vec3 facing = Vec3.directionFromRotation(0, enemy.getYRot());
        Vec3 side = new Vec3(-facing.z, 0, facing.x);
        double reach = VANISH_GAP + enemy.getBbWidth() / 2 + entity.getBbWidth() / 2;
        for (Vec3 way : new Vec3[]{facing.scale(-1), side, side.scale(-1)}) {
            Vec3 spot = enemy.position().add(way.scale(reach));
            if (room(entity, spot) && (!enemy.onGround() || ground(entity, spot))) {
                return spot;
            }
        }
        return null;
    }

    private static boolean room(LivingEntity entity, Vec3 spot) {
        return entity.level().noCollision(entity, entity.getBoundingBox().move(spot.subtract(entity.position())));
    }

    /** Something to stand on (or water) within three blocks under {@code spot}: nobody vanishes off a cliff. */
    private static boolean ground(LivingEntity entity, Vec3 spot) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(spot).mutable();
        for (int i = 0; i < 4; i++, pos.move(0, -1, 0)) {
            if (!entity.level().getBlockState(pos).getCollisionShape(entity.level(), pos).isEmpty()
                    || !entity.level().getFluidState(pos).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Puts {@code entity} at {@code spot} at rest, facing {@code at}. */
    private static void place(LivingEntity entity, Vec3 spot, Vec3 at) {
        float yaw = yawTo(spot, at, entity.getYRot());
        if (entity instanceof ServerPlayer player) {
            player.connection.teleport(spot.x, spot.y, spot.z, yaw, player.getXRot());
        } else {
            entity.moveTo(spot.x, spot.y, spot.z, yaw, entity.getXRot());
        }
        entity.setYRot(yaw);
        entity.setYHeadRot(yaw);
        entity.setYBodyRot(yaw);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.hurtMarked = true;
    }

    /** Brings {@code victim} to {@code distance} in front of {@code attacker} (or leaves them where they are); {@code faceOff}: face to face. */
    static void moveBeside(LivingEntity attacker, LivingEntity victim, float distance, boolean faceOff) {
        Vec3 line = victim.position().subtract(attacker.position()).multiply(1, 0, 1);
        line = line.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, attacker.getYRot()) : line.normalize();
        // the attacker steps in; the one who can't move stays put
        Vec3 spot = victim.position().subtract(line.scale(distance));
        place(attacker, room(attacker, spot) && ground(attacker, spot) ? spot : attacker.position(), victim.position());
        if (faceOff && !(victim instanceof Player)) {
            CombatSystem.holdTurn(victim, yawTo(victim.position(), attacker.position(), victim.getYRot()));
        }
    }

    /** Moves {@code attacker} behind {@code victim}, or back in front of them. False with no room. */
    static boolean moveAround(LivingEntity attacker, LivingEntity victim, boolean behind, float distance) {
        Vec3 facing = Vec3.directionFromRotation(0, victim.getYRot());
        Vec3 spot = victim.position().add(facing.scale(behind ? -distance : distance));
        if (!room(attacker, spot)) {
            return false;
        }
        place(attacker, spot, victim.position());
        return true;
    }

    static float yawTo(Vec3 from, Vec3 to, float otherwise) {
        double dx = to.x - from.x, dz = to.z - from.z;
        return dx * dx + dz * dz < 1e-6 ? otherwise : (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
    }

    // ---------------------------------------------------------------- chase

    /** {@code attacker} sent {@code target} flying: the chase window opens. */
    static void launched(LivingEntity attacker, LivingEntity target) {
        if (rank(attacker) < 0 || target.getBbHeight() > Scenes.MAX_HEIGHT) {
            return;
        }
        Duel duel = CombatStates.get(attacker).duel;
        duel.launched = target;
        duel.launchedAt = attacker.level().getGameTime();
    }

    public static boolean tryChase(LivingEntity entity, CombatState state) {
        Duel duel = state.duel;
        LivingEntity target = duel.launched;
        long now = entity.level().getGameTime();
        if (!near(entity, target) || now - duel.launchedAt > CHASE_WINDOW || now < duel.chaseReadyAt || state.phase == CombatPhase.STAGGER) {
            return false;
        }
        Vec3 from = entity.position();
        // where they will be in two ticks, met from this side
        Vec3 ahead = target.position().add(target.getDeltaMovement().multiply(2, 1, 2));
        Vec3 back = from.subtract(ahead).multiply(1, 0, 1);
        back = back.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, entity.getYRot()).scale(-1) : back.normalize();
        double gap = CHASE_GAP + target.getBbWidth() / 2 + entity.getBbWidth() / 2;
        Vec3 spot = ahead.add(back.scale(gap));
        for (int i = 0; i < 3 && !room(entity, spot); i++) {
            spot = i == 0 ? target.position().add(back.scale(gap)) : spot.add(0, 0.6, 0);
        }
        if (!room(entity, spot) || !stamina(entity, CHASE_STAMINA)) {
            return false;
        }
        duel.launched = null;
        duel.chaseReadyAt = now + CHASE_COOLDOWN;
        CombatSystem.breakFree(entity, state);
        state.fastFollowOpen = now;
        state.fastFollowClose = now + CHASE_WINDOW;
        place(entity, spot, target.position());
        entity.fallDistance = 0;
        if (!target.onGround()) {
            entity.setDeltaMovement(target.getDeltaMovement().scale(0.9)); // fly with them for a moment
        }
        CombatState theirs = CombatStates.get(target);
        if (theirs.phase == CombatPhase.STAGGER && theirs.phaseLength - theirs.phaseTime < CHASE_WINDOW) {
            theirs.phaseLength = theirs.phaseTime + CHASE_WINDOW;
        }
        StyleHeat.add(entity, duel, StyleHeat.CHASE);
        Director.chase(entity, from, spot);
        return true;
    }

    private static boolean stamina(LivingEntity entity, float amount) {
        if (!(entity instanceof Player player) || player.getAbilities().instabuild) {
            return true;
        }
        boolean paid = ShinobiCapability.get(player).map(d -> d.tryConsumeStamina(amount)).orElse(true);
        if (!paid) {
            CombatEffects.outOfStamina(entity);
        }
        return paid;
    }

    // ---------------------------------------------------------------- chakra extension

    /** Cancels a landed blow's recovery with a burst of chakra: the string goes on, two hits longer at most. */
    public static boolean tryExtend(LivingEntity entity, CombatState state) {
        Duel duel = state.duel;
        long now = entity.level().getGameTime();
        boolean landed = state.move != null && !state.hitThisSwing.isEmpty() && now - state.lastHitDealt <= EXTENSION_WINDOW;
        if (!landed || state.phase != CombatPhase.ACTIVE && state.phase != CombatPhase.RECOVERY || duel.extensions >= MAX_EXTENSIONS
                || state.clinchTarget != null) {
            return false;
        }
        if (entity instanceof Player player && !player.getAbilities().instabuild) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            if (data == null || !data.tryConsumeChakra(data.getMaxChakra() * EXTENSION_CHAKRA)) {
                return false; // no chakra for it: the key dodges as ever
            }
        } else if (entity instanceof SparringNinja ninja && !ninja.tryUseChakra(ninja.maxChakra() * EXTENSION_CHAKRA)) {
            return false;
        }
        int string = state.flowString;
        CombatSystem.breakFree(entity, state);
        state.comboFrom = state.moveId;
        state.comboResetTicks = CombatSystem.COMBO_RESET_TICKS;
        state.flowString = Math.max(1, string - 1); // the hit it bought doesn't count toward the finisher
        duel.extensions++;
        Vec3 facing = Vec3.directionFromRotation(0, entity.getYRot());
        entity.setDeltaMovement(facing.x * 0.35, entity.getDeltaMovement().y, facing.z * 0.35);
        entity.hurtMarked = true;
        StyleHeat.add(entity, duel, StyleHeat.EXTENSION);
        Director.extension(entity);
        return true;
    }

    /** What the core does to a blow's damage: each extension in the string takes 15% off. */
    static float damage(CombatState attacker) {
        return 1f - EXTENSION_FALLOFF * attacker.duel.extensions;
    }

    static float posture(CombatState attacker) {
        return attacker.duel.onBeat ? FightBeat.ON_BEAT_POSTURE : 1f;
    }

    // ---------------------------------------------------------------- clash

    /**
     * Do two strikes meet here (N11)? {@code a}'s blow is landing on {@code b}, whose own is due within
     * {@link #CLASH_WINDOW} ticks either way, both facing. Both are frozen, then thrown back, and the exchange is over.
     */
    static boolean clash(LivingEntity a, CombatState as, LivingEntity b, CombatState bs) {
        long now = a.level().getGameTime();
        if (as.move == null || bs.move == null || as.palmBeat > 0 || as.hasCounter() || bs.hasCounter() || as.unblockable || bs.unblockable
                || as.move.hit().damage() <= 0 || bs.move.hit().damage() <= 0
                || as.move.hit().clinch() != CombatMove.Hit.Clinch.NONE || bs.move.hit().clinch() != CombatMove.Hit.Clinch.NONE
                || now < as.duel.clashReadyAt || now < bs.duel.clashReadyAt || !duellists(a, b)) {
            return false;
        }
        boolean meets = bs.phase == CombatPhase.ACTIVE && bs.phaseTime <= CLASH_WINDOW && !bs.hitThisSwing.contains(a.getId())
                || bs.phase == CombatPhase.WINDUP && CombatSystem.phaseTicksLeft(b, bs) <= CLASH_WINDOW;
        if (!meets || !CombatSystem.isFacing(b, a) || !CombatSystem.isFacing(a, b)
                || a.distanceTo(b) > bs.move.hit().range() + 0.75f) {
            return false;
        }
        clashNow(a, as, b, bs);
        return true;
    }

    static void clashNow(LivingEntity a, CombatState as, LivingEntity b, CombatState bs) {
        long now = a.level().getGameTime();
        FlowSystem.touch(a, as, b, bs);
        boolean fistA = FlowSystem.bareHanded(a), fistB = FlowSystem.bareHanded(b);
        for (CombatState s : new CombatState[]{as, bs}) {
            s.duel.clashReadyAt = now + CLASH_COOLDOWN;
        }
        CombatSystem.stun(a, CLASH_STUN);
        CombatSystem.stun(b, CLASH_STUN);
        CombatSystem.holdHitstop(a, as, b, bs, CLASH_FREEZE);
        if (fistA != fistB) {
            LivingEntity fist = fistA ? a : b, blade = fistA ? b : a;
            CombatSystem.unblockable(() -> fist.hurt(CombatSystem.damageSource(blade), CLASH_FIST_DAMAGE)); // knuckles on steel
        }
        apart(a, as, b, bs, CLASH_SLIDE, now + CLASH_FREEZE);
        StyleHeat.add(a, as.duel, StyleHeat.CLASH);
        StyleHeat.add(b, bs.duel, StyleHeat.CLASH);
        FlowSystem.endExchange(as);
        FlowSystem.endExchange(bs);
        as.duel.crowded = bs.duel.crowded = 0;
        Director.clash(a, b, !fistA || !fistB);
    }

    /** A heavy clash's struggle is over: the winner's next blow is a free break. */
    static void struggleWon(LivingEntity winner) {
        CombatStates.get(winner).counterTicks = CLASH_COUNTER;
        Director.prompt(winner, "message.noirm.duel.free_break");
    }

    // ---------------------------------------------------------------- separations

    /** Pushes both {@code blocks} apart in all, facing each other (further on ice and water, where they slide). */
    public static void separate(LivingEntity a, LivingEntity b, double blocks) {
        CombatState as = CombatStates.get(a), bs = CombatStates.get(b);
        apart(a, as, b, bs, blocks / 2, a.level().getGameTime());
        as.duel.crowded = bs.duel.crowded = 0;
        FlowSystem.endExchange(as);
        FlowSystem.endExchange(bs);
    }

    /** Each slides {@code blocks} back once {@code at} comes. */
    private static void apart(LivingEntity a, CombatState as, LivingEntity b, CombatState bs, double blocks, long at) {
        Vec3 line = b.position().subtract(a.position()).multiply(1, 0, 1);
        line = line.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, a.getYRot()) : line.normalize();
        Vec3 side = new Vec3(-line.z, 0, line.x);
        slide(a, as, line.scale(-1), side, blocks, at);
        slide(b, bs, line, side, blocks, at);
        for (LivingEntity[] pair : new LivingEntity[][]{{a, b}, {b, a}}) {
            if (!(pair[0] instanceof Player)) {
                CombatSystem.holdTurn(pair[0], yawTo(pair[0].position(), pair[1].position(), pair[0].getYRot()));
            }
        }
    }

    private static void slide(LivingEntity entity, CombatState state, Vec3 away, Vec3 side, double blocks, long at) {
        // in the air there is no ground to stop on: a shorter push, and off to one side
        Vec3 push = entity.onGround() ? away.scale(blocks * SLIDE_PER_BLOCK)
                : away.add(side.scale(0.6)).normalize().scale(blocks * 0.16);
        state.duel.slide = push;
        state.duel.slideAt = at;
        if (at <= entity.level().getGameTime()) {
            startSlide(entity, state);
        }
    }

    private static void startSlide(LivingEntity entity, CombatState state) {
        Vec3 push = state.duel.slide;
        state.duel.slideAt = CombatState.NEVER;
        entity.setDeltaMovement(push.x, entity.onGround() ? 0 : Math.max(0, entity.getDeltaMovement().y), push.z);
        entity.hurtMarked = true;
        Director.slide(entity);
    }

    /** {@code target} blocked {@code attacker}: two who have been toe to toe for three exchanges are pushed apart. */
    static void blocked(LivingEntity attacker, CombatState attackerState, LivingEntity target, CombatState targetState, MoveFlow.Weight weight) {
        targetState.duel.blockedInRow++;
        if (weight == MoveFlow.Weight.BREAK && target instanceof Player player && !player.getAbilities().instabuild) {
            ShinobiCapability.get(player).ifPresent(d -> d.tryConsumeStamina(Math.min(d.getStamina(), BREAK_BLOCK_STAMINA)));
        }
        if (attackerState.duel.crowded >= CROWDED_EXCHANGES && duellists(attacker, target)) {
            separate(attacker, target, SEPARATION);
        }
    }

    // ---------------------------------------------------------------- hits and exchanges

    /** An exchange opened with {@code opener}'s hit on {@code other}. */
    static void exchangeOpened(LivingEntity opener, CombatState openerState, CombatState otherState, long now) {
        openerState.duel.exchangeHits = otherState.duel.exchangeHits = 0;
        FightBeat.open(opener, openerState.duel, otherState.duel, now);
    }

    /** {@code state}'s exchange is over: whoever landed the last clean hit has the initiative in the next one. */
    static void exchangeClosed(CombatState state) {
        Duel duel = state.duel;
        duel.crowded++;
        duel.initiative = duel.landedLast;
        duel.landedLast = false;
        duel.exchangeHits = 0;
        duel.parryChain = 0;
        duel.extensions = 0;
        FightBeat.close(duel);
    }

    /** A blow landed (once per throw, on its first contact). */
    static void hitLanded(LivingEntity attacker, CombatState attackerState, LivingEntity target, CombatState targetState,
                          net.minecraft.resources.ResourceLocation moveId, MoveFlow.Weight weight, boolean guarded) {
        Duel mine = attackerState.duel, theirs = targetState.duel;
        theirs.lastAttacker = attacker;
        if (guarded) {
            blocked(attacker, attackerState, target, targetState, weight);
            return;
        }
        mine.landedLast = true;
        theirs.landedLast = false;
        mine.hitsInRow = 0;
        theirs.hitsInRow++;
        theirs.blockedInRow = 0;
        StyleHeat.hit(attacker, mine, moveId);
        StyleHeat.add(target, theirs, -StyleHeat.HURT);
        if (attackerState.fight == null || !attackerState.fight.exchangeOpen) {
            mine.initiative = true; // this blow closed the exchange: a finisher
            theirs.initiative = false;
        }
        if (mine.onBeat) {
            Director.onBeat(attacker, target);
        }
        if (++mine.exchangeHits + theirs.exchangeHits >= EXCHANGE_HITS && attackerState.flowString == 0) {
            FlowSystem.endExchange(attackerState); // a long trade in a style with no strings of its own: a scene is over
            FlowSystem.endExchange(targetState);
        }
    }

    /** {@code defender} parried {@code attacker}. {@code perfect}: a just-frame or a flow style's perfect one (E16). */
    static void parried(LivingEntity defender, CombatState defenderState, LivingEntity attacker, CombatState attackerState, boolean perfect) {
        Duel duel = defenderState.duel;
        duel.blockedInRow = 0;
        duel.initiative = true;
        attackerState.duel.initiative = false;
        if (perfect) {
            if (duel.pips < MAX_PIPS) {
                duel.pips++;
            }
            StyleHeat.add(defender, duel, StyleHeat.PERFECT);
            Director.ring(defender);
        }
        int chain = ++duel.parryChain + attackerState.duel.parryChain;
        if (chain >= PARRY_CHAIN && duellists(attacker, defender)) {
            separate(attacker, defender, SEPARATION);
        }
    }

    /** A last-instant dodge (N9): the attacker overreaches, and what they hit was only an afterimage. */
    static void slipped(LivingEntity dodger, CombatState state, LivingEntity attacker) {
        state.duel.initiative = true;
        CombatSystem.addPostureDamage(attacker, DODGED_POSTURE);
        CombatSystem.checkBroken(attacker, dodger);
        StyleHeat.add(dodger, state.duel, StyleHeat.PERFECT);
        Director.decoy(dodger);
    }

    // ---------------------------------------------------------------- tick

    static void tick(LivingEntity entity, CombatState state) {
        Duel duel = state.duel;
        long now = state.clock;
        boolean quiet = now - Math.max(state.lastHitDealt, state.lastHitTaken) > PIP_REST;
        if (duel.pips < MAX_PIPS) {
            if (quiet) {
                duel.pips = MAX_PIPS;
                duel.pipClock = 0;
            } else if (++duel.pipClock >= PIP_TICKS) {
                duel.pips++;
                duel.pipClock = 0;
            }
        }
        if (duel.slideAt != CombatState.NEVER) {
            if (now >= duel.slideAt) {
                startSlide(entity, state);
            } else {
                entity.setDeltaMovement(0, Math.min(0, entity.getDeltaMovement().y), 0); // the freeze of a clash
                entity.hurtMarked = true;
            }
        }
        settleVanish(entity, state, now);
        FightBeat.tick(state);
        StyleHeat.tick(entity, state, now);
        Scenes.tickWindow(entity, state, now);
        if (duel.jutsuTarget != null) {
            watchJutsu(entity, duel, now);
        }
        if (state.phase != CombatPhase.WINDUP) {
            duel.glinted = false;
        } else if (!duel.glinted && state.phaseLength - state.phaseTime <= 2f) {
            duel.glinted = true;
            MoveFlow.Weight weight = FlowSystem.weight(entity, state, state.moveId, state.move);
            if (weight == MoveFlow.Weight.BREAK || weight == MoveFlow.Weight.FINISHER) {
                Director.glint(entity, weight == MoveFlow.Weight.FINISHER);
            }
        }
        if (duel.initiative && quiet) {
            duel.initiative = false;
        }
        if (duel.crowded > 0) {
            LivingEntity partner = FlowSystem.partner(entity, state);
            if (partner == null || partner.distanceTo(entity) > APART) {
                duel.crowded = 0;
            }
        }
        if (entity instanceof ServerPlayer player) {
            Director.sync(player, state, now);
        }
    }

    /** A jutsu of {@code attacker}'s hit {@code target}: if it sends them flying, the chase is on (F4). */
    public static void jutsuHit(LivingEntity attacker, LivingEntity target) {
        CombatState state = CombatStates.getIfPresent(attacker);
        if (state != null && state.combatMode && rank(attacker) >= 0) {
            state.duel.jutsuTarget = target;
            state.duel.jutsuHitAt = attacker.level().getGameTime();
        }
    }

    private static void watchJutsu(LivingEntity entity, Duel duel, long now) {
        LivingEntity target = duel.jutsuTarget;
        Vec3 v = target.getDeltaMovement();
        if (!target.isAlive() || now - duel.jutsuHitAt > 3) {
            duel.jutsuTarget = null;
        } else if (v.y > LAUNCH_LIFT || v.horizontalDistance() > LAUNCH_PUSH) {
            duel.jutsuTarget = null;
            launched(entity, target);
        }
    }

    // ---------------------------------------------------------------- on demand

    /** What {@code /noirm duel try} can show. */
    public static final java.util.List<String> TRIES = java.util.List.of("clash", "vanish", "slide", "chase", "extension", "glint", "decoy", "mist", "ultimate");

    /** Plays one of the core's moments between the two, at once (to look at and tune it). False if there is no such one. */
    public static boolean tryOut(LivingEntity entity, LivingEntity target, String what) {
        CombatState mine = CombatStates.get(entity), theirs = CombatStates.get(target);
        switch (what) {
            case "clash" -> clashNow(entity, mine, target, theirs);
            case "vanish" -> {
                mine.duel.pips = Math.max(1, mine.duel.pips);
                return vanish(entity, mine, target);
            }
            case "slide" -> separate(entity, target, SEPARATION);
            case "chase" -> {
                launched(entity, target);
                mine.duel.chaseReadyAt = CombatState.NEVER;
                return tryChase(entity, mine);
            }
            case "extension" -> Director.extension(entity);
            case "glint" -> Director.glint(target, true);
            case "decoy" -> Director.decoy(target);
            case "mist" -> {
                return HiddenMist.raise(entity, true);
            }
            case "ultimate" -> {
                net.minecraft.resources.ResourceLocation id = DuelStyle.of(entity).ultimate().orElse(null);
                if (id == null || !Scenes.fits(target)) {
                    return false;
                }
                FlowSystem.hooks(entity).onUltimate(entity, target);
                return Scenes.start(entity, target, id, true);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- NPC ninjas

    /** By class (D, C, B, A, S): how often they meet a strike with their own (P7), vanish back, vanish out of a blow, chase, finish. */
    static final float[] NPC_CLASH = {0f, 0.15f, 0.25f, 0.25f, 0.40f};
    static final float[] NPC_VANISH_BACK = {0f, 0.15f, 0.45f, 0.60f, 0.75f};
    static final float[] NPC_VANISH_OUT = {0f, 0.02f, 0.07f, 0.10f, 0.14f};
    static final float[] NPC_CHASE = {0f, 0f, 0.35f, 0.5f, 0.7f};
    static final float[] NPC_FINISH = {0f, 0f, 0.35f, 0.5f, 0.7f};
    /** Hits taken in a row before a ninja backs off to breathe (bosses take more). */
    static final int NPC_BACK_OFF = 3, NPC_BOSS_BACK_OFF = 5;

    static float odds(float[] byClass, int rank) {
        return rank < 0 ? 0f : byClass[Math.min(rank, byClass.length - 1)];
    }

    /**
     * An NPC ninja's share of the core, run by its fight goal every tick. Returns true when it did something that takes
     * the whole tick.
     */
    public static boolean npcTick(SparringNinja ninja, LivingEntity target) {
        CombatState state = CombatStates.get(ninja);
        Duel duel = state.duel;
        int rank = rank(ninja);
        if (rank < 1 || Scenes.inScene(ninja)) {
            return Scenes.inScene(ninja);
        }
        long now = ninja.level().getGameTime();
        var random = ninja.getRandom();
        // someone just vanished behind them, or just hit them: decide once, act a moment later
        if (duel.vanishedBy != null && now - duel.vanishedByAt == 1) {
            duel.npcVanishAt = random.nextFloat() < odds(NPC_VANISH_BACK, rank) ? now + 1 + random.nextInt(VANISH_ANSWER - 2) : CombatState.NEVER;
        } else if (now - state.lastHitTaken == 1 && duel.lastAttacker == target && rank(target) >= 1
                && random.nextFloat() < odds(NPC_VANISH_OUT, rank)) {
            duel.npcVanishAt = now + 1 + random.nextInt(3);
        }
        if (duel.npcVanishAt == now && tryVanish(ninja, state)) {
            return true;
        }
        if (duel.launched == target && now - duel.launchedAt == 4 && random.nextFloat() < odds(NPC_CHASE, rank) && tryChase(ninja, state)) {
            return true;
        }
        if (duel.canFinish(target, now) && duel.npcFinishAt == CombatState.NEVER) {
            duel.npcFinishAt = random.nextFloat() < odds(NPC_FINISH, rank) ? now + 8 : now + 1000;
        }
        if (duel.npcFinishAt != CombatState.NEVER && now >= duel.npcFinishAt) {
            boolean done = duel.canFinish(target, now) && Scenes.tryFinisher(ninja, state);
            if (done || !duel.canFinish(target, now)) {
                duel.npcFinishAt = CombatState.NEVER;
            }
            if (done) {
                return true;
            }
        }
        // three clean hits in a row: enough, out of reach for a breath
        if (duel.hitsInRow >= (rank >= 4 ? NPC_BOSS_BACK_OFF : NPC_BACK_OFF) && CombatSystem.canDodge(state) && state.clinchedBy == null) {
            duel.hitsInRow = 0;
            return CombatSystem.requestDodge(ninja, -1f, 0f);
        }
        return false;
    }

    /** Whether {@code ninja}, seeing {@code target} wind up, chooses to meet the blow with one of its own. */
    public static boolean npcPlansClash(SparringNinja ninja, LivingEntity target) {
        Duel duel = CombatStates.get(ninja).duel;
        if (rank(target) < 1 || ninja.level().getGameTime() < duel.clashReadyAt
                || ninja.getRandom().nextFloat() >= odds(NPC_CLASH, rank(ninja))) {
            return false;
        }
        duel.npcClashWith = target;
        return true;
    }

    /** Throws the planned clash once its own jab would land with the opponent's blow. True while it waits or throws. */
    public static boolean npcClashTick(SparringNinja ninja) {
        CombatState state = CombatStates.get(ninja);
        LivingEntity enemy = state.duel.npcClashWith;
        if (enemy == null) {
            return false;
        }
        CombatState theirs = CombatStates.getIfPresent(enemy);
        if (theirs == null || !enemy.isAlive() || theirs.phase != CombatPhase.WINDUP || !CombatSystem.canAttack(state)) {
            state.duel.npcClashWith = null;
            return false;
        }
        CombatMove jab = CombatData.move(CombatSystem.resolveMove(ninja, null, AttackInput.LIGHT));
        float mine = jab == null ? 3f : jab.timing().windup();
        if (CombatSystem.phaseTicksLeft(enemy, theirs) > mine + 1) {
            return true; // not yet
        }
        state.duel.npcClashWith = null;
        return CombatSystem.requestAttack(ninja, AttackInput.LIGHT);
    }

    /**
     * Call and response (K1): how long a string {@code ninja} owes {@code target}, having blocked a whole one of theirs;
     * 0 for none. Clears the debt.
     */
    public static int npcAnswer(SparringNinja ninja, LivingEntity target) {
        Duel duel = CombatStates.get(ninja).duel;
        CombatState theirs = CombatStates.getIfPresent(target);
        if (duel.blockedInRow < 3 || rank(ninja) < 1 || theirs != null && theirs.phase == CombatPhase.WINDUP) {
            return 0;
        }
        int owed = Math.min(6, duel.blockedInRow);
        duel.blockedInRow = 0;
        return owed;
    }
}
