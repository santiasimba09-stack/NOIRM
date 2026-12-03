# Wave: biome beauty pass (owner, 2026-12-03) — reserved v0.13 = 0.31.0, protocol 46

The owner: "Lovely work with the world gen, peak. Put as much hard work into the other biomes as you did with Mount
Myōboku, it's absolutely beautiful. But I want it to be less crowded with things. It should be walkable; keep that in
mind."

## What to build (all of them, Myōboku-level care, but walkable)
- **Land of Fire forests and giant-tree groves:**
  - huge old trees with roots and branches you can run along;
  - mossy rivers, cliffs, light shafts;
  - undergrowth that doesn't block paths.
- **Wind desert canyons and dune seas:**
  - dramatic canyon walls with layered, coloured stone;
  - wind-carved arches and pillars;
  - oases with palms and pools;
  - sandstorms (weather visual) if cheap.
- **Mist isles and Mist sea:**
  - misty water, reed beds, mangrove-like roots;
  - stilt ruins and old docks;
  - soft fog.
- **Lightning peaks:**
  - jagged peaks of storm-scarred rock, scorched and fulgurite-like veins;
  - thunder clouds and flashes (keep the existing visuals);
  - ledges and paths through the peaks.
- **Earth rock wastes:**
  - huge rock spires and natural stone bridges;
  - gravel valleys, crystal or ore veins showing in cliffs.
- **Mount Myōboku: less crowded.** Thin out the giant plants, horns and mushrooms so there are clear walkable paths
  and open meadows between landmarks; keep it beautiful. Same rule for every biome: **landmarks with space between
  them**, never a solid wall of features.

## Rules
- Our own art from generators (`tools/landgen`), no copying.
- Features stay cheap: measure chunk-generation time before and after and keep it within about 10%.
- Settlements and roads must still fit: features avoid planned sites and roads (`LandPlanner`).
- Use the `start-wave`, `village-worldgen` and `noirm-ref-place` skills. Version 0.31.0 / protocol 46.
- Tests:
  - features generate per biome;
  - walkability: open ground share per biome above a threshold, and Myōboku's open share raised;
  - settlements and roads stay clear;
  - the generation-time check.
- Quick runner, then `--once` plus CI. No screenshots as deliverables.
- Report "PR #N green".

## As built (v0.31.0, branch `claude/wave-biomes`, no packet changes: protocol stays at main's)
Code: `world/lands/feature/` (new features and two placement rules), `world/lands/Sandstorm` + `client/SandstormClient`,
data from `tools/landgen/gen_lands.py`. Tests: `BiomeBeautyGameTests` (quick-runner word `BiomeBeauty`), on real chunk
patches generated off to the side by `gametest/LandSandbox` (biomes, terrain, surface, decoration and roads, the server's
own steps; caves, structures and light left out). Each test run also draws a top-down map of each biome's patch to
`run/biome_maps/*.png` (darker = blocked ground), for anyone who wants to see the spacing.

**The walkability rule, in code:**
- `noirm:landmark` (`LandmarkPlacement`): the world is cut into cells of N×N chunks per biome group; a cell holds at most
  one landmark of the group, in a chunk away from its far edges, so two landmarks never stand in neighbouring chunks.
  Groups: Fire forest 2×2 cells (half of them get a giant tree), giant grove 2×2 (95 %), dunes 4×4 (80 %: oasis, arch,
  hoodoos), canyons 3×3 (90 %), Mist ruins 3×3 (80 %), Lightning spires 3×3 (90 %), Earth 3×3 (90 %: spires, a huge spire,
  a stone bridge), Myōboku 2×2 (85 %: two leaf plants, a mushroom, a horn per four cells).
- `noirm:clear_of_plan` (`ClearOfPlanFilter`): nothing is placed within a margin (landmarks 10-16 blocks, small things
  3-6) of a road or of a settlement's levelled ground. Big shapes are pulled toward their chunk's middle
  (`Shapes3.fit`) so they never write past the chunks a feature may touch.

