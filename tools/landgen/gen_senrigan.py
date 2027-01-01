#!/usr/bin/env python3
"""Senrigan's world data (the new land). Run from the repo root:  python3 tools/landgen/gen_senrigan.py

Writes under src/senrigan/resources/data/: the "Senrigan" world type, its height (y -64 to 512), the small noise recipe that
carries the land's seed, one biome per kind of country (COUNTRY below: colours, animals), the shared ones (EXTRA: seas,
rivers, coasts, snow) and the tags that put vanilla's structures in them. The ground, trees and plants themselves are code
(com.senrigan.world.Builder, Painter, Flora), so the biomes only hold ores, water plants, colours and animals. Also what old
chests hold, what the new animals drop and what a monkey gives for fruit (LOOT).
"""
import json
import os

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
DATA = os.path.join(ROOT, "src/senrigan/resources/data")


def write(path, obj):
    full = os.path.join(DATA, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, "w") as f:
        json.dump(obj, f, indent=1)
        f.write("\n")


# ------------------------------------------------------------------ height, noise recipe, world type
dim = {"ultrawarm": False, "natural": True, "coordinate_scale": 1.0, "has_skylight": True, "has_ceiling": False, "ambient_light": 0.0,
       "piglin_safe": False, "bed_works": True, "respawn_anchor_works": False, "has_raids": True, "logical_height": 576, "min_y": -64,
       "height": 576, "infiniburn": "#minecraft:infiniburn_overworld", "effects": "minecraft:overworld",
       "monster_spawn_light_level": {"type": "minecraft:uniform", "value": {"min_inclusive": 0, "max_inclusive": 7}},
       "monster_spawn_block_light_limit": 0}
write("senrigan/dimension_type/land.json", dim)


def land(channel, kind):
    return {"type": "noirm:land", "noise": "noirm:land_seed", "channel": channel, "map": kind}


zero = 0.0
# A world remembers the name of its recipe: "land" is the first make of land (worlds from before 0.68.0), "land2" the one new worlds get.
for name, kind in (("land", "senrigan"), ("land2", "senrigan2")):
    write("senrigan/worldgen/noise_settings/" + name + ".json", {
        "sea_level": 63, "disable_mob_generation": False, "aquifers_enabled": False, "ore_veins_enabled": False, "legacy_random_source": False,
        "default_block": {"Name": "minecraft:stone"}, "default_fluid": {"Name": "minecraft:water", "Properties": {"level": "0"}},
        "noise": {"min_y": -64, "height": 576, "size_horizontal": 1, "size_vertical": 2}, "spawn_target": [],
        "surface_rule": {"type": "minecraft:block", "result_state": {"Name": "minecraft:stone"}},
        "noise_router": {"barrier": zero, "fluid_level_floodedness": zero, "fluid_level_spread": zero, "lava": zero, "temperature": land("probe", kind),
                         "vegetation": zero, "continents": land("continents", kind), "erosion": zero, "depth": zero, "ridges": zero,
                         "initial_density_without_jaggedness": zero, "final_density": zero, "vein_toggle": zero, "vein_ridged": zero, "vein_gap": zero}})
write("senrigan/worldgen/world_preset/senrigan.json", {"dimensions": {
    "minecraft:overworld": {"type": "senrigan:land", "generator": {
        "type": "senrigan:land", "biome_source": {"type": "senrigan:land"}, "settings": "senrigan:land2"}},
    "minecraft:the_nether": {"type": "minecraft:the_nether", "generator": {
        "type": "minecraft:noise", "biome_source": {"type": "minecraft:multi_noise", "preset": "minecraft:nether"}, "settings": "minecraft:nether"}},
    "minecraft:the_end": {"type": "minecraft:the_end", "generator": {
        "type": "minecraft:noise", "biome_source": {"type": "minecraft:the_end"}, "settings": "minecraft:end"}}}})
write("minecraft/tags/worldgen/world_preset/normal.json", {"replace": False, "values": ["senrigan:senrigan"]})

