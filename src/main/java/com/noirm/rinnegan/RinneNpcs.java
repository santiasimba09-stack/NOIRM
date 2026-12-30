package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.config.NoirmConfig;
import com.noirm.dojutsu.Mangekyo;
import com.noirm.dojutsu.MangekyoNpcs;
import com.noirm.entity.SparringNinja;
import com.noirm.gametest.TestWorld;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.network.NoirmNetwork;
import com.noirm.registry.NoirmEntities;
import com.noirm.sound.NoirmSounds;
import com.noirm.training.TrainingSystem;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Who else has the rings (docs/WAVE_RINNEGAN.md; the owner: "elite ninja, but just a tiny percentage, we can also add madara and nagato").
 * An elite ninja in hundreds, whose eyes look like anybody's until somebody fights them; Madara, once half of him is beaten; Nagato, who
 * sits still and has six others fight for him; a stranger who walks past with six bodies and wants nothing from you; the Ash Regent's
 * one eye; and, very rarely, somebody of your own crew. They turn the paths just as you do ({@link RinneSix#power}), with a warning
 * first: a ring runs in on them before anything comes out. Whoever brings one down decides what becomes of the eyes.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneNpcs {
    public static final String TAG = "NoirmRinnegan";
    private static final String ROLLED = "NoirmRinneganRolled";

    public enum Kind {
        WILD(0.8f, 0.35f, 90), MADARA(1f, 0.7f, 70), NAGATO(1f, 0.6f, 80), STRANGER(1f, 0.55f, 80), REGENT(0.85f, 0.4f, 150), CREW(0.8f, 0.3f, 130), TEACHER(0.8f, 0.5f, 100);

        /** How hard their paths strike, how practised they are, and the least ticks between two of them. */
        final float power, grown;
        final int breath;

        Kind(float power, float grown, int breath) {
            this.power = power;
            this.grown = grown;
            this.breath = breath;
        }
    }

    /** Ticks a ring runs in on them before a path comes out, and how long a great push gathers. */
    static final int WARNS = 13, GATHERS = 80;
    /** Of the strongest ninja this many times as many have them as of the merely strong. */
    private static final float BEST = 3f;
    /** An ordinary ninja closes them again so long after a fight. */
    private static final int CLOSES = 300;
    /** Where Madara's open, where he calls a star (shares of his health); how far off Nagato lets nobody come. */
    private static final float SECOND_WIND = 0.6f, LATE = 0.5f, STAR = 0.32f;
    static final double NEAR = 38;

    private static final class Mind {
        long sat;
        final Map<RinnePath, RinneSix.One> arts = new EnumMap<>(RinnePath.class);
        RinnePath picked;
        long next, gathers = -1, great = -1, last;
        boolean six, moon, star, stands;
    }

    /** In the data of a body that came with its own words. */
    static final String OWN_WORDS = "noirm_own_words";

    private static final Map<LivingEntity, Mind> MINDS = Rinnegan.bodies();

    private RinneNpcs() {}

    // ---------------------------------------------------------------- whose they are

    public static boolean has(LivingEntity body) {
        return body instanceof SparringNinja && body.getPersistentData().contains(TAG);
    }

    /** Somebody who came with their own words (an owner of the rings with a name, a visitor of {@link RinneFate}): no everyday lines from them. */
    public static boolean ownWords(LivingEntity body) {
        return has(body) && kind(body) != Kind.WILD && kind(body) != Kind.CREW || body.getPersistentData().getBoolean(OWN_WORDS);
    }

    public static Kind kind(LivingEntity body) {
        return Kind.values()[Mth.clamp(body.getPersistentData().getCompound(TAG).getByte("Kind"), 0, Kind.values().length - 1)];
    }

    /** {@code ninja} has the rings from now on: {@code eyes} of them (1-2), shown or not yet. {@code path}: the one they know best. */
    public static void make(SparringNinja ninja, Kind kind, RinnePath path, int eyes, boolean open) {
        CompoundTag tag = new CompoundTag();
        tag.putByte("Kind", (byte) kind.ordinal());
        tag.putByte("Best", (byte) path.ordinal());
        tag.putByte("Path", (byte) path.ordinal());
        tag.putByte("Second", (byte) RinnePath.byId((path.ordinal() + 1 + ninja.getRandom().nextInt(5)) % 6).ordinal());
        tag.putByte("Eyes", (byte) eyes);
        tag.putBoolean("Open", open);
        ninja.getPersistentData().put(TAG, tag);
        ninja.getPersistentData().putBoolean(ROLLED, true);
        MINDS.remove(ninja);
        if (kind == Kind.WILD) { // long and dark, with their own path's rings sewn in, whoever they are
            RinneSix.dress(ninja, path);
            ninja.setDropChance(net.minecraft.world.entity.EquipmentSlot.CHEST, 0.3f);
        }
        apply(ninja);
    }

    /** They have eyes like anybody's again. */
    static void gone(SparringNinja ninja) {
        ninja.getPersistentData().remove(TAG);
        MINDS.remove(ninja);
        ninja.setMangekyoLook(0);
    }

    public static RinnePath best(LivingEntity body) {
        return RinnePath.byId(body.getPersistentData().getCompound(TAG).getByte("Best"));
    }

    /** What their eyes add to how they look ({@link Rinnegan#look}), beside any other pattern in them. */
    public static int look(LivingEntity body) {
        CompoundTag tag = body.getPersistentData().getCompound(TAG);
        boolean throne = body instanceof SparringNinja ninja && ninja.isNoAi() && kind(body) == Kind.NAGATO; // his were never shut
        return tag.getBoolean("Open") || throne ? Rinnegan.look(tag.getByte("Eyes"), RinnePath.byId(tag.getByte("Path"))) | (throne ? RinneSix.THRONE : 0) : 0;
    }

    private static void apply(SparringNinja ninja) {
        int own = MangekyoNpcs.hasMangekyo(ninja) ? ninja.mangekyoLook() & 0xFFFF : 0, look = own | look(ninja);
        if (ninja.mangekyoLook() != look && !RinneSix.is(ninja)) { // one of the six looks through its master's eyes
            ninja.setMangekyoLook(look);
        }
    }

    private static void turn(SparringNinja ninja, RinnePath path) {
        ninja.getPersistentData().getCompound(TAG).putByte("Path", (byte) path.ordinal());
        apply(ninja);
    }

    private static void show(SparringNinja ninja, boolean open) {
        ninja.getPersistentData().getCompound(TAG).putBoolean("Open", open);
        apply(ninja);
    }

    // ---------------------------------------------------------------- the few

    /** One in hundreds of those who are any good. Rolled once in a life. */
    private static void roll(SparringNinja ninja) {
        CompoundTag own = ninja.getPersistentData();
        if (own.getBoolean(ROLLED)) {
            return;
        }
        own.putBoolean(ROLLED, true);
        if (ninja.isResident() || ninja.leaderId() != null || ninja.getClass() != SparringNinja.class || ninja.isSimCopy() || own.getBoolean(WheelDead.NOBODY)
                || com.noirm.bounty.Legendary.isLegendary(ninja) || TestWorld.isTestServer(ninja.getServer()) || !NoirmConfig.RINNEGAN.get().equals("normal")) {
            return;
        }
        if (chosen(com.noirm.bounty.NinjaClass.of(ninja), ninja.getRandom().nextFloat())) {
            make(ninja, Kind.WILD, RinnePath.byId(ninja.getRandom().nextInt(6)), 2, false);
            AttributeInstance health = ninja.getAttribute(Attributes.MAX_HEALTH);
            if (health != null) {
                health.setBaseValue(health.getBaseValue() * 1.5);
                ninja.setHealth(ninja.getMaxHealth());
            }
        }
    }

    /** {@code roll} 0-1: is a ninja of that class one of them? */
    public static boolean chosen(com.noirm.bounty.NinjaClass rank, float roll) {
        float chance = NoirmConfig.RINNE_NPCS.get().floatValue() / 100f;
        return switch (rank) {
            case S -> roll < chance * BEST;
            case A -> roll < chance;
            default -> false;
        };
    }

    // ---------------------------------------------------------------- a life with them

    @SubscribeEvent
    public static void ringsLive(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof SparringNinja ninja) || !(ninja.level() instanceof ServerLevel level)) {
            return;
        }
        if (ninja.tickCount == 25) {
            roll(ninja);
        }
        if (has(ninja) && ninja.isAlive()) {
            tick(level, ninja);
        }
    }

    public static void tick(ServerLevel level, SparringNinja ninja) {
        Kind kind = kind(ninja);
        Mind mind = MINDS.computeIfAbsent(ninja, n -> new Mind());
        long now = level.getGameTime();
        if (now >= mind.sat && ninja.tickCount > 4 && sitting(ninja)) {
            RinneArts.pose(ninja, "sit", 82);
        }
        if (ninja.tickCount % 10 == 5) {
            apply(ninja);
        }
        if (ninja.isYielded()) {
            if (mind.six || mind.great >= 0 || mind.gathers >= 0) {
                rest(ninja, mind);
            }
            return;
        }
        LivingEntity prey = prey(level, ninja, kind);
        boolean open = ninja.getPersistentData().getCompound(TAG).getBoolean("Open");
        if (!open) {
            if (prey != null && opens(ninja, kind, prey)) {
                wake(level, ninja, kind);
                mind.next = now + 34;
                mind.last = now;
            }
            return;
        }
        if (kind == Kind.NAGATO || kind == Kind.STRANGER) {
            sits(level, ninja, mind, kind, prey, now);
        }
        if (prey == null) {
            if (kind == Kind.WILD || kind == Kind.CREW) {
                if (now - mind.last > CLOSES) {
                    show(ninja, false);
                    Rinnegan.ripple(level, ninja.getEyePosition(), 2.5f, 0.1f, 10, 0.5f, 0.4f, 0xB9A4FF, 0);
                }
            }
            mind.gathers = -1;
            return;
        }
        mind.last = now;
        if (kind == Kind.TEACHER || ninja.isNoAi() && kind != Kind.NAGATO) {
            return;
        }
        RinneSix.One soul = mind.arts.get(RinnePath.HUMAN);
        if (soul != null && soul.gripped != null) {
            RinneSix.grip(soul, kind.power);
            return;
        }
        if (mind.great >= 0) {
            great(level, ninja, mind, now);
            return;
        }
        if (mind.gathers >= 0) {
            comes(level, ninja, mind, kind, prey, now);
            return;
        }
        if (now < mind.next || !CombatSystem.canAct(ninja) || !ninja.isNoAi() && !ninja.hasLineOfSight(prey) && ninja.distanceTo(prey) > 12) {
            return;
        }
        if (kind == Kind.MADARA && !mind.star && ninja.getHealth() < ninja.getMaxHealth() * STAR) { // the sky is his last word
            mind.star = true;
            mind.next = now + 160;
            RinneArts.pose(ninja, "star", 60);
            say(level, ninja, "madara.star");
            RinneStar.call(ninja, prey.position(), 0.7f, 0f);
            return;
        }
        RinnePath pick = pick(level, ninja, kind, mind, prey, now);
        if (pick == null) {
            mind.next = now + 8;
            return;
        }
        turn(ninja, pick);
        mind.picked = pick;
        mind.gathers = now;
        Rinnegan.ripple(level, ninja.getBoundingBox().getCenter(), 3.4f, 0.2f, WARNS, 0.9f, 0.5f, pick.color(), 0);
        Rinnegan.ripple(level, ninja.position().add(0, 0.08, 0), 3.4f, 0.4f, WARNS, 0.9f, 0.4f, pick.color(), RinnePackets.Ripple.FLAT);
        RinneArts.sound(level, ninja.position(), NoirmSounds.RINNE_TURN.get(), 1.1f, pick.tone() + 0.35f);
    }

    /** The ring has run in: out it comes. Whoever staggers them in between has stopped it. */
    private static void comes(ServerLevel level, SparringNinja ninja, Mind mind, Kind kind, LivingEntity prey, long now) {
        if (CombatSystem.isStaggered(ninja)) {
            mind.gathers = -1;
            mind.next = now + 40;
            return;
        }
        if (now - mind.gathers < WARNS) {
            return;
        }
        mind.gathers = -1;
        RinneSix.One one = mind.arts.computeIfAbsent(mind.picked, p -> new RinneSix.One(p, ninja));
        RinneSix.face(ninja, prey);
        int rest = RinneSix.power(ninja, one, prey, kind.power, kind.grown, mind.picked != RinnePath.PRETA);
        one.ready = now + Math.round(rest * (1.5f - 0.5f * kind.grown));
        mind.next = now + (rest > 0 ? kind.breath + ninja.getRandom().nextInt(50) : 16);
    }

    /** Which path fits this moment: the ones they know best, and always the gods. */
    private static RinnePath pick(ServerLevel level, SparringNinja ninja, Kind kind, Mind mind, LivingEntity prey, long now) {
        CompoundTag tag = ninja.getPersistentData().getCompound(TAG);
        List<RinnePath> can = new ArrayList<>();
        for (RinnePath path : RinnePath.values()) {
            boolean knows = switch (kind) {
                case REGENT -> path == RinnePath.DEVA;
                case NAGATO, STRANGER, MADARA -> path != RinnePath.OUTER && (path != RinnePath.ASURA || kind == Kind.MADARA);
                default -> path == RinnePath.DEVA || path.ordinal() == tag.getByte("Best") || path.ordinal() == tag.getByte("Second");
            };
            RinneSix.One one = mind.arts.get(path);
            if (!knows || one != null && now < one.ready) {
                continue;
            }
            double far = ninja.distanceTo(prey);
            boolean fits = switch (path) {
                case DEVA -> far < 5.5 && (ninja.getHealth() < ninja.getMaxHealth() * 0.7f || CombatSystem.isStaggered(prey) || ninja.getRandom().nextInt(3) == 0) || far > 8 && far < 24 && ninja.hasLineOfSight(prey);
                case ASURA -> far > 7 && far < 44 || !RinneArms.out(ninja);
                case ANIMAL -> far < 38 && RinneBeasts.pack(ninja).isEmpty();
                case PRETA -> RinneHunger.isOpen(ninja) || weaves(prey) || !level.getEntitiesOfClass(Projectile.class, ninja.getBoundingBox().inflate(12), s -> s.getOwner() != ninja).isEmpty();
                case HUMAN -> far < 3.2 + prey.getBbWidth() * 0.5 && (CombatSystem.isStaggered(prey) || prey.getHealth() < prey.getMaxHealth() * 0.45f);
                case NARAKA -> far > 4 && far < 34;
                default -> false;
            };
            if (fits) {
                can.add(path);
                if (path == RinnePath.PRETA || path == RinnePath.HUMAN) {
                    return path; // now or never
                }
            }
        }
        return can.isEmpty() ? null : can.get(ninja.getRandom().nextInt(can.size()));
    }

    private static boolean weaves(LivingEntity body) {
        return body instanceof SparringNinja ninja && JutsuCaster.isWeaving(ninja) || body instanceof Player player && JutsuCaster.isWeaving(player);
    }

    // ---------------------------------------------------------------- the two who let six others fight

    private static void sits(ServerLevel level, SparringNinja ninja, Mind mind, Kind kind, LivingEntity prey, long now) {
        if (ninja.isNoAi() && prey != null) {
            turn(ninja, prey);
        }
        if (ninja.isNoAi() && now % 44 == 0) { // the wheel he sits in the middle of
            Rinnegan.ripple(level, ninja.position().add(0, 0.06, 0), 0.6f, 6.5f, 60, 0.35f, 0.22f, RinnePath.byId((int) (now / 44 % 6)).color(), RinnePackets.Ripple.FLAT);
        }
        if (prey == null) {
            if (kind == Kind.STRANGER && !mind.six) {
                mind.six = true;
                RinneSix.raise(ninja, bodies(level, ninja), kind.power, kind.grown);
            }
            return;
        }
        if (!mind.six) {
            mind.six = true;
            say(level, ninja, "nagato.six");
            RinneSix.raise(ninja, bodies(level, ninja), kind.power, kind.grown);
            mind.next = now + 200;
            return;
        }
        int down = RinneSix.fallen(ninja);
        if (!mind.moon && down >= 3 && LittleMoon.of(ninja) == null && LittleMoon.hasSky(level, prey.position())) {
            mind.moon = true;
            mind.next = now + 200;
            say(level, ninja, "nagato.moon");
            RinneArts.pose(ninja, "seed", 100);
            LittleMoon.call(ninja, prey.position(), 0.8f, 0f);
        } else if (!mind.stands && mind.six && down > 0 && !RinneSix.any(ninja)) { // nobody is left to fight for him
            mind.stands = true;
            ninja.stopRiding();
            ninja.setNoAi(false);
            ninja.setTarget(prey);
            say(level, ninja, "nagato.stands");
            mind.great = now;
            RinneArts.pose(ninja, "hold", GATHERS + 10);
            RinneArts.sound(level, ninja.position(), NoirmSounds.RINNE_BOWL.get(), 3f, 0.7f);
        }
    }

    /** Whoever comes near finds them sitting, not sitting down. */
    @SubscribeEvent
    public static void seenSitting(net.minecraftforge.event.entity.player.PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof SparringNinja ninja && ninja.level() instanceof ServerLevel && ninja.isNoAi() && has(ninja) && MINDS.get(ninja) != null) {
            satUntil(ninja, Math.min(3, (int) Math.max(0, MINDS.get(ninja).sat - ninja.level().getGameTime())));
        }
    }

    /** Cross-legged on nothing: Nagato, and whoever was let live with these eyes. */
    public static boolean sitting(LivingEntity body) {
        return body instanceof SparringNinja ninja && ninja.isNoAi() && has(ninja) && (kind(ninja) == Kind.NAGATO || kind(ninja) == Kind.TEACHER);
    }

    static void satUntil(LivingEntity body, int ticks) {
        if (body instanceof SparringNinja ninja) {
            MINDS.computeIfAbsent(ninja, n -> new Mind()).sat = body.level().getGameTime() + ticks;
        }
    }

    /** He doesn't get up for you. He turns. */
    private static void turn(SparringNinja ninja, LivingEntity to) {
        float yaw = (float) (Mth.atan2(to.getZ() - ninja.getZ(), to.getX() - ninja.getX()) * Mth.RAD_TO_DEG) - 90f;
        float now = Mth.approachDegrees(ninja.getYRot(), yaw, 3.5f);
        ninja.setYRot(now);
        ninja.setYBodyRot(now);
        ninja.setYHeadRot(now);
        if (ninja.getVehicle() != null) {
            ninja.getVehicle().setYRot(now);
        }
    }

    static boolean gathers(LivingEntity body) {
        Mind mind = MINDS.isEmpty() || !has(body) ? null : MINDS.get(body);
        return mind != null && mind.great >= 0 && body.level().getGameTime() - mind.great > 10;
    }

    /** They let go of what they were gathering, and it is this much. */
    static float gave(LivingEntity body) {
        Mind mind = MINDS.get(body);
        if (mind != null) {
            mind.great = -1;
            mind.next = body.level().getGameTime() + 120;
        }
        return body instanceof SparringNinja ninja && kind(ninja) == Kind.MADARA ? 0.7f : 0.45f;
    }

    /** Everything runs in on him, for four seconds. A blow hard enough lets it go to nothing. */
    private static void great(ServerLevel level, SparringNinja ninja, Mind mind, long now) {
        int t = (int) (now - mind.great);
        ninja.getNavigation().stop();
        if (t % 10 == 0) {
            RinneDread.under(level, ninja, ninja.position(), 40, 50);
        }
        if (t % 8 == 0) {
            Rinnegan.ripple(level, ninja.getBoundingBox().getCenter(), 14f, 0.4f, 16, 0.5f + 0.7f * t / GATHERS, 0.9f, RinnePath.DEVA.color(), 0);
            Rinnegan.ripple(level, ninja.position().add(0, 0.1, 0), 16f, 0.6f, 16, 0.8f, 0.6f, RinnePath.DEVA.color(), RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
        }
        if (t >= GATHERS) {
            mind.great = -1;
            mind.next = now + 120;
            RinneArts.push(ninja, 0.3f, 0.8f, 0f);
        }
    }

    /** One hard blow is enough to break what gathers. */
    @SubscribeEvent
    public static void greatBroken(LivingDamageEvent event) {
        Mind mind = has(event.getEntity()) ? MINDS.get(event.getEntity()) : null;
        if (mind == null || !(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        if (mind.great >= 0 && event.getAmount() >= event.getEntity().getMaxHealth() * 0.05f) {
            mind.great = -1;
            mind.next = level.getGameTime() + 100;
            RinneArts.pose(event.getEntity(), "rest", 8);
            Rinnegan.ripple(level, event.getEntity().getBoundingBox().getCenter(), 1f, 9f, 12, 0.7f, 1f, 0xFFFFFF, 0);
        }
        if (kind(event.getEntity()) == Kind.TEACHER && event.getSource().getEntity() instanceof Player && event.getEntity() instanceof SparringNinja ninja) {
            RinneTeachers.betrayed(ninja);
        }
    }

    /** Six who fell long before you came, in what they were buried in. */
    static List<WheelDead.Dead> bodies(ServerLevel level, SparringNinja owner) {
        List<WheelDead.Dead> all = new ArrayList<>();
        RandomSource random = RandomSource.create(owner.getUUID().getLeastSignificantBits());
        for (int i = 0; i < RinneSix.COUNT; i++) {
            SparringNinja one = NoirmEntities.SPARRING_NINJA.get().create(level);
            if (one == null) {
                continue;
            }
            one.moveTo(owner.getX(), owner.getY(), owner.getZ(), 0f, 0f);
            float strength = 95 + random.nextFloat() * 25;
            one.setCombatStats(strength, strength);
            one.finalizeSpawn(level, level.getCurrentDifficultyAt(owner.blockPosition()), MobSpawnType.EVENT, null, null);
            one.changeOutfit("shroud:" + (1 + random.nextInt(1 << 30)));
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                if (slot.isArmor()) {
                    one.setItemSlot(slot, ItemStack.EMPTY);
                }
            }
            one.setGearRolled(true);
            one.getPersistentData().putBoolean(ROLLED, true);
            one.getPersistentData().putBoolean(WheelDead.NOBODY, true);
            one.setCustomName(Component.literal(com.noirm.bounty.BingoBook.name(random)));
            all.add(WheelDead.page(level, one, null));
        }
        return all;
    }

    // ---------------------------------------------------------------- who they fight, and the moment they open

    private static LivingEntity prey(ServerLevel level, SparringNinja ninja, Kind kind) {
        LivingEntity target = ninja.getTarget();
        if (kind == Kind.NAGATO && target == null) {
            Player near = level.getNearestPlayer(ninja.getX(), ninja.getY(), ninja.getZ(), NEAR, p -> !p.isSpectator() && !((Player) p).isCreative());
            LivingEntity by = ninja.getLastHurtByMob();
            if (near != null && RinneNagato.talks(level, ninja, near)) {
                return null; // first he wants to know something
            }
            target = near != null ? near : by != null && by.isAlive() && by.distanceTo(ninja) < 80 ? by : null;
            if (target != null) {
                ninja.setTarget(target);
            }
        }
        return target != null && target.isAlive() && target.level() == level && !Kin.with(ninja, target) && !(target instanceof Player p && (p.isCreative() || p.isSpectator()))
                && target.distanceTo(ninja) < 96 ? target : null;
    }

    private static boolean opens(SparringNinja ninja, Kind kind, LivingEntity prey) {
        return switch (kind) {
            case MADARA -> ninja.getHealth() < ninja.getMaxHealth() * SECOND_WIND;
            case CREW -> ninja.getHealth() < ninja.getMaxHealth() * 0.6f || prey.getMaxHealth() > ninja.getMaxHealth() * 0.6f;
            default -> true;
        };
    }

    /** Whoever is beaten before their eyes ever opened isn't beaten yet: they open now, once. */
    public static boolean notYet(SparringNinja ninja) {
        if (!has(ninja) || !(ninja.level() instanceof ServerLevel level)) {
            return false;
        }
        CompoundTag tag = ninja.getPersistentData().getCompound(TAG);
        Kind kind = kind(ninja);
        if (tag.getBoolean("Open") || tag.getBoolean("Late") || kind != Kind.MADARA && kind != Kind.WILD) {
            return false;
        }
        tag.putBoolean("Late", true);
        ninja.setHealth(ninja.getMaxHealth() * LATE);
        wake(level, ninja, kind);
        Mind mind = MINDS.computeIfAbsent(ninja, n -> new Mind());
        mind.last = level.getGameTime();
        mind.next = mind.last + 34;
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void notDeadYet(LivingDeathEvent event) {
        if (event.getEntity() instanceof SparringNinja ninja && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && notYet(ninja)) {
            event.setCanceled(true);
        }
    }

    /** For a moment nothing else happens: their eyes were never what they looked like. */
    static void wake(ServerLevel level, SparringNinja ninja, Kind kind) {
        show(ninja, true);
        Vec3 eyes = ninja.getEyePosition();
        Rinnegan.ripple(level, eyes, 0.3f, 60f, 44, 1f, 1.6f, 0xB9A4FF, 0);
        Rinnegan.ripple(level, ninja.position().add(0, 0.1, 0), 0.5f, 18f, 30, 1f, 0.8f, best(ninja).color(), RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
        RinneArts.sound(level, eyes, NoirmSounds.RINNE_OPEN.get(), 2.2f, 1f);
        Vfx.quake(level, ninja.position(), 0.3f, 30);
        RinneArts.pose(ninja, "far_sight", 34);
        ninja.getNavigation().stop();
        if (kind == Kind.MADARA) {
            RinneArts.push(ninja, 0.12f, 0.8f, 0f);
            RinneShades.rise(ninja, 2, 0.7f, 2);
            say(level, ninja, "madara.opens");
        }
        if (kind == Kind.CREW || kind == Kind.REGENT) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(ninja) < 48 * 48 && !player.isSpectator() && player.connection != null) {
                player.connection.send(new ClientboundSetTitlesAnimationPacket(6, 46, 24));
                player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("npc.noirm.rings").withStyle(s -> s.withColor(0xB9A4FF))));
                player.connection.send(new ClientboundSetTitleTextPacket(ninja.getDisplayName().copy().withStyle(s -> s.withColor(0xEDE6FF))));
            }
        }
    }

    /** The Ash Regent's one eye ({@code regent/Regent}, from his second part on). */
    public static void regent(ServerLevel level, SparringNinja he) {
        make(he, Kind.REGENT, RinnePath.DEVA, 1, true);
        wake(level, he, Kind.REGENT);
    }

    static void say(ServerLevel level, SparringNinja ninja, String key) {
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(ninja) < 64 * 64) {
                player.sendSystemMessage(Component.translatable("villager.noirm.says", ninja.getDisplayName(), Component.translatable("npc.noirm.rings." + key)).withStyle(ChatFormatting.LIGHT_PURPLE));
            }
        }
    }

    /** All that was theirs lets go. */
    static void rest(SparringNinja ninja, Mind mind) {
        RinneSix.release(ninja, false);
        RinneBeasts.release(ninja);
        RinneShades.home(ninja);
        RinneHunger.open(ninja, false);
        if (mind != null) {
            mind.great = mind.gathers = -1;
            mind.six = false;
        }
    }

    // ---------------------------------------------------------------- what becomes of the eyes

    /** Beaten, and somebody stands over them: theirs to take, or to leave where they are. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void beaten(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof SparringNinja ninja)) {
            return;
        }
        if (event.getItemStack().getItem() instanceof RinneEyesItem && event.getEntity().isShiftKeyDown() && event.getEntity().getUUID().equals(ninja.leaderId())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (event.getEntity() instanceof ServerPlayer player) {
                given(player, ninja, event.getItemStack());
            }
            return;
        }
        if (!has(ninja)) {
            return;
        }
        Kind kind = kind(ninja);
        if (kind == Kind.CREW || kind == Kind.REGENT || kind == Kind.TEACHER && !(event.getEntity() instanceof ServerPlayer)) {
            return;
        }
        boolean down = ninja.isYielded() && event.getEntity().getUUID().equals(ninja.yieldedTo());
        if (!down && kind != Kind.TEACHER && (kind != Kind.STRANGER || ninja.getTarget() != null)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer player) {
            if (down) {
                NoirmNetwork.sendToPlayer(player, new RinnePackets.Mercy(ninja.getId(), ninja.getDisplayName(), best(ninja).ordinal()));
            } else if (kind == Kind.TEACHER) {
                RinneTeachers.lesson(player, ninja);
            } else {
                RinneStranger.speak(player, ninja);
            }
        }
    }

    /** Somebody else's rings, for one of your own. */
    public static void given(ServerPlayer player, SparringNinja ally, ItemStack eyes) {
        if (has(ally)) {
            player.displayClientMessage(Component.translatable("message.noirm.rinnegan.crew_has", ally.getDisplayName()).withStyle(ChatFormatting.GRAY), true);
            return;
        }
        make(ally, Kind.CREW, RinnePath.byId(ally.getRandom().nextInt(6)), 2, true);
        ally.setHealth(Math.max(1f, ally.getHealth() * 0.5f));
        CombatSystem.stun(ally, 40);
        if (!player.getAbilities().instabuild) {
            eyes.shrink(1);
        }
        wake(player.serverLevel(), ally, Kind.CREW);
        com.noirm.ally.AllyMind.respect(ally, 20f, null);
        player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.crew_given", ally.getDisplayName()).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    /** The answer: {@code take} their eyes, and them with it, or leave them and be taught. */
    public static void mercy(ServerPlayer player, int body, boolean take) {
        if (!(player.level().getEntity(body) instanceof SparringNinja ninja) || !has(ninja) || !ninja.isYielded() || !player.getUUID().equals(ninja.yieldedTo())
                || ninja.distanceTo(player) > 8) {
            return;
        }
        if (take) {
            ninja.hurt(player.damageSources().playerAttack(player), 1f); // blow: the last one (whoever yielded to you doesn't get up from it)
        } else {
            RinneTeachers.settle(player, ninja);
        }
    }

    /** What is left of them when they fall. */
    @SubscribeEvent
    public static void eyesLeft(LivingDropsEvent event) {
        if (event.getEntity() instanceof SparringNinja ninja && has(ninja) && kind(ninja) != Kind.REGENT && !ninja.getPersistentData().getBoolean(WheelDead.NOBODY)) {
            event.getDrops().add(new ItemEntity(ninja.level(), ninja.getX(), ninja.getY() + 0.5, ninja.getZ(), RinneEyesItem.of(ninja.getName().getString())));
        }
    }

    // ---------------------------------------------------------------- keeping them as they were

    /** Nobody's six come back from the disk, so whoever had them calls them again. A teacher picks no fights. */
    @SubscribeEvent
    public static void ringsSeen(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof SparringNinja ninja && has(ninja)) {
            apply(ninja);
        }
    }

    @SubscribeEvent
    public static void teachersDontFight(LivingChangeTargetEvent event) {
        if (event.getNewTarget() != null && event.getEntity() instanceof SparringNinja ninja && has(ninja)) {
            Kind kind = kind(ninja);
            if (kind == Kind.TEACHER || kind == Kind.STRANGER && event.getNewTarget() != ninja.getLastHurtByMob() && !(event.getNewTarget() instanceof net.minecraft.world.entity.monster.Monster)) {
                event.setCanceled(true);
            }
        }
        // and nobody who has eyes in their head starts one with them (or with somebody who is in the middle of a sentence)
        if (event.getNewTarget() instanceof SparringNinja other && has(other) && event.getEntity() != other && event.getEntity().getLastHurtByMob() != other) {
            Kind kind = kind(other);
            if (kind == Kind.STRANGER || kind == Kind.TEACHER || kind == Kind.NAGATO && other.getTarget() == null) {
                event.setCanceled(true);
            }
        }
    }

    // ---------------------------------------------------------------- one of your own

    /** Eternal eyes, a bond with nothing left to add to it, and the edge of death: then, one time in so many, the rings. */
    private static final float EDGE = 0.12f, WAKES = 0.08f;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void crewEdge(LivingDamageEvent event) {
        if (event.getEntity() instanceof SparringNinja ally && ally.level() instanceof ServerLevel level && event.getAmount() > 0) {
            float left = ally.getHealth() - event.getAmount();
            if (left > 0 && left <= ally.getMaxHealth() * EDGE && canWake(ally) && ally.getRandom().nextFloat() < WAKES) {
                crewWakes(level, ally);
            }
        }
    }

    /** Whether somebody of your crew carries everything it takes. */
    public static boolean canWake(SparringNinja ally) {
        return ally.leaderId() != null && !has(ally) && MangekyoNpcs.hasMangekyo(ally) && MangekyoNpcs.isEternal(ally) && ally.respect() >= Mangekyo.BOND_RESPECT;
    }

    public static void crewWakes(ServerLevel level, SparringNinja ally) {
        make(ally, Kind.CREW, RinnePath.byId(ally.getRandom().nextInt(6)), 2, true);
        ally.setHealth(ally.getMaxHealth());
        wake(level, ally, Kind.CREW);
        RinneArts.push(ally, 0.12f, 0.6f, 0f);
        Player leader = level.getPlayerByUUID(ally.leaderId());
        if (leader != null) {
            leader.sendSystemMessage(Component.translatable("message.noirm.rinnegan.crew_wakes", ally.getDisplayName()).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }

    /** What they are, for the command and the tests. */
    public static SparringNinja spawn(ServerLevel level, Kind kind, BlockPos at) {
        return switch (kind) {
            case NAGATO -> RinneLegends.nagato(level, at);
            case MADARA -> RinneLegends.madara(level, at);
            case STRANGER -> RinneStranger.comes(level, at, null);
            default -> {
                SparringNinja ninja = com.noirm.clanlife.ClanPeople.make(level, null, at, 100);
                if (ninja != null) {
                    make(ninja, Kind.WILD, RinnePath.byId(ninja.getRandom().nextInt(6)), 2, false);
                    level.addFreshEntity(ninja);
                }
                yield ninja;
            }
        };
    }

    static void strong(SparringNinja ninja, double health) {
        AttributeInstance most = ninja.getAttribute(Attributes.MAX_HEALTH);
        if (most != null) {
            most.setBaseValue(health);
            ninja.setHealth(ninja.getMaxHealth());
        }
        for (TrainingSystem.Stat stat : new TrainingSystem.Stat[] {TrainingSystem.Stat.DURABILITY, TrainingSystem.Stat.RESERVES}) {
            ninja.setStat(stat, Math.max(ninja.stat(stat), 120));
        }
    }
}
