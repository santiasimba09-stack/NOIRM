package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.world.lands.MyobokuToad;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.FrogRenderer;
import net.minecraft.world.entity.animal.frog.Frog;

/** The Myōboku toad: vanilla's frog, drawn half again as big (a placeholder until the toads get their own model). */
public class MyobokuToadRenderer extends FrogRenderer {
    public MyobokuToadRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius *= MyobokuToad.SCALE;
    }

    @Override
    protected void scale(Frog frog, PoseStack pose, float partialTick) {
        pose.scale(MyobokuToad.SCALE, MyobokuToad.SCALE, MyobokuToad.SCALE);
    }
}
