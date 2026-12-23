package com.noirm.dojutsu.kamui;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.dojutsu.EyeData;
import com.noirm.dojutsu.EyeSide;
import com.noirm.dojutsu.EyeSync;
import com.noirm.dojutsu.Mangekyo;
import com.noirm.dojutsu.MangekyoAbilities;
import com.noirm.dojutsu.MangekyoAbility;
import com.noirm.jutsu.JutsuContext;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.vfx.Vfx;
import com.noirm.weapon.ThrowingWeaponItem;
import com.noirm.weapon.ThrownWeapon;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Kamui, split between the eyes as in canon (docs/WAVE_EYES.md, POWERS_DESIGN §4).
 *
 * <p><b>Left eye</b> ({@code mangekyo/kamui}, a charged jutsu; Kakashi): look at something and a vortex grows on it.
 * Let go once the barrier is big enough and the target is taken into the dimension; let go too soon and the barrier
 * only tears a piece away (Deidara's arm, ch. 276). While charging, projectiles flying at you are swallowed (ch. 424)
 * and kept. A non-Uchiha needs longer (ch. 276-277); big targets need more. Crouch and charge fully with nothing in
 * sight to warp yourself (ch. 608).
 *
 * <p><b>Right eye</b> (Obito): {@code kamui_phase} turns you intangible (walls and blows pass; you can't strike or
 * warp until you're solid again, ch. 598-604); {@code kamui_warp} takes you, or whoever you touch, in or out
 * (ch. 343, 502); {@code kamui_release} lets the held ones out, opens the store (crouching), or fires the stored
 * weapons back out (Obito's barrage, ch. 597).
 *
 * <p>NPCs keep the older single Kamui (a hit and a short warp) because their fights don't reach the dimension.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Kamui {
    public static final Vfx.Palette WARP = new Vfx.Palette(0xF0F0FF, 0x2A2A40, 0x050510, 0x9090C0);
    /** Charge needed to take a human-sized target (of a full charge, 0-1). */
    public static final float HUMAN_CHARGE = 0.5f;
    /** A transplanted eye (not an Uchiha) needs this much longer (Kakashi, ch. 277). */
    public static final float NON_UCHIHA_CHARGE = 1.6f;
    /** An Eternal Mangekyō needs this much (it's faster). */
    public static final float ETERNAL_CHARGE = 0.6f;
    /** Bigger than this many humans (by volume) can't be taken whole: only a piece (ch. 595, the statue). */
    public static final float WHOLE_LIMIT = 4f;
    /** Touch range of the right eye's warp. */
    public static final double TOUCH_RANGE = 3.0;
    /** After solidifying, this many ticks before you can turn intangible again (the gap Minato and Kakashi used). */
    public static final int SOLID_GAP = 12;
    /** How thick a wall the phased can walk through (blocks). */
    public static final int WALL_REACH = 4;
    /** Longest intangibility (ticks; about five minutes, as Obito held it against the alliance). */
    public static final int PHASE_MAX = 6000;
    /** How many stored weapons one barrage fires. */
    public static final int BARRAGE = 12;
    /** Strain per projectile swallowed while charging. */
    public static final float SWALLOW_STRAIN = 1.5f;
    /** Strain for going into the dimension yourself (either eye); coming out costs half the eye's usual. */
    public static final float ENTER_STRAIN = 5f;

    private static final double HUMAN_VOLUME = 0.6 * 0.6 * 1.8;

    /** What a charging left eye has locked on to. */
    private record Lock(LivingEntity target, KamuiVortex vortex) {}

    private static final Map<LivingEntity, Lock> LOCKS = new WeakHashMap<>();
    /** Right eye: when intangibility started (players), and when it can start again. */
    private static final Map<LivingEntity, Long> PHASE_START = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> SOLID_UNTIL = new WeakHashMap<>();

    private Kamui() {}

    // ---------------------------------------------------------------- the left eye

    /** Charge (0-1) needed to take {@code target} whole; above 1 it can't be taken whole at all. */
    public static float chargeNeeded(LivingEntity caster, LivingEntity target) {
        double volume = target.getBbWidth() * target.getBbWidth() * target.getBbHeight();
        double humans = volume / HUMAN_VOLUME;
        if (humans > WHOLE_LIMIT) {
            return 2f;
        }
        float needed = HUMAN_CHARGE * (float) Math.max(0.4, Math.sqrt(humans));
        EyeData eyes = eyes(caster);
        if (eyes != null && eyes.isEternal()) {
            needed *= ETERNAL_CHARGE;
        } else if (eyes != null && eyes.isTransplanted()) {
            needed *= NON_UCHIHA_CHARGE;
        }
        return Math.min(needed, 1f);
    }

    /** The charge (0-1) a left-eye cast of {@code ticks} held ticks lets go with: the same sum JutsuCaster uses. */
    public static float chargeOf(JutsuDefinition def, int ticks) {
        int range = Math.max(1, def.maxCharge() - def.minCharge());
        return Math.max(0f, Math.min(1f, (ticks - def.minCharge()) / (float) range));
    }

    /**
     * Called by the caster every tick while the left eye is held (from JutsuCaster), also past the full charge: the
     * vortex keeps turning on its target until you let go. A new cast (tick 1) always looks again, and a lock is
     * dropped when its target dies, leaves, walks out of range or its vortex closed.
     */
    public static void charging(LivingEntity caster, JutsuDefinition def, int ticks) {
        if (!def.behavior().equals("kamui") || !(caster.level() instanceof ServerLevel level) || !(caster instanceof Player)) {
            return;
        }
        float charge = chargeOf(def, ticks);
        double range = def.params().range();
        Lock lock = ticks <= 1 ? null : LOCKS.get(caster);
        if (lock != null && lock.target != null && (!lock.target.isAlive() || lock.target.level() != caster.level()
                || lock.target.distanceTo(caster) > range * 1.25 || lock.vortex == null || lock.vortex.isRemoved())) {
            if (lock.vortex != null) {
                lock.vortex.collapse();
            }
            lock = null;
        }
        if (lock == null || lock.target == null) {
            // Nothing locked yet: keep looking while the eye is held.
            LivingEntity target = MangekyoAbilities.lookTarget(caster, range, 10);
            if (target != null && KamuiSpace.sameKamui(caster, target)) {
                target = null;
            }
            lock = new Lock(target, target == null ? null : KamuiVortex.on(level, caster, target));
            LOCKS.put(caster, lock);
        }
        if (lock.vortex != null) {
            float needed = chargeNeeded(caster, lock.target);
            lock.vortex.feed(Math.min(1f, charge / Math.max(0.05f, Math.min(1f, needed))), needed <= 1f && charge >= needed);
        } else if (caster.isShiftKeyDown() && ticks % 2 == 0) {
            // Warping yourself: the vortex grows around you instead (Kakashi, ch. 608).
            Vfx.spiral(level, caster.position(), WARP, 0.6f + 0.9f * charge, caster.getBbHeight(), 1.5f);
        }
        // Projectiles flying at you vanish into a small vortex in front of your eye.
        if (ticks % 2 == 0) {
            Projectile incoming = incomingProjectile(caster, range);
            if (incoming != null) {
                swallow(caster, incoming);
            }
        }
    }

    /** {@code mangekyo/kamui}: the charged left eye (players) or the old single Kamui (NPCs). */
    public static void leftEye(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        Lock lock = LOCKS.remove(caster);
        if (!(caster instanceof ServerPlayer player)) {
            MangekyoAbilities.kamui(ctx);
            return;
        }
        LivingEntity target = lock != null ? lock.target : com.noirm.dojutsu.EyeWheel.picked(caster) ? null // from the wheel: yourself
                : MangekyoAbilities.lookTarget(caster, ctx.params().range(), 10);
        KamuiVortex vortex = lock == null ? null : lock.vortex;
        float charge = ctx.charge();
        if (target == null || !target.isAlive()) {
            if (vortex != null) {
                vortex.collapse();
            }
            if (com.noirm.dojutsu.EyeWheel.second(player) && charge >= 0.999f) {
                // Kakashi's own warp (ch. 608): slow, but it works.
                boolean leaving = KamuiSpace.inside(player);
                boolean moved = leaving ? KamuiSpace.leave(player) : KamuiSpace.enter(player);
                if (moved) {
                    Mangekyo.addStrain(player, leaving ? MangekyoAbility.KAMUI.strain() : ENTER_STRAIN, EyeSide.LEFT);
                }
            } else if (player.isShiftKeyDown()) {
                say(player, "message.noirm.kamui.self_needs_full");
            }
            return;
        }
        if (KamuiSpace.sameKamui(caster, target)) {
            say(player, "message.noirm.kamui.same_space");
            if (vortex != null) {
                vortex.collapse();
            }
            return;
        }
        float power = ctx.power() * Mangekyo.powerScale(caster);
        float needed = chargeNeeded(caster, target);
        boolean whole = needed <= 1f && charge >= needed
                && (!(target instanceof Player) || NoirmConfig.KAMUI_TRAP_PLAYERS.get());
        if (whole) {
            Vec3 at = target.position();
            float h = target.getBbHeight();
            if (KamuiSpace.capture(caster, target) != null) {
                Vfx.spiral(ctx.level(), at, WARP, 1.4f, h + 0.6f, 4f);
                Vfx.burst(ctx.level(), Vfx.ring(0x2A2A40, 2.6f, 16), at.add(0, h * 0.5, 0), 1, 0, 0);
                KamuiSpace.warpSound(ctx.level(), at, 0.4f);
                if (target instanceof Player taken) {
                    taken.displayClientMessage(Component.translatable("message.noirm.kamui.taken").withStyle(ChatFormatting.DARK_PURPLE), false);
                }
                say(player, "message.noirm.kamui.captured", target.getDisplayName());
            }
            if (vortex != null) {
                vortex.collapse();
            }
        } else {
            // The barrier was too small: it tears away what it covered (Deidara's arm).
            float ratio = needed > 1f ? charge : charge / needed;
            tear(caster, target, ctx.params(), power, ratio);
            if (vortex != null) {
                vortex.collapse();
            }
        }
        Mangekyo.addStrain(caster, MangekyoAbility.KAMUI.strain() + 1f, EyeSide.LEFT);
        MangekyoAbilities.glint(caster);
    }

    /** A partial warp: a piece of the target is gone (damage and posture grow with how close the charge came). */
    static void tear(LivingEntity caster, LivingEntity target, JutsuDefinition.Params p, float power, float ratio) {
        float share = 0.5f + 1.5f * Math.min(1f, ratio);
        JutsuEffects.hit(caster, target, p.damage() * power * share, 0, p.posture() * power * share, 0, Vec3.ZERO);
        if (target.level() instanceof ServerLevel level) {
            Vec3 at = target.position().add(0, target.getBbHeight() * 0.6, 0);
            Vfx.spiral(level, target.position().add(0, target.getBbHeight() * 0.3, 0), WARP, 0.5f, target.getBbHeight() * 0.5f, 3f);
            Vfx.burst(level, Vfx.shard(0x14141E, 0.25f, 18), at, 10, 0.25, 0.15);
            Vfx.burst(level, Vfx.glow(0xB0B0E0, 0x101020, 0.6f, 0.05f, 10), at, 2, 0.1, 0);
            sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 1f, 0.5f);
        }
    }

    // ---------------------------------------------------------------- projectiles and the store

    static Projectile incomingProjectile(LivingEntity caster, double range) {
        Vec3 eye = caster.getEyePosition();
        Vec3 look = caster.getViewVector(1f);
        return caster.level().getEntitiesOfClass(Projectile.class, caster.getBoundingBox().inflate(range),
                        e -> e.getOwner() != caster && !e.isRemoved()
                                && look.dot(e.position().subtract(eye).normalize()) > Math.cos(Math.toRadians(30))
                                && e.getDeltaMovement().dot(eye.subtract(e.position())) > 0) // coming this way
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(caster))).orElse(null);
    }

    /** Takes a projectile into the Kamui: weapons and arrows are kept in the store, anything else is simply gone. */
    public static void swallow(LivingEntity caster, Projectile projectile) {
        if (caster.level() instanceof ServerLevel level) {
            Vfx.spiral(level, projectile.position().add(0, -0.4, 0), WARP, 0.5f, 0.8f, 2f);
            KamuiSpace.warpSound(level, projectile.position(), 1.4f);
        }
        ItemStack kept = ItemStack.EMPTY;
        if (projectile instanceof ThrownWeapon weapon && !weapon.getItem().isEmpty()) {
            kept = weapon.getItem().copy();
        } else if (projectile instanceof AbstractArrow arrow && arrow.pickup == AbstractArrow.Pickup.ALLOWED) {
            kept = pickupOf(arrow); // a skeleton's arrows can't be picked up, so they aren't kept either
        }
        if (!kept.isEmpty() && caster.getServer() != null) {
            ItemStack left = KamuiData.get(caster.getServer()).store(KamuiSpace.origin(caster), kept);
            if (!left.isEmpty()) {
                caster.spawnAtLocation(left); // the store is full
            }
        }
        projectile.discard();
        Mangekyo.addStrain(caster, SWALLOW_STRAIN, EyeSide.LEFT);
    }

    /**
     * The item a picked-up arrow or trident would give: the trident itself (enchantments and all), a tipped arrow with
     * its potion, a spectral arrow, else a plain arrow. Read from the entity's save, as the getter isn't public.
     */
    static ItemStack pickupOf(AbstractArrow arrow) {
        CompoundTag saved = arrow.saveWithoutId(new CompoundTag());
        if (arrow instanceof net.minecraft.world.entity.projectile.ThrownTrident) {
            ItemStack trident = ItemStack.of(saved.getCompound("Trident"));
            return trident.isEmpty() ? new ItemStack(Items.TRIDENT) : trident;
        }
        if (arrow instanceof net.minecraft.world.entity.projectile.SpectralArrow) {
            return new ItemStack(Items.SPECTRAL_ARROW);
        }
        if (saved.contains("Potion") || saved.contains("CustomPotionEffects")) {
            ItemStack tipped = new ItemStack(Items.TIPPED_ARROW);
            if (saved.contains("Potion")) {
                tipped.getOrCreateTag().putString("Potion", saved.getString("Potion"));
            }
            if (saved.contains("CustomPotionEffects")) {
                tipped.getOrCreateTag().put("CustomPotionEffects", saved.get("CustomPotionEffects").copy());
            }
            return tipped;
        }
        return new ItemStack(Items.ARROW);
    }

    /** Opens the Kamui store as a chest. */
    public static void openStore(ServerPlayer player) {
        SimpleContainer box = KamuiData.get(player.server).storage(KamuiSpace.origin(player));
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> ChestMenu.threeRows(id, inventory, box),
                Component.translatable("container.noirm.kamui")));
    }

    // ---------------------------------------------------------------- the right eye

    /** {@code mangekyo/kamui_phase}: turns intangible, or solid again. */
    public static void phase(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        if (isKamuiPhased(caster)) {
            solidify(caster);
            return;
        }
        long now = caster.level().getGameTime();
        Long gap = SOLID_UNTIL.get(caster);
        if (gap != null && now < gap) {
            say(caster, "message.noirm.kamui.too_soon");
            return;
        }
        if (KamuiSpace.inside(caster)) {
            say(caster, "message.noirm.kamui.no_phase_inside");
            return;
        }
        int ticks = Math.min(PHASE_MAX, Math.max(20, ctx.params().duration()));
        MangekyoAbilities.phase(caster, ticks);
        PHASE_START.put(caster, now);
        Mangekyo.addStrain(caster, MangekyoAbility.KAMUI.strain() * 0.5f, EyeSide.RIGHT);
        if (caster.level() instanceof ServerLevel level) {
            KamuiSpace.warpSound(level, caster.position(), 0.7f);
            KamuiVortex.flash(level, caster); // the body twists into the other side
            KamuiVortex.veil(level, caster); // and ripples while it stays there, for everyone to see
        }
        syncSoon(caster);
    }

    /** Solid again: blows and warps work, and for a moment you can't turn intangible (the gap). */
    public static void solidify(LivingEntity entity) {
        if (!PHASE_START.containsKey(entity) && !MangekyoAbilities.isPhased(entity)) {
            return;
        }
        PHASE_START.remove(entity);
        MangekyoAbilities.unphase(entity);
        SOLID_UNTIL.put(entity, entity.level().getGameTime() + SOLID_GAP);
        if (entity.level() instanceof ServerLevel level) {
            Vfx.spiral(level, entity.position(), WARP, entity.getBbWidth() + 0.2f, entity.getBbHeight(), 1.5f);
            KamuiSpace.warpSound(level, entity.position(), 1.0f);
            KamuiVortex.flash(level, entity); // and back out, solid
            if (inWall(entity)) {
                // Solid inside a wall: pushed out the nearest way rather than suffocating.
                popOut(entity);
            }
        }
        syncSoon(entity);
    }

    /** Intangible through the right eye's Kamui (not the NPC Kamui's short phase). */
    public static boolean isKamuiPhased(LivingEntity entity) {
        return PHASE_START.containsKey(entity) && MangekyoAbilities.isPhased(entity);
    }

    /** Ticks of intangibility left (0 = solid). */
    public static int phaseTicksLeft(LivingEntity entity) {
        return isKamuiPhased(entity) ? Math.max(1, MangekyoAbilities.phaseLeft(entity)) : 0;
    }

    /** {@code mangekyo/kamui_warp}: in or out of the dimension, alone or with whoever you touch. */
    public static void warp(JutsuContext ctx) {
        if (!(ctx.caster() instanceof ServerPlayer player)) {
            return;
        }
        if (isKamuiPhased(player)) {
            say(player, "message.noirm.kamui.solidify_first");
            return;
        }
        if (KamuiSpace.inside(player)) {
            if (KamuiSpace.leave(player)) {
                Mangekyo.addStrain(player, MangekyoAbility.KAMUI.strain() * 0.5f, EyeSide.RIGHT);
            }
            return;
        }
        LivingEntity touched = MangekyoAbilities.lookTarget(player, TOUCH_RANGE, 25);
        if (touched != null && touched.distanceTo(player) <= TOUCH_RANGE + touched.getBbWidth() && !KamuiSpace.sameKamui(player, touched)) {
            float needed = chargeNeeded(player, touched);
            if (needed > 1f) {
                say(player, "message.noirm.kamui.too_big");
                return;
            }
            if (touched instanceof Player && !NoirmConfig.KAMUI_TRAP_PLAYERS.get()) {
                say(player, "message.noirm.kamui.players_off");
                return;
            }
            Vec3 at = touched.position();
            if (KamuiSpace.capture(player, touched) != null) {
                Vfx.spiral(ctx.level(), at, WARP, 1.2f, touched.getBbHeight() + 0.4f, 4f);
                say(player, "message.noirm.kamui.captured", touched.getDisplayName());
                Mangekyo.addStrain(player, MangekyoAbility.KAMUI.strain(), EyeSide.RIGHT);
            }
            return;
        }
        if (KamuiSpace.enter(player)) {
            Mangekyo.addStrain(player, ENTER_STRAIN, EyeSide.RIGHT);
        }
    }

    /** {@code mangekyo/kamui_release}: crouch to open the store; else let the held out, else fire the stored weapons. */
    public static void release(JutsuContext ctx) {
        if (!(ctx.caster() instanceof ServerPlayer player)) {
            return;
        }
        if (com.noirm.dojutsu.EyeWheel.second(player)) {
            openStore(player);
            return;
        }
        if (KamuiSpace.inside(player)) {
            say(player, "message.noirm.kamui.release_outside");
            return;
        }
        KamuiData data = KamuiData.get(player.server);
        UUID origin = KamuiSpace.origin(player);
        List<KamuiData.Captive> held = data.captivesOf(origin);
        if (!held.isEmpty()) {
            releaseAll(player, held);
            return;
        }
        if (barrage(player, data.storage(origin)) == 0) {
            say(player, "message.noirm.kamui.empty");
        }
    }

    /** Everyone held comes out in front of you, thrown the way you look. */
    static int releaseAll(ServerPlayer player, List<KamuiData.Captive> held) {
        ServerLevel kamui = KamuiSpace.level(player.server);
        Vec3 look = player.getViewVector(1f);
        Vec3 front = player.getEyePosition().add(look.scale(3)).add(0, -1, 0);
        int n = 0;
        for (KamuiData.Captive c : new ArrayList<>(held)) {
            Vec3 at = front.add((n % 3 - 1) * 1.2, 0, (n / 3 % 3 - 1) * 1.2);
            if (KamuiSpace.release(kamui, c.entity(), player.serverLevel(), at, look.scale(0.9).add(0, 0.25, 0)) != null) {
                n++;
            }
        }
        if (n > 0) {
            Vfx.spiral(player.serverLevel(), front, WARP, 1.6f, 2.4f, 4f);
            Mangekyo.addStrain(player, MangekyoAbility.KAMUI.strain() * 0.5f, EyeSide.RIGHT);
        }
        say(player, "message.noirm.kamui.released", n);
        EyeSync.send(player);
        return n;
    }

    /** Whether the barrage fires this stored item (anything else waits in the store, to take out by hand). */
    static boolean fires(ItemStack stack) {
        return stack.getItem() instanceof ThrowingWeaponItem || stack.is(Items.ARROW) || stack.is(Items.TIPPED_ARROW)
                || stack.is(Items.SPECTRAL_ARROW) || stack.is(Items.TRIDENT);
    }

    /** The projectile one stored item comes back out as (a tipped arrow keeps its potion, a trident its enchantments). */
    static AbstractArrow shotOf(ServerLevel level, ServerPlayer player, ItemStack one) {
        if (one.getItem() instanceof ThrowingWeaponItem) {
            return ThrownWeapon.thrownBy(player, one);
        }
        if (one.is(Items.TRIDENT)) {
            return new net.minecraft.world.entity.projectile.ThrownTrident(level, player, one);
        }
        if (one.is(Items.SPECTRAL_ARROW)) {
            return new net.minecraft.world.entity.projectile.SpectralArrow(level, player);
        }
        Arrow arrow = new Arrow(level, player);
        if (one.is(Items.TIPPED_ARROW)) {
            arrow.setEffectsFromItem(one);
        }
        return arrow;
    }

    /** Fires up to {@link #BARRAGE} stored weapons out of a vortex in front of you. */
    static int barrage(ServerPlayer player, SimpleContainer box) {
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getViewVector(1f);
        Vec3 mouth = player.getEyePosition().add(look.scale(1.4));
        int fired = 0;
        for (int i = 0; i < box.getContainerSize() && fired < BARRAGE; i++) {
            ItemStack stack = box.getItem(i);
            while (!stack.isEmpty() && fired < BARRAGE && fires(stack)) {
                ItemStack one = stack.split(1);
                AbstractArrow shot = shotOf(level, player, one);
                Vec3 from = mouth.add((player.getRandom().nextDouble() - 0.5) * 1.2, (player.getRandom().nextDouble() - 0.5) * 0.8,
                        (player.getRandom().nextDouble() - 0.5) * 1.2);
                shot.setPos(from);
                shot.shoot(look.x, look.y, look.z, 2.2f, 6f);
                if (!(shot instanceof ThrownWeapon)) {
                    shot.pickup = AbstractArrow.Pickup.ALLOWED; // yours again, wherever it lands (weapons set their own)
                }
                level.addFreshEntity(shot);
                fired++;
            }
        }
        if (fired > 0) {
            box.setChanged();
            Vfx.spiral(level, mouth.add(0, -0.6, 0), WARP, 1.0f, 1.2f, 3f);
            KamuiSpace.warpSound(level, mouth, 1.2f);
            Mangekyo.addStrain(player, MangekyoAbility.KAMUI.strain() * 0.5f, EyeSide.RIGHT);
            EyeSync.send(player);
        }
        return fired;
    }

    // ---------------------------------------------------------------- intangible: walls, floors, the drain

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        if (!PHASE_START.containsKey(player)) {
            return;
        }
        if (!MangekyoAbilities.isPhased(player) || !canPhase(player)) {
            solidify(player); // time's up, or the eye is gone or blind
            return;
        }
        if (player.tickCount % 20 == 0 && !player.getAbilities().instabuild) {
            float drain = NoirmConfig.KAMUI_PHASE_DRAIN.get().floatValue();
            boolean paid = drain <= 0 || ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(drain)).orElse(false);
            if (!paid) {
                say(player, "message.noirm.kamui.phase_drained");
                solidify(player);
                return;
            }
        }
        player.fallDistance = 0;
        // No physics until the next tick starts: the server then takes the client's moves through walls without
        // pulling it back, and a body inside a block doesn't suffocate. The client walks you through
        // ({@code client/eyes/ClientPhaseWalls}, using wallExit below).
        player.noPhysics = true;
        // Crouching sinks you through the floor to the next open space below.
        if (player.isShiftKeyDown() && player.onGround() && player.tickCount % 8 == 0) {
            sink(player);
        }
        if (player.tickCount % 3 == 0) {
            Vfx.burst(player.serverLevel(), Vfx.glow(0xB8B8F0, 0x10102A, 0.25f, 0.04f, 10),
                    player.position().add(0, player.getBbHeight() * 0.5, 0), 2, player.getBbWidth() * 0.6, 0.01);
        }
    }

    static boolean canPhase(Player player) {
        EyeData eyes = eyes(player);
        return eyes != null && eyes.hasAbility(MangekyoAbility.KAMUI, EyeSide.RIGHT) && eyes.isActive() && !eyes.isRinged(EyeSide.RIGHT);
    }

    /**
     * Through the wall ahead: the first space within {@link #WALL_REACH} blocks along your facing where you fit,
     * or null. Called by the client (walking into a wall while phased) and by the tests.
     */
    public static Vec3 wallExit(Entity entity) {
        Vec3 dir = Vec3.directionFromRotation(0, entity.getYRot());
        Vec3 start = entity.position();
        for (int d = 1; d <= WALL_REACH; d++) {
            Vec3 at = start.add(dir.scale(d + 0.3));
            if (free(entity, at)) {
                return at;
            }
        }
        return null;
    }

    /** Down through the floor to the next space you can stand in (never into the void). */
    static boolean sink(Player player) {
        BlockPos feet = player.blockPosition();
        int floor = player.level().getMinBuildHeight() + 1;
        boolean passedSolid = false;
        for (int y = feet.getY() - 1; y > Math.max(floor, feet.getY() - 24); y--) {
            BlockPos at = new BlockPos(feet.getX(), y, feet.getZ());
            boolean solid = !player.level().getBlockState(at).getCollisionShape(player.level(), at).isEmpty();
            if (solid) {
                passedSolid = true;
            } else if (passedSolid) {
                Vec3 spot = new Vec3(player.getX(), y, player.getZ());
                BlockPos below = at.below();
                boolean standable = !player.level().getBlockState(below).getCollisionShape(player.level(), below).isEmpty();
                if (standable && free(player, spot)) {
                    player.teleportTo(spot.x, spot.y, spot.z);
                    return true;
                }
            }
        }
        return false;
    }

    static boolean free(Entity entity, Vec3 at) {
        AABB box = entity.getDimensions(entity.getPose()).makeBoundingBox(at);
        return entity.level().noCollision(entity, box);
    }

    static boolean inWall(Entity entity) {
        return !entity.level().noCollision(entity, entity.getBoundingBox().deflate(0.05));
    }

    static void popOut(Entity entity) {
        Vec3 here = entity.position();
        for (int r = 1; r <= 4; r++) {
            for (Vec3 dir : new Vec3[]{new Vec3(0, 1, 0), new Vec3(1, 0, 0), new Vec3(-1, 0, 0), new Vec3(0, 0, 1),
                    new Vec3(0, 0, -1), new Vec3(0, -1, 0)}) {
                Vec3 at = here.add(dir.scale(r));
                if (free(entity, at)) {
                    entity.teleportTo(at.x, at.y, at.z);
                    return;
                }
            }
        }
    }

    /** Intangible, you can't strike (Obito has to become solid to attack, ch. 598). */
    @SubscribeEvent
    public static void attack(AttackEntityEvent event) {
        if (isKamuiPhased(event.getEntity())) {
            event.setCanceled(true);
            say(event.getEntity(), "message.noirm.kamui.solidify_first");
        }
    }

    /** Intangible hands hold nothing: no drawing a bow, eating, throwing or using what you hold. */
    @SubscribeEvent
    public static void useItem(PlayerInteractEvent.RightClickItem event) {
        if (isKamuiPhased(event.getEntity())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    /** ...or touching blocks and creatures (doors, chests, villagers). */
    @SubscribeEvent
    public static void useBlock(PlayerInteractEvent.RightClickBlock event) {
        if (isKamuiPhased(event.getEntity())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent
    public static void useEntity(PlayerInteractEvent.EntityInteract event) {
        if (isKamuiPhased(event.getEntity())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent
    public static void breakBlock(PlayerEvent.BreakSpeed event) {
        if (isKamuiPhased(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** ...or picking up what lies on the ground: it falls through intangible hands. */
    @SubscribeEvent
    public static void pickUp(net.minecraftforge.event.entity.player.EntityItemPickupEvent event) {
        if (isKamuiPhased(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void pickUpXp(net.minecraftforge.event.entity.player.PlayerXpEvent.PickupXp event) {
        if (isKamuiPhased(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void startUsing(LivingEntityUseItemEvent.Start event) {
        if (isKamuiPhased(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        LOCKS.remove(event.getEntity());
        if (PHASE_START.containsKey(event.getEntity())) {
            solidify(event.getEntity());
        }
    }

    /** Clears the right-eye state (tests). */
    public static void reset(LivingEntity entity) {
        LOCKS.remove(entity);
        PHASE_START.remove(entity);
        SOLID_UNTIL.remove(entity);
        MangekyoAbilities.unphase(entity);
    }

    // ---------------------------------------------------------------- helpers

    static EyeData eyes(LivingEntity entity) {
        return entity instanceof Player player ? ShinobiCapability.get(player).map(ShinobiData::eyes).orElse(null) : null;
    }

    static void say(LivingEntity to, String key, Object... args) {
        if (to instanceof Player player) {
            player.displayClientMessage(Component.translatable(key, args), true);
        }
    }

    static void sound(ServerLevel level, Vec3 at, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    static void syncSoon(LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            EyeSync.send(player);
        }
    }
}
