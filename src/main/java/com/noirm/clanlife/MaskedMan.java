package com.noirm.clanlife;

import com.noirm.Noirm;
import com.noirm.biju.BeastRide;
import com.noirm.bounty.NinjaClass;
import com.noirm.config.NoirmConfig;
import com.noirm.dojutsu.kamui.KamuiVortex;
import com.noirm.economy.Ryo;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.TailedBeast;
import com.noirm.genjutsu.MindControl;
import com.noirm.heart.Heart;
import com.noirm.heart.Standing;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.registry.NoirmEntities;
import com.noirm.vfx.Vfx;
import com.noirm.world.village.BuiltVillages;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Once in a world, from about day {@link #FIRST_DAY}: a man in a mask rides a tailed beast whose mind his eye holds at a
 * village (docs/WAVE_BOTH_EYES.md). For {@link #SIGNS} days there are signs, then it comes at dusk. Beat the beast down, or
 * beat the man (then he is gone through his own eye and the beast wakes up), or take the beast's mind from him.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class MaskedMan extends SavedData {
    private static final String NAME = "noirm_masked_man", TAG = "NoirmMaskedBeast";
    public static final int FIRST_DAY = 40, SIGNS = 4, RANGE = 1500, DUSK = 12600, LATE = 22500;
    public static final float CHANCE = 0.12f;
    /** He comes down from its head once the beast has lost this much, or after this many seconds; he leaves at half health. */
    public static final float COMES_DOWN = 0.7f, LEAVES = 0.5f;
    public static final int WATCHES = 45, LASTS = 20 * 60 * 8, REWARD = 3000, STANDING = 30, NEAR = 130;

    public enum Stage { NOT_YET, SIGNS, DONE }

    private Stage stage = Stage.NOT_YET;
    private BlockPos village = BlockPos.ZERO;
    private long night;
    private boolean won;

    /** The night itself; not saved: a restart in the middle sets it up again the next evening. */
    public static final class Attack {
        public SparringNinja mask;
        public TailedBeast beast;
        BlockPos village;
        int age, watched;
        boolean down;
        /** Ticks since the man left it, or 0. */
        int awake;
        final Set<UUID> fought = new HashSet<>();
    }

    private static Attack now;
    private static long lastDay = Long.MIN_VALUE;

    public static MaskedMan of(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(MaskedMan::load, MaskedMan::new, NAME);
    }

    public Stage stage() {
        return stage;
    }

    public boolean won() {
        return won;
    }

    public static Attack attack() {
        return now;
    }

    // ================================================================ before it

    @SubscribeEvent
    public static void maskedManTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level != level.getServer().overworld()) {
            return;
        }
        if (now != null) {
            tick(level, now);
            return;
        }
        if (level.getGameTime() % 20 != 7) {
            return;
        }
        MaskedMan data = of(level);
        long day = level.getDayTime() / 24000L, time = level.getDayTime() % 24000L;
        if (day != lastDay) {
            boolean first = lastDay == Long.MIN_VALUE;
            lastDay = day;
            if (!first && !com.noirm.gametest.TestWorld.isTestServer(level.getServer())) {
                data.newDay(level, day);
            }
        }
        if (data.stage == Stage.SIGNS && day >= data.night && time >= DUSK && time < LATE) {
            ServerPlayer near = level.players().stream().filter(p -> !p.isSpectator() && within(p.blockPosition(), data.village, NEAR)).findFirst().orElse(null);
            if (near != null && level.isPositionEntityTicking(data.village)) {
                begin(level, data.village, near); // it waits for an evening when somebody is there
            }
        }
    }

    private void newDay(ServerLevel level, long day) {
        if (stage == Stage.NOT_YET && day >= FIRST_DAY && NoirmConfig.EVENTS_ENABLED.get() && level.random.nextFloat() < CHANCE) {
            for (ServerPlayer p : level.players()) {
                BuiltVillages.Entry near = BuiltVillages.of(level).nearest(p.blockPosition(), RANGE);
                if (near != null) {
                    decide(level, near.centre(), SIGNS);
                    return;
                }
            }
        } else if (stage == Stage.SIGNS && night - day >= 0) {
            sign(level, (int) (night - day));
        }
    }

    /** It will be that village, {@code days} from now. */
    public void decide(ServerLevel level, BlockPos centre, int days) {
        stage = Stage.SIGNS;
        village = centre.immutable();
        night = level.getDayTime() / 24000L + days;
        won = false;
        setDirty();
        sign(level, days);
    }

    /** Forgets it ever happened (command). */
    public void undo() {
        stage = Stage.NOT_YET;
        setDirty();
        if (now != null) {
            gone(now);
            now = null;
        }
    }

    private void sign(ServerLevel level, int left) {
        if (left == SIGNS) {
            WorldNews.post(level.getServer(), NewsTier.REGIONAL, "masked.noirm.news.tracks", village.getX(), village.getZ());
        }
        for (ServerPlayer p : level.players()) {
            if (within(p.blockPosition(), village, 220)) {
                p.sendSystemMessage(Component.translatable("masked.noirm.sign." + Mth.clamp(left, 0, SIGNS)).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
                if (left <= 1) {
                    p.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.AMBIENT, 2f, 0.5f);
                }
            }
        }
    }

    private static boolean within(BlockPos a, BlockPos b, int far) {
        return a.distSqr(new BlockPos(b.getX(), a.getY(), b.getZ())) < (double) far * far;
    }

    // ================================================================ the evening

    /** The strongest player there decides how many tails he brings: two for a beginner, nine for somebody who could stop it. */
    public static int tailsFor(ServerPlayer player) {
        return Mth.clamp(2 + NinjaClass.of(player).ordinal() * 2, 2, 9);
    }

    public static Attack begin(ServerLevel level, BlockPos village, ServerPlayer near) {
        return begin(level, village, near, tailsFor(near), 58);
    }

    public static Attack begin(ServerLevel level, BlockPos village, ServerPlayer near, int tails, int away) {
        BlockPos spot = null;
        double from = level.random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < 12 && spot == null; i++) {
            double a = from + i * Math.PI / 6;
            BlockPos at = ClanPeople.surface(level, village.offset((int) (Math.cos(a) * away), 0, (int) (Math.sin(a) * away)));
            spot = at != null && (level.getFluidState(at.below()).isEmpty() || i > 8) && level.isPositionEntityTicking(at) ? at : null;
        }
        TailedBeast beast = NoirmEntities.TAILED_BEAST.get().create(level);
        if (spot == null || beast == null) {
            return null;
        }
        SparringNinja mask = Massacre.one(level, spot, "obito", "clan.noirm.name.mask");
        if (mask == null) {
            return null;
        }
        beast.setTails(tails);
        float yaw = (float) (Mth.atan2(village.getZ() - spot.getZ(), village.getX() - spot.getX()) * Mth.RAD_TO_DEG) - 90f;
        beast.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, yaw, 0f);
        beast.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.EVENT, null, null);
        beast.getPersistentData().putBoolean(TAG, true);
        mask.getPersistentData().putBoolean(TAG, true);
        level.addFreshEntity(beast);
        MindControl.take(mask, beast, 20L * 60 * 60, 5f, MindControl.Order.FIGHT);
        mask.startRiding(beast, true);
        Attack a = new Attack();
        a.mask = mask;
        a.beast = beast;
        a.village = village;
        now = a;
        Vec3 at = beast.position();
        Vfx.explosion(level, at.add(0, beast.getBbHeight() * 0.5, 0), new Vfx.Palette(0xE8E0D8, 0x9A9088, 0x3A3430), beast.getBbWidth() * 2f);
        level.playSound(null, spot, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 6f, 0.5f);
        for (ServerPlayer p : level.players()) {
            if (within(p.blockPosition(), village, NEAR + 60)) {
                p.sendSystemMessage(Component.translatable("masked.noirm.comes", beast.getName()).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
            }
        }
        WorldNews.post(level.getServer(), NewsTier.WORLD, "masked.noirm.news.comes", beast.getName(), village.getX(), village.getZ());
        return a;
    }

    private static boolean here(LivingEntity e) {
        return e != null && e.isAlive() && !e.isRemoved();
    }

    private static void tick(ServerLevel level, Attack a) {
        a.age++;
        List<ServerPlayer> near = level.players().stream().filter(p -> !p.isSpectator() && within(p.blockPosition(), a.village, NEAR + 40)).toList();
        tick(level, a, near);
    }

    /** One tick of the attack, with {@code near} there to see it (public for tests). */
    public static void tick(ServerLevel level, Attack a, List<ServerPlayer> near) {
        if (a.awake > 0) {
            wakes(level, a, near);
            return;
        }
        boolean beast = here(a.beast), mask = here(a.mask) && !a.mask.isYielded();
        if (!beast || a.beast.isSubdued()) {
            if (mask) {
                say(level, a, near, "masked.noirm.says.lost");
                vanish(level, a.mask);
            }
            end(level, a, near, true, "masked.noirm.news.beaten");
            return;
        }
        UUID holder = MindControl.holder(a.beast);
        if (mask && holder != null && !holder.equals(a.mask.getUUID())) { // somebody's eyes were stronger than his
            say(level, a, near, "masked.noirm.says.taken");
            vanish(level, a.mask);
            end(level, a, near, true, "masked.noirm.news.taken");
            return;
        }
        if (!mask || a.mask.getHealth() <= a.mask.getMaxHealth() * LEAVES || holder == null) {
            if (mask) {
                say(level, a, near, "masked.noirm.says.leaves");
                vanish(level, a.mask);
            }
            MindControl.free(a.beast, false);
            a.awake = 1;
            a.beast.setTarget(null);
            a.beast.holdStill();
            return;
        }
        if (a.age > LASTS || near.isEmpty() && a.age % 1200 == 0) {
            say(level, a, near, "masked.noirm.says.enough");
            vanish(level, a.mask);
            KamuiVortex.flash(level, a.beast);
            a.beast.discard();
            end(level, a, near, false, "masked.noirm.news.lost");
            return;
        }
        if (a.age % 20 != 0) {
            return;
        }
        for (ServerPlayer p : near) {
            if (a.beast.getLastHurtByMob() == p || a.mask.getLastHurtByMob() == p) {
                a.fought.add(p.getUUID());
            }
        }
        a.watched++;
        if (!a.down && (a.watched >= WATCHES || a.beast.getHealth() < a.beast.getMaxHealth() * COMES_DOWN || a.mask.getHealth() < a.mask.getMaxHealth())) {
            comesDown(level, a, near);
        }
        if (a.beast.getTarget() == null || a.age % 200 == 0) {
            a.beast.setTarget(prey(level, a, near));
        }
        if (a.down && a.mask.getTarget() == null && !near.isEmpty()) {
            near.stream().filter(p -> !p.isCreative()).min(Comparator.comparingDouble(p -> p.distanceToSqr(a.mask))).ifPresent(a.mask::setTarget);
        }
    }

    /** What it goes for: whoever stands up to it first, else the people of the village, one after another. */
    private static LivingEntity prey(ServerLevel level, Attack a, List<ServerPlayer> near) {
        LivingEntity by = a.beast.getLastHurtByMob();
        if (by != null && by.isAlive() && by != a.mask && by.distanceTo(a.beast) < 90) {
            return by;
        }
        LivingEntity one = level.getEntitiesOfClass(SparringNinja.class, new AABB(a.village).inflate(60, 24, 60), n -> n.isAlive() && n != a.mask && !n.isYielded())
                .stream().min(Comparator.comparingDouble(n -> n.distanceToSqr(a.beast))).orElse(null);
        return one != null ? one : near.stream().filter(p -> !p.isCreative()).min(Comparator.comparingDouble(p -> p.distanceToSqr(a.beast))).orElse(null);
    }

    private static void comesDown(ServerLevel level, Attack a, List<ServerPlayer> near) {
        a.down = true;
        ServerPlayer to = near.stream().filter(p -> !p.isCreative()).min(Comparator.comparingDouble(p -> p.distanceToSqr(a.beast))).orElse(null);
        KamuiVortex.flash(level, a.mask);
        a.mask.stopRiding();
        BlockPos at = to == null ? a.village : to.blockPosition().offset(level.random.nextInt(9) - 4, 0, level.random.nextInt(9) - 4);
        BlockPos ground = ClanPeople.surface(level, at);
        Vec3 land = ground == null || to != null && Math.abs(ground.getY() - to.getY()) > 6 ? to == null ? a.beast.position() : to.position() : Vec3.atBottomCenterOf(ground);
        a.mask.teleportTo(land.x, land.y, land.z);
        KamuiVortex.flash(level, a.mask);
        if (to != null) {
            a.mask.setTarget(to);
        }
        say(level, a, near, "masked.noirm.says.down");
    }

    private static void vanish(ServerLevel level, SparringNinja mask) {
        mask.stopRiding();
        KamuiVortex.flash(level, mask);
        mask.discard();
    }

    /** The beast shakes his eye out of its head. Hurt badly it sinks down, else it leaves. */
    private static void wakes(ServerLevel level, Attack a, List<ServerPlayer> near) {
        a.awake++;
        if (!here(a.beast)) {
            end(level, a, near, true, "masked.noirm.news.freed");
            return;
        }
        if (a.awake < 100) {
            a.beast.setTarget(null);
            a.beast.holdStill();
            if (a.awake == 12) {
                a.beast.playSound(SoundEvents.RAVAGER_ROAR, 5f, 0.45f);
                for (ServerPlayer p : near) {
                    p.sendSystemMessage(Component.translatable("masked.noirm.wakes", a.beast.getName()).withStyle(ChatFormatting.GOLD));
                }
            }
            return;
        }
        if (a.beast.getHealth() < a.beast.getMaxHealth() * 0.5f) {
            a.beast.subdue();
            a.beast.getPersistentData().remove(TAG);
        } else {
            Vfx.burst(level, Vfx.smoke(0xE8E0D8, a.beast.getBbWidth() * 0.5f, 40), a.beast.position().add(0, a.beast.getBbHeight() * 0.5, 0), 40, a.beast.getBbWidth() * 0.5, 0.05);
            level.playSound(null, a.beast.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 3f, 0.5f);
            a.beast.discard();
        }
        end(level, a, near, true, "masked.noirm.news.freed");
    }

    private static void say(ServerLevel level, Attack a, List<ServerPlayer> near, String key) {
        for (ServerPlayer p : near) {
            p.sendSystemMessage(Component.literal("").append(a.mask.getDisplayName()).append(": ").append(Component.translatable(key)).withStyle(ChatFormatting.RED));
        }
    }

    private static void end(ServerLevel level, Attack a, List<ServerPlayer> near, boolean won, String news) {
        now = null;
        MaskedMan data = of(level);
        data.stage = Stage.DONE;
        data.won = won;
        data.setDirty();
        if (here(a.beast)) {
            a.beast.getPersistentData().remove(TAG);
        }
        ServerPlayer first = null;
        for (ServerPlayer p : near) {
            boolean stood = a.fought.contains(p.getUUID()) || BeastRide.rider(p.getVehicle()) == p || p.getUUID().equals(MindControl.holder(a.beast));
            if (won && stood) {
                first = first == null ? p : first;
                Ryo.give(p, NoirmConfig.ryoReward(REWARD));
                Standing.of(level).add(p, a.village, STANDING, null);
                Heart.love(p, 12f, "village_saved");
                p.sendSystemMessage(Component.translatable("masked.noirm.thanks", Ryo.text(NoirmConfig.ryoReward(REWARD))).withStyle(ChatFormatting.GOLD));
            } else if (!won) {
                Heart.hate(p, Heart.HOME_ATTACKED, "village_burned");
            }
        }
        WorldNews.post(level.getServer(), NewsTier.WORLD, news, first == null ? Component.translatable("clan.noirm.somebody") : first.getDisplayName());
    }

    private static void gone(Attack a) {
        if (a.mask != null) {
            a.mask.stopRiding();
            a.mask.discard();
        }
        if (a.beast != null) {
            a.beast.discard();
        }
    }

    // ================================================================ keeping

    /** One of the two saved in a chunk from a night that was cut short: that night comes again, with new ones. */
    @SubscribeEvent
    public static void leftFromTheNight(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity().getPersistentData().getBoolean(TAG) && event.loadedFromDisk()
                && (now == null || now.beast != event.getEntity() && now.mask != event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void maskedManStopped(ServerStoppedEvent event) {
        now = null;
        lastDay = Long.MIN_VALUE;
    }

    private static MaskedMan load(CompoundTag tag) {
        MaskedMan data = new MaskedMan();
        data.stage = Stage.values()[Mth.clamp(tag.getInt("Stage"), 0, 2)];
        data.village = BlockPos.of(tag.getLong("Village"));
        data.night = tag.getLong("Night");
        data.won = tag.getBoolean("Won");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("Stage", stage.ordinal());
        tag.putLong("Village", village.asLong());
        tag.putLong("Night", night);
        tag.putBoolean("Won", won);
        return tag;
    }
}
