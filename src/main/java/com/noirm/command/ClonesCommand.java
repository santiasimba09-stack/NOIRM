package com.noirm.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.clone.CloneJob;
import com.noirm.clone.CloneOrders;
import com.noirm.clone.ClonePackets;
import com.noirm.entity.ShadowClone;
import com.noirm.player.ShinobiData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;
import java.util.List;

/** {@code /noirm clones}: the page of your shadow clones; {@code job} tells all of them what to do, {@code back} calls them back. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class ClonesCommand {
    private ClonesCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("clones")
                .executes(ctx -> {
                    ClonePackets.show(Cmd.player(ctx.getSource()), true);
                    return 1;
                })
                .then(Commands.literal("back").executes(ClonesCommand::back))
                .then(Commands.literal("job").then(Commands.argument("job", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Arrays.stream(CloneJob.values()).map(CloneJob::key), b))
                        .executes(ctx -> job(ctx, StringArgumentType.getString(ctx, "job"), ""))
                        .then(Commands.argument("about", StringArgumentType.greedyString())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(about(ctx), b))
                                .executes(ctx -> job(ctx, StringArgumentType.getString(ctx, "job"), StringArgumentType.getString(ctx, "about"))))))));
    }

    private static List<String> about(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ShinobiData data = Cmd.data(ctx.getSource());
        return switch (CloneJob.byKey(StringArgumentType.getString(ctx, "job"))) {
            case JUTSU -> CloneOrders.practisable(data);
            case NATURE -> CloneOrders.learnable(data).stream().map(n -> n.getSerializedName()).toList();
            default -> List.of();
        };
    }

    private static int back(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        List<ShadowClone> clones = CloneOrders.of(Cmd.player(ctx.getSource()));
        clones.forEach(ShadowClone::dispel);
        return clones.isEmpty() ? Cmd.fail(ctx.getSource(), "message.noirm.clone.no_clone") : clones.size();
    }

    private static int job(CommandContext<CommandSourceStack> ctx, String job, String about) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(ctx.getSource());
        List<ShadowClone> clones = CloneOrders.of(player);
        if (clones.isEmpty()) {
            return Cmd.fail(ctx.getSource(), "message.noirm.clone.no_clone");
        }
        CloneJob.Order order = new CloneJob.Order(CloneJob.byKey(job), about);
        if (!CloneOrders.can(Cmd.data(ctx.getSource()), order)) {
            return Cmd.fail(ctx.getSource(), "clone.noirm.job." + order.job().key() + ".cant");
        }
        CloneOrders.give(player, clones, order);
        return Cmd.ok(ctx.getSource(), "command.noirm.clones.job", clones.size(), order.label());
    }
}
