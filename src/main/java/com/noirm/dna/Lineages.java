package com.noirm.dna;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.Noirm;
import com.noirm.data.CodecJsonLoader;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;

/**
 * Which bloods accept each other ({@code data/noirm/dna/lineages.json}, reloaded by {@code /reload}):
 * families (Senju and Uzumaki are cousins; the Hyūga and the Uchiha share an ancient root), sworn rivals,
 * how much each changes the rejection chance, which bloods survive Hashirama cells best, and what the cells give.
 *
 * @param families       groups of clan ids that are related
 * @param rivals         pairs of clan ids whose blood fights hardest
 * @param related        rejection chance added per related clan you carry (negative: easier)
 * @param rival          … per rival clan
 * @param unrelated      … per unrelated clan
 * @param survivalBlood  clan id → Hashirama survival chance added when you carry that blood (the best counts)
 * @param hashiramaPerks the cells' perks ({@code com.noirm.traits.Perk} keys), in full from the start
 */
public record Lineages(List<List<String>> families, List<List<String>> rivals, float related, float rival, float unrelated,
                       Map<String, Float> survivalBlood, Map<String, Float> hashiramaPerks) {

    public static final Codec<Lineages> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().listOf().optionalFieldOf("families", List.of()).forGetter(Lineages::families),
            Codec.STRING.listOf().listOf().optionalFieldOf("rivals", List.of()).forGetter(Lineages::rivals),
            Codec.FLOAT.optionalFieldOf("related", -0.10f).forGetter(Lineages::related),
            Codec.FLOAT.optionalFieldOf("rival", 0.15f).forGetter(Lineages::rival),
            Codec.FLOAT.optionalFieldOf("unrelated", 0.05f).forGetter(Lineages::unrelated),
            Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("survival_blood", Map.of()).forGetter(Lineages::survivalBlood),
            Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("hashirama_perks", Map.of()).forGetter(Lineages::hashiramaPerks)
    ).apply(i, Lineages::new));

    /** Used until the data loads (and if the file is missing): the same as the shipped file. */
    public static final Lineages DEFAULT = new Lineages(
            List.of(List.of("senju", "uzumaki"), List.of("hyuga", "uchiha"), List.of("hozuki", "hoshigaki", "yuki"),
                    List.of("kaguya", "jugo")),
            List.of(List.of("senju", "uchiha")),
            -0.10f, 0.15f, 0.05f,
            Map.of("senju", 0.5f, "uzumaki", 0.4f),
            Map.of("max_health", 30f, "health_regen", 1.0f, "chakra_pool", 9f, "chakra_regen", 1.0f, "max_stamina", 100f,
                    "strain", -0.4f, "dot_resist", 0.3f));

    private static Lineages current = DEFAULT;

    public static Lineages get() {
        return current;
    }

    /** How clan {@code a}'s blood meets clan {@code b}'s: the rejection chance it adds (0 for the same clan). */
    public float compatibility(String a, String b) {
        if (a.equals(b)) {
            return 0f;
        }
        for (List<String> pair : rivals) {
            if (pair.contains(a) && pair.contains(b)) {
                return rival;
            }
        }
        for (List<String> family : families) {
            if (family.contains(a) && family.contains(b)) {
                return related;
            }
        }
        return unrelated;
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
    public static final class LineageLoader {
        private LineageLoader() {}

        @SubscribeEvent
        public static void addReloadListeners(AddReloadListenerEvent event) {
            event.addListener(new CodecJsonLoader<>("dna", CODEC,
                    loaded -> current = loaded.getOrDefault(Noirm.id("lineages"), DEFAULT)));
        }
    }
}
