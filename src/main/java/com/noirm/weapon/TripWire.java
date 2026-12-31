package com.noirm.weapon;

import com.noirm.combat.CombatSystem;
import com.noirm.sound.NoirmSounds;
import com.noirm.training.Skills;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * A wire strung between two points: click one block with the reel, then another. Bare, it trips whoever runs into it; use a bell, spikes or an
 * explosive tag on it and that is what they set off. Its own maker, their crew and anyone who creeps over it slowly are safe.
 */
public class TripWire extends Entity {
    public enum Kind implements StringRepresentable {
        WIRE, BELL, SPIKES, TAG;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final double LONGEST = 9;
    public static final float SPIKE_DAMAGE = 8f, TRIP_DAMAGE = 1f;
    /** Perception from which a ninja sees it in time and steps over. */
    public static final float SEEN_AT = 45f;
    private static final String FIRST = "NoirmWireFirst";
    private static final EntityDataAccessor<net.minecraft.core.BlockPos> CELL = SynchedEntityData.defineId(TripWire.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(TripWire.class, EntityDataSerializers.INT);

    private UUID owner;
    private int again;

    public TripWire(EntityType<? extends TripWire> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** First click: remembers the point on the reel. Second: the wire is there. */
    static void string(ServerLevel level, Player player, ItemStack reel, Vec3 at) {
        CompoundTag tag = reel.getOrCreateTag();
        if (tag.contains(FIRST)) {
            CompoundTag first = tag.getCompound(FIRST);
            Vec3 from = new Vec3(first.getDouble("x"), first.getDouble("y"), first.getDouble("z"));
            tag.remove(FIRST);
            if (from.distanceTo(at) <= LONGEST && from.distanceTo(at) > 0.8) {
                place(level, player, from, at, Kind.WIRE);
                level.playSound(null, at.x, at.y, at.z, NoirmSounds.WEAPON_SWING_CHAIN.get(), SoundSource.PLAYERS, 0.4f, 1.9f);
                if (!player.getAbilities().instabuild) {
                    reel.shrink(1);
                }
                return;
            }
            player.displayClientMessage(Component.translatable("message.noirm.wire.far").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        CompoundTag first = new CompoundTag();
        first.putDouble("x", at.x);
        first.putDouble("y", at.y);
        first.putDouble("z", at.z);
        tag.put(FIRST, first);
        player.displayClientMessage(Component.translatable("message.noirm.wire.first").withStyle(ChatFormatting.GRAY), true);
    }

    public static TripWire place(ServerLevel level, LivingEntity owner, Vec3 from, Vec3 to, Kind kind) {
        TripWire wire = new TripWire(WardrobeArms.TRIP_WIRE.get(), level);
        wire.setPos(from);
        wire.owner = owner == null ? null : owner.getUUID();
        Vec3 span = to.subtract(from).scale(256);
        wire.entityData.set(CELL, net.minecraft.core.BlockPos.containing(span.x, span.y, span.z)); // the other end, in 1/256 of a block from here
        wire.entityData.set(KIND, kind.ordinal());
        wire.refresh();
        level.addFreshEntity(wire);
        return wire;
    }

    public Vec3 span() {
        net.minecraft.core.BlockPos p = entityData.get(CELL);
        return new Vec3(p.getX() / 256.0, p.getY() / 256.0, p.getZ() / 256.0);
    }

    public Kind kind() {
        return Kind.values()[Math.floorMod(entityData.get(KIND), Kind.values().length)];
    }

    private void refresh() {
        setBoundingBox(makeBoundingBox());
    }

    @Override
    protected AABB makeBoundingBox() {
        return entityData == null || !entityData.hasItem(CELL) ? super.makeBoundingBox() : new AABB(position(), position().add(span())).inflate(0.12);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (CELL.equals(key)) {
            refresh();
        }
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || --again > 0) {
            return;
        }
        Vec3 a = position(), b = a.add(span());
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.4), this::catches)) {
            if (e.getBoundingBox().inflate(0.05).clip(a, b).isPresent()) {
                spring(level, e);
                return;
            }
        }
    }

    private boolean catches(LivingEntity e) {
        if (!e.isAlive() || e.isSpectator() || e.isShiftKeyDown() || e.getUUID().equals(owner) || e.getDeltaMovement().horizontalDistanceSqr() < 0.0016) {
            return false;
        }
        LivingEntity mine = owner == null ? null : owner();
        if (mine != null && com.noirm.ally.Crew.sameSide(mine, e)) {
            return false;
        }
        return !(e instanceof com.noirm.entity.SparringNinja) || Skills.of(e, Skills.Skill.PERCEPTION) < SEEN_AT || e.getRandom().nextInt(4) == 0;
    }

    private LivingEntity owner() {
        return owner != null && level() instanceof ServerLevel level && level.getEntity(owner) instanceof LivingEntity living ? living : null;
    }

