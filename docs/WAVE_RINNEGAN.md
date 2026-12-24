# The Rinnegan (0.57.0, protocol 72)

The owner, 2026-12-23: "build the rinnegan, i want you specially foccused on giving a great rinnegan so thats why i leave it alone, do
not go short on the research". Earlier: "give me a rinnegan NOONE will ever forget when using it", "make them crazy and cannon like".

- **Research and plan:** https://claude.ai/artifact/Gf4TENCszgiWuZL2fixqkv
- **The owner's 71 answers:** https://claude.ai/artifact/DfAvKzSwYuutQ3kxAbtUjt (the "Your answer" column; empty = the default in the row).

**The idea.** The wheel of life: the eye is a wheel and you turn it. Rings are everywhere: the wheel on screen, the ripples in the air,
the crater a great push leaves. Canon powers come in by name, role and species; models, scenes and words are NOIRM's own.

**What the owner decided** (it wins over older notes): the only price is chakra (no hearts, no grey hair); the ground stays broken;
nothing is lost when they wake, one key turns between Rinnegan, Mangekyō and Sharingan; one eye alone only as the Sage's gift; near
invincible while open; ninja who see them freeze for a second, then the weak run, the strong fight, the great ones only comment.

## The eyes

- **Who** (`rinnegan/Rinnegan`): Uchiha blood, Senju blood (or Hashirama's cells) and Eternal eyes. A blow that leaves 15% health stirs
  them. Then five nights of the wheel (`client/rinnegan/WheelDream`): twelve ink pictures, five of them **your own story** in red ink
  (first kill, village, crew, rival, whoever you lost: `Rinnegan.story`, `RinneData.died`).
- **Day signs** while they wake (`RinneSigns`, `client/rinnegan/DaySigns`): rings on still water (day 1 on), ringed eyes in your
  reflection (day 2 on), and now and then every animal near stops and stares while the world goes quiet.
- **They open** at dawn, or in the middle of a fight: the world stops, you rise, the rings form, you come down (a fight ends with a push
  from the air). Everybody online sees the colour come back.
- **One key** (`Rinnegan.flip`, `EyeWheel`): tap turns Sharingan, Mangekyō, Rinnegan; hold for the path wheel. Trails behind the eyes
  while you move, thin, for the Sharingan too (`EyeTrails`).
- **One eye:** the Sage's gift (`SageGift`): a scene, one of three gifts (a safer body, two more trades, the End's door), left eye.
- **Borrowed eyes** (`RinneEyesItem`): paths only, 0.65 of the strength, always open, and they drink chakra.
- **The body** (`RinneBody`): open rings take half of every blow (a third when mastered) and mend three times as fast; only a hard hit
  (12% of your health) breaks a great art; `RinneArts.firm` keeps you standing.
- **Practice** (`Rinnegan.grown`): uses / (uses + 40) per path. The wheel's page on the Eyes screen (`WheelPage`) shows it, and each
  picture takes its path's colour at half.

## The paths (X is the first power, Y the second)

| Path | X | Y |
|---|---|---|
| **Gods** (`RinneArts`, `GroundWave`, `LittleMoon`) | tap: push; hold 15 s: the great push, a crater of 60 to 110 | tap: pull; hold: the moon, up to 48 wide, hangs as long as your chakra holds it |
| **Warriors** (`RinneArms`) | four arms with a mind each: punch after you, block from behind, hold your weapons, climb | tap: volley; hold: shot; 3 s: a beam that cuts hills |
| **Beasts** (`RinneBeasts`, `RinneBeast`) | the ring of eight, three at once (all when mastered), each with its own trick | see through one, turn from one to the next |
| **Hungry** (`RinneHunger`) | drink jutsu, or whoever your hand is on | give it back; past the brim your next jutsu is far stronger, and burns away |
| **People** (`RinneMinds`) | read a mind: clan, best jutsu, camp, a secret; afterwards you hit harder and are hit softer | 4 s: pull the soul out (great ones lose a third) |
| **Judged** (`RinneBell`, `RinneBells`) | a bronze bell comes down over them, rings, and hums chakra and then life out of them | the warm bell: you and your crew whole again, limbs too |
| **Outer** (`RinneRods`, `RinneSix`, `RinneReturn`, `RinneHusk`) | tap: rods (1 dearer jutsu, 2 slow, 3 no chakra, 5 kneel); hold: six you have beaten stand up | tap: the one you look at gets up; looking at nobody, with 5 or more fallen and full chakra: everybody, after a second tap within 4 s (it takes all your chakra); hold: Utsuro, the Hollow, 60 s |

- **The six** (`RinneSix`): the best six from `WheelDead`, one path each, in burial clothes. The Judge picks up whoever falls. Look
  through any of them, be them (`BorrowedBody`), send them. Six small faces on screen (`SixView`).
