package com.noirm.client;

import com.noirm.Noirm;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Hands the screen over clean before the interface is drawn. The game remembers how the last shader mixed its colours, and the first
 * shader that mixes them another way sets it again in the middle of its own draw. In first person the hand takes that turn; in third
 * person the vignette is next, and it came out as one black sheet over the whole view whenever a giant (Utsuro, a Kagemori) or a
 * star had been the last thing in the world to be drawn. A plain shader takes the turn here, so nobody sees it.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class FreshScreen {
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void freshScreen(RenderGuiEvent.Pre event) {
        ShaderInstance plain = GameRenderer.getPositionTexShader();
        if (plain != null) {
            plain.apply();
            plain.clear();
        }
    }

    private FreshScreen() {
    }
}
