---
name: noirm-ref-weapon
description: The weapon, tool and prop checklist for reading reference images (with noirm-reference-reading) - overall length against the user's height, the profile, grip and guard, blade or head shape, wraps and decoration, how it is held and swung - mapped onto a 16 px item icon and the held model. Use when the owner sends pictures of a sword, kunai, scythe, fan, staff, scroll or any item.
---

# Reading weapon and prop references

Run `noirm-reference-reading` with this checklist. Unit: the **holder's height** (a player is 2 blocks = 32 px) or,
for small items, the **hand** (4 px wide).

## Checklist
| Region | Read and measure |
|---|---|
| Overall | total length ÷ holder height; the profile in one word (straight, curved, hooked, folding) |
| Grip | length, wrap pattern, pommel; where the hand goes |
| Guard / joint | shape and size (tsuba, crossguard, a chain link) |
| Blade / head | length ÷ total, width at base, middle and tip, the edge side, the curve's depth, holes and notches |
| Decoration | wraps, tassels, ribbons, engravings, colour bands |
| Material | metal / wood / cloth / chakra: shine, colour, wear |
| Use | how it is held (one or two hands, reverse grip), how it moves in a swing or a throw |

## Into the game
- Icons, held models and movesets: `tools/weapongen/gen_weapons.py`, `gen_held.py`, `gen_moves.py` (skill
  `textures`); stats in `data/noirm/weapons/stats.json`; `docs/WEAPONS.md`.
- The 16 px icon must keep the silhouette: exaggerate the identity feature (a curve, a hook, a big ring) rather than
  shrinking everything evenly. Blockout = the held model in flat colours; compare, check in, then paint.
