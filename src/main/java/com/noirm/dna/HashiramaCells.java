package com.noirm.dna;

import com.noirm.Noirm;
import com.noirm.clan.Clan;
import com.noirm.clan.Nature;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.SparringNinja;
import com.noirm.gore.Gore;
import com.noirm.gore.SeveredLimb;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

/**
 * Hashirama cells, canon-brutal (docs/WAVE_DNA.md). Most who take them die or become a tree; Senju and Uzumaki
 * blood, a strong body, medicine and a lab help. Survivors get Wood Release and the First's vitality, and the
 * cells keep trying to take over: without chakra control and willpower (or a limiter seal) wood grows through
 * you, slows and hurts you, and at {@link #TREE} you become a tree. The cells regrow severed limbs and ease the
 * Sharingan (less strain; Izanagi's rewrite costs half).
 */
public final class HashiramaCells {
    /** The lineage name in {@link DnaData#foreignLineages}. */
    public static final String LINEAGE = "hashirama";
    public static final ResourceKey<DamageType> CONSUMED = ResourceKey.create(Registries.DAMAGE_TYPE, Noirm.id("hashirama_cells"));
    public static final float TREE = 100f;
    /** Takeover right after a survived implant. */
    public static final float START_TAKEOVER = 10f;
    /** Takeover stages: grain shows, then slowed and hurt, then worse. */
    public static final float STAGE_GRAIN = 25f, STAGE_SLOW = 50f, STAGE_WORSE = 75f;
    /** Takeover lost a minute under a limiter seal, and when you hold the cells (plus the excess hold × the rate). */
    public static final float LIMITER_RECEDE = 2f, HOLD_RECEDE = 0.5f;
    public static final float MAX_CHANCE = 0.95f;
    /** Survival: vitality's share (× VIT/(VIT + {@link #VITALITY_HALF})), medicine's share, the lab and a helper. */
    public static final float VITALITY_SHARE = 0.35f, VITALITY_HALF = 150f;
    public static final float MEDICAL_SHARE = 0.25f, LAB_BONUS = 0.08f, HELPER_BONUS = 0.07f;
    /** The minigame's rejection factor (0.6–1.25) becomes a survival bonus: (1 − factor) × this. */
    public static final float MINIGAME_SHARE = 0.25f;
    /** Failing: the chance you become a tree (the rest simply die). */
    public static final float TREE_SHARE = 0.5f;
    /** Izanagi's rewrite costs this share of its strain with the cells. */
    public static final float IZANAGI_SHARE = 0.5f;
    /** A severed limb grows back every this many seconds. */
    public static final int REGROW_SECONDS = 20;
    /** A sealer: Sealing Power at least this (Uzumaki blood has it). */
    public static final float SEALER_POWER = 0.5f;

    public enum Outcome { SURVIVED, DIED, TREE, ALREADY, DISABLED }

    private HashiramaCells() {}

    // ---------------------------------------------------------------- survival

    /** The best survival bonus of the bloods you carry (Senju, Uzumaki). */
    public static float bloodBonus(ShinobiData data) {
        Map<String, Float> blood = Lineages.get().survivalBlood();
        float best = 0f;
        for (String lineage : Genome.lineages(data)) {
            best = Math.max(best, blood.getOrDefault(lineage, 0f));
        }
        return best;
    }

    public static float survivalChance(ShinobiData data, Genome.Context ctx) {
        float vit = data.getVitality();
        float chance = NoirmConfig.f(NoirmConfig.HASHIRAMA_BASE_SURVIVAL) + bloodBonus(data)
                + VITALITY_SHARE * vit / (vit + VITALITY_HALF)
                + MEDICAL_SHARE * Medicine.skill(data) / 100f
                + (ctx.lab() ? LAB_BONUS : 0f) + (ctx.helper() ? HELPER_BONUS : 0f)
                + (1f - ctx.minigame()) * MINIGAME_SHARE
                + com.noirm.traits.Perks.get(data, com.noirm.traits.Perk.CELL_SURVIVAL); // talents and births (WAVE_GENETICS G1)
        return Mth.clamp(chance, 0f, MAX_CHANCE);
    }

