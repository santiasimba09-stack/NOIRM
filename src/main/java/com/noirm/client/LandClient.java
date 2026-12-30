package com.noirm.client;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The NOIRM world type on the client (world wave 1):
 * <ul>
 *   <li>the Create World screen starts on the NOIRM world type (config {@code world.noirmWorldDefault});
 *   the vanilla types stay one click away, and re-creating an existing world keeps its type;</li>
 *   <li>the Water lands' mist: the fog closes in while you're in the Mist Isles or on the Mist Sea.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class LandClient {
    public static final ResourceKey<WorldPreset> NOIRM_PRESET = ResourceKey.create(Registries.WORLD_PRESET, Noirm.id("noirm"));
    private static final ResourceKey<Biome> MIST_ISLES = ResourceKey.create(Registries.BIOME, Noirm.id("mist_isles"));
    private static final ResourceKey<Biome> MIST_SEA = ResourceKey.create(Registries.BIOME, Noirm.id("mist_sea"));
    /** How far you see in the thickest mist (blocks). */
    public static final float MIST_FAR = 56f;

    private static final Set<CreateWorldScreen> SET_UP = Collections.newSetFromMap(new WeakHashMap<>());
    private static float mist;

    /** The world type a fresh Create World screen starts with (Senrigan puts its own here). */
    public static net.minecraft.resources.ResourceKey<net.minecraft.world.level.levelgen.presets.WorldPreset> newWorlds = NOIRM_PRESET;

    private LandClient() {}

    @SubscribeEvent
    public static void createWorld(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof CreateWorldScreen screen) || !SET_UP.add(screen) || !NoirmConfig.NOIRM_WORLD_DEFAULT.get()) {
            return;
        }
        WorldCreationUiState state = screen.getUiState();
        var current = state.getWorldType().preset();
        if (current == null || !current.is(WorldPresets.NORMAL)) {
            return; // re-creating a world, or the player already chose
        }
        state.getSettings().worldgenLoadContext().registryOrThrow(Registries.WORLD_PRESET).getHolder(newWorlds)
                .ifPresent(holder -> state.setWorldType(new WorldCreationUiState.WorldTypeEntry(holder)));
    }

    /** Whether the screen is about to make a world of a type of ours. */
    public static boolean ours(CreateWorldScreen screen) {
        var preset = screen.getUiState().getWorldType().preset();
        return preset != null && preset.unwrapKey().map(k -> k.equals(NOIRM_PRESET) || k.equals(newWorlds)).orElse(false);
    }

    @SubscribeEvent
    public static void fog(ViewportEvent.RenderFog event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) {
            return;
        }
        var biome = mc.level.getBiome(event.getCamera().getBlockPosition());
        boolean misty = biome.is(MIST_ISLES) || biome.is(MIST_SEA);
        mist += ((misty ? 1f : 0f) - mist) * 0.02f;
        if (mist < 0.01f) {
            return;
        }
        float far = Math.min(event.getFarPlaneDistance(), net.minecraft.util.Mth.lerp(mist, event.getFarPlaneDistance(), MIST_FAR));
        event.setFarPlaneDistance(far);
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), far * 0.1f));
        event.setCanceled(true);
    }
}
