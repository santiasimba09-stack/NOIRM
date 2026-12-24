package com.noirm.heart;

import com.noirm.Noirm;
import com.noirm.network.NoirmNetwork;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntConsumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * A question put to a player, with answers to pick from: someone's offer, a choice that can't be taken back. The answer
 * comes back here; closing the screen gives the last one ("not now").
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Asks {
    /** What the page looks like: plain paper, a red seal, the dark, the Hyūga's pale blue, or rings on black water. */
    public enum Mood { PAPER, UCHIHA, DARK, HYUGA, RINNE }

    private record Open(int id, int options, IntConsumer answer) {}

    private static final Map<UUID, Open> OPEN = new HashMap<>();
    private static int next;

    private Asks() {}

    /** Asks {@code player}; {@code answer} gets the index of what they picked. A newer question replaces an older one. */
    public static void ask(ServerPlayer player, Mood mood, Component title, List<Component> text, List<Component> options, IntConsumer answer) {
        int id = ++next;
        OPEN.put(player.getUUID(), new Open(id, options.size(), answer));
        NoirmNetwork.sendToPlayer(player, new HeartPackets.Ask(id, mood, title, text, options));
    }

    static void answered(ServerPlayer player, int id, int index) {
        Open open = OPEN.get(player.getUUID());
        if (open != null && open.id() == id && index >= 0 && index < open.options()) {
            OPEN.remove(player.getUUID());
            open.answer().accept(index);
        }
    }

    /** Is a question waiting for {@code player}? (tests answer with {@link #answer}) */
    public static boolean waiting(ServerPlayer player) {
        return OPEN.containsKey(player.getUUID());
    }

    /** Answers whatever {@code player} is being asked (tests, commands). */
    public static void answer(ServerPlayer player, int index) {
        Open open = OPEN.get(player.getUUID());
        if (open != null) {
            answered(player, open.id(), index);
        }
    }

    @SubscribeEvent
    public static void asksStopped(ServerStoppedEvent event) {
        OPEN.clear();
    }
}
