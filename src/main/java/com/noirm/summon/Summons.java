package com.noirm.summon;

import com.noirm.Noirm;
import com.noirm.jutsu.JutsuContext;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/**
 * The summon system (wave "Jiraiya", docs/WAVE_JIRAIYA.md): sign a contract in blood, summon by the chakra you put in
 * (small, medium = your partner, large, giant), reverse summoning to the contract's home, and the permanent partner's
 * life (like the hound: its level, XP, mood, name, knocked home instead of dying).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Summons {
    /** Signing a contract in blood: the health it takes. */
    public static final float SIGN_HEALTH = 4f;
    /** The seals themselves (the jutsu JSON's chakra_cost); the tier's chakra is the total. */
    public static final float SEAL_CHAKRA = 10f;
    /** Knocked out: back on the mountain for this long. */
    public static final int HURT_TICKS = 20 * 120;
    public static final float XP_HIT = 2f, XP_KILL = 10f, XP_OWNER_KILL = 3f, XP_FOOD = 4f;
    public static final float MOOD_FOOD = 10f, MOOD_PRAISE = 4f, MOOD_KNOCKED = -20f;
    public static final long PRAISE_COOLDOWN = 1200L, FEED_COOLDOWN = 200L;
    /** The partner follows you this far; further, or in another dimension, it goes home until called. */
    public static final double PARTNER_RANGE = 96;
    /** Contract scroll upgrade at graduation: summons cost this much less. */
    public static final float GRADUATE_DISCOUNT = 0.2f;
    private static final String[] NAMES = {"Gamaru", "Kerosuke", "Ibokichi", "Hanbei", "Gamazo", "Kawazu", "Pyonta", "Gekoro",
            "Iboza", "Kaeru-maru"};

    private Summons() {}

    public static SummonData data(Player player) {
        return ShinobiCapability.get(player).map(ShinobiData::summons).orElse(null);
    }

    // ================================================================ contracts

    /** Signs {@code contract} in blood (a little health). Returns whether it was new. */
    public static boolean sign(ServerPlayer player, ResourceLocation contract) {
        SummonData data = data(player);
        if (data == null || SummonContracts.get(contract) == null) {
            return false;
        }
        if (!data.sign(contract.toString())) {
            return false;
        }
        if (!player.getAbilities().instabuild) {
            player.hurt(player.damageSources().magic(), SIGN_HEALTH);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 0.7f);
        ((ServerLevel) player.level()).sendParticles(ParticleTypes.DAMAGE_INDICATOR, player.getX(), player.getY() + 1, player.getZ(),
                6, 0.3, 0.3, 0.3, 0.05);
        player.sendSystemMessage(Component.translatable("message.noirm.summon.signed",
                Component.translatable(SummonContracts.get(contract).name())).withStyle(ChatFormatting.GOLD));
        Apprentices.progress(player, "sign_contract", 1f);
        ShinobiCapability.get(player).ifPresent(ShinobiData::markDirty);
        return true;
    }

    /** The contract this player summons from: the scroll in hand, else the first they signed. */
    public static ResourceLocation contractOf(Player player) {
        for (ItemStack held : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            ResourceLocation id = ContractScrollItem.contract(held);
            if (id != null) {
                return id;
            }
        }
        SummonData data = data(player);
        return data == null || data.contracts().isEmpty() ? null : ResourceLocation.tryParse(data.contracts().iterator().next());
    }

    /** The bond tier with the contract's master (4, no limit, if the contract names no master). */
    public static int bondTier(Player player, SummonContract contract) {
        if (contract.master().isEmpty()) {
            return 4;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        ApprenticeRecord rec = data == null ? null : data.masters().apprenticeIfAny(contract.master().get().toString());
        return rec == null ? 0 : Apprentices.tier(rec.bond);
    }

    /** Graduates of the contract's master pay less. */
    public static float costFactor(Player player, SummonContract contract) {
        if (contract.master().isEmpty()) {
            return 1f;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        ApprenticeRecord rec = data == null ? null : data.masters().apprenticeIfAny(contract.master().get().toString());
        return rec != null && rec.graduated ? 1f - GRADUATE_DISCOUNT : 1f;
    }

    // ================================================================ summoning

    /**
     * The summoning jutsu ({@code "behavior": "summoning"}, charge cast): the longer you hold, the more chakra you put
     * in and the bigger what answers. A tier you can't pay for, or whose bond you lack, falls to the next smaller one.
     */
    public static void cast(JutsuContext ctx) {
        if (!(ctx.caster() instanceof ServerPlayer player)) {
            return;
        }
        int wanted = ctx.charge() < 0.34f ? 0 : ctx.charge() < 0.67f ? 1 : ctx.charge() < 0.95f ? 2 : 3;
        summon(player, contractOf(player), wanted);
    }

    /**
     * Summons from {@code contract}: the biggest tier up to {@code wanted} (0 small … 3 giant) that this player can pay
     * for and has the bond for. Returns what came, or null (the player is told why).
     */
    public static Entity summon(ServerPlayer player, ResourceLocation contractId, int wanted) {
        SummonData data = data(player);
        SummonContract contract = SummonContracts.get(contractId);
        if (data == null || contract == null || !data.has(contractId.toString())) {
            player.displayClientMessage(Component.translatable("message.noirm.summon.no_contract").withStyle(ChatFormatting.RED), true);
            return null;
        }
        ShinobiData shinobi = ShinobiCapability.get(player).orElse(null);
        int bond = bondTier(player, contract);
        float factor = costFactor(player, contract);
        for (int size = Math.min(3, wanted); size >= 0; size--) {
            SummonContract.Tier tier = contract.tier(SummonContract.SIZES.get(size)).orElse(null);
            if (tier == null || tier.bond() > bond) {
                continue;
            }
            if (tier.permanent() && data.partnerHurtUntil > player.level().getGameTime()) {
                player.displayClientMessage(Component.translatable("message.noirm.summon.partner_hurt",
                        (data.partnerHurtUntil - player.level().getGameTime()) / 20).withStyle(ChatFormatting.GRAY), true);
                continue;
            }
            float extra = Math.max(0f, tier.chakra() * factor - SEAL_CHAKRA);
            if (shinobi != null && !player.getAbilities().instabuild && shinobi.getChakra() < extra) {
                continue;
            }
            if (shinobi != null && !player.getAbilities().instabuild) {
                shinobi.setChakra(shinobi.getChakra() - extra);
            }
            if (tier.chance() < 1f && player.getRandom().nextFloat() >= tier.chance()) {
                if (shinobi != null && !player.getAbilities().instabuild) {
                    shinobi.setChakra(shinobi.getChakra() + extra * 0.5f); // half of it back: the chief didn't answer
                }
                player.displayClientMessage(Component.translatable("message.noirm.summon.refused").withStyle(ChatFormatting.GRAY), true);
                continue;
            }
            Entity e = tier.permanent() ? callPartner(player, contractId, tier) : spawnTier(player, tier, contractId);
            if (e != null) {
                Apprentices.progress(player, "summon_" + tier.size(), 1f);
                return e;
            }
        }
        player.displayClientMessage(Component.translatable("message.noirm.summon.too_little").withStyle(ChatFormatting.RED), true);
        return null;
    }

    /** The command's cheat: exactly this tier, free. */
    public static Entity spawnTierForCommand(ServerPlayer player, SummonContract.Tier tier) {
        return spawnTier(player, tier, null);
    }

    private static Entity spawnTier(ServerPlayer player, SummonContract.Tier tier, ResourceLocation contract) {
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(tier.entity());
        if (type == null || !(player.level() instanceof ServerLevel level)) {
            return null;
        }
        Entity e = type.create(level);
        if (e == null) {
            return null;
        }
        Vec3 at = besideOwner(player, 2.5 + (tier.size().equals(SummonContract.GIANT) ? 6 : 0));
        e.moveTo(at.x, at.y, at.z, player.getYRot(), 0f);
        if (e instanceof Mob mob) {
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(at)), MobSpawnType.MOB_SUMMONED, null, null);
        }
        if (e instanceof Summoned s) {
            s.setupSummon(player, tier.variant(), tier.seconds() * 20);
        }
        level.addFreshEntity(e);
        smoke(level, e);
        if (SummonContract.GIANT.equals(tier.size())) {
            player.sendSystemMessage(Component.translatable("message.noirm.summon.giant").withStyle(ChatFormatting.GOLD));
        }
        return e;
    }

    /** Where a summon lands: a few blocks ahead of its summoner, on the ground. */
    public static Vec3 besideOwner(Player player, double ahead) {
        Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 at = player.position().add(look.scale(ahead));
        BlockPos ground = player.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(at));
        if (Math.abs(ground.getY() - player.getY()) > 4) {
            return player.position().add(look.scale(1.5));
        }
        return Vec3.atBottomCenterOf(ground);
    }

    /** The summoning smoke: a cloud the size of what came, and the drum-like thud. */
    public static void smoke(ServerLevel level, Entity e) {
        float w = e.getBbWidth(), h = e.getBbHeight();
        double big = Math.max(1, Math.max(w, h * 0.7));
        com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.SCRIPT, com.noirm.vfx.ink.InkLook.WRITING).at(e.position()).along(new Vec3(1.4 + big, 0, 0)).size(0.2 + big * 0.07).power(9).life(38).send(level);
        com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.PUFF, com.noirm.vfx.ink.InkLook.STEAM).at(e.position().add(0, h * 0.42, 0)).size(big * 0.95 + 0.5).life((int) Math.min(60, 26 + big * 6)).send(level);
        com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.SKIRT, com.noirm.vfx.ink.InkLook.STEAM).at(e.position()).size(big * 1.4).wide(0.9).life(26).send(level);
        level.playSound(null, e.blockPosition(), SoundEvents.PUFFER_FISH_BLOW_UP, SoundSource.NEUTRAL, 1.2f, Math.max(0.4f, 1.2f - w * 0.08f));
        level.playSound(null, e.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.NEUTRAL, 0.6f, 0.6f);
    }

    // ================================================================ the partner

    /** The partner's entity, if it's out and loaded. */
    public static Toad partner(ServerPlayer player) {
        SummonData data = data(player);
        if (data == null || data.partnerEntity == null) {
            return null;
        }
        Entity e = player.serverLevel().getEntity(data.partnerEntity);
        return e instanceof Toad toad && toad.isAlive() ? toad : null;
    }

    /** Calls the partner to your side (a new one answers the first time, and gets a name). */
    public static Toad callPartner(ServerPlayer player, ResourceLocation contract, SummonContract.Tier tier) {
        SummonData data = data(player);
        if (data == null) {
            return null;
        }
        Toad existing = partner(player);
        Vec3 at = besideOwner(player, 2);
        if (existing != null) {
            existing.teleportTo(at.x, at.y, at.z);
            smoke(player.serverLevel(), existing);
            return existing;
        }
        if (data.partnerContract.isEmpty()) {
            data.partnerContract = contract.toString();
            data.partnerName = NAMES[player.getRandom().nextInt(NAMES.length)];
            data.partnerLevel = 1;
            data.partnerXp = 0;
            data.partnerMood = 60f;
            player.sendSystemMessage(Component.translatable("message.noirm.toad.first", data.partnerName).withStyle(ChatFormatting.GREEN));
        }
        Toad toad = NoirmEntities.MYOBOKU_TOAD.get().create(player.serverLevel());
        if (toad == null) {
            return null;
        }
        toad.moveTo(at.x, at.y, at.z, player.getYRot(), 0f);
        toad.setupSummon(player, tier == null ? Toad.Kind.PARTNER.id() : tier.variant(), 0);
        toad.setToadLevel(data.partnerLevel);
        toad.setHealth(toad.getMaxHealth());
        toad.setMood(data.partnerMood);
        player.serverLevel().addFreshEntity(toad);
        data.partnerEntity = toad.getUUID();
        refreshName(toad, data);
        smoke(player.serverLevel(), toad);
        ShinobiCapability.get(player).ifPresent(ShinobiData::markDirty);
        return toad;
    }

    /** Sends the partner home (dismissed: no cost, no harm). */
    public static boolean dismiss(ServerPlayer player) {
        Toad toad = partner(player);
        SummonData data = data(player);
        if (data != null) {
            data.partnerEntity = null;
        }
        if (toad != null) {
            toad.poof();
            return true;
        }
        return false;
    }

    /** Every 2 s: the partner stays only with an owner who's online, near and in the same world, and is the one partner. */
    static void checkPartner(Toad toad) {
        if (!(toad.level() instanceof ServerLevel level)) {
            return;
        }
        Player owner = toad.getOwnerUUID() == null ? null : level.getServer().getPlayerList().getPlayer(toad.getOwnerUUID());
        SummonData data = owner == null ? null : data(owner);
        if (owner == null || data == null || !toad.getUUID().equals(data.partnerEntity)) {
            toad.discard();
            return;
        }
        if (owner.level() != level || owner.distanceTo(toad) > PARTNER_RANGE) {
            data.partnerEntity = null;
            toad.poof();
            return;
        }
        toad.setMood(data.partnerMood);
        if (toad.toadLevel() != data.partnerLevel) {
            toad.setToadLevel(data.partnerLevel);
        }
        // a grumpy toad slowly comes round when it's been left in peace; a happy one slowly settles
        if (toad.tickCount % 1200 == 0) {
            data.partnerMood += (50f - data.partnerMood) * 0.05f;
        }
        refreshName(toad, data);
    }

    static void refreshName(Toad toad, SummonData data) {
        toad.setCustomName(Component.literal(data.partnerName).withStyle(ChatFormatting.GREEN)
                .append(Component.translatable("message.noirm.toad.tag", data.partnerLevel,
                        Component.translatable("toad.noirm.mood." + Toad.moodName(Toad.moodOf(data.partnerMood)))).withStyle(ChatFormatting.GRAY)));
        toad.setCustomNameVisible(true);
    }

    /** The highest level the partner can reach: it grows with your bond with the contract's master (2 … 10). */
    public static int levelCap(Player owner, SummonData data) {
        SummonContract contract = SummonContracts.get(ResourceLocation.tryParse(data.partnerContract));
        int tier = contract == null ? 4 : bondTier(owner, contract);
        return Math.min(Toad.MAX_LEVEL, 2 + 2 * tier);
    }

    /** XP to the next level. */
    public static float xpToNext(int level) {
        return 30f * level;
    }

    /** XP for the partner (fights, food); levels up when it can (the bond cap allowing). */
    public static void giveXp(Player owner, float amount) {
        SummonData data = data(owner);
        if (data == null || data.partnerContract.isEmpty()) {
            return;
        }
        int cap = levelCap(owner, data);
        if (data.partnerLevel >= cap) {
            data.partnerXp = Math.min(data.partnerXp + amount, xpToNext(data.partnerLevel));
            return;
        }
        data.partnerXp += amount;
        while (data.partnerLevel < cap && data.partnerXp >= xpToNext(data.partnerLevel)) {
            data.partnerXp -= xpToNext(data.partnerLevel);
            data.partnerLevel++;
            owner.sendSystemMessage(Component.translatable("message.noirm.toad.level_up", data.partnerName, data.partnerLevel)
                    .withStyle(ChatFormatting.GREEN));
            if (owner instanceof ServerPlayer sp) {
                Toad toad = partner(sp);
                if (toad != null) {
                    toad.setToadLevel(data.partnerLevel);
                    toad.setHealth(toad.getMaxHealth());
                    smoke(sp.serverLevel(), toad);
                }
            }
        }
        ShinobiCapability.get(owner).ifPresent(ShinobiData::markDirty);
    }

    public static void changeMood(Player owner, float delta) {
        SummonData data = data(owner);
        if (data == null) {
            return;
        }
        data.partnerMood = Math.max(0f, Math.min(100f, data.partnerMood + delta));
        if (owner instanceof ServerPlayer sp) {
            Toad toad = partner(sp);
            if (toad != null) {
                toad.setMood(data.partnerMood);
                refreshName(toad, data);
            }
        }
    }

    public static boolean isToadFood(ItemStack stack) {
        return stack.is(Items.SPIDER_EYE) || stack.is(Items.SLIME_BALL) || stack.is(Items.COOKIE) || stack.is(Items.SWEET_BERRIES)
                || stack.is(Items.HONEY_BOTTLE);
    }

    public static void feed(ServerPlayer player, Toad toad, ItemStack food) {
        SummonData data = data(player);
        long now = player.level().getGameTime();
        if (data == null || now - data.lastFeed < FEED_COOLDOWN) {
            player.displayClientMessage(Component.translatable("message.noirm.toad.full", data == null ? "" : data.partnerName), true);
            return;
        }
        data.lastFeed = now;
        if (!player.getAbilities().instabuild) {
            food.shrink(1);
        }
        // the young ones love sweets (cookies, berries, honey) the most
        boolean sweet = food.is(Items.COOKIE) || food.is(Items.SWEET_BERRIES) || food.is(Items.HONEY_BOTTLE);
        changeMood(player, MOOD_FOOD * (sweet ? 1.5f : 1f));
        giveXp(player, XP_FOOD);
        toad.playAction(Toad.ACT_CROAK);
        toad.playSound(SoundEvents.FROG_EAT, 1f, 1f);
        player.displayClientMessage(Component.translatable("message.noirm.toad.fed", data.partnerName).withStyle(ChatFormatting.GREEN), true);
    }

    public static void praise(ServerPlayer player, Toad toad) {
        SummonData data = data(player);
        long now = player.level().getGameTime();
        if (data == null) {
            return;
        }
        if (now - data.lastPraise >= PRAISE_COOLDOWN) {
            data.lastPraise = now;
            changeMood(player, MOOD_PRAISE);
        }
        toad.playAction(Toad.ACT_CROAK);
        toad.playSound(SoundEvents.FROG_AMBIENT, 1f, 1.2f);
        player.displayClientMessage(Component.translatable("message.noirm.toad.praised", data.partnerName).withStyle(ChatFormatting.GREEN), true);
    }

    public static void status(ServerPlayer player, Toad toad) {
        SummonData data = data(player);
        if (data == null) {
            return;
        }
        player.displayClientMessage(Component.translatable("message.noirm.toad.status", data.partnerName, data.partnerLevel,
                levelCap(player, data), Math.round(data.partnerXp), Math.round(xpToNext(data.partnerLevel)),
                Component.translatable("toad.noirm.mood." + Toad.moodName(Toad.moodOf(data.partnerMood)))), true);
    }

    /** The partner took a blow it couldn't stand: it goes home hurt (no death), grumpier. */
    static void knockOut(Toad toad) {
        Player owner = toad.getOwner() instanceof Player p ? p : null;
        SummonData data = owner == null ? null : data(owner);
        if (data != null) {
            data.partnerHurtUntil = toad.level().getGameTime() + HURT_TICKS;
            data.partnerEntity = null;
            changeMood(owner, MOOD_KNOCKED);
            owner.sendSystemMessage(Component.translatable("message.noirm.toad.knocked", data.partnerName, HURT_TICKS / 20 / 60)
                    .withStyle(ChatFormatting.RED));
        }
        toad.poof();
    }

    /** The partner (or any of your toads) landed a hit: a little XP. */
    static void onPartnerHit(Toad toad, LivingEntity target) {
        if (toad.kind() == Toad.Kind.PARTNER && toad.getOwner() instanceof Player owner) {
            giveXp(owner, XP_HIT);
        }
    }

    /** What the player is fighting: their last target or the last thing that hit them, if near. */
    public static LivingEntity targetOf(Player player) {
        LivingEntity t = player.getLastHurtMob();
        if (t == null || !t.isAlive() || t.distanceTo(player) > 24 || player.tickCount - player.getLastHurtMobTimestamp() > 200) {
            t = player.getLastHurtByMob();
        }
        if (t == null || !t.isAlive() || t.distanceTo(player) > 24) {
            return null;
        }
        return t;
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        Entity killer = event.getSource().getEntity();
        if (killer instanceof Toad toad && toad.kind() == Toad.Kind.PARTNER && toad.getOwner() instanceof Player owner) {
            giveXp(owner, XP_KILL);
            changeMood(owner, 1f);
        } else if (killer instanceof ServerPlayer player && !(event.getEntity() instanceof Toad)) {
            Toad toad = partner(player);
            if (toad != null && toad.distanceTo(event.getEntity()) < 16) {
                giveXp(player, XP_OWNER_KILL);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            dismiss(player);
        }
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SummonData data = data(player);
            if (data != null) {
                data.partnerEntity = null; // its body stays behind and goes home on its own check
            }
        }
    }

    // ================================================================ reverse summoning

    /**
     * Reverse summoning ({@code "behavior": "reverse_summoning"}): the contract's toads call you to their home (the elders'
     * seat on Mount Myōboku). Cast it there to be sent back where you came from.
     */
    public static void reverseCast(JutsuContext ctx) {
        if (ctx.caster() instanceof ServerPlayer player) {
            reverseSummon(player);
        }
    }

    public static boolean reverseSummon(ServerPlayer player) {
        SummonData data = data(player);
        ResourceLocation contractId = contractOf(player);
        SummonContract contract = SummonContracts.get(contractId);
        if (data == null || contract == null || !data.has(contractId.toString()) || contract.home().isEmpty()) {
            player.displayClientMessage(Component.translatable("message.noirm.summon.no_contract").withStyle(ChatFormatting.RED), true);
            return false;
        }
        BlockPos home = SummonWorld.home(player.serverLevel(), contract.home());
        if (home == null) {
            return false;
        }
        ServerLevel overworld = player.getServer().overworld();
        boolean atHome = player.level() == overworld && player.blockPosition().distSqr(home) < 64 * 64;
        if (atHome && !data.returnDimension.isEmpty()) {
            ResourceKey<Level> dim = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, ResourceLocation.tryParse(data.returnDimension));
            ServerLevel back = player.getServer().getLevel(dim);
            if (back == null) {
                back = overworld;
            }
            BlockPos to = data.returnPos;
            data.returnDimension = "";
            puff(player);
            player.teleportTo(back, to.getX() + 0.5, to.getY(), to.getZ() + 0.5, player.getYRot(), player.getXRot());
            puff(player);
            player.sendSystemMessage(Component.translatable("message.noirm.summon.sent_back").withStyle(ChatFormatting.AQUA));
            return true;
        }
        if (atHome) {
            player.displayClientMessage(Component.translatable("message.noirm.summon.already_home").withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        data.returnDimension = player.level().dimension().location().toString();
        data.returnPos = player.blockPosition();
        puff(player);
        player.teleportTo(overworld, home.getX() + 0.5, home.getY() + 0.1, home.getZ() + 3.5, player.getYRot(), 0f);
        puff(player);
        player.sendSystemMessage(Component.translatable("message.noirm.summon.reversed",
                Component.translatable("summon.noirm.home." + contract.home())).withStyle(ChatFormatting.AQUA));
        Apprentices.progress(player, "myoboku", 1f);
        ShinobiCapability.get(player).ifPresent(ShinobiData::markDirty);
        return true;
    }

    private static void puff(ServerPlayer player) {
        com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.PUFF, com.noirm.vfx.ink.InkLook.STEAM).at(player.position().add(0, 0.9, 0)).size(1.2).life(26).send(player.serverLevel());
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PUFFER_FISH_BLOW_UP, SoundSource.PLAYERS, 1f, 0.8f);
    }
}
