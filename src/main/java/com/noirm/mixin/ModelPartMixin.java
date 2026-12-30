package com.noirm.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.client.SelfDrawn;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Map;

/**
 * Our bending limbs draw themselves. Speed and shader mods (Rubidium, older Embeddium, Oculus) replace how a model part draws its boxes: they keep a plain
 * copy of every box and never ask the box itself, and a {@link SelfDrawn} box is empty to them, so a player was a head without a body.
 * The low priority puts this in front of theirs: at the head of a method, the earlier mixin runs first (Oculus sits there too). (Both method names are listed, development and real game; the two private lists are
 * taken from the constructor, because a shadowed field would only have its development name.)
 */
@Mixin(value = ModelPart.class, priority = 500)
public abstract class ModelPartMixin {
    /** Null for every part that isn't ours. */
    @Unique private List<ModelPart.Cube> noirm$boxes;
    @Unique private Map<String, ModelPart> noirm$inside;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void noirm$look(List<ModelPart.Cube> cubes, Map<String, ModelPart> children, CallbackInfo ci) {
        for (ModelPart.Cube cube : cubes) {
            if (cube instanceof SelfDrawn) {
                noirm$boxes = cubes;
                noirm$inside = children;
            }
        }
    }

    @Inject(method = {"render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V",
            "m_104306_(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void noirm$render(PoseStack at, VertexConsumer out, int light, int overlay, float red, float green, float blue, float alpha, CallbackInfo ci) {
        if (noirm$boxes == null) {
            return;
        }
        ci.cancel();
        ModelPart self = (ModelPart) (Object) this;
        if (!self.visible) {
            return;
        }
        at.pushPose();
        self.translateAndRotate(at);
        if (!self.skipDraw) {
            for (ModelPart.Cube cube : noirm$boxes) {
                cube.compile(at.last(), out, light, overlay, red, green, blue, alpha);
            }
        }
        for (ModelPart child : noirm$inside.values()) {
            child.render(at, out, light, overlay, red, green, blue, alpha);
        }
        at.popPose();
    }
}
