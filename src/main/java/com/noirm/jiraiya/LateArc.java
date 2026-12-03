package com.noirm.jiraiya;

import com.noirm.entity.MasterNinja;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterRoaming;
import com.noirm.master.MasterWorld;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.List;

/**
 * The late arc's set-up, "The Tale of Jiraiya the Gallant" (wave "Jiraiya"; the owner: Pain comes later). The last
 * chapter ends with a choice (the {@code late_arc} choice step): <b>go with him</b> ({@code went}) or <b>stay</b>
 * ({@code stayed}). Either way he leaves for the rain village (the world's roaming stops: {@link MasterWorld#setAway}),
 * a last letter arrives {@link #LETTER_DAYS} days later, and the story stops at "To be continued". The flag stays in
 * his record for the next wave: {@code late_arc}, {@code late_day}, {@code late_letter}.
 */
public final class LateArc {
    public static final String FLAG = "late_arc", WENT = "went", STAYED = "stayed";
    public static final String AWAY = "rain_village";
    public static final int LETTER_DAYS = 2;

    private LateArc() {}

    public static String outcome(ApprenticeRecord rec) {
        return rec.flag(FLAG);
    }

    public static void onArcFinished(ServerPlayer player, ShinobiData data, ApprenticeRecord rec, String arc) {
        if (!"title_page".equals(arc) || outcome(rec).isEmpty()) {
            return;
        }
        depart(player, rec);
        data.markDirty();
    }

    /** He leaves for the rain village. */
    public static void depart(ServerPlayer player, ApprenticeRecord rec) {
        rec.setFlag("late_day", Apprentices.day(player.level()));
        Jiraiya.say(player, "late." + outcome(rec));
        MasterNinja body = MasterRoaming.body(player.serverLevel(), Jiraiya.ID);
        if (body != null) {
            MasterRoaming.leave(body);
        }
        MasterWorld.of(player.getServer()).setAway(Jiraiya.ID, AWAY);
        player.sendSystemMessage(Component.translatable("message.noirm.late_arc.left").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    public static void tick(ServerPlayer player, ShinobiData data, ApprenticeRecord rec) {
        if (outcome(rec).isEmpty() || !rec.flags.containsKey("late_day") || rec.flags.containsKey("late_letter")) {
            return;
        }
        if (Apprentices.day(player.level()) - rec.flagInt("late_day") < LETTER_DAYS) {
            return;
        }
        rec.setFlag("late_letter", 1);
        ToadLetters.send(player, List.of(Component.translatable("letter.noirm.jiraiya.rain." + outcome(rec) + ".1"),
                Component.translatable("letter.noirm.jiraiya.rain." + outcome(rec) + ".2")));
        toBeContinued(player);
        data.markDirty();
    }

    /** The screen title: "To be continued..." */
    public static void toBeContinued(ServerPlayer player) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(20, 100, 40));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("message.noirm.late_arc.tbc").withStyle(ChatFormatting.GOLD)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("message.noirm.late_arc.tbc_sub").withStyle(ChatFormatting.GRAY)));
        player.level().playSound(null, player.blockPosition(), SoundEvents.WEATHER_RAIN, SoundSource.AMBIENT, 1f, 0.7f);
    }

    /** {@code /noirm jiraiya return}: he comes back to his hot springs (the owner's escape hatch). */
    public static void comeBack(net.minecraft.server.MinecraftServer server) {
        MasterWorld.of(server).setAway(Jiraiya.ID, "");
    }
}
