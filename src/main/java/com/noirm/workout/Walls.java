package com.noirm.workout;

import com.noirm.player.ShinobiCapability;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/**
 * The walls: at 50, 100, 200, 400 and 800, Strength, Speed and Stamina stop growing until something great is done. Strength: move the heaviest thing you can move,
 * once. Speed: a round of the wooden man without a miss, or a race won. Stamina: a long run or swim without stopping. Or, for any of them, live through a fight
 * that nearly killed you. It never stops anybody for long; it makes the moment one to remember.
 */
public final class Walls {
    public enum Of { STRENGTH, SPEED, STAMINA }

    private Walls() {}

    /** How many walls are below this value. */
    public static int passed(float value) {
        int n = 0;
        for (int at : Body.WALLS) {
            n += value >= at ? 1 : 0;
        }
        return n;
    }

    static int broken(Body b, Of of) {
        return switch (of) {
            case STRENGTH -> b.wallsBroken;
            case SPEED -> b.wallsBrokenSpeed;
            case STAMINA -> b.wallsBrokenStamina;
        };
    }

    /** The highest value they can have now. */
    public static float ceiling(Body b, Of of) {
        int n = broken(b, of);
        return n >= Body.WALLS.length ? Float.MAX_VALUE : Body.WALLS[n];
    }

    /** At the wall (the next point is on its other side)? */
    public static boolean at(Body b, Of of, float value) {
        return value >= ceiling(b, of) - 1f;
    }

    /** Would the next point go through a wall that still stands? Says so once in a while. */
    public static boolean stops(Player player, Of of, float next) {
        Body b = Body.of(player);
        if (b == null || next < ceiling(b, of)) {
            return false;
        }
        String said = "wall_said_" + of.name().toLowerCase(java.util.Locale.ROOT);
        if (b.count(said) != (int) ceiling(b, of)) {
            b.add(said, (int) ceiling(b, of) - b.count(said));
            player.displayClientMessage(Component.translatable("message.noirm.wall." + of.name().toLowerCase(java.util.Locale.ROOT), (int) ceiling(b, of)).withStyle(ChatFormatting.GOLD), false);
        }
        return true;
    }

    /** Something great was done: the wall in front of them falls, if they stand before one. */
    public static boolean feat(Player player, Of of) {
        return ShinobiCapability.get(player).map(d -> {
            Body b = d.body();
            float value = switch (of) {
                case STRENGTH -> d.skills().get(com.noirm.training.Skills.Skill.STRENGTH);
                case SPEED -> d.getSpeed();
                case STAMINA -> d.skills().get(com.noirm.training.Skills.Skill.STAMINA);
            };
            if (!at(b, of, value)) {
                return false;
            }
            int wall = (int) ceiling(b, of);
            switch (of) {
                case STRENGTH -> b.wallsBroken++;
                case SPEED -> b.wallsBrokenSpeed++;
                case STAMINA -> b.wallsBrokenStamina++;
            }
            b.touch();
            // The worse the start, the more it is worth (a path for those without talent).
            float reward = 0.6f * com.noirm.training.TrainingSystem.xpToNext(value) * (1.6f - Math.min(1f, Gains.talent(d)));
            Gains.give(player, of.name().toLowerCase(java.util.Locale.ROOT), reward);
            player.displayClientMessage(Component.translatable("message.noirm.wall_broken", Component.translatable("wall.noirm." + of.name().toLowerCase(java.util.Locale.ROOT)), wall)
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
            if (player.level() instanceof ServerLevel level) {
                level.playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.5f, 0.7f);
                Workouts.golden(level, player, 60);
            }
            return true;
        }).orElse(false);
    }
}
