package com.noirm.wear;

import com.noirm.Noirm;
import com.noirm.combat.CombatEffects;
import com.noirm.combat.CombatStates;
import com.noirm.entity.SparringNinja;
import com.noirm.gear.ClanOutfits;
import com.noirm.gear.NoirmGear;
import com.noirm.mission.PlayerRank;
import com.noirm.registry.NoirmEntities;
import com.noirm.rinnegan.VillageAwe;
import com.noirm.vfx.Vfx;
import com.noirm.world.village.VillagePalette;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A new rank's uniform doesn't fall into your bag: a ninja of the village comes running, bows, hands it over with a word, and is gone (the
 * owner, 2026-12-30). What is on its way is kept with the player, so nothing is lost if they leave, die or fight in the meantime.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class UniformBringer {
    private static final String WAITS = "NoirmUniform", TAG = "NoirmUniformBringer";
    /** Ticks after the promotion before anybody comes; after this long with no place to stand, it is simply given. */
    private static final int SOON = 60, GIVE_UP = 900;
    private static final double NEAR = 2.5;

    private static final class Scene {
        final SparringNinja who;
        final PlayerRank rank;
        final List<ItemStack> things;
        int age, there = -1;

        Scene(SparringNinja who, PlayerRank rank, List<ItemStack> things) {
            this.who = who;
            this.rank = rank;
            this.things = things;
        }
    }

    private static final Map<UUID, Scene> NOW = new HashMap<>();

    private UniformBringer() {}

    /** What a village gives somebody of this rank. */
    public static List<ItemStack> uniform(PlayerRank rank, VillagePalette village) {
        List<ItemStack> out = new ArrayList<>();
        switch (rank) {
            case GENIN -> {
                var band = ClanOutfits.villageHeadband(village);
                out.add(new ItemStack(band != null ? band : NoirmGear.FOREHEAD_PROTECTOR_NAVY.get()));
            }
            case CHUNIN -> {
                out.add(new ItemStack(ClanOutfits.villageVest(village)));
                out.add(com.noirm.gear.StartingClothes.read("shirt_neck"));
                out.add(com.noirm.gear.StartingClothes.read("pants_ninja"));
            }
            case JONIN -> out.add(new ItemStack(NoirmGear.JONIN_VEST.get()));
            case ANBU -> {
                out.add(new ItemStack(NoirmGear.ANBU_MASK.get()));
                out.add(new ItemStack(NoirmGear.ANBU_UNIFORM.get()));
                out.add(new ItemStack(NoirmGear.ANBU_PANTS.get()));
            }
            case KAGE_CANDIDATE -> {
                out.add(new ItemStack(ClanOutfits.kageHat(village)));
                out.add(new ItemStack(NoirmGear.KAGE_ROBE.get()));
                out.add(new ItemStack(NoirmGear.KAGE_ROBE_HEM.get()));
            }
            default -> { }
        }
        out.removeIf(ItemStack::isEmpty);
        return out;
    }

    /** {@code player} was promoted: their uniform is on its way (nobody travels to a player who isn't really there). */
    public static void send(Player player, PlayerRank rank) {
        VillagePalette village = village(player);
        if (!(player instanceof ServerPlayer sp) || player instanceof FakePlayer || sp.connection == null || !sp.server.getPlayerList().getPlayers().contains(sp)) {
            hand(player, uniform(rank, village));
            return;
        }
        CompoundTag waits = waiting(player);
        waits.putString(rank.key(), village.name());
        waits.putInt("Age", 0);
        keep(player, waits);
    }

    private static VillagePalette village(Player player) {
        if (player.level() instanceof ServerLevel level) {
            VillageAwe.Village here = VillageAwe.at(level, player.blockPosition());
            if (here != null) {
                return here.palette();
            }
            return VillagePalette.valueOf(Folk.styleOf(level, player.blockPosition()).toUpperCase(java.util.Locale.ROOT));
        }
        return VillagePalette.LEAF;
    }

    private static CompoundTag waiting(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(WAITS);
    }

    private static void keep(Player player, CompoundTag waits) {
        CompoundTag all = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (waits.getAllKeys().stream().allMatch("Age"::equals)) {
            all.remove(WAITS);
        } else {
            all.put(WAITS, waits);
        }
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, all);
    }

    private static void hand(Player player, List<ItemStack> things) {
        for (ItemStack thing : things) {
            Component name = thing.getHoverName();
            if (!player.getInventory().add(thing)) {
                player.drop(thing, false);
            }
            player.sendSystemMessage(Component.translatable("rank.noirm.gift", name).withStyle(ChatFormatting.GRAY));
        }
    }

    private static PlayerRank next(CompoundTag waits) {
        for (PlayerRank rank : PlayerRank.values()) {
            if (waits.contains(rank.key())) {
                return rank;
            }
        }
        return null;
    }

    @SubscribeEvent
    public static void uniformComes(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        Scene scene = NOW.get(player.getUUID());
        if (scene != null) {
            play(player, scene);
            return;
        }
        if (player.tickCount % 20 != 11 || !player.isAlive() || player.isSpectator() || !player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).contains(WAITS)) {
            return;
        }
        CompoundTag waits = waiting(player);
        PlayerRank rank = next(waits);
        var state = CombatStates.getIfPresent(player);
        if (rank == null || player.hurtTime > 0 || player.isSleeping() || state != null && state.isCombatMode()) {
            return; // not now
        }
        int age = waits.getInt("Age") + 20;
        waits.putInt("Age", age);
        VillagePalette village = VillagePalette.valueOf(waits.getString(rank.key()));
        if (age >= SOON) {
            Vec3 at = place(player, 9, 15);
            SparringNinja who = at == null ? null : make(player.serverLevel(), at, village);
            if (who != null) {
                NOW.put(player.getUUID(), new Scene(who, rank, uniform(rank, village)));
            } else if (age > GIVE_UP) {
                hand(player, uniform(rank, village));
                waits.remove(rank.key());
            }
        }
        keep(player, waits);
    }

    private static SparringNinja make(ServerLevel level, Vec3 at, VillagePalette village) {
        SparringNinja n = NoirmEntities.SPARRING_NINJA.get().create(level);
        if (n == null) {
            return null;
        }
        n.moveTo(at.x, at.y, at.z, 0, 0);
        n.setCombatStats(120, 60);
        n.makeResident(BlockPos.containing(at), 60);
        n.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(at)), MobSpawnType.EVENT, null, null);
        ClanOutfits.dressResident(n, "GUARD", village, n.getRandom());
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            n.setDropChance(slot, 0f);
        }
        n.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        n.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        n.setCustomName(Component.translatable("uniform.noirm.bringer"));
        n.setInvulnerable(true);
        n.getPersistentData().putBoolean(TAG, true);
        if (!level.addFreshEntity(n)) {
            return null;
        }
        puff(n);
        return n;
    }

    private static void puff(SparringNinja n) {
        Vfx.burst(n.level(), Vfx.smoke(0xD9D6CC, 0.8f, 22), n.position().add(0, 0.9, 0), 26, 0.5, 0.05);
        n.level().playSound(null, n.getX(), n.getY(), n.getZ(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.NEUTRAL, 0.5f, 1.5f);
    }

    /** One tick of the visit. */
    private static void play(ServerPlayer player, Scene s) {
        SparringNinja n = s.who;
        s.age++;
        if (n.isRemoved() || !n.isAlive() || n.level() != player.level() || !player.isAlive() || player.hasDisconnected()) {
            if (!n.isRemoved()) {
                n.discard();
            }
            NOW.remove(player.getUUID()); // what they brought still waits with the player: somebody else will come
            return;
        }
        n.setTarget(null);
        n.getLookControl().setLookAt(player, 60, 40);
        if (s.there < 0) {
            if (n.distanceTo(player) < NEAR) {
                s.there = 0;
                n.getNavigation().stop();
            } else if (s.age > 140) { // the way is barred: one step through the smoke
                Vec3 at = place(player, 1.6, 2.4);
                if (at != null) {
                    puff(n);
                    n.teleportTo(at.x, at.y, at.z);
                    puff(n);
                }
                s.there = 0;
            } else if (s.age % 6 == 1) {
                n.getNavigation().moveTo(player, 1.15);
            }
            return;
        }
        n.getNavigation().stop();
        Vec3 to = player.position().subtract(n.position());
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
        n.setYRot(yaw);
        n.setYBodyRot(yaw);
        String rank = s.rank.key();
        switch (s.there++) {
            case 4 -> CombatEffects.play(n, Noirm.id("rinne_bow"), 38);
            case 24 -> Uniforms.says(player, n, Component.translatable("uniform.noirm.hello." + n.getRandom().nextInt(3), com.noirm.creator.NinjaNames.of(player)).withStyle(ChatFormatting.WHITE));
            case 50 -> n.setItemSlot(EquipmentSlot.MAINHAND, s.things.get(0).copy());
            case 66 -> CombatEffects.play(n, Noirm.id("rinne_give"), 28);
            case 80 -> {
                n.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                CompoundTag waits = waiting(player);
                waits.remove(rank);
                waits.putInt("Age", 0);
                keep(player, waits);
                hand(player, s.things);
                player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.PLAYERS, 1f, 1f);
            }
            case 100 -> Uniforms.says(player, n, Component.translatable("uniform.noirm.word." + rank).withStyle(ChatFormatting.WHITE));
            case 150 -> CombatEffects.play(n, Noirm.id("rinne_bow"), 30);
            case 182 -> {
                puff(n);
                n.discard();
                NOW.remove(player.getUUID());
            }
            default -> { }
        }
    }

    /** Ground to stand on about level with {@code player}, in front of them if it can be. */
    private static Vec3 place(ServerPlayer player, double near, double far) {
        ServerLevel level = player.serverLevel();
        for (int i = 0; i < 40; i++) {
            double yaw = Math.toRadians(player.getYRot() + (level.random.nextDouble() * 2 - 1) * (30 + i * 4));
            double r = near + level.random.nextDouble() * (far - near);
            Vec3 at = player.position().add(-Math.sin(yaw) * r, 0, Math.cos(yaw) * r);
            for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3}) {
                BlockPos p = BlockPos.containing(at).above(dy);
                if (level.isPositionEntityTicking(p) && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP) && level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                        && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty() && level.getFluidState(p).isEmpty()) {
                    return new Vec3(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
                }
            }
        }
        return null;
    }

    private static boolean brings(net.minecraft.world.entity.Entity e) {
        return e instanceof SparringNinja && e.getPersistentData().getBoolean(TAG);
    }

    /** They came for a word, not a fight. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void uniformBringerStruck(LivingAttackEvent event) {
        if (brings(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** One left over from before the world was closed is gone. */
    @SubscribeEvent
    public static void uniformBringerBack(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && !event.getLevel().isClientSide() && brings(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void uniformStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        NOW.clear();
    }
}
