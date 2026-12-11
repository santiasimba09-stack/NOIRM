package com.noirm.client.vfx;

import com.noirm.Noirm;
import com.noirm.biju.CloakLooks;
import com.noirm.vfx.EffectPackets;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.VfxKind;
import com.noirm.vfx.VfxOptions;
import com.noirm.vfx.VfxSettings;
import com.noirm.vfx.fx.CloakDef;
import com.noirm.vfx.fx.Tones;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * What the client knows about chakra cloaks (docs/WAVE_UNIQUE_RUNS.md wave 4): each entity's {@link CloakLooks.Look}
 * from the server, its tails' physics ({@link TailRig}, stepped every tick), the bursts when a stage changes (the
 * {@code cloak_burst*} effect files, tinted with the beast's colours) and what boils off the cloak (bubbles, sand,
 * steam, embers…). {@link CloakLayer} draws the body, {@link VfxWorld} the tails.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class ClientCloaks {
    static final class State {
        CloakLooks.Look look = CloakLooks.Look.NONE;
        final TailRig rig = new TailRig();
        final int seed;

        State(int id) {
            seed = (id * 2654435761L >>> 16) == 0 ? 1 : (int) ((id * 2654435761L >>> 16) & 0x7FFF);
        }
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static ClientLevel world;

    private ClientCloaks() {}

    public static void look(int entity, CloakLooks.Look look, boolean burst) {
        checkWorld();
        if (!look.visible()) {
            STATES.remove(entity);
            return;
        }
        State state = STATES.computeIfAbsent(entity, State::new);
        state.look = look;
        if (burst && look.cloaked()) {
            burst(entity, look);
        }
    }

    public static CloakLooks.Look of(int entity) {
        State state = STATES.get(entity);
        return state == null ? CloakLooks.Look.NONE : state.look;
    }

    static State state(int entity) {
        return STATES.get(entity);
    }

    static Iterable<Map.Entry<Integer, State>> states() {
        return STATES.entrySet();
    }

    /** The cloak's tones for {@code look} (its beast's file). */
    public static Tones tones(CloakLooks.Look look) {
        return VfxDefs.cloak(look.beast()).tones(look.version(), look.full());
    }

    public static void lash(EffectPackets.Lash lash) {
        State state = STATES.get(lash.entity());
        if (state != null) {
            state.rig.lash(lash.tail(), new Vec3(lash.x(), lash.y(), lash.z()));
        }
    }

    /** A stage change: the shell pops, a ring and sparks (the burst effect for the version, in the beast's colours). */
    static void burst(int entity, CloakLooks.Look look) {
        String id = look.full() ? "cloak_burst_full" : look.version() >= 2 ? "cloak_burst_v2" : "cloak_burst";
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(entity);
        if (e != null) {
            VfxClient.start(id, entity, e.getX(), e.getY(), e.getZ(), tones(look));
        }
    }

    private static void checkWorld() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world) {
            world = mc.level;
            STATES.clear();
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        checkWorld();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused() || STATES.isEmpty()) {
            return;
        }
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        float time = (mc.level.getGameTime() % 24000L) / 20f;
        Iterator<Map.Entry<Integer, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, State> entry = it.next();
            Entity entity = mc.level.getEntity(entry.getKey());
            if (!(entity instanceof LivingEntity living) || !entity.isAlive()) {
                if (entity == null || !entity.isAlive()) {
                    it.remove();
                }
                continue;
            }
            State state = entry.getValue();
            CloakLooks.Look look = state.look;
            if (!look.cloaked()) {
                state.rig.update(living, VfxDefs.FALLBACK, 0, 0, 1f, time);
                continue;
            }
            CloakDef def = VfxDefs.cloak(look.beast());
            VfxSettings.Intensity level = VfxSettings.at(entity.distanceToSqr(eye));
            int links = Math.max(4, Math.round(def.tail().segments() * level.links));
            float scale = living.getBbHeight() / 1.8f;
            state.rig.update(living, def, look.tails(), links, scale, time + state.seed);
            if (!living.isInvisible()) {
                boil(mc.level, living, def, look, level);
            }
        }
    }

    /** What rises off the cloak each tick: the beast's own particles, embers, and in version 2 dark smoke. */
    private static void boil(ClientLevel level, LivingEntity e, CloakDef def, CloakLooks.Look look, VfxSettings.Intensity intensity) {
        RandomSource r = level.random;
        Tones tones = tones(look);
        float rate = (1.2f + 0.35f * look.tails()) * intensity.particles;
        int count = (int) rate + (r.nextFloat() < rate - (int) rate ? 1 : 0);
        double w = e.getBbWidth() * 0.6, h = e.getBbHeight();
        for (int i = 0; i < count; i++) {
            Vec3 at = new Vec3(e.getX() + (r.nextDouble() - 0.5) * w * 2, e.getY() + r.nextDouble() * h, e.getZ() + (r.nextDouble() - 0.5) * w * 2);
            String kind = look.full() ? "ember" : def.particles();
            Vfx.one(level, particle(kind, tones, r), at, velocity(kind, r));
        }
        if (look.version() >= 2 && r.nextFloat() < 0.5f * intensity.particles) {
            Vec3 at = new Vec3(e.getX() + (r.nextDouble() - 0.5) * w, e.getY() + r.nextDouble() * h, e.getZ() + (r.nextDouble() - 0.5) * w);
            Vfx.one(level, new VfxOptions(VfxKind.SOOT, tones.edge(), 0x050505, 0.35f, 0.9f, 26, -0.01f, 0.9f), at, new Vec3(0, 0.04, 0));
        }
        aura(level, e, look, tones, intensity, r);
    }

    /**
     * The old aura, back since 0.47.1 (the owner: "make it more flammy, with the things you did before"): soft glows
     * rising all over the body, more with every tail, flame tongues licking off it, and in version 2 real flames at the
     * feet. Per tick it is half of what the server used to send every other tick.
     */
    private static void aura(ClientLevel level, LivingEntity e, CloakLooks.Look look, Tones tones, VfxSettings.Intensity intensity,
                             RandomSource r) {
        double w = e.getBbWidth() * 0.7, h = e.getBbHeight();
        float glows = (2f + look.tails()) * intensity.particles;
        int n = (int) glows + (r.nextFloat() < glows - (int) glows ? 1 : 0);
        for (int i = 0; i < n; i++) {
            Vec3 at = new Vec3(e.getX() + (r.nextDouble() - 0.5) * w * 2, e.getY() + r.nextDouble() * h, e.getZ() + (r.nextDouble() - 0.5) * w * 2);
            boolean pop = r.nextInt(4) == 0;
            Vfx.one(level, new VfxOptions(VfxKind.GLOW, pop ? tones.core() : tones.mid(), tones.edge(), pop ? 0.18f : 0.28f, 0.05f, 12,
                    -0.02f, 0.9f), at, new Vec3(0, pop ? 0.08 : 0.04, 0));
        }
        float licks = (0.8f + 0.3f * look.tails()) * intensity.particles;
        n = (int) licks + (r.nextFloat() < licks - (int) licks ? 1 : 0);
        for (int i = 0; i < n; i++) {
            Vec3 at = new Vec3(e.getX() + (r.nextDouble() - 0.5) * w * 1.4, e.getY() + (0.2 + r.nextDouble() * 0.75) * h,
                    e.getZ() + (r.nextDouble() - 0.5) * w * 1.4);
            float s = 0.8f + r.nextFloat() * 0.5f;
            Vfx.one(level, new VfxOptions(VfxKind.TONGUE, tones.core(), tones.mid(), 0.2f * s, 0.05f, 10 + r.nextInt(6), -0.03f, 0.9f), at,
                    new Vec3((r.nextDouble() - 0.5) * 0.03, 0.05 + r.nextDouble() * 0.04, (r.nextDouble() - 0.5) * 0.03));
        }
        if (look.version() >= 2 && !look.full() && r.nextFloat() < 0.6f * intensity.particles) {
            level.addParticle(net.minecraft.core.particles.ParticleTypes.FLAME, e.getX() + (r.nextDouble() - 0.5) * 0.6, e.getY() + 0.2,
                    e.getZ() + (r.nextDouble() - 0.5) * 0.6, 0, 0.01, 0);
        }
    }

    /** A particle of {@code kind} in {@code tones} (the kinds of {@link com.noirm.vfx.fx.EffectDef#PARTICLES}). */
    static VfxOptions particle(String kind, Tones tones, RandomSource r) {
        float s = 0.8f + r.nextFloat() * 0.5f;
        return switch (kind) {
            case "bubble" -> new VfxOptions(VfxKind.GLOW, tones.core(), tones.mid(), 0.14f * s, 0.03f, 14 + r.nextInt(8), -0.012f, 0.9f);
            case "sand" -> new VfxOptions(VfxKind.SHARD, tones.mid(), tones.edge(), 0.08f * s, 0.05f, 20 + r.nextInt(10), 0.05f, 0.95f);
            case "steam" -> new VfxOptions(VfxKind.STEAM, 0xF4F4F4, tones.core(), 0.25f * s, 0.7f, 22 + r.nextInt(10), -0.01f, 0.9f);
            case "ember" -> new VfxOptions(VfxKind.SPARK, 0xFFFFFF, tones.core(), 0.07f * s, 0.02f, 16 + r.nextInt(8), -0.02f, 0.9f);
            case "drip" -> new VfxOptions(VfxKind.MAGMA, tones.core(), tones.edge(), 0.1f * s, 0.06f, 18 + r.nextInt(8), 0.08f, 0.96f);
            case "ink" -> new VfxOptions(VfxKind.SOOT, tones.edge(), 0x050208, 0.22f * s, 0.5f, 20 + r.nextInt(8), 0.01f, 0.9f);
            case "spore" -> new VfxOptions(VfxKind.GLOW, tones.core(), tones.mid(), 0.06f * s, 0.02f, 30 + r.nextInt(10), -0.004f, 0.94f);
            case "blue_fire" -> new VfxOptions(VfxKind.TONGUE, tones.core(), tones.mid(), 0.22f * s, 0.05f, 12 + r.nextInt(6), -0.03f, 0.9f);
            default -> new VfxOptions(VfxKind.SPARK, 0xFFFFFF, tones.mid(), 0.09f * s, 0.02f, 12 + r.nextInt(6), 0.03f, 0.88f);
        };
    }

    static Vec3 velocity(String kind, RandomSource r) {
        double sx = (r.nextDouble() - 0.5) * 0.04, sz = (r.nextDouble() - 0.5) * 0.04;
        return switch (kind) {
            case "sand", "drip" -> new Vec3(sx, -0.02, sz);
            case "steam", "ink", "blue_fire" -> new Vec3(sx, 0.05 + r.nextDouble() * 0.03, sz);
            default -> new Vec3(sx, 0.03 + r.nextDouble() * 0.04, sz);
        };
    }

    static int seed(int entity) {
        State state = STATES.get(entity);
        return state == null ? 1 : state.seed;
    }
}
