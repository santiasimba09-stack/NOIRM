package com.noirm.creator;

import com.noirm.config.NoirmConfig;
import com.noirm.player.ShinobiData;
import com.noirm.workout.Exercise.Part;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.ForgeMod;

import java.util.UUID;

/**
 * What a body's size does. Tall arms reach further, short legs are quicker; in the middle nothing changes. And what training does to a
 * body: the parts that work grow ({@code workout/Body}), whatever build was chosen.
 */
public final class Stature {
    /** At the tallest (1.25) and the shortest (0.80): blocks of reach, share of speed. */
    public static final float TALL_REACH = 0.45f, SHORT_REACH = -0.30f, TALL_SPEED = -0.05f, SHORT_SPEED = 0.06f;
    /** Nobody is too tall for a door. */
    public static final float TALLEST_BOX = 1.95f, HIGHEST_EYES = 1.80f;
    private static final UUID SPEED_ID = UUID.fromString("6b1f5a52-4b0c-4c1e-9f53-2d60a7c0e601"), HAND_ID = UUID.fromString("6b1f5a52-4b0c-4c1e-9f53-2d60a7c0e602"),
            BLOCK_ID = UUID.fromString("6b1f5a52-4b0c-4c1e-9f53-2d60a7c0e603");

    private Stature() {}

    private static float between(float height, float tall, float small) {
        return height >= 1f ? (height - 1f) / (PlayerLook.MAX_HEIGHT - 1f) * tall : (1f - height) / (1f - PlayerLook.MIN_HEIGHT) * small;
    }

    /** Blocks a body of this height reaches further (or less far). */
    public static float reach(float height) {
        return NoirmConfig.HEIGHT_MATTERS.get() ? between(height, TALL_REACH, SHORT_REACH) : 0f;
    }

    /** The share of speed it gains or loses. */
    public static float speed(float height) {
        return NoirmConfig.HEIGHT_MATTERS.get() ? between(height, TALL_SPEED, SHORT_SPEED) : 0f;
    }

    /** What to add to a move's range. */
    public static float reach(Entity entity) {
        return entity instanceof Player player ? reach(CharacterCreator.height(player)) : 0f;
    }

    /** Puts a player's height into their attributes (server; again whenever the height or the body changes). */
    static void apply(Player player) {
        float height = CharacterCreator.height(player);
        put(player, Attributes.MOVEMENT_SPEED, SPEED_ID, speed(height), AttributeModifier.Operation.MULTIPLY_BASE);
        put(player, ForgeMod.ENTITY_REACH.get(), HAND_ID, reach(height), AttributeModifier.Operation.ADDITION);
        put(player, ForgeMod.BLOCK_REACH.get(), BLOCK_ID, reach(height), AttributeModifier.Operation.ADDITION);
    }

    private static void put(Player player, Attribute attribute, UUID id, float amount, AttributeModifier.Operation how) {
        AttributeInstance at = player.getAttribute(attribute);
        if (at == null) {
            return;
        }
        AttributeModifier old = at.getModifier(id);
        if (old != null && Math.abs(old.getAmount() - amount) < 1e-4) {
            return;
        }
        at.removeModifier(id);
        if (Math.abs(amount) > 1e-4) {
            at.addTransientModifier(new AttributeModifier(id, "Height", amount, how));
        }
    }

    // ------------------------------------------------------------ training

    /** What training has put on this body, for telling when it changed: a digit for the arms, the legs and the core. */
    public static String trained(ShinobiData data) {
        var body = data.body();
        return !NoirmConfig.BODIES_GROW.get() ? "000" : "" + body.grown(Part.ARMS) + body.grown(Part.LEGS) + body.grown(Part.CORE);
    }

    /** The look others see: the one that was chosen, on a body that has trained. */
    public static PlayerLook seen(ShinobiData data) {
        PlayerLook look = data.creator().look();
        String steps = trained(data);
        if (look == null || steps.equals("000")) {
            return look;
        }
        return look.copy().setDial(PlayerLook.Dial.ARMS, steps.charAt(0) - '0').setDial(PlayerLook.Dial.LEGS, steps.charAt(1) - '0').setDial(PlayerLook.Dial.CORE, steps.charAt(2) - '0');
    }
}
