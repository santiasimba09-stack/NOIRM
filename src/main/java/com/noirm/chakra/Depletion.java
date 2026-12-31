package com.noirm.chakra;

import com.noirm.Noirm;
import com.noirm.data.BodyMaps;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

import java.util.Map;

/**
 * Chakra is life. A jutsu you can't pay for goes off all the same if you ask twice, on everything you have left; with nothing left the body
 * itself burns up, and whoever doesn't get some back in time dies of it.
 */
public final class Depletion {
    public static final ResourceKey<DamageType> TYPE = ResourceKey.create(Registries.DAMAGE_TYPE, Noirm.id("chakra_depletion"));
    /** Asking again within this many ticks means it; at least this share of the cost must be there. */
    public static final int TWICE = 40;
    public static final float LEAST = 0.4f;
    /** Below this share of the pool the body pays: this much of its health a second, until this share is back. */
    public static final float EMPTY = 0.01f, SAFE = 0.04f, PAYS = 0.07f;

    private record Asked(ResourceLocation id, long at) {}

    private static final Map<Player, Asked> ASKED = BodyMaps.weak();
    private static final Map<Player, Boolean> EMPTIED = BodyMaps.weak();

    private Depletion() {}

    /** Too little chakra for {@code id}: the second time it is taken anyway, all of it. */
    public static boolean overdraw(Player player, ShinobiData data, ResourceLocation id, float cost) {
        if (data.getUsableChakra() < cost * LEAST || data.getChakra() <= 0) {
            return false;
        }
        long now = player.level().getGameTime();
        Asked asked = ASKED.get(player);
        if (asked == null || !asked.id.equals(id) || now - asked.at > TWICE) {
            ASKED.put(player, new Asked(id, now));
            player.displayClientMessage(Component.translatable("message.noirm.depletion.twice").withStyle(ChatFormatting.RED), true);
            return false;
        }
        ASKED.remove(player);
        data.tryConsumeChakra(data.getUsableChakra());
        data.setChakra(0);
        EMPTIED.put(player, true);
        player.displayClientMessage(Component.translatable("message.noirm.depletion.empty").withStyle(ChatFormatting.DARK_RED), true);
        return true;
    }

    /** Was the last refusal about asking twice (its message is on the screen already)? */
    public static boolean warned(Player player) {
        Asked asked = ASKED.get(player);
        return asked != null && asked.at == player.level().getGameTime();
    }

    public static void tick(Player player, ShinobiData data) {
        if (player.tickCount % 10 != 0) {
            return;
        }
        float share = data.getUsableChakra() / Math.max(1f, data.getMaxChakra());
        boolean empty = EMPTIED.containsKey(player);
        if (player.getAbilities().instabuild || !player.isAlive() || share >= SAFE) {
            EMPTIED.remove(player);
            return;
        }
        if (!empty) {
            return;
        }
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30, 1, false, false));
        if (player.tickCount % 20 == 0) {
            player.invulnerableTime = 0;
            player.hurt(new DamageSource(player.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(TYPE)), player.getMaxHealth() * PAYS);
        }
    }

    /** Something drained the last of it (a mode, a swarm): the same. */
    public static void drained(Player player) {
        EMPTIED.put(player, true);
    }
}
