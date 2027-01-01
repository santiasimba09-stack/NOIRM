package com.noirm.client.anim;

import com.noirm.Noirm;
import com.noirm.client.anim.SkeletonPose.Bone;
import com.noirm.entity.SparringNinja;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;

/**
 * NOIRM's animation engine for every humanoid fighter (players and NPC ninjas alike), drawn on
 * {@link com.noirm.client.BendyModel}. In the spirit of Epic Fight's "living animations" and
 * Better Combat's bendy limbs, built from our own parts:
 *
 * <ol>
 *   <li><b>Base:</b> vanilla's pose (head look, items, crouch, riding, swimming).</li>
 *   <li><b>Gait:</b> our own walk with knees and elbows, shoulders countering the hips and a
 *       bob; the <b>ninja run</b> when sprinting (leaning in, arms swept back).</li>
 *   <li><b>Air and landing:</b> knees tuck on the way up, limbs reach on the way down, and a
 *       landing sinks into the knees by how hard it was.</li>
 *   <li><b>Stance:</b> the style's (or weapon's) guard, upper body always, legs when standing.</li>
 *   <li><b>Moves:</b> the keyframe animation the server started, stretched to the move's real
 *       timing, cross-faded with the one before; frozen during hit-stop.</li>
 *   <li><b>Guard, stagger and hits:</b> a guard pose; a flinch that throws the body away from
 *       where the hit came from.</li>
 *   <li><b>Lean:</b> the body rolls into turns.</li>
 *   <li><b>Springs:</b> every joint follows its target through a small spring, so limbs
 *       overshoot and settle (follow-through) instead of snapping from key to key.</li>
 * </ol>
 * Layers fade in and out, so nothing pops. Tuning lives in the constants below.
 *
 * <p><b>Snappy key poses</b> (2026-11 rebuild): while a move's snap key is reached or held
 * ({@link KeyframeAnimation#snapWeight}) the springs are pinned to the pose, so the strike lands
 * as authored, instead of being smoothed into a mocap-like blend; they take over again for the
 * recovery. A style's sub-stance (neutral, aggressive, defensive, low, air), chosen by the server,
 * swaps the stance with a quick snap ({@code stanceSwitch} ticks).
 */
public final class HumanoidAnimator {
    // Fades, in ticks.
    static final float ACTION_FADE_IN = 1.5f;
    static final float ACTION_FADE_OUT = 4f;
    static final float STANCE_FADE = 4f;
    /**
     * How far (ticks) an entity's clock may run backwards before its animation state is thrown away. Frames can go
     * back a fraction of a tick (the inventory preview draws a whole tick ahead); a new body starts again at 0.
     */
    static final float RESTART_TICKS = 20f;
    static final float GUARD_FADE = 2.5f;
    /** Ticks a move may start before the guard's drop and still count as the move the guard came down for. */
    static final float GUARD_DROP_SLACK = 2f;
    static final float STAGGER_FADE_IN = 1.5f;
    static final float STAGGER_FADE_OUT = 4f;
    static final float LEGACY_FADE = 2f;
    static final float RUN_FADE = 5f;
    static final float AIR_FADE = 3f;
    /** How hard snap keys pin the springs (1 = the authored pose exactly; a little less keeps a hint of life). */
    static final float SNAP_PIN = 0.9f;
    /** Horizontal speed (blocks/tick) from which a sprinter breaks into the ninja run. */
    static final float RUN_SPEED = 0.25f;
    /** Ticks a flinch lasts. */
    static final float FLINCH_TICKS = 9f;
    /** Ticks a landing lasts. */
    static final float LAND_TICKS = 8f;
    /** How much the head turns back against a torso twist (keeps the eyes on the opponent). */
    static final float HEAD_STABILISE = 0.7f;
    /** Springs per bone: frequency (Hz), damping (1 = no overshoot), response (> 1 = anticipates / overshoots). */
    private static final float[][] SPRING = {
            {5.0f, 0.85f, 1.0f},  // body
            {4.5f, 0.75f, 1.0f},  // torso
            {9.0f, 0.9f, 1.0f},   // head
            {5.5f, 0.55f, 1.5f},  // right arm
            {5.5f, 0.55f, 1.5f},  // left arm
            {6.5f, 0.75f, 1.0f},  // right leg
            {6.5f, 0.75f, 1.0f},  // left leg
            {9.0f, 0.9f, 1.0f},   // what the right hand holds
            {9.0f, 0.9f, 1.0f},   // what the left hand holds
    };

    private static final Map<LivingEntity, State> STATES = com.noirm.data.BodyMaps.weak();
    /** Actions the server started on players, by entity id (NPCs carry theirs as synced data). */
    private static final Map<Integer, PlayerAction> PLAYER_ACTIONS = new HashMap<>();
    private static final SkeletonPose GUARD = guardPose();
    private static final SkeletonPose STAGGER = staggerPose();
    /** Downed, carried and carrying (docs/WAVE_DOWNED_POLISH.md): the whole body, and the parts. */
    private static final SkeletonPose DOWNED_BODY = downedBody();
    private static final SkeletonPose ARMS_HANG = armsHang(), KNEELING = kneeling(), HOLDS_HEAD = holdsHead();
    private static final SkeletonPose CARRIED_ON_SHOULDERS = carriedBody(true);
    private static final SkeletonPose CARRIED_ON_BACK = carriedBody(false);
    private static final SkeletonPose CARRIED_PARTS = carriedParts();
    private static final SkeletonPose CARRYING_PARTS = carryingParts();
    /** Ticks a posture (lying down, being carried, carrying) takes to blend in or out. */
    static final float POSTURE_FADE = 6f;

    private HumanoidAnimator() {}

    record PlayerAction(int seq, String id, int ticks, long startedAt, int blendTicks) {}

    /** What an entity is doing, as far as animation cares. {@code stanceSwitch}: ticks a stance change snaps over. */
    public record Inputs(int seq, String action, int actionTicks, ResourceLocation stance, boolean fighting,
                         boolean guarding, boolean staggered, SparringNinja.Pose legacy, int stanceSwitch) {
        public Inputs(int seq, String action, int actionTicks, ResourceLocation stance, boolean fighting,
                      boolean guarding, boolean staggered, SparringNinja.Pose legacy) {
            this(seq, action, actionTicks, stance, fighting, guarding, staggered, legacy, DEFAULT_STANCE_SWITCH);
        }
    }

    /** A stance change (a new sub-stance) snaps over this many ticks unless the style says otherwise. */
    static final int DEFAULT_STANCE_SWITCH = 2;

    // ------------------------------------------------------------ entry points

    /** The server started {@code animation} on a player (packet). */
    public static void playOnPlayer(int entityId, ResourceLocation animation, int ticks, long gameTime) {
        playOnPlayer(entityId, animation, ticks, gameTime, 0);
    }

    /** As above; {@code blendTicks} > 0 fades the move in over that many ticks instead of its own blend. */
    public static void playOnPlayer(int entityId, ResourceLocation animation, int ticks, long gameTime, int blendTicks) {
        PlayerAction old = PLAYER_ACTIONS.get(entityId);
        PLAYER_ACTIONS.put(entityId, new PlayerAction(old == null ? 1 : old.seq + 1, animation.toString(), Math.max(1, ticks), gameTime,
                Math.max(0, blendTicks)));
    }

    /** Something this client shows by itself: a weapon drawn or put away ({@code client/wear/Drawing}). */
    public static void playHere(LivingEntity entity, ResourceLocation animation, int ticks) {
        PlayerAction old = PLAYER_ACTIONS.get(entity.getId());
        PLAYER_ACTIONS.put(entity.getId(), new PlayerAction(old == null ? 1 : old.seq + 1, animation.toString(), ticks, entity.level().getGameTime(),
                entity instanceof SparringNinja ninja ? -1 - ninja.animationSeq() : 0));
    }

    /** A hit landed: the animation of {@code entity} holds still for {@code ticks} (hit-stop). */
    public static void hitstop(LivingEntity entity, int ticks) {
        State state = STATES.get(entity);
        if (state != null && !Float.isNaN(state.lastTime)) {
            state.freezeUntil = Math.max(state.freezeUntil, state.lastTime + ticks);
        }
    }

    public static void clear() {
        STATES.clear();
        PLAYER_ACTIONS.clear();
    }

    /**
     * A player respawned: the new body keeps the dead one's entity id, so drop the moves the server started on the
     * dead body (a long one, like meditation, would otherwise be joined by the new body).
     */
    public static void forgetPlayer(int entityId) {
        PLAYER_ACTIONS.remove(entityId);
        SHOWN.remove(entityId);
    }

    /** Who is posing for the creator: "" (standing there), "stance" or "run" (their own), or "stance/wide", "run/low" (one they are only shown in). */
    private static final Map<Integer, String> SHOWN = new HashMap<>();

    /** The creator shows this player standing their ground or running, wherever they really are; null: no more. */
    public static void show(int entityId, String what) {
        if (what == null) {
            SHOWN.remove(entityId);
        } else {
            SHOWN.put(entityId, what);
        }
    }

    /** What this player picked for {@code slot}: how they stand, how they run. */
    private static String own(LivingEntity player, com.noirm.creator.PlayerLook.Slot slot) {
        String shown = SHOWN.get(player.getId());
        if (shown != null && shown.startsWith(slot.key() + "/")) {
            return shown.substring(slot.key().length() + 1);
        }
        com.noirm.creator.PlayerLook look = com.noirm.client.Likeness.look(player);
        return look == null ? slot.option(0) : look.id(slot);
    }

    /** The untaught stand as they like: the basic style's stances and the untrained one's become the player's own. */
    static ResourceLocation ownStance(ResourceLocation stance, String own) {
        if (stance == null || own.equals("book") || !stance.getNamespace().equals(Noirm.MOD_ID)) {
            return stance;
        }
        String kind = switch (stance.getPath()) {
            case "stance_basic", "stance_untrained", "stance_untrained_squared" -> "";
            case "stance_basic_aggressive", "stance_untrained_scrappy" -> "_aggressive";
            case "stance_basic_defensive" -> "_defensive";
            case "stance_basic_low" -> "_low";
            case "stance_basic_air", "stance_untrained_air" -> "_air";
            default -> null;
        };
        ResourceLocation mine = kind == null ? null : Noirm.id("stance_own_" + own + kind);
        return mine == null || NpcAnimations.get(mine) == null ? stance : mine;
    }

    private static final SkeletonPose UPRIGHT = new SkeletonPose();
    private static boolean sitting;

    /** Draws {@code body} for a picture of it: standing straight, whatever it does out there (nor red from the hit it just took). */
    public static void portrait(LivingEntity body, Runnable draw) {
        int hurt = body.hurtTime;
        body.hurtTime = 0;
        sitting = true;
        try {
            draw.run();
        } finally {
            sitting = false;
            body.hurtTime = hurt;
        }
    }

