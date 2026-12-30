package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.entity.SparringNinja;
import com.noirm.genjutsu.BorrowedBody;
import com.noirm.genjutsu.GazePower;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import com.noirm.training.TrainingSystem;
import com.noirm.vfx.Vfx;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Six who fell before you stand up with your eyes in their faces, one path of the wheel each. They think for themselves: the Warrior goes
 * first, the God keeps the middle clear, the Hungry one steps before every jutsu, the one of Beasts stays behind its animals, the one of
 * People goes for whoever is nearly beaten, and the Judge stands at the very back and picks up whoever falls. You may look through any of
 * them, and be them, or send them where you like.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneSix {
    public static final int COUNT = 6;
    /** In a place nobody was chosen for: whoever is best stands there. */
    public static final UUID NOBODY = new UUID(0, 0);
    /** Shares of all the chakra one can hold: six at once, and one who gets up again. */
    static final float RAISE_SHARE = 0.5f, AGAIN_SHARE = 0.08f;
    /** Ticks: getting up, and lying there until the Judge has picked somebody up. */
    public static final int RISES = 44, LIES = 200;
    /** How far they go from whoever they belong to, and how much further for every block that one stands above them. */
    static final double LEASH = 44, PER_BLOCK = 3, FARTHEST = 120;
    /** In a body's own data: which of the six it is. */
    public static final String WHICH = "noirm_six";
    /** In a look ({@link Rinnegan#look}): these rings aren't its own, and rods hold them there. */
    public static final int DRIVEN = 1 << 21;
    /** Sits in front of a standing wheel of black rods (Nagato): the same colour int, one bit further. */
    public static final int THRONE = 1 << 22;

    /** One of the six: who it was, who stands there now. (Also how somebody who isn't one of them turns a path: {@link RinneNpcs}.) */
    static final class One {
        final RinnePath path;
        final WheelDead.Dead who;
        SparringNinja body;
        long ready, next, fell = -1;
        LivingEntity gripped;
        long grips;

        One(RinnePath path, WheelDead.Dead who) {
            this.path = path;
            this.who = who;
        }

        /** {@code body} turns {@code path} itself. */
        One(RinnePath path, SparringNinja body) {
            this(path, (WheelDead.Dead) null);
            this.body = body;
        }

        boolean stands() {
            return body != null && body.isAlive() && !body.isRemoved();
        }
    }

    private static final class Six {
        final LivingEntity owner;
        final List<One> all = new ArrayList<>();
        final float power, grown;
        LivingEntity prey;
        Vec3 spot;
        long word;
        /** The way they came: a step every so often, the newest first. */
        final java.util.ArrayDeque<Vec3> way = new java.util.ArrayDeque<>();
        final java.util.Set<UUID> knew = new java.util.HashSet<>();
        long known;

        One of(RinnePath path) {
            return all.stream().filter(o -> o.path == path).findFirst().orElse(null);
        }

        Six(LivingEntity owner, float power, float grown) {
            this.owner = owner;
            this.power = power;
            this.grown = grown;
        }
    }

    private static final Map<UUID, Six> ALL = new LinkedHashMap<>();
    /** Whose each body is. */
    private static final Map<LivingEntity, One> BODIES = BodyMaps.weak();

    private RinneSix() {}

    // ---------------------------------------------------------------- who is up

    /** The bodies of {@code owner} that stand, by path; nulls for those that don't. */
    public static SparringNinja[] of(LivingEntity owner) {
        SparringNinja[] out = new SparringNinja[COUNT];
        Six six = ALL.get(owner.getUUID());
        if (six != null) {
            for (One one : six.all) {
                out[one.path.ordinal()] = one.stands() ? one.body : null;
            }
        }
        return out;
    }

    public static boolean any(LivingEntity owner) {
        Six six = ALL.get(owner.getUUID());
        return six != null && six.all.stream().anyMatch(One::stands);
    }

    /** How many of them have fallen and not been picked up. */
    public static int fallen(LivingEntity owner) {
        Six six = ALL.get(owner.getUUID());
        return six == null ? 0 : (int) six.all.stream().filter(o -> o.fell >= 0).count();
    }

    public static boolean is(LivingEntity body) {
        return body.getPersistentData().contains(WHICH);
    }

    // ---------------------------------------------------------------- they get up

    /** Who stands on each path ({@link RinnePath} by place): the ones that were chosen, and the best of the rest where nobody was. Null: nobody is left for it. */
    static WheelDead.Dead[] picked(List<WheelDead.Dead> dead, UUID[] places) {
        WheelDead.Dead[] out = new WheelDead.Dead[COUNT];
        List<WheelDead.Dead> left = new ArrayList<>(dead);
        for (int i = 0; i < COUNT; i++) {
            UUID who = places[i];
            out[i] = left.stream().filter(d -> d.id().equals(who)).findFirst().orElse(null);
            left.remove(out[i]);
        }
        for (int i = 0; i < COUNT && !left.isEmpty(); i++) {
            if (out[i] == null) {
                out[i] = left.remove(0);
            }
        }
        return out;
    }

    /** {@code who} takes {@code path} from now on ({@link #NOBODY}: whoever is best). Whoever has it already lies down, and that one gets up. */
    static boolean choose(ServerPlayer player, ShinobiData data, int path, UUID who) {
        if (path < 0 || path >= COUNT || !data.eyes().rinne().has()) {
            return false;
        }
        List<WheelDead.Dead> dead = WheelDead.of(player.server).beaten(player.getUUID());
        UUID[] places = data.eyes().rinne().places();
        if (!who.equals(NOBODY) && dead.stream().noneMatch(d -> d.id().equals(who))) {
            return false;
        }
        for (int i = 0; i < COUNT; i++) { // nobody stands in two places: they change
            if (i != path && !who.equals(NOBODY) && places[i].equals(who)) {
                places[i] = places[path];
            }
        }
        places[path] = who;
        Six six = ALL.get(player.getUUID());
        if (six != null) {
            WheelDead.Dead[] now = picked(dead, places);
            for (int i = 0; i < COUNT; i++) {
                One had = six.of(RinnePath.byId(i));
                if (now[i] == null || had != null && had.who.id().equals(now[i].id())) {
                    continue;
                }
                if (had != null) {
                    leave(player, had);
                    six.all.remove(had);
                }
                One one = new One(RinnePath.byId(i), now[i]);
                six.all.add(one);
                Vec3 at = RinneBells.floor(player.serverLevel(), player.position().add(Vec3.directionFromRotation(0, player.getYRot()).yRot((i - 2.5f) * 0.4f).scale(4)).add(0, 1.5, 0));
                RinneClock.later(player.serverLevel(), 6 + i * 2, () -> stand(player.serverLevel(), six, one, at));
            }
            six.all.sort(Comparator.comparing(o -> o.path));
        }
        return true;
    }

    /** One of them is let go. */
    private static void leave(LivingEntity owner, One one) {
        if (one.body == null) {
            return;
        }
        if (owner instanceof ServerPlayer player && BorrowedBody.bodyOf(player) == one.body) {
            BorrowedBody.leave(player, "back");
        }
        Kin.nobodys(one.body.getUUID());
        if (one.stands()) {
            crumble(one.body);
        }
    }

    /** The key: the six that were chosen, or the best of those {@code player} has beaten. */
    static boolean raise(ServerPlayer player, ShinobiData data) {
        List<WheelDead.Dead> dead = WheelDead.of(player.server).beaten(player.getUUID());
        if (dead.isEmpty()) {
            Rinnegan.tell(player, "message.noirm.rinnegan.six_nobody");
            return false;
        }
        int n = Math.min(COUNT, dead.size());
        if (!data.tryConsumeChakra(data.getMaxChakra() * RAISE_SHARE * (0.25f + 0.75f * n / COUNT))) {
            Rinnegan.tell(player, "message.noirm.jutsu.no_chakra");
            return false;
        }
        release(player, false);
        raise(player, java.util.Arrays.asList(picked(dead, data.eyes().rinne().places())), Rinnegan.power(player), Rinnegan.grown(data.eyes().rinne(), RinnePath.OUTER));
        data.eyes().rinne().setSixUp(true);
        if (n < COUNT) {
            Rinnegan.tell(player, "message.noirm.rinnegan.six_few", n, COUNT - n);
        }
        return true;
    }

    /** For anyone with these eyes, player or not: one for each path, in their order (null: that one stays empty). */
    public static void raise(LivingEntity owner, List<WheelDead.Dead> dead, float power, float grown) {
        ServerLevel level = (ServerLevel) owner.level();
        Six six = new Six(owner, power, grown);
        for (int i = 0; i < Math.min(COUNT, dead.size()); i++) {
            if (dead.get(i) != null) {
                six.all.add(new One(RinnePath.byId(i), dead.get(i)));
            }
        }
        ALL.put(owner.getUUID(), six);
        RinneArts.pose(owner, "six", 60);
        RinneArts.sound(level, owner.position(), NoirmSounds.RINNE_BODIES.get(), 2f, 1f);
        Rinnegan.ripple(level, owner.position().add(0, 0.1, 0), 0.4f, 11f, 34, 1f, 0.7f, RinnePath.OUTER.color(), RinnePackets.Ripple.FLAT);
        int n = six.all.size();
        for (int i = 0; i < n; i++) {
            One one = six.all.get(i);
            float turn = (i - (n - 1) / 2f) * Math.min(0.62f, 3.4f / n);
            Vec3 at = RinneBells.floor(level, owner.position().add(Vec3.directionFromRotation(0, owner.getYRot()).yRot(-turn).scale(4.6)).add(0, 1.5, 0));
            RinneClock.later(level, 8 + Math.abs(i * 2 - (n - 1)) * 3, () -> stand(level, six, one, at));
        }
    }

    private static void stand(ServerLevel level, Six six, One one, Vec3 at) {
        if (ALL.get(six.owner.getUUID()) != six || !six.owner.isAlive()) {
            return;
        }
        LivingEntity made = one.who.rise(level, at, six.owner.getYRot());
        if (!(made instanceof SparringNinja body)) {
            return;
        }
        body.getPersistentData().putInt(WHICH, one.path.ordinal());
        body.getPersistentData().putBoolean(WheelDead.NOBODY, true);
        if (body.isYielded()) {
            body.setPose(net.minecraft.world.entity.Pose.STANDING);
        }
        body.sealBeast(0);
        body.joinCrew(six.owner.getUUID());
        body.setCustomName(Component.literal(one.who.name()));
        body.setMangekyoLook(Rinnegan.look(2, one.path) | DRIVEN);
        dress(body, one.path);
        for (TrainingSystem.Stat stat : new TrainingSystem.Stat[] {TrainingSystem.Stat.SPEED, TrainingSystem.Stat.TAIJUTSU, TrainingSystem.Stat.DURABILITY, TrainingSystem.Stat.RESERVES}) {
            body.setStat(stat, Math.max(body.stat(stat) * (0.8f + 0.3f * six.grown), 34 + 34 * six.grown));
        }
        AttributeInstance health = body.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(Math.max(health.getBaseValue() * 0.8, one.path == RinnePath.ASURA ? 90 : 60) * (1 + 0.8 * six.grown));
        }
        body.setHealth(body.getMaxHealth());
        body.setInvulnerable(true);
        body.setNoAi(true);
        one.body = body;
        one.fell = -1;
        one.ready = level.getGameTime() + RISES + 20;
        BODIES.put(body, one);
        Kin.belongs(body.getUUID(), six.owner.getUUID());
        level.addFreshEntity(body);
        RinneArts.pose(body, "rise", RISES);
        Rinnegan.ripple(level, at.add(0, 0.08, 0), 0.2f, 2.6f, 26, 1f, 0.5f, one.path.color(), RinnePackets.Ripple.FLAT);
        Vfx.burst(level, Vfx.spark(one.path.color(), 0.10f, 20), at.add(0, 0.2, 0), 16, 0.5, 0.10);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ROOTED_DIRT_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 1.2f, 0.6f);
        for (int t = 4; t < RISES - 10; t += 5) {
            RinneClock.later(level, t, () -> level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(net.minecraft.core.BlockPos.containing(at).below())), at.x, at.y + 0.1, at.z, 7, 0.35, 0.05, 0.35, 0.05));
        }
        RinneClock.later(level, RISES, () -> {
            body.setInvulnerable(false);
            body.setNoAi(false);
            if (one.path == RinnePath.ASURA && body.isAlive()) {
                RinneArms.unfold(body, null);
            }
            RinneArts.sound(level, body.position(), NoirmSounds.RINNE_DROP.get(), 0.8f, 0.7f + one.path.ordinal() * 0.08f);
        });
        tell(six);
    }

    // ---------------------------------------------------------------- the word

    /** All of them at that one, or to that place; nothing: back to whoever they belong to. */
    static void send(LivingEntity owner, LivingEntity prey, Vec3 spot) {
        Six six = ALL.get(owner.getUUID());
        if (six == null) {
            return;
        }
        six.prey = prey;
        six.spot = prey == null ? spot : null;
        six.word = owner.level().getGameTime() + 1200;
        Vec3 at = prey != null ? prey.position() : spot != null ? spot : owner.position();
        Rinnegan.ripple((ServerLevel) owner.level(), at.add(0, 0.1, 0), 4f, 0.4f, 14, 0.8f, 0.5f, RinnePath.OUTER.color(), RinnePackets.Ripple.FLAT);
    }

    /** The face picked from the ring: you are that one now. {@code which} -1: send them where you look; -2: they lie down again. */
    static void ask(ServerPlayer player, ShinobiData data, int which) {
        if (data.eyes().rinne().path() != RinnePath.OUTER || !data.eyes().isRinneOpen() || !player.isAlive()) {
            return;
        }
        if (which == -2) {
            release(player, true);
            return;
        }
        if (!any(player)) {
            if (raise(player, data)) {
                RinneArts.spent(player, data, RinnePath.OUTER, 0, 100, 5);
            }
            return;
        }
        if (which == -1) {
            LivingEntity seen = BorrowedBody.bodyOf(player) instanceof SparringNinja body ? body : player;
            LivingEntity prey = RinneArms.aimed(seen, 64);
            Vec3 at = RinneArts.aim(seen, 64);
            boolean back = prey == null && at.distanceTo(player.position()) < 5;
            send(player, prey, back ? null : at);
            RinneArts.pose(player, "send", 16);
            return;
        }
        Six six = ALL.get(player.getUUID());
        for (One one : six.all) {
            if (one.path.ordinal() == which && one.stands() && !one.body.isNoAi()) {
                if (BorrowedBody.bodyOf(player) != null) {
                    BorrowedBody.leave(player, "back");
                }
                BorrowedBody.enter(player, one.body);
                RinneArts.pose(player, "far_sight", 40);
                one.body.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 100, 1, false, false)); // the first moments with you in it
                Rinnegan.ripple(player.serverLevel(), one.body.getEyePosition(), 0.1f, 1.6f, 10, 0.8f, 0.4f, one.path.color(), 0);
            }
        }
    }

    /** Whoever is inside one of the six goes on to the next that stands. */
    static boolean next(ServerPlayer player, ShinobiData data) {
        Six six = ALL.get(player.getUUID());
        if (six == null || !(BorrowedBody.bodyOf(player) instanceof SparringNinja in) || !is(in)) {
            return false;
        }
        int now = 0;
        for (int i = 0; i < six.all.size(); i++) {
            now = six.all.get(i).body == in ? i : now;
        }
        for (int i = 1; i < six.all.size(); i++) {
            One one = six.all.get((now + i) % six.all.size());
            if (one.stands() && !one.body.isNoAi()) {
                ask(player, data, one.path.ordinal());
                break;
            }
        }
        return true;
    }

    /** They fall where they stand ({@code quiet}: they sink back). */
    public static void release(LivingEntity owner, boolean quiet) {
        Six six = ALL.remove(owner.getUUID());
        if (six == null) {
            return;
        }
        if (owner instanceof ServerPlayer player && BorrowedBody.bodyOf(player) instanceof SparringNinja body && is(body)) {
            BorrowedBody.leave(player, "back");
        }
        for (One one : six.all) {
            if (one.body != null) {
                Kin.nobodys(one.body.getUUID());
                if (one.stands()) {
                    crumble(one.body);
                }
            }
        }
        if (owner instanceof ServerPlayer player) {
            if (quiet && player.isAlive()) { // let go, not lost: only then do they stay down
                ShinobiCapability.get(player).ifPresent(data -> data.eyes().rinne().setSixUp(false));
            }
            NoirmNetwork.sendToPlayer(player, RinnePackets.Bodies.NONE);
        }
    }

    private static void crumble(SparringNinja body) {
        if (body.level() instanceof ServerLevel level) {
            Vec3 at = body.position();
            RinneBeasts.release(body);
            var hound = com.noirm.hound.Hounds.houndOf(body); // a partner that came along
            if (hound != null) {
                hound.discard();
            }
            level.sendParticles(ParticleTypes.ASH, at.x, at.y + 1, at.z, 90, 0.3, 0.7, 0.3, 0.02);
            Rinnegan.ripple(level, at.add(0, 0.08, 0), 2.4f, 0.2f, 18, 0.8f, 0.4f, RinnePath.OUTER.color(), RinnePackets.Ripple.FLAT);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.SAND_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 1f, 0.7f);
        }
        body.discard();
    }

    // ---------------------------------------------------------------- what they do by themselves

    @SubscribeEvent
    public static void sixTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ALL.isEmpty()) {
            return;
        }
        for (Six six : List.copyOf(ALL.values())) {
            LivingEntity owner = six.owner;
            if (!owner.isAlive() || owner.isRemoved()) {
                release(owner, false);
                continue;
            }
            for (One one : six.all) {
                if (one.body != null && !one.stands() && one.fell < 0) { // this one has fallen
                    one.fell = owner.level().getGameTime();
                    Kin.nobodys(one.body.getUUID());
                    RinneBeasts.release(one.body);
                    tell(six);
                }
            }
            if (owner.tickCount % 4 == 0) {
                think(six);
            }
        }
    }

    private static void think(Six six) {
        ServerLevel level = (ServerLevel) six.owner.level();
        long now = level.getGameTime();
        One judge = six.all.stream().filter(o -> o.path == RinnePath.NARAKA && o.stands()).findFirst().orElse(null);
        LivingEntity prey = prey(six);
        double low = six.all.stream().filter(One::stands).mapToDouble(o -> o.body.getY()).average().orElse(six.owner.getY());
        double leash = Math.min(FARTHEST, LEASH + Math.max(0, six.owner.getY() - low) * PER_BLOCK);
        int place = 0;
        walked(six);
        if (now >= six.known && prey == null) {
            known(six, level, now);
        }
        int attacks = 0, most = six.owner instanceof Player ? COUNT : 2; // a stranger's six let two of them at you at a time
        for (One one : six.all) {
            if (!one.stands()) {
                boolean itself = RinneMastery.has(six.owner, RinnePath.OUTER, 3) && six.owner instanceof Player; // the third ring: nobody has to pick them up
                if (one.fell >= 0 && now - one.fell > LIES && itself && (judge == null || judge.body.isNoAi()) && pays(six)) {
                    one.fell = -1;
                    Vec3 at = RinneBells.floor(level, six.owner.position().add(Vec3.directionFromRotation(0, six.owner.yBodyRot).yRot((one.path.ordinal() - 2.5f) * 0.5f).scale(3)).add(0, 1, 0));
                    stand(level, six, one, at);
                } else if (one.fell >= 0 && now - one.fell > LIES && judge != null && !judge.body.isNoAi() && pays(six)) { // the Judge picks them up
                    one.fell = -1;
                    RinneArts.pose(judge.body, "bow", 34);
                    RinneArts.sound(level, judge.body.position(), NoirmSounds.RINNE_BELL_STRIKE.get(), 0.8f, 1.5f);
                    Vec3 at = RinneBells.floor(level, judge.body.position().add(judge.body.getLookAngle().multiply(1, 0, 1).normalize().scale(1.8)).add(0, 1, 0));
                    RinneClock.later(level, 16, () -> stand(level, six, one, at));
                }
                continue;
            }
            SparringNinja body = one.body;
            if (body.isNoAi() || BorrowedBody.isBorrowed(body)) {
                continue;
            }
            if (body.level() != level || body.distanceTo(six.owner) > leash + 24) {
                home(six, body);
                continue;
            }
            if (one.gripped != null) {
                grip(one, six.power);
                continue;
            }
            boolean far = body.distanceTo(six.owner) > leash;
            boolean fights = prey != null && !far && one.path != RinnePath.NARAKA && one.path != RinnePath.ANIMAL && (attacks < most || one.path == RinnePath.DEVA);
            if (fights && one.path == RinnePath.PRETA && prey.distanceTo(six.owner) > 16 && six.prey == null) {
                fights = false; // it stays by whoever it guards
            }
            body.setTarget(fights ? prey : null);
            if (fights) {
                attacks++;
            } else if (prey == null && six.spot == null && six.owner instanceof Player) {
                follows(six, body, place++);
            } else if (prey == null && six.spot == null && !(six.owner instanceof Player)) { // they walk where they walk
                Vec3 beside = six.owner.position().add(Vec3.directionFromRotation(0, six.owner.yBodyRot).yRot((one.path.ordinal() - 2.5f) * 0.5f + Mth.PI).scale(3.2));
                if (body.distanceToSqr(beside) > 4) {
                    body.getNavigation().moveTo(beside.x, beside.y, beside.z, body.distanceToSqr(beside) > 64 ? 1.2 : 0.75);
                }
            } else if (six.spot != null && body.distanceToSqr(six.spot) > 25) {
                body.getNavigation().moveTo(six.spot.x, six.spot.y, six.spot.z, 1.3);
            } else if (prey != null && one.path != RinnePath.PRETA) { // whoever may not strike circles
                Vec3 off = body.position().subtract(prey.position()).multiply(1, 0, 1);
                double keep = one.path == RinnePath.NARAKA ? 16 : one.path == RinnePath.ANIMAL ? 12 : 7;
                Vec3 to = prey.position().add(off.normalize().yRot(0.35f * (one.path.ordinal() % 2 == 0 ? 1 : -1)).scale(keep));
                body.getNavigation().moveTo(to.x, to.y, to.z, 1.15);
                body.getLookControl().setLookAt(prey, 30, 30);
            }
            if (now >= one.ready && CombatSystem.canAct(body)) {
                int rest = power(six.owner, one, prey, six.power, six.grown, false);
                if (rest > 0) {
                    one.ready = now + (long) (rest * (1.15f - 0.45f * six.grown));
                }
            }
        }
    }

    // ---------------------------------------------------------------- behind you, in a line

    /** Pixels don't matter here: blocks between you and the first, and between each and the next. */
    private static final double FIRST = 2.6, NEXT = 1.9;

    private static void walked(Six six) {
        Vec3 at = six.owner.position();
        if ((six.owner.onGround() || six.owner.isInWater() || six.way.isEmpty()) && (six.way.isEmpty() || six.way.peekFirst().distanceTo(at) > 0.6)) {
            if (!six.way.isEmpty() && six.way.peekFirst().distanceTo(at) > 12) { // they didn't walk there
                six.way.clear();
            }
            six.way.addFirst(at);
            while (six.way.size() > 40) {
                six.way.removeLast();
            }
        }
    }

    /** The place {@code far} blocks back on the way {@code six}'s owner came. */
    private static Vec3 behind(Six six, double far) {
        Vec3 last = six.owner.onGround() ? six.owner.position() : six.way.isEmpty() ? six.owner.position() : six.way.peekFirst(), way = null;
        for (Vec3 step : six.way) {
            double long_ = step.distanceTo(last);
            if (long_ >= far && long_ > 1e-4) {
                return last.lerp(step, far / long_);
            }
            if (long_ > 0.05) {
                way = step.subtract(last).multiply(1, 0, 1).normalize();
            }
            far -= long_;
            last = step;
        }
        return last.add((way == null ? Vec3.directionFromRotation(0, six.owner.yBodyRot).reverse() : way).scale(far));
    }

    private static void follows(Six six, SparringNinja body, int place) {
        Vec3 to = behind(six, FIRST + NEXT * place);
        double far = body.position().distanceTo(to);
        if (far > 0.9) {
            body.getNavigation().moveTo(to.x, to.y, to.z, far > 9 ? 1.7 : far > 3.5 ? 1.3 : six.owner.isSprinting() ? 1.35 : 0.95);
        } else {
            body.getNavigation().stop();
            Vec3 ahead = body.position().add(Vec3.directionFromRotation(0, six.owner.getYRot()).scale(12));
            body.getLookControl().setLookAt(ahead.x, body.getEyeY(), ahead.z, 12, 12); // they look where you look, never at you
        }
        body.setSprinting(far > 3.5);
    }

    /** Do six of somebody's walk near {@code body}? Nobody says a word then. */
    public static boolean near(LivingEntity body, double far) {
        for (Six six : ALL.values()) {
            for (One one : six.all) {
                if (one.stands() && one.body.level() == body.level() && one.body.distanceToSqr(body) < far * far) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- somebody knew them

    private static final int LOOKS = 40, SHOCK = 74, AGAIN = 500;
    private static final double SEES = 15, LIVED = 130;

    /** A neighbour, a cousin: they see that face again, say its name, and then they see the eyes. */
    private static void known(Six six, ServerLevel level, long now) {
        six.known = now + LOOKS;
        if (!(six.owner instanceof ServerPlayer player)) {
            return;
        }
        for (One one : six.all) {
            if (!one.stands() || one.body.isNoAi()) {
                continue;
            }
            for (Mob friend : level.getEntitiesOfClass(Mob.class, one.body.getBoundingBox().inflate(SEES), m -> knew(level, one, m) && !six.knew.contains(m.getUUID()) && fair(six, m) && m.getTarget() == null)) {
                if (!friend.hasLineOfSight(one.body)) {
                    continue;
                }
                six.knew.add(friend.getUUID());
                six.known = now + AGAIN;
                friend.getNavigation().stop();
                CombatSystem.stun(friend, SHOCK);
                face(friend, one.body);
                Voices.say(friend, "dread.noirm.known", 5, SHOCK - 8, one.who.name());
                RinneClock.later(level, SHOCK, () -> {
                    if (!friend.isAlive()) {
                        return;
                    }
                    face(friend, player);
                    Voices.say(friend, "dread.noirm.hate", 5, 80, com.noirm.creator.NinjaNames.first(player));
                    com.noirm.heart.Standing.of(level).add(player, friend.blockPosition(), -12, "message.noirm.standing.six");
                    if (friend instanceof SparringNinja ninja && !ninja.isYielded()) {
                        ninja.setLastHurtByMob(player);
                        ninja.setTarget(player);
                    }
                });
                return;
            }
        }
    }

    private static boolean knew(ServerLevel level, One one, Mob body) {
        if (body instanceof SparringNinja ninja && (is(ninja) || ninja.leaderId() != null) || !(body instanceof SparringNinja) && !(body instanceof net.minecraft.world.entity.npc.AbstractVillager)) {
            return false;
        }
        if (body instanceof SparringNinja ninja && !ninja.clanId().isEmpty() && ninja.clanId().equals(one.body.clanId())) {
            return true;
        }
        return one.who.level().equals(level.dimension().location()) && one.who.at().distanceTo(body.position()) < LIVED && Math.floorMod(body.getUUID().getLeastSignificantBits() ^ one.who.id().getLeastSignificantBits(), 4L) == 0;
    }

    // ---------------------------------------------------------------- they stay with you

    /** The player is back (another day, another world): so are the six, for nothing. */
    static void back(ServerPlayer player) {
        ShinobiCapability.get(player).ifPresent(data -> {
            RinneData rinne = data.eyes().rinne();
            if (!rinne.sixUp() || !rinne.has() || any(player)) {
                return;
            }
            List<WheelDead.Dead> dead = WheelDead.of(player.server).beaten(player.getUUID());
            if (dead.isEmpty()) {
                rinne.setSixUp(false);
                return;
            }
            RinneClock.later(player.serverLevel(), 50, () -> {
                if (player.isAlive() && !any(player) && !player.hasDisconnected()) {
                    raise(player, java.util.Arrays.asList(picked(dead, rinne.places())), Rinnegan.power(player), Rinnegan.grown(rinne, RinnePath.OUTER));
                }
            });
        });
    }

    /** What all of them wear, whoever they were: the coat of their path; the hands and the face stay as they were. */
    static void dress(SparringNinja body, RinnePath path) {
        var head = body.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
        String hat = head.isEmpty() ? "" : net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(head.getItem()).getPath();
        if (!hat.contains("headband") && !hat.contains("protector")) {
            body.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.item.ItemStack.EMPTY);
        }
        body.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, com.noirm.gear.WheelCoatItem.of(path));
        body.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.item.ItemStack.EMPTY);
    }

    private static boolean pays(Six six) {
        return !(six.owner instanceof ServerPlayer player) || ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(d.getMaxChakra() * AGAIN_SHARE)).orElse(false);
    }

    private static void home(Six six, SparringNinja body) {
        Vec3 at = six.owner.position().add(Vec3.directionFromRotation(0, six.owner.getYRot()).scale(-2.5));
        if (body.level() == six.owner.level()) {
            Rinnegan.ripple((ServerLevel) body.level(), body.position().add(0, 0.1, 0), 2f, 0.2f, 10, 0.8f, 0.4f, RinnePath.OUTER.color(), RinnePackets.Ripple.FLAT);
            body.teleportTo(at.x, six.owner.getY(), at.z);
            Rinnegan.ripple((ServerLevel) body.level(), at.add(0, 0.1, 0), 0.2f, 2f, 10, 0.8f, 0.4f, RinnePath.OUTER.color(), RinnePackets.Ripple.FLAT);
        } else {
            body.discard(); // another world: the Judge will pick them up there
        }
    }

    private static boolean fair(Six six, LivingEntity body) {
        return body != null && body.isAlive() && body.level() == six.owner.level() && !Kin.with(six.owner, body) && !(body instanceof Player p && (p.isCreative() || p.isSpectator()));
    }

    /** What any of them sees, all of them see. */
    private static LivingEntity prey(Six six) {
        LivingEntity owner = six.owner;
        long now = owner.level().getGameTime();
        if (six.word < now || six.prey != null && !fair(six, six.prey)) {
            six.prey = null;
            if (six.word < now) {
                six.spot = null;
            }
        }
        if (six.prey != null) {
            return six.prey;
        }
        if (owner instanceof Mob mob && fair(six, mob.getTarget())) {
            return mob.getTarget();
        }
        for (LivingEntity last : new LivingEntity[] {owner.getLastHurtMob(), owner.getLastHurtByMob()}) {
            if (fair(six, last) && last.distanceTo(owner) < 48 && (last != owner.getLastHurtMob() || owner.tickCount - owner.getLastHurtMobTimestamp() < 300) && (last != owner.getLastHurtByMob() || owner.tickCount - owner.getLastHurtByMobTimestamp() < 300)) {
                return last;
            }
        }
        LivingEntity best = null;
        double near = 32 * 32;
        for (One one : six.all) {
            if (!one.stands()) {
                continue;
            }
            LivingEntity by = one.body.getLastHurtByMob();
            if (fair(six, by) && one.body.tickCount - one.body.getLastHurtByMobTimestamp() < 200) {
                return by;
            }
            LivingEntity still = one.body.getTarget();
            if (fair(six, still) && still.distanceTo(owner) < 64) {
                return still;
            }
        }
        for (Mob mob : owner.level().getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(32), m -> fair(six, m) && m.getTarget() != null && Kin.with(owner, m.getTarget()))) {
            if (mob.distanceToSqr(owner) < near) {
                near = mob.distanceToSqr(owner);
                best = mob;
            }
        }
        return best;
    }

    static void face(LivingEntity body, LivingEntity at) {
        body.lookAt(EntityAnchorArgument.Anchor.EYES, at.getBoundingBox().getCenter());
        body.setYBodyRot(body.getYRot());
        body.setYHeadRot(body.getYRot());
    }

    /** What its path can do, if this is a moment for it ({@code yours}: you are in it, and want it now). Returns how long it rests after, 0: it did nothing. */
    static int power(LivingEntity owner, One one, LivingEntity prey, float power, float grown, boolean yours) {
        SparringNinja body = one.body;
        ServerLevel level = (ServerLevel) body.level();
        float p = power * (0.55f + 0.35f * grown);
        double far = prey == null ? 1e9 : body.distanceTo(prey);
        if (prey != null && !yours) {
            face(body, prey);
        }
        switch (one.path) {
            case DEVA -> {
                long close = RinneArts.foes(level, body, body.position(), 7).stream().filter(e -> prey == e || RinneBells.against(owner, e)).count();
                if (yours ? prey == null || far < 6 : close >= 3 || close >= 1 && body.getHealth() < body.getMaxHealth() * 0.4f) {
                    RinneArts.push(body, 0f, p, grown);
                    return 130;
                }
                if (far > 7 && far < 26 && body.hasLineOfSight(prey)) {
                    RinneArts.pull(body, p);
                    return 100;
                }
            }
            case ASURA -> {
                if (!RinneArms.out(body)) {
                    RinneArms.unfold(body, null);
                }
                if (yours && prey == null || far > 6 && far < 48) {
                    if (grown > 0.45f && level.random.nextInt(3) == 0) {
                        RinneArms.shot(body, p, 0.3f);
                        return 220;
                    }
                    RinneArms.volley(body, p);
                    return 110;
                }
            }
            case ANIMAL -> {
                if ((yours || far < 40) && RinneBeasts.pack(body).size() < (grown > 0.5f ? 2 : 1)) {
                    BeastKind[] fits = {BeastKind.OX, BeastKind.DOG, BeastKind.RHINO, BeastKind.CENTIPEDE, BeastKind.CHAMELEON, BeastKind.LOBSTER, BeastKind.PANDA};
                    RinneArts.pose(body, "call", 22);
                    RinneBeasts.raise(body, fits[level.random.nextInt(fits.length)], p, grown * 0.6f);
                    return 420;
                }
            }
            case PRETA -> {
                boolean shots = !level.getEntitiesOfClass(Projectile.class, body.getBoundingBox().inflate(14), s -> !(s.getOwner() != null && Kin.with(owner, s.getOwner()))).isEmpty();
                boolean open = RinneHunger.isOpen(body);
                if (RinneHunger.hoard(body) > body.maxChakra() * 0.5f && far < 12 || yours && RinneHunger.hoard(body) > 10) {
                    RinneHunger.open(body, false);
                    RinneHunger.give(body, p);
                    return 80;
                }
                if (yours || prey != null) {
                    boolean wants = yours ? !open : shots || prey instanceof SparringNinja ninja && com.noirm.jutsu.JutsuCaster.isWeaving(ninja) || prey instanceof Player player && com.noirm.jutsu.JutsuCaster.isWeaving(player);
                    if (wants != open) {
                        RinneHunger.open(body, wants);
                        return wants ? 60 : 30;
                    }
                } else if (open) {
                    RinneHunger.open(body, false);
                    return 40;
                }
            }
            case HUMAN -> {
                LivingEntity weak = prey != null && far < 3.4 + prey.getBbWidth() * 0.5 ? prey : null;
                if (weak != null && (yours || CombatSystem.isStaggered(weak) || weak.getHealth() < weak.getMaxHealth() * 0.4f)) {
                    one.gripped = weak;
                    one.grips = level.getGameTime();
                    RinneArts.pose(body, "soul", 46);
                    CombatSystem.stun(weak, 50);
                    RinneArts.pose(weak, "held", 44);
                    RinneArts.sound(level, weak.position(), NoirmSounds.RINNE_SOUL.get(), 1.3f, 1.3f);
                    Rinnegan.near(level, weak.position(), 96, new RinnePackets.Soul(weak.getId(), body.getId(), RinnePackets.Soul.PULLS));
                    return 260;
                }
            }
            case NARAKA -> {
                if (yours || prey != null && far < 40) {
                    RinneBells.judge(body, prey, prey == null ? RinneArts.aim(body, 40) : prey.position(), p, 0f);
                    return 460;
                }
            }
            default -> { }
        }
        return 0;
    }

    /** The one of People has somebody by the soul: two seconds, if nothing moves it. */
    static void grip(One one, float power) {
        LivingEntity body = one.gripped;
        long held = one.body.level().getGameTime() - one.grips;
        boolean lost = !body.isAlive() || CombatSystem.isStaggered(one.body) || one.body.distanceTo(body) > 5 + body.getBbWidth();
        if (lost || held >= 42) {
            one.gripped = null;
            CombatSystem.clearStun(body);
            RinneArts.pose(body, "rest", 8);
            boolean whole = !lost && !GazePower.fortress(body) && body.getHealth() < body.getMaxHealth() * 0.6f;
            Rinnegan.near((ServerLevel) one.body.level(), body.position(), 96, new RinnePackets.Soul(body.getId(), one.body.getId(), whole ? RinnePackets.Soul.OUT : RinnePackets.Soul.BACK));
            if (whole) {
                RinneMinds.tear(one.body, body);
            } else if (!lost) { // it tears loose, and not whole
                com.noirm.jutsu.JutsuEffects.hit(one.body, body, Math.min(24f, body.getMaxHealth() * 0.2f) * power, 0f, 20f, 10, Vec3.ZERO);
            }
            return;
        }
        face(one.body, body);
        one.body.getNavigation().stop();
        body.setDeltaMovement(0, Math.min(0, body.getDeltaMovement().y), 0);
    }

    // ---------------------------------------------------------------- being one of them

    /** A body you may step into ({@link BorrowedBody}), or null. */
    public static BorrowedBody.Lent lent(Mob mob) {
        One one = BODIES.isEmpty() ? null : BODIES.get(mob);
        if (one == null) {
            return null;
        }
        return new BorrowedBody.Lent() {
            @Override
            public boolean lentTo(ServerPlayer player) {
                Six six = ALL.get(player.getUUID());
                return six != null && six.all.contains(one) && ShinobiCapability.get(player).map(d -> d.eyes().isRinneOpen()).orElse(false);
            }

            @Override
            public boolean strike(boolean heavy) { // the heavy blow is its path's
                long now = mob.level().getGameTime();
                Six six = ALL.values().stream().filter(s -> s.all.contains(one)).findFirst().orElse(null);
                if (!heavy || six == null || now < one.ready || one.gripped != null) {
                    return false;
                }
                int rest = power(six.owner, one, RinneArms.aimed(mob, 40), six.power, six.grown, true);
                one.ready = now + Math.round(rest * 0.6f);
                return rest > 0;
            }
        };
    }

    // ---------------------------------------------------------------- nobody is lost with them

    @SubscribeEvent
    public static void neverFromDisk(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity() instanceof SparringNinja body && is(body)) {
            event.setCanceled(true);
        }
    }

    /** They don't strike each other, and nothing of whoever they belong to strikes them. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void ourOwn(LivingAttackEvent event) {
        if (!BODIES.isEmpty() && BODIES.containsKey(event.getEntity()) && event.getSource().getEntity() != null && Kin.with(event.getEntity(), event.getSource().getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void sixDrop(LivingDropsEvent event) {
        if (is(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void sixTeach(LivingExperienceDropEvent event) {
        if (is(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    // ---------------------------------------------------------------- telling the client

    private static void tell(Six six) {
        if (six.owner instanceof ServerPlayer player) {
            int[] ids = new int[COUNT];
            List<Component> names = new ArrayList<>();
            java.util.Arrays.fill(ids, -1);
            for (int i = 0; i < COUNT; i++) {
                names.add(Component.empty());
            }
            for (One one : six.all) {
                ids[one.path.ordinal()] = one.stands() ? one.body.getId() : 0;
                names.set(one.path.ordinal(), Component.literal(one.who.name()));
            }
            NoirmNetwork.sendToPlayer(player, new RinnePackets.Bodies(ids, names));
        }
    }

    /** One line each about who they are and how they are (the command, tests). */
    public static List<String> said(LivingEntity owner) {
        Six six = ALL.get(owner.getUUID());
        return six == null ? List.of() : six.all.stream().sorted(Comparator.comparing(o -> o.path)).map(o -> o.path.key() + " " + o.who.name() + (o.stands() ? " " + Math.round(o.body.getHealth()) : " fallen")).toList();
    }

    @SubscribeEvent
    public static void sixStopped(ServerStoppedEvent event) {
        ALL.clear();
        BODIES.clear();
    }
}
