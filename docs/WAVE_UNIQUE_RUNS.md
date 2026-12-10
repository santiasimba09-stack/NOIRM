# Unique runs: the build plan and the waves

The owner asked (2026-12-10) for two worlds to feel like two whole different runs: world-start settings (how many
rolls, the odds of every roll), many more traits, births, origins and scenarios, eras, legends, a storyteller, and a
remodel of how jutsu visuals work (auras, Sage Mode, Jūgo, Kāma marks, the beast cloak). They answered 539 questions on
the "Unique Runs Ideas" page (https://claude.ai/artifact/E3FrH7JE9xJ21J5WUZt8dT, DB collections `answers`, `ideas`) and
said "finished, get to work, first plan how you'll cover it all, then get to work". The digest of every answer is in
the project files (`research/unique-runs/answers.md`); the plan doc is "NOIRM unique runs: the build plan"
(https://claude.ai/artifact/3HQnrW6aAcv7TD5XgwKDxf).

## The 17 waves (one release each)

| # | Version | Wave | Main ideas |
|---|---|---|---|
| 1 | 0.43.0 | The world table | world_ui, run_settings, roll_counts, roll_odds, run_rules (part of bad_rolls: pity) |
| 2 | 0.44.0 | Hits that land | impact_feel, power_moments |
| 3 | 0.45.0 | Gifts and flaws | trait_pool (~150), rule_traits, bad_rolls (late bloomers, weaknesses) |
| 4 | 0.46.0 | The VFX base and the beast cloak | vfx_foundation, beast_cloak |
| 5 | 0.47.0 | Trait tiers and chakra identity | trait_growth (5 tiers, ~50 combos), chakra_identity |
| 6 | 0.48.0 | Auras and Sage Mode | auras, sage_mode |
| 7 | 0.49.0 | Clan trees | clan_perks_more |
| 8 | 0.50.0 | Jūgo, Kāma and other forms | jugo_form, kama_marks, other_forms |
| 9 | 0.51.0 | New stats and bodies | stats_rethink, body_identity |
| 10 | 0.52.0 | Births, origins, scenarios | births_more (60+), origins_more, scenario_starts |
| 11 | 0.53.0 | The new creator | creator_ui |
| 12 | 0.54.0 | Natures redrawn | jutsu_looks |
| 13 | 0.55.0 | Eras and the canon level | world_eras, canon_slider |
| 14 | 0.56.0 | Legends and the storyteller | legends (the Sage of Six Paths "like ninja Jesus"), storyteller |
| 15 | 0.57.0 | Map layouts and the atlas | geography, the in-game Atlas |
| 16 | 0.58.0 | The jutsu library and combat identity | jutsu_rethink, combat_identity |
| 17 | 0.59.0 | Team, death and legacy | crew_rethink, death_legacy |

Later (after 17): life_path, personality, village_variety, politics, factions, world_events, world_scars, economy,
masters_rethink. Skipped by the owner: careers, multiplayer, npc_lives, run_goals. Every idea gets commands for every
detail (the owner answered yes to all of them).

## Wave 1: the world table (0.43.0, protocol 55)

**Owner's words:** world_ui "make this the first of all"; the look is "the map on a desk is great, make sure the
visuals of all these new UI look nastyyyy". Run settings live in both places: a NOIRM screen before the world is made
(world rules, rolls, odds) and the character creator (your rolls). Presets in one click: Canon story, Chaos, Hard life,
Legend run, Custom. The default feels canon. Old worlds get Canon. Always show the real odds, with a line of explanation
per setting. A run card screen summarises the world and the character. Share a world as a code. Commands mirror every
setting (cheats). Some settings change later (odds and storyteller yes, era and map no; anything with cheats).

**Decisions from the answers (and the contradictions settled):**
- Rolls: each part has its own pool (clan, gifts, origin, birth) plus a shared pool; 0 to 20 each. The Canon story
  preset gives more than today. No rolls are earned in play. Every roll you've seen stays pickable. A character who
  uses no rerolls at all earns the title **Child of Fate** on their run card.
- Odds: six tiers with canon words, set by how rare an item is at its base odds: **Civilian** (10 % or more of its
  category), **Genin** (4–10 %), **Chūnin** (1.5–4 %), **Jōnin** (0.5–1.5 %), **Kage** (0.1–0.5 %), **Sage** (under
  0.1 %). Each category (clans, births, origins, gifts) has a multiplier per tier, and each item its own multiplier
  (0 = never). Clans also have the canon share (canon vs generated), a kekkei genkai multiplier and an eyes multiplier
  (dōjutsu clans: "both" own odds and following the clan). The odds apply to NPCs too (clan rolls are shared).
  Born jinchūriki chance 0–100 % (default 3 %).
- Pity: a run setting, **off** in every preset (pure luck by default). When on, each reroll that misses a Jōnin-tier or
  rarer result adds +25 % to those tiers' odds for that part, and the creator shows the counter.
- World rules (any number at once, toggled later with cheats): **scarce chakra** (everyone's chakra ×0.5, regen ×0.5,
  bodies stronger: melee ×1.2, health ×1.2), **no hand seals** (jutsu with hand seals can't be cast; sealless jutsu,
  taijutsu and kekkei genkai still work; the new rare gift **Sealless** lets its owner weave anyway), **free beasts**
  (the nine were never sealed: all roam, no jinchūriki anywhere, born-jinchūriki 0 %), **everyone has a kekkei genkai**
  (clan rolls only give kekkei genkai clans, for NPCs too), **long days** (days last twice as long). One life (with
  heirs) comes with wave 17 and the clans-only world with the Warring States era in wave 13.
- A world rolls a surprise **quirk** (one rule it picks itself) 1 in 3 by default; settable 0–100 %. Old worlds never
  get one.
- Era (Warring States, Third War, Present, Boruto) and storyteller (Patient Sage, Wandering Bard, War God, Shadow) are
  chosen now and saved; the era sets the tech age at once (Boruto = modern, Warring States and Third War = classic,
  Present = rolled as before); their full effects arrive in waves 13 and 14. Canon level (Canon, Mixed, Original;
  default Mixed) is saved now, used from wave 13.
- Presets: **Canon story** (rolls clan 6, gifts 6, origin 4, birth 4, shared 3; canon odds; Mixed; Present; Patient
  Sage), **Chaos** (8/8/6/6, shared 5; rare tiers up to ×10; jinchūriki 10 %; Original; Wandering Bard; quirk always),
  **Hard life** (1/1/1/1, shared 0; rare tiers down to ×0.25; jinchūriki 1 %; War God), **Legend run** (10/10/6/6,
  shared 10; rare tiers up to ×4; jinchūriki 8 %), **Custom** (anything).
- Share codes: one code holds every setting (`/noirm run code`, `/noirm run load <code>`, Copy and Paste on the screen).

**How it's built:**
- `com.noirm.run`: `RunSettings` (every setting, save/load, the share code), `RunPreset`, `RunOdds` (tiers and
  adjusted weights, shared by the server rolls and the screen's live odds), `RunRules` (the rule hooks), `RunData`
  (SavedData in the overworld: the settings, the quirk, and each player's run card), `RunEvents` (adopts the settings
  a new world was made with, ticks long days), `RunCommand` (`/noirm run ...`), `RunPackets` (sync to clients).
- The settings travel from the title screen to the new world through `PendingRunSettings` (set by the screen, adopted
  when a world with no run data starts at game time 0). On the game-test server the settings are the **classic**
  numbers (today's: clan 4, gifts 5, origin 3, birth 3, no shared pool, no rules) so older tests stay steady.
- Hooks: `WorldClans.rollForNewcomer` (clan odds, everyone-KG), `Births.roll`, `Origins.roll`, `Talents.roll` (gift
  odds), `BijuSystem.maybeBornJinchuriki`, `HistoryRoll.rollBeasts` and the bingo book's legend kinds (free beasts),
  `TrainingSystem.applyReserves`, `ShinobiData.chakraRegenMultiplier` and `SparringNinja.maxChakra` (scarce chakra),
  `JutsuCaster` (no seals), the overworld tick (long days).
- Client: `NoirmWorldScreen` (a button on Create World opens it: a folding map on a desk with tabs Story, Rolls, Odds,
  Rules, a one-line summary and Copy/Paste), `RunCardScreen` (`/noirm run card`, and after finishing the creator), the
  creator shows the shared pool, the pity counter and the real odds ("1 in N") of each roll. The desk, map and seal
  textures come from `tools/uigen/gen_world_table.py`. The screen reads the built-in clan, birth, origin and gift data
  from the mod jar for its live odds (there is no server at the title screen).
- Tests: `RunGameTests`.

**As built (0.43.0):**
- The World Table opens by itself the first time a Create World screen appears (a new instance clears any old
  choice), and again from its **NOIRM...** button. Done keeps the choice for the world being made; a new world
  (no run data, game time 0) adopts it at server start, rolls its quirk from the seed, and greets players with the
  quirk once. Worlds made before 0.43.0 load as Canon story with no quirk and say so on the run card.
- The test server always runs `RunSettings.classic()` (4/5/3/3, no shared pool, no rules), and clan rolls keep the
  integer weights, so with classic settings every random draw is the same as before.
- Under "everyone has a kekkei genkai" the canon share counts as 100 % (only canon kekkei genkai clans, plus known
  generated ones that carry one). Free beasts also keeps the bingo book free of beast pages.
- The run card's odds are the odds when the card was made; a generated clan shows the chance of any new clan.
- `RunCatalog.fromJar()` reads the built-in data straight from the mod file for the title screen, and a game test
  checks it matches what the server loads.
- The Child of Fate note sits under pity on the Rolls tab when the window is tall enough.

## Wave 2: hits that land (0.44.0, protocol 56)

**Owner's words:** impact_feel "build this as one of the first, this looks SICK". The answers (impact_feel,
power_moments): scaled hit stop on heavy hits; a gentle camera shake on big hits; anime speed lines on dashes and
flickers; jutsu clashes (struggle and burst); temporary ground cracks and craters; chakra sparks in the user's colour;
a little stylised blood; layered impact sounds (whoosh, crack, echo); a special impact frame for a finishing blow; a
"reduce shake and flash" option. Power moments: a 2–3 s activation moment with a small camera push and shake, a
shockwave ring and lifting debris; the biggest forms tint the sky for a moment (red for the beast, gold for full
Sage Mode); time slows a few frames (visual only); nearby NPCs flinch or back off; the first activation of a form is a
longer special scene; rare anime impact frames (a black-and-white silhouette); skippable in the settings; switching a
form off shows exhaustion (steam, a kneel, heavy breath).

**Decisions:**
- One **impact weight** (0–1) per landed hit, melee or jutsu, from the damage against the target's max health, heavy
  and ender flags and the attacker's power. It scales the hit stop (up to +4 ticks), the shake (the attacker, the
  target, and now gently every player within 16 blocks of a big hit), the sound layers (an echo from weight 0.5) and
  the ground: cracks under heavy hits that land on the ground (a decal that fades in ~8 s), a real crater (the existing
  temporary `Destruction.crater`, terrain rules apply) from weight 0.85 with a knockdown or a slam.
- **Chakra sparks** take the attacker's chakra colour (the bloodline colour) on hits that carry chakra (jutsu,
  reinforced fists, the Gentle Fist).
- **The impact frame**: a killing blow (or an ender that leaves the target under 10 %) flashes a 3-frame black-and-white
  inverted frame with radial lines for the attacker and anyone within 24 blocks looking at it. A post shader.
- **Speed lines**: anime lines from the screen edges while you move fast (dashes, dodges, body flicker, a high-speed
  sprint); a short burst on a flicker's arrival. Other fighters moving that fast leave thin white streaks.
- **Jutsu clashes**: two jutsu projectiles that meet stop and push (sparks, grinding, a tremble) for up to 1.5 s, then
  the stronger one (chakra spent × mastery) bursts through and the weaker one bursts apart; equal ones both explode.
- **Power moments** (`PowerMoments`) for every form: jutsu modes (the Gates, chakra modes), Sage Mode, the beast cloak
  (each tail), the curse mark, Jūgo's surge, the Kāma, the engineered last stand. A burst (ring, rising debris, a boom
  and wind), a camera push in and a small shake (none for the Gates: the owner asked for none earlier), a brief tint of
  the sky for the biggest (red: beast cloak 2+ tails and the curse mark's second stage; gold: Sage Mode), a few frames
  of visual slow motion, NPCs within 8 blocks flinch and back off a step. The first time each form is used: a longer
  scene (a brush-stroke title card with the form's name, a black-and-white impact frame, a bigger ring). Switching a
  form off: steam from the body, a kneel and heavy breath.
- **Settings** (client, `noirm-client.toml`, and `/noirm feel ...`): shake strength 0–100 %, flashes on/off (impact
  frames, sky tints, white flashes), power moments full / short / off, speed lines on/off.
- Commands: `/noirm feel` (show, shake, flash, moments, lines; cheats: `impact <weight>` to test a hit's feel,
  `moment <form>` to play a power moment, `frame` to flash an impact frame, `clash` to spawn two clashing jutsu).

**How it's built:** package `impact` (server: `Impact` weight and sending, `PowerMoments`, `JutsuClash`,
`ImpactPackets`) and `client/impact` (`ImpactClient` shake, ground crack decals and sound layers; `SpeedLines`;
`ImpactFrame` post shader; `PowerMomentClient` push, tint, title card; `FeelSettings` options). Sounds from
`tools/soundgen` (echo, ground crack, power boom, power rise, exhale). Tests: `ImpactGameTests`.

**As built (2026-12-10, v0.44.0, protocol 56):**
- The weight is `damage ÷ max(20, max health) × 1.6`, +0.1 for heavy NOIRM blows, clamped 0–1 (`Impact.weight`), read
  at the end of `LivingDamageEvent` (only blows with an attacker, or explosions). Felt from 0.3, echo and cracks from
  0.5, crater from 0.85 (once per 2 s per target; never under a training dummy or a non-pushable target, and a dummy
  gets no finisher frame: the full suite caught heavy hits sinking dummies). The extra hit stop goes onto unguarded NOIRM melee hits in
  `CombatSystem` (it can pass the old 5-tick cap by up to 4).
- Chakra sparks fire on jutsu damage (magic types or a `JutsuProjectile`) and on any blow from someone in a mode; the
  Gentle Fist and plain reinforced fists don't count yet.
- The impact frame is a `PostChain` built in code (`shaders/post/impact_frame.json` holds only the swap target; the pass
  `noirm:impact_frame` uses vanilla's `sobel` vertex shader) and run in `RenderGuiEvent.Pre`, so the HUD stays clear.
  It is not a 3-frame flash but ~120 ms (in at once, out over the last third), at most one every 1.5 s. Frames only
  for targets with 10+ max health, and NPC-only fights only from weight 0.6. It shows for everyone within 24 blocks,
  not just those looking at it. Checked in the real client: inverted ink, chakra-coloured edges, lines from the blow.
- Jutsu clashes already existed (struggles, outcomes, the both-burst tie): this wave only adds their feel
  (`Impact.clash`): two-colour rings and sparks, a quake within 28 blocks, cracks, the frame on a tie.
- Power moments: modes play one when their JSON names it (`mode.moment`, `"form"` or `"form:stage"`; new codec field)
  or when they are a gate. Moments set so far: Jūgo's sage transformation (and full, stage 2), the sage frenzy, Kāma's
  release, lightning and lava armour, the three Akimichi pills (1–3). The beast cloak plays one per tail drawn and when
  the beast takes over; the curse mark on each level; Sage Mode on start; Jūgo's nature surge; the engineered last
  stand. Exhaustion when a mode is let go (not when another replaces it), Sage Mode ends, the cloak ends, or curse
  mark stage 2 runs out. The "few frames of slow motion" is a closing vignette in the form's colour (no real slow
  motion); the "camera push in" is an FOV punch outward. The title card uses the World Table's brush line and a 力
  hanko. First-time flags live in the persisted player NBT (`noirm_power_moments`), so they survive death;
  `/noirm feel forget` clears them.
- Extra commands beyond the brief: `/noirm feel exhale <form>`, `/noirm feel forget`, `/noirm feel lines` (2 s of
  lines). `/noirm feel clash` bursts a fire and a water palette 4 blocks ahead (no projectiles).
- Speed lines start at 0.5 blocks/tick (a sprint is ~0.28), full at 1.3; teleports (8+ blocks in a tick) don't count.
  White lines with a few dark ones so they read on bright skies.
