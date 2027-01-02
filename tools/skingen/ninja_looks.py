#!/usr/bin/env python3
"""Who a ninja (or a villager) may turn out to be: the appearance tables of every clan and of every named person.

    python3 tools/skingen/ninja_looks.py          writes assets/noirm/ninja/looks.json

A look is a clan folder and a number (com.noirm.entity.NinjaLook): the number picks from these tables, always the same way.
Weights are relative. CLANS holds the first picks (hair, skin, eyes, clothes, marks), whose order never changes, so nobody
already in a world becomes somebody else; COUSINS, MEN, WOMEN and EVERYBODY give each of them the finer features on top, and
PEOPLE say those outright for the named ones. The game paints the result (tools/skingen/gen_look.py has the parts).
"""
import json
import os

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "src/main/resources/assets/noirm/ninja/looks.json")

SKIN = {
    "pale": "#f1cdb0", "light": "#e8bc98", "fair": "#e0ac84", "medium": "#c98e66",
    "tan": "#b07650", "brown": "#8a5a3c", "dark": "#6a4330",
}

DARK_SHIRTS = [["#23252c", 4], ["#1c2233", 3], ["#2a2e3a", 3], ["#20201f", 2], ["#2e2a27", 2], ["#283028", 2], ["#33343c", 2]]
DARK_PANTS = [["#24262e", 4], ["#1f2433", 3], ["#2e3038", 3], ["#2a2622", 2], ["#33302a", 1], ["#3a3d46", 2]]
SHIRT_STYLES = [["mesh", 3], ["tee", 3], ["longsleeve", 3], ["sleeveless", 2], ["wrap", 2], ["turtleneck", 2]]
PANTS_STYLES = [["long", 5], ["capri", 3], ["shorts", 1]]
WRAPS = [[0, 5], [1, 3], [2, 2], [3, 2]]  # bit 1 = leg wraps, bit 2 = arm wraps
NORMAL_EYES = [["round", 4], ["sharp", 3], ["wide", 2], ["narrow", 2]]
BROWS = [["thin", 4], ["fierce", 3], ["soft", 3], ["thick", 1]]
ACC_COLORS = [["#1f2638", 3], ["#22252b", 3], ["#3a3f48", 2], ["#2c2330", 1]]


def w(d, **weights):
    return [[d[k], v] for k, v in weights.items()]


