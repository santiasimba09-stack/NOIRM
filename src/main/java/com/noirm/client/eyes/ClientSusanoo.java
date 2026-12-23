package com.noirm.client.eyes;

import com.noirm.dojutsu.SusanooArms;
import com.noirm.dojutsu.SusanooMove;
import com.noirm.dojutsu.SusanooPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Every Susanoo in sight, as the server last told it, and what flies from them. Drawn by {@link SusanooRenderer}. */
public final class ClientSusanoo {
    static final class State {
        int color;
        SusanooArms arms = SusanooArms.SWORD;
        int stage;
        int health = 100;
        boolean worn;
        boolean guard;
        /** Game time each stage began to form (index 1–3). */
        final long[] since = new long[4];
        SusanooMove move = SusanooMove.NONE;
        long moveSince;
        boolean holding;
        /** Game time it was let go or broken; -1 while it stands. */
        long gone = -1;
        boolean broken;
        // eased each frame
        float guardAmount, wornAmount, yaw = Float.NaN;
        /** How tall it can stand under the roof here (1 = its full height), and what it's drawn at. */
        float room = 1f, roomShown = 1f;
        long roomAt = Long.MIN_VALUE;
        long lastFrame;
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
        for (int s = 1; s <= 3; s++) {
            if (s > state.stage && s <= packet.stage()) {
                state.since[s] = now();
            }
        }
        state.stage = packet.stage();
        state.color = packet.color();
        state.arms = SusanooArms.byIndex(packet.arms());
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
    private static final double[] STEP_BACK = {0, 1.5, 6, 10};
    private static double stepBack;
    private static long stepFrame;

    /** Eased each frame; asked for by {@link com.noirm.mixin.CameraMixin}. */
    public static double stepBack() {
        net.minecraft.world.entity.Entity seen = Minecraft.getInstance().getCameraEntity();
        double want = seen == null || worn(seen.getId()) ? 0 : STEP_BACK[Math.min(3, stage(seen.getId()))];
        long millis = net.minecraft.Util.getMillis();
        double dt = Math.min(200, millis - stepFrame) / 1000.0;
        stepFrame = millis;
        stepBack += (want - stepBack) * (1 - Math.exp(-dt * 3.5));
        if (Math.abs(want - stepBack) < 0.01) {
            stepBack = want;
        }
        return stepBack;
    }

    static Vec3 at(Flying flying, float partial) {
        return flying.shot().from().add(flying.shot().step().scale(now() - flying.since() + partial));
    }
}
