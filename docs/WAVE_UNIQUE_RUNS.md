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

## Wave 3: gifts and flaws (0.45.0, protocol 57)

**Owner's words** (trait_pool, rule_traits, bad_rolls): ~150 born talents ("150 should do the trick"), renamed
**Gifts and flaws**; families Body, Chakra, Mind, Spirit, Social, Craft, Quirk; quirk talents; about a third mixed (a
gift with a cost); up to 2 weaknesses; 1 in 4 born talents hidden until revealed; clans bias talents more strongly;
how many each character rolls is a run setting; NPCs roll from the same pool and show their talents on inspect.
Rule-changers: Lightning Rod and friends (one per nature: catch that nature's jutsu and throw it back, take more from
it); Beast Tongue (talk to animals); Chakra Leak (fast regen, but sensors find you far away); Night-born and Sun-born;
Photographic Memory (learn by watching 3 times, slower than eyes); Blind (immune to eye genjutsu); rule weaknesses
(Afraid of Water, Can't Swim, Hemophobia); NO Heavy Bones, NO Seal-less; each rule-changer gets a game test and a
command. Bad rolls: pure luck (no fate points, no earned rerolls, no underdog training); late bloomers (a hidden gift
wakes after weeks); strong starts draw more enemies (hunters, envy); weak starts get a "prove them wrong" dream; some
weaknesses curable by effort (long training, the mindscape).

**Plan:**
- **Data:** the talent JSON gains `family` (body, chakra, mind, spirit, social, craft, quirk), `hideable` (default
  true; obvious flaws like Blind are never hidden) and `cure` (`{"stat": "<stat>|any", "points": N}`: stat points
  gained by training wear the flaw away). The existing 38 get a family; ~112 new ones come from
  `tools/traitgen/gen_gifts.py` (JSON + English and Spanish names). About a third mixed. The wave 1 `sealless` gift
  gets weight 0 (the file stays for old saves).
- **Rolling** (`Talents.rollBorn`, players only; NPCs keep `roll`): the run settings gain **gifts** (the base count,
  default 2; extras still come by chance, +1 at 50 %, +1 more at 25 %), **flaws** (the most weaknesses, default 2;
  the classic test numbers keep 1) and **hidden** (the share of born gifts hidden, default 25 %; 0 on the test
  server). Clan bias counts more (raised to the power 1.5). A roll marks hidden gifts `?id` and a sleeping one `~id`
  so the creator and the run card can show "???" before the character exists.
- **Hidden and sleeping:** hidden gifts work from day one, you just don't know them. They show themselves on a rolled
  day (3–40 days lived), in a crisis (under 25 % health, 1 in 2), under the potential scan, or by command. A late
  bloomer's gift sleeps (no effect) and wakes after 14–35 days with a title, a sound and its starting stats. 15 % of
  characters get one; every weak start gets one.
- **Starts:** a start score (gifts +1, mixed +0.5, flaws −1). Strong (3+) adds **envy** to the hunters' heat. Weak
  (0 or less) gets the **"prove them wrong" dream** the first time they sleep (or after two days), which foretells
  the sleeping gift.
- **Cures:** curable flaws wear away with training (stat points gained), on top of the mindscape's fear trial.
- **Rule gifts** (new perk keys, each with a test): five **rods** (fire, wind, lightning, earth, water: a hit of that
  nature has a 35 % chance to be caught and thrown back at the caster for the same damage, otherwise it lands ×1.3);
  **beast tongue** (sneak-use an animal: what it says, its health and the nearest danger); **chakra leak** (data only:
  chakra regen + chakra beacon); **night-born / sun-born** (+15 % damage and chakra regen in their time, −10 % in the
  other); **photographic memory** (watching the same ordinary jutsu cast 3 times teaches it; no clan secrets, eye
  techniques or creations); **blind** (immune to eye genjutsu, better sensing, weaker thrown weapons); **afraid of
  water** (weak and slow while in water); **can't swim** (sinks and runs out of air twice as fast underwater);
  **hemophobia** (a heavy physical hit may freeze you for 2 s).
- **UI:** the creator and the run card show hidden gifts as "??? (family)"; `/noirm me` and the scan too; NPC gifts
  show with `/noirm gift inspect` (the ninja you look at).
- **Commands:** `/noirm gift` (list with states), `give/take <id> [hidden|sleeping]`, `reveal [id|all]`, `wake`,
  `days <n>` (time passes for wake and reveal days), `start` (score, envy, dream), `dream`, `cure <id> <points>`,
  `inspect`, `families`, `count`, plus the run settings `/noirm run gifts|flaws|hidden <n>`.
- **Tests:** one per rule gift, hidden/sleeping parsing, rolling counts and flaws, reveal by day and scan, waking,
  envy heat, the dream, cures, the old-save path, the share code (old `NR1-` codes still read).

**As built (0.45.0):**
- 159 gift files, 158 rolled (Sealless weight 0): 121 new from `tools/traitgen/gen_gifts.py` (which also adds the
  older 38's `family` and three cures, and every name in English and Spanish). 77 gifts, 51 mixed (32 %), 30 flaws;
  Body 42, Chakra 28, Mind 22, Spirit 22, Social 16, Craft 15, Quirk 14. 24 flaws have a training cure.
- Rolled ids carry marks only between the roll and the character: `TalentData.set` stores bare ids plus `hidden` and
  `sleeping` sets (NBT `Hidden`, `Sleeping`), so every older reader of `talents()` keeps working; `Talents.get` and
  `Perks.resolve` read marked ids too (a `~id` gives nothing). NPCs roll with `Talents.roll` (no marks).
- The run's hidden setting at 0 turns sleeping gifts off as well (the classic test numbers are 2 gifts, 1 flaw, 0 %).
  Presets: Canon 2/2/25 %, Chaos 3/3/40 %, Hard life 2/2/35 %, Legend run 3/1/20 %. The World Table's Odds page shows
  three tokens for them on the Gifts tab. Share codes became `NR2-`; `NR1-` codes still load with the defaults.
- Days lived count from the world day of the character's first tick after the creator (`TalentData.bornDay`);
  `/noirm gift days <n>` moves that day back. A crisis can reveal once a minute at most.
- Envy: 6 heat at a score of 3, +3 per point above, at most 15 (`hunt.noirm.heat.envy`).
- The dream comes on waking from a bed or by day 2, once; old characters with a weak start get it too (without the
  foretelling line unless they sleep on a gift).
- Rods react to `HitNature` (projectiles of the nature, a jutsu being cast, a vanilla lightning bolt, a blow from
  someone in a mode of that nature); fusions count for each part (Storm answers the Water and the Lightning Rod). A
  caught hit is cancelled and the same damage goes back to the attacker as magic; two rods never bounce it twice.
- Blind's cost is −15 % perception (it reads moves late) instead of weaker thrown weapons (there's no thrown-weapon
  perk); it blocks the Sharingan's genjutsu (any genjutsu jutsu that `requires` an eye) and Tsukuyomi.
- Beast Tongue speaks for cows, mooshrooms, pigs, sheep, chickens, wolves, cats, horses, foxes, rabbits, goats, bees
  (and a general voice), with the animal's health and the nearest monster or ninja hunting you within 32 blocks.
- Photographic Memory counts one watch per 3 s, of jutsu without a clan secret (`hiden`), an eye (`requires`), a
  Mangekyō, a creation or a mode.
- Can't Swim: under water, 20 more air lost each second, Slowness II, a push down. Afraid of Water: Weakness I and
  Slowness I while in water. Hemophobia: a physical blow of 3+ freezes 35 % of the time for 2 s (Slowness IV,
  Weakness II, a 1 s stun), then not for 10 s.
- NPC gifts show through `/noirm gift inspect` (the ninja you look at); there is no in-world inspect screen yet.

## Wave 4: the VFX base and the beast cloak (0.46.0, protocol 58)

**Owner's words** (vfx_foundation, beast_cloak): big powers are drawn with **our own shaders, morphs and overlays**
("if you deem necessary add a library for the effects, but if not, our own; think about performance and quality");
every effect is a **data file** you can tune (colours, sizes, timings); dark **ink outlines** on big effects; the style
is a **mix** of cel shapes and soft glow; a visuals **intensity** setting Low, High, Insane (Insane targets a mid gaming
PC); flashes have an off switch; other players' and NPCs' effects are as big as yours **within a distance limit**; no
shaderpacks; commands to preview any effect on yourself or an NPC; **rebuild the beast cloak first**. The cloak: stages
**V1 and V2 only** (no giant avatar); V1 a **mix of a bubbling liquid shell and flame**; V2 shows the **white skeleton**
inside the dark cloak and **burns your skin** (damage, a scar overlay after); **tails are real moving parts** (physics,
they can hit); **full mode** (gold, seal marks) is the reward for befriending your beast; **all nine beasts** get their
own cloak look; the **seal glows through clothes** when the beast stirs; switching stages is **a burst**; commands to
preview each stage and beast.

**Plan:**
- **No library.** The effect libraries for Forge 1.20.1 (Photon, Veil) would be one more mod for every player to
  install and would bring their own render pipeline. NOIRM already draws with its own core shaders (the hologram, the
  mind figures, the gore cloth), so the base grows from those.
- **Effect files** (`assets/noirm/vfx/`, a resource pack can override them; F3+T reloads): one JSON per effect, made of
  layers: `shell` (a morphing liquid skin around the body), `flames` (flame tongues licking up from the shell),
  `tails`, `features` (ears, horns, spikes, wings), `skeleton`, `marks`, `glow` (a soft additive halo), `particles`
  (bubbles, sparks, sand, steam, drips), `ring` (a shockwave) and `pop` (the shell swelling). Colours are three tones
  (core, mid, edge). The codec lives in common code so a game test parses every file.
- **The chakra shader** (`rendertype_noirm_chakra`): cel bands from a palette ramp (a small texture, one row per
  palette), a bright rim, scrolling noise that bubbles, a soft glow; flame and bubble sprites use the same shader.
  **Ink outlines** are an inverted hull (the shell drawn again a little bigger, its back faces only, in dark ink).
- **Intensity** in `noirm-client.toml` (`/noirm vfx intensity low|high|insane`): mesh detail, flame and particle
  counts, tail segments, ink and glow. **Distance:** others' effects are drawn at your level within
  `vfxFullDistance` blocks (48), at Low beyond. Flashes follow the wave 2 `flashes` switch.
- **The cloak look** is one record (beast 1–9, tails drawn, version 1 or 2, full mode, stir 0–3, burn scars 0–3) sent to
  everyone who can see you (`VfxPackets.CloakLook`), for players and for any entity a preview is put on; NPC
  jinchūriki read their own synced beast and cloak. The old particle aura goes (a few client sparks remain).
- **V1** (1–3 tails): the bubbling shell (orange-red for Kurama) with flames, a beast's ears or horns on the head, tails.
  **V2** (4+ tails, or the beast in control): a dark red-black shell, the **white skeleton** inside (skull, ribs, limb
  bones, an overlay texture from `tools/skingen/gen_cloak.py`), the burn hurts as now and leaves **burn scars** on the
  skin that fade over about three days. **Full mode:** the body glows gold with black seal marks (magatama at the neck,
  the spiral on the belly, lines down the limbs) under a thin flame coat; no burn.
- **Tails:** verlet chains on the client (root at the tailbone, floating up a little, swaying, curling at the tip),
  drawn as tapered tubes with the shader and ink. **They hit:** a cloaked fighter's tails lash the nearest enemy in
  reach on a cooldown (reach and damage grow with tails), and a melee swing also lashes enemies around you; the server
  sends a lash so the chain whips toward the target.
- **Nine looks** (`assets/noirm/vfx/cloak/<beast>.json`): palette for V1, V2 and full; tail style (fox, cat, shell,
  monkey, horse, slug, insect, ox, raccoon); features (fox ears, cat ears, shell spikes, horns, wings); particles (sand
  grains for Shukaku, blue fire for Matatabi, steam for Kokuō, bubbles for Saiken, lava drips for Son Gokū, ink for
  Gyūki).
- **Seal glow:** the spiral seal on the belly is drawn over armour and clothes, glowing with the beast's stir: low
  health, a bond request waiting, the beast speaking, the seconds around the cloak.
- **Bursts:** a stage change (more tails, V1 to V2, full mode) pops the shell, throws a ring and sparks.
- **Commands:** `/noirm vfx` (list), `vfx play <effect> [target]`, `vfx intensity <level>`, `vfx distance <blocks>`;
  `/noirm cloak preview <beast> <v1|v2|full> [tails]` on you or the ninja you look at, `cloak preview off`,
  `cloak burst`, `cloak stir <0-3>`, `cloak burn <0-3>`, `cloak lash`.
- **Tests:** every effect file parses; the cloak look follows the beast (tails, V2, full); tails lash an enemy in
  reach and not without the cloak; reach grows with tails; V2 leaves burn scars that fade; the seal stirs at low
  health; a preview on an NPC; the old particle aura is gone. Client smoke for the renderer (each beast, V1, V2, full).

**As built (0.46.0):**
- Common code: `vfx/fx` (`EffectDef`, `CloakDef`, `Tones`, `VfxFiles` for the game tests), `vfx/EffectPackets`
  (`Cloak`, `Lash`, `Play`, `Option`; the old `network/VfxPackets` stays for the older effects), `vfx/VfxSettings`
  (in `noirm-client.toml`), `biju/CloakLooks` (the look record, previews, bursts, stir and burns) and `biju/TailLash`.
  Client: `client/vfx` (`Chakra` render types and the palette ramp, `ShellMesh`, `Tubes`, `TailRig`, `CloakLayer`,
  `VfxWorld`, `VfxClient`, `ClientCloaks`, `VfxDefs`).
- **Ink** is drawn in the fragment shader (a dark line where the surface turns away, `fwidth` keeps it one pixel-ish)
  instead of an inverted hull: a hull's dark back faces showed through the see-through shell.
- **Shells** are a superellipsoid around each model cube (head, torso halves, upper and lower limbs on the bendy
  model), rebuilt each frame and pushed in and out by 3D noise: the bubbling. Flames are crossed quads that always
  rise along world up. Six shader modes: shell, flame, tube, halo, ring, leaf (features).
- **Tails** are verlet chains in world space (`TailRig`), drawn in a world pass (after particles) as tapered tubes
  with the same shader; each style has its own thickness profile. A lash pulls the outer links toward the target for
  7 ticks. Server side: a cloaked fighter lashes the nearest enemy in reach (2.4 + 0.25 per tail blocks, 2 + 0.6 per
  tail damage, every 32 − 2 per tail ticks, at least 12), and a cloaked player's melee swing lashes up to one other
  enemy per tail. Previews never hit.
- **V2** adds the white skeleton (additive overlay), a darker thicker shell and burns every 2 s (scar 0.35 a hit, up
  to 3, saved in `BijuData` as `Burn`; fades with the cloak off, all of it in an hour). **Full mode** (all tails, bond
  80+, V1): the body glows in the beast's full tone with the seal marks, a thin flame coat, no burn.
- **NPC jinchūriki** draw up to 3 tails in V1 when cloaked; their seal glows from their health.
- **The seal** is a decal on the lower torso front drawn with the additive eyes render type, so it shows through
  clothes; it pulses with the stir (0–3).
- **Bursts** are client effects (`cloak_burst`, `cloak_burst_v2`, `cloak_burst_full`) started when the look packet's
  burst flag is set (more tails, a version change, full mode, a new beast); joining viewers get the look with no burst.
- **Settings:** intensity changes mesh rings and stacks (8×6, 12×9, 18×13), flames ×0.4/1/1.6, particles ×0.35/1/2,
  tail links ×0.6/1/1.5, glow and ink off at Low. Others beyond `vfxFullDistance` draw at Low.
- **Commands** as planned; previews last a minute; `cloak burn` sets real scars on players (a preview on NPCs);
  `vfx play` suggests the mod's effect files (the client may have more from resource packs).
- A game test caught a class-loading order bug (the layer codec read the type list before it existed): the lists now
  come first in `EffectDef`.
- **Also in 0.46.0, the owner's ask (2026-12-10 22:35 Bogota):** "add loot to the chests in villages, outposts,
  etc.: things from the mod that make sense there, food, instruments, swords". `world/village/VillageLoot` picks a
  table per lot type (an outpost uses its supply table everywhere); `VillageCanvas.loot` stocks every chest and
  barrel placed while a lot is drawn, and the street barrels; the Falls' spare barrel and Amado's plain barrels get
  theirs too. Tables from `tools/lootgen/gen_structure_loot.py`. The mod has no musical instruments, so
  "instruments" was read as ninja tools (kunai, shuriken, senbon, explosive tags). Green tea and barbecue are the
  renamed vanilla items the merchant sells.

## Wave 5: trait tiers and chakra identity (0.47.0, protocol stays 58)

**Owner's words** (trait_growth, chakra_identity). Trait growth: FIVE tiers per gift ("give it like 5 tiers with
their combinations"); ~50 combination recipes ("make a bunch of combos, like 50 or so", "Yes, rare recipes"); a
weakness can flip into a strength once overcome; you **rarely** lose a good trait; masters raise a tier **as a
lesson**; the top tier is **legendary** (rare); born traits pass by the bloodline rules; the sheet points out
synergies with your clan and other traits; traits change with age for heirs; crew mates' traits grow too; commands to
set a tier and test combos. Chakra identity: a rolled **texture** (smooth, jagged, heavy, cold, warm, electric); a
**quality** (thin, dense, dark, pure) with small effects; nature **affinity strengths** (weak, normal, strong); the
colour is **looks only**; chakra **can change** (darken with hatred, brighten with peace); sensors and NPCs
**recognise your signature**; others see it in your **aura and by sensing**; your colour tints **openings and auras**
(not every jutsu); **rare colours** (black, white, gold) with rare textures; NPCs roll it too; commands for texture,
quality and colour.

**Plan:**
- **Tiers** (`gifts/GiftGrowth`, numbers in `data/noirm/trait_growth/rules.json`): every gift (positive, mixed,
  combo) has tiers I–V. A tier multiplies the gift's **good** modifiers only (×1, ×1.25, ×1.5, ×1.8, ×2.25); a mixed
  gift's cost stays the same. Flaws have no tiers (they are overcome instead). Growth points come from training: each
  stat point gained gives 2 points to gifts of a family linked to that stat (Body: taijutsu, speed, vitality,
  durability; Chakra: reserves, control; Mind: control, willpower; Spirit: willpower, vitality) and 1 to every other
  gift. Tiers II, III, IV arrive at 30, 90, 200 points with a title and a sound. **Tier V is legendary**: 400 points
  AND a master's lesson. Ids carry the tier as `id#3` only where perks are summed (players' tiered list, NPC lists).
