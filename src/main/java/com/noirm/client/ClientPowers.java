package com.noirm.client;

import com.noirm.network.PowerPackets;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The client's copy of the local player's powers (for the HUD and the jutsu screen), plus how
 * other players' powers look (eyes, cloak). Warnings are drawn by {@link EyeEffects}.
 */
public final class ClientPowers {
    private static PowerPackets.SyncPowers latest;
    /** Client ticks since {@link #latest} arrived, to count cooldowns down smoothly. */
    private static int ticksSinceSync;
    private static final Map<Integer, PowerPackets.Visuals> VISUALS = new HashMap<>();

    private ClientPowers() {}

    public static PowerPackets.SyncPowers get() {
        return latest;
    }

    public static int ticksSinceSync() {
        return ticksSinceSync;
    }

    /** Remaining cooldown of a loadout slot, counting down between syncs. */
    public static int cooldown(int slot) {
        if (latest == null || slot >= latest.cooldowns().size()) {
            return 0;
        }
        return Math.max(0, latest.cooldowns().get(slot) - ticksSinceSync);
    }

    public static PowerPackets.JutsuEntry entry(String id) {
        if (latest == null || id.isEmpty()) {
            return null;
        }
        return latest.learned().stream().filter(e -> e.id().toString().equals(id)).findFirst().orElse(null);
    }

    public static List<PowerPackets.JutsuEntry> learned() {
        return latest == null ? List.of() : latest.learned();
    }

    /** A copy of somebody (drawn, not there) has their eyes. */
    public static void like(int copy, int other) {
        PowerPackets.Visuals theirs = VISUALS.get(other);
        if (theirs == null) {
            VISUALS.remove(copy);
        } else {
            VISUALS.put(copy, theirs);
        }
    }

    public static void forget(int copy) {
        VISUALS.remove(copy);
    }

    public static int eyeStage(int entityId) {
        PowerPackets.Visuals visuals = VISUALS.get(entityId);
        return visuals == null ? 0 : visuals.sharinganStage();
    }

    /** The Mangekyō look of a player (0 = none; see dojutsu/Mangekyo#look). */
    public static int mangekyoLook(int entityId) {
        PowerPackets.Visuals visuals = VISUALS.get(entityId);
        return visuals == null ? 0 : visuals.mangekyoLook();
    }

    /** How worn a player's Mangekyō is (0–100), as far as their face shows it. */
    public static int eyeStrain(int entityId) {
        PowerPackets.Visuals visuals = VISUALS.get(entityId);
        return visuals == null ? 0 : visuals.strain();
    }

    public static boolean byakugan(int entityId) {
        PowerPackets.Visuals visuals = VISUALS.get(entityId);
        return visuals != null && visuals.byakugan();
    }

    /** Do the local player's eyes hold both bloods? */
    public static boolean localFused() {
        return latest != null && latest.fused();
    }

    /** Is the local player's Byakugan open? */
    public static boolean localByakuganActive() {
        return latest != null && latest.byakugan() && latest.eyesActive() && (latest.sharinganStage() == 0 || latest.fused());
    }

    static void tick() {
        ticksSinceSync++;
        EyeEffects.tick();
        MangekyoEffects.tick();
    }

    static void reset() {
        latest = null;
        VISUALS.clear();
        TENKETSU.clear();
        EyeEffects.reset();
        MangekyoEffects.reset();
    }

    public static void sync(PowerPackets.SyncPowers packet) {
        if (latest != null && (packet.mangekyo() && !latest.mangekyo() || packet.eternal() && !latest.eternal())) {
            if (com.noirm.client.eyes.AwakeningScene.forming() < 0) { // the first opening has its own scene
                MangekyoEffects.onAwakened(packet.mangekyoPattern(), packet.eternal() ? packet.mangekyoDonorPattern() : -1);
            }
        } else if (latest != null && packet.sharinganStage() > latest.sharinganStage()) {
            if (!com.noirm.client.eyes.AwakeningScene.playing()) { // the scene spins its own
                EyeEffects.onTomoe(packet.sharinganStage()); // awakened, or a new tomoe: spin that many
            }
        } else if (latest != null && !latest.eyesActive() && packet.eyesActive()) {
            EyeEffects.onActivated(packet.sharinganStage() > 0);
        }
        int hintBefore = latest == null ? 0 : com.noirm.dojutsu.SharinganAwakening.hintTier(latest.sharinganPressure());
        int hintNow = com.noirm.dojutsu.SharinganAwakening.hintTier(packet.sharinganPressure());
        if (latest != null && hintNow > hintBefore) {
            EyeEffects.onFlicker(hintNow); // a dormant Sharingan stirring
        }
        latest = packet;
        ticksSinceSync = 0;
        // Workshop creations: known to the client as jutsu (names, the J screen, the loadout).
        packet.creations().forEach(com.noirm.workshop.WorkshopRegistry::register);
        ClientJutsuCatalog.setCreations(packet.creations());
    }

    public static void visuals(PowerPackets.Visuals packet) {
        VISUALS.put(packet.entityId(), packet);
    }

    /** Chakra points per entity id: closed behind each gate (0-6), which gates are shut (0/1), dying (0/1), as last heard. */
    private static final java.util.Map<Integer, float[]> TENKETSU = new java.util.HashMap<>();

    static {
        com.noirm.dojutsu.Tenketsu.told = ClientPowers::points;
    }

    public static void tenketsu(PowerPackets.Tenketsu packet) {
        float sum = 0f;
        float[] body = new float[9];
        for (int g = 0; g < 4; g++) {
            body[g] = packet.closed()[g];
            body[g + 4] = packet.shut()[g] ? 1f : 0f;
            sum += body[g];
        }
        body[8] = packet.dying() ? 1f : 0f;
        if (sum <= 0f) {
            TENKETSU.remove(packet.entityId());
        } else {
            TENKETSU.put(packet.entityId(), body);
        }
        if (TENKETSU.size() > 256) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            TENKETSU.keySet().removeIf(id -> level == null || level.getEntity(id) == null);
        }
    }

    /** What this client knows of a body's points ({@link #TENKETSU}), or null when all are open. */
    public static float[] points(int entityId) {
        return TENKETSU.get(entityId);
    }

    public static void precognition(PowerPackets.Precognition packet) {
        EyeEffects.onWarning(packet);
    }
}
