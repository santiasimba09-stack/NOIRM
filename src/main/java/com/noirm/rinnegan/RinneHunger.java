package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.jutsu.JutsuProjectile;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.senjutsu.SageMode;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The path of the Hungry (docs/WAVE_RINNEGAN.md): a mouth that is never full. Held open, it eats whatever chakra flies at it; what
 * is more than the body can hold fills it past its brim (the owner: "it over fills the chakra bar and you have to spend it fast, but
 * the jutsu casted with it is much stronger") and winds itself round the arms as rings, in the colours of what was eaten. It burns
 * away within seconds. Until then it is spent first, and whatever is cast with it comes out far stronger; or all of it goes back out
 * as one wave. Blades and fists are nothing to it.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneHunger {
    /** How far the open mouth reaches (blocks). */
    public static final float FIELD = 3.4f;
    /** Chakra a point of a jutsu's harm is worth, and how much of that harm the wave gives back. */
    public static final float WORTH = 3f, BACK = 0.6f;
    /** What it can hold beyond the body's own measure (share of it), in this many rings. */
    public static final float BEYOND = 1f;
    public static final int RINGS = 6;
    /** Ticks a brimful of it lasts, the first of them without losing any, and the last of them, in which the rings shake. */
    public static final int BURNS = 240, KEEPS = 30, BREAKS = 60;
    /** What it does to a jutsu cast with it: at the last drop, and at the brim. And for how long after (a cast takes its chakra first). */
    public static final float STRONG = 1.6f, STRONGEST = 2.2f;
    private static final int LINGERS = 10;
    /** Chakra per second: what holding it open takes, and what it drinks from somebody. */
    private static final float OPEN_COST = 5f, DRINK = 15f;
    /** The least a wave takes of your own (share of your chakra). */
    private static final float OWN = 0.1f;
    private static final double GRASP = 4;
    /** Stone per point of chakra eaten from somebody in Sage Mode. */
    private static final float STONE = 0.35f;
    private static final int PLAIN = 0x8FD0FF;
    /** How much of a blow's strength is drunk, the health that comes of each point eaten, and the ticks between two times the mouth opens by itself. */
    private static final float SOFT = 0.75f, MENDS = 0.08f;
    private static final int ITSELF = 200;

    /** What somebody has eaten. */
    private static final class Belly {
        long itself = -10000;
        boolean open;
        float hoard;
        int breaks;
        /** The game time of the last meal, and until when a jutsu still has some of it in it. */
        long fed, strong;
        float strength = 1f;
        final int[] rings = new int[RINGS];
        LivingEntity drinks;
        boolean drank;
        int told = -1;
    }

    /** A wave on its way out. */
    private static final class Wave {
        final ServerLevel level;
        final LivingEntity from;
        final Vec3 at;
        final float reach, harm;
        final Set<Integer> met = new HashSet<>();
        float far;

        Wave(ServerLevel level, LivingEntity from, Vec3 at, float reach, float harm) {
            this.level = level;
            this.from = from;
            this.at = at;
            this.reach = reach;
            this.harm = harm;
        }
    }

    private static final Map<LivingEntity, Belly> BELLIES = Rinnegan.bodies();
    private static final List<Wave> WAVES = new ArrayList<>();
    private static final float PACE = 1.3f;

    private RinneHunger() {}

    // ---------------------------------------------------------------- the keys

    /** A key goes down; false: nothing comes of it. */
    static boolean press(ServerPlayer player, ShinobiData data, int which) {
        if (which == 0 && !data.tryConsumeChakra(OPEN_COST)) {
            Rinnegan.tell(player, "message.noirm.jutsu.no_chakra");
            return false;
        }
        if (which == 0) {
            open(player, true);
        } else {
            belly(player).drank = false;
        }
        return true;
    }

    /** Every tick a key is down; false: it can't go on. */
    static boolean hold(ServerPlayer player, ShinobiData data, int which, int ticks) {
        Belly belly = belly(player);
        if (which == 0) {
            if (ticks % 200 == 1) {
                RinneArts.pose(player, "hungry", 220);
            }
            if (!RinneMastery.has(player, RinnePath.PRETA, 1)) {
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, 1, false, false, false));
            }
            return ticks % 5 != 0 || data.tryConsumeChakra(OPEN_COST / 4f);
        }
        if (ticks == RinneArts.TAP + 1) {
            belly.drinks = RinneArts.looked(player, GRASP);
            if (belly.drinks != null) {
                RinneArts.pose(player, "drink", 200);
                RinneArts.sound(player.serverLevel(), player.position(), NoirmSounds.RINNE_SWALLOW.get(), 0.8f, 0.7f);
            }
        }
        if (belly.drinks != null && ticks % 4 == 0 && !drink(player, belly.drinks)) {
            belly.drinks = null;
        }
        return ticks < 200;
    }

    /** A key comes up again. Returns the ticks it rests. */
    static int release(ServerPlayer player, ShinobiData data, int which) {
        Belly belly = belly(player);
        if (which == 0) {
            open(player, false);
            return 16;
        }
        belly.drinks = null;
        if (belly.drank) {
            return 40;
        }
        give(player, Rinnegan.power(player));
        return 60;
    }

    // ---------------------------------------------------------------- eating

    static Belly belly(LivingEntity eater) {
        return BELLIES.computeIfAbsent(eater, e -> new Belly());
    }

    /** Opens or shuts the mouth (keys, and whoever else has these eyes). */
    public static void open(LivingEntity eater, boolean open) {
        Belly belly = belly(eater);
        if (belly.open != open) {
            belly.open = open;
            if (eater.level() instanceof ServerLevel level) {
                Vec3 heart = heart(eater);
                Rinnegan.ripple(level, heart, open ? 0.5f : reach(eater), open ? reach(eater) : 0.4f, 10, 0.8f, 0.5f, RinnePath.PRETA.color(), 0);
                if (open) {
                    RinneArts.sound(level, eater.position(), NoirmSounds.RINNE_SWALLOW.get(), 0.7f, 0.62f);
                }
            }
            tell(eater, belly);
        }
    }

    public static boolean isOpen(LivingEntity eater) {
        Belly belly = BELLIES.get(eater);
        return belly != null && belly.open;
    }

    /** What is wound round the arms, in chakra. */
    public static float hoard(LivingEntity eater) {
        Belly belly = BELLIES.get(eater);
        return belly == null ? 0f : over(eater, belly);
    }

    /** A player's is spent like chakra ({@link ShinobiData#tryConsumeChakra}), so it lies where their chakra does. */
    private static float over(LivingEntity eater, Belly belly) {
        if (eater instanceof Player player) {
            RinneData rinne = Rinnegan.data(player);
            return rinne == null ? 0f : rinne.over();
        }
        return belly.hoard;
    }

    private static void setOver(LivingEntity eater, Belly belly, float much) {
        belly.hoard = Math.max(0f, much);
        if (eater instanceof Player player && Rinnegan.data(player) != null) {
            Rinnegan.data(player).setOver(belly.hoard);
        }
    }

    /** Is it about to be gone? */
    public static boolean isBreaking(LivingEntity eater) {
        Belly belly = BELLIES.get(eater);
        return belly != null && belly.breaks > 0;
    }

    /** What a jutsu {@code caster} casts now is worth, for what they have eaten: 1 with nothing of it. */
    public static float strength(LivingEntity caster) {
        Belly belly = BELLIES.isEmpty() ? null : BELLIES.get(caster);
        if (belly == null || caster.level().isClientSide()) {
            return 1f;
        }
        float over = over(caster, belly);
        if (over > 0.5f) {
            return Mth.lerp(Math.min(1f, over / (most(caster))), STRONG, STRONGEST);
        }
        return caster.level().getGameTime() < belly.strong ? belly.strength : 1f;
    }

    /** So much more than their own they can hold: the fourth ring doubles it. */
    private static float most(LivingEntity eater) {
        return measure(eater) * BEYOND * (RinneMastery.has(eater, RinnePath.PRETA, 4) ? 2f : 1f);
    }

    /** How far from their heart the mouth reaches. */
    public static float reach(LivingEntity eater) {
        return FIELD * Mth.sqrt(Math.min(2.4f, Rinnegan.power(eater))) * (RinneMastery.has(eater, RinnePath.PRETA, 2) ? 1.6f : 1f);
    }

    private static float measure(LivingEntity eater) {
        return eater instanceof Player player ? ShinobiCapability.get(player).map(ShinobiData::getMaxChakra).orElse(100f)
                : eater instanceof SparringNinja ninja ? ninja.maxChakra() : 100f;
    }

    /** {@code eater} takes in {@code much} chakra: first the body, then the rings. */
    public static void feed(LivingEntity eater, float much, int color) {
        float rest = much;
        if (eater instanceof Player player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            if (data != null) {
                float takes = Math.min(rest, data.getMaxChakra() - data.getChakra());
                data.setChakra(data.getChakra() + takes);
                rest -= takes;
            }
        } else if (eater instanceof SparringNinja ninja) {
            float takes = Math.min(rest, ninja.maxChakra() - ninja.chakra());
            ninja.setChakra(ninja.chakra() + takes);
            rest -= takes;
        }
        if (rest <= 0.01f) {
            return;
        }
        Belly belly = belly(eater);
        float most = most(eater);
        float had = over(eater, belly);
        int before = Mth.ceil(had / most * RINGS - 0.001f);
        setOver(eater, belly, Math.min(most, had + rest));
        belly.fed = eater.level().getGameTime();
        belly.breaks = 0;
        if (had <= 0f) { // past the brim
            if (eater.level() instanceof ServerLevel level) {
                level.playSound(null, eater.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, eater.getSoundSource(), 1.4f, 0.5f);
                level.playSound(null, eater.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, eater.getSoundSource(), 1.6f, 0.8f);
            }
            if (eater instanceof Player player) {
                Rinnegan.tell(player, "message.noirm.rinnegan.hungry.full");
            }
        }
        for (int i = before; i < Mth.ceil(belly.hoard / most * RINGS - 0.001f); i++) {
            belly.rings[Math.min(i, RINGS - 1)] = color;
        }
        tell(eater, belly);
    }

    /** What flies is unravelled into threads and eaten. */
    private static void swallow(LivingEntity eater, Vec3 at, float much, int color, LivingEntity whose) {
        ServerLevel level = (ServerLevel) eater.level();
        boolean sage = whose != null && SageMode.isActive(whose);
        float all = sage ? much * 2 : much;
        Rinnegan.near(level, at, 96, new RinnePackets.Swallow(eater.getId(), at, color, Math.min(1f, all / 60f)));
        RinneArts.sound(level, at, NoirmSounds.RINNE_SWALLOW.get(), 0.7f + Math.min(0.9f, all / 80f), 1.15f - Math.min(0.4f, all / 200f) + level.random.nextFloat() * 0.06f);
        if (sage && eater instanceof ServerPlayer player) { // nature's own chakra turns whoever can't balance it to stone
            ShinobiCapability.get(player).ifPresent(data -> data.senjutsu().sage().setPetrification(data.senjutsu().sage().petrification() + much * STONE));
        }
        feed(eater, all, color);
        RinneDeed.did(eater, RinneDeed.EATEN, 1);
        if (RinneMastery.has(eater, RinnePath.PRETA, 3)) { // the third ring: it mends
            eater.heal(all * MENDS);
        }
    }

    /** A mouth held open eats what comes near. */
    private static void eat(LivingEntity eater) {
        ServerLevel level = (ServerLevel) eater.level();
        Vec3 heart = heart(eater);
        float far = reach(eater);
        for (Projectile thing : level.getEntitiesOfClass(Projectile.class, new AABB(heart, heart).inflate(far + 4), p -> p.isAlive() && theirs(eater, p))) {
            float size = thing instanceof JutsuProjectile jutsu ? jutsu.size() * 0.5f : thing.getBbWidth() * 0.5f;
            Vec3 at = thing.getBoundingBox().getCenter(), goes = thing.getDeltaMovement(); // or where it will be before the next look
            double near = Math.min(at.distanceTo(heart), at.add(goes).distanceTo(heart));
            if (near > far + size) {
                continue;
            }
            float much;
            int color;
            if (thing instanceof JutsuProjectile jutsu) {
                if (jutsu.isHeld()) {
                    continue;
                }
                much = Math.max(4f, jutsu.damage() * WORTH);
                color = jutsu.palette().mid();
            } else if (thing instanceof AbstractHurtingProjectile || thing instanceof ShulkerBullet) {
                much = 18f;
                color = thing instanceof ShulkerBullet ? 0xE8E0B0 : 0xFF8A30;
            } else { // iron too: it eats anything and everything
                much = 6f;
                color = 0xC8CCD8;
            }
            thing.discard();
            swallow(eater, at, much, color, thing.getOwner() instanceof LivingEntity whose ? whose : null);
        }
        table(level, eater, heart, far);
        if (eater.tickCount % 9 == 0) {
            Rinnegan.ripple(level, heart, far, 0.4f, 15, 0.55f, 0.45f, RinnePath.PRETA.color(), 0);
        }
        if (eater.tickCount % 3 == 0 && eater.isInWater()) {
            level.sendParticles(ParticleTypes.CLOUD, eater.getX(), eater.getY() + 0.5, eater.getZ(), 2, 0.5, 0.1, 0.5, 0.02);
        }
    }

    /** And what only lies or burns there: fire, lava, whatever is loose on the ground, and in the end leaves, glass and everything else that isn't held fast. */
    private static void table(ServerLevel level, LivingEntity eater, Vec3 heart, float far) {
        if (eater.tickCount % 2 != 0) {
            return;
        }
        List<BlockPos> gone = new ArrayList<>();
        List<net.minecraft.world.level.block.state.BlockState> what = new ArrayList<>();
        for (int i = 0; i < 26; i++) {
            Vec3 off = new Vec3(level.random.nextGaussian(), level.random.nextGaussian(), level.random.nextGaussian()).normalize().scale(far * Math.cbrt(level.random.nextDouble()));
            BlockPos pos = BlockPos.containing(heart.add(off));
            net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
            boolean lava = state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA), fire = state.is(net.minecraft.tags.BlockTags.FIRE);
            if (lava || fire) {
                level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                swallow(eater, Vec3.atCenterOf(pos), lava ? 16f : 5f, 0xFF7A28, null);
                return;
            }
            if (gone.size() < 3 && !state.isAir() && com.noirm.world.Destruction.isFragile(state) && com.noirm.world.Destruction.uproot(level, pos, 1f)) {
                gone.add(pos);
                what.add(state);
            }
        }
        if (!gone.isEmpty()) {
            Rinnegan.near(level, heart, 96, RinnePackets.Blocks.to(heart, gone, what, gone.stream().map(p -> BlockPos.containing(heart)).toList()));
            feed(eater, gone.size(), 0x9AC08A);
        }
        for (net.minecraft.world.entity.item.ItemEntity item : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(heart, heart).inflate(far))) {
            item.setDeltaMovement(heart.subtract(item.position()).scale(0.25)); // (yours to pick up)
        }
    }

    /** Something without a body of its own goes off beside an open mouth: an explosion, lightning. Null: nobody there eats. */
    private static LivingEntity table(ServerLevel level, Vec3 at, double beyond) {
        for (Map.Entry<LivingEntity, Belly> one : BELLIES.entrySet()) {
            LivingEntity eater = one.getKey();
            if (one.getValue().open && eater.isAlive() && eater.level() == level && heart(eater).distanceTo(at) < reach(eater) + beyond) {
                return eater;
            }
        }
        return null;
    }

    @SubscribeEvent
    public static void eatsBlast(net.minecraftforge.event.level.ExplosionEvent.Start event) {
        if (!BELLIES.isEmpty() && event.getLevel() instanceof ServerLevel level) {
            Vec3 at = event.getExplosion().getPosition();
            LivingEntity eater = table(level, at, 5);
            if (eater != null && event.getExplosion().getIndirectSourceEntity() != eater) {
                event.setCanceled(true);
                swallow(eater, at, 70f, 0xFFB060, null);
            }
        }
    }

    @SubscribeEvent
    public static void eatsLightning(net.minecraftforge.event.entity.EntityJoinLevelEvent event) {
        if (!BELLIES.isEmpty() && event.getEntity() instanceof net.minecraft.world.entity.LightningBolt bolt && event.getLevel() instanceof ServerLevel level) {
            LivingEntity eater = table(level, bolt.position(), 14); // it comes to them
            if (eater != null) {
                event.setCanceled(true);
                swallow(eater, heart(eater).add(0, 5, 0), 90f, 0xBFE2FF, null);
                level.playSound(null, eater.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT, eater.getSoundSource(), 2f, 1.4f);
            }
        }
    }

    /** An arm strikes at them: the strength in it is chakra too. The blow turns soft, and the arm hangs. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void drinksBlow(LivingHurtEvent event) {
        LivingEntity eater = event.getEntity();
        if (BELLIES.isEmpty() || !isOpen(eater) || !(event.getSource().getDirectEntity() instanceof LivingEntity arm) || arm == eater || isChakra(event.getSource())) {
            return;
        }
        float took = event.getAmount() * SOFT;
        event.setAmount(event.getAmount() - took);
        swallow(eater, arm.getEyePosition().add(0, -0.4, 0), took * 1.5f, 0xFFD9C0, arm);
        arm.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 1, false, true, true));
        arm.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, false, false));
    }

    /** The last ring: what comes from behind opens the mouth by itself, now and then. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void opensItself(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAmount() < 2f || !isChakra(event.getSource()) || !awake(player) || isOpen(player)
                || !RinneMastery.has(player, RinnePath.PRETA, 5) || !(event.getSource().getEntity() instanceof LivingEntity)) {
            return;
        }
        Belly belly = belly(player);
        long now = player.level().getGameTime();
        if (now - belly.itself < ITSELF) {
            return;
        }
        belly.itself = now;
        open(player, true);
        RinneClock.later(player.serverLevel(), 12, () -> {
            if (!RinneArts.holds(player, RinnePath.PRETA, 0)) {
                open(player, false);
            }
        });
    }

    private static boolean theirs(LivingEntity eater, Projectile p) {
        return p.getOwner() == null || p.getOwner() != eater && !JutsuEffects.isFriendly(eater, p.getOwner());
    }

    /** Chakra that doesn't fly but is simply there: streams, waves, blasts. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void chakraStrikes(LivingAttackEvent event) {
        LivingEntity struck = event.getEntity();
        if (BELLIES.isEmpty() || struck.level().isClientSide() || event.getAmount() <= 0 || !isChakra(event.getSource())) {
            return;
        }
        LivingEntity eater = isOpen(struck) ? struck : null;
        if (eater == null) { // whoever stands beside them is under the same mouth
            for (Map.Entry<LivingEntity, Belly> one : BELLIES.entrySet()) {
                LivingEntity near = one.getKey();
                if (one.getValue().open && near.isAlive() && near.level() == struck.level() && near.distanceToSqr(struck) < reach(near) * reach(near) && JutsuEffects.isFriendly(near, struck)) {
                    eater = near;
                    break;
                }
            }
        }
        if (eater == null || !(event.getSource().getEntity() instanceof LivingEntity whose) || whose == eater || JutsuEffects.isFriendly(eater, whose)) {
            return;
        }
        event.setCanceled(true);
        Vec3 way = whose.getEyePosition().subtract(heart(eater));
        Vec3 at = event.getSource().getDirectEntity() instanceof Projectile p ? p.position() : heart(eater).add(way.normalize().scale(Math.min(reach(eater), way.length())));
        swallow(eater, at, event.getAmount() * WORTH, event.getSource().getDirectEntity() instanceof JutsuProjectile jutsu ? jutsu.palette().mid() : PLAIN, whose);
    }

    private static boolean isChakra(DamageSource source) {
        return source.is(DamageTypes.INDIRECT_MAGIC) || source.is(DamageTypes.MAGIC);
    }

    /** A hand on somebody: what is theirs comes over in threads. False when there is nothing (left) to drink. */
    public static boolean drink(LivingEntity eater, LivingEntity from) {
        if (!from.isAlive() || from.distanceTo(eater) > GRASP + 1.5 || !(eater.level() instanceof ServerLevel level)) {
            return false;
        }
        float want = DRINK / 5f * Rinnegan.power(eater), has = 0f;
        if (from instanceof ServerPlayer player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            has = data == null ? 0f : data.getChakra();
            if (data != null) {
                data.setChakra(Math.max(0f, has - want));
            }
        } else if (from instanceof SparringNinja ninja) {
            has = ninja.chakra();
            ninja.setChakra(Math.max(0f, has - want));
        }
        float takes = Math.min(want, has);
        if (takes < 0.1f) {
            if (has > 0 || from instanceof SparringNinja || from instanceof Player) { // empty: the legs go
                CombatSystem.stun(from, 40);
                from.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 1));
            }
            return false;
        }
        belly(eater).drank = true;
        from.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 8, 3, false, false, false));
        swallow(eater, heart(from), takes, PLAIN, from);
        return true;
    }

    // ---------------------------------------------------------------- giving back

    /** Everything goes out again as one wave, and at least a tenth of what is {@code eater}'s own. Returns its harm. */
    public static float give(LivingEntity eater, float power) {
        Belly belly = belly(eater);
        float own = 0f;
        if (eater instanceof Player player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            if (data != null) {
                own = data.getChakra() * OWN;
                data.setChakra(data.getChakra() - own);
            }
        } else if (eater instanceof SparringNinja ninja) {
            own = ninja.chakra() * OWN;
            ninja.setChakra(ninja.chakra() - own);
        }
        RinneArts.pose(eater, "give", 26);
        return out(eater, belly, over(eater, belly) + own, power);
    }

    private static float out(LivingEntity eater, Belly belly, float much, float power) {
        ServerLevel level = (ServerLevel) eater.level();
        Set<Integer> colors = new LinkedHashSet<>();
        for (int color : belly.rings) {
            if (color != 0) {
                colors.add(color);
            }
        }
        if (colors.isEmpty()) {
            colors.add(RinnePath.PRETA.color());
        }
        setOver(eater, belly, 0f);
        belly.breaks = 0;
        Arrays.fill(belly.rings, 0);
        tell(eater, belly);
        float harm = much / WORTH * BACK * power, reach = 6f + Math.min(22f, much * 0.09f);
        Vec3 heart = heart(eater);
        WAVES.add(new Wave(level, eater, heart, reach, harm));
        int ticks = Math.round(reach / PACE) + 6, i = 0;
        for (int color : colors) { // one band of light for everything it had eaten
            Rinnegan.ripple(level, heart, 0.3f + 1.1f * i, reach * 1.25f + 1.1f * i, ticks, 1.2f - 0.1f * i, 0.9f, color, 0);
            if (++i == 4) {
                break;
            }
        }
        Rinnegan.ripple(level, eater.position(), 0.6f, reach, ticks, 0.7f, 0.8f, colors.iterator().next(), RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
        Rinnegan.near(level, heart, 128, new RinnePackets.Given(heart, reach, ticks, colors.stream().mapToInt(Integer::intValue).toArray(), Math.min(1f, much / 120f)));
        RinneArts.sound(level, heart, NoirmSounds.RINNE_GIVE.get(), 1.2f + Math.min(2.4f, much / 50f), 1.12f - Math.min(0.3f, much / 500f));
        Vfx.quake(level, heart, 0.25f + Math.min(0.8f, much / 160f), reach * 1.6);
        return harm;
    }

    /** It isn't theirs, and it burns away: a brimful in {@link #BURNS} ticks. */
    private static void burns(LivingEntity eater, Belly belly) {
        float had = over(eater, belly), most = most(eater);
        long now = eater.level().getGameTime();
        if (had < belly.hoard - 0.01f) { // some of it was spent
            belly.strength = Mth.lerp(Math.min(1f, belly.hoard / most), STRONG, STRONGEST);
            belly.strong = now + LINGERS;
        }
        float left = now - belly.fed < KEEPS || had <= 0f ? had : had - most / (BURNS - KEEPS);
        setOver(eater, belly, left);
        belly.breaks = left <= 0f || left > most * BREAKS / (BURNS - KEEPS) || now - belly.fed < KEEPS ? 0 : Math.max(1, Math.round(left / most * (BURNS - KEEPS)));
        for (int i = Mth.ceil(Math.max(0f, left) / most * RINGS); i < RINGS; i++) {
            belly.rings[i] = 0;
        }
        if (left <= 0f && had > 0f && eater.level() instanceof ServerLevel level) {
            RinneArts.sound(level, eater.position(), NoirmSounds.RINNE_TURN.get(), 0.7f, 0.5f);
        }
        tell(eater, belly);
    }

    private static boolean spread(Wave wave) {
        float before = wave.far;
        wave.far += PACE;
        for (LivingEntity victim : RinneArts.foes(wave.level, wave.from, wave.at, Math.min(wave.far, wave.reach) + 0.6)) {
            double d = heart(victim).distanceTo(wave.at);
            if (d < before - 1.5 || !wave.met.add(victim.getId())) {
                continue;
            }
            float left = 1f - 0.5f * (float) (d / wave.reach);
            Vec3 away = victim.position().subtract(wave.at);
            JutsuEffects.hit(wave.from, victim, wave.harm * left, 0.7f + 0.03f * wave.harm, wave.harm * 0.9f, 0, away);
        }
        return wave.far >= wave.reach;
    }

    // ---------------------------------------------------------------- every tick

    @SubscribeEvent
    public static void hungryTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!WAVES.isEmpty()) {
            WAVES.removeIf(RinneHunger::spread);
        }
        if (BELLIES.isEmpty()) {
            return;
        }
        for (Map.Entry<LivingEntity, Belly> one : new ArrayList<>(BELLIES.entrySet())) {
            LivingEntity eater = one.getKey();
            Belly belly = one.getValue();
            if (!eater.isAlive() || eater.isRemoved()) {
                BELLIES.remove(eater);
                continue;
            }
            if (belly.open) {
                eat(eater);
            }
            if (belly.hoard > 0f || over(eater, belly) > 0f) {
                burns(eater, belly);
            }
        }
    }

    @SubscribeEvent
    public static void hungryStopped(ServerStoppedEvent event) {
        BELLIES.clear();
        WAVES.clear();
    }

    /** The eyes are open and turned to this path. */
    static boolean awake(LivingEntity eater) {
        if (eater instanceof Player player) {
            RinneData rinne = Rinnegan.data(player);
            return rinne != null && rinne.path() == RinnePath.PRETA && Rinnegan.isOpen(player);
        }
        return true;
    }

    /** Whoever sees with these eyes can't eat: it is ash before it reaches the mouth. */
    @SubscribeEvent
    public static void ash(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getItem().isEdible() && awake(player)) {
            event.setCanceled(true);
            Vec3 mouth = player.getEyePosition().add(player.getLookAngle().scale(0.45)).add(0, -0.25, 0);
            player.serverLevel().sendParticles(ParticleTypes.ASH, mouth.x, mouth.y, mouth.z, 24, 0.12, 0.08, 0.12, 0.01);
            player.serverLevel().sendParticles(ParticleTypes.SMOKE, mouth.x, mouth.y, mouth.z, 5, 0.06, 0.04, 0.06, 0.005);
            player.level().playSound(null, player.blockPosition(), SoundEvents.SAND_BREAK, player.getSoundSource(), 0.6f, 0.6f);
            Rinnegan.tell(player, "message.noirm.rinnegan.hungry.ash");
        }
    }

    // ---------------------------------------------------------------- telling

    private static Vec3 heart(LivingEntity body) {
        return body.position().add(0, body.getBbHeight() * 0.62, 0);
    }

    private static RinnePackets.Hoard said(LivingEntity eater, Belly belly) {
        return new RinnePackets.Hoard(eater.getId(), belly.open, belly.hoard / (most(eater)), belly.rings.clone(), belly.breaks, reach(eater));
    }

    private static void tell(LivingEntity eater, Belly belly) {
        int now = (belly.open ? 1 : 0) | (belly.breaks + 4) / 5 << 1 | Math.round(belly.hoard / (most(eater)) * RINGS * 8) << 8;
        if (now != belly.told && !eater.level().isClientSide()) {
            belly.told = now;
            NoirmNetwork.sendToTrackingAndSelf(eater, said(eater, belly));
        }
    }

    @SubscribeEvent
    public static void hungrySeen(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof LivingEntity eater && event.getEntity() instanceof ServerPlayer player) {
            Belly belly = BELLIES.get(eater);
            if (belly != null && (belly.open || belly.hoard > 0)) {
                NoirmNetwork.sendToPlayer(player, said(eater, belly));
            }
        }
    }
}
