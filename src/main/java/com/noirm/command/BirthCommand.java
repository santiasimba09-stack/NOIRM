package com.noirm.command;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.dna.Births;
import com.noirm.dna.DnaData;
import com.noirm.dna.Engineered;
import com.noirm.dna.Kama;
import com.noirm.dna.Samples;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * {@code /noirm birth} (docs/WAVE_GENETICS.md G1): look at and test every part of a birth. The owner asked for a
 * command for every detail.
 * <ul>
 *   <li>{@code /noirm birth} — your birth (a secret one shows as village-born, unless cheats are on)</li>
 *   <li>{@code /noirm birth list} — every birth with its share and rarity; {@code odds [count]} — roll that many and count</li>
 *   <li>{@code /noirm birth set <birth> [quality]} / {@code secret <birth> [quality]} — be born again (cheats)</li>
 *   <li>{@code /noirm birth reveal} / {@code hide [days]} / {@code quality <q>} / {@code mutation <id>} (cheats)</li>
 *   <li>{@code /noirm birth killswitch <fire|arm|remove>} (cheats)</li>
 *   <li>{@code /noirm birth dial <0-100>} — the engineered body's attack share; {@code heat <0-100>}, {@code shutdown} (cheats)</li>
 *   <li>{@code /noirm birth kama <0-100>} — the Kāma mark's spread (cheats); {@code kama wake} — the god wakes (cheats)</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class BirthCommand {
    private BirthCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("birth")
                .executes(ctx -> status(ctx.getSource()))
                .then(Commands.literal("list").executes(ctx -> list(ctx.getSource())))
                .then(Commands.literal("odds").executes(ctx -> odds(ctx.getSource(), 1000))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 100_000))
                                .executes(ctx -> odds(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "count")))))
                .then(Commands.literal("set").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(birthArg().executes(ctx -> set(ctx.getSource(), StringArgumentType.getString(ctx, "birth"), 1f, false))
                                .then(Commands.argument("quality", FloatArgumentType.floatArg(0.5f, 1f))
                                        .executes(ctx -> set(ctx.getSource(), StringArgumentType.getString(ctx, "birth"),
                                                FloatArgumentType.getFloat(ctx, "quality"), false)))))
                .then(Commands.literal("secret").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(birthArg().executes(ctx -> set(ctx.getSource(), StringArgumentType.getString(ctx, "birth"), 1f, true))
                                .then(Commands.argument("quality", FloatArgumentType.floatArg(0.5f, 1f))
                                        .executes(ctx -> set(ctx.getSource(), StringArgumentType.getString(ctx, "birth"),
                                                FloatArgumentType.getFloat(ctx, "quality"), true)))))
                .then(Commands.literal("reveal").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> reveal(ctx.getSource())))
                .then(Commands.literal("hide").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> hide(ctx.getSource(), 3f))
                        .then(Commands.argument("days", FloatArgumentType.floatArg(0f, 100f))
                                .executes(ctx -> hide(ctx.getSource(), FloatArgumentType.getFloat(ctx, "days")))))
                .then(Commands.literal("quality").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("quality", FloatArgumentType.floatArg(0.5f, 1f))
                                .executes(ctx -> quality(ctx.getSource(), FloatArgumentType.getFloat(ctx, "quality")))))
                .then(Commands.literal("mutation").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("mutation", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(Births.get("mutant").body().mutations().keySet(), b))
                                .executes(ctx -> mutation(ctx.getSource(), StringArgumentType.getString(ctx, "mutation")))))
                .then(Commands.literal("killswitch").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.literal("fire").executes(ctx -> killSwitch(ctx.getSource(), "fire")))
                        .then(Commands.literal("arm").executes(ctx -> killSwitch(ctx.getSource(), "arm")))
                        .then(Commands.literal("remove").executes(ctx -> killSwitch(ctx.getSource(), "remove"))))
                .then(Commands.literal("dial")
                        .then(Commands.argument("attack", IntegerArgumentType.integer(0, 100))
                                .executes(ctx -> dial(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "attack")))))
                .then(Commands.literal("heat").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("heat", IntegerArgumentType.integer(0, 100))
                                .executes(ctx -> heat(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "heat")))))
                .then(Commands.literal("shutdown").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> shutdown(ctx.getSource())))
                .then(Commands.literal("kama").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.literal("wake").executes(ctx -> kamaWake(ctx.getSource())))
                        .then(Commands.argument("spread", IntegerArgumentType.integer(0, 100))
                                .executes(ctx -> kama(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "spread")))))));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> birthArg() {
        return Commands.argument("birth", StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(Births.all().keySet(), b));
    }

    private static String pct(float f) {
        return String.format(Locale.ROOT, "%.1f%%", f * 100f);
    }

    static int status(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        DnaData dna = data.dna();
        boolean cheats = source.hasPermission(Cmd.CHEATS);
        MutableComponent text = Component.translatable("command.noirm.birth.header").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        text.append("\n ").append(Births.describe(data));
        String birth = Births.orVillage(dna.birth());
        long now = player.level().getGameTime();
        if (dna.birthSecret() && cheats) {
            text.append("\n ").append(Component.translatable("command.noirm.birth.secret", Component.translatable("birth.noirm." + birth),
                    String.format(Locale.ROOT, "%.1f", Math.max(0L, dna.revealAt() - now) / (float) Samples.DAY)).withStyle(ChatFormatting.DARK_PURPLE));
        }
        if (!dna.birthSecret() || cheats) {
            if (Births.get(birth).body().lab()) {
                text.append("\n ").append(Component.translatable("command.noirm.birth.quality", Math.round(dna.birthQuality() * 100),
                        Births.cloneStats(birth, dna.birthQuality())).withStyle(ChatFormatting.AQUA));
            }
            if (!dna.mutation().isEmpty()) {
                text.append("\n ").append(Component.translatable("command.noirm.birth.mutation",
                        Component.translatable("birth.noirm.mutation." + dna.mutation())).withStyle(ChatFormatting.GREEN));
            }
            if (dna.killSwitch()) {
                text.append("\n ").append(Component.translatable(dna.killSwitchUsed() ? "command.noirm.birth.kill_switch_used"
                        : "command.noirm.birth.kill_switch").withStyle(ChatFormatting.RED));
            }
            if (Births.body(data, Engineered.KIND)) {
                text.append("\n ").append(Component.translatable("command.noirm.birth.dial", Math.round(dna.dial() * 100),
                        Math.round((1f - dna.dial()) * 100), Math.round(dna.overheat())).withStyle(ChatFormatting.GRAY));
            }
            if (Births.body(data, Kama.KIND)) {
                text.append("\n ").append(Component.translatable("command.noirm.birth.kama", Math.round(dna.kama()),
                        Component.translatable("message.noirm.kama.stage_name." + Kama.stageKey(dna.kama()))).withStyle(ChatFormatting.DARK_PURPLE));
            }
        }
        source.sendSuccess(() -> text, false);
        return 1;
    }

    private static int list(CommandSourceStack source) {
        MutableComponent text = Component.translatable("command.noirm.birth.list").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        for (Map.Entry<String, Births.Birth> e : Births.all().entrySet()) {
            text.append("\n ").append(Component.translatable("command.noirm.birth.list_row",
                    Component.translatable("birth.noirm." + e.getKey()).withStyle(Births.colour(e.getValue().rarity())), e.getKey(),
                    pct(Births.share(e.getKey())), Component.translatable("creator.noirm.birth.rarity." + e.getValue().rarity()),
                    pct(e.getValue().story().secret())).withStyle(ChatFormatting.GRAY));
        }
        source.sendSuccess(() -> text, false);
        return Births.all().size();
    }

    private static int odds(CommandSourceStack source, int count) {
        RandomSource random = RandomSource.create();
        Map<String, Integer> seen = new TreeMap<>();
        for (int i = 0; i < count; i++) {
            seen.merge(Births.roll(random), 1, Integer::sum);
        }
        MutableComponent text = Component.translatable("command.noirm.birth.odds", count).withStyle(ChatFormatting.GOLD);
        seen.forEach((id, n) -> text.append("\n ").append(Component.translatable("command.noirm.birth.odds_row",
                Component.translatable("birth.noirm." + id), n, pct(n / (float) count)).withStyle(ChatFormatting.GRAY)));
        source.sendSuccess(() -> text, false);
        return seen.size();
    }

    private static int set(CommandSourceStack source, String id, float quality, boolean secret) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        if (!Births.exists(id)) {
            return Cmd.fail(source, "command.noirm.birth.unknown", id);
        }
        Births.apply(player, data, id, quality, secret, player.getRandom());
        return Cmd.ok(source, secret ? "command.noirm.birth.set_secret" : "command.noirm.birth.set", Component.translatable("birth.noirm." + id));
    }

    private static int reveal(CommandSourceStack source) throws CommandSyntaxException {
        if (!Births.reveal(Cmd.player(source), Cmd.data(source), "command")) {
            return Cmd.fail(source, "command.noirm.birth.not_secret");
        }
        return 1;
    }

    private static int hide(CommandSourceStack source, float days) throws CommandSyntaxException {
        Births.hide(Cmd.player(source), Cmd.data(source), days);
        return Cmd.ok(source, "command.noirm.birth.hidden", String.format(Locale.ROOT, "%.1f", days));
    }

    private static int quality(CommandSourceStack source, float quality) throws CommandSyntaxException {
        ShinobiData data = Cmd.data(source);
        data.dna().setBirth(data.dna().birth(), quality);
        data.markPowersDirty();
        return Cmd.ok(source, "command.noirm.birth.quality_set", Math.round(quality * 100));
    }

    private static int mutation(CommandSourceStack source, String id) throws CommandSyntaxException {
        ShinobiData data = Cmd.data(source);
        data.dna().setMutation(id);
        data.markPowersDirty();
        return Cmd.ok(source, "command.noirm.birth.mutation_set", Component.translatable("birth.noirm.mutation." + id));
    }

    private static int killSwitch(CommandSourceStack source, String what) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        switch (what) {
            case "fire" -> {
                return Births.fireKillSwitch(player, data) ? 1 : Cmd.fail(source, "command.noirm.birth.no_kill_switch");
            }
            case "arm" -> {
                data.dna().setKillSwitch(true, false);
                return Cmd.ok(source, "command.noirm.birth.kill_switch_armed");
            }
            default -> {
                return Births.removeKillSwitch(data) ? Cmd.ok(source, "command.noirm.birth.kill_switch_removed")
                        : Cmd.fail(source, "command.noirm.birth.no_kill_switch");
            }
        }
    }

    private static int dial(CommandSourceStack source, int attack) throws CommandSyntaxException {
        if (!Engineered.setDial(Cmd.player(source), Cmd.data(source), attack / 100f)) {
            return Cmd.fail(source, "command.noirm.birth.no_dial");
        }
        return Cmd.ok(source, "command.noirm.birth.dial_set", attack, 100 - attack);
    }

    private static int heat(CommandSourceStack source, int heat) throws CommandSyntaxException {
        Cmd.data(source).dna().setOverheat(heat);
        return Cmd.ok(source, "command.noirm.birth.heat_set", heat);
    }

    private static int shutdown(CommandSourceStack source) throws CommandSyntaxException {
        Engineered.shutdown(Cmd.player(source), Cmd.data(source));
        return 1;
    }

    private static int kama(CommandSourceStack source, int spread) throws CommandSyntaxException {
        ShinobiData data = Cmd.data(source);
        data.dna().setKama(spread);
        data.markPowersDirty();
        return Cmd.ok(source, "command.noirm.birth.kama_set", spread, Component.translatable("message.noirm.kama.stage_name." + Kama.stageKey(spread)));
    }

    private static int kamaWake(CommandSourceStack source) throws CommandSyntaxException {
        Kama.godWakes(Cmd.player(source), Cmd.data(source));
        return 1;
    }
}
