package com.noirm.aura;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.Noirm;
import com.noirm.data.CodecJsonLoader;
import net.minecraft.util.RandomSource;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The rare shaped auras (docs/WAVE_UNIQUE_RUNS.md wave 6; the owner: "rare shaped auras, a shark, a lion, a dragon, for
 * great pools"), from {@code data/noirm/aura/shapes/<id>.json}. One character in {@link #CHANCE} is born with one (picked
 * by {@code weight}; 0 = only named ninjas wear it); it only comes out once the pool reaches {@code min_chakra}. How each
 * looks is {@code assets/noirm/vfx/aura_shapes/<id>.json} (client).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class AuraShapes {
    /** One character in twenty is born with a shaped aura. */
    public static final float CHANCE = 0.05f;

    /**
     * @param weight     how often it rolls among the shapes (0: never rolled)
     * @param minChakra  the max chakra it needs before it shows
     */
    public record Shape(int weight, float minChakra) {
        public static final Codec<Shape> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("weight", 1).forGetter(Shape::weight),
                Codec.FLOAT.optionalFieldOf("min_chakra", 400f).forGetter(Shape::minChakra)
        ).apply(i, Shape::new));
    }

    private static Map<String, Shape> shapes = Map.of();

    private AuraShapes() {}

    @SubscribeEvent
    public static void addReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new CodecJsonLoader<>("aura/shapes", Shape.CODEC, loaded -> {
            Map<String, Shape> out = new LinkedHashMap<>();
            loaded.forEach((id, shape) -> out.put(id.getPath(), shape));
            shapes = out;
        }));
    }

    public static Map<String, Shape> all() {
        return shapes;
    }

    public static Optional<Shape> get(String id) {
        return Optional.ofNullable(shapes.get(id));
    }

    /** A birth roll: "" (most people) or a shape id. */
    public static String roll(RandomSource random) {
        if (random.nextFloat() >= CHANCE) {
            return "";
        }
        return pick(random);
    }

    /** One shape by weight ("" if none can roll). */
    public static String pick(RandomSource random) {
        int total = 0;
        for (Shape s : shapes.values()) {
            total += Math.max(0, s.weight());
        }
        if (total <= 0) {
            return "";
        }
        int r = random.nextInt(total);
        for (Map.Entry<String, Shape> e : shapes.entrySet()) {
            r -= Math.max(0, e.getValue().weight());
            if (r < 0) {
                return e.getKey();
            }
        }
        return "";
    }

    /** Does a pool of {@code maxChakra} let {@code shape} show? */
    public static boolean shows(String shape, float maxChakra) {
        if (shape == null || shape.isEmpty()) {
            return false;
        }
        Shape s = shapes.get(shape);
        return s != null && maxChakra >= s.minChakra();
    }
}
