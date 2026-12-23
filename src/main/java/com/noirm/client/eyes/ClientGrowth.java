package com.noirm.client.eyes;

import com.noirm.dojutsu.EyeGrowth.Moment;
import com.noirm.dojutsu.EyePackets;
import com.noirm.dojutsu.EyeSkill;
import com.noirm.network.NoirmNetwork;

import java.util.List;

/** The client's copy of how its Sharingan has grown ({@link EyePackets.Growth}) and of its ledger, for the HUD and the Eyes screen. */
public final class ClientGrowth {
    static final EyePackets.Growth NONE = new EyePackets.Growth(0, 0, 0, 0L, 0, 0, 0, false, false, 0, -1, 0, 0, false);

    private static EyePackets.Growth now = NONE;
    private static List<EyePackets.Line> ledger = List.of();
    private static long changedAt;

    private ClientGrowth() {}

    public static void accept(EyePackets.Growth packet) {
        if (packet.stage() != now.stage() || packet.waiting() != now.waiting() || packet.free() > now.free()) {
            changedAt = System.currentTimeMillis();
        }
        now = packet;
    }

    public static EyePackets.Growth now() {
        return now;
    }

    /** When something worth a look last changed (ms). */
    static long changedAt() {
        return changedAt;
    }

    public static void ledger(EyePackets.Ledger packet) {
        ledger = packet.lines();
    }

    static List<EyePackets.Line> ledger() {
        return ledger;
    }

    /** Whether there is anything to show on the Eyes screen: an awakened Sharingan, or one asleep. */
    public static boolean hasScreen() {
        return now.stage() > 0 || now.pressure() >= 0;
    }

    static boolean had(Moment moment) {
        return (now.moments() & 1 << moment.ordinal()) != 0;
    }

    /** Learned, and working right now (the eyes are open). */
    public static boolean uses(EyeSkill skill) {
        return now.has(skill) && ClientEyes.state().active();
    }

    static void askLedger() {
        NoirmNetwork.sendToServer(new EyePackets.Ask(-1));
    }

    static void take(EyeSkill skill) {
        NoirmNetwork.sendToServer(new EyePackets.Ask(skill.ordinal()));
    }

    static void look(com.noirm.genjutsu.GenjutsuLook look) {
        NoirmNetwork.sendToServer(new EyePackets.Ask(EyePackets.Ask.LOOK + look.ordinal()));
    }

    static void reset() {
        now = NONE;
        ledger = List.of();
    }
}
