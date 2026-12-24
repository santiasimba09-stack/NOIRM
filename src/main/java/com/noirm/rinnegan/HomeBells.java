package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/** The warm bell at home: one for everybody who can call it, and it stays. Whoever of the crew sleeps near it wakes up whole. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class HomeBells {
    /** Ticks the second key is held before it is hung up, how far away, and how near one has to sleep. */
    static final int HANGS = 26;
    static final double REACH = 9, SLEEPS = 28;

    private HomeBells() {}

    /** Is there room for one at {@code at}? */
    static boolean room(ServerLevel level, Vec3 at) {
        BlockPos p = BlockPos.containing(at);
        return level.getBlockState(p.below()).blocksMotion() && !level.getBlockState(p).blocksMotion() && !level.getBlockState(p.above()).blocksMotion() && !level.getBlockState(p.above(2)).blocksMotion();
    }

    /** Hangs {@code player}'s bell up at {@code at}; the one they had is taken down. */
    static RinneBell hang(ServerPlayer player, Vec3 at) {
        ServerLevel level = player.serverLevel();
        RinneData rinne = Rinnegan.data(player);
        if (rinne == null || !room(level, at)) {
            Rinnegan.tell(player, "message.noirm.rinnegan.home_bell.room");
            return null;
        }
        for (ServerLevel any : level.getServer().getAllLevels()) {
            Entity old = rinne.homeBell() == null ? null : any.getEntity(rinne.homeBell());
            if (old != null) {
                old.discard();
            }
        }
        RinneBell bell = RinneBell.home(player, BlockPos.containing(at).getCenter().subtract(0, 0.5, 0), player.getYRot() + 180);
        rinne.setHomeBell(bell.getUUID());
        Rinnegan.tell(player, "message.noirm.rinnegan.home_bell");
        return bell;
    }

    /** Is {@code bell} still the one? (Its owner may have hung up another while this one's land was asleep.) */
    static boolean stillThe(RinneBell bell, ServerLevel level) {
        ServerPlayer owner = bell.caller() == null ? null : level.getServer().getPlayerList().getPlayer(bell.caller());
        RinneData rinne = owner == null ? null : Rinnegan.data(owner);
        return rinne == null || bell.getUUID().equals(rinne.homeBell());
    }

    @SubscribeEvent
    public static void wokeByTheBell(PlayerWakeUpEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.updateLevel()) { // (the night went by; nobody just got up again)
            woke(player);
        }
    }

    /** {@code player} slept through the night: near their bell, or a friend's, they and their crew are whole. */
    public static boolean woke(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        List<RinneBell> bells = level.getEntitiesOfClass(RinneBell.class, player.getBoundingBox().inflate(SLEEPS), b -> b.isHome() && b.caller() != null);
        for (RinneBell bell : bells) {
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(bell.caller());
            if (!bell.caller().equals(player.getUUID()) && (owner == null || !Kin.with(owner, player))) {
                continue;
            }
            bell.ring(level);
            for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, bell.getBoundingBox().inflate(SLEEPS), e -> e.isAlive() && Kin.with(player, e))) {
                RinneBell.whole(level, body);
            }
            Rinnegan.tell(player, "message.noirm.rinnegan.home_bell.woke");
            return true;
        }
        return false;
    }
}
