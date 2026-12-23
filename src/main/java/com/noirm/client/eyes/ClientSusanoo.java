package com.noirm.client.eyes;

import com.noirm.dojutsu.SusanooArms;
import com.noirm.dojutsu.SusanooBody;
import com.noirm.dojutsu.SusanooMove;
import com.noirm.dojutsu.SusanooPackets;
import com.noirm.dojutsu.SusanooShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Every Susanoo in sight, as the server last told it, and what flies from them. Drawn by {@link SusanooRenderer}. */
@Mod.EventBusSubscriber(modid = com.noirm.Noirm.MOD_ID, value = Dist.CLIENT)
public final class ClientSusanoo {
    static final class State {
        int color;
        SusanooArms arms = SusanooArms.SWORD;
        int stage;
        int health = 100;
        boolean worn;
        boolean guard;
        /** How much of it stands (3.4: the warrior, and 0.4 of its legs), as of this tick. */
        float built;
        /** It stepped up or down so far just now: drawn on the way still (blocks, eased to 0), this tick and the last. */
        float step, stepBefore;
        double groundY = Double.NaN;
        /** Game time it drew the weapon it holds. */
        long armedAt;
        SusanooMove move = SusanooMove.NONE;
        long moveSince;
        boolean holding;
        /** Game time it was let go or broken; -1 while it stands. */
        long gone = -1;
        boolean broken;
        // eased each frame
        float guardAmount, wornAmount, yaw = Float.NaN;
        /** {@link #built} in this very frame. */
        float shown;
        /** How tall it can stand under the roof here (1 = its full height), and what it's drawn at. */
        float room = 1f, roomShown = 1f;
        long roomAt = Long.MIN_VALUE;
        long lastFrame;
        /** Its body from frame to frame, and where its bones are. */
        final com.noirm.client.giant.GiantPose.Body body = new com.noirm.client.giant.GiantPose.Body();
        com.noirm.client.giant.Rig rig;
        /** How high in it its user stands now, in blocks over the ground. */
        float heart;
    }

    record Flying(SusanooPackets.Shot shot, long since) {}

    static final Map<Integer, State> STATES = new HashMap<>();
    static final List<Flying> SHOTS = new ArrayList<>();
    private static ClientLevel world;

    private ClientSusanoo() {}

    static long now() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 0 : level.getGameTime();
    }

    static void checkWorld() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != world) {
            world = level;
            STATES.clear();
            SHOTS.clear();
        }
    }

    public static void state(SusanooPackets.State packet) {
        checkWorld();
        State state = STATES.get(packet.entity());
        if (packet.stage() <= 0) {
            if (state != null && state.gone < 0) {
                state.gone = now();
                state.broken = packet.health() <= 0;
            }
            return;
        }
        if (state == null || state.gone >= 0) {
            state = new State();
            STATES.put(packet.entity(), state);
        }
        state.stage = packet.stage();
        state.built = Math.min(state.built, packet.worn() ? com.noirm.dojutsu.Susanoo.WARRIOR : state.stage);
        state.color = packet.color();
        SusanooArms arms = SusanooArms.byIndex(packet.arms());
        if (arms != state.arms) {
            state.arms = arms;
            state.armedAt = now();
        }
        state.health = packet.health();
        state.worn = packet.worn();
        state.guard = packet.guard();
    }

    public static void blow(SusanooPackets.Blow packet) {
        State state = STATES.get(packet.entity());
        if (state != null) {
            state.move = SusanooMove.byIndex(packet.move());
            state.moveSince = now();
            state.holding = state.move == SusanooMove.GRAB;
        }
    }

    public static void shot(SusanooPackets.Shot packet) {
        checkWorld();
        if (SHOTS.size() < 64) {
            SHOTS.add(new Flying(packet, now()));
        }
    }

    /** The stage {@code entity}'s Susanoo stands at (0: none). */
    public static int stage(int entity) {
        State state = STATES.get(entity);
        return state == null || state.gone >= 0 ? 0 : state.stage;
    }

    public static boolean worn(int entity) {
        State state = STATES.get(entity);
        return state != null && state.worn;
    }

    static State of(int entity) {
        State state = STATES.get(entity);
        return state == null || state.gone >= 0 ? null : state;
    }

    /** Its strength left, 0–100. */
    public static int health(int entity) {
        State state = STATES.get(entity);
        return state == null ? 0 : state.health;
    }

    /** How much further the third-person camera stands for each stage. */
    private static final double[] STEP_BACK = {0, 1.5, 6, 10, 20, 32};
    private static double stepBack;
    private static long stepFrame;

    /** Eased each frame; asked for by {@link com.noirm.mixin.CameraMixin}. */
    public static double stepBack() {
        net.minecraft.world.entity.Entity seen = Minecraft.getInstance().getCameraEntity();
        double want = seen == null || worn(seen.getId()) ? 0 : STEP_BACK[Math.min(STEP_BACK.length - 1, stage(seen.getId()))];
        long millis = net.minecraft.Util.getMillis();
        double dt = Math.min(200, millis - stepFrame) / 1000.0;
        stepFrame = millis;
        stepBack += (want - stepBack) * (1 - Math.exp(-dt * 3.5));
        if (Math.abs(want - stepBack) < 0.01) {
            stepBack = want;
        }
        return stepBack;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || STATES.isEmpty() || mc.level == null || mc.isPaused()) {
            return;
        }
        checkWorld();
        STATES.forEach((id, s) -> {
            s.built = SusanooShape.build(s.built, s.worn ? Math.min(s.stage, com.noirm.dojutsu.Susanoo.WARRIOR) : s.stage, 1f);
            if (mc.level.getEntity(id) instanceof net.minecraft.world.entity.LivingEntity living) {
                double y = living.getY(), rose = y - s.groundY;
                s.stepBefore = s.step;
                s.step *= 0.72f;
                if (s.stage >= com.noirm.dojutsu.Susanoo.WHOLE && !s.worn && living.onGround() && Math.abs(rose) > 0.55 && Math.abs(rose) < 9) {
                    s.step -= (float) rose; // up a wall in one stride: it takes a moment, and so do its user's eyes
                }
                s.groundY = y;
                SusanooBody.lift(living, s.gone >= 0 || s.worn ? 0f : SusanooShape.heart(s.built));
            }
        });
    }

    /** How far {@code entity}'s giant still is from where it stepped to, in blocks upwards. */
    public static float step(int entity, float partial) {
        State state = STATES.get(entity);
        return state == null || state.step == 0f && state.stepBefore == 0f ? 0f : net.minecraft.util.Mth.lerp(partial, state.stepBefore, state.step);
    }

    /** The same for whoever the camera looks through ({@link com.noirm.mixin.CameraMixin}). */
    public static double cameraStep() {
        Minecraft mc = Minecraft.getInstance();
        return STATES.isEmpty() || mc.getCameraEntity() == null ? 0 : step(mc.getCameraEntity().getId(), mc.getFrameTime());
    }

    /** How high in its giant {@code entity} is carried (0: on the ground). */
    public static float heart(int entity) {
        State state = STATES.get(entity);
        return state == null ? 0f : state.heart;
    }

    static Vec3 at(Flying flying, float partial) {
        return flying.shot().from().add(flying.shot().step().scale(now() - flying.since() + partial));
    }
}
