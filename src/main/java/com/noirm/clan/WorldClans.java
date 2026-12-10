package com.noirm.clan;

import com.noirm.Noirm;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The clans known in this world. It starts empty and grows: every time someone (a player now,
 * villages and NPCs later) needs a clan, it's either a canon clan, a custom clan already known
 * here, or a brand-new generated one. Saved with the world.
 */
public final class WorldClans extends SavedData {
    private static final String NAME = "noirm_clans";
    /** Otherwise (not canon, see {@link ClanOdds}), chance they join a custom clan this world already knows (vs a new one). */
    public static final float KNOWN_CLAN_CHANCE = 0.5f;

    private final List<Clan> custom = new ArrayList<>();

    public static WorldClans get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(WorldClans::load, WorldClans::new, NAME);
    }

    /** Looks up any clan, canon or custom. */
    public Optional<Clan> find(String id) {
        return ClanData.canon(id).or(() -> custom.stream().filter(c -> c.id().equals(id)).findFirst());
    }

    public List<Clan> customClans() {
        return List.copyOf(custom);
    }

    /** All clans: canon first, then custom in the order they were discovered. */
    public List<Clan> allClans() {
        return Stream.concat(ClanData.canonClans().stream(), custom.stream()).toList();
    }

    /** Invents a new custom clan and remembers it. */
    public Clan generate(RandomSource random) {
        Clan clan = ClanGenerator.generate(random, allClans().stream().map(Clan::name).toList());
        custom.add(clan);
        setDirty();
        Noirm.LOGGER.info("A new clan was discovered: {} ({})", clan.name(), clan.id());
        return clan;
    }

    /**
     * Picks the clan for a newcomer: usually canon ({@link ClanOdds}: 80%, the great clans rarer than the
     * common ones), otherwise a known or brand-new custom clan.
     */
    public Clan rollForNewcomer(RandomSource random) {
        List<Clan> canon = ClanData.canonClans();
        ClanOdds odds = ClanOdds.get();
        com.noirm.run.RunSettings run = com.noirm.run.RunSettings.current();
        // the run's odds (docs/WAVE_UNIQUE_RUNS.md): tier and per-clan multipliers, kekkei genkai and eyes, pity
        float[] factors = com.noirm.run.RunOdds.factors(run, com.noirm.run.RunSettings.Category.CLANS, runItems(canon, odds),
                odds.canonShare());
        int[] weights = new int[canon.size()];
        int total = 0;
        for (int i = 0; i < weights.length; i++) {
            Clan c = canon.get(i);
            // this world's clan power map (docs/WAVE_UNIQUE.md): dominant clans turn up more, nearly extinct ones less
            weights[i] = factors[i] <= 0f ? 0 : Math.max(1, Math.round(odds.weight(c) * 10
                    * com.noirm.living.history.WorldHistory.currentWeightFactor(c.id()) * factors[i]));
            total += weights[i];
        }
        if (total > 0 && random.nextFloat() < com.noirm.run.RunOdds.canonShare(run, odds.canonShare())) {
            return pickCanon(canon, weights, total, random);
        }
        boolean kekkeiWorld = run.has(com.noirm.run.RunSettings.Rule.KEKKEI_WORLD);
        List<Clan> known = kekkeiWorld ? custom.stream().filter(c -> c.kekkeiGenkai().isPresent()).toList() : custom;
        if (!known.isEmpty() && random.nextFloat() < KNOWN_CLAN_CHANCE) {
            return known.get(random.nextInt(known.size()));
        }
        if (kekkeiWorld && total > 0) {
            return pickCanon(canon, weights, total, random); // everyone has a kekkei genkai: a new clan wouldn't
        }
        return generate(random);
    }

    private static Clan pickCanon(List<Clan> canon, int[] weights, int total, RandomSource random) {
        int roll = random.nextInt(total);
        for (int i = 0; i < weights.length; i++) {
            roll -= weights[i];
            if (roll < 0) {
                return canon.get(i);
            }
        }
        return canon.get(canon.size() - 1);
    }

    /** The canon clans as odds items (base weight, kekkei genkai, eyes), in the same order. */
    public static List<com.noirm.run.RunOdds.Item> runItems(List<Clan> canon, ClanOdds odds) {
        List<com.noirm.run.RunOdds.Item> items = new java.util.ArrayList<>(canon.size());
        for (Clan c : canon) {
            String kg = c.kekkeiGenkai().orElse(null);
            items.add(new com.noirm.run.RunOdds.Item(c.id(), odds.weight(c), kg != null, kg != null && com.noirm.run.RunOdds.EYES.contains(kg)));
        }
        return items;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Clan clan : custom) {
            Clan.CODEC.encodeStart(NbtOps.INSTANCE, clan).result().ifPresent(list::add);
        }
        tag.put("Custom", list);
        return tag;
    }

    /**
     * A generated clan saved before clans had perks gets a perk package, always the same one for
     * the same clan (seeded by its id), so every world and member agree.
     */
    public static Clan upgrade(Clan clan) {
        if (clan.canon() || !clan.packages().isEmpty() || !clan.perks().isEmpty() || com.noirm.traits.Talents.packages().isEmpty()) {
            return clan;
        }
        return ClanGenerator.withPackages(clan, RandomSource.create(clan.id().hashCode()));
    }

    /** Reads saved clans (also used by tests). */
    public static WorldClans load(CompoundTag tag) {
        WorldClans clans = new WorldClans();
        for (Tag entry : tag.getList("Custom", Tag.TAG_COMPOUND)) {
            Clan.CODEC.parse(NbtOps.INSTANCE, entry).resultOrPartial(e -> Noirm.LOGGER.error("Bad saved clan: {}", e))
                    .map(WorldClans::upgrade)
                    .ifPresent(clans.custom::add);
        }
        return clans;
    }
}
