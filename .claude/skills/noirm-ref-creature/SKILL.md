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

## The owner's critiques so far (apply them by default; add every new one here)
From Shukaku (2026-11-26 to 12-02), each one a correction the owner had to make:
- **Silhouette before detail.** "The colours and forms are spot on but the form of the body just isn't it": get the
  big masses right on a clay blockout first.
- **Copy the face's profile exactly.** "His face is supposed to be almost flat": no invented snout or muzzle.
- **Limbs are never straight posts.** "They look way too straight": bend every joint at rest (elbows out, forearms in
  and forward), and give arms muscle masses: a deltoid cap, biceps, triceps and a forearm that swells below the elbow.
  When the references show muscle, go bigger, not smaller.
- **Hands are hands.** "Claw-like hands but not just straight fingers: curved and spread out, like a real hand", and
  "they look like they come out of a single point": a broad palm block, a knuckle per finger spaced along its front
  edge, each finger springing from its own knuckle in three joints, fanning outward and curling down into a claw, plus a
  thumb. After any rotation, check the spread's sign: outer fingers must point outward.
- **Big appendages go bold.** "The tail is much bigger... thicker": when the measurement and the impression differ, err
  toward the bolder, anime-sized version and show it.
- **Appendages carry the body's momentum.** "If he goes forward, it should kind of lean back a bit": tails, ears and
  manes lean against the body's movement and swing past rest when it stops (skill `noirm-entity-animation`,
  "Momentum").
- **Size = the body, not the tail.** "60 blocks" meant feet to the top of the back; the tail reaches higher.
- **Follow the references precisely.** "Just copy what you see": the images outrank canon text and your own ideas.
- **Arms reaching under the face in a 3/4 view are usually the far ones.** Check which limb overlaps which.
- **Show close-ups** of the hands, the face and the tail at every check-in, not only full views: small parts hide in
  full shots.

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
