#!/usr/bin/env python3
"""Writes the chest and barrel loot of NOIRM's own structures (villages, outposts, the Falls, Amado's labs).

    python3 tools/lootgen/gen_structure_loot.py

Output: src/main/resources/data/noirm/loot_tables/chests/{village/<room>,outpost,falls_supply,lab_supply}.json.
Which room a building's chests use: world/village/VillageLoot (by lot type). To change what a chest holds, edit
the tables below and rerun; `/reload` picks the new files up in a running world (only chests nobody opened yet).

Each table is a list of pools: (rolls_min, rolls_max, [entries], chance). An entry is (item, weight, min, max);
item "ryo:N" is a ryo pouch holding N ryo; "" is an empty slot (weight only); "tea" and "barbecue" are the
renamed vanilla items the village merchant sells too.
"""
import json
import os

OUT = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "data", "noirm", "loot_tables", "chests")

N = "noirm:"
M = "minecraft:"

# ---------------------------------------------------------------- shared pools
HOME_FOOD = [
    (N + "onigiri", 10, 1, 3), (N + "plum_onigiri", 6, 1, 2), (N + "rice", 8, 2, 6), (N + "steamed_rice", 6, 1, 3),
    (N + "umeboshi", 6, 1, 4), ("tea", 6, 1, 2), (N + "dango", 5, 1, 3), (N + "grilled_fish", 4, 1, 2),
    (N + "field_ration", 3, 1, 2), (M + "bread", 4, 1, 3), (M + "apple", 3, 1, 3),
]
HOME_THINGS = [
    (N + "kunai", 6, 1, 3), (N + "shuriken", 5, 2, 6), (N + "blank_scroll", 4, 1, 2), (N + "chakra_paper", 2, 1, 1),
    (N + "joke_novel", 1, 1, 1), (N + "straw_hat", 2, 1, 1), (N + "shinobi_sandals", 2, 1, 1), (N + "tabi", 1, 1, 1),
    (N + "cloth_mask", 1, 1, 1), (N + "hand_wraps", 2, 1, 1), (M + "paper", 4, 1, 4), (M + "string", 3, 1, 3),
    (M + "candle", 2, 1, 2),
]
SMALL_RYO = [("ryo:20", 5, 1, 1), ("ryo:50", 3, 1, 1), ("ryo:100", 1, 1, 1)]
MID_RYO = [("ryo:50", 5, 1, 1), ("ryo:120", 3, 1, 1), ("ryo:250", 1, 1, 1)]
BIG_RYO = [("ryo:200", 4, 1, 1), ("ryo:350", 2, 1, 1), ("ryo:500", 1, 1, 1)]
NATURE_SCROLLS = [(N + "nature_scroll_" + n, 1, 1, 1) for n in ("fire", "wind", "lightning", "earth", "water")]
PROTECTOR = [(N + "forehead_protector_navy", 1, 1, 1)]

