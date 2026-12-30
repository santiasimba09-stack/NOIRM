package com.noirm.registry;

import com.noirm.Noirm;
import com.noirm.jutsu.EarthWallBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Every block NOIRM adds. */
public final class NoirmBlocks {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, Noirm.MOD_ID);

    /** Raised by Doton: Earth Wall; crumbles by itself. Uses the vanilla packed-mud texture. */
    public static final RegistryObject<Block> EARTH_WALL = BLOCKS.register("earth_wall",
            () -> new EarthWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(2f, 6f)
                    .sound(SoundType.PACKED_MUD).noLootTable()));

    /** Earth torn up by a blow: the slabs on a crater's rim and the cracks round it (world/ground/Craters). Vanilla's coarse dirt. */
    public static final RegistryObject<Block> TORN_EARTH = BLOCKS.register("torn_earth",
            () -> new net.minecraft.world.level.block.SlabBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(0.5f)
                    .sound(SoundType.GRAVEL).noLootTable()));

    /** Grown by Wood Release (Deep Forest trunks, the Wood Dome); regrows away or splinters by itself. */
    public static final RegistryObject<Block> MOKUTON_WOOD = BLOCKS.register("mokuton_wood",
            () -> new com.noirm.jutsu.WoodReleaseBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(3f, 8f)
                    .sound(SoundType.WOOD).noLootTable()));

    /** Mount Myōboku's giant leaf plants: the tall green stalk and the broad leaf (world wave 1; our own textures, tools/landgen). */
    public static final RegistryObject<Block> MYOBOKU_STALK = BLOCKS.register("myoboku_stalk",
            () -> new net.minecraft.world.level.block.RotatedPillarBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).strength(1.5f)
                    .sound(SoundType.BAMBOO_WOOD)));
    public static final RegistryObject<Block> MYOBOKU_LEAF = BLOCKS.register("myoboku_leaf",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(0.6f).sound(SoundType.AZALEA_LEAVES)));

    /** Amaterasu on the ground ({@code dojutsu/BlackFlameBlock}): burns through water, creeps, and only an eye or a seal ends it. */
    public static final RegistryObject<Block> BLACK_FLAMES = BLOCKS.register("black_flames",
            () -> new com.noirm.dojutsu.BlackFlameBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).noCollission().strength(-1f, 3600000f)
                    .lightLevel(s -> 5).sound(SoundType.WOOL).noLootTable().pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)));

    /** A straw mat (its cloth edges run along its axis), and the one in the Naka shrine that hides a way down (clanlife/NakaHall). */
    public static final RegistryObject<Block> TATAMI = BLOCKS.register("tatami",
            () -> new net.minecraft.world.level.block.RotatedPillarBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(0.8f).sound(SoundType.BAMBOO_WOOD)));
    public static final RegistryObject<Block> SEALED_TATAMI = BLOCKS.register("sealed_tatami",
            () -> new com.noirm.clanlife.SealedTatamiBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(-1f, 3600000f).sound(SoundType.BAMBOO_WOOD)));
    /** The stone in the hall under the Naka shrine, that only a Sharingan reads (clanlife/NakaTabletBlock, client/clan/TabletRenderer). */
    public static final RegistryObject<Block> NAKA_TABLET = BLOCKS.register("naka_tablet",
            () -> new com.noirm.clanlife.NakaTabletBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(-1f, 3600000f).noOcclusion()
                    .sound(SoundType.DEEPSLATE).noLootTable().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));

    /** The ringed eye over the door of a shrine (rinnegan/RinneShrine, tools/landgen/gen_wheel_plaque.py). */
    public static final RegistryObject<Block> WHEEL_PLAQUE = BLOCKS.register("wheel_plaque",
            () -> new com.noirm.rinnegan.WheelPlaqueBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(1.6f).sound(SoundType.CHERRY_WOOD).lightLevel(s -> 5)));

    private NoirmBlocks() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
    }
}
