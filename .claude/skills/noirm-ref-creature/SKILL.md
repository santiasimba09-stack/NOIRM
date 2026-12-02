---
name: noirm-ref-creature
description: The creature checklist for reading reference images (with noirm-reference-reading) - stance and gait, the mass hierarchy, head-to-body ratio, where the head sits, limb length and thickness, hands and feet, tails and appendages, face profile, eyes, ears, mouth, markings and surface - turned into numbers for the entity brief and a clay blockout. Use for any summon, tailed beast, boss or animal the owner sends pictures of, together with noirm-entity-design.
---

# Reading creature references

Run `noirm-reference-reading` (save, classify, grid, measure, sheet, blockout, compare, check in) with this checklist
for step 4. Unit: the **body height without appendages** (H), plus the **head width** (h) for the face.

## Checklist (fill every row, per reference, then the consensus)
| Region | Read and measure |
|---|---|
| Stance | biped / quadruped / knuckle-walker / coiled / floating; which limbs carry the weight; crouch depth |
| Silhouette | the outer shape in one word (dome, pear, wedge, S, ball) and its width:height (W/H), front and side |
| Mass hierarchy | the 3 biggest masses largest-first (e.g. belly ball, back dome, shoulders), each as a fraction of H, and how they overlap or merge |
| Head | head width h as a fraction of W; where it sits (top of the head as a fraction of H, how far forward); neck visible or sunk; does the body rise above it |
| Face profile | flat / short muzzle / long snout (snout length ÷ h); seen from the side and from 3/4 |
| Eyes | size ÷ h, spacing, shape, pupils, patches or masks round them |
| Ears / horns | shape, size ÷ h, where on the head, the angle, inner colour, tips |
| Mouth | width ÷ h, where on the face, teeth (shape, rows, how many), how wide it opens |
| Arms / front legs | length (shoulder to wrist) ÷ H, thickness ÷ H at the shoulder, elbow and wrist; where they leave the body; muscle bulges |
| Hands / paws | palm size, number of digits, digit length ÷ palm, claws (separate nails or the fingers themselves), spread |
| Legs / back legs | how much shows, thickness, feet, toes |
| Tail / appendages | count, length ÷ W (follow it through the whole image), thickness at the root, middle and tip, where it leaves the body, its rest curve, surface (fur, scales, plates: their shape and size relative to the tail) |
| Surface | skin/fur/scale/plate; folds and rolls; what is smooth |
| Markings | pattern families (thin lines, swirls, blocks), their direction on each region, size ÷ H, colour |
| Colours | base, shadow, light, marking, eye, mouth (sample with your eyes, write hex guesses) |

## Part map names (for `noirm-ref-part-map`)
Boxes: `body` (everything but the tail), `head`, `belly`, `arm_l/_r` (shoulder to wrist), `hand_l/_r`, `leg_l/_r`,
`foot_l/_r`. Points: `shoulder_`, `elbow_`, `wrist_` (each `_l/_r`), `eye_l/_r`, `tail_root`, `tail_top`, `tail_tip`.
Lines: `tail` (centre line, root first). They match the bone names of the creature pipeline, so `parts.json` stays short.

## Into the model
- The measurements set the **bone tree pivots and the blockout sizes** in `noirm-entity-design` (authored size H in
  pixels; every other number follows from its ratio).
- Build the masses in the hierarchy's order with `tools/beastgen/beastkit.py` (`ellipsoid` for round masses, `limb`
  for tapered limbs); compare after each big mass, not only at the end.
- Common misses: the head too big or too high; limbs too thin; tails too short (follow the tail to its tip, even across
  the frame); a snout where the face is flat.
