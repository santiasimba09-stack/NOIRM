---
name: noirm-ref-vfx
description: The jutsu effect checklist for reading reference images and clips (with noirm-reference-reading) - colour layers (core, mid, edge), shape and size against the caster, how it changes over time (frames to ticks), motion, light, sound cues, impact - mapped onto Vfx palettes, particles and timings. Use when the owner sends pictures or frames of a jutsu, chakra, fire, lightning, wind, sand or any effect.
---

# Reading effect references

Run `noirm-reference-reading` with this checklist. Effects live in time: ask the owner for **several frames** (or a
clip's frames) of one effect, start to end, and save them in order (`refs/<effect>/01_start.png`, ...). Unit: the
**caster's height**.

## Checklist
| Aspect | Read and measure |
|---|---|
| Colour layers | core (brightest), mid, edge, accent; hex guesses for each; what glows |
| Shape | ball, beam, cone, ring, wall, spiral, swarm; size ÷ caster height at its peak |
| Over time | the beats: wind-up (gathering), release, travel, impact, fade; frames per beat (anime runs about 24 frames a second; 1 tick = 1/20 s) |
| Motion | direction, speed (caster heights per second), turbulence, rotation |
| Edges | hard (cel) or soft; outlines (ART_STYLE: dark outline-like rims on smoke) |
| Light and impact | how it lights its surroundings; the impact's flash, shockwave, debris, camera shake |
| Sound cues | what it sounds like in the clip (for `docs/SOUND.md`) |

## Into the game
- `vfx/Vfx` (palettes, `burst`, `cone`, `orb`, `explosion`, `shockwave`, `quake`), particle textures
  (`tools/vfxgen/`), jutsu JSON (`data/noirm/jutsu/`), timings in ticks; skill `add-jutsu`; `docs/ART_STYLE.md` (VFX).
- Blockout = the effect's beats with plain particles at the right sizes and timings in a client run; compare frame by
  frame with the references, check in with the owner, then add the detail.
