#!/usr/bin/env python3
"""The NOIRM world type's data (world wave 1). Run from the repo root:  python3 tools/landgen/gen_lands.py

Writes (under src/main/resources/data/):
    noirm/worldgen/world_preset/noirm.json         the "NOIRM" world type (our generator; vanilla Nether and End)
    minecraft/tags/worldgen/world_preset/normal.json  lists it on the Create World screen
    noirm/worldgen/noise/land_seed.json            the noise the land map reads its seed from
    noirm/worldgen/density_function/lands/*.json   the land map's height, smoothness and spikiness in vanilla's terrain recipe
    noirm/worldgen/noise_settings/lands.json       vanilla's overworld recipe (caves, ores, aquifers) with our land shapes,
                                                   and our surface rules in front of vanilla's
    noirm/worldgen/biome/*.json                    our nine biomes (feature lists start from vanilla templates)
    noirm/worldgen/configured_feature, placed_feature   giant trees, rock spires, horn pillars, leaf plants, mushrooms, boulders
    noirm/worldgen/structure, structure_set        the planned settlements and Mount Myoboku's elders' seat
    minecraft/tags/worldgen/biome/*.json           our biomes in vanilla's tags (overworld, strongholds, forests...)

The vanilla templates in tools/landgen/vanilla/ were dumped from Minecraft 1.20.1's built-in data.
Numbers you may want to tune: the BIOMES table (colours, spawns) and FEATURES (how often).
"""
import copy
import json
import os

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
DATA = os.path.join(ROOT, "src/main/resources/data")
VANILLA = os.path.join(HERE, "vanilla")


def write(path, obj):
    full = os.path.join(DATA, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, "w") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")


def vanilla(name):
    with open(os.path.join(VANILLA, name)) as f:
        return json.load(f)


def land(channel):
    return {"type": "noirm:land", "noise": "noirm:land_seed", "channel": channel}


# ------------------------------------------------------------------ the terrain recipe
write("noirm/worldgen/noise/land_seed.json", {"firstOctave": -7, "amplitudes": [1.0]})
for ch in ("offset", "factor", "jaggedness"):
    write(f"noirm/worldgen/density_function/lands/{ch}.json", {"type": "minecraft:flat_cache", "argument": {"type": "minecraft:cache_2d", "argument": land(ch)}})
write("noirm/worldgen/density_function/lands/depth.json", {
    "type": "minecraft:add",
    "argument1": {"type": "minecraft:y_clamped_gradient", "from_y": -64, "to_y": 320, "from_value": 1.5, "to_value": -1.5},
    "argument2": "noirm:lands/offset"})
write("noirm/worldgen/density_function/lands/sloped_cheese.json", {
    "type": "minecraft:add",
    "argument1": {"type": "minecraft:mul", "argument1": 4.0, "argument2": {"type": "minecraft:quarter_negative", "argument": {
        "type": "minecraft:mul",
        "argument1": {"type": "minecraft:add", "argument1": "noirm:lands/depth", "argument2": {
            "type": "minecraft:mul", "argument1": "noirm:lands/jaggedness", "argument2": {
                "type": "minecraft:half_negative", "argument": {"type": "minecraft:noise", "noise": "minecraft:jagged", "xz_scale": 1500.0, "y_scale": 0.0}}}},
        "argument2": "noirm:lands/factor"}}},
    "argument2": "minecraft:overworld/base_3d_noise"})


def swap(node, mapping):
    if isinstance(node, str):
        return mapping.get(node, node)
    if isinstance(node, list):
        return [swap(n, mapping) for n in node]
    if isinstance(node, dict):
        return {k: swap(v, mapping) for k, v in node.items()}
    return node


settings = vanilla("overworld_noise_settings.json")
router = settings["noise_router"]
router["final_density"] = swap(router["final_density"], {"minecraft:overworld/sloped_cheese": "noirm:lands/sloped_cheese"})
router["initial_density_without_jaggedness"] = swap(router["initial_density_without_jaggedness"],
                                                    {"minecraft:overworld/depth": "noirm:lands/depth", "minecraft:overworld/factor": "noirm:lands/factor"})
router["depth"] = "noirm:lands/depth"
router["temperature"] = land("probe")  # the biome source and placements find the land map here
router["continents"] = land("continents")
settings["spawn_target"] = [{"temperature": [-1.0, 1.0], "humidity": [-1.0, 1.0], "continentalness": [0.3, 1.0], "erosion": [-1.0, 1.0],
                             "depth": 0.0, "weirdness": [-1.0, 1.0], "offset": 0.0}]


