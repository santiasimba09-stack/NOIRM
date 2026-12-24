package com.noirm.rinnegan;

import com.noirm.bounty.BingoBook;
import com.noirm.dojutsu.MangekyoNpcs;
import com.noirm.dojutsu.MangekyoPattern;
import com.noirm.entity.SparringNinja;
import com.noirm.world.wild.WildSpawner;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Somebody who wants to know which of you is better. A kunai comes out of nowhere with a letter on it: a name, a place, and tomorrow's noon. They are there, and
 * wait until the sun goes down; whoever doesn't come is somebody who didn't come. One in six is one of the really great.
 */
public final class RinneChallenges {
    private static final String TAG = "noirm_challenger";
    private static final int TITLES = 10, LINES = 6, GREAT = 6;
    /** By the sun: they are there a little before noon, and go when it sets. */
    private static final int NOON = 6000, EARLY = 600, SETS = 12600;
    /** How near you must be for them to be there, and for them to speak. */
    private static final double THERE = 80, SPEAKS = 13;

    private RinneChallenges() {}

    /** The letter. False: there is no good place anywhere near. */
    static boolean letter(ServerPlayer player, boolean now) {
        ServerLevel level = player.serverLevel();
        RandomSource random = level.random;
        BlockPos place = null;
        for (int far = 84; far >= 36 && place == null; far -= 16) {
            place = WildSpawner.findSpot(level, player.blockPosition(), random, far - 14, far);
        }
        if (place == null) {
            return false;
        }
        boolean great = random.nextInt(GREAT) == 0;
        CompoundTag with = new CompoundTag();
        with.putInt("X", place.getX());
        with.putInt("Y", place.getY());
        with.putInt("Z", place.getZ());
        with.putString("Name", BingoBook.name(random));
        with.putInt("Title", random.nextInt(TITLES));
        with.putBoolean("Great", great);
        with.putFloat("Strength", great ? 200 + random.nextInt(60) : 100 + random.nextInt(55));
        with.putInt("Eyes", great ? random.nextInt(3) : 0);
        long sun = RinneFate.sun(player.server), tomorrow = (sun / RinneFate.DAY + 1) * RinneFate.DAY + NOON - EARLY;
        with.putLong("Until", now ? sun + 20000 : tomorrow + SETS - NOON + EARLY);
        RinneFate.of(player.server).add(player.getUUID(), RinneFate.Guest.CHALLENGER, now ? sun : tomorrow, with);
        String name = with.getString("Name");
        Component title = Component.translatable("title.noirm.challenger." + with.getInt("Title"));
        player.getInventory().placeItemBackInInventory(RinneFate.letter(Component.translatable("letter.noirm.challenge", name), name,
                Component.translatable("letter.noirm.challenge." + random.nextInt(4), player.getName()).append("\n\n")
                        .append(Component.translatable(now ? "letter.noirm.challenge.where_now" : "letter.noirm.challenge.where", place.getX(), place.getZ(), com.noirm.master.MasterRoaming.compass(player.blockPosition(), place)))
                        .append("\n\n").append(Component.translatable("letter.noirm.challenge.signed", name, title))));
        level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 1.2f, 1.5f);
        Vec3 at = player.position().add(player.getLookAngle().multiply(1, 0, 1).normalize().scale(1.4));
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y + 0.2, at.z, 10, 0.1, 0.1, 0.1, 0.2);
        player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.challenge", name, title).withStyle(ChatFormatting.GRAY));
        return true;
    }

    /** From noon to sunset. True: it is settled, one way or the other. */
    static boolean waits(ServerPlayer player, RinneFate.Coming one) {
        ServerLevel level = player.serverLevel();
        BlockPos place = one.place();
        SparringNinja there = level.isPositionEntityTicking(place) ? level.getEntitiesOfClass(SparringNinja.class, new AABB(place).inflate(10), n -> n.isAlive() && n.getPersistentData().getBoolean(TAG)).stream().findFirst().orElse(null) : null;
        String name = one.with.getString("Name");
        if (RinneFate.sun(player.server) > one.with.getLong("Until")) {
            if (there != null) {
                RinneFate.leaves(level, there);
            }
            player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.challenge.missed", name).withStyle(ChatFormatting.GRAY));
            return true;
        }
        double far = Math.sqrt(player.blockPosition().distSqr(place));
        if (there == null) {
            BlockPos ground = far < THERE ? RinneFate.ground(level, place) : null;
            if (ground != null) {
                level.addFreshEntity(make(level, ground, one.with, player));
            }
            return false;
        }
        RinneTeachers.look(there, player);
        if (far > SPEAKS || !player.hasLineOfSight(there)) {
            return false;
        }
        there.getPersistentData().remove(TAG);
        RinneNpcs.say(level, there, (one.with.getBoolean("Great") ? "challenge.great." : "challenge.") + level.random.nextInt(one.with.getBoolean("Great") ? 3 : LINES));
        RinneArts.pose(there, "bow", 40);
        RinneClock.later(level, 56, () -> {
            if (there.isAlive() && player.isAlive()) {
                there.setNoAi(false);
                RinneFate.after(there, player);
                RinneArts.sound(level, there.position(), com.noirm.sound.NoirmSounds.RINNE_BOWL.get(), 1.4f, 0.8f);
            }
        });
        return true;
    }

    private static SparringNinja make(ServerLevel level, BlockPos at, CompoundTag with, ServerPlayer to) {
        SparringNinja ninja = RinneFate.somebody(level, at, with.getFloat("Strength"), with.getInt("Eyes") == 1 ? "uchiha" : null, with.getString("Name"), to);
        if (with.getInt("Eyes") == 1) {
            ninja.setSharinganStage(3);
            MangekyoNpcs.makeMangekyo(ninja, level.random, MangekyoPattern.roll(level.random));
        } else if (with.getInt("Eyes") == 2) {
            RinneNpcs.make(ninja, RinneNpcs.Kind.WILD, RinnePath.byId(level.random.nextInt(6)), 2, false);
        }
        if (with.getBoolean("Great")) {
            RinneNpcs.strong(ninja, 260);
        }
        ninja.getPersistentData().putBoolean(TAG, true);
        ninja.setNoAi(true); // they stand there with their arms folded, whatever comes by
        return ninja;
    }
}
