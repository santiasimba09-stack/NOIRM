package com.noirm.command;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.combat.Duel;
import com.noirm.combat.DuelStyle;
import com.noirm.combat.FightCore;
import com.noirm.combat.StyleHeat;
import com.noirm.player.ShinobiData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The shared fight core (docs/WAVE_FIGHT_CORE.md).
 * <ul>
 *   <li>{@code /noirm duel}: your vanish pips, heat and your style's rhythm, finisher and ultimate</li>
 *   <li>{@code /noirm duel mercy [true|false]}: finishers never kill</li>
 *   <li>{@code /noirm duel heat <0-5>}, {@code pips <0-3>}, {@code shadow <0-100>}, {@code break}, {@code try <moment>}: to try things out (cheats)</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class DuelCommand {
    private DuelCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("duel")
                .executes(ctx -> show(ctx.getSource()))
                .then(Commands.literal("mercy")
                        .executes(ctx -> mercy(ctx.getSource(), !Cmd.data(ctx.getSource()).flow().mercy()))
                        .then(Commands.argument("on", BoolArgumentType.bool())
                                .executes(ctx -> mercy(ctx.getSource(), BoolArgumentType.getBool(ctx, "on")))))
                .then(Commands.literal("heat").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("heat", FloatArgumentType.floatArg(0, StyleHeat.MAX))
                                .executes(ctx -> heat(ctx.getSource(), FloatArgumentType.getFloat(ctx, "heat")))))
                .then(Commands.literal("pips").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("pips", IntegerArgumentType.integer(0, FightCore.MAX_PIPS))
                                .executes(ctx -> pips(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "pips")))))
                .then(Commands.literal("shadow").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("shadow", IntegerArgumentType.integer(0, 100))
                                .executes(ctx -> shadow(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "shadow")))))
                .then(Commands.literal("try").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("moment", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(FightCore.TRIES, b))
                                .executes(ctx -> tryOut(ctx.getSource(), StringArgumentType.getString(ctx, "moment")))))
                .then(Commands.literal("break").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .executes(ctx -> breakPosture(ctx.getSource())))));
    }

    private static int show(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        Duel duel = CombatStates.get(player).duel();
        DuelStyle style = DuelStyle.of(player);
        Cmd.ok(source, "command.noirm.duel.show", duel.pips(), FightCore.MAX_PIPS, Math.round(duel.heat() * 10) / 10f, Math.round(StyleHeat.MAX));
        return Cmd.ok(source, "command.noirm.duel.style", style.tempo(), name(style.finisher()),
                style.ultimate().map(DuelCommand::name).orElse(net.minecraft.network.chat.Component.literal("-")));
    }

    private static net.minecraft.network.chat.Component name(net.minecraft.resources.ResourceLocation scene) {
        return net.minecraft.network.chat.Component.translatable("scene." + scene.getNamespace() + "." + scene.getPath());
    }

    private static int mercy(CommandSourceStack source, boolean on) throws CommandSyntaxException {
        ShinobiData data = Cmd.data(source);
        data.flow().setMercy(on);
        return Cmd.ok(source, on ? "command.noirm.duel.mercy.on" : "command.noirm.duel.mercy.off");
    }

    private static int heat(CommandSourceStack source, float heat) throws CommandSyntaxException {
        StyleHeat.set(Cmd.player(source), heat);
        return Cmd.ok(source, "command.noirm.duel.heat", heat);
    }

    private static int pips(CommandSourceStack source, int pips) throws CommandSyntaxException {
        CombatStates.get(Cmd.player(source)).duel().setPips(pips);
        return Cmd.ok(source, "command.noirm.duel.pips", pips);
    }

    private static int shadow(CommandSourceStack source, int shadow) throws CommandSyntaxException {
        com.noirm.combat.SilentKillingStyle.setShadow(Cmd.player(source), shadow);
        return Cmd.ok(source, "command.noirm.duel.shadow", shadow);
    }

    /** Plays a clash, a vanish, a chase... with whoever you look at. */
    private static int tryOut(CommandSourceStack source, String what) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        LivingEntity target = Cmd.lookedAt(player, LivingEntity.class, 12);
        if (target == null) {
            return Cmd.fail(source, "command.noirm.duel.no_target");
        }
        return FightCore.tryOut(player, target, what) ? Cmd.ok(source, "command.noirm.duel.try", what)
                : Cmd.fail(source, "command.noirm.duel.try_failed", what);
    }

    /** Breaks the posture of whoever you look at, so you can throw the finisher. */
    private static int breakPosture(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        LivingEntity target = Cmd.lookedAt(player, LivingEntity.class, 8);
        if (target == null) {
            return Cmd.fail(source, "command.noirm.duel.no_target");
        }
        CombatSystem.breakPosture(target, player);
        return Cmd.ok(source, "command.noirm.duel.break", target.getDisplayName());
    }
}
