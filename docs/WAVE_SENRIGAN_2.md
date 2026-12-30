# Senrigan 2: the new land (0.62.0, and the first Senrigan jar)

The owner's answers: `/mnt/project-files/research/far-view/answers.md` (the second round wins) with the question texts beside it.
"When I start a new world I feel like in a pond, there's always a wall of mountains." One release, a **second jar that needs
NOIRM**. Old worlds keep the old land. Villages, towns, roads and outposts stay and move onto the new land.

## The map
- **One picture of the whole world is worked out first** (the atlas): a tile of 32 x 32 km around the start, with sea all round
  its edge. Coast, height, erosion, rivers, lands, regions, wonders, villages and roads are decided there. Every column of land then
  comes from the atlas plus fine detail. This is what makes real rivers, ranges and coasts possible, and it is also the map
  picture on the world screen and the source for the far view (release 3).
- **Shape:** each seed rolls B (three continents, a strait between two great lands) or C (lands round an inner sea).
- **Five great lands**, 6 to 8 km, shuffled places. **Eleven small lands:** Rain, Iron, Grass, Waterfall, Sound, Rivers, Hot Water,
  Frost, Tea, Waves, Whirlpool. Shuffled too, but cold next to cold and islands in the sea.
- **Beyond:** wide ocean, then more tiles without end: unknown continents and island worlds, no great villages.
- **Mountains:** 4 or 5 ranges with foothills, snow line, passes and one named peak each. At most a quarter of the horizon closed
  outside the mountain lands, never all sides. Up to y 480 at the Lightning's peaks only (world top 512).
- **Rivers:** from a spring to the sea, joining and growing, with waterfalls, gorges and deltas. Boats drift.
- **5 to 8 named regions per great land**, each with its trees, ground, animals.
- **Borders:** rivers, coasts, change of ground, gates on the road.

## What lives on it
Giant forest (trees 60 to 80, trunks 5 to 9, 3 to 5 km, dim with light beams, a dangerous heart). High dunes, oases, rock, half-buried
ruins. Rain, Iron (samurai guards) and the Whirlpool ruins. Six wonders, once per world: the god tree's stump, the crater city, the valley of
two statues, the spiral sea, the sky-high waterfall, the frozen battlefield; found by rumours. Scarred regions. Caves with mushrooms, lava
cracks, lanterns, buried temples; no crystals. Boar, tanuki, monkeys, giant salamander, giant centipede that eat, rest and sleep; small
animations for vanilla animals; wild herds. Six weathers, sight and sound only. Vanilla buildings in local materials with new loot and ninja
guards; pillagers are bandits. Seasons, off by default. Inns, camps, ambushes and travellers on the road.

## The start
Four ways to wake up to an open view. The land forms while the creator is open; you begin when 500 blocks are ready. A topographic map with
waters and villages as simple drawings, rerolled before the world is made, where you pick the land you start in. A "prepare this world" button.
The creator gains: family and a home, a childhood friend who becomes your rival, stance and running style, the look of your chakra.

## How it is built
- Source set `senrigan` in this repo (`src/senrigan`), its own `mods.toml` and jar, same version as NOIRM.
- `LandMap` in NOIRM becomes what every system asks (roads, villages, card, origins); the old land is one kind of it, Senrigan's atlas another.
- Height 576 (y -64 to 512); a chunk only works out as high as its own land reaches.

## As built (2026-12-30)
| Part | Where | Worth knowing |
|---|---|---|
| The plan of a tile (coast, height, rivers, lands, wonders, places, roads) | `atlas/` (`AtlasMaker`, `Rivers`, `Planner`, `Wonders`, `Names`) | No Minecraft classes in the numbers, so it runs outside the game. About 5 s a tile, once |
| One column of land | `world/AtlasMap.column` → `Spot` | Everything asks this: height, water, terrain, land, flow, distance to the border |
| Blocks | `world/Builder` (stone, caves, skin), `Painter`, `Flora`, `Trees`, `Relics` (wonders), `Nooks` (13 small places), `Deeps` (7 giant caves), `Canvas` | All in the "noise" step; anything drawn outside its chunk is left to the chunk it falls in, so big things need no neighbours. Logs and leaves don't count in the height map, or an igloo stands on a treetop. No cave opens under a chunk that holds a building (`house`) |
| The generator | `world/SenriganGenerator` (extends NOIRM's) | Villages, roads and which structures belong stay NOIRM's |
| Land ahead | `world/Ahead` | Walking direction, round you when idle, "Prepare this world" (1/2/5 km); steps back when a tick takes long |
| Where you wake up | `world/Beginning`, `world/Outlook`; the scenes are NOIRM's `living/origin/Opening`, `client/creator/FirstSight` | `/senrigan wake <way>` shows each. The land you picked wins over the nearest great village |
| The drawn map | `world/MapSketch`, `client/map/` | On Create World through NOIRM's `NoirmWorldScreen.picture` hook |
| Weather | `sky/Weather` (where, a function of place and time: no packets), `client/sky/` | Sight and sound only. `FirstSight.fair` keeps it away while you wake up |
| Animals | `wild/`, `client/wild/`, vanilla ones through mixins | `act` is what they do now (eat, sit, sleep, groom, play dead, warn, charge…) |
| People | `life/Folk` + `data/senrigan/encounters/` | Pillagers become bandits; an old building gets its watch the first time you come near |
| Finds | `life/Finds`, `life/OldScroll` | Region names, wonders found (60 XP), rumours in towns, old scrolls, the current that carries boats |
| Seasons | `life/Seasons`, `client/life/SeasonColours` | `senrigan-common.toml` `seasons.on`, 10 days each |
| Old buildings | `life/Masonry` (materials of the land), `life/OldHouses` (loot) | Only vanilla structures |

**Measured:** 400 dry spots on each of 3 seeds, 16 directions, 4 km: mountains 60 blocks higher close 3.4 to 4.3 of the 16 (the old land: 8.2); one spot of
1,200 was closed all round. 3,800 chunks a minute on the test machine at 15 ms a tick.

**Tests:** `com.senrigan.gametest.SenriganGameTests`. **Generators:** `tools/landgen/gen_{senrigan,sky,wild,names,items}.py`, `tools/animgen/gen_waking.py`.

**Traps:** snow is decided by `Biome.warmEnoughToRain` (`coldEnoughToSnow` only asks it). The weather walls on the horizon need a faded foot or they float.
A custom encounter needs its `encounter.<mod>.<name>` text.

## Not in 0.62.0 (the owner asked for them; next small release)
The creator's additions: family and a home, a childhood friend who becomes your rival, stance and running style, the look of your chakra.
Samurai are still called "Ninja (clan)" over their heads. The far view is release 3.
