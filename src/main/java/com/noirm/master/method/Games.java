package com.noirm.master.method;

import com.noirm.entity.MasterNinja;
import com.noirm.talk.Talk;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** The games of {@link Methods}: each a little harder with every step. */
final class Games {
    private Games() {}

    private static void hear(ServerPlayer player, SoundEvent sound, Vec3 at, float volume, float pitch) {
        player.connection.send(new ClientboundSoundPacket(Holder.direct(sound), SoundSource.NEUTRAL, at.x, at.y, at.z, volume, pitch, player.getRandom().nextLong()));
    }

    private static void mark(ServerPlayer player, ParticleOptions p, double x, double y, double z, int n, double spread, double up) {
        player.serverLevel().sendParticles(player, p, true, x, y, z, n, spread, up, spread, 0.01);
    }

    // ------------------------------------------------------------ a race around the land, against them

    /** Which way from where somebody looks, and how far: "↗ 12". */
    static String arrow(ServerPlayer player, BlockPos to) {
        double dx = to.getX() + 0.5 - player.getX(), dz = to.getZ() + 0.5 - player.getZ();
        float yaw = Mth.wrapDegrees((float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f - player.getYRot());
        return "\u2b06\u2b08\u27a1\u2b0a\u2b07\u2b0b\u2b05\u2b09".charAt(Math.floorMod(Math.round(yaw / 45f), 8)) + " " + Math.round(Math.sqrt(dx * dx + dz * dz));
    }

    static final class Race extends Methods.Game {
        final List<BlockPos> posts = new ArrayList<>();
        int mine, theirs, limit;
        private int stuck;

        Race(ServerPlayer player, MasterNinja master) {
            super(player, master);
            ServerLevel level = player.serverLevel();
            double turn = Math.toRadians(player.getYRot()), way = 0;
            BlockPos last = player.blockPosition();
            for (double wide = 14 + this.level * 4; posts.size() < 3 && wide > 4; wide *= 0.72) { // a smaller round where houses or water are in the way
                posts.clear();
                last = player.blockPosition();
                way = 0;
                for (int i = 1; i <= 5; i++) { // out to the front, around, and back to where you stand
                    double a = turn + Math.PI / 2 - Math.PI + i / 6.0 * Math.PI * 2;
                    double cx = player.getX() - Math.sin(turn) * wide, cz = player.getZ() + Math.cos(turn) * wide;
                    int x = Mth.floor(cx + Math.cos(a) * wide), z = Mth.floor(cz + Math.sin(a) * wide);
                    BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
                    if (Math.abs(at.getY() - last.getY()) > 4 || !level.getFluidState(at.below()).isEmpty()) {
                        continue; // not onto a roof, not into the water
                    }
                    posts.add(at);
                    way += Math.sqrt(at.distSqr(last));
                    last = at;
                }
            }
            posts.add(player.blockPosition());
            way += Math.sqrt(player.blockPosition().distSqr(last));
            double pace = player.getAttributeValue(Attributes.MOVEMENT_SPEED) * 43.17 * (player.isSprinting() ? 1 : 1.3);
            limit = (int) (way / Math.max(3, pace) * 20 * (1.75 - this.level * 0.09)) + 60;
        }

        @Override
        int tick() {
            if (ticks < 60) { // three, two, one
                if (ticks % 20 == 0) {
                    hear(player, SoundEvents.NOTE_BLOCK_HAT.value(), player.position(), 1f, 1f);
                }
                show("ready", 3 - ticks / 20);
                return 0;
            }
            if (ticks == 60) {
                hear(player, SoundEvents.NOTE_BLOCK_PLING.value(), player.position(), 1f, 1.4f);
            }
            BlockPos at = posts.get(mine);
            if (ticks % 4 == 0) {
                for (int i = 0; i < 14; i++) { // high enough to be seen over a fence
                    mark(player, mine == posts.size() - 1 ? ParticleTypes.END_ROD : ParticleTypes.FLAME, at.getX() + 0.5, at.getY() + 0.3 + i * 0.7, at.getZ() + 0.5, 1, 0.1, 0.1);
                }
            }
            if (player.distanceToSqr(at.getX() + 0.5, player.getY(), at.getZ() + 0.5) < 6.5 && Math.abs(player.getY() - at.getY()) < 5) {
                mine++;
                hear(player, SoundEvents.EXPERIENCE_ORB_PICKUP, player.position(), 0.7f, 1f + mine * 0.1f);
                if (mine >= posts.size()) {
                    return 1;
                }
            }
            if (theirs < posts.size()) {
                BlockPos to = posts.get(theirs);
                if (ticks % 10 == 0) {
                    master.clearRestriction();
                    // never out of sight: they run a few steps ahead of you, or beside you when you are fast
                    master.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, theirs > mine ? 1.0 : 1.45 + level * 0.05);
                    stuck = master.getNavigation().isDone() ? stuck + 1 : 0;
                }
                if (master.distanceToSqr(to.getX() + 0.5, master.getY(), to.getZ() + 0.5) < 9 || stuck > 4) {
                    theirs++;
                    stuck = 0;
                }
            }
            show("race", mine + 1, posts.size(), Math.max(0, (limit - ticks + 60) / 20), arrow(player, posts.get(mine)));
            return ticks - 60 > limit ? -1 : 0;
        }
    }

