package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.gametest.TestWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Who is on their way to somebody with these eyes, and when they come (docs/WAVE_RINNEGAN_2.md, "the world answers"). Everybody in here has a day; when it is
 * there they wait for a moment that makes sense (you are outside, awake, and nobody else has you by the throat) and then they are there. Days are counted by the
 * sun, so a night slept through is a night gone.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneFate extends SavedData {
    private static final String NAME = "noirm_rinne_fate";
    public static final int DAY = 24000;
    /** In somebody's own data: the player they have come for. */
    static final String AFTER = "noirm_after";
    /** Days between two challengers: none sooner than this, and then likelier every day. One night in so many somebody comes for your eyes. */
    private static final int REST = 5, NIGHTS = 170;
    private static final float LIKELIER = 0.11f;
    /** Days after the rings opened until he has heard of it. */
    static final int HEARS = 10;

    public enum Guest {
        /** Somebody you killed, who was given their life back; somebody who wants to know who is better; those a village has paid; what a beaten village owes. */
        GRUDGE, CHALLENGER, HUNTERS, TRIBUTE,
        /** Somebody for your eyes, by night; whoever has one of them, or your weapon, where they hide; a teacher who told you where to come. */
        THIEF, HIDEOUT, TEACHER,
        MADARA, SAGE,
        /** The day every village has heard of it. */
        NEWS;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final class Coming {
        public final Guest who;
        /** By the sun ({@code getDayTime} of the overworld). */
        public long at;
        public final CompoundTag with;

        Coming(Guest who, long at, CompoundTag with) {
            this.who = who;
            this.at = at;
            this.with = with;
        }

        BlockPos place() {
            return new BlockPos(with.getInt("X"), with.getInt("Y"), with.getInt("Z"));
        }
    }

    private final Map<UUID, List<Coming>> coming = new HashMap<>();
    /** The day each player was last looked at, and the last time somebody wrote to them. */
    private final Map<UUID, Long> seen = new HashMap<>(), wrote = new HashMap<>();
    /** He comes once in a world. */
    boolean madara;

    public static RinneFate of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RinneFate::load, RinneFate::new, NAME);
    }

    /** Has he come to see somebody in this world? */
    public static boolean madaraCame(MinecraftServer server) {
        return of(server).madara;
    }

    /** The sun's own clock. */
    static long sun(MinecraftServer server) {
        return server.overworld().getDayTime();
    }

    // ---------------------------------------------------------------- the list

    public Coming add(UUID to, Guest who, long at, CompoundTag with) {
        Coming one = new Coming(who, at, with == null ? new CompoundTag() : with);
        coming.computeIfAbsent(to, id -> new ArrayList<>()).add(one);
        setDirty();
        return one;
    }

    public List<Coming> of(UUID to) {
        return List.copyOf(coming.getOrDefault(to, List.of()));
    }

    /** The next of that kind (null: any of those who mean something to somebody who asks). */
    public Coming next(UUID to, Guest who) {
        return coming.getOrDefault(to, List.of()).stream().filter(c -> who == null ? c.who != Guest.NEWS && c.who != Guest.HIDEOUT && c.who != Guest.TEACHER : c.who == who)
                .min(Comparator.comparingLong(c -> c.at)).orElse(null);
    }

    void drop(UUID to, Guest who) {
        if (coming.getOrDefault(to, List.of()).removeIf(c -> c.who == who)) {
            setDirty();
        }
    }

    /** For the command: whoever that is comes as soon as they can. False: they have no reason to. */
    public static boolean now(ServerPlayer player, Guest who) {
        RinneFate all = of(player.server);
        Coming one = all.next(player.getUUID(), who);
        if (one == null) {
            if (who == Guest.CHALLENGER) {
                return RinneChallenges.letter(player, true);
            }
            if (who != Guest.THIEF && who != Guest.MADARA && who != Guest.SAGE) {
                return false;
            }
            one = all.add(player.getUUID(), who, 0, null);
        }
        one.at = 0;
        one.with.putBoolean("Now", true);
        all.setDirty();
        return true;
    }

    // ---------------------------------------------------------------- day by day

    @SubscribeEvent
    public static void fateTick(TickEvent.ServerTickEvent event) {
        MinecraftServer server = event.getServer();
        if (event.phase != TickEvent.Phase.END || server.getTickCount() % 20 != 3) {
            return;
        }
        RinneFate all = of(server);
        long sun = sun(server), day = sun / DAY;
        for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
            if (!player.isAlive() || player.isSpectator() || player.level().dimension() != Level.OVERWORLD) {
                continue;
            }
            if (!TestWorld.isTestServer(server) && NoirmConfig.RINNE_VISITORS.get() && all.seen.getOrDefault(player.getUUID(), -1L) != day && !player.isCreative()) {
                all.seen.put(player.getUUID(), day);
                all.setDirty();
                ShinobiCapability.get(player).filter(data -> data.eyes().rinne().has()).ifPresent(data -> all.dawn(player, data, day));
            }
            all.come(player, sun);
        }
    }

    private void come(ServerPlayer player, long sun) {
        List<Coming> list = coming.get(player.getUUID());
        if (list == null || list.isEmpty()) {
            return;
        }
        for (Coming one : List.copyOf(list)) {
            if (sun >= one.at && arrives(player, one)) {
                list.remove(one);
                setDirty();
                return; // one at a time
            }
        }
    }

    private void dawn(ServerPlayer player, ShinobiData data, long day) {
        RandomSource random = player.getRandom();
        RinneData rinne = data.eyes().rinne();
        UUID id = player.getUUID();
        long since = day - rinne.since(day);
        if (since < 0) { // somebody turned the days back
            return;
        }
        long quiet = day - Math.max(wrote.getOrDefault(id, 0L), rinne.since(day));
        if (next(id, Guest.CHALLENGER) == null && quiet >= REST && random.nextFloat() < (quiet - REST + 1) * LIKELIER && RinneChallenges.letter(player, false)) {
            wrote.put(id, day);
        }
        if (next(id, Guest.THIEF) == null && since > 12 && rinne.eyes() == RinneData.Eyes.BOTH && random.nextInt(NIGHTS) == 0) {
            add(id, Guest.THIEF, sun(player.server), null);
        }
        if (!madara && since >= HEARS && next(id, Guest.MADARA) == null && !RinneVisits.gone(player.server)) {
            add(id, Guest.MADARA, day * DAY + 5400, null);
        }
        if (rinne.sages() == 1 && next(id, Guest.SAGE) == null && RinneMastery.all(rinne)) {
            add(id, Guest.SAGE, day * DAY + 12500, null);
        }
    }

    private static boolean arrives(ServerPlayer player, Coming one) {
        return switch (one.who) {
            case GRUDGE -> free(player) && RinneGrudge.comes(player, one.with);
            case CHALLENGER -> RinneChallenges.waits(player, one);
            case HUNTERS -> free(player) && RinneReckoning.hunters(player, one.with);
            case TRIBUTE -> free(player) && RinneReckoning.tribute(player, one.with);
            case THIEF -> RinneThief.comes(player, one.with.getBoolean("Now"));
            case HIDEOUT -> RinneThief.hides(player, one);
            case TEACHER -> RinneVisits.teaches(player, one);
            case MADARA -> free(player) && RinneVisits.madara(player, one.with.getBoolean("Now"));
            case SAGE -> free(player) && ShinobiCapability.get(player).map(data -> SageGift.again(player, data)).orElse(true);
            case NEWS -> RinneReckoning.heard(player, one.with);
        };
    }

    /** Outside, awake, on their feet, and nobody is at them. */
    static boolean free(ServerPlayer player) {
        return !player.isSleeping() && !player.isPassenger() && player.onGround() && player.containerMenu == player.inventoryMenu && player.level().canSeeSky(player.blockPosition().above())
                && (player.getLastHurtByMob() == null || player.tickCount - player.getLastHurtByMobTimestamp() > 200) && !RinneArts.gathering(player);
    }

    // ---------------------------------------------------------------- people who come for one player

    /** {@code ninja} has come for {@code player}: they don't look at anybody else first, and they don't forget. */
    static void after(SparringNinja ninja, ServerPlayer player) {
        ninja.getPersistentData().putUUID(AFTER, player.getUUID());
        ninja.setPersistenceRequired();
        ninja.setTarget(player);
    }

    @SubscribeEvent
    public static void afterTick(LivingEvent.LivingTickEvent event) {
        if (event.getEntity().tickCount % 20 != 11 || !(event.getEntity() instanceof SparringNinja ninja) || !(ninja.level() instanceof ServerLevel level) || !ninja.getPersistentData().hasUUID(AFTER)
                || ninja.isYielded() || ninja.isNoAi()) {
            return;
        }
        Player player = level.getPlayerByUUID(ninja.getPersistentData().getUUID(AFTER));
        if (player != null && player.isAlive() && !player.isSpectator() && !player.isCreative() && player.distanceTo(ninja) < 90) {
            ninja.getPersistentData().putInt("noirm_after_lost", 0);
            if (ninja.getTarget() == null) {
                ninja.setTarget(player);
            }
            return;
        }
        int lost = ninja.getPersistentData().getInt("noirm_after_lost") + 1;
        ninja.getPersistentData().putInt("noirm_after_lost", lost);
        if (lost > 40) { // there is nobody here for them any more
            leaves(level, ninja);
        }
    }

    /** Smoke, and nobody is there. */
    static void leaves(ServerLevel level, SparringNinja ninja) {
        flicker(level, ninja);
        ninja.discard();
    }

    static void flicker(ServerLevel level, SparringNinja ninja) {
        level.sendParticles(ParticleTypes.CLOUD, ninja.getX(), ninja.getY() + 1, ninja.getZ(), 22, 0.35, 0.6, 0.35, 0.03);
        level.playSound(null, ninja.blockPosition(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.NEUTRAL, 0.5f, 1.7f);
    }

    /** {@code ninja} is somewhere else at once, with a puff at both ends, and looks at {@code at}. */
    static void flicker(ServerLevel level, SparringNinja ninja, BlockPos to, ServerPlayer at) {
        flicker(level, ninja);
        ninja.stopRiding();
        ninja.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
        ninja.getNavigation().stop();
        RinneTeachers.look(ninja, at);
        flicker(level, ninja);
    }

    /** Somebody with a name, dressed and armed, standing at {@code at} and looking at {@code to}; not in the world yet. */
    static SparringNinja somebody(ServerLevel level, BlockPos at, float strength, String clan, String name, ServerPlayer to) {
        SparringNinja ninja = com.noirm.clanlife.ClanPeople.make(level, clan, at, strength);
        if (ninja != null) {
            ninja.getPersistentData().putBoolean("NoirmRinneganRolled", true);
            ninja.getPersistentData().putBoolean(RinneNpcs.OWN_WORDS, true);
            if (name != null) {
                ninja.setCustomName(Component.literal(name));
                ninja.setCustomNameVisible(true);
            }
            ninja.setPersistenceRequired();
            if (to != null) {
                RinneTeachers.look(ninja, to);
            }
        }
        return ninja;
    }

    /** Solid ground at that column, or null while nobody has been there. */
    static BlockPos ground(ServerLevel level, BlockPos at) {
        return level.isPositionEntityTicking(at) ? level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at) : null;
    }

    /** Somewhere out of doors between {@code least} and {@code most} blocks from {@code from}: open land if there is any, and otherwise a street or a yard. */
    static BlockPos spot(ServerLevel level, BlockPos from, RandomSource random, int least, int most) {
        BlockPos wild = com.noirm.world.wild.WildSpawner.findSpot(level, from, random, least, most);
        for (int i = 0; i < 60 && wild == null; i++) {
            double a = random.nextDouble() * Math.PI * 2, far = least + random.nextDouble() * (most - least);
            BlockPos at = ground(level, from.offset((int) (Math.cos(a) * far), 0, (int) (Math.sin(a) * far)));
            if (at != null && Math.abs(at.getY() - from.getY()) < 7 && com.noirm.world.wild.WildSpawner.standable(level, at)) { // (not on somebody's roof)
                wild = at;
            }
        }
        return wild;
    }

    /** Somewhere to stand {@code far} blocks from {@code player}, more or less where they look. Null: water, walls, or nothing yet. */
    static BlockPos before(ServerPlayer player, double far, float turned) {
        ServerLevel level = player.serverLevel();
        for (int i = 0; i < 12; i++) {
            float yaw = player.getYRot() + turned + (i % 2 == 0 ? 1 : -1) * i * 13;
            BlockPos p = BlockPos.containing(player.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, yaw).scale(far)));
            for (int dy = 4; dy >= -6; dy--) {
                if (com.noirm.world.wild.WildSpawner.standable(level, p.above(dy))) {
                    return p.above(dy);
                }
            }
        }
        return null;
    }

    /** Something to read, signed. */
    static ItemStack letter(Component title, String author, Component... lines) {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = book.getOrCreateTag();
        tag.putString("title", "-");
        tag.putString("author", author);
        tag.putBoolean("resolved", true);
        ListTag pages = new ListTag();
        for (Component line : lines) {
            pages.add(StringTag.valueOf(Component.Serializer.toJson(line)));
        }
        tag.put("pages", pages);
        book.setHoverName(title.copy().withStyle(s -> s.withItalic(false)));
        return book;
    }

    // ---------------------------------------------------------------- kept

    private static RinneFate load(CompoundTag tag) {
        RinneFate all = new RinneFate();
        all.madara = tag.getBoolean("Madara");
        for (Tag one : tag.getList("Players", Tag.TAG_COMPOUND)) {
            CompoundTag of = (CompoundTag) one;
            UUID id = of.getUUID("Id");
            all.seen.put(id, of.getLong("Seen"));
            all.wrote.put(id, of.getLong("Wrote"));
            List<Coming> list = new ArrayList<>();
            for (Tag c : of.getList("Coming", Tag.TAG_COMPOUND)) {
                CompoundTag t = (CompoundTag) c;
                for (Guest who : Guest.values()) {
                    if (who.name().equals(t.getString("Who"))) {
                        list.add(new Coming(who, t.getLong("At"), t.getCompound("With")));
                    }
                }
            }
            all.coming.put(id, list);
        }
        return all;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putBoolean("Madara", madara);
        ListTag players = new ListTag();
        java.util.Set<UUID> ids = new java.util.LinkedHashSet<>(seen.keySet());
        ids.addAll(coming.keySet());
        for (Iterator<UUID> it = ids.iterator(); it.hasNext(); ) {
            UUID id = it.next();
            CompoundTag of = new CompoundTag();
            of.putUUID("Id", id);
            of.putLong("Seen", seen.getOrDefault(id, -1L));
            of.putLong("Wrote", wrote.getOrDefault(id, 0L));
            ListTag list = new ListTag();
            for (Coming one : coming.getOrDefault(id, List.of())) {
                CompoundTag t = new CompoundTag();
                t.putString("Who", one.who.name());
                t.putLong("At", one.at);
                t.put("With", one.with);
                list.add(t);
            }
            of.put("Coming", list);
            players.add(of);
        }
        tag.put("Players", players);
        return tag;
    }
}