    /** The whole-body transform (the {@code body} bone) for this frame, for the renderer. */
    public static SkeletonPose bodyTransform(LivingEntity entity, float time, float limbSwing, float limbAmount) {
        if (sitting) {
            return UPRIGHT;
        }
        State state = stateFor(entity, time, limbSwing, limbAmount);
        return state.bodyOut;
    }

    /** The final pose of the parts for this frame, written over {@code pose} (vanilla's base). */
    public static void animateParts(LivingEntity entity, HumanoidModel<?> model, SkeletonPose pose, float limbSwing, float limbAmount, float time) {
        if (sitting) {
            return;
        }
        State state = stateFor(entity, time, limbSwing, limbAmount);
        if (state.partsTime == time && state.partsValid) {
            pose.copyFrom(state.parts);
            return;
        }
        compose(entity, model, state, pose, limbSwing, limbAmount);
        state.springs(pose, state.partsDt, state.partsTime != state.partsTime || !state.partsValid, state.pin);
        if (state.gym < 1f) {
            plantFeet(entity, state, pose, limbAmount);
        }
        if (state.gym > 0f) {
            pose.blend(state.gymPose, state.gym);
        }
        state.parts.copyFrom(pose);
        state.partsTime = time;
        state.partsValid = true;
    }

    private static String pathOf(String animation) {
        return animation.substring(animation.indexOf(':') + 1);
    }

    /** The last final pose of the parts (null if never animated), e.g. for first-person arms. */
    public static SkeletonPose lastParts(LivingEntity entity) {
        State state = STATES.get(entity);
        return state == null || !state.partsValid ? null : state.parts;
    }

    /** How strongly a move animation is playing right now (0 = none). */
    public static float actionWeight(LivingEntity entity) {
        State state = STATES.get(entity);
        return state == null ? 0f : Math.max(state.currentWeight, state.previousWeight);
    }

    /** The move somebody is in: its animation's path ("cast_release", "axe_kick"), the ticks since it began and how long it lasts. */
    public record Doing(String move, float ticks, float lasts) {}

    /** What somebody's body is doing right now, or null when it plays no move. */
    public static Doing doing(LivingEntity entity) {
        State state = STATES.get(entity);
        return state == null || state.current == null || state.current.id == null ? null
                : new Doing(state.current.id, state.clock - state.current.start, state.current.duration);
    }

    /** True while a move the server started on this player is still playing (by game time). */
    public static boolean hasRecentAction(Player player) {
        PlayerAction action = PLAYER_ACTIONS.get(player.getId());
        return action != null && player.level().getGameTime() - action.startedAt <= action.ticks + 3;
    }

    /** The Rinnegan's gestures (rinne_*) are made with bare hands, straight at what is looked at. */
    public static boolean inRinneGesture(Player player) {
        PlayerAction action = PLAYER_ACTIONS.get(player.getId());
        return action != null && action.id.contains("rinne_") && player.level().getGameTime() - action.startedAt <= action.ticks;
    }

    /** During one, the body turns to where the head looks (standing still, the game lets it stay up to 50 degrees behind). Once a tick. */
    public static void turnToGestures(net.minecraft.world.level.Level level) {
        for (Integer id : PLAYER_ACTIONS.keySet()) {
            if (level.getEntity(id) instanceof Player player && inRinneGesture(player)) {
                player.yBodyRot = net.minecraft.util.Mth.rotLerp(0.45f, player.yBodyRot, player.yHeadRot);
            }
        }
    }

    /** How much the weapon in the hand is simply being carried about (0: a stance, a blow, a run). */
    public static float loose(LivingEntity entity) {
        State state = STATES.get(entity);
        return state == null ? 0f : state.loose;
    }

    /** How the thing in a hand is turned about its grip by the pose being drawn (radians, ZYX), or null when no pose says so. */
    public static float[] wrist(LivingEntity entity, boolean right) {
        SkeletonPose parts = lastParts(entity);
        Bone bone = right ? Bone.RIGHT_ITEM : Bone.LEFT_ITEM;
        if (parts == null || !parts.isSet(bone, SkeletonPose.RX)) {
            return null;
        }
        return new float[] {parts.get(bone, SkeletonPose.RX), parts.get(bone, SkeletonPose.RY), parts.get(bone, SkeletonPose.RZ)};
    }

    /** How strongly the stance is held (0 = not fighting). */
    public static float stanceWeight(LivingEntity entity) {
        State state = STATES.get(entity);
        return state == null ? 0f : state.stanceWeight;
    }

    // ------------------------------------------------------------ state

    /** One animation instance being played. */
    static final class Playing {
        final KeyframeAnimation animation;
        final float start;
        final float duration;
        final float speed;
        float blendIn = -1f; // > 0: this play fades in over that many ticks (a copied move), over the animation's own
        float releasedWeight = -1f;
        float releasedAt;
        /** The animation's path. */
        String id;
        /** What somebody else does to this body (its soul drawn out of its head): the plain stagger gives way to it. */
        boolean held;

        Playing(KeyframeAnimation animation, float start, float duration) {
            this.animation = animation;
            this.start = start;
            this.duration = Math.max(1f, duration);
            this.speed = animation.lengthTicks > 0 ? animation.lengthTicks / this.duration : 1f;
        }

        float weight(float clock) {
            float elapsed = clock - start;
            if (releasedWeight >= 0f) {
                return Math.max(0f, releasedWeight * (1f - (clock - releasedAt) / ACTION_FADE_OUT));
            }
            float fadeIn = blendIn > 0f ? blendIn : animation.blendIn > 0f ? animation.blendIn : ACTION_FADE_IN;
            float in = Math.min(1f, Math.max(0f, elapsed) / fadeIn);
            float out = elapsed > duration ? 1f - (elapsed - duration) / ACTION_FADE_OUT : 1f;
            return Math.max(0f, in * out);
        }

        void sample(float clock, SkeletonPose out) {
            out.clear();
            animation.sample((clock - start) * speed, out);
        }

        /** 1 while a snap key of this animation is being reached or held (see {@link KeyframeAnimation#snapWeight}). */
        float snap(float clock) {
            return animation.snapWeight((clock - start) * speed);
        }
    }

    static final class State {
        /** The exercise they are in, and how much of it counts. */
        final SkeletonPose gymPose = new SkeletonPose();
        float gym;
        float lastTime = Float.NaN;
        float dt;
        /** The clock moves would play on: it stands still during hit-stop. */
        float clock;
        float freezeUntil = Float.NEGATIVE_INFINITY;
        int seq;
        boolean seqKnown;
        Playing current;
        Playing previous;
        float currentWeight;
        float previousWeight;
        KeyframeAnimation stance;
        /** The style's own guard pose ({@link NpcAnimations#guardFor}), or null for the shared {@link #GUARD}. */
        KeyframeAnimation guard;
        final SkeletonPose guardPose = new SkeletonPose();
        float stanceWeight;
        /** The stance before the last switch, and when / how fast the switch snaps. */
        KeyframeAnimation stanceBefore;
        float stanceSwitchStart = Float.NEGATIVE_INFINITY;
        float stanceSwitchTicks = DEFAULT_STANCE_SWITCH;
        final SkeletonPose stanceBeforePose = new SkeletonPose();
        /** How hard the springs are pinned to the target this frame (0 = free springs, 1 = exact pose). */
        float pin;
        float guardWeight;
        /** The guard is up (not fading out): it draws over a move; a guard coming down draws under one. */
        boolean guardUp;
        /** The animation clock when the guard last came down: only a move started at or after it draws over it. */
        float guardDownAt = Float.NEGATIVE_INFINITY;
        float staggerWeight;
        float downedWeight;
        /** A weapon carried, not used: 0 to 1, and when that last moved. */
        float loose, looseAt;
        /** Closed points (dojutsu/Tenketsu): the arms hang, and the last one brings the body to its knees. */
        float hangWeight, kneelWeight, clutchWeight;
        float carriedWeight;
        float carryingWeight;
        boolean carriedOnShoulders = true;
        float legacyWeight;
        SparringNinja.Pose legacyPose = SparringNinja.Pose.IDLE;
        float runWeight;
        /** How they run (PlayerLook.Slot.RUN). */
        String run = "swept";
        float airWeight;
        float rising;
        /** Off the ground in the Rinnegan's Centre, and which way they drift (ahead, to the side, up), eased. */
        float centre, drift, slip, climb;
        boolean wasOnGround = true;
        int airTicks;
        float landStart = Float.NEGATIVE_INFINITY;
        float landStrength;
        float fallSpeed;
        int lastHurtTime;
        /** How hard the last hit was (0.5 a tap … 1.6 a crushing blow), from the health it took. */
        float flinchStrength = 1f;
        float lastHealth = Float.NaN;
        float flinchStart = Float.NEGATIVE_INFINITY;
        float flinchFront;
        float flinchSide;
        float lastBodyYaw = Float.NaN;
        float lean;
        float pelvisTarget;
        final float[] anchor = new float[4];
        final boolean[] anchored = new boolean[2];
        float pelvis;
        float speed;
        boolean procedural;
        final SkeletonPose stancePose = new SkeletonPose();
        final SkeletonPose stanceUpper = new SkeletonPose();
        final SkeletonPose stanceLegs = new SkeletonPose();
        boolean stanceHasLegs;
        final SkeletonPose currentPose = new SkeletonPose();
        final SkeletonPose previousPose = new SkeletonPose();
        final SkeletonPose legacy = new SkeletonPose();
        final SkeletonPose scratch = new SkeletonPose();
        final SkeletonPose bodyTarget = new SkeletonPose();
        final SkeletonPose bodyOut = new SkeletonPose();
        final SkeletonPose parts = new SkeletonPose();
        float partsTime = Float.NaN;
        float partsDt;
        boolean partsValid;
        // Springs: value and velocity per channel, plus the last target (for its velocity).
        final float[] springY = new float[Bone.values().length * SkeletonPose.CHANNELS];
        final float[] springV = new float[springY.length];
        final float[] springX = new float[springY.length];
        boolean springInit;

        /** Runs every channel of {@code pose} through its bone's spring, in place. */
        void springs(SkeletonPose pose, float dtTicks, boolean fresh) {
            springs(pose, dtTicks, fresh, 0f);
        }

