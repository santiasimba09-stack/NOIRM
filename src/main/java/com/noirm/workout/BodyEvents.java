package com.noirm.workout;

import com.noirm.Noirm;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.training.KillXp;
import com.noirm.training.Supplementary;
import com.noirm.workout.Exercise.Part;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingBreatheEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.SleepFinishedTimeEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The life of a body between the exercises: it rests, eats, sleeps, aches, breathes, and now and then lives through something it shouldn't have. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class BodyEvents {
    /** Ticks for a worn-out part to feel fresh again without sleep. */
    public static final int RECOVERS = 9000;
    /** Under this share of health in a real fight you nearly died; living through it is worth more than weeks of push-ups. */
    public static final float NEARLY = 0.15f;
    /** Ticks after the last blow until it counts as survived, and until it can happen again. */
    public static final int SAFE = 160, AGAIN = 12000;
    /** Limits broken: how often when nearly dead against somebody stronger, and for how long. */
    public static final float LIMIT = 0.10f;
    public static final int LIMIT_TICKS = 300;

    private BodyEvents() {}

    @SubscribeEvent
    public static void bodyTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        ShinobiCapability.get(player).ifPresent(data -> tick(player, data.body()));
    }

    /** One tick (public for tests). */
    public static void tick(ServerPlayer player, Body body) {
        Workouts.tick(player);
        Montage.tick(player);
        ArmWrestle.tick(player);
        Running.tick(player, body);
        TreeRun.tick(player);
        Running.travel(player);
        Sapling.tick(player, body);
        long now = player.level().getGameTime();
        body.foodBefore = player.getFoodData().getFoodLevel();
        if (player.tickCount % 10 == 0) {
            Weights.apply(player);
            Water.tick(player, body);
            peril(player, body, now);
        }
        if (player.tickCount % 20 == 0) {
            Soak.tick(player, body);
            WildPlaces.tick(player, body);
            Onlookers.tick(player, body);
            second(player, body, now);
        }
        if (body.dirty && player.tickCount % 10 == 0) {
            body.dirty = false;
            NoirmNetwork.sendToPlayer(player, new GymPackets.BodySync(body.save()));
        }
    }

    private static void second(ServerPlayer player, Body body, long now) {
        boolean rests = Workouts.of(player) == null && Running.of(player) == null;
        float back = 20f / RECOVERS * (rests ? 1f : 0.25f) * (player.isSleeping() ? 6f : player.isPassenger() ? 1.6f : 1f) * (1f + body.level(Part.LUNGS) * 0.004f);
        boolean changed = false;
        float noon = (player.level().getDayTime() % Body.DAY) / 6000f;
        for (int i = 0; i < body.tired.length; i++) {
            if (body.tired[i] > 0f) {
                body.tired[i] = Math.max(0f, body.tired[i] - back);
                changed = true;
            }
            if (body.sore[i] > 0f && noon >= 1f && noon < 2.2f) {
                body.sore[i] = 0f;
                changed = true;
            }
        }
        body.knuckles = Math.max(0f, body.knuckles - 20f / 24000f);
        if (body.sweatUntil > now && player.isInWaterOrRain()) {
            body.sweatUntil = 0; // washed off
            changed = true;
        }
        long day = Journal.day(player);
        if (body.newestDay != day) {
            boolean first = body.newestDay < 0;
            body.newestDay = day;
            if (!first) {
                Journal.newDay(player, body);
                if (body.lastSlept >= 0 && day - body.lastSlept >= 2) { // no sleep: it goes to waste little by little
                    body.sleep.replaceAll((k, v) -> v * (1f - Gains.SLEEPLESS));
                }
            }
        }
        // what was eaten ahead: it lasts through a long mission
        if (body.stored > 0f && player.getFoodData().getFoodLevel() < 18 && player.tickCount % 40 == 0) {
            float bite = Math.min(1f, body.stored);
            body.stored -= bite;
            player.getFoodData().eat(1, 0.6f);
            changed = true;
        }
        // everything worn all day is work, slowly
        if (player.isSprinting() || player.getDeltaMovement().horizontalDistanceSqr() > 0.004 || Supplementary.fighting(player)) {
            float worn = Weights.ratio(player);
            if (worn > 0.02f) {
                Gains.work(player, "legs", 0.35f * Math.min(1.5f, worn));
                Gains.work(player, "arms", 0.2f * Math.min(1.5f, worn));
                Gains.work(player, "strength", 0.25f * Math.min(1.5f, worn));
            }
            float steel = big(player);
            if (steel > 0f) {
                Gains.work(player, "arms", 0.12f * steel);
                Gains.work(player, "strength", 0.08f * steel);
            }
        }
        if (changed) {
            body.dirty = true;
        }
    }

    /** Great weapons on the back or in the hand are heavy too. */
    private static float big(Player player) {
        float sum = 0f;
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem(), worn(player))) {
            sum += great(stack) ? 1f : 0f;
        }
        return Math.min(2f, sum);
    }

    private static boolean great(ItemStack stack) {
        com.noirm.weapon.Moveset m = com.noirm.weapon.WeaponMoves.movesetFor(stack);
        return m != null && m.heft() == com.noirm.weapon.Moveset.Heft.GREAT;
    }

    private static ItemStack worn(Player player) {
        var data = com.noirm.wear.Wearables.of(player);
        return data == null ? ItemStack.EMPTY : data.get(com.noirm.wear.WearSlot.BACK);
    }

    // ------------------------------------------------------------ nearly dead

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hurtHard(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getSource().getEntity() instanceof LivingEntity by) || by == player || event.getAmount() <= 0f) {
            return;
        }
        Workouts.attacked(player);
        if (Running.of(player) != null) {
            Running.end(player);
        }
        Body body = Body.of(player);
        if (body == null) {
            return;
        }
        float left = player.getHealth() - event.getAmount();
        if (left > player.getMaxHealth() * NEARLY || left <= 0f || !KillXp.isNinja(by) && by.getMaxHealth() < player.getMaxHealth()) {
            return;
        }
        long now = player.level().getGameTime();
        float worth = KillXp.worthFactor(player, by);
        if (body.perilWorth <= 0f && now - body.perilLast > AGAIN) {
            body.perilWorth = Math.max(0.3f, worth);
            if (worth > 1f && player.getRandom().nextFloat() < LIMIT) {
                breakLimit(player, body, now);
            }
        }
        body.perilAt = now;
    }

    private static void breakLimit(ServerPlayer player, Body body, long now) {
        body.limitUntil = now + LIMIT_TICKS;
        body.touch();
        player.displayClientMessage(Component.translatable("message.noirm.gym.limit").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 2f, 1f);
        com.noirm.vfx.Vfx.quake(level, player.position(), 0.35f, 16);
        player.heal(player.getMaxHealth() * 0.12f);
    }

    private static void peril(ServerPlayer player, Body body, long now) {
        if (body.limitUntil > 0 && now > body.limitUntil) { // it is paid for, for two days
            body.limitUntil = 0;
            for (int i = 0; i < body.strainUntil.length; i++) {
                body.strainUntil[i] = now + 2 * Body.DAY;
            }
            body.touch();
            player.displayClientMessage(Component.translatable("message.noirm.gym.limit_paid").withStyle(ChatFormatting.RED), false);
        }
        if (body.perilWorth <= 0f || now - body.perilAt < SAFE || Supplementary.fighting(player) && now - body.perilAt < 1200) {
            return;
        }
        float worth = Mth.clamp(body.perilWorth, 0.3f, 2.5f);
        body.perilWorth = 0f;
        body.perilLast = now;
        if (!player.isAlive() || com.noirm.downed.Downed.isDowned(player)) {
            return;
        }
        survived(player, body, worth);
    }

    /** They lived through it: this is where the big jumps come from. Public for tests. */
    public static void survived(ServerPlayer player, Body body, float worth) {
        body.add("survived", 1);
        player.displayClientMessage(Component.translatable("message.noirm.gym.survived").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        for (String key : new String[] {"strength", "speed", "stamina", "taijutsu", "vitality", "perception", "willpower", "durability"}) {
            float next = com.noirm.training.TrainingSystem.xpToNext(Gains.exact(player, key));
            Gains.give(player, key, next * 0.75f * worth);
        }
        for (Part part : Part.values()) {
            Gains.give(player, part.key(), com.noirm.training.TrainingSystem.xpToNext(body.level(part)) * 0.75f * worth);
        }
        for (Walls.Of of : Walls.Of.values()) {
            Walls.feat(player, of);
        }
        Workouts.golden(player.serverLevel(), player, 40);
        player.level().playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.35f, 0.6f);
    }

    // ------------------------------------------------------------ sleep

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void nightOver(SleepFinishedTimeEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            if (player.isSleeping()) {
                wakes(player, event.getNewTime() / Body.DAY);
            }
        }
    }

    /** A night is over for them: gains land, muscles ache, a card tells. Public for tests. */
    public static List<Gains.Grew> wakes(ServerPlayer player, long day) {
        Body body = Body.of(player);
        if (body == null) {
            return List.of();
        }
        float fed = player.getFoodData().getFoodLevel() + body.stored;
        float quality = (fed >= 14 ? 1.1f : fed >= 6 ? 1f : 0.8f) * (body.soaked(player.level().getGameTime()) ? 1.1f : 1f);
        List<Gains.Grew> grew = Gains.sleep(player, quality);
        for (int i = 0; i < body.tired.length; i++) {
            body.sore[i] = body.tired[i] > 0.45f ? Mth.clamp(body.tired[i], 0f, 1f) : 0f;
            body.tired[i] = 0f;
        }
        body.lastSlept = day;
        body.touch();
        if (!grew.isEmpty() || body.streak > 0) {
            NoirmNetwork.sendToPlayer(player, new GymPackets.Moment("morning", String.valueOf(body.streak), grew.subList(0, Math.min(6, grew.size()))));
        }
        return grew;
    }

    // ------------------------------------------------------------ food

    /** Food in the hand while full: it goes in anyway, for later. */
    @SubscribeEvent
    public static void eatAhead(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        Body body = Body.of(player);
        if (body == null || player.isUsingItem() || player.getAbilities().instabuild || !stack.isEdible() || player.canEat(false)) {
            return;
        }
        FoodProperties food = stack.getFoodProperties(player);
        if (food == null || food.canAlwaysEat() || body.stored >= most(player)) {
            return;
        }
        player.startUsingItem(event.getHand());
        event.setCancellationResult(InteractionResult.CONSUME);
        event.setCanceled(true);
    }

    /** How much they can eat ahead. */
    public static float most(Player player) {
        boolean akimichi = ShinobiCapability.get(player).map(d -> d.identity().hasBlood("akimichi")).orElse(false);
        return akimichi ? Body.STORE_AKIMICHI : Body.STORE;
    }

    @SubscribeEvent
    public static void ate(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.getItem().isEdible()) {
            return;
        }
        FoodProperties food = event.getItem().getFoodProperties(player);
        Body body = Body.of(player);
        if (food == null || body == null) {
            return;
        }
        int points = food.getNutrition(), room = 20 - body.foodBefore;
        if (points > room) {
            float before = body.stored;
            body.stored = Math.min(most(player), body.stored + points - room);
            body.touch();
            if ((int) (before / 10) != (int) (body.stored / 10)) {
                player.displayClientMessage(Component.translatable("message.noirm.gym.stored", Math.round(body.stored), Math.round(most(player))), true);
            }
        }
        Gains.eat(player, points, builds(event.getItem()));
        Dishes.eaten(player, body, event.getItem());
    }

    /** Meat, fish, eggs and beans. */
    public static boolean builds(ItemStack stack) {
        FoodProperties food = stack.getItem().getFoodProperties();
        return food != null && food.isMeat() || stack.is(net.minecraft.tags.ItemTags.FISHES) || stack.is(Dishes.BUILDS);
    }

    // ------------------------------------------------------------ the rest

    @SubscribeEvent
    public static void breathes(LivingBreatheEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.canBreathe()) {
            Body body = Body.of(player);
            if (body != null) {
                event.setConsumeAirAmount(Water.breath(player, body, event.getConsumeAirAmount()));
            }
        }
    }

    /** Strong legs jump a little higher, heavy weights hold you down. */
    @SubscribeEvent
    public static void jumps(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        Body body = Body.of(player);
        if (body == null || player.level().isClientSide() && !player.isLocalPlayer()) {
            return;
        }
        float by = Mth.clamp((body.level(Part.LEGS) - 10f) * 0.0009f, 0f, 0.11f) - Math.min(0.16f, 0.13f * Weights.ratio(player))
                - (LiftEntity.carried(player) == null ? 0f : 0.08f);
        if (Math.abs(by) > 0.001f) {
            player.setDeltaMovement(player.getDeltaMovement().add(0, by, 0));
        }
        if (!player.level().isClientSide()) {
            Gains.work(player, "legs", 0.12f);
            Sapling.jumped(player);
        }
    }

    @SubscribeEvent
    public static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        Mind.gone(event.getEntity());
        Montage.gone(event.getEntity());
        if (event.getEntity() instanceof ServerPlayer player) {
            ArmWrestle.gone(player);
        }
        TreeRun.gone(event.getEntity());
        if (event.getEntity() instanceof ServerPlayer player) {
            Workouts.end(player, false);
            Running.end(player);
            LiftEntity on = LiftEntity.carried(player);
            if (on != null) {
                on.letGo(player, false);
            }
            Workouts.forget(player);
        }
    }

    @SubscribeEvent
    public static void came(PlayerEvent.PlayerLoggedInEvent event) {
        dirty(event.getEntity());
    }

    @SubscribeEvent
    public static void reborn(PlayerEvent.PlayerRespawnEvent event) {
        dirty(event.getEntity());
    }

    @SubscribeEvent
    public static void sees(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer seen) {
            Workouts.Session s = Workouts.of(seen);
            if (s != null) {
                NoirmNetwork.sendToPlayer(viewer, new GymPackets.Show(seen.getId(), s.exercise.id(), s.lift, s.kilos));
            }
        }
    }

    private static void dirty(Player player) {
        Body body = Body.of(player);
        if (body != null) {
            body.touch();
        }
    }
}
