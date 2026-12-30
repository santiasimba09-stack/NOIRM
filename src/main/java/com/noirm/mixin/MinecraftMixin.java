package com.noirm.mixin;

import com.noirm.client.speed.Rest;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Few frames while the player looks at another window ({@link Rest}). */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = {"getFramerateLimit()I", "m_91275_()I"}, at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private void noirm$rest(CallbackInfoReturnable<Integer> info) {
        int plain = info.getReturnValueI(), limit = Rest.limit(plain);
        if (limit != plain) {
            info.setReturnValue(limit);
        }
    }
}
