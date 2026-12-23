package com.noirm.clanlife;

import com.noirm.Noirm;
import com.noirm.bounty.NinjaClass;
import com.noirm.clan.Nature;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.TailedBeast;
import com.noirm.heart.Heart;
import com.noirm.player.ShinobiCapability;
import com.noirm.vfx.Vfx;
import com.noirm.world.hunt.HunterSquads;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Eyes are worth more than money. Once a player with a dōjutsu is known, the Cloud or the Mist send for them about every
 * two weeks, and sooner after a fight people talk about. A marked Hyūga is worth less to them (the mark shuts the eyes when
 * their owner dies), so they come half as often. The Hyūga use the same road for one of their own who ran.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class EyeHunters {
    /** Days between two visits, give or take, and days sooner for every great enemy beaten. */
    public static final int EVERY = 15, GIVE_OR_TAKE = 3, SOONER = 3;
    /** How strong somebody has to be to be talked about (class C), and how strong a beaten enemy to be news (class A). */
    public static final float KNOWN = 28f, GREAT = 45f;
    public static final int SQUAD = 3;
    private static final String NEXT = "EyeHunt", WHO = "EyeHuntWho", TAG = "NoirmEyeHunter", LEADS = "NoirmEyeHunterLeads";
    private static final int GONE_AFTER = 1200;

    private EyeHunters() {}

    static boolean wanted(ServerPlayer player) {
        return ShinobiCapability.get(player).map(d -> d.eyes().hasByakugan() || d.eyes().sharinganStage() > 0).orElse(false)
                && (NinjaClass.power(player) >= KNOWN || com.noirm.world.hunt.Heat.of(player) >= 20f);
    }

    /** They come in {@code days} days at the latest. {@code who}: "cloud", "mist" or "hyuga" (null: either of the first two). */
    static void soon(ServerPlayer player, String who, int days) {
        CompoundTag deeds = ClanDeeds.of(player);
        long at = ClanDeeds.day(player) + days;
        if (!deeds.contains(NEXT) || deeds.getLong(NEXT) > at || who != null) {
            deeds.putLong(NEXT, at);
        }
        if (who != null) {
            deeds.putString(WHO, who);
        }
    }

    @SubscribeEvent
    public static void huntersTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 200 != 77 || player.tickCount < 1200 || player.isCreative() || player.isSpectator()
                || player.level() != player.server.overworld() || com.noirm.gametest.TestWorld.isTestServer(player.server)) {
            return;
        }
        CompoundTag deeds = ClanDeeds.of(player);
        long day = ClanDeeds.day(player);
        boolean own = deeds.getString(WHO).equals("hyuga");
        if (!own && (!NoirmConfig.HUNTS_ENABLED.get() || !wanted(player))) {
            return;
        }
        if (!deeds.contains(NEXT)) {
            next(player);
        } else if (day >= deeds.getLong(NEXT) && HouseOrders.calm(player) && player.level().canSeeSky(player.blockPosition().above()) && HunterSquads.hunt(player) == null) {
            come(player, own ? "hyuga" : player.getRandom().nextBoolean() ? "cloud" : "mist");
        }
    }

    private static void next(ServerPlayer player) {
        int days = EVERY - GIVE_OR_TAKE + player.getRandom().nextInt(2 * GIVE_OR_TAKE + 1);
        ClanDeeds.of(player).putLong(NEXT, ClanDeeds.day(player) + (CagedSeal.sealed(player) ? days * 2L : days));
        ClanDeeds.of(player).remove(WHO);
    }

    /** They step out from between the trees. Returns how many. */
    public static int come(ServerPlayer player, String who) {
        ServerLevel level = player.serverLevel();
        next(player);
        float strength = Mth.clamp(NinjaClass.power(player), 26f, 185f);
        SparringNinja leader = null;
        int out = 0;
        for (int i = 0; i < SQUAD; i++) {
            BlockPos spot = HunterSquads.ring(level, player.blockPosition(), i, SQUAD, player.getRandom());
            SparringNinja n = ClanPeople.make(level, who.equals("hyuga") ? ClanGrounds.HYUGA : i > 0 ? null : who.equals("cloud") ? "yotsuki" : "hozuki", spot, i == 0 ? strength : strength * 0.6f);
            if (n == null) {
                continue;
            }
            if (!who.equals("hyuga")) {
                n.learnNature(who.equals("cloud") ? Nature.LIGHTNING : Nature.WATER, 1f);
                n.setJutsuSeed(player.getRandom().nextLong());
            }
            n.setCustomName(Component.translatable("clan.noirm.name.hunter." + who + (i == 0 ? ".leader" : "")));
            n.setPersistenceRequired();
            CompoundTag tag = new CompoundTag();
            tag.putUUID("Who", player.getUUID());
            tag.putLong("Until", level.getGameTime() + 20L * 60 * 6);
            n.getPersistentData().put(TAG, tag);
            n.getPersistentData().putBoolean(LEADS, i == 0);
            if (level.addFreshEntity(n)) {
                n.setTarget(player);
                Vfx.burst(level, Vfx.smoke(who.equals("mist") ? 0xC8D8E0 : 0x8890A0, 1.2f, 26), n.position().add(0, 0.9, 0), 12, 0.6, 0.03);
                leader = i == 0 ? n : leader;
                out++;
            }
        }
        if (who.equals("mist")) { // they never come without it
            Vfx.burst(level, Vfx.smoke(0xD4E0E6, 2.6f, 120), player.position().add(0, 1, 0), 60, 7, 0.01);
            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false));
        }
        player.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 0.5f, who.equals("cloud") ? 1.3f : 0.8f);
        if (leader != null) {
            ClanPeople.say(player, leader, "clan.noirm.hunter." + who + "." + (CagedSeal.sealed(player) && !who.equals("hyuga") ? "marked" : String.valueOf(player.getRandom().nextInt(2))));
        }
        return out;
    }

    public static boolean isHunter(LivingEntity one) {
        return one.getPersistentData().contains(TAG);
    }

    /** They don't look for you for ever. */
    @SubscribeEvent
    public static void hunterLeaves(LivingEvent.LivingTickEvent event) {
        if (event.getEntity().tickCount % 40 != 9 || event.getEntity().level().isClientSide() || !(event.getEntity() instanceof SparringNinja n) || !isHunter(n) || n.isYielded()) {
            return;
        }
        CompoundTag tag = n.getPersistentData().getCompound(TAG);
        ServerPlayer player = n.getServer() == null ? null : n.getServer().getPlayerList().getPlayer(tag.getUUID("Who"));
        boolean lost = player == null || !player.isAlive() || player.level() != n.level() || player.distanceTo(n) > 90;
        tag.putInt("Lost", lost ? tag.getInt("Lost") + 40 : 0);
        if (tag.getInt("Lost") > (player != null && !player.isAlive() ? 80 : GONE_AFTER) || n.level().getGameTime() > tag.getLong("Until")) {
            Vfx.burst((ServerLevel) n.level(), Vfx.smoke(0x9098A8, 1.1f, 20), n.position().add(0, 0.9, 0), 10, 0.5, 0.03);
            n.discard();
        } else if (!lost && n.getTarget() == null) {
            n.setTarget(player);
        }
    }

    @SubscribeEvent
    public static void greatFight(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide()) {
            return;
        }
        if (dead instanceof ServerPlayer player && event.getSource().getEntity() instanceof SparringNinja n && isHunter(n)) {
            Heart.hate(player, 6f, "eye_thieves");
            player.sendSystemMessage(Component.translatable("clan.noirm.hunter.too_late").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            return;
        }
        if (event.getSource().getEntity() instanceof ServerPlayer player && wanted(player) && !isHunter(dead) && (dead instanceof TailedBeast || dead instanceof SparringNinja n && NinjaClass.power(n) >= GREAT)) {
            CompoundTag deeds = ClanDeeds.of(player);
            if (deeds.contains(NEXT)) { // word gets round
                deeds.putLong(NEXT, Math.max(ClanDeeds.day(player) + 1, deeds.getLong(NEXT) - (dead instanceof TailedBeast ? 2 * SOONER : SOONER)));
            }
        }
    }

    static List<SparringNinja> after(ServerPlayer player) {
        UUID id = player.getUUID();
        return player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(64), n -> isHunter(n) && n.getPersistentData().getCompound(TAG).getUUID("Who").equals(id));
    }
}