TABLES = {
    # Homes: what a family keeps.
    "village/house": [(2, 4, HOME_FOOD, 1), (0, 2, HOME_THINGS, 1), (1, 1, SMALL_RYO, 0.35)],
    # The village chief's or an inn's better-kept house.
    "village/chief": [(2, 4, HOME_FOOD, 1), (1, 3, HOME_THINGS + [(N + "formal_robe", 2, 1, 1), (N + "haori", 2, 1, 1),
                                                                (N + "tanto", 2, 1, 1), (N + "sealed_scroll", 1, 1, 1)], 1),
                      (1, 1, MID_RYO, 0.7)],
    # Ramen shops and restaurants.
    "village/kitchen": [(3, 6, [
        (N + "ramen", 10, 1, 2), (N + "beef_ramen", 6, 1, 2), (N + "fish_ramen", 6, 1, 2), (N + "curry_rice", 6, 1, 2),
        ("barbecue", 5, 1, 2), (N + "rice", 8, 3, 8), (N + "steamed_rice", 6, 1, 4), (N + "raw_fish_skewer", 6, 1, 3),
        (N + "grilled_fish", 6, 1, 3), ("tea", 6, 1, 3), (N + "dango", 6, 1, 4), (N + "onigiri", 6, 1, 4),
        (M + "bowl", 4, 2, 5), (M + "cod", 3, 1, 3), (M + "egg", 3, 1, 4), (M + "sugar", 2, 1, 3)], 1)],
    # Shops and stalls: a bit of everything a ninja buys.
    "village/shop": [(3, 5, [
        (N + "kunai", 6, 2, 5), (N + "shuriken", 6, 3, 8), (N + "senbon", 4, 3, 8), (N + "explosive_tag", 3, 1, 3),
        (N + "blank_scroll", 5, 1, 3), (N + "chakra_paper", 3, 1, 2), (N + "soldier_pill", 2, 1, 1), (N + "antidote", 2, 1, 1),
        (N + "straw_hat", 3, 1, 1), (N + "kasa_hat", 2, 1, 1), (N + "travel_cloak", 2, 1, 1), (N + "shinobi_sandals", 3, 1, 1),
        (N + "mesh_shirt", 2, 1, 1), (N + "dango", 4, 1, 3), ("tea", 4, 1, 2), (N + "paper_balloon", 2, 1, 2),
        (N + "water_balloon", 2, 1, 2), (N + "joke_novel", 2, 1, 1)], 1), (1, 1, MID_RYO, 0.5)],
    # Warehouses and yard sheds: the harvest.
    "village/storehouse": [(3, 6, [
        (N + "rice", 10, 4, 12), (N + "ironmillet", 6, 2, 6), (N + "ironmillet_seeds", 4, 2, 5), (N + "ashthorn_seeds", 2, 1, 3),
        (N + "bloodleaf_seeds", 2, 1, 3), (N + "mistcap_seeds", 2, 1, 3), (N + "moonroot_seeds", 2, 1, 3),
        (M + "wheat", 6, 3, 9), (M + "potato", 5, 2, 6), (M + "carrot", 5, 2, 6), (M + "beetroot", 3, 2, 5),
        (N + "field_ration", 4, 1, 3), (M + "coal", 4, 2, 6), (M + "string", 3, 2, 5), (M + "leather", 2, 1, 3),
        (M + "bamboo", 3, 2, 8)], 1)],
    # Gardens and parks: herbs and seeds.
    "village/garden": [(1, 3, [
        (N + "ashthorn_seeds", 4, 1, 3), (N + "bloodleaf_seeds", 4, 1, 3), (N + "mistcap_seeds", 4, 1, 3),
        (N + "moonroot_seeds", 4, 1, 3), (N + "ironmillet_seeds", 4, 1, 4), (N + "ashthorn", 2, 1, 2), (N + "bloodleaf", 2, 1, 2),
        (N + "mistcap", 2, 1, 2), (N + "moonroot", 2, 1, 2), (N + "wild_grass_salad", 3, 1, 2), (M + "bone_meal", 5, 2, 6),
        (N + "umeboshi", 2, 1, 3), ("tea", 3, 1, 2)], 1)],
    # The Academy: practice gear and the first scrolls.
    "village/academy": [(3, 5, [
        (N + "kunai", 8, 2, 4), (N + "shuriken", 8, 3, 8), (N + "blank_scroll", 6, 1, 3), (N + "chakra_paper", 5, 1, 2),
        (N + "training_bell", 3, 1, 1), (N + "rubber_ball", 3, 1, 1), (N + "water_balloon", 3, 1, 3), (N + "paper_balloon", 3, 1, 2),
        (N + "jutsu_scroll_c", 1, 1, 1), (N + "training_weights", 1, 1, 1), (M + "paper", 4, 2, 6), (M + "book", 2, 1, 2)]
        + NATURE_SCROLLS + PROTECTOR, 1)],
    # Training grounds and the jonin station: weights, weapons, pills.
    "village/training": [(2, 4, [
        (N + "kunai", 6, 2, 4), (N + "shuriken", 6, 3, 8), (N + "senbon", 4, 3, 6), (N + "training_weights", 3, 1, 1),
        (N + "weighted_suit", 1, 1, 1), (N + "training_bell", 2, 1, 1), (N + "bo_staff", 2, 1, 1), (N + "tonfa", 2, 1, 1),
        (N + "tekko_kagi", 1, 1, 1), (N + "hand_wraps", 3, 1, 1), (N + "arm_guards", 2, 1, 1), (N + "shin_guards", 2, 1, 1),
        (N + "soldier_pill", 3, 1, 2), (N + "stamina_pill", 3, 1, 2), (N + "chakra_pill", 2, 1, 1), (N + "field_ration", 3, 1, 2),
        (N + "style_scroll", 1, 1, 1)], 1)],
    # The hospital: medicine.
    "village/hospital": [(2, 5, [
        (N + "antidote", 6, 1, 2), (N + "antidote_pill", 5, 1, 3), (N + "medical_scroll", 3, 1, 1), (N + "chakra_pill", 4, 1, 2),
        (N + "stamina_pill", 4, 1, 2), (N + "blood_pill", 3, 1, 2), (N + "soldier_pill", 2, 1, 1), ("tea", 3, 1, 2),
        (M + "paper", 3, 1, 4), (M + "honey_bottle", 2, 1, 1), (M + "glass_bottle", 2, 1, 3), (N + "medic_coat", 1, 1, 1)], 1)],
    # Guard posts and watchtowers: the armoury.
    "village/armory": [(3, 5, [
        (N + "kunai", 8, 2, 6), (N + "shuriken", 8, 4, 10), (N + "senbon", 4, 4, 8), (N + "explosive_tag", 5, 1, 4),
        (N + "explosive_kunai", 3, 1, 3), (N + "fuma_shuriken", 2, 1, 1), (N + "katana", 2, 1, 1), (N + "ninjato", 2, 1, 1),
        (N + "tanto", 3, 1, 1), (N + "yari", 2, 1, 1), (N + "kusarigama", 1, 1, 1), (N + "tekko_kagi", 1, 1, 1),
        (N + "flak_vest", 2, 1, 1), (N + "soldier_pill", 3, 1, 2), (N + "field_ration", 4, 1, 3)] + PROTECTOR, 1)],
    # The Kage tower: the office, the vault.
    "village/kage": [(3, 5, [
        (N + "bingo_book", 2, 1, 1), (N + "sealing_scroll", 1, 1, 1), (N + "blank_scroll", 5, 2, 4), (N + "sealed_scroll", 2, 1, 1),
        (N + "jutsu_scroll_b", 1, 1, 1), (N + "jutsu_scroll_c", 2, 1, 1), ("tea", 4, 1, 3), (N + "dango", 3, 1, 3),
        (N + "explosive_tag", 3, 2, 4), (N + "kunai", 4, 2, 4), (N + "kage_cape", 1, 1, 1)] + NATURE_SCROLLS, 1),
                     (1, 1, BIG_RYO, 0.8)],
    # Shrines and the cemetery: offerings (and coins left for the dead).
    "village/shrine": [(1, 3, [
        (N + "dango", 6, 1, 3), ("tea", 6, 1, 2), (N + "umeboshi", 5, 1, 3), (N + "onigiri", 4, 1, 2), (N + "rice", 4, 1, 4),
        (N + "blank_scroll", 3, 1, 1), (N + "sealing_scroll", 1, 1, 1), (N + "tessen", 1, 1, 1), (M + "candle", 5, 1, 3),
        (N + "priestess_gown", 1, 1, 1)], 1), (1, 1, [("ryo:10", 3, 1, 1), ("ryo:30", 1, 1, 1)], 0.3)],
    # The hot springs.
    "village/onsen": [(1, 3, [
        ("tea", 6, 1, 3), (N + "dango", 5, 1, 3), (M + "milk_bucket", 2, 1, 1), (M + "white_wool", 4, 1, 3),
        (N + "joke_novel", 2, 1, 1), (M + "honey_bottle", 2, 1, 1), (N + "umeboshi", 3, 1, 3), (N + "kimono_indigo", 1, 1, 1)], 1)],
    # A clan compound: weapons, scrolls, good clothes.
    "village/clan": [(2, 4, [
        (N + "kunai", 5, 2, 4), (N + "shuriken", 5, 3, 6), (N + "blank_scroll", 5, 1, 3), (N + "katana", 2, 1, 1),
        (N + "tanto", 2, 1, 1), (N + "chakra_paper", 3, 1, 2), (N + "jutsu_scroll_c", 2, 1, 1), (N + "formal_robe", 2, 1, 1),
        ("tea", 4, 1, 2), (N + "onigiri", 4, 1, 3), (N + "soldier_pill", 2, 1, 1)] + NATURE_SCROLLS, 1),
                     (1, 1, MID_RYO, 0.5)],
    # Barrels on the street: produce, sometimes nothing.
    "village/street": [(0, 2, [
        ("", 6, 1, 1), (N + "rice", 6, 2, 6), (M + "wheat", 4, 2, 6), (M + "potato", 3, 1, 4), (M + "cod", 3, 1, 3),
        (M + "apple", 3, 1, 3), ("tea", 2, 1, 1), (M + "bamboo", 3, 2, 6), (M + "stick", 3, 2, 6)], 1)],
    # Outposts: every chest is a soldier's supply box.
    "outpost": [(3, 5, [
        (N + "field_ration", 8, 1, 3), (N + "onigiri", 6, 1, 3), (N + "rice", 5, 2, 6), (N + "kunai", 8, 2, 5),
        (N + "shuriken", 8, 3, 8), (N + "explosive_tag", 4, 1, 3), (N + "senbon", 3, 3, 6), (N + "soldier_pill", 4, 1, 2),
        (N + "stamina_pill", 3, 1, 2), (N + "antidote", 3, 1, 1), (N + "tanto", 2, 1, 1), (N + "katana", 1, 1, 1),
        (N + "yari", 1, 1, 1), (N + "flak_vest", 1, 1, 1), (N + "kasa_hat", 2, 1, 1), (N + "travel_cloak", 2, 1, 1)] + PROTECTOR, 1),
                (1, 1, SMALL_RYO, 0.4)],
    # Taiko's hut at the Falls of Truth.
    "falls_supply": [(2, 4, [
        (N + "rice", 6, 2, 6), (N + "grilled_fish", 6, 1, 3), (N + "onigiri", 4, 1, 3), ("tea", 5, 1, 2),
        (N + "umeboshi", 4, 1, 3), (N + "training_weights", 2, 1, 1), (N + "training_bell", 2, 1, 1), (M + "cod", 4, 1, 3),
        (M + "salmon", 3, 1, 3)], 1)],
    # The plain barrels of Amado's labs (his own crates are filled by AmadoLabs).
    "lab_supply": [(1, 4, [
        (N + "lab_reagent", 8, 1, 3), (N + "scientific_parts", 6, 1, 2), (N + "nutrient_bar", 6, 1, 3), (N + "sample_jar", 3, 1, 2),
        (N + "sample_kit", 1, 1, 1), (N + "lab_notes", 1, 1, 1), (N + "chakra_paper", 2, 1, 1), (M + "glass_bottle", 4, 1, 4),
        (M + "iron_ingot", 3, 1, 3), (M + "redstone", 3, 1, 4)], 1)],
}


