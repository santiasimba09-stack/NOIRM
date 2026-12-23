# Both eyes (0.56.0, protocol 71): everything the owner answered except the Rinnegan

The owner, 2026-12-23: "make it all 2, everything exept the rinnegan in the first one, then build the rinnegan". This is the
first. It covers 107 answered questions; a number in brackets is the question. The Rinnegan is 0.57.0, alone.

**Design rule.** Models, characters' words and scenes are NOIRM's own: own name, shape and colours. Names, roles and
mechanics the owner picked stay. The giant is **Kagemori**, the shadow guardian; the great boss is **Kuon, the Ash Regent**.

## 1. Sharingan and genjutsu
- **Eyes that meet** (`genjutsu/GazePower`, 30-33): hold the Sharingan key while looking at someone. The gaze wheel (`Gaze`,
  `client/eyes/GazeWheel`) offers what your eyes can do. One tomoe: let me pass, forget me, answer honestly. Two: sleep, hand it
  over, follow me, and gifts from merchants. Three: attack them, and **take the mind**. A failure: the target attacks.
- **Held minds** (`MindControl`, 2-3): 2 minds, 4 with the skill, 6 with Eternal eyes, more with mastery (24 at most). Fight,
  follow, stay, free, or **step inside** (`BorrowedBody`): you see through their eyes while your body stands unprotected. Seconds
  for an equal, years for a weak mind. One that wakes remembers.
- **Caught** (34-35): a short scene with something wrong in it; strike it and you wake. Elites play with you: `NeverThere` lets one
  have been a picture all along. Four looks of your own (37): crows, petals, black water, the red-moon village.
- **The duel of eyes** (`EyeDuel`, 36): two open Sharingan meet, one red scene, six beats (nine against an elite) to answer in time. Look
  away in the first moment to refuse. Try it: `/noirm eyes duel`.
- **The skill tree** (`dojutsu/TomoeTree`, 106): one iris to read from the middle outward, three branches.
- **A little of the future** (`Foresight`, `Glimpse`, 107): at three tomoe blows show before they land; *Look ahead* plays seconds that
  haven't happened, and a death in them didn't either.
- **Kotoamatsukami** (`PlantedThought`, 40): a player carries one of five hidden thoughts for seven days, finds excuses for it, sees one
  feather fall, and learns the truth when it ends. `eyes.kotoamatsukamiOnPlayers` turns it off.
- **Beasts** (38-39): three tomoe hold a subdued beast, a Mangekyō one beaten to half strength, Eternal eyes any. *Climb up* on the
  wheel: you stand on its head, it walks your way and strikes when you do (`BeastRide`). A giant's eyes are reached from the ground.
- **The masked man** (`clanlife/MaskedMan`, 39): once per world, after signs, he rides a held beast at a village.
- **The eye crow** (`entity/EyeCrow`, 41): a real crow with one red eye guards you or a place. If it dies, the eye drops.

## 2. Mangekyō
- **The opening** (29): the world stops, your face fills the view, the new pattern forms, then time comes back with its first use.
- **One black fire** (`FlameShape`, `BlackFire`, 28): Amaterasu and Kagutsuchi are one power that learns shapes with use. It never goes
  out by itself; only its owner calls it back (or an empty sealing scroll).
