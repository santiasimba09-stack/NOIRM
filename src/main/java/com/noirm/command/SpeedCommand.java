package com.noirm.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.noirm.Noirm;
import com.noirm.impact.ImpactPackets;
import com.noirm.speed.SpeedSettings;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** {@code /noirm speed} (docs/WAVE_SENRIGAN_1.md): the page that says what is slow right now, the 30 second test, and the four levels. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class SpeedCommand {
    private SpeedCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> level = Commands.literal("level");
        for (SpeedSettings.Level l : SpeedSettings.Level.values()) {
            level.then(Commands.literal(l.id()).executes(ctx -> tell(ctx, l.id())));
        }
        event.getDispatcher().register(Commands.literal("noirm").then(Commands.literal("speed")
                .executes(ctx -> tell(ctx, "open"))
                .then(Commands.literal("test").executes(ctx -> tell(ctx, "test")))
                .then(Commands.literal("later").executes(ctx -> tell(ctx, "later")))
                .then(level)));
    }

    /** All of it happens on the player's own computer. */
    private static int tell(CommandContext<CommandSourceStack> ctx, String what) throws CommandSyntaxException {
        ImpactPackets.feel(Cmd.player(ctx.getSource()), "speed", what);
        return 1;
    }
}
