package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.genjutsu.GazePower;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * What rods do to whoever they stand in. One: every jutsu costs half again as much and blows lose weight. Two: they can't run. Three:
 * they can't mould chakra. Five: they kneel. The great ones need twice as many. A line of light leads from every rod back to whoever it
 * came from, and a friend may pull one out (crouch and use).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneRods {
    public static final int MOST = 5, LASTS = 400, KNEELS = 80, SLOWS = 2, SILENCES = 3;
    public static final float COST = 1.5f, WEAKER = 0.12f;
    private static final UUID SLOW = UUID.fromString("0c5d5fd4-4f0e-4a55-9a9e-6b0c3ad1f7e2");

    private static final class Pierced {
        int rods;
        long until;
        LivingEntity by;
    }

    private static final Map<LivingEntity, Pierced> ALL = Rinnegan.bodies();

    private RinneRods() {}

    /** How many stand in {@code body}. */
    public static int in(LivingEntity body) {
        Pierced one = ALL.isEmpty() ? null : ALL.get(body);
        return one == null ? 0 : one.rods;
    }

    /** What that comes to: a mountain feels half of it. */
    private static int felt(LivingEntity body) {
        int rods = in(body);
        return rods > 0 && GazePower.fortress(body) ? rods / 2 : rods;
    }

    /** No chakra will come together. */
    public static boolean silent(LivingEntity body) {
        return !body.level().isClientSide() && felt(body) >= SILENCES;
    }

    /** What a jutsu costs them × this. */
    public static float cost(LivingEntity body) {
        return !body.level().isClientSide() && felt(body) > 0 ? COST : 1f;
    }

    /** One more goes in. */
    public static void stick(LivingEntity body, LivingEntity by) {
        ServerLevel level = (ServerLevel) body.level();
        Pierced one = ALL.computeIfAbsent(body, b -> new Pierced());
        int most = GazePower.fortress(body) ? MOST * 2 : MOST;
        one.rods = Math.min(most, one.rods + 1);
        one.until = level.getGameTime() + LASTS;
        one.by = by;
        RinneArts.sound(level, body.position(), NoirmSounds.RINNE_ROD.get(), 1.2f, 0.9f + 0.07f * one.rods);
        if (one.rods >= most) {
            one.rods = most == MOST ? SLOWS : SLOWS * 2;
            Vec3 heart = body.getBoundingBox().getCenter();
            CombatSystem.stun(body, KNEELS);
            RinneArts.pose(body, "kneel", KNEELS);
            Rinnegan.ripple(level, heart, 0.4f, 5f, 14, 1f, 0.8f, RinnePath.OUTER.color(), 0);
            Vfx.burst(level, Vfx.spark(0xB48CFF, 0.16f, 20), heart, 26, body.getBbWidth() * 0.5, 0.2);
            RinneArts.sound(level, body.position(), NoirmSounds.RINNE_BOWL.get(), 1f, 0.6f);
            Rinnegan.near(level, body.position(), 96, new RinnePackets.Rods(body.getId(), most, by.getId()));
            RinneClock.later(level, KNEELS, () -> tell(body));
        } else {
            tell(body);
        }
        slow(body);
    }

    private static void slow(LivingEntity body) {
        AttributeInstance speed = body.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        speed.removeModifier(SLOW);
        int felt = felt(body);
        if (felt >= SLOWS) {
            speed.addTransientModifier(new AttributeModifier(SLOW, "noirm rods", felt >= SILENCES ? -0.5 : -0.35, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    private static void tell(LivingEntity body) {
        Pierced one = ALL.get(body);
        if (body.level() instanceof ServerLevel level) {
            Rinnegan.near(level, body.position(), 128, new RinnePackets.Rods(body.getId(), one == null ? 0 : one.rods, one == null || one.by == null ? -1 : one.by.getId()));
        }
    }

    /** {@code much} of them are gone. */
    static void out(LivingEntity body, int much) {
        Pierced one = ALL.get(body);
        if (one == null) {
            return;
        }
        one.rods -= much;
        if (one.rods <= 0) {
            ALL.remove(body);
        }
        tell(body);
        slow(body);
    }

    @SubscribeEvent
    public static void rodsTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ALL.isEmpty()) {
            return;
        }
        for (Iterator<Map.Entry<LivingEntity, Pierced>> it = Map.copyOf(ALL).entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<LivingEntity, Pierced> entry = it.next();
            LivingEntity body = entry.getKey();
            if (body.isRemoved() || !body.isAlive()) {
                ALL.remove(body);
            } else if (body.level().getGameTime() >= entry.getValue().until) { // they go one after the other
                entry.getValue().until += 30;
                out(body, 1);
            } else if (felt(body) >= SLOWS && body.isSprinting()) {
                body.setSprinting(false);
            }
        }
    }

    @SubscribeEvent
    public static void rodsWeaken(LivingHurtEvent event) {
        if (!ALL.isEmpty() && event.getSource().getEntity() instanceof LivingEntity by && felt(by) > 0) {
            event.setAmount(event.getAmount() * (1f - WEAKER * Math.min(3, felt(by))));
        }
    }

    /** A friend takes hold of one. It shows them who it came from. */
    @SubscribeEvent
    public static void pullsOne(PlayerInteractEvent.EntityInteract event) {
        if (event.getEntity() instanceof ServerPlayer player && player.isCrouching() && event.getTarget() instanceof LivingEntity body && in(body) > 0 && ALL.get(body).by != player) {
            LivingEntity by = ALL.get(body).by;
            out(body, 1);
            RinneArts.sound(player.serverLevel(), body.position(), NoirmSounds.RINNE_ROD.get(), 1f, 1.4f);
            if (by != null && by.level() == player.level()) {
                Vfx.line(player.serverLevel(), body.getBoundingBox().getCenter(), by.getBoundingBox().getCenter(), new Vfx.Palette(0xE8DCFF, 0xB48CFF, 0x2A2140), 0.05f);
            }
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        }
    }

    @SubscribeEvent
    public static void rodsSeen(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof LivingEntity body && in(body) > 0 && event.getEntity() instanceof ServerPlayer player) {
            Pierced one = ALL.get(body);
            com.noirm.network.NoirmNetwork.sendToPlayer(player, new RinnePackets.Rods(body.getId(), one.rods, one.by == null ? -1 : one.by.getId()));
        }
    }

    @SubscribeEvent
    public static void rodsStopped(ServerStoppedEvent event) {
        ALL.clear();
    }
}
