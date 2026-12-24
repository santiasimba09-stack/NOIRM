package com.noirm.client.rinnegan;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraftforge.client.event.RenderLevelStageEvent;

import java.util.function.BiConsumer;

/**
 * Draws loose things into the world late in the frame. At that point the camera's turn is already in the model-view matrix, and the event's
 * own stack carries it too: it has to be taken out of one of them, or everything ends up behind the viewer.
 */
final class WorldDraw {
    private WorldDraw() {}

    /** The stack stands at the world's origin: draw at world coordinates. */
    static void draw(RenderLevelStageEvent event, BiConsumer<PoseStack, MultiBufferSource.BufferSource> work) {
        PoseStack view = RenderSystem.getModelViewStack();
        view.pushPose();
        view.setIdentity();
        RenderSystem.applyModelViewMatrix();
        PoseStack stack = event.getPoseStack();
        var eye = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        stack.pushPose();
        stack.translate(-eye.x, -eye.y, -eye.z);
        try {
            work.accept(stack, buffers);
        } finally {
            buffers.endBatch();
            stack.popPose();
            view.popPose();
            RenderSystem.applyModelViewMatrix();
        }
    }
}