def biome_is(*names):
    return {"type": "minecraft:biome", "biome_is": [f"noirm:{n}" for n in names]}


def block(name):
    return {"type": "minecraft:block", "result_state": {"Name": name}}


def cond(test, then):
    return {"type": "minecraft:condition", "if_true": test, "then_run": then}


def seq(*rules):
    return {"type": "minecraft:sequence", "sequence": list(rules)}


def floor(offset=0, add=True):
    return {"type": "minecraft:stone_depth", "offset": offset, "surface_type": "floor", "add_surface_depth": add, "secondary_depth_range": 0}


def noise(lo, hi, name="minecraft:surface"):
    return {"type": "minecraft:noise_threshold", "noise": name, "min_threshold": lo, "max_threshold": hi}


def above(y):
    return {"type": "minecraft:y_above", "anchor": {"absolute": y}, "surface_depth_multiplier": 0, "add_stone_depth": False}


def nott(t):
    return {"type": "minecraft:not", "invert": t}


STEEP = {"type": "minecraft:steep"}
WATER_OK = {"type": "minecraft:water", "offset": -1, "surface_depth_multiplier": 0, "add_stone_depth": False}
UNDER_WATER = nott(WATER_OK)
ours = seq(
    # Wind: canyon walls in bands of coloured stone, red sand on the floors.
    cond(floor(0, False), cond(biome_is("wind_canyons"), cond(nott(STEEP), block("minecraft:red_sand")))),
    cond(above(62), cond(biome_is("wind_canyons"), {"type": "minecraft:bandlands"})),
    # Everything else only touches the top. The rules are asked for every block of stone, and "which biome is this?" is by far
    # the dearest question: asked behind the cheap one ("am I near the surface?") land is made about a third faster, block for block the same.
    cond(floor(8), seq(
    cond(biome_is("wind_dunes"), seq(
        cond(floor(2), block("minecraft:sand")),
        cond(floor(8), block("minecraft:sandstone")))),
    # Earth: stony waste, gravel down in the valleys, tuff streaks.
    cond(biome_is("earth_wastes"), cond(floor(0, False), seq(
        cond(STEEP, seq(cond(noise(0.3, 2.0), block("minecraft:tuff")), block("minecraft:stone"))),
        cond(nott(above(78)), cond(noise(-0.45, 2.0), block("minecraft:gravel"))),
        cond(noise(0.18, 2.0), block("minecraft:coarse_dirt")),
        cond(noise(-2.0, -0.32), block("minecraft:gravel")),
        cond(noise(-0.05, 0.05), block("minecraft:tuff"))))),
    # Lightning: storm-scarred peaks, dark scorched rock on the faces, burnt streaks on the slopes.
    cond(biome_is("lightning_peaks"), cond(floor(0, False), seq(
        cond(above(168), block("minecraft:snow_block")),
        cond(STEEP, seq(cond(noise(0.05, 2.0), block("minecraft:deepslate")), block("minecraft:stone"))),
        cond(noise(-0.09, 0.0), block("minecraft:blackstone")),
        cond(noise(0.6, 0.72), block("minecraft:smooth_basalt")),
        cond(above(142), cond(noise(-2.0, 0.1), block("minecraft:gravel"))),
        cond(noise(0.35, 2.0), block("minecraft:andesite"))))),
    # Mist: sandy shores, mud in the shallows (where the mangroves root).
    cond(biome_is("mist_isles"), cond(floor(0, False), cond(nott(above(65)), seq(
        cond(UNDER_WATER, cond(noise(-0.25, 2.0), block("minecraft:mud"))),
        block("minecraft:sand"))))),
    cond(biome_is("mist_sea"), cond(floor(1), seq(
        cond(above(57), cond(noise(-0.2, 2.0), block("minecraft:mud"))),
        cond(noise(0.3, 2.0), block("minecraft:clay")),
        cond(noise(-2.0, -0.3), block("minecraft:gravel")),
        block("minecraft:sand")))),
    cond(biome_is("myoboku"), cond(floor(0, False), cond(WATER_OK, seq(
        cond(STEEP, block("minecraft:smooth_sandstone")),
        cond(noise(0.32, 2.0), block("minecraft:moss_block")))))),
    # Fire: mossy river banks and beds.
    cond(biome_is("fire_river"), cond(floor(1), seq(
        cond(WATER_OK, block("minecraft:moss_block")),
        cond(noise(0.15, 2.0), block("minecraft:mossy_cobblestone")),
        cond(noise(-2.0, -0.35), block("minecraft:clay")),
        block("minecraft:gravel")))),
    cond(biome_is("fire_forest", "fire_giant_grove"), cond(floor(0, False), cond(WATER_OK, seq(
        cond(nott(above(66)), cond(noise(-0.4, 2.0), block("minecraft:moss_block"))),
        cond(biome_is("fire_giant_grove"), cond(noise(0.3, 2.0), block("minecraft:podzol"))))))),
    )),
)
settings["surface_rule"] = seq(ours, settings["surface_rule"])
write("noirm/worldgen/noise_settings/lands.json", settings)

