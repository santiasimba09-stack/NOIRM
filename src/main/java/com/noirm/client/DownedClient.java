package com.noirm.client;

import com.noirm.Noirm;
import com.noirm.downed.DownedPackets;
import com.noirm.entity.SparringNinja;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Set;

/**
 * The client's view of downed bodies (docs/WAVE_DOWNED_POLISH.md): which players are down (from
 * {@link DownedPackets.Sync}; they get the same forced prone pose as on the server, so the hitbox and the camera
 * match), and the posture the animation engine draws for anyone: lying downed, carried, or carrying.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class DownedClient {
    /** Players (entity ids) that are down. */
    private static final Set<Integer> DOWNED = new HashSet<>();

    /** What a body is doing, for the animation engine. */
    public enum Posture { NONE, DOWNED, CARRIED, CARRYING }

    private DownedClient() {}

    public static void sync(DownedPackets.Sync packet) {
        if (packet.downed()) {
            DOWNED.add(packet.entityId());
        } else {
            DOWNED.remove(packet.entityId());
        }
        apply(packet.entityId());
    }

    private static void apply(int id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getEntity(id) instanceof Player player) {
            boolean down = DOWNED.contains(id);
            player.setForcedPose(down ? Pose.SWIMMING : null);
            if (!down && player.getPose() == Pose.SWIMMING && !player.isInWater()) {
                player.setPose(Pose.STANDING);
            }
        }
    }

    /** A body on the ground: a downed player, or a beaten (yielded) ninja lying prone. */
    public static boolean isDowned(Entity entity) {
        if (entity instanceof Player player) {
            return DOWNED.contains(player.getId());
        }
        return entity instanceof SparringNinja ninja && ninja.getPose() == Pose.SWIMMING;
    }

    public static Posture posture(LivingEntity entity) {
        if (isDowned(entity)) {
            return entity.getVehicle() instanceof LivingEntity ? Posture.CARRIED : Posture.DOWNED;
        }
        for (Entity passenger : entity.getPassengers()) {
            if (isDowned(passenger)) {
                return Posture.CARRYING;
            }
        }
        return Posture.NONE;
    }

    /** Players appear again (respawn, coming back into view): give them their forced pose back. */
    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || DOWNED.isEmpty() || mc.level.getGameTime() % 10 != 0) {
            return;
        }
        for (int id : DOWNED) {
            if (mc.level.getEntity(id) instanceof Player player && player.getForcedPose() != Pose.SWIMMING) {
                player.setForcedPose(Pose.SWIMMING);
            }
        }
    }

    @SubscribeEvent
    public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        DOWNED.clear();
    }
}
