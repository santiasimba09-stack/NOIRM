package com.noirm.aura;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/**
 * How a shaped aura looks ({@code assets/noirm/vfx/aura_shapes/<id>.json}, written by
 * {@code tools/vfxgen/gen_aura_shapes.py}): polylines and eye points in blocks around a character with a normal-sized
 * aura (x right, y up from the feet, z forward). The client traces them in chakra motes ({@code client/aura/ClientAuras}).
 *
 * @param density motes per tick at Medium effects
 */
public record AuraShapeDef(List<List<List<Float>>> lines, List<List<Float>> eyes, int density) {
    public static final String FOLDER = "vfx/aura_shapes";
    public static final Codec<AuraShapeDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.listOf().listOf().listOf().fieldOf("lines").forGetter(AuraShapeDef::lines),
            Codec.FLOAT.listOf().listOf().optionalFieldOf("eyes", List.of()).forGetter(AuraShapeDef::eyes),
            Codec.INT.optionalFieldOf("density", 40).forGetter(AuraShapeDef::density)
    ).apply(i, AuraShapeDef::new));

    /** Every line's total length (blocks), for spreading motes evenly. */
    public float length() {
        float total = 0f;
        for (List<List<Float>> line : lines) {
            for (int k = 1; k < line.size(); k++) {
                total += segment(line, k);
            }
        }
        return total;
    }

    public static float segment(List<List<Float>> line, int k) {
        List<Float> a = line.get(k - 1), b = line.get(k);
        float dx = b.get(0) - a.get(0), dy = b.get(1) - a.get(1), dz = b.get(2) - a.get(2);
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
