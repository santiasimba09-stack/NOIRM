package com.noirm.dna;

import com.noirm.clan.Clan;
import com.noirm.clan.ClanData;
import com.noirm.config.NoirmConfig;
import com.noirm.economy.Shop;
import com.noirm.entity.VillageMerchant;
import com.noirm.mission.PlayerRank;
import com.noirm.registry.NoirmEntities;
import com.noirm.vfx.Vfx;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;

/**
 * The black market (docs/WAVE_DNA.md): a masked dealer (a {@link VillageMerchant} with
 * {@link VillageMerchant#SHOP_BLACK_MARKET}) turns up near you at night now and then ({@code dna.blackMarketChance}
 * a minute), stays until dawn, sells a few DNA samples (stock changes daily; rarely Hashirama cells) and buys yours.
 */
public final class BlackMarket {
    public static final String DEALER_TAG = "noirm_black_market";
    /** Samples on offer, their price (base + purity × per-purity) and how pure they are. */
    public static final int STOCK = 3;
    public static final int PRICE_BASE = 300, PRICE_PER_PURITY = 1200;
    public static final float MIN_PURITY = 0.4f, MAX_PURITY = 0.85f;
    /** Chance the day's stock holds Hashirama cells, and their price. */
    public static final float CELLS_CHANCE = 0.15f;
    /** How often a dealer has chakra metal, and what one bar costs. */
    private static final float METAL_CHANCE = 0.5f;
    private static final int METAL_PRICE = 1400;
    public static final int CELLS_PRICE = 8000;
    /** What the dealer pays. */
    public static final int BUYS_SAMPLE = 100, BUYS_CELLS = 3000;
    /** No second dealer within this many blocks. */
    public static final double APART = 96;

    private BlackMarket() {}

    /** The dealer's rows for the shop screen. Stock is the same all day for one dealer. */
    public static void addRows(VillageMerchant dealer, net.minecraft.world.entity.player.Player player, List<Shop.Row> rows) {
        List<Clan> clans = ClanData.canonClans();
        long now = dealer.level().getGameTime();
        RandomSource random = RandomSource.create(dealer.getUUID().getLeastSignificantBits() ^ (now / Samples.DAY));
        if (!clans.isEmpty()) {
            for (int i = 0; i < STOCK; i++) {
                Clan clan = clans.get(random.nextInt(clans.size()));
                float purity = MIN_PURITY + random.nextFloat() * (MAX_PURITY - MIN_PURITY);
                rows.add(new Shop.Row(Samples.create(clan.id(), purity, now), PRICE_BASE + Math.round(purity * PRICE_PER_PURITY),
                        false, PlayerRank.ACADEMY));
            }
        }
        if (random.nextFloat() < METAL_CHANCE) { // fell off an ANBU cart
            rows.add(new Shop.Row(new ItemStack(com.noirm.weapon.WardrobeArms.CHAKRA_METAL_INGOT.get()), METAL_PRICE, false, PlayerRank.ACADEMY));
        }
        if (random.nextFloat() < CELLS_CHANCE) {
            rows.add(new Shop.Row(new ItemStack(DnaRegistry.HASHIRAMA_CELLS.get()), CELLS_PRICE, false, PlayerRank.ACADEMY));
        }
        rows.add(new Shop.Row(new ItemStack(DnaRegistry.DNA_SAMPLE.get()), BUYS_SAMPLE, true, PlayerRank.ACADEMY));
        rows.add(new Shop.Row(new ItemStack(DnaRegistry.HASHIRAMA_CELLS.get()), BUYS_CELLS, true, PlayerRank.ACADEMY));
    }

    /** Once a minute at night: maybe a dealer turns up near {@code player}. Returns the dealer, or null. */
    public static VillageMerchant maybeSpawn(ServerPlayer player, RandomSource random) {
        ServerLevel level = player.serverLevel();
        if (!NoirmConfig.DNA_ENABLED.get() || level.dimension() != Level.OVERWORLD || !level.isNight()
                || random.nextFloat() >= NoirmConfig.f(NoirmConfig.DNA_BLACK_MARKET_CHANCE) || dealerNear(player)) {
            return null;
        }
        double angle = random.nextDouble() * Math.PI * 2;
        double dist = 10 + random.nextInt(7);
        int x = (int) Math.floor(player.getX() + Math.cos(angle) * dist);
        int z = (int) Math.floor(player.getZ() + Math.sin(angle) * dist);
        BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        return spawnDealer(level, pos);
    }

    /** Puts a dealer at {@code pos}, until the next dawn. */
    public static VillageMerchant spawnDealer(ServerLevel level, BlockPos pos) {
        VillageMerchant dealer = NoirmEntities.VILLAGE_MERCHANT.get().create(level);
        if (dealer == null) {
            return null;
        }
        dealer.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0f, 0f);
        dealer.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null, null);
        dealer.setup(VillageMerchant.Role.MERCHANT, VillageMerchant.SHOP_BLACK_MARKET, pos, pos, 4);
        dealer.addTag(DEALER_TAG);
        long day = level.getDayTime() / Samples.DAY;
        dealer.getPersistentData().putLong("noirm_dealer_until", level.getGameTime() + ((day + 1) * Samples.DAY - level.getDayTime()));
        dealer.setCustomName(Component.translatable("entity.noirm.villager.black_market_dealer"));
        level.addFreshEntity(dealer);
        Vfx.burst(level, Vfx.smoke(0x303030, 0.7f, 24), dealer.position().add(0, 1, 0), 10, 0.4, 0.03);
        return dealer;
    }

    private static boolean dealerNear(ServerPlayer player) {
        return !player.level().getEntitiesOfClass(VillageMerchant.class, player.getBoundingBox().inflate(APART),
                m -> m.getTags().contains(DEALER_TAG)).isEmpty();
    }

    /** A dealer leaves at dawn (every second of its life). */
    public static void tickDealer(VillageMerchant dealer) {
        if (dealer.getTags().contains(DEALER_TAG) && dealer.level().getGameTime() >= dealer.getPersistentData().getLong("noirm_dealer_until")) {
            Vfx.burst(dealer.level(), Vfx.smoke(0x303030, 0.7f, 24), dealer.position().add(0, 1, 0), 10, 0.4, 0.03);
            dealer.discard();
        }
    }
}
