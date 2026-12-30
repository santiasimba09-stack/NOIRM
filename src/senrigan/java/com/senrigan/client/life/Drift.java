package com.senrigan.client.life;

import com.senrigan.Senrigan;
import com.senrigan.net.SenriganNet;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Rivers carry your boat along; you only have to steer. */
@Mod.EventBusSubscriber(modid = Senrigan.ID, value = Dist.CLIENT)
public final class Drift {
    private static float toX, toZ, x, z;
    private static int age = 99;

    private Drift() {}

    public static void now(SenriganNet.Current c) {
        toX = c.x();
        toZ = c.z();
        age = 0;
    }

    @SubscribeEvent
    public static void drift(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.START || mc.player == null || mc.isPaused()) {
            return;
        }
        boolean on = ++age < 30 && mc.player.getVehicle() instanceof Boat b && b.getControllingPassenger() == mc.player && b.isInWater();
        x += ((on ? toX : 0) - x) * .12f;
        z += ((on ? toZ : 0) - z) * .12f;
        if (on) {
            Boat boat = (Boat) mc.player.getVehicle();
            boat.setDeltaMovement(boat.getDeltaMovement().add(x, 0, z));
        }
    }
}
