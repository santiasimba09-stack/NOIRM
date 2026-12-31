package com.noirm.workout;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Up a trunk without hands, the oldest lesson in chakra: too little and the feet slip, too much and the bark breaks. The client plays it
 * ({@code client/workout/TreeRunPlay}); here is how high they really got, the kunai they leave in the bark at that height (it stays, and the next try
 * is against it) and a soft landing.
 */
public final class TreeRun {
    /** On the marks and their numbers. */
    private static final String MARK = "noirm_tree_mark";

    private static final class Up {
        double from, top;
        float facing;
        long at;
    }

    private static final Map<Player, Up> RUNS = com.noirm.data.BodyMaps.weak();
    /** Who comes down softly until they stand. */
    private static final Map<Player, Boolean> SOFT = com.noirm.data.BodyMaps.weak();

    private TreeRun() {}

    /** A trunk right before them: the way to it, or NaN. */
    public static float trunk(Player player) {
        float wall = Workouts.wall(player);
        return !Float.isNaN(wall) && player.level().getBlockState(player.blockPosition().relative(player.getDirection())).is(BlockTags.LOGS) ? wall : Float.NaN;
    }

    static void begin(ServerPlayer player) {
        float facing = trunk(player);
        if (Float.isNaN(facing) || Body.of(player) == null) {
            player.displayClientMessage(Component.translatable("message.noirm.gym.not_now"), true);
            return;
        }
        Workouts.end(player, false);
        Running.end(player);
        Up up = new Up();
        up.from = up.top = player.getY();
        for (int k = 0; k < 6 && player.level().getBlockState(BlockPos.containing(player.getX(), up.from - 0.1, player.getZ())).getCollisionShape(player.level(), BlockPos.containing(player.getX(), up.from - 0.1, player.getZ())).isEmpty(); k++) {
            up.from = Math.ceil(up.from) - 1; // they were off the ground already when the word came
        }
        up.facing = facing;
        up.at = player.level().getGameTime();
        RUNS.put(player, up);
        GymPackets.showNear(player, new GymPackets.Show(player.getId(), "tree_run", "", 0f, facing, 1f / 10f));
    }

    static void tick(ServerPlayer player) {
        Up up = RUNS.get(player);
        if (up != null) {
            up.top = Math.max(up.top, player.getY());
            player.fallDistance = 0;
            long t = player.level().getGameTime() - up.at;
            if (t % 60 == 59) {
                GymPackets.showNear(player, new GymPackets.Show(player.getId(), "tree_run", "", 0f, up.facing, 1f / 10f));
            }
            if (t > 20 * 60 || player.isInWater() || player.hurtTime > 0) {
                end(player, false);
            }
        } else if (SOFT.containsKey(player)) {
            player.fallDistance = 0;
            if (player.onGround() || player.isInWater()) {
                SOFT.remove(player);
            }
        }
    }

    /** They let go: what it taught, and the kunai. {@code crown}: they ran out of trunk. Public for tests; returns the metres. */
    public static double end(ServerPlayer player, boolean crown) {
        Up up = RUNS.remove(player);
        if (up == null) {
            return 0;
        }
        SOFT.put(player, true);
        GymPackets.showNear(player, new GymPackets.Show(player.getId(), "", "", 0f));
        double high = up.top - up.from;
        Body body = Body.of(player);
        if (body == null || high < 1.5) {
            return high;
        }
        // the first metres are easy, the last ones teach
        float worth = (float) (high * 0.35 + high * high * 0.012) * (crown ? 1.25f : 1f);
        Gains.work(player, "control", worth);
        Gains.work(player, "stamina", worth * 0.35f);
        Gains.work(player, "speed", worth * 0.2f);
        Vec3 to = Vec3.directionFromRotation(0, up.facing);
        double before = mark(player.serverLevel(), player, new Vec3(player.getX(), up.top + 0.9, player.getZ()), to, high);
        if (before > 0 && high <= before) {
            player.displayClientMessage(Component.translatable("message.noirm.tree.under", metres(high), metres(before - high)), true);
        } else {
            player.displayClientMessage(Component.translatable(crown ? "message.noirm.tree.crown" : "message.noirm.tree.mark", metres(high)), true);
            if (before > 0 || crown) {
                Workouts.golden(player.serverLevel(), player, 18);
            }
        }
        if (body.best("climb_high", (float) high) && high > 6) {
            Journal.record(player, "climb_high", (float) high);
        }
        Programme.did(player, body, "tree_run", 1);
        Journal.came(player, body);
        body.touch();
        return high;
    }

