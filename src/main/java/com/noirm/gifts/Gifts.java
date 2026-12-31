package com.noirm.gifts;

import com.noirm.Noirm;
import com.noirm.creator.CreatorData;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.traits.PerkEvents;
import com.noirm.traits.Perks;
import com.noirm.traits.ProfileSync;
import com.noirm.traits.Talent;
import com.noirm.traits.TalentData;
import com.noirm.traits.Talents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Gifts and flaws over a character's life (docs/WAVE_UNIQUE_RUNS.md, wave 3): hidden gifts show themselves (on their
 * day, in a crisis, under the potential scan), a late bloomer's sleeping gift wakes, the start score (strong starts
 * draw envy, weak starts get the "prove them wrong" dream), and flaws that training wears away.
 *
 * <p>Days are the world days since the character first lived ({@link TalentData#bornDay}, set on their first tick
 * after the creator). Each gift's reveal and wake day is fixed per character (a hash of their id and the gift's).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Gifts {
    /** A start score at or under this is a weak start; at or over {@link #STRONG_START}, a strong one. */
    public static final float WEAK_START = 0f, STRONG_START = 3f;
    /** A hidden gift shows itself on a day between these (days lived). */
    public static final int REVEAL_MIN_DAY = 3, REVEAL_MAX_DAY = 40;
    /** A sleeping gift wakes on a day between these. */
    public static final int WAKE_MIN_DAY = 14, WAKE_MAX_DAY = 35;
    /** The weak start's dream comes by this many days even without a bed. */
    public static final int DREAM_BY_DAY = 2;
    /** Under this share of health, a crisis may bring a hidden gift out ({@link #CRISIS_CHANCE}). */
    public static final float CRISIS_HEALTH = 0.25f, CRISIS_CHANCE = 0.5f;
    public static final long CRISIS_COOLDOWN_TICKS = 1200L;
    /** Envy (hunters' heat) for a strong start: this much at the threshold, +{@link #ENVY_STEP} per point over, capped. */
    public static final float ENVY_BASE = 6f, ENVY_STEP = 3f, ENVY_MAX = 15f;

    /** Tests: force the crisis roll (below 0 = roll for real). */
    public static float forceCrisisRoll = -1f;
    private static final Map<Player, Long> LAST_CRISIS = new WeakHashMap<>();

    private Gifts() {}

    // ---------------------------------------------------------------- the start score

    /** Gifts +1, mixed +0.5, flaws −1 (sleeping gifts and marks are read as they come: pass bare or marked ids). */
    public static float score(List<String> ids) {
        float score = 0f;
        for (String raw : ids) {
            if (Talents.isSleeping(raw)) {
                continue;
            }
            Talent t = Talents.get(raw);
            if (t != null) {
                score += switch (t.kind()) {
                    case POSITIVE -> 1f;
                    case MIXED -> 0.5f;
                    case NEGATIVE -> -1f;
                };
            }
        }
        return score;
    }

    /** A player's start score (their gifts that work now). */
    public static float score(ShinobiData data) {
        return score(data.talents().active());
    }

    public static boolean weakStart(ShinobiData data) {
        return !data.talents().talents().isEmpty() && score(data) <= WEAK_START;
    }

    public static boolean strongStart(ShinobiData data) {
        return score(data) >= STRONG_START;
    }

    /** The hunters' heat from envy: a strong start draws them. */
    public static float envyHeat(ShinobiData data) {
        float score = score(data);
        return score < STRONG_START ? 0f : Math.min(ENVY_MAX, ENVY_BASE + ENVY_STEP * (score - STRONG_START));
    }

    // ---------------------------------------------------------------- days

    public static long today(Player player) {
        return Math.max(0L, player.level().getDayTime() / 24000L);
    }

    /** Days since the character first lived (0 before their first day is set). */
    public static long daysLived(Player player, TalentData talents) {
        return talents.bornDay() == TalentData.UNBORN ? 0L : Math.max(0L, today(player) - talents.bornDay());
    }

    /** The day (days lived) a hidden gift shows itself, fixed for this character. */
    public static int revealDay(UUID who, String id) {
        return REVEAL_MIN_DAY + Math.floorMod(hash(who, id, 0x5EE), REVEAL_MAX_DAY - REVEAL_MIN_DAY + 1);
    }

    /** The day (days lived) a sleeping gift wakes, fixed for this character. */
    public static int wakeDay(UUID who, String id) {
        return WAKE_MIN_DAY + Math.floorMod(hash(who, id, 0xB100), WAKE_MAX_DAY - WAKE_MIN_DAY + 1);
    }

    private static int hash(UUID who, String id, int salt) {
        long h = who.getMostSignificantBits() * 31 + who.getLeastSignificantBits() + salt;
        h = h * 1_000_003L + id.hashCode();
        h ^= h >>> 29;
        return (int) (h ^ (h >>> 32));
    }

    // ---------------------------------------------------------------- every second

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player instanceof FakePlayer
                || player.tickCount % 20 != 3) {
            return;
        }
        ShinobiCapability.get(player).ifPresent(data -> tick(player, data));
    }

    /** Born day, the time of day's factor, reveals, wakes and the dream. Public for tests. */
    public static void tick(Player player, ShinobiData data) {
        if (data.creator().mode() != CreatorData.Mode.NONE || data.creator().held() || com.noirm.workout.Montage.justOver(player)) {
            return;
        }
        TalentData talents = data.talents();
        if (talents.bornDay() == TalentData.UNBORN) {
            talents.setBornDay(today(player));
            data.markDirty();
        }
        talents.setTimeFactor(GiftRules.regenFactor(player));
        long days = daysLived(player, talents);
        for (String id : List.copyOf(talents.sleeping())) {
            if (days >= wakeDay(player.getUUID(), id)) {
                wake(player, data, id);
            }
        }
        for (String id : List.copyOf(talents.hidden())) {
            if (days >= revealDay(player.getUUID(), id)) {
                reveal(player, data, id, "day");
            }
        }
        if (!talents.dreamt() && days >= DREAM_BY_DAY && weakStart(data)) {
            dream(player, data);
        }
        GiftRules.tick(player, data);
    }

    @SubscribeEvent
    public static void wokeUp(PlayerWakeUpEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            ShinobiCapability.get(player).ifPresent(data -> {
                if (!data.talents().dreamt() && data.creator().mode() == CreatorData.Mode.NONE && weakStart(data)) {
                    dream(player, data);
                }
            });
        }
    }

    // ---------------------------------------------------------------- reveal and wake

    /**
     * A hidden gift shows itself ({@code cause}: day, crisis, scan, command). Returns whether it was hidden.
     */
    public static boolean reveal(Player player, ShinobiData data, String id, String cause) {
        if (!data.talents().reveal(id)) {
            return false;
        }
        data.markDirty();
        data.markPowersDirty();
        player.sendSystemMessage(Component.translatable("gift.noirm.revealed." + cause, Perks.talentNames(List.of(id)))
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 0.8f);
        return true;
    }

    /** Every hidden gift shows itself (the scan, a command). Returns how many. */
    public static int revealAll(Player player, ShinobiData data, String cause) {
        int n = 0;
        for (String id : List.copyOf(data.talents().hidden())) {
            if (reveal(player, data, id, cause)) {
                n++;
            }
        }
        return n;
    }

    /** A late bloomer's sleeping gift wakes: it works from now on, and its starting stats arrive. */
    public static boolean wake(Player player, ShinobiData data, String id) {
        if (!data.talents().wake(id)) {
            return false;
        }
        PerkEvents.addStartStats(data, Map.of(), List.of(id));
        data.markDirty();
        data.markPowersDirty();
        MutableComponent name = Component.translatable(Talent.translationKey(id));
        player.sendSystemMessage(Component.translatable("gift.noirm.woke", Perks.talentNames(List.of(id))).withStyle(ChatFormatting.GOLD));
        title(player, Component.translatable("gift.noirm.woke.title").withStyle(ChatFormatting.GOLD), name.withStyle(ChatFormatting.YELLOW));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1f, 1.3f);
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f, 1f);
        return true;
    }

    /** A crisis (health under a quarter): half the time, one hidden gift comes out. */
    @SubscribeEvent
    public static void damaged(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        if (player.getHealth() - event.getAmount() > player.getMaxHealth() * CRISIS_HEALTH || player.getHealth() - event.getAmount() <= 0f) {
            return;
        }
        ShinobiCapability.get(player).ifPresent(data -> crisis(player, data));
    }

    /** Public for tests: returns the gift that came out, or null. */
    public static String crisis(Player player, ShinobiData data) {
        if (data.talents().hidden().isEmpty()) {
            return null;
        }
        long now = player.level().getGameTime();
        Long last = LAST_CRISIS.get(player);
        if (last != null && now - last < CRISIS_COOLDOWN_TICKS && now >= last) {
            return null;
        }
        LAST_CRISIS.put(player, now);
        float roll = forceCrisisRoll >= 0f ? forceCrisisRoll : player.getRandom().nextFloat();
        if (roll >= CRISIS_CHANCE) {
            return null;
        }
        List<String> hidden = new ArrayList<>(data.talents().hidden());
        String id = hidden.get(player.getRandom().nextInt(hidden.size()));
        return reveal(player, data, id, "crisis") ? id : null;
    }

    public static void forgetCrisis(Player player) {
        LAST_CRISIS.remove(player);
    }

    // ---------------------------------------------------------------- the dream

    /** The weak start's "prove them wrong" dream (once): it foretells a sleeping gift if there is one. */
    public static void dream(Player player, ShinobiData data) {
        TalentData talents = data.talents();
        talents.setDreamt(true);
        data.markDirty();
        player.sendSystemMessage(Component.translatable("gift.noirm.dream.1").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
        player.sendSystemMessage(Component.translatable("gift.noirm.dream.2").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
        player.sendSystemMessage(Component.translatable("gift.noirm.dream.3").withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC));
        if (!talents.sleeping().isEmpty()) {
            String id = talents.sleeping().iterator().next();
            Talent t = Talents.get(id);
            Component family = Component.translatable((t == null ? Talent.Family.QUIRK : t.family()).translationKey());
            player.sendSystemMessage(Component.translatable("gift.noirm.dream.sleeping", family).withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
        }
        title(player, Component.translatable("gift.noirm.dream.title").withStyle(ChatFormatting.AQUA),
                Component.translatable("gift.noirm.dream.subtitle").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.7f, 0.7f);
    }

    // ---------------------------------------------------------------- cures

    /**
     * Training raised {@code stat} by {@code points}: curable flaws wear away (TrainingSystem.grant). Returns the flaws
     * cured.
     */
    public static List<String> trained(Player player, ShinobiData data, String stat, int points) {
        List<String> cured = new ArrayList<>();
        for (String id : List.copyOf(data.talents().talents())) {
            Talent t = Talents.get(id);
            if (t == null || data.talents().isSleeping(id) || !t.cure().counts(stat)) {
                continue;
            }
            int now = data.talents().cureProgress(id) + points;
            if (now >= t.cure().points()) {
                data.talents().remove(id);
                cured.add(id);
                player.sendSystemMessage(Component.translatable("gift.noirm.cured", Component.translatable(Talent.translationKey(id)))
                        .withStyle(ChatFormatting.GOLD));
                player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 0.7f);
            } else {
                data.talents().setCureProgress(id, now);
            }
        }
        if (!cured.isEmpty()) {
            data.markPowersDirty();
        }
        cured.forEach(flaw -> GiftGrowth.overcome(player, data, flaw)); // a flaw overcome flips into its strength (wave 5)
        GiftGrowth.trained(player, data, stat, points); // and every gift grows (wave 5)
        data.markDirty();
        return cured;
    }

    // ---------------------------------------------------------------- helpers

    /** "Hidden (Body)", "Sleeping", "Cure 4/12": a gift's state for lists. */
    public static MutableComponent state(TalentData talents, String id) {
        if (talents.isSleeping(id)) {
            return Component.translatable("gift.noirm.state.sleeping");
        }
        if (talents.isHidden(id)) {
            return Component.translatable("gift.noirm.state.hidden");
        }
        Talent t = Talents.get(id);
        if (t != null && t.cure().curable()) {
            return Component.translatable("gift.noirm.state.cure", talents.cureProgress(id), t.cure().points(),
                    Component.translatable("gift.noirm.cure_stat." + t.cure().stat()));
        }
        return Component.translatable("gift.noirm.state.known");
    }

    /** A view of a player's gift, hidden ones as the client sees them. */
    public static ProfileSync.TalentView view(TalentData talents, String id) {
        return ProfileSync.TalentView.of(talents.isSleeping(id) ? Talents.SLEEPING + id : talents.isHidden(id) ? Talents.HIDDEN + id : id);
    }

    static void title(Player player, Component title, Component subtitle) {
        if (player instanceof ServerPlayer sp) {
            sp.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
            sp.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
            sp.connection.send(new ClientboundSetTitleTextPacket(title));
        }
    }
}
