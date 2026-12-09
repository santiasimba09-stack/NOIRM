package com.noirm.dna;

import com.noirm.Noirm;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Births in play (docs/WAVE_GENETICS.md G1): the per-second tick, Kāma's palm and growth, the engineered body's last stand. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class BirthEvents {
    private BirthEvents() {}

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 20 != 0) {
            return;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || !data.identity().isAssigned()) {
            return;
        }
        Births.tick(player, data);
        if (Kama.active(data) && com.noirm.jutsu.ModeSystem.isActive(player, Kama.RELEASE)) {
            Kama.feed(player, data, Kama.GROWTH); // it grows only when used
        }
    }

    /** Late, so armour and perks have had their say: the palm swallows chakra attacks; full defence survives a killing blow. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void hurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        if (Kama.absorb(player, data, event.getSource(), player.getRandom().nextFloat())) {
            event.setCanceled(true);
            return;
        }
        if (Births.body(data, Engineered.KIND)) {
            event.setAmount(Engineered.lastStand(player, data, event.getAmount()));
        }
    }
}
