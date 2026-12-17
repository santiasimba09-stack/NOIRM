package com.noirm.client.anim;

import com.noirm.Noirm;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

/**
 * Client-side library of keyframe animations for NPC models. Reads the same files PlayerAnimator
 * loads for players ({@code assets/<namespace>/player_animation/*.json}) through the resource
 * manager, so resource packs and {@code F3+T} reloads apply to both.
 */
public final class NpcAnimations implements ResourceManagerReloadListener {
    public static final String FOLDER = "player_animation";
    private static final Map<ResourceLocation, KeyframeAnimation> ANIMATIONS = new HashMap<>();

    private NpcAnimations() {}

    public static KeyframeAnimation get(ResourceLocation id) {
        return id == null ? null : ANIMATIONS.get(id);
    }

    /** Stance id → its style's own guard animation id, or {@link #NO_GUARD}; rebuilt on every reload. */
    private static final Map<ResourceLocation, ResourceLocation> GUARDS = new HashMap<>();
    private static final ResourceLocation NO_GUARD = new ResourceLocation(Noirm.MOD_ID, "none");

    /**
     * The guard pose of the style a stance belongs to: {@code guard_<style>} (Water Stream's open lead palm,
     * {@code guard_water_stream}) for any of its stances ({@code stance_water_stream_still} tries
     * {@code guard_water_stream_still}, then {@code guard_water_stream}, then {@code guard_water}), or null for the shared
     * guard. Data-driven: a style gets its own guard by shipping the animation.
     */
    public static KeyframeAnimation guardFor(ResourceLocation stance) {
        if (stance == null) {
            return null;
        }
        ResourceLocation id = GUARDS.computeIfAbsent(stance, NpcAnimations::findGuard);
        return id == NO_GUARD ? null : ANIMATIONS.get(id);
    }

    private static ResourceLocation findGuard(ResourceLocation stance) {
        String path = stance.getPath();
        if (!path.startsWith("stance_")) {
            return NO_GUARD;
        }
        for (String key = path.substring("stance_".length()); !key.isEmpty(); ) {
            ResourceLocation id = new ResourceLocation(stance.getNamespace(), "guard_" + key);
            if (ANIMATIONS.containsKey(id)) {
                return id;
            }
            int cut = key.lastIndexOf('_');
            key = cut < 0 ? "" : key.substring(0, cut);
        }
        return NO_GUARD;
    }

    public static int count() {
        return ANIMATIONS.size();
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        ANIMATIONS.clear();
        GUARDS.clear();
        Map<ResourceLocation, Resource> files = manager.listResources(FOLDER, path -> path.getPath().endsWith(".json"));
        for (Map.Entry<ResourceLocation, Resource> file : files.entrySet()) {
            String namespace = file.getKey().getNamespace();
            try (Reader reader = file.getValue().openAsReader()) {
                // Registered under the name inside the file, as PlayerAnimator does.
                KeyframeAnimation.parse(reader).forEach((name, animation) ->
                        ANIMATIONS.put(new ResourceLocation(namespace, name.toLowerCase(java.util.Locale.ROOT)), animation));
            } catch (Exception e) {
                Noirm.LOGGER.warn("Couldn't read NPC animation {}: {}", file.getKey(), e.toString());
            }
        }
        Noirm.LOGGER.info("Loaded {} NPC animations", ANIMATIONS.size());
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class NpcAnimationReloadRegistration {
        private NpcAnimationReloadRegistration() {}

        @SubscribeEvent
        public static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener(new NpcAnimations());
        }
    }
}
