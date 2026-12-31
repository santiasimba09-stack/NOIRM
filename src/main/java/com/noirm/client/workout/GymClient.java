package com.noirm.client.workout;

import com.noirm.network.NoirmNetwork;
import com.noirm.workout.Exercise;
import com.noirm.workout.GymPackets;
import com.noirm.workout.LiftEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** What the server says about training, on this computer. */
public final class GymClient {
    /** Your run, as last heard; null when you aren't on one. */
    public static GymPackets.RunState run;

    private GymClient() {}

    private static boolean me(int entity) {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && player.getId() == entity;
    }

    public static void show(GymPackets.Show p) {
        Exercise e = Exercise.get(p.exercise());
        if (e == null) {
            GymView.end(p.entity());
        } else {
            GymView.Shown s = GymView.begin(p.entity(), e, p.lift(), p.kilos());
            s.facing = p.facing();
            GymView.loops(s, p.rate());
            if (p.rate() <= 0f && (e.group().equals("carry") || e.group().equals("run") || e.kind() == Exercise.Kind.HOLD)) {
                s.rate = 1f / e.pace();
            }
        }
        if (me(p.entity()) && p.rate() <= 0f) {
            GymPlay.shown(e, p);
        }
    }

    public static void moving(GymPackets.Moving p) {
        if (!me(p.entity())) {
            GymView.move(p.entity(), p.down(), p.rate());
        }
    }

    public static void done(GymPackets.Done p) {
        GymView.Shown s = GymView.byId(p.entity());
        if (s != null) {
            s.effort = p.effort();
        }
        if (me(p.entity())) {
            GymPlay.counted(p);
        }
    }

    public static void mine(GymPackets.Mine p) {
        GymPlay.state(p);
    }

    public static void run(GymPackets.RunState p) {
        run = p.on() ? p : null;
    }

    public static void moment(GymPackets.Moment p) {
        GymHud.moment(p);
    }

    /** Hands on a weight: what do you want with it? */
    public static void touched(LiftEntity lift) {
        Minecraft.getInstance().setScreen(new GymWheel(lift));
    }

    static void begin(Exercise e, LiftEntity lift) {
        NoirmNetwork.sendToServer(new GymPackets.Begin(e.id(), lift == null ? -1 : lift.getId()));
    }
}
