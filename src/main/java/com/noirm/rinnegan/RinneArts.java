package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.combat.CombatEffects;
import com.noirm.combat.CombatSystem;
import com.noirm.dojutsu.EyeSide;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the two keys do on each path. A key can be tapped or held; the longer it is held the more comes of it, and letting go lets
 * it loose.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneArts {
    /** Ticks a key is down before it counts as held, and until the great push and the little moon are whole. */
    public static final int TAP = 8, GREAT = 300, GREAT_FAST = 200, MOON = 46, MOON_RISES = 50;
    /** A single blow that takes this share of a life breaks a push that is still gathering; less than that doesn't move them. */
    public static final float HARD = 0.12f;
    /** Chakra: a tap, and a second of holding the seed of the little moon. */
    private static final float TAP_COST = 12f, HOLD_COST = 9f;
    /** The great ones cost nothing but chakra, and a lot of it: these shares of all you can hold (a push grown to a whole village the second one). */
    public static final float GREAT_SHARE = 0.5f, VILLAGE_SHARE = 0.85f, MOON_SHARE = 0.55f;
    /** Ticks between two of the same: five seconds, and a new moon a little longer. */
    private static final int PUSH_REST = 100, PULL_REST = 60, MOON_REST = 300;
    /** Ticks after the pull in which they are still coming, and how much more a blow does that meets them on the way. */
    private static final int COMING = 14;
    public static final float MET = 1.75f;
    public static final double PULL_RANGE = 26;
    /** How far beside the crosshair somebody may stand and still be meant, for each block between (about six degrees). */
    private static final double AIM = 0.10;

    private static final class Held {
        final RinnePath path;
        final int which;
        int ticks;
        /** The moon that hangs, while the key says whether it falls or rises. */
        LittleMoon moon;

        Held(RinnePath path, int which) {
            this.path = path;
            this.which = which;
        }
    }

    /** Somebody on their way to a hand. */
    private record Drawn(LivingEntity by, long until) {}

    private static final Map<UUID, Held> HELD = new HashMap<>();
    private static final Map<LivingEntity, Drawn> DRAWN = Rinnegan.bodies();

    private RinneArts() {}

    // ---------------------------------------------------------------- the keys

    public static void press(ServerPlayer player, ShinobiData data, int which, boolean down) {
        RinneData rinne = data.eyes().rinne();
        if (!down) {
            if (which > 1) {
                own(player, data, which, false);
            } else {
                release(player, data, which);
            }
            return;
        }
        if (!rinne.has() || data.eyes().isBlind(EyeSide.LEFT) && data.eyes().isBlind(EyeSide.RIGHT) || HELD.containsKey(player.getUUID()) || CombatSystem.isStaggered(player)) {
            return;
        }
        if (!data.eyes().isRinneOpen()) { // reaching for a power opens the eyes
            Rinnegan.turn(player, data, rinne.path());
        }
        if (which > 1) {
            own(player, data, which, true);
            return;
        }
        RinnePath path = rinne.path();
        PathArt art = ARTS.get(path);
        if (path == RinnePath.DEVA && which == 1) { // a moon that hangs there already comes down, however long the next one rests
            LittleMoon moon = LittleMoon.of(player);
            if (moon != null && moon.phase() == LittleMoon.Phase.WHOLE) {
                Held held = new Held(path, which);
                held.moon = moon;
                HELD.put(player.getUUID(), held);
                NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.HOLD, path.ordinal() * 2 + which, ""));
                return;
            }
            if (KeptMoons.aims(player)) { // their own, up there: what moves is they themselves
                pose(player, "pull", 40);
                KeptMoons.leave(player);
                return;
            }
        }
        int rest = rinne.rest(path, which, player.level().getGameTime());
        if (rest > 0 && !player.getAbilities().instabuild && (art == null || !art.answers(player, which))) {
            Rinnegan.tell(player, "message.noirm.rinnegan.rests", Mth.ceil(rest / 20f));
            return;
        }
        if (art != null) {
            if (!art.press(player, data, which)) {
                return;
            }
        } else if (path == RinnePath.PRETA) {
            if (!RinneHunger.press(player, data, which)) {
                return;
            }
        } else if (!data.tryConsumeChakra(TAP_COST)) {
            Rinnegan.tell(player, "message.noirm.jutsu.no_chakra");
            return;
        }
        HELD.put(player.getUUID(), new Held(path, which));
        NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.HOLD, path.ordinal() * 2 + which, ""));
    }

    /** The paths that keep their two powers in a place of their own. */
    private static final java.util.Map<RinnePath, PathArt> ARTS = new java.util.EnumMap<>(java.util.Map.of(RinnePath.ASURA, new RinneArms(), RinnePath.ANIMAL, new RinneBeasts(), RinnePath.NARAKA, new RinneBells(), RinnePath.OUTER, new RinneOuter(), RinnePath.HUMAN, new RinneMinds()));

    /** A power has been used: it rests, and the path grows. */
    static void spent(ServerPlayer player, ShinobiData data, RinnePath path, int which, int rest, int uses) {
        RinneData rinne = data.eyes().rinne();
        if (rest > 0) {
            rinne.rest(path, which, player.level().getGameTime(), Math.round(rest * Rinnegan.restScale(rinne)));
        }
        practise(player, rinne, path, uses);
        Rinnegan.changed(player, data);
    }

    /** {@code path} was used: it learns a little by that alone, and what falls soon after teaches it more. */
    static void practise(ServerPlayer player, RinneData rinne, RinnePath path, int uses) {
        RinneMastery.used(player, path);
        RinneMastery.learn(player, rinne, path, uses);
    }

    /** Is {@code player} holding a power of {@code path} down? */
    static boolean holds(ServerPlayer player, RinnePath path, int which) {
        Held held = HELD.get(player.getUUID());
        return held != null && held.path == path && held.which == which;
    }

    /** What the eyes themselves can do, whatever path they are turned to: crouched, the same two keys. */
    private static void own(ServerPlayer player, ShinobiData data, int which, boolean down) {
        if (data.eyes().rinne().eyes() == RinneData.Eyes.ONE && which == 2) {
            RinneTrade.press(player, data, down);
        } else if (data.eyes().rinne().eyes() == RinneData.Eyes.ONE) {
            if (down) { // the ring of places is the client's; a bare press opens the last door again
                RinneDoors.ask(player, data, -1);
            }
        } else if (data.eyes().rinne().eyes() == RinneData.Eyes.BOTH) {
            RinneOwn.press(player, data, which - 2, down);
        } else if (down) {
            Rinnegan.tell(player, "message.noirm.rinnegan.no_own");
        }
    }

    /** A key pressed for them, for {@code ticks} (the command's way, and the way of whoever has these eyes and no fingers on keys). */
    public static void use(ServerPlayer player, ShinobiData data, int which, int ticks) {
        press(player, data, which, true);
        RinneClock.later(player.serverLevel(), Math.max(1, ticks), () -> press(player, data, which, false));
    }

    /** Whatever is being held is dropped, unspent. */
    static void letGo(ServerPlayer player) {
        Held held = HELD.remove(player.getUUID());
        if (held != null) {
            if (ARTS.containsKey(held.path)) {
                ARTS.get(held.path).drop(player, held.which);
            }
            if (held.path == RinnePath.PRETA) {
                RinneHunger.open(player, false);
            }
            player.removeEffect(MobEffects.LEVITATION);
            RinneLift.drop(player);
            RinneDread.over(player);
            NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.LET, 0, ""));
            pose(player, "rest", 8);
        }
    }

    private static void release(ServerPlayer player, ShinobiData data, int which) {
        Held held = HELD.get(player.getUUID());
        if (held == null || held.which != which) {
            return;
        }
        if (held.moon != null) {
            letGo(player);
            if (held.moon.isRemoved()) {
                return;
            }
            if (held.ticks < MOON_RISES) {
                pose(player, "fall", 44);
                held.moon.bringDown(aim(player, 90));
            } else if (KeptMoons.of(player.server).moon(player.getUUID()) != null) {
                Rinnegan.tell(player, "message.noirm.rinnegan.moon.one");
            } else {
                pose(player, "moon", 64);
                held.moon.rise(player);
            }
            return;
        }
        PathArt art = ARTS.get(held.path);
        if (art != null) {
            HELD.remove(player.getUUID());
            NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.LET, 0, ""));
            art.release(player, data, which, held.ticks);
            return;
        }
        RinneData rinne = data.eyes().rinne();
        long now = player.level().getGameTime();
        float power = Rinnegan.power(player), rests = Rinnegan.restScale(rinne);
        if (held.path == RinnePath.DEVA && which == 0 && held.ticks > TAP && gathered(held.ticks, great(player, data)) > 0.15f) {
            RinneLift.loose(player, 1f + 1.6f * gathered(held.ticks, great(player, data))); // what hangs there goes with it
        }
        letGo(player);
        if (held.path == RinnePath.PRETA) {
            rinne.rest(held.path, which, now, Math.round(RinneHunger.release(player, data, which) * rests));
            practise(player, rinne, held.path, 1);
        } else if (which == 0) {
            float great = held.ticks <= TAP ? light(player, rinne) : gathered(held.ticks, great(player, data));
            push(player, great, power, Rinnegan.grown(rinne, held.path));
            if (great > 0.6f) {
                com.noirm.world.GreatPower.show(player, 0x9A7BE0, 0.8f + great);
            }
            rinne.rest(held.path, 0, now, Math.round(PUSH_REST * rests));
            practise(player, rinne, held.path, great > 0.5f ? 4 : 1);
        } else if (held.ticks >= MOON && LittleMoon.hasSky(player.serverLevel(), aim(player, 70)) && data.tryConsumeChakra(data.getMaxChakra() * MOON_SHARE)) {
            pose(player, "moon", 64);
            com.noirm.world.GreatPower.show(player, 0x9A7BE0, 2f);
            LittleMoon.call(player, aim(player, 70), power, Rinnegan.grown(rinne, held.path));
            rinne.rest(held.path, 1, now, Math.round(MOON_REST * rests));
            practise(player, rinne, held.path, 6);
        } else {
            if (held.ticks >= MOON) {
                Rinnegan.tell(player, !LittleMoon.hasSky(player.serverLevel(), aim(player, 70)) ? "message.noirm.rinnegan.no_sky" : "message.noirm.jutsu.no_chakra");
            }
            pull(player, power);
            rinne.rest(held.path, 1, now, Math.round(PULL_REST * rests));
            practise(player, rinne, held.path, 1);
        }
        Rinnegan.changed(player, data);
    }

    /** Once a tick for a wearer; (test players have to be ticked by hand). */
    public static void tick(ServerPlayer player, ShinobiData data) {
        ARTS.values().forEach(art -> art.tick(player, data));
        RinneOwn.tick(player, data);
        RinneCentre.tick(player, data);
        Held held = HELD.get(player.getUUID());
        if (held == null) {
            return;
        }
        held.ticks++;
        if (CombatSystem.isStaggered(player) || !data.eyes().isRinneOpen()) {
            letGo(player);
            return;
        }
        if (held.moon != null) {
            if (held.ticks == TAP + 4) {
                pose(player, "seed", 120);
                Rinnegan.tell(player, "message.noirm.rinnegan.moon.hold");
            }
            if (held.ticks > TAP && held.ticks % 9 == 0) {
                Rinnegan.ripple(player.serverLevel(), held.moon.to(), held.moon.radius() * 2.4f, held.moon.radius(), 14, 0.5f, 1.4f, 0xE9E0FF, 0);
            }
            if (held.ticks >= MOON_RISES) {
                release(player, data, held.which);
            }
            return;
        }
        if (ARTS.containsKey(held.path)) {
            if (!ARTS.get(held.path).hold(player, data, held.which, held.ticks)) {
                release(player, data, held.which);
            }
            return;
        }
        if (held.path == RinnePath.PRETA) {
            if (!RinneHunger.hold(player, data, held.which, held.ticks)) {
                release(player, data, held.which);
            }
            return;
        }
        ServerLevel level = player.serverLevel();
        int whole = great(player, data);
        if (held.ticks == TAP + 1) {
            pose(player, held.which == 0 ? "hold" : "seed", held.which == 0 ? whole + 110 : 160);
        }
        if (held.ticks > TAP && held.ticks % 5 == 0 && held.ticks <= whole && !data.tryConsumeChakra(held.which == 0 ? pushCost(data, 5) : HOLD_COST / 4f)) {
            release(player, data, held.which);
            return;
        }
        if (held.which == 0) {
            if (held.ticks > TAP) { // off the ground, slowly, and the land comes along
                gathers(level, player, data, held.ticks, whole);
                player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 6, 0, false, false, false));
                player.fallDistance = 0;
            }
            if (held.ticks > TAP && held.ticks <= whole && held.ticks % 32 == 18) { // the air draws in, from farther and farther away
                float gathers = gathered(held.ticks, whole);
                Rinnegan.ripple(level, player.position().add(0, 1.2, 0), 18f + 60f * gathers, 0.6f, 26 + Math.round(10 * gathers), 0.55f + 0.25f * gathers,
                        1.8f + 1.6f * gathers, RinnePath.DEVA.color(), 0);
                // and a thin ring on the ground says how much of it will go: whoever stands inside can still run
                float edge = GroundWave.reach(gathers, Rinnegan.power(player), Rinnegan.grown(data.eyes().rinne(), RinnePath.DEVA)) * GroundWave.CRATER;
                Rinnegan.ripple(level, ground(player), Math.max(1f, edge - 5f), edge, 34, 0.35f, 0.7f, RinnePath.DEVA.color(), RinnePackets.Ripple.FLAT);
                if (gathers > 0.3f) {
                    Vfx.quake(level, player.position(), 0.15f + 0.4f * gathers, edge * 1.5f);
                }
            }
            if (held.ticks == whole) {
                sound(level, player.position(), NoirmSounds.RINNE_TURN.get(), 1.2f, 0.5f);
            }
            if (held.ticks >= whole + 100) {
                release(player, data, 0);
            }
        } else if (held.ticks == MOON) {
            sound(level, player.position(), NoirmSounds.RINNE_TURN.get(), 1.2f, 0.62f);
            Rinnegan.ripple(level, player.getEyePosition(), 6f, 0.3f, 14, 0.7f, 0.9f, RinnePath.DEVA.color(), 0);
        }
    }

    // ---------------------------------------------------------------- the gods: push

    /** Fifteen seconds in which everybody can see what is coming: dust runs away, things lift, people look up. And before the end, nothing at all. */
    private static void gathers(ServerLevel level, ServerPlayer player, ShinobiData data, int ticks, int whole) {
        float share = Mth.clamp((ticks - TAP) / (float) (whole - TAP), 0f, 1f);
        if (ticks == TAP + 1) {
            RinneLift.begin(level, player, ground(player));
        }
        RinneLift.gathers(player, ticks, share);
        float reach = GroundWave.reach(gathered(ticks, whole), Rinnegan.power(player), Rinnegan.grown(data.eyes().rinne(), RinnePath.DEVA));
        if (share > 0.08f && ticks % 10 == 0) {
            RinneDread.under(level, player, ground(player), Math.max(36, reach * 0.9), 60);
            if (share > 0.2f && share < 0.86f) { // (before the end it is still)
                AlarmBells.ring(level, player.position(), 90, 14);
            }
        }
        if (ticks % 16 == 3) { // the dust is the first to run
            Rinnegan.ripple(level, ground(player), 2f, 12f + 0.5f * reach, 34, 0.25f + 0.35f * share, 0.8f, 0xB9A98C, RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
        }
        if (ticks == whole - 20) { // and then not a sound, for one whole second
            Rinnegan.near(level, player.position(), Math.max(70, reach), new RinnePackets.Omen(RinnePackets.Omen.SILENCE, 26, ""));
        }
    }

    /** Is {@code body} gathering a great push right now? */
    static boolean gathering(LivingEntity body) {
        Held held = HELD.isEmpty() ? null : HELD.get(body.getUUID());
        return held != null && held.path == RinnePath.DEVA && held.which == 0 && held.ticks > TAP + 10 || RinneNpcs.gathers(body);
    }

    /** Lets go of what {@code body} has gathered, for something else, and says how much it was. */
    static float gave(LivingEntity body) {
        if (body instanceof ServerPlayer player && HELD.get(player.getUUID()) != null) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            float great = data == null ? 0.3f : gathered(HELD.get(player.getUUID()).ticks, great(player, data));
            RinneLift.loose(player, 1.4f);
            letGo(player);
            spent(player);
            return great;
        }
        return RinneNpcs.gave(body);
    }

    static float grown(LivingEntity body) {
        return body instanceof ServerPlayer player ? ShinobiCapability.get(player).map(data -> Rinnegan.grown(data.eyes().rinne(), RinnePath.DEVA)).orElse(0f) : 0f;
    }

    /** The push rests, as if it had been used. */
    static void spent(LivingEntity body) {
        if (body instanceof ServerPlayer player) {
            ShinobiCapability.get(player).ifPresent(data -> {
                data.eyes().rinne().rest(RinnePath.DEVA, 0, player.level().getGameTime(), PUSH_REST);
                Rinnegan.changed(player, data);
            });
        }
    }

    /** How much has gathered after {@code ticks}, 0-1: it comes quickly at first, and the last of it takes fifteen seconds. */
    public static float gathered(int ticks) {
        return gathered(ticks, GREAT);
    }

    public static float gathered(int ticks, int whole) {
        return (float) Math.pow(Mth.clamp((ticks - TAP) / (float) (whole - TAP), 0f, 1f), 0.7);
    }

    /** The ticks a great push gathers for somebody with so many of the Gods' rings. */
    public static int great(int rings) {
        return rings >= 3 ? GREAT_FAST : GREAT;
    }

    private static int great(ServerPlayer player, ShinobiData data) {
        return great(RinneMastery.rings(data.eyes().rinne(), RinnePath.DEVA));
    }

    /** What a push is that was only tapped: a shove, and for whoever has the last two rings of the Gods what once took them a breath. */
    private static float light(ServerPlayer player, RinneData rinne) {
        int rings = player.isShiftKeyDown() ? 0 : RinneMastery.rings(rinne, RinnePath.DEVA);
        return rings >= 5 ? 0.24f : rings == 4 ? 0.10f : 0f;
    }

    /** Somebody who gathers a great push: small blows don't stop them ({@code CombatSystem.stagger}). */
    public static boolean firm(LivingEntity body) {
        if (RinneArms.beams(body)) {
            return true;
        }
        Held held = HELD.isEmpty() ? null : HELD.get(body.getUUID());
        return held != null && (ARTS.containsKey(held.path) ? ARTS.get(held.path).firm(held.which, held.ticks)
                : held.path == RinnePath.DEVA && held.which == 0 && held.ticks > TAP);
    }

    /** One hard blow does. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hardBlow(LivingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && firm(player) && event.getSource().getEntity() != null && event.getAmount() >= player.getMaxHealth() * HARD) {
            Held held = HELD.get(player.getUUID());
            if (held == null) {
                RinneArms.cease(player);
            } else {
                letGo(player);
                ShinobiCapability.get(player).ifPresent(data -> data.eyes().rinne().rest(held.path, held.which, player.level().getGameTime(), PUSH_REST));
            }
            CombatSystem.stun(player, 24);
            Rinnegan.tell(player, "message.noirm.rinnegan.broken");
            Rinnegan.ripple(player.serverLevel(), player.position().add(0, 1.2, 0), 5f, 0.3f, 12, 0.8f, 0.7f, 0xC02030, 0);
            sound(player.serverLevel(), player.position(), NoirmSounds.RINNE_TURN.get(), 1.2f, 0.45f);
        }
    }

    private static Vec3 ground(LivingEntity body) {
        return new Vec3(body.getX(), body.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(body.getX()), Mth.floor(body.getZ())) + 0.1, body.getZ());
    }

    /** The chakra {@code ticks} of holding the push take: it is all paid while it gathers, so whoever runs dry lets go of what there is. */
    public static float pushCost(ShinobiData data, int ticks) {
        return data.getMaxChakra() * Mth.lerp(Rinnegan.grown(data.eyes().rinne(), RinnePath.DEVA), GREAT_SHARE, VILLAGE_SHARE) * ticks / (great(RinneMastery.rings(data.eyes().rinne(), RinnePath.DEVA)) - TAP); // (however slowly)
    }

    /** Everything goes away from {@code caster}: a shove when tapped ({@code great} 0), the ground itself when held (1). */
    public static void push(LivingEntity caster, float great, float power) {
        push(caster, great, power, 0f);
    }

    /** {@code grown} (0-1): how far practice has taken the great push, from a hundred blocks of crater to a whole village. */
    public static void push(LivingEntity caster, float great, float power, float grown) {
        if (!(caster.level() instanceof ServerLevel level)) {
            return;
        }
        if (great > 0.25f && RinneClash.meets(level, caster, great, power, grown)) {
            return;
        }
        burst(caster, great, power, grown);
    }

    /** (Nothing is in its way any more.) */
    static void burst(LivingEntity caster, float great, float power, float grown) {
        ServerLevel level = (ServerLevel) caster.level();
        pose(caster, great > 0.15f ? "great" : "push", great > 0.15f ? 40 : 16);
        RinneDread.over(caster);
        Vec3 feet = caster.position();
        double ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(feet.x), Mth.floor(feet.z));
        // over a roof or in a cave the push starts where they stand
        Vec3 at = new Vec3(feet.x, feet.y - ground > 0 && feet.y - ground < 40 ? ground : feet.y, feet.z);
        GroundWave.push(level, caster, at, great, power, grown);
        if (great > 0.15f) { // the ground under them goes too: they hang over the middle of it, and come down slowly
            caster.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 240, 0, false, false, false));
            caster.fallDistance = 0;
        }
        Vec3 heart = caster.position().add(0, 1.1, 0);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new RinneEvents.Pushed(caster, at, great));
        float reach = GroundWave.reach(great, power, grown);
        int color = RinnePath.DEVA.color();
        if (great > 0.15f) {
            Rinnegan.ripple(level, heart, 0.5f, reach * 1.6f, 30 + Math.round(22 * great), 1.5f, 2.2f + 3.2f * great, color, 0);
            Rinnegan.ripple(level, at, 1f, reach * 1.2f, 40 + Math.round(34 * great), 1.1f, 1.6f + 1.6f * great, color, RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
            Rinnegan.ripple(level, heart, 0.2f, reach * 2.6f, 70 + Math.round(30 * great), 0.7f, 6f, 0xE8E0FF, 0);
            Rinnegan.near(level, at, reach * 2, new RinnePackets.Omen(RinnePackets.Omen.SILENCE, 0, "")); // (it is over with the blow, not a moment later)
            sound(level, at, NoirmSounds.RINNE_GREAT_PUSH.get(), 4f + 4f * great, 1f);
            if (great > 0.6f) { // and once more, a good deal lower
                sound(level, at, NoirmSounds.RINNE_GREAT_PUSH.get(), 4f + 4f * great, 0.7f);
            }
            Vfx.quake(level, at, 0.6f + 1.2f * great, reach * 2);
        } else {
            Rinnegan.ripple(level, heart, 0.4f, reach * 1.25f, 13, 1.1f, 1.3f, color, 0);
            Rinnegan.ripple(level, at, 0.5f, reach, 16, 0.8f, 0.8f, color, RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
            sound(level, at, NoirmSounds.RINNE_PUSH.get(), 1.8f, 0.95f + level.random.nextFloat() * 0.1f);
            Vfx.quake(level, at, 0.35f, 14);
        }
    }

    /** The rings have opened in the middle of a fight: off the ground, the arms fly apart, and nobody stands near any more. */
    static void wake(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        double free = level.clip(new ClipContext(player.position().add(0, player.getBbHeight(), 0), player.position().add(0, player.getBbHeight() + 2.9, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation().y - player.getY() - player.getBbHeight() - 0.3;
        Vec3 ground = player.position(), heart = ground.add(0, Math.max(0, free) + 1.1, 0);
        if (free > 0.3) {
            player.teleportTo(ground.x, ground.y + Math.min(2.6, free), ground.z);
        }
        player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 26, 0, false, false, false)); // over the hole for a moment, then slowly down into it
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 150, 0, false, false, false));
        player.fallDistance = 0;
        pose(player, "great", 40);
        GroundWave.wake(level, player, ground);
        int color = RinnePath.DEVA.color();
        Rinnegan.ripple(level, heart, 0.5f, 44f, 26, 1.5f, 3f, color, 0);
        Rinnegan.ripple(level, ground, 1f, 34f, 30, 1.1f, 1.8f, color, RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
        sound(level, ground, NoirmSounds.RINNE_GREAT_PUSH.get(), 5f, 1.1f);
        Vfx.quake(level, ground, 1f, 60);
    }

    // ---------------------------------------------------------------- the gods: pull

    /** Whoever {@code caster} looks at comes to their hand. Returns them, or null. */
    public static LivingEntity pull(LivingEntity caster, float power) {
        if (!(caster.level() instanceof ServerLevel level)) {
            return null;
        }
        pose(caster, "pull", 18);
        Vec3 eye = caster.getEyePosition(), look = caster.getLookAngle();
        LivingEntity victim = looked(caster, PULL_RANGE * Math.min(1.3, power));
        Vec3 end = victim == null ? eye.add(look.scale(12)) : victim.getBoundingBox().getCenter();
        Rinnegan.ripple(level, end, 3.5f, 0.3f, 9, 1f, 0.9f, RinnePath.DEVA.color(), 0);
        Rinnegan.ripple(level, eye.add(look.scale(0.8)), 2.2f, 0.2f, 12, 0.8f, 0.6f, RinnePath.DEVA.color(), 0);
        sound(level, caster.position(), NoirmSounds.RINNE_PULL.get(), 1.6f, 0.95f + level.random.nextFloat() * 0.1f);
        Vfx.line(level, end, eye.add(look.scale(0.9)).add(0, -0.4, 0), new Vfx.Palette(0xFFFFFF, RinnePath.DEVA.color(), 0x2A2140), 0.10f);
        for (Entity loose : level.getEntities(caster, new AABB(eye, eye.add(look.scale(14))).inflate(2.5), e -> e instanceof net.minecraft.world.entity.item.ItemEntity)) {
            loose.setDeltaMovement(caster.position().subtract(loose.position()).scale(0.16).add(0, 0.14, 0));
        }
        if (victim == null) {
            return null;
        }
        draws(level, caster, victim);
        if (RinneMastery.has(caster, RinnePath.DEVA, 1)) { // and with the first ring everybody else before them too
            double range = PULL_RANGE * Math.min(1.3, power);
            foes(level, caster, eye.add(look.scale(range / 2)), range / 2 + 3).stream().filter(e -> e != victim && e.getBoundingBox().getCenter().subtract(eye).normalize().dot(look) > 0.82 && caster.hasLineOfSight(e))
                    .sorted(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(caster))).limit(2 + 2L * rings(caster)).forEach(e -> draws(level, caster, e));
        }
        return victim;
    }

    private static int rings(LivingEntity caster) {
        RinneData rinne = caster instanceof net.minecraft.world.entity.player.Player player ? Rinnegan.data(player) : null;
        return rinne == null ? 2 : RinneMastery.rings(rinne, RinnePath.DEVA);
    }

    /** Is {@code body} on its way to somebody's hand? No trick gets anybody out of that. */
    public static boolean drawn(LivingEntity body) {
        Drawn drawn = DRAWN.isEmpty() ? null : DRAWN.get(body);
        return drawn != null && body.level().getGameTime() <= drawn.until;
    }

    private static void draws(ServerLevel level, LivingEntity caster, LivingEntity victim) {
        Vec3 hand = caster.position().add(caster.getLookAngle().multiply(1, 0, 1).normalize().scale(1.5));
        Vec3 way = hand.subtract(victim.position());
        double far = way.length();
        float heavy = Mth.clamp(pulls(caster) / Math.max(0.6f, victim.getBbWidth() * victim.getBbHeight() * 0.55f), 0.12f, 1f);
        // what it takes to cross that far against the drag of the air
        victim.setDeltaMovement(way.scale(0.2 * heavy).add(0, 0.10 + 0.022 * far * heavy, 0));
        victim.hurtMarked = true;
        victim.hasImpulse = true;
        CombatSystem.stun(victim, 16);
        DRAWN.put(victim, new Drawn(caster, level.getGameTime() + COMING + (long) (far * 0.3)));
        RinneDeed.did(caster, RinneDeed.PULLED, 1);
        if (heavy < 0.35f) { // a mountain doesn't come: you do
            caster.setDeltaMovement(way.scale(-0.16).add(0, 0.25, 0));
            caster.hurtMarked = true;
        }
    }

    /** How much of a body the pull moves as if it were nothing: a person at first, and with practice the tailed beasts themselves. */
    public static float pulls(LivingEntity caster) {
        RinneData rinne = caster instanceof net.minecraft.world.entity.player.Player player ? Rinnegan.data(player) : null;
        float grown = rinne == null ? 0.5f : Rinnegan.grown(rinne, RinnePath.DEVA);
        return 1.6f + 62f * grown * grown * grown;
    }

    /** They are pulled into a blow, not towards somebody: whoever strikes in that moment strikes with both their weights. */
    @SubscribeEvent
    public static void metOnTheWay(LivingHurtEvent event) {
        Drawn drawn = DRAWN.isEmpty() ? null : DRAWN.get(event.getEntity());
        if (drawn == null || !(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        if (level.getGameTime() > drawn.until) {
            DRAWN.remove(event.getEntity());
        } else if (event.getSource().getEntity() == drawn.by && event.getAmount() > 0f) {
            DRAWN.remove(event.getEntity());
            event.setAmount(event.getAmount() * MET);
            Vec3 at = event.getEntity().getBoundingBox().getCenter();
            Rinnegan.ripple(level, at, 0.3f, 6f, 10, 1.2f, 0.8f, RinnePath.DEVA.color(), 0);
            sound(level, at, NoirmSounds.RINNE_PUSH.get(), 1.3f, 1.35f);
            Vfx.quake(level, at, 0.4f, 12);
        }
    }

    // ---------------------------------------------------------------- what they share

    /** The one {@code caster} looks at. */
    public static LivingEntity looked(LivingEntity caster, double range) {
        Vec3 eye = caster.getEyePosition(), end = aim(caster, range);
        Vec3 look = caster.getLookAngle();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(caster.level(), caster, eye, eye.add(look.scale(eye.distanceTo(end) + 0.5)),
                caster.getBoundingBox().expandTowards(look.scale(range)).inflate(1.5), e -> e instanceof LivingEntity && JutsuEffects.isTarget(caster, e), 0.6f);
        return hit == null ? nearest(caster, eye, look, range) : (LivingEntity) hit.getEntity();
    }

    /** Nobody right under the crosshair: whoever is nearest to it, when they are near enough (a hand's width at an arm's length). */
    private static LivingEntity nearest(LivingEntity caster, Vec3 eye, Vec3 look, double range) {
        LivingEntity best = null;
        double least = 1;
        for (LivingEntity body : caster.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, eye.add(look.scale(range))).inflate(3),
                e -> e != caster && e.isAlive() && e.isPickable() && JutsuEffects.isTarget(caster, e))) {
            double along = body.getBoundingBox().getCenter().subtract(eye).dot(look);
            if (along < 0.5 || along > range) {
                continue;
            }
            double off = Math.sqrt(body.getBoundingBox().distanceToSqr(eye.add(look.scale(along)))) / (0.4 + along * AIM);
            if (off < least && caster.hasLineOfSight(body)) {
                least = off;
                best = body;
            }
        }
        return best;
    }

    /** The block {@code caster} looks at, or the point that far away. */
    public static Vec3 aim(LivingEntity caster, double range) {
        Vec3 eye = caster.getEyePosition(), end = eye.add(caster.getLookAngle().scale(range));
        HitResult hit = caster.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        return hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
    }

    static List<LivingEntity> foes(ServerLevel level, LivingEntity caster, Vec3 at, double far) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(far), e -> e != caster && e.isAlive() && e.distanceToSqr(at) < far * far
                && (caster == null || JutsuEffects.isTarget(caster, e)));
    }

    /** Nothing but a line of health on their screen for {@code ticks}. */
    static void quiet(ServerPlayer player, int ticks) {
        NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.QUIET, ticks, ""));
    }

    /** The body moves with it (tools/animgen, "the Rinnegan"). */
    static void pose(LivingEntity body, String what, int ticks) {
        if (RinneNpcs.sitting(body)) { // whoever fights from where they sit lifts a hand, and that is all
            ticks = what.equals("sit") ? ticks : 36;
            what = what.equals("sit") ? what : "sit_hand";
            RinneNpcs.satUntil(body, ticks - 2);
        }
        CombatEffects.play(body, new ResourceLocation(Noirm.MOD_ID, "rinne_" + what), ticks);
    }

    static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** What a body owes for having been lifted out of its own time: nothing (used when somebody leaves). */
    public static void forget(ServerPlayer player) {
        HELD.remove(player.getUUID());
        ARTS.values().forEach(art -> art.forget(player));
        RinneOwn.forget(player);
        RinneMastery.forget(player);
        RinneTrade.forget(player);
    }

    static boolean holding(ServerPlayer player) {
        return HELD.containsKey(player.getUUID()) && ShinobiCapability.get(player).isPresent();
    }
}
