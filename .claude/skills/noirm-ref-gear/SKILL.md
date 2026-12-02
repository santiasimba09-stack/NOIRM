---
name: noirm-ref-gear
description: The clothing, armour, hair and accessory checklist for reading reference images (with noirm-reference-reading) - layers, seams, silhouette on the body, folds, colour blocks, emblems - measured in player-skin pixels and mapped onto the player model, armour layers and drapes. Use when the owner sends pictures of an outfit, a flak jacket, a cloak, a headband, a hairstyle or any worn item.
---

# Reading clothing, armour and hair references

Run `noirm-reference-reading` with this checklist. Unit: the **player's head height = 8 skin pixels** (a body is 32
pixels tall; Minecraft proportions are blockier than a drawn ninja: map by landmarks, not by raw ratios).

## Checklist
| Region | Read and measure |
|---|---|
| Layers | what is worn over what (shirt, vest, cloak, armour plates, belts, wraps), outer layer first |
| Silhouette on the body | where each layer starts and ends against landmarks (neck, shoulder, elbow, waist, knee, ankle); collars and hems |
| Seams and edges | seam lines, zips, buttons, trims, scroll pouches; their positions on the landmarks |
| Folds | where cloth bunches (elbows, waist, knees) and hangs (cloaks, sleeves); stiff or soft |
| Colour blocks | each area's base colour and its shadow; contrast between layers |
| Emblems | village symbols, clan crests: shape, size and position (exact: they are identity) |
| Hair | the outline from front, side and back; spikes or strands (count the big locks), fringe, length to a landmark, colour |
| Accessories | headbands, masks, weapons pouches: size and position |

## Into the game
- Skin parts and clan wear: `tools/gear/*.py` and `tools/skingen/*.py` (skill `textures`); armour layers
  (`textures/models/armor/`); cloth that moves: drapes (`DrapeLayer`, `tools/gear/drape_art.py`); hair:
  `tools/skingen/gen_hair.py`.
- Blockout = flat colour blocks on the skin layout at the right landmarks; compare on the player model from the
  reference's angles (a client shot is allowed for this check if needed), check in with the owner, then paint the ink
  look (`docs/ART_STYLE.md`, Clothing).
