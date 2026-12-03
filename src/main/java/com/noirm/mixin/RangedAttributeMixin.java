package com.noirm.mixin;

import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla caps max health at 1024; the NOIRM health curve (wave "feel") goes past it for legends and bosses.
 * Max health is clamped to {@code HealthCurve.HEALTH_CAP} instead. Listed under both names with {@code remap = false}
 * like the other mixins, so no refmap is needed.
 */
@Mixin(RangedAttribute.class)
public abstract class RangedAttributeMixin {
    @Inject(method = {"sanitizeValue(D)D", "m_6740_(D)D"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void noirm$healthCap(double value, CallbackInfoReturnable<Double> result) {
        RangedAttribute self = (RangedAttribute) (Object) this;
        if ("attribute.name.generic.max_health".equals(self.getDescriptionId())) {
            result.setReturnValue(Double.isNaN(value) ? self.getMinValue()
                    : Math.max(self.getMinValue(), Math.min(com.noirm.health.HealthCurve.HEALTH_CAP, value)));
        }
    }
}
