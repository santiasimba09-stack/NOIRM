package com.noirm.client;

import com.noirm.dna.DnaPackets;

import java.util.HashMap;
import java.util.Map;

/** What the client knows about players' Hashirama cells: how far the wood has spread ({@link DnaPackets.Visuals}). */
public final class ClientCells {
    private static final Map<Integer, Float> TAKEOVER = new HashMap<>();

    private ClientCells() {}

    public static void receive(DnaPackets.Visuals visuals) {
        if (visuals.takeover() <= 0f) {
            TAKEOVER.remove(visuals.entityId());
            return;
        }
        if (TAKEOVER.size() > 256) {
            TAKEOVER.clear();
        }
        TAKEOVER.put(visuals.entityId(), visuals.takeover());
    }

    /** 0–100. */
    public static float takeover(int entityId) {
        return TAKEOVER.getOrDefault(entityId, 0f);
    }
}
