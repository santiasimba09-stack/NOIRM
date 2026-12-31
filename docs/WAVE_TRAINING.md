# Wave: real training (0.66.0, protocol 80)

The owner: "actual training, like lifting weights, running, swimming, etc". 168 questions, all answered:
https://claude.ai/artifact/PqWZtSAXrRC6DvfzNuKofP . What differs from the defaults, with quotes: project files
`research/training-wave/answers.md`. One release. **First step: pictures** (a push-up, a stone lift, a swim, two trained bodies).

## Decisions
- **A rep:** hold to go down, let go at the right moment to come up. Easy to do okay, hard to do perfectly (a perfect one teaches twice
  as much, a set of them ends in a **golden twinkle**). Easy mode: hold the button, 25 %. Nothing works while you are away.
- **Real kilos**, painted small on the thing. Your strength against the weight decides how many times it moves. **No hard limits**
  on strength or lifts: taijutsu specialists must exist. Boulders and trunks come out of the land; what you lift you can throw.
- **As many sessions as stamina allows.** Gains: a third at once, a third when you eat, a third when you sleep.
- **Parts:** arms, legs, core, lungs under one Strength. Soreness and strains by part. Muscles grow on the drawn body (three steps at
  most), nothing else about the body changes.
- **Taijutsu rests on others:** strength, lungs, perception, speed and the skill in your style.
- **Surviving a fight that nearly killed you** is what gives the big jumps.
- **Speed test:** the wooden man with arms (many sticks), as in old Chinese films. Fist styles get a review: fix, improve or redo.
- **Running** (breath, laps, terrain, courses), **swimming** (four strokes, hard, spammable once good), **bare-hand climbing** (also a way
  to travel), pull-ups, posts over water, a plant that grows daily, floor exercises that stack with weights.
- **Weights** on wrists, ankles and chest under the clothes, any kilos; off with one key in a fight: they break the ground, everybody
  stops a second, you have your true numbers.
- **Food:** a lot of new dishes; you can **eat ahead** ("ninjas go on missions for months then come back and eat A LOT"). No thirst.
- **Long arcs:** masters' programmes longer than a week, daily or up to four sessions a day (Guy). Crew with plans, partners, sparring,
  clones and meditation. Rival trains. Records, arm wrestling, somebody famous now and then.
- **Places:** lifting yard, running path, swimming spot, climbing wall, posts, course, a hall, strength stones at shrines, wild places,
  your own yard. **Ninjas there really train**, not five round one dummy.
- **Lab machines go**, the idea is done again properly.
- Also: no impact frames and far less broken ground when something dies.
- **Not wanted:** tag, tower stairs, lake races, grip jars, posture change, festival, village morning exercise, dawn bonus. Later: the
  deadly forest, students of your own.

## How it is built
| Piece | Where |
|---|---|
| Exercises drawn by phase (0 to 1 is one rep), hands and feet solved so they stay where they are put | `tools/animgen/gen_gym.py` -> `player_animation/gym_*.json` |
| What an exercise trains and asks | `data/noirm/exercise/exercises.json`, `com.noirm.workout.Exercise` |
| A session (server: load, stamina, gains; client: rhythm, camera, count) | `com.noirm.workout`, `client/workout` |
| The body: parts, tiredness, gains that wait, records, streak | `workout/Body` in `ShinobiData` |
| Masters' programmes, days in one scene, promises and journal | `workout/{Programme,Montage,Journal}`, `data/noirm/exercise/programmes.json`, `client/workout/{MontageScreen,JournalScreen}` |
| Posts, logs, targets, the wooden man, partners | `workout/{Posts,Partner}`, `entity/TrainingDummy` |
| Games for the head | `workout/Mind`, `client/workout/mind/` |
| Grounds with a hall, ninjas who drill, people who watch, the rival | `workout/{GymHall,NinjaDrills,Onlookers}`, `living/rival/RivalTrains` |
| Wild places | `world/wild/WildTraining`, `workout/WildPlaces`; `/noirm body place <fall\|boulders\|crater\|old_ground>` |
| Skill in a style, taijutsu that rests on the body | `combat/StyleSkill` |
| The lab machines' ideas again: dream scroll, blood paper | `science/{DreamScroll,Simulator,SimArena,BloodPaper}`, `client/science/Dream*`, dimension `noirm:simulation` with biome `noirm:dream` |

## Good to know
- Try it: `/noirm body` (`set all 60`, `rest`, `lift stone 200`, `weights 80`, `place fall`), `/noirm dream`. Everything else is on the training wheel (`;`).
- A rep is played **by phase, not by time**: the client moves the phase, the server only counts reps and refuses ones faster than a body moves.
- Under a waterfall the current pushes people off: a session moves them to its foot and holds them there (`WildPlaces.fall`).
- Old worlds: a simulator pod in a bag becomes a dream scroll, a scanner blood paper; placed machines are gone (`Science.oldNames`).
- **Not built:** a toad on your back for push-ups, balancing on a narrow beam. **Later:** the deadly forest, students of your own.
