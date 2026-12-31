package com.noirm.workout;

import com.noirm.Noirm;
import com.noirm.creator.NinjaNames;
import com.noirm.world.wild.WildTraining;
import com.noirm.world.wild.WildTraining.Kind;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.common.ForgeMod;

/** What the wild training grounds ({@link WildTraining}) do: training there teaches more, the crater pulls at every bone, and stones keep the names of who lifted them. */
public final class WildPlaces {
    /** A stone with names beside it. */
    public static final String NAMED = "noirm_named_stone";
    /** How much more training teaches: standing under any waterfall, in the crater, at the other two. */
    public static final float UNDER_WATER = 0.5f, HEAVY = 0.45f, OLD = 0.2f;
    /** The crater's pull, against the world's. */
    public static final double PULL = 1.6;
    private static final ResourceKey<Structure> KEY = ResourceKey.create(Registries.STRUCTURE, Noirm.id("wild_training"));
    private static final UUID PULLS = UUID.fromString("5a0f9f0e-7d0c-4c5e-9c06-8c2f3a7f1b11"), DRAGS = UUID.fromString("5a0f9f0e-7d0c-4c5e-9c06-8c2f3a7f1b12");

    /** Where somebody is. */
    public record Here(Kind kind, BlockPos origin) {}

    private static final Map<Player, Here> AT = com.noirm.data.BodyMaps.weak();

    private WildPlaces() {}

    public static Here of(Player player) {
        return AT.get(player);
    }

    /** Under falling water, with ground to stand on. */
    public static boolean underFall(Player player) {
        return fall(player) != null;
    }

    /** Where they would stand right under falling water: its foot, a step away at most (the current pushes them off), or null. */
    public static net.minecraft.world.phys.Vec3 fall(Player player) {
        BlockPos feet = BlockPos.containing(player.getX(), player.getY() + 0.2, player.getZ());
        if (!player.isInWater() && !player.onGround()) {
            return null;
        }
        net.minecraft.world.phys.Vec3 best = null;
        for (BlockPos p : BlockPos.betweenClosed(feet.offset(-1, 0, -1), feet.offset(1, 0, 1))) {
            if (falls(player, p.above()) && falls(player, p.above(2)) && player.level().getBlockState(p.below()).isFaceSturdy(player.level(), p.below(), net.minecraft.core.Direction.UP)) {
                net.minecraft.world.phys.Vec3 at = net.minecraft.world.phys.Vec3.atBottomCenterOf(p);
                double d = at.distanceToSqr(player.position());
                if (d < 1.9 && (best == null || d < best.distanceToSqr(player.position()))) {
                    best = at;
                }
            }
        }
        return best;
    }

    private static boolean falls(Player player, BlockPos p) {
        var fluid = player.level().getFluidState(p);
        return fluid.is(FluidTags.WATER) && !fluid.isSource() && player.level().getBlockState(p).getCollisionShape(player.level(), p).isEmpty();
    }

    static float teaches(Player player, Exercise e) {
        float m = underFall(player) ? UNDER_WATER : 0f;
        Here here = of(player);
        return m + (here == null ? 0f : switch (here.kind) {
            case CRATER -> HEAVY;
            case FALL -> 0f;
            default -> OLD;
        });
    }

    /** Once a second. */
    static void tick(ServerPlayer player, Body body) {
        if (player.isInWater() && underFall(player)) { // it breaks over them; there is air behind it
            player.setAirSupply(player.getMaxAirSupply());
        }
        Here before = AT.get(player), now = find(player);
        pull(player, now != null && now.kind == Kind.CRATER && player.position().distanceToSqr(now.origin.getX(), now.origin.getY(), now.origin.getZ()) < 14 * 14);
        if (now == null) {
            AT.remove(player);
            return;
        }
        AT.put(player, now);
        if (before == null || !before.origin.equals(now.origin)) {
            arrives(player, body, now);
        }
    }

    /** One that somebody built with a command. */
    public static void built(ServerPlayer player, Kind kind, BlockPos origin) {
        MADE.put(origin, kind);
        names(player.serverLevel(), new Here(kind, origin));
    }

    private static final Map<BlockPos, Kind> MADE = new java.util.concurrent.ConcurrentHashMap<>();

    private static Here find(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        for (var made : MADE.entrySet()) {
            if (made.getKey().closerThan(player.blockPosition(), made.getValue().reach)) {
                return new Here(made.getValue(), made.getKey());
            }
        }
        Structure s = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(KEY);
        if (s == null) {
            return null;
        }
        StructureStart start = level.structureManager().getStructureWithPieceAt(player.blockPosition(), s);
        return start.isValid() && start.getPieces().get(0) instanceof WildTraining.Piece piece ? new Here(piece.kind, piece.origin) : null;
    }

    /** The name of the place: always the same one. */
    public static Component name(Here here) {
        return Component.translatable("place.noirm." + here.kind.key() + "." + Math.floorMod(here.origin.asLong() * 31 >> 7, 5));
    }

