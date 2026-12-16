package com.noirm.client.eyes;

import com.noirm.Noirm;
import com.noirm.dojutsu.kamui.Kamui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Walking through walls while Kamui-phased (the right eye). The client owns the player's movement, so the pass
 * happens here: pressing forward into a wall for a few ticks puts you on the far side ({@link Kamui#wallExit}, up to
 * {@link Kamui#WALL_REACH} blocks). The server keeps a phased player's physics off ({@code Kamui.playerTick}), so it
 * takes the move instead of pulling you back.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class ClientPhaseWalls {
    /** Ticks of pressing into a wall before you pass (a brush against a wall doesn't). */
    static final int PRESS_TICKS = 3;
    private static int pressing;

    private ClientPhaseWalls() {}

    @SubscribeEvent
    public static void phaseWallsTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.isPaused() || ClientEyes.state().phaseTicks() <= 0) {
            pressing = 0;
            return;
        }
        boolean forward = player.input != null && player.input.forwardImpulse > 0.1f;
        if (!player.horizontalCollision || !forward) {
            pressing = 0;
            return;
        }
        if (++pressing < PRESS_TICKS) {
            return;
        }
        pressing = 0;
        Vec3 from = player.position();
        Vec3 to = Kamui.wallExit(player);
        if (to == null) {
            return;
        }
        player.setPos(to.x, to.y, to.z);
        KamuiTwist.start(player);
        for (int i = 0; i < 12; i++) {
            double t = i / 11.0;
            Vec3 at = from.lerp(to, t).add(0, 0.4 + player.getRandom().nextDouble() * 1.2, 0);
            mc.level.addParticle(ParticleTypes.REVERSE_PORTAL, at.x, at.y, at.z, 0, 0.02, 0);
        }
    }
}
