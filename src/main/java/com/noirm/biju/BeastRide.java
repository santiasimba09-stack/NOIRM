package com.noirm.biju;

import com.noirm.Noirm;
import com.noirm.data.BodyMaps;
import com.noirm.entity.TailedBeast;
import com.noirm.genjutsu.MindControl;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/**
 * A tailed beast whose mind your eyes hold carries you on its head (docs/WAVE_BOTH_EYES.md). It walks where you push it,
 * looks where you look, and strikes when you do: the claw with an attack, its ball with a use. The server steers, so a
 * 60-block beast keeps its own weight.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class BeastRide {
    public static final int CLAW = 0, BALL = 1;
    private static final double SEES = 110;
    /** Beasts somebody just got down from: no fall hurts them there for a moment. */
    private static final Map<TailedBeast, Long> SAFE_LANDING = BodyMaps.weak();

    private BeastRide() {}

    /** Whoever rides {@code entity} by right of the eyes that hold it, or null. */
    public static ServerPlayer rider(Entity entity) {
        return entity instanceof TailedBeast beast && beast.getFirstPassenger() instanceof ServerPlayer player && player.getUUID().equals(MindControl.holder(beast)) ? player : null;
    }

    /** Where the rider stands: the crown of its head. */
    public static Vec3 crown(TailedBeast beast) {
        float s = beast.scale(), yaw = beast.yBodyRot * Mth.DEG_TO_RAD;
        double up = beast.isGiant() ? 2.17 : beast.isShukaku() ? 1.98 : 1.42, ahead = beast.isGiant() ? 1.36 : beast.isShukaku() ? 1.3 : 0.62;
        return beast.position().add(-Mth.sin(yaw) * ahead * s, up * s, Mth.cos(yaw) * ahead * s);
    }

    /** Empty-handed, on a beast you hold: up you go. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void climb(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget() instanceof TailedBeast beast && event.getHand() == InteractionHand.MAIN_HAND && event.getItemStack().isEmpty() && beast.getPassengers().isEmpty()) {
            if (event.getEntity() instanceof ServerPlayer player && mount(player, beast)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            }
        }
    }

    public static boolean mount(ServerPlayer player, TailedBeast beast) {
        if (!player.getUUID().equals(MindControl.holder(beast)) || beast.isSubdued() || !player.startRiding(beast, true)) {
            return false;
        }
        MindControl.order(beast, MindControl.Order.FOLLOW);
        beast.playSound(SoundEvents.RAVAGER_CELEBRATE, 3f, 0.5f);
        player.displayClientMessage(Component.translatable("message.noirm.beast.ride").withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    /** Every tick of a ridden beast (server): its feet follow your keys. True while somebody rides. */
    public static boolean steer(TailedBeast beast) {
        ServerPlayer rider = rider(beast);
        if (rider == null) {
            return false;
        }
        beast.setTarget(null);
        beast.getNavigation().stop();
        float ahead = rider.zza, side = rider.xxa;
        boolean busy = beast.isGiant() ? !beast.giant().idle() : com.noirm.combat.CombatStates.get(beast).phase() != com.noirm.combat.CombatPhase.IDLE;
        float yaw = rider.getYRot() - (float) (Mth.atan2(side, Math.abs(ahead) < 0.01f ? 0.0001f : Math.max(0.01f, ahead)) * Mth.RAD_TO_DEG);
        boolean walks = (ahead > 0.01f || Math.abs(side) > 0.01f) && !busy;
        Vec3 way = Vec3.directionFromRotation(0, yaw);
        if (beast.isGiant()) {
            if (walks) {
                beast.giant().walkTo(beast.position().add(way.scale(40)), beast.giant().stride(rider.isSprinting()));
            } else {
                beast.giant().stop();
                beast.giant().lookToward(rider.getLookAngle());
            }
            return true;
        }
        float want = walks ? yaw : rider.getYRot();
        beast.setYRot(Mth.approachDegrees(beast.getYRot(), want, 9f));
        beast.yBodyRot = beast.getYRot();
        beast.yHeadRot = Mth.approachDegrees(beast.yHeadRot, rider.getYRot(), 14f);
        beast.setXRot(rider.getXRot() * 0.4f);
        if (walks) {
            Vec3 f = Vec3.directionFromRotation(0, beast.getYRot());
            double turn = Math.max(0, f.dot(way)), v = (rider.isSprinting() ? 0.48 : 0.3) * turn;
            Vec3 now = beast.getDeltaMovement();
            beast.setDeltaMovement(Mth.lerp(0.35, now.x, f.x * v), beast.horizontalCollision && beast.onGround() ? 0.5 : now.y, Mth.lerp(0.35, now.z, f.z * v));
            beast.setMaxUpStep(2.1f);
        }
        return true;
    }

    /** The rider strikes or fires ({@link #CLAW}, {@link #BALL}). */
    public static void order(ServerPlayer rider, int what) {
        if (!(rider.getVehicle() instanceof TailedBeast beast) || rider(beast) != rider || beast.isSubdued()) {
            return;
        }
        Vec3 aim = aim(rider, beast);
        if (beast.isGiant()) {
            beast.giant().rideStrike(aim, what == BALL);
        } else {
            beast.rideStrike(aim, what == BALL);
        }
    }

    /** What the rider looks at: somebody, else the ground. */
    private static Vec3 aim(ServerPlayer rider, TailedBeast beast) {
        Vec3 from = rider.getEyePosition(), to = from.add(rider.getLookAngle().scale(SEES));
        HitResult ground = rider.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, rider));
        Vec3 end = ground.getType() == HitResult.Type.MISS ? to : ground.getLocation();
        EntityHitResult hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(rider.level(), rider, from, end, new AABB(from, end).inflate(2),
                e -> e != beast && e != rider && e instanceof LivingEntity && e.isAlive() && !e.isSpectator(), 1.2f);
        return hit != null ? hit.getEntity().getBoundingBox().getCenter() : end;
    }

    // ================================================================ on its head you are out of its own way

    /** Its own blows don't touch whoever it carries. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void notItsRider(LivingAttackEvent event) {
        if (event.getSource().getEntity() instanceof TailedBeast beast && (event.getEntity().getVehicle() == beast || event.getEntity().getUUID().equals(MindControl.holder(beast)))) {
            event.setCanceled(true);
        }
    }

    /** Getting down from sixty blocks up: the beast sets you on its paw. */
    public static Vec3 down(TailedBeast beast) {
        SAFE_LANDING.put(beast, beast.level().getGameTime());
        Vec3 side = Vec3.directionFromRotation(0, beast.yBodyRot + 90).scale(beast.getBbWidth() * 0.5 + 1.5);
        Vec3 at = beast.position().add(side);
        int y = beast.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x), Mth.floor(at.z));
        return new Vec3(at.x, Math.abs(y - beast.getY()) < 12 ? y : beast.getY(), at.z);
    }

    @SubscribeEvent
    public static void setDown(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getDistance() > 3) {
            long now = player.level().getGameTime();
            SAFE_LANDING.entrySet().removeIf(e -> now - e.getValue() > 100 || e.getKey().isRemoved());
            if (SAFE_LANDING.keySet().stream().anyMatch(b -> b.level() == player.level() && b.distanceTo(player) < b.getBbWidth() + 12)) {
                event.setCanceled(true);
            }
        }
    }
}
