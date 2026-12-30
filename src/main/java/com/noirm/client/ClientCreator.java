package com.noirm.client;

import com.noirm.Noirm;
import com.noirm.client.creator.CreatorScreen;
import com.noirm.client.creator.Life;
import com.noirm.creator.CreatorData;
import com.noirm.creator.CreatorPackets;
import com.noirm.creator.PlayerLook;
import com.noirm.player.ShinobiCapability;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The client side of character creation: opening the screen and storing everyone's looks. */
public final class ClientCreator {
    /** The last state the server sent (null when the screen is closed). */
    private static CreatorPackets.State current;
    /** The look being edited (kept if the screen is closed and reopened, e.g. after the pause menu). */
    private static PlayerLook draft;
    /** What the mouse rests on in the creator, worn until it moves away. */
    private static PlayerLook tried;
    /** The name, the answers and the dream so far. */
    private static Life life = new Life();

    private ClientCreator() {}

    /** Is somebody still being made? */
    public static boolean busy() {
        return current != null;
    }

    /** How you will wake up, or that you are there now. */
    public static void opening(com.noirm.living.origin.Opening.Seen seen) {
        com.noirm.client.creator.FirstSight.seen(seen);
    }

    /** The server opened, refreshed or closed the creation screen. */
    public static void state(CreatorPackets.State state) {
        Minecraft mc = Minecraft.getInstance();
        if (state.modeEnum() == CreatorData.Mode.NONE) {
            closed();
            if (mc.screen instanceof CreatorScreen screen) {
                screen.closeFromServer();
            }
            return;
        }
        boolean wasOpen = current != null;
        current = state;
        if (!wasOpen) {
            draft = null; // a fresh session starts from the server's look
            life = new Life();
        }
        if (mc.screen instanceof CreatorScreen screen) {
            screen.update(state);
        } else {
            mc.setScreen(new CreatorScreen(state));
        }
    }

    /** A ninja card to look at; {@code reveal}: the one just made for you, shown in the room you made yourself in when that is still open. */
    public static void card(com.noirm.creator.NinjaCard card, boolean reveal) {
        Minecraft mc = Minecraft.getInstance();
        if (reveal && mc.screen instanceof CreatorScreen screen) {
            screen.reveal(card);
        } else {
            mc.setScreen(new com.noirm.client.creator.NinjaCardScreen(card, reveal));
        }
    }

    /** The look being edited: the draft so far, or the one the server suggested. */
    public static PlayerLook draft() {
        if (draft == null) {
            draft = current == null ? new PlayerLook() : current.look().copy();
        }
        return draft;
    }

    public static Life life() {
        return life;
    }

    /** What you wear on the creation screen right now, or null when it isn't open. */
    static PlayerLook worn() {
        return Minecraft.getInstance().screen instanceof CreatorScreen ? shown() : null;
    }

    public static PlayerLook shown() {
        return tried != null ? tried : draft();
    }

    public static void tryOn(PlayerLook look) {
        tried = look;
    }

    public static void setDraft(PlayerLook look) {
        draft = look;
    }

    /** The screen was closed on purpose (confirmed or cancelled): don't reopen it. */
    public static void closed() {
        current = null;
    }

    /** Someone's look: stored on their player (the renderer, hitbox and skin read it from there). */
    public static void look(CreatorPackets.LookSync packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Entity entity = mc.level.getEntity(packet.entityId());
        if (entity instanceof Player player) {
            ShinobiCapability.get(player).ifPresent(data -> {
                data.creator().setLook(packet.look());
                data.creator().setShown(packet.name());
            });
            player.refreshDisplayName();
            player.refreshDimensions();
        }
    }

    /** Reopens the screen if a newcomer closed it (the pause menu), and forgets everything on leaving. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class CreatorReopen {
        private CreatorReopen() {}

        @SubscribeEvent
        public static void clientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || current == null) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.screen == null && current.held()) {
                mc.setScreen(new CreatorScreen(current));
            }
        }

        @SubscribeEvent
        public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            closed();
        }
    }
}
