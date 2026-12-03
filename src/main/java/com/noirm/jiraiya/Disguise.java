package com.noirm.jiraiya;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Disguise (wave "Jiraiya", design H): Jiraiya's transformation charm, worn on the head, makes you look like nobody
 * in particular. Enemy ninjas (wild ones, hunters, soldiers) don't pick you as a target from further than
 * {@link #SEEN_WITHIN} blocks, unless you hit them first ({@link #BLOWN_TICKS}); and the hunters' heat on you is halved.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Disguise {
    public static final double SEEN_WITHIN = 6;
    public static final int BLOWN_TICKS = 200;
    public static final float HEAT_FACTOR = 0.5f;

    private Disguise() {}

    public static boolean disguised(LivingEntity entity) {
        return entity instanceof Player p && p.getItemBySlot(EquipmentSlot.HEAD).is(JiraiyaItems.TRANSFORMATION_CHARM.get());
    }

    public static float heatFactor(Player player) {
        return disguised(player) ? HEAT_FACTOR : 1f;
    }

    /** Whether {@code ninja} can see through {@code player}'s disguise right now. */
    public static boolean seenThrough(LivingEntity ninja, Player player) {
        if (ninja.distanceTo(player) <= SEEN_WITHIN) {
            return true;
        }
        return player.getLastHurtMob() == ninja && player.tickCount - player.getLastHurtMobTimestamp() < BLOWN_TICKS;
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getNewTarget() instanceof Player player && event.getEntity() instanceof SparringNinja ninja && disguised(player)
                && !seenThrough(ninja, player)) {
            event.setCanceled(true);
        }
    }

    static void tick(ServerPlayer player) {
        if (disguised(player) && player.tickCount % 600 == 0) {
            player.displayClientMessage(Component.translatable("message.noirm.disguise.on").withStyle(ChatFormatting.GRAY), true);
        }
    }
}
