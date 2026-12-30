package com.senrigan.horizon;

import com.noirm.biju.BijuSystem;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.TailedBeast;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.rinnegan.RinneDread;
import com.noirm.world.Destruction;
import com.noirm.world.GreatPower;
import com.noirm.world.event.WorldEvents;
import com.noirm.world.hunt.Heat;
import com.noirm.world.hunt.HunterSquads;
import com.noirm.world.lands.LandMap;
import com.noirm.world.lands.Settlement;
import com.noirm.world.lands.SettlementRole;
import com.noirm.world.wild.Encounters;
import com.noirm.world.wild.WildSpawner;
import com.senrigan.Senrigan;
import com.senrigan.SenriganConfig;
import com.senrigan.net.SenriganNet;
import com.senrigan.world.AtlasMap;
import com.senrigan.world.SenriganGenerator;
import com.senrigan.world.Spot;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The living horizon. Battles that are really fought somewhere: seen from far away as light and smoke, a fight between two squads for whoever
 * runs there in time, a scarred field for whoever comes late. Pillars of chakra over the greatest arts. Signal fires that run from village
 * to village when somebody is hunted, a beast is near, a war starts or a place is attacked.
 */
@Mod.EventBusSubscriber(modid = Senrigan.ID)
public final class Horizon extends SavedData {
    /** How near somebody has to come for a far battle to become a real one, and how far its light is told of. */
    public static final int REAL = 150, SEEN = 17000;
    static final int WAR_ID = 1;
    private static final int BATTLE_MIN = 6 * 1200, BATTLE_MAX = 11 * 1200, FIELD = 20 * 1200;

    /** Why the fires burn, with the colour of the smoke. */
    public enum Alarm {
        HUNT(0xC8453A, 3), BEAST(0x3C2E48, 4), WAR(0xE08A34, 4), ATTACK(0xE8E4DA, 4);

        public final int colour, minutes;

        Alarm(int colour, int minutes) {
            this.colour = colour;
            this.minutes = minutes;
        }
    }

    /** A battle somewhere out there. */
    static final class Battle {
        final int id;
        final BlockPos at;
        final long end;
        final float power;
        /** The squads are really there. */
        boolean real;
        /** It is over, and the field has been made. */
        boolean over, left;

        Battle(int id, BlockPos at, long end, float power) {
            this.id = id;
            this.at = at;
            this.end = end;
            this.power = power;
        }
    }

    private record Later(long at, Sight sight) {}

    private final List<Battle> battles = new ArrayList<>();
    private int ids = 100;
    private long next;

    private static final List<Later> LATER = new ArrayList<>();
    /** Fires that burn now and when they go out, for players who join. */
    private static final Map<Integer, Later> BURNING = new HashMap<>();
    private static final Map<String, Long> QUIET = new HashMap<>();
    private static final Map<UUID, Long> VISIT = new HashMap<>();
    private static WorldEvents.Kind was = WorldEvents.Kind.NONE;

