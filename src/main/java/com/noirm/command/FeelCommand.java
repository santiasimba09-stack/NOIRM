package com.noirm.command;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.impact.FeelSettings;
import com.noirm.impact.Impact;
import com.noirm.impact.ImpactPackets;
import com.noirm.impact.PowerMoments;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;
import java.util.Locale;

/**
 * {@code /noirm feel} (docs/WAVE_UNIQUE_RUNS.md wave 2): your own shake, flash, power-moment and speed-line settings
 * (they live in your client's config, so they're per player), and with cheats every effect on demand: a hit of any
 * weight, a power moment of any form, its exhaustion, the impact frame, a jutsu clash, speed lines.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class FeelCommand {
    private FeelCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        String[] forms = Arrays.stream(PowerMoments.Form.values()).map(PowerMoments.Form::id).toArray(String[]::new);
        LiteralArgumentBuilder<CommandSourceStack> feel = Commands.literal("feel")
                .executes(ctx -> client(ctx.getSource(), "show", ""))
                .then(Commands.literal("shake").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                        .executes(ctx -> client(ctx.getSource(), "shake", String.valueOf(IntegerArgumentType.getInteger(ctx, "percent"))))))
                .then(Commands.literal("flash").then(Commands.argument("on", BoolArgumentType.bool())
                        .executes(ctx -> client(ctx.getSource(), "flash", String.valueOf(BoolArgumentType.getBool(ctx, "on"))))))
                .then(Commands.literal("frames").then(Commands.argument("on", BoolArgumentType.bool())
                        .executes(ctx -> client(ctx.getSource(), "frames", String.valueOf(BoolArgumentType.getBool(ctx, "on"))))))
                .then(Commands.literal("moments").then(Commands.argument("level", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Arrays.stream(FeelSettings.Moments.values())
                                .map(m -> m.name().toLowerCase(Locale.ROOT)), b))
                        .executes(ctx -> client(ctx.getSource(), "moments", StringArgumentType.getString(ctx, "level")))))
                .then(Commands.literal("lines").executes(ctx -> client(ctx.getSource(), "test_lines", ""))
                        .then(Commands.argument("on", BoolArgumentType.bool())
                                .executes(ctx -> client(ctx.getSource(), "lines", String.valueOf(BoolArgumentType.getBool(ctx, "on"))))))
                .then(Commands.literal("director").then(Commands.argument("level", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Arrays.stream(FeelSettings.DirectorLevel.values())
                                .map(m -> m.name().toLowerCase(Locale.ROOT)), b))
                        .executes(ctx -> client(ctx.getSource(), "director", StringArgumentType.getString(ctx, "level")))))
                .then(Commands.literal("drum").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                        .executes(ctx -> client(ctx.getSource(), "drum", String.valueOf(IntegerArgumentType.getInteger(ctx, "percent"))))))
                .then(Commands.literal("camera").then(Commands.argument("on", BoolArgumentType.bool())
                        .executes(ctx -> client(ctx.getSource(), "camera", String.valueOf(BoolArgumentType.getBool(ctx, "on"))))))
                .then(Commands.literal("forget").executes(ctx -> forget(ctx.getSource())))
                .then(cheat("impact").then(Commands.argument("weight", FloatArgumentType.floatArg(0f, 1f))
                        .executes(ctx -> impact(ctx.getSource(), FloatArgumentType.getFloat(ctx, "weight")))))
                .then(cheat("moment").then(Commands.argument("form", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(forms, b))
                        .executes(ctx -> moment(ctx.getSource(), StringArgumentType.getString(ctx, "form"), 1, false))
                        .then(Commands.argument("stage", IntegerArgumentType.integer(1, 9))
                                .executes(ctx -> moment(ctx.getSource(), StringArgumentType.getString(ctx, "form"),
                                        IntegerArgumentType.getInteger(ctx, "stage"), false)))))
                .then(cheat("exhale").then(Commands.argument("form", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(forms, b))
                        .executes(ctx -> moment(ctx.getSource(), StringArgumentType.getString(ctx, "form"), 1, true))))
                .then(cheat("frame").executes(ctx -> frame(ctx.getSource())))
                .then(cheat("clash").executes(ctx -> clash(ctx.getSource())));
        event.getDispatcher().register(Commands.literal("noirm").then(feel));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> cheat(String name) {
        return Commands.literal(name).requires(s -> s.hasPermission(Cmd.CHEATS));
    }

    /** The settings live on the player's client: send it the change (it answers in chat). */
    private static int client(CommandSourceStack source, String option, String value) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ImpactPackets.feel(player, option, value);
        return 1;
    }

    private static int forget(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        PowerMoments.forget(player);
        source.sendSuccess(() -> Component.translatable("message.noirm.feel.forget").withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    /** A hit of {@code weight} on the nearest living thing within 8 blocks (or you): all its feel, no damage. */
    private static int impact(CommandSourceStack source, float weight) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ServerLevel level = player.serverLevel();
        LivingEntity target = level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(8), e -> e != player && e.isAlive())
                .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
        LivingEntity hit = target == null ? player : target;
        Impact.land(level, target == null ? null : player, hit, weight, true, false);
        source.sendSuccess(() -> Component.translatable("message.noirm.feel.impact", String.format(Locale.ROOT, "%.2f", weight),
                hit.getDisplayName(), Impact.hitstopBonusFor(weight)).withStyle(ChatFormatting.GOLD), false);
        return 1;
    }

    private static int moment(CommandSourceStack source, String id, int stage, boolean exhale) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        PowerMoments.Form form = PowerMoments.Form.byId(id);
        if (form == null) {
            source.sendFailure(Component.translatable("message.noirm.feel.bad_form", id));
            return 0;
        }
        if (exhale) {
            PowerMoments.exhausted(player, form, PowerMoments.palette(form));
        } else {
            PowerMoments.play(player, form, stage, PowerMoments.palette(form));
        }
        source.sendSuccess(() -> Component.translatable(exhale ? "message.noirm.feel.exhale" : "message.noirm.feel.moment",
                Component.translatable("moment.noirm." + form.id()), stage).withStyle(ChatFormatting.GOLD), false);
        return 1;
    }

    private static int frame(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), com.noirm.sound.NoirmSounds.IMPACT_FRAME.get(),
                net.minecraft.sounds.SoundSource.PLAYERS, 1f, 1f);
        ImpactPackets.feel(player, "test_frame", String.valueOf(Impact.sparkColour(player)));
        return 1;
    }

    /** Two jutsu bursting together four blocks ahead of you. */
    private static int clash(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        Vec3 at = player.getEyePosition().add(player.getLookAngle().scale(4));
        Impact.clash(player.serverLevel(), at, Vfx.palette(com.noirm.clan.Nature.FIRE), Vfx.palette(com.noirm.clan.Nature.WATER), true);
        return 1;
    }
}
