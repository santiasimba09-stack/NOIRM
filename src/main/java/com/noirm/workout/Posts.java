package com.noirm.workout;

import com.noirm.entity.TrainingDummy;
import com.noirm.entity.TrainingDummy.Stuff;
import com.noirm.wear.WearSlot;
import com.noirm.wear.Wearables;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Posts of straw, wood, stone and iron, the wooden man, the swinging log and the target: hands grow hard on them (bare fists hit harder for good), knuckles bleed when
 * the post is harder than the hands, and wraps help.
 */
public final class Posts {
    /** How far from a post's middle they stand, so that the fists land on it. */
    public static final double REACH = 0.98, UNDER_THE_LOG = 0.1;
    /** So many good dodges until five logs swing at once, and until somebody may try it blindfolded. */
    public static final int FIVE_LOGS = 40, BLIND_LOGS = 150;
    /** What a bare fist does of a katana's cut: soft hands, and hands as hard as {@link #HARD}. */
    public static final float SOFT_FIST = 0.28f, HARD_FIST = 0.8f, HARD = 120f;
    private static final Map<Stuff, Block> DUST = new EnumMap<>(Map.of(Stuff.STRAW, Blocks.HAY_BLOCK, Stuff.WOOD, Blocks.SPRUCE_LOG, Stuff.STONE, Blocks.STONE, Stuff.IRON, Blocks.IRON_BLOCK,
            Stuff.MAN, Blocks.OAK_PLANKS, Stuff.PUPPET, Blocks.OAK_PLANKS, Stuff.LOG, Blocks.SPRUCE_LOG, Stuff.TARGET, Blocks.HAY_BLOCK));

    private Posts() {}

    /** The least a clean bare-handed blow does, as a share of a katana's; 0 with something in the hand. Ninjas have the hands their taijutsu gave them. */
    public static float fist(net.minecraft.world.entity.LivingEntity who) {
        if (!who.getMainHandItem().isEmpty()) {
            return 0f;
        }
        float hands = 0f, sore = 0f;
        if (who instanceof net.minecraft.world.entity.player.Player player) {
            Body b = Body.of(player);
            hands = b == null ? 0f : b.hands;
            sore = b == null ? 0f : b.knuckles;
        } else if (who instanceof com.noirm.combat.CombatStats) {
            hands = (com.noirm.training.Skills.taijutsu(who) - 10f) * 0.8f;
        }
        return (SOFT_FIST + (HARD_FIST - SOFT_FIST) * Mth.clamp(hands / HARD, 0f, 1f) + Mth.clamp((hands - HARD) / 80f, 0f, 1f) * 0.12f) * (sore > 0.7f ? 0.75f : 1f);
    }

