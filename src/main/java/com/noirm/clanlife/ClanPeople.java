package com.noirm.clanlife;

import com.noirm.entity.SparringNinja;
import com.noirm.living.Lineage;
import com.noirm.registry.NoirmEntities;
import com.noirm.world.Land;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The people of the great clans who have a part to play: the head in their hall, the captain at the desk, a child at home.
 * Everybody else in the quarters is an ordinary resident. They're our own people, named once for each village and
 * remembered with the ground they live on ({@link ClanGrounds}); one who dies stays dead for a while, then someone else of
 * the clan takes the place.
 */
@Mod.EventBusSubscriber(modid = com.noirm.Noirm.MOD_ID)
public final class ClanPeople {
    public static final String TAG = "NoirmClanPerson";
    private static final int NEAR = 72;
    private static final String[] NAMES = {"Kaname", "Renji", "Tetsuo", "Haruki", "Shiori", "Mikaze", "Daizen", "Akane", "Gorō", "Nozomi", "Sayuri", "Tōru", "Isamu", "Kiyomi", "Raiden", "Yūna"};

    /** One part: whose it is, where they stand, how strong they are, and whether they fight with what their clan is known for. */
    public enum Part {
        HEAD_UCHIHA(ClanGrounds.UCHIHA, "head", 95, 5), CAPTAIN(ClanGrounds.UCHIHA, "captain", 70, 3), CHILD_UCHIHA(ClanGrounds.UCHIHA, "home1", 12, 12),
        HEAD_HYUGA(ClanGrounds.HYUGA, "head", 100, 5), HEIR(ClanGrounds.HYUGA, "child", 12, 10), DOJO(ClanGrounds.HYUGA, "dojo", 80, 5),
        BRANCH(ClanGrounds.HYUGA, "branch0", 75, 7), ELDER(ClanGrounds.HYUGA, "pond", 60, 6);

        public final String clan, spot;
        public final float strength;
        public final int roams;

        Part(String clan, String spot, float strength, int roams) {
            this.clan = clan;
            this.spot = spot;
            this.strength = strength;
            this.roams = roams;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public boolean child() {
            return this == CHILD_UCHIHA || this == HEIR;
        }

        static Part of(String key) {
            for (Part p : values()) {
                if (p.key().equals(key)) {
                    return p;
                }
            }
            return null;
        }
    }

    /** What somebody does when spoken to. */
    @FunctionalInterface
    public interface Talk {
        void talk(ServerPlayer player, SparringNinja who, ClanGrounds.Grounds grounds);
    }

    private static final Map<String, Talk> TALKS = new HashMap<>();
    private static final Map<String, SparringNinja> BODIES = new HashMap<>();

    static {
        TALKS.put(Part.CAPTAIN.key(), Arrests::captain);
        TALKS.put(Part.HEAD_UCHIHA.key(), WarFanStory::head);
        TALKS.put(Part.HEAD_HYUGA.key(), HyugaPeople::head);
        TALKS.put(Part.DOJO.key(), HyugaPeople::dojo);
        TALKS.put(Part.BRANCH.key(), HyugaPeople::branch);
        TALKS.put(Part.HEIR.key(), HyugaPeople::heir);
        TALKS.put(Part.ELDER.key(), HyugaPeople::elder);
    }

    private ClanPeople() {}

    static void talks(Part part, Talk talk) {
        TALKS.put(part.key(), talk);
    }

    private static String key(BlockPos centre, String part) {
        return centre.asLong() + ":" + part;
    }

    /** {@code part} of {@code grounds} in the world right now, or null. */
    public static SparringNinja body(ClanGrounds.Grounds grounds, Part part) {
        SparringNinja n = BODIES.get(key(grounds.centre, part.key()));
        return n != null && n.isAlive() && !n.isRemoved() ? n : null;
    }

    public static Part partOf(net.minecraft.world.entity.Entity entity) {
        return entity instanceof SparringNinja n && n.getPersistentData().contains(TAG) ? Part.of(n.getPersistentData().getCompound(TAG).getString("Part")) : null;
    }

    /** The grounds {@code entity} belongs to, or null. */
    public static ClanGrounds.Grounds groundsOf(ServerLevel level, net.minecraft.world.entity.Entity entity) {
        CompoundTag tag = entity.getPersistentData().getCompound(TAG);
        for (ClanGrounds.Grounds g : ClanGrounds.of(level).all()) {
            if (g.centre.asLong() == tag.getLong("Centre") && g.clan.equals(tag.getString("Clan"))) {
                return g;
            }
        }
        return null;
    }