- **Masters' lesson:** a new repeatable service, **Raise a gift** (`raise_gift`), on every master, priced per master;
  each master raises gifts of their own families (Guy: Body, Spirit; Kakashi: Mind, Craft; Tsubaki: Craft, Body;
  Jiraiya: Social, Spirit, Chakra; Orochimaru: Body, Chakra; Rensai: Mind, Craft; Shibi: Mind, Chakra; the Stone
  Hermit: Spirit, Chakra; Taiko: Spirit, Mind; Amado: Craft, Body). They pick your gift with the most growth toward
  its next tier; you must be at least halfway there (full growth for V).
- **Combos (~50):** combo gifts are gifts with a `recipe` (gift → minimum tier, optionally a nature you must have).
  When you own every part at its tier, the combo awakens (a title, "Gift A + Gift B"). Recipes are secret until you
  own every part; then the sheet shows "a combination stirs" with the tiers still missing. Combos grow tiers too.
- **Flips:** a flaw overcome (its training cure, or the mindscape's fear trial) turns into its strength
  (`rules.json` `flips`: 30 flaws → 30 new "overcome" gifts, earned, never rolled).
- **Losing a gift (rarely):** each death has a 2 % chance to knock one gift of tier II+ down a tier.
- **Synergies on the sheet** (`/noirm gift`, `/noirm gift synergy`): gifts that push the same perk as another gift
  or as your clan's perks ("fits your clan"), and stirring combos.
- **Crew:** a crew mate's gifts grow from the stat points they gain (same rules, kept on the ninja).
- **Fix:** Control and Willpower training never counted toward flaw cures (only the five body stats did); now they
  do, and they grow gifts.
- **Chakra identity** (`chakra/ChakraIdentity` on the player, the same data on NPCs; textures and qualities are data
  files in `data/noirm/chakra/textures/` and `qualities/`): texture weights favour your natures (warm ↔ fire, cold ↔
  water, electric ↔ lightning, heavy ↔ earth, jagged ↔ wind); 1 % each for the rare **black** (abyssal), **white**
  (radiant) and **gold** (regal) chakra, which bring their rare texture. Each texture and quality carries a small perk
  (about 3–8 %). Each born nature rolls a strength: weak ×0.85, normal ×1, strong ×1.15 on its affinity (25/50/25).
- **Change:** a shade from −100 (dark) to +100 (bright). Killing villagers or downed foes, a crew mate dying and the
  Mangekyō darken it; sparing a foe, healing others and accepting your dark self brighten it. Past −60 your quality
  turns **dark**, past +60 **pure** (it returns when the shade comes back past ±30). The shade tints your colour.
- **Seen by others:** your colour (shaded) tints jutsu openings (the cast flourish and the charge) and the aura;
  each texture adds its own particles there (sparks, frost, embers, dust, shards, a soft glow; ink, white light,
  gold flecks for the rare ones). **Signature:** ninjas who fought you remember your chakra and say so when they
  meet you again ("That chakra, cold and jagged. You again."); sensor ninjas describe a stranger's chakra; if you are
  a sensor, a ninja you know entering your range is announced.
- **Commands:** `/noirm gift tier <id> <1-5>`, `grow <id> <points>`, `combos [all]`, `combo <id>`, `flip <flaw>`,
  `synergy`, `lose`; `/noirm chakra` (show), `texture <id>`, `quality <id>`, `colour <name|#hex>`, `shade <n>`,
  `strength <nature> <weak|normal|strong>`, `reroll`, `inspect`, `list`.
- **No packet changes:** the tiers and identity live on the server; the HUD's chakra colour is sent shaded in the
  existing field. Protocol stays 58.
- **Deferred:** passing born gifts to heirs and aging (wave 17, death and legacy; born vs earned is already kept);
  showing tiers and the identity on the new character card (wave 11); full auras (wave 6).

**As built (0.47.0):**
- Code: `gifts/GiftGrowth` (rules, growth, tiers, combos, flips, death loss, masters' pick, crew growth, synergies);
  `chakra/ChakraIdentity` (the data, on players in `ShinobiData` as `ChakraIdentity`, on NPCs in the persistent tag
  `NoirmChakra`), `chakra/ChakraLooks` (texture and quality files, rolls, particles), `chakra/ChakraColours`,
  `chakra/ChakraEvents` (shade changes, signatures, sensing); `command/ChakraCommand`. Talents gained `recipe` and
  `recipe_nature`; `TalentData` keeps `Tiers`, `Growth` and `Earned` (gifts gained in play, for heirs later).
- **Generated:** `tools/traitgen/gen_growth.py` writes the 53 combos and 30 flips (weight 0: never rolled at birth),
  `trait_growth/rules.json`, the `raise_gift` lesson on all 10 masters (Guy 600, Kakashi 900, Tsubaki 700, Jiraiya
  1200, Orochimaru 1500, Rensai 600, Shibi 700, Stone Hermit 800, Taiko 800, Amado 1000 ryo) and their names.
  `--check` proves every part is a real non-flaw gift, no recipe needs two gifts that exclude each other, and every
  flaw has a flip.
- **Tiers** scale only the good side (`Perk.good`): a mixed gift's cost and a flaw never grow. Training raises tiers
  up to IV by itself; V only through a master (or `/noirm gift tier`). A hidden gift that grows says so by family
  only. Tier V shows a "LEGENDARY" title with the challenge sound; a combination shows "Combination" with the beacon
  sound and reveals any hidden parts.
- **Rule gifts grow too:** the lightning rod catches more (35 % × the tier's scale, at most 70 %), and Perfect memory
  learns from 2 watches at tier III and 1 at tier V.
- **Crew mates** keep their growth on the ninja (`NoirmGiftGrowth`); their gifts grow to tier IV at most, and the
  leader hears about it.
- **Shade, as built:** killing a villager −10, a yielded foe −8, a crew mate dying −10, the Mangekyō −25; sparing a
  downed foe +5, recruiting +3, accepting your dark self in the mindscape +25. ("Healing others" was not built: there
  is no single "you healed someone" moment yet; it can join when medical jutsu get one.) Past −60 the quality turns
  dark, past +60 pure, and the born quality returns once the shade is back inside ±30.
- **Strengths** multiply the player's own affinity (not an imitated one) and NPC jutsu affinity.
- **Looks:** the shaded colour goes to the cast flourish, the charge's gathering palette, impact sparks, the
  awakening aura and the HUD (the existing colour field, so no packet change). Texture particles: sparks, frost,
  embers, ash, crits, ink, end-rod light, wax flecks; smooth chakra is a soft glow in your colour.
- **Signature:** a ninja who trades a hit with you remembers you (up to 8 players each, 48 ninjas on your side); when
  one targets you again it says "That chakra... you again" (once a minute); a sensor ninja describes a stranger's
  chakra. A sensor player hears when a ninja they know comes into range (checked every 2 s).
- **NPCs** roll their identity the first time it is needed (never on the test server, so old tests stay stable).
- **Commands:** gift `synergy`, `combos [all]`, `tier`, `grow`, `combo`, `flip`, `lesson <master>`, `lose`; chakra
  (show), `list`, `inspect`, and with cheats `texture`, `quality`, `colour`, `shade`, `strength`, `reroll`, `meet`,
  `sense`.
- **Fix:** Control and Willpower training now count toward flaw cures and grow gifts (they never called the gift
  code before).
- **Tests:** 21 new (`GiftGrowthGameTests` 13, `ChakraIdentityGameTests` 8); two old tests now skip what this wave
  added (the canon-clans check counts rolled gifts only; the Stone Hermit's lesson count skips services).

## 0.47.1: the owner's cloak and gore pass (protocol stays 58)

**Owner's words** (2026-12-10 23:50 Bogota, after 0.46.0): "I want the other layer of the beast cloak removed, and
the blood and injuries from gore. You can still get an arm cut, for example, but lessen the injuries a lot. I love
the inner part of the cloak though: make it more flammy, with the things you did before."

Ten minutes later: "Also remove the seal on the abdomen and the kind of burned state you have after using the
cloak. If you need better guidance, you can do a guide with ideas and questions."

**Read as:** the "other layer" is the outer bubbling shell; the "inner part" is the coat on the body itself (full
mode's gold glow with the marks, version 2's skeleton); "the things you did before" is the particle aura the cloak
had before 0.46.0.

**As built:**
- **Cloak** (`client/vfx/CloakLayer`, `ClientCloaks`): no outer shell in any version. Version 1 is a coat on the body
  in the beast's colour (see-through by the cloak file's `shell.alpha`, .62), version 2 a dark coat (.88) with the
  white skeleton, full mode the gold coat with the marks. The coat breathes (±8 %). Flames root on the skin, 1.8×
  as many and 1.25× taller (full mode 1.6× more again), and flare during a burst. Ears, horns and wings grow from
  just off the head. The old aura is back, drawn by each client in the beast's own tones: soft glows rising all
  over the body (2 + 1 per tail each tick), flame tongues licking off it, real flames at the feet in version 2. The
  cloak file's `inflate`, `bubble` and `wobble` are no longer used by the cloak (effect files with shell layers
  still use the shell).
- **Gore** (`gore/Gore`): `BLOOD_SHOWN` and `CUTS_SHOWN` are off: no blood on bodies or clothes, no drops, trails,
  pools or spurts, no gashes. Bruises build at a quarter (`INJURY_SCALE`) and never pass .35 (`INJURY_MAX`). Dirt and
  soot stay. Killing blows sever far less often (blade .35, blast .3, heavy .2; were 1, .9, .85) and never take the
  head (`HEADS_SEVER`); a limb comes off in a puff of smoke, and the cut is a dark burn sealed by chakra
  (`tools/goregen/gen_gore.py` → `wound.png`). Arms lost for good in deadly fights (prosthetics) are unchanged.
- **No seal, no scars** (`biju/CloakLooks` → `SEAL_SHOWN`, `SCARS_SHOWN` off): a look always carries stir 0 and
  burn 0, so the belly seal never glows and version 2 leaves no burn scars (it still costs health); scars saved before
  0.47.1 are cleared on the next tick. `/noirm cloak stir` and `cloak burn` are gone (they would do nothing now).

## Wave 6: auras and Sage Mode (0.48.0, protocol 59)

**Owner's words** (auras, sage_mode). Auras: a personal aura per character (colour + texture); it shows **only in
fights and while charging** ("they shouldn't be always on display"); states **calm, charging, angry, exhausted,
powered-up**; charging = a **dust ring, small stones lift, air ripples**; its **size grows with the chakra pool**;
rage = **red spikes**; low chakra **flickers and breaks**; **rare shaped auras (shark, lion, dragon)** for great
pools; **sensors and the Byakugan see auras through walls**; **named NPCs get their own looks**. Sage Mode: while
gathering, **the world flows in**; **each school looks different** (toad, snake, slug, Hashirama, others); its aura
is a **calm breathing shimmer**; **imperfect mode grows animal features** (warts, webbed hands, scales, horns);
failing **petrifies you from the feet up** with a creeping stone texture; **everything alive glows faintly**
(sensing); **the eyes animate**; the eye marks **paint on with a brush stroke**; sage taijutsu shows **green ripples
and longer reach**; **elder toads on your shoulders** for an imperfect (toad) mode. The owner's 0.47.1 call stands:
no outer shells, coats on the body.

**Plan:**
- **The aura** (`com.noirm.aura`): every player and NPC ninja has a look the server works out every 5 ticks and
  sends when it changes (`AuraPackets.Look`, the one packet change: protocol 59): colour (the shaded chakra colour,
  wave 5), texture, state, size, shape, and the sage school and imperfect level.
- **States** (first that applies): **sage** (Sage Mode on), **powered** (a mode, the cloak, an awakening),
  **charging** (a charged jutsu gathering), **exhausted** (in a fight under 15 % chakra), **angry** (in a fight under
  35 % health, or with dark chakra), **calm** (in a fight), **hidden** (otherwise: no aura). In a fight = hurt or
  hurt something in the last 10 s (players), a target or a recent hit (ninjas).
- **Size** from the chakra pool: 0.85 at 100 chakra, +0.35 per doubling, up to 2.2.
- **The look on the body** (client `AuraLayer`, like the 0.47.1 cloak coat): a breathing coat in your colour, thin
  flames of chakra rising off the skin, your texture's particles; **charging** adds a dust ring at the feet, stones
  lifting off the ground and air ripples, and the coat brightens; **angry** turns the edges red with spikes;
  **exhausted** flickers and breaks (the coat drops out in random frames, the flames gutter); **powered** is bigger
  and brighter.
- **Shapes:** a rare roll with the chakra identity (5 %: shark, lion or dragon, `data/noirm/aura/shapes/`), shown
  only by a great pool (`min_chakra` per shape, 400) while charging, powered or angry: a big blobby chakra shape
  around you drawn from boxes (`assets/noirm/vfx/aura_shapes/<id>.json`, the chakra shader).
- **Named NPCs** (`data/noirm/aura/named/<key>.json`, key = a master id or `legend_<kind>`): a fixed colour,
  texture and shape (Might Guy green and heavy, Kakashi pale electric, Jiraiya warm red, Orochimaru violet and cold,
  the legends by kind).
- **Seeing through walls:** the Byakugan's silhouettes take each body's aura colour while its aura shows; a sensor
  crouching to concentrate sees glowing aura cores through walls within their sensing range; Sage Mode makes
  everything alive within 24 blocks glow faintly in the school's colour.
- **Sage schools** (`data/noirm/sage/schools/<id>.json`: colours, mark colour, eyes, imperfect features,
  particles): **toad** (signed the toads), **snake** (the snakes), **wood** (Hashirama cells), **slug** (data only
  for now: no slug contract yet), **stone** (the Stone Hermit's own, everyone else). `/noirm sage school` overrides.
- **Sage Mode's look:** a calm breathing shimmer in the school's colours (no flames), slow motes; the marks and eyes
  per school (toad orange pigment and bar pupils, snake violet and slits, wood green, slug pale green, stone
  ochre) that **paint on in two strokes** over half a second; the irises glint; while gathering, motes and leaves
  **stream in** from 3-6 blocks around; sage hits throw **green ripples** (the reach bonus stays).
- **Imperfect** (Sage Mode over your safe limit or with stone on the skin; level 1-3 by how far over): the school's
  features fade in (toad warts and webbed hands, and two elder toads on the shoulders; snake scales; wood bark and
  little horns; stone cracks and horns; slug a wet sheen).
- **Petrification from the feet up:** the stone textures now climb from the feet (stage 1 the legs, 2 to the chest
  and hands, 3 all but the face, 4 a statue).
- **Commands:** `/noirm aura` (yours), `aura list`, cheats `aura state <state> [seconds]` (on you or the ninja you look
  at), `aura shape <id|none>`; `/noirm sage school <id|auto>`, `sage imperfect <0-3> [seconds]`.
- **Tests:** the state follows the situation (hidden, calm, charging, angry, exhausted, powered, sage); size grows
  with the pool; shapes only with a great pool while flaring, and rare; named looks; the look is sent only on change;
  schools from the contract and cells; imperfect over the limit; gathering streams motes in; sage hits ripple; the
  commands. Client smoke for the layers.
- **Deferred:** a slug contract (the slug school is data until then); NPC sage users; shaped auras for crews.
