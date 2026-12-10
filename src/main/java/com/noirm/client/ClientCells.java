package com.noirm.client;

import com.noirm.dna.DnaPackets;

import java.util.HashMap;
import java.util.Map;

/**
 * What the client knows about players' DNA ({@link DnaPackets.Visuals}): how far Hashirama cells have spread, and their
 * arms (lost ones and prosthetics, packed by {@code Prosthetics.packArms}).
 */
public final class ClientCells {
    private static final Map<Integer, Float> TAKEOVER = new HashMap<>();
    private static final Map<Integer, Integer> ARMS = new HashMap<>();

    private ClientCells() {}

    public static void receive(DnaPackets.Visuals visuals) {
        if (visuals.arms() == 0) {
            ARMS.remove(visuals.entityId());
        } else {
            if (ARMS.size() > 256) {
                ARMS.clear();
            }
            ARMS.put(visuals.entityId(), visuals.arms());
        }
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

    /** The packed arms ({@code Prosthetics.packArms}); 0 if both are their own. */
    public static int arms(int entityId) {
        return ARMS.getOrDefault(entityId, 0);
    }

    /** Lost arms with nothing in their place, as gore part bits (right arm 2, left arm 4): not drawn. */
    public static int stumps(int entityId) {
        int a = arms(entityId);
        return a == 0 ? 0 : com.noirm.prosthetic.Prosthetics.stumpParts(a);
    }
}
