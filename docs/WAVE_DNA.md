# Clan DNA and Hashirama cells (owner, 2026-12-03): built with the next Sannin wave

## The owner's words (summary)
"In canon Kabuto uses all of Orochimaru's research and puts the DNA of lots of clans into himself to make his snake
Sage Mode great. I want the clan DNA concept: you can extract DNA from a body and try to get it into you; your body
has a chance to reject it, which gives you weakness for a long time. Also add Hashirama cells: very overpowered in
canon, but very risky if not managed carefully."
Also: **Jiraiya's late-arc villain is Pain** (canon), but **don't build Pain, the Rinnegan, etc. yet**. The arc
points to him, and he comes in a later wave.

## The owner's decisions
- **Getting DNA: both ways.**
  - Harvest it yourself from defeated or downed clan ninjas, with a sample kit (sneak + use) or as a chance drop.
    Higher-rank ninjas give purer samples.
  - Labs (Orochimaru's hideouts, ruins) hold rare samples, including extinct clans.
  - Samples spoil after some days unless kept in a sealed jar or a lab.
- **A successful implant gives the clan's FULL perks.** Kekkei genkai eyes still need a transplant (that system
  exists). Clan jutsu become learnable.
- **Rejection:**
  - **No hard limit** on how many clans you carry. Each extra implant is **progressively more dangerous**: the
    rejection chance rises with every clan you already carry and with sample impurity.
  - **Good medical ability makes it manageable:** medical skill (Tsunade's medical training, medical jutsu, a lab,
    Kabuto as an ally) lowers the chance a lot, so with high medical skill it's worth it.
  - **Rejection** means a strong weakness for several in-game days. Make the numbers config and TUNING rows.
- **Hashirama cells: canon-brutal, but possible for anyone.**
  - **Power:** Wood Release, massive vitality, healing and chakra.
  - **Survival:** most people who take them die or are consumed. The chance is best for Uzumaki and Senju or huge
    vitality, but **anyone can survive with a lower chance**. Canon precedent: Obito, an Uchiha, got a body rebuilt
    from Hashirama cells; Yamato survived the experiment as the only one of 60 test subjects.
  - **Risk:** the cells try to take over. Without enough chakra control and willpower (or a seal or limiter), wood
    grows from your body, slowing and hurting you; at worst you turn into a tree (death).
  - **Medical skill and the right preparation** (a lab, Orochimaru's or Kabuto's procedure, Tsunade's care) raise
    the survival chance.
  - **Sources:** very rare. Senju bodies (legends, ruins), Orochimaru's labs and his "experiment" offer.
- **Ties into:** Orochimaru's arc (Cell Studies, Hashirama implant), Kabuto as an ally (a better implant chance),
  Tsunade's medical training (medical skill), the clan system (`traits/`, clan perks), the downed and death rules.

## Refinements chosen by the owner (2026-12-03)
**Balancers** (all three):
1. **Drawbacks come along.** An implant gives the clan's full perks **and its canon weaknesses** (Uchiha strain,
   Kaguya illness, Hōzuki frailty…). Stacking clans stacks their curses.
2. **Genetic load.**
   - Each clan adds load. Above a threshold the body glitches: random stat flickers, chakra hiccups, and a chance
     that rejection flares up again.
   - Medical skill raises the threshold.
   - This keeps the "no hard limit" rule, but with growing pressure.
3. **Expression grows over days.** A new clan's perks start at 20% and rise to 100% over several in-game days as
   the body adapts.

