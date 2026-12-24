package com.noirm.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Every tick, the game asks every single block inside an entity's box whether there is water in it. For somebody of ordinary size that is a dozen blocks;
 * for a falling star, a moon or Utsuro it is tens of thousands, several times over, and the whole server waits for it. So anything wider than a house front is
 * only asked round its feet: it still wades, floats and is carried by a river.
 *
 * <p>Like {@link BlockStateBaseMixin}, each method is listed under its development name and its real-game (SRG) name with {@code remap = false}.
 */
@Mixin(Entity.class)
public abstract class EntityWadeMixin {
    @Unique
    private static final double NOIRM$WIDE = 5, NOIRM$FEET = 1.5, NOIRM$HIGH = 4;

    @Unique
    private AABB noirm$whole;

    @Inject(method = {"updateInWaterStateAndDoFluidPushing()Z", "m_20073_()Z"}, at = @At("HEAD"), remap = false)
    private void noirm$onlyTheFeet(CallbackInfoReturnable<Boolean> result) {
        Entity self = (Entity) (Object) this;
        AABB box = self.getBoundingBox();
        noirm$whole = null;
        if (box.getXsize() > NOIRM$WIDE) {
            noirm$whole = box;
            double x = (box.minX + box.maxX) / 2, z = (box.minZ + box.maxZ) / 2;
            self.setBoundingBox(new AABB(x - NOIRM$FEET, box.minY, z - NOIRM$FEET, x + NOIRM$FEET, Math.min(box.maxY, box.minY + NOIRM$HIGH), z + NOIRM$FEET));
        }
    }

    @Inject(method = {"updateInWaterStateAndDoFluidPushing()Z", "m_20073_()Z"}, at = @At("RETURN"), remap = false)
    private void noirm$wholeAgain(CallbackInfoReturnable<Boolean> result) {
        if (noirm$whole != null) {
            ((Entity) (Object) this).setBoundingBox(noirm$whole);
            noirm$whole = null;
        }
    }
}
