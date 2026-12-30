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
