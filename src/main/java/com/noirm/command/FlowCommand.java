package com.noirm.command;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.noirm.Noirm;
import com.noirm.combat.CombatData;
import com.noirm.combat.CombatMove;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.combat.FlowStyle;
import com.noirm.combat.FlowSystem;
import com.noirm.combat.GarouMimic;
import com.noirm.combat.GarouMonster;
import com.noirm.combat.GarouStyle;
import com.noirm.combat.HeroHunt;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * The combat redesign's flow styles (docs/COMBAT_DESIGN.md "Flow styles").
 * <ul>
 *   <li>{@code /noirm flow} — your position, each position's deck, and how far each move is mastered</li>
 *   <li>{@code /noirm flow deck <position> <slot> <move>} — put one of the style's moves from that position on a button</li>
 *   <li>{@code /noirm flow hunger <0-100>} — set Garou's Hunger (cheats)</li>
 *   <li>{@code /noirm flow mastery <hits> <move>} — set how often you've landed a move (cheats)</li>
 *   <li>{@code /noirm flow learn <move>} — learn a move the Garou way (cheats)</li>
 *   <li>{@code /noirm flow hunt [stop|skip]} — start the Hero Hunt gauntlet (Garou fighters and his graduates; anyone with cheats), call it off, or clear a wave (skip: cheats)</li>
 *   <li>{@code /noirm flow book} — Garou's style book: learned moves, what sits on Mimic's buttons, fragments</li>
 *   <li>{@code /noirm flow mimic <slot> <move|auto>} — pin a learned move to one of Mimic's buttons</li>
 *   <li>{@code /noirm flow fragment <style|none>} — put a style's fragment on Mimic's last button</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class FlowCommand {
    static final List<String> SLOTS = List.of("light", "heavy", "third");

    private static final SuggestionProvider<CommandSourceStack> POSITIONS = (ctx, builder) -> {
        FlowStyle flow = FlowSystem.flowOf(ctx.getSource().getPlayerOrException());
        return SharedSuggestionProvider.suggest(flow == null ? List.of() : flow.positions().stream().map(FlowStyle.Position::id).toList(), builder);
    };
    private static final SuggestionProvider<CommandSourceStack> SLOT = (ctx, builder) -> SharedSuggestionProvider.suggest(SLOTS, builder);
    private static final SuggestionProvider<CommandSourceStack> MOVES = (ctx, builder) -> {
        ResourceLocation style = CombatSystem.styleFor(ctx.getSource().getPlayerOrException());
        String prefix = style.getPath() + "/";
        return SharedSuggestionProvider.suggest(CombatData.moveIds().stream()
                .filter(id -> id.getNamespace().equals(style.getNamespace()) && id.getPath().startsWith(prefix))
                .map(id -> id.getNamespace().equals(Noirm.MOD_ID) ? id.getPath() : id.toString()).sorted().toList(), builder);
    };

    private static final SuggestionProvider<CommandSourceStack> LEARNED = (ctx, builder) -> {
        ShinobiData data = Cmd.data(ctx.getSource());
        List<String> moves = new java.util.ArrayList<>(Cmd.shortIds(data.flow().learnedMoves().stream()
                .map(ResourceLocation::tryParse).filter(java.util.Objects::nonNull).toList()).toList());
        moves.add("auto");
        return SharedSuggestionProvider.suggest(moves, builder);
    };
    private static final SuggestionProvider<CommandSourceStack> FRAGMENTS = (ctx, builder) -> {
        ShinobiData data = Cmd.data(ctx.getSource());
        List<String> styles = new java.util.ArrayList<>(Cmd.shortIds(data.flow().fragments().keySet().stream()
                .map(ResourceLocation::tryParse).filter(java.util.Objects::nonNull).toList()).toList());
        styles.add("none");
        return SharedSuggestionProvider.suggest(styles, builder);
    };

    private FlowCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm")
                .then(Commands.literal("flow")
                        .executes(ctx -> show(ctx.getSource()))
                        .then(Commands.literal("deck")
                                .then(Commands.argument("position", StringArgumentType.word()).suggests(POSITIONS)
                                        .then(Commands.argument("slot", StringArgumentType.word()).suggests(SLOT)
                                                .then(Commands.argument("move", StringArgumentType.greedyString()).suggests(MOVES)
                                                        .executes(ctx -> deck(ctx.getSource(), StringArgumentType.getString(ctx, "position"),
                                                                StringArgumentType.getString(ctx, "slot"), StringArgumentType.getString(ctx, "move")))))))
                        .then(Commands.literal("hunger").requires(s -> s.hasPermission(Cmd.CHEATS))
                                .then(Commands.argument("value", FloatArgumentType.floatArg(0f, GarouStyle.HUNGER_MAX))
                                        .executes(ctx -> hunger(ctx.getSource(), FloatArgumentType.getFloat(ctx, "value")))))
                        .then(Commands.literal("water").requires(s -> s.hasPermission(Cmd.CHEATS))
                                .then(Commands.argument("value", FloatArgumentType.floatArg(0f, com.noirm.combat.WaterStreamStyle.FLOW_MAX))
                                        .executes(ctx -> water(ctx.getSource(), FloatArgumentType.getFloat(ctx, "value")))))
                        .then(Commands.literal("mastery").requires(s -> s.hasPermission(Cmd.CHEATS))
                                .then(Commands.argument("hits", IntegerArgumentType.integer(0, 100_000))
                                        .then(Commands.argument("move", StringArgumentType.greedyString()).suggests(MOVES)
                                                .executes(ctx -> mastery(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "hits"),
                                                        StringArgumentType.getString(ctx, "move"))))))
                        .then(Commands.literal("hunt")
                                .executes(ctx -> hunt(ctx.getSource()))
                                .then(Commands.literal("stop").executes(ctx -> huntStop(ctx.getSource())))
                                .then(Commands.literal("skip").requires(s -> s.hasPermission(Cmd.CHEATS))
                                        .executes(ctx -> huntSkip(ctx.getSource()))))
                        .then(Commands.literal("book").executes(ctx -> book(ctx.getSource())))
                        .then(Commands.literal("mimic")
                                .then(Commands.argument("slot", StringArgumentType.word()).suggests(SLOT)
                                        .then(Commands.argument("move", StringArgumentType.greedyString()).suggests(LEARNED)
                                                .executes(ctx -> mimic(ctx.getSource(), StringArgumentType.getString(ctx, "slot"),
                                                        StringArgumentType.getString(ctx, "move"))))))
                        .then(Commands.literal("fragment")
                                .then(Commands.argument("style", StringArgumentType.greedyString()).suggests(FRAGMENTS)
                                        .executes(ctx -> fragment(ctx.getSource(), StringArgumentType.getString(ctx, "style")))))
                        .then(Commands.literal("learn").requires(s -> s.hasPermission(Cmd.CHEATS))
                                .then(Commands.argument("move", StringArgumentType.greedyString())
                                        .executes(ctx -> learn(ctx.getSource(), StringArgumentType.getString(ctx, "move")))))));
    }

    static int show(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        FlowStyle flow = FlowSystem.flowOf(player);
        if (flow == null) {
            return Cmd.fail(source, "command.noirm.flow.none");
        }
        CombatState state = CombatStates.get(player);
        FlowStyle.Position here = FlowSystem.position(player, state, flow);
        MutableComponent text = Component.translatable("command.noirm.flow.here", position(here.id()), state.flowString(), flow.stringLength())
                .withStyle(ChatFormatting.GOLD);
        for (FlowStyle.Position p : flow.positions()) {
            text.append("\n").append(position(p.id()).withStyle(p == here ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
            for (String slot : SLOTS) {
                ResourceLocation id = FlowSystem.deckMove(player, flow, p, slot);
                if (id != null) {
                    text.append(Component.literal("  " + slot + ": ").withStyle(ChatFormatting.DARK_GRAY))
                            .append(GarouStyle.moveName(id).copy().withStyle(ChatFormatting.WHITE))
                            .append(Component.literal(" ★" + FlowSystem.mastery(player, id)).withStyle(ChatFormatting.DARK_GRAY));
                }
            }
        }
        if (!flow.resource().isEmpty() && state.fightIfPresent() != null) {
            text.append("\n").append(Component.translatable("command.noirm.flow.resource",
                    Component.translatable("flow.noirm.resource." + flow.resource()), Math.round(FlowSystem.hooks(player).resource(state))));
        }
        source.sendSuccess(() -> text, false);
        return 1;
    }

    static int deck(CommandSourceStack source, String position, String slot, String moveText) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        FlowStyle flow = FlowSystem.flowOf(player);
        if (flow == null) {
            return Cmd.fail(source, "command.noirm.flow.none");
        }
        if (flow.positions().stream().noneMatch(p -> p.id().equals(position)) || !SLOTS.contains(slot)) {
            return Cmd.fail(source, "command.noirm.flow.bad_slot", position, slot);
        }
        ResourceLocation id = Cmd.id(moveText);
        CombatMove move = id == null ? null : CombatData.move(id);
        ResourceLocation style = CombatSystem.styleFor(player);
        if (move == null || !FlowSystem.deckable(style, id) || move.flow().map(f -> !f.from().equals(position)).orElse(true)) {
            return Cmd.fail(source, "command.noirm.flow.bad_move", moveText, position(position));
        }
        data.flow().setDeckMove(style.toString(), position, slot, id.toString());
        data.markDirty();
        return Cmd.ok(source, "command.noirm.flow.deck", GarouStyle.moveName(id), position(position), slot);
    }

    static int hunger(CommandSourceStack source, float value) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (!GarouStyle.isGarou(player)) {
            return Cmd.fail(source, "command.noirm.flow.not_garou");
        }
        GarouMonster.setHunger(player, value);
        return Cmd.ok(source, "command.noirm.flow.hunger", Math.round(value));
    }

    /** Fills Water Stream's Flow bar (100 readies the Rock Smashing Fist for someone who knows it). */
    static int water(CommandSourceStack source, float value) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (!com.noirm.combat.WaterStreamStyle.isWaterStream(player)) {
            return Cmd.fail(source, "command.noirm.flow.not_water_stream");
        }
        com.noirm.combat.WaterStreamStyle.setFlow(player, value);
        return Cmd.ok(source, "command.noirm.flow.water", Math.round(value));
    }

    static int mastery(CommandSourceStack source, int hits, String moveText) throws CommandSyntaxException {
        ResourceLocation id = Cmd.id(moveText);
        if (id == null || CombatData.move(id) == null) {
            return Cmd.fail(source, "command.noirm.flow.no_move", moveText);
        }
        ShinobiData data = Cmd.data(source);
        data.flow().setHits(id.toString(), hits);
        data.markDirty();
        return Cmd.ok(source, "command.noirm.flow.mastery", GarouStyle.moveName(id), hits, FlowSystem.masteryLevel(hits));
    }

    static int learn(CommandSourceStack source, String moveText) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (!GarouStyle.isGarou(player)) {
            return Cmd.fail(source, "command.noirm.flow.not_garou");
        }
        ResourceLocation id = Cmd.id(moveText);
        if (id == null || CombatData.move(id) == null) {
            return Cmd.fail(source, "command.noirm.flow.no_move", moveText);
        }
        GarouMimic.learn(player, CombatStates.get(player), id);
        Cmd.data(source).markDirty();
        return 1;
    }

    /** Garou's style book (GA27): every learned move with its practice, Mimic's three buttons, and the fragments. */
    static int book(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (!GarouStyle.isGarou(player)) {
            return Cmd.fail(source, "command.noirm.flow.not_garou");
        }
        com.noirm.combat.FlowBook book = Cmd.data(source).flow();
        MutableComponent text = Component.translatable("command.noirm.flow.book", book.learnedMoves().size(),
                com.noirm.combat.FlowBook.MAX_LEARNED).withStyle(ChatFormatting.DARK_RED);
        for (String m : book.learnedMoves()) {
            ResourceLocation id = ResourceLocation.tryParse(m);
            if (id == null) {
                continue;
            }
            int practice = book.practice(m);
            boolean mastered = practice >= GarouStyle.PRACTICE_MASTERED;
            text.append("\n  ").append(GarouStyle.moveName(id).copy().withStyle(mastered ? ChatFormatting.RED : ChatFormatting.WHITE))
                    .append(Component.literal(" " + Math.min(practice, GarouStyle.PRACTICE_MASTERED) + "/" + GarouStyle.PRACTICE_MASTERED)
                            .withStyle(ChatFormatting.DARK_GRAY));
        }
        List<ResourceLocation> slots = GarouMimic.mimicMoves(player, CombatStates.getIfPresent(player));
        text.append("\n").append(Component.translatable("command.noirm.flow.book_mimic").withStyle(ChatFormatting.GRAY));
        for (int i = 0; i < SLOTS.size(); i++) {
            ResourceLocation id = i < slots.size() ? slots.get(i) : null;
            boolean pinned = !book.mimicPin(i).isEmpty() && id != null && id.toString().equals(book.mimicPin(i));
            text.append("\n  " + SLOTS.get(i) + ": ").append(id == null
                    ? Component.translatable("command.noirm.flow.book_empty").withStyle(ChatFormatting.DARK_GRAY)
                    : GarouStyle.moveName(id).copy().withStyle(ChatFormatting.WHITE));
            if (pinned) {
                text.append(Component.literal(" ").append(Component.translatable("command.noirm.flow.book_pinned")).withStyle(ChatFormatting.GRAY));
            }
        }
        if (!book.fragments().isEmpty()) {
            text.append("\n").append(Component.translatable("command.noirm.flow.book_fragments").withStyle(ChatFormatting.GRAY));
            book.fragments().forEach((style, move) -> {
                ResourceLocation id = ResourceLocation.tryParse(move);
                ResourceLocation styleId = ResourceLocation.tryParse(style);
                if (id == null || styleId == null) {
                    return;
                }
                boolean on = style.equals(book.equippedFragment());
                text.append("\n  ").append(Component.translatable("style.noirm." + styleId.getPath()).withStyle(ChatFormatting.GRAY))
                        .append(": ").append(GarouStyle.moveName(id).copy().withStyle(on ? ChatFormatting.GOLD : ChatFormatting.WHITE));
                if (on) {
                    text.append(Component.literal(" ✦").withStyle(ChatFormatting.GOLD));
                }
            });
        }
        source.sendSuccess(() -> text, false);
        return 1;
    }

    /** Pins a learned move to a Mimic button, or "auto" to let the newest learned move take it again. */
    static int mimic(CommandSourceStack source, String slot, String moveText) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (!GarouStyle.isGarou(player)) {
            return Cmd.fail(source, "command.noirm.flow.not_garou");
        }
        int index = SLOTS.indexOf(slot);
        if (index < 0) {
            return Cmd.fail(source, "command.noirm.flow.bad_slot", position("mimic"), slot);
        }
        ShinobiData data = Cmd.data(source);
        if (moveText.trim().equalsIgnoreCase("auto")) {
            data.flow().pinMimic(index, "", GarouStyle.MIMIC_SLOTS);
            data.markDirty();
            return Cmd.ok(source, "command.noirm.flow.mimic_auto", slot);
        }
        ResourceLocation id = Cmd.id(moveText);
        if (id == null || CombatData.move(id) == null || !data.flow().pinMimic(index, id.toString(), GarouStyle.MIMIC_SLOTS)) {
            return Cmd.fail(source, "command.noirm.flow.not_learned", moveText);
        }
        data.markDirty();
        return Cmd.ok(source, "command.noirm.flow.mimic", GarouStyle.moveName(id), slot);
    }

    /** Puts the fragment kept from {@code style} on Mimic's last button, or takes it off with "none". */
    static int fragment(CommandSourceStack source, String styleText) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (!GarouStyle.isGarou(player)) {
            return Cmd.fail(source, "command.noirm.flow.not_garou");
        }
        ShinobiData data = Cmd.data(source);
        if (styleText.trim().equalsIgnoreCase("none")) {
            data.flow().equipFragment("");
            data.markDirty();
            return Cmd.ok(source, "command.noirm.flow.fragment_off");
        }
        ResourceLocation style = Cmd.id(styleText);
        if (style == null || !data.flow().equipFragment(style.toString())) {
            return Cmd.fail(source, "command.noirm.flow.no_fragment", styleText);
        }
        data.markDirty();
        ResourceLocation move = ResourceLocation.tryParse(data.flow().fragment(style.toString()));
        return Cmd.ok(source, "command.noirm.flow.fragment", move == null ? Component.literal("?") : GarouStyle.moveName(move));
    }

    static int hunt(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (HeroHunt.hunt(player) != null) {
            return Cmd.fail(source, "command.noirm.flow.hunt_running");
        }
        // the heroes hunt the Garou way only: a Garou fighter, or someone who has beaten Garou (cheats: anyone)
        boolean garou = GarouStyle.isGarou(player) || Cmd.data(source).masters().passed(HeroHunt.MASTER.toString());
        if (!garou && !source.hasPermission(Cmd.CHEATS)) {
            return Cmd.fail(source, "command.noirm.flow.hunt_not_garou");
        }
        long wait = HeroHunt.cooldownLeft(player);
        if (wait > 0 && !source.hasPermission(Cmd.CHEATS)) {
            return Cmd.fail(source, "command.noirm.flow.hunt_cooldown", (wait + 19) / 20);
        }
        return HeroHunt.start(player) == null ? Cmd.fail(source, "command.noirm.flow.hunt_running")
                : Cmd.ok(source, "command.noirm.flow.hunt", HeroHunt.WAVES);
    }

    static int huntStop(CommandSourceStack source) throws CommandSyntaxException {
        return HeroHunt.stop(Cmd.player(source)) ? 1 : Cmd.fail(source, "command.noirm.flow.no_hunt");
    }

    static int huntSkip(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (HeroHunt.hunt(player) == null) {
            return Cmd.fail(source, "command.noirm.flow.no_hunt");
        }
        int wave = HeroHunt.skipWave(player);
        return wave < 0 ? 1 : Cmd.ok(source, "command.noirm.flow.hunt_skip", wave + 1);
    }

    private static MutableComponent position(String id) {
        return Component.translatable("flow.noirm.position." + id);
    }
}