        /**
         * As above; {@code pin} (0..1) pulls each spring onto its target and calms it, so a snap
         * key or a held strike pose shows as authored (1 = exactly).
         */
        void springs(SkeletonPose pose, float dtTicks, boolean fresh, float pin) {
            if (!springInit || dtTicks > 10f) {
                for (Bone bone : Bone.values()) {
                    for (int c = 0; c < SkeletonPose.CHANNELS; c++) {
                        int i = bone.ordinal() * SkeletonPose.CHANNELS + c;
                        springY[i] = pose.get(bone, c);
                        springX[i] = springY[i];
                        springV[i] = 0f;
                    }
                }
                springInit = true;
                return;
            }
            if (dtTicks <= 0f) {
                for (Bone bone : Bone.values()) {
                    for (int c = 0; c < SkeletonPose.CHANNELS; c++) {
                        if (bone != Bone.BODY && pose.isSet(bone, c)) {
                            pose.set(bone, c, springY[bone.ordinal() * SkeletonPose.CHANNELS + c]);
                        }
                    }
                }
                return;
            }
            float seconds = dtTicks / 20f;
            int steps = Math.max(1, (int) Math.ceil(seconds / (1f / 120f)));
            float t = seconds / steps;
            for (Bone bone : Bone.values()) {
                if (bone == Bone.BODY) {
                    continue; // smoothed separately (bodyTransform)
                }
                float[] k = SPRING[bone.ordinal()];
                for (int c = 0; c < SkeletonPose.CHANNELS; c++) {
                    int i = bone.ordinal() * SkeletonPose.CHANNELS + c;
                    float target = pose.get(bone, c);
                    float value = step(i, target, isAngle(c), k, seconds, steps, t);
                    if (pin > 0f) {
                        value = pinTo(i, value, target, isAngle(c), pin);
                    }
                    pose.set(bone, c, value);
                }
            }
        }

        /** Pulls spring {@code i} from {@code value} toward {@code target} by {@code pin}, and damps it. */
        float pinTo(int i, float value, float target, boolean angle, float pin) {
            float goal = angle ? value + SkeletonPose.wrap(target - value) : target;
            float y = value + (goal - value) * pin;
            springY[i] = y;
            springV[i] *= 1f - pin;
            return y;
        }

        float step(int i, float target, boolean angle, float[] k, float seconds, int steps, float t) {
            float y = springY[i];
            float x = angle ? y + SkeletonPose.wrap(target - y) : target;
            float xd = (angle ? SkeletonPose.wrap(target - springX[i]) : target - springX[i]) / seconds;
            springX[i] = target;
            float f = k[0], z = k[1], r = k[2];
            float k1 = z / ((float) Math.PI * f);
            float k2 = 1f / ((2f * (float) Math.PI * f) * (2f * (float) Math.PI * f));
            float k3 = r * z / (2f * (float) Math.PI * f);
            float v = springV[i];
            for (int s = 0; s < steps; s++) {
                float k2s = Math.max(k2, Math.max(t * t / 2f + t * k1 / 2f, t * k1));
                y += t * v;
                v += t * (x + k3 * xd - y - k1 * v) / k2s;
            }
            springY[i] = y;
            springV[i] = v;
            return y;
        }
    }

    /**
     * The entity's clock went back by more than {@link #RESTART_TICKS}: this state belongs to an older life of the body
     * (its hit-stop, flinch and landing times are on the old clock and would freeze every move). Start over.
     */
    static boolean stale(State state, float time) {
        return !Float.isNaN(state.lastTime) && time < state.lastTime - RESTART_TICKS;
    }

    private static boolean isAngle(int channel) {
        return channel <= SkeletonPose.RZ || channel == SkeletonPose.BEND;
    }

    private static State stateFor(LivingEntity entity, float time, float limbSwing, float limbAmount) {
        State state = STATES.get(entity);
        if (state == null || stale(state, time)) {
            state = new State();
            STATES.put(entity, state);
        }
        if (state.lastTime != time) {
            update(entity, state, time, limbSwing, limbAmount);
        }
        return state;
    }

    // ------------------------------------------------------------ inputs

    static Inputs inputsFor(LivingEntity entity, float time) {
        if (entity instanceof SparringNinja ninja) {
            // The server's pick for the sub-stance first; else the weapon's or the style's own stance.
            ResourceLocation stance = ninja.syncedStance().isEmpty() ? null : ResourceLocation.tryParse(ninja.syncedStance());
            if (stance == null || NpcAnimations.get(stance) == null) {
                stance = WeaponStances.stanceFor(ninja);
            }
            if (stance == null) {
                stance = styleStance(ninja.syncedStyle());
            }
            if (com.noirm.client.Likeness.of(ninja) != null) {
                stance = ownStance(stance, own(ninja, com.noirm.creator.PlayerLook.Slot.STANCE)); // a clone stands as its owner does
            }
            PlayerAction own = PLAYER_ACTIONS.get(ninja.getId()); // a weapon drawn or put away: only this client's business, until the server's next move
            if (own != null && own.blendTicks == -1 - ninja.animationSeq()) {
                return new Inputs(own.seq * 100_000 + ninja.animationSeq(), own.id, own.ticks, stance, ninja.isFighting(), false, false, ninja.ninjaPose(),
                        Math.max(1, ninja.syncedStanceSwitch()));
            }
            return new Inputs(ninja.animationSeq(), ninja.animationId(), ninja.animationTicks(), stance, ninja.isFighting(),
                    ninja.ninjaPose() == SparringNinja.Pose.GUARD, ninja.ninjaPose() == SparringNinja.Pose.STAGGER, ninja.ninjaPose(),
                    Math.max(1, ninja.syncedStanceSwitch()));
        }
        if (entity instanceof Player player) {
            PlayerAction action = PLAYER_ACTIONS.get(player.getId());
            boolean local = com.noirm.client.ClientPlayerState.isLocal(player);
            boolean fighting = local ? com.noirm.client.ClientPlayerState.combatMode()
                    : action != null && player.level().getGameTime() - action.startedAt < 80 && !action.id.startsWith("noirm:meditate");
            ResourceLocation stance = null;
            if (fighting) {
                stance = local ? com.noirm.client.ClientPlayerState.stance() : null; // the server's sub-stance pick
                if (stance == null || NpcAnimations.get(stance) == null) {
                    stance = WeaponStances.stanceFor(player);
                }
                if (stance == null) {
                    stance = styleStance(local ? com.noirm.client.ClientPlayerState.style() : "");
                }
            }
            String shown = SHOWN.get(player.getId());
            if (shown != null) {
                fighting = shown.startsWith("stance");
                stance = fighting ? Noirm.id("stance_basic") : null;
            }
            if (stance != null) {
                stance = ownStance(stance, own(player, com.noirm.creator.PlayerLook.Slot.STANCE));
            }
            return new Inputs(action == null ? 0 : action.seq, action == null ? "" : action.id, action == null ? 1 : action.ticks,
                    stance, fighting, local && com.noirm.client.ClientPlayerState.guarding(), false, SparringNinja.Pose.IDLE,
                    local ? Math.max(1, com.noirm.client.ClientPlayerState.stanceSwitch()) : DEFAULT_STANCE_SWITCH);
        }
        return new Inputs(0, "", 1, null, false, false, false, SparringNinja.Pose.IDLE);
    }

    /** {@code noirm:brawler} or {@code brawler} → {@code noirm:stance_brawler}. */
    static ResourceLocation styleStance(String style) {
        if (style == null || style.isEmpty()) {
            return Noirm.id("stance_basic");
        }
        ResourceLocation id = ResourceLocation.tryParse(style.contains(":") ? style : Noirm.MOD_ID + ":" + style);
        return id == null ? Noirm.id("stance_basic") : new ResourceLocation(id.getNamespace(), "stance_" + id.getPath());
    }

    // ------------------------------------------------------------ per-frame update

