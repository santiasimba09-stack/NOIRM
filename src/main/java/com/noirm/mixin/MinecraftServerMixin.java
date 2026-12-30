package com.noirm.mixin;

import com.noirm.time.TimeFlow;
import com.noirm.speed.QuickStart;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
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

    /** Entering your own world waits for the nearest land only ({@link com.noirm.speed.QuickStart}). */
    @ModifyConstant(method = {"prepareLevels(Lnet/minecraft/server/level/progress/ChunkProgressListener;)V", "m_129940_(Lnet/minecraft/server/level/progress/ChunkProgressListener;)V"},
            constant = @Constant(intValue = 11), remap = false)
    private int noirm$spawnReach(int plain) {
        return QuickStart.reach((MinecraftServer) (Object) this, plain);
    }

    @ModifyConstant(method = {"prepareLevels(Lnet/minecraft/server/level/progress/ChunkProgressListener;)V", "m_129940_(Lnet/minecraft/server/level/progress/ChunkProgressListener;)V"},
            constant = @Constant(intValue = 441), remap = false)
    private int noirm$spawnReady(int plain) {
        return QuickStart.ready(plain);
    }
}
