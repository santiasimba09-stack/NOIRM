package com.noirm.dna;

import com.noirm.clan.Clan;
import com.noirm.clan.ClanData;
import com.noirm.config.NoirmConfig;
import com.noirm.player.ShinobiData;
import com.noirm.traits.ClanJutsu;
import com.noirm.traits.Perk;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Clan DNA implants (docs/WAVE_DNA.md): the rejection odds, the implant itself, expression growing over
 * in-game days, the perks the foreign blood adds ({@link #contribute}, read by {@code Perks.totals}), genetic
 * load and its glitches, and the rejection that weakens you for days.
 */
public final class Genome {
    /** A new clan's good perks start at this share. */
    public static final float START_EXPRESSION = 0.2f;
    /** Expression is refreshed (and perks rebuilt) in steps of this. */
    public static final float EXPRESSION_STEP = 0.05f;
    public static final float MIN_CHANCE = 0.02f, MAX_CHANCE = 0.98f;
    /** The minigame: the rejection chance × this for 3, 2, 1 and 0 good beats. */
    public static final float[] MINIGAME = {1.25f, 1.0f, 0.8f, 0.6f};
    /** Load per implanted clan, and extra if it went in impure (below {@link #IMPURE}). */
    public static final float LOAD_PER_CLAN = 1f, LOAD_IMPURE = 0.5f, IMPURE = 0.5f;
    /** Perfect medical skill raises the load threshold by this. */
    public static final float LOAD_MEDICAL = 3f;
    /** While rejected: damage taken, jutsu power, chakra regeneration. */
    public static final float REJECT_DAMAGE_TAKEN = 0.3f, REJECT_JUTSU = -0.3f, REJECT_REGEN = -0.5f;
    /** Health a rejection costs on the spot. */
    public static final float REJECT_HURT = 4f;
    /** Glitches: a flicker lasts this long; a hiccup costs this share of chakra; a flare lasts this share of a day. */
    public static final int FLICKER_TICKS = 20 * 30;
    public static final float HICCUP_SHARE = 0.25f;
    public static final float FLARE_DAYS = 0.25f;
    /** How often the load is checked for a glitch (ticks). */
    public static final int GLITCH_INTERVAL = 1200;
    /** Perks an implant never carries: one-off starting stats and identity (the hound, the hive). */
    private static final Set<Perk> NOT_CARRIED = Set.of(Perk.START_SPEED, Perk.START_TAIJUTSU, Perk.START_RESERVES,
            Perk.START_CONTROL, Perk.START_WILLPOWER, Perk.START_VITALITY, Perk.START_DURABILITY, Perk.HOUND, Perk.COLONY);

    /** Where and how an implant is done. {@code minigame} multiplies the rejection chance (1 = no minigame). */
    public record Context(boolean lab, boolean helper, float minigame) {
        public static final Context BARE = new Context(false, false, 1f);
    }

    public enum Result { SUCCESS, REJECTED, OWN_BLOOD, ALREADY, UNKNOWN, SPOILED, DISABLED }

    private Genome() {}

    // ---------------------------------------------------------------- the odds

    /** How many bloods you carry: your own plus every implant. */
    public static int bloods(ShinobiData data) {
        return 1 + data.dna().implants().size();
    }

    /** Every blood you carry, your own first (the future Rinnegan path reads this). */
    public static Set<String> lineages(ShinobiData data) {
        Set<String> out = new LinkedHashSet<>();
        if (!data.identity().clanId().isEmpty()) {
            out.add(data.identity().clanId());
        }
        if (!data.identity().secondClanId().isEmpty()) {
            out.add(data.identity().secondClanId()); // a born second clan (not an implant: no genetic load)
        }
        out.addAll(data.dna().foreignLineages());
        return out;
    }

    /** Uchiha blood with Senju blood or Hashirama cells: the hook for the Rinnegan wave (not built). */
    public static boolean rinneganPath(ShinobiData data) {
        Set<String> l = lineages(data);
        return l.contains("uchiha") && (l.contains("senju") || l.contains(HashiramaCells.LINEAGE));
    }

    /** The rejection chance added by how {@code clan} meets every blood you carry. */
    public static float compatibility(ShinobiData data, String clan) {
        Lineages lineages = Lineages.get();
        float sum = 0f;
        for (String carried : lineages(data)) {
            if (!carried.equals(HashiramaCells.LINEAGE)) {
                sum += lineages.compatibility(clan, carried);
            }
        }
        return sum;
    }

    /** The chance an implant of {@code clan} at {@code purity} is rejected. */
    public static float rejectionChance(ShinobiData data, String clan, float purity, Context ctx) {
        float chance = NoirmConfig.f(NoirmConfig.DNA_REJECTION_BASE)
                + NoirmConfig.f(NoirmConfig.DNA_REJECTION_PER_CLAN) * bloods(data)
                + NoirmConfig.f(NoirmConfig.DNA_IMPURITY_WEIGHT) * (1f - Mth.clamp(purity, 0f, 1f))
                + compatibility(data, clan);
        chance *= 1f - NoirmConfig.f(NoirmConfig.DNA_MEDICAL_CUT) * Medicine.skill(data) / 100f;
        if (ctx.lab()) {
            chance *= NoirmConfig.f(NoirmConfig.DNA_LAB_FACTOR);
        }
        if (ctx.helper()) {
            chance *= NoirmConfig.f(NoirmConfig.DNA_HELPER_FACTOR);
        }
        chance *= ctx.minigame();
        chance *= com.noirm.orochimaru.CellStudies.implantFactor(data); // his procedure, Kabuto in your crew (docs/WAVE_OROCHIMARU.md)
        chance *= com.noirm.traits.Perks.mult(data, Perk.GENE_REJECTION); // genetic talents and births (WAVE_GENETICS G1)
        return Mth.clamp(chance, MIN_CHANCE, MAX_CHANCE);
    }

    /**
     * The rejection odds at or under which an implant goes in <b>clean</b> (done well): full strength at once, none of
     * the clan's weaknesses, no genetic load (config {@code dna.cleanChance}).
     */
    public static float cleanChance() {
        return NoirmConfig.f(NoirmConfig.DNA_CLEAN_CHANCE);
    }

    /** The genetic load you carry (only rough implants add any). */
    public static float load(ShinobiData data) {
        float load = 0f;
        for (DnaData.Implant implant : data.dna().implants()) {
            if (!implant.clean()) {
                load += LOAD_PER_CLAN + (implant.purity() < IMPURE ? LOAD_IMPURE : 0f);
            }
        }
        return load;
    }

    /** The load your body takes before it glitches. */
    public static float threshold(ShinobiData data) {
        return NoirmConfig.f(NoirmConfig.DNA_LOAD_THRESHOLD) + LOAD_MEDICAL * Medicine.skill(data) / 100f
                + com.noirm.traits.Perks.get(data, Perk.GENE_LOAD);
    }

    /** Expression of an implant made at {@code at}, by game time {@code now}. */
    public static float expression(long at, long now) {
        return expression(at, now, 1f);
    }

    /** As {@link #expression(long, long)}, with the body's adaptation speed ({@link Perk#GENE_EXPRESSION}). */
    public static float expression(long at, long now, float speed) {
        double days = NoirmConfig.DNA_EXPRESSION_DAYS.get();
        float grown = days <= 0 ? 1f : (float) Mth.clamp((now - at) * (double) speed / (days * Samples.DAY), 0.0, 1.0);
        return START_EXPRESSION + (1f - START_EXPRESSION) * grown;
    }

    // ---------------------------------------------------------------- the perks

    /**
     * Adds the foreign blood to perk {@code totals}: each implant's perks (a rough one: the bad ones in full, the good
     * ones at its expression; a clean one: only the good ones, in full), the cells' perks, a running rejection and a
     * load flicker.
     */
    public static void contribute(EnumMap<Perk, Float> totals, DnaData dna) {
        for (DnaData.Implant implant : dna.implants()) {
            Clan clan = ClanData.canon(implant.clan()).orElse(null);
            if (clan == null) {
                continue;
            }
            clan.perks().forEach((key, amount) -> {
                Perk perk = Perk.byKey(key);
                if (perk == null || NOT_CARRIED.contains(perk)) {
                    return;
                }
                if (perk.good(amount)) {
                    merge(totals, perk, amount * implant.expression());
                } else if (!implant.clean()) {
                    merge(totals, perk, amount); // a rough implant brings the clan's weaknesses too
                }
            });
        }
        if (dna.hasCells()) {
            Lineages.get().hashiramaPerks().forEach((key, amount) -> {
                Perk perk = Perk.byKey(key);
                if (perk != null) {
                    merge(totals, perk, amount);
                }
            });
        }
        Births.contribute((key, amount) -> { // what the body was born as (WAVE_GENETICS G1)
            Perk perk = Perk.byKey(key);
            if (perk != null) {
                merge(totals, perk, amount);
            }
        }, dna);
        if (dna.rejectedUntil() > 0L) {
            merge(totals, Perk.DAMAGE_TAKEN, REJECT_DAMAGE_TAKEN);
            merge(totals, Perk.JUTSU_POWER, REJECT_JUTSU);
            merge(totals, Perk.CHAKRA_REGEN, REJECT_REGEN);
        }
        if (!dna.flickerPerk().isEmpty()) {
            Perk perk = Perk.byKey(dna.flickerPerk());
            if (perk != null) {
                merge(totals, perk, dna.flickerAmount());
            }
        }
    }

    private static void merge(EnumMap<Perk, Float> totals, Perk perk, float amount) {
        totals.merge(perk, amount, perk.kind() == Perk.Kind.FLAG ? Math::max : Float::sum);
    }

    /** Whether your foreign blood lets you use clan jutsu {@code id} (ClanJutsu.allowed). */
    public static boolean allowsJutsu(ShinobiData data, ResourceLocation id) {
        for (DnaData.Implant implant : data.dna().implants()) {
            if (ClanJutsu.of(implant.clan()).contains(id)) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- implanting

    /** Implants {@code clan} at {@code purity}: rolls rejection with {@code random}; clean if the odds were low enough. */
    public static Result implant(Player player, ShinobiData data, String clan, float purity, Context ctx, RandomSource random) {
        return implant(player, data, clan, purity, ctx, random, null);
    }

    /** As {@link #implant(Player, ShinobiData, String, float, Context, RandomSource)}; {@code forceClean} (commands) overrides the odds. */
    public static Result implant(Player player, ShinobiData data, String clan, float purity, Context ctx, RandomSource random,
                                 Boolean forceClean) {
        if (!NoirmConfig.DNA_ENABLED.get()) {
            return Result.DISABLED;
        }
        if (ClanData.canon(clan).isEmpty()) {
            return Result.UNKNOWN;
        }
        if (data.identity().hasBlood(clan)) { // your own blood, from either parent
            return Result.OWN_BLOOD;
        }
        if (data.dna().carries(clan)) {
            return Result.ALREADY;
        }
        if (purity <= 0f) {
            return Result.SPOILED;
        }
        float chance = rejectionChance(data, clan, purity, ctx);
        com.noirm.orochimaru.CellStudies.procedureUsed(data); // his procedure covers one implant
        long now = player.level().getGameTime();
        if (random.nextFloat() < chance) {
            reject(player, data, NoirmConfig.DNA_REJECTION_DAYS.get(), true);
            return Result.REJECTED;
        }
        boolean clean = forceClean != null ? forceClean : chance <= cleanChance(); // done well: no side effects
        data.dna().addImplant(new DnaData.Implant(clan, purity, now, expression(now, now), clean));
        data.markPowersDirty();
        data.markDirty();
        player.sendSystemMessage((clean ? Component.translatable("message.noirm.dna.implanted_clean", Samples.clanName(clan))
                : Component.translatable("message.noirm.dna.implanted", Samples.clanName(clan), Math.round(chance * 100),
                        Math.round(cleanChance() * 100))).withStyle(ChatFormatting.GREEN));
        Births.reveal(player, data, "implant"); // the way the blood took tells a secret body what it is (WAVE_GENETICS G1)
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.7f, 1.4f);
        if (!player.level().isClientSide()) {
            Vfx.burst(player.level(), Vfx.ring(0x7CD67C, 1.4f, 20), player.position().add(0, 1, 0), 1, 0, 0);
        }
        return Result.SUCCESS;
    }

    /** The body fights the foreign blood for {@code days} in-game days. */
    public static void reject(Player player, ShinobiData data, double days, boolean hurt) {
        long now = player.level().getGameTime();
        long until = Math.max(data.dna().rejectedUntil(), now + Math.round(days * Samples.DAY));
        data.dna().setRejectedUntil(until);
        applyRejectionEffect(player, data);
        data.markPowersDirty();
        data.markDirty();
        player.sendSystemMessage(Component.translatable(hurt ? "message.noirm.dna.rejected" : "message.noirm.dna.flare",
                String.format(java.util.Locale.ROOT, "%.1f", days)).withStyle(ChatFormatting.DARK_RED));
        player.level().playSound(null, player.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1f, 0.6f);
        if (hurt && !player.getAbilities().invulnerable && player.getHealth() > REJECT_HURT + 1f) {
            player.setHealth(player.getHealth() - REJECT_HURT);
        }
    }

    private static void applyRejectionEffect(Player player, ShinobiData data) {
        long left = data.dna().rejectedUntil() - player.level().getGameTime();
        if (left > 0 && !player.hasEffect(DnaRegistry.REJECTION.get())) {
            player.addEffect(new MobEffectInstance(DnaRegistry.REJECTION.get(), (int) Math.min(Integer.MAX_VALUE, left), 0, false, true, true));
        }
    }

    // ---------------------------------------------------------------- every second

    /** Expression, rejection running out, flicker ending; once a minute the load check. Public for tests. */
    public static void tick(Player player, ShinobiData data, RandomSource random) {
        DnaData dna = data.dna();
        long now = player.level().getGameTime();
        float speed = com.noirm.traits.Perks.mult(data, Perk.GENE_EXPRESSION);
        for (DnaData.Implant implant : dna.implants()) {
            float target = implant.clean() ? 1f : expression(implant.at(), now, speed); // a clean implant is full from the start
            float stepped = target >= 1f ? 1f : (float) Math.floor(target / EXPRESSION_STEP) * EXPRESSION_STEP;
            stepped = Math.max(START_EXPRESSION, stepped);
            if (Math.abs(stepped - implant.expression()) > 1e-4f) {
                implant.setExpression(stepped);
                dna.changed();
                data.markPowersDirty();
            }
            if (implant.expression() >= 1f && !implant.jutsuGiven()) {
                implant.setJutsuGiven(true);
                awaken(player, data, implant.clan());
            }
        }
        if (dna.rejectedUntil() > 0L) {
            if (now >= dna.rejectedUntil()) {
                dna.setRejectedUntil(0L);
                player.removeEffect(DnaRegistry.REJECTION.get());
                player.sendSystemMessage(Component.translatable("message.noirm.dna.rejection_over").withStyle(ChatFormatting.GRAY));
                data.markPowersDirty();
            } else {
                applyRejectionEffect(player, data);
            }
        }
        if (!dna.flickerPerk().isEmpty() && now >= dna.flickerUntil()) {
            dna.setFlicker("", 0f, 0L);
            data.markPowersDirty();
        }
        if (now % GLITCH_INTERVAL < 20) {
            checkLoad(player, data, random);
        }
    }

    /** At full expression the blood remembers its techniques. */
    private static void awaken(Player player, ShinobiData data, String clan) {
        List<ResourceLocation> jutsu = ClanJutsu.of(clan);
        for (ResourceLocation id : jutsu) {
            if (data.jutsu().learn(id, false)) {
                data.jutsu().equipIfRoom(id);
            }
        }
        data.markPowersDirty();
        player.sendSystemMessage(Component.translatable(jutsu.isEmpty() ? "message.noirm.dna.expressed" : "message.noirm.dna.expressed_jutsu",
                Samples.clanName(clan)).withStyle(ChatFormatting.GOLD));
    }

    /** The load check: over the threshold, a glitch at {@code glitchChance} × the excess. Returns the glitch, or null. */
    public static Glitch checkLoad(Player player, ShinobiData data, RandomSource random) {
        float excess = load(data) - threshold(data);
        if (excess <= 0f || random.nextFloat() >= NoirmConfig.f(NoirmConfig.DNA_GLITCH_CHANCE) * excess
                * com.noirm.traits.Perks.mult(data, Perk.GENE_GLITCH)) {
            return null;
        }
        float roll = random.nextFloat();
        Glitch glitch = roll < 0.5f ? Glitch.FLICKER : roll < 0.8f ? Glitch.HICCUP : Glitch.FLARE;
        glitch(player, data, glitch, random);
        return glitch;
    }

    public enum Glitch { FLICKER, HICCUP, FLARE }

    /** Makes {@code glitch} happen now. Public for tests. */
    public static void glitch(Player player, ShinobiData data, Glitch glitch, RandomSource random) {
        switch (glitch) {
            case FLICKER -> {
                // One good perk of an implanted clan turns against you for a while.
                List<Map.Entry<String, Float>> good = new ArrayList<>();
                for (DnaData.Implant implant : data.dna().implants()) {
                    if (implant.clean()) {
                        continue; // only rough blood fights you
                    }
                    ClanData.canon(implant.clan()).ifPresent(c -> c.perks().forEach((k, v) -> {
                        Perk p = Perk.byKey(k);
                        if (p != null && !NOT_CARRIED.contains(p) && p.kind() != Perk.Kind.FLAG && p.good(v)) {
                            good.add(Map.entry(k, v));
                        }
                    }));
                }
                if (good.isEmpty()) {
                    glitch(player, data, Glitch.HICCUP, random);
                    return;
                }
                Map.Entry<String, Float> pick = good.get(random.nextInt(good.size()));
                Perk perk = Perk.byKey(pick.getKey());
                float against = perk.kind() == Perk.Kind.TIMES ? -Math.min(pick.getValue(), 0.5f) : -pick.getValue();
                data.dna().setFlicker(pick.getKey(), against, player.level().getGameTime() + FLICKER_TICKS);
                data.markPowersDirty();
                player.displayClientMessage(Component.translatable("message.noirm.dna.flicker",
                        Component.translatable(perk.translationKey())).withStyle(ChatFormatting.LIGHT_PURPLE), false);
            }
            case HICCUP -> {
                data.setChakra(data.getChakra() * (1f - HICCUP_SHARE));
                player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 80, 0, false, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1, false, false, true));
                data.markDirty();
                player.displayClientMessage(Component.translatable("message.noirm.dna.hiccup").withStyle(ChatFormatting.LIGHT_PURPLE), false);
            }
            case FLARE -> reject(player, data, FLARE_DAYS, false);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 0.6f, 1.3f);
    }
}
