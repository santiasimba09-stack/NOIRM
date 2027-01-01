package com.noirm.chakra;

import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.senjutsu.Meditation;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;

/**
 * Gathering chakra on your feet: the meditation key held down. A calm glow, then flames, then it breaks out of you. Meanwhile you can't block,
 * dodge or strike, and only somebody with great control can walk. Let go after it broke out and your jutsu are stronger for a while; let go on
 * the pulse and they are stronger still. With a friend in front of you it goes into them instead.
 */
public final class Charging {
    /** Ticks held: flames, and breaking out. */
    public static final int FLAMES = 20, BURST = 60;
    /** After that it pulses this often, and this many ticks count as on the pulse. */
    public static final int PULSE = 30, WINDOW = 6;
    /** How much of a meditation's recovery it is worth. */
    public static final float OF_MEDITATION = 0.7f;
    /** What it does for your jutsu, and for how long. */
    public static final float STRONGER = 1.2f, PERFECT = 1.35f, PERFECT_BACK = 0.10f;
    public static final int LASTS = 400;
    /** This much control and you can walk with it. */
    public static final float WALKS_FROM = 40f;
    /** Lending: how near, and how much of your pool goes over in a second. */
    public static final double LEND_REACH = 2.6;
    public static final float LEND_PER_SECOND = 0.06f;

    private static final UUID SLOW_ID = UUID.fromString("0a7d7f0e-94f1-4a53-8a0c-3a7d0d5d6711");

    private static final class Held {
        int ticks;
        LivingEntity friend;
    }

    /** Power gathered: how much, and until when. */
    private record Gathered(float power, long until) {}

    private static final Map<LivingEntity, Held> HELD = BodyMaps.weak();
    private static final Map<LivingEntity, Gathered> GATHERED = BodyMaps.weak();

    private Charging() {}

    public static boolean charging(LivingEntity body) {
        return HELD.containsKey(body);
    }

    /** 0 not at all, 1 a glow, 2 flames, 3 broken out. */
    public static int step(LivingEntity body) {
        Held h = HELD.get(body);
        return h == null ? 0 : step(h.ticks);
    }

    public static int step(int ticks) {
        return ticks < FLAMES ? 1 : ticks < BURST ? 2 : 3;
    }

    /** Is this tick of holding on the pulse? */
    public static boolean onPulse(int ticks) {
        return ticks > BURST + WINDOW && (ticks - BURST) % PULSE < WINDOW;
    }

    public static boolean boosted(LivingEntity body) {
        return power(body) > 1f;
    }

    /** How much stronger jutsu are from it now. */
    public static float power(LivingEntity body) {
        Gathered g = GATHERED.get(body);
        return g == null || body.level().getGameTime() > g.until ? 1f : g.power;
    }

