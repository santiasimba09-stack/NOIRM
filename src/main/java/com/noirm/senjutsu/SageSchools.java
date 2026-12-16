package com.noirm.senjutsu;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.Noirm;
import com.noirm.data.CodecJsonLoader;
import com.noirm.dna.Genome;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.summon.SummonData;
import com.noirm.summon.Summons;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.fx.Tones;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Sage Mode schools (docs/WAVE_UNIQUE_RUNS.md wave 6; the owner: "each school looks different: toad, snake, slug,
 * Hashirama, others"), from {@code data/noirm/sage/schools/<id>.json}. A school is picked by hand
 * ({@code /noirm sage school}), else by the first signed contract that has one ({@code contract}), else by the blood
 * ({@code lineages}: Senju blood or Hashirama cells give the wood school), else {@link #DEFAULT} (the Stone Hermit's).
 * The client draws each school's marks, eyes and imperfect features ({@code textures/entity/sage/}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class SageSchools {
    /** The Stone Hermit's school, for anyone without a contract or blood that picks another. */
    public static final String DEFAULT = "stone";

    /**
     * @param palette  four colours: light, the school's colour, dark, accent (motes, rings, ripples)
     * @param contract the summoning contract that teaches it ("noirm:toads"), "" none
     * @param lineages bloods that find it on their own ("senju", "hashirama")
     * @param priority higher wins when two match
     * @param animal   what an imperfect Sage Mode grows: toad (warts, webbed hands), snake (scales), slug (slime),
     *                 wood (bark), stone (cracks)
     */
    public record School(List<String> palette, String contract, List<String> lineages, int priority, String animal) {
        public static final Codec<School> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.listOf().optionalFieldOf("palette", List.of()).forGetter(School::palette),
                Codec.STRING.optionalFieldOf("contract", "").forGetter(School::contract),
                Codec.STRING.listOf().optionalFieldOf("lineages", List.of()).forGetter(School::lineages),
                Codec.INT.optionalFieldOf("priority", 0).forGetter(School::priority),
                Codec.STRING.optionalFieldOf("animal", "stone").forGetter(School::animal)
        ).apply(i, School::new));

        public Vfx.Palette vfx() {
            if (palette.size() < 3) {
                return SageMode.PALETTE;
            }
            int[] c = new int[4];
            for (int k = 0; k < 4; k++) {
                c[k] = Tones.parse(palette.get(Math.min(k, palette.size() - 1))).result().orElse(0x8FBF5A);
            }
            return new Vfx.Palette(c[0], c[1], c[2], c[3]);
        }
    }

    private static Map<String, School> schools = Map.of();

    private SageSchools() {}

    @SubscribeEvent
    public static void addReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new CodecJsonLoader<>("sage/schools", School.CODEC, loaded -> {
            Map<String, School> out = new LinkedHashMap<>();
            loaded.forEach((id, s) -> out.put(id.getPath(), s));
            schools = out;
        }));
    }

    public static Map<String, School> all() {
        return schools;
    }

    public static boolean exists(String id) {
        return schools.containsKey(id);
    }

    /** {@code player}'s school (the hand-picked one, the contract's, the blood's, or {@link #DEFAULT}). */
    public static String of(Player player) {
        return ShinobiCapability.get(player).map(d -> of(player, d)).orElse(DEFAULT);
    }

    public static String of(Player player, ShinobiData data) {
        String picked = data.senjutsu().sage().school();
        if (!picked.isEmpty() && schools.containsKey(picked)) {
            return picked;
        }
        SummonData summons = Summons.data(player);
        Set<String> contracts = summons == null ? Set.of() : summons.contracts();
        Set<String> blood = Genome.lineages(data);
        String best = "";
        int bestPriority = Integer.MIN_VALUE;
        for (Map.Entry<String, School> e : schools.entrySet()) {
            School s = e.getValue();
            boolean match = !s.contract().isEmpty() && contracts.contains(s.contract());
            for (String l : s.lineages()) {
                match |= blood.contains(l);
            }
            if (match && s.priority() > bestPriority) {
                best = e.getKey();
                bestPriority = s.priority();
            }
        }
        return best.isEmpty() ? DEFAULT : best;
    }

    /** The school's colours (the old moss green when the file is missing). */
    public static Vfx.Palette palette(String school) {
        School s = schools.get(school);
        return s == null ? SageMode.PALETTE : s.vfx();
    }

    public static String animal(String school) {
        School s = schools.get(school);
        return s == null ? DEFAULT : s.animal();
    }

    /** Every school id, for command suggestions. */
    public static List<String> ids() {
        return new ArrayList<>(schools.keySet());
    }
}
