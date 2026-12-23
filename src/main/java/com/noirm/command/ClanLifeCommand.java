package com.noirm.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.clanlife.Arrests;
import com.noirm.clanlife.ClanDeeds;
import com.noirm.clanlife.ClanGrounds;
import com.noirm.clanlife.Massacre;
import com.noirm.clanlife.WarFanStory;
import com.noirm.world.village.ClanCompounds;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * {@code /noirm clanlife}: the clan quarters near you and what they remember · with cheats: go to a spot, take a step of
 * the war fan's story, call the night, sit in the cell, or leave an empty quarter behind.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class ClanLifeCommand {
    private static final int RANGE = 1200;
    private static final String[] CLANS = {ClanGrounds.UCHIHA, ClanGrounds.HYUGA, ClanGrounds.SHRINE};

    private ClanLifeCommand() {}

    @SubscribeEvent
    public static void registerClanLife(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("clanlife").executes(ctx -> show(ctx.getSource()));
        for (String clan : CLANS) {
            root.then(Commands.literal("visit").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.literal(clan)
                    .executes(ctx -> visit(ctx.getSource(), clan, clan.equals(ClanGrounds.SHRINE) ? "shrine" : "gate"))
                    .then(Commands.argument("spot", StringArgumentType.word())
                            .suggests((ctx, b) -> {
                                ClanGrounds.Grounds g = near(ctx.getSource(), clan);
                                return SharedSuggestionProvider.suggest(g == null ? List.of() : g.spots().keySet(), b);
                            })
                            .executes(ctx -> visit(ctx.getSource(), clan, StringArgumentType.getString(ctx, "spot"))))));
        }
        for (int i = 0; i < CLANS.length; i++) {
            int style = i;
            root.then(Commands.literal("build").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.literal(CLANS[i]).executes(ctx -> {
                ClanCompounds.raise(ctx.getSource().getLevel(), BlockPos.containing(ctx.getSource().getPosition()), style);
                return Cmd.ok(ctx.getSource(), "command.noirm.clanlife.built", Component.translatable("command.noirm.clanlife." + CLANS[style]));
            })));
        }
        root.then(Commands.literal("fan").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.argument("step", IntegerArgumentType.integer(0, 4)).executes(ctx -> {
            ServerPlayer player = Cmd.player(ctx.getSource());
            int step = IntegerArgumentType.getInteger(ctx, "step");
            WarFanStory.setStage(player, step);
            return Cmd.ok(ctx.getSource(), "command.noirm.clanlife.fan", step);
        })));
        root.then(Commands.literal("jail").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> {
            ClanGrounds.Grounds g = near(ctx.getSource(), ClanGrounds.UCHIHA);
            return g != null && Arrests.jail(Cmd.player(ctx.getSource()), g) ? 1 : Cmd.fail(ctx.getSource(), "command.noirm.clanlife.none");
        }));
        for (String what : new String[] {"signs", "tonight", "over", "undo"}) {
            root.then(Commands.literal("massacre").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.literal(what).executes(ctx -> {
                ClanGrounds.Grounds g = near(ctx.getSource(), ClanGrounds.UCHIHA);
                if (g == null) {
                    return Cmd.fail(ctx.getSource(), "command.noirm.clanlife.none");
                }
                Massacre.force(ctx.getSource().getLevel(), g, what);
                return Cmd.ok(ctx.getSource(), "command.noirm.clanlife.massacre." + what);
            })));
        }
        event.getDispatcher().register(Commands.literal("noirm").then(root));
    }

    private static ClanGrounds.Grounds near(CommandSourceStack source, String clan) {
        return ClanGrounds.of(source.getLevel()).nearest(clan, BlockPos.containing(source.getPosition()), RANGE);
    }

    private static int show(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        int found = 0;
        for (ClanGrounds.Grounds g : ClanGrounds.of(source.getLevel()).all()) {
            if (g.near(player.blockPosition(), RANGE)) {
                found++;
                source.sendSuccess(() -> Component.translatable("command.noirm.clanlife.one", Component.translatable("command.noirm.clanlife." + g.clan), g.centre.getX(), g.centre.getZ(),
                        Component.translatable(g.gone() ? "command.noirm.clanlife.gone" : "command.noirm.clanlife.lived_in")), false);
            }
        }
        if (found == 0) {
            return Cmd.fail(source, "command.noirm.clanlife.none");
        }
        source.sendSuccess(() -> Component.translatable("command.noirm.clanlife.you", ClanDeeds.of(player).getInt("Arrests"), WarFanStory.stage(player)), false);
        return found;
    }

    private static int visit(CommandSourceStack source, String clan, String spot) throws CommandSyntaxException {
        ClanGrounds.Grounds g = near(source, clan);
        BlockPos at = g == null ? null : g.spot(spot);
        if (at == null) {
            return Cmd.fail(source, "command.noirm.clanlife.none");
        }
        ServerPlayer player = Cmd.player(source);
        player.teleportTo(source.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, player.getYRot(), player.getXRot());
        return Cmd.ok(source, "command.noirm.clanlife.visit", spot);
    }
}
