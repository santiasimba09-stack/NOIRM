package com.noirm.science;

import com.noirm.Noirm;
import com.noirm.gear.GearMaterial;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Science that trains (docs/WAVE_SCIENCE.md, S1): the chakra gauge, training gear, lab reagents and drug notes, the four
 * lab machines (simulator pod, body scanner, reflex trainer, chakra press), the simulation's own blocks and the
 * training dart. The drugs themselves are pills ({@code pills/PillItems}). Icons, block faces and models come from
 * {@code tools/sciencegen/gen_science.py}.
 */
public final class Science {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, Noirm.MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Noirm.MOD_ID);

    private static BlockBehaviour.Properties machine() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3f, 8f).sound(SoundType.METAL)
                .noOcclusion().lightLevel(s -> 7);
    }

    // ---------------------------------------------------------------- lab machines
    public static final RegistryObject<Block> SIMULATOR_POD = BLOCKS.register("simulator_pod", () -> new MachineBlock(MachineBlock.Kind.SIMULATOR, machine()));
    public static final RegistryObject<Block> BODY_SCANNER = BLOCKS.register("body_scanner", () -> new MachineBlock(MachineBlock.Kind.SCANNER, machine()));
    public static final RegistryObject<Block> REFLEX_TRAINER = BLOCKS.register("reflex_trainer", () -> new MachineBlock(MachineBlock.Kind.REFLEX, machine()));
    public static final RegistryObject<Block> CHAKRA_PRESS = BLOCKS.register("chakra_press", () -> new MachineBlock(MachineBlock.Kind.PRESS, machine()));

    // ---------------------------------------------------------------- the simulation's own blocks (only built in there)
    /** Dark tiles with glowing grid lines: the floor of every arena. */
    public static final RegistryObject<Block> SIM_GRID = BLOCKS.register("sim_grid", () -> new Block(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_CYAN).strength(-1f, 3600000f).noLootTable().lightLevel(s -> 9).sound(SoundType.GLASS)));
    /** The arena's edge: a pane of light you can't pass. */
    public static final RegistryObject<Block> SIM_WALL = BLOCKS.register("sim_wall", () -> new SimWallBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_LIGHT_BLUE).strength(-1f, 3600000f).noLootTable().lightLevel(s -> 12).noOcclusion()
            .sound(SoundType.GLASS).isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false)));
    /** A solid block of data: pillars, cover and ruins in the arenas. */
    public static final RegistryObject<Block> SIM_CUBE = BLOCKS.register("sim_cube", () -> new Block(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_BLUE).strength(1.5f, 6f).noLootTable().lightLevel(s -> 6).sound(SoundType.AMETHYST)));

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

    public static final RegistryObject<Item> SIMULATOR_POD_ITEM = ITEMS.register("simulator_pod", () -> new BlockItem(SIMULATOR_POD.get(), new Item.Properties().rarity(Rarity.RARE)));
    public static final RegistryObject<Item> BODY_SCANNER_ITEM = ITEMS.register("body_scanner", () -> new BlockItem(BODY_SCANNER.get(), new Item.Properties().rarity(Rarity.UNCOMMON)));
    public static final RegistryObject<Item> REFLEX_TRAINER_ITEM = ITEMS.register("reflex_trainer", () -> new BlockItem(REFLEX_TRAINER.get(), new Item.Properties().rarity(Rarity.UNCOMMON)));
    public static final RegistryObject<Item> CHAKRA_PRESS_ITEM = ITEMS.register("chakra_press", () -> new BlockItem(CHAKRA_PRESS.get(), new Item.Properties().rarity(Rarity.UNCOMMON)));
    public static final RegistryObject<Item> SIM_GRID_ITEM = ITEMS.register("sim_grid", () -> new BlockItem(SIM_GRID.get(), new Item.Properties()));
    public static final RegistryObject<Item> SIM_WALL_ITEM = ITEMS.register("sim_wall", () -> new BlockItem(SIM_WALL.get(), new Item.Properties()));
    public static final RegistryObject<Item> SIM_CUBE_ITEM = ITEMS.register("sim_cube", () -> new BlockItem(SIM_CUBE.get(), new Item.Properties()));

    // ---------------------------------------------------------------- the reflex trainer's dart
    public static final RegistryObject<EntityType<TrainingDart>> TRAINING_DART = ENTITIES.register("training_dart",
            () -> EntityType.Builder.<TrainingDart>of(TrainingDart::new, MobCategory.MISC)
                    .sized(0.3f, 0.3f).clientTrackingRange(6).updateInterval(1)
                    .build(Noirm.id("training_dart").toString()));

    private Science() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener(Science::creativeTabs);
        TechViews.init(); // masters react to tech training
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(CHAKRA_GAUGE);
            event.accept(DRAIN_BAND);
            event.accept(DRUG_NOTES);
            event.accept(OVERDRIVE_FORMULA);
            event.accept(MIND_SEAL_SCROLL);
        } else if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(WEIGHTED_SUIT);
            event.accept(BLINDFOLD);
        } else if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept(LAB_REAGENT);
        } else if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(SIMULATOR_POD_ITEM);
            event.accept(BODY_SCANNER_ITEM);
            event.accept(REFLEX_TRAINER_ITEM);
            event.accept(CHAKRA_PRESS_ITEM);
        } else if (event.getTabKey() == CreativeModeTabs.OP_BLOCKS && event.hasPermissions()) {
            event.accept(SIM_GRID_ITEM);
            event.accept(SIM_WALL_ITEM);
            event.accept(SIM_CUBE_ITEM);
        }
    }
}
