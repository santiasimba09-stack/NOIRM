package com.noirm.clanlife;

import com.noirm.Noirm;
import com.noirm.bounty.NinjaClass;
import com.noirm.clan.Nature;
import com.noirm.economy.Ryo;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Asks;
import com.noirm.heart.Heart;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.vfx.Vfx;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The night the heir is stolen. Ninjas of the Cloud take the child of the main house (or you, if you are of that house and
 * sleep there) to a fire some way off, and by midnight a letter comes: a life for the child, before dawn. The council has
 * an answer ready, and it carries the mark. A player of the branch is asked for that life and can give it, fake it, run
 * from it, or bring the child back before anybody has to pay. Everyone else can be hired for the last of these. If dawn
 * comes first, the teacher from the branch walks to the gate instead.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class StolenNight {
    public static final int FIRST_DAY = 12;
    public static final float CHANCE = 0.06f, CHANCE_FOR_KIN = 0.12f;
    /** When they climb the wall, when the letter comes, and when it is too late. */
    public static final long CLIMB = 13400, LETTER = 15600, DAWN = 23000;
    public static final int NEAREST = 140, FARTHEST = 200, THEIR_NUMBER = 4;
    /** What the house pays a stranger; the respect in it for one of their own. */
    public static final int PAY = 1400, RESPECT = 35;
    /** Chance that a false body fools the Cloud, and what helps. */
    public static final float FAKE = 0.3f;
    public static final int DEAD_DAYS = 10;
    /** On the ground: it is this night; how it ended. */
    static final String NIGHT = "affair_night", HAPPENED = "affair", WON = "affair_won", LOST = "affair_lost";
    private static final String TAG = "NoirmCloud", CHILD = "NoirmStolen", HIRED = "StolenNight", CHOSE = "StolenChose";

    private static final class Camp {
        final List<SparringNinja> guards = new ArrayList<>();
        SparringNinja child;
        ServerPlayer you;
        boolean up;
    }

    private static final Map<Long, Camp> CAMPS = new HashMap<>();
    private static final Set<Long> ROLLED = new HashSet<>();

    private StolenNight() {}

    // ================================================================ the clock

    @SubscribeEvent
    public static void stolenTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.getGameTime() % 20 != 6 || level != level.getServer().overworld()) {
            return;
        }
        long time = level.getDayTime() % 24000L, day = level.getDayTime() / 24000L;
        for (ClanGrounds.Grounds g : List.copyOf(ClanGrounds.of(level).all())) {
            if (!g.clan.equals(ClanGrounds.HYUGA) || g.gone()) {
                continue;
            }
            if (g.has(NIGHT)) {
                run(level, g, day, time);
            } else if (!g.has(HAPPENED) && time >= CLIMB && time < CLIMB + 40 && day >= FIRST_DAY && ROLLED.add(day * 31 + g.centre.asLong())
                    && !com.noirm.gametest.TestWorld.isTestServer(level.getServer())) {
                List<ServerPlayer> near = near(level, g, 160);
                boolean kin = near.stream().anyMatch(CagedSeal::hyuga);
                if (!near.isEmpty() && level.random.nextFloat() < (kin ? CHANCE_FOR_KIN : CHANCE)) {
                    begin(level, g, level.random);
                }
            }
        }
    }

    private static List<ServerPlayer> near(ServerLevel level, ClanGrounds.Grounds g, int range) {
        return level.players().stream().filter(p -> !p.isSpectator() && g.near(p.blockPosition(), range)).toList();
    }

    /** Over the wall. */
    public static void begin(ServerLevel level, ClanGrounds.Grounds g, RandomSource random) {
        ClanGrounds all = ClanGrounds.of(level);
        double angle = random.nextDouble() * Math.PI * 2, far = NEAREST + random.nextInt(FARTHEST - NEAREST);
        all.put(g.clan, g.centre, "camp", g.centre.offset((int) (Math.cos(angle) * far), 0, (int) (Math.sin(angle) * far)));
        all.put(g.clan, g.centre, "stolen_on", new BlockPos((int) (level.getDayTime() / 24000L), 0, 0));
        all.unmark(g, WON);
        all.unmark(g, LOST);
        all.unmark(g, "letter");
        all.mark(g, HAPPENED);
        all.mark(g, NIGHT);
        all.mark(g, "away:heir");
        Camp camp = new Camp();
        CAMPS.put(g.centre.asLong(), camp);
        SparringNinja heir = ClanPeople.body(g, ClanPeople.Part.HEIR);
        if (heir != null) {
            Vfx.burst(level, Vfx.smoke(0x30343C, 1.1f, 24), heir.position().add(0, 0.8, 0), 12, 0.5, 0.03);
            heir.discard();
        }
        for (ServerPlayer p : near(level, g, 200)) {
            ClanDeeds.of(p).remove(CHOSE);
            ClanDeeds.of(p).remove(HIRED);
            boolean inside = g.near(p.blockPosition(), 40);
            if (inside && p.isSleeping() && CagedSeal.mainHouse(p) && camp.you == null) {
                camp.you = p; // it's you they came for
                continue;
            }
            p.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.AMBIENT, 2f, 0.6f);
            p.playNotifySound(SoundEvents.WARDEN_NEARBY_CLOSE, SoundSource.AMBIENT, 0.8f, 0.7f);
            p.sendSystemMessage(Component.translatable("clan.noirm.stolen.scream").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
            if (CagedSeal.mainHouse(p)) {
                hire(p, g, "main");
            }
        }
        if (camp.you != null) {
            take(level, g, camp);
        }
    }

    /** You wake up with a bag over your head, by a fire you don't know. */
    private static void take(ServerLevel level, ClanGrounds.Grounds g, Camp camp) {
        ServerPlayer you = camp.you;
        BlockPos at = g.spot("camp");
        level.getChunk(at); // (they carry you a long way)
        BlockPos ground = ClanPeople.surface(level, at);
        if (ground == null) {
            return;
        }
        you.stopSleepInBed(true, true);
        you.teleportTo(level, ground.getX() + 0.5, ground.getY(), ground.getZ() + 2.5, 180, 30);
        you.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 120, 0, false, false));
        you.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200, 5, false, false));
        you.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 1, false, false));
        you.sendSystemMessage(Component.translatable("clan.noirm.stolen.you.1").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
        you.sendSystemMessage(Component.translatable("clan.noirm.stolen.you.2").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        ClanDeeds.set(you, HIRED, true);
    }

    private static void run(ServerLevel level, ClanGrounds.Grounds g, long day, long time) {
        Camp camp = CAMPS.computeIfAbsent(g.centre.asLong(), k -> new Camp());
        BlockPos on = g.spot("stolen_on"), at = g.spot("camp");
        if (on == null || at == null || day > on.getX() || time >= DAWN || time < 1000 && day != on.getX()) {
            dawn(level, g, camp);
            return;
        }
        List<ServerPlayer> about = level.players().stream().filter(p -> !p.isSpectator() && Math.sqrt(p.blockPosition().distSqr(new BlockPos(at.getX(), p.getBlockY(), at.getZ()))) < 56).toList();
        if (!camp.up && !about.isEmpty()) {
            raise(level, g, camp, at, about);
        }
        if (camp.up && camp.guards.stream().allMatch(n -> !n.isAlive() || n.isRemoved() || n.isYielded())) {
            won(level, g, camp, about);
            return;
        }
        if (time >= LETTER && !g.has("letter")) {
            ClanGrounds.of(level).mark(g, "letter");
            for (ServerPlayer p : near(level, g, 220)) {
                p.sendSystemMessage(Component.translatable("clan.noirm.stolen.letter").withStyle(ChatFormatting.DARK_RED));
                if (CagedSeal.sealed(p) && !ClanDeeds.of(p).contains(CHOSE) && p != camp.you) {
                    council(p, g, true);
                } else if (!CagedSeal.hyuga(p) && g.near(p.blockPosition(), 90) && !ClanDeeds.has(p, HIRED)) {
                    hire(p, g, "guest");
                }
            }
        }
        for (ServerPlayer p : level.players()) {
            if (ClanDeeds.has(p, HIRED) && p.tickCount / 20 % 6 == 0) {
                double dx = at.getX() - p.getX(), dz = at.getZ() - p.getZ();
                int far = (int) Math.sqrt(dx * dx + dz * dz);
                if (far > 24 && far < 600) {
                    p.displayClientMessage(Component.translatable("clan.noirm.stolen.trail", Component.translatable("clan.noirm.dir." + HouseOrders.direction(p.blockPosition(), at.getX(), at.getZ())), far / 10 * 10,
                            Math.max(0, (DAWN - time) / 1200)).withStyle(ChatFormatting.AQUA), true);
                }
            }
        }
    }

    // ================================================================ the camp

    private static void raise(ServerLevel level, ClanGrounds.Grounds g, Camp camp, BlockPos at, List<ServerPlayer> about) {
        BlockPos fire = ClanPeople.surface(level, at);
        if (fire == null || !level.isPositionEntityTicking(fire)) {
            return;
        }
        camp.up = true;
        level.setBlockAndUpdate(fire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, false));
        for (int[] log : new int[][] {{3, 0}, {-3, 0}, {0, -3}}) {
            BlockPos seat = ClanPeople.surface(level, fire.offset(log[0], 0, log[1]));
            if (seat != null && Math.abs(seat.getY() - fire.getY()) < 3) {
                level.setBlockAndUpdate(seat, Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, log[0] == 0 ? net.minecraft.core.Direction.Axis.X : net.minecraft.core.Direction.Axis.Z));
            }
        }
        float strength = Mth.clamp((float) about.stream().mapToDouble(NinjaClass::power).max().orElse(40) * 0.9f, 32f, 170f);
        for (int i = 0; i < THEIR_NUMBER; i++) {
            BlockPos spot = ClanPeople.surface(level, fire.offset(i % 2 == 0 ? 4 : -4, 0, i < 2 ? 3 : -3));
            SparringNinja n = ClanPeople.make(level, i == 0 ? "yotsuki" : null, spot == null ? fire : spot, i == 0 ? strength : strength * 0.55f);
            if (n != null) {
                n.learnNature(Nature.LIGHTNING, 1f);
                n.setJutsuSeed(level.random.nextLong());
                n.setCustomName(Component.translatable(i == 0 ? "clan.noirm.name.cloud_captain" : "clan.noirm.name.cloud"));
                n.setPersistenceRequired();
                n.makeResident(fire, 6);
                n.getPersistentData().putBoolean(TAG, true);
                if (level.addFreshEntity(n)) {
                    camp.guards.add(n);
                }
            }
        }
        if (camp.you == null) {
            SparringNinja child = ClanPeople.make(level, ClanGrounds.HYUGA, ClanPeople.surface(level, fire.offset(1, 0, 2)), 12);
            if (child != null) {
                child.setChild(true);
                child.setCustomName(ClanPeople.nameOf(g, ClanPeople.Part.HEIR));
                child.setNoAi(true);
                child.setInvulnerable(true);
                child.setPersistenceRequired();
                child.getPersistentData().putBoolean(CHILD, true);
                level.addFreshEntity(child);
                camp.child = child;
            }
        }
        for (ServerPlayer p : about) {
            p.sendSystemMessage(Component.translatable(p == camp.you ? "clan.noirm.stolen.you.3" : "clan.noirm.stolen.fire").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
    }

    private static void won(ServerLevel level, ClanGrounds.Grounds g, Camp camp, List<ServerPlayer> about) {
        ClanGrounds all = ClanGrounds.of(level);
        all.mark(g, WON);
        close(level, g, camp);
        for (ServerPlayer p : about) {
            boolean you = p == camp.you;
            ClanDeeds.set(p, "HeirSaved", true);
            ClanDeeds.of(p).remove(HIRED);
            if (CagedSeal.hyuga(p)) {
                HouseRespect.add(p, RESPECT);
            } else {
                Ryo.give(p, PAY);
                HouseRespect.set(p, Math.max(HouseRespect.get(p), 45)); // a guest who is always welcome
            }
            if (!you) {
                Heart.love(p, 10f, "saved");
                p.sendSystemMessage(Component.translatable("clan.noirm.stolen.child").withStyle(ChatFormatting.AQUA));
            }
            p.sendSystemMessage(Component.translatable(you ? "clan.noirm.stolen.you.free" : CagedSeal.hyuga(p) ? "clan.noirm.stolen.won" : "clan.noirm.stolen.paid", Ryo.text(PAY)).withStyle(ChatFormatting.GOLD));
            p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.7f, 1f);
        }
        WorldNews.post(level.getServer(), NewsTier.REGIONAL, "clan.noirm.news.stolen_won", about.isEmpty() ? Component.translatable("clan.noirm.news.someone") : about.get(0).getDisplayName());
    }

    /** The night is over one way or the other: the child is home, the strangers gone. */
    private static void close(ServerLevel level, ClanGrounds.Grounds g, Camp camp) {
        ClanGrounds all = ClanGrounds.of(level);
        all.unmark(g, NIGHT);
        all.unmark(g, "away:heir");
        CAMPS.remove(g.centre.asLong());
        if (camp.child != null && camp.child.isAlive()) {
            Vfx.burst(level, Vfx.smoke(0xE8F0FF, 0.9f, 20), camp.child.position().add(0, 0.7, 0), 14, 0.4, 0.03);
            camp.child.discard();
        }
        for (SparringNinja n : camp.guards) {
            if (n.isAlive() && !n.isRemoved() && !n.isYielded()) {
                Vfx.burst(level, Vfx.smoke(0x9098A8, 1.1f, 20), n.position().add(0, 0.9, 0), 10, 0.5, 0.03);
                n.discard();
            }
        }
    }

    /** Nobody brought the child back: somebody paid. */
    static void dawn(ServerLevel level, ClanGrounds.Grounds g, Camp camp) {
        ClanGrounds all = ClanGrounds.of(level);
        boolean given = g.has("given");
        all.mark(g, LOST);
        all.unmark(g, "given");
        close(level, g, camp);
        if (!given) {
            all.put(g.clan, g.centre, "dead:" + ClanPeople.Part.BRANCH.key(), new BlockPos((int) (level.getDayTime() / 24000L), 0, 0));
            SparringNinja teacher = ClanPeople.body(g, ClanPeople.Part.BRANCH);
            if (teacher != null) {
                teacher.discard();
            }
            WorldNews.post(level.getServer(), NewsTier.REGIONAL, "clan.noirm.news.stolen_lost", ClanPeople.nameOf(g, ClanPeople.Part.BRANCH));
        }
        for (ServerPlayer p : level.players()) {
            boolean hired = ClanDeeds.has(p, HIRED);
            ClanDeeds.of(p).remove(HIRED);
            if (given || !g.near(p.blockPosition(), 260) && !hired) {
                continue;
            }
            p.sendSystemMessage(Component.translatable("clan.noirm.stolen.lost", ClanPeople.nameOf(g, ClanPeople.Part.BRANCH)).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            if (CagedSeal.hyuga(p)) {
                Heart.hate(p, 10f, "teacher_died");
                if (hired) {
                    HouseRespect.add(p, -10);
                }
            }
        }
    }

    // ================================================================ what is asked of whom

    /** The head has nothing else on his mind tonight. */
    static boolean headSpeaks(ServerPlayer player, SparringNinja who, ClanGrounds.Grounds g) {
        if (!g.has(NIGHT)) {
            return false;
        }
        if (CagedSeal.sealed(player) && g.has("letter") && !ClanDeeds.of(player).contains(CHOSE)) {
            council(player, g, true);
        } else if (!ClanDeeds.has(player, HIRED)) {
            hire(player, g, CagedSeal.hyuga(player) ? "main" : "guest");
        } else {
            ClanPeople.say(player, who, "clan.noirm.stolen.go");
        }
        return true;
    }

    private static void hire(ServerPlayer player, ClanGrounds.Grounds g, String whom) {
        Asks.ask(player, Asks.Mood.HYUGA, HyugaPeople.text("clan.noirm.stolen.title"), HouseRespect.lines("clan.noirm.stolen.hire." + whom, 3, Ryo.text(PAY)),
                List.of(HyugaPeople.text("clan.noirm.stolen.hire.yes"), HyugaPeople.text("clan.noirm.not_now")), answer -> {
                    if (answer == 0 && g.has(NIGHT)) {
                        ClanDeeds.set(player, HIRED, true);
                    }
                });
    }

    /** They need a body with these eyes, and yours has the mark on it. */
    static void council(ServerPlayer player, ClanGrounds.Grounds g, boolean first) {
        // the last answer is also what closing the page means, so it's never one that can't be taken back
        List<String> answers = first ? List.of("back", "give", "fake", "run", "silent") : List.of("give", "run", "back");
        List<Component> options = answers.stream().map(o -> HyugaPeople.text("clan.noirm.council." + o)).toList();
        Asks.ask(player, Asks.Mood.DARK, HyugaPeople.text("clan.noirm.council.title"), HouseRespect.lines(first ? "clan.noirm.council" : "clan.noirm.council.caught", first ? 5 : 2), options, answer -> {
            if (!g.has(NIGHT)) {
                return;
            }
            switch (answers.get(answer)) {
                case "back" -> {
                    choose(player, "back");
                    ClanDeeds.set(player, HIRED, true);
                    player.sendSystemMessage(HyugaPeople.text("clan.noirm.council.back.go").copy().withStyle(ChatFormatting.AQUA));
                }
                case "give" -> Asks.ask(player, Asks.Mood.DARK, HyugaPeople.text("clan.noirm.council.title"), HouseRespect.lines("clan.noirm.council.sure", 3),
                        List.of(HyugaPeople.text("clan.noirm.council.sure.yes"), HyugaPeople.text("clan.noirm.council.sure.no")), sure -> {
                            if (sure == 0 && g.has(NIGHT)) {
                                giveLife(player, g);
                            } else {
                                council(player, g, first);
                            }
                        });
                case "fake" -> fake(player, g);
                case "run" -> flee(player, g);
                default -> player.displayClientMessage(HyugaPeople.text("clan.noirm.council.silent.after"), false); // (the head asks again if you go to him)
            }
        });
    }

    private static void choose(ServerPlayer player, String what) {
        ClanDeeds.of(player).putString(CHOSE, what);
    }

    /**
     * You go with them to the gate. Your heart stops, and the mark does what it was made for: it shuts your eyes for good and
     * lets go. A river has you after that; somewhere down it your heart begins again.
     */
    public static void giveLife(ServerPlayer player, ClanGrounds.Grounds g) {
        ServerLevel level = player.serverLevel();
        choose(player, "gave");
        ClanGrounds.of(level).mark(g, "given");
        ClanDeeds.set(player, "GaveLife", true);
        CagedSeal.scene(player, CagedSeal.Kind.GIVEN, 230, HouseRespect.lines("clan.noirm.council.gave", 5));
        level.getServer().tell(new net.minecraft.server.TickTask(level.getServer().getTickCount(), () -> LATER.put(player.getUUID(), level.getGameTime() + 190)));
    }

    /** Who wakes up by the river, and when. */
    private static final Map<UUID, Long> LATER = new HashMap<>();

    @SubscribeEvent
    public static void riverTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || LATER.isEmpty() || !(event.player instanceof ServerPlayer player) || LATER.getOrDefault(player.getUUID(), Long.MAX_VALUE) > player.level().getGameTime()) {
            return;
        }
        LATER.remove(player.getUUID());
        wakeUp(player);
    }

    static void wakeUp(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        ClanGrounds.Grounds g = ClanGrounds.of(level).nearest(ClanGrounds.HYUGA, player.blockPosition(), 400);
        BlockPos from = g == null ? player.blockPosition() : g.centre;
        BlockPos best = null;
        for (int i = 0; i < 24 && best == null; i++) {
            double a = level.random.nextDouble() * Math.PI * 2, far = 90 + level.random.nextInt(60);
            BlockPos at = from.offset((int) (Math.cos(a) * far), 0, (int) (Math.sin(a) * far));
            level.getChunk(at);
            BlockPos ground = ClanPeople.surface(level, at);
            best = ground != null && level.getBlockState(ground.below()).isSolid() && level.getFluidState(ground.below()).isEmpty() ? ground : null;
        }
        if (best != null) {
            player.teleportTo(level, best.getX() + 0.5, best.getY(), best.getZ() + 0.5, player.getYRot(), 60);
        }
        player.setHealth(4f);
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 140, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 2400, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 300, 1, false, false));
        HouseRespect.set(player, HouseRespect.MAX);
        CagedSeal.free(player);
        WorldNews.post(level.getServer(), NewsTier.REGIONAL, "clan.noirm.news.stolen_gave", player.getDisplayName());
    }

    /** A body with your face. If it fools them you are dead to everyone who has the sign, for a while. */
    public static void fake(ServerPlayer player, ClanGrounds.Grounds g) {
        ShinobiData d = ShinobiCapability.get(player).orElse(null);
        float chance = FAKE;
        if (d != null) {
            chance += d.getControl() / 400f + (d.eyes().sharinganStage() > 0 ? 0.2f : 0) + (d.jutsu().known().stream().map(ResourceLocation::getPath).anyMatch(p -> p.contains("clone")) ? 0.2f : 0);
        }
        faked(player, g, player.getRandom().nextFloat() < Math.min(0.9f, chance));
    }

    public static void faked(ServerPlayer player, ClanGrounds.Grounds g, boolean fooled) {
        if (fooled) {
            choose(player, "faked");
            ClanGrounds.of(player.serverLevel()).mark(g, "given");
            ClanDeeds.of(player).putLong("DeadUntil", ClanDeeds.day(player) + DEAD_DAYS);
            ClanDeeds.set(player, "Faked", true);
            player.sendSystemMessage(HyugaPeople.text("clan.noirm.council.faked").copy().withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC));
        } else {
            HouseRespect.add(player, -20);
            CagedSeal.close(ClanPeople.body(g, ClanPeople.Part.HEAD_HYUGA), player, true, 1f, HyugaPeople.text("clan.noirm.seal.fake.1"), HyugaPeople.text("clan.noirm.seal.fake.2"));
            player.server.tell(new net.minecraft.server.TickTask(player.server.getTickCount(), () -> ClanDeeds.of(player).putLong("AskAgain", player.level().getGameTime() + CagedSeal.CLOSES_FOR + 30)));
        }
    }

    /** Asked once more after a false body that fooled nobody; and the day the house finds out about one that did. */
    @SubscribeEvent
    public static void askAgain(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 20 != 2) {
            return;
        }
        CompoundTag deeds = ClanDeeds.of(player);
        if (deeds.contains("AskAgain") && player.level().getGameTime() >= deeds.getLong("AskAgain")) {
            deeds.remove("AskAgain");
            ClanGrounds.Grounds g = ClanGrounds.of(player.serverLevel()).nearest(ClanGrounds.HYUGA, player.blockPosition(), 400);
            if (g != null && g.has(NIGHT)) {
                council(player, g, false);
            }
        }
        if (deeds.getBoolean("Faked") && ClanDeeds.day(player) > deeds.getLong("DeadUntil")) {
            deeds.remove("Faked");
            player.sendSystemMessage(HyugaPeople.text("clan.noirm.council.found_out").copy().withStyle(ChatFormatting.RED));
            HouseRespect.add(player, -30);
            HouseOrders.painDue(player, "found");
        }
    }

    private static void flee(ServerPlayer player, ClanGrounds.Grounds g) {
        choose(player, "ran");
        HouseRespect.add(player, -40);
        player.sendSystemMessage(HyugaPeople.text("clan.noirm.council.ran").copy().withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        HouseOrders.painDue(player, "ran");
        EyeHunters.soon(player, "hyuga", 1);
    }

    /** For the command: this night, or as if it had never happened. */
    public static void force(ServerLevel level, ClanGrounds.Grounds g, String what) {
        ClanGrounds all = ClanGrounds.of(level);
        Camp camp = CAMPS.get(g.centre.asLong());
        if (camp != null) {
            close(level, g, camp);
        }
        for (String mark : new String[] {NIGHT, HAPPENED, WON, LOST, "letter", "given", "away:heir"}) {
            all.unmark(g, mark);
        }
        switch (what) {
            case "tonight" -> {
                level.setDayTime(level.getDayTime() / 24000L * 24000L + CLIMB);
                begin(level, g, level.random);
            }
            case "letter" -> {
                level.setDayTime(level.getDayTime() / 24000L * 24000L + LETTER);
                begin(level, g, level.random);
            }
            case "dawn" -> {
                all.mark(g, NIGHT);
                dawn(level, g, new Camp());
            }
            default -> {}
        }
    }

    @SubscribeEvent
    public static void stolenStopped(ServerStoppedEvent event) {
        CAMPS.clear();
        ROLLED.clear();
        LATER.clear();
    }
}
