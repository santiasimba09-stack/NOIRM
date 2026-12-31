# Wave: science that trains (owner's brief, 2026-12-10)

> **Since 0.66.0** the four lab machines are gone (the owner: "delete them and reword it all, the idea was nice, tho poorly executed"). The simulator is the **dream scroll**, the
> scanner the **blood paper**, the reflex trainer the swinging logs, the chakra press the hand-seal drill. See `WAVE_TRAINING.md`.

## The owner's words
On the "Training and Bodies Ideas" page (https://claude.ai/artifact/JPVrQJG4T2Xagmf1amdie6), idea *lab_training*:
> "it sounds GREAT, i love this one, this will be the first one implemented, go crazy on it, i love the idea of being
> able to train in simulation, drugs to help training, unique training methods, etc... go crazy on this, the labs and
> also the mind land scape"

When the build started: "no time to waste, get to working again, next thing", then
> "yo, go wild on this, no matter how much time or tokens it takes, and make the visuals insane :D"

## The owner's answers (lab_training, 11 questions)
| Question | Answer |
|---|---|
| A chakra gauge (exact stats and next steps)? | Yes, an item |
| A training simulator? | Yes, fight copies |
| How much do simulator fights teach? | Up to a cap |
| Can a lab scan your potential? | Yes |
| Boruto-era tech everywhere or rare? | Common in modern eras (a world roll) |
| Record and replay fights? | No |
| Training gear? | Weighted suits and chakra-draining gear |
| Does tech training feel like cheating to some masters? | Yes |
| Build these in your own lab? | Both build and buy |
| Can crew mates use the simulator? | Yes |
| Commands for scans, simulator fights and gauges? | Yes |

## The owner's answers (mindscape, 11 questions)
| Question | Answer |
|---|---|
| How do you enter? | Meditation, special places and a master's seal |
| Face your dark self? | Yes, by accepting it |
| What does winning give? | Willpower and control, and a chance to lose a weakness |
| Does enduring genjutsu train resistance? | Yes (everywhere) |
| Tailed beast control as a tug-of-war in the mindscape? | Yes |
| Kāma and curse mark faced there too? | Yes |
| Trials replay your story (parents, origin)? | Yes |
| Failing a trial? | You wake up shaken |
| How many trials? | A chain of 5 plus one per thing living inside you |
| Which master guides it? | A Killer Bee type |
| Where does it happen? | A real dimension, with time paused outside |

## The plan: two parts
| Part | Version | What |
|---|---|---|
| **S1: the lab science** | 0.41.0, protocol 53 | Tech age, chakra gauge, potential scan, simulator, training gear, training drugs, lab machines, masters who frown on tech |
| **S2: the mindscape** | 0.42.0, protocol 54 | The mindscape dimension (time paused), ways in, the dark self, the chain of five, one trial per inhabitant, genjutsu endurance, the Killer Bee-type master |

S1 builds the shared pieces S2 needs: the inner-world dimensions, the return point and the holographic render path.

## S1: the lab science (as planned)

### The tech age (world roll)
Each world rolls a **tech age** with its history: `classic` (the Naruto era, weight 60) or `modern` (the Boruto era,
weight 40). Worlds rolled before 0.41.0 roll theirs the first time it's needed, from the seed.
- **Modern:** village shops sell gauges, training gear, training drugs, reagents and the lab machines.
- **Classic:** science is rare. It comes from the tool bench (you build it), Amado's labs and the black market
  (marked up).
- Command: `/noirm world tech [classic|modern]`.

### The chakra gauge (an item)
A Boruto-style handheld meter.
- **Use it** to open the gauge screen, a hologram with:
  - all seven stats to one decimal, each with its XP bar, the XP still needed and your growth rate ("born good at");
  - what still teaches that stat (drills to 30, the simulator to 60, then only real fights);
  - your boosts (drugs, weights, the drain band);
  - your chakra numbers (max, regen, CTL's cost cut, WIL's strain cut);
  - your power and class, on a heptagon radar of the seven stats.
- **Use it on a ninja or player** to read their stats, class and power next to yours. This also records their chakra
  signature for the simulator.

### The potential scan (the body scanner, a lab machine)
Step in and use it. A five-second sweep runs, then the scan screen shows:
- **Born strengths:** the growth rate per stat, from clan, talents and genes, with a potential grade.
- **Natures:** every affinity in numbers.
- **Blood:** clans and their genes (dominant or carried), and any dormant kekkei genkai ("something sleeps in your
  blood").
- **Birth:** a secret birth is revealed here, with its maker and whether a kill switch is planted.
- **Body:** implants and their state, Hashirama cells, genetic load, prosthetics, the curse mark, a Kāma, a tailed
  beast.

### The simulator (the simulator pod, a lab machine)
Lie in the pod and your mind enters the **simulation**, a dimension of its own (`noirm:simulation`).
- **What you fight:** copies of ninjas you've met. Everyone you fight is recorded automatically, as are ninjas you
  read with the gauge and masters you spar. The list holds 30, oldest first out; pinned records stay.
- **The sim screen** (a hologram):
  - the records, each with class, clan, power next to yours and your wins and losses against them;
  - a rotating holographic preview of the selected ninja;
  - the arena program, the squad size (1 to 3 copies), the level (75 %, 100 %, 125 %, 150 %) and whether your crew
    comes along.
- **Copies** fight like the original (stats, clan, jutsu, style, eyes). They are drawn as holograms (a shader:
  rim glow, rolling scanlines, flicker). When beaten, they shatter into light. They drop nothing and bring no heat,
  bounty or kill credit.
- **XP:** a sim fight teaches like a real fight × 0.8, but only while the stat is below 60. Solo drills stop at 30.
  The neural accelerator drug raises both.
- **Losing:** when you would die or go down, the simulation ends and you wake in the pod at full health: no death,
  nothing lost.
- **Leaving:** eject with the pod's item or the command. A session lasts at most 10 minutes.
- **Crew:** crew mates within 12 blocks come in with you, fight beside you and train. They can't die in there.
- **Arenas:** Grid, Forest, Lake (water walking) and Ruins. They are built on glowing grid tiles under a black sky
  with a wireframe dome.
- **On screen:** "SIMULATION" and the time left, a cyan scanline frame, glitches when you're hit, a data-rush
  transition going in and out, and a results card (time, copies beaten, XP per stat, caps reached, best time).

### Training gear
- **Weighted suit** (chest), with a dial from 1 to 5 (sneak and use it in your hand).
  - Each level is −5 % speed and +12 % body XP (Taijutsu, Speed, Durability; Vitality from level 3). Level 5 is
    −25 % speed and ×1.6.
  - It doesn't stack with training weights: the higher of the two counts.
  - **Dropping the weights:** take it off after 5 minutes worn and the weights hit the ground with a crater and dust.
    You are light as a feather: +25 % speed for 60 s.
- **Chakra drain band** (carried, switched on by use).
  - It drains 2 % of your max chakra a second and halves regeneration.
  - Reserves and CTL XP ×1.6, and every jutsu counts as "under pressure" for CTL. It switches off at zero.
- **Blindfold** (head). A dark vignette with a small window. Dodge, parry and perfect-dodge XP ×2. Nearby fighters
  show as faint chakra silhouettes: you sense instead of see.

### Training drugs (pills, data-driven, `data/noirm/pills/`)
New boost types: an XP multiplier per stat (`taijutsu_xp` … `willpower_xp`), `sim_xp` (the simulator share and cap)
and `clone_fatigue`.

| Drug | Effect | Crash | Toxicity |
|---|---|---|---|
| Muscle stimulant | Taijutsu XP ×1.6, Durability XP ×1.3, 3 min | weakness, Taijutsu −10 %, 60 s | 30 |
| Adrenal booster | Speed XP ×1.6, Speed +10 %, 2 min | slowness, stamina ×0.6, 60 s | 30 |
| Chakra expander | Reserves XP ×1.8, 3 min | chakra regen ×0.5, 90 s | 35 |
| Clarity drops | CTL XP ×1.7, perception ×1.1, 3 min | nausea, perception ×0.9, 60 s | 25 |
| Nerve tonic | Willpower XP ×1.6, 3 min | mining fatigue, 60 s | 25 |
| Pain dampener | Vitality and Durability XP ×1.5, posture +3/s, 2 min | slowness II, 30 s | 35 |
| Neural accelerator | sim share ×1.5 and sim cap +15, clone fatigue ×0.5, 5 min | nausea and darkness, 20 s | 40 |
| Overdrive serum (forbidden) | all XP ×2, all stats +10 %, 4 min | everything −15 %, slowness II, weakness II, chakra ×0.3, 3 min; a chance to lose a stat point for good (crude 25 %, standard 12 %, refined 5 %, perfect 0 %) | 70 |

- **How to get them:**
  - Brew them at the apothecary from herbs plus **lab reagents** (made at the tool bench, or bought). The recipes
    come from *drug lore* (a scroll found in labs or sold in modern scroll shops).
  - The overdrive formula only comes from Kara cells and the black market.
- **Visuals:** injectors and vials as icons, a hiss and coloured vein particles.

### Lab machines (unique training methods)
- **Reflex trainer:** a turret that fires glowing training darts at you for 60 s, faster and faster.
  - A dodge is Speed XP as against a real opponent (to the sim cap).
  - A hit costs posture, with no damage. Your best score is kept.
- **Chakra press:** a control drill. Use it when the needle is inside the green band on its dial.
  - A hit is CTL XP (to the sim cap) and the band shrinks.
  - A miss costs a little chakra.
- **Body scanner** and **simulator pod**, as above.
- **Where machines come from:**
  - built at the tool bench from iron, scientific parts and glass;
  - bought in modern-era shops;
  - found in Amado's labs (the arena has a pod and a reflex trainer, the server room a scanner, the workshop a press).

### Masters who frown on tech
(As built: the classic masters with no apprenticeship and so no bond, Might Guy, the stone hermit, Tsubaki, Rensai and
Shibi, react when you talk to them: one who scorns or frowns won't teach you for the rest of the day; one who likes it
only says so. Jiraiya, Kakashi, Orochimaru and Amado use bond as planned.)

`data/noirm/science/tech_views.json` gives each master a view: `scorn`, `frown`, `shrug` or `likes`.
- Might Guy scorns tech. Jiraiya and the stone hermit frown. Kakashi shrugs. Orochimaru, Amado, Tsubaki and
  Rensai like it.
- Any tech training sets a "last tech" time: a sim fight, a drug, a lab machine, a gauge reading.
- Within 3 days of tech training:
  - talking to a master who frowns costs 2 bond (4 if he scorns), with a line;
  - a master who likes it gives +1 bond (once a day), with a line.

### Commands
(As built, see `docs/COMMANDS.md` section "science": also `/noirm gauge look`, `sim clear`, `sim unpin`, `gear` (state),
`gear blindfold`, `press hit <0-100>`, `press stop`, `tech use <what>`, `tech clear`. The bench makes the lab science:
`/noirm bench make <what>`.)

- `/noirm gauge [player]`, `/noirm scan [player]` (a scan reveals, as the machine does).
- `/noirm sim`, `sim records`, `sim record` (the ninja you look at), `sim start <record> [arena] [count] [level]
  [crew]`, `sim leave`, `sim pin|forget <record>`, `sim win`.
- `/noirm gear weights <0-5>`, `gear drain on|off`, `gear drop`.
- `/noirm reflex start|stop`, `/noirm press start`.
- `/noirm tech` (last tech time, every master's view), `/noirm world tech [classic|modern]`.
- Drugs are pills: `/noirm pill give <drug> [grade] [count]`.

### Tests (planned)
- Tech age: it rolls the same for the same seed, and the command sets it.
- Gauge: the readout matches the stats.
- Scan: it reveals a secret birth and lists a dormant kekkei genkai.
- Simulator:
  - a record is made from a fought ninja;
  - a copy spawns with the original's stats and the sim tag;
  - a beaten copy drops nothing and gives sim XP;
  - no XP at the cap;
  - lethal damage ends the session and you live;
  - the dimension exists.
- Gear:
  - the suit's level sets speed and XP;
  - dropping it gives the burst;
  - the drain band drains and multiplies;
  - the blindfold doubles dodge XP.
- Drugs: every drug loads, per-stat XP multiplies, and overdrive's lasting harm follows the grade.
- Machines: a reflex dodge gives Speed XP, and a press in the band gives CTL.
- Frowns: tech then talk costs bond with a frowning master and adds it with one who likes tech.

## S2: the mindscape (as built, 0.42.0 / protocol 54)
Package `com.noirm.mind` (server), `com.noirm.client.mind` (sky, figures shader, HUD). Data per player: `MindData`
(`noirm_mindscape` in persistent data: wins, day locks, flags, endured seconds, genjutsu resistance).
- **Ways in (`MindWays`):** meditate (the senjutsu meditation) for 180 s; 45 s with Taiko's *The Way In*; 15 s on the
  seat at falling water (`nearFalls`: 6+ falling-water blocks within 4); 5 s with the mind seal (Taiko's service).
  A door opens with a message, sneak to sink in. The **mind seal scroll** (rare, Taiko's barrel, 2 per falls) is a
  one-use way in anywhere. `Mindscape.enterHere` runs a trial where you stand (tests and the scroll in the sim).
- **The place:** dimension `noirm:mindscape` (fixed night, mood sky `MindscapeSky`: dome tinted per trial, a pale
  moon with ripples, swaying sealing chains, bubbles, memory sparks; mood fog). Each player gets a hall slot 1,024
  blocks apart at y 64 (`MindHall`): black glass floor over water, tinted rim, soul-lantern pillars, a labelled door
  per open trial. Daylight and weather stop while anyone is inside. Leaving the hall's leash (22) or 10 minutes wakes you.
  Sneak 3 s to wake. Coming back uses `InnerWorlds.sendBack`, which now lands you on the surface if the saved spot
  is inside the ground (see below).
- **Trials (`Trial`, `TrialLogic`):** the chain in order, then one per inhabitant once it lives in you.
  1. *Flooded hall:* a grip gauge rises (shades touch you); stand still to calm it; endure 40 s.
  2. *Your past:* figures from your origin and parents (lines per origin), beat them.
  3. *Your fear:* your weakness takes form; beating it has a 35% chance to remove the weakness (+15% per try, max 80%).
  4. *The rival's shadow:* your rival, else the strongest ninja you met.
  5. *Your dark self:* your own skin, inverted. Hits feed it; stay close, sneak, don't strike: the acceptance gauge
     fills over 120 s.
  - *Beast:* a two-sided tug-of-war for its chakra (90 s). *Kāma:* resist the pull (35 s). *Curse mark:*
    Orochimaru's shard and its snakes. *Hashirama cells:* hold against the takeover and its wood clones (45 s).
  - A loss (or leaving mid-trial) wakes you shaken (weak, slow, half chakra for 3 min) and the trial waits a day.
    A lethal blow inside only ends the trial.
- **Gifts:** each chain win +2 willpower and +1 control; the dark self +3 willpower and the `accepted` flag;
  each inhabitant +1 willpower and its flag: safer beast tails (`extraTails`), Kāma feeds ×0.6, curse takeover odds
  ×0.5, cell changes ×0.6. Genjutsu resistance: +5% per 30 s endured anywhere (max 25%), +5% for the hall, +10% for
  accepting, total max 35%, all fed into `Perks.genjutsuTakeMultiplier`.
- **Figures:** mind figures are sparring ninjas with a synced form byte (`MindForm`, sim-copy protections apply),
  drawn by the `rendertype_noirm_mind` shader (seven looks: shade, memory, phantom jitter, vessel, dark wobble,
  wood, beast) with a hurt flash. The HUD (`MindHud`) is ink-style: trial strip with the clock, countdown, gauges.
- **Taiko of the Falls** (`masters/taiko.json`, Yotsuki, water and lightning, a rapping jinchūriki): lessons *The Way
  In* (perk), *Mind Seal* (service), *Mind Over Illusion* (+5% genjutsu resistance), *Beast Rhythm* (+1 safe tail).
  Lives at the **Falls of Truth** (`world/falls`, structure set spacing 56, a cliff with a falling curtain, pool, seat,
  hut with drums and a barrel).
- **Commands:** `/noirm mind [status|leave|rumour|enter [trial]|win|fail|reset|endure|flag|won|falls]`.
- **Fixed while testing:** `Places.ground` read an unloaded chunk's height as the bottom of the world, so far-start
  origins (war refugee, far wild, mountain) put you in the bedrock and you fell out of the world; it now loads the
  chunk first. `InnerWorlds.safeY` guards the way back from the simulator and the mindscape the same way.
- **Tests:** `MindGameTests` (12).
