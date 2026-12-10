package com.noirm.dna;

import com.noirm.Noirm;
import com.noirm.bounty.NinjaClass;
import com.noirm.clan.ClanData;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.VillageMerchant;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The DNA wave's events (docs/WAVE_DNA.md): harvesting with the kit, a clan ninja's dropped sample, implanting a
 * held sample or cells, the limiter seal on others, merchants refusing desecrators, the black-market dealer, and
 * every second the expression, rejection, load glitches, the cells' takeover and the wood grain.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class DnaEvents {
    /** A ninja already harvested (entity NBT). */
    public static final String TAKEN_TAG = "noirm_dna_taken";
    /** Purity spread around the rank's purity. */
    public static final float PURITY_SPREAD = 0.05f;
    /** Hunter heat for carrying the cells. */
    public static final float CELLS_HEAT = 10f;

    private DnaEvents() {}

    // ---------------------------------------------------------------- the numbers other systems read

    /** Hunter heat from foreign blood ({@code Heat.parts}, key {@code dna}). */
    public static float heat(ShinobiData data) {
        if (!NoirmConfig.DNA_ENABLED.get()) {
            return 0f;
        }
        return NoirmConfig.f(NoirmConfig.DNA_HEAT_PER_CLAN) * data.dna().implants().size() + (data.dna().hasCells() ? CELLS_HEAT : 0f)
                + Births.heat(data); // labs keep records (WAVE_GENETICS G1)
    }

    /** How pure a harvest from a ninja of {@code ninjaClass} is (before the spread). */
    public static float rankPurity(NinjaClass ninjaClass) {
        return Samples.RANK_PURITY[Mth.clamp(ninjaClass.ordinal(), 0, Samples.RANK_PURITY.length - 1)];
    }

    // ---------------------------------------------------------------- harvesting

    /**
     * Takes a sample from downed (yielded) clan ninja {@code ninja} with {@code kit}. Returns the sample (already
     * given to the player), or empty if it couldn't be done (the player is told why).
     */
    public static ItemStack harvest(Player player, SparringNinja ninja, ItemStack kit) {
        if (!NoirmConfig.DNA_ENABLED.get()) {
            return ItemStack.EMPTY;
        }
        String clan = ninja.clanId();
        if (!ninja.isYielded()) {
            player.displayClientMessage(Component.translatable("message.noirm.dna.not_downed"), true);
            return ItemStack.EMPTY;
        }
        if (clan.isEmpty() || ClanData.canon(clan).isEmpty()) {
            player.displayClientMessage(Component.translatable("message.noirm.dna.thin_blood"), true);
            return ItemStack.EMPTY;
        }
        if (ninja.getPersistentData().getBoolean(TAKEN_TAG)) {
            player.displayClientMessage(Component.translatable("message.noirm.dna.already_taken"), true);
            return ItemStack.EMPTY;
        }
        ninja.getPersistentData().putBoolean(TAKEN_TAG, true);
        float purity = Mth.clamp(rankPurity(NinjaClass.of(ninja)) + (player.getRandom().nextFloat() * 2f - 1f) * PURITY_SPREAD, 0.05f, 1f);
        ItemStack sample = Samples.create(clan, purity, player.level().getGameTime());
        if (!player.getInventory().add(sample.copy())) {
            player.drop(sample.copy(), false);
        }
        if (!player.getAbilities().instabuild) {
            kit.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(p.getUsedItemHand()));
        }
        player.displayClientMessage(Component.translatable("message.noirm.dna.harvested", Samples.clanName(clan),
                Math.round(purity * 100)).withStyle(ChatFormatting.DARK_AQUA), false);
        player.level().playSound(null, ninja.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 0.8f, 0.7f);
        Desecration.committed(player, ninja);
        return sample;
    }

    @SubscribeEvent
    public static void entityInteract(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) {
            return;
        }
        ItemStack held = event.getItemStack();
        if (held.is(DnaRegistry.SAMPLE_KIT.get()) && player.isShiftKeyDown() && event.getTarget() instanceof SparringNinja ninja) {
            harvest(player, ninja, held);
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        } else if (held.is(DnaRegistry.LIMITER_SEAL.get())) {
            limiterOn(player, event.getTarget(), held, event);
        } else if (event.getTarget() instanceof VillageMerchant merchant && Desecration.refuses(player, merchant)) {
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);
        }
    }

    private static void limiterOn(Player player, net.minecraft.world.entity.Entity target, ItemStack seal, PlayerInteractEvent.EntityInteract event) {
        Player patient;
        if (target instanceof Player other && HashiramaCells.canSeal(player)) {
            patient = other; // you seal them
        } else if (target instanceof SparringNinja ninja && player.getUUID().equals(ninja.leaderId()) && HashiramaCells.canSeal(ninja)) {
            patient = player; // your Uzumaki crew mate seals you
        } else {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        boolean done = ShinobiCapability.get(patient).map(d -> HashiramaCells.applyLimiter(patient, d)).orElse(false);
        if (!done) {
            player.displayClientMessage(Component.translatable("message.noirm.dna.no_cells"), true);
        } else if (!player.getAbilities().instabuild) {
            seal.shrink(1);
        }
    }

    @SubscribeEvent
    public static void drops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof SparringNinja ninja) || ninja.level().isClientSide() || !NoirmConfig.DNA_ENABLED.get()
                || !(event.getSource().getEntity() instanceof Player) || ninja.getPersistentData().getBoolean(TAKEN_TAG)
                || ClanData.canon(ninja.clanId()).isEmpty()) {
            return;
        }
        if (ninja.getRandom().nextFloat() < NoirmConfig.f(NoirmConfig.DNA_DROP_CHANCE)) {
            ItemStack sample = Samples.create(ninja.clanId(), rankPurity(NinjaClass.of(ninja)) * Samples.DROP_SHARE, ninja.level().getGameTime());
            event.getDrops().add(new ItemEntity(ninja.level(), ninja.getX(), ninja.getY() + 0.5, ninja.getZ(), sample));
        }
    }

    // ---------------------------------------------------------------- implanting

    /**
     * Implants a held sample or the cells with {@code ctx}. Returns what's left of the stack (empty when it was used
     * up, whatever happened); the player is told the outcome.
     */
    public static ItemStack implantHeld(Player player, ShinobiData data, ItemStack stack, Genome.Context ctx) {
        net.minecraft.util.RandomSource random = player.getRandom();
        if (stack.is(DnaRegistry.HASHIRAMA_CELLS.get())) {
            HashiramaCells.Outcome outcome = HashiramaCells.implant(player, data, ctx, random);
            if (outcome == HashiramaCells.Outcome.ALREADY || outcome == HashiramaCells.Outcome.DISABLED) {
                player.displayClientMessage(Component.translatable("message.noirm.dna.cells_already"), true);
                return stack;
            }
            stack.shrink(1);
            return stack;
        }
        long now = player.level().getGameTime();
        Genome.Result result = Genome.implant(player, data, Samples.clan(stack), Samples.purity(stack, now), ctx, random);
        switch (result) {
            case SUCCESS, REJECTED -> {
                stack.shrink(1);
                return stack;
            }
            default -> {
                player.displayClientMessage(Component.translatable("message.noirm.dna.result." + result.name().toLowerCase(java.util.Locale.ROOT),
                        Samples.clanName(Samples.clan(stack))).withStyle(ChatFormatting.GRAY), true);
                return stack;
            }
        }
    }

    // ---------------------------------------------------------------- every second

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 20 != 0) {
            return;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        Genome.tick(player, data, player.getRandom());
        HashiramaCells.tick(player, data, 1);
        Desecration.tick(player);
        if (player.tickCount % 1200 == 0) {
            BlackMarket.maybeSpawn(player, player.getRandom());
        }
    }

    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        if (event.getEntity() instanceof VillageMerchant merchant && !merchant.level().isClientSide() && merchant.tickCount % 20 == 0) {
            BlackMarket.tickDealer(merchant);
        }
    }

    @SubscribeEvent
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ShinobiCapability.get(player).ifPresent(d -> DnaPackets.broadcast(player, d));
        }
    }

    @SubscribeEvent
    public static void respawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ShinobiCapability.get(player).ifPresent(d -> DnaPackets.broadcast(player, d));
        }
    }

    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof Player target) {
            DnaPackets.sendTo(viewer, target);
        }
    }
}
