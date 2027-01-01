package com.noirm.client;

import com.noirm.arts.ArtsSync;
import com.noirm.clan.Nature;
import com.noirm.network.PowerPackets;
import net.minecraft.client.Minecraft;

import java.util.EnumMap;
import java.util.Map;

/** Shared bits of the J screen ({@link com.noirm.client.arts.ArtsScreen}): its pages, and the client's view of what you train. */
public final class ArtsScreens {
    public static final int TAB_JUTSU = 0;
    public static final int TAB_TREE = 1;
    public static final int TAB_TRAINING = 2;
    public static final int TAB_STATS = 3;

    private ArtsScreens() {}

    /** From the server (commands): the training page. */
    public static void open() {
        Minecraft.getInstance().setScreen(new com.noirm.client.arts.ArtsScreen(TAB_TRAINING));
    }

    public static ArtsSync arts() {
        PowerPackets.SyncPowers powers = ClientPowers.get();
        return powers == null || powers.arts() == null ? ArtsSync.EMPTY : powers.arts();
    }

    public static Map<Nature, Integer> bestMastery(PowerPackets.SyncPowers powers) {
        Map<Nature, Integer> best = new EnumMap<>(Nature.class);
        if (powers != null) {
            for (PowerPackets.JutsuEntry entry : powers.learned()) {
                if (entry.nature() >= 0) {
                    best.merge(Nature.values()[entry.nature()], entry.mastery(), Math::max);
                }
            }
        }
        return best;
    }

    public static boolean owns(PowerPackets.SyncPowers powers, Nature nature) {
        return powers != null && powers.natures().contains(nature.ordinal());
    }
}
