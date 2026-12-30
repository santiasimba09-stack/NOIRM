package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.network.NoirmNetwork;
import com.noirm.world.Land;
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
        if (rinne.dreams() >= 2 && rinne.note("Lake") == 0 && !player.isSleeping() && player.level().isDay() && player.getRandom().nextInt(8) == 0 && lake(player)) {
            rinne.note("Lake", 1); // once in a life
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

    // ---------------------------------------------------------------- the lake

    /** How long it looks up, how far off it may lie, how wide it is at least and at most. */
    private static final int LOOKS_UP = 300, FAR = 56, LEAST = 11, MOST = 36;

    /** A whole lake shows the rings, and not only to {@code player}: whoever stands near sees it too. False: there is no lake here. */
    static boolean lake(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        net.minecraft.core.BlockPos best = null;
        int wide = 0;
        for (int i = 0; i < 26; i++) {
            double a = player.getRandom().nextDouble() * Math.PI * 2, far = 8 + player.getRandom().nextDouble() * (FAR - 8);
            net.minecraft.core.BlockPos at = water(level, player.blockPosition().offset((int) (Math.cos(a) * far), 0, (int) (Math.sin(a) * far)));
            if (at == null || Math.abs(at.getY() - player.getY()) > 24) {
                continue;
            }
            int r = wide(level, at);
            if (r > wide) {
                wide = r;
                best = at;
            }
        }
        for (int i = 0; best != null && i < 24 && wide < MOST; i++) { // from there to the middle of it
            int step = Math.max(3, 14 - i / 2);
            net.minecraft.core.BlockPos at = water(level, best.offset(player.getRandom().nextInt(step * 2 + 1) - step, 0, player.getRandom().nextInt(step * 2 + 1) - step));
            int r = at == null || at.getY() != best.getY() ? 0 : wide(level, at);
            if (r > wide) {
                wide = r;
                best = at;
            }
        }
        if (best == null || wide < LEAST) {
            return false;
        }
        net.minecraft.world.phys.Vec3 middle = new net.minecraft.world.phys.Vec3(best.getX() + 0.5, best.getY() + 0.9, best.getZ() + 0.5);
        double heard = wide + 70;
        Rinnegan.near(level, middle, heard, new RinnePackets.Omen(RinnePackets.Omen.LAKE, LOOKS_UP, best.getX() + " " + best.getY() + " " + best.getZ() + " " + wide));
        Rinnegan.near(level, middle, heard, new RinnePackets.Omen(RinnePackets.Omen.HUSH, LOOKS_UP, ""));
        for (Animal animal : level.getEntitiesOfClass(Animal.class, new net.minecraft.world.phys.AABB(best).inflate(wide + 24, 20, wide + 24), LivingEntity::isAlive)) {
            STARING.put(animal, new Stare(player.getId(), level.getGameTime() + LOOKS_UP));
        }
        List<com.noirm.entity.SparringNinja> people = level.getEntitiesOfClass(com.noirm.entity.SparringNinja.class, new net.minecraft.world.phys.AABB(best).inflate(wide + 24, 20, wide + 24),
                n -> n.isAlive() && n.getTarget() == null && !n.isYielded() && !n.isNoAi());
        RinneClock.later(level, 60, () -> {
            for (int i = 0; i < people.size(); i++) {
                com.noirm.entity.SparringNinja one = people.get(i);
                if (one.isAlive()) {
                    one.getNavigation().stop();
                    one.getLookControl().setLookAt(middle.x, middle.y, middle.z);
                    if (i < 3) {
                        Voices.say(one, "crew.noirm.rings.lake", 3, 70);
                    }
                }
            }
        });
        player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.noirm.rinnegan.lake").withStyle(net.minecraft.ChatFormatting.GRAY, net.minecraft.ChatFormatting.ITALIC));
        return true;
    }

    /** The still water at the top of that column, or null. */
    private static net.minecraft.core.BlockPos water(ServerLevel level, net.minecraft.core.BlockPos at) {
        if (!Land.ready(level, at)) {
            return null;
        }
        net.minecraft.core.BlockPos top = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, at).below();
        return level.getFluidState(top).is(net.minecraft.tags.FluidTags.WATER) && level.getFluidState(top).isSource() ? top : null;
    }

    /** How far it is water in every direction from {@code middle}, near enough: one shore in eight may be closer. */
    private static int wide(ServerLevel level, net.minecraft.core.BlockPos middle) {
        int[] far = new int[8];
        for (int k = 0; k < 8; k++) {
            double a = Math.PI * k / 4;
            for (int d = 2; d <= MOST; d += 2) {
                net.minecraft.core.BlockPos at = water(level, middle.offset((int) Math.round(Math.cos(a) * d), 0, (int) Math.round(Math.sin(a) * d)));
                if (at == null || at.getY() != middle.getY()) {
                    break;
                }
                far[k] = d;
            }
        }
        java.util.Arrays.sort(far);
        return far[1];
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