# ------------------------------------------------------------------ biomes
ORES = ["minecraft:ore_dirt", "minecraft:ore_gravel", "minecraft:ore_granite_upper", "minecraft:ore_granite_lower", "minecraft:ore_diorite_upper",
        "minecraft:ore_diorite_lower", "minecraft:ore_andesite_upper", "minecraft:ore_andesite_lower", "minecraft:ore_tuff",
        "minecraft:ore_coal_upper", "minecraft:ore_coal_lower", "minecraft:ore_iron_upper", "minecraft:ore_iron_middle", "minecraft:ore_iron_small",
        "minecraft:ore_gold", "minecraft:ore_gold_lower", "minecraft:ore_redstone", "minecraft:ore_redstone_lower", "minecraft:ore_diamond",
        "minecraft:ore_diamond_large", "minecraft:ore_diamond_buried", "minecraft:ore_lapis", "minecraft:ore_lapis_buried"]
AFTER = ["minecraft:ore_copper", "minecraft:ore_copper_large", "minecraft:underwater_magma"]


def mob(kind, w, a, b):
    return {"type": kind if ":" in kind else "minecraft:" + kind, "weight": w, "minCount": a, "maxCount": b}


MONSTERS = [mob("spider", 100, 4, 4), mob("zombie", 95, 4, 4), mob("zombie_villager", 5, 1, 1), mob("skeleton", 100, 4, 4), mob("creeper", 100, 4, 4),
            mob("slime", 100, 4, 4), mob("enderman", 10, 1, 4), mob("witch", 5, 1, 1)]
FARM = [mob("sheep", 12, 4, 7), mob("pig", 10, 4, 4), mob("chicken", 10, 4, 4), mob("cow", 8, 4, 7)]
WOLF, HORSE, DONKEY = mob("wolf", 5, 4, 4), mob("horse", 6, 3, 7), mob("donkey", 1, 1, 3)
RABBIT, FOX, GOAT = mob("rabbit", 6, 2, 3), mob("fox", 6, 2, 4), mob("goat", 9, 3, 6)
BOAR, TANUKI, MONKEY = mob("senrigan:boar", 8, 3, 5), mob("senrigan:tanuki", 5, 1, 2), mob("senrigan:monkey", 6, 4, 7)
SALAMANDER, CENTIPEDE = mob("senrigan:giant_salamander", 5, 1, 1), mob("senrigan:giant_centipede", 60, 1, 1)
# The new land's own animals, by country (added to the rows below).
WILD = {"leaf_forest": [BOAR, TANUKI, MONKEY], "elder_forest": [BOAR, TANUKI, MONKEY], "maple_hills": [BOAR, TANUKI, MONKEY], "green_plains": [BOAR], "river_woods": [BOAR, TANUKI, SALAMANDER],
        "mist_isles": [TANUKI, BOAR], "pine_stacks": [MONKEY], "tide_marsh": [SALAMANDER, TANUKI], "stone_forest": [MONKEY, BOAR], "high_grass": [BOAR], "rain_lakes": [mob("senrigan:giant_salamander", 14, 1, 2), TANUKI],
        "grass_sea": [BOAR], "cascades": [MONKEY, TANUKI, SALAMANDER], "terraces": [BOAR, TANUKI], "river_meadows": [TANUKI, SALAMANDER], "steam_springs": [mob("senrigan:monkey", 24, 5, 8), TANUKI],
        "frost_pines": [mob("senrigan:monkey", 5, 4, 6)], "tea_hills": [TANUKI, MONKEY, BOAR], "wave_isles": [MONKEY], "whirl_ruins": [TANUKI, MONKEY], "far_jungle": [MONKEY, BOAR],
        "far_taiga": [BOAR], "far_plains": [BOAR]}

