package com.noirm.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.noirm.Noirm;
import com.noirm.summon.ContractScrollItem;
import com.noirm.summon.SummonContract;
import com.noirm.summon.SummonContracts;
import com.noirm.summon.SummonData;
import com.noirm.summon.Summons;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * {@code /noirm summon} (wave "Jiraiya"): contract scrolls, signing, calling a size tier, the partner's level, reverse
 * summoning and the elders' seat. Everything but {@code dismiss} needs cheats.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class SummonCommand {
    private static final SuggestionProvider<CommandSourceStack> CONTRACTS = (ctx, builder) ->
            SharedSuggestionProvider.suggestResource(SummonContracts.all().keySet(), builder);
    private static final SuggestionProvider<CommandSourceStack> SIZES = (ctx, builder) ->
            SharedSuggestionProvider.suggest(SummonContract.SIZES, builder);

    private SummonCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("summon")
                .then(Commands.literal("contract").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .executes(ctx -> contract(ctx.getSource(), SummonContracts.TOADS))
                        .then(Commands.argument("contract", ResourceLocationArgument.id()).suggests(CONTRACTS)
                                .executes(ctx -> contract(ctx.getSource(), ResourceLocationArgument.getId(ctx, "contract")))))
                .then(Commands.literal("sign").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .executes(ctx -> sign(ctx.getSource(), SummonContracts.TOADS))
                        .then(Commands.argument("contract", ResourceLocationArgument.id()).suggests(CONTRACTS)
                                .executes(ctx -> sign(ctx.getSource(), ResourceLocationArgument.getId(ctx, "contract")))))
                .then(Commands.literal("call").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("size", StringArgumentType.word()).suggests(SIZES)
                                .executes(ctx -> call(ctx.getSource(), StringArgumentType.getString(ctx, "size")))))
                .then(Commands.literal("dismiss").executes(ctx -> dismiss(ctx.getSource())))
                .then(Commands.literal("partner").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("level", IntegerArgumentType.integer(1, 10))
                                .executes(ctx -> partner(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "level"), -1))
                                .then(Commands.argument("mood", IntegerArgumentType.integer(0, 100))
                                        .executes(ctx -> partner(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "level"),
                                                IntegerArgumentType.getInteger(ctx, "mood"))))))
                .then(Commands.literal("home").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> home(ctx.getSource())))
                .then(Commands.literal("elders").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> elders(ctx.getSource())))));
    }

    private static int contract(CommandSourceStack source, ResourceLocation id) throws CommandSyntaxException {
        if (SummonContracts.get(id) == null) {
            return Cmd.fail(source, "command.noirm.summon.unknown", id.toString());
        }
        ServerPlayer player = Cmd.player(source);
        if (!player.getInventory().add(ContractScrollItem.of(id))) {
            player.drop(ContractScrollItem.of(id), false);
        }
        return Cmd.ok(source, "command.noirm.summon.contract", Component.translatable(SummonContracts.get(id).name()));
    }

    private static int sign(CommandSourceStack source, ResourceLocation id) throws CommandSyntaxException {
        SummonData data = Summons.data(Cmd.player(source));
        if (SummonContracts.get(id) == null || data == null) {
            return Cmd.fail(source, "command.noirm.summon.unknown", id.toString());
        }
        data.sign(id.toString());
        Cmd.data(source).markDirty();
        return Cmd.ok(source, "command.noirm.summon.signed", Component.translatable(SummonContracts.get(id).name()));
    }

    private static int call(CommandSourceStack source, String size) throws CommandSyntaxException {
        int tier = SummonContract.SIZES.indexOf(size);
        if (tier < 0) {
            return Cmd.fail(source, "command.noirm.summon.unknown", size);
        }
        ServerPlayer player = Cmd.player(source);
        SummonData data = Summons.data(player);
        ResourceLocation contract = Summons.contractOf(player);
        if (contract == null) {
            contract = SummonContracts.TOADS;
            data.sign(contract.toString());
        }
        SummonContract c = SummonContracts.get(contract);
        SummonContract.Tier t = c == null ? null : c.tier(size).orElse(null);
        if (t == null) {
            return Cmd.fail(source, "command.noirm.summon.unknown", size);
        }
        Entity e = t.permanent() ? Summons.callPartner(player, contract, t) : null;
        if (!t.permanent()) {
            // a cheat: this exact tier, free, whatever the bond or the luck
            e = Summons.spawnTierForCommand(player, t);
        }
        return e == null ? 0 : Cmd.ok(source, "command.noirm.summon.called", size);
    }

    private static int dismiss(CommandSourceStack source) throws CommandSyntaxException {
        return Summons.dismiss(Cmd.player(source)) ? Cmd.ok(source, "command.noirm.summon.dismissed") : 0;
    }

    private static int partner(CommandSourceStack source, int level, int mood) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        SummonData data = Summons.data(player);
        if (data.partnerContract.isEmpty()) {
            data.sign(SummonContracts.TOADS.toString());
            Summons.callPartner(player, SummonContracts.TOADS, null);
        }
        data.partnerLevel = level;
        data.partnerXp = 0;
        if (mood >= 0) {
            data.partnerMood = mood;
        }
        data.partnerHurtUntil = 0;
        var toad = Summons.partner(player);
        if (toad != null) {
            toad.setToadLevel(level);
            toad.setHealth(toad.getMaxHealth());
            toad.setMood(data.partnerMood);
        }
        Cmd.data(source).markDirty();
        return Cmd.ok(source, "command.noirm.summon.partner", data.partnerName, level, Math.round(data.partnerMood));
    }

    private static int home(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        Summons.data(player).sign(SummonContracts.TOADS.toString());
        return Summons.reverseSummon(player) ? 1 : 0;
    }

    private static int elders(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        var seat = com.noirm.jiraiya.ToadSage.buildSeat(player.serverLevel(), player.blockPosition().relative(player.getDirection(), 14));
        return Cmd.ok(source, "command.noirm.summon.elders", seat.getX(), seat.getY(), seat.getZ());
    }
}
