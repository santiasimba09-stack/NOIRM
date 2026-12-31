package com.noirm.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.bounty.BingoBook;
import com.noirm.bounty.BingoEntry;
import com.noirm.bounty.BingoEvents;
import com.noirm.entity.SparringNinja;
import com.noirm.living.LivingData;
import com.noirm.living.Lineage;
import com.noirm.living.history.Chronicle;
import com.noirm.living.history.ClanPower;
import com.noirm.living.history.HistoryRoles;
import com.noirm.living.history.FamousBlades;
import com.noirm.living.history.HistoryRoll;
import com.noirm.living.history.HistoryTicker;
import com.noirm.living.history.WorldHistory;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.living.origin.LifeStory;
import com.noirm.living.origin.Origins;
import com.noirm.living.origin.Parents;
import com.noirm.living.rival.Rival;
import com.noirm.living.rival.Rivals;
import com.noirm.master.Apprentices;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The living world's commands (docs/WAVE_UNIQUE.md, "Part B"): {@code /noirm history}, {@code news}, {@code swordsman},
 * {@code rival}, {@code origin}, {@code parents}. Looking is free; changing the world needs cheats.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class LivingCommand {
    private LivingCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var d = event.getDispatcher();
        d.register(Commands.literal("noirm").then(Commands.literal("history")
                .executes(ctx -> history(ctx.getSource()))
                .then(Commands.literal("reroll").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .executes(ctx -> reroll(ctx.getSource(), ctx.getSource().getLevel().getRandom().nextLong()))
                        .then(Commands.argument("seed", LongArgumentType.longArg())
                                .executes(ctx -> reroll(ctx.getSource(), LongArgumentType.getLong(ctx, "seed")))))
                .then(Commands.literal("day").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> day(ctx.getSource())))
                .then(Commands.literal("event").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("kind", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Arrays.stream(Chronicle.Kind.values())
                                        .map(k -> k.name().toLowerCase(Locale.ROOT)), b))
                                .executes(ctx -> chronicle(ctx.getSource(), StringArgumentType.getString(ctx, "kind")))))
                .then(Commands.literal("purge").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.literal("start").executes(ctx -> purge(ctx.getSource(), true)))
                        .then(Commands.literal("end").executes(ctx -> purge(ctx.getSource(), false))))));
        d.register(Commands.literal("noirm").then(Commands.literal("news").requires(s -> s.hasPermission(Cmd.CHEATS))
                .then(Commands.argument("tier", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(new String[] {"local", "regional", "world"}, b))
                        .executes(ctx -> news(ctx.getSource(), StringArgumentType.getString(ctx, "tier"))))));
        d.register(Commands.literal("noirm").then(Commands.literal("swordsman")
                .then(Commands.literal("list").executes(ctx -> swordsmen(ctx.getSource())))
                .then(Commands.literal("spawn").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(FamousBlades.all(WorldHistory.get(ctx.getSource().getServer()))
                                        .stream().map(s -> s.id), b))
                                .executes(ctx -> spawnSwordsman(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))));
        d.register(Commands.literal("noirm").then(Commands.literal("rival")
                .executes(ctx -> rival(ctx.getSource()))
                .then(Commands.literal("spawn").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> rivalSpawn(ctx.getSource())))
                .then(Commands.literal("advance").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("days", IntegerArgumentType.integer(1, 100))
                                .executes(ctx -> rivalAdvance(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "days")))))
                .then(Commands.literal("act").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("action", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Arrays.stream(Rivals.Action.values())
                                        .map(a -> a.name().toLowerCase(Locale.ROOT)), b))
                                .executes(ctx -> rivalAct(ctx.getSource(), StringArgumentType.getString(ctx, "action")))))));
        d.register(Commands.literal("noirm").then(Commands.literal("origin")
                .executes(ctx -> origin(ctx.getSource()))
                .then(Commands.literal("set").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(LivingData.origins().keySet(), b))
                                .executes(ctx -> originSet(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))));
        d.register(Commands.literal("noirm").then(Commands.literal("parents").executes(ctx -> parents(ctx.getSource()))));
        d.register(Commands.literal("noirm").then(Commands.literal("home")
                .executes(ctx -> home(ctx.getSource()))
                .then(Commands.literal("build").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> homeBuild(ctx.getSource())))));
        d.register(Commands.literal("noirm").then(Commands.literal("friend").requires(s -> s.hasPermission(Cmd.CHEATS))
                .then(Commands.argument("what", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(com.noirm.living.rival.OldFriend.STEPS, b))
                        .executes(ctx -> friend(ctx.getSource(), StringArgumentType.getString(ctx, "what"))))));
    }

    // ---------------------------------------------------------------- history

    private static int history(CommandSourceStack source) {
        ServerLevel level = source.getServer().overworld();
        WorldHistory h = WorldHistory.get(source.getServer());
        if (!h.rolled) {
            HistoryRoll.ensure(level);
        }
        long extinct = h.power.values().stream().filter(p -> p == ClanPower.NEARLY_EXTINCT).count();
        long dominant = h.power.values().stream().filter(p -> p == ClanPower.DOMINANT).count();
        source.sendSuccess(() -> Component.translatable("command.noirm.history.head", h.seed,
                Component.translatable("living.era." + h.era), dominant, extinct).withStyle(ChatFormatting.GOLD), false);
        StringBuilder dom = new StringBuilder(), ext = new StringBuilder();
        h.power.forEach((clan, p) -> {
            if (p != ClanPower.SCATTERED) {
                StringBuilder b = p == ClanPower.DOMINANT ? dom : ext;
                b.append(b.isEmpty() ? "" : ", ").append(Lineage.clanName(source.getServer(), clan));
            }
        });
        source.sendSuccess(() -> Component.translatable("command.noirm.history.dominant", dom.toString()), false);
        source.sendSuccess(() -> Component.translatable("command.noirm.history.extinct", ext.toString()), false);
        StringBuilder beasts = new StringBuilder();
        for (int t = 1; t <= 9; t++) {
            beasts.append(t).append(':').append(h.beasts[t].name().charAt(0)).append(' ');
        }
        source.sendSuccess(() -> Component.translatable("command.noirm.history.beasts", beasts.toString().trim()), false);
        source.sendSuccess(() -> Component.translatable(h.purgeActive() ? "command.noirm.history.purge_on" : h.purge
                ? "command.noirm.history.purge_ended" : "command.noirm.history.purge_off", h.rescued), false);
        List<CompoundTag> lines = h.chronicle;
        for (int i = Math.max(0, lines.size() - 8); i < lines.size(); i++) {
            CompoundTag line = lines.get(i);
            source.sendSuccess(() -> Component.literal(" · ").append(WorldHistory.lineText(line)).withStyle(ChatFormatting.GRAY), false);
        }
        return 1;
    }

    private static int reroll(CommandSourceStack source, long seed) {
        WorldHistory h = HistoryRoll.roll(source.getServer().overworld(), seed);
        source.sendSuccess(() -> Component.translatable("command.noirm.history.rerolled", seed), true);
        return history(source) > 0 && h.rolled ? 1 : 0;
    }

    private static int day(CommandSourceStack source) {
        ServerLevel level = source.getServer().overworld();
        WorldHistory h = WorldHistory.get(source.getServer());
        long next = Math.max(Apprentices.day(level), h.lastDay + 1);
        HistoryTicker.newDay(level, next);
        source.sendSuccess(() -> Component.translatable("command.noirm.history.day", next), true);
        return 1;
    }

    private static int chronicle(CommandSourceStack source, String kind) {
        Chronicle.Kind k = Chronicle.byName(kind);
        if (k == null) {
            source.sendFailure(Component.translatable("command.noirm.history.no_event", kind));
            return 0;
        }
        ServerLevel level = source.getServer().overworld();
        WorldHistory h = WorldHistory.get(source.getServer());
        HistoryRoll.ensure(level);
        if (!Chronicle.happen(level, h, k, level.getRandom())) {
            source.sendFailure(Component.translatable("command.noirm.history.event_failed", kind));
            return 0;
        }
        return 1;
    }

    private static int purge(CommandSourceStack source, boolean start) {
        ServerLevel level = source.getServer().overworld();
        WorldHistory h = WorldHistory.get(source.getServer());
        HistoryRoll.ensure(level);
        if (start) {
            HistoryRoll.startPurge(level, h, level.getRandom());
            WorldNews.post(source.getServer(), NewsTier.WORLD, "living.news.purge_started");
        } else {
            HistoryRoles.endPurge(source.getServer(), h, source.getDisplayName());
        }
        return 1;
    }

    private static int news(CommandSourceStack source, String tier) {
        NewsTier t = NewsTier.byName(tier);
        WorldNews.post(source.getServer(), t, "living.news.test." + t.name().toLowerCase(Locale.ROOT));
        return 1;
    }

    // ---------------------------------------------------------------- swordsmen

    private static int swordsmen(CommandSourceStack source) {
        WorldHistory h = WorldHistory.get(source.getServer());
        HistoryRoll.ensure(source.getServer().overworld());
        BingoBook book = BingoBook.get(source.getServer());
        source.sendSuccess(() -> Component.translatable("command.noirm.swordsman.head", Component.translatable("living.era." + h.era))
                .withStyle(ChatFormatting.DARK_AQUA), false);
        boolean sees = source.hasPermission(Cmd.CHEATS); // others hear what people say
        for (WorldHistory.Swordsman s : FamousBlades.all(h)) {
            if (!sees) {
                source.sendSuccess(() -> FamousBlades.said(source.getServer(), s), false);
                continue;
            }
            BingoEntry e = book.find(s.entry);
            Component name = e == null ? Component.translatable("living.swordsman.unnamed") : Component.literal(e.given);
            String state = !s.holder.isEmpty() ? "held" : s.fallen ? "fallen" : "at_large";
            Component blade = Component.translatable("item.noirm." + s.blade.substring(s.blade.indexOf(':') + 1));
            source.sendSuccess(() -> Component.translatable("command.noirm.swordsman.line", s.id, name, blade,
                    Component.translatable("command.noirm.swordsman." + state, s.holder),
                    e == null ? 0 : e.area.getX(), e == null ? 0 : e.area.getZ()), false);
        }
        return h.swordsmen.size() + h.legends.size();
    }

    private static int spawnSwordsman(CommandSourceStack source, String id) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        WorldHistory h = WorldHistory.get(source.getServer());
        HistoryRoll.ensure(source.getServer().overworld());
        WorldHistory.Swordsman s = h.swordsman(id);
        BingoBook book = BingoBook.get(source.getServer());
        BingoEntry e = s == null ? null : book.find(s.entry);
        if (e == null || !e.active()) {
            source.sendFailure(Component.translatable("command.noirm.swordsman.none", id));
            return 0;
        }
        SparringNinja n = BingoEvents.spawn(player.serverLevel(), book, e, player.blockPosition().relative(player.getDirection(), 6));
        if (n == null) {
            source.sendFailure(Component.translatable("command.noirm.swordsman.no_room"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.noirm.swordsman.spawned", e.name()), true);
        return 1;
    }

    // ---------------------------------------------------------------- where you come from (docs/WAVE_ROOTS.md)

    private static int home(CommandSourceStack source) throws CommandSyntaxException {
        Component line = com.noirm.living.origin.FamilyHome.describe(source.getPlayerOrException());
        source.sendSuccess(() -> line, false);
        return 1;
    }

    private static int homeBuild(CommandSourceStack source) throws CommandSyntaxException {
        return com.noirm.living.origin.FamilyHome.again(source.getPlayerOrException()) ? 1 : 0;
    }

    private static int friend(CommandSourceStack source, String what) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!com.noirm.living.rival.OldFriend.step(player, what)) {
            source.sendFailure(Component.translatable("command.noirm.friend.no"));
            return 0;
        }
        return rival(source);
    }

    // ---------------------------------------------------------------- the rival

    private static int rival(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Rival r = Rivals.of(player);
        String clans = String.join(" / ", r.clans.stream().map(c -> Lineage.clanName(source.getServer(), c)).toList());
        source.sendSuccess(() -> Component.translatable(r.phase.isEmpty() ? "command.noirm.rival.head" : "command.noirm.friend.head", r.name, clans,
                Component.translatable("living.rival.path." + r.path), Math.round(r.level), Math.round(Rivals.powerOf(player)),
                r.wins, r.losses).withStyle(ChatFormatting.RED), false);
        for (String deed : r.deeds) {
            String[] kv = deed.split("\\|", 2);
            source.sendSuccess(() -> Component.literal(" · ").append(Component.translatable(kv[0], kv.length > 1 ? kv[1] : ""))
                    .withStyle(ChatFormatting.GRAY), false);
        }
        return 1;
    }

    private static int rivalSpawn(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        SparringNinja n = Rivals.spawn(player.serverLevel(), player, player.blockPosition().relative(player.getDirection(), 8));
        return n == null ? 0 : 1;
    }

    private static int rivalAdvance(CommandSourceStack source, int days) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Rival r = Rivals.of(player);
        Rivals.grow(player, r, days);
        source.sendSuccess(() -> Component.translatable("command.noirm.rival.advanced", r.name, days, Math.round(r.level)), true);
        return 1;
    }

    private static int rivalAct(CommandSourceStack source, String action) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Rivals.Action a;
        try {
            a = Rivals.Action.valueOf(action.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            source.sendFailure(Component.translatable("command.noirm.rival.no_action", action));
            return 0;
        }
        HistoryRoll.ensure(source.getServer().overworld());
        boolean done = Rivals.act(player.serverLevel(), player, Rivals.of(player), a, player.getRandom());
        if (!done) {
            source.sendFailure(Component.translatable("command.noirm.rival.could_not", action));
        }
        return done ? 1 : 0;
    }

    // ---------------------------------------------------------------- origin and parents

    private static int origin(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        LifeStory story = LifeStory.of(player);
        if (!story.hasOrigin()) {
            source.sendSuccess(() -> Component.translatable("command.noirm.origin.none"), false);
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.noirm.origin.head", Component.translatable("living.origin." + story.origin),
                story.quest.isEmpty() ? Component.empty() : Component.translatable("living.quest." + story.quest),
                Component.translatable(story.questDone ? "command.noirm.origin.done" : "command.noirm.origin.open")).withStyle(ChatFormatting.GOLD), false);
        return 1;
    }

    private static int originSet(CommandSourceStack source, String id) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!Origins.apply(player, id, false)) {
            source.sendFailure(Component.translatable("command.noirm.origin.unknown", id));
            return 0;
        }
        return origin(source);
    }

    private static int parents(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        List<Component> lines = Parents.describe(player);
        if (lines.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("command.noirm.parents.none"), false);
            return 0;
        }
        lines.forEach(l -> source.sendSuccess(() -> l, false));
        return lines.size();
    }
}