    static void arrives(ServerPlayer player, Body body, Here here) {
        names(player.serverLevel(), here);
        String key = "place_" + here.origin.getX() + "_" + here.origin.getZ();
        if (body.count(key) > 0) {
            player.displayClientMessage(name(here), true);
            return;
        }
        body.add(key, 1);
        int found = body.add("wild_places", 1);
        player.connection.send(new ClientboundSetTitlesAnimationPacket(12, 60, 24));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("place.noirm." + here.kind.key() + ".what").withStyle(ChatFormatting.GRAY)));
        player.connection.send(new ClientboundSetTitleTextPacket(name(here).copy().withStyle(s -> s.withColor(0xE9DFC8))));
        player.playNotifySound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BASEDRUM.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1.3f, 0.5f);
        Gains.work(player, "willpower", 8f + 4f * Math.min(5, found));
    }

    /** What stands on the signs of the place: who lifted the stones, or a few last words. */
    private static void names(ServerLevel level, Here here) {
        BoundingBox box = BoundingBox.fromCorners(here.origin.offset(-20, -8, -20), here.origin.offset(20, 8, 20));
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                for (var e : level.getChunk(cx, cz).getBlockEntities().values()) {
                    if (e instanceof SignBlockEntity sign && box.isInside(e.getBlockPos()) && !sign.isWaxed()) {
                        if (here.kind == Kind.BOULDERS) {
                            engrave(level, sign, near(level, sign));
                            continue;
                        }
                        SignText text = new SignText().setColor(DyeColor.WHITE);
                        for (int i = 0; i < 4; i++) {
                            text = text.setMessage(i, Component.translatable("place.noirm." + here.kind.key() + ".sign." + i));
                        }
                        sign.setText(text, true);
                        sign.setWaxed(true);
                        level.sendBlockUpdated(sign.getBlockPos(), sign.getBlockState(), sign.getBlockState(), 3);
                    }
                }
            }
        }
    }

    /** Its weight and who has lifted it: the heavier ones have fewer names, and a free line stays for theirs. */
    private static void engrave(ServerLevel level, SignBlockEntity sign, @javax.annotation.Nullable LiftEntity stone) {
        RandomSource r = RandomSource.create(sign.getBlockPos().asLong() * 31);
        int lines = stone == null ? 0 : stone.kilos() > 3000 ? r.nextInt(2) : stone.kilos() > 1000 ? 1 : 2;
        SignText text = new SignText().setColor(DyeColor.WHITE).setMessage(0, Component.literal(stone == null ? "" : LiftEntity.kilos(stone.kilos())));
        for (int i = 0; i < lines; i++) {
            text = text.setMessage(1 + i, Component.literal(NinjaNames.random(r, r.nextInt(3) == 0)));
        }
        sign.setText(text, true);
        sign.setWaxed(true);
        level.sendBlockUpdated(sign.getBlockPos(), sign.getBlockState(), sign.getBlockState(), 3);
    }

    /** A stone with names that nobody wrote yet (a shrine's): the sign beside it. */
    static void nameIt(LiftEntity stone) {
        if (stone.level() instanceof ServerLevel level) {
            for (BlockPos p : BlockPos.betweenClosed(stone.blockPosition().offset(-3, -1, -3), stone.blockPosition().offset(3, 2, 3))) {
                if (level.getBlockEntity(p) instanceof SignBlockEntity sign && !sign.isWaxed() && near(level, sign) == stone) {
                    engrave(level, sign, stone);
                }
            }
        }
    }

    private static LiftEntity near(ServerLevel level, SignBlockEntity sign) {
        return level.getEntitiesOfClass(LiftEntity.class, new net.minecraft.world.phys.AABB(sign.getBlockPos()).inflate(3.2, 2, 3.2), e -> e.getTags().contains(NAMED)).stream()
                .min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(sign.getBlockPos().getCenter()))).orElse(null);
    }

    /** They lifted a stone with names: theirs goes under the others (public for tests). */
    public static void lifted(ServerPlayer player, LiftEntity stone) {
        if (!stone.getTags().contains(NAMED)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        String me = player.getScoreboardName();
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(stone.position()).offset(-4, -2, -4), BlockPos.containing(stone.position()).offset(4, 2, 4))) {
            if (level.getBlockEntity(p) instanceof SignBlockEntity sign && near(level, sign) == stone) {
                SignText text = sign.getFrontText();
                for (int i = 1; i < 4; i++) {
                    if (text.getMessage(i, false).getString().equals(me)) {
                        return;
                    }
                }
                for (int i = 1; i < 4; i++) {
                    if (text.getMessage(i, false).getString().isEmpty() || i == 3) {
                        sign.setText(text.setMessage(i, Component.literal(me).withStyle(ChatFormatting.GOLD)), true);
                        sign.setWaxed(true);
                        level.sendBlockUpdated(p, sign.getBlockState(), sign.getBlockState(), 3);
                        player.displayClientMessage(Component.translatable("message.noirm.stone.name", LiftEntity.kilos(stone.kilos())).withStyle(ChatFormatting.GOLD), false);
                        Workouts.golden(level, player, 26);
                        Gains.work(player, "willpower", 10f);
                        return;
                    }
                }
            }
        }
    }

    private static void pull(Player player, boolean on) {
        AttributeInstance g = player.getAttribute(ForgeMod.ENTITY_GRAVITY.get()), v = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (g == null || v == null) {
            return;
        }
        boolean was = g.getModifier(PULLS) != null;
        if (on == was) {
            return;
        }
        if (on) {
            g.addTransientModifier(new AttributeModifier(PULLS, "Heavy ground", PULL - 1, AttributeModifier.Operation.MULTIPLY_TOTAL));
            v.addTransientModifier(new AttributeModifier(DRAGS, "Heavy ground", -0.18, AttributeModifier.Operation.MULTIPLY_TOTAL));
        } else {
            g.removeModifier(PULLS);
            v.removeModifier(DRAGS);
        }
    }
}
