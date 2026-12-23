package com.noirm.mixin;

import com.noirm.time.TimeFlow;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/** A single-player world leaves out ticks while its player's eyes slow time ({@link TimeFlow}). */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = {"tickServer(Ljava/util/function/BooleanSupplier;)V", "m_5705_(Ljava/util/function/BooleanSupplier;)V"}, at = @At("HEAD"),
            cancellable = true, remap = false, require = 0)
    private void noirm$slowTime(BooleanSupplier haveTime, CallbackInfo info) {
        if (TimeFlow.skips((MinecraftServer) (Object) this)) {
            info.cancel();
        }
    }
}
