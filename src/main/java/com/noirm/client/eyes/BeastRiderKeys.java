package com.noirm.client.eyes;

import com.noirm.Noirm;
import com.noirm.biju.BeastRide;
import com.noirm.entity.TailedBeast;
import com.noirm.genjutsu.GazePackets;
import com.noirm.network.NoirmNetwork;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** On the head of a tailed beast your attack is its claw and your use is its ball. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class BeastRiderKeys {
    private BeastRiderKeys() {}

    private static long last;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void beastRiderClicks(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.player.getVehicle() instanceof TailedBeast) || event.isPickBlock()) {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(event.isAttack());
        if (mc.player.tickCount - last >= 4 || mc.player.tickCount < last) { // a held button isn't a flood of packets
            last = mc.player.tickCount;
            NoirmNetwork.sendToServer(new GazePackets.BeastOrder((byte) (event.isAttack() ? BeastRide.CLAW : BeastRide.BALL)));
        }
    }
}
