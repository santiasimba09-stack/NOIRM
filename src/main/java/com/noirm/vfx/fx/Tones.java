package com.noirm.vfx.fx;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.vfx.Vfx;

import java.util.Locale;

/**
 * The three tones every NOIRM effect is painted with (docs/WAVE_UNIQUE_RUNS.md wave 4): {@code core} (the bright heart),
 * {@code mid} (the body of the effect) and {@code edge} (the dark rim, where the ink line sits). In the effect files
 * they're written as {@code {"core": "#FFE6A0", "mid": "#FF6A14", "edge": "#C21A08"}}.
 */
public record Tones(int core, int mid, int edge) {
    public static final Tones WHITE = new Tones(0xFFFFFF, 0xCFE6FF, 0x3A4458);

    /** {@code "#RRGGBB"} (or {@code "RRGGBB"}) ↔ 0xRRGGBB. */
    public static final Codec<Integer> HEX = Codec.STRING.comapFlatMap(Tones::parse, Tones::hex);

    public static final Codec<Tones> CODEC = RecordCodecBuilder.create(i -> i.group(
            HEX.fieldOf("core").forGetter(Tones::core),
            HEX.fieldOf("mid").forGetter(Tones::mid),
            HEX.fieldOf("edge").forGetter(Tones::edge)
    ).apply(i, Tones::new));

    public static DataResult<Integer> parse(String text) {
        String s = text.startsWith("#") ? text.substring(1) : text;
        if (s.length() != 6) {
            return DataResult.error(() -> "colour must be #RRGGBB: " + text);
        }
        try {
            return DataResult.success(Integer.parseInt(s, 16));
        } catch (NumberFormatException e) {
            return DataResult.error(() -> "not a colour: " + text);
        }
    }

    public static String hex(int rgb) {
        return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
    }

    public Vfx.Palette palette() {
        return new Vfx.Palette(core, mid, edge);
    }

    public static Tones of(Vfx.Palette palette) {
        return new Tones(palette.core(), palette.mid(), palette.edge());
    }
}
