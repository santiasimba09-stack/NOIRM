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
