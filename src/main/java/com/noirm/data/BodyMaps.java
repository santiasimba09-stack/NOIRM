package com.noirm.data;

import com.google.common.collect.MapMaker;
import net.minecraft.world.entity.Entity;

import java.util.Map;

/**
 * Maps that keep state per body (per entity object), for combat, casting and animation.
 *
 * <p>Why not a {@code WeakHashMap}: Minecraft's {@code Entity} compares by its id ({@code equals} and {@code hashCode}
 * use the entity id), and a player who respawns becomes a brand-new entity with the dead one's id, on the server and
 * on the client. A {@code WeakHashMap} keyed by entities hands that new body the dead one's state: its old clock, a
 * hit-stop that never ends, a cast or an attack still in progress. That was the "animations break after dying in
 * combat mode" bug (v0.50.0). These maps compare keys by identity ({@code ==}), so each body starts clean, and hold
 * them weakly, so a gone body's state is collected. {@code tools/dev/check_entity_maps.py} stops new entity-keyed
 * {@code WeakHashMap}s from creeping back in.
 *
 * <p>Like any concurrent map, they take no null keys or values: look up with a body you know is there.
 */
public final class BodyMaps {
    private BodyMaps() {}

    /** A new map keyed by body (identity, weak keys). */
    public static <K extends Entity, V> Map<K, V> weak() {
        return new MapMaker().weakKeys().makeMap();
    }
}
