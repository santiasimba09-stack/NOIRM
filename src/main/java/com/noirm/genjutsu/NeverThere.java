package com.noirm.genjutsu;

import com.noirm.Noirm;
import com.noirm.clanlife.NightVisits;
import com.noirm.data.BodyMaps;
import com.noirm.dojutsu.Byakugan;
import com.noirm.dojutsu.EyeArtPackets;
import com.noirm.dojutsu.Sharingan;
import com.noirm.dojutsu.SunsEye;
import com.noirm.entity.SparringNinja;
import com.noirm.network.NoirmNetwork;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * An elite Uchiha whose eyes you have been looking into plays with you: the next one you strike is made of crows, and
 * they are behind you. One black feather falls when the web is spun. Look at their feet for a while and it comes apart.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class NeverThere {
    /** Eye to eye for this long, and it's spun; eyes off theirs for this long, and it's gone. */
    public static final int SPINS = 45, FADES = 60, HOLDS = 240;
    /** Between two of them, by the same ninja. */
    public static final int REST = 440;
    public static final float CHANCE = 0.42f, LEAST = 0.1f, MOST = 0.85f;
    public static final double REACH = 16;
    private static final int SCENE = 44;

    private static final class Web {
        SparringNinja by;
        int met;
        int off;
        long spun = -1;
    }

    private static final Map<ServerPlayer, Web> WEBS = BodyMaps.weak();
    private static final Map<SparringNinja, Long> RESTS = BodyMaps.weak();

    private NeverThere() {}

    @SubscribeEvent
    public static void neverThereTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 5 != 2) {
            return;
        }
        Web web = WEBS.get(player);
        if (web != null && (!web.by.isAlive() || web.by.isRemoved() || web.by.getTarget() != player || web.by.distanceTo(player) > REACH * 2)) {
            WEBS.remove(player);
            web = null;
        }
        if (web == null) {
            if (player.tickCount - player.getLastHurtByMobTimestamp() > 200 && player.tickCount - player.getLastHurtMobTimestamp() > 200) {
                return; // nobody is fighting
            }
            long now = player.level().getGameTime();
            SparringNinja by = player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(REACH),
                    n -> n.getTarget() == player && EyeDuel.elite(n) && Sharingan.activeStage(n) >= 3 && RESTS.getOrDefault(n, 0L) <= now).stream().findFirst().orElse(null);
            if (by == null) {
                return;
            }
            web = new Web();
            web.by = by;
            WEBS.put(player, web);
        }
        boolean meets = web.by.hasLineOfSight(player) && GazePower.contact(web.by, player) == GazePower.Contact.MET;
        web.met = meets ? web.met + 5 : web.met;
        web.off = meets ? 0 : web.off + 5;
        if (web.off >= FADES || web.spun >= 0 && player.level().getGameTime() - web.spun > HOLDS) {
            WEBS.remove(player);
        } else if (web.spun < 0 && web.met >= SPINS) {
            if (player.getRandom().nextFloat() < chance(web.by, player)) {
                spin(web.by, player);
            } else {
                RESTS.put(web.by, player.level().getGameTime() + REST / 2);
                WEBS.remove(player);
            }
        }
    }

    /** How likely {@code by} is to take {@code player} in: their eyes and mind against yours. */
    public static float chance(SparringNinja by, ServerPlayer player) {
        if (SunsEye.clearSighted(player) || Byakugan.isActive(player)) {
            return 0f; // the chakra isn't where the body seems to be
        }
        float chance = Mth.clamp(CHANCE * GazePower.ratio(by, player), LEAST, MOST);
        return NightVisits.knows(player, NightVisits.Lesson.STILL_MIND) ? chance * 0.5f : chance;
    }

    /** It's spun: one feather falls. (public for tests) */
    public static void spin(SparringNinja by, ServerPlayer player) {
        Web web = new Web();
        web.by = by;
        web.spun = player.level().getGameTime();
        WEBS.put(player, web);
        Vec3 at = player.getEyePosition().add(player.getLookAngle().scale(2.2));
        NoirmNetwork.sendToPlayer(player, new EyeArtPackets.Crows(at.add(0, 2.4, 0), at.add(0, 7, 0), 2));
        player.playNotifySound(SoundEvents.PHANTOM_FLAP, SoundSource.HOSTILE, 0.35f, 1.5f);
    }

    public static boolean spun(ServerPlayer player) {
        Web web = WEBS.get(player);
        return web != null && web.spun >= 0;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void neverThere(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide() || !(event.getEntity() instanceof SparringNinja n) || !(event.getSource().getDirectEntity() instanceof ServerPlayer player)) {
            return;
        }
        Web web = WEBS.get(player);
        if (web == null || web.spun < 0 || web.by != n || GenjutsuMinds.inScene(n) || MindControl.isHeld(n)) {
            return;
        }
        event.setCanceled(true);
        WEBS.remove(player);
        RESTS.put(n, player.level().getGameTime() + REST);
        ServerLevel level = player.serverLevel();
        Vec3 from = n.position(), back = Vec3.directionFromRotation(0, player.getYRot()).scale(-2.3);
        Vec3 to = floor(level, player.position().add(back));
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(from) < 64 * 64) {
                NoirmNetwork.sendToPlayer(p, new EyeArtPackets.Crows(from.add(0, 1, 0), (to == null ? from.add(0, 9, 0) : to.add(0, 1, 0)), 28));
            }
        }
        if (to != null) {
            n.teleportTo(to.x, to.y, to.z);
            n.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
        }
        level.playSound(null, from.x, from.y, from.z, com.noirm.sound.NoirmSounds.GENJUTSU_CROWS.get(), SoundSource.HOSTILE, 1f, 1f);
        GenjutsuMinds.enterScene(n, player, Noirm.id("sharingan_crows"), SCENE, from);
        player.displayClientMessage(Component.translatable("message.noirm.never_there." + player.getRandom().nextInt(3), n.getDisplayName()).withStyle(ChatFormatting.DARK_RED), true);
    }

    private static Vec3 floor(ServerLevel level, Vec3 at) {
        for (int dy : new int[] {0, 1, -1}) {
            BlockPos p = BlockPos.containing(at).above(dy);
            if (level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP) && level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                    && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()) {
                return new Vec3(at.x, p.getY(), at.z);
            }
        }
        return null;
    }

    @SubscribeEvent
    public static void neverThereStopped(ServerStoppedEvent event) {
        WEBS.clear();
        RESTS.clear();
    }
}
