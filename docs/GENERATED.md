# Generated files: change the generator, never the output

Everything below is written by a script in `tools/`. A hand edit is overwritten the next time someone reruns the
script (this happened with enemy tells written into move JSON that `tools/animgen` rewrites). Run every script from the
repository root, then commit the script **and** its regenerated files together. Not sure who wrote a file?
`grep -rl "<file name>" tools/`. Per-asset detail: skill `textures`.

Paths are under `src/main/resources/` unless they start with `docs/`.

## Hybrid files (data the generator writes AND the owner/code may tune)
| Files | Script | Rule |
|---|---|---|
| `data/noirm/combat/moves/{kunai,staff,sword}/`, `combat/styles/weapon_*.json`, `weapons/stats.json` | `tools/weapongen/gen_moves.py` | Change numbers in the script, rerun it, then `swordplay.py` (the weapon animations follow the moves). The script's own header allows "edit the JSON and **stop running** the script": do that only for a whole move set and say so in the commit. |
| `data/noirm/combat/moves/{basic,brawler,strong_fist,gentle_fist,clinch,beast}/`, `combat/styles/{basic,brawler,strong_fist,gentle_fist,beast}.json` | `tools/animgen/gen_moves_unarmed.py` | Fields it sets are overwritten; fields it doesn't set (chakra, pierce, clinch…) survive. New behaviour like **tells** goes in code or in a field the script leaves alone, not in a field it writes. |
| `data/noirm/combat/moves/<style>/`, `combat/styles/<style>.json` for the ten styles and four weapon styles | `tools/animgen/gen_styles.py` (then `check_moves.py`) | Same as above. |

## Combat and animation
| Files | Script | Regenerate |
|---|---|---|
| `assets/noirm/player_animation/gym_*.json` | `tools/animgen/gen_gym.py` (solver `gym.py`) | `python3 tools/animgen/gen_gym.py --sheet /tmp/gym.png [names]` draws a contact sheet too. |
| `assets/noirm/models/item/3d/lift_*`, `textures/item/3d/lift_*.png`, `assets/noirm/gym/lifts.json` | `tools/weapongen/lifts.py` | `python3 tools/weapongen/lifts.py [names]`; look with `tools/weapongen/draw.py`. |
| `data/noirm/combat/moves/<style>/`, `combat/styles/<style>.json` for the redesign's flow styles (Untrained, Garou, then the other four) | `tools/animgen/gen_flow_styles.py` (then `check_moves.py`, which also checks decks, positions and the N28 wind-up holds) | Same as above. |
| `assets/noirm/player_animation/*.json` (moves, stances, dodges) | `tools/animgen/gen_anims.py` (`motion.py` = kit), `gen_styles.py`, `gen_flow_styles.py`, `gen_own_stances.py` (stances picked in the creator); blades: `tools/weapongen/gen_blade_anims.py` | Order: `gen_moves*.py` → `gen_anims.py` → `gen_blade_anims.py`; check with `check_moves.py`, `check_uv.py`. |
| `data/noirm/jutsu_seals/**`, `player_animation/seals_*.json` | `tools/animgen/seals.py` | `python3 tools/animgen/seals.py` after editing `SEQUENCES`. |
| Style texts in `assets/noirm/lang/*.json` | `tools/animgen/style_lang.py` | Rerun (existing keys are overwritten). |