**What each biome has now:**
| Biome | Landmarks and details |
|---|---|
| Fire forest | Ancient trees (2×2 trunks 24-38 tall on buttress roots you can climb, 2-3 level limbs two blocks wide to run along, crowns with light gaps and hanging vines, moss on roots and limbs), mossy fallen logs (also across streams), mossy boulders, fewer ordinary trees (3 a chunk instead of ~10), flowers and grass that don't block. Mossy banks below y 66. |
| Fire giant grove | The same ancient trees, close together (one per 2×2 chunks), fallen logs, podzol, one ordinary tree a chunk. |
| Fire river (new biome) | The Land of Fire's rivers: green water, moss on the banks, mossy cobble, clay and gravel beds, lily pads, reeds, fallen logs. |
| Wind dunes | Oases (a still pool sunk in the sand, grass and reeds, lily pads, 2-4 leaning palms), wind-carved arches in coloured bands, hoodoos (red stacks with a flat cap). |
| Wind canyons | Banded canyon walls (as before), arches, hoodoos. |
| Wind (both) | **Sandstorms**, a look only: about one five-minute spell in three, the fog closes to 40 blocks and turns sandy and gusts of sand blow past along the wind. Client-side, worked out from game time, no packets. |
| Mist isles and sea | Stilt-hut ruins in the shallows (rotten decks on dark posts, broken walls, half a roof, vines, sometimes a chest of old supplies) and old docks from the shore; mangroves rooted in the shallows (mud floors); swamp oaks, reeds, lily pads, seagrass; the soft fog as before. |
| Lightning peaks | Storm-scarred spires (deepslate, basalt and blackstone banded with white calcite, glassy fulgurite glints, half of them with a ledge winding up), fulgurite veins down cliff faces, ledge paths cut across steep slopes, scorched streaks (blackstone, smooth basalt) and dark deepslate faces; the flashes as before. |
| Earth wastes | Rock spires with crystal and ore glints, rarer **huge** spires (42-70 tall, some with a ledge path), natural stone bridges (flat arches 18-26 across), crystal and ore veins in cliffs (amethyst, copper, iron), ledge paths, gravel down in the valleys, tuff faces, fewer boulders. |
| Mount Myōboku | Thinned: one landmark per 2×2 chunks (was about three per chunk) plus a lone leaf plant every third chunk; open meadows between. |

**Numbers** (seed 20261202, the same 8×8-chunk patches before and after; "open" = share of dry ground with two free
blocks above it; before = the pre-wave code with the same test harness):

| Biome | Open before | Open after | Decoration ms/chunk before → after |
|---|---|---|---|
| Fire forest | 0.853 | 0.927 | 6.0 → about 9-13 (the costliest biome: ancient trees) |
| Fire giant grove | 0.905 | 0.946 | 5.4 → 6-9 |
| Wind dunes | 0.983 | 0.997 | 7.2 → 7-8 |
| Wind canyons | 0.958 | 0.991 | 5.1 → 5 |
| Mist isles | 0.854 | 0.979 | 5.7 → 6 |
| Lightning peaks | 0.963 | 0.972 | 5.7 → 6 |
| Earth wastes | 0.856 | 0.947 | 5.8 → 5 |
| **Mount Myōboku** | **0.804** | **0.984** | 5.1 → 5-7 |

- **Generation time:** terrain (noise and surface) costs 45-67 ms a chunk on the test machine and is unchanged; decoration
  went from about 6 to about 7 ms a chunk on average, so a whole chunk costs about 2 % more (the brief's budget was
  10 %). The test `landFeaturesStayCheap` keeps decoration under a quarter of the terrain time (before: 0.136 of it;
  now 0.10-0.13, the run-to-run spread is bigger than the change).
- **Mist coast** (a shore patch): 268 mangrove root blocks and a ruin or dock per few coves (0 mangroves before).
- **Roads:** a road stretch through the wild stays open (`roadsAndVillagesStayClear`); no landmark within 10-16 blocks
  of a road or village ground.

**Deferred / ideas:** real light shafts (light blocks under crown gaps) if the forests feel dark; the Fire forests'
cliffs are still the terrain's own (no new cliff feature); sandstorms are a look only (no visibility effect on mobs);
`run/biome_maps` drawing could become a `/noirm` debug command for the owner.
