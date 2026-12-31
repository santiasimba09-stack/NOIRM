package com.noirm.workout;

import com.noirm.combat.CombatEffects;
import com.noirm.registry.NoirmEntities;
import com.noirm.registry.NoirmItems;
import com.noirm.world.ground.Craters;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/**
 * Something heavy that stands in the world: a stone out of the ground, a log, a bar with stone discs. Its kilos are painted on. You train with it, carry it on the
 * shoulder, throw it, and add to it. While somebody has it in their hands it is drawn on them ({@code client/workout/LoadLayer}) and only follows here.
 */
public class LiftEntity extends Entity {
    private static final EntityDataAccessor<String> KIND = SynchedEntityData.defineId(LiftEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> KILOS = SynchedEntityData.defineId(LiftEntity.class, EntityDataSerializers.FLOAT);
    /** Whose hands it is in (an entity's id), or -1. */
    private static final EntityDataAccessor<Integer> HOLDER = SynchedEntityData.defineId(LiftEntity.class, EntityDataSerializers.INT);
    /** A rough stone nobody touched for this long crumbles again. */
    public static final int CRUMBLES = 24000 * 3;

    private boolean carried;
    private UUID thrower;
    private int flying, untouched;
    private double fell;
    private double carriedFrom;
    private Vec3 lastCarried;
    /** Where it belongs (a training ground's stones): nobody takes it away, and it comes back. */
    private BlockPos home;
    private int away;

    public LiftEntity(EntityType<? extends LiftEntity> type, Level level) {
        super(type, level);
        blocksBuilding = true;
    }

    public static LiftEntity make(Level level, Lift kind, float kilos, Vec3 at, float yaw) {
        LiftEntity e = new LiftEntity(NoirmEntities.LIFT.get(), level);
        e.entityData.set(KIND, kind.id());
        e.setKilos(kilos);
        e.moveTo(at.x, at.y, at.z, yaw, 0f);
        return e;
    }

    /** It belongs where it lies now. */
    public LiftEntity stays() {
        home = blockPosition();
        return this;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(KIND, "stone");
        entityData.define(KILOS, 40f);
        entityData.define(HOLDER, -1);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (KIND.equals(key) || KILOS.equals(key)) {
            refreshDimensions();
        }
    }

    public Lift lift() {
        Lift l = Lift.get(entityData.get(KIND));
        return l == null ? Lift.get("stone") : l;
    }

    public float kilos() {
        return entityData.get(KILOS);
    }

    public void setKilos(float kilos) {
        entityData.set(KILOS, Float.isFinite(kilos) ? Mth.clamp(kilos, 1f, 1_000_000f) : 40f);
        refreshDimensions();
    }

    public int holder() {
        return entityData.get(HOLDER);
    }

    /** Rough stones and trunks out of the land, not made by anybody. */
    public boolean rough() {
        String k = lift().id();
        return k.equals("field_stone") || k.equals("boulder") || k.equals("log");
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        Lift l = lift();
        float s = l.size(kilos()) / 16f;
        return EntityDimensions.scalable(Mth.clamp(Math.max(l.front() * 2f, l.wide() * 0.6f) * s, 0.45f, 7f), Mth.clamp((l.up() + l.down()) * s, 0.3f, 7f));
    }

    // ------------------------------------------------------------ who has it

    /** Free for {@code player} to take? */
    public boolean free(Player player) {
        return holder() < 0 || holder() == player.getId();
    }

    void takenBy(LivingEntity who) {
        entityData.set(HOLDER, who.getId());
        carried = false;
        flying = 0;
        untouched = 0;
    }

    /** What {@code player} carries, or null. */
    public static LiftEntity carried(Player player) {
        for (LiftEntity e : player.level().getEntitiesOfClass(LiftEntity.class, player.getBoundingBox().inflate(4))) {
            if (e.holder() == player.getId() && (e.carried || player.level().isClientSide())) {
                return e;
            }
        }
        return null;
    }

    /** Up on the shoulder, if they are strong enough: as much as four fifths of what they could pull off the ground once. */
    public boolean carry(ServerPlayer player) {
        Exercise carry = Exercise.get("carry");
        Workouts.end(player, false);
        if (kilos() > Load.most(player, carry)) {
            Workouts.tooHeavy(player, this);
            return false;
        }
        takenBy(player);
        carried = true;
        lastCarried = player.position();
        carriedFrom = 0;
        GymPackets.showNear(player, new GymPackets.Show(player.getId(), carry.id(), lift().id(), kilos()));
        level().playSound(null, blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.PLAYERS, 0.8f, 0.6f);
        Weights.apply(player);
        return true;
    }

    /** Out of their hands; {@code dropped} from high up, else set down. */
    public void letGo(LivingEntity who, boolean dropped) {
        boolean was = carried;
        entityData.set(HOLDER, -1);
        carried = false;
        untouched = 0;
        Vec3 way = Vec3.directionFromRotation(0, who.getYRot()).scale(0.75 + getBbWidth() * 0.5);
        Vec3 to = who.position().add(way).add(0, dropped ? 1.2 : 0.1, 0);
        if (!level().noCollision(this, getDimensions(Pose.STANDING).makeBoundingBox(to))) {
            to = who.position().add(0, dropped ? 1.2 : 0.1, 0);
        }
        moveTo(to.x, to.y, to.z, who.getYRot(), 0f);
        setDeltaMovement(Vec3.ZERO);
        if (was) {
            GymPackets.showNear(who, new GymPackets.Show(who.getId(), "", "", 0f));
            if (who instanceof Player p) {
                Weights.apply(p);
            }
        }
    }

    /** Thrown where they look: fast when it is light for them. */
    public void hurl(ServerPlayer player) {
        float most = Load.most(player, Exercise.get("press")), light = Mth.clamp(1f - kilos() / Math.max(1f, most * 1.6f), 0f, 1f);
        letGo(player, true);
        double speed = 0.45 + 1.75 * light;
        Vec3 look = player.getLookAngle();
        Vec3 from = player.getEyePosition().add(look.scale(0.6 + getBbWidth() * 0.5));
        if (level().noCollision(this, getDimensions(Pose.STANDING).makeBoundingBox(from))) {
            moveTo(from.x, from.y, from.z, player.getYRot(), 0f);
        }
        setDeltaMovement(look.scale(speed).add(0, 0.12, 0));
        hasImpulse = true;
        thrower = player.getUUID();
        flying = 1;
        CombatEffects.play(player, com.noirm.Noirm.id("gym_hurl"), 14);
        level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.9f, 0.6f);
        Body body = Body.of(player);
        if (body != null) {
            float heavy = Mth.clamp(kilos() / Math.max(1f, most), 0f, 1f);
            Gains.work(player, "strength", 1.5f + 5f * heavy);
            Gains.work(player, "throwing", 1f + 2f * heavy);
            Gains.work(player, "arms", 2f + 4f * heavy);
            if (body.best("thrown", kilos())) {
                Journal.record(player, "thrown", kilos());
            }
        }
    }

