"""What the mod's older gear looks like when it is worn, put together from the garments: assets/noirm/wear/looks.json.
"id": (place, garment#main#second#trim, more garments). Several items share a garment in other colours."""
import json
import os

from wear_kit import DATA, Garment

A, L, F, H = "armor_chest", "armor_legs", "armor_feet", "armor_head"
LOOKS = {
    # headbands
    "forehead_protector_navy": ("forehead", "band_leaf#2f3f74"),
    "forehead_protector_black": ("forehead", "band_leaf#23242c"),
    "forehead_protector_red": ("forehead", "band_leaf#a3282c"),
    "forehead_protector_slashed": ("forehead", "band_leaf_cut#2b2d36"),
    "forehead_protector_mist": ("forehead", "band_mist#2f5666"),
    "forehead_protector_cloud": ("forehead", "band_cloud#e6e3da"),
    "forehead_protector_stone": ("forehead", "band_stone#5a3a30"),
    "forehead_protector_sand": ("forehead", "band_sand#b98a4e"),
    "head_wrap_protector": ("forehead", "head_wrap#3a3d4a"),
    "copy_ninja_headband": ("forehead", "band_leaf_tilt#2b3350", "mask_cloth#2b3350"),
    "toad_sage_headband": ("forehead", "band_sage#1c1d25"),
    # masks and glasses
    "anbu_mask": ("face", "mask_leaf"), "mask_wolf": ("face", "mask_wolf"), "mask_hawk": ("face", "mask_hawk"), "mask_boar": ("face", "mask_boar"),
    "mask_crane": ("face", "mask_crane"), "mask_cat": ("face", "mask_cat"), "mask_fox": ("face", "mask_fox"), "mask_dog": ("face", "mask_dog"),
    "mask_bird": ("face", "mask_bird"), "hunter_mask": ("face", "mask_hunter"), "oni_mask": ("face", "mask_oni"), "cloth_mask": ("face", "mask_cloth"),
    "half_mask": ("face", "mask_steel"), "aburame_glasses": ("face", "glasses_dark"), "eyepatch": ("face", "eyepatch"), "blindfold": ("face", "blindfold"),
    # hats and hoods
    "straw_hat": (H, "hat_straw"), "kasa_hat": (H, "hat_kasa"), "kabuto": (H, "helm_samurai"),
    "kage_hat_red": (H, "hat_ruler#ece7da#b3262b"), "kage_hat_orange": (H, "hat_ruler#ece7da#d8862c"), "kage_hat_blue": (H, "hat_ruler#ece7da#2f5fa8"),
    "kage_hat_teal": (H, "hat_ruler#ece7da#2c8f8a"), "kage_hat_gold": (H, "hat_ruler#ece7da#d9ae2c"), "kage_hat_brown": (H, "hat_ruler#ece7da#7a4a2c"),
    "tattered_hood": (H, "hood_torn"), "aburame_hood": (H, "hood_pale"), "travel_hood": (H, "hood_travel"),
    # vests and plates
    "flak_vest": (A, "vest_leaf"), "jonin_vest": (A, "vest_jonin"), "vest_sand": (A, "vest_sand"), "vest_snow": (A, "vest_snow"), "vest_mist": (A, "vest_mist"),
    "vest_cloud": (A, "vest_cloud"), "vest_stone": (A, "vest_stone"), "uzumaki_vest": (A, "vest_whirl"), "nara_vest": (A, "vest_shadow"),
    "yotsuki_harness": (A, "vest_strap"), "copy_ninja_vest": (A, "vest_jonin#56683f#6f8450", "shirt_neck#2b3350"), "akimichi_armor": (A, "armour_heavy"),
    "anbu_armor": (A, "armour_white"), "anbu_uniform": (A, "armour_white#8b919b#6b727e", "shirt_neck#23252e"),
    "senju_chestplate": (A, "armour_first#a8321f#7a1f18"), "senju_leggings": (L, "tassets#a8321f#3a2422", "hakama_dark#2a2326"), "senju_boots": (F, "greaves#a8321f#c9a24a#c9a24a"),
    "senju_plate_armor": (A, "armour_first#a5452a#2f3a58", "robe_war#23283a"), "senju_thigh_plates": (L, "tassets#a5452a#2f3a58", "hakama_dark#23283a"),
    "uchiha_war_armor": (A, "armour_war", "robe_war"), "uchiha_war_tassets": (L, "tassets", "hakama_dark"),
    "samurai_cuirass": (A, "armour_samurai", "robe_war#2a2c36"), "sode_pauldrons": (A, "pauldrons#2b3557#8d95a1#c9a24a"), "kusazuri": (L, "tassets#23242c#8f2430#c9a24a", "hakama_dark"),
    "samurai_greaves": (F, "greaves#23242c#8f2430#c9a24a"),
    "weighted_suit": (A, "suit_weighted"),
    "star_chestplate": (A, "star_plate"), "star_helmet": (H, "star_helm"), "star_leggings": (L, "star_legs"), "star_boots": (F, "star_boots"),
    # tops
    "uchiha_tunic": ("top", "tunic_collar"), "uchiha_collar_shirt": ("top", "tunic_collar#1f2740#1f2740#e9e6df", "shirt_long#1b2036"),
    "training_shirt": ("top", "tee#3a4152"), "mesh_shirt": ("under", "net_shirt"), "sarashi_wraps": ("under", "sarashi"), "assassin_suit": ("under", "suit_dark"),
    "might_jumpsuit": ("under", "jumpsuit"), "high_collar_jacket": ("top", "jacket_high"), "haori": ("top", "haori"), "toad_sage_haori": ("top", "haori_sage", "tee#6b6a3a"),
    "uzumaki_coat": ("top", "coat_uzu"), "medic_coat": ("top", "coat_lab"), "aburame_coat": ("top", "coat_collar#b9b5a4#8f8b7a#2a2c34"),
    "aburame_field_coat": ("top", "coat_collar#3a4038#2a2f2a#8f2430"), "inuzuka_fur_coat": ("top", "coat_fur"),
    "kimono_indigo": ("top", "kimono_top#33406e#f4eee6#d8a83a"), "kimono_crimson": ("top", "kimono_top#9c2433#f6ead8#2a2430"), "kimono_sage": ("top", "kimono_top#5b8059#f4eee6#8a5238"),
    "kimono_plum": ("top", "kimono_top#5b3266#f1dff0#d8a83a"), "hyuga_robe": ("top", "robe_flame"), "hyuga_gown": ("top", "robe_bell"), "senju_robe": ("top", "robe_short"),
    "uzushio_robe": ("top", "robe_plain#b23a26#f1e4cc#e9b46a"), "kaguya_robe": ("top", "robe_open"), "yamanaka_wrap": ("top", "robe_sleeveless"),
    "chinoike_robe": ("top", "robe_plain#5c1820#d8c9b4#1f1a20"), "root_robe": ("top", "robe_half"), "formal_robe": ("top", "robe_plain#1f2028#f1ece2#c7ccd4"),
    "battle_kimono": ("top", "robe_short#2a2630#8f2430#b9c0ca", "net_long"), "priestess_gown": ("top", "robe_bell#f1ece2#f1ece2#b3262b"), "medic_gown": ("top", "gown_medic"),
    "kage_robe": ("top", "robe_gown"), "snake_sannin_tunic": ("top", "tunic_rope"),
    # trousers and skirts
    "uchiha_pants": ("bottom", "pants_wide#2a2c36#5b3f7a#5b3f7a"), "hyuga_pants": ("bottom", "trousers_suit#dcd8e6#dcd8e6#7d6fa8"), "shinobi_pants": ("bottom", "pants_ninja#2a2c36"),
    "hakama": ("bottom", "hakama_dark#2b2d38"), "bandage_leggings": ("bottom", "pants_ninja#34303a", "leg_wraps"), "assassin_pants": ("bottom", "pants_ninja#1c1d24", "leg_wraps#3a3438"),
    "anbu_pants": ("bottom", "pants_ninja#1e1f27", "leg_wraps"), "copy_ninja_pants": ("bottom", "pants_ninja#2b3350", "leg_wraps"), "toad_sage_pants": ("bottom", "pants_wide#6b6a3a#23242c#23242c"),
    "snake_sannin_trousers": ("bottom", "trousers_suit#23242c"), "might_jumpsuit_legs": ("bottom", "jumpsuit_legs"), "battle_hakama": ("bottom", "hakama_dark#26222c"),
    "kimono_indigo_hem": ("bottom", "skirt_kimono#33406e#f4eee6#d8a83a"), "kimono_crimson_hem": ("bottom", "skirt_kimono#9c2433#f6ead8#2a2430"),
    "kimono_sage_hem": ("bottom", "skirt_kimono#5b8059#f4eee6#8a5238"), "kimono_plum_hem": ("bottom", "skirt_kimono#5b3266#f1dff0#d8a83a"),
    "formal_robe_hem": ("bottom", "skirt_robe#2b2d38#1f2028"), "uzushio_robe_hem": ("bottom", "skirt_robe#b23a26#f1e4cc"), "hyuga_gown_hem": ("bottom", "skirt_flame#e9e6f0#e9e6f0#7d6fa8"),
    "kaguya_robe_hem": ("bottom", "skirt_robe#eae6db#c22b34"), "kage_robe_hem": ("bottom", "skirt_robe#e9e6db#c9a03a"), "priestess_gown_hem": ("bottom", "skirt_robe#b3262b#f1ece2"),
    "medic_gown_hem": ("bottom", "skirt_robe#dfe9e2#3f8f5a"),
    # cloaks
    "travel_cloak": ("cloak", "cape_travel"), "rogue_cloak": ("cloak", "cape_torn#1f1d28#3a2a4a#7d6fa8"), "tattered_cloak": ("cloak", "cape_torn#4a4238#2b2620#8a7a5a"),
    "hooded_cloak": ("cloak", "cape_travel#5b4632#3f2f22#3f2f22"), "cloud_cloak": ("cloak", "coat_cloud"), "hoshigaki_cloak": ("cloak", "cape_mist"), "wheel_coat": ("cloak", "coat_wheel"),
    "cape": ("cloak", "cape_plain"), "kage_cape": ("cloak", "cape_ruler"), "travel_cape": ("cloak", "cape_travel#8a7050#5e4a34#5e4a34"), "rogue_cape": ("cloak", "cape_torn"),
    "uchiha_cape": ("cloak", "cape_fan"), "senju_cape": ("cloak", "cape_tree"), "uzumaki_cape": ("cloak", "cape_swirl"),
    # hands, legs, feet
    "arm_guards": ("hands", "arm_guards"), "hand_wraps": ("hands", "hand_wraps"), "shin_guards": ("legs", "shin_guards"), "might_leg_warmers": ("legs", "leg_warmers"),
    "shinobi_sandals": ("feet", "sandals"), "tabi": ("feet", "tabi#2b3350#1c2036"), "waraji": ("feet", "waraji"), "jika_tabi": ("feet", "jika_tabi"),
    "jika_tabi_ash": ("feet", "jika_tabi#5e636e#3a3d46"), "wrapped_sandals": ("feet", "sandals_wrapped"), "copy_ninja_sandals": ("feet", "sandals#23252e#3a3d48#14151b"),
    "toad_sage_geta": ("feet", "geta#8a5a34#b3262b"), "snake_sannin_sandals": ("feet", "sandals_wrapped#8a8578#cfc9b8"),
    # belts and the back
    "bandolier": ("belt", "bandolier"), "sand_gourd": ("back",),
}


def write():
    items = {gid for gid, g in Garment.ALL.items() if g.more.get("item")}
    out = {}
    with open(os.path.join(DATA, "../../../data/noirm/wear/special.json")) as f:                   # the pieces with a story
        LOOKS.update({k: (v["slot"], *v["wear"]) for k, v in json.load(f).items()})
    for item, (slot, *wear) in LOOKS.items():
        for w in wear:
            if w.split("#")[0].split("%")[0] not in Garment.ALL:
                raise SystemExit("%s wears %s, which there is not" % (item, w))
        out[item] = {"slot": slot, "wear": wear}
    with open(os.path.join(DATA, "looks.json"), "w") as f:
        f.write("{\n" + ",\n".join(' "%s": %s' % (k, json.dumps(v)) for k, v in out.items()) + "\n}\n")
    twice = items & set(LOOKS)
    if twice:
        print("items twice:", sorted(twice))
