# Changelog

Newest first. One entry per working session or PR.

## 2027-01-01 — Masters are people (= v0.70.0) (branch `claude/project-thread-5to2jb`, PR 74; protocol 83)

The owner asked for masters who feel like real people, and left every choice to us. As built: `WAVE_MASTERS_PEOPLE.md`.

**Talking**
- **A paper box beside the speaker's head,** for every dialogue in the mod: answers under it, letters as they speak, gestures, a voice. About 990 lines
  for 38 people, in English and Spanish. They remember what you said, notice your wounds, the rain, your eyes, your last fight.
- **They tell you your weakness** from your real last fights, with numbers, give you a plan, and compare when you come back.
- **Words before a fight,** once a day, that help for a while.

**Spars**
- A bow first, five kinds of round, and **peace at the end:** your last punches don't start a real fight any more. A real fight only when you ask.

**Lives**
- Masters train, teach, read, write, drink tea, walk and sleep by the clock. Six have students with names.
- **Ten ways of teaching:** race Guy, sit still, listen blind, catch stones, hide and seek, questions... with gifts that stay.
- **Tsunade,** who plays dice for her lessons. Silver Fang, Suiryu, Garou and Shibi have homes in the world now.
- **Anyone teaches:** guards, students, ninjas and villagers. A few villagers are more than they seem. Every villager has a name.

**Fixed**
- A master's test could be passed by somebody else's blow.
- Casting any jutsu put out the fire an enemy had set you on, and made you fireproof for 15 seconds. Only your own side's flames spare you now.

Commands: `/noirm talk ...`, `/noirm master camp <who>`, `/noirm master day <what>`. Handbook: "People". Tests: `MasterPeopleGameTests`.

## 2027-01-01 — More for the creator, and clones that work (= v0.69.0) (branch `claude/project-thread-5to2jb`, PR 73; protocol 82)

A small wave from the owner's own list. As built: `WAVE_CLONES.md`.

**The creator**
- **About 130 new choices:** 15 hairstyles, 4 fringes, 8 things for the hair (horns, cat ears, a fox mask, goggles...), 9 eye shapes, pupils,
  irises, the white of the eye, brows, mouths, scars, marks, paints, tattoos, earrings, eyewear, 17 garments, 4 necklaces and 16 first outfits.
  Some nod to other anime, in our own drawing.
- **Keep one of two clans** and spin only the other: click its plate. It costs 2 spins.

**Shadow clones**
- **They look exactly like you,** clothes and all.
- **They take jobs:** guard, scout, strength, run, spar, chakra control, practise a jutsu, drill a nature, gather senjutsu. Right-click a clone,
  or press K and choose "Your shadow clones", or type `/noirm clones`. "Same next time" keeps the plan. What they learnt comes back when they go, and tires your mind.

**Fixed**
- Caps, beanies and other cloth hats went into your hand. They go on your head now, also with a right click.

Tests: `CloneJobGameTests`, `aKeptClanStaysAndCostsTwoRolls`, `clothHatsGoOnTheHead`.

## 2027-01-01 — Faster, lighter, and a more real land (= v0.68.0) (branch `claude/project-thread-5to2jb`, PR 72; protocol 81)

The owner asked for everything 8 times faster and a far view better than Voxy. Every number, also where we fell short: `WAVE_HORIZON.md`.

**Speed and memory**
- **Ninjas cost 1.5 to 3 times less to draw,** the more the further away. They look the same.
- **The sky and the edge of far land cost about 6 to 9 times less.**
- **New land is made almost twice as fast,** land maps 2.7 times.
- **Our mods hold about a fifth of the memory they held** (about 250 MB before, 55 now).
- **Opening a world:** the long freeze went from 2 seconds to about half a second. Nobody stops the game by walking into view any more.

**The far view**
- Measured beside Voxy on the same land: about 5 to 8 times fewer corners, a third of the card's memory, a twelfth of the disk. Voxy still shows flowers and vines far out.
- **Twice as fine as before,** brown trunks, snow on far trees, frozen lakes, no dark lines on far water.
- **It works in every world now,** and land you have already visited is read from your save.

**The land (new worlds only; old worlds go on exactly as they began)**
- Mountains worn by water, with higher peaks, valleys and a belt of stones under the snow.
- Rivers with wide plains, lakes along them, ragged coasts, real beaches, lakes that freeze in the cold.
- The deep dark lies only under some countries, and its sculk grows in patches.
- A village you walk towards is built before you can see it.

Tests: `LandMakingGameTests` (old worlds the same to the block, ores and sculk, sections, ice) and `theDiskTellsTheSame`.

## 2027-01-01 — Chakra and jutsu, drawn again (= v0.67.0) (branch `claude/project-thread-5to2jb`, PR 71; protocol 81)

From the owner's 198 answers. Brief and as built: `WAVE_CHAKRA_LOOKS.md`.

**How jutsu look**
- **Every jutsu is drawn again.** Solid shapes with an ink line that move like a cartoon and break apart at the end, instead of clouds of bubbles. Small ones stay
  small, middle ones are half as big again, the greatest are two to three times bigger.
- **Fire rolls, lightning branches, water has a body, wind cuts, earth tears out of the ground.** Falling Mountain is now a whole mountain. Kirin looks out of the clouds first.
- **All combined natures too:** ice, wood, lava, storm, scorch, magnet, explosion, dust and the rest.
- **Minecraft's own fire, water and smoke** are drawn to match.
- **Fire, lightning and chakra light up the dark.** `/noirm vfx jutsu_glow 0` turns it off.
- Made to work under shader packs (looked at with Complementary and MakeUp).

**Chakra**
- **Your aura** stands round you only in a fight: flames in your own colour and way, wilder the harder it gets, wildest when you are close to death.
- **Hold N to gather chakra** in the middle of a fight: a calm glow, flames, then it bursts out of you and your jutsu are stronger for 20 seconds. You can't block or dodge
  meanwhile. Do it at a friend's back and it goes into them.
- **Empty chakra can kill you.** Ask twice for a jutsu you can't pay for and it comes out anyway.
- **Water and walls** show a small glow under the foot or hand that holds, with a thin soft line behind. The eyes' lines are softer too.

**Casting**
- **The body shows what is coming:** fire fills the chest, earth lifts both hands. No signs in the air, no names on the screen.
- **Hold the great ones** to pour more chakra in, up to twice as big. A hit while you make seals costs you half of it.
- **Mastery has names and gives clear things:** quicker seals, steadier hands, more chakra, and your own colour on the edges for a master.
- **Two jutsu that meet push against each other.** Water on fire makes steam, wind feeds fire, earth dams water.
- **Other ninjas jump out of the way** of great jutsu. Villagers don't know how.
- **Burned and broken ground stays,** and plants grow back over it.

**New jutsu:** four to six more for each of the five natures, from Running Fire to the wave you ride, Earth Spear, Light Rock (you fly) and the Rasenshuriken. And the hiding of the
second Tsuchikage, that not even a Byakugan sees through. The strongest ones are harder to earn now.

**Screens and keys**
- **The J screen is new:** you stand on a stage and cast whatever you point at, your natures hang in the air round you, and there is a page for training and one for you.
  Every jutsu has its own picture.
- **Sixteen jutsu in reach.** Tap TAB to turn the page, hold it for the wheel with all sixteen.

**Combined natures by skill, not by level:** a jutsu of both parts at two stars, then three small games: feel the rhythm, keep the balance, press the ball. The better you play, the
less you need. Play it perfectly and you get the nature as if you were born with it. Control level 40 is no longer asked for.

**Weapons:** pour your nature into the blade and it shows: lightning runs up it, fire licks along it, wind makes it longer.

**News comes with a real hawk** that lands by you with a real letter you can open, keep or burn.

**Gone for now:** the jutsu workshop (making your own). It comes back later. No jutsu was removed.

**Fixed**
- **The world could freeze for good,** for example on coming out of a trial of the mind, after "prepare this world" had filled the game's memory. Preparing now slows down and
  waits when memory runs short, and the world's light takes its work up again if memory ever runs out.
- The Yin and Yang jutsu could never be learned by anybody, because each asked for another one first.

## 2026-12-31 — The creative inventory opens again (= v0.66.1) (branch `claude/project-thread-5to2jb`; protocol 80)

- **Fixed: the game crashed when you opened your own inventory page in creative mode** (the chest tab). The clothes window beside it looked up its places by the wrong number.
  It was not the weights themselves. In survival it never happened.
- Weights, clothes and armour can be put on, taken off and hidden in both modes again.
- Safe over an existing 0.66.0 world. Senrigan is the same as before.

## 2026-12-31 — Real training (= v0.66.0) (branch `claude/project-thread-5to2jb`, PR 69; protocol 80)

From the owner's 168 answers. Brief and as built: `WAVE_TRAINING.md`.

**Training**
- **Hold `;` for the training wheel** (the Ñ key on a Spanish keyboard). Push-ups, squats, pull-ups, handstands, burpees, a jump rope, stretching and more: hold to go down, let go
  when the ring closes. Easy to do okay, hard to do perfectly. A perfect set ends in a golden twinkle.
- **Lift real kilos.** Stones, bars, rings, hammers, boulders and whole trunks you tear out of the land, and what you lift you can throw. Your strength against the weight decides
  how many times. There is no hard limit.
- **Run, swim, climb.** Breath, laps and courses with flags, four strokes, bare hands up a wall and chakra up a tree.
- **Posts, the wooden man, targets and swinging logs.** Dodge one log, then five, then five blindfolded.
- **For the head:** hand seals, listening, falling leaves, who moved, small shogi against a player who gets better, and eight books.
- **Your fighting style** has its own skill and its own kata.

**Your body**
- **Arms, legs, core and lungs** get tired, sore and strong on their own, and the muscle shows.
- **A third of what you earn comes at once, a third when you eat, a third when you sleep.** 28 new dishes, and you can eat ahead before a long trip.
- **Wear weights** under your clothes. Drop them with `'` and the ground breaks.
- **Walls** at 50, 100, 200 and up fall only to something great. Surviving a fight that nearly killed you gives the big jumps.
- **A training journal** with records, streaks, weekly promises and a daily hundred.

**People and places**
- **Fifteen masters train you for 7 to 30 days,** up to four sessions a day with Might Guy. Or let days pass in one scene.
- **Training grounds** in hidden villages have a hall, an iron yard and a track, and the ninjas there really drill together.
- **Places in the wild:** a waterfall, a field of the strong's stones, a crater where everything weighs more, a forgotten ground.
- **Your crew trains on a plan, your rival trains near you,** children copy you, and somebody waits at a barrel to arm wrestle for money.
- **Training clothes,** and Guy's green suit if you finish with him.

**Gone and changed**
- **The lab machines are gone.** A **dream scroll** lets you fight anybody you fought before under a painted moon, in four places. A **blood paper** shows what you were born with.
- **Calmer kills:** no more impact frames and far less broken ground when something dies.

**Fixed**
- The Rinnegan's little moon comes out whole over peaks and cliffs.

## 2026-12-31 — Clothes and weapons (= v0.65.0) (branch `claude/project-thread-5to2jb`, PR 67; protocol 79)

From the owner's 145 answers. Brief and as built: `WAVE_WARDROBE.md`. The tailor comes later, as they asked.

**Clothes**
- **A clothes window on your inventory** with 15 more places: under, shirt, trousers, hands, legs, feet, cloak, neck, belt, headband, face, back, both hips, pouch. Hide any
  piece, wear a headband five ways, roll sleeves up. Clothes stay on you when you die.
- **285 garments, drawn rough and used,** on the body instead of floating round it. Everything you already owned simply looks new. Capes, coats and wide trousers bend and move.
- **33 pieces with a story:** the dark cloak of the Ash Regent, a crow mantle, comma beads and more, from bosses, the strongest creatures, rare chests, and a master who has
  nothing left to teach you.
- **First clothes and necklaces** when you make a character. **A ninja brings your uniform** when you rise in rank.
- **People read what you wear.** Guards draw at another village's colours, people bow to a Kage's robe and whisper at a rogue's cloak. The enemy's uniform fools them from afar.
- Every village and trade dresses its own way, with rain coats, sleepwear and festival yukatas.

