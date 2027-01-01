package com.noirm.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.noirm.Noirm;
import com.noirm.entity.MasterNinja;
import com.noirm.master.MasterData;
import com.noirm.master.MasterSystem;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * {@code /noirm master} commands:
 * <ul>
 *   <li>{@code /noirm master list} — the masters this world knows</li>
 *   <li>{@code /noirm master spawn <id>} — a master in front of you (cheats)</li>
 *   <li>{@code /noirm master pass <id>} — count a master's test as passed (cheats)</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class MasterCommand {
    private static final int CHEATS = 2;

    private static final SuggestionProvider<CommandSourceStack> MASTERS = (ctx, builder) ->
            SharedSuggestionProvider.suggestResource(MasterData.all().keySet(), builder);

    private MasterCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("master")
                .then(Commands.literal("list").executes(ctx -> list(ctx.getSource())))
                .then(Commands.literal("spawn").requires(s -> s.hasPermission(CHEATS))
                        .then(Commands.argument("id", StringArgumentType.greedyString()).suggests(MASTERS)
                                .executes(ctx -> spawn(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                .then(Commands.literal("pass").requires(s -> s.hasPermission(CHEATS))
                        .then(Commands.argument("id", StringArgumentType.greedyString()).suggests(MASTERS)
                                .executes(ctx -> pass(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                .then(Commands.literal("learnall").requires(s -> s.hasPermission(CHEATS))
                        .then(Commands.argument("id", StringArgumentType.greedyString()).suggests(MASTERS)
                                .executes(ctx -> learnAll(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                .then(Commands.literal("reset").requires(s -> s.hasPermission(CHEATS))
                        .executes(ctx -> reset(ctx.getSource())))
                // The canon masters' apprenticeships (docs/WAVE_MASTERS.md)
                .then(Commands.literal("journal").executes(ctx -> journal(ctx.getSource())))
                .then(Commands.literal("bond").requires(s -> s.hasPermission(CHEATS))
                        .then(Commands.argument("master", StringArgumentType.word()).suggests(CANON)
                                .then(Commands.argument("amount", com.mojang.brigadier.arguments.FloatArgumentType.floatArg(-1000, 1000))
                                        .executes(ctx -> bond(ctx.getSource(), StringArgumentType.getString(ctx, "master"),
                                                com.mojang.brigadier.arguments.FloatArgumentType.getFloat(ctx, "amount"))))))
                .then(Commands.literal("arc").requires(s -> s.hasPermission(CHEATS))
                        .then(Commands.argument("master", StringArgumentType.word()).suggests(CANON)
                                .then(Commands.argument("arc", StringArgumentType.word())
                                        .executes(ctx -> arc(ctx.getSource(), StringArgumentType.getString(ctx, "master"),
                                                StringArgumentType.getString(ctx, "arc"))))))
                .then(Commands.literal("step").requires(s -> s.hasPermission(CHEATS))
                        .then(Commands.argument("master", StringArgumentType.word()).suggests(CANON)
                                .executes(ctx -> step(ctx.getSource(), StringArgumentType.getString(ctx, "master")))))
                .then(Commands.literal("memorial").requires(s -> s.hasPermission(CHEATS))
                        .executes(ctx -> memorial(ctx.getSource())))
                .then(Commands.literal("hotspring").requires(s -> s.hasPermission(CHEATS))
                        .executes(ctx -> hotSpring(ctx.getSource())))
                .then(Commands.literal("camp").requires(s -> s.hasPermission(CHEATS))
                        .executes(ctx -> camp(ctx.getSource()))
                        .then(Commands.argument("master", StringArgumentType.word()).suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                        com.noirm.master.MasterCamps.CAMPS.keySet().stream().map(ResourceLocation::getPath), builder))
                                .executes(ctx -> camp(ctx.getSource(), StringArgumentType.getString(ctx, "master")))))
                .then(Commands.literal("day").requires(s -> s.hasPermission(CHEATS))
                        .then(Commands.argument("doing", StringArgumentType.word()).suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                        java.util.stream.Stream.concat(com.noirm.master.MasterLife.DOINGS.stream(), java.util.stream.Stream.of("clock")), builder))
                                .executes(ctx -> day(ctx.getSource(), StringArgumentType.getString(ctx, "doing")))))
                // the clickable answers in chat (choice steps, the impress test, the novel...)
                .then(Commands.literal("choose")
                        .then(Commands.argument("master", net.minecraft.commands.arguments.ResourceLocationArgument.id()).suggests(MASTERS)
                                .then(Commands.argument("option", StringArgumentType.word())
                                        .executes(ctx -> choose(ctx.getSource(), net.minecraft.commands.arguments.ResourceLocationArgument.getId(ctx, "master"),
                                                StringArgumentType.getString(ctx, "option"))))))));
    }

    private static int choose(CommandSourceStack source, ResourceLocation master, String option)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!com.noirm.master.Apprentices.choose(player, master, option)) {
            player.displayClientMessage(Component.translatable("apprentice.noirm.choice_gone").withStyle(net.minecraft.ChatFormatting.GRAY), true);
            return 0;
        }
        return 1;
    }

    /** A small hot spring (a stone pool with a steaming grate) at your feet; Jiraiya's haunt. */
    private static int hotSpring(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var pos = com.noirm.master.MasterRoaming.buildHotSpring(player.serverLevel(), player.blockPosition().relative(player.getDirection(), 3));
        return Cmd.ok(source, "command.noirm.master.hotspring", pos.getX(), pos.getY(), pos.getZ());
    }

    private static final SuggestionProvider<CommandSourceStack> CANON = (ctx, builder) -> SharedSuggestionProvider.suggest(
            MasterData.all().entrySet().stream().filter(e -> com.noirm.master.Apprentices.isCanon(e.getValue()))
                    .map(e -> e.getKey().getPath()).toList(), builder);

    /** Your masters, as the Handbook shows them, in chat. */
    private static int journal(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        for (Component line : com.noirm.master.Apprentices.journal(player)) {
            player.sendSystemMessage(line);
        }
        return 1;
    }

    private static int bond(CommandSourceStack source, String text, float amount) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ResourceLocation id = parse(text);
        var def = id == null ? null : MasterData.get(id);
        if (!com.noirm.master.Apprentices.isCanon(def)) {
            source.sendFailure(Component.translatable("commands.noirm.master.unknown", text));
            return 0;
        }
        ServerPlayer player = source.getPlayerOrException();
        var data = Cmd.data(source);
        com.noirm.master.Apprentices.addBond(player, data, id, amount);
        var rec = com.noirm.master.Apprentices.record(data, id);
        return Cmd.ok(source, "command.noirm.master.bond", Component.translatable(def.name()), Math.round(rec.bond),
                com.noirm.master.Apprentices.tierName(com.noirm.master.Apprentices.tier(rec.bond)));
    }

    private static int arc(CommandSourceStack source, String text, String arcId) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ResourceLocation id = parse(text);
        var def = id == null ? null : MasterData.get(id);
        var arc = com.noirm.master.Apprentices.isCanon(def) ? def.apprentice().arc(arcId).orElse(null) : null;
        if (arc == null) {
            source.sendFailure(Component.translatable("commands.noirm.master.unknown", text + " " + arcId));
            return 0;
        }
        ServerPlayer player = source.getPlayerOrException();
        var data = Cmd.data(source);
        if (!data.masters().passed(id.toString())) {
            MasterSystem.passTest(player, id);
        }
        var rec = com.noirm.master.Apprentices.record(data, id);
        rec.arcsDone.remove(arcId);
        com.noirm.master.Apprentices.startArc(player, data, id, rec, arc);
        return 1;
    }

    private static int step(CommandSourceStack source, String text) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ResourceLocation id = parse(text);
        var def = id == null ? null : MasterData.get(id);
        if (!com.noirm.master.Apprentices.isCanon(def)) {
            source.sendFailure(Component.translatable("commands.noirm.master.unknown", text));
            return 0;
        }
        ServerPlayer player = source.getPlayerOrException();
        var data = Cmd.data(source);
        var rec = com.noirm.master.Apprentices.record(data, id);
        if (com.noirm.master.Apprentices.currentStep(def, rec) == null) {
            source.sendFailure(Component.translatable("command.noirm.master.no_step"));
            return 0;
        }
        com.noirm.master.Apprentices.completeStep(player, data, id, def, rec);
        return 1;
    }

    /** Zabuza's camp, pitched a few steps in front of you, with him at the fire. */
    private static int camp(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        net.minecraft.core.BlockPos fire = player.blockPosition().relative(player.getDirection(), 5);
        com.noirm.master.MistCamp.pitch(player.serverLevel(), fire, player.getDirection().getClockWise(), com.noirm.master.MistCamp.ZABUZA);
        com.noirm.master.MistCamp.attend(player.serverLevel(), fire);
        return Cmd.ok(source, "command.noirm.master.camp");
    }

    /** The place of a master who had none, a few steps in front of you, and who lives there. */
    private static int camp(CommandSourceStack source, String text) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ResourceLocation id = parse(text);
        if (id == null || !com.noirm.master.MasterCamps.CAMPS.containsKey(id)) {
            source.sendFailure(Component.translatable("commands.noirm.master.unknown", text));
            return 0;
        }
        net.minecraft.core.BlockPos fire = player.blockPosition().relative(player.getDirection(), 6);
        com.noirm.master.MasterCamps.pitch(player.serverLevel(), fire, player.getDirection().getOpposite(), id);
        com.noirm.master.MistCamp.attend(player.serverLevel(), fire);
        return Cmd.ok(source, "command.noirm.master.camp_of", Component.translatable(MasterData.get(id).name()));
    }

    /** What the nearest master does from now on, whatever the hour. */
    private static int day(CommandSourceStack source, String doing) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        MasterNinja master = player.serverLevel().getNearestEntity(MasterNinja.class, net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().ignoreLineOfSight().range(48),
                player, player.getX(), player.getY(), player.getZ(), player.getBoundingBox().inflate(48));
        if (master == null || !doing.equals("clock") && !com.noirm.master.MasterLife.DOINGS.contains(doing)) {
            source.sendFailure(Component.translatable("command.noirm.master.nobody"));
            return 0;
        }
        master.life().tell(doing.equals("clock") ? "" : doing);
        return Cmd.ok(source, "command.noirm.master.day", master.getDisplayName(), doing);
    }

    private static int memorial(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        net.minecraft.core.BlockPos base = player.blockPosition().relative(player.getDirection(), 3);
        com.noirm.master.MasterRoaming.buildStone(player.serverLevel(), base);
        return Cmd.ok(source, "command.noirm.master.memorial");
    }

    /** Passes the master's test and learns every lesson at once, skipping their requirements. */
    private static int learnAll(CommandSourceStack source, String text) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ResourceLocation id = parse(text);
        var def = id == null ? null : MasterData.get(id);
        if (def == null) {
            source.sendFailure(Component.translatable("commands.noirm.master.unknown", text));
            return 0;
        }
        ServerPlayer player = source.getPlayerOrException();
        var data = Cmd.data(source);
        if (!data.masters().passed(id.toString())) {
            MasterSystem.passTest(player, id);
        }
        int count = 0;
        for (var lesson : def.lessons()) {
            data.masters().learn(id.toString(), lesson.id());
            if (com.noirm.jutsu.JutsuData.get(lesson.jutsu()) != null && data.jutsu().learn(lesson.jutsu(), false)) {
                data.jutsu().equipIfRoom(lesson.jutsu());
            }
            count++;
        }
        data.markPowersDirty();
        return Cmd.ok(source, "command.noirm.master.learned_all", Component.translatable(def.name()), count);
    }

    /** Forgets every test passed and lesson learned (the jutsu stay; {@code /noirm jutsu forget} removes those). */
    private static int reset(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var data = Cmd.data(source);
        data.masters().clear();
        data.markPowersDirty();
        return Cmd.ok(source, "command.noirm.master.reset");
    }

    /** "might_guy" or "noirm:might_guy". */
    private static ResourceLocation parse(String text) {
        return text.contains(":") ? ResourceLocation.tryParse(text) : ResourceLocation.tryBuild(Noirm.MOD_ID, text);
    }

    private static int list(CommandSourceStack source) {
        if (MasterData.all().isEmpty()) {
            source.sendFailure(Component.translatable("commands.noirm.master.none"));
            return 0;
        }
        MasterData.all().forEach((id, def) -> source.sendSuccess(() -> Component.literal(id + " — ")
                .append(Component.translatable(def.name())).append(" (" + def.lessons().size() + ")"), false));
        return MasterData.all().size();
    }

    private static int spawn(CommandSourceStack source, String text) {
        ResourceLocation id = parse(text);
        if (id == null || MasterData.get(id) == null) {
            source.sendFailure(Component.translatable("commands.noirm.master.unknown", text));
            return 0;
        }
        Vec3 at = source.getPosition();
        if (source.getEntity() != null) {
            Vec3 look = source.getEntity().getViewVector(1f);
            at = at.add(look.x * 3, 0, look.z * 3);
        }
        MasterNinja master = MasterSystem.spawn(source.getLevel(), id, at, source.getRotation().y + 180f);
        if (master == null) {
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.noirm.master.spawned", master.getDisplayName()), true);
        return 1;
    }

    private static int pass(CommandSourceStack source, String text) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ResourceLocation id = parse(text);
        if (id == null || MasterData.get(id) == null) {
            source.sendFailure(Component.translatable("commands.noirm.master.unknown", text));
            return 0;
        }
        ServerPlayer player = source.getPlayerOrException();
        MasterSystem.passTest(player, id);
        return 1;
    }
}
