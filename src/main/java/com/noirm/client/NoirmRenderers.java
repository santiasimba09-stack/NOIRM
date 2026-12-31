package com.noirm.client;

import com.noirm.Noirm;
import com.noirm.registry.NoirmEntities;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Registers a renderer for every NOIRM entity. Every entity type needs one, even if it draws
 * nothing — without it, the client crashes the moment the entity appears.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class NoirmRenderers {
    private NoirmRenderers() {}

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(com.noirm.clanlife.ClanRegistry.TABLET_ENTITY.get(), com.noirm.client.clan.TabletRenderer::new);
        event.registerEntityRenderer(NoirmEntities.LIFT.get(), com.noirm.client.workout.LiftRenderer::new);
        event.registerBlockEntityRenderer(com.noirm.registry.NoirmBlocks.LEAPING_HEMP_ENTITY.get(), com.noirm.client.workout.SaplingRenderer::new);
        event.registerEntityRenderer(NoirmEntities.SPARRING_NINJA.get(), SparringNinjaRenderer::new);
        event.registerEntityRenderer(com.noirm.dojutsu.kamui.KamuiRegistry.KAMUI_VORTEX.get(), com.noirm.client.eyes.KamuiVortexRenderer::new); // docs/WAVE_EYES.md
        event.registerEntityRenderer(NoirmEntities.SHADOW_CLONE.get(), ShadowCloneRenderer::new);
        // Masters are ninjas with a fixed look (their skin key comes from data/noirm/masters/).
        event.registerEntityRenderer(NoirmEntities.MASTER.get(), SparringNinjaRenderer::new);
        event.registerEntityRenderer(NoirmEntities.TRAINING_DUMMY.get(), TrainingDummyRenderer::new);
        event.registerEntityRenderer(NoirmEntities.EYE_CROW.get(), com.noirm.client.eyes.EyeCrowRenderer::new);
        event.registerEntityRenderer(com.noirm.regent.Ash.FALLING_STAR.get(), com.noirm.client.eyes.FallingStarRenderer::new);
        event.registerEntityRenderer(com.noirm.rinnegan.RinneThings.LITTLE_MOON.get(), com.noirm.client.rinnegan.LittleMoonRenderer::new);
        event.registerEntityRenderer(com.noirm.rinnegan.RinneThings.BEAST.get(), com.noirm.client.rinnegan.WheelBeastRenderer::new);
        event.registerEntityRenderer(com.noirm.rinnegan.RinneThings.BELL.get(), com.noirm.client.rinnegan.RinneBellRenderer::new);
        event.registerEntityRenderer(com.noirm.rinnegan.RinneThings.DOOR.get(), com.noirm.client.rinnegan.DoorRenderer::new);
        event.registerEntityRenderer(com.noirm.rinnegan.RinneThings.ROD.get(), com.noirm.client.rinnegan.RodRenderer::new);
        event.registerEntityRenderer(com.noirm.rinnegan.RinneThings.HUSK.get(), NoopRenderer::new); // drawn by HuskView, as one picture
        event.registerEntityRenderer(com.noirm.rinnegan.RinneThings.BREATH.get(), NoopRenderer::new);
        event.registerEntityRenderer(com.noirm.rinnegan.RinneThings.STAR.get(), NoopRenderer::new); // StarView
        event.registerEntityRenderer(com.noirm.rinnegan.RinneThings.SHADE.get(), NoopRenderer::new); // ShadeView
        event.registerEntityRenderer(NoirmEntities.TAILED_BEAST.get(), TailedBeastRenderer::new);
        event.registerEntityRenderer(NoirmEntities.VILLAGE_MERCHANT.get(), VillageMerchantRenderer::new);
        event.registerEntityRenderer(NoirmEntities.MYOBOKU_TOAD.get(), com.noirm.client.toad.ToadRenderer::new);
        event.registerEntityRenderer(NoirmEntities.SNAKE.get(), com.noirm.client.snake.SnakeRenderer::new);
        // Jutsu projectiles are drawn entirely with particles (see JutsuProjectile#trail).
        event.registerEntityRenderer(NoirmEntities.JUTSU_PROJECTILE.get(), NoopRenderer::new);
        // Seats are invisible: villagers sitting are all you see.
        event.registerEntityRenderer(NoirmEntities.SEAT.get(), NoopRenderer::new);
        event.registerEntityRenderer(com.noirm.science.Science.TRAINING_DART.get(), NoopRenderer::new); // a streak of light (particles)
        // Kunai, shuriken, senbon, explosive tags in flight or stuck in a wall.
        event.registerEntityRenderer(com.noirm.weapon.NinjaWeapons.THROWN_WEAPON.get(), ThrownWeaponRenderer::new);
        event.registerEntityRenderer(com.noirm.weapon.WardrobeArms.TRIP_WIRE.get(), com.noirm.client.wear.TripWireRenderer::new);
        // Gore: a severed arm, leg or head in the victim's skin and armor.
        event.registerEntityRenderer(NoirmEntities.SEVERED_LIMB.get(), SeveredLimbRenderer::new);
        // Wood Release: clones of bark, the Wood Dragon and the Thousand-Arm Colossus (drawn as bark boxes).
        event.registerEntityRenderer(NoirmEntities.WOOD_CLONE.get(), WoodReleaseRenderers.CloneRenderer::new);
        event.registerEntityRenderer(NoirmEntities.WOOD_DRAGON.get(), WoodReleaseRenderers.DragonRenderer::new);
        event.registerEntityRenderer(NoirmEntities.WOOD_COLOSSUS.get(), WoodReleaseRenderers.ColossusRenderer::new);
        // Senjutsu: the hermit's restless spirits (a vex body for now, trailing grey-green motes).
        event.registerEntityRenderer(NoirmEntities.NATURE_SPIRIT.get(), net.minecraft.client.renderer.entity.VexRenderer::new);
        // The Inuzuka ninja hound: our own jointed model, one per growth stage (tools/houndgen, docs/INUZUKA.md).
        event.registerEntityRenderer(com.noirm.hound.HoundRegistry.NINJA_HOUND.get(), com.noirm.client.hound.HoundRenderer::new);
        // The Aburame (docs/ABURAME.md): swarms of voxel beetles, insect clones, the Giant Insect, wild insects.
        event.registerEntityRenderer(com.noirm.aburame.AburameRegistry.INSECT_SWARM.get(), com.noirm.client.aburame.InsectSwarmRenderer::new);
        event.registerEntityRenderer(com.noirm.aburame.AburameRegistry.INSECT_CLONE.get(), com.noirm.client.aburame.AburameRenderers.Clone::new);
        event.registerEntityRenderer(com.noirm.aburame.AburameRegistry.GIANT_INSECT.get(), com.noirm.client.aburame.AburameRenderers.Giant::new);
        event.registerEntityRenderer(com.noirm.aburame.AburameRegistry.WILD_INSECT.get(), com.noirm.client.aburame.AburameRenderers.Wild::new);
    }
}
