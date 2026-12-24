package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.dna.Genome;
import com.noirm.dna.HashiramaCells;
import com.noirm.dojutsu.EyeData;
import com.noirm.dojutsu.EyeSide;
import com.noirm.dojutsu.EyeSync;
import com.noirm.dojutsu.Mangekyo;
import com.noirm.dojutsu.Sharingan;
import com.noirm.entity.SparringNinja;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.PowerVisuals;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Rinnegan (docs/WAVE_RINNEGAN.md): who may wake it, how it wakes (a brush with death, five nights of the wheel, a dawn
 * without sound), whether it is one eye or two, and what its great powers take from the body. The paths themselves are in
 * {@link RinneArts}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Rinnegan {
    /** Days between the brush with death and the dawn it opens (the owner: "default", five). */
    public static final int DAYS = 5;
    /** Which of the wheel's twelve pictures come in which night. */
    public static final int[][] NIGHTS = {{0, 1}, {2, 3}, {4, 5, 6}, {7, 8}, {9, 10, 11}};
    /** Health left (share of the whole) that counts as a brush with death. */
    public static final float BRINK = 0.15f;
    /** One eye turns the paths a little weaker than two; eyes from somebody else weaker still. */
    public static final float ONE_EYE = 0.75f, BORROWED = 0.65f;
    /** How far through a day (ticks) the night's pictures come to somebody still awake. */
    private static final int MIDNIGHT = 18000;
    /** Health points that come back each day, and the least the great powers leave you. */
    public static final float MEND = 2f, LEAST = 6f;
    private static final UUID PAID = UUID.fromString("5d3c0b5e-7a4e-4f1e-9f0e-2f6f0a3b7c11");
    /** Ticks after which the rings are given even if the player's game never said the scene was over. */
    private static final int SCENE = 600;
    /** Chakra per second borrowed eyes take while they're open. */
    private static final float BORROWED_DRAIN = 1.5f;

    private Rinnegan() {}

    // ---------------------------------------------------------------- who has it

    public static RinneData data(Player player) {
        return ShinobiCapability.get(player).map(d -> d.eyes().rinne()).orElse(null);
    }

    /** The rings are open and shown. */
    public static boolean isOpen(LivingEntity entity) {
        if (entity instanceof Player player) {
            return ShinobiCapability.get(player).map(d -> d.eyes().isRinneOpen()).orElse(false);
        }
        return entity instanceof SparringNinja ninja && rings(ninja.mangekyoLook()) > 0;
    }

    /** Can they see what moves outside the world (the unseen shadows)? */
    public static boolean seesUnseen(LivingEntity entity) {
        return isOpen(entity);
    }

    /** How strong the paths come out of these eyes. */
    public static float power(LivingEntity entity) {
        float eaten = RinneHunger.strength(entity); // what the Hungry swallowed is behind every path
        if (!(entity instanceof Player player)) {
            return eaten;
        }
        RinneData rinne = data(player);
        if (rinne == null) {
            return 1f;
        }
        float eyes = switch (rinne.eyes()) {
            case ONE -> ONE_EYE;
            case BORROWED -> BORROWED;
            default -> 1f;
        };
        return eyes * RinneMastery.strength(grown(rinne, rinne.path())) * (RinneMastery.all(rinne) ? RinneMastery.ALL : 1f) * eaten;
    }

    /** How far {@code path} has grown, 0-1 ({@link RinneMastery}). */
    public static float grown(RinneData rinne, RinnePath path) {
        return RinneMastery.grown(rinne.used(path));
    }

    /** How far the eyes' own power has grown, 0-1. */
    public static float grownOwn(RinneData rinne) {
        return RinneMastery.grown(rinne.usedOwn());
    }

    /** How much longer the powers of these eyes rest. */
    static float restScale(RinneData rinne) {
        return switch (rinne.eyes()) {
            case ONE -> 1.35f;
            case BORROWED -> 1.6f;
            default -> 1f;
        };
    }

    // ---------------------------------------------------------------- what it needs

    /** The three rings on the Eyes screen: the Uchiha's blood, the Senju's (or the first Hokage's cells), Eternal eyes. */
    public static boolean[] needs(ShinobiData data) {
        Set<String> blood = Genome.lineages(data);
        return new boolean[] {blood.contains("uchiha"), blood.contains("senju") || blood.contains(HashiramaCells.LINEAGE), data.eyes().isEternal()};
    }

    /** Everything is there: only the brush with death is missing. */
    public static boolean ready(ShinobiData data) {
        RinneData rinne = data.eyes().rinne();
        boolean[] needs = needs(data);
        return rinne.eyes() != RinneData.Eyes.BOTH && !rinne.choosing() && !rinne.meeting() && rinne.stirred() < 0 && needs[0] && needs[1] && needs[2];
    }

    public static long day(Level level) {
        return level.getServer() == null ? level.getDayTime() / 24000 : level.getServer().overworld().getDayTime() / 24000;
    }

    // ---------------------------------------------------------------- the waking

    /** A blow that all but killed. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void brink(LivingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.getHealth() - event.getAmount() <= player.getMaxHealth() * BRINK) {
            ShinobiCapability.get(player).filter(Rinnegan::ready).filter(data -> allowed(player)).ifPresent(data -> stir(player, data));
        }
    }

    /** May the rings still wake in {@code player}? The world's own rule: anybody, only the first, nobody ({@code eyes.rinnegan}). */
    public static boolean allowed(ServerPlayer player) {
        return switch (com.noirm.config.NoirmConfig.RINNEGAN.get()) {
            case "off" -> false;
            case "one" -> RinneWorld.of(player.server).first == null || RinneWorld.of(player.server).first.equals(player.getUUID());
            default -> true;
        };
    }

    private static void firstOfAll(ServerPlayer player) {
        RinneWorld world = RinneWorld.of(player.server);
        if (world.first == null) {
            world.first = player.getUUID();
            world.setDirty();
        }
    }

    /** Something moves behind the eyes: the world shakes and blurs, and nothing else happens yet. */
    public static void stir(ServerPlayer player, ShinobiData data) {
        data.eyes().rinne().setStirred(day(player.level()));
        NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.STIR, 0, ""));
        player.level().playSound(null, player.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.4f, 0.5f);
        send(player);
    }

    /** One night's pictures. */
    public static void dream(ServerPlayer player, ShinobiData data) {
        RinneData rinne = data.eyes().rinne();
        int night = Mth.clamp(rinne.dreams(), 0, NIGHTS.length - 1);
        rinne.dreamt(day(player.level()));
        dream(player, night);
        send(player);
    }

    /** Shows the pictures of that night (0-4). */
    public static void dream(ServerPlayer player, int night) {
        NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.DREAM, night, String.join("\n", story(player))));
    }

    /** The command's way: every power is ready and the life it took is back. */
    public static void rested(ServerPlayer player, ShinobiData data) {
        data.eyes().rinne().clearRests();
        data.eyes().rinne().setPaid(0f);
        applyPaid(player, data.eyes().rinne());
        changed(player, data);
    }

    /** Five of the twelve pictures are the player's own: the first they killed, their village, their crew, their rival, whom they lost ("" none). */
    private static java.util.List<String> story(ServerPlayer player) {
        RinneData rinne = ShinobiCapability.get(player).map(d -> d.eyes().rinne()).orElse(null);
        String rival = com.noirm.living.rival.Rivals.enabled() && !player.server.isDedicatedServer() ? com.noirm.living.rival.Rivals.of(player).name : "";
        return java.util.List.of(rinne == null ? "" : rinne.first(), VillageAwe.home(player), somebody(player), rival, rinne == null ? "" : rinne.lost());
    }

    /** Somebody from the player's own life, for the pictures ("" when they are alone in the world). */
    private static String somebody(ServerPlayer player) {
        return player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(48), n -> n.isAlive() && player.getUUID().equals(n.leaderId()))
                .stream().findFirst().map(n -> n.getDisplayName().getString()).orElse("");
    }

    /** The dawn: everything stops, the colour leaves, and what ends it is a ring that brings it back ({@code client/rinnegan/RinneOpening}). */
    public static void open(ServerPlayer player, ShinobiData data) {
        open(player, data, Sharingan.inFight(data.eyes(), player.level().getGameTime()));
    }

    /** {@code fight}: it ends with everybody round them pushed away, not with a slow fall. */
    public static void open(ServerPlayer player, ShinobiData data, boolean fight) {
        EyeData eyes = data.eyes();
        RinneData rinne = eyes.rinne();
        rinne.opens(player.level().getGameTime(), fight);
        for (EyeSide side : EyeSide.values()) { // blind eyes see again
            eyes.setGone(side, false);
            eyes.setStrain(side, 0f);
        }
        eyes.arts().setShut(false);
        player.removeEffect(net.minecraft.world.effect.MobEffects.BLINDNESS);
        player.removeEffect(net.minecraft.world.effect.MobEffects.DARKNESS);
        player.setHealth(player.getMaxHealth());
        data.setChakra(data.getMaxChakra());
        NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.OPEN, fight ? 1 : 0, ""));
        for (ServerPlayer other : player.serverLevel().players()) {
            if (other != player && other.distanceToSqr(player) < 200 * 200) {
                NoirmNetwork.sendToPlayer(other, new RinnePackets.Ripple(player.getEyePosition(), 0.5f, 220f, 90, 1f, 3f, 0xB9A4FF, RinnePackets.Ripple.COLOUR));
            }
        }
        data.markPowersDirty();
        EyeSync.send(player);
        send(player);
    }

    /**
     * The scene is over: both eyes are rings now, and nothing they could do before is lost (the owner: "madara could use normal sharingan,
     * mangekyo and the rinnegan"). Who woke in the middle of a fight is in the air, and everybody round them is not where they were.
     */
    public static boolean woken(ServerPlayer player, ShinobiData data) {
        RinneData rinne = data.eyes().rinne();
        if (!rinne.choosing()) {
            return false;
        }
        boolean fight = rinne.openedInFight();
        give(player, data, RinneData.Eyes.BOTH);
        firstOfAll(player);
        WorldNews.post(player.server, NewsTier.WORLD, "news.noirm.rinnegan", player.getDisplayName());
        if (fight) {
            RinneArts.wake(player);
        }
        return true;
    }

    /** {@code player}'s eyes are {@code eyes} from now on (also the command's way). */
    public static void give(ServerPlayer player, ShinobiData data, RinneData.Eyes eyes) {
        if (eyes != RinneData.Eyes.NONE && !data.eyes().rinne().has()) {
            data.eyes().rinne().opened(day(player.level()));
        }
        data.eyes().rinne().setEyes(eyes);
        data.eyes().rinne().setChoosing(false);
        data.eyes().rinne().clearRests();
        data.eyes().arts().setShut(false);
        Mangekyo.syncJutsu(data);
        if (eyes != RinneData.Eyes.NONE) {
            data.eyes().growth().setKnowsKey(true);
            Sharingan.setActive(player, data, true);
            ripple(player.serverLevel(), player.getEyePosition(), 0.4f, 26f, 26, 0.8f, 1.4f, 0xB9A4FF, 0);
            player.level().playSound(null, player.blockPosition(), com.noirm.sound.NoirmSounds.RINNE_OPEN.get(), SoundSource.PLAYERS, 1.6f, 1f);
        }
        changed(player, data);
    }

    /** Another path of the wheel: the rings take its colour and sound its note. */
    public static void turn(ServerPlayer player, ShinobiData data, RinnePath path) {
        RinneData rinne = data.eyes().rinne();
        if (!rinne.has() || data.eyes().isBlind()) {
            return;
        }
        RinneArts.letGo(player);
        rinne.setPath(path);
        if (!data.eyes().isRinneOpen()) {
            rinne.setShown(true);
            data.eyes().arts().setShut(false);
            Sharingan.setActive(player, data, true);
            ripple(player.serverLevel(), player.getEyePosition(), 0.3f, 7f, 14, 0.6f, 0.8f, path.color(), 0);
        }
        player.level().playSound(null, player.blockPosition(), com.noirm.sound.NoirmSounds.RINNE_TURN.get(), SoundSource.PLAYERS, 1f, path.tone() + 0.35f);
        changed(player, data);
    }

    /**
     * One tap further: the rings, the Mangekyō, the plain Sharingan, the rings again (the owner: "madara could use normal sharingan,
     * mangekyo and the rinnegan, you can make kind of a switch between it"). False if this step isn't the rings' ({@code EyeWheel.tap}
     * takes it), there are no rings to turn, or they are somebody else's and stay.
     */
    public static boolean flip(ServerPlayer player, ShinobiData data) {
        RinneData rinne = data.eyes().rinne();
        if (!rinne.has() || rinne.eyes() == RinneData.Eyes.BORROWED || data.eyes().isBlind()) {
            return false;
        }
        if (data.eyes().isRinneOpen()) {
            putAway(player, data);
        } else if (data.eyes().isMangekyoActive()) {
            return false; // next comes the plain Sharingan, and after that the rings again
        } else {
            turn(player, data, rinne.path());
        }
        return true;
    }

    /** The rings close to a point, and the pattern that was there before is back. */
    public static void putAway(ServerPlayer player, ShinobiData data) {
        RinneArts.letGo(player);
        data.eyes().rinne().setShown(false);
        data.eyes().arts().setShut(false);
        ripple(player.serverLevel(), player.getEyePosition(), 5f, 0.2f, 12, 0.6f, 0.8f, 0xC02030, 0);
        player.level().playSound(null, player.blockPosition(), com.noirm.sound.NoirmSounds.EYE_MANGEKYO.get(), SoundSource.PLAYERS, 1f, 0.9f);
        com.noirm.dojutsu.MangekyoAbilities.glint(player);
        changed(player, data);
    }

    /** {@code id} is about to be used: if the eye it sits in is all rings right now, they make way for it. */
    public static void makeWay(Player caster, ShinobiData data, net.minecraft.resources.ResourceLocation id) {
        EyeData eyes = data.eyes();
        if (!(caster instanceof ServerPlayer player) || !eyes.isRinneOpen() || eyes.rinne().eyes() == RinneData.Eyes.BORROWED
                || !Mangekyo.isMangekyoJutsu(id) || Mangekyo.SUSANOO.equals(id)) {
            return;
        }
        for (EyeSide side : EyeSide.values()) {
            for (com.noirm.dojutsu.MangekyoAbility ability : new com.noirm.dojutsu.MangekyoAbility[] {eyes.ability(side), eyes.arts().donor(side)}) {
                if (ability != null && eyes.hasAbility(ability, side) && ability.jutsu(side).contains(id) && !eyes.isRinged(side)) {
                    return; // the other eye does it, beside the rings
                }
            }
        }
        putAway(player, data);
    }

    static void changed(ServerPlayer player, ShinobiData data) {
        data.markPowersDirty();
        PowerVisuals.broadcast(player);
        EyeSync.send(player);
        send(player);
    }

    // ---------------------------------------------------------------- what it takes

    /**
     * Only calling back the dead takes from the life itself: {@code health} points, less for the Uzumaki. Everything else costs chakra
     * (the owner: "nothing, a bunch of chakra"). Returns what was taken.
     */
    public static float pay(ServerPlayer player, float health) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || player.getAbilities().instabuild) {
            return 0f;
        }
        RinneData rinne = data.eyes().rinne();
        float takes = Genome.lineages(data).contains("uzumaki") ? health * 0.5f : health;
        float whole = player.getMaxHealth() + rinne.paid();
        takes = Math.min(takes, Math.max(0f, whole - LEAST - rinne.paid()));
        rinne.setPaid(rinne.paid() + takes);
        rinne.setLastMend(day(player.level()));
        applyPaid(player, rinne);
        changed(player, data);
        return takes;
    }

    /** Would paying {@code health} leave {@code player} standing? */
    public static boolean canPay(Player player, float health) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        return data != null && (player.getAbilities().instabuild
                || player.getMaxHealth() - (Genome.lineages(data).contains("uzumaki") ? health * 0.5f : health) >= LEAST);
    }

    private static void applyPaid(Player player, RinneData rinne) {
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) {
            return;
        }
        AttributeModifier have = health.getModifier(PAID);
        if (have != null && Math.abs(have.getAmount() + rinne.paid()) < 1e-3) {
            return;
        }
        health.removeModifier(PAID);
        if (rinne.paid() > 0f) {
            health.addTransientModifier(new AttributeModifier(PAID, "noirm rinnegan", -rinne.paid(), AttributeModifier.Operation.ADDITION));
            player.setHealth(Math.min(player.getHealth(), player.getMaxHealth()));
        }
    }

    // ---------------------------------------------------------------- every tick

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || !player.isAlive()) {
            return;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        RinneData rinne = data.eyes().rinne();
        if (rinne.has()) {
            RinneArts.tick(player, data);
        }
        if (player.tickCount % 20 != 0) {
            return;
        }
        long day = day(player.level());
        if (rinne.choosing()) { // whoever left in the middle of it, or whose game never told
            if (rinne.opening() < 0 || player.level().getGameTime() - rinne.opening() > SCENE) {
                woken(player, data);
            }
        } else if (rinne.stirred() >= 0 && rinne.eyes() != RinneData.Eyes.BOTH) { // (one of the Sage's may be there already)
            waking(player, data, rinne, day);
        }
        if (rinne.paid() > 0f) {
            if (day > rinne.lastMend()) {
                rinne.setPaid(rinne.paid() - MEND * (day - rinne.lastMend()));
                rinne.setLastMend(day);
                changed(player, data);
            }
            applyPaid(player, rinne);
        }
        if (rinne.eyes() == RinneData.Eyes.BORROWED && data.eyes().isRinneOpen() && !player.getAbilities().instabuild
                && !Genome.lineages(data).contains("uzumaki") && !data.tryConsumeChakra(BORROWED_DRAIN)) {
            player.hurt(player.damageSources().starve(), 1f);
        }
    }

    /** The five days: pictures at night, and a dawn. */
    private static void waking(ServerPlayer player, ShinobiData data, RinneData rinne, long day) {
        RinneSigns.day(player, rinne);
        int time = (int) (player.server.overworld().getDayTime() % 24000);
        boolean fight = Sharingan.inFight(data.eyes(), player.level().getGameTime()), dying = player.getHealth() < player.getMaxHealth() * 0.35f;
        if (day >= rinne.stirred() + DAYS || day == rinne.stirred() + DAYS - 1 && time > 13000 && fight && dying) { // the last night, when they are needed most
            if (!player.isSleeping() && player.onGround() && (fight || time < 11000 && player.hurtTime == 0)) {
                open(player, data);
            }
            return;
        }
        boolean asleep = player.isSleeping() && player.getSleepTimer() > 30;
        if (rinne.dreams() < NIGHTS.length && rinne.lastDream() != day && (asleep || time >= MIDNIGHT && time < MIDNIGHT + 4000)) {
            dream(player, data);
        }
    }

    // ---------------------------------------------------------------- how it looks

    /** The rings in a look (see {@link Mangekyo#look(EyeData)}): 1 the left eye, 2 both. */
    public static int rings(int look) {
        return look >> 16 & 3;
    }

    /** The path the rings show. */
    public static RinnePath ringPath(int look) {
        return RinnePath.byId(look >> 18 & 7);
    }

    public static int look(int rings, RinnePath path) {
        return rings <= 0 ? 0 : rings << 16 | path.ordinal() << 18;
    }

    public static int look(EyeData eyes) {
        return !eyes.isRinneOpen() ? 0 : look(eyes.rinne().eyes() == RinneData.Eyes.ONE ? 1 : 2, eyes.rinne().path()) | (eyes.rinne().centred() ? RinneCentre.LOOK : 0);
    }

    /**
     * A ring through the air itself: whoever is near sees the picture bend where it passes ({@code client/rinnegan/RippleView}).
     * From {@code from} to {@code to} blocks in {@code ticks} (it may also run inward), {@code width} blocks thick.
     */
    public static void ripple(ServerLevel level, Vec3 at, float from, float to, int ticks, float strength, float width, int color, int flags) {
        near(level, at, Math.max(from, to) + 160, new RinnePackets.Ripple(at, from, to, ticks, strength, width, color, flags));
    }

    /** Tells everybody within {@code reach} blocks of {@code at}. */
    static void near(ServerLevel level, Vec3 at, double reach, Object packet) {
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(at) < reach * reach) {
                NoirmNetwork.sendToPlayer(player, packet);
            }
        }
    }

    // ---------------------------------------------------------------- telling the client

    public static void send(ServerPlayer player) {
        ShinobiCapability.get(player).ifPresent(data -> {
            NoirmNetwork.sendToPlayer(player, RinnePackets.State.of(player, data));
            RinneDoors.send(player, data.eyes().rinne());
        });
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            send(player);
            RinneSix.back(player);
            RinneBeasts.back(player, 40);
        }
    }

    @SubscribeEvent
    public static void otherWorld(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RinneSix.back(player);
            RinneBeasts.back(player, 40);
        }
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ShinobiCapability.get(player).ifPresent(data -> applyPaid(player, data.eyes().rinne()));
            send(player);
            RinneSix.back(player);
            RinneBeasts.back(player, 40);
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RinneArts.forget(player);
        }
    }

    /** Said small, beside the eyes or over the wheel's bar: never across the picture ({@link RinneScreens.Word}). */
    static void say(Player player, Component text) {
        if (player instanceof net.minecraft.server.level.ServerPlayer server && data(player) != null && data(player).has()) {
            com.noirm.network.NoirmNetwork.sendToPlayer(server, new RinneScreens.Word(text));
        } else {
            player.displayClientMessage(text, true);
        }
    }

    static void tell(Player player, String key, Object... args) {
        say(player, Component.translatable(key, args));
    }

    /** Everybody's eyes who have used them (server thread only; a body's things are dropped with the body). */
    static <V> Map<LivingEntity, V> bodies() {
        return com.noirm.data.BodyMaps.weak();
    }
}
