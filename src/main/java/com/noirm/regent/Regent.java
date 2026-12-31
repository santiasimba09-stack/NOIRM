package com.noirm.regent;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.bounty.NinjaClass;
import com.noirm.clanlife.ClanGrounds;
import com.noirm.clanlife.ClanPeople;
import com.noirm.clanlife.ClanRegistry;
import com.noirm.clanlife.WarFanItem;
import com.noirm.combat.CombatSystem;
import com.noirm.config.NoirmConfig;
import com.noirm.dojutsu.Izanagi;
import com.noirm.dojutsu.MangekyoNpcs;
import com.noirm.dojutsu.MangekyoPattern;
import com.noirm.dojutsu.MangekyoTransplant;
import com.noirm.dojutsu.Mangekyo;
import com.noirm.dojutsu.Susanoo;
import com.noirm.economy.Ryo;
import com.noirm.entity.SparringNinja;
import com.noirm.gametest.TestWorld;
import com.noirm.heart.Asks;
import com.noirm.heart.Heart;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.player.ShinobiCapability;
import com.noirm.registry.NoirmEntities;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.world.Destruction;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Kuon Uchiha, whom the old maps call the Ash Regent: the last fight the eyes have to give (docs/WAVE_BOTH_EYES.md). He sits
 * before his dead sister's giant, in the field where it turned to stone ({@link AshArena}), and stands up for whoever is
 * worth it. With the war fan first, then in his giant, then he pulls the sky down, then the whole colossus; and when he
 * should be dead his eye says he isn't, and he fights the end on foot. Four sealed stones bite any giant's shadow when they
 * break, his too, so nobody needs a giant of their own to win.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Regent {
    private static final String TAG = "NoirmRegent", LOOK = "ash_regent:1";
    /** Which part of the fight it is. */
    public enum Part { SITS, FAN, GUARDIAN, SKY, WHOLE, COLOSSUS, LAST, OVER }

    /** The share of his health at which each part gives way to the next; one blow can't carry him past it. */
    public static final float GUARDIAN_AT = 0.72f, SKY_AT = 0.5f, COLOSSUS_AT = 0.3f, LAST_HEALTH = 0.36f;
    public static final float STRENGTH = 285f;
    /** Of {@link NinjaClass} power: from here the letter comes; so does it to whoever's own giant has reached the warrior. */
    public static final float WORTHY = 45f;
    public static final int REWARD = 15000, NEAR = 110, FIELD = 62, GREETS = 6;
    /** What a broken seal takes from a giant beside it, of its whole strength, and how long he stands dazed. */
    public static final float SEAL_BITES = 0.3f;
    public static final int DAZED = 60;
    /** The burning ring that runs out from the fan: how fast, how far, what it does to whoever doesn't jump. */
    public static final double RING_SPEED = 0.55, RING_FAR = 27;
    public static final float RING_DAMAGE = 9f;
    public static final int COLOR = 0x7E90BC;
    private static final int LAID_A_TICK = 70;
    private static final ResourceLocation RAISE = Noirm.id("cast_release");

    /** A ring of embers on its way out. */
    private static final class Ring {
        final Vec3 at;
        double r = 1.2;
        final Set<UUID> met = new HashSet<>();

        Ring(Vec3 at) {
            this.at = at;
        }
    }

    /** The meeting, from the day he is seen in his seat; not saved: whoever comes back finds him sitting there again. */
    public static final class Meeting {
        public final SparringNinja he;
        public Part part = Part.SITS;
        public long since;
        final ServerBossEvent bar = new ServerBossEvent(Component.translatable("regent.noirm.name"), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.NOTCHED_10);
        final List<Ring> rings = new ArrayList<>();
        final Set<UUID> greeted = new HashSet<>();
        final boolean[] broken = new boolean[AshArena.STONES.length];
        long nextArt, plants = -1, nextStars, raises, alone;
        boolean storm, dreamt, joins;
        UUID by;
        int said;

        Meeting(SparringNinja he) {
            this.he = he;
        }
    }

    private static Meeting now;

    private Regent() {}

    public static Meeting meeting() {
        return now;
    }

    public static boolean isHe(Entity e) {
        return e instanceof SparringNinja && e.getPersistentData().getBoolean(TAG);
    }

    // ================================================================ the world round it

    @SubscribeEvent
    public static void regentTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) {
            return;
        }
        AshField field = AshField.of(level);
        if (field.chosen() && level.getGameTime() % 4 == 1) {
            build(level, field);
        }
        if (now != null) {
            List<ServerPlayer> near = level.players().stream().filter(p -> !p.isSpectator() && field.holds(p.position(), NEAR)).toList();
            tick(level, field, now, near);
        }
        if (level.getGameTime() % 40 == 9 && !TestWorld.isTestServer(level.getServer())) {
            for (ServerPlayer p : level.players()) {
                about(level, field, p);
            }
        }
    }

    private static void about(ServerLevel level, AshField field, ServerPlayer p) {
        if (field.built() && !field.over() && now == null && field.holds(p.position(), 90) && level.isPositionEntityTicking(BlockPos.containing(field.seat()))) {
            sit(level, field);
        }
        if (!field.called() && !field.over() && p.tickCount > 600 && p.tickCount % 200 < 40 && worthy(p) && NoirmConfig.EVENTS_ENABLED.get() && com.noirm.clanlife.HouseOrders.calm(p)) {
            call(p);
        }
    }

    /** Lays the field when somebody is on their way there. */
    private static void build(ServerLevel level, AshField field) {
        BlockPos c = field.centre(level);
        if (field.built() || level.players().stream().noneMatch(p -> p.blockPosition().distSqr(new BlockPos(c.getX(), p.getBlockY(), c.getZ())) < 150 * 150) || !AshArena.ready(level, c)) {
            return;
        }
        lay(level, field, LAID_A_TICK * 4);
    }

    /** Lays so many columns now ({@link Integer#MAX_VALUE}: all of it, for the command and the tests). */
    public static void lay(ServerLevel level, AshField field, int columns) {
        if (field.built()) {
            return;
        }
        if (!field.hasFloor()) {
            field.setFloor(AshArena.floor(level, field.centre(level)));
        }
        int laid = AshArena.lay(level, field.centre(level), field.laid(), Math.min(columns, AshArena.size()));
        if (laid >= AshArena.size()) {
            AshArena.blades(level, field.centre(level));
            // whoever the land came with has moved on: nobody lives in the ash
            BlockPos c = field.centre(level);
            level.getEntitiesOfClass(Mob.class, new AABB(c).inflate(AshArena.EDGE + 12, 50, AshArena.EDGE + 12), e -> !e.isPersistenceRequired()
                    && (e.getSpawnType() == MobSpawnType.CHUNK_GENERATION || e.getSpawnType() == MobSpawnType.NATURAL)).forEach(Entity::discard);
            laid = AshField.BUILT;
        }
        field.setLaid(laid);
    }

    // ================================================================ the letter

    /** Is there anything he could still learn from {@code p}? */
    private static boolean worthy(ServerPlayer p) {
        return NinjaClass.power(p) >= WORTHY || ShinobiCapability.get(p).map(d -> d.eyes().hasMangekyo() && d.eyes().arts().susanooXp() >= Susanoo.STAGE_XP[Susanoo.WARRIOR]).orElse(false);
    }

    /** Ash falls on their hand, and a needle that points one way. */
    public static void call(ServerPlayer p) {
        ServerLevel level = p.server.overworld();
        AshField field = AshField.of(level);
        BlockPos at = field.centre(level);
        field.setCalled(true);
        ItemStack needle = needle(at);
        if (!p.getInventory().add(needle)) {
            p.drop(needle, false);
        }
        p.serverLevel().sendParticles(p, ParticleTypes.WHITE_ASH, true, p.getX(), p.getY() + 3, p.getZ(), 220, 5, 2.5, 5, 0.01);
        p.playNotifySound(SoundEvents.SOUL_ESCAPE, SoundSource.AMBIENT, 2f, 0.5f);
        Asks.ask(p, Asks.Mood.PAPER, Component.translatable("regent.noirm.letter.title"),
                List.of(Component.translatable("regent.noirm.letter.1"), Component.translatable("regent.noirm.letter.2"), Component.translatable("regent.noirm.letter.3", at.getX(), at.getZ())),
                List.of(Component.translatable("regent.noirm.letter.ok")), answer -> {});
        WorldNews.tell(p, NewsTier.REGIONAL, "regent.noirm.news.letter", at.getX(), at.getZ());
    }

    /** A compass that knows only one place. */
    public static ItemStack needle(BlockPos at) {
        ItemStack needle = new ItemStack(Items.COMPASS);
        CompoundTag tag = needle.getOrCreateTag();
        tag.put("LodestonePos", NbtUtils.writeBlockPos(at));
        tag.putString("LodestoneDimension", Level.OVERWORLD.location().toString());
        tag.putBoolean("LodestoneTracked", false);
        CompoundTag display = needle.getOrCreateTagElement("display");
        display.putString("Name", Component.Serializer.toJson(Component.translatable("regent.noirm.needle").withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY))));
        ListTag lore = new ListTag();
        lore.add(StringTag.valueOf(Component.Serializer.toJson(Component.translatable("regent.noirm.needle.lore").withStyle(ChatFormatting.DARK_GRAY))));
        display.put("Lore", lore);
        return needle;
    }

    // ================================================================ in his seat

    /** He is in his seat, as he has been for years. Null if he can't be. */
    public static Meeting sit(ServerLevel level, AshField field) {
        gone();
        BlockPos at = BlockPos.containing(field.seat());
        SparringNinja he = ClanPeople.make(level, ClanGrounds.UCHIHA, at, STRENGTH);
        if (he == null) {
            return null;
        }
        he.getPersistentData().putBoolean(TAG, true);
        he.setCustomName(Component.translatable("regent.noirm.name"));
        he.setCustomNameVisible(false);
        he.setPersistenceRequired();
        he.setSharinganStage(3);
        MangekyoNpcs.makeMangekyo(he, level.random, MangekyoPattern.SERPENT_COIL);
        // his sister's eyes, over his own
        MangekyoNpcs.implant(he, new MangekyoTransplant.EyeInfo(3, true, MangekyoPattern.NINE_BLADES.ordinal(), null, null, COLOR, 0f, "Towa", null));
        MangekyoNpcs.setGiant(he, COLOR);
        he.changeOutfit(LOOK);
        dress(he);
        allow(he, 0);
        he.setHealth(he.getMaxHealth());
        level.addFreshEntity(he);
        now = new Meeting(he);
        now.since = level.getGameTime();
        rest(field, he);
        return now;
    }

    private static void dress(SparringNinja he) {
        he.setGearRolled(true);
        he.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ClanRegistry.WAR_FAN.get()));
        he.setItemSlot(EquipmentSlot.CHEST, gear("warlords_cloak"));
        he.setItemSlot(EquipmentSlot.LEGS, gear("hakama"));
        he.setItemSlot(EquipmentSlot.FEET, gear("jika_tabi_ash"));
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            he.setDropChance(slot, 0f);
        }
    }

    private static ItemStack gear(String id) {
        return new ItemStack(net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(Noirm.id(id)));
    }

    private static void rest(AshField field, SparringNinja he) {
        Vec3 seat = field.seat();
        he.setNoAi(true);
        he.setInvulnerable(true);
        he.setTarget(null);
        he.stopFighting();
        he.teleportTo(seat.x, seat.y, seat.z);
        he.setYRot(0);
        he.setYHeadRot(0);
        he.setYBodyRot(0);
        var chair = NoirmEntities.SEAT.get().create(he.level());
        if (chair != null) {
            chair.moveTo(seat.x, seat.y + 0.5, seat.z, 0, 0);
            he.level().addFreshEntity(chair);
            he.startRiding(chair, true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void speakToHim(PlayerInteractEvent.EntityInteract event) {
        if (!isHe(event.getTarget())) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer p && event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND && now != null && now.he == event.getTarget()) {
            spoken(p, false);
        }
    }

    private static Component t(String key, Object... args) {
        return Component.translatable("regent.noirm." + key, args);
    }

    private static void spoken(ServerPlayer p, boolean again) {
        Meeting m = now;
        if (m.part != Part.SITS || Asks.waiting(p)) {
            return;
        }
        Asks.ask(p, Asks.Mood.DARK, t("name"), again ? List.of(t("who.1"), t("who.2"), t("who.3")) : List.of(t("talk.1"), t("talk.2")),
                again ? List.of(t("talk.fight"), t("talk.leave")) : List.of(t("talk.fight"), t("talk.who"), t("talk.leave")), answer -> {
                    if (now != m || m.part != Part.SITS || !here(m.he) || p.distanceToSqr(m.he) > 900) {
                        return;
                    }
                    if (answer == 0) {
                        stand(p);
                    } else if (answer == 1 && !again) {
                        spoken(p, true);
                    }
                });
    }

    /** He gets up. (the command and the tests too) */
    public static void stand(ServerPlayer p) {
        Meeting m = now;
        if (m == null || m.part != Part.SITS) {
            return;
        }
        ServerLevel level = (ServerLevel) m.he.level();
        m.he.stopRiding();
        m.he.teleportTo(m.he.getX(), AshField.of(level).seat().y - 1, m.he.getZ() + 4);
        m.he.setNoAi(false);
        m.he.setInvulnerable(false);
        m.he.setHealth(m.he.getMaxHealth());
        turn(level, m, Part.FAN);
        m.he.setTarget(p);
        Vfx.shockwave(level, m.he.position(), fire(), 9f);
        Vfx.quake(level, m.he.position(), 0.8f, 40);
        level.playSound(null, m.he.blockPosition(), SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 3f, 1.2f);
    }

    static Vfx.Palette fire() {
        return new Vfx.Palette(0xFFF2D8, 0xFF8A3A, 0x2C2724);
    }

    static Vfx.Palette ash() {
        return new Vfx.Palette(0xF2F4F8, COLOR, 0x2C2A2E);
    }

    // ================================================================ the fight

    /** How far his giant may grow now (0: he keeps it to himself); {@link Susanoo#earned} asks. */
    private static void allow(SparringNinja he, int stage) {
        he.getPersistentData().putInt(Susanoo.LIMIT, stage);
        Susanoo.allow(he, stage);
    }

    private static void turn(ServerLevel level, Meeting m, Part part) {
        m.part = part;
        m.since = level.getGameTime();
        m.plants = -1;
        long next = level.getGameTime();
        m.nextArt = next + 120;
        m.nextStars = next + 20 * 14;
        switch (part) {
            case FAN -> say(level, m, "fan");
            case GUARDIAN -> {
                allow(m.he, Susanoo.WARRIOR);
                raise(m);
                say(level, m, "guardian");
                com.noirm.rinnegan.RinneNpcs.regent(level, m.he); // one of his sister's eyes was never an ordinary one
                say(level, m, "eye");
            }
            case SKY -> {
                Susanoo.dismiss(m.he);
                m.he.stopFighting();
                m.he.setNoAi(true);
                m.he.setInvulnerable(true);
                Vec3 crown = Vec3.atBottomCenterOf(AshField.of(level).centre(level).offset(AshArena.CROWN));
                flicker(level, m.he, crown);
                say(level, m, "sky");
                m.bar.setDarkenScreen(true);
            }
            case WHOLE -> {
                m.bar.setDarkenScreen(false);
                m.he.setInvulnerable(false);
                m.he.setNoAi(false);
                BlockPos c = AshField.of(level).centre(level);
                flicker(level, m.he, Vec3.atBottomCenterOf(c.offset(0, 0, -5)));
                CombatSystem.stun(m.he, DAZED + 20);
                m.raises = next + DAZED + 30;
                allow(m.he, Susanoo.WHOLE);
            }
            case COLOSSUS -> {
                allow(m.he, Susanoo.COLOSSUS);
                raise(m);
                m.bar.setDarkenScreen(true);
                say(level, m, "colossus");
                Izanagi.begin(m.he, 20 * 60 * 20);
                m.dreamt = true;
            }
            case LAST -> {
                allow(m.he, 0);
                Susanoo.dismiss(m.he);
                m.bar.setDarkenScreen(false);
                m.bar.setColor(BossEvent.BossBarColor.RED);
                m.he.setHealth(m.he.getMaxHealth() * LAST_HEALTH);
                m.he.setCombatStats(STRENGTH * 1.08f, STRENGTH * 1.08f);
                m.he.setHealth(m.he.getMaxHealth() * LAST_HEALTH);
                m.nextArt = next + 60;
                say(level, m, "last");
            }
            default -> {}
        }
    }

    private static void raise(Meeting m) {
        m.he.setChakra(m.he.maxChakra());
        if (!Susanoo.isActive(m.he)) {
            Susanoo.summon(m.he, 1f);
        }
        m.raises = 0;
    }

    private static void flicker(ServerLevel level, SparringNinja he, Vec3 to) {
        Vfx.burst(level, Vfx.smoke(0x5A5654, 1f, 24), he.position().add(0, 1, 0), 14, 0.5, 0.04);
        he.stopRiding();
        he.teleportTo(to.x, to.y, to.z);
        he.setDeltaMovement(Vec3.ZERO);
        he.fallDistance = 0;
        Vfx.burst(level, Vfx.smoke(0x5A5654, 1f, 24), to.add(0, 1, 0), 14, 0.5, 0.04);
        level.playSound(null, he.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 1f, 0.5f);
    }

    private static boolean here(LivingEntity e) {
        return e != null && e.isAlive() && !e.isRemoved();
    }

    /** One tick of it, with {@code near} there (public for tests). */
    public static void tick(ServerLevel level, AshField field, Meeting m, List<ServerPlayer> near) {
        SparringNinja he = m.he;
        if (!here(he)) {
            m.bar.removeAllPlayers();
            now = null;
            return;
        }
        long time = level.getGameTime(), in = time - m.since;
        weather(level, field, near, m);
        m.alone = near.stream().noneMatch(p -> p.isAlive()) ? m.alone + 1 : 0;
        if (m.part == Part.SITS) {
            if (m.alone > 100) {
                gone(); // whoever comes back finds him there
            } else if (!he.isPassenger() && in > 10) {
                rest(field, he); // (the seat lets go of everybody after a while)
            } else if (in % 5 == 0) {
                near.stream().filter(p -> p.distanceToSqr(he) < 400).min(Comparator.comparingDouble(p -> p.distanceToSqr(he))).ifPresent(p -> {
                    look(he, p.getEyePosition());
                    if (p.distanceToSqr(he) < GREETS * GREETS && !p.isCreative() && m.greeted.add(p.getUUID())) {
                        spoken(p, false); // he speaks first to whoever comes that close
                    }
                });
            }
            return;
        }
        for (ServerPlayer p : near) {
            if (!m.bar.getPlayers().contains(p)) {
                m.bar.addPlayer(p);
            }
        }
        List.copyOf(m.bar.getPlayers()).stream().filter(p -> !near.contains(p)).forEach(m.bar::removePlayer);
        m.bar.setProgress(Mth.clamp(he.getHealth() / he.getMaxHealth(), 0f, 1f));
        if (m.part == Part.OVER) {
            farewell(level, field, m, near, in);
            return;
        }
        if (m.alone > 200) { // nobody left to fight: he sits down again, and is whole the next time
            say(level, m, "alone");
            gone();
            return;
        }
        rings(level, m);
        he.setPose(net.minecraft.world.entity.Pose.STANDING);
        if (time % 20 == 0) {
            he.setChakra(he.maxChakra());
            target(m, near);
            if (!field.holds(he.position(), FIELD) && m.part != Part.SKY) {
                flicker(level, he, Vec3.atBottomCenterOf(field.centre(level)));
            }
        }
        float share = he.getHealth() / he.getMaxHealth();
        switch (m.part) {
            case FAN -> {
                WarFanItem.cut(he);
                arts(level, m, 200);
                if (share <= GUARDIAN_AT + 0.001f) {
                    turn(level, m, Part.GUARDIAN);
                }
            }
            case GUARDIAN -> {
                again(m, time, 300);
                if (share <= SKY_AT + 0.001f) {
                    turn(level, m, Part.SKY);
                }
            }
            case SKY -> sky(level, field, m, near, (int) in);
            case WHOLE -> {
                again(m, time, 300);
                stars(level, m, near, time, 5, 20 * 22);
                if (share <= COLOSSUS_AT + 0.001f) {
                    turn(level, m, Part.COLOSSUS);
                }
            }
            case COLOSSUS -> {
                again(m, time, 360);
                stars(level, m, near, time, 7, 20 * 26);
                if (m.dreamt && !Izanagi.isDreaming(he)) { // he died, and his eye says he didn't
                    turn(level, m, Part.LAST);
                }
            }
            case LAST -> {
                WarFanItem.cut(he);
                arts(level, m, 120);
            }
            default -> {}
        }
    }

    private static void target(Meeting m, List<ServerPlayer> near) {
        LivingEntity t = m.he.getTarget();
        if (t instanceof Player p && near.contains(p) && here(t) && m.he.distanceTo(t) < 40 && m.he.getRandom().nextInt(8) != 0) {
            return;
        }
        near.stream().filter(p -> p.isAlive() && !p.isCreative()).min(Comparator.comparingDouble(p -> p.distanceToSqr(m.he))).ifPresent(m.he::setTarget);
    }

    /** Broken, it stays down for a while; then he pulls it up again. */
    private static void again(Meeting m, long time, int after) {
        if (Susanoo.isActive(m.he)) {
            m.raises = 0;
        } else if (m.raises == 0) {
            m.raises = time + after;
            CombatSystem.stun(m.he, DAZED);
        } else if (time >= m.raises) {
            raise(m);
        }
    }

    // ---------------------------------------------------------------- with the fan

    /** Now and then he does what only that fan can: a ring of embers that has to be jumped, or the whole storm. */
    private static void arts(ServerLevel level, Meeting m, int rests) {
        long time = level.getGameTime();
        SparringNinja he = m.he;
        LivingEntity t = he.getTarget();
        if (m.plants < 0) {
            if (time < m.nextArt || t == null || !CombatSystem.canAct(he) || he.distanceTo(t) > 24) {
                return;
            }
            m.plants = time;
            m.storm = he.distanceTo(t) < 13 && he.getRandom().nextBoolean();
            he.setNoAi(true);
            he.setDeltaMovement(Vec3.ZERO);
            look(he, t.getEyePosition());
            he.setYBodyRot(he.getYHeadRot());
            he.playCombatAnimation(RAISE, 26);
            level.playSound(null, he.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_1, SoundSource.HOSTILE, 1.6f, 0.5f);
            return;
        }
        long in = time - m.plants;
        if (in < 24) { // the breath before it
            double a = in * 0.8, r = 3.6 - in * 0.12;
            Vec3 at = he.position().add(Math.cos(a) * r, 0.4 + in * 0.05, Math.sin(a) * r);
            Vfx.burst(level, m.storm ? Vfx.smoke(0xC8D0D8, 0.7f, 12) : Vfx.glow(0xFFB060, 0xFF4010, 0.4f, 0.05f, 14), at, 3, 0.2, 0.03);
            if (t != null && in % 4 == 0) {
                look(he, t.getEyePosition());
                he.setYBodyRot(he.getYHeadRot());
            }
            return;
        }
        if (in == 24) {
            if (m.storm) {
                he.setYRot(he.getYHeadRot());
                WarFanItem.blow(he, 0.9f);
            } else {
                ring(level, m);
            }
        }
        if (in >= 24 + (m.part == Part.LAST && !m.storm ? 16 : 6)) {
            if (m.part == Part.LAST && !m.storm) {
                ring(level, m); // and a second, right behind it
            }
            he.setNoAi(false);
            m.plants = -1;
            m.nextArt = time + rests + he.getRandom().nextInt(rests);
        }
    }

    private static void ring(ServerLevel level, Meeting m) {
        m.rings.add(new Ring(m.he.position()));
        Vfx.explosion(level, m.he.position().add(0, 0.5, 0), fire(), 2.4f);
        Vfx.quake(level, m.he.position(), 0.6f, 26);
        level.playSound(null, m.he.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 1.4f, 0.6f);
        level.playSound(null, m.he.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 1.6f, 0.5f);
    }

    private static void rings(ServerLevel level, Meeting m) {
        for (Iterator<Ring> it = m.rings.iterator(); it.hasNext(); ) {
            Ring ring = it.next();
            double before = ring.r;
            ring.r += RING_SPEED;
            if (ring.r > RING_FAR) {
                it.remove();
                continue;
            }
            int n = Mth.clamp((int) (ring.r * 3), 10, 60);
            double turn = level.random.nextDouble() * 6;
            for (int i = 0; i < n; i++) {
                double a = turn + i * Math.PI * 2 / n;
                level.sendParticles(ParticleTypes.FLAME, ring.at.x + Math.cos(a) * ring.r, ring.at.y + 0.15, ring.at.z + Math.sin(a) * ring.r, 1, 0.1, 0.25, 0.1, 0.01);
            }
            for (int i = 0; i < 6; i++) {
                double a = level.random.nextDouble() * Math.PI * 2;
                Vfx.one(level, Vfx.glow(0xFFC070, 0xFF3A10, 0.7f, 0.1f, 14), ring.at.add(Math.cos(a) * ring.r, 0.3, Math.sin(a) * ring.r), new Vec3(0, 0.07, 0));
            }
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(ring.at, ring.at).inflate(ring.r + 1, 2.5, ring.r + 1), e -> e != m.he && e.isAlive())) {
                double d = Math.sqrt(e.position().subtract(ring.at).multiply(1, 0, 1).lengthSqr());
                if (d < before - 0.4 || d > ring.r + 0.4 || e.getY() - ring.at.y > 0.45 || !JutsuEffects.isTarget(m.he, e) || !ring.met.add(e.getUUID())) {
                    continue;
                }
                JutsuEffects.hit(m.he, e, RING_DAMAGE, 0.6f, 26f, 0, e.position().subtract(ring.at));
                e.setSecondsOnFire(3);
            }
        }
    }

    // ---------------------------------------------------------------- the sky

    public static final int STARS_FROM = 50, STARS_EVERY = 13, STARS = 12, GREAT_AT = 230, GREAT_FALLS = 96, SKY_LASTS = GREAT_AT + GREAT_FALLS + 14;

    private static void sky(ServerLevel level, AshField field, Meeting m, List<ServerPlayer> near, int in) {
        SparringNinja he = m.he;
        if (in == 20 || in == GREAT_AT - 20) {
            he.playCombatAnimation(RAISE, in == 20 ? 60 : 80);
            level.playSound(null, he.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 6f, in == 20 ? 0.8f : 0.45f);
        }
        if (in % 6 == 0) {
            Vfx.aura(level, he.position(), 1.6f, 3.2f, ash(), 5);
        }
        List<ServerPlayer> up = near.stream().filter(p -> p.isAlive() && field.holds(p.position(), FIELD)).toList();
        if (in >= STARS_FROM && (in - STARS_FROM) % STARS_EVERY == 0 && (in - STARS_FROM) / STARS_EVERY < STARS) {
            star(level, m, up, 34);
        }
        if (in == GREAT_AT) {
            say(level, m, "great");
            Vec3 at = up.isEmpty() ? Vec3.atBottomCenterOf(field.centre(level)) : up.get(level.random.nextInt(up.size())).position();
            Vec3 c = Vec3.atBottomCenterOf(field.centre(level)), off = at.subtract(c).multiply(1, 0, 1);
            FallingStar.call(level, he, c.add(off.lengthSqr() > 20 * 20 ? off.normalize().scale(20) : off), true, GREAT_FALLS);
        }
        if (in >= SKY_LASTS) {
            turn(level, m, Part.WHOLE);
            say(level, m, "whole");
        }
    }

    /** One small one, on somebody or where they are going. */
    private static void star(ServerLevel level, Meeting m, List<ServerPlayer> up, int ticks) {
        Vec3 at;
        if (up.isEmpty()) {
            at = m.he.position().add(level.random.nextInt(30) - 15, 0, level.random.nextInt(30));
        } else {
            ServerPlayer p = up.get(level.random.nextInt(up.size()));
            Vec3 going = p.position().subtract(p.xOld, p.yOld, p.zOld).multiply(1, 0, 1);
            at = p.position().add(going.scale(ticks * 0.6 * level.random.nextDouble())).add(level.random.nextGaussian() * 2.2, 0, level.random.nextGaussian() * 2.2);
        }
        FallingStar.call(level, m.he, at, false, ticks);
    }

    private static void stars(ServerLevel level, Meeting m, List<ServerPlayer> near, long time, int many, int rests) {
        if (time < m.nextStars) {
            return;
        }
        int i = (int) (time - m.nextStars);
        if (i % 9 == 0) {
            star(level, m, near.stream().filter(ServerPlayer::isAlive).toList(), 32);
        }
        if (i >= 9 * (many - 1)) {
            m.nextStars = time + rests + level.random.nextInt(120);
        }
    }

    // ---------------------------------------------------------------- the seals

    /** Something heavy struck the ground at {@code at}: a sealed stone close by breaks, and its seal bites the giants beside it. */
    public static void landed(ServerLevel level, Vec3 at, float radius) {
        Meeting m = now;
        if (m == null || m.part == Part.SITS || m.part == Part.OVER || m.he.level() != level) {
            return;
        }
        BlockPos c = AshField.of(level).centre(level);
        for (int i = 0; i < AshArena.STONES.length; i++) {
            Vec3 stone = Vec3.atLowerCornerOf(c.offset(AshArena.STONES[i])).add(1, 0, 1);
            if (!m.broken[i] && Math.abs(at.y - stone.y) < 9 && at.subtract(stone).multiply(1, 0, 1).length() < radius + 2.2) {
                unseal(level, m, i, stone);
            }
        }
    }

    /** (public for tests) */
    public static void unseal(ServerLevel level, Meeting m, int which, Vec3 stone) {
        m.broken[which] = true;
        Destruction.crush(level, stone, 2.4f, 0, 8, 60f);
        Vfx.explosion(level, stone.add(0, 3, 0), new Vfx.Palette(0xE8D8FF, 0x7A48D0, 0x1C1424), 3.4f);
        Vfx.shockwave(level, stone, new Vfx.Palette(0xE8D8FF, 0x7A48D0, 0x1C1424), 14f);
        level.playSound(null, stone.x, stone.y, stone.z, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.HOSTILE, 3f, 0.6f);
        level.playSound(null, stone.x, stone.y, stone.z, SoundEvents.CHAIN_BREAK, SoundSource.HOSTILE, 3f, 0.6f);
        if (Susanoo.isActive(m.he)) {
            for (int i = 0; i < 5; i++) { // its shadow is caught
                Vfx.bolt(level, stone.add(0, 2, 0), m.he.position().add(level.random.nextGaussian() * 2, 1 + i * 2.5, level.random.nextGaussian() * 2), 0x9A60FF, 0.3f, 16, 3);
            }
            Susanoo.lose(m.he, SEAL_BITES);
            CombatSystem.stun(m.he, DAZED);
            say(level, m, "seal");
        }
    }

    // ---------------------------------------------------------------- how he falls

    /** No blow takes him past the end of the part he is in. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void regentHurt(LivingDamageEvent event) {
        if (!isHe(event.getEntity()) || now == null || now.he != event.getEntity() || event.getSource().is(DamageTypes.GENERIC_KILL)) {
            return;
        }
        float most = now.he.getMaxHealth(), left = now.he.getHealth();
        float floor = switch (now.part) {
            case FAN -> GUARDIAN_AT;
            case GUARDIAN -> SKY_AT;
            case WHOLE -> COLOSSUS_AT;
            default -> 0f;
        } * most;
        if (floor > 0 && left - event.getAmount() < floor) {
            event.setAmount(Math.max(0f, left - floor));
        }
        if (event.getSource().getEntity() instanceof ServerPlayer p) {
            now.by = p.getUUID();
        }
    }

    /** Struck in his seat, he stands. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void regentStruck(LivingAttackEvent event) {
        if (isHe(event.getEntity()) && now != null && now.he == event.getEntity() && now.part == Part.SITS && !event.getEntity().level().isClientSide()) {
            event.setCanceled(true);
            if (event.getSource().getEntity() instanceof ServerPlayer p && !p.isCreative()) {
                stand(p);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void regentFalls(LivingDeathEvent event) {
        if (!isHe(event.getEntity()) || now == null || now.he != event.getEntity() || event.isCanceled() || event.getSource().is(DamageTypes.GENERIC_KILL)) {
            return;
        }
        event.setCanceled(true);
        yields(event.getSource().getEntity() instanceof ServerPlayer p ? p : null, false);
    }

    /** It is over: beaten, or ({@code changed}) because he saw himself in Izanami and stopped. */
    public static void yields(ServerPlayer by, boolean changed) {
        Meeting m = now;
        if (m == null || m.part == Part.OVER) {
            return;
        }
        ServerLevel level = (ServerLevel) m.he.level();
        if (by != null) {
            m.by = by.getUUID();
        }
        m.joins = changed;
        m.rings.clear();
        Susanoo.dismiss(m.he);
        Izanagi.forget(m.he);
        m.he.stopFighting();
        m.he.setHealth(Math.max(1f, m.he.getMaxHealth() * 0.05f));
        m.he.clearFire();
        m.he.setInvulnerable(true);
        m.he.setNoAi(true);
        m.he.setDeltaMovement(Vec3.ZERO);
        m.bar.setDarkenScreen(false);
        turn(level, m, Part.OVER);
        level.getEntitiesOfClass(FallingStar.class, m.he.getBoundingBox().inflate(120)).forEach(FallingStar::burst);
    }

    private static final int LINE = 64;

    private static void farewell(ServerLevel level, AshField field, Meeting m, List<ServerPlayer> near, long in) {
        SparringNinja he = m.he;
        he.setPose(net.minecraft.world.entity.Pose.CROUCHING);
        ServerPlayer to = near.stream().filter(p -> p.getUUID().equals(m.by)).findFirst().orElse(near.stream().filter(ServerPlayer::isAlive).min(Comparator.comparingDouble(p -> p.distanceToSqr(he))).orElse(null));
        if (to != null && in % 5 == 0) {
            look(he, to.getEyePosition());
        }
        if (in % LINE == LINE / 2 && m.said < 3) {
            m.said++;
            say(level, m, (m.joins ? "changed." : "end.") + m.said);
        }
        if (m.said == 3 && in >= LINE * 3 + 10) {
            m.said = 4;
            if (to == null) {
                leaves(level, field, m, near, false);
                return;
            }
            Asks.ask(to, Asks.Mood.DARK, t("name"), List.of(t(m.joins ? "ask.join" : "ask.eyes")),
                    m.joins ? List.of(t("ask.join.yes"), t("ask.join.no")) : List.of(t("ask.eyes.yes"), t("ask.eyes.no")), answer -> {
                        if (now != m || !here(he)) {
                            return;
                        }
                        if (m.joins) {
                            if (answer == 0 && walks(level, field, m, to, near)) {
                                return;
                            }
                            leaves(level, field, m, near, false);
                        } else {
                            if (answer != 0) { // he keeps them, and tells you how the giant is held instead
                                ShinobiCapability.get(to).ifPresent(d -> {
                                    if (d.eyes().hasMangekyo()) {
                                        d.eyes().arts().addSusanooXp(400);
                                        d.markPowersDirty();
                                    }
                                });
                                Heart.love(to, 10f, "regent");
                                to.sendSystemMessage(t("kept").copy().withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                            }
                            leaves(level, field, m, near, answer == 0);
                        }
                    });
        }
        if (m.said == 4 && in > 20 * 60 * 3) {
            leaves(level, field, m, near, false);
        }
    }

    /** He gets up and comes with you. */
    private static boolean walks(ServerLevel level, AshField field, Meeting m, ServerPlayer to, List<ServerPlayer> near) {
        SparringNinja he = m.he;
        he.getPersistentData().remove(TAG);
        he.setPose(net.minecraft.world.entity.Pose.STANDING);
        he.setNoAi(false);
        he.setInvulnerable(false);
        allow(he, Susanoo.WHOLE);
        he.setHealth(he.getMaxHealth() * 0.5f);
        he.setYielded(to.getUUID(), level.getGameTime() + Crew.YIELD_TICKS);
        if (!Crew.recruit(to, he)) {
            he.setYielded(null, 0);
            he.getPersistentData().putBoolean(TAG, true);
            he.setNoAi(true);
            he.setInvulnerable(true);
            return false;
        }
        won(level, field, m, near, "regent.noirm.news.walks");
        now = null;
        return true;
    }

    /** What the wind finds: ash. The fan stays where he knelt, and his eye if that was the price. */
    private static void leaves(ServerLevel level, AshField field, Meeting m, List<ServerPlayer> near, boolean eyes) {
        SparringNinja he = m.he;
        Vec3 at = he.position();
        drop(level, at, new ItemStack(ClanRegistry.WAR_FAN.get()));
        drop(level, at, gear("warlords_cloak"));
        if (eyes) {
            ItemStack eye = MangekyoNpcs.eyesFor(he, level.damageSources().generic(), 0f);
            if (!eye.isEmpty()) {
                drop(level, at, eye);
            }
        }
        for (int i = 0; i < 5; i++) {
            level.sendParticles(ParticleTypes.WHITE_ASH, at.x, at.y + 0.4 + i * 0.4, at.z, 60, 0.35, 0.3, 0.35, 0.02);
        }
        Vfx.burst(level, Vfx.smoke(0xC8CCD2, 0.8f, 60), at.add(0, 1, 0), 26, 0.4, 0.05);
        Vfx.radial(level, Vfx.glow(0xFFFFFF, 0xFF9A50, 0.16f, 0.01f, 50), at.add(0, 1, 0), 40, 0.09);
        level.playSound(null, he.blockPosition(), SoundEvents.SOUL_ESCAPE, SoundSource.HOSTILE, 4f, 0.6f);
        won(level, field, m, near, "regent.noirm.news.won");
        gone();
    }

    private static void drop(ServerLevel level, Vec3 at, ItemStack stack) {
        ItemEntity item = new ItemEntity(level, at.x, at.y + 0.6, at.z, stack);
        item.setUnlimitedLifetime();
        item.setDeltaMovement(0, 0.2, 0);
        level.addFreshEntity(item);
    }

    private static void won(ServerLevel level, AshField field, Meeting m, List<ServerPlayer> near, String news) {
        field.setOver(true);
        ServerPlayer first = null;
        for (ServerPlayer p : near) {
            first = first == null || p.getUUID().equals(m.by) ? p : first;
            com.noirm.training.KillXp.onDefeated(p, m.he);
            int pay = NoirmConfig.ryoReward(REWARD);
            Ryo.give(p, pay);
            p.sendSystemMessage(Component.translatable("regent.noirm.paid", Ryo.text(pay)).withStyle(ChatFormatting.GOLD));
        }
        WorldNews.post(level.getServer(), NewsTier.WORLD, news, first == null ? Component.translatable("clan.noirm.somebody") : first.getDisplayName());
        m.bar.removeAllPlayers();
    }

    // ================================================================ for the command and the tests

    /** The field is laid now, all of it, {@code player} is taken to its south gate and he is in his seat. */
    public static void open(ServerPlayer player) {
        ServerLevel level = player.server.overworld();
        AshField field = AshField.of(level);
        BlockPos c = field.centre(level);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                level.getChunk((c.getX() >> 4) + x, (c.getZ() >> 4) + z);
            }
        }
        AshArena.clearBlades(level, c);
        field.setLaid(0); // (whole again, whatever fell on it the last time)
        lay(level, field, Integer.MAX_VALUE);
        c = field.centre(level);
        player.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 31.5, 180f, 0f);
        sit(level, field);
    }

    /** As if nobody had ever come. */
    public static void forget(ServerLevel level) {
        gone();
        AshField field = AshField.of(level);
        field.setOver(false);
        field.setCalled(false);
        AshArena.clearBlades(level, field.centre(level));
    }

    /** The fight, from {@code part} on. False if he isn't there. */
    public static boolean skipTo(ServerPlayer player, Part part) {
        Meeting m = now;
        if (m == null || !here(m.he)) {
            return false;
        }
        if (m.part == Part.SITS) {
            stand(player);
        }
        ServerLevel level = (ServerLevel) m.he.level();
        float at = switch (part) {
            case GUARDIAN -> GUARDIAN_AT;
            case SKY, WHOLE -> SKY_AT;
            case COLOSSUS -> COLOSSUS_AT;
            case LAST -> LAST_HEALTH;
            default -> 1f;
        };
        if (m.part != part) {
            m.he.setHealth(m.he.getMaxHealth() * at);
            m.he.setNoAi(false);
            m.he.setInvulnerable(false);
            turn(level, m, part);
            m.he.setTarget(player);
        }
        return true;
    }

    // ================================================================ small things

    private static void look(SparringNinja he, Vec3 at) {
        Vec3 d = at.subtract(he.getEyePosition());
        he.setYHeadRot((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f);
        he.setXRot((float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG));
    }

    private static void say(ServerLevel level, Meeting m, String key) {
        Component line = Component.literal("").append(t("name").copy().withStyle(ChatFormatting.GRAY)).append(": ").append(t("says." + key).copy().withStyle(ChatFormatting.WHITE));
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(m.he) < NEAR * NEAR) {
                p.sendSystemMessage(line);
            }
        }
    }

    /** It never stops falling there; more of it while he fights. */
    private static void weather(ServerLevel level, AshField field, List<ServerPlayer> near, Meeting m) {
        if (level.getGameTime() % 4 != 0) {
            return;
        }
        for (ServerPlayer p : near) {
            if (field.holds(p.position(), FIELD)) {
                level.sendParticles(p, m.part == Part.SITS || m.part == Part.FAN ? ParticleTypes.WHITE_ASH : ParticleTypes.ASH, true, p.getX(), p.getY() + 5, p.getZ(), 26, 12, 5, 12, 0.02);
                if (level.random.nextInt(8) == 0) {
                    level.sendParticles(p, ParticleTypes.LAVA, true, p.getX() + level.random.nextInt(20) - 10, field.centre(level).getY() + 0.2, p.getZ() + level.random.nextInt(20) - 10, 1, 0, 0, 0, 0);
                }
            }
        }
    }

    /** The meeting is taken away (nobody there, a command, the end). */
    public static void gone() {
        if (now != null) {
            now.bar.removeAllPlayers();
            if (now.he != null && !now.he.isRemoved()) {
                Susanoo.dismiss(now.he);
                now.he.stopRiding();
                now.he.discard();
            }
            now = null;
        }
    }

    /** Nothing is born in the ash: no monsters, no beasts, no patrols. */
    @SubscribeEvent
    public static void regentAlone(MobSpawnEvent.FinalizeSpawn event) {
        MobSpawnType how = event.getSpawnType();
        if ((how == MobSpawnType.NATURAL || how == MobSpawnType.PATROL || how == MobSpawnType.REINFORCEMENT)
                && AshField.quiet(event.getLevel().getLevel(), event.getEntity().blockPosition())) {
            event.setSpawnCancelled(true);
        }
    }

    /** One of him saved with a chunk: he isn't kept, he is found in his seat again. */
    @SubscribeEvent
    public static void regentLoaded(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.loadedFromDisk() && isHe(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void regentStopped(ServerStoppedEvent event) {
        now = null;
    }
}
