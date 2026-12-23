package com.noirm.genjutsu;

import com.noirm.Noirm;
import com.noirm.dojutsu.EyeData;
import com.noirm.dojutsu.EyeGrowth;
import com.noirm.dojutsu.Sharingan;
import com.noirm.player.ShinobiCapability;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Locale;

/**
 * What your genjutsu looks like from inside (the owner: "four looks"): crows, falling petals, sinking in black water, a
 * village under a red moon. Each opens with another stage of the eyes; a ninja always uses its own.
 */
public enum GenjutsuLook {
    CROWS(1, "sharingan_crows"), PETALS(2, "falling_petals"), WATER(3, "black_water"), MOON(4, "red_moon_village");

    private final int stage;
    private final ResourceLocation scene;

    GenjutsuLook(int stage, String scene) {
        this.stage = stage;
        this.scene = Noirm.id(scene);
    }

    /** 1-3 tomoe, 4 the Mangekyō. */
    public int stage() {
        return stage;
    }

    public ResourceLocation scene() {
        return scene;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public boolean open(EyeData eyes) {
        return stage <= (eyes.hasMangekyo() ? 4 : eyes.sharinganStage());
    }

    public static GenjutsuLook byKey(String key) {
        for (GenjutsuLook look : values()) {
            if (look.key().equals(key)) {
                return look;
            }
        }
        return null;
    }

    /** The look {@code caster} casts with. */
    public static GenjutsuLook of(LivingEntity caster) {
        if (caster instanceof Player player) {
            EyeData eyes = ShinobiCapability.get(player).map(d -> d.eyes()).orElse(null);
            GenjutsuLook look = eyes == null ? CROWS : values()[Math.floorMod(eyes.growth().look(), values().length)];
            return eyes != null && look.open(eyes) ? look : CROWS;
        }
        return caster == null ? CROWS : values()[Math.floorMod(caster.getUUID().hashCode(), Math.max(1, Math.min(4, Sharingan.activeStage(caster) + 1)))];
    }

    /** The scene for {@code jutsu}: only the Sharingan's own genjutsu takes the caster's look. */
    static ResourceLocation sceneOf(LivingEntity caster, ResourceLocation jutsu, ResourceLocation usual) {
        ResourceLocation own = of(caster).scene();
        return Sharingan.GENJUTSU.equals(jutsu) && GenjutsuScenes.get(own) != null ? own : usual;
    }

    /** Another of the four, for the dream under a dream. */
    static ResourceLocation another(ResourceLocation scene, RandomSource random) {
        GenjutsuLook look = values()[random.nextInt(values().length)];
        return look.scene.equals(scene) ? values()[(look.ordinal() + 1) % values().length].scene : look.scene;
    }
}