# ------------------------------------------------------------------ the world preset
write("noirm/worldgen/world_preset/noirm.json", {"dimensions": {
    "minecraft:overworld": {"type": "minecraft:overworld", "generator": {
        "type": "noirm:lands", "biome_source": {"type": "noirm:lands"}, "settings": "noirm:lands"}},
    "minecraft:the_nether": {"type": "minecraft:the_nether", "generator": {
        "type": "minecraft:noise", "biome_source": {"type": "minecraft:multi_noise", "preset": "minecraft:nether"}, "settings": "minecraft:nether"}},
    "minecraft:the_end": {"type": "minecraft:the_end", "generator": {
        "type": "minecraft:noise", "biome_source": {"type": "minecraft:the_end"}, "settings": "minecraft:end"}}}})
write("minecraft/tags/worldgen/world_preset/normal.json", {"replace": False, "values": ["noirm:noirm"]})

# ------------------------------------------------------------------ features
def placed(feature, *placement):
    return {"feature": feature, "placement": list(placement)}


def rarity(n):
    return {"type": "minecraft:rarity_filter", "chance": n}


def count(n):
    return {"type": "minecraft:count", "count": n}


IN_SQUARE = {"type": "minecraft:in_square"}
BIOME = {"type": "minecraft:biome"}
DRY = {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0}


def heightmap(kind):
    return {"type": "minecraft:heightmap", "heightmap": kind}


def simple(name):
    return {"Name": name}


def spire(body, band, h0, h1, r0, r1):
    return {"type": "noirm:rock_spire", "config": {
        "body": {"type": "minecraft:weighted_state_provider", "entries": [{"weight": w, "data": simple(b)} for b, w in body]},
        "band": {"type": "minecraft:simple_state_provider", "state": simple(band)},
        "height": {"type": "minecraft:uniform", "value": {"min_inclusive": h0, "max_inclusive": h1}},
        "radius": {"type": "minecraft:uniform", "value": {"min_inclusive": r0, "max_inclusive": r1}}}}


def state(name, **props):
    out = {"Name": name}
    if props:
        out["Properties"] = props
    return out


def weighted(*entries):
    return {"type": "minecraft:weighted_state_provider", "entries": [{"weight": w, "data": simple(b)} for b, w in entries]}


def uniform(a, b):
    return {"type": "minecraft:uniform", "value": {"min_inclusive": a, "max_inclusive": b}}


def arch(palette, span, height, thick, flat=1.0):
    return {"type": "noirm:rock_arch", "config": {"palette": [simple(b) for b in palette], "span": uniform(*span), "height": uniform(*height),
                                                 "thickness": uniform(*thick), "flat": flat}}


def spire2(body, band, h, r, cap=0, ledge=0.0, vein=None, vein_chance=0.0):
    cfg = spire(body, band, h[0], h[1], r[0], r[1])
    cfg["config"].update({"cap": cap, "ledge": ledge})
    if vein:
        cfg["config"]["vein"] = weighted(*vein)
        cfg["config"]["vein_chance"] = vein_chance
    return cfg


WIND_BANDS = ["minecraft:red_sandstone", "minecraft:orange_terracotta", "minecraft:smooth_red_sandstone", "minecraft:terracotta",
              "minecraft:red_terracotta", "minecraft:yellow_terracotta", "minecraft:red_sandstone", "minecraft:white_terracotta"]
