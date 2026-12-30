package com.senrigan.life;

import com.noirm.entity.SparringNinja;
import com.noirm.world.lands.Settlement;
import com.noirm.world.lands.SettlementRole;
import com.senrigan.Senrigan;
import com.senrigan.atlas.Atlas;
import com.senrigan.atlas.Names;
import com.senrigan.atlas.Wonder;
import com.senrigan.net.SenriganNet;
import com.senrigan.world.Ahead;
import com.senrigan.world.AtlasMap;
import com.senrigan.world.SenriganGenerator;
import com.senrigan.world.Spot;
import com.senrigan.world.Tile;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Where you are and what there is to find: a region tells you its name when you walk into it, a wonder when you first stand before
 * it, and people in towns (and old scrolls) talk of the wonders nobody has shown you yet.
 */
@Mod.EventBusSubscriber(modid = Senrigan.ID)
public final class Finds {
    /** Seconds in a region before it says its name, and before the same one says it again; how long between two rumours (ticks). */
    private static final int SURE = 3, AGAIN = 420, RUMOUR = 30000;
    private static final String KEY = "SenriganFound", HEARD = "SenriganHeard";

    private static final class Walk {
        long region = Long.MIN_VALUE, said = Long.MIN_VALUE;
        int since;
        final Map<Long, Integer> told = new HashMap<>();
    }

    private static final Map<UUID, Walk> WALKS = new HashMap<>();

    private Finds() {}