    /** They stand before it and begin. */
    public static boolean begin(ServerPlayer player, TrainingDummy post) {
        Exercise e = Exercise.get(post.stuff().exercise);
        Component no = e == null ? null : Workouts.refuses(player, e);
        if (e == null || no != null) {
            if (no != null) {
                say(player, no);
            }
            return false;
        }
        double off = post.stuff() == Stuff.LOG ? UNDER_THE_LOG : REACH;
        Vec3 way;
        if (post.stuff() == Stuff.MAN || post.stuff() == Stuff.LOG || post.stuff() == Stuff.STONE) { // these have a front
            way = Vec3.directionFromRotation(0, post.getYRot());
        } else {
            way = player.position().subtract(post.position()).multiply(1, 0, 1);
            way = way.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, post.getYRot()) : way.normalize();
        }
        Vec3 to = post.position().add(way.scale(off));
        if (!player.level().noCollision(player, player.getBoundingBox().move(to.subtract(player.position())).deflate(0.05, 0, 0.05).move(0, 0.1, 0))) {
            say(player, Component.translatable("message.noirm.gym.not_now"));
            return false;
        }
        float yaw = (float) (Mth.atan2(-way.z, -way.x) * Mth.RAD_TO_DEG) - 90f;
        player.connection.teleport(to.x, player.getY(), to.z, yaw, 8f);
        return Workouts.begin(player, e, null, post);
    }

    private static void say(ServerPlayer player, Component what) {
        player.displayClientMessage(what, true);
    }

    /** A blow of bare hands landed on it, worth so much of a good one. */
    public static void struck(ServerPlayer player, Stuff stuff, float worth) {
        Body body = Body.of(player);
        if (body == null || stuff.hardens == 0) {
            return;
        }
        boolean wraps = !Wearables.worn(player, WearSlot.HANDS).isEmpty();
        float room = Mth.clamp((stuff.hardens - body.hands) / 40f, 0f, 1f);
        body.hands = Math.min(200f, body.hands + 0.045f * worth * (0.4f + stuff.bites / 80f) * room * (Books.read(body, "hands") ? 1.2f : 1f));
        float bite = Mth.clamp((stuff.bites - body.hands) / 90f, 0f, 1f) * (wraps ? 0.35f : 1f);
        if (bite > 0f) {
            body.knuckles = Math.min(1f, body.knuckles + 0.02f * bite * worth);
            if (body.knuckles > 0.6f && player.getRandom().nextFloat() < bite * 0.4f) { // they bleed
                Vec3 at = player.position().add(player.getLookAngle().multiply(0.7, 0, 0.7)).add(0, 1.25, 0);
                player.serverLevel().sendParticles(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.55f, 0.04f, 0.04f), 0.7f), at.x, at.y, at.z, 3, 0.08, 0.06, 0.08, 0);
                if (player.getHealth() > 6f) {
                    player.hurt(player.damageSources().generic(), 1f);
                }
            }
        }
        body.touch();
    }

    /** One beat of training on it: seen and heard. */
    static void beat(ServerPlayer player, TrainingDummy post, float quality) {
        ServerLevel level = player.serverLevel();
        Stuff stuff = post.stuff();
        if (stuff == Stuff.LOG) {
            level.playSound(null, post.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.5f, 0.55f);
            return;
        }
        Vec3 at = post.position().add(player.position().subtract(post.position()).normalize().scale(0.3)).add(0, 1.2, 0);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, DUST.get(stuff).defaultBlockState()), at.x, at.y, at.z, quality > 0.9f ? 6 : 2, 0.08, 0.08, 0.08, 0.05);
        level.playSound(null, post.blockPosition(), switch (stuff) {
            case STONE -> SoundEvents.STONE_HIT;
            case IRON -> SoundEvents.ANVIL_PLACE;
            case STRAW -> SoundEvents.ARMOR_STAND_HIT;
            default -> SoundEvents.WOOD_HIT;
        }, SoundSource.PLAYERS, stuff == Stuff.IRON ? 0.18f : 0.8f, (stuff == Stuff.IRON ? 1.5f : 0.75f) + 0.15f * quality);
        struck(player, stuff, 0.5f + quality);
        post.answers();
        post.hurtTime = post.hurtDuration = 6;
        level.broadcastEntityEvent(post, (byte) 2);
    }

    /** A ninja's blow on a post: the sound, the dust, the wobble. */
    public static void struckBy(TrainingDummy post, net.minecraft.world.entity.LivingEntity who) {
        if (!(post.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 at = post.position().add(who.position().subtract(post.position()).normalize().scale(0.3)).add(0, 1.2, 0);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, DUST.get(post.stuff()).defaultBlockState()), at.x, at.y, at.z, 2, 0.08, 0.08, 0.08, 0.05);
        level.playSound(null, post.blockPosition(), post.stuff() == Stuff.STONE ? SoundEvents.STONE_HIT : post.stuff() == Stuff.STRAW ? SoundEvents.ARMOR_STAND_HIT : SoundEvents.WOOD_HIT,
                SoundSource.NEUTRAL, 0.5f, 0.8f);
        post.hurtTime = post.hurtDuration = 6;
        level.broadcastEntityEvent(post, (byte) 2);
    }

    /** One log, then five, then five with the eyes bound (a blindfold on): what somebody's dodges so far allow. */
    public static int logs(ServerPlayer player) {
        Body body = Body.of(player);
        int done = body == null ? 0 : body.count("dodged");
        return done < FIVE_LOGS ? 1 : done < BLIND_LOGS || !com.noirm.science.TrainingGear.blindfolded(player) ? 2 : 3;
    }

    /** They got out of its way. */
    static void dodged(ServerPlayer player, Workouts.Session s, Body body, float quality) {
        if (quality < 0.7f) {
            return;
        }
        int done = body.add("dodged", 1);
        if (done == FIVE_LOGS || done == BLIND_LOGS) {
            say(player, Component.translatable(done == FIVE_LOGS ? "message.noirm.dodge.five" : "message.noirm.dodge.blind"));
            player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 0.8f);
        }
        if (s.logs == 3) {
            Gains.work(player, "perception", 1.2f * quality);
            if (s.set >= 10 && s.set % 5 == 0 && body.best("logs_blind", s.set)) {
                Journal.record(player, "logs_blind", s.set);
            }
        }
    }

    /** Off the beat: the log takes them along, the wooden man's arm finds their ribs. */
    static void missed(ServerPlayer player, Workouts.Session s) {
        TrainingDummy post = s.post;
        if (post != null && (post.stuff() == Stuff.LOG || post.stuff() == Stuff.MAN) && player.level().getGameTime() - s.hurtAt > 15) {
            s.hurtAt = player.level().getGameTime();
            player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.7f, 0.7f);
            if (post.stuff() == Stuff.LOG && player.getHealth() > 4f) {
                player.hurt(player.damageSources().generic(), s.logs);
            }
            Gains.work(player, "durability", 0.6f);
        }
    }

    /** Something thrown at a target: the nearer the middle, the more it teaches; five in the middle in a row are a record worth beating. */
    public static void target(ServerPlayer player, TrainingDummy target, Projectile shot) {
        Body body = Body.of(player);
        if (body == null) {
            return;
        }
        Vec3 front = Vec3.directionFromRotation(0, target.getYRot()), middle = target.position().add(0, 19.0 / 16.0, 0).add(front.scale(1.4 / 16.0));
        // where its way crosses the painted face
        Vec3 way = shot.getDeltaMovement().normalize(), from = shot.position();
        double meet = way.dot(front);
        double t = Math.abs(meet) < 0.05 ? 0 : middle.subtract(from).dot(front) / meet;
        double off = from.add(way.scale(Mth.clamp(t, -3, 3))).distanceTo(middle), far = player.distanceTo(target);
        int ring = off < 0.08 ? 10 : off < 0.14 ? 9 : off < 0.21 ? 8 : off < 0.29 ? 7 : off < 0.37 ? 6 : off < 0.48 ? 5 : meet > 0 ? 0 : 2;
        body.throwRow = ring >= 9 ? body.throwRow + 1 : 0;
        float worth = ring * 0.22f * (float) Mth.clamp(far / 10.0, 0.25, 3.0);
        boolean air = !player.onGround() && !player.isInWater() && !player.getAbilities().flying;
        worth *= (air ? 1.6f : 1f) * (1f + 0.4f * target.sliding());
        Gains.work(player, "throwing", worth);
        Gains.work(player, "perception", worth * 0.4f);
        player.displayClientMessage(Component.translatable(air ? "message.noirm.target.air" : "message.noirm.target", ring, String.format(java.util.Locale.ROOT, "%.0f", far)), true);
        if (ring >= 9) {
            Workouts.golden(player.serverLevel(), target, 14);
            player.playNotifySound(SoundEvents.ARROW_HIT_PLAYER, SoundSource.PLAYERS, 0.6f, 1.1f);
            if (body.best("bullseye", (float) far)) {
                Journal.record(player, "bullseye", (float) far);
            }
            if (body.throwRow >= 3 && body.best("bullseyes", body.throwRow)) {
                Journal.record(player, "bullseyes", body.throwRow);
            }
        }
        Programme.did(player, body, "throw", ring);
        Journal.came(player, body);
    }
}