    private static void update(LivingEntity entity, State state, float time, float limbSwing, float limbAmount) {
        float dt = Float.isNaN(state.lastTime) ? 0f : Math.max(0f, Math.min(time - state.lastTime, 20f));
        boolean first = Float.isNaN(state.lastTime);
        state.lastTime = time;
        state.dt = dt;
        state.partsDt = dt;
        state.partsValid = false;
        // The move clock stands still during hit-stop.
        float frozen = Math.max(0f, Math.min(time, state.freezeUntil) - (time - dt));
        state.clock += dt - Math.min(dt, frozen);
        float clock = state.clock;
        Inputs in = inputsFor(entity, time);

        // A new move from the server? (The first time we see someone, their old one is history.)
        if (!state.seqKnown) {
            state.seqKnown = true;
            state.seq = in.seq();
            // …except a long one still running (meditation): join it where it is.
            PlayerAction running = entity instanceof Player player ? PLAYER_ACTIONS.get(player.getId()) : null;
            if (running != null && running.ticks > 40) {
                long elapsed = entity.level().getGameTime() - running.startedAt;
                KeyframeAnimation animation = NpcAnimations.get(ResourceLocation.tryParse(running.id));
                if (animation != null && elapsed >= 0 && elapsed < running.ticks) {
                    state.current = new Playing(animation, clock - elapsed, running.ticks);
                    state.current.id = pathOf(running.id);
                }
            }
        } else if (in.seq() != state.seq) {
            state.seq = in.seq();
            KeyframeAnimation animation = NpcAnimations.get(ResourceLocation.tryParse(in.action()));
            if (animation != null) {
                if (state.current != null) {
                    state.current.releasedWeight = state.current.weight(clock);
                    state.current.releasedAt = clock;
                    state.previous = state.current;
                }
                // (a long scene may be joined further on: waking up, when you can't wait to get up)
                PlayerAction late = in.actionTicks() > 100 && entity instanceof Player player ? PLAYER_ACTIONS.get(player.getId()) : null;
                long gone = late == null ? 0 : entity.level().getGameTime() - late.startedAt;
                state.current = new Playing(animation, gone > 8 && gone < in.actionTicks() ? clock - gone : clock, in.actionTicks());
                state.current.id = pathOf(in.action());
                state.current.held = in.action().endsWith(":rinne_held");
                int blend = 0;
                if (entity instanceof SparringNinja ninja) {
                    blend = ninja.animationBlend();
                } else if (entity instanceof Player player) {
                    PlayerAction action = PLAYER_ACTIONS.get(player.getId());
                    blend = action != null && action.seq() == in.seq() ? action.blendTicks() : 0;
                }
                if (blend > 0) {
                    state.current.blendIn = blend;
                }
            }
        }
        state.currentWeight = state.current == null ? 0f : state.current.weight(clock);
        if (state.current != null && state.currentWeight <= 0f && clock - state.current.start > state.current.duration) {
            state.current = null;
        }
        state.previousWeight = state.previous == null ? 0f : state.previous.weight(clock);
        if (state.previous != null && state.previousWeight <= 0f) {
            state.previous = null;
        }
        if (state.current != null) {
            state.current.sample(clock, state.currentPose);
        }
        if (state.previous != null) {
            state.previous.sample(clock, state.previousPose);
        }

        // Stance (a sub-stance change snaps from the old one to the new one).
        KeyframeAnimation stance = in.stance() == null ? null : NpcAnimations.get(in.stance());
        if (stance == null && in.fighting()) {
            stance = NpcAnimations.get(Noirm.id("stance_basic"));
        }
        if (stance != null) {
            if (state.stance != null && stance != state.stance && state.stanceWeight > 0f) {
                state.stanceBefore = state.stance;
                state.stanceSwitchStart = time;
                state.stanceSwitchTicks = Math.max(0.5f, in.stanceSwitch());
            }
            state.stance = stance;
            state.guard = in.stance() == null ? null : NpcAnimations.guardFor(in.stance());
        } else if (in.guarding() || state.guardWeight <= 0f) {
            state.guard = null; // out of a style: the generic guard, never the last style's own
        } // (a style's guard still fading out keeps its own pose until it has gone, rather than swapping mid-fade)
        state.stanceWeight = approach(state.stanceWeight, in.fighting() && stance != null ? 1f : 0f, dt / STANCE_FADE);
        float switching = state.stanceBefore == null ? 1f : Mth.clamp((time - state.stanceSwitchStart) / state.stanceSwitchTicks, 0f, 1f);
        if (switching >= 1f) {
            state.stanceBefore = null;
        }
        if (state.guard != null && (in.guarding() || state.guardWeight > 0f)) {
            state.guardPose.clear();
            state.guard.sample(time, state.guardPose);
        }
        if (state.stance != null) {
            state.stancePose.clear();
            state.stance.sample(time, state.stancePose);
            if (state.stanceBefore != null) {
                state.stanceBeforePose.clear();
                state.stanceBefore.sample(time, state.stanceBeforePose);
                state.stanceBeforePose.blend(state.stancePose, KeyframeAnimation.snap(switching, 0.7f));
                state.stancePose.copyFrom(state.stanceBeforePose);
            }
            // Its legs (footwork) apply only while standing; the rest always.
            state.stanceLegs.clear();
            state.stanceHasLegs = false;
            for (Bone leg : new Bone[]{Bone.RIGHT_LEG, Bone.LEFT_LEG, Bone.BODY}) {
                for (int c = 0; c < SkeletonPose.CHANNELS; c++) {
                    if (state.stancePose.isSet(leg, c)) {
                        state.stanceLegs.set(leg, c, state.stancePose.get(leg, c));
                        state.stanceHasLegs |= leg != Bone.BODY;
                    }
                }
            }
            state.stanceUpper.clear();
            for (Bone bone : new Bone[]{Bone.TORSO, Bone.HEAD, Bone.RIGHT_ARM, Bone.LEFT_ARM, Bone.RIGHT_ITEM, Bone.LEFT_ITEM}) {
                for (int c = 0; c < SkeletonPose.CHANNELS; c++) {
                    if (state.stancePose.isSet(bone, c)) {
                        state.stanceUpper.set(bone, c, state.stancePose.get(bone, c));
                    }
                }
            }
        }

        // Snap keys (and a stance switch) pin the springs: the pose shows as authored, no mushy blend.
        float snap = state.current == null ? 0f : state.current.snap(clock) * state.currentWeight;
        float stanceSnap = state.stanceBefore == null ? 0f : state.stanceWeight * (1f - state.currentWeight);
        state.pin = Math.max(snap, stanceSnap) * SNAP_PIN;

        state.guardWeight = approach(state.guardWeight, in.guarding() ? 1f : 0f, dt / GUARD_FADE);
        if (state.guardUp && !in.guarding()) {
            state.guardDownAt = clock;
        }
        state.guardUp = in.guarding();
        state.staggerWeight = approach(state.staggerWeight, in.staggered() ? 1f : 0f, dt / (in.staggered() ? STAGGER_FADE_IN : STAGGER_FADE_OUT));
        SparringNinja.Pose pose = in.legacy();
        boolean legacy = (pose == SparringNinja.Pose.WINDUP_LIGHT || pose == SparringNinja.Pose.WINDUP_HEAVY
                || pose == SparringNinja.Pose.ACTIVE) && state.current == null;
        if (legacy && pose != state.legacyPose) {
            state.legacyPose = pose;
            legacyPose(pose, state.legacy);
        }
        state.legacyWeight = approach(state.legacyWeight, legacy ? 1f : 0f, dt / LEGACY_FADE);

        // Closed points: arms that hang, and the last one (0.56.0, dojutsu/Tenketsu).
        float[] points = com.noirm.client.ClientPowers.points(entity.getId());
        state.hangWeight = approach(state.hangWeight, points != null && points[6] > 0 ? 1f : 0f, dt / 6f);
        state.kneelWeight = approach(state.kneelWeight, points != null && points[8] > 0 || com.noirm.client.clan.CagedBirdView.kneels(entity.getId()) ? 1f : 0f, dt / 9f);
        state.clutchWeight = approach(state.clutchWeight, com.noirm.client.clan.CagedBirdView.holdsHead(entity.getId()) ? 1f : 0f, dt / 5f);

        // Down, carried, or carrying a body (docs/WAVE_DOWNED_POLISH.md).
        com.noirm.client.DownedClient.Posture posture = com.noirm.client.DownedClient.posture(entity);
        state.downedWeight = approach(state.downedWeight, posture == com.noirm.client.DownedClient.Posture.DOWNED ? 1f : 0f, dt / POSTURE_FADE);
        state.carriedWeight = approach(state.carriedWeight, posture == com.noirm.client.DownedClient.Posture.CARRIED ? 1f : 0f, dt / POSTURE_FADE);
        state.carryingWeight = approach(state.carryingWeight, posture == com.noirm.client.DownedClient.Posture.CARRYING ? 1f : 0f, dt / POSTURE_FADE);
        if (posture == com.noirm.client.DownedClient.Posture.CARRIED) {
            state.carriedOnShoulders = entity.getVehicle() instanceof Player || entity.getVehicle() instanceof SparringNinja;
        }
        boolean lying = posture == com.noirm.client.DownedClient.Posture.DOWNED || posture == com.noirm.client.DownedClient.Posture.CARRIED;

        // Movement facts.
        double dx = entity.getX() - entity.xo, dz = entity.getZ() - entity.zo, dy = entity.getY() - entity.yo;
        state.speed = (float) Math.sqrt(dx * dx + dz * dz);
        state.procedural = !lying && !entity.isPassenger() && !entity.isFallFlying() && !entity.isSwimming() && !entity.isSleeping()
                && !entity.isAutoSpinAttack() && entity.getPose() != Pose.DYING && !entity.isInWater()
                && !(entity instanceof Player p && p.getAbilities().flying);
        boolean onGround = grounded(entity) || entity instanceof Player shownPlayer && SHOWN.containsKey(shownPlayer.getId());
        boolean ninja = com.noirm.movement.NinjaRun.running(entity); // they keep the pose from branch to branch
        boolean running = state.procedural && (onGround || ninja) && (entity.isSprinting() || state.speed > RUN_SPEED)
                && state.currentWeight < 0.5f && state.guardWeight < 0.5f;
        if (entity instanceof Player player) {
            String shown = SHOWN.get(player.getId());
            running |= shown != null && shown.startsWith("run");
            state.run = running ? own(player, com.noirm.creator.PlayerLook.Slot.RUN) : state.run;
        } else if (running && com.noirm.client.Likeness.of(entity) != null) {
            state.run = own(entity, com.noirm.creator.PlayerLook.Slot.RUN);
        }
        state.runWeight = approach(state.runWeight, running ? 1f : 0f, dt / RUN_FADE);
        if (onGround) {
            if (!state.wasOnGround && state.airTicks > 3 && !first) {
                state.landStart = time;
                state.landStrength = Mth.clamp(state.fallSpeed / 0.7f, 0.25f, 1f);
            }
            state.airTicks = 0;
        } else if (dt > 0) {
            state.airTicks++;
            state.fallSpeed = (float) Math.max(0, -dy);
        }
        state.wasOnGround = onGround;
        state.airWeight = approach(state.airWeight, state.procedural && !onGround && state.airTicks > 2 ? 1f : 0f, dt / AIR_FADE);
        state.rising = approach(state.rising, dy > 0.02 ? 1f : 0f, dt / 4f);

        boolean centred = com.noirm.client.rinnegan.CentreView.in(entity) && !lying && !entity.isPassenger();
        state.centre = approach(state.centre, centred ? 1f : 0f, dt / 7f);
        if (state.centre > 0f && dt > 0f) {
            float by = entity.yBodyRot * Mth.DEG_TO_RAD, ease = Math.min(1f, dt * 0.16f);
            state.drift += (Mth.clamp((float) (-dx * Mth.sin(by) + dz * Mth.cos(by)) / 0.45f, -1f, 1f) - state.drift) * ease;
            state.slip += (Mth.clamp((float) (dx * Mth.cos(by) + dz * Mth.sin(by)) / 0.4f, -1f, 1f) - state.slip) * ease;
            state.climb += (Mth.clamp((float) dy / 0.4f, -1f, 1f) - state.climb) * ease;
        }

        // A new hit: flinch away from where it came from, and hold still a moment (hit-stop).
        if (entity.hurtTime > state.lastHurtTime && entity.hurtTime >= 8) {
            state.flinchStart = time;
            float rel = (entity.getHurtDir() - 90f) * Mth.DEG_TO_RAD; // 0 = from the front
            state.flinchFront = Mth.cos(rel);
            state.flinchSide = Mth.sin(rel);
            state.freezeUntil = Math.max(state.freezeUntil, time + 2f);
            state.flinchStrength = 0.5f;
        }
        state.lastHurtTime = entity.hurtTime;
        // Hit reactions by strength: the health a hit took (synced a moment before or after the hurt
        // flash) sizes the reaction: a jab snaps the head, a heavy blow buckles the knees and
        // shoves the body back a step, with a longer hit-stop.
        float health = entity.getHealth();
        if (!Float.isNaN(state.lastHealth) && health < state.lastHealth && time - state.flinchStart < 3f) {
            float lost = (state.lastHealth - health) / Math.max(1f, Math.min(entity.getMaxHealth(), 40f)) * 20f;
            float strength = Mth.clamp(0.5f + lost / 8f, 0.5f, 1.6f);
            if (strength > state.flinchStrength) {
                state.flinchStrength = strength;
                state.freezeUntil = Math.max(state.freezeUntil, state.flinchStart + 1f + strength * 1.5f);
            }
        }
        state.lastHealth = health;

        // Lean into turns.
        float yaw = entity.yBodyRot;
        if (!Float.isNaN(state.lastBodyYaw) && dt > 0) {
            float rate = Mth.wrapDegrees(yaw - state.lastBodyYaw) / dt;
            float target = Mth.clamp(-rate * 0.012f, -0.35f, 0.35f) * Mth.clamp(state.speed * 5f, 0f, 1f);
            state.lean += (target - state.lean) * Math.min(1f, dt * 0.25f);
        }
        state.lastBodyYaw = yaw;

        // The whole-body transform: the layers' body bone, plus bob, landing, flinch push and lean.
        SkeletonPose body = state.bodyTarget;
        body.clear();
        if (state.stance != null && state.stanceWeight > 0f) {
            float still = state.stanceWeight * (1f - state.runWeight) * (1f - Mth.clamp(limbAmount * 2f, 0f, 1f)) * (1f - state.airWeight);
            SkeletonPose stanceBody = state.scratch;
            stanceBody.clear();
            for (int c = 0; c < SkeletonPose.CHANNELS; c++) {
                if (state.stanceLegs.isSet(Bone.BODY, c)) {
                    stanceBody.set(Bone.BODY, c, state.stanceLegs.get(Bone.BODY, c));
                }
            }
            body.blend(stanceBody, still);
        }
        if (state.centre > 0f) {
            float w = state.centre * (1f - state.currentWeight * 0.85f), t = time * 0.085f;
            add(body, Bone.BODY, SkeletonPose.RX, w * CentrePose.lean(state.drift));
            add(body, Bone.BODY, SkeletonPose.RZ, w * CentrePose.roll(state.slip));
            add(body, Bone.BODY, SkeletonPose.PY, w * (0.05f * Mth.sin(t) - 0.02f));
        }
        composeLayers(state, body);
        float bob = state.procedural && onGround ? gaitBob(limbSwing, limbAmount, state.runWeight) : 0f;
        add(body, Bone.BODY, SkeletonPose.PY, bob - landingDip(state, time) - stanceDip(state, limbAmount));
        float flinch = flinchEnvelope(state, time);
        add(body, Bone.BODY, SkeletonPose.PZ, 0.07f * state.flinchFront * flinch * state.flinchStrength * state.flinchStrength);
        add(body, Bone.BODY, SkeletonPose.PY, -0.06f * Math.max(0f, state.flinchStrength - 0.9f) * flinch);
        add(body, Bone.BODY, SkeletonPose.RZ, state.lean);
        state.pelvis += (state.pelvisTarget - state.pelvis) * Math.min(1f, dt * 0.5f);
        add(body, Bone.BODY, SkeletonPose.PY, -state.pelvis / 16f);
        body.blend(DOWNED_BODY, state.downedWeight);
        body.blend(state.carriedOnShoulders ? CARRIED_ON_SHOULDERS : CARRIED_ON_BACK, state.carriedWeight);
        smoothBody(state, body, dt);
        // An exercise is drawn exactly as it was made: nothing smooths it, or hands would slide on the ground (docs/WAVE_TRAINING.md).
        float gym = com.noirm.client.workout.GymView.sample(entity, state.gymPose);
        state.gym = gym;
        if (gym > 0f && state.gymPose.isSet(Bone.BODY, SkeletonPose.PY)) { // carrying leaves the walk alone
            state.scratch.clear();
            for (int c = 0; c < SkeletonPose.CHANNELS; c++) {
                state.scratch.set(Bone.BODY, c, state.gymPose.get(Bone.BODY, c));
            }
            state.bodyOut.blend(state.scratch, gym);
        }
    }

