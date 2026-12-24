package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.economy.Ryo;
import com.noirm.entity.SparringNinja;
import com.noirm.gear.ClanOutfits;
import com.noirm.heart.Asks;
import com.noirm.heart.Standing;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.mission.CareerData;
import com.noirm.mission.MissionTemplate;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.world.village.BuiltVillages;
import com.noirm.world.village.VillagePalette;
import com.noirm.world.village.VillageResidents;
import com.noirm.world.wild.WildSpawner;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What a village does with somebody who has done it wrong, or who simply walks in with such eyes (docs/WAVE_RINNEGAN_2.md, answers 70 to 73 and 76). A broken
 * village pays for hunters, more of them each time, and every one who got away has told the next what you do. Its leader comes down in person and asks: fight,
 * talk, or leave. It can end in peace (wake those who fell, or do three things nobody else comes back from) or in fear, which is quieter.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneReckoning extends SavedData {
    private static final String NAME = "noirm_rinne_reckoning";

    public enum State {
        /** Nothing has happened; they are after you; they wait to see whether you keep your word; it is settled; they pay; nobody takes the money any more. */
        NONE, HUNTED, TRUCE, PEACE, FEAR, QUIET
    }

    public static final class Debt {
        public final UUID who;
        final long village;
        public State state = State.NONE;
        String place = "", title = "", terms = "";
        VillagePalette palette = VillagePalette.LEAF;
        int wall, from;
        public int fallen, woken, squads;
        /** Days: the last time their leader stood in front of you, and until when they wait. */
        long met = -100, until;
        boolean fight;

        Debt(UUID who, long village) {
            this.who = who;
            this.village = village;
        }

        BlockPos centre() {
            return BlockPos.of(village);
        }

        Component place() {
            return Component.translatable(place);
        }
    }

    /** The leader and their guard, standing in your way. */
    private static final class Meeting {
        final Debt debt;
        final SparringNinja leader;
        /** Where each of them came from. */
        final Map<SparringNinja, BlockPos> home = new LinkedHashMap<>();
        /** They have asked you to go: until then (0: they are still talking). */
        long leaves;

        Meeting(Debt debt, SparringNinja leader) {
            this.debt = debt;
            this.leader = leader;
        }
    }

    /** In somebody's own data: they stand there for a talk; which path a hunter is ready for. */
    private static final String STANDS = "noirm_stands", READY = "noirm_ready";
    /** So many of its people, and it is a wrong; so many squads, and nobody takes the money. */
    static final int WRONG = 4, DARES = 6, MISSIONS = 3;
    private static final int MEETS_AGAIN = 3, WAITS = 14, WEEK = 7, GUARDS = 4, WALKS = 900;
    /** What is left of a blow from the path they are ready for. */
    private static final float PREPARED = 0.55f;
    private static final Map<UUID, Meeting> MEETINGS = new HashMap<>();

    private final Map<Long, Map<UUID, Debt>> debts = new HashMap<>();

    public static RinneReckoning of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RinneReckoning::load, RinneReckoning::new, NAME);
    }

    /** What stands between {@code who} and that village (null: nothing yet). */
    public Debt debt(UUID who, BlockPos centre) {
        return debts.getOrDefault(centre.asLong(), Map.of()).get(who);
    }

    private Debt open(UUID who, VillageAwe.Village village) {
        Debt debt = debts.computeIfAbsent(village.centre().asLong(), v -> new HashMap<>()).computeIfAbsent(who, id -> new Debt(id, village.centre().asLong()));
        debt.place = RinneScars.name(village);
        debt.title = village.palette().kageTitle;
        debt.palette = village.palette();
        debt.wall = village.wall();
        setDirty();
        return debt;
    }

    List<Debt> of(UUID who) {
        return debts.values().stream().map(m -> m.get(who)).filter(java.util.Objects::nonNull).toList();
    }

    /** Is somebody after {@code who} right now? (the stranger, and those who pray, know) */
    Debt hunted(UUID who) {
        return of(who).stream().filter(d -> d.state == State.HUNTED).findFirst().orElse(null);
    }

    // ---------------------------------------------------------------- the wrong

    /** {@code built} blocks of its houses are gone; {@code broke}: nobody will live there any more. */
    static void broken(ServerLevel level, ServerPlayer player, VillageAwe.Village village, int built, boolean broke) {
        if (player.getAbilities().instabuild && !player.getTags().contains("noirm_reckoned") || built < 60 && !broke) {
            return;
        }
        RinneReckoning all = of(level.getServer());
        all.wronged(player, all.open(player.getUUID(), village));
    }

    void wronged(ServerPlayer player, Debt debt) {
        if (debt.state == State.HUNTED || debt.state == State.FEAR || debt.state == State.QUIET) {
            return; // it can't get worse; those who pay have nothing left to say
        }
        debt.state = State.HUNTED;
        debt.terms = "";
        setDirty();
        RinneFate fate = RinneFate.of(player.server);
        long sun = RinneFate.sun(player.server);
        fate.add(player.getUUID(), RinneFate.Guest.HUNTERS, sun + RinneFate.DAY + player.getRandom().nextInt(RinneFate.DAY), key(debt));
        fate.add(player.getUUID(), RinneFate.Guest.NEWS, sun + 3L * RinneFate.DAY, key(debt));
        RinneClock.later(player.serverLevel(), 160, () -> player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.wronged", debt.place()).withStyle(ChatFormatting.GRAY)));
    }

    private static CompoundTag key(Debt debt) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("Village", debt.village);
        return tag;
    }

    private Debt read(ServerPlayer player, CompoundTag with) {
        return debts.getOrDefault(with.getLong("Village"), Map.of()).get(player.getUUID());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void villagerFell(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity().level() instanceof ServerLevel level) || event.getSource().getEntity() == null) {
            return;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(Kin.head(event.getSource().getEntity()));
        if (player == null) {
            return;
        }
        if (event.getEntity() instanceof SparringNinja ninja) {
            down(player, ninja);
        }
        if (player.getAbilities().instabuild || !VillageResidents.isResident(event.getEntity()) && !(event.getEntity() instanceof net.minecraft.world.entity.npc.AbstractVillager)
                || !ShinobiCapability.get(player).map(d -> d.eyes().rinne().has()).orElse(false)) {
            return;
        }
        VillageAwe.Village village = VillageAwe.at(level, event.getEntity().blockPosition());
        if (village != null) {
            RinneReckoning all = of(level.getServer());
            Debt debt = all.open(player.getUUID(), village);
            debt.fallen++;
            if (debt.fallen - debt.woken >= WRONG && !debt.fight) {
                all.wronged(player, debt);
            }
        }
    }

    /** Somebody of a village stands again, and {@code by} did it. */
    static void woke(ServerLevel level, LivingEntity body, LivingEntity by) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(Kin.head(by));
        if (player == null) {
            return;
        }
        VillageAwe.Village village = VillageAwe.at(level, body.blockPosition());
        RinneReckoning all = of(level.getServer());
        Debt debt = village == null ? null : all.debt(player.getUUID(), village.centre());
        if (debt == null || debt.fallen == 0) {
            return;
        }
        debt.woken = Math.min(debt.fallen, debt.woken + 1);
        all.setDirty();
        if ((debt.state == State.HUNTED || debt.state == State.TRUCE || debt.state == State.QUIET) && debt.woken >= Math.ceil(debt.fallen * 0.8)) {
            RinneClock.later(level, 260, () -> all.peace(player, debt, "message.noirm.rinnegan.peace.woken"));
        }
    }

    /** Everybody {@code player} owes for is given back at once (Nagato). The name of one such place, or null. */
    static Component raised(ServerPlayer player) {
        RinneReckoning all = of(player.server);
        Component where = null;
        for (Debt debt : all.of(player.getUUID())) {
            if (debt.fallen > debt.woken || debt.state == State.HUNTED || debt.state == State.TRUCE || debt.state == State.QUIET) {
                debt.woken = debt.fallen;
                where = debt.place();
                RinneFate.of(player.server).drop(player.getUUID(), RinneFate.Guest.HUNTERS);
                all.peace(player, debt, "message.noirm.rinnegan.peace.woken");
            }
        }
        return where;
    }

    void peace(ServerPlayer player, Debt debt, String why) {
        if (debt.state == State.PEACE) {
            return;
        }
        debt.state = State.PEACE;
        debt.fallen = debt.woken = debt.squads = 0;
        debt.terms = "";
        debt.fight = false;
        setDirty();
        standing(player, debt, 12);
        player.sendSystemMessage(Component.translatable(why, debt.place()).withStyle(ChatFormatting.GREEN));
        WorldNews.post(player.server, NewsTier.REGIONAL, "news.noirm.rinnegan.peace", player.getDisplayName(), debt.place());
        com.noirm.heart.Heart.spared(player);
    }

    private void fear(ServerPlayer player, Debt debt) {
        debt.state = State.FEAR;
        debt.fight = false;
        debt.terms = "";
        setDirty();
        standing(player, debt, Standing.SHUT + 5);
        calm(player.serverLevel(), player, debt);
        RinneFate.of(player.server).drop(player.getUUID(), RinneFate.Guest.HUNTERS);
        RinneFate.of(player.server).add(player.getUUID(), RinneFate.Guest.TRIBUTE, RinneFate.sun(player.server) + (long) WEEK * RinneFate.DAY, key(debt));
        RinneCompany.sees(player, "fear");
        player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.fear", debt.place()).withStyle(ChatFormatting.GRAY));
        WorldNews.post(player.server, NewsTier.WORLD, "news.noirm.rinnegan.fear", debt.place(), player.getDisplayName());
    }

    /** What the village thinks of them from now on, if it is one that keeps count. */
    private static void standing(ServerPlayer player, Debt debt, int least) {
        ServerLevel level = player.serverLevel();
        BuiltVillages.Entry built = BuiltVillages.of(level).at(debt.centre());
        if (built != null) {
            Standing all = Standing.of(level);
            all.set(player.getUUID(), built, Math.max(least, all.get(player.getUUID(), built)));
            all.setCrimes(player.getUUID(), built, 0);
        }
    }

    private static void calm(ServerLevel level, ServerPlayer player, Debt debt) {
        for (SparringNinja one : level.getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(80), n -> n.isResident() && n.getTarget() == player)) {
            one.setTarget(null);
            one.setLastHurtByMob(null);
        }
    }

    // ---------------------------------------------------------------- those they have paid

    /** Which path they have heard most about lately. */
    static RinnePath shown(ServerPlayer player) {
        RinneData rinne = Rinnegan.data(player);
        RinnePath best = null;
        int most = 2;
        for (RinnePath path : RinnePath.values()) {
            int much = rinne == null ? 0 : rinne.note("Shown." + path.key());
            if (much > most) {
                best = path;
                most = much;
            }
        }
        if (rinne != null) {
            for (RinnePath path : RinnePath.values()) {
                rinne.note("Shown." + path.key(), rinne.note("Shown." + path.key()) / 3);
            }
        }
        return best;
    }

    static boolean hunters(ServerPlayer player, CompoundTag with) {
        RinneReckoning all = of(player.server);
        Debt debt = all.read(player, with);
        if (debt == null || debt.state != State.HUNTED) {
            return true; // called off
        }
        ServerLevel level = player.serverLevel();
        if (debt.squads >= DARES) {
            debt.state = State.QUIET;
            all.setDirty();
            WorldNews.post(player.server, NewsTier.WORLD, "news.noirm.rinnegan.nobody_dares", player.getDisplayName());
            return true;
        }
        BlockPos spot = RinneFate.spot(level, player.blockPosition(), level.random, 22, 34);
        if (spot == null) {
            return false;
        }
        int many = Math.min(8, 2 + debt.squads);
        float strength = 38 + 13 * debt.squads;
        RinnePath ready = shown(player);
        SparringNinja first = null;
        for (int i = 0; i < many; i++) {
            BlockPos at = RinneFate.ground(level, spot.offset(level.random.nextInt(9) - 4, 0, level.random.nextInt(9) - 4));
            SparringNinja one = RinneFate.somebody(level, at == null ? spot : at, strength * (i == 0 ? 1.25f : 0.85f + level.random.nextFloat() * 0.25f), null, i == 0 ? com.noirm.bounty.BingoBook.name(level.random) : null, player);
            if (one == null) {
                continue;
            }
            ClanOutfits.dressResident(one, i % 3 == 1 ? "PATROL" : "GUARD", debt.palette, level.random);
            if (ready != null) {
                one.getPersistentData().putInt(READY, ready.ordinal());
                if (ready == RinnePath.DEVA && one.getAttribute(Attributes.KNOCKBACK_RESISTANCE) != null) { // ropes and iron nails
                    one.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.75);
                }
            }
            level.addFreshEntity(one);
            RinneFate.flicker(level, one);
            RinneFate.after(one, player);
            first = first == null ? one : first;
        }
        if (first != null) {
            SparringNinja leader = first;
            player.sendSystemMessage(Component.translatable("villager.noirm.says", leader.getDisplayName(), Component.translatable("npc.noirm.rings.hunters." + level.random.nextInt(4), debt.place())).withStyle(ChatFormatting.RED));
            if (ready != null) {
                RinneClock.later(level, 50, () -> Voices.say(leader, Component.translatable("npc.noirm.rings.ready." + ready.key()), 80));
            }
        }
        debt.squads++;
        all.setDirty();
        RinneFate.of(player.server).add(player.getUUID(), RinneFate.Guest.HUNTERS, RinneFate.sun(player.server) + (long) (1.5f * RinneFate.DAY) + level.random.nextInt(RinneFate.DAY), key(debt));
        return true;
    }

    /** They knew what was coming. */
    @SubscribeEvent
    public static void readyFor(LivingHurtEvent event) {
        if (event.getSource().getEntity() == null || !event.getEntity().getPersistentData().contains(READY) || !(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(Kin.head(event.getSource().getEntity()));
        if (player != null && RinneMastery.lately(player, RinnePath.byId(event.getEntity().getPersistentData().getInt(READY)), 30)) {
            event.setAmount(event.getAmount() * PREPARED);
        }
    }

    /** Three days later there is nobody who hasn't heard of it. */
    static boolean heard(ServerPlayer player, CompoundTag with) {
        RinneReckoning all = of(player.server);
        Debt debt = all.read(player, with);
        if (debt == null || debt.state == State.PEACE) {
            return true;
        }
        Standing standing = Standing.of(player.serverLevel());
        for (BuiltVillages.Entry other : BuiltVillages.of(player.serverLevel()).all()) {
            if (other.centre().asLong() != debt.village) {
                standing.set(player.getUUID(), other, Math.max(Standing.HOSTILE + 5, standing.get(player.getUUID(), other) - 20));
            }
        }
        WorldNews.post(player.server, NewsTier.WORLD, "news.noirm.rinnegan.heard", debt.place(), player.getDisplayName());
        return true;
    }

    // ---------------------------------------------------------------- the leader comes down

    /** {@code player} is inside {@code village} with open rings. True: somebody stands in front of them. */
    static boolean seen(ServerLevel level, ServerPlayer player, VillageAwe.Village village, double off) {
        if (MEETINGS.containsKey(player.getUUID())) {
            return true;
        }
        if (village.wall() <= 30 || off > village.wall() - 5 || player.getAbilities().instabuild && !player.getTags().contains("noirm_reckoned") || !player.onGround() || RinneArts.gathering(player)) {
            return false;
        }
        RinneReckoning all = of(level.getServer());
        Debt debt = all.open(player.getUUID(), village);
        long day = Rinnegan.day(level);
        if (debt.state == State.FEAR || debt.state == State.PEACE || debt.fight || day - debt.met < MEETS_AGAIN && !(debt.state == State.HUNTED && day != debt.met)) {
            return false;
        }
        return all.meet(level, player, debt);
    }

    static SparringNinja leader(ServerLevel level, Debt debt) {
        return level.getEntitiesOfClass(SparringNinja.class, new AABB(debt.centre()).inflate(debt.wall + 20, 120, debt.wall + 20), n -> n.isAlive() && n.isResident() && !n.isYielded() && n.getCustomName() != null
                && n.getCustomName().getContents() instanceof TranslatableContents name && name.getKey().equals(debt.title)).stream().findFirst().orElse(null);
    }

    boolean meet(ServerLevel level, ServerPlayer player, Debt debt) {
        BlockPos front = RinneFate.before(player, 6.5, 0);
        if (front == null) {
            return false;
        }
        SparringNinja leader = leader(level, debt);
        boolean captain = leader == null;
        if (captain) { // nobody has seen their leader today: whoever commands the wall comes
            leader = VillageResidents.ninja(level, front, front, 12, 90, 90);
            if (leader == null) {
                return false;
            }
            leader.setCustomName(Component.translatable("npc.noirm.rings.captain"));
            leader.setCustomNameVisible(true);
            ClanOutfits.dressResident(leader, "GUARD", debt.palette, level.random);
        }
        SparringNinja chief = leader;
        Meeting meeting = new Meeting(debt, chief);
        meeting.home.put(chief, chief.blockPosition());
        RinneFate.flicker(level, chief, front, player);
        List<SparringNinja> guards = level.getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(70, 30, 70), n -> n != chief && n.isAlive() && n.isResident() && !n.isBaby() && !n.isYielded() && !n.isNoAi()
                && !RinneNpcs.has(n) && !n.isPassenger()).stream().sorted(Comparator.comparingDouble(n -> n.distanceToSqr(player))).limit(GUARDS).toList();
        Vec3 way = chief.position().subtract(player.position()).multiply(1, 0, 1).normalize(), side = new Vec3(-way.z, 0, way.x);
        for (int i = 0; i < guards.size(); i++) {
            Vec3 at = chief.position().add(side.scale((i % 2 == 0 ? 1 : -1) * (2.2 + i / 2 * 1.9))).add(way.scale(1.2 + i / 2));
            BlockPos p = BlockPos.containing(at);
            for (int dy = 2; dy >= -2; dy--) {
                if (WildSpawner.standable(level, p.above(dy))) {
                    meeting.home.put(guards.get(i), guards.get(i).blockPosition());
                    RinneFate.flicker(level, guards.get(i), p.above(dy), player);
                    break;
                }
            }
        }
        meeting.home.keySet().forEach(n -> {
            n.setTarget(null);
            n.setNoAi(true);
            n.getPersistentData().putBoolean(STANDS, true);
        });
        calm(level, player, debt);
        MEETINGS.put(player.getUUID(), meeting);
        debt.met = Rinnegan.day(level);
        setDirty();
        RinneArts.sound(level, chief.position(), com.noirm.sound.NoirmSounds.RINNE_BOWL.get(), 1.6f, 0.6f);
        RinneClock.later(level, 34, () -> ask(level, player, meeting));
        return true;
    }

    private void ask(ServerLevel level, ServerPlayer player, Meeting meeting) {
        Debt debt = meeting.debt;
        SparringNinja who = meeting.leader;
        if (!who.isAlive() || !player.isAlive() || player.distanceTo(who) > 40) {
            over(level, player, meeting);
            return;
        }
        String how = debt.state == State.TRUCE ? "truce" : debt.state == State.HUNTED || debt.state == State.QUIET ? "wronged" : "meet";
        List<Component> text = new ArrayList<>();
        text.add(Component.translatable("village.noirm.leader." + how + ".0", debt.place()));
        text.add(debt.fallen > 0 && !how.equals("meet") ? Component.translatable("village.noirm.leader." + how + ".fallen", debt.fallen, debt.woken) : Component.translatable("village.noirm.leader." + how + ".1"));
        Asks.ask(player, Asks.Mood.RINNE, who.getDisplayName(), text, List.of(RinneVisits.answer("leader.fight"), RinneVisits.answer("leader.talk"), RinneVisits.answer("leader.leave")), pick -> {
            switch (pick) {
                case 0 -> fight(level, player, meeting);
                case 1 -> talk(level, player, meeting);
                default -> {
                    speaks(player, who, "leave");
                    meeting.leaves = level.getGameTime() + WALKS;
                }
            }
        });
    }

    private static void speaks(ServerPlayer player, SparringNinja who, String key, Object... args) {
        player.sendSystemMessage(Component.translatable("villager.noirm.says", who.getDisplayName(), Component.translatable("village.noirm.leader." + key, args)).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    private void talk(ServerLevel level, ServerPlayer player, Meeting meeting) {
        Debt debt = meeting.debt;
        SparringNinja who = meeting.leader;
        if (debt.state == State.TRUCE) {
            speaks(player, who, debt.terms.equals("wake") ? "truce.wake" : "truce.missions", debt.terms.equals("wake") ? debt.fallen - debt.woken : Math.max(0, MISSIONS - done(player, debt)));
            over(level, player, meeting);
            return;
        }
        if (debt.state == State.HUNTED || debt.state == State.QUIET) {
            List<Component> can = new ArrayList<>();
            if (debt.fallen > debt.woken) {
                can.add(RinneVisits.answer("leader.wake"));
            }
            can.add(RinneVisits.answer("leader.missions"));
            can.add(RinneVisits.answer("leader.no"));
            Asks.ask(player, Asks.Mood.RINNE, who.getDisplayName(), List.of(Component.translatable("village.noirm.leader.terms.0"), Component.translatable("village.noirm.leader.terms.1")), can, pick -> {
                int from = can.size() - pick; // 1: no; 2: missions; 3: wake them
                if (from == 1) {
                    speaks(player, who, "no_terms");
                    fight(level, player, meeting);
                    return;
                }
                debt.state = State.TRUCE;
                debt.terms = from == 3 ? "wake" : "missions";
                debt.from = hard(player);
                debt.until = Rinnegan.day(level) + WAITS;
                setDirty();
                standing(player, debt, Standing.SHUT + 1);
                speaks(player, who, from == 3 ? "word.wake" : "word.missions", WAITS);
                over(level, player, meeting);
            });
            return;
        }
        Asks.ask(player, Asks.Mood.RINNE, who.getDisplayName(), List.of(Component.translatable("village.noirm.leader.want.0")),
                List.of(RinneVisits.answer("leader.buy"), RinneVisits.answer("leader.seek"), RinneVisits.answer("leader.kneel"), RinneVisits.answer("leader.nothing")), pick -> {
                    switch (pick) {
                        case 1 -> player.sendSystemMessage(Component.translatable("villager.noirm.says", who.getDisplayName(), RinneGossip.whereabouts(player)).withStyle(ChatFormatting.LIGHT_PURPLE));
                        case 2 -> {
                            if (terrible(player)) {
                                speaks(player, who, "kneels");
                                meeting.home.keySet().forEach(n -> RinneArts.pose(n, "kneel", 120));
                                RinneClock.later(level, 110, () -> {
                                    fear(player, debt);
                                    over(level, player, meeting);
                                });
                            } else {
                                speaks(player, who, "never");
                                fight(level, player, meeting);
                            }
                            return;
                        }
                        default -> speaks(player, who, pick == 0 ? "buy" : "nothing");
                    }
                    debt.met = Rinnegan.day(level) + 4; // they have an answer: it holds for a week
                    setDirty();
                    over(level, player, meeting);
                });
    }

    /** Somebody whose word is enough: a village has gone already, or half of the rings are closed. */
    static boolean terrible(ServerPlayer player) {
        RinneData rinne = Rinnegan.data(player);
        int rings = 0;
        for (RinnePath path : RinnePath.values()) {
            rings += rinne == null ? 0 : RinneMastery.rings(rinne, path);
        }
        return rinne != null && (rinne.deed(RinneDeed.VILLAGES) > 0 || rings >= 17);
    }

    private static int hard(ServerPlayer player) {
        CareerData career = ShinobiCapability.get(player).map(ShinobiData::career).orElse(null);
        return career == null ? 0 : career.completed(MissionTemplate.Letter.B) + career.completed(MissionTemplate.Letter.A) + career.completed(MissionTemplate.Letter.S);
    }

    private static int done(ServerPlayer player, Debt debt) {
        return hard(player) - debt.from;
    }

    private void fight(ServerLevel level, ServerPlayer player, Meeting meeting) {
        meeting.debt.fight = true;
        setDirty();
        speaks(player, meeting.leader, "fight");
        List<SparringNinja> all = List.copyOf(meeting.home.keySet());
        release(meeting);
        MEETINGS.remove(player.getUUID());
        RinneClock.later(level, 24, () -> all.forEach(n -> {
            if (n.isAlive()) {
                n.setLastHurtByMob(player);
                n.setTarget(player);
            }
        }));
    }

    private static void release(Meeting meeting) {
        meeting.home.keySet().forEach(n -> {
            n.setNoAi(false);
            n.getPersistentData().remove(STANDS);
        });
    }

    /** It is said. They stay a moment, and go back to where they were. */
    private void over(ServerLevel level, ServerPlayer player, Meeting meeting) {
        MEETINGS.remove(player.getUUID());
        release(meeting);
        RinneClock.later(level, 90, () -> meeting.home.forEach((n, at) -> {
            if (n.isAlive() && n.getTarget() == null && !n.isYielded()) {
                RinneFate.flicker(level, n);
                n.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                if (n == meeting.leader && n.getCustomName() != null && n.getCustomName().getContents() instanceof TranslatableContents name && name.getKey().equals("npc.noirm.rings.captain")) {
                    n.discard();
                }
            }
        }));
    }

    /** Beaten by {@code player}: dead, or on the ground with their hands open. If it was the one who leads, so is the village. */
    public static void down(ServerPlayer player, SparringNinja ninja) {
        if (!ninja.isResident() || ninja.getCustomName() == null || !(ninja.getCustomName().getContents() instanceof TranslatableContents name)) {
            return;
        }
        RinneReckoning all = of(player.server);
        for (Debt debt : all.of(player.getUUID())) {
            if (debt.fight && (name.getKey().equals(debt.title) || name.getKey().equals("npc.noirm.rings.captain")) && Math.sqrt(ninja.blockPosition().distSqr(debt.centre())) < debt.wall + 60) {
                all.fear(player, debt);
                return;
            }
        }
    }

    // ---------------------------------------------------------------- as long as it lasts

    @SubscribeEvent
    public static void reckoningTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 20 != 5 || player.level().dimension() != net.minecraft.world.level.Level.OVERWORLD) {
            return;
        }
        ServerLevel level = player.serverLevel();
        RinneReckoning all = of(level.getServer());
        Meeting meeting = MEETINGS.get(player.getUUID());
        if (meeting != null) {
            meeting.home.keySet().forEach(n -> RinneTeachers.look(n, player));
            double off = Math.sqrt(player.blockPosition().distSqr(meeting.debt.centre()));
            if (!meeting.leader.isAlive() || !player.isAlive() || off > meeting.debt.wall + 24) {
                all.over(level, player, meeting);
            } else if (meeting.leaves > 0 && level.getGameTime() > meeting.leaves) {
                if (off < meeting.debt.wall - 4) {
                    speaks(player, meeting.leader, "said_leave");
                    all.fight(level, player, meeting);
                } else {
                    all.over(level, player, meeting);
                }
            }
        }
        for (Debt debt : all.of(player.getUUID())) {
            if (debt.state == State.TRUCE) {
                if (debt.terms.equals("missions") && done(player, debt) >= MISSIONS) {
                    all.peace(player, debt, "message.noirm.rinnegan.peace.missions");
                } else if (Rinnegan.day(level) > debt.until) { // they waited
                    debt.state = State.NONE;
                    all.wronged(player, debt);
                }
            } else if (debt.state == State.FEAR && player.blockPosition().distSqr(debt.centre()) < (double) (debt.wall + 20) * (debt.wall + 20)) {
                bowed(level, player);
            } else if (debt.fight && Math.sqrt(player.blockPosition().distSqr(debt.centre())) > debt.wall + 120) { // you got away from each other
                debt.fight = false;
                all.wronged(player, debt);
                all.setDirty();
            }
        }
    }

    /** Nobody here looks up when you go by. */
    private static void bowed(ServerLevel level, ServerPlayer player) {
        for (SparringNinja one : level.getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(11, 5, 11), n -> n.isResident() && n.isAlive() && !n.isYielded() && !n.isNoAi() && n.getTarget() == null)) {
            one.getNavigation().stop();
            Vec3 down = one.position().add(player.position().subtract(one.position()).multiply(1, 0, 1).normalize().scale(0.7));
            one.getLookControl().setLookAt(down.x, down.y, down.z, 40, 80);
            if (one.tickCount % 200 < 20) {
                RinneArts.pose(one, "bow_down", 90);
            }
            if (level.random.nextInt(90) == 0) {
                Voices.say(one, "village.noirm.feared", 6, 60);
            }
        }
    }

    /** The first day of every week. */
    static boolean tribute(ServerPlayer player, CompoundTag with) {
        RinneReckoning all = of(player.server);
        Debt debt = all.read(player, with);
        if (debt == null || debt.state != State.FEAR) {
            return true;
        }
        ServerLevel level = player.serverLevel();
        BlockPos front = RinneFate.before(player, 13, 0), at = front != null ? front : RinneFate.spot(level, player.blockPosition(), level.random, 12, 18);
        if (at == null) {
            return false;
        }
        List<SparringNinja> two = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            SparringNinja one = RinneFate.somebody(level, at.offset(i * 2, 0, 0), 30, null, null, player);
            if (one != null) {
                ClanOutfits.dressResident(one, "GUARD", debt.palette, level.random);
                one.makeResident(at, 40); // (they are not here to fight anybody)
                level.addFreshEntity(one);
                RinneFate.flicker(level, one);
                two.add(one);
            }
        }
        for (int i = 0; i < 12; i++) {
            RinneClock.later(level, 10 + i * 10, () -> two.forEach(n -> {
                if (n.isAlive() && n.distanceTo(player) > 3.4 && n.getTarget() == null) {
                    n.getNavigation().moveTo(player, 0.85);
                }
            }));
        }
        RinneClock.later(level, 135, () -> {
            if (two.isEmpty() || !two.get(0).isAlive() || two.get(0).distanceTo(player) > 14) {
                two.forEach(n -> RinneFate.leaves(level, n));
                return;
            }
            two.forEach(n -> {
                n.getNavigation().stop();
                RinneTeachers.look(n, player);
                RinneArts.pose(n, "kneel", 100);
            });
            int much = debt.wall > 150 ? 3200 : 900;
            Ryo.give(player, much);
            ItemStack[] things = {new ItemStack(Items.EMERALD, 6), new ItemStack(Items.GOLD_INGOT, 8), new ItemStack(Items.IRON_INGOT, 24), new ItemStack(Items.BREAD, 20), new ItemStack(Items.DIAMOND, 2)};
            for (int i = 0; i < 2; i++) {
                level.addFreshEntity(new ItemEntity(level, two.get(0).getX(), two.get(0).getY() + 0.4, two.get(0).getZ(), things[level.random.nextInt(things.length)]));
            }
            Voices.say(two.get(0), "village.noirm.tribute", 4, 90);
            player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.tribute", debt.place(), Ryo.text(much)).withStyle(ChatFormatting.GRAY));
            RinneClock.later(level, 130, () -> two.forEach(n -> {
                if (n.isAlive()) {
                    RinneFate.leaves(level, n);
                }
            }));
        });
        RinneFate.of(player.server).add(player.getUUID(), RinneFate.Guest.TRIBUTE, RinneFate.sun(player.server) + (long) WEEK * RinneFate.DAY, key(debt));
        return true;
    }

    /** While their leader talks nobody draws, and those who fear you don't draw at all. */
    @SubscribeEvent
    public static void nobodyDraws(LivingChangeTargetEvent event) {
        if (!(event.getNewTarget() instanceof ServerPlayer player) || !(event.getEntity() instanceof SparringNinja ninja) || !ninja.isResident()) {
            return;
        }
        if (MEETINGS.containsKey(player.getUUID())) {
            event.setCanceled(true);
            return;
        }
        for (Debt debt : of(player.server).of(player.getUUID())) {
            if (debt.state == State.FEAR && ninja.blockPosition().distSqr(debt.centre()) < (double) (debt.wall + 60) * (debt.wall + 60)) {
                event.setCanceled(true);
                return;
            }
        }
    }

    /** Whoever stood there when the world was closed stands there no more. */
    @SubscribeEvent
    public static void stoodThere(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity() instanceof SparringNinja ninja && ninja.getPersistentData().getBoolean(STANDS)) {
            ninja.setNoAi(false);
            ninja.getPersistentData().remove(STANDS);
        }
    }

    @SubscribeEvent
    public static void reckoningStopped(ServerStoppedEvent event) {
        MEETINGS.clear();
    }

    /** For the command and the tests: {@code player} has wronged the village they stand in. */
    public static Debt wrong(ServerPlayer player) {
        VillageAwe.Village village = VillageAwe.at(player.serverLevel(), player.blockPosition());
        if (village == null) {
            return null;
        }
        RinneReckoning all = of(player.server);
        Debt debt = all.open(player.getUUID(), village);
        debt.state = State.NONE;
        all.wronged(player, debt);
        return debt;
    }

    /** …and its leader comes down now. */
    public static boolean meetNow(ServerPlayer player) {
        VillageAwe.Village village = VillageAwe.at(player.serverLevel(), player.blockPosition());
        RinneReckoning all = of(player.server);
        return village != null && !MEETINGS.containsKey(player.getUUID()) && all.meet(player.serverLevel(), player, all.open(player.getUUID(), village));
    }

    /** …and it has given up. */
    public static boolean fearNow(ServerPlayer player) {
        VillageAwe.Village village = VillageAwe.at(player.serverLevel(), player.blockPosition());
        if (village == null) {
            return false;
        }
        RinneReckoning all = of(player.server);
        all.fear(player, all.open(player.getUUID(), village));
        return true;
    }

    // ---------------------------------------------------------------- kept

    private static RinneReckoning load(CompoundTag tag) {
        RinneReckoning all = new RinneReckoning();
        for (Tag one : tag.getList("Debts", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) one;
            Debt debt = new Debt(t.getUUID("Who"), t.getLong("Village"));
            debt.state = State.values()[Math.floorMod(t.getInt("State"), State.values().length)];
            debt.place = t.getString("Place");
            debt.title = t.getString("Title");
            debt.terms = t.getString("Terms");
            debt.palette = VillagePalette.values()[Math.floorMod(t.getInt("Palette"), VillagePalette.values().length)];
            debt.wall = t.getInt("Wall");
            debt.from = t.getInt("From");
            debt.fallen = t.getInt("Fallen");
            debt.woken = t.getInt("Woken");
            debt.squads = t.getInt("Squads");
            debt.met = t.getLong("Met");
            debt.until = t.getLong("Until");
            debt.fight = t.getBoolean("Fight");
            all.debts.computeIfAbsent(debt.village, v -> new HashMap<>()).put(debt.who, debt);
        }
        return all;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        debts.values().forEach(m -> m.values().forEach(debt -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("Who", debt.who);
            t.putLong("Village", debt.village);
            t.putInt("State", debt.state.ordinal());
            t.putString("Place", debt.place);
            t.putString("Title", debt.title);
            t.putString("Terms", debt.terms);
            t.putInt("Palette", debt.palette.ordinal());
            t.putInt("Wall", debt.wall);
            t.putInt("From", debt.from);
            t.putInt("Fallen", debt.fallen);
            t.putInt("Woken", debt.woken);
            t.putInt("Squads", debt.squads);
            t.putLong("Met", debt.met);
            t.putLong("Until", debt.until);
            t.putBoolean("Fight", debt.fight);
            list.add(t);
        }));
        tag.put("Debts", list);
        return tag;
    }
}
