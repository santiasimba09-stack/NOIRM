package com.noirm.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.entity.MasterNinja;
import com.noirm.jiraiya.HotSprings;
import com.noirm.jiraiya.ImpressTest;
import com.noirm.jiraiya.Jiraiya;
import com.noirm.jiraiya.JiraiyaNovel;
import com.noirm.jiraiya.LateArc;
import com.noirm.jiraiya.ToadLetters;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterRoaming;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** {@code /noirm jiraiya} (wave "Jiraiya", cheats): try his scenes without waiting for them. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class JiraiyaCommand {
    private JiraiyaCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("jiraiya").requires(s -> s.hasPermission(Cmd.CHEATS))
                .then(Commands.literal("letter").executes(ctx -> letter(ctx.getSource())))
                .then(Commands.literal("novel").executes(ctx -> novel(ctx.getSource())))
                .then(Commands.literal("impress").then(Commands.argument("act", IntegerArgumentType.integer(1, 3))
                        .executes(ctx -> impress(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "act")))))
                .then(Commands.literal("return").executes(ctx -> comeBack(ctx.getSource())))
                .then(Commands.literal("peep").executes(ctx -> peep(ctx.getSource())))));
    }

    private static ApprenticeRecord rec(CommandSourceStack source) throws CommandSyntaxException {
        return Apprentices.record(Cmd.data(source), Jiraiya.ID);
    }

    private static int letter(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ToadLetters.send(player, ToadLetters.compose(player, rec(source), true));
        return 1;
    }

    private static int novel(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        Jiraiya.give(player, JiraiyaNovel.book(player, rec(source), false));
        return 1;
    }

    private static int impress(CommandSourceStack source, int act) throws CommandSyntaxException {
        ApprenticeRecord rec = rec(source);
        rec.setFlag(ImpressTest.FLAG, act);
        rec.flags.remove(ImpressTest.FAIL_DAY);
        if (act == 3) {
            Jiraiya.give(Cmd.player(source), new net.minecraft.world.item.ItemStack(com.noirm.jiraiya.JiraiyaItems.RESEARCH_NOTEBOOK.get()));
        }
        Cmd.data(source).markDirty();
        return Cmd.ok(source, "command.noirm.jiraiya.impress", act);
    }

    private static int comeBack(CommandSourceStack source) throws CommandSyntaxException {
        LateArc.comeBack(source.getServer());
        return Cmd.ok(source, "command.noirm.jiraiya.returned");
    }

    private static int peep(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        MasterNinja jiraiya = MasterRoaming.body(player.serverLevel(), Jiraiya.ID);
        if (jiraiya == null) {
            return Cmd.fail(source, "command.noirm.jiraiya.not_here");
        }
        HotSprings.caughtPeeping(player, jiraiya);
        return 1;
    }
}