    private static void smoothBody(State state, SkeletonPose body, float dt) {
        state.bodyOut.clear();
        float[] k = SPRING[Bone.BODY.ordinal()];
        float seconds = dt / 20f;
        int steps = Math.max(1, (int) Math.ceil(seconds / (1f / 120f)));
        for (int c = 0; c < SkeletonPose.CHANNELS; c++) {
            int i = Bone.BODY.ordinal() * SkeletonPose.CHANNELS + c;
            float target = body.isSet(Bone.BODY, c) ? body.get(Bone.BODY, c) : 0f;
            float value;
            if (dt <= 0f || dt > 10f) {
                state.springY[i] = target;
                state.springX[i] = target;
                state.springV[i] = 0f;
                value = target;
            } else {
                value = state.step(i, target, isAngle(c), k, seconds, steps, seconds / steps);
                if (state.pin > 0f) {
                    value = state.pinTo(i, value, target, isAngle(c), state.pin);
                }
            }
            if (Math.abs(value) > 1.0e-5f || body.isSet(Bone.BODY, c)) {
                state.bodyOut.set(Bone.BODY, c, value);
            }
        }
    }

    // ------------------------------------------------------------ composing the parts

    private static void compose(LivingEntity entity, HumanoidModel<?> model, State state, SkeletonPose pose, float limbSwing, float limbAmount) {
        float time = state.lastTime;
        boolean armsFree = model.rightArmPose == HumanoidModel.ArmPose.EMPTY || model.rightArmPose == HumanoidModel.ArmPose.ITEM;
        armsFree &= model.leftArmPose == HumanoidModel.ArmPose.EMPTY || model.leftArmPose == HumanoidModel.ArmPose.ITEM;
        armsFree &= !entity.isUsingItem() && model.attackTime <= 0f;
        if (state.procedural && !model.crouching) {
            gait(pose, limbSwing, limbAmount, armsFree, state.runWeight);
            if (state.runWeight > 0f) {
                run(pose, state.run, state.runWeight, limbSwing, limbAmount, armsFree);
            }
        }
        if (state.airWeight > 0f) {
            air(pose, state.airWeight, state.rising, armsFree && !(state.runWeight > 0.5f && com.noirm.movement.NinjaRun.running(entity)));
        }
        float land = landingKnees(state, time);
        if (land > 0f) {
            kneel(pose, land);
        }
        // A weapon at rest: a great one lies on the shoulder, a long shaft stands upright; the rest hang from the arm (Drawing turns their tips down).
        com.noirm.wear.Carry.Way held = armsFree ? com.noirm.wear.Carry.way(com.noirm.client.wear.Drawing.shown(entity, entity.getMainHandItem())) : null;
        boolean loose = held != null && state.stanceWeight <= 0f && state.currentWeight <= 0f && state.runWeight < 0.5f && state.downedWeight <= 0f;
        state.loose = approach(state.loose, loose ? 1f : 0f, 0.12f * Mth.clamp(time - state.looseAt, 0f, 3f));
        state.looseAt = time;
        if (held != null && held.big() && state.loose > 0f) {
            boolean pole = held.butt() > 0.8f, right = entity.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
            Bone arm = right ? Bone.RIGHT_ARM : Bone.LEFT_ARM;
            float sway = Mth.cos(limbSwing * 0.6662f) * Math.min(1f, limbAmount) * 0.07f + Mth.sin(time * 0.06f) * 0.015f, k = Mth.sin(state.loose * Mth.HALF_PI);
            SkeletonPose rest = state.scratch;
            rest.clear();
            rest.set(arm, SkeletonPose.RX, (pole ? -0.15f : -0.62f) + sway);
            rest.set(arm, SkeletonPose.RY, 0f);
            rest.set(arm, SkeletonPose.RZ, (right ? 1f : -1f) * (pole ? 0.2f : 0.1f));
            rest.set(arm, SkeletonPose.BEND, (pole ? 1.42f : 2.02f) - sway * 0.5f);
            pose.blend(rest, k);
        }
        // Stance: the upper body always; the legs only while standing still.
        if (state.stance != null && state.stanceWeight > 0f) {
            float w = state.stanceWeight * (1f - state.guardWeight) * (1f - state.runWeight);
            if (armsFree) {
                pose.blend(state.stanceUpper, w);
            } else { // using an item: the torso still sets itself, the arms do what the item needs
                SkeletonPose torso = state.scratch;
                torso.clear();
                for (int c = 0; c < SkeletonPose.CHANNELS; c++) {
                    if (state.stanceUpper.isSet(Bone.TORSO, c)) {
                        torso.set(Bone.TORSO, c, state.stanceUpper.get(Bone.TORSO, c));
                    }
                }
                pose.blend(torso, w);
            }
            float still = w * (1f - Mth.clamp(limbAmount * 2f, 0f, 1f)) * (1f - state.airWeight);
            if (still > 0f) {
                if (state.stanceHasLegs) {
                    SkeletonPose legs = state.scratch;
                    legs.clear();
                    legs.copyFrom(state.stanceLegs);
                    legs.clear(Bone.BODY);
                    pose.blend(legs, still);
                } else {
                    stanceLegs(pose, still);
                }
            }
        }
        if (state.centre > 0f) {
            SkeletonPose hangs = state.scratch;
            hangs.clear();
            CentrePose.pose(hangs, state.drift, state.slip, state.climb, time, armsFree, com.noirm.client.rinnegan.CentreView.jets(entity));
            pose.blend(hangs, state.centre);
        }
        composeLayers(state, pose);
        float flinch = flinchEnvelope(state, time);
        if (flinch > 0f) {
            flinch(pose, flinch, state.flinchFront, state.flinchSide, state.flinchStrength);
        }
        // Down, carried, carrying: over everything else.
        if (state.downedWeight > 0f) {
            SkeletonPose crawl = state.scratch;
            crawl.clear();
            crawlParts(crawl, limbSwing, limbAmount, time);
            pose.blend(crawl, state.downedWeight);
        }
        pose.blend(CARRIED_PARTS, state.carriedWeight);
        pose.blend(CARRYING_PARTS, state.carryingWeight);
        // The head keeps looking ahead while the torso twists.
        add(pose, Bone.HEAD, SkeletonPose.RY, -HEAD_STABILISE * pose.get(Bone.TORSO, SkeletonPose.RY));
    }

    /** How much {@code entity} is lying down (downed or carried) right now: renderers drop vanilla's swim tilt. */
    public static float lyingWeight(LivingEntity entity) {
        State state = STATES.get(entity);
        return state == null ? 0f : Math.max(state.downedWeight, state.carriedWeight);
    }

    /** The keyframed layers (stance excluded): moves, guard, old wind-ups, stagger. */
    private static void composeLayers(State state, SkeletonPose pose) {
        if (state.previous != null) {
            pose.blend(state.previousPose, state.previousWeight);
        }
        // A guard coming down for a move (the move started as it came down, or after) fades out under the move, so the
        // move (a Redirect out of the guard) plays as written as soon as it has faded in. Any other guard draws over
        // the move: one going up in a move's recovery, or one let go while a move started before it is still playing
        // (it fades out where it was drawn, on top, so its share never jumps from one layer to the other).
        // (a move may reach the client a tick or two before the guard's drop: that still counts as started with it)
        boolean under = !state.guardUp && state.current != null && state.current.start >= state.guardDownAt - GUARD_DROP_SLACK;
        if (under) {
            pose.blend(state.guard != null ? state.guardPose : GUARD, state.guardWeight);
        }
        if (state.current != null) {
            pose.blend(state.currentPose, state.currentWeight);
        }
        if (!under) {
            pose.blend(state.guard != null ? state.guardPose : GUARD, state.guardWeight);
        }
        pose.blend(state.legacy, state.legacyWeight);
        pose.blend(STAGGER, state.current != null && state.current.held ? state.staggerWeight * (1f - state.currentWeight) : state.staggerWeight);
        pose.blend(ARMS_HANG, state.hangWeight);
        pose.blend(KNEELING, state.kneelWeight);
        pose.blend(HOLDS_HEAD, state.clutchWeight);
    }

    // ------------------------------------------------------------ procedural layers