    // ------------------------------------------------------------ every tick

    @Override
    public void tick() {
        super.tick();
        if (tickCount == 20 && getTags().contains(WildPlaces.NAMED)) {
            WildPlaces.nameIt(this);
        }
        if (holder() >= 0) {
            held();
            return;
        }
        if (!isNoGravity()) {
            setDeltaMovement(getDeltaMovement().add(0, -0.06, 0));
        }
        Vec3 motion = getDeltaMovement();
        if (motion.y < 0) {
            fell -= motion.y;
        }
        double hard = motion.length();
        if (!level().isClientSide() && flying > 0 && hard > 0.25) {
            strikes(motion, (float) hard);
        }
        move(MoverType.SELF, motion);
        if (onGround() || horizontalCollision) {
            if (!level().isClientSide() && (hard > 0.35 || fell > 0.8)) {
                lands((float) Math.max(hard, Math.min(2.2, Math.sqrt(fell) * 0.45)));
            }
            fell = 0;
            flying = onGround() ? 0 : flying;
            setDeltaMovement(getDeltaMovement().multiply(onGround() ? 0.35 : 0.8, 0.0, onGround() ? 0.35 : 0.8));
        } else {
            double drag = isInWater() ? 0.8 : 0.99;
            setDeltaMovement(getDeltaMovement().scale(drag));
        }
        if (!level().isClientSide()) {
            if (flying > 0 && ++flying > 200) {
                flying = 0;
            }
            if (home != null && home.distManhattan(blockPosition()) > 2) {
                if (++away > 1200) { // somebody brings it back
                    away = 0;
                    moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, getYRot(), 0f);
                }
            } else {
                away = 0;
            }
            if (lift().id().equals("field_stone") && ++untouched > CRUMBLES) {
                crumble();
            }
        }
    }

    private void held() {
        if (level().isClientSide()) {
            if (level().getEntity(holder()) instanceof LivingEntity who) {
                setPos(who.getX(), who.getY() + 0.9, who.getZ());
            }
            return;
        }
        Entity who = level().getEntity(holder());
        boolean stays = who instanceof LivingEntity living && living.isAlive() && who.distanceToSqr(this) < 256
                && (carried || !(who instanceof Player p) || Workouts.of(p) != null && Workouts.of(p).thing == getId());
        if (!stays) {
            if (who instanceof LivingEntity living) {
                letGo(living, true);
            } else {
                entityData.set(HOLDER, -1);
                carried = false;
            }
            return;
        }
        setPos(who.getX(), who.getY() + 0.9, who.getZ());
        setDeltaMovement(Vec3.ZERO);
        fell = 0;
        if (carried && who instanceof ServerPlayer player) {
            if (player.isPassenger() || player.isSleeping() || com.noirm.downed.Downed.isDowned(player)) {
                letGo(player, true);
                return;
            }
            double way = player.position().subtract(lastCarried).horizontalDistance();
            lastCarried = player.position();
            if (way < 1.2 && player.onGround()) {
                carriedFrom += way;
            }
            if (carriedFrom >= 8) { // eight steps with it: work
                carriedFrom = 0;
                Exercise carry = Exercise.get("carry");
                float heavy = Mth.clamp(kilos() / Math.max(1f, Load.most(player, carry)), 0f, 1f);
                for (var part : carry.parts().entrySet()) {
                    Gains.work(player, part.getKey().key(), 3f * part.getValue() * (0.2f + heavy));
                }
                Gains.work(player, "strength", 2f * (0.1f + heavy * heavy));
                player.causeFoodExhaustion(0.15f * heavy);
            }
        }
    }

    private static float force(float kilos, float speed) {
        return 5f * (float) Math.sqrt(kilos / 30f) * speed;
    }

    /** In the air: whoever is in the way. */
    private void strikes(Vec3 motion, float speed) {
        List<LivingEntity> hit = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().expandTowards(motion).inflate(0.15),
                e -> e.isAlive() && !(e.getUUID().equals(thrower) && flying < 12) && !e.isSpectator());
        Entity by = thrower == null ? null : ((ServerLevel) level()).getEntity(thrower);
        for (LivingEntity e : hit) {
            if (e.hurt(damageSources().thrown(this, by), force(kilos(), speed))) {
                e.setDeltaMovement(e.getDeltaMovement().add(motion.normalize().scale(Math.min(1.6, 0.25 * Math.cbrt(kilos()) * 0.6))).add(0, 0.15, 0));
                e.hurtMarked = true;
                setDeltaMovement(getDeltaMovement().scale(kilos() > 400 ? 0.8 : 0.35));
            }
        }
    }

    /** It comes down: heard, felt, and seen in the ground when it is really heavy. */
    void lands(float speed) {
        ServerLevel level = (ServerLevel) level();
        BlockState ground = level.getBlockState(getOnPos());
        float big = (float) Math.cbrt(kilos() / 100f);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, Mth.clamp(0.18f * big * speed, 0.05f, 0.8f), Mth.clamp(0.75f / big, 0.35f, 0.9f));
        level.playSound(null, getX(), getY(), getZ(), ground.getSoundType().getBreakSound(), SoundSource.BLOCKS, Mth.clamp(0.7f * big, 0.4f, 2f), 0.6f);
        if (!ground.isAir()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX(), getY() + 0.1, getZ(), Mth.clamp((int) (10 * big * speed), 4, 60), getBbWidth() * 0.4, 0.05,
                    getBbWidth() * 0.4, 0.15);
        }
        if (kilos() > 250f && speed > 0.45f) {
            com.noirm.vfx.Vfx.quake(level, position(), Mth.clamp(0.12f * big * speed, 0.05f, 0.8f), 10 + 5 * big);
            if (kilos() * speed > 700f) {
                Craters.dig(level, position().add(0, -0.3, 0), Mth.clamp(0.7f * big * speed, 0.9f, 5f), 1f + 0.4f * big, Craters.Kind.SLAM);
            }
        }
        if (flying == 0 && speed > 0.5f) { // dropped on somebody
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.1, 0.3, 0.1), LivingEntity::isAlive)) {
                if (e.getY() < getY()) {
                    e.hurt(damageSources().fallingBlock(this), force(kilos(), speed) * 0.7f);
                }
            }
        }
    }

    private void crumble() {
        if (level() instanceof ServerLevel level) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()), getX(), getY() + getBbHeight() / 2, getZ(),
                    30, getBbWidth() * 0.3, getBbHeight() * 0.3, getBbWidth() * 0.3, 0.1);
            level.playSound(null, blockPosition(), SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1f, 0.6f);
        }
        discard();
    }

    // ------------------------------------------------------------ hands on it

    /** More on it: stones and iron from the hand (kilos each), or 0 when this can't be added. */
    static float adds(ItemStack stack) {
        return stack.is(Items.IRON_INGOT) ? 5f : stack.is(Items.IRON_BLOCK) ? 45f : stack.is(Items.COBBLESTONE) || stack.is(Items.STONE) ? 10f
                : stack.is(Items.GOLD_INGOT) ? 12f : stack.is(Items.GOLD_BLOCK) ? 110f : stack.is(Items.NETHERITE_INGOT) ? 250f : 0f;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !free(player)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        float more = rough() ? 0f : adds(held);
        if (more > 0f) {
            if (!level().isClientSide()) {
                setKilos(kilos() + more);
                if (!player.getAbilities().instabuild) {
                    held.shrink(1);
                }
                untouched = 0;
                level().playSound(null, blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1f, 0.7f);
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.noirm.gym.now_weighs", kilos(kilos())), true);
            }
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        if (level().isClientSide()) {
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT, () -> () -> com.noirm.client.workout.GymClient.touched(this));
        }
        return InteractionResult.sidedSuccess(level().isClientSide());
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide() || isRemoved() || isInvulnerableTo(source)) {
            return false;
        }
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            discard();
            return true;
        }
        if (source.getEntity() instanceof Player player && player.isShiftKeyDown() && !rough() && holder() < 0) {
            if (home != null && !player.getAbilities().instabuild) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.noirm.gym.not_yours"), true);
                return false;
            }
            spawnAtLocation(LiftItem.of(lift(), kilos()));
            level().playSound(null, blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 1f, 0.8f);
            discard();
            return true;
        }
        if (rough() && holder() < 0 && amount > 6f && amount > Math.cbrt(kilos()) * 3f) { // a great blow breaks a stone
            crumble();
            return true;
        }
        return false;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved() && holder() < 0;
    }

    @Override
    public boolean canBeCollidedWith() {
        return holder() < 0 && flying == 0 && getBbHeight() > 0.7f && isAlive();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canCollideWith(Entity other) {
        return false;
    }

    @Override
    public ItemStack getPickResult() {
        return rough() ? ItemStack.EMPTY : LiftItem.of(lift(), kilos());
    }

    /** "85 kg", "1.4 t". */
    public static String kilos(float kilos) {
        return kilos >= 1000f ? String.format(java.util.Locale.ROOT, kilos >= 10000f ? "%.0f t" : "%.1f t", kilos / 1000f) : Math.round(kilos) + " kg";
    }

    // ------------------------------------------------------------ saving

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (Lift.get(tag.getString("Lift")) != null) {
            entityData.set(KIND, tag.getString("Lift"));
        }
        setKilos(tag.contains("Kilos") ? tag.getFloat("Kilos") : 40f);
        untouched = tag.getInt("Untouched");
        home = tag.contains("Home") ? BlockPos.of(tag.getLong("Home")) : null;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("Lift", entityData.get(KIND));
        tag.putFloat("Kilos", kilos());
        tag.putInt("Untouched", untouched);
        if (home != null) {
            tag.putLong("Home", home.asLong());
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
