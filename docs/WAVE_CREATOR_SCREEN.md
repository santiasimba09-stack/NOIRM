# The creator screen (0.60.0)

The second half of the character rebuild. The first half, how people look, is `docs/WAVE_CHARACTER.md` (0.59.0). The owner answered
110 questions (2026-12-22); the numbers below point at them. "Go crazy and delusional" (110).

## What the owner wants, in short
- You, large in the middle, in a **dojo** that changes with your clan (69, 71). **Dark room, parchment pages** (70).
- A **picture for every option, on your own face** (72), hover to try it on (73), sections with an icon and a whole name (74).
- The camera goes to what you change (75). Small idle poses that can be switched off (76). Test buttons: run, punch, hand seals,
  a jutsu pose (77). Day, sunset, night (78). Undo and redo (79). Random per section, fitting your clan (80). Locks (81).
  Quiet music and brush sounds of our own (82).
- Steps **World, Birth, Childhood, You, Look, Dream** (83). Childhood: three moments with a choice each, small effects (84).
  Dream: a goal, a title now, a long quest later (85). You can go back, a kept roll stays kept (86). Fast if you don't care about
  details (87), and a **quick mode** on one page (88). Your own **ninja name**, with a random one (89), used by ninja and card (90).
- Rolls spin as a **scroll of clan crests** (92), a bigger show for a rare one (93), a click skips it (94). Kept rolls side by side
  (95). Your clan changes your look at once (96). Hidden gifts stay "???" (97). A clan's page says what it really plays like (99).
- **The ninja card**: a portrait in a pose you choose (100), name, crest, village, gifts, birth, origin, dream, stats (101). An
  **item** others can look at (102). At the end it flips, the camera pulls back and you wake up in the world (103). Save it as a
  picture (104). A **share code** for the look only (105). No ready-made characters (106).
- You start in underwear in the creator, and choose (58). You start the game in plain clothes from your origin (59) and own your
  clan's outfit **as items** (60).
- **Hair ornaments** (42), hair that **grows** and **scissors** that cut it (45), **height** 0.80 to 1.25 that matters in play (48),
  training makes you visibly stronger (53).

Later, on purpose: the start as a child (23), a disguise for the Transformation Jutsu (109), personality (91), the medic who changes
your body (108), where the headband sits (61: with the clothing wave).

## The screen
One room, one person, one page.

| Where | What |
|---|---|
| Behind everything | The dojo: painted sliding doors, light behind paper, a wooden floor, your clan's crest on a hanging cloth. Three layers that slide a little against each other as you turn. Day, sunset, night. Embers or dust in the light. |
| Middle | You, standing on the floor with a shadow. Drag turns, wheel zooms. |
| Top | The six steps as seals on a brush line. |
| Left | In Look: wooden name tags on a rack (a dojo's *nafudakake*), one per section, icon and name. In the other steps: your ninja card filling in. |
| Right | A parchment page with the choices. |
| Bottom | A lacquer tray: undo, redo, random, light, poses, clothes, code; back and next. |

## As built

**Code:** `client/creator/` (all of the screen), `client/LookPictures`, `creator/` (what the server keeps and decides). Art:
`tools/uigen/gen_{dojo,crests,creator_ui,glyphs,scenes}.py`, `tools/skingen/gen_ornaments.py`, `tools/icons/gen_creator_icons.py`.
Sounds: `docs/SOUND.md`. Numbers: `docs/TUNING.md`. Tests: `NewLifeGameTests`.

| File | What it holds |
|---|---|
| `CreatorScreen` | The room, you, the tray, the steps, undo and locks, how it begins and ends. Its own GUI scale: about 640 x 360 on every monitor. |
| `Life`, `LifeStrip` | Who you are so far, kept while the pause menu is open; the strip at the left. |
| `WorldPage`, `BirthPage`, `ChildhoodPage`, `YouPage`, `LookPage`, `DreamPage`, `QuickPage` | One page each. `FatePage` is what the told ones share, `Reel` the scroll that runs. |
| `Parts` | What the Look step shows where: sections, parts, the camera for each. New slot: put it here. |
| `Pad`, `Desk` | Buttons, words, sliders, hover; the furniture's atlas. `Signs`, `Crests`: brushed signs and clan crests. |
| `CardPainter`, `CardShow`, `NinjaCardScreen`, `StandIn` | The ninja card: painted to a picture, flown in, looked at; the person sitting for the portrait. |
| `Waking` | The camera from your face, round, and home into your eyes; the lids. `/noirm feel camera false` leaves it out. |
| `CreatorSounds`, `CreatorMusic` | What you hear. |

**Pictures of yourself** (`LookPictures`): a tile is your own head or body with one thing changed, painted by the same code as in the
game, a few a frame, and kept until something changes. Resting on one wears it until the mouse leaves.

**What the server trusts:** nothing it did not roll. `Finish` carries the look, name, answers, dream, pose and light; names are cleaned
(`NinjaNames.clean`), answers must belong to the moments rolled for you, scissors change hair only and make nothing longer (`HairGrowth.cut`).

**In the world:** `Stature` (reach, speed, a box that still fits a door; muscle that training puts on), `HairGrowth`, `HairScissorsItem`,
`StartingClothes` (clan's clothes and the origin's, as items), `ClanMarks` (signs that are on by default), `HairOrnaments` (eight things to wear, built
on whatever hair is there: tied styles have their knots in `hair/knots.json`, on loose hair rays feel for the surface), `LookCode`
(`NL1-`), `NinjaCard` and `NinjaCardItem`. Ninja and villagers wear ornaments too (`ninja/looks.json`).

**Rules learned**
- Packet handlers swallow exceptions: a creator that "does not open" is a crash in its constructor. Look for it with a try and a log line.
- A `Slot` list may only grow at its end (saved looks and share codes hold numbers).
- The dev client never compiles while it starts.

**Later, on purpose:** a life that starts as a child, the disguise for the Transformation Jutsu, personality, the medic who changes your body,
where the headband sits (with the clothing wave), the long road to a dream.
