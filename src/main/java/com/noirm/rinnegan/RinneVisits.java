package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.bounty.BingoBook;
import com.noirm.bounty.BingoEntry;
import com.noirm.combat.CombatSystem;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Asks;
import com.noirm.living.history.NamedUchiha;
import com.noirm.network.NoirmNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Madara, once in a world, about ten days after somebody else's rings opened. At noon the sky goes dark; he comes down in front of you, wants to know who you
 * are, and finds out the only way he knows. He may well win, and he doesn't kill you: whoever made him work for it is told where to come and learn, and whoever
 * didn't loses what they fought with until they can take it back.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneVisits {
    /** In his own data: whom he has come to see, since when he has been fighting them. */
    private static final String VISITS = "noirm_visits", SINCE = "noirm_visits_since";
    /** Ticks of darkness, and until he is there. */
    static final int DARK = 3600, FALLS = 130;
    /** This much of him gone, or this long on your feet, and he thinks you are worth his days. */
    private static final float WORTH = 0.3f;
    private static final int STOOD = 1500;
    static final String TWICE = "noirm_rinne_lesson";

    private RinneVisits() {}

    /** Somebody has beaten him already. */
    static boolean gone(MinecraftServer server) {
        return BingoBook.get(server).entries().stream().anyMatch(e -> NamedUchiha.ROLE.equals(e.role) && "madara".equals(e.roleData) && !e.active());
    }

    /** Noon. */
    static boolean madara(ServerPlayer player, boolean now) {
        ServerLevel level = player.serverLevel();
        long hour = level.getDayTime() % RinneFate.DAY;
        if (!now && (hour < 5000 || hour > 7600) || RinneFate.before(player, 11, 0) == null) {
            return false;
        }
        RinneFate.of(player.server).madara = true;
        RinneFate.of(player.server).setDirty();
        BingoBook book = BingoBook.get(player.server);
        for (BingoEntry page : List.copyOf(book.entries())) {
            if (NamedUchiha.ROLE.equals(page.role) && "madara".equals(page.roleData) && page.active()) { // there is only one of him
                if (page.entity != null && level.getEntity(page.entity) instanceof SparringNinja walks) {
                    walks.discard();
                }
                book.remove(page);
            }
        }
        for (ServerPlayer one : level.players()) {
            if (one.distanceTo(player) < 300) {
                NoirmNetwork.sendToPlayer(one, new RinnePackets.Omen(RinnePackets.Omen.DARK, DARK, ""));
                NoirmNetwork.sendToPlayer(one, new RinnePackets.Omen(RinnePackets.Omen.HUSH, 200, ""));
            }
        }
        RinneArts.sound(level, player.position().add(0, 20, 0), com.noirm.sound.NoirmSounds.RINNE_BOWL.get(), 6f, 0.4f);
        player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.madara.dark").withStyle(ChatFormatting.LIGHT_PURPLE));
        RinneClock.later(level, FALLS, () -> lands(level, player));
        return true;
    }

    /** Out of the dark, onto the ground in front of you, and the ground gives. */
    private static void lands(ServerLevel level, ServerPlayer player) {
        if (!player.isAlive() || player.level() != level) {
            return;
        }
        BlockPos at = RinneFate.before(player, 11, 0);
        SparringNinja he = RinneLegends.madara(level, at == null ? player.blockPosition() : at);
        if (he == null) {
            return;
        }
        he.getPersistentData().putUUID(VISITS, player.getUUID());
        he.setNoAi(true);
        he.setCustomNameVisible(true);
        RinneTeachers.look(he, player);
        Rinnegan.ripple(level, he.position().add(0, 0.1, 0), 0.4f, 24f, 34, 1.3f, 1.2f, 0xB9A4FF, RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
        com.noirm.vfx.Vfx.quake(level, he.position(), 0.7f, 40);
        RinneArts.sound(level, he.position(), com.noirm.sound.NoirmSounds.RINNE_TURN.get(), 3f, 0.4f);
        RinneClock.later(level, 50, () -> talks(level, player, he));
    }

    private static void talks(ServerLevel level, ServerPlayer player, SparringNinja he) {
        if (!he.isAlive() || !player.isAlive()) {
            return;
        }
        Asks.ask(player, Asks.Mood.RINNE, he.getDisplayName(), List.of(line("madara.visit.0"), line("madara.visit.1"), line("madara.visit.2")),
                List.of(answer("madara.show"), answer("madara.why"), answer("madara.silent")), pick -> {
                    if (pick == 1) {
                        Asks.ask(player, Asks.Mood.RINNE, he.getDisplayName(), List.of(line("madara.why.0"), line("madara.why.1")), List.of(answer("madara.show"), answer("madara.no")), then -> {
                            if (then == 1) {
                                RinneNpcs.say(level, he, "madara.then_stand");
                            }
                            fights(level, player, he);
                        });
                    } else {
                        fights(level, player, he);
                    }
                });
    }

    private static void fights(ServerLevel level, ServerPlayer player, SparringNinja he) {
        if (!he.isAlive()) {
            return;
        }
        he.setNoAi(false);
        he.getPersistentData().putLong(SINCE, level.getGameTime());
        RinneFate.after(he, player);
    }

    /** Until he has been answered he looks at nobody. */
    @SubscribeEvent
    public static void visitWaits(LivingChangeTargetEvent event) {
        if (event.getNewTarget() != null && event.getEntity().getPersistentData().hasUUID(VISITS) && !event.getEntity().getPersistentData().contains(SINCE)) {
            event.setCanceled(true);
        }
    }

    /** He doesn't kill you. That would tell him nothing more. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void visitEnds(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        SparringNinja he = level.getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(70), n -> n.isAlive() && !n.isYielded() && n.getPersistentData().hasUUID(VISITS)
                && n.getPersistentData().getUUID(VISITS).equals(player.getUUID()) && n.getPersistentData().contains(SINCE)).stream().findFirst().orElse(null);
        if (he == null || event.getSource().getEntity() == null || !Kin.with(he, event.getSource().getEntity()) && event.getSource().getEntity() != he) {
            return;
        }
        event.setCanceled(true);
        player.setHealth(1f);
        player.clearFire();
        player.setDeltaMovement(Vec3.ZERO);
        player.invulnerableTime = 100;
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 4, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 90, 5, false, false));
        RinneArts.pose(player, "kneel", 90);
        boolean good = he.getHealth() < he.getMaxHealth() * (1f - WORTH) || level.getGameTime() - he.getPersistentData().getLong(SINCE) > STOOD;
        he.getPersistentData().remove(RinneFate.AFTER);
        he.getPersistentData().remove(SINCE);
        he.setTarget(null);
        he.setNoAi(true);
        RinneNpcs.rest(he, null);
        BlockPos before = RinneFate.before(player, 3, 0);
        if (before != null) {
            RinneFate.flicker(level, he, before, player);
        }
        RinneClock.later(level, 40, () -> {
            if (he.isAlive()) {
                judges(level, player, he, good);
            }
        });
    }

    static void judges(ServerLevel level, ServerPlayer player, SparringNinja he, boolean good) {
        BlockPos place = RinneThief.away(level, player.blockPosition(), 420, 760);
        if (good) {
            Asks.ask(player, Asks.Mood.RINNE, he.getDisplayName(), List.of(line("madara.good.0"), line("madara.good.1")), List.of(answer("madara.train"), answer("madara.never")), pick -> {
                if (pick != 0) {
                    RinneNpcs.say(level, he, "madara.pride");
                }
                he.getPersistentData().putInt(TWICE, 2);
                go(player, he, place, RinneFate.Guest.TEACHER, "madara.place");
            });
            return;
        }
        InteractionHand hand = player.getMainHandItem().isEmpty() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack had = player.getItemInHand(hand).copy();
        if (!had.isEmpty()) {
            player.setItemInHand(hand, ItemStack.EMPTY);
            he.getPersistentData().put(RinneThief.KEEPS, had.save(new net.minecraft.nbt.CompoundTag()));
        }
        RinneNpcs.say(level, he, had.isEmpty() ? "madara.poor_nothing" : "madara.poor");
        go(player, he, place, RinneFate.Guest.HIDEOUT, "madara.fetch");
    }

    /** He says where, and is gone, and the light comes back. */
    private static void go(ServerPlayer player, SparringNinja he, BlockPos place, RinneFate.Guest as, String letter) {
        ServerLevel level = player.serverLevel();
        he.getPersistentData().remove(VISITS);
        he.setHealth(he.getMaxHealth());
        if (as == RinneFate.Guest.HIDEOUT) {
            RinneThief.hide(player, he, place, "legend");
        } else {
            he.setNoAi(false);
            net.minecraft.nbt.CompoundTag with = WheelDead.page(level, he, null).save();
            with.putInt("X", place.getX());
            with.putInt("Y", place.getY());
            with.putInt("Z", place.getZ());
            RinneFate.of(player.server).add(player.getUUID(), as, RinneFate.sun(player.server), with);
            RinneFate.leaves(level, he);
        }
        Component where = Component.translatable("npc.noirm.rings." + letter, place.getX(), place.getZ(), com.noirm.master.MasterRoaming.compass(player.blockPosition(), place));
        player.sendSystemMessage(Component.translatable("villager.noirm.says", he.getDisplayName(), where).withStyle(ChatFormatting.LIGHT_PURPLE));
        player.getInventory().placeItemBackInInventory(RinneFate.letter(Component.translatable("letter.noirm.madara"), he.getName().getString(), where));
        for (ServerPlayer one : level.players()) {
            NoirmNetwork.sendToPlayer(one, new RinnePackets.Omen(RinnePackets.Omen.DARK, 0, ""));
        }
    }

    /** He sits where he said he would, and teaches twice what anybody else does. */
    static boolean teaches(ServerPlayer player, RinneFate.Coming one) {
        ServerLevel level = player.serverLevel();
        BlockPos place = one.place(), at;
        if (Math.hypot(player.getX() - place.getX(), player.getZ() - place.getZ()) > 90 || (at = RinneFate.ground(level, place)) == null) {
            return false;
        }
        if (WheelDead.Dead.load(one.with).rise(level, Vec3.atBottomCenterOf(at), 0f) instanceof SparringNinja he) {
            RinneNpcs.make(he, RinneNpcs.Kind.TEACHER, RinnePath.DEVA, 2, true);
            he.setPersistenceRequired();
            he.setNoAi(true);
            he.setCustomNameVisible(true);
            RinneTeachers.look(he, player);
            level.addFreshEntity(he);
            RinneClock.later(level, 2, () -> RinneLegends.sit(he));
        }
        return true;
    }

    static Component line(String key) {
        return Component.translatable("npc.noirm.rings." + key);
    }

    static Component answer(String key) {
        return Component.translatable("answer.noirm.rings." + key);
    }
}