    /** Our walk: strides with knees, arms with elbows, shoulders countering the hips. */
    static void gait(SkeletonPose p, float limbSwing, float limbAmount, boolean arms, float run) {
        float a = Mth.clamp(limbAmount, 0f, 1f);
        float phase = limbSwing * 0.6662f;
        float c = Mth.cos(phase), s = Mth.sin(phase);
        float stride = 1.15f + 0.35f * run;
        p.set(Bone.RIGHT_LEG, SkeletonPose.RX, c * stride * a);
        p.set(Bone.LEFT_LEG, SkeletonPose.RX, -c * stride * a);
        float lift = 1.0f + 0.7f * run;
        p.set(Bone.RIGHT_LEG, SkeletonPose.BEND, 0.08f + a * (0.15f + lift * Math.max(0f, s)));
        p.set(Bone.LEFT_LEG, SkeletonPose.BEND, 0.08f + a * (0.15f + lift * Math.max(0f, -s)));
        if (arms) {
            p.set(Bone.RIGHT_ARM, SkeletonPose.RX, p.get(Bone.RIGHT_ARM, SkeletonPose.RX) * (1f - a) - c * 0.85f * a);
            p.set(Bone.LEFT_ARM, SkeletonPose.RX, p.get(Bone.LEFT_ARM, SkeletonPose.RX) * (1f - a) + c * 0.85f * a);
            p.set(Bone.RIGHT_ARM, SkeletonPose.BEND, 0.15f + a * (0.2f + 0.55f * Math.max(0f, c)));
            p.set(Bone.LEFT_ARM, SkeletonPose.BEND, 0.15f + a * (0.2f + 0.55f * Math.max(0f, -c)));
        } else {
            p.set(Bone.RIGHT_ARM, SkeletonPose.BEND, 0.15f);
            p.set(Bone.LEFT_ARM, SkeletonPose.BEND, 0.15f);
        }
        p.set(Bone.TORSO, SkeletonPose.RY, p.get(Bone.TORSO, SkeletonPose.RY) - c * 0.12f * a);
        p.set(Bone.TORSO, SkeletonPose.RX, p.get(Bone.TORSO, SkeletonPose.RX) + 0.06f * a);
        p.set(Bone.TORSO, SkeletonPose.BEND, 0.03f + 0.05f * a);
    }

    /** The body's bob through the stride (blocks): lowest with the legs apart, highest as they pass. */
    static float gaitBob(float limbSwing, float limbAmount, float run) {
        float a = Mth.clamp(limbAmount, 0f, 1f);
        float c = Math.abs(Mth.cos(limbSwing * 0.6662f));
        return a * (0.035f + 0.03f * run) * (0.5f - c);
    }

    /** How a player runs. All of them are as fast as each other. */
    static void run(SkeletonPose p, String how, float w, float limbSwing, float limbAmount, boolean arms) {
        if (how.equals("swept")) {
            ninjaRun(p, w, arms);
            return;
        }
        float a = Mth.clamp(limbAmount, 0f, 1f);
        float c = Mth.cos(limbSwing * 0.6662f) * a, s = Mth.sin(limbSwing * 0.6662f) * a;
        SkeletonPose run = new SkeletonPose();
        float lean = switch (how) {
            case "strides" -> 0.3f;
            case "low" -> 0.98f;
            case "sleeves" -> 0.4f;
            default -> 0.62f;
        };
        run.set(Bone.TORSO, SkeletonPose.RX, lean);
        run.set(Bone.TORSO, SkeletonPose.BEND, how.equals("low") ? 0.34f : 0.16f);
        run.set(Bone.TORSO, SkeletonPose.RY, how.equals("strides") ? -c * 0.26f : p.get(Bone.TORSO, SkeletonPose.RY) * 0.4f);
        run.set(Bone.HEAD, SkeletonPose.RX, p.get(Bone.HEAD, SkeletonPose.RX) - lean * 0.88f);
        if (how.equals("strides") || how.equals("low")) { // the legs reach further, or stay folded under
            float reach = how.equals("low") ? 1.3f : 1.85f;
            float fold = how.equals("low") ? 0.55f : 0.12f;
            run.set(Bone.RIGHT_LEG, SkeletonPose.RX, c * reach - (how.equals("low") ? 0.3f : 0f));
            run.set(Bone.LEFT_LEG, SkeletonPose.RX, -c * reach - (how.equals("low") ? 0.3f : 0f));
            run.set(Bone.RIGHT_LEG, SkeletonPose.BEND, fold + 1.75f * Math.max(0f, s));
            run.set(Bone.LEFT_LEG, SkeletonPose.BEND, fold + 1.75f * Math.max(0f, -s));
        }
        if (arms) {
            switch (how) {
                case "one_back" -> { // one arm back, the other held in front of the chest
                    arm(run, Bone.RIGHT_ARM, 1.35f, 0f, 0.2f, 0.08f);
                    arm(run, Bone.LEFT_ARM, -0.95f + c * 0.1f, 0.55f, 0f, 1.35f);
                }
                case "strides" -> { // a sprinter's: elbows bent, fists driving
                    arm(run, Bone.RIGHT_ARM, -c * 1.25f - 0.1f, -0.12f, 0.05f, 1.5f);
                    arm(run, Bone.LEFT_ARM, c * 1.25f - 0.1f, 0.12f, -0.05f, 1.5f);
                }
                case "low" -> { // close to the ground, arms out like wings
                    arm(run, Bone.RIGHT_ARM, 1.15f, 0f, 0.75f, 0.3f);
                    arm(run, Bone.LEFT_ARM, 1.15f, 0f, -0.75f, 0.3f);
                }
                default -> { // hands in the sleeves
                    arm(run, Bone.RIGHT_ARM, -0.62f + s * 0.05f, -0.62f, 0f, 1.45f);
                    arm(run, Bone.LEFT_ARM, -0.52f + s * 0.05f, 0.62f, 0f, 1.45f);
                }
            }
        }
        p.blend(run, w);
    }

    /** The ninja run: chest leaning in, head up, arms swept straight back. */
    static void ninjaRun(SkeletonPose p, float w, boolean arms) {
        SkeletonPose run = new SkeletonPose();
        run.set(Bone.TORSO, SkeletonPose.RX, 0.68f); // the rebuild: a deeper lean (was 0.55)
        run.set(Bone.TORSO, SkeletonPose.BEND, 0.22f);
        run.set(Bone.TORSO, SkeletonPose.RY, p.get(Bone.TORSO, SkeletonPose.RY) * 0.4f);
        run.set(Bone.HEAD, SkeletonPose.RX, p.get(Bone.HEAD, SkeletonPose.RX) - 0.6f);
        if (arms) {
            run.set(Bone.RIGHT_ARM, SkeletonPose.RX, 1.4f); // swept further back (was 1.25)
            run.set(Bone.LEFT_ARM, SkeletonPose.RX, 1.4f);
            run.set(Bone.RIGHT_ARM, SkeletonPose.RY, 0f);
            run.set(Bone.LEFT_ARM, SkeletonPose.RY, 0f);
            run.set(Bone.RIGHT_ARM, SkeletonPose.RZ, 0.22f);
            run.set(Bone.LEFT_ARM, SkeletonPose.RZ, -0.22f);
            run.set(Bone.RIGHT_ARM, SkeletonPose.BEND, 0.08f);
            run.set(Bone.LEFT_ARM, SkeletonPose.BEND, 0.08f);
        }
        p.blend(run, w);
    }

    /** In the air: knees tuck on the way up; on the way down the legs reach and the arms balance. */
    static void air(SkeletonPose p, float w, float rising, boolean arms) {
        SkeletonPose air = new SkeletonPose();
        float up = rising, down = 1f - rising;
        air.set(Bone.RIGHT_LEG, SkeletonPose.RX, -0.55f * up - 0.25f * down);
        air.set(Bone.LEFT_LEG, SkeletonPose.RX, 0.05f * up + 0.2f * down);
        air.set(Bone.RIGHT_LEG, SkeletonPose.BEND, 1.35f * up + 0.45f * down);
        air.set(Bone.LEFT_LEG, SkeletonPose.BEND, 0.9f * up + 0.3f * down);
        air.set(Bone.TORSO, SkeletonPose.BEND, 0.12f * up);
        if (arms) {
            air.set(Bone.RIGHT_ARM, SkeletonPose.RX, -0.35f * up - 0.5f * down);
            air.set(Bone.LEFT_ARM, SkeletonPose.RX, -0.2f * up - 0.5f * down);
            air.set(Bone.RIGHT_ARM, SkeletonPose.RZ, 0.35f * up + 0.7f * down);
            air.set(Bone.LEFT_ARM, SkeletonPose.RZ, -0.35f * up - 0.7f * down);
            air.set(Bone.RIGHT_ARM, SkeletonPose.BEND, 0.6f * up + 0.25f * down);
            air.set(Bone.LEFT_ARM, SkeletonPose.BEND, 0.6f * up + 0.25f * down);
        }
        p.blend(air, w);
    }

    /** Fighting stance legs: lead foot forward, rear foot back and out, knees soft. */
    static void stanceLegs(SkeletonPose p, float w) {
        SkeletonPose legs = new SkeletonPose();
        legs.set(Bone.LEFT_LEG, SkeletonPose.RX, -0.32f);
        legs.set(Bone.RIGHT_LEG, SkeletonPose.RX, 0.28f);
        legs.set(Bone.LEFT_LEG, SkeletonPose.RZ, -0.06f);
        legs.set(Bone.RIGHT_LEG, SkeletonPose.RZ, 0.14f);
        legs.set(Bone.LEFT_LEG, SkeletonPose.BEND, 0.5f);
        legs.set(Bone.RIGHT_LEG, SkeletonPose.BEND, 0.42f);
        p.blend(legs, w);
    }

    /** Sinks into the knees by {@code k} (radians of knee bend), feet staying on the ground. */
    static void kneel(SkeletonPose p, float k) {
        add(p, Bone.RIGHT_LEG, SkeletonPose.RX, -0.5f * k);
        add(p, Bone.LEFT_LEG, SkeletonPose.RX, -0.5f * k);
        add(p, Bone.RIGHT_LEG, SkeletonPose.BEND, k);
        add(p, Bone.LEFT_LEG, SkeletonPose.BEND, k);
        add(p, Bone.TORSO, SkeletonPose.RX, 0.25f * k);
        add(p, Bone.RIGHT_ARM, SkeletonPose.BEND, 0.3f * k);
        add(p, Bone.LEFT_ARM, SkeletonPose.BEND, 0.3f * k);
    }

    /** How far the body drops (blocks) when the knees bend by {@code k}: two 6-pixel segments. */
    static float dropFor(float k) {
        return 12f * (1f - Mth.cos(k * 0.5f)) / 16f;
    }