    static void gone(Player player) {
        RUNS.remove(player);
        SOFT.remove(player);
    }

    private static String metres(double m) {
        return String.format(java.util.Locale.ROOT, "%.1f", m);
    }

    /** The kunai goes in at {@code at} unless their old one in this trunk is higher; returns the height of the old one, or 0. */
    private static double mark(ServerLevel level, ServerPlayer player, Vec3 at, Vec3 to, double high) {
        String mine = MARK + "_" + player.getUUID();
        List<Entity> old = level.getEntities((Entity) null, new AABB(at.x - 2.6, at.y - 80, at.z - 2.6, at.x + 2.6, at.y + 80, at.z + 2.6), e -> e.getTags().contains(mine));
        double before = 0;
        for (Entity e : old) {
            for (String tag : e.getTags()) {
                if (tag.startsWith("noirm_high_")) {
                    before = Math.max(before, Integer.parseInt(tag.substring(11)) / 10.0);
                }
            }
        }
        if (before >= high) {
            return before;
        }
        old.forEach(Entity::discard);
        BlockPos in = BlockPos.containing(at.add(to.scale(0.8)));
        // the face of the trunk
        Vec3 face = new Vec3(to.x > 0.5 ? in.getX() : to.x < -0.5 ? in.getX() + 1 : at.x, at.y, to.z > 0.5 ? in.getZ() : to.z < -0.5 ? in.getZ() + 1 : at.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        CompoundTag knife = new CompoundTag();
        CompoundTag item = new CompoundTag();
        item.putString("id", BuiltInRegistries.ITEM.getKey(com.noirm.weapon.NinjaWeapons.KUNAI.get()).toString());
        item.putByte("Count", (byte) 1);
        knife.put("item", item);
        knife.putString("item_display", "fixed");
        // the icon points up and to the right: laid on its side, tip in the bark, handle a little high
        knife.put("transformation", turn(0f, 0f, 0f, 0.62f, (float) Math.toRadians(-90), (float) Math.toRadians(-45 - 100)));
        spawn(level, EntityType.ITEM_DISPLAY, knife, face.subtract(to.scale(0.16)), yaw, mine, high);
        CompoundTag number = new CompoundTag();
        number.putString("text", Component.Serializer.toJson(Component.literal(metres(high)).withStyle(s -> s.withColor(0xE9DFC8))));
        number.putInt("background", 0);
        number.putBoolean("shadow", true);
        number.put("transformation", turn(0f, 0f, 0f, 0.7f, 0f, 0f));
        spawn(level, EntityType.TEXT_DISPLAY, number, face.subtract(to.scale(0.02)).add(0, -0.55, 0), yaw + 180, mine, high);
        level.playSound(null, face.x, face.y, face.z, SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 0.9f, 1.5f);
        return before;
    }

    private static CompoundTag turn(float x, float y, float z, float scale, float aroundY, float aroundZ) {
        org.joml.Quaternionf q = new org.joml.Quaternionf().rotateY(aroundY), r = new org.joml.Quaternionf().rotateZ(aroundZ);
        CompoundTag t = new CompoundTag();
        t.put("translation", floats(x, y, z));
        t.put("left_rotation", floats(q.x, q.y, q.z, q.w));
        t.put("scale", floats(scale, scale, scale));
        t.put("right_rotation", floats(r.x, r.y, r.z, r.w));
        return t;
    }

    private static ListTag floats(float... values) {
        ListTag list = new ListTag();
        for (float v : values) {
            list.add(FloatTag.valueOf(v));
        }
        return list;
    }

    private static void spawn(ServerLevel level, EntityType<?> type, CompoundTag tag, Vec3 at, float yaw, String mine, double high) {
        Entity e = type.create(level);
        if (e != null) {
            e.load(tag);
            e.moveTo(at.x, at.y, at.z, yaw, 0f);
            e.addTag(MARK);
            e.addTag(mine);
            e.addTag("noirm_high_" + Math.round(high * 10));
            level.addFreshEntity(e);
        }
    }
}
