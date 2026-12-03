package com.noirm.dna;

import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * The gene lab's procedure, a medical timing minigame (docs/WAVE_DNA.md): {@link #BEATS} beats; in each a needle
 * sweeps a bar in the action bar over {@link #BEAT_TICKS}, and you right-click the lab while it's in the green zone
 * (wider with medical skill). Good beats cut the rejection chance ({@link Genome#MINIGAME}), or raise Hashirama
 * survival. Walking away aborts it and gives the sample back. Not saved: a restart gives it back too.
 */
@Mod.EventBusSubscriber(modid = com.noirm.Noirm.MOD_ID)
public final class LabProcedure {
    public static final int BEATS = 3;
    public static final int BEAT_TICKS = 34;
    /** Zone width at medical skill 0, and added at 100. */
    public static final float ZONE_BASE = 0.12f, ZONE_MEDICAL = 0.18f;
    public static final double LEASH = 6;
    private static final int BAR = 24;

    /** One running procedure. Public for tests. */
    public static final class Run {
        final UUID player;
        final BlockPos lab;
        final ItemStack stack;
        final float width;
        int beat;
        long beatStart;
        float zoneStart;
        int hits;

        Run(UUID player, BlockPos lab, ItemStack stack, float width) {
            this.player = player;
            this.lab = lab;
            this.stack = stack;
            this.width = width;
        }

        public int hits() {
            return hits;
        }

        public int beat() {
            return beat;
        }

        public float zoneStart() {
            return zoneStart;
        }

        public float width() {
            return width;
        }

        public long beatStart() {
            return beatStart;
        }
    }

    private static final Map<UUID, Run> RUNS = new HashMap<>();

    private LabProcedure() {}

    public static Run running(ServerPlayer player) {
        return RUNS.get(player.getUUID());
    }

    public static float zoneWidth(ShinobiData data) {
        return ZONE_BASE + ZONE_MEDICAL * Medicine.skill(data) / 100f;
    }

    /** Starts the procedure with {@code stack} (one sample or the cells, taken from the player). */
    public static Run start(ServerPlayer player, BlockPos lab, ItemStack stack) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return null;
        }
        Run run = new Run(player.getUUID(), lab.immutable(), stack.copyWithCount(1), zoneWidth(data));
        nextBeat(player, run);
        RUNS.put(player.getUUID(), run);
        player.sendSystemMessage(Component.translatable("message.noirm.dna.procedure_start").withStyle(ChatFormatting.AQUA));
        return run;
    }

    private static void nextBeat(ServerPlayer player, Run run) {
        run.beatStart = player.level().getGameTime();
        run.zoneStart = 0.3f + player.getRandom().nextFloat() * (0.65f - run.width);
    }

    /** Where the needle is in the current beat, 0–1 (above 1: missed). */
    public static float needle(Run run, long now) {
        return (now - run.beatStart) / (float) BEAT_TICKS;
    }

    /** The player acted (right-clicked the lab): a hit if the needle is in the zone. Returns whether it was a hit. */
    public static boolean act(ServerPlayer player) {
        Run run = RUNS.get(player.getUUID());
        if (run == null) {
            return false;
        }
        float at = needle(run, player.level().getGameTime());
        boolean hit = at >= run.zoneStart && at <= run.zoneStart + run.width;
        endBeat(player, run, hit);
        return hit;
    }

    private static void endBeat(ServerPlayer player, Run run, boolean hit) {
        if (hit) {
            run.hits++;
        }
        player.level().playSound(null, run.lab, hit ? SoundEvents.NOTE_BLOCK_CHIME.get() : SoundEvents.NOTE_BLOCK_BASS.get(),
                SoundSource.BLOCKS, 0.8f, hit ? 1.6f : 0.6f);
        player.displayClientMessage(Component.translatable(hit ? "message.noirm.dna.beat_hit" : "message.noirm.dna.beat_miss")
                .withStyle(hit ? ChatFormatting.GREEN : ChatFormatting.RED), true);
        run.beat++;
        if (run.beat >= BEATS) {
            finish(player, run);
        } else {
            nextBeat(player, run);
        }
    }

    private static void finish(ServerPlayer player, Run run) {
        RUNS.remove(player.getUUID());
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        Genome.Context ctx = new Genome.Context(true, Medicine.helperNear(player), Genome.MINIGAME[run.hits]);
        ItemStack left = DnaEvents.implantHeld(player, data, run.stack, ctx);
        if (!left.isEmpty()) {
            giveBack(player, left);
        }
    }

    /** Stops a procedure and gives the sample back. */
    public static void abort(ServerPlayer player) {
        Run run = RUNS.remove(player.getUUID());
        if (run != null) {
            giveBack(player, run.stack);
            player.displayClientMessage(Component.translatable("message.noirm.dna.procedure_abort").withStyle(ChatFormatting.GRAY), true);
        }
    }

    private static void giveBack(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    /** Draws the bar and times out beats. Public for tests. */
    public static void tick(ServerPlayer player) {
        Run run = RUNS.get(player.getUUID());
        if (run == null) {
            return;
        }
        if (!player.isAlive() || player.distanceToSqr(run.lab.getCenter()) > LEASH * LEASH
                || !(player.level().getBlockEntity(run.lab) instanceof GeneLabBlockEntity)) {
            abort(player);
            return;
        }
        float at = needle(run, player.level().getGameTime());
        if (at > 1f) {
            endBeat(player, run, false);
            return;
        }
        player.displayClientMessage(bar(run, at), true);
    }

    static Component bar(Run run, float at) {
        MutableComponent text = Component.literal((run.beat + 1) + "/" + BEATS + " ").withStyle(ChatFormatting.GRAY);
        int needle = Math.min(BAR - 1, (int) (at * BAR));
        for (int i = 0; i < BAR; i++) {
            float x = (i + 0.5f) / BAR;
            boolean zone = x >= run.zoneStart && x <= run.zoneStart + run.width;
            text.append(Component.literal(i == needle ? "|" : zone ? "=" : "-")
                    .withStyle(i == needle ? ChatFormatting.WHITE : zone ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
        }
        return text;
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player && !RUNS.isEmpty()) {
            tick(player);
        }
    }

    @SubscribeEvent
    public static void serverStopped(ServerStoppedEvent event) {
        RUNS.clear();
    }

    @SubscribeEvent
    public static void loggedOut(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            abort(player);
        }
    }

    /** Ends every procedure at {@code lab} (it was broken). */
    public static void labGone(ServerLevel level, BlockPos lab) {
        for (Iterator<Map.Entry<UUID, Run>> it = RUNS.entrySet().iterator(); it.hasNext(); ) {
            Run run = it.next().getValue();
            if (run.lab.equals(lab) && level.getPlayerByUUID(run.player) instanceof ServerPlayer player) {
                it.remove();
                giveBack(player, run.stack);
            }
        }
    }

    /** For tests: puts the needle of {@code player}'s beat at {@code at}. */
    public static void setNeedle(ServerPlayer player, float at) {
        Run run = RUNS.get(player.getUUID());
        if (run != null) {
            run.beatStart = player.level().getGameTime() - Math.round(at * BEAT_TICKS);
        }
    }
}