    @SubscribeEvent
    public static void walk(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || p.tickCount % 20 != 7 || !Ahead.ours(p.serverLevel())) {
            return;
        }
        AtlasMap map = SenriganGenerator.map(p.serverLevel().getChunkSource().randomState());
        int x = p.getBlockX(), z = p.getBlockZ();
        if (!map.ready(x, z)) {
            return;
        }
        Tile t = map.tileAt(x, z);
        Wonder at = null;
        for (Wonder w : t.plan.wonders) {
            if (Math.hypot(x - t.ox - w.x, z - t.oz - w.z) < w.radius * .8) {
                at = w;
            }
        }
        if (at != null && at.kind != Wonder.Kind.SCAR && p.getY() > at.y - 90) {
            found(p, t, at);
        }
        Walk walk = WALKS.computeIfAbsent(p.getUUID(), k -> new Walk());
        Spot s = map.column(x, z);
        long here = (long) t.atlas.tx << 40 ^ (long) t.atlas.tz << 16 ^ s.region;
        int now = p.server.getTickCount() / 20;
        if (here != walk.region) {
            walk.region = here;
            walk.since = 0;
        } else if (++walk.since == SURE && here != walk.said && at == null && s.far > 24 && !com.noirm.living.origin.Birthplace.onTheWay(p) && !p.isUnderWater()) {
            Integer told = walk.told.get(here);
            walk.said = here;
            if (told == null || now - told > AGAIN) {
                walk.told.put(here, now);
                SenriganNet.send(p, new SenriganNet.Place(s.terrain.name().toLowerCase(Locale.ROOT), Names.word(t.atlas, s.region), s.kind.id));
            }
        }
        if (p.tickCount % 600 < 20) {
            overhear(p, map, t);
        }
    }

    @SubscribeEvent
    public static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        WALKS.remove(event.getEntity().getUUID());
    }

    // ---------------------------------------------------------------- wonders

    private static CompoundTag kept(Player p) {
        CompoundTag all = p.getPersistentData(), tag = all.getCompound(Player.PERSISTED_NBT_TAG);
        all.put(Player.PERSISTED_NBT_TAG, tag);
        return tag;
    }

    private static String id(Tile t, Wonder w) {
        return t.atlas.tx + "," + t.atlas.tz + "," + t.plan.wonders.indexOf(w);
    }

    static boolean knows(Player p, Tile t, Wonder w) {
        return kept(p).getCompound(KEY).getBoolean(id(t, w));
    }

    private static void found(ServerPlayer p, Tile t, Wonder w) {
        if (knows(p, t, w)) {
            return;
        }
        CompoundTag tag = kept(p), list = tag.getCompound(KEY);
        list.putBoolean(id(t, w), true);
        tag.put(KEY, list);
        String name = w.kind.name().toLowerCase(Locale.ROOT);
        SenriganNet.send(p, new SenriganNet.Place("wonder." + name, -1, ""));
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.AMBIENT, .7f, .6f);
        int left = (int) t.plan.wonders.stream().filter(o -> o.kind != Wonder.Kind.SCAR && !knows(p, t, o)).count();
        p.giveExperiencePoints(60);
        p.sendSystemMessage(Component.translatable("senrigan.wonder.found", Component.translatable("senrigan.wonder." + name).withStyle(ChatFormatting.GOLD), left).withStyle(ChatFormatting.GRAY));
    }

    // ---------------------------------------------------------------- rumours

    /** What people say of the nearest wonder {@code p} hasn't seen (or, by chance, another one); null when there is nothing left to say. */
    static MutableComponent rumour(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        if (!Ahead.ours(level)) {
            return null;
        }
        Tile t = SenriganGenerator.map(level.getChunkSource().randomState()).tileAt(p.getBlockX(), p.getBlockZ());
        double x = p.getX() - t.ox, z = p.getZ() - t.oz;
        var list = t.plan.wonders.stream().filter(w -> w.kind != Wonder.Kind.SCAR && !knows(p, t, w))
                .sorted(java.util.Comparator.comparingDouble(w -> Math.hypot(w.x - x, w.z - z))).toList();
        if (list.isEmpty()) {
            return null;
        }
        Wonder w = list.get(p.getRandom().nextFloat() < .65f ? 0 : p.getRandom().nextInt(list.size()));
        double dx = w.x - x, dz = w.z - z, far = Math.hypot(dx, dz);
        int way = Math.floorMod((int) Math.round(Math.atan2(dx, -dz) / (Math.PI / 4)), 8);
        String walk = far < 900 ? "near" : far < 3000 ? "hours" : far < 7000 ? "day" : "days";
        return Component.translatable("senrigan.rumour." + w.kind.name().toLowerCase(Locale.ROOT) + "." + p.getRandom().nextInt(2),
                Component.translatable("senrigan.way." + way), Component.translatable("senrigan.walk." + walk));
    }

    private static void overhear(ServerPlayer p, AtlasMap map, Tile t) {
        CompoundTag tag = kept(p);
        long now = p.serverLevel().getGameTime();
        if (tag.contains(HEARD) && now - tag.getLong(HEARD) < RUMOUR) {
            return;
        }
        boolean town = false;
        for (Settlement s : t.plan.places) {
            town |= s.role() != SettlementRole.OUTPOST && s.distanceTo(p.getX(), p.getZ()) < (s.role() == SettlementRole.CAPITAL ? 130 : 60);
        }
        if (!town) {
            return;
        }
        LivingEntity who = p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(12, 5, 12),
                e -> (e instanceof AbstractVillager || e instanceof SparringNinja n && n.getTarget() == null) && e.isAlive() && e.hasLineOfSight(p))
                .stream().min(java.util.Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
        MutableComponent line = who == null ? null : rumour(p);
        if (line == null) {
            return;
        }
        tag.putLong(HEARD, now);
        if (who instanceof net.minecraft.world.entity.Mob m) {
            m.getLookControl().setLookAt(p, 40, 40);
        }
        p.sendSystemMessage(Component.translatable("senrigan.rumour.says", who.getDisplayName(), line.withStyle(ChatFormatting.ITALIC)).withStyle(ChatFormatting.GRAY));
    }

    /** Where the water of the river (or of the Turning Sea) carries you at a spot, or null. */
    static float[] current(AtlasMap map, double x, double z) {
        Spot s = map.column((int) Math.floor(x), (int) Math.floor(z));
        Tile t = map.tileAt((int) x, (int) z);
        for (Wonder w : t.plan.wonders) {
            double dx = x - t.ox - w.x, dz = z - t.oz - w.z, d = Math.hypot(dx, dz);
            if (w.kind == Wonder.Kind.SPIRAL && d < w.radius && d > 4) {
                double k = .05 * Atlas.smooth((w.radius - d) / (w.radius * .7));
                return new float[] {(float) ((-dz * .9 - dx * .35) / d * k), (float) ((dx * .9 - dz * .35) / d * k)};
            }
        }
        if (!s.on(com.senrigan.atlas.Ground.RIVER) || !s.wet()) {
            return null;
        }
        double len = Math.hypot(s.flowX, s.flowZ);
        return len < 1e-3 ? null : new float[] {(float) (s.flowX / len * .011), (float) (s.flowZ / len * .011)};
    }

    @SubscribeEvent
    public static void boat(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer p && p.tickCount % 8 == 0
                && p.getVehicle() instanceof net.minecraft.world.entity.vehicle.Boat boat && Ahead.ours(p.serverLevel())) {
            float[] c = current(SenriganGenerator.map(p.serverLevel().getChunkSource().randomState()), boat.getX(), boat.getZ());
            SenriganNet.send(p, c == null ? new SenriganNet.Current(0, 0) : new SenriganNet.Current(c[0], c[1]));
        }
    }

    /** The hole in the Turning Sea stays a hole. */
    @SubscribeEvent
    public static void source(net.minecraftforge.event.level.BlockEvent.CreateFluidSourceEvent event) {
        if (event.getLevel() instanceof ServerLevel level && Ahead.ours(level)) {
            AtlasMap map = SenriganGenerator.map(level.getChunkSource().randomState());
            int x = event.getPos().getX(), z = event.getPos().getZ();
            if (map.ready(x, z)) {
                Tile t = map.tileAt(x, z);
                for (Wonder w : t.plan.wonders) {
                    if (w.kind == Wonder.Kind.SPIRAL && Math.hypot(x - t.ox - w.x, z - t.oz - w.z) < w.radius) {
                        event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
                    }
                }
            }
        }
    }
}
