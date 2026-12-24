package com.noirm.client;

import com.mojang.blaze3d.shaders.BlendMode;
import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Puts the game's memory of "how the last shader mixed its colours" back to the usual. The game only updates that memory when a shader
 * that covers is followed by one that mixes (or the other way round); so when a covering shader (Utsuro's wood, a falling star) is
 * followed by a shader with its own way of mixing, the memory stays on that one, and from then on every ordinary shader sets the
 * mixing again in the middle of its own draw. The vignette then came out as one black sheet over the whole view, for as long as
 * nothing else changed the memory. Call {@link #settle} after drawing with a shader that mixes in its own way.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class FreshScreen {
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void freshScreen(RenderGuiEvent.Pre event) {
        settle();
    }

    public static void settle() {
        ShaderInstance plain = GameRenderer.getPositionTexShader();
        if (plain != null) {
            new BlendMode().apply(); // covers: the next one that mixes is remembered
            plain.apply();
            plain.clear();
            RenderSystem.defaultBlendFunc();
        }
    }

    private FreshScreen() {
    }
}