# Foods the mod sells as renamed vanilla items (as the village merchant does): name -> (vanilla item, lang key).
RENAMED = {"tea": (M + "honey_bottle", "item.noirm.green_tea"), "barbecue": (M + "cooked_porkchop", "item.noirm.barbecue")}


def entry(item, weight, lo, hi):
    if item in RENAMED:
        base, key = RENAMED[item]
        e = entry(base, weight, lo, hi)
        e.setdefault("functions", []).append({"function": "minecraft:set_name", "name": {"translate": key, "italic": False}})
        return e
    if item == "":
        return {"type": "minecraft:empty", "weight": weight}
    if item.startswith("ryo:"):
        return {"type": "minecraft:item", "name": N + "ryo_pouch", "weight": weight,
                "functions": [{"function": "minecraft:set_nbt", "tag": "{Ryo:%d}" % int(item[4:])}]}
    e = {"type": "minecraft:item", "name": item, "weight": weight}
    if hi > 1:
        e["functions"] = [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}, "add": False}]
    return e


def table(name, pools):
    out = {"type": "minecraft:chest", "pools": [], "random_sequence": "noirm:chests/" + name}
    for lo, hi, entries, chance in pools:
        pool = {"rolls": lo if lo == hi else {"type": "minecraft:uniform", "min": lo, "max": hi}, "bonus_rolls": 0.0,
                "entries": [entry(*e) for e in entries]}
        if chance < 1:
            pool["conditions"] = [{"condition": "minecraft:random_chance", "chance": chance}]
        out["pools"].append(pool)
    return out


def main():
    for name, pools in TABLES.items():
        path = os.path.join(OUT, name + ".json")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as f:
            json.dump(table(name, pools), f, indent=2)
            f.write("\n")
    print("wrote %d loot tables under %s" % (len(TABLES), os.path.normpath(OUT)))


if __name__ == "__main__":
    main()
