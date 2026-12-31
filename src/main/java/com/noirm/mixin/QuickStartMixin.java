package com.noirm.mixin;

import com.noirm.speed.QuickStart;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** The two numbers of the wait before your own world opens. Left out beside mods that change the same two ({@link MixinChoice}). */
@Mixin(MinecraftServer.class)
public abstract class QuickStartMixin {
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
