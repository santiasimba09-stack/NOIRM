package com.noirm.science;

import com.noirm.Noirm;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.ITeleporter;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.function.Function;

/**
 * The inner worlds (docs/WAVE_SCIENCE.md): dimensions you enter with your mind, not your feet. S1 has the
 * {@link #SIMULATION} (the simulator's arenas); S2 adds the mindscape. Going in saves where you were; coming out puts
 * you back there. Someone who logs in inside an inner world with nothing running there is sent back at once.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class InnerWorlds {
    public static final ResourceKey<Level> SIMULATION = ResourceKey.create(Registries.DIMENSION, Noirm.id("simulation"));
    public static final ResourceKey<Level> MINDSCAPE = ResourceKey.create(Registries.DIMENSION, Noirm.id("mindscape"));
    private static final String RETURN = "Return";

    private InnerWorlds() {}

    public static boolean inner(Level level) {
        return level.dimension() == SIMULATION || level.dimension() == MINDSCAPE;
    }

    public static ServerLevel level(MinecraftServer server, ResourceKey<Level> key) {
        return server.getLevel(key);
    }

    /** Remembers where {@code player} stands (unless they're already in an inner world). */
    public static void saveReturn(ServerPlayer player) {
        if (inner(player.level())) {
            return;
        }
        CompoundTag t = new CompoundTag();
        t.putString("Dim", player.level().dimension().location().toString());
        t.putDouble("X", player.getX());
        t.putDouble("Y", player.getY());
        t.putDouble("Z", player.getZ());
        t.putFloat("Yaw", player.getYRot());
        t.putFloat("Pitch", player.getXRot());
        ScienceData.root(player).put(RETURN, t);
    }

    public static boolean hasReturn(ServerPlayer player) {
        return ScienceData.root(player).contains(RETURN);
    }

    /** Sends {@code player} back where they went in (or to their world spawn). Returns false if they weren't inside. */
    public static boolean sendBack(ServerPlayer player) {
        CompoundTag root = ScienceData.root(player);
        CompoundTag t = root.getCompound(RETURN);
        root.remove(RETURN);
        if (!inner(player.level())) {
            return false;
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
            return false;
        }
        ServerLevel to = null;
        ResourceLocation dim = ResourceLocation.tryParse(t.getString("Dim"));
        if (dim != null) {
            to = server.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
        }
        if (to == null || t.isEmpty()) {
            to = server.overworld();
            BlockPos spawn = to.getSharedSpawnPos();
            player.teleportTo(to, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, player.getYRot(), 0f);
            return true;
        }
        double x = t.getDouble("X"), z = t.getDouble("Z");
        player.teleportTo(to, x, safeY(to, x, t.getDouble("Y"), z), z, t.getFloat("Yaw"), t.getFloat("Pitch"));
        return true;
    }

    /**
     * A height to land at (x, z) that isn't inside the ground: {@code y} itself, unless it is below the world or in a
     * solid block, then the surface there. Loads the chunk first (an unloaded chunk's height reads as the world's
     * bottom, which once sent players waking from the mindscape through the bedrock).
     */
    public static double safeY(ServerLevel level, double x, double y, double z) {
        BlockPos at = BlockPos.containing(x, y, z);
        level.getChunk(at); // generate and load it
        if (y >= level.getMinBuildHeight() + 1 && !level.getBlockState(at).isSuffocating(level, at)) {
            return y;
        }
        return level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
    }

    /** Puts {@code player} in {@code level} at {@code at}, facing {@code yaw}. */
    public static void enter(ServerPlayer player, ServerLevel level, Vec3 at, float yaw) {
        player.teleportTo(level, at.x, at.y, at.z, yaw, 0f);
    }

    /** Moves any other entity (a crew mate) to {@code level} at {@code at}. Returns the entity there (a new object across dimensions). */
    public static Entity move(Entity entity, ServerLevel level, Vec3 at, float yaw) {
        if (entity.level() == level) {
            entity.teleportTo(at.x, at.y, at.z);
            entity.setYRot(yaw);
            return entity;
        }
        return entity.changeDimension(level, new ITeleporter() {
            @Override
            public PortalInfo getPortalInfo(Entity e, ServerLevel dest, Function<ServerLevel, PortalInfo> defaultInfo) {
                return new PortalInfo(at, Vec3.ZERO, yaw, 0f);
            }

            @Override
            public boolean isVanilla() {
                return false;
            }

            @Override
            public boolean playTeleportSound(ServerPlayer player, ServerLevel source, ServerLevel dest) {
                return false;
            }
        });
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && inner(player.level()) && !Simulator.inSession(player)
                && !com.noirm.mind.Mindscape.inSession(player)) {
            sendBack(player); // the simulation ended while they were away (or the game closed in there)
        }
    }
}
