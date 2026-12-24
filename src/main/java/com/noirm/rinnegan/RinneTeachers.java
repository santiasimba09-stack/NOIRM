package com.noirm.rinnegan;

import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.TrainingSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

/**
 * Somebody who kept their eyes because you let them. They sit down where they fell and stay there, and once a day they show you a
 * little of what they know: their own path to somebody with rings, the way there to somebody without.
 */
public final class RinneTeachers {
    /** What a lesson teaches, in tenths of a point ({@link RinneMastery}). */
    static final int LESSON = 200;
    private static final String TAUGHT = "NoirmRinneTaught";
    private static final float CHAKRA_XP = 220f;

    private RinneTeachers() {}

    /** They keep them. */
    static void settle(ServerPlayer player, SparringNinja ninja) {
        ServerLevel level = player.serverLevel();
        RinnePath best = RinneNpcs.best(ninja);
        ninja.setYielded(null, 0L);
        ninja.setPose(Pose.STANDING);
        ninja.setTarget(null);
        ninja.setLastHurtByMob(null);
        ninja.setHealth(ninja.getMaxHealth());
        RinneNpcs.make(ninja, RinneNpcs.Kind.TEACHER, best, 2, true);
        com.noirm.world.wild.WildNinjas.forget(ninja);
        ninja.setPersistenceRequired();
        ninja.setNoAi(true);
        ninja.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY); // (whoever teaches has nothing in their hands)
        look(ninja, player);
        RinneLegends.sit(ninja);
        com.noirm.chakra.ChakraEvents.shift(player, com.noirm.chakra.ChakraEvents.SPARE);
        com.noirm.heart.Heart.spared(player);
        Rinnegan.ripple(level, ninja.position().add(0, 0.1, 0), 0.4f, 8f, 26, 0.7f, 0.5f, best.color(), RinnePackets.Ripple.FLAT);
        RinneNpcs.say(level, ninja, "stays");
        player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.teacher", ninja.getDisplayName()).withStyle(ChatFormatting.GRAY));
    }

    /** Struck by whoever they taught: that was the last lesson. */
    static void betrayed(SparringNinja ninja) {
        RinnePath best = RinneNpcs.best(ninja);
        RinneNpcs.make(ninja, RinneNpcs.Kind.WILD, best, 2, true);
        ninja.stopRiding();
        ninja.setNoAi(false);
    }

    /** Once a day. */
    public static void lesson(ServerPlayer player, SparringNinja ninja) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        ServerLevel level = player.serverLevel();
        CompoundTag taught = ninja.getPersistentData().getCompound(TAUGHT);
        String key = player.getUUID().toString();
        long day = Rinnegan.day(level);
        look(ninja, player);
        if (RinneNagato.asks(player, ninja) || RinneNagato.quiet(ninja)) {
            return;
        }
        if (taught.contains(key) && taught.getLong(key) == day) {
            answer(player, ninja, Component.translatable("npc.noirm.rings.tomorrow." + ninja.getRandom().nextInt(2)));
            return;
        }
        taught.putLong(key, day);
        ninja.getPersistentData().put(TAUGHT, taught);
        teach(player, data, ninja, RinneNpcs.best(ninja));
    }

    /** What anybody with the rings can give somebody who asks. */
    static void teach(ServerPlayer player, ShinobiData data, SparringNinja by, RinnePath path) {
        ServerLevel level = player.serverLevel();
        RinneData rinne = data.eyes().rinne();
        Rinnegan.ripple(level, by.getEyePosition(), 0.2f, 5f, 20, 0.6f, 0.4f, path.color(), 0);
        RinneArts.sound(level, by.position(), com.noirm.sound.NoirmSounds.RINNE_BOWL.get(), 1.2f, path.tone() + 0.35f);
        if (rinne.has()) {
            RinneMastery.learn(player, rinne, path, LESSON * Math.max(1, by.getPersistentData().getInt(RinneVisits.TWICE)));
            Rinnegan.changed(player, data);
            answer(player, by, Component.translatable("npc.noirm.rings.lesson." + path.key()));
            player.displayClientMessage(Component.translatable("message.noirm.rinnegan.lesson", Component.translatable("path.noirm." + path.key()), Math.round(Rinnegan.grown(rinne, path) * 100))
                    .withStyle(s -> s.withColor(path.color())), true);
            return;
        }
        boolean[] needs = Rinnegan.needs(data);
        String what = !needs[0] ? "blood" : !needs[1] ? "body" : !needs[2] ? "eyes" : rinne.stirred() >= 0 ? "stirs" : "death";
        answer(player, by, Component.translatable("npc.noirm.rings.way." + what));
        TrainingSystem.grant(player, TrainingSystem.Stat.VITALITY, CHAKRA_XP);
        TrainingSystem.grant(player, TrainingSystem.Stat.RESERVES, CHAKRA_XP);
    }

    static void answer(ServerPlayer player, SparringNinja by, Component what) {
        player.sendSystemMessage(Component.translatable("villager.noirm.says", by.getDisplayName(), what).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    static void look(SparringNinja ninja, ServerPlayer at) {
        Vec3 to = at.position().subtract(ninja.position());
        float yaw = (float) Math.toDegrees(net.minecraft.util.Mth.atan2(-to.x, to.z));
        ninja.setYRot(yaw);
        ninja.setYHeadRot(yaw);
        ninja.setYBodyRot(yaw);
    }
}
