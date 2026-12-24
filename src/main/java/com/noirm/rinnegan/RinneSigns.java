package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.network.NoirmNetwork;
import java.util.List;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The days between two dreams (docs/WAVE_RINNEGAN.md, answer 13): now and then every animal near falls silent, stops, and looks at
 * whoever is about to wake up. The rings in still water and the eyes that aren't theirs are the client's ({@code
 * client/rinnegan/DaySigns}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneSigns {
    /** For how long they stare (ticks), how near they are, and how many it takes for it to be worth seeing. */
    public static final int STARE = 150;
    private static final double NEAR = 18;
    private static final int ENOUGH = 2;
    /** Once in about this many seconds with animals near. */
    private static final int SELDOM = 90;

    private record Stare(int at, long until) {}

    private static final java.util.Map<LivingEntity, Stare> STARING = Rinnegan.bodies();

    private RinneSigns() {}

    /** Every second of a waking player's day. */
    static void day(ServerPlayer player, RinneData rinne) {
        if (player.tickCount % 200 < 20) {
            Rinnegan.send(player); // their game counts the days too (once a second is how often this runs)
        }
        if (rinne.dreams() > 0 && !player.isSleeping() && player.getRandom().nextInt(SELDOM) == 0) {
            stare(player);
        }
    }

    /** Every animal round {@code player} stops and looks. How many did. */
    public static int stare(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        List<Animal> near = level.getEntitiesOfClass(Animal.class, player.getBoundingBox().inflate(NEAR), a -> a.isAlive() && !a.isVehicle() && a.getTarget() == null && a.hurtTime == 0);
        if (near.size() < ENOUGH) {
            return 0;
        }
        long until = level.getGameTime() + STARE;
        near.forEach(a -> STARING.put(a, new Stare(player.getId(), until)));
        NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.HUSH, STARE, ""));
        return near.size();
    }

    /** {@code animal} is staring right now. */
    public static boolean stares(LivingEntity animal) {
        Stare stare = STARING.get(animal);
        return stare != null && stare.until > animal.level().getGameTime();
    }

    @SubscribeEvent
    public static void stareTick(LivingEvent.LivingTickEvent event) {
        if (STARING.isEmpty() || event.getEntity().level().isClientSide() || !(event.getEntity() instanceof PathfinderMob mob)) {
            return;
        }
        Stare stare = STARING.get(mob);
        if (stare == null) {
            return;
        }
        if (stare.until <= mob.level().getGameTime() || mob.hurtTime > 0 || !(mob.level().getEntity(stare.at) instanceof LivingEntity at)) {
            STARING.remove(mob);
            return;
        }
        mob.getNavigation().stop();
        mob.setDeltaMovement(mob.getDeltaMovement().multiply(0.2, 1, 0.2));
        mob.lookAt(EntityAnchorArgument.Anchor.EYES, at.getEyePosition());
        mob.setYBodyRot(net.minecraft.util.Mth.approachDegrees(mob.yBodyRot, mob.getYHeadRot(), 6f));
    }
}
