package com.noirm.workout;

import com.noirm.economy.Ryo;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.VillageMerchant;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.network.NoirmNetwork;
import com.noirm.registry.NoirmEntities;
import com.noirm.training.Skills;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;

/**
 * Arm wrestling over a barrel, with a bet: push on the beat, and when they bare their teeth the beat goes twice as fast and you have to hold. Strength decides how much a push
 * is worth, rhythm and nerve the rest. Now and then somebody famous sits there: beating them makes the news.
 */
public final class ArmWrestle {
    public static final int BEAT = 18, SURGE_BEAT = 9;
    public static final int[] BETS = {0, 50, 250, 1000};
    /** How much of the way a perfect push goes between equals. */
    public static final float PUSH = 0.125f;
    /** One question in this many is answered by somebody famous. */
    public static final int FAMOUS = 9;
    static final double AWAY = 0.86;

    /** One match. */
    static final class Match {
        LivingEntity foe;
        BlockPos table;
        Component name;
        float mine, theirs, skill, tilt;
        int bet;
        boolean famous, on, called;
        long beatAt, lastPush, surgeUntil, nextSurge, began;

        boolean surge(long now) {
            return now < surgeUntil;
        }
    }

    private static final Map<UUID, Match> MATCHES = new ConcurrentHashMap<>();

    private ArmWrestle() {}

    static Match of(ServerPlayer player) {
        return MATCHES.get(player.getUUID());
    }

    /** Strength on the same scale for everybody. */
    public static float strength(LivingEntity who) {
        if (who instanceof ServerPlayer player) {
            Body body = Body.of(player);
            float s = Skills.of(player, Skills.Skill.STRENGTH);
            return body == null ? s : (s * 0.6f + body.level(Exercise.Part.ARMS) * 0.4f) * Body.arms(player);
        }
        if (who instanceof SparringNinja ninja) {
            return 14f + (ninja.combatTaijutsu() + ninja.combatSpeed()) * 0.45f;
        }
        return 9f + Math.floorMod(who.getUUID().hashCode(), 14); // the smith's boy, the innkeeper...
    }

