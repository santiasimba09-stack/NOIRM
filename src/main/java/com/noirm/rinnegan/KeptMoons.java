package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.util.ITeleporter;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * The moons that stayed (docs/WAVE_RINNEGAN_2.md). A little moon that hangs can be let go upwards instead of down: it rises until it hangs
 * in the sky over the whole world, for everybody to see, always in the same place. It costs whoever keeps it a tenth of their chakra. They
 * can go there: they look at it and pull, and what moves is they themselves. Up there is a house, a garden and the earth in the sky.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class KeptMoons extends SavedData {
    public static final ResourceKey<Level> PLACE = ResourceKey.create(Registries.DIMENSION, Noirm.id("moon"));
    private static final String NAME = "noirm_kept_moons";
    /** The share of their chakra it costs, ticks of the way up, how far apart two moons lie. */
    public static final float SHARE = 0.10f;
    public static final int WAY = 50;
    private static final int APART = 1024;
    /** The earth hangs there in the sky, in the south. */
    public static final Vec3 EARTH = new Vec3(0, Math.sin(Math.toRadians(20)), Math.cos(Math.toRadians(20)));
    private static final double AIMED = Math.cos(Math.toRadians(17));
    private static final UUID LIGHT = UUID.fromString("3a9e0b7c-7f0e-4c8e-9a51-2f7c6b1d5e02");

    public record Moon(UUID owner, String name, int slot, long day, boolean laid) {}

    private record Home(ResourceLocation level, Vec3 at, float yaw) {}

    private final Map<UUID, Moon> moons = new LinkedHashMap<>();
    private final Map<UUID, Home> homes = new HashMap<>();
    private int slots;

    /** On their way, up or down: ticks so far. */
    private static final class Way {
        final boolean up;
        final UUID to;
        int ticks;

        Way(boolean up, UUID to) {
            this.up = up;
            this.to = to;
        }
    }

    private static final Map<UUID, Way> WAYS = new HashMap<>();
    private static final Map<UUID, MoonPlace> LAYING = new HashMap<>();

    public static KeptMoons of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(KeptMoons::load, KeptMoons::new, NAME);
    }

    public Moon moon(UUID owner) {
        return moons.get(owner);
    }

    public List<Moon> all() {
        return List.copyOf(moons.values());
    }

    /** Where {@code owner}'s moon hangs, for everybody, day and night: high up, somewhere all round. */
    public static Vec3 direction(UUID owner) {
        long h = owner.getMostSignificantBits() * 31 + owner.getLeastSignificantBits();
        double a = Math.floorMod(h, 3600L) / 3600.0 * Math.PI * 2, up = Math.toRadians(43 + Math.floorMod(h >> 17, 14L));
        return new Vec3(Math.cos(a) * Math.cos(up), Math.sin(up), Math.sin(a) * Math.cos(up));
    }

    private static BlockPos middle(Moon moon) {
        return new BlockPos(moon.slot() * APART, MoonPlace.GROUND, 0);
    }

    // ---------------------------------------------------------------- it is kept

    /** {@code player}'s moon has risen. False: they have one already. */
    public static boolean keep(ServerPlayer player) {
        KeptMoons all = of(player.server);
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (all.moons.containsKey(player.getUUID()) || data == null) {
            return false;
        }
        all.moons.put(player.getUUID(), new Moon(player.getUUID(), com.noirm.creator.NinjaNames.of(player), all.slots++, player.server.overworld().getDayTime() / 24000L + 1, false));
        all.setDirty();
        float takes = data.getMaxChakra() * SHARE;
        data.eyes().rinne().setMoonTakes(takes);
        data.setMaxChakra(data.getMaxChakra() - takes);
        data.setChakra(Math.min(data.getChakra(), data.getMaxChakra()));
        Rinnegan.changed(player, data);
        all.tell(player.server);
        return true;
    }

    /** It is let go: it is gone from the sky, and their chakra is whole again. What was built there is lost. */
    public static boolean letGo(ServerPlayer player) {
        KeptMoons all = of(player.server);
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || all.moons.remove(player.getUUID()) == null) {
            return false;
        }
        all.setDirty();
        data.setMaxChakra(data.getMaxChakra() + data.eyes().rinne().moonTakes());
        data.eyes().rinne().setMoonTakes(0f);
        Rinnegan.changed(player, data);
        all.tell(player.server);
        return true;
    }

    private void tell(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(this::tell);
    }

    private void tell(ServerPlayer player) {
        NoirmNetwork.sendToPlayer(player, new RinnePackets.Moons(all()));
    }

    @SubscribeEvent
    public static void moonsAtLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            of(player.server).tell(player);
        }
    }

    // ---------------------------------------------------------------- the way there and back

    /** Does {@code player} look at their own moon under an open sky, or, up there, at the earth? */
    static boolean aims(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (level.dimension() == PLACE) {
            return player.getLookAngle().dot(EARTH) > AIMED;
        }
        return level.dimension() == Level.OVERWORLD && of(player.server).moons.containsKey(player.getUUID())
                && player.getLookAngle().dot(direction(player.getUUID())) > AIMED && level.canSeeSky(BlockPos.containing(player.getEyePosition()));
    }

    /** They go: up to their moon, or home from any. */
    public static boolean leave(ServerPlayer player) {
        boolean up = player.level().dimension() != PLACE;
        Moon moon = of(player.server).moons.get(player.getUUID());
        if (up && moon == null || WAYS.containsKey(player.getUUID())) {
            return false;
        }
        begin(player, up, player.getUUID());
        for (LivingEntity body : player.serverLevel().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(5), e -> e != player && e.isAlive() && Kin.with(player, e))) {
            if (body instanceof ServerPlayer friend) {
                begin(friend, up, player.getUUID());
            } else if (!(body instanceof RinneBeast)) {
                RinneClock.later(player.serverLevel(), WAY, () -> brings(player, body, up));
            }
        }
        RinneArts.sound(player.serverLevel(), player.position(), NoirmSounds.RINNE_PULL.get(), 1.6f, 0.6f);
        return true;
    }

    private static void begin(ServerPlayer player, boolean up, UUID to) {
        WAYS.put(player.getUUID(), new Way(up, to));
        player.stopRiding();
        NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.VOYAGE, WAY, up ? "up" : "down"));
        if (up) {
            Rinnegan.ripple(player.serverLevel(), player.position().add(0, 0.1, 0), 7f, 0.4f, 22, 0.9f, 0.9f, RinnePath.DEVA.color(), RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
        }
    }

    /** Somebody of the crew comes along ({@code player} is there by now). */
    private static void brings(ServerPlayer player, Entity body, boolean up) {
        if (!body.isAlive() || body.level() == player.level() || (player.level().dimension() == PLACE) != up) {
            return;
        }
        Vec3 to = player.position().add(1.2 + body.getBbWidth(), 0.2, body.level().random.nextDouble() * 3 - 1.5);
        body.changeDimension(player.serverLevel(), new ITeleporter() {
            @Override
            public PortalInfo getPortalInfo(Entity who, ServerLevel dest, Function<ServerLevel, PortalInfo> usual) {
                return new PortalInfo(to, Vec3.ZERO, who.getYRot(), who.getXRot());
            }

            @Override
            public boolean isVanilla() {
                return false;
            }
        });
    }

    @SubscribeEvent
    public static void onTheWay(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        boolean there = player.level().dimension() == PLACE;
        AttributeInstance gravity = player.getAttribute(ForgeMod.ENTITY_GRAVITY.get());
        if (gravity != null && there != (gravity.getModifier(LIGHT) != null)) { // everything weighs less up there
            if (there) {
                gravity.addTransientModifier(new AttributeModifier(LIGHT, "noirm little moon", -0.62, AttributeModifier.Operation.MULTIPLY_TOTAL));
            } else {
                gravity.removeModifier(LIGHT);
            }
        }
        Way way = WAYS.isEmpty() ? null : WAYS.get(player.getUUID());
        if (way == null) {
            if (there && player.getY() < MoonPlace.GROUND - 58) { // over the edge: it is the other way home
                begin(player, false, player.getUUID());
                WAYS.get(player.getUUID()).ticks = WAY - 12;
            }
            return;
        }
        way.ticks++;
        player.fallDistance = 0;
        if (way.up || there) {
            float t = way.ticks / (float) WAY;
            Vec3 to = way.up ? direction(way.to) : EARTH;
            player.setDeltaMovement(new Vec3(to.x * 0.4 * t, 0.12 + 1.5 * t * t, to.z * 0.4 * t));
            player.hurtMarked = true;
        }
        if (way.ticks >= WAY) {
            WAYS.remove(player.getUUID());
            if (way.up) {
                arrives(player, way.to);
            } else {
                home(player);
            }
        }
    }

    /** {@code player} stands on {@code owner}'s moon. */
    public static boolean arrives(ServerPlayer player, UUID owner) {
        KeptMoons all = of(player.server);
        Moon moon = all.moons.get(owner);
        ServerLevel there = player.server.getLevel(PLACE);
        if (moon == null || there == null) {
            return false;
        }
        BlockPos middle = middle(moon);
        if (!moon.laid()) { // the first time: there has to be ground
            MoonPlace place = LAYING.remove(owner);
            (place == null ? new MoonPlace(there, middle, owner.getLeastSignificantBits()) : place).all();
            all.moons.put(owner, new Moon(moon.owner(), moon.name(), moon.slot(), moon.day(), true));
        }
        if (player.level().dimension() != PLACE) {
            Vec3 left = new Vec3(player.getX(), player.serverLevel().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, player.getBlockX(), player.getBlockZ()), player.getZ());
            all.homes.put(player.getUUID(), new Home(player.level().dimension().location(), left, player.getYRot()));
        }
        all.setDirty();
        BlockPos at = MoonPlace.arrives(middle);
        player.setDeltaMovement(Vec3.ZERO);
        player.teleportTo(there, at.getX() + 0.5, at.getY() + 7, at.getZ() + 0.5, 0f, -14f);
        player.fallDistance = 0;
        if (player.getUUID().equals(owner) && !moon.laid()) {
            RinneClock.later(there, 60, () -> Rinnegan.tell(player, "message.noirm.rinnegan.moon.there"));
        }
        return true;
    }

    /** {@code player} comes down again where they left, out of the sky. */
    public static void home(ServerPlayer player) {
        Home home = of(player.server).homes.get(player.getUUID());
        ServerLevel level = home == null ? null : player.server.getLevel(ResourceKey.create(Registries.DIMENSION, home.level()));
        if (level == null) {
            level = player.server.overworld();
            home = new Home(level.dimension().location(), Vec3.atBottomCenterOf(level.getSharedSpawnPos()), 0f);
        }
        double y = Math.max(home.at().y, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(home.at().x), Mth.floor(home.at().z)));
        player.setDeltaMovement(Vec3.ZERO);
        player.teleportTo(level, home.at().x, y + 22, home.at().z, home.yaw(), 40f);
        player.fallDistance = 0;
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 150, 0, false, false, true));
        NoirmNetwork.sendToPlayer(player, new RinnePackets.Moons(of(player.server).all()));
    }

    /** The land up there is laid down while its owner is still on the way. */
    @SubscribeEvent
    public static void laysMoon(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || WAYS.isEmpty() && LAYING.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        KeptMoons all = of(server);
        for (Way way : WAYS.values()) {
            Moon moon = all.moons.get(way.to);
            ServerLevel there = server.getLevel(PLACE);
            if (way.up && moon != null && !moon.laid() && there != null) {
                LAYING.computeIfAbsent(way.to, id -> new MoonPlace(there, middle(moon), id.getLeastSignificantBits()));
            }
        }
        for (UUID owner : new ArrayList<>(LAYING.keySet())) {
            Moon moon = all.moons.get(owner);
            if (moon == null || LAYING.get(owner).step()) {
                LAYING.remove(owner);
                if (moon != null) {
                    all.moons.put(owner, new Moon(moon.owner(), moon.name(), moon.slot(), moon.day(), true));
                    all.setDirty();
                }
            }
        }
    }

    /** A night slept up there is a night down here too (another dimension's own beds never move the sun), unless somebody on the earth is still awake. */
    @SubscribeEvent
    public static void sleptOnTheMoon(net.minecraftforge.event.level.SleepFinishedTimeEvent event) {
        if (!(event.getLevel() instanceof ServerLevel there) || there.dimension() != PLACE) {
            return;
        }
        ServerLevel earth = there.getServer().overworld();
        if (earth.players().stream().allMatch(p -> p.isSpectator() || p.isSleepingLongEnough())) {
            long morning = earth.getDayTime() + 24000L;
            earth.setDayTime(morning - morning % 24000L);
            if (earth.isRaining()) {
                earth.setWeatherParameters(0, 0, false, false);
            }
        }
    }

    /** Nobody falls hard up there. */
    @SubscribeEvent
    public static void fallsLightly(LivingFallEvent event) {
        if (event.getEntity().level().dimension() == PLACE || event.getEntity() instanceof ServerPlayer player && WAYS.containsKey(player.getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void moonsStopped(ServerStoppedEvent event) {
        WAYS.clear();
        LAYING.clear();
    }

    // ---------------------------------------------------------------- saved

    static KeptMoons load(CompoundTag tag) {
        KeptMoons all = new KeptMoons();
        all.slots = tag.getInt("Slots");
        for (Tag t : tag.getList("Moons", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) t;
            UUID owner = one.getUUID("Owner");
            all.moons.put(owner, new Moon(owner, one.getString("Name"), one.getInt("Slot"), one.getLong("Day"), one.getBoolean("Laid")));
        }
        for (Tag t : tag.getList("Homes", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) t;
            ResourceLocation level = ResourceLocation.tryParse(one.getString("Level"));
            if (level != null) {
                all.homes.put(one.getUUID("Who"), new Home(level, new Vec3(one.getDouble("X"), one.getDouble("Y"), one.getDouble("Z")), one.getFloat("Yaw")));
            }
        }
        return all;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("Slots", slots);
        ListTag list = new ListTag();
        for (Moon moon : moons.values()) {
            CompoundTag one = new CompoundTag();
            one.putUUID("Owner", moon.owner());
            one.putString("Name", moon.name());
            one.putInt("Slot", moon.slot());
            one.putLong("Day", moon.day());
            one.putBoolean("Laid", moon.laid());
            list.add(one);
        }
        tag.put("Moons", list);
        ListTag back = new ListTag();
        homes.forEach((who, home) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("Who", who);
            one.putString("Level", home.level().toString());
            one.putDouble("X", home.at().x);
            one.putDouble("Y", home.at().y);
            one.putDouble("Z", home.at().z);
            one.putFloat("Yaw", home.yaw());
            back.add(one);
        });
        tag.put("Homes", back);
        return tag;
    }
}
