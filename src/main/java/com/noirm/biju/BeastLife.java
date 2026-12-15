package com.noirm.biju;

import com.noirm.combat.Perception;
import com.noirm.entity.TailedBeast;
import com.noirm.genjutsu.GenjutsuMinds;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Locale;

/**
 * The beast as someone living inside you (docs/POWERS_DESIGN.md "The beast system"; the owner, 2026-12-15: "i want
 * the biju to feel alive"). Once a second it:
 * <ul>
 *   <li>feels something ({@link BeastMood}): angry with a host it hates or after a broken promise, proud after a
 *       promise kept or a strong enemy beaten, curious when another beast or jinchūriki is near, asleep on a quiet
 *       night;</li>
 *   <li>speaks up now and then ({@link #voice}, at most once a {@link #VOICE_GAP} ticks): when the cloak opens, when
 *       you're about to fall, at a strong enemy, after a strong kill, near another beast. What it says depends on
 *       how it feels about you: hostile, wary or warm ({@link Tone});</li>
 *   <li>breaks a genjutsu on you from the inside once it's your ally (canon: Gyūki and Kurama do this for their
 *       hosts);</li>
 *   <li>tells you its true name the first time the bond reaches {@link #NAME_BOND} (until then it's only "the
 *       Nine-Tails").</li>
 * </ul>
 */
public final class BeastLife {
    /** Ticks between the beast's comments (its requests and answers aren't limited). */
    public static final int VOICE_GAP = 20 * 60;
    /** How long a proud or angry mood lasts after what caused it. */
    public static final int MOOD_TICKS = 20 * 60 * 2;
    /** Below this bond the beast is angry with you all the time. */
    public static final int ANGRY_BOND = -30;
    /** The bond where it tells you its name and starts breaking genjutsu. */
    public static final int NAME_BOND = 50;
    /** Another beast or jinchūriki this close makes it curious. */
    public static final float CURIOUS_RANGE = 32f;
    /** An enemy this much stronger than you makes it speak up. */
    public static final float STRONG_RATIO = 1.5f;
    /** You're about to fall below this share of your health. */
    public static final float LOW_HEALTH = 0.35f;

    /** How the beast talks to you. */
    public enum Tone {
        HOSTILE, WARY, WARM;

        public static Tone of(int bond) {
            return bond < -10 ? HOSTILE : bond < NAME_BOND ? WARY : WARM;
        }
    }

    /** What the beast comments on: {@code message.noirm.beast.voice.<event>.<tone>}. */
    public enum Event { CLOAK, LOW_HEALTH, STRONG_ENEMY, STRONG_KILL, BEAST_NEAR, WAKE, GENJUTSU }

    private BeastLife() {}

    public static String voiceKey(Event event, Tone tone) {
        return "message.noirm.beast.voice." + event.name().toLowerCase(Locale.ROOT) + "." + tone.name().toLowerCase(Locale.ROOT);
    }

    /** The beast says its line for {@code event}, unless it's asleep or spoke too recently. Returns whether it spoke. */
    public static boolean voice(Player host, BijuData biju, Event event) {
        long now = host.level().getGameTime();
        if (!biju.isJinchuriki() || biju.mood() == BeastMood.ASLEEP || now - biju.spokeAt() < VOICE_GAP && biju.spokeAt() != 0) {
            return false;
        }
        biju.setSpokeAt(now);
        BeastBond.say(host, biju, voiceKey(event, Tone.of(biju.bond())));
        return true;
    }

    /** The beast's name as you know it: "Kurama" once it told you, "the Nine-Tails" before. */
    public static Component name(BijuData biju) {
        return biju.knowsName() ? BijuSystem.beastName(biju.tails()) : Component.translatable("biju.noirm." + biju.tails() + ".title");
    }

    /** Sets a mood for {@link #MOOD_TICKS} (proud, angry: things that happened). */
    public static void feel(Player host, BijuData biju, BeastMood mood) {
        biju.setMood(mood, host.level().getGameTime() + MOOD_TICKS);
    }

