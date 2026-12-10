package com.noirm.command;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.mind.MindData;
import com.noirm.mind.MindWays;
import com.noirm.mind.Mindscape;
import com.noirm.mind.Trial;
import com.noirm.player.ShinobiData;
import com.noirm.world.falls.FallsBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@code /noirm mind} commands (the mindscape, docs/WAVE_SCIENCE.md S2):
 * <ul>
 *   <li>{@code /noirm mind} — what you've won in your mind, what's open today, its gifts, how fast your door opens here</li>
 *   <li>{@code /noirm mind leave} — wake up (mid-trial it's a loss)</li>
 *   <li>{@code /noirm mind rumour} — a vague hint where the Falls of Truth are</li>
 *   <li>{@code /noirm mind enter [trial]}, {@code win}, {@code fail}, {@code reset}, {@code endure <s>},
 *       {@code flag <flag> <on>}, {@code won <trial> <on>}, {@code falls} — cheats, to test every part</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class MindCommand {
    public static final TagKey<net.minecraft.world.level.levelgen.structure.Structure> FALLS =
            TagKey.create(Registries.STRUCTURE, Noirm.id("falls_of_truth"));
    /** Command flag names → MindData flags. */
    static final Map<String, String> FLAGS = Map.of("accepted", MindData.ACCEPTED, "beast_control", MindData.BEAST_CONTROL,
            "kama_resolve", MindData.KAMA_RESOLVE, "curse_quiet", MindData.CURSE_QUIET, "cells_hold", MindData.CELLS_HOLD, "seal", MindData.SEAL);

    private MindCommand() {}

    private static List<String> trialIds() {
        return Arrays.stream(Trial.values()).map(Trial::id).toList();
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("mind")
                .executes(ctx -> status(ctx.getSource()))
                .then(Commands.literal("leave").executes(ctx -> leave(ctx.getSource())))
                .then(Commands.literal("rumour").executes(ctx -> rumour(ctx.getSource())))
                .then(Commands.literal("enter").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .executes(ctx -> enter(ctx.getSource(), null))
                        .then(Commands.argument("trial", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(trialIds(), b))
                                .executes(ctx -> enter(ctx.getSource(), StringArgumentType.getString(ctx, "trial")))))
                .then(Commands.literal("win").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> win(ctx.getSource())))
                .then(Commands.literal("fail").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> fail(ctx.getSource())))
                .then(Commands.literal("reset").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> reset(ctx.getSource())))
                .then(Commands.literal("endure").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("seconds", IntegerArgumentType.integer(0, 100000))
                                .executes(ctx -> endure(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "seconds")))))
                .then(Commands.literal("flag").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("flag", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(FLAGS.keySet(), b))
                                .then(Commands.argument("on", BoolArgumentType.bool())
                                        .executes(ctx -> flag(ctx.getSource(), StringArgumentType.getString(ctx, "flag"),
                                                BoolArgumentType.getBool(ctx, "on"))))))
                .then(Commands.literal("won").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("trial", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(trialIds(), b))
                                .then(Commands.argument("on", BoolArgumentType.bool())
                                        .executes(ctx -> won(ctx.getSource(), StringArgumentType.getString(ctx, "trial"),
                                                BoolArgumentType.getBool(ctx, "on"))))))
                .then(Commands.literal("falls").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> falls(ctx.getSource())))));
    }

    static int status(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        MutableComponent text = Component.translatable("command.noirm.mind.header").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD);
        long today = Mindscape.today(player.level());
        for (Trial t : Trial.values()) {
            if (!t.present(player)) {
                continue;
            }
            String state = MindData.won(player, t) ? "won" : Mindscape.available(player, t, today) ? "open"
                    : MindData.lastDay(player, t) >= today ? "tomorrow" : "locked";
            text.append("\n ").append(Component.translatable("command.noirm.mind.trial", Component.translatable(t.nameKey()),
                    Component.translatable("command.noirm.mind.state." + state), MindData.wins(player, t))
                    .withStyle(state.equals("won") ? ChatFormatting.GREEN : state.equals("open") ? ChatFormatting.AQUA : ChatFormatting.GRAY));
        }
        text.append("\n ").append(Component.translatable("command.noirm.mind.resist", Math.round(MindWays.genjutsuResist(player, data) * 100),
                MindData.endured(player)).withStyle(ChatFormatting.GRAY));
        List<String> gifts = FLAGS.entrySet().stream().filter(e -> MindData.flag(player, e.getValue())).map(Map.Entry::getKey).sorted().toList();
        if (!gifts.isEmpty()) {
            text.append("\n ").append(Component.translatable("command.noirm.mind.gifts", String.join(", ", gifts)).withStyle(ChatFormatting.GRAY));
        }
        boolean falls = MindWays.nearFalls(player.level(), player.blockPosition());
        text.append("\n ").append(Component.translatable(falls ? "command.noirm.mind.door_falls" : "command.noirm.mind.door",
                MindWays.doorSeconds(player, data, falls)).withStyle(ChatFormatting.GRAY));
        if (Mindscape.inSession(player)) {
            text.append("\n ").append(Component.translatable("command.noirm.mind.inside").withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        source.sendSuccess(() -> text, false);
        return 1;
    }

    static int leave(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (!Mindscape.inSession(player)) {
            return Cmd.fail(source, "command.noirm.mind.not_inside");
        }
        Mindscape.leave(player);
        return 1;
    }

    static int enter(CommandSourceStack source, String trialId) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        Trial trial = trialId == null ? null : Trial.byId(trialId);
        if (trialId != null && trial == null) {
            return Cmd.fail(source, "command.noirm.mind.unknown", trialId);
        }
        Mindscape.Result r = Mindscape.enter(player, trial);
        if (r != Mindscape.Result.OK) {
            return Cmd.fail(source, "command.noirm.mind.result." + r.name().toLowerCase(Locale.ROOT));
        }
        return 1;
    }

    static int win(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        Mindscape.Session s = Mindscape.session(player);
        if (s == null || s.trial() == null || s.over()) {
            return Cmd.fail(source, "command.noirm.mind.no_trial");
        }
        Mindscape.win(player);
        return 1;
    }

    static int fail(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        Mindscape.Session s = Mindscape.session(player);
        if (s == null || s.trial() == null || s.over()) {
            return Cmd.fail(source, "command.noirm.mind.no_trial");
        }
        Mindscape.fail(player, "left");
        return 1;
    }

    static int reset(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (Mindscape.inSession(player)) {
            Mindscape.finish(player);
        }
        MindData.clear(player);
        return Cmd.ok(source, "command.noirm.mind.reset");
    }

    static int endure(CommandSourceStack source, int seconds) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        MindData.setEndured(player, seconds);
        return Cmd.ok(source, "command.noirm.mind.endured", seconds, Math.round(MindWays.genjutsuResist(player, Cmd.data(source)) * 100));
    }

    static int flag(CommandSourceStack source, String name, boolean on) throws CommandSyntaxException {
        String key = FLAGS.get(name);
        if (key == null) {
            return Cmd.fail(source, "command.noirm.mind.unknown", name);
        }
        MindData.setFlag(Cmd.player(source), key, on);
        return Cmd.ok(source, "command.noirm.mind.flag", name, on ? "on" : "off");
    }

    static int won(CommandSourceStack source, String trialId, boolean on) throws CommandSyntaxException {
        Trial trial = Trial.byId(trialId);
        if (trial == null) {
            return Cmd.fail(source, "command.noirm.mind.unknown", trialId);
        }
        ServerPlayer player = Cmd.player(source);
        MindData.setWon(player, trial, on);
        MindData.setLastDay(player, trial, -1);
        return Cmd.ok(source, "command.noirm.mind.won_set", Component.translatable(trial.nameKey()), on ? "on" : "off");
    }

    static int falls(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        BlockPos origin = player.blockPosition();
        FallsBuilder.build(player.serverLevel(), FallsBuilder.fullBox(origin), origin, player.getRandom().nextLong(), true);
        BlockPos seat = FallsBuilder.seat(origin);
        player.teleportTo(seat.getX() + 0.5, seat.getY(), seat.getZ() + 0.5);
        return Cmd.ok(source, "command.noirm.mind.falls_built");
    }

    /** "They say the falls are far to the west, some 1,500 blocks away." */
    static int rumour(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        BlockPos found = player.serverLevel().findNearestMapStructure(FALLS, player.blockPosition(), 100, false);
        if (found == null) {
            return Cmd.fail(source, "command.noirm.mind.rumour_none");
        }
        double dx = found.getX() - player.getX(), dz = found.getZ() - player.getZ();
        int distance = (int) (Math.round(Math.sqrt(dx * dx + dz * dz) / 250.0) * 250);
        String[] dirs = {"east", "south_east", "south", "south_west", "west", "north_west", "north", "north_east"};
        int octant = Math.floorMod((int) Math.round(Math.atan2(dz, dx) / (Math.PI / 4)), 8);
        return Cmd.ok(source, "command.noirm.mind.rumour", Component.translatable("command.noirm.sage.dir." + dirs[octant]), Math.max(250, distance));
    }
}