    // ------------------------------------------------------------ sitting still while the world tries you

    static final class Still extends Methods.Game {
        private Vec3 at;
        private final boolean bugs;
        private final int need;

        Still(ServerPlayer player, MasterNinja master) {
            super(player, master);
            bugs = GsonHelper.getAsString(person.method(), "with", "").equals("insects");
            need = 20 * (25 + level * 7);
        }

        @Override
        int tick() {
            if (ticks < 60) {
                show("settle", 3 - ticks / 20);
                at = player.position();
                return 0;
            }
            if (player.position().distanceToSqr(at) > 0.12) {
                return -1;
            }
            int into = ticks - 60;
            master.getNavigation().stop();
            if (bugs && ticks % 3 == 0) {
                double a = ticks * 0.21;
                player.serverLevel().sendParticles(ParticleTypes.ASH, player.getX() + Math.cos(a) * 0.45, player.getY() + 0.1 + ticks % 60 / 60.0 * 1.7, player.getZ() + Math.sin(a) * 0.45, 3, 0.05, 0.05, 0.05, 0);
            }
            int every = 130 - level * 14;
            if (into > 40 && into % every == 0) {
                Vec3 behind = player.position().subtract(player.getLookAngle().multiply(1, 0, 1).normalize().scale(3));
                switch (player.getRandom().nextInt(bugs ? 3 : 5)) {
                    case 0 -> hear(player, SoundEvents.LIGHTNING_BOLT_THUNDER, behind, 2f, 1f);
                    case 1 -> hear(player, SoundEvents.CREEPER_PRIMED, behind, 1.2f, 1f);
                    case 2 -> Talk.remark(player, master, person, "method.tempt", false);
                    case 3 -> hear(player, SoundEvents.ARROW_HIT, player.getEyePosition(), 1f, 0.8f);
                    default -> hear(player, SoundEvents.TNT_PRIMED, behind, 1.4f, 1f);
                }
            }
            show("still", Math.max(0, (need - into) / 20));
            return into >= need ? 1 : 0;
        }
    }

    // ------------------------------------------------------------ eyes shut: where was that?

    static final class Blind extends Methods.Game {
        private static final int ROUNDS = 7;
        private double angle;
        private int round, right, since;

        Blind(ServerPlayer player, MasterNinja master) {
            super(player, master);
        }

        /** Where it came from, as a yaw (tests turn to it). */
        float yaw() {
            return (float) angle;
        }

