package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.UUID;

/**
 * Soul lamps: whoever was drawn out of their body on the path of People doesn't have to be gone. The soul burns on beside you, up to
 * three of them, and mends you while it does. Let go of, it is somebody again: weak, standing before you, and they know who held them.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneSouls {
    public static final int MOST = 3;
    /** What one lamp gives every second: life, and a share of all your chakra. */
    private static final float MENDS = 0.5f, FEEDS = 0.006f;

    private RinneSouls() {}

    /** The soul of whoever just fell at {@code at} stays with {@code player}. False: they were nobody. */
    static boolean keep(ServerPlayer player, ShinobiData data, Vec3 at) {
        ServerLevel level = player.serverLevel();
        WheelDead.Dead soul = WheelDead.of(level.getServer()).near(level, at, 2.5).stream().filter(d -> level.getGameTime() - d.when() < 5).findFirst().orElse(null);
        if (soul == null) {
            return false;
        }
        List<UUID> lamps = data.eyes().rinne().lamps();
        lamps.add(soul.id());
        if (lamps.size() > MOST) {
            lamps.remove(0); // the oldest burns down
        }
        RinneArts.sound(level, player.position(), NoirmSounds.RINNE_BOWL.get(), 1f, 1.5f + 0.1f * lamps.size());
        Rinnegan.tell(player, "message.noirm.rinnegan.lamp", soul.name(), lamps.size(), MOST);
        tell(player);
        return true;
    }

    /** The last one is let go, and stands where {@code player} looks. False: there is none. */
    static boolean wake(ServerPlayer player, ShinobiData data) {
        prune(player, data);
        List<UUID> lamps = data.eyes().rinne().lamps();
        if (lamps.isEmpty()) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        WheelDead.Dead one = WheelDead.of(level.getServer()).find(lamps.remove(lamps.size() - 1));
        Vec3 at = RinneBells.floor(level, player.position().add(player.getLookAngle().multiply(1, 0, 1).normalize().scale(3)).add(0, 1, 0));
        RinneArts.pose(player, "give", 26);
        RinneReturn.bring(player, new WheelDead.Dead(one.id(), one.type(), one.name(), level.dimension().location(), at, one.when(), one.by(), one.worth(), one.body()), 6, true);
        tell(player);
        return true;
    }

    /** Whoever was woken some other way has no lamp any more. */
    private static boolean prune(ServerPlayer player, ShinobiData data) {
        WheelDead dead = WheelDead.of(player.server);
        return data.eyes().rinne().lamps().removeIf(id -> dead.find(id) == null);
    }

    static int count(ServerPlayer player) {
        RinneData rinne = Rinnegan.data(player);
        return rinne == null ? 0 : rinne.lamps().size();
    }

    static void tell(ServerPlayer player) {
        NoirmNetwork.sendToTrackingAndSelf(player, new RinnePackets.Lamps(player.getId(), count(player)));
    }

    @SubscribeEvent
    public static void lampsTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.tickCount % 20 != 7 || !(event.player instanceof ServerPlayer player) || !player.isAlive()) {
            return;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || data.eyes().rinne().lamps().isEmpty()) {
            return;
        }
        if (prune(player, data)) {
            tell(player);
        }
        int lamps = count(player);
        player.heal(MENDS * lamps);
        data.setChakra(Math.max(data.getChakra(), Math.min(data.getMaxChakra(), data.getChakra() + data.getMaxChakra() * FEEDS * lamps)));
    }

    @SubscribeEvent
    public static void lampsSeen(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer owner && event.getEntity() instanceof ServerPlayer player && count(owner) > 0) {
            NoirmNetwork.sendToPlayer(player, new RinnePackets.Lamps(owner.getId(), count(owner)));
        }
    }

    @SubscribeEvent
    public static void lampsJoin(PlayerEvent.PlayerLoggedInEvent event) {
        after(event.getEntity());
    }

    @SubscribeEvent
    public static void lampsAgain(PlayerEvent.PlayerRespawnEvent event) {
        after(event.getEntity());
    }

    @SubscribeEvent
    public static void lampsElsewhere(PlayerEvent.PlayerChangedDimensionEvent event) {
        after(event.getEntity());
    }

    private static void after(LivingEntity body) {
        if (body instanceof ServerPlayer player && count(player) > 0) {
            RinneClock.later(player.serverLevel(), 10, () -> tell(player));
        }
    }
}
