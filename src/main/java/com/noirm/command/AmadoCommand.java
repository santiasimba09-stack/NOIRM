package com.noirm.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.amado.Amado;
import com.noirm.amado.AmadoLabs;
import com.noirm.amado.AmadoRegistry;
import com.noirm.dna.Births;
import com.noirm.dna.Engineered;
import com.noirm.entity.MasterNinja;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterRoaming;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/**
 * {@code /noirm amado} (docs/WAVE_GENETICS.md G2): look at and test every part of Amado and his labs.
 * <ul>
 *   <li>{@code /noirm amado} — your standing with him, the nearest lab, the rooms you've seen</li>
 *   <li>{@code /noirm amado rooms} — every room of his labs</li>
 *   <li>{@code /noirm amado lab} — build a lab under your feet (cheats); {@code tp} — go into the nearest lab (cheats);
 *       {@code room <room>} — go to one of its rooms (cheats)</li>
 *   <li>{@code /noirm amado summon} — Amado comes (cheats); {@code trust <bond>} — set your bond (cheats);
 *       {@code deal} — take his deal now (cheats)</li>
 *   <li>{@code /noirm amado surgery} — the engineered body now (cheats); {@code notes [count]} — lab notes (cheats)</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class AmadoCommand {
    private AmadoCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("amado")
                .executes(ctx -> status(ctx.getSource()))
                .then(Commands.literal("rooms").executes(ctx -> rooms(ctx.getSource())))
                .then(Commands.literal("lab").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> lab(ctx.getSource())))
                .then(Commands.literal("tp").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> room(ctx.getSource(), "airlock")))
                .then(Commands.literal("room").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("room", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        AmadoLabs.ROOMS.stream().filter(AmadoLabs.Room::named).map(AmadoLabs.Room::id), b))
                                .executes(ctx -> room(ctx.getSource(), StringArgumentType.getString(ctx, "room")))))
                .then(Commands.literal("summon").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> summon(ctx.getSource())))
                .then(Commands.literal("trust").requires(s -> s.hasPermission(Cmd.CHEATS))
                        .then(Commands.argument("bond", IntegerArgumentType.integer(0, 200))
                                .executes(ctx -> trust(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "bond")))))
                .then(Commands.literal("deal").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> deal(ctx.getSource())))
                .then(Commands.literal("surgery").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> surgery(ctx.getSource())))
                .then(Commands.literal("notes").requires(s -> s.hasPermission(Cmd.CHEATS)).executes(ctx -> notes(ctx.getSource(), 4))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
                                .executes(ctx -> notes(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "count")))))));
    }

    private static BlockPos nearest(ServerPlayer player) {
        return AmadoLabs.nearest(player.serverLevel(), player.blockPosition());
    }

    static int status(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        MutableComponent text = Component.translatable("command.noirm.amado.header").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
        text.append("\n ").append(Component.translatable(Amado.trusts(data) ? "command.noirm.amado.trusted" : "command.noirm.amado.not_trusted",
                Math.round(Amado.bond(data)), Math.round(Amado.TRUST_BOND)).withStyle(ChatFormatting.GRAY));
        BlockPos lab = nearest(player);
        if (lab == null) {
            text.append("\n ").append(Component.translatable("command.noirm.amado.no_lab").withStyle(ChatFormatting.GRAY));
        } else {
            int dist = (int) Math.sqrt(lab.distSqr(player.blockPosition()));
            text.append("\n ").append(Component.translatable("command.noirm.amado.lab_at", dist, lab.getX(), lab.getZ()).withStyle(ChatFormatting.GRAY));
            Map<String, Boolean> seen = AmadoLabs.Registry.of(player.serverLevel()).seen(lab, player);
            long n = seen.values().stream().filter(b -> b).count();
            text.append("\n ").append(Component.translatable("command.noirm.amado.seen", n, seen.size()).withStyle(ChatFormatting.GRAY));
        }
        if (Births.body(data, Engineered.KIND)) {
            text.append("\n ").append(Component.translatable("command.noirm.amado.body").withStyle(ChatFormatting.GRAY));
        }
        if (data.dna().killSwitch()) {
            String maker = Births.maker(data.dna());
            text.append("\n ").append(Component.translatable("command.noirm.amado.switch",
                    Component.translatable("birth.noirm.maker." + (maker.isEmpty() ? "unknown" : maker))).withStyle(ChatFormatting.RED));
        }
        source.sendSuccess(() -> text, false);
        return 1;
    }

    private static int rooms(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        BlockPos lab = nearest(player);
        Map<String, Boolean> seen = lab == null ? Map.of() : AmadoLabs.Registry.of(player.serverLevel()).seen(lab, player);
        MutableComponent text = Component.translatable("command.noirm.amado.rooms").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
        for (AmadoLabs.Room r : AmadoLabs.ROOMS) {
            if (!r.named()) {
                continue;
            }
            boolean was = seen.getOrDefault(r.id(), false);
            text.append("\n ").append(Component.translatable("command.noirm.amado.room_row", r.id(),
                    Component.translatable("room.noirm.amado_lab." + r.id()),
                    Component.translatable(r.level() == 0 ? "command.noirm.amado.upper" : "command.noirm.amado.lower"))
                    .withStyle(was ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        }
        source.sendSuccess(() -> text, false);
        return 1;
    }

    private static int lab(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        BlockPos at = player.blockPosition();
        AmadoLabs.buildNow(player.serverLevel(), at);
        return Cmd.ok(source, "command.noirm.amado.built");
    }

    private static int room(CommandSourceStack source, String id) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        AmadoLabs.Room room = AmadoLabs.room(id);
        if (room == null || !room.named()) {
            return Cmd.fail(source, "command.noirm.amado.unknown_room", id);
        }
        BlockPos lab = nearest(player);
        if (lab == null) {
            return Cmd.fail(source, "command.noirm.amado.no_lab");
        }
        BlockPos spot = AmadoLabs.spot(lab, room);
        if ("airlock".equals(id)) {
            spot = spot.offset(1, 0, 1); // beside the ladder
        }
        player.teleportTo(player.serverLevel(), spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, player.getYRot(), player.getXRot());
        return Cmd.ok(source, "command.noirm.amado.went", Component.translatable("room.noirm.amado_lab." + id));
    }

    private static int summon(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        MasterNinja old = MasterRoaming.body(player.serverLevel(), Amado.ID);
        if (old != null) {
            old.discard();
        }
        Vec3 at = Cmd.inFront(source, 2);
        MasterNinja master = MasterRoaming.bodyOrSpawn(player.serverLevel(), Amado.ID, at, player.getYRot() + 180f);
        return master == null ? Cmd.fail(source, "command.noirm.amado.no_summon") : Cmd.ok(source, "command.noirm.amado.summoned");
    }

    private static int trust(CommandSourceStack source, int bond) throws CommandSyntaxException {
        ShinobiData data = Cmd.data(source);
        ApprenticeRecord rec = Apprentices.record(data, Amado.ID);
        rec.bond = bond;
        data.markDirty();
        return Cmd.ok(source, "command.noirm.amado.bond_set", bond);
    }

    private static int deal(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ShinobiData data = Cmd.data(source);
        ApprenticeRecord rec = Apprentices.record(data, Amado.ID);
        rec.bond = Math.max(rec.bond, Amado.TRUST_BOND);
        return Amado.grantTrust(player, data) ? 1 : Cmd.fail(source, "command.noirm.amado.already_trusted");
    }

    private static int surgery(CommandSourceStack source) throws CommandSyntaxException {
        if (!Engineered.surgery(Cmd.player(source), Cmd.data(source), "amado")) {
            return Cmd.fail(source, "command.noirm.amado.already_engineered");
        }
        return 1;
    }

    private static int notes(CommandSourceStack source, int count) throws CommandSyntaxException {
        ServerPlayer player = Cmd.player(source);
        ItemStack stack = new ItemStack(AmadoRegistry.LAB_NOTES.get(), count);
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        return Cmd.ok(source, "command.noirm.amado.notes", count);
    }
}
