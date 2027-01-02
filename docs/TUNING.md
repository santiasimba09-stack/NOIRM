# Tuning NOIRM yourself

This guide is for changing numbers without Claude: more chakra, longer Gates, fewer wild ninjas, and so on.
For each wish it gives the file, the key, what the number means, a safe range, and how to apply the change.

## The three ways to change a number

| Way | What it covers | How to apply |
|---|---|---|
| **1. The config file** | Difficulty, wild ninjas, legends, terrain, gore, progression speed, pills | Edit `config/noirm-common.toml` in your game folder (or `run/config/` with `./gradlew runClient`). The game picks up the saved file by itself within a second or two. You can also type `/noirm config <option> <value>` in game. |
| **2. A data file + `/reload`** | Jutsu, clans and clan odds, perks, talents, combat moves and styles, wild-ninja groups, hound traits, genjutsu scenes, pills and foods, masters, missions, kits, hand seals, jutsu clashes | Put your copy of the file in a **tuning data pack** in your world (see below), edit it, then type **`/reload`** in game. You need cheats on (single player: *Open to LAN → Allow Cheats: ON*). |
| **3. A constant in the Java code** | Everything else (hound growth curve, Aburame colony numbers, training XP amounts, combat system rules) | These need a rebuild. Ask Claude, or change the constant named below and run `./gradlew build`. |

### The tuning data pack (way 2)

The mod's own data files sit inside the jar. To change one, you put a copy with the same path in a data pack in your
world. The copy wins over the mod's file, and deleting the copy brings the mod's numbers back.

- **The quick way (with the repo on your computer):**
  `python3 tools/dev/tuning_pack.py "<your world folder>" data/noirm/clans/uzumaki.json`
  This makes `<world>/datapacks/noirm_tuning/` and copies the file into it. Edit the copy, then `/reload`.
- **By hand:**
  1. In your world's save folder (`.minecraft/saves/<world>/`), make `datapacks/noirm_tuning/`.
  2. In it, make `pack.mcmeta` with `{"pack": {"pack_format": 15, "description": "my NOIRM numbers"}}`.
  3. Copy the file from the repo (`src/main/resources/data/noirm/...`) to the same path under
     `datapacks/noirm_tuning/data/noirm/...`.
  4. Edit the copy, then type `/reload`. `/datapack list` should show `file/noirm_tuning`.

