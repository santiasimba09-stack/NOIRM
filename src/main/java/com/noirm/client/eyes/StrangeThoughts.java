package com.noirm.client.eyes;

import com.noirm.Noirm;
import com.noirm.entity.NinjaLook;
import com.noirm.entity.SparringNinja;
import com.noirm.genjutsu.GazePackets;
import com.noirm.genjutsu.PlantedThought;
import com.noirm.registry.NoirmEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * A planted thought acted out on the victim's own screen, where nobody else can see it ({@link PlantedThought}): the aim that
 * slides off whoever it protects, the head that turns toward a place you have never been when you stand still, and the friend
 * who sits by your fire, waves, talks, and does not exist.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class StrangeThoughts {
    private static final int BODY = -770_311, WORDS = 14;
    /** Degrees a tick the aim slides, and the head turns. */
    private static final float SLIDES = 0.55f, TURNS = 0.35f;

    private static GazePackets.Thought thought = GazePackets.Thought.NONE;
    private static SparringNinja friend;
    private static int still, nextVisit = 20 * 40, stays, saysIn, unseen;
    private static int said = -1;

    private StrangeThoughts() {}

    public static void accept(GazePackets.Thought packet) {
        thought = packet;
        still = 0;
        nextVisit = 20 * 30;
        said = -1;
        goAway();
    }

    private static boolean has(PlantedThought.Rule rule) {
        return thought.rule() == rule.ordinal();
    }

    @SubscribeEvent
    public static void strangeTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || thought.rule() < 0 || mc.player == null || mc.level == null || mc.isPaused()) {
            return;
        }
        LocalPlayer me = mc.player;
        if (has(PlantedThought.Rule.MERCY)) {
            slideOff(mc, me);
        } else if (has(PlantedThought.Rule.LONGING)) {
            turnHome(mc, me);
        } else if (has(PlantedThought.Rule.COMPANION)) {
            company(mc, mc.level, me);
        }
    }

    /** Your aim doesn't stay on them. */
    private static void slideOff(Minecraft mc, LocalPlayer me) {
        if (mc.screen != null || !(mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit) || !hit.getEntity().getUUID().equals(thought.by())) {
            return;
        }
        Vec3 to = hit.getEntity().getBoundingBox().getCenter().subtract(me.getEyePosition());
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
        float off = Mth.wrapDegrees(me.getYRot() - yaw);
        me.setYRot(me.getYRot() + (off >= 0 ? SLIDES : -SLIDES));
    }

    /** Stand still for a while and you find yourself facing it. */
    private static void turnHome(Minecraft mc, LocalPlayer me) {
        boolean quiet = mc.screen == null && me.getDeltaMovement().horizontalDistanceSqr() < 1e-4 && !me.swinging && Math.abs(me.getYRot() - me.yRotO) < (still > 160 ? TURNS + 0.05f : 0.05f);
        still = quiet ? still + 1 : 0;
        if (still < 160 || still > 700) {
            return;
        }
        float yaw = (float) (Mth.atan2(thought.place().getZ() + 0.5 - me.getZ(), thought.place().getX() + 0.5 - me.getX()) * Mth.RAD_TO_DEG) - 90f;
        float off = Mth.wrapDegrees(yaw - me.getYRot()), step = Math.min(TURNS, Math.abs(off) * 0.03f);
        if (Math.abs(off) > 2) {
            me.setYRot(me.getYRot() + Math.signum(off) * step);
        }
    }

    // ================================================================ the friend

    private static void company(Minecraft mc, ClientLevel level, LocalPlayer me) {
        RandomSource r = level.random;
        if (friend == null) {
            if (--nextVisit <= 0) {
                nextVisit = 100;
                visit(level, me, r);
            }
            return;
        }
        if (friend.level() != level || friend.isRemoved()) {
            friend = null;
            nextVisit = 1200;
            return;
        }
        Vec3 to = me.position().subtract(friend.position());
        double far = to.length();
        boolean seen = me.getLookAngle().dot(friend.getEyePosition().subtract(me.getEyePosition()).normalize()) > 0.45;
        unseen = seen ? 0 : unseen + 1;
        face(friend, to);
        boolean others = !level.getEntitiesOfClass(Player.class, friend.getBoundingBox().inflate(18), p -> p != me).isEmpty();
        if (others && unseen > 5 || unseen > 10 && (stays <= 0 || far > 26 || friend.hurtTime > 0) || far > 60) {
            goAway();
            nextVisit = 20 * 60 * 3 + r.nextInt(20 * 60 * 4);
            return;
        }
        stays--;
        if (far > 7.5 && far < 26 && stays > 0) { // comes along, a few steps behind
            Vec3 step = to.normalize().scale(far > 13 ? 0.24 : 0.13);
            walk(level, step);
        } else {
            friend.walkAnimation.update(0, 0.4f);
        }
        if (--saysIn <= 0 && seen && far < 14) {
            saysIn = 20 * 18 + r.nextInt(20 * 25);
            int line = r.nextInt(WORDS);
            line = line == said ? (line + 1) % WORDS : line;
            said = line;
            me.sendSystemMessage(Component.literal("<" + thought.friend() + "> ").append(Component.translatable("thought.noirm.friend." + line, me.getDisplayName())).withStyle(ChatFormatting.WHITE));
            if (r.nextInt(3) == 0) {
                friend.swing(InteractionHand.MAIN_HAND, false);
            }
        }
    }

    private static void walk(ClientLevel level, Vec3 step) {
        double x = friend.getX() + step.x, z = friend.getZ() + step.z;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(Mth.floor(x), Mth.floor(friend.getY()) + 1, Mth.floor(z));
        double y = Double.NaN;
        for (int i = 0; i < 5; i++, p.move(0, -1, 0)) {
            var shape = level.getBlockState(p).getCollisionShape(level, p);
            if (!shape.isEmpty()) {
                y = p.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
                break;
            }
        }
        if (Double.isNaN(y) || !level.getBlockState(BlockPos.containing(x, y + 1, z)).getCollisionShape(level, BlockPos.containing(x, y + 1, z)).isEmpty()) {
            friend.walkAnimation.update(0, 0.4f);
            return;
        }
        friend.setPos(x, friend.getY() + Mth.clamp(y - friend.getY(), -0.5, 0.35), z);
        friend.walkAnimation.update((float) step.length() * 4f, 0.4f);
    }

    private static void face(SparringNinja one, Vec3 to) {
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
        one.setYRot(Mth.approachDegrees(one.getYRot(), yaw, 9));
        one.yBodyRot = one.getYRot();
        one.setYHeadRot(one.getYRot());
        one.setXRot((float) -(Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG) * 0.6f);
    }

    /** They are there when you turn round: a few blocks behind or beside you, on the ground, only when nobody else is near. */
    private static void visit(ClientLevel level, LocalPlayer me, RandomSource r) {
        if (!level.getEntitiesOfClass(Player.class, me.getBoundingBox().inflate(32), p -> p != me).isEmpty() || me.isUnderWater()) {
            return;
        }
        double angle = Math.toRadians(me.getYRot() + (r.nextBoolean() ? 1 : -1) * (100 + r.nextInt(70))), far = 5 + r.nextDouble() * 4;
        int x = Mth.floor(me.getX() - Math.sin(angle) * far), z = Mth.floor(me.getZ() + Math.cos(angle) * far);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (Math.abs(y - me.getY()) > 4 || !level.getFluidState(new BlockPos(x, y - 1, z)).isEmpty()) {
            return;
        }
        SparringNinja one = NoirmEntities.SPARRING_NINJA.get().create(level);
        if (one == null) {
            return;
        }
        one.setId(BODY);
        one.changeOutfit(NinjaLook.key("senju", thought.seed()));
        one.setCustomName(Component.literal(thought.friend()));
        one.setCustomNameVisible(true);
        one.setNoAi(true);
        one.moveTo(x + 0.5, y, z + 0.5, 0, 0);
        level.putNonPlayerEntity(BODY, one);
        friend = one;
        face(one, me.position().subtract(one.position()));
        one.setYRot((float) (Mth.atan2(me.getZ() - z, me.getX() - x) * Mth.RAD_TO_DEG) - 90f);
        stays = 20 * (60 + r.nextInt(90));
        saysIn = 30;
        unseen = 0;
    }

    private static void goAway() {
        if (friend != null) {
            friend.level().playLocalSound(friend.getX(), friend.getY(), friend.getZ(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, net.minecraft.sounds.SoundSource.AMBIENT, 0.15f, 0.5f, false);
            if (friend.level() instanceof ClientLevel level) {
                level.removeEntity(BODY, Entity.RemovalReason.DISCARDED);
            }
            friend = null;
        }
    }

    @SubscribeEvent
    public static void strangeLeft(ClientPlayerNetworkEvent.LoggingOut event) {
        thought = GazePackets.Thought.NONE;
        friend = null;
    }
}
