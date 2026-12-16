package com.noirm.chakra;

import com.noirm.clan.Lineage;
import com.noirm.clan.Nature;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.traits.Perk;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * <b>Chakra identity</b> (docs/WAVE_UNIQUE_RUNS.md, wave 5): what your chakra feels like to others. A rolled
 * <b>texture</b> (smooth, jagged, heavy, cold, warm, electric; rare abyssal, radiant and regal ones come with a black,
 * white or gold colour) and <b>quality</b> (thin, dense, dark, pure), each with a small perk ({@link ChakraLooks});
 * a <b>strength</b> for each born nature (weak, normal, strong: ×0.85, ×1, ×1.15 on its affinity); and a <b>shade</b>
 * from −100 (dark) to +100 (bright) that hatred and peace move. Past {@link #TURN} the quality turns dark or pure; it
 * comes back past {@link #RETURN}. The colour itself stays in the blood ({@code Lineage.chakraColor}); the shade tints it.
 *
 * <p>Players keep it in {@code ShinobiData} ("ChakraIdentity"); NPC ninjas in their persistent data ({@link #of(SparringNinja)}).
 * It is rolled once: at the end of the creator, at an older character's login, or the first time an NPC needs it.
 */
public final class ChakraIdentity {
    public static final float TURN = 60f, RETURN = 30f, MAX_SHADE = 100f;
    public static final float WEAK = 0.85f, STRONG = 1.15f;
    /** Strength roll: weak, normal, strong. */
    public static final float WEAK_CHANCE = 0.25f, STRONG_CHANCE = 0.25f;
    /** Ninjas a player remembers meeting (for sensing), at most. */
    public static final int KNOWN_MAX = 48;
    static final String NPC_KEY = "NoirmChakra";

    private boolean rolled;
    private String texture = "";
    private String quality = "";
    private String bornQuality = "";
    private float shade;
    /** A rare colour (black, white, gold) that overrides the blood's (0 = the blood's own). */
    private int color;
    private final EnumMap<Nature, Integer> strengths = new EnumMap<>(Nature.class);
    private final Set<UUID> known = new LinkedHashSet<>();
    private int changes;
    /** A rare shaped aura this character was born with ("" most people; docs/WAVE_UNIQUE_RUNS.md wave 6). */
    private String shape = "";
    /** Whether {@link #shape} has been rolled (identities from before 0.48.0 roll it on first sight). */
    private boolean shapeRolled;

    public boolean rolled() {
        return rolled;
    }

    public String texture() {
        return texture;
    }

    public String quality() {
        return quality;
    }

    public String bornQuality() {
        return bornQuality;
    }

    public float shade() {
        return shade;
    }

    public int color() {
        return color;
    }

    /** The shaped aura ({@code data/noirm/aura/shapes/<id>.json}) this character was born with, "" for none. */
    public String shape() {
        return shape;
    }

    public boolean shapeRolled() {
        return shapeRolled;
    }

    public void setShape(String id) {
        shape = id == null ? "" : id;
        shapeRolled = true;
        changes++;
    }

    /** Rolls the shaped aura (one in twenty get one). */
    public void rollShape(RandomSource random) {
        setShape(com.noirm.aura.AuraShapes.roll(random));
    }

    public int changes() {
        return changes;
    }

    /** −1 weak, 0 normal, 1 strong. */
    public int strength(Nature nature) {
        return strengths.getOrDefault(nature, 0);
    }

    public Map<Nature, Integer> strengths() {
        return strengths;
    }

    public void setTexture(String id) {
        texture = id == null ? "" : id;
        rollShape(random);
        rolled = true;
        changes++;
    }

    public void setQuality(String id) {
        quality = id == null ? "" : id;
        bornQuality = quality;
        rolled = true;
        changes++;
    }

    public void setColor(int rgb) {
        color = rgb & 0xFFFFFF;
        changes++;
    }

    public void setStrength(Nature nature, int strength) {
        int s = Mth.clamp(strength, -1, 1);
        if (s == 0) {
            strengths.remove(nature);
        } else {
            strengths.put(nature, s);
        }
        changes++;
    }

    /**
     * Sets the shade. Returns +1 if the quality just turned pure, −1 if it turned dark, 2 if it came back to the born
     * quality, 0 if nothing turned.
     */
    public int setShade(float value) {
        shade = Mth.clamp(value, -MAX_SHADE, MAX_SHADE);
        changes++;
        String before = quality;
        if (shade <= -TURN && !ChakraLooks.DARK.equals(quality)) {
            quality = ChakraLooks.DARK;
        } else if (shade >= TURN && !ChakraLooks.PURE.equals(quality)) {
            quality = ChakraLooks.PURE;
        } else if (Math.abs(shade) < RETURN && !quality.equals(bornQuality)) {
            quality = bornQuality;
        }
        if (quality.equals(before)) {
            return 0;
        }
        return ChakraLooks.DARK.equals(quality) && !ChakraLooks.DARK.equals(bornQuality) ? -1
                : ChakraLooks.PURE.equals(quality) && !ChakraLooks.PURE.equals(bornQuality) ? 1 : 2;
    }

    public Set<UUID> known() {
        return known;
    }

    /** Remembers a ninja you fought (the oldest is forgotten past {@link #KNOWN_MAX}). */
    public void meet(UUID id) {
        known.remove(id);
        known.add(id);
        while (known.size() > KNOWN_MAX) {
            known.remove(known.iterator().next());
        }
    }

    // ---------------------------------------------------------------- rolling

    /** Rolls a fresh identity: texture (biased by {@code natures}), quality, a strength per nature. */
    public void roll(RandomSource random, Map<Nature, Float> natures) {
        ChakraLooks.Texture rare = ChakraLooks.rollRare(random);
        String tex;
        if (rare != null) {
            tex = ChakraLooks.idOf(rare);
            color = rare.colour();
        } else {
            tex = ChakraLooks.rollTexture(random, natures.keySet());
            color = 0;
        }
        texture = tex;
        quality = ChakraLooks.rollQuality(random);
        bornQuality = quality;
        shade = ChakraLooks.quality(quality).map(ChakraLooks.Quality::shade).orElse(0f);
        strengths.clear();
        for (Nature n : natures.keySet()) {
            float r = random.nextFloat();
            if (r < WEAK_CHANCE) {
                strengths.put(n, -1);
            } else if (r >= 1f - STRONG_CHANCE) {
                strengths.put(n, 1);
            }
        }
        rolled = true;
        changes++;
    }

    /** A player's identity rolls (the creator's end, an older character's login): natures from their blood. */
    public static void roll(Player player, ShinobiData data) {
        ChakraIdentity id = data.chakraIdentity();
        id.roll(player.getRandom(), data.identity().natures());
        if (id.color() != 0) {
            data.identity().setChakraColor(id.color()); // a rare colour lives in the blood like any other
        }
        data.markDirty();
        data.markPowersDirty();
    }

    // ---------------------------------------------------------------- reading

    /** Any character's identity (null for anything without one, or not rolled). */
    public static ChakraIdentity of(LivingEntity entity) {
        if (entity instanceof Player player) {
            return ShinobiCapability.get(player).map(ShinobiData::chakraIdentity).filter(ChakraIdentity::rolled).orElse(null);
        }
        if (entity instanceof SparringNinja ninja) {
            ChakraIdentity id = of(ninja);
            return id.rolled() ? id : null;
        }
        return null;
    }

    /** An NPC ninja's identity, rolled the first time (once it has a clan, never on the game-test server). */
    public static ChakraIdentity of(SparringNinja ninja) {
        CompoundTag data = ninja.getPersistentData();
        ChakraIdentity id = new ChakraIdentity();
        if (data.contains(NPC_KEY)) {
            id.load(data.getCompound(NPC_KEY));
            return id;
        }
        if (!ninja.level().isClientSide() && !ninja.clanId().isEmpty() && ninja.getServer() != null
                && !(ninja.getServer() instanceof net.minecraft.gametest.framework.GameTestServer)) {
            id.roll(ninja.getRandom(), ninja.blood().natures());
            save(ninja, id);
        }
        return id;
    }

    /** Writes an NPC's identity back. */
    public static void save(SparringNinja ninja, ChakraIdentity id) {
        ninja.getPersistentData().put(NPC_KEY, id.save());
        com.noirm.traits.Perks.forget(ninja);
    }

    /** Adds the texture's and quality's perks to {@code totals} (nothing if not rolled). */
    public static void contribute(EnumMap<Perk, Float> totals, ChakraIdentity id) {
        if (id == null || !id.rolled()) {
            return;
        }
        ChakraLooks.texture(id.texture()).ifPresent(t -> add(totals, t.modifiers()));
        ChakraLooks.quality(id.quality()).ifPresent(q -> add(totals, q.modifiers()));
    }

    private static void add(EnumMap<Perk, Float> totals, Map<String, Float> modifiers) {
        modifiers.forEach((key, amount) -> {
            Perk perk = Perk.byKey(key);
            if (perk != null) {
                totals.merge(perk, amount, perk.kind() == Perk.Kind.FLAG ? Math::max : Float::sum);
            }
        });
    }

    /** The multiplier a nature's strength puts on a character's affinity (1 when unknown). */
    public static float strengthScale(LivingEntity entity, Nature nature) {
        ChakraIdentity id = of(entity);
        if (id == null) {
            return 1f;
        }
        int s = id.strength(nature);
        return s < 0 ? WEAK : s > 0 ? STRONG : 1f;
    }

    /** The colour others see: the blood's (or a rare one), tinted by the shade. 0 = no colour of one's own. */
    public static int displayColor(LivingEntity entity) {
        ChakraIdentity id = of(entity);
        int base = id != null && id.color() != 0 ? id.color() : Lineage.of(entity).map(Lineage::chakraColor).orElse(0);
        return base == 0 || id == null ? base : shaded(base, id.shade());
    }

    /** A player's colour as others see it, from their data (the HUD). */
    public static int displayColor(ShinobiData data) {
        ChakraIdentity id = data.chakraIdentity();
        int base = id.rolled() && id.color() != 0 ? id.color() : data.identity().chakraColor();
        return base == 0 || !id.rolled() ? base : shaded(base, id.shade());
    }

    /** A colour darkened (shade below 0) or brightened (above 0). */
    public static int shaded(int rgb, float shade) {
        if (Math.abs(shade) < 1f) {
            return rgb;
        }
        int to = shade < 0 ? 0x0A0012 : 0xFFFFFF;
        float t = Math.abs(shade) / MAX_SHADE * (shade < 0 ? 0.55f : 0.45f);
        int r = Math.round(Mth.lerp(t, (rgb >> 16) & 0xFF, (to >> 16) & 0xFF));
        int g = Math.round(Mth.lerp(t, (rgb >> 8) & 0xFF, (to >> 8) & 0xFF));
        int b = Math.round(Mth.lerp(t, rgb & 0xFF, to & 0xFF));
        return (r << 16) | (g << 8) | b;
    }

    /** "cold, dense, pale blue": how sensing describes a character's chakra. */
    public static MutableComponent describe(LivingEntity entity) {
        ChakraIdentity id = of(entity);
        if (id == null) {
            return Component.translatable("chakra.noirm.signature.plain");
        }
        return describe(id, displayColor(entity));
    }

    public static MutableComponent describe(ChakraIdentity id, int color) {
        return Component.translatable("chakra.noirm.signature", Component.translatable("chakra.noirm.texture." + id.texture()),
                Component.translatable("chakra.noirm.quality." + id.quality()),
                Component.translatable(ChakraColours.nameKey(color)).withStyle(s -> s.withColor(color == 0 ? 0x9AD8FF : color)));
    }

    /** "weak", "normal", "strong" for screens and chat. */
    public static MutableComponent strengthName(int s) {
        return Component.translatable("chakra.noirm.strength." + (s < 0 ? "weak" : s > 0 ? "strong" : "normal"))
                .withStyle(s < 0 ? ChatFormatting.RED : s > 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY);
    }

    // ---------------------------------------------------------------- saving

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Rolled", rolled);
        tag.putString("Texture", texture);
        tag.putString("Quality", quality);
        tag.putString("Born", bornQuality);
        tag.putFloat("Shade", shade);
        tag.putInt("Color", color);
        CompoundTag s = new CompoundTag();
        strengths.forEach((n, v) -> s.putInt(n.getSerializedName(), v));
        tag.put("Strengths", s);
        ListTag list = new ListTag();
        known.forEach(u -> list.add(StringTag.valueOf(u.toString())));
        tag.put("Known", list);
        tag.putString("Shape", shape);
        tag.putBoolean("ShapeRolled", shapeRolled);
        return tag;
    }

    public void load(CompoundTag tag) {
        rolled = tag.getBoolean("Rolled");
        texture = tag.getString("Texture");
        quality = tag.getString("Quality");
        bornQuality = tag.contains("Born") ? tag.getString("Born") : quality;
        shade = tag.getFloat("Shade");
        color = tag.getInt("Color");
        strengths.clear();
        CompoundTag s = tag.getCompound("Strengths");
        for (Nature n : Nature.values()) {
            if (s.contains(n.getSerializedName())) {
                strengths.put(n, Mth.clamp(s.getInt(n.getSerializedName()), -1, 1));
            }
        }
        shape = tag.getString("Shape");
        shapeRolled = tag.getBoolean("ShapeRolled");
        known.clear();
        for (Tag t : tag.getList("Known", Tag.TAG_STRING)) {
            try {
                known.add(UUID.fromString(t.getAsString()));
            } catch (IllegalArgumentException ignored) {
                // a bad entry is skipped
            }
        }
        changes++;
    }
}
