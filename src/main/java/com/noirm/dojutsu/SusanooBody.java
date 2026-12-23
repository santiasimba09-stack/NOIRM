package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.data.BodyMaps;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;

/**
 * What a giant with legs makes of its user's own body, on both sides: the user hangs in its breast, so their eyes (and what
 * can strike them) reach that high while their feet stay the giant's feet; they stride, step over walls, leap, and the
 * colossus flies. {@link Susanoo} says how high on the server, {@code client/eyes/ClientSusanoo} on the client.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class SusanooBody {
    /** How wide the body is that can be struck, and how far over the user's feet their eyes are. */
    public static final float WIDE = 1.6f, EYES = 1.62f;
    /** What each stage adds to a step (blocks), a stride (share) and a leap (blocks per tick, upwards). */
    public static final float[] STEP = {0, 0, 0, 0, 2.4f, 4.4f};
    public static final float[] STRIDE = {0, 0, 0, 0, 0.35f, 0.7f};
    public static final float[] LEAP = {0, 0, 0, 0, 0.5f, 0.75f};
    /** The colossus on its wings: how fast (the game's own creative flight is 0.05). */
    public static final float FLIGHT = 0.085f;

    private static final UUID STEP_ID = UUID.fromString("6f1b0f52-8a55-4ad5-9a51-1f8c3a7a5e01");
    private static final UUID STRIDE_ID = UUID.fromString("6f1b0f52-8a55-4ad5-9a51-1f8c3a7a5e02");
    /** How high in its giant each user's feet are (server and client bodies are different objects). */
    private static final Map<LivingEntity, Float> LIFTED = BodyMaps.weak();

    private SusanooBody() {}

    /** Blocks between the giant's feet and its user's (0: they stand on the ground). */
    public static float heart(LivingEntity entity) {
        return LIFTED.isEmpty() ? 0f : LIFTED.getOrDefault(entity, 0f);
    }

    /** Sets how high {@code entity} hangs now; their eyes and the body that can be struck follow. */
    public static void lift(LivingEntity entity, float heart) {
        Float before = LIFTED.get(entity);
        if (heart < 0.02f ? before == null : before != null && Math.abs(before - heart) < 0.02f) {
            return;
        }
        if (heart < 0.02f) {
            LIFTED.remove(entity);
        } else {
            LIFTED.put(entity, heart);
        }
        entity.refreshDimensions();
    }

    /** Its legs under them: how they walk at {@code stage} (0: their own legs again). Server. */
    public static void stride(LivingEntity entity, int stage) {
        set(entity.getAttribute(ForgeMod.STEP_HEIGHT_ADDITION.get()), STEP_ID, STEP[stage], AttributeModifier.Operation.ADDITION);
        set(entity.getAttribute(Attributes.MOVEMENT_SPEED), STRIDE_ID, STRIDE[stage], AttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    private static void set(AttributeInstance attribute, UUID id, float amount, AttributeModifier.Operation how) {
        if (attribute == null) {
            return;
        }
        AttributeModifier now = attribute.getModifier(id);
        if (now == null ? amount == 0 : now.getAmount() == amount) {
            return;
        }
        attribute.removeModifier(id);
        if (amount != 0) {
            attribute.addTransientModifier(new AttributeModifier(id, "noirm susanoo", amount, how));
        }
    }

    /** Opens or folds the colossus's wings: its user flies as in creative (jump twice), or no longer. Server. */
    public static void wings(LivingEntity entity, boolean open) {
        if (!(entity instanceof Player player) || player.getAbilities().instabuild || player.isSpectator()) {
            return;
        }
        var abilities = player.getAbilities();
        if (abilities.mayfly == open) {
            return;
        }
        abilities.mayfly = open;
        abilities.flying &= open;
        abilities.setFlyingSpeed(open ? FLIGHT : 0.05f);
        player.onUpdateAbilities();
    }

    public static boolean isFlying(LivingEntity entity) {
        return entity instanceof Player player && player.getAbilities().flying;
    }

    // ---------------------------------------------------------------- events

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void size(EntityEvent.Size event) {
        if (LIFTED.isEmpty() || !(event.getEntity() instanceof LivingEntity living)) {
            return;
        }
        Float heart = LIFTED.get(living);
        if (heart != null) {
            float wide = Math.max(event.getNewSize().width, WIDE * Math.min(1f, heart / SusanooShape.HEART[4]));
            event.setNewSize(EntityDimensions.scalable(wide, heart + EYES + 0.25f));
            event.setNewEyeHeight(heart + EYES);
        }
    }

    /** So heavy a body leaps from its own legs (the server's players jump on their client, so both sides ask). */
    @SubscribeEvent
    public static void jump(LivingEvent.LivingJumpEvent event) {
        LivingEntity entity = event.getEntity();
        float heart = heart(entity);
        if (heart > 0f) {
            entity.setDeltaMovement(entity.getDeltaMovement().add(0, LEAP[heart > SusanooShape.HEART[4] + 0.5f ? 5 : 4], 0));
        }
    }

    /** Leaves and walls at the height of its breast don't choke anybody. */
    @SubscribeEvent
    public static void attacked(LivingAttackEvent event) {
        if (event.getSource().is(net.minecraft.world.damagesource.DamageTypes.IN_WALL) && heart(event.getEntity()) > 0f) {
            event.setCanceled(true);
        }
    }

    /** Whoever left the game on the wing comes back with their own speed. */
    @SubscribeEvent
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (Math.abs(event.getEntity().getAbilities().getFlyingSpeed() - FLIGHT) < 1e-4f) {
            event.getEntity().getAbilities().setFlyingSpeed(0.05f);
            event.getEntity().onUpdateAbilities();
        }
    }
}
