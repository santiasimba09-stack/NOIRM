package com.noirm.run;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noirm.Noirm;
import com.noirm.run.RunOdds.Item;
import com.noirm.run.RunOdds.Row;
import com.noirm.run.RunSettings.Category;
import net.minecraft.util.RandomSource;
import net.minecraftforge.fml.ModList;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Everything a run's odds cover, per category, at base weights: the canon clans (with the canon share of clan rolls),
 * births, origins and gifts. {@link #server()} reads the loaded data; {@link #fromJar()} reads the mod's built-in data
 * files, for the NOIRM World screen at the title screen where no server (and no data pack) is running yet.
 */
public record RunCatalog(List<Item> clans, float canonShare, List<Item> births, List<Item> origins, List<Item> gifts,
                         Map<String, String> clanNames) {

    /** From the data the server has loaded (sorted by id, so rolls and tables walk them in one order). */
    public static RunCatalog server() {
        Map<String, String> names = new HashMap<>();
        for (com.noirm.clan.Clan c : com.noirm.clan.ClanData.canonClans()) {
            names.put(c.id(), c.name());
        }
        return new RunCatalog(serverItems(Category.CLANS), com.noirm.clan.ClanOdds.get().canonShare(), serverItems(Category.BIRTHS),
                serverItems(Category.ORIGINS), serverItems(Category.GIFTS), names);
    }

    /** One category's items from the loaded data, sorted by id. */
    public static List<Item> serverItems(Category c) {
        List<Item> out = new ArrayList<>();
        switch (c) {
            case CLANS -> out.addAll(com.noirm.clan.WorldClans.runItems(com.noirm.clan.ClanData.canonClans(), com.noirm.clan.ClanOdds.get()));
            case BIRTHS -> com.noirm.dna.Births.all().forEach((id, b) -> out.add(Item.of(id, b.weight())));
            case ORIGINS -> com.noirm.living.LivingData.origins().forEach((id, o) -> out.add(Item.of(id, com.noirm.living.LivingData.num(o, "weight", 1f))));
            case GIFTS -> com.noirm.traits.Talents.all().forEach((id, t) -> {
                if (t.weight() > 0) {
                    out.add(Item.of(id, t.weight()));
                }
            });
        }
        return sorted(out);
    }

    /** The chance (0–1) one roll of {@code c} comes out {@code id} in the running world. */
    public static float chanceNow(Category c, String id) {
        if (c == Category.CLANS) {
            return server().chance(RunSettings.current(), c, id);
        }
        return RunOdds.table(RunSettings.current(), c, serverItems(c), 1f, 1f).stream()
                .filter(r -> r.id().equals(id)).map(RunOdds.Row::share).findFirst().orElse(0f);
    }

    /** An item's tier in the running world's data (Civilian if unknown). */
    public static RunSettings.Tier tierNow(Category c, String id) {
        List<Item> list = serverItems(c);
        float[] shares = RunOdds.baseShares(list, c == Category.CLANS ? com.noirm.clan.ClanOdds.get().canonShare() : 1f);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id().equals(id)) {
                return RunOdds.tier(shares[i]);
            }
        }
        return RunSettings.Tier.CIVILIAN;
    }

    static Item clanItem(String id, float weight, String kekkei) {
        return new Item(id, weight, kekkei != null && !kekkei.isEmpty(), kekkei != null && RunOdds.EYES.contains(kekkei));
    }

    private static List<Item> sorted(List<Item> items) {
        items.sort(Comparator.comparing(Item::id));
        return List.copyOf(items);
    }

    public List<Item> items(Category c) {
        return switch (c) {
            case CLANS -> clans;
            case BIRTHS -> births;
            case ORIGINS -> origins;
            case GIFTS -> gifts;
        };
    }

    /** The share of the category these items cover at base odds (the canon share for clans). */
    public float baseScale(Category c) {
        return c == Category.CLANS ? canonShare : 1f;
    }

    /** The share they cover under {@code s}. */
    public float scaleNow(RunSettings s, Category c) {
        return c == Category.CLANS ? RunOdds.canonShare(s, canonShare) : 1f;
    }

    public List<Row> table(RunSettings s, Category c) {
        return RunOdds.table(s, c, items(c), baseScale(c), scaleNow(s, c));
    }

    /** The chance (0–1) one roll of {@code c} comes out {@code id} under {@code s}. */
    public float chance(RunSettings s, Category c, String id) {
        for (Row row : table(s, c)) {
            if (row.id().equals(id)) {
                return row.share();
            }
        }
        return 0f;
    }

    /** An item's tier at base odds (Civilian when it isn't in the catalog: a generated clan, an unknown id). */
    public RunSettings.Tier tierOf(Category c, String id) {
        List<Item> list = items(c);
        float[] shares = RunOdds.baseShares(list, baseScale(c));
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id().equals(id)) {
                return RunOdds.tier(shares[i]);
            }
        }
        return RunSettings.Tier.CIVILIAN;
    }

    /**
     * A weighted pick among {@code items} under the current settings (null if every weight is 0). One
     * {@code nextFloat}, like the rolls it replaces.
     */
    public static String pick(Category c, List<Item> items, float baseScale, RandomSource random) {
        float[] factors = RunOdds.factors(RunSettings.current(), c, items, baseScale);
        float total = 0f;
        for (int i = 0; i < items.size(); i++) {
            total += Math.max(0f, items.get(i).weight()) * factors[i];
        }
        float roll = random.nextFloat() * total;
        if (total <= 0f) {
            return null;
        }
        String last = null;
        for (int i = 0; i < items.size(); i++) {
            float w = Math.max(0f, items.get(i).weight()) * factors[i];
            if (w <= 0f) {
                continue;
            }
            last = items.get(i).id();
            roll -= w;
            if (roll <= 0f) {
                return last;
            }
        }
        return last;
    }

    // ---------------------------------------------------------------- from the jar (title screen)

    private static RunCatalog jar;

    /** The mod's built-in data, read once (the title screen has no server). Never null; empty lists if unreadable. */
    public static synchronized RunCatalog fromJar() {
        if (jar == null) {
            jar = readJar();
        }
        return jar;
    }

    private static RunCatalog readJar() {
        Path data;
        try {
            data = ModList.get().getModFileById(Noirm.MOD_ID).getFile().findResource("data", Noirm.MOD_ID);
        } catch (RuntimeException e) {
            return new RunCatalog(List.of(), 0.8f, List.of(), List.of(), List.of(), Map.of());
        }
        Map<String, Integer> clanWeights = new HashMap<>();
        float canonShare = 0.8f;
        JsonObject odds = json(data.resolve("clan_odds").resolve("canon.json"));
        if (odds != null) {
            canonShare = odds.has("canon_share") ? odds.get("canon_share").getAsFloat() : canonShare;
            if (odds.has("weights")) {
                odds.getAsJsonObject("weights").entrySet().forEach(e -> clanWeights.put(e.getKey(), e.getValue().getAsInt()));
            }
        }
        List<Item> clans = new ArrayList<>();
        Map<String, String> names = new HashMap<>();
        forEachJson(data.resolve("clans"), (id, o) -> {
            int own = o.has("weight") ? o.get("weight").getAsInt() : 1;
            String kg = o.has("kekkei_genkai") ? o.get("kekkei_genkai").getAsString() : null;
            clans.add(clanItem(id, Math.max(1, clanWeights.getOrDefault(id, own)), kg));
            names.put(id, o.has("name") ? o.get("name").getAsString() : id);
        });
        List<Item> births = new ArrayList<>();
        forEachJson(data.resolve("births"), (id, o) -> births.add(Item.of(id, o.has("weight") ? o.get("weight").getAsFloat() : 1f)));
        List<Item> origins = new ArrayList<>();
        forEachJson(data.resolve("living").resolve("origins"), (id, o) -> origins.add(Item.of(id, o.has("weight") ? o.get("weight").getAsFloat() : 1f)));
        List<Item> gifts = new ArrayList<>();
        forEachJson(data.resolve("traits"), (id, o) -> {
            int w = o.has("weight") ? o.get("weight").getAsInt() : 10;
            if (w > 0) {
                gifts.add(Item.of(id, w));
            }
        });
        JsonObject tiers = json(data.resolve("run").resolve("tiers.json"));
        if (tiers != null) {
            RunTiers.apply(tiers);
        }
        return new RunCatalog(sorted(clans), canonShare, sorted(births), sorted(origins), sorted(gifts), names);
    }

    private static JsonObject json(Path file) {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonElement el = JsonParser.parseReader(in);
            return el.isJsonObject() ? el.getAsJsonObject() : null;
        } catch (IOException | RuntimeException e) {
            Noirm.LOGGER.warn("Couldn't read {}: {}", file, e.toString());
            return null;
        }
    }

    private static void forEachJson(Path folder, java.util.function.BiConsumer<String, JsonObject> each) {
        if (!Files.isDirectory(folder)) {
            return;
        }
        try (Stream<Path> files = Files.list(folder)) {
            files.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().forEach(p -> {
                JsonObject o = json(p);
                String name = p.getFileName().toString();
                if (o != null) {
                    each.accept(name.substring(0, name.length() - 5), o);
                }
            });
        } catch (IOException e) {
            Noirm.LOGGER.warn("Couldn't list {}: {}", folder, e.toString());
        }
    }
}
