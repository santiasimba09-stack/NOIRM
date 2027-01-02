package com.noirm.master;

import com.noirm.combat.CombatData;
import com.noirm.combat.CombatEffects;
import com.noirm.combat.CombatStyle;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.talk.Bond;
import com.noirm.talk.People;
import com.noirm.talk.Talk;
import com.noirm.talk.TalkData;
import com.noirm.workout.Exercise;
import com.noirm.workout.GymPackets;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * A master's own day (docs/WAVE_MASTERS_PEOPLE.md): what they do from hour to hour comes from their file ({@code day}), where they do it is always the same few steps from
 * their home, so you learn where somebody drinks their tea. They were doing something before you came and go on with it when you leave: training their own style, teaching
 * their pupils, reading, writing, sitting with a cup, walking, standing about, asleep. Rain sends them under a roof. They wave at people they know and say things to those
 * who pass.
 */
public final class MasterLife {
    /** How far a walk goes, and how near home they do everything else. */
    public static final int WALK = 13, NEAR = 5;
    /** Ticks they stay awake after somebody woke them. */
    public static final int AWAKE = 900;
    private static final int SEEN_EVERY = 40, KATA_BEAT = 25;
    /** What else belongs to somebody's training. */
    private static final Map<String, List<String>> EXTRA = Map.of("might_guy", List.of("pushup_one", "handstand", "squat", "handwalk"), "silver_fang", List.of("stance", "stretch"),
            "garou", List.of("pushup", "stance"), "suiryu", List.of("stretch", "pushup_one"), "zabuza", List.of("pushup", "squat"), "taiko", List.of("stance"));

    private final MasterNinja master;
    private String doing = "";
    private String pose = "";
    private Vec3 place;
    private float facing;
    private int there, tried;
    private long shownAt, awakeUntil, nextWord, nextHello, next;
    private int beat;
    private ItemStack before = ItemStack.EMPTY;
    private boolean holding;
    /** Set by a command or a test: they do this whatever the clock says. */
    private String told = "";

    public MasterLife(MasterNinja master) {
        this.master = master;
    }

    /** The goal that runs it: nothing else moves them meanwhile. */
    public static final class Live extends Goal {
        private final MasterNinja master;

        public Live(MasterNinja master) {
            this.master = master;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return master.masterId() != null && master.mode() == MasterNinja.Mode.CALM && !master.isSparring() && master.getTarget() == null
                    && !com.noirm.master.method.Methods.busy(master) && !master.isNoAi();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            master.life().tick();
        }

        @Override
        public void stop() {
            master.life().leave();
        }
    }

    public String doing() {
        return doing;
    }

    public String pose() {
        return pose;
    }

    public boolean asleep() {
        return doing.equals("sleep") && there > 0;
    }

    /** Sitting on the ground with both hands busy: they talk without waving them about. */
    public boolean seated() {
        return pose.equals("tea") || pose.equals("sit");
    }

    /** Somebody speaks to them. */
    public void wake() {
        if (asleep()) {
            awakeUntil = master.level().getGameTime() + AWAKE;
            leave();
        }
    }

    /** Everything a master's day is made of ("clock": whatever the hour says). */
    public static final List<String> DOINGS = List.of("train", "teach", "walk", "sit", "read", "write", "sleep", "stand");

    public void tell(String what) {
        told = what;
        awakeUntil = 0;
        leave();
    }

    /** What the clock says. */
    public static String hour(People.Person person, long dayTime) {
        int t = (int) Math.floorMod(dayTime, 24000L);
        String now = person.day().isEmpty() ? "stand" : person.day().get(person.day().size() - 1).doing();
        for (People.Hour h : person.day()) {
            if (h.from() <= t) {
                now = h.doing();
            }
        }
        return now;
    }

    private void tick() {
        ServerLevel level = (ServerLevel) master.level();
        long now = level.getGameTime();
        People.Person person = MasterTalk.person(master);
        ServerPlayer with = Talk.talkingWith(master);
        if (with != null) {
            if (!pose.isEmpty() && !seated()) {
                strike(""); // on their feet, the book in their hand
            } else if (seated()) {
                hold(now);
            }
            return;
        }
        String should = !told.isEmpty() ? told : now < awakeUntil ? "stand" : hour(person, level.getDayTime());
        if (should.equals("teach") && Pupils.near(master).isEmpty()) {
            should = "train";
        }
        if (!should.equals(doing)) {
            leave();
            doing = should;
            settle(level);
        }
        words(level, person, now);
        if (!seated() && heeds(level, now)) {
            return;
        }
        if (place != null && there == 0) {
            go(level);
            return;
        }
        there++;
        switch (doing) {
            case "train" -> train(level, now);
            case "teach" -> teach(level, person, now);
            case "walk" -> walk(level);
            case "sit" -> sit(now, "tea");
            case "read" -> sit(now, "read");
            case "write" -> sit(now, "write");
            case "sleep" -> {
                sit(now, "doze");
                if (now % 130 == 0 && level.getNearestPlayer(master, 10) != null) {
                    Talk.mutter(master, person, Component.translatable("talk.noirm.sleep.z"), 10);
                }
            }
            default -> stand(now);
        }
    }

