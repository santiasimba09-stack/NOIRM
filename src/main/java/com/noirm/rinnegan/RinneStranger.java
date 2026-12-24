package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.SparringNinja;
import com.noirm.gametest.TestWorld;
import com.noirm.player.ShinobiCapability;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/**
 * Somebody walks past with six others who don't breathe (the owner: "at any time, but extremely rare"). They want nothing. Asked, they
 * answer once; struck, they turn round; left alone, they walk on until the land has them.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneStranger {
    private static final int FAR = 46, STAYS = 5200;
    /** In their own data: when they came, where they walk to, whether they have spoken. */
    private static final String SINCE = "NoirmStrangerSince", TO = "NoirmStrangerTo", SPOKE = "NoirmStrangerSpoke";
    private static SparringNinja now;

    private RinneStranger() {}

    @SubscribeEvent
    public static void strangerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().getTickCount() % 20 != 7) {
            return;
        }
        ServerLevel level = event.getServer().overworld();
        if (now != null && (now.isRemoved() || !now.isAlive())) {
            now = null;
        }
        if (now != null) {
            walk((ServerLevel) now.level(), now);
        }
        if (TestWorld.isTestServer(event.getServer()) || level.players().isEmpty()) {
            return;
        }
        RinneWorld world = RinneWorld.of(event.getServer());
        long day = Rinnegan.day(level);
        if (day != world.day) {
            world.day = day;
            world.comes = level.random.nextFloat() * 100 < NoirmConfig.RINNE_STRANGER.get() ? level.getGameTime() + 200 + level.random.nextInt(20000) : -1;
            world.setDirty();
        }
        if (world.comes >= 0 && level.getGameTime() >= world.comes && now == null) {
            List<ServerPlayer> out = level.players().stream().filter(p -> !p.isSpectator() && !p.isCreative() && level.canSeeSky(p.blockPosition().above())).toList();
            if (!out.isEmpty()) {
                ServerPlayer player = out.get(level.random.nextInt(out.size()));
                Vec3 way = Vec3.directionFromRotation(0, player.getYRot() - 50 + level.random.nextInt(101));
                BlockPos at = ground(level, player.position().add(way.scale(FAR)));
                if (at != null && comes(level, at, player) != null) {
                    world.comes = -1;
                    world.setDirty();
                }
            }
        }
    }

    private static BlockPos ground(ServerLevel level, Vec3 at) {
        BlockPos pos = BlockPos.containing(at);
        if (!level.isPositionEntityTicking(pos)) {
            return null;
        }
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos);
        return level.getFluidState(top.below()).isEmpty() ? top : null;
    }

    /** They come out of nowhere at {@code at}, and walk past {@code past} (or straight on). */
    static SparringNinja comes(ServerLevel level, BlockPos at, ServerPlayer past) {
        SparringNinja ninja = com.noirm.clanlife.ClanPeople.make(level, null, at, 230);
        if (ninja == null) {
            return null;
        }
        ninja.changeOutfit("wheel_stranger:1");
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ninja.setItemSlot(slot, ItemStack.EMPTY);
            ninja.setDropChance(slot, 0f);
        }
        ninja.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ForgeRegistries.ITEMS.getValue(Noirm.id("kasa_hat"))));
        ninja.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ForgeRegistries.ITEMS.getValue(Noirm.id("travel_cloak"))));
        ninja.setGearRolled(true);
        ninja.setCustomName(Component.translatable("npc.noirm.rings.stranger"));
        ninja.setPersistenceRequired();
        RinneNpcs.strong(ninja, 520);
        RinneNpcs.make(ninja, RinneNpcs.Kind.STRANGER, RinnePath.OUTER, 2, true);
        Vec3 from = Vec3.atBottomCenterOf(at), beside = past == null ? from.add(Vec3.directionFromRotation(0, level.random.nextFloat() * 360).scale(90))
                : past.position().add(past.position().subtract(from).normalize().scale(70)).add(level.random.nextInt(17) - 8, 0, level.random.nextInt(17) - 8);
        ninja.getPersistentData().putLong(SINCE, level.getGameTime());
        ninja.getPersistentData().putLong(TO, BlockPos.containing(beside).asLong());
        level.addFreshEntity(ninja);
        Rinnegan.ripple(level, from.add(0, 0.1, 0), 0.4f, 34f, 60, 0.7f, 0.7f, 0xB9A4FF, RinnePackets.Ripple.FLAT);
        now = ninja;
        return ninja;
    }

    private static void walk(ServerLevel level, SparringNinja ninja) {
        if (!RinneNpcs.has(ninja) || RinneNpcs.kind(ninja) != RinneNpcs.Kind.STRANGER || ninja.isYielded()) {
            return;
        }
        long since = level.getGameTime() - ninja.getPersistentData().getLong(SINCE);
        boolean fights = ninja.getTarget() != null && ninja.getTarget().isAlive();
        BlockPos to = BlockPos.of(ninja.getPersistentData().getLong(TO));
        double left = Vec3.atBottomCenterOf(to).subtract(ninja.position()).multiply(1, 0, 1).length();
        if (!fights && (since > STAYS || left < 6 || level.getNearestPlayer(ninja, 110) == null)) { // and nobody is there any more
            Rinnegan.ripple(level, ninja.position().add(0, 0.1, 0), 9f, 0.3f, 30, 0.8f, 0.6f, 0xB9A4FF, RinnePackets.Ripple.FLAT);
            RinneSix.release(ninja, true);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.ASH, ninja.getX(), ninja.getY() + 1, ninja.getZ(), 120, 0.4, 0.8, 0.4, 0.02);
            ninja.discard();
            now = null;
            return;
        }
        if (!fights && since > 60 && !ninja.isPassenger()) {
            ServerPlayer near = (ServerPlayer) level.getNearestPlayer(ninja, 5);
            if (near != null && !ninja.getPersistentData().getBoolean(SPOKE)) { // somebody is in the way: they wait
                ninja.getNavigation().stop();
                ninja.getLookControl().setLookAt(near, 30, 30);
                return;
            }
            Vec3 step = Vec3.atBottomCenterOf(to).subtract(ninja.position()).multiply(1, 0, 1).normalize().scale(Math.min(18, left)).add(ninja.position());
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(step));
            ninja.getNavigation().moveTo(top.getX() + 0.5, top.getY(), top.getZ() + 0.5, 0.62);
        }
    }

    /** Asked, once. */
    static void speak(ServerPlayer player, SparringNinja ninja) {
        if (ninja.getPersistentData().getBoolean(SPOKE)) {
            RinneTeachers.answer(player, ninja, Component.translatable("npc.noirm.rings.stranger.silent"));
            return;
        }
        ninja.getLookControl().setLookAt(player, 60, 60);
        boolean has = ShinobiCapability.get(player).map(d -> d.eyes().rinne().has()).orElse(false);
        com.noirm.heart.Asks.ask(player, com.noirm.heart.Asks.Mood.RINNE, ninja.getDisplayName(), List.of(Component.translatable("npc.noirm.rings.stranger.speaks." + ninja.getRandom().nextInt(3)), Component.translatable("npc.noirm.rings.stranger.one")),
                List.of(Component.translatable("answer.noirm.rings.stranger.next"), Component.translatable("answer.noirm.rings.stranger.others"), Component.translatable("answer.noirm.rings.stranger." + (has ? "ground" : "eyes")),
                        Component.translatable("answer.noirm.rings.stranger.nothing")), pick -> {
                    if (!ninja.isAlive() || ninja.isRemoved() || ninja.getPersistentData().getBoolean(SPOKE)) {
                        return;
                    }
                    ninja.getPersistentData().putBoolean(SPOKE, true);
                    if (pick < 3 && (pick < 2 || has)) { // one question about the world, and what they say is so
                        RinneTeachers.answer(player, ninja, pick == 0 ? RinneGossip.next(player, "npc.noirm.rings.stranger.next") : pick == 1 ? RinneGossip.whereabouts(player) : RinneGossip.ground(player, "npc.noirm.rings.stranger.ground"));
                    }
                    RinneClock.later(player.serverLevel(), pick == 3 || pick == 2 && !has ? 1 : 60, () -> ShinobiCapability.get(player).ifPresent(data ->
                            RinneTeachers.teach(player, data, ninja, data.eyes().rinne().has() ? data.eyes().rinne().path() : RinnePath.OUTER)));
                });
    }

    @SubscribeEvent
    public static void strangerStopped(ServerStoppedEvent event) {
        now = null;
    }
}
