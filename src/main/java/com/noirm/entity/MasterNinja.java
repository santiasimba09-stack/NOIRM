package com.noirm.entity;

import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.master.MasterData;
import com.noirm.master.MasterDefinition;
import com.noirm.master.MasterSystem;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.TrainingSystem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * A master: a ninja (same body, same combat system) who teaches instead of fighting. Which master
 * comes from {@code data/noirm/masters/<id>.json} (the {@code Master} NBT tag). A master never
 * starts a fight, can't be recruited and can't be hurt, except in a spar: their test. In a spar
 * they hold back (see {@link MasterDefinition.Test}) and nobody dies: the rules are in
 * {@link MasterSystem}. Right-click one to talk (the master screen).
 */
public class MasterNinja extends SparringNinja {
    private static final EntityDataAccessor<String> MASTER_ID = SynchedEntityData.defineId(MasterNinja.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> MASTER_NAME = SynchedEntityData.defineId(MasterNinja.class, EntityDataSerializers.STRING);
    /** How far the student may stray before a spar is called off. */
    public static final double SPAR_LEASH = 32;
    /** How far a master wanders from where they were placed. */
    public static final int HOME_RADIUS = 6;

    /** The spar in progress (not saved: a reload ends it). */
    private Player partner;
    private long sparEnds;
    private int cleanHits;
    private int postureBreaks;
    private long lastBreakSeen;
    /** A spar just ended: restore full strength and health next tick. */
    private boolean restorePending;
    /** What the spar showed about the student (for the master's eye). */
    private int sparTaken;
    private int sparGuards;
    private int sparJutsu;

    /** What a canon master is doing besides teaching: a real fight ({@code BOSS}) or coming to a pupil's aid ({@code AID}). */
    public enum Mode { CALM, BOSS, AID }
    private Mode mode = Mode.CALM;
    /** The player fought (boss) or protected (aid). */
    private Player modePlayer;
    private long modeUntil;
    /** Boss mode: the ninken already answered at half health. */
    private boolean packCalled;
    private net.minecraft.server.level.ServerBossEvent bossBar;
    /** A canon master roaming the world on their routine (not one placed by a command or a structure). */
    private boolean roaming;
    /** Came later than their routine said (Kakashi): the first talk of the day gets an excuse. */
    private boolean late;
    /** The last provocation (a hit outside a spar): who and when. */
    private java.util.UUID provokedBy;
    private long provokedAt;

    public MasterNinja(EntityType<? extends MasterNinja> type, Level level) {
        super(type, level);
        xpReward = 0;
        sealBeast(0); // no beast inside a master
        setPersistenceRequired();
    }

    /** A master spars with their body, not with a jutsu set. */
    @Override
    protected boolean rollsPersonalJutsu() {
        return false;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(MASTER_ID, "");
        entityData.define(MASTER_NAME, "");
    }

    // ---------------------------------------------------------------- who they are

    public ResourceLocation masterId() {
        return ResourceLocation.tryParse(entityData.get(MASTER_ID));
    }

    public MasterDefinition definition() {
        return MasterData.get(masterId());
    }

    /** Becomes the master {@code id}: their look, gear, style and full strength. */
    public void setMaster(ResourceLocation id) {
        entityData.set(MASTER_ID, id.toString());
        MasterDefinition def = MasterData.get(id);
        if (def == null) {
            return;
        }
        entityData.set(MASTER_NAME, def.name());
        if (!def.look().isEmpty()) {
            setOutfit(NinjaLook.normalize(def.look()));
        }
        def.style().ifPresent(this::setCombatStyle);
        for (var entry : def.gear().entrySet()) {
            EquipmentSlot slot = slotFor(entry.getKey());
            var item = ForgeRegistries.ITEMS.getValue(entry.getValue());
            if (slot != null && item != null) {
                setItemSlot(slot, new ItemStack(item));
                setDropChance(slot, 0f);
            }
        }
        setGearRolled(true);
        knownJutsu().clear(); // a master spars with their body, not with jutsu...
        for (ResourceLocation jutsu : def.jutsu()) {
            if (com.noirm.jutsu.JutsuData.get(jutsu) != null) {
                knownJutsu().add(jutsu); // ...unless their test is a jutsu duel
            }
        }
        for (com.noirm.clan.Nature nature : def.natures()) {
            learnNature(nature, 1f); // a teacher for nature drills
        }
        applyStrength(def, 1f, null);
        setHealth(getMaxHealth());
    }

    private static EquipmentSlot slotFor(String name) {
        return switch (name) {
            case "head" -> EquipmentSlot.HEAD;
            case "chest" -> EquipmentSlot.CHEST;
            case "legs" -> EquipmentSlot.LEGS;
            case "feet" -> EquipmentSlot.FEET;
            case "mainhand" -> EquipmentSlot.MAINHAND;
            default -> null;
        };
    }

    /**
     * Their stats for a spar against {@code student}: {@code min(their own, the student's x edge)} (wave "feel": a
     * spar adapts to you and never goes past the master's real strength). Without a student, full strength.
     */
    private void applyStrength(MasterDefinition def, float edge, Player student) {
        MasterDefinition.Stats stats = def.stats();
        ShinobiData data = student == null ? null : ShinobiCapability.get(student).orElse(null);
        float speed = data == null ? stats.speed() : sparStat(stats.speed(), data.getSpeed(), edge);
        float taijutsu = data == null ? stats.taijutsu() : sparStat(stats.taijutsu(), data.getTaijutsu(), edge);
        float vitality = data == null ? stats.vitality() : sparStat(stats.vitality(), data.getVitality(), edge);
        setStat(TrainingSystem.Stat.VITALITY, vitality);
        setCombatStats(speed, taijutsu);
    }

    /** Legend-tier stats for a real fight (boss mode). */
    public void applyBossStrength(com.noirm.master.Apprenticeship.Boss boss) {
        setStat(TrainingSystem.Stat.VITALITY, boss.stats().vitality());
        setCombatStats(boss.stats().speed(), boss.stats().taijutsu());
        knownJutsu().clear();
        for (ResourceLocation jutsu : boss.jutsu()) {
            if (com.noirm.jutsu.JutsuData.get(jutsu) != null) {
                knownJutsu().add(jutsu);
            }
        }
        setHealth(getMaxHealth());
    }

    /** A master's stat in a spar: the student's x {@code edge}, never above the master's own. */
    public static float sparStat(float own, float student, float edge) {
        return Math.min(own, Math.max(1f, student * edge));
    }

    @Override
    public Component getName() {
        String key = entityData.get(MASTER_NAME);
        return hasCustomName() || key.isEmpty() ? super.getName() : Component.translatable(key);
    }

    // ---------------------------------------------------------------- not a fighter (unless sparring)

    @Override
    protected boolean rollsClan() {
        return false;
    }

    @Override
    public boolean recruitable() {
        return false;
    }

    @Override
    protected boolean canYield() {
        return false;
    }

    @Override
    public boolean wouldChallenge(LivingEntity target) {
        return false;
    }

    @Override
    public boolean wouldDefendAgainst(LivingEntity monster) {
        return false;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide()) {
            return;
        }
        if (entityData.get(MASTER_ID).isEmpty() && MasterData.get(MasterData.MIGHT_GUY) != null) {
            setMaster(MasterData.MIGHT_GUY); // from a plain spawn egg: the first master
        }
        if (roaming && tickCount % 100 == 0) {
            com.noirm.master.MasterRoaming.checkBody(this); // one body per master in a world
        }
        if (mode != Mode.CALM) {
            com.noirm.master.MasterBoss.tick(this);
            return;
        }
        if (!hasRestriction()) {
            restrictTo(blockPosition(), HOME_RADIUS); // a master keeps to their spot, so you can find them
        }
        if (restorePending) {
            restoreAfterSpar();
        }
        if (partner != null) {
            tickSpar();
        } else if (getTarget() != null) {
            setTarget(null); // a master only fights in a spar
        }
    }