**What `/reload` refreshes:** every NOIRM data folder above. The jutsu list is sent to your client again by itself.
Changes show within a tick: a new chakra pool shows on the HUD at once, and a jutsu's new damage applies on the next
cast. **What needs a restart:** blade stats (`data/noirm/weapons/stats.json`; items are made before data packs load),
the hair styles, cloth drapes and random ninja-look tables (read from the mod's own files at start-up), and every
texture, model and animation (those are assets: press **F3+T** in game with a resource pack instead).

**If a file is wrong** (a missing comma, a typo in a key), `/reload` keeps going and the log says
`Invalid <folder> file noirm:<name>`. That one file is skipped, so its jutsu or clan disappears until you fix it.
Check the file at https://jsonlint.com if you're unsure.

## Common wishes

Ranges are "safe" in the sense that nothing breaks; outside them, things still work but the game gets silly.

### The new land (Senrigan, the second jar)

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| Seasons | `config/senrigan-common.toml` → `seasons.on`, `seasons.days` | Off by default; days one season lasts | 1–200 | restart |
| Land made ahead of you | same file → `land.ahead`, `land.aheadChunks` | How far beyond your view | 1–48 | restart |
| Weather: strength, how much flies past, the horizon | `config/senrigan-client.toml` → `weather.strength`, `drift`, `horizon` | 0 none, 1 full (`drift` up to 2) | 0–1; 0–2 | at once |
| How far you see, how fine, ink, tall mountains | in the game: `/noirm speed` page → "Far view..."; or same file → `far.kilometres`, `step`, `ink`, `tall` | km (0 = off); widest step in pixels (2; smaller is finer and heavier); 0–1; 0 = true height | 0–24; 0.75–24; 0–1; 0–4 | at once |
| Memory and disk of the far view | same file → `far.memory`, `far.disk` | MB of the graphics card; MB per world for what you have seen | 48–1024; 20–20000 | next world opened |
| The living horizon, how often a far battle | `config/senrigan-common.toml` → `horizon.on`, `horizon.battleMinutes` | On or off; minutes between two | 1–600 | restart |
| Which jutsu raise a pillar of chakra | `world/GreatPower` → `ARTS` | The list of jutsu | — | code |
| Region names, small movements of farm animals | same file → `names.regions`, `animals.smallMovements` | On or off | — | at once |
| Fewer or more bad weathers | `sky/Weather.Kind` → the third number of each kind | Higher is rarer | .2–.5 | code |
| Towns and outposts, how far apart | `atlas/Planner` → `TOWN_GAP` (1250), `OUTPOST_GAP` (470) | Blocks | 600–3000; 300–2000 | code, new worlds |
| Samurai, bandits, watch | `data/senrigan/encounters/*.json` | Like NOIRM's encounters; `land` keeps a group to one land | — | `/reload` |

### Chakra and clans

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| Bigger (or smaller) Uzumaki chakra | `data/noirm/clans/uzumaki.json` → `perks.chakra_pool` | The pool is ×(1 + this). `99` = 100× a normal ninja's | 0–200 | data + `/reload` |
| Jūgo's kin fill with nature energy faster / slower | `data/noirm/clans/jugo.json` → `perks.nature_absorb` (0.25); `senjutsu/Meditation` → `ABSORB_INDOORS` (0.3), `ABSORB_NATURE_MAX` (2) | Nature energy a second on open ground (100 = full, then the overflow rage); indoors ×0.3; among plants up to ×2 | 0.05–1 | data + `/reload` (the factors: code) |
| Uzumaki jinchūriki pool | same file → `perks.jinchuriki_pool` | With a beast inside, the pool is ×(1 + `chakra_pool` + this) | 0–200 | data + `/reload` |
| Any clan's bonuses | `data/noirm/clans/<clan>.json` → `perks` | Each key is a perk (meanings in `com.noirm.traits.Perk`). `0.35` = +35% for percent perks; `max_health: 10` = +10 health points (5 hearts) | percent perks −0.9…3 | data + `/reload` |
| Clan odds (who you roll) | `data/noirm/clan_odds/canon.json` → `canon_share`, `weights.<clan>` | `canon_share`: chance a new character is a canon clan (0.8 = 80%). `weights`: relative odds between canon clans (Nara 60 vs Uchiha 35 = Nara is ~1.7× as likely) | `canon_share` 0–1; weights 0–200 (0 = never) | data + `/reload` (affects new characters and NPCs) |
| Hōzuki lightning weakness | `data/noirm/clans/hozuki.json` → `perks.lightning_weakness` | +fraction lightning damage (0.5 = +50%); any amount above 0 also breaks the liquid body on a lightning hit | 0–2 | data + `/reload` |
| Iburi wind weakness, underground healing | `data/noirm/clans/iburi.json` → `perks.wind_weakness`, `perks.dark_home` | Wind damage +fraction; HP per second healed out of the sky's sight | 0–2; 0–2 | data + `/reload` |
| Kaguya illness | `data/noirm/clans/kaguya.json` → `perks.illness` | Chance each minute of a 30 s flare (weakness, slowness, hunger) | 0–0.3 | data + `/reload` |
| Jūgo's surge, Kurama's second self | `jugo.json` → `perks.nature_surge`; `kurama.json` → `perks.second_self` | Chance per hit while below 35% health (once a minute at most) | 0–1 | data + `/reload` |
| How long a broken body lasts, episode health line | `traits/ClanCanonEvents` → `BODY_BROKEN_TICKS` (100), `EPISODE_HEALTH` (0.35), `EPISODE_COOLDOWN` (1200), `SURGE_TICKS` (200), `SECOND_SELF_*` | ticks; share of max health | — | code (rebuild) |
| Hyūga main vs branch house | `data/noirm/clans/hyuga.json` → `houses.main.chance`, `houses.branch.chance` and their `perks` | Relative chances (0.3 vs 0.7 = 30% main); house perks add to the clan's | chances 0–1 | data + `/reload` (new rolls; perks update at login) |
| Akimichi pills | `data/noirm/jutsu/clan/{spinach,curry,chili}_pill.json` → `mode.damage`, `params.duration`, `mode.crash`, `mode.crash_ticks`, `mode.crash_health`, `cooldown` | Damage ×; ticks; the crash effects, how long, the share of max health taken when it ends | crash_health 0–0.9 | data + `/reload` |
| Rivals, grudges, Ino–Shika–Chō | `data/noirm/clan_relations.json` → `damage_bonus`, `partner_damage`, `partner_guard`, `range` | Extra damage against the other clan; per partner clan nearby: damage dealt +, damage taken −; blocks | 0–0.5; 0–0.3; 4–32 | data + `/reload` |
| Family heirlooms | `data/noirm/clans/<clan>.json` → `start_items` | Item ids handed once to a member (old saves at next login) | — | data + `/reload` |
| Pure vs two clans | `data/noirm/bloodlines/rules.json` → `pure_chance` | Chance a new character (or NPC) is one pure clan; the rest have a father's and a mother's clan | 0–1 (0.3) | data + `/reload` (new characters) |
| How perks split between parents | same file → `dominant_share` | Chance each perk or trait comes from the dominant parent (the other parent's otherwise) | 0.5–1 (0.6) | data + `/reload` |
| How many natures people roll | same file → `nature_counts` | Odds of 1, 2, 3 elemental affinities | ([0.89, 0.10, 0.01]) | data + `/reload` |
| Which natures a clan leans to | same file → `nature_bias.clans.<clan>` | Weight per nature (`fire: 80`); `baseline` is shared by the natures not listed. Unlisted clans use their own JSON natures | 0–100 | data + `/reload` |
| Rare pairs | same file → `rare_pairs[].keep`, `rare_pair_heat`, `rare_pair_respect` | `keep`: share of times a rolled rival pair is kept (0.04 = 4%); heat added; crew respect multiplier from either clan | keep 0–1 | data + `/reload` |
| Waking the sleeping kekkei genkai | same file → `dormant.chance`, `dormant.per_crisis` | Chance a crisis (near-death awakening) wakes it, plus this per earlier crisis | 0–1 | data + `/reload` |
| Two natures fusing in a crisis | same file → `release.chance`, `per_crisis`, `triple_factor` | As above, for Lava, Boil, Storm…; Dust × `triple_factor` | 0–1 | data + `/reload` |
| Half-blood specials | same file → `specials[]` (`clans`, `perks`) | A pair's named bonus; perk keys as in clan files | — | data + `/reload` |
| Chakra colours | same file → `chakra` | `classic_share` of people get a blue hue in `classic_hue`; saturation and brightness ranges | — | data + `/reload` (`/noirm bloodline chakra` rerolls yours) |
| A talent's strength | `data/noirm/traits/<talent>.json` → `modifiers` | Same perk keys as clans; `weight` = how often it is rolled | — | data + `/reload` |
| Chakra cost of all jutsu | config `difficulty.chakraCost` | 1.0 normal, 0.5 = half price (players only) | 0.1–10 | config |

### Jutsu

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| Jutsu damage | `data/noirm/jutsu/<nature>/<jutsu>.json` → `params.damage` | Health points per hit (20 = a full vanilla health bar) | 1–60 | data + `/reload` |
| Jutsu cost / cooldown | same file → `chakra_cost`, `cooldown` | Chakra points; cooldown in **ticks** (20 ticks = 1 second) | cost 1–500; cooldown 0–6000 | data + `/reload` |
| Jutsu size and reach | same file → `params.radius`, `params.range` | Blocks | radius 0.5–15; range 2–64 | data + `/reload` |
| More or fewer modes at once | `jutsu/ModeSystem` → `MAX_STACK` (3); a mode's group: jutsu JSON → `mode.group` (default: the Gates share one, otherwise the jutsu's folder) | Modes active together (a 4th drops the oldest); modes of one group replace each other | 1–5 | code (`MAX_STACK`), data + `/reload` (group) |
| When a jutsu unlocks | same file → `unlock.after` and `unlock.mastery` | Needs that other jutsu at this many stars (★1–★5, or up to Lv 10 for a jutsu with `max_mastery` 10) | mastery 1–10 | data + `/reload` |
| A jutsu's mastery ceiling | same file → `max_mastery` | Highest mastery level (default 5). Levels 6–10 need 250 / 400 / 600 / 850 / 1150 casts and add +10% power and −4% cooldown each (the Hyūga techniques have 10) | 1–10 | data + `/reload` |
| A jutsu costs no chakra | same file → `"chakra_free": true` | A body art: no chakra cost, no Reserves gate, power follows Taijutsu, no clan `jutsu_power` penalty (the Hyūga techniques) | true / false | data + `/reload` |
| Mastery's per-level effect | constants in `com.noirm.jutsu.JutsuCaster` (`MASTERY_POWER` 0.15, `HIGH_MASTERY_POWER` 0.10, `MASTERY_SAVING` 0.08, `HIGH_MASTERY_SAVING` 0.04); XP table `LEVEL_XP` in `JutsuBook` | power and cost/cooldown change per level (★1–5, then 6–10) | — | code (rebuild) |
| **Gates last longer** | `data/noirm/jutsu/taijutsu/gate_of_*.json` → `mode.health_drain`, `mode.end_health` | The Gates have no timer: they burn `health_drain` health **per second** and slam shut when health reaches `end_health` × max health. Lower `health_drain` = they last longer; lower `end_health` = they stay open closer to death | `health_drain` 0–5; `end_health` 0.05–0.9 | data + `/reload` |
| Gates power | same files → `mode.damage`, `mode.speed`, `mode.defense` | Multipliers (`damage: 1.6` = +60% hit damage); `speed` is added movement speed | damage 1–4; speed 0–1.5 | data + `/reload` |
| Hand seals of a jutsu | `data/noirm/jutsu_seals/<nature>/<jutsu>.json` | The seal names in order | — | data + `/reload` (the animation is generated separately: ask Claude) |

### Combat

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| A punch or kick hits harder | `data/noirm/combat/moves/<style>/<move>.json` → `hit.damage`, `hit.posture` | Health points; posture = guard damage (guards break at the posture bar) | damage 1–20; posture 0–80 | data + `/reload` |
| A move is faster or slower | same file → `timing.windup`, `timing.recovery` | Ticks (20 = 1 s). Lower = faster | windup 2–20; recovery 3–25 | data + `/reload` (keep the animation in mind: big changes look off) |
| Enemies hit harder / have more health | config `difficulty.npcDamage`, `difficulty.npcHealth` | 1.0 = normal | 0.1–10 | config |
| Everyone has more or less health (the health curve) | `health/HealthCurve.java` → `BASE`, `PER_VITALITY`, `RANK_BONUS`, `NPC_BONUS` | Max health = `BASE` (30) + `PER_VITALITY` (3.5) per vitality point above 10 + the rank's bonus (academy 0, genin 10, chūnin 25, jōnin 60, ANBU 80, kage candidate 110). Ninjas get the same plus `NPC_BONUS` (20), their rank from their strength (`NPC_RANK_STRENGTH`). Heals and falls scale with it | PER_VITALITY 1–6; BASE 20–60 | code |
| Tailed beasts have more health | `entity/TailedBeast.java` → `HEALTH_CURVE_SCALE` | ×this on 100 + 50 per tail (3.5 → 525 for one tail, 1,925 for nine) | 1–6 | code |
| The health bar or vanilla hearts | `config/noirm-client.toml` → `healthBar` | true = the NOIRM bar with numbers (top left), false = vanilla hearts | true / false | config (each player) |
| Spars are harder or softer | `master/MasterSystem.java` → `SPAR_EDGE`, `SPAR_EDGE_PER_ARC`, `SPAR_MAX_EDGE`, `SPAR_HIT_CAP` | A master spars at your stats × the edge (1.1, +0.015 per Kakashi arc done, at most 1.25), never above their own; one blow takes at most `SPAR_HIT_CAP` (0.12 = 12%) of your health | edge 1.0–1.5; cap 0.05–0.3 | code |
| A master's lesson trial is longer or shorter | `data/noirm/masters/<master>.json` → a lesson's `trial` (steps: `drill`, `field`, `spar`, `errand`, `wait`, `story`) → `amount`, `count`, `days` | Seconds or counts per step; config `masters.lessonSpeed` speeds every counted step | amounts 1–500 | data + `/reload` |
| Armour against ninjas | config `difficulty.ninjaArmour` | Share of vanilla armour that counts against ninja attacks (1.0 = full) | 0–1 | config |
| Combat system rules (perception cap, juggles, wall splats) | constants at the top of `com.noirm.combat.CombatSystem` | Read `docs/COMBAT_DESIGN.md` first | — | code (rebuild) |
| A dodge (evasion) goes further, lasts longer or costs less | `data/noirm/combat/evasions/<evasion>.json` → `motion.speed`, `motion.lift`, `timing.ticks`, `cost.stamina`, `cost.cooldown` | speed × 1 block/tick push; ticks (20 = 1 s); stamina × 20 | speed 0.2–2; ticks 4–20; stamina 0–2 | data + `/reload` |
| A dodge is safer (more invulnerable) or its perfect dodge easier | same file → `timing.iframes`, `timing.perfect` | Ticks from the start that can't be hit / that count as a perfect dodge (opening the counter) | iframes 3–10; perfect 2–6 | data + `/reload` |
| The counter after a perfect dodge stays open longer | same file → `follow_ups` → `{"type": "counter", "window": N}` | Ticks to start the counter | 8–25 | data + `/reload` |
| Which dodge comes out when | same file → `priority`, `when` | Highest priority among those whose context matches wins (the roll is 0) | — | data + `/reload` |
| The roll (the default dodge) per style | `data/noirm/combat/styles/<style>.json` → `identity.dodge` | The roll copies the style's dodge (`from_style`) | as in the style | data + `/reload` |
| Holding back counts as "held" sooner or later (backflip vs roll) | `Evasions.BACK_HELD_TICKS` in `com.noirm.combat.Evasions` | Ticks S must be held | 3–10 | code (rebuild) |
| Struggles last longer, or mashing pushes harder | `data/noirm/combat/struggle/rules.json` → `ticks`, `press_push`, `npc_push`, `rhythm_min`/`rhythm_max`/`rhythm_bonus` | ticks (40 = 2 s); push = share of the half-bar per press / per tick | ticks 20–80; press 0.05–0.15; npc 0.01–0.04 | data + `/reload` |
| A struggle's loser is punished more or less | same file → `win_knockback`, `win_stun`, `win_posture`; ties: `tie_knockback`, `tie_stun` | knockback strength, stun ticks, posture points | knockback 0.5–3; stun 10–40 | data + `/reload` |
| Jutsu struggle more or less often | same file → `jutsu_margin`, `jutsu_min_power` | Clash powers within this share of each other; both at least this strong | margin 0–0.6; power 4–30 | data + `/reload` |
| A boss's tell is longer or shorter | the move's JSON → `tell.ticks`, `tell.type` (`parryable` / `unblockable`) | Ticks of warning before the blow (× difficulty: easy 1.25, hard 0.85; always 6–12) | 6–12 | data + `/reload` |
| Tells: who shows them, default lengths | `CombatTells` constants (`DEFAULT_TICKS` 8, `GUARD_BREAK_TICKS` 9, `MIN_TICKS`/`MAX_TICKS`, `EASY`/`HARD`) | Strong NPCs = class B+, legends, tailed beasts | — | code (rebuild) |
| Flow styles (Garou, Untrained): a move's base damage, speed and wind-up hold | `tools/animgen/gen_flow_styles.py` → each style's `base_damage`, `string_length` and each `fmove(...)`'s timing; `ANTIC_HOLD` | Damage = base × 1 (jab), 1.5 (break), 2 (finisher) × the move's own factor; the hold is ticks the wind-up freezes before a break or finisher swings (2) | base 2–4; hold 1–4 | script → `python3 tools/animgen/gen_flow_styles.py` (the JSON is generated: never edit it by hand) |
| Flow styles: mastery, the circle, guard breaks | `com.noirm.combat.FlowSystem` → `MASTERY_HITS` (8, 25, 60, 120, 250), `MASTERY_DAMAGE` 0.04, `MASTERY_POSTURE` 0.05, `CIRCLE_POSTURE` 0.05, `BREAK_GUARD_KEEP` 0.5, `FIGHT_END_TICKS` 200 | Hits a move must land per level; extra damage and posture per level; extra posture against the style yours beats; share of a break's damage that goes through a guard; quiet ticks that end a fight | mastery 0.02–0.08; circle 0–0.15; keep 0.25–0.75 | code (rebuild) |
| Garou's Hunger and Monster Mode | `com.noirm.combat.GarouStyle` → `HUNGER_HIT_LANDED` 5, `HUNGER_HIT_TAKEN` 10, `HUNGER_KNOCKDOWN` 20, `HUNGER_EAT_IT` 15, `MONSTER_TICKS` 300, `MONSTER_*` and `AWAKENED_*` multipliers, `AWAKENED_HEALTH` 0.35, `EXHAUST_TICKS` 100, `MONSTER_FEED` 2, `MONSTER_FEED_MAX` 40 | Hunger (out of 100) per hit landed, taken, knocked down or eaten; Monster Mode drains it over 300 ticks (15 s); in the mode each gain feeds at most 2, and 40 in all; Awakened starts under 35% health | gains 2–25; monster 200–600 ticks | code (rebuild) |
| Garou's fight memory | `GarouStyle` → `FIGHT_MEMORY_TICKS` 1200 | Once he has learned a move, Awakened or dropped into Remnant, the fight (and its once-a-fight limits) lasts at least this long after the last blow | 600–3600 | code (rebuild) |
| Garou's Remnant | `GarouStyle` → `REMNANT_HEALTH` 0.5, `REMNANT_DAMAGE` 1.15 | Health share under which he drops into Remnant once a fight; Remnant's damage bonus while he stays under it | health 0.3–0.6; bonus 1.05–1.3 | code (rebuild) |
| Style trails | `client/flow/StyleTrails` → `LIFE` 4, `FAST` 0.6, `DARK` 0.35 | Ticks a trail sample lives; hand speed (blocks a tick) for a full-strength trail; colours darker than this are painted, not glowed | life 2–8; fast 0.3–1.2 | code (rebuild) |
| The fight core: vanish, chase, clash, separations | `combat/FightCore` → `MAX_PIPS` 3, `PIP_TICKS` 160, `VANISH_WINDOW` 3, `CHASE_WINDOW` 10, `CHASE_STAMINA` 15, `EXTENSION_CHAKRA` 0.15, `CLASH_WINDOW` 3, `CLASH_FREEZE` 6, `CLASH_SLIDE` 2, `SEPARATION` 3; `NPC_CLASH` … `NPC_FINISH` (by class D to S) | How many vanishes and how fast they come back (ticks), the timing windows, what each costs, how far a clash throws you, and how often ninjas use them | windows 2–12; odds 0–1 | code (rebuild) |
| Silent Killing: Shadow, the vanish, Quiet End | `combat/SilentKillingStyle` → `SHADOW_HIT` 15, `SHADOW_VANISH` 25, `VANISH_SHADOW` 40, `SHADOW_HOLD` 100, `SHADOW_DRAIN` 0.1, `WATER` 1.25, `DAYLIGHT` 0.75, `BEHIND_REACH` 3.5, `WIRE_KUNAI` 2, `COMMON_HEALTH` 40, `NPC_MIST` 0.12, `NPC_AMBUSH_TELL` 14 | What fills Shadow and what it pays for; who goes down in one Quiet End; how often a jōnin raises the mist and how long before an ambush its ripple shows | gains 5–40; tell 8–25 | code (rebuild) |
| The Hidden Mist | `combat/HiddenMist` → `RADIUS` 12, `LIFE` 400, `RISE` 40, `COOLDOWN` 800, `CHAKRA` 0.30, `HOLD_TICKS` 20, `SEE` 2.5, `WALK`/`RUN`/`SNEAK`/`SWING`/`GUARD`, `HEARD` 0.4, `FAINT` 0.4 | Size, length, rest and price of the mist; how far you see in it; how loud each thing is | radius 8–16; see 2–4 | code (rebuild) |
| Mist camps | `master/MistCamp` → `APART` 500, `ZABUZA_CHANCE` 0.6; how often: `master_spawn_chance` in the config | Distance between camps; how often a new one is Zabuza's (until he has one) | 300–1500 | code (rebuild) |
| Heat and the beat | `combat/StyleHeat` → `HIT`, `CLASH`, `VANISH`, `FINISHER`, `IDLE`; `combat/FightBeat` → `WINDOW` 1, `ON_BEAT_POSTURE` 1.1 | What fills the 5 heat; how close to the beat a press must be and what it earns | gains 0.1–1 | code (rebuild) |
| A style's tempo, colour and scenes | `data/noirm/combat/duel/<style>.json` → `tempo`, `colour`, `vanish`, `finisher`, `ultimate` | Beats a minute; what a vanish leaves (log, leaves, water, fangs, dust, mist, clone); which scenes play | tempo 100–200 | data + `/reload` |
| Finisher and ultimate scenes | `data/noirm/combat/scenes/*.json` → `ticks`, `damage`, `camera`, `beats` | Length, share of the target's health, the side camera (side, distance, height, orbit in degrees) and each blow | damage 0–0.5; distance 2.5–6 | data + `/reload` |
| Which old styles are retired | `data/noirm/combat/retired_styles/named.json` | Old style → what it became; delete a line to bring a style back | | data + `/reload` |
| Garou learns moves by being hit | `GarouStyle` → `LEARN_HITS` 2, `LEARN_PER_FIGHT` 3, `AUTO_GUARD` 0.2, `FlowBook.MAX_LEARNED` 12, `PRACTICE_MASTERED` 20, `MASTERED_DAMAGE` 1.10 | Clean hits from one move before it's learned; moves learned per fight; chance to guard a learned move by itself; learned moves kept; landings to master a learned move and its damage bonus | learn 1–4; guard 0.2–0.6 | code (rebuild) |
| Eat It (guard + sneak as a hit lands) | `GarouStyle` → `EAT_IT_TAKEN` 0.5, `EAT_IT_HEAL` 0.25, `EAT_IT_POSTURE` 1.5, `EAT_IT_STAMINA` 15, `EAT_IT_COOLDOWN` 40, `EAT_IT_AUTO_GUARD_OFF` 60, `NPC_EAT_IT_CHANCE` 0.4 | Share of the hit taken; share of that healed back; posture cost against a guarded hit's; stamina cost; ticks before the next one; ticks his reflex guard rests after one; how often a Garou NPC's guard is an Eat It | taken 0.3–0.8; heal 0–0.5; posture 1–2; cooldown 20–100 | code (rebuild) |
| Garou exhausted | `GarouStyle` → `EXHAUSTED_DAMAGE` 0.8 (and `EXHAUST_TICKS` 100) | His damage while exhausted after Monster Mode | 0.6–1 | code (rebuild) |
| Garou blocked-blow Hunger | `GarouStyle` → `HUNGER_GUARDED_LANDED` 1, `HUNGER_GUARDED_TAKEN` 2 | Hunger from a blow he lands into a guard, and from one he blocks | 0–5 | code (rebuild) |
| Garou copied-move blend | `GarouStyle` → `COPIED_BLEND_TICKS` 3 | Ticks a move copied from another style fades in over from Mimic | 1–6 | code (rebuild) |
| Water Stream's Flow | `com.noirm.combat.WaterStreamStyle` → `FLOW_REDIRECT` 20, `FLOW_ARMED` 10, `FLOW_PERFECT` 10, `FLOW_PROJECTILE` 10, `FLOW_SLIP` 10, `FLOW_STILL` 3, `ROCK_SMASH_COST` 50, `FLOW_KEEP` 50 / `FLOW_KEEP_TICKS` 600 | Flow (out of 100) per Redirect, extra from Still Water, extra for a perfect one, per turned projectile, per jab slid off the Stone, per calm second in Still Water (live fights only); Rock Smash's cost; the bar that keeps a fight alive and for how long | gains 2–30; cost 30–80 | code (rebuild) |
| The Redirect | `WaterStreamStyle` → `PERFECT_TICKS` 2, `ARMED_PARRY_BONUS` 2, `PERCEPTION_PARRY_MAX` 3, `STUMBLE` 0.15, `STUMBLE_SIDE` 0.4, `PERFECT_POSTURE` 20, `PERFECT_TURN` -150 (negative: to their left, the way the hand sweeps them), `REDIRECT_CARRY_TICKS` 3 (the stumble and spin wait for the hand's sweep), `EDDY_DAMAGE` 1.10 | The perfect window; extra parry ticks from Still Water and from perception; how far the attacker stumbles on (along and aside: keep them in the counter's reach); a perfect one's posture cost and turn; Eddy's damage bonus | perfect 1–4; stumble 0.1–0.6; bonus 1–1.25 | code (rebuild) |
| Held turns, turned force, the glance | `WaterStreamStyle` → `TURN_HOLD_TICKS` 12, `RIVER_TURN_DEGREES` 120, `TURNED_FORCE_REF` 3, `TURNED_FORCE_MIN` 1, `TURNED_FORCE_MAX` 1.75, `TURNED_EDGE_SHARE` 0.15, `TURNED_LIGHT_MAX` 1.25, `TURNED_TICKS` 30, `GUARD_GLANCE` 0.7, `FLOW_GLANCE` 3 | How long a turned NPC stays turned; how far River Turn turns them; the turned blow's damage that makes a 1× Redirect Palm and the answer's bounds; the share of a weapon's edge a Redirect sends back; how long after the turn a Redirect Palm still sends it back; the share of any blow that reaches a late Still Water guard and the Flow it gives | hold 6–30; ref 2–8; edge 0–0.5; glance 0.5–0.9 | code (rebuild) |
| Blows in reach, light blows, shot Flow | `CombatSystem` → `BLOW_REACH` 3.5; `WaterStreamStyle` → `OWN_MELEE_LIGHT` 6, `SHOT_FLOW_TICKS` 20, `TAP_LOCK_TICKS` 16 | How far (plus both half widths) a melee blow can come from and still be a Redirect rather than a shot; the biggest bare-armed swing of a mob's own that the Stone treats as light; how often a lesser turn (a parried shot, an arrow sent back, the glance) can give Flow; the tap lock: a guard raised within this many ticks of dropping one that met no blow (parried, blocked or turned nothing) gets no parry window, however long the last one was up | reach 2.5–5; light 4–9; shot 10–40; lock 12–24 (a dodge, a stagger or a blow that reaches someone between the guards forgets the drop; a move at air doesn't) | code (rebuild) |
| NPC calm, your own cry | `WaterStreamStyle` → `NPC_CALM_TICKS` 50; `client/HurtCryThrottle` → `MIN_GAP` 8 | How long after a blow it took a Water Stream NPC stands its ground for the calm; the fewest ticks between two of your own hurt cries | calm 20–100; gap 6–10 | code (rebuild) |
| Stone in the Stream, projectiles, the ultimate | `WaterStreamStyle` → `STONE_TICKS` 10, `SLIP_STUMBLE` 0.3, `PROJECTILE_GLANCE` 0.45, `ULTIMATE_PUSH` 1.8, `ULTIMATE_LIFT` 0.4, `ULTIMATE_HITSTOP` 5, `ULTIMATE_SPLAT_PALMS` 3, `STONE_REST_TICKS` 60, `LAST_PALM_DAMAGE` 2.5 | How long a jab can slip off and how far it carries its thrower; a glanced projectile's speed share; the last palm's push and lift (about 14 blocks), its hitstop, and a wall slam's damage in last palms; how long the Stone rests after a slip; the floods' last palm in palms | stone 6–20 (keep it near the laid-palm pose's length); push 1–2.5; hitstop 2–5; splat 3–10 | code (rebuild) |
| Water Stream's tells and arcs | `WaterStreamVfx` → `STONE_RIPPLE_TICKS` 5, `STONE_RIPPLE_RADIUS` 0.9, `GHOST_FINGER_GAP` 0.13, `GHOST_FINGER_SIZE` 0.06, `GHOST_RING` 0.48, `GHOST_RING_WIDE` 0.66 (Rock Smash and the ultimate); `tools/animgen/gen_flow_styles.py` → `CHAMBER_ARC_YAW` 24, `CHAMBER_ARC_LIFT` 14, `CHAMBER_ARC_ROLL` 10 | How often and how wide the ripple at his feet shows while the Stone is laid; how far apart the ghost hand's fingers glow and how big each is (keep the size under half the gap so the fingers stay apart); how far round the real palm the ghost hands sit; how far round the outside a flood's palm swings as it draws back | ripple 3–10, 0.6–1.5; gap 0.1–0.18; size 0.04–0.08; ring 0.35–0.6; arc 10–40 | code (rebuild); script → `python3 tools/animgen/gen_flow_styles.py` |
| Water Stream's hand paths | `tools/animgen/gen_flow_styles.py` → `WHIRLPOOL_RING` (0, 6, -11.5, 4, 2.6), `WHIRLPOOL_HANDS_APART` 3, `WHIRLPOOL_GATHER` (left (6.5, 9, -4.5), right (3.5, 9, -5.5)), `REDIRECT_LEAD` / `REDIRECT_REAR` / `REDIRECT_TORSO`, `REDIRECT_DRIVE_TORSO` (22, 0, 0, 9), `REDIRECT_PALM` (-10, 6, -12), `REDIRECT_LEAD_CLOSE` (-1, 8, -9), `WS_GUARD_REAR` (-4, 6, -6) | Where the hands go, in model pixels (x to his left, y down from the neck, z forward is negative): the Whirlpool's ring (centre x, y, z, half width, half depth), how far apart the hands ride on it and where they gather; the Redirect Palm's hand places and torso at the catch, over and sweep, and at the drive (the palm out at his right, where the attacker is carried; the generator fails unless the palm's travel heads at least 25 degrees to his right); the guard's rear palm. The generator reaches for each with the whole rig and fails if one is out of reach, or if the ring isn't level and at least 0.6 as deep as it is wide | ring depth 0.6–1 × width; keep hands within reach (the generator says) | regenerate (`python3 tools/animgen/gen_flow_styles.py`) |
| Water Stream's palms and pull | `tools/animgen/gen_flow_styles.py` → `palms=`, `pull=` and `last_gather=` on each `fmove(...)` | Palms a move lands (Flowing Palms 5, the floods 12) and how hard the Silver Hook draws them in; ticks the last palm waits to gather (Rock Smash 3, the ultimate 4) | palms 1–20; pull 0–4; gather 0–6 | script → `python3 tools/animgen/gen_flow_styles.py` |
| Void Fist's Torque | `com.noirm.combat.VoidFistStyle` → `TORQUE_HIT` 8, `TORQUE_BREAK` 14, `TORQUE_GUARDED` 3, `TORQUE_HIT_TAKEN` 30, `TORQUE_HARD_POINT` 20, `TORQUE_IDLE_TICKS` 40, `TORQUE_BLEED` 2, `RELEASE_DAMAGE` 1.6 | Torque (out of 100) per landed move, per break or plain finisher, per move into a guard; lost per blow taken; per perfect Hard Point (half on a plain one); ticks before it bleeds and how fast; how hard a released finisher (full bar) hits | gains 2–25; loss 10–50; release 1.3–2.0 | code (rebuild) |
| Void Fist's lessons, stomp and hop | `VoidFistStyle` → `HARD_POINT_POSTURE` 8, `HARD_POINT_PERFECT_POSTURE` 18, `HARD_POINT_HOLD` 20, `HARD_POINT_GLANCE` 0.75, `LEGS_ONLY_SLOW` 1.25, `LEGS_ONLY_DAMAGE` 0.85, `SHOCK_POSTURE` 6 / `SHOCK_POSTURE_BIG` 10, `SHOCK_RADIUS` 2, `LINK_TICKS` 30, `LINK_DAMAGE` 1.25, `HOP` 0.32, `HOP_LEAD` 2, `STOMP_PLANT` 0.62 | Posture a Hard Point parry costs the attacker (plain, perfect); how long the arm stays hard after it and the share of a blow a held guard then lets through; how much slower to read a foe must be for Legs Only, and how much softer its kicks hit; the stomp's quake (posture to those standing near, and how near); the Rising Dragon's window and bonus after a landed Stomp; the spinning kicks' hop and how many ticks before the first kick; how far into Earth Splitter's wind-up the foot plants (keep it equal to `stomp_rise`'s `plant`) | posture 4–30; hold 10–40; glance 0.5–1; slow 1.1–2; legs 0.6–1; quake 0–15, 1–3; link 15–60, 1–1.5; hop 0.2–0.45 | code (rebuild) |
| The ultimate's flight and Still Water's calm | `WaterStreamStyle` → `LAUNCH_TICKS` 24, `STILL_WINDOW_TICKS` 60, `STILL_TICKS` 10 | How long the last palm's flight can still slam them into a wall; how soon after the last blow standing calm still fills Flow; how long without moving counts as standing still | launch 12–40; window 40–200 | code (rebuild) |
| Monster Mode size cue | `client/flow/MonsterSize` → `MONSTER` 1.08, `AWAKENED` 1.12, `EASE_PER_TICK` 0.25 | How much bigger Garou draws in Monster Mode and Awakened, and how fast he grows into it (client only, no hitbox change) | 1–1.2; ease 0.1–0.5 | code (rebuild) |
| Hero Hunt wave leader | `HeroHunt.markLeader` | The first hero of each wave glows and carries a leader title | on or off | code (rebuild) |
| Flow move feel: overshoot and blend-in | `tools/animgen/gen_flow_styles.py` → `OVERSHOOT` 1.12, `MIMIC_BLEND_IN` 3.0 | How far a break or finisher carries past its strike pose; ticks a Mimic move blends in over | overshoot 1–1.25; blend 1.5–5 | script → `python3 tools/animgen/gen_flow_styles.py` |
| The Hero Hunt is harder or easier | `com.noirm.combat.HeroHunt` → `WAVE_SIZE` (1, 2, 3), `WAVE_STRENGTH` (0.85, 0.9, 1.0), `MIN_STAT` 12, `WAVE_GAP` 60, `ESCAPE_RANGE` 64, `TIMEOUT` 6 min, `RYO` 300, `REWARD_COOLDOWN` 24000, `START_COOLDOWN` 6000 | Heroes per wave; their stats as a share of yours; the floor for a new character; ticks between waves; blocks you may run; time limit; ryo for clearing it (× config `progression.ryoRewards`); ticks before another win pays; ticks before you may call another hunt without cheats | strength 0.6–1.3; size 1–5 | code (rebuild) |
| Garou's spar and his lesson | `data/noirm/masters/garou.json` → `test`, `stats`, the lesson `way_of_the_monster` → `trial` | The spar (clean hits, posture breaks, seconds); his stats at full strength; the lesson's trial (one cleared Hero Hunt) | as for other masters | data + `/reload` |
| Enemies read your patterns faster or forget slower | `PatternMemory` constants: `READ_AT` 3, `DECAY_PER_SECOND` 0.92, `ADAPT` per class, `READ_REACT_BONUS` 0.6 | Repeats to be read (÷ adapt rate); share kept per second | READ_AT 2–6; decay 0.85–0.97 | code (rebuild) |
| How deep steel bites | `weapon/WeaponFeel.java` → `EDGE` (0.21), `EDGE_LEGEND` (0.55), `EDGE_HEALTH` (800) | The share of a same-level ninja's health that one clean katana blow takes (0.21 = about five blows); how much of that a famous legend feels; health above this is not counted | 0.1–0.35; 0.3–1 | code (rebuild) |
| Chakra gloves | `weapon/WeaponFeel.java` → `EDGE_GLOVES` (0.5), `GLOVES_COST` (0.004) | How much of a katana's bite a bare fist gets in them; the share of all your chakra each blow takes | 0.2–1; 0–0.02 | code (rebuild) |
| Where the pieces with a story come from | `data/noirm/wear/special.json` → `from`, `gives` | Which creature, chests or master has each, how often (`chance`, 1 = always), and what it does while worn | 0.01–1 | code (rebuild) |
| Rogues' trip wires | `data/noirm/living/tuning.json` → `traps.chance` | How often a hostile group has wires round its place (0 = never) | 0–1 | data pack, `/reload` |
| Twisting a weapon out of a hand | `weapon/Disarm.java` → `SAI` (0.22), `PARRY` (0.03), `BROKEN` (0.1) | The chance on a parry with prongs, on any parry, and when a guard breaks | 0–0.5 | code (rebuild) |
| The first clothes in the creator | `data/noirm/wear/first_clothes.json` | What each choice puts on you | any garment | code (rebuild) |
| What villagers wear | `data/noirm/wear/folk.json` | Clothes by village and trade | any garment | code (rebuild) |

