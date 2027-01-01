package com.noirm.wear;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noirm.entity.NinjaLook;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.VillageMerchant;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the people of the world wear besides their armour: villagers in the style of their village and of their work, sleepwear at
 * home, a coat in the rain, a yukata on festival days; ninjas with gloves, wraps, a pouch and something of their own. The clothes are
 * the same ones a player wears; the lists are {@code data/noirm/wear/folk.json}. The server writes them as one short line
 * ("tee#4e6243;sandals") that every client dresses the person from ({@code client/wear/WornBy}); somebody always picks the same ones.
 */
public final class Folk {
    /** A festival is every this many days, from afternoon to bedtime. */
    public static final int FESTIVAL_DAYS = 8;
    /** How near their own door somebody sleeps in their pyjamas. */
    private static final double AT_HOME = 7;
    private static final String FILE = "/data/noirm/wear/folk.json";

    /** Somebody who is dressed this way. */
    public interface Dressed {
        String clothes();
    }

    private static JsonObject lists;
    private static final Map<String, List<Worn>> READ = new java.util.concurrent.ConcurrentHashMap<>();

    private Folk() {}

    private static synchronized JsonObject lists() {
        if (lists == null) {
            try (var in = new InputStreamReader(Folk.class.getResourceAsStream(FILE), StandardCharsets.UTF_8)) {
                lists = JsonParser.parseReader(in).getAsJsonObject();
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }
        return lists;
    }

    /** The garments of one line. */
    public static List<Worn> read(String clothes) {
        if (clothes.isEmpty()) {
            return List.of();
        }
        if (READ.size() > 512) {
            READ.clear();
        }
        return READ.computeIfAbsent(clothes, c -> {
            List<Worn> out = new ArrayList<>();
            for (String one : c.split(";")) {
                Worn worn = Worn.parse(one);
                if (worn != null) {
                    out.add(worn);
                }
            }
            return List.copyOf(out);
        });
    }

    /** Every garment the lists name, for the tests. */
    public static List<String> everyLine() {
        List<String> out = new ArrayList<>();
        collect(lists(), out);
        return out;
    }

    private static void collect(JsonElement e, List<String> out) {
        if (e.isJsonObject()) {
            e.getAsJsonObject().entrySet().stream().filter(x -> !x.getKey().equals("_comment") && !x.getKey().equals("colours") && !x.getKey().equals("dark")).forEach(x -> collect(x.getValue(), out));
        } else if (e.isJsonArray()) {
            e.getAsJsonArray().forEach(x -> collect(x, out));
        } else {
            out.add(e.getAsString());
        }
    }

    // ------------------------------------------------------------ villagers

    /** The style of a place nobody wrote down: by its land. */
    public static String styleOf(Level level, BlockPos pos) {
        var biome = level.getBiome(pos);
        if (biome.value().getBaseTemperature() < 0.2f) {
            return "snow";
        }
        String id = biome.unwrapKey().map(k -> k.location().getPath()).orElse("");
        return id.contains("desert") || id.contains("badlands") || !biome.value().hasPrecipitation() && biome.value().getPrecipitationAt(pos) == Biome.Precipitation.NONE ? "sand" : "leaf";
    }

    /** Is there a festival now? */
    public static boolean festival(Level level) {
        long day = level.getDayTime() / 24000, time = level.getDayTime() % 24000;
        return day % FESTIVAL_DAYS == FESTIVAL_DAYS - 1 && time > 6000 && time < 13500;
    }

    public static String of(VillageMerchant one) {
        Level level = one.level();
        RandomSource r = RandomSource.create(one.getUUID().getLeastSignificantBits());
        long time = level.getDayTime() % 24000;
        boolean night = time > 12500 && time < 23400;
        boolean child = one.role() == VillageMerchant.Role.CHILD || one.isBaby();
        boolean open = level.canSeeSky(one.blockPosition().above());
        String line, over = "";
        JsonObject all = lists();
        if (night && !open && one.home() != null && one.role() != VillageMerchant.Role.MERCHANT && one.home().closerToCenterThan(one.position(), AT_HOME)) {
            line = pick(all.getAsJsonArray("night"), r);
        } else if (festival(level) && one.role() != VillageMerchant.Role.CHIEF && one.shop() != VillageMerchant.SHOP_BLACK_MARKET) {
            line = pick(all.getAsJsonArray("festival"), r);
        } else {
            String work = switch (one.role()) {
                case CHIEF -> "chief";
                case MERCHANT -> switch (one.shop()) {
                    case VillageMerchant.SHOP_RAMEN -> "ramen";
                    case VillageMerchant.SHOP_WEAPONS -> "weapons";
                    case VillageMerchant.SHOP_SCROLLS -> "scrolls";
                    case VillageMerchant.SHOP_FLOWERS -> "flowers";
                    case VillageMerchant.SHOP_TEAHOUSE -> "tea";
                    case VillageMerchant.SHOP_BLACK_MARKET -> "black";
                    case VillageMerchant.SHOP_GYM -> "gym";
                    default -> "";
                };
                default -> "";
            };
            line = child ? pick(all.getAsJsonArray("child"), r) : !work.isEmpty() ? pick(all.getAsJsonObject("work").getAsJsonArray(work), r)
                    : pick(style(one.style()).getAsJsonArray("day"), r);
        }
        if (!child && level.isRainingAt(one.blockPosition().above())) {
            over = pick(all.getAsJsonArray("rain"), RandomSource.create(one.getUUID().getMostSignificantBits()));
        }
        return coloured(over.isEmpty() ? line : line + " " + over, style(one.style()), r);
    }

    private static JsonObject style(String name) {
        JsonObject styles = lists().getAsJsonObject("styles");
        return styles.getAsJsonObject(styles.has(name) ? name : "leaf");
    }

    // ------------------------------------------------------------ ninjas

    /** What a ninja wears under and beside their gear; nothing for the ones with a look of their own. */
    public static String of(SparringNinja ninja) {
        if (ninja instanceof com.noirm.entity.MasterNinja master) {
            return master.definition() == null ? "" : master.definition().wear().trim().replaceAll(" +", ";");
        }
        if (!ninja.gearRolled() || ninja.isSimCopy() || ninja.getClass() != SparringNinja.class || NinjaLook.ownFace(ninja.outfit()) || ninja.clanId().startsWith(com.noirm.gear.ClanOutfits.TEST_PREFIX)) {
            return "";
        }
        RandomSource r = RandomSource.create(ninja.getUUID().getLeastSignificantBits());
        JsonObject lists = lists().getAsJsonObject("ninja");
        StringBuilder line = new StringBuilder();
        for (String part : List.of("under", "bottom", "hands", "legs", "pouch", "belt", "neck", "face")) {
            String one = pick(lists.getAsJsonArray(part), r); // the dice are thrown for everything, so taking something off changes nothing else
            if (part.equals("bottom") && !ninja.getItemBySlot(EquipmentSlot.LEGS).isEmpty() || part.equals("face") && !ninja.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
                continue;
            }
            line.append(one).append(' ');
        }
        if (ninja.level().isRainingAt(ninja.blockPosition().above())) {
            String coat = pick(lists.getAsJsonArray("rain"), RandomSource.create(ninja.getUUID().getMostSignificantBits()));
            line.append(ninja.getItemBySlot(EquipmentSlot.HEAD).isEmpty() ? coat : coat.replace("hat_kasa", ""));
        }
        return coloured(line.toString(), style("leaf"), r);
    }

    // ------------------------------------------------------------ dice

    private static String pick(JsonArray from, RandomSource r) {
        return from.get(r.nextInt(from.size())).getAsString();
    }

    /** One of the village's colours for every '$' of an outfit (the same one: people dress to match), one dark one for every '!'. */
    private static String coloured(String line, JsonObject style, RandomSource r) {
        String colour = pick(style.getAsJsonArray("colours"), r), dark = pick(lists().getAsJsonArray("dark"), r);
        return line.trim().replaceAll(" +", ";").replace("$", colour).replace("!", dark).toLowerCase(Locale.ROOT);
    }
}
