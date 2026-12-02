---
name: noirm-ref-part-map
description: Map the parts of a subject in each reference image (boxes for head, body, belly, arms, hands, legs; key points for shoulder, elbow, wrist, eyes, tail root and tip; centre lines for tails and tentacles) in a small JSON next to the image, check the map drawn over the image, then compare a model with it part by part from the same camera - tools/models/refmap.py prints every part's size and position against the reference, worst first. Use after saving references (noirm-reference-reading) and before building, then after every blockout pass.
---

# Mapping the parts in reference images

The owner: "map out, in the images, the parts of the body, then start rendering according to that, then compare."
A part map turns each picture into numbers the model can be checked against: no more "looks about right".

## 1. Map each image (`refs/<subject>/<image>.map.json`)
```json
{"view": "0:-5",
 "parts":  {"body": [185, 157, 455, 368], "head": [282, 200, 358, 278], "arm_r": [x0, y0, x1, y1], "hand_r": [...]},
 "points": {"shoulder_r": [x, y], "elbow_r": [x, y], "wrist_r": [x, y], "eye_l": [x, y], "tail_root": [x, y], "tail_top": [x, y], "tail_tip": [x, y]},
 "lines":  {"tail": [[x, y], ...]},
 "widths": {"tail": 58}}
```
- Pixels of the original image, read off the grid (`refcompare.py ... --grid`).
- `body` is the whole subject **without** its long appendages (tail, tentacles), limbs included. The comparison fits
  the model onto it, so map it on every image where the subject is uncropped; images cropped by the frame get no
  `body` box (they are drawn but not fitted).
- Names are the model's: `_l` and `_r` are the **creature's own** left and right. In a 3/4 view the limb reaching
  out under the face is often the **far** one. Decide by which limb overlaps the other, not by which is on the left.
- `view` is the model's camera: yaw 0 faces the camera, **positive yaw turns it to face image-left**, negative
  image-right; pitch > 0 looks down. Choose the sign from where the head points.
- Lines follow the middle of a tail, root first, through the whole image (tails leave the frame: map what shows).

## 2. Check the map
`python3 -I tools/models/refmap.py draw refs/<subject>/*.png` writes `build/preview/refmap_<image>.png`. Look at every
one. A box that cuts through a part, or a point on the wrong limb, poisons everything after it.

## 3. Say which bones make each part (`refs/<subject>/parts.json`)
```json
{"parts":  {"body": ["root", "-tail1"], "head": ["head"], "arm_r": ["arm_r", "-hand_r"], "hand_r": ["hand_r"], "tail": ["tail1"]},
 "points": {"shoulder_r": "arm_r", "elbow_r": "forearm_r", "wrist_r": "hand_r", "eye_l": "eye_l", "tail_root": "tail1", "tail_tip": "tail22!"}}
```
A bone name means that bone and everything under it; `-name` leaves a subtree out. A point is a bone's pivot;
`name!` is the far end of that bone's cubes (tail tips).

## 4. Compare, fix, repeat
`python3 -I tools/models/refmap.py compare MODEL refs/<subject>/*.png [--top 20] [--out file.png]`
- The sheet: each image ghosted, the reference parts thin, the model's parts thick in the same colour, the model's
  points as red dots joined to the reference's.
- The table: every part's width, height and centre, and every point's offset, in **body heights**, reference vs
  model, worst first.
- Fix the worst real diff, rebuild, compare again. **Ignore what the pose explains** (a raised arm in an action
  frame, a tail swinging) and what the frame hides (cropped parts). Write those down as such, so the owner sees why.
- Aim: every must-match part within about 0.1 body heights on the neutral views. Then the owner check-in
  (`noirm-reference-reading`, step 8): send the refmap sheet with the refcompare sheets.
