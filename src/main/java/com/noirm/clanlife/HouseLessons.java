package com.noirm.clanlife;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.dojutsu.Byakugan;
import com.noirm.dojutsu.ByakuganSight;
import com.noirm.dojutsu.Tenketsu;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Lessons in the Hyūga dojo: a spar with something to do in it, against the one person who does it best. Two good lessons
 * and an art is yours. Everything here can also be found alone ({@link #turned}, the mastery of other arts), only that
 * takes many times as long. For a day after a lesson the eye itself learns {@value ByakuganSight#GUIDED} times as fast.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class HouseLessons {
    /** What a lesson asks for. */
    public enum Goal {
        /** Close this many of the teacher's points. */
        POINTS,
        /** Shut this many of their gates. */
        GATES,
        /** Turn away this many blows: guard, parry, dodge, any way but with the body. */
        TURNED,
        /** Last the whole time, hit at most this often. */
        UNTOUCHED,
        /** Land this many palms. */
        PALMS
    }

    /** One lesson: who gives it, what it teaches (null: only the eye learns), what has to be known first, how often, and what for. */
    public enum Lesson {
        POINTS(ClanPeople.Part.BRANCH, null, null, 1, Goal.POINTS, 8, 90),
        PALMS_64(ClanPeople.Part.HEAD_HYUGA, Byakugan.SIXTY_FOUR_PALMS, null, 2, Goal.GATES, 1, 100),
        ROTATION(ClanPeople.Part.HEAD_HYUGA, Byakugan.ROTATION, null, 2, Goal.TURNED, 8, 90),
        /** The branch may not be taught it. Nobody said it can't be found. */
        FIND_ROTATION(ClanPeople.Part.BRANCH, Byakugan.ROTATION, null, 3, Goal.TURNED, 12, 110),
        PALMS_128(ClanPeople.Part.BRANCH, Byakugan.HUNDRED_TWENTY_EIGHT_PALMS, Byakugan.SIXTY_FOUR_PALMS, 2, Goal.GATES, 2, 110),
        PROTECTIVE(ClanPeople.Part.DOJO, Noirm.id("byakugan/protective_palms"), null, 2, Goal.UNTOUCHED, 4, 45),
        LIONS(ClanPeople.Part.DOJO, Byakugan.TWIN_LION_FISTS, null, 2, Goal.PALMS, 16, 75);

        public final ClanPeople.Part teacher;
        public final ResourceLocation teaches, needs;
        public final int times, amount, seconds;
        public final Goal goal;

        Lesson(ClanPeople.Part teacher, ResourceLocation teaches, ResourceLocation needs, int times, Goal goal, int amount, int seconds) {
            this.teacher = teacher;
            this.teaches = teaches;
            this.needs = needs;
            this.times = times;
            this.goal = goal;
            this.amount = amount;
            this.seconds = seconds;
        }

        String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Alone: blows turned with the white eye open until the Rotation comes by itself, and the eye's level for the 64 Palms. */
    public static final int ALONE_ROTATION = 160, ALONE_PALMS_LEVEL = 2;
    /** Training a lesson is worth, and how long a teacher's eye stays with you. */
    public static final int XP = 60, GUIDED_FOR = 24000;

    private static final class Running {
        Lesson lesson;
        SparringNinja teacher;
        long until;
        int count, hits;
    }

    private static final Map<UUID, Running> RUNNING = new HashMap<>();

    private HouseLessons() {}

    private static ShinobiData data(ServerPlayer player) {
        return ShinobiCapability.get(player).orElse(null);
    }

    public static int done(ServerPlayer player, Lesson lesson) {
        return ClanDeeds.of(player).getInt("Lesson:" + lesson.key());
    }

    /** Is there still something in {@code lesson} for {@code player}? */
    public static boolean open(ServerPlayer player, Lesson lesson) {
        ShinobiData d = data(player);
        return d != null && d.eyes().hasByakugan() && (lesson.teaches == null || !d.jutsu().knows(lesson.teaches)) && (lesson.needs == null || d.jutsu().knows(lesson.needs));
    }

    /** One a day from each teacher. */
    public static boolean today(ServerPlayer player, ClanPeople.Part teacher) {
        CompoundTag deeds = ClanDeeds.of(player);
        String key = "LessonDay:" + teacher.key();
        return deeds.contains(key) && deeds.getLong(key) == ClanDeeds.day(player);
    }

    /** {@code teacher} asks for it once more in words, then it begins. */
    public static boolean begin(ServerPlayer player, SparringNinja teacher, Lesson lesson) {
        if (RUNNING.containsKey(player.getUUID())) {
            return false;
        }
        Running run = new Running();
        run.lesson = lesson;
        run.teacher = teacher;
        run.until = player.level().getGameTime() + lesson.seconds * 20L;
        Tenketsu.reopen(teacher, Tenketsu.ALL);
        if (!Spar.start(player, teacher, won -> ended(player, run, won))) {
            return false;
        }
        RUNNING.put(player.getUUID(), run);
        player.sendSystemMessage(Component.translatable("clan.noirm.lesson.goal." + lesson.goal.name().toLowerCase(java.util.Locale.ROOT), lesson.amount, lesson.seconds).withStyle(ChatFormatting.AQUA));
        return true;
    }

    /** How far the running lesson has come (0 while none runs). */
    private static int come(Running run) {
        return switch (run.lesson.goal) {
            case POINTS -> (int) (Tenketsu.closed(run.teacher) + 0.05f);
            case GATES -> {
                int shut = 0;
                for (Tenketsu.Gate gate : Tenketsu.Gate.values()) {
                    shut += Tenketsu.shut(run.teacher, gate) ? 1 : 0;
                }
                yield Math.max(run.count, shut);
            }
            case TURNED, PALMS -> run.count;
            case UNTOUCHED -> run.hits;
        };
    }

    private static void ended(ServerPlayer player, Running run, boolean won) {
        RUNNING.remove(player.getUUID());
        Tenketsu.reopen(run.teacher, Tenketsu.ALL);
        boolean good = run.lesson.goal == Goal.UNTOUCHED ? run.hits <= run.lesson.amount && player.level().getGameTime() >= run.until - 20 || won : won;
        finish(player, run.teacher, run.lesson, good);
    }

    /** What comes of it: the lesson counts, the eye learns, and with the last one the art is yours. */
    public static void finish(ServerPlayer player, SparringNinja teacher, Lesson lesson, boolean good) {
        if (!good) {
            ClanPeople.say(player, teacher, "clan.noirm.lesson.again." + player.getRandom().nextInt(3));
            return;
        }
        ClanDeeds.of(player).putLong("LessonDay:" + lesson.teacher.key(), ClanDeeds.day(player));
        int done = ClanDeeds.add(player, "Lesson:" + lesson.key(), 1);
        ClanDeeds.add(player, "Lessons:" + lesson.teacher.key(), 1);
        ByakuganSight.guide(player, GUIDED_FOR);
        ByakuganSight.train(player, XP);
        player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1f, 1.4f);
        ShinobiData d = data(player);
        if (lesson.teaches != null && done >= lesson.times && d != null && d.jutsu().learn(lesson.teaches, false)) {
            learned(player, d, lesson.teaches);
            ClanPeople.say(player, teacher, "clan.noirm.lesson.learned." + lesson.key());
        } else {
            ClanPeople.say(player, teacher, lesson.teaches == null ? "clan.noirm.lesson.points." + player.getRandom().nextInt(3) : "clan.noirm.lesson.good." + player.getRandom().nextInt(3));
            if (lesson.teaches != null) {
                player.sendSystemMessage(Component.translatable("clan.noirm.lesson.left", lesson.times - done, name(lesson.teaches)).withStyle(ChatFormatting.GRAY));
            }
        }
        HouseRespect.add(player, 2);
    }

    static Component name(ResourceLocation jutsu) {
        return Component.translatable("jutsu.noirm." + jutsu.getPath().replace('/', '.'));
    }

    private static void learned(ServerPlayer player, ShinobiData d, ResourceLocation jutsu) {
        d.markPowersDirty();
        player.sendSystemMessage(Component.translatable("clan.noirm.lesson.yours", name(jutsu)).withStyle(ChatFormatting.GOLD));
        player.level().playSound(null, player.blockPosition(), NoirmSounds.TRIGRAM_FULL.get(), SoundSource.PLAYERS, 1f, 1f);
    }

    // ================================================================ what counts

    /** {@code player} turned a blow of {@code by}'s away ({@code TrainingSystem}): the lesson counts it, and so does the body, alone. */
    public static void turned(net.minecraft.world.entity.player.Player who, LivingEntity by) {
        if (!(who instanceof ServerPlayer player)) {
            return;
        }
        Running run = RUNNING.get(player.getUUID());
        if (run != null && run.lesson.goal == Goal.TURNED) {
            run.count++;
        }
        ShinobiData d = data(player);
        if (d == null || !d.eyes().hasByakugan() || !d.eyes().isActive() || d.jutsu().knows(Byakugan.ROTATION)) {
            return;
        }
        int alone = ClanDeeds.add(player, "Turned", by != null && CombatSystem.isBehind(by, player) ? 3 : 1);
        if (alone >= ALONE_ROTATION && d.jutsu().learn(Byakugan.ROTATION, false)) {
            player.sendSystemMessage(Component.translatable("clan.noirm.alone.rotation").withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC));
            learned(player, d, Byakugan.ROTATION);
        }
    }

    /** The eye reached {@code level}: from the second on the 64 palms stop being a secret to it. */
    public static void eyeGrew(ServerPlayer player, int level) {
        ShinobiData d = data(player);
        if (d != null && level >= ALONE_PALMS_LEVEL && d.jutsu().learn(Byakugan.SIXTY_FOUR_PALMS, false)) {
            player.sendSystemMessage(Component.translatable("clan.noirm.alone.palms").withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC));
            learned(player, d, Byakugan.SIXTY_FOUR_PALMS);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void lessonHit(LivingDamageEvent event) {
        if (RUNNING.isEmpty() || event.getEntity().level().isClientSide()) {
            return;
        }
        for (Map.Entry<UUID, Running> e : RUNNING.entrySet()) {
            Running run = e.getValue();
            if (event.getEntity().getUUID().equals(e.getKey()) && event.getSource().getEntity() == run.teacher) {
                run.hits++;
            } else if (event.getEntity() == run.teacher && event.getSource().getEntity() instanceof ServerPlayer p && p.getUUID().equals(e.getKey()) && run.lesson.goal == Goal.PALMS) {
                run.count++;
            }
        }
    }

    @SubscribeEvent
    public static void lessonTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || RUNNING.isEmpty() || !(event.player instanceof ServerPlayer player) || player.tickCount % 5 != 0) {
            return;
        }
        Running run = RUNNING.get(player.getUUID());
        if (run == null) {
            return;
        }
        if (!Spar.sparring(player)) {
            RUNNING.remove(player.getUUID());
            return;
        }
        int come = come(run), left = (int) Math.max(0, (run.until - player.level().getGameTime()) / 20);
        run.count = run.lesson.goal == Goal.GATES ? come : run.count;
        if (player.tickCount % 20 == 0) {
            player.displayClientMessage(Component.translatable("clan.noirm.lesson.bar." + run.lesson.goal.name().toLowerCase(java.util.Locale.ROOT), Math.min(come, run.lesson.amount), run.lesson.amount, left)
                    .withStyle(run.lesson.goal == Goal.UNTOUCHED && come >= run.lesson.amount ? ChatFormatting.RED : ChatFormatting.AQUA), true);
        }
        if (run.lesson.goal == Goal.UNTOUCHED ? come > run.lesson.amount : left <= 0 && come < run.lesson.amount) {
            Spar.finish(player, false);
        } else if (run.lesson.goal == Goal.UNTOUCHED ? left <= 0 : come >= run.lesson.amount) {
            Spar.finish(player, true);
        }
    }

    /** The lessons {@code teacher} has for {@code player} now. */
    static List<Lesson> from(ServerPlayer player, ClanPeople.Part teacher) {
        return java.util.Arrays.stream(Lesson.values()).filter(l -> l.teacher == teacher && open(player, l)).toList();
    }

    @SubscribeEvent
    public static void lessonsStopped(ServerStoppedEvent event) {
        RUNNING.clear();
    }
}
