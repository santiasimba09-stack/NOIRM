package com.noirm.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.orochimaru.CurseMark;
import com.noirm.orochimaru.DarkBargain;
import com.noirm.orochimaru.EdoTensei;
import com.noirm.orochimaru.Hideouts;
import com.noirm.orochimaru.Kabuto;
import com.noirm.orochimaru.MindFight;
import com.noirm.orochimaru.Orochimaru;
import com.noirm.orochimaru.SoundFour;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** {@code /noirm orochimaru} (wave "Orochimaru", cheats): try his scenes without waiting for them. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class OrochimaruCommand {
    private OrochimaruCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("orochimaru").requires(s -> s.hasPermission(Cmd.CHEATS))
                .then(Commands.literal("mark").then(Commands.argument("variant", StringArgumentType.word())
                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(new String[]{"heaven", "earth"}, b))
                        .then(Commands.argument("level", IntegerArgumentType.integer(1, 2))
                                .executes(ctx -> mark(ctx.getSource(), StringArgumentType.getString(ctx, "variant"), IntegerArgumentType.getInteger(ctx, "level"))))))
                .then(Commands.literal("unmark").executes(ctx -> unmark(ctx.getSource())))
                .then(Commands.literal("takeover").executes(ctx -> takeover(ctx.getSource())))
                .then(Commands.literal("seal").executes(ctx -> seal(ctx.getSource())))
                .then(Commands.literal("fever").executes(ctx -> fever(ctx.getSource())))
                .then(Commands.literal("hideout").executes(ctx -> hideout(ctx.getSource())))
                .then(Commands.literal("mindfight").executes(ctx -> mindfight(ctx.getSource())))
                .then(Commands.literal("edo").executes(ctx -> edo(ctx.getSource())))
                .then(Commands.literal("kabuto").executes(ctx -> kabuto(ctx.getSource())))
                .then(Commands.literal("soundfour").executes(ctx -> soundFour(ctx.getSource())))));
    }

    private static ApprenticeRecord rec(CommandSourceStack source) throws CommandSyntaxException {
        return Apprentices.record(Cmd.data(source), Orochimaru.ID);
    }

    private static int mark(CommandSourceStack source, String variant, int level) throws CommandSyntaxException {
        if (!variant.equals("heaven") && !variant.equals("earth")) {
            return Cmd.fail(source, "command.noirm.orochimaru.variant");
        }
        CurseMark.give(Cmd.player(source), variant, level);
        return Cmd.ok(source, "command.noirm.orochimaru.marked", variant, level);
    }

    private static int unmark(CommandSourceStack source) throws CommandSyntaxException {
        CurseMark.remove(Cmd.player(source));
        return Cmd.ok(source, "command.noirm.orochimaru.unmarked");
    }

    private static int takeover(CommandSourceStack source) throws CommandSyntaxException {
        if (!CurseMark.marked(Cmd.player(source))) {
            return Cmd.fail(source, "command.noirm.orochimaru.no_mark");
        }
        CurseMark.takeover(Cmd.player(source));
        return 1;
    }

    private static int seal(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ApprenticeRecord rec = rec(source);
        if (CurseMark.level(rec) == 0) {
            return Cmd.fail(source, "command.noirm.orochimaru.no_mark");
        }
        rec.setFlag(CurseMark.SEALED_UNTIL, player.level().getGameTime() + CurseMark.SEAL_DAYS * 24000L);
        Cmd.data(source).markDirty();
        return Cmd.ok(source, "command.noirm.orochimaru.sealed");
    }

    private static int fever(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ApprenticeRecord rec = rec(source);
        if (rec.flag(CurseMark.VARIANT).isEmpty()) {
            rec.setFlag(CurseMark.VARIANT, "heaven");
        }
        rec.setFlag(CurseMark.LEVEL, 0);
        DarkBargain.startFever(player, null);
        return 1;
    }

    private static int hideout(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        Hideouts.buildNow(player.serverLevel(), player.blockPosition());
        return Cmd.ok(source, "command.noirm.orochimaru.hideout");
    }

    private static int mindfight(CommandSourceStack source) throws CommandSyntaxException {
        MindFight.start(Cmd.player(source), rec(source));
        return 1;
    }

    private static int edo(CommandSourceStack source) throws CommandSyntaxException {
        ApprenticeRecord rec = rec(source);
        rec.flags.remove(EdoTensei.LAST);
        Cmd.data(source).markDirty();
        return Cmd.ok(source, "command.noirm.orochimaru.edo", EdoTensei.remembered(rec).size());
    }

    private static int kabuto(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        Kabuto.spawn(player.serverLevel(), player.position().add(player.getLookAngle().multiply(2, 0, 2)));
        return 1;
    }

    private static int soundFour(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        Vec3 at = player.position().add(player.getLookAngle().multiply(6, 0, 6));
        SoundFour.spawn(player.serverLevel(), at);
        return 1;
    }
}
