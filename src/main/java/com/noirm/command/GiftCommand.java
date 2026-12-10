package com.noirm.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.entity.SparringNinja;
import com.noirm.gifts.GiftRules;
import com.noirm.gifts.Gifts;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.traits.NpcTalents;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import com.noirm.traits.Talent;
import com.noirm.traits.TalentData;
import com.noirm.traits.Talents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@code /noirm gift} (docs/WAVE_UNIQUE_RUNS.md, wave 3): your gifts and flaws with their state (hidden, sleeping,
 * cure progress), any gift's details, the families, your start score; a ninja's gifts (the one you look at); and with
 * cheats every detail: give, take, reveal, wake, let days pass, the dream, cure progress, and each rule gift on demand.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class GiftCommand {
    private static final SuggestionProvider<CommandSourceStack> GIFTS = (ctx, b) -> SharedSuggestionProvider.suggest(Talents.all().keySet(), b);
    private static final SuggestionProvider<CommandSourceStack> MINE = (ctx, b) -> {
        ServerPlayer p = ctx.getSource().getPlayer();
        List<String> ids = p == null ? List.of() : ShinobiCapability.get(p).map(d -> d.talents().talents()).orElse(List.of());
        return SharedSuggestionProvider.suggest(ids, b);
    };
    static final List<String> RULES = List.of("rod", "beast", "time", "memory", "blind", "water", "blood");

    private GiftCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> gift = Commands.literal("gift")
                .executes(ctx -> list(ctx.getSource()))
                .then(Commands.literal("info").then(Commands.argument("id", StringArgumentType.word()).suggests(GIFTS)
                        .executes(ctx -> info(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                .then(Commands.literal("families").executes(ctx -> families(ctx.getSource())))
                .then(Commands.literal("start").executes(ctx -> start(ctx.getSource())))
                .then(Commands.literal("inspect").executes(ctx -> inspect(ctx.getSource())))
                .then(cheat("give").then(Commands.argument("id", StringArgumentType.word()).suggests(GIFTS)
                        .executes(ctx -> give(ctx.getSource(), StringArgumentType.getString(ctx, "id"), "known"))
                        .then(Commands.argument("state", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(List.of("known", "hidden", "sleeping"), b))
                                .executes(ctx -> give(ctx.getSource(), StringArgumentType.getString(ctx, "id"), StringArgumentType.getString(ctx, "state"))))))
                .then(cheat("take").then(Commands.argument("id", StringArgumentType.word()).suggests(MINE)
                        .executes(ctx -> take(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                .then(cheat("reveal").executes(ctx -> reveal(ctx.getSource(), "all"))
                        .then(Commands.argument("id", StringArgumentType.word()).suggests(MINE)
                                .executes(ctx -> reveal(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                .then(cheat("wake").executes(ctx -> wake(ctx.getSource(), "all"))
                        .then(Commands.argument("id", StringArgumentType.word()).suggests(MINE)
                                .executes(ctx -> wake(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                .then(cheat("days").then(Commands.argument("days", IntegerArgumentType.integer(1, 400))
                        .executes(ctx -> days(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "days")))))
                .then(cheat("dream").executes(ctx -> dream(ctx.getSource())))
                .then(cheat("cure").then(Commands.argument("id", StringArgumentType.word()).suggests(MINE)
                        .then(Commands.argument("points", IntegerArgumentType.integer(1, 500))
                                .executes(ctx -> cure(ctx.getSource(), StringArgumentType.getString(ctx, "id"), IntegerArgumentType.getInteger(ctx, "points"))))))
                .then(cheat("try").then(Commands.argument("rule", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(RULES, b))
                        .executes(ctx -> tryRule(ctx.getSource(), StringArgumentType.getString(ctx, "rule")))));
        event.getDispatcher().register(Commands.literal("noirm").then(gift));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> cheat(String name) {
        return Commands.literal(name).requires(s -> s.hasPermission(Cmd.CHEATS));
    }

    private static ShinobiData data(ServerPlayer player) {
        return ShinobiCapability.get(player).orElseThrow(() -> new IllegalStateException("No shinobi data"));
    }

    // ---------------------------------------------------------------- reading

    /** Your gifts and flaws: the hidden ones stay "???" (cheats reveal them). */
    private static int list(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = data(player);
        TalentData t = data.talents();
        source.sendSuccess(() -> Component.translatable("command.noirm.gift.title", t.talents().size(), Gifts.daysLived(player, t))
                .withStyle(ChatFormatting.GOLD), false);
        if (t.talents().isEmpty()) {
            source.sendSuccess(() -> Component.translatable("talent.noirm.none").withStyle(ChatFormatting.GRAY), false);
        }
        for (String id : t.talents()) {
            MutableComponent line = Component.literal(" ◆ ").append(Perks.talentNames(List.of(t.isSleeping(id) ? Talents.SLEEPING + id
                    : t.isHidden(id) ? Talents.HIDDEN + id : id)));
            if (!t.isHidden(id)) { // a hidden or sleeping one already says so in its name
                line.append(" ").append(Gifts.state(t, id).withStyle(ChatFormatting.DARK_GRAY));
            }
            source.sendSuccess(() -> line, false);
        }
        return t.talents().size();
    }

    private static int info(CommandSourceStack source, String id) {
        Talent t = Talents.get(id);
        if (t == null) {
            source.sendFailure(Component.translatable("command.noirm.gift.unknown", id));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(Talent.translationKey(id)).withStyle(s -> s.withColor(t.kind().color()).withBold(true))
                .append(Component.literal("  ").append(Component.translatable("talent.noirm.kind." + t.kind().getSerializedName()))
                        .append(" · ").append(Component.translatable(t.family().translationKey())).withStyle(ChatFormatting.GRAY)), false);
        source.sendSuccess(() -> Component.translatable(Talent.descriptionKey(id)), false);
        if (!t.modifiers().isEmpty()) {
            source.sendSuccess(() -> Perks.inline(t.modifiers()), false);
        }
        source.sendSuccess(() -> Component.translatable("command.noirm.gift.info", t.weight(),
                Math.round(com.noirm.run.RunCatalog.chanceNow(com.noirm.run.RunSettings.Category.GIFTS, id) * 1000f) / 10f,
                Component.translatable(t.hideable() ? "command.noirm.run.on" : "command.noirm.run.off"),
                t.cure().curable() ? Component.translatable("gift.noirm.cure", t.cure().points(),
                        Component.translatable("gift.noirm.cure_stat." + t.cure().stat())) : Component.translatable("gift.noirm.cure.none"),
                String.join(", ", t.excludes())).withStyle(ChatFormatting.DARK_GRAY), false);
        return 1;
    }

    private static int families(CommandSourceStack source) {
        Map<Talent.Family, int[]> counts = new EnumMap<>(Talent.Family.class);
        Talents.all().forEach((id, t) -> {
            if (t.weight() > 0) {
                counts.computeIfAbsent(t.family(), f -> new int[3])[t.kind().ordinal()]++;
            }
        });
        int total = counts.values().stream().mapToInt(c -> c[0] + c[1] + c[2]).sum();
        source.sendSuccess(() -> Component.translatable("command.noirm.gift.families", total).withStyle(ChatFormatting.GOLD), false);
        counts.forEach((family, c) -> source.sendSuccess(() -> Component.literal(" ").append(Component.translatable(family.translationKey())
                .withStyle(s -> s.withColor(family.color()))).append(Component.translatable("command.noirm.gift.family_line", c[0], c[1], c[2])
                .withStyle(ChatFormatting.GRAY)), false));
        return total;
    }

    private static int start(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = data(player);
        float score = Gifts.score(data);
        String kind = Gifts.strongStart(data) ? "strong" : Gifts.weakStart(data) ? "weak" : "even";
        source.sendSuccess(() -> Component.translatable("command.noirm.gift.start", trim(score), Component.translatable("gift.noirm.start." + kind),
                trim(Gifts.envyHeat(data)), Component.translatable(data.talents().dreamt() ? "command.noirm.run.on" : "command.noirm.run.off"))
                .withStyle(ChatFormatting.GOLD), false);
        return Math.round(score);
    }

    /** The gifts of the ninja you're looking at (NPCs show theirs openly). */
    private static int inspect(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        SparringNinja ninja = Cmd.lookedAt(player, SparringNinja.class, 24);
        if (ninja == null) {
            source.sendFailure(Component.translatable("command.noirm.gift.no_ninja"));
            return 0;
        }
        List<String> gifts = NpcTalents.of(ninja);
        source.sendSuccess(() -> Component.translatable("command.noirm.gift.inspect", ninja.getDisplayName(), Perks.talentNames(gifts))
                .withStyle(ChatFormatting.AQUA), false);
        return gifts.size();
    }

    // ---------------------------------------------------------------- cheats

    private static int give(CommandSourceStack source, String id, String state) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = data(player);
        if (Talents.get(id) == null) {
            source.sendFailure(Component.translatable("command.noirm.gift.unknown", id));
            return 0;
        }
        boolean sleep = "sleeping".equals(state), hide = "hidden".equals(state);
        if (!data.talents().add(id, hide, sleep)) {
            source.sendFailure(Component.translatable("command.noirm.gift.has", Component.translatable(Talent.translationKey(id))));
            return 0;
        }
        if (!sleep) {
            com.noirm.traits.PerkEvents.addStartStats(data, Map.of(), List.of(id));
        }
        data.markDirty();
        data.markPowersDirty();
        return Cmd.ok(source, "command.noirm.gift.given", Component.translatable(Talent.translationKey(id)), Component.translatable("gift.noirm.state." + state.toLowerCase(Locale.ROOT)));
    }

    private static int take(CommandSourceStack source, String id) throws CommandSyntaxException {
        ShinobiData data = data(Cmd.player(source));
        if (!data.talents().remove(id)) {
            source.sendFailure(Component.translatable("command.noirm.gift.missing", id));
            return 0;
        }
        data.markDirty();
        data.markPowersDirty();
        return Cmd.ok(source, "command.noirm.gift.taken", Component.translatable(Talent.translationKey(id)));
    }

    private static int reveal(CommandSourceStack source, String id) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = data(player);
        int n = "all".equals(id) ? Gifts.revealAll(player, data, "command") : Gifts.reveal(player, data, id, "command") ? 1 : 0;
        if (n == 0) {
            source.sendFailure(Component.translatable("command.noirm.gift.nothing_hidden"));
        }
        return n;
    }

    private static int wake(CommandSourceStack source, String id) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = data(player);
        int n = 0;
        for (String s : "all".equals(id) ? List.copyOf(data.talents().sleeping()) : List.of(id)) {
            if (Gifts.wake(player, data, s)) {
                n++;
            }
        }
        if (n == 0) {
            source.sendFailure(Component.translatable("command.noirm.gift.nothing_sleeping"));
        }
        return n;
    }

    /** Days pass for this character (their reveal and wake days come closer); nothing else in the world moves. */
    private static int days(CommandSourceStack source, int days) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = data(player);
        TalentData t = data.talents();
        long born = t.bornDay() == TalentData.UNBORN ? Gifts.today(player) : t.bornDay();
        t.setBornDay(born - days);
        data.markDirty();
        Gifts.tick(player, data);
        return Cmd.ok(source, "command.noirm.gift.days", days, Gifts.daysLived(player, t));
    }

    private static int dream(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        Gifts.dream(player, data(player));
        return 1;
    }

    private static int cure(CommandSourceStack source, String id, int points) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = data(player);
        Talent t = Talents.get(id);
        if (t == null || !data.talents().has(id) || !t.cure().curable()) {
            source.sendFailure(Component.translatable("command.noirm.gift.not_curable", id));
            return 0;
        }
        List<String> cured = Gifts.trained(player, data, "any".equals(t.cure().stat()) ? "any" : t.cure().stat(), points);
        if (cured.isEmpty()) {
            return Cmd.ok(source, "command.noirm.gift.cure_progress", Component.translatable(Talent.translationKey(id)),
                    data.talents().cureProgress(id), t.cure().points());
        }
        return cured.size();
    }

    /** Each rule gift on demand, so the owner can try them without waiting for the moment. */
    private static int tryRule(CommandSourceStack source, String rule) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = data(player);
        switch (rule) {
            case "rod" -> {
                Nature nature = null;
                for (Nature n : Nature.BASIC) {
                    if (Perks.has(player, GiftRules.rod(n))) {
                        nature = n;
                    }
                }
                if (nature == null) {
                    source.sendFailure(Component.translatable("command.noirm.gift.try.need", Component.translatable("talent.noirm.lightning_rod")));
                    return 0;
                }
                LivingEntity from = player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(12), e -> e != player && e.isAlive())
                        .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                GiftRules.catchAndThrow(player, from == null ? player.damageSources().magic()
                        : player.damageSources().indirectMagic(from, from), 2f, nature);
                return 1;
            }
            case "beast" -> {
                Animal animal = player.level().getEntitiesOfClass(Animal.class, player.getBoundingBox().inflate(12), Animal::isAlive)
                        .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                Component said = animal == null ? null : GiftRules.beastTalk(player, animal);
                if (said == null) {
                    source.sendFailure(Component.translatable(animal == null ? "command.noirm.gift.try.no_animal" : "command.noirm.gift.try.need",
                            Component.translatable("talent.noirm.beast_tongue")));
                    return 0;
                }
                player.sendSystemMessage(said);
                return 1;
            }
            case "time" -> {
                return Cmd.ok(source, "command.noirm.gift.try.time", Component.translatable(GiftRules.isNight(player.level()) ? "gift.noirm.night" : "gift.noirm.day"),
                        trim(GiftRules.timeFactor(player)));
            }
            case "memory" -> {
                return Cmd.ok(source, "command.noirm.gift.try.memory", Component.translatable(Perks.has(player, Perk.PHOTOGRAPHIC_MEMORY)
                        ? "command.noirm.run.on" : "command.noirm.run.off"), GiftRules.WATCHES_TO_LEARN);
            }
            case "blind" -> {
                return Cmd.ok(source, "command.noirm.gift.try.blind", Component.translatable(GiftRules.blindTo(player) ? "command.noirm.run.on" : "command.noirm.run.off"));
            }
            case "water" -> {
                GiftRules.tick(player, data);
                return Cmd.ok(source, "command.noirm.gift.try.water", Component.translatable(GiftRules.inWater(player) ? "command.noirm.run.on" : "command.noirm.run.off"),
                        Component.translatable(GiftRules.underWater(player) ? "command.noirm.run.on" : "command.noirm.run.off"), player.getAirSupply());
            }
            case "blood" -> {
                GiftRules.forgetHemophobia(player);
                float old = GiftRules.forceHemoRoll;
                GiftRules.forceHemoRoll = 0f;
                try {
                    boolean froze = Perks.has(player, Perk.HEMOPHOBIA) && GiftRules.hemophobia(player, player.damageSources().playerAttack(player),
                            GiftRules.HEMO_MIN_DAMAGE);
                    if (!froze) {
                        source.sendFailure(Component.translatable("command.noirm.gift.try.need", Component.translatable("talent.noirm.hemophobia")));
                        return 0;
                    }
                } finally {
                    GiftRules.forceHemoRoll = old;
                }
                return 1;
            }
            default -> {
                source.sendFailure(Component.translatable("command.noirm.gift.try.unknown", rule, String.join(", ", RULES)));
                return 0;
            }
        }
    }

    private static String trim(float f) {
        return Math.abs(f - Math.round(f)) < 0.01f ? String.valueOf(Math.round(f)) : String.format(Locale.ROOT, "%.2f", f);
    }
}