    static Horizon get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(Horizon::load, Horizon::new, "senrigan_horizon");
    }

    private static AtlasMap map(ServerLevel level) {
        return level.getChunkSource().getGenerator() instanceof SenriganGenerator ? SenriganGenerator.map(level.getChunkSource().randomState()) : null;
    }

    // ================================================================ the clock

    @SubscribeEvent
    public static void horizonTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || !SenriganConfig.HORIZON.get()) {
            return;
        }
        long now = level.getGameTime();
        for (var it = LATER.iterator(); it.hasNext(); ) {
            Later l = it.next();
            if (l.at <= now) {
                it.remove();
                tell(level, l.sight);
                BURNING.put(l.sight.id(), new Later(now + l.sight.ticks(), l.sight));
            }
        }
        if (now % 20 != 7 || level.players().isEmpty()) {
            return;
        }
        BURNING.values().removeIf(l -> l.at <= now);
        AtlasMap map = map(level);
        if (map == null) {
            return;
        }
        get(level).second(level, map, now);
        alarms(level, map, now);
        guests(level, now);
    }

    private void second(ServerLevel level, AtlasMap map, long now) {
        if (next == 0) {
            next = now + 1200 * (4 + level.random.nextInt(5));
            setDirty();
        }
        if (now >= next && battles.stream().noneMatch(b -> !b.over)) {
            next = now + 1200L * (SenriganConfig.BATTLE_MINUTES.get() + level.random.nextInt(6));
            setDirty();
            ServerPlayer near = level.players().get(level.random.nextInt(level.players().size()));
            BlockPos at = field(map, near.blockPosition(), level.random, 1300, 4800);
            if (at != null) {
                battle(level, at, .8f + level.random.nextFloat() * .7f);
            }
        }
        for (var it = battles.iterator(); it.hasNext(); ) {
            Battle b = it.next();
            Player p = level.getNearestPlayer(b.at.getX(), b.at.getY(), b.at.getZ(), -1, false);
            double far = p == null ? 1e9 : Math.hypot(p.getX() - b.at.getX(), p.getZ() - b.at.getZ());
            if (!b.over) {
                if (!b.real && far < REAL && level.isPositionEntityTicking(b.at)) {
                    WorldEvents events = WorldEvents.get(level.getServer());
                    if (events.kind() == WorldEvents.Kind.NONE) { // the light was true: two squads are at each other's throats
                        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, b.at);
                        b.real = events.start(level, WorldEvents.Kind.SKIRMISH, ground);
                        b.left = true;
                        scars(level, ground, 4, level.random);
                    }
                }
                if (now >= b.end || b.real && WorldEvents.get(level.getServer()).kind() == WorldEvents.Kind.NONE) {
                    b.over = true;
                    setDirty();
                    tell(level, new Sight(Sight.Kind.WAR, b.id, 0, 0, 0, 0, 0, 0));
                    tell(level, new Sight(Sight.Kind.ASHES, b.id + 50000, b.at.getX(), b.at.getY(), b.at.getZ(), 0, .7f, FIELD / 2));
                } else if (now % 400 < 20) {
                    tell(level, sight(b, now));
                }
            } else {
                if (!b.left && far < REAL && level.isPositionEntityTicking(b.at)) {
                    b.left = true;
                    setDirty();
                    remains(level, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, b.at), level.random);
                }
                if (now > b.end + FIELD) {
                    it.remove();
                    setDirty();
                }
            }
        }
    }

    private static Sight sight(Battle b, long now) {
        return new Sight(Sight.Kind.WAR, b.id, b.at.getX(), b.at.getY(), b.at.getZ(), 0xFF8A30, b.power, (int) Math.max(1, b.end - now));
    }

    /** Open ground in the wild for a battle, or null. */
    static BlockPos field(AtlasMap map, BlockPos from, RandomSource r, int least, int most) {
        for (int i = 0; i < 40; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = least + r.nextDouble() * (most - least);
            int x = from.getX() + (int) (Math.cos(a) * d), z = from.getZ() + (int) (Math.sin(a) * d);
            Spot s = map.column(x, z);
            if (!s.wet() && !s.has(LandMap.SITE) && map.settlementsNear(x, z, 260).isEmpty() && Math.abs(map.column(x + 24, z).height - s.height) < 8 && Math.abs(map.column(x, z + 24).height - s.height) < 8) {
                return new BlockPos(x, s.top() + 1, z);
            }
        }
        return null;
    }

    /** A battle breaks out. */
    Battle battle(ServerLevel level, BlockPos at, float power) {
        long now = level.getGameTime();
        Battle b = new Battle(ids++, at, now + BATTLE_MIN + level.random.nextInt(BATTLE_MAX - BATTLE_MIN), power);
        battles.add(b);
        setDirty();
        tell(level, sight(b, now));
        return b;
    }

    List<Battle> battles() {
        return battles;
    }

    // ================================================================ what is left of a battle

    private static void scars(ServerLevel level, BlockPos at, int n, RandomSource r) {
        for (int i = 0; i < n; i++) {
            BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.offset(r.nextInt(44) - 22, 0, r.nextInt(44) - 22));
            if (!level.getFluidState(p.below()).isEmpty()) {
                continue;
            }
            Vec3 c = Vec3.atCenterOf(p);
            if (i % 3 != 2) {
                Destruction.crater(level, c, 2.2f + r.nextFloat() * 2.4f, 30);
            }
            Destruction.scorch(level, c, 2.5f + r.nextFloat() * 2);
        }
    }

    /** The field a late visitor finds: torn ground, small fires, what the dead and the winners let fall. */
    static void remains(ServerLevel level, BlockPos at, RandomSource r) {
        scars(level, at, 8, r);
        var kunai = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation("noirm", "kunai"));
        ItemStack[] finds = {new ItemStack(kunai == null ? Items.ARROW : kunai, 2 + r.nextInt(4)), new ItemStack(kunai == null ? Items.ARROW : kunai, 1 + r.nextInt(3)), new ItemStack(Items.IRON_NUGGET, 3 + r.nextInt(6)),
                new ItemStack(Items.PAPER, 1 + r.nextInt(3)), new ItemStack(Items.LEATHER, 1 + r.nextInt(2)), new ItemStack(Items.EMERALD, 1 + r.nextInt(2))};
        for (ItemStack s : finds) {
            BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.offset(r.nextInt(30) - 15, 0, r.nextInt(30) - 15));
            ItemEntity e = new ItemEntity(level, p.getX() + .5, p.getY() + .2, p.getZ() + .5, s);
            e.setUnlimitedLifetime();
            level.addFreshEntity(e);
        }
        for (int i = 0; i < 3; i++) {
            BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.offset(r.nextInt(26) - 13, 0, r.nextInt(26) - 13));
            if (level.getBlockState(p).isAir() && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP)) {
                level.setBlockAndUpdate(p, Blocks.CAMPFIRE.defaultBlockState());
            }
        }
    }

    // ================================================================ pillars of chakra

    @SubscribeEvent
    public static void greatPower(GreatPower event) {
        if (!SenriganConfig.HORIZON.get() || !(event.getEntity().level() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) {
            return;
        }
        Vec3 at = event.getEntity().position();
        tell(level, new Sight(Sight.Kind.PILLAR, 20000 + event.getEntity().getId(), at.x, at.y, at.z, event.colour(), Math.min(2, event.power()), (int) (150 + 90 * event.power())));
        RinneDread.under(level, event.getEntity(), at, 40 + 20 * event.power(), 70); // whoever is weak runs
        long now = level.getGameTime();
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative() && !player.isSpectator() && VISIT.getOrDefault(player.getUUID(), 0L) + 12000 < now) {
            // Somebody saw it. Hunters if there is a price on your head, now and then a strong one who wants to know.
            boolean wanted = Heat.bounty(player) > 0;
            if (level.random.nextFloat() < (wanted ? .5f : .2f)) {
                VISIT.put(player.getUUID(), now);
                COMING.put(player.getUUID(), new long[] {now + 700 + level.random.nextInt(900), wanted ? 1 : 0});
            }
        }
    }

    private static final Map<UUID, long[]> COMING = new HashMap<>();

    private static void guests(ServerLevel level, long now) {
        COMING.entrySet().removeIf(e -> {
            if (e.getValue()[0] > now) {
                return false;
            }
            if (level.getPlayerByUUID(e.getKey()) instanceof ServerPlayer p && p.isAlive()) {
                if (e.getValue()[1] == 1) {
                    HunterSquads.start(p, false);
                } else {
                    challenger(level, p);
                }
            }
            return true;
        });
    }

    /** One strong ninja who saw your pillar and wants to test you. */
    static SparringNinja challenger(ServerLevel level, ServerPlayer p) {
        BlockPos spot = WildSpawner.findSpot(level, p.blockPosition(), level.random, 18, 34);
        if (spot == null) {
            return null;
        }
        List<SparringNinja> one = WildSpawner.spawn(level, Encounters.ROGUE_STRONG, spot, WildSpawner.danger(level, spot, WildSpawner.playedTicks(p)) * 1.25f, level.random);
        if (one.isEmpty()) {
            return null;
        }
        one.subList(1, one.size()).forEach(net.minecraft.world.entity.Entity::discard);
        SparringNinja n = one.get(0);
        n.setTarget(p);
        p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("senrigan.horizon.challenger", n.getDisplayName()).withStyle(net.minecraft.ChatFormatting.GOLD));
        return n;
    }

    // ================================================================ signal fires

    private static void alarms(ServerLevel level, AtlasMap map, long now) {
        WorldEvents events = WorldEvents.get(level.getServer());
        WorldEvents.Kind kind = events.kind();
        if (kind != WorldEvents.Kind.NONE && events.front() != null) {
            BlockPos f = events.front();
            boolean ours = get(level).battles.stream().anyMatch(b -> b.real && !b.over);
            if (kind != was && !ours) {
                if (kind == WorldEvents.Kind.WAR) {
                    fires(level, map, f, Alarm.WAR);
                } else if (kind == WorldEvents.Kind.RAMPAGE || kind == WorldEvents.Kind.UPRISING) {
                    fires(level, map, f, Alarm.ATTACK);
                }
            }
            if (!ours && (kind != was || now % 400 < 20)) {
                tell(level, new Sight(Sight.Kind.WAR, WAR_ID, f.getX(), f.getY(), f.getZ(), 0xFF8A30, kind == WorldEvents.Kind.WAR ? 1.7f : 1, 700));
            }
        } else if (was != WorldEvents.Kind.NONE) {
            tell(level, new Sight(Sight.Kind.WAR, WAR_ID, 0, 0, 0, 0, 0, 0));
        }
        was = kind;
        for (ServerPlayer p : level.players()) {
            HunterSquads.Hunt h = HunterSquads.hunt(p);
            if (h != null && (h.phase == HunterSquads.Phase.WARN || h.phase == HunterSquads.Phase.WAIT)) {
                fires(level, map, p.blockPosition(), Alarm.HUNT);
            }
            if (now % 100 < 20) {
                for (TailedBeast b : level.getEntitiesOfClass(TailedBeast.class, new AABB(p.blockPosition()).inflate(180, 120, 180), b -> b.isAlive() && !b.isPassenger() && !b.isVehicle())) {
                    fires(level, map, b.blockPosition(), Alarm.BEAST);
                    break;
                }
            }
        }
    }

    /** Lights the chain: the nearest place first, then on over the hills, 110 blocks a second. */
    static int fires(ServerLevel level, AtlasMap map, BlockPos from, Alarm why) {
        long now = level.getGameTime();
        if (QUIET.getOrDefault(why.name(), 0L) > now) {
            return 0;
        }
        QUIET.put(why.name(), now + why.minutes * 1200L + 6000);
        List<Settlement> places = new ArrayList<>(map.settlementsNear(from.getX(), from.getZ(), 5200));
        places.removeIf(s -> s.role() == SettlementRole.ELDERS);
        places.sort(Comparator.comparingDouble(s -> s.distanceTo(from.getX(), from.getZ())));
        int n = 0;
        for (Settlement s : places) {
            if (n >= 26) {
                break;
            }
            BlockPos top = hill(map, s);
            double d = Math.max(0, s.distanceTo(from.getX(), from.getZ()));
            LATER.add(new Later(now + 40 + (int) (d / 110 * 20), new Sight(Sight.Kind.FIRE, 30000 + why.ordinal() * 1000 + n, top.getX() + .5, top.getY(), top.getZ() + .5, why.colour, 1, why.minutes * 1200)));
            n++;
        }
        if (n > 0) {
            for (ServerPlayer p : level.players()) {
                WorldNews.tell(p, NewsTier.REGIONAL, "senrigan.fires." + why.name().toLowerCase(java.util.Locale.ROOT));
            }
        }
        return n;
    }

    /** The highest spot near a place: that is where its fire stands. */
    private static BlockPos hill(AtlasMap map, Settlement s) {
        int r = s.role() == SettlementRole.CAPITAL ? 330 : s.role() == SettlementRole.TOWN ? 130 : 60;
        BlockPos best = new BlockPos(s.x(), s.y() + 6, s.z());
        double high = s.y() + 5;
        for (int i = 0; i < 20; i++) {
            double a = i * 2.39996, d = r * Math.sqrt((i + 6) / 26.0);
            int x = s.x() + (int) (Math.cos(a) * d), z = s.z() + (int) (Math.sin(a) * d);
            Spot c = map.column(x, z);
            if (!c.wet() && c.height > high) {
                high = c.height;
                best = new BlockPos(x, c.top() + 1, z);
            }
        }
        return best;
    }

    // ================================================================ telling

    private static void tell(ServerLevel level, Sight s) {
        for (ServerPlayer p : level.players()) {
            if (s.ticks() <= 0 || Math.hypot(p.getX() - s.x(), p.getZ() - s.z()) < SEEN) {
                SenriganNet.send(p, s);
            }
        }
    }

    @SubscribeEvent
    public static void horizonJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && p.level() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD && map(level) != null) {
            long now = level.getGameTime();
            for (Battle b : get(level).battles) {
                if (!b.over) {
                    SenriganNet.send(p, sight(b, now));
                }
            }
            for (Later l : BURNING.values()) {
                Sight s = l.sight;
                SenriganNet.send(p, new Sight(s.kind(), s.id(), s.x(), s.y(), s.z(), s.colour(), s.power(), (int) Math.max(1, l.at - now)));
            }
        }
    }

    @SubscribeEvent
    public static void horizonStopped(ServerStoppedEvent event) {
        LATER.clear();
        BURNING.clear();
        QUIET.clear();
        VISIT.clear();
        COMING.clear();
        was = WorldEvents.Kind.NONE;
    }

    /** For the command: shows something on the horizon {@code away} blocks in front of a player. */
    public static boolean show(ServerPlayer p, String what, int away) {
        ServerLevel level = p.serverLevel();
        AtlasMap map = map(level);
        if (map == null) {
            return false;
        }
        Vec3 way = p.getLookAngle();
        double flat = Math.max(.01, Math.hypot(way.x, way.z));
        int x = Mth.floor(p.getX() + way.x / flat * away), z = Mth.floor(p.getZ() + way.z / flat * away);
        BlockPos at = new BlockPos(x, Math.max(map.column(x, z).top(), 62) + 1, z);
        switch (what) {
            case "battle" -> get(level).battle(level, at, 1.2f);
            case "pillar" -> tell(level, new Sight(Sight.Kind.PILLAR, 20000, x, at.getY(), z, 0x58B8FF, 1.2f, 260));
            case "ashes" -> tell(level, new Sight(Sight.Kind.ASHES, 49999, x, at.getY(), z, 0, 1, 2400));
            default -> {
                for (Alarm a : Alarm.values()) {
                    if (a.name().equalsIgnoreCase(what)) {
                        QUIET.remove(a.name());
                        return fires(level, map, p.blockPosition(), a) > 0;
                    }
                }
                return false;
            }
        }
        return true;
    }

    // ================================================================ saving

    private static Horizon load(CompoundTag tag) {
        Horizon h = new Horizon();
        h.ids = Math.max(100, tag.getInt("Ids"));
        h.next = tag.getLong("Next");
        for (Tag t : tag.getList("Battles", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Battle b = new Battle(c.getInt("Id"), BlockPos.of(c.getLong("At")), c.getLong("End"), c.getFloat("Power"));
            b.over = c.getBoolean("Over");
            b.left = c.getBoolean("Left");
            h.battles.add(b);
        }
        return h;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("Ids", ids);
        tag.putLong("Next", next);
        ListTag list = new ListTag();
        for (Battle b : battles) {
            CompoundTag c = new CompoundTag();
            c.putInt("Id", b.id);
            c.putLong("At", b.at.asLong());
            c.putLong("End", b.end);
            c.putFloat("Power", b.power);
            c.putBoolean("Over", b.over);
            c.putBoolean("Left", b.left);
            list.add(c);
        }
        tag.put("Battles", list);
        return tag;
    }
}
