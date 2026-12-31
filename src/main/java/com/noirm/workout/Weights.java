package com.noirm.workout;

import com.noirm.registry.NoirmItems;
import com.noirm.training.TrainingSystem;
import com.noirm.wear.WardrobeData;
import com.noirm.wear.WearSlot;
import com.noirm.wear.Wearables;
import com.noirm.world.ground.Craters;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Weights under the clothes, on wrists, ankles and chest: any number of kilos. You are slower and jump lower by how heavy they are for you, everything you do with
 * your body teaches more, and they count in every push-up. One key and they fall: the ground breaks, everybody near stops for a second, and you move as you really can.
 */
public final class Weights {
    /** Speed lost when they weigh as much as you can press once, and never more than this. */
    public static final float SLOW = 0.42f, SLOWEST = 0.65f;
    /** The body's stats learn faster by this, in the same measure, and at most this much. */
    public static final float TEACH = 1.2f, TEACH_MAX = 1f;
    /** Enemies this near see them fall. */
    public static final double SEEN = 16;
    private static final UUID SLOW_ID = UUID.fromString("7a4c2e19-3b5d-4f6a-8c7e-1d2f3a4b5c6e");

    private Weights() {}

    /** Kilos {@code player} wears. */
    public static float worn(Player player) {
        WardrobeData data = Wearables.of(player);
        ItemStack stack = data == null ? ItemStack.EMPTY : data.get(WearSlot.WEIGHTS);
        return stack.getItem() instanceof WeightsItem ? WeightsItem.kilos(stack) : 0f;
    }

    /** Worn kilos against what they press once: 0 none, 1 as much as they can. */
    public static float ratio(Player player) {
        float worn = worn(player);
        return worn <= 0f ? 0f : worn / Load.press(Load.whole(player));
    }

    /** What the body's stats learn more by. */
    public static float teaches(Player player, TrainingSystem.Stat stat) {
        boolean body = stat == TrainingSystem.Stat.SPEED || stat == TrainingSystem.Stat.TAIJUTSU || stat == TrainingSystem.Stat.DURABILITY;
        float worn = body ? 1f + Math.min(TEACH_MAX, TEACH * ratio(player)) : 1f;
        return Math.max(worn, com.noirm.science.TrainingGear.suitMultiplier(player, stat)); // the weighted suit: the higher counts
    }

    /** Speed for what they wear and what they carry. */
    public static float slowed(Player player) {
        float by = SLOW * ratio(player);
        LiftEntity on = LiftEntity.carried(player);
        if (on != null) {
            by += 0.12f + 0.5f * Mth.clamp(on.kilos() / Math.max(1f, Load.most(player, Exercise.get("carry"))), 0f, 1f);
        }
        return Math.min(SLOWEST, by);
    }