# country: temperature, downfall, sky, fog, water, water fog, grass, foliage, animals
FIRE, WIND, SEA_ = 0x7AB2FF, 0x9CC8F2, 0x9FC3D8
COUNTRY = {
    "leaf_forest": (.8, .8, 0x74AEFF, 0xC6E0F8, 0x3E86D8, 0x0A2A4A, 0x72B83C, 0x58A62E, FARM + [WOLF, FOX]),
    "elder_forest": (.75, .9, 0x7FAEE8, 0xA9C8B4, 0x2F7D86, 0x0A2E2C, 0x4C9A34, 0x3B8A2A, [WOLF, FOX, RABBIT]),
    "maple_hills": (.6, .7, 0x86B4F4, 0xE8D8C4, 0x4A86C8, 0x14304A, 0xA8A044, 0xD8662A, FARM + [FOX, HORSE]),
    "green_plains": (.8, .5, 0x78B4FF, 0xCCE4FA, 0x4490E4, 0x0C2C50, 0x86C24A, 0x6CB038, FARM + [HORSE, DONKEY]),
    "river_woods": (.8, .9, 0x7CB2F8, 0xC2DED8, 0x3C96A8, 0x0C3638, 0x66B446, 0x54A43C, FARM + [mob("frog", 6, 2, 4)]),
    "great_dunes": (2, 0, 0x86BCF0, 0xF4DDB2, 0x36A8AC, 0x10484A, 0xC2B460, 0xA8A048, [RABBIT, mob("camel", 4, 1, 3)]),
    "mesas": (2, 0, 0x84B4EC, 0xF0C89C, 0x3EA2A4, 0x10444A, 0xB4A050, 0xA09448, [RABBIT, GOAT]),
    "salt_flats": (2, 0, 0x96CCF6, 0xF4EEE2, 0x6CC8CC, 0x1E5A60, 0xBEB878, 0xA6A062, [RABBIT]),
    "wind_rocks": (2, 0, 0x8ABEF0, 0xF0D8AC, 0x3EA6A6, 0x10484A, 0xBCA858, 0xA49A4C, [RABBIT, GOAT]),
    "thorn_steppe": (1.6, .2, 0x8CBCF0, 0xEADEBC, 0x4898A8, 0x143C44, 0xC0B254, 0xA8A448, [HORSE, DONKEY, mob("sheep", 10, 3, 6), GOAT]),
    "mist_isles": (.6, .95, 0x9CB4C4, 0xB4C4CC, 0x3A7E92, 0x16404A, 0x5CA878, 0x489868, [mob("chicken", 8, 3, 4), mob("pig", 6, 2, 4), FOX]),
    "pine_stacks": (.55, .95, 0x9AB2C6, 0xB8C8D0, 0x32788E, 0x143C48, 0x62A474, 0x468C62, [GOAT, FOX, mob("parrot", 3, 1, 2)]),
    "tide_marsh": (.7, 1, 0x96AEBE, 0xAEC0C4, 0x4A8078, 0x1E3C36, 0x72A262, 0x5E9254, [mob("frog", 10, 2, 5), mob("chicken", 6, 2, 4)]),
    "storm_peaks": (.18, .9, 0x6C86B0, 0x98A6BC, 0x3A64C4, 0x0A1C46, 0x86A488, 0x6E967A, [GOAT, mob("llama", 5, 3, 5)]),
    "cloud_meadows": (.4, .8, 0x74A6EC, 0xC4D6EA, 0x4080DC, 0x0C2C54, 0x86BE78, 0x6EAC68, [mob("sheep", 12, 4, 7), GOAT, HORSE, RABBIT]),
    "grey_steppe": (.45, .5, 0x82A2CC, 0xBCC8D4, 0x4674C0, 0x122A4E, 0xA2A97C, 0x8A9A6C, [HORSE, mob("sheep", 10, 3, 6), WOLF]),
    "rock_wastes": (.9, .2, 0x90B4DC, 0xDCD2C0, 0x4A8696, 0x16363E, 0xA2A25C, 0x92964E, [GOAT, RABBIT, mob("llama", 5, 2, 5)]),
    "stone_forest": (.85, .7, 0x86B0DC, 0xCCD8CC, 0x44909C, 0x143A40, 0x7CAC58, 0x68A04C, [GOAT, FOX, mob("sheep", 8, 3, 5)]),
    "red_badlands": (1.8, 0, 0x8CB0E0, 0xEACAA8, 0x4E929A, 0x1A3E42, 0xAE9850, 0x9E8C48, [RABBIT, GOAT]),
    "high_grass": (.8, .4, 0x82B0EA, 0xDAE0D0, 0x4488BE, 0x12324A, 0xB6B452, 0x9CA648, FARM + [HORSE, DONKEY]),
    "rain_lakes": (.7, 1, 0x8294A4, 0x9CACB4, 0x4A7480, 0x1E343A, 0x5E9468, 0x4C845A, [mob("frog", 10, 2, 5), mob("chicken", 6, 2, 4), mob("pig", 6, 2, 4)]),
    "iron_snow": (-.4, .7, 0x8EAACC, 0xDCE4EC, 0x3E68B0, 0x122448, 0x92AC94, 0x7A9C84, [WOLF, GOAT, RABBIT, FOX]),
    "grass_sea": (.8, .6, 0x78B6FF, 0xD0E8F4, 0x4694DC, 0x0E3054, 0x98CC48, 0x7CBA38, FARM + [HORSE, HORSE]),
    "cascades": (.75, 1, 0x7AB4F0, 0xC4E4E0, 0x34A6B4, 0x0C4248, 0x5CB650, 0x48A644, [mob("parrot", 4, 1, 2), FOX, mob("sheep", 8, 3, 5)]),
    "terraces": (.8, .8, 0x80B4EE, 0xDCE2C8, 0x5CA4A0, 0x1E4642, 0x9CB846, 0x82A83A, FARM),
    "river_meadows": (.8, .8, 0x78B4F8, 0xC8E2E4, 0x3A98C4, 0x0C3448, 0x78BE56, 0x62AE48, FARM + [HORSE, mob("frog", 4, 2, 3)]),
    "steam_springs": (.9, .6, 0x92B4D0, 0xE2D8D0, 0x3CB6B0, 0x12524E, 0x9AA458, 0x86964C, [mob("sheep", 8, 3, 5), FOX, GOAT]),
    "frost_pines": (-.2, .8, 0x88ACD6, 0xD4E0EA, 0x3C70BC, 0x10264C, 0x84A88E, 0x6C987C, [WOLF, FOX, RABBIT, mob("sheep", 8, 3, 5)]),
    "tea_hills": (.8, .7, 0x7CB6F4, 0xD8E8D0, 0x4698C0, 0x123A48, 0x74BC48, 0x5EAC3A, FARM + [mob("panda", 1, 1, 2)]),
    "wave_isles": (.85, .8, 0x7CBEFA, 0xCCE6F0, 0x2EA4C8, 0x0A3C50, 0x78BE5E, 0x60AE50, [mob("chicken", 10, 3, 4), mob("pig", 8, 3, 4), mob("parrot", 4, 1, 2)]),
    "whirl_ruins": (.75, .8, 0x86ACD4, 0xD6CCC8, 0x2E8CAA, 0x0C3644, 0x86A262, 0xB2563E, [FOX, RABBIT, mob("cat", 2, 1, 2)]),
    "far_jungle": (.95, .9, 0x78C0F0, 0xC2E2C8, 0x2EA890, 0x0C443A, 0x52C040, 0x38B02C, [mob("parrot", 40, 1, 2), mob("ocelot", 2, 1, 3), mob("panda", 1, 1, 2)]),
    "far_savanna": (2, 0, 0x88BCF0, 0xE8DCB6, 0x4498AE, 0x143C46, 0xC2B64E, 0xB0AA42, FARM + [HORSE, DONKEY, mob("llama", 8, 4, 4)]),
    "far_taiga": (.25, .8, 0x7EA8E8, 0xC2D2DC, 0x3E70B4, 0x102A4C, 0x86B783, 0x68A464, [WOLF, FOX, RABBIT, mob("sheep", 8, 3, 5)]),
    "far_plains": (.8, .4, 0x78B4FF, 0xCCE0F4, 0x3F80E4, 0x0C2850, 0x91BD59, 0x77AB2F, FARM + [HORSE, DONKEY]),
    "far_ash": (1.4, 0, 0x7C8088, 0x9A928E, 0x54706E, 0x1E2E2E, 0x8E8A6A, 0x7E7A5C, [RABBIT]),
    "far_snow": (-.5, .5, 0x90B2DC, 0xE0E8F0, 0x3C64B4, 0x102048, 0x8CB09C, 0x74A08A, [WOLF, FOX, mob("polar_bear", 2, 1, 2), RABBIT]),
}
FISH = {"sea": [mob("cod", 15, 3, 6), mob("salmon", 6, 1, 5)], "sea_warm": [mob("tropical_fish", 25, 8, 8), mob("pufferfish", 5, 1, 3)],
        "sea_cold": [mob("salmon", 15, 1, 5), mob("cod", 10, 3, 6)], "sea_mist": [mob("cod", 12, 3, 6), mob("salmon", 8, 1, 5)],
        "river": [mob("salmon", 5, 1, 5)], "river_cold": [mob("salmon", 5, 1, 5)]}
