package com.noirm.heart;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.ally.Trait;
import com.noirm.chakra.ChakraEvents;
import com.noirm.dojutsu.SharinganAwakening;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.HeartData.Path;
import com.noirm.living.origin.Parents;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.world.village.BuiltVillages;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The Uchiha feel harder than other people (docs/WAVE_BOTH_EYES.md): what they love they love without measure, and what is
 * taken from them turns to hatred by the same measure (ch. 619). Both make the eyes stronger. Hatred also thickens and
 * darkens the chakra (a sensor said it of Sasuke, ch. 480-488), until the heart tips over and a choice has to be made; love
 * comes to the rescue: when one of yours is about to fall, your eyes burn brighter than they ever did for yourself.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Heart {
    /** What moves a heart: hatred. */
    public static final float CREW_DIED = 22f, FAMILY_DIED = 34f, HOME_ATTACKED = 14f, EYE_LOST = 16f, OWN_CLAN = 18f, BETRAYED = 20f, CLAN_GONE = 45f;
    /** And love. */
    public static final float SAVED = 6f, SPARED = 4f, FRIEND_MADE = 4f, MEAL = 3f, TOGETHER = 0.8f, WOUND_TENDED = 3f;
    /** The quiet warmth of one day (meals, time together) is worth at most this. */
    static final float WARM_DAY = 16f;
    /** How far anyone but an Uchiha feels all this. */
    static final float OTHERS = 0.35f;
    /** A full heart of either kind makes the eyes this much stronger; the dark adds its own. */
    public static final float FULL = 0.15f, DARK = 0.30f, KNEW_THE_DARK = 0.10f;
    /** When one of yours is about to fall. */
    public static final float SURGE = 0.35f, SURGE_LOVE = 25f, SURGE_HEALTH = 0.35f;
    static final int SURGE_TICKS = 200, SURGE_REST = 1600;
    /** Full hatred makes the chakra this much thicker (more of it). */
    public static final float THICKER = 0.25f, THICK_DARK = 0.15f;
    /** Days before a heart that held is asked again. */
    static final int ASK_AGAIN = 3;
    /** The way back: this many saved, this many spared. */
    public static final int BACK_SAVED = 5, BACK_SPARED = 3;

    private Heart() {}

    /** Uchiha blood, or their eyes. */
    public static boolean blood(ShinobiData data) {
        return SharinganAwakening.hasBlood(data) || data.eyes().sharinganStage() > 0;
    }

    public static HeartData of(Player player) {
        return ShinobiCapability.get(player).map(d -> d.eyes().heart()).orElse(null);
    }

    static long day(Player player) {
        return player.level().getDayTime() / 24000L;
    }

    // ---------------------------------------------------------------- feeling

    /** Something was taken from {@code player}. The more they loved, the more they hate. */
    public static void hate(Player player, float amount, String why) {
        ShinobiData data = data(player);
        if (data == null) {
            return;
        }
        HeartData heart = data.eyes().heart();
        float felt = amount * (blood(data) ? 1f + 0.5f * heart.love() / HeartData.MAX : OTHERS);
        heart.setHate(heart.hate() + felt);
        heart.deed(why, true, day(player));
        if (!why.equals("crew_died")) { // that one already darkens it (Crew.onDeath)
            ChakraEvents.shift(player, data, -felt * 0.45f);
        }
        data.markPowersDirty();
        if (player instanceof ServerPlayer p) {
            if (felt >= 8f) {
                p.displayClientMessage(Component.translatable("heart.noirm.darker").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC), true);
                p.playNotifySound(net.minecraft.sounds.SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 0.8f, 0.7f);
            }
            tips(p, data);
        }
    }

    /** Something good; it also takes a little of the hatred away. */
    public static void love(Player player, float amount, String why) {
        ShinobiData data = data(player);
        if (data == null) {
            return;
        }
        HeartData heart = data.eyes().heart();
        float felt = amount * (blood(data) ? 1f : OTHERS);
        heart.setLove(heart.love() + felt);
        heart.setHate(heart.hate() - felt * (heart.isDark() ? 0.3f : 0.9f));
        if (why != null) {
            heart.deed(why, false, day(player));
        }
        ChakraEvents.shift(player, data, felt * 0.35f);
        data.markPowersDirty();
    }

    /** The small warmth of an ordinary day: it only goes so far. */
    public static void warm(Player player, float amount, String why) {
        HeartData heart = of(player);
        if (heart != null) {
            float left = heart.warmth(day(player), amount, WARM_DAY);
            if (left > 0) {
                love(player, left, why);
            }
        }
    }

    private static ShinobiData data(Player player) {
        return player == null || player.level().isClientSide() || player instanceof FakePlayer ? null : ShinobiCapability.get(player).orElse(null);
    }

    // ---------------------------------------------------------------- what it gives

    /** How much stronger the heart makes {@code entity}'s eyes: 1 = no more than they are. */
    public static float power(LivingEntity entity) {
        HeartData heart = entity instanceof Player player ? of(player) : null;
        if (heart == null) {
            return 1f;
        }
        return 1f + FULL * Math.max(heart.hate(), heart.love()) / HeartData.MAX + (heart.isDark() ? DARK : heart.path() == Path.RETURNED ? KNEW_THE_DARK : 0f)
                + (surging(entity) ? SURGE : 0f);
    }

    /** Someone they love is about to fall, and their eyes burn for it. */
    public static boolean surging(LivingEntity entity) {
        HeartData heart = entity instanceof Player player ? of(player) : null;
        return heart != null && heart.surgeUntil > entity.level().getGameTime();
    }

    /** Dark chakra is thick: there is more of it. */
    public static float chakraScale(ShinobiData data) {
        HeartData heart = data.eyes().heart();
        return blood(data) ? 1f + THICKER * Math.max(0f, heart.hate() - 20f) / 80f + (heart.isDark() ? THICK_DARK : 0f) : 1f;
    }

    /** Whether a sensor shivers at it. */
    public static boolean cold(Player player) {
        HeartData heart = of(player);
        return heart != null && (heart.isDark() || heart.hate() >= 60f && heart.hate() > heart.love());
    }

    // ---------------------------------------------------------------- the choice

    /** A heart full of hatred, more than of love, with a Mangekyō open to it: it has to choose. */
    static boolean tips(ServerPlayer player, ShinobiData data) {
        HeartData heart = data.eyes().heart();
        if (heart.path() != Path.OPEN || heart.hate() < HeartData.MAX || heart.love() >= heart.hate() || !blood(data) || !data.eyes().hasMangekyo()
                || day(player) - heart.askedDay() < ASK_AGAIN || Asks.waiting(player)) {
            return false;
        }
        heart.setAskedDay(day(player));
        Asks.ask(player, Asks.Mood.DARK, Component.translatable("heart.noirm.ask.title"),
                List.of(Component.translatable("heart.noirm.ask.1"), Component.translatable("heart.noirm.ask.2"), Component.translatable("heart.noirm.ask.3")),
                List.of(Component.translatable("heart.noirm.ask.dark"), Component.translatable("heart.noirm.ask.hold")), answer -> {
                    if (answer == 0) {
                        fall(player);
                    } else {
                        heart.setHate(65f);
                        love(player, 10f, "held_on");
                        player.sendSystemMessage(Component.translatable("heart.noirm.held").withStyle(ChatFormatting.GOLD));
                    }
                });
        return true;
    }

    /** Into the dark: the village shuts its gates, hunters come, those of a good heart leave. */
    public static void fall(ServerPlayer player) {
        ShinobiData data = data(player);
        if (data == null) {
            return;
        }
        HeartData heart = data.eyes().heart();
        heart.setPath(Path.DARK);
        heart.setHate(HeartData.MAX);
        heart.deed("fell", true, day(player));
        ChakraEvents.shift(player, data, -200f);
        data.markPowersDirty();
        ServerLevel level = player.serverLevel();
        Standing standing = Standing.of(level);
        for (BuiltVillages.Entry village : BuiltVillages.of(level).all()) {
            standing.set(player.getUUID(), village, Math.min(standing.get(player.getUUID(), village), Standing.HOSTILE - 10));
        }
        standing.setOutcast(player.getUUID(), true);
        for (SparringNinja mate : level.getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(96), n -> player.getUUID().equals(n.leaderId()))) {
            if (leaves(mate)) {
                player.sendSystemMessage(Component.translatable("heart.noirm.mate_left", mate.getDisplayName()).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                mate.leaveCrew();
            }
        }
        Vfx.shockwave(level, player.position(), new Vfx.Palette(0x40103A, 0x1A0418, 0x000000, 0x802060), 7f);
        Vfx.radial(level, Vfx.smoke(0x08040A, 0.9f, 40), player.position().add(0, 1, 0), 26, 0.25);
        level.playSound(null, player.blockPosition(), NoirmSounds.SHARINGAN.get(), SoundSource.PLAYERS, 1.4f, 0.5f);
        level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 0.7f, 0.6f);
        player.sendSystemMessage(Component.translatable("heart.noirm.fell").withStyle(ChatFormatting.DARK_PURPLE));
        com.noirm.living.news.WorldNews.post(player.server, com.noirm.living.news.NewsTier.WORLD, "heart.noirm.news.fell", player.getDisplayName());
    }

    /** Someone of a good heart doesn't follow you there; the loyal stay whatever you become. */
    static boolean leaves(SparringNinja mate) {
        return mate.trait() != Trait.LOYAL && mate.getRandom().nextFloat() < (mate.trait() == Trait.PROUD ? 0.35f : 0.6f) - mate.respect() / 250f;
    }

    /** The candle at the shrine: the first time it begins the way back; when the way is walked, it ends it. Returns what was said. */
    public static Component candle(ServerPlayer player) {
        ShinobiData data = data(player);
        HeartData heart = data == null ? null : data.eyes().heart();
        if (heart == null || !heart.isDark()) {
            return Component.translatable("heart.noirm.candle.quiet").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        }
        if (heart.path() == Path.DARK) {
            heart.setPath(Path.BACK);
            data.markPowersDirty();
            return Component.translatable("heart.noirm.candle.lit", BACK_SAVED, BACK_SPARED).withStyle(ChatFormatting.GOLD);
        }
        if (heart.saved() < BACK_SAVED || heart.spared() < BACK_SPARED) {
            return Component.translatable("heart.noirm.candle.still", heart.saved(), BACK_SAVED, heart.spared(), BACK_SPARED).withStyle(ChatFormatting.GOLD);
        }
        comeBack(player, data);
        return Component.translatable("heart.noirm.candle.back").withStyle(ChatFormatting.GOLD);
    }

    static void comeBack(ServerPlayer player, ShinobiData data) {
        HeartData heart = data.eyes().heart();
        heart.setPath(Path.RETURNED);
        heart.setHate(0f);
        heart.setLove(Math.max(60f, heart.love()));
        heart.deed("came_back", false, day(player));
        ChakraEvents.shift(player, data, 70f - data.chakraIdentity().shade());
        Standing standing = Standing.of(player.serverLevel());
        standing.setOutcast(player.getUUID(), false);
        for (BuiltVillages.Entry village : BuiltVillages.of(player.serverLevel()).all()) {
            standing.set(player.getUUID(), village, Math.max(0, standing.get(player.getUUID(), village)));
        }
        data.markPowersDirty();
        Vfx.burst(player.serverLevel(), Vfx.glow(0xFFE8A0, 0xFF9A30, 0.4f, 0.1f, 40), player.position().add(0, 1, 0), 30, 0.8, 0.05);
        player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2f, 0.7f);
        com.noirm.living.news.WorldNews.post(player.server, com.noirm.living.news.NewsTier.WORLD, "heart.noirm.news.back", player.getDisplayName());
    }

    // ---------------------------------------------------------------- what happens to people

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void heartDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (event.isCanceled() || !(dead.level() instanceof ServerLevel level)) {
            return;
        }
        Player killer = event.getSource().getEntity() instanceof Player p ? p : null;
        if (dead instanceof SparringNinja ninja) {
            if (ninja.leaderId() != null && level.getPlayerByUUID(ninja.leaderId()) instanceof ServerPlayer leader) {
                hate(leader, CREW_DIED, killer == leader ? "own_hand" : "crew_died");
            }
            if (killer != null && !ninja.clanId().isEmpty() && ShinobiCapability.get(killer).map(d -> blood(d) && d.identity().clanId().equals(ninja.clanId())).orElse(false)
                    && ninja.isResident()) {
                hate(killer, OWN_CLAN, "own_clan");
            }
        }
        if (dead instanceof SparringNinja && dead.getPersistentData().contains(Parents.TAG)) {
            for (ServerPlayer near : level.players()) {
                if (Parents.body(near, 0) == dead || Parents.body(near, 1) == dead) {
                    hate(near, FAMILY_DIED, "family_died");
                }
            }
        }
        if (killer != null && dead instanceof Mob foe && saveable(foe.getTarget()) && foe.getTarget() != killer && worthSaving(killer, foe.getTarget())) {
            saved(killer);
        }
    }

    private static boolean saveable(LivingEntity prey) {
        return prey != null && prey.isAlive() && prey.getHealth() < prey.getMaxHealth() * 0.6f;
    }

    private static boolean worthSaving(Player player, LivingEntity prey) {
        return prey instanceof AbstractVillager || prey instanceof Player || prey instanceof SparringNinja n && (n.isResident() || Crew.sameSide(player, n));
    }

    /** {@code player} saved somebody. */
    public static void saved(Player player) {
        love(player, SAVED, "saved");
        HeartData heart = of(player);
        if (heart != null) {
            heart.addSaved();
        }
        if (player instanceof ServerPlayer p) {
            Standing.of(p.serverLevel()).add(p, p.blockPosition(), 4, null);
            wayBack(p, heart);
        }
    }

    /** {@code player} let a beaten enemy go. */
    public static void spared(Player player) {
        love(player, SPARED, "spared");
        HeartData heart = of(player);
        if (heart != null) {
            heart.addSpared();
        }
        if (player instanceof ServerPlayer p) {
            wayBack(p, heart);
        }
    }

    private static void wayBack(ServerPlayer player, HeartData heart) {
        if (heart != null && heart.path() == Path.BACK) {
            player.displayClientMessage(Component.translatable("heart.noirm.back_progress", Math.min(BACK_SAVED, heart.saved()), BACK_SAVED,
                    Math.min(BACK_SPARED, heart.spared()), BACK_SPARED).withStyle(ChatFormatting.GOLD), true);
        }
    }

    /** One of yours is about to fall. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void heartHurt(LivingHurtEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof SparringNinja mate) || mate.level().isClientSide()
                || mate.getHealth() - event.getAmount() > mate.getMaxHealth() * SURGE_HEALTH || !(event.getSource().getEntity() instanceof LivingEntity foe)) {
            return;
        }
        Player player = mate.leaderId() != null ? mate.level().getPlayerByUUID(mate.leaderId()) : null;
        if (player != null && foe != player && player.isAlive() && player.distanceToSqr(mate) < 32 * 32) {
            surge(player, mate);
            if (player instanceof ServerPlayer child) {
                com.noirm.dojutsu.SunsEye.lovedHurt(child); // (0.56.0: a child of both bloods)
            }
        }
    }

    /** {@code player}'s eyes burn for {@code loved}. Returns whether they did. */
    public static boolean surge(Player player, LivingEntity loved) {
        ShinobiData data = data(player);
        if (data == null || data.eyes().sharinganStage() == 0 || !blood(data)) {
            return false;
        }
        HeartData heart = data.eyes().heart();
        long now = player.level().getGameTime();
        if (heart.love() < SURGE_LOVE || now < heart.nextSurge) {
            return false;
        }
        heart.surgeUntil = now + SURGE_TICKS;
        heart.nextSurge = now + SURGE_REST;
        data.eyes().setActive(true);
        data.eyes().setFreeTicks(Math.max(data.eyes().freeTicks(), SURGE_TICKS));
        data.setChakra(data.getChakra() + data.getMaxChakra() * 0.2f);
        data.markPowersDirty();
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, SURGE_TICKS, 0, false, false, true));
        player.displayClientMessage(Component.translatable("heart.noirm.surge", loved.getDisplayName()).withStyle(ChatFormatting.GOLD), true);
        if (player.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.ring(0xFF3020, 2.2f, 14), player.position().add(0, 0.05, 0), 1, 0, 0);
            Vfx.burst(level, Vfx.glow(0xFFB060, 0xFF2010, 0.35f, 0.05f, 20), player.position().add(0, 1, 0), 18, 0.5, 0.05);
            level.playSound(null, player.blockPosition(), NoirmSounds.SHARINGAN.get(), SoundSource.PLAYERS, 1.1f, 1.2f);
        }
        return true;
    }

    // ---------------------------------------------------------------- ordinary days

    @SubscribeEvent
    public static void heartTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        if (player.tickCount % 1200 == 77) {
            minute(player);
        }
    }

    /** A minute of somebody's life: with friends it warms the heart; alone, old anger cools slowly. (public for tests) */
    public static void minute(ServerPlayer player) {
        ShinobiData data = data(player);
        if (data == null) {
            return;
        }
        HeartData heart = data.eyes().heart();
        boolean company = !player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(8), e -> e != player && e.isAlive()
                && (e instanceof SparringNinja n && player.getUUID().equals(n.leaderId()) && n.getTarget() == null || e instanceof Player && Crew.sameSide(player, e)
                || Parents.body(player, 0) == e || Parents.body(player, 1) == e)).isEmpty();
        if (company) {
            warm(player, TOGETHER, null);
        }
        if (!heart.isDark()) {
            heart.setHate(heart.hate() - 0.12f);
        }
        heart.setLove(heart.love() - (company ? 0f : 0.05f));
        com.noirm.training.TrainingSystem.applyReserves(data);
        tips(player, data);
    }

    /** Sends the candle to the Eyes screen. */
    public static void show(ServerPlayer player) {
        NoirmNetwork.sendToPlayer(player, HeartPackets.candle(player));
    }

}
