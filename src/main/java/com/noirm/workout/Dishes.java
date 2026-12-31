package com.noirm.workout;

import com.noirm.Noirm;
import com.noirm.workout.Exercise.Part;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BowlFoodItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.RegistryObject;

/** What a body that trains eats: a table of dishes, some of them special. Icons {@code tools/foodgen}, recipes beside them. */
public final class Dishes {
    /** Meat, fish, eggs, beans: what muscles are made of. */
    public static final TagKey<Item> BUILDS = TagKey.create(Registries.ITEM, Noirm.id("builds_muscle"));

    /** What a special dish does besides feeding. */
    public enum Special {
        NONE,
        /** So hot it hurts; for half a day training teaches a third more. */
        FIRE,
        /** Aching muscles forget it. */
        SOOTHES,
        /** Strains heal twice as fast. */
        MENDS,
        /** A third of all tiredness gone. */
        WAKES,
        /** Everybody at the table eats. */
        SHARED,
        /** All that waited for food comes in, and a bit more. */
        BUILDER,
        /** The next night counts for more. */
        DREAMS,
        /** A mountain of it: feeds for days. */
        MOUNTAIN,
        /** Lungs open for a while: deep breath under water, long runs. */
        LUNGS
    }

    /** One dish. */
    public record Dish(String id, int food, float saturation, boolean bowl, boolean builds, Special special) {}

    public static final Map<String, Dish> ALL = new LinkedHashMap<>();
    public static final Map<String, RegistryObject<Item>> ITEMS = new LinkedHashMap<>();

    static {
        dish("boiled_egg", 4, 0.8f, false, true, Special.NONE);
        dish("rolled_omelette", 6, 0.8f, false, true, Special.NONE);
        dish("fried_chicken", 9, 0.8f, false, true, Special.NONE);
        dish("chicken_skewer", 7, 0.8f, false, true, Special.NONE);
        dish("grilled_eel", 9, 1.0f, false, true, Special.WAKES);
        dish("sashimi", 6, 0.7f, false, true, Special.NONE);
        dish("salmon_rice_ball", 7, 0.8f, false, true, Special.NONE);
        dish("tofu", 4, 0.6f, false, true, Special.NONE);
        dish("green_beans", 3, 0.6f, false, true, Special.NONE);
        dish("gyoza", 7, 0.8f, false, true, Special.NONE);
        dish("takoyaki", 6, 0.7f, false, true, Special.NONE);
        dish("cabbage_pancake", 9, 0.8f, false, true, Special.NONE);
        dish("mochi", 5, 0.7f, false, false, Special.NONE);
        dish("sweet_potato", 6, 0.8f, false, false, Special.NONE);
        dish("melon_bread", 6, 0.6f, false, false, Special.NONE);
        dish("buckwheat_noodles", 10, 0.8f, true, false, Special.LUNGS);
        dish("thick_noodles", 11, 0.8f, true, false, Special.NONE);
        dish("miso_soup", 5, 0.8f, true, true, Special.SOOTHES);
        dish("beef_bowl", 13, 1.0f, true, true, Special.NONE);
        dish("cutlet_bowl", 14, 1.0f, true, true, Special.NONE);
        dish("egg_on_rice", 10, 1.0f, true, true, Special.BUILDER);
        dish("winter_stew", 12, 1.1f, true, true, Special.SHARED);
        dish("snapping_turtle_soup", 10, 1.1f, true, true, Special.MENDS);
        dish("red_bean_soup", 7, 0.8f, true, true, Special.DREAMS);
        dish("fire_curry", 13, 1.1f, true, true, Special.FIRE);
        dish("meat_mountain", 20, 1.2f, true, true, Special.MOUNTAIN);
        dish("honey_lemons", 4, 0.9f, false, false, Special.WAKES);
        dish("giant_drumstick", 16, 1.1f, false, true, Special.NONE);
    }

    private Dishes() {}

    private static void dish(String id, int food, float saturation, boolean bowl, boolean builds, Special special) {
        ALL.put(id, new Dish(id, food, saturation, bowl, builds, special));
    }

