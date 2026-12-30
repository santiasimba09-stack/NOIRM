package com.senrigan.client.wild;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.client.model.BakedBbModel;
import com.noirm.client.model.BbModels;
import com.noirm.client.model.CreatureRig;
import com.senrigan.Senrigan;
import com.senrigan.wild.WildBeast;
import com.senrigan.wild.WildKind;
import com.senrigan.wild.WildRegistry;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Draws the new land's animals from their Blockbench models, posed by {@link WildRig}, with NOIRM's ink line round them. */
public final class WildRenderer extends MobRenderer<WildBeast, net.minecraft.client.model.PigModel<WildBeast>> {
    private static final Map<Integer, WildRig.State> STATES = new HashMap<>();
    private static final Set<String> NO_LINE = Set.of();

    private final WildKind kind;
    private final ResourceLocation model, young, texture;

    WildRenderer(EntityRendererProvider.Context context, WildKind kind) {
        // (The pig's model is never drawn: MobRenderer brings leads and names.)
        super(context, new net.minecraft.client.model.PigModel<>(context.bakeLayer(net.minecraft.client.model.geom.ModelLayers.PIG)), 0);
        this.kind = kind;
        model = Senrigan.id(kind.id());
        young = kind == WildKind.BOAR ? Senrigan.id("boar_young") : model;
        texture = Senrigan.id("textures/entity/wild/" + kind.id() + ".png");
    }

    @Override
    public ResourceLocation getTextureLocation(WildBeast beast) {
        return texture;
    }

    @Override
    public boolean shouldRender(WildBeast beast, Frustum frustum, double x, double y, double z) {
        return beast.shouldRender(x, y, z) && frustum.isVisible(beast.getBoundingBox().inflate(kind == WildKind.GIANT_CENTIPEDE ? 9 : kind == WildKind.GIANT_SALAMANDER ? 3 : 1));
    }

    @Override
    public void render(WildBeast beast, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        boolean baby = beast.isBaby();
        BakedBbModel body = BbModels.get(baby ? young : model);
        if (body == null || beast.isInvisible()) {
            return;
        }
        WildRig.State s = STATES.computeIfAbsent(beast.getId(), id -> new WildRig.State(beast.getUUID().getLeastSignificantBits()));
        float ticks = beast.tickCount + partial, size = kind.scale * (baby ? .5f : 1), bodyYaw = Mth.rotLerp(partial, beast.yBodyRotO, beast.yBodyRot);
        remember(beast, s, partial, ticks, bodyYaw, size);
        shadowRadius = beast.getBbWidth() * .5f;
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(180 - bodyYaw));
        if (beast.deathTime > 0) {
            stack.mulPose(Axis.ZP.rotationDegrees(Math.min(1, Mth.sqrt((beast.deathTime + partial - 1) / 20f * 1.6f)) * (kind == WildKind.GIANT_CENTIPEDE ? 180 : 90)));
        }
        stack.scale(size, size, size);
        WildRig.pose(body, kind, s, ticks / 20f, baby);
        if (kind == WildKind.GIANT_CENTIPEDE) {
            WildRig.lay(body, s, new Matrix3f().rotationY(-(180 - bodyYaw) * Mth.DEG_TO_RAD), size, ticks / 20f);
        }
        ResourceLocation skin = body.texture == null ? texture : body.texture;
        body.render(stack, buffers.getBuffer(RenderType.entityCutoutNoCull(skin)), light, LivingEntityRenderer.getOverlayCoords(beast, 0), 1, 1, 1, 1);
        int lod = CreatureRig.lod(beast, size);
        if (lod < 2) {
            float px = Mth.clamp(.0022f * (float) Math.sqrt(entityRenderDispatcher.distanceToSqr(beast)) * 16 / size, .05f, .28f);
            body.renderOutline(stack, buffers.getBuffer(RenderType.entityCutout(skin)), light, px, .05f, .035f, .03f, NO_LINE);
        }
        stack.popPose();
        if (shouldShowName(beast)) {
            renderNameTag(beast, beast.getDisplayName(), stack, buffers, light);
        }
    }

    private void remember(WildBeast beast, WildRig.State s, float partial, float ticks, float bodyYaw, float size) {
        float dt = s.lastTicks < 0 ? 0 : Mth.clamp((ticks - s.lastTicks) / 20f, 0, .1f);
        boolean first = s.lastTicks < 0;
        s.lastTicks = ticks;
        s.act = beast.act();
        s.age = (int) beast.level().getGameTime() - beast.since() + partial;
        for (int i = 0; i < s.w.length; i++) {
            float want = i == s.act ? 1 : 0;
            s.w[i] = first ? want : CreatureRig.approach(s.w[i], want, dt, i == WildBeast.DEAD || i == WildBeast.CHARGE || i == WildBeast.BITE ? .07f : i == WildBeast.SLEEP || i == WildBeast.SIT ? .35f : .2f);
        }
        float speed = (float) Math.sqrt(Mth.square(beast.getX() - beast.xo) + Mth.square(beast.getZ() - beast.zo));
        s.run = CreatureRig.approach(s.run, Mth.clamp(speed / (kind == WildKind.GIANT_SALAMANDER ? .14f : .36f), 0, 1), dt, .12f);
        float leg = switch (kind) {
            case BOAR -> .52f;
            case TANUKI -> .33f;
            case MONKEY -> .55f;
            case GIANT_SALAMANDER -> .8f;
            case GIANT_CENTIPEDE -> .5f;
        } * size;
        s.phase += speed * 20 * dt * Mth.HALF_PI / Math.max(.1f, Mth.lerp(s.run, .35f, 1) * .75f * leg);
        s.swim = CreatureRig.approach(s.swim, beast.isInWater() || s.act == WildBeast.CLING && Math.abs(beast.getY() - beast.yo) > .03 ? 1 : 0, dt, .25f);
        float head = Mth.wrapDegrees(Mth.rotLerp(partial, beast.yHeadRotO, beast.yHeadRot) - bodyYaw);
        s.lookYaw = CreatureRig.approach(s.lookYaw, Mth.clamp(head, -60, 60) * Mth.DEG_TO_RAD, dt, .14f);
        s.lookPitch = CreatureRig.approach(s.lookPitch, Mth.clamp(Mth.lerp(partial, beast.xRotO, beast.getXRot()), -35, 35) * Mth.DEG_TO_RAD, dt, .18f);
        if (kind == WildKind.GIANT_CENTIPEDE) {
            Vec3 now = beast.getPosition(partial);
            WildRig.trace(s, now, bodyYaw * Mth.DEG_TO_RAD);
        }
    }

    @Mod.EventBusSubscriber(modid = Senrigan.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class WildRendererSetup {
        private WildRendererSetup() {}

        @SubscribeEvent
        public static void wildRenderers(EntityRenderersEvent.RegisterRenderers event) {
            WildRegistry.ALL.forEach((kind, type) -> event.registerEntityRenderer(type.get(), c -> new WildRenderer(c, kind)));
        }
    }

    @Mod.EventBusSubscriber(modid = Senrigan.ID, value = Dist.CLIENT)
    public static final class WildRendererCleanup {
        private WildRendererCleanup() {}

        @SubscribeEvent
        public static void wildLeaves(EntityLeaveLevelEvent event) {
            if (event.getLevel().isClientSide()) {
                STATES.remove(event.getEntity().getId());
            }
        }
    }
}