EARTH_BANDS = ["minecraft:stone", "minecraft:andesite", "minecraft:stone", "minecraft:tuff", "minecraft:cobblestone", "minecraft:andesite"]
FULGURITE = [("minecraft:tinted_glass", 3), ("minecraft:calcite", 2), ("minecraft:smooth_basalt", 1)]
CRYSTAL = [("minecraft:amethyst_block", 2), ("minecraft:copper_ore", 3), ("minecraft:iron_ore", 2), ("minecraft:calcite", 1)]

CONFIGURED = {
    "giant_tree": {"type": "noirm:giant_tree", "config": {}},
    "horn_pillar": {"type": "noirm:horn_pillar", "config": {}},
    "giant_leaf_plant": {"type": "noirm:giant_leaf_plant", "config": {}},
    "giant_mushroom": {"type": "noirm:giant_mushroom", "config": {}},
    "fallen_log": {"type": "noirm:fallen_log", "config": {}},
    "oasis": {"type": "noirm:oasis", "config": {}},
    "stilt_ruin": {"type": "noirm:stilt_ruin", "config": {}},
    "rock_spire_earth": spire2([("minecraft:stone", 3), ("minecraft:andesite", 2), ("minecraft:cobblestone", 1)], "minecraft:tuff", (14, 40), (2, 5),
                               vein=CRYSTAL, vein_chance=0.03),
    "rock_spire_earth_huge": spire2([("minecraft:stone", 3), ("minecraft:andesite", 2), ("minecraft:tuff", 1)], "minecraft:cobblestone",
                                    (42, 70), (5, 8), ledge=0.6, vein=CRYSTAL, vein_chance=0.04),
    "rock_spire_wind": spire2([("minecraft:red_sandstone", 3), ("minecraft:terracotta", 1)], "minecraft:orange_terracotta", (12, 34), (2, 4),
                              cap=2),
    "rock_spire_lightning": spire2([("minecraft:deepslate", 3), ("minecraft:stone", 2), ("minecraft:basalt", 1), ("minecraft:blackstone", 1)],
                                   "minecraft:calcite", (20, 48), (2, 4), ledge=0.5, vein=FULGURITE, vein_chance=0.06),
    "rock_arch_wind": arch(WIND_BANDS, (12, 20), (12, 24), (2, 4)),
    "stone_bridge": arch(EARTH_BANDS, (18, 26), (9, 16), (3, 4), flat=0.45),
    "fulgurite_vein": {"type": "noirm:cliff_vein", "config": {"vein": weighted(*FULGURITE), "length": uniform(6, 14)}},
    "crystal_vein": {"type": "noirm:cliff_vein", "config": {"vein": weighted(*CRYSTAL), "length": uniform(5, 12)}},
    "ledge_path_peaks": {"type": "noirm:ledge_path", "config": {"to_place": weighted(("minecraft:cobblestone", 3), ("minecraft:andesite", 2),
                                                                                        ("minecraft:stone", 2))}},
    "ledge_path_earth": {"type": "noirm:ledge_path", "config": {"to_place": weighted(("minecraft:cobblestone", 2), ("minecraft:gravel", 1),
                                                                                        ("minecraft:tuff", 1))}},
    "boulder_earth": {"type": "minecraft:forest_rock", "config": {"state": simple("minecraft:cobblestone")}},
    "boulder_andesite": {"type": "minecraft:forest_rock", "config": {"state": simple("minecraft:andesite")}},
    "mossy_rock": {"type": "minecraft:forest_rock", "config": {"state": simple("minecraft:mossy_cobblestone")}},
}
for name, cfg in CONFIGURED.items():
    write(f"noirm/worldgen/configured_feature/{name}.json", cfg)


def landmark(cell, salt, slot=0, weight=1, slots=1, chance=1.0):
    return {"type": "noirm:landmark", "cell": cell, "salt": salt, "slot": slot, "weight": weight, "slots": slots, "chance": chance}


def clear(margin):
    return {"type": "noirm:clear_of_plan", "margin": margin}


def water_depth(n):
    return {"type": "minecraft:surface_water_depth_filter", "max_water_depth": n}


