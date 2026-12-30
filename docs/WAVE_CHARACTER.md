# The character wave (0.59.0): how people look

Part 1 of the creator's rebuild (the owner's 110 answers, 2026-12-22). Part 2 is the creator screen. The rules of the look are in
`ART_STYLE.md`, section "People".

## The owner's words, in order
"full mincraft like, like a normal steve in its form, but i do want the new hair, eyes, details" → "more of an anime style … just the
base form for steve stays, everything put on it has to be very different and look good" → "they look too gentle, tho the hair is getting
closer" → "i dont want them tobe angry, just make eyes less round then before hair looks good tho" → "ye, that looks nice, maek sure you
compare them side to side to the current ones and take inspiration".

Turned down on the way: a sculpted body, hair of small cubes, three pixel sizes of a plain Minecraft skin, angry faces.

## As built
| What | Where |
|---|---|
| **A skin is painted, not stacked.** `Portrait` lists the parts and the face; `SkinPaint` paints 512 × 512 off the main thread; `LiveSkin` repaints only the face when it changes. | `creator/{LookLayers,Portrait,SkinPaint,Tones,Cel}`, `client/{SkinComposer,LiveSkin,PlayerSkins,NinjaSkins}` |
| **Parts** (body in four strengths, scars, paint, tattoos, wraps, beards, glasses): white = light, black = ink, coloured in the game | `tools/skingen/gen_look.py`, `look_kit.py` → `textures/entity/look/` |
| **The face** in numbers, live: blink, look, talk, set teeth, shout, wince, close the eyes to meditate | `assets/noirm/face/shapes.json`, `creator/FacePaint`, `client/{Faces,FaceTalk}` |
| **Eyes with a power** are part of the face: tomoe, Mangekyō, Byakugan veins, one or both Rinnegan, sage | `client/{EyesNow,EyeHole,SharinganEyesLayer,SageLayer}`, `client/rinnegan/RinneFace` |
| **Hair:** 57 styles (12 calm ones since 0.60.0, `HairStyles.CALM`), 21 fringes that go with any of them, length, volume, three details by distance, swing | `tools/skingen/gen_hair.py`, `hair_kit.py`, `creator/{HairStyles,HairShape}`, `client/HairLayer` |
| **Joints** bend as one skin | `client/{BendBox,BendyModel,BendyArmorModel}` |
| **Ninja and villagers** differ by a second roll on the same key, so whoever is in a world stays that person | `tools/skingen/ninja_looks.py` → `ninja/looks.json`, `entity/NinjaLook` |
| **Account skins** (no character made) keep their skin and get round-eyed overlays | `tools/skingen/account_eyes.py` |

Compared with 0.58.1 head by head, and taken from it: the flat, near-black lid line; brighter irises; hair that starts on the
forehead (a painted hairline under every fringe); clearer muscles on a normal build.

Fixed on the way: a child's hair hung at their belly and their body was an adult's (also in older versions); elbows and knees showed
cracks and flickered when folded.

**Cost** (render thread, 24 ninja, vertices written without a graphics card): about 0.18 ms each at 6 blocks and 0.15 at 16, the same as
0.58.1 (0.14 to 0.21).

## Rules learned
- A new option goes at the end of its `PlayerLook.Slot` list; an old hairstyle id keeps loading (`gen_hair.py`, `ALIASES`).
- Anything on a head goes through `HairLayer.toHead`: it knows children.
- Resource reload (F3 + T) shows new shapes, parts and hair; code that keeps something built from them clears it there.

## Next (with the creator screen, 0.60.0)
Eight ornaments (the slot exists, nothing draws it yet, so the creator doesn't show it), height that matters in play, hair that grows and
scissors that cut it, a body that shows training, the screen itself (`research/creator-rebuild/answers.md` in the project's files).
