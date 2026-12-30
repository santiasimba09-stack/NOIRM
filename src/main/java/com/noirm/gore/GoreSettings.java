package com.noirm.gore;

import com.noirm.Noirm;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;

/**
 * The player's own gore setting, in {@code config/noirm-client.toml} ({@code goreLevel}): how much
 * of the gore the server sends is shown on this screen. The master switches are the common config's
 * {@code gore.enabled} and {@code gore.intensity} ({@link com.noirm.config.NoirmConfig}, for every
 * world) and the world's {@code noirmGore} rule ({@code /noirm world gore on|off}); this only turns
 * it down.
 * <ul>
 *   <li>{@code OFF}: nothing (no marks, no severed limbs drawn).</li>
 *   <li>{@code MILD} and {@code FULL} (default): dirt, soot, light bruises and severed limbs. Since 0.47.1 the server
 *   sends no blood and no cuts at all (the owner's call, {@link Gore#BLOOD_SHOWN}), so the two look the same; FULL
 *   would add blood on bodies, clothes and the ground if it ever came back.</li>
 * </ul>
 * Forge reloads the file when it changes, even while the game runs.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class GoreSettings {
    public enum Level { OFF, MILD, FULL }

    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.EnumValue<Level> LEVEL;
    /** The level as a plain field, so drawing code reads it for free. */
    private static volatile Level level = Level.FULL;
    /** The NOIRM health bar (wave "feel"): shown in the HUD corner with numbers, and vanilla's hearts hidden. */
    private static final ForgeConfigSpec.BooleanValue HEALTH_BAR;
    private static volatile boolean healthBar = true;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        LEVEL = builder.comment("How much gore you see: OFF, MILD or FULL (dirt, soot, light bruises and lost limbs; there is no blood since 0.47.1).",
                        "The world's noirmGore game rule still decides whether there is any gore at all.")
                .defineEnum("goreLevel", Level.FULL);
        HEALTH_BAR = builder.comment("The NOIRM health bar (top-left, with numbers) instead of vanilla's hearts, which can't show",
                        "hundreds of health. false = vanilla hearts.")
                .define("healthBar", true);
        com.noirm.impact.FeelSettings.define(builder); // shake, flashes, power moments, speed lines (wave 2)
        com.noirm.vfx.VfxSettings.define(builder); // effect intensity and distance (wave 4)
        com.noirm.speed.SpeedSettings.define(builder); // the speed level and its helpers (Senrigan 1)
        SPEC = builder.build();
    }

    private GoreSettings() {}

    /** Called once while the mod loads. */
    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, SPEC, "noirm-client.toml");
    }

    /** The level shown on this screen: this file's {@code goreLevel}, or OFF when the common config turns gore off. */
    public static Level level() {
        return com.noirm.config.NoirmConfig.GORE_ENABLED.get() ? level : Level.OFF;
    }

    /** Anything at all (marks, limbs, drops). */
    public static boolean any() {
        return level() != Level.OFF;
    }

    /** Blood stains on bodies and clothes, and blood on the ground. */
    public static boolean full() {
        return level() == Level.FULL;
    }

    /** Whether the NOIRM health bar replaces vanilla's hearts ({@code healthBar} in noirm-client.toml). */
    public static boolean healthBar() {
        return healthBar;
    }

    /** Sets the level for this session (the file is unchanged); for tests. */
    public static void set(Level value) {
        level = value;
    }

    @SubscribeEvent
    public static void loaded(ModConfigEvent.Loading event) {
        read(event.getConfig());
    }

    @SubscribeEvent
    public static void reloaded(ModConfigEvent.Reloading event) {
        read(event.getConfig());
    }

    private static void read(ModConfig config) {
        if (config.getSpec() == SPEC) {
            level = LEVEL.get();
            healthBar = HEALTH_BAR.get();
            com.noirm.impact.FeelSettings.read();
            com.noirm.vfx.VfxSettings.read();
            com.noirm.speed.SpeedSettings.read();
        }
    }
}
