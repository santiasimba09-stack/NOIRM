package com.noirm.traits;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The Hōzuki body-water meter (v0.35.1, owner decision): hydrification works anywhere, but each
 * liquefied dodge spends body water (and a little chakra). The meter refills from a water bottle
 * (drink it), swimming or standing in water, rain, and slowly over time.
 *
 * <p><b>Chance</b> (players with the {@code water_dodge} perk, born or implanted): the perk's value
 * (0.75) times how full the meter is, counted against half a meter (so the full chance holds down to
 * 50%, then fades); being wet adds {@code clans.bodyWaterWetBonus} to that factor. Below one dodge's
 * worth of water: no hydrification. NPC Hōzuki have no meter (they use {@code clans.hydrifyDryShare}
 * and {@code clans.hydrifyChakraCost}, see {@link PerkEvents#hydrifyChance}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class BodyWater {
    /** A full meter. */
    public static final float MAX = 100f;
    /** The full chance holds down to this share of the meter, then fades with it. */
    public static final float HEALTHY_SHARE = 0.5f;

    private BodyWater() {}

    /** Whether {@code player} has hydrification at all (Hōzuki blood, born or implanted). */
    public static boolean has(Player player) {
        return Perks.totals(player).getOrDefault(Perk.WATER_DODGE, 0f) > 0f;
    }

    public static float water(Player player) {
        return ShinobiCapability.get(player).map(d -> d.bodyWater().water()).orElse(0f);
    }

    public static float perDodge() {
        return NoirmConfig.f(NoirmConfig.BODY_WATER_PER_DODGE);
    }

    /** {@code player}'s hydrification chance from a perk worth {@code perk}: see the class comment. */
    public static float chance(Player player, float perk) {
        if (perk <= 0f) {
            return 0f;
        }
        float water = water(player);
        if (water < perDodge() || water <= 0f) {
            return 0f; // dried out
        }
        float factor = water / (MAX * HEALTHY_SHARE);
        if (PerkEvents.wet(player)) {
            factor += NoirmConfig.f(NoirmConfig.BODY_WATER_WET_BONUS);
        }
        return perk * Math.min(1f, factor);
    }

    /** Pays for one liquefied dodge: body water and a little chakra. False (nothing spent) if either is short. */
    public static boolean pay(Player player) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || data.bodyWater().water() < perDodge()) {
            return false;
        }
        float chakra = NoirmConfig.f(NoirmConfig.BODY_WATER_CHAKRA_COST) * NoirmConfig.f(NoirmConfig.CHAKRA_COST);
        if (!com.noirm.combat.ChakraReinforcement.pay(player, chakra)) {
            return false;
        }
        add(player, data, -perDodge());
        return true;
    }

    static void add(Player player, ShinobiData data, float amount) {
        float before = data.bodyWater().water();
        data.bodyWater().setWater(before + amount);
        if (Math.round(before) != Math.round(data.bodyWater().water())) {
            data.markPowersDirty(); // the HUD bar (SyncPowers)
        }
    }

    /** Once a second: water, rain or time refill the meter. Public for tests. */
    public static void refill(Player player) {
        if (player.level().isClientSide() || !has(player)) {
            return;
        }
        ShinobiCapability.get(player).ifPresent(data -> {
            if (data.bodyWater().water() >= MAX) {
                return;
            }
            float per;
            if (player.isInWaterOrBubble()) {
                per = NoirmConfig.f(NoirmConfig.BODY_WATER_SWIM);
            } else if (player.isInWaterRainOrBubble()) {
                per = NoirmConfig.f(NoirmConfig.BODY_WATER_RAIN);
            } else {
                per = NoirmConfig.f(NoirmConfig.BODY_WATER_PASSIVE);
            }
            add(player, data, per);
        });
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.player.level().isClientSide() && event.player.tickCount % 20 == 0) {
            refill(event.player);
        }
    }

    /** Drinking a water bottle refills the meter. Public for tests. */
    public static void drank(Player player) {
        if (has(player)) {
            ShinobiCapability.get(player).ifPresent(data -> add(player, data, NoirmConfig.f(NoirmConfig.BODY_WATER_BOTTLE)));
        }
    }

    @SubscribeEvent
    public static void drink(LivingEntityUseItemEvent.Finish event) {
        LivingEntity entity = event.getEntity();
        if (entity instanceof Player player && !player.level().isClientSide() && event.getItem().getItem() instanceof PotionItem
                && PotionUtils.getPotion(event.getItem()) == Potions.WATER) {
            drank(player);
        }
    }

    /** For the sync packet: the meter's fill (0..1), or -1 if {@code player} has no hydrification. */
    public static float syncValue(Player player, ShinobiData data) {
        return has(player) ? data.bodyWater().water() / MAX : -1f;
    }
}
