package com.senrigan.wild;

import com.senrigan.SenriganSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/** What the new land's animals do with their day ({@link WildBeast}). */
final class WildGoals {
    private WildGoals() {}

    /** Standing somewhere doing something: feeding, sitting, grooming a neighbour, playing, sleeping. */
    static final class Day extends Goal {
        private final WildBeast self;
        private int left, rest;
        private WildBeast friend;

        Day(WildBeast self) {
            this.self = self;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
            rest = self.getRandom().nextInt(200);
        }

        private boolean may() {
            return !self.uneasy() && (self.onGround() || self.isInWater() && self.kind() == WildKind.GIANT_SALAMANDER) && !self.isInLove() && !self.isLeashed() && self.act() != WildBeast.DEAD;
        }

        @Override
        public boolean canUse() {
            return --rest <= 0 && may();
        }

        @Override
        public void start() {
            var r = self.getRandom();
            WildKind kind = self.kind();
            long day = self.level().getDayTime();
            byte act;
            friend = null;
            if (kind.sleepy(day)) {
                act = WildBeast.SLEEP;
                left = 1200;
            } else {
                int roll = r.nextInt(100);
                if (kind == WildKind.MONKEY && roll < 35 && (friend = near()) != null) {
                    act = WildBeast.GROOM;
                    left = 200 + r.nextInt(300);
                    friend.act(WildBeast.SIT);
                } else if (kind == WildKind.TANUKI && roll < 30 && self.level().isNight() && self.level().getMoonBrightness() > .7f || kind == WildKind.MONKEY && roll < 48 && self.isBaby()) {
                    act = WildBeast.PLAY;
                    left = 160 + r.nextInt(120);
                } else if (kind == WildKind.GIANT_SALAMANDER && roll < 25) {
                    act = WildBeast.YAWN;
                    left = 58;
                } else if (kind != WildKind.GIANT_SALAMANDER && kind != WildKind.GIANT_CENTIPEDE && roll < 66) {
                    act = WildBeast.EAT;
                    left = 80 + r.nextInt(160);
                } else {
                    act = WildBeast.SIT;
                    left = 200 + r.nextInt(500);
                }
            }
            self.getNavigation().stop();
            self.act(act);
        }

        private WildBeast near() {
            List<WildBeast> all = self.level().getEntitiesOfClass(WildBeast.class, self.getBoundingBox().inflate(2.2), o -> o != self && o.kind() == self.kind() && !o.uneasy() && !o.isBaby()
                    && (o.act() == WildBeast.STAND || o.act() == WildBeast.SIT));
            return all.isEmpty() ? null : all.get(0);
        }

        @Override
        public boolean canContinueToUse() {
            return left > 0 && may() && self.act() != WildBeast.STAND;
        }