    /** Once a second, after {@link BeastBond#tickSecond}'s requests. */
    public static void tickSecond(Player host, ShinobiData data, boolean fighting) {
        BijuData biju = data.biju();
        if (!biju.isJinchuriki()) {
            return;
        }
        long now = host.level().getGameTime();
        updateMood(host, data, fighting, now);
        if (biju.cloakStage() > 0) {
            BeastPowers.tickCloaked(host, biju);
        }
        // It breaks a genjutsu on you once it's your ally (half the time a second; a partner at once).
        if (GenjutsuMinds.inScene(host) && biju.bond() >= NAME_BOND && biju.mood() != BeastMood.ASLEEP
                && (BondStep.of(biju.bond()) == BondStep.PARTNER || host.getRandom().nextBoolean())) {
            GenjutsuMinds.release(host, true);
            biju.setSpokeAt(0);
            voice(host, biju, Event.GENJUTSU);
        }
        if (fighting && host.getHealth() < host.getMaxHealth() * LOW_HEALTH) {
            voice(host, biju, Event.LOW_HEALTH);
        } else if (fighting && host.getLastHurtByMob() != null
                && Perception.basePower(host.getLastHurtByMob()) > Perception.basePower(host) * STRONG_RATIO) {
            voice(host, biju, Event.STRONG_ENEMY);
        }
        revealName(host, biju);
    }

    private static void updateMood(Player host, ShinobiData data, boolean fighting, long now) {
        BijuData biju = data.biju();
        BeastMood was = biju.mood();
        if (now < biju.moodUntil() && (was == BeastMood.PROUD || was == BeastMood.ANGRY)) {
            return; // it's still feeling what happened
        }
        BeastMood mood;
        if (biju.bond() < ANGRY_BOND) {
            mood = BeastMood.ANGRY;
        } else if (otherBeastNear(host)) {
            mood = BeastMood.CURIOUS;
        } else if (!fighting && biju.cloakStage() == 0 && biju.request() == null && host.level().isNight()
                && (was == BeastMood.CALM || was == BeastMood.ASLEEP)) {
            mood = BeastMood.ASLEEP;
        } else {
            mood = BeastMood.CALM;
        }
        if (mood != was) {
            biju.setMood(mood, 0L);
            data.markPowersDirty();
            if (mood == BeastMood.CURIOUS) {
                voice(host, biju, Event.BEAST_NEAR);
            }
        }
    }

    /** Another tailed beast, or someone else with one sealed inside, is near. */
    public static boolean otherBeastNear(Player host) {
        return !host.level().getEntitiesOfClass(LivingEntity.class, host.getBoundingBox().inflate(CURIOUS_RANGE),
                e -> e != host && e.isAlive() && (e instanceof TailedBeast || isJinchuriki(e))).isEmpty();
    }

    private static boolean isJinchuriki(LivingEntity entity) {
        if (entity instanceof Player player) {
            return com.noirm.player.ShinobiCapability.get(player).map(d -> d.biju().isJinchuriki()).orElse(false);
        }
        return entity instanceof com.noirm.entity.SparringNinja ninja && ninja.tails() > 0;
    }

    /** The first time the bond reaches {@link #NAME_BOND}, the beast tells you its name. */
    public static void revealName(Player host, BijuData biju) {
        if (biju.knowsName() || biju.bond() < NAME_BOND) {
            return;
        }
        biju.setKnowsName(true);
        BeastBond.say(host, biju, "message.noirm.beast.name." + biju.tails());
        host.sendSystemMessage(Component.translatable("message.noirm.beast.name_learned", BijuSystem.beastName(biju.tails()))
                .withStyle(ChatFormatting.GOLD));
        host.level().playSound(null, host.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1f, 0.7f);
    }

    /** You beat {@code victim}: a strong one makes the beast proud. */
    public static void onKill(Player host, BijuData biju, LivingEntity victim) {
        if (Perception.basePower(victim) >= Perception.basePower(host)) {
            feel(host, biju, BeastMood.PROUD);
            voice(host, biju, Event.STRONG_KILL);
        }
    }

    /** You woke it (asking for chakra while it sleeps). A beast that doesn't like you resents it. */
    public static void wake(Player host, BijuData biju) {
        biju.setMood(BeastMood.CALM, 0L);
        biju.setSpokeAt(0);
        voice(host, biju, Event.WAKE);
        if (biju.bond() < BondStep.TRUSTING.from) {
            BeastBond.changeBond(host, biju, -1);
        }
    }
}