### The world

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| More or fewer wild ninjas | config `wildNinjas.ratePercent`, `maxGroupsNear`, `maxNinjasNear`, `safeStartMinutes` | 100 = normal rate; caps within 128 blocks; minutes of peace at the start | rate 0–1000; groups 0–16; ninjas 0–64 | config |
| Which wild groups appear | `data/noirm/encounters/<group>.json` → `weight`, `night_weight`, `min_size`, `max_size`, `leader_strength`, `member_strength` | Relative odds by day and night; group size; strength vs you (1.0 = your level) | weight 0–50; strength 0.3–3 | data + `/reload` |
| Hunter squads | config `hunts.enabled`, `ratePercent`, `safeStartMinutes`, `graceMinutes`, `cooldownMinutes`, `maxSquad`, `shadowSeconds`, `gatherSeconds` | On/off; 100 = normal (about one hunt per 50 minutes at 30 heat); minutes of peace at the start, after respawning and between hunts; most hunters in an ambush; how long the scout shadows and studies you | rate 0–1000; squad 1–12; seconds 10–3600 | config |
| Fame and fear (heat from kills) | config `hunts.famePerKill`, `fameFadeMinutes`, `fameMax` | Heat per ninja you (or your crew or hound) kill, × (1 + its class: D 1 … S 5); minutes of play per 1 heat it fades; the most it adds | 0–20 (0 = off); 1–1000; 0–100 | config |
| Heat sources and hunt timings | `world/hunt/Heat.java` (`PER_CLASS`, `SHARINGAN`, `BEAST`, `PER_KILL`…), `world/hunt/HunterSquads.java` (`KEEP_AT`, `MAX_WAIT`, `RING_MIN`, `FLEE_HEALTH`, `RYO_PER_POWER`, `SCROLL_CHANCE`) | What adds heat; how far the scout keeps; how long the squad waits for a bad moment; the ambush ring; when hunters flee; rewards | see docs/WAVE_WORLD.md | code (ask Claude) |
| World events | config `events.enabled`, `warEveryMinutes`, `warDays`, `warXpMultiplier`, `warMaxNinjas`, `smallEveryMinutes` | On/off; minutes between wars; how long a war lasts (in-game days); combat XP in a war (default ×5; the event part caps at ×10, your own bonuses such as training weights or a stronger opponent still multiply on top); war ninjas at the front at once; minutes between small events | 10–100000; 1–30; 1–10; 2–64; 5–100000 | config |
| War details | `world/event/WorldEvents.java` (`WAR_SCORE_TO_WIN`, `KAGE_STRENGTH`, `WAR_REWARD`, `FRONT_RADIUS`, `SQUAD_EVERY`, `UPRISING_RATE`) | Score that brings the Kage; the Kage's strength; the winners' ryo; the front's size; how often squads arrive; the uprising's extra rogues | see docs/WAVE_WORLD.md | code (ask Claude) |
| The downed system | config `downed.enabled`, `bleedOutSeconds`, `executeTicks`, `reviveTicks`, `woundedMinutes`, `carryMaxSeconds`, `carryDropDamage` | On/off; seconds before you bleed out; ticks an enemy needs over you to finish you; ticks a friend (or you, sneaking) needs to get you up, and ticks of safety before a carried body is put down and revived; minutes you stay wounded; the longest a rescuer carries a body before reviving it anyway; one hit this strong on a carrier drops the body | 5–600 s; 5–400; 5–600; 0–60; 3–600 s; 0.5–1000 | config |
| Canon masters (Kakashi…) | config `masters.roaming`, `spawnChance`, `lessonSpeed`, `bondSpeed`, `aidChance` | Whether they roam the world; the chance every 10 s near their place during their hours that one shows up; × progress on drill and field lesson steps; × every bond gain; × the chance they come to help a downed or ambushed pupil | on/off; 0–1; 0.1–100; 0.1–100; 0–10 | config |
| The Kamui | config `kamui.trapPlayers`, `playerReleaseSeconds`, `phaseDrainPerSecond`, `insideDrainPerSecond` | Whether the left eye can take a whole player in; seconds before a held player is let out; chakra per second while phased; chakra per second while you stand in the Kamui space yourself | on/off; 0–3600 s; 0–100; 0–100 | config |
| Kamui details | `dojutsu/kamui/Kamui.java` (`HUMAN_CHARGE`, `NON_UCHIHA_CHARGE`, `ETERNAL_CHARGE`, `WHOLE_LIMIT`, `SOLID_GAP`, `PHASE_MAX`, `BARRAGE`, `WALL_REACH`, `ENTER_STRAIN`), `dojutsu/kamui/KamuiSpace.java` (`EXIT_SCALE`, `MAX_EXIT_DISTANCE`, `SLAB_RADIUS`, `PATH_PITCH`, `PATH_REACH`, `SAFE_SEARCH`, `LEASH`), `dojutsu/MangekyoAbilities.java` (`KAMUI_NPC_RANGE`, `KAMUI_NPC_DAMAGE`, `KAMUI_NPC_POSTURE`), `dojutsu/kamui/KamuiBoxesFeature.java` (`CELL`, `CELL_Y`, `LANE`), `client/eyes/KamuiSky.java` (`HAZE`, `DEEP`, `SWIRL`, `SWIRL_ALPHA`, `FOG_NEAR`, `FOG_FAR`), `data/noirm/dimension_type/kamui.json` (`ambient_light`), `data/noirm/jutsu/mangekyo/kamui*.json` | How long the left eye charges per body size; the most it can take whole; the gap after phasing; the longest phase; how many stored weapons a barrage throws; how thick a wall the phased walk through; the strain for going in; how far a step inside the Kamui moves you outside; how far apart the prisms stand; the stepping stones' spacing and reach; how far up or down a way out looks for ground; how far a held creature may wander; the NPCs' Kamui reach and hit; the dimension's colours, fog and light | see docs/WAVE_EYES.md | code (ask Claude) |
| A canon master's apprenticeship | `data/noirm/masters/kakashi.json` → `apprenticeship` | `loves`/`likes`/`dislikes` (gifts), `routine` (day ticks: `arrive`, `leave`, `late_min`, `late_max`; 0 = sunrise), `arcs` (each a list of `steps`: `story`, `drill`, `field`, `spar`, `errand`, `wait`, `bell`, with `amount` / `days` / `count`; `bond` tier 0–4 needed; `bond_reward`; `xp`), `graduation`, `boss` (`stats`, `jutsu`, `pack`, `evasion`, `return_days`, `grudge_days`), `help` | amounts 1–1000; days 0–30 | data + `/reload` |
| Bond tiers and gift values | `master/Apprentices.java` → `TIERS`, `GIFT_*`, `TALK_BOND`, `LESSON_BOND`, `SPAR_BOND`, `HOMEWORK_BOND` | Bond needed for acquaintance / student / disciple / successor (10 / 30 / 70 / 150); bond per loved / liked / plain / disliked gift (8 / 4 / 1 / −3), per daily talk (2), lesson (5), spar (2), homework (4) | — | code |
| Carrying details | `downed/Carry.java` (`SAFE_RADIUS`, `SLOW`, `PICKUP_COOLDOWN`, `PUT_DOWN_TICKS`), `client/anim/HumanoidAnimator.java` (`downedBody`, `crawlParts`, `carriedBody`, `carryingParts`) | How far enemies must be for "safe"; how much slower a carrier walks; the poses | see docs/WAVE_DOWNED_POLISH.md | code (ask Claude) |
| How common villages are | `data/noirm/worldgen/structure_set/ninja_settlements.json` (outposts), `ninja_towns.json`, `hidden_villages.json` → `spacing`, `separation` (chunks); `VillageKind` `maxSlope` (code) | One village per spacing×spacing chunks, at least `separation` apart; how uneven the land may be | spacing > separation; outposts 12–40, towns 24–80, hidden 48–128 | data, new chunks only (a restart) |
| Legends | config `legends.perWorld`, `safeRadius`, `graceMinutes` | How many, how far from spawn, minutes before they hunt you | 0–6; 0–100000; 0–100000 | config (perWorld is read when the bingo book is first filled) |
| Hōzuki hydrification, NPCs | config `clans.hydrifyDryShare`, `clans.hydrifyChakraCost`; the wet chance is `water_dodge` in `data/noirm/clans/hozuki.json` (0.75) | Share of the wet chance on dry land (0.6 = ~45% dry vs 75% wet); chakra per liquefied dodge | 0–1; 0–100 | config / data + `/reload` |
| Hōzuki body water (players) | config `clans.bodyWaterPerDodge`, `bodyWaterChakraCost`, `bodyWaterWetBonus`, `bodyWaterBottle`, `bodyWaterSwimPerSecond`, `bodyWaterRainPerSecond`, `bodyWaterPassivePerSecond` | Water (of 100) a dodge spends; chakra a dodge costs on top; how much being wet adds to the meter factor (1 = full chance); water from one drunk bottle; refill per second swimming, in rain, anywhere else | 0–100; 0–100; 0–1; 0–100; 0–100 each | config |
| Do craters and broken walls stay? | config `world.scarsStay` | true = scars stay, grass covers them; false = the ground closes again (`noirmTerrainRegen` seconds) | true/false | config |
| Light and trembling air round jutsu | `/noirm vfx jutsu_glow` (client config `jutsuGlow`) | Percent; 0 = off, a little faster | 0–200 (100) | at once |
| When grass covers a scar, when its edges soften | config `world.scarGrassDays`, `world.scarSoftDays` | Days in the game, only while nobody is near; 0 = never | 0–10000 (3, 24) | config |
| How deep a fight digs | `world/ground/Craters.java` → `DEEP` 2, `DEEPEST` 4 | Blocks under the land as it was before the fight | 1–6 | code |
| Running like a ninja | config `world.ninjaRun`, `world.ninjaRunSpeed`; `movement/NinjaRun.java` → `WIND_UP` 40, `CRUISE` 0.82, `COST` 0.09 | On/off; speed ×; ticks of sprint before it starts; tired speed; stamina a tick | speed 0.3–2 | config, code |
| Speed: detail far away and the small helpers | `config/noirm-client.toml` → `speedLevel`, `speedHideUnseen`, `speedGiveWay`, `speedRestInBackground`, `speedQuickStart`, `speedSmoothSaving` (or `/noirm speed`) | LOW, MEDIUM, HIGH, INSANE; the rest on/off | — | config (each player) |
| Terrain damage and regrowth | config `world.terrainDestruction`, `world.terrainRegenScale` | On/off; 0.5 = regrows twice as fast | 0.05–100 | config |
| Do the greatest arts leave scars? | config `world.greatScarsHeal` | `false`: what a great push or a little moon tore out stays gone, and chests spill what was in them; `true`: it grows back like other holes, chests too | true/false | config |
| NOIRM world type picked by default on Create World | config `world.noirmWorldDefault` | true = starts on NOIRM; vanilla types stay selectable | true/false | config |
| How many wild groups travel the roads (NOIRM world) | config `world.roadTravellers` | Percent of wild groups that turn up on a road | 0–100 | config |
| NOIRM world: biome colours, feature frequency, toad rarity | `tools/landgen/gen_lands.py` (BIOMES, PLACED tables), then rerun it | Regenerates the biome and feature JSON | — | code |
| NOIRM world: how far apart landmarks stand (giant trees, arches, spires, oases, ruins, Myōboku's horns, leaf plants and mushrooms) | `tools/landgen/gen_lands.py` → `PLACED`: `landmark(cell, salt, slot, weight, slots, chance)` | At most one landmark of a biome's group per `cell`×`cell` chunks; `chance` = share of cells that get one; `weight` of `slots` = this feature's share of the group. Bigger cell or lower chance = more open ground | cell 1–16; chance 0–1 | code (rerun the script; new chunks only) |
| NOIRM world: how far features keep off roads and villages | same → `clear(margin)` on each placed feature | Blocks kept clear around a road's edge and a settlement's levelled ground | 0–64 | code (rerun) |
| Wind lands' sandstorms (look only) | `world/lands/Sandstorm.java` (`SPELL`, `RAMP`, `ONE_IN`), `client/SandstormClient.java` (`STORM_FAR`) | Length of a weather spell in ticks; ramp up/down; one spell in `ONE_IN` is a storm; how far you see in a full storm | spell 1200–48000; one in 1–20; far 16–128 | code |
| NOIRM world: land size, borders, settlement counts | constants at the top of `world/lands/LandMap` and `LandPlanner` | e.g. `OUTPOSTS = 150`, `TOWN_GAP = 480` | — | code |
| Gore | config `gore.enabled`, `gore.intensity` | On/off; how fast wounds build and limbs sever | 0–3 | config |
| Blood, gashes, bruises, severing (0.47.1) | code `gore/Gore` → `BLOOD_SHOWN` (false), `CUTS_SHOWN` (false), `INJURY_SCALE` (0.25), `INJURY_MAX` (0.35), `SEVER_CHANCE_BLADE`/`BLAST`/`HEAVY` (0.35/0.3/0.2), `HEADS_SEVER` (false) | Blood and cut marks at all; how fast bruises build and how dark they get; the chance a killing blow takes a limb; whether it can take the head | | code |

### Creatures (summons and beasts with their own models)

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| Shukaku's size (giant or partner) | config `creatures.shukakuSize` | 22 (default) = the giant, about 60 blocks tall; 6 or more is a giant (its own model, movement, attacks, a boss bar); below 6 the partner-sized prototype (1.3 ≈ 3 blocks tall) | 0.5–40 | config (an existing Shukaku resizes within 5 s) |
| Giant Shukaku's health, slam, stomp and Air Bullets | constants at the top of `com.noirm.entity.BeastGiant` (`HEALTH` 6×, `SWIPE_DAMAGE` 24, `SWIPE_WINDUP` 26 ticks, `STOMP_DAMAGE` 6, `BULLET_DAMAGE` 16, `BULLET_RADIUS` 5, `WALK`/`CHARGE` 0.22/0.42 blocks a tick) | health multiplier, health points, ticks, blocks | — | code (rebuild) |
| How lively the tail is | the `energy` per mood and the amplitudes in `ShukakuRenderer.tail` (`ampYaw` 0.16 + 0.22 × energy, `ampPitch`, the wave size 0.03 + 0.012 per segment) | radians | ×0.5–×2 | code (rebuild) |
| Shukaku's tail: how far it leans against his movement | `leanBack` 0.45, `leanSide` 0.4, `leanUp` 0.3 in `ShukakuRenderer.tail` (× his speed in body sizes per second, capped) | radians per body size a second | ×0.5–×2 | code (rebuild) |
| Shukaku's tail: snappier or floppier | `TAIL_STIFFNESS` 45 and `TAIL_DAMPING` 8 at the top of `com.noirm.client.beast.ShukakuRenderer` | spring stiffness / damping: higher stiffness = snappier, higher damping = less wobble | 30–80 / 6–12 | code (rebuild) |
| Creature detail distance (LOD) | `LOD0_DISTANCE` 24 and `LOD1_DISTANCE` 64 in `com.noirm.client.model.CreatureRig` | blocks (divided by the creature's size): full detail nearer than the first, no tail springs/blinks beyond it, minimal beyond the second | 8–64 / 32–160 | code (rebuild) |
| How often Shukaku idles (sniff, shake off sand, cackle, yawn) | `BeastIdleGoal` lines in `TailedBeast.registerGoals` | duration, then min and max gap, in ticks (20 = 1 s) | gaps 100–2000 | code (rebuild) |
| Shukaku's charge speed | `CHARGE_SPEED` 1.6 in `com.noirm.entity.BeastFightGoal` | × its walking speed when it charges on all fours | 1–2.5 | code (rebuild) |
| Air Bullet frequency / wind-up | `DRUM_TICKS` 20, `DRUM_FIRE` 14 and `drumCooldown` (120–200) in `com.noirm.entity.BeastFightGoal`; its damage is `data/noirm/jutsu/futon/vacuum_bullets.json` | ticks | — | code / data + `/reload` |

### Clan DNA and Hashirama cells (docs/WAVE_DNA.md)
| Wish | Where | Meaning | Safe range | How |
|---|---|---|---|---|
| Turn DNA off | config `dna.enabled` | No harvesting, implants, drops or dealers | true/false | config |
| Samples last longer / shorter | config `dna.spoilDays` | In-game days an open sample lasts (jars and the lab stop the clock) | 0.5–30 | config |
| More dropped samples | config `dna.dropChance` | Chance a clan ninja you kill drops a sample (purity ×0.6) | 0–0.5 | config |
| Implants rejected less / more | config `dna.rejectionBase`, `dna.rejectionPerClan`, `dna.impurityWeight` | Base chance; added per blood you carry (born clan counts); added × (1 − purity) | 0–0.5 each | config |
| Medicine matters more / less | config `dna.medicalCut` | Share of the rejection chance perfect medical skill removes | 0–1 | config |
| The lab or a medic matter more | config `dna.labFactor`, `dna.helperFactor` | The chance × this at the lab / with a medic crew mate | 0.3–1 | config |
| Rejection shorter / longer | config `dna.rejectionDays` | In-game days of weakness after a rejection | 0.5–10 | config |
| New blood settles faster | config `dna.expressionDays` | Days for good perks to grow from 20 % to 100 % | 0–20 | config |
| More implants go in clean (no side effects) | config `dna.cleanChance` | Rejection odds at or under which an implant is clean: full strength at once, no clan weaknesses, no load (1 = every implant that takes) | 0–1 (0.25) | config |
| Carry more clans before glitches | config `dna.loadThreshold`, `dna.glitchChance` | Load before glitches (each clan 1, medicine +3 at most); chance per minute per point over | 1–10; 0–0.5 | config |
| Less hunter heat for implants | config `dna.heatPerClan` | Heat per implanted clan (the cells add 10) | 0–15 | config |
| Hashirama cells kill less / more | config `dna.hashiramaBaseSurvival` | Survival before blood (Senju +0.5, Uzumaki +0.4), vitality, medicine, lab | 0–0.5 | config |
| The cells take over faster / slower | config `dna.takeoverRate`, `dna.takeoverHold` | Takeover points a minute with no hold; the CTL/WIL average that holds them fully | 0.2–10; 20–300 | config |
| A limiter seal lasts longer | config `dna.limiterDays` | In-game days a limiter seal holds | 1–30 | config |
| Black-market dealers more often | config `dna.blackMarketChance` | Chance per night minute a dealer turns up near you | 0–0.1 | config |
| Which clans are related or rivals, what the cells give | data `data/noirm/dna/lineages.json` | Families, rivals and their rejection change; Hashirama survival per blood; the cells' perks | see the file | data + `/reload` |
| How often each birth is rolled, what it gives | data `data/noirm/births/<id>.json` | `weight` (village 50 of 97.8 in all; see `/noirm birth list`), `rarity`, `perks`, `body` (`implants`, `cells`, `clone`, `awaken`, `kind`, `jutsu`, `stats`, `mutations`), `story` (`secret` chance, `reveal_days`, `maker`, `heat`) | weights 0+ | data + `/reload` |
| Samples in chests | data `data/noirm/loot_modifiers/dna_loot.json`, `dna_lab_loot.json` | Loot tables, sample chance and purity, cells chance | 0–1 | data + `/reload` |

### Training and progression

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| Stats grow faster | config `progression.trainingSpeed` | 2.0 = twice as fast (all stat XP) | 0.1–10 | config |
| Nature drills take less time | config `progression.drillTime` | 0.5 = half as long | 0.05–10 | config |
| More ryo | config `progression.ryoRewards` | Missions and bounties | 0–10 | config |
| One clan trains a stat faster | `data/noirm/clans/<clan>.json` → `perks.xp_taijutsu` (or `xp_speed`, `xp_reserves`…) | +fraction (`3.0` = ×4) | −0.9…5 | data + `/reload` |
| Where drills begin to teach less (30) and XP per hit, dodge, parry | constants at the top of `com.noirm.training.TrainingSystem` (`DRILL_CAP`, `HIT_XP`, `PARRY_XP`…) | XP points | — | code (rebuild) |
| Shadow clone training: share each idle clone banks, fatigue per clone/XP, tired/exhausted lines, decay | constants at the top of `com.noirm.training.CloneTraining` (`CLONE_TRAIN_SHARE` 0.8, `FATIGUE_PER_CLONE` 3, `TIRED_AT` 40, `EXHAUSTED_AT` 75, `NO_CLONES_AT` 95) | shares and fatigue points (0–100) | — | code (rebuild) |
| The talk box: its size, murmuring voices, people talking as you pass | `config/noirm-common.toml`: `talk.boxSize` (1), `talk.voices` (true), `talk.streetTalk` (true) | times the screen's size; on or off | 0.6 to 2 | Restart or `/noirm config` |
| Masters' other students | `config/noirm-common.toml`: `masters.pupils` (true) | on or off | | Restart or `/noirm config` |
| Training plans against a weakness: what has to be done, how often, in how many days | `CURES` in `com.noirm.talk.FightEye`; reward `BOND` 6 and `XP` 90 in `com.noirm.talk.Plans` | times, days; bond; experience | half to double | Rebuild |
| Rounds with masters: touches, seconds, how strong they come, the peace after | `Round`, `TOUCHES` 7, `GRAZES` 2, `BOW` 34, `PEACE` 600 in `com.noirm.entity.MasterNinja` | hits; seconds; times their test strength; ticks | | Rebuild |
| What neighbours teach: lessons each, days between, experience, gifts for many teachers, how rare hidden masters are | the constants at the top of `com.noirm.talk.Neighbours` (`KNOW` 3, `REST` 2, `LESSON_XP` 45, `STREET` 5/15/30, `RARE` 14) | | | Rebuild |
| Words before a fight, a master's day, gifts, students | the head of `tools/talk/<person>.talk` (`words`, `minutes`, `[day]`, `gift`, `pupil`), then `python3 tools/talk/gen_talk.py` | perks; minutes; hours of the day in ticks | | `/reload` after copying, or rebuild |
| Shadow clones at work: what a minute of each job teaches, how long they last, what it costs | `com.noirm.clone.CloneJob` (the numbers beside each job) and the constants at the top of `com.noirm.clone.CloneWork` (`LIFE` 12000, `UPKEEP` 0.07, `SPARRING` 1.25, `CASTS`, `NATURE_SECONDS` 50, `FUSION_POINTS` 5, `SENJUTSU` 1) | Experience a minute by stat; ticks; share of its chakra a minute; casts of a jutsu a minute by rank; nature energy beside sitting yourself | half to double | Rebuild |
| Keeping one clan in the creator | `com.noirm.creator.CharacterCreator.LOCKED_SPIN_COST` (2) | Rolls a spin costs while one clan is kept | 1-4 | Rebuild |
| Shadow clones: solid hit, feint stun, Rasengan bonus, Multi cap, chakra per clone | constants at the top of `com.noirm.entity.ShadowClone` (`SOLID_HIT` 1.5, `FEINT_STUN_TICKS` 16, `RASENGAN_CLONE_BONUS` 1.5, `MULTI_MAX` 24, `MIN_CHAKRA_SHARE` 10) | damage, ticks, multipliers, counts | — | code (rebuild) |
| Training weights, leaf and climbing drills | `com.noirm.training.WeightedTraining` (`XP_MULTIPLIER` 1.5, `SLOW` 0.2), `ChakraDrills` (`LEAF_XP`, `CLIMB_XP`, `WALL_CONTROL` 30) | multipliers, XP | — | code (rebuild) |
| Eight Gates time limit | constants at the top of `com.noirm.jutsu.EightGates` (`BASE_SECONDS`, seconds per DUR/WIL/TAI/VIT point, `RESOLVE_BONUS_SECONDS`, `TIER_COST`, `UNLIMITED_AVERAGE` 35/45…) | seconds; the stat average with no limit | — | code (rebuild) |
| Byakugan and Gentle Fist | constants at the top of `com.noirm.dojutsu.Byakugan` (`SIGHT_RANGE` 64, `SIGHT_PER_CONTROL` 3, `MAX_SIGHT` 256, `BLIND_SPOT_CLOSED_AT` 45, `GENTLE_FIST_GUARD` 1.0, `INTERNAL_DAMAGE` 0.8, `POINTS_PER_HIT` 4, `SEAL_TICKS` 400, `DRAIN_PER_TICK` 0…); jutsu numbers in `data/noirm/jutsu/byakugan/*.json` | shares, ticks, blocks | — | code / data + `/reload` |
| Hyūga techniques' mastery gains | constants at the top of `com.noirm.jutsu.HyugaTechniques` (`ROTATION_RADIUS_PER_LEVEL` 0.2, `ROTATION_TICKS_PER_LEVEL` 2, `PALMS_POINTS_PER_LEVEL` 0.1, `AIR_PALM_RANGE_PER_LEVEL` 1.2, `LION_TICKS_PER_LEVEL` 20, `PALMS_AIM_DEGREES` 40, `AIR_PALM_AIM_DEGREES` 32) | per mastery level: blocks, ticks, share; aim cones in degrees | — | code (rebuild) |
| Gentle Fist arts (wave "Hyūga") | `data/noirm/gentle_fist/tuning.json`: `legs_below` / `arms_above` (where a palm counts as legs, chest or arms, as a share of body height), `region_ticks`, `legs_max_level`, `arms_max_level` (Slowness / Weakness), `chest_points`, `bleed_share` + `bleed_seconds` (organ strikes), `burst_heavy_only`, `reopen_per_second`, `reopen_seal_speed`, `palm_parry_window`, `palm_parry_speed` | shares, ticks, levels (0 = I), multipliers | see the defaults in the file | data + `/reload` |
| Byakugan lag caps | constants at the top of `client/ByakuganVision` (`MAX_SILHOUETTES` 20, `SILHOUETTE_RANGE` 48, `MAX_CORES` 80, `MAX_POINT_BODIES` 8, `MAX_RADAR_DOTS` 96, `TARGET_REFRESH_TICKS` 5) and `dojutsu/XRayScanner` (`BLOCKS_PER_STEP` 12000, `MAX_RESULTS` 96, `REFRESH_TICKS` 40) | counts, blocks, ticks: lower = faster, less shown | — | code (rebuild) |
| Hyūga perks (parry, guard) | `data/noirm/clans/hyuga.json` → `perks.parry_window` (0.5 = 50% longer), `perks.guard` (0.3 = 30% less through a guard) | shares | parry 0–1.5; guard 0–0.7 | data + `/reload` |
| Pills stronger | config `medicine.pillStrength`; one pill: `data/noirm/pills/<pill>.json` | Multiplier; the pill's own boosts | 0.1–5 | config / data + `/reload` |

### The Inuzuka hound

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| A hound trait's effect | `data/noirm/hound_traits/<trait>.json` → `size`, `health`, `speed`, `weight` | Multipliers (`1.15` = +15%); `weight` = how often it is rolled | 0.5–2 | data + `/reload` (new rolls; existing hounds keep their traits, the numbers apply live) |
| Hound growth speed (XP per level) | `com.noirm.hound.HoundGrowth.xpFor` (`10 × (level−1)^1.55`) and XP gains at the top of `com.noirm.hound.Hounds` (`XP_PER_DAMAGE`, `XP_PER_KILL`, `TRAINING_SHARE`) | XP points | — | code (rebuild) |
| How big hounds get | `com.noirm.hound.HoundGrowth` → `SIZE_LEVELS`, `SIZE_SHOULDER` | Shoulder height in blocks at each level | — | code (rebuild) |
| A breed's shape | `assets/noirm/hound/breeds/<breed>.json` | Body proportions | — | resource pack + **F3+T** |

### The Aburame

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| Bigger colony in the body | `com.noirm.aburame.ColonyGrowth` → `BODY_BASE` (4000), `BODY_PER_RESERVES` (600), `BODY_PER_CONTROL` (200) | Insects the body holds: base + per Reserves point + per Control point | — | code (rebuild) |
| Jar, gourd and hive sizes | same class → `JAR_CAPACITY`, `GOURD_CAPACITY`, `HIVE_CAPACITY`, `MAX_HIVES` | Insects each holds | — | code (rebuild) |
| Breeding speed | same class → `BREED_SHARE_PER_MIN`, `BREED_FLAT_PER_MIN` | Share of the colony and flat insects added per minute | — | code (rebuild) |
| An insect technique's cost | `data/noirm/jutsu/aburame/<jutsu>.json` → `hiden.insects`, `hiden.share` | Insects it spends (flat, or a share of the colony) | — | data + `/reload` |

### Jiraiya, summons and toads (wave "Jiraiya")

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| Summons cost more or less chakra, last longer, the chief answers more often | `data/noirm/summons/toads.json` → each tier's `chakra`, `seconds`, `bond`, `chance` | Total chakra; seconds before it goes home (0 = the permanent partner); bond tier with Jiraiya needed (2 student, 3 disciple, 4 successor); the chance it answers | chakra 0–500; chance 0–1 | data + `/reload` |
| Jiraiya's chapters easier or longer | `data/noirm/masters/jiraiya.json` → `apprenticeship.arcs[].steps[].amount` | How many beats, blows, seconds or casts a drill or field step wants | 1–200 | data + `/reload` |
| How long he stays at a hot spring | `com.noirm.master.MasterRoaming.SPRING_STAY_DAYS` (4) | In-game days before he moves to the next known spring | 1–14 | code (rebuild) |
| The impress test's act 2 | `com.noirm.jiraiya.ImpressTest.SECONDS` (90), `FLOOR` (0.3) | Seconds to survive; you fail below this share of your health | 30–180; 0.1–0.5 | code (rebuild) |
| The Rasengan minigame's windows | `com.noirm.jiraiya.RasenganDrill.WIDTH` (0.30, 0.18, 0.13), `SPEED`, `CLONE_WIDEN` (0.035) | Window width per stage (share of the bar); swing speed; how much each helping clone widens stage 3 | widths 0.08–0.5 | code (rebuild) |
| Toad oil | `com.noirm.summon.ToadOil` → `SLICK_TICKS` (160), `BURN_TICKS` (100), `BURN_DAMAGE` (2.5), `COMBO_BONUS` (1.5) | How long a slick and its fire last; damage every half second; the combo's extra | — | code (rebuild) |
| The partner's growth | `com.noirm.summon.Summons` → `xpToNext` (30 × level), `XP_HIT`, `XP_KILL`, `MOOD_FOOD`; `Toad.partnerHealth` (20 + 11 per level) | XP per level and per deed; mood per meal | — | code (rebuild) |
| Frog Kata reach | `com.noirm.jiraiya.FrogKata.REACH_PER_HIT` (0.5), `MAX_REACH` (2.5) | Blocks of reach per blow and at most | 0.1–1; 1–4 | code (rebuild) |
| Toad oil as the Sage crutch | `com.noirm.jiraiya.ToadSage.OIL_ENERGY` (20), `OIL_PETRIFY` (0.5), `WHACK_HEALTH` (0.15) | Nature energy per drink; petrification speed under the oil; health the elders' whack costs | — | code (rebuild) |
| Snake summons (Orochimaru's contract) | `data/noirm/summons/snakes.json` → each tier's `chakra`, `seconds`, `bond`, `chance` | As the toads; the partner snake is the medium tier and stays 600 s | chakra 0–500 | data + `/reload` |
| Orochimaru's chapters easier or longer | `data/noirm/masters/orochimaru.json` → `apprenticeship.arcs[].steps[].amount` | Casts, kills, seals or seconds a step wants | 1–200 | data + `/reload` |
| The Mark's fever (his test) | `com.noirm.orochimaru.DarkBargain` → `BREATHS` (10), `MIN_BREATHS` (5), `STAT_PER_BREATH` (40), `MISS_STREAK` (4), `FEVER_SECONDS` (40), `WINDOW_FROM`/`WINDOW_TO` (19–28 of a 30-tick pulse) | Good breaths needed (one fewer per 40 Vitality and per 40 Resolve); misses in a row that fail it; the breathing window | — | code (rebuild) |
| Curse Mark stages | `com.noirm.orochimaru.CurseMark` → `L1_SECONDS` (60), `L1_DRAIN` (2/s), `L2_SECONDS` (30), `EXHAUSTION_SECONDS` (20); the boosts are the effects in `OrochimaruRegistry` (+15 %, +40 %) | How long each level lasts and what it costs | — | code (rebuild) |
| Curse Mark takeovers | `CurseMark.LOW_HEALTH` (0.2), `TAKEOVER_CHANCE` (0.25), `TAKEOVER_CHANCE_HEAVEN` (0.35), `HATRED_LINE` (70), `SURPRISE_CHANCE` (0.01), `SEAL_DAYS` (7) | When it can seize you and how often; how long a seal holds | chances 0–1 | code (rebuild) |
| Edo Tensei's price | `com.noirm.orochimaru.EdoTensei` → `HEALTH_COST` (0.06), `HEALTH_COST_CAP` (0.48), `SECONDS` (600), `COOLDOWN_DAYS` (7), `HEAT` (15) | Max health lost for good per use, and at most; how long the dead walk; days between uses | 0–0.2; 0–0.8 | code (rebuild) |
| His help with implants | `com.noirm.orochimaru.CellStudies` → `PROCEDURE_FACTOR` (0.75), `KABUTO_FACTOR` (0.85) | Rejection chance × this (his procedure: the next implant; Kabuto in your crew: every implant) | 0.3–1 | code (rebuild) |

### Crew mates' eyes and fusions

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| Fusion lessons faster or slower | constants at the top of `com.noirm.ally.CrewFusion` → `FUSION_SECONDS` (4800), `APTITUDE_RATE` (3), `BORN_RATE` (1), `TAUGHT_RATE` (0.35) | Seconds of full-pace study (1,200 = a Minecraft day); pace multipliers by who they are | — | code (rebuild) |
| Which clan is gifted for which mix | same class → `APTITUDE` | Clan id → natures (Senju → Wood…) | — | code (rebuild) |
| A crew mate's Sharingan grows faster | constants at the top of `com.noirm.ally.CrewEyes` → `FIGHT_XP_PER_SECOND`, `HIT_XP`, `DANGER_XP`; tomoe thresholds `Sharingan.STAGE_XP` | Growth points (300 for 2 tomoe, 1,200 for 3) | — | code (rebuild) |
| When "near death" awakens an Uchiha crew mate | `CrewEyes.DANGER_HEALTH` (0.3), `DANGER_RANGE` (24) | Share of max health; blocks | — | code (rebuild) |

### The living world (wave "living world", docs/WAVE_UNIQUE.md Part B)

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| Fewer or more nearly extinct clans in new worlds | `data/noirm/living/tuning.json` → `roll.extinct_share` (0.2), `roll.dominant_share` (0.3), `roll.extinct_lean` | Share of canon clans rolled nearly extinct / dominant; the lean list rolls extinct 2.5× as often | 0–0.5 | `/reload`, then a new world or `/noirm history reroll` |
| Dominant clans turn up more often | `data/noirm/living/tuning.json` → `roll.dominant_weight` (1.5), `roll.extinct_weight` (0.3) | Multiplier on that clan's weight in clan rolls (newcomers, NPCs) | 0.1–3 | `/reload` |
| The last of a clan: bonuses and heat | `data/noirm/living/tuning.json` → `last_of_clan.xp_bonus` (0.2), `heat` (12), `caches` (3), `cache_build_range` (48), `relic_ryo` (600) | Extra training XP share; heat points; relic ruins per extinct clan; blocks; what a foreign relic sells for | — | `/reload` |
| Swordsmen stronger or weaker | `data/noirm/living/tuning.json` → `swordsmen.strength_min` (120), `strength_max` (170), `bounty` (9000), `fallen_chance` (0.14); each era file's `strength` | NPC strength range (× the member's factor); bounty ryo; chance one already fell | — | `/reload` + reroll |
| Who the Seven Swordsmen are | `data/noirm/living/eras/*.json` | Each era's seven members, blades and weight (how often a world rolls it) | 7 members | `/reload` + reroll |
| A blade's power | `data/noirm/living/tuning.json` → `blades.*` (e.g. `samehada_chakra` 14, `kiba_stun` 8, `shibuki_damage` 6, `shibuki_cooldown_ticks` 60, `hiramekarei_max` 3) | Chakra eaten, stun ticks, blast damage and cooldown, stored charges… | — | `/reload` |
| Beasts and masters shuffled differently | `data/noirm/living/tuning.json` → `roll.beast_sealed_chance` (0.45), `beast_free_chance` (0.4), `beast_spawn_range` (80), `master_away_chance` (0.25), `master_away_days_min/max` (2/8) | Starting states; how near a free beast appears; how long a master is away | 0–1 | `/reload` + reroll |
| The Bloodline Purge more or less often, easier to end | `data/noirm/living/tuning.json` → `purge.chance` (0.3), `heat` (15), `camps` (4), `refugees_per_camp` (3), `rescues_to_end` (8), `rescue_ryo` (120) | Chance per world; heat for kekkei genkai users; camps; refugees saved to end it | — | `/reload` |
| Background events (the chronicle) | `data/noirm/living/tuning.json` → `chronicle.events_per_day_max` (2), `event_chance` (0.6), `parent_hurt_chance` (0.25), `parent_killed_chance` (0.06), `kage_dies_chance` (0.04) | Events per day; chances a raid hurts or kills a parent | — | `/reload` |
| Origins: start, gear, trust, parents | `data/noirm/living/origins/<id>.json` (`start`, `gear`, `ryo`, `trust.shop`, `trust.heat`, `parents`, `quest`, `weight`) | Where you start (village, town, wild, far_wild, mountain), what you carry, shop price factor, starting heat | shop 0.5–1.5 | `/reload` (new characters) |
| Origin rerolls and first quests | rerolls: the world's run settings since 0.43.0 (the World Table, `/noirm run rolls origin <n>`); `data/noirm/living/tuning.json` → `earn_ryo` (300), `root_kills` (3), `meditate_seconds` (60), `quest_ryo` (200) | Rerolls in the creator; quest goals; quest reward | — | `/reload` |
| Parents teach more often, heal faster | `data/noirm/living/tuning.json` → `parents.teach_cooldown_days` (1), `visit_range` (64), `lost_find_range` (24), `hurt_days` (3), `drill_xp` (40) | Days between lessons; blocks; days hurt; drill XP | — | `/reload` |
| How long your childhood friend stays, and when they come home | `data/noirm/living/tuning.json` → `rival.friend_days` (5), `friend_home_wins` (3), `friend_xp` (45) | Days before they leave; times you beat them before they stop; what a spar with them teaches | — | `/reload` |
| What your parents hand you | `data/noirm/family/<trade>.json` → `gifts`, `corner`; `data/noirm/living/tuning.json` → `parents.gift_days` (3) | The things, the blocks of their corner of the house, and how many days between gifts | days 1–10 | `/reload` |
| The rival grows faster or slower | `data/noirm/living/tuning.json` → `rival.growth_per_day` (1.5), `catch_up_gap` (0.3), `catch_up_factor` (2), `max_level` (200), `start_factor` (1) | Level points a day; how far behind before they push harder; cap; start vs your power | growth 0–5 | `/reload` |
| The rival shows up less, takes less | `data/noirm/living/tuning.json` → `rival.enabled` (true), `action_chance` (0.7), `flee_health` (0.3), `win_ryo_share` (0.1), `master_away_days` (2), `beaten_xp` (80) | Chance they act each day; health share at which they flee; share of your ryo they take when they win | — | `/reload` |

### Amado and his labs (docs/WAVE_GENETICS.md G2)
| Wish | Where | Meaning | Safe range | How |
|---|---|---|---|---|
| His procedures cost more / less | `data/noirm/masters/amado.json` → `lessons[].ryo` (surgery 3000, kill switch 800) and `trial` (samples, lab notes, wait days) | Ryo, then the errands and days before he operates | ryo 0–20000 | data + `/reload` |
| He trusts you sooner / later | `amado/Amado` → `TRUST_BOND` (10, the "acquaintance" bond tier) | Bond needed before he offers his deal | 0–150 | code |
| What he loves as gifts | `amado.json` → `apprenticeship.loves`, `likes`, `dislikes` | Items and how much bond they give (the usual gift rules) | — | data + `/reload` |
| More or fewer labs | `data/noirm/worldgen/structure_set/amado_labs.json` → `spacing` (60), `separation` (30); biomes: `tags/worldgen/biome/has_structure/amado_lab.json` | Chunks between lab chances (a lab per ~60×60 chunks at most) | spacing 30–200 | data, new chunks only |
| Labs nearer spawn | `amado/AmadoLabStructure` → `MIN_DISTANCE` (800) | No lab within this many blocks of the world's centre (0, 0) | 0–3000 | code |

### Prosthetic arms and the Kote (docs/WAVE_GENETICS.md G2 part 2)

| I want… | Where | What it does | Safe range | Apply |
|---|---|---|---|---|
| Arms lost more / less often | code `prosthetic/Prosthetics` → `LOSS_CHANCE` (0.04), `LOSS_HEALTH` (0.3), `LOSS_HEAVY` (8) | Chance a blade, blast or heavy hit takes an arm when it leaves you below this share of health (× config `gore.intensity`; off with gore off) | 0–0.3 | code |
| Stumps hurt more / less | code `Prosthetics` → `STUMP_MELEE` (−0.2), `STUMP_JUTSU_COST` (0.25) | Melee damage and jutsu cost per bare (or broken) arm | −0.5–0, 0–1 | code |
| Stronger / weaker arms | code `Prosthetics.Kind` | Per arm: melee, damage taken, module slots, wear, parts to build (veteran 0.05/0/1/1/4, combat 0.15/−0.03/2/0.7/8, scientific 0.25/−0.05/3/0.5/16) | | code |
| Arms wear faster / slower | code `Prosthetics` → `WEAR_PER_DAMAGE` (0.6), `MODULE_WEAR` (2), `REPAIR_PER_PART` (25) | Integrity lost per damage point and per module use; restored per scientific part | | code |
| The absorbing seal | code `Prosthetics` → `ABSORB_CHANCE` (0.4), `ABSORB_CHAKRA` (2), `ABSORB_WEAR` (4) | Chance to drink an elemental hit, chakra per damage point, wear per drink | 0–1 | code |
| Fitting prices | data `masters/amado.json`, `masters/medic_tsubaki.json` → `fit_*_arm`, `repair_prosthetic` `ryo` | Ryo per fitting (parts come from `Kind`) | | data + `/reload` |
| Module costs and powers | code `Prosthetics.Module` (parts), `MODULE_IRON` (2); data `jutsu/prosthetic/*.json` | Parts per module at the tool bench; the module jutsu's numbers | | code / data |
| Scroll tiers | code `prosthetic/Kote.Tier` | Power × a full cast, shop weight, price: crude 0.45/50/120, standard 0.7/32/350, fine 0.9/14/900, masterwork 1.15/4/2600 | | code |
| The Kote itself | code `Kote` → `CAPACITY` (3), `COOLDOWN` (30 ticks), `RECORD_CHAKRA` (30), `MASTERWORK_CHANCE` (0.25), `LAB_CHILD_EDGE` (0.25) | Scrolls held, ticks between shots, recording cost, masterwork odds | | code |
| Harder / easier to cheat | code `Kote` → `SEEN_RANGE` (32), `SEEN_COS` (0.2) | How far an examiner or master sees, and how wide (0.2 ≈ 78° off their look) | | code |
| More / fewer ninjas with Kotes | data `encounters/*.json` → `kote_chance` (squad 0.2, rogue_band 0.15, kara_cell 1.0) | Chance per member to carry a Kote | 0–1 | data + `/reload` |

### Science that trains (docs/WAVE_SCIENCE.md, 0.41.0)

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| More (or fewer) modern worlds | data `living/tuning.json` → `tech.modern_weight` (40), `tech.classic_weight` (60) | Relative odds of each tech age when a world rolls its history (`/noirm world tech` sets it) | 0–100 | data + `/reload` (new worlds) |
| The dream scroll teaches more / higher | code `science/Simulator` → `SHARE` (0.8), `CAP` (60), `CAP_BONUS` (15), `MAX_TICKS` (12000) | A dreamt fight's XP × a real one; the stat it stops teaching at; what the dream powder adds; a session's length in ticks | 0.3–1; 30–100 | code |
| How many you dream of, how strong | code `Simulator` → `MAX_COPIES` (3), `LEVELS` (0.75, 1, 1.25, 1.5) | Copies per session; copy strength choices | | code |
| Weighted suit | code `science/TrainingGear` → `SUIT_SLOW_PER_LEVEL` (0.05), `SUIT_XP_PER_LEVEL` (0.12), `SUIT_VITALITY_FROM` (3), `DROP_AFTER_TICKS` (6000), `LIGHT_SPEED` (0.25), `LIGHT_TICKS` (1200) | Speed lost and body XP gained per dial level; when Vitality counts; how long to wear it before dropping it pays; the speed boost and how long | | code |
| Drain band, blindfold | code `TrainingGear` → `DRAIN_PER_SECOND` (0.02), `DRAIN_XP` (1.6), `BLIND_XP` (2) | Share of max chakra drained a second; Reserves and CTL XP ×; dodge XP × blindfolded | | code |
| Training drugs | data `pills/<drug>.json` → `effects[].amount`, `seconds`, `crash`, `toxicity`, `cooldown`, `recipe` | XP ×, length, the crash, toxicity, the wait before another, the brew | | data + `/reload` |
| Overdrive harm | code `science/Drugs` → `harmChance` (crude 0.25, standard 0.12, refined 0.05, perfect 0), `HARM_POINTS` (1) | Chance the serum takes a stat point for good, by grade | 0–1 | code |
| The way into the mindscape | code `mind/MindWays` → `ALONE` (180), `WAY` (45), `FALLS` (15), `SEAL` (5), `FALLS_BLOCKS` (6), `FALLS_REACH` (4) | Seconds of meditation before the door opens: alone, with Taiko's The Way In, at falling water, with the mind seal; falling-water blocks needed and how far to look | 1–600 | code |
| Mindscape gifts | code `mind/Mindscape` → `CHAIN_WIL` (2), `CHAIN_CTL` (1), `ACCEPT_WIL` (3), `INHABITANT_WIL` (1), `WEAKNESS_CHANCE` (0.35), `WEAKNESS_CHANCE_STEP` (0.15), `WEAKNESS_CHANCE_MAX` (0.8) | Willpower and control per chain win; for the dark self; per inhabitant; the chance your fear takes a weakness and how it grows per try | 0–5; 0–1 | code |
| Waking shaken, time limits | code `Mindscape` → `SHAKEN_TICKS` (3600), `SHAKEN_CHAKRA` (0.5), `MAX_TICKS` (12000), `WAKE_SNEAK_TICKS` (60), `LEASH` (22) | How long a loss weakens you and the chakra kept; the longest visit; sneak time to wake; how far from the hall before you wake | | code |
| Trial lengths and pressure | code `mind/TrialLogic` → `HALL_SECONDS` (40), `DARK_SECONDS` (120), `BEAST_SECONDS` (90), `KAMA_SECONDS` (35), `CELLS_SECONDS` (45), `FIGHT_SECONDS` (180), `HALL_GRIP_*`, `ACCEPT_*`, `TUG_*`, `KAMA_*`, `CELLS_*` | Seconds to endure each trial; how fast each gauge rises and falls | | code |
| Genjutsu resistance from the mind | code `mind/MindData` → `ENDURE_STEP` (600), `ENDURE_RESIST` (0.05), `ENDURE_CAP` (0.25), `HALL_RESIST` (0.05), `ACCEPT_RESIST` (0.10), `RESIST_CAP` (0.35); `MindWays.ILLUSION_RESIST` (0.05) | Ticks of genjutsu endured per step and what a step gives, its cap; the hall and acceptance bonuses; the total cap; Taiko's lesson | 0–0.6 | code |
| Calmer inhabitants | code `MindWays` → `KAMA_RESOLVE_FACTOR` (0.6), `CURSE_QUIET_FACTOR` (0.5), `CELLS_HOLD_FACTOR` (0.6) | Kāma feeding ×, curse mark takeover odds ×, Hashirama cell change × after beating their trial | 0–1 | code |
| Masters' views on tech | data `science/tech_views.json` → `views.<master>` (`scorn`, `frown`, `shrug`, `likes`) | What each master thinks; scorn −4 bond, frown −2, likes +1 (classic masters without bond: a day without lessons) | | data + `/reload` |
| Prices | code `science/ScienceShop` → `SUIT`, `GAUGE`, `DREAM`, `BLOOD`… , `CLASSIC_MARKUP` (1.6) | Ryo per item; the black market's markup in a classic world | | code |
| Kara cell loot | code `science/ScienceLoot` → `REAGENT_CHANCE` (0.6), `DRUG_CHANCE` (0.4), `NOTES_CHANCE` (0.12), `FORMULA_CHANCE` (0.2) | Chance per Kara cell member | 0–1 | code |
| Bench recipes | code `science/LabRecipes.ALL` | What each lab item costs at the tool bench | | code |

### The world table and run settings (docs/WAVE_UNIQUE_RUNS.md, 0.43.0)

Most of these are set per world on the World Table before the world is made, or later with `/noirm run ...` (cheats).

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| Where the tiers start | data `run/tiers.json` → `civilian` (0.10), `genin` (0.04), `chunin` (0.015), `jonin` (0.005), `kage` (0.001) | The lowest base share (of its category) for each tier; anything rarer than `kage` is Sage | 0–1, falling | data + `/reload` |
| Presets | code `run/RunPreset` | Each preset's rerolls, tier multipliers, jinchūriki chance, kekkei genkai and eyes multipliers, era, people, storyteller, quirk chance | | code |
| Limits and pity | code `run/RunSettings` → `MAX_ROLLS` (20), `MAX_MULT` (10), `PITY_STEP` (0.25), `DEFAULT_JINCHURIKI` (0.03), `DEFAULT_QUIRK` (1/3) | Most rerolls per part; highest multiplier; odds a pity miss adds; born jinchūriki default; surprise quirk default | | code |
| Scarce chakra | code `run/RunRules` → `SCARCE_CHAKRA` (0.5), `SCARCE_REGEN` (0.5), `SCARCE_MELEE` (1.2), `SCARCE_HEALTH` (0.2) | Max chakra ×, regen ×, melee damage ×, extra health share | | code |
| The Sealless gift | data `traits/sealless.json` → `weight` (2) | How often it's rolled (a rare gift) | 0–10 | data + `/reload` |

### Hits that land and power moments (docs/WAVE_UNIQUE_RUNS.md wave 2, 0.44.0)

Your own feel options live in `config/noirm-client.toml` → `[feel]` (or `/noirm feel ...` in game): `shakeStrength`
0–100, `flashes`, `powerMoments` FULL/SHORT/OFF, `speedLines`.

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| When a hit is felt, echoes, craters | code `impact/Impact` → `MIN_WEIGHT` (0.3), `ECHO_WEIGHT` (0.5), `CRATER_WEIGHT` (0.85) | Impact weight (0–1: damage ÷ max(20, max health) × 1.6, +0.1 for heavy blows) where each part starts | 0–1, rising | code |
| Longer hit stop | code `impact/Impact` → `MAX_HITSTOP_BONUS` (4) | Extra hit-stop ticks at weight 1 (scaled from `MIN_WEIGHT`) | 0–6 | code |
| Who feels it | code `impact/Impact` → `SHAKE_RADIUS` (16), `FRAME_RADIUS` (24), `CRATER_COOLDOWN` (40) | Blocks the shake and the impact frame reach; ticks between craters under one target | | code |
| The finisher | code `impact/Impact` → `FINISHER_HEALTH` (0.10), `FRAME_MIN_HEALTH` (10) | An ender leaving less than this share of health gets the frame; frailer targets never do | | code |
| The frame itself | code `client/impact/ImpactFrame` → `DURATION_MS` (120), `COOLDOWN_MS` (1500); look in `shaders/program/impact_frame.fsh` | How long it holds; shortest gap between two | 60–250 | code |
| Speed lines | code `client/impact/SpeedLines` → `START` (0.5), `FULL` (1.3) | Blocks per tick where lines begin and are full (a sprint is ~0.28) | | code |
| Power moments | code `impact/PowerMoments` → `FLINCH_RADIUS` (8), `Form` sky colours; `client/impact/PowerMomentClient` → `SKY_TICKS` (110), `TITLE_TICKS` (70) | Who flinches; each form's sky tint; how long the sky and the title card last | | code |
| Which modes have a moment | data `jutsu/**.json` → `mode.moment` (`"jugo"`, `"akimichi:3"`) | The form (and stage) a mode plays when switched on; gates always do | a `PowerMoments.Form` id | data + `/reload` |

### Gifts and flaws (docs/WAVE_UNIQUE_RUNS.md wave 3, 0.45.0)

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| More or fewer gifts, flaws, hidden gifts | the world table (Odds → Gifts) or `/noirm run gifts|flaws|hidden` | Base gifts at birth (extras: +1 at 50 %, +1 more at 25 %); the most flaws; the share hidden (0 also turns sleeping gifts off) | 1–5; 0–3; 0–100 % | at once (new characters) |
| A gift's numbers, weight, family, cure | `tools/traitgen/gen_gifts.py` (the table), then rerun; the older 38 are their own JSON in `data/noirm/traits/` | `modifiers` (perk → amount), `weight` (how often), `cure` (`stat`, `points` of training) | | rerun + `/reload` |
| Clans bias gifts harder or softer | code `traits/Talents` → `BIAS_POWER` (1.5) | A clan's ×b becomes ×b^this | 1–2 | code |
| How many late bloomers | code `traits/Talents` → `BLOOM_PER_HIDDEN` (0.6) | Share of characters with a sleeping gift, × the hidden setting (25 % → 15 %); weak starts always | 0–1 | code |
| When hidden gifts show and sleeping ones wake | code `gifts/Gifts` → `REVEAL_MIN_DAY`/`MAX` (3/40), `WAKE_MIN_DAY`/`MAX` (14/35), `CRISIS_HEALTH` (0.25), `CRISIS_CHANCE` (0.5) | Days lived; the crisis health share and its chance | | code |
| Strong and weak starts | code `gifts/Gifts` → `STRONG_START` (3), `WEAK_START` (0), `ENVY_BASE`/`STEP`/`MAX` (6/3/15), `DREAM_BY_DAY` (2) | The start score (gift +1, mixed +0.5, flaw −1) for each; the hunters' heat from envy | | code |
| The rule gifts | code `gifts/GiftRules` → `ROD_CATCH` (0.35), `ROD_TAKEN` (1.3), `TIME_STRONG`/`WEAK` (1.15/0.9), `WATCHES_TO_LEARN` (3), `HEMO_CHANCE` (0.35), `HEMO_MIN_DAMAGE` (3), `HEMO_FREEZE_TICKS` (40) | Rod catch chance and the uncaught multiplier; Night/Sun-born damage and chakra regen; Photographic Memory's watches; Hemophobia | | code |

### The VFX base and the beast cloak (docs/WAVE_UNIQUE_RUNS.md wave 4, 0.46.0)

Your own effect options live in `config/noirm-client.toml` (or `/noirm vfx ...` in game): `vfxIntensity`
LOW/HIGH/INSANE, `vfxFullDistance` 8–256 blocks (48). Effect and cloak files are **assets** (a resource pack can
override them): edit, then F3+T reloads them in a running game.

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| An effect's colours, sizes, timings | `assets/noirm/vfx/effects/<id>.json` → `duration`, `follow`, `layers[]` (`type` shell/flames/glow/ring/pop/particles, `colors` core/mid/edge `#RRGGBB`, `size`, `alpha`, `time`, `delay`, `count`, `speed`, `inflate`, `bubble`, `wobble`, `height`, `ink`, `kind`) | One layer each; the field list is at the top of `vfx/fx/EffectDef` | sizes 0–4 blocks, alpha 0–1 | F3+T, `/noirm vfx play <id>` |
| A beast's cloak look | `assets/noirm/vfx/cloak/<1-9>.json` → `v1`, `v2`, `full` (three tones each), `shell` (`flames` 12, `flame_height` .55, `alpha` .62 = how see-through the version 1 coat is; `inflate`, `bubble`, `wobble` unused since 0.47.1, when the outer shell went), `tail` (`style`, `length` 1.9, `thickness` .2, `segments` 10, `curl`, `lift`, `sway`, `spread`), `features`, `particles` | Shell: blocks out from the skin, how much it boils and heaves, flame tongues; tail: blocks long and thick, links, shape of the rest pose | inflate 0.05–0.4, length 1–3.5 | F3+T, `/noirm cloak preview <beast> v1` |
| How much each intensity draws | code `vfx/VfxSettings` → `Intensity` (rings, stacks, flames, particles, tail links, glow, ink) | Shell mesh rings × stacks; flame and particle multipliers; tail links multiplier | | code |
| The coat (0.47.1) | code `client/vfx/CloakLayer` → `V2_ALPHA` (.88), `FULL_ALPHA` (.85), `BREATH` (.08) | The version 2 and full coats' opacity; how much the coat breathes | | code |
| The flame shroud (2026-12-14) | `assets/noirm/vfx/cloak/<1-9>.json` → `aura` → `v1`, `v2`, `full`: `style` (`flame`, `boil`, `smoke`, `wisp`), `reach` (.10–.13), `alpha` (.55–.75), `calm` (.25–.3), `battle` (.7–.95), `trail` (.45–.5); code `client/vfx/CloakLayer` → `RISE` (.8), `RISE_FLAME` (1.3), `TRAIL` (.35); `client/vfx/ClientCloaks` → `BATTLE_HOLD` (100 ticks), `BATTLE_UP` (.2), `BATTLE_DOWN` (.025); `vfx/AuraDrive` (power from tails) | Per stage: the flames' look, blocks off the skin, how solid, how hard they flicker calm and in a fight, how far they stream back when you run; how far tops stand up; how long a fight keeps them wild and how fast they flare and settle | reach 0.05–0.3, calm/battle 0–1 | F3+T, `/noirm cloak preview <beast> v1` |
| Tail size and calm (2026-12-14, 0.48) | code `biju/TailLash` → `lengthScale` (1.4 version 1, 1.6 version 2 and full mode), `thickScale` (1.35 / 1.5); `client/vfx/TailRig` → `SWAY` (.5), `STIFF_TIP` (.12), `DAMPING` (.79) | How much longer and thicker every tail is than its file says (the reach follows the length); how much they sway at rest; how hard the tips hold their shape and keep their swing | length 1–2 | code |
| How tails swing | code `client/vfx/TailRig` → `STIFF_ROOT` (.3), `STIFF_TIP` (.09), `DAMPING` (.82), `LASH_TICKS` (7) | How hard each link pulls back to its rest pose (root to tip); speed kept each tick; how long a lash whips | stiff 0.05–0.6, damping 0.6–0.95 | code |
| How hard tails hit | code `biju/TailLash` → `BASE_REACH` (2.4) + `REACH_PER_TAIL` (.25), `BASE_DAMAGE` (2) + `DAMAGE_PER_TAIL` (.6), `COOLDOWN` (32) − `COOLDOWN_PER_TAIL` (2), `MIN_COOLDOWN` (12), `KNOCKBACK` (.55) | Blocks of reach, damage, ticks between lashes, shove | | code |
| Tail attacks (0.48) | code `biju/TailLash` → `Kind` (wind-up ticks and damage share: jab 5 / 1, stab 7 / 1.3, sweep 9 / .8, grab 10 / .9, slam 12 / 1.8), `SLAM_COOLDOWN` (40), `SLAM_RADIUS` (2), `STAB_EXTRA` (1.5), `SWEEP_MIN` (3), `GRAB_CHANCE` (.1), `MISS_SLACK` (1) | How long each strike winds up (heavier stages add a third or half a tick per tail) and how hard it lands; ticks between your heavy slams and how wide they land; how far past reach a stab goes; enemies for a sweep; how often a strike grabs; how far a target can step and still be hit | windup 2–20 | code |
| Tail guard (0.48) | code `biju/TailGuard` → `GUARD_SHARE` (.6), `COST_PER_DAMAGE` (8), `DEFLECT_COST` (15), `SWAT_KNOCKBACK` (.4); `biju/BondStep` → `guard` (0, .2, .4, .5, .6, .75 by step); `biju/BeastMood` → `guard` | Share of a hit a free tail takes; beast chakra per point of damage it takes; extra to swat a projectile; how far it shoves the attacker; the chance a free tail guards at each bond step and mood | share 0.3–0.9 | code |
| The beast's chakra (0.48) | code `biju/BeastChakra` → `POOL` (2,000 per tail, Nine-Tails 20,000), `V1_SHARE` (.25), `V2_SHARE` (.6), `TAKEOVER_SHARE` (.6), `CLOAK_SECONDS` (24) + `CLOAK_SECONDS_PER_TAIL` (2), `FULL_MODE_SECONDS` (150), `REFILL_PER_SECOND` (.0025), `TIRED_TICKS` (160); `biju/BondStep` → `refill`, `burn`; `limiter` (the hook for a later chakra limiter) | Each beast's whole pool; how much of it version 1, version 2 and the beast in control open (full mode opens all); seconds a cloak lasts on its own chakra; the share of the pool refilled each second with the cloak off (× the bond step); how long you're tired after it runs dry; how fast each bond step refills and how hard version 2 burns | shares 0–1 | code |
| Each beast's power (0.48) | code `biju/BeastPowers` → `ROWS` (guard bonus, guard share, shell, tail damage, knockback, reach, grab chance, refill, speed per beast), `MATATABI_FIRE` (4 s), `SON_FIRE` (3 s), `SAND_TICKS` (40), `ACID_TICKS` (60), `INK_TICKS` (30), `SENSING_RANGE` (24) | What each beast adds: Shukaku guards more, Isobu's shell, Son Gokū's lava, Kokuō's speed and knockback, Gyūki's reach and grabs, Kurama's refill; how long fire, sand, acid and ink last; how far Kurama senses | | code |
| The living beast (0.48) | code `biju/BeastLife` → `VOICE_GAP` (1,200 ticks), `MOOD_TICKS` (2,400), `ANGRY_BOND` (-30), `NAME_BOND` (50), `CURIOUS_RANGE` (32), `STRONG_RATIO` (1.5), `LOW_HEALTH` (.35); `biju/BeastMood` (share, guard, refill per mood) | Ticks between its comments; how long it stays proud or angry; below which bond it's always angry; the bond where it tells you its name and breaks genjutsu; how near another beast makes it curious; how much stronger an enemy must be for a warning; the health share for its warning | | code |
| Burns and scars (off since 0.47.1: `SCARS_SHOWN` false) | code `biju/CloakLooks` → `BURN_PER_HIT` (.35), `BURN_FADE_PER_SECOND` (3/3600) | Scar added every 2 s of version 2 (3 = deepest); fades with the cloak off (all of it in an hour) | | code |
| When the seal glows (off since 0.47.1: `SEAL_SHOWN` false) | code `biju/CloakLooks` → `STIR_AFTER` (100), `STIR_HURT` (.5), `STIR_DYING` (.25); NPC cloaks `NPC_TAILS` (3) | Ticks it glows after the beast speaks or the cloak ends; health shares for glow 2 and 3; tails an NPC jinchūriki draws | | code |
| The V2 skeleton, burns, marks, seal | `tools/skingen/gen_cloak.py`, then rerun | The overlay textures in `textures/entity/cloak/` | | rerun + F3+T |
| What village, outpost, Falls and lab chests hold | `tools/lootgen/gen_structure_loot.py` (the tables at the top), then rerun; which building uses which table: code `world/village/VillageLoot.forLot` | Per table: pools of (rolls min–max, entries (item, weight, count min–max), chance); `ryo:N` is a pouch of N ryo | | rerun + `/reload` (chests nobody opened yet) |

### Trait growth and chakra identity (docs/WAVE_UNIQUE_RUNS.md wave 5, 0.47.0)

`/reload` applies the data files live. `trait_growth/rules.json`, the combos and flips and the lesson prices are written by
`tools/traitgen/gen_growth.py` (`RULES`, `MASTER_PRICES`, the `gift(...)` lines): to keep a change, make it there and rerun;
editing the JSON is fine for trying a number.

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| Gifts grow faster or slower | `data/noirm/trait_growth/rules.json` → `thresholds` (30, 90, 200, 400), `linked_points` (2), `other_points` (1), `family_stats` | Growth points for tiers II–V; points per stat point for gifts of a linked family and for the rest; which stats feed which family | thresholds rising; points 0–5 | `/reload` |
| How strong each tier is | `rules.json` → `scales` (1, 1.25, 1.5, 1.8, 2.25) | The multiplier on a gift's good modifiers at tiers I–V | 1–3, rising | `/reload` |
| Losing a tier on death | `rules.json` → `lose_chance` (0.02) | The chance a death knocks one tier II+ gift down a tier | 0–0.2 | `/reload` |
| When a master will raise a gift | `rules.json` → `master_share` (0.5), `masters` (master → families) | How far toward the next tier you must be (V always needs it full); which families each master teaches | 0–1 | `/reload` |
| What a master charges | `gen_growth.py` → `MASTER_PRICES` (writes the `raise_gift` lesson's `ryo` in `data/noirm/masters/<master>.json`) | Ryo per lesson | | rerun + `/reload` |
| Combos, flips, their numbers | `tools/traitgen/gen_growth.py` (the `gift(...)` lines: flips first, then combinations), then rerun | `recipe` (gift → minimum tier), `recipe_nature`, `modifiers` | | rerun + `/reload` |
| A chakra texture's odds, colour, perk, particles | `data/noirm/chakra/textures/<id>.json` → `weight`, `chance` (rare ones, 0.01), `color`, `nature_bias` (nature → ×weight), `modifiers`, `particle` | How often it rolls; rare chance per character; its colour; which natures favour it; its small perk; its particles (spark, frost, ember, dust, shard, ink, light, gold, glow) | perks 0–0.1 | `/reload` |
| A chakra quality's odds and perk | `data/noirm/chakra/qualities/<id>.json` → `weight`, `modifiers`, `shade` | How often; its perk; the shade it starts you at | | `/reload` |
| How fast chakra darkens or brightens | code `chakra/ChakraEvents` → `KILL_VILLAGER` (−10), `KILL_YIELDED` (−8), `CREW_DIED` (−10), `MANGEKYO` (−25), `SPARE` (+5), `RECRUIT` (+3), `DARK_SELF_ACCEPTED` (+25) | Shade change per event (−100 to +100) | | code |
| When the quality turns | code `chakra/ChakraIdentity` → `TURN` (60), `RETURN` (30) | Shade past ±60 turns it dark or pure; back inside ±30 the born quality returns | | code |
| Nature strengths | code `chakra/ChakraIdentity` → `WEAK` (0.85), `STRONG` (1.15), `WEAK_CHANCE`/`STRONG_CHANCE` (0.25/0.25) | Affinity multiplier; the odds per born nature | 0.5–1.5 | code |

### The Sharingan (docs/WAVE_SHARINGAN.md, 0.54.0)

| Wish | Where | What it does | Default | How |
|---|---|---|---|---|
| Copying other players on or off | `config/noirm-common.toml` → `eyes.copyPlayers` | Whether a Sharingan copies jutsu from players | true | config file |
| The eye icons on or off | `config/noirm-client.toml` → `eyeIcons`, or `/noirm vfx eyes <true\|false>`, or the Eyes screen | The two eyes in the corner | true | in game |
| What each branch gives | constants at the top of `dojutsu/TomoeTree.java` | Seal range, earlier warnings, genjutsu reach, time and cost, speed, windows, perception, XP per point | 16/24 blocks, 6 ticks, +4, ×1.4, ×0.75, +10%, +1 tick, +25%, 900 | code (ask Claude) |
| The moments and the timing shock | constants at the top of `dojutsu/TomoeMoments.java` | How long and how strong the shock is, early XP, what counts as a last stand, untouched or a shield | 2 min, 20%, 60 XP, 20% health, 5 in a row, 30% health | code (ask Claude) |
| Watches to copy, and titles | constants at the top of `dojutsu/CopyLedger.java` | 1 for a plain jutsu, 5 for a clan secret, 12 for a kekkei genkai; 3 for the second star | as said | code (ask Claude) |
| Mirror strike | constants at the top of `combat/MirrorStrike.java` | How long the move is ready, its wait, chakra and damage | 1.5 s, 10 s, 15, ×1.3 with Body 3 | code (ask Claude) |
| The awakening scene and the blur | `client/eyes/AwakeningScene.java` (`OPEN`, `BACK`, `LENGTH` in ms), `client/eyes/SharinganBlur.java` (`FROM`) | When the eyes open, when the view returns, from what pressure the world blurs | 480, 1130, 1500; 75 | code (ask Claude) |

### The Mangekyō and Susanoo (docs/WAVE_MANGEKYO.md, 0.55.0)

| Wish | Where | What it does | Default | How |
|---|---|---|---|---|
| When a Susanoo breaks blocks | `config/noirm-common.toml` → `eyes.susanooBreaks` | `never`; `whole` (once it stands on legs it walks through trees and houses, and its blade cuts the ground); `always` (its heaviest blows from the start). It all grows back | whole | config file |
| Does black fire creep over blocks | `config/noirm-common.toml` → `eyes.amaterasuSpreads` | `always`, `singleplayer` or `never` | singleplayer | config file |
| How long Kotoamatsukami rests | `config/noirm-common.toml` → `eyes.kotoamatsukamiRestDays` | Minecraft days between two uses | 365 | config file |
| Music of the great powers | `config/noirm-client.toml` → `powerMusic`, or `/noirm vfx power_music <0-100>` | The deep drums and the low voice under a great push, a moon and Utsuro (0: none) | 100 | in game |
| How loud the eyes are | `config/noirm-client.toml` → `eyeVolume`, or `/noirm vfx eye_volume <0-100>`, or the Eyes screen | Opening, closing, the eye arts and the heartbeat, next to other sounds | 100 | in game |
| Each eye power's numbers | `data/noirm/jutsu/mangekyo/<power>.json` | Chakra, cooldown, range, damage, how long it lasts | per file | tuning data pack, `/reload` |
| What Susanoo stops, costs and holds | constants at the top of `dojutsu/Susanoo.java` | Damage taken by stage, its strength, chakra a second, XP per stage, clash losses | 45/30/15%; 60/140/260; 3/5/7; 150/600; 95 | code (ask Claude) |
| How much room it needs | constants at the top of `dojutsu/SusanooRoom.java` | Height by stage and how far it shrinks to fit | 2.8/5.4/7.6 blocks; 70%, 52% | code (ask Claude) |
| Strain | constants at the top of `dojutsu/Mangekyo.java`; per power in `dojutsu/MangekyoAbility.java` | Where the marks and the blindness come, what each use costs the eyes | 30/60/80/90/100; 2 to 12 | code (ask Claude) |
| The rest of the eye arts | constants at the top of `dojutsu/MangekyoArts.java` and `dojutsu/BlackFire.java` | Thorns, spheres, marks, crows, still time, the cord, how far black fire creeps | as said there | code (ask Claude) |
| How ninjas use their eyes | constants at the top of `dojutsu/EyeTactics.java` | Rest between two powers, when a crew mate thinks it worth the strain | 120 ticks less 10 a class; 60% of its own strength | code (ask Claude) |
| Fighting blind | constants at the top of `dojutsu/BlindFight.java` | How far you hear by level, and the XP for the next | 12/18/26 blocks; 60/240 | code (ask Claude) |
| The Uchiha canon names | `data/noirm/living/named/uchiha.json` | Who walks the world, how strong, their bounty; how often one more is seen | 8% a day, 2 at once | tuning data pack, `/reload` |
| How often ninjas have a Mangekyō | `dojutsu/MangekyoNpcs.java` → `NPC_CHANCE`; crew: `ally/CrewMangekyo.java` → `EDGE_CHANCE` | Share of 3-tomoe Uchiha; a crew mate's chance when it nearly dies | 8%; 12% | code (ask Claude) |

### Bodies and the creator (docs/WAVE_CREATOR_SCREEN.md, 0.60.0)

| Wish | Where | What it does | Default | How |
|---|---|---|---|---|
| Height only for looks | `config/noirm-common.toml` → `body.heightMatters` | Whether tall arms reach further and short legs are quicker | true | config file |
| How much height matters | top of `creator/Stature.java` | Reach and speed at the tallest and the shortest; how tall a body's box may get | +0.45 / -0.30 blocks; -5% / +6%; 1.95 | code (ask Claude) |
| When training shows | `creator/Stature.java` → `SHOWS` | (Taijutsu + durability) / 2 for each step of muscle | 22, 38, 56, 78 | code (ask Claude) |
| How fast hair grows | `config/noirm-common.toml` → `body.hairGrowthDays` | Days for one step of length; 0: never | 8 | config file |
| The childhood moments and what they give | `data/noirm/childhood/*.json` | Three moments for each age (4, 8, 12), three choices each | +1 to a stat, or a small perk | tuning data pack, `/reload` |
| The creator's music | the note in its tray, or `config/noirm-client.toml` → `creatorMusic`; how loud: the game's Music slider | Quiet strings while you make yourself | on | in game |
| What each clan's children wear, their painted signs | `gear/StartingClothes.java`, `creator/ClanMarks.java` | Items a newcomer starts with; the sign that is on by default | see the files | code (ask Claude) |

### Both eyes (docs/WAVE_BOTH_EYES.md, 0.56.0)

| Wish | Where | What it does | Default | How |
|---|---|---|---|---|
| Ninja who fear your eyes | `config/noirm-common.toml` → `eyes.fear` | Whether ninja who see an open Rinnegan, Mangekyō or three tomoe run, freeze or speak | true | config file |
| No massacre | `config/noirm-common.toml` → `eyes.uchihaMassacre` | Whether the Uchiha night can come | true | config file |
| Kotoamatsukami on players | `config/noirm-common.toml` → `eyes.kotoamatsukamiOnPlayers` | Whether a thought can be planted in a player | true | config file |
| How dark the focused Byakugan is | `/noirm vfx dark_view <0-100>` or the Eyes screen | Dark view of the held focus key | 100 | in game |
| How easily minds are taken | constants at the top of `genjutsu/GazePower.java` | Strength per tomoe, skill and star; how long a mind stays held | 0.5 a tomoe; 400 ticks for an equal | code (ask Claude) |
| How many minds you hold | top of `genjutsu/MindControl.java` | Room by skill and eyes | 2/4/6, 24 at most | code (ask Claude) |
| Eye duel, elites who were never there, planted thoughts | top of `genjutsu/EyeDuel.java`, `NeverThere.java`, `PlantedThought.java` | Beats, timing, chance, days | 6 or 9 beats; 42%; 7 days | code (ask Claude) |
| Riding a beast, the eye crow | top of `biju/BeastRide.java`, `entity/EyeCrow.java` | How far a ridden beast sees; when the crow helps | 110 blocks; 35% health | code (ask Claude) |
| Black fire | top of `dojutsu/BlackFire.java`, `FlameShape.java` | Most flames at once, tearing it off, uses per shape | 1,500; 8 s | code (ask Claude) |
| The giant | tops of `dojutsu/Susanoo.java`, `SusanooShape.java`, `SusanooBody.java` | What each stage stops, holds, costs; its size; steps, leaps and flight | see WAVE_BOTH_EYES | code (ask Claude) |
| The Ash Regent | tops of `regent/Regent.java`, `FallingStar.java`, `AshField.java` | When each part starts, the stars, the reward, how far his field lies | 72/50/30%; 15,000 ryō; 900-1,700 blocks | code (ask Claude) |
| Izanagi and Izanami | tops of `dojutsu/Izanagi.java`, `Izanami.java` | How long it lasts, laps of the circle, who joins | 60 s; 4 laps; 35% | code (ask Claude) |
| Love and hate, villages' opinion | tops of `heart/Heart.java`, `heart/Standing.java` | What feeds each flame, what they give, when shops shut | 15/30%; -30, -60 | code (ask Claude) |
| Police, war fan, massacre, masked man | tops of `clanlife/Arrests.java`, `WarFanItem.java`, `Massacre.java`, `MaskedMan.java` | Pay and nights in the cell, gusts, first day and chance | day 60, 3% a day; day 40, 12% | code (ask Claude) |
| Uchiha teachers | tops of `clanlife/NightVisits.java`, `RiverMeeting.java`, `WithoutTheMask.java` | How often they come, what they ask | every 2, 10, 3 days | code (ask Claude) |
| Closing points and the style's bar | tops of `dojutsu/Tenketsu.java`, `combat/GentleFistStyle.java` | Points per gate, when they open again, what fills the circle | 6 a gate; 10 s | code (ask Claude) |
| Hyūga techniques | top of `jutsu/HyugaTechniques.java`, `jutsu/GentleGates.java`; `data/noirm/jutsu/byakugan/*.json` | Rhythm, drain, bowl, lions, gates | as said there | code, or tuning data pack for the JSON |
| Byakugan sight | tops of `dojutsu/ByakuganSight.java`, `WhiteEye.java`, `SightReport.java`, `BlindSpot.java`, `SunsEye.java` | Free range, drain, levels, what it reads, when elites find the blind spot | 100 blocks; 90 s | code (ask Claude) |
| Hyūga houses | tops of `clanlife/CagedSeal.java`, `HouseRespect.java`, `HouseLessons.java`, `HouseOrders.java`, `StolenNight.java`, `EyeHunters.java`, `CagedBird.java`, `ClanRivalry.java` | Pain, respect, days between orders, the hunters | orders every 7 or 10 days; hunters every 15 | code (ask Claude) |

### The Rinnegan (docs/WAVE_RINNEGAN.md, 0.57.0)

| Wish | Where | What it does | Default | How |
|---|---|---|---|---|
| Ninja with the Rinnegan | `config/noirm-common.toml` → `eyes.rinneganNinja` | How many of a hundred A-class ninja have it (S-class: three times that) | 0.6 | config file |
| The stranger with six bodies | `config/noirm-common.toml` → `eyes.rinneganStranger` | Chance in a hundred each day that one walks past somebody | 1.0 | config file |
| Villages that shut their gates | `config/noirm-common.toml` → `eyes.villagesShutGates` | Whether some do when they see your open rings | true | config file |
| Who may wake a Rinnegan | `config/noirm-common.toml` → `eyes.rinnegan` | `normal` (anybody who has what it takes), `one` (only the first in a world), `off` | normal | config file |
| Visitors | `config/noirm-common.toml` → `eyes.rinneganVisitors` | Whether challengers, the eye thief and Madara come for you | true | config file |
| Great craters that heal | `config/noirm-common.toml` → `world.greatScarsHeal` | Whether what a great push or the moon tore out grows back | false | config file |
| How fast a path is learned | top of `rinnegan/RinneMastery.java` | What each class of enemy gives, where the five rings lie, how much stronger each makes you | as said there | code (ask Claude) |
| The great push | `rinnegan/RinneArts.java` → `GREAT`, `GREAT_SHARE`; `GroundWave.reach` | Ticks to gather, share of all your chakra, how far it goes | 300; 0.5; 82 to 124 blocks | code (ask Claude) |
| How much the open rings protect | `rinnegan/RinneBody.java` → `ONE_TAKES`, `BOTH_TAKE`, `MASTERED_TAKE` | Share of a blow that still reaches you | 0.7; 0.5; 0.3 | code (ask Claude) |
| Stars | `rinnegan/RinneStar.java` → `crater`, `count` | How wide each hole is, when the second and third come | 25 to 45; at 30% and 62% | code (ask Claude) |

### Real training (docs/WAVE_TRAINING.md, 0.66.0)

| Wish | File and key | What the number means | Safe range | Apply |
|---|---|---|---|---|
| Training faster, or without getting tired | config `progression.trainingSpeed`, `progression.trainingTiredness` | × all of it; false = parts never tire | 0.1–10 | config |
| An exercise: how fast, how heavy, what it trains | data `exercise/exercises.json` → `pace` (ticks a rep), `mult` (how much strength it finds), `body` (share of your own weight), `stamina`, `train`, `parts` | One line per exercise | pace 10–80 | rebuild |
| A master's programme | data `exercise/programmes.json` → `days`, `a_day`, `sessions`, `wall`, `gift`, `train` | What each session asks at the start (it grows with your body and 3 % a day) | days 1–60 | rebuild |
| Kilos for a strength | code `workout/Load.press` | 40 kg at 10, 360 at 30, 4 t at 100 | | code |
| Perfect and easy | code `workout/Workouts` → `PERFECT` (2), `EASY` (0.25), `CAPACITY` (70), `REST` (200) | XP of a perfect rep, of easy mode; reps until a part is spent; ticks to catch your breath | | code |
| Now, food, sleep | code `workout/Gains` → `NOW`, `FOOD`, `SLEEP` (a third each), `MEAL` (14) | When what you earned arrives; hunger points of a full meal | sum 1 | code |
| Worn weights | code `workout/Weights` → `SLOW` (0.42), `SLOWEST` (0.65), `TEACH` (1.2), `TEACH_MAX` (1) | Speed lost and learning gained when they weigh what you press once | | code |
| Walls | code `workout/Body` → `WALLS` (50, 100, 200, 400, 800), `SHOWS` (20, 34, 54, 85, 140) | Where a feat is needed; when muscle shows | | code |
| Company, streak, your own yard | code `workout/Multipliers` → `STREAK` (0.2), `SHAPE` (0.1), `COMPANY` (0.2), `YARD` (0.15) | The most each adds | 0–1 | code |
| Days in one scene | code `workout/Montage` → `DAYS` (3, 7, 30), `HUNGRY` (0.5), `FED` (0.7), `EATS` (4) | What the days are worth against doing them yourself, hungry or fed | | code |
| A style's skill | code `combat/StyleSkill` → `DAMAGE` (0.3), `POSTURE` (0.25), `QUICK` (40), `QUICKER` (80), `RANKS` | What 100 in a style adds | 0–1 | code |
| Dodging logs | code `workout/Posts` → `FIVE_LOGS` (40), `BLIND_LOGS` (150) | Good dodges until five logs, until the blindfold | | code |
| Arm wrestling | code `workout/ArmWrestle` → `PUSH` (0.125), `BEAT` (18), `SURGE_BEAT` (9), `BETS`, `FAMOUS` (9) | How far a push goes; ticks a beat; one table in nine has somebody famous | | code |
| Places in the wild | data `worldgen/structure_set/wild_training.json` → `spacing` (44), `separation` (20); code `workout/WildPlaces` → `UNDER_WATER` (0.5), `HEAVY` (0.45), `OLD` (0.2) | Chunks between them; what each adds | | data (new land) / code |

## Telling Claude what you changed

If a number you found feels right, tell Claude the file, the key and the new value so it goes into the mod for
everyone. If something broke after a change, delete your copy from the tuning pack, `/reload`, and say which file it was.
| The engineered body's dial, heat and last stand | code `dna/Engineered` | `ATTACK_DAMAGE` 0.45, `DEFENCE_TAKEN` −0.35, `HOT` 0.8, `HEAT_RATE` 25/s, `SHUTDOWN_TICKS` 100, `LAST_STAND_TICKS` 1200 | | code |
| The Kāma | code `dna/Kama` | `GROWTH` 0.5 %/s while released, `ABSORB_CHANCE` 0.25, `ABSORB_CHAKRA` 10, stages 25/50/80, `AFTER_FIT` 70 | | code |
| Birth rerolls, kill switch | rerolls: the world's run settings since 0.43.0 (`/noirm run rolls birth <n>`); code `dna/Births` | `KILL_SWITCH_DAILY` 0.04, `KILL_SWITCH_TICKS` 120 | | code |
