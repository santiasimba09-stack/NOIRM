package com.noirm.mind;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The flooded hall of your mind (docs/WAVE_SCIENCE.md, S2), built fresh for each stay at a slot of the mindscape
 * dimension: a floor of glass over still black water, a ring of blackstone pillars with soul lanterns fading into the
 * dark, invisible walls at the edge, and what lives in you: the beast's barred gate with its paper seal (the beast
 * waits in the den behind), roots and logs for Hashirama cells, black tomoe on the floor for the Curse Mark, white
 * pillars and a black diamond for Kāma. One torii door per trial open today, its name floating above it.
 * <pre>
 *        z+26 ┌──── den ────┐
 *        z+15 ╞═══ gate ════╡   (only with a beast)
 *        z+8   ⛩  ⛩  ⛩  ⛩      doors
 *        z 0         ·          the centre (trials happen here)
 *        z-12        ◎          you wake here, facing the doors
 * </pre>
 */
public final class MindHall {
    public static final int RADIUS = 16;
    public static final int DOOR_Z = 8, DOOR_SPACING = 4, ENTRY_Z = -12, GATE_Z = 15, DEN_DEPTH = 11;
    private static final String TAG = "noirm_mind_hall";

    private MindHall() {}

    public static Vec3 entry(BlockPos origin) {
        return Vec3.atBottomCenterOf(origin.offset(0, 0, ENTRY_Z));
    }

    public static Vec3 beastSpot(BlockPos origin) {
        return Vec3.atBottomCenterOf(origin.offset(0, 0, GATE_Z + 6));
    }

    /** Builds the hall for {@code player} with a door for each of {@code open}; records the doors in {@code s}. */
    public static void build(ServerLevel level, BlockPos origin, Player player, List<Trial> open, Mindscape.Session s) {
        RandomSource r = RandomSource.create(player.getUUID().getLeastSignificantBits());
        AABB box = new AABB(origin.offset(-RADIUS - 3, -4, -RADIUS - 3), origin.offset(RADIUS + 4, 24, GATE_Z + DEN_DEPTH + 3));
        for (Entity e : level.getEntitiesOfClass(Entity.class, box, e -> !(e instanceof Player))) {
            e.discard(); // whatever a crash left here
        }
        // Clear, then the floor: black concrete, still water, dark glass.
        fill(level, origin.offset(-RADIUS - 2, -4, -RADIUS - 2), origin.offset(RADIUS + 2, 22, GATE_Z + DEN_DEPTH + 2), Blocks.AIR.defaultBlockState());
        floor(level, origin, -RADIUS, RADIUS, -RADIUS, RADIUS);
        // Invisible walls round the edge (nobody falls out of their own mind).
        for (int i = -RADIUS - 1; i <= RADIUS + 1; i++) {
            for (int y = 0; y < 5; y++) {
                set(level, origin.offset(i, y, -RADIUS - 1), Blocks.BARRIER.defaultBlockState());
                set(level, origin.offset(-RADIUS - 1, y, i), Blocks.BARRIER.defaultBlockState());
                set(level, origin.offset(RADIUS + 1, y, i), Blocks.BARRIER.defaultBlockState());
                if (!Trial.BEAST.present(player) || Math.abs(i) > 8) {
                    set(level, origin.offset(i, y, RADIUS + 1), Blocks.BARRIER.defaultBlockState());
                }
            }
        }
        // The ring of pillars.
        for (int a = 0; a < 16; a++) {
            double ang = a * Math.PI * 2 / 16;
            int x = (int) Math.round(Math.sin(ang) * (RADIUS - 1)), z = (int) Math.round(Math.cos(ang) * (RADIUS - 1));
            if (z > DOOR_Z + 2 && Trial.BEAST.present(player) && Math.abs(x) < 9) {
                continue; // the gate stands here
            }
            pillar(level, origin.offset(x, 0, z), 8 + r.nextInt(5));
        }
        if (Trial.BEAST.present(player)) {
            gate(level, origin, player);
        }
        if (Trial.CELLS.present(player)) {
            roots(level, origin, r);
        }
        if (Trial.CURSE.present(player)) {
            tomoe(level, origin.offset(10, -1, -5));
        }
        if (Trial.KAMA.present(player)) {
            kama(level, origin.offset(-10, 0, -4));
        }
        doors(level, origin, open, s);
    }