    /** Puts it into their speed (twice a second, and when something changes). */
    public static void apply(Player player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        float by = slowed(player);
        Body body = Body.of(player);
        if (body != null) {
            long now = player.level().getGameTime();
            if (body.strained(Exercise.Part.LEGS, now)) {
                by = Math.min(0.7f, by + 0.15f);
            }
        }
        AttributeModifier old = speed.getModifier(SLOW_ID);
        if (old != null && Math.abs(old.getAmount() + by) < 0.002) {
            return;
        }
        speed.removeModifier(SLOW_ID);
        if (by > 0.002f) {
            speed.addTransientModifier(new AttributeModifier(SLOW_ID, "noirm_heavy", -by, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    /** Off with them, now. */
    public static boolean drop(ServerPlayer player) {
        WardrobeData data = Wearables.of(player);
        float kilos = worn(player), heavy = ratio(player);
        if (data == null || kilos <= 0f) {
            player.displayClientMessage(Component.translatable("message.noirm.weights.none"), true);
            return false;
        }
        ItemStack stack = data.get(WearSlot.WEIGHTS);
        data.set(WearSlot.WEIGHTS, ItemStack.EMPTY);
        apply(player);
        ServerLevel level = player.serverLevel();
        ItemEntity item = new ItemEntity(level, player.getX(), player.getY() + 0.3, player.getZ(), stack);
        item.setDeltaMovement(0, 0, 0);
        item.setPickUpDelay(60);
        item.setGlowingTag(false);
        level.addFreshEntity(item);
        Vec3 at = player.position();
        level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, Mth.clamp(0.4f + heavy, 0.4f, 1.6f), 0.5f);
        level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, Mth.clamp(heavy, 0.15f, 1f), 0.6f);
        com.noirm.vfx.Vfx.quake(level, at, Mth.clamp(0.25f + 0.6f * heavy, 0.2f, 0.9f), 24);
        var ground = level.getBlockState(player.getOnPos());
        if (player.onGround() && !ground.isAir()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x, at.y + 0.1, at.z, 60, 0.7, 0.1, 0.7, 0.35);
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, at.y + 0.1, at.z, 8, 0.8, 0.05, 0.8, 0.02);
            Craters.dig(level, at.add(0, -0.3, 0), Mth.clamp(1f + 2.6f * heavy, 1f, 4.5f), 1.2f, Craters.Kind.SLAM);
        }
        com.noirm.combat.CombatEffects.play(player, com.noirm.Noirm.id("gym_drop_weights"), 18);
        int saw = 0;
        for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(SEEN), m -> m.isAlive() && (m instanceof Enemy || m.getTarget() == player || m instanceof com.noirm.entity.SparringNinja))) {
            mob.getLookControl().setLookAt(player, 90f, 90f);
            if (mob.getTarget() == player) {
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20 + (int) (15 * Math.min(1f, heavy)), 6, false, false));
                mob.getNavigation().stop();
                boolean weaker = mob.getMaxHealth() < player.getMaxHealth() * 0.6f;
                if (weaker) { // the weak ones step back
                    Vec3 away = mob.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.45);
                    mob.setDeltaMovement(mob.getDeltaMovement().add(away.x, 0.12, away.z));
                    mob.hurtMarked = true;
                }
                level.sendParticles(weaker ? ParticleTypes.SPLASH : ParticleTypes.ANGRY_VILLAGER, mob.getX(), mob.getEyeY() + 0.35, mob.getZ(), weaker ? 6 : 1, 0.15, 0.05, 0.15, 0);
            }
            saw++;
        }
        Body body = Body.of(player);
        if (body != null) {
            body.add("weights_dropped", 1);
        }
        player.displayClientMessage(Component.translatable(saw > 0 ? "message.noirm.weights.dropped_seen" : "message.noirm.weights.dropped", LiftEntity.kilos(kilos))
                .withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    /** The weights themselves. Used in the hand they go on; crouching with iron in the other hand makes them heavier, without it lighter. */
    public static final class WeightsItem extends Item {
        public static final float START = 10f, STEP = 5f;

        public WeightsItem(Properties properties) {
            super(properties);
        }

        public static float kilos(ItemStack stack) {
            return stack.hasTag() && stack.getTag().contains("Kilos") ? Mth.clamp(stack.getTag().getFloat("Kilos"), 1f, 100_000f) : START;
        }

        public static ItemStack of(float kilos) {
            ItemStack stack = new ItemStack(NoirmItems.TRAINING_WEIGHTS.get());
            stack.getOrCreateTag().putFloat("Kilos", kilos);
            return stack;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!player.isShiftKeyDown()) {
                return Wearables.putOn(player, hand);
            }
            ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            float add = other.is(Items.IRON_INGOT) || other.is(Items.IRON_BLOCK) || other.is(Items.GOLD_INGOT) || other.is(Items.GOLD_BLOCK) || other.is(Items.NETHERITE_INGOT) ? LiftEntity.adds(other) : 0f;
            float now = kilos(stack);
            if (add > 0f) {
                now += add;
                if (!player.getAbilities().instabuild) {
                    other.shrink(1);
                }
            } else if (now > STEP) {
                now -= STEP;
                if (!level.isClientSide() && !player.getAbilities().instabuild) {
                    player.getInventory().placeItemBackInInventory(new ItemStack(Items.IRON_INGOT));
                }
            } else {
                return InteractionResultHolder.pass(stack);
            }
            stack.getOrCreateTag().putFloat("Kilos", now);
            player.playSound(SoundEvents.CHAIN_PLACE, 1f, 0.8f);
            player.displayClientMessage(Component.translatable("message.noirm.gym.now_weighs", LiftEntity.kilos(now)), true);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.literal(LiftEntity.kilos(kilos(stack))).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("tooltip.noirm.weights.1").withStyle(ChatFormatting.DARK_GRAY));
            lines.add(Component.translatable("tooltip.noirm.weights.2").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
