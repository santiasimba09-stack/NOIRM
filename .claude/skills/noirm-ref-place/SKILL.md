---
name: noirm-ref-place
description: The building, village and landscape checklist for reading reference images (with noirm-reference-reading) - footprint, height in storeys and blocks, roof shapes, openings, materials mapped to Minecraft blocks, colour, layout and landmarks - turned into structure plans for world generation. Use when the owner sends pictures of a building, a village, the Hokage rock, a gate, a bridge or a landscape.
---

# Reading building and landscape references

Run `noirm-reference-reading` with this checklist. Unit: **the door** (2 blocks tall) or **a storey** (about 4 blocks)
for buildings, a person for scale in landscapes.

## Checklist
| Aspect | Read and measure |
|---|---|
| Footprint | the plan shape (rectangle, L, round), width × depth in storeys or doors |
| Height | storeys, total height; how the roof sits (overhang depth) |
| Roof | type (gable, hip, flat, tiled, domed, curved eaves), pitch, ridge decoration |
| Openings | doors, windows, balconies, shutters: count, size, spacing |
| Materials | wood, plaster, stone, tiles, paper screens: each mapped to vanilla blocks (and its colour) |
| Signs and emblems | kanji signs, village symbols, banners: size and position (identity) |
| Layout | for villages: street pattern, plazas, walls and gates, the landmark's place |
| Landscape | terrain shape, cliffs, trees (kind and density), water, colours by distance |

## Into the game
- World generation and structures: `docs/WORLDGEN.md`, `data/noirm/structures/`, the `world` package.
- Blockout = the massing in plain blocks at the right sizes (a structure file or a test arena); compare from the
  references' viewpoints in a client run, check in with the owner, then add materials and detail.
