package com.noirm.entity;

import com.noirm.combat.CombatListener;
import com.noirm.combat.CombatMove;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatStats;
import com.noirm.player.ShinobiData;
import com.noirm.clan.Clan;
import com.noirm.clan.Nature;
import com.noirm.clan.WorldClans;
import com.noirm.biju.BijuData;
import com.noirm.biju.BijuSystem;
import com.noirm.dojutsu.Byakugan;
import com.noirm.dojutsu.Sharingan;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuUser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/**
 * A sparring partner that fights with the same combat system as the player: telegraphed
 * wind-ups, combos, guard and dodges. It challenges players who enter combat mode nearby and
 * fights back when hit. It belongs to a clan (rolled like a player's) and casts that clan's
 * jutsu; Uchiha ninjas fight with an active Sharingan. Speed, taijutsu and clan can be set with
 * {@code /summon noirm:sparring_ninja ~ ~ ~ {Speed:15,Taijutsu:15,Clan:"uchiha"}}.
 */
public class SparringNinja extends PathfinderMob implements CombatStats, CombatListener, JutsuUser, com.noirm.combat.CombatAnimated,
        com.noirm.chakra.WaterWalker, com.noirm.wear.Folk.Dressed {
    /** What the model should show. Synced to clients. */
    public enum Pose { IDLE, WINDUP_LIGHT, WINDUP_HEAVY, ACTIVE, GUARD, STAGGER }

    private static final EntityDataAccessor<Byte> POSE = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<String> CLAN_NAME = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Byte> SHARINGAN = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> BYAKUGAN = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> TAILS = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> CLOAK = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.BOOLEAN);
    /** The keyframe animation the client should play (same files as players), its length, and a counter that restarts it. */
    private static final EntityDataAccessor<String> ANIMATION = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> ANIMATION_TICKS = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ANIMATION_SEQ = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.INT);
    /** Ticks the current combat animation fades in over (0 = its own blend): Garou's copied moves. */
    private static final EntityDataAccessor<Byte> ANIMATION_BLEND = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.BYTE);
    /** Fighting style id (for the stance loop) and whether they're in a fight right now. */
    private static final EntityDataAccessor<String> STYLE = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> FIGHTING = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.BOOLEAN);
    /** The Mangekyō's look (0 = none; see dojutsu/Mangekyo#look). Set from saved data by dojutsu/MangekyoNpcs. */
    private static final EntityDataAccessor<Integer> MANGEKYO = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> EYE_STRAIN = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.INT); // 0-100, as the face shows it
    /** The sub-stance's stance animation, and the sub-stance (low 3 bits) with its switch ticks (the rest). */
    private static final EntityDataAccessor<String> STANCE = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Byte> SUB_STANCE = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.BYTE);
    /** A jinchūriki ninja calls on its beast below this fraction of its health. */
    public static final float CLOAK_HEALTH = 0.35f;

    /** Clan id, chosen when first needed (or from the {@code Clan} NBT tag). */
    private String clanId = "";
    /** A mixed ninja's blood (docs/WAVE_UNIQUE.md Part A): both clans, inherited perks, rolled natures; NONE = one clan as its file says. */
    private com.noirm.clan.Bloodline blood = com.noirm.clan.Bloodline.NONE;
    private final EnumMap<Nature, Float> natures = new EnumMap<>(Nature.class);
    private final List<ResourceLocation> jutsu = new ArrayList<>();

    /** Whether the jinchūriki roll has happened (or Tails came from NBT). */
    private boolean tailsDecided;
    private boolean beastReleased;
    /** The player whose crew this ninja is in, or null. */
    private java.util.UUID leader;
    /** The leader who last dismissed them: they part as friends (null if they never had one). */
    private java.util.UUID partedFrom;
    /** Beaten: waiting for {@code yieldedTo} to invite them, until {@code yieldedUntil}. */
    private java.util.UUID yieldedTo;
    private long yieldedUntil;
    /** Their look: a {@link NinjaLook} key ({@code "<clan folder>:<hex seed>"}), picked for the clan. */
    /** What they wear besides their gear ({@link com.noirm.wear.Folk}). */
    private static final EntityDataAccessor<String> CLOTHES = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> SKIN = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.STRING);
    /** What they are training just now ({@code Workouts.code}), or nothing. */
    private static final EntityDataAccessor<String> DRILL = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.STRING);
    /** Whether their clan gear was handed out already (see {@code gear/ClanOutfits}). */
    private boolean gearRolled;
    /** Not grown up yet: small, with a child's head (clanlife). */
    private static final EntityDataAccessor<Boolean> CHILD = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> IN_CREW = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.BOOLEAN);
    /** A holographic copy in the simulation (science.Simulator): drawn as a hologram, drops nothing, never yields or joins. */
    private static final EntityDataAccessor<Boolean> SIM_COPY = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.BOOLEAN);
    /** A figure of the mindscape (mind.Mindscape; 0 = none, see {@code mind.MindForm}): also a sim copy, drawn in its own look. */
    private static final EntityDataAccessor<Byte> MIND_FORM = SynchedEntityData.defineId(SparringNinja.class, EntityDataSerializers.BYTE);
    /** Fighting style; chosen when first needed (or from the {@code Style} NBT tag). */
    private ResourceLocation style;
    private float speed = ShinobiData.DEFAULT_STAT;
    private float taijutsu = ShinobiData.DEFAULT_STAT;
    /** Below 0: "same as their speed/taijutsu average" (until they train it on their own). */
    private float vitality = -1;
    private float reserves = -1;
    /** DUR (APX 0.1); below 0: same as their strength, like vitality. */
    private float durability = -1;
    /** Training XP per stat (crew mates grow; see {@code AllyTraining}). */
    private final float[] statXp = new float[com.noirm.training.TrainingSystem.Stat.values().length];
    private com.noirm.ally.Order order = com.noirm.ally.Order.FOLLOW;
    /** Jutsu their leader taught them (kept on top of their clan's). */
    private final List<ResourceLocation> taught = new ArrayList<>();
    /** Respect for their leader, 0–100 (see {@code AllyMind}). */
    private float respect = 50f;
    private com.noirm.ally.Trait trait;
    /** Jutsu mastery XP (crew mates master what they use). */
    private final java.util.Map<ResourceLocation, Integer> jutsuXp = new java.util.HashMap<>();
    /** The jutsu a crew mate has equipped (up to 4); empty = they pick from what they know. */
    private final List<ResourceLocation> loadout = new ArrayList<>();
    public static final int LOADOUT_SLOTS = 4;
    /**
     * Lives in a village (placed by world generation). Residents never challenge players just for
     * entering combat mode; they fight back when attacked, or when their village is attacked.
     */
    private boolean resident;
    /** What a resident does in their village ({@code VillagePlan.Role} name; "" = just lives there). */
    private String villageRole = "";
    /** A resident's route: rooftops for runners, the wall walk for patrols (see {@code VillageRoutineGoal}). */
    private final List<net.minecraft.core.BlockPos> route = new ArrayList<>();

    public SparringNinja(EntityType<? extends SparringNinja> type, Level level) {
        super(type, level);
        xpReward = 5;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40)
                .add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.FOLLOW_RANGE, 24)
                .add(Attributes.ATTACK_DAMAGE, 1);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(POSE, (byte) Pose.IDLE.ordinal());
        entityData.define(CLAN_NAME, "");
        entityData.define(SHARINGAN, (byte) 0);
        entityData.define(BYAKUGAN, false);
        entityData.define(TAILS, (byte) 0);
        entityData.define(CLOAK, false);
        entityData.define(IN_CREW, false);
        entityData.define(CHILD, false);
        entityData.define(SKIN, "");
        entityData.define(DRILL, "");
        entityData.define(CLOTHES, "");
        entityData.define(ANIMATION, "");
        entityData.define(ANIMATION_TICKS, 0);
        entityData.define(ANIMATION_SEQ, 0);
        entityData.define(ANIMATION_BLEND, (byte) 0);
        entityData.define(STYLE, "");
        entityData.define(FIGHTING, false);
        entityData.define(MANGEKYO, 0);
        entityData.define(EYE_STRAIN, 0);
        entityData.define(STANCE, "");
        entityData.define(SUB_STANCE, (byte) (2 << 3));
        entityData.define(SIM_COPY, false);
        entityData.define(MIND_FORM, (byte) 0);
    }

    /** The mindscape figure's form ({@code mind.MindForm} ordinal), 0 if this isn't one. */
    public int mindForm() {
        return entityData.get(MIND_FORM);
    }

    /** Makes this a mindscape figure of {@code form} (before it's added to the level); figures are sim copies too. */
    public void setMindForm(int form) {
        entityData.set(SIM_COPY, true);
        entityData.set(MIND_FORM, (byte) form);
    }

    /** Client: the tick ink last ran off them ({@code client/science/DreamInk}). */
    public int dreamInk;

    /** Whether this is only somebody's memory of them ({@code science/Simulator}). */
    public boolean isSimCopy() {
        return entityData.get(SIM_COPY);
    }

    /** Makes this a simulation copy (before it's added to the level). */
    public void markSimCopy() {
        entityData.set(SIM_COPY, true);
    }

    /** A picture of somebody (client): how they look, and nothing else about them. */
    public void previewLook(String skin) {
        entityData.set(SKIN, NinjaLook.normalize(skin));
    }

    /** The sim screen's preview (client): the look, eyes and clan name a record carries. */
    public void previewFrom(CompoundTag tag, String clanName) {
        if (!tag.getString("Skin").isEmpty()) {
            entityData.set(SKIN, NinjaLook.normalize(tag.getString("Skin")));
        }
        entityData.set(SHARINGAN, tag.getByte("Sharingan"));
        entityData.set(CLAN_NAME, clanName);
        entityData.set(SIM_COPY, true);
    }

    @Override
    public void aiStep() {
        if (!level().isClientSide() && isSimCopy() && !com.noirm.science.Simulator.owns(this) && !com.noirm.mind.Mindscape.owns(this)) {
            discard(); // a copy whose simulation ended (or a copy saved by a crash): it was never real
            return;
        }
        if (!level().isClientSide() && tickCount % 40 == 5) {
            entityData.set(CLOTHES, com.noirm.wear.Folk.of(this)); // gloves, a pouch, a coat when it rains
        }
        if (!level().isClientSide() && clanId.isEmpty() && rollsClan() && !com.noirm.master.Pupils.is(this) && level().getServer() != null) {
            // NPCs roll one or two clans like the player (docs/WAVE_UNIQUE.md A.6)
            com.noirm.clan.Bloodline rolled = com.noirm.clan.Bloodlines.roll(level().getServer(), getRandom());
            Clan dominant = WorldClans.get(level().getServer()).find(rolled.dominant()).orElseThrow();
            joinLineage(rolled);
            com.noirm.dojutsu.SharinganAwakening.rollNpcDormant(this, dominant); // some Uchiha haven't awakened yet
        }
        if (!level().isClientSide() && !tailsDecided) {
            tailsDecided = true;
            int maxTails = BijuSystem.npcMaxTails(Math.max(combatSpeed(), combatTaijutsu()));
            if (maxTails > 0 && getRandom().nextFloat() < BijuSystem.NPC_JINCHURIKI_CHANCE) {
                sealBeast(1 + getRandom().nextInt(maxTails));
            }
        }
        if (!level().isClientSide() && tails() > 0) {
            tickJinchuriki();
        }
        if (!level().isClientSide()) {
            settleJutsuSet(); // personal jutsu set (see the section at the end)
            tickCrew();
            boolean carrying = com.noirm.downed.Carry.isCarrying(this);
            if (!isYielded() && !carrying) {
                Threat.tick(this); // turn on whoever is hurting them most
            }
            tickChakra();
            if (!carrying) {
                com.noirm.world.wild.WildNinjas.tick(this); // wild groups: fight together, leave the wild for a crew
            }
            com.noirm.ally.AllyFood.tickSelfFeed(this);
            com.noirm.pills.NpcPills.tick(this); // a blood or soldier pill in a fight, sparingly
            syncAnimationState();
        }
        super.aiStep();
    }

    // ---------------------------------------------------------------- chakra (NPCs pay for their jutsu too)

    /** Chakra regained per tick, and how much faster out of a fight. */
    public static final float CHAKRA_REGEN_PER_TICK = 0.25f;
    public static final float CHAKRA_REGEN_RESTING = 2f;
    /** The least max chakra a ninja has, however low their reserves. */
    public static final float MIN_MAX_CHAKRA = 40f;

    /** Current chakra; below 0 = full (not spent yet). */
    private float chakra = -1f;
    /** How many jutsu they've cast (this session; for tests and tuning). */
    private int jutsuCasts;

    /** Max chakra, from reserves like a player's: 100 at 10, +5 per point above. */
    public float maxChakra() {
        // Their clan's pool counts, capped (Perks.NPC_POOL_CAP): an Uzumaki ninja casts more, but not forever.
        return Math.max(MIN_MAX_CHAKRA, (ShinobiData.DEFAULT_MAX_CHAKRA
                + (combatReserves() - ShinobiData.DEFAULT_STAT) * com.noirm.training.TrainingSystem.CHAKRA_PER_RESERVES)
                * com.noirm.traits.Perks.npcPoolMultiplier(this) * com.noirm.run.RunRules.chakraScale()); // scarce-chakra worlds
    }

    public float chakra() {
        return chakra < 0 ? maxChakra() : Math.min(chakra, maxChakra());
    }

    public void setChakra(float value) {
        chakra = Mth.clamp(value, 0f, maxChakra());
    }

    /** Spends {@code cost} chakra if they have it. */
    public boolean tryUseChakra(float cost) {
        if (chakra() < cost) {
            return false;
        }
        setChakra(chakra() - cost);
        return true;
    }

    public int jutsuCasts() {
        return jutsuCasts;
    }

    /** Called by {@code JutsuCaster.npcCast} after each cast. */
    public void onJutsuCast() {
        jutsuCasts++;
    }

    /** {@link #onJutsuCast()} knowing which jutsu (a shadow clone remembers it for its owner). */
    public void onJutsuCast(net.minecraft.resources.ResourceLocation id) {
        onJutsuCast();
    }

    /** Whether chakra comes back on its own (a shadow clone only has the share it was made with). */
    protected boolean regeneratesChakra() {
        return true;
    }

    private void tickChakra() {
        if (regeneratesChakra() && chakra >= 0 && chakra < maxChakra()) {
            setChakra(chakra + CHAKRA_REGEN_PER_TICK * (getTarget() == null ? CHAKRA_REGEN_RESTING : 1f));
        }
    }

    // ---------------------------------------------------------------- crew (allies)

    public java.util.UUID leaderId() {
        return leader;
    }

    @Override
    public String clothes() {
        return entityData.get(CLOTHES);
    }

    /** Their look key ({@link NinjaLook}), or "" before a clan is known. */
    public String outfit() {
        return entityData.get(SKIN);
    }

    public void changeOutfit(String outfit) {
        setOutfit(NinjaLook.normalize(outfit));
    }

    public boolean gearRolled() {
        return gearRolled;
    }

    public void setGearRolled(boolean rolled) {
        gearRolled = rolled;
    }

    /** Leaves their leader's crew (dismissed): back to being their own ninja, no hard feelings. */
    public void leaveCrew() {
        partedFrom = leader == null ? partedFrom : leader;
        leader = null;
        order = com.noirm.ally.Order.FOLLOW;
        entityData.set(IN_CREW, false);
        setTarget(null);
        setPose(net.minecraft.world.entity.Pose.STANDING);
    }

    protected void setOutfit(String outfit) {
        entityData.set(SKIN, outfit);
    }

    /** Grows them up, or makes them a child again. */
    public void setChild(boolean child) {
        entityData.set(CHILD, child);
        refreshDimensions();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (CHILD.equals(key)) {
            refreshDimensions();
        }
    }

    @Override
    public boolean isBaby() {
        return entityData.get(CHILD);
    }

    public boolean inCrew() {
        return entityData.get(IN_CREW);
    }

    public boolean isYielded() {
        return yieldedTo != null && level().getGameTime() < yieldedUntil;
    }

    /** Who they yielded to (null if nobody). */
    public java.util.UUID yieldedTo() {
        return isYielded() ? yieldedTo : null;
    }

    public void setYielded(java.util.UUID to, long until) {
        yieldedTo = to;
        yieldedUntil = until;
        setPose(net.minecraft.world.entity.Pose.SWIMMING); // down: prone, crawling (docs/WAVE_DOWNED_POLISH.md)
        if (!level().isClientSide() && to != null) {
            stopFighting();
        }
    }

    /**
     * Down: the fight is over for them (the owner, 2026-12-09: "im getting attacked by dying ninjas"). No target, the
     * swing they were winding up is cut off, their jutsu and modes end, the guard drops.
     */
    public void stopFighting() {
        super.setTarget(null);
        com.noirm.combat.CombatSystem.stun(this, 2); // cuts off a swing in its wind-up
        com.noirm.combat.CombatSystem.setGuard(this, false);
        com.noirm.combat.CombatSystem.setCombatMode(this, false);
        com.noirm.jutsu.JutsuCaster.cancel(this);
        com.noirm.jutsu.ModeSystem.end(this);
    }

    /** A downed ninja takes no new target (until they're hit and fight on, or get back up). */
    @Override
    public void setTarget(@javax.annotation.Nullable LivingEntity target) {
        if (target != null && !level().isClientSide() && (isYielded() || com.noirm.downed.Carry.isCarried(this) || com.noirm.clanlife.Arrests.isTied(this))) {
            return;
        }
        super.setTarget(target);
    }

    /** Carried to safety by a group mate (downed.Carry): back on their feet, wounded, with their group. */
    public void recoverFromYield() {
        yieldedTo = null;
        yieldedUntil = 0L;
        setPose(net.minecraft.world.entity.Pose.STANDING);
        setHealth(Math.max(getHealth(), getMaxHealth() * com.noirm.downed.Downed.REVIVE_HEALTH));
    }

    /** Down (yielded): the crawling hitbox, like a player's. */
    @Override
    public net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) {
        net.minecraft.world.entity.EntityDimensions d = super.getDimensions(pose);
        return pose == net.minecraft.world.entity.Pose.SWIMMING ? net.minecraft.world.entity.EntityDimensions.scalable(d.width, Math.min(d.height, 0.6f)) : d;
    }

    /** Carried (downed.Carry): sits as low on the carrier as a carried player does. */
    @Override
    public double getMyRidingOffset() {
        return getPose() == net.minecraft.world.entity.Pose.SWIMMING ? -0.35 : super.getMyRidingOffset();
    }

    /** A body on their shoulders never steers them. */
    @Override
    @javax.annotation.Nullable
    public LivingEntity getControllingPassenger() {
        return null;
    }

    public void joinCrew(java.util.UUID player) {
        leader = player;
        if (resident) {
            resident = false; // they leave the village to follow you
            clearRestriction();
        }
        yieldedTo = null;
        order = com.noirm.ally.Order.FOLLOW;
        // From now on they train their own toughness and chakra.
        vitality = combatVitality();
        reserves = combatReserves();
        durability = combatDurability();
        entityData.set(IN_CREW, true);
        jutsuSettled = true; // a recruit keeps the jutsu they came with
        setTarget(null);
        setPose(net.minecraft.world.entity.Pose.STANDING);
        setPersistenceRequired();
    }

    public boolean isWaiting() {
        return order != com.noirm.ally.Order.FOLLOW;
    }

    public com.noirm.ally.Order order() {
        return order;
    }

    public void setOrder(com.noirm.ally.Order order) {
        this.order = order;
        getNavigation().stop();
        if (order != com.noirm.ally.Order.MEDITATE && getPose() == net.minecraft.world.entity.Pose.CROUCHING && !isYielded()) {
            setPose(net.minecraft.world.entity.Pose.STANDING);
        }
    }

    public List<ResourceLocation> taughtJutsu() {
        return taught;
    }

    // ---------------------------------------------------------------- mind (crew mates)

    public float respect() {
        return respect;
    }

    public void setRespect(float value) {
        respect = Mth.clamp(value, 0f, 100f);
    }

    public com.noirm.ally.Trait trait() {
        if (trait == null) {
            trait = com.noirm.ally.Trait.values()[getRandom().nextInt(com.noirm.ally.Trait.values().length)];
        }
        return trait;
    }

    public int jutsuMastery(ResourceLocation id) {
        return com.noirm.jutsu.JutsuBook.levelFor(jutsuXp.getOrDefault(id, 0), com.noirm.jutsu.JutsuBook.maxMastery(id));
    }

    public void addJutsuXp(ResourceLocation id, int amount) {
        if (leader == null) {
            return; // only crew mates grow
        }
        int before = jutsuMastery(id);
        jutsuXp.merge(id, amount, Integer::sum);
        if (jutsuMastery(id) > before) {
            var player = leaderPlayer();
            if (player != null) {
                player.sendSystemMessage(Component.translatable("message.noirm.ally.mastery", getDisplayName(),
                        com.noirm.dojutsu.Sharingan.jutsuName(id), jutsuMastery(id)).withStyle(net.minecraft.ChatFormatting.AQUA));
            }
            onMasteryLevel(id, jutsuMastery(id)); // they may work out a new jutsu (see the section at the end)
        }
    }

    public List<ResourceLocation> loadout() {
        return loadout;
    }

    /** Equips {@code id} (or unequips it if it's already equipped). Returns whether it's equipped now. */
    public boolean toggleLoadout(ResourceLocation id) {
        if (loadout.remove(id)) {
            return false;
        }
        if (loadout.size() < LOADOUT_SLOTS && jutsu.contains(id)) {
            loadout.add(id);
            return true;
        }
        return false;
    }

    /** What they actually cast: their equipped jutsu, or everything they know if none are. */
    public List<ResourceLocation> castableJutsu() {
        if (leader != null && !loadout.isEmpty()) {
            return loadout;
        }
        return jutsu;
    }

    /** Their leader teaches them a jutsu. */
    public void teach(ResourceLocation id) {
        if (!taught.contains(id)) {
            taught.add(id);
        }
        if (!jutsu.contains(id)) {
            jutsu.add(id);
        }
    }

    // ---------------------------------------------------------------- stats (crew mates train)

    public float stat(com.noirm.training.TrainingSystem.Stat stat) {
        return switch (stat) {
            case SPEED -> speed;
            case TAIJUTSU -> taijutsu;
            case VITALITY -> combatVitality();
            case RESERVES -> combatReserves();
            case DURABILITY -> combatDurability();
        };
    }

    public void setStat(com.noirm.training.TrainingSystem.Stat stat, float value) {
        switch (stat) {
            case SPEED -> setCombatStats(value, taijutsu);
            case TAIJUTSU -> setCombatStats(speed, value);
            case VITALITY -> {
                vitality = Mth.clamp(value, 1f, ShinobiData.MAX_STAT);
                setCombatStats(speed, taijutsu);
            }
            case RESERVES -> reserves = Mth.clamp(value, 1f, ShinobiData.MAX_STAT);
            case DURABILITY -> durability = Mth.clamp(value, 1f, ShinobiData.MAX_STAT);
        }
    }

    public float xp(com.noirm.training.TrainingSystem.Stat stat) {
        return statXp[stat.ordinal()];
    }

    public void setXp(com.noirm.training.TrainingSystem.Stat stat, float value) {
        statXp[stat.ordinal()] = Math.max(0, value);
    }

    @Override
    public float combatVitality() {
        return vitality >= 0 ? vitality : (speed + taijutsu) / 2f;
    }

    /** DUR: a ninja's strength (speed and taijutsu average) until they train it in a crew; clones have none. */
    @Override
    public float combatDurability() {
        if (this instanceof ShadowClone) {
            return ShinobiData.DEFAULT_STAT;
        }
        return durability >= 0 ? durability : (speed + taijutsu) / 2f;
    }

    @Override
    public float combatReserves() {
        return reserves >= 0 ? reserves : (speed + taijutsu) / 2f;
    }

    private net.minecraft.world.entity.player.Player leaderPlayer() {
        return leader == null ? null : level().getPlayerByUUID(leader);
    }

    private void tickCrew() {
        if (yieldedTo != null && !isYielded()) {
            yieldedTo = null; // nobody answered: back on their feet
            setPose(net.minecraft.world.entity.Pose.STANDING);
        }
        if (isYielded()) {
            setTarget(null);
            com.noirm.downed.Downed.tickYielded(this); // crawl off; a group mate may carry them away
            return;
        }
        if (com.noirm.downed.Carry.isCarrying(this)) {
            return; // carrying a body to safety (downed.Carry steers)
        }
        var player = leaderPlayer();
        if (player == null || !player.isAlive()) {
            return;
        }
        if (tickCount % 100 == 0) {
            com.noirm.ally.AllyMind.drift(this, player);
            com.noirm.workout.CrewPlans.tick(this);
        }
        com.noirm.ally.AllyMind.support(this, player);
        com.noirm.ally.NatureTeaching.tick(this, player);
        com.noirm.ally.CrewFusion.tick(this, player); // a combined nature they're fusing themselves
        // Who to fight, where to be, and their job (follow / guard / patrol / train / meditate…).
        com.noirm.ally.CrewBrain.tick(this, player);
    }

    @Override
    public boolean isAlliedTo(net.minecraft.world.entity.Entity other) {
        if (other instanceof LivingEntity living && leader != null && com.noirm.ally.Crew.sameSide(this, living)) {
            return true;
        }
        if (resident && com.noirm.world.village.VillageResidents.isResident(other)) {
            return true; // neighbours don't feud over a stray hit
        }
        if (com.noirm.world.wild.WildNinjas.sameGroup(this, other)) {
            return true; // travelling together
        }
        if (com.noirm.world.event.WorldEvents.sameSide(this, other)) {
            return true; // the same side of a war
        }
        if (isSimCopy() && other instanceof SparringNinja ninja && ninja.isSimCopy()) {
            return true; // copies in one simulation fight together
        }
        return super.isAlliedTo(other);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide() && source.getEntity() instanceof LivingEntity attacker && leader != null
                && com.noirm.ally.Crew.sameSide(this, attacker)) {
            if (attacker instanceof Player && tickCount % 10 == 0) {
                com.noirm.ally.AllyMind.respect(this, -3f, "message.noirm.ally.hurt_by_you");
            }
            return false; // a stray hit from your own side
        }
        if (!level().isClientSide() && com.noirm.downed.Downed.executes(this, source)) {
            yieldedTo = null; // the victor strikes a yielded (downed) enemy: an execution
            invulnerableTime = 0;
            return super.hurt(source, getHealth() + getAbsorptionAmount() + 1000f);
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide()) {
            com.noirm.ally.AllyTraining.onDamageTaken(this, source.getEntity(), amount);
            if (resident && !com.noirm.clanlife.Spar.between(this, source.getEntity())) {
                com.noirm.world.village.VillageResidents.raiseAlarm(this, source.getEntity());
            }
        }
        if (hurt && !level().isClientSide() && isAlive() && canYield() && !com.noirm.clanlife.Spar.sparring(this) && source.getEntity() instanceof Player player
                && getHealth() < getMaxHealth() * com.noirm.ally.Crew.YIELD_HEALTH && !isYielded()) {
            com.noirm.ally.Crew.yieldTo(this, player);
        } else if (hurt && isYielded() && source.getEntity() != null) {
            yieldedTo = null; // attacked while yielding: they fight on
            setPose(net.minecraft.world.entity.Pose.STANDING);
        }
        return hurt;
    }

    /** Whether a clan is rolled for this ninja when it has none (masters keep their own look and skills). */
    protected boolean rollsClan() {
        return true;
    }

    /** Whether this ninja can ever join a player's crew (masters can't). */
    public boolean recruitable() {
        return !isSimCopy();
    }

    /** Whether this ninja can be beaten into joining (not clones, not cloaked jinchūriki, not crew). */
    protected boolean canYield() {
        return leader == null && !isCloaked() && !isSimCopy() // copies fight until they break apart
                && !com.noirm.regent.Regent.isHe(this); // (his fight ends in his own way)
    }

    @Override
    protected net.minecraft.world.InteractionResult mobInteract(Player player, net.minecraft.world.InteractionHand hand) {
        if (hand != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return super.mobInteract(player, hand);
        }
        if (level().isClientSide()) {
            // (The client doesn't know the leader: a crew mate offered food is being fed, not eaten by you.)
            boolean feeding = inCrew() && !player.isShiftKeyDown() && com.noirm.ally.AllyFood.isFood(player.getItemInHand(hand), this);
            // (Sneak + an eye in hand: giving them the eye, not operating on yourself.)
            feeding |= inCrew() && player.isShiftKeyDown() && player.getItemInHand(hand).getItem() instanceof com.noirm.dojutsu.SharinganEyeItem;
            return feeding || isYielded() || player.getUUID().equals(leader) ? net.minecraft.world.InteractionResult.SUCCESS
                    : super.mobInteract(player, hand);
        }
        if (isYielded() && player.getUUID().equals(yieldedTo) && player.isShiftKeyDown()) {
            com.noirm.downed.Downed.spare(player, this); // sneak + use: spared, they flee
            return net.minecraft.world.InteractionResult.CONSUME;
        }
        if (isYielded() && player.getUUID().equals(yieldedTo)) {
            com.noirm.ally.Crew.recruit(player, this);
            return net.minecraft.world.InteractionResult.CONSUME;
        }
        if (player.getUUID().equals(leader)) {
            // Food in hand: feed them (sneak still gives orders, anything else opens their screen).
            if (!player.isShiftKeyDown() && com.noirm.ally.AllyFood.isFood(player.getItemInHand(hand), this)) {
                com.noirm.ally.AllyFood.feed(this, player, hand);
                return net.minecraft.world.InteractionResult.CONSUME;
            }
            if (player.isShiftKeyDown() && player.getItemInHand(hand).getItem() instanceof com.noirm.dojutsu.SharinganEyeItem) {
                com.noirm.ally.CrewEyes.giveEye(player, this, player.getItemInHand(hand)); // a Sharingan for them
                return net.minecraft.world.InteractionResult.CONSUME;
            }
            if (player.isShiftKeyDown()) {
                com.noirm.ally.CrewBrain.giveOrder(this, order == com.noirm.ally.Order.FOLLOW ? com.noirm.ally.Order.WAIT
                        : com.noirm.ally.Order.FOLLOW, player);
                player.displayClientMessage(Component.translatable(isWaiting() ? "message.noirm.crew.wait" : "message.noirm.crew.follow",
                        getDisplayName()), true);
            } else if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                com.noirm.ally.AllyMenu.open(serverPlayer, this);
            }
            return net.minecraft.world.InteractionResult.CONSUME;
        }
        if (getClass() == SparringNinja.class && player instanceof net.minecraft.server.level.ServerPlayer speaker && com.noirm.talk.Neighbours.listens(speaker, this)
                && com.noirm.talk.Neighbours.open(speaker, this) != null) {
            return net.minecraft.world.InteractionResult.CONSUME; // just talking (docs/WAVE_MASTERS_PEOPLE.md)
        }
        return super.mobInteract(player, hand);
    }

    /**
     * Takes on a rolled bloodline (docs/WAVE_UNIQUE.md A.6): the dominant clan as {@link #joinClan}, then the
     * blood's natures and the second clan's name. Its perks come from the blood ({@code Perks.totals}).
     */
    public void joinLineage(com.noirm.clan.Bloodline rolled) {
        if (level().getServer() == null) {
            return;
        }
        WorldClans clans = WorldClans.get(level().getServer());
        Clan dominant = clans.find(rolled.dominant()).orElse(null);
        if (dominant == null) {
            return;
        }
        joinClan(dominant);
        blood = rolled;
        Clan second = rolled.isPure() ? null : clans.find(rolled.second()).orElse(null);
        if (second != null) {
            entityData.set(CLAN_NAME, dominant.name() + "-" + second.name());
            if (!level().isClientSide() && !(this instanceof ShadowClone) && getRandom().nextBoolean()) {
                com.noirm.gear.ClanOutfits.equip(this, second, getRandom()); // clan clothing from either parent
            }
        }
        if (!rolled.natures().isEmpty()) {
            natures.clear();
            natures.putAll(rolled.natures());
            allyState.learned().forEach(natures::putIfAbsent);
            rebuildJutsu();
        }
        com.noirm.traits.Perks.forget(this);
    }

    /** The ninja's blood: both clans (Lineage API, docs/CLANS.md); NONE for a single clan as its file says. */
    public com.noirm.clan.Bloodline blood() {
        return blood;
    }

    /** The second clan's id, or "". */
    public String secondClanId() {
        return blood.second();
    }

    /** Takes on a clan's natures, jutsu and (for the Uchiha) an active Sharingan. */
    public void joinClan(Clan clan) {
        clanId = clan.id();
        blood = com.noirm.clan.Bloodline.NONE;
        entityData.set(CLAN_NAME, clan.name());
        if (!NinjaLook.fits(entityData.get(SKIN), clan.id()) && !NinjaLook.ownFace(entityData.get(SKIN))) {
            entityData.set(SKIN, NinjaLook.random(clan.id(), getRandom()));
        }
        if (!level().isClientSide() && !(this instanceof ShadowClone)) com.noirm.gear.ClanOutfits.equip(this, clan, getRandom());
        natures.clear();
        natures.putAll(clan.natures());
        allyState.learned().forEach(natures::putIfAbsent); // natures their leader taught them
        int implanted = allyState.eyeImplanted() ? entityData.get(SHARINGAN) : 0; // an eye you gave them stays
        entityData.set(SHARINGAN, (byte) (clan.hasSharingan() ? 1 + getRandom().nextInt(3) : implanted));
        // Hyūga fight with the Byakugan open (its techniques can be in their set).
        entityData.set(BYAKUGAN, clan.hasByakugan());
        rebuildJutsu(); // a personal, limited set: see the section at the end
        if (tails() > 0) {
            sealBeast(tails()); // keeps the Tailed Beast Ball
        }
    }

    public String clanId() {
        return clanId;
    }

    public List<ResourceLocation> knownJutsu() {
        return jutsu;
    }

    @Override
    public float jutsuAffinity(Nature nature) {
        return natures.getOrDefault(nature, 0f);
    }

    @Override
    public int activeSharinganStage() {
        return entityData.get(SHARINGAN);
    }

    // ---------------------------------------------------------------- jinchūriki

    public int tails() {
        return entityData.get(TAILS);
    }

    /** Whether this ninja's beast (or none) is settled, so no random jinchūriki roll is still to come. */
    public boolean tailsSettled() {
        return tailsDecided;
    }

    /** Seals a tailed beast into this ninja: it will use the cloak (and the Tailed Beast Ball) when hurt. */
    public void sealBeast(int tails) {
        tailsDecided = true;
        entityData.set(TAILS, (byte) Mth.clamp(tails, 0, BijuData.MAX_TAILS));
        if (tails > 0 && JutsuData.get(BijuSystem.BEAST_BALL) != null && !jutsu.contains(BijuSystem.BEAST_BALL)) {
            jutsu.add(BijuSystem.BEAST_BALL);
        }
    }

    /** Forces the beast's cloak on or off (a shadow clone of a cloaked jinchūriki). */
    public void setCloaked(boolean cloaked) {
        entityData.set(CLOAK, cloaked);
    }

    public boolean isCloaked() {
        return entityData.get(CLOAK);
    }

    @Override
    public int bijuCloakStage() {
        return isCloaked() ? 1 : 0;
    }

    private void tickJinchuriki() {
        if (!isCloaked() && getTarget() != null && getHealth() < getMaxHealth() * CLOAK_HEALTH) {
            entityData.set(CLOAK, true);
            playSound(SoundEvents.RAVAGER_ROAR, 1.5f, 1.3f);
        }
        // The cloak is drawn by every client from its look (docs/WAVE_UNIQUE_RUNS.md wave 4), and its tails hit.
        if (tickCount % com.noirm.biju.CloakLooks.CHECK_EVERY == 0) {
            com.noirm.biju.CloakLooks.update(this, false);
        }
        if (isCloaked() && tickCount % 2 == 0) {
            com.noirm.biju.TailLash.tick(this);
        }
    }

    /** When a jinchūriki dies, its beast breaks free, and it remembers who did it. */
    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!level().isClientSide()) {
            com.noirm.ally.Crew.onDeath(this);
        }
        if (beastReleased || level().isClientSide() || tails() == 0 || !(level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return;
        }
        beastReleased = true;
        TailedBeast beast = com.noirm.registry.NoirmEntities.TAILED_BEAST.get().create(level);
        if (beast == null) {
            return;
        }
        beast.setTails(tails());
        beast.moveTo(getX(), getY(), getZ(), getYRot(), 0f);
        if (source.getEntity() instanceof net.minecraft.world.entity.LivingEntity killer) {
            beast.setTarget(killer);
        }
        level.addFreshEntity(beast);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + 1, getZ(), 1, 0, 0, 0, 0);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.RAVAGER_ROAR, net.minecraft.sounds.SoundSource.HOSTILE, 3f, 0.5f);
        for (Player player : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(48))) {
            player.sendSystemMessage(Component.translatable("message.noirm.beast.breaks_free", BijuSystem.beastName(tails()))
                    .withStyle(net.minecraft.ChatFormatting.RED));
        }
    }

    @Override
    public boolean byakuganActive() {
        return entityData.get(BYAKUGAN);
    }

    /** Sets the active Sharingan (0–3 tomoe); only meaningful for clans that carry it. */
    public void setSharinganStage(int tomoe) {
        entityData.set(SHARINGAN, (byte) Mth.clamp(tomoe, 0, 3));
        if (tomoe >= 2 && JutsuData.get(Sharingan.GENJUTSU) != null && !jutsu.contains(Sharingan.GENJUTSU)) {
            jutsu.add(Sharingan.GENJUTSU);
        }
    }

    /** The Mangekyō's look (0 = none). */
    public int mangekyoLook() {
        return entityData.get(MANGEKYO);
    }

    /** How worn a crew mate's Mangekyō is (0–100; {@code dojutsu/MangekyoNpcs}). */
    public int eyeStrain() {
        return entityData.get(EYE_STRAIN);
    }

    public void setEyeStrain(int strain) {
        entityData.set(EYE_STRAIN, strain);
    }

    public void setMangekyoLook(int look) {
        entityData.set(MANGEKYO, look);
        rerollJutsuIfUnsettled();
    }

    @Override
    public Component getName() {
        String clan = entityData.get(CLAN_NAME);
        if (inCrew() && !hasCustomName()) {
            Component base = clan.isEmpty() ? super.getName() : Component.translatable("entity.noirm.sparring_ninja.of_clan", super.getName(), clan);
            return Component.translatable("entity.noirm.sparring_ninja.crew", base);
        }
        return hasCustomName() || clan.isEmpty() ? super.getName()
                : Component.translatable("entity.noirm.sparring_ninja.of_clan", super.getName(), clan);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(0, new com.noirm.dojutsu.EyeFear.Run(this)); // eyes the whole world tells stories about
        goalSelector.addGoal(1, new NinjaFightGoal(this));
        goalSelector.addGoal(2, new NinjaThrowGoal(this)); // throwables from range, alongside the fight
        // Residents walk back home after a fight (does nothing for ninjas without a home).
        // Village life: patrols, rooftop running, practice (does nothing for ninjas without a role).
        goalSelector.addGoal(3, new com.noirm.world.village.VillageRoutineGoal(this));
        goalSelector.addGoal(3, new com.noirm.world.wild.WildTravelGoal(this)); // wild groups travel together (only wild ninjas)
        goalSelector.addGoal(4, new net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal(this, 1.0));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8) {
            @Override
            public boolean canUse() {
                return !inCrew() && super.canUse(); // crew mates go where their orders say
            }
        });
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        // A challenge: anyone who enters combat mode nearby gets a fight.
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, this::wouldChallenge));
        // Wild rogues attack players; wild squads hunt rogues (only wild ninjas).
        targetSelector.addGoal(2, new com.noirm.world.wild.WildTargetGoal(this));
        // Village residents keep monsters out of their village.
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, net.minecraft.world.entity.monster.Monster.class, 10, true, false,
                this::wouldDefendAgainst));
    }

    /**
     * Whether this resident goes after a monster that came into the village: any vanilla monster
     * but a creeper (they'd blow the houses up), and never this mod's own creatures.
     */
    public boolean wouldDefendAgainst(LivingEntity monster) {
        if (!resident || isYielded() || monster instanceof net.minecraft.world.entity.monster.Creeper
                || monster instanceof net.minecraft.world.entity.NeutralMob || !isWithinRestriction(monster.blockPosition())) {
            return false; // (not creepers, not endermen and the like, and only inside the patch they look after)
        }
        var key = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(monster.getType());
        return key != null && "minecraft".equals(key.getNamespace());
    }

    /**
     * Whether this ninja picks a fight with {@code target} on its own: free ninjas challenge anyone
     * in combat mode nearby. Crew mates, beaten ninjas and village residents don't.
     */
    public boolean wouldChallenge(LivingEntity target) {
        CombatState state = CombatStates.getIfPresent(target);
        return leader == null && !resident && !isYielded() && state != null && state.isCombatMode()
                && !target.getUUID().equals(partedFrom) // they don't turn on the leader who let them go
                && !com.noirm.dojutsu.EyeFear.daunted(this, target)
                && com.noirm.world.wild.WildNinjas.mayChallenge(this); // most wild groups leave you be
    }

    // ---------------------------------------------------------------- village residents

    public boolean isResident() {
        return resident;
    }

    /**
     * Makes this ninja live in a village: it stays within {@code radius} blocks of {@code home},
     * never despawns, and only fights when it or its village is attacked.
     */
    public void makeResident(net.minecraft.core.BlockPos home, int radius) {
        resident = true;
        restrictTo(home, radius);
        setPersistenceRequired();
    }

    /** They have no home any more, and nothing keeps them near it. */
    public void leaveHome() {
        resident = false;
        clearRestriction();
    }

    private com.noirm.workout.NinjaDrills drills;

    /** What they do on a training ground. */
    public com.noirm.workout.NinjaDrills drills() {
        if (drills == null) {
            drills = new com.noirm.workout.NinjaDrills(this);
        }
        return drills;
    }

    public String villageRole() {
        return villageRole;
    }

    public void setVillageRole(String role) {
        villageRole = role == null ? "" : role;
        rerollJutsuIfUnsettled();
    }

    /** The waypoints of this resident's routine (empty for most). */
    public List<net.minecraft.core.BlockPos> route() {
        return route;
    }

    public void setRoute(List<net.minecraft.core.BlockPos> points) {
        route.clear();
        route.addAll(points);
    }

    // ---------------------------------------------------------------- animation (synced to the client model)

    @Override
    public void playCombatAnimation(ResourceLocation animation, int durationTicks) {
        playCombatAnimation(animation, durationTicks, 0);
    }

    @Override
    public void playCombatAnimation(ResourceLocation animation, int durationTicks, int blendTicks) {
        entityData.set(ANIMATION_BLEND, (byte) Math.max(0, Math.min(40, blendTicks)));
        entityData.set(ANIMATION, animation.toString());
        entityData.set(ANIMATION_TICKS, Math.max(1, durationTicks));
        entityData.set(ANIMATION_SEQ, entityData.get(ANIMATION_SEQ) + 1);
        entityData.set(FIGHTING, true);
    }

    @Override
    public void setCombatStance(ResourceLocation stance, com.noirm.combat.SubStance subStance, int switchTicks) {
        entityData.set(STANCE, stance == null ? "" : stance.toString());
        entityData.set(SUB_STANCE, (byte) (subStance.ordinal() | (Math.min(31, switchTicks) << 3)));
    }

    /** The stance animation the server picked for the current sub-stance (empty = the style's own). */
    public String syncedStance() {
        return entityData.get(STANCE);
    }

    /** The current sub-stance (server-picked). */
    public com.noirm.combat.SubStance syncedSubStance() {
        return com.noirm.combat.SubStance.byId(entityData.get(SUB_STANCE) & 7);
    }

    /** Ticks a switch into the current sub-stance snaps over. */
    public int syncedStanceSwitch() {
        return (entityData.get(SUB_STANCE) >> 3) & 31;
    }

    /** The last combat animation started (empty if none yet). */
    public String animationId() {
        return entityData.get(ANIMATION);
    }

    public int animationTicks() {
        return entityData.get(ANIMATION_TICKS);
    }

    /** Ticks the current combat animation fades in over (0 = the animation's own). */
    public int animationBlend() {
        return entityData.get(ANIMATION_BLEND);
    }

    /** Goes up by one each time an animation starts, so the same move twice restarts it. */
    public int animationSeq() {
        return entityData.get(ANIMATION_SEQ);
    }

    /** The style as the client sees it (for the stance), e.g. {@code noirm:brawler}. */
    public String syncedStyle() {
        return entityData.get(STYLE);
    }

    /** In a fight: has a live target, or is mid-move. The client holds the style's stance then. */
    public boolean isFighting() {
        return entityData.get(FIGHTING);
    }

    private void syncAnimationState() {
        ResourceLocation current = combatStyle();
        entityData.set(STYLE, current == null ? "" : current.toString());
        LivingEntity target = getTarget();
        CombatState state = CombatStates.getIfPresent(this);
        boolean busy = state != null && state.phase() != com.noirm.combat.CombatPhase.IDLE;
        entityData.set(FIGHTING, (target != null && target.isAlive()) || busy || (state != null && state.isGuarding()));
    }

    public Pose ninjaPose() {
        int index = entityData.get(POSE);
        Pose[] poses = Pose.values();
        return index >= 0 && index < poses.length ? poses[index] : Pose.IDLE;
    }

    @Override
    public void onCombatStateChanged(CombatState state) {
        Pose pose;
        if (state.isGuarding()) {
            pose = Pose.GUARD;
        } else {
            CombatMove move = state.currentMove();
            pose = switch (state.phase()) {
                case WINDUP -> move != null && move.hit().isHeavy() ? Pose.WINDUP_HEAVY : Pose.WINDUP_LIGHT;
                case ACTIVE -> Pose.ACTIVE;
                case STAGGER -> Pose.STAGGER;
                default -> Pose.IDLE;
            };
        }
        entityData.set(POSE, (byte) pose.ordinal());
    }

    @Override
    public float combatSpeed() {
        return speed;
    }

    @Override
    public float combatTaijutsu() {
        return taijutsu;
    }

    @Override
    public ResourceLocation combatStyle() {
        if (style == null && !level().isClientSide()) {
            // By clan and class: an Akimichi leans to sumo, a strong ninja may fight Iron Body (style JSON "npc").
            style = com.noirm.combat.StyleSystem.pickForNpc(getRandom(), taijutsu, byakuganActive(), clanId,
                    com.noirm.bounty.NinjaClass.of(this));
        }
        return style;
    }

    public void setCombatStyle(ResourceLocation style) {
        this.style = style;
    }

    public void setCombatStats(float speed, float taijutsu) {
        this.speed = Mth.clamp(speed, 1f, ShinobiData.MAX_STAT);
        this.taijutsu = Mth.clamp(taijutsu, 1f, ShinobiData.MAX_STAT);
        rerollJutsuIfUnsettled();
        var movement = getAttribute(Attributes.MOVEMENT_SPEED);
        if (movement != null) {
            movement.setBaseValue(0.32 * com.noirm.player.Movement.runMultiplier(this.speed));
        }
        // Stronger ninjas have more health too (on top of their durability): the same curve as players (wave "feel").
        var health = getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            boolean full = getHealth() >= getMaxHealth();
            float scale = inCrew() ? 1f : com.noirm.config.NoirmConfig.f(com.noirm.config.NoirmConfig.NPC_HEALTH); // config: difficulty.npcHealth (enemies only)
            health.setBaseValue(com.noirm.health.HealthCurve.npc(combatVitality(), (this.speed + this.taijutsu) / 2f) * scale); // the NOIRM health curve
            if (full || getHealth() > getMaxHealth()) {
                setHealth(getMaxHealth());
            }
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Speed", speed);
        tag.putBoolean("Child", isBaby());
        tag.putFloat("Taijutsu", taijutsu);
        tag.putString("Clan", clanId);
        if (!blood.dominant().isEmpty()) {
            tag.put("Blood", blood.save());
        }
        tag.putByte("Sharingan", entityData.get(SHARINGAN));
        tag.putInt("Tails", tails());
        if (style != null) {
            tag.putString("Style", style.toString());
        }
        tag.putString("Skin", outfit());
        tag.putBoolean("GearRolled", gearRolled);
        if (chakra >= 0) {
            tag.putFloat("Chakra", chakra);
        }
        if (resident) {
            tag.putBoolean("Resident", true);
            if (hasRestriction()) {
                tag.putLong("Home", getRestrictCenter().asLong());
                tag.putInt("HomeRadius", (int) getRestrictRadius());
            }
            if (!villageRole.isEmpty()) {
                tag.putString("VillageRole", villageRole);
            }
            if (!route.isEmpty()) {
                tag.putLongArray("Route", route.stream().mapToLong(net.minecraft.core.BlockPos::asLong).toArray());
            }
        }
        tag.put("Ally", allyState.save());
        if (isSimCopy()) {
            tag.putBoolean("SimCopy", true);
        }
        saveJutsuSet(tag);
        if (partedFrom != null) {
            tag.putUUID("PartedFrom", partedFrom);
        }
        if (leader != null) {
            tag.putUUID("Leader", leader);
            tag.putString("Order", order.name());
            tag.putFloat("Vitality", vitality);
            tag.putFloat("Reserves", reserves);
            tag.putFloat("Durability", durability);
            net.minecraft.nbt.CompoundTag xpTag = new net.minecraft.nbt.CompoundTag();
            for (var stat : com.noirm.training.TrainingSystem.Stat.values()) {
                xpTag.putFloat(stat.key(), xp(stat));
            }
            tag.put("StatXp", xpTag);
            net.minecraft.nbt.ListTag taughtTag = new net.minecraft.nbt.ListTag();
            taught.forEach(id -> taughtTag.add(net.minecraft.nbt.StringTag.valueOf(id.toString())));
            tag.put("Taught", taughtTag);
            // Workshop creations their leader taught them: kept as designs, so they still know them when the leader is away.
            net.minecraft.nbt.ListTag creationsTag = new net.minecraft.nbt.ListTag();
            for (ResourceLocation id : jutsu) {
                com.noirm.workshop.JutsuDesign design = com.noirm.workshop.WorkshopRegistry.design(id);
                if (design != null) {
                    creationsTag.add(design.save());
                }
            }
            tag.put("Creations", creationsTag);
            tag.putFloat("Respect", respect);
            tag.putString("Trait", trait().name());
            net.minecraft.nbt.CompoundTag masteryTag = new net.minecraft.nbt.CompoundTag();
            jutsuXp.forEach((id, xp) -> masteryTag.putInt(id.toString(), xp));
            tag.put("JutsuXp", masteryTag);
            net.minecraft.nbt.ListTag loadoutTag = new net.minecraft.nbt.ListTag();
            loadout.forEach(id -> loadoutTag.add(net.minecraft.nbt.StringTag.valueOf(id.toString())));
            tag.put("Loadout", loadoutTag);
        }
    }

    /** What they are training ({@code com.noirm.workout.NinjaDrills}), as its code; empty: nothing. */
    public String drill() {
        return entityData.get(DRILL);
    }

    public void setDrill(String code) {
        entityData.set(DRILL, code);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setChild(tag.getBoolean("Child"));
        setCombatStats(tag.contains("Speed") ? tag.getFloat("Speed") : ShinobiData.DEFAULT_STAT,
                tag.contains("Taijutsu") ? tag.getFloat("Taijutsu") : ShinobiData.DEFAULT_STAT);
        if (tag.contains("Tails")) {
            sealBeast(tag.getInt("Tails"));
        }
        if (!tag.getString("Skin").isEmpty()) {
            entityData.set(SKIN, NinjaLook.normalize(tag.getString("Skin"))); // old "clan/n" outfits too
        }
        // Ninjas saved before clan gear existed get theirs once, when they rejoin their clan below.
        gearRolled = tag.getBoolean("GearRolled");
        chakra = tag.contains("Chakra") ? Math.max(0f, tag.getFloat("Chakra")) : -1f;
        allyState.load(tag.getCompound("Ally"));
        if (tag.getBoolean("SimCopy")) {
            entityData.set(SIM_COPY, true);
        }
        if (tag.getBoolean("Resident")) {
            resident = true;
            villageRole = tag.getString("VillageRole");
            route.clear();
            for (long point : tag.getLongArray("Route")) {
                route.add(net.minecraft.core.BlockPos.of(point));
            }
            if (tag.contains("Home")) {
                restrictTo(net.minecraft.core.BlockPos.of(tag.getLong("Home")), Math.max(2, tag.getInt("HomeRadius")));
            }
        }
        partedFrom = tag.hasUUID("PartedFrom") ? tag.getUUID("PartedFrom") : null;
        if (tag.hasUUID("Leader")) {
            joinCrew(tag.getUUID("Leader"));
            if (tag.contains("Order")) {
                try {
                    order = com.noirm.ally.Order.valueOf(tag.getString("Order"));
                } catch (IllegalArgumentException ignored) {
                    order = com.noirm.ally.Order.FOLLOW;
                }
            } else if (tag.getBoolean("Waiting")) {
                order = com.noirm.ally.Order.WAIT;
            }
            if (tag.contains("Vitality")) {
                vitality = tag.getFloat("Vitality");
                reserves = tag.getFloat("Reserves");
            }
            if (tag.contains("Durability")) {
                durability = tag.getFloat("Durability");
            }
            net.minecraft.nbt.CompoundTag xpTag = tag.getCompound("StatXp");
            for (var stat : com.noirm.training.TrainingSystem.Stat.values()) {
                setXp(stat, xpTag.getFloat(stat.key()));
            }
            tag.getList("Creations", net.minecraft.nbt.Tag.TAG_COMPOUND).forEach(t ->
                    com.noirm.workshop.WorkshopRegistry.register(com.noirm.workshop.JutsuDesign.load((net.minecraft.nbt.CompoundTag) t)));
            taught.clear();
            tag.getList("Taught", net.minecraft.nbt.Tag.TAG_STRING).forEach(t -> {
                ResourceLocation id = ResourceLocation.tryParse(t.getAsString());
                if (id != null) {
                    taught.add(id);
                }
            });
            if (tag.contains("Respect")) {
                respect = tag.getFloat("Respect");
            }
            try {
                trait = tag.contains("Trait") ? com.noirm.ally.Trait.valueOf(tag.getString("Trait")) : null;
            } catch (IllegalArgumentException ignored) {
                trait = null;
            }
            jutsuXp.clear();
            net.minecraft.nbt.CompoundTag masteryTag = tag.getCompound("JutsuXp");
            for (String key : masteryTag.getAllKeys()) {
                ResourceLocation id = ResourceLocation.tryParse(key);
                if (id != null) {
                    jutsuXp.put(id, masteryTag.getInt(key));
                }
            }
            loadout.clear();
            tag.getList("Loadout", net.minecraft.nbt.Tag.TAG_STRING).forEach(t -> {
                ResourceLocation id = ResourceLocation.tryParse(t.getAsString());
                if (id != null && loadout.size() < LOADOUT_SLOTS) {
                    loadout.add(id);
                }
            });
        }
        String savedClan = tag.getString("Clan");
        ResourceLocation savedStyle = com.noirm.combat.RetiredStyles.current(ResourceLocation.tryParse(tag.getString("Style")));
        loadJutsuSet(tag);
        if (!savedClan.isEmpty() && level().getServer() != null) {
            WorldClans.get(level().getServer()).find(savedClan).ifPresent(clan -> {
                if (tag.contains("Blood")) {
                    joinLineage(com.noirm.clan.Bloodline.load(tag.getCompound("Blood")));
                } else {
                    joinClan(clan);
                }
                if (tag.contains("Sharingan")) {
                    entityData.set(SHARINGAN, tag.getByte("Sharingan"));
                    rebuildJutsu(); // the saved eyes decide the Sharingan genjutsu
                }
            });
        }
        jutsuSettled = true; // loaded ninjas keep what they know
        if (!tag.getString("Style").isEmpty() && savedStyle != null) {
            style = savedStyle;
        }
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PLAYER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PLAYER_DEATH;
    }

    // ---------------------------------------------------------------- tactics and nature lessons (ally/AllyState)

    /** Tactics, the nature being taught and natures learned (see {@code ally/NatureTeaching}). */
    private final com.noirm.ally.AllyState allyState = new com.noirm.ally.AllyState();

    public com.noirm.ally.AllyState allyState() {
        return allyState;
    }

    /** Gains a nature from a teacher (kept across saves and clan re-joins). */
    public void learnNature(Nature nature, float affinity) {
        allyState.learned().merge(nature, affinity, Math::max);
        natures.merge(nature, affinity, Math::max);
    }

    /** Every nature they have, with its affinity. */
    public java.util.Map<Nature, Float> natures() {
        return java.util.Collections.unmodifiableMap(natures);
    }

    // ---------------------------------------------------------------- water walking (chakra/WaterWalking)

    /** Ninjas walk on water, so their crew can follow you over a lake; a beaten ninja sinks. */
    @Override
    public boolean canWaterWalk() {
        return isAlive() && !isPassenger() && !isYielded();
    }

    // ---------------------------------------------------------------- personal jutsu set (jutsu/NpcJutsuSets)

    /** Seeds this ninja's set (0 = not chosen yet: from their UUID). Saved, so the set never changes by itself. */
    private long jutsuSeed;
    /** The jutsu they rolled (without the basics, taught jutsu, and eye/beast techniques), and for which clan. */
    private final List<ResourceLocation> personalJutsu = new ArrayList<>();
    private String personalClan;
    /**
     * Until settled, the set is re-rolled when their stats, role or eyes change (spawners set
     * those right after creating them). Settles after {@link #JUTSU_SETTLE_TICKS}, on recruiting,
     * and on loading.
     */
    private boolean jutsuSettled;
    public static final int JUTSU_SETTLE_TICKS = 40;

    /** Masters and shadow clones don't have a set of their own. */
    protected boolean rollsPersonalJutsu() {
        return true;
    }

    public long jutsuSeed() {
        if (jutsuSeed == 0) {
            jutsuSeed = getUUID().getMostSignificantBits() ^ getUUID().getLeastSignificantBits();
            if (jutsuSeed == 0) {
                jutsuSeed = 1;
            }
        }
        return jutsuSeed;
    }

    /** Sets the seed and re-rolls the set (tests, commands). */
    public void setJutsuSeed(long seed) {
        jutsuSeed = seed == 0 ? 1 : seed;
        personalClan = null;
        if (!clanId.isEmpty()) {
            rebuildJutsu();
        }
    }

    /** The jutsu they rolled for themselves (not the basics, taught ones, or eye/beast techniques). */
    public List<ResourceLocation> personalJutsu() {
        return java.util.Collections.unmodifiableList(personalJutsu);
    }

    public boolean jutsuSettled() {
        return jutsuSettled;
    }

    private void settleJutsuSet() {
        if (!jutsuSettled && tickCount >= JUTSU_SETTLE_TICKS) {
            jutsuSettled = true;
        }
    }

    private void rerollJutsuIfUnsettled() {
        if (!jutsuSettled && !clanId.isEmpty() && rollsPersonalJutsu() && !level().isClientSide()) {
            personalClan = null;
            rebuildJutsu();
        }
    }

    /** What they know = the basics + their set + what they were taught + what their eyes and beast give. */
    private void rebuildJutsu() {
        jutsu.clear();
        if (!rollsPersonalJutsu()) {
            return;
        }
        if (!clanId.equals(personalClan)) {
            personalJutsu.clear();
            personalJutsu.addAll(com.noirm.jutsu.NpcJutsuSets.roll(this, jutsuSeed()));
            personalClan = clanId;
        }
        java.util.function.Consumer<ResourceLocation> add = id -> {
            if (JutsuData.get(id) != null && !jutsu.contains(id)) {
                jutsu.add(id);
            }
        };
        com.noirm.jutsu.NpcJutsuSets.ALWAYS_KNOWN.forEach(add);
        personalJutsu.forEach(add);
        taught.forEach(add);
        if (entityData.get(SHARINGAN) >= 2) {
            add.accept(Sharingan.GENJUTSU); // comes with the eye
        }
        if (tails() > 0) {
            add.accept(BijuSystem.BEAST_BALL); // comes with the beast
        }
        loadout.retainAll(jutsu);
    }

    /** A crew mate's jutsu reached a new mastery level: they may work out the next one by themselves. */
    private void onMasteryLevel(ResourceLocation id, int level) {
        ResourceLocation learned = com.noirm.jutsu.NpcJutsuSets.selfLearn(this, id, level);
        var player = leaderPlayer();
        if (learned != null && player != null) {
            player.sendSystemMessage(Component.translatable("message.noirm.ally.self_learned", getDisplayName(),
                    com.noirm.dojutsu.Sharingan.jutsuName(learned)).withStyle(net.minecraft.ChatFormatting.AQUA));
        }
    }

    private void saveJutsuSet(CompoundTag tag) {
        tag.putLong("JutsuSeed", jutsuSeed());
        if (personalClan != null) {
            net.minecraft.nbt.ListTag set = new net.minecraft.nbt.ListTag();
            personalJutsu.forEach(id -> set.add(net.minecraft.nbt.StringTag.valueOf(id.toString())));
            tag.put("JutsuSet", set);
            tag.putString("JutsuSetClan", personalClan);
        }
    }

    /**
     * Reads the saved set. Ninjas saved before sets existed have none: they roll one now from
     * their UUID and strength; crew mates keep what they were taught plus whatever they had
     * equipped or had practised (mastery XP), so nothing they actually used is lost.
     */
    private void loadJutsuSet(CompoundTag tag) {
        if (tag.contains("JutsuSeed")) {
            jutsuSeed = tag.getLong("JutsuSeed");
        }
        personalJutsu.clear();
        personalClan = null;
        if (tag.contains("JutsuSet")) {
            tag.getList("JutsuSet", net.minecraft.nbt.Tag.TAG_STRING).forEach(t -> {
                ResourceLocation id = ResourceLocation.tryParse(t.getAsString());
                if (id != null) {
                    personalJutsu.add(id);
                }
            });
            personalClan = tag.getString("JutsuSetClan");
        } else if (leader != null) {
            java.util.stream.Stream.concat(jutsuXp.entrySet().stream().filter(e -> e.getValue() > 0).map(java.util.Map.Entry::getKey),
                            loadout.stream())
                    .filter(id -> JutsuData.get(id) != null && !taught.contains(id))
                    .distinct()
                    .sorted(java.util.Comparator.comparing(ResourceLocation::toString))
                    .forEach(taught::add);
        }
    }
}
