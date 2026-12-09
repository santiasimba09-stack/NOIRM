# Wave: genetic engineering (owner's brief, 2026-12-09)

## The owner's words
> "Let's now work more on genetic engineering. We see in Boruto how Kawaki got his body completely genetically
> engineered to have that changing-forms property, making him much stronger, etc. Make an extensive research, very
> extensive. When you're done I want you to ask me a lot of questions and make suggestions about everything you
> encounter: research genetics in Naruto, the mutations, Amado as the scientist, more Orochimaru, etc. Give me about
> 20 new suggestions, each one with at least 5 questions to make it more accurate. Also, I want visuals for all of
> it, canon-accurate ones. If they say something crazy, I want it done in the mod. Get to work."

## Phase 1: research (now)
Two research sessions run in parallel. Each writes one long research document plus a suggestions file. No game code
is written in this phase.

| Part | Branch | Covers | Writes |
|---|---|---|---|
| R1 | `claude/research-genetics-boruto` | Boruto-era science: Kāma, Kawaki, Amado, Kara, scientific ninja tools, Shinjutsu, Ōtsutsuki evolution, the God Trees | `docs/research/genetics/BORUTO_SCIENCE.md`, `docs/research/genetics/suggestions_boruto.json` |
| R2 | `claude/research-genetics-naruto` | Naruto-era body science: Orochimaru (deeper), Kabuto, Hashirama-cell creations, Akatsuki bodies, the Sound Five, transplants, natural mutations, Zetsu, anime and film experiments | `docs/research/genetics/NARUTO_BODIES.md`, `docs/research/genetics/suggestions_naruto.json` |

## Phase 2: questions
The orchestrator picks about 20 suggestions from both files and asks the owner at least 5 questions for each.

## Phase 3: build waves
Build waves start from the answers.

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
