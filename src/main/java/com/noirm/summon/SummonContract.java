package com.noirm.summon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;

/**
 * A summoning contract (wave "Jiraiya", docs/WAVE_JIRAIYA.md), loaded from {@code data/<ns>/summons/<id>.json}. Toads now;
 * Tsunade's slugs, Orochimaru's snakes and Kakashi's ninken reuse the same shape later.
 *
 * @param name   the clan's name (lang key)
 * @param home   where reverse summoning takes you ({@code "myoboku"}: the elders' seat; see {@link SummonWorld})
 * @param master the canon master whose bond opens the bigger tiers ({@code bond} on a tier), if any
 * @param tiers  what answers, by size: the chakra you put in picks the biggest tier you can pay for
 */
public record SummonContract(String name, String home, Optional<ResourceLocation> master, List<Tier> tiers) {
    public static final Codec<SummonContract> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(SummonContract::name),
            Codec.STRING.optionalFieldOf("home", "").forGetter(SummonContract::home),
            ResourceLocation.CODEC.optionalFieldOf("master").forGetter(SummonContract::master),
            Tier.CODEC.listOf().fieldOf("tiers").forGetter(SummonContract::tiers)
    ).apply(i, SummonContract::new));

    public static final String SMALL = "small", MEDIUM = "medium", LARGE = "large", GIANT = "giant";
    public static final List<String> SIZES = List.of(SMALL, MEDIUM, LARGE, GIANT);

    public Optional<Tier> tier(String size) {
        return tiers.stream().filter(t -> t.size().equals(size)).findFirst();
    }

    /**
     * One size of summon.
     *
     * @param size    small, medium, large or giant
     * @param entity  the entity type that answers
     * @param variant passed to the entity ({@link Summoned#setupSummon})
     * @param chakra  what it costs
     * @param seconds how long it stays (0 = the permanent partner, which stays until dismissed)
     * @param bond    the bond tier with the contract's master it needs (0 = none)
     * @param chance  the chance it answers at all (the giant chief is rare); a refusal still costs half the chakra
     */
    public record Tier(String size, ResourceLocation entity, String variant, int chakra, int seconds, int bond, float chance) {
        public static final Codec<Tier> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("size").forGetter(Tier::size),
                ResourceLocation.CODEC.fieldOf("entity").forGetter(Tier::entity),
                Codec.STRING.optionalFieldOf("variant", "").forGetter(Tier::variant),
                Codec.intRange(0, 10000).fieldOf("chakra").forGetter(Tier::chakra),
                Codec.intRange(0, 3600).optionalFieldOf("seconds", 60).forGetter(Tier::seconds),
                Codec.intRange(0, 4).optionalFieldOf("bond", 0).forGetter(Tier::bond),
                Codec.floatRange(0, 1).optionalFieldOf("chance", 1f).forGetter(Tier::chance)
        ).apply(i, Tier::new));

        public boolean permanent() {
            return seconds == 0;
        }
    }
}