## Textures, models, icons
| Files | Script | Regenerate |
|---|---|---|
| `textures/entity/look/*.png` (what a skin is painted from), `assets/noirm/hair/`, `textures/entity/hair/`, `assets/noirm/ninja/looks.json`, the overlays for account skins (`*_eyes_*_round.png`, sage) | `tools/skingen/gen_look.py [part…]`, `gen_hair.py`, `ninja_looks.py`, `account_eyes.py`, `gen_sage.py` | Rerun the script. Faces are not generated: `assets/noirm/face/shapes.json` is edited by hand. |
| `textures/models/armor/**`, drapes, `assets/noirm/gear/drapes.json`, clan wear icons/models/recipes, `docs/screenshots/gear-clan-wear.png` | `tools/gear/gen_gear.py`, `more_gear.py`, `armor_wave.py`, `clan_wear.py`, `drape_art.py` (`hd.py` helper) | Rerun the script. |
| `textures/environment/chimney_smoke.png` (chimney smoke columns) | `tools/vfxgen/gen_chimney_smoke.py` | Rerun. |
| Copy Ninja armour set | `tools/gear/master_wear.py` | Rerun. |
| Toad Sage armour set (Jiraiya) | `tools/gear/toad_sage_wear.py` | Rerun. |
| Snake Sannin armour set (Orochimaru) | `tools/gear/snake_sannin_wear.py` | Rerun. |
| Science items, worn layers, lab machines and simulation blocks (`textures/item/{chakra_gauge,weighted_suit,...}`, `textures/models/armor/{weighted_suit,blindfold}_layer_1.png`, `textures/block/sci_*`, `sim_*` (+ `.mcmeta`), their models and blockstates) | `tools/sciencegen/gen_science.py` | Rerun. |
| Jiraiya-wave item icons (contract scroll, toad oil, Rasengan aids, notebook, letters, charm, page) | `tools/icons/gen_jiraiya_icons.py` | Rerun. |
| Orochimaru-wave textures (shed snake skin block, sealed scroll) and their models, blockstate, loot | `tools/icons/gen_orochimaru_icons.py` | Rerun. |
| Toad model and texture (`models/bb/toad.bbmodel`, `textures/entity/toad/toad*.png`) | `tools/beastgen/gen_toad.py` | Rerun (if the owner edits the model in Blockbench, the owner's file wins). |
| Snake model and texture (`models/bb/snake.bbmodel`, `textures/entity/snake/snake*.png`) | `tools/beastgen/gen_snake.py` | Rerun (the owner's Blockbench edits win). |
| Curse Mark skin overlays (`textures/entity/curse/curse_mark_{1,2}.png`) | `tools/skingen/gen_curse_marks.py` | Rerun. |
| Master item icons, training icons, guide icons, effect icons | `tools/icons/gen_master_icons.py`, `gen_training_icons.py`, `gen_guide_icons.py`, `gen_effect_icons.py` | Rerun. |
| `textures/entity/wear/`, `assets/noirm/wear/{wardrobe,looks}.json`, garment meshes | `tools/wear/gen_wear.py [names]` (run from `tools/wear`; `raw.py` = folds, thread, wear; `special.py` = the pieces with a story; `gear_looks.py` = what the older outfits look like, with `data/noirm/wear/special.json`) | Rerun, then `gen_icons.py`. |
| `textures/item/wear/`, icons and item models of clothes | `tools/wear/gen_icons.py [names]` | Rerun after `gen_wear.py`. |
| The clothes window's slots | `tools/wear/gen_slots.py` | Rerun. |
| Training clothes and the green suit (garments) | `tools/wear/training.py` (part of `gen_wear.py`) | `gen_wear.py`, then `gen_icons.py`. |
| The creator's newer clothes (uniform, haori, gi, straw hat, necklaces...) | `tools/wear/more.py` (part of `gen_wear.py`) | `gen_wear.py`, then `gen_icons.py`. |
| `player_animation/gym_*.json` (every exercise, one rep each) | `tools/animgen/gen_gym.py [--sheet out.png] [names]` (`gym.py` = where hands and feet are) | Rerun from the repo root. |
| Stones, bars, rings, hammers, weights, posts, dishes, books: icons and models | `tools/weapongen/gen_gym_items.py` | Rerun. |
| `textures/gui/gym/*` (digits, ring, figure, moves + `moves.json`, journal, dream scroll, blood paper) | `tools/uigen/gen_gym_ui.py` | Rerun. |
| `textures/gui/gym/*` for the mind (seals, leaves, shogi, the arm barrel) | `tools/uigen/gen_mind_ui.py` | Rerun. |
| The skin's fine grain | `tools/skingen/gen_grain.py` | Rerun. |
| `player_animation/{draw,sheathe}_*.json` | `tools/weapongen/gen_draw_anims.py` | Rerun. |
| `player_animation/<weapon moveset>_*.json` | `tools/weapongen/swordplay.py [word]` with `wield.py` | Rerun; `gen_anims.py` no longer writes over them. |
| `textures/item/` weapon icons | `tools/weapongen/gen_weapons.py`, `gen_star.py`, then `gen_item_icons.py` (pictures of the solid models) | Rerun. |
| `models/item/3d/*`, `textures/item/3d/*`, `models/item/` for weapons | `tools/weapongen/gen_3d.py` (with `arms.py`; run it from `tools/weapongen`) | Rerun, then `gen_item_icons.py`. |
| `models/bb/<id>.bbmodel`, `textures/entity/beast/<id>.png`, `<id>_glow.png` | `tools/beastgen/gen_<id>.py` (`beastkit.py`) | Rerun. Edited-in-Blockbench models: the owner's file wins; stop running that generator (say so in the commit). |
| `models/bb/*.bbmodel` (beetle) | `tools/models/export_beetle.py` | Rerun. |
| `assets/noirm/hound/atlas.json`, `textures/entity/hound/` | `tools/houndgen/gen_hound.py` | Rerun. |
| `textures/entity/aburame/`, Aburame items, blocks, models | `tools/aburamegen/gen_art.py` | Rerun. |
| `data/noirm/jutsu/aburame/`, `clans/aburame.json` perks, recipes, loot tables, Aburame lang keys | `tools/aburamegen/gen_jutsu.py`, `clan_perks.py`, `gen_data.py`, `lang.py` | Rerun the script that owns the file. |
| Mangekyō patterns, eye icons | `tools/eyegen/gen_eyes.py` | Rerun. |
| The skin round the eyes (strain, veins, tear), the eye glow, the tomoe discs | `tools/eyegen/gen_eye_marks.py` | Rerun. |
| The path wheel's twelve pictures (`textures/gui/eyes/wheel.png`) | `tools/eyegen/gen_wheel.py` | Rerun. |
| The Rinnegan's bell, rods and stone textures | `tools/rinnegen/gen_textures.py` | Rerun. |
| The eight beasts of the wheel (models and textures) | `tools/beastgen/gen_wheel.py` | Rerun. |
| The six's coats, the wild owners' robe | `tools/rinnegen/gen_coat.py` | Rerun. |
| The moon in the sky and its ground; the pictures of a past | `tools/rinnegen/gen_moon.py`, `tools/rinnegen/gen_past.py` | Rerun. |
| The drawings on the Rinnegan's screen (`signs.png`) | `tools/eyegen/gen_signs.py` | Rerun. |
| Star metal: icons, tools, blocks; worn armour | `tools/weapongen/gen_star.py`; `tools/gear/star_wear.py` | Rerun. |
| The board with a ringed eye | `tools/landgen/gen_wheel_plaque.py` | Rerun. |
| Utsuro, the Hollow; the Warriors' arms | `tools/giantgen/gen_utsuro.py`, `tools/giantgen/arms.py` | Rerun. |
| Black flames (block textures, models, particle) | `tools/eyegen/gen_black_fire.py` | Rerun. |
| The colour seal's icon and model | `tools/eyegen/gen_colour_seal.py` | Rerun. |
| `models/giant/kagemori.bin` (the giant's mesh, bones and stages) | `tools/giantgen/gen_giant.py` | Rerun; the shape is code, not a Blockbench file. |
| `models/bb/crow.bbmodel`, `textures/entity/crow/*.png` | `tools/beastgen/gen_crow.py` | Rerun. Edited in Blockbench: the owner's file wins; stop running the generator. |
| The feather of a planted thought | `tools/eyegen/gen_feather.py` | Rerun. |
| Clan quarter blocks and signs | `tools/landgen/gen_clan_art.py` | Rerun. |
| Gore decals | `tools/goregen/gen_gore.py` | Rerun. |
| `textures/particle/`, `assets/noirm/particles/*.json` | `tools/vfxgen/gen_particles.py` (hard-edged sprites, the written seal circle), `gen_spacetime.py` | Rerun. |
| `player_animation/{draw,let_go}_*.json`, gathering and lending chakra | `tools/animgen/gen_casts.py` | Rerun. |
| Minecraft's own fire, water, smoke and flame (`assets/minecraft/textures/block/*`, `particles/*`, `textures/particle/ink_*.png`) | `tools/vfxgen/gen_vanilla_look.py` | Rerun. |
| `textures/gui/jutsu/<nature>/<name>.png` (each jutsu's picture) | `tools/ink/icons.py` (from pictures the client takes, `client/ink/InkIcons`), drawn ones in `tools/ink/signs.py` | Steps in the script. |
| `assets/noirm/shows/**/*.nbt` (what the J screen plays for each jutsu) | `client/ink/InkRecorder`, in a running client | Record a jutsu again after changing how it looks. |
| `models/bb/hawk.bbmodel`, `textures/entity/hawk/hawk.png` (messenger hawk) | `tools/models/gen_hawk.py` | Rerun. |
| `textures/vfx/coat_*.png` (the plates of a hardened skin) | `tools/vfxgen/gen_coat.py` | Rerun. |
| `textures/block/mokuton_*` | `tools/woodgen/gen_wood.py` | Rerun. |
| DNA item icons, the gene lab's textures, models and blockstate, the Rejection icon | `tools/dnagen/gen_dna.py` | Rerun. |
| `textures/entity/dna/wood_grain_<1-4>.png` (Hashirama cells on the skin) | `tools/skingen/gen_cells.py` | Rerun. |
| `textures/entity/prosthetic/<kind>_<side>.png` (prosthetic arms on the skin) | `tools/skingen/gen_prosthetics.py` | Rerun. |
| `data/noirm/loot_tables/chests/{village/*,outpost,falls_supply,lab_supply}.json` (what our structures' chests hold) | `tools/lootgen/gen_structure_loot.py` | Rerun. |
| `textures/entity/cloak/{skeleton,burn_1..3,marks,seal,white}.png` (the beast cloak's V2 skeleton, burn scars, full-mode marks, the belly seal) | `tools/skingen/gen_cloak.py` | Rerun. |
| Scientific parts, module, Kote and Kote scroll icons; the tool bench's textures, models and blockstate | `tools/bodygen/gen_bodytech.py` | Rerun. |
| `textures/gui/ui/` (one atlas per look) | `tools/uigen/gen_ui.py` | Rerun. |
| `textures/gui/news/scroll.png`, `textures/item/letter.png` (the letter a hawk brings) | `tools/uigen/gen_message_bird.py` | Rerun. |
| `textures/gui/creator/`: the room, the crests, the furniture and icons, the brushed signs, the childhood pictures | `tools/uigen/gen_dojo.py`, `gen_crests.py`, `gen_creator_ui.py`, `gen_glyphs.py`, `gen_scenes.py` | Rerun the one that draws it. |
| `textures/item/{ninja_card,hair_scissors}.png` | `tools/icons/gen_creator_icons.py` | Rerun. |
| `textures/entity/hair/ornaments.png`, `assets/noirm/hair/{ornaments,knots}.json` | `tools/skingen/gen_ornaments.py` | Rerun; the shapes themselves are code (`creator/HairOrnaments`). |
| `textures/gui/world_table/{desk,map,atlas,light,vignette}.png` (the World Table) | `tools/uigen/gen_world_table.py` | Rerun. |
| `textures/entity/impact/cracks.png` (ground cracks under heavy hits) | `tools/impactgen/gen_cracks.py` | Rerun. |
| The 121 wave 3 gifts in `data/noirm/traits/` (every id in the script's table), their `talent.noirm.*` names, the `gift.noirm.family.*` names, and the `family`/`cure` fields of the older 38 | `tools/traitgen/gen_gifts.py` | Edit the table, rerun. |
| The 53 combination and 30 flip gifts in `data/noirm/traits/` (every `gift(...)` line in the script), `data/noirm/trait_growth/rules.json`, the `raise_gift` lesson in each `data/noirm/masters/*.json`, and their `talent.noirm.*` / `gift.noirm.*` lang | `tools/traitgen/gen_growth.py` | Edit the tables, rerun (`--check` first). |
| Pill, food, herb, crop, apothecary icons, models, blockstates, pill data and pill lang | `tools/pillgen/gen_pills.py`, `pill_lang.py` | Rerun. |
| Nature/jutsu scroll and chakra paper icons | `tools/naturegen/gen_items.py` | Rerun. |
| Bingo book icon | `tools/bingogen/gen_book.py` | Rerun. |
| `textures/block/kamui_stone{,_dark}.png`, `entity/kamui_vortex{,_core,_ring,_ring_screen}.png`, `models/armor/eyepatch_layer_1.png`, `item/eyepatch.png` | `tools/kamuigen/gen_kamui.py` | Rerun. |
| Myōboku block textures | `tools/landgen/gen_myoboku_art.py` | Rerun. |

## Data, lang and docs
| Files | Script | Regenerate |
|---|---|---|
| `data/noirm/worldgen/**` (world preset, land noise, density functions, `lands.json` noise settings, biomes), `data/minecraft/tags/worldgen/world_preset/normal.json` | `tools/landgen/gen_lands.py` (vanilla inputs in `tools/landgen/vanilla/`) | Rerun after changing lands or terrain numbers; never edit the JSON. |
| `data/noirm/advancements/shinobi/**`, `data/noirm/loot_tables/advancement/*.json`, `advancement.noirm.*` lang keys | `tools/advancements/gen_advancements.py` | Edit the table in the script, rerun. |
| `assets/noirm/sounds/`, `sounds.json` | `tools/soundgen/gen_sounds.py` (`recipes.py`, `dsp.py`) | Rerun. |
| `src/senrigan/resources/data/senrigan/{worldgen,dimension_type,loot_tables}/**`, its tags | `tools/landgen/gen_senrigan.py` | Edit the tables, rerun. |
| Senrigan's place names in its three lang files (`senrigan.{name,region,terrain,peak}*`) | `tools/landgen/gen_names.py` | Edit the lists, rerun. |
| Senrigan's sky sheet and weather sounds / animal textures and sounds / old scroll | `tools/landgen/gen_sky.py` / `gen_wild.py` / `gen_items.py` | Rerun. |
| The four waking-up animations | `tools/animgen/gen_waking.py` | Rerun. |
| `data/noirm/people/*.json` and every `talk.noirm.*` lang key | `tools/talk/gen_talk.py` from `tools/talk/*.talk` and `ui.txt` | Edit the `.talk` file, rerun. Keys added by hand under `talk.noirm.` are removed. |
| `assets/noirm/player_animation/talk_*.json` | `tools/animgen/gen_talk.py` | Change the gesture in the script, rerun, and keep its length in `Talk.GESTURES` the same. |
| `docs/COMMANDS.md` | `tools/docs/gen_commands.py` | Rerun after any command change (skill `add-command`). |
| `docs/CODEMAP.md` | `python3 tools/dev/codemap.py` | Rerun. |
| `docs/research/genetics/questions/ideas.json` (the owner's genetics questions page) | `docs/research/genetics/questions/build.py` (reads `docs/research/genetics/suggestions_*.json`, plus its own curation table) | Rerun, then republish `questions/index.html` to its artifact (URL in `docs/WAVE_GENETICS.md`) with `ideas.json` as a file. Answers live in the artifact's database, not in the repo. |

## Not generated (edit by hand, with the tool)
- The three lang files in general: add keys with `python3 tools/dev/lang.py add` (the generators above only own their keys).
- `PROTOCOL_VERSION`: `python3 tools/dev/protocol.py bump` (the orchestrator reserves the number: skill `orchestrate`).
- Progress-map data: the artifact's database, not a file.

## Adding a generator
Put it in `tools/<thing>gen/`, write its docstring (what it writes, how to run it), and add a row here and in the
`textures` skill's table.