    /** Somebody stands in front of them and looks at them: they stop and look back, for a while. */
    private boolean heeds(ServerLevel level, long now) {
        net.minecraft.world.entity.player.Player p = level.getNearestPlayer(master.getX(), master.getY(), master.getZ(), HEED, e -> !e.isSpectator());
        boolean looked = p != null && p.getLookAngle().dot(master.getEyePosition().subtract(p.getEyePosition()).normalize()) > 0.9;
        if (!looked) {
            heeding = 0;
            return false;
        }
        if (++heeding > HEED_TICKS) {
            return false; // they have things to do
        }
        if (heeding == 1 && !doing.equals("stand")) {
            strike("");
        }
        master.getNavigation().stop();
        Talk.face(master, p);
        return true;
    }

    /** How near you have to stand, and for how many ticks they wait for a word. */
    private static final double HEED = 3.6;
    private static final int HEED_TICKS = 160;
    private int heeding;

    /** They stop what they do: the pose goes, and what they held goes back. */
    public void leave() {
        strike("");
        if (holding) {
            master.setItemInHand(InteractionHand.MAIN_HAND, before);
            before = ItemStack.EMPTY;
            holding = false;
        }
        doing = "";
        place = null;
        there = tried = beat = 0;
        next = 0;
    }

    // ------------------------------------------------------------ where

    private void settle(ServerLevel level) {
        BlockPos home = master.getRestrictCenter();
        place = null;
        there = 0;
        facing = master.getYRot();
        if (doing.equals("walk")) {
            return;
        }
        if (doing.equals("stand") && told.isEmpty() && level.getGameTime() < awakeUntil) {
            return;
        }
        long roll = home.asLong() * 31 + doing.hashCode() * 7919L;
        boolean sits = List.of("sit", "read", "write", "sleep").contains(doing);
        boolean wet = level.isRaining();
        BlockPos fire = sits ? fire(level, home) : null;
        Vec3 best = null;
        for (int i = 0; i < 24; i++) {
            double a = Math.floorMod(roll + i * 137L, 360L) * Mth.DEG_TO_RAD, r = fire != null ? 2.1 : 1.5 + i % 4;
            BlockPos centre = fire != null ? fire : home;
            Vec3 at = ground(level, new Vec3(centre.getX() + 0.5 + Math.cos(a) * r, centre.getY(), centre.getZ() + 0.5 + Math.sin(a) * r));
            if (at == null || Math.abs(at.y - home.getY()) > 2.5) {
                continue;
            }
            best = best == null ? at : best;
            if (!wet || !level.canSeeSky(BlockPos.containing(at))) {
                best = at;
                break; // dry, or it doesn't matter
            }
        }
        place = best != null ? best : Vec3.atBottomCenterOf(home);
        Vec3 look = fire != null ? Vec3.atCenterOf(fire) : Vec3.atCenterOf(home);
        facing = yaw(look.subtract(place));
        if (fire == null && sits) {
            facing += 180; // their back to the house, their face to whoever comes
        }
    }

    private static BlockPos fire(ServerLevel level, BlockPos home) {
        for (BlockPos p : BlockPos.withinManhattan(home, 4, 2, 4)) {
            if (level.getBlockState(p).getBlock() instanceof CampfireBlock && level.getBlockState(p).getValue(CampfireBlock.LIT)) {
                return p.immutable();
            }
        }
        return null;
    }

