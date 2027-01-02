# Docs index

One line per doc: what it's for and when to read it. Sizes in KB, so you can judge the cost. For big docs, read only
the part you need: `python3 tools/dev/docsec.py docs/X.md` prints the outline, `... docs/X.md "heading words"` one section.

## Start here
| Doc | KB | What / when |
|---|---|---|
| `../CLAUDE.md` | 7 | Project rules and commands. Always (loaded automatically). |
| `INDEX.md` | 5 | This list. Always. |
| `STATUS.md` | 3 | The dashboard: current version, in progress, next steps, flaky tests. Read when planning or briefing. |
| `../.claude/skills/*/SKILL.md` | 2-5 each | Step-by-step recipes (helper rules, add a jutsu/entity/command/clan perk, game tests, models, textures, merging, releasing). Read the one for your task. |

## Plans and history
| Doc | KB | What / when |
|---|---|---|
| `ROADMAP.md` | 10 | The vision and milestones. When planning a wave. |
| `WAVE_WORLD.md` | 9 | The world wave (v0.7): hunter squads, the Ninja War and small events, more villages and wild ninjas, the downed system. Hunts, events, worldgen or downed work. |
| `WAVE_WORLDGEN.md` | 12 | The NOIRM world (owner's brief, WG-1 as built: lands, borders, biomes, planned settlements, roads, Myōboku; WG-2 plans). Any world-gen work. |
| `WAVE_BIOMES.md` | 7 | The biome beauty pass (v0.31): landmarks per biome with open ground between, the `landmark` and `clear_of_plan` placement rules, sandstorms, the chunk-patch tests and their numbers. Any biome or land-feature work. |
| `WAVE_COMBAT_EVASION.md` | 6 | The combat evasion wave (v0.9): data-driven evasions picked by context, struggles, enemy tells, NPC pattern memory. Evasion, clash, tell or NPC-adaptation work. |
| `WAVE_DOWNED_POLISH.md` | 5 | The downed polish (v0.8): crawl pose, carrying the downed to safety, war XP ×5, fame-and-fear heat. Downed, carry or heat work. |
| `WAVE_DNA.md` | 9 | The clan DNA wave (v0.15): samples, implants, genetic load, Hashirama cells, the gene lab, the black market, with every number. DNA, cells or medical-skill work. |
| `WAVE_GENETICS.md` | 6 | The genetics wave brief (owner's words, research R1/R2, questions) and the build plan: G1 births in the creator (as built), G2 Amado and the engineered body, G3 grown bodies. Genetics work. |
| `WAVE_SCIENCE.md` | 14 | The training science brief (owner's answers, plan) and as-built notes: S1 lab science (gauge, scan, simulator, gear, drugs, machines, tech views), S2 the mindscape. Science or training work. |
| `WAVE_UNIQUE_RUNS.md` | 8 | The unique-runs plan (17 waves from the owner's 539 answers) and wave 1, the world table: run settings, presets, rolls and odds tiers, pity, world rules and quirks, the run card. Run settings, odds, world rules or any later unique-runs wave. |
| `WAVE_FEEL.md` | 6 | The feel wave (v0.12): the health curve for everyone and the health bar, spars that adapt to you, lesson trials instead of rank/stat/mastery gates. Health, spar or master-lesson work. |
| `WAVE_MASTERS.md` | 15 | The canon masters wave: the owner's answers, the expanded design (A–E) and part 1 as built (the apprenticeship framework, Kakashi). Masters work. |
| `masters/<name>.md` | 3 | Per-master research and how canon became game pieces (`masters/kakashi.md`). Before touching that master. |
| `masters/orochimaru_research.md` | 217 | The owner's long Orochimaru research brief (life, motives, experiments, labs, techniques, the attribution audit). Use `docsec.py` a section at a time; for canon checks on Orochimaru. |
| `WAVE_JIRAIYA.md` | 8 | The Jiraiya wave (v0.16): his presence, the impress test, 12 chapters, toad letters, the novel, Frog Kata, Toad Sage Mode at Myōboku, the summon system and the toad partner, the late-arc set-up, the boss. Jiraiya, summon or toad work. |
| `WAVE_OROCHIMARU.md` | 12 | The Orochimaru wave (v0.17): hidden labs, the Dark Bargain, 12 chapters, the Curse Mark and takeovers, Cell Studies, Edo Tensei, Kabuto, the mind fight, the Sound Four, the White Snake boss, with every number. Orochimaru, snake or Curse Mark work. |
| `WAVE_UNIQUE.md` | 14 | The "unique worlds, unique runs" wave: Part A bloodlines (two clans, per-perk genetics, dormant kekkei genkai, chakra colour; as built, v0.36.0) and Part B living world (world roll, Seven Swordsmen and blades, purge, origins, parents, rival, news popups; as built, v0.37.0). Bloodline, lineage, world-roll, origin, rival or news work. |
| `WAVE_NEXT.md` | 2 | The owner's queued requests (next build). When planning. |
| `WAVE_FIGHT_CORE.md` | 5 | The shared fight core (0.52.0): vanish, chase, clash, the beat, heat, finishers, ultimates, the director, the retired styles. Any melee work. |
| `WAVE_SILENT_KILLING.md` | 4 | Silent Killing (0.53.0): Shadow, the Hidden Mist and its ripples, the water clone, Quiet End, the Eight Points, Zabuza. |
| `WAVE_EYES.md` | 6 | The eyes waves (E1 Kamui and two separate eyes, then awakening, Mangekyō, Hyūga, eye trade, Rinnegan, Tenseigan): what each does, the canon behind it, where to tune. Eye or Kamui work. |
| `WAVE_SHARINGAN.md` | 6 | The Sharingan wave (0.54.0): awakening moments, the tomoe tree, reading seals and lips, copy rules, mirror strike, the Eyes screen. |
| `WAVE_MANGEKYO.md` | 7 | The Mangekyō and Susanoo wave (0.55.0): patterns, new eye abilities, the Susanoo model and its rules, strain, the wheel. Read before touching `dojutsu/Mangekyo*` or `dojutsu/susanoo`. |
| `WAVE_BOTH_EYES.md` | 11 | Both eyes (0.56.0): the gaze and genjutsu, Kagemori's five forms, the Ash Regent, Izanagi and Izanami, the Naka shrine, love and hate, Uchiha and Hyūga life, the Byakugan, Gentle Fist. Read before any eye, clan-life or Gentle Fist work. |
| `WAVE_RINNEGAN.md` | 11 | The Rinnegan (0.57.0): the awakening, all the paths, shadows and stars, who else has the eyes, villages, rules learned. Read before any Rinnegan work. |
| `WAVE_RINNEGAN_2.md` | 10 | The Rinnegan, polished (0.58.0): flying and the path bar, mastery, its own screen, the great push, the six, beasts, Utsuro, moons that stay, star metal, how the world answers. Read after `WAVE_RINNEGAN.md`. |
| `WAVE_CHARACTER.md` | 4 | The character wave (0.59.0): how people are painted, faces that move, the hair, joints, who looks like what. Before any work on looks. |
| `WAVE_CREATOR_SCREEN.md` | 7 | The creator screen (0.60.0): what the owner answered, every page and file, the ninja card, waking up, hair that grows, height, share codes. Before any work on the creator. |
| `WAVE_FAR_VIEW.md` | 4 | The second jar (world gen, far view, speed): the owner's words, what was measured, which mods exist for us, where the questions are. Before any work on world gen speed, render distance or performance. |
| `WAVE_SENRIGAN_1.md` | 6 | Senrigan 1 (0.61.0): the ground in a fight and its scars, ninja running, no waiting for land, drawing less, the speed page. Before any work on destruction, movement, speed or the client's drawing cost. |
| `WAVE_ROOTS.md` | 4 | 0.63.0: family and home, the childhood friend who becomes your rival, stance and run, the look of your chakra. Before work on childhood, parents or the rival. |
| `WAVE_SENRIGAN_3.md` | 9 | Senrigan 3 (0.64.0): 16 km of far land, what you have seen remembered, the Mist's wall, the living horizon, the message bird; how it is built and its traps. Before any work on the far view. |
| `WAVE_TRAINING.md` | 4 | Physical training (0.66.0): what the owner decided in 168 answers, the body's four parts, exercises, weights, food and sleep, places, masters' programmes. Before any work on training or stats. |
| `WAVE_CHAKRA_LOOKS.md` | 8 | Chakra and jutsu looks (0.67.0): the owner's decisions, the drawn-effects engine (Ink) and how to use it, new jutsu and the way through them. Before any work on a jutsu's look, aura, charging or the J screen. |
| `WAVE_MASTERS_PEOPLE.md` | 7 | Masters as people (0.70.0): the talk box every dialogue uses, how to write lines, the fight eye, rounds, lives, ways of teaching, neighbours, camps. Before writing any dialogue or touching masters. |
| `WAVE_CLONES.md` | 5 | More for the creator, one clan kept, clones with jobs (0.69.0): the owner's words, the jobs and what comes back, where new looks go. Before adding looks, clothes or clone work. |
| `WAVE_HORIZON.md` | 11 | Speed, memory, the far view and the land (0.68.0): the owner's words, how we measure, before and after, beside Voxy, how it is built and the traps, the two makes of land. Before any work on speed, memory, Senrigan or how land is made. |
| `WAVE_WARDROBE.md` | 5 | Clothing and weapons (0.65.0): what the owner decided, as built, how garments are painted, bent and worn, 3D weapons, owners, forge, pieces with a story. Before any work on clothes, armour or weapon looks. |
| `WAVE_SENRIGAN_2.md` | 9 | Senrigan 2 (0.62.0): the new land and the second jar: the owner's answers, the map, what lives on it. Before any work on the new world. |
| `WAVE_CLAN_REVISION.md` | 5 | The clan revision (v0.35.2): power types, homes, family-level names made notable families, canon fixes with mechanics, 7 new clans, clan relations, per-clan table. Clan work, the Bloodlines wave. |
| `WAVE_V03.md`, `WAVE_STYLES_CLANS.md`, `WAVE_CREATOR_UI.md`, `WAVE_JUTSU_VISUALS.md`, `CHAKRA_WAVE.md`, `WAVE_HYUGA.md` | 2-24 | One owner brief per wave (what was asked, in the owner's words). When working on that wave. |
| `BLUEPRINT.md` | 7 | The owner's master blueprint ("guides, doesn't erase"). Before rebuilding a system. |
| `APX.md`, `SURVIVAL.md`, `PLAYTHROUGH.md` | 4-17 | APX 0.1 decisions; the survival plan; the survival playthrough and balance findings. Balance or survival work. |
| `CHANGELOG.md` | 7 | What changed in recent versions (v0.2 on). Only to know when/why something changed. |
| `changelog/archive.md` | 54 | Older changelog (Foundation to APX 0.1). Rarely. |
| `status/history.md` | 9 | Old release state tables moved out of STATUS. Rarely. |
| `DECISIONS.md` | 9 | Standing decisions (owner and project). Before changing a rule-like behaviour. |
| `QUESTIONS.md` | 7 | Owner questions per release (the live list is on the progress map). When asking the owner. |

## Design docs (read the one for the system you touch)
| Doc | KB | What / when |
|---|---|---|
| `COMBAT_DESIGN.md` | 52 | Combat rules, moves, styles, the animation engine, and the flow styles of the redesign (last section). Any combat work (CLAUDE.md requires it). |
| `POWERS_DESIGN.md` | 24 | Clans, jutsu, Sharingan, awakening, tailed beasts, water walking. Powers work. |
| `CLANS.md` | 44 | The 33 canon clans as built: perks, gaps, clan jutsu; "Clan revision": `power_type`, `home`, houses, heirlooms, the new perks and the `clan_relations.json` format. Clan work. |
| `clans/clans_research.md` | 216 | The owner's clan research book (history, power types §57, evidence audit §76–81, relationships §102–110). Read a section at a time with `docsec.py`. |
| `clans/README.md` | 3 | Index of the per-clan canon research (`clans/<clan>.md`, 1-16 KB each; `_overview.md`, `balance.md`). Before designing a clan feature. |
| `CLAN_RESEARCH.md` | 1 | Stub pointing to `clans/`. |
| `TRAITS.md` | 6 | Personal talents. Talent work. |
| `ABURAME.md` | 73 | The Aburame: research, design, build checklist. Aburame work (use `docsec.py`). |
| `INUZUKA.md` | 19 | The ninja hound. Hound work. |
| `GENJUTSU.md` | 8 | Genjutsu scenes and Body Flicker. |
| `FLYING_RAIJIN.md` | 11 | The Flying Raijin. |
| `WEAPONS.md` | 16 | Ninja weapons and movesets. |
| `PILLS.md` | 13 | Pills, foods, the apothecary. |
| `WORLDGEN.md` | 16 | Villages and world generation. |
| `SOUND.md` | 12 | Our synthesised sounds (`tools/soundgen`). |
| `UI.md` | 11 | The UI kit and the Shoji look. Any screen or HUD work. |
| `ART_STYLE.md` | 13 | Art rules for every generator. Any texture work (skill `textures`). |
| `../refs/<subject>/` | - | The owner's reference images, local only (never committed: copyrighted; the repo is public), with `views.md`. Skill `noirm-reference-reading`. |
| `entities/<id>.md` | 3-6 | Creature briefs (skill `noirm-entity-design`): canon anchors, bone tree, moods, idle life. `entities/shukaku.md` is the first; `entities/toad.md` (every Myōboku toad). Before touching that creature. |
| `RESEARCH.md` | 10 | General canon research notes. |
| `research/genetics/BORUTO_SCIENCE.md` + `suggestions_boruto.json` | 71 + 66 | Genetics wave research R1 (Boruto era): Kāma, Kawaki's engineered body, Amado, Kara, scientific ninja tools, Shinjutsu, chakra fruit, Claw Grimes and God Trees, Jōgan, Nue; 12 build suggestions with owner questions. Genetics or Boruto-era work (use `docsec.py`). |
| `research/genetics/NARUTO_BODIES.md` | 81 | R2 research: Naruto-era bodies (Mitsuki/Shin, curse-mark Level-2 atlas, Kabuto, Hashirama-cell creations, Akatsuki bodies, transplants, Zetsu, Root, film Chimera) with tiers, chapter refs, visual specs (hex) and NOIRM fit. Use `docsec.py`; before any genetics/body-mod build. |
| `research/genetics/suggestions_naruto.json` | 61 | 12 owner-facing build suggestions from R2, each with 6-7 multiple-choice questions. For the orchestrator's question round. |
| `research/genetics/answers.md` | 8 | The owner's 157 answers to the genetics questions, per idea (7 build first, 16 later) and the general note (everything meets in character creation). Before any genetics build wave. |
| `research/genetics/questions/` | 27 + 115 | The owner's genetics questions page (artifact https://claude.ai/artifact/8wHVCpaZwV1jQZfQbkXDs6): `index.html` source, `build.py` (makes `ideas.json` from both suggestion files; see `GENERATED.md`). The answers live in the artifact's database (`answers`, `ideas`, `general/note`). Genetics planning. |

## Reference and how-to
| Doc | KB | What / when |
|---|---|---|
| `TUNING.md` | 12 | For the owner: change numbers without Claude (config, data + `/reload`, code constants). When adding tunable numbers. |
| `GENERATED.md` | 5 | Every folder/file a `tools/` script writes, and how to regenerate it. Never hand-edit those. Before changing any asset, move JSON, animation or lang from a generator. |
| `PROCESS_REVIEW.md` | 6 | The process review (bottlenecks and fixes). When changing how waves are run. |
| `status/ORCHESTRATOR.md` | 3 | The orchestrator handoff: open PRs, sessions, queued waves, reserved numbers, standing rules. Orchestrator only (skill `orchestrate`). |
| `COMMANDS.md` | 23 | Every command (generated by `tools/docs/gen_commands.py`; don't edit). When you need a command's syntax. |
| `CODEMAP.md` | 11 | Packages and main classes. Or `python3 tools/dev/codemap.py <word>` for a fresh one. |
| `GETTING_STARTED.md` | 19 | For the owner: running NOIRM on their computer. |
| `progress-map/index.html` | - | The progress map page source (its data is in the artifact's database). Only when changing the page. |
| `screenshots/` | - | Old screenshots (72 MB). Screenshots aren't deliverables any more; don't add new ones. |
