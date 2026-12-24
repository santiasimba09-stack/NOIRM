package com.noirm.world.village;

import com.noirm.Noirm;
import com.noirm.network.NoirmNetwork;
import com.noirm.network.VillagePackets;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tells each player's game which village they're standing in (every two seconds, and only when it
 * changes), so the client can set the air to match: mist in the Mist village, a haze in the Cloud
 * village ({@code com.noirm.client.VillageFog}), and the ambience: a village's wind and distant
 * life, or the sage sanctuary's drone ({@code com.noirm.client.AmbienceLoops}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class VillageAtmosphere {
    private static final Map<UUID, Integer> LAST = new ConcurrentHashMap<>();
    /** Every kind of ninja village ({@code data/noirm/tags/worldgen/structure/ninja_villages.json}). */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.level.levelgen.structure.Structure> VILLAGES =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.STRUCTURE, Noirm.id("ninja_villages"));

    private VillageAtmosphere() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 40 != 7) {
            return;
        }
        int palette = placeAt(player.serverLevel(), player);
        Integer last = LAST.put(player.getUUID(), palette);
        if (last == null || last != palette) {
            NoirmNetwork.sendToPlayer(player, new VillagePackets.Atmosphere(palette));
        }
    }

    /** Plans and sites are cached while a world runs; a new world (or the same one reloaded) starts fresh. */
    @SubscribeEvent
    public static void onServerStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        LAST.clear();
        VillagePlan.clearCache();
        NinjaVillageStructure.clearCache();
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        LAST.remove(event.getEntity().getUUID());
    }

    /** Sent instead of a palette when the player is in the Stone Hermit's sanctuary (its own ambience). */
    public static final int SANCTUARY = 100;
    /** The sage sanctuaries ({@code data/noirm/tags/worldgen/structure/sage_sanctuaries.json}). */
    private static final net.minecraft.tags.TagKey<net.minecraft.world.level.levelgen.structure.Structure> SANCTUARIES =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.STRUCTURE, Noirm.id("sage_sanctuaries"));

    /**
     * What the client should hear and see where the player stands: a village's palette, {@link #SANCTUARY},
     * or -1. A sanctuary is the world-generated structure, or anywhere near the Stone Hermit (one
     * built with {@code /noirm sage sanctuary}).
     */
    public static int placeAt(ServerLevel level, ServerPlayer player) {
        int palette = paletteAt(level, player);
        if (palette >= 0) {
            return palette;
        }
        if (level.structureManager().getStructureWithPieceAt(player.blockPosition(), SANCTUARIES).isValid()
                || !level.getEntitiesOfClass(com.noirm.entity.MasterNinja.class, player.getBoundingBox().inflate(24),
                        m -> com.noirm.senjutsu.Sage.HERMIT.equals(m.masterId())).isEmpty()) {
            return SANCTUARY;
        }
        return -1;
    }

    /**
     * The village at {@code pos}, or an invalid start. A village's box begins with the first block of air over its ground, and a road of trodden earth is a little
     * lower than that, so whoever walks on one stands under the village: the blocks above count as well.
     */
    public static net.minecraft.world.level.levelgen.structure.StructureStart startAt(ServerLevel level, net.minecraft.core.BlockPos pos) {
        var start = net.minecraft.world.level.levelgen.structure.StructureStart.INVALID_START;
        for (int up = 0; up <= 12 && !start.isValid(); up += up == 0 ? 1 : up == 1 ? 3 : 8) {
            start = level.structureManager().getStructureWithPieceAt(pos.above(up), VILLAGES);
        }
        return start;
    }

    /** The look (palette ordinal) of the village piece the player stands in, or -1. */
    public static int paletteAt(ServerLevel level, ServerPlayer player) {
        var start = startAt(level, player.blockPosition());
        if (!start.isValid()) {
            // Not a world-generated village: maybe one built with /noirm village.
            BuiltVillages.Entry built = BuiltVillages.of(level).at(player.blockPosition());
            return built == null ? -1 : built.palette().ordinal();
        }
        for (var piece : start.getPieces()) {
            if (piece instanceof VillagePiece village) {
                return village.palette().ordinal();
            }
        }
        return -1;
    }
}