    static Vec3 ground(ServerLevel level, Vec3 at) {
        BlockPos p = BlockPos.containing(at);
        for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3}) {
            BlockPos q = p.above(dy);
            if (level.isLoaded(q) && level.getBlockState(q.below()).isFaceSturdy(level, q.below(), Direction.UP) && level.getBlockState(q).getCollisionShape(level, q).isEmpty()
                    && level.getBlockState(q.above()).getCollisionShape(level, q.above()).isEmpty() && level.getFluidState(q).isEmpty()) {
                return new Vec3(at.x, q.getY(), at.z);
            }
        }
        return null;
    }

    private static float yaw(Vec3 to) {
        return (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
    }

    /** On the way to their place. */
    private void go(ServerLevel level) {
        if (master.position().subtract(place).horizontalDistanceSqr() < 0.6) {
            there = 1;
            master.getNavigation().stop();
            return;
        }
        if (tried++ % 20 == 0) {
            master.getNavigation().moveTo(place.x, place.y, place.z, 0.75);
        }
        if (tried > 240) { // there is no way there
            boolean unseen = level.getNearestPlayer(master, 30) == null;
            if (unseen || master.distanceToSqr(place) < 9) {
                if (unseen) {
                    master.teleportTo(place.x, place.y, place.z);
                }
                there = 1;
            } else if (tried > 700) {
                there = 1; // then here
                place = master.position();
            }
            master.getNavigation().stop();
        }
    }

    private void turn(float to) {
        master.setYRot(Mth.rotLerp(0.3f, master.getYRot(), to));
        master.yBodyRot = master.getYRot();
    }

    // ------------------------------------------------------------ what

    private void hold(long now) {
        Exercise e = Exercise.get(pose);
        if (e != null && now - shownAt >= SEEN_EVERY) {
            shownAt = now;
            GymPackets.showTo(master, new GymPackets.Show(master.getId(), pose, "", 0f, pose.equals("handwalk") || pose.equals("crossed") || pose.equals("hips") ? Float.NaN : facing,
                    0.8f / e.pace()));
        }
    }

    /** Takes a pose, or none. */
    private void strike(String exercise) {
        if (exercise.equals(pose)) {
            return;
        }
        pose = exercise;
        shownAt = Long.MIN_VALUE / 2;
        if (exercise.isEmpty()) {
            GymPackets.showTo(master, new GymPackets.Show(master.getId(), "", "", 0f));
        } else {
            hold(master.level().getGameTime());
        }
    }

    private void take(String what) {
        if (holding) {
            return;
        }
        String id = MasterTalk.person(master).holds().getOrDefault(what, what.equals("read") ? "minecraft:book" : what.equals("write") ? "minecraft:feather" : "");
        var item = id.isEmpty() ? null : ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
        if (item != null && item != net.minecraft.world.item.Items.AIR) {
            before = master.getMainHandItem().copy();
            holding = true;
            master.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
        }
    }

    /** Is what they hold only borrowed for this? (It isn't saved with them.) */
    public ItemStack ownHand() {
        return holding ? before : master.getMainHandItem();
    }

    private void sit(long now, String how) {
        turn(facing);
        if (how.equals("read") || how.equals("write")) {
            take(how);
        }
        strike(how);
        hold(now);
        glance(5);
    }

    /** Looks up at whoever is near. */
    private void glance(double range) {
        Player near = pose.equals("doze") ? null : master.level().getNearestPlayer(master, range);
        if (near != null) {
            master.getLookControl().setLookAt(near, 20f, 20f);
        }
    }

    private void stand(long now) {
        if (now >= next) {
            int roll = master.getRandom().nextInt(4);
            next = now + 260 + master.getRandom().nextInt(300);
            strike(roll == 0 ? "crossed" : roll == 1 ? "hips" : "");
        }
        hold(now);
        glance(8);
    }

    private void walk(ServerLevel level) {
        boolean hands = "might_guy".equals(master.masterId().getPath()) && Math.floorMod(there / 700, 3) == 1; // of course he does
        strike(hands ? "handwalk" : "");
        hold(level.getGameTime());
        if (!master.getNavigation().isDone()) {
            return;
        }
        if (level.getGameTime() < next) {
            glance(8);
            return;
        }
        next = level.getGameTime() + 50 + master.getRandom().nextInt(120);
        BlockPos home = master.getRestrictCenter();
        double a = master.getRandom().nextDouble() * Math.PI * 2, r = 3 + master.getRandom().nextDouble() * (WALK - 3);
        Vec3 to = ground(level, new Vec3(home.getX() + 0.5 + Math.cos(a) * r, home.getY(), home.getZ() + 0.5 + Math.sin(a) * r));
        if (to != null && !(level.isRaining() && level.canSeeSky(BlockPos.containing(to)) && master.getRandom().nextInt(3) > 0)) {
            master.getNavigation().moveTo(to.x, to.y, to.z, hands ? 0.5 : 0.6);
        }
    }

    /** Their own style, move after move, a breath, something for the body, a breath. */
    private void train(ServerLevel level, long now) {
        int at = there % 900;
        List<String> extra = EXTRA.getOrDefault(master.masterId().getPath(), List.of());
        if (at < 420) {
            strike("");
            turn(facing);
            if (at % KATA_BEAT == 0) {
                kata(level);
            }
        } else if (at < 480 || at >= 820) {
            strike("hips");
            hold(now);
            glance(8);
        } else if (extra.isEmpty()) {
            strike("sit");
            hold(now);
        } else {
            String e = extra.get(Math.floorMod(there / 900, extra.size()));
            strike(e);
            hold(now);
            if (e.equals("handwalk") && now % 20 == 0) {
                Vec3 to = place == null ? null : ground(level, place.add(Vec3.directionFromRotation(0, (at - 480) * 1.1f).scale(4)));
                if (to != null) {
                    master.getNavigation().moveTo(to.x, to.y, to.z, 0.6);
                }
            }
        }
    }

    private void kata(ServerLevel level) {
        CombatStyle style = CombatData.style(master.combatStyle());
        if (style == null || style.openers().isEmpty()) {
            return;
        }
        List<ResourceLocation> moves = style.openers().values().stream().sorted().toList();
        var move = CombatData.move(moves.get(Math.floorMod(beat * 3 + beat / moves.size(), moves.size())));
        beat++;
        if (move != null) {
            move.animation().ifPresent(a -> CombatEffects.play(master, a, KATA_BEAT));
            level.playSound(null, master.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.NEUTRAL, 0.28f, 0.9f + master.getRandom().nextFloat() * 0.3f);
        }
    }

    /** From one pupil to the next, with something to say to each. */
    private void teach(ServerLevel level, People.Person person, long now) {
        List<SparringNinja> class_ = Pupils.near(master);
        if (class_.isEmpty()) {
            return;
        }
        SparringNinja pupil = class_.get(Math.floorMod(beat, class_.size()));
        if (master.distanceTo(pupil) > 2.6) {
            if (now % 15 == 0) {
                strike("");
                master.getNavigation().moveTo(pupil, 0.7);
            }
            if (++tried > 300) {
                tried = 0;
                beat++;
            }
            return;
        }
        master.getNavigation().stop();
        Talk.face(master, pupil);
        if (now < next) {
            hold(now);
            return;
        }
        if (next != 0) {
            People.Line line = anyLine(person, "drill");
            if (line != null && level.getNearestPlayer(master, 16) != null && NoirmConfig.TALK_STREETS.get()) {
                Talk.gesture(master, line.gesture().isEmpty() ? "point" : line.gesture());
                Talk.mutter(master, person, line.text(pupil.getName()), 14);
                Pupils.reply(pupil, now + 50);
            }
            beat++;
            tried = 0;
        }
        strike(master.getRandom().nextBoolean() ? "crossed" : "hips");
        next = now + 190 + master.getRandom().nextInt(160);
    }

    private People.Line anyLine(People.Person person, String topic) {
        List<People.Line> lines = People.lines(person, topic);
        return lines.isEmpty() ? null : lines.get(master.getRandom().nextInt(lines.size()));
    }

    // ------------------------------------------------------------ people who pass

    private void words(ServerLevel level, People.Person person, long now) {
        if (now % 20 != 0 || doing.equals("sleep") || !NoirmConfig.TALK_STREETS.get()) {
            return;
        }
        if (!(level.getNearestPlayer(master, 11) instanceof ServerPlayer player) || player.isSpectator() || Talk.of(player) != null || !master.hasLineOfSight(player)) {
            return;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        TalkData.Memory m = data.talk().ifKnown(person.id());
        if (now >= nextHello && m != null && m.last != Apprentices.day(level) && Bond.tier(data, master.masterId()) >= 1) {
            nextHello = now + 6000;
            nextWord = now + 600;
            Talk.face(master, player);
            if (!seated()) {
                Talk.gesture(master, "wave"); // they saw you first
            }
            Talk.remark(player, master, person, "hello", false);
            return;
        }
        if (nextWord == 0) {
            nextWord = now + 100 + master.getRandom().nextInt(300);
        } else if (now >= nextWord) {
            nextWord = now + 700 + master.getRandom().nextInt(900);
            Talk.remark(player, master, person, "street", false);
        }
    }
}