    /** Takes the cells: rolls survival with {@code random}. */
    public static Outcome implant(Player player, ShinobiData data, Genome.Context ctx, RandomSource random) {
        if (!NoirmConfig.DNA_ENABLED.get()) {
            return Outcome.DISABLED;
        }
        if (data.dna().hasCells()) {
            return Outcome.ALREADY;
        }
        float chance = survivalChance(data, ctx);
        if (random.nextFloat() >= chance) {
            boolean tree = random.nextFloat() < TREE_SHARE;
            consume(player, tree);
            return tree ? Outcome.TREE : Outcome.DIED;
        }
        long now = player.level().getGameTime();
        data.dna().setCells(true, now);
        data.dna().setTakeover(START_TAKEOVER);
        if (data.identity().affinity(Nature.WOOD) <= 0f) {
            com.noirm.clan.NatureSystem.grant(data, Nature.WOOD, Clan.SECONDARY_AFFINITY);
        }
        data.markPowersDirty();
        data.markDirty();
        player.sendSystemMessage(Component.translatable("message.noirm.dna.cells_survived").withStyle(ChatFormatting.GREEN));
        player.level().playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.7f, 0.7f);
        sync(player, data);
        return Outcome.SURVIVED;
    }

    /**
     * Born carrying the cells (the Hashirama-cell survivor birth, docs/WAVE_GENETICS.md G1): no survival roll, the
     * body already won once. Takeover starts where an implant's does; Wood Release comes with it.
     */
    public static void bornWith(Player player, ShinobiData data) {
        data.dna().setCells(true, player.level().getGameTime());
        data.dna().setTakeover(START_TAKEOVER);
        if (data.identity().affinity(Nature.WOOD) <= 0f) {
            com.noirm.clan.NatureSystem.grant(data, Nature.WOOD, Clan.SECONDARY_AFFINITY);
        }
        data.markPowersDirty();
        data.markDirty();
    }

    /** The cells win: you die, maybe as a tree. Not caught by the downed system. */
    public static void consume(Player player, boolean tree) {
        Level level = player.level();
        if (tree) {
            growTree(level, player.blockPosition());
        }
        player.sendSystemMessage(Component.translatable(tree ? "message.noirm.dna.cells_tree" : "message.noirm.dna.cells_died")
                .withStyle(ChatFormatting.DARK_RED));
        level.playSound(null, player.blockPosition(), SoundEvents.WOOD_BREAK, SoundSource.PLAYERS, 1.2f, 0.5f);
        if (player.getAbilities().invulnerable) {
            return; // creative and spectators: the message only
        }
        DamageSource source = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(CONSUMED));
        player.hurt(source, Float.MAX_VALUE);
        if (player.isAlive()) {
            player.setHealth(0f);
            player.die(source);
        }
    }

    /** A gnarled trunk where you stood, with a crown of leaves (only into air and plants). */
    public static void growTree(Level level, BlockPos at) {
        BlockState log = Blocks.DARK_OAK_LOG.defaultBlockState();
        BlockState leaves = Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int y = 0; y < 5; y++) {
            place(level, at.above(y), log);
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = 4; dy <= 6; dy++) {
                    if (Math.abs(dx) + Math.abs(dz) + Math.abs(dy - 5) <= 3) {
                        place(level, at.offset(dx, dy, dz), leaves);
                    }
                }
            }
        }
        if (!level.isClientSide()) {
            Vfx.burst(level, Vfx.smoke(0x6FA84B, 0.9f, 30), at.getCenter().add(0, 1, 0), 16, 0.6, 0.05);
        }
    }

    private static void place(Level level, BlockPos pos, BlockState state) {
        BlockState there = level.getBlockState(pos);
        if (there.isAir() || there.canBeReplaced()) {
            level.setBlock(pos, state, 3);
        }
    }

    // ---------------------------------------------------------------- the takeover

    /** How well you hold the cells: the average of CTL and WIL over {@code dna.takeoverHold} (1 = fully). */
    public static float hold(ShinobiData data) {
        return (data.getControl() + data.getWillpower()) / 2f / NoirmConfig.f(NoirmConfig.HASHIRAMA_TAKEOVER_HOLD);
    }

    /** Takeover change per minute right now (negative: it recedes). */
    public static float perMinute(ShinobiData data, long now) {
        float rate = NoirmConfig.f(NoirmConfig.HASHIRAMA_TAKEOVER_RATE) * com.noirm.traits.Perks.mult(data, com.noirm.traits.Perk.CELL_TAKEOVER);
        if (data.dna().limited(now)) {
            return -LIMITER_RECEDE;
        }
        float hold = hold(data);
        return hold >= 1f ? -(HOLD_RECEDE + (hold - 1f) * rate) : rate * (1f - hold);
    }

    public static int stage(float takeover) {
        return takeover >= TREE ? 4 : takeover >= STAGE_WORSE ? 3 : takeover >= STAGE_SLOW ? 2 : takeover >= STAGE_GRAIN ? 1 : 0;
    }

    /** Every second: the takeover, its harm, limbs regrowing. Public for tests. */
    public static void tick(Player player, ShinobiData data, int seconds) {
        DnaData dna = data.dna();
        if (!dna.hasCells()) {
            return;
        }
        long now = player.level().getGameTime();
        float before = dna.takeover();
        float change = perMinute(data, now) * seconds / 60f;
        if (change > 0f && com.noirm.mind.MindData.flag(player, com.noirm.mind.MindData.CELLS_HOLD)) {
            change *= com.noirm.mind.MindWays.CELLS_HOLD_FACTOR; // you held the roots back inside your mind
        }
        dna.setTakeover(before + change);
        float after = dna.takeover();
        int stageBefore = stage(before), stageAfter = stage(after);
        if (stageAfter != stageBefore) {
            player.sendSystemMessage(Component.translatable("message.noirm.dna.takeover." + stageAfter)
                    .withStyle(stageAfter > stageBefore ? ChatFormatting.DARK_GREEN : ChatFormatting.GRAY));
        }
        if (Math.round(after) != Math.round(before)) {
            sync(player, data);
        }
        if (after >= TREE) {
            dna.setTakeover(0f);
            dna.setCells(false, 0L);
            data.markPowersDirty();
            sync(player, data);
            consume(player, true);
            return;
        }
        if (stageAfter >= 2) {
            int amp = stageAfter >= 3 ? 1 : 0;
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, amp, false, false, true));
            if (stageAfter >= 3) {
                player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 40, 0, false, false, true));
            }
            int every = stageAfter >= 3 ? 5 : 10;
            if (player.tickCount / 20 % every == 0 && !player.getAbilities().invulnerable) {
                player.hurt(player.damageSources().magic(), stageAfter >= 3 ? 1.5f : 1f);
                if (!player.level().isClientSide()) {
                    Vfx.burst(player.level(), Vfx.smoke(0x6FA84B, 0.4f, 16), player.position().add(0, 1, 0), 6, 0.35, 0.02);
                }
            }
        }
        if (player.tickCount / 20 % REGROW_SECONDS == 0) {
            regrowOne(player);
        }
    }

    /** Grows back one severed limb (head last: a body without one is already dead). Returns the part, or null. */
    public static SeveredLimb.Part regrowOne(LivingEntity entity) {
        if (entity instanceof Player p) { // an arm lost for good, with nothing fitted in its place (G2 part 2)
            com.noirm.player.ShinobiData data = com.noirm.player.ShinobiCapability.get(p).orElse(null);
            com.noirm.prosthetic.ProstheticData.Side side = data == null ? null : com.noirm.prosthetic.Prosthetics.bareStump(data);
            if (side != null && com.noirm.prosthetic.Prosthetics.regrow(p, data, side)) {
                p.displayClientMessage(Component.translatable("message.noirm.dna.regrow").withStyle(ChatFormatting.GREEN), true);
                Vfx.burst(p.level(), Vfx.smoke(0x7FA05A, 0.5f, 20), p.position().add(0, 1, 0), 10, 0.3, 0.03);
                p.level().playSound(null, p.blockPosition(), SoundEvents.WOOD_PLACE, SoundSource.PLAYERS, 0.8f, 0.8f);
                return side == com.noirm.prosthetic.ProstheticData.Side.RIGHT ? SeveredLimb.Part.RIGHT_ARM : SeveredLimb.Part.LEFT_ARM;
            }
        }
        int severed = Gore.severed(entity);
        for (SeveredLimb.Part part : SeveredLimb.Part.values()) {
            if (part != SeveredLimb.Part.HEAD && (severed & part.bit()) != 0 && Gore.regrow(entity, part)) {
                if (entity instanceof Player player) {
                    player.displayClientMessage(Component.translatable("message.noirm.dna.regrow").withStyle(ChatFormatting.GREEN), true);
                }
                if (!entity.level().isClientSide()) {
                    Vfx.burst(entity.level(), Vfx.smoke(0x7FA05A, 0.5f, 20), entity.position().add(0, 1, 0), 10, 0.3, 0.03);
                }
                entity.level().playSound(null, entity.blockPosition(), SoundEvents.WOOD_PLACE, SoundSource.PLAYERS, 0.8f, 0.8f);
                return part;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- the limiter seal and the Sharingan

    /** Whether {@code entity} can write a limiter seal: Uzumaki blood or real sealing skill. */
    public static boolean canSeal(LivingEntity entity) {
        if (entity instanceof SparringNinja ninja) {
            return "uzumaki".equals(ninja.clanId());
        }
        if (entity instanceof Player player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            return data != null && ("uzumaki".equals(data.identity().clanId()) || Perks.get(data, Perk.SEALING_POWER) >= SEALER_POWER);
        }
        return false;
    }

    /** Seals {@code target}'s cells for {@code dna.limiterDays}. Returns whether they had any to seal. */
    public static boolean applyLimiter(Player target, ShinobiData data) {
        if (!data.dna().hasCells()) {
            return false;
        }
        long now = target.level().getGameTime();
        data.dna().setLimiterUntil(now + Math.round(NoirmConfig.HASHIRAMA_LIMITER_DAYS.get() * Samples.DAY));
        data.markDirty();
        target.sendSystemMessage(Component.translatable("message.noirm.dna.limiter",
                String.format(java.util.Locale.ROOT, "%.0f", NoirmConfig.HASHIRAMA_LIMITER_DAYS.get())).withStyle(ChatFormatting.AQUA));
        target.level().playSound(null, target.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.8f, 0.8f);
        if (!target.level().isClientSide()) {
            Vfx.burst(target.level(), Vfx.ring(0x3060E0, 1.2f, 20), target.position().add(0, 1, 0), 1, 0, 0);
        }
        return true;
    }

    /** Izanagi's rewrite strain × this (the cells feed the eye). */
    public static float izanagiMultiplier(LivingEntity entity) {
        if (entity instanceof Player player) {
            return ShinobiCapability.get(player).map(d -> d.dna().hasCells() ? IZANAGI_SHARE : 1f).orElse(1f);
        }
        return 1f;
    }

    // ---------------------------------------------------------------- the wood grain

    public static void sync(Player player, ShinobiData data) {
        if (player instanceof ServerPlayer server) {
            DnaPackets.broadcast(server, data);
        }
    }
}
