package com.noirm.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.biju.BijuData;
import com.noirm.biju.CloakLooks;
import com.noirm.biju.TailLash;
import com.noirm.entity.SparringNinja;
import com.noirm.vfx.EffectPackets;
import com.noirm.vfx.VfxSettings;
import com.noirm.vfx.fx.EffectDef;
import com.noirm.vfx.fx.VfxFiles;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * {@code /noirm vfx} and {@code /noirm cloak} (docs/WAVE_UNIQUE_RUNS.md wave 4). The effect settings (intensity, how far
 * other people's effects show in full) live in each player's client config, so the server only asks the client to
 * show or change them. With cheats: play any effect file, and preview any beast's cloak on you or the ninja you look at
 * (a preview is looks only: its tails don't hit and it leaves no burns).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class VfxCommand {
    /** How long a cloak preview stays on (a minute). */
    public static final int PREVIEW_TICKS = 1200;
    /** How far away the ninja you look at may be. */
    private static final double LOOK_RANGE = 24;

    private static Set<String> effectIds;

    private VfxCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        String[] levels = Arrays.stream(VfxSettings.Intensity.values()).map(VfxSettings.Intensity::id).toArray(String[]::new);
        LiteralArgumentBuilder<CommandSourceStack> vfx = Commands.literal("vfx")
                .executes(ctx -> client(ctx.getSource(), "show", ""))
                .then(Commands.literal("list").executes(ctx -> client(ctx.getSource(), "list", "")))
                .then(Commands.literal("intensity").then(Commands.argument("level", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(levels, b))
                        .executes(ctx -> client(ctx.getSource(), "intensity", StringArgumentType.getString(ctx, "level")))))
                .then(Commands.literal("distance").then(Commands.argument("blocks", IntegerArgumentType.integer(8, 256))
                        .executes(ctx -> client(ctx.getSource(), "distance", String.valueOf(IntegerArgumentType.getInteger(ctx, "blocks"))))))
                .then(Commands.literal("great_outside").then(Commands.argument("on", com.mojang.brigadier.arguments.BoolArgumentType.bool())
                        .executes(ctx -> client(ctx.getSource(), "great_outside", String.valueOf(com.mojang.brigadier.arguments.BoolArgumentType.getBool(ctx, "on"))))))
                .then(Commands.literal("eye_volume").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                        .executes(ctx -> client(ctx.getSource(), "eye_volume", String.valueOf(IntegerArgumentType.getInteger(ctx, "percent"))))))
                .then(Commands.literal("jutsu_glow").then(Commands.argument("percent", IntegerArgumentType.integer(0, 200))
                        .executes(ctx -> client(ctx.getSource(), "jutsu_glow", String.valueOf(IntegerArgumentType.getInteger(ctx, "percent"))))))
                .then(Commands.literal("power_music").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                        .executes(ctx -> client(ctx.getSource(), "power_music", String.valueOf(IntegerArgumentType.getInteger(ctx, "percent"))))))
                .then(Commands.literal("dark_view").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                        .executes(ctx -> client(ctx.getSource(), "dark_view", String.valueOf(IntegerArgumentType.getInteger(ctx, "percent"))))))
                .then(Commands.literal("eyes").then(Commands.argument("shown", com.mojang.brigadier.arguments.BoolArgumentType.bool())
                        .executes(ctx -> client(ctx.getSource(), "eyes",
                                String.valueOf(com.mojang.brigadier.arguments.BoolArgumentType.getBool(ctx, "shown"))))))
                .then(cheat("play").then(Commands.argument("effect", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(effectIds(), b))
                        .executes(ctx -> play(ctx.getSource(), StringArgumentType.getString(ctx, "effect"), null))
                        .then(Commands.argument("target", EntityArgument.entity())
                                .executes(ctx -> play(ctx.getSource(), StringArgumentType.getString(ctx, "effect"),
                                        EntityArgument.getEntity(ctx, "target"))))));

        LiteralArgumentBuilder<CommandSourceStack> cloak = Commands.literal("cloak").requires(s -> s.hasPermission(Cmd.CHEATS))
                .then(Commands.literal("preview")
                        .then(Commands.literal("off").executes(ctx -> previewOff(ctx.getSource())))
                        .then(Commands.argument("beast", IntegerArgumentType.integer(1, BijuData.MAX_TAILS))
                                .then(Commands.argument("version", StringArgumentType.word())
                                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(List.of("v1", "v2", "full"), b))
                                        .executes(ctx -> preview(ctx, -1))
                                        .then(Commands.argument("tails", IntegerArgumentType.integer(1, BijuData.MAX_TAILS))
                                                .executes(ctx -> preview(ctx, IntegerArgumentType.getInteger(ctx, "tails")))))))
                .then(Commands.literal("burst").executes(ctx -> burst(ctx.getSource())))
                .then(Commands.literal("lash").executes(ctx -> lash(ctx.getSource())));

        event.getDispatcher().register(Commands.literal("noirm").then(vfx).then(cloak));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> cheat(String name) {
        return Commands.literal(name).requires(s -> s.hasPermission(Cmd.CHEATS));
    }

    /** The effect files in the mod (for suggestions; the client may have more from resource packs). */
    static Set<String> effectIds() {
        if (effectIds == null) {
            effectIds = VfxFiles.readBundled(VfxFiles.EFFECTS, EffectDef.CODEC, new ArrayList<>()).keySet();
        }
        return effectIds;
    }

    /** The settings live on the player's client: send it the change (it answers in chat). */
    private static int client(CommandSourceStack source, String option, String value) throws CommandSyntaxException {
        EffectPackets.option(Cmd.player(source), option, value);
        return 1;
    }

    private static int play(CommandSourceStack source, String effect, Entity target) throws CommandSyntaxException {
        Entity on = target != null ? target : Cmd.player(source);
        EffectPackets.play(on, effect.contains(":") ? effect.substring(effect.indexOf(':') + 1) : effect, -1);
        return Cmd.ok(source, "message.noirm.vfx.play", effect, on.getDisplayName());
    }

    /** The ninja (or other player) you look at within {@value #LOOK_RANGE} blocks, otherwise you. */
    static LivingEntity target(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        LivingEntity ninja = Cmd.lookedAt(player, SparringNinja.class, LOOK_RANGE);
        if (ninja != null) {
            return ninja;
        }
        LivingEntity other = Cmd.lookedAt(player, Player.class, LOOK_RANGE);
        return other != null ? other : player;
    }

    private static int preview(CommandContext<CommandSourceStack> ctx, int tails) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        int beast = IntegerArgumentType.getInteger(ctx, "beast");
        String version = StringArgumentType.getString(ctx, "version").toLowerCase(java.util.Locale.ROOT);
        boolean full = version.equals("full");
        int stage = switch (version) {
            case "v1", "full" -> 1;
            case "v2" -> 2;
            default -> 0;
        };
        if (stage == 0) {
            return Cmd.fail(source, "message.noirm.cloak.bad_version", version);
        }
        int drawn = tails > 0 ? Math.min(tails, beast) : beast;
        int stir = full ? 1 : stage == 2 ? 3 : 2;
        LivingEntity target = target(source);
        CloakLooks.preview(target, new CloakLooks.Look(beast, drawn, stage, full, stir, 0), PREVIEW_TICKS);
        return Cmd.ok(source, "message.noirm.cloak.preview", target.getDisplayName(), beast, version, drawn, PREVIEW_TICKS / 20);
    }

    private static int previewOff(CommandSourceStack source) throws CommandSyntaxException {
        LivingEntity target = target(source);
        CloakLooks.clearPreview(target);
        return Cmd.ok(source, "message.noirm.cloak.preview_off", target.getDisplayName());
    }

    private static int burst(CommandSourceStack source) throws CommandSyntaxException {
        LivingEntity target = target(source);
        if (!CloakLooks.burst(target)) {
            return Cmd.fail(source, "message.noirm.cloak.none", target.getDisplayName());
        }
        return Cmd.ok(source, "message.noirm.cloak.burst", target.getDisplayName());
    }

    /** The tails strike the nearest enemy in reach now (a real cloak only: previews don't hit). */
    private static int lash(CommandSourceStack source) throws CommandSyntaxException {
        LivingEntity owner = target(source);
        int tails = TailLash.tails(owner);
        if (tails <= 0) {
            return Cmd.fail(source, "message.noirm.cloak.no_tails", owner.getDisplayName());
        }
        LivingEntity enemy = TailLash.nearestEnemy(owner, TailLash.reach(tails), null);
        if (enemy == null) {
            return Cmd.fail(source, "message.noirm.cloak.no_enemy", String.format(java.util.Locale.ROOT, "%.1f", TailLash.reach(tails)));
        }
        TailLash.ready(owner);
        TailLash.lash(owner, enemy, tails, 0);
        source.sendSuccess(() -> Component.translatable("message.noirm.cloak.lash", owner.getDisplayName(), enemy.getDisplayName(),
                String.format(java.util.Locale.ROOT, "%.1f", TailLash.damage(tails))).withStyle(ChatFormatting.GOLD), false);
        return 1;
    }
}
