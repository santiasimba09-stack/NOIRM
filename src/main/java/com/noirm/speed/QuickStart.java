package com.noirm.speed;

import com.noirm.Noirm;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Unit;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Entering your own world sooner. The game makes or loads 441 chunks round the world's spawn before it lets anyone in, wherever the
 * player really stands; here the {@value #READY} nearest are enough, and the rest of the spawn's land follows ring by ring while
 * you play (so farms at the spawn keep running as in the plain game). A server and the game tests keep the plain way.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class QuickStart {
    /** The spawn ticket's reach in the plain game and here, and how many chunks tick inside each. */
    private static final int WHOLE = 11, WHOLE_READY = 441, SMALL = 3, READY = 25;
    /** The rings start this long after the world does, one every so often, and only while the world keeps up. */
    private static final int FIRST_RING = 700, RING_EVERY = 80;
    private static final float KEEPS_UP = 35f;

    private static boolean quick;
    private static int reach;
    private static ChunkPos centre;

    private QuickStart() {}

    /** The spawn's land is about to be asked for: how far. */
    public static int reach(MinecraftServer server, int plain) {
        quick = plain == WHOLE && server.isSingleplayer() && SpeedSettings.quickStart() && !OtherMods.does(OtherMods.Job.QUICK_START);
        reach = quick ? SMALL : WHOLE;
        centre = null;
        return quick ? SMALL : plain;
    }

    /** How many chunks must be ready before the world opens. */
    public static int ready(int plain) {
        return quick && plain == WHOLE_READY ? READY : plain;
    }

    /** The loading screen's percentage, which counts towards 441. */
    public static int percent(int plain) {
        return quick ? Math.min(100, plain * WHOLE_READY / READY) : plain;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        MinecraftServer server = event.getServer();
        if (event.phase != TickEvent.Phase.END || !quick || reach >= WHOLE || server.getTickCount() < FIRST_RING
                || server.getTickCount() % RING_EVERY != 0 || server.getAverageTickTime() > KEEPS_UP) {
            return;
        }
        ServerLevel level = server.overworld();
        BlockPos spawn = level.getSharedSpawnPos();
        ChunkPos here = new ChunkPos(spawn);
        if (centre != null && !centre.equals(here)) { // (the spawn moved: the game itself has asked for the whole of the new one)
            level.getChunkSource().removeRegionTicket(TicketType.START, centre, reach, Unit.INSTANCE);
            quick = false;
            return;
        }
        centre = here;
        ServerChunkCache chunks = level.getChunkSource();
        chunks.addRegionTicket(TicketType.START, here, reach + 1, Unit.INSTANCE);
        chunks.removeRegionTicket(TicketType.START, here, reach, Unit.INSTANCE);
        reach++;
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        quick = false;
    }
}
