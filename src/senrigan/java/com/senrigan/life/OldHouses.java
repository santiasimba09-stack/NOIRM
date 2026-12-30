package com.senrigan.life;

import com.senrigan.Senrigan;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootTableReference;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Set;

/** The chests of the game's own old buildings hold something of ours too. */
@Mod.EventBusSubscriber(modid = Senrigan.ID)
public final class OldHouses {
    private static final Set<String> CHESTS = Set.of("desert_pyramid", "jungle_temple", "igloo_chest", "abandoned_mineshaft", "pillager_outpost", "woodland_mansion",
            "shipwreck_supply", "shipwreck_treasure", "buried_treasure", "underwater_ruin_big", "underwater_ruin_small", "stronghold_corridor", "stronghold_crossing", "stronghold_library", "ruined_portal");

    private OldHouses() {}

    @SubscribeEvent
    public static void loot(LootTableLoadEvent event) {
        var id = event.getName();
        if (id.getNamespace().equals("minecraft") && id.getPath().startsWith("chests/") && CHESTS.contains(id.getPath().substring(7))) {
            event.getTable().addPool(LootPool.lootPool().name("senrigan_old_house").setRolls(ConstantValue.exactly(1))
                    .add(LootTableReference.lootTableReference(Senrigan.id("chests/old_house"))).build());
        }
    }
}
