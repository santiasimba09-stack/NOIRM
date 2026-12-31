# Wave: the wardrobe (clothing and weapons, 0.65.0, protocol 79)

One big release (the owner: "1 big one, work a lot"). Review and 145 questions: https://claude.ai/artifact/P7g6EWEnpxrnjXfx8vk2jw .
Every answer that differs from the default, with quotes: project files `research/clothing-weapons/answers.md`.

**First step, before the rest is built:** five dressed people and four weapons shown in the game. The owner picks or corrects the look.

## Decisions
- Clothes on the skin are **painted into the skin** (same clean anime tones as the face, no grain). Only loose or thick things stand off it.
- Layers: under-shirt, top, bottom, hands, leg wraps, feet / today's four armour slots / cloak, neck, belt, forehead, face / back, two hips, pouch.
  They live beside the normal inventory ("better but not too different from Minecraft"). An eye button hides a piece. No saved outfits, no
  transmog, no poses. Clothes stay on you when you die and never wear out.
- Sleeve and leg length are sliders. Colours: main, second, trim. Twelve patterns. Clan crest or your own 16 x 16 crest on back, chest or shoulder.
- Streetwear "drippy like the Boruto series", some JoJo boldness, very wide trousers. Yukata, winter, sleep and swim pieces too.
- Vests per big village, as in the story. Small villages: none. Rank gives the uniform: a ninja brings it and congratulates you.
- Armour a third as thick as now (samurai and old clan armour a little more); plates tied with cords that move.
- All known masks of the story plus our own; masks hide the name. Headband: forehead, neck, arm, waist, tilted.
- No heat or cold. Guards don't mind an unearned vest. **Light gore and a bit of blood come back.**
- Weapons: real 3D shapes at real sizes, worn on back, hip or thigh, taken from where they hang with a short animation. Pairs are two items.
  Two different weapons if your strength can hold both. **No trails.** Every weapon has weight: "a different style totally to a punch only style".
- Our five early legendary blades go; the famous ones are redone in detail and more join them. One of each in a world; only some owners are known.
- New: smoke and flash bombs, wire, scythe, bow, giant fan, sai, sealed-weapon scrolls, folding fuma shuriken, traps; rare guns for bandits that
  hardly work on a ninja. Chakra metal; a blade grows as you pour chakra into it. Smith and tailor.
- **A new stat system**: the story's own measures of a ninja and ours, such as perception. Heavy blades get faster with kenjutsu, strength,
  speed and taijutsu; one-handed seals grow to bigger and faster jutsu.
- Madara's weapons and dark cloak are the owner's dream pieces.
- Canon by name, role and described shape; every model, texture and word is our own.

## How it is built
| Piece | Where |
|---|---|
| Garment art: skin panes, meshes, painted in tones | `tools/wear/` -> `textures/entity/wear/`, `assets/noirm/wear/*.json` |
| Garment data (slot, colours, length, price) | `data/noirm/wear/wardrobe.json`, read when the game starts |
| Worn things on a player | `com.noirm.wear` |
| Skin paint | `creator/LookLayers.dress` adds the worn panes to a `Portrait` |
| Things that stand off the body | `client/wear/WearLayer`: a mesh per garment that bends like the body (`BendBox`) |
| Weapon models | `tools/weapongen/gen_3d.py` -> OBJ + texture, held through Forge's OBJ loader; the icon stays in the inventory |

## As built (0.65.0)
| What | Where |
|---|---|
| 19 places (15 of ours beside the four armour slots), the window on the inventory, hide, turn, sleeves | `wear/WardrobeData`, `WearSlot`, `client/wear/WardrobePanel`; JEI goes round it (`client/JeiSide`) |
| 285 garments and every older outfit redrawn (old items keep their ids and simply look new) | `tools/wear/`, `wear/looks.json`; `Worn.parse` reads `id#main#second#trim%pattern:ink@length` |
| 33 pieces with a story | `data/noirm/wear/special.json`, `wear/SpecialPieces` (drops, chests, masters, effects); the Regent leaves the dark cloak and the war fan |
| Uniforms | `wear/UniformBringer` (a ninja brings it), `wear/Uniforms` (guards, bows, whispers, disguise) |
| First clothes and necklaces in the creator | `data/noirm/wear/first_clothes.json`, `gear/StartingClothes` |
| Everybody dressed | `data/noirm/wear/folk.json`, `wear/Folk*` |
| Weapons hang on back and hips and are drawn from there; both hands free for seals | `wear/Carry`, `client/wear/{Drawing,CarryLayer,HeldCamera}` |
| Weight | `weapon/WeaponFeel` (speed by kenjutsu, hit stop, sheath, steel that bites), `WeaponCare` (coatings, pouring chakra) |
| Smith, chakra metal, traps, bombs, bow, guns, scrolls | `weapon/{Smithing,WardrobeArms,TripWire,WildTraps,...}` |
| Famous weapons: great moves, owners, graves, rivals, the Mist's test; Kiba is two swords | `weapon/FamousMoves`, `living/history/{FamousBlades,BladeDuels}` |
| Skills beside the stats, one-handed seals | `training/Skills`, `jutsu/FreeHands` |

**Left for later (the owner):** the tailor (table, colours, patterns, painting your own crest). The data for it is there: every garment has three colours, twelve
patterns and a crest place.

**Traps:** a new subscriber or registry item needs a restart, not a hot swap. `looks.json` and `special.json` are read when the game starts. First person draws
sleeves by itself (`WearLayer.sleeves`): Minecraft's own renderer still draws the bare hand. Bare fists are now far weaker than steel against ninjas; the training wave
has to look at that.
