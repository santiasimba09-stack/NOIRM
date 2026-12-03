# Wave: Jiraiya, the Toad Sage (NOIRM v0.16 = 0.34.0, protocol 47)

Branch `claude/wave-jiraiya` (2026-12-03). The design is [`masters/jiraiya.md`](masters/jiraiya.md); the owner's
answers are in [`WAVE_MASTERS.md`](WAVE_MASTERS.md) ("The Sannin: the owner's answers (2026-12-03)").
This doc is the brief as asked, the decisions taken while building, and what's left for later.

## What was asked (the orchestrator's brief, from the owner's answers)

- **Jiraiya, fully, per his design doc.** Presence (hot springs and towns, with a routine; rumours lead to him), his
  pupil test, the bond, a 12-chapter arc of trials with **no rank gates**: Rasengan in 3 stages (minigames), toad-oil
  combos, hair needles, Toad Mouth Trap, Swamp of the Underworld, Barrier Encampment, the Five-Elements Seal and
  Unseal.
- **Unique mechanics:** spy-network toad letters, writing his novel, Frog Kata, Toad Sage Mode at Myōboku with the
  elder toads at the elders' seat (petrification risk, toad oil as a crutch), the hot-springs twist, disguise.
- **A general summon system** (Tsunade's slug, Orochimaru's snakes and Kakashi's ninken will reuse it): sign a
  contract scroll in blood, summon by chakra cost, size tiers, reverse summoning to the contract's home (Myōboku).
- **A permanent toad partner** like the hound: a mood, grows with your bond, fights and combos with you (Toad Oil
  Flame Bullet). A rare late summon of a giant chief toad. A real toad model replaces the placeholder Myōboku toad
  (creature pipeline: design → textures → animation; one solid pass).
- **The late arc:** he leaves to scout a Rain-like village. The owner wants Pain as that villain later: **don't build
  Pain or the Rinnegan yet.** Ship the setup and the choice (go with him or not), record the outcome flag, stop at
  "to be continued".
- **The boss version and graduation:** title, outfit (headband with 油, red haori, scroll), and a gift.

## Decisions taken while building

- **No new packets.** Everything new talks through chat (clickable choices run a hidden `/noirm jiraiya choose`
  command), the action bar (the Rasengan minigame's meter), written books (letters, the novel), entity data (the
  toad's size, mood and variant) and the existing master screen. The protocol number follows the orchestrator's reservation (47, after the DNA wave's 46).
- **Generic first:** the summon system is data (`data/noirm/summons/<contract>.json`), not toad code; the
  apprenticeship gains generic `choice` steps and per-master `flags`, so Tsunade and Orochimaru reuse them.
- **Myōboku's toads** are one entity with variants (wild, partner, elder, chief), one Blockbench model.
- **The late arc's two branches both stop at "to be continued"**: he leaves the world's roaming (away scouting)
  and his letters keep coming; the flag `late_arc` is `went` or `stayed`. The next wave (Pain) picks it up.
  `/noirm jiraiya return` brings him back if the owner wants to keep playing with him.

## The design as built (numbers)

### Presence
- **Home `hot_spring`:** Jiraiya appears at a hot spring (a village onsen, found by its steaming grates: a campfire
  under iron bars beside water) in the day (6000–13000 day ticks), and in the evening (13000–18000) on the town
  square of the village you're in, writing. Hot springs are remembered once seen, like Kakashi's memorial stones.
- **Travel schedule:** he stays at one remembered hot spring for **4 in-game days**, then moves to the next one.
  Villager rumours name the town he's at now (direction and distance), so rumours go stale when he moves.
- **The hot-springs twist:** near him in an onsen you heal ×2 out of combat; about once a day he's **caught
  peeping**: a bath-goer throws him out (poof, knockback, a line). Laugh (clickable) → bond +2; scold → bond +1 and a
  sheepish line.

### Becoming his pupil: the Impress Test (`"trial": "impress"`, 3 acts, retry the next day on failure)
1. **Be amusing:** he offers three things to say; the most absurd one wins him over (a gift from his likes also
   passes).
2. **Take a hit:** survive **90 s** while he reads and his tadpole toads pester you (non-lethal; drop under 30 %
   health and you fail).
3. **Research favours:** collect **5 stories** from villagers (each villager tells at most one; the kinds: elder's
   tale, baker's gossip, hunter's rumour, ninja's complaint, love story) into the **Research Notebook**, then hand it to him.

### The 12 chapters (arcs; no rank, stat or mastery gates)
| # | Arc | Steps (short) | Opens |
|---|---|---|---|
| 1 | `impress` | the test (above) | student |
| 2 | `book_begins` | story + choice (honest or flattering critique), errand (a letter to another town's bakery = bread), field: stillness 60 s, drill: **Rasengan stage 1** (water balloon, rotation) | |
| 3 | `rubber` | drill: **stage 2** (rubber ball, power), spar (a toad apprentice style), wait 1 day, story (the prophecy) | |
| 4 | `shape` | drill: **stage 3** (no container; shadow clones widen the window), field: smash 5 stone with Rasengan | **Rasengan** |
| 5 | `seal_oil` | drill: Five-Elements Seal ×3 on dummies or enemies, field: unseal yourself, story (the friend he couldn't save) | **Five-Elements Seal/Unseal**, **Toad Oil Bullet** |
| 6 | `hair` | drill: Wild Lion's Mane ×5 guards, spar, novel choice → first **novel** | **Wild Lion's Mane** |
| 7 | `toad_mouth` | field: trap 3 enemies in Toad Mouth Trap, errand: sign the toad contract in blood | **Toad Mouth Trap**, **Summoning: Toad**, the toad partner |
| 8 | `mountain` | field: arrive at Myōboku's elders' seat (walk, or reverse summoning), story (the elders) | **Reverse Summoning** |
| 9 | `stillness` | drill: hold nature energy at your limit 60 s near the elders (oil allowed), story, novel choice | **Toad Sage Mode**, **Swamp of the Underworld** |
| 10 | `frog_kata` | drill: 20 Frog Kata hits, spar, wait 2 days | **Frog Kata**, **Barrier Encampment** |
| 11 | `spy_network` | field: deliver 3 coded letters (villagers in 3 villages), choice (expose or blackmail) | the **intel feed** (daily letters) |
| 12 | `title_page` | story, novel choice → final novel, graduation | the mantle, the late arc |

Bond tiers as the framework: chapters 2–4 at student, 5–9 at disciple (bond 30), 10–12 at successor (bond 70).

### Unique mechanics
- **Toad letters (spy network):** a toad messenger hops up and leaves a letter (a written book). From disciple tier
  one a day; before that, a short hint every few days (the owner's open question 1: we chose "small hints early").
  Contents from the live world: hunter squads planning an ambush on you (sent when the squad is planned, before it
  arrives), war fronts, where other canon masters are, a bounty near you.
- **The novel:** at chapters 2, 6, 9 and 12 he offers three choices (gallant / comic / tragic). Chapters 6, 9 and 12
  hand you the book so far (a written book with your choices and your real deeds: fame, kills, wars). Carried, its
  main tone gives a small passive: gallant +10 % knockback resistance, comic +15 % stamina regen, tragic +10 % damage
  under 30 % health. Kakashi loves it as a gift.
- **Frog Kata:** a mode; each landed melee hit adds reach (+0.5 per hit, up to **+2.5**), 1.5 stamina per hit; 2 s
  without a hit resets it. A dodge in the kata makes the next hit +1.0.
- **Toad Sage Mode:** learned at Myōboku with the elder toads (Fukasaku-like and Shima-like elders at the elders'
  seat). Same nature meter and petrification as the Stone Hermit's path. **Toad oil** (the crutch): drinking it
  gives +20 nature energy at once and halves petrification for 5 min. The elders, or your toad partner, crack you
  free of the stone (15 % health). Toad Sage Mode is imperfect: toad features (warts, eye markings on the HUD), it
  lasts while the meter holds.
- **Disguise:** Jiraiya gives a **Transformation Charm** (a toad-skin mask item). Worn, enemy ninjas and hunters
  don't notice you beyond 6 blocks unless you attack; hunter heat gain ×0.5.

### Summons (`com.noirm.summon`)
- **Contract scroll** (`noirm:summoning_contract`, contract id in NBT). Use it: sign in blood (lose 2 hearts), the
  contract is yours. Jiraiya's chapter 7 gives the toad scroll; `/noirm summon contract <id>` gives any.
- **Summoning: Toad** (`universal/summoning`): hold the cast; the chakra you can pay picks the size tier:
  **small** (20 chakra, a messenger tadpole-toad, 60 s), **medium** (your partner toad: 40, permanent), **large**
  (90 chakra, a battle toad, 90 s), **giant** (250 chakra, the chief toad, 45 s, **rare**: only at successor bond).
- **Reverse Summoning** (`universal/reverse_summoning`): to the contract's home (Myōboku's elders' seat), and back to
  where you left by casting it again there.

### The toad partner (like the hound, `ToadPartner` variant `partner`)
- Mood (happy / content / grumpy / sulking): feed it (insects = spider eyes, slime balls, cookies), praise it
  (sneak-use), don't let it get knocked out. A sulking toad won't combo.
- Grows with your bond with Jiraiya and fights: levels 1–10 (size ×0.8 → ×2.0, health 20 → 120, tongue lash damage).
- **Toad Oil Flame Bullet:** your toad spits oil at your target; any fire jutsu (yours or another's) hitting the oil
  within 6 s ignites it into a burning 4-block field (+50 % fire damage). Your partner spits on its own when you
  cast a fire jutsu at its target.

### The late arc ("The Tale of Jiraiya the Gallant", set-up only)
After chapter 12 and graduation (successor), he tells you he will go to the rain-soaked village to find who is behind
its war and its "god". The choice (clickable): **go with him** (`late_arc = went`) or **stay** (`late_arc = stayed`).
Both: he leaves; a letter comes 2 days later; then "To be continued". No Pain, no Rinnegan.

### Boss version ("Jiraiya, Gallant Sage")
Hit him twice → legend fight (framework). Phases on his health: **Showman** (100–70 %: oil, flame bullet, hair
guard, a 3 s distracted window), **Toad Duo** (70–35 %: summons a battle toad, Toad Mouth Trap), **Sage**
(35–0 %: Toad Sage Mode look, Frog Kata reach, Big Ball Rasengan with a 1.5 s tell). Return 5 days, grudge 10.

### Graduation
Title "Disciple of the Toad Sage", the outfit (horned headband with 油, the red haori with yellow circles, green
kimono trousers, geta), his scroll (the toad contract, upgraded: summons cost −20 %) and the dedication page.

## Left for later
- Pain, the Rinnegan, the rain village and the rest of the late arc (the next wave reads `late_arc`).
- Tsunade, Orochimaru, and their contracts (the summon JSON is ready for them).
- Gamabunta-level chief toad animations beyond one pass; Toad Gourd Prison; Ultra-Big Ball Rasengan.
- The cross-master scenes (Tsunade reunion, Kakashi Rasengan vs Chidori).