    /** Called by the item registry with its own way to register. */
    public static void register(java.util.function.BiFunction<String, Supplier<Item>, RegistryObject<Item>> register) {
        for (Dish d : ALL.values()) {
            ITEMS.put(d.id, register.apply(d.id, () -> {
                FoodProperties.Builder food = new FoodProperties.Builder().nutrition(d.food).saturationMod(d.saturation);
                if (d.builds) {
                    food.meat();
                }
                Item.Properties props = new Item.Properties().food(food.build());
                return d.bowl ? new Bowl(props.stacksTo(16), d) : new Plate(props, d);
            }));
        }
    }

    private static void tell(Dish d, List<Component> lines) {
        if (d.special != Special.NONE) {
            lines.add(Component.translatable("dish.noirm." + d.special.name().toLowerCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.GOLD));
        }
        if (d.builds) {
            lines.add(Component.translatable("dish.noirm.builds").withStyle(ChatFormatting.GRAY));
        }
    }

    static final class Plate extends Item {
        private final Dish dish;

        Plate(Properties properties, Dish dish) {
            super(properties);
            this.dish = dish;
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
            tell(dish, lines);
        }
    }

    static final class Bowl extends BowlFoodItem {
        private final Dish dish;

        Bowl(Properties properties, Dish dish) {
            super(properties);
            this.dish = dish;
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
            tell(dish, lines);
        }
    }

    /** What the special ones do. */
    static void eaten(ServerPlayer player, Body body, ItemStack stack) {
        Dish d = stack.getItem() instanceof Plate p ? p.dish : stack.getItem() instanceof Bowl b ? b.dish : null;
        if (d != null) {
            does(player, body, d.special);
        }
    }

    public static void does(ServerPlayer player, Body body, Special special) {
        long now = player.level().getGameTime();
        ServerLevel level = player.serverLevel();
        switch (special) {
            case NONE -> {}
            case FIRE -> {
                body.fuel = 0.35f;
                body.fuelUntil = now + 12000;
                player.setSecondsOnFire(2);
                level.sendParticles(ParticleTypes.FLAME, player.getX(), player.getEyeY() - 0.1, player.getZ(), 14, 0.15, 0.05, 0.15, 0.05);
                level.playSound(null, player.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.7f, 1.2f);
            }
            case SOOTHES -> java.util.Arrays.fill(body.sore, 0f);
            case MENDS -> {
                for (int i = 0; i < body.strainUntil.length; i++) {
                    if (body.strainUntil[i] > now) {
                        body.strainUntil[i] = now + (body.strainUntil[i] - now) / 2;
                    }
                }
            }
            case WAKES -> {
                for (Part part : Part.values()) {
                    body.setTired(part, body.tired(part) - 0.33f);
                }
            }
            case SHARED -> {
                for (ServerPlayer other : level.getEntitiesOfClass(ServerPlayer.class, player.getBoundingBox().inflate(6), o -> o != player)) {
                    other.getFoodData().eat(8, 0.8f);
                    Gains.eat(other, 8, true);
                }
                for (var ninja : level.getEntitiesOfClass(com.noirm.entity.SparringNinja.class, player.getBoundingBox().inflate(6), n -> com.noirm.ally.Crew.sameSide(player, n))) {
                    ninja.heal(ninja.getMaxHealth() * 0.3f);
                    level.sendParticles(ParticleTypes.HEART, ninja.getX(), ninja.getEyeY() + 0.4, ninja.getZ(), 2, 0.2, 0.1, 0.2, 0);
                }
            }
            case BUILDER -> Gains.eat(player, Gains.MEAL, true);
            case DREAMS -> body.sleep.replaceAll((k, v) -> v * 1.2f);
            case MOUNTAIN -> {
                body.stored = Math.min(BodyEvents.most(player), body.stored + 25);
                Gains.eat(player, Gains.MEAL, true);
            }
            case LUNGS -> player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WATER_BREATHING, 600, 0, false, false));
        }
        body.touch();
    }
}
