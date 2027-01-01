package com.senrigan;

import com.mojang.logging.LogUtils;
import com.noirm.world.lands.LandMap;
import com.senrigan.wild.WildRegistry;
import com.senrigan.world.AtlasMap;
import com.senrigan.world.SenriganBiomes;
import com.senrigan.world.SenriganGenerator;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import org.slf4j.Logger;

/** Senrigan, "the eye that sees a thousand miles": the new land for NOIRM. */
@Mod(Senrigan.ID)
public final class Senrigan {
    public static final String ID = "senrigan";
    public static final Logger LOG = LogUtils.getLogger();

    public static net.minecraftforge.registries.RegistryObject<net.minecraft.world.item.Item> OLD_SCROLL;

    public Senrigan() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        LandMap.MAKERS.put(AtlasMap.KIND, seed -> AtlasMap.of(seed, 1));
        LandMap.MAKERS.put(AtlasMap.KIND_2, seed -> AtlasMap.of(seed, 2));
        var generators = DeferredRegister.create(Registries.CHUNK_GENERATOR, ID);
        generators.register("land", () -> SenriganGenerator.CODEC);
        generators.register(bus);
        var biomes = DeferredRegister.create(Registries.BIOME_SOURCE, ID);
        biomes.register("land", () -> SenriganBiomes.CODEC);
        biomes.register(bus);
        SenriganSounds.SOUNDS.register(bus);
        WildRegistry.register(bus);
        var items = DeferredRegister.create(net.minecraftforge.registries.ForgeRegistries.ITEMS, ID);
        OLD_SCROLL = items.register("old_scroll", com.senrigan.life.OldScroll::new);
        items.register(bus);
        bus.addListener((net.minecraftforge.event.BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES) {
                e.accept(OLD_SCROLL);
            }
        });
        com.senrigan.net.SenriganNet.register();
        com.senrigan.world.Beginning.register();
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, SenriganConfig.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, SenriganClientConfig.SPEC);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(ID, path);
    }
}
