package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.ally.CrewPackets;
import com.noirm.bounty.BingoBook;
import com.noirm.bounty.Legendary;
import com.noirm.combat.CombatSystem;
import com.noirm.dojutsu.EyeSide;
import com.noirm.dojutsu.EyeSync;
import com.noirm.dojutsu.Mangekyo;
import com.noirm.entity.SparringNinja;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.UUID;

/**
 * Somebody for your eyes. One night in very many a collector in a mask stands beside your bed; whoever sleeps near their crew is shaken awake in time, whoever
 * sleeps alone wakes with a hand over their face and has five seconds to strike it away. And a legend who beats you may, once in a long while, take one too.
 * One eye, never both; whoever has it hides somewhere, and it can be taken back.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneThief {
    /** Ticks a hand lies over your eyes before one of them is gone; how near your crew must sleep. */
    static final int REACH = 100;
    private static final double SHOUT = 22;
    /** How often a legend who has beaten you takes one. */
    private static final float LEGEND = 0.06f;
    /** How far they run with it, and how near you must come before there is anybody to see. */
    private static final int NEAREST = 240, FARTHEST = 430, SEEN = 70;
    /** In somebody's own data: what they took from a player, as an item. */
    static final String KEEPS = "noirm_keeps";

    private RinneThief() {}

    // ---------------------------------------------------------------- the night

    static boolean comes(ServerPlayer player, boolean now) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || data.eyes().rinne().eyes() != RinneData.Eyes.BOTH) {
            return true; // nothing to take
        }
        if (!now && !(player.isSleeping() && player.getSleepTimer() > 40)) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        SparringNinja friend = CrewPackets.loaded(player).stream().filter(c -> c.level() == level && c.distanceTo(player) < SHOUT && !c.isYielded()).findFirst().orElse(null);
        if (player.isSleeping()) {
            player.stopSleepInBed(true, true);
        }
        BlockPos at = beside(level, player, friend == null ? 1.4 : 5.5);
        SparringNinja thief = RinneFate.somebody(level, at, 95 + level.random.nextInt(30), null, BingoBook.name(level.random), player);
        dress(thief, true);
        level.addFreshEntity(thief);
        if (friend != null) {
            Voices.say(friend, "crew.noirm.rings.wakes_you", 3, 60);
            player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.thief.shaken", friend.getDisplayName()).withStyle(ChatFormatting.GRAY));
            RinneNpcs.say(level, thief, "thief.caught");
            RinneFate.after(thief, player);
            team(level, player, at, 2);
            return true;
        }
        thief.setNoAi(true);
        RinneArts.pose(thief, "read", REACH);
        player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, REACH + 20, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, REACH, 3, false, false));
        player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.thief.hand").withStyle(ChatFormatting.LIGHT_PURPLE));
        float whole = thief.getHealth();
        reaches(level, player, thief, whole, REACH);
        return true;
    }

    private static void reaches(ServerLevel level, ServerPlayer player, SparringNinja thief, float whole, int left) {
        if (thief.isRemoved() || !thief.isAlive() || !player.isAlive()) {
            return;
        }
        if (thief.getHealth() < whole - 0.01f || CombatSystem.isStaggered(thief) || player.distanceTo(thief) > 6) { // struck away
            thief.setNoAi(false);
            player.removeEffect(MobEffects.DARKNESS);
            player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            RinneArts.pose(thief, "rest", 4);
            RinneNpcs.say(level, thief, "thief.failed");
            RinneFate.after(thief, player);
            team(level, player, thief.blockPosition(), 1);
            return;
        }
        if (left <= 0) {
            ShinobiCapability.get(player).ifPresent(data -> {
                RinneNpcs.say(level, thief, "thief.has");
                take(player, data, thief, true);
            });
            return;
        }
        RinneTeachers.look(thief, player);
        if (left % 20 == 0) {
            level.playSound(null, player.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.2f, 0.6f + 0.4f * (REACH - left) / REACH);
        }
        RinneClock.later(level, 2, () -> reaches(level, player, thief, whole, left - 2));
    }

    private static BlockPos beside(ServerLevel level, ServerPlayer player, double far) {
        for (int i = 0; i < 16; i++) {
            Vec3 p = player.position().add(Vec3.directionFromRotation(0, player.getYRot() + i * 67).scale(far + i * 0.12));
            for (int dy = 1; dy >= -2; dy--) {
                BlockPos at = BlockPos.containing(p).above(dy);
                if (com.noirm.world.wild.WildSpawner.standable(level, at)) {
                    return at;
                }
            }
        }
        return player.blockPosition();
    }

    private static void team(ServerLevel level, ServerPlayer player, BlockPos at, int many) {
        for (int i = 0; i < many; i++) {
            SparringNinja one = RinneFate.somebody(level, beside(level, player, 7 + i * 2), 55 + level.random.nextInt(20), null, null, player);
            if (one != null) {
                dress(one, false);
                level.addFreshEntity(one);
                RinneFate.flicker(level, one);
                RinneFate.after(one, player);
            }
        }
    }

    private static void dress(SparringNinja ninja, boolean first) {
        ninja.setItemSlot(EquipmentSlot.HEAD, thing(first ? "oni_mask" : "mask_crane"));
        ninja.setItemSlot(EquipmentSlot.CHEST, thing("hooded_cloak"));
        ninja.setDropChance(EquipmentSlot.HEAD, first ? 1f : 0.05f);
        ninja.setGearRolled(true);
    }

    static ItemStack thing(String id) {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(Noirm.id(id)));
    }

    // ---------------------------------------------------------------- one eye

    /** {@code by} has the right one of {@code player}'s eyes, and ({@code runs}) is off with it. */
    static void take(ServerPlayer player, ShinobiData data, SparringNinja by, boolean runs) {
        ServerLevel level = player.serverLevel();
        data.eyes().rinne().rob(by.getName().getString());
        data.eyes().setGone(EyeSide.RIGHT, true);
        Mangekyo.syncJutsu(data);
        Rinnegan.changed(player, data);
        EyeSync.send(player);
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 70, 0, false, false));
        RinneArts.sound(level, player.position(), com.noirm.sound.NoirmSounds.RINNE_OPEN.get(), 1.2f, 0.5f);
        Rinnegan.ripple(level, player.getEyePosition(), 7f, 0.1f, 20, 1f, 0.7f, 0xB9A4FF, RinnePackets.Ripple.COLOUR);
        WorldNews.post(player.server, NewsTier.WORLD, "news.noirm.eye_taken", player.getDisplayName());
        if (!runs) {
            player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.eye_taken.legend", by.getDisplayName()).withStyle(ChatFormatting.LIGHT_PURPLE));
            return;
        }
        RinneNpcs.make(by, RinneNpcs.Kind.WILD, data.eyes().rinne().path(), 1, true);
        BlockPos place = away(level, player.blockPosition(), NEAREST, FARTHEST);
        hide(player, by, place, "thief");
        player.getInventory().placeItemBackInInventory(RinneFate.letter(Component.translatable("letter.noirm.torn"), "?",
                Component.translatable("letter.noirm.torn.text", place.getX(), place.getZ())));
        player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.eye_taken", by.getDisplayName()).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    /** {@code who} is gone from here, and waits for {@code player} at {@code place}. */
    static void hide(ServerPlayer player, SparringNinja who, BlockPos place, String as) {
        ServerLevel level = player.serverLevel();
        who.setNoAi(false);
        CompoundTag with = WheelDead.page(level, who, null).save();
        with.putInt("X", place.getX()); // (its own place in the page is written over: this is where they rise)
        with.putInt("Y", place.getY());
        with.putInt("Z", place.getZ());
        with.putString("As", as);
        RinneFate.of(player.server).add(player.getUUID(), RinneFate.Guest.HIDEOUT, RinneFate.sun(player.server) + 1200, with);
        RinneFate.leaves(level, who);
    }

    static BlockPos away(ServerLevel level, BlockPos from, int least, int most) {
        for (int i = 0; i < 24; i++) {
            double a = level.random.nextDouble() * Math.PI * 2, far = least + level.random.nextInt(most - least + 1);
            BlockPos p = from.offset((int) (Math.cos(a) * far), 0, (int) (Math.sin(a) * far));
            if (BingoBook.isLand(level, p)) {
                return p;
            }
        }
        return from.offset(least, 0, 0);
    }

    /** Whoever hides is there once you are near. */
    static boolean hides(ServerPlayer player, RinneFate.Coming one) {
        ServerLevel level = player.serverLevel();
        BlockPos place = one.place();
        if (Math.hypot(player.getX() - place.getX(), player.getZ() - place.getZ()) > SEEN || RinneFate.ground(level, place) == null) {
            return false;
        }
        BlockPos at = RinneFate.ground(level, place);
        if (!(WheelDead.Dead.load(one.with).rise(level, Vec3.atBottomCenterOf(at), 0f) instanceof SparringNinja ninja)) {
            return true;
        }
        ninja.setPersistenceRequired();
        ninja.setCustomNameVisible(true);
        RinneTeachers.look(ninja, player);
        level.addFreshEntity(ninja);
        if (one.with.getString("As").equals("thief")) {
            BlockPos fire = at.relative(ninja.getDirection().getClockWise(), 2);
            if (level.isEmptyBlock(fire) && level.getBlockState(fire.below()).isFaceSturdy(level, fire.below(), net.minecraft.core.Direction.UP)) {
                level.setBlockAndUpdate(fire, Blocks.CAMPFIRE.defaultBlockState());
            }
            for (int i = 0; i < 3; i++) {
                SparringNinja guard = RinneFate.somebody(level, at.offset(level.random.nextInt(7) - 3, 0, level.random.nextInt(7) - 3), 60 + level.random.nextInt(25), null, null, player);
                if (guard != null) {
                    BlockPos ground = RinneFate.ground(level, guard.blockPosition());
                    guard.moveTo(guard.getX(), ground == null ? guard.getY() : ground.getY(), guard.getZ());
                    dress(guard, false);
                    level.addFreshEntity(guard);
                }
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- a legend, and taking it back

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beatenByLegend(LivingDeathEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player && event.getSource().getEntity() instanceof SparringNinja by
                && (Legendary.isLegendary(by) || RinneNpcs.has(by) && RinneNpcs.kind(by) == RinneNpcs.Kind.MADARA) && player.getRandom().nextFloat() < LEGEND) {
            ShinobiCapability.get(player).filter(data -> data.eyes().rinne().eyes() == RinneData.Eyes.BOTH).ifPresent(data -> take(player, data, by, false));
        }
    }

    /** What somebody took lies where they fall. */
    @SubscribeEvent
    public static void givesBack(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof SparringNinja ninja) || !(ninja.level() instanceof ServerLevel level)) {
            return;
        }
        String name = ninja.getName().getString();
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            ShinobiCapability.get(player).map(d -> d.eyes().rinne()).filter(r -> r.robbed() && r.robber().equals(name)).ifPresent(r ->
                    event.getDrops().add(new ItemEntity(level, ninja.getX(), ninja.getY() + 0.5, ninja.getZ(), RinneEyesItem.yours(player))));
        }
        if (ninja.getPersistentData().contains(KEEPS)) {
            event.getDrops().add(new ItemEntity(level, ninja.getX(), ninja.getY() + 0.5, ninja.getZ(), ItemStack.of(ninja.getPersistentData().getCompound(KEEPS))));
        }
    }

    /** {@code player} puts it back where it was. */
    static void back(ServerPlayer player, ShinobiData data) {
        data.eyes().rinne().unrob();
        data.eyes().setGone(EyeSide.RIGHT, false);
        data.eyes().setStrain(EyeSide.RIGHT, 0f);
        Mangekyo.syncJutsu(data);
        Rinnegan.changed(player, data);
        EyeSync.send(player);
        Rinnegan.ripple(player.serverLevel(), player.getEyePosition(), 0.3f, 30f, 30, 1f, 1.4f, 0xB9A4FF, RinnePackets.Ripple.COLOUR);
        RinneArts.sound(player.serverLevel(), player.position(), com.noirm.sound.NoirmSounds.RINNE_OPEN.get(), 1.6f, 1.1f);
        player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.eye_back").withStyle(ChatFormatting.LIGHT_PURPLE));
    }
}
