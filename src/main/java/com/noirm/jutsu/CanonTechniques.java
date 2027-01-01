package com.noirm.jutsu;

import com.noirm.combat.CombatSystem;
import com.noirm.entity.ShadowClone;
import com.noirm.player.ShinobiCapability;
import com.noirm.registry.NoirmEntities;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.world.Destruction;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Canon techniques that need their own mechanics (see docs/RESEARCH.md §1):
 * <ul>
 *   <li><b>dome</b>: Water Formation Wall: water blown out in a circle around you; nothing gets
 *       through while it stands, and it puts out fire.</li>
 *   <li><b>heal</b>: Mystical Palm (Yang): channel to heal whoever you look at, or yourself.</li>
 *   <li><b>rasengan</b>: form a spinning sphere in your palm (charge), then drive it into the
 *       enemy in front: grinding hits, then a spiral blast that throws them and leaves a crater.</li>
 *   <li><b>shadow_bind</b>: Shadow Imitation (Yin): channel; your shadow runs along the ground to
 *       the target, who then can't act and must copy your movement. Weaker in the dark.</li>
 *   <li><b>shadow_clone</b>: solid clones of you that fight; your chakra is divided with them.</li>
 * </ul>
 */
public final class CanonTechniques {
    private record Dome(long until, float radius) {}

    private static final class Grind {
        final LivingEntity target;
        final float damagePerTick;
        final float knockback;
        final float radius;
        final float power;
        /** The ball's colours: the Rasengan's blue, or a creation's nature. */
        Vfx.Palette palette = new Vfx.Palette(0xFFFFFF, 0x7FC8FF, 0x2050A0);
        int ticks;

        Grind(LivingEntity target, float damagePerTick, float knockback, float radius, float power, int ticks) {
            this.target = target;
            this.damagePerTick = damagePerTick;
            this.knockback = knockback;
            this.radius = radius;
            this.power = power;
            this.ticks = ticks;
        }
    }

    private static final class Bind {
        final LivingEntity target;
        Vec3 tip;
        boolean caught;
        long lastTick;

        Bind(LivingEntity target, Vec3 tip, long tick) {
            this.target = target;
            this.tip = tip;
            this.lastTick = tick;
        }
    }

    private static final Map<LivingEntity, Dome> DOMES = new WeakHashMap<>();
    private static final Map<LivingEntity, Grind> GRINDS = new WeakHashMap<>();
    private static final Map<LivingEntity, Bind> BINDS = new WeakHashMap<>();

    private CanonTechniques() {}

    // ---------------------------------------------------------------- Water Formation Wall

    static void dome(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        float radius = ctx.params().radius() * (float) Math.sqrt(Math.max(0.5f, ctx.power()));
        DOMES.put(caster, new Dome(caster.level().getGameTime() + ctx.params().duration(), radius));
        Destruction.douse(ctx.level(), caster.position(), radius + 1);
        caster.level().playSound(null, caster.getX(), caster.getY(), caster.getZ(), com.noirm.sound.NoirmSounds.WATER_SPLASH.get(), SoundSource.PLAYERS, 1.5f, 0.77f);
    }

    /** Is a dome (or similar) stopping attacks on {@code target}? Called before every hit. */
    public static boolean deflect(LivingEntity target, Entity attacker) {
        Dome dome = DOMES.get(target);
        if (dome == null || target.level().getGameTime() > dome.until()) {
            return false;
        }
        Vec3 way = attacker == null ? target.getLookAngle() : attacker.position().subtract(target.position()).multiply(1, 0, 1).normalize();
        Arts.show(InkKind.SPLASH, InkLook.WATER, target.position().add(way.scale(dome.radius())).add(0, 0.8, 0)).size(1).life(12).send(target.level());
        return true;
    }

    // ---------------------------------------------------------------- Mystical Palm

    static final JutsuBehavior HEAL = new JutsuBehavior() {
        @Override
        public void cast(JutsuContext ctx) {
            ctx.caster().level().playSound(null, ctx.caster().blockPosition(), com.noirm.sound.NoirmSounds.MEDICAL_CHIME.get(), SoundSource.PLAYERS, 1f, 1.18f);
        }

        @Override
        public void channel(JutsuContext ctx, int tick) {
            LivingEntity caster = ctx.caster();
            LivingEntity target = JutsuBehaviors.lookTarget(caster, ctx.params().range(), 20);
            LivingEntity patient = target != null ? target : caster;
            patient.heal(ctx.params().damage() * ctx.power() / 20f);
            if (tick % 2 == 0) {
                com.noirm.vfx.SpiritVfx.mend(caster.level(), patient, Arts.hands(caster), 2);
            }
        }
    };

