package com.noirm.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.jutsu.JutsuData;
import com.noirm.player.ShinobiData;
import com.noirm.prosthetic.BodyTech;
import com.noirm.prosthetic.Kote;
import com.noirm.prosthetic.ModuleItem;
import com.noirm.prosthetic.ProstheticData;
import com.noirm.prosthetic.ProstheticData.Side;
import com.noirm.prosthetic.Prosthetics;
import com.noirm.prosthetic.ToolBench;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;
import java.util.Locale;

/**
 * Prosthetic arms, the Kote and the tool bench (docs/WAVE_GENETICS.md G2 part 2):
 * <ul>
 *   <li>{@code /noirm prosthetic} — your arms; {@code lose|regrow <right|left>}, {@code fit <kind> [side]},
 *   {@code module <add|remove> <module>}, {@code integrity <0-100>}, {@code repair}, {@code parts [count]},
 *   {@code give <module>} (cheats)</li>
 *   <li>{@code /noirm kote} — the Kote in your hand and the jutsu you could record; {@code give}, {@code scroll <jutsu>
 *   <tier>}, {@code load <jutsu> <tier>}, {@code fire}, {@code kara} (cheats)</li>
 *   <li>{@code /noirm bench} — the tool bench's menu (needs a bench close by): {@code kote}, {@code module <module>},
 *   {@code record [jutsu]}</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class ProstheticCommand {
    private ProstheticCommand() {}

    private static final String[] SIDES = {"right", "left"};

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("prosthetic")
                .executes(ctx -> status(ctx.getSource()))
                .then(Commands.literal("lose").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("side", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(SIDES, b))
                                .executes(ctx -> lose(ctx.getSource(), StringArgumentType.getString(ctx, "side"), true))))
                .then(Commands.literal("regrow").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("side", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(SIDES, b))
                                .executes(ctx -> lose(ctx.getSource(), StringArgumentType.getString(ctx, "side"), false))))
                .then(Commands.literal("fit").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("kind", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(Prosthetics.Kind.values()).map(Prosthetics.Kind::key), b))
                                .executes(ctx -> fit(ctx.getSource(), StringArgumentType.getString(ctx, "kind"), null))
                                .then(Commands.argument("side", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(SIDES, b))
                                        .executes(ctx -> fit(ctx.getSource(), StringArgumentType.getString(ctx, "kind"),
                                                StringArgumentType.getString(ctx, "side"))))))
                .then(Commands.literal("module").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.literal("add").then(moduleArg().executes(ctx -> module(ctx.getSource(), StringArgumentType.getString(ctx, "module"), true))))
                        .then(Commands.literal("remove").then(moduleArg().executes(ctx -> module(ctx.getSource(), StringArgumentType.getString(ctx, "module"), false)))))
                .then(Commands.literal("integrity").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("value", IntegerArgumentType.integer(0, 100))
                                .executes(ctx -> integrity(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "value")))))
                .then(Commands.literal("repair").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> integrity(ctx.getSource(), 100)))
                .then(Commands.literal("parts").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> parts(ctx.getSource(), 16))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
                                .executes(ctx -> parts(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "count")))))
                .then(Commands.literal("give").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(moduleArg().executes(ctx -> giveModule(ctx.getSource(), StringArgumentType.getString(ctx, "module")))))));

        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("kote")
                .executes(ctx -> koteStatus(ctx.getSource()))
                .then(Commands.literal("give").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> giveKote(ctx.getSource())))
                .then(Commands.literal("scroll").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(jutsuArg().then(tierArg().executes(ctx -> scroll(ctx.getSource(), ResourceLocationArgument.getId(ctx, "jutsu"),
                                StringArgumentType.getString(ctx, "tier"), false)))))
                .then(Commands.literal("load").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(jutsuArg().then(tierArg().executes(ctx -> scroll(ctx.getSource(), ResourceLocationArgument.getId(ctx, "jutsu"),
                                StringArgumentType.getString(ctx, "tier"), true)))))
                .then(Commands.literal("fire").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> fire(ctx.getSource())))
                .then(Commands.literal("kara").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> kara(ctx.getSource())))));

        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("bench")
                .executes(ctx -> bench(ctx.getSource()))
                .then(Commands.literal("kote").executes(ctx -> benchResult(ctx.getSource(), ToolBench.makeKote(Cmd.player(ctx.getSource())))))
                .then(Commands.literal("module").then(moduleArg().executes(ctx -> {
                    Prosthetics.Module m = Prosthetics.Module.byKey(StringArgumentType.getString(ctx, "module"));
                    return m == null ? Cmd.fail(ctx.getSource(), "command.noirm.prosthetic.unknown_module", StringArgumentType.getString(ctx, "module"))
                            : benchResult(ctx.getSource(), ToolBench.makeModule(Cmd.player(ctx.getSource()), m));
                })))
                .then(Commands.literal("make").then(Commands.argument("what", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(com.noirm.science.LabRecipes.ALL.stream()
                                .map(com.noirm.science.LabRecipes.Recipe::key), b))
                        .executes(ctx -> {
                            com.noirm.science.LabRecipes.Recipe r = com.noirm.science.LabRecipes.byKey(StringArgumentType.getString(ctx, "what"));
                            return r == null ? Cmd.fail(ctx.getSource(), "command.noirm.science.unknown_recipe", StringArgumentType.getString(ctx, "what"))
                                    : benchResult(ctx.getSource(), com.noirm.science.LabRecipes.make(Cmd.player(ctx.getSource()), r));
                        })))
                .then(Commands.literal("record").executes(ctx -> benchRecordMenu(ctx.getSource()))
                        .then(Commands.argument("jutsu", ResourceLocationArgument.id())
                                .executes(ctx -> benchResult(ctx.getSource(), ToolBench.record(Cmd.player(ctx.getSource()),
                                        ResourceLocationArgument.getId(ctx, "jutsu"))))))));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> moduleArg() {
        return Commands.argument("module", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(
                Arrays.stream(Prosthetics.Module.values()).map(Prosthetics.Module::key), b));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> jutsuArg() {
        return Commands.argument("jutsu", ResourceLocationArgument.id()).suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                JutsuData.all().keySet().stream().filter(Kote::recordable), b));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> tierArg() {
        return Commands.argument("tier", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(
                Arrays.stream(Kote.Tier.values()).map(Kote.Tier::key), b));
    }

    // ================================================================ /noirm prosthetic

    static int status(CommandSourceStack source) throws CommandSyntaxException {
        ShinobiData data = Cmd.data(source);
        ProstheticData d = data.dna().prosthetics();
        MutableComponent text = Component.translatable("command.noirm.prosthetic.header").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
        for (Side side : Side.values()) {
            Component name = Component.translatable("prosthetic.noirm.side." + side.key());
            ProstheticData.Arm arm = d.arm(side);
            if (!d.lost(side)) {
                text.append("\n ").append(Component.translatable("command.noirm.prosthetic.own", name).withStyle(ChatFormatting.GRAY));
            } else if (arm == null) {
                text.append("\n ").append(Component.translatable("command.noirm.prosthetic.stump", name).withStyle(ChatFormatting.RED));
            } else {
                MutableComponent mods = Component.empty();
                for (String m : arm.modules()) {
                    mods.append(" ").append(Component.translatable("prosthetic.noirm.module." + m));
                }
                Prosthetics.Kind kind = Prosthetics.Kind.byKey(arm.kind);
                text.append("\n ").append(Component.translatable(arm.broken() ? "command.noirm.prosthetic.arm_broken" : "command.noirm.prosthetic.arm",
                        name, Component.translatable("prosthetic.noirm.kind." + arm.kind), Math.round(arm.integrity()),
                        arm.modules().size(), kind == null ? 0 : kind.slots, mods).withStyle(arm.broken() ? ChatFormatting.RED : ChatFormatting.GREEN));
            }
        }
        text.append("\n ").append(Component.translatable("command.noirm.prosthetic.parts", BodyTech.count(Cmd.player(source),
                BodyTech.SCIENTIFIC_PARTS.get())).withStyle(ChatFormatting.DARK_GRAY));
        source.sendSuccess(() -> text, false);
        return 1;
    }

    private static Side side(String key) {
        return Side.byKey(key.toLowerCase(Locale.ROOT));
    }

    private static int lose(CommandSourceStack source, String sideKey, boolean lose) throws CommandSyntaxException {
        Side side = side(sideKey);
        if (side == null) {
            return Cmd.fail(source, "command.noirm.prosthetic.unknown_side", sideKey);
        }
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        boolean done = lose ? Prosthetics.loseArm(player, data, side) : Prosthetics.regrow(player, data, side);
        return done ? Cmd.ok(source, lose ? "command.noirm.prosthetic.lost" : "command.noirm.prosthetic.regrown",
                Component.translatable("prosthetic.noirm.side." + side.key()))
                : Cmd.fail(source, lose ? "command.noirm.prosthetic.already_lost" : "command.noirm.prosthetic.not_lost");
    }

    private static int fit(CommandSourceStack source, String kindKey, String sideKey) throws CommandSyntaxException {
        Prosthetics.Kind kind = Prosthetics.Kind.byKey(kindKey.toLowerCase(Locale.ROOT));
        if (kind == null) {
            return Cmd.fail(source, "command.noirm.prosthetic.unknown_kind", kindKey);
        }
        Side side = sideKey == null ? null : side(sideKey);
        if (sideKey != null && side == null) {
            return Cmd.fail(source, "command.noirm.prosthetic.unknown_side", sideKey);
        }
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        if (side != null && !data.dna().prosthetics().lost(side)) {
            Prosthetics.loseArm(player, data, side); // a test command: take the arm first
        } else if (side == null && !data.dna().prosthetics().any()) {
            Prosthetics.loseArm(player, data, Side.RIGHT);
        }
        Prosthetics.Result r = Prosthetics.fit(player, data, kind, side);
        return r == Prosthetics.Result.OK ? 1 : Cmd.fail(source, "message.noirm.prosthetic.result." + r.name().toLowerCase(Locale.ROOT));
    }

    private static int module(CommandSourceStack source, String key, boolean add) throws CommandSyntaxException {
        Prosthetics.Module m = Prosthetics.Module.byKey(key);
        if (m == null) {
            return Cmd.fail(source, "command.noirm.prosthetic.unknown_module", key);
        }
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        if (!add) {
            return Prosthetics.uninstall(player, data, m) ? Cmd.ok(source, "command.noirm.prosthetic.removed",
                    Component.translatable("prosthetic.noirm.module." + m.key())) : Cmd.fail(source, "command.noirm.prosthetic.no_module");
        }
        Prosthetics.Result r = Prosthetics.install(player, data, m, null);
        return r == Prosthetics.Result.OK ? 1 : Cmd.fail(source, "message.noirm.prosthetic.result." + r.name().toLowerCase(Locale.ROOT));
    }

    private static int integrity(CommandSourceStack source, int value) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        Prosthetics.setIntegrity(player, data, value);
        return Cmd.ok(source, "command.noirm.prosthetic.integrity", value);
    }

    private static int parts(CommandSourceStack source, int count) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ItemStack stack = new ItemStack(BodyTech.SCIENTIFIC_PARTS.get(), count);
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        return Cmd.ok(source, "command.noirm.prosthetic.got_parts", count);
    }

    private static int giveModule(CommandSourceStack source, String key) throws CommandSyntaxException {
        Prosthetics.Module m = Prosthetics.Module.byKey(key);
        if (m == null) {
            return Cmd.fail(source, "command.noirm.prosthetic.unknown_module", key);
        }
        ServerPlayer player = Cmd.player(source);
        ItemStack stack = ModuleItem.of(m);
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        return Cmd.ok(source, "command.noirm.prosthetic.got_module", Component.translatable("prosthetic.noirm.module." + m.key()));
    }

    // ================================================================ /noirm kote

    private static ItemStack heldKote(ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (player.getItemInHand(hand).is(BodyTech.KOTE.get())) {
                return player.getItemInHand(hand);
            }
        }
        return ItemStack.EMPTY;
    }

    private static int koteStatus(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        ItemStack kote = heldKote(player);
        MutableComponent text = Component.translatable("command.noirm.kote.header").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
        if (kote.isEmpty()) {
            text.append("\n ").append(Component.translatable("command.noirm.kote.none").withStyle(ChatFormatting.GRAY));
        } else {
            var list = Kote.loaded(kote);
            text.append("\n ").append(Component.translatable("item.noirm.kote.count", list.size(), Kote.CAPACITY).withStyle(ChatFormatting.GRAY));
            for (int i = 0; i < list.size(); i++) {
                ResourceLocation id = ResourceLocation.tryParse(list.getCompound(i).getString("Jutsu"));
                Kote.Tier tier = Kote.Tier.byKey(list.getCompound(i).getString("Tier"));
                if (id != null && tier != null) {
                    text.append("\n  ").append(com.noirm.prosthetic.KoteScrollItem.line(id, tier));
                }
            }
        }
        text.append("\n ").append(Component.translatable("command.noirm.kote.recordable", ToolBench.recordableKnown(data).size())
                .withStyle(ChatFormatting.GRAY));
        StringBuilder tiers = new StringBuilder();
        for (Kote.Tier t : Kote.Tier.values()) {
            tiers.append(tiers.length() == 0 ? "" : ", ").append(t.key()).append(' ').append(Math.round(t.power * 100)).append('%');
        }
        text.append("\n ").append(Component.translatable("command.noirm.kote.tiers", tiers.toString()).withStyle(ChatFormatting.DARK_GRAY));
        source.sendSuccess(() -> text, false);
        return 1;
    }

    private static int giveKote(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ItemStack stack = new ItemStack(BodyTech.KOTE.get());
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        return Cmd.ok(source, "command.noirm.kote.given");
    }

    private static int scroll(CommandSourceStack source, ResourceLocation id, String tierKey, boolean load) throws CommandSyntaxException {
        Kote.Tier tier = Kote.Tier.byKey(tierKey.toLowerCase(Locale.ROOT));
        if (tier == null) {
            return Cmd.fail(source, "command.noirm.kote.unknown_tier", tierKey);
        }
        if (!Kote.recordable(id)) {
            return Cmd.fail(source, "command.noirm.kote.not_recordable", id.toString());
        }
        ServerPlayer player = Cmd.player(source);
        if (load) {
            ItemStack kote = heldKote(player);
            if (kote.isEmpty()) {
                return Cmd.fail(source, "command.noirm.kote.none");
            }
            return Kote.load(kote, id, tier) ? Cmd.ok(source, "command.noirm.kote.loaded_one", com.noirm.prosthetic.KoteScrollItem.line(id, tier))
                    : Cmd.fail(source, "message.noirm.kote.full");
        }
        ItemStack stack = Kote.scroll(id, tier);
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        return Cmd.ok(source, "command.noirm.kote.got_scroll", com.noirm.prosthetic.KoteScrollItem.line(id, tier));
    }

    private static int fire(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ItemStack kote = heldKote(player);
        if (kote.isEmpty()) {
            return Cmd.fail(source, "command.noirm.kote.none");
        }
        return Kote.fire(player, kote) ? 1 : Cmd.fail(source, "message.noirm.kote.misfire");
    }

    private static int kara(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        var spot = player.blockPosition().relative(player.getDirection(), 8);
        var group = com.noirm.world.wild.WildSpawner.spawn(player.serverLevel(), Noirm.id("kara_cell"), spot, 20f, player.getRandom());
        return group.isEmpty() ? Cmd.fail(source, "command.noirm.kote.kara_failed") : Cmd.ok(source, "command.noirm.kote.kara", group.size());
    }

    // ================================================================ /noirm bench

    private static int bench(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (!ToolBench.near(player)) {
            return Cmd.fail(source, "bench.noirm.result.no_bench");
        }
        ToolBench.menu(player);
        return 1;
    }

    private static int benchRecordMenu(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        if (!ToolBench.near(player)) {
            return Cmd.fail(source, "bench.noirm.result.no_bench");
        }
        ToolBench.recordMenu(player, Cmd.data(source));
        return 1;
    }

    private static int benchResult(CommandSourceStack source, ToolBench.Result result) {
        return result == ToolBench.Result.OK ? Cmd.ok(source, "bench.noirm.result.ok")
                : Cmd.fail(source, "bench.noirm.result." + result.name().toLowerCase(Locale.ROOT));
    }
}
