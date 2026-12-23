package com.noirm.clanlife;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.gametest.TestWorld;
import com.noirm.heart.Asks;
import com.noirm.heart.Heart;
import com.noirm.hiraishin.HiraishinFx;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import com.noirm.bounty.NinjaClass;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * How Shisui comes to walk with you: on the bank of a river three masked hunters have him on his knees, after his eye.
 * Step in and he owes you a talk (the village, or the clan?), then a race: touch the fastest flicker there is
 * {@link #TOUCHES} times and he shows you how to leave an image behind.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RiverMeeting {
    public static final int STRANGER = 0, SAVED = 1, CAUGHT = 2, TOGETHER = 3;
    public static final int FIRST_DAY = 15, AGAIN = 10, HUNTERS = 3;
    /** The chance of it, once a day when you walk by a river. */
    public static final float CHANCE = 0.12f;
    public static final int TOUCHES = 6, CHASE = 20 * 80;
    static final double TOUCH = 2.3;
    /** What an image of you is worth: whoever was after you stares at it this long. */
    public static final int FOOLED = 26;
    static final double FOOLS = 14;

    private enum Phase { HUNTED, FIGHT, TALK, CHASE }

    private static final class Scene {
        final SparringNinja he;
        final List<SparringNinja> hunters = new ArrayList<>();
        Phase phase = Phase.HUNTED;
        long since;
        long moved;
        int touched;

        Scene(SparringNinja he, long now) {
            this.he = he;
            since = now;
        }
    }

    private static final Map<UUID, Scene> SCENES = new HashMap<>();
    /** Who stares at an image, whom they'll turn on again, and when. */
    private record Staring(Mob mob, LivingEntity at, Vec3 image, long until) {}

    private static final List<Staring> STARING = new ArrayList<>();

    private RiverMeeting() {}

    private static CompoundTag of(Player player) {
        CompoundTag deeds = ClanDeeds.of(player);
        if (!deeds.contains("Shisui")) {
            deeds.put("Shisui", new CompoundTag());
        }
        return deeds.getCompound("Shisui");
    }

    public static int stage(Player player) {
        return of(player).getInt("Stage");
    }

    public static boolean leavesImage(LivingEntity one) {
        return one instanceof Player player && !player.level().isClientSide() && ClanDeeds.of(player).getCompound("Shisui").getInt("Stage") >= CAUGHT;
    }

    @SubscribeEvent
    public static void riverMeetingTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        Scene scene = SCENES.get(player.getUUID());
        if (scene != null) {
            tick(player, scene);
            return;
        }
        if (player.tickCount % 100 != 63 || player.tickCount < 1200 || player.isSpectator() || player.isCreative() || TestWorld.isTestServer(player.server) || player.level() != player.server.overworld()) {
            return;
        }
        CompoundTag tag = of(player);
        long day = ClanDeeds.day(player);
        if (stage(player) == TOGETHER || day < FIRST_DAY || day < tag.getLong("Next") || tag.getLong("Rolled") == day || !HouseOrders.calm(player)
                || !player.level().getBiome(player.blockPosition()).is(BiomeTags.IS_RIVER) || !Visitors.about(player.serverLevel(), Visitors.SHISUI)
                || !ShinobiCapability.get(player).map(d -> d.eyes().sharinganStage() > 0).orElse(false)) {
            return;
        }
        tag.putLong("Rolled", day);
        if (stage(player) != STRANGER || player.getRandom().nextFloat() < CHANCE) { // once you've met, he finds you by the water
            begin(player);
        }
    }

    /** It happens here and now. False when there's no room for it. (command and tests) */
    public static boolean begin(ServerPlayer player) {
        end(player);
        ServerLevel level = player.serverLevel();
        boolean first = stage(player) == STRANGER;
        Vec3 at = Visitors.place(player, first ? 13 : 6, first ? 20 : 9, true);
        SparringNinja he = at == null ? null : Visitors.come(player, Visitors.SHISUI, at);
        if (he == null) {
            return false;
        }
        Scene scene = new Scene(he, level.getGameTime());
        SCENES.put(player.getUUID(), scene);
        if (!first) {
            scene.phase = Phase.TALK;
            HiraishinFx.flash(level, at.add(0, 6, 0), at, he, HiraishinFx.FLICKER);
            ClanPeople.say(player, he, "shisui.noirm.back");
            return true;
        }
        he.setPose(Pose.CROUCHING);
        he.setHealth(he.getMaxHealth() * 0.3f);
        float strength = Mth.clamp(NinjaClass.power(player) * 0.72f, 24f, 170f);
        double turn = level.random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < HUNTERS; i++) {
            double a = turn + i * Math.PI * 2 / HUNTERS;
            Vec3 spot = Visitors.stand(level, at.add(Math.cos(a) * 3.4, 0, Math.sin(a) * 3.4));
            SparringNinja n = spot == null ? null : ClanPeople.make(level, null, BlockPos.containing(spot), strength);
            if (n == null) {
                continue;
            }
            n.moveTo(spot.x, spot.y, spot.z);
            n.setCustomName(Component.translatable("shisui.noirm.hunter"));
            n.setItemSlot(EquipmentSlot.HEAD, new ItemStack(com.noirm.gear.NoirmGear.ANBU_MASK.get()));
            n.setNoAi(true);
            n.setPersistenceRequired();
            Visitors.face(n, he.getEyePosition());
            n.getPersistentData().putBoolean("NoirmRiverHunter", true);
            level.addFreshEntity(n);
            scene.hunters.add(n);
        }
        player.sendSystemMessage(Component.translatable("shisui.noirm.scene").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        player.playNotifySound(SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.8f, 0.6f);
        return true;
    }

    private static void end(ServerPlayer player) {
        Scene scene = SCENES.remove(player.getUUID());
        if (scene != null) {
            flickerAway(scene.he);
            scene.hunters.stream().filter(Visitors::here).forEach(SparringNinja::discard);
        }
    }

    private static void flickerAway(SparringNinja he) {
        if (Visitors.here(he) && he.level() instanceof ServerLevel level) {
            HiraishinFx.flash(level, he.position(), he.position().add(0, 9, 0), he, HiraishinFx.FLICKER);
            he.discard();
        }
    }

    private static void leave(ServerPlayer player, Scene scene, String line, int days) {
        if (line != null) {
            ClanPeople.say(player, scene.he, line);
        }
        of(player).putLong("Next", ClanDeeds.day(player) + days);
        end(player);
    }

    private static void tick(ServerPlayer player, Scene scene) {
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime(), in = now - scene.since;
        if (!Visitors.here(scene.he) || scene.he.level() != level || !player.isAlive() || scene.he.distanceTo(player) > 70) {
            leave(player, scene, null, AGAIN);
            return;
        }
        switch (scene.phase) {
            case HUNTED -> {
                double least = scene.hunters.stream().filter(Visitors::here).mapToDouble(h -> h.distanceTo(player)).min().orElse(0);
                boolean struck = scene.hunters.stream().anyMatch(h -> h.getLastHurtByMob() == player);
                if (struck) {
                    stepIn(player);
                } else if (least < 9 && !Asks.waiting(player)) {
                    scene.hunters.forEach(h -> Visitors.face(h, player.getEyePosition()));
                    Asks.ask(player, Asks.Mood.DARK, Component.translatable("shisui.noirm.hunter"), List.of(Component.translatable("shisui.noirm.hunted.1"), Component.translatable("shisui.noirm.hunted.2")),
                            List.of(Component.translatable("shisui.noirm.hunted.in"), Component.translatable("shisui.noirm.hunted.by")), answer -> {
                                if (SCENES.get(player.getUUID()) != scene || scene.phase != Phase.HUNTED) {
                                    return;
                                }
                                if (answer == 0) {
                                    stepIn(player);
                                } else {
                                    Heart.hate(player, 4f, "looked_away");
                                    player.sendSystemMessage(Component.translatable("shisui.noirm.hunted.gone").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                                    leave(player, scene, null, AGAIN);
                                }
                            });
                } else if (in > 20 * 120) {
                    leave(player, scene, null, AGAIN);
                }
            }
            case FIGHT -> {
                scene.hunters.removeIf(h -> !Visitors.here(h) || h.isYielded());
                if (scene.hunters.isEmpty()) {
                    scene.phase = Phase.TALK;
                    scene.since = now;
                    scene.he.setPose(Pose.STANDING);
                    of(player).putInt("Stage", Math.max(SAVED, stage(player)));
                    Heart.saved(player);
                    ClanPeople.say(player, scene.he, "shisui.noirm.saved");
                } else {
                    for (SparringNinja h : scene.hunters) {
                        if (h.getTarget() == null && !com.noirm.genjutsu.GenjutsuMinds.inScene(h)) {
                            h.setTarget(player);
                        }
                    }
                }
            }
            case TALK -> {
                Visitors.look(scene.he, player.getEyePosition());
                if (in > 20 * 180) {
                    leave(player, scene, "shisui.noirm.later", 2);
                }
            }
            case CHASE -> chase(player, scene, now);
        }
    }

    /** You stand between them and him. (public for tests) */
    public static void stepIn(ServerPlayer player) {
        Scene scene = SCENES.get(player.getUUID());
        if (scene == null || scene.phase != Phase.HUNTED) {
            return;
        }
        scene.phase = Phase.FIGHT;
        for (SparringNinja h : scene.hunters) {
            h.setNoAi(false);
            h.setTarget(player);
        }
        player.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 0.35f, 1.5f);
    }

    // ================================================================ talking

    static void spoken(ServerPlayer player, SparringNinja he, boolean struck) {
        Scene scene = SCENES.get(player.getUUID());
        if (scene == null || scene.he != he) {
            return;
        }
        if (scene.phase == Phase.CHASE) {
            touched(player, scene);
        } else if (scene.phase == Phase.TALK && !struck) {
            talk(player, scene);
        }
    }

    private static Component t(String key) {
        return Component.translatable("shisui.noirm." + key);
    }

    private static void ask(ServerPlayer player, Scene scene, List<Component> text, List<Component> options, java.util.function.IntConsumer answer) {
        Asks.ask(player, Asks.Mood.UCHIHA, t("title"), text, options, index -> {
            if (SCENES.get(player.getUUID()) == scene && scene.phase == Phase.TALK && Visitors.here(scene.he)) {
                answer.accept(index);
            }
        });
    }

    private static void talk(ServerPlayer player, Scene scene) {
        CompoundTag tag = of(player);
        if (!tag.contains("Answer")) {
            ask(player, scene, List.of(t("talk.1"), t("talk.2")), List.of(t("talk.village"), t("talk.clan"), t("talk.near"), t("talk.nothing")), answer -> {
                if (answer == 3) {
                    return; // he waits for one
                }
                String said = new String[] {"village", "clan", "near"}[answer];
                tag.putString("Answer", said);
                Heart.love(player, answer == 2 ? 5f : 2f, "friend");
                ClanPeople.say(player, scene.he, "shisui.noirm.talk." + said + ".reply");
                race(player, scene);
            });
        } else if (stage(player) < CAUGHT) {
            race(player, scene);
        } else {
            join(player, scene);
        }
    }

    private static void race(ServerPlayer player, Scene scene) {
        ask(player, scene, List.of(t("race.1"), t("race.2")), List.of(t("race.go"), t("race.later")), answer -> {
            if (answer == 0) {
                startChase(player);
            } else {
                leave(player, scene, "shisui.noirm.later", 2);
            }
        });
    }

    private static void join(ServerPlayer player, Scene scene) {
        ask(player, scene, List.of(t("join.1"), t("join.2")), List.of(t("join.yes"), t("join.no")), answer -> {
            if (answer != 0) {
                leave(player, scene, "shisui.noirm.later", 4);
                return;
            }
            ClanPeople.say(player, scene.he, "shisui.noirm.join.reply");
            if (Visitors.walksWith(player, scene.he, Visitors.SHISUI)) {
                SCENES.remove(player.getUUID());
                of(player).putInt("Stage", TOGETHER);
            } else {
                leave(player, scene, "shisui.noirm.join.full", 1);
            }
        });
    }

    // ================================================================ the race

    /** He's off. (public for tests) */
    public static void startChase(ServerPlayer player) {
        Scene scene = SCENES.get(player.getUUID());
        if (scene != null) {
            scene.phase = Phase.CHASE;
            scene.since = player.level().getGameTime();
            scene.touched = 0;
            hop(player, scene);
        }
    }

    private static void hop(ServerPlayer player, Scene scene) {
        ServerLevel level = player.serverLevel();
        Vec3 to = Visitors.place(player, 9, 15, false);
        scene.moved = level.getGameTime();
        if (to == null) {
            return;
        }
        Vec3 from = scene.he.position();
        scene.he.moveTo(to.x, to.y, to.z);
        Visitors.face(scene.he, player.getEyePosition());
        HiraishinFx.flash(level, from, to, scene.he, HiraishinFx.FLICKER);
    }

    private static void chase(ServerPlayer player, Scene scene, long now) {
        Visitors.look(scene.he, player.getEyePosition());
        if (now - scene.since > CHASE) {
            scene.phase = Phase.TALK;
            leave(player, scene, "shisui.noirm.race.lost", 1);
        } else if (now - scene.moved > 6 && scene.he.distanceTo(player) < TOUCH) {
            touched(player, scene);
        } else if (now - scene.moved > 20 * 13) {
            hop(player, scene); // he won't wait for ever
        }
    }

    private static void touched(ServerPlayer player, Scene scene) {
        if (player.level().getGameTime() - scene.moved <= 6) {
            return;
        }
        scene.touched++;
        player.playNotifySound(NoirmSounds.SHARINGAN.get(), SoundSource.PLAYERS, 0.35f, 0.9f + scene.touched * 0.1f);
        player.displayClientMessage(Component.translatable("shisui.noirm.race.touch", scene.touched, TOUCHES), true);
        if (scene.touched < TOUCHES) {
            hop(player, scene);
            return;
        }
        scene.phase = Phase.TALK;
        scene.since = player.level().getGameTime();
        of(player).putInt("Stage", Math.max(CAUGHT, stage(player)));
        ShinobiCapability.get(player).ifPresent(d -> d.jutsu().learn(Noirm.id("universal/body_flicker"), false));
        ClanPeople.say(player, scene.he, "shisui.noirm.race.won");
        player.sendSystemMessage(Component.translatable("shisui.noirm.learned").withStyle(ChatFormatting.GOLD));
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7f, 0.8f);
    }

    /** {@code who} flickered away from {@code from}: those who were after them stare at the image left there. */
    public static void leaveImage(ServerLevel level, LivingEntity who, Vec3 from) {
        if (!leavesImage(who)) {
            return;
        }
        for (Mob mob : level.getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(from, from).inflate(FOOLS), m -> m.isAlive() && m.getTarget() == who)) {
            if (NinjaClass.power(mob) > NinjaClass.power(who) * 1.6f) {
                continue; // too good to be taken in
            }
            mob.setTarget(null);
            mob.getNavigation().stop();
            STARING.add(new Staring(mob, who, from.add(0, 1.4, 0), level.getGameTime() + FOOLED));
        }
    }

    @SubscribeEvent
    public static void staringTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || STARING.isEmpty()) {
            return;
        }
        for (Staring s : List.copyOf(STARING)) {
            if (!s.mob.isAlive() || s.mob.getLastHurtByMob() == s.at && s.mob.tickCount - s.mob.getLastHurtByMobTimestamp() < 2 || s.mob.level().getGameTime() >= s.until) {
                STARING.remove(s);
                if (s.mob.isAlive() && s.at.isAlive() && s.mob.getTarget() == null) {
                    s.mob.setTarget(s.at);
                }
                continue;
            }
            if (s.mob.getTarget() == s.at) {
                s.mob.setTarget(null);
            }
            s.mob.getLookControl().setLookAt(s.image.x, s.image.y, s.image.z, 60, 60);
        }
    }

    /** For the command: "meet", "saved" (he comes to talk), "caught" or "forget". */
    public static boolean force(ServerPlayer player, String what) {
        end(player);
        int stage = switch (what) {
            case "saved" -> SAVED;
            case "caught" -> CAUGHT;
            default -> STRANGER;
        };
        ClanDeeds.of(player).remove("Shisui");
        of(player).putInt("Stage", stage);
        return what.equals("forget") || begin(player);
    }

    @SubscribeEvent
    public static void riverHunterFromLastTime(net.minecraftforge.event.entity.EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && !event.getLevel().isClientSide() && event.getEntity().getPersistentData().getBoolean("NoirmRiverHunter")) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void riverMeetingStopped(ServerStoppedEvent event) {
        SCENES.clear();
        STARING.clear();
    }
}
