package com.noirm.mixin;

import com.mojang.serialization.Lifecycle;
import com.noirm.client.LandClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Our own world types don't ask whether you really want "experimental settings". */
@Mixin(WorldOpenFlows.class)
public abstract class WorldOpenFlowsMixin {
    @Inject(method = {"confirmWorldCreation(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/gui/screens/worldselection/CreateWorldScreen;Lcom/mojang/serialization/Lifecycle;Ljava/lang/Runnable;Z)V",
            "m_269260_(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/gui/screens/worldselection/CreateWorldScreen;Lcom/mojang/serialization/Lifecycle;Ljava/lang/Runnable;Z)V"},
            at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void noirm$ours(Minecraft mc, CreateWorldScreen screen, Lifecycle lifecycle, Runnable go, boolean skip, CallbackInfo info) {
        if (LandClient.ours(screen)) {
            info.cancel();
            go.run();
        }
    }
}
