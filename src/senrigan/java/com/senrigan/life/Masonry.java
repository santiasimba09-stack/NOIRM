package com.senrigan.life;

import com.noirm.world.lands.LandKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** The game's own old buildings, built with what the land they stand in has: its stone for cobble and bricks, its wood for oak. */
public final class Masonry {
    private static final Set<String> SHAPES = Set.of("", "_stairs", "_slab", "_wall", "_fence", "_fence_gate", "_door", "_trapdoor", "_planks", "_log", "_wood");
    /** For each land: rough stone, dressed stone, and the woods for oak and dark oak. */
    private static final Map<LandKind, String[]> OF = new EnumMap<>(LandKind.class);
    private static final Map<LandKind, Map<Block, Block>> SWAPS = new EnumMap<>(LandKind.class);

    static {
        String[] dark = {"cobbled_deepslate", "deepslate_brick", "spruce", "spruce"};
        OF.put(LandKind.WIND, new String[] {"sandstone", "cut_sandstone", "acacia", "acacia"});
        OF.put(LandKind.WATER, new String[] {"mossy_cobblestone", "mossy_stone_brick", "spruce", "spruce"});
        OF.put(LandKind.RAIN, new String[] {"mossy_cobblestone", "mossy_stone_brick", "mangrove", "dark_oak"});
        OF.put(LandKind.LIGHTNING, dark);
        OF.put(LandKind.EARTH, new String[] {"granite", "mud_brick", "acacia", "dark_oak"});
        OF.put(LandKind.IRON, new String[] {"andesite", "deepslate_brick", "spruce", "spruce"});
        OF.put(LandKind.FROST, new String[] {"diorite", "stone_brick", "spruce", "spruce"});
        OF.put(LandKind.TEA, new String[] {"mossy_cobblestone", "stone_brick", "bamboo", "spruce"});
        OF.put(LandKind.GRASS, new String[] {"cobblestone", "stone_brick", "bamboo", "spruce"});
        OF.put(LandKind.HOT_WATER, new String[] {"granite", "brick", "spruce", "mangrove"});
        OF.put(LandKind.SOUND, dark);
        OF.put(LandKind.FIRE, new String[] {"mossy_cobblestone", "stone_brick", "spruce", "dark_oak"});
        OF.put(LandKind.WHIRLPOOL, new String[] {"mossy_cobblestone", "mossy_stone_brick", "spruce", "mangrove"});
    }

    private Masonry() {}

    private static Map<Block, Block> swaps(LandKind land) {
        synchronized (SWAPS) {
            return SWAPS.computeIfAbsent(land, k -> {
                Map<Block, Block> out = new IdentityHashMap<>();
                String[] to = OF.get(k);
                for (Block b : BuiltInRegistries.BLOCK) {
                    ResourceLocation id = BuiltInRegistries.BLOCK.getKey(b);
                    if (!id.getNamespace().equals("minecraft")) {
                        continue;
                    }
                    String name = id.getPath();
                    String[][] from = {{"cobblestone", to[0]}, {"stone_brick", to[1]}, {"dark_oak", to[3]}, {"oak", to[2]}};
                    for (String[] f : from) {
                        String rest = name.startsWith(f[0]) ? name.substring(f[0].length()) : null;
                        if (rest == null) {
                            continue;
                        }
                        String base = f[1];
                        if (rest.equals("s") && f[0].equals("stone_brick")) { // whole blocks of brick end in s
                            rest = base.equals("cut_sandstone") ? "" : "s";
                        } else if (!SHAPES.contains(rest)) {
                            continue;
                        }
                        if (base.equals("cut_sandstone") && (rest.equals("_stairs") || rest.equals("_wall"))) {
                            base = "sandstone";
                        }
                        if (base.equals("bamboo") && (rest.equals("_log") || rest.equals("_wood"))) {
                            base = "stripped_bamboo_block";
                            rest = "";
                        }
                        Block b2 = BuiltInRegistries.BLOCK.get(new ResourceLocation(base + rest));
                        if (b2 != Blocks.AIR && b2 != b) {
                            out.put(b, b2);
                        }
                        break;
                    }
                }
                return out;
            });
        }
    }

    /** Rebuilds what stands in this chunk. */
    public static void dress(WorldGenLevel level, ChunkPos chunk, StructureManager structures, LandKind land) {
        if (!OF.containsKey(land)) {
            return;
        }
        var names = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (var start : structures.startsForStructure(chunk, s -> {
            ResourceLocation id = names.getKey(s);
            return id != null && id.getNamespace().equals("minecraft") && !id.getPath().startsWith("ruined_portal") && !id.getPath().equals("stronghold") && !id.getPath().startsWith("shipwreck");
        })) {
            Map<Block, Block> to = swaps(land);
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            for (var piece : start.getPieces()) {
                BoundingBox b = piece.getBoundingBox();
                for (int x = Math.max(b.minX(), chunk.getMinBlockX()); x <= Math.min(b.maxX(), chunk.getMaxBlockX()); x++) {
                    for (int z = Math.max(b.minZ(), chunk.getMinBlockZ()); z <= Math.min(b.maxZ(), chunk.getMaxBlockZ()); z++) {
                        for (int y = b.minY(); y <= b.maxY(); y++) {
                            BlockState was = level.getBlockState(at.set(x, y, z));
                            Block now = to.get(was.getBlock());
                            if (now != null) {
                                level.setBlock(at, like(was, now.defaultBlockState()), 2 | 16);
                            }
                        }
                    }
                }
            }
        }
    }

    private static BlockState like(BlockState was, BlockState now) {
        for (Property<?> p : was.getProperties()) {
            now = copy(was, now, p);
        }
        return now;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState was, BlockState now, Property<T> p) {
        return now.hasProperty(p) ? now.setValue(p, was.getValue(p)) : now;
    }
}
