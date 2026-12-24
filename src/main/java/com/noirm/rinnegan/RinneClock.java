package com.noirm.rinnegan;

import com.noirm.Noirm;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** What the wheel's powers do a little later: an arm that strikes after yours, a shot that has yet to arrive. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
final class RinneClock {
    private record Due(ServerLevel level, long at, Runnable work) {}

    private static final List<Due> DUE = new ArrayList<>();

    private RinneClock() {}

    static void later(ServerLevel level, int ticks, Runnable work) {
        DUE.add(new Due(level, level.getGameTime() + ticks, work));
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || DUE.isEmpty() || !(event.level instanceof ServerLevel level)) {
            return;
        }
        List<Due> now = new ArrayList<>();
        DUE.removeIf(due -> due.level == level && due.at <= level.getGameTime() && now.add(due));
        now.forEach(due -> due.work.run());
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        DUE.clear();
    }
}