    // ---------------------------------------------------------------- boss and aid (canon masters)

    public Mode mode() {
        return mode;
    }

    public Player modePlayer() {
        return modePlayer;
    }

    public long modeUntil() {
        return modeUntil;
    }

    /** Enters a mode ({@link com.noirm.master.MasterBoss} drives it); CALM restores the teacher. */
    public void setMode(Mode next, Player player, long until) {
        mode = next;
        modePlayer = next == Mode.CALM ? null : player;
        modeUntil = until;
        packCalled = false;
        if (next != Mode.CALM) {
            clearRestriction();
        }
        if (bossBar != null && next != Mode.BOSS) {
            bossBar.removeAllPlayers();
            bossBar = null;
        }
        if (next == Mode.BOSS) {
            bossBar = new net.minecraft.server.level.ServerBossEvent(getDisplayName(), net.minecraft.world.BossEvent.BossBarColor.YELLOW,
                    net.minecraft.world.BossEvent.BossBarOverlay.NOTCHED_10);
        }
    }

    public net.minecraft.server.level.ServerBossEvent bossBar() {
        return bossBar;
    }

    public boolean packCalled() {
        return packCalled;
    }

    public void setPackCalled() {
        packCalled = true;
    }

    public boolean roaming() {
        return roaming;
    }

    public void setRoaming(boolean value) {
        roaming = value;
    }

