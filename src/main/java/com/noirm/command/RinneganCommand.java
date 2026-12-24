package com.noirm.command;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.player.ShinobiData;
import com.noirm.rinnegan.DoorPlaces;
import com.noirm.rinnegan.KeptMoons;
import com.noirm.rinnegan.LittleMoon;
import com.noirm.rinnegan.RinneArts;
import com.noirm.rinnegan.RinneData;
import com.noirm.rinnegan.RinneDoors;
import com.noirm.rinnegan.RinneHunger;
import com.noirm.rinnegan.RinnePath;
import com.noirm.rinnegan.RinneTrade;
import com.noirm.rinnegan.Rinnegan;
import com.noirm.vfx.Vfx;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;
import java.util.Locale;

/** {@code /noirm rinnegan …}: the rings, the waking step by step, and the great powers at will (cheats, but for the look at it). */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneganCommand {
    private RinneganCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var root = Commands.literal("rinnegan").executes(ctx -> show(ctx.getSource()));
        var cheats = Commands.literal("give").requires(s -> s.hasPermission(Cmd.CHEATS));
        for (RinneData.Eyes eyes : RinneData.Eyes.values()) {
            cheats.then(Commands.literal(eyes.name().toLowerCase(Locale.ROOT)).executes(ctx -> give(ctx.getSource(), eyes)));
        }
        var path = Commands.literal("path").requires(s -> s.hasPermission(Cmd.CHEATS));
        for (RinnePath one : RinnePath.values()) {
            path.then(Commands.literal(one.key()).executes(ctx -> turn(ctx.getSource(), one)));
        }
        var use = Commands.literal("use").requires(s -> s.hasPermission(Cmd.CHEATS));
        String[] keys = {"first", "second", "eye_first", "eye_second"};
        for (int which = 0; which < keys.length; which++) {
            int key = which;
            use.then(Commands.literal(keys[which]).executes(ctx -> use(ctx.getSource(), key, 2))
                    .then(Commands.argument("ticks", IntegerArgumentType.integer(1, 600)).executes(ctx -> use(ctx.getSource(), key, IntegerArgumentType.getInteger(ctx, "ticks")))));
        }
        var beast = Commands.literal("beast").requires(s -> s.hasPermission(Cmd.CHEATS));
        for (com.noirm.rinnegan.BeastKind kind : com.noirm.rinnegan.BeastKind.values()) {
            beast.then(Commands.literal(kind.key()).executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                com.noirm.player.ShinobiCapability.get(player).ifPresent(data -> com.noirm.rinnegan.RinneBeasts.call(player, data, kind));
                return 1;
            }));
        }
        var meet = Commands.literal("meet").requires(s -> s.hasPermission(Cmd.CHEATS));
        for (com.noirm.rinnegan.RinneNpcs.Kind kind : new com.noirm.rinnegan.RinneNpcs.Kind[] {com.noirm.rinnegan.RinneNpcs.Kind.WILD, com.noirm.rinnegan.RinneNpcs.Kind.MADARA, com.noirm.rinnegan.RinneNpcs.Kind.NAGATO, com.noirm.rinnegan.RinneNpcs.Kind.STRANGER}) {
            String key = kind == com.noirm.rinnegan.RinneNpcs.Kind.WILD ? "ninja" : kind.name().toLowerCase(Locale.ROOT);
            meet.then(Commands.literal(key).executes(ctx -> meet(ctx.getSource(), kind)));
        }
        var master = Commands.argument("percent", IntegerArgumentType.integer(0, 100)).executes(ctx -> master(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "percent"), null));
        for (RinnePath one : RinnePath.values()) {
            master.then(Commands.literal(one.key()).executes(ctx -> master(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "percent"), one)));
        }
        var comes = Commands.literal("comes").requires(s -> s.hasPermission(Cmd.CHEATS));
        for (String who : com.noirm.rinnegan.RinneCalls.WHO) {
            comes.then(Commands.literal(who).executes(ctx -> comes(ctx.getSource(), who)));
        }
        event.getDispatcher().register(Commands.literal("noirm").then(root.then(comes).then(cheats).then(path).then(use).then(beast).then(meet)
                .then(Commands.literal("master").requires(s -> s.hasPermission(Cmd.CHEATS)).then(master))
                .then(Commands.literal("centre").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> centre(ctx.getSource())))
                .then(Commands.literal("stir").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> stir(ctx.getSource())))
                .then(Commands.literal("dream").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("night", IntegerArgumentType.integer(1, Rinnegan.NIGHTS.length)).executes(ctx ->
                                dream(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "night")))))
                .then(Commands.literal("sage").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> sage(ctx.getSource())))
                .then(Commands.literal("open").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> open(ctx.getSource(), false))
                        .then(Commands.literal("fight").executes(ctx -> open(ctx.getSource(), true))))
                .then(Commands.literal("rested").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> rested(ctx.getSource())))
                .then(Commands.literal("push").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("strength", FloatArgumentType.floatArg(0f, 2f)).executes(ctx ->
                                push(ctx.getSource(), FloatArgumentType.getFloat(ctx, "strength")))))
                .then(Commands.literal("trade").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> trade(ctx.getSource())))
                .then(Commands.literal("feed").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("chakra", FloatArgumentType.floatArg(1f, 1000f)).executes(ctx ->
                                        feed(ctx.getSource(), FloatArgumentType.getFloat(ctx, "chakra"), Nature.FIRE))
                                .then(Commands.argument("nature", StringArgumentType.word()).suggests((ctx, b) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(Nature.values()).map(n -> n.name().toLowerCase(Locale.ROOT)), b)).executes(ctx ->
                                        feed(ctx.getSource(), FloatArgumentType.getFloat(ctx, "chakra"), nature(StringArgumentType.getString(ctx, "nature")))))))
                .then(doors()).then(Commands.literal("keep").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("number", IntegerArgumentType.integer(1, DoorPlaces.KEEPS)).executes(ctx ->
                                keep(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "number")))))
                .then(Commands.literal("moon").executes(ctx -> ctx.getSource().hasPermission(Cmd.CHEATS) ? moon(ctx.getSource(), null, 0f) : Cmd.fail(ctx.getSource(), "command.noirm.rinnegan.moon.none"))
                        .then(Commands.literal("massive").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> moon(ctx.getSource(), null, 1f)))
                        .then(Commands.literal("rise").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> rise(ctx.getSource())))
                        .then(Commands.literal("go").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> KeptMoons.leave(Cmd.player(ctx.getSource())) ? 1 : Cmd.fail(ctx.getSource(), "command.noirm.rinnegan.moon.none")))
                        .then(Commands.literal("gone").executes(ctx -> KeptMoons.letGo(Cmd.player(ctx.getSource())) ? Cmd.ok(ctx.getSource(), "command.noirm.rinnegan.moon.gone")
                                : Cmd.fail(ctx.getSource(), "command.noirm.rinnegan.moon.none")))
                        .then(Commands.argument("over", Vec3Argument.vec3()).requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> moon(ctx.getSource(), Vec3Argument.getVec3(ctx, "over"), 0f))))));
    }

    /** One of the two keys (or, crouched, the eyes' own two), held for so long. */
    private static int use(CommandSourceStack source, int which, int ticks) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        com.noirm.player.ShinobiCapability.get(player).ifPresent(data -> RinneArts.use(player, data, which, ticks));
        return 1;
    }

    /** One of the few who have it too, a little way in front of you. */
    private static int meet(CommandSourceStack source, com.noirm.rinnegan.RinneNpcs.Kind kind) throws CommandSyntaxException {
        Vec3 at = Cmd.inFront(source, 14);
        var level = source.getLevel();
        net.minecraft.core.BlockPos ground = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, net.minecraft.core.BlockPos.containing(at));
        net.minecraft.core.BlockPos spot = Math.abs(ground.getY() - at.y) < 12 ? ground : net.minecraft.core.BlockPos.containing(at);
        var one = com.noirm.rinnegan.RinneNpcs.spawn(level, kind, spot);
        return one == null ? Cmd.fail(source, "command.noirm.rinnegan.meet_nobody") : Cmd.ok(source, "command.noirm.rinnegan.met", one.getDisplayName());
    }

    /** Whoever the world would send you some day, now. */
    private static int comes(CommandSourceStack source, String who) throws CommandSyntaxException {
        return switch (com.noirm.rinnegan.RinneCalls.call(Cmd.player(source), who)) {
            case COMES -> Cmd.ok(source, "command.noirm.rinnegan.comes", who);
            case NO_VILLAGE -> Cmd.fail(source, "command.noirm.rinnegan.comes.no_village");
            case NO_REASON -> Cmd.fail(source, "command.noirm.rinnegan.comes.none");
        };
    }

    private static LiteralArgumentBuilder<CommandSourceStack> doors() {
        String[] names = {"world", "end", "home", "1", "2", "3"};
        var door = Commands.literal("door").requires(s -> s.hasPermission(Cmd.CHEATS));
        for (int i = 0; i < names.length; i++) {
            int which = i;
            door.then(Commands.literal(names[i]).executes(ctx -> door(ctx.getSource(), which)));
        }
        return door;
    }

    private static int door(CommandSourceStack source, int which) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        DoorPlaces.Place place = DoorPlaces.of(player, Cmd.data(source).eyes().rinne()).get(which);
        if (!place.known()) {
            return Cmd.fail(source, "message.noirm.rinnegan.door.unseen");
        }
        return RinneDoors.open(player, place, RinneDoors.STAYS_LONG) != null ? Cmd.ok(source, "command.noirm.rinnegan.door", RinneDoors.name(place))
                : Cmd.fail(source, "command.noirm.rinnegan.no_door");
    }

    private static int keep(CommandSourceStack source, int number) throws CommandSyntaxException {
        RinneDoors.keep(Cmd.player(source), Cmd.data(source), 2 + number);
        return 1;
    }

    private static int show(CommandSourceStack source) throws CommandSyntaxException {
        ShinobiData data = Cmd.data(source);
        RinneData rinne = data.eyes().rinne();
        if (!rinne.has()) {
            boolean[] needs = Rinnegan.needs(data);
            int have = (needs[0] ? 1 : 0) + (needs[1] ? 1 : 0) + (needs[2] ? 1 : 0);
            return Cmd.ok(source, rinne.stirred() >= 0 ? "command.noirm.rinnegan.stirs" : "command.noirm.rinnegan.needs", have);
        }
        return Cmd.ok(source, "command.noirm.rinnegan.show", Component.translatable("command.noirm.rinnegan.eyes." + rinne.eyes().key()),
                Component.translatable("path.noirm." + rinne.path().key()), Math.round(rinne.paid() / 2 * 10) / 10f);
    }

    private static int give(CommandSourceStack source, RinneData.Eyes eyes) throws CommandSyntaxException {
        Rinnegan.give(Cmd.player(source), Cmd.data(source), eyes);
        return Cmd.ok(source, "command.noirm.rinnegan.given", Component.translatable("command.noirm.rinnegan.eyes." + eyes.key()));
    }

    private static int turn(CommandSourceStack source, RinnePath path) throws CommandSyntaxException {
        ShinobiData data = Cmd.data(source);
        if (!data.eyes().rinne().has()) {
            return Cmd.fail(source, "command.noirm.rinnegan.none");
        }
        Rinnegan.turn(Cmd.player(source), data, path);
        return Cmd.ok(source, "command.noirm.rinnegan.turned", Component.translatable("path.noirm." + path.key()));
    }

    /** How well one path (or all seven, and the eyes' own powers) is known, 0 to 100. */
    private static int master(CommandSourceStack source, int percent, RinnePath only) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        com.noirm.rinnegan.RinneMastery.set(player, Cmd.data(source), percent / 100f, only);
        return Cmd.ok(source, "command.noirm.rinnegan.master", only == null ? net.minecraft.network.chat.Component.translatable("command.noirm.rinnegan.master_all")
                : net.minecraft.network.chat.Component.translatable("path.noirm." + only.key()), com.noirm.rinnegan.RinneMastery.rings(percent / 100f));
    }

    private static int centre(CommandSourceStack source) throws CommandSyntaxException {
        com.noirm.rinnegan.RinneCentre.toggle(Cmd.player(source), Cmd.data(source));
        return 1;
    }

    private static int stir(CommandSourceStack source) throws CommandSyntaxException {
        Rinnegan.stir(Cmd.player(source), Cmd.data(source));
        return Cmd.ok(source, "command.noirm.rinnegan.stirred", Rinnegan.DAYS);
    }

    private static int dream(CommandSourceStack source, int night) throws CommandSyntaxException {
        Rinnegan.dream(Cmd.player(source), night - 1);
        return 1;
    }

    private static int sage(CommandSourceStack source) throws CommandSyntaxException {
        com.noirm.rinnegan.SageGift.meet(Cmd.player(source), Cmd.data(source));
        return 1;
    }

    private static int open(CommandSourceStack source, boolean fight) throws CommandSyntaxException {
        Rinnegan.open(Cmd.player(source), Cmd.data(source), fight);
        return 1;
    }

    private static int rested(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        Rinnegan.rested(player, Cmd.data(source));
        return Cmd.ok(source, "command.noirm.rinnegan.rested");
    }

    private static int push(CommandSourceStack source, float strength) throws CommandSyntaxException {
        RinneArts.push(source.getEntity() instanceof net.minecraft.world.entity.LivingEntity living ? living : Cmd.player(source), Math.min(1f, strength), 1f, Math.max(0f, strength - 1f));
        return 1;
    }

    private static int trade(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        Entity seen = RinneTrade.seen(player, RinneTrade.RANGE);
        return seen != null && !RinneTrade.tooBig(seen) && RinneTrade.start(player, player, seen) ? Cmd.ok(source, "command.noirm.rinnegan.traded")
                : Cmd.fail(source, "command.noirm.rinnegan.trade_nobody");
    }

    private static Nature nature(String name) {
        return Arrays.stream(Nature.values()).filter(n -> n.name().equalsIgnoreCase(name)).findFirst().orElse(Nature.FIRE);
    }

    private static int feed(CommandSourceStack source, float chakra, Nature nature) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        RinneHunger.feed(player, chakra, Vfx.palette(nature).mid());
        return Cmd.ok(source, "command.noirm.rinnegan.fed", Math.round(chakra), Math.round(RinneHunger.hoard(player)));
    }

    /** The one that hangs there leaves for good; without one, theirs is in the sky at once. */
    private static int rise(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        LittleMoon have = LittleMoon.of(player);
        return (have != null ? have.rise(player) : KeptMoons.keep(player)) ? 1 : Cmd.fail(source, "message.noirm.rinnegan.moon.one");
    }

    private static int moon(CommandSourceStack source, Vec3 over, float grown) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        LittleMoon have = LittleMoon.of(player);
        if (have != null && have.phase() == LittleMoon.Phase.WHOLE) {
            have.bringDown(over != null ? over : RinneArts.aim(player, 90));
        } else if (have == null) {
            LittleMoon.call(player, over != null ? over : RinneArts.aim(player, 70), 1f, grown);
        }
        return 1;
    }
}
