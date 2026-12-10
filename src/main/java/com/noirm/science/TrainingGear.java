package com.noirm.science;

import com.noirm.Noirm;
import com.noirm.gear.GearItem;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.TrainingSystem;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.UUID;

/**
 * Training gear (docs/WAVE_SCIENCE.md, S1).
 * <ul>
 *   <li><b>Weighted suit</b> (chest): a dial from 1 to {@link #SUIT_MAX} (sneak and use it in your hand). Each level is
 *       −{@link #SUIT_SLOW_PER_LEVEL} speed and +{@link #SUIT_XP_PER_LEVEL} body XP (Taijutsu, Speed, Durability; Vitality
 *       from level {@link #SUIT_VITALITY_FROM}). It doesn't stack with training weights: the higher counts. Take it off
 *       after {@link #DROP_AFTER_TICKS} ticks worn and the weights hit the ground: +{@link #LIGHT_SPEED} speed for
 *       {@link #LIGHT_TICKS} ticks.</li>
 *   <li><b>Chakra drain band</b> (carried, switched on by use): drains {@link #DRAIN_PER_SECOND} of max chakra a second
 *       and multiplies regeneration by {@link #DRAIN_REGEN}; Reserves and CTL XP ×{@link #DRAIN_XP}; every spend counts
 *       as "under pressure". It switches off at zero chakra.</li>
 *   <li><b>Blindfold</b> (head): dodge, parry and perfect-dodge XP ×{@link #BLIND_XP}; the client draws the dark and the
 *       chakra silhouettes.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class TrainingGear {
    public static final int SUIT_MAX = 5;
    public static final float SUIT_SLOW_PER_LEVEL = 0.05f;
    public static final float SUIT_XP_PER_LEVEL = 0.12f;
    public static final int SUIT_VITALITY_FROM = 3;
    public static final int DROP_AFTER_TICKS = 20 * 60 * 5;
    public static final float LIGHT_SPEED = 0.25f;
    public static final int LIGHT_TICKS = 20 * 60;
    public static final float DRAIN_PER_SECOND = 0.02f;
    public static final float DRAIN_REGEN = 0.5f;
    public static final float DRAIN_XP = 1.6f;
    public static final float BLIND_XP = 2f;

    private static final UUID SUIT_ID = UUID.fromString("5be2f0a1-8c47-4d3e-9a1b-6f2c3d4e5a71");
    private static final UUID LIGHT_ID = UUID.fromString("5be2f0a1-8c47-4d3e-9a1b-6f2c3d4e5a72");
    private static final String WORN_TAG = "noirm_suit_ticks", LIGHT_TAG = "noirm_light_until", LAST_LEVEL_TAG = "noirm_suit_level";

    private TrainingGear() {}

    // ---------------------------------------------------------------- the weighted suit

    /** The weighted suit (chest): its dial level lives on the stack ({@code Level}, 1..5). */
    public static final class SuitItem extends GearItem {
        public SuitItem(ArmorMaterial material, Type type, Properties properties) {
            super(material, type, "weighted_suit", properties);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (player.isShiftKeyDown()) {
                if (!level.isClientSide()) {
                    int next = level(stack) % SUIT_MAX + 1;
                    setLevel(stack, next);
                    player.displayClientMessage(Component.translatable("gear.noirm.suit.dial", next, Math.round(next * SUIT_SLOW_PER_LEVEL * 100),
                            String.format(java.util.Locale.ROOT, "%.2f", 1f + next * SUIT_XP_PER_LEVEL)).withStyle(ChatFormatting.GOLD), true);
                    level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_CHAIN, SoundSource.PLAYERS, 0.8f, 0.6f + next * 0.1f);
                }
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
            return super.use(level, player, hand);
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            int lv = level(stack);
            tooltip.add(Component.translatable("gear.noirm.suit.tip", lv, Math.round(lv * SUIT_SLOW_PER_LEVEL * 100),
                    String.format(java.util.Locale.ROOT, "%.2f", 1f + lv * SUIT_XP_PER_LEVEL)).withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("gear.noirm.suit.tip2").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    public static int level(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null || !tag.contains("Level") ? 1 : Math.max(1, Math.min(SUIT_MAX, tag.getInt("Level")));
    }

    public static void setLevel(ItemStack stack, int level) {
        stack.getOrCreateTag().putInt("Level", Math.max(1, Math.min(SUIT_MAX, level)));
    }

    /** The worn suit's level, or 0. */
    public static int suitLevel(Player player) {
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        return chest.getItem() instanceof SuitItem ? level(chest) : 0;
    }

    /** The suit's XP multiplier for {@code stat} (1 without a suit, or for a stat it doesn't train). */
    public static float suitMultiplier(Player player, TrainingSystem.Stat stat) {
        int lv = suitLevel(player);
        boolean trains = stat == TrainingSystem.Stat.TAIJUTSU || stat == TrainingSystem.Stat.SPEED || stat == TrainingSystem.Stat.DURABILITY
                || stat == TrainingSystem.Stat.VITALITY && lv >= SUIT_VITALITY_FROM;
        return lv > 0 && trains ? 1f + lv * SUIT_XP_PER_LEVEL : 1f;
    }

    /** The weights hit the ground: light as a feather. */
    public static void dropWeights(ServerPlayer player) {
        player.getPersistentData().putLong(LIGHT_TAG, player.level().getGameTime() + LIGHT_TICKS);
        player.getPersistentData().putInt(WORN_TAG, 0);
        ServerLevel level = player.serverLevel();
        Vec3 feet = player.position();
        BlockState ground = level.getBlockState(player.blockPosition().below());
        if (!ground.isAir()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), feet.x, feet.y + 0.1, feet.z, 80, 1.2, 0.1, 1.2, 0.2);
        }
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, feet.x, feet.y + 0.2, feet.z, 14, 1.0, 0.1, 1.0, 0.02);
        Vfx.quake(level, feet, 0.6f, 6);
        Vfx.shockwave(level, feet.add(0, 0.05, 0), new Vfx.Palette(0xE8D8B0, 0xB89A68, 0x4A3A28), 3.5f);
        level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.2f, 0.5f);
        level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.4f, 1.6f);
        player.sendSystemMessage(Component.translatable("gear.noirm.suit.dropped").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
    }

    public static boolean light(Player player) {
        return player.getPersistentData().getLong(LIGHT_TAG) > player.level().getGameTime();
    }

    // ---------------------------------------------------------------- the chakra drain band

    /** The chakra drain band: use it to switch it on or off ({@code Active} on the stack). */
    public static final class DrainBandItem extends Item {
        public DrainBandItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!level.isClientSide()) {
                boolean on = !active(stack);
                setActive(stack, on);
                if (on) {
                    ScienceData.usedTech(player, "drain_band");
                }
                player.displayClientMessage(Component.translatable(on ? "gear.noirm.drain.on" : "gear.noirm.drain.off",
                        Math.round(DRAIN_PER_SECOND * 100), DRAIN_XP).withStyle(on ? ChatFormatting.AQUA : ChatFormatting.GRAY), true);
                level.playSound(null, player.blockPosition(), on ? SoundEvents.BEACON_POWER_SELECT : SoundEvents.BEACON_DEACTIVATE,
                        SoundSource.PLAYERS, 0.6f, 1.5f);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }

        @Override
        public boolean isFoil(ItemStack stack) {
            return active(stack);
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("gear.noirm.drain.tip", Math.round(DRAIN_PER_SECOND * 100), DRAIN_XP).withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable(active(stack) ? "gear.noirm.drain.state_on" : "gear.noirm.drain.state_off")
                    .withStyle(active(stack) ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
        }
    }

    public static boolean active(ItemStack stack) {
        return stack.getTag() != null && stack.getTag().getBoolean("Active");
    }

    public static void setActive(ItemStack stack, boolean on) {
        stack.getOrCreateTag().putBoolean("Active", on);
    }

    /** The first switched-on band {@code player} carries, or empty. */
    public static ItemStack activeBand(Player player) {
        for (ItemStack stack : player.getInventory().items) {
            if (stack.getItem() instanceof DrainBandItem && active(stack)) {
                return stack;
            }
        }
        ItemStack off = player.getOffhandItem();
        return off.getItem() instanceof DrainBandItem && active(off) ? off : ItemStack.EMPTY;
    }

    /** XP × this for Reserves and CTL while the band drains (by stat save key). */
    public static float drainMultiplier(ShinobiData data, String statKey) {
        return data.training().drainActive() && ("Reserves".equals(statKey) || "Control".equals(statKey)) ? DRAIN_XP : 1f;
    }

    // ---------------------------------------------------------------- the blindfold

    /** The blindfold (head): fight blind, sense instead of see. */
    public static final class BlindfoldItem extends GearItem {
        public BlindfoldItem(ArmorMaterial material, Type type, Properties properties) {
            super(material, type, "blindfold", properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("gear.noirm.blindfold.tip", BLIND_XP).withStyle(ChatFormatting.GRAY));
        }
    }

    public static boolean blindfolded(Player player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof BlindfoldItem;
    }

    /** Dodge and parry XP × this ({@link #BLIND_XP} blindfolded). */
    public static float blindMultiplier(Player player) {
        return blindfolded(player) ? BLIND_XP : 1f;
    }

    // ---------------------------------------------------------------- ticking

    /** Twice a second for every player (server). */
    public static void tick(ServerPlayer player, ShinobiData data) {
        // The suit: slowness by level; worn time; dropping the weights.
        int lv = suitLevel(player);
        CompoundTag pd = player.getPersistentData();
        int lastLevel = pd.getInt(LAST_LEVEL_TAG);
        if (lv > 0) {
            pd.putInt(WORN_TAG, pd.getInt(WORN_TAG) + 10);
            if (pd.getInt(WORN_TAG) % 1200 == 0) {
                ScienceData.usedTech(player, "weighted_suit");
            }
        } else if (lastLevel > 0) {
            if (pd.getInt(WORN_TAG) >= DROP_AFTER_TICKS) {
                dropWeights(player);
            }
            pd.putInt(WORN_TAG, 0);
        }
        pd.putInt(LAST_LEVEL_TAG, lv);
        modifier(player, SUIT_ID, "noirm_weighted_suit", lv > 0 ? -lv * SUIT_SLOW_PER_LEVEL : 0f);
        boolean light = light(player);
        modifier(player, LIGHT_ID, "noirm_light_as_a_feather", light ? LIGHT_SPEED : 0f);
        if (light && player.tickCount % 20 == 0 && player.getDeltaMovement().horizontalDistanceSqr() > 0.01) {
            player.serverLevel().sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.1, player.getZ(), 2, 0.2, 0.05, 0.2, 0.01);
        }
        // The drain band.
        ItemStack band = activeBand(player);
        boolean draining = !band.isEmpty();
        if (draining) {
            float drain = data.getMaxChakra() * DRAIN_PER_SECOND * 0.5f;
            if (data.getChakra() <= drain) {
                data.setChakra(0f);
                setActive(band, false);
                draining = false;
                player.displayClientMessage(Component.translatable("gear.noirm.drain.empty").withStyle(ChatFormatting.GRAY), true);
                player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.6f, 1.2f);
            } else {
                data.setChakra(data.getChakra() - drain);
                data.training().addChakraSpent(drain); // being drained trains Reserves too
                if (player.tickCount % 40 == 0) {
                    Vfx.burst(player.level(), Vfx.glow(0x6FD4FF, 0x203A80, 0.16f, 0.02f, 16), player.position().add(0, 1.0, 0), 4, 0.35, 0.02);
                }
            }
            data.markPowersDirty();
        }
        data.training().setDrainActive(draining);
    }

    private static void modifier(Player player, UUID id, String name, float amount) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        AttributeModifier current = speed.getModifier(id);
        if (amount == 0f) {
            if (current != null) {
                speed.removeModifier(id);
            }
            return;
        }
        if (current != null && Math.abs(current.getAmount() - amount) < 1e-4) {
            return;
        }
        if (current != null) {
            speed.removeModifier(id);
        }
        speed.addTransientModifier(new AttributeModifier(id, name, amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player && player.tickCount % 10 == 0) {
            ShinobiCapability.get(player).ifPresent(data -> tick(player, data));
        }
    }
}