EXTRA = {
    "sea": (.5, .5, 0x78B2F8, 0xC4DEF4, 0x2E7CD6, 0x0A2850, 0x7CB85A, 0x62A84A, []),
    "sea_warm": (.8, .5, 0x82C0FA, 0xCCE8F4, 0x28AECC, 0x0C4A5E, 0x8CC05A, 0x74B04A, []),
    "sea_cold": (.1, .5, 0x86A8D4, 0xD0DEE8, 0x3A62B0, 0x101E44, 0x84A890, 0x6C987C, []),
    "sea_mist": (.5, .9, 0x9AB0BE, 0xB2C2CA, 0x32708A, 0x143844, 0x64A476, 0x509464, []),
    "coast": (.8, .4, 0x7AB6FC, 0xCEE4F2, 0x349CD0, 0x0C3A54, 0x86C05A, 0x6EB04A, [mob("turtle", 5, 2, 5)]),
    "coast_cold": (.05, .3, 0x88AAD4, 0xD2DEE6, 0x3A6AB4, 0x102448, 0x86AA8E, 0x6E9A7C, []),
    "river": (.6, .7, 0x7AB2F6, 0xC4DEE8, 0x3A90C8, 0x0C324A, 0x74B850, 0x5EA842, []),
    "river_cold": (-.1, .7, 0x88AAD2, 0xD0DCE6, 0x3A68B0, 0x102246, 0x88AC92, 0x709C80, []),
    "snow_peaks": (-.7, .9, 0x84A8DC, 0xD8E4F0, 0x3A60B4, 0x0E1E48, 0x8CAC98, 0x74A088, [GOAT]),
}
HERBS = {  # NOIRM's herbs grow where their old lands' countries are
    "bloodleaf": ["leaf_forest", "elder_forest", "maple_hills", "river_woods"], "ashthorn": ["great_dunes", "mesas", "wind_rocks", "thorn_steppe", "red_badlands", "far_ash"],
    "mistcap": ["mist_isles", "pine_stacks", "tide_marsh", "rain_lakes", "wave_isles"], "ironmillet": ["rock_wastes", "high_grass", "stone_forest", "grey_steppe"],
    "moonroot": ["storm_peaks", "cloud_meadows", "frost_pines", "iron_snow", "far_taiga"], "rice": ["terraces", "river_meadows", "green_plains", "tea_hills"]}


