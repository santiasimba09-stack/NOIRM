package com.noirm.client;

import com.noirm.creator.PlayerLook;
import com.noirm.entity.NinjaLook;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.VillageMerchant;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * How somebody is built. The two body sliders of the creator ({@link PlayerLook.Dial#WIDTH}, {@link PlayerLook.Dial#MUSCLE}) on Steve's plain boxes: the torso
 * narrower or wider, the arms and legs thinner or thicker, set apart to match (how strong a body is painted: {@code LookLayers}).
 * Ninja and villagers have a build of their own in their look ({@link NinjaLook}). Armor still fits, it's drawn inflated around the same parts. Called once per model pose, after the animation.
 */
public final class BodyShape {
    /** The builds of ninja and villagers by look key: (width + 5) << 8 | muscle + 5. */
    private static final Object2IntOpenHashMap<String> BUILDS = new Object2IntOpenHashMap<>();
    /** What a ninja's painted strength (0 to 3) does to the arms, as a slider's step. */
    private static final int[] MUSCLE = {-2, 0, 2, 4};

    private BodyShape() {}

    private static int build(String key) {
        int known = BUILDS.getOrDefault(key, -1);
        if (known >= 0) {
            return known;
        }
        NinjaLook.Features f = NinjaLook.decode(key);
        int build = (Integer.parseInt(f.or("width", "0")) + 5) << 8 | MUSCLE[Integer.parseInt(f.or("strength", "1"))] + 5;
        if (BUILDS.size() > 512) {
            BUILDS.clear();
        }
        BUILDS.put(key, build);
        return build;
    }

    public static void apply(HumanoidModel<?> model, LivingEntity entity) {
        int width = 0;
        int muscle = 0, arms = 0, legs = 0, core = 0;
        if (entity instanceof Player player) {
            PlayerLook look = PlayerSkins.lookFor(player);
            if (look != null) {
                width = look.dial(PlayerLook.Dial.WIDTH);
                muscle = look.dial(PlayerLook.Dial.MUSCLE);
                arms = look.dial(PlayerLook.Dial.ARMS);
                legs = look.dial(PlayerLook.Dial.LEGS);
                core = look.dial(PlayerLook.Dial.CORE);
            }
        } else {
            String key = entity instanceof SparringNinja ninja ? com.noirm.entity.NinjaLook.drawn(ninja) : entity instanceof VillageMerchant merchant ? VillageMerchantRenderer.lookKey(merchant) : "";
            if (!key.isEmpty()) {
                int build = build(key);
                width = (build >> 8) - 5;
                muscle = (build & 255) - 5;
            }
        }
        shape(model, width, muscle, arms, legs, core);
    }

    static void shape(HumanoidModel<?> model, int width, int muscle) {
        shape(model, width, muscle, 0, 0, 0);
    }

    /** arms, legs, core: what training has put on them, 0 to 5 each. */
    static void shape(HumanoidModel<?> model, int width, int muscle, int arms, int legs, int core) {
        float torso = 1f + 0.020f * width + 0.010f * Math.max(0, muscle) + 0.024f * core + 0.008f * arms;
        float depth = 1f + 0.022f * width + 0.006f * Math.max(0, muscle) + 0.032f * core;
        float arm = 1f + 0.014f * width + 0.024f * muscle + 0.044f * arms;
        float leg = 1f + 0.013f * width + 0.008f * muscle + 0.034f * legs;
        // the model is shared by everyone drawn with it: always set the scales, even back to 1
        model.body.xScale = torso;
        model.body.zScale = depth;
        model.rightArm.xScale = arm;
        model.rightArm.zScale = arm;
        model.leftArm.xScale = arm;
        model.leftArm.zScale = arm;
        model.rightLeg.xScale = leg;
        model.rightLeg.zScale = leg;
        model.leftLeg.xScale = leg;
        model.leftLeg.zScale = leg;
        if (torso != 1f || arm != 1f) {
            float out = (torso - 1f) * 4f + (arm - 1f) * 2f; // the shoulders move with the torso's edge
            model.rightArm.x -= out;
            model.leftArm.x += out;
        }
    }
}
