package com.noirm.client.vfx;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.noirm.Noirm;
import com.noirm.vfx.fx.CloakDef;
import com.noirm.vfx.fx.EffectDef;
import com.noirm.vfx.fx.Tones;
import com.noirm.vfx.fx.VfxFiles;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.Reader;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The effect files on the client (docs/WAVE_UNIQUE_RUNS.md wave 4): {@code assets/noirm/vfx/effects/*.json}
 * ({@link EffectDef}) and {@code assets/noirm/vfx/cloak/<beast>.json} ({@link CloakDef}). Loaded with the resource
 * packs, so a pack can override any of them and F3+T reloads them. A broken file is logged and skipped.
 */
public final class VfxDefs implements ResourceManagerReloadListener {
    private static final Map<String, EffectDef> EFFECTS = new TreeMap<>();
    private static final CloakDef[] CLOAKS = new CloakDef[10];
    /** Used when a beast's file is missing: Kurama's colours. */
    static final CloakDef FALLBACK = new CloakDef(9, "fallback", new Tones(0xFFE6A0, 0xFF6A14, 0xB41808),
            new Tones(0xFF5A3A, 0x5A0A0C, 0x140204), new Tones(0xFFFCE0, 0xFFC21A, 0xFF7A00), CloakDef.Shell.DEFAULT,
            CloakDef.Tail.DEFAULT, List.of("fox_ears"), "bubble");

    private static final Map<String, com.noirm.aura.AuraShapeDef> AURA_SHAPES = new TreeMap<>();

    /** A shaped aura's outline ({@code assets/noirm/vfx/aura_shapes/<id>.json}), or null. */
    public static com.noirm.aura.AuraShapeDef auraShape(String id) {
        return AURA_SHAPES.get(id);
    }

    public static EffectDef effect(String id) {
        return EFFECTS.get(id);
    }

    public static Iterable<String> effectIds() {
        return EFFECTS.keySet();
    }

    public static CloakDef cloak(int beast) {
        CloakDef def = beast >= 1 && beast <= 9 ? CLOAKS[beast] : null;
        return def != null ? def : FALLBACK;
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        EFFECTS.clear();
        java.util.Arrays.fill(CLOAKS, null);
        EFFECTS.putAll(load(manager, VfxFiles.EFFECTS, EffectDef.CODEC));
        for (CloakDef def : load(manager, VfxFiles.CLOAKS, CloakDef.CODEC).values()) {
            CLOAKS[def.beast()] = def;
        }
        AURA_SHAPES.clear();
        AURA_SHAPES.putAll(load(manager, com.noirm.aura.AuraShapeDef.FOLDER, com.noirm.aura.AuraShapeDef.CODEC));
        Noirm.LOGGER.info("NOIRM effects: {} effect files, {} cloaks, {} aura shapes", EFFECTS.size(),
                java.util.Arrays.stream(CLOAKS).filter(java.util.Objects::nonNull).count(), AURA_SHAPES.size());
    }

    private static <T> Map<String, T> load(ResourceManager manager, String folder, Codec<T> codec) {
        Map<String, T> out = new TreeMap<>();
        Map<ResourceLocation, Resource> found = manager.listResources(folder,
                id -> id.getNamespace().equals(Noirm.MOD_ID) && id.getPath().endsWith(".json"));
        for (Map.Entry<ResourceLocation, Resource> e : found.entrySet()) {
            String path = e.getKey().getPath();
            String id = path.substring(folder.length() + 1, path.length() - ".json".length());
            try (Reader reader = e.getValue().openAsReader()) {
                JsonElement json = JsonParser.parseReader(reader);
                codec.parse(JsonOps.INSTANCE, json)
                        .resultOrPartial(err -> Noirm.LOGGER.warn("NOIRM effect file {} is broken: {}", path, err))
                        .ifPresent(v -> out.put(id, v));
            } catch (Exception ex) {
                Noirm.LOGGER.warn("NOIRM effect file {} could not be read: {}", path, ex.getMessage());
            }
        }
        return out;
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class VfxDefsRegistration {
        private VfxDefsRegistration() {}

        @SubscribeEvent
        public static void registerVfxDefs(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener(new VfxDefs());
        }
    }
}
