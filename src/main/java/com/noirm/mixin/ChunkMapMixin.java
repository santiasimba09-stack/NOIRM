package com.noirm.mixin;

import com.noirm.speed.Saving;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The five-minute save leaves the land to the game's own slow saving, a few pieces every tick ({@link Saving}). */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {
    @Inject(method = {"saveAllChunks(Z)V", "m_140318_(Z)V"}, at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void noirm$noSweep(boolean flush, CallbackInfo info) {
        if (!flush && Saving.leavesItToTheTicks()) {
            info.cancel();
        }
    }
}
