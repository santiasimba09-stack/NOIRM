package com.noirm.vfx;

import com.noirm.biju.CloakLooks;
import com.noirm.vfx.fx.CloakDef;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * How strongly a beast cloak's flames burn right now (the owner, 2026-12-14: "make it so it can vary, so we can attach it
 * to the later work: a chakra pool for the bijū and a limiter for the chakra mode"). {@code client/vfx/CloakLayer} draws the shroud
 * from a {@link Drive}; nothing else about the look decides how hard it burns.
 *
 * <p>Today the drive comes from what the client already knows: the stage and how many tails are out ({@code power}), and
 * whether the wearer is fighting ({@code battle}, eased in and out by {@code client/vfx/ClientCloaks}). The later systems plug in
 * through {@link #source}: a bijū chakra pool would scale {@code power} by how full the pool is, and a chakra-mode
 * limiter would cap it. Replace or wrap the source; don't touch the renderer.
 */
public final class AuraDrive {
    /**
     * @param power  0–1: how much chakra is pouring out (scales the flames' reach and how solid they are)
     * @param battle 0–1: calm (0) to fighting (1): how hard they flicker
     */
    public record Drive(float power, float battle) {
        public static final Drive NONE = new Drive(0f, 0f);

        public Drive {
            power = Mth.clamp(power, 0f, 1f);
            battle = Mth.clamp(battle, 0f, 1f);
        }
    }

    /** What decides a wearer's drive. */
    @FunctionalInterface
    public interface Source {
        Drive drive(LivingEntity wearer, CloakLooks.Look look, float battle);
    }

    /** The default: power from the tails out of the beast's total (a floor so one tail still shows), full mode at the top. */
    public static final Source DEFAULT = (wearer, look, battle) -> {
        if (!look.cloaked()) {
            return Drive.NONE;
        }
        float tails = look.beast() <= 0 ? 0f : look.tails() / (float) look.beast();
        float power = look.full() ? 1f : Math.max(0.35f, 0.35f + 0.65f * tails) * (look.version() >= 2 ? 1f : 0.9f);
        return new Drive(power, battle);
    };

    /** The source in use. The bijū chakra pool and the chakra-mode limiter will set this (wrapping {@link #DEFAULT}). */
    public static Source source = DEFAULT;

    private AuraDrive() {}

    public static Drive of(LivingEntity wearer, CloakLooks.Look look, float battle) {
        return source.drive(wearer, look, battle);
    }

    /** How hard {@code flame} flickers with {@code drive}: between its calm and its battle value. */
    public static float flicker(CloakDef.Flame flame, Drive drive) {
        return Mth.lerp(drive.battle(), flame.calm(), flame.battle());
    }

    /** How far {@code flame} stands off the skin with {@code drive} (a weak flow hugs the body). */
    public static float reach(CloakDef.Flame flame, Drive drive) {
        return flame.reach() * (0.55f + 0.45f * drive.power()) * (1f + 0.2f * drive.battle());
    }

    /** How solid {@code flame} is with {@code drive}. */
    public static float alpha(CloakDef.Flame flame, Drive drive) {
        return flame.alpha() * (0.7f + 0.3f * drive.power());
    }
}
