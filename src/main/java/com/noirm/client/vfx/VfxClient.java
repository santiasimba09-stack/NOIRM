package com.noirm.client.vfx;

import com.noirm.Noirm;
import com.noirm.vfx.EffectPackets;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.VfxSettings;
import com.noirm.vfx.fx.EffectDef;
import com.noirm.vfx.fx.Tones;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Effect files playing right now (docs/WAVE_UNIQUE_RUNS.md wave 4): started by the server ({@link EffectPackets.Play})
 * or by the client itself (cloak bursts). Their particles are thrown here, tick by tick; their rings and halos are
 * drawn by {@link VfxWorld}; their shells, flames and pops on a body by {@link CloakLayer}. Also answers
 * {@code /noirm vfx} (the settings live in this client's config).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class VfxClient {
    /** One effect playing: where, since when, in which colours (null: the file's own). */
    static final class Active {
        final String id;
        final EffectDef def;
        final int entity;
        double x, y, z;
        final long start;
        final Tones tint;

        Active(String id, EffectDef def, int entity, double x, double y, double z, long start, Tones tint) {
            this.id = id;
            this.def = def;
            this.entity = entity;
            this.x = x;
            this.y = y;
            this.z = z;
            this.start = start;
            this.tint = tint;
        }

        Tones tones(EffectDef.Layer layer) {
            return tint != null ? tint : layer.colors();
        }

        /** 0–1 through {@code layer} at {@code age} ticks, or -1 when it isn't showing. */
        float progress(EffectDef.Layer layer, float age) {
            float local = age - layer.delay();
            int life = layer.life(def.duration());
            if (local < 0 || local > life) {
                return -1f;
            }
            return local / life;
        }
    }

    static final List<Active> ACTIVE = new ArrayList<>();
    private static final int MAX_ACTIVE = 96;

    private VfxClient() {}

    public static void play(EffectPackets.Play packet) {
        start(packet.effect(), packet.entity(), packet.x(), packet.y(), packet.z(), packet.tint() < 0 ? null : tones(packet.tint()));
    }

    /** Three tones from one colour: a light core, the colour, a dark edge. */
    public static Tones tones(int rgb) {
        return new Tones(Chakra.lerp(rgb, 0xFFFFFF, 0.6f), rgb, Chakra.lerp(rgb, 0x000000, 0.7f));
    }

    public static boolean start(String id, int entity, double x, double y, double z, Tones tint) {
        Minecraft mc = Minecraft.getInstance();
        EffectDef def = VfxDefs.effect(id);
        if (def == null || mc.level == null) {
            if (mc.player != null && def == null) {
                mc.player.displayClientMessage(Component.translatable("message.noirm.vfx.missing", id).withStyle(ChatFormatting.RED), false);
            }
            return false;
        }
        if (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.remove(0);
        }
        ACTIVE.add(new Active(id, def, entity, x, y, z, mc.level.getGameTime(), tint));
        return true;
    }

    /** How much the shell on {@code entity} is swollen by pop layers right now (1 = not at all). */
    static float pop(int entity, float time) {
        float best = 1f;
        for (Active a : ACTIVE) {
            if (a.entity != entity) {
                continue;
            }
            float age = time - a.start;
            for (EffectDef.Layer layer : a.def.layers()) {
                if (!layer.type().equals("pop")) {
                    continue;
                }
                float p = a.progress(layer, age);
                if (p >= 0) {
                    // a quick swell, then it settles with a little wobble
                    float swell = p < 0.15f ? p / 0.15f : (float) (Math.exp(-(p - 0.15f) * 5f) * Math.cos((p - 0.15f) * 14f));
                    best = Math.max(best, 1f + (layer.size() - 1f) * Math.max(0f, swell));
                }
            }
        }
        return best;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ACTIVE.clear();
            return;
        }
        if (mc.isPaused() || ACTIVE.isEmpty()) {
            return;
        }
        long now = mc.level.getGameTime();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        RandomSource r = mc.level.random;
        ACTIVE.removeIf(a -> now - a.start > a.def.duration() || now < a.start - 200);
        for (Active a : ACTIVE) {
            Entity e = a.entity >= 0 ? mc.level.getEntity(a.entity) : null;
            if (e != null && a.def.follow()) {
                a.x = e.getX();
                a.y = e.getY();
                a.z = e.getZ();
            }
            float height = e == null ? 1.8f : e.getBbHeight();
            VfxSettings.Intensity level = VfxSettings.at(eye.distanceToSqr(a.x, a.y, a.z));
            long age = now - a.start;
            for (EffectDef.Layer layer : a.def.layers()) {
                if (!layer.type().equals("particles") || layer.count() <= 0) {
                    continue;
                }
                int life = layer.life(a.def.duration());
                long local = age - layer.delay();
                if (local < 0 || local >= life) {
                    continue;
                }
                // spread the count over the layer's life (all at once when it lasts a tick or two)
                float perTick = layer.count() * level.particles / Math.max(1, Math.min(life, 4));
                if (local >= 4) {
                    continue;
                }
                int n = (int) perTick + (r.nextFloat() < perTick - (int) perTick ? 1 : 0);
                Tones tones = a.tones(layer);
                for (int i = 0; i < n; i++) {
                    Vec3 at = new Vec3(a.x + (r.nextDouble() - 0.5) * 0.6, a.y + height * (0.2 + 0.6 * r.nextDouble()), a.z + (r.nextDouble() - 0.5) * 0.6);
                    Vec3 dir = new Vec3(r.nextGaussian(), r.nextGaussian() * 0.5 + 0.3, r.nextGaussian()).normalize();
                    Vfx.one(mc.level, ClientCloaks.particle(layer.kind(), tones, r), at, dir.scale(0.25 * layer.speed() * (0.5 + r.nextDouble())));
                }
            }
        }
    }

    /** {@code /noirm vfx ...}: show, list, or change a setting, answering in chat. */
    public static void option(String option, String value) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        switch (option) {
            case "show" -> {
                mc.player.displayClientMessage(Component.translatable("message.noirm.vfx.show",
                        Component.translatable("vfx.noirm.intensity." + VfxSettings.intensity().id()), VfxSettings.distance())
                        .withStyle(ChatFormatting.GOLD), false);
                return;
            }
            case "list" -> {
                List<String> ids = new ArrayList<>();
                VfxDefs.effectIds().forEach(ids::add);
                mc.player.displayClientMessage(Component.translatable("message.noirm.vfx.list", ids.size(), String.join(", ", ids))
                        .withStyle(ChatFormatting.GOLD), false);
                return;
            }
            default -> {
            }
        }
        if (VfxSettings.set(option, value)) {
            mc.player.displayClientMessage(Component.translatable("message.noirm.vfx.set", option, value).withStyle(ChatFormatting.GREEN), false);
        } else {
            mc.player.displayClientMessage(Component.translatable("message.noirm.vfx.bad", option, value).withStyle(ChatFormatting.RED), false);
        }
    }
}
