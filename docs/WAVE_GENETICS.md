# Wave: genetic engineering (owner's brief, 2026-12-09)

## The owner's words
> "Let's now work more on genetic engineering. We see in Boruto how Kawaki got his body completely genetically
> engineered to have that changing-forms property, making him much stronger, etc. Make an extensive research, very
> extensive. When you're done I want you to ask me a lot of questions and make suggestions about everything you
> encounter: research genetics in Naruto, the mutations, Amado as the scientist, more Orochimaru, etc. Give me about
> 20 new suggestions, each one with at least 5 questions to make it more accurate. Also, I want visuals for all of
> it, canon-accurate ones. If they say something crazy, I want it done in the mod. Get to work."

## Phase 1: research (done 2026-12-09)
Two research sessions run in parallel. Each writes one long research document plus a suggestions file. No game code
is written in this phase.

| Part | Branch | Covers | Writes |
|---|---|---|---|
| R1 | `claude/research-genetics-boruto` | Boruto-era science: Kāma, Kawaki, Amado, Kara, scientific ninja tools, Shinjutsu, Ōtsutsuki evolution, the God Trees | `docs/research/genetics/BORUTO_SCIENCE.md`, `docs/research/genetics/suggestions_boruto.json` |
| R2 | `claude/research-genetics-naruto` | Naruto-era body science: Orochimaru (deeper), Kabuto, Hashirama-cell creations, Akatsuki bodies, the Sound Five, transplants, natural mutations, Zetsu, anime and film experiments | `docs/research/genetics/NARUTO_BODIES.md`, `docs/research/genetics/suggestions_naruto.json` |

Both parts are done: 24 suggestions (12 each) with 6-7 questions each, merged with the brief. Surprises worth
remembering:
- Kawaki's body has an attack/defence dial (Two Blue Vortex ch. 35), switched by a toad gadget that Amado can turn
  remotely.
- His shape-changing limbs are microscopic scientific ninja tools.
- Isshiki crawled into Jigen through his ear.
- Claw Grimes absorb a person into a tree, and a Thorn Soul Bulb hatches a living copy that hunts the people the
  victim loved.

Gaps both parts list:
- Narutopedia refused automated reads (HTTP 402), so a few colours and details are marked `[?]` or `[verify]` in
  the research docs.
- Two Blue Vortex is covered through ch. 39.

## Phase 2: questions (now)
The questions are on a page the owner answers at their own pace:
**https://claude.ai/artifact/8wHVCpaZwV1jQZfQbkXDs6**. Its source is `docs/research/genetics/questions/`.

- **What the page shows.** All 24 ideas. Each has:
  - what canon shows;
  - the crazy parts we keep;
  - how it looks in the mod, with colour swatches;
  - image-search links to canon pictures;
  - the questions, 157 in all, with the suggested answer marked;
  - a "Build it?" pick (first / later / skip);
  - a note box.

  There is also one general note at the end.
- **What was cut.** The "canon names or our own?" questions were dropped, because the mod already uses canon names
  and looks.
- **Heads-ups shown to the owner:**
  - The Rinnegan is on hold. It is touched by Chakra fruit (palm eyes, third eye), the Senju graft and the chakra
    receivers.
  - Pain is on hold. The chakra receivers are his technique.
  - Three kinds of clone exist: Amado's copies, Orochimaru's grown children, Shin's spare parts.
  - The God Tree cocoons overlap with the God Trees idea.
- **How to read the answers.** The page saves them into its database. Read it with `ArtifactData` `list` on the
  artifact URL:
  - `answers`: one doc per question, `{idea, question, choice, note}`. `choice` is the option label and may be empty
    if the owner wrote only a note.
  - `ideas`: one doc per idea, `{title, build: first|later|skip, note}`.
  - `general/note`.

  Unanswered questions have no doc. Treat an idea marked `skip` as cut, whatever its answers say.

## Phase 3: build waves (planned 2026-12-09 from the answers)
The answers are copied in `docs/research/genetics/answers.md`. Seven ideas are "build first"; the owner's general
note asks for everything to meet in **character creation**, so every run starts different. Order:

| Wave | Version / protocol | What |
|---|---|---|
| **G1: Born different** | 0.38.0 / 51 | A **Birth** roll in the creator beside clan, purity, talents and origin: what your body is. Births are data (`data/noirm/living/births/*.json`), weighted, rerolled with each clan roll. First births use systems that exist: village-born (common), Orochimaru's test subject (DNA implants already in), Hashirama-cell survivor (Yamato), the rejects-nothing body (Shin), the perfect clone (an Artificial Human: clone quality, the Sage Transformation with the horn or the cyan aura by chance and quality). About 10 new genetic talents (rejection, expression, load, cell survival, dormant blood). The Aburame fix and `/noirm aburame off|on` ride along. |
| G2: Amado and the engineered body | 0.39.0 | Amado as a full master in a hidden lab (trust, ryo/samples/secrets, a removable kill switch), the engineered body (blade, spikes, hammer; the free dial; overheat shutdown; lines on use), prosthetics (living arm loss, many modules, breakable, repairable), the Kote (tool bench, cartridge tiers from mediocre to very rare and strong, disqualified if seen in an exam). Adds the births "engineered body" and "Amado's lab child". |
| G3: Grown bodies | 0.40.0 | Artificial Humans grown at the gene lab from samples (crew mates with free will, memory reset, the vats room in Orochimaru's hideouts), White Zetsu (spores, mimics of crew/NPCs/the player, cocoons, an army from Hashirama cells, the Guruguru half-body armour), the Chimera Technique (forbidden, whole person, no limit, solar eclipse event). |
| Later | — | The 16 "later" ideas, Kāma first (and its 0.3 % birth). |

### G1 as built (v0.38.0, protocol 51, branch `claude/project-thread-88nn9f`)
- **Births** are `data/noirm/births/<id>.json` (`weight`, `rarity`, `perks`, optional `body` and `story`; see the
  javadoc of `dna/Births` and `docs/TUNING.md`), loaded by `dna/Births` (`/reload`). The owner's answers: birth stays
  separate from origin, more diversity, its own rerolls, some secret, lab births have a maker with a kill switch, Kāma
  and the engineered body now in a simple form. So the birth lives in `CreatorData` (birth, quality, secret, rerolls
  used; `State` sends it, a secret one as village; protocol 51) and has its own **Birth tab** with 3 rerolls
  (`Action REROLL_BIRTH` → `CharacterCreator.rerollBirth`). `CharacterCreator.finish` calls `Births.apply` after the
  clan. On the game-test server the birth is always village, so creator tests stay steady.
- **12 births:** village 50, test subject 9, born strong 7, mutant 7, frail 6, perfect clone 5, rejects nothing 4,
  sage-touched 3, early awakening 3, Hashirama survivor 2, engineered body 1.5, Kāma 0.3 (weights).
- **Secret births** (`DnaData` `BirthSecret`, `RevealAt`): perks work, techniques and heat wait. `Births.reveal` on the
  day (`Births.tick`, once a second from `BirthEvents`), in a crisis (`AwakeningSystem` → `Births.onCrisis`), at an
  implant (`Genome.implant`), or when the kill switch fires.
- **Kill switch** (`KillSwitch`, `KillSwitchUsed`): births with a `maker`. 4 % a day, once: slowness, weakness and
  blindness for 6 s, then the reveal. G2 adds the surgery to take it out.
- **Engineered body** (`dna/Engineered`, body kind `engineered`): three mode jutsu in `jutsu/engineered/`, the dial
  (`melee_damage` and `damage_taken` perks), heat and shutdown, the last stand (`BirthEvents` LivingHurt, LOW).
- **Kāma** (`dna/Kama`, body kind `kama`): `jutsu/kama/kama_release`, growth while it is active, absorb (cancels a
  chakra hit: magic, explosions, projectiles), stages, the god's fit at 100 %. The Ōtsutsuki boss, the horn model and
  the Kāma's visuals come with a later wave.
- **Perks:** `gene_rejection` (×, Genome.rejectionChance), `gene_expression` (×, Genome.tick), `gene_load` (+,
  Genome.threshold), `gene_glitch` (×, Genome.checkLoad), `cell_survival` (+, HashiramaCells.survivalChance),
  `cell_takeover` (×, HashiramaCells.perMinute), `dormant_wake` (+, Bloodlines.onCrisis).
- **Talents** (`data/noirm/traits/`): stable_genome, volatile_genome, quick_expression, deep_genome, fragile_genome,
  cell_affinity, awakened_blood, chimeric_flesh.
- **Not built yet:** the horn model (the full Sage Transformation shows the cyan shroud with a gold edge for now), a
  clone's Mitsuki look in the creator, the Kāma's marks on the skin, Amado as an NPC who can use the kill switch on
  purpose, and removing it by surgery (G2).

### G2 part 1 as built (v0.39.0, protocol 51, branch `claude/project-thread-88nn9f`)
The owner asked for "Amado and his labs, every lab detail, large, a test build" (and not to go too hard), so this
part is Amado and the labs; prosthetics, the Kote and the "Amado's lab child" birth wait for G2 part 2.
- **Labs:** `amado/AmadoLabs` builds one code piece per chunk (the Orochimaru hideout pattern): `AmadoLabStructure`,
  `AmadoLabPiece`, `worldgen/structure/amado_lab.json`, set `amado_labs` (spacing 60, separation 30, kept 20 chunks
  from hidden villages), biome tag `has_structure/amado_lab`. Upper floor 12 below the surface, lower floor 9 below that.
  Rooms are `AmadoLabs.ROOMS` (id, floor, box, named); `AmadoLabs.Registry` (SavedData `noirm_amado_labs`) remembers
  labs and the rooms each player has seen. `ambience` plays the hum and room sounds and shows names; `appear` puts
  Amado at his desk.
- **Amado:** a canon master with `trial: amado_trust`. `Amado.talk` (an `Apprentices` talk listener) holds you at
  "wary" below bond 10, then offers the deal (a clickable choice); the master screen's test button talks instead of
  sparring (`MasterSystem.startSpar`). Lessons are services (`MasterPerks.ENGINEERED_SURGERY`, `REMOVE_KILL_SWITCH`)
  with ryo and errand/wait trials. `MasterRoaming.labHome` treats `amado_lab` like Orochimaru's hideouts.
- **Surgery:** `Engineered.surgery(player, data, "amado")` sets `DnaData.surgery` and `maker`, arms the kill switch and
  teaches the limbs; `Births.body` and `Births.contribute` read the surgery like a birth; `Births.maker` names the
  surgeon first.
- **Item:** `lab_notes` (`AmadoRegistry`), found in the labs, asked for by his procedures and loved as a gift.

### G2 part 2 as built (v0.40.0, protocol 52, branch `claude/project-thread-88nn9f`)
The owner chose prosthetics and the Kote ahead of the training science. Built from the genetics answers: prosthetics
allowed, from scientists, many modules, better than a real arm, ryo plus parts, they break and are repaired, worn by
war veterans and Kara, and only after really losing an arm (rare, in deadly fights). The Kote: made at a tool bench,
scrolls bought and made, a power system of tiers, any non-clan jutsu, disqualified if seen in an exam or spar, carried
by genin and Kara. Plus "Amado's lab child".
- **State:** `prosthetic/ProstheticData` inside `DnaData` (`Dna/Prosthetics`): a lost-arm mask (right, left) and a fitted
  `Arm` per side (kind, integrity 0-100, modules). Synced in `DnaPackets.Visuals` (a packed int, protocol 52);
  `ClientCells.stumps` hides a bare stump in `BendyModel`, `client/ProstheticLayer` draws a fitted arm
  (`tools/skingen/gen_prosthetics.py`, darker when broken).
- **Rules** (`prosthetic/Prosthetics`): perks through `Births.contribute` (a stump or broken arm: -20% melee, +25% jutsu
  cost; veteran +5% melee and 1 slot; combat +15%, -3% damage taken, 2 slots; scientific +25%, -5%, 3 slots). Hits wear
  arms (0.6 per damage × the kind's wear), modules wear 2 per use; at 0 it breaks. Scientific parts repair 25 each.
  Losing an arm: a blade, blast or 8+ hit that leaves you under 30% health, 4% × gore intensity, gore on, never in an
  exam. Hashirama cells grow back a bare arm.
- **Modules:** blade and shield (modes, group `prosthetic`), chakra cannon (projectile), grapple line (flicker),
  absorbing seal (passive: 40% to drink an elemental hit into chakra). Module jutsu are known while an arm carries them
  and blocked (`Result.NEEDS_ARM`) while it's broken.
- **Getting one:** master services `fit_veteran_arm` (medic Tsubaki, 600 ryo, 4 parts), `fit_combat_arm` (Amado, 1,500,
  8 parts), `fit_scientific_arm` (Amado, 4,000, 16 parts, lab notes once), `repair_prosthetic` (Amado, 200).
- **Kote** (`prosthetic/Kote`, `KoteItem`, `KoteScrollItem`): 3 scrolls, use to fire (loads from the bag when empty),
  30 ticks between shots, no chakra or seals. `JutsuCaster.fireStored` runs the behaviour at the scroll's power: crude
  45%, standard 70%, fine 90%, masterwork 115% (shop weights 50/32/14/4). Recorded scrolls follow your mastery (a third,
  two thirds, all; mastered may come out a masterwork, 25%, +25% for Amado's lab child). Clan, eye, beast, sage, body,
  gate and channelled jutsu can't be sealed.
- **Tool bench** (`ToolBench`, a chat menu running `/noirm bench`): a Kote (4 iron, 2 parts), modules (parts + 2 iron),
  recording (paper, a part, 30 chakra). In Amado's workshop too, with parts, a module and a scroll in the parts chest.
- **Shops:** weaponsmith (parts 60, two crude/standard scrolls), scroll seller (three scrolls, any tier), black market
  (a Kote 1,500, cheaper parts, two scrolls up to masterwork).
- **Cheating:** `Kote.caught` after every shot: your examiner (`Exams.examiner`) or sparring master who sees you (32
  blocks, in sight, turned your way) fails the exam or ends the spar.
- **NPCs:** encounter fields `kote_chance` and `kara`: village squads 20% per member, rogue bands 15%, the new
  `kara_cell` (rare, far out, everyone armed with better scrolls). `NinjaFightGoal` fires a loaded scroll instead of a
  ranged jutsu now and then.
- **Birth:** `amado_lab_child` (rare): body `prosthetic` (born without the right arm, his scientific arm with a blade),
  Amado's kill switch, the recording edge.
- **Commands:** `/noirm prosthetic`, `/noirm kote`, `/noirm bench`.

## Rules for every phase
- **Canon first, with evidence tiers.** The tiers are manga > official databook > anime > novel or film > game, as
  in `docs/clans/clans_research.md`.
  - Cite chapter and episode numbers.
  - Mark anything uncertain.
- **Crazy canon stays.** If canon shows something wild, the mod gets it. Examples:
  - Madara's chest with Hashirama's face;
  - Danzō's arm of Sharingan;
  - Kakuzu's five hearts;
  - Kidōmaru's six arms;
  - Kawaki's morphing limbs;
  - Kinshiki turned into a chakra fruit.

  Stylise body horror to the mod's current gore level, with no extra blood.
- **Visuals must match canon.** Every suggestion carries a visual spec, so the build wave can make our own pixel
  models, textures and effects that match canon. The spec covers:
  - shapes;
  - colours, as hex;
  - size against the body;
  - where on the body;
  - how it moves;
  - sounds.

  Reference image links are for looking only. Never copy art into `src/`, and never commit franchise images.
- **Fit what already exists:**
  - the DNA system (samples, implants, genetic load, Hashirama cells, gene lab, black market; `docs/WAVE_DNA.md`);
  - Orochimaru (labs, Cell Studies, the Curse Mark, Edo Tensei; `docs/masters/orochimaru*.md`);
  - Bloodlines and the Lineage API (`docs/CLANS.md`, `docs/clans/bloodlines.md`);
  - the summon system;
  - evasions;
  - the downed system;
  - the living world.
