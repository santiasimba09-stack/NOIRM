package com.noirm.world.hunt;

import com.noirm.bounty.NinjaClass;
import com.noirm.config.NoirmConfig;
import com.noirm.mission.PlayerRank;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.traits.Perks;
import com.noirm.world.wild.WildSpawner;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A player's <b>heat</b> (0-100): how much the hunter squads want them (docs/WAVE_WORLD.md). Worked out fresh
 * every time from who they are (class, rank, loud chakra, a beast, special eyes) and what they did (hunters
 * killed, their own bounty, time since their last hunt). The few things it remembers live in the player's
 * persisted data ({@link Player#PERSISTED_NBT_TAG}, kept through death), under {@link #TAG}. Times are in
 * <b>played ticks</b> (the vanilla play-time stat), so a player who is offline isn't heating up.
 */
public final class Heat {
    public static final String TAG = "noirm_hunt";
    public static final float MAX = 100f;
    /** Below this, nobody hunts you. */
    public static final float MIN_TO_HUNT = 10f;

    public static final float PER_CLASS = 6f;
    public static final float PER_RANK = 3f;
    /** +1 per this much bounty (ryo), up to {@link #BOUNTY_MAX}. */
    public static final float RYO_PER_HEAT = 100f;
    public static final float BOUNTY_MAX = 20f;
    /** A quiet hour (no hunter killed) halves your bounty. */
    public static final long BOUNTY_HALF_TICKS = 72000L;
    /** Your bounty grows this much (ryo) per hunter you kill. */
    public static final int BOUNTY_PER_KILL = 150;
    public static final float LOUD_CHAKRA = 10f;
    public static final float BEAST = 15f;
    /** Someone who gave in to their hatred is hunted. */
    public static final float DARK = 25f;
    public static final float SHARINGAN = 8f;
    public static final float BYAKUGAN = 6f;
    /** Each hunter killed: +this, fading by 1 per {@link #KILL_FADE_TICKS}. */
    public static final float PER_KILL = 4f;
    public static final long KILL_FADE_TICKS = 12000L;
    /** +1 per this many played ticks since the last hunt, up to {@link #TIME_MAX}. */
    public static final long TIME_TICKS = 12000L;
    public static final float TIME_MAX = 20f;

    private Heat() {}

    // ------------------------------------------------------------ stored values

    static CompoundTag data(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(TAG);
    }

    static void save(Player player, CompoundTag tag) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.put(TAG, tag);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    static long played(Player player) {
        return player instanceof net.minecraft.server.level.ServerPlayer sp ? WildSpawner.playedTicks(sp) : 0L;
    }

    /** Heat from hunters killed, after fading. */
    public static float killHeat(Player player) {
        CompoundTag t = data(player);
        float faded = (played(player) - t.getLong("KillsAt")) / (float) KILL_FADE_TICKS;
        return Math.max(0f, t.getFloat("Kills") - Math.max(0f, faded));
    }

    /** Heat from fame and fear (ninjas killed, weighted by class), after fading. */
    public static float fameHeat(Player player) {
        CompoundTag t = data(player);
        long fadeTicks = Math.max(1L, NoirmConfig.HUNT_FAME_FADE_MINUTES.get() * 1200L);
        float faded = (played(player) - t.getLong("FameAt")) / (float) fadeTicks;
        return Mth.clamp(t.getFloat("Fame") - Math.max(0f, faded), 0f, NoirmConfig.f(NoirmConfig.HUNT_FAME_MAX));
    }

    /** Fame one kill of a ninja of {@code ninjaClass} brings: famePerKill × (1 + class), D 1 … S 5. */
    public static float famePerKill(NinjaClass ninjaClass) {
        return NoirmConfig.f(NoirmConfig.HUNT_FAME_PER_KILL) * (1 + ninjaClass.ordinal());
    }

    /** {@code player} (or their crew, or hound) killed a ninja of {@code ninjaClass}: word spreads. */
    public static void ninjaKilled(Player player, NinjaClass ninjaClass) {
        float gain = famePerKill(ninjaClass);
        if (gain <= 0f) {
            return;
        }
        CompoundTag t = data(player);
        t.putFloat("Fame", Math.min(NoirmConfig.f(NoirmConfig.HUNT_FAME_MAX), fameHeat(player) + gain));
        t.putLong("FameAt", played(player));
        save(player, t);
    }

    /** Your own bounty (ryo), halved for each quiet hour since it last grew. */
    public static int bounty(Player player) {
        CompoundTag t = data(player);
        long hours = Math.max(0L, (played(player) - t.getLong("BountyAt")) / BOUNTY_HALF_TICKS);
        return hours >= 31 ? 0 : t.getInt("Bounty") >> hours;
    }

    /** A hunter died by your hand (or your crew's): more heat, a bigger bounty. */
    public static void hunterKilled(Player player) {
        CompoundTag t = data(player);
        long now = played(player);
        t.putFloat("Kills", Math.min(MAX, killHeat(player) + PER_KILL));
        t.putLong("KillsAt", now);
        t.putInt("Bounty", bounty(player) + BOUNTY_PER_KILL);
        t.putLong("BountyAt", now);
        save(player, t);
    }

    /** Played ticks when the last hunt ended (0 = never hunted). */
    public static long lastHunt(Player player) {
        return data(player).getLong("LastHunt");
    }

    /** A hunt ended: the time clock restarts, and no new one for {@code cooldownTicks} of play. */
    public static void huntEnded(Player player, long cooldownTicks) {
        CompoundTag t = data(player);
        long now = played(player);
        t.putLong("LastHunt", now);
        t.putLong("NextHunt", now + Math.max(0L, cooldownTicks));
        save(player, t);
    }

    /** Played ticks before which no new hunt starts. */
    public static long nextHunt(Player player) {
        return data(player).getLong("NextHunt");
    }

    /** No hunt until {@code gameTime} (after respawning). */
    public static void setGrace(Player player, long gameTime) {
        CompoundTag t = data(player);
        t.putLong("GraceUntil", gameTime);
        save(player, t);
    }

    public static long graceUntil(Player player) {
        return data(player).getLong("GraceUntil");
    }

    /** Forgets everything (tests, {@code /noirm hunt reset}). */
    public static void clear(Player player) {
        save(player, new CompoundTag());
    }

    // ------------------------------------------------------------ the score

    /** Each source's share of the heat, for {@code /noirm hunt} (lang keys {@code hunt.noirm.heat.<key>}). */
    public static Map<String, Float> parts(Player player) {
        Map<String, Float> parts = new LinkedHashMap<>();
        ShinobiData d = ShinobiCapability.get(player).orElse(null);
        parts.put("class", PER_CLASS * NinjaClass.of(player).ordinal());
        parts.put("rank", PER_RANK * PlayerRank.of(player).ordinal());
        parts.put("bounty", Math.min(BOUNTY_MAX, bounty(player) / RYO_PER_HEAT));
        parts.put("loud", LOUD_CHAKRA * Math.max(0f, Perks.beaconMultiplier(player) - 1f));
        parts.put("beast", d != null && d.biju().isJinchuriki() ? BEAST : 0f);
        parts.put("sharingan", d != null && d.eyes().sharinganStage() > 0 ? SHARINGAN : 0f);
        parts.put("byakugan", d != null && d.eyes().hasByakugan() ? BYAKUGAN : 0f);
        parts.put("kills", killHeat(player));
        parts.put("fame", fameHeat(player));
        parts.put("blood", d == null ? 0f : com.noirm.clan.Lineage.heat(d)); // a rare pair: hunters notice (docs/WAVE_UNIQUE.md A.4)
        parts.put("dna", d == null ? 0f : com.noirm.dna.DnaEvents.heat(d)); // foreign blood draws hunters (docs/WAVE_DNA.md)
        parts.put("sound", com.noirm.orochimaru.Orochimaru.heat(player)); // Sound-marked, the dead raised (docs/WAVE_OROCHIMARU.md)
        parts.put("blood", com.noirm.living.history.LastOfClan.heat(player)); // the last of a clan, a purged bloodline (docs/WAVE_UNIQUE.md)
        parts.put("origin", com.noirm.living.origin.Origins.heat(player)); // a missing-nin's child, a Root recruit
        parts.put("envy", d == null ? 0f : com.noirm.gifts.Gifts.envyHeat(d)); // a strong start draws envy (wave 3)
        parts.put("dark", d != null && d.eyes().heart().isDark() ? DARK : 0f); // gave in to the hatred (docs/WAVE_BOTH_EYES.md)
        long since = played(player) - lastHunt(player);
        parts.put("time", Math.min(TIME_MAX, Math.max(0L, since) / (float) TIME_TICKS));
        return parts;
    }

    /** The heat (0-{@link #MAX}). */
    public static float of(Player player) {
        float total = 0f;
        for (float part : parts(player).values()) {
            total += part;
        }
        return Mth.clamp(total * com.noirm.jiraiya.Disguise.heatFactor(player), 0f, MAX); // a disguise halves it
    }

    /** "42 (class +12, rank +6, time +20, …)": the non-zero parts. */
    public static MutableComponent describe(Player player) {
        MutableComponent text = Component.literal(String.valueOf(Math.round(of(player))));
        MutableComponent list = Component.empty();
        for (Map.Entry<String, Float> part : parts(player).entrySet()) {
            if (part.getValue() >= 0.5f) {
                if (!list.getSiblings().isEmpty()) {
                    list.append(", ");
                }
                list.append(Component.translatable("hunt.noirm.heat." + part.getKey(), Math.round(part.getValue())));
            }
        }
        return list.getSiblings().isEmpty() ? text : text.append(" (").append(list).append(")");
    }

    /** The chance a one-minute check starts a hunt at {@code heat} and {@code ratePercent}. */
    public static float chancePerMinute(float heat, int ratePercent) {
        return heat < MIN_TO_HUNT ? 0f : Mth.clamp(0.02f * heat / 30f * ratePercent / 100f, 0f, 1f);
    }

    /** How many hunters come at {@code heat} (3 + heat/25), at most {@code max}. */
    public static int squadSize(float heat, int max) {
        return Mth.clamp(3 + (int) (heat / 25f), 1, Math.max(1, max));
    }

    /** The squad's strength multiplier on the area's danger level: 1 + heat/100. */
    public static float strength(float heat) {
        return 1f + Mth.clamp(heat, 0f, MAX) / 100f;
    }
}