**Weapons**
- **Every weapon is a real 3D thing** at its real size. It hangs on your back or hip and is drawn from there (key: `). The camera steps back for great blades. No more trails.
- **Weight:** new moves and sounds for every kind, great blades that go into the ground, and steel that bites: four to six clean katana hits beat a ninja of your level.
- **Two blades at once,** the sheath as a second weapon, and blades twisted out of a hand.
- **Famous weapons** are redone, with one great move each, one owner each in the world, graves, rivals who come for yours, and the Mist's test. Kiba is two swords.
- **New:** scythe, sai, great fan, war bow, bombs, wire traps, weapon scrolls, coatings, rare guns, chakra gloves, a smith's forge and chakra metal.
- **Rogues lay trip wires** round the place where they wait.
- The five early legendary blades are gone.

**You**
- **Sixteen skills** on a new page: kenjutsu, strength, hand seals, perception and more. Good hands weave seals with one hand and keep the sword in the other.
- **Light blood and cuts are back.**
- **Bare fists hit much softer than steel now.** Chakra gloves help; the training wave will look at it.
- `/noirm kit arsenal` and `/noirm me skill` to try things (cheats). JEI goes round the clothes window.

## 2026-12-30 — v0.64.1: the crash after the creator

- **Fixed:** the game crashed when you closed the ninja card at the end of the character creator, if the land had been found while the card
  was still out (the waking-up scene started twice).
- **Fixed:** NOIRM and Fastload-Reforged could not start together. NOIRM now leaves its own faster world opening out when Fastload is there
  (`mixin/MixinChoice`). Not tried with Fastload itself yet.
- No new packets: works with 0.64.0 worlds and with Senrigan 0.64.0.

## 2026-12-30 — Senrigan: the far view (= v0.64.0, two jars) (branch `claude/project-thread-5to2jb`; protocol 78)

The third Senrigan release, with public ideas from Voxy and our own code. Brief and as built: `WAVE_SENRIGAN_3.md`. Needs a world of the new land, in single-player.

- **You see 16 km,** from the first minute: mountains, forests, lakes, islands. Beyond about 2 km the land turns into ink and watercolour.
- **What you have seen is remembered** as it was: your house, a crater, a village with its lamps lit at night. A village you haven't found is only lights and smoke.
- **The Land of the Mist** stands behind a white wall. Inside it you see about 20 blocks, and hear bells and ships.
- **A living horizon:** far battles that are really there when you go, a pillar of chakra over the greatest arts, signal fires in colours when you are hunted.
- **A message bird** brings the news with a cry and wing beats, and drops a letter. Enter opens it.
- **Your eyes see farther:** the Byakugan and Sharingan sharpen far land and thin its haze.
- **Its own page** (the speed page, "Far view..."): distance, detail, ink, mountains, memory.
- Works beside Embeddium and Oculus, with MakeUp and Complementary. **Distant Horizons** rests by itself in these worlds and draws every other world as before.
- `/senrigan horizon battle|pillar|ashes|hunt|beast|war|attack [blocks]` shows each thing on the horizon (cheats).

## 2026-12-30 — Where you come from (= v0.63.0) (branch `claude/project-thread-5to2jb`; protocol 78)

The additions the owner asked for in the character creator. Brief and as built: `WAVE_ROOTS.md`. New characters only.

- **A family and a house you can visit.** You pick what they do for a living (smiths, healers, farmers, fishers, carpenters, weavers, cooks or scribes). Their
  house stands a short walk from where you wake up, with your old bed in it. If they are gone, the windows are dark. `/noirm home` tells you the way.
- **A childhood friend who becomes your rival.** You say how it was between you. For the first days they are near home to talk and spar. Then they leave, and you meet again as rivals.
- **Six ways to stand and five ways to run,** picked in the new "Moves" part of your look. Looks only.
- **How your chakra moves:** cold, electric, heavy, jagged, smooth or warm, seen round your character while you pick. A small effect each. Rare kinds are only ever born.
- `/noirm friend meet|leave|enough|home` moves the friend's story on by hand (cheats).

## 2026-12-30 — Senrigan: the new land (= v0.62.0, two jars) (branch `claude/project-thread-5to2jb`; protocol 77)

The second of three Senrigan releases, from the owner's 135 answers. As built: `WAVE_SENRIGAN_2.md`.
**Put both jars in `mods`:** `noirm-v0.62.0.jar` and `senrigan-v0.62.0.jar`. Old worlds keep their old land; the new land is for new worlds.

- **A whole new world:** five great lands in shuffled places, eleven small ones, real coasts and straits, four or five mountain ranges, rivers from the spring to the sea, and
  unknown continents beyond a wide ocean. Mountains close about a quarter of your horizon now, not half.
- **31 kinds of country,** each with its own trees, ground, animals and names: giant forest you can run through on the branches, high dunes, tea hills, terraces, maple hills, steam springs, salt flats…
- **Wonders, once per world,** that people in towns and old scrolls talk about. **Thirteen kinds of small places** and **seven kinds of giant caves.** No crystals.
- **Your map before you play:** drawn by hand on the Create World screen. Zoom in, roll another, pick the land you wake up in.
- **Four ways to wake up** to an open view, and **"Prepare this world"** in the pause menu makes the land round you ahead of time.
- **Five new animals** (boar, tanuki, monkey, giant salamander, giant centipede) that eat, rest, sleep, groom and play. Cows, sheep, pigs, chickens, wolves and horses move with more life.
- **Six weathers** you see coming on the horizon. You see less in them, but they don't hurt you.
- **People:** samurai in the Land of Iron, bandits instead of pillagers, someone on watch at old temples, which are built from the stone and wood of their land.
- **Rivers carry your boat.** **Seasons** (off by default: `senrigan-common.toml`, `seasons.on`).
- `/noirm spawn encounter` takes groups of other mods too (`senrigan:samurai`). Crystal veins are gone from the old Earth land.

## 2026-12-30 — Speed, fights that stay above ground, running like a ninja (= v0.61.0) (branch `claude/project-thread-5to2jb`; protocol 76)

The first of three Senrigan releases, from the owner's 135 answers. As built: `WAVE_SENRIGAN_1.md`.

- **Fights stay above ground.** Holes are wide, never deep: 2 blocks, 4 for the strongest blows, however long you fight. Cracks, raised slabs, furrows and flying rubble by kind of jutsu.
- **Scars stay,** in the wild, in villages and in your own builds. Grass covers them after some days. `world.scarsStay = false` brings the old regrowth back.
- **Run like a ninja:** hold sprint for two seconds. Jumps land on the next branch, roof or ledge. Your crew, hounds and toads keep up. Strong ninja cross from Leaf to Sand in 10 to 12 minutes.
- **No more freezes** when a character is born (4 s before) or when something asks for land that isn't made yet (36 places). New land is made in about 30 % less time.
- **A new world opens in 8 s instead of 37** on the test machine: only the nearest land is waited for.
- **Ninja far away are drawn simply** (70 % fewer corners, half the time; never within 24 blocks), nobody is drawn behind walls, chimney smoke is one light column you can see from afar.
- **When a big fight pulls the game under 60 frames,** far detail gives way first, then far sparks, then rubble. Never your jutsu, never the number of ninja.
- **`/noirm speed`:** what is slow right now in plain words, what helps, four levels, and a 30 second test that picks yours.
- Few frames in the background, the five-minute save without a stop, experience in clumps. Each steps back when the mod that does the same is installed, and the title screen says which can go.
- **Fixed:** floating debris round a Rinnegan and the strange visitors of tired eyes hardly ever appeared (they looked for the ground at the bottom of the world).

- **Fixed:** a beaten ninja with a Mangekyō or a Rinnegan of their own kept their own eyes when you raised them as one of your six bodies. They now look
  through yours (`MangekyoNpcs.apply`, `RinneNpcs.apply`). The test `sixWhoFellStandUpWithYourEyes` failed now and then because of it, and now always has one of each.

## 2026-12-30 — Make yourself: the new character creator (= v0.60.0) (branch `claude/project-thread-5to2jb`; protocol 76)

The second half of the creator's rebuild, from the owner's 110 answers. As built: `WAVE_CREATOR_SCREEN.md`.

- **A room, not a menu.** You stand in a dojo with the garden behind you, by day, at sunset or at night. Your clan's crest hangs on the wall. The choices are on
  a sheet of paper, the tools in a lacquer tray.
- **Six steps that tell a life:** World, Birth, Childhood, You, Look, Dream. Or "A quick life": everything on one page.
- **Fate runs on a scroll:** crests race by and stop on yours. The rarer, the bigger the show. Every clan you rolled is kept, and resting on one lays the two side by side.
- **Childhood:** three moments at four, eight and twelve, each with a choice that leaves a small mark for life.
- **Look:** every option is a picture of *you* with it on. Rest on one to try it on. Undo, redo, locks, a die for each section, poses to test it, a code to share it.
- **Eight things to wear in the hair:** pins, ribbon, bandage, bells, sticks, flowers, feather, beads. They sit right on all 45 styles, and ninja and villagers wear them.
- **Your own ninja name,** used over your head, in chat and by the people you meet. **A dream** that gives you a title.
- **A ninja card** flies in at the end: portrait, crest, birth, origin, gifts, stats, how rare you are. It is an item others can look at, and you can save it as a picture.
- **You wake up:** the camera goes round you, comes home, and your eyes open.
- **You start dressed,** in your clan's clothes and your origin's, as real items.
- **Hair grows** and **scissors** cut it. **Height** matters a little: tall arms reach further, short legs are quicker. **Training** shows on your body.
- **Sound:** its own quiet strings (a note in the tray switches them off), a brush, paper, a seal, bells for rare lives.
- **Twelve calm hairstyles** that lie close to the head (the owner: "i dont want them that spiky and extending that long up"): side part, plain short, close crop, short
  sides, to the jaw, round bob, behind the ears, plain long, soft waves, low tail, low bun, two low tails, and four quiet fringes. The creator shows them first; ninja and
  villagers wear them a lot. A test keeps them flat.
- **Fixed: "im just a head moving".** With Oculus (shaders), Rubidium or an older Embeddium, players and ninja had no body (since 0.59.0): those mods draw every model box
  from their own copy and never asked our bending ones (`mixin/ModelPartMixin`).
- **Fixed:** a clan with white hair no longer turns grey with age; your old clan's name no longer stays over your head after you change clan; a new life never starts under a low branch, where you woke up crawling.

## 2026-12-24 — New people: hair, faces and bodies (= v0.59.0) (branch `claude/project-thread-5to2jb`; protocol 75)

The first half of the creator's rebuild, from the owner's 110 answers and five rounds of drawings. As built: `WAVE_CHARACTER.md`.

- **Steve's form, anime on top.** The boxes are Minecraft's; everything on them is new, with ink lines and hard shadows.
- **Hair:** 45 new styles of tapered locks with an outline and a band of shine, instead of the carved blocks. 17 fringes go with any of them; length and
  volume. A look you saved keeps the nearest new style.
- **Faces that live:** calm, long eyes in 13 shapes, 10 noses, 10 mouths, 12 brows, 10 beards, ages, expressions, two eye colours, 6 iris patterns. They blink,
  look where you look, talk, set their teeth when they strike, shout, wince, and close their eyes to meditate.
- **Special eyes** sit in the face: tomoe, Mangekyō, Byakugan with its veins, one Rinnegan or two, Sage Mode.
- **Bodies:** two sliders (thin to wide, soft to strong). Bandages, scars, tattoos and paint redrawn, up to three of each. Nails, earrings, glasses.
- **Elbows, knees and backs bend as one skin,** without cracks; armour too.
- **Ninja and villagers** have the same new look, and differ more: men and women, ages, beards, builds, their clan's traits. The named ones have their own face.
- **Fixed:** children have a child's body, and their hair is on their head.

## 2026-12-24 — The polished Rinnegan, played as a normal player (= v0.58.1) (branch `claude/project-thread-5to2jb`; protocol 74)

0.58.0 played in survival over the Hidden Leaf, every path and both eyes. What felt wrong there and is fixed:

- **The screen could turn black** after calling Utsuro in third person, or with a star in the sky. (Vanilla remembers the last blending of a shader
  and trusts it: `client/FreshScreen` puts that memory back before the hud is drawn.)
- **The view steps back** for the great powers, and nobody's hair fills the camera any more. Your own beasts go thin when they stand between you and it.
- **The hud is quieter:** Utsuro's rest shows on the bar, "Marks 0/8" only shows when you hold a marked kunai, no advancement cards over the opening
  scene, no label runs off the screen. People wait with their questions until you stand still.
- **The beast wheel and the other rings** answer when you let go of the mouse. The six look straight at you in theirs.
- **Your shadows stand at your sides,** not behind you. The smoke of a star is softer, and far hills go dark with the sky.
- **Two Rinnegan eyes no longer turn into a Mangekyō,** and that awakening doesn't write two titles over each other.
- **Breaking a village:** a hole through its heart counts double.

## 2026-12-24 — The Rinnegan, polished (= v0.58.0) (branch `claude/project-thread-5to2jb`; protocol 73)

One release from the owner's 97 answers after judging 0.57. Brief and as built: `WAVE_RINNEGAN_2.md`.

- **You fly.** With the rings open, F lifts you off the ground: the hotbar becomes the paths, the two mouse buttons their two powers. The Warriors' arms
  fold into jets.
- **Mastery counts.** Five rings on every path, learned from whoever falls to it: a zombie gives nearly nothing, a legend a lot.
- **A screen of its own (P):** choose which beaten ninja stand up and on which path, a guide to every key, the beasts, your deeds.
- **The great push** tears roofs and trees off the ground while it gathers, goes quiet for one second, and leaves dead land with a name on the map. People
  look up, cry out and run. Two pushes that meet lean on each other.
- **The six** are ash-grey, in long coats, with black rods through them. **The beasts** are as high as houses with a second skill each. **Utsuro** is a
  starved wooden colossus that claws its way out and walks. **The shadows** are you in black and white, and take orders.
- **The Hungry** have ghost jaws and light under the skin; **the People** show pictures of a past and let you keep a soul as a lamp; **the Judged** ask
  "Guilty?" and you answer; a warm bell can stay at your home.
- **A moon can stay in the sky,** with a garden on it that you can go to. A star that meets a moon breaks it. **Star metal** lies in the craters: swords,
  tools and an armour.
- **The world answers:** village leaders come down to talk, beaten villages pay, hunters, revenge, an eye thief at night, challengers with a letter, Madara
  once at a dark noon, Nagato who talks first, the stranger's one question, the Sage who comes back, a shrine, children who play you.
- **Sound:** a new push, bell and opening, two drums and one low voice.
- **Settings:** `eyes.rinnegan` (normal, one, off), `eyes.rinneganVisitors`.
- **Fixed:** the game stuttered when a star, a moon or Utsuro was out; a whole village that ran was slow; villages didn't notice you on a dirt road; passing
  ninja picked fights with people who were only talking.

## 2026-12-24 — The Rinnegan, played as a normal player (= v0.57.1) (branch `claude/project-thread-5to2jb`; protocol stays 72)

Every power played again in survival, in the streets of the Hidden Leaf. What went wrong there and is fixed:

- **The great push could kill you:** when the fifteen seconds were over you fell into your own crater. Now you float down, and nobody with both rings open is
  hurt by a fall.
- **The path of the People** draws them to your hand from 16 blocks, and nobody slips out of it any more.
- **Aiming forgives a little** for the pull, the People and trading places: near them is enough.
- **Waking everybody who fell asks first:** it takes all your chakra, so it needs a second tap.
- **Snow that fell on a moon** (or what somebody built on it) stayed in the sky when the moon came down. It comes down with it now. A test that failed by
  chance on the build server showed it.
- Only the fallen you look at shows a name (a dozen at once was a smear); when your chakra runs out you are told that the rings close; a door to a
  world you haven't been to says so.

## 2026-12-24 — The Rinnegan (= v0.57.0) (branch `claude/project-thread-5to2jb`; protocol 72)

One release for one pair of eyes, from the owner's 71 answers. Brief, paths and rules: `WAVE_RINNEGAN.md`.

- **The awakening:** five nights of ink dreams (five of the twelve pictures are about your own life, in red), signs by day (rings in water, wrong eyes
  in your reflection, animals that stare), then the world stops, you rise, and the rings form. In a fight you come down with a push. One eye alone is a
  gift from the Sage. One key turns between Sharingan, Mangekyō and Rinnegan, and nothing is lost.
- **The path of the gods:** push and pull; fifteen seconds for a push as wide as a village, and its crater stays; a moon that hangs as long as your
  chakra holds it.
- **The Warriors** (four arms with a mind each, volleys, a beam through hills), **the Beasts** (eight animals to ride, send and see through), **the
  Hungry** (eat jutsu, overflow, give it back), **the People** (read a mind, draw out a soul), **the Judged** (a bronze bell that judges, and a warm one
  that heals), **the Outer path** (black rods, six you have beaten standing up with your eyes, the dead of a whole village, and Utsuro, the Hollow).
- **Your own powers:** falling stars, one to three; unseen shadows that take the last blow for you; with one eye, trading places and doors to other worlds.
- **Who else has them:** a tiny part of the strongest ninja, Madara, Nagato in front of his wheel of black rods, a stranger with six bodies, the Ash
  Regent (one eye), rarely one of your crew. Beaten, they give up their eyes or stay and teach.
- **The world knows them:** ninja freeze for a second, then run, fight or comment; some villages shut the great gate, in others people kneel.
- **The Eyes screen has a page for the wheel,** and the handbook a chapter. Thin trails of light behind open eyes, for the Sharingan too.
- **Settings:** `eyes.rinneganNinja`, `eyes.rinneganStranger`, `eyes.villagesShutGates`, `world.greatScarsHeal`.
- **Fixed on the way:** named ninja lost their own look when a world was loaded again; the toads' heads sat wrong; six chronicle news had no title. Two older tests that failed
  by chance (black flames relit by a neighbour, a foe that died too early) hold now.

## 2026-12-23 — Both eyes: everything except the Rinnegan (= v0.56.0) (branch `claude/project-thread-5to2jb`; protocol 71)

The owner's 107 answers, in one release. Brief, numbers and rules: `WAVE_BOTH_EYES.md`.

- **The giant has a new body of its own, Kagemori:** ink and flame, it grows bone by bone and plate by plate, breathes, sways and walks, and you are
  seen whole inside it. Two new forms: the whole body with legs, and the winged colossus that flies. Crouching no longer shrinks it.
- **A great boss:** Kuon, the Ash Regent, with a field of ash, a war fan, falling stars and a pale colossus. He can walk with you afterwards.
- **The gaze:** hold the eye key on somebody's face for suggestions, held minds, stepping into another body; at three tomoe you see seconds ahead. A
  duel of eyes, dreams you can break, a new skill tree drawn as one iris.
- **Mangekyō:** a scene when it opens, one black fire that never goes out and learns shapes, the three powers of our own redone, slowed time with the wheel.
- **Izanagi and Izanami,** learned at the stone in the hall under the Naka shrine, which changes as your eyes evolve.
- **Uchiha life:** a clan quarter, police and a jail, the war fan, love and hate with a candle, and a night that may come from day 60. Itachi, Shisui, Obito
  and Kakashi teach in their own ways.
- **Byakugan rebuilt:** bodies with chakra inside, the dark focused view, leaving your body, a strip for what is behind you.
- **Gentle Fist rebuilt:** 24 points in four gates, Rotation, 64 Palms in rhythm, Protective Palms, Twin Lions, five Gentle Gates.
- **Hyūga life:** two houses, the seal, orders, a dojo, a stolen child, hunters who want your eyes.
- **Blood of two clans:** the Sun's Eye (Uzumaki and Hyūga) and the White Wheel (Uchiha and Hyūga).
- **Beasts:** hold one, climb on its head and fight with it. Once per world a masked man does the same to a village.
- **Handbook:** four chapters on the eyes and the two clans. **Settings:** `eyes.uchihaMassacre`, `eyes.kotoamatsukamiOnPlayers`; `eyes.susanooBreaks` is
  now `whole` (the giants with legs break what they walk through; it grows back).
- **Fixed on the way:** a collapse no longer happens before Izanagi can undo the death; 24 news lines without a title; dark red text nobody could read.

## 2026-12-23 — The Mangekyō and Susanoo (= v0.55.0) (branch `claude/project-thread-5to2jb`; protocol 70)

The first of three releases that finish the owner's eyes. Brief and rules: `WAVE_MANGEKYO.md`.

- **Susanoo is a real giant now:** it grows bone by bone from ribs to skeleton to armoured warrior, in your colour, round you.
  In the fight stance your attacks are its fists and its weapon; seven weapons by eye pattern (Totsuka and Yata Mirror, the bow, Kamui
  shuriken…). It fits the room it stands in, has a strength bar, and can be worn close as armour.
- **Two Susanoo that strike each other lock weapons:** press attack in rhythm to win.
- **The Mangekyō key** (left of the 1): tap to open or shut, hold for a wheel with every power. No jutsu slots needed.
- **24 patterns** (ten from canon, with their own powers) and **six new powers:** Kagutsuchi, Ōhirume, Shin's telekinesis, and
  three of our own: Yatagarasu, Tokoyo and Yasakani. Amaterasu is a real black fire on bodies and ground.
- **Strain shows:** the skin darkens round the eyes, veins, a dark tear, then blindness. The Eternal Mangekyō takes any donor
  and keeps the donor's powers.
- **Blind is not beaten:** hold still and what moves makes ripples in the dark; it gets better with practice.
- **Your crew** open a Mangekyō by the same losses you do, wear it out, and can be given eyes.
- **Itachi, Shisui, Obito, Madara, Izuna and Fugaku** walk the world, once each, as legends of the bingo book with their own
  eyes and faces. Ninjas pick the right eye power for the moment, raise Susanoo, and know how to fight one.
- **The colour seal** (an ink sac and four dyes) recolours a Susanoo; an empty sealing scroll swallows black fire.
- **13 new sounds,** an eye volume (Eyes screen, `/noirm vfx eye_volume`), and a Handbook page for all of it.
- **Fixed:** a sickly body lost health every second, which jolted the whole screen red; it now eats into healing instead.

## 2026-12-23 — The Sharingan awakens: moments, the tomoe tree, copying and insight (= v0.54.0) (branch `claude/project-thread-5to2jb`; protocol 69)

The first of the owner's Sharingan answers after Kamui. Brief and rules: `WAVE_SHARINGAN.md`.

- **The awakening:** as the pressure builds, the world slips out of focus with your heartbeat. When the eyes open, the
  view cuts to your face: everything grey, eyes shut, then red. A card shows the eye key until you press it.
- **A fifth way to awaken,** the kind one: taking blows for a crew mate in trouble. Implanted Uchiha blood can awaken too.
- **Tomoe 2 and 3 need a moment,** not only XP: a loss, a payback, a last stand, five answers untouched, a shield, or
  beating open eyes. Each new tomoe throws your timing off for two minutes.
- **The tomoe tree:** Insight, Hypnosis and Body, with points from tomoe and from fights.
- **What open eyes read:** the jutsu in a caster's hand seals, everyone's chakra as flames in their own colour (through
  walls up close), who is hidden, disguised or in a genjutsu, and words from far lips.
- **Copying by the canon:** without the nature a jutsu is only seen, and becomes yours when you gain it. Clan secrets take
  5 watches, kekkei genkai 12. A **ledger** keeps everything your eyes have seen, with titles.
- **Mirror strike:** after a perfect parry with 2 tomoe, your next attack is their own move.
- **The Eyes screen:** sneak + the eye key. `/noirm eyes tree`, `ledger`, `moment`, `awaken`, `shock`; `/noirm vfx eyes`.
- **Fixed:** the lines of an impact frame always burst from the middle of the screen; now from where the blow landed.
- **A walk through the whole mod, fixing what looked wrong** (owner, 2026-12-23):
  - **People:** children's hair and eyes no longer float over their heads; village merchants wear villagers' clothes, not
    the generic set; Garou, Silver Fang, Suiryu and Shibi look like themselves.
  - **Screens:** the fight display's text is solid with a dark edge; long names shrink before they are cut; jutsu slots show
    the jutsu's own name; the four jutsu tabs are one size; the hound faces you; parchment has no seams.
  - **Lab machines:** the press's band, the radar's dots and the DNA helix were invisible (drawn facing away); the press's dial
    sits over the crosshair, where the chat can't hide it.
  - **Items and blocks:** the hound pill and the ninken contract were plain white; four lab machines dropped nothing when mined.
  - **Rules:** a crew mate you dismiss no longer turns on you; speech bubbles no longer fill the server log with errors.
- **Tests:** a test server crash that came and went (two helpers scheduled a step from inside a step; the checker now
  catches that), a closing crater under the Deep Forest test, gravel falling into the Water Stream ultimate's,
  and tests that started before the ground round them was awake.

## 2026-12-23 — Silent Killing, Zabuza's style (= v0.53.0) (branch `claude/project-thread-5to2jb`; protocol 68)

The fourth of the five new styles, in place of the old Shadow. Brief and rules: `WAVE_SILENT_KILLING.md`.

- **Never where they swing:** three positions (Veil, Fade, and Behind, which is simply standing behind someone), 13 moves,
  x1.5 damage from behind, and a **Shadow** bar that fills with blows they didn't see coming.
- **Substitution Strike:** the style's vanish leaves a water clone, and you come out behind them already striking.
- **Hidden Mist:** hold sneak + guard for a second. Enemies inside lose you, lock-on, names and all; ninjas hunt by sound,
  mobs forget you. Steps, blows and guards make ripples; standing still doesn't. The Byakugan sees through it.
- **Quiet End:** heavy from behind on someone who hasn't noticed you, or a drop from above. **The Eight Points** at full heat.
- **Zabuza** teaches it, by a fire in the Mist isles or a swamp (`/noirm master camp` pitches it in front of you). His test:
  last three exchanges with him in his mist, answering each one. A Mist swordsman teaches all but the Eight Points.
- Old Shadow, Viper and Iai became Silent Killing; saves carry over. Style scrolls teach it now.
- **Fixed:** a crater closing back up could bury whoever stood in it; it waits until they step out. Two tests that failed now and
  then (480 repeats clean).

## 2026-12-23 — The shared fight core, and the old styles retired (= v0.52.0) (branch `claude/project-thread-5to2jb`; protocol 67)

The part of the combat redesign every style shares, which parts 1 to 3 had left out. Brief and rules: `WAVE_FIGHT_CORE.md`.

- **Duels:** strikes that meet clash and throw you both back; sneak + dodge vanishes behind the attacker (3 dots by the
  heat bar); dodge after a launch chases; dodge after a landed blow spends chakra to go on; fighters are pushed apart
  instead of trading blows forever; whoever wins an exchange starts the next one faster.
- **Rhythm:** each style has a beat, with a soft drum. **Heat** (0 to 5) fills as you fight well.
- **Finishers:** break someone's posture and press heavy for your style's paired scene, seen from the side.
  **Ultimates** at full heat (hold the middle mouse button): Water Stream, Garou and Void Fist.
- **The anime director:** glints, afterimages, slide marks, clash rings, hit-stop by weight. `/noirm feel director`, `drum`
  and `camera` change it; `/noirm duel` shows your state, and with cheats sets up each moment to look at.
- **Fourteen old styles retired** into the new ones; saves carry over. Strong Fist and Shadow stand in for the last two.
  Ninjas of class C and up now use Water Stream, Garou and Void Fist.
- **Fixed:** Water Stream's still legs and faint palm trail; the last blood left (bleeding cuts sprayed red); the strip missing from the Kamui vortex.

## 2026-12-22 — Combat redesign, parts 2 and 3: Water Stream, and Void Fist as an early version (= v0.51.0) (PR 51, branch `claude/project-thread-c2oyl7`; protocol unchanged, 66)

Two more of the five new styles, released on the owner's word. **Nobody has played them in game yet:** they were checked
by 1068 game tests on CI and fresh reviewers, not in the client, so expect tuning after the first playtest. The details
of each are in the two entries below.

- **Water Stream Rock Smashing Fist** (Silver Fang's style, `/noirm master spawn noirm:silver_fang`): every parry is a
  Redirect that carries the attacker past you into Eddy and fills a Flow bar; palm flurries (Flowing Palms, Rock
  Smash), Stone in the Stream, arrows turned back, and the Rock Smashing Fist ultimate, taught as three lessons. The
  owner accepted it at review round 19 (systems 8.0, visuals 7.6, canon 8.2, code 7.8).
- **Suiryu's Void Fist, early** (`/noirm master spawn noirm:suiryu`): four positions (Loose, Coil, Root, Spin), 29
  moves, Torque wound by every landed move and let go by a finisher with a full bar, the stomp and the twisting rising
  punch, the spinning air barrage, and three lessons: Hard Point, Legs Only and Earth Splitter. **Early version:** the
  owner chose to ship it before it passed his 7.9 bar (last review 5.9 / 6.2 / 6.6 / 5.6; the round 3 fixes are not
  reviewed yet), and its description says so in game.
- New engine hooks for any style (counter override, deck pick filter, guard glance and more) and stricter animation
  checks (`check_moves.py`: flow styles read from the data, moves that start or end turned, crouched keys that sink the
  feet).

## 2026-12-20 — Combat redesign part 3: Suiryu's Void Fist (PR 51, branch `claude/project-thread-c2oyl7`; protocol unchanged, 66)

The third of the five new styles (the owner moved on from Water Stream at review round 19; design: `COMBAT_DESIGN.md`
"Suiryu's Void Fist").

- **The style:** four positions (Loose, Coil, Root, Spin), 24 moves and their animations: twisting crosses and
  corkscrews, the stomp and the twisting rising punch after it, spinning kicks, a four-kick air barrage
  (`kick_barrage` in the generator), Legs Only kicks, a darting kick and a flying knee.
- **Torque:** a bar wound by landed blows and lost to blows taken; a finisher lets it all go, up to 1.6x.
- **Suiryu** (`masters/suiryu.json`): grants the style, then teaches Hard Point, Legs Only and Earth Splitter.
- Tests: `VoidFistGameTests` (the data, Torque, its release and bleed, Hard Point, the lessons, a real air barrage).
- Review round 1 (4.6 / 4.9 / 6.2 / 5.6) fixes: Suiryu's perks registered so the lessons can be learned (and a test
  that every master's perk lessons are real); the Hard Point drill counts before the lesson; spinning kicks land
  facing the target with a real hop; Earth Splitter rebuilt as knee, stomp, rising twist; the whole-body twist; the
  ground cracks on the stomps; Torque winds once per move and is shaken once per blow, releases only from a full bar
  and pays on contact, empties when you leave the style; Legs Only winds Torque instead of adding damage, and its
  kicks can't be picked into a deck; the barrage and Void Tempest toned down. `check_moves.py` now reads the flow
  styles from the data and fails a move that starts or ends turned off square (it fixed Garou's Mirror Step too).
- Review round 2 (5.4 / 4.3 / 6.3 / 5.6) fixes: the twists turn the right way (body with the shoulders, the arm
  countering so the fist meets the target) in Void Spiral, Earth Splitter and every `whole_body` move; the hop comes
  just before the first kick; the barrage alternates front kicks and spinning back kicks, half a turn a beat, keys a
  quarter turn apart; Rising Dragon rises and twists, and hits harder straight after a landed Stomp; the stomp's quake
  rocks those standing near; Legs Only holds back (softer kicks that wear the guard down) and a player's own deck
  picks win; Hard Point hardens the guard only for a second after a parry, and only real opponents count; Coil and
  Spin stances with their own shape; `check_moves.py` fails a crouched key turned past where the feet stay planted.
- Review round 3 (5.9 / 6.2 / 6.6 / 5.6) fixes: the Stomp link no longer always on (a timer that started at the
  minimum); Legs Only turns every punch into a kick (five new kicks, the counter through a new
  `FlowHooks.counterOverride`) and only holds back; the twisting punches aimed on the target (`aim`); the barrage held
  on each kick, hopping off a push-off with only a little animation height and landing when he does; the Rising Dragon
  and Dragon Twist rise off the planted right foot with the fist at the chin; the quake spares the target, allies and
  dodgers; Corkscrew's forearm roll, Corkscrew Kick's hips, Void Spiral's bigger wind-up, Hard Return's raised forearm.

## 2026-12-17 — Combat redesign part 2: Water Stream Rock Smashing Fist (PR 51, branch `claude/project-thread-c2oyl7`; protocol unchanged, 66)

The second of the five new styles, in the owner's order (design: `COMBAT_DESIGN.md` "Water Stream").

- **The style:** four positions (Still Water, Stream, Torrent, Eddy), 21 moves and their animations from
  `gen_flow_styles.py`: palm flurries that alternate hands, a calm upright stance, palm trails in pale blue.
- **The Redirect:** a counter-stance guard; every parry carries the attacker on past you, turns you into Eddy and
  answers with the Redirect Palm. A perfect one costs them posture and turns them. Still Water widens the window.
- **Flow:** a bar filled by Redirects, turned projectiles and standing calm; full, it glows silver.
- **Many palms and pull:** moves can land several palms (each a hit) and draw the target in (`palms`, `pull` in a
  move's flow block; new engine hooks for any style: parry bonus, perfect window, on-parried, slips-off, finisher
  override, on-move-start, every-tick). The HUD bar's colours and labels now come from the style's resource.
- **Silver Fang** (`masters/silver_fang.json`): grants the style after a spar, then teaches Stone in the Stream,
  Rock Smash and the Rock Smashing Fist (perks) through drills and spars.
- **Projectiles:** a guard raised in time turns arrows and kunai back; a later one glances them aside.
- **Garou leftovers from the last review:** Eat It needs a fresh press of sneak (held sneak from a third-slot move
  doesn't count), Monster Mode's size follows the real speed modifier, a flurry teaches him once, the Mimic cache is
  keyed by value, hero leaders glow gold (a scoreboard team, removed when they're gone), the Mirror moves' names, the
  claw trail's fallback direction.
- **Review round 1 fixes** (first scores 6.5 / 7.2 / 7.8 / 6.9): a many-palm move is one blow outside the fight (weapon
  bonus shared over the palms; wear, enchantments, training and Garou's Hunger on the first palm); the ultimate's last
  palm now comes after the engine's knockback (a new `afterHit` hook), breaks any guard (`breaksGuard`), respects
  knockback resistance, slams into walls, holds a 5-tick hitstop and lands as a two-handed drive; Rock Smash's last
  palm lands heavier too; palm flurries chamber between palms; Still Water and Stream idle with circling hands; the
  Redirect leaves the attacker beside you so the counter lands; Stone in the Stream is a slip (no parry, no counter,
  +10 Flow), not a free parry; Flow only fills standing still in a live fight; only arrows, tridents and thrown
  weapons turn back (no Flow from an ownerless one); Garou can't copy Rock Smash or the ultimate;
  `/noirm flow water <0-100>` (cheats).
- **Review round 2 fixes** (scores 6.6 / 7.3 / 8.2 / 7.4): the ultimate's target hangs through the hitstop, then
  flies and slams into any wall it meets in flight (not only one right behind); its last palm waits a gather
  (`last_gather`); the flood builds (deeper lunge, rising pitch, quieter later palms); palms after the first can't be
  parried; a fast swing no longer skips palms (the sweep catches up); a flood counts on the first palm that touches
  each target; Eat It respects a guard breaker and Garou can't copy or eat the Stone, Rock Smash or the ultimate; the
  Stone lands no hit; Still Water's calm only fills within 3 s of a blow against a real opponent nearby; a turned
  trident keeps its thrower; Rock Smash stays a Torrent Palm while the ultimate is ready; Silver Fang's last drill is
  15 perfect Redirects. `check_moves.py` now fails a strike pose held under a tick and a palm with no snap key.
- **Review round 3 fixes** (scores 7.2 / 7.5 / 8.1 / 7.3): the ultimate carries everyone its last palm strikes; a
  flood's mastery, last palm and Hunger all go through first contact (`CombatState.firstContact`, `onLastPalm`); Still
  Water's stillness is read from position (a walking player's motion looks still on the server); a flood that touches
  no one gives its Flow back; the Stone rests 3 s after a slip; later palms don't make the victim cry out (their hurt
  sound) or stack juggles; the last palm of a flood deals 2.5 palms; the Rock Smashing Fist opens with Bang's circle of
  the hands and a held breath; leftover inline class names cleaned.
- **Review round 4 fixes** (scores 7.2 / 7.4 / 7.6 / 7.5): the Stone takes any light blow (another style's jab, a
  weapon's) and, once a flood's first palm slides off, the whole flood pours past; a parried flood keeps its cost; a
  perfect Redirect's turn holds 12 ticks against an NPC's fight goal (`CombatSystem.turnAway`); a late guard in Still
  Water glances a blow (70% reaches the guard, +3 Flow); the Redirect Palm sends back the force it turned (0.75–1.75×);
  Water Stream NPCs take the calm between blows too (a struck fighter now gets its fight state); later palms land
  quiet by silencing the target for that one hurt (no more matching sound names); open-hand circling palms replace the
  punches, hooks, elbows and leg sweeps; the ultimate's circle runs 20 ticks; Torrent and Eddy idle with circling
  hands; water spray on palms and turns. `check_gametests.py` follows parentheses (catches two schedules on one line)
  and fails a bus listener left registered or a sound listener that doesn't check where the sound was;
  `gtsummary.py` prints javac errors when a run never compiled.
- **Review round 5 fixes** (scores 7.6 / 8.0 / 8.0 / 7.8): later palms are muted by where the cry plays (players too,
  `CombatSystem.quietly`), and your own client cries at most every 8 ticks (`client/HurtCryThrottle`); a slid flood is
  that throw only (`CombatState.moveSerial`), and a flood first reaching you on a later palm meets the Stone; Water
  Stream NPCs hold for the calm only after a blow taken, between strings, for at most 2.5 s; the turned force is the
  whole blow (`CombatSystem.blowForce`) and lasts the whole Redirect Palm; the glance's Flow comes once per blow; a
  turned NPC's timers keep running; quick palms close their circle in the follow-through and Waterfall is a falling
  double palm. Tests: a player victim's quiet palm, the next flood after a slip, a real perfect parry, a heavier blow
  sent back heavier; test listeners go through `TestKit.listen` (off at the timeout), which `check_gametests.py` enforces.
- **Review round 6 fixes** (scores 7.8 / 8.1 / 8.2 / 7.6): a quiet palm mutes only the victim's hurt cry
  (`combat/QuietPalms`, reading the victim's own hurt sound), so the blow's sound and a death still play; your own cry
  is throttled in the client's sound engine (`PlaySoundEvent`, reset on a new world, and a dropped cry counts as the
  last one); a slid flood is kept with its thrower (`CombatState.markSlid`), so a second attacker can't undo it; the
  turned force goes to the one Redirect Palm thrown within 1.5 s of the turn (`TURNED_TICKS` 30); the turned blow's
  force counts its thrower's flow multipliers, a vanilla mob's swing counts its attack damage, and a parried
  projectile counts none; a move's serial is counted before the style hooks run. `TestKit.listen` hears only events
  still going ahead and takes itself off even after an instant failure; `check_gametests.py` fails a dropped
  `listen` result. Tests: a flood sent back heavier than a jab in wide lanes, the glance from a whole flood, a killing
  palm still heard and the blow's own sound kept, a flood reaching the Stone on a later palm, the turned force's
  window and one answer.
- **Review round 7 fixes** (scores 7.6 / 7.6 / 8.1 / 7.8): a parried shot (snowball, fireball, jutsu) is no longer a
  Redirect for any style: its shooter isn't staggered, posture-hit, turned or answered from out of reach, and Water
  Stream takes a shot's +10 Flow (`CombatSystem.onShotParried`, `FlowHooks.onShotParried`; the static shot flag is
  gone); a turned blow never makes the Redirect Palm weaker than nothing turned (`TURNED_FORCE_MIN` 1), and a second
  Redirect during an answer doesn't leak into it; every flood palm leaves fading ghost hands (`FlowHooks.onPalm`);
  your own cry plays at most once per 8 ticks from the last one heard, with no world kept in memory; arrows and
  thrown weapons move to `combat/WaterStreamProjectiles`; a ninja lays the Stone only against a jab already winding
  up, and throws the plain palm otherwise (`WaterStreamStyle.ninjaPress`). Tests: a parried snowball is no Redirect;
  a ninja's Stone waits for a jab. `TURNED_FORCE_REF` is now a plain jab's 3 (it was 4, so a jab and a flood both came
  back at exactly 1x); the heavier-blow test reads the force each Redirect Palm carries, not health lost. The outpost
  loot test counts only the containers the outpost built (a wide scan had counted a neighbour's dungeon chest).
- **Review round 8 fixes** (scores 7.6 / 7.5 / 8.0 / 7.5): the turned force now really reaches the Redirect Palm (the
  counter has no flow block, so the style never saw it start and every answer came back at 1x; the move-start hook now
  runs for every move, `FlowSystem.onStart`, and a parried blow's force is kept before the parry staggers its thrower,
  `CombatState.parriedBlow`); only a blow in reach is a Redirect (melee damage straight from the attacker within
  `BLOW_REACH` 3.5 blocks plus both half widths, `CombatSystem.blowInReach`), so a direct jutsu from afar is a shot:
  +10 Flow, no stagger or answer; a shot gives Flow at most once a second (`SHOT_FLOW_TICKS` 20) and only from a
  shooter worth mastering; a vanilla mob's own swing meets the Stone and the late-guard glance (a swing of
  `OWN_MELEE_LIGHT` 6 or less is light); a weapon's edge counts less in the turned force (scaled by
  3 / (3 + the weapon's damage), `WaterStreamStyle.turnedForceOf`), so a sword no longer maxes the answer; a turned
  vanilla mob's own walking and looking pause for the turn (`CombatSystem.holdTurned`); the flood's ghost hands are
  drawn as a forearm streak, a palm and four fingers instead of two dots; the quick palms' follow-through (the circle
  closing, the redirect flowing back) is posed before a chained move cuts in (`gen_flow_styles.follow_by_cancel`,
  checked by `check_moves.py`). Tests split into `WaterStreamGameTests`, `WaterStreamDefenseGameTests` and the shared
  `WaterStreamKit`; `check_gametests.py` now fails a game-test file over 1,000 lines. New tests: a sword doesn't max the
  turn, a fighting ninja never lays the Stone at air, a mob's blow meets the Stone and the glance, a distant jutsu is
  no Redirect, a turned mob stays turned; the real perfect Redirect now checks the force it carries.
- **Review round 9 fixes** (scores 7.6 / 7.5 / 8.0 / 7.6): a weapon's edge sends back only 15% of itself
  (`TURNED_EDGE_SHARE`), the blow's own shape whole, so a sword's jab comes back as a jab and never weaker; the sword
  test waits a tick for the held sword to reach its attack damage (CI read it bare). A turned mob's move and look
  goals are held off every tick of the turn (vanilla gives them back every 5 ticks). Techniques that borrow their
  caster's melee damage (tail lash, summons' strikes, the Toad's and Snake's area blows, blade pierces) are shots, not
  blows (`CombatSystem.techniqueHurt` / `asTechnique`), and the new `tools/dev/check_melee_sources.py` (CI) makes every
  melee damage source say which it is. One pay rule for the lesser turns (`WaterStreamStyle.lesserTurnPays`): a
  parried shot, an arrow sent back (and its drill count) and the glance pay once a second between them, only from
  someone worth mastering, so a multishot volley or a snowman's snowballs farm nothing. A bystander's swing no longer
  makes combat state unless the target can slip it; the Stone reads a mob's bare arm, not its sword. Animation: a
  squeezed follow-through now lands on the chain cut (two ticks for a quick jab, `check_moves.py` fails under 1.5),
  the Stone's laid palm is held through its recovery with a faint ripple at the feet while it holds, the redirect
  deflects in an arc (catch wide, sweep across, palm through), the flood's palms draw back round the outside, and the
  ghost fingers are spread so they read as a hand. New tests: the lesser turns pay once a beat, a technique in reach
  is a shot, and the fighting ninja really pressed for the Stone (`WaterStreamStyle.stonesWithheld`).
- **Review round 10 fixes** (scores 7.6 / 7.6 / 8.0 / 7.7): the tap lock, a guard tapped and raised again straight
  after has no parry window, only Still Water's glance (`WaterStreamStyle.tapLocked`), so flickering the guard no
  longer turns every blow; the Stone lasts half a second, as long as its pose, and any other move, a guard or a dodge
  lifts it; a mob's swing only makes combat state while a Stone is actually laid (`FlowHooks.slipReady`); a ninja's
  withheld Stone is counted once per press, not per tick; a sword's added edge is tested against the bare jab, not a
  fixed number. Visuals: the ghost hands sit evenly round the real palm and turn each beat, with smaller, separate
  fingers, and the redirect's sweep across takes a tick and a half. `check_melee_sources.py` also reads no-aggro mob
  attacks and every place a melee damage type is built. New `WaterStreamGuardGameTests`: the tap lock, the glance pays
  once a beat, the Stone lifted by a move, a guard or time, a golem's arm goes through the Stone while a sword zombie
  slips, and a mob hitting anyone else gets no fight state.
- **Review round 11 fixes** (scores 7.4 / 7.3 / 7.8 / 7.5): the tap lock rebuilt on the guard itself
  (`CombatState.guardDownTick`, `lastGuardMet`): a guard raised within 10 ticks of dropping one that met no blow
  (parried, blocked or turned) has no parry window, however long it was up, so a slow up-down rhythm doesn't get past
  it and nothing is forgotten between fights; the engine asks `FlowHooks.parryAllowed` instead of a -1000 parry bonus.
  The Stone is no hit of the string, can't be laid behind a guard, and arrows no longer count for Silver Fang's
  Redirect drill. A turned jab comes back as a jab, bare or bladed (`TURNED_LIGHT_MAX` 1.25: a sword's own moveset
  swings harder, but its light is still light). Visuals: Bang's own guard (`guard_water_stream`, played by `HumanoidAnimator` for any stance with a
  `guard_<style>` file), Whirlpool Palm as a flat two-handed sweep, a slower Redirect Palm (5-tick wind-up, the catch,
  the carry, then the throw), Still Water's wide, slow idle circles, ghost hands half a block round the palm with
  fingers you can see, and fewer particles each. Code: `WaterStreamVfx` and `WaterStreamLaunch` split out of
  `WaterStreamStyle` (now under 900 lines). New tests: the tap lock across rhythms, a blocked blow counts as met, the
  Stone is no hit of the string; the fighting-ninja test watches its held-back press directly (the test-only
  `stonesWithheld` count is gone).
- **Review round 12 fixes** (scores 7.6 / 7.6 / 8.0 / 7.7): the tap lock is fair and longer (16 ticks): a dodge, a
  wind-up or a stagger between guards forgets the drop, a guard pressed again while up keeps its window, a locked guard
  inside its old window gives a tell (a dull knock, a grey puff), and arrows obey it too. A flood of palms turns as
  heavy; only a single light blow is held to 1.25× (`FlowHooks.turnsLight`, asked at the parry, so the engine no longer
  calls Water Stream directly). Visuals: no backward elbows anywhere (`motion.py` clamps arm bends and `check_moves.py`
  now fails on one), a guard turned further side-on and lower with both hands circling, Whirlpool Palm a real circle,
  the Redirect Palm's sweep given its own key, Still Water's idle the widest of all. Code: the launch list lives in its
  own fight state (`WaterStreamLaunch.Flight`), one public `launchCount`, the animator clears a stale guard, the
  heavy-margin and husk tests tightened, and new tests for a dodge or a blow between guards and a locked guard against
  an arrow.
- **Review round 13 fixes** (scores 7.6 / 7.7 / 8.3 / 8.0): only a dodge, a stagger or a blow that reaches someone
  forgets a dropped guard (a whiffed palm or the Stone no longer buys a fresh parry window); a glanced arrow counts as
  met; Water Stream NPCs raise the guard half a window before the blow lands and sway when it would come up locked; the
  locked-guard tell once per blow, and for shots. Visuals: `check_moves.py` samples the curve the client plays and
  fails on any backward elbow between keys (it found them in Garou and Untrained too), `motion.py` lifts the keys until
  none dips; a slower Redirect catch with the rear hand circling; the Whirlpool a level ring; Rock Smash and the
  ultimate throw a wider ring of ghost hands. New test: a palm at air between guards keeps the lock; the husk test
  watches its attack goal over a window (it pauses by itself every time its path is done).
- **Review round 14 fixes** (scores 7.7 / 7.5 / 8.2 / 7.8): a Water Stream NPC's counter guard is one plan
  (`NinjaFightGoal.planCounterGuard`): raised half a window before the blow, a sway when it would come up locked, a guard
  already up kept as a block or (if it met a blow) dropped and raised again; it starts no string while it waits.
  Visuals: the Whirlpool is a level ring at the waist (checked with a small arm model in the generator) with its keys
  spread evenly; `check_moves.py` fails arm keys under half a tick apart (held ends included), which found Rock Smash
  and Garou's Stream Redirect; Rock Smash's palms fan high, level and low; the Redirect's rear hand draws a closed loop
  and its catch eases in. Code: `WaterStreamStyle.showsLockTell` is the tell's one rule; new tests for the timed NPC
  guard (a parry against an 18-tick slam), the locked sway, and the tell.
- **Review round 15 fixes** (scores 8.1 / 7.7 / 8.2 / 8.0): the animation tools gained a whole-rig hand model
  (`motion.hands_at`, `hand_world`, `reach_for`): the Whirlpool and the Redirect Palm are built by reaching for real
  hand paths, and the generator fails unless the Whirlpool's played ring is level and deep (a stirring ring, not a
  wipe) and the Redirect's lead hand crosses the line; `check_moves.py` also fails eased arm keys faster than 100
  degrees a tick. Systems: a raised guard that is tap locked sways; the NPC times wind-ups in real ticks at the
  attacker's own speed (`CombatSystem.phaseTicksLeft`) with its bonus window. Tests: the timed guard's real slam is
  Redirected (Flow paid), and a guard that met a blow is raised again for the next one.
- **Review round 16 fixes** (scores 8.0 / 7.4 / 8.1 / 7.8): a guard coming down now fades out under a move instead of
  over it (`HumanoidAnimator`), and the Water Stream Redirect starts from Bang's guard with a half-tick blend, so its
  catch and sweep play as written; the Whirlpool's ring sits well out in front with a deep lean (no forearms in the
  belly) and its gather is reach-solved low by the hip; the animation tools now play keys exactly as the client does
  (`motion.sample_keys`, the elbow's offset), and `check_moves.py` fails a pop by its eased peak speed, rotation or
  bend; the flood's gather eases in. Systems: the sway is timed in real ticks too and the guard's lead is reread each
  tick; one public `answerWindup` drives the plan. Tests: a raised locked guard sways out of a claw, and the timed
  guard Redirects a slowed attacker's slam.
- **Review round 17 fixes** (scores 8.1 / 7.7 / 8.2 / 7.8): the guard's layer is latched (a guard coming down for a
  move fades under it; one let go while an older move plays fades on top, so nothing jumps, in every style); the
  Redirect carries the attacker out to the side the hand sweeps them (his right, their left) and a perfect one spins
  them that way (`PERFECT_TURN` -150), tested; the Redirect's rear hand draws back to the chamber and waits instead of a
  crammed second loop; Bang's guard is compact, the rear palm low in front (reached for). Systems: a planned guard asks
  the tap lock again when it goes up (a sway if locked), stale plans clear on a stagger or a turn, and the goal and the
  tests run one tick order. Code: the planner is private behind `answerWindup`, the sway test asserts the sway itself,
  `check_moves.py` checks a looping or quick-blending animation's first segment too, and the hand paths have a TUNING row.
- **Review round 18 fixes** (scores 8.1 / 7.7 / 8.2 / 8.0): the Redirect Palm drives out at his right, where the
  attacker was carried, with the lead hand closing its circle low in front, the waist unwinding in one turn from the
  guard and the head holding the line (all reached for with the whole rig; the generator fails if the sweep or drive
  ever points away from the stumble side). Systems: planned guards and sways clear when the fight goal starts or
  stops, and a planned guard that can't go up becomes a sway. Tests: a perfect Redirect's palm finds the spun,
  stumbled attacker; the locked-guard sway test checks the claw missed.
- **Review round 19 fixes** (scores 8.1 / 7.5 / 8.2 / 7.7): the Redirect's stumble and spin wait for the hand
  (`REDIRECT_CARRY_TICKS` 3: given as the sweep crosses, through `Fight.carried`), tested before and after; the drive
  really heads out to his right (the generator checks the palm's travel, not its end), the guard and Eddy hold the line
  with their eyes (a new `check_moves.py` gaze rule), and the Redirect takes over from the guard over a tick. Tests: a
  guard due while caught in a move sways, a stopped goal's plan never fires, and the perfect counter checks the spin
  and the carry side.
- Tests: `WaterStreamGameTests` and `WaterStreamDefenseGameTests` (44: palms counted by hurt events with one cry, the turn held against a real fight
  goal, turned force, the Stone against any jab and a whole flood, a parried flood's cost, the glance, an NPC's calm;
  the ultimate from real presses, the Stone against a real jab, the last palm
  through a guard and into a wall, one Hunger per flurry) and a hero-leader team check in the Hero Hunt test.

## 2026-12-16 — Fix: dying in combat mode no longer breaks your animations (= v0.50.1) (branch `claude/project-thread-c2oyl7`; protocol unchanged, 66)

The owner played v0.50.0 and found that after dying in combat mode, animations broke: meditation didn't show, and
combat mode showed only the stance, with no jabs. Fixed here and released on the owner's ask.

- **The cause:** Minecraft compares entities by their id, and a player who respawns becomes a new entity with the dead
  one's id. Our per-body state lived in `WeakHashMap`s keyed by entities, so the new body was handed the dead one's
  state. On the client, the animation state kept the old body's clock: the last hit-stop (or flinch) of the fight
  ended "in the future", so the move clock stood still and every move (jabs, meditation) stayed at its first frame,
  invisible, while the stance (which runs on the plain clock) still moved.
- **The fix:** per-body maps now compare by identity (`com.noirm.data.BodyMaps`): combat state, casting, struggles,
  ninja fire marks, impact, movement feel, the animation engine, Monster Mode size and the swing trails. The animation
  engine also starts a body over if its clock runs back more than a second. On respawn the client clears combat mode,
  the guard and the dead body's moves, and the server resends the combat state on respawn, dimension change and login.
  Other players' bodies drop their dead body's last move too (it showed them in stance for a few seconds), and a
  downed player killed some other way than the finisher (such as `/kill`) no longer respawns lying prone.
- **A check so it stays fixed:** `tools/dev/check_entity_maps.py` (in the Data checks CI job) fails on any new
  `WeakHashMap` keyed by entities. 88 older ones (other systems) are listed in its baseline, to move over time.
- Tests: `RespawnGameTests` (a new body with the dead one's id starts out of combat mode, idle, with free hands, and
  can jab). Not tried in the client here: the owner's playtest is the check.

## 2026-12-16 — Combat redesign, part 1: the flow engine, Untrained and Garou (= v0.50.0) (branch `claude/project-thread-c2oyl7`, PR 49; protocol 66: the combat packets changed, a copied move's blend among them)

The owner's ask: rebuild combat from the answers on "NOIRM: Combat redesign, five styles and anime choreography",
with a fresh reviewer scoring systems, visuals, canon and code, every area above 7.9. This is the first slice:
the engine, the new starting style and Garou. The other four styles come next. Merged and released on the owner's yes. **Nobody has played it in game yet:** it
was checked by 997 game tests on CI and a fresh reviewer (round 7: systems 8.4, visuals 8.1, canon 8.6, code 8.2), not in
the client, so expect tuning after the first playtest.

- **Flow styles:** positions and strings (each move leaves you in a position; the Nth press of a string is its
  finisher), three weights (jab, break that pushes half through a guard, finisher), held wind-ups and follow-through
  on heavy blows, mastery levels, a five-style circle (+5% posture), a dash opener, per-style swing trails, a HUD with
  string pips, `/noirm flow` (where you stand, deck, book, mimic, fragment, hunt).
- **Untrained**, the style a new character starts in: Squared and Scrappy, strings of four.
- **Garou:** Prowl, Mimic, Feral, Remnant (fights better under half health); Hunger from trading blows (blocked blows
  barely feed it), Monster Mode (bigger moves, the Cross Fang Dragon Slayer Fist as its finisher, a 20 s Hunger freeze
  and 5 s of tiredness after, which a drawn sword doesn't escape), Awakened under 35% health; **Eat It** (guard and
  sneak to take half, heal some, throw their move back; a parry still wins, and a posture break leaves him nothing);
  learning two-hit moves onto Mimic's three buttons with a style book, pins and fragments; copied moves blend in from
  the copied stance (an Eat It throw-back and a sparring ninja's copies too); the Water Stream Redirect counter, with a
  held deflect. Move names read as martial technique; the claw trails stay. He draws bigger in Monster Mode (more in
  Awakened); his slow start in a duel doesn't apply against mobs.
- **The mentor:** beat Garou in a spar, then clear the **Hero Hunt** (three waves of caped heroes, C to A class),
  which starts when you talk to him. Each wave's leader glows and carries a leader title.
- Tests: `FlowGameTests` and friends; 990+ game tests in all.

## 2026-12-16 — Eyes wave 1: Kamui and two separate eyes (= v0.49.0) (branch `claude/project-thread-rumcq3`, PR 48; protocol 65: the eye state packet carries both eyes, the Kamui count and the inside timer)

The owner's ask: research the Sharingan and Byakugan, then build them in 7 waves from his 390 answers (research doc
"NOIRM: Sharingan and Byakugan research"; plan and as-built notes: `WAVE_EYES.md`). This is wave 1; waves 2 to 7 wait
for the owner. Reviewed four times by a fresh reviewer (5.4, 7.6, 7.9, 7.6; the owner set the bar at 7).

- **Two eyes:** strain per eye (older saves copy into both), one eye can go blind on its own (half perception, that
  eye's ability gone, no Susanoo), implants sit in one socket and can be covered with the slanted headband or the new
  eyepatch; a HUD with both eyes, their strain and covers.
- **Kamui split as in canon:** the left eye charges a vortex on what you look at and takes it whole or tears the part
  it covered, swallows weapons and arrows flying at you, and fires them back; the right eye turns you intangible
  (blows pass, walk through walls up to 4 thick, sink through floors; no striking, items or jutsu; a veil and ripple
  show it to others) and warps you, or whoever you touch, into the Kamui space.
- **The Kamui space** (`noirm:kamui`): a pale haze of huge stone blocks, a slab per origin, stepping stones out to 46
  blocks, walking inside as a road out (8 blocks outside per block walked), a slow chakra drain, no building, kept
  items, held creatures until let out, a void catch, a safe landing when you leave. A transplanted eye opens its first
  owner's space.
- **Visuals:** a layered vortex with a twisting body, a first-person screen swirl, a sky with a dark spiral, warp
  sounds; textures from `tools/kamuigen/gen_kamui.py`. None of it has been seen in the real client yet.
- NPC Mangekyō users keep their own single Kamui with its own numbers.
- 33 lang keys. Tests: `KamuiGameTests` (18 tests).
- Known, left for later: kunai thrown by NPCs can be stored without limit; the left eye's charge keeps its target
  if you look away; a targeted player's first-person view goes dark while it charges; the swirl textures read dark;
  explosions push intangible players; old Amaterasu and Kamui saves become Kamui in both eyes.

## 2026-12-15 — The full beast system (= v0.48.0) (branch `claude/project-thread-9xslfv`; protocol 60 (59 is held for wave 6; whichever lands second bumps at merge): the tail lash effect and the chakra sync changed)

The owner's ask: bigger tails with better attacks, tails that defend you, the beast's immense chakra added to your bar
by stage, a beast that feels alive, and the bond expanded into a full system. Design: `POWERS_DESIGN.md` "The beast
system"; numbers: `TUNING.md` (rows marked 0.48).

- **The beast's chakra** (`biju/BeastChakra`): a pool per beast (2,000 per tail, the Nine-Tails 20,000). The cloak
  opens 25 % (version 1), 60 % (version 2, the beast in control) or all of it (full mode) onto your bar, in the beast's
  colour and spent first; the cloak lasts as long as that chakra (full mode now drains too, over 150 s) and leaves you
  tired when it runs dry. The rest goes back; the pool refills with the bond. Asking for chakra and the beast's rescue
  take from it. `BeastChakra.limiter` is the hook for a later chakra limiter.
- **Tails** 1.4× (version 1) and 1.6× (version 2, full mode) longer, thicker, with reach to match; the length and
  thickness now live in `TailLash.lengthScale`/`thickScale` (`TailRig.LENGTH` and `VfxWorld.TAIL_THICK` are gone).
- **Tail attacks with a wind-up** every client draws: jab, stab, sweep (three or more in reach), grab and throw, and a
  heavy slam on your own melee hit. Strikes land after the wind-up only if the target is still in reach.
- **Tail guard** (`biju/TailGuard`): free tails take 60 % of a hit or swat projectiles, for beast chakra; never for a
  beast that hates you.
- **Bond ladder, moods, voice, name** (`BondStep`, `BeastMood`, `BeastLife`): six steps that set guarding, refill and
  version 2's burn (partners don't burn); moods; comments at most once a minute; genjutsu broken at ally; the true name
  at bond 50. `/noirm beast` shows the step, mood, its chakra and its power.
- **A power per beast** (`biju/BeastPowers`): sand, blue fire, shell, lava, steam, acid, wings, ink and tentacles,
  sensing.
- CI: the game-test job now fails when any required test fails. The step piped Gradle into `tee` without
  `pipefail`, so Gradle's failing exit code was lost and a red test left the job green (it hid this branch's own first failure: poison can't touch zombies, so Saiken's acid now
  turns to Wither on the undead).
- **Flaky tests, root causes** (the owner chose this before merging; 123 past CI runs, only 47 fully clean): sparring
  ninjas' first-tick dice (a random clan, tailed beast or blood pill) pinned by the new `TestKit.steady`; checks that
  looked once at something that comes and goes (a cut that heals, a swarm that has flown home) now watch every tick;
  genjutsu "wander" picks a reachable spot instead of walking into a wall; the Deep Forest never grows inside its own
  caster; two real bugs: the world roll's beasts shifted when a beast was already held (each beast now has its own
  random stream), and a hidden village's ward chunk next to an empty village site was left out (a hole in the wall:
  wards now try every nearby anchor). Fix-flaky skill causes 13-15.
- 64 lang keys. Tests: `BeastSystemGameTests` (6 tests); `tailsLashAnEnemyInReach` now checks the wind-up;
  `syncPacketKeepsItsValues` carries the beast's chakra.

## 2026-12-15 — The flame shroud for the beast cloak (merged in PR 45) (branch `claude/project-thread-9xslfv`; protocol 58, no packet change)

The owner's ask: the circle on transforming gone, the 0.47.1 fire particles gone, and an aura like the show's Nine-Tails
Chakra Mode for every beast, built so a bijū chakra pool and a chakra-mode limiter can drive it later.

- **No circle:** the glow disc behind a cloaked body, the burst's rings and halo, and the beast cloak's power-moment
  rings and flash are gone (other forms keep theirs: `PowerMoments.Form.rings`).
- **No particle aura and no flame tongues on the skin:** `ClientCloaks.aura` and the cloak's flame quads are gone (the
  beast's own bits that float off, like bubbles, sand and steam, stay for now).
- **The flame shroud** (`client/vfx/ShroudMesh`, shader modes 6–9): every body part wrapped a little way out,
  see-through over the body, its outline torn into flames that rise; taller off the head and shoulders, streaming back a
  little when you run. Each beast's file gives each stage a style (`flame`, `boil`, `smoke`, `wisp`) and numbers
  (`aura` in `vfx/cloak/<n>.json`); Kurama bubbles in version 1, smokes in version 2, burns in sharp flames in full mode.
- **It varies:** `vfx/AuraDrive` gives each wearer a power (from the tails out today; the chakra pool and the limiter
  plug in through `AuraDrive.source`) and a battle level (hurt, swinging or lashing flares it; it settles after 5 s).
- **Tails** 1.3× longer and 1.35× thicker, half the idle sway, a little steadier at the tips.
- Test: `eachStageHasItsOwnFlamesAndTheDriveVaries`.

## 2026-12-11 — The owner's cloak and gore pass (= v0.47.1) (branch `claude/project-thread-88nn9f`; protocol 58, no packet change)

The owner's ask after 0.46.0. Notes: [`WAVE_UNIQUE_RUNS.md`](WAVE_UNIQUE_RUNS.md) ("0.47.1").

- **The beast cloak loses its outer shell.** What's left is the coat on the body itself (version 1 in the beast's
  colour, version 2 dark with the white skeleton, full mode gold with the seal marks), now breathing, with nearly
  twice as many flames, taller, rooted on the skin, and the **old glow aura back** (soft glows rising off you, more
  with each tail, flame tongues, real flames at your feet in version 2), in each beast's own colours.
- **Gore without blood:** no blood on bodies, clothes or the ground, no drops, trails or pools, no gashes; bruises are
  faint and stay light; dirt and soot stay. Lost limbs stay but are much rarer on killing blows (about a third for
  blades, a fifth for heavy hits) and never the head; the cut is a dark burn sealed by chakra, and the limb comes off
  in a puff of smoke. Losing an arm for good in a deadly fight (prosthetics) is unchanged.
- **No belly seal and no burn scars** after the cloak (the owner's second ask): version 2 still hurts but leaves no
  marks, and old scars are cleared. `/noirm cloak stir` and `/noirm cloak burn` are gone.
- Tests: the gore tests now check there's no blood, bruises stay light and severing is rare; a gore test that counted
  limbs from the test next door now compares before and after.

## 2026-12-11 — Unique runs wave 5 "Trait tiers and chakra identity" (= v0.47.0) (branch `claude/project-thread-88nn9f`; protocol 58, no packet change)

The owner's answers on trait_growth and chakra_identity. Brief and as-built notes:
[`WAVE_UNIQUE_RUNS.md`](WAVE_UNIQUE_RUNS.md) (wave 5); numbers to tune: [`TUNING.md`](TUNING.md).

- **Gifts grow in five tiers** (I to V). Training feeds them: each stat point gives 2 growth to gifts of a family
  linked to that stat and 1 to the rest; tiers II, III and IV arrive at 30, 90 and 200 growth with a title. A tier
  multiplies only the gift's good side (×1.25, ×1.5, ×1.8, ×2.25); a mixed gift's cost stays put.
- **Tier V is legendary:** 400 growth and a master's lesson. Every master now offers **Raise a gift** (600 to 1500
  ryo) for the families they know (Guy body and spirit, Kakashi mind and craft, Jiraiya social, spirit and chakra...).
- **53 combinations** (rare recipes): own the parts at their tiers (some also need a nature) and a new gift awakens,
  like Storm Heart (Lightning Rod III + Storm Born II + lightning) or Living Wall (High Pain Threshold III + Thick
  Skin II). Recipes stay secret until you own every part; then the sheet says a combination stirs.
- **Flaws flip:** all 30 flaws turn into their strength when overcome (Glass Jaw → Iron Jaw, Faint Heart → Brave
  Heart, Nightmares → Dream Walker...), by training or in the mindscape.
- **Rarely lost:** a death has a 2 % chance to knock one gift down a tier. Crew mates' gifts grow from their training
  too (to tier IV). The gift sheet points out synergies (gifts that fit your clan or each other).
- **Chakra identity:** every character rolls a texture (smooth, jagged, heavy, cold, warm, electric; your natures
  favour some), a quality (thin, dense, dark, pure), and a strength for each nature (weak ×0.85, normal, strong
  ×1.15 on its jutsu). Each texture and quality has a small perk. **Rare** black, white and gold chakra (1 % each)
  bring their own textures. NPCs roll one too.
- **Chakra changes:** killing villagers or yielded foes, losing a crew mate and the Mangekyō darken it; sparing,
  recruiting and accepting your dark self brighten it. Far enough, the quality turns dark or pure. Your shaded colour
  and your texture's particles show on jutsu openings, the charge, impacts and the awakening aura.
- **Signature:** ninjas who fought you recognise your chakra when they meet you again; sensors describe a stranger's
  chakra, and a sensor player hears when a ninja they know comes near.
- Commands: `/noirm gift synergy|combos|tier|grow|combo|flip|lesson|lose`; `/noirm chakra` (show, list, inspect, and
  with cheats texture, quality, colour, shade, strength, reroll, meet, sense).
- Fix: Control and Willpower training now count toward curing flaws (they never did).
- New generator `tools/traitgen/gen_growth.py`. 21 new game tests.

## 2026-12-11 — Unique runs wave 4 "The VFX base and the beast cloak" (= v0.46.0) (branch `claude/project-thread-88nn9f`; protocol 58)

The owner's answers on vfx_foundation and beast_cloak. Brief and as-built notes:
[`WAVE_UNIQUE_RUNS.md`](WAVE_UNIQUE_RUNS.md) (wave 4); numbers to tune: [`TUNING.md`](TUNING.md).

- **Our own effect base, no library:** effect files in `assets/noirm/vfx/effects/` (layers: shell, flames, glow,
  ring, pop, particles; three-tone colours; a resource pack can override them, F3+T reloads), a new **chakra shader**
  (cel bands from a palette ramp, a bright rim, ink lines on the edges, flame tongues, halos, rings), shells that
  morph and bubble around every body part.
- **Your effect settings:** intensity Low, High or Insane (mesh detail, flames, particles, tail links, glow and ink),
  and how far other people's effects stay at your level (48 blocks; farther ones draw at Low).
  `/noirm vfx`, `vfx list`, `vfx intensity`, `vfx distance`, and with cheats `vfx play <effect> [target]`.
- **The beast cloak rebuilt** (the old particle aura is gone): **V1** a bubbling liquid shell with flames licking up
  and the beast's ears or horns; **V2** (4+ tails or the beast in control) a dark shell with the **white skeleton**
  inside that **burns your skin** and leaves **scars** that fade (saved with your character); **full mode** (all tails,
  partners with your beast) glows in the beast's colour with seal marks, no burn.
- **Tails are real:** physics chains that sway, curl and whip, and they **hit**: the nearest enemy in reach on a
  cooldown (reach, damage and speed grow with tails), and your melee swings lash the enemies around you. NPC
  jinchūriki get them too (up to three).
- **Nine looks:** each beast has its colours for V1, V2 and full mode, its tail style (raccoon, cat, shell, monkey,
  horse, slug, insect, ox, fox), features (round ears, cat ears, shell spikes, crest, horns, wings, ox horns, fox
  ears) and particles (sand, blue fire, bubbles, lava drips, steam, spores, ink).
- **The seal** on your belly glows through clothes when the beast stirs (low health, the beast speaking, a wish
  waiting, the cloak's seconds); **bursts** (the shell pops, rings, sparks) on every stage change.
- `/noirm cloak preview <beast> <v1|v2|full> [tails]` on you or the ninja you look at (a minute, looks only),
  `preview off`, `burst`, `stir <0-3>`, `burn <0-3>`, `lash`.
- New textures from `tools/skingen/gen_cloak.py` (skeleton, burns, marks, seal). Seven new game tests (files parse,
  the look follows the beast, burns and scars, the seal's stir, tails that hit and previews that don't, bursts on a
  new tail, the commands) and three for the loot; one caught a class-loading order bug in the effect codec before it shipped.
- **Loot in our structures' chests** (the owner's ask for this release): every chest and barrel in villages,
  towns, hidden villages and outposts now holds what its building would keep, from 18 tables written by
  `tools/lootgen/gen_structure_loot.py`: homes (food, a few tools, sometimes ryo), the chief's house and inns,
  ramen shops and restaurants (ramen, curry, dango, tea), shops, storehouses and yards (rice, millet, herb seeds),
  gardens (herbs), the Academy (practice kunai, balloons, the first scrolls), training grounds (weights, staffs,
  pills, a rare style scroll), the hospital (antidotes and pills), guard posts and watchtowers (kunai, explosive
  tags, katana, spears), the Kage tower (bingo book, jutsu scrolls, a ryo vault), shrines (offerings, coins),
  the onsen, clan compounds, street barrels (produce, often nothing); every outpost chest is a soldier's supply box.
  Taiko's spare barrel at the Falls and Amado's plain lab barrels too. Loot rolls when a chest is first opened.
- Test fix: `bountyIsPaidOnceAndToTheLeader` failed on some seeds since 0.44.0 (the killing blow's crater took the
  test floor, so the next rogue had nowhere to stand); it lays the floor again now.

## 2026-12-10 — Unique runs wave 3 "Gifts and flaws" (= v0.45.0) (branch `claude/project-thread-88nn9f`; protocol 57)

The owner's answers on trait_pool, rule_traits and bad_rolls. Brief and as-built notes:
[`WAVE_UNIQUE_RUNS.md`](WAVE_UNIQUE_RUNS.md) (wave 3); the system: [`TRAITS.md`](TRAITS.md).

- **158 gifts and flaws** (121 new from `tools/traitgen/gen_gifts.py`, with English and Spanish names) in seven
  **families**: Body, Chakra, Mind, Spirit, Social, Craft, Quirk; 77 gifts, 51 mixed (a gift with a cost), 30 flaws.
  The wave 1 Sealless gift is no longer rolled (the owner said no; its file stays for old saves).
- **The run decides**: base gifts at birth (2), the most flaws (2; was 1), the share hidden (25 %), on the World
  Table's Gifts odds page and `/noirm run gifts|flaws|hidden`. Presets set their own (Chaos 3/3/40 %, Hard life
  2/2/35 %, Legend run 3/1/20 %). Share codes are now `NR2-` (old `NR1-` codes still load). Clans bias gifts harder
  (bias^1.5).
- **Hidden gifts**: a born gift may be hidden. It works from day one; the creator, the run card, `/noirm me` and the
  scan show "??? (Body)". It shows itself on its own day (3–40 days lived), in a crisis (under a quarter of your
  health, half the time) or under the potential scan.
- **Late bloomers**: some characters (and every weak start) are born with a sleeping gift that does nothing until it
  wakes 14–35 days in, with a title, a chime and its starting stats.
- **Starts**: strong starts (a start score of 3+) add **envy** to the hunters' heat; weak starts (0 or less) get the
  **"prove them wrong" dream** the first time they sleep (or by day 2), which foretells the sleeping gift.
- **Cures**: 24 flaws wear away with training (Bad Knees with speed, Glass Bones with durability, Fragile Mind with
  willpower…); the mindscape's fear trial still lifts one too.
- **Rule gifts** (`gifts/GiftRules`): the **five rods** (a third of that nature's hits are caught and thrown back at
  the caster; the rest land ×1.3), **Beast Tongue** (sneak-use an animal: what it says, how it feels, the nearest
  danger and where), **Chakra Leak** (fast regen, loud to sensors and beasts), **Night-born / Sun-born** (+15 % damage
  and chakra regen in their half of the day, −10 % in the other), **Photographic Memory** (the third watch of an
  ordinary jutsu teaches it), **Blind** (eye genjutsu and Tsukuyomi can't catch you; you sense chakra), **Afraid of
  Water**, **Can't Swim** (you sink and lose air twice as fast), **Hemophobia** (a heavy blow may freeze you).
- **NPCs** roll from the same pool; `/noirm gift inspect` shows the gifts of the ninja you look at.
- **Commands:** `/noirm gift` (list, info, families, start, inspect; cheats: give known/hidden/sleeping, take, reveal,
  wake, days, dream, cure, try rod|beast|time|memory|blind|water|blood). 19 new game tests (`GiftGameTests`).

## 2026-12-10 — Unique runs wave 2 "Hits that land" (= v0.44.0) (branch `claude/project-thread-88nn9f`; protocol 56)

The owner's "build this as one of the first, this looks SICK" idea (impact feel) plus power moments. Brief and as-built
notes: [`WAVE_UNIQUE_RUNS.md`](WAVE_UNIQUE_RUNS.md) (wave 2).

- **Impact weight** (package `impact`, `Impact`): every blow is weighed 0–1 by how much of the target's health it took
  (against at least 20), a little more for heavy blows. From 0.3 it is felt: the hit stop grows by up to +4 ticks,
  everyone within 16 blocks feels a gentle shake (those in the fight more), jutsu and blows thrown in a mode burst in
  sparks of the attacker's own chakra colour. From 0.5 the blow **echoes** away three ticks later and **cracks** open in
  the ground under the target (decals that fade in 8 s). From 0.85 a grounded target is driven into a small
  **crater** (temporary, terrain rules apply, once per 2 s per target; never under training dummies or other planted
  things, which also get no finisher frame).
- **The impact frame** (`client/impact/ImpactFrame`, a post shader): a kill, or a combo ender that leaves the target
  under 10 %, freezes for a tenth of a second as a manga panel for everyone within 24 blocks: light turned to ink,
  every edge inked in the hitter's chakra colour, speed lines bursting from the blow. The HUD stays clear. An overlay
  stands in if the shader can't load. Frail animals never get one; NPC-only fights only for big blows.
- **Jutsu clashes** now land too: both colours burst in rings, a quake, cracks, and a tie (both blow up) gets the frame.
- **Speed lines**: dashes, dodges, the Body Flicker and gate leaps pull lines in from the screen's edges; others that
  fast leave white streaks.
- **Power moments** (`PowerMoments`) for every form: the Gates (never a camera shake), Sage Mode (a gold sky), the
  beast's cloak (each tail; the sky turns red from two tails and when the beast takes over), the curse mark (red sky at
  stage 2), Jūgo's sage transformation and nature surge, Kāma, the engineered body's last stand, lightning and lava
  armour, the Akimichi pills. A shockwave in the form's colours, the ground kicked up, a boom, the body thrown open
  (`power_up`), nearby ninjas pushed back a step, the view punching out. **The first time** a character takes a form,
  its name is inked across the screen with an impact frame (kept through death). **Letting a form go** costs: steam off
  the skin, a heavy breath, a knee down (`form_exhale`). Mode JSONs name their moment (`"moment": "jugo:2"`).
- **Your settings** (in `noirm-client.toml`, per player): shake 0–100 %, flashes on/off, power moments full/short/off,
  speed lines on/off.
- **Commands:** `/noirm feel` (show, shake, flash, moments, lines, forget; cheats: impact, moment, exhale, frame, clash).
- Six new sounds (echo, ground crack, impact frame, power rise, power burst, exhale), two animations, the crack
  texture (`tools/impactgen/gen_cracks.py`). 11 new game tests (`ImpactGameTests`).

## 2026-12-10 — Unique runs wave 1 "The world table" (= v0.43.0) (branch `claude/project-thread-88nn9f`; protocol 55)

The first of 17 waves from the owner's 539 answers on the "Unique Runs Ideas" page. Plan and as-built notes:
[`WAVE_UNIQUE_RUNS.md`](WAVE_UNIQUE_RUNS.md) (wave 1).

- **The World Table** (`client/run/NoirmWorldScreen`): opens by itself when you make a new world (and from a
  **NOIRM...** button on Create World). A map that unfolds on a desk with a candle, brass tacks and ink, four tabs:
  **Story** (five presets as stamped seals: Canon story, Chaos, Hard life, Legend run, Custom; era, people, storyteller),
  **Rolls** (rerolls 0–20 for clan, gifts, origin and birth, a shared pool, pity), **Odds** (a multiplier per tier per
  category, an own multiplier per item, canon share, kekkei genkai, eyes, born jinchūriki, and the live odds of every
  clan, birth, origin and gift) and **Rules**. Copy and Paste a world code (`NR1-...`, every setting plus the seed).
- **Run settings** (package `run`): saved per world; a new world adopts what the table chose, older worlds get Canon
  story. Six odds tiers with canon names (Civilian, Genin, Chūnin, Jōnin, Kage, Sage) from each item's base share
  (`data/noirm/run/tiers.json`). The odds reach NPCs too (clan rolls are shared).
- **Rerolls:** each part has its own pool, then the shared pool. Canon story gives 6/6/4/4 +3 shared (was 4/5/3/3).
  **Pity** (off by default): each miss of a Jōnin-or-rarer result adds +25 % to those odds for that part.
- **World rules:** scarce chakra (chakra and regen ×0.5, melee and health ×1.2), no hand seals (and the rare new gift
  **Sealless**), free beasts (never sealed, no jinchūriki anywhere), everyone has a kekkei genkai, long days. A world
  rolls a surprise **quirk** 1 in 3 by default. The era sets the tech age (Boruto modern; Warring States and Third War
  classic); era, people and storyteller are saved now and do more in waves 13 and 14.
- **The run card** (`/noirm run card`, and after the creator): your clan, gifts, birth and origin with their tier and
  "1 in N", the rerolls used, the rarest pull, the world summary; no rerolls at all names you a **Child of Fate**.
- **The creator** shows the shared pool, the pity counter and each roll's real odds; the genetics list scrolls.
- **Commands:** `/noirm run` (show, card, code, odds; cheats: preset, rolls, shared, tier, item, canonshare,
  jinchuriki, kekkei, eyes, rule, quirk, pity, canon, era, storyteller, load).
- Art from `tools/uigen/gen_world_table.py` (desk, map, seals and tokens atlas, candle light, vignette).
- `.gitignore` ignores only the top-level `run/` folder now (it hid every package named `run`).
- 14 new game tests (`RunGameTests`), 882 in all.

## 2026-12-10 — S2 "The mindscape" (= v0.42.0) (branch `claude/project-thread-88nn9f`; protocol 54)

Part 2 of the science wave, from the owner's mindscape answers. As-built notes: [`WAVE_SCIENCE.md`](WAVE_SCIENCE.md) (S2).

- **The mindscape** (`noirm:mindscape`, package `mind`): a flooded hall inside your own mind with a door per open
  trial, a mood sky (tinted dome, pale moon with ripples, swaying sealing chains, bubbles, memory sparks) and fog.
  Time stops outside while you're in. Sneak 3 s to wake.
- **Ways in:** meditate 180 s (45 s with Taiko's lesson, 15 s at falling water, 5 s with the mind seal), or burn a
  one-use **mind seal scroll**.
- **Nine trials:** the chain (flooded hall, your past, your fear, the rival's shadow, your dark self) and one per
  inhabitant (tailed beast tug-of-war, Kāma's pull, the curse mark's shard, Hashirama cells' takeover). The dark self
  wears your own skin, inverted, and is beaten only by accepting it. A loss wakes you shaken and the trial waits a day.
- **Gifts:** willpower and control, a chance to lose a weakness (your fear), genjutsu resistance (also from enduring
  genjutsu anywhere, max 35 %), safer beast tails, calmer Kāma, curse mark and cells.
- **Mind figures shader** (`rendertype_noirm_mind`): seven looks (shade, memory, phantom, vessel, dark self, wood,
  beast) and an ink-style HUD with gauges.
- **Taiko of the Falls**, a rapping jinchūriki master at the new **Falls of Truth** structure (cliff, falling
  curtain, pool, meditation seat, hut with drums): The Way In, Mind Seal, Mind Over Illusion, Beast Rhythm.
- **Commands:** `/noirm mind` (status, leave, rumour, enter, win, fail, reset, endure, flag, won, falls).
- **Fix:** far-start origins (war refugee, far wild, mountain) read an unloaded chunk's ground as the bottom of the
  world, so new players could start in the bedrock and fall out of the world. `Places.ground` loads the chunk first,
  and the way back from the simulator or the mindscape never lands you inside the ground (`InnerWorlds.safeY`).
- 12 new game tests (`MindGameTests`), 866 in all.

## 2026-12-10 — S1 "Science that trains" (= v0.41.0) (branch `claude/project-thread-88nn9f`; protocol 53)

The owner's lab_training answers ("go crazy... make the visuals insane"). Part 1 of 2 (part 2 is the mindscape).
Brief and as-built notes: [`WAVE_SCIENCE.md`](WAVE_SCIENCE.md).

- **Tech age** (`science/TechAge`): each world rolls classic (60) or modern (40) with its history. Modern villages sell
  gauges, training gear, reagents, drug notes and the lab machines; in a classic world science comes from the tool
  bench, Amado's labs and the black market (×1.6). `/noirm world tech`.
- **Chakra gauge** (item): a hologram screen with the seven stats, XP bars, growth, what still teaches each stat
  (drills to 30, the simulator to 60, then only real fights), boosts, chakra numbers and a heptagon radar. Used on a
  ninja it reads them next to you and records them for the simulator.
- **Body scanner** (machine): a five-second sweep, then a scan screen with a rotating DNA helix: born strengths and a
  potential grade, natures, blood, birth (a secret birth is revealed), body (implants, cells, load, prosthetics, curse
  mark, Kāma, tailed beast).
- **Simulator pod** (machine) and the **simulation dimension** (`noirm:simulation`): fight copies of ninjas you've
  fought, read or sparred (30 records, pin to keep) in four arenas (grid, forest, lake, ruins) under a wireframe dome,
  1-3 copies at 75-150 %, with your crew if you like. Copies are holograms (a new shader: cyan ramp, scanlines, glitch
  slices, flicker), shatter into light, drop nothing; a lethal blow only ends the simulation. A sim fight teaches ×0.8
  up to 60. Data-rush transition, countdown, results card.
- **Training gear:** the weighted suit (dial 1-5, −5 % speed and +12 % body XP a level; take it off after 5 minutes:
  a crater and +25 % speed for 60 s), the chakra drain band (2 % chakra a second, Reserves and CTL XP ×1.6), the
  blindfold (dodge, parry, perfect dodge XP ×2; you see nearby fighters as chakra silhouettes).
- **Training drugs** (8 pills brewed at the apothecary from herbs and lab reagents, behind *drug lore* from Amado or
  drug notes): muscle stimulant, adrenal booster, chakra expander, clarity drops, nerve tonic, pain dampener, neural
  accelerator (the simulator teaches more and higher), and the forbidden overdrive serum (Kara's formula only; all XP ×2,
  a brutal crash, and a chance to lose a stat point for good, never when brewed perfect).
- **Reflex trainer** (a dart turret, 60 s, faster and faster: dodges teach Speed, hits cost posture) and **chakra press**
  (press when the needle is in the band: CTL XP, the band shrinks; a miss costs chakra).
- **Masters and tech:** Orochimaru, Amado, Tsubaki and Rensai like it; Jiraiya and the stone hermit frown; Might Guy
  scorns it (a classic master: he won't teach you that day); Kakashi and Shibi shrug.
- **Where it comes from:** bench recipes (`/noirm bench make`), shops, Amado's labs (machines in the workshop, server
  room and arena), Kara cells (reagents, drugs, notes, the formula).
- **Art:** `tools/sciencegen/gen_science.py`: 15 item icons, the suit and blindfold worn layers, the four machines as
  models with full-bright lights, animated pod glass, scanner beam, sim grid and sim walls.
- **Commands:** `/noirm gauge`, `scan`, `sim` (records, record, start, leave, pin, unpin, forget, win, clear), `gear`
  (weights, drain, blindfold, drop), `reflex`, `press`, `tech`, `world tech`.
- 15 new game tests (`ScienceGameTests`). Old tests updated for the drugs (Amado teaches a perk now; medical scrolls
  never teach the overdrive serum). Flaky test fixed: `illnessSurgeAndSecondSelf` (the test player's first perk tick
  could already roll a Kaguya flare, so the flare the test asked for was refused).

## 2026-12-10 — Genetics G2 part 2 "Prosthetics and the Kote" (= v0.40.0) (branch `claude/project-thread-88nn9f`; protocol 52)

The owner chose prosthetics and the Kote before the training science. Built from their genetics answers.

- **Losing an arm** (`prosthetic/Prosthetics`): rare, only in deadly fights. A blade, blast or heavy hit that leaves you
  under 30% health has a 4% chance (times gore intensity, gore on, never in an exam) to take an arm for good. A bare
  stump hits 20% weaker and makes one-handed seals cost 25% more chakra. Hashirama cells grow it back.
- **Prosthetic arms** from scientists, as master services paid in ryo and scientific parts: the medic fits a veteran's
  arm (600 ryo, 4 parts); Amado fits combat (1,500, 8) and scientific arms (4,000, 16) and repairs them (200). Each is
  better than a real arm (+5%, +15%, +25% melee; the better two also take less damage) and has 1-3 module slots.
- **Modules** made at the tool bench and installed by using them: arm blade and arm shield (modes), chakra cannon,
  grapple line, absorbing seal (sometimes drinks an elemental jutsu into chakra). A module's jutsu is known while the
  arm carries it.
- **Wear and repair:** hits and module use wear an arm down; at 0 it breaks (it counts as a stump, its modules stop)
  until patched with scientific parts (25% each, a new crafting recipe: iron, copper, redstone).
- **The Kote:** a gauntlet that fires jutsu sealed in scrolls with no chakra and no seals (3 scrolls, use to fire).
  Scrolls come in four tiers: crude 45%, standard 70%, fine 90%, masterwork 115% of a full cast. Record one at the
  **tool bench** from a jutsu you know (the tier follows your mastery; a mastered one may come out a masterwork), or buy
  them (weaponsmith, scroll seller, black market). Clan, eye, beast, sage, body and channelled jutsu can't be sealed.
- **Cheating:** if your examiner or sparring master sees you fire a Kote (close, in sight, turned your way), the exam
  fails or the spar ends.
- **Ninjas with Kotes:** village squads (20% per member), rogue bands (15%) and the new rare **Kara cell** (all armed,
  better scrolls) carry one on the off hand and fire it in fights.
- **Birth "Amado's Lab Child"** (rare): born without the right arm, Amado's scientific arm with a blade in its place,
  his kill switch, better Kote recordings.
- **Art:** prosthetic arm overlays (`tools/skingen/gen_prosthetics.py`), item icons and the tool bench
  (`tools/bodygen/gen_bodytech.py`). Amado's workshop has a tool bench and parts, a module and a scroll in its chest.
- **Commands:** `/noirm prosthetic` (status, lose, regrow, fit, module, integrity, repair, parts, give), `/noirm kote`
  (status, give, scroll, load, fire, kara), `/noirm bench` (menu, kote, module, record).
- **Fix:** the engineered body's last stand works in a young world too (it waited for the first minute of world time).
- 14 new game tests (`ProstheticGameTests`).

## 2026-12-10 — Genetics G2 part 1 "Amado and his labs" (= v0.39.0) (branch `claude/project-thread-88nn9f`; protocol 51, no packet changes)

The owner's asks: Amado and his labs (every detail, large, a test build), modes that stack, downed ninjas that stop
fighting, Jūgo's clan absorbing nature energy on its own (plus a search for similar slips), and DNA implants without
side effects when done well.

- **Amado's labs** (`com.noirm.amado.AmadoLabs`, worldgen `amado_lab` / `amado_labs`): a rare hidden bunker under an
  old weather station (hut, humming mast, dish, a ladder shaft down) in open, dry and cold biomes, about 63 × 61
  blocks over **two floors** and **14 named rooms**: airlock, cryo hall (pods, Akebi's pink pod), surgery,
  prosthetics workshop, his office (journal, safe), living quarters, the stairwell; below, the hub (Kara's file),
  growth vats, server room, test arena, Kāma research, generator and the sample freezer. Each room has its own
  furniture, sounds and loot (lab notes, DNA samples, four lore books). The first visit greets you, and each room
  names itself the first time you step in. Amado waits behind his desk.
- **Amado** (`data/noirm/masters/amado.json`, `amado/Amado`): a master who doesn't fight. His trust is a **deal**:
  bond 10 (gifts: samples, cells, lab notes; parts like redstone and copper), then talk and shake on it. Then his
  **procedures** open: the **engineered body surgery** (3,000 ryo, 4 samples, 3 lab notes, 2 days) and **removing a kill
  switch** (800 ryo, 2 lab notes). He names whose switch you carry. Three arcs (first cut, the rebuilt body, Kara's
  loose ends), a title and graduation gifts. Rumours point to his nearest lab.
- **The engineered body by surgery:** the same limbs and dial as the birth, with Amado's kill switch in it.
- **`/noirm amado`**: status, rooms, lab, tp, room, summon, trust, deal, surgery, notes.
- **Modes stack** (`jutsu/ModeSystem`): up to 3 modes at once from different groups (the Gates, a limb, a clan mode,
  Sage Mode…). A new mode of the same group replaces the old one; a 4th drops the oldest. Speed bonuses add up,
  damage and defence multiply.
- **Downed ninjas stop fighting:** a ninja who yields drops its target, lowers its guard, leaves fight mode, cancels
  jutsu and ends its modes, and won't pick a new target while down or carried.
- **Jūgo's kin absorb nature energy** (`nature_absorb` perk, `Meditation.absorb`): it fills on its own (faster outdoors
  among plants, slow indoors), never fades, never turns them to stone, and a full body breaks out in a rage (the
  clan's surge) and drops back to the safe limit. Meditating or Sage Mode holds it.
- **Clan audit:** every clan perk key is read by code and every clan jutsu, talent and style exists; the canon
  signature check found Jūgo's absorption as the one missing trait.
- **A well-done DNA implant has no side effects** (the owner's call): if its rejection odds were 25 % or less (a pure
  sample, the gene lab, a medic, a good procedure, medical skill), it goes in **clean**: full strength at once, none
  of the clan's weaknesses, no genetic load and so no glitches. A rough implant (done badly) still brings them.
  `/noirm dna` shows clean or rough, `/noirm dna odds` the clean line, `/noirm dna implant <clan> [purity] [clean|rough]`
  picks one. Implants from older saves count as clean. Config `dna.cleanChance` (new; existing config files get it
  with the default).
- **The world roll is reproducible again:** the same seed always rolls the same history. Swordsman, jinchūriki and purge
  captain pages now draw their names and clans from their own random source, so clans generated along the way no longer
  shift the rest of the roll (`theWorldRollIsTheSameForTheSameSeed` failed on some full runs).
- **The worldgen sandbox matches the server** (test-only, `gametest/LandSandbox`): `landFeaturesStayCheap` crashed on
  some full runs ("a chunk out of bound") because vanilla's deep-dark sculk patches spread two chunks sideways, which
  the server allows but the sandbox's 3 × 3 region didn't. Decoration now reads two chunks out, the sandbox rolls
  decoration and biome edges from its own seed (the test world gets a new seed every fresh run), and a failed feature
  is named in the test log.
- Tests: `AmadoGameTests` (6), `ModeStackGameTests` (2), `aDownedNinjaStopsFighting`, `jugosKinAbsorbNatureEnergy`,
  `aCleanImplantHasNoSideEffects`.

## 2026-12-09 — Genetics G1 "Born different" (= v0.38.0) (PR 34, branch `claude/project-thread-88nn9f`; protocol 51)

The first genetics build wave, from the owner's answers ([`research/genetics/answers.md`](research/genetics/answers.md))
and their note that everything should meet in character creation. Brief: [`WAVE_GENETICS.md`](WAVE_GENETICS.md).

- **Births** (`com.noirm.dna.Births`, data in `data/noirm/births/`): a **Birth tab** in the creator, separate from clan and
  origin, with its **own 3 rerolls** (and a button that trades an origin reroll for one more birth reroll). 12 births: village (51 %), born strong, frail birth, mutant (one of 8 mutations),
  sage-touched, early awakening, Orochimaru's test subject, perfect clone (quality adds up to +4 per stat and picks the
  Sage Transformation), the body that rejects nothing, Hashirama-cell survivor, the **engineered body** (1.5 %) and
  **born with a Kāma** (0.3 %). Commons are green, rares aqua, legendaries purple.
- **Secret births:** some births start hidden (the Kāma always). The body's perks already work, but the techniques and
  the hunters' heat wait until it comes out: on its day (a few game days), in a near-death crisis, at a DNA implant,
  or when the maker's kill switch fires. Until then it shows as village-born.
- **Makers and kill switches:** Orochimaru's and Amado's births carry a kill switch. Once, on a random day, the maker
  speaks the phrase and you drop for six seconds (and learn what you are). It can be taken out by command for now.
- **Engineered body (simple form):** limb blade, spikes and hammer (mode jutsu) and a **dial** from attack to defence
  (`/noirm birth dial`). Over 80 % attack in a fight it heats up and shuts down for five seconds; at full defence a
  killing blow leaves you standing, once a minute. Later waves add Amado, prosthetics and the Kote.
- **Kāma (simple form):** the palm sometimes swallows a chakra attack (25 %) and gives you its chakra. **Kāma Release**
  spreads the mark (palm, spread, horn, gate); at 100 % the god tries to wake (a fit) and the mark falls back to 70 %.
- **`/noirm birth`**: status, list, odds, set, secret, reveal, hide, quality, mutation, killswitch, dial, heat, shutdown,
  kama. It replaces `/noirm dna birth`.
- **8 genetic talents:** Stable Genome, Volatile Genome, Quick Expression, Deep Genome, Fragile Genome, Cell Affinity,
  Awakened Blood, Chimeric Flesh. **7 genetic perks** they and births use: `gene_rejection`, `gene_expression`,
  `gene_load`, `gene_glitch`, `cell_survival`, `cell_takeover`, `dormant_wake`.
- **Sage Transformation** for perfect clones (two mode jutsu, `clone/`): the cyan shroud, or the full form by chance
  and clone quality.
- **Aburame fix:** a colony no longer stays in your body after the clan changes (only the grant command's colony stays).
  **`/noirm aburame off|on`** puts your colony to sleep and wakes it.
- A talent test's threshold fixed (it asked for more than the Uzumaki ×2 bias can give and passed only by luck).
- Tests: `BirthGameTests` (12), two Aburame tests. The canon clan test now allows 20–50 talents.

## 2026-12-09 — NOIRM v0.18 part B (= v0.37.0) (branch `claude/wave-living-world`; protocol 50)

The living world: each new world rolls its own history, each character its own story. Brief and as-built:
[`WAVE_UNIQUE.md`](WAVE_UNIQUE.md) "Part B as built". Code in `com.noirm.living`; numbers in `data/noirm/living/`
([`TUNING.md`](TUNING.md) "The living world").

- **The world roll** (once per world, from one seed): a clan power map (dominant, scattered, nearly extinct; clan
  rolls weighted by it), the Seven Swordsmen era, the bingo book's legends with deeds, beasts 1–9 sealed / free /
  captured, canon masters present / away / wandering, and a Bloodline Purge in about 30 % of worlds.
- **The last of a clan:** a story popup, +20 % training XP, villagers remember the clan, `blood` heat, and three
  overgrown ruins with the clan's relic and a jutsu scroll (built when you come near). New item: the **clan relic**.
- **The Seven Swordsmen of the Mist** (canon rosters, two eras) as legend bingo pages carrying their blades; beat one
  (or make them yield) to take the blade. **Seven new blades** with their own powers and icons: Kubikiribōchō,
  Samehada, Kiba, Nuibari, Kabutowari, Shibuki, Hiramekarei.
- **The Bloodline Purge:** heat for kekkei genkai users (dormant ones too), hidden refugee camps to save, and the
  Purge Captain; it ends with the captain or eight rescues.
- **Origins** in the creator (a new Origin tab, 3 rerolls): clan heir, orphan, war refugee, merchant's kid, Root
  recruit, missing-nin's child, temple child. Each sets the start, gear, ryo, shop prices, heat, parents and a first
  quest.
- **Parents, one per clan** (Part A's Lineage API): living parents at home who teach clan techniques, hiden arts or
  drills once a day; dead ones leave a letter and a keepsake; lost ones are found; a rogue one is a bingo page.
  Raids can hurt or kill them.
- **The rival:** their own bloodline and the opposite path; they start at your power and grow every day. They show
  up to fight, challenge you, take a master's attention, beat you to your relic, a blade or a bounty, and give back
  what they took when beaten.
- **World news in three sizes** (`NewsPacket`, protocol 50): a local banner, a regional ink scroll with a paper
  sound, and a world brush-stroke title with a drum (two new sounds). World events use it, and a **chronicle**
  rolls background events every day (raids, clan feuds, beasts, swordsman duels, legends, a Kage's death).
- Cheats: `/noirm history [reroll|day|event|purge]`, `news`, `swordsman list|spawn`, `rival [spawn|advance|act]`,
  `origin [set]`, `parents`. `LivingWorldGameTests` (12 tests).

## 2026-12-09 — NOIRM v0.18 clan revision (= v0.36.1) (branch `claude/wave-clan-revision`; protocol 49 unchanged, no packet changes)

From the owner's clan research book ([`clans/clans_research.md`](clans/clans_research.md)). Brief and per-clan table:
[`WAVE_CLAN_REVISION.md`](WAVE_CLAN_REVISION.md); format: [`CLANS.md`](CLANS.md) "Clan revision".

- **Power types** in every clan file (`power_type`: bloodline, hiden, partnership, family), plus `home`, `source`,
  `inheritance` (Yuki: maternal) — for the Bloodlines wave.
- **Family-level names are notable families:** Hatake, Sarutobi, Shimura, Hoshigaki, the Kazekage household (no more
  Magnet Release as a clan trait), Yotsuki, Might (taijutsu ×2, was ×4) and Kurogane get light perks, a signature
  style, often an heirloom item, and weights of 6–15. Old saves keep their clan; the perks follow at the next login.
- **Canon fixes, each with a mechanic:** lightning breaks Hōzuki hydrification (+50% and 5 s without the liquid
  body); wind scatters the Iburi smoke body, and they heal underground; the Kaguya illness flares; Jūgo's kin
  (unnamed clan) surge uncontrolled when badly hurt; the Kurama second self breaks loose; Hyūga **main or branch
  house** rolled at birth (the Caged Bird seal shields the eyes); the **Akimichi three pills** with a body cost
  (a new mode field `crash`); Chinoike grudge on the Uchiha; Kamizuru (Stone) rivals the Aburame; Fūma moved to the
  Land of Rice Paddies; Uzumaki diaspora text.
- **Ino–Shika–Chō:** +10% damage and −5% damage taken per partner clan on your side within 16 blocks.
- **7 new clans:** Tsuchigumo, Kedōin, Funato, Izuno, Wasabi, Wagarashi, Hagoromo (anime and novel clans say so).
- **`data/noirm/clan_relations.json`:** rivals, grudge, kin, partnership.
- **Wired into Bloodlines:** a hiden second clan's arts aren't born (`Bloodlines.teachHiden`, `/noirm bloodline
  teach`), a family second clan passes reputation only, a partnership's bond always comes; every rivals and grudge
  relation is a rare pair (rules.json keeps the extras); the Ino–Shika–Chō special belongs to the partnership; either
  blood counts for the formation. Hōzuki counted as bloodline (dormant hydrification).
- Talent biases lightened (a clan isn't a personality). 7 new perk keys. `ClanRevisionGameTests` (10 tests).
- Test fix: `aClanNinjasDeathMayDropASample` asserted no drops at all, but ryo, pills and scrolls drop by their own
  rolls; it now asserts no DNA sample (cause added to skill `fix-flaky-test`).

## 2026-12-09 — NOIRM v0.18 part A (= v0.36.0): Bloodlines, two clans and chakra identity (branch `claude/wave-bloodlines`; protocol 49)

Brief and as-built notes: [`WAVE_UNIQUE.md`](WAVE_UNIQUE.md) Part A; canon research: [`clans/bloodlines.md`](clans/bloodlines.md);
the Lineage API for Part B: [`CLANS.md`](CLANS.md) → "Lineage API".

- **One or two clans:** most characters roll a father's and a mother's clan (30 % stay pure, at full strength). The
  dominant clan's kekkei genkai, style and clan jutsu are yours from the start.
- **Per-perk genetics:** every perk and trait comes from one parent at random (60 % the dominant one), so two
  children of the same pair differ; values are never above a parent's.
- **The dormant kekkei genkai:** the second clan's sleeps (with its perks, combined nature and clan jutsu) until a
  crisis wakes it (25 % + 25 % per crisis). A sleeping Sharingan or Byakugan opens for real.
- **Rare pairs** (Senju + Uchiha, Uchiha + Hyūga, Uzumaki + Senju, Uchiha + Uzumaki) are kept 4-8 % of the time:
  +20 heat, and crew mates of either clan warm up at half speed. **Half-blood specials:** Blood of the First, Tide
  Seal, the Brothers' Truce, Sunflower Eyes, Ino-Shika-Chō, Blood of the Swordsmen.
- **Chakra identity:** a chakra colour of your own (HUD bar, every jutsu's opening flash, the locked-in aura);
  natures biased by clan (an Uchiha gets Fire ~85 %), 10 % roll two, 1 % three; born natures can fuse into a
  release (Lava, Boil, Storm…) in a crisis, very rarely.
- **Mixed looks:** hair, eyes and skin from either parent, sometimes a blend; mixed NPCs wear either clan's outfit.
- **NPCs** roll one or two clans like you. **Old saves** stay pure (they get a chakra colour). DNA: a born second clan
  is your own blood (no genetic load).
- **The creator** shows "Uzumaki × Hōzuki", Father/Mother with the dominant ★, an F/M/✦ tag on every perk, what you
  didn't inherit, the sleeping kekkei genkai, the special, rare-pair warning and a chakra swatch.
- **Cheats:** `/noirm bloodline` (show), `second <clan>`, `pure`, `awaken`, `release [nature]`, `chakra`, `roll`.
- 9 new game tests (`BloodlineGameTests`); tunables in `data/noirm/bloodlines/rules.json` (rows in `TUNING.md`).

## 2026-12-09 — NOIRM v0.17.1 (= v0.35.1): fixes (branch `claude/wave-fixes-0351`; protocol 48: SyncPowers carries body water)

- **Dying while downed no longer maxes Vitality and Durability** (owner report). The finishing blow
  (`Downed.die`, `Float.MAX_VALUE` damage) counted as a lesson and pushed both stats to 10000, with Infinity XP.
  Now a downed player's finishing blow trains nothing (DUR, VIT, Resolve, Sharingan pressure, the kill-XP damage
  log); every hit's training is capped at the health it could actually take (at most a full bar); XP that is NaN or
  infinite is refused and cleared on load.
- **Save repair:** on the first load by v0.35.1, any stat stuck at the 10000 cap goes back to the player's highest
  believable stat (at least 10). It runs once per player (`StatsRepaired` in the save), so a later
  `/noirm stat ... 10000` cheat stays.
- **Hōzuki hydrification works anywhere, with a body-water meter** (owner request and decision): each liquefied dodge
  spends body water (10 of 100) and 0.5 chakra; the chance is 75% while the meter is over half, then fades with it
  (being wet adds back half); an empty meter means no hydrification. It refills by drinking a water bottle (+40),
  swimming (+8/s), rain (+3/s) or slowly anywhere (+0.25/s). A blue **Body water** bar on the HUD, only for players
  with Hōzuki blood (born or implanted). NPC Hōzuki have no meter: ~45% dry, 75% wet, 2 chakra a dodge. Config rows
  in docs/TUNING.md (`clans.*`).
- Tests: `DownedGameTests.anExecutionTrainsNothingAndInflatedSavesAreRepaired`; the Hōzuki clan test now checks dry
  dodges, more when wet, chakra spent, and none without chakra;
  new `hozukiBodyWaterDrainsAndRefills` (a dodge drains the meter, an empty meter means no dodge, water/bottle/time refill).
## 2026-12-09 — NOIRM v0.17 (= v0.35.0): Orochimaru, the Snake Sannin (branch `claude/wave-orochimaru`; protocol 47, no new packets)

Brief and numbers: [`WAVE_OROCHIMARU.md`](WAVE_OROCHIMARU.md); research and design: [`masters/orochimaru.md`](masters/orochimaru.md)
and the owner's research brief [`masters/orochimaru_research.md`](masters/orochimaru_research.md).

- **Hidden labs** (`noirm:snake_hideout`, rare and remote, `/noirm orochimaru hideout` builds one): a ring of shed
  skins round a mossy hatch, 14 blocks down to corridors, a tank lab, barred cells, his study (a rare-sample chest)
  and a snake pit; ambient PG lab horror; villagers' rumours of missing ninja point the way; **Kabuto** at the hatch,
  the **Sound Four** as guards, Orochimaru in his study.
- **The Dark Bargain:** a three-question interview he remembers and uses in later lines, then two doors: the **Mark**
  (Heaven or Earth; a 40 s fever in the downed pose with a breathing minigame; failure = 3 days weaker, never death)
  or **his snake ring** and a sealed scroll you may or may not open.
- **10 chapters after the test (12 with it), no rank gates:** Shed Skin (a new evasion), Hidden Shadow Snake Hands,
  Striking Shadow Snakes, the snake contract, the Kusanagi (a new blade, drawn from a seal), Cell Studies, the
  Five-Pronged Seal, "hand over a subject", the Hashirama procedure, Edo Tensei, the mind fight, the Eight Branches.
- **The Curse Mark:** level 1 (marks spread on your skin, +15 % damage and speed, chakra erodes), level 2 (ash-grey
  transformation, burst, then exhaustion), takeovers at low health or high hatred (your aim is dragged and you
  strike), sealing by Kakashi, Jiraiya or Uzumaki blood, and **surprise takeovers and whispers while he lives in your
  Mark**.
- **Cell Studies** (six trade-offs, undoable after graduation), **Edo Tensei** (raises the last ninja you beat or a
  fallen crew mate for 10 minutes; **−6 % max health for good each use**, heat, the Leaf's anger), **Kabuto** as a
  medic crew mate who improves implant odds, his **procedure** for the next implant.
- **The mind fight** (Living Corpse Reincarnation) in a new genjutsu scene: echoes of your interview, three pillars,
  the White Snake round your Mark. Win: Snake Sense, XP, an upgraded Kusanagi. Lose: days of stat loss and he lives
  in your Mark.
- **The boss, "Orochimaru, the White Snake":** the Host (shed skin when hit from behind), the Ritual (battle snake,
  reanimated ninjas, Five-Pronged Seal), the True Form (a giant white snake that is his body, poison mist, Eight
  Branches), the Last Skin (he flees and concedes when caught). Weak to insects and cold.
- **Snakes** (`noirm:snake`, own model and slithering renderer; wild, partner, battle, giant, white), his look
  (pale, long black hair, yellow slit eyes with purple markings) and a **wearable outfit** (tunic with the purple rope
  bow and arm warmers, trousers, bandaged shins).
- Rivalry: Jiraiya and Tsunade refuse his pupils; Leaf villages charge 20 % more and watch you; Sound-marked heat.
- 21 new game tests (`OrochimaruGameTests`).

## 2026-12-03 — NOIRM v0.16 (= v0.34.0): Jiraiya, the Toad Sage (branch `claude/wave-jiraiya`; protocol 47, renumbered after the DNA wave; no new packets)

Brief and numbers: [`WAVE_JIRAIYA.md`](WAVE_JIRAIYA.md); research and design: [`masters/jiraiya.md`](masters/jiraiya.md).

- **Jiraiya roams the world's hot springs** (a village onsen, found by its steaming grate; `/noirm master hotspring`
  builds one), 4 days at each before moving on; villager rumours name the town he's at now, or the nearest village.
- **His pupil test, "Impress me", in three acts:** make him laugh (pick the most absurd of three clickable lines, or
  give a gift he likes), survive 90 s of his tadpole toads while he reads, and collect 5 stories from villagers in his
  research notebook. Failing an act means tomorrow.
- **11 chapters after the test (12 with it), no rank or stat gates:** the Rasengan in three minigames (water balloon,
  rubber ball, paper balloon: a timing meter on the action bar; clones widen the last window), the Five-Elements Seal
  and Unseal, Toad Oil Bullet, Wild Lion's Mane, Toad Mouth Trap, signing the toad contract, Mount Myōboku, Toad Sage
  Mode with the elders, Swamp of the Underworld, Frog Kata, Barrier Encampment, the spy network, Big Ball Rasengan.
- **Unique mechanics:** toad letters (written books with live intel: hunters on your trail, sent before the ambush; the
  war front; where other masters are), writing his novel with him (choices give a book whose tone gives a small
  passive; Kakashi loves it), Frog Kata's growing reach, toad oil as the Sage crutch, the elders' whack, the
  hot-springs twist (regeneration, and a caught-peeping scene), the transformation charm (disguise).
- **A reusable summon system** (`data/noirm/summons/`, `com.noirm.summon`): sign a contract scroll in blood, the
  chakra you put in picks the size (small messenger, medium partner, large battle toad, rare giant chief), reverse
  summoning to the contract's home (Myōboku's elders' seat, or a pocket seat in other world types) and back.
- **A permanent toad partner** like the hound: a name, levels 1–10 capped by your bond with Jiraiya, a mood (feed
  it sweets, praise it; a sulking toad won't fight), knocked home instead of dying, and the **Toad Oil Flame Bullet**
  combo (its oil + your fire: +50 %).
- **A real toad model** for every toad (`tools/beastgen/gen_toad.py`, `docs/entities/toad.md`) with an animated
  renderer (hops, breathing throat, croaks, tongue, spit, stomp, moods); the vanilla-frog placeholder is gone.
- **The late arc's set-up:** the last chapter ends with "go with him" or "stay"; he leaves for the rain village, a last
  letter comes, then "To be continued". The outcome is kept (`late_arc`) for the Pain wave. `/noirm jiraiya return`
  brings him back.
- **Boss version:** the Showman (distracted openings), Toad Duo (a battle toad, Toad Mouth Trap), Sage (Big Ball
  Rasengan with a tell). **Graduation:** "Disciple of the Toad Sage", the Toad Sage outfit (horned headband with 油,
  red haori, olive kimono trousers, geta), his scroll (summons 20 % cheaper), the dedication page.
- Framework additions any master can use: `choice` steps, per-master story flags, hot-spring homes, away-on-errand,
  talk/gift/arc/boss hooks. Commands: `/noirm summon ...`, `/noirm jiraiya ...`, `/noirm master hotspring|choose`.
- Tests: `JiraiyaGameTests` (21). Full suite once on a fresh world: 725/728; the two flaky ones passed alone, and the
  third (`wardsBuildTheSameVillageAsTheCore`) depends on the world seed (worldgen untouched here).
## 2026-12-03 — NOIRM v0.15 (= v0.33.0): clan DNA and Hashirama cells (branch `claude/wave-dna`; protocol 46)

Brief and design: [`WAVE_DNA.md`](WAVE_DNA.md) ("Design as built"). Every number is a `dna.*` config option (`TUNING.md`).

- **DNA samples:** sneak + use a **sample kit** on a downed clan ninja (purity by rank, D 35 % … S 95 %), or a 5 % drop
  when you kill one. Open samples spoil in 3 in-game days; a **sample jar** or the **gene lab** stops the clock.
  Rare samples (and very rare Hashirama cells) in dungeon and temple chests, plus hook tables for hidden labs and
  Senju remains.
- **Implants:** the clan's full perks and its canon drawbacks (drawbacks at once, good perks 20 % → 100 % over 5
  days), clan jutsu learnable at once and learned at full expression. No eyes. Rejection rises with every blood you
  carry, impurity and incompatibility (Senju–Uzumaki and Hyūga–Uchiha related, Senju–Uchiha rivals), and falls with
  medical skill (pharmacology, medical jutsu, Medical Power, CTL), the lab and a medic crew mate. Rejection: 3 days of
  weakness (milk won't help).
- **Genetic load:** past a threshold (raised by medicine) stat flickers, chakra hiccups and rejection flares.
- **Hashirama cells:** survival 8 % base + Senju/Uzumaki blood, vitality, medicine, the lab; failing kills you (half
  the time as a tree). Survivors get Wood Release, +30 health, regen, chakra ×10, less Mangekyō strain, cheaper
  Izanagi, regrown limbs, and a takeover that grows unless CTL/WIL hold it or a **limiter seal** (Uzumaki or a
  sealer) does; wood grain creeps over the skin (a new skin layer); at 100 you become a tree.
- **World:** harvesting is desecration (witnesses turn the village hostile for a day, merchants refuse you, crew
  mates lose respect); foreign blood adds hunter heat; a masked **black-market dealer** turns up at night now and then.
- **Gene lab** block (craftable): stores and purifies samples, runs the implant as a three-beat timing minigame.
- `/noirm dna` (status, odds, cheats for testing). Room left for the Rinnegan path (`Genome.rinneganPath`).
- Tests: `DnaGameTests` (17).

## 2026-12-03 — NOIRM v0.13 (= v0.31.0): the biome beauty pass (branch `claude/wave-biomes`; no packet changes)

Brief and numbers: [`WAVE_BIOMES.md`](WAVE_BIOMES.md) ("As built"). **New chunks only:** explore new land or start a
new NOIRM world to see it.

- **Every NOIRM biome has its own landmarks, with open ground between them.** Fire: ancient trees on buttress roots
  with level limbs you can run along, light gaps and hanging vines, mossy fallen logs, mossy banks, fewer small trees,
  and a new mossy **Fire river** biome. Wind: oases with palms and reeds, wind-carved arches, capped hoodoos, and
  **sandstorms** now and then (a look only). Mist: stilt-hut ruins (sometimes with a chest), old docks, mangroves in the
  shallows, reeds and lily pads. Lightning: storm-scarred spires with white bands, fulgurite glints and ledges winding
  up, fulgurite veins, ledge paths across steep slopes, scorched rock. Earth: huge spires, natural stone bridges,
  crystal and ore veins in the cliffs, gravel valleys.
- **Mount Myōboku is less crowded:** about one landmark per four chunks (was about three a chunk), with meadows
  between; its open ground went from 80 % to 98 %. Every biome's open ground went up (see the brief's table).
- **Walkable by rule:** a `noirm:landmark` placement keeps a biome's landmarks in separate cells (never in neighbouring
  chunks), and `noirm:clear_of_plan` keeps features off roads and village grounds.
- **Still quick:** chunks cost about 2 % more to generate (budget 10 %).
- Tests: `BiomeBeautyGameTests` (6 tests) on real chunk patches generated off to the side (`LandSandbox`): every
  landmark builds in its biome, open ground per biome, Myōboku above 92 %, mangroves on the Mist coast, roads stay
  open, the landmark rule's spacing, sandstorm timing, and the generation-time check. Full suite on a fresh world: 702/702.

## 2026-12-03 — NOIRM v0.12 (= v0.30.0): the feel fixes (branch `claude/wave-feel`; protocol 44, no packet changes)

Brief and design: [`WAVE_FEEL.md`](WAVE_FEEL.md) ("As built").

- **More health for everyone, scaling fast:** 30 + 3.5 per vitality point above 10 + a rank bonus. 15 hearts at the
  start, ~45 as a chūnin, ~90 as a jōnin, 200+ fully trained. Ninjas use the same curve (+20), tailed beasts ×3.5,
  and max health can now pass vanilla's 1024. Heals and the world's own damage (falls, fire, lava) keep their share of
  the bar; blows don't, so fights between equals last 1.5× longer at the start and 3–6× longer from jōnin on.
- **A NOIRM health bar** (top left, with numbers) replaces vanilla's hearts; `healthBar` in `noirm-client.toml`.
- **Spars adapt to you:** a master fights at min(their own stats, yours × 1.1–1.25), and no blow in a spar takes more
  than 12 % of your health. The real boss fight is unchanged.
- **No rank, stat or mastery gates on masters:** every lesson is earned with a short trial (drills, field tasks,
  spars, errands, waits). Asking for a lesson starts it; passing it teaches you. Anyone can spar with a master.
- Health is saved with the player (logging in no longer drops you to 20). Vitality XP counts per point of the old bar.
- Simulator: a "Health and fight length" table (old → new), longer fights cost play time, the Stone Hermit's trials.
- Tests: `FeelGameTests` (4), `MasterGameTests.lessonsAreEarnedWithTrials` and `noLessonHasARankStatOrMasteryGate`;
  old gate tests rewritten.

## 2026-12-03 — NOIRM v0.11 (= v0.29.0): the NOIRM world, part 1 (branch `claude/wave-worldgen-1`; protocol 44 after merging v0.9 and v0.10; no packet changes of its own)

Brief and design: [`WAVE_WORLDGEN.md`](WAVE_WORLDGEN.md) ("WG-1 as built"). **New worlds only:** existing worlds keep
generating as before.

- **A NOIRM world type, the default on Create World** (vanilla types still one click away; config
  `world.noirmWorldDefault`). Our own generator in the mod jar, no library mods. Vanilla caves, ores, mineshafts,
  strongholds and the End portal stay; vanilla villages are gone (ninja towns replace them).
- **Procedural lands about 4,000 blocks across**, each a great land of a kind (Fire, Wind, Water, Lightning, Earth,
  shuffled per seed, never two alike side by side), with small **neutral lands** between them and natural **borders**:
  mountain ranges (with a pass on the road), rivers (with a bridge) and sea straits (with a sand bar).
- **Nine new biomes** with their own sky, fog and water colours and terrain: Land of Fire forests and giant tree
  groves (rivers, cliff terraces, giant broadleaf trees), Wind dune seas and red canyon mazes with mesas and rock
  stacks, Mist isles and sea (the fog closes in), Lightning peaks (jagged mountains, needles, lightning flashes over
  the peaks), Earth rock wastes (buttes, rock spires, boulders). Some vanilla biomes are blended in.
- **Planned settlements:** every great land has **one hidden village** in its own look (Leaf, Sand, Mist, Cloud,
  Stone), on levelled ground with its setting (a cliff behind the Leaf, a canyon ring round the Sand, a moat round the
  Mist's island, peaks round the Cloud, a rock wall round the Stone); 12-15 towns and 150-170 outposts per land
  (about twice as many as a plain world really managed); **checkpoints** where roads cross borders. The ground is
  levelled for each one, so the old "only on flat land" problem is gone.
- **Roads:** dirt roads (sandstone in the deserts, gravel in the hills) link every place in a land and the lands to each
  other, with plank bridges over water. Half the wild groups now turn up on roads as travellers or patrols (config
  `world.roadTravellers`), and wild groups near a road walk along it.
- **Mount Myōboku**, the first sage land: rare but several per world (about one land in three), huge (600-850
  blocks), with big lakes, curved sandstone horns and arches pitted with holes, tall thin waterfalls, giant leaf
  plants on curved stalks (new blocks with our own textures) and giant red mushrooms. **Myōboku toads** are very rare
  (placeholder: a big frog). The **elders' seat** in its middle is the hook for the masters wave
  (`/locate structure noirm:myoboku_elders`).
- **Fixed test `wardsCoverTheHiddenVillage`** (failed on about 14 % of world seeds): it asserted that no ward stands
  just past a hidden village's edge, but hidden villages may sit 31 chunks apart on one axis, so that spot can be
  inside the neighbouring village (407 of seeds 1-3,000, every failure that case; the placement itself was right). It
  now checks 25 seeds, including three with a close neighbour, and requires a ward past the edge exactly when a
  neighbour reaches there.
- Tests: `LandWorldgenGameTests` (11 tests, quick runner word `land`); full suite 696/696 twice after merging main (v0.9 and v0.10). Spawn area in a fresh world: 22.5 s (NOIRM)
  vs 15.7 s (vanilla), the difference being the villages, roads and giant features built near spawn.

## 2026-12-02 — NOIRM v0.10 (= v0.28.0): the canon masters, part 1 — the apprenticeship and Kakashi (branch `claude/wave-masters-1`; protocol 44)

Brief and design: [`WAVE_MASTERS.md`](WAVE_MASTERS.md) (section "Part 1 as built"); Kakashi's research:
[`masters/kakashi.md`](masters/kakashi.md). Built on v0.9 (the combat evasion wave).

- **The apprenticeship.** Canon masters now have a long journey: a **bond** with five tiers (stranger, acquaintance,
  student, disciple, successor) raised by talking once a day, **gifts** (each master loves, likes and dislikes things;
  crouch and right-click them with an item), lessons, spars and homework. **Lesson arcs** are chains of steps that wait
  for you: drills on our existing controls (tree climbing, water walking, sprinting, the leaf), world tasks, errands,
  spars that get harder with each arc, story talks and waits of a few in-game days. **Shadow clones speed up drills**
  (×1.8 per clone), at a fatigue cost, and the master comments on it. After each spar **the master's eye** names a
  habit and sets homework for a bonus. **Graduation**: a title, the master's outfit and a final gift. The classic
  masters (Guy, Rensai, Tsubaki, the Stone Hermit, Shibi) work as before.
- **Masters in the world.** Each canon master exists once per world and keeps a routine. **Villagers drop rumours**
  that lead to them. **Rivalry** is a data list (a pupil of a rival is refused). They **come to help** a pupil who is
  downed, ambushed by hunters or joins a war (more often the deeper the bond), fight beside you and revive you. They
  **can be fought for real**: hit one twice and it's a legend-tier boss fight with a boss bar; killed, they come back
  after some days with a grudge (no lessons for a while).
- **Kakashi, the Copy Ninja.** At the memorial stone on Leaf-style villages' training grounds, in the early morning,
  always late (with excuses). **The bell test**: alone you fail by design; you pass if a teammate (shadow clone, crew
  mate, hound) takes a bell or if you give your bell to a teammate. 12 lesson arcs: chakra in your feet, speed, the
  ninken pack, Chidori, the Lightning Clone, an Earth trick (Headhunter), teamwork (perk Team Tactics), nature training
  his way, Raikiri, the bells again, and for Sharingan users copying mastery and Kamui. New jutsu: **Lightning Blade**
  (Raikiri), **Lightning Clone** (bursts when struck), **Summoning: Ninken Pack** (tracks and pins down).
  **Chidori and Raikiri can now be countered**: without an active Sharingan, a target guarding or dodging turns the
  charge aside and the caster is left stunned. Graduation: "Disciple of Kakashi", the Copy Ninja outfit (forehead
  protector with mask, flak vest, trousers, sandals) and **his father's white chakra sabre** (a tantō that channels
  lightning). New items: the joke novel (his favourite gift), the training bell, the master's letter. As a boss: Chidori,
  Raikiri, Lightning Clone, Headhunter, substitution logs, and his ninken at half health.
- **Screens.** The master screen shows your bond, the arc and step you're on, and homework. The Handbook's Masters
  chapter lists your masters: progress, likes and gifts, lore unlocked by bond (also `/noirm master journal`).
- **Config** (`[masters]`): `roaming`, `spawnChance` (0.15), `lessonSpeed` (1.0), `bondSpeed` (1.0), `aidChance`
  (1.0). Commands: `/noirm master journal | bond | arc | step | memorial`.
- **Protocol 43 → 44** (the master screen's info grew, and a new Handbook journal packet).
- Tests: `ApprenticeGameTests` (bond tiers, arc steps and waits, clone acceleration, the bell test both ways, lesson
  gates, the boss's death, return and grudge, graduation rewards, rivalry, homework, aid, the ninken pack, the
  lightning clone).
## 2026-12-02 — NOIRM v0.9 (= v0.27.0): the combat evasion wave (branch `claude/wave-combat-evasion`; protocol 43)

Brief and design: [`WAVE_COMBAT_EVASION.md`](WAVE_COMBAT_EVASION.md); how it works and how to add an evasion:
[`COMBAT_DESIGN.md`](COMBAT_DESIGN.md), last section; skill `add-evasion`.

- **Evasions, picked by context.** The dodge key no longer does one fixed dash. 14 evasions are JSON files
  (`data/noirm/combat/evasions/`) with their own motion, i-frames, perfect window, cost, cooldown, look, context, who may
  use them and follow-ups. The server reads what you're doing and the highest-priority match goes off: **roll** (the
  fallback: your style's own dodge, unchanged), **forward step** (into a dash strike), **backflip** (hold S), **circle
  step** (locked on + sideways: orbit the target), **wall kick** (dodge into a wall), **air step** (once per jump),
  **slip** (dodge as a hit lands: barely moves, 5-tick perfect window, 20-tick counter), style evasions (**Drunken
  sway**, **Iai draw-step** into a near-instant draw, **Wind Step gale step**, **Crane leap**), and ninja evasions
  (**sneak + dodge**: the **Substitution** if a hit is landing, else the **Body Flicker**; **guard + dodge**: the Hyūga
  **Rotation**), paying their jutsu's chakra and cooldown. NPCs use the same system and now evade just before the hit.
  The client sends "S held" with the dodge (protocol 42 → 43 after merging v0.8).
- **Struggles.** Two heavies meeting at the same moment, a blade lock, or two strong jutsu of close power lock both
  fighters for up to 2 s: mash attack (a steady rhythm pushes more), NPCs push by power. The winner knocks the loser
  back and staggers them; a tie throws both back; in a jutsu struggle the winner's jutsu flies on. A HUD bar, sparks,
  grinding, shake. Numbers: `data/noirm/combat/struggle/rules.json`. One new packet.
- **Enemy tells.** Ninjas of class B and up, legends and tailed beasts flash a tell before big blows and their wind-up
  is at least the tell (6–12 ticks, longer on easy, shorter on hard): a white glint and a bell = parryable, a red glint
  and a low hum = unblockable (only a dodge works). Guard breakers tell red; the tailed beast's slam is red, its claws
  white (`tell` in move JSON).
- **Pattern memory.** Ninjas remember your openers, two-move strings and spammed jutsu; repeats build up (faster for
  stronger ninjas), and fade 8% a second. Once read, they react to it much more often (a parry or a timed slip), dodge
  that jutsu as you cast it, and you see "<name> has read your pattern!".
- Tests: `EvasionGameTests` (15: data, context, a real slip, frames and windows, follow-ups, Substitution and Body
  Flicker, NPC picks, struggle win, tie and heavies meeting, tells and the unblockable slam, pattern memory).

## 2026-12-02 — NOIRM v0.8 (= v0.26.0): the downed polish (branch `claude/wave-downed-polish`; protocol 42)

Brief and design: [`WAVE_DOWNED_POLISH.md`](WAVE_DOWNED_POLISH.md).

- **A visible crawl pose.** A downed player lies face down and crawls (arms reaching forward in turn, legs dragging),
  drawn by our own animation engine; everyone around sees it. The hitbox shrinks to the crawling height (0.6 blocks).
  Crawling is at sneak speed (the old heavy slowness is gone). A beaten (yielded) ninja lies down the same way, with
  the same small hitbox, and crawls slowly away from whoever beat it. One new packet (protocol 41 → 42).
- **Carrying the downed to safety.** With enemies within 16 blocks, a rescuer that reaches you (crew mate, resident,
  neutral ninja, a great hound on its back) **picks you up** and runs away from them; once nobody hostile is near for
  3 s it puts you down and you get up (wounded, as before). With no enemies near they revive you on the spot as before.
  **Another player** picks you up with sneak + use (sneak 1 s to put you down). The carrier walks 35 % slower and
  can't attack; **one hit of 6 or more** on the carrier drops you (still downed). Your bleed-out clock stops while
  carried. **Beaten enemy ninjas** are carried off by their group mates the same way, and get back up when safe.
  Poses: the carrier holds the body across the shoulders, the carried hangs limp. Config: `downed.carryMaxSeconds`
  (30), `downed.carryDropDamage` (6).
- **War XP ×5** ("born in war: very strong or dead young"). `events.warXpMultiplier` defaults to 5; the event cap went
  from ×5 to ×10 (config range 1–10). Your own bonuses (training weights, a stronger opponent, the training-speed
  config) still multiply on top. *An existing `config/noirm-common.toml` keeps 2: delete that line to take the new
  default.*
- **Fame and fear.** Every ninja you (or your crew or hound) kill raises your heat by `hunts.famePerKill` × (1 + its
  class: D 1 … S 5), fading by 1 per `hunts.fameFadeMinutes` (5) of play, at most `hunts.fameMax` (30). Shown as
  "fame and fear +N" in `/noirm hunt`. Hunts still depend only on heat.
- Tests: the prone pose and hitbox (players and ninjas), carried → safe → revived, a hard hit drops the body, an ally
  carries a beaten ninja off, war ×5 (and room above it), fame rising, capped, fading.

## 2026-12-02 — NOIRM v0.7 (= v0.25.0): hunter squads, the Ninja War, more villages, the downed system (branch `claude/wave-squads-wars`; protocol 41, unchanged)

Brief and design: [`WAVE_WORLD.md`](WAVE_WORLD.md). (The brief asked for v0.24.0, but the Shukaku release already uses
that number, so this is v0.25.0.)

- **Hunter squads.** You have a **heat** score (`/noirm hunt`): your class, rank, bounty, loud chakra, a tailed beast,
  special eyes, hunters you killed, and time since your last hunt. With enough heat a **scout shadows you** (hidden;
  rustling, "you feel watched", a glimpse on a ridge; the Byakugan, the sensor perk and your hound reveal it). Kill it or
  drive it off before it reports and the hunt is off. Otherwise it **studies your fights**, and a squad prepared
  against your nature (Water hunters for a Fire user…) and your Sharingan (they avoid your eyes) **ambushes** you at a
  bad moment: night, hurt, low chakra, or mid-fight. A whistle and smoke warn you 3 s before; then they encircle you
  with smoke, wire and an explosive tag. Ryo per hunter, a chance of a style scroll; survivors come back with more.
- **World events.** The **Ninja War** about every 2.5 hours of play, for 3 in-game days: two villages fight along a
  front, squads keep arriving, a boss bar keeps score. Join a side (sneak + use on a Kage, patrol or guard, or
  `/noirm event join`), or stay neutral and be attacked by both. **Combat XP ×2.** At 40 points or ¾ of the time the
  losing side's **Kage** comes: beat it to win (1,500 ryo for the winning side). Between wars: **border skirmishes**,
  **rogue uprisings** (3× the rogues and a warlord) and **tailed-beast rampages**. `/noirm event status|start|stop|join`.
- **Villages much more common:** they no longer need flat land (the slope limit is doubled; the builder levels the
  site), and outposts (~every 270 blocks), towns (~600) and hidden villages (~1,000) are spaced on their own, in more
  biomes. Only new chunks change: explore new land or start a new world.
- **More wild ninjas:** about one group every 2.5 minutes (was 4); up to 3 groups and 8 ninjas near you. An existing
  config file keeps the old caps: delete `maxGroupsNear` and `maxNinjasNear` from `config/noirm-common.toml` to take
  the new ones.
- **Downed instead of dead:** at 0 health you collapse and crawl; 45 s to be saved. An enemy standing over you for 2 s
  finishes you (hit it to stop it); a friend beside you for 3 s gets you up (crew and hound come running; village
  people, neutral ninjas and sneaking players help); or get yourself up (sneak) with Uzumaki vitality, a medical jutsu,
  Resolve, or a pill. You're wounded for 3 minutes after; downed again while wounded is death.
- **Downed enemies:** a ninja who yields to you can be **executed** (hit it), **spared** (sneak + use: it flees) or
  **recruited** (use, as before).
- Config: new sections `[hunts]`, `[events]`, `[downed]` (docs/TUNING.md). 18 new game tests.
- **Skills** for cheaper sessions: `release` (it was listed but missing), `wrap-up`, `start-wave`, `add-config-option`,
  `add-encounter`, `add-player-data`, `village-worldgen`; `game-tests` gained the test-player and stale-world notes.

## 2026-12-02 — Giant Shukaku from the reference workflow (branch `claude/wave-shukaku`, PR #10)

- **Reference-reading skills** (owner): `noirm-reference-reading` (the method), `noirm-ref-part-map` (map the parts in
  every image, then compare part by part) and one checklist per kind of subject (`noirm-ref-creature`, `-gear`,
  `-weapon`, `-vfx`, `-place`). `noirm-entity-design` and `noirm-entity-textures` now work with them, and a clay
  blockout check-in with the owner is required before any detail. The owner's critiques are kept in
  `noirm-ref-creature`. Images stay local in `refs/` (git-ignored, copyrighted).
- Tools: `tools/models/refmap.py` (part maps and a part-by-part diff table), `tools/models/refcompare.py` (outline
  overlay from each reference's camera), `preview.py --flat` (clay) and `yaw:pitch` views.
- **Giant Shukaku rebuilt on the approved blockout** (`tools/beastgen/blockout_shukaku_giant.py`, reused by
  `gen_shukaku_giant.py`, 911 cubes):
  - a body wider than tall, a flat face, big bent muscular arms;
  - hands with a palm and four curled, spread fingers plus a thumb;
  - a tail three body-widths long and thicker, rising far above the body.
  - The paint: the black eye mask with blue triangles, blue-lined ears, jagged teeth, scales with eye-shaped marks,
    dark claws.
- In game the **body** stands 60 blocks tall (the tail rises higher). The hitbox, paw, mouth and claw points are
  re-measured.
- **The tail carries his momentum** (owner): it leans back when he goes forward, swings away from a sideways step,
  streams up when he drops, and swings past rest when he stops. This adds to the turn lag and the wandering. The
  22-segment tail spreads the same bend over more joints.

## 2026-12-02 — Giant Shukaku and the outline rule (v0.24.0, branch `claude/wave-shukaku`; protocol 41, unchanged)

- **Outlines only on what matters** (owner): textures no longer ink every cube edge; only eyes, mouth, nose, ears,
  claws, markings, fur tufts and a few real form edges. A thin silhouette outline is drawn by the renderer
  (`BakedBbModel.renderOutline`, an inverted hull). The rule is in ART_STYLE.md and the textures skill.
- **Giant Shukaku, about 60 blocks tall**, now the default One-Tail (`creatures.shukakuSize` 22; below 6 = the
  partner-sized prototype; the key was renamed from `shukakuScale` so saved values don't hide the giant).
  - Its own model, rebuilt from the owner's references: a round egg body with a sunburst belly, a small head with an
    almost flat face and a wide jagged mouth, long muscular arms, haunches with clawed feet, and a huge fan tail of
    pointed scales curling over the back. 663 cubes, `tools/beastgen/gen_shukaku_giant.py`.
  - The shared painter `tools/beastgen/beastkit.py`: round masses from slices, tapered limbs, cut-out scale cards,
    texture density per cube.
  - The model file can store a mass's shape (`noirm_form`, read by `BbModel`), so the game lights sliced masses with
    smooth normals.
- **A boss** (`entity/BeastGiant`): a boss bar and 6× health (900). It walks without pathfinding, its feet following
  the ground. It tramples trees and plants, which grow back. Its footfalls shake the camera and it stomps when angry.
  - A claw slam lands where you stood when it raised its paw.
  - The Drilling Air Bullet fires wind balls that fly to you and burst in craters.
- **The tail moves like a real tail, in every direction:**
  - seeded side-to-side and up-and-down wandering, at a pace set by the mood;
  - S-waves travelling down it, with springs carrying the motion to the tip;
  - a slow twist, tip flicks, and streaming back in a charge.
- Tests: 2 new giant game tests, and the beast tests updated for a giant One-Tail. The targeted run was green (26/26)
  before the last model passes. At the owner's request, the final face, arm, tail-motion and smooth-normal changes
  were not re-tested, and the full suite was not run.

## 2026-11-26 — Shukaku, the One-Tail (v0.23.0, branch `claude/wave-shukaku`; protocol 41, unchanged)

The first creature made with the three creature skills (a test of them, the owner's request).
- **Shukaku** replaces the zoglin look for beast #1 only (the other eight keep the placeholder). Our own Blockbench
  model (`models/bb/shukaku.bbmodel`, 34 bones, 83 cubes) and ink-style texture + glowing eyes (768 px, 64 px/block),
  all drawn by `tools/beastgen/gen_shukaku.py`. Brief with verified canon anchors: `docs/entities/shukaku.md`.
- **A beast (owner's reference notes):** hunched and top-heavy on all fours, long arms as front legs, a huge tail of
  sand plates arching over its back, swirl/stripe markings and black eye patches, sandstone grain. It walks in
  diagonal pairs, gallops when it charges, prowls in circles around its prey, and rears up only to roar, swipe or drum.
- **Alive:** moods (calm, alert, angry, manic, tired, subdued) synced from the server and blended into posture; planted
  paws and body bob; breathing, seeded blinks, ear flicks; eased head look; spring-driven tail; hurt rock;
  idle habits (sniffing the ground, shaking off sand, cackling, yawning) as AI goals; a rearing roar when it turns
  angry; sand pouring off it, a sand cloud when it lands; an arrival puff and scale-in. Two Blockbench clips (`drum`, `laugh`) the owner can edit.
- **Signature move:** the Drilling Air Bullet: it drums its belly twice (a 14-tick wind-up you can hear), then fires
  three wind bullets (`futon/vacuum_bullets`). Shukaku has wind affinity.
- **Size:** hitbox 1.35 × 2.3 × `creatures.shukakuScale` (new config, default 1.3: about 3 blocks tall, 4 long).
- **Code:** `TailedBeast` gains a synced mood and action for every beast; `entity/BeastIdleGoal`;
  `client/model/CreatureRig` (shared creature maths) and `client/beast/ShukakuRenderer` + `ShukakuMotion`;
  `BakedBbModel.animate(name, seconds, weight)` for blending clips. 4 new game tests (`ShukakuGameTests`).
- **Skills improved** after using them (see the PR): the canon anchors, a "no owner in the loop" rule, reuse an existing
  entity, rotation signs, the every-other-tick goal gotcha, config reload, the template script and `CreatureRig`.

## 2026-11-26 — Creature skills (branch `claude/entity-skills`)

- Three new skills for making living creatures (summons, tailed beasts, bosses), used in order:
  `noirm-entity-design` (canon research, manga first; bone tree, scale, moods, idle life → `docs/entities/<id>.md`),
  `noirm-entity-textures` (`.bbmodel` + 64 px/block ink-style texture and glow mask from `tools/beastgen/`),
  `noirm-entity-animation` (vanilla procedural animation on `BakedBbModel`, moods, idle AI, configurable scale,
  multi-part hitboxes, glow, aura, summon smoke, LOD). Docs only; no code changed.

## 2026-11-26 — NOIRM v0.5 (= v0.22.0): the Hyūga wave (PR #6; protocol 41)

The owner's brief (`docs/WAVE_HYUGA.md`): make the Hyūga the Leaf's strongest clan without building anything new.
- **Clan perks:** TAI +3 → +5, SPD +1 → +2, CTL +6 → +12, Gentle Fist +100% → +150%, CTL/taijutsu training → +100%,
  perception +30% → +60%, sensor 32, posture +30, melee +25%, genjutsu resistance +50%, mastery −20% removed; new perk
  keys **`parry_window`** (+50%) and **`guard`** (+30%). NPCs get those two at half (`Perks.NPC_COMBAT_SHARE`).
- **Byakugan:** free to keep open; sight 40 → 64 (+3/CTL, max 256); x-ray 8 → 12 (max 32); blind spot gone at CTL 45
  (was 60). **Gentle Fist:** posture ×2.2, guards stop nothing, internal damage 80%, 4 points per hit (+1 per 10 CTL),
  seal 20 s, Twin Lion Fists ×3; wider aim cones for the palms and Air Palm (the eye guides the palm).
- **Chakra-free techniques:** new jutsu JSON flag `"chakra_free": true` (no cost, no Reserves gate, power from
  Taijutsu, no clan `jutsu_power` penalty) on all five Byakugan techniques.
- **Mastery up to 10:** new jutsu JSON key `"max_mastery"` (default 5 = the old ceiling). Levels 6–10 take 250–1150
  casts, +10% power and −4% cooldown each, plus per-level technique gains (Rotation radius and length, palm points,
  Air Palm reach, Lion Fists length). The jutsu screen shows "Lv 7/10". Old saves keep their ★. Unlocks: Air Palm ★2,
  Twin Lion Fists ★3, 128 Palms ★5.
- **Tooling:** `python3 tools/dev/protocol.py check [base]` warns when PROTOCOL_VERSION isn't above the base branch's.
- **Gentle Fist arts (owner's mid-wave addition):** targeted tenketsu (legs slow, arms weaken, chest drains),
  organ strikes (internal bleeding), chakra burst (breaks seals), reopening one's own points, palm parry (turns
  projectiles back). Numbers in `data/noirm/gentle_fist/tuning.json`.
- **Byakugan lag fixed:** silhouettes capped to the nearest 20, others drawn as a one-quad core, targets cached per
  5 ticks, x-ray scanned a slice per tick (a ~19 ms one-frame spike → ~1.6 ms per tick over 12 ticks).
- 10 new game tests (`HyugaWaveGameTests`, `GentleFistArtsGameTests`).

## 2026-11-26 — NOIRM v0.4 (= v0.21.0): the tooling wave and the clones-and-training wave (PRs #3, #4; protocol 40)

The owner's queued requests (`docs/WAVE_NEXT.md`).
- **Shadow clones closer to canon:** split chakra, one-hit pop, memories and mental fatigue, scouting, clones training
  on dummies, Multi Shadow Clone (up to 24), Clone Swap, clone-assisted Rasengan, feints.
- **Training:** clone training (N clones ≈ N× the learning, paid in fatigue), training weights, leaf focus and tree
  climbing drills.
- **Crew mates:** a Sharingan by transplant or awakening; fusion lessons (a Senju mate learns Wood Release).
- **Eight Gates:** no self-damage or screen shake; a time limit from DUR/WIL/TAI/VIT/Resolve; no limit from mid-game.
- **Tailed beasts:** nine spawn eggs, one per beast.
- **Gentle Fist and Byakugan:** internal damage through armour and guards, chakra shut-off, CTL-scaled range, blind
  spot, x-ray, point sight; 128 Palms, Air Palm, Twin Lion Fists.
- **Tooling (no gameplay change):** project skills in `.claude/skills/`, Blockbench models (the Giant Insect is the
  first), an offline model preview, slim docs (`docs/INDEX.md`), a quick test runner, lang and protocol tools, `docs/TUNING.md`,
  GitHub CI and automatic releases.
- 625 game tests green twice; GitHub CI green.

## 2026-11-25 — NOIRM v0.3 (= v0.20.0): creator + Shoji UI, clan clothing, clan boosts, the Aburame (branch `claude/keen-cray-uc2d11`, PR #1)

The owner's v0.3 plan (`docs/WAVE_V03.md`). Shipped on the owner's word while the Aburame were still being finished.
- **The richer creator and the Shoji UI** (`docs/WAVE_CREATOR_UI.md`, `docs/UI.md`):
  - **Creator content:** 38 new 3D hair styles (61 in all), hair dyes, 8 eye shapes, 6 pupils, eye details, brows,
    16 iris colours, 5 builds, muscle levels, 14 skin tones, scars, marks, 12 face paints, 8 tattoos.
  - **Creator layout:** 7 tabs.
  - **The Shoji UI:** every screen and the HUD use black-lacquer wood, dark paper, red hanko seals and brush lines
    (`tools/uigen`).
- **Clan clothing:**
  - **52 wearables:** an outfit for every canon clan, capes with a cloth simulation (they can be sewn onto chest
    pieces), hoods, 9 ANBU masks (sneak+use pushes one aside), flowing gowns and skirts, the cloud cloak and a
    straw hat.
  - **Who gets it:** clan NPCs wear their clothes, and shops have a tailor shelf.
- **Clan boosts** (`docs/CLANS.md`):
  - **Pools:** the Uzumaki pool is about 100× a normal ninja's own (no staged unsealing), and the great clans are
    raised to their canon standing. Regen scales with the pool, NPC pools are capped, and big numbers on the HUD
    are shortened (12.4k).
  - **Rolls:** canon clans are about 80% of rolls for players and NPCs (`data/noirm/clan_odds/canon.json`), and the
    creator gives 5 clan rolls plus 5 separate talent rerolls.
- **The Aburame** (`docs/ABURAME.md`, deep research first):
  - **The colony:** a living colony you can see grow; seal-free insect techniques that spend insects.
  - **Swarms:** swarms of voxel beetles that drain chakra and eat jutsu.
  - **Senses:** female-insect marks, scouts and jamming.
  - **Hives:** hives, breeding and bug collecting.
  - **Shibi:** Shibi's trial.

  Merged as a snapshot; the remaining phases follow in v0.3.1.
- Protocol 38.

## 2026-11-19 — NOIRM v0.2 (= v0.19.0): styles, clans, talents, genjutsu scenes, Body Flicker, Flying Raijin, clan gaps, the Inuzuka hound, v0.19.0 (branch `claude/keen-cray-uc2d11`, PR #1)

The owner's wave (`docs/WAVE_STYLES_CLANS.md`), built by parallel helpers and merged here.
- **Fighting styles** (`docs/COMBAT_DESIGN.md`, "Fighting styles"):
  - 14 new styles. Unarmed: Drunken Fist, Iron Body, Viper, Crane, Mountain, Wind Step, Shadow, Leaf
    Hurricane, Sumo, Monkey. Weapon: Iai, Blade Dance, Bo Wall, Spear Dance.
  - Each has its own stance, guard, dodge, speed and mechanics (feints, armour, counter stance, backstab,
    aerial bonus).
  - Learned from masters, style scrolls and by watching. **I** opens the style picker (moved from Y).
- **Clans that matter** (`docs/CLANS.md`):
  - 26 canon clans with researched perks, 12 clan jutsu and clan styles; generated clans get perk
    packages.
  - Clan tab in the creator; `/noirm me`.
- **Much bigger clan gaps, with drawbacks** (owner's follow-up):
  - **Uzumaki:** chakra pool ×10 a normal ninja's at the same Reserves (×20 as a jinchūriki, about 33× a
    Hatake), strong regen and healing, longevity, sealing ×2, and a Flying Raijin gift. Drawbacks: rough
    control early (costly jutsu, weak genjutsu) and loud chakra (more wild encounters, beasts notice from
    further).
  - **Might/Lee line:** taijutsu training ×4, willpower +8 and ×2 training, stamina +150, Eight Gates at
    half wear, born knowing the Gate of Opening. Drawbacks: jutsu −60%, genjutsu −80%, half chakra, no
    nature.
  - **Every other clan:** deepened the same way, with defining strengths and real weaknesses.
  - **Balance:** raw combat perks are capped (about 1.2–1.3×), and NPCs count them at half. The simulator
    (`--clan`, `--clans`) shows every clan reaching every rank and beating class S.
- **Personal talents** (`docs/TRAITS.md`, `traits/`):
  - 29 talents; 2–4 rolled per character, biased by clan but different within a clan, at most one
    weakness.
  - `/noirm trait`; a sensor radar for Chakra Sensor.
- **Genjutsu scenes** (`docs/GENJUTSU.md`, `genjutsu/`):
  - The victim's own client draws a scene: a false sky, an ink/water/blood floor, crows, phantoms, binding
    hands, the Tsukuyomi negative with its clock, and our own sounds.
  - Breaking out shatters it like glass. Caught mobs act on what they see.
- **Body Flicker, rebuilt** (`jutsu/BodyFlicker`): instant, with a blur and an afterimage, no wall
  clipping, and a flicker-strike against a locked-on target.
- **The Flying Raijin** (`docs/FLYING_RAIJIN.md`, `hiraishin/`):
  - Marked three-pronged kunai; marks by throw, touch and surface. **Y** marks, **X** jumps, **U** cycles
    marks.
  - An instant jump with a yellow flash, the Thunder God Slash, bringing allies, sending jutsu away,
    chains.
  - NPC users; `/noirm spacetime`.
- **The Inuzuka ninja hound** (`docs/INUZUKA.md`, `hound/`): Inuzuka players start with a puppy; Hatake players get a Ninken contract.
  - **Growth:** the hound grows level by level with no fixed stages (its own XP, the bond, your power).
    Size and proportions change smoothly from a big-headed puppy to an adult taller than a horse, then
    level off. Strength keeps rising.
  - **Milestones:** carried on your head or in your jacket (small), Fang Over Fang together and Man Beast
    Clone (lv 6), guard (lv 12), riding and the Two-Headed Wolf (lv 20).
  - **Traits:** 12 (JSON), 2–3 per hound with at most one weakness.
  - **Looks:** 5 breeds, 3 ear and 3 tail types, 6 coat patterns, 16 colours, markings, all rolled at
    bonding.
  - **Smell tracking:** marks hidden enemies and follows the scent.
  - **Food and pills:** foods, bones and a hound ration pill.
  - **Knockout, never death:** a downed hound is knocked out and recovers.
  - **UI:** panel on **O**, a HUD line, `/noirm hound`.
  - **NPCs:** Inuzuka NPCs bring their own hounds.
- **Fixes:**
  - The clan tab's long perk lines shrink to fit.
  - Tests that failed by chance (`genjutsuStunsAWeakerMind`, `despawnRules`, `groupMatesJoinTheFight`, `theApothecaryFillsGrindsAndRefuses`)
    now wait for or retry what they check.
- Protocol 32. 555 game tests green twice in a row.

## Older entries

Everything before NOIRM v0.2 (v0.18.0 = APX 0.1 back to the Foundation) is in [`changelog/archive.md`](changelog/archive.md).
