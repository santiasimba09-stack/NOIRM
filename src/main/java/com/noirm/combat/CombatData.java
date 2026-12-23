package com.noirm.combat;

import com.noirm.Noirm;
import com.noirm.data.CodecJsonLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/**
 * Loads moves and styles from data packs when a world starts and on {@code /reload}, so moves
 * can be tuned by editing JSON without recompiling.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class CombatData {
    /** The style everyone fights with until a master teaches them another. */
    public static final ResourceLocation DEFAULT_STYLE = Noirm.id("basic");

    private static Map<ResourceLocation, CombatMove> moves = Map.of();
    private static Map<ResourceLocation, CombatStyle> styles = Map.of();

    /** The styles in use, worked out once per reload of either file. */
    private record Live(Map<ResourceLocation, CombatStyle> styles, Map<ResourceLocation, ResourceLocation> retired, Map<ResourceLocation, CombatStyle> left) {}

    private static volatile Live live = new Live(null, null, Map.of());

    private CombatData() {}

    public static CombatMove move(ResourceLocation id) {
        return moves.get(id);
    }

    public static CombatStyle style(ResourceLocation id) {
        return styles.get(id);
    }

    /** Every style in use: what can be picked, learned and rolled (the retired ones are left out, {@link RetiredStyles}). */
    public static Map<ResourceLocation, CombatStyle> styles() {
        Live now = live;
        if (now.styles != styles || now.retired != RetiredStyles.all()) {
            Map<ResourceLocation, CombatStyle> left = new java.util.HashMap<>(styles);
            left.keySet().removeIf(RetiredStyles::isRetired);
            live = now = new Live(styles, RetiredStyles.all(), Map.copyOf(left));
        }
        return now.left;
    }

    /** Every loaded style, the archived ones too. */
    public static Map<ResourceLocation, CombatStyle> allStyles() {
        return styles;
    }

    /** Every loaded move id (command suggestions). */
    public static java.util.Set<ResourceLocation> moveIds() {
        return moves.keySet();
    }

    public static int moveCount() {
        return moves.size();
    }

    @SubscribeEvent
    public static void addReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new CodecJsonLoader<>("combat/moves", CombatMove.CODEC, loaded -> moves = loaded));
        event.addListener(new CodecJsonLoader<>("combat/styles", CombatStyle.CODEC, loaded -> styles = loaded));
    }
}
