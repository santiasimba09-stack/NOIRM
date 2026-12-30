# The far view mod: world, horizon, speed

**State (2026-12-30): both rounds of questions answered (70 + 65). Release 1 is out (0.61.0, `docs/WAVE_SENRIGAN_1.md`), release 2 too (0.62.0, `docs/WAVE_SENRIGAN_2.md`). Release 3, the far view, is next.**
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

## Release 3 takes its lead from Voxy (owner, 2026-12-30: "get some heavy inspiration from voxy")
Voxy (modrinth.com/mod/voxy) is All Rights Reserved, Fabric only, 1.20.4 and newer, OpenGL 4.6. So: its public ideas, our own
code, never its source or shaders. Read: its Modrinth page and changelog, and the public architecture notes
(deepwiki.com/m3t4f1v3/voxy, sections 1, 2 and 3.2).

| What Voxy does | What Senrigan does with it |
|---|---|
| Far land is real blocks in cubes of 32x32x32, in 5 levels (each level's block is twice as wide) | The same idea, so cliffs, bridges, giant trees and scars keep their shape. Distant Horizons' columns can't show an arch |
| Land turns into far land as you explore it, on background threads, while you play | The same for what you have seen: your builds and your craters stay visible from far away |
| Shows nothing you haven't explored | Ours fills the rest from NOIRM's own plan (land, height, biome, villages and roads come from the seed): the whole horizon on minute one. This is where we beat it |
| A tree of cubes; detail is chosen by **size on the screen**, not by distance | The same: zooming with the Sharingan or Byakugan brings detail by itself. One slider, "how fine" |
| The graphics card walks the tree and skips what hills hide (a small depth pyramid) | The same with OpenGL 4.6 (the owner's RX 6500 XT has it); older cards get a simple list made by the processor |
| Missing pieces are asked for and arrive later, nothing waits | The same, nearest and largest on screen first; a coarser piece stands in, never a hole |
| Pieces not drawn for longest give their memory back | The same with a fixed budget: 512 MB of the owner's 4 GB of video memory |
| Saved compressed on disk, colours and faces packed into a few bytes | The same, in our own file, up to the 500 MB the owner chose |
| Far land fades out at its edge; shader packs must support it by hand | Ink fade at the edge; near cubes also written to normal depth so Complementary and MakeUp see them |

Order inside release 3: cube store + recorder, plan-made cubes, drawing (simple path), then the graphics card path, then ink,
shaders, and the living horizon.
