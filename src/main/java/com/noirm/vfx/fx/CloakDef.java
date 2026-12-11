package com.noirm.vfx.fx;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/**
 * One tailed beast's chakra cloak, as written in {@code assets/noirm/vfx/cloak/<beast>.json} (docs/WAVE_UNIQUE_RUNS.md
 * wave 4): its colours in version 1, version 2 and full mode, its shell, its tails, its features and its particles.
 * Drawn by {@code client/vfx/CloakLayer} (the shell, flames, features) and {@code client/vfx/VfxWorld} (the tails).
 *
 * @param beast     1–9
 * @param name      who it is (for people reading the file; the game shows {@code biju.noirm.<beast>})
 * @param features  {@link #FEATURES}: what grows out of the shell
 * @param particles a particle kind from {@link EffectDef#PARTICLES}: what boils off the cloak
 */
public record CloakDef(int beast, String name, Tones v1, Tones v2, Tones full, Shell shell, Tail tail, List<String> features,
                       String particles) {
    public static final List<String> FEATURES = List.of("fox_ears", "cat_ears", "round_ears", "horns", "ox_horns", "shell_spikes",
            "wings", "crest");
    public static final List<String> TAIL_STYLES = List.of("fox", "cat", "raccoon", "shell", "monkey", "horse", "slug", "insect", "ox");

    public static final Codec<CloakDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, 9).fieldOf("beast").forGetter(CloakDef::beast),
            Codec.STRING.optionalFieldOf("name", "").forGetter(CloakDef::name),
            Tones.CODEC.fieldOf("v1").forGetter(CloakDef::v1),
            Tones.CODEC.fieldOf("v2").forGetter(CloakDef::v2),
            Tones.CODEC.fieldOf("full").forGetter(CloakDef::full),
            Shell.CODEC.optionalFieldOf("shell", Shell.DEFAULT).forGetter(CloakDef::shell),
            Tail.CODEC.optionalFieldOf("tail", Tail.DEFAULT).forGetter(CloakDef::tail),
            oneOf(FEATURES, "feature").listOf().optionalFieldOf("features", List.of()).forGetter(CloakDef::features),
            oneOf(EffectDef.PARTICLES, "particle kind").optionalFieldOf("particles", "bubble").forGetter(CloakDef::particles)
    ).apply(i, CloakDef::new));

    static Codec<String> oneOf(List<String> allowed, String what) {
        return Codec.STRING.comapFlatMap(s -> allowed.contains(s) ? DataResult.success(s)
                : DataResult.error(() -> "unknown " + what + " " + s + " (one of " + allowed + ")"), s -> s);
    }

    public boolean has(String feature) {
        return features.contains(feature);
    }

    /** The tones for a look: full mode, version 2 or version 1. */
    public Tones tones(int version, boolean fullMode) {
        return fullMode ? full : version >= 2 ? v2 : v1;
    }

    /**
     * The cloak's liquid shell.
     *
     * @param inflate     blocks out from the skin (version 2 adds a little)
     * @param bubble      0–1: how hard it boils
     * @param wobble      0–1: how far the surface heaves
     * @param flames      flame tongues licking up the shell (at High; Low draws fewer, Insane more)
     * @param flameHeight blocks
     * @param alpha       0–1: how see-through the shell is (version 2 is darker and thicker)
     */
    public record Shell(float inflate, float bubble, float wobble, int flames, float flameHeight, float alpha) {
        public static final Shell DEFAULT = new Shell(0.16f, 0.6f, 0.08f, 12, 0.55f, 0.62f);
        public static final Codec<Shell> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0f, 1f).optionalFieldOf("inflate", DEFAULT.inflate).forGetter(Shell::inflate),
                Codec.floatRange(0f, 1f).optionalFieldOf("bubble", DEFAULT.bubble).forGetter(Shell::bubble),
                Codec.floatRange(0f, 1f).optionalFieldOf("wobble", DEFAULT.wobble).forGetter(Shell::wobble),
                Codec.intRange(0, 64).optionalFieldOf("flames", DEFAULT.flames).forGetter(Shell::flames),
                Codec.floatRange(0f, 4f).optionalFieldOf("flame_height", DEFAULT.flameHeight).forGetter(Shell::flameHeight),
                Codec.floatRange(0f, 1f).optionalFieldOf("alpha", DEFAULT.alpha).forGetter(Shell::alpha)
        ).apply(i, Shell::new));
    }

    /**
     * The chakra tails: physical chains that float, sway and whip (the server decides when they hit).
     *
     * @param style     {@link #TAIL_STYLES}: the tail's outline (fox: thick and fluffy, cat: thin flame, ox: tentacles…)
     * @param length    blocks
     * @param thickness blocks at the thickest point
     * @param segments  chain links at High (Low fewer, Insane more)
     * @param curl      0–1: how much the tip curls
     * @param lift      0–1: how much the tails float up (chakra is light)
     * @param sway      0–1: how much they swing about
     * @param spread    0–1: how far the tails fan out from each other
     */
    public record Tail(String style, float length, float thickness, int segments, float curl, float lift, float sway, float spread) {
        public static final Tail DEFAULT = new Tail("fox", 1.9f, 0.2f, 10, 0.45f, 0.45f, 0.4f, 0.6f);
        public static final Codec<Tail> CODEC = RecordCodecBuilder.create(i -> i.group(
                oneOf(TAIL_STYLES, "tail style").optionalFieldOf("style", DEFAULT.style).forGetter(Tail::style),
                Codec.floatRange(0.2f, 8f).optionalFieldOf("length", DEFAULT.length).forGetter(Tail::length),
                Codec.floatRange(0.02f, 1.5f).optionalFieldOf("thickness", DEFAULT.thickness).forGetter(Tail::thickness),
                Codec.intRange(3, 32).optionalFieldOf("segments", DEFAULT.segments).forGetter(Tail::segments),
                Codec.floatRange(0f, 1f).optionalFieldOf("curl", DEFAULT.curl).forGetter(Tail::curl),
                Codec.floatRange(0f, 1f).optionalFieldOf("lift", DEFAULT.lift).forGetter(Tail::lift),
                Codec.floatRange(0f, 1f).optionalFieldOf("sway", DEFAULT.sway).forGetter(Tail::sway),
                Codec.floatRange(0f, 1f).optionalFieldOf("spread", DEFAULT.spread).forGetter(Tail::spread)
        ).apply(i, Tail::new));
    }
}
