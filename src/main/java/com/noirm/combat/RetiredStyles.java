package com.noirm.combat;

import com.mojang.serialization.Codec;
import com.noirm.Noirm;
import com.noirm.data.CodecJsonLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * The old styles the redesign replaced (A1, A12), and the new style each one became:
 * {@code data/noirm/combat/retired_styles/*.json}, {@code "old": "new"}. Their files stay in the archive (their moves
 * and poses can be reused, and {@link CombatData#style} still finds them), but nobody can pick, learn or roll them any
 * more: a save that knew one knows its successor. Taking a line out of the file brings that style back.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RetiredStyles {
    private static final Codec<Map<String, ResourceLocation>> CODEC = Codec.unboundedMap(Codec.STRING, ResourceLocation.CODEC);
    private static Map<ResourceLocation, ResourceLocation> successors = Map.of();

    private RetiredStyles() {}

    public static boolean isRetired(ResourceLocation style) {
        return successors.containsKey(style);
    }

    /** {@code style}, or what it became if it is retired. */
    public static ResourceLocation current(ResourceLocation style) {
        return style == null ? null : successors.getOrDefault(style, style);
    }

    /** Whether {@code known} (a saved style id) counts as {@code style} today. */
    static boolean became(String known, ResourceLocation style) {
        ResourceLocation id = ResourceLocation.tryParse(known);
        return id != null && style.equals(successors.get(id));
    }

    public static Map<ResourceLocation, ResourceLocation> all() {
        return successors;
    }

    @SubscribeEvent
    public static void retiredStyles(AddReloadListenerEvent event) {
        event.addListener(new CodecJsonLoader<>("combat/retired_styles", CODEC, loaded -> {
            Map<ResourceLocation, ResourceLocation> map = new HashMap<>();
            loaded.values().forEach(file -> file.forEach((old, now) -> map.put(old.contains(":") ? new ResourceLocation(old) : Noirm.id(old), now)));
            successors = Map.copyOf(map);
        }));
    }
}