def survives(block):
    return {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:would_survive", "state": simple(block)}}


LAND_PLACE = [IN_SQUARE, DRY, heightmap("OCEAN_FLOOR"), BIOME]
# Landmarks: one per cell of a biome's group (landmark), never on the plan's roads and villages (clear).
# Group salts: 101 fire forest, 102 giant grove, 201 dunes, 202 canyons, 301 mist, 401 peaks, 501 earth, 601 Myoboku.
PLACED = {
    "giant_tree_sparse": placed("noirm:giant_tree", landmark(2, 101, chance=0.5), *LAND_PLACE, clear(14)),
    "giant_tree_dense": placed("noirm:giant_tree", landmark(2, 102, chance=0.95), *LAND_PLACE, clear(14)),
    "fallen_log": placed("noirm:fallen_log", rarity(5), *LAND_PLACE, clear(4)),
    "fallen_log_grove": placed("noirm:fallen_log", rarity(3), *LAND_PLACE, clear(4)),
    "mossy_rock": placed("noirm:mossy_rock", rarity(8), *LAND_PLACE, clear(4)),
    "fire_trees": placed("minecraft:trees_birch_and_oak", count(3), IN_SQUARE, DRY, heightmap("OCEAN_FLOOR"), BIOME, clear(3)),
    "grove_trees": placed("minecraft:trees_birch_and_oak", count(1), IN_SQUARE, DRY, heightmap("OCEAN_FLOOR"), BIOME, clear(3)),
    "oasis": placed("noirm:oasis", landmark(4, 201, 0, 1, 4, 0.8), *LAND_PLACE, clear(16)),
    "rock_arch_dunes": placed("noirm:rock_arch_wind", landmark(4, 201, 1, 1, 4, 0.8), *LAND_PLACE, clear(16)),
    "rock_spire_wind": placed("noirm:rock_spire_wind", landmark(4, 201, 2, 2, 4, 0.8), *LAND_PLACE, clear(10)),
    "rock_arch_canyons": placed("noirm:rock_arch_wind", landmark(3, 202, 0, 1, 3, 0.9), *LAND_PLACE, clear(16)),
    "rock_spire_canyons": placed("noirm:rock_spire_wind", landmark(3, 202, 1, 2, 3, 0.9), *LAND_PLACE, clear(10)),
    "stilt_ruin": placed("noirm:stilt_ruin", landmark(3, 301, chance=0.8), IN_SQUARE, heightmap("OCEAN_FLOOR_WG"), BIOME,
                         clear(14)),
    "mist_trees": placed("minecraft:swamp_oak", count(1), IN_SQUARE, DRY, heightmap("OCEAN_FLOOR"), BIOME, survives("minecraft:oak_sapling"),
                         clear(3)),
    # Mangroves only in the shallows (the propagule would also take on dry grass).
    "mist_mangrove": placed("minecraft:mangrove", count(4), IN_SQUARE, water_depth(3), heightmap("OCEAN_FLOOR"), BIOME,
                            {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:matching_fluids", "fluids": "minecraft:water"}},
                            survives("minecraft:mangrove_propagule"), clear(4)),
    "rock_spire_lightning": placed("noirm:rock_spire_lightning", landmark(3, 401, chance=0.9), *LAND_PLACE, clear(10)),
    "ledge_path_peaks": placed("noirm:ledge_path_peaks", rarity(2), *LAND_PLACE, clear(6)),
    "fulgurite_vein": placed("noirm:fulgurite_vein", count(2), *LAND_PLACE),
    "rock_spire_earth": placed("noirm:rock_spire_earth", landmark(3, 501, 0, 2, 4, 0.9), *LAND_PLACE, clear(10)),
    "rock_spire_earth_huge": placed("noirm:rock_spire_earth_huge", landmark(3, 501, 2, 1, 4, 0.9), *LAND_PLACE, clear(16)),
    "stone_bridge": placed("noirm:stone_bridge", landmark(3, 501, 3, 1, 4, 0.9), *LAND_PLACE, clear(16)),
    "ledge_path_earth": placed("noirm:ledge_path_earth", rarity(3), *LAND_PLACE, clear(6)),
    "crystal_vein": placed("noirm:crystal_vein", count(2), *LAND_PLACE),
    "boulder_earth": placed("noirm:boulder_earth", rarity(2), *LAND_PLACE, clear(4)),
    "boulder_andesite": placed("noirm:boulder_andesite", rarity(4), *LAND_PLACE, clear(4)),
    # Mount Myoboku: one landmark per 2x2 chunks (a horn, a leaf plant or a mushroom) with meadows between,
    # plus a few lone leaf plants (their stalks take no room; the leaf is overhead). Horns may stand in the lakes.
    "horn_pillar": placed("noirm:horn_pillar", landmark(2, 601, 3, 1, 4, 0.85), IN_SQUARE, heightmap("OCEAN_FLOOR_WG"), BIOME, clear(16)),
    "giant_leaf_plant": placed("noirm:giant_leaf_plant", landmark(2, 601, 0, 2, 4, 0.85), *LAND_PLACE, clear(10)),
    "giant_leaf_plant_scatter": placed("noirm:giant_leaf_plant", rarity(3), *LAND_PLACE, clear(10)),
    "giant_mushroom": placed("noirm:giant_mushroom", landmark(2, 601, 2, 1, 4, 0.85), *LAND_PLACE, clear(10)),
}
for name, p in PLACED.items():
    write(f"noirm/worldgen/placed_feature/{name}.json", p)

# Our features go first in their step, always in this one order, so every biome's lists agree (Minecraft
# refuses biomes whose feature orders contradict each other).
ROCKS_ORDER = ["noirm:rock_spire_earth", "noirm:rock_spire_earth_huge", "noirm:rock_spire_wind", "noirm:rock_spire_canyons",
               "noirm:rock_spire_lightning", "noirm:stone_bridge", "noirm:rock_arch_dunes", "noirm:rock_arch_canyons", "noirm:oasis",
               "noirm:stilt_ruin", "noirm:ledge_path_peaks", "noirm:ledge_path_earth", "noirm:fulgurite_vein", "noirm:crystal_vein",
               "noirm:boulder_earth", "noirm:boulder_andesite", "noirm:mossy_rock", "noirm:horn_pillar"]
PLANTS_ORDER = ["noirm:giant_tree_dense", "noirm:giant_tree_sparse", "noirm:fallen_log_grove", "noirm:fallen_log", "noirm:fire_trees",
                "noirm:grove_trees", "noirm:mist_trees", "noirm:mist_mangrove", "noirm:giant_leaf_plant", "noirm:giant_leaf_plant_scatter", "noirm:giant_mushroom"]
LOCAL, VEGETAL = 2, 9

# Vanilla undergrowth lists (each a subsequence of a vanilla biome's own list, so the orders agree).
FOREST_FLOOR = ["minecraft:glow_lichen", "minecraft:forest_flowers", "minecraft:flower_default", "minecraft:patch_grass_forest",
                "minecraft:brown_mushroom_normal", "minecraft:red_mushroom_normal", "minecraft:patch_sugar_cane", "minecraft:patch_pumpkin"]
MIST_FLOOR = ["minecraft:glow_lichen", "minecraft:flower_swamp", "minecraft:patch_grass_normal",
              "minecraft:patch_waterlily", "minecraft:brown_mushroom_swamp", "minecraft:red_mushroom_swamp", "minecraft:patch_sugar_cane_swamp",
              "minecraft:seagrass_swamp"]
RIVER_FLOOR = ["minecraft:glow_lichen", "minecraft:patch_grass_normal", "minecraft:patch_waterlily", "minecraft:patch_sugar_cane_swamp",
               "minecraft:seagrass_swamp"]

# ------------------------------------------------------------------ biomes
# name: template, temperature, downfall, rain, colours (sky, fog, water, water fog, grass, foliage), rocks, plants, vegetal override
BIOMES = {
    "fire_forest": dict(t="forest", temp=0.8, down=0.8, sky=0x77A8FF, fog=0xC4DCF5, water=0x3F76E4, wfog=0x050533, grass=0x6BAF3A,
                        foliage=0x52A12C, rocks=["noirm:mossy_rock"], plants=["noirm:giant_tree_sparse", "noirm:fallen_log", "noirm:fire_trees"],
                        vegetal=FOREST_FLOOR),
    "fire_giant_grove": dict(t="forest", temp=0.8, down=0.9, sky=0x7FAEF5, fog=0xB8D4C8, water=0x3F76E4, wfog=0x050533, grass=0x4E9A2B,
                             foliage=0x3F8F22, rocks=["noirm:mossy_rock"],
                             plants=["noirm:giant_tree_dense", "noirm:fallen_log_grove", "noirm:grove_trees"], vegetal=FOREST_FLOOR),
    "fire_river": dict(t="forest", temp=0.8, down=0.9, sky=0x77A8FF, fog=0xC0DCD0, water=0x3E8C6A, wfog=0x0A2A20, grass=0x5BA83A,
                       foliage=0x4A9A2C, rocks=["noirm:mossy_rock"], plants=["noirm:fallen_log"], vegetal=RIVER_FLOOR),
    "wind_dunes": dict(t="desert", temp=2.0, down=0.0, rain=False, sky=0xA9C7E8, fog=0xF0D6A4, water=0x4FA3A0, wfog=0x153B3A,
                       rocks=["noirm:oasis", "noirm:rock_arch_dunes", "noirm:rock_spire_wind"], plants=[]),
    "wind_canyons": dict(t="badlands", temp=2.0, down=0.0, rain=False, sky=0xA6C2EA, fog=0xE8B482, water=0x4FA3A0, wfog=0x153B3A,
                         grass=0x90814D, foliage=0x9E814D, rocks=["noirm:rock_arch_canyons", "noirm:rock_spire_canyons"], plants=[]),
    "mist_isles": dict(t="forest", temp=0.6, down=0.9, sky=0x9DAEBC, fog=0xAAB8C2, water=0x3A6E8C, wfog=0x1F3A48, grass=0x5E9E7A,
                       foliage=0x4D8E6A, rocks=["noirm:stilt_ruin"], plants=["noirm:mist_trees", "noirm:mist_mangrove"],
                       vegetal=MIST_FLOOR),
    "mist_sea": dict(t="ocean", temp=0.5, down=0.9, sky=0x9DAEBC, fog=0xAAB8C2, water=0x3A6E8C, wfog=0x1F3A48, rocks=["noirm:stilt_ruin"],
                     plants=["noirm:mist_mangrove"]),
    "lightning_peaks": dict(t="windswept_hills", temp=0.2, down=0.9, sky=0x6E7E9E, fog=0x8C95AA, water=0x3D57D6, wfog=0x050533,
                            grass=0x7FA07A, foliage=0x6A9A6A,
                            rocks=["noirm:rock_spire_lightning", "noirm:ledge_path_peaks", "noirm:fulgurite_vein"], plants=[]),
    "earth_wastes": dict(t="windswept_gravelly_hills", temp=0.9, down=0.2, sky=0x9EB2C8, fog=0xCBC0AE, water=0x527E8C, wfog=0x1B2E33,
                         grass=0x939C5C, foliage=0x8A9A55,
                         rocks=["noirm:rock_spire_earth", "noirm:rock_spire_earth_huge", "noirm:stone_bridge", "noirm:ledge_path_earth",
                                "noirm:crystal_vein", "noirm:boulder_earth", "noirm:boulder_andesite"], plants=[]),
    "myoboku": dict(t="jungle", temp=0.85, down=0.9, sky=0x8FD2D4, fog=0xF2C8D0, water=0x3FC1C9, wfog=0x1E6F7A, grass=0x4CC28A,
                    foliage=0x3DBE8B, rocks=["noirm:horn_pillar"],
                    plants=["noirm:giant_leaf_plant", "noirm:giant_leaf_plant_scatter", "noirm:giant_mushroom"],
                    vegetal=["minecraft:glow_lichen", "minecraft:flower_warm", "minecraft:patch_grass_jungle", "minecraft:patch_sugar_cane",
                             "minecraft:vines"],
                    creature=[{"type": "noirm:myoboku_toad", "weight": 1, "minCount": 1, "maxCount": 1}], creature_chance=0.012),
}


def ordered(names, order):
    return [n for n in order if n in names]


for name, b in BIOMES.items():
    tpl = vanilla(f"biome_{b['t']}.json")
    out = copy.deepcopy(tpl)
    out["has_precipitation"] = b.get("rain", True)
    out["temperature"] = b["temp"]
    out["downfall"] = b["down"]
    fx = {"sky_color": b["sky"], "fog_color": b["fog"], "water_color": b["water"], "water_fog_color": b["wfog"],
          "mood_sound": tpl["effects"]["mood_sound"]}
    if "grass" in b:
        fx["grass_color"] = b["grass"]
        fx["foliage_color"] = b["foliage"]
    if "music" in tpl["effects"]:
        fx["music"] = tpl["effects"]["music"]
    out["effects"] = fx
    features = [list(step) for step in tpl["features"]]
    if "vegetal" in b:
        features[VEGETAL] = list(b["vegetal"])
    features[LOCAL] = ordered(b["rocks"], ROCKS_ORDER) + features[LOCAL]
    features[VEGETAL] = ordered(b["plants"], PLANTS_ORDER) + features[VEGETAL]
    out["features"] = features
    if "creature" in b:
        out["spawners"]["creature"] = b["creature"]
        out["creature_spawn_probability"] = b["creature_chance"]
    write(f"noirm/worldgen/biome/{name}.json", out)

OURS = [f"noirm:{n}" for n in BIOMES]
DRY_LAND = [f"noirm:{n}" for n in BIOMES if n not in ("mist_sea", "fire_river")]


def tag(path, values):
    write(path, {"replace": False, "values": values})


tag("minecraft/tags/worldgen/biome/is_overworld.json", OURS)
tag("minecraft/tags/worldgen/biome/stronghold_biased_to.json", DRY_LAND)
tag("minecraft/tags/worldgen/biome/has_structure/mineshaft.json", OURS)
tag("minecraft/tags/worldgen/biome/has_structure/stronghold.json", OURS)
tag("minecraft/tags/worldgen/biome/is_forest.json", ["noirm:fire_forest", "noirm:fire_giant_grove", "noirm:myoboku"])
tag("minecraft/tags/worldgen/biome/is_river.json", ["noirm:fire_river"])
tag("minecraft/tags/worldgen/biome/is_ocean.json", ["noirm:mist_sea"])
tag("minecraft/tags/worldgen/biome/is_mountain.json", ["noirm:lightning_peaks"])
tag("minecraft/tags/worldgen/biome/is_hill.json", ["noirm:earth_wastes"])
tag("minecraft/tags/worldgen/biome/spawns_warm_variant_frogs.json", ["noirm:myoboku"])
tag("minecraft/tags/worldgen/biome/has_structure/ruined_portal_standard.json", DRY_LAND)
tag("minecraft/tags/worldgen/biome/has_structure/ruined_portal_ocean.json", ["noirm:mist_sea"])
tag("minecraft/tags/worldgen/biome/has_structure/shipwreck.json", ["noirm:mist_sea"])
tag("minecraft/tags/worldgen/biome/has_structure/ocean_ruin_warm.json", ["noirm:mist_sea"])
tag("minecraft/tags/worldgen/biome/has_structure/desert_pyramid.json", ["noirm:wind_dunes"])
tag("minecraft/tags/worldgen/biome/has_structure/mineshaft_mesa.json", ["noirm:wind_canyons"])
tag("minecraft/tags/worldgen/biome/has_structure/buried_treasure.json", ["noirm:mist_isles"])
tag("minecraft/tags/worldgen/biome/is_badlands.json", ["noirm:wind_canyons"])
tag("minecraft/tags/worldgen/biome/is_jungle.json", ["noirm:myoboku"])

# ------------------------------------------------------------------ planned settlements
PLANNED = {
    # structure: (size, role, set salt)
    "land_capital": ("capital", "capital", 920335101),
    "land_town": ("town", "town", 920335102),
    "land_outpost": ("outpost", "outpost", 920335103),
    "land_checkpoint": ("outpost", "checkpoint", 920335104),
}
for name, (size, role, salt) in PLANNED.items():
    write(f"noirm/worldgen/structure/{name}.json", {
        "type": "noirm:ninja_village", "size": size, "planned": role, "biomes": "#minecraft:is_overworld",
        "step": "top_layer_modification", "terrain_adaptation": "beard_thin", "spawn_overrides": {}})
    write(f"noirm/worldgen/structure_set/{name}s.json", {
        "structures": [{"structure": f"noirm:{name}", "weight": 1}],
        "placement": {"type": "noirm:planned", "role": role, "salt": salt}})
write("noirm/worldgen/structure/land_capital_ward.json", {
    "type": "noirm:village_ward", "anchors": "noirm:land_capitals", "biomes": "#minecraft:is_overworld",
    "step": "top_layer_modification", "terrain_adaptation": "beard_thin", "spawn_overrides": {}})
write("noirm/worldgen/structure_set/land_capital_wards.json", {
    "structures": [{"structure": "noirm:land_capital_ward", "weight": 1}],
    "placement": {"type": "noirm:village_wards", "anchors": "noirm:land_capitals", "salt": 920335105}})
write("noirm/worldgen/structure/myoboku_elders.json", {
    "type": "noirm:myoboku_elders", "biomes": "#minecraft:is_overworld", "step": "surface_structures",
    "terrain_adaptation": "none", "spawn_overrides": {}})
write("noirm/worldgen/structure_set/myoboku_elders.json", {
    "structures": [{"structure": "noirm:myoboku_elders", "weight": 1}],
    "placement": {"type": "noirm:planned", "role": "elders", "salt": 920335106}})
print("wrote the NOIRM world type's data")
