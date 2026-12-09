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
