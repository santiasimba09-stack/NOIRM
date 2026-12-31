package com.noirm.living.history;

import com.noirm.Noirm;
import com.noirm.clan.Clan;
import com.noirm.clan.Nature;
import com.noirm.clan.WorldClans;
import com.noirm.entity.SparringNinja;
import com.noirm.gear.ClanOutfits;
import com.noirm.living.LivingData;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.registry.NoirmEntities;
import com.noirm.vfx.Vfx;
import com.noirm.weapon.MistBladeItem;
import com.noirm.weapon.MistBlades;
import com.noirm.weapon.NinjaArsenal;
import com.noirm.weapon.NinjaBlades;
import com.noirm.world.village.VillagePalette;
import com.noirm.world.wild.WildSpawner;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Fights over the famous weapons: the Mist's test (speak to the Mist's Kage: beat the swordsman they send and a blade of the seven that has
 * nobody is yours), and the rivals who come for the one you carry.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class BladeDuels {
    static final String TAG = "NoirmBladeDuel", FOR = "NoirmBladeFor", TRIED = "NoirmBladeTried", CAME = "NoirmBladeCame";
    static final String TEST = "test", RIVAL = "rival";
    /** They go home when the one they came for is this far away, or after this many ticks. */
    static final double GONE = 80;
    static final int LASTS = 20 * 60 * 6;

    private BladeDuels() {}

    // ------------------------------------------------------------------ the Mist's test

    /** A blade of the seven whose swordsman fell and that nobody holds: the Mist may give it away. Null when all have somebody. */
    static WorldHistory.Swordsman free(WorldHistory h) {
        return h.swordsmen.stream().filter(s -> s.fallen && s.holder.isEmpty() && h.caches.stream().noneMatch(c -> c.what.equals(s.blade) && c.built))
                .findFirst().orElse(null);
    }

    @SubscribeEvent
    public static void askTheMist(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || event.getEntity().isShiftKeyDown() || !(event.getEntity() instanceof ServerPlayer player)
                || !(event.getTarget() instanceof SparringNinja kage) || !"KAGE".equals(kage.villageRole()) || kage.getTarget() != null
                || WildSpawner.paletteNear(player.serverLevel(), kage.blockPosition()) != VillagePalette.MIST) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        player.sendSystemMessage(ask(player, kage));
    }

    static Component ask(ServerPlayer player, SparringNinja kage) {
        WorldHistory h = WorldHistory.get(player.server);
        WorldHistory.Swordsman s = free(h);
        MistBladeItem blade = s == null ? null : MistBlades.byId(s.blade);
        if (blade == null) {
            return line(kage, "living.mist.none");
        }
        Component name = new ItemStack(blade).getHoverName();
        CompoundTag kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        long day = player.level().getDayTime() / 24000;
        if (kept.contains(TRIED) && kept.getLong(TRIED) >= day) {
            return line(kage, "living.mist.tomorrow", name);
        }
        SparringNinja one = send(player, TEST, Math.max(LivingData.num("legends.test_strength", 90f), WildSpawner.danger(player.serverLevel(), player.blockPosition(),
                WildSpawner.playedTicks(player)) * 1.15f), VillagePalette.MIST);
        if (one == null) {
            return line(kage, "living.mist.no_room", name);
        }
        kept.putLong(TRIED, day);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        return line(kage, "living.mist.test", name);
    }

    private static Component line(SparringNinja kage, String key, Object... args) {
        return Component.empty().append(kage.getDisplayName()).append(": ").append(Component.translatable(key, args)).withStyle(ChatFormatting.AQUA);
    }

    // ------------------------------------------------------------------ rivals

    /** Each day somebody may have heard what you carry. */
    static void newDay(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            MistBladeItem blade = FamousBlades.carried(player);
            if (blade != null && !player.isSpectator() && !player.isCreative() && player.getRandom().nextFloat() < LivingData.num("legends.rival_chance", 0.22f)) {
                player.getPersistentData().putLong(CAME, level.getGameTime() + 600 + player.getRandom().nextInt(9000));
            }
        }
    }

    /** Called every two seconds: the rival who was on the way is here. */
    static void arrives(ServerPlayer player) {
        long at = player.getPersistentData().getLong(CAME);
        if (at == 0 || player.level().getGameTime() < at) {
            return;
        }
        player.getPersistentData().remove(CAME);
        MistBladeItem blade = FamousBlades.carried(player);
        if (blade == null || player.isCreative()) {
            return;
        }
        rival(player, blade);
    }

    public static SparringNinja rival(ServerPlayer player, MistBladeItem blade) {
        ServerLevel level = player.serverLevel();
        SparringNinja one = send(player, RIVAL, WildSpawner.danger(level, player.blockPosition(), WildSpawner.playedTicks(player)) * 1.1f, null);
        if (one != null) {
            player.sendSystemMessage(Component.translatable("living.blade.rival_comes." + player.getRandom().nextInt(3), one.getDisplayName(),
                    new ItemStack(blade).getHoverName()).withStyle(ChatFormatting.RED));
        }
        return one;
    }

    // ------------------------------------------------------------------ the fight

    static SparringNinja send(ServerPlayer player, String why, float strength, VillagePalette palette) {
        ServerLevel level = player.serverLevel();
        BlockPos spot = null;
        for (int i = 0; i < 16 && spot == null; i++) {
            double a = player.getRandom().nextDouble() * Math.PI * 2, far = why.equals(TEST) ? 6 : 12;
            BlockPos at = BlockPos.containing(player.getX() + Math.cos(a) * far, player.getY(), player.getZ() + Math.sin(a) * far);
            for (int dy = 3; dy >= -3 && spot == null; dy--) {
                spot = WildSpawner.standable(level, at.above(dy)) ? at.above(dy) : null;
            }
        }
        SparringNinja n = spot == null ? null : NoirmEntities.SPARRING_NINJA.get().create(level);
        if (n == null) {
            return null;
        }
        n.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, player.getYRot() + 180, 0);
        n.setCombatStats(strength, strength);
        n.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.EVENT, null, null);
        Clan clan = WorldClans.get(level.getServer()).rollForNewcomer(level.getRandom());
        n.joinClan(clan);
        if (palette != null) {
            ClanOutfits.dressResident(n, "PATROL", palette, level.getRandom());
            n.learnNature(Nature.WATER, Clan.PRIMARY_AFFINITY);
            n.setCustomName(Component.translatable("living.mist.swordsman"));
        }
        n.setItemSlot(EquipmentSlot.MAINHAND, NinjaArsenal.made(new ItemStack(palette != null || n.getRandom().nextBoolean() ? NinjaBlades.NODACHI.get() : NinjaBlades.KATANA.get()),
                n.getRandom()));
        n.setPersistenceRequired();
        mark(n, player, why.equals(TEST));
        if (!level.addFreshEntity(n)) {
            return null;
        }
        Vfx.burst(level, Vfx.smoke(0xD8D8D8, 1.2f, 30), n.position().add(0, 1, 0), 18, 0.7, 0.05);
        level.playSound(null, spot, SoundEvents.FIREWORK_ROCKET_BLAST_FAR, SoundSource.HOSTILE, 0.8f, 0.7f);
        n.setTarget(player);
        return n;
    }

    /** This one fights {@code player} for a blade: the Mist's test, or as a rival. */
    public static void mark(SparringNinja n, Player player, boolean test) {
        n.getPersistentData().putString(TAG, test ? TEST : RIVAL);
        n.getPersistentData().putUUID(FOR, player.getUUID());
    }

    /** They gave up or died at {@code victor}'s hand. */
    public static void beaten(SparringNinja n, Player victor) {
        String why = n.getPersistentData().getString(TAG);
        if (why.isEmpty() || !(victor instanceof ServerPlayer player) || !n.getPersistentData().hasUUID(FOR)
                || !n.getPersistentData().getUUID(FOR).equals(victor.getUUID())) {
            return;
        }
        n.getPersistentData().remove(TAG);
        if (why.equals(RIVAL)) {
            player.sendSystemMessage(Component.translatable("living.blade.rival_beaten").withStyle(ChatFormatting.GRAY));
            return;
        }
        WorldHistory h = WorldHistory.get(player.server);
        WorldHistory.Swordsman s = free(h);
        MistBladeItem blade = s == null ? null : MistBlades.byId(s.blade);
        if (blade == null) {
            return;
        }
        h.caches.removeIf(c -> c.what.equals(s.blade) && !c.built); // the Mist had it fetched home
        s.holder = com.noirm.creator.NinjaNames.of(player);
        s.known = true;
        h.setDirty();
        Component name = new ItemStack(blade).getHoverName();
        MistBlades.give(player, blade);
        WorldNews.post(player.server, NewsTier.REGIONAL, "living.news.mist_gives", player.getDisplayName(), name);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void duelistFalls(LivingDeathEvent event) {
        if (event.getEntity() instanceof SparringNinja n && !n.level().isClientSide() && event.getSource().getEntity() instanceof Player victor) {
            beaten(n, victor);
        } else if (event.getEntity() instanceof ServerPlayer player && event.getSource().getEntity() instanceof SparringNinja n
                && RIVAL.equals(n.getPersistentData().getString(TAG))) {
            takes(player, n);
        }
    }

    /** A rival who wins takes what they came for, and is on the road with it from now on: win it back. */
    public static void takes(ServerPlayer player, SparringNinja n) {
        MistBladeItem blade = FamousBlades.carried(player);
        if (blade == null || !LivingData.flag("legends.rivals_take", true) || player.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY)) {
            return; // (a world that keeps what you carry keeps this too)
        }
        EquipmentSlot to = EquipmentSlot.MAINHAND; // (both swords of a pair, also the one in the other hand)
        for (int i = 0; i < player.getInventory().getContainerSize() && to != null; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(blade)) {
                n.setItemSlot(to, stack.copy());
                n.setGuaranteedDrop(to);
                stack.setCount(0);
                to = to == EquipmentSlot.MAINHAND ? EquipmentSlot.OFFHAND : null;
            }
        }
        for (WorldHistory.Swordsman s : FamousBlades.all(WorldHistory.get(player.server))) {
            if (MistBlades.byId(s.blade) == blade) {
                s.holder = n.getDisplayName().getString();
                WorldHistory.get(player.server).setDirty();
            }
        }
        n.getPersistentData().remove(TAG); // stays about where it happened, with the blade in hand
        player.sendSystemMessage(Component.translatable("living.blade.rival_took", n.getDisplayName(), new ItemStack(blade).getHoverName(),
                n.getBlockX(), n.getBlockZ()).withStyle(ChatFormatting.RED));
    }

    /** They leave when their fight is over, and don't come back with an old chunk. */
    @SubscribeEvent
    public static void duelistTick(net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof SparringNinja n) || n.level().isClientSide() || n.tickCount % 40 != 7 || !n.getPersistentData().contains(TAG)) {
            return;
        }
        UUID id = n.getPersistentData().hasUUID(FOR) ? n.getPersistentData().getUUID(FOR) : null;
        Player player = id == null ? null : n.level().getPlayerByUUID(id);
        if (player == null || !player.isAlive() || n.distanceTo(player) > GONE || n.tickCount > LASTS) {
            if (n.level() instanceof ServerLevel level) {
                Vfx.burst(level, Vfx.smoke(0xD8D8D8, 1.2f, 30), n.position().add(0, 1, 0), 14, 0.6, 0.05);
            }
            n.discard();
        } else if (n.getTarget() == null && !n.isYielded()) {
            n.setTarget(player);
        }
    }

    @SubscribeEvent
    public static void duelistFromLastTime(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && !event.getLevel().isClientSide() && event.getEntity().getPersistentData().contains(TAG)) {
            event.setCanceled(true);
        }
    }
}
