package com.noirm.registry;

import com.noirm.Noirm;
import com.noirm.biju.SealingScrollItem;
import com.noirm.training.TrainingDummyItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Every item NOIRM adds. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class NoirmItems {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);

    public static final RegistryObject<Item> SPARRING_NINJA_SPAWN_EGG = ITEMS.register("sparring_ninja_spawn_egg",
            () -> new ForgeSpawnEggItem(NoirmEntities.SPARRING_NINJA, 0x2B2B33, 0xC23B22, new Item.Properties()));

    public static final RegistryObject<Item> TRAINING_DUMMY = ITEMS.register("training_dummy",
            () -> new TrainingDummyItem(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<Item> SEALING_SCROLL = ITEMS.register("sealing_scroll",
            () -> new SealingScrollItem(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<Item> TAILED_BEAST_SPAWN_EGG = ITEMS.register("tailed_beast_spawn_egg",
            () -> new ForgeSpawnEggItem(NoirmEntities.TAILED_BEAST, 0xD9661E, 0x3B1D0E, new Item.Properties()));

    /** One spawn egg per tailed beast (1–9 tails), colored after each beast. */
    private static final int[][] BEAST_EGG_COLORS = {
            {0xC9A86A, 0x5A3D1E}, {0x3A6FD8, 0x101C3A}, {0x7A8C78, 0xC0402A}, {0xB8402A, 0x5C2A1A}, {0xE8E2D4, 0x7A5A3A},
            {0xD8E8D0, 0x7AA0A0}, {0x6FB04A, 0x2A4A6A}, {0x7A4A6A, 0xE0D8C8}, {0xE07A20, 0x5A1A0A}};
    public static final java.util.List<RegistryObject<Item>> BEAST_SPAWN_EGGS = java.util.stream.IntStream.rangeClosed(1, 9)
            .mapToObj(t -> ITEMS.register("tailed_beast_" + t + "_spawn_egg", () -> (Item) new com.noirm.biju.BeastEggItem(t,
                    BEAST_EGG_COLORS[t - 1][0], BEAST_EGG_COLORS[t - 1][1], new Item.Properties())))
            .toList();

    /** Weights worn under the clothes ({@code workout/Weights}). */
    public static final RegistryObject<Item> TRAINING_WEIGHTS = ITEMS.register("training_weights",
            () -> new com.noirm.workout.Weights.WeightsItem(new Item.Properties().stacksTo(1)));

    /** Things to lift, as you carry them home: they stand in the world as {@code workout/LiftEntity}. */
    /** Everything else that stands in a training yard: posts, the wooden man, the puppet, the log, the target. */
    public static final java.util.Map<com.noirm.entity.TrainingDummy.Stuff, RegistryObject<Item>> DUMMIES = dummies();

    private static java.util.Map<com.noirm.entity.TrainingDummy.Stuff, RegistryObject<Item>> dummies() {
        var all = new java.util.EnumMap<com.noirm.entity.TrainingDummy.Stuff, RegistryObject<Item>>(com.noirm.entity.TrainingDummy.Stuff.class);
        for (var stuff : com.noirm.entity.TrainingDummy.Stuff.values()) {
            if (stuff != com.noirm.entity.TrainingDummy.Stuff.STRAW) {
                all.put(stuff, ITEMS.register("post_" + stuff.key(), () -> new com.noirm.training.TrainingDummyItem(stuff, new Item.Properties().stacksTo(8))));
            }
        }
        return all;
    }

    public static final RegistryObject<Item> RUN_FLAG = ITEMS.register("run_flag", () -> new net.minecraft.world.item.BlockItem(NoirmBlocks.RUN_FLAG.get(), new Item.Properties()));
    public static final RegistryObject<Item> SHOGI_BOARD = ITEMS.register("shogi_board", () -> new net.minecraft.world.item.BlockItem(NoirmBlocks.SHOGI_BOARD.get(), new Item.Properties()));
    public static final RegistryObject<Item> ARM_BARREL = ITEMS.register("arm_barrel", () -> new net.minecraft.world.item.BlockItem(NoirmBlocks.ARM_BARREL.get(), new Item.Properties()));
    public static final RegistryObject<Item> LEAPING_HEMP = ITEMS.register("leaping_hemp", () -> new net.minecraft.world.item.BlockItem(NoirmBlocks.LEAPING_HEMP.get(), new Item.Properties()));
    public static final java.util.List<RegistryObject<Item>> LIFTS = java.util.List.of(lift("lock", 16), lift("ring", 30), lift("stone", 40), lift("bar", 60), lift("hammer", 12));

    private static RegistryObject<Item> lift(String id, float kilos) {
        return ITEMS.register("lift_" + id, () -> new com.noirm.workout.LiftItem(id, kilos, new Item.Properties().stacksTo(1)));
    }

    /** A bowl of ramen from a village stand: a filling meal (gives the bowl back). */
    public static final RegistryObject<Item> RAMEN = ITEMS.register("ramen",
            () -> new net.minecraft.world.item.BowlFoodItem(new Item.Properties().stacksTo(16)
                    .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(10).saturationMod(0.9f).build())));

    public static final RegistryObject<Item> VILLAGE_MERCHANT_SPAWN_EGG = ITEMS.register("village_merchant_spawn_egg",
            () -> new ForgeSpawnEggItem(NoirmEntities.VILLAGE_MERCHANT, 0xE8D3A9, 0xD9661E, new Item.Properties()));

    /** Mount Myōboku's toad, and its giant leaf plant blocks (world wave 1). */
    public static final RegistryObject<Item> MYOBOKU_TOAD_SPAWN_EGG = ITEMS.register("myoboku_toad_spawn_egg",
            () -> new ForgeSpawnEggItem(NoirmEntities.MYOBOKU_TOAD, 0xC9822E, 0x5E7A33, new Item.Properties()));
    public static final RegistryObject<Item> MYOBOKU_STALK = ITEMS.register("myoboku_stalk",
            () -> new net.minecraft.world.item.BlockItem(NoirmBlocks.MYOBOKU_STALK.get(), new Item.Properties()));
    public static final RegistryObject<Item> MYOBOKU_LEAF = ITEMS.register("myoboku_leaf",
            () -> new net.minecraft.world.item.BlockItem(NoirmBlocks.MYOBOKU_LEAF.get(), new Item.Properties()));

    /** Straw mats, as in the great clans' houses. */
    public static final RegistryObject<Item> TATAMI = ITEMS.register("tatami",
            () -> new net.minecraft.world.item.BlockItem(NoirmBlocks.TATAMI.get(), new Item.Properties()));
    /** The ringed eye from a shrine, for over your own door. */
    public static final RegistryObject<Item> WHEEL_PLAQUE = ITEMS.register("wheel_plaque",
            () -> new net.minecraft.world.item.BlockItem(NoirmBlocks.WHEEL_PLAQUE.get(), new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON)));

    /** Eyes taken from a fallen Uchiha, for transplants (see dojutsu/MangekyoTransplant). */
    public static final RegistryObject<Item> SHARINGAN_EYE = ITEMS.register("sharingan_eye",
            () -> new com.noirm.dojutsu.SharinganEyeItem(new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final RegistryObject<Item> MANGEKYO_EYES = ITEMS.register("mangekyo_eyes",
            () -> new com.noirm.dojutsu.SharinganEyeItem(new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC)));
    /** Two ringed eyes that were somebody else's (rinnegan/RinneEyesItem). */
    public static final RegistryObject<Item> RINNEGAN_EYES = ITEMS.register("rinnegan_eyes",
            () -> new com.noirm.rinnegan.RinneEyesItem(new Item.Properties().stacksTo(1).fireResistant().rarity(net.minecraft.world.item.Rarity.EPIC)));
    /** Gives a Susanoo the colour it was mixed in (dojutsu/ColourSealRecipe). */
    public static final RegistryObject<Item> COLOUR_SEAL = ITEMS.register("colour_seal",
            () -> new com.noirm.dojutsu.ColourSealItem(new Item.Properties().stacksTo(16)));
    /** A master (Might Guy unless the egg's {@code EntityTag} names another, e.g. {@code {Master:"noirm:might_guy"}}). */
    public static final RegistryObject<Item> MASTER_SPAWN_EGG = ITEMS.register("master_spawn_egg",
            () -> new ForgeSpawnEggItem(NoirmEntities.MASTER, 0x3E7A2E, 0xE07A30, new Item.Properties()));

    private NoirmItems() {}

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }

    @SubscribeEvent
    public static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(SPARRING_NINJA_SPAWN_EGG);
            // One egg per canon clan: exactly that clan, never a surprise jinchūriki.
            for (String clan : java.util.List.of("uchiha", "senju", "hyuga", "uzumaki")) {
                net.minecraft.world.item.ItemStack egg = new net.minecraft.world.item.ItemStack(SPARRING_NINJA_SPAWN_EGG.get());
                net.minecraft.nbt.CompoundTag entity = new net.minecraft.nbt.CompoundTag();
                entity.putString("Clan", clan);
                entity.putInt("Tails", 0);
                egg.getOrCreateTag().put("EntityTag", entity);
                egg.setHoverName(net.minecraft.network.chat.Component.translatable("item.noirm.clan_ninja_spawn_egg",
                        net.minecraft.network.chat.Component.translatable("clan.noirm." + clan)).withStyle(s -> s.withItalic(false)));
                event.accept(egg);
            }
            event.accept(TAILED_BEAST_SPAWN_EGG);
            BEAST_SPAWN_EGGS.forEach(egg -> event.accept(egg.get().getDefaultInstance()));
            event.accept(VILLAGE_MERCHANT_SPAWN_EGG);
            event.accept(MASTER_SPAWN_EGG);
            event.accept(MYOBOKU_TOAD_SPAWN_EGG);
        } else if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
            event.accept(MYOBOKU_STALK);
            event.accept(MYOBOKU_LEAF);
            event.accept(TATAMI);
            event.accept(WHEEL_PLAQUE);
        } else if (event.getTabKey() == CreativeModeTabs.FOOD_AND_DRINKS) {
            event.accept(RAMEN);
        } else if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(TRAINING_DUMMY);
            event.accept(TRAINING_WEIGHTS);
            event.accept(SHOGI_BOARD);
            event.accept(ARM_BARREL);
            com.noirm.workout.Books.ITEMS.values().forEach(event::accept);
            LIFTS.forEach(event::accept);
            DUMMIES.values().forEach(event::accept);
            event.accept(RUN_FLAG);
            event.accept(LEAPING_HEMP);
            event.accept(SEALING_SCROLL);
            event.accept(com.noirm.dojutsu.MangekyoTransplant.EyeInfo.sharingan(3, "").toStack());
        }
    }
}
