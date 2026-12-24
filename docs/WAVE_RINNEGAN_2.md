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
- Points, not uses: a use is worth almost nothing, whoever falls or is struck by a path gives by their class (`RinneMastery`). Half at 100 points.
- Five rings per path. Strength runs from 0.55 to 2.4 times; each ring opens something. All seven whole: every power goes one step further.
### The screen (`RinneScreen`)
- Pages: the wheel (mastery, what each ring opens), the six (everybody you have beaten, a picture of each, one place per path), the guide
  (every key, a drawing of each move), the beasts, deeds (villages, fear, places named after you). From the Eyes screen, and its own key.
### The great push
- 15 s: dust runs away, tiles and leaves lift, then stones, then whole roofs hang round you; people look up, run, some come to stop you; one
  second of silence; then it goes. The land round the crater is dead: broken rock, cracks, magma, boulders thrown out, trees laid flat, walls left as stumps,
  a pillar of dust for minutes, smoke for a day, a name on the map for good.
### The rest: see the checklist below, one line per answer.

## Checklist (Q = the owner's question number)

- [ ] Controls, path bar, flying (Q5, Q20, Q21) - [ ] Mastery (Q39, Q66, Q67) - [ ] Quiet screen, names hidden, pop-ups wait (Q22-25), earned name (Q26)
- [ ] The Rinnegan screen: six, guide, beasts, deeds (Q1, Q54)
- [ ] Great push: build-up, silence, crater, rim, boulders, rubble to search, lake, name, tents after ten days, clash of two pushes (Q7-16, Q92)
- [ ] The six: look, choice, walk with you, revived by the paths, old friends (Q53-58)
- [ ] Beasts: size, fear, dog's heads, bird carries and grabs, a beast that stays (Q40-43)
- [ ] Hungry: new look, drinks the strength of a blow, eats everything, overfull light (Q44-46)
- [ ] People: more in a mind, a picture of the past, soul lamps or waking them (Q47-49)
- [ ] Judged: "Guilty?", a bell at home, cures everything (Q50-52)
- [ ] Outer: Utsuro in wood, stands and walks (Q59, Q60), a second life (Q61), pets come back (Q62)
- [ ] Shadows: black-and-white you, told what to do (Q32, Q33); trade with a block (Q34); a door can bring the crew (Q36)
- [ ] Moon that stays, your own place inside it (Q27, Q28), a star bursts it (Q29), bells and running (Q30), star metal: arms and armour (Q31)
- [ ] The world: hunters, leader comes down, peace, fear pays, shrine, tales, prepared enemies, eye thief (very rare), crew (Q65, Q68, Q70-78)
- [ ] Old craters turn green (Q79). Nagato's talk (Q80, Q81). Madara comes once, may win, may offer to train you (Q82, Q83). The stranger answers (Q84).
      Robes for wild owners (Q85). The Sage comes back once (Q86). Dreams a bit better, the lake sign (Q88, Q89)
- [ ] Sound: push, bell, opening again; drums and one voice; silence (Q90-92). Server settings: normal, one, off (Q69)
