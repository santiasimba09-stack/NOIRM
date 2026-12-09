package com.noirm.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.noirm.Noirm;
import com.noirm.clan.Bloodline;
import com.noirm.clan.Bloodlines;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanIdentity;
import com.noirm.clan.ClanSystem;
import com.noirm.clan.Nature;
import com.noirm.clan.NatureSystem;
import com.noirm.clan.WorldClans;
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

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * {@code /noirm bloodline} (docs/WAVE_UNIQUE.md Part A):
 * <ul>
 *   <li>{@code /noirm bloodline}: your blood (both clans, where each perk came from, what sleeps)</li>
 *   <li>{@code second <clan>}, {@code pure}, {@code awaken}, {@code release [nature]}, {@code chakra}, {@code roll}: cheats for testing</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class BloodlineCommand {
    private static final SuggestionProvider<CommandSourceStack> CLANS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(WorldClans.get(ctx.getSource().getServer()).allClans().stream().map(Clan::id), builder);
    private static final SuggestionProvider<CommandSourceStack> RELEASES = (ctx, builder) ->
            SharedSuggestionProvider.suggest(Nature.combined().stream().filter(Nature::isElemental).map(Nature::getSerializedName), builder);

    private BloodlineCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("bloodline")
                .executes(ctx -> show(ctx.getSource()))
                .then(Commands.literal("second").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("clan", StringArgumentType.word()).suggests(CLANS)
                                .executes(ctx -> second(ctx.getSource(), StringArgumentType.getString(ctx, "clan")))))
                .then(Commands.literal("teach").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("clan", StringArgumentType.word()).suggests(CLANS)
                                .executes(ctx -> teach(ctx.getSource(), StringArgumentType.getString(ctx, "clan")))))
                .then(Commands.literal("pure").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> pure(ctx.getSource())))
                .then(Commands.literal("awaken").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> awaken(ctx.getSource())))
                .then(Commands.literal("release").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .executes(ctx -> release(ctx.getSource(), ""))
                        .then(Commands.argument("nature", StringArgumentType.word()).suggests(RELEASES)
                                .executes(ctx -> release(ctx.getSource(), StringArgumentType.getString(ctx, "nature")))))
                .then(Commands.literal("chakra").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> chakra(ctx.getSource())))
                .then(Commands.literal("roll").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> roll(ctx.getSource())))));
    }

    private static int show(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ShinobiData data = com.noirm.player.ShinobiCapability.get(player).orElseThrow();
        ClanIdentity id = data.identity();
        source.sendSuccess(() -> ClanSystem.describe(id), false);
        if (!id.isPure()) {
            Map<String, Byte> from = new java.util.TreeMap<>();
            for (Bloodline.PerkPick p : id.lineage().picks()) {
                if (p.kept()) {
                    from.put(p.key(), p.source());
                }
            }
            MutableComponent line = Component.translatable("command.noirm.bloodline.sources");
            from.forEach((k, s) -> line.append(" ").append(Component.literal(k + "←" + sourceName(id, s))
                    .withStyle(s == Bloodline.SPECIAL ? ChatFormatting.GOLD : s == Bloodline.DORMANT ? ChatFormatting.DARK_PURPLE
                            : s == Bloodline.DOMINANT ? ChatFormatting.AQUA : ChatFormatting.LIGHT_PURPLE)));
            source.sendSuccess(() -> line, false);
        }
        List<Nature> releases = Bloodlines.releaseCandidates(id);
        if (!releases.isEmpty() && id.awakenedRelease().isEmpty()) {
            MutableComponent names = Component.empty();
            releases.forEach(n -> names.append(" ").append(Component.translatable(n.translationKey()).withStyle(s -> s.withColor(n.color()))));
            source.sendSuccess(() -> Component.translatable("command.noirm.bloodline.releases", names).withStyle(ChatFormatting.GRAY), false);
        }
        int c = id.chakraColor();
        source.sendSuccess(() -> Component.translatable("command.noirm.bloodline.chakra", String.format("#%06X", c))
                .withStyle(s -> s.withColor(c == 0 ? 0x5FB4FF : c)), false);
        return 1;
    }

    private static String sourceName(ClanIdentity id, byte s) {
        return switch (s) {
            case Bloodline.DOMINANT -> id.clanName();
            case Bloodline.SPECIAL -> id.lineage().special();
            default -> id.secondClanName();
        };
    }

    /** Gives a second clan (re-rolling each perk between the two); the stats, natures and jutsu you have stay. */
    /** A hiden clan's arts taught to you (what a parent or origin will do in Part B). */
    private static int teach(CommandSourceStack source, String clanId) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Clan clan = WorldClans.get(source.getServer()).find(clanId).orElse(null);
        if (clan == null || clan.powerType() != Clan.PowerType.HIDEN) {
            source.sendFailure(Component.translatable("command.noirm.bloodline.not_hiden", clanId));
            return 0;
        }
        int learned = com.noirm.clan.Bloodlines.teachHiden(player, clanId);
        source.sendSuccess(() -> Component.translatable("command.noirm.bloodline.taught", clan.name(), learned), false);
        return 1;
    }

    private static int second(CommandSourceStack source, String clanId) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ShinobiData data = com.noirm.player.ShinobiCapability.get(player).orElseThrow();
        WorldClans clans = WorldClans.get(source.getServer());
        Clan dominant = clans.find(data.identity().clanId()).orElse(null);
        Clan second = clans.find(clanId).orElse(null);
        if (dominant == null || second == null || second.id().equals(dominant.id())) {
            source.sendFailure(Component.translatable("command.noirm.bloodline.bad_clan", clanId));
            return 0;
        }
        giveSecond(player, data, dominant, second);
        source.sendSuccess(() -> Component.translatable("command.noirm.bloodline.second", second.name()).withStyle(ChatFormatting.GOLD), true);
        source.sendSuccess(() -> ClanSystem.describe(data.identity()), false);
        return 1;
    }

    /** The cheat's work (also used by tests): mixes the two clans, keeping the natures and jutsu already owned. */
    public static void giveSecond(net.minecraft.world.entity.player.Player player, ShinobiData data, Clan dominant, Clan second) {
        Map<Nature, Float> kept = new EnumMap<>(Nature.class);
        kept.putAll(data.identity().natures());
        int color = data.identity().chakraColor();
        Bloodline mixed = Bloodlines.mix(dominant, second, player.getRandom().nextBoolean(), player.getRandom());
        Map<Nature, Float> natures = new EnumMap<>(Nature.class);
        natures.putAll(mixed.natures());
        kept.forEach((n, a) -> natures.merge(n, a, Math::max));
        Bloodline blood = new Bloodline(mixed.dominant(), mixed.second(), mixed.fatherDominant(), mixed.picks(), mixed.traits(),
                Map.copyOf(natures), mixed.dormantKekkei(), mixed.special(), mixed.rarePair(), color == 0 ? mixed.chakraColor() : color,
                mixed.hair(), mixed.eyes(), mixed.skin());
        data.identity().setFrom(blood, dominant, second);
        for (ResourceLocation jutsu : data.identity().clanJutsu()) {
            if (data.jutsu().learn(jutsu, false)) {
                data.jutsu().equipIfRoom(jutsu);
            }
        }
        data.markDirty();
        data.markPowersDirty();
    }

    private static int pure(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ShinobiData data = com.noirm.player.ShinobiCapability.get(player).orElseThrow();
        Clan clan = WorldClans.get(source.getServer()).find(data.identity().clanId()).orElse(null);
        if (clan == null) {
            return 0;
        }
        Map<Nature, Float> kept = new EnumMap<>(Nature.class);
        kept.putAll(data.identity().natures());
        data.identity().setFrom(clan);
        kept.forEach((n, a) -> data.identity().addNature(n, a));
        data.markDirty();
        data.markPowersDirty();
        source.sendSuccess(() -> Component.translatable("command.noirm.bloodline.pure", clan.name()), true);
        return 1;
    }

    private static int awaken(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!Bloodlines.awakenDormant(player, com.noirm.player.ShinobiCapability.get(player).orElseThrow())) {
            source.sendFailure(Component.translatable("command.noirm.bloodline.nothing_dormant"));
            return 0;
        }
        return 1;
    }

    private static int release(CommandSourceStack source, String name) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ShinobiData data = com.noirm.player.ShinobiCapability.get(player).orElseThrow();
        List<Nature> candidates = Bloodlines.releaseCandidates(data.identity());
        Nature nature = null;
        for (Nature n : Nature.combined()) {
            if (n.getSerializedName().equals(name)) {
                nature = n;
            }
        }
        if (nature == null && !candidates.isEmpty()) {
            nature = candidates.get(0);
        }
        if (nature == null || !nature.isElemental()) {
            source.sendFailure(Component.translatable("command.noirm.bloodline.no_release"));
            return 0;
        }
        Bloodlines.awakenRelease(player, data, nature);
        return 1;
    }

    private static int chakra(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ShinobiData data = com.noirm.player.ShinobiCapability.get(player).orElseThrow();
        data.identity().setChakraColor(Bloodlines.rollChakraColor(player.getRandom()));
        data.markDirty();
        data.markPowersDirty();
        int c = data.identity().chakraColor();
        source.sendSuccess(() -> Component.translatable("command.noirm.bloodline.chakra", String.format("#%06X", c)).withStyle(s -> s.withColor(c)), true);
        return 1;
    }

    /** Ten sample rolls (canon clans only, nothing is saved): see the odds at work. */
    private static int roll(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        List<Clan> canon = com.noirm.clan.ClanData.canonClans();
        if (canon.isEmpty()) {
            return 0;
        }
        com.noirm.clan.ClanOdds odds = com.noirm.clan.ClanOdds.get();
        int total = canon.stream().mapToInt(odds::weight).sum();
        java.util.function.Supplier<Clan> picker = () -> {
            int r = player.getRandom().nextInt(total);
            for (Clan c : canon) {
                r -= odds.weight(c);
                if (r < 0) {
                    return c;
                }
            }
            return canon.get(0);
        };
        for (int i = 0; i < 10; i++) {
            Bloodline b = Bloodlines.roll(picker, player.getRandom());
            MutableComponent line = Component.literal((i + 1) + ". " + b.dominant() + (b.isPure() ? " (pure)" : " × " + b.second()));
            b.natures().keySet().stream().filter(Nature::isElemental).forEach(n ->
                    line.append(" ").append(Component.translatable(n.translationKey()).withStyle(s -> s.withColor(n.color()))));
            if (!b.special().isEmpty()) {
                line.append(" ✦").append(Component.translatable("bloodline.noirm.special." + b.special()).withStyle(ChatFormatting.GOLD));
            }
            if (b.rarePair()) {
                line.append(Component.literal(" ★").withStyle(ChatFormatting.LIGHT_PURPLE));
            }
            source.sendSuccess(() -> line, false);
        }
        return 1;
    }
}
