package com.noirm.command;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.noirm.Noirm;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanData;
import com.noirm.dna.BlackMarket;
import com.noirm.dna.DnaData;
import com.noirm.dna.DnaPackets;
import com.noirm.dna.DnaRegistry;
import com.noirm.dna.Genome;
import com.noirm.dna.HashiramaCells;
import com.noirm.dna.Medicine;
import com.noirm.dna.Samples;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;

/**
 * {@code /noirm dna} commands (docs/WAVE_DNA.md):
 * <ul>
 *   <li>{@code /noirm dna} — your foreign blood: implants and expression, load, rejection, the cells</li>
 *   <li>{@code /noirm dna odds} — the odds for the sample or cells in your hand</li>
 *   <li>{@code /noirm dna sample <clan> [purity]}, {@code cells [take]}, {@code implant <clan> [purity]}, {@code takeover <v>},
 *       {@code days <n>}, {@code dealer}, {@code clear} — cheats for testing</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class DnaCommand {
    private static final SuggestionProvider<CommandSourceStack> CLANS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(ClanData.canonClans().stream().map(Clan::id), builder);

    private DnaCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("dna")
                .executes(ctx -> status(ctx.getSource()))
                .then(Commands.literal("odds").executes(ctx -> odds(ctx.getSource())))
                .then(Commands.literal("sample").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("clan", StringArgumentType.word()).suggests(CLANS)
                                .executes(ctx -> sample(ctx.getSource(), StringArgumentType.getString(ctx, "clan"), 0.8f))
                                .then(Commands.argument("purity", FloatArgumentType.floatArg(0.05f, 1f))
                                        .executes(ctx -> sample(ctx.getSource(), StringArgumentType.getString(ctx, "clan"),
                                                FloatArgumentType.getFloat(ctx, "purity"))))))
                .then(Commands.literal("cells").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> cells(ctx.getSource()))
                        .then(Commands.literal("take").executes(ctx -> takeCells(ctx.getSource()))))
                .then(Commands.literal("implant").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("clan", StringArgumentType.word()).suggests(CLANS)
                                .executes(ctx -> implant(ctx.getSource(), StringArgumentType.getString(ctx, "clan"), 0.9f))
                                .then(Commands.argument("purity", FloatArgumentType.floatArg(0.05f, 1f))
                                        .executes(ctx -> implant(ctx.getSource(), StringArgumentType.getString(ctx, "clan"),
                                                FloatArgumentType.getFloat(ctx, "purity"))))))
                .then(Commands.literal("takeover").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("value", FloatArgumentType.floatArg(0, 99))
                                .executes(ctx -> takeover(ctx.getSource(), FloatArgumentType.getFloat(ctx, "value")))))
                .then(Commands.literal("days").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("days", FloatArgumentType.floatArg(0, 100))
                                .executes(ctx -> days(ctx.getSource(), FloatArgumentType.getFloat(ctx, "days")))))
                .then(Commands.literal("dealer").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> dealer(ctx.getSource())))
                .then(Commands.literal("birth").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("birth", com.mojang.brigadier.arguments.StringArgumentType.word())
                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(com.noirm.dna.Births.all().keySet(), b))
                                .executes(ctx -> birth(ctx.getSource(), com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "birth"), 1f))
                                .then(Commands.argument("quality", com.mojang.brigadier.arguments.FloatArgumentType.floatArg(0.5f, 1f))
                                        .executes(ctx -> birth(ctx.getSource(), com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "birth"),
                                                com.mojang.brigadier.arguments.FloatArgumentType.getFloat(ctx, "quality"))))))
                .then(Commands.literal("clear").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> clear(ctx.getSource())))));
    }

    /** {@code /noirm dna birth <id> [quality]} (cheats): be born again as {@code id} (clears your foreign blood). */
    private static int birth(CommandSourceStack source, String id, float quality) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        if (!com.noirm.dna.Births.exists(id)) {
            return Cmd.fail(source, "command.noirm.dna.no_birth", id);
        }
        com.noirm.dna.Births.apply(player, data, id, quality, player.getRandom());
        player.sendSystemMessage(com.noirm.dna.Births.describe(data));
        return 1;
    }

    private static String pct(float f) {
        return Math.round(f * 100) + "%";
    }

    static int status(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        DnaData dna = data.dna();
        long now = player.level().getGameTime();
        MutableComponent text = Component.translatable("command.noirm.dna.header").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        text.append("\n ").append(com.noirm.dna.Births.describe(data)); // what the body was born as (WAVE_GENETICS G1)
        text.append("\n ").append(Component.translatable("command.noirm.dna.medical", Math.round(Medicine.skill(data)),
                String.format(Locale.ROOT, "%.1f", Genome.load(data)), String.format(Locale.ROOT, "%.1f", Genome.threshold(data)))
                .withStyle(ChatFormatting.GRAY));
        if (dna.implants().isEmpty()) {
            text.append("\n ").append(Component.translatable("command.noirm.dna.none").withStyle(ChatFormatting.DARK_GRAY));
        }
        for (DnaData.Implant implant : dna.implants()) {
            text.append("\n ").append(Component.translatable("command.noirm.dna.implant", Samples.clanName(implant.clan()),
                    pct(implant.expression()), pct(implant.purity())).withStyle(ChatFormatting.AQUA));
        }
        if (dna.rejected(now)) {
            text.append("\n ").append(Component.translatable("command.noirm.dna.rejected",
                    String.format(Locale.ROOT, "%.1f", (dna.rejectedUntil() - now) / (float) Samples.DAY)).withStyle(ChatFormatting.DARK_RED));
        }
        if (dna.hasCells()) {
            text.append("\n ").append(Component.translatable("command.noirm.dna.cells", Math.round(dna.takeover()),
                    String.format(Locale.ROOT, "%+.1f", HashiramaCells.perMinute(data, now)),
                    Component.translatable(dna.limited(now) ? "command.noirm.dna.limited" : "command.noirm.dna.unlimited"))
                    .withStyle(ChatFormatting.DARK_GREEN));
        }
        source.sendSuccess(() -> text, false);
        return 1;
    }

    static int odds(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        ItemStack held = player.getMainHandItem();
        Genome.Context bare = Genome.Context.BARE, lab = new Genome.Context(true, false, 1f), best = new Genome.Context(true, true, Genome.MINIGAME[3]);
        if (held.is(DnaRegistry.HASHIRAMA_CELLS.get())) {
            return Cmd.ok(source, "command.noirm.dna.odds_cells", pct(HashiramaCells.survivalChance(data, bare)),
                    pct(HashiramaCells.survivalChance(data, lab)), pct(HashiramaCells.survivalChance(data, best)));
        }
        if (!Samples.isSample(held)) {
            return Cmd.fail(source, "command.noirm.dna.hold_sample");
        }
        String clan = Samples.clan(held);
        float purity = Samples.purity(held, player.level().getGameTime());
        return Cmd.ok(source, "command.noirm.dna.odds", Samples.clanName(clan), pct(Genome.rejectionChance(data, clan, purity, bare)),
                pct(Genome.rejectionChance(data, clan, purity, lab)), pct(Genome.rejectionChance(data, clan, purity, best)));
    }

    static int sample(CommandSourceStack source, String clan, float purity) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (ClanData.canon(clan).isEmpty()) {
            return Cmd.fail(source, "command.noirm.dna.unknown_clan", clan);
        }
        player.getInventory().add(Samples.create(clan, purity, player.level().getGameTime()));
        return Cmd.ok(source, "command.noirm.dna.given", Samples.clanName(clan));
    }

    static int cells(CommandSourceStack source) throws CommandSyntaxException {
        Cmd.player(source).getInventory().add(new ItemStack(DnaRegistry.HASHIRAMA_CELLS.get()));
        return Cmd.ok(source, "command.noirm.dna.given_cells");
    }

    /** Takes the cells and survives (the roll is skipped). */
    static int takeCells(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        HashiramaCells.Outcome outcome = HashiramaCells.implant(player, Cmd.data(source), Genome.Context.BARE,
                new net.minecraft.world.level.levelgen.LegacyRandomSource(0) {
                    @Override
                    public float nextFloat() {
                        return 0f;
                    }
                });
        return outcome == HashiramaCells.Outcome.SURVIVED ? 1 : Cmd.fail(source, "command.noirm.dna.result", outcome.name().toLowerCase(Locale.ROOT));
    }

    static int implant(CommandSourceStack source, String clan, float purity) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        // a forced implant: the roll always succeeds
        Genome.Result result = Genome.implant(player, data, clan, purity, Genome.Context.BARE, new net.minecraft.world.level.levelgen.LegacyRandomSource(0) {
            @Override
            public float nextFloat() {
                return 0.999f;
            }
        });
        return result == Genome.Result.SUCCESS ? 1
                : Cmd.fail(source, "command.noirm.dna.result", result.name().toLowerCase(Locale.ROOT));
    }

    static int takeover(CommandSourceStack source, float value) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        if (!data.dna().hasCells()) {
            return Cmd.fail(source, "command.noirm.dna.no_cells");
        }
        data.dna().setTakeover(value);
        DnaPackets.broadcast(player, data);
        return Cmd.ok(source, "command.noirm.dna.takeover_set", Math.round(value));
    }

    static int days(CommandSourceStack source, float days) throws CommandSyntaxException {
        ShinobiData data = Cmd.data(source);
        data.dna().age(Math.round(days * Samples.DAY));
        Genome.tick(Cmd.player(source), data, Cmd.player(source).getRandom());
        return Cmd.ok(source, "command.noirm.dna.aged", String.format(Locale.ROOT, "%.1f", days));
    }

    static int dealer(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        return BlackMarket.spawnDealer(player.serverLevel(), player.blockPosition().offset(2, 0, 0)) == null ? 0
                : Cmd.ok(source, "command.noirm.dna.dealer");
    }

    static int clear(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        data.dna().clear();
        player.removeEffect(DnaRegistry.REJECTION.get());
        com.noirm.dna.Desecration.clear(player);
        data.markPowersDirty();
        DnaPackets.broadcast(player, data);
        return Cmd.ok(source, "command.noirm.dna.cleared");
    }
}
