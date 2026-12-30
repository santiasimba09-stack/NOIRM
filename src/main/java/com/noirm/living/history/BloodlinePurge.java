package com.noirm.living.history;

import com.noirm.Noirm;
import com.noirm.economy.Ryo;
import com.noirm.living.LivingData;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.world.Land;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * The Bloodline Purge (docs/WAVE_UNIQUE.md; canon: the Bloody Mist): hidden refugee camps of frightened people with a
 * kekkei genkai. Talk to a refugee to lead them to safety (ryo and thanks); enough rescues, or the Purge Captain's fall
 * ({@link HistoryRoles}), end it. The purge's heat is in {@link LastOfClan#heat}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class BloodlinePurge {
    public static final String TAG = "NoirmRefugee";

    private BloodlinePurge() {}

    /** Puts camp {@code camp}'s refugees into the world (huddled around a campfire). Returns them. */
    public static List<Villager> spawnCamp(ServerLevel level, WorldHistory.Camp camp) {
        List<Villager> out = new ArrayList<>();
        if (!Land.ready(level, camp.pos) || camp.left <= 0) {
            return out;
        }
        return spawnCamp(level, camp, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, camp.pos));
    }

    /** As {@link #spawnCamp(ServerLevel, WorldHistory.Camp)}, around {@code ground}. */
    public static List<Villager> spawnCamp(ServerLevel level, WorldHistory.Camp camp, BlockPos ground) {
        List<Villager> out = new ArrayList<>();
        if (level.getBlockState(ground).isAir() && level.getBlockState(ground.below()).isSolid()) {
            level.setBlock(ground, net.minecraft.world.level.block.Blocks.CAMPFIRE.defaultBlockState(), 2);
        }
        for (int i = 0; i < camp.left; i++) {
            Villager v = EntityType.VILLAGER.create(level);
            if (v == null) {
                continue;
            }
            double a = i * Math.PI * 2 / Math.max(1, camp.left);
            v.moveTo(ground.getX() + 0.5 + Math.cos(a) * 2, ground.getY(), ground.getZ() + 0.5 + Math.sin(a) * 2, level.getRandom().nextFloat() * 360, 0);
            v.finalizeSpawn(level, level.getCurrentDifficultyAt(ground), MobSpawnType.EVENT, null, null);
            v.setCustomName(Component.translatable("living.purge.refugee"));
            v.getPersistentData().putLong(TAG, camp.pos.asLong());
            v.setPersistenceRequired();
            if (level.addFreshEntity(v)) {
                out.add(v);
            }
        }
        return out;
    }

    /** Talking to a refugee leads them to safety. */
    @SubscribeEvent
    public static void talkToRefugee(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Villager v) || !v.getPersistentData().contains(TAG)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        rescue(player, v);
    }

    /** {@code player} leads refugee {@code v} to safety. */
    public static void rescue(ServerPlayer player, Villager v) {
        WorldHistory h = WorldHistory.get(player.server);
        long campKey = v.getPersistentData().getLong(TAG);
        for (WorldHistory.Camp camp : h.camps) {
            if (camp.pos.asLong() == campKey && camp.left > 0) {
                camp.left--;
            }
        }
        h.rescued++;
        h.setDirty();
        ServerLevel level = player.serverLevel();
        level.sendParticles(ParticleTypes.POOF, v.getX(), v.getY() + 1, v.getZ(), 14, 0.3, 0.6, 0.3, 0.02);
        v.discard();
        int ryo = com.noirm.config.NoirmConfig.ryoReward(LivingData.integer("purge.rescue_ryo", 120));
        Ryo.give(player, ryo);
        player.sendSystemMessage(Component.translatable("living.purge.rescued", h.rescued,
                LivingData.integer("purge.rescues_to_end", 8), Ryo.format(ryo)).withStyle(ChatFormatting.GREEN));
        if (h.purgeActive() && h.rescued >= LivingData.integer("purge.rescues_to_end", 8)) {
            HistoryRoles.endPurge(player.server, h, player.getDisplayName());
        } else if (h.purgeActive() && h.rescued == 1) {
            WorldNews.post(player.server, NewsTier.LOCAL, "living.news.refugees_saved", player.getDisplayName());
        }
    }
}
