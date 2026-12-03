package com.noirm.client;

import com.noirm.Noirm;
import com.noirm.world.lands.Sandstorm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/**
 * The Wind lands' sandstorms, seen from the client ({@link Sandstorm} says when): in the dune seas and
 * canyons the fog closes in and turns sandy, and gusts of sand blow past along the wind. Visual only.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class SandstormClient {
    private static final ResourceKey<Biome> DUNES = ResourceKey.create(Registries.BIOME, Noirm.id("wind_dunes"));
    private static final ResourceKey<Biome> CANYONS = ResourceKey.create(Registries.BIOME, Noirm.id("wind_canyons"));
    /** How far you see in the thickest storm (blocks). */
    public static final float STORM_FAR = 40f;
    private static final float[] SAND = {0.85f, 0.71f, 0.49f};
    private static final DustParticleOptions[] GRAINS = {
            new DustParticleOptions(new Vector3f(0.86f, 0.72f, 0.50f), 1.6f),
            new DustParticleOptions(new Vector3f(0.78f, 0.60f, 0.38f), 1.2f),
            new DustParticleOptions(new Vector3f(0.92f, 0.82f, 0.62f), 2.0f)};

    /** The storm as felt where the camera is (eased in and out as you walk into the desert). */
    private static float felt;

    private SandstormClient() {}

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        var biome = mc.level.getBiome(mc.player.blockPosition());
        float target = biome.is(DUNES) || biome.is(CANYONS) ? Sandstorm.strength(mc.level.getGameTime()) : 0f;
        felt += (target - felt) * 0.03f;
        if (felt < 0.05f || !mc.level.canSeeSky(mc.player.blockPosition().above())) {
            return;
        }
        double heading = Sandstorm.heading(mc.level.getGameTime());
        double vx = Math.cos(heading) * 0.55, vz = Math.sin(heading) * 0.55;
        RandomSource random = mc.level.getRandom();
        int grains = (int) (felt * 10);
        for (int i = 0; i < grains; i++) {
            // Upwind of the player, so the grains blow past.
            double x = mc.player.getX() - vx * 20 + (random.nextDouble() - 0.5) * 28;
            double z = mc.player.getZ() - vz * 20 + (random.nextDouble() - 0.5) * 28;
            double y = mc.player.getY() - 1 + random.nextDouble() * 6;
            if (!mc.level.canSeeSky(BlockPos.containing(x, y, z))) {
                continue;
            }
            Particle p = mc.particleEngine.createParticle(GRAINS[random.nextInt(GRAINS.length)], x, y, z, 0, 0, 0);
            if (p != null) {
                p.setParticleSpeed(vx * (0.8 + random.nextDouble() * 0.4), (random.nextDouble() - 0.6) * 0.04, vz * (0.8 + random.nextDouble() * 0.4));
                p.setLifetime(40 + random.nextInt(20));
            }
        }
    }

    @SubscribeEvent
    public static void fog(ViewportEvent.RenderFog event) {
        if (felt < 0.01f || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) {
            return;
        }
        float far = Math.min(event.getFarPlaneDistance(), Mth.lerp(felt, event.getFarPlaneDistance(), STORM_FAR));
        event.setFarPlaneDistance(far);
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), far * 0.05f));
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void colour(ViewportEvent.ComputeFogColor event) {
        if (felt < 0.01f) {
            return;
        }
        float k = felt * 0.8f;
        event.setRed(Mth.lerp(k, event.getRed(), SAND[0]));
        event.setGreen(Mth.lerp(k, event.getGreen(), SAND[1]));
        event.setBlue(Mth.lerp(k, event.getBlue(), SAND[2]));
    }
}
