package com.noirm.client.wear;

import com.noirm.Noirm;
import com.noirm.client.DrapeLayer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** Armour stands, zombies, skeletons and other mods' people show our clothes too. Our own ninjas and villagers have the layers already. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class WearOnOthers {
    private WearOnOthers() {}

    @SubscribeEvent
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void dressEverybody(EntityRenderersEvent.AddLayers event) {
        for (EntityType<?> type : ForgeRegistries.ENTITY_TYPES) {
            if (type == EntityType.PLAYER || Noirm.MOD_ID.equals(EntityType.getKey(type).getNamespace())) {
                continue;
            }
            Object renderer;
            try {
                renderer = event.getRenderer((EntityType) type);
            } catch (RuntimeException e) {
                continue;
            }
            if (renderer instanceof LivingEntityRenderer living && living.getModel() instanceof HumanoidModel) {
                add((LivingEntityRenderer<LivingEntity, HumanoidModel<LivingEntity>>) living);
            }
        }
    }

    private static void add(LivingEntityRenderer<LivingEntity, HumanoidModel<LivingEntity>> renderer) {
        renderer.addLayer(new SkinLayer<>(renderer, false));
        renderer.addLayer(new WearLayer<>(renderer));
        renderer.addLayer(new DrapeLayer<>(renderer));
    }
}
