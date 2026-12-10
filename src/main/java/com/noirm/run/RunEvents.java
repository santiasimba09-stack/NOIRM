package com.noirm.run;

import com.noirm.Noirm;
import com.noirm.run.RunSettings.Rule;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Starts and keeps a world's run (docs/WAVE_UNIQUE_RUNS.md). When the server starts: a world without run data that is
 * brand new (game time 0) takes the settings the NOIRM World screen left ({@link PendingRunSettings}, else Canon story)
 * and rolls its surprise quirk; an older world gets Canon story, marked legacy, with no quirk. The game-test server
 * always runs the classic numbers. Also: each player gets the settings on login; long days slow the sun.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RunEvents {
    /** Mixed into the world seed for the quirk roll, so it has its own random numbers. */
    private static final long QUIRK_SALT = 0x51C4_7A11_0B5EL;

    private RunEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void serverStarting(ServerStartingEvent event) {
        start(event.getServer());
    }

    /** Loads (or creates) the world's run and makes it {@link RunSettings#current()}. */
    public static RunSettings start(MinecraftServer server) {
        if (com.noirm.gametest.TestWorld.isTestServer(server)) {
            RunSettings.setCurrent(RunSettings.classic());
            return RunSettings.current();
        }
        RunData data = RunData.get(server);
        RunSettings s = data.settings();
        if (s == null) {
            boolean fresh = server.overworld().getGameTime() == 0L;
            if (fresh) {
                RunSettings chosen = PendingRunSettings.take();
                s = chosen != null ? chosen : RunSettings.preset(RunPreset.CANON_STORY);
                rollQuirk(s, server.overworld().getSeed());
            } else {
                s = RunSettings.preset(RunPreset.CANON_STORY); // worlds made before 0.43.0: Canon story, no surprises
                s.setLegacy(true);
            }
            data.setSettings(s);
            Noirm.LOGGER.info("Run settings for this world: {} (fresh {}, quirk {})", s.preset().key(), fresh,
                    s.quirk() == null ? "none" : s.quirk().key());
        }
        RunSettings.setCurrent(s);
        return s;
    }

    /** The world's own surprise: with {@code quirkChance}, one rule not already on (seeded by the world seed). */
    public static Rule rollQuirk(RunSettings s, long seed) {
        RandomSource r = RandomSource.create(seed ^ QUIRK_SALT);
        if (r.nextFloat() >= s.quirkChance()) {
            return null;
        }
        List<Rule> open = new ArrayList<>();
        for (Rule rule : Rule.values()) {
            if (rule.quirkable() && !s.has(rule)) {
                open.add(rule);
            }
        }
        if (open.isEmpty()) {
            return null;
        }
        Rule quirk = open.get(r.nextInt(open.size()));
        s.setQuirk(quirk);
        return quirk;
    }

    @SubscribeEvent
    public static void serverStopped(ServerStoppedEvent event) {
        RunSettings.setCurrent(null);
    }

    /** Saves changed settings and tells every player (commands call this). */
    public static void changed(MinecraftServer server, RunSettings s) {
        if (!com.noirm.gametest.TestWorld.isTestServer(server)) {
            RunData.get(server).setSettings(s);
        }
        RunSettings.setCurrent(s);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            RunPackets.sync(player);
        }
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RunPackets.sync(player);
            RunSettings s = RunSettings.current();
            if (s.quirk() != null && RunData.get(player.server).card(player.getUUID()) == null) {
                player.sendSystemMessage(Component.translatable("message.noirm.run.quirk",
                        Component.translatable("run.noirm.rule." + s.quirk().key())).withStyle(ChatFormatting.GOLD));
            }
        }
    }

    /** Long days: the sun moves at half speed (the day time steps back one tick every other tick). */
    @SubscribeEvent
    public static void levelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) {
            return;
        }
        if (RunRules.has(Rule.LONG_DAYS) && level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT) && level.getGameTime() % 2 == 0) {
            level.setDayTime(level.getDayTime() - 1);
        }
    }
}
