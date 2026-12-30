package com.noirm.mixin;

import com.noirm.client.speed.SmokeColumns;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A chimney's smoke is one light column ({@link SmokeColumns}) instead of dozens of puffs that each think for themselves. */
@Mixin(CampfireBlockEntity.class)
public abstract class CampfireBlockEntityMixin {
    @Inject(method = {"particleTick", "m_155318_"}, at = @At("HEAD"), cancellable = true, remap = false)
    private static void noirm$chimney(Level level, BlockPos pos, BlockState state, CampfireBlockEntity fire, CallbackInfo ci) {
        if (SmokeColumns.takes(level, pos, state)) {
            ci.cancel();
        }
    }
}
