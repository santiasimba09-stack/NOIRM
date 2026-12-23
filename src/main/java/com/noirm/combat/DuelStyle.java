package com.noirm.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.Noirm;
import com.noirm.data.CodecJsonLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.Optional;

/**
 * What a style brings to the shared fight core: {@code data/noirm/combat/duel/<style>.json}, read with {@code /reload}.
 *
 * @param tempo    beats per minute when this fighter opens the exchange (D4)
 * @param colour   the colour of its glint, afterimages and vanish
 * @param vanish   what a vanish leaves behind (E7): {@code log}, {@code leaves}, {@code water}, {@code fangs}, {@code dust}, {@code mist}
 * @param finisher the paired finisher ({@link Scenes}) after a posture break
 * @param ultimate the paired ultimate at full heat, if the style has one
 */
public record DuelStyle(int tempo, int colour, String vanish, ResourceLocation finisher, Optional<ResourceLocation> ultimate) {
    /** The Academy's, and every style without a file. */
    public static final DuelStyle DEFAULT = new DuelStyle(140, 0xE8E4DC, "log", Noirm.id("academy_finisher"), Optional.empty());

    public static final Codec<DuelStyle> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(60, 240).optionalFieldOf("tempo", DEFAULT.tempo).forGetter(DuelStyle::tempo),
            Codec.STRING.comapFlatMap(FlowStyle.Trail::parseColour, c -> String.format("#%06X", c))
                    .optionalFieldOf("colour", DEFAULT.colour).forGetter(DuelStyle::colour),
            Codec.STRING.optionalFieldOf("vanish", DEFAULT.vanish).forGetter(DuelStyle::vanish),
            ResourceLocation.CODEC.optionalFieldOf("finisher", DEFAULT.finisher).forGetter(DuelStyle::finisher),
            ResourceLocation.CODEC.optionalFieldOf("ultimate").forGetter(DuelStyle::ultimate)
    ).apply(i, DuelStyle::new));

    private static Map<ResourceLocation, DuelStyle> styles = Map.of();

    public static DuelStyle of(LivingEntity entity) {
        return styles.getOrDefault(CombatSystem.styleFor(entity), DEFAULT);
    }

    /** Ticks between two beats at this style's tempo. */
    public float beat() {
        return 1200f / tempo;
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
    public static final class DuelStyleLoader {
        private DuelStyleLoader() {}

        @SubscribeEvent
        public static void listen(AddReloadListenerEvent event) {
            event.addListener(new CodecJsonLoader<>("combat/duel", CODEC, loaded -> styles = loaded));
        }
    }
}