def biome(name, row):
    temp, down, sky, fog, water, wfog, grass, foliage, animals = row
    animals = animals + WILD.get(name, [])
    wet = name in FISH
    plants = ["minecraft:glow_lichen"]
    if wet:
        plants += {"sea": ["minecraft:seagrass_normal", "minecraft:kelp_cold"], "sea_warm": ["minecraft:warm_ocean_vegetation", "minecraft:seagrass_warm", "minecraft:sea_pickle"],
                   "sea_cold": ["minecraft:seagrass_cold", "minecraft:kelp_cold"], "sea_mist": ["minecraft:seagrass_normal", "minecraft:kelp_cold"],
                   "river": ["minecraft:seagrass_river"], "river_cold": []}[name]
    elif name in ("rain_lakes", "tide_marsh"):
        plants += ["minecraft:seagrass_swamp"]
    features = [[], ["minecraft:lake_lava_underground"], ["minecraft:amethyst_geode"], ["minecraft:monster_room", "minecraft:monster_room_deep"], [], [],
                ORES + AFTER + ["minecraft:disk_sand", "minecraft:disk_clay", "minecraft:disk_gravel"] if wet else ORES + AFTER, [], [], plants, ["minecraft:freeze_top_layer"]]
    sky_spawns = {"monster": list(MONSTERS), "creature": animals, "ambient": [mob("bat", 10, 8, 8)], "axolotls": [],
                  "underground_water_creature": [mob("glow_squid", 10, 4, 6)], "water_creature": [mob("squid", 2 if name in ("river", "river_cold") else 10, 1, 4)] if wet or "lakes" in name else [],
                  "water_ambient": FISH.get(name, [mob("salmon", 5, 1, 4)] if name in ("rain_lakes", "river_meadows", "tide_marsh") else []), "misc": []}
    if name == "elder_forest":
        sky_spawns["monster"].append(CENTIPEDE)
    if name == "sea_warm":
        sky_spawns["water_creature"].append(mob("dolphin", 2, 1, 2))
    if temp >= 1.8:
        sky_spawns["monster"] = [mob("husk", 80, 4, 4) if m["type"] == "minecraft:zombie" else m for m in MONSTERS]
    if temp < 0:
        sky_spawns["monster"] = [mob("stray", 80, 4, 4) if m["type"] == "minecraft:skeleton" else m for m in MONSTERS]
    if wet:
        sky_spawns["monster"] = sky_spawns["monster"] + [mob("drowned", 5 if name.startswith("sea") else 60, 1, 1)]
    write(f"senrigan/worldgen/biome/{name}.json", {
        "has_precipitation": temp < 1.5, "temperature": temp, "downfall": down,
        "effects": {"sky_color": sky, "fog_color": fog, "water_color": water, "water_fog_color": wfog, "grass_color": grass, "foliage_color": foliage,
                    "mood_sound": {"sound": "minecraft:ambient.cave", "tick_delay": 6000, "block_search_extent": 8, "offset": 2.0}},
        "carvers": {}, "features": features, "spawners": sky_spawns, "spawn_costs": {}, **({"creature_spawn_probability": .05} if name == "coast" else {})})


