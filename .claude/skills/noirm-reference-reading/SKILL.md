---
name: noirm-reference-reading
description: Read the owner's reference images precisely before making anything from them - save them as local files, classify each (source, camera angle, pose, trust), measure proportions off a grid, read region by region, separate pose from design, write a reference sheet with numbers, then build a clay blockout and compare it side by side from each reference's camera, and check in with the owner before any detail. Use whenever the owner sends images or says "follow the reference", "it doesn't look like it", "copy what you see", for any creature, clothing, weapon, effect or building. Works with noirm-ref-part-map (map the parts, compare part by part) and the domain skills noirm-ref-creature, noirm-ref-gear, noirm-ref-weapon, noirm-ref-vfx, noirm-ref-place.
---

# Reading reference images

The owner's words: "follow the reference very precisely, just copy what you see". Shukaku taught why this skill
exists: the first passes were built from wiki text and from words written about the images ("hunched, huge belly"),
and each pass missed what the images showed plainly (a flat face, a dome body wider than tall, a tail three times the
body's width). **Words lose shape. Measure, then compare pictures with pictures.**

References are for proportions and design only: our art is our own pixels (never trace, sample or copy them into
`src/`). The images are copyrighted, and the repo is public: they live in `refs/`, which git ignores.

## 1. Save every image as a file
- Images the owner pastes in chat arrive as files in this session's images folder (the path is shown next to each
  image). Copy each one to `refs/<subject>/NN_<view>.png` (e.g. `refs/shukaku/02_front_forest.png`) at once: the
  session folder doesn't last.
- Write `refs/<subject>/views.md`: one line per image with the owner's own description of its angle and pose
  ("a 3/4 view", "lifting his arms and twisting"), and anything they said about it. Their words outrank your guess.
- `refs/` is local to this container: a new session starts without it. Say so if the owner expects it later, and
  suggest a private references repository if they want them kept (they'll decide).

## 2. Classify each reference
| Field | What to note |
|---|---|
| Source | manga / official anime still / official art / figure or statue / 3D render / fan art |
| Camera | front, side, back, top, 3/4; height (low camera looking up makes things tower; high looks down); lens (wide-angle: near parts look much bigger; telephoto: flat) |
| Pose | neutral / action (what is bent, raised, twisted) |
| Visible | what each image shows clearly and what is hidden or cut off by the frame |
| Trust | official art and stills > figures > renders > fan art; agreement between several outranks any single one |

## 3. Measure off a grid
1. `python3 -I tools/models/refcompare.py MODEL refs/<subject>/*.png=0:0 --grid` writes each reference with a
   50 px grid to `build/preview/grid_*.png`. Read pixel coordinates off it.
2. Pick a **unit** every view shows (the head's width, the body's height) and measure everything as ratios of it:
   overall width:height, head size, where the head sits, limb length and thickness, appendage length and thickness,
   the distance between key points. Write one table: rows = ratios, columns = references, then a **consensus**
   (median of the trusted views) and the spread.
3. **Map the parts** in every image with **`noirm-ref-part-map`** (owner: "map out the parts of the body in the
   images, then render according to that, then compare"): boxes per part, key points (joints, eyes, tail root and
   tip), centre lines for tails, checked drawn over the image. The measurements come from the map, and so does the
   part-by-part comparison after each blockout pass.

## 4. Read region by region
Never summarise the whole picture in one sentence. Fill the domain skill's checklist (noirm-ref-creature,
noirm-ref-gear, noirm-ref-weapon, noirm-ref-vfx, noirm-ref-place), one region at a time, writing what you **see**
(shapes, ratios, angles), not what you expect from canon or memory. When one view contradicts the others, note it.
Don't average it away.

## 5. Separate the pose from the design
Action poses bend, twist and foreshorten (a tail coming toward the camera looks like a fan; a raised arm looks
longer). Use neutral, flat-on views for proportions and the action views for range of motion and how parts deform.
The model's rest pose is the design, not one frame's pose.

## 6. Write the reference sheet (in the brief)
In `docs/entities/<id>.md` (or the domain's doc), a section "Reference sheet":
- the table of references (file, source, camera, pose, trust);
- the measurement table with the consensus;
- **must match**, ranked by how much each carries the identity (silhouette first, then masses, then the face, then
  details);
- conflicts between references and how you resolved them;
- unknowns: questions for the owner.

## 7. Blockout, then compare picture to picture
1. Build shapes only: right masses, sizes and positions, no texture, no markings (`--flat` renders clay).
2. Compare from each reference's camera:
   `python3 -I tools/models/refcompare.py MODEL refs/x/02.png=0:-5@185,157,455,365 refs/x/01.png=50:10@25,45,290,242 --flat --hide tail1`
   One row per reference: the reference, the reference ghosted with the model's outline in red (scaled onto its box),
   and the render. `IMAGE=YAW:PITCH@BOX`: yaw 0 = the model faces the camera; **positive yaw turns it to face image-left, negative
   image-right** (pick the sign from where the head points, never from which side you think shows); pitch > 0 looks down.
3. Run `tools/models/refmap.py compare` (skill `noirm-ref-part-map`): its table is the numbered **diff list** (part,
   reference value, model value); add the fix to each line. Fix the biggest first (silhouette and
   masses, then proportions, then features), re-render, and repeat until every must-match item is within about 10 %.

## 8. Check in with the owner (required)
Include close-ups of the parts that hide in full views (hands, face, tail), the part-map sheet and the outline sheets.
Every critique the owner makes goes into the domain skill's "owner's critiques" list the same day, so the next
subject starts from it (`noirm-ref-creature` has the list for creatures).
Send the comparison sheet (`SendUserFile`, display `render`; the owner allowed preview images for this check, an
exception to "no screenshots") with the reference sheet's must-match list and the open questions. **Wait for their
answer** before detailing, texturing or animating. After they approve, the domain's build skill takes over (for
creatures: `noirm-entity-textures`), and the final model gets one more comparison before shipping.

## Pitfalls (each one happened)
- Building from the wiki: text gives colours and markings, rarely the shape.
- Judging from memory of the images: compare with the files, every time.
- One view only: a front view can't show depth; a 3/4 can't show true width.
- Perspective: near parts look bigger in wide shots; measure on the flattest view.
- Inventing "improvements" (a snout, a fan tail) the references don't show.
- Detail before shape: teeth and claws don't fix a wrong silhouette.
