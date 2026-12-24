# The Rinnegan, polished (0.58.0, protocol 73)

The owner answered the 97 questions of "Judging the Rinnegan" (https://claude.ai/artifact/LDzFvFQUWqYwrq9Pmr4naf) on 2026-12-24 and closed with:
"nothing, just the changes i told ya, go crazy on this ones, i want the best animations, textures and effects you can do". One release.
An empty row or "default" means the default written in that row. What exists already: `docs/WAVE_RINNEGAN.md`.

## What the owner wants changed most (their words, in short)

1. The animals are **way too small**; bigger, more terrifying, with exaggerated features (the bird's drill, the lobster's claws); more skills.
2. A **guide in the game**: the keys, how to change path, what each button does.
3. **Choose which beaten ninja stand up**, and which path each gets, on **a Rinnegan screen of its own** that opens from the Sharingan's.
4. Utsuro: they "didn't quite like the ghoul": closer to a **withered wooden colossus**, wood-like texture.
5. The great push: "the destruction doesn't feel that intimidating, like you just wiped that part of the world **forever**".
6. **People look up in fear and disbelief**, comment on their imminent death. Fear and respect from ninja and villages.
7. The six: rods better spread over the body, **paler** than alive.
8. Nobody slips out of the pull. 9. The shadows are **a black-and-white version of my character**.
10. **Flying**. The controls are "not quite good", so they couldn't use the paths together.
11. **Mastery must matter much more**, and come from strong enemies (a zombie nearly nothing, a legend a lot). All paths mastered: every power grows.
12. **No fingers on hands** (doesn't fit Minecraft). Fights are played in third person. They love how the four arms look.
13. A new look for the Hungry path. It eats anything and everything.

Not in this release: tailed beasts (after the character), village building, Rinne Sharingan, Tenseigan (each its own release).

## Design

### The Centre (how it is played)
- With open rings, **F** ("swap hands" while the rings are open, `path_stance`) lifts you off the ground into the **Centre**: the hub of the wheel. The hotbar becomes
  the **path bar**: 1-7 turn the path, 8 and 9 are the eyes' own two powers, the wheel of the mouse turns too, **left click is the first power,
  right click the second** (hold them as before). Over the bar stands what each button does on this path. F again: down, and your hands fight.
- In the Centre you **fly**: space up, sneak down. How fast and how high grows with the Gods; on the Warriors' path sprinting lights the **jets**.
- Outside it everything stays as it was (X, Y, the wheel on the key left of 1); in the wheel 1-7 pick a path at once.
### Mastery
- Points, not uses: a use is worth almost nothing, whoever falls or is struck by a path gives by their class (`RinneMastery`). Rings at 25, 75, 160, 300 and 500 points.
- Five rings per path. Strength runs from 0.7 to 2.2 times (1.25 on top when all are whole); each ring opens something. All seven whole: every power goes one step further.
### The screen (`RinneScreen`)
- Pages: the wheel (mastery, what each ring opens), the six (everybody you have beaten, a picture of each, one place per path), the guide
  (every key, a drawing of each move), the beasts, deeds (villages, fear, places named after you). From the Eyes screen, and its own key.
### The great push
- 15 s: dust runs away, tiles and leaves lift, then stones, then whole roofs hang round you; people look up, run, some come to stop you; one
  second of silence; then it goes. The land round the crater is dead: broken rock, cracks, magma, boulders thrown out, trees laid flat, walls left as stumps,
  a pillar of dust for minutes, smoke for a day, a name on the map for good.
### The rest: see the checklist below, one line per answer.

## Checklist (Q = the owner's question number)

- [x] Controls, path bar, flying (Q5, Q20, Q21) - [x] Mastery (Q39, Q66, Q67) - [x] Quiet screen, names hidden, pop-ups wait (Q22-25), earned name (Q26)
- [x] The Rinnegan screen: six, guide, beasts, deeds (Q1, Q54)
- [x] Great push: build-up, silence, crater, rim, boulders, rubble to search, lake, name, tents after ten days, clash of two pushes (Q7-16, Q92)
- [x] The six: look, choice, walk with you, revived by the paths, old friends (Q53-58)
- [x] Beasts: size, fear, dog's heads, bird carries and grabs, a beast that stays (Q40-43)
- [x] Hungry: new look, drinks the strength of a blow, eats everything, overfull light (Q44-46)
- [x] People: more in a mind, a picture of the past, soul lamps or waking them (Q47-49)
- [x] Judged: "Guilty?", a bell at home, cures everything (Q50-52)
- [x] Outer: Utsuro in wood, stands and walks (Q59, Q60), a second life (Q61), pets come back (Q62)
- [x] Shadows: black-and-white you, told what to do (Q32, Q33); trade with a block (Q34); a door can bring the crew (Q36)
- [x] Moon that stays, your own place inside it (Q27, Q28), a star bursts it (Q29), bells and running (Q30), star metal: arms and armour (Q31)
- [x] The world: hunters, leader comes down, peace, fear pays, shrine, tales, prepared enemies, eye thief (very rare), crew (Q65, Q68, Q70-78)
- [x] Old craters turn green (Q79). Nagato's talk (Q80, Q81). Madara comes once, may win, may offer to train you (Q82, Q83). The stranger answers (Q84).
      Robes for wild owners (Q85). The Sage comes back once (Q86). Dreams a bit better, the lake sign (Q88, Q89)
- [x] Sound: push, bell, opening again; drums and one voice; silence (Q90-92). Server settings: normal, one, off (Q69)

## As built (2026-12-24)

| Part | Where | Remember |
|---|---|---|
| Playing it | `RinneCentre`, `client/rinnegan/CentreView`, `PathWheel` | F with open rings; the belt becomes the paths; the mouse buttons are the two powers |
| Mastery | `RinneMastery` | Tenths of a point in `RinneData`; `tenths(1f)` is whole. Five rings a path; ring 3 makes the great push 10 s instead of 15 |
| The screen (key P, or from the Eyes screen) | `client/rinnegan/RinneScreen` with `RinnePage`, `SixPage`, `BeastPage`, `GuidePage`, `DeedPage`; `RinneScreens` | Guide texts are lang keys `guide.noirm.rinne.*` |
| Great push | `GroundWave`, `RinneCrater`, `RinneRuins`, `RinneLift`, `RinneDread`, `RinneClash` | The land that lifts is really gone from the ground and falls back when the push is broken off |
| The six | `RinneSix`, `client/rinnegan/SixLayer`, `PaleBody` | Coats from `tools/rinnegen/gen_coat.py`, one lining for each path |
| Beasts | `RinneBeast`, `BeastKind`, `tools/beastgen/gen_wheel.py` | House-high; a second trick each; one may stay with you |
| Utsuro | `RinneHusk`, `tools/giantgen/gen_utsuro.py` | `path outer`, second power. (`eye_second` calls a star, not Utsuro) |
| Hungry, People, Judged | `RinneHunger` + `Jaws`; `RinneMinds`, `RinneSouls`; `RinneVerdict`, `HomeBells` | |
| Shadows | `RinneShade`, `client/rinnegan/ShadeView` | They wear their owner's own skin, in black and white, and take orders |
| Moons | `KeptMoons`, `MoonPlace`, `MoonRain`, `client/rinnegan/MoonSky` | A dimension of its own; a night slept there is a night on the earth |
| Star metal | `com.noirm.star`, `tools/weapongen/gen_star.py`, `tools/gear/star_wear.py` | Only from the crater of a star |
| The world answers | `RinneFate` (who is on their way), `RinneReckoning`, `RinneGrudge`, `RinneChallenges`, `RinneThief`, `RinneVisits`, `RinneNagato`, `RinneStranger`, `RinneCalls`, `RinneShrine`, `RinneGossip`, `RinneCompany` | `/noirm rinnegan comes <who>` brings each of them at once |
| Sound | `tools/soundgen/recipes.py`, `client/rinnegan/PowerMusic` | Two drums and one low voice; one whole second of silence before a great blow |

**Learned:** entities wider than five blocks must not ask every block they touch about water (`mixin/EntityWadeMixin`: that alone stopped the
server for seconds); a crowd that runs looks for its way in turns (`RinneDread.AT_ONCE`); nobody may pick a fight with somebody who is
talking (`RinneNpcs.teachersDontFight`).

**Played and seen in the real client:** everything except these, which are only covered by tests or not at all: the crew's words, pets that come back,
the bird carrying its owner, the buried barrel under rubble, a door that brings the crew, orders to guard for the shadows.

**Learned in 0.58.1:** `BlendMode` keeps the last blending in a static field and skips applying what it thinks is set, so a shader with its own blend
leaves the next vanilla shader (the vignette) opaque: `client/FreshScreen.settle()` after such a shader, and give shader JSONs the ordinary blend. The rest of
Utsuro lives in `RinneData.huskRest`, so that it is saved and synced.