    private static void floor(ServerLevel level, BlockPos origin, int x0, int x1, int z0, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                set(level, origin.offset(x, -3, z), Blocks.BLACK_CONCRETE.defaultBlockState());
                set(level, origin.offset(x, -2, z), Blocks.WATER.defaultBlockState());
                boolean rim = Math.abs(x) == Math.abs(x0) || Math.abs(z) == Math.abs(z0);
                set(level, origin.offset(x, -1, z), (rim ? Blocks.TINTED_GLASS : Blocks.BLACK_STAINED_GLASS).defaultBlockState());
            }
        }
    }

    private static void pillar(ServerLevel level, BlockPos base, int height) {
        for (int y = 0; y < height; y++) {
            set(level, base.above(y), (y == 0 || y == height - 1 ? Blocks.CHISELED_POLISHED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE).defaultBlockState());
        }
        set(level, base.above(height), Blocks.SOUL_LANTERN.defaultBlockState());
    }

    /** The beast's gate: bars across the back with a paper seal in the middle, and the den behind. */
    private static void gate(ServerLevel level, BlockPos origin, Player player) {
        floor(level, origin.offset(0, 0, 0), -8, 8, GATE_Z, GATE_Z + DEN_DEPTH);
        for (int x = -8; x <= 8; x++) {
            for (int y = 0; y <= 12; y++) {
                set(level, origin.offset(x, y, GATE_Z), (Math.abs(x) == 8 || y == 12 ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.IRON_BARS).defaultBlockState());
            }
            for (int y = 0; y < 5; y++) {
                set(level, origin.offset(x, y, GATE_Z + DEN_DEPTH + 1), Blocks.BARRIER.defaultBlockState());
            }
        }
        for (int z = GATE_Z; z <= GATE_Z + DEN_DEPTH + 1; z++) {
            for (int y = 0; y < 5; y++) {
                set(level, origin.offset(-9, y, z), Blocks.BARRIER.defaultBlockState());
                set(level, origin.offset(9, y, z), Blocks.BARRIER.defaultBlockState());
            }
        }
        // The seal: a strip of paper with a red mark.
        for (int y = 4; y <= 8; y++) {
            set(level, origin.offset(0, y, GATE_Z - 1), Blocks.WHITE_WOOL.defaultBlockState());
        }
        set(level, origin.offset(0, 6, GATE_Z - 1), Blocks.RED_WOOL.defaultBlockState());
        set(level, origin.offset(0, 0, GATE_Z - 3), Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 9));
    }

    /** Hashirama cells: logs and roots pushing up through the floor on one side. */
    private static void roots(ServerLevel level, BlockPos origin, RandomSource r) {
        for (int i = 0; i < 9; i++) {
            int x = -RADIUS + 2 + r.nextInt(5), z = -8 + r.nextInt(16);
            int h = 2 + r.nextInt(6);
            for (int y = 0; y < h; y++) {
                set(level, origin.offset(x, y, z), (y == h - 1 ? Blocks.MANGROVE_ROOTS : Blocks.OAK_LOG).defaultBlockState());
            }
            set(level, origin.offset(x + 1, 0, z), Blocks.MANGROVE_ROOTS.defaultBlockState());
            set(level, origin.offset(x, -1, z + 1), Blocks.ROOTED_DIRT.defaultBlockState());
        }
    }

    /** The Curse Mark: three black commas on the floor round a point. */
    private static void tomoe(ServerLevel level, BlockPos c) {
        int[][] comma = {{0, 0}, {1, 0}, {0, 1}, {1, 1}, {2, 1}, {2, 2}, {2, 3}};
        for (int k = 0; k < 3; k++) {
            double a = k * Math.PI * 2 / 3;
            for (int[] p : comma) {
                double x = p[0] + 1.5, z = p[1] - 1;
                int rx = (int) Math.round(x * Math.cos(a) - z * Math.sin(a)), rz = (int) Math.round(x * Math.sin(a) + z * Math.cos(a));
                set(level, c.offset(rx, 0, rz), Blocks.BLACK_CONCRETE.defaultBlockState());
            }
        }
        set(level, c, Blocks.CRYING_OBSIDIAN.defaultBlockState());
    }

    /** Kāma: white pillars round a black diamond on the floor. */
    private static void kama(ServerLevel level, BlockPos c) {
        for (int d = -3; d <= 3; d++) {
            int w = 3 - Math.abs(d);
            set(level, c.offset(d, -1, w), Blocks.BLACK_CONCRETE.defaultBlockState());
            set(level, c.offset(d, -1, -w), Blocks.BLACK_CONCRETE.defaultBlockState());
        }
        int[][] at = {{-4, -4}, {4, -4}, {-4, 4}, {4, 4}};
        for (int[] p : at) {
            for (int y = 0; y < 7; y++) {
                set(level, c.offset(p[0], y, p[1]), (y == 6 ? Blocks.QUARTZ_BLOCK : Blocks.CALCITE).defaultBlockState());
            }
        }
    }

    private static void doors(ServerLevel level, BlockPos origin, List<Trial> open, Mindscape.Session s) {
        int n = open.size();
        for (int i = 0; i < n; i++) {
            Trial t = open.get(i);
            int x = Math.round((i - (n - 1) / 2f) * DOOR_SPACING);
            BlockPos base = origin.offset(x, 0, DOOR_Z);
            BlockState post = post(t);
            for (int y = 0; y < 4; y++) {
                set(level, base.offset(-1, y, 0), post);
                set(level, base.offset(1, y, 0), post);
            }
            for (int dx = -2; dx <= 2; dx++) {
                set(level, base.offset(dx, 4, 0), Blocks.BLACK_CONCRETE.defaultBlockState());
            }
            set(level, base.offset(0, 3, 0), Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 11));
            set(level, base.offset(0, 2, 1), Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
            s.doors.put(t, base);
            Entity label = label(level, Vec3.atBottomCenterOf(base).add(0, 5.3, 0), Component.translatable(t.nameKey()).withStyle(color(t)));
            if (label != null) {
                s.displays.add(label.getUUID());
            }
        }
    }

    private static BlockState post(Trial t) {
        Block b = switch (t) {
            case HALL -> Blocks.LIGHT_BLUE_CONCRETE;
            case PAST -> Blocks.YELLOW_CONCRETE;
            case FEAR -> Blocks.PURPLE_CONCRETE;
            case RIVAL -> Blocks.RED_CONCRETE;
            case DARK_SELF -> Blocks.CRYING_OBSIDIAN;
            case BEAST -> Blocks.ORANGE_CONCRETE;
            case KAMA -> Blocks.CALCITE;
            case CURSE -> Blocks.PURPUR_PILLAR;
            case CELLS -> Blocks.OAK_LOG;
        };
        return b.defaultBlockState();
    }

    private static net.minecraft.ChatFormatting color(Trial t) {
        return switch (t) {
            case HALL -> net.minecraft.ChatFormatting.AQUA;
            case PAST -> net.minecraft.ChatFormatting.YELLOW;
            case FEAR, CURSE -> net.minecraft.ChatFormatting.LIGHT_PURPLE;
            case RIVAL -> net.minecraft.ChatFormatting.RED;
            case DARK_SELF -> net.minecraft.ChatFormatting.DARK_RED;
            case BEAST -> net.minecraft.ChatFormatting.GOLD;
            case KAMA -> net.minecraft.ChatFormatting.WHITE;
            case CELLS -> net.minecraft.ChatFormatting.GREEN;
        };
    }

    /** A floating name (a text display, always facing you). */
    static Entity label(ServerLevel level, Vec3 at, Component text) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:text_display");
        tag.putString("text", Component.Serializer.toJson(text));
        tag.putString("billboard", "center");
        tag.putString("alignment", "center"); // vanilla logs an error for a text display without one
        tag.putString("alignment", "center"); // read even when absent (1.20.1 logs "Not a string" without it)
        tag.putInt("background", 0x70000000);
        Entity e = EntityType.loadEntityRecursive(tag, level, ent -> {
            ent.moveTo(at.x, at.y, at.z, 0f, 0f);
            return ent;
        });
        if (e == null) {
            return null;
        }
        e.addTag(TAG);
        level.addFreshEntity(e);
        return e;
    }

    /** The door {@code pos} stands in, or null. */
    static Trial doorAt(Mindscape.Session s, Vec3 pos) {
        for (var entry : s.doors.entrySet()) {
            BlockPos b = entry.getValue();
            if (Math.abs(pos.x - (b.getX() + 0.5)) < 0.9 && Math.abs(pos.z - (b.getZ() + 0.5)) < 0.7 && pos.y >= b.getY() - 0.5 && pos.y < b.getY() + 3) {
                return entry.getKey();
            }
        }
        return null;
    }

    private static void fill(ServerLevel level, BlockPos from, BlockPos to, BlockState state) {
        for (BlockPos p : BlockPos.betweenClosed(from, to)) {
            if (!level.getBlockState(p).isAir() || !state.isAir()) {
                level.setBlock(p, state, Block.UPDATE_CLIENTS);
            }
        }
    }

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }
}
