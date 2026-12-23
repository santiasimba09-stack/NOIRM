package com.noirm.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.clanlife.Arrests;
import com.noirm.clanlife.CagedBird;
import com.noirm.clanlife.CagedSeal;
import com.noirm.clanlife.ClanDeeds;
import com.noirm.clanlife.ClanGrounds;
import com.noirm.clanlife.ClanPeople;
import com.noirm.clanlife.ClanRivalry;
import com.noirm.clanlife.EyeHunters;
import com.noirm.clanlife.HouseOrders;
import com.noirm.clanlife.HouseRespect;
import com.noirm.clanlife.Massacre;
import com.noirm.clanlife.NightVisits;
import com.noirm.clanlife.RiverMeeting;
import com.noirm.clanlife.StolenNight;
import com.noirm.clanlife.WarFanStory;
import com.noirm.clanlife.WithoutTheMask;
import com.noirm.world.village.ClanCompounds;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * {@code /noirm clanlife}: the clan quarters near you and what they remember · with cheats: go to a spot, take a step of
 * the war fan's story, call the night, sit in the cell, or leave an empty quarter behind.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class ClanLifeCommand {
    private static final int RANGE = 1200;
    private static final String[] CLANS = {ClanGrounds.UCHIHA, ClanGrounds.HYUGA, ClanGrounds.SHRINE};

    private ClanLifeCommand() {}

    @SubscribeEvent
    public static void registerClanLife(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("clanlife").executes(ctx -> show(ctx.getSource()));
        for (String clan : CLANS) {
            root.then(Commands.literal("visit").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.literal(clan)
                    .executes(ctx -> visit(ctx.getSource(), clan, clan.equals(ClanGrounds.SHRINE) ? "shrine" : "gate"))
                    .then(Commands.argument("spot", StringArgumentType.word())
                            .suggests((ctx, b) -> {
                                ClanGrounds.Grounds g = near(ctx.getSource(), clan);
                                return SharedSuggestionProvider.suggest(g == null ? List.of() : g.spots().keySet(), b);
                            })
                            .executes(ctx -> visit(ctx.getSource(), clan, StringArgumentType.getString(ctx, "spot"))))));
        }
        for (int i = 0; i < CLANS.length; i++) {
            int style = i;
            root.then(Commands.literal("build").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.literal(CLANS[i]).executes(ctx -> {
                ClanCompounds.raise(ctx.getSource().getLevel(), BlockPos.containing(ctx.getSource().getPosition()), style);
                return Cmd.ok(ctx.getSource(), "command.noirm.clanlife.built", Component.translatable("command.noirm.clanlife." + CLANS[style]));
            })));
        }
        root.then(Commands.literal("fan").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.argument("step", IntegerArgumentType.integer(0, 4)).executes(ctx -> {
            ServerPlayer player = Cmd.player(ctx.getSource());
            int step = IntegerArgumentType.getInteger(ctx, "step");
            WarFanStory.setStage(player, step);
            return Cmd.ok(ctx.getSource(), "command.noirm.clanlife.fan", step);
        })));
        root.then(Commands.literal("jail").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> {
            ClanGrounds.Grounds g = near(ctx.getSource(), ClanGrounds.UCHIHA);
            return g != null && Arrests.jail(Cmd.player(ctx.getSource()), g) ? 1 : Cmd.fail(ctx.getSource(), "command.noirm.clanlife.none");
        }));
        for (String what : new String[] {"signs", "tonight", "over", "undo"}) {
            root.then(Commands.literal("massacre").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.literal(what).executes(ctx -> {
                ClanGrounds.Grounds g = near(ctx.getSource(), ClanGrounds.UCHIHA);
                if (g == null) {
                    return Cmd.fail(ctx.getSource(), "command.noirm.clanlife.none");
                }
                Massacre.force(ctx.getSource().getLevel(), g, what);
                return Cmd.ok(ctx.getSource(), "command.noirm.clanlife.massacre." + what);
            })));
        }
        hyuga(root);
        event.getDispatcher().register(Commands.literal("noirm").then(root));
    }

    /** The Hyūga's side of it: the mark, the house and its orders, the stolen night, the hunters, the two clans in the street. */
    private static void hyuga(LiteralArgumentBuilder<CommandSourceStack> root) {
        for (String what : new String[] {"use", "brand", "free"}) {
            root.then(Commands.literal("seal").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.literal(what).executes(ctx -> {
                ServerPlayer player = Cmd.player(ctx.getSource());
                switch (what) {
                    case "use" -> {
                        ClanGrounds.Grounds g = near(ctx.getSource(), ClanGrounds.HYUGA);
                        var head = g == null ? null : ClanPeople.body(g, ClanPeople.Part.HEAD_HYUGA);
                        if (head == null || head.distanceTo(player) > 60) {
                            head = player.level().getEntitiesOfClass(com.noirm.entity.SparringNinja.class, player.getBoundingBox().inflate(12), CagedSeal::hyuga).stream().findFirst().orElse(null);
                        }
                        if (!CagedSeal.close(head, player, true, 1f, Component.translatable("clan.noirm.seal.test.1"), Component.translatable("clan.noirm.seal.test.2"))) {
                            return Cmd.fail(ctx.getSource(), "command.noirm.clanlife.no_mark");
                        }
                    }
                    case "brand" -> CagedSeal.give(player, true);
                    default -> CagedSeal.free(player);
                }
                return Cmd.ok(ctx.getSource(), "command.noirm.clanlife.seal." + what);
            })));
        }
        for (String house : new String[] {"main", "branch"}) {
            root.then(Commands.literal("house").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.literal(house).executes(ctx -> {
                CagedSeal.setHouse(Cmd.player(ctx.getSource()), house);
                return Cmd.ok(ctx.getSource(), "command.noirm.clanlife.house", house);
            })));
        }
        root.then(Commands.literal("respect").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.argument("value", IntegerArgumentType.integer(-HouseRespect.MAX, HouseRespect.MAX)).executes(ctx -> {
            ServerPlayer player = Cmd.player(ctx.getSource());
            HouseRespect.set(player, IntegerArgumentType.getInteger(ctx, "value"));
            return Cmd.ok(ctx.getSource(), "command.noirm.clanlife.respect", HouseRespect.word(HouseRespect.get(player)));
        })));
        root.then(Commands.literal("order").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> {
            ClanGrounds.Grounds g = near(ctx.getSource(), ClanGrounds.HYUGA);
            if (g == null) {
                return Cmd.fail(ctx.getSource(), "command.noirm.clanlife.none");
            }
            HouseOrders.bird(Cmd.player(ctx.getSource()), g);
            return Cmd.ok(ctx.getSource(), "command.noirm.clanlife.order");
        }));
        root.then(Commands.literal("bird").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.argument("step", IntegerArgumentType.integer(0, 3)).executes(ctx -> {
            ServerPlayer player = Cmd.player(ctx.getSource());
            int step = IntegerArgumentType.getInteger(ctx, "step");
            CagedBird.setStage(player, step);
            ClanGrounds.Grounds g = near(ctx.getSource(), ClanGrounds.HYUGA);
            if (g != null) {
                ClanGrounds.of(ctx.getSource().getLevel()).unmark(g, CagedBird.OPENED);
            }
            return Cmd.ok(ctx.getSource(), "command.noirm.clanlife.bird", step);
        })));
        for (ClanPeople.Part part : ClanPeople.Part.values()) {
            if (part != ClanPeople.Part.CHILD_UCHIHA) {
                root.then(Commands.literal("talk").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.literal(part.key()).executes(ctx -> {
                    ClanGrounds.Grounds g = near(ctx.getSource(), part.clan);
                    if (g == null) {
                        return Cmd.fail(ctx.getSource(), "command.noirm.clanlife.none");
                    }
                    return ClanPeople.talkTo(Cmd.player(ctx.getSource()), g, part) ? 1 : Cmd.fail(ctx.getSource(), "command.noirm.clanlife.not_home");
                })));
            }
        }
        for (String what : new String[] {"tonight", "letter", "dawn", "undo"}) {
            root.then(Commands.literal("stolen").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.literal(what).executes(ctx -> {
                ClanGrounds.Grounds g = near(ctx.getSource(), ClanGrounds.HYUGA);
                if (g == null) {
                    return Cmd.fail(ctx.getSource(), "command.noirm.clanlife.none");
                }
                StolenNight.force(ctx.getSource().getLevel(), g, what);
                return Cmd.ok(ctx.getSource(), "command.noirm.clanlife.stolen." + what);
            })));
        }
        for (String who : new String[] {"cloud", "mist", "hyuga"}) {
            root.then(Commands.literal("hunters").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.literal(who).executes(ctx ->
                    Cmd.ok(ctx.getSource(), "command.noirm.clanlife.hunters", EyeHunters.come(Cmd.player(ctx.getSource()), who)))));
        }
        for (String what : new String[] {"comes", "pupil", "ill", "forget"}) {
            root.then(Commands.literal("itachi").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.literal(what).executes(ctx -> visitor(ctx.getSource(), NightVisits.force(Cmd.player(ctx.getSource()), what)))));
        }
        for (String what : new String[] {"meet", "saved", "caught", "forget"}) {
            root.then(Commands.literal("shisui").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.literal(what).executes(ctx -> visitor(ctx.getSource(), RiverMeeting.force(Cmd.player(ctx.getSource()), what)))));
        }
        for (String what : new String[] {"meet", "fought", "stood", "forget"}) {
            root.then(Commands.literal("obito").requires(s -> s.hasPermission(Cmd.CHEATS)).then(Commands.literal(what).executes(ctx -> visitor(ctx.getSource(), WithoutTheMask.force(Cmd.player(ctx.getSource()), what)))));
        }
        root.then(Commands.literal("rivals").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> ClanRivalry.now(Cmd.player(ctx.getSource()))
                ? Cmd.ok(ctx.getSource(), "command.noirm.clanlife.rivals") : Cmd.fail(ctx.getSource(), "command.noirm.clanlife.no_pair")));
    }

    private static ClanGrounds.Grounds near(CommandSourceStack source, String clan) {
        return ClanGrounds.of(source.getLevel()).nearest(clan, BlockPos.containing(source.getPosition()), RANGE);
    }

    private static int visitor(CommandSourceStack source, boolean done) {
        return done ? Cmd.ok(source, "command.noirm.clanlife.visitor") : Cmd.fail(source, "command.noirm.clanlife.no_room");
    }

    private static int show(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        int found = 0;
        for (ClanGrounds.Grounds g : ClanGrounds.of(source.getLevel()).all()) {
            if (g.near(player.blockPosition(), RANGE)) {
                found++;
                source.sendSuccess(() -> Component.translatable("command.noirm.clanlife.one", Component.translatable("command.noirm.clanlife." + g.clan), g.centre.getX(), g.centre.getZ(),
                        Component.translatable(g.gone() ? "command.noirm.clanlife.gone" : "command.noirm.clanlife.lived_in")), false);
            }
        }
        if (found == 0) {
            return Cmd.fail(source, "command.noirm.clanlife.none");
        }
        source.sendSuccess(() -> Component.translatable("command.noirm.clanlife.you", ClanDeeds.of(player).getInt("Arrests"), WarFanStory.stage(player)), false);
        return found;
    }

    private static int visit(CommandSourceStack source, String clan, String spot) throws CommandSyntaxException {
        ClanGrounds.Grounds g = near(source, clan);
        BlockPos at = g == null ? null : g.spot(spot);
        if (at == null) {
            return Cmd.fail(source, "command.noirm.clanlife.none");
        }
        ServerPlayer player = Cmd.player(source);
        player.teleportTo(source.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, player.getYRot(), player.getXRot());
        return Cmd.ok(source, "command.noirm.clanlife.visit", spot);
    }
}
