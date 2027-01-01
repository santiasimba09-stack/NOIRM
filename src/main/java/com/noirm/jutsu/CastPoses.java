package com.noirm.jutsu;

import com.noirm.clan.Nature;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import java.util.Set;

/**
 * How the body shows what is coming: over the last seals the jutsu is drawn up its nature's way (fire fills the lungs and leans back,
 * earth lifts both hands), held while more chakra goes in, and let go. Animations {@code draw_X} and {@code let_go_X}
 * ({@code tools/animgen/gen_casts.py}); arts with a body of their own have none.
 */
public final class CastPoses {
    /** The drawing-up takes this many ticks, over the end of the seals. */
    public static final int DRAW = 5;
    private static final int HELD = 120;
    /** These move the body their own way. */
    private static final Set<String> OWN = Set.of("mode", "palms", "rasengan", "dash_strike", "hiraishin", "flicker", "substitution", "rotation", "high_sun", "gentle_gates",
            "caged_bird", "protective_palms", "lion_fists", "lotus", "flurry", "frog_kata", "genjutsu_release", "summoning", "reverse_summoning", "sage_mode", "toad_sage_mode",
            "nature_gathering", "nature_purge", "medic_palm", "scalpel", "scalpel_strike", "fang_over_fang", "two_headed_wolf", "ninken_pack", "blast_fist", "shed_skin", "kusanagi",
            "clone_swap", "hundred_healings", "heal", "healing_field", "extraction", "derangement", "truth_orbs", "snake_hands", "striking_snakes", "eight_branches", "steam_charge");
    private static final Set<String> RAISE = Set.of("wave", "geyser", "sand_tide", "tornado", "dome", "maelstrom", "storm_tide", "equilibrium", "repulsion", "black_sea", "ice_whale", "molten_fists", "iron_gathering", "wooden_hands", "flowering_trees", "deep_forest", "volcano", "falling_mountain", "chains", "chain_lances", "chain_cage", "great_forest");
    private static final Set<String> HEAVEN = Set.of("strike", "rain", "storm_cloud", "needle_rain", "great_sun", "kirin");
    private static final Set<String> SEALS = Set.of("shadow_bind", "shadow_neck_bind", "shadow_stitch", "genjutsu", "mirage", "tree_bind", "evil_sealing", "barrier_dome", "edo_tensei",
            "shadow_clone", "wood_clone", "lightning_clone", "five_seal", "five_unseal", "five_prong", "izanagi", "izanami", "great_barrier", "cover");

    private CastPoses() {}

    /** The way {@code def} is cast; "" for one with its own. */
    public static String of(JutsuDefinition def) {
        String b = def.behavior();
        if (def.isAburame() || def.requires().filter(r -> "mangekyo".equals(r.dojutsu())).isPresent() || OWN.contains(b) || def.chakraFree()) {
            return "";
        }
        if (HEAVEN.contains(b)) {
            return "heaven";
        }
        if (SEALS.contains(b)) {
            return "yin";
        }
        Nature nature = def.nature().orElse(null);
        if (nature == null) {
            return "projectile".equals(b) ? "throw" : "palms";
        }
        if (RAISE.contains(b) && nature != Nature.FIRE) {
            return "raise";
        }
        return switch (nature) {
            case FIRE, LAVA, BOIL -> "fire";
            case WATER -> "water";
            case EARTH -> "projectile".equals(b) ? "throw" : "earth";
            case LIGHTNING, STORM -> "lightning";
            case WIND, SCORCH -> "wind";
            case ICE -> "ice";
            case WOOD -> "wood";
            case DUST -> "dust";
            case YIN, YIN_YANG -> "yin";
            case EXPLOSION -> "throw";
            case MAGNET -> "raise";
            case YANG -> "palms";
        };
    }

    static boolean draw(LivingEntity caster, JutsuDefinition def) {
        String way = of(def);
        if (way.isEmpty()) {
            return false;
        }
        JutsuCaster.castAnimation(caster, "draw_" + way, HELD);
        return true;
    }

    /** The release; false: this one has none, use the plain push. */
    static boolean letGo(LivingEntity caster, JutsuDefinition def) {
        String way = of(def);
        if (way.isEmpty()) {
            return false;
        }
        JutsuCaster.castAnimation(caster, com.noirm.Noirm.id("let_go_" + way), ticks(way));
        return true;
    }

    private static int ticks(String way) {
        return switch (way) {
            case "fire", "dust" -> 23;
            case "water", "ice" -> 21;
            case "earth", "yin", "raise" -> 27;
            case "wood" -> 29;
            case "heaven" -> 25;
            default -> 19;
        };
    }
}