    // ---------------------------------------------------------------- Rasengan

    static void rasengan(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        float power = ctx.power() * (0.6f + 0.4f * ctx.charge());
        float loose = loose(caster, ctx.id());
        if (caster instanceof Player player && !player.getAbilities().instabuild && caster.getRandom().nextFloat() < (loose - 0.6f) * 0.75f) {
            // It gets away from those who are still learning it.
            Vec3 hand = Arts.hands(caster);
            com.noirm.vfx.SpiritVfx.push(level, hand, 2);
            JutsuEffects.hit(caster, caster, 2f, 0, 10, 0, Vec3.ZERO);
            caster.setDeltaMovement(caster.getViewVector(1f).multiply(-0.7, 0, -0.7).add(0, 0.3, 0));
            caster.hurtMarked = true;
            JutsuBehaviors.message(caster, Component.translatable("message.noirm.rasengan.lost"));
            level.playSound(null, caster.blockPosition(), com.noirm.sound.NoirmSounds.WIND_GUST.get(), SoundSource.PLAYERS, 1.2f, 1.3f);
            return;
        }
        power *= 1 - 0.3f * loose;
        LivingEntity target = JutsuBehaviors.lookTarget(caster, ctx.params().range(), 30);
        // The canon Rasengan is pure chakra; a nature-shaped ball (a workshop creation) takes its nature's colours.
        Vfx.Palette palette = ctx.def().nature().isPresent() ? Vfx.palette(ctx.def().nature().get()) : new Vfx.Palette(0xFFFFFF, 0x7FC8FF, 0x2050A0);
        if (target == null) {
            // Nothing to hit: it bursts against whatever is in front.
            Vec3 front = caster.getEyePosition().add(caster.getViewVector(1f).scale(2));
            burst(level, front, caster.getViewVector(1f), InkLook.of(palette), ctx.params().radius() * 0.8f * power);
            Destruction.crater(level, front, 1.2f * power, power);
            return;
        }
        // Close the gap, then grind it in.
        Vec3 toward = target.position().subtract(caster.position());
        if (toward.horizontalDistance() > 2.2) {
            Vec3 stop = target.position().subtract(new Vec3(toward.x, 0, toward.z).normalize().scale(1.6));
            if (level.noCollision(caster, caster.getBoundingBox().move(stop.subtract(caster.position())))) {
                caster.teleportTo(stop.x, stop.y, stop.z);
            }
        }
        float damage = ctx.params().damage() * power;
        Grind grind = new Grind(target, damage * 0.5f / 6f, ctx.params().knockback() * power, ctx.params().radius() * power, power, 6);
        grind.palette = palette;
        GRINDS.put(caster, grind);
        CombatSystem.stun(target, 12);
        caster.level().playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.TRIDENT_RIPTIDE_2, SoundSource.PLAYERS, 1.2f, 1.6f);
    }

    /** The Rasengan's orb while it's being formed: chakra spinning in many directions in the palm. */
    public static void rasenganOrb(LivingEntity caster, float progress) {
        rasenganOrb(caster, progress, null);
    }

    /** The same orb in a nature's colours (a creation's ball), with that nature's edge spinning round it. */
    public static void rasenganOrb(LivingEntity caster, float progress, com.noirm.clan.Nature nature) {
        if (caster.tickCount % 2 == 0) {
            Vec3 hand = Arts.hands(caster).subtract(caster.position());
            float big = com.noirm.jutsu.JutsuCaster.castingId(caster) != null && com.noirm.jutsu.JutsuCaster.castingId(caster).getPath().contains("big_ball") ? 2.6f : 1;
            Arts.show(InkKind.RASENGAN, InkLook.of(nature), hand).on(caster).size((0.15 + 0.24 * progress) * big).power(loose(caster, JutsuCaster.castingId(caster))).life(5).key(caster, 9).send(caster.level());
        }
    }

    /** How badly the ball still holds together in this one's hand: 1 for a beginner, 0 once it is their own. */
    private static float loose(LivingEntity caster, net.minecraft.resources.ResourceLocation id) {
        return id == null || !(caster instanceof Player) ? 0 : Math.max(0, 1 - Mastery.level(caster, id) / (float) Mastery.OWN);
    }

    /** It lets go: a drill of chakra through whatever is behind, rings, strokes wound round the way. */
    private static void burst(ServerLevel level, Vec3 at, Vec3 way, InkLook look, float r) {
        Arts.show(InkKind.DRILL, look, at).along(way).size(r * 0.8).life(22).send(level);
        Arts.show(InkKind.FLASH, look, at).size(r * 0.9).life(8).send(level);
        for (int i = 0; i < 3; i++) {
            Arts.show(InkKind.RINGS, look, at.add(way.scale(i * 0.5))).along(way).size(r * (0.7 + i * 0.25)).wide(0.2).life(9 + i * 3).send(level);
        }
        Arts.show(InkKind.SKIRT, InkLook.EARTH, Arts.ground(level, at)).size(r * 1.2).wide(1).life(24).send(level);
    }

    // ---------------------------------------------------------------- Shadow Imitation

    static final JutsuBehavior SHADOW_BIND = new JutsuBehavior() {
        @Override
        public void cast(JutsuContext ctx) {
            LivingEntity caster = ctx.caster();
            float light = lightFactor(caster);
            LivingEntity target = JutsuBehaviors.lookTarget(caster, ctx.params().range() * light, 20);
            if (target == null) {
                JutsuBehaviors.message(caster, Component.translatable("message.noirm.jutsu.no_target"));
                return;
            }
            BINDS.put(caster, new Bind(target, caster.position(), caster.level().getGameTime()));
            caster.level().playSound(null, caster.blockPosition(), SoundEvents.SCULK_CLICKING, SoundSource.PLAYERS, 1f, 0.6f);
        }

        @Override
        public void channel(JutsuContext ctx, int tick) {
            LivingEntity caster = ctx.caster();
            Bind bind = BINDS.get(caster);
            if (bind == null || !bind.target.isAlive()) {
                return;
            }
            bind.lastTick = caster.level().getGameTime();
            Vec3 goal = bind.target.position();
            if (!bind.caught) {
                // The shadow runs along the ground toward the target.
                Vec3 step = goal.subtract(bind.tip);
                double speed = 1.2 * lightFactor(caster);
                bind.tip = step.length() <= speed ? goal : bind.tip.add(step.normalize().scale(speed));
                if (bind.tip.distanceTo(goal) < 0.6) {
                    bind.caught = true;
                    JutsuBehaviors.message(caster, Component.translatable("message.noirm.shadow.caught", bind.target.getDisplayName()));
                }
            }
            if (tick % 2 == 0) {
                com.noirm.vfx.SpiritVfx.shadow(caster.level(), caster, 0, caster.position(), bind.tip, 0.42f);
            }
            if (bind.caught) {
                LivingEntity target = bind.target;
                CombatSystem.stun(target, 4);
                // The target copies the caster's movement.
                Vec3 motion = caster.getDeltaMovement();
                target.setDeltaMovement(motion.x, target.getDeltaMovement().y, motion.z);
                target.setYRot(caster.getYRot());
                target.setYHeadRot(caster.getYHeadRot());
                target.hurtMarked = true;
                if (tick % 3 == 0) {
                    com.noirm.vfx.SpiritVfx.inkWrap(caster.level(), target, 0.42f); // it has them by the legs
                }
            }
        }
    };

    /** Shadows are weaker in the dark: half range and speed below light level 7. */
    static float lightFactor(LivingEntity caster) {
        return caster.level().getMaxLocalRawBrightness(caster.blockPosition()) >= 7 ? 1f : 0.5f;
    }

    public static boolean isBound(LivingEntity target) {
        for (Bind bind : BINDS.values()) {
            if (bind.caught && bind.target == target) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- Shadow Clone

    /**
     * Shadow Clone and Multi Shadow Clone. The chakra is split evenly between you and every clone (each clone gets its
     * share and no more). {@code count} is how many you try for: a big pool adds more ({@link ShadowClone#bonusClones}),
     * and the Multi version ({@code count} above {@link ShadowClone#MAX_PER_OWNER}) makes a crowd if your pool is huge.
     * Fewer come out if your chakra can't give each one {@link ShadowClone#MIN_CHAKRA_SHARE}. A mind worn out by clones'
     * memories can't make any.
     */
    static void shadowClone(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        if (caster instanceof Player player && com.noirm.training.CloneTraining.tooTiredForClones(player)) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.noirm.clone.too_tired"), true);
            return;
        }
        int bonus = ShadowClone.bonusClones(caster); // an Uzumaki's pool makes a crowd (+4 at ×100)
        int cap = maxClones(caster, ctx.params().count());
        int count = Math.min(cap, Math.max(1, ctx.params().count()) + bonus);
        float chakra = chakraOf(caster);
        if (chakra >= 0) {
            count = Math.max(1, Math.min(count, (int) (chakra / ShadowClone.MIN_CHAKRA_SHARE) - 1));
        }
        float share = chakra >= 0 ? chakra / (count + 1) : -1f;
        if (caster instanceof Player player && !player.getAbilities().instabuild) {
            ShinobiCapability.get(player).ifPresent(d -> d.setChakra(share)); // chakra is divided evenly
        } else if (caster instanceof com.noirm.entity.SparringNinja ninja && !(caster instanceof ShadowClone)) {
            ninja.setChakra(share);
        }
        List<ShadowClone> existing = level.getEntitiesOfClass(ShadowClone.class, caster.getBoundingBox().inflate(64), c -> c.isOwnedBy(caster));
        for (int i = 0; i < existing.size() + count - cap; i++) {
            existing.get(i).dispel();
        }
        List<ShadowClone> made = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) {
            ShadowClone clone = NoirmEntities.SHADOW_CLONE.get().create(level);
            if (clone == null) {
                continue;
            }
            double ring = count > 6 ? 1.6 + (i / 8) * 1.2 : 1.6;
            double step = count > 6 ? Math.PI * 2 / Math.min(8, count) : 1.2;
            double angle = Math.toRadians(caster.getYRot()) + (count > 6 ? i * step : (i - (count - 1) / 2.0) * step) + Math.PI / 2;
            Vec3 at = caster.position().add(Math.cos(angle) * ring, 0, Math.sin(angle) * ring);
            if (!level.noCollision(clone, clone.getType().getAABB(at.x, at.y, at.z))) {
                at = caster.position();
            }
            clone.moveTo(at.x, at.y, at.z, caster.getYRot(), 0f);
            clone.setOwner(caster);
            clone.setLife(ctx.params().duration());
            if (share >= 0) {
                clone.setChakraShare(share);
            }
            level.addFreshEntity(clone);
            made.add(clone);
            Arts.show(InkKind.PUFF, InkLook.STEAM, at.add(0, 0.9, 0)).size(1.25).life(28).send(level);
        }
        level.playSound(null, caster.blockPosition(), SoundEvents.CHICKEN_EGG, SoundSource.PLAYERS, 1f, 0.5f);
        if (caster instanceof Player player) {
            com.noirm.clone.CloneOrders.made(player, made); // they know what to do already
        }
    }

    /** The caster's chakra (players and NPCs), or −1 if it has none to split. */
    private static float chakraOf(LivingEntity caster) {
        if (caster instanceof Player player) {
            return player.getAbilities().instabuild ? -1f : ShinobiCapability.get(player).map(d -> d.getChakra()).orElse(-1f);
        }
        return caster instanceof com.noirm.entity.SparringNinja ninja ? ninja.chakra() : -1f;
    }

    /**
     * How many clones {@code caster} can hold at once: {@link ShadowClone#MAX_PER_OWNER} plus the pool bonus; the Multi
     * Shadow Clone ({@code requested} above that) up to {@link ShadowClone#MULTI_MAX} for a pool of ×100 (an Uzumaki),
     * half that at ×10, and no more than the plain jutsu for a normal pool.
     */
    public static int maxClones(LivingEntity caster, int requested) {
        int base = ShadowClone.MAX_PER_OWNER + ShadowClone.bonusClones(caster);
        if (requested <= ShadowClone.MAX_PER_OWNER) {
            return base;
        }
        float pool = caster instanceof Player player
                ? ShinobiCapability.get(player).map(com.noirm.traits.Perks::poolMultiplier).orElse(1f)
                : caster instanceof com.noirm.entity.SparringNinja ninja ? com.noirm.traits.Perks.npcPoolMultiplier(ninja) : 1f;
        int multi = (int) (ShadowClone.MULTI_MAX * Math.min(1f, (float) Math.log10(Math.max(1f, pool)) / 2f)); // ×10: half, ×100: all
        return Math.max(base, Math.min(ShadowClone.MULTI_MAX, Math.min(requested, multi)));
    }

    /**
     * Clone Swap: trade places in a puff of smoke with the clone you're looking at (or the nearest one), so whatever
     * was coming at you finds the clone instead.
     */
    static void cloneSwap(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        double range = Math.max(4, ctx.params().range());
        List<ShadowClone> clones = level.getEntitiesOfClass(ShadowClone.class, caster.getBoundingBox().inflate(range),
                c -> c.isAlive() && c.isOwnedBy(caster));
        if (clones.isEmpty()) {
            if (caster instanceof Player player) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.noirm.clone.no_clone"), true);
            }
            return;
        }
        Vec3 look = caster.getLookAngle();
        ShadowClone pick = clones.stream().max(java.util.Comparator.comparingDouble(
                c -> look.dot(c.position().subtract(caster.position()).normalize()) - c.distanceTo(caster) * 0.01)).orElseThrow();
        Vec3 mine = caster.position();
        Vec3 theirs = pick.position();
        float yaw = caster.getYRot();
        caster.teleportTo(theirs.x, theirs.y, theirs.z);
        caster.fallDistance = 0;
        pick.moveTo(mine.x, mine.y, mine.z, yaw, 0f);
        for (Vec3 at : new Vec3[] {mine, theirs}) {
            Arts.show(InkKind.PUFF, InkLook.STEAM, at.add(0, 0.9, 0)).size(1.1).life(24).send(level);
        }
        level.playSound(null, caster.blockPosition(), SoundEvents.CHICKEN_EGG, SoundSource.PLAYERS, 1f, 0.8f);
    }

    // ---------------------------------------------------------------- ticking

    /** Every server tick, for every living entity. */
    public static void tick(LivingEntity entity) {
        Dome dome = DOMES.get(entity);
        if (dome != null) {
            if (entity.level().getGameTime() > dome.until() || !entity.isAlive()) {
                DOMES.remove(entity);
            } else {
                tickDome(entity, dome);
            }
        }
        Grind grind = GRINDS.get(entity);
        if (grind != null) {
            tickGrind(entity, grind);
        }
        Bind bind = BINDS.get(entity);
        if (bind != null && entity.level().getGameTime() - bind.lastTick > 3) {
            BINDS.remove(entity);
        }
    }

    private static void tickDome(LivingEntity caster, Dome dome) {
        long left = dome.until() - caster.level().getGameTime();
        Vfx.Palette palette = Vfx.palette(com.noirm.clan.Nature.WATER);
        if (left % 2 == 0 && left > 4) { // a wall of water shot up round the caster, turning
            float r = dome.radius();
            Arts.show(InkKind.WHIRL, InkLook.WATER, Vec3.ZERO).size(r * 0.8 + 0.9).wide(r).power(-1).life(5).on(caster).key(caster, 13).send(caster.level());
            Arts.show(InkKind.FLAME_RING, InkLook.WATER, Vec3.ZERO).size(r * 1.04).power(0.55 + r * 0.12).life(5).on(caster).key(caster, 14).send(caster.level());
        }
        if (left % 9 == 0) {
            Arts.sound((ServerLevel) caster.level(), caster.position(), com.noirm.sound.NoirmSounds.WATER_SURGE.get(), 0.7f, 1.1f);
        }
        for (Projectile projectile : caster.level().getEntitiesOfClass(Projectile.class, caster.getBoundingBox().inflate(dome.radius() + 1),
                p -> p.getOwner() != caster && p.distanceTo(caster) <= dome.radius() + 1)) {
            Vfx.hit(caster.level(), projectile.position(), palette, false);
            projectile.discard();
        }
    }

    private static void tickGrind(LivingEntity caster, Grind grind) {
        LivingEntity target = grind.target;
        if (!target.isAlive() || caster.distanceTo(target) > 5) {
            GRINDS.remove(caster);
            return;
        }
        Vec3 contact = target.position().add(0, target.getBbHeight() * 0.55, 0);
        Vfx.Palette palette = grind.palette;
        if (grind.ticks > 0) {
            grind.ticks--;
            target.invulnerableTime = 0;
            JutsuEffects.hit(caster, target, grind.damagePerTick, 0, 4, 0, Vec3.ZERO);
            CombatSystem.stun(target, 6);
            // The sphere holds them in place while it grinds.
            target.setDeltaMovement(Vec3.ZERO);
            target.hurtMarked = true;
            Vec3 way = contact.subtract(Arts.hands(caster));
            Vec3 ball = target.position().add(0, target.getBbHeight() * 0.55, 0).subtract(way.normalize().scale(target.getBbWidth() * 0.5));
            Arts.show(InkKind.RASENGAN, InkLook.of(palette), ball).size(0.26 + 0.09 * grind.radius).life(4).key(caster, 9).send(caster.level());
            Arts.show(InkKind.CORKSCREW, InkLook.of(palette), contact.add(way.normalize().scale(0.9))).along(way).size(0.5 + 0.12 * grind.radius).wide(1.4).life(4).key(caster, 8).send(caster.level());
            target.setYRot(target.getYRot() + 50); // it turns them with it
            target.yBodyRot = target.getYRot();
            return;
        }
        // The spiral blast: the rest of the damage, a big throw, a crater.
        GRINDS.remove(caster);
        Vec3 dir = target.position().subtract(caster.position());
        Vec3 flat = new Vec3(dir.x, 0, dir.z).lengthSqr() < 1e-4 ? caster.getViewVector(1f) : new Vec3(dir.x, 0, dir.z).normalize();
        target.invulnerableTime = 0;
        JutsuEffects.hit(caster, target, grind.damagePerTick * 6f, 0, 30 * grind.power, 0, Vec3.ZERO);
        target.setDeltaMovement(flat.scale(grind.knockback).add(0, 0.35, 0));
        target.hurtMarked = true;
        if (caster.level() instanceof ServerLevel level) {
            burst(level, contact, flat, InkLook.of(palette), grind.radius);
            whirled(level, caster, target, InkLook.of(palette), flat, grind);
            Destruction.crater(level, target.position(), grind.radius, grind.power);
            Destruction.shatterFragile(level, BlockPos.containing(contact), 2);
            level.playSound(null, target.blockPosition(), com.noirm.sound.NoirmSounds.EXPLOSION_BOOM.get(), SoundSource.PLAYERS, 1f, 1.18f);
        }
    }

    /** Thrown off spinning, wound in the ball's chakra; whoever they are thrown into takes a share. */
    private static void whirled(ServerLevel level, LivingEntity caster, LivingEntity target, InkLook look, Vec3 way, Grind grind) {
        java.util.Set<LivingEntity> met = new java.util.HashSet<>();
        Arts.goesOn(caster, t -> {
            Vec3 go = target.getDeltaMovement();
            if (t > 14 || t > 3 && go.horizontalDistance() < 0.12) {
                return true;
            }
            target.setYRot(target.getYRot() + 65);
            target.yBodyRot = target.getYRot();
            Arts.show(InkKind.CORKSCREW, look, new Vec3(0, target.getBbHeight() * 0.5, 0)).along(way).on(target).size(0.75 * (1 - t / 22.0)).wide(2.2).life(4).key(target, 18).send(level);
            for (LivingEntity e : Arts.near(caster, Arts.chest(target), 1.1)) {
                if (e != target && met.add(e)) {
                    JutsuEffects.hit(caster, e, grind.damagePerTick * 3, 0.8f, 15, 0, way);
                }
            }
            return false;
        });
    }

    public static boolean hasDome(LivingEntity entity) {
        Dome dome = DOMES.get(entity);
        return dome != null && entity.level().getGameTime() <= dome.until();
    }

    /** Is {@code caster} mid-Rasengan? */
    public static boolean isGrinding(LivingEntity caster) {
        return GRINDS.containsKey(caster);
    }
}