- **Your own power** (`RinneOwn`): **shadows** (`RinneShade`) with both eyes, only seen by the same rings; everybody else has the rain, the
  footprints and half a second of silence. They take the last blow for you. **Stars** (`RinneStar`): one, then two, then three, each
  wider; a giant's fist or the war fan's storm breaks one in the air. With one eye instead: **trading places** (`RinneTrade`, 48 blocks,
  three in a row) and **doors** (`RinneDoors`: Nether, End, home, three kept places; others may walk through).

## Who else (`RinneNpcs`)

- **Wild:** config `eyes.rinneganNinja` (0.6% of A-class, three times that for S). Closed until a fight. Beaten before they open, they
  open late instead, once (`notYet`).
- **Madara** and **Nagato** are in the bingo book (`RinneLegends`). Madara opens his at 60% health with his giant and shadows, and calls a
  star at 32%. Nagato sits before a wheel of black rods (`RodsView`); his six fight for him; at three fallen the moon rises, and when all
  are down he stands up for one great push.
- **The stranger** (`RinneStranger`, `eyes.rinneganStranger`, 1% a day): walks past with six bodies.
- **Kuon** opens one eye in his second part. **A crew mate** can wake them (very rare) or be given eyes.
- **Beaten owners** (`MercyScreen`): take their eyes, or leave them, and they sit down and teach once a day (`RinneTeachers`).
- **Villages** (`VillageAwe`): always the same mood per village. A third shut the great gate when they see you coming (it opens when you
  are gone; config `eyes.villagesShutGates`), a third have a few people who kneel and leave a gift a day, the rest stare.

## Try it

`/noirm rinnegan give both|one|borrowed|none`, `path`, `use first|second|eye_first|eye_second [ticks]`, `beast`, `meet
ninja|madara|nagato|stranger`, `stir`, `dream 1-5`, `open [fight]`, `sage`. Everything is in `docs/COMMANDS.md`.

## Rules learned

- Great arts use `Destruction.uproot`, never `erase`: `erase` leaves chests, fires and water hanging in the air.
- A key shared by two systems asks `HiraishinClient.uses(key)` or `PathWheel.PathKeys.ours(key)` first.
- Post shaders are rebuilt on a resource reload (`RippleView.rippleClock`), or a change can't be seen.
- `tools/animgen/gen_anims.py` rewrites 41 files that were tuned by hand later: keep only the new `rinne_*` ones.
- The full suite keeps about 25,000 chunks loaded: `gameTestServer` runs with 7 GB.
- A world with nobody in it stops ticking after 300 ticks, tickets or not: call `ServerLevel.resetEmptyTime()` (`RinneDoor.hold`).
- `RenderLevelStageEvent.AFTER_LEVEL` hands over the lens, not the camera's turn: draw at `AFTER_WEATHER` (`WorldDraw.draw`); solid far things
  at `AFTER_PARTICLES` with their own `VertexBuffer` and shader.
- On the client `hasChunk` always says yes: ask `getChunkSource().getChunk(x, z, FULL, false) != null`.
- Several ticks can pass between two pictures: what must happen before the first step in a new place goes in the tick, not the frame.
- What is taken off a body after `addFreshEntity` but before its first tick is never told to clients: dress it first. The first animation
  isn't played either: wait for `tickCount > 4`.
- Server entities far from the player may not tick: drive them with `RinneClock.later`.
- A clan made up for a test isn't there when a body is read back from its data: use a canon one.
- Looks (`Mangekyo.look`): bits 16-17 how many ringed eyes, 18-20 the path, 21 driven by somebody, 22 Nagato's wheel.
- Tests: `RinneganGameTests`, `RinneGiftGameTests`, `RinnePathsGameTests`, `RinneOwnersGameTests` (`tools/dev/test.sh rinne`).
- Assets: `tools/rinnegen/gen_textures.py` (bell, rods, stone), `tools/beastgen/gen_wheel.py` (the eight beasts), `tools/giantgen/arms.py` and
  `gen_utsuro.py`, `tools/eyegen/gen_wheel.py` (the dream pictures, white so they can take a colour), `tools/soundgen` (`rinne_*`).

- **Play it in survival, in a village, before a release.** Creative mode hid that the great push dropped its owner into the crater (24 to 1.5 health), and that
  the pull and the People missed whoever moved. Two open rings now mean no fall damage (`RinneBody.ringedLands`); aim allowance `RinneArts.AIM`.
- In commands, aim with `anchored eyes facing entity ... eyes`, or the shot goes from the feet.

## Later

The Rinne Sharingan for players, and the Tenseigan ("after the rinnegan").
