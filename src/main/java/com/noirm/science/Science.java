package com.noirm.science;

import com.noirm.Noirm;
import com.noirm.gear.GearMaterial;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.MissingMappingsEvent;
import net.minecraftforge.registries.RegistryObject;

import java.util.Set;

/**
 * What helps you train that isn't sweat (docs/WAVE_SCIENCE.md, S1): the chakra gauge, training gear, lab reagents and
 * drug notes, the dream scroll and the blood paper. The drugs themselves are pills ({@code pills/PillItems}). Icons come
 * from {@code tools/sciencegen/gen_science.py}. The four lab machines went with 0.66.0 (docs/WAVE_TRAINING.md).
 */
public final class Science {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);

    // ---------------------------------------------------------------- items
    public static final RegistryObject<Item> CHAKRA_GAUGE = ITEMS.register("chakra_gauge",
            () -> new GaugeItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final RegistryObject<Item> WEIGHTED_SUIT = ITEMS.register("weighted_suit",
            () -> new TrainingGear.SuitItem(GearMaterial.MESH, ArmorItem.Type.CHESTPLATE, new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> DRAIN_BAND = ITEMS.register("chakra_drain_band",
            () -> new TrainingGear.DrainBandItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final RegistryObject<Item> BLINDFOLD = ITEMS.register("blindfold",
            () -> new TrainingGear.BlindfoldItem(GearMaterial.WRAPS, ArmorItem.Type.HELMET, new Item.Properties().stacksTo(1)));
    /** Vials of lab chemicals: what training drugs are brewed from (with herbs). */
    public static final RegistryObject<Item> LAB_REAGENT = ITEMS.register("lab_reagent", () -> new Item(new Item.Properties()));
    /** A scientist's notes: teaches every training drug's recipe but the overdrive serum. */
    public static final RegistryObject<Item> DRUG_NOTES = ITEMS.register("drug_notes",
            () -> new DrugNotesItem(false, new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON)));
    /** Taiko's mind seal on paper (S2): opens your mind at once, one use ({@code mind.MindSealItem}). */
    public static final RegistryObject<Item> MIND_SEAL_SCROLL = ITEMS.register("mind_seal_scroll",
            () -> new com.noirm.mind.MindSealItem(new Item.Properties().stacksTo(16).rarity(Rarity.RARE)));
    /** Kara's formula: teaches the forbidden overdrive serum. */
    public static final RegistryObject<Item> OVERDRIVE_FORMULA = ITEMS.register("overdrive_formula",
            () -> new DrugNotesItem(true, new Item.Properties().stacksTo(16).rarity(Rarity.RARE)));

    /** You remember everybody you fought: lie down with it and meet them again in a dream ({@link Simulator}). Never used up. */
    public static final RegistryObject<Item> DREAM_SCROLL = ITEMS.register("dream_scroll",
            () -> new DreamScroll(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    /** A medic's paper: a drop of blood on it, and it shows what somebody was born with ({@link PotentialScan}). */
    public static final RegistryObject<Item> BLOOD_PAPER = ITEMS.register("blood_paper", () -> new BloodPaper(new Item.Properties().stacksTo(16)));

    private Science() {}

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(Science::creativeTabs);
        TechViews.init(); // masters react to tech training
        MinecraftForge.EVENT_BUS.addListener(Science::oldNames);
    }

    private static final Set<String> GONE = Set.of("simulator_pod", "body_scanner", "reflex_trainer", "chakra_press", "sim_grid", "sim_wall",
            "sim_cube", "training_dart");

    /** Worlds from before 0.66.0: a pod somebody carried becomes a dream scroll, a scanner blood paper; the rest is simply gone. */
    private static void oldNames(MissingMappingsEvent event) {
        event.getMappings(ForgeRegistries.Keys.ITEMS, Noirm.MOD_ID).forEach(m -> {
            switch (m.getKey().getPath()) {
                case "simulator_pod" -> m.remap(DREAM_SCROLL.get());
                case "body_scanner" -> m.remap(BLOOD_PAPER.get());
                default -> gone(m);
            }
        });
        event.getMappings(ForgeRegistries.Keys.BLOCKS, Noirm.MOD_ID).forEach(Science::gone);
        event.getMappings(ForgeRegistries.Keys.ENTITY_TYPES, Noirm.MOD_ID).forEach(Science::gone);
    }

    private static void gone(MissingMappingsEvent.Mapping<?> m) {
        if (GONE.contains(m.getKey().getPath())) {
            m.ignore();
        }
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(CHAKRA_GAUGE);
            event.accept(DRAIN_BAND);
            event.accept(DRUG_NOTES);
            event.accept(OVERDRIVE_FORMULA);
            event.accept(MIND_SEAL_SCROLL);
            event.accept(DREAM_SCROLL);
            event.accept(BLOOD_PAPER);
        } else if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(WEIGHTED_SUIT);
            event.accept(BLINDFOLD);
        } else if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept(LAB_REAGENT);
        }
    }
}
