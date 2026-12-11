package com.noirm.vfx.fx;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/**
 * One NOIRM effect, as written in {@code assets/noirm/vfx/effects/<id>.json} (docs/WAVE_UNIQUE_RUNS.md wave 4): how
 * long it lasts, whether it rides on the entity it's played on, and its layers. The client draws it
 * ({@code client/vfx/VfxWorld}); this record and its codec are common code so a game test can parse every file.
 *
 * <pre>{@code
 * {"duration": 16, "layers": [
 *   {"type": "ring", "colors": {"core": "#FFFFFF", "mid": "#FFB040", "edge": "#7A1A00"}, "size": 4.5, "time": 10},
 *   {"type": "particles", "kind": "spark", "count": 30, "speed": 0.6}
 * ]}
 * }</pre>
 *
 * @param duration ticks the whole effect lasts
 * @param follow   true: it moves with the entity; false: it stays where it was played
 */
public record EffectDef(int duration, boolean follow, List<Layer> layers) {
    // (These lists come first: Layer.CODEC reads them while CODEC below is being built.)
    /** The layer kinds the client knows how to draw. */
    public static final List<String> TYPES = List.of("shell", "flames", "glow", "ring", "pop", "particles");
    /** The particle kinds ({@code "kind"} of a particles layer, and a cloak's {@code "particles"}). */
    public static final List<String> PARTICLES = List.of("spark", "bubble", "sand", "steam", "ember", "drip", "ink", "spore", "blue_fire");

    public static final Codec<EffectDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, 20 * 60).optionalFieldOf("duration", 20).forGetter(EffectDef::duration),
            Codec.BOOL.optionalFieldOf("follow", true).forGetter(EffectDef::follow),
            Layer.CODEC.listOf().fieldOf("layers").forGetter(EffectDef::layers)
    ).apply(i, EffectDef::new));

    /**
     * One layer of an effect. Each type reads only the fields it needs:
     * <ul>
     *   <li>{@code shell}: a liquid skin around the body: {@code inflate} (blocks out from the skin), {@code bubble}
     *       (0–1, how much it boils), {@code wobble} (how far the surface heaves), {@code alpha}, {@code ink}.</li>
     *   <li>{@code flames}: {@code count} flame tongues licking up the shell, {@code height} (blocks), {@code speed}.</li>
     *   <li>{@code glow}: a soft halo of {@code size} blocks around the body.</li>
     *   <li>{@code ring}: a shockwave on the ground growing to {@code size} blocks over {@code time} ticks.</li>
     *   <li>{@code pop}: the body's shell swelling to {@code size} times and settling.</li>
     *   <li>{@code particles}: {@code count} particles of {@code kind}, thrown at {@code speed}, {@code size} big.</li>
     * </ul>
     *
     * @param time  ticks this layer lasts (0: the whole effect)
     * @param delay ticks before it starts
     */
    public record Layer(String type, Tones colors, float size, float alpha, int time, int delay, int count, float speed,
                        float inflate, float bubble, float wobble, float height, boolean ink, String kind) {
        public static final Codec<Layer> CODEC = RecordCodecBuilder.create(i -> i.group(
                CloakDef.oneOf(TYPES, "layer type").fieldOf("type").forGetter(Layer::type),
                Tones.CODEC.optionalFieldOf("colors", Tones.WHITE).forGetter(Layer::colors),
                Codec.floatRange(0f, 64f).optionalFieldOf("size", 1f).forGetter(Layer::size),
                Codec.floatRange(0f, 1f).optionalFieldOf("alpha", 0.8f).forGetter(Layer::alpha),
                Codec.intRange(0, 20 * 60).optionalFieldOf("time", 0).forGetter(Layer::time),
                Codec.intRange(0, 20 * 60).optionalFieldOf("delay", 0).forGetter(Layer::delay),
                Codec.intRange(0, 400).optionalFieldOf("count", 0).forGetter(Layer::count),
                Codec.floatRange(0f, 16f).optionalFieldOf("speed", 1f).forGetter(Layer::speed),
                Codec.floatRange(0f, 2f).optionalFieldOf("inflate", 0.15f).forGetter(Layer::inflate),
                Codec.floatRange(0f, 1f).optionalFieldOf("bubble", 0.5f).forGetter(Layer::bubble),
                Codec.floatRange(0f, 1f).optionalFieldOf("wobble", 0.05f).forGetter(Layer::wobble),
                Codec.floatRange(0f, 8f).optionalFieldOf("height", 0.6f).forGetter(Layer::height),
                Codec.BOOL.optionalFieldOf("ink", true).forGetter(Layer::ink),
                CloakDef.oneOf(PARTICLES, "particle kind").optionalFieldOf("kind", "spark").forGetter(Layer::kind)
        ).apply(i, Layer::new));

        /** Ticks this layer lasts inside an effect of {@code duration} ticks. */
        public int life(int duration) {
            return time > 0 ? time : Math.max(1, duration - delay);
        }
    }
}
