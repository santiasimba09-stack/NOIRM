package com.noirm.command;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.Skills;
import com.noirm.workout.Body;
import com.noirm.workout.Exercise;
import com.noirm.workout.Gains;
import com.noirm.workout.Lift;
import com.noirm.workout.LiftEntity;
import com.noirm.workout.LiftItem;
import com.noirm.workout.Load;
import com.noirm.workout.Weights;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** {@code /noirm body}: what training made of you, and shortcuts to try it (docs/WAVE_TRAINING.md). */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class BodyCommand {
    private BodyCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> set = Commands.literal("set").requires(s -> s.hasPermission(2));
        for (Exercise.Part part : Exercise.Part.values()) {
            set.then(Commands.literal(part.key()).then(Commands.argument("level", FloatArgumentType.floatArg(1f, ShinobiData.MAX_STAT)).executes(ctx -> set(ctx, part))));
        }
        set.then(Commands.literal("all").then(Commands.argument("level", FloatArgumentType.floatArg(1f, ShinobiData.MAX_STAT)).executes(ctx -> set(ctx, null))));
        set.then(Commands.literal("hands").then(Commands.argument("level", FloatArgumentType.floatArg(0f, 200f)).executes(ctx -> {
            ServerPlayer player = Cmd.player(ctx.getSource());
            Body.of(player).setHands(FloatArgumentType.getFloat(ctx, "level"));
            return show(ctx);
        })));
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("body").executes(BodyCommand::show)
                .then(set)
                .then(Commands.literal("rest").requires(s -> s.hasPermission(2)).executes(ctx -> {
                    ServerPlayer player = Cmd.player(ctx.getSource());
                    Body.of(player).rest();
                    Gains.eat(player, 1000f, true);
                    Gains.sleep(player, 1f);
                    return show(ctx);
                }))
                .then(Commands.literal("place").requires(s -> s.hasPermission(2)).then(Commands.argument("kind", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(com.noirm.world.wild.WildTraining.Kind.values()).map(k -> k.key()), b))
                        .executes(BodyCommand::place)))
                .then(Commands.literal("weights").requires(s -> s.hasPermission(2)).then(Commands.argument("kilos", FloatArgumentType.floatArg(1f, 100000f)).executes(ctx -> {
                    ServerPlayer player = Cmd.player(ctx.getSource());
                    ItemStack stack = Weights.WeightsItem.of(FloatArgumentType.getFloat(ctx, "kilos"));
                    player.getInventory().placeItemBackInInventory(stack);
                    return tell(ctx, Component.translatable("command.noirm.body.given", LiftEntity.kilos(FloatArgumentType.getFloat(ctx, "kilos"))));
                })))
                .then(Commands.literal("lift").requires(s -> s.hasPermission(2)).then(Commands.argument("kind", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Lift.all().keySet(), b))
                        .then(Commands.argument("kilos", FloatArgumentType.floatArg(1f, 1000000f)).executes(BodyCommand::lift))))));
    }

    /** Builds one of the wild training places round them. */
    private static int place(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(ctx.getSource());
        for (var kind : com.noirm.world.wild.WildTraining.Kind.values()) {
            if (kind.key().equals(StringArgumentType.getString(ctx, "kind"))) {
                net.minecraft.core.BlockPos at = com.noirm.world.wild.WildTraining.ground(player.serverLevel(), player.blockPosition());
                com.noirm.world.wild.WildTraining.draw(kind, new com.noirm.world.village.VillageCanvas(player.serverLevel(),
                        net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(at.offset(-24, -12, -24), at.offset(24, 28, 24)), at, net.minecraft.world.level.block.Rotation.NONE));
                com.noirm.workout.WildPlaces.built(player, kind, at);
                return 1;
            }
        }
        return 0;
    }

    private static int lift(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(ctx.getSource());
        Lift kind = Lift.get(StringArgumentType.getString(ctx, "kind"));
        float kilos = FloatArgumentType.getFloat(ctx, "kilos");
        if (kind == null) {
            ctx.getSource().sendFailure(Component.translatable("command.noirm.body.no_lift", String.join(", ", Lift.all().keySet())));
            return 0;
        }
        Vec3 ahead = Vec3.directionFromRotation(0f, player.getYRot()).scale(1.2 + kind.size(kilos) * 0.6);
        player.level().addFreshEntity(LiftEntity.make(player.level(), kind, kilos, player.position().add(ahead), player.getYRot()));
        return tell(ctx, Component.translatable("command.noirm.body.given", LiftEntity.kilos(kilos)));
    }

    private static int set(CommandContext<CommandSourceStack> ctx, Exercise.Part part) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(ctx.getSource());
        float to = FloatArgumentType.getFloat(ctx, "level");
        ShinobiCapability.get(player).ifPresent(d -> {
            for (Exercise.Part p : Exercise.Part.values()) {
                if (part == null || part == p) {
                    d.body().setLevel(p, to);
                }
            }
            if (part == null) {
                d.skills().set(Skills.Skill.STRENGTH, to);
                d.skills().set(Skills.Skill.STAMINA, to);
            }
        });
        return show(ctx);
    }

    private static int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(ctx.getSource());
        Body b = Body.of(player);
        for (Exercise.Part p : Exercise.Part.values()) {
            tell(ctx, Component.translatable("command.noirm.body.part", p.label(), Math.round(b.level(p)), Math.round(b.tired(p) * 100f), Math.round(b.sore(p) * 100f)));
        }
        return tell(ctx, Component.translatable("command.noirm.body.most", LiftEntity.kilos(Load.most(player, Exercise.get("deadlift"))), LiftEntity.kilos(Load.most(player, Exercise.get("press"))),
                Math.round(b.hands()), b.streak()));
    }

    private static int tell(CommandContext<CommandSourceStack> ctx, Component text) {
        ctx.getSource().sendSuccess(() -> text, false);
        return 1;
    }
}