        @Override
        public void tick() {
            left--;
            self.getNavigation().stop();
            byte act = self.act();
            if (act == WildBeast.SLEEP && left < 10 && self.kind().sleepy(self.level().getDayTime())) {
                left = 600;
            }
            if (friend != null) {
                if (!friend.isAlive() || friend.distanceToSqr(self) > 9) {
                    left = 0;
                } else {
                    self.getLookControl().setLookAt(friend, 20, 20);
                    self.yBodyRot = Mth.approachDegrees(self.yBodyRot, self.yHeadRot, 5);
                }
            }
            if (act == WildBeast.PLAY && self.kind() == WildKind.TANUKI && left % 10 == 0 && left % 40 != 0) {
                self.playSound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), .5f, 1.1f + .3f * (left / 10 % 3));
            }
        }

        @Override
        public void stop() {
            if (self.still() && self.act() != WildBeast.DEAD && self.act() != WildBeast.CLING && self.act() != WildBeast.WARN) {
                self.act(WildBeast.STAND);
            }
            rest = self.kind().sleepy(self.level().getDayTime()) ? 40 + self.getRandom().nextInt(80) : 160 + self.getRandom().nextInt(500);
            friend = null;
        }
    }

    /** Stays with its own: walks back when the others have gone further than a few steps. */
    static final class Herd extends Goal {
        private final WildBeast self;
        private Vec3 to;
        private int wait;

        Herd(WildBeast self) {
            this.self = self;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (--wait > 0) {
                return false;
            }
            wait = 60 + self.getRandom().nextInt(60);
            List<WildBeast> all = self.level().getEntitiesOfClass(WildBeast.class, self.getBoundingBox().inflate(28, 10, 28), o -> o != self && o.kind() == self.kind());
            if (all.isEmpty()) {
                return false;
            }
            Vec3 sum = Vec3.ZERO;
            for (WildBeast o : all) {
                sum = sum.add(o.position());
            }
            sum = sum.scale(1.0 / all.size());
            if (sum.distanceToSqr(self.position()) < 49) {
                return false;
            }
            to = DefaultRandomPos.getPosTowards(self, 10, 5, sum, Math.PI / 3);
            return to != null;
        }

        @Override
        public void start() {
            self.getNavigation().moveTo(to.x, to.y, to.z, 1.1);
        }

        @Override
        public boolean canContinueToUse() {
            return !self.getNavigation().isDone();
        }
    }

    /** A mother doesn't like anybody near her young: she warns first (turned to you, scraping the ground), then means it. */
    static final class Mother extends Goal {
        private final WildBeast self;
        private Player who;
        private int warned;

        Mother(WildBeast self) {
            this.self = self;
            setFlags(EnumSet.of(Flag.TARGET, Flag.MOVE, Flag.LOOK));
        }

        private boolean close(Player p, double far) {
            return p != null && p.isAlive() && TargetingConditions.forCombat().ignoreLineOfSight().test(self, p) && !p.isShiftKeyDown() && p.distanceToSqr(self) < far * far;
        }

        @Override
        public boolean canUse() {
            if (self.isBaby() || self.getTarget() != null || self.getRandom().nextInt(20) != 0 || self.act() == WildBeast.SLEEP) {
                return false;
            }
            who = self.level().getNearestPlayer(self, 5);
            return close(who, 5) && !self.level().getEntitiesOfClass(WildBeast.class, self.getBoundingBox().inflate(8), o -> o.kind() == self.kind() && o.isBaby()).isEmpty();
        }

        @Override
        public void start() {
            warned = 0;
            self.getNavigation().stop();
            self.act(WildBeast.WARN);
            self.playSound(SoundEvents.HOGLIN_ANGRY, .8f, 1.1f);
        }

        @Override
        public boolean canContinueToUse() {
            return self.getTarget() == null && close(who, 8) && warned < 70;
        }

        @Override
        public void tick() {
            self.getLookControl().setLookAt(who, 30, 30);
            self.yBodyRot = Mth.approachDegrees(self.yBodyRot, self.yHeadRot, 8);
            if (++warned >= 60 && close(who, 6)) {
                self.setTarget(who);
            }
        }

        @Override
        public void stop() {
            if (self.act() == WildBeast.WARN) {
                self.act(WildBeast.STAND);
            }
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }
    }

    /** Lowers its head, scrapes, and runs straight through where you stood. */
    static final class Charge extends Goal {
        private final WildBeast self;
        private int t, wait, runs;
        private Vec3 way = Vec3.ZERO;

        Charge(WildBeast self) {
            this.self = self;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            LivingEntity foe = self.getTarget();
            return !self.isBaby() && foe != null && foe.isAlive() && runs < 5;
        }

        @Override
        public void start() {
            t = 0;
            wait = 0;
        }

        @Override
        public void tick() {
            LivingEntity foe = self.getTarget();
            if (foe == null) {
                return;
            }
            if (wait > 0) {
                wait--;
                self.getLookControl().setLookAt(foe, 30, 30);
                if (wait % 10 == 0) {
                    Vec3 off = DefaultRandomPos.getPosAway(self, 7, 3, foe.position());
                    if (off != null && self.distanceToSqr(foe) < 25) {
                        self.getNavigation().moveTo(off.x, off.y, off.z, 1.3);
                    }
                }
                return;
            }
            double far = self.distanceTo(foe);
            if (t == 0) {
                if (far > 11) {
                    self.getNavigation().moveTo(foe, 1.3);
                    return;
                }
                self.getNavigation().stop();
                self.act(WildBeast.WARN);
                self.playSound(SoundEvents.HOGLIN_ANGRY, .9f, 1.2f);
            }
            t++;
            if (t < 16) {
                self.getLookControl().setLookAt(foe, 40, 40);
                self.yBodyRot = Mth.approachDegrees(self.yBodyRot, self.yHeadRot, 14);
                way = foe.position().subtract(self.position()).multiply(1, 0, 1).normalize();
            } else {
                self.act(WildBeast.CHARGE);
                float yaw = (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90;
                self.setYRot(yaw);
                self.yBodyRot = yaw;
                self.yHeadRot = yaw;
                self.setDeltaMovement(way.x * .52, self.getDeltaMovement().y, way.z * .52);
                if (self.horizontalCollision && self.onGround()) {
                    self.getJumpControl().jump();
                }
                if (self.getBoundingBox().inflate(.35).intersects(foe.getBoundingBox())) {
                    if (self.doHurtTarget(foe)) {
                        foe.push(way.x * .5, .28, way.z * .5);
                    }
                    end();
                } else if (t > 16 + 22) {
                    end();
                }
            }
        }

        private void end() {
            t = 0;
            runs++;
            wait = 40 + self.getRandom().nextInt(30);
            if (self.act() == WildBeast.CHARGE) {
                self.act(WildBeast.STAND);
            }
            if (runs >= 5) {
                self.setTarget(null);
                runs = 0;
            }
        }

        @Override
        public void stop() {
            if (self.act() == WildBeast.CHARGE || self.act() == WildBeast.WARN) {
                self.act(WildBeast.STAND);
            }
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }
    }

    /** A tanuki lies where it fell until it thinks nobody is looking. */
    static final class PlayDead extends Goal {
        private final WildBeast self;
        private int left;

        PlayDead(WildBeast self) {
            this.self = self;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return self.act() == WildBeast.DEAD;
        }

        @Override
        public void start() {
            left = 90 + self.getRandom().nextInt(80);
            self.getNavigation().stop();
        }

        @Override
        public boolean canContinueToUse() {
            return left > 0;
        }

        @Override
        public void tick() {
            left--;
        }

        @Override
        public void stop() {
            self.act(WildBeast.STAND);
        }
    }

    /** Keeps away from people; now and then it is gone in a puff of smoke, and only a few leaves come down. */
    static final class Shy extends Goal {
        private final WildBeast self;
        private final double speed;
        private Vec3 to;

        Shy(WildBeast self, double speed) {
            this.self = self;
            this.speed = speed;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            Player p = self.level().getNearestPlayer(self, 7);
            if (p == null || p.isSpectator() || p.isCreative() || p.isShiftKeyDown() || self.isFood(p.getMainHandItem()) || self.act() == WildBeast.SLEEP && p.distanceToSqr(self) > 9) {
                return false;
            }
            to = DefaultRandomPos.getPosAway(self, 14, 6, p.position());
            return to != null;
        }

        @Override
        public void start() {
            self.act(WildBeast.STAND);
            self.getNavigation().moveTo(to.x, to.y, to.z, speed);
            if (self.getRandom().nextInt(4) == 0 && self.level() instanceof ServerLevel level) {
                level.sendParticles(ParticleTypes.POOF, self.getX(), self.getY(.5), self.getZ(), 24, .3, .3, .3, .03);
                level.sendParticles(ParticleTypes.CHERRY_LEAVES, self.getX(), self.getY(1.2), self.getZ(), 8, .3, .2, .3, .02);
                self.playSound(SenriganSounds.TANUKI_FLOP.get(), 1, 1.5f);
                self.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.INVISIBILITY, 50, 0, false, false));
            }
        }

        @Override
        public boolean canContinueToUse() {
            return !self.getNavigation().isDone();
        }
    }

    /** Goes to shallow water nearby and sits in it (monkeys in the hot springs, salamanders for the day). */
    static final class Bathe extends Goal {
        private final WildBeast self;
        private BlockPos to;
        private int left, wait;

        Bathe(WildBeast self) {
            this.self = self;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
            wait = self.getRandom().nextInt(400);
        }

        private boolean pool(BlockPos p) {
            var l = self.level();
            return l.getFluidState(p).is(FluidTags.WATER) && l.getBlockState(p.above()).isAir() && (!l.getFluidState(p.below()).is(FluidTags.WATER) || self.kind() == WildKind.GIANT_SALAMANDER && !l.getFluidState(p.below(2)).is(FluidTags.WATER));
        }

        @Override
        public boolean canUse() {
            if (--wait > 0 || self.uneasy()) {
                return false;
            }
            wait = 300 + self.getRandom().nextInt(500);
            boolean hot = self.level().getBiome(self.blockPosition()).unwrapKey().map(k -> k.location().getPath().equals("steam_springs")).orElse(false);
            if (self.kind() == WildKind.MONKEY && !hot || self.kind() == WildKind.GIANT_SALAMANDER && !self.kind().sleepy(self.level().getDayTime())) {
                return false;
            }
            for (int i = 0; i < 40; i++) {
                BlockPos p = self.blockPosition().offset(self.getRandom().nextInt(25) - 12, self.getRandom().nextInt(7) - 4, self.getRandom().nextInt(25) - 12);
                if (pool(p)) {
                    to = p;
                    return true;
                }
            }
            return false;
        }

        @Override
        public void start() {
            self.act(WildBeast.STAND);
            left = 900 + self.getRandom().nextInt(900);
            self.getNavigation().moveTo(to.getX() + .5, to.getY(), to.getZ() + .5, 1);
        }

        @Override
        public boolean canContinueToUse() {
            return --left > 0 && !self.uneasy();
        }

        @Override
        public void tick() {
            if (self.blockPosition().distSqr(to) <= 2) {
                self.getNavigation().stop();
                self.act(self.kind() == WildKind.GIANT_SALAMANDER ? WildBeast.SLEEP : WildBeast.SIT);
            } else if (self.getNavigation().isDone()) {
                left = 0;
            }
        }

        @Override
        public void stop() {
            if (self.still() && self.act() != WildBeast.DEAD) {
                self.act(WildBeast.STAND);
            }
        }
    }

    /** Up a trunk, holds on under the leaves for a while, and drops down again. */
    static final class Climb extends Goal {
        private final WildBeast self;
        private BlockPos log;
        private int wait, left, high;
        private boolean on;

        Climb(WildBeast self) {
            this.self = self;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
            wait = self.getRandom().nextInt(600);
        }

        private boolean log(BlockPos p) {
            return self.level().getBlockState(p).is(BlockTags.LOGS);
        }

        @Override
        public boolean canUse() {
            if (--wait > 0 || self.uneasy() || self.kind().sleepy(self.level().getDayTime())) {
                return false;
            }
            wait = 300 + self.getRandom().nextInt(700);
            for (int i = 0; i < 30; i++) {
                BlockPos p = self.blockPosition().offset(self.getRandom().nextInt(17) - 8, 1, self.getRandom().nextInt(17) - 8);
                if (log(p) && log(p.above(2)) && log(p.below())) {
                    log = p;
                    high = 0;
                    while (high < 14 && log(p.above(high + 1))) {
                        high++;
                    }
                    return true;
                }
            }
            return false;
        }

        @Override
        public void start() {
            on = false;
            left = 500 + self.getRandom().nextInt(700);
            self.act(WildBeast.STAND);
            self.getNavigation().moveTo(log.getX() + .5, log.getY() - 1, log.getZ() + .5, 1.2);
        }

        @Override
        public boolean canContinueToUse() {
            return --left > 0 && !self.uneasy();
        }

        @Override
        public void tick() {
            Vec3 to = new Vec3(log.getX() + .5, self.getY(), log.getZ() + .5).subtract(self.position());
            double far = Math.max(Math.abs(to.x), Math.abs(to.z));
            if (!on) {
                if (far < 1.25) {
                    on = true;
                    self.getNavigation().stop();
                    self.setNoGravity(true);
                    self.act(WildBeast.CLING);
                } else if (self.getNavigation().isDone()) {
                    left = 0;
                }
                return;
            }
            float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90;
            self.setYRot(yaw);
            self.yBodyRot = yaw;
            double up = self.getY() < log.getY() + high * .75 ? .11 : 0;
            if (up > 0 && self.level().getBlockState(self.blockPosition().above()).isSolid()) {
                up = 0;
            }
            double in = far - .5 - self.getBbWidth() / 2 - .02;
            Vec3 pull = to.multiply(1, 0, 1).normalize().scale(Mth.clamp(in, -.1, .1));
            self.setDeltaMovement(pull.x, up, pull.z);
        }

        @Override
        public void stop() {
            self.setNoGravity(false);
            self.act(WildBeast.STAND);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }
    }

    /** Runs at its prey and bites. */
    static final class Bite extends Goal {
        private final WildBeast self;
        private final double speed;
        private final int give;
        private int wait, seek;

        Bite(WildBeast self, double speed, int give) {
            this.self = self;
            this.speed = speed;
            this.give = give;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return self.getTarget() != null && self.getTarget().isAlive();
        }

        @Override
        public void start() {
            self.act(WildBeast.STAND);
            seek = 0;
        }

        @Override
        public void tick() {
            LivingEntity foe = self.getTarget();
            if (foe == null) {
                return;
            }
            self.getLookControl().setLookAt(foe, 30, 30);
            wait--;
            if (--seek <= 0) {
                seek = 6 + self.getRandom().nextInt(5);
                self.getNavigation().moveTo(foe, speed);
            }
            double reach = self.getBbWidth() * .9 + foe.getBbWidth() * .5 + 1.1;
            if (wait <= 0 && self.distanceToSqr(foe) < reach * reach && self.getSensing().hasLineOfSight(foe)) {
                wait = 14 + give;
                self.doHurtTarget(foe);
                self.playSound(self.kind() == WildKind.GIANT_CENTIPEDE ? SoundEvents.SPIDER_HURT : SoundEvents.FROG_EAT, 1, .5f);
            }
        }

        @Override
        public void stop() {
            self.getNavigation().stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }
    }
}