for n, r in {**COUNTRY, **EXTRA}.items():
    biome(n, r)

ALL = [f"senrigan:{n}" for n in {**COUNTRY, **EXTRA}]
ids = lambda *n: [f"senrigan:{x}" for x in n]
DRY = ids(*COUNTRY)
FORESTS = ids("leaf_forest", "elder_forest", "maple_hills", "river_woods", "tea_hills", "stone_forest", "mist_isles")
DESERTS = ids("great_dunes", "salt_flats", "wind_rocks")
SNOWY = ids("iron_snow", "frost_pines", "far_snow")


def tag(name, values):
    write(f"minecraft/tags/worldgen/biome/{name}.json", {"replace": False, "values": values})


tag("is_overworld", ALL)
tag("stronghold_biased_to", DRY)
tag("is_forest", FORESTS)
tag("is_river", ids("river", "river_cold"))
tag("is_ocean", ids("sea", "sea_warm", "sea_cold", "sea_mist"))
tag("is_beach", ids("coast", "coast_cold"))
tag("is_mountain", ids("storm_peaks", "cloud_meadows", "snow_peaks"))
tag("is_hill", ids("rock_wastes", "grey_steppe"))
tag("is_badlands", ids("mesas", "red_badlands"))
tag("is_jungle", ids("far_jungle"))
tag("is_taiga", ids("far_taiga", "frost_pines"))
tag("is_savanna", ids("thorn_steppe", "far_savanna"))
tag("spawns_warm_variant_frogs", ids("far_jungle", "great_dunes", "river_woods"))
tag("spawns_cold_variant_frogs", SNOWY)
tag("spawns_snow_foxes", SNOWY)
tag("spawns_white_rabbits", SNOWY)
tag("spawns_gold_rabbits", DESERTS)
tag("allows_surface_slime_spawns", ids("tide_marsh", "rain_lakes"))
tag("water_on_map_outlines", ids("sea", "sea_warm", "sea_cold", "sea_mist", "river", "river_cold", "tide_marsh"))
hs = lambda n, v: tag("has_structure/" + n, v)
hs("mineshaft", DRY)
hs("mineshaft_mesa", ids("mesas", "red_badlands"))
hs("stronghold", DRY)
hs("ruined_portal_standard", [d for d in DRY if d not in DESERTS])
hs("ruined_portal_desert", DESERTS)
hs("ruined_portal_ocean", ids("sea", "sea_warm", "sea_cold", "sea_mist"))
hs("shipwreck", ids("sea", "sea_warm", "sea_cold", "sea_mist"))
hs("shipwreck_beached", ids("coast", "coast_cold"))
hs("ocean_ruin_warm", ids("sea_warm"))
hs("ocean_ruin_cold", ids("sea", "sea_cold", "sea_mist"))
hs("buried_treasure", ids("coast", "coast_cold"))
hs("desert_pyramid", DESERTS)
hs("jungle_temple", ids("far_jungle", "elder_forest"))
hs("igloo", SNOWY)
hs("swamp_hut", ids("tide_marsh", "rain_lakes"))
hs("pillager_outpost", ids("grey_steppe", "thorn_steppe", "high_grass", "green_plains", "far_plains", "far_savanna", "far_taiga", "rock_wastes"))
hs("woodland_mansion", ids("elder_forest"))
hs("ocean_monument", ids("sea", "sea_cold"))
hs("trail_ruins", ids("maple_hills", "far_taiga", "far_jungle", "cascades", "whirl_ruins"))
# NOIRM's own hidden places (its tags already hold vanilla's forests, taigas, jungles, badlands and hills).
for place, where in {"sage_sanctuary": ("cloud_meadows", "tea_hills", "stone_forest", "pine_stacks", "cascades"),
                     "falls_of_truth": ("cascades", "river_woods", "stone_forest", "maple_hills"),
                     "amado_lab": ("thorn_steppe", "iron_snow", "red_badlands", "salt_flats"),
                     "snake_hideout": ("pine_stacks", "storm_peaks", "whirl_ruins")}.items():
    write(f"noirm/tags/worldgen/biome/has_structure/{place}.json", {"replace": False, "values": ids(*where)})

