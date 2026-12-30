package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.bounty.BingoBook;
import com.noirm.bounty.BingoEntry;
import com.noirm.entity.SparringNinja;
import com.noirm.gametest.TestWorld;
import com.noirm.living.history.NamedUchiha;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What people say about you (docs/WAVE_RINNEGAN_2.md, answers 74 and 75). A story grows on the road: one hole becomes three. Those who pray to you tell you
 * what they have heard, and that is always true. And in some street two children have a stick each, and one of them is you.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneGossip {
    /** Ticks between two stories you overhear; how near you must be; how far off the children play. */
    private static final int REST = 2600;
    private static final double HEARD = 13;
    private static final int ANSWERS = 6;
    private static final Map<UUID, Long> NEXT = new HashMap<>();

    private RinneGossip() {}

    // ---------------------------------------------------------------- what is true

    /** Where somebody else with these eyes is said to be. */
    static Component whereabouts(ServerPlayer player) {
        for (BingoEntry page : BingoBook.get(player.server).entries()) {
            if (page.active() && (RinneLegends.ROLE.equals(page.role) || NamedUchiha.ROLE.equals(page.role) && "madara".equals(page.roleData))) {
                return Component.translatable("village.noirm.where.known", page.name(), page.area.getX(), page.area.getZ(), com.noirm.master.MasterRoaming.compass(player.blockPosition(), page.area));
            }
        }
        return Component.translatable("village.noirm.where.nobody");
    }

    /** How many days until {@code one} (0: today). */
    private static long days(ServerPlayer player, RinneFate.Coming one) {
        return Math.max(0, one.at / RinneFate.DAY - RinneFate.sun(player.server) / RinneFate.DAY);
    }

    /** Who comes next, and when. */
    static Component next(ServerPlayer player, String key) {
        RinneFate.Coming one = RinneFate.of(player.server).next(player.getUUID(), null);
        if (one == null) {
            return Component.translatable(key + ".nobody");
        }
        long days = days(player, one);
        return Component.translatable(key + "." + one.who.key(), days == 0 ? Component.translatable("time.noirm.today") : days == 1 ? Component.translatable("time.noirm.tomorrow") : Component.translatable("time.noirm.days", days));
    }

    /** What becomes of the last hole {@code player} left. */
    static Component ground(ServerPlayer player, String key) {
        RinneScars.Scar scar = RinneScars.of(player.server).last(player.getUUID());
        if (scar == null) {
            return Component.translatable(key + ".none");
        }
        long days = player.server.overworld().getDayTime() / 24000L + 1 - scar.day;
        int to = days < RinneScars.TENTS ? RinneScars.TENTS : days < RinneScars.HOUSES ? RinneScars.HOUSES : RinneScars.GREEN_FULL;
        return Component.translatable(key + (to == RinneScars.TENTS ? ".tents" : to == RinneScars.HOUSES ? ".houses" : ".green"), scar.named(), Math.max(1, to - days));
    }

    /** One thing somebody who prays to {@code player} has heard. */
    static Component rumour(ServerPlayer player) {
        List<Component> all = new ArrayList<>();
        if (RinneFate.of(player.server).next(player.getUUID(), null) != null) {
            all.add(next(player, "village.noirm.rumour"));
        }
        RinneReckoning.Debt debt = RinneReckoning.of(player.server).hunted(player.getUUID());
        if (debt != null) {
            all.add(Component.translatable("village.noirm.rumour.paid", debt.place(), Math.min(8, 2 + debt.squads)));
        }
        if (BingoBook.get(player.server).entries().stream().anyMatch(p -> p.active() && (RinneLegends.ROLE.equals(p.role) || "madara".equals(p.roleData)))) {
            all.add(whereabouts(player));
        }
        if (RinneScars.of(player.server).last(player.getUUID()) != null) {
            all.add(ground(player, "village.noirm.rumour.ground"));
        }
        return all.isEmpty() ? Component.translatable("village.noirm.rumour.quiet." + player.getRandom().nextInt(3)) : all.get(player.getRandom().nextInt(all.size()));
    }

    // ---------------------------------------------------------------- what isn't, quite

    /** One story about {@code player}, bigger than it was. Null: there is nothing to tell. */
    static Component tale(ServerPlayer player) {
        RinneData rinne = Rinnegan.data(player);
        if (rinne == null) {
            return null;
        }
        List<Component> all = new ArrayList<>();
        Component who = Component.literal(com.noirm.creator.NinjaNames.of(player));
        int wide = rinne.deed(RinneDeed.WIDEST);
        if (rinne.deed(RinneDeed.CRATERS) > 0) {
            all.add(Component.translatable("village.noirm.tale.holes", who, rinne.deed(RinneDeed.CRATERS) * 3));
        }
        if (wide > 40) {
            all.add(Component.translatable("village.noirm.tale.wide", who, Math.round(wide * 3 / 100f) * 100));
        }
        if (rinne.deed(RinneDeed.VILLAGES) > 0) {
            all.add(Component.translatable("village.noirm.tale.village", who));
        }
        if (rinne.deed(RinneDeed.WOKEN) > 0) {
            all.add(Component.translatable("village.noirm.tale.woken", who, rinne.deed(RinneDeed.WOKEN) * 10));
        }
        if (rinne.deed(RinneDeed.MOONS) + rinne.deed(RinneDeed.STARS) > 0) {
            all.add(Component.translatable("village.noirm.tale.sky", who));
        }
        if (rinne.deed(RinneDeed.EATEN) > 4) {
            all.add(Component.translatable("village.noirm.tale.eats", who));
        }
        if (rinne.deed(RinneDeed.EYES) > 0) {
            all.add(Component.translatable("village.noirm.tale.eyes", who, rinne.deed(RinneDeed.EYES) + 6));
        }
        if (all.isEmpty() && rinne.has()) {
            all.add(Component.translatable("village.noirm.tale.eye_only", who));
        }
        return all.isEmpty() ? null : all.get(player.getRandom().nextInt(all.size()));
    }

    @SubscribeEvent
    public static void talesTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 20 != 17 || player.level().dimension() != Level.OVERWORLD || player.isSpectator()
                || TestWorld.isTestServer(player.server)) {
            return;
        }
        RinneCompany.watch(player);
        long now = player.level().getGameTime();
        if (Rinnegan.isOpen(player) || now < NEXT.computeIfAbsent(player.getUUID(), id -> now + 500) || !player.serverLevel().isDay()) {
            return;
        }
        VillageAwe.Village village = VillageAwe.at(player.serverLevel(), player.blockPosition());
        if (village == null) {
            return;
        }
        RinneData rinne = Rinnegan.data(player);
        long day = Rinnegan.day(player.level());
        if (rinne != null && rinne.note("Played") != (int) day && player.getRandom().nextInt(3) == 0 && tale(player) != null && play(player, village)) {
            rinne.note("Played", (int) day);
            NEXT.put(player.getUUID(), now + REST);
        } else if (overhears(player)) {
            NEXT.put(player.getUUID(), now + REST + player.getRandom().nextInt(REST));
        } else {
            NEXT.put(player.getUUID(), now + 100);
        }
    }

    /** Two people near you are talking, and it is about you. */
    static boolean overhears(ServerPlayer player) {
        Component tale = tale(player);
        List<SparringNinja> near = player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(HEARD, 5, HEARD), n -> n.isResident() && n.isAlive() && !n.isBaby() && !n.isNoAi()
                && n.getTarget() == null && !n.isYielded());
        if (tale == null || near.size() < 2) {
            return false;
        }
        SparringNinja one = near.get(player.getRandom().nextInt(near.size()));
        SparringNinja two = near.stream().filter(n -> n != one).min(java.util.Comparator.comparingDouble(n -> n.distanceToSqr(one))).orElse(null);
        if (two == null || two.distanceTo(one) > 10) {
            return false;
        }
        one.getNavigation().stop();
        two.getNavigation().stop();
        one.getLookControl().setLookAt(two, 40, 40);
        two.getLookControl().setLookAt(one, 40, 40);
        Voices.say(one, tale, 80);
        RinneClock.later(player.serverLevel(), 70, () -> {
            two.getLookControl().setLookAt(one, 40, 40);
            Voices.say(two, "village.noirm.tale.answer", ANSWERS, 60);
        });
        return true;
    }

    // ---------------------------------------------------------------- the children

    private static SparringNinja child(ServerLevel level, BlockPos at, VillageAwe.Village village) {
        SparringNinja kid = RinneFate.somebody(level, at, 4, null, null, null);
        if (kid != null) {
            kid.setChild(true);
            kid.setGearRolled(true);
            kid.makeResident(at, 24);
            for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
                kid.setItemSlot(slot, net.minecraft.world.item.ItemStack.EMPTY);
            }
            kid.setCustomNameVisible(false);
            level.addFreshEntity(kid);
        }
        return kid;
    }

    /** One is you, the other is the village. */
    static boolean play(ServerPlayer player, VillageAwe.Village village) {
        ServerLevel level = player.serverLevel();
        BlockPos at = RinneFate.before(player, 9, 0);
        if (at == null || !level.canSeeSky(at)) {
            return false;
        }
        Vec3 way = Vec3.atCenterOf(at).subtract(player.position()).multiply(1, 0, 1).normalize(), side = new Vec3(-way.z, 0, way.x);
        BlockPos there = ground(level, Vec3.atBottomCenterOf(at).add(side.scale(3.4)));
        if (there == null) {
            return false;
        }
        SparringNinja you = child(level, at, village), us = child(level, there, village);
        if (you == null || us == null) {
            if (you != null) {
                you.discard();
            }
            return false;
        }
        Component name = Component.literal(com.noirm.creator.NinjaNames.of(player));
        for (SparringNinja kid : new SparringNinja[] {you, us}) {
            kid.setNoAi(true);
        }
        face(you, us);
        face(us, you);
        Voices.say(you, Component.translatable("village.noirm.play.0", name), 60);
        RinneClock.later(level, 55, () -> {
            if (you.isAlive() && us.isAlive()) {
                RinneArts.pose(you, "push", 26);
                Voices.say(you, Component.translatable("village.noirm.play.1"), 40);
                Rinnegan.ripple(level, you.position().add(0, 0.6, 0), 0.2f, 2.4f, 12, 0.5f, 0.25f, 0xB9A4FF, RinnePackets.Ripple.FLAT);
            }
        });
        RinneClock.later(level, 66, () -> {
            if (us.isAlive()) {
                us.setNoAi(false);
                us.setDeltaMovement(side.scale(0.55).add(0, 0.34, 0));
                us.hasImpulse = true;
                RinneArts.pose(us, "fall", 60);
                Voices.say(us, Component.translatable("village.noirm.play.2"), 50);
            }
        });
        RinneClock.later(level, 140, () -> Voices.say(us, Component.translatable("village.noirm.play.3", name), 60));
        RinneClock.later(level, 205, () -> {
            face(you, us);
            RinneArts.pose(you, "bring", 40);
            Voices.say(you, Component.translatable("village.noirm.play.4"), 60);
        });
        RinneClock.later(level, 275, () -> {
            boolean near = player.isAlive() && player.level() == level && player.distanceTo(you) < 16;
            for (SparringNinja kid : new SparringNinja[] {you, us}) {
                if (kid.isAlive() && near) {
                    RinneTeachers.look(kid, player);
                }
            }
            if (near) {
                Voices.say(us, Component.translatable("village.noirm.play.5"), 50);
                RinneClock.later(level, 32, () -> Voices.say(you, "village.noirm.play.seen", 3, 60));
            }
        });
        RinneClock.later(level, 345, () -> {
            Vec3 home = Vec3.atBottomCenterOf(village.centre());
            for (SparringNinja kid : new SparringNinja[] {you, us}) {
                if (kid.isAlive()) {
                    kid.setNoAi(false);
                    BlockPos to = ground(level, kid.position().add(home.subtract(kid.position()).multiply(1, 0, 1).normalize().scale(22)));
                    if (to != null) {
                        kid.getNavigation().moveTo(to.getX(), to.getY(), to.getZ(), 1.35);
                    }
                }
            }
        });
        RinneClock.later(level, 520, () -> {
            you.discard();
            us.discard();
        });
        return true;
    }

    private static void face(SparringNinja one, SparringNinja other) {
        RinneSix.face(one, other);
    }

    private static BlockPos ground(ServerLevel level, Vec3 at) {
        BlockPos p = BlockPos.containing(at);
        for (int dy = 2; dy >= -2; dy--) {
            if (com.noirm.world.wild.WildSpawner.standable(level, p.above(dy))) {
                return p.above(dy);
            }
        }
        return null;
    }

    @SubscribeEvent
    public static void talesStopped(ServerStoppedEvent event) {
        NEXT.clear();
    }
}
