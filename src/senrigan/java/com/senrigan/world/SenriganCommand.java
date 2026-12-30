package com.senrigan.world;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.noirm.living.origin.Opening;
import com.senrigan.Senrigan;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;

/** {@code /senrigan} on the server's side: wake up again, prepare the world. (Cheats, or an operator.) */
@Mod.EventBusSubscriber(modid = Senrigan.ID)
public final class SenriganCommand {
    private SenriganCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var wake = Commands.literal("wake");
        for (Opening.Way way : Opening.Way.values()) {
            wake.then(Commands.literal(way.name().toLowerCase(Locale.ROOT)).executes(c -> {
                if (!Ahead.ours(c.getSource().getServer().overworld())) {
                    c.getSource().sendFailure(Component.translatable("senrigan.command.old_land"));
                    return 0;
                }
                Beginning.again(c.getSource().getPlayerOrException(), way);
                return 1;
            }));
        }
        var horizon = Commands.literal("horizon");
        for (String what : new String[] {"battle", "pillar", "ashes", "hunt", "beast", "war", "attack"}) {
            horizon.then(Commands.literal(what).executes(c -> horizon(c.getSource().getPlayerOrException(), what, 2200))
                    .then(Commands.argument("blocks", IntegerArgumentType.integer(50, 14000)).executes(c -> horizon(c.getSource().getPlayerOrException(), what, IntegerArgumentType.getInteger(c, "blocks")))));
        }
        event.getDispatcher().register(Commands.literal("senrigan").requires(s -> s.hasPermission(2)).then(wake).then(horizon)
                .then(Commands.literal("prepare").then(Commands.argument("km", IntegerArgumentType.integer(0, 5)).executes(c -> {
                    if (!Ahead.ours(c.getSource().getServer().overworld())) {
                        c.getSource().sendFailure(Component.translatable("senrigan.command.old_land"));
                        return 0;
                    }
                    int km = IntegerArgumentType.getInteger(c, "km");
                    Ahead.prepare(c.getSource().getServer(), km);
                    c.getSource().sendSuccess(() -> km == 0 ? Component.translatable("senrigan.prepare.stopped")
                            : Component.translatable("senrigan.prepare.started", km, Ahead.progress().left()), true);
                    return 1;
                }))));
    }

    private static int horizon(net.minecraft.server.level.ServerPlayer player, String what, int away) {
        boolean seen = com.senrigan.horizon.Horizon.show(player, what, away);
        player.sendSystemMessage(Component.translatable(seen ? "senrigan.horizon.shown" : "senrigan.command.old_land"));
        return seen ? 1 : 0;
    }
}