    /** {@code e} ran into it. */
    public void spring(ServerLevel level, LivingEntity e) {
        LivingEntity mine = owner();
        // technique: a trap, hurting through techniqueHurt below
        DamageSource source = mine instanceof Player p ? level.damageSources().playerAttack(p) : level.damageSources().generic();
        switch (kind()) {
            case WIRE -> {
                Vec3 on = e.getDeltaMovement();
                CombatSystem.stun(e, 24);
                e.setDeltaMovement(on.x * 1.4, 0.22, on.z * 1.4);
                e.hurtMarked = true;
                CombatSystem.techniqueHurt(e, source, TRIP_DAMAGE);
                level.playSound(null, e.getX(), e.getY(), e.getZ(), NoirmSounds.BODY_THUD.get(), SoundSource.PLAYERS, 0.8f, 1f);
                discard();
            }
            case BELL -> {
                again = 60; // a bell stays where it hangs
                level.playSound(null, e.getX(), e.getY(), e.getZ(), NoirmSounds.WEAPON_BELL.get(), SoundSource.PLAYERS, 2.5f, 1f);
                level.gameEvent(e, GameEvent.BLOCK_CHANGE, e.position());
                e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0, false, false));
                if (mine instanceof ServerPlayer player) {
                    player.playNotifySound(NoirmSounds.WEAPON_BELL.get(), SoundSource.PLAYERS, 0.8f, 1f);
                    player.displayClientMessage(Component.translatable("message.noirm.wire.bell", e.getDisplayName(), (int) player.distanceTo(e)).withStyle(ChatFormatting.GOLD), true);
                }
            }
            case SPIKES -> {
                CombatSystem.techniqueHurt(e, source, SPIKE_DAMAGE);
                CombatSystem.stun(e, 16);
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1, false, false));
                level.sendParticles(ParticleTypes.CRIT, e.getX(), e.getY() + 0.3, e.getZ(), 14, 0.3, 0.2, 0.3, 0.1);
                level.playSound(null, e.getX(), e.getY(), e.getZ(), NoirmSounds.WEAPON_STAB.get(), SoundSource.PLAYERS, 1f, 0.9f);
                discard();
            }
            case TAG -> {
                Vec3 mid = position().add(span().scale(0.5));
                level.explode(this, level.damageSources().explosion(this, mine), null, mid.x, mid.y, mid.z, ThrowStats.TAG_BLAST, false, Level.ExplosionInteraction.NONE);
                discard();
            }
        }
    }

    /** A bell, spikes or a tag hung on it; empty hands take it down again. */
    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        Kind hang = held.is(WardrobeArms.BELL_TRAP.get()) ? Kind.BELL : held.is(WardrobeArms.SPIKE_TRAP.get()) ? Kind.SPIKES : held.is(NinjaWeapons.EXPLOSIVE_TAG.get()) ? Kind.TAG : null;
        if (hang != null && kind() == Kind.WIRE) {
            if (!level().isClientSide()) {
                entityData.set(KIND, hang.ordinal());
                level().playSound(null, getX(), getY(), getZ(), hang == Kind.BELL ? NoirmSounds.WEAPON_BELL.get() : NoirmSounds.WEAPON_SHEATHE.get(), SoundSource.PLAYERS, 0.4f, 1.3f);
                if (!player.getAbilities().instabuild) {
                    held.shrink(1);
                }
            }
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        if (held.isEmpty() && hand == InteractionHand.MAIN_HAND) {
            if (!level().isClientSide()) {
                give(player, new ItemStack(WardrobeArms.NINJA_WIRE.get()));
                switch (kind()) {
                    case BELL -> give(player, new ItemStack(WardrobeArms.BELL_TRAP.get()));
                    case SPIKES -> give(player, new ItemStack(WardrobeArms.SPIKE_TRAP.get()));
                    case TAG -> give(player, new ItemStack(NinjaWeapons.EXPLOSIVE_TAG.get()));
                    default -> { }
                }
                discard();
            }
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        return InteractionResult.PASS;
    }

    private static void give(Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(CELL, net.minecraft.core.BlockPos.ZERO);
        entityData.define(KIND, 0);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(CELL, new net.minecraft.core.BlockPos(tag.getInt("SpanX"), tag.getInt("SpanY"), tag.getInt("SpanZ")));
        entityData.set(KIND, tag.getInt("Kind"));
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        refresh();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        net.minecraft.core.BlockPos p = entityData.get(CELL);
        tag.putInt("SpanX", p.getX());
        tag.putInt("SpanY", p.getY());
        tag.putInt("SpanZ", p.getZ());
        tag.putInt("Kind", entityData.get(KIND));
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getAddEntityPacket() {
        return net.minecraftforge.network.NetworkHooks.getEntitySpawningPacket(this);
    }
}
