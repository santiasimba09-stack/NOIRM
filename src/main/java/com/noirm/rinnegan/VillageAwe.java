package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.SparringNinja;
import com.noirm.gametest.TestWorld;
import com.noirm.world.Land;
import com.noirm.world.village.BuiltVillages;
import com.noirm.world.village.VillageAtmosphere;
import com.noirm.world.village.VillageKind;
import com.noirm.world.village.VillagePalette;
import com.noirm.world.village.VillagePiece;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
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
 * What a village does when somebody comes with open rings. All of them stare ({@code dojutsu/EyeFear}); one in three shuts its gates
 * before you reach them, one in three has a few people who kneel and bring you things, and the rest hold their breath until you are gone.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class VillageAwe {
    public enum Mood { SHUTS, PRAYS, STARES }

    /** How far off they see you coming, how far away you must be before they open again, and how long that takes (ticks). */
    private static final double SEEN = 62, GONE = 96;
    private static final int OPENS = 240;
    /** How many kneel, how near you must be for it, and how long each prayer lasts. */
    private static final int MOST = 5;
    private static final double HEARS = 20;
    static final int PRAYER = 160;

    public record Village(BlockPos centre, int wall, VillagePalette palette) {}

    /** One gateway: the middle of its sill, which way its leaves run, how wide (to each side) and how high it is. */
    public record Gate(BlockPos middle, boolean alongX, int half, int high) {}

    private static final class Praying {
        final UUID to;
        final long until;

        Praying(UUID to, long until) {
            this.to = to;
            this.until = until;
        }
    }

    private static final Map<LivingEntity, Praying> KNEEL = Rinnegan.bodies();
    private static final Map<BlockPos, Long> SHUT = new HashMap<>();
    private static long lastSeen;

    private VillageAwe() {}

    /** How the village at {@code centre} takes it: always the same way. */
    public static Mood mood(BlockPos centre) {
        return Mood.values()[(int) Math.floorMod(centre.asLong() * 0x9E3779B97F4A7C15L >>> 40, 3L)];
    }

    /** The title of whoever leads the village {@code player} is in or near, as a translation key ("" none). */
    static String home(ServerPlayer player) {
        for (int i = 0; i < 9; i++) {
            Village village = at(player.serverLevel(), player.blockPosition().offset((i % 3 - 1) * 60, 0, (i / 3 - 1) * 60));
            if (village != null) {
                return village.palette().kageTitle;
            }
        }
        return "";
    }

    public static Village at(ServerLevel level, BlockPos pos) {
        if (!Land.ready(level, pos)) {
            return null;
        }
        BuiltVillages.Entry built = BuiltVillages.of(level).at(pos);
        if (built != null) {
            int wall = built.radius();
            for (VillageKind kind : VillageKind.values()) {
                wall = kind.radius == built.radius() ? kind.wall : wall;
            }
            return new Village(built.centre(), wall, built.palette());
        }
        var start = VillageAtmosphere.startAt(level, pos);
        if (start.isValid()) {
            for (var piece : start.getPieces()) {
                if (piece instanceof VillagePiece village) {
                    return new Village(village.origin(), village.kind().wall, village.palette());
                }
            }
        }
        return null;
    }

    @SubscribeEvent
    public static void aweTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 20 != 13 || player.level().dimension() != Level.OVERWORLD
                || !Rinnegan.isOpen(player) || player.isSpectator()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        Village village = null;
        Vec3 way = player.getLookAngle().multiply(1, 0, 1).normalize();
        for (int far = 0; far <= 56 && village == null; far += 14) {
            village = at(level, BlockPos.containing(player.position().add(way.scale(far))));
        }
        if (village != null) {
            seen(level, player, village, mood(village.centre()));
        }
    }

    /** {@code player} is near {@code village}, and everybody there knows it. */
    static void seen(ServerLevel level, ServerPlayer player, Village village, Mood mood) {
        double off = Math.sqrt(player.distanceToSqr(village.centre().getX(), player.getY(), village.centre().getZ()));
        if (RinneReckoning.seen(level, player, village, off)) {
            return; // somebody stands in your way already
        }
        if (mood == Mood.SHUTS && NoirmConfig.RINNE_GATES.get()) {
            lastSeen = level.getGameTime();
            if (off > village.wall() + 7 && !SHUT.containsKey(village.centre())) { // (never with you inside)
                List<Gate> gates = gates(level, village);
                gates.removeIf(g -> Math.sqrt(player.distanceToSqr(Vec3.atCenterOf(g.middle()))) > SEEN + 60);
                if (gates.stream().anyMatch(g -> player.distanceToSqr(Vec3.atCenterOf(g.middle())) < SEEN * SEEN)) {
                    SHUT.put(village.centre(), level.getGameTime());
                    gates.forEach(g -> shut(level, g, village.palette().gateDoor().defaultBlockState()));
                    player.sendSystemMessage(Component.translatable("village.noirm.rings.shut").withStyle(ChatFormatting.GRAY));
                }
            }
        } else if (mood == Mood.PRAYS && off < village.wall()) {
            pray(level, player, village);
        }
    }

    // ---------------------------------------------------------------- the gates

    /** The gateways in the wall of {@code village}, where the world is loaded: a gap with something solid on both sides and a roof over it. */
    public static List<Gate> gates(ServerLevel level, Village village) {
        List<Gate> all = new ArrayList<>();
        BlockPos c = village.centre();
        for (int side = 0; side < 4; side++) {
            boolean alongX = side < 2; // the wall runs along x in the south and the north
            int sign = side % 2 == 0 ? 1 : -1;
            search:
            for (int across = 0; across <= 80; across++) {
                int o = (across + 1) / 2 * (across % 2 == 0 ? 1 : -1);
                double run = Math.sqrt(Math.max(0, (double) village.wall() * village.wall() - (double) o * o));
                for (int deep = 2; deep >= -6; deep--) {
                    int d = sign * ((int) Math.round(run) + deep);
                    BlockPos at = alongX ? c.offset(o, 0, d) : c.offset(d, 0, o);
                    if (!Land.ready(level, at)) {
                        continue;
                    }
                    Gate gate = gate(level, at, alongX);
                    if (gate != null) {
                        all.add(gate);
                        break search;
                    }
                }
            }
        }
        return all;
    }

    private static BlockPos step(BlockPos at, boolean alongX, int k) {
        return alongX ? at.offset(k, 0, 0) : at.offset(0, 0, k);
    }

    private static boolean open(ServerLevel level, BlockPos at) {
        return level.getBlockState(at).getCollisionShape(level, at).isEmpty() && level.getFluidState(at).isEmpty();
    }

    private static Gate gate(ServerLevel level, BlockPos at, boolean alongX) {
        BlockPos sill = null;
        for (int dy = 3; dy >= -3 && sill == null; dy--) {
            BlockPos p = at.above(dy);
            sill = open(level, p) && open(level, p.above()) && !open(level, p.below()) ? p : null;
        }
        if (sill == null) {
            return null;
        }
        int[] reach = new int[2];
        for (int s = 0; s < 2; s++) {
            for (int k = 1; k <= 7 && reach[s] == 0; k++) {
                BlockPos p = step(sill, alongX, s == 0 ? k : -k).above();
                if (!open(level, p)) {
                    reach[s] = !open(level, p.above()) && !open(level, p.above(2)) ? k : -1;
                }
            }
        }
        if (reach[0] < 3 || reach[0] != reach[1]) {
            return null;
        }
        int high = 0;
        while (high < 14 && open(level, sill.above(high))) {
            high++;
        }
        return high >= 3 && high < 14 ? new Gate(sill, alongX, reach[0] - 1, high) : null;
    }

    /** Both leaves come in from the sides, and meet with a blow. */
    public static void shut(ServerLevel level, Gate gate, BlockState door) {
        RinneWorld world = RinneWorld.of(level.getServer());
        Vec3 middle = Vec3.atBottomCenterOf(gate.middle());
        level.playSound(null, middle.x, middle.y, middle.z, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 4f, 0.7f);
        for (int k = gate.half(); k >= 0; k--) {
            int at = k;
            RinneClock.later(level, 12 + (gate.half() - k) * 6, () -> {
                for (int s = -1; s <= 1; s += 2) {
                    BlockPos foot = step(gate.middle(), gate.alongX(), at * s);
                    int high = gate.high(); // (a sign over the middle hangs lower than the roof beside it)
                    while (high < gate.high() + 14 && open(level, foot.above(high))) {
                        high++;
                    }
                    high = high == gate.high() + 14 ? gate.high() : high;
                    for (int y = 0; y < high; y++) {
                        BlockPos p = foot.above(y);
                        if (open(level, p) && level.getEntitiesOfClass(LivingEntity.class, new AABB(p)).isEmpty()) {
                            level.setBlock(p, door, Block.UPDATE_ALL);
                            world.shut.add(p.immutable());
                        }
                    }
                }
                world.setDirty();
                level.playSound(null, middle.x, middle.y + 1, middle.z, at == 0 ? SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR : SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 2.5f, at == 0 ? 0.5f : 0.55f);
                if (at == 0) {
                    com.noirm.vfx.Vfx.quake(level, middle, 0.35f, 26);
                    level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, middle.x, middle.y + 0.3, middle.z, 14, 2, 0.2, 2, 0.01);
                }
            });
        }
    }

    /** Nobody with rings is near any more: every leaf swings back. */
    public static void openAll(ServerLevel level) {
        RinneWorld world = RinneWorld.of(level.getServer());
        boolean any = false;
        for (BlockPos p : List.copyOf(world.shut)) {
            if (Land.ready(level, p)) {
                if (isDoor(level.getBlockState(p))) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    if (!any) {
                        level.playSound(null, p, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, 2.5f, 0.5f);
                    }
                    any = true;
                }
                world.shut.remove(p);
            }
        }
        world.setDirty();
        SHUT.clear();
    }

    private static boolean isDoor(BlockState state) {
        for (VillagePalette palette : VillagePalette.values()) {
            if (state.is(palette.gateDoor())) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void gatesTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 40 != 21) {
            return;
        }
        if (!TestWorld.isTestServer(level.getServer()) && level.getGameTime() - lastSeen > OPENS && !level.players().isEmpty() && !RinneWorld.of(level.getServer()).shut.isEmpty()) {
            BlockPos one = RinneWorld.of(level.getServer()).shut.iterator().next();
            if (level.players().stream().noneMatch(p -> Rinnegan.isOpen(p) && p.distanceToSqr(Vec3.atCenterOf(one)) < GONE * GONE)) {
                openAll(level);
            }
        }
    }

    // ---------------------------------------------------------------- those who pray

    private static void pray(ServerLevel level, ServerPlayer player, Village village) {
        if (player.getDeltaMovement().horizontalDistanceSqr() > 0.02) {
            return; // they wait until you stand still
        }
        long now = level.getGameTime();
        List<SparringNinja> near = level.getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(HEARS, 6, HEARS), n -> n.isResident() && n.isAlive() && !n.isYielded()
                && n.getTarget() == null && !n.isNoAi() && !n.isPassenger() && !RinneNpcs.has(n));
        long there = near.stream().filter(KNEEL::containsKey).count();
        for (SparringNinja one : near) {
            if (there >= MOST) {
                break;
            }
            if (KNEEL.containsKey(one) || Math.floorMod(one.getUUID().hashCode(), 2) != 0) {
                continue; // (not all of them do)
            }
            KNEEL.put(one, new Praying(player.getUUID(), now + 1200));
            there++;
        }
        if (there > 0) {
            gift(level, player, village, near.stream().filter(KNEEL::containsKey).findFirst().orElse(null));
        }
    }

    /** Once a day one of them puts something down in front of you. */
    private static void gift(ServerLevel level, ServerPlayer player, Village village, SparringNinja from) {
        RinneWorld world = RinneWorld.of(level.getServer());
        long day = Rinnegan.day(level);
        if (from == null || from.distanceTo(player) > 9 || world.gave.getOrDefault(player.getUUID(), -1L) == day) {
            return;
        }
        world.gave.put(player.getUUID(), day);
        world.setDirty();
        ItemStack[] things = {new ItemStack(Items.GOLDEN_APPLE), new ItemStack(Items.GOLD_INGOT, 3), new ItemStack(Items.EXPERIENCE_BOTTLE, 5), new ItemStack(Items.AMETHYST_SHARD, 4), new ItemStack(Items.CAKE), new ItemStack(Items.WHITE_CANDLE, 6)};
        Vec3 at = from.position().add(player.position().subtract(from.position()).normalize().scale(0.9));
        ItemEntity thing = new ItemEntity(level, at.x, at.y + 0.3, at.z, things[level.random.nextInt(things.length)]);
        thing.setDeltaMovement(Vec3.ZERO);
        level.addFreshEntity(thing);
        player.sendSystemMessage(Component.translatable("villager.noirm.says", from.getDisplayName(), Component.translatable("village.noirm.rings.pray." + level.random.nextInt(4))).withStyle(ChatFormatting.LIGHT_PURPLE));
        RinneClock.later(level, 90, () -> {
            if (from.isAlive() && player.isAlive() && from.distanceTo(player) < 16) { // and they tell you what they have heard
                player.sendSystemMessage(Component.translatable("villager.noirm.says", from.getDisplayName(), RinneGossip.rumour(player)).withStyle(ChatFormatting.LIGHT_PURPLE));
            }
        });
        RinneShrine.grows(level, village, player);
    }

    /** They come, stop a few steps away, and go down on their knees. */
    @SubscribeEvent
    public static void prayTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || KNEEL.isEmpty()) {
            return;
        }
        List<LivingEntity> up = new ArrayList<>();
        KNEEL.forEach((body, praying) -> {
            SparringNinja ninja = (SparringNinja) body;
            ServerPlayer to = event.getServer().getPlayerList().getPlayer(praying.to);
            if (!ninja.isAlive() || ninja.isRemoved() || to == null || to.level() != ninja.level() || ninja.level().getGameTime() > praying.until || to.distanceTo(ninja) > HEARS + 6
                    || !Rinnegan.isOpen(to) || ninja.getTarget() != null) {
                up.add(ninja);
                return;
            }
            double far = ninja.distanceTo(to), own = 4.2 + Math.floorMod(ninja.getId(), 3) * 1.1;
            if (far > own + 1.2) {
                if (ninja.tickCount % 10 == 0) {
                    Vec3 side = ninja.position().subtract(to.position()).multiply(1, 0, 1).normalize().scale(own);
                    ninja.getNavigation().moveTo(to.getX() + side.x, to.getY(), to.getZ() + side.z, 0.8);
                }
                return;
            }
            ninja.getNavigation().stop();
            ninja.setDeltaMovement(0, Math.min(0, ninja.getDeltaMovement().y), 0);
            RinneTeachers.look(ninja, to);
            if (Math.floorMod(ninja.tickCount + ninja.getId() * 13, PRAYER) == 0 || !ninja.getPersistentData().getBoolean("NoirmPrays")) {
                ninja.getPersistentData().putBoolean("NoirmPrays", true);
                RinneArts.pose(ninja, "pray", PRAYER);
            }
        });
        for (LivingEntity one : up) {
            KNEEL.remove(one);
            if (one.getPersistentData().getBoolean("NoirmPrays")) {
                one.getPersistentData().remove("NoirmPrays");
                RinneArts.pose(one, "rest", 8);
            }
        }
    }

    @SubscribeEvent
    public static void aweStopped(ServerStoppedEvent event) {
        SHUT.clear();
        KNEEL.clear();
    }
}