        @Override
        int tick() {
            player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false));
            master.getNavigation().stop();
            int time = 74 - level * 7;
            if (ticks < 40) {
                show("listen", round, ROUNDS, right);
                return 0;
            }
            if (since == 0) {
                angle = Mth.wrapDegrees(player.getYRot() + 50 + player.getRandom().nextInt(260));
            }
            if (since == 0 || since == 14) {
                Vec3 from = player.getEyePosition().add(Vec3.directionFromRotation(0, (float) angle).scale(5));
                hear(player, since == 0 ? SoundEvents.GRAVEL_STEP : SoundEvents.NOTE_BLOCK_CHIME.value(), from, 1.5f, 1f);
            }
            if (++since >= time) {
                since = 0;
                round++;
                boolean good = Math.abs(Mth.wrapDegrees(player.getYRot() - angle)) < 34;
                right += good ? 1 : 0;
                hear(player, good ? SoundEvents.EXPERIENCE_ORB_PICKUP : SoundEvents.VILLAGER_NO, player.position(), 0.8f, 1f);
            }
            show("listen", Math.min(ROUNDS, round + 1), ROUNDS, right);
            return round < ROUNDS ? 0 : right >= ROUNDS - 2 ? 1 : -1;
        }

        @Override
        void end() {
            player.removeEffect(MobEffects.BLINDNESS);
        }
    }

    // ------------------------------------------------------------ stones

    static final class Stones extends Methods.Game {
        static final String PEBBLE = "NoirmPebble";
        private static final int THROWS = 14;
        int hits;
        private int thrown;
        private final boolean rocks;

        Stones(ServerPlayer player, MasterNinja master) {
            super(player, master);
            rocks = GsonHelper.getAsString(person.method(), "with", "").equals("rocks");
        }

        @Override
        int tick() {
            master.getNavigation().stop();
            Talk.face(master, player);
            int every = (rocks ? 34 : 26) - level * 3, graze = Math.max(1, 5 - level / 2);
            if (ticks < 50) {
                show("ready", 1 + (49 - ticks) / 20);
                return 0;
            }
            if (player.distanceTo(master) > 20) {
                return -1; // running off isn't dodging
            }
            if (thrown < THROWS && ticks % every == 0) {
                thrown++;
                Snowball s = new Snowball(player.level(), master);
                s.setItem(new ItemStack(rocks ? Items.COBBLESTONE : Items.STONE_BUTTON));
                s.getPersistentData().putBoolean(PEBBLE, true);
                Vec3 lead = player.getEyePosition().add(0, -0.5, 0).add(player.getDeltaMovement().multiply(4, 0, 4)).subtract(s.position());
                s.shoot(lead.x, lead.y + lead.horizontalDistance() * 0.06, lead.z, 1.15f + level * 0.12f, 1.5f);
                player.level().addFreshEntity(s);
                master.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                player.level().playSound(null, master.blockPosition(), rocks ? SoundEvents.STONE_BREAK : SoundEvents.SNOWBALL_THROW, SoundSource.NEUTRAL, 0.8f, rocks ? 0.6f : 1f);
            }
            show("stones", thrown, THROWS, hits, graze);
            return hits > graze ? -1 : thrown >= THROWS && ticks % every == every - 1 ? 1 : 0;
        }
    }

    // ------------------------------------------------------------ hunted

    static final class Hide extends Methods.Game {
        private static final int HEAD_START = 20 * 14;
        private Vec3 guess;
        private int seen;

        Hide(ServerPlayer player, MasterNinja master) {
            super(player, master);
        }

        static boolean sees(MasterNinja master, ServerPlayer player, int level) {
            double d = master.distanceTo(player);
            Vec3 to = player.position().subtract(master.position()).normalize();
            double front = to.dot(Vec3.directionFromRotation(0, master.getYHeadRot()));
            return d < (player.isCrouching() ? 7 : 13) + level && (front > 0.25 || d < 3) && master.hasLineOfSight(player);
        }

        @Override
        int tick() {
            if (ticks < HEAD_START) {
                master.getNavigation().stop();
                if (player.distanceTo(master) > 90) {
                    return -1;
                }
                show("hide", (HEAD_START - ticks) / 20 + 1);
                return 0;
            }
            int into = ticks - HEAD_START, need = 20 * (40 + level * 6);
            if (ticks == HEAD_START) {
                Talk.remark(player, master, person, "method.hunt", true);
            }
            master.clearRestriction();
            boolean sees = sees(master, player, level);
            seen = sees ? seen + 1 : Math.max(0, seen - 1);
            if (sees || guess == null || into % (150 - level * 16) == 0) { // where they think you are: better and better
                double off = sees ? 0 : Math.max(3, 16 - into / 60.0 - level);
                guess = player.position().add((player.getRandom().nextDouble() - 0.5) * 2 * off, 0, (player.getRandom().nextDouble() - 0.5) * 2 * off);
            }
            if (into % 8 == 0) {
                master.getNavigation().moveTo(guess.x, guess.y, guess.z, sees ? 1.35 + level * 0.04 : 1.05);
            }
            if (sees && seen == 1) {
                hear(player, SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), player.position(), 1f, 0.7f);
            }
            show(sees ? "seen" : "hunted", Math.max(0, (need - into) / 20));
            return master.distanceTo(player) < 1.9 && master.hasLineOfSight(player) ? -1 : into >= need ? 1 : 0;
        }
    }

    // ------------------------------------------------------------ touch me if you can

    static final class Tag extends Methods.Game {
        private static final int TIME = 20 * 50;
        private int touches, rest;

        Tag(ServerPlayer player, MasterNinja master) {
            super(player, master);
        }

        @Override
        int tick() {
            int need = 2 + level / 2;
            master.clearRestriction();
            if (rest > 0) {
                rest--;
            } else if (master.distanceTo(player) < 1.75) {
                touches++;
                rest = 24;
                hear(player, SoundEvents.PLAYER_ATTACK_STRONG, master.position(), 1f, 1.3f);
                Vec3 off = master.position().subtract(player.position()).multiply(1, 0, 1).normalize();
                master.setDeltaMovement(off.x * 0.9, 0.42, off.z * 0.9); // hops away with a grin
                master.hasImpulse = true;
                if (touches >= need) {
                    return 1;
                }
            }
            if (ticks % 7 == 0 && master.distanceTo(player) < 11) {
                Vec3 to = DefaultRandomPos.getPosAway(master, 12, 5, player.position());
                if (to != null) {
                    master.getNavigation().moveTo(to.x, to.y, to.z, 1.15 + level * 0.07);
                }
            } else if (master.distanceTo(player) > 14) {
                master.getNavigation().stop();
                Talk.face(master, player);
            }
            show("tag", touches, need, Math.max(0, (TIME - ticks) / 20));
            return ticks >= TIME ? -1 : 0;
        }
    }

    // ------------------------------------------------------------ behind their back

    static final class Sneak extends Methods.Game {
        private static final int TIME = 20 * 100;
        boolean looking;
        private int turn, caught, far;
        private Vec3 at;

        Sneak(ServerPlayer player, MasterNinja master) {
            super(player, master);
        }

        @Override
        int tick() {
            master.getNavigation().stop();
            if (far < 10 && ticks < 20 * 20) { // first: get away
                far = player.distanceTo(master) > 13 ? far + 1 : 0;
                show("away", Math.max(0, Math.round(14 - player.distanceTo(master))));
                turn = ticks + 40;
                return 0;
            }
            if (far < 10) {
                return -1;
            }
            if (ticks >= turn) {
                looking = !looking;
                at = player.position();
                turn = ticks + (looking ? 34 : 30 + player.getRandom().nextInt(Math.max(8, 70 - level * 10)));
                hear(player, looking ? SoundEvents.NOTE_BLOCK_SNARE.value() : SoundEvents.BOOK_PAGE_TURN, master.position(), 2f, 1f);
            }
            float to = (float) (Mth.atan2(player.getZ() - master.getZ(), player.getX() - master.getX()) * Mth.RAD_TO_DEG) - 90f, yaw = looking ? to : to + 180;
            master.setYRot(yaw);
            master.setYHeadRot(yaw);
            master.setYBodyRot(yaw);
            // the first third of a second is the turn of the head; then a step is a step
            if (looking && turn - ticks < 27 && player.position().distanceToSqr(at) > 0.02 && master.hasLineOfSight(player)) {
                caught++;
                Talk.remark(player, master, person, "method.caught", true);
                looking = false;
                turn = ticks + 50;
                if (caught > 2) {
                    return -1;
                }
            } else if (looking && turn - ticks >= 27) {
                at = player.position();
            }
            show(looking ? "freeze" : "creep", caught, 2);
            return !looking && player.distanceTo(master) < 2 ? 1 : ticks > TIME ? -1 : 0;
        }
    }
}
