package com.noirm.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.entity.VillageMerchant;
import com.noirm.master.method.Methods;
import com.noirm.player.ShinobiData;
import com.noirm.talk.FightEye;
import com.noirm.talk.Neighbours;
import com.noirm.talk.People;
import com.noirm.talk.Plans;
import com.noirm.talk.TalkData;
import java.util.Comparator;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** {@code /noirm talk ...}: what masters see in your fights, and shortcuts to what people teach (docs/WAVE_MASTERS_PEOPLE.md). */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class TalkCommand {
    private static final int CHEATS = 2;

    private TalkCommand() {}

    @SubscribeEvent
    public static void registerTalk(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("talk")
                .then(Commands.literal("flaws").executes(ctx -> flaws(ctx.getSource())))
                .then(Commands.literal("plan").requires(s -> s.hasPermission(CHEATS))
                        .then(Commands.argument("weakness", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(FightEye.CURES.keySet(), b))
                                .executes(ctx -> plan(ctx.getSource(), StringArgumentType.getString(ctx, "weakness"), "might_guy"))
                                .then(Commands.argument("master", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(People.all().keySet(), b))
                                        .executes(ctx -> plan(ctx.getSource(), StringArgumentType.getString(ctx, "weakness"), StringArgumentType.getString(ctx, "master"))))))
                .then(Commands.literal("done").requires(s -> s.hasPermission(CHEATS)).executes(ctx -> done(ctx.getSource())))
                .then(Commands.literal("hidden").requires(s -> s.hasPermission(CHEATS))
                        .executes(ctx -> hidden(ctx.getSource(), null))
                        .then(Commands.argument("who", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(Neighbours.HIDDEN, b))
                                .executes(ctx -> hidden(ctx.getSource(), StringArgumentType.getString(ctx, "who")))))
                .then(Commands.literal("method").requires(s -> s.hasPermission(CHEATS))
                        .then(Commands.argument("master", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(People.all().keySet(), b))
                                .then(Commands.argument("step", IntegerArgumentType.integer(0, Methods.STEPS))
                                        .executes(ctx -> method(ctx.getSource(), StringArgumentType.getString(ctx, "master"), IntegerArgumentType.getInteger(ctx, "step"))))))
                .then(Commands.literal("forget").requires(s -> s.hasPermission(CHEATS)).executes(ctx -> forget(ctx.getSource())))));
    }

    /** What a master would read in your last fights. */
    private static int flaws(CommandSourceStack source) throws CommandSyntaxException {
        source.getPlayerOrException();
        ShinobiData data = Cmd.data(source);
        List<FightEye.Flaw> flaws = data.talk().fights.flaws(data);
        if (flaws.isEmpty()) {
            return Cmd.ok(source, "command.noirm.talk.no_flaws", data.talk().fights.fights());
        }
        for (FightEye.Flaw f : flaws) {
            Cmd.ok(source, "command.noirm.talk.flaw", Component.translatable("talk.noirm.flaw.name." + f.id()), f.percent());
        }
        return flaws.size();
    }

    private static int plan(CommandSourceStack source, String flaw, String master) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!FightEye.CURES.containsKey(flaw) || !People.known(master)) {
            source.sendFailure(Component.translatable("command.noirm.talk.unknown"));
            return 0;
        }
        ShinobiData data = Cmd.data(source);
        Plans.begin(player, data, master, new FightEye.Flaw(flaw, 1f, 1, 2));
        return Cmd.ok(source, "command.noirm.talk.plan", Plans.who(master), Plans.asks(data.talk().plan));
    }

    private static int done(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        TalkData.Plan plan = Cmd.data(source).talk().plan;
        if (!plan.on()) {
            source.sendFailure(Component.translatable("command.noirm.talk.unknown"));
            return 0;
        }
        FightEye.note(player, plan.event, plan.target);
        return Cmd.ok(source, "command.noirm.talk.done", Plans.who(plan.by));
    }

    /** Makes the nearest villager one of the hidden masters. */
    private static int hidden(CommandSourceStack source, String who) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        String id = who == null ? Neighbours.HIDDEN.get(player.getRandom().nextInt(Neighbours.HIDDEN.size())) : who;
        VillageMerchant near = player.serverLevel().getEntitiesOfClass(VillageMerchant.class, player.getBoundingBox().inflate(24), v -> v.role() == VillageMerchant.Role.CIVILIAN).stream()
                .min(Comparator.comparingDouble(v -> v.distanceToSqr(player))).orElse(null);
        if (near == null || !Neighbours.HIDDEN.contains(id)) {
            source.sendFailure(Component.translatable("command.noirm.talk.nobody"));
            return 0;
        }
        near.getPersistentData().putString(Neighbours.TAG, id);
        return Cmd.ok(source, "command.noirm.talk.hidden", near.calledAs(), id);
    }

    private static int method(CommandSourceStack source, String master, int step) throws CommandSyntaxException {
        source.getPlayerOrException();
        People.Person person = People.get(master);
        if (!Methods.has(person)) {
            source.sendFailure(Component.translatable("command.noirm.talk.unknown"));
            return 0;
        }
        ShinobiData data = Cmd.data(source);
        TalkData.Memory m = data.talk().of(person.id());
        m.flags.put("method", String.valueOf(step));
        m.flags.remove("methodday");
        data.talk().touch();
        return Cmd.ok(source, "command.noirm.talk.method", Plans.who(master), step);
    }

    /** Nobody remembers you: every talk begins again. */
    private static int forget(CommandSourceStack source) throws CommandSyntaxException {
        source.getPlayerOrException();
        Cmd.data(source).talk().forget();
        return Cmd.ok(source, "command.noirm.talk.forget");
    }
}
