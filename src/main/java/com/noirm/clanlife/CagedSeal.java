package com.noirm.clanlife;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.dojutsu.Sharingan;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Heart;
import com.noirm.jutsu.ModeSystem;
import com.noirm.living.Lineage;
import com.noirm.network.CombatClientPackets;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The caged bird: the mark the Hyūga main house puts on the foreheads of the branch (docs/WAVE_BOTH_EYES.md "Hyūga life").
 * Whoever has the sign can close it, from as far as they can see the other: the knees give way and nothing is left but pain.
 * It never kills here, and the eyes behind it are worth nothing to a thief: they close for good when their owner dies.
 * A branch-born player carries it from the start; it comes off once, at the end of the branch teacher's story ({@link CagedBird}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class CagedSeal {
    /** What happens to the mark: it closes on its bearer, it is put there, it comes off for good. */
    public enum Kind { CLOSES, GIVEN, BURNS }

    /** From this many ticks on it is a scene for the one it happens to; below, it is only pain in the middle of a fight. */
    public static final int SCENE = 100;
    static final int CLOSES_FOR = 112, GIVEN_FOR = 190, BURNS_FOR = 150, IN_A_FIGHT = 46;
    /** Health a full closing costs (never the last heart), the share of the chakra that goes, and the weakness after it. */
    public static final float HURTS = 6f, DRAINS = 0.5f;
    static final int WEAK = 600;
    /** How far away the sign still reaches, and ticks before the same hand can make it again in a fight. */
    public static final double REACH = 24;
    public static final int AGAIN = 400;
    private static final int[] PULSES = {50, 65, 79};
    private static final ResourceLocation HAND = Noirm.id("caged_bird_hand");
    private static final String SEALED = "NoirmSealed", FREED = "SealFree";

    private static final class Pain {
        int ticks, until;
        float each;
        Vec3 where;
        /** Whoever stands over them, and where: they stay there until it's done. */
        SparringNinja by;
        Vec3 stands;
    }

    private static final Map<LivingEntity, Pain> PAINS = BodyMaps.weak();
    private static final Map<LivingEntity, Long> LAST = BodyMaps.weak();

    private CagedSeal() {}

    // ================================================================ who carries it

    public static boolean hyuga(LivingEntity one) {
        return one instanceof SparringNinja n ? ClanGrounds.HYUGA.equals(n.clanId()) : one instanceof ServerPlayer p && Lineage.clans(p).contains(ClanGrounds.HYUGA);
    }

    private static String house(Player player) {
        return ShinobiCapability.get(player).map(d -> d.identity().house()).orElse("");
    }

    /** Does {@code one} carry the mark? Players of the branch until they are freed; most of the clan's ninjas. */
    public static boolean sealed(LivingEntity one) {
        if (one instanceof ServerPlayer player) {
            return hyuga(player) && house(player).equals("branch") && !ClanDeeds.has(player, FREED);
        }
        if (!(one instanceof SparringNinja n) || !ClanGrounds.HYUGA.equals(n.clanId())) {
            return false;
        }
        ClanPeople.Part part = ClanPeople.partOf(n);
        if (part != null) {
            return part == ClanPeople.Part.BRANCH && n.getPersistentData().getBoolean(SEALED);
        }
        if (!n.getPersistentData().contains(SEALED)) { // two in three are of the branch, unless the mark is no longer given where they live
            ClanGrounds.Grounds g = n.level() instanceof ServerLevel level ? ClanGrounds.of(level).nearest(ClanGrounds.HYUGA, n.blockPosition(), 200) : null;
            n.getPersistentData().putBoolean(SEALED, !(g != null && g.has(CagedBird.OPENED)) && Math.floorMod(n.getUUID().hashCode(), 3) != 0);
        }
        return n.getPersistentData().getBoolean(SEALED);
    }

    /** Is {@code one} of the main house? Only they are shown the sign. */
    public static boolean mainHouse(LivingEntity one) {
        if (one instanceof ServerPlayer player) {
            return hyuga(player) && house(player).equals("main");
        }
        ClanPeople.Part part = ClanPeople.partOf(one);
        return part == ClanPeople.Part.HEAD_HYUGA || part == ClanPeople.Part.HEIR;
    }

    /** Was {@code player} freed of it? */
    public static boolean freed(Player player) {
        return ClanDeeds.has(player, FREED);
    }

    // ================================================================ closing it

    /**
     * {@code by} closes the mark on {@code victim}: a whole scene when nobody is fighting ({@code scene}), or a moment of
     * nothing but pain in a fight. {@code by} may be null: it was done from afar. {@code words} are said in the scene.
     */
    public static boolean close(LivingEntity by, LivingEntity victim, boolean scene, float strength, Component... words) {
        if (!sealed(victim) || !victim.isAlive() || PAINS.containsKey(victim)) {
            return false;
        }
        int ticks = scene && victim instanceof ServerPlayer ? CLOSES_FOR : IN_A_FIGHT + (scene ? 40 : 0);
        ServerLevel level = (ServerLevel) victim.level();
        if (scene && by instanceof SparringNinja n) {
            before(n, victim);
        }
        if (by != null) {
            by.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, victim.getEyePosition());
            if (by instanceof SparringNinja n) {
                n.playCombatAnimation(HAND, Math.min(100, ticks));
            } else {
                NoirmNetwork.sendToTrackingAndSelf(by, new CombatClientPackets.PlayAnimation(by.getId(), HAND, Math.min(100, ticks)));
            }
        }
        hold(victim, ticks, HURTS * strength);
        if (scene && by instanceof SparringNinja n) {
            PAINS.get(victim).by = n;
            PAINS.get(victim).stands = n.position();
        }
        NoirmNetwork.sendToTrackingAndSelf(victim, new ClanPackets.Seal(victim.getId(), by == null || !scene ? -1 : by.getId(), Kind.CLOSES, ticks, List.of(words)));
        if (ticks < SCENE || !(victim instanceof ServerPlayer)) {
            level.playSound(null, victim.getX(), victim.getY(), victim.getZ(), NoirmSounds.SEAL_CLOSES.get(), SoundSource.PLAYERS, 0.8f, 1.1f);
        }
        if (victim instanceof ServerPlayer player) {
            ClanDeeds.add(player, "Punished", 1);
            Heart.hate(player, 5f, "caged");
            ShinobiCapability.get(player).ifPresent(d -> {
                d.setChakra(d.getChakra() * (1 - DRAINS * strength));
                shutEyes(player, d);
            });
        }
        return true;
    }

    /** Puts {@code n} right in front of {@code victim}, looking at them, where there's room. */
    private static void before(SparringNinja n, LivingEntity victim) {
        Vec3 way = n.position().subtract(victim.position()).multiply(1, 0, 1);
        way = way.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, victim.getYRot()) : way.normalize();
        for (int i = 0; i < 8; i++) {
            Vec3 at = victim.position().add(way.yRot(i * Mth.PI / 4).scale(1.15));
            if (n.level().noCollision(n, n.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(at))
                    && !n.level().getBlockState(BlockPos.containing(at).below()).isAir()) {
                n.getNavigation().stop();
                n.stopFighting();
                n.setPos(at);
                break;
            }
        }
    }

    private static void shutEyes(ServerPlayer player, ShinobiData data) {
        if (data.eyes().isActive()) {
            Sharingan.setActive(player, data, false);
        }
        ModeSystem.end(player);
    }

    private static void hold(LivingEntity victim, int ticks, float hurts) {
        Pain pain = new Pain();
        pain.until = ticks;
        pain.each = hurts / PULSES.length;
        pain.where = victim.position();
        PAINS.put(victim, pain);
        CombatSystem.stun(victim, ticks);
        CombatSystem.setGuard(victim, false);
        victim.stopRiding();
        victim.setDeltaMovement(Vec3.ZERO);
    }

    /** Is {@code one} on its knees under the mark right now? */
    public static boolean inPain(LivingEntity one) {
        return !PAINS.isEmpty() && PAINS.containsKey(one);
    }

    @SubscribeEvent
    public static void cagedTick(LivingEvent.LivingTickEvent event) {
        LivingEntity one = event.getEntity();
        if (PAINS.isEmpty() || one.level().isClientSide()) {
            return;
        }
        Pain pain = PAINS.get(one);
        if (pain == null) {
            return;
        }
        pain.ticks++;
        one.setDeltaMovement(0, Math.min(0, one.getDeltaMovement().y), 0);
        if (pain.by != null && pain.by.isAlive() && pain.by.getTarget() == null) {
            pain.by.getNavigation().stop();
            pain.by.setPos(pain.stands.x, pain.by.getY(), pain.stands.z);
            pain.by.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, one.position().add(0, 1.1, 0));
            pain.by.setYBodyRot(pain.by.getYRot());
        }
        for (int p : PULSES) {
            if (pain.each > 0 && pain.ticks == (pain.until < SCENE ? Math.max(1, p - 48) : p)) {
                float left = Math.max(2f, one.getHealth() - pain.each * (one instanceof ServerPlayer ? 1f : one.getMaxHealth() / 40f + 0.5f));
                if (left < one.getHealth()) {
                    one.setHealth(left);
                    one.level().broadcastEntityEvent(one, (byte) 2);
                }
            }
        }
        if (pain.ticks >= pain.until) {
            PAINS.remove(one);
            if (pain.each > 0) {
                one.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, WEAK, 0, false, true));
                one.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 0, false, false));
            }
        }
    }

    /** Whoever carries the mark and raises a hand against the main house finds out what it is for. */
    @SubscribeEvent
    public static void againstTheHouse(net.minecraftforge.event.entity.living.LivingHurtEvent event) {
        if (!(event.getEntity() instanceof SparringNinja n) || !(event.getSource().getEntity() instanceof LivingEntity by) || by == n || Spar.sparring(n) || !mainHouse(n) || !sealed(by)) {
            return;
        }
        long now = n.level().getGameTime();
        ClanGrounds.Grounds g = n.level() instanceof ServerLevel level ? ClanPeople.groundsOf(level, n) : null;
        SparringNinja hand = ClanPeople.partOf(n) == ClanPeople.Part.HEAD_HYUGA || g == null ? n : ClanPeople.body(g, ClanPeople.Part.HEAD_HYUGA);
        if (hand != null && ClanPeople.partOf(hand) == ClanPeople.Part.HEAD_HYUGA && hand.distanceTo(by) < REACH && !hand.isYielded() && LAST.getOrDefault(hand, Long.MIN_VALUE / 2) + AGAIN / 2 < now) {
            LAST.put(hand, now);
            close(hand, by, false, 0.6f);
        }
    }

    /** The first time a branch-born player stands before the inner gate again, they remember. */
    static void remembers(ServerPlayer player) {
        if (ClanDeeds.has(player, "Remembered") || !sealed(player) || !HouseOrders.calm(player)) {
            return;
        }
        ClanGrounds.Grounds g = ClanGrounds.of(player.serverLevel()).nearest(ClanGrounds.HYUGA, player.blockPosition(), 90);
        BlockPos gate = g == null ? null : g.spot("inner_gate");
        if (gate != null && gate.closerThan(player.blockPosition(), 9)) {
            ClanDeeds.set(player, "Remembered", true);
            give(player, true);
        }
    }

    // ================================================================ the sign, made by a player of the main house

    /** {@code by} makes the sign at whoever they look at. Returns whether a mark closed. */
    public static boolean sign(ServerPlayer by) {
        long now = by.level().getGameTime();
        if (!mainHouse(by)) {
            by.displayClientMessage(Component.translatable("clan.noirm.seal.not_yours"), true);
            return false;
        }
        if (LAST.getOrDefault(by, Long.MIN_VALUE / 2) + AGAIN > now) {
            by.displayClientMessage(Component.translatable("clan.noirm.seal.again"), true);
            return false;
        }
        LivingEntity target = null;
        double best = 0.93;
        for (LivingEntity one : by.level().getEntitiesOfClass(LivingEntity.class, by.getBoundingBox().inflate(REACH), o -> o != by && o.isAlive() && by.hasLineOfSight(o))) {
            double at = one.getEyePosition().subtract(by.getEyePosition()).normalize().dot(by.getLookAngle());
            if (at > best && (hyuga(one) || target == null)) {
                target = one;
                best = hyuga(one) ? at : 0.93;
            }
        }
        if (target == null || !sealed(target)) {
            by.displayClientMessage(Component.translatable(target == null ? "clan.noirm.seal.nobody" : hyuga(target) ? "clan.noirm.seal.main" : "clan.noirm.seal.no_mark"), true);
            return false;
        }
        boolean fighting = target instanceof SparringNinja n && n.getTarget() == by || target instanceof Player && target.getLastHurtMob() == by;
        close(by, target, !fighting, 1f);
        LAST.put(by, now);
        HouseRespect.signUsed(by, target, fighting);
        return true;
    }

    // ================================================================ given, and taken away

    /** A scene of nothing but the mark and {@code words}, for {@code player} only. */
    static void scene(ServerPlayer player, Kind kind, int ticks, List<Component> words) {
        hold(player, ticks, 0);
        NoirmNetwork.sendToTrackingAndSelf(player, new ClanPackets.Seal(player.getId(), -1, kind, ticks, words));
    }

    /** The technique ({@code byakugan/caged_bird}). */
    public static void cast(com.noirm.jutsu.JutsuContext ctx) {
        if (ctx.caster() instanceof ServerPlayer player) {
            sign(player);
        }
    }

    /** The scene of the day it was put there: a memory ({@code memory}) for the branch-born, or a sentence. */
    public static void give(ServerPlayer player, boolean memory) {
        if (!memory) {
            ShinobiCapability.get(player).ifPresent(d -> {
                Lineage.clan(player.server, ClanGrounds.HYUGA).ifPresent(clan -> {
                    var house = clan.info().houses().get("branch");
                    if (house != null) {
                        d.identity().setHouse("branch", house.perks());
                    }
                });
                d.markPowersDirty();
                shutEyes(player, d);
            });
            ClanDeeds.set(player, FREED, false);
        }
        String key = memory ? "clan.noirm.seal.memory." : "clan.noirm.seal.sentence.";
        hold(player, GIVEN_FOR, 0);
        NoirmNetwork.sendToTrackingAndSelf(player, new ClanPackets.Seal(player.getId(), -1, Kind.GIVEN, GIVEN_FOR,
                List.of(Component.translatable(key + 1), Component.translatable(key + 2), Component.translatable(key + 3), Component.translatable(key + 4))));
    }

    /** It comes off {@code one}, for good. */
    public static void free(LivingEntity one) {
        if (one instanceof ServerPlayer player) {
            if (freed(player)) {
                return;
            }
            ClanDeeds.set(player, FREED, true);
            Heart.love(player, 12f, "freed");
            hold(player, BURNS_FOR, 0);
            NoirmNetwork.sendToTrackingAndSelf(player, new ClanPackets.Seal(player.getId(), -1, Kind.BURNS, BURNS_FOR,
                    List.of(Component.translatable("clan.noirm.seal.off.1"), Component.translatable("clan.noirm.seal.off.2"))));
        } else {
            one.getPersistentData().putBoolean(SEALED, false);
            NoirmNetwork.sendToTrackingAndSelf(one, new ClanPackets.Seal(one.getId(), -1, Kind.BURNS, 90, List.of()));
            one.level().playSound(null, one.blockPosition(), NoirmSounds.SEAL_OPENS.get(), SoundSource.PLAYERS, 1f, 1f);
        }
    }

    /** For the command and the tests: {@code player} is of {@code house} now, with the mark that goes with it. */
    public static void setHouse(ServerPlayer player, String house) {
        ShinobiCapability.get(player).ifPresent(d -> Lineage.clan(player.server, ClanGrounds.HYUGA).ifPresent(clan -> {
            var h = clan.info().houses().get(house);
            if (h != null) {
                d.identity().setHouse(house, h.perks());
                d.markPowersDirty();
            }
        }));
        ClanDeeds.set(player, FREED, false);
        player.displayClientMessage(Component.translatable("clan.noirm.house." + house).withStyle(ChatFormatting.AQUA), false);
    }
}
