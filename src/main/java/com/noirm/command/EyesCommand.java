package com.noirm.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.genjutsu.PlantedThought;
import com.noirm.dojutsu.MangekyoTransplant;
import com.noirm.dojutsu.MangekyoAbility;
import com.noirm.dojutsu.EyeGrowth;
import com.noirm.dojutsu.EyeSkill;
import com.noirm.dojutsu.Sharingan;
import com.noirm.dojutsu.SharinganAwakening;
import com.noirm.dojutsu.TomoeMoments;
import com.noirm.dojutsu.TomoeTree;
import com.noirm.Noirm;
import com.noirm.dojutsu.Byakugan;
import com.noirm.dojutsu.EyeData;
import com.noirm.dojutsu.Mangekyo;
import com.noirm.heart.Heart;
import com.noirm.heart.HeartData;
import com.noirm.player.PowerVisuals;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * {@code /noirm eyes}: your dōjutsu at a glance · {@code /noirm eyes clear}: back to plain eyes (cheats).
 * The detailed eye commands are {@code /noirm sharingan}, {@code byakugan} and {@code mangekyo}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class EyesCommand {
    private EyesCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("eyes")
                .executes(ctx -> show(ctx.getSource()))
                .then(Commands.literal("clear").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> clear(ctx.getSource())))
                .then(tree())
                .then(Commands.literal("ledger").executes(ctx -> ledger(ctx.getSource())))
                .then(Commands.literal("awaken").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> awaken(ctx.getSource())))
                .then(Commands.literal("shock").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("seconds", IntegerArgumentType.integer(0, 600)).executes(ctx ->
                                shock(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "seconds")))))
                .then(heart())
                .then(moment())
                .then(thought())
                .then(crow())
                .then(Commands.literal("duel").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> duel(ctx.getSource())))));
    }

    /** Locks eyes with the nearest ninja whose Sharingan can hold yours. */
    private static int duel(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        Cmd.data(source).eyes().setActive(true);
        com.noirm.entity.SparringNinja foe = player.level().getEntitiesOfClass(com.noirm.entity.SparringNinja.class, player.getBoundingBox().inflate(16),
                n -> n.isAlive() && com.noirm.genjutsu.EyeDuel.would(n, player)).stream().min(java.util.Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
        if (foe == null) {
            return Cmd.fail(source, "command.noirm.eyes.duel.none");
        }
        com.noirm.genjutsu.EyeDuel.begin(foe, player, com.noirm.dojutsu.Sharingan.GENJUTSU);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> tree() {
        LiteralArgumentBuilder<CommandSourceStack> tree = Commands.literal("tree").executes(ctx -> tree(ctx.getSource()))
                .then(Commands.literal("reset").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> {
                    TomoeTree.reset(Cmd.data(ctx.getSource()));
                    return tree(ctx.getSource());
                }));
        for (EyeSkill skill : EyeSkill.values()) {
            tree.then(Commands.literal(skill.key()).executes(ctx -> TomoeTree.take(Cmd.data(ctx.getSource()), skill) ? tree(ctx.getSource())
                    : Cmd.fail(ctx.getSource(), "command.noirm.eyes.tree.no")));
        }
        tree.then(Commands.literal("all").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> {
            ShinobiData data = Cmd.data(ctx.getSource());
            for (EyeSkill skill : EyeSkill.values()) {
                data.eyes().growth().learn(skill);
            }
            data.markPowersDirty();
            return tree(ctx.getSource());
        }));
        return tree;
    }

    /** What the heart carries: set hatred or love, or send it down a path (docs/WAVE_BOTH_EYES.md). */
    private static LiteralArgumentBuilder<CommandSourceStack> heart() {
        LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal("heart").requires(s -> s.hasPermission(Cmd.CHEATS));
        for (boolean hate : new boolean[] {true, false}) {
            node.then(Commands.literal(hate ? "hate" : "love").then(Commands.argument("amount", IntegerArgumentType.integer(0, 100)).executes(ctx -> {
                ShinobiData data = Cmd.data(ctx.getSource());
                int amount = IntegerArgumentType.getInteger(ctx, "amount");
                if (hate) {
                    data.eyes().heart().setHate(amount);
                } else {
                    data.eyes().heart().setLove(amount);
                }
                return heart(ctx.getSource(), data);
            })));
        }
        for (HeartData.Path path : HeartData.Path.values()) {
            node.then(Commands.literal(path.name().toLowerCase(java.util.Locale.ROOT)).executes(ctx -> {
                ShinobiData data = Cmd.data(ctx.getSource());
                if (path == HeartData.Path.DARK) {
                    Heart.fall(Cmd.player(ctx.getSource()));
                } else {
                    data.eyes().heart().setPath(path);
                    com.noirm.heart.Standing.of(ctx.getSource().getLevel()).setOutcast(Cmd.player(ctx.getSource()).getUUID(), false);
                }
                return heart(ctx.getSource(), data);
            }));
        }
        return node;
    }

    private static int heart(CommandSourceStack source, ShinobiData data) throws CommandSyntaxException {
        HeartData heart = data.eyes().heart();
        com.noirm.training.TrainingSystem.applyReserves(data);
        data.markPowersDirty();
        Heart.show(Cmd.player(source));
        source.sendSuccess(() -> Component.translatable("command.noirm.eyes.heart", Math.round(heart.hate()), Math.round(heart.love()), heart.path().name().toLowerCase(java.util.Locale.ROOT)), false);
        return 1;
    }

    /** One of Kotoamatsukami's hidden thoughts, planted by yourself in yourself; {@code lift} shows the truth. */
    private static LiteralArgumentBuilder<CommandSourceStack> thought() {
        LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal("thought").requires(s -> s.hasPermission(Cmd.CHEATS));
        for (PlantedThought.Rule rule : PlantedThought.Rule.values()) {
            node.then(Commands.literal(rule.key()).executes(ctx -> {
                ServerPlayer player = Cmd.player(ctx.getSource());
                java.util.List<net.minecraft.resources.ResourceLocation> ids = PlantedThought.forgettable(player);
                PlantedThought.plant(player, player, rule, rule == PlantedThought.Rule.FORGET && !ids.isEmpty() ? ids.get(0) : null);
                return 1; // nothing is said: that's the point
            }));
        }
        return node.then(Commands.literal("lift").executes(ctx -> {
            ServerPlayer player = Cmd.player(ctx.getSource());
            if (PlantedThought.rule(player) == null) {
                return Cmd.fail(ctx.getSource(), "command.noirm.eyes.thought.none");
            }
            PlantedThought.lift(player, true);
            return 1;
        }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> crow() {
        LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal("crow").requires(s -> s.hasPermission(Cmd.CHEATS))
                .then(Commands.literal("sharingan").executes(ctx -> crow(ctx.getSource(), null)));
        for (MangekyoAbility ability : MangekyoAbility.values()) {
            node.then(Commands.literal(ability.name().toLowerCase(java.util.Locale.ROOT)).executes(ctx -> crow(ctx.getSource(), ability)));
        }
        return node;
    }

    private static int crow(CommandSourceStack source, MangekyoAbility ability) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        MangekyoTransplant.EyeInfo eye = ability == null ? MangekyoTransplant.EyeInfo.sharingan(3, player.getGameProfile().getName())
                : new MangekyoTransplant.EyeInfo(3, true, 2, ability, null, 0, 0f, player.getGameProfile().getName());
        return com.noirm.entity.EyeCrow.has(player) || com.noirm.entity.EyeCrow.fly(player, eye, null) == null ? Cmd.fail(source, "command.noirm.eyes.crow.none") : 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> moment() {
        LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal("moment").requires(s -> s.hasPermission(Cmd.CHEATS));
        for (EyeGrowth.Moment moment : EyeGrowth.Moment.values()) {
            node.then(Commands.literal(moment.key()).executes(ctx -> {
                ShinobiData data = Cmd.data(ctx.getSource());
                data.eyes().setActive(data.eyes().sharinganStage() > 0);
                return TomoeMoments.happened(Cmd.player(ctx.getSource()), data, moment) ? 1
                        : Cmd.fail(ctx.getSource(), "command.noirm.eyes.moment.no", data.eyes().sharinganXp());
            }));
        }
        return node;
    }

    private static int tree(CommandSourceStack source) throws CommandSyntaxException {
        EyeData eyes = Cmd.data(source).eyes();
        MutableComponent text = Component.translatable("command.noirm.eyes.tree", TomoeTree.free(eyes));
        for (EyeSkill.Path path : EyeSkill.Path.values()) {
            long learned = java.util.Arrays.stream(EyeSkill.values()).filter(s -> s.path() == path && eyes.growth().has(s)).count();
            text.append(" · ").append(Component.translatable("eyetree.noirm.path." + path.key())).append(" " + learned);
        }
        source.sendSuccess(() -> text, false);
        return 1;
    }

    private static int ledger(CommandSourceStack source) throws CommandSyntaxException {
        EyeGrowth growth = Cmd.data(source).eyes().growth();
        source.sendSuccess(() -> Component.translatable("command.noirm.eyes.ledger", growth.ledger().size(), growth.copies()), false);
        growth.ledger().stream().skip(Math.max(0, growth.ledger().size() - 10)).forEach(line -> {
            ResourceLocation id = ResourceLocation.tryParse(line.id);
            Component name = id == null ? Component.literal(line.id) : line.move ? com.noirm.combat.GarouStyle.moveName(id) : Sharingan.jutsuName(id);
            source.sendSuccess(() -> Component.literal(line.copied ? "● " : "○ ").withStyle(ChatFormatting.RED).append(name.copy().withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" — " + line.from + ", " + line.watches + "×").withStyle(ChatFormatting.GRAY)), false);
        });
        return 1;
    }

    private static int awaken(CommandSourceStack source) throws CommandSyntaxException {
        return SharinganAwakening.awaken(Cmd.player(source), Cmd.data(source), SharinganAwakening.Route.PROTECT) ? 1
                : Cmd.fail(source, "command.noirm.sharingan.not_dormant");
    }

    private static int shock(CommandSourceStack source, int seconds) throws CommandSyntaxException {
        ShinobiData data = Cmd.data(source);
        data.eyes().growth().setShockTicks(seconds * 20);
        data.markDirty();
        return Cmd.ok(source, "command.noirm.eyes.shock", seconds);
    }

    /** One line: Sharingan stage and XP, Byakugan, Mangekyō and its strain. */
    static Component summary(ShinobiData data) {
        EyeData eyes = data.eyes();
        MutableComponent text = Component.translatable("command.noirm.eyes.label");
        boolean any = false;
        if (eyes.sharinganStage() > 0) {
            text.append(" ").append(Component.translatable("command.noirm.eyes.sharingan", "●".repeat(eyes.sharinganStage()), eyes.sharinganXp())
                    .withStyle(ChatFormatting.RED));
            any = true;
        }
        if (eyes.hasMangekyo()) {
            text.append(" ").append(Component.translatable(eyes.isEternal() ? "command.noirm.eyes.eternal" : "command.noirm.eyes.mangekyo",
                    Math.round(eyes.strain())).withStyle(ChatFormatting.DARK_RED));
            any = true;
        }
        if (eyes.hasByakugan()) {
            text.append(" ").append(Component.translatable("command.noirm.eyes.byakugan").withStyle(ChatFormatting.WHITE));
            any = true;
        }
        if (!any) {
            text.append(" ").append(Component.translatable("command.noirm.eyes.none").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (eyes.isActive()) {
            text.append(" ").append(Component.translatable("command.noirm.eyes.open").withStyle(ChatFormatting.GOLD));
        }
        return text;
    }

    static int show(CommandSourceStack source) throws CommandSyntaxException {
        ShinobiData data = Cmd.data(source);
        source.sendSuccess(() -> summary(data), false);
        return 1;
    }

    static int clear(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        EyeData eyes = data.eyes();
        eyes.setEternal(false);
        eyes.setStrain(0f);
        Mangekyo.clear(data);
        eyes.setActive(false);
        eyes.setSharinganStage(0);
        eyes.setSharinganXp(0);
        eyes.setPressure(0f);
        eyes.growth().clear();
        eyes.setByakugan(false);
        for (ResourceLocation id : Byakugan.JUTSU) {
            data.jutsu().forget(id);
        }
        data.markPowersDirty();
        PowerVisuals.broadcast(player);
        return Cmd.ok(source, "command.noirm.eyes.cleared");
    }
}
