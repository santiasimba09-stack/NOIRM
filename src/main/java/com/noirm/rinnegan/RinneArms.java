package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.world.Destruction;
import com.noirm.world.Land;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Warriors (docs/WAVE_RINNEGAN.md): four more arms, skin outside and metal inside, each with a will of its own. They throw your blow
 * again a moment after you, catch what comes from behind, carry you up a wall and out of a fall, and all four together are a cannon.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneArms implements PathArt {
    /** Upper right (eager), upper left (careful), lower right (heavy), lower left (curious). */
    public static final int EAGER = 0, CAREFUL = 1, HEAVY = 2, CURIOUS = 3, ARMS = 4;
    /** Ten hearts each. */
    public static final float LIFE = 20f;
    /** What it takes to open them, and how long two broken ones keep all of them shut (ticks). */
    private static final float OPENS = 40f;
    public static final int BROKEN = 1200;
    /** Who strikes after you, how many ticks later, and with how much of your blow. */
    private static final int[] AFTER = {EAGER, CURIOUS, HEAVY, CAREFUL};
    private static final int[] LATER = {3, 6, 9, 12};
    private static final float[] SHARE = {0.30f, 0.30f, 0.50f, 0.35f};
    /** How often the careful one catches a blow from behind (ticks): new, and when the path is mastered. */
    private static final int CATCH = 100, CATCH_MASTERED = 40;
    /** The share of every wound the arms take instead of you. */
    private static final float SHIELDS = 0.35f;
    /** The cannon: held up to here it is four small missiles, from here a shot that grows, and after three seconds the beam. */
    public static final int VOLLEY = 10, FULL = 60;
    public static final int BEAM = 52;
    /** How far the beam runs in a tick, and how far it can be turned (degrees). */
    public static final float RUNS = 13f, TURNS = 2.4f;
    private static final int SHOT_REST = 30, BEAM_REST = 260;

    /** Whose arms are out, as the client was told (for climbing, which both sides must agree on). */
    public static final Set<Integer> CLIENT_OUT = new HashSet<>();
    private static final Map<LivingEntity, Arms> ALL = Rinnegan.bodies();
    private static boolean echoing;

    private static final class Arms {
        boolean out;
        final float[] life = {LIFE, LIFE, LIFE, LIFE};
        final long[] back = new long[ARMS];
        long shutUntil, caught = -1000, struck = -1000, hurt = -1000;
        ItemStack[] holds = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
        int beam;
        Vec3 aim = Vec3.ZERO;
        float power;

        boolean whole(int arm) {
            return life[arm] > 0f;
        }
    }

    RinneArms() {}

    private static Arms of(LivingEntity body) {
        return ALL.computeIfAbsent(body, b -> new Arms());
    }

    /** Has {@code body} its other arms out? */
    public static boolean out(LivingEntity body) {
        if (body.level().isClientSide()) {
            return CLIENT_OUT.contains(body.getId());
        }
        Arms arms = ALL.isEmpty() ? null : ALL.get(body);
        return arms != null && arms.out;
    }

    /** What is left of one of them, 0 to {@link #LIFE}. */
    public static float life(LivingEntity body, int arm) {
        Arms arms = ALL.get(body);
        return arms == null ? LIFE : arms.life[arm];
    }

    // ---------------------------------------------------------------- the two keys

    @Override
    public boolean answers(ServerPlayer player, int which) {
        return which == 0;
    }

    @Override
    public boolean press(ServerPlayer player, ShinobiData data, int which) {
        if (which == 0) {
            if (out(player)) {
                fold(player);
            } else {
                unfold(player, data);
            }
            return false;
        }
        if (of(player).beam > 0 || !out(player) && !unfold(player, data)) {
            return false;
        }
        RinneArts.pose(player, "cannon", FULL + 60);
        move(player, -1, Move.AIM, player, player.getEyePosition());
        return true;
    }

    /** They come out of the back. False: they are broken, or there isn't enough chakra. */
    public static boolean unfold(LivingEntity body, ShinobiData data) {
        Arms arms = of(body);
        long now = body.level().getGameTime();
        if (now < arms.shutUntil) {
            if (body instanceof ServerPlayer player) {
                Rinnegan.tell(player, "message.noirm.rinnegan.arms_broken", Mth.ceil((arms.shutUntil - now) / 20f));
            }
            return false;
        }
        if (data != null && !data.tryConsumeChakra(OPENS)) {
            Rinnegan.tell((ServerPlayer) body, "message.noirm.jutsu.no_chakra");
            return false;
        }
        arms.out = true;
        arms.holds = body instanceof Player player ? weapons(player) : arms.holds;
        RinneArts.sound((ServerLevel) body.level(), body.position(), NoirmSounds.RINNE_ARMS_OUT.get(), 1.4f, 1f);
        show(body);
        return true;
    }

    public static void fold(LivingEntity body) {
        Arms arms = of(body);
        if (!arms.out) {
            return;
        }
        arms.out = false;
        arms.beam = 0;
        RinneArts.sound((ServerLevel) body.level(), body.position(), NoirmSounds.RINNE_ARMS_IN.get(), 1.2f, 1f);
        show(body);
    }

    @Override
    public boolean firm(int which, int ticks) {
        return which == 1;
    }

    @Override
    public boolean hold(ServerPlayer player, ShinobiData data, int which, int ticks) {
        if (!out(player)) {
            return false;
        }
        if (ticks == VOLLEY) {
            RinneArts.sound(player.serverLevel(), player.position(), NoirmSounds.RINNE_CANNON_CHARGE.get(), 1.6f, 1f);
        }
        int full = full(player);
        if (ticks % 5 == 0 && ticks <= full && !data.tryConsumeChakra(6f)) {
            return false;
        }
        if (ticks == full) {
            Rinnegan.ripple(player.serverLevel(), player.getEyePosition().add(player.getLookAngle().scale(1.6)), 7f, 0.3f, 12, 0.8f, 0.9f, RinnePath.ASURA.color(), 0);
        }
        return ticks < full + 40;
    }

    @Override
    public void drop(ServerPlayer player, int which) {
        move(player, -1, Move.REST, player, player.position());
    }

    @Override
    public void release(ServerPlayer player, ShinobiData data, int which, int ticks) {
        float power = Rinnegan.power(player);
        if (ticks < VOLLEY) {
            volley(player, power);
            RinneArts.pose(player, "volley", 14);
            RinneArts.spent(player, data, RinnePath.ASURA, 1, SHOT_REST, 1);
        } else if (ticks < full(player)) {
            shot(player, power, (ticks - VOLLEY) / (float) (full(player) - VOLLEY));
            RinneArts.pose(player, "volley", 14);
            RinneArts.spent(player, data, RinnePath.ASURA, 1, SHOT_REST + ticks, 2);
        } else {
            beam(player, power);
            RinneArts.spent(player, data, RinnePath.ASURA, 1, BEAM_REST, 5);
        }
    }

    // ---------------------------------------------------------------- the cannon

    /** Four forearms open and four small missiles leave them; each finds its own way to whoever is looked at. */
    public static void volley(LivingEntity shooter, float power) {
        ServerLevel level = (ServerLevel) shooter.level();
        LivingEntity target = aimed(shooter, 48);
        Vec3 look = shooter.getLookAngle(), eye = shooter.getEyePosition();
        HitResult wall = level.clip(new ClipContext(eye, eye.add(look.scale(48)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        int flight = Mth.clamp((int) ((target != null ? target.distanceTo(shooter) : wall.getLocation().distanceTo(eye)) / 1.5), 8, 32);
        move(shooter, -1, Move.VOLLEY, target == null ? shooter : target, wall.getLocation());
        RinneArts.sound(level, eye, NoirmSounds.RINNE_CANNON_SHOT.get(), 0.7f, 1.7f);
        Vec3 land = wall.getLocation();
        for (int i = 0; i < ARMS; i++) {
            RinneClock.later(level, flight + i * 2, () -> {
                Vec3 at = target != null && target.isAlive() && target.level() == level ? target.position().add(0, target.getBbHeight() * 0.5, 0) : land;
                blast(shooter, level, at, 1.6f, 5f * power, 0f, target);
            });
        }
    }

    /** One heavy shot out of all four barrels; {@code full}: 0 just begun, 1 almost the beam. */
    public static void shot(LivingEntity shooter, float power, float full) {
        ServerLevel level = (ServerLevel) shooter.level();
        Vec3 look = shooter.getLookAngle(), from = shooter.getEyePosition().add(look.scale(1.2)), to = from.add(look.scale(96));
        BlockHitResult wall = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        Vec3 end = wall.getType() == HitResult.Type.MISS ? to : wall.getLocation();
        EntityHitResult body = ProjectileUtil.getEntityHitResult(level, shooter, from, end, new AABB(from, end).inflate(1.5),
                e -> e instanceof LivingEntity && e.isPickable() && e != shooter && !Kin.with(shooter, e), 0.6f);
        Vec3 at = body != null ? body.getEntity().getBoundingBox().getCenter() : end;
        move(shooter, Math.round(full * 100), Move.SHOT, shooter, at);
        RinneArts.sound(level, from, NoirmSounds.RINNE_CANNON_SHOT.get(), 1.4f + full, 1.15f - 0.25f * full);
        if (firm(shooter)) {
            heels(level, shooter, look, 10 + Math.round(20 * full));
        } else {
            shooter.push(-look.x * (0.25 + 0.5 * full), 0.08, -look.z * (0.25 + 0.5 * full));
            shooter.hurtMarked = true;
        }
        RinneClock.later(level, 1 + (int) (from.distanceTo(at) / 5), () -> blast(shooter, level, at, 2.6f + 3.4f * full, (16f + 26f * full) * power, 2f + 3.5f * full, null));
    }

    private static void blast(LivingEntity shooter, ServerLevel level, Vec3 at, float reach, float damage, float crater, LivingEntity sure) {
        for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, reach * 2, reach * 2, reach * 2), b -> b.isAlive() && b != shooter && !Kin.with(shooter, b))) {
            double far = Math.max(0, body.getBoundingBox().getCenter().distanceTo(at) - body.getBbWidth() / 2);
            if (far > reach && body != sure) {
                continue;
            }
            body.invulnerableTime = 0;
            CombatSystem.techniqueHurt(body, level.damageSources().indirectMagic(shooter, shooter), damage * (float) (1 - 0.5 * Math.min(1, far / reach)));
            Vec3 push = body.position().subtract(at).add(0, 0.4, 0).normalize().scale(0.35 + 0.10 * crater);
            body.push(push.x, push.y * 0.7, push.z);
            body.hurtMarked = true;
        }
        Vfx.explosion(level, at, PALETTE, reach);
        RinneArts.sound(level, at, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE, 1f + 0.4f * crater, crater > 0 ? 0.8f : 1.5f);
        if (crater > 0) {
            Vfx.quake(level, at, 0.12f * crater, 40);
            List<BlockPos> gone = new ArrayList<>();
            for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(at.add(-crater, -crater, -crater)), BlockPos.containing(at.add(crater, crater, crater)))) {
                double far = Vec3.atCenterOf(pos).distanceTo(at);
                if (far < crater * (0.82 + 0.18 * Math.abs(Mth.sin(pos.getX() * 7.3f + pos.getZ() * 3.1f + pos.getY())))) {
                    BlockPos p = pos.immutable();
                    if (Destruction.uproot(level, p, 2f)) {
                        gone.add(p);
                    }
                }
            }
            Destruction.settle(level, gone);
        }
    }

    static final Vfx.Palette PALETTE = new Vfx.Palette(0xFFFFFF, 0xFFB46A, 0x5A2A18, 0xFF7A3C);

    /** Everything they have, for two and a half seconds: a line through whatever stands there, hill or house. */
    public static void beam(LivingEntity shooter, float power) {
        Arms arms = of(shooter);
        arms.beam = BEAM;
        arms.aim = shooter.getLookAngle();
        arms.power = power;
        ServerLevel level = (ServerLevel) shooter.level();
        move(shooter, Math.round(width(shooter) * 10), Move.BEAM, shooter, shooter.getEyePosition());
        RinneArts.pose(shooter, "beam", BEAM + 8);
        RinneArts.sound(level, shooter.position(), NoirmSounds.RINNE_CANNON_BEAM.get(), 4f, 1f);
        Rinnegan.ripple(level, shooter.getEyePosition().add(arms.aim.scale(1.5)), 0.3f, 14f, 14, 1f, 1.1f, RinnePath.ASURA.color(), 0);
    }

    /** Is {@code body}'s beam running? */
    static boolean beams(LivingEntity body) {
        Arms arms = ALL.isEmpty() ? null : ALL.get(body);
        return arms != null && arms.beam > 0;
    }

    /** Crouching on solid ground: what their arms throw doesn't throw them. */
    static boolean firm(LivingEntity shooter) {
        return shooter.isShiftKeyDown() && shooter.onGround();
    }

    /** The ground takes it instead: it breaks up behind their heels. */
    private static void heels(ServerLevel level, LivingEntity shooter, Vec3 dir, int many) {
        BlockState ground = level.getBlockState(shooter.getOnPos());
        if (ground.isAir()) {
            return;
        }
        Vec3 back = new Vec3(-dir.x, 0, -dir.z);
        back = back.lengthSqr() < 0.01 ? Vec3.ZERO : back.normalize();
        for (int i = 0; i < many; i++) { // (count 0: the three numbers are a way, not a spread)
            double side = (level.random.nextDouble() - 0.5) * 1.1;
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, ground), shooter.getX() + back.x * 0.35 - back.z * side,
                    shooter.getY() + 0.08, shooter.getZ() + back.z * 0.35 + back.x * side, 0, back.x * 0.5, 0.35 + level.random.nextDouble() * 0.3, back.z * 0.5, 0.6);
        }
    }

    /** It is knocked out of their hands. */
    static void cease(LivingEntity body) {
        of(body).beam = 0;
        move(body, -1, Move.REST, body, body.position());
    }

    /** How wide it burns (blocks from its middle). */
    private static float width(LivingEntity shooter) {
        RinneData rinne = shooter instanceof Player player ? Rinnegan.data(player) : null;
        return 1.5f + (rinne == null ? 0.4f : 1.3f * Rinnegan.grown(rinne, RinnePath.ASURA));
    }

    /** The direction the beam has turned to after another tick of looking at {@code look}. */
    public static Vec3 turned(Vec3 aim, Vec3 look, float ticks) {
        double off = Math.acos(Mth.clamp(aim.dot(look), -1, 1));
        double may = Math.toRadians(TURNS) * ticks;
        return off <= may ? look : aim.lerp(look, may / off).normalize();
    }

    private static void burns(LivingEntity shooter, Arms arms) {
        ServerLevel level = (ServerLevel) shooter.level();
        int age = BEAM - arms.beam;
        arms.beam--;
        arms.aim = turned(arms.aim, shooter.getLookAngle(), 1);
        float wide = width(shooter), reach = Math.min(110f, (age + 1) * RUNS);
        Vec3 from = shooter.getEyePosition().add(0, -0.15, 0), dir = arms.aim, to = from.add(dir.scale(reach));
        shooter.fallDistance = 0;
        Vec3 motion = shooter.getDeltaMovement();
        if (firm(shooter)) { // low, with the heels in the ground: it doesn't move them a hand's breadth
            shooter.setDeltaMovement(0, Math.min(motion.y, 0), 0);
            if (age % 2 == 0) {
                heels(level, shooter, dir, 7);
            }
        } else {
            shooter.setDeltaMovement(motion.x * 0.6 - dir.x * 0.055, Math.max(motion.y, -dir.y * 0.05), motion.z * 0.6 - dir.z * 0.055);
        }
        shooter.hurtMarked = true;
        cut(level, from.add(dir.scale(2.2 + wide)), dir, reach - 2.2f - wide, wide);
        if (age % 4 == 0) {
            for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(wide + 1), b -> b.isAlive() && b != shooter && !Kin.with(shooter, b))) {
                Vec3 middle = body.getBoundingBox().getCenter();
                double along = Mth.clamp(middle.subtract(from).dot(dir), 0, reach);
                if (from.add(dir.scale(along)).distanceTo(middle) < wide + body.getBbWidth() / 2 + 0.3) {
                    body.invulnerableTime = 0;
                    CombatSystem.techniqueHurt(body, level.damageSources().indirectMagic(shooter, shooter), 9f * arms.power);
                    body.setSecondsOnFire(4);
                    body.push(dir.x * 0.7, 0.12 + dir.y * 0.4, dir.z * 0.7);
                    body.hurtMarked = true;
                }
            }
        }
        if (arms.beam == 0) {
            move(shooter, -1, Move.REST, shooter, shooter.position());
        }
    }

    /** What the beam takes out of the land: a round way through it, with a hot edge. */
    private static void cut(ServerLevel level, Vec3 from, Vec3 dir, float reach, float wide) {
        int r = Mth.ceil(wide) + 1;
        List<BlockPos> gone = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Vec3 side = Math.abs(dir.y) > 0.9 ? dir.cross(new Vec3(1, 0, 0)).normalize() : dir.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(dir);
        for (float along = 0; along < reach; along += 0.8f) {
            Vec3 middle = from.add(dir.scale(along));
            if (!Land.ready(level, pos.set(middle.x, middle.y, middle.z))) {
                break;
            }
            for (int a = -r; a <= r; a++) {
                for (int b = -r; b <= r; b++) {
                    double far = Math.sqrt(a * a + b * b);
                    if (far > wide + 1) {
                        continue;
                    }
                    pos.set(middle.x + side.x * a + up.x * b, middle.y + side.y * a + up.y * b, middle.z + side.z * a + up.z * b);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir()) {
                        continue;
                    }
                    if (far <= wide) {
                        BlockPos p = pos.immutable();
                        if (Destruction.uproot(level, p, 3f)) {
                            gone.add(p);
                        }
                    } else if (state.isSolidRender(level, pos) && level.random.nextInt(9) == 0 && !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0
                            && Destruction.scars(level) && Destruction.enabled(level)) {
                        level.setBlock(pos, Blocks.MAGMA_BLOCK.defaultBlockState(), 2); // its walls stay hot for good
                    }
                }
            }
            if (gone.size() > 1400) {
                break; // the rest of it next tick
            }
        }
        Destruction.settle(level, gone);
    }

    /** Whoever stands closest to the line of sight. */
    static LivingEntity aimed(LivingEntity shooter, double reach) {
        Vec3 eye = shooter.getEyePosition(), look = shooter.getLookAngle();
        LivingEntity best = null;
        double least = 0.965;
        for (LivingEntity body : shooter.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, eye.add(look.scale(reach))).inflate(8),
                b -> b != shooter && b.isAlive() && b.isPickable() && !Kin.with(shooter, b))) {
            Vec3 to = body.getBoundingBox().getCenter().subtract(eye);
            double on = to.normalize().dot(look);
            if (on > least && to.lengthSqr() < reach * reach && shooter.hasLineOfSight(body)) {
                least = on;
                best = body;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- they fight beside you

    /** A blow of yours has landed: the others throw it again, one after another. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void echo(LivingDamageEvent event) {
        if (echoing || !(event.getSource().getDirectEntity() instanceof LivingEntity body) || body.level().isClientSide() || !out(body)
                || !(event.getSource().is(DamageTypes.PLAYER_ATTACK) || event.getSource().is(DamageTypes.MOB_ATTACK))) {
            return;
        }
        Arms arms = of(body);
        ServerLevel level = (ServerLevel) body.level();
        long now = level.getGameTime();
        if (now - arms.struck < 7 || arms.beam > 0) {
            return;
        }
        arms.struck = now;
        float grown = grown(body), blow = event.getAmount();
        LivingEntity target = event.getEntity();
        for (int i = 0; i < ARMS; i++) {
            int arm = AFTER[i];
            if (!arms.whole(arm) || i == 3 && !RinneMastery.has(body, RinnePath.ASURA, 2)) { // the careful one only joins in when it has learned to trust you
                continue;
            }
            float damage = Math.max(blow * SHARE[i], bite(arms.holds[arm]) * 0.5f) * (1f + 0.6f * grown);
            LivingEntity[] at = {target};
            int later = LATER[i];
            RinneClock.later(level, later - 3 + 1, () -> { // it draws back first
                at[0] = target.isAlive() ? target : another(body);
                if (at[0] != null && body.isAlive() && of(body).out) {
                    move(body, arm, Move.STRIKE, at[0], at[0].getBoundingBox().getCenter());
                }
            });
            RinneClock.later(level, later + 1, () -> lands(body, at[0], arm, damage));
            if (RinneMastery.has(body, RinnePath.ASURA, 5)) { // the last ring: every arm comes back a second time
                RinneClock.later(level, later + 9, () -> {
                    if (at[0] != null && body.isAlive() && of(body).out) {
                        move(body, arm, Move.STRIKE, at[0], at[0].getBoundingBox().getCenter());
                    }
                });
                RinneClock.later(level, later + 11, () -> lands(body, at[0], arm, damage * 0.7f));
            }
        }
    }

    private static void lands(LivingEntity body, LivingEntity target, int arm, float damage) {
        if (target == null || !target.isAlive() || !body.isAlive() || !of(body).out || target.level() != body.level() || target.distanceTo(body) > 6.5f + target.getBbWidth()) {
            return;
        }
        ServerLevel level = (ServerLevel) body.level();
        echoing = true;
        try {
            target.invulnerableTime = 0;
            // technique: a metal arm strikes, not the hand a guard could answer
            CombatSystem.techniqueHurt(target, body instanceof Player player ? level.damageSources().playerAttack(player) : level.damageSources().mobAttack(body), damage);
        } finally {
            echoing = false;
        }
        Vec3 away = target.position().subtract(body.position()).normalize().scale(arm == HEAVY ? 0.35 : 0.08);
        target.push(away.x, arm == HEAVY ? 0.14 : 0.02, away.z);
        target.hurtMarked = true;
        Vec3 at = target.getBoundingBox().getCenter();
        RinneArts.sound(level, at, NoirmSounds.RINNE_ARM_HIT.get(), arm == HEAVY ? 1.1f : 0.8f, arm == HEAVY ? 0.75f : 1.05f);
        Vfx.hit(level, at.add(level.random.nextGaussian() * 0.2, level.random.nextGaussian() * 0.3, level.random.nextGaussian() * 0.2), Vfx.HIT, arm == HEAVY);
    }

    /** The first one is down: whoever else means them harm. */
    private static LivingEntity another(LivingEntity body) {
        return body.level().getEntitiesOfClass(LivingEntity.class, body.getBoundingBox().inflate(5), b -> b != body && b.isAlive() && !Kin.with(body, b)
                && (b instanceof Mob mob && mob.getTarget() == body || b.getLastHurtMob() == body)).stream().min(java.util.Comparator.comparingDouble(b -> b.distanceToSqr(body))).orElse(null);
    }

    private static float bite(ItemStack weapon) {
        return weapon.isEmpty() ? 0f : (float) weapon.getAttributeModifiers(net.minecraft.world.entity.EquipmentSlot.MAINHAND).get(Attributes.ATTACK_DAMAGE).stream()
                .filter(m -> m.getOperation() == AttributeModifier.Operation.ADDITION).mapToDouble(AttributeModifier::getAmount).sum();
    }

    /** The best blades in the bag that no hand holds yet, one for each arm. */
    private static ItemStack[] weapons(Player player) {
        ItemStack[] four = new ItemStack[ARMS];
        Arrays.fill(four, ItemStack.EMPTY);
        List<ItemStack> have = new ArrayList<>();
        for (ItemStack stack : player.getInventory().items) {
            if (!stack.isEmpty() && stack != player.getMainHandItem() && bite(stack) >= 2f) {
                have.add(stack);
            }
        }
        have.sort(java.util.Comparator.comparingDouble(s -> -bite(s)));
        int[] order = {EAGER, HEAVY, CAREFUL, CURIOUS};
        for (int i = 0; i < ARMS && i < have.size(); i++) {
            four[order[i]] = have.get(i).copyWithCount(1);
        }
        return four;
    }

    /** A blow from behind: the careful one was watching. True if it never lands. */
    public static boolean catches(LivingEntity body, Entity attacker) {
        if (attacker == null || attacker == body || body.level().isClientSide() || !out(body)) {
            return false;
        }
        Arms arms = of(body);
        long now = body.level().getGameTime();
        int arm = arms.whole(CAREFUL) ? CAREFUL : arms.whole(EAGER) ? EAGER : -1;
        if (arm < 0 || now - arms.caught < Mth.lerp(grown(body), CATCH, CATCH_MASTERED)) {
            return false;
        }
        Vec3 to = attacker.position().subtract(body.position()).multiply(1, 0, 1).normalize();
        if (to.dot(Vec3.directionFromRotation(0, body.getYHeadRot())) > -0.15) {
            return false;
        }
        arms.caught = now;
        RinneDeed.did(body, RinneDeed.CAUGHT, 1);
        ServerLevel level = (ServerLevel) body.level();
        Vec3 at = body.position().add(0, body.getBbHeight() * 0.7, 0).add(to.scale(0.95));
        move(body, arm, Move.CATCH, attacker, at);
        RinneArts.sound(level, at, NoirmSounds.RINNE_ARM_CATCH.get(), 1.2f, 1f);
        Vfx.burst(level, Vfx.spark(0xFFD9A0, 0.10f, 9), at, 14, 0.1, 0.35);
        wound(body, arms, arm, 2f);
        if (attacker instanceof LivingEntity foe && foe.distanceTo(body) < 4.5f) {
            CombatSystem.stun(foe, 12);
        }
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void fromBehind(LivingAttackEvent event) {
        DamageSource source = event.getSource();
        if (source.getDirectEntity() != null && !source.is(DamageTypeTags.BYPASSES_SHIELD) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && event.getEntity().invulnerableTime <= 10 && catches(event.getEntity(), source.getDirectEntity())) {
            event.setCanceled(true);
        }
    }

    /** They take part of what would have been yours; fire eats at them, and an axe counts double. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void share(LivingDamageEvent event) {
        LivingEntity body = event.getEntity();
        if (body.level().isClientSide() || !out(body) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || event.getSource().is(DamageTypes.STARVE)
                || event.getSource().is(DamageTypes.DROWN)) {
            return;
        }
        Arms arms = of(body);
        List<Integer> whole = new ArrayList<>();
        for (int i = 0; i < ARMS; i++) {
            if (arms.whole(i)) {
                whole.add(i);
            }
        }
        if (whole.isEmpty()) {
            return;
        }
        boolean doubles = event.getSource().is(DamageTypeTags.IS_FIRE) || event.getSource().getEntity() instanceof LivingEntity foe && foe.getMainHandItem().getItem() instanceof AxeItem;
        float takes = event.getAmount() * SHIELDS;
        event.setAmount(event.getAmount() - takes);
        wound(body, arms, whole.get(body.getRandom().nextInt(whole.size())), takes * (doubles ? 2f : 1f));
    }

    private static void wound(LivingEntity body, Arms arms, int arm, float much) {
        ServerLevel level = (ServerLevel) body.level();
        long now = level.getGameTime();
        arms.hurt = now;
        arms.life[arm] = Math.max(0f, arms.life[arm] - much);
        if (arms.life[arm] <= 0f) {
            arms.back[arm] = now + broken(body);
            move(body, arm, Move.BREAK, body, body.position());
            RinneArts.sound(level, body.position(), NoirmSounds.RINNE_ARM_BREAK.get(), 1.4f, 1f);
            int gone = 0;
            for (int i = 0; i < ARMS; i++) {
                gone += arms.whole(i) ? 0 : 1;
            }
            if (gone >= 2) {
                arms.shutUntil = now + broken(body);
                fold(body);
                if (body instanceof ServerPlayer player) {
                    Rinnegan.tell(player, "message.noirm.rinnegan.arms_broken", broken(body) / 20);
                }
                return;
            }
        }
        show(body);
    }

    /** Ticks until a lost arm is there again, and until the cannon is full: with the third and the fourth ring, half. */
    private static int broken(LivingEntity body) {
        return RinneMastery.has(body, RinnePath.ASURA, 3) ? BROKEN / 2 : BROKEN;
    }

    public static int full(int rings) {
        return rings >= 4 ? FULL / 2 : FULL;
    }

    private static int full(ServerPlayer player) {
        return RinneMastery.has(player, RinnePath.ASURA, 4) ? FULL / 2 : FULL;
    }

    private static float grown(LivingEntity body) {
        RinneData rinne = body instanceof Player player ? Rinnegan.data(player) : null;
        return rinne == null ? 0.4f : Rinnegan.grown(rinne, RinnePath.ASURA);
    }

    // ---------------------------------------------------------------- walls and falls

    /** Do the arms hold {@code body} on a wall right now? (Both sides ask: {@code mixin/LivingEntityClimbMixin}.) */
    public static boolean climbs(LivingEntity body) {
        if (!(body instanceof Player player) || player.isSpectator() || player.getAbilities().flying || !out(player)) {
            return false;
        }
        return player.horizontalCollision || !player.onGround() && wall(player);
    }

    /** Is there a wall in front of them that hands could hold? */
    private static boolean wall(Player player) {
        Direction ahead = Direction.fromYRot(player.getYRot());
        BlockPos at = BlockPos.containing(player.getX() + ahead.getStepX() * 0.55, player.getY() + 0.3, player.getZ() + ahead.getStepZ() * 0.55);
        return !at.equals(player.blockPosition()) && (!player.level().getBlockState(at).getCollisionShape(player.level(), at).isEmpty()
                || !player.level().getBlockState(at.above()).getCollisionShape(player.level(), at.above()).isEmpty());
    }

    /** Four hands and two feet meet the ground. */
    @SubscribeEvent
    public static void lands(LivingFallEvent event) {
        LivingEntity body = event.getEntity();
        if (body.level().isClientSide() || !out(body) || event.getDistance() < 3f) {
            return;
        }
        event.setDamageMultiplier(0f);
        if (event.getDistance() > 6f) {
            ServerLevel level = (ServerLevel) body.level();
            move(body, -1, Move.LAND, body, body.position());
            Vfx.shockwave(level, body.position(), PALETTE, Math.min(6f, 1.5f + event.getDistance() * 0.12f));
            Vfx.quake(level, body.position(), Math.min(0.6f, event.getDistance() * 0.02f), 16);
            RinneArts.sound(level, body.position(), NoirmSounds.RINNE_ARM_HIT.get(), 1.3f, 0.6f);
        }
    }

    // ---------------------------------------------------------------- every tick

    @Override
    public void tick(ServerPlayer player, ShinobiData data) {
        Arms arms = ALL.isEmpty() ? null : ALL.get(player);
        if (arms == null) {
            return;
        }
        if (arms.out && !data.eyes().isRinneOpen()) {
            fold(player);
        }
        live(player, arms);
    }

    /** What the arms do by themselves (also for whoever else wears them). */
    static void live(LivingEntity body, Arms arms) {
        long now = body.level().getGameTime();
        if (arms.beam > 0) {
            if (CombatSystem.isStaggered(body) && !(body instanceof ServerPlayer player && RinneArts.firm(player))) {
                arms.beam = 0;
                move(body, -1, Move.REST, body, body.position());
            } else {
                burns(body, arms);
            }
        }
        boolean change = false;
        for (int i = 0; i < ARMS; i++) {
            if (!arms.whole(i) && now >= arms.back[i]) {
                arms.life[i] = LIFE * 0.5f;
                change = true;
            } else if (arms.whole(i) && arms.life[i] < LIFE && now - arms.hurt > 100 && now % 20 == 0) {
                arms.life[i] = Math.min(LIFE, arms.life[i] + 1f);
                change = true;
            }
        }
        if (arms.out && now % 20 == 7 && body instanceof Player player) {
            ItemStack[] next = weapons(player);
            for (int i = 0; i < ARMS; i++) {
                change |= !ItemStack.isSameItemSameTags(next[i], arms.holds[i]);
            }
            arms.holds = next;
        }
        if (change) {
            show(body);
        }
    }

    /** For a body without a player behind it: once a tick. */
    public static void liveNow(LivingEntity body) {
        Arms arms = ALL.get(body);
        if (arms != null) {
            live(body, arms);
        }
    }

    /** Everything whole again (the command's way). */
    public static void mend(LivingEntity body) {
        Arms arms = of(body);
        Arrays.fill(arms.life, LIFE);
        arms.shutUntil = 0;
        show(body);
    }

    /** For the tests: breaks one off. */
    public static void breakOff(LivingEntity body, int arm) {
        wound(body, of(body), arm, LIFE);
    }

    @Override
    public void forget(ServerPlayer player) {
        ALL.remove(player);
    }

    // ---------------------------------------------------------------- telling

    /** What an arm does ({@link RinnePackets.ArmMove}). */
    public enum Move {
        STRIKE, CATCH, BREAK, AIM, REST, VOLLEY, SHOT, BEAM, LAND
    }

    private static void move(LivingEntity body, int arm, Move what, Entity target, Vec3 at) {
        Rinnegan.near((ServerLevel) body.level(), body.position(), what == Move.BEAM || what == Move.SHOT ? 200 : 72, new RinnePackets.ArmMove(body.getId(), arm, what.ordinal(), target.getId(), at));
    }

    private static RinnePackets.Arms packet(LivingEntity body, Arms arms) {
        int[] life = new int[ARMS];
        for (int i = 0; i < ARMS; i++) {
            life[i] = Mth.ceil(arms.life[i]);
        }
        return new RinnePackets.Arms(body.getId(), arms.out, life, List.of(arms.holds));
    }

    private static void show(LivingEntity body) {
        Rinnegan.near((ServerLevel) body.level(), body.position(), 200, packet(body, of(body)));
    }

    @SubscribeEvent
    public static void armsSeen(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer watcher && event.getTarget() instanceof LivingEntity body && !ALL.isEmpty() && ALL.containsKey(body) && out(body)) {
            NoirmNetwork.sendToPlayer(watcher, packet(body, of(body)));
        }
    }
}
