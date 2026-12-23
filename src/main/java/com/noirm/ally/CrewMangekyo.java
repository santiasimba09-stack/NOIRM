package com.noirm.ally;

import com.noirm.Noirm;
import com.noirm.dojutsu.EyeData;
import com.noirm.dojutsu.Mangekyo;
import com.noirm.dojutsu.MangekyoNpcs;
import com.noirm.dojutsu.MangekyoPattern;
import com.noirm.dojutsu.Susanoo;
import com.noirm.entity.SparringNinja;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * A crew mate's Mangekyō, by the rules yours has (docs/WAVE_MANGEKYO.md): born Uchiha with three tomoe, they open it when
 * you or a crew mate they are devoted to you with dies in front of them, or, rarely, at the edge of their own death.
 * Their eyes strain with every use, darken, and go blind; another's Mangekyō ({@link CrewEyes}) makes them Eternal.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class CrewMangekyo {
    /** Brought to the edge of death with three tomoe and full devotion: the chance it opens there. */
    public static final float EDGE_CHANCE = 0.12f;
    public static final float EDGE_HEALTH = 0.12f;
    /** At which strain their leader hears of it. */
    private static final float[] TOLD = {60f, 85f, Mangekyo.MAX_STRAIN};

    private CrewMangekyo() {}

    public static boolean canAwaken(SparringNinja ally) {
        return ally.leaderId() != null && ally.isAlive() && ally.activeSharinganStage() >= EyeData.MAX_STAGE && !MangekyoNpcs.hasMangekyo(ally)
                && ally.respect() >= Mangekyo.BOND_RESPECT && !ally.allyState().eyeImplanted() && CrewEyes.bornUchiha(ally);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void death(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (!dead.level().isClientSide()) {
            saw(dead, event.getSource().getEntity() instanceof LivingEntity killer ? killer : null);
        }
    }

    /** {@code dead} fell: whoever of their crew saw it and was ready for it opens their eyes. Returns how many did. */
    public static int saw(LivingEntity dead, LivingEntity killer) {
        UUID side = dead instanceof Player player ? player.getUUID() : dead instanceof SparringNinja mate ? mate.leaderId() : null;
        if (side == null) {
            return 0;
        }
        int opened = 0;
        for (SparringNinja ally : dead.level().getEntitiesOfClass(SparringNinja.class, dead.getBoundingBox().inflate(Mangekyo.LOSS_RANGE),
                n -> n != dead && n != killer && side.equals(n.leaderId()) && canAwaken(n) && n.hasLineOfSight(dead))) {
            awaken(ally, dead);
            opened++;
        }
        return opened;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hurt(LivingDamageEvent event) {
        if (event.getEntity() instanceof SparringNinja ally && ally.leaderId() != null && !ally.level().isClientSide() && event.getAmount() > 0) {
            float left = ally.getHealth() - event.getAmount();
            if (left > 0 && left <= ally.getMaxHealth() * EDGE_HEALTH && canAwaken(ally) && ally.getRandom().nextFloat() < EDGE_CHANCE) {
                awaken(ally, ally);
            }
        }
    }

    /** Opens {@code ally}'s Mangekyō over {@code lost} (themselves: at the edge of their own death). */
    public static void awaken(SparringNinja ally, LivingEntity lost) {
        MangekyoNpcs.makeMangekyo(ally, ally.getRandom(), MangekyoPattern.roll(ally.getRandom()),
                lost == ally ? Mangekyo.Route.RESOLVE : lost instanceof Player ? Mangekyo.Route.PLAYER : Mangekyo.Route.BOND);
        ally.level().playSound(null, ally.getX(), ally.getY(), ally.getZ(), NoirmSounds.SHARINGAN.get(), SoundSource.NEUTRAL, 1f, 0.71f);
        ally.level().playSound(null, ally.getX(), ally.getY(), ally.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.NEUTRAL, 1.2f, 0.7f);
        if (ally.level() instanceof ServerLevel level) {
            Vfx.flash(level, ally.getEyePosition(), new Vfx.Palette(0xFFD0D0, 0xC00010, 0x100000, 0x8A0010), 1.4f);
            Vfx.burst(level, Vfx.ring(0xB00010, 4f, 18), ally.position().add(0, 0.05, 0), 1, 0, 0);
            Vfx.radial(level, Vfx.smoke(0x0A0005, 0.8f, 30), ally.position().add(0, 1, 0), 18, 0.22);
        }
        tell(ally, "message.noirm.crew_eye.mangekyo_opens." + (lost == ally ? "edge" : "loss"),
                lost == ally ? Component.empty() : lost.getDisplayName());
    }

    /** One use of their eyes. */
    public static void strain(SparringNinja ally, float amount) {
        if (!MangekyoNpcs.hasMangekyo(ally) || MangekyoNpcs.isEternal(ally) || amount <= 0) {
            return;
        }
        float before = MangekyoNpcs.strain(ally);
        MangekyoNpcs.setStrain(ally, before + amount * (MangekyoNpcs.isImplanted(ally) ? Mangekyo.TRANSPLANT_STRAIN : 1f));
        float after = MangekyoNpcs.strain(ally);
        for (int i = TOLD.length - 1; i >= 0; i--) {
            if (before < TOLD[i] && after >= TOLD[i]) {
                tell(ally, "message.noirm.crew_eye.strain." + (i + 1), Component.empty());
                break;
            }
        }
        if (MangekyoNpcs.isBlind(ally)) {
            Susanoo.dismiss(ally);
        }
    }

    private static void tell(SparringNinja ally, String key, Component about) {
        Player leader = ally.leaderId() == null ? null : ally.level().getPlayerByUUID(ally.leaderId());
        if (leader != null) {
            leader.sendSystemMessage(Component.translatable(key, ally.getDisplayName(), about).withStyle(ChatFormatting.DARK_RED));
        }
    }
}
