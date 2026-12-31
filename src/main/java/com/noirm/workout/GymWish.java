package com.noirm.workout;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** The small things a player asks for while training. */
public enum GymWish {
    /** Get up; with 1 the weight falls. */
    STOP,
    /** Take a weight on the shoulder, or put it down; {@code number} the thing's id. */
    CARRY,
    /** Set out on a run ({@code number} 1: on the hands), or stop it; and the pace, {@code number} up or down. */
    RUN, PACE,
    /** Throw what they carry. */
    THROW,
    /** Tear a stone or a trunk out of the land, where they look. */
    TEAR,
    /** The weights they wear fall off. */
    DROP_WEIGHTS,
    /** Settings of their own body: "easy", "grows", "daily". */
    TOGGLE,
    /** A promise to themselves for the week: {@code word} what, {@code number} how many. */
    VOW,
    /** A game for the head ({@link Mind}): {@code word} which; {@code number} -1 it begins, -2 it goes on, else the score. */
    MIND,
    /** Up a trunk ({@link TreeRun}): {@code number} -1 it begins, 1 they reached the crown, else they came off. */
    TREE,
    /** The journal: {@code word} "" asks for its pages, "quit" ends a master's programme, "skip" lets {@code number} days pass ({@link Montage}). */
    JOURNAL,
    /** What somebody of the crew trains while you do something else: {@code number} the ninja's id, {@code word} the plan ({@link CrewPlans}). */
    PLAN,
    /** Arm wrestling ({@link ArmWrestle}): {@code number} how well a push was timed (0 to 1000), or -1 to give up. */
    PUSH;

    void grant(ServerPlayer player, int number, String word) {
        Body body = Body.of(player);
        if (body == null) {
            return;
        }
        switch (this) {
            case STOP -> Workouts.end(player, number == 1);
            case CARRY -> {
                LiftEntity on = LiftEntity.carried(player);
                if (on != null) {
                    on.letGo(player, false);
                } else if (player.level().getEntity(number) instanceof LiftEntity lift && lift.free(player) && lift.distanceToSqr(player) < 36) {
                    lift.carry(player);
                }
            }
            case RUN -> {
                if (Running.of(player) != null) {
                    Running.end(player);
                } else {
                    Running.begin(player, number == 1);
                }
            }
            case PACE -> Running.pace(player, number > 0 ? 1 : -1);
            case THROW -> {
                LiftEntity on = LiftEntity.carried(player);
                if (on != null) {
                    on.hurl(player);
                }
            }
            case TEAR -> {
                if (player.pick(4.5, 1f, false) instanceof net.minecraft.world.phys.BlockHitResult hit && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
                    Uproot.tear(player, hit.getBlockPos());
                }
            }
            case DROP_WEIGHTS -> Weights.drop(player);
            case TOGGLE -> {
                boolean now;
                switch (word) {
                    case "easy" -> now = body.easy = !body.easy;
                    case "grows" -> now = body.grows = !body.grows;
                    case "daily" -> now = body.daily = !body.daily;
                    default -> {
                        return;
                    }
                }
                body.touch();
                player.displayClientMessage(Component.translatable("message.noirm.gym." + word + (now ? ".on" : ".off")), true);
                if (word.equals("grows")) {
                    com.noirm.creator.CharacterCreator.broadcastLook(player);
                }
            }
            case MIND -> {
                if (number == -1) {
                    Mind.begin(player, word);
                } else if (number == -2) {
                    Mind.goesOn(player);
                } else {
                    Mind.finish(player, number);
                }
            }
            case TREE -> {
                if (number == -1) {
                    TreeRun.begin(player);
                } else {
                    TreeRun.end(player, number == 1);
                }
            }
            case VOW -> Journal.vow(player, body, word, number);
            case JOURNAL -> {
                switch (word) {
                    case "quit" -> Programme.quit(player);
                    case "skip" -> Montage.begin(player, number);
                    default -> Journal.pages(player);
                }
            }
            case PLAN -> CrewPlans.set(player, number, word);
            case PUSH -> ArmWrestle.push(player, number);
        }
    }
}
