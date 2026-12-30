package com.noirm.client.anim;

import com.noirm.Noirm;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side library of keyframe animations for NPC models. Reads the same files PlayerAnimator
 * loads for players ({@code assets/<namespace>/player_animation/*.json}) through the resource
 * manager, so resource packs and {@code F3+T} reloads apply to both.
 */
public final class NpcAnimations extends SimplePreparableReloadListener<Map<ResourceLocation, KeyframeAnimation>> {
    public static final String FOLDER = "player_animation";
    private static volatile Map<ResourceLocation, KeyframeAnimation> animations = Map.of();

    private NpcAnimations() {}

    public static KeyframeAnimation get(ResourceLocation id) {
        return id == null ? null : animations.get(id);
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
        return id == NO_GUARD ? null : animations.get(id);
    }

    private static ResourceLocation findGuard(ResourceLocation stance) {
        String path = stance.getPath();
        if (!path.startsWith("stance_")) {
            return NO_GUARD;
        }
        for (String key = path.substring("stance_".length()); !key.isEmpty(); ) {
            ResourceLocation id = new ResourceLocation(stance.getNamespace(), "guard_" + key);
            if (animations.containsKey(id)) {
                return id;
            }
            int cut = key.lastIndexOf('_');
            key = cut < 0 ? "" : key.substring(0, cut);
        }
        return NO_GUARD;
    }

    public static int count() {
        return animations.size();
    }

    /** Read beside the rest of the game's start (hundreds of files): the start waits for none of it. */
    @Override
    protected Map<ResourceLocation, KeyframeAnimation> prepare(ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, KeyframeAnimation> read = new ConcurrentHashMap<>();
        manager.listResources(FOLDER, path -> path.getPath().endsWith(".json")).entrySet().parallelStream().forEach(file -> {
            String namespace = file.getKey().getNamespace();
            try (Reader reader = file.getValue().openAsReader()) {
                // Registered under the name inside the file, as PlayerAnimator does.
                KeyframeAnimation.parse(reader).forEach((name, animation) ->
                        read.put(new ResourceLocation(namespace, name.toLowerCase(java.util.Locale.ROOT)), animation));
            } catch (Exception e) {
                Noirm.LOGGER.warn("Couldn't read NPC animation {}: {}", file.getKey(), e.toString());
            }
        });
        return read;
    }

    @Override
    protected void apply(Map<ResourceLocation, KeyframeAnimation> read, ResourceManager manager, ProfilerFiller profiler) {
        animations = read;
        GUARDS.clear();
        Noirm.LOGGER.info("Loaded {} NPC animations", read.size());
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
