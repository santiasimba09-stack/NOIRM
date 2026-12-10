package com.noirm.command;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.science.ChakraGauge;
import com.noirm.science.Machines;
import com.noirm.science.PotentialScan;
import com.noirm.science.Science;
import com.noirm.science.ScienceData;
import com.noirm.science.SimRecords;
import com.noirm.science.Simulator;
import com.noirm.science.TechAge;
import com.noirm.science.TechViews;
import com.noirm.science.TrainingGear;
import com.noirm.bounty.NinjaClass;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Science that trains (docs/WAVE_SCIENCE.md): a command for every detail, for testing.
 * <ul>
 *   <li>{@code /noirm gauge} — your gauge reading (screen and chat); {@code gauge <player>}, {@code gauge look} (the
 *   ninja you look at, recorded for the simulator) (cheats)</li>
 *   <li>{@code /noirm scan [player]} — a potential scan that reveals, as the machine does (cheats)</li>
 *   <li>{@code /noirm sim} — the records; {@code sim record} (the ninja you look at), {@code sim start <n> [arena]
 *   [count] [level %] [crew]}, {@code sim leave}, {@code sim pin|unpin|forget <n>}, {@code sim win}, {@code sim clear}</li>
 *   <li>{@code /noirm gear} — training gear state; {@code gear weights <0-5>}, {@code gear drain <on|off>},
 *   {@code gear blindfold}, {@code gear drop} (cheats)</li>
 *   <li>{@code /noirm reflex [start|stop]}, {@code /noirm press [start|hit <0-100>|stop]}</li>
 *   <li>{@code /noirm tech} — the last tech training and every master's view; {@code tech use <what>}, {@code tech clear}
 *   (cheats); {@code /noirm world tech [classic|modern]} (cheats)</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class ScienceCommand {
    private static final String[] ARENAS = Arrays.stream(Simulator.Arena.values()).map(Simulator.Arena::key).toArray(String[]::new);
    private static final String[] TECH = {"gauge", "scan", "sim", "drug", "reflex", "press", "weighted_suit", "drain_band"};

    private ScienceCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var d = event.getDispatcher();
        d.register(Commands.literal("noirm").then(gaugeNode()).then(scanNode()).then(simNode()).then(gearNode())
                .then(reflexNode()).then(pressNode()).then(techNode()));
        d.register(Commands.literal("noirm").then(Commands.literal("world").requires(s -> s.hasPermission(Cmd.CHEATS))
                .then(Commands.literal("tech").executes(ctx -> worldTech(ctx.getSource(), null))
                        .then(Commands.argument("age", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(TechAge.values()).map(TechAge::key), b))
                                .executes(ctx -> worldTech(ctx.getSource(), StringArgumentType.getString(ctx, "age")))))));
    }

    // ---------------------------------------------------------------- the trees

    private static LiteralArgumentBuilder<CommandSourceStack> gaugeNode() {
        return Commands.literal("gauge")
                .executes(ctx -> gauge(ctx.getSource(), null))
                .then(Commands.literal("look").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .executes(ctx -> gaugeLook(ctx.getSource())))
                .then(Commands.argument("player", EntityArgument.player()).requires(s -> s.hasPermission(Cmd.CHEATS))
                        .executes(ctx -> gauge(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> scanNode() {
        return Commands.literal("scan").requires(s -> s.hasPermission(Cmd.CHEATS))
                .executes(ctx -> scan(ctx.getSource(), Cmd.player(ctx.getSource())))
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(ctx -> scan(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> simNode() {
        return Commands.literal("sim")
                .executes(ctx -> records(ctx.getSource()))
                .then(Commands.literal("records").executes(ctx -> records(ctx.getSource())))
                .then(Commands.literal("record").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> recordLook(ctx.getSource())))
                .then(Commands.literal("start").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("n", IntegerArgumentType.integer(1, SimRecords.MAX))
                                .executes(ctx -> start(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "n"), "grid", 1, 100, false))
                                .then(Commands.argument("arena", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(ARENAS, b))
                                        .executes(ctx -> start(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "n"),
                                                StringArgumentType.getString(ctx, "arena"), 1, 100, false))
                                        .then(Commands.argument("count", IntegerArgumentType.integer(1, Simulator.MAX_COPIES))
                                                .executes(ctx -> start(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "n"),
                                                        StringArgumentType.getString(ctx, "arena"), IntegerArgumentType.getInteger(ctx, "count"), 100, false))
                                                .then(Commands.argument("level", IntegerArgumentType.integer(75, 150))
                                                        .executes(ctx -> start(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "n"),
                                                                StringArgumentType.getString(ctx, "arena"), IntegerArgumentType.getInteger(ctx, "count"),
                                                                IntegerArgumentType.getInteger(ctx, "level"), false))
                                                        .then(Commands.argument("crew", BoolArgumentType.bool())
                                                                .executes(ctx -> start(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "n"),
                                                                        StringArgumentType.getString(ctx, "arena"), IntegerArgumentType.getInteger(ctx, "count"),
                                                                        IntegerArgumentType.getInteger(ctx, "level"), BoolArgumentType.getBool(ctx, "crew")))))))))
                .then(Commands.literal("leave").executes(ctx -> leave(ctx.getSource())))
                .then(Commands.literal("pin").then(recordArg().executes(ctx -> pin(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "n"), true))))
                .then(Commands.literal("unpin").then(recordArg().executes(ctx -> pin(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "n"), false))))
                .then(Commands.literal("forget").then(recordArg().executes(ctx -> forget(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "n")))))
                .then(Commands.literal("win").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> win(ctx.getSource())))
                .then(Commands.literal("clear").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> clearRecords(ctx.getSource())));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, Integer> recordArg() {
        return Commands.argument("n", IntegerArgumentType.integer(1, SimRecords.MAX));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> gearNode() {
        return Commands.literal("gear")
                .executes(ctx -> gear(ctx.getSource()))
                .then(Commands.literal("weights").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("level", IntegerArgumentType.integer(0, TrainingGear.SUIT_MAX))
                                .executes(ctx -> weights(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "level")))))
                .then(Commands.literal("drain").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.literal("on").executes(ctx -> drain(ctx.getSource(), true)))
                        .then(Commands.literal("off").executes(ctx -> drain(ctx.getSource(), false))))
                .then(Commands.literal("blindfold").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> blindfold(ctx.getSource())))
                .then(Commands.literal("drop").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> drop(ctx.getSource())));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> reflexNode() {
        return Commands.literal("reflex")
                .executes(ctx -> reflexInfo(ctx.getSource()))
                .then(Commands.literal("start").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> reflexStart(ctx.getSource())))
                .then(Commands.literal("stop").executes(ctx -> reflexStop(ctx.getSource())));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> pressNode() {
        return Commands.literal("press")
                .executes(ctx -> pressInfo(ctx.getSource()))
                .then(Commands.literal("start").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> pressStart(ctx.getSource())))
                .then(Commands.literal("hit").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("at", IntegerArgumentType.integer(0, 100))
                                .executes(ctx -> pressHit(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "at")))))
                .then(Commands.literal("stop").executes(ctx -> pressStop(ctx.getSource())));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> techNode() {
        return Commands.literal("tech")
                .executes(ctx -> tech(ctx.getSource()))
                .then(Commands.literal("use").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("what", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(TECH, b))
                                .executes(ctx -> techUse(ctx.getSource(), StringArgumentType.getString(ctx, "what")))))
                .then(Commands.literal("clear").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> techClear(ctx.getSource())));
    }

    // ---------------------------------------------------------------- gauge and scan

    static int gauge(CommandSourceStack source, ServerPlayer target) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        LivingEntity who = target == null ? player : target;
        ChakraGauge.use(player, who);
        for (Component line : ChakraGauge.lines(ChakraGauge.read(player, who))) {
            source.sendSuccess(() -> line, false);
        }
        return 1;
    }

    static int gaugeLook(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        LivingEntity target = Cmd.lookedAt(player, LivingEntity.class, 32);
        if (target == null) {
            return Cmd.fail(source, "command.noirm.science.no_target");
        }
        return gaugeOf(source, player, target);
    }

    private static int gaugeOf(CommandSourceStack source, ServerPlayer player, LivingEntity target) {
        ChakraGauge.use(player, target);
        for (Component line : ChakraGauge.lines(ChakraGauge.read(player, target))) {
            source.sendSuccess(() -> line, false);
        }
        return 1;
    }

    static int scan(CommandSourceStack source, ServerPlayer target) {
        PotentialScan.Result result = PotentialScan.scan(target, true);
        if (source.getEntity() instanceof ServerPlayer viewer) {
            com.noirm.science.SciencePackets.sendScan(viewer, result);
        }
        for (Component line : PotentialScan.lines(result)) {
            source.sendSuccess(() -> line, false);
        }
        return 1;
    }

    // ---------------------------------------------------------------- the simulator

    static int records(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        List<SimRecords.Record> list = SimRecords.list(player);
        if (list.isEmpty()) {
            return Cmd.ok(source, "command.noirm.sim.none");
        }
        source.sendSuccess(() -> Component.translatable("command.noirm.sim.header", list.size(), SimRecords.MAX)
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), false);
        for (int i = 0; i < list.size(); i++) {
            SimRecords.Record r = list.get(i);
            int n = i + 1;
            String run = "/noirm sim start " + n;
            MutableComponent line = Component.translatable("command.noirm.sim.line", n, r.name(), NinjaClass.tag(r.classCode()),
                            Math.round(r.power()), r.wins(), r.losses(), r.bestTicks() > 0 ? Simulator.formatTime(r.bestTicks()) : "—")
                    .withStyle(s -> s.withColor(ChatFormatting.GRAY)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, run))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(run))));
            if (r.pinned()) {
                line.append(Component.literal(" ★").withStyle(ChatFormatting.GOLD));
            }
            source.sendSuccess(() -> line, false);
        }
        return list.size();
    }

    static int recordLook(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        SparringNinja ninja = Cmd.lookedAt(player, SparringNinja.class, 32);
        if (ninja == null) {
            return Cmd.fail(source, "command.noirm.science.no_target");
        }
        if (!SimRecords.recordable(player, ninja)) {
            return Cmd.fail(source, "command.noirm.sim.not_recordable", ninja.getDisplayName());
        }
        SimRecords.record(player, ninja, "command");
        return Cmd.ok(source, "command.noirm.sim.recorded", ninja.getDisplayName());
    }

    static int start(CommandSourceStack source, int n, String arenaKey, int count, int levelPct, boolean crew) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        Simulator.Arena arena = Simulator.Arena.byKey(arenaKey.toLowerCase(Locale.ROOT));
        if (arena == null) {
            return Cmd.fail(source, "command.noirm.sim.unknown_arena", arenaKey);
        }
        int level = 0;
        for (int i = 0; i < Simulator.LEVELS.length; i++) {
            if (Math.abs(Simulator.LEVELS[i] * 100 - levelPct) < Math.abs(Simulator.LEVELS[level] * 100 - levelPct)) {
                level = i;
            }
        }
        Simulator.Result result = Simulator.start(player, n - 1, arena, count, level, crew);
        if (result != Simulator.Result.OK) {
            return Cmd.fail(source, "sim.noirm.result." + result.name().toLowerCase(Locale.ROOT));
        }
        return 1;
    }

    static int leave(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (!Simulator.inSession(player)) {
            return Cmd.fail(source, "command.noirm.sim.not_in");
        }
        Simulator.end(player, false, "eject");
        return Cmd.ok(source, "command.noirm.sim.left");
    }

    static int win(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (!Simulator.inSession(player)) {
            return Cmd.fail(source, "command.noirm.sim.not_in");
        }
        Simulator.end(player, true, "won");
        return Cmd.ok(source, "command.noirm.sim.won");
    }

    static int pin(CommandSourceStack source, int n, boolean pinned) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        SimRecords.Record r = SimRecords.get(player, n - 1);
        if (r == null || !SimRecords.pin(player, n - 1, pinned)) {
            return Cmd.fail(source, "command.noirm.sim.no_record", n);
        }
        return Cmd.ok(source, pinned ? "command.noirm.sim.pinned" : "command.noirm.sim.unpinned", r.name());
    }

    static int forget(CommandSourceStack source, int n) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        SimRecords.Record r = SimRecords.get(player, n - 1);
        if (r == null || !SimRecords.forget(player, n - 1)) {
            return Cmd.fail(source, "command.noirm.sim.no_record", n);
        }
        return Cmd.ok(source, "command.noirm.sim.forgot", r.name());
    }

    static int clearRecords(CommandSourceStack source) throws CommandSyntaxException {
        SimRecords.clear(Cmd.player(source));
        return Cmd.ok(source, "command.noirm.sim.cleared");
    }

    // ---------------------------------------------------------------- training gear

    static int gear(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        int worn = player.getPersistentData().getInt("noirm_suit_ticks") / 20;
        return Cmd.ok(source, "command.noirm.gear.state", TrainingGear.suitLevel(player), worn, TrainingGear.DROP_AFTER_TICKS / 20,
                yesNo(TrainingGear.light(player)), yesNo(!TrainingGear.activeBand(player).isEmpty()), yesNo(TrainingGear.blindfolded(player)));
    }

    private static Component yesNo(boolean yes) {
        return Component.translatable(yes ? "command.noirm.science.yes" : "command.noirm.science.no");
    }

    static int weights(CommandSourceStack source, int level) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (level == 0) {
            if (chest.getItem() instanceof TrainingGear.SuitItem) {
                player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            }
            return Cmd.ok(source, "command.noirm.gear.weights_off");
        }
        if (!(chest.getItem() instanceof TrainingGear.SuitItem)) {
            if (!chest.isEmpty()) {
                player.getInventory().placeItemBackInInventory(chest.copy());
            }
            chest = new ItemStack(Science.WEIGHTED_SUIT.get());
            player.setItemSlot(EquipmentSlot.CHEST, chest);
        }
        TrainingGear.setLevel(chest, level);
        return Cmd.ok(source, "command.noirm.gear.weights", level);
    }

    static int drain(CommandSourceStack source, boolean on) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ItemStack band = ItemStack.EMPTY;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.getItem() instanceof TrainingGear.DrainBandItem) {
                band = stack;
                break;
            }
        }
        if (band.isEmpty()) {
            if (!on) {
                return Cmd.ok(source, "gear.noirm.drain.off");
            }
            band = new ItemStack(Science.DRAIN_BAND.get());
            if (!player.getInventory().add(band)) {
                return Cmd.fail(source, "command.noirm.science.inventory_full");
            }
            band = findBand(player);
        }
        TrainingGear.setActive(band, on);
        return Cmd.ok(source, on ? "gear.noirm.drain.on" : "gear.noirm.drain.off",
                Math.round(TrainingGear.DRAIN_PER_SECOND * 100), TrainingGear.DRAIN_XP);
    }

    private static ItemStack findBand(ServerPlayer player) {
        for (ItemStack stack : player.getInventory().items) {
            if (stack.getItem() instanceof TrainingGear.DrainBandItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    static int blindfold(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        if (head.getItem() instanceof TrainingGear.BlindfoldItem) {
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            return Cmd.ok(source, "command.noirm.gear.blindfold_off");
        }
        if (!head.isEmpty()) {
            player.getInventory().placeItemBackInInventory(head.copy());
        }
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Science.BLINDFOLD.get()));
        return Cmd.ok(source, "command.noirm.gear.blindfold_on");
    }

    static int drop(CommandSourceStack source) throws CommandSyntaxException {
        TrainingGear.dropWeights(Cmd.player(source));
        return 1;
    }

    // ---------------------------------------------------------------- reflex trainer and chakra press

    static int reflexInfo(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        return Cmd.ok(source, "command.noirm.reflex.info", ScienceData.best(player, "Reflex"), ScienceData.count(player, "ReflexRounds"),
                yesNo(Machines.reflexRunning(player)));
    }

    static int reflexStart(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (Machines.reflexRunning(player)) {
            return Cmd.fail(source, "command.noirm.reflex.running");
        }
        BlockPos at = BlockPos.containing(Cmd.inFront(source, 7)).above();
        Machines.startReflex(player, at);
        return 1;
    }

    static int reflexStop(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (!Machines.reflexRunning(player)) {
            return Cmd.fail(source, "command.noirm.reflex.not_running");
        }
        Machines.stopReflex(player, "stop");
        return 1;
    }

    static int pressInfo(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        double[] band = Machines.pressBand(player);
        if (band == null) {
            return Cmd.ok(source, "command.noirm.press.info", ScienceData.best(player, "Press"), ScienceData.count(player, "PressRounds"));
        }
        return Cmd.ok(source, "command.noirm.press.band", Math.round(band[0] * 100), Math.round(band[1] * 100), Math.round(band[3]),
                Math.round(band[4]));
    }

    static int pressStart(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (Machines.pressing(player)) {
            return Cmd.fail(source, "command.noirm.press.running");
        }
        Machines.press(player, player.blockPosition());
        return 1;
    }

    static int pressHit(CommandSourceStack source, int at) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        BlockPos pos = player.blockPosition();
        boolean hit = Machines.pressAt(player, pos, at / 100.0);
        return Cmd.ok(source, hit ? "command.noirm.press.hit" : "command.noirm.press.miss", at);
    }

    static int pressStop(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (!Machines.pressing(player)) {
            return Cmd.fail(source, "command.noirm.press.not_running");
        }
        Machines.stopPress(player, "stop");
        return 1;
    }

    // ---------------------------------------------------------------- tech

    static int tech(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        long last = ScienceData.lastTech(player);
        long now = player.level().getGameTime();
        TechAge age = TechAge.of(player.server);
        Component ageName = Component.translatable("science.noirm.age." + age.key());
        if (last <= 0) {
            source.sendSuccess(() -> Component.translatable("command.noirm.tech.never", ageName).withStyle(ChatFormatting.AQUA), false);
        } else {
            String what = ScienceData.lastTechWhat(player);
            long ago = Math.max(0, now - last) / 20;
            boolean fresh = now - last <= TechViews.WINDOW;
            source.sendSuccess(() -> Component.translatable("command.noirm.tech.last", ageName,
                    Component.translatable("science.noirm.tech." + (what.isEmpty() ? "gauge" : what)), ago,
                    Component.translatable(fresh ? "command.noirm.tech.fresh" : "command.noirm.tech.stale")).withStyle(ChatFormatting.AQUA), false);
        }
        for (Map.Entry<String, TechViews.View> e : TechViews.all().entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            source.sendSuccess(() -> Component.literal("  ").append(Component.translatable("master.noirm." + e.getKey()))
                    .append(": ").append(Component.translatable("command.noirm.tech.view." + e.getValue().key())
                            .withStyle(e.getValue().bond < 0 ? ChatFormatting.RED : e.getValue().bond > 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY)),
                    false);
        }
        return 1;
    }

    static int techUse(CommandSourceStack source, String what) throws CommandSyntaxException {
        ScienceData.usedTech(Cmd.player(source), what);
        return Cmd.ok(source, "command.noirm.tech.used", Component.translatable("science.noirm.tech." + what));
    }

    static int techClear(CommandSourceStack source) throws CommandSyntaxException {
        ScienceData.clearTech(Cmd.player(source));
        return Cmd.ok(source, "command.noirm.tech.cleared");
    }

    static int worldTech(CommandSourceStack source, String key) {
        if (key == null) {
            return Cmd.ok(source, "command.noirm.world.tech", Component.translatable("science.noirm.age." + TechAge.of(source.getServer()).key()));
        }
        TechAge age = TechAge.byKey(key.toLowerCase(Locale.ROOT));
        if (age == null) {
            return Cmd.fail(source, "command.noirm.world.tech_unknown", key);
        }
        TechAge.set(source.getServer(), age);
        return Cmd.ok(source, "command.noirm.world.tech_set", Component.translatable("science.noirm.age." + age.key()));
    }
}
