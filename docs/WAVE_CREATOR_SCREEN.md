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

### Pictures of yourself
`client/creator/Tiles`: a tile is **your own head (or body) with one thing changed**, drawn live in 3D with the same painter and hair
as in the game. Faces are painted once per change and kept (`FaceChips`); hair is drawn from its mesh.

## Order of work
1. The room (`tools/uigen/gen_dojo.py`), the layout, the Look step with live tiles. First picture to the owner.
2. Hover preview, undo and redo, locks, random per section, lights, poses, share code.
3. Fate: the scroll reel, clan page, kept rolls, Childhood, You (name, gifts), Dream, quick mode.
4. The card: item, portrait, reveal, save as a picture.
5. In the world: ornaments, hair growth and scissors, height, training body, starting clothes.
6. Sound, tests, docs, release.
