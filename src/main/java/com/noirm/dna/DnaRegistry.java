package com.noirm.dna;

import com.mojang.serialization.Codec;
import com.noirm.Noirm;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;

/** The DNA wave's items, the gene lab, the Rejection effect and the DNA loot modifier (docs/WAVE_DNA.md). */
public final class DnaRegistry {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, Noirm.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, Noirm.MOD_ID);
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, Noirm.MOD_ID);
    private static final DeferredRegister<Codec<? extends IGlobalLootModifier>> LOOT =
            DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, Noirm.MOD_ID);

    public static final RegistryObject<Block> GENE_LAB = BLOCKS.register("gene_lab",
            () -> new GeneLabBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3f, 6f)
                    .sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops()));
    public static final RegistryObject<BlockEntityType<GeneLabBlockEntity>> GENE_LAB_ENTITY = BLOCK_ENTITIES.register("gene_lab",
            () -> BlockEntityType.Builder.of(GeneLabBlockEntity::new, GENE_LAB.get()).build(null));

    public static final RegistryObject<Item> GENE_LAB_ITEM = ITEMS.register("gene_lab",
            () -> new BlockItem(GENE_LAB.get(), new Item.Properties()));
    public static final RegistryObject<Item> DNA_SAMPLE = ITEMS.register("dna_sample",
            () -> new SampleItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> SAMPLE_KIT = ITEMS.register("sample_kit",
            () -> new SampleKitItem(new Item.Properties().stacksTo(1).durability(24)));
    public static final RegistryObject<Item> SAMPLE_JAR = ITEMS.register("sample_jar",
            () -> new SampleJarItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> HASHIRAMA_CELLS = ITEMS.register("hashirama_cells",
            () -> new CellsItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));
    public static final RegistryObject<Item> LIMITER_SEAL = ITEMS.register("limiter_seal",
            () -> new LimiterSealItem(new Item.Properties().stacksTo(8).rarity(Rarity.UNCOMMON)));

    /** The body fighting foreign blood: slower, weaker hits (the rest is in {@link Genome#contribute}). Milk doesn't help. */
    public static final RegistryObject<MobEffect> REJECTION = EFFECTS.register("dna_rejection", () -> new RejectionEffect()
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, "a3d1e6f0-1c2b-4d3e-8f4a-5b6c7d8e9f01", -0.15,
                    AttributeModifier.Operation.MULTIPLY_TOTAL)
            .addAttributeModifier(Attributes.ATTACK_DAMAGE, "a3d1e6f0-1c2b-4d3e-8f4a-5b6c7d8e9f02", -0.25,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));

    public static final RegistryObject<Codec<DnaLoot>> DNA_LOOT = LOOT.register("dna_loot", DnaLoot.CODEC);

    private static final class RejectionEffect extends MobEffect {
        RejectionEffect() {
            super(MobEffectCategory.HARMFUL, 0x7A3A5A);
        }

        @Override
        public List<ItemStack> getCurativeItems() {
            return new ArrayList<>(); // milk doesn't cure your own blood fighting itself
        }
    }

    private DnaRegistry() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        ITEMS.register(modBus);
        EFFECTS.register(modBus);
        LOOT.register(modBus);
        modBus.addListener(DnaRegistry::creativeTabs);
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(SAMPLE_KIT);
            event.accept(SAMPLE_JAR);
            event.accept(LIMITER_SEAL);
            event.accept(HASHIRAMA_CELLS);
        } else if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(GENE_LAB_ITEM);
        }
    }
}
