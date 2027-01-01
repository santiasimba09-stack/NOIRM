package com.noirm.jutsu;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.player.ShinobiCapability;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/**
 * The Dustless Bewildering Cover, the hiding of the second Tsuchikage: light and chakra both go round the body, so no eye finds it, not even a
 * Byakugan, and no sensor. It is one of the hardest things there are: until it is mastered it eats chakra and slips whenever its user hurries,
 * and then the air shivers where they stand. A blow, given or taken, or another jutsu ends it.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Cover {
    public static final ResourceLocation ID = Noirm.id("jinton/bewildering_cover");
    /** Chakra a second for a beginner; a master pays a third of it. */
    private static final float DRAIN = 9f;
    /** Nobody can miss somebody this close (blocks). */
    private static final double TOUCH = 1.7;

    private static final class Hidden {
        final int level;
        int age, slips;
        boolean warned;

        Hidden(int level) {
            this.level = level;
        }
    }

    private static final Map<LivingEntity, Hidden> HIDDEN = com.noirm.data.BodyMaps.weak();

    private Cover() {}

    static void cast(JutsuContext ctx) {
        LivingEntity body = ctx.caster();
        if (HIDDEN.containsKey(body)) {
            end(body, true);
            return;
        }
        HIDDEN.put(body, new Hidden(Mastery.level(body, ctx.id())));
        Arts.show(InkKind.RINGS, InkLook.HAZE, body.position().add(0, 0.1, 0)).along(new Vec3(0, 1, 0)).size(1.1).wide(0.5).life(12).send(ctx.level());
        Arts.show(InkKind.LINES_ROUND, InkLook.WHITE, body.position()).size(body.getBbHeight() * 0.8).wide(body.getBbWidth()).life(14).send(ctx.level());
        Arts.sound(ctx.level(), body.position(), com.noirm.sound.NoirmSounds.WIND_GUST.get(), 0.5f, 1.9f);
        drop(body);
    }

    /** Is this one wholly gone from sight right now (not slipping)? */
    public static boolean covers(LivingEntity body) {
        Hidden h = HIDDEN.isEmpty() ? null : HIDDEN.get(body);
        return h != null && h.slips <= 0;
    }

    /** Can {@code watcher} not find {@code target} because of it? */
    public static boolean hides(LivingEntity watcher, LivingEntity target) {
        return covers(target) && watcher.distanceToSqr(target) > TOUCH * TOUCH;
    }

    public static void end(LivingEntity body, boolean softly) {
        if (HIDDEN.remove(body) == null || !(body.level() instanceof ServerLevel level)) {
            return;
        }
        body.setInvisible(body.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY));
        Ink.of(InkKind.VEIL, InkLook.HAZE).on(body).power(2).life(1).key(body, 25).send(level);
        Arts.show(InkKind.RINGS, InkLook.HAZE, body.position().add(0, 0.1, 0)).along(new Vec3(0, 1, 0)).size(1.2).wide(0.3).life(10).send(level);
        if (!softly && body instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.cover.broken"), true);
        }
    }

    /** Whoever was after them has lost them. */
    private static void drop(LivingEntity body) {
        for (Mob mob : body.level().getEntitiesOfClass(Mob.class, body.getBoundingBox().inflate(40), m -> m.getTarget() == body)) {
            if (hides(mob, body)) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
        }
    }

    private static boolean tick(LivingEntity body, Hidden h) {
        if (!body.isAlive() || !(body.level() instanceof ServerLevel level)) {
            return true;
        }
        h.age++;
        if (body instanceof Player player && !player.getAbilities().instabuild) {
            float drain = DRAIN * (1 - 0.133f * h.level) / 20f;
            if (!ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(drain)).orElse(false)) {
                player.displayClientMessage(Component.translatable("message.noirm.mode.out_of_chakra"), true);
                return true;
            }
        }
        double fast = body.position().subtract(body.xOld, body.yOld, body.zOld).horizontalDistance();
        double can = 0.06 + 0.07 * h.level; // a master runs with it
        h.slips = fast > can && h.level < Mastery.OWN || h.age < 6 ? Math.max(h.slips, h.age < 6 ? 1 : 9) : h.slips - 1;
        if (h.slips == 9 && !h.warned && body instanceof Player player) {
            h.warned = true;
            player.displayClientMessage(Component.translatable("message.noirm.cover.slips"), true);
        }
        if (body.isInvisible() == h.slips > 0) {
            body.setInvisible(h.slips <= 0); // no shadow, no name over the head
        }
        if (h.age % 2 == 0) {
            float shiver = h.slips > 0 ? 1 : (float) Math.min(0.9, fast * 2.2 * (1.2 - 0.2 * h.level));
            Ink.of(InkKind.VEIL, InkLook.HAZE).on(body).power(shiver).life(16).key(body, 25).send(level);
        }
        if (h.age % 8 == 0) {
            drop(body);
        }
        if (h.age % 200 == 0) {
            Mastery.cast(body, ID); // holding it is the training
        }
        return false;
    }

    @SubscribeEvent
    public static void coverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || HIDDEN.isEmpty()) {
            return;
        }
        for (Map.Entry<LivingEntity, Hidden> e : java.util.List.copyOf(HIDDEN.entrySet())) {
            if (tick(e.getKey(), e.getValue())) {
                end(e.getKey(), true);
            }
        }
    }

    @SubscribeEvent
    public static void coverTarget(LivingChangeTargetEvent event) {
        if (!HIDDEN.isEmpty() && event.getNewTarget() != null && !event.getEntity().level().isClientSide() && hides(event.getEntity(), event.getNewTarget())) {
            event.setCanceled(true);
        }
    }

    /** A blow ends it, for whoever gives it and whoever takes it. The first one out of nowhere hits hard. */
    @SubscribeEvent
    public static void coverBroken(LivingDamageEvent event) {
        if (HIDDEN.isEmpty() || event.getEntity().level().isClientSide() || event.getAmount() <= 0) {
            return;
        }
        if (event.getSource().getEntity() instanceof LivingEntity by && by != event.getEntity() && covers(by)) {
            event.setAmount(event.getAmount() * 1.5f);
            CombatSystem.stun(event.getEntity(), 14);
            end(by, true);
        }
        end(event.getEntity(), false);
    }

    /** Another jutsu let go: nobody holds both. */
    static void cast(LivingEntity caster, ResourceLocation id) {
        if (!HIDDEN.isEmpty() && !ID.equals(id)) {
            end(caster, true);
        }
    }

    @SubscribeEvent
    public static void coverStopped(ServerStoppedEvent event) {
        HIDDEN.clear();
    }
}
