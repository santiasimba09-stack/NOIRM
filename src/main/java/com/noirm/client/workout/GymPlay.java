package com.noirm.client.workout;

import com.noirm.Noirm;
import com.noirm.network.NoirmNetwork;
import com.noirm.workout.Exercise;
import com.noirm.workout.Exercise.Kind;
import com.noirm.workout.GymPackets;
import com.noirm.workout.GymWish;
import com.noirm.workout.Workouts;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Training with your own hands: hold to go down and let go at the bottom to come up; keep a balance; strike on the beat; reach arm after arm. The ring on the screen
 * ({@link GymHud}) shows when. The better the moment, the better the repetition; the heavier the thing and the more tired you are, the shorter the moment.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class GymPlay {
    /** What a repetition is doing. */
    enum At { TOP, DOWN, BOTTOM, UP }

    /** How good the last one was, for the screen. */
    enum Mark { NONE, PERFECT, GOOD, OKAY, BAD, MISS }

    static Exercise exercise;
    static float kilos, heavy, effort;
    static int possible, count;
    static float[] tired = new float[4];
    static At at = At.TOP;
    static float phase, phaseBefore, quality;
    static int bottomTicks, age;
    static Mark mark = Mark.NONE;
    static long markAt, countAt;
    /** Balance, -1 to 1, and where it is being pulled. */
    static float lean, pull;
    /** The hand whose turn it is on a beat or a stroke; and whether this one is for breathing. */
    static boolean left, breathe, struck;
    static int strokes;
    /** Five logs: the one that comes next and the one before it, from which side each, and how far along they are (0 let go, 0.5 through the middle, 1 across). */
    static final int[] LOG = {-1, -1};
    static final float[] WAY = {0f, 0f};
    static final int[] SIDE = {1, -1, 1, -1, 1};
    static float wayBefore, wayBeforeLast;
    static int logs = 1;
    private static boolean leans;
    private static float held;
    private static boolean wasDown, wasLeft, wasRight, wasBreath;
    private static CameraType before;
    private static double climbLeft;
    private static int slip;
    /** The view swings round to where the movement shows best, and back at the end. */
    private static float swingTo = Float.NaN, home = Float.NaN, swingSaw, swingPitch;
    private static int swing;

    private GymPlay() {}

    public static boolean active() {
        return exercise != null;
    }

    /** What is left of the stroke under way, 0 to 0.5. */
    static double climbLeft() {
        return climbLeft;
    }

    static float phase(float partial) {
        return Mth.lerp(partial, phaseBefore, phase);
    }

    /** Ticks either side of the right moment that are perfect: about three with something light, hardly more than one at the end of your strength. */
    static float window() {
        return Mth.lerp(Mth.clamp(heavy * 0.5f + effort * 0.6f, 0f, 1f), 2.6f, 1.1f);
    }

    // ------------------------------------------------------------ from the server

    static void shown(Exercise e, GymPackets.Show p) {
        if (e != null && (e.group().equals("carry") || e.group().equals("run") || e.group().equals("none"))) {
            return; // on your way with it: you keep your legs
        }
        Minecraft mc = Minecraft.getInstance();
        if (e == null) {
            stop();
            return;
        }
        if (exercise == null) {
            before = mc.options.getCameraType();
            if (before == CameraType.FIRST_PERSON) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
        }
        exercise = e;
        logs = e.id().equals("dodge") && !p.lift().isEmpty() ? p.lift().charAt(0) - '0' : 1;
        LOG[0] = LOG[1] = -1;
        kilos = p.kilos();
        at = At.TOP;
        phase = phaseBefore = effort = 0f;
        count = strokes = age = bottomTicks = slip = 0;
        mark = Mark.NONE;
        lean = pull = 0f;
        left = breathe = struck = false;
        climbLeft = 0;
        wasDown = true; // the click that started it doesn't count
        if (mc.player != null && !Float.isNaN(p.facing()) && (e.group().equals("floor") || e.group().equals("weight") || e.group().equals("bar") || e.group().equals("post"))) {
            home = p.facing();
            float turn = e.id().equals("dodge") ? 0f : e.group().equals("post") ? 82f : 128f; // before a post both have to be seen
            float side = room(mc.player, p.facing() + turn) >= room(mc.player, p.facing() - turn) ? turn : -turn;
            swing(mc.player, p.facing() + side, e.load() != Exercise.Load.NONE ? 6f : 16f);
        }
    }

    private static void swing(LocalPlayer player, float yaw, float pitch) {
        swingTo = yaw;
        swingPitch = pitch;
        swingSaw = player.getYRot();
        swing = 0;
    }

    /** How far the view can step back when they look along {@code yaw}. */
    private static double room(LocalPlayer player, float yaw) {
        Vec3 eye = player.getEyePosition(), to = eye.subtract(Vec3.directionFromRotation(8f, yaw).scale(5));
        return player.level().clip(new net.minecraft.world.level.ClipContext(eye, to, net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, player))
                .getLocation().distanceTo(eye);
    }

    /** One step of the swing; the mouse ends it at once. */
    private static void swings(LocalPlayer player) {
        if (Float.isNaN(swingTo)) {
            return;
        }
        if (Math.abs(Mth.wrapDegrees(player.getYRot() - swingSaw)) > 0.6f || ++swing > 26) {
            swingTo = Float.NaN;
            return;
        }
        float k = Mth.clamp(swing / 24f, 0f, 1f), step = 0.06f + 0.16f * k;
        player.setYRot(player.getYRot() + Mth.wrapDegrees(swingTo - player.getYRot()) * step);
        player.setXRot(player.getXRot() + (swingPitch - player.getXRot()) * step);
        swingSaw = player.getYRot();
    }

    private static void stop() {
        if (exercise == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        exercise = null;
        if (mc.player != null && !Float.isNaN(home)) { // the eyes come back to where the body looks
            mc.player.setYRot(mc.player.getYRot() + Mth.wrapDegrees(home - mc.player.getYRot()));
            mc.player.yRotO = mc.player.getYRot();
            mc.player.setXRot(0f);
            home = Float.NaN;
        }
        swingTo = Float.NaN;
        if (before != null) {
            mc.options.setCameraType(before);
            before = null;
        }
        if (mc.player != null) {
            mc.player.setNoGravity(false);
        }
    }

    static void state(GymPackets.Mine p) {
        heavy = p.heavy();
        possible = p.possible();
        effort = p.effort();
        tired = p.tired();
    }

    static void counted(GymPackets.Done p) {
        effort = p.effort();
        if (p.n() < 0) {
            mark(Mark.MISS);
            return;
        }
        count = p.n();
        countAt = System.currentTimeMillis();
    }

    private static void mark(Mark m) {
        mark = m;
        markAt = System.currentTimeMillis();
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        switch (m) {
            case PERFECT -> player.playSound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.1f, 0.75f);
            case GOOD -> player.playSound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 0.6f, 0.95f);
            case OKAY -> player.playSound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.5f, 0.8f);
            case BAD, MISS -> player.playSound(SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), 0.4f, 0.6f);
            default -> {}
        }
    }

    private static Mark markOf(float q) {
        return q >= 0.95f ? Mark.PERFECT : q >= 0.7f ? Mark.GOOD : q >= 0.35f ? Mark.OKAY : Mark.BAD;
    }

    private static void rep(float q) {
        mark(markOf(q));
        NoirmNetwork.sendToServer(new GymPackets.Rep(q));
    }

    // ------------------------------------------------------------ hands

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void gymClicks(InputEvent.InteractionKeyMappingTriggered event) {
        if (active()) {
            event.setCanceled(true);
            event.setSwingHand(false);
        } else if (event.isAttack() && carrying()) {
            event.setCanceled(true);
            event.setSwingHand(false);
            NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.THROW));
        } else if (event.isUseItem() && carrying()) {
            event.setCanceled(true);
            event.setSwingHand(false);
            NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.CARRY));
        }
    }

    static boolean carrying() {
        LocalPlayer player = Minecraft.getInstance().player;
        GymView.Shown s = player == null ? null : GymView.of(player);
        return s != null && !s.leaving() && s.exercise.group().equals("carry");
    }

    /** The feet stay where they are; crouching gets you up. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void gymFeet(MovementInputUpdateEvent event) {
        if (!active() || event.getEntity() != Minecraft.getInstance().player) {
            return;
        }
        var in = event.getInput();
        boolean up = in.shiftKeyDown && age > 6;
        boolean swims = exercise.inWater();
        in.leftImpulse = 0f;
        in.jumping = false;
        in.shiftKeyDown = false;
        if (!swims) {
            in.forwardImpulse = 0f;
            in.up = in.down = in.left = in.right = false;
            if (event.getEntity().isInWater() && !exercise.group().equals("run") && !exercise.group().equals("climb")) { // the foot of a waterfall: they stand against it
                event.getEntity().setDeltaMovement(0, event.getEntity().getDeltaMovement().y, 0);
            }
        } else {
            in.forwardImpulse *= 0.25f;
            in.left = in.right = false;
        }
        if (up) {
            leave();
        }
    }

    static void leave() {
        NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.STOP));
        stop();
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            GymView.end(player.getId());
        }
    }

    @SubscribeEvent
    public static void gymWheel(InputEvent.MouseScrollingEvent event) {
        if (GymClient.run != null && Minecraft.getInstance().screen == null && !active() && event.getScrollDelta() != 0) {
            NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.PACE, event.getScrollDelta() > 0 ? 1 : -1, ""));
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void gymGone(ClientPlayerNetworkEvent.LoggingOut event) {
        stop();
        GymClient.run = null;
    }

    // ------------------------------------------------------------ the tick

    @SubscribeEvent
    public static void gymPlays(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || exercise == null || mc.player == null || mc.isPaused()) {
            return;
        }
        LocalPlayer player = mc.player;
        GymView.Shown shown = GymView.of(player);
        if (shown == null || !player.isAlive()) {
            stop();
            return;
        }
        age++;
        swings(player);
        if (age > 5) {
            count = effort <= 0f && System.currentTimeMillis() - countAt > 6000 ? 0 : count;
        }
        Options o = mc.options;
        boolean open = mc.screen == null;
        boolean down = open && (o.keyAttack.isDown() || o.keyJump.isDown());
        phaseBefore = phase;
        switch (exercise.kind()) {
            case REPS -> reps(player, down);
            case HOLD -> hold(player, down, open && o.keyLeft.isDown(), open && o.keyRight.isDown());
            case BEAT -> {
                boolean dodge = exercise.id().equals("dodge");
                beat(player, open && (dodge ? o.keyLeft : o.keyAttack).isDown(), open && (dodge ? o.keyRight : o.keyUse).isDown(), open && o.keyJump.isDown());
            }
            case STROKE -> stroke(player, open && o.keyLeft.isDown(), open && o.keyRight.isDown(), open && o.keyJump.isDown());
        }
        if (exercise != null) {
            shown.rate = 0f;
            shown.phaseBefore = phaseBefore;
            shown.phase = phase;
            if (logs > 1) { // to the side this log wants, whichever came before
                float now = phase % 0.5f, was = (phaseBefore + 1f) % 0.5f;
                if (now < was) { // the ring closed: upright, and off to the next side
                    leans = left;
                    was = now;
                }
                shown.phaseBefore = was + (leans ? 0f : 0.5f);
                shown.phase = now + (leans ? 0f : 0.5f);
            }
            shown.effort = effort;
            if (exercise.group().equals("bar")) {
                hang(player);
            }
        }
        wasDown = down;
    }

    /** Down while held, up when let go. */
    private static void reps(LocalPlayer player, boolean down) {
        float each = 1f / exercise.pace();
        switch (at) {
            case TOP -> {
                phase = phaseBefore = 0f;
                if (down && !wasDown) {
                    at = At.DOWN;
                    bottomTicks = 0;
                    NoirmNetwork.sendToServer(new GymPackets.Move(true, each));
                }
            }
            case DOWN, BOTTOM -> {
                if (at == At.DOWN) {
                    phase = Math.min(0.5f, phase + each);
                    if (phase >= 0.5f) {
                        at = At.BOTTOM;
                    }
                } else {
                    bottomTicks++;
                }
                if (!down) { // let go
                    float w = window(), early = (0.5f - phase) / each, off = at == At.BOTTOM ? bottomTicks : early;
                    if (phase < 0.3f) { // hardly down at all: not a repetition
                        quality = -1f;
                    } else {
                        quality = off <= w ? 1f : Mth.clamp(0.9f - (off - w) * (at == At.BOTTOM ? 0.055f : 0.11f), 0.1f, 0.9f);
                    }
                    at = At.UP;
                    held = Math.max(0f, 0.5f - phase);
                    phase = phaseBefore = 1f - phase; // the same place on the way up
                    NoirmNetwork.sendToServer(new GymPackets.Move(false, up(each)));
                    if (quality >= 0f) {
                        mark(markOf(quality));
                    }
                }
            }
            case UP -> {
                // the last ones stick half way
                float t = Mth.clamp((phase - 0.5f) * 2f, 0f, 1f), sticks = 1f - 0.62f * effort * effort * Mth.sin(Mth.PI * t);
                phase = Math.min(1f, phase + up(each) * sticks);
                if (phase >= 1f) {
                    at = At.TOP;
                    if (quality >= 0f) {
                        NoirmNetwork.sendToServer(new GymPackets.Rep(quality));
                    }
                    held = 0f;
                }
            }
        }
    }

    private static float up(float each) {
        return each / (1f + 1.5f * effort * (0.4f + heavy) + 0.35f * heavy);
    }

    /** Keep the needle in the middle: it wanders more the more tired you are. */
    private static void hold(LocalPlayer player, boolean down, boolean l, boolean r) {
        phase += 1f / exercise.pace();
        if (player.getRandom().nextInt(14) == 0) {
            pull = (player.getRandom().nextFloat() * 2f - 1f) * (0.018f + 0.035f * effort + 0.02f * heavy);
        }
        lean += pull + lean * 0.012f + (l ? -0.055f : 0f) + (r ? 0.055f : 0f);
        if (Math.abs(lean) > 1f) {
            lean = Math.signum(lean) * 0.6f;
            mark(Mark.MISS);
            leave();
            return;
        }
        if (phase >= 1f) {
            phase -= 1f;
            phaseBefore -= 1f;
            rep(Mth.clamp(1.15f - Math.abs(lean) * 1.15f, 0.1f, 1f));
        }
    }

    private static void missed() {
        mark(Mark.MISS);
        count = 0;
        NoirmNetwork.sendToServer(new GymPackets.Rep(-1f));
    }

    /** One blow, or one jump, each time the ring closes. On posts the hands take turns: left button left, right button right. */
    private static void beat(LocalPlayer player, boolean l, boolean r, boolean space) {
        boolean two = exercise.group().equals("post");
        boolean many = logs > 1;
        float speed = exercise.id().equals("wooden_man") ? 1f + Math.min(1.1f, count * 0.012f) : many ? 1f + Math.min(0.6f, count * 0.01f) : 1f; // faster and faster
        float each = speed / exercise.pace();
        phase += each * (two ? 0.5f : 1f);
        float beat = two ? (phase * 2f) % 1f : phase % 1f, off = Math.min(beat, 1f - beat) / each;
        boolean hitL = l && !wasLeft, hitR = r && !wasRight, hitS = space && !wasBreath;
        wasLeft = l;
        wasRight = r;
        wasBreath = space;
        boolean any = hitL || hitR || hitS;
        if (many) {
            fly(each);
        }
        if (any && age > 8) {
            boolean right = !two || (left ? hitL : hitR);
            float w = window() * (logs == 3 ? 1.5f : 0.75f);
            if (!struck && right && off < 5f) {
                rep(off <= w ? 1f : Mth.clamp(0.95f - (off - w) * 0.22f, 0.1f, 0.9f));
                struck = true;
                if (!many) {
                    left = !left;
                }
                if (two && !exercise.id().equals("dodge")) {
                    player.playSound(exercise.id().equals("post") ? SoundEvents.WOOD_HIT : SoundEvents.BAMBOO_WOOD_HIT, 0.9f, 0.7f + 0.2f * player.getRandom().nextFloat());
                }
            } else if (!struck) {
                missed();
            }
        }
        if (beat >= 0.45f && beat - each < 0.45f) { // once, in the middle between two beats: was the last one hit?
            if (!struck && age > exercise.pace() * 2 && count > 0) {
                missed();
            }
            struck = false;
            if (many) {
                next(player);
            }
        }
        if (phase >= 1f) {
            phase -= 1f;
            phaseBefore -= 1f;
            GymView.Shown shown = GymView.of(player);
            if (shown != null) {
                shown.blow++;
            }
        }
    }

    /** The next of the five is let go. From the front on the right they lean left, and the other way round. */
    private static void next(LocalPlayer player) {
        LOG[1] = LOG[0];
        WAY[1] = WAY[0];
        wayBeforeLast = wayBefore;
        if (LOG[1] >= 0) {
            SIDE[LOG[1]] = -SIDE[LOG[1]];
        }
        int k = player.getRandom().nextInt(LOG[1] < 0 ? 5 : 4);
        LOG[0] = LOG[1] >= 0 && k >= LOG[1] ? k + 1 : k;
        WAY[0] = wayBefore = 0f;
        // which way it comes from, seen from them: right is 1
        boolean fromRight = SIDE[LOG[0]] * Mth.cos(LOG[0] * 36f * Mth.DEG_TO_RAD) > 0f;
        left = fromRight;
        Vec3 aside = Vec3.directionFromRotation(0, (Float.isNaN(home) ? player.getYRot() : home) + (fromRight ? 90f : -90f));
        Vec3 at = player.getEyePosition().add(aside.scale(3.5));
        player.level().playLocalSound(at.x, at.y, at.z, SoundEvents.LEASH_KNOT_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 1.2f, 0.6f, false);
        player.level().playLocalSound(at.x, at.y, at.z, SoundEvents.WOOD_STEP, net.minecraft.sounds.SoundSource.PLAYERS, 1.2f, 0.5f, false);
    }

    private static void fly(float each) {
        wayBefore = WAY[0];
        wayBeforeLast = WAY[1];
        WAY[0] = Math.min(1f, WAY[0] + each * 0.5f);
        WAY[1] = Math.min(1f, WAY[1] + each * 0.5f);
        LocalPlayer player = Minecraft.getInstance().player;
        if (LOG[0] >= 0 && wayBefore < 0.22f && WAY[0] >= 0.22f && player != null) { // the air it pushes before it
            Vec3 at = player.getEyePosition().add(Vec3.directionFromRotation(0, (Float.isNaN(home) ? player.getYRot() : home) + (left ? 90f : -90f)).scale(2.5));
            player.level().playLocalSound(at.x, at.y, at.z, SoundEvents.PLAYER_ATTACK_SWEEP, net.minecraft.sounds.SoundSource.PLAYERS, logs == 3 ? 1f : 0.5f, 0.5f, false);
        }
    }

    /** Where the {@code i}th of five logs hangs: degrees out of the middle, held up until it is let go. */
    public static float log(int i, float partial) {
        float up = 78f;
        for (int k = 0; k < 2; k++) {
            if (LOG[k] == i) {
                float w = k == 0 ? Mth.lerp(partial, wayBefore, WAY[0]) : Mth.lerp(partial, wayBeforeLast, WAY[1]);
                return (k == 0 ? 1 : -1) * SIDE[i] * up * Mth.cos(w * Mth.PI);
            }
        }
        return SIDE[i] * up;
    }

    /** Arm after arm: left key, right key, each when its turn comes; every fifth stroke a breath (jump) in the water. */
    private static void stroke(LocalPlayer player, boolean l, boolean r, boolean space) {
        boolean water = exercise.inWater(), one = exercise.id().equals("climb_one");
        boolean hitL = l && !wasLeft, hitR = r && !wasRight, hitB = space && !wasBreath;
        wasLeft = l;
        wasRight = r;
        wasBreath = space;
        idle++;
        boolean moving = climbLeft > 0;
        float each = 1f / exercise.pace();
        if (climbLeft > 0) {
            phase += each;
            climbLeft -= each;
        } else if (water) {
            phase += each * 0.25f; // drifting
        }
        if (water && !exercise.id().equals("tread")) { // the body lies at the surface unless they look down into the deep
            double deep = player.getFluidHeight(net.minecraft.tags.FluidTags.WATER);
            Vec3 v = player.getDeltaMovement();
            if (player.getXRot() < 38f || !player.isUnderWater()) {
                double rise = Mth.clamp((deep - 0.38) * 0.16, -0.05, 0.11);
                player.setDeltaMovement(v.x, v.y * 0.7 + rise * 0.55, v.z);
            }
        }
        if (!water) {
            climbs(player, moving, each);
            if (exercise == null) {
                return;
            }
            if (hitB) {
                player.setNoGravity(false);
                leave();
                return;
            }
        }
        if (phase >= 1f) {
            phase -= 1f;
            phaseBefore -= 1f;
        }
        boolean breath = water && breathe;
        boolean any = hitL || hitR || breath && hitB;
        if (!any || age < 4) {
            return;
        }
        boolean right = breath ? hitB : one ? hitR : left ? hitL : hitR;
        // the next arm reaches when the last one is nearly through
        float rest = (float) climbLeft / each, w = window();
        float q = rest > 7f ? 0f : rest <= w ? 1f : Mth.clamp(1f - (rest - w) * 0.14f, 0.1f, 0.9f);
        if (climbLeft <= 0 && strokes > 0) {
            q = Math.max(0.35f, 1f - Math.max(0, idle - w) * 0.05f);
        }
        if (!right || q <= 0f) {
            mark(Mark.MISS);
            if (water) {
                player.setDeltaMovement(player.getDeltaMovement().scale(0.6));
                if (breath) {
                    player.playSound(SoundEvents.GENERIC_DRINK, 0.8f, 0.7f);
                    breathe = false;
                    strokes++;
                }
            } else {
                slip = 6;
            }
            return;
        }
        climbLeft = 0.5;
        phase = phaseBefore = one ? 0f : left ? 0.5f : 0f;
        strokes++;
        if (breath) {
            player.playSound(SoundEvents.PLAYER_BREATH, 0.5f, 1.2f);
        }
        rep(q);
        if (water) {
            Vec3 look = player.getLookAngle();
            double push = 0.30 * exercise.speed() * (0.5 + 0.5 * q) * (1 - 0.45 * effort) * player.getAttributeValue(net.minecraftforge.common.ForgeMod.SWIM_SPEED.get());
            boolean under = player.isUnderWater();
            player.setDeltaMovement(player.getDeltaMovement().scale(0.7).add(look.x * push, under ? look.y * push : Math.max(0.03, look.y * push * 0.4), look.z * push));
        }
        left = !left;
        breathe = water && strokes % 5 == 4;
        idle = 0;
    }

    private static int idle;

    /** On a wall: held by the fingers, up with every reach, and over the edge at the top. */
    private static void climbs(LocalPlayer player, boolean moving, float each) {
        GymView.Shown shown = GymView.of(player);
        float yaw = shown == null || Float.isNaN(shown.facing) ? player.getYRot() : shown.facing;
        Vec3 to = Vec3.directionFromRotation(0, yaw);
        net.minecraft.core.BlockPos chest = net.minecraft.core.BlockPos.containing(player.position().add(to.scale(0.8)).add(0, 1.2, 0));
        net.minecraft.core.BlockPos feet = net.minecraft.core.BlockPos.containing(player.position().add(to.scale(0.8)).add(0, 0.01, 0));
        var level = player.level();
        boolean high = !level.getBlockState(chest).getCollisionShape(level, chest).isEmpty(), low = !level.getBlockState(feet).getCollisionShape(level, feet).isEmpty();
        player.setNoGravity(true);
        player.fallDistance = 0;
        if (!high && !low) { // over it
            player.setNoGravity(false);
            player.setDeltaMovement(to.x * 0.18, 0.22, to.z * 0.18);
            leave();
            return;
        }
        double up = moving ? (exercise.id().equals("climb_one") ? 0.62 : 0.8) * 2 * each : 0;
        if (!high) {
            up = 0.2; // hands on the edge: pull over
        }
        if (slip > 0) {
            slip--;
            up = -0.09;
        }
        player.setDeltaMovement(to.x * 0.04, up, to.z * 0.04);
        if (effort >= 0.995f) { // the fingers open
            player.setNoGravity(false);
            mark(Mark.MISS);
            leave();
        }
    }

    /** Under a bar: the hands stay on it. */
    private static void hang(LocalPlayer player) {
        Vec3 bar = Workouts.bar(player);
        if (bar == null) {
            player.setNoGravity(false);
            return;
        }
        double want = bar.y - 38.0 / 16.0 * 0.9375;
        player.setNoGravity(true);
        player.setDeltaMovement(0, Mth.clamp((want - player.getY()) * 0.4, -0.2, 0.2), 0);
        player.fallDistance = 0;
    }
}
