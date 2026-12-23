package com.noirm.clanlife;

import com.noirm.dojutsu.Sharingan;
import com.noirm.heart.Heart;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The hall under the Naka shrine: a shaft below the seventh mat, a stair down into the dark, and at its end a long room of
 * black stone where still water lies on both sides of a lit path. At the head of it stands the tablet; to one side a candle
 * for whoever has lost their way ({@link Heart#candle}), to the other a mat where an open eye can unlearn and begin again.
 *
 * <p>It is dug the first time the mat slides away, so a world made before it has room for it too. Positions are given as
 * (right of the mat, up, further back) with the shrine's door in one's back.
 */
@Mod.EventBusSubscriber(modid = com.noirm.Noirm.MOD_ID)
public final class NakaHall {
    /** The floor of the hall, below the mat; its half width; where it begins and ends behind the mat. */
    public static final int FLOOR = -17, HALF = 9, FROM = 14, TO = 32;

    private NakaHall() {}

    // ================================================================ the way in

    static void touch(ServerPlayer player, BlockPos pos, BlockState state) {
        ServerLevel level = player.serverLevel();
        boolean below = player.getEyeY() < pos.getY();
        if (!below && Sharingan.activeStage(player) <= 0) {
            player.displayClientMessage(Component.translatable("clan.noirm.mat.cold").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
            return;
        }
        ClanGrounds grounds = ClanGrounds.of(level);
        ClanGrounds.Grounds at = null;
        for (ClanGrounds.Grounds g : grounds.all()) {
            at = pos.equals(g.spot("tatami")) ? g : at;
        }
        if (at == null) {
            return;
        }
        if (!at.has("hall")) {
            dig(level, grounds, at);
        }
        SealedTatamiBlock.slide(level, pos, state, !state.getValue(SealedTatamiBlock.OPEN));
    }

    // ================================================================ digging it

    private static final class Pen {
        final ServerLevel level;
        final BlockPos mat;
        final Direction back, right;

        Pen(ServerLevel level, BlockPos mat, Direction front) {
            this.level = level;
            this.mat = mat;
            this.back = front.getOpposite();
            this.right = front.getCounterClockWise();
        }

        BlockPos at(int u, int y, int b) {
            return mat.offset(right.getStepX() * u + back.getStepX() * b, y, right.getStepZ() * u + back.getStepZ() * b);
        }

        void set(int u, int y, int b, BlockState state) {
            level.setBlock(at(u, y, b), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }

        void set(int u, int y, int b, Block block) {
            set(u, y, b, block.defaultBlockState());
        }

        void fill(int u1, int y1, int b1, int u2, int y2, int b2, Block block) {
            for (int u = u1; u <= u2; u++) {
                for (int y = y1; y <= y2; y++) {
                    for (int b = b1; b <= b2; b++) {
                        set(u, y, b, block);
                    }
                }
            }
        }
    }

    /** Digs the hall under {@code at}'s shrine and notes down where everything in it stands. */
    public static void dig(ServerLevel level, ClanGrounds grounds, ClanGrounds.Grounds at) {
        BlockPos mat = at.spot("tatami");
        if (mat == null || mat.getY() + FLOOR - 3 < level.getMinBuildHeight()) {
            return;
        }
        Direction front = at.shrineFront();
        Pen p = new Pen(level, mat, front);
        Block wall = Blocks.DEEPSLATE_TILES, dark = Blocks.POLISHED_BLACKSTONE;
        // the shaft
        p.fill(-1, -10, -1, 1, -2, 2, Blocks.DEEPSLATE_BRICKS);
        p.fill(0, -1, 0, 0, -1, 0, Blocks.AIR);
        for (int y = -8; y <= -1; y++) {
            p.set(0, y, 0, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, p.back));
            p.set(0, y, -1, Blocks.DEEPSLATE_BRICKS);
            if (y > -5) {
                p.set(0, y, 1, Blocks.DEEPSLATE_BRICKS);
            }
        }
        p.fill(0, -8, 1, 0, -6, 2, Blocks.AIR);
        // the stair
        p.fill(-2, -18, 3, 2, -4, 13, wall);
        for (int k = 0; k < 8; k++) {
            int b = 3 + k;
            p.fill(-1, -8 - k, b, 1, -5 - k, b, Blocks.AIR);
            for (int u = -1; u <= 1; u++) {
                p.set(u, -9 - k, b, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, front));
            }
            if (k % 3 == 1) { // a niche with a candle on each side
                for (int s = -1; s <= 1; s += 2) {
                    p.set(2 * s, -7 - k, b, Blocks.AIR);
                    p.set(2 * s, -7 - k, b, candle(Blocks.CANDLE, 2));
                    p.set(3 * s, -7 - k, b, wall);
                }
            }
        }
        p.fill(-1, -16, 11, 1, -13, 13, Blocks.AIR);
        p.fill(-1, FLOOR, 11, 1, FLOOR, 13, Blocks.POLISHED_BLACKSTONE_BRICKS);
        // the room
        p.fill(-HALF - 1, FLOOR - 2, FROM - 1, HALF + 1, -6, TO + 1, wall);
        p.fill(-1, -16, FROM - 1, 1, -13, FROM - 1, Blocks.AIR);
        p.fill(-HALF, FLOOR + 1, FROM, HALF, -8, TO, Blocks.AIR);
        for (int s = -1; s <= 1; s += 2) { // the vault: lower over the water
            for (int b = FROM; b <= TO; b++) {
                p.fill(s < 0 ? -HALF : 8, -9, b, s < 0 ? -8 : HALF, -8, b, dark);
                p.set(7 * s, -8, b, Blocks.POLISHED_BLACKSTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, s < 0 ? p.right.getOpposite() : p.right)
                        .setValue(StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
            }
        }
        for (int b = FROM; b <= TO; b++) {
            for (int u = -HALF; u <= HALF; u++) {
                boolean water = Math.abs(u) >= 3 && Math.abs(u) <= HALF - 1 && b > FROM + 1 && b < TO - 6;
                p.set(u, FLOOR, b, water ? Blocks.WATER : Math.abs(u) == 2 ? Blocks.POLISHED_BLACKSTONE_BRICKS
                        : (u + b) % 2 == 0 && Math.abs(u) < 2 ? Blocks.POLISHED_DEEPSLATE : dark);
                p.set(u, FLOOR - 1, b, dark);
            }
            if (b % 4 == 2) { // pilasters
                p.fill(-HALF, FLOOR + 1, b, -HALF, -10, b, Blocks.POLISHED_BLACKSTONE_BRICKS);
                p.fill(HALF, FLOOR + 1, b, HALF, -10, b, Blocks.POLISHED_BLACKSTONE_BRICKS);
            }
        }
        for (int b = FROM + 4; b < TO - 6; b += 4) { // pillars out of the water, and lights along the path
            for (int s = -1; s <= 1; s += 2) {
                for (int y = FLOOR; y <= -8; y++) {
                    p.set(5 * s, y, b, Blocks.POLISHED_BASALT);
                }
                p.set(5 * s, FLOOR + 1, b, Blocks.CHISELED_POLISHED_BLACKSTONE);
                p.set(5 * s, -8, b, Blocks.CHISELED_POLISHED_BLACKSTONE);
                p.set(2 * s, FLOOR + 1, b, candle(Blocks.CANDLE, 3));
                p.set(2 * s, FLOOR + 1, b - 2, candle(Blocks.CANDLE, 1 + (b / 4 + (s + 1)) % 3));
            }
        }
        // the dais and its stone
        p.fill(-5, FLOOR + 1, TO - 5, 5, FLOOR + 1, TO, dark);
        for (int u = -5; u <= 5; u++) {
            p.set(u, FLOOR + 1, TO - 5, Blocks.POLISHED_BLACKSTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, p.back));
        }
        p.fill(-1, FLOOR + 2, TO - 1, 1, FLOOR + 4, TO - 1, Blocks.BARRIER);
        p.set(0, FLOOR + 2, TO - 1, NoirmBlocks.NAKA_TABLET.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, front));
        for (int s = -1; s <= 1; s += 2) {
            p.set(3 * s, FLOOR + 2, TO - 1, candle(Blocks.RED_CANDLE, 4));
            p.set(4 * s, FLOOR + 2, TO - 2, candle(Blocks.RED_CANDLE, 3));
            p.set(3 * s, FLOOR + 2, TO - 3, candle(Blocks.RED_CANDLE, 2));
            p.set(4 * s, FLOOR + 2, TO, candle(Blocks.RED_CANDLE, 3));
        }
        // to the right, the candle; to the left, the mat
        int mid = TO - 3;
        p.fill(HALF + 1, FLOOR, mid - 2, HALF + 5, FLOOR + 6, mid + 2, wall);
        p.fill(HALF, FLOOR + 1, mid - 1, HALF + 4, FLOOR + 4, mid + 1, Blocks.AIR);
        p.set(HALF + 3, FLOOR + 1, mid, Blocks.CHISELED_POLISHED_BLACKSTONE);
        p.set(HALF + 3, FLOOR + 2, mid, candle(Blocks.RED_CANDLE, 1));
        p.fill(-HALF - 5, FLOOR, mid - 2, -HALF - 1, FLOOR + 6, mid + 2, wall);
        p.fill(-HALF - 4, FLOOR + 1, mid - 1, -HALF, FLOOR + 4, mid + 1, Blocks.AIR);
        for (int u = -HALF - 4; u <= -HALF - 2; u++) {
            for (int b = mid - 1; b <= mid + 1; b++) {
                p.set(u, FLOOR, b, NoirmBlocks.TATAMI.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, (u + b) % 2 == 0 ? Direction.Axis.X : Direction.Axis.Z));
            }
        }
        p.set(-HALF - 3, FLOOR + 1, mid, Blocks.RED_CARPET);
        p.set(-HALF - 4, FLOOR + 1, mid - 1, candle(Blocks.CANDLE, 2));
        p.set(-HALF - 4, FLOOR + 1, mid + 1, candle(Blocks.CANDLE, 1));
        // a bare branch for a crow
        p.set(-7, FLOOR + 1, TO - 1, Blocks.COARSE_DIRT);
        p.set(-7, FLOOR + 2, TO - 1, Blocks.DARK_OAK_FENCE);
        p.set(-7, FLOOR + 3, TO - 1, Blocks.DARK_OAK_FENCE);
        p.set(-7, FLOOR + 1, TO, Blocks.POLISHED_BLACKSTONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        grounds.put(at.clan, at.centre, "tablet", p.at(0, FLOOR + 2, TO - 1));
        grounds.put(at.clan, at.centre, "candle", p.at(HALF + 3, FLOOR + 2, mid));
        grounds.put(at.clan, at.centre, "reset", p.at(-HALF - 3, FLOOR + 1, mid));
        grounds.put(at.clan, at.centre, "perch", p.at(-7, FLOOR + 4, TO - 1));
        grounds.put(at.clan, at.centre, "hall", p.at(0, FLOOR + 1, (FROM + TO) / 2));
        grounds.put(at.clan, at.centre, "hall_door", p.at(0, FLOOR + 1, FROM));
        grounds.mark(at, "hall");
    }

    private static BlockState candle(Block block, int count) {
        return block.defaultBlockState().setValue(CandleBlock.CANDLES, count).setValue(CandleBlock.LIT, true);
    }

    /** The grounds whose hall {@code pos} is in, or null. */
    public static ClanGrounds.Grounds hallAt(ServerLevel level, BlockPos pos) {
        for (ClanGrounds.Grounds g : ClanGrounds.of(level).all()) {
            BlockPos hall = g.spot("hall");
            if (hall != null && Math.abs(hall.getX() - pos.getX()) <= 16 && Math.abs(hall.getZ() - pos.getZ()) <= 16 && Math.abs(hall.getY() - pos.getY()) <= 9) {
                return g;
            }
        }
        return null;
    }

    // ================================================================ the candle and the mat

    @SubscribeEvent
    public static void touchedInTheHall(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        BlockState state = event.getLevel().getBlockState(event.getPos());
        boolean flame = state.is(Blocks.RED_CANDLE), cushion = state.is(Blocks.RED_CARPET);
        if (!flame && !cushion) {
            return;
        }
        ClanGrounds.Grounds at = hallAt(player.serverLevel(), event.getPos());
        if (at == null) {
            return;
        }
        if (flame && event.getPos().equals(at.spot("candle"))) {
            player.sendSystemMessage(Heart.candle(player));
            player.level().playSound(null, event.getPos(), SoundEvents.CANDLE_AMBIENT, SoundSource.BLOCKS, 2f, 0.6f);
        } else if (cushion && event.getPos().equals(at.spot("reset"))) {
            unlearn(player);
        } else {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    /** Everything the eyes learned goes back into them, to be learned again another way. */
    static void unlearn(ServerPlayer player) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || Sharingan.activeStage(player) <= 0) {
            player.displayClientMessage(Component.translatable("clan.noirm.reset.closed").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
            return;
        }
        if (data.eyes().growth().spent() == 0) {
            player.displayClientMessage(Component.translatable("clan.noirm.reset.nothing").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
            return;
        }
        com.noirm.heart.Asks.ask(player, com.noirm.heart.Asks.Mood.UCHIHA, Component.translatable("clan.noirm.reset.title"),
                java.util.List.of(Component.translatable("clan.noirm.reset.1"), Component.translatable("clan.noirm.reset.2")),
                java.util.List.of(Component.translatable("clan.noirm.reset.yes"), Component.translatable("clan.noirm.not_now")), answer -> {
                    if (answer == 0) {
                        data.eyes().growth().forgetSkills();
                        data.markPowersDirty();
                        player.level().playSound(null, player.blockPosition(), com.noirm.sound.NoirmSounds.SHARINGAN.get(), SoundSource.PLAYERS, 0.8f, 0.7f);
                        player.displayClientMessage(Component.translatable("clan.noirm.reset.done").withStyle(ChatFormatting.RED), true);
                    }
                });
    }
}
