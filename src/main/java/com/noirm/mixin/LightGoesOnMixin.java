package com.noirm.mixin;

import com.noirm.speed.LightWork;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The world's light is worked out by one task that puts itself in line again when it is done. When memory ran out in the middle of it, it never did,
 * and the next chunk somebody needed was waited for until the end of time (the owner's world froze for good, 2026-12-31). Now the work stays in
 * its list and is tried again. Twice, for the names the workbench uses and the ones of the finished game.
 */
@Mixin(ThreadedLevelLightEngine.class)
public abstract class LightGoesOnMixin {
    @Redirect(method = "lambda$tryScheduleUpdate$27", remap = false, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ThreadedLevelLightEngine;runUpdate()V", remap = false))
    private void noirm$runUpdate(ThreadedLevelLightEngine self) {
        LightWork.run(self);
    }

    @Redirect(method = "m_215156_", remap = false, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ThreadedLevelLightEngine;m_9366_()V", remap = false))
    private void noirm$runUpdateSrg(ThreadedLevelLightEngine self) {
        LightWork.run(self);
    }
}
