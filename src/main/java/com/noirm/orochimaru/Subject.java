package com.noirm.orochimaru;

import com.noirm.dna.Desecration;
import com.noirm.dna.Samples;
import com.noirm.downed.Carry;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.SparringNinja;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Chapter 8, "Fear": he asks you to bring him a captured rogue (docs/WAVE_OROCHIMARU.md). Beat one, carry them to him
 * (the carry system) and talk: they're taken into a cell beside him, quiet and still. Then the choice step:
 * <ul>
 *   <li><b>hand over</b>: the cell door closes and you hear nothing more. Hatred +{@link #HATRED}, the Leaf hears of it
 *   (villages hostile for a day, heat +{@link #HEAT} fading over {@link #HEAT_DAYS} days), and he gives you a sample
 *   of their blood;</li>
 *   <li><b>free them</b>: you open the cell; they run, and thank you. He's amused; Kabuto's trust +1.</li>
 * </ul>
 * Never shown, only implied: PG, inside the existing gore settings.
 */
public final class Subject {
    public static final String UUID_FLAG = "subject_uuid", CLAN_FLAG = "subject_clan", HEAT_AT = "subject_heat_at";
    public static final String TAG = "noirm_oro_subject";
    public static final float HATRED = 12f, HEAT = 8f;
    public static final int HEAT_DAYS = 3;

    private Subject() {}

    /** On a talk at the subject step: a carried rogue goes into the cell; otherwise a hint. */
    static void talk(ServerPlayer player, MasterNinja master, ApprenticeRecord rec) {
        Carry.Carrying c = Carry.ofCarrier(player);
        if (c == null || !(c.body instanceof SparringNinja ninja) || player.getUUID().equals(ninja.leaderId())) {
            Orochimaru.say(player, "subject_hint");
            return;
        }
        take(player, master, rec, ninja);
        Carry.drop(c, player.serverLevel(), false);
        cell(master, ninja);
    }

    /** {@code ninja} becomes his subject (tests call this directly). */
    public static void take(ServerPlayer player, MasterNinja master, ApprenticeRecord rec, SparringNinja ninja) {
        rec.setFlag(UUID_FLAG, ninja.getUUID());
        rec.setFlag(CLAN_FLAG, ninja.clanId() == null ? "" : ninja.clanId());
        ninja.addTag(TAG);
        ninja.setPersistenceRequired();
        Orochimaru.say(player, "subject_taken");
        Apprentices.progress(player, "subject", 1f);
        Orochimaru.dirty(player);
    }

    private static void cell(MasterNinja master, SparringNinja ninja) {
        if (master == null) {
            return;
        }
        Vec3 at = master.position().add(master.getLookAngle().multiply(1, 0, 1).normalize().scale(-2));
        ninja.teleportTo(at.x, master.getY(), at.z);
        ninja.setNoAi(true);
        ninja.setTarget(null);
    }

    static Entity find(ServerLevel level, ApprenticeRecord rec) {
        try {
            return rec.flags.containsKey(UUID_FLAG) ? level.getEntity(UUID.fromString(rec.flag(UUID_FLAG))) : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** The choice (before the framework records it). */
    static void decide(ServerPlayer player, ShinobiData data, ApprenticeRecord rec, String option) {
        ServerLevel level = player.serverLevel();
        Entity subject = find(level, rec);
        if ("hand_over".equals(option)) {
            if (subject != null) {
                level.sendParticles(ParticleTypes.LARGE_SMOKE, subject.getX(), subject.getY() + 1, subject.getZ(), 20, 0.3, 0.6, 0.3, 0.01);
                subject.discard();
            }
            level.playSound(null, player.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.HOSTILE, 1.2f, 0.6f);
            level.playSound(null, player.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.HOSTILE, 1f, 0.5f);
            CurseMark.addHatred(player, HATRED);
            rec.setFlag(HEAT_AT, level.getGameTime());
            Desecration.mark(player);
            String clan = rec.flag(CLAN_FLAG);
            if (!clan.isEmpty()) {
                Orochimaru.give(player, Samples.create(clan, 0.8f, level.getGameTime()));
            }
            if (!CurseMark.variant(rec).isEmpty() && rec.flagInt(CurseMark.LEVEL) < 2) {
                rec.setFlag(CurseMark.LEVEL, 2); // the Mark advances
            }
            player.sendSystemMessage(Component.translatable("message.noirm.orochimaru.handed_over").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        } else {
            if (subject instanceof SparringNinja ninja) {
                ninja.setNoAi(false);
                ninja.removeTag(TAG);
                ninja.setTarget(null);
                level.sendParticles(ParticleTypes.POOF, ninja.getX(), ninja.getY() + 1, ninja.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
                player.sendSystemMessage(Component.translatable("message.noirm.orochimaru.freed", ninja.getName()).withStyle(ChatFormatting.GREEN));
                ninja.discard(); // they're gone into the night
            }
            rec.setFlag("disobeyed", 1);
            Kabuto.addTrust(player, rec, "freed");
        }
        rec.flags.remove(UUID_FLAG);
        data.markDirty();
    }

    /** Heat from a handed-over subject, fading over {@link #HEAT_DAYS} days. */
    static float heat(Player player, ApprenticeRecord rec) {
        if (!rec.flags.containsKey(HEAT_AT)) {
            return 0f;
        }
        long since = player.level().getGameTime() - Long.parseLong(rec.flag(HEAT_AT));
        return Math.max(0f, HEAT * (1f - since / (HEAT_DAYS * 24000f)));
    }
}
