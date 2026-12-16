package com.noirm.aura;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.Noirm;
import com.noirm.bounty.Legendary;
import com.noirm.data.CodecJsonLoader;
import com.noirm.entity.MasterNinja;
import com.noirm.vfx.fx.Tones;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Named ninjas' own auras (the owner: "named NPCs get their own looks"), from {@code data/noirm/aura/named/<key>.json}:
 * the key is a master's id ({@code jiraiya}) or {@code legend_<kind>} for a legendary ninja ({@code legend_mangekyo}).
 * Each file may set a colour, a texture particle and a shape, which win over the character's own.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class NamedAuras {
    /**
     * @param color    "#RRGGBB" ("" keeps the character's own)
     * @param particle how the chakra shows ("" keeps the texture's own)
     * @param shape    a shaped aura that always shows when it flares ("" none)
     */
    public record Named(String color, String particle, String shape) {
        public static final Codec<Named> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("color", "").forGetter(Named::color),
                Codec.STRING.optionalFieldOf("particle", "").forGetter(Named::particle),
                Codec.STRING.optionalFieldOf("shape", "").forGetter(Named::shape)
        ).apply(i, Named::new));

        /** 0xRRGGBB, or 0 for none. */
        public int rgb() {
            return color.isEmpty() ? 0 : Tones.parse(color).result().orElse(0);
        }
    }

    private static Map<String, Named> named = Map.of();

    private NamedAuras() {}

    @SubscribeEvent
    public static void addReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new CodecJsonLoader<>("aura/named", Named.CODEC, loaded -> {
            Map<String, Named> out = new LinkedHashMap<>();
            loaded.forEach((id, n) -> out.put(id.getPath(), n));
            named = out;
        }));
    }

    public static Map<String, Named> all() {
        return named;
    }

    /** The key a named ninja's file has ("" for anyone else). */
    public static String key(LivingEntity entity) {
        if (entity instanceof MasterNinja master && master.masterId() != null) {
            return master.masterId().getPath();
        }
        Legendary.Kind kind = Legendary.kindOf(entity);
        return kind == null ? "" : "legend_" + kind.name().toLowerCase(Locale.ROOT);
    }

    /** {@code entity}'s own look, or null. */
    public static Named of(LivingEntity entity) {
        String key = key(entity);
        return key.isEmpty() ? null : named.get(key);
    }
}
