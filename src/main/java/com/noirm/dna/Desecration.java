package com.noirm.dna;

import com.noirm.ally.AllyMind;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.VillageMerchant;
import com.noirm.world.village.VillageResidents;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * Harvesting DNA is desecration (docs/WAVE_DNA.md). A village resident who sees it raises the alarm, and the
 * village stays hostile to you for {@link #HOSTILE_TICKS}: resident ninjas who see you attack, merchants won't
 * trade. Crew mates nearby lose respect (their personality scales it). The mark is kept through death.
 */
public final class Desecration {
    public static final String TAG = "noirm_desecrator_until";
    /** A resident this close who can see you is a witness. */
    public static final double WITNESS_RANGE = 24;
    /** How long villages stay hostile (one in-game day). */
    public static final long HOSTILE_TICKS = Samples.DAY;
    /** Resident ninjas this close who see a marked desecrator go for them. */
    public static final double HOSTILE_RANGE = 32;
    /** Respect crew mates lose (before personality) and how close they must be. */
    public static final float CREW_RESPECT = -8f;
    public static final double CREW_RANGE = 32;

    private Desecration() {}

    /** {@code player} harvested {@code body}: witnesses and crew react. Returns whether a villager saw it. */
    public static boolean committed(Player player, LivingEntity body) {
        List<LivingEntity> witnesses = player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(WITNESS_RANGE),
                e -> e != body && e.isAlive() && VillageResidents.isResident(e) && e.hasLineOfSight(player));
        boolean seen = !witnesses.isEmpty();
        if (seen) {
            mark(player);
            VillageResidents.raiseAlarm(witnesses.get(0), player);
            player.sendSystemMessage(Component.translatable("message.noirm.dna.witnessed").withStyle(ChatFormatting.RED));
        }
        for (SparringNinja ally : player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(CREW_RANGE),
                n -> n.isAlive() && player.getUUID().equals(n.leaderId()))) {
            AllyMind.respect(ally, CREW_RESPECT, "message.noirm.dna.crew_disgust");
        }
        return seen;
    }

    public static void mark(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putLong(TAG, player.level().getGameTime() + HOSTILE_TICKS);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    public static boolean marked(Player player) {
        return player.level().getGameTime() < player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getLong(TAG);
    }

    public static void clear(Player player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.remove(TAG);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    /** Every second: resident ninjas who see a marked desecrator go for them. */
    public static void tick(Player player) {
        if (!marked(player) || player.isCreative() || player.isSpectator()) {
            return;
        }
        for (SparringNinja ninja : player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(HOSTILE_RANGE),
                n -> n.isResident() && n.isAlive() && n.hasLineOfSight(player))) {
            LivingEntity current = ninja.getTarget();
            if (current == null || !current.isAlive()) {
                ninja.setTarget(player);
            }
        }
    }

    /** A marked desecrator can't trade. Returns whether {@code merchant} refused. */
    public static boolean refuses(Player player, VillageMerchant merchant) {
        if (!marked(player) || merchant.getTags().contains(BlackMarket.DEALER_TAG)) {
            return false; // the black market doesn't care
        }
        player.displayClientMessage(Component.translatable("message.noirm.dna.refused", merchant.getDisplayName()).withStyle(ChatFormatting.RED), false);
        return true;
    }
}
