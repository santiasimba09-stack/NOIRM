package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.SparringNinja;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Who has died in this world, as they were: ninja, villagers, tamed animals and whoever had a name. The Outer path brings them back
 * ({@link RinneReturn}), and makes six of those you beat your own ({@link RinneSix}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class WheelDead extends SavedData {
    private static final String NAME = "noirm_wheel_dead";
    /** So many are remembered; the oldest nobody has beaten go first. */
    public static final int REMEMBERED = 200;
    /** In a body's own data: it isn't somebody (one of the six, a shadow), so nobody is lost with it. */
    public static final String NOBODY = "noirm_nobody";

    /** In a body's page: how dangerous they were ({@link com.noirm.bounty.NinjaClass#code}), and the name of their clan. */
    public static final String CLASS = "WheelClass", CLAN = "WheelClan";

    /** One of them. {@code by}: the player who beat them, or null. {@code worth}: how good they were. */
    public record Dead(UUID id, ResourceLocation type, String name, ResourceLocation level, Vec3 at, long when, UUID by, float worth, CompoundTag body) {
        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("Id", id);
            tag.putString("Type", type.toString());
            tag.putString("Name", name);
            tag.putString("Level", level.toString());
            tag.putDouble("X", at.x);
            tag.putDouble("Y", at.y);
            tag.putDouble("Z", at.z);
            tag.putLong("When", when);
            if (by != null) {
                tag.putUUID("By", by);
            }
            tag.putFloat("Worth", worth);
            tag.put("Body", body);
            return tag;
        }

        static Dead load(CompoundTag tag) {
            return new Dead(tag.getUUID("Id"), new ResourceLocation(tag.getString("Type")), tag.getString("Name"), new ResourceLocation(tag.getString("Level")),
                    new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z")), tag.getLong("When"), tag.hasUUID("By") ? tag.getUUID("By") : null, tag.getFloat("Worth"), tag.getCompound("Body"));
        }

        public boolean ninja() {
            return type.equals(BuiltInRegistries.ENTITY_TYPE.getKey(com.noirm.registry.NoirmEntities.SPARRING_NINJA.get())) || legend();
        }

        /** One of the great teachers: they come back in their own time, so nobody has to wake them; but whoever beat them may make a path of them. */
        public boolean legend() {
            return type.equals(BuiltInRegistries.ENTITY_TYPE.getKey(com.noirm.registry.NoirmEntities.MASTER.get()));
        }

        /** They stand again, whole and themselves, at {@code to}. Not yet in the world: {@code level.addFreshEntity} them. Null: their kind is gone. */
        public LivingEntity rise(ServerLevel level, Vec3 to, float yaw) {
            EntityType<?> kind = legend() ? com.noirm.registry.NoirmEntities.SPARRING_NINJA.get() : BuiltInRegistries.ENTITY_TYPE.getOptional(type).orElse(null);
            Entity made = kind == null ? null : kind.create(level);
            if (!(made instanceof LivingEntity living)) {
                return null;
            }
            living.load(body.copy());
            living.moveTo(to.x, to.y, to.z, yaw, 0f);
            living.setYBodyRot(yaw);
            living.setYHeadRot(yaw);
            living.setDeltaMovement(Vec3.ZERO);
            living.deathTime = 0;
            living.hurtTime = 0;
            living.fallDistance = 0;
            living.clearFire();
            living.setHealth(living.getMaxHealth());
            return living;
        }
    }

    private final List<Dead> dead = new ArrayList<>();

    private static WheelDead load(CompoundTag tag) {
        WheelDead all = new WheelDead();
        for (Tag one : tag.getList("Dead", Tag.TAG_COMPOUND)) {
            all.dead.add(Dead.load((CompoundTag) one));
        }
        return all;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        dead.forEach(one -> list.add(one.save()));
        tag.put("Dead", list);
        return tag;
    }

    public static WheelDead of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(WheelDead::load, WheelDead::new, NAME);
    }

    // ---------------------------------------------------------------- remembering

    /** Is {@code body} somebody, whose death is a loss? */
    static boolean somebody(LivingEntity body) {
        if (body instanceof Player || body instanceof Kin.Called || body.getPersistentData().getBoolean(NOBODY) || body.getTags().contains(com.noirm.orochimaru.EdoTensei.TAG)) {
            return false;
        }
        if (body instanceof SparringNinja ninja) {
            return ninja.getClass() == SparringNinja.class && !(ninja instanceof MasterNinja) && !ninja.isSimCopy();
        }
        return body instanceof AbstractVillager || pet(body) || body.hasCustomName() && !(body instanceof net.minecraft.world.entity.decoration.ArmorStand);
    }

    /** An animal that is somebody's: one that follows them, or one they ride. */
    static boolean pet(LivingEntity body) {
        return body instanceof TamableAnimal pet && pet.isTame() || body instanceof net.minecraft.world.entity.animal.horse.AbstractHorse horse && horse.isTamed()
                || body instanceof net.minecraft.world.entity.Saddleable ridden && ridden.isSaddled() || body instanceof net.minecraft.world.entity.OwnableEntity owned && owned.getOwnerUUID() != null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void died(LivingDeathEvent event) {
        if (event.getEntity().level() instanceof ServerLevel level && somebody(event.getEntity())) {
            Entity by = event.getSource().getEntity();
            UUID player = by instanceof Player ? by.getUUID() : by == null ? null : beaten(level, by);
            of(level.getServer()).remember(level, event.getEntity(), player);
            story(level, event.getEntity(), player);
        } else if (event.getEntity().level() instanceof ServerLevel level && event.getEntity() instanceof MasterNinja master && !master.isSimCopy() && event.getSource().getEntity() != null) {
            UUID player = event.getSource().getEntity() instanceof Player ? event.getSource().getEntity().getUUID() : beaten(level, event.getSource().getEntity());
            if (player != null) { // they come back by themselves: this is only for the six
                of(level.getServer()).remember(level, master, player);
            }
        }
    }

    /** Whose life it was part of: the pictures of the wheel know ({@link Rinnegan#dream}). */
    private static void story(ServerLevel level, LivingEntity dead, UUID by) {
        if (!(dead instanceof SparringNinja ninja)) {
            return;
        }
        var list = level.getServer().getPlayerList();
        var killer = by == null ? null : list.getPlayer(by);
        var leader = ninja.leaderId() == null ? null : list.getPlayer(ninja.leaderId());
        if (killer != null && killer != leader) {
            com.noirm.player.ShinobiCapability.get(killer).ifPresent(d -> d.eyes().rinne().died(ninja.getName().getString(), false));
        }
        if (leader != null) {
            com.noirm.player.ShinobiCapability.get(leader).ifPresent(d -> d.eyes().rinne().died(ninja.getName().getString(), true));
        }
    }

    /** What your crew, your animals and your bodies beat, you have beaten. */
    private static UUID beaten(ServerLevel level, Entity by) {
        UUID head = Kin.head(by);
        return level.getServer().getPlayerList().getPlayer(head) != null ? head : null;
    }

    /** {@code body} as it is now, as somebody who could stand again. */
    public static Dead page(ServerLevel level, LivingEntity body, UUID by) {
        CompoundTag tag = new CompoundTag();
        body.saveWithoutId(tag);
        for (String gone : new String[] {"DeathTime", "HurtTime", "Fire", "Motion", "FallDistance", "ActiveEffects", "UUID", "Passengers", "Leash",
                "SaddleItem", "ArmorItem", "DecorItem", "Items", "ChestedHorse", "Saddle"}) { // (what a horse wore lies where it fell)
            tag.remove(gone);
        }
        tag.putFloat("Health", body.getMaxHealth());
        tag.putInt(CLASS, com.noirm.bounty.NinjaClass.code(body)); // for whoever looks them up later
        if (body instanceof SparringNinja ninja && ninja.clanId() != null && !ninja.clanId().isEmpty()) {
            tag.putString(CLAN, com.noirm.clan.Bloodlines.clanName(level.getServer(), ninja.clanId()).getString());
        }
        float worth = body instanceof SparringNinja ninja ? ninja.stat(com.noirm.training.TrainingSystem.Stat.TAIJUTSU) + ninja.stat(com.noirm.training.TrainingSystem.Stat.SPEED) + ninja.getMaxHealth() * 0.3f : 0f;
        return new Dead(UUID.randomUUID(), BuiltInRegistries.ENTITY_TYPE.getKey(body.getType()), body.getName().getString(), level.dimension().location(), body.position(),
                level.getGameTime(), by, worth, tag);
    }

    public Dead remember(ServerLevel level, LivingEntity body, UUID by) {
        Dead one = page(level, body, by);
        dead.add(one);
        if (dead.size() > REMEMBERED) {
            dead.stream().filter(d -> d.by == null).findFirst().or(() -> dead.stream().min(Comparator.comparingDouble(Dead::worth))).ifPresent(dead::remove);
        }
        setDirty();
        return one;
    }

    // ---------------------------------------------------------------- asking

    /** The ninja {@code player} has beaten, the best first. */
    public List<Dead> beaten(UUID player) {
        return dead.stream().filter(d -> d.ninja() && player.equals(d.by)).sorted(Comparator.comparingDouble(Dead::worth).reversed()).toList();
    }

    /** Everybody who fell within {@code far} of {@code at}, the nearest first. */
    public List<Dead> near(ServerLevel level, Vec3 at, double far) {
        return dead.stream().filter(d -> !d.legend() && d.level.equals(level.dimension().location()) && d.at.distanceTo(at) <= far).sorted(Comparator.comparingDouble(d -> d.at.distanceToSqr(at))).toList();
    }

    public Dead find(UUID id) {
        return dead.stream().filter(d -> d.id.equals(id)).findFirst().orElse(null);
    }

    /** They are not dead any more. */
    public void forget(UUID id) {
        for (Iterator<Dead> it = dead.iterator(); it.hasNext(); ) {
            if (it.next().id.equals(id)) {
                it.remove();
                setDirty();
            }
        }
    }

    public int size() {
        return dead.size();
    }
}
