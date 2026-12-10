package com.noirm.mind;

import com.noirm.master.MasterPerks;
import com.noirm.player.ShinobiData;
import com.noirm.science.InnerWorlds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;

/**
 * The ways into the mindscape (docs/WAVE_SCIENCE.md, S2; the owner chose "meditation, special places and a master's
 * seal"): meditate long enough and the door to your mind opens; sneak while it's open to step through.
 * <ul>
 *   <li>alone: {@link #ALONE_SECONDS} of meditation;</li>
 *   <li>with Taiko's first lesson (the way in): {@link #WAY_SECONDS};</li>
 *   <li>facing falling water (a waterfall: the Falls of Truth, or any other): {@link #FALLS_SECONDS};</li>
 *   <li>with Taiko's seal on your mind: {@link #SEAL_SECONDS}, anywhere;</li>
 *   <li>a mind seal scroll opens it at once (one use).</li>
 * </ul>
 */
public final class MindWays {
    public static final int ALONE_SECONDS = 180, WAY_SECONDS = 45, FALLS_SECONDS = 15, SEAL_SECONDS = 5;
    /** Falling water within this many blocks (and at least {@link #FALLS_BLOCKS} of it) makes a waterfall. */
    public static final int FALLS_REACH = 4, FALLS_BLOCKS = 6;
    public static final String MIND_WAY = "mind_way", BEAST_RHYTHM = "beast_rhythm", MIND_OVER_ILLUSION = "mind_over_illusion",
            MIND_SEAL = "mind_seal";
    /** Mind Over Illusion: this much more genjutsu resistance. Beast Rhythm: one more safe tail. */
    public static final float ILLUSION_RESIST = 0.05f;
    /** What the inhabitants' trials give: Kāma grows this much as fast, the Curse Mark's takeovers this likely, the cells' takeover this fast. */
    public static final float KAMA_RESOLVE_FACTOR = 0.6f, CURSE_QUIET_FACTOR = 0.5f, CELLS_HOLD_FACTOR = 0.6f;

    private MindWays() {}

    /** Seconds of meditation that open {@code player}'s mind where they sit. */
    public static int doorSeconds(Player player, ShinobiData data, boolean falls) {
        int s = ALONE_SECONDS;
        if (MasterPerks.has(data, MIND_WAY)) {
            s = Math.min(s, WAY_SECONDS);
        }
        if (falls) {
            s = Math.min(s, FALLS_SECONDS);
        }
        if (MindData.flag(player, MindData.SEAL)) {
            s = Math.min(s, SEAL_SECONDS);
        }
        return s;
    }

    /**
     * Whether there's a waterfall by {@code pos}: enough falling water close by. Falling water counts, and so does
     * still water standing in a column with air beside it (water two blocks up, and open to the air on a side: a
     * curtain, not a lake or a pool), the way the sanctuary's falls are built.
     */
    public static boolean nearFalls(Level level, BlockPos pos) {
        int found = 0;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-FALLS_REACH, -1, -FALLS_REACH), pos.offset(FALLS_REACH, 5, FALLS_REACH))) {
            FluidState fs = level.getFluidState(p);
            if (!fs.is(net.minecraft.tags.FluidTags.WATER)) {
                continue;
            }
            boolean falls = !fs.isSource() && fs.getValue(FlowingFluid.FALLING);
            if (!falls && level.getFluidState(p.above()).is(net.minecraft.tags.FluidTags.WATER)
                    && level.getFluidState(p.above(2)).is(net.minecraft.tags.FluidTags.WATER)) {
                for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    falls |= level.getBlockState(p.relative(d)).isAir();
                }
            }
            if (falls && ++found >= FALLS_BLOCKS) {
                return true;
            }
        }
        return false;
    }

    /**
     * One tick of meditation ({@code ticks} so far; from {@code Meditation.tick}): the door, and stepping through it.
     * Returns true when the player stepped in (meditation has ended quietly).
     */
    public static boolean meditating(Player player, ShinobiData data, int ticks) {
        if (!(player instanceof ServerPlayer sp) || InnerWorlds.inner(player.level()) || Mindscape.inSession(player) || ticks < 20) {
            return false;
        }
        if (ticks % 20 == 0) {
            boolean falls = nearFalls(player.level(), player.blockPosition());
            if (falls) {
                com.noirm.master.Apprentices.progress(player, "falls_sit", 1f); // Taiko's first lesson
            }
            player.getPersistentData().putInt("noirm_mind_door", doorSeconds(player, data, falls) * 20);
        }
        int need = player.getPersistentData().contains("noirm_mind_door") ? player.getPersistentData().getInt("noirm_mind_door") : ALONE_SECONDS * 20;
        if (ticks < need) {
            return false;
        }
        if (ticks == need) {
            player.sendSystemMessage(Component.translatable("mind.noirm.door_open").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
        } else if (ticks % 40 == 0) {
            player.displayClientMessage(Component.translatable("mind.noirm.door_hint").withStyle(ChatFormatting.DARK_AQUA), true);
        }
        if (player.isShiftKeyDown()) {
            player.getPersistentData().remove("noirm_mind_door");
            com.noirm.senjutsu.Meditation.endQuietly(player, data);
            Mindscape.enter(sp, null);
            return true;
        }
        return false;
    }

    /** Genjutsu resistance from the mind (endured, trials won, the dark self, Taiko's lesson). */
    public static float genjutsuResist(Player player, ShinobiData data) {
        return MindData.genjutsuResist(player) + (MasterPerks.has(data, MIND_OVER_ILLUSION) ? ILLUSION_RESIST : 0f);
    }

    /** Extra safe tails the mind gives a jinchūriki (the beast's tug-of-war won, Beast Rhythm). */
    public static int extraTails(Player player, ShinobiData data) {
        return (MindData.flag(player, MindData.BEAST_CONTROL) ? 1 : 0) + (MasterPerks.has(data, BEAST_RHYTHM) ? 1 : 0);
    }
}
