package com.noirm.mixin;

import com.noirm.speed.QuickStart;
import net.minecraft.server.level.progress.LoggerChunkProgressListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The loading screen counts to 100 % although fewer chunks are waited for ({@link QuickStart}). */
@Mixin(LoggerChunkProgressListener.class)
public abstract class LoggerChunkProgressListenerMixin {
    @Inject(method = {"getProgress()I", "m_9636_()I"}, at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private void noirm$percent(CallbackInfoReturnable<Integer> info) {
        info.setReturnValue(QuickStart.percent(info.getReturnValueI()));
    }
}
