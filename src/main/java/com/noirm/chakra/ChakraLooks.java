package com.noirm.chakra;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.data.CodecJsonLoader;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The textures and qualities chakra can have ({@code data/noirm/chakra/textures/*.json}, {@code qualities/*.json};
 * docs/WAVE_UNIQUE_RUNS.md, wave 5), and how each one shows in openings and auras ({@link #show}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class ChakraLooks {
    public static final String DARK = "dark", PURE = "pure";

    /**
     * A texture.
     *
     * @param weight     how often it rolls among the common ones (0 for a rare one)
     * @param chance     a rare texture's own chance (it rolls first; it brings {@code color})
     * @param color      a rare texture's colour, "#RRGGBB" ("" for common ones)
     * @param natureBias nature → × likelier for characters with that nature
     * @param modifiers  perk key → amount (small)
     * @param particle   how it shows: spark, frost, ember, dust, shard, glow, ink, light, gold
     */
    public record Texture(int weight, float chance, String color, Map<String, Float> natureBias, Map<String, Float> modifiers,
                          String particle) {
        public static final Codec<Texture> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("weight", 0).forGetter(Texture::weight),
                Codec.FLOAT.optionalFieldOf("chance", 0f).forGetter(Texture::chance),
                Codec.STRING.optionalFieldOf("color", "").forGetter(Texture::color),
                Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("nature_bias", Map.of()).forGetter(Texture::natureBias),
                Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("modifiers", Map.of()).forGetter(Texture::modifiers),
                Codec.STRING.optionalFieldOf("particle", "glow").forGetter(Texture::particle)
        ).apply(i, Texture::new));

        public boolean rare() {
            return chance > 0f;
        }

        /** The rare colour as 0xRRGGBB (0 = none). */
        public int colour() {
            if (color.length() == 7 && color.charAt(0) == '#') {
                try {
                    return Integer.parseInt(color.substring(1), 16);
                } catch (NumberFormatException ignored) {
                    return 0;
                }
            }
            return 0;
        }
    }

    /**
     * A quality.
     *
     * @param weight    how often it rolls at birth
     * @param modifiers perk key → amount (small)
     * @param shade     the shade a character born with it starts at (dark −20, pure +20)
     */
    public record Quality(int weight, Map<String, Float> modifiers, float shade) {
        public static final Codec<Quality> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("weight", 10).forGetter(Quality::weight),
                Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("modifiers", Map.of()).forGetter(Quality::modifiers),
                Codec.FLOAT.optionalFieldOf("shade", 0f).forGetter(Quality::shade)
        ).apply(i, Quality::new));
    }

    private static Map<String, Texture> textures = Map.of();
    private static Map<String, Quality> qualities = Map.of();
    private static int version;

    private ChakraLooks() {}

    @SubscribeEvent
    public static void addReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new CodecJsonLoader<>("chakra/textures", Texture.CODEC, loaded -> {
            textures = byPath(loaded);
            version++;
        }));
        event.addListener(new CodecJsonLoader<>("chakra/qualities", Quality.CODEC, loaded -> {
            qualities = byPath(loaded);
            version++;
        }));
    }

    private static <T> Map<String, T> byPath(Map<ResourceLocation, T> loaded) {
        Map<String, T> out = new TreeMap<>(); // sorted: the same seed rolls the same
        loaded.forEach((id, t) -> out.put(id.getPath(), t));
        return Collections.unmodifiableMap(out);
    }

    public static int version() {
        return version;
    }

    public static Map<String, Texture> textures() {
        return textures;
    }

    public static Map<String, Quality> qualities() {
        return qualities;
    }

    public static Optional<Texture> texture(String id) {
        return Optional.ofNullable(id == null ? null : textures.get(id));
    }

    public static Optional<Quality> quality(String id) {
        return Optional.ofNullable(id == null ? null : qualities.get(id));
    }

    static String idOf(Texture texture) {
        return textures.entrySet().stream().filter(e -> e.getValue() == texture).map(Map.Entry::getKey).findFirst().orElse("");
    }

    // ---------------------------------------------------------------- rolling

    /** Each rare texture rolls its own chance first; null if none came up. */
    /** Whether {@code id} is one of the ordinary textures: the ones that can be picked in the creator. */
    public static boolean isCommon(String id) {
        return texture(id).filter(t -> !t.rare()).isPresent();
    }

    /** The ordinary textures with what they give, for the creator's screen. */
    public static java.util.List<com.noirm.creator.Childhood.ChoiceView> common() {
        return textures.entrySet().stream().filter(e -> !e.getValue().rare()).sorted(Map.Entry.comparingByKey())
                .map(e -> new com.noirm.creator.Childhood.ChoiceView(e.getKey(), com.noirm.traits.ProfileSync.perks(e.getValue().modifiers()), 0)).toList();
    }

    /** How often somebody is born with a rare texture instead. */
    public static float rareChance() {
        float none = 1f;
        for (Texture t : textures.values()) {
            none *= t.rare() ? 1f - t.chance() : 1f;
        }
        return 1f - none;
    }

    static Texture rollRare(RandomSource random) {
        for (Texture t : textures.values()) {
            if (t.rare() && random.nextFloat() < t.chance()) {
                return t;
            }
        }
        return null;
    }

    /** A common texture, weighted, favouring those of the character's natures. */
    static String rollTexture(RandomSource random, Collection<Nature> natures) {
        float total = 0f;
        Map<String, Float> weights = new TreeMap<>();
        for (Map.Entry<String, Texture> e : textures.entrySet()) {
            Texture t = e.getValue();
            if (t.rare() || t.weight() <= 0) {
                continue;
            }
            float w = t.weight();
            for (Nature n : natures) {
                w *= t.natureBias().getOrDefault(n.getSerializedName(), 1f);
            }
            weights.put(e.getKey(), w);
            total += w;
        }
        float pick = random.nextFloat() * total;
        for (Map.Entry<String, Float> e : weights.entrySet()) {
            pick -= e.getValue();
            if (pick <= 0f) {
                return e.getKey();
            }
        }
        return weights.isEmpty() ? "smooth" : weights.keySet().iterator().next();
    }

    static String rollQuality(RandomSource random) {
        int total = qualities.values().stream().mapToInt(Quality::weight).sum();
        int pick = total <= 0 ? 0 : random.nextInt(total);
        for (Map.Entry<String, Quality> e : qualities.entrySet()) {
            pick -= e.getValue().weight();
            if (pick < 0) {
                return e.getKey();
            }
        }
        return qualities.isEmpty() ? "dense" : qualities.keySet().iterator().next();
    }

    // ---------------------------------------------------------------- how it shows

    /**
     * A few particles of the character's texture at {@code at} (openings, auras): sparks for electric, frost for cold,
     * embers for warm, falling dust for heavy, sharp crits for jagged, a soft glow for smooth; ink, white light and
     * gold flecks for the rare ones. Nothing for a character without an identity.
     */
    public static void show(LivingEntity entity, Vec3 at, int count, double spread) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        ChakraIdentity id = ChakraIdentity.of(entity);
        if (id == null) {
            return;
        }
        String particle = texture(id.texture()).map(Texture::particle).orElse("glow");
        ParticleOptions options = switch (particle) {
            case "spark" -> ParticleTypes.ELECTRIC_SPARK;
            case "frost" -> ParticleTypes.SNOWFLAKE;
            case "ember" -> ParticleTypes.SMALL_FLAME;
            case "dust" -> ParticleTypes.ASH;
            case "shard" -> ParticleTypes.CRIT;
            case "ink" -> ParticleTypes.SQUID_INK;
            case "light" -> ParticleTypes.END_ROD;
            case "gold" -> ParticleTypes.WAX_ON;
            default -> com.noirm.vfx.Vfx.glow(ChakraIdentity.displayColor(entity) == 0 ? 0x9AD8FF : ChakraIdentity.displayColor(entity),
                    0xFFFFFF, 0.2f, 0.05f, 10);
        };
        level.sendParticles(options, at.x, at.y, at.z, count, spread, spread, spread, "ink".equals(particle) ? 0.01 : 0.03);
    }
}