    /** They sit down at the barrel: who takes them on? */
    public static void ask(ServerPlayer player, BlockPos table) {
        if (of(player) != null || Workouts.of(player) != null) {
            return;
        }
        ServerLevel level = player.serverLevel();
        RandomSource random = level.getRandom();
        LivingEntity foe = level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(table).inflate(10, 3, 10), e -> willing(player, e)).stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(Vec3.atCenterOf(table)))).orElse(null);
        boolean famous = false;
        long day = level.getDayTime() / Body.DAY;
        if (Math.floorMod(Long.hashCode(table.asLong() * 31 + day * 7919L) * 0x9E3779B9 >>> 5, FAMOUS) == 0 && Body.of(player).count("famous_" + day) == 0) {
            LivingEntity star = famous(level, player, table);
            if (star != null) {
                foe = star;
                famous = true;
                Body.of(player).add("famous_" + day, 1);
            }
        }
        if (foe == null) {
            player.displayClientMessage(Component.translatable("message.noirm.arm.nobody"), true);
            return;
        }
        Match m = new Match();
        m.foe = foe;
        m.table = table;
        m.famous = famous;
        m.name = foe.getDisplayName();
        m.mine = Math.max(1f, strength(player));
        m.theirs = famous ? Math.max(strength(foe), m.mine * (1.05f + 0.35f * random.nextFloat())) : strength(foe);
        m.skill = famous ? 0.86f : 0.5f + 0.35f * random.nextFloat();
        MATCHES.put(player.getUUID(), m);
        float ratio = m.theirs / m.mine;
        String looks = famous ? "famous" : ratio > 1.6f ? "monster" : ratio > 1.15f ? "stronger" : ratio > 0.85f ? "equal" : "weaker";
        NoirmNetwork.sendToPlayer(player, new GymPackets.Arm(foe.getId(), 0f, 0, false, -1, looks));
    }

    private static boolean willing(ServerPlayer player, LivingEntity e) {
        return e != player && e.isAlive() && !e.isBaby() && (e instanceof SparringNinja n && n.getTarget() == null && !(n instanceof com.noirm.entity.ShadowClone)
                || e instanceof VillageMerchant v && v.role() != VillageMerchant.Role.CHILD);
    }

    /** Whoever holds one of the land's records, for an evening. */
    private static LivingEntity famous(ServerLevel level, ServerPlayer player, BlockPos table) {
        List<Records.Held> held = Records.of(level).held().values().stream().filter(h -> !h.player()).toList();
        SparringNinja n = held.isEmpty() ? null : NoirmEntities.SPARRING_NINJA.get().create(level);
        if (n == null) {
            return null;
        }
        Vec3 at = Vec3.atBottomCenterOf(table).add(player.position().subtract(Vec3.atBottomCenterOf(table)).multiply(-1, 0, -1).normalize().scale(1.6));
        n.moveTo(at.x, table.getY(), at.z, player.getYRot() + 180, 0);
        float s = Mth.clamp(strength(player) * 1.3f + 10f, 40f, 400f);
        n.setCombatStats(s, s);
        n.finalizeSpawn(level, level.getCurrentDifficultyAt(table), MobSpawnType.EVENT, null, null);
        n.setCustomName(Component.literal(held.get(level.getRandom().nextInt(held.size())).who()).withStyle(ChatFormatting.GOLD));
        n.setCustomNameVisible(true);
        n.getPersistentData().putBoolean("NoirmFamous", true);
        n.setTarget(null);
        if (!level.noCollision(n) || !level.addFreshEntity(n)) {
            return null;
        }
        return n;
    }

    /** The bet is on the barrel. */
    static void begin(ServerPlayer player, int bet) {
        Match m = of(player);
        if (m == null || m.on || java.util.Arrays.stream(BETS).noneMatch(b -> b == bet) || !m.foe.isAlive()) {
            return;
        }
        if (Ryo.balance(player) < bet) {
            player.displayClientMessage(Component.translatable("message.noirm.arm.poor"), true);
            return;
        }
        m.bet = bet;
        m.on = true;
        ServerLevel level = player.serverLevel();
        Vec3 middle = Vec3.atBottomCenterOf(m.table), way = player.position().subtract(middle).multiply(1, 0, 1);
        way = way.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : Math.abs(way.x) > Math.abs(way.z) ? new Vec3(Math.signum(way.x), 0, 0) : new Vec3(0, 0, Math.signum(way.z));
        Vec3 me = middle.add(way.scale(AWAY + 0.02)), you = middle.add(way.scale(-AWAY - 0.02));
        float yaw = (float) Math.toDegrees(Mth.atan2(way.x, -way.z));
        player.connection.teleport(me.x, m.table.getY(), me.z, yaw, 12f);
        if (m.foe instanceof Mob mob) {
            mob.getNavigation().stop();
        }
        m.foe.moveTo(you.x, m.table.getY(), you.z, yaw + 180, 0);
        m.beatAt = m.lastPush = m.began = level.getGameTime();
        m.nextSurge = m.beatAt + 120 + level.getRandom().nextInt(80);
        show(player, m, yaw);
        GymPackets.showNear(player, new GymPackets.Arm(m.foe.getId(), 0f, BEAT, false, player.getId(), "on"));
        level.playSound(null, m.table, SoundEvents.WOOD_PLACE, SoundSource.PLAYERS, 1f, 0.6f);
    }

    private static void show(ServerPlayer player, Match m, float yaw) {
        GymPackets.showNear(player, new GymPackets.Show(player.getId(), "arm_wrestle", "", 0f, yaw));
        GymPackets.showNear(m.foe, new GymPackets.Show(m.foe.getId(), "arm_wrestle", "", 0f, yaw + 180));
    }

    /** A push of theirs, {@code how} well timed (0 to 1000); -1: they give up. */
    static void push(ServerPlayer player, int how) {
        Match m = of(player);
        if (m == null) {
            return;
        }
        if (how <= -10) { // a bet: -10 the first one
            begin(player, BETS[Mth.clamp(-10 - how, 0, BETS.length - 1)]);
            return;
        }
        if (how < 0 || !m.on) {
            over(player, m, m.on ? -1 : 0);
            return;
        }
        long now = player.level().getGameTime();
        int beat = m.surge(now) ? SURGE_BEAT : BEAT;
        if (now - m.lastPush < beat * 0.55f) {
            return;
        }
        m.lastPush = now;
        moves(player, m, worth(Mth.clamp(how, 0, 1000) / 1000f, m.mine, m.theirs) * (m.surge(now) ? 0.62f : 1f) * (1f + (now - m.began) / 1200f));
    }

    /** How far a push goes: timing, and the strength of the two. Public for tests. */
    public static float worth(float quality, float mine, float theirs) {
        float ratio = Mth.clamp((float) Math.pow(mine / Math.max(1f, theirs), 0.8), 0.15f, 4f);
        return PUSH * (quality < 0.35f ? -0.25f : 0.25f + 0.75f * quality) * ratio;
    }

    private static void moves(ServerPlayer player, Match m, float by) {
        m.tilt = Mth.clamp(m.tilt + by, -1f, 1f);
        tell(player, m);
        if (Math.abs(m.tilt) >= 1f) {
            over(player, m, m.tilt > 0 ? 1 : -1);
        }
    }

    private static void tell(ServerPlayer player, Match m) {
        boolean surge = m.surge(player.level().getGameTime());
        GymPackets.showNear(player, new GymPackets.Arm(m.foe.getId(), m.tilt, surge ? SURGE_BEAT : BEAT, surge, player.getId(), "on"));
    }

    static void tick(ServerPlayer player) {
        Match m = MATCHES.isEmpty() ? null : of(player);
        if (m == null) {
            return;
        }
        long now = player.level().getGameTime();
        if (!m.foe.isAlive() || !player.isAlive() || player.position().distanceToSqr(Vec3.atBottomCenterOf(m.table)) > (m.on ? 9 : 64)) {
            over(player, m, m.on ? -1 : 0);
            return;
        }
        if (m.foe instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.setTarget(null);
            if (!m.on) {
                mob.getLookControl().setLookAt(player);
            }
        }
        if (!m.on) {
            return;
        }
        RandomSource random = player.getRandom();
        if (now >= m.nextSurge) { // they bare their teeth
            m.surgeUntil = now + 45 + random.nextInt(25);
            m.nextSurge = m.surgeUntil + 90 + random.nextInt(110);
            player.serverLevel().playSound(null, m.table, SoundEvents.RAVAGER_ATTACK, SoundSource.PLAYERS, 0.35f, 1.5f);
            tell(player, m);
        }
        if (now - m.beatAt >= (m.surge(now) ? SURGE_BEAT : BEAT)) {
            m.beatAt = now;
            float quality = Mth.clamp(m.skill + 0.3f * (random.nextFloat() - 0.5f), 0f, 1f);
            // both get tired: every push goes a little further than the one before
            float late = 1f + (now - m.began) / 1200f;
            float back = worth(quality, m.theirs, m.mine) * (m.surge(now) ? 0.62f : 0.9f) * late;
            if (random.nextInt(3) == 0) {
                player.serverLevel().sendParticles(ParticleTypes.FALLING_WATER, m.table.getX() + 0.5, m.table.getY() + 1.7, m.table.getZ() + 0.5, 1, 0.3, 0.1, 0.3, 0);
            }
            moves(player, m, -back);
        }
    }

    /** {@code how}: 1 won, -1 lost, 0 it never began. */
    private static void over(ServerPlayer player, Match m, int how) {
        MATCHES.remove(player.getUUID());
        GymPackets.showNear(player, new GymPackets.Arm(m.foe.getId(), how, 0, false, player.getId(), how > 0 ? "won" : how < 0 ? "lost" : "off"));
        if (m.on) {
            GymPackets.showNear(player, new GymPackets.Show(player.getId(), "", "", 0f));
            GymPackets.showNear(m.foe, new GymPackets.Show(m.foe.getId(), "", "", 0f));
        }
        if (how == 0) {
            leaves(m);
            return;
        }
        ServerLevel level = player.serverLevel();
        level.playSound(null, m.table, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.PLAYERS, 0.8f, 0.8f);
        level.sendParticles(ParticleTypes.POOF, m.table.getX() + 0.5, m.table.getY() + 1.05, m.table.getZ() + 0.5, 8, 0.3, 0.05, 0.3, 0.02);
        Body body = Body.of(player);
        float hard = Mth.clamp(m.theirs / m.mine, 0.4f, 2.5f);
        Gains.work(player, "arms", 14f * hard);
        Gains.work(player, "strength", 10f * hard);
        Gains.work(player, "willpower", (how > 0 ? 8f : 5f) * hard);
        if (how > 0) {
            body.add("arm_won", 1);
            if (m.bet > 0) {
                Ryo.give(player, m.bet);
            }
            player.sendSystemMessage(Component.translatable("message.noirm.arm.won", m.name, Ryo.text(m.bet)).withStyle(ChatFormatting.GOLD));
            Workouts.golden(level, player, 24);
            if (hard >= 1.15f) {
                Walls.feat(player, Walls.Of.STRENGTH);
            }
            if (m.famous) {
                Ryo.give(player, 1500);
                WorldNews.post(player.server, NewsTier.REGIONAL, "living.news.arm_famous", player.getDisplayName(), m.name);
            }
        } else {
            body.add("arm_lost", 1);
            if (m.bet > 0) {
                Ryo.take(player, m.bet);
            }
            player.sendSystemMessage(Component.translatable("message.noirm.arm.lost", m.name, Ryo.text(m.bet)).withStyle(ChatFormatting.GRAY));
        }
        Journal.came(player, body);
        leaves(m);
    }

    /** The famous one goes on their way. */
    private static void leaves(Match m) {
        if (m.famous && m.foe.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.POOF, m.foe.getX(), m.foe.getY() + 1, m.foe.getZ(), 20, 0.4, 0.7, 0.4, 0.03);
            m.foe.discard();
        }
    }

    static void gone(ServerPlayer player) {
        Match m = of(player);
        if (m != null) {
            over(player, m, m.on ? -1 : 0);
        }
    }
}
