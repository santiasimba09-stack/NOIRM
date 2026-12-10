package com.noirm.science;

import com.noirm.economy.Shop;
import com.noirm.entity.VillageMerchant;
import com.noirm.mission.PlayerRank;
import com.noirm.pills.PillItems;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;

/**
 * Science in the shops (docs/WAVE_SCIENCE.md). Weighted suits and blindfolds are old ninja gear: every weaponsmith has
 * them. The rest depends on the world's tech age: in a <b>modern</b> world general stores sell the gauge, reagents and
 * the lab machines, weaponsmiths the drain band, scroll sellers the drug notes. In a <b>classic</b> world only the black
 * market has tech, dearer. The black market always has a few training drugs, and is the only shop with Kara's overdrive
 * formula.
 */
public final class ScienceShop {
    public static final int SUIT = 600, BLINDFOLD = 80, GAUGE = 900, REAGENT = 60, BAND = 1500, NOTES = 1200, FORMULA = 9000;
    public static final int POD = 12000, SCANNER = 4000, REFLEX = 3000, PRESS = 3000;
    /** What the black market charges for tech in a classic world, × the modern price. */
    public static final float CLASSIC_MARKUP = 1.6f;
    /** Training drugs the black market has each day, and their price range. */
    public static final int MARKET_DRUGS = 2, DRUG_MIN = 350, DRUG_MAX = 800;

    private ScienceShop() {}

    private static void row(List<Shop.Row> rows, Item item, int count, int price, PlayerRank rank) {
        rows.add(new Shop.Row(new ItemStack(item, count), price, false, rank));
    }

    public static void addRows(VillageMerchant merchant, List<Shop.Row> rows) {
        int shop = merchant.shop();
        boolean modern = TechAge.modern(merchant.level());
        if (shop == VillageMerchant.SHOP_WEAPONS) {
            row(rows, Science.WEIGHTED_SUIT.get(), 1, SUIT, PlayerRank.ACADEMY);
            row(rows, Science.BLINDFOLD.get(), 1, BLINDFOLD, PlayerRank.ACADEMY);
            if (modern) {
                row(rows, Science.DRAIN_BAND.get(), 1, BAND, PlayerRank.CHUNIN);
            }
        }
        if (modern && shop == VillageMerchant.SHOP_GENERAL) {
            row(rows, Science.CHAKRA_GAUGE.get(), 1, GAUGE, PlayerRank.ACADEMY);
            row(rows, Science.LAB_REAGENT.get(), 4, REAGENT * 4, PlayerRank.ACADEMY);
            row(rows, Science.BODY_SCANNER_ITEM.get(), 1, SCANNER, PlayerRank.GENIN);
            row(rows, Science.REFLEX_TRAINER_ITEM.get(), 1, REFLEX, PlayerRank.GENIN);
            row(rows, Science.CHAKRA_PRESS_ITEM.get(), 1, PRESS, PlayerRank.GENIN);
            row(rows, Science.SIMULATOR_POD_ITEM.get(), 1, POD, PlayerRank.CHUNIN);
        }
        if (modern && shop == VillageMerchant.SHOP_SCROLLS) {
            row(rows, Science.DRUG_NOTES.get(), 1, NOTES, PlayerRank.CHUNIN);
        }
        if (shop == VillageMerchant.SHOP_BLACK_MARKET) {
            float k = modern ? 1f : CLASSIC_MARKUP;
            if (!modern) {
                row(rows, Science.CHAKRA_GAUGE.get(), 1, Math.round(GAUGE * k), PlayerRank.ACADEMY);
                row(rows, Science.LAB_REAGENT.get(), 4, Math.round(REAGENT * 4 * k), PlayerRank.ACADEMY);
                row(rows, Science.DRAIN_BAND.get(), 1, Math.round(BAND * k), PlayerRank.ACADEMY);
                row(rows, Science.DRUG_NOTES.get(), 1, Math.round(NOTES * k), PlayerRank.ACADEMY);
            }
            row(rows, Science.OVERDRIVE_FORMULA.get(), 1, FORMULA, PlayerRank.ACADEMY);
            long day = merchant.level().getDayTime() / 24000L;
            RandomSource random = RandomSource.create(merchant.getUUID().getLeastSignificantBits() ^ day * 977L);
            List<RegistryObject<Item>> drugs = PillItems.drugs();
            for (int i = 0; i < MARKET_DRUGS; i++) {
                Item drug = drugs.get(random.nextInt(drugs.size() - 1)).get(); // never the overdrive serum itself
                row(rows, drug, 1, DRUG_MIN + random.nextInt(DRUG_MAX - DRUG_MIN + 1), PlayerRank.ACADEMY);
            }
        }
    }
}