    public static Component nameOf(ClanGrounds.Grounds grounds, Part part) {
        int pick = Math.floorMod((int) (grounds.centre.asLong() * 31 ^ part.ordinal() * 7919L) + (grounds.has("new:" + part.key()) ? 5 : 0), NAMES.length);
        return Component.literal(NAMES[pick] + (grounds.clan.equals(ClanGrounds.UCHIHA) ? " Uchiha" : " Hyūga"));
    }

    // ================================================================ keeping them there

    @SubscribeEvent
    public static void clanPeopleTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player && player.tickCount % 40 == 13 && player.tickCount > 100) {
            around(player.serverLevel(), player.blockPosition());
            CagedSeal.remembers(player);
        }
    }

    /** Puts everyone who should be near {@code pos} in their place. */
    public static void around(ServerLevel level, BlockPos pos) {
        ClanGrounds all = ClanGrounds.of(level);
        long day = level.getDayTime() / 24000L;
        for (ClanGrounds.Grounds g : List.copyOf(all.all())) {
            if (g.gone() || !g.near(pos, NEAR)) {
                continue;
            }
            for (Part part : Part.values()) {
                BlockPos spot = g.spot(part.spot);
                if (!part.clan.equals(g.clan) || spot == null || body(g, part) != null || g.has("away:" + part.key()) || !level.isPositionEntityTicking(spot)) {
                    continue;
                }
                String dead = g.spots().keySet().stream().filter(s -> s.startsWith("dead:" + part.key())).findFirst().orElse(null);
                if (dead != null) {
                    if (day < g.spot(dead).getX() + 7L) {
                        continue;
                    }
                    all.put(g.clan, g.centre, dead, new BlockPos(-1000, 0, 0)); // the place is taken by someone else now
                    all.mark(g, "new:" + part.key());
                }
                spawn(level, g, part, spot);
            }
        }
    }

    static SparringNinja spawn(ServerLevel level, ClanGrounds.Grounds g, Part part, BlockPos spot) {
        SparringNinja n = make(level, g.clan, spot, part.strength, true);
        if (n == null) {
            return null;
        }
        n.makeResident(spot, part.roams);
        n.setChild(part.child());
        if (part.child()) { // a child's hair, no scars or eyepatches
            for (int i = 0; i < 24 && !young(n.outfit()); i++) {
                n.changeOutfit(com.noirm.entity.NinjaLook.random(g.clan, level.getRandom()));
            }
        }
        n.setCustomName(Component.translatable("clan.noirm.name." + part.key(), nameOf(g, part)));
        n.setCustomNameVisible(!part.child());
        if (part != Part.CAPTAIN) { // at home nobody wears a forehead protector, and a child carries no sword
            n.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.item.ItemStack.EMPTY);
        }
        if (part.child() || part.clan.equals(ClanGrounds.HYUGA)) {
            n.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, net.minecraft.world.item.ItemStack.EMPTY);
            n.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, net.minecraft.world.item.ItemStack.EMPTY);
        }
        CompoundTag tag = new CompoundTag();
        tag.putString("Part", part.key());
        tag.putString("Clan", g.clan);
        tag.putLong("Centre", g.centre.asLong());
        n.getPersistentData().put(TAG, tag);
        if (part == Part.BRANCH || part == Part.ELDER) {
            n.getPersistentData().putBoolean("NoirmSealed", part == Part.BRANCH && !g.has(CagedBird.OPENED));
        }
        BODIES.put(key(g.centre, part.key()), n);
        if (!level.addFreshEntity(n)) {
            BODIES.remove(key(g.centre, part.key()));
            return null;
        }
        return n;
    }

    /** A ninja of {@code clan} standing at {@code spot}, not in the world yet. */
    public static SparringNinja make(ServerLevel level, String clan, BlockPos spot, float strength) {
        return make(level, clan, spot, strength, false);
    }

    /** …{@code home}: one who lives there, dressed as their clan dresses and not as a wanderer. */
    private static SparringNinja make(ServerLevel level, String clan, BlockPos spot, float strength, boolean home) {
        SparringNinja n = NoirmEntities.SPARRING_NINJA.get().create(level);
        if (n == null) {
            return null;
        }
        n.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, level.getRandom().nextFloat() * 360f, 0f);
        n.setCombatStats(strength, strength);
        if (home) {
            n.makeResident(spot, 6);
        }
        n.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.EVENT, null, null);
        if (clan != null) {
            Lineage.clan(level.getServer(), clan).ifPresent(n::joinClan);
        }
        n.setHealth(n.getMaxHealth());
        return n;
    }

    private static boolean young(String look) {
        com.noirm.entity.NinjaLook.Features f = com.noirm.entity.NinjaLook.decode(look);
        return List.of("hime", "short", "messy", "bun", "braid", "bowl", "duck").contains(f.get("hair_style"))
                && f.get("accessory").equals("none") && f.or("beard", "none").equals("none") && !f.or("age", "adult").equals("older");
    }

    /** The nearest dry ground to {@code pos} with room to sit round a fire, or whatever the surface is there. */
    static BlockPos dry(ServerLevel level, BlockPos pos) {
        for (int r = 0; r <= 36; r += 3) {
            for (int i = 0; i < Math.max(1, r); i++) {
                double a = i * Math.PI * 2 / Math.max(1, r);
                BlockPos at = surface(level, pos.offset((int) (Math.cos(a) * r), 0, (int) (Math.sin(a) * r)));
                if (at == null || !level.getFluidState(at.below()).isEmpty() || !level.getFluidState(at).isEmpty()) {
                    continue;
                }
                boolean flat = true;
                for (int[] d : new int[][] {{3, 0}, {-3, 0}, {0, 3}, {0, -3}}) {
                    BlockPos side = surface(level, at.offset(d[0], 0, d[1]));
                    flat &= side != null && Math.abs(side.getY() - at.getY()) <= 1 && level.getFluidState(side.below()).isEmpty();
                }
                if (flat) {
                    return at;
                }
            }
        }
        return surface(level, pos);
    }

    /** Somewhere to stand on the surface near {@code pos}, or null while nobody has been there. */
    static BlockPos surface(ServerLevel level, BlockPos pos) {
        return Land.ready(level, pos) ? level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos) : null;
    }

    @SubscribeEvent
    public static void clanPersonJoins(EntityJoinLevelEvent event) {
        Part part = partOf(event.getEntity());
        if (part == null || event.getLevel().isClientSide() || !(event.getEntity() instanceof SparringNinja n)) {
            return;
        }
        String key = key(BlockPos.of(n.getPersistentData().getCompound(TAG).getLong("Centre")), part.key());
        SparringNinja there = BODIES.get(key);
        if (there != null && there != n && there.isAlive() && !there.isRemoved()) {
            event.setCanceled(true); // someone already stands there
        } else {
            BODIES.put(key, n);
        }
    }

    @SubscribeEvent
    public static void clanPersonLeaves(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide() && partOf(event.getEntity()) != null) {
            BODIES.values().removeIf(n -> n == event.getEntity());
        }
    }

    @SubscribeEvent
    public static void clanPersonDies(LivingDeathEvent event) {
        Part part = partOf(event.getEntity());
        if (part != null && event.getEntity().level() instanceof ServerLevel level) {
            ClanGrounds.Grounds g = groundsOf(level, event.getEntity());
            if (g != null) {
                ClanGrounds.of(level).put(g.clan, g.centre, "dead:" + part.key(), new BlockPos((int) (level.getDayTime() / 24000L), 0, 0));
            }
        }
    }

    // ================================================================ talking

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void talkToClan(PlayerInteractEvent.EntityInteract event) {
        Part part = partOf(event.getTarget());
        if (part == null) {
            return;
        }
        SparringNinja n = (SparringNinja) event.getTarget();
        if (n.isYielded() || event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player) || n.getTarget() == player) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        n.getLookControl().setLookAt(player);
        ClanGrounds.Grounds g = groundsOf(player.serverLevel(), n);
        Talk talk = TALKS.get(part.key());
        if (g == null) {
            return;
        }
        if (talk != null) {
            talk.talk(player, n, g);
        } else {
            say(player, n, "clan.noirm.talk." + part.key() + "." + player.getRandom().nextInt(3));
        }
    }

    /** For the command: goes to {@code part} of {@code g} and speaks to them. False when they aren't there. */
    public static boolean talkTo(ServerPlayer player, ClanGrounds.Grounds g, Part part) {
        SparringNinja n = body(g, part);
        if (n == null || !TALKS.containsKey(part.key())) {
            return false;
        }
        net.minecraft.world.phys.Vec3 before = n.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, n.yBodyRot).scale(1.6));
        if (player.distanceTo(n) > 5) {
            player.teleportTo(player.serverLevel(), before.x, n.getY(), before.z, n.yBodyRot + 180, 0);
        }
        n.getLookControl().setLookAt(player);
        TALKS.get(part.key()).talk(player, n, g);
        return true;
    }

    /** One line, said by {@code who} to {@code player}. */
    public static void say(ServerPlayer player, SparringNinja who, String key, Object... args) {
        player.sendSystemMessage(Component.translatable("clan.noirm.says", who.getDisplayName(), Component.translatable(key, args).withStyle(net.minecraft.ChatFormatting.WHITE))
                .withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    @SubscribeEvent
    public static void clanPeopleStopped(ServerStoppedEvent event) {
        BODIES.clear();
    }
}
