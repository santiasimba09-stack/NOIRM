package com.noirm.command;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.run.RunCatalog;
import com.noirm.run.RunEvents;
import com.noirm.run.RunOdds;
import com.noirm.run.RunPackets;
import com.noirm.run.RunPreset;
import com.noirm.run.RunSettings;
import com.noirm.run.RunSettings.Category;
import com.noirm.run.RunSettings.Part;
import com.noirm.run.RunSettings.Rule;
import com.noirm.run.RunSettings.Tier;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * {@code /noirm run} (docs/WAVE_UNIQUE_RUNS.md): see the world's run settings, your run card, the share code and the
 * odds tables; with cheats, set every one of them (each change makes the settings Custom unless it's a preset).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RunCommand {
    private RunCommand() {}

    private static <E extends Enum<E>> List<String> keys(E[] values) {
        return Arrays.stream(values).map(e -> e.name().toLowerCase(java.util.Locale.ROOT)).toList();
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> run = Commands.literal("run")
                .executes(ctx -> show(ctx.getSource()))
                .then(Commands.literal("card").executes(ctx -> card(ctx.getSource())))
                .then(Commands.literal("code").executes(ctx -> code(ctx.getSource())))
                .then(Commands.literal("odds")
                        .then(Commands.argument("category", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(keys(Category.values()), b))
                                .executes(ctx -> odds(ctx.getSource(), StringArgumentType.getString(ctx, "category")))))
                .then(cheat("preset").then(Commands.argument("preset", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(keys(RunPreset.values()), b))
                        .executes(ctx -> preset(ctx.getSource(), StringArgumentType.getString(ctx, "preset")))))
                .then(cheat("rolls").then(Commands.argument("part", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(keys(Part.values()), b))
                        .then(Commands.argument("count", IntegerArgumentType.integer(0, RunSettings.MAX_ROLLS))
                                .executes(ctx -> rolls(ctx.getSource(), StringArgumentType.getString(ctx, "part"),
                                        IntegerArgumentType.getInteger(ctx, "count"))))))
                .then(cheat("shared").then(Commands.argument("count", IntegerArgumentType.integer(0, RunSettings.MAX_ROLLS))
                        .executes(ctx -> set(ctx.getSource(), s -> s.setShared(IntegerArgumentType.getInteger(ctx, "count"))))))
                .then(cheat("tier").then(Commands.argument("category", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(keys(Category.values()), b))
                        .then(Commands.argument("tier", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(keys(Tier.values()), b))
                                .then(Commands.argument("mult", FloatArgumentType.floatArg(0f, RunSettings.MAX_MULT))
                                        .executes(ctx -> tier(ctx.getSource(), StringArgumentType.getString(ctx, "category"),
                                                StringArgumentType.getString(ctx, "tier"), FloatArgumentType.getFloat(ctx, "mult")))))))
                .then(cheat("item").then(Commands.argument("category", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(keys(Category.values()), b))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((ctx, b) -> {
                                    Category c = RunSettings.byKey(Category.class, StringArgumentType.getString(ctx, "category"), null);
                                    return SharedSuggestionProvider.suggest(c == null ? List.of()
                                            : RunCatalog.serverItems(c).stream().map(RunOdds.Item::id).toList(), b);
                                })
                                .then(Commands.argument("mult", FloatArgumentType.floatArg(0f, RunSettings.MAX_MULT))
                                        .executes(ctx -> item(ctx.getSource(), StringArgumentType.getString(ctx, "category"),
                                                StringArgumentType.getString(ctx, "id"), FloatArgumentType.getFloat(ctx, "mult")))))))
                .then(cheat("canonshare")
                        .then(Commands.literal("data").executes(ctx -> set(ctx.getSource(), s -> s.setCanonShare(-1f))))
                        .then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                                .executes(ctx -> set(ctx.getSource(), s -> s.setCanonShare(IntegerArgumentType.getInteger(ctx, "percent") / 100f)))))
                .then(cheat("jinchuriki").then(Commands.argument("percent", FloatArgumentType.floatArg(0f, 100f))
                        .executes(ctx -> set(ctx.getSource(), s -> s.setJinchuriki(FloatArgumentType.getFloat(ctx, "percent") / 100f)))))
                .then(cheat("kekkei").then(Commands.argument("mult", FloatArgumentType.floatArg(0f, RunSettings.MAX_MULT))
                        .executes(ctx -> set(ctx.getSource(), s -> s.setKekkei(FloatArgumentType.getFloat(ctx, "mult"))))))
                .then(cheat("eyes").then(Commands.argument("mult", FloatArgumentType.floatArg(0f, RunSettings.MAX_MULT))
                        .executes(ctx -> set(ctx.getSource(), s -> s.setEyes(FloatArgumentType.getFloat(ctx, "mult"))))))
                .then(cheat("rule").then(Commands.argument("rule", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(keys(Rule.values()), b))
                        .then(Commands.argument("on", BoolArgumentType.bool())
                                .executes(ctx -> rule(ctx.getSource(), StringArgumentType.getString(ctx, "rule"),
                                        BoolArgumentType.getBool(ctx, "on"))))))
                .then(cheat("quirk").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                        .executes(ctx -> set(ctx.getSource(), s -> s.setQuirkChance(IntegerArgumentType.getInteger(ctx, "percent") / 100f)))))
                .then(cheat("gifts").then(Commands.argument("count", IntegerArgumentType.integer(1, RunSettings.MAX_GIFTS))
                        .executes(ctx -> set(ctx.getSource(), s -> s.setGifts(IntegerArgumentType.getInteger(ctx, "count"))))))
                .then(cheat("flaws").then(Commands.argument("count", IntegerArgumentType.integer(0, RunSettings.MAX_FLAWS))
                        .executes(ctx -> set(ctx.getSource(), s -> s.setFlaws(IntegerArgumentType.getInteger(ctx, "count"))))))
                .then(cheat("hidden").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                        .executes(ctx -> set(ctx.getSource(), s -> s.setHidden(IntegerArgumentType.getInteger(ctx, "percent") / 100f)))))
                .then(cheat("pity").then(Commands.argument("on", BoolArgumentType.bool())
                        .executes(ctx -> set(ctx.getSource(), s -> s.setPity(BoolArgumentType.getBool(ctx, "on"))))))
                .then(choice("canon", RunSettings.CanonLevel.values(), RunSettings.CanonLevel.class, RunSettings::setCanon))
                .then(choice("era", RunSettings.Era.values(), RunSettings.Era.class, (s, era) -> s.setEra(era)))
                .then(choice("storyteller", RunSettings.Storyteller.values(), RunSettings.Storyteller.class, RunSettings::setStoryteller))
                .then(cheat("load").then(Commands.argument("code", StringArgumentType.greedyString())
                        .executes(ctx -> load(ctx.getSource(), StringArgumentType.getString(ctx, "code")))));
        event.getDispatcher().register(Commands.literal("noirm").then(run));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> cheat(String name) {
        return Commands.literal(name).requires(s -> s.hasPermission(Cmd.CHEATS));
    }

    private static <E extends Enum<E>> LiteralArgumentBuilder<CommandSourceStack> choice(String name, E[] values, Class<E> type,
                                                                                         BiConsumer<RunSettings, E> setter) {
        return cheat(name).then(Commands.argument("value", StringArgumentType.word())
                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(keys(values), b))
                .executes(ctx -> {
                    E value = RunSettings.byKey(type, StringArgumentType.getString(ctx, "value"), null);
                    if (value == null) {
                        ctx.getSource().sendFailure(Component.translatable("command.noirm.run.unknown", StringArgumentType.getString(ctx, "value")));
                        return 0;
                    }
                    int r = set(ctx.getSource(), s -> setter.accept(s, value));
                    if (value instanceof RunSettings.Era era && era.techAge() != null) {
                        com.noirm.science.TechAge.set(ctx.getSource().getServer(), era.techAge()); // the era decides the tech age
                    }
                    return r;
                }));
    }

    // ---------------------------------------------------------------- reading

    private static int show(CommandSourceStack source) {
        RunSettings s = RunSettings.current();
        source.sendSuccess(() -> Component.translatable("command.noirm.run.title").withStyle(ChatFormatting.GOLD), false);
        source.sendSuccess(s::summary, false);
        source.sendSuccess(() -> Component.translatable("command.noirm.run.rolls", s.rolls(Part.CLAN), s.rolls(Part.GIFTS),
                s.rolls(Part.ORIGIN), s.rolls(Part.BIRTH), s.shared(),
                Component.translatable(s.pity() ? "command.noirm.run.on" : "command.noirm.run.off")), false);
        MutableComponent tiers = Component.translatable("command.noirm.run.tiers");
        for (Category c : Category.values()) {
            tiers.append("\n  ").append(Component.translatable("run.noirm.category." + c.key())).append(":");
            for (Tier t : Tier.values()) {
                tiers.append(" ").append(Component.translatable("run.noirm.tier." + t.key()).withStyle(st -> st.withColor(t.colour & 0xFFFFFF)))
                        .append(" ×" + trim(s.tier(c, t)));
            }
        }
        source.sendSuccess(() -> tiers, false);
        source.sendSuccess(() -> Component.translatable("command.noirm.run.special", RunOdds.percent(RunOdds.canonShare(s,
                com.noirm.clan.ClanOdds.get().canonShare())), RunOdds.percent(com.noirm.run.RunRules.bornJinchurikiChance()),
                trim(s.kekkei()), trim(s.eyes()), Math.round(s.quirkChance() * 100f)), false);
        source.sendSuccess(() -> Component.translatable("command.noirm.run.gifts", s.gifts(), s.flaws(),
                Math.round(s.hidden() * 100f)), false); // gifts and flaws (wave 3)
        if (!s.items().isEmpty()) {
            MutableComponent items = Component.translatable("command.noirm.run.items");
            s.items().forEach((k, v) -> items.append(" " + k + " ×" + trim(v)));
            source.sendSuccess(() -> items, false);
        }
        if (s.quirk() != null) {
            source.sendSuccess(() -> Component.translatable("command.noirm.run.quirk",
                    Component.translatable("run.noirm.rule." + s.quirk().key())).withStyle(ChatFormatting.GOLD), false);
        }
        if (s.legacy()) {
            source.sendSuccess(() -> Component.translatable("command.noirm.run.legacy").withStyle(ChatFormatting.GRAY), false);
        }
        if (source.getEntity() instanceof ServerPlayer player) {
            com.noirm.player.ShinobiCapability.get(player).ifPresent(d -> {
                var c = d.creator();
                if (c.mode() != com.noirm.creator.CreatorData.Mode.NONE) {
                    source.sendSuccess(() -> Component.translatable("command.noirm.run.pools", c.own(Part.CLAN), c.own(Part.GIFTS),
                            c.own(Part.ORIGIN), c.own(Part.BIRTH), c.sharedLeft(), c.misses(Part.CLAN), c.misses(Part.GIFTS),
                            c.misses(Part.ORIGIN), c.misses(Part.BIRTH)), false);
                }
            });
        }
        return 1;
    }

    private static int card(CommandSourceStack source) throws CommandSyntaxException {
        RunPackets.openCard(source.getPlayerOrException());
        return 1;
    }

    private static int code(CommandSourceStack source) {
        String code = RunSettings.current().toCode(String.valueOf(source.getServer().getWorldData().worldGenOptions().seed()));
        source.sendSuccess(() -> Component.translatable("command.noirm.run.code", Component.literal(code).withStyle(st -> st
                .withColor(ChatFormatting.AQUA).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, code))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("chat.copy.click"))))), false);
        return 1;
    }

    private static int odds(CommandSourceStack source, String key) {
        Category c = RunSettings.byKey(Category.class, key, null);
        if (c == null) {
            source.sendFailure(Component.translatable("command.noirm.run.unknown", key));
            return 0;
        }
        List<RunOdds.Row> rows = new java.util.ArrayList<>(RunCatalog.server().table(RunSettings.current(), c));
        rows.sort((a, b) -> Float.compare(b.share(), a.share()));
        source.sendSuccess(() -> Component.translatable("command.noirm.run.odds", Component.translatable("run.noirm.category." + c.key()))
                .withStyle(ChatFormatting.GOLD), false);
        for (RunOdds.Row row : rows) {
            source.sendSuccess(() -> Component.literal("  " + row.id() + " ").append(Component.translatable("run.noirm.tier." + row.tier().key())
                    .withStyle(st -> st.withColor(row.tier().colour & 0xFFFFFF))).append(Component.literal("  " + RunOdds.percent(row.share())
                    + " (1 in " + RunOdds.oneIn(row.share()) + ")" + (Math.abs(row.factor() - 1f) > 1e-3f ? "  ×" + trim(row.factor()) : ""))
                    .withStyle(ChatFormatting.GRAY)), false);
        }
        return rows.size();
    }

    // ---------------------------------------------------------------- setting (cheats)

    private static int set(CommandSourceStack source, java.util.function.Consumer<RunSettings> change) {
        RunSettings s = RunSettings.current().copy();
        change.accept(s);
        RunEvents.changed(source.getServer(), s);
        source.sendSuccess(() -> Component.translatable("command.noirm.run.set", s.summary()), true);
        return 1;
    }

    private static <E extends Enum<E>> E parse(CommandSourceStack source, Class<E> type, String key) {
        E e = RunSettings.byKey(type, key, null);
        if (e == null) {
            source.sendFailure(Component.translatable("command.noirm.run.unknown", key));
        }
        return e;
    }

    private static int preset(CommandSourceStack source, String key) {
        RunPreset preset = parse(source, RunPreset.class, key);
        if (preset == null) {
            return 0;
        }
        return set(source, s -> {
            RunSettings.Rule quirk = s.quirk();
            preset.apply(s);
            if (quirk != null) {
                s.setRule(quirk, true); // the world's own quirk stays
            }
        });
    }

    private static int rolls(CommandSourceStack source, String key, int count) {
        Part part = parse(source, Part.class, key);
        return part == null ? 0 : set(source, s -> s.setRolls(part, count));
    }

    private static int tier(CommandSourceStack source, String category, String tierKey, float mult) {
        Category c = parse(source, Category.class, category);
        Tier t = c == null ? null : parse(source, Tier.class, tierKey);
        return t == null ? 0 : set(source, s -> s.setTier(c, t, mult));
    }

    private static int item(CommandSourceStack source, String category, String id, float mult) {
        Category c = parse(source, Category.class, category);
        if (c == null) {
            return 0;
        }
        if (RunCatalog.serverItems(c).stream().noneMatch(i -> i.id().equals(id))) {
            source.sendFailure(Component.translatable("command.noirm.run.unknown", id));
            return 0;
        }
        return set(source, s -> s.setItem(c, id, mult));
    }

    private static int rule(CommandSourceStack source, String key, boolean on) {
        Rule rule = parse(source, Rule.class, key);
        return rule == null ? 0 : set(source, s -> s.setRule(rule, on));
    }

    private static int load(CommandSourceStack source, String code) {
        RunSettings.Decoded decoded = RunSettings.fromCode(code);
        if (decoded == null) {
            source.sendFailure(Component.translatable("command.noirm.run.bad_code"));
            return 0;
        }
        RunEvents.changed(source.getServer(), decoded.settings());
        source.sendSuccess(() -> Component.translatable("command.noirm.run.set", decoded.settings().summary()), true);
        return 1;
    }

    static String trim(float f) {
        return Math.abs(f - Math.round(f)) < 1e-3f ? String.valueOf(Math.round(f)) : String.format(java.util.Locale.ROOT, "%.2f", f)
                .replaceAll("0+$", "");
    }
}
