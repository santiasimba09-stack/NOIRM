package com.noirm.clanlife;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.dojutsu.Izanami;
import com.noirm.dojutsu.Sharingan;
import com.noirm.entity.SparringNinja;
import com.noirm.gametest.TestWorld;
import com.noirm.genjutsu.GenjutsuMinds;
import com.noirm.heart.Asks;
import com.noirm.heart.Heart;
import com.noirm.heart.HeartData;

import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import com.noirm.bounty.NinjaClass;
import com.noirm.vfx.Vfx;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Itachi teaches those who have beaten him, or lived through him. Two nights after it he comes with the crows and tests
 * you: get out of his illusion by yourself, then tell which of five of him is there. After that he waits at the shrine
 * at night (where there is none, he comes to you): one lesson a night. He is ill; bring him what a medic asks for and he
 * may walk with you.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class NightVisits {
    /** How far you have come with him. */
    public static final int STRANGER = 0, MARKED = 1, PUPIL = 2, TOGETHER = 3;
    /** Nights until he comes the first time, comes back after a failed test, and between lessons. */
    public static final int FIRST = 2, AGAIN = 2, NEXT = 1;
    /** Somebody who fought him and is alive this long after the last blow has lived through him. */
    public static final int LIVED = 1200;
    /** His illusion in the test, and in the lesson that has to go faster. */
    public static final int DREAM = 700, FAST_DREAM = 400;
    public static final int COPIES = 5, WRONG = 2;
    /** An illusion you've learned to look through: this long at what is wrong in it; a finger instead of your eyes costs this much more; worn eyes. */
    public static final int STILL_STARE = 13;
    public static final float FINGER_COST = 0.5f, LASTING = 0.8f;
    /** The waves that run at closed eyes, and how far you may flinch. */
    private static final int WAVES = 7, WAVE = 40;
    private static final double FLINCH = 0.7;
    private static final int ILL_AFTER = 3;
    private static final int SHRINE_RANGE = 3000, AT_SHRINE = 34;
    private static final ResourceLocation CROWS = Noirm.id("sharingan_crows"), TREE = Noirm.id("tree_binding_death");

    /** What he teaches, in the order he offers it. */
    public enum Lesson {
        STILL_MIND(d -> true),
        POINTED(d -> d.jutsu().knows(Sharingan.GENJUTSU)),
        CROW_STEP(d -> d.jutsu().knows(Noirm.id("universal/substitution"))),
        LASTING(d -> d.eyes().hasMangekyo()),
        IZANAMI(d -> d.eyes().sharinganStage() >= 3 && !d.jutsu().knows(Izanami.JUTSU));

        private final Predicate<ShinobiData> can;

        Lesson(Predicate<ShinobiData> can) {
            this.can = can;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private enum Phase { WAITS, DREAM, WHICH, POINTED, SPAR, EYES_CLOSED }

    /** One night with him. */
    private static final class Visit {
        final SparringNinja he;
        final List<SparringNinja> copies = new ArrayList<>();
        Phase phase = Phase.WAITS;
        Lesson lesson;
        long since;
        long until;
        int wrong;
        Vec3 anchor;

        Visit(SparringNinja he, long now) {
            this.he = he;
            since = now;
        }
    }

    private static final Map<UUID, Visit> VISITS = new HashMap<>();
    /** When each player last traded blows with him (game time). */
    private static final Map<UUID, Long> FOUGHT = new HashMap<>();

    private NightVisits() {}

    // ================================================================ what is remembered

    private static CompoundTag of(Player player) {
        CompoundTag deeds = ClanDeeds.of(player);
        if (!deeds.contains("Itachi")) {
            deeds.put("Itachi", new CompoundTag());
        }
        return deeds.getCompound("Itachi");
    }

    public static int stage(Player player) {
        return of(player).getInt("Stage");
    }

    public static void setStage(ServerPlayer player, int stage) {
        end(player, false);
        CompoundTag tag = of(player);
        tag.putInt("Stage", stage);
        tag.putLong("Next", ClanDeeds.day(player));
        if (stage == STRANGER) {
            ClanDeeds.of(player).remove("Itachi");
        }
    }

    public static boolean knows(LivingEntity one, Lesson lesson) {
        return one instanceof Player player && !player.level().isClientSide() && ClanDeeds.of(player).getCompound("Itachi").getBoolean(lesson.key());
    }

    public static void learn(ServerPlayer player, Lesson lesson) {
        of(player).putBoolean(lesson.key(), true);
        if (lesson == Lesson.IZANAMI) {
            ShinobiCapability.get(player).ifPresent(d -> d.jutsu().learn(Izanami.JUTSU, false));
        }
        player.sendSystemMessage(Component.translatable("itachi.noirm.learned", Component.translatable("itachi.noirm.lesson." + lesson.key())).withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.translatable("itachi.noirm.lesson." + lesson.key() + ".got").withStyle(ChatFormatting.GRAY));
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7f, 0.7f);
    }

    /** The lessons {@code player} could have tonight. */
    static List<Lesson> open(ServerPlayer player) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        List<Lesson> out = new ArrayList<>();
        for (Lesson lesson : Lesson.values()) {
            if (data != null && !knows(player, lesson) && lesson.can.test(data)) {
                out.add(lesson);
            }
        }
        return out;
    }

    private static int learned(Player player) {
        int n = 0;
        for (Lesson lesson : Lesson.values()) {
            n += knows(player, lesson) ? 1 : 0;
        }
        return n;
    }

    // ================================================================ how he takes notice

    /** He has seen what you are; he comes in {@link #FIRST} nights. {@code how}: "beat", "lived" or "night". */
    public static void mark(ServerPlayer player, String how) {
        FOUGHT.remove(player.getUUID());
        if (stage(player) != STRANGER) {
            return;
        }
        CompoundTag tag = of(player);
        tag.putInt("Stage", MARKED);
        tag.putString("How", how);
        tag.putLong("Next", ClanDeeds.day(player) + FIRST);
        player.sendSystemMessage(Component.translatable("itachi.noirm.feather").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    /**
     * The blow that would have finished him: the first time, what you beat was only crows. True when it was (nothing more
     * should happen to that body).
     */
    public static boolean onlyCrows(SparringNinja ninja, LivingEntity victor) {
        if (!(victor instanceof ServerPlayer player) || stage(player) != STRANGER || !Visitors.who(ninja).equals(Visitors.ITACHI)) {
            return false;
        }
        player.sendSystemMessage(Component.translatable("itachi.noirm.only_crows").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        ninja.stopFighting();
        Visitors.crowsAway(ninja);
        mark(player, "beat");
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void itachiFalls(LivingDeathEvent event) {
        if (event.getEntity() instanceof SparringNinja n && !n.level().isClientSide() && event.getSource().getEntity() instanceof ServerPlayer player && stage(player) == STRANGER
                && Visitors.who(n).equals(Visitors.ITACHI)) {
            n.setHealth(n.getMaxHealth() * 0.5f);
            event.setCanceled(true);
            onlyCrows(n, player);
        } else if (event.getEntity() instanceof ServerPlayer player) {
            FOUGHT.remove(player.getUUID());
            Visit visit = VISITS.get(player.getUUID());
            if (visit != null) {
                end(player, true);
            }
        }
    }

    @SubscribeEvent
    public static void blowsWithItachi(LivingDamageEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        ServerPlayer player = event.getEntity() instanceof ServerPlayer p ? p : event.getSource().getEntity() instanceof ServerPlayer p ? p : null;
        LivingEntity other = player == event.getEntity() ? event.getSource().getEntity() instanceof LivingEntity l ? l : null : event.getEntity();
        if (player != null && other != null && Visitors.who(other).equals(Visitors.ITACHI) && stage(player) == STRANGER) {
            FOUGHT.put(player.getUUID(), player.level().getGameTime());
        }
    }

    // ================================================================ the night

    @SubscribeEvent
    public static void nightVisitTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        Visit visit = VISITS.get(player.getUUID());
        if (visit != null) {
            tick(player, visit);
            return;
        }
        if (player.tickCount % 40 != 21 || player.tickCount < 300) {
            return;
        }
        Long fought = FOUGHT.get(player.getUUID());
        if (fought != null && player.level().getGameTime() - fought > LIVED && player.isAlive()) {
            mark(player, "lived");
        }
        int stage = stage(player);
        if (stage == STRANGER || TestWorld.isTestServer(player.server) || player.isSpectator()) {
            return;
        }
        long day = ClanDeeds.day(player);
        CompoundTag tag = of(player);
        if (stage == TOGETHER) {
            if (day >= tag.getLong("Next") && HouseOrders.calm(player)) { // what is left he shows you on the road
                tag.putLong("Next", day + 5);
                open(player).stream().findFirst().ifPresent(l -> learn(player, l));
            }
            return;
        }
        ServerLevel level = player.serverLevel();
        if (level != player.server.overworld() || day < tag.getLong("Next") || !Visitors.dark(level) || !HouseOrders.calm(player) || !Visitors.about(level, Visitors.ITACHI)
                || stage == PUPIL && open(player).isEmpty() && tag.getBoolean("Healed") && tag.getBoolean("Asked")) {
            return;
        }
        ClanGrounds.Grounds hall = NakaHall.hallAt(level, player.blockPosition());
        ClanGrounds.Grounds shrine = stage == PUPIL ? shrine(level, player.blockPosition()) : null;
        if (shrine != null && hall != shrine && !shrineSpot(shrine).closerThan(player.blockPosition(), AT_SHRINE)) {
            if (tag.getLong("Told") != day) {
                tag.putLong("Told", day);
                messenger(player, shrineSpot(shrine));
            }
            return;
        }
        if (hall == null && Math.abs(level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, player.getBlockX(), player.getBlockZ()) - player.getY()) > 5) {
            return; // he doesn't come into your mine
        }
        begin(player);
    }

    private static ClanGrounds.Grounds shrine(ServerLevel level, BlockPos from) {
        ClanGrounds.Grounds best = null;
        for (ClanGrounds.Grounds g : ClanGrounds.of(level).all()) {
            if ((g.clan.equals(ClanGrounds.SHRINE) || g.clan.equals(ClanGrounds.UCHIHA)) && g.near(from, SHRINE_RANGE) && (best == null || g.centre.distSqr(from) < best.centre.distSqr(from))) {
                best = g;
            }
        }
        return best;
    }

    private static BlockPos shrineSpot(ClanGrounds.Grounds g) {
        BlockPos at = g.spot("shrine");
        return at == null ? g.centre : at;
    }

    /** One crow, that looks at you and flies off towards where he waits. */
    private static void messenger(ServerPlayer player, BlockPos to) {
        Vec3 way = Vec3.atCenterOf(to).subtract(player.position()).multiply(1, 0, 1);
        Vec3 from = player.getEyePosition().add(way.normalize().scale(3)).add(0, 1, 0);
        Visitors.crows(player.serverLevel(), from, from.add(way.normalize().scale(24)).add(0, 9, 0), 5);
        double a = Math.toDegrees(Math.atan2(way.z, way.x)) + 90;
        int eighth = Math.floorMod((int) Math.round(a / 45), 8);
        player.sendSystemMessage(Component.translatable("itachi.noirm.messenger", Component.translatable("itachi.noirm.way." + eighth), (int) Math.round(way.length() / 10) * 10)
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    /** He comes now. False when there's nowhere for him to stand. (command and tests) */
    public static boolean begin(ServerPlayer player) {
        end(player, false);
        Vec3 at = Visitors.place(player, 6, 9, true);
        SparringNinja he = at == null ? null : Visitors.come(player, Visitors.ITACHI, at);
        if (he == null) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        Visitors.crows(level, at.add(0, 12, 0), at.add(0, 1, 0), 30);
        VISITS.put(player.getUUID(), new Visit(he, level.getGameTime()));
        player.playNotifySound(NoirmSounds.GENJUTSU_CROWS.get(), SoundSource.NEUTRAL, 0.7f, 0.9f);
        ClanPeople.say(player, he, stage(player) >= PUPIL ? "itachi.noirm.back." + player.getRandom().nextInt(3) : "itachi.noirm.comes");
        return true;
    }

    private static void end(ServerPlayer player, boolean quiet) {
        Visit visit = VISITS.remove(player.getUUID());
        if (visit != null) {
            if (visit.phase == Phase.DREAM) {
                GenjutsuMinds.release(player, false);
            }
            if (Spar.sparring(player) && Spar.between(player, visit.he)) {
                Spar.finish(player, false);
            }
            visit.copies.forEach(Visitors::crowsAway);
            Visitors.crowsAway(visit.he);
        }
    }

    /** The night is over: {@code line} is the last he says, and he comes back in {@code nights}. */
    private static void leave(ServerPlayer player, Visit visit, String line, int nights) {
        ClanPeople.say(player, visit.he, line);
        of(player).putLong("Next", ClanDeeds.day(player) + nights);
        end(player, false);
    }

    private static void tick(ServerPlayer player, Visit visit) {
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime(), in = now - visit.since;
        if (!Visitors.here(visit.he) || visit.he.level() != level || visit.he.distanceTo(player) > 60) {
            end(player, true);
            return;
        }
        if (visit.phase != Phase.SPAR && visit.phase != Phase.WHICH && visit.phase != Phase.POINTED) {
            Visitors.look(visit.he, player.getEyePosition());
        }
        switch (visit.phase) {
            case WAITS -> {
                if (in > 20 * 180 || !Visitors.dark(level) && !TestWorld.isTestServer(player.server) && in > 600) {
                    leave(player, visit, "itachi.noirm.waited", NEXT);
                }
            }
            case DREAM -> {
                if (!GenjutsuMinds.inScene(player)) {
                    boolean out = now < visit.until - 5;
                    if (visit.lesson != null) {
                        done(player, visit, out);
                    } else if (out) {
                        which(player, visit);
                    } else {
                        leave(player, visit, "itachi.noirm.test.asleep", AGAIN);
                    }
                }
            }
            case WHICH -> {
                for (int i = 0; i < visit.copies.size(); i++) {
                    // the others look at where you were; only he looks at you
                    Visitors.look(visit.copies.get(i), visit.anchor);
                }
                Visitors.look(visit.he, player.getEyePosition());
                if (now > visit.until) {
                    leave(player, visit, "itachi.noirm.test.slow", AGAIN);
                }
            }
            case POINTED -> {
                Vec3 away = visit.he.position().subtract(player.position()).multiply(1, 0, 1).normalize();
                Visitors.face(visit.he, visit.he.getEyePosition().add(away.scale(4)));
                if (now > visit.until) {
                    done(player, visit, false);
                }
            }
            case SPAR -> {
                if (now > visit.until) {
                    Spar.finish(player, false);
                }
            }
            case EYES_CLOSED -> eyesClosed(player, visit, in);
        }
    }

    // ================================================================ talking

    static void spoken(ServerPlayer player, SparringNinja who, boolean struck) {
        Visit visit = VISITS.get(player.getUUID());
        if (visit == null) {
            return;
        }
        if (visit.phase == Phase.WHICH) {
            picked(player, visit, who);
        } else if (visit.phase == Phase.WAITS && who == visit.he && !struck) {
            if (stage(player) < PUPIL) {
                firstNight(player, visit, true);
            } else {
                lessons(player, visit);
            }
        }
    }

    private static void ask(ServerPlayer player, String page, List<Component> text, List<Component> options, IntConsumer answer) {
        Asks.ask(player, Asks.Mood.UCHIHA, Component.translatable("itachi.noirm.title"), text, options, index -> {
            Visit visit = VISITS.get(player.getUUID());
            if (visit != null && visit.phase == Phase.WAITS && Visitors.here(visit.he)) {
                answer.accept(index);
            }
        });
    }

    private static Component t(String key, Object... args) {
        return Component.translatable("itachi.noirm." + key, args);
    }

    private static void firstNight(ServerPlayer player, Visit visit, boolean why) {
        String how = of(player).getString("How");
        List<Component> options = why ? List.of(t("first.test"), t("first.why"), t("first.no")) : List.of(t("first.test"), t("first.no"));
        ask(player, "first", why ? List.of(t("first." + (how.isEmpty() ? "lived" : how)), t("first.offer")) : List.of(t("first.because.1"), t("first.because.2")), options, answer -> {
            if (answer == 0) {
                test(player);
            } else if (why && answer == 1) {
                firstNight(player, visit, false);
            } else {
                leave(player, visit, "itachi.noirm.first.later", NEXT);
            }
        });
    }

    /** The test begins: his illusion, and no help. (public for tests) */
    public static void test(ServerPlayer player) {
        Visit visit = VISITS.get(player.getUUID());
        if (visit != null) {
            dream(player, visit, CROWS, DREAM);
        }
    }

    private static void dream(ServerPlayer player, Visit visit, ResourceLocation scene, int ticks) {
        visit.phase = Phase.DREAM;
        visit.since = player.level().getGameTime();
        visit.until = visit.since + ticks;
        GenjutsuMinds.enterScene(visit.he, player, scene, ticks, null);
        player.playNotifySound(NoirmSounds.EYE_MANGEKYO.get(), SoundSource.PLAYERS, 0.8f, 0.7f);
    }

    /** Five of him in a ring round you, and only one is there. */
    private static void which(ServerPlayer player, Visit visit) {
        ServerLevel level = player.serverLevel();
        visit.phase = Phase.WHICH;
        visit.since = level.getGameTime();
        visit.until = visit.since + 20 * 60;
        visit.anchor = player.getEyePosition();
        visit.wrong = 0;
        int real = player.getRandom().nextInt(COPIES);
        double turn = player.getRandom().nextDouble() * Math.PI * 2;
        for (int i = 0; i < COPIES; i++) {
            double a = turn + i * Math.PI * 2 / COPIES;
            Vec3 at = null;
            for (double r = 6; r >= 2.5 && at == null; r -= 0.7) {
                at = Visitors.stand(level, player.position().add(Math.cos(a) * r, 0, Math.sin(a) * r));
            }
            if (at == null) {
                continue;
            }
            SparringNinja body = visit.he;
            if (i == real) {
                body.moveTo(at.x, at.y, at.z);
            } else {
                body = Visitors.come(player, Visitors.ITACHI, at);
                if (body == null) {
                    continue;
                }
                visit.copies.add(body);
            }
            Visitors.face(body, visit.anchor);
            Visitors.crows(level, at.add(0, 8, 0), at.add(0, 1, 0), 12);
        }
        ClanPeople.say(player, visit.he, "itachi.noirm.test.which");
    }

    /** {@code who} was picked as the real one. */
    private static void picked(ServerPlayer player, Visit visit, SparringNinja who) {
        if (player.level().getGameTime() - visit.since < 15) {
            return;
        }
        if (who == visit.he) {
            CompoundTag tag = of(player);
            tag.putInt("Stage", PUPIL);
            visit.copies.forEach(Visitors::crowsAway);
            visit.copies.clear();
            Heart.love(player, 3f, "friend");
            leave(player, visit, shrine(player.serverLevel(), player.blockPosition()) == null ? "itachi.noirm.test.passed" : "itachi.noirm.test.passed_shrine", NEXT);
            return;
        }
        visit.copies.remove(who);
        Visitors.crowsAway(who);
        if (++visit.wrong >= WRONG) {
            leave(player, visit, "itachi.noirm.test.wrong", AGAIN);
        } else {
            player.displayClientMessage(t("test.not_him"), true);
        }
    }

    /** Tests: which body is really him, and one that isn't. */
    public static SparringNinja he(ServerPlayer player, boolean really) {
        Visit visit = VISITS.get(player.getUUID());
        return visit == null ? null : really ? visit.he : visit.copies.isEmpty() ? null : visit.copies.get(0);
    }

    private static void lessons(ServerPlayer player, Visit visit) {
        CompoundTag tag = of(player);
        List<Lesson> open = open(player);
        List<Component> options = new ArrayList<>();
        List<Runnable> then = new ArrayList<>();
        for (Lesson lesson : open.subList(0, Math.min(3, open.size()))) {
            options.add(t("lesson." + lesson.key()));
            then.add(() -> begin(player, visit, lesson));
        }
        boolean ill = learned(player) >= ILL_AFTER && !tag.getBoolean("Healed");
        if (ill && !tag.getBoolean("Knows")) {
            options.add(t("ill.ask"));
            then.add(() -> illness(player, visit));
        } else if (ill) {
            options.add(t(has(player) ? "ill.give" : "ill.what"));
            then.add(() -> {
                if (has(player)) {
                    heal(player, visit);
                } else {
                    illness(player, visit);
                }
            });
        }
        if (tag.getBoolean("Healed")) {
            options.add(t("join.ask"));
            then.add(() -> join(player, visit));
        }
        options.add(t("lesson.none"));
        then.add(() -> leave(player, visit, "itachi.noirm.first.later", NEXT));
        List<Component> text = new ArrayList<>();
        text.add(open.isEmpty() ? t(tag.getBoolean("Healed") ? "lessons.no_more_well" : "lessons.no_more") : t("lessons." + learned(player)));
        if (ill) {
            text.add(t("ill.cough"));
            player.level().playSound(null, visit.he.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.25f, 0.5f);
        }
        ask(player, "lessons", text, options, answer -> then.get(answer).run());
    }

    // ================================================================ the lessons

    /** Tonight it's {@code lesson}. (public for tests) */
    public static void begin(ServerPlayer player, Lesson lesson) {
        Visit visit = VISITS.get(player.getUUID());
        if (visit != null) {
            begin(player, visit, lesson);
        }
    }

    private static void begin(ServerPlayer player, Visit visit, Lesson lesson) {
        ServerLevel level = player.serverLevel();
        visit.lesson = lesson;
        visit.since = level.getGameTime();
        if (lesson != Lesson.IZANAMI) {
            ClanPeople.say(player, visit.he, "itachi.noirm.lesson." + lesson.key() + ".how");
        }
        switch (lesson) {
            case STILL_MIND -> dream(player, visit, TREE, FAST_DREAM);
            case POINTED -> {
                visit.phase = Phase.POINTED;
                visit.until = visit.since + 20 * 60;
                ShinobiCapability.get(player).ifPresent(d -> d.jutsu().setCooldown(Sharingan.GENJUTSU, 0));
            }
            case CROW_STEP -> {
                visit.phase = Phase.SPAR;
                visit.until = visit.since + 20 * 90;
                float strength = Mth.clamp(NinjaClass.power(player) * 1.1f, 30f, 225f); // as strong as it takes, no more
                visit.he.setCombatStats(strength, strength);
                Visitors.still(visit.he, false);
                Spar.start(player, visit.he, won -> {
                    Visit still = VISITS.get(player.getUUID());
                    if (still == visit && visit.phase == Phase.SPAR) {
                        done(player, visit, visit.wrong < 0);
                    }
                });
            }
            case LASTING -> {
                visit.phase = Phase.EYES_CLOSED;
                visit.anchor = player.position();
            }
            case IZANAMI -> truth(player, visit);
        }
    }

    /** {@code good}: they have it. Either way that's all for tonight. */
    private static void done(ServerPlayer player, Visit visit, boolean good) {
        Lesson lesson = visit.lesson;
        visit.copies.forEach(Visitors::crowsAway);
        visit.copies.clear();
        if (visit.phase == Phase.SPAR) {
            Visitors.still(visit.he, true);
        }
        visit.phase = Phase.WAITS;
        if (good) {
            learn(player, lesson);
        }
        leave(player, visit, "itachi.noirm.lesson." + lesson.key() + (good ? ".good" : ".bad"), NEXT);
    }

    /**
     * {@code caster} points at somebody whose eyes they don't meet: the pupil who knows how pays half as much again and
     * catches them all the same. True: go on as if their eyes had met. (from the Sharingan's genjutsu)
     */
    public static boolean pointed(LivingEntity caster, LivingEntity target, float cost) {
        if (!(caster instanceof ServerPlayer player) || !knows(player, Lesson.POINTED)) {
            return false;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || !player.getAbilities().instabuild && !data.tryConsumeChakra(cost * FINGER_COST)) {
            return false;
        }
        player.displayClientMessage(t("pointed", target.getDisplayName()), true);
        return true;
    }

    /** The lesson itself: he has his back to them, and they point. True when it was him (the jutsu ends there). */
    public static boolean pointedAtHim(LivingEntity caster, LivingEntity target) {
        Visit visit = caster instanceof ServerPlayer ? VISITS.get(caster.getUUID()) : null;
        if (visit == null || target != visit.he) {
            return false;
        }
        if (visit.phase == Phase.POINTED) {
            Vfx.burst((ServerLevel) visit.he.level(), Vfx.ring(0xE00010, 1.4f, 12), visit.he.getEyePosition(), 1, 0, 0);
            done((ServerPlayer) caster, visit, true);
        }
        return true;
    }

    /** {@code player} was gone when {@code attacker} struck. */
    public static void slipped(LivingEntity who, net.minecraft.world.entity.Entity attacker) {
        Visit visit = who instanceof ServerPlayer ? VISITS.get(who.getUUID()) : null;
        if (visit != null && visit.phase == Phase.SPAR && attacker == visit.he) {
            visit.wrong = -1;
            ServerPlayer player = (ServerPlayer) who;
            player.server.tell(new net.minecraft.server.TickTask(player.server.getTickCount(), () -> Spar.finish(player, true)));
        }
    }

    /** Crows where a log would have been: they fly in the face of whoever struck. */
    public static void crowStep(ServerLevel level, LivingEntity who, net.minecraft.world.entity.Entity attacker, Vec3 from, Vec3 to) {
        Visitors.crows(level, from.add(0, 1, 0), to.add(0, 1, 0), 22);
        if (attacker instanceof LivingEntity living) {
            living.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.BLINDNESS, 40, 0, false, false));
            CombatSystem.stun(living, 16);
        }
    }

    /** Eyes shut and still, whatever comes at you. */
    private static void eyesClosed(ServerPlayer player, Visit visit, long in) {
        ServerLevel level = player.serverLevel();
        if (in < 40) {
            visit.anchor = player.position(); // time to settle
            return;
        }
        if (player.position().distanceTo(visit.anchor) > FLINCH || player.swinging || Sharingan.activeStage(player) > 0) {
            done(player, visit, false);
            return;
        }
        long t = in - 40;
        if (t % WAVE == 0 && t / WAVE < WAVES) {
            double a = player.getRandom().nextDouble() * Math.PI * 2;
            Vec3 at = Visitors.stand(level, player.position().add(Math.cos(a) * 11, 0, Math.sin(a) * 11));
            SparringNinja one = at == null ? null : Visitors.come(player, Visitors.ITACHI, at);
            if (one != null) {
                visit.copies.add(one);
                level.playSound(null, one.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1f, 0.6f);
            }
        }
        for (SparringNinja one : List.copyOf(visit.copies)) {
            Vec3 d = player.position().subtract(one.position());
            Visitors.face(one, player.getEyePosition());
            if (d.length() < 1.5) {
                visit.copies.remove(one);
                Visitors.crows(level, one.position().add(0, 1, 0), player.position().add(d.normalize().scale(8)).add(0, 3, 0), 20);
                player.playNotifySound(NoirmSounds.GENJUTSU_CROWS.get(), SoundSource.HOSTILE, 1f, 1.1f);
                one.discard();
            } else {
                Vec3 next = one.position().add(d.normalize().scale(0.42));
                Vec3 floor = Visitors.stand(level, next);
                one.moveTo(next.x, floor == null ? next.y : floor.y, next.z);
            }
        }
        if (t > (long) WAVE * WAVES + 30) {
            done(player, visit, true);
        }
    }

    /** Izanami lets nobody go who lies about what they did: he asks you first. */
    private static void truth(ServerPlayer player, Visit visit) {
        ask(player, "truth", List.of(t("truth.1"), t("truth.2")), List.of(t("truth.hated"), t("truth.late"), t("truth.nothing")), answer -> {
            HeartData heart = Heart.of(player);
            boolean honest = switch (answer) {
                case 0 -> heart.hate() >= 12;
                case 1 -> true;
                default -> heart.hate() < 5 && heart.love() >= 40;
            };
            done(player, visit, honest);
        });
    }

    // ================================================================ his illness

    private static List<Item> medicine() {
        return List.of(com.noirm.pills.PillItems.BLOOD_PILL.get(), com.noirm.medical.MedicalItems.ANTIDOTE.get(), Items.HONEY_BOTTLE);
    }

    private static boolean has(ServerPlayer player) {
        return medicine().stream().allMatch(i -> player.getInventory().countItem(i) > 0);
    }

    private static void illness(ServerPlayer player, Visit visit) {
        of(player).putBoolean("Knows", true);
        ask(player, "ill", List.of(t("ill.1"), t("ill.2")), List.of(t("ill.bring"), t("ill.leave")), answer -> {
            if (answer == 0) {
                ClanPeople.say(player, visit.he, "itachi.noirm.ill.list");
            }
            leave(player, visit, "itachi.noirm.first.later", NEXT);
        });
    }

    private static void heal(ServerPlayer player, Visit visit) {
        for (Item item : medicine()) {
            player.getInventory().clearOrCountMatchingItems(s -> s.is(item), 1, player.inventoryMenu.getCraftSlots());
        }
        of(player).putBoolean("Healed", true);
        Heart.love(player, 10f, "friend");
        player.level().playSound(null, visit.he.blockPosition(), SoundEvents.HONEY_DRINK, SoundSource.NEUTRAL, 1f, 0.9f);
        ask(player, "healed", List.of(t("healed.1"), t("healed.2")), List.of(t("join.ask"), t("lesson.none")), answer -> {
            if (answer == 0) {
                join(player, visit);
            } else {
                leave(player, visit, "itachi.noirm.first.later", NEXT);
            }
        });
    }

    private static void join(ServerPlayer player, Visit visit) {
        CompoundTag tag = of(player);
        if (Heart.of(player).isDark()) {
            leave(player, visit, "itachi.noirm.join.dark", 5);
            return;
        }
        ClanPeople.say(player, visit.he, "itachi.noirm.join.yes");
        if (Visitors.walksWith(player, visit.he, Visitors.ITACHI)) {
            VISITS.remove(player.getUUID());
            tag.putInt("Stage", TOGETHER);
            tag.putLong("Next", ClanDeeds.day(player) + 5);
        } else {
            leave(player, visit, "itachi.noirm.join.full", NEXT);
        }
    }

    /** For the command: "comes" (tonight), "pupil", "ill" or "forget". */
    public static boolean force(ServerPlayer player, String what) {
        switch (what) {
            case "forget" -> setStage(player, STRANGER);
            case "pupil" -> setStage(player, PUPIL);
            case "ill" -> {
                setStage(player, PUPIL);
                for (Lesson lesson : new Lesson[] {Lesson.STILL_MIND, Lesson.POINTED, Lesson.CROW_STEP}) {
                    of(player).putBoolean(lesson.key(), true);
                }
            }
            default -> {
                if (stage(player) == STRANGER) {
                    setStage(player, MARKED);
                }
            }
        }
        return what.equals("forget") || begin(player);
    }

    @SubscribeEvent
    public static void nightVisitsStopped(ServerStoppedEvent event) {
        VISITS.clear();
        FOUGHT.clear();
    }
}
