package com.noirm.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.world.event.WorldEvents;
import com.noirm.world.hunt.Heat;
import com.noirm.world.hunt.HunterSquads;
import com.noirm.world.village.VillagePalette;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;

/**
 * {@code /noirm event …} (world events) and {@code /noirm hunt …} (hunter squads), docs/WAVE_WORLD.md.
 * <ul>
 *   <li>{@code event status} — what's on, the score, the time left; {@code event join <side|neutral>} — pick a side in a war</li>
 *   <li>{@code event start <war|skirmish|uprising|rampage>}, {@code event stop} (cheats)</li>
 *   <li>{@code hunt} — your heat and why; {@code hunt start|next|stop} (cheats: start a hunt, jump to its next phase, end it)</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class EventCommand {
    private EventCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("event")
                .executes(ctx -> status(ctx.getSource()))
                .then(Commands.literal("status").executes(ctx -> status(ctx.getSource())))
                .then(Commands.literal("join").then(Commands.argument("side", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(sideWords(ctx.getSource()), b))
                        .executes(ctx -> join(ctx.getSource(), StringArgumentType.getString(ctx, "side")))))
                .then(Commands.literal("start").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("kind", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(new String[] {"war", "skirmish", "uprising", "rampage"}, b))
                                .executes(ctx -> start(ctx.getSource(), StringArgumentType.getString(ctx, "kind")))))
                .then(Commands.literal("masked").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.literal("now").executes(ctx -> masked(ctx.getSource(), 0)))
                        .then(Commands.literal("signs").executes(ctx -> masked(ctx.getSource(), com.noirm.clanlife.MaskedMan.SIGNS)))
                        .then(Commands.literal("undo").executes(ctx -> {
                            com.noirm.clanlife.MaskedMan.of(ctx.getSource().getLevel()).undo();
                            return Cmd.ok(ctx.getSource(), "command.noirm.event.masked.undo");
                        })))
                .then(Commands.literal("regent").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("what", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(REGENT, b))
                                .executes(ctx -> regent(ctx.getSource(), StringArgumentType.getString(ctx, "what")))))
                .then(Commands.literal("stop").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> stop(ctx.getSource())))));
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("hunt")
                .executes(ctx -> heat(ctx.getSource()))
                .then(Commands.literal("start").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> huntStart(ctx.getSource())))
                .then(Commands.literal("next").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> huntNext(ctx.getSource())))
                .then(Commands.literal("stop").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> huntStop(ctx.getSource())))));
    }

    private static String[] sideWords(CommandSourceStack source) {
        WorldEvents e = WorldEvents.get(source.getServer());
        return new String[] {word(e.palette(WorldEvents.SIDE_A)), word(e.palette(WorldEvents.SIDE_B)), "neutral"};
    }

    private static String word(VillagePalette palette) {
        return palette.name().toLowerCase(Locale.ROOT);
    }

    static int status(CommandSourceStack source) {
        WorldEvents e = WorldEvents.get(source.getServer());
        long now = source.getLevel().getGameTime();
        if (e.kind() == WorldEvents.Kind.NONE) {
            return Cmd.ok(source, "command.noirm.event.none", Math.max(0L, (e.nextWar() - now) / 1200L));
        }
        long minutes = Math.max(0L, (e.end() - now) / 1200L);
        if (e.kind() == WorldEvents.Kind.WAR) {
            return Cmd.ok(source, "command.noirm.event.war", WorldEvents.sideName(e.palette(1)), e.score(1), WorldEvents.sideName(e.palette(2)),
                    e.score(2), e.front().toShortString(), minutes);
        }
        return Cmd.ok(source, "command.noirm.event.small", Component.translatable("event.noirm.kind." + e.kind().name().toLowerCase(Locale.ROOT)), minutes);
    }

    static int join(CommandSourceStack source, String word) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        WorldEvents e = WorldEvents.get(source.getServer());
        if (e.kind() != WorldEvents.Kind.WAR) {
            return Cmd.fail(source, "command.noirm.event.no_war");
        }
        int side = "neutral".equalsIgnoreCase(word) ? WorldEvents.SIDE_NEUTRAL
                : word.equalsIgnoreCase(word(e.palette(1))) ? WorldEvents.SIDE_A : word.equalsIgnoreCase(word(e.palette(2))) ? WorldEvents.SIDE_B : -1;
        if (side < 0) {
            return Cmd.fail(source, "command.noirm.event.no_side", word);
        }
        e.join(player, side);
        return side == WorldEvents.SIDE_NEUTRAL ? Cmd.ok(source, "command.noirm.event.neutral")
                : Cmd.ok(source, "event.noirm.joined", WorldEvents.sideName(e.palette(side)));
    }

    static int start(CommandSourceStack source, String word) {
        WorldEvents.Kind kind;
        try {
            kind = WorldEvents.Kind.valueOf(word.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return Cmd.fail(source, "command.noirm.event.unknown", word);
        }
        if (kind == WorldEvents.Kind.NONE) {
            return Cmd.fail(source, "command.noirm.event.unknown", word);
        }
        ServerLevel level = source.getServer().overworld();
        Vec3 pos = source.getPosition();
        net.minecraft.core.BlockPos at = source.getEntity() instanceof ServerPlayer ? null : net.minecraft.core.BlockPos.containing(pos);
        if (!WorldEvents.get(source.getServer()).start(level, kind, at)) {
            return Cmd.fail(source, "command.noirm.event.cant");
        }
        return Cmd.ok(source, "command.noirm.event.started", Component.translatable("event.noirm.kind." + word.toLowerCase(Locale.ROOT)));
    }

    private static final String[] REGENT = {"letter", "go", "here", "fight", "guardian", "sky", "colossus", "last", "undo"};

    /** The Ash Regent: his letter, the way there, his field where you stand, the fight or a later part of it, or none of it yet. */
    private static int regent(CommandSourceStack source, String what) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ServerLevel level = source.getServer().overworld();
        com.noirm.regent.AshField field = com.noirm.regent.AshField.of(level);
        switch (what) {
            case "letter" -> com.noirm.regent.Regent.call(player);
            case "undo" -> com.noirm.regent.Regent.forget(level);
            case "go", "here" -> {
                if (player.level() != level) {
                    return Cmd.fail(source, "command.noirm.event.cant");
                }
                com.noirm.regent.Regent.forget(level);
                if (what.equals("here")) {
                    field.place(player.blockPosition());
                }
                com.noirm.regent.Regent.open(player);
            }
            default -> {
                com.noirm.regent.Regent.Part part = switch (what) {
                    case "guardian" -> com.noirm.regent.Regent.Part.GUARDIAN;
                    case "sky" -> com.noirm.regent.Regent.Part.SKY;
                    case "colossus" -> com.noirm.regent.Regent.Part.COLOSSUS;
                    case "last" -> com.noirm.regent.Regent.Part.LAST;
                    default -> com.noirm.regent.Regent.Part.FAN;
                };
                if (!com.noirm.regent.Regent.skipTo(player, part)) {
                    return Cmd.fail(source, "command.noirm.event.regent.none");
                }
            }
        }
        net.minecraft.core.BlockPos at = field.centre(level);
        return Cmd.ok(source, "command.noirm.event.regent", at.getX(), at.getZ());
    }

    /** The masked man comes to the nearest village (or to where you stand): now, or in some days. */
    private static int masked(CommandSourceStack source, int days) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ServerLevel level = source.getServer().overworld();
        com.noirm.world.village.BuiltVillages.Entry village = com.noirm.world.village.BuiltVillages.of(level).nearest(player.blockPosition(), days == 0 ? 120 : 1500);
        net.minecraft.core.BlockPos at = village == null ? player.blockPosition() : village.centre();
        if (player.level() != level || com.noirm.clanlife.MaskedMan.attack() != null) {
            return Cmd.fail(source, "command.noirm.event.cant");
        }
        if (days > 0) {
            com.noirm.clanlife.MaskedMan.of(level).decide(level, at, days);
            return Cmd.ok(source, "command.noirm.event.masked.signs", days, at.toShortString());
        }
        return com.noirm.clanlife.MaskedMan.begin(level, at, player) == null ? Cmd.fail(source, "command.noirm.event.cant") : 1;
    }

    static int stop(CommandSourceStack source) {
        WorldEvents e = WorldEvents.get(source.getServer());
        if (e.kind() == WorldEvents.Kind.NONE) {
            return Cmd.fail(source, "command.noirm.event.nothing");
        }
        e.finish(source.getServer().overworld(), WorldEvents.SIDE_NEUTRAL);
        return Cmd.ok(source, "command.noirm.event.stopped");
    }

    static int heat(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        HunterSquads.Hunt hunt = HunterSquads.hunt(player);
        if (hunt != null && source.hasPermission(Cmd.CHEATS)) {
            return Cmd.ok(source, "command.noirm.hunt.active", Heat.describe(player), hunt.phase.name().toLowerCase(Locale.ROOT));
        }
        return Cmd.ok(source, "command.noirm.hunt.heat", Heat.describe(player));
    }

    static int huntStart(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        return HunterSquads.start(player, true) != null ? Cmd.ok(source, "command.noirm.hunt.started")
                : Cmd.fail(source, "command.noirm.hunt.cant");
    }

    static int huntNext(CommandSourceStack source) throws CommandSyntaxException {
        HunterSquads.Phase phase = HunterSquads.advance(Cmd.player(source));
        return phase == null ? Cmd.fail(source, "command.noirm.hunt.none")
                : Cmd.ok(source, "command.noirm.hunt.phase", phase.name().toLowerCase(Locale.ROOT));
    }

    static int huntStop(CommandSourceStack source) throws CommandSyntaxException {
        return HunterSquads.stop(Cmd.player(source)) ? Cmd.ok(source, "command.noirm.hunt.stopped") : Cmd.fail(source, "command.noirm.hunt.none");
    }
}
