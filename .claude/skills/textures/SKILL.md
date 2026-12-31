---
name: textures
description: Where every NOIRM texture, icon, sound and generated asset comes from (the tools/*gen scripts), how to regenerate one, and how to add a new generator. Use before changing or adding any PNG, item icon, particle, UI art, skin part, sound or other generated asset.
---

# Textures and generated assets

All art is **ours, drawn by scripts** (no copied images; style rules in `docs/ART_STYLE.md`, UI in `docs/UI.md`).
**Never hand-edit a generated file** (PNG, JSON, lang keys): change the script and rerun it, or the next run overwrites your edit. Every generated folder is listed in `docs/GENERATED.md`.
Run every script from the repository root.

## Who makes what
| Asset | Script | Writes |
|---|---|---|
| Skins of players and ninja, hair, who looks how, eyes and sage marks on account skins | `tools/skingen/gen_look.py [part…]`, `gen_hair.py`, `ninja_looks.py`, `account_eyes.py`, `gen_sage.py` (`look_kit.py` / `hair_kit.py` = the brushes, `pixlib.py` / `hdskin.py` = older helpers). Faces: `assets/noirm/face/shapes.json`, by hand | `textures/entity/look/`, `assets/noirm/hair/`, `assets/noirm/ninja/` |
| Clothes (painted on the skin, meshes that bend, icons) | `tools/wear/gen_wear.py`, `gen_icons.py` (rough look: `raw.py`; stories: `special.py`) | `textures/entity/wear/`, `assets/noirm/wear/`, `textures/item/wear/` |
| Worn gear, clan clothing, drapes | `tools/gear/gen_gear.py`, `more_gear.py`, `armor_wave.py`, `clan_wear.py`, `drape_art.py` | `textures/models/armor/`, item icons |
| Masters' outfits (Copy Ninja armour set), plus the master items' icons | `tools/gear/master_wear.py` (`--preview out.png`), `tools/icons/gen_master_icons.py` (joke novel, training bell, master letter) | `textures/models/armor/copy_ninja_layer_*.png`, item icons and models |
| The Toad Sage's outfit and the Jiraiya-wave items | `tools/gear/toad_sage_wear.py` (`--preview out.png`), `tools/icons/gen_jiraiya_icons.py` | `textures/models/armor/toad_sage_layer_*.png`, item icons and models |
| The toads of Myōboku (every kind) | `tools/beastgen/gen_toad.py` | `models/bb/toad.bbmodel`, `textures/entity/toad/toad.png`, `toad_glow.png` |
| Weapon icons, held models, weapon moves | `tools/weapongen/gen_weapons.py`, `gen_3d.py`, `gen_moves.py`, `swordplay.py` | `textures/item/`, `data/noirm/weapons/stats.json`, moves |
| Animations (moves, styles, seals) | `tools/animgen/gen_anims.py`, `gen_styles.py`, `seals.py` (`motion.py` = the authoring kit) | `assets/noirm/player_animation/`, `data/noirm/jutsu_seals/` |
| Creatures from the entity skills (Shukaku first) | `tools/beastgen/gen_<id>.py` (model + texture + glow from one script; `beastkit.py` = the shared ink painter with round masses, limbs and scale cards; skill `noirm-entity-textures`) | `models/bb/<id>.bbmodel`, `textures/entity/beast/<id>.png`, `<id>_glow.png` |
| Hound fur atlas and layers | `tools/houndgen/gen_hound.py` (`atlas.py`, `paint.py`) | `assets/noirm/hound/atlas.json`, `textures/entity/hound/` |
| Aburame beetles, items, data | `tools/aburamegen/gen_art.py`, `gen_data.py`, `gen_jutsu.py`, `clan_perks.py`, `lang.py` | `textures/entity/aburame/`, Aburame JSON |
| Blockbench models from code | `tools/models/export_beetle.py` (skill `blockbench-model`) | `assets/noirm/models/bb/*.bbmodel` |
| Mangekyō patterns, eye icons | `tools/eyegen/gen_eyes.py` | `textures/entity/mangekyo_patterns.png`, icons |
| Gore marks and decals | `tools/goregen/gen_gore.py` | gore textures |
| Fire/lightning/space-time particles | `tools/vfxgen/gen_particles.py`, `gen_particles_kekkei_a.py`, `gen_spacetime.py` | `textures/particle/` |
| Wood Release blocks | `tools/woodgen/gen_wood.py` | `textures/block/mokuton_*` |
| UI kit atlas | `tools/uigen/gen_ui.py` | `textures/gui/` (one 256x256 atlas per look) |
| Pills, foods, apothecary | `tools/pillgen/gen_pills.py` (`pill_lang.py`) | icons, pill data |
| Nature/jutsu scrolls, chakra paper | `tools/naturegen/gen_items.py` | item icons |
| Guide and effect icons | `tools/icons/gen_guide_icons.py`, `gen_effect_icons.py` | item / mob_effect icons |
| Bingo book icon | `tools/bingogen/gen_book.py` | item icon |
| Kamui stone, vortex, vortex rim (and its 512 px screen copy), eyepatch | `tools/kamuigen/gen_kamui.py` | block, entity, armour layer and item textures |
| Sounds | `tools/soundgen/gen_sounds.py` (`recipes.py`, `dsp.py`; `docs/SOUND.md`) | `assets/noirm/sounds/`, `sounds.json` |
| Advancements | `tools/advancements/gen_advancements.py` | `data/noirm/advancements/` |
| Command docs | `tools/docs/gen_commands.py` | `docs/COMMANDS.md` |

Not sure who wrote a file? `grep -rl "<file name>" tools/` finds the script.

## Change or add art
1. Find the script above; read its docstring (it lists what it writes and the texture layout the game expects).
2. Change the drawing code, rerun the script, and check the result small: open the PNG (they're tiny) or, for an
   entity model, `python3 tools/models/preview.py <model>.bbmodel --texture <png>`.
3. Commit the script **and** the regenerated files together.

## A new generator
- Put it in `tools/<thing>gen/gen_<thing>.py` with a docstring: what it draws, what it writes (paths), the layout.
- Use `tools/skingen/pixlib.py` (Canvas, `tone`, `mix`, `hx`) or numpy + PIL (both installed). Seed any randomness
  so reruns give the same bytes (small diffs).
- Our own designs only; owner references are mood only. Add the row to the table above.
- Textures at 4x for skins and worn gear (256x256 for the 64x64 layout); item icons stay 16x16.
