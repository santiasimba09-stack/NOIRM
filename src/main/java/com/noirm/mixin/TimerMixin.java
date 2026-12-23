package com.noirm.mixin;

import com.noirm.time.TimeFlow;
import net.minecraft.client.Timer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The client's ticks and the frames between them follow {@link TimeFlow}'s clock. */
@Mixin(Timer.class)
public abstract class TimerMixin {
    @ModifyVariable(method = {"advanceTime(J)I", "m_92525_(J)I"}, at = @At("HEAD"), argsOnly = true, ordinal = 0, remap = false, require = 0)
    private long noirm$clock(long now) {
        return TimeFlow.clock(now);
    }
}
