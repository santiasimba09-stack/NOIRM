# The far view mod: world, horizon, speed

**State (2026-12-30): research done, 70 questions with the owner, nothing built.**
Questions and answers: https://claude.ai/artifact/6wikxM1TGhBSNEb7Y5Cxbo (last column "Your answer"; an empty cell = the suggestion).

## The owner's words (2026-12-29)
- "a complementary mod for noirm for world gen and render distance, search up mods like distant horizons, chunky and other
  big names and see how they manage it, make a round of questions after it and release after this release"
- "i want the new addition mod to be about world gen, render distance and a big optimization to all without losing much
  quality, make it big and go delusional on this"
- They play with **Oculus** (shaders). Every release is tried beside Oculus and Embeddium.

## Measured on 0.60.0 (cloud machine, 4 cores, no graphics card, one run each)
| What | Result |
|---|---|
| 289 chunks at 6000, 6000 with Chunky, seed 4242, plain Minecraft | 13.2 s |
| The same in a NOIRM world | 20.7 s (with Noisium: 20.7 s) |
| NOIRM with the surface rules reordered | 14.7 s |
| `LandMap.column` + `LandBiome.at`, cold | 1.0 to 3.2 microseconds a column |
| 2048 x 2048 columns, 8 blocks apart (16 x 16 km), all plans and roads, 4 threads | 4.5 s |
| 48 sparring ninjas in view | 58 % of the render thread draws them (hair 10 %, armour 10 %, live skins 9 %) |
| A hidden village, few people in view | chimney smoke 12 % of the render thread |

- **The surface rules:** `noise_settings/lands.json` asks nine biome conditions for every stone block in a column, and each
  one is a fuzzed biome lookup (46 % of the worker time was the surface step). Checking `stone_depth` (floor, 8, with surface
  depth) and `y_above` *before* the biome gives the same rules for less. Change it in `tools/landgen/gen_lands.py`, and prove
  with a test that the blocks stay the same.
- **The far view can be drawn from the plan:** land, height, biome, settlements and roads come from the seed alone.
- **Ninjas have no distance detail:** bending boxes, hair locks, armour, cloth and foot planting run the same at any distance.
- **Distant Horizons 3.5.0** starts beside NOIRM, Embeddium 0.3.31 and Oculus 1.8.0 without a crash and saves its data, but its
  far land never showed on this machine. Find out why before relying on it. Its API takes land directly:
  `IDhApiWorldGenerator` with `EDhApiWorldGeneratorReturnType.API_DATA_SOURCES` (`generateLod`).

## Other mods on Forge 1.20.1
Distant Horizons 3.5.0 (LGPL), Turbo for Distant Horizons (MIT, leaves worlds with their own generator alone), Chunky (GPL),
Noisium (LGPL), Embeddium and Oculus (LGPL), ModernFix (LGPL), FerriteCore (MIT), Entity Culling (own licence), Tectonic
(MIT), C2MEF (an unofficial alpha port). Not there: Voxy (all rights reserved), C2ME, Bobby, Nvidium, Sodium.
Ideas only: no code or art is copied.

## The owner's answers (2026-12-30), in short
The name is **Senrigan**. The second round of questions (https://claude.ai/artifact/AARo1kzA91wYchGrBfRpKQ) wins where it differs.
- **Speed (inside NOIRM):** 80 to 90 FPS on 15 chunks; big fights and the start of the game hurt most; start in half the time;
  no stutter first; the ideas of the big speed mods go into ours, so nothing is doubled. Jutsu effects keep their look (own wave later).
- **Far view (second jar, needs NOIRM):** 16 km and a slider, blocks to about 2 km, then ink; works with shaders; remembered land;
  undiscovered villages show only light and smoke; the Mist is a white wall. First: wars, chakra pillars, scars, lanterns, signal
  fires (message birds are an animated picture with sound), fast travel. Later: beasts on the horizon, planet jutsu, orbit view.
- **World:** no more "pond" (300 valleys on 12 worlds: ground 60 blocks higher closes half of the horizon within 4 km). Close to the
  anime's lands, but more water and a new coast in every world. Giant forests, big deserts, huge mountains, Rain, many small lands.
  Wonders once per world, very rare, no beast skeleton. No chakra crystals. New animals, better vanilla weather and structures.
- **Fights that sink:** `Destruction.crater` starts at the feet of whoever is hit, so holes add up downwards, and the ground heals
  block by block after 60 s except where someone stands. Goes into the first release.