**Extras:**
- **Hashirama cells:**
  - they regrow severed limbs (the gore system);
  - they feed the Sharingan: less strain, cheaper Izanagi (Danzō's trick);
  - **visible wood grain** creeps over the skin as the cells take over, held back by a **limiter seal** from
    Jiraiya or an Uzumaki.
- **Compatibility and world consequences:**
  - related clans accept each other more easily (Senju–Uzumaki cousins; Hyūga–Uchiha share an ancient root), while
    unrelated clans fight each other;
  - harvesting DNA is desecration: villages turn hostile if they catch you, and crew mates react;
  - carrying many clans raises hunter heat;
  - a black market buys and sells samples.
- **A gene lab block:** craftable. It stores samples without spoiling, purifies them, and runs the implant
  procedure with a medical minigame; Kabuto or Tsunade as helpers raise the odds.

**Changed by the owner (2026-12-10):** "if it's done good there should be no bad side effects". An implant whose
rejection odds were at most `dna.cleanChance` (25 %) goes in **clean**: the three balancers above don't apply to it
(full strength at once, no clan weaknesses, no load). A rough implant keeps them. Code: `DnaData.Implant.clean`,
`Genome.cleanChance`, `Genome.contribute`/`load`/`tick`.

**Not chosen:** DNA as the Edo Tensei ingredient, and the Jūgo DNA / Curse Mark / Sage Mode link. Keep Edo Tensei's
max-health cost as designed.

**Future (don't build):** Uchiha + Senju DNA or Hashirama cells → the Rinnegan path (with Pain, later). Leave room in
the data model.

## Design as built (wave DNA, v0.33.0 = NOIRM v0.15, protocol 46)
Package `com.noirm.dna`. Every number is a `dna.*` option in `config/noirm-common.toml` (rows in `TUNING.md`); clan
families, rivals and the Hashirama perks are data (`data/noirm/dna/lineages.json`, `/reload`).

**Samples** (`dna_sample`, one per stack, NBT: clan, purity, exposure):
- **Harvest:** sneak + use a **sample kit** on a *yielded* (downed) clan ninja. Purity by rank: D 0.35, C 0.5,
  B 0.65, A 0.8, S 0.95 (±0.05). Once per ninja. A clan ninja's death also drops one at `dna.dropChance` (5 %),
  purity ×0.6.
- **Spoiling:** an open sample spoils after `dna.spoilDays` (3) in-game days, losing up to half its purity on the way.
  A **sample jar** seals it (use the jar with the sample in the other hand); the **gene lab** stores it.
- **Lab and ruin samples:** the `dna_loot` loot modifier adds samples (and, very rarely, Hashirama cells) to dungeon,
  temple and ruin chests and to the hook tables `noirm:chests/hidden_lab` and `noirm:chests/senju_remains`
  (Orochimaru's hideouts and the Senju legends use them later).

**Implants** (use a sample: 3 s of hands-on work; better at the lab):
- **Rejection chance** = (`rejectionBase` 0.15 + `rejectionPerClan` 0.12 × clans you carry (born clan counts) +
  `impurityWeight` 0.5 × (1 − purity) + compatibility) × (1 − `medicalCut` 0.7 × medical skill/100) × lab 0.75 ×
  helper 0.8 × the minigame (0.6–1.25), clamped 2–98 %.
- **Compatibility** per clan already carried: same family (Senju–Uzumaki; Hyūga–Uchiha's ancient root; …) −0.10,
  sworn rivals (Senju–Uchiha) +0.15, unrelated +0.05.
- **Medical skill** (0–100) = pharmacology × 0.4 + medical jutsu (4 each + 1 per mastery level, up to 35) + the
  Medical Power perk × 15 (up to 15) + CTL/10 (up to 10).
- **Success:** the clan's full perks and its canon drawbacks. Drawbacks (any perk that hurts) count in full at once;
  the good perks start at 20 % **expression** and rise to 100 % over `expressionDays` (5) in-game days. At 100 % the
  blood remembers its clan jutsu (learned); from day one a scroll or teacher may teach them. No eyes: kekkei genkai
  eyes stay transplant-only. START_* perks, the hound and the Aburame hive don't come with an implant.
- **Rejection:** the sample is lost and the body fights itself for `rejectionDays` (3) in-game days: the *Rejection*
  effect (−15 % speed, −25 % attack) plus +30 % damage taken, −30 % jutsu power, −50 % chakra regen. Milk doesn't cure it.

**Genetic load:** 1 per implanted clan (+0.5 if it went in impure, below 0.5). Threshold `loadThreshold` 2 + 3 ×
medical skill/100. Above it, every minute a chance of `glitchChance` 0.15 × the excess: a **stat flicker** (one of your
implanted clans' perks turns against you for 30 s), a **chakra hiccup** (a quarter of your chakra gone, a stagger), or
a **rejection flare** (rejection for a quarter day).

**Hashirama cells** (`hashirama_cells`, implanted like a sample):
- **Survival** = `hashiramaBaseSurvival` 0.08 + Senju blood 0.5 / Uzumaki 0.4 (born or implanted, the best counts) +
  vitality 0.35 × VIT/(VIT+150) + medical 0.25 × skill/100 + lab 0.08 + helper 0.07 ± the minigame (±0.1), capped 95 %.
  Failing kills you (half the time you become a tree where you stood). The downed system doesn't catch it.
- **Gains:** Wood Release (the nature and its starting jutsu), +30 health, +1 health/s, chakra ×10, +100 % chakra
  regen, +100 stamina, −40 % Mangekyō strain, Izanagi's rewrite costs half; severed limbs regrow (one per 20 s).
- **Takeover** (0–100, starts at 10): grows `takeoverRate` 1.5 a minute × (1 − hold), hold = average of CTL and WIL
  / `takeoverHold` 80. At hold ≥ 1 or under a **limiter seal** it recedes. 25: wood grain on the arm; 50: slowed and
  hurt now and then, wood sprouts; 75: worse; 100: you turn into a tree (death). The **wood grain** skin layer creeps
  with it (arm → chest → body → all), seen by everyone.
- **Limiter seal:** craftable, but only a sealer can apply it: Uzumaki blood or Sealing Power ≥ 0.5 (on yourself or
  another player), or an Uzumaki crew mate applies it to you. Holds for `limiterDays` (7) in-game days.

**World:** harvesting is **desecration**: a village resident who sees it raises the alarm, and the village stays
hostile to you for a day (resident ninjas attack on sight, merchants won't trade). Crew mates nearby lose 8 respect
(their personality scales it). **Heat:** +`heatPerClan` 4 per implanted clan, +10 for the cells. **Black market:** a
masked dealer turns up at night now and then (`blackMarketChance`), sells samples (and rarely cells) and buys yours.

**Gene lab** (craftable block): right-click with a sample stores it (6 slots; nothing spoils; purity +0.1 a day up to
0.95); empty hand takes the last one back; sneak + empty hand lists them; sneak + use with a sample (or cells) starts
the **procedure**: three beats, a needle sweeps a bar in the action bar, right-click the lab while it's in the green
(wider with medical skill). A medic crew mate within 8 blocks helps (Tsunade and Kabuto join later as helpers).

**Future room:** `DnaData.lineages()` lists every blood you carry (born, implanted, `hashirama`);
`DnaData.rinneganPath()` (Uchiha + Senju blood or cells) is the hook for the Rinnegan wave. Not built.

**Not built (on purpose):** living limb loss (only cells regrow limbs, and today limbs are only lost by the dying),
Orochimaru's labs and Senju remains (their loot tables exist), Kabuto/Tsunade helpers (a hook), DNA from players.
