package com.noirm.wear;

import com.google.common.base.Suppliers;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.Noirm;
import com.noirm.dojutsu.MangekyoNpcs;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.TailedBeast;
import com.noirm.master.MasterData;
import com.noirm.master.MasterDefinition;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Things to wear that have a story ({@code data/noirm/wear/special.json}): off bosses and the strongest creatures, at the bottom of rare
 * chests, and from a master who has nothing left to teach you. How each looks is written there too ({@code tools/wear/gear_looks.py} reads it).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class SpecialPieces {
    /** Kept with the player: which pieces creatures and masters have given them already (each gives only one). */
    private static final String GIVEN = "NoirmPieces";

    /** Something small a piece does while it is worn. */
    public record Gives(ResourceLocation attribute, double amount, AttributeModifier.Operation how) {}

    /** Where a piece comes from; what isn't so is empty. */
    public record Piece(String id, String mob, String master, List<ResourceLocation> chests, float chance, Gives gives) {}

    private static final Map<String, Piece> ALL = read();
    private static final DeferredRegister<Codec<? extends IGlobalLootModifier>> SERIALIZERS = DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, Noirm.MOD_ID);

    private SpecialPieces() {}

    public static Map<String, Piece> all() {
        return ALL;
    }

    public static ItemStack stack(String id) {
        return new ItemStack(WearItems.get(id));
    }

    private static Map<String, Piece> read() {
        Map<String, Piece> out = new LinkedHashMap<>();
        try (var in = new InputStreamReader(SpecialPieces.class.getResourceAsStream("/data/noirm/wear/special.json"), StandardCharsets.UTF_8)) {
            JsonParser.parseReader(in).getAsJsonObject().entrySet().forEach(e -> {
                JsonObject o = e.getValue().getAsJsonObject(), from = o.getAsJsonObject("from");
                List<ResourceLocation> chests = new ArrayList<>();
                if (from.has("chest")) {
                    from.getAsJsonArray("chest").forEach(c -> chests.add(new ResourceLocation(c.getAsString())));
                }
                Gives gives = null;
                if (o.has("gives")) {
                    JsonArray g = o.getAsJsonArray("gives");
                    gives = new Gives(new ResourceLocation(g.get(0).getAsString()), g.get(1).getAsDouble(),
                            g.get(2).getAsString().equals("mul") ? AttributeModifier.Operation.MULTIPLY_BASE : AttributeModifier.Operation.ADDITION);
                }
                out.put(e.getKey(), new Piece(e.getKey(), from.has("mob") ? from.get("mob").getAsString() : "", from.has("master") ? from.get("master").getAsString() : "",
                        List.copyOf(chests), from.has("chance") ? from.get("chance").getAsFloat() : 1f, gives));
            });
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return out;
    }

    /** The item: it tells its story, and what it does if it does anything. */
    public static final class PieceItem extends WearItem {
        final String id;

        PieceItem(String id) {
            super(Wardrobe.look(id).garments().get(0).garment().id(), new Item.Properties().rarity(Rarity.RARE).fireResistant());
            this.id = id;
        }

        public Gives gives() {
            return ALL.get(id).gives();
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            super.appendHoverText(stack, level, tooltip, flag);
            tooltip.add(Component.translatable(getDescriptionId() + ".story").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            Gives gives = gives();
            Attribute attribute = gives == null ? null : ForgeRegistries.ATTRIBUTES.getValue(gives.attribute());
            if (attribute != null) {
                boolean share = gives.how() != AttributeModifier.Operation.ADDITION || gives.amount() < 0.5;
                tooltip.add(Component.translatable("wear.noirm.gives", ItemStack.ATTRIBUTE_MODIFIER_FORMAT.format(gives.amount() * (share ? 100 : 1)) + (share ? "%" : ""),
                        Component.translatable(attribute.getDescriptionId())).withStyle(ChatFormatting.BLUE));
            }
            if (id.equals("chakra_gloves")) {
                tooltip.add(Component.translatable("wear.noirm.chakra_gloves").withStyle(ChatFormatting.BLUE));
            }
        }
    }

    // ------------------------------------------------------------ who has them

    private static boolean from(LivingEntity who, String mob) {
        return switch (mob) {
            case "" -> false;
            case "mangekyo" -> who instanceof SparringNinja ninja && MangekyoNpcs.hasMangekyo(ninja);
            case "tailed_beast" -> who instanceof TailedBeast;
            default -> String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(who.getType())).equals(mob);
        };
    }

    private static boolean first(Player player, String id) {
        CompoundTag all = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG), given = all.getCompound(GIVEN);
        if (given.getBoolean(id)) {
            return false;
        }
        given.putBoolean(id, true);
        all.put(GIVEN, given);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, all);
        return true;
    }

    @SubscribeEvent
    public static void pieceDrops(LivingDropsEvent event) {
        LivingEntity who = event.getEntity();
        Entity killer = event.getSource().getEntity();
        if (who.level().isClientSide() || !(killer instanceof ServerPlayer player)) {
            return;
        }
        for (Piece piece : ALL.values()) {
            if (from(who, piece.mob()) && who.getRandom().nextFloat() < piece.chance() && first(player, piece.id())) {
                ItemEntity drop = new ItemEntity(who.level(), who.getX(), who.getY() + 0.3, who.getZ(), stack(piece.id()));
                drop.setDefaultPickUpDelay();
                drop.setGlowingTag(true);
                event.getDrops().add(drop);
            }
        }
    }

    /** A master with nothing left to teach gives what they wore. */
    public static void taught(Player player, ShinobiData data, ResourceLocation master, MasterDefinition def) {
        for (Piece piece : ALL.values()) {
            if (!piece.master().equals(master.getPath()) || !def.lessons().stream().allMatch(l -> l.isService() || data.masters().learned(master.toString(), l.id()))
                    || !first(player, piece.id())) {
                continue;
            }
            ItemStack gift = stack(piece.id());
            player.sendSystemMessage(Component.translatable("wear.noirm.master_gives", Component.translatable(def.name()), gift.getDisplayName()).withStyle(ChatFormatting.GOLD));
            if (!player.addItem(gift)) {
                player.drop(gift, false);
            }
        }
    }

    /** Whoever finished with a master before there was anything to give. */
    @SubscribeEvent
    public static void pieceOwed(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ShinobiCapability.get(player).ifPresent(data -> {
                for (Piece piece : ALL.values()) {
                    MasterDefinition def = piece.master().isEmpty() ? null : MasterData.get(Noirm.id(piece.master()));
                    if (def != null) {
                        taught(player, data, Noirm.id(piece.master()), def);
                    }
                }
            });
        }
    }

    // ------------------------------------------------------------ chests

    public static final class Loot extends LootModifier {
        public static final Supplier<Codec<Loot>> CODEC = Suppliers.memoize(() -> RecordCodecBuilder.create(i -> codecStart(i).apply(i, Loot::new)));

        public Loot(LootItemCondition[] conditions) {
            super(conditions);
        }

        @Override
        protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
            for (Piece piece : ALL.values()) {
                if (piece.chests().contains(context.getQueriedLootTableId()) && context.getRandom().nextFloat() < piece.chance()) {
                    loot.add(stack(piece.id()));
                }
            }
            return loot;
        }

        @Override
        public Codec<? extends IGlobalLootModifier> codec() {
            return CODEC.get();
        }
    }

    public static final RegistryObject<Codec<Loot>> LOOT = SERIALIZERS.register("piece_loot", Loot.CODEC);

    public static void register(IEventBus modBus) {
        SERIALIZERS.register(modBus);
    }
}