    private static float landingKnees(State state, float time) {
        float t = time - state.landStart;
        if (t < 0f || t > LAND_TICKS) {
            return 0f;
        }
        float e = t < 1.5f ? t / 1.5f : 1f - (t - 1.5f) / (LAND_TICKS - 1.5f);
        return 1.3f * state.landStrength * Math.max(0f, e);
    }

    private static float landingDip(State state, float time) {
        return dropFor(landingKnees(state, time));
    }

    private static float stanceDip(State state, float limbAmount) {
        float still = state.stanceWeight * (1f - state.runWeight) * (1f - Mth.clamp(limbAmount * 2f, 0f, 1f)) * (1f - state.airWeight);
        return state.stanceHasLegs ? 0f : dropFor(0.45f) * still;
    }

    private static float flinchEnvelope(State state, float time) {
        float t = time - state.flinchStart;
        float length = FLINCH_TICKS * (0.6f + 0.45f * state.flinchStrength);
        if (t < 0f || t > length) {
            return 0f;
        }
        return t < 1f ? t : Math.max(0f, 1f - (t - 1f) / (length - 1f));
    }

    /**
     * Thrown back from a hit: chest and head snap away from it, arms fly loose, knees give.
     * {@code strength} (0.5–1.6) scales it: light hits mostly move the head, heavy ones the whole body.
     */
    static void flinch(SkeletonPose p, float e, float front, float side, float strength) {
        float head = e * (0.7f + 0.3f * strength);
        float knees = Math.max(0f, strength - 0.6f) * 0.9f * e;
        e *= strength;
        add(p, Bone.TORSO, SkeletonPose.RX, -0.45f * front * e);
        add(p, Bone.TORSO, SkeletonPose.RZ, -0.3f * side * e);
        add(p, Bone.TORSO, SkeletonPose.RY, 0.35f * side * e);
        add(p, Bone.TORSO, SkeletonPose.BEND, 0.15f * e);
        add(p, Bone.HEAD, SkeletonPose.RX, -0.5f * front * head);
        add(p, Bone.HEAD, SkeletonPose.RZ, -0.3f * side * head);
        add(p, Bone.RIGHT_ARM, SkeletonPose.RX, 0.35f * e);
        add(p, Bone.LEFT_ARM, SkeletonPose.RX, 0.35f * e);
        add(p, Bone.RIGHT_ARM, SkeletonPose.RZ, 0.3f * e);
        add(p, Bone.LEFT_ARM, SkeletonPose.RZ, -0.3f * e);
        add(p, Bone.RIGHT_ARM, SkeletonPose.BEND, 0.4f * e);
        add(p, Bone.LEFT_ARM, SkeletonPose.BEND, 0.4f * e);
        add(p, Bone.RIGHT_LEG, SkeletonPose.BEND, 0.15f * e + knees);
        add(p, Bone.LEFT_LEG, SkeletonPose.BEND, 0.15f * e + knees);
    }

    // ------------------------------------------------------------ footwork: feet stay on the ground

    /** Feet within this many pixels of the ground count as standing on it. */
    static final float PLANT_REACH = 2.5f;
    /** Thigh and shin length (pixels). */
    static final float SEGMENT = 6f;

    /** On the ground? A body somebody switched off (someone waiting for you to answer) never finds out by itself: see what is under it. */
    private static boolean grounded(LivingEntity entity) {
        return entity.onGround() || entity instanceof net.minecraft.world.entity.Mob mob && mob.isNoAi()
                && !entity.level().noCollision(entity, entity.getBoundingBox().move(0, -0.1, 0));
    }

    /**
     * Keeps standing feet on the ground (two-bone IK). The animation decides where each foot goes
     * across the ground; this only makes sure a foot that should be down really is: when the body
     * lunges, dips or rises, the hips and knees bend to keep the soles planted instead of the feet
     * sliding along, sinking into the floor or floating. Feet the animation lifts (kicks, knees)
     * are left alone. Off while airborne, swimming, riding or flipping.
     */
    static void plantFeet(LivingEntity entity, State state, SkeletonPose pose, float limbAmount) {
        if (!state.procedural || !grounded(entity) || state.airWeight > 0.5f) {
            state.anchored[0] = state.anchored[1] = false;
            return;
        }
        if (state.current != null && "wake_ledge".equals(state.current.id)) {
            return; // sat on an edge: there is no ground under these feet
        }
        SkeletonPose body = state.bodyOut;
        float bx = body.get(Bone.BODY, SkeletonPose.RX), by = body.get(Bone.BODY, SkeletonPose.RY), bz = body.get(Bone.BODY, SkeletonPose.RZ);
        if (Math.abs(bx) > 0.25f || Math.abs(bz) > 0.25f || Math.abs(by) > 0.35f) {
            return; // spinning or flipping: the whole body leaves the ground's frame
        }
        float walking = Mth.clamp(limbAmount * 2f, 0f, 1f);
        if (walking > 0.2f) {
            state.anchored[0] = state.anchored[1] = false; // walking feet go where the gait puts them
        }
        float weight = Math.max(state.currentWeight, Math.max(state.stanceWeight, state.guardWeight) * (1f - walking));
        weight = Math.max(weight, 1f - walking) * (1f - state.airWeight);
        if (weight <= 0.01f) {
            return;
        }
        // The body bone's offset in model space (pixels; model Y points down, X is mirrored).
        float ox = -body.get(Bone.BODY, SkeletonPose.PX) * 16f;
        float oy = -body.get(Bone.BODY, SkeletonPose.PY) * 16f;
        float oz = body.get(Bone.BODY, SkeletonPose.PZ) * 16f;
        float shortR = plantLeg(state, 0, pose, Bone.RIGHT_LEG, Rig.REST[Bone.RIGHT_LEG.ordinal()], ox, oy, oz, weight);
        float shortL = plantLeg(state, 1, pose, Bone.LEFT_LEG, Rig.REST[Bone.LEFT_LEG.ordinal()], ox, oy, oz, weight);
        // A wide stance the legs can't reach: lower the hips next frame instead of letting a foot hover.
        state.pelvisTarget = Math.min(MAX_PELVIS_DROP, Math.max(shortR, shortL) * weight);
    }

    /** How far (pixels) the hips may sink to keep both feet down. */
    static final float MAX_PELVIS_DROP = 4.5f; // the rebuild's wider, lower stances (was 3)

    /** Plants one leg; returns how many pixels short of the ground it still is (0 if it reached). */
    /**
     * A planted foot stays where it stands (its anchor) until the animation moves it clearly
     * elsewhere: then it steps there quickly. So a lunge drives the body over a fixed front foot
     * and stretches the rear leg, instead of sliding both feet along.
     */
    static final float STEP_DISTANCE = 2.5f;
    /** How quickly a stepping foot reaches its new spot (fraction per tick). */
    static final float STEP_SPEED = 0.55f;

    private static float plantLeg(State state, int side, SkeletonPose pose, Bone leg, float[] rest, float ox, float oy, float oz, float weight) {
        if (Math.abs(pose.get(leg, SkeletonPose.RY)) > 0.3f) {
            return 0f;
        }
        float x = pose.get(leg, SkeletonPose.RX), z = pose.get(leg, SkeletonPose.RZ), b = pose.get(leg, SkeletonPose.BEND);
        float hx = rest[0] + pose.get(leg, SkeletonPose.PX), hy = rest[1] + pose.get(leg, SkeletonPose.PY), hz = rest[2] + pose.get(leg, SkeletonPose.PZ);
        // Where the animation puts the sole (leg plane, then the sideways swing).
        float ly = SEGMENT * (Mth.cos(x) + Mth.cos(x + b));
        float lz = SEGMENT * (Mth.sin(x) + Mth.sin(x + b));
        float fx = hx - ly * Mth.sin(z), fy = hy + ly * Mth.cos(z), fz = hz + lz;
        float ground = 24f;
        if (fy + oy < ground - PLANT_REACH) {
            state.anchored[side] = false;
            return 0f; // lifted on purpose (a kick, a knee)
        }
        // Where the animation wants the foot, on the ground (body-offset-free coordinates)…
        float wx = fx + ox, wz = fz + oz;
        int a = side * 2;
        if (!state.anchored[side]) {
            state.anchor[a] = wx;
            state.anchor[a + 1] = wz;
            state.anchored[side] = true;
        } else {
            float dx = wx - state.anchor[a], dz = wz - state.anchor[a + 1];
            if (dx * dx + dz * dz > STEP_DISTANCE * STEP_DISTANCE) { // …a real step: move there
                float k = Math.min(1f, state.partsDt * STEP_SPEED);
                state.anchor[a] += dx * k;
                state.anchor[a + 1] += dz * k;
            }
        }
        // …and where it actually stands: on its anchor, back in model space.
        float tx = state.anchor[a] - ox, ty = ground - oy, tz = state.anchor[a + 1] - oz;
        float vx = tx - hx, vy = ty - hy, vz = tz - hz;
        float d = Mth.sqrt(vx * vx + vy * vy + vz * vz);
        if (d < 1.0e-3f) {
            return 0f;
        }
        float reach = Mth.clamp(d, 3f, 2 * SEGMENT - 0.05f);
        float bend = 2f * (float) Math.acos(reach / (2 * SEGMENT));
        float ux = vx / d, uy = vy / d, uz = vz / d;
        float pitch = (float) Math.asin(Mth.clamp(uz, -1f, 1f));
        float roll = (float) Math.atan2(-ux, uy);
        float newX = pitch - bend / 2f;
        pose.set(leg, SkeletonPose.RX, x + (newX - x) * weight);
        pose.set(leg, SkeletonPose.RZ, z + (roll - z) * weight);
        pose.set(leg, SkeletonPose.BEND, b + (bend - b) * weight);
        float horizontal = vx * vx + vz * vz, full = 2 * SEGMENT - 0.05f;
        float maxDown = horizontal >= full * full ? 0f : Mth.sqrt(full * full - horizontal);
        return Math.max(0f, vy - maxDown);
    }

    static void add(SkeletonPose p, Bone bone, int channel, float delta) {
        p.set(bone, channel, (p.isSet(bone, channel) ? p.get(bone, channel) : 0f) + delta);
    }

    private static float approach(float value, float target, float step) {
        return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
    }

    // ------------------------------------------------------------ fixed poses

    /** Both forearms up in front of the face, elbows tucked, knees soft. */
    private static SkeletonPose guardPose() {
        SkeletonPose p = new SkeletonPose();
        arm(p, Bone.RIGHT_ARM, -1.15f, -0.5f, 0.1f, 1.9f);
        arm(p, Bone.LEFT_ARM, -1.2f, 0.5f, -0.1f, 1.95f);
        p.set(Bone.TORSO, SkeletonPose.RX, 0.12f);
        p.set(Bone.TORSO, SkeletonPose.BEND, 0.18f);
        p.set(Bone.HEAD, SkeletonPose.RX, 0.25f);
        p.set(Bone.RIGHT_LEG, SkeletonPose.BEND, 0.5f);
        p.set(Bone.LEFT_LEG, SkeletonPose.BEND, 0.5f);
        p.set(Bone.RIGHT_LEG, SkeletonPose.RX, 0.1f);
        p.set(Bone.LEFT_LEG, SkeletonPose.RX, -0.35f);
        return p;
    }

