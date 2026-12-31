package com.noirm.combat;

import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.Skills;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * How well somebody knows a style, 0 to 100, one number for each (weapons' own ways too). Kata and blows that land raise it; a practised
 * style hits harder, breaks guards sooner and recovers quicker. Taijutsu itself rests on the rest of the body: {@link #rests}.
 */
public final class StyleSkill {
    /** At 100: that much more damage and posture. */
    public static final float DAMAGE = 0.30f, POSTURE = 0.25f;
    /** From here on a blow recovers a tick sooner, and from here two. */
    public static final int QUICK = 40, QUICKER = 80;
    /** The five names of the way: from which skill on. */
    public static final int[] RANKS = {0, 20, 40, 65, 90};

    private StyleSkill() {}

    public static float of(LivingEntity who) {
        return who instanceof Player player ? ShinobiCapability.get(player).map(d -> of(d, CombatSystem.styleFor(player))).orElse(0f) : 0f;
    }

    public static float of(ShinobiData data, ResourceLocation style) {
        return style == null ? 0f : data.styles().skill(style.toString());
    }

    public static int rank(float skill) {
        int r = 0;
        while (r + 1 < RANKS.length && skill >= RANKS[r + 1]) {
            r++;
        }
        return r;
    }

    public static Component rankName(float skill) {
        return Component.translatable("style.noirm.rank." + rank(skill));
    }

    static float damage(LivingEntity who) {
        return 1f + DAMAGE * of(who) / 100f;
    }

    static float posture(LivingEntity who) {
        return 1f + POSTURE * of(who) / 100f;
    }

    static int recoveryCut(LivingEntity who) {
        float s = of(who);
        return s >= QUICKER ? 2 : s >= QUICK ? 1 : 0;
    }

    /** They practised {@code style}: the first steps come fast, the last ones take a year. */
    public static void practise(Player player, ResourceLocation style, float much) {
        if (style == null || !(much > 0f) || CombatData.style(style) == null) {
            return;
        }
        ShinobiCapability.get(player).ifPresent(data -> {
            float was = of(data, style), now = Mth.clamp(was + much * 0.35f / (1f + was * was / 260f) * com.noirm.config.NoirmConfig.f(com.noirm.config.NoirmConfig.TRAINING_SPEED), 0f, 100f);
            data.styles().setSkill(style.toString(), now);
            if (rank(now) > rank(was)) {
                player.displayClientMessage(Component.translatable("message.noirm.style.rank", rankName(now), Component.translatable(StyleSystem.translationKey(style))).withStyle(ChatFormatting.GOLD), false);
                player.playNotifySound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BASEDRUM.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1.2f, 0.7f);
            }
        });
    }

    /** How fast taijutsu grows on this body: strength, lungs, eyes, legs and the skill in the style carry it (half as fast far ahead of them, half again as fast behind). */
    public static float rests(Player player, ShinobiData data) {
        var s = data.skills();
        float skill = 10f + of(data, CombatSystem.styleFor(player)) * 0.9f;
        float under = (s.get(Skills.Skill.STRENGTH) + s.get(Skills.Skill.STAMINA) + data.getSpeed() + s.get(Skills.Skill.PERCEPTION) + skill) / 5f;
        return Mth.clamp(0.5f + 0.5f * (under + 5f) / (data.getTaijutsu() + 5f), 0.5f, 1.5f);
    }

    /** The blows of a kata: every opening of the style and what follows the light ones, each once, at most twelve. */
    public static List<ResourceLocation> kata(ResourceLocation style) {
        CombatStyle s = CombatData.style(style);
        Set<ResourceLocation> out = new LinkedHashSet<>();
        if (s == null) {
            return List.of();
        }
        for (AttackInput in : AttackInput.values()) {
            ResourceLocation at = s.openers().get(in);
            for (int k = 0; k < 3 && at != null && out.size() < 12; k++) {
                CombatMove move = CombatData.move(at);
                if (move == null) {
                    break;
                }
                if (move.animation().isPresent()) {
                    out.add(move.animation().get());
                }
                at = move.next().get(AttackInput.LIGHT) != null ? move.next().get(AttackInput.LIGHT) : move.next().get(AttackInput.HEAVY);
                if (in.name().contains("AIR")) {
                    break;
                }
            }
        }
        return new ArrayList<>(out);
    }
}
