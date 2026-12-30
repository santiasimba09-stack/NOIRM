package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.ally.AllyMind;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Standing;
import com.noirm.world.Land;
import com.noirm.world.village.BuiltVillages;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Comparator;
import java.util.List;

/** What somebody would never say aloud: whom they love, what they are afraid of, what they think of you, and where they buried what they own. */
final class RinneSecrets {
    private static final int LOVES = 5, FEARS = 6;
    /** One in so many has something hidden, this near and this far from them. */
    private static final int HIDES = 3, NEAR = 24, FAR = 72;
    private static final ResourceLocation[] BOXES = {Noirm.id("chests/village/armory"), Noirm.id("chests/village/clan"), Noirm.id("chests/village/shrine"), Noirm.id("chests/village/storehouse")};

    private RinneSecrets() {}

    static boolean person(LivingEntity body) {
        return body instanceof SparringNinja || body instanceof AbstractVillager;
    }

    /** Somebody who lives near them, or somebody who is gone. */
    static Component loves(ServerPlayer reader, LivingEntity body, RandomSource same) {
        List<PathfinderMob> round = reader.serverLevel().getEntitiesOfClass(PathfinderMob.class, body.getBoundingBox().inflate(56, 24, 56), e -> e != body && e.isAlive() && person(e)
                && !RinneSix.is(e) && (!(body instanceof SparringNinja one) || !(e instanceof SparringNinja other) || one.clanId().equals(other.clanId()) || one.isResident() && other.isResident()));
        if (!round.isEmpty() && same.nextInt(4) != 0) {
            round.sort(Comparator.comparing(PathfinderMob::getUUID));
            PathfinderMob whom = round.get(same.nextInt(round.size()));
            return line(whom.isBaby() ? "loves_child" : "loves", whom.getName());
        }
        return line("loves_" + same.nextInt(LOVES));
    }

    static Component fears(ServerPlayer reader, LivingEntity body, RandomSource same) {
        return line("fears_" + same.nextInt(FEARS));
    }

    /** In their own words, if they dared. */
    static Component opinion(ServerPlayer reader, LivingEntity body) {
        String what;
        BuiltVillages.Entry village = BuiltVillages.of(reader.serverLevel()).nearest(body.blockPosition(), 300);
        int standing = village == null ? 0 : Standing.of(reader.serverLevel()).get(reader.getUUID(), village);
        if (RinneReturn.broughtBack(body, reader)) {
            what = "life";
        } else if (body instanceof SparringNinja ninja && reader.getUUID().equals(ninja.leaderId())) {
            what = ninja.respect() >= AllyMind.HIGH_RESPECT ? "crew_high" : ninja.respect() <= AllyMind.LOW_RESPECT ? "crew_low" : "crew";
        } else if (body instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() == reader || standing <= Standing.HOSTILE) {
            what = "dead";
        } else if (standing <= Standing.SHUT) {
            what = "hate";
        } else if (standing >= 40) {
            what = "proud";
        } else if (Rinnegan.isOpen(reader)) {
            what = village != null && VillageAwe.mood(village.centre()) == VillageAwe.Mood.PRAYS ? "god" : "end";
        } else {
            what = "nobody";
        }
        return line("you_" + what);
    }

    /** Where they buried it, or null: they own nothing worth that. Always the same place for the same body, if the ground allows. */
    static BlockPos hides(ServerLevel level, LivingEntity body, RandomSource same) {
        if (same.nextInt(HIDES) != 0) {
            return null;
        }
        for (int i = 0; i < 24; i++) {
            float a = same.nextFloat() * Mth.TWO_PI, far = Mth.lerp(same.nextFloat(), NEAR, FAR);
            BlockPos at = BlockPos.containing(body.getX() + Mth.cos(a) * far, 0, body.getZ() + Mth.sin(a) * far);
            if (!Land.ready(level, at)) {
                continue;
            }
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at).below();
            BlockState ground = level.getBlockState(top);
            if ((ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND)) && level.getBlockState(top.below(2)).blocksMotion() && level.getBlockState(top.below(2)).getDestroySpeed(level, top.below(2)) >= 0
                    && level.getBlockEntity(top.below(2)) == null && level.canSeeSky(top.above())) {
                return top.below(2);
            }
        }
        return null;
    }

    /** It is there, two blocks down, and a patch of bare earth over it. */
    static void bury(ServerLevel level, BlockPos at, RandomSource random) {
        level.setBlock(at, Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP), 3);
        RandomizableContainerBlockEntity.setLootTable(level, random, at, BOXES[random.nextInt(BOXES.length)]);
        for (Direction d : Direction.values()) {
            BlockPos p = d.getAxis() == Direction.Axis.Y ? at.above(2) : at.above(2).relative(d);
            if (level.getBlockState(p).is(BlockTags.DIRT) && (d.getAxis() == Direction.Axis.Y || random.nextBoolean())) {
                level.setBlock(p, Blocks.COARSE_DIRT.defaultBlockState(), 3);
                if (level.getBlockState(p.above()).canBeReplaced() && level.getFluidState(p.above()).isEmpty()) {
                    level.removeBlock(p.above(), false);
                }
            }
        }
    }

    private static Component line(String key, Object... args) {
        return Component.translatable("mind.noirm." + key, args);
    }
}
