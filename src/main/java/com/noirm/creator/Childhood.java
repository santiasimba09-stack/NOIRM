package com.noirm.creator;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.Noirm;
import com.noirm.data.CodecJsonLoader;
import com.noirm.traits.Perk;
import com.noirm.traits.ProfileSync;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Childhood (docs/WAVE_CREATOR_SCREEN.md): three moments of your life before the game, at four, eight and twelve, each with a choice of
 * three. Which moments they are is rolled; what you did is yours to say, and it leaves a small mark for life. Moments are files in
 * {@code data/noirm/childhood/<id>.json} ({@code /reload}): the {@code age}, a {@code kind} ("moment" unless it says "family", what your
 * family does, or "friend", how it was between you and the one you grew up with: docs/WAVE_ROOTS.md), and {@code choices} with an {@code id}, {@code perks}
 * ({@link Perk} keys) and {@code ryo}. Their words are {@code childhood.noirm.<id>} and {@code childhood.noirm.<id>.<choice>[.then]}.
 */
public final class Childhood {
    public static final int[] AGES = {4, 8, 12};
    public static final String FAMILY = "family", FRIEND = "friend";

    public record Choice(String id, Map<String, Float> perks, int ryo) {
        static final Codec<Choice> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Choice::id),
                Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("perks", Map.of()).forGetter(Choice::perks),
                Codec.INT.optionalFieldOf("ryo", 0).forGetter(Choice::ryo)
        ).apply(i, Choice::new));
    }

    public record Moment(int age, String kind, List<Choice> choices) {
        static final Codec<Moment> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("age").forGetter(Moment::age),
                Codec.STRING.optionalFieldOf("kind", "moment").forGetter(Moment::kind),
                Choice.CODEC.listOf().fieldOf("choices").forGetter(Moment::choices)
        ).apply(i, Moment::new));
    }

    /** A moment as the screen shows it: what each choice leaves behind. */
    public record View(String id, int age, String kind, List<ChoiceView> choices) {
        void encode(FriendlyByteBuf buf) {
            buf.writeUtf(id, 64);
            buf.writeByte(age);
            buf.writeUtf(kind, 16);
            buf.writeCollection(choices, (b, c) -> c.encode(b));
        }

        static View decode(FriendlyByteBuf buf) {
            return new View(buf.readUtf(64), buf.readByte(), buf.readUtf(16), buf.readList(ChoiceView::decode));
        }

        public String key() {
            return "childhood.noirm." + id;
        }
    }

    public record ChoiceView(String id, Map<Perk, Float> perks, int ryo) {
        void encode(FriendlyByteBuf buf) {
            buf.writeUtf(id, 64);
            ProfileSync.writePerks(buf, perks);
            buf.writeVarInt(ryo);
        }

        static ChoiceView decode(FriendlyByteBuf buf) {
            return new ChoiceView(buf.readUtf(64), ProfileSync.readPerks(buf), buf.readVarInt());
        }
    }

    private static Map<String, Moment> moments = Map.of();

    private Childhood() {}

    public static Map<String, Moment> all() {
        return moments;
    }

    public static Moment get(String id) {
        return moments.get(id);
    }

    /** One moment for each age; {@code roots}: with the family at the start and the friend before you are twelve. */
    public static List<String> roll(RandomSource random, boolean roots) {
        List<String> out = new ArrayList<>();
        if (roots) {
            of(FAMILY).ifPresent(out::add);
        }
        for (int age : AGES) {
            if (roots && age == AGES[AGES.length - 1]) {
                of(FRIEND).ifPresent(out::add);
            }
            List<String> fitting = moments.entrySet().stream().filter(e -> e.getValue().age == age && e.getValue().kind.equals("moment")).map(Map.Entry::getKey).toList();
            if (!fitting.isEmpty()) {
                out.add(fitting.get(random.nextInt(fitting.size())));
            }
        }
        return out;
    }

    /** The question of a kind there is one of. */
    private static java.util.Optional<String> of(String kind) {
        return moments.entrySet().stream().filter(e -> e.getValue().kind.equals(kind)).map(Map.Entry::getKey).findFirst();
    }

    /** What was answered to the question of a kind, or "". */
    public static String answer(List<String> answers, String kind) {
        for (String a : answers) {
            int cut = a.indexOf('/');
            Moment m = cut < 0 ? null : moments.get(a.substring(0, cut));
            if (m != null && m.kind.equals(kind)) {
                return a.substring(cut + 1);
            }
        }
        return "";
    }

    static View view(String id) {
        Moment m = moments.get(id);
        return m == null ? null : new View(id, m.age, m.kind, m.choices.stream().map(c -> new ChoiceView(c.id, ProfileSync.perks(c.perks), c.ryo)).toList());
    }

    /** What the answers add up to, by perk key. {@code answers}: {@code moment/choice}. */
    public static Map<String, Float> perks(List<String> answers) {
        Map<String, Float> out = new HashMap<>();
        for (String answer : answers) {
            Choice choice = choice(answer);
            if (choice != null) {
                choice.perks.forEach((k, v) -> out.merge(k, v, Float::sum));
            }
        }
        return out;
    }

    public static Choice choice(String answer) {
        int cut = answer.indexOf('/');
        Moment m = cut < 0 ? null : moments.get(answer.substring(0, cut));
        if (m != null) {
            String id = answer.substring(cut + 1);
            for (Choice c : m.choices) {
                if (c.id.equals(id)) {
                    return c;
                }
            }
        }
        return null;
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
    public static final class ChildhoodLoading {
        private ChildhoodLoading() {}

        @SubscribeEvent
        public static void loadChildhood(AddReloadListenerEvent event) {
            event.addListener(new CodecJsonLoader<>("childhood", Moment.CODEC, loaded -> {
                Map<String, Moment> byId = new TreeMap<>();
                loaded.forEach((ResourceLocation id, Moment m) -> byId.put(id.getPath(), m));
                moments = byId;
            }));
        }
    }
}