    /** Guard broken: head down, chest folded, arms loose, knees buckling. */
    private static SkeletonPose staggerPose() {
        SkeletonPose p = new SkeletonPose();
        p.set(Bone.HEAD, SkeletonPose.RX, 0.55f);
        p.set(Bone.TORSO, SkeletonPose.RX, 0.25f);
        p.set(Bone.TORSO, SkeletonPose.BEND, 0.4f);
        arm(p, Bone.RIGHT_ARM, 0.35f, 0f, 0.2f, 0.5f);
        arm(p, Bone.LEFT_ARM, 0.35f, 0f, -0.2f, 0.5f);
        p.set(Bone.RIGHT_LEG, SkeletonPose.BEND, 0.55f);
        p.set(Bone.LEFT_LEG, SkeletonPose.BEND, 0.4f);
        return p;
    }

    /** Arms that don't answer: straight down, a little forward of the body, the shoulders gone with them. */
    private static SkeletonPose armsHang() {
        SkeletonPose p = new SkeletonPose();
        arm(p, Bone.RIGHT_ARM, 0.06f, 0f, 0.05f, 0.1f);
        arm(p, Bone.LEFT_ARM, 0.06f, 0f, -0.05f, 0.1f);
        p.set(Bone.TORSO, SkeletonPose.BEND, 0.2f);
        return p;
    }

    /** Both hands pressed to the forehead, bent over them (the caged bird). */
    private static SkeletonPose holdsHead() {
        SkeletonPose p = new SkeletonPose();
        p.set(Bone.TORSO, SkeletonPose.RX, 0.42f);
        p.set(Bone.TORSO, SkeletonPose.BEND, 0.5f);
        p.set(Bone.HEAD, SkeletonPose.RX, 0.95f);
        arm(p, Bone.RIGHT_ARM, -1.75f, -0.5f, 0.1f, 2.15f);
        arm(p, Bone.LEFT_ARM, -1.75f, 0.5f, -0.1f, 2.15f);
        return p;
    }

    /** On both knees, the head down, the arms hanging: the chakra is going out of them. */
    private static SkeletonPose kneeling() {
        SkeletonPose p = new SkeletonPose();
        p.set(Bone.BODY, SkeletonPose.PY, -0.36f);
        p.set(Bone.BODY, SkeletonPose.PZ, 0f);
        p.set(Bone.TORSO, SkeletonPose.RX, 0.16f);
        p.set(Bone.TORSO, SkeletonPose.RY, 0f);
        p.set(Bone.TORSO, SkeletonPose.BEND, 0.34f);
        p.set(Bone.HEAD, SkeletonPose.RX, 0.75f);
        p.set(Bone.HEAD, SkeletonPose.RY, 0f);
        arm(p, Bone.RIGHT_ARM, -0.42f, 0f, 0.06f, 0.12f);
        arm(p, Bone.LEFT_ARM, -0.42f, 0f, -0.06f, 0.12f);
        p.set(Bone.RIGHT_LEG, SkeletonPose.RX, -0.1f);
        p.set(Bone.LEFT_LEG, SkeletonPose.RX, -0.1f);
        p.set(Bone.RIGHT_LEG, SkeletonPose.RZ, 0.1f);
        p.set(Bone.LEFT_LEG, SkeletonPose.RZ, -0.1f);
        p.set(Bone.RIGHT_LEG, SkeletonPose.BEND, 1.62f);
        p.set(Bone.LEFT_LEG, SkeletonPose.BEND, 1.62f);
        return p;
    }

    // ------------------------------------------------------------ down and carried (docs/WAVE_DOWNED_POLISH.md)

    /**
     * Lying face down, head forward: a quarter turn forward around the hips, lowered to the ground and slid back so
     * the body lies over the crawling hitbox.
     */
    private static SkeletonPose downedBody() {
        SkeletonPose p = new SkeletonPose();
        p.set(Bone.BODY, SkeletonPose.RX, -PI_HALF);
        p.set(Bone.BODY, SkeletonPose.PY, -0.56f);
        p.set(Bone.BODY, SkeletonPose.PZ, 0.25f);
        p.set(Bone.BODY, SkeletonPose.RY, 0f);
        p.set(Bone.BODY, SkeletonPose.RZ, 0f);
        return p;
    }

    /**
     * Crawling: the arms reach forward over the head in turn and pull, the legs drag with a small push, the head
     * lifts to look ahead. Still when not moving (a slow breath only).
     */
    static void crawlParts(SkeletonPose p, float limbSwing, float limbAmount, float time) {
        float a = Mth.clamp(limbAmount * 3f, 0f, 1f);
        float phase = limbSwing * 0.45f;
        float c = Mth.cos(phase), s = Mth.sin(phase);
        float breath = Mth.sin(time * 0.08f) * 0.03f;
        arm(p, Bone.RIGHT_ARM, -2.45f + 0.55f * c * a, 0.15f, 0.35f + 0.1f * s * a, 0.55f - 0.35f * c * a);
        arm(p, Bone.LEFT_ARM, -2.45f - 0.55f * c * a, -0.15f, -0.35f + 0.1f * s * a, 0.55f + 0.35f * c * a);
        p.set(Bone.HEAD, SkeletonPose.RX, -1.05f + breath);
        p.set(Bone.HEAD, SkeletonPose.RY, 0.12f * s * a);
        p.set(Bone.TORSO, SkeletonPose.RX, 0f);
        p.set(Bone.TORSO, SkeletonPose.RY, 0.12f * c * a);
        p.set(Bone.TORSO, SkeletonPose.BEND, -0.08f + breath);
        p.set(Bone.RIGHT_LEG, SkeletonPose.RX, 0.12f - 0.25f * c * a);
        p.set(Bone.LEFT_LEG, SkeletonPose.RX, 0.12f + 0.25f * c * a);
        p.set(Bone.RIGHT_LEG, SkeletonPose.RZ, 0.08f);
        p.set(Bone.LEFT_LEG, SkeletonPose.RZ, -0.08f);
        p.set(Bone.RIGHT_LEG, SkeletonPose.BEND, 0.25f + 0.45f * Math.max(0f, c) * a);
        p.set(Bone.LEFT_LEG, SkeletonPose.BEND, 0.25f + 0.45f * Math.max(0f, -c) * a);
    }

    /**
     * Slung across a carrier: face down, a quarter turn so the body lies across the carrier's way. On a humanoid
     * it rests across the shoulders, behind the head; on a hound, across its back.
     */
    private static SkeletonPose carriedBody(boolean shoulders) {
        SkeletonPose p = new SkeletonPose();
        p.set(Bone.BODY, SkeletonPose.RX, -PI_HALF);
        p.set(Bone.BODY, SkeletonPose.RY, PI_HALF);
        p.set(Bone.BODY, SkeletonPose.RZ, 0f);
        p.set(Bone.BODY, SkeletonPose.PX, 0f);
        p.set(Bone.BODY, SkeletonPose.PY, shoulders ? -0.14f : -0.22f);
        p.set(Bone.BODY, SkeletonPose.PZ, shoulders ? 0.3f : 0f);
        return p;
    }

    /** Limp: arms and shins hang, the head droops. */
    private static SkeletonPose carriedParts() {
        SkeletonPose p = new SkeletonPose();
        arm(p, Bone.RIGHT_ARM, -1.45f, 0f, 0.1f, 0.25f);
        arm(p, Bone.LEFT_ARM, -1.6f, 0f, -0.1f, 0.35f);
        p.set(Bone.HEAD, SkeletonPose.RX, 0.7f);
        p.set(Bone.HEAD, SkeletonPose.RY, 0f);
        p.set(Bone.TORSO, SkeletonPose.RX, 0f);
        p.set(Bone.TORSO, SkeletonPose.RY, 0f);
        p.set(Bone.TORSO, SkeletonPose.BEND, 0.35f);
        p.set(Bone.RIGHT_LEG, SkeletonPose.RX, -0.95f);
        p.set(Bone.LEFT_LEG, SkeletonPose.RX, -0.8f);
        p.set(Bone.RIGHT_LEG, SkeletonPose.RZ, 0f);
        p.set(Bone.LEFT_LEG, SkeletonPose.RZ, 0f);
        p.set(Bone.RIGHT_LEG, SkeletonPose.BEND, 1.0f);
        p.set(Bone.LEFT_LEG, SkeletonPose.BEND, 0.8f);
        return p;
    }

    /** Both hands up holding the body on the shoulders, a little stoop under the weight; the legs keep walking. */
    private static SkeletonPose carryingParts() {
        SkeletonPose p = new SkeletonPose();
        arm(p, Bone.RIGHT_ARM, -2.75f, -0.25f, 0.25f, 1.55f);
        arm(p, Bone.LEFT_ARM, -2.65f, 0.25f, -0.25f, 1.6f);
        p.set(Bone.TORSO, SkeletonPose.RX, 0.18f);
        p.set(Bone.TORSO, SkeletonPose.BEND, 0.15f);
        p.set(Bone.HEAD, SkeletonPose.RX, 0.1f);
        return p;
    }

    private static final float PI_HALF = (float) (Math.PI / 2);

    /** The old hard-coded wind-ups and strike, for moves that have no animation file. */
    private static void legacyPose(SparringNinja.Pose pose, SkeletonPose p) {
        p.clear();
        switch (pose) {
            case WINDUP_LIGHT -> {
                arm(p, Bone.RIGHT_ARM, -1.6f, -0.4f, 0f, 1.6f);
                p.set(Bone.TORSO, SkeletonPose.RY, 0.35f);
            }
            case WINDUP_HEAVY -> {
                arm(p, Bone.RIGHT_ARM, -2.7f, 0f, 0f, 0.7f);
                arm(p, Bone.LEFT_ARM, -2.7f, 0f, 0f, 0.7f);
                p.set(Bone.TORSO, SkeletonPose.RX, -0.15f);
                p.set(Bone.TORSO, SkeletonPose.BEND, -0.1f);
            }
            case ACTIVE -> {
                arm(p, Bone.RIGHT_ARM, -1.55f, 0.1f, 0f, 0.05f);
                arm(p, Bone.LEFT_ARM, 0.4f, 0f, 0f, 1.2f);
                p.set(Bone.TORSO, SkeletonPose.RY, -0.3f);
            }
            default -> { }
        }
    }

    private static void arm(SkeletonPose p, Bone bone, float x, float y, float z, float bend) {
        p.set(bone, SkeletonPose.RX, x);
        p.set(bone, SkeletonPose.RY, y);
        p.set(bone, SkeletonPose.RZ, z);
        p.set(bone, SkeletonPose.BEND, bend);
    }
}