for herb, where in HERBS.items():
    write(f"noirm/tags/worldgen/biome/has_herb/{herb}.json", {"replace": False, "values": ids(*where)})


# ------------------------------------------------------------------ what old chests hold


def item(name, w, a=1, b=1, *more):
    f = [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": a, "max": b}}] if b > 1 else []
    return {"type": "minecraft:item", "name": name if ":" in name else "noirm:" + name, "weight": w, **({"functions": f + list(more)} if f or more else {})}


def worn(low, high):
    return {"function": "minecraft:set_damage", "damage": {"type": "minecraft:uniform", "min": low, "max": high}, "add": False}


def pool(a, b, *entries):
    return {"rolls": {"type": "minecraft:uniform", "min": a, "max": b}, "bonus_rolls": 0.0, "entries": list(entries)}


SCROLLS = [item("nature_scroll_" + n, 3) for n in ("fire", "wind", "lightning", "earth", "water")]
write("senrigan/loot_tables/chests/ruin.json", {"type": "minecraft:chest", "pools": [
    pool(2, 4, item("ryo_pouch", 8, 1, 2), item("kunai", 8, 2, 7), item("shuriken", 8, 3, 9), item("senbon", 4, 3, 8), item("explosive_tag", 5, 1, 3), item("blank_scroll", 5, 1, 3),
         item("minecraft:paper", 6, 1, 5), item("minecraft:string", 4, 1, 4), item("minecraft:iron_ingot", 5, 1, 4), item("minecraft:lantern", 3), item("chakra_paper", 3)),
    pool(1, 2, item("umeboshi", 5, 1, 3), item("field_ration", 6, 1, 3), item("soldier_pill", 3, 1, 2), item("bloodleaf", 3, 1, 3), item("moonroot", 3, 1, 3), item("mistcap", 3, 1, 3),
         item("minecraft:bone", 3, 1, 3), item("minecraft:gold_nugget", 5, 2, 9)),
    pool(0, 1, item("tanto", 5, 1, 1, worn(.2, .7)), item("ninjato", 4, 1, 1, worn(.2, .7)), item("kasa_hat", 4), item("travel_cloak", 3), item("mesh_shirt", 3), item("sealed_scroll", 3), item("jutsu_scroll_c", 2)),
    pool(0, 1, item("senrigan:old_scroll", 1))]})
write("senrigan/loot_tables/chests/relic.json", {"type": "minecraft:chest", "pools": [
    pool(2, 3, item("ryo_pouch", 8, 2, 4), item("minecraft:gold_ingot", 6, 2, 7), item("minecraft:diamond", 3, 1, 3), item("minecraft:emerald", 4, 2, 6), item("explosive_kunai", 5, 2, 5),
         item("fuma_shuriken", 4), item("chakra_pill", 5, 1, 3), item("blood_pill", 3), item("sealing_scroll", 4, 1, 2)),
    pool(1, 2, *SCROLLS, item("jutsu_scroll_c", 6), item("jutsu_scroll_b", 4), item("style_scroll", 4), item("medical_scroll", 4), item("sealed_scroll", 6)),
    pool(1, 1, item("katana", 6, 1, 1, worn(.5, 1)), item("yari", 4, 1, 1, worn(.5, 1)), item("kusarigama", 3, 1, 1, worn(.5, 1)), item("tessen", 3, 1, 1, worn(.5, 1)), item("tekko_kagi", 3, 1, 1, worn(.5, 1)),
         item("flak_vest", 4), item("minecraft:golden_apple", 4), item("minecraft:name_tag", 2), item("minecraft:music_disc_relic", 1)),
    pool(1, 1, item("senrigan:old_scroll", 1))]})
# added to what the game's own old buildings hold (life/OldHouses)
write("senrigan/loot_tables/chests/old_house.json", {"type": "minecraft:chest", "pools": [
    pool(1, 3, item("ryo_pouch", 6, 1, 3), item("kunai", 6, 2, 6), item("shuriken", 6, 2, 8), item("explosive_tag", 4, 1, 3), item("soldier_pill", 3, 1, 2), item("blank_scroll", 4, 1, 3), item("chakra_paper", 3), item("medical_scroll", 1)),
    pool(0, 1, item("tanto", 5, 1, 1, worn(.3, .9)), item("ninjato", 4, 1, 1, worn(.3, .9)), item("sealed_scroll", 4), item("jutsu_scroll_c", 3), item("senrigan:old_scroll", 6))]})


def drop(item, a, b, looting=1, burn=None):
    f = [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": a, "max": b}}]
    if burn:
        f.append({"function": "minecraft:furnace_smelt", "conditions": [{"condition": "minecraft:entity_properties", "entity": "this", "predicate": {"flags": {"is_on_fire": True}}}]})
    f.append({"function": "minecraft:looting_enchant", "count": {"type": "minecraft:uniform", "min": 0, "max": looting}})
    return {"rolls": 1, "entries": [{"type": "minecraft:item", "name": item, "functions": f}]}


DROPS = {"boar": [drop("minecraft:porkchop", 2, 4, burn=True), drop("minecraft:leather", 0, 2)], "tanuki": [drop("minecraft:rabbit_hide", 0, 2)],
         "monkey": [drop("minecraft:apple", 0, 1)], "giant_salamander": [drop("minecraft:slime_ball", 1, 3), drop("minecraft:cod", 1, 4, burn=True)],
         "giant_centipede": [drop("minecraft:spider_eye", 1, 3), drop("minecraft:string", 1, 4)]}
for kind, pools in DROPS.items():
    write(f"senrigan/loot_tables/entities/{kind}.json", {"type": "minecraft:entity", "pools": pools})
GIFTS = [("minecraft:stick", 6, 1), ("minecraft:gold_nugget", 8, 4), ("minecraft:emerald", 3, 1), ("minecraft:sweet_berries", 8, 5), ("minecraft:cocoa_beans", 5, 3), ("minecraft:feather", 5, 3),
         ("minecraft:amethyst_shard", 3, 2), ("minecraft:compass", 1, 1), ("minecraft:glow_berries", 5, 4), ("minecraft:name_tag", 1, 1), ("minecraft:arrow", 5, 6), ("minecraft:honeycomb", 3, 2)]
write("senrigan/loot_tables/gameplay/monkey_gift.json", {"type": "minecraft:gift", "pools": [{"rolls": 1, "entries": [
    {"type": "minecraft:item", "name": n, "weight": w, "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": m}}]} for n, w, m in GIFTS]}]})
