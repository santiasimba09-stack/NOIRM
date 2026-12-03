package com.noirm.summon;

import com.noirm.Noirm;
import com.noirm.data.CodecJsonLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/** Every summoning contract, from {@code data/<ns>/summons/*.json} (reloaded by {@code /reload}). */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class SummonContracts {
    public static final ResourceLocation TOADS = Noirm.id("toads");
    public static final ResourceLocation SNAKES = Noirm.id("snakes");

    private static Map<ResourceLocation, SummonContract> contracts = Map.of();

    private SummonContracts() {}

    public static SummonContract get(ResourceLocation id) {
        return id == null ? null : contracts.get(id);
    }

    public static Map<ResourceLocation, SummonContract> all() {
        return contracts;
    }

    @SubscribeEvent
    public static void addReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new CodecJsonLoader<>("summons", SummonContract.CODEC, loaded -> contracts = loaded));
    }
}
