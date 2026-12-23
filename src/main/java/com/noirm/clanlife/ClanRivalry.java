package com.noirm.clanlife;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.living.Lineage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Two clans, two pairs of eyes, one village. The Uchiha say theirs came from nowhere, the Hyūga say everyone knows from
 * where. When two of them meet in the street there are words, and now and then a short friendly fight in front of everybody;
 * a player of either clan hears about it too.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class ClanRivalry {
    public static final int EXCHANGES = 7, REMARKS = 6;
    /** Chance every ten seconds that two of them near a player speak, that it becomes a fight, and ticks of peace after it. */
    static final float SPEAKS = 0.2f, FIGHTS = 0.4f;
    static final int PEACE = 3600;

    private static final Map<UUID, Long> QUIET = new HashMap<>(), REMARKED = new HashMap<>();

    private ClanRivalry() {}

    private static String other(String clan) {
        return clan.equals(ClanGrounds.UCHIHA) ? ClanGrounds.HYUGA : ClanGrounds.UCHIHA;
    }

    private static boolean idle(SparringNinja n) {
        return n.isAlive() && n.isResident() && !n.isBaby() && !n.isYielded() && n.getTarget() == null && !Spar.sparring(n) && ClanPeople.partOf(n) == null;
    }

    @SubscribeEvent
    public static void rivalryTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 200 != 131 || player.isSpectator()) {
            return;
        }
        long now = player.level().getGameTime();
        List<SparringNinja> near = player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(20, 8, 20),
                n -> (n.clanId().equals(ClanGrounds.UCHIHA) || n.clanId().equals(ClanGrounds.HYUGA)) && idle(n));
        if (near.isEmpty()) {
            return;
        }
        if (now > QUIET.getOrDefault(player.getUUID(), 0L) && player.getRandom().nextFloat() < SPEAKS) {
            for (SparringNinja a : near) {
                SparringNinja b = near.stream().filter(o -> o.clanId().equals(other(a.clanId())) && o.distanceTo(a) < 14).findFirst().orElse(null);
                if (b != null) {
                    QUIET.put(player.getUUID(), now + PEACE);
                    meet(player, a.clanId().equals(ClanGrounds.UCHIHA) ? a : b, a.clanId().equals(ClanGrounds.UCHIHA) ? b : a, player.getRandom().nextFloat() < FIGHTS);
                    return;
                }
            }
        }
        Set<String> mine = Set.copyOf(Lineage.clans(player));
        for (String clan : new String[] {ClanGrounds.UCHIHA, ClanGrounds.HYUGA}) {
            if (mine.contains(clan) && !mine.contains(other(clan)) && now > REMARKED.getOrDefault(player.getUUID(), 0L)) {
                near.stream().filter(n -> n.clanId().equals(other(clan)) && n.distanceTo(player) < 7 && n.hasLineOfSight(player)).findFirst().ifPresent(n -> {
                    REMARKED.put(player.getUUID(), now + PEACE * 2L);
                    n.getLookControl().setLookAt(player);
                    ClanPeople.say(player, n, "clan.noirm.rival.to_" + clan + "." + player.getRandom().nextInt(REMARKS));
                });
            }
        }
    }

    /** For the command: the nearest two of them, at once, with a fight. */
    public static boolean now(ServerPlayer player) {
        List<SparringNinja> near = player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(32), n -> n.isAlive() && !Spar.sparring(n));
        SparringNinja u = near.stream().filter(n -> n.clanId().equals(ClanGrounds.UCHIHA)).findFirst().orElse(null), h = near.stream().filter(n -> n.clanId().equals(ClanGrounds.HYUGA)).findFirst().orElse(null);
        if (u == null || h == null) {
            return false;
        }
        meet(player, u, h, true);
        return true;
    }

    /** Words, and perhaps more than words, in front of {@code player}. */
    public static void meet(ServerPlayer player, SparringNinja uchiha, SparringNinja hyuga, boolean fight) {
        int which = player.getRandom().nextInt(EXCHANGES);
        uchiha.getLookControl().setLookAt(hyuga);
        hyuga.getLookControl().setLookAt(uchiha);
        ClanPeople.say(player, uchiha, "clan.noirm.rival.uchiha." + which);
        ClanPeople.say(player, hyuga, "clan.noirm.rival.hyuga." + which);
        if (fight) {
            Spar.bout(uchiha, hyuga, winner -> {
                if (player.isAlive() && winner != null && player.distanceTo(winner) < 48) {
                    ClanPeople.say(player, winner, "clan.noirm.rival.won." + winner.clanId() + "." + player.getRandom().nextInt(2));
                }
            });
        }
    }

    @SubscribeEvent
    public static void rivalryStopped(ServerStoppedEvent event) {
        QUIET.clear();
        REMARKED.clear();
    }
}