    public static boolean start(LivingEntity body) {
        if (charging(body) || !body.isAlive() || body.isPassenger() || JutsuCaster.casting(body) != null || !CombatSystem.canAct(body)
                || com.noirm.dojutsu.Byakugan.isSealed(body) || body instanceof Player p && com.noirm.downed.Downed.isDowned(p)) {
            return false;
        }
        if (body instanceof Player player) {
            Meditation.stop(player);
            player.setSprinting(false);
        }
        CombatSystem.setGuard(body, false);
        HELD.put(body, new Held());
        AttributeInstance speed = body.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(SLOW_ID) == null) {
            speed.addTransientModifier(new AttributeModifier(SLOW_ID, "noirm.gathering", control(body) >= WALKS_FROM ? -0.55 : -0.94, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        JutsuCaster.castAnimation(body, "chakra_charge", 40);
        sound(body, NoirmSounds.CHAKRA_CHARGE.get(), 0.6f, 0.7f);
        tell(body, 0);
        return true;
    }

    private static float control(LivingEntity body) {
        return body instanceof Player p ? ShinobiCapability.get(p).map(ShinobiData::getControl).orElse(0f)
                : body instanceof com.noirm.combat.CombatStats s ? s.combatControl() : 0f;
    }

    /** The key came up: what was gathered is yours. */
    public static void letGo(LivingEntity body) {
        Held h = HELD.get(body);
        if (h == null) {
            return;
        }
        end(body);
        if (step(h.ticks) < 3 || h.friend != null) {
            return;
        }
        boolean perfect = onPulse(h.ticks);
        GATHERED.put(body, new Gathered(perfect ? PERFECT : STRONGER, body.level().getGameTime() + LASTS));
        Aura.stir(body, 0.6f);
        if (perfect) {
            if (body instanceof Player player) {
                ShinobiCapability.get(player).ifPresent(d -> d.setChakra(d.getChakra() + d.getMaxChakra() * PERFECT_BACK));
            } else if (body instanceof SparringNinja ninja) {
                ninja.setChakra(ninja.chakra() + ninja.maxChakra() * PERFECT_BACK);
            }
            burst(body, 1.5f);
            sound(body, NoirmSounds.CHAKRA_RELEASE.get(), 1f, 1.5f);
        } else {
            sound(body, NoirmSounds.CHAKRA_RELEASE.get(), 0.8f, 1.1f);
        }
        if (body instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable(perfect ? "message.noirm.charge.perfect" : "message.noirm.charge.full"), true);
            NoirmNetwork.sendToPlayer(player, new ChakraPackets.ChargeState(-1, LASTS, perfect));
        }
    }

    /** Broken off (staggered, dead): nothing gained but the chakra that came in. */
    public static void end(LivingEntity body) {
        if (HELD.remove(body) == null) {
            return;
        }
        AttributeInstance speed = body.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SLOW_ID);
        }
        JutsuCaster.castAnimation(body, "chakra_burst", 8);
        tell(body, -1);
    }

    private static void tell(LivingEntity body, int ticks) {
        if (body instanceof ServerPlayer player) {
            NoirmNetwork.sendToPlayer(player, new ChakraPackets.ChargeState(ticks, 0, false));
        }
    }

    public static void tick(LivingEntity body) {
        Held h = HELD.get(body);
        if (h == null) {
            return;
        }
        if (!body.isAlive() || body.isPassenger() || CombatSystem.isStaggered(body) || JutsuCaster.casting(body) != null) {
            end(body);
            return;
        }
        int t = ++h.ticks;
        if (t % 5 == 1) {
            LivingEntity friend = friend(body);
            if (friend != h.friend) {
                h.friend = friend;
                JutsuCaster.castAnimation(body, friend == null ? "chakra_charge" : "chakra_lend", 40);
            }
        }
        if (h.friend != null) {
            lend(body, h.friend, t);
            return;
        }
        if (body instanceof Player player) {
            ShinobiCapability.get(player).ifPresent(d -> d.setChakra(d.getChakra()
                    + ShinobiData.CHAKRA_REGEN_PER_TICK * d.chakraRegenMultiplier() * (Meditation.CHAKRA_REGEN_MULTIPLIER * OF_MEDITATION - 1f)));
        } else if (body instanceof SparringNinja ninja) {
            ninja.setChakra(ninja.chakra() + SparringNinja.CHAKRA_REGEN_PER_TICK);
        }
        int step = step(t);
        if (t == BURST) {
            burst(body, 1.3f);
            Aura.awe(body);
            JutsuCaster.castAnimation(body, "chakra_burst", 16);
            sound(body, NoirmSounds.CHAKRA_RELEASE.get(), 1f, 0.8f);
        } else if (t % 40 == 0 && t != BURST || t == BURST + 16) {
            JutsuCaster.castAnimation(body, "chakra_charge", 40);
        }
        if (t % 40 == 0) {
            sound(body, NoirmSounds.CHAKRA_CHARGE.get(), 0.5f + 0.15f * step, 0.6f + 0.2f * step);
        }
        if (step == 3 && t > BURST + WINDOW && (t - BURST) % PULSE == 0) {
            sound(body, NoirmSounds.CHAKRA_CHARGE.get(), 0.9f, 1.8f);
            Aura.awe(body);
        }
        if (t % 4 == 1) {
            boolean pulse = step == 3 && onPulse(t);
            float much = step == 1 ? 0.25f : step == 2 ? 0.45f + 0.45f * (t - FLAMES) / (BURST - FLAMES) : pulse ? 1.45f : 1.15f;
            ink(body, much, step == 1 ? 0.1f : step == 2 ? 0.5f : pulse ? 1.5f : 1.2f).life(8).send(body.level());
        }
        if (step == 3 && t % 12 == 0) {
            Ink.of(InkKind.LINES_UP, InkLook.COLOR).edge(Vfx.chakraColor(body)).on(body).size(body.getBbHeight() * 1.5).wide(1.1).life(12).key(body, 6).send(body.level());
        }
    }

    /** Gathered chakra shows more of it than a fight does, on a student too. */
    private static Ink ink(LivingEntity body, float much, float wild) {
        return Aura.ink(body, 1, wild).size(Math.min(1.7f, much * (0.3f + 0.85f * Aura.size(com.noirm.jutsu.Mastery.reserves(body)))));
    }

    private static void burst(LivingEntity body, float much) {
        ink(body, much, 1.5f).life(22).send(body.level());
        Ink.of(InkKind.LINES_UP, InkLook.COLOR).edge(Vfx.chakraColor(body)).on(body).size(body.getBbHeight() * 2.2).wide(1.4).life(18).key(body, 6).send(body.level());
        Ink.of(InkKind.FLASH, InkLook.COLOR).edge(Vfx.chakraColor(body)).at(body.position().add(0, body.getBbHeight() * 0.6, 0)).size(1.3).life(7).send(body.level());
    }

    // ---------------------------------------------------------------- lending

    /** Somebody of yours right in front, within reach of a hand. */
    private static LivingEntity friend(LivingEntity body) {
        Vec3 look = body.getViewVector(1f).multiply(1, 0, 1).normalize();
        LivingEntity best = null;
        double near = LEND_REACH;
        for (LivingEntity other : body.level().getEntitiesOfClass(LivingEntity.class, body.getBoundingBox().inflate(LEND_REACH))) {
            if (other == body || !other.isAlive() || !(other instanceof SparringNinja || other instanceof Player) || other instanceof com.noirm.entity.ShadowClone || !JutsuEffects.isFriendly(body, other)) {
                continue;
            }
            Vec3 to = other.position().subtract(body.position()).multiply(1, 0, 1);
            if (to.length() < near && to.normalize().dot(look) > 0.72 && missing(other) > 0.01f) {
                near = to.length();
                best = other;
            }
        }
        return best;
    }

    private static float missing(LivingEntity body) {
        if (body instanceof Player p) {
            return ShinobiCapability.get(p).map(d -> 1f - d.getChakra() / d.getMaxChakra()).orElse(0f);
        }
        return body instanceof SparringNinja n ? 1f - n.chakra() / n.maxChakra() : 0f;
    }

    private static void lend(LivingEntity body, LivingEntity friend, int t) {
        float give = body instanceof Player p ? ShinobiCapability.get(p).map(d -> d.getMaxChakra() * LEND_PER_SECOND / 20f).orElse(0f)
                : body instanceof SparringNinja n ? n.maxChakra() * LEND_PER_SECOND / 20f : 0f;
        boolean had = body instanceof Player p ? p.getAbilities().instabuild || ShinobiCapability.get(p).map(d -> d.getChakra() > d.getMaxChakra() * 0.1f && d.tryConsumeChakra(give)).orElse(false)
                : body instanceof SparringNinja n && n.tryUseChakra(give);
        if (!had) {
            return;
        }
        if (friend instanceof Player p) {
            ShinobiCapability.get(p).ifPresent(d -> d.setChakra(d.getChakra() + give));
        } else if (friend instanceof SparringNinja n) {
            n.setChakra(n.chakra() + give);
            if (body instanceof Player && t % 40 == 0) {
                n.setRespect(n.respect() + 0.1f);
            }
        }
        int mine = Vfx.chakraColor(body);
        if (t % 40 == 0) {
            JutsuCaster.castAnimation(body, "chakra_lend", 40);
            sound(body, NoirmSounds.CHAKRA_CHARGE.get(), 0.6f, 1.2f);
        }
        if (t % 4 == 1) { // yours runs over into them: their back, then all round them, in your colour
            float full = Math.min(1f, t / 40f);
            Vec3 hand = body.position().add(0, body.getBbHeight() * 0.72, 0).add(friend.position().subtract(body.position()).multiply(1, 0, 1).normalize().scale(0.55));
            Aura.ink(body, 0.45f, 0.3f).life(8).send(body.level());
            Ink.of(InkKind.GATHER, InkLook.COLOR).edge(mine).at(hand).size(0.45).wide(8).life(8).key(body, 5).send(body.level());
            Ink.of(InkKind.AURA, InkLook.COLOR).edge(mine).on(friend).size(0.25 + 0.6 * full).wide(1 + Aura.style(body)).power(0.3).life(8).key(friend, 3).send(body.level());
        }
        if (t % 16 == 0) {
            Ink.of(InkKind.LINES_UP, InkLook.COLOR).edge(mine).on(friend).size(friend.getBbHeight() * 1.2).wide(0.8).life(14).key(friend, 6).send(body.level());
        }
    }

    private static void sound(LivingEntity body, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        body.level().playSound(null, body.getX(), body.getY(), body.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }
}