- **Remade** (23): Yatagarasu is a genjutsu (whoever strikes the flock falls into the crows' world), Tokoyo stops a clock you can see,
  Yasakani is a cord of beads.
- **The wheel**: time slows to half while it is open, alone in the world (20); a double tap repeats the last power (21).
- **Tomoe turn and grow** in the eye itself when a new one comes (102).

## 3. Kagemori, the giant (13-19)
Drawn in ink and flame from one mesh (`tools/giantgen/gen_giant.py`), it grows bone by bone and plate by plate and never stands still.

| Stage | Height | Stops | Holds | Drain/s | Needs |
|---|---|---|---|---|---|
| 1 The cage of ribs | 2.8 | 55% | 60 | 3 | the Mangekyō |
| 2 The antlered bones | 5.4 | 70% | 140 | 5 | 150 XP |
| 3 The guardian | 7.6 | 85% | 260 | 7 | 600 XP |
| 4 The whole body | 17 | 90% | 420 | 9 | 1500 XP |
| 5 The winged colossus | 28 | 94% | 700 | 12, +4 flying | 1500 XP and Eternal eyes |

- From stage 2 your blows are its blows; **crouch and attack** uses your own hands. Crouching no longer shrinks it. You are seen whole inside.
- It carries you in its chest from stage 4: long strides, high leaps, landings that shake the ground. Jump twice as the colossus to fly.
- A second weapon from the eyes you took (17). A blind user who had reached stage 3 can raise it for double chakra (18).
- What it breaks is decided by `eyes.susanooBreaks` (default `whole`: from stage 4). It all grows back.

## 4. Kuon, the Ash Regent (27, 46, 65)
A letter once you are strong enough and own a Mangekyō; an ash field that stands apart from everything (`regent/AshArena`, `AshField`). He sits
until you come close. Then his war fan, the guardian (72%), the sky (50%: twelve stars and a great one; stand behind a stone or strike it
down), the pale colossus (30%). He can be beaten, or shown Izanami, and may then walk with you. The field heals and he can be fought again.

## 5. Izanagi, Izanami, the Naka shrine (43-52)
- **The hall** under the shrine starts quiet and turns into a nightmare as your eyes evolve. The seventh tatami opens for an open Sharingan.
- **The tablet**: signs light up for your eyes; you follow four figures with your gaze. One tomoe the clan's story, two a fire jutsu, three
  Izanagi and Izanami, Mangekyō a faster giant, Eternal the first word about the Rinnegan.
- **Izanagi**: 60 s in which no death counts (with Hashirama cells 90 s). The film runs backwards and that eye closes for good, used or not.
- **Izanami**: the same blow twice closes a circle; the target walks it until it accepts. Ninjas leave you alone, some join; a boss gives up.
- Old worlds get a lonely shrine in forest nobody has seen yet (48).

## 6. Love and hate (53-57)
`heart/Heart`: the Uchiha feel both too hard. A candle on the Eyes screen, no number. Both give strength (15% each; the dark choice 30%). Losses,
betrayal and an attacked home feed one; meals, sparing, saving and friends the other. Full hate asks you a question; there is one long way back.
`heart/Standing`: what each village thinks of you; under -30 the shops shut, under -60 they attack.

## 7. Uchiha life (58-68)
- **The quarter**: white and dark houses, shrine, police station with cells. Big Leaf villages always have both clans' quarters (12).
- **Police** (`Arrests`): cases, rope, walk them in, ryō. Break the law there and you spend a night in the cell, or break out.
- **The war fan** (`WarFanStory`, `WarFanItem`): earned from the clan by strength and an errand. Wide swings push, a held swing is a gust, a long one a
  storm, and every ten seconds it throws a jutsu back.
- **The night of the massacre** (`Massacre`, 61-64): from day 60 a 3% chance each day, five days of signs. Hide your people, stand, stop it, or be the one
  who is asked. A child survives. The clan is gone for good. `eyes.uchihaMassacre` turns it off.
- **Teachers**: Itachi by night (`NightVisits`), Shisui by the river (`RiverMeeting`), Obito once the mask is off (`WithoutTheMask`), Kakashi's eye lessons.

## 8. Byakugan (69-76)
- **Open**: colours stay, bodies keep their look with lines of chakra inside, wild near the heart, closed points black. **Hold the focus key**: the dark
  view, walls as thin outlines. Trained eyes (level 3): close them, open them again, and the view leaves your body.
- A strip on top shows what is behind you. It reads wounds, poison, illness, genjutsu, clones and the next jutsu. Free up to 100 blocks.
- Elites find your blind spot after a long fight (74). `/noirm vfx dark_view` sets how dark the focused view is.
- **The Sun's Eye** (`SunsEye`, 73): a gift of Uzumaki and Hyūga blood in four stages, gold in the white: it wakes to protect somebody.
- **The White Wheel** (102): a child of Uchiha and Hyūga: tomoe in white eyes, both at once drain more.

## 9. Gentle Fist (77-89)
- 24 closing points in four gates. Arms: no seals. Legs: a limp. Chest: no chakra. Head: dizzy. All closed: they die of chakra depletion (83).
- A trigram circle grows under your feet with every palm. A charged palm reaches further.
- **Rotation** tap or hold (the bowl in the ground heals), **64 Palms** in rhythm (2, 4, 8… up to 256 when mastered), **Protective Palms** as a net,
  **Twin Lions** that bite, **Gentle Gates** in five calm stages that tire you and never kill.

## 10. Hyūga life (90-99)
- Main or branch house; the seal's scenes are dark: you kneel, a hand closes over your forehead. A cruel heir loses the clan's respect.
- Orders (`HouseOrders`), lessons that make mastery faster (`HouseLessons`; alone it takes longer), the stolen night (`StolenNight`), hunters from Cloud
  and Mist who want your eyes (`EyeHunters`), and freeing the caged bird (`CagedBird`). The two clans tease and spar (`ClanRivalry`).

## Commands to see it
`/noirm eyes duel|tree|heart|thought|crow` · `/noirm mangekyo susanoo|ability|npc|eternal` · `/noirm clanlife build|visit|talk|seal|house|order|hunters|fan|jail|massacre|itachi|shisui|obito|stolen|bird` ·
`/noirm byakugan level|sun` · `/noirm event regent|masked` · `/noirm genjutsu test <scene>`. Full list: `docs/COMMANDS.md`.

## For the next builder
- On the client `ShinobiCapability` holds only a player's look. Eyes, jutsu and chapters come from `ClientPowers`.
- `tools/dev/Swap.java` swaps changed classes into a running client in seconds (no new fields or methods in mixins).
- Only Shukaku has a body of its own; the other eight beasts use a stand-in.
- Later: eye theft and Danzō's arm, the Rinnegan (0.57.0), the Tenseigan.
