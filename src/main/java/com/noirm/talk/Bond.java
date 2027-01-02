package com.noirm.talk;

import com.noirm.config.NoirmConfig;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterData;
import com.noirm.master.MasterDefinition;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/** How close a master is to a player. The four with a whole apprenticeship keep it in their record; the others in what they remember, by the same steps. */
public final class Bond {
    private Bond() {}

    public static float of(ShinobiData data, ResourceLocation master) {
        if (Apprentices.isCanon(MasterData.get(master))) {
            var rec = data.masters().apprenticeIfAny(master.toString());
            return rec == null ? 0f : rec.bond;
        }
        TalkData.Memory m = data.talk().ifKnown(master.getPath());
        return m == null ? 0f : m.liking;
    }

    public static int tier(ShinobiData data, ResourceLocation master) {
        return Apprentices.tier(of(data, master));
    }

    /** Warmer or colder. Nobody is a pupil before they passed the test. */
    public static void add(Player player, ShinobiData data, ResourceLocation master, float amount) {
        MasterDefinition def = MasterData.get(master);
        if (def == null || amount == 0f) {
            return;
        }
        if (Apprentices.isCanon(def)) {
            Apprentices.addBond(player, data, master, amount);
            return;
        }
        TalkData.Memory m = data.talk().of(master.getPath());
        int before = Apprentices.tier(m.liking);
        float cap = data.masters().passed(master.toString()) ? Float.MAX_VALUE : Apprentices.TIERS[Apprentices.STUDENT] - 0.01f;
        m.liking = Math.max(0f, Math.min(cap, m.liking + amount * (amount > 0 ? NoirmConfig.f(NoirmConfig.MASTER_BOND_SPEED) : 1f)));
        int after = Apprentices.tier(m.liking);
        if (after > before) {
            player.displayClientMessage(Component.translatable("apprentice.noirm.tier_up", Component.translatable(def.name()), Apprentices.tierName(after)).withStyle(ChatFormatting.LIGHT_PURPLE), true);
            player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 0.9f);
        }
        data.markDirty();
    }
}