    public boolean cameLate() {
        return late;
    }

    public void setLate(boolean value) {
        late = value;
    }

    /** A hit outside a spar: whether the same player already hit within {@code window} ticks (the second hit starts a fight). */
    public boolean provoke(Player player, int window) {
        long now = level().getGameTime();
        boolean again = player.getUUID().equals(provokedBy) && now - provokedAt <= window;
        provokedBy = player.getUUID();
        provokedAt = now;
        return again;
    }

    @Override
    public void die(DamageSource source) {
        if (bossBar != null) {
            bossBar.removeAllPlayers();
        }
        super.die(source);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (bossBar != null) {
            bossBar.removeAllPlayers();
            bossBar = null;
        }
        super.remove(reason);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide()) {
            return super.hurt(source, amount);
        }
        if (mode != Mode.CALM) {
            return com.noirm.master.MasterBoss.hurt(this, source, amount) && super.hurt(source, amount);
        }
        boolean fromPartner = partner != null && source.getEntity() == partner;
        if (partner != null && com.noirm.master.BellTest.active(this)
                && (fromPartner || com.noirm.master.BellTest.teammate(partner, source.getEntity()))) {
            CombatState bellState = CombatStates.getIfPresent(this);
            boolean cleanBell = bellState == null || CombatSystem.classify(this, bellState, source.getEntity()) == CombatSystem.Outcome.HIT;
            boolean hurtBell = super.hurt(source, amount);
            if (hurtBell && cleanBell) {
                com.noirm.master.BellTest.onHit(this, source.getEntity());
            }
            return hurtBell;
        }
        if (!fromPartner && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (source.getEntity() instanceof Player player && com.noirm.master.MasterBoss.provoked(this, player)) {
                return false; // a canon master can be fought for real: the second hit starts it
            }
            if (source.getEntity() instanceof Player player && tickCount % 10 == 0) {
                player.displayClientMessage(Component.translatable("message.noirm.master.not_like_that", getDisplayName()), true);
            }
            return false; // outside a spar, a master simply isn't hit
        }
        CombatState state = CombatStates.getIfPresent(this);
        boolean clean = state == null || CombatSystem.classify(this, state, source.getEntity()) == CombatSystem.Outcome.HIT;
        boolean hurt = super.hurt(source, amount);
        if (hurt && clean && fromPartner && partner != null && MasterSystem.countsAsHit(definition(), source)) {
            cleanHits++;
            MasterDefinition def = definition();
            if (def != null && def.test().hits() > 0 && cleanHits >= def.test().hits()) {
                endSpar(true, "message.noirm.master.passed_hits");
            }
        }
        return hurt;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (level().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (partner != null || mode == Mode.BOSS) {
            player.displayClientMessage(Component.translatable("message.noirm.master.focus"), true);
        } else if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            ItemStack held = player.getItemInHand(hand);
            if (player.isShiftKeyDown() && !held.isEmpty() && com.noirm.master.Apprentices.isCanon(definition())) {
                com.noirm.master.Apprentices.gift(player, this, held); // crouch and right-click with an item: a gift
                return InteractionResult.CONSUME;
            }
            com.noirm.master.Apprentices.talk(serverPlayer, this);
            com.noirm.science.TechViews.classicTalk(serverPlayer, this); // old-school masters frown on tech (docs/WAVE_SCIENCE.md)
            com.noirm.master.LessonTrials.talk(serverPlayer, masterId(), definition()); // lesson trials: stories, errands, waits
            com.noirm.master.MasterPackets.open(serverPlayer, this);
        }
        return InteractionResult.CONSUME;
    }

    // ---------------------------------------------------------------- the spar

    public boolean isSparring() {
        return partner != null;
    }

    public Player sparPartner() {
        return partner;
    }

    public int cleanHits() {
        return cleanHits;
    }

    public int postureBreaks() {
        return postureBreaks;
    }

    /** What the student did in this spar: clean hits landed, hits taken, guards, jutsu cast. */
    public record SparStats(int landed, int taken, int guards, int jutsu) {}

    public SparStats sparStats() {
        return new SparStats(cleanHits, sparTaken, sparGuards, sparJutsu);
    }

    /** The student took a hit / guarded one / cast a jutsu (counted for the master's eye). */
    public void countTaken() {
        sparTaken++;
    }

    public void countGuard() {
        sparGuards++;
    }

    public void countJutsu() {
        sparJutsu++;
    }

    /** Ticks left in the spar. */
    public int sparTicksLeft() {
        return partner == null ? 0 : (int) Math.max(0, sparEnds - level().getGameTime());
    }

    /** Starts the test against {@code student} (see {@link MasterSystem#startSpar}). */
    public void beginSpar(Player student) {
        MasterDefinition def = definition();
        if (def == null) {
            return;
        }
        partner = student;
        restorePending = false;
        sparEnds = level().getGameTime() + def.test().seconds() * 20L;
        cleanHits = 0;
        postureBreaks = 0;
        lastBreakSeen = CombatSystem.lastPostureBreak(this);
        sparTaken = 0;
        sparGuards = 0;
        sparJutsu = 0;
        applyStrength(def, MasterSystem.sparEdge(student, masterId(), def), student);
        setHealth(getMaxHealth());
        setTarget(student);
        mistExchanges = 0;
        mistAnswered = false;
        mistSeen = Math.max(0, CombatStates.get(student).exchangesWith(this)); // (a second try starts from nothing)
    }

    private void tickSpar() {
        MasterDefinition def = definition();
        if (def == null || !partner.isAlive() || partner.isRemoved() || partner.level() != level() || partner.distanceTo(this) > SPAR_LEASH) {
            endSpar(false, "message.noirm.master.called_off");
            return;
        }
        long broke = CombatSystem.lastPostureBreak(this);
        if (broke > lastBreakSeen) {
            lastBreakSeen = broke;
            postureBreaks++;
            if (def.test().postureBreaks() > 0 && postureBreaks >= def.test().postureBreaks()) {
                endSpar(true, "message.noirm.master.passed_posture");
                return;
            }
        }
        if (level().getGameTime() >= sparEnds) {
            endSpar(false, "message.noirm.master.time_up");
            return;
        }
        setTarget(partner);
        if (MasterSystem.MIST_TRIAL.equals(def.trial())) {
            tickMist();
            return;
        }
        if (tickCount % 10 == 0) {
            partner.displayClientMessage(Component.translatable("message.noirm.master.progress",
                    cleanHits, def.test().hits(), postureBreaks, def.test().postureBreaks(), sparTicksLeft() / 20), true);
        }
    }

    /** Exchanges lasted in the mist so far, and the count last seen in the student's fight. */
    private int mistExchanges, mistSeen;
    /** The student struck, guarded or dodged in the exchange going on: standing there to be hit isn't surviving it. */
    private boolean mistAnswered;

    public int mistExchanges() {
        return mistExchanges;
    }

    /** Zabuza's test: his mist is always up, and every exchange you answer in it and come out of standing counts. */
    private void tickMist() {
        com.noirm.combat.HiddenMist.raise(this, true); // (does nothing while he stands in one)
        CombatState student = CombatStates.get(partner);
        mistAnswered |= student.isGuarding() || student.phase() != com.noirm.combat.CombatPhase.IDLE && student.phase() != com.noirm.combat.CombatPhase.STAGGER;
        int now = Math.max(0, student.exchangesWith(this));
        if (now > mistSeen && com.noirm.combat.HiddenMist.own(this) != null) {
            if (mistAnswered) {
                mistExchanges++;
            } else {
                partner.sendSystemMessage(Component.translatable("message.noirm.master.mist_idle", getDisplayName()).withStyle(net.minecraft.ChatFormatting.GRAY));
            }
            mistAnswered = false;
        }
        mistSeen = now;
        if (mistExchanges >= MasterSystem.MIST_EXCHANGES) {
            endSpar(true, "message.noirm.master.passed_mist");
        } else if (tickCount % 10 == 0) {
            partner.displayClientMessage(Component.translatable("message.noirm.master.mist_progress",
                    mistExchanges, MasterSystem.MIST_EXCHANGES, sparTicksLeft() / 20), true);
        }
    }

    /**
     * Ends the spar; a pass is recorded on the student. They're back to full strength and health
     * on their next tick (this can run in the middle of a hit, before its damage is applied).
     */
    public void endSpar(boolean passed, String messageKey) {
        Player student = partner;
        partner = null;
        restorePending = true;
        setTarget(null);
        CombatSystem.setGuard(this, false);
        com.noirm.combat.HiddenMist.clear(this);
        if (student != null) {
            MasterSystem.onSparEnded(student, this, passed, messageKey);
        }
    }

    /** Back to full strength and full health after a spar. */
    public void restoreAfterSpar() {
        restorePending = false;
        MasterDefinition def = definition();
        if (def != null) {
            applyStrength(def, 1f, null);
        }
        setHealth(getMaxHealth());
    }

    // ---------------------------------------------------------------- saving

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Master", entityData.get(MASTER_ID));
        tag.putBoolean("Roaming", roaming);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("Master"));
        if (id != null && !tag.getString("Master").isEmpty()) {
            setMaster(id);
        }
        roaming = tag.getBoolean("Roaming");
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }
}