CLANS = {
    "uchiha": {
        "skin": w(SKIN, pale=4, light=4, fair=2, medium=1),
        "hair_style": [["duck", 5], ["spiky", 4], ["wild_mane", 2], ["messy", 2], ["long", 2], ["side_bangs", 2],
                       ["swept", 1], ["ponytail", 1], ["short", 1]],
        "hair_color": [["#1b1c22", 5], ["#141418", 4], ["#1e2230", 2], ["#2a2224", 1]],
        "eyes": [["sharp", 4], ["round", 3], ["narrow", 2], ["wide", 1]],
        "eye_color": [["#1e1a1f", 4], ["#2a1f24", 3], ["#2b2b33", 2]],
        "brows": [["fierce", 3], ["thin", 3], ["soft", 2]],
        "shirt": [["turtleneck", 3], ["longsleeve", 3], ["mesh", 2], ["tee", 2], ["sleeveless", 1]],
        "shirt_color": [["#1c2233", 4], ["#1a1a20", 3], ["#23293d", 2], ["#2a2e3a", 1]],
        "pants": PANTS_STYLES,
        "pants_color": [["#24262e", 3], ["#1f2433", 3], ["#d9d4c8", 1], ["#2e3038", 2]],
        "wraps": WRAPS,
        "mark": [["none", 10], ["tear_lines", 3], ["scar_eye", 1]],
        "accessory": [["none", 12], ["mask", 1], ["head_bandage", 1]],
        "accessory_color": ACC_COLORS,
    },
    "senju": {
        "skin": w(SKIN, fair=3, medium=4, tan=4, light=2, brown=2),
        "hair_style": [["long", 6], ["wild_mane", 2], ["swept", 2], ["ponytail", 2], ["topknot", 2], ["slick_back", 1],
                       ["shoulder_messy", 1], ["spiky", 1]],
        "hair_color": [["#3a2618", 4], ["#4a3020", 3], ["#2a1d16", 3], ["#5a3a24", 2], ["#d8d8dc", 1], ["#a8743a", 1]],
        "eyes": [["round", 4], ["sharp", 3], ["narrow", 2], ["wide", 1]],
        "eye_color": [["#3a2a1c", 4], ["#2c2018", 3], ["#5a3a1e", 2], ["#7a2a24", 1]],
        "brows": [["thin", 2], ["fierce", 2], ["soft", 2], ["thick", 1]],
        "shirt": [["longsleeve", 3], ["wrap", 3], ["mesh", 2], ["tee", 2], ["sleeveless", 1]],
        "shirt_color": [["#2e2a27", 3], ["#20201f", 3], ["#283028", 2], ["#2c2522", 2]],
        "pants": PANTS_STYLES,
        "pants_color": [["#2a2622", 3], ["#24262e", 3], ["#33302a", 2]],
        "wraps": WRAPS,
        "mark": [["none", 10], ["stripes", 2], ["diamond", 1], ["scar_nose", 1], ["freckles", 1]],
        "accessory": [["none", 12], ["head_bandage", 1], ["face_bandage", 1]],
        "accessory_color": ACC_COLORS,
    },
    "hyuga": {
        "skin": w(SKIN, pale=6, light=3, fair=2),
        "hair_style": [["long", 5], ["hime", 4], ["ponytail", 2], ["braid", 2], ["bun", 2], ["slick_back", 1], ["short", 1]],
        "hair_color": [["#2b1d16", 4], ["#302018", 3], ["#1d1a1c", 3], ["#3a271c", 2], ["#2a2638", 1]],
        "eyes": [["pale", 1]],
        "eye_color": [["#e4dcef", 4], ["#d9d0ea", 3], ["#ece8f2", 2]],
        "brows": [["thin", 3], ["soft", 3], ["fierce", 1]],
        "shirt": [["wrap", 3], ["longsleeve", 3], ["turtleneck", 2], ["mesh", 1], ["tee", 1]],
        "shirt_color": [["#2c2a3c", 3], ["#23252c", 3], ["#3a3550", 2], ["#e8e2d6", 1]],
        "pants": [["long", 6], ["capri", 2]],
        "pants_color": [["#2c2c3e", 3], ["#24262e", 2], ["#47405e", 2], ["#ddd4bd", 1]],
        "wraps": WRAPS,
        "mark": [["none", 12], ["freckles", 1]],
        "accessory": [["none", 8], ["head_bandage", 4], ["face_bandage", 1]],
        "accessory_color": ACC_COLORS,
    },
    "uzumaki": {
        "skin": w(SKIN, fair=4, light=3, pale=2, medium=2, tan=1),
        "hair_style": [["spiky", 5], ["messy", 3], ["shoulder_messy", 2], ["long", 2], ["twin_buns", 1], ["high_ponytail", 1],
                       ["twin_tails", 1], ["hime", 1]],
        "hair_color": [["#d8352a", 5], ["#e03a2e", 3], ["#b8261f", 3], ["#e85a2a", 2], ["#e8c24a", 2], ["#8a1e1e", 1]],
        "eyes": [["round", 4], ["wide", 3], ["sharp", 2]],
        "eye_color": [["#2f4a6e", 3], ["#3a6a9a", 3], ["#4a3a6a", 2], ["#3a5a4a", 1]],
        "brows": [["soft", 3], ["thin", 2], ["fierce", 2]],
        "shirt": [["tee", 3], ["mesh", 2], ["longsleeve", 2], ["sleeveless", 2], ["wrap", 1]],
        "shirt_color": [["#23252c", 3], ["#1c2233", 2], ["#2c2330", 2], ["#3a2224", 1]],
        "pants": PANTS_STYLES,
        "pants_color": [["#24262e", 3], ["#2a2b38", 3], ["#3b1c1e", 1], ["#e07a30", 1]],
        "wraps": WRAPS,
        "mark": [["none", 8], ["whiskers", 3], ["freckles", 1]],
        "accessory": [["none", 12], ["head_bandage", 1], ["face_bandage", 1]],
        "accessory_color": ACC_COLORS,
    },
    "generic": {
        "skin": w(SKIN, pale=2, light=3, fair=3, medium=3, tan=3, brown=2, dark=2),
        "hair_style": [["spiky", 3], ["messy", 3], ["short", 3], ["ponytail", 2], ["long", 2], ["swept", 2],
                       ["bowl", 1], ["buzz", 2], ["topknot", 1], ["duck", 1], ["bun", 2], ["hime", 1],
                       ["high_ponytail", 1], ["braid", 1], ["side_bangs", 2], ["shoulder_messy", 2], ["twin_buns", 1],
                       ["wild_mane", 1], ["undercut", 2], ["mohawk", 1], ["slick_back", 2], ["curly", 2], ["twin_tails", 1]],
        "hair_color": [["#2a2522", 4], ["#4a3426", 4], ["#141414", 3], ["#6a4a2a", 2], ["#c7ccd2", 2],
                       ["#e3c26a", 2], ["#8a3a22", 1], ["#2f5a3a", 1], ["#2f3f6a", 1], ["#d98aa8", 1],
                       ["#7a7f88", 1], ["#5a3a6a", 1]],
        "eyes": NORMAL_EYES,
        "eye_color": [["#3a2a1e", 4], ["#2a2a2e", 3], ["#2d4f6a", 2], ["#3a5a3a", 2], ["#6a4a2a", 2], ["#5a5a62", 1]],
        "brows": BROWS,
        "shirt": SHIRT_STYLES,
        "shirt_color": DARK_SHIRTS,
        "pants": PANTS_STYLES,
        "pants_color": DARK_PANTS,
        "wraps": WRAPS,
        "mark": [["none", 9], ["fangs", 1], ["swirls", 1], ["scar_eye", 1], ["scar_nose", 1], ["war_paint", 1],
                 ["freckles", 1], ["stripes", 1], ["whiskers", 1]],
        "accessory": [["none", 9], ["mask", 2], ["glasses", 1], ["shades", 1], ["head_bandage", 1],
                      ["eyepatch", 1], ["face_bandage", 1]],
        "accessory_color": ACC_COLORS,
    },
    # Masters: one fixed look per folder (every seed decodes the same). A taijutsu master's green
    # training jumpsuit, leg warmers, a black bowl cut and thick brows. Our own simple parts only.
    "taijutsu_master": {
        "skin": [["#e0ac84", 1]],
        "hair_style": [["bowl", 1]],
        "hair_color": [["#141414", 1]],
        "eyes": [["round", 1]],
        "eye_color": [["#2a2a2e", 1]],
        "brows": [["thick", 1]],
        "shirt": [["turtleneck", 1]],
        "shirt_color": [["#3e7a2e", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#3e7a2e", 1]],
        "wraps": [[1, 1]],
        "mark": [["none", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # The Copy Ninja (Kakashi's master look): pale skin, spiky silver hair, a dark grey right eye, the
    # black mask + red Sharingan + scar (the accessory "copy_face"), navy long-sleeved shirt and trousers.
    "copy_ninja": {
        "skin": [["#ecc9ac", 1]],
        "hair_style": [["spiky", 1]],
        "hair_color": [["#d9dce2", 1]],
        "eyes": [["narrow", 1]],
        "eye_color": [["#2e3036", 1]],
        "brows": [["thin", 1]],
        "shirt": [["longsleeve", 1]],
        "shirt_color": [["#1c2438", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#1c2438", 1]],
        "wraps": [[1, 1]],
        "mark": [["none", 1]],
        "accessory": [["copy_face", 1]],
        "accessory_color": ACC_COLORS,
    },
    # The Stone Hermit (our own sage master, senjutsu): weathered tan skin, long ash-white hair,
    # narrow moss-amber eyes under heavy brows, red-ochre war paint, a moss-green wrap and slate
    # trousers under his sage kimono, wrapped arms and legs.
    "sage_hermit": {
        "skin": [["#a87250", 1]],
        "hair_style": [["wild_mane", 1]],
        "hair_color": [["#d6d2c8", 1]],
        "eyes": [["narrow", 1]],
        "eye_color": [["#7a6a2a", 1]],
        "brows": [["thick", 1]],
        "shirt": [["wrap", 1]],
        "shirt_color": [["#3a4a2a", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#3a3d46", 1]],
        "wraps": [[3, 1]],
        "mark": [["war_paint", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # The ninjutsu master (Rensai, a jonin scholar at the Academy): weathered tan skin, swept
    # iron-grey hair, narrow slate-blue eyes under fierce brows, a scar across the nose, reading
    # glasses, a navy long-sleeved shirt and charcoal trousers, wrapped forearms.
    "ninjutsu_scholar": {
        "skin": [["#c98e66", 1]],
        "hair_style": [["slick_back", 1]],
        "hair_color": [["#7a7f88", 1]],
        "eyes": [["narrow", 1]],
        "eye_color": [["#2d4f6a", 1]],
        "brows": [["fierce", 1]],
        "shirt": [["longsleeve", 1]],
        "shirt_color": [["#1c2233", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#24262e", 1]],
        "wraps": [[2, 1]],
        "mark": [["scar_nose", 1]],
        "accessory": [["glasses", 1]],
        "accessory_color": ACC_COLORS,
    },
    # The medical ninja (Tsubaki, at the hospital): fair skin, dark hair in a bun, sharp green eyes,
    # soft brows, a bone-white long-sleeved shirt and slate trousers under her medic's coat.
    "medic": {
        "skin": [["#e8bc98", 1]],
        "hair_style": [["bun", 1]],
        "hair_color": [["#2a2522", 1]],
        "eyes": [["sharp", 1]],
        "eye_color": [["#3a5a3a", 1]],
        "brows": [["soft", 1]],
        "shirt": [["longsleeve", 1]],
        "shirt_color": [["#d8d2c4", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#3a4250", 1]],
        "wraps": [[0, 1]],
        "mark": [["none", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # The Toad Sage (Jiraiya's master look; was only in looks.json before the Orochimaru wave put it here).
    "toad_sage": {
        "skin": [["#e3b48f", 1]],
        "hair_style": [["wild_mane", 1]],
        "hair_color": [["#eeeeea", 1]],
        "eyes": [["narrow", 1]],
        "eye_color": [["#3a2e24", 1]],
        "brows": [["thick", 1]],
        "shirt": [["wrap", 1]],
        "shirt_color": [["#6b6a3a", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#6b6a3a", 1]],
        "wraps": [[2, 1]],
        "mark": [["tear_lines", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # The Snake Sannin (Orochimaru's master look): very pale skin, long straight black hair, yellow slit
    # eyes with purple markings round them, thin brows, black long sleeves (his arm warmers), dark grey
    # trousers, bandaged shins.
    "snake_sannin": {
        "skin": [["#f1ebe6", 1]],
        "hair_style": [["long", 1]],
        "hair_color": [["#121216", 1]],
        "eyes": [["slit", 1]],
        "eye_color": [["#d9b21e", 1]],
        "brows": [["thin", 1]],
        "shirt": [["longsleeve", 1]],
        "shirt_color": [["#18181c", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#3a3b42", 1]],
        "wraps": [[1, 1]],
        "mark": [["snake_eyes", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # Zabuza Momochi, the Demon of the Hidden Mist: greyish tan skin, short spiky black hair, no eyebrows, small brown
    # eyes, bandages over mouth and jaw, bare-chested under a sword belt, dark trousers, wrapped forearms and shins.
    "zabuza": {
        "skin": [["#b98f74", 1]],
        "hair_style": [["spiky", 1]],
        "hair_color": [["#1b1a1c", 1]],
        "eyes": [["narrow", 1]],
        "eye_color": [["#4a3020", 1]],
        "brows": [["none", 1]],
        "shirt": [["strap", 1]],
        "shirt_color": [["#3a2f28", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#4a4c54", 1]],
        "wraps": [[3, 1]],
        "mark": [["none", 1]],
        "accessory": [["mouth_wraps", 1]],
        "accessory_color": ACC_COLORS,
    },
    # The medic-spy at the hatch (Kabuto-like): fair skin, silver-grey hair in a low ponytail, round glasses,
    # dark eyes, a deep purple long-sleeved shirt and trousers, wrapped forearms.
    "medic_spy": {
        "skin": [["#e8c6a8", 1]],
        "hair_style": [["ponytail", 1]],
        "hair_color": [["#b8bcc4", 1]],
        "eyes": [["round", 1]],
        "eye_color": [["#2a2a32", 1]],
        "brows": [["thin", 1]],
        "shirt": [["longsleeve", 1]],
        "shirt_color": [["#3a2a52", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#2e2a3a", 1]],
        "wraps": [[2, 1]],
        "mark": [["none", 1]],
        "accessory": [["glasses", 1]],
        "accessory_color": ACC_COLORS,
    },
    # The Uchiha everyone knows (docs/WAVE_MANGEKYO.md; living/history/NamedUchiha), built from the parts we have.
    # Itachi: long black hair tied low, the two lines under his eyes.
    "itachi": {
        "skin": [["#e6c6a6", 1]],
        "hair_style": [["ponytail", 1]],
        "hair_color": [["#17161c", 1]],
        "eyes": [["hooded", 1]],
        "eye_color": [["#2a2226", 1]],
        "brows": [["thin", 1]],
        "shirt": [["longsleeve", 1]],
        "shirt_color": [["#1a1a20", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#23242c", 1]],
        "wraps": [[1, 1]],
        "mark": [["tear_lines", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # Shisui: short curly black hair, a wide nose bridge, an open face.
    "shisui": {
        "skin": [["#ddb592", 1]],
        "hair_style": [["messy", 1]],
        "hair_color": [["#1d1a1c", 1]],
        "eyes": [["round", 1]],
        "eye_color": [["#2c2428", 1]],
        "brows": [["thick", 1]],
        "shirt": [["longsleeve", 1]],
        "shirt_color": [["#1c2233", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#1a1a20", 1]],
        "wraps": [[1, 1]],
        "mark": [["none", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # Obito: short black hair and the orange mask with one eye.
    "obito": {
        "skin": [["#e0bd9c", 1]],
        "hair_style": [["short", 1]],
        "hair_color": [["#1b1a1e", 1]],
        "eyes": [["sharp", 1]],
        "eye_color": [["#2a2226", 1]],
        "brows": [["fierce", 1]],
        "shirt": [["longsleeve", 1]],
        "shirt_color": [["#16161a", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#1c1c22", 1]],
        "wraps": [[2, 1]],
        "mark": [["none", 1]],
        "accessory": [["spiral_mask", 1]],
        "accessory_color": ACC_COLORS,
    },
    # The Ash Regent (com.noirm.regent): nobody's but ours. Hair gone the grey of what he sits in, an old burn over one eye.
    "ash_regent": {
        "skin": [["#c6a78e", 1]],
        "hair_style": [["long", 1]],
        "hair_color": [["#b9b5b2", 1]],
        "eyes": [["hawk", 1]],
        "eye_color": [["#3a3236", 1]],
        "brows": [["straight", 1]],
        "shirt": [["wrap", 1]],
        "shirt_color": [["#232026", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#1b1a1f", 1]],
        "wraps": [[3, 1]],
        "mark": [["scar_eye", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # …and on the day the mask came off.
    "obito_bare": {
        "skin": [["#e0bd9c", 1]],
        "hair_style": [["short", 1]],
        "hair_color": [["#1b1a1e", 1]],
        "eyes": [["sharp", 1]],
        "eye_color": [["#2a2226", 1]],
        "brows": [["fierce", 1]],
        "shirt": [["longsleeve", 1]],
        "shirt_color": [["#16161a", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#1c1c22", 1]],
        "wraps": [[2, 1]],
        "mark": [["none", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # Madara: a wild black mane down his back, heavy lids.
    "madara": {
        "skin": [["#e2c0a0", 1]],
        "hair_style": [["wild_mane", 1]],
        "hair_color": [["#15151b", 1]],
        "eyes": [["hooded", 1]],
        "eye_color": [["#241e22", 1]],
        "brows": [["fierce", 1]],
        "shirt": [["longsleeve", 1]],
        "shirt_color": [["#1a1b26", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#1a1b22", 1]],
        "wraps": [[0, 1]],
        "mark": [["none", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # Izuna: the long hair tied behind him, a younger face than his brother.
    "izuna": {
        "skin": [["#e6c8aa", 1]],
        "hair_style": [["high_ponytail", 1]],
        "hair_color": [["#17171d", 1]],
        "eyes": [["keen", 1]],
        "eye_color": [["#2a2226", 1]],
        "brows": [["thin", 1]],
        "shirt": [["longsleeve", 1]],
        "shirt_color": [["#20243a", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#1c1d26", 1]],
        "wraps": [[1, 1]],
        "mark": [["none", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # Nagato: hair the red of old brick to his waist, skin that hasn't seen the sun, bandages up both arms, ash-grey wrappings.
    "nagato": {
        "skin": [["#ead9ca", 1]],
        "hair_style": [["long", 1]],
        "hair_color": [["#7e2c28", 1]],
        "eyes": [["hooded", 1]],
        "eye_color": [["#6f6590", 1]],
        "brows": [["soft", 1]],
        "shirt": [["wrap", 1]],
        "shirt_color": [["#4b4654", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#2d2934", 1]],
        "wraps": [[3, 1]],
        "mark": [["none", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # The stranger with six bodies (rinnegan/RinneStranger): nobody's but ours. White hair, a bandaged face, road-worn violet grey.
    "wheel_stranger": {
        "skin": [["#d2b49c", 1]],
        "hair_style": [["ponytail", 1]],
        "hair_color": [["#e6e2ea", 1]],
        "eyes": [["hawk", 1]],
        "eye_color": [["#8d7fbe", 1]],
        "brows": [["straight", 1]],
        "shirt": [["turtleneck", 1]],
        "shirt_color": [["#39333f", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#26222b", 1]],
        "wraps": [[3, 1]],
        "mark": [["none", 1]],
        "accessory": [["mouth_wraps", 1]],
        "accessory_color": ACC_COLORS,
    },
    # The six somebody dead already keeps standing: all sorts of people, all in what they were buried in.
    "shroud": {
        "skin": [["#d8d0ca", 3], ["#c9bfb8", 2], ["#b3a79e", 1], ["#8f8279", 1]],
        "hair_style": [["long", 2], ["short", 2], ["spiky", 2], ["swept", 2], ["topknot", 1], ["buzz", 1], ["messy", 2], ["ponytail", 1], ["bun", 1]],
        "hair_color": [["#8b8583", 2], ["#4a4346", 2], ["#c9c3bd", 2], ["#6d4a3e", 1], ["#a7876a", 1], ["#2b272c", 1]],
        "eyes": [["narrow", 2], ["sharp", 2], ["round", 1], ["hooded", 2]],
        "eye_color": [["#7c71a6", 1]],
        "brows": [["thin", 2], ["straight", 2], ["fierce", 1]],
        "shirt": [["wrap", 3], ["longsleeve", 1]],
        "shirt_color": [["#d5ccbc", 2], ["#c6bcab", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#b9ae9d", 1], ["#a89d8d", 1]],
        "wraps": [[3, 1]],
        "mark": [["none", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # Fugaku: brown-black hair to the jaw, a stern brow.
    "fugaku": {
        "skin": [["#d8ae88", 1]],
        "hair_style": [["side_bangs", 1]],
        "hair_color": [["#2a211e", 1]],
        "eyes": [["narrow", 1]],
        "eye_color": [["#2c2428", 1]],
        "brows": [["straight", 1]],
        "shirt": [["longsleeve", 1]],
        "shirt_color": [["#2a2e3a", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#20222a", 1]],
        "wraps": [[0, 1]],
        "mark": [["none", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # Garou, the Human Monster: silver-white hair swept up in spikes, sharp golden eyes under fierce thin brows, a tight
    # black long-sleeved shirt and loose black trousers.
    "human_monster": {
        "skin": [["#e8bc98", 1]],
        "hair_style": [["spiky", 1]],
        "hair_color": [["#dfe2e8", 1]],
        "eyes": [["sharp", 1]],
        "eye_color": [["#d8a820", 1]],
        "brows": [["fierce", 1]],
        "shirt": [["longsleeve", 1]],
        "shirt_color": [["#1a1a1f", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#26262c", 1]],
        "wraps": [[0, 1]],
        "mark": [["none", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # Silver Fang (Bang), the old master of the Water Stream fist: white hair combed back, thick white brows, narrow
    # eyes, a black long-sleeved training shirt and pale trousers.
    "silver_fang": {
        "skin": [["#dba67f", 1]],
        "hair_style": [["swept", 1]],
        "hair_color": [["#eceef0", 1]],
        "eyes": [["narrow", 1]],
        "eye_color": [["#4a5a68", 1]],
        "brows": [["thick", 1]],
        "shirt": [["longsleeve", 1]],
        "shirt_color": [["#1e1f26", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#b9b2a2", 1]],
        "wraps": [[0, 1]],
        "mark": [["none", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # Suiryu, master of the Void Fist: long black hair tied high, sharp eyes, bare strong arms in a dark sleeveless
    # top, white trousers.
    "slug_princess": {
        "skin": [["#f0c9a8", 1]],
        "hair_style": [["twin_tails", 1]],
        "hair_color": [["#e3cf8f", 1]],
        "eyes": [["sharp", 1]],
        "eye_color": [["#9a6a34", 1]],
        "brows": [["thin", 1]],
        "shirt": [["wrap", 1]],
        "shirt_color": [["#b9bec6", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#2b3550", 1]],
        "wraps": [[0, 1]],
        "mark": [["diamond", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    "void_master": {
        "skin": [["#e3b48f", 1]],
        "hair_style": [["high_ponytail", 1]],
        "hair_color": [["#16161a", 1]],
        "eyes": [["sharp", 1]],
        "eye_color": [["#3a2a1e", 1]],
        "brows": [["fierce", 1]],
        "shirt": [["sleeveless", 1]],
        "shirt_color": [["#20222a", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#e4ddcc", 1]],
        "wraps": [[0, 1]],
        "mark": [["none", 1]],
        "accessory": [["none", 1]],
        "accessory_color": ACC_COLORS,
    },
    # Shibi Aburame, head of the clan: short dark spiky hair, the clan's dark glasses, a high collar under his coat.
    "aburame_head": {
        "skin": [["#e0ac84", 1]],
        "hair_style": [["spiky", 1]],
        "hair_color": [["#241e1c", 1]],
        "eyes": [["narrow", 1]],
        "eye_color": [["#2a2a2e", 1]],
        "brows": [["fierce", 1]],
        "shirt": [["turtleneck", 1]],
        "shirt_color": [["#3a4038", 1]],
        "pants": [["long", 1]],
        "pants_color": [["#2a2c30", 1]],
        "wraps": [[1, 1]],
        "mark": [["none", 1]],
        "accessory": [["shades", 1]],
        "accessory_color": ACC_COLORS,
    },
}

# The other canon clans (docs/CLANS.md): the generic table with each clan's physical traits on top
# (hair, eyes, face marks, accessories). Our own descriptions of canon looks; no franchise art.
def clan_table(**over):
    t = dict(CLANS["generic"])
    t.update(over)
    return t


CLANS.update({
    # The people of a village (merchants, neighbours, children, the chief): everyday clothes in warm colours, no masks,
    # scars or bandages, so they don't pass for ninjas.
    "villager": clan_table(
        hair_style=[["short", 4], ["messy", 3], ["bowl", 2], ["bun", 3], ["ponytail", 2], ["long", 2], ["side_bangs", 2],
                    ["braid", 2], ["topknot", 1], ["swept", 2], ["curly", 2]],
        hair_color=[["#2a2522", 5], ["#4a3426", 5], ["#141414", 4], ["#6a4a2a", 3], ["#c7ccd2", 2], ["#8a3a22", 1], ["#7a7f88", 1]],
        shirt=[["wrap", 6], ["longsleeve", 4], ["tee", 2]],
        shirt_color=[["#a8743a", 3], ["#7a8a4a", 3], ["#a85a3c", 3], ["#3f5f86", 3], ["#d8ccb0", 3], ["#7a4a6a", 2], ["#3f7a72", 2], ["#c79a4a", 2]],
        pants=[["long", 4], ["capri", 2]],
        pants_color=[["#5a4632", 4], ["#4a4a44", 3], ["#3a4658", 3], ["#8a7a5c", 2]],
        wraps=[[0, 1]],
        mark=[["none", 8], ["freckles", 1]], accessory=[["none", 14], ["glasses", 1]]),
    "nara": clan_table(
        skin=w(SKIN, light=3, fair=4, medium=2),
        hair_style=[["high_ponytail", 6], ["ponytail", 2], ["topknot", 2]],
        hair_color=[["#1b1c22", 4], ["#2a2224", 3], ["#2b1d16", 3]],
        eyes=[["narrow", 4], ["sharp", 2]], eye_color=[["#2a2a2e", 3], ["#3a2a1e", 3]],
        brows=[["thin", 3], ["soft", 2]],
        mark=[["none", 10], ["scar_nose", 2]], accessory=[["none", 12], ["head_bandage", 1]]),
    "akimichi": clan_table(
        skin=w(SKIN, fair=3, medium=3, tan=2),
        hair_style=[["wild_mane", 4], ["long", 3], ["spiky", 2], ["shoulder_messy", 2]],
        hair_color=[["#8a3a22", 4], ["#6a3a22", 3], ["#a8743a", 2], ["#4a3020", 1]],
        eyes=[["round", 4], ["wide", 2]], eye_color=[["#3a2a1e", 3], ["#5a3c24", 3]],
        brows=[["thick", 3], ["soft", 2]],
        mark=[["swirls", 8], ["none", 2]], accessory=[["none", 12], ["head_bandage", 2]]),
    "yamanaka": clan_table(
        skin=w(SKIN, pale=4, light=3, fair=1),
        hair_style=[["high_ponytail", 4], ["long", 3], ["ponytail", 3], ["side_bangs", 2]],
        hair_color=[["#e6cf8e", 4], ["#f2e6be", 3], ["#e3c26a", 2]],
        eyes=[["wide", 3], ["round", 3]], eye_color=[["#9ec4e8", 4], ["#8ab0c8", 3], ["#a8c8c0", 2]],
        brows=[["thin", 3], ["soft", 3]],
        mark=[["none", 12], ["freckles", 1]], accessory=[["none", 12], ["face_bandage", 1]]),
    "aburame": clan_table(
        skin=w(SKIN, pale=3, light=3, fair=2),
        hair_style=[["spiky", 3], ["short", 3], ["messy", 2], ["buzz", 1]],
        hair_color=[["#1b1c22", 4], ["#2a2224", 3], ["#2b1d16", 2]],
        eyes=[["narrow", 4], ["sharp", 2]],
        shirt=[["turtleneck", 5], ["longsleeve", 3]],
        mark=[["none", 12]], accessory=[["shades", 10], ["none", 1]]),
    "inuzuka": clan_table(
        skin=w(SKIN, fair=2, medium=3, tan=3),
        hair_style=[["wild_mane", 4], ["spiky", 4], ["messy", 3]],
        hair_color=[["#3a2618", 4], ["#4a3020", 3], ["#2b1d16", 2]],
        eyes=[["sharp", 5], ["narrow", 2]], eye_color=[["#3a2a1e", 3], ["#6a4a2a", 3]],
        brows=[["fierce", 4], ["thick", 2]],
        mark=[["fangs", 10], ["none", 1]], accessory=[["none", 12], ["head_bandage", 1]]),
    "hatake": clan_table(
        skin=w(SKIN, light=3, fair=3),
        hair_style=[["spiky", 6], ["messy", 2]],
        hair_color=[["#d8d4cc", 4], ["#b8b6b0", 3], ["#f2f0ea", 2]],
        eyes=[["narrow", 4], ["round", 2]], eye_color=[["#2a2a2e", 3], ["#3a3a40", 2]],
        mark=[["none", 8], ["scar_eye", 3]], accessory=[["mask", 8], ["none", 3]]),
    "sarutobi": clan_table(
        skin=w(SKIN, fair=3, medium=3, tan=2),
        hair_style=[["spiky", 4], ["short", 3], ["swept", 2], ["messy", 2]],
        hair_color=[["#3a2618", 4], ["#2a2224", 3], ["#4a3020", 2]],
        eyes=[["round", 3], ["sharp", 3]],
        mark=[["none", 9], ["scar_nose", 1], ["stripes", 1]]),
    "kaguya": clan_table(
        skin=w(SKIN, pale=6, light=2),
        hair_style=[["long", 4], ["side_bangs", 3], ["slick_back", 2], ["ponytail", 2]],
        hair_color=[["#f2f0ea", 5], ["#d8d4cc", 3]],
        eyes=[["sharp", 4], ["narrow", 2]], eye_color=[["#3e6b45", 4], ["#4e8a4a", 3]],
        mark=[["diamond", 6], ["none", 4]], accessory=[["none", 12]]),
    "hozuki": clan_table(
        skin=w(SKIN, pale=4, light=3),
        hair_style=[["spiky", 3], ["messy", 3], ["long", 2], ["shoulder_messy", 2]],
        hair_color=[["#b8c8d8", 4], ["#9ec4e8", 3], ["#d8d4cc", 3]],
        eyes=[["sharp", 4], ["wide", 2]], eye_color=[["#8a5ab0", 4], ["#5a3a6a", 3]],
        mark=[["fangs", 6], ["none", 4]]),
    "yuki": clan_table(
        skin=w(SKIN, pale=6, light=2),
        hair_style=[["long", 5], ["hime", 3], ["side_bangs", 2], ["bun", 1]],
        hair_color=[["#141418", 5], ["#1b1c22", 3]],
        eyes=[["round", 3], ["wide", 3]], eye_color=[["#3a2a22", 3], ["#2a2a2e", 3]],
        brows=[["soft", 4], ["thin", 3]],
        mark=[["none", 12]], accessory=[["none", 10], ["mask", 1]]),
    "chinoike": clan_table(
        skin=w(SKIN, pale=4, light=3),
        hair_style=[["long", 3], ["spiky", 2], ["messy", 2], ["hime", 2]],
        hair_color=[["#2a1418", 4], ["#141418", 3], ["#3a1a1e", 2]],
        eyes=[["sharp", 4], ["narrow", 2]], eye_color=[["#8e2b2b", 5], ["#a83030", 3]],
        mark=[["tear_lines", 3], ["none", 6]]),
    "kurama": clan_table(
        skin=w(SKIN, pale=5, light=3),
        hair_style=[["long", 4], ["side_bangs", 3], ["hime", 2], ["bun", 2]],
        hair_color=[["#2b1d16", 4], ["#1b1c22", 3]],
        eyes=[["wide", 3], ["round", 3]], eye_color=[["#7a2a24", 3], ["#5a3c24", 3]],
        brows=[["soft", 4], ["thin", 2]],
        mark=[["none", 12]], accessory=[["none", 12], ["head_bandage", 1]]),
    "fuma": clan_table(
        hair_style=[["spiky", 3], ["swept", 3], ["long", 2], ["topknot", 2]],
        hair_color=[["#141418", 4], ["#2a2224", 3], ["#3a2618", 2]],
        eyes=[["sharp", 4], ["narrow", 2]],
        mark=[["war_paint", 2], ["none", 8]], accessory=[["mask", 2], ["none", 8]]),
    "iburi": clan_table(
        skin=w(SKIN, pale=6, light=2),
        hair_style=[["messy", 3], ["shoulder_messy", 3], ["long", 2]],
        hair_color=[["#8e9096", 4], ["#5a5c62", 3], ["#b8b6b0", 2]],
        eyes=[["narrow", 4], ["round", 1]], eye_color=[["#7a7f86", 4], ["#5a5a62", 3]],
        mark=[["none", 10]], accessory=[["face_bandage", 3], ["none", 6]]),
    "jugo": clan_table(
        skin=w(SKIN, light=3, fair=3),
        hair_style=[["spiky", 5], ["wild_mane", 4]],
        hair_color=[["#e07a2e", 4], ["#f0a030", 3], ["#e85a2a", 2]],
        eyes=[["wide", 3], ["round", 3]], eye_color=[["#c9a445", 4], ["#a8743a", 2]],
        brows=[["soft", 3], ["thick", 2]],
        mark=[["none", 8], ["war_paint", 1]]),
    "kamizuru": clan_table(
        hair_style=[["messy", 3], ["spiky", 2], ["bun", 2], ["long", 2]],
        hair_color=[["#2a2224", 4], ["#3a2618", 3], ["#c9a445", 1]],
        eye_color=[["#c9a445", 4], ["#a8743a", 2]],
        mark=[["stripes", 3], ["none", 6]], accessory=[["mask", 2], ["none", 8]]),
    "yotsuki": clan_table(
        skin=w(SKIN, brown=5, dark=4, tan=2),
        hair_style=[["spiky", 3], ["slick_back", 3], ["short", 2], ["undercut", 2], ["buzz", 2]],
        hair_color=[["#f2f0ea", 4], ["#e3c26a", 3], ["#d8d4cc", 2]],
        eyes=[["sharp", 4], ["narrow", 2]], brows=[["fierce", 4], ["thick", 2]],
        mark=[["stripes", 2], ["scar_eye", 1], ["none", 6]], accessory=[["shades", 2], ["none", 8]]),
    "kazekage": clan_table(
        skin=w(SKIN, light=3, fair=3),
        hair_style=[["spiky", 3], ["messy", 3], ["short", 2], ["swept", 2]],
        hair_color=[["#8a1e1e", 4], ["#b4462e", 3], ["#c08a48", 2]],
        eyes=[["narrow", 4], ["sharp", 2]], eye_color=[["#3aa8a0", 4], ["#3e6b45", 3]],
        mark=[["none", 10], ["tear_lines", 1]]),
    "kurogane": clan_table(
        skin=w(SKIN, fair=3, medium=3),
        hair_style=[["topknot", 5], ["long", 2], ["slick_back", 2], ["bun", 2]],
        hair_color=[["#141418", 4], ["#2a2224", 3], ["#3a2618", 2]],
        eyes=[["sharp", 4], ["narrow", 2]], brows=[["fierce", 4], ["thin", 2]],
        mark=[["scar_eye", 2], ["none", 6]], accessory=[["none", 12]]),
    "shimura": clan_table(
        hair_style=[["short", 3], ["swept", 3], ["slick_back", 2], ["buzz", 2]],
        hair_color=[["#2a2224", 4], ["#5a5c62", 3], ["#141418", 2]],
        eyes=[["narrow", 5], ["sharp", 2]],
        mark=[["scar_eye", 1], ["none", 6]], accessory=[["face_bandage", 3], ["eyepatch", 1], ["none", 6]]),
    "hoshigaki": clan_table(
        skin=[["#7a8a9a", 4], ["#6a7e8e", 3], ["#8a98a4", 2]],
        hair_style=[["spiky", 5], ["wild_mane", 3]],
        hair_color=[["#2b3a6e", 4], ["#2f3f6a", 3], ["#2f5a3a", 1]],
        eyes=[["narrow", 4], ["sharp", 3]], eye_color=[["#d8d4cc", 4], ["#b8b6b0", 2]],
        mark=[["stripes", 6], ["fangs", 4]], accessory=[["none", 12]]),
    "might": clan_table(
        skin=w(SKIN, fair=4, medium=2),
        hair_style=[["bowl", 8], ["short", 2]],
        hair_color=[["#141414", 6], ["#1b1c22", 2]],
        eyes=[["round", 5], ["wide", 2]], brows=[["thick", 8]],
        shirt=[["turtleneck", 6], ["tee", 2]], shirt_color=[["#3e7a2e", 6], ["#2f5a3a", 2], ["#23252c", 1]],
        pants=[["long", 6]], pants_color=[["#3e7a2e", 6], ["#2f5a3a", 2]],
        wraps=[[1, 4], [3, 2], [0, 1]],
        mark=[["none", 12]], accessory=[["none", 12]]),
})

# A generated clan's members share a family look (seed bits 48-63 = the clan): most of them
# wear the family mark, and half share the family hair colour.
FAMILY = {
    "mark": [["fangs", 3], ["swirls", 3], ["war_paint", 2], ["stripes", 2], ["whiskers", 1], ["none", 3]],
    "mark_chance": 70,
    "hair_chance": 50,
}

TINTED_ACCESSORIES = ["mask"]


# ---------------------------------------------------------------------------
# The finer features (the character wave): picked with a second row of dice.
# ---------------------------------------------------------------------------

# What a first pick may really be: a hairstyle's near relatives, less round eyes, more kinds of brows.
COUSINS = {
    "hair_style": {
        "spiky": [["spiky", 4], ["drill_spikes", 1], ["flame_spikes", 2], ["porcupine", 1], ["windswept", 3], ["crown_spikes", 2], ["spiky_fringe", 2], ["spiky_tail", 1], ["spiky_long", 1]],
        "messy": [["messy", 3], ["plain_short", 2], ["bedhead", 2], ["messy_layers", 3], ["shaggy", 2], ["wolf_cut", 2], ["curly", 1]],
        "short": [["short", 3], ["side_part", 3], ["plain_short", 3], ["close_crop", 2], ["taper", 2], ["crop", 2], ["parted", 1], ["curly", 1], ["mushroom", 1]],
        "swept": [["swept", 3], ["side_part", 2], ["medium", 1], ["swept_long", 2], ["parted", 2], ["windswept", 2], ["wave", 1]],
        "bowl": [["bowl", 5], ["plain_short", 2], ["mushroom", 3]],
        "long": [["long", 3], ["plain_long", 3], ["tucked", 2], ["soft_waves", 2], ["medium", 1], ["swept_long", 2], ["half_up", 2], ["wave", 2], ["curtain", 2], ["ronin", 1], ["spiky_long", 1]],
        "ponytail": [["ponytail", 4], ["low_tail", 4], ["rat_tail", 1], ["side_ponytail", 1], ["half_up", 2], ["spiky_tail", 2]],
        "high_ponytail": [["high_ponytail", 5], ["spiky_tail", 2], ["ronin", 1]],
        "topknot": [["topknot", 4], ["shaved_knot", 2], ["ronin", 2]],
        "bun": [["bun", 3], ["low_bun", 3], ["bun_tails", 2], ["horn_buns", 1], ["bob", 2]],
        "hime": [["hime", 4], ["plain_long", 2], ["round_bob", 2], ["veil_bangs", 2], ["bob", 2], ["curtain", 1]],
        "braid": [["braid", 4], ["side_braid", 3], ["twin_braids", 2]],
        "side_bangs": [["side_bangs", 3], ["round_bob", 2], ["tucked", 2], ["medium", 2], ["bob", 3], ["veil_bangs", 1], ["curtain", 2], ["crescent", 1]],
        "shoulder_messy": [["shoulder_messy", 3], ["tucked", 1], ["soft_waves", 1], ["wolf_cut", 2], ["mullet", 2], ["shaggy", 2]],
        "wild_mane": [["wild_mane", 5], ["spiky_long", 2], ["shaggy", 1]],
        "twin_tails": [["twin_tails", 3], ["low_tails", 3], ["high_twin_tails", 2], ["drill_tails", 1]],
        "twin_buns": [["twin_buns", 3], ["horn_buns", 1], ["bun_tails", 1]],
        "undercut": [["undercut", 4], ["faux_hawk", 2], ["side_shave", 2]],
        "mohawk": [["mohawk", 3], ["tall_mohawk", 1], ["faux_hawk", 2]],
        "buzz": [["buzz", 4], ["close_crop", 2], ["taper", 2], ["crop", 2]],
        "slick_back": [["slick_back", 4], ["side_part", 1], ["undercut", 1], ["parted", 1]],
        "curly": [["curly", 3], ["puff", 2], ["locs", 1], ["locs_tied", 1]],
        "duck": [["duck", 1]],
    },
    "eyes": {
        "round": [["keen", 3], ["bold", 3], ["round", 2], ["drooping", 1]],
        "wide": [["wide", 2], ["bold", 3], ["keen", 2]],
        "sharp": [["sharp", 5], ["fox", 2], ["hawk", 2], ["keen", 2]],
        "narrow": [["narrow", 4], ["hooded", 3], ["slit", 1]],
    },
    "brows": {
        "thin": [["thin", 3], ["arched", 2], ["straight", 3]],
        "fierce": [["angled", 3], ["straight", 3], ["fierce", 2], ["split", 1]],
        "soft": [["soft", 3], ["short", 2], ["arched", 2]],
        "thick": [["thick", 3], ["bushy", 1]],
    },
}

# Styles that keep their own front, whatever fringe the dice say.
OWN_FRINGE = ["buzz", "crop", "mohawk", "tall_mohawk", "faux_hawk", "undercut", "side_shave", "shaved_knot", "slick_back", "hime", "veil_bangs", "bowl", "mushroom",
              "puff", "locs", "locs_tied", "curly", "curtain", "crescent", "bob", "side_part", "close_crop", "taper", "round_bob"]
# Hair that grows on brown and dark skin more often: this many in a hundred wear one of these instead.
CURLS = {"skins": ["#b07650", "#8a5a3c", "#6a4330"], "chance": 34,
         "men": [["puff", 2], ["locs", 3], ["locs_tied", 2], ["curly", 2], ["crop", 3], ["buzz", 2]],
         "women": [["puff", 4], ["locs", 2], ["locs_tied", 3], ["curly", 3], ["twin_braids", 2]]}
# An older one's hair: "" is the colour it always was.
OLDER_HAIR = [["", 4], ["#9a9894", 3], ["#c9c5bd", 2], ["#6f6d6b", 2]]

# How many in a hundred are women, by the first hairstyle picked (25 for one that isn't here).
WOMEN_BY_HAIR = {"hime": 96, "twin_tails": 96, "twin_buns": 94, "bun": 80, "braid": 82, "side_bangs": 66, "long": 46, "ponytail": 42, "high_ponytail": 44,
                 "curly": 45, "bowl": 12, "short": 26, "messy": 20, "duck": 14, "spiky": 12, "wild_mane": 16, "swept": 18, "topknot": 14, "buzz": 5, "mohawk": 12, "undercut": 16, "slick_back": 14}

MEN = {
    "jaw": [["soft", 3], ["square", 3], ["sharp", 4], ["round", 1], ["long", 2]],
    "nose": [["straight", 4], ["pointed", 3], ["hooked", 2], ["broad", 2], ["strong", 2], ["long", 1], ["flat", 1], ["button", 1]],
    "mouth": [["neutral", 6], ["thin", 3], ["frown", 2], ["wide", 2], ["smirk", 1], ["smile", 1], ["full", 1]],
    "lashes": [["plain", 1]],
    "beard": [["none", 30], ["stubble", 7], ["goatee", 3], ["full", 3], ["chin_strap", 1], ["mutton_chops", 1], ["moustache", 1], ["thin_moustache", 1], ["soul_patch", 2], ["circle", 2]],
    "earrings": [["none", 14], ["studs", 2], ["hoops", 1], ["cuffs", 1], ["magatama", 1]],
    "strength": [["0", 2], ["1", 5], ["2", 4], ["3", 1]],
    "width": [["-2", 1], ["-1", 3], ["0", 5], ["1", 3], ["2", 2], ["3", 1]],
    "fringe": [["own", 10], ["swept_left", 1], ["swept_right", 1], ["messy", 1], ["wisps", 1], ["one_eye", 1], ["strands", 1]],
    "ornament": [["none", 30], ["bandage", 2], ["feather", 1], ["beads", 1]],
}
WOMEN = {
    "jaw": [["soft", 5], ["heart", 5], ["round", 2], ["sharp", 2]],
    "nose": [["small", 4], ["straight", 3], ["button", 3], ["upturned", 2], ["pointed", 2]],
    "mouth": [["neutral", 4], ["small", 5], ["full", 3], ["thin", 2], ["smile", 2], ["smirk", 1]],
    "lashes": [["long", 5], ["thick", 2], ["lower", 2], ["plain", 1]],
    "beard": [["none", 1]],
    "earrings": [["none", 9], ["studs", 3], ["hoops", 2], ["drops", 2], ["magatama", 1], ["tassels", 1]],
    "strength": [["0", 5], ["1", 5], ["2", 1]],
    "width": [["-3", 1], ["-2", 3], ["-1", 4], ["0", 3], ["1", 1]],
    "fringe": [["own", 8], ["sidelocks", 3], ["swept_left", 1], ["swept_right", 1], ["parted", 1], ["curtain", 1], ["one_eye", 1], ["strands", 1], ["short", 1]],
    "ornament": [["none", 14], ["pins", 2], ["ribbon", 2], ["flower", 2], ["sticks", 1], ["beads", 1], ["bells", 1]],
}
EVERYBODY = {
    "expression": [["calm", 12], ["bored", 1], ["smirk", 1], ["sad", 1]],
    "age": [["adult", 9], ["young", 3], ["older", 2]],
    "iris": [["plain", 10], ["two_tone", 2], ["ring", 1], ["flecks", 1]],
    "detail": [["none", 12], ["bags", 2], ["dark_circles", 1]],
    "wrap_style": [["clean", 4], ["loose", 3], ["crossed", 2], ["torn", 1]],
    "scruff": [["none", 5], ["light", 2], ["worn", 1]],
    "ornament_color": [["#b8261f", 4], ["#2b3a6e", 2], ["#d8d4cc", 2], ["#e0a030", 1], ["#5a2a8a", 1], ["#3aa8a0", 1], ["#f0b8c8", 1]],
}
# What one clan has its own way: these tables stand in for the ones above, for men and women alike.
OWN_WAY = {
    "villager": {"expression": [["calm", 8], ["cheerful", 5], ["bored", 1], ["smirk", 1]], "strength": [["0", 5], ["1", 3]], "age": [["adult", 7], ["young", 2], ["older", 4]],
                 "scruff": [["none", 1]]},
    "akimichi": {"width": [["3", 2], ["4", 3], ["5", 3]], "jaw": [["round", 5], ["square", 2]], "nose": [["broad", 3], ["button", 2], ["straight", 1]]},
    "hozuki": {"mouth": [["fangs", 5], ["grin", 1], ["thin", 1]], "width": [["-3", 2], ["-2", 3], ["-1", 2]]},
    "hoshigaki": {"mouth": [["fangs", 5], ["grin", 1]], "strength": [["2", 2], ["3", 3]], "width": [["1", 2], ["2", 3], ["3", 2]]},
    "inuzuka": {"mouth": [["fangs", 4], ["neutral", 2], ["smirk", 2]]},
    "might": {"brows": [["bushy", 1]], "strength": [["3", 1]], "eyes": [["round", 4], ["bold", 2]]},
    "yotsuki": {"strength": [["2", 3], ["3", 4]], "nose": [["broad", 4], ["straight", 2]], "mouth": [["full", 4], ["neutral", 3]]},
    "jugo": {"strength": [["2", 2], ["3", 3]], "width": [["1", 2], ["2", 2], ["3", 1]]},
    "senju": {"strength": [["1", 2], ["2", 4], ["3", 1]]},
    "hyuga": {"expression": [["calm", 1]], "scruff": [["none", 4], ["light", 1]]},
    "uchiha": {"expression": [["calm", 10], ["bored", 1]]},
    "aburame": {"expression": [["calm", 1]]},
    "kaguya": {"detail": [["dark_circles", 3], ["none", 2]]},
    "iburi": {"detail": [["bags", 2], ["dark_circles", 2], ["none", 3]]},
    "shroud": {"expression": [["calm", 1]], "beard": [["none", 1]], "earrings": [["piercings", 1]], "detail": [["dark_circles", 1]], "age": [["adult", 1]], "scruff": [["none", 1]]},
}

# The named ones: said outright (hair and eyes too, where the first picks had nothing as fitting).
PEOPLE = {
    "taijutsu_master": {"jaw": "square", "brows": "bushy", "nose": "strong", "mouth": "smile", "strength": "3", "width": "1", "expression": "cheerful"},
    "copy_ninja": {"hair_style": "windswept", "jaw": "sharp", "eyes": "hooded", "brows": "straight", "strength": "2"},
    "sage_hermit": {"jaw": "long", "nose": "hooked", "age": "older", "beard": "long", "strength": "1", "detail": "crows_feet"},
    "ninjutsu_scholar": {"jaw": "long", "nose": "long", "mouth": "thin", "age": "older", "beard": "goatee", "strength": "0", "detail": "bags"},
    "medic": {"jaw": "heart", "nose": "small", "mouth": "small", "lashes": "long", "brows": "soft", "strength": "0", "width": "-1", "eyes": "keen"},
    "toad_sage": {"jaw": "square", "nose": "broad", "mouth": "wide", "strength": "3", "width": "2", "age": "older", "expression": "cheerful", "eyes": "bold"},
    "snake_sannin": {"jaw": "long", "nose": "pointed", "mouth": "wide", "expression": "smirk", "strength": "1", "width": "-2", "earrings": "magatama", "lashes": "lower"},
    "zabuza": {"jaw": "square", "strength": "3", "width": "2", "wrap_style": "loose", "eyes": "glare"},
    "medic_spy": {"jaw": "soft", "nose": "pointed", "mouth": "thin", "expression": "smirk", "strength": "0", "eyes": "keen"},
    "itachi": {"jaw": "soft", "nose": "straight", "mouth": "neutral", "strength": "1", "width": "-1", "lashes": "long", "fringe": "frame", "detail": "none"},
    "shisui": {"jaw": "sharp", "nose": "broad", "mouth": "neutral", "strength": "1", "hair_style": "curly", "eyes": "bold", "lashes": "lower"},
    "obito": {"jaw": "sharp", "strength": "2"},
    "obito_bare": {"jaw": "sharp", "strength": "2", "mouth": "thin", "nose": "straight"},
    "madara": {"jaw": "sharp", "nose": "straight", "mouth": "thin", "strength": "2", "width": "1", "detail": "bags", "eyes": "hooded"},
    "izuna": {"jaw": "soft", "nose": "small", "mouth": "neutral", "strength": "1"},
    "fugaku": {"jaw": "square", "nose": "strong", "mouth": "frown", "age": "older", "strength": "2", "width": "1"},
    "ash_regent": {"jaw": "long", "nose": "hooked", "mouth": "thin", "strength": "2", "width": "1", "age": "older", "detail": "dark_circles"},
    "nagato": {"jaw": "long", "nose": "straight", "mouth": "thin", "strength": "0", "width": "-3", "expression": "sad", "detail": "dark_circles", "fringe": "one_eye"},
    "wheel_stranger": {"jaw": "sharp", "nose": "pointed", "mouth": "neutral", "strength": "1", "earrings": "piercings"},
    "human_monster": {"jaw": "sharp", "nose": "pointed", "mouth": "grin", "expression": "smirk", "strength": "3", "eyes": "hawk", "hair_style": "flame_spikes"},
    "silver_fang": {"jaw": "long", "nose": "hooked", "mouth": "thin", "age": "older", "beard": "moustache", "strength": "2", "detail": "crows_feet"},
    "slug_princess": {"jaw": "heart", "nose": "small", "mouth": "neutral", "lashes": "long", "strength": "1", "eyes": "keen"},
    "void_master": {"jaw": "square", "nose": "straight", "mouth": "neutral", "strength": "3", "width": "1", "beard": "stubble"},
    "aburame_head": {"jaw": "square", "nose": "strong", "mouth": "neutral", "age": "older", "strength": "1", "beard": "thin_moustache"},
}


def check():
    """Everything named here has to exist: options in PlayerLook's lists are what the painter knows."""
    java = open(os.path.join(ROOT, "src/main/java/com/noirm/creator/PlayerLook.java")).read()
    java = java[:java.index("enum Tone")]
    import re
    slots = {m.group(1): set(re.findall(r'"(\w+)"', m.group(2))) for m in re.finditer(r'[A-Z_0-9]+\("(\w+)",([^;]*?)\)[,;]', java)}
    names = {"hair_style": "hair", "fringe": "hair_fringe", "detail": "eye_detail", "scruff": "weathering", "earrings": "earrings"}

    def see(field, values, where):
        known = slots.get(names.get(field, field))
        if known:
            for v in values:
                assert v in known, "%s: no %s called %s" % (where, field, v)
    for field, table in COUSINS.items():
        for name, row in table.items():
            see(field, [name] + [v for v, _ in row], "COUSINS")
    for where, table in [("MEN", MEN), ("WOMEN", WOMEN), ("EVERYBODY", EVERYBODY)] + list(OWN_WAY.items()):
        for field, row in table.items():
            see(field, [v for v, _ in row], where)
    see("hair_style", OWN_FRINGE + [v for k in ("men", "women") for v, _ in CURLS[k]], "CURLS")
    for who, said in PEOPLE.items():
        assert who in CLANS, who
        for field, v in said.items():
            see(field, [v], who)


def main():
    check()
    looks = {"_comment": "Generated by tools/skingen/ninja_looks.py: appearance tables per clan folder (weights are relative).",
             "clans": CLANS, "family": FAMILY, "tinted_accessories": TINTED_ACCESSORIES, "cousins": COUSINS, "women_by_hair": WOMEN_BY_HAIR,
             "men": MEN, "women": WOMEN, "everybody": EVERYBODY, "own_way": OWN_WAY, "people": PEOPLE,
             "own_fringe": OWN_FRINGE, "curls": CURLS, "older_hair": OLDER_HAIR}
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w") as f:
        json.dump(looks, f, indent=1)
        f.write("\n")
    print("wrote %d clans and people to %s" % (len(CLANS), os.path.relpath(OUT, ROOT)))


if __name__ == "__main__":
    main()
