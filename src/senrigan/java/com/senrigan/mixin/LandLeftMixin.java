package com.senrigan.mixin;

import com.senrigan.client.far.FarView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The far view remembers a chunk while its light is still there. (The game's own event stays silent after a jump far away.) */
@Mixin(ClientPacketListener.class)
public abstract class LandLeftMixin {
    @Inject(method = {"handleForgetLevelChunk(Lnet/minecraft/network/protocol/game/ClientboundForgetLevelChunkPacket;)V",
            "m_5729_(Lnet/minecraft/network/protocol/game/ClientboundForgetLevelChunkPacket;)V"}, at = @At("HEAD"), remap = false)
    private void senrigan$left(ClientboundForgetLevelChunkPacket packet, CallbackInfo info) {
        if (Minecraft.getInstance().isSameThread()) {
            FarView.left(packet.getX(), packet.getZ());
        }
    }
}
