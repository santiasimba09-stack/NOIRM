---
name: village-worldgen
description: Change where and how often NOIRM villages, outposts, hidden villages and sanctuaries generate - structure sets (spacing), biome tags, the site check (maxSlope, water), the builder's levelling - and test it on a fresh world. Use for any "villages are too rare/too common/in the wrong place" request or other worldgen placement work.
---

# Village placement

| What | Where |
|---|---|
| How often | `data/noirm/worldgen/structure_set/*.json`: `ninja_settlements` (outposts), `ninja_towns`, `hidden_villages` (+ `hidden_village_wards`, anchored on them), `sage_sanctuaries`. `spacing`/`separation` in chunks: about one per spacing×16 blocks. Keep a distinct `salt` per set. |
| Which biomes | `data/noirm/tags/worldgen/biome/has_structure/<structure>.json` |
| How uneven the land may be | `VillageKind` `maxSlope` (outpost 20, town 40, capital 64 since v0.7) and `NinjaVillageStructure.site` (water share, the trimmed height range) |
| How the site is levelled | `VillageBuilder.ground` (cuts to the floor, fills 40 below) + the structure's `terrain_adaptation` (`beard_thin` banks the edges) |
| The look | `VillagePalette.forBiome` |

## Rules
- Only **new chunks** change: say "explore new land or start a new world" in the changelog. Changing
  `hidden_villages` spacing on an old world can leave half-built capitals at the explored edge: warn the owner.
- Tests pin the numbers: `VillageGameTests.villagesAreRegistered` (spacings), `VillageWorldgenGameTests` (real
  generation, `/locate`). Update them with the change.
- **A stale test world fails worldgen tests** (`/locate finds … got …`): chunks generated under the old placement
  keep it. Move `run/world` to your scratch folder and rerun (`tools/dev/test.sh village`).
- A capital is bigger than one structure can reach (8 chunks): wards build the rest (`VillageWardStructure`).
