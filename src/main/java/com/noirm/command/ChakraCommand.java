package com.noirm.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.noirm.Noirm;
import com.noirm.chakra.ChakraColours;
import com.noirm.chakra.ChakraEvents;
import com.noirm.chakra.ChakraIdentity;
import com.noirm.chakra.ChakraLooks;
import com.noirm.clan.Nature;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiData;
import com.noirm.traits.Perks;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;
import java.util.List;

/**
 * {@code /noirm chakra} (docs/WAVE_UNIQUE_RUNS.md, wave 5): your chakra's texture, quality, colour, shade and nature
 * strengths; every texture and quality; a ninja's chakra (the one you look at); and with cheats every detail.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class ChakraCommand {
    private static final SuggestionProvider<CommandSourceStack> TEXTURES = (ctx, b) -> SharedSuggestionProvider.suggest(ChakraLooks.textures().keySet(), b);
    private static final SuggestionProvider<CommandSourceStack> QUALITIES = (ctx, b) -> SharedSuggestionProvider.suggest(ChakraLooks.qualities().keySet(), b);
    private static final SuggestionProvider<CommandSourceStack> COLOURS = (ctx, b) -> SharedSuggestionProvider.suggest(
            ChakraColours.NAMED.stream().map(ChakraColours.Named::name), b);
    private static final SuggestionProvider<CommandSourceStack> NATURES = (ctx, b) -> SharedSuggestionProvider.suggest(
            Arrays.stream(Nature.values()).map(Nature::getSerializedName), b);
    private static final List<String> STRENGTHS = List.of("weak", "normal", "strong");

    private ChakraCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> chakra = Commands.literal("chakra")
                .executes(ctx -> show(ctx.getSource()))
                .then(Commands.literal("list").executes(ctx -> list(ctx.getSource())))
                .then(Commands.literal("inspect").executes(ctx -> inspect(ctx.getSource())))
                .then(cheat("texture").then(Commands.argument("id", StringArgumentType.word()).suggests(TEXTURES)
                        .executes(ctx -> texture(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                .then(cheat("quality").then(Commands.argument("id", StringArgumentType.word()).suggests(QUALITIES)
                        .executes(ctx -> quality(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                .then(cheat("colour").then(Commands.argument("colour", StringArgumentType.word()).suggests(COLOURS)
                        .executes(ctx -> colour(ctx.getSource(), StringArgumentType.getString(ctx, "colour")))))
                .then(cheat("shade").then(Commands.argument("shade", IntegerArgumentType.integer(-100, 100))
                        .executes(ctx -> shade(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "shade")))))
                .then(cheat("strength").then(Commands.argument("nature", StringArgumentType.word()).suggests(NATURES)
                        .then(Commands.argument("strength", StringArgumentType.word()).suggests((ctx, b) -> SharedSuggestionProvider.suggest(STRENGTHS, b))
                                .executes(ctx -> strength(ctx.getSource(), StringArgumentType.getString(ctx, "nature"),
                                        StringArgumentType.getString(ctx, "strength"))))))
                .then(cheat("reroll").executes(ctx -> reroll(ctx.getSource())))
                .then(cheat("meet").executes(ctx -> meet(ctx.getSource())))
                .then(cheat("sense").executes(ctx -> sense(ctx.getSource())));
        event.getDispatcher().register(Commands.literal("noirm").then(chakra));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> cheat(String name) {
        return Commands.literal(name).requires(s -> s.hasPermission(Cmd.CHEATS));
    }

    // ---------------------------------------------------------------- reading

    private static int show(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        ChakraIdentity id = data.chakraIdentity();
        if (!id.rolled()) {
            source.sendFailure(Component.translatable("command.noirm.chakra.none"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.noirm.chakra.title").withStyle(ChatFormatting.GOLD), false);
        source.sendSuccess(() -> Component.literal(" ").append(ChakraIdentity.describe(id, ChakraIdentity.displayColor(data))), false);
        ChakraLooks.texture(id.texture()).ifPresent(t -> source.sendSuccess(() -> Component.translatable("command.noirm.chakra.texture_line",
                Component.translatable("chakra.noirm.texture." + id.texture()), Perks.inline(t.modifiers())).withStyle(ChatFormatting.GRAY), false));
        ChakraLooks.quality(id.quality()).ifPresent(q -> source.sendSuccess(() -> Component.translatable("command.noirm.chakra.quality_line",
                Component.translatable("chakra.noirm.quality." + id.quality()), Perks.inline(q.modifiers()),
                Component.translatable("chakra.noirm.quality." + id.bornQuality())).withStyle(ChatFormatting.GRAY), false));
        source.sendSuccess(() -> Component.translatable("command.noirm.chakra.shade_line", Math.round(id.shade()),
                Component.translatable(id.shade() <= -ChakraIdentity.TURN ? "chakra.noirm.shade.dark" : id.shade() >= ChakraIdentity.TURN
                        ? "chakra.noirm.shade.bright" : "chakra.noirm.shade.even")).withStyle(ChatFormatting.GRAY), false);
        source.sendSuccess(() -> Component.translatable("command.noirm.chakra.strengths_line", ChakraEvents.strengths(data)).withStyle(ChatFormatting.GRAY), false);
        source.sendSuccess(() -> Component.translatable("command.noirm.chakra.known_line", id.known().size()).withStyle(ChatFormatting.DARK_GRAY), false);
        return 1;
    }

    private static int list(CommandSourceStack source) {
        source.sendSuccess(() -> Component.translatable("command.noirm.chakra.textures").withStyle(ChatFormatting.GOLD), false);
        ChakraLooks.textures().forEach((id, t) -> source.sendSuccess(() -> Component.literal(" ◆ ")
                .append(Component.translatable("chakra.noirm.texture." + id).withStyle(t.rare() ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.WHITE))
                .append(Component.literal(t.rare() ? "  " + Math.round(t.chance() * 1000f) / 10f + "% · " : "  ").withStyle(ChatFormatting.DARK_GRAY))
                .append(t.rare() ? Component.translatable(ChakraColours.nameKey(t.colour())).withStyle(s -> s.withColor(t.colour())) : Component.empty())
                .append(Component.literal("  ")).append(Perks.inline(t.modifiers())), false));
        source.sendSuccess(() -> Component.translatable("command.noirm.chakra.qualities").withStyle(ChatFormatting.GOLD), false);
        ChakraLooks.qualities().forEach((id, q) -> source.sendSuccess(() -> Component.literal(" ◆ ")
                .append(Component.translatable("chakra.noirm.quality." + id)).append(Component.literal("  ")).append(Perks.inline(q.modifiers())), false));
        return ChakraLooks.textures().size();
    }

    /** The chakra of the ninja (or player) you look at. */
    private static int inspect(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        LivingEntity target = Cmd.lookedAt(player, SparringNinja.class, 24);
        if (target == null) {
            target = Cmd.lookedAt(player, Player.class, 24);
        }
        if (target == null || ChakraIdentity.of(target) == null) {
            source.sendFailure(Component.translatable("command.noirm.chakra.no_target"));
            return 0;
        }
        LivingEntity t = target;
        source.sendSuccess(() -> Component.translatable("command.noirm.chakra.inspect", t.getDisplayName(), ChakraIdentity.describe(t))
                .withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    // ---------------------------------------------------------------- cheats

    private static int texture(CommandSourceStack source, String id) throws CommandSyntaxException {
        ensure(source);
        ShinobiData data = Cmd.data(source);
        ChakraLooks.Texture t = ChakraLooks.texture(id).orElse(null);
        if (t == null) {
            source.sendFailure(Component.translatable("command.noirm.chakra.unknown", id));
            return 0;
        }
        data.chakraIdentity().setTexture(id);
        if (t.rare()) { // a rare texture brings its colour
            data.chakraIdentity().setColor(t.colour());
            data.identity().setChakraColor(t.colour());
        }
        return done(source, data);
    }

    private static int quality(CommandSourceStack source, String id) throws CommandSyntaxException {
        ensure(source);
        ShinobiData data = Cmd.data(source);
        if (ChakraLooks.quality(id).isEmpty()) {
            source.sendFailure(Component.translatable("command.noirm.chakra.unknown", id));
            return 0;
        }
        data.chakraIdentity().setQuality(id);
        return done(source, data);
    }

    private static int colour(CommandSourceStack source, String text) throws CommandSyntaxException {
        ensure(source);
        ShinobiData data = Cmd.data(source);
        int rgb = ChakraColours.parse(text);
        if (rgb < 0) {
            source.sendFailure(Component.translatable("command.noirm.chakra.bad_colour", text));
            return 0;
        }
        data.identity().setChakraColor(rgb == 0 ? 1 : rgb);
        data.chakraIdentity().setColor(0);
        return done(source, data);
    }

    private static int shade(CommandSourceStack source, int shade) throws CommandSyntaxException {
        ensure(source);
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        ChakraEvents.shift(player, data, shade - data.chakraIdentity().shade());
        return done(source, data);
    }

    private static int strength(CommandSourceStack source, String nature, String strength) throws CommandSyntaxException {
        ensure(source);
        ShinobiData data = Cmd.data(source);
        Nature n = Arrays.stream(Nature.values()).filter(x -> x.getSerializedName().equals(nature)).findFirst().orElse(null);
        int s = STRENGTHS.indexOf(strength) - 1;
        if (n == null || s < -1) {
            source.sendFailure(Component.translatable("command.noirm.chakra.unknown", nature + " " + strength));
            return 0;
        }
        data.chakraIdentity().setStrength(n, s);
        return done(source, data);
    }

    private static int reroll(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        ChakraIdentity.roll(player, data);
        ChakraEvents.tellIdentity(player, data);
        return 1;
    }

    /** Remember the ninja you look at, as if you had fought (to try sensing and recognition). */
    private static int meet(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        SparringNinja ninja = Cmd.lookedAt(player, SparringNinja.class, 24);
        if (ninja == null) {
            source.sendFailure(Component.translatable("command.noirm.chakra.no_target"));
            return 0;
        }
        ChakraEvents.meet(player, ninja);
        return Cmd.ok(source, "command.noirm.chakra.met", ninja.getDisplayName());
    }

    /** Runs a sensor's check now, whatever your sensing range (at least 32 blocks). */
    private static int sense(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        int told = ChakraEvents.sense(player, data, Math.max(32f, Perks.get(player, com.noirm.traits.Perk.SENSOR)));
        return Cmd.ok(source, "command.noirm.chakra.sensed", told);
    }

    /** A character without an identity yet rolls one first, so a cheat changes one part of a whole. */
    private static void ensure(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        if (!data.chakraIdentity().rolled()) {
            ChakraIdentity.roll(player, data);
        }
    }

    private static int done(CommandSourceStack source, ShinobiData data) {
        data.markDirty();
        data.markPowersDirty();
        return Cmd.ok(source, "command.noirm.chakra.set", ChakraIdentity.describe(data.chakraIdentity(), ChakraIdentity.displayColor(data)));
    }
}
