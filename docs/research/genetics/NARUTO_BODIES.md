# Naruto-era bodies: genetics, grafts, transplants and body horror (research R2)

Research for the genetics wave (`docs/WAVE_GENETICS.md`). Part R2: **Naruto-era body science**. The Boruto era
(Kāma, Kawaki, Amado, Kara, Shinjutsu, God Trees) is R1's (`BORUTO_SCIENCE.md`); Mitsuki, Log and Shin Uchiha
are covered here. **No game code was written.** The build suggestions are in `suggestions_naruto.json`.

**Don't repeat, link:** Orochimaru's life, motives, curse-seal programme and lab atlas are in
`docs/masters/orochimaru_research.md`; what we built is in `docs/masters/orochimaru.md` and `docs/WAVE_DNA.md`
("Design as built"); clan canon with page-level citations is in `docs/clans/<clan>.md` (Jūgo, Kaguya, Uchiha,
Hyūga, Senju, Uzumaki, Hoshigaki, Shimura, Iburi…). This document adds the **bodies**: what each one looks like,
how it changes, the crazy details, and how each could plug into NOIRM.

## How to read this

**Source tiers** (as in `docs/clans/clans_research.md`): **[M]** manga · **[DB]** official databook · **[A]**
anime (filler or anime-only scene) · **[N]** novel · **[F]** film · **[G]** game · **[B]** Boruto manga ·
**[BA]** Boruto anime. A citation like `ch. 481` is a Naruto manga chapter; `ep. 353` a Naruto Shippūden
episode; `B-ep. 39` a Boruto episode; `G-ch.` *Naruto Gaiden: The Seventh Hokage and the Scarlet Spring*
(chapters 700+1 … 700+10).

**Confidence marks:** no mark = two or more sources agree; **`[verify]`** = one secondary source, or the chapter
number comes from counting a volume list (could be off by one); **`[unsure]`** = sources disagree, both versions
given.

**How the chapter numbers were found.** Narutopedia (naruto.fandom.com) refused every automated read (HTTP 402)
during this session, and Comic Vine, Sportskeeda and Giant Bomb refused too (403). So the numbers come from:
the English Wikipedia chapter lists (Part I; Part II vols 28–48 and 49–72, absolute numbers counted from each
volume's list: vol 49 = ch. 454-463 … vol 72 = ch. 691-700), the Wikipedia episode lists (Shippūden seasons 5, 6,
13, 18–21) and character pages, chapter-summary pages on daddyjim.com, web-search aggregates (fan wikis, CBR,
GameRant, Sportskeeda, TV Tropes, Anime News Network reviews), and the page-cited facts already in
`docs/clans/*.md`. Every claim says where it stands. **A build wave should re-check `[verify]` items against
the volumes** before using a number in player-facing text.

**Colours.** The hex values are **our estimates** from the anime's colour palette and official colour pages,
chosen to read well in Minecraft's lighting. They are a starting palette, not measured values. Where the manga
is black-and-white only, the anime colour is given and marked so.

**Reference links** are wiki or official pages to *look at* only. Never copy art, never commit images
(`refs/` stays local, skill `noirm-reference-reading`).

**Gore level.** Every visual spec below is written for NOIRM's current gore (`com.noirm.gore`: decals, severed
limbs, blood particles toggled by `GoreSettings`). Body horror is shown as **shape and colour** (an extra face, a
grown limb, stitched seams, a cylinder in the chest), never as extra blood.

## 0. What NOIRM already has (so we build on it)

| System | Package / doc | What the new material can hang on |
|---|---|---|
| DNA samples, implants, genetic load, rejection, gene lab, black market | `com.noirm.dna`, `WAVE_DNA.md` | Every "absorb someone's DNA" idea (Kabuto, Chimera, Shin) is a sample + implant with a new rule. Genetic load is the natural cost meter. |
| Hashirama cells (survival roll, takeover 0–100, wood-grain skin layer, limiter seal) | `HashiramaCells`, `CellsLayer` | Danzō's arm, Obito's half body, Madara's face, Yamato's 60 children, White Zetsu all extend this. `DnaData.rinneganPath()` is the unused Rinnegan hook. |
| Curse Mark (stages, takeover, Heaven/Earth variants, sealing) | `orochimaru/CurseMark`, `CurseMarkLayer` | The Level-2 atlas (§5) gives each form its canon look; Jūgo's enzyme (§1.4) is its source. |
| Cell Studies, Kabuto as assistant, Edo Tensei, mind fight, hideouts, Sound Four guards | `orochimaru/*` | Kabuto's evolution (§2), human puppets (§4.3), Pain bodies (§4.5), Sound Five bosses (§5). |
| Sharingan, Mangekyō, Mangekyō transplant, eye items, eye surgery | `dojutsu/*`, `medical/EyeSurgery` | Transplant strain (§6), eye storage, Danzō's arm (§3.2), Shin (§1.3). |
| Gore: severed limbs, decals | `com.noirm.gore` | Kakuzu's stitches (§4.1), Hidan (§4.2), limb regrowth. |
| Downed system, carry | `com.noirm.downed` | Harvesting hearts/eyes from a downed enemy (Kakuzu, eye theft). |
| Summons (toads, snakes), beasts, Shukaku | `summon`, `biju`, `client/beast` | Doki (§5.5), Gedō Mazō (§3.7), Three-Tails control (§8). |
| Bloodlines, Lineage API, awakening | `com.noirm.clan`, `CLANS.md` | Kekkei tōta/mōra (§7), Indra/Asura (§7.4). |
| Aburame colonies | `com.noirm.aburame` | Torune's nano-insects (§9.1). |

## 1. Orochimaru, deeper

The life, motives and the whole curse-seal programme are in `docs/masters/orochimaru_research.md` (§21–29).
Here: the bodies he **made**.

### 1.1 Mitsuki: an artificial human

**What canon says.**
- Mitsuki is an **artificial human** grown by Orochimaru from his own genetic material and raised in a
  container ("test tube") in Otogakure; Orochimaru calls him a son and sent him to Konoha. [B]/[BA]; the
  Wikipedia Orochimaru article (ref. 30) says Orochimaru made **two** artificial humans from his DNA, the
  youngest being Mitsuki. Mitsuki is not a clone in the strict sense: he is a designed person, the "son"
  half of an experiment in whether a creation can choose its own "sun" (B-ep. 72–73 "Mitsuki's Will" / "The
  Other Side of the Moon") `[BA]`.
- **Body by design:** Soft Physique Modification as a birth trait (stretching, bending limbs; the arm becomes a
  snake-like whip or a "snake hand" that strikes from far away), fast closing of small wounds, claws from
  hardened nails, infrared-like sensing `[verify]` (daddyjim, secondary).
- **Sage Transformation:** a Sage Transformation inherited from **Jūgo's clan** traits (the curse-mark lineage),
  plus later a full snake Sage Mode. In the anime it shows as **a single horn at the brow** and a **cyan chakra
  shroud with ethereal snakes** around him `[BA]` `[verify]`. He hid it until the Chūnin Exams arc.
- **The six tests:** his "brother" Log tells him the whole "follow your sun" exercise was a **test he had gone
  through six times**, and this was the first time he refused to take a side (B-ep. 39 "The Path Lit by the
  Full Moon", the *Naruto Gaiden: Chapter 0* adaptation) `[BA]`.

**Crazy canon.** A boy grown in a jar; his memory has been wiped and re-run **six times** as an experiment;
a second, older copy of him exists; his parent is also his genetic original; his arm turns into a snake that
bites from ten metres away.

**Visual spec.**
| Part | Spec |
|---|---|
| Base | Pale skin `#EDE9E4`, white-blue hair `#C9DDE6`, golden eyes `#E2B636` with slit pupils `#1B1B1B`, purple eye liner `#7A4C8C` in the Sage form `[verify]`. |
| Snake arm | The forearm stretches to 4–8 blocks as a pale cable `#EDE9E4`, the hand stays a hand or opens into a snake head (white, yellow eyes). |
| Sage Transformation | One horn `#EDE6DA` (1 px × 3 px on the skin, centre of the brow), cyan shroud `#5FD3E8` at 40 % alpha, 2–3 translucent snakes orbiting at shoulder height. |
| Animation | Frame 0: eyes flash gold; 0.2 s: horn grows 0→3 px; 0.4 s: shroud fades in from the feet up; snakes spiral in over 1 s. |
| Sound | A soft hiss + low hum: vanilla `entity.silverfish.ambient` pitched down, `block.beacon.ambient` low. |
| Refs | https://naruto.fandom.com/wiki/Mitsuki · https://www.cbr.com/mitsuki-origins-boruto-explained/ |

**NOIRM fit.** An **artificial human** is a new kind of companion: grown in the gene lab from samples (DNA
wave), with traits picked from what's inside (Orochimaru + Jūgo = snake arms + Sage Transformation). It joins
the crew system (`com.noirm.ally`) as a crew mate with a "sun" (the player or another NPC it chooses). A
"memory reset" option at the lab (darkly funny: you can re-run the child) ties to the crew's loyalty. See
suggestion `artificial_human`.

### 1.2 Log and the clone room

**What canon says.**
- **Log** is an older artificial human from the same programme, Mitsuki's "brother"; under his mask he looks
  like an older Mitsuki. He calls them both "artificial humans" and an extension of Orochimaru's arrogance
  (B-ep. 39) `[BA]`. In the manga *Gaiden* the elder product is not named Log; **Log is anime-named** `[verify]`
  (one fan wiki lists a different brother name, "Natsu"; treat names as anime-only).
- **The clone room:** in B-ep. 73, Boruto and Sarada sneak into Orochimaru's lab and find **two other Mitsuki
  bodies at different stages of growth** `[BA]` (ANN review of ep. 73). This is the "tanks" image: bodies
  suspended in liquid containers.

**Crazy canon.** A lab shelf of half-grown children who are all the same boy at different ages.

**Visual spec.** Glass vats 1×1×2 blocks, liquid `#7FD1B9` at 60 % alpha with slow rising bubbles, a pale body
silhouette inside (scaled player model, no face detail, the youngest curled up at 0.5 scale). A brass ring at
top and bottom `#8C6B3A`, cables `#2F2F2F` into the floor. Sound: bubbling (`block.bubble_column.upwards_ambient`),
a heart monitor tick every 2 s (note block "hat", pitch 1.6). Ref: https://www.animenewsnetwork.com/review/boruto-naruto-next-generations/episode-73/.136775

**NOIRM fit.** The vat is the **growing stage** of the artificial human (§1.1): a multi-block "clone vat"
next to the gene lab, showing the body grow over in-game days. Orochimaru's hideouts (`orochimaru/Hideouts`)
can carry a vat room as decoration and a loot/event room (break the vat: a half-grown clone falls out and
follows you, or dies).

### 1.3 Shin Uchiha and the Shin clones

**What canon says.**
- Shin is **not an Uchiha by blood**: a former Orochimaru subject with a body that **accepts any transplant
  without rejection**. Orochimaru gave him Sharingan collected by Danzō; Shin's **right arm** was harvested and
  became the base of **Danzō's Sharingan arm** (§3.2) (*Naruto Gaiden*, G-ch. 700+6 to 700+9 `[verify]`;
  B-ep. 20–23 `[BA]`; ANN ep. 22 review).
- **Sharingan all over the body**: dozens implanted across skull, shoulders, forearms and palms, kept
  permanently open. The manga is inconsistent about the count (from 2–3 to about 10 on the left arm by panel)
  `[unsure]`. His right eye's lids are stitched open.
- **Organ transplant:** Sakura wounds him; he **opens his own abdomen, pulls organs from one of his clones and
  puts them into himself while talking**, closing the cut with staples, no rejection (Gaiden; B-ep. 22) `[M]`.
  The jutsu has no official name in the sources we could read `[verify]`.
- **The clones** were grown from his cells (teeth and nerve tissue `[verify]`); they call him "Father", serve as
  **spare-part stock**, and in the end turn on him and kill him because he had become "inferior" (Gaiden).
  Orochimaru later takes in the young clones (Gaiden epilogue; B-ep. 23) `[M]`/`[BA]`.

**Crazy canon.** A man covered in red eyes who uses his "sons" as organ boxes, operates on himself mid-fight,
and is murdered by his own clones for being the defective original.

**Visual spec.**
| Part | Spec |
|---|---|
| Body | Pale skin `#E7DCCB`, no teeth, scar temple→nose `#B98C80`, long dark hair `#2C2A33`. |
| Eyes | 10–30 Sharingan (5 × 5 px each at skin scale): red `#C4161C`, three black tomoe `#111111`, a thin black ring; spread over head, shoulders, both forearms, palms; they **blink at random** (1-frame lid close), and all turn toward the target together. |
| Stitched eye | Right eye with 3 black stitches `#1A1A1A` above and below, sclera reddened `#9B3B3B`. |
| Self-surgery | 3 s animation: hand slides across belly (a dark line decal), pulls a red cube (organ, `#8E2A2A`) from a clone's body, presses it in, 4 staples `#B8B8B8` appear. |
| Clones | Small (0.6–0.8 scale) bald versions, same eye scatter but fewer eyes. |
| Sound | Eye-open "shink" (vanilla `item.trident.return` pitched up) when all eyes look; wet surgery = `entity.slime.squish_small`. |
| Refs | https://www.animenewsnetwork.com/review/boruto-naruto-next-generations/episode-22/.120745 · https://tvtropes.org/pmwiki/pmwiki.php/Manga/NarutoGaiden |

**NOIRM fit.** Shin is the canon proof of **"no-rejection" bodies**: a perk that sets the DNA rejection chance
near 0 and makes transplanted eyes not drain (a rare boss trait, or the result of a dangerous experiment).
His clones are a **living organ bank**: kill-free organ "spares" that heal you. A Shin-style boss in an
Orochimaru hideout drops Sharingan (eye items). Suggestion `shin_organ_bank`.

### 1.4 The curse-mark enzyme (from Jūgo)

**What canon says.**
- Jūgo's clan absorbs natural energy **constantly**; their bodies secrete a fluid/enzyme that allows drastic
  physical change. Orochimaru extracted this enzyme and **combined it with senjutsu chakra** to make the cursed
  seals; all seal bearers carry a copy of Jūgo's tissue (`docs/clans/jugo.md`: ch. 579 p17; White Snake Sage
  page). Jūgo calls seal bearers his "copies" because their bodies proved compatible with his DNA.
- **Flesh transfusion:** Jūgo can give **his own flesh** to heal a seal bearer, and shrinks to a younger,
  smaller body until he eats/rests (ch. 413–414 `[verify]`). Later he gives Sasuke a piece of **Kabuto's
  mutated snake flesh** (with Orochimaru's chakra in it) which Sasuke uses with Anko's seal to **revive
  Orochimaru** (ch. 593 "Orochimaru's Return", counted `[verify]`; Wikipedia Orochimaru article ref. 29).
- **Seal = copy of consciousness:** the cursed seals hold a fragment of Orochimaru's chakra/consciousness;
  that is how Itachi pulls Orochimaru out of Sasuke's seal as the Eight-Branch snake (ch. 390–393) and how
  Orochimaru returns through Anko's seal (ch. 593) `[M]`.

**Crazy canon.** The curse mark is literally **a piece of another man's body** grown inside you; a seal bearer
can be healed by having someone else's **flesh** pushed into their wounds; a dead man is resurrected from a
tattoo.

**Visual spec.** Jūgo's flesh transfer: his arm softens into dark grey putty `#4A4545` that flows over the
wound in 1.5 s while Jūgo visibly shrinks (scale 1.0 → 0.8). Seal base marks: black `#0E0B0B`; three tomoe
(Heaven, Sasuke/Anko) or the "Earth" sigil (Kimimaro, Sound Four) `[verify for each]`.

**NOIRM fit.** NOIRM's Curse Mark already exists. The enzyme is the missing **origin item**: a "Jūgo enzyme"
vial from Orochimaru's lab or the black market, required by the gene lab to make a curse seal (a third way to
get one besides Orochimaru's bite). A **flesh-transfer** heal for crew mates who carry the mark. Edo Tensei
already exists; "revival from a seal" is a late Orochimaru-arc event.

### 1.5 Ryūchi Cave: Orochimaru's failed Sage training

**What canon says.**
- Studying Jūgo led Orochimaru to **Ryūchi Cave**, home of the **White Snake Sage** (Hakuja Sennin; first shown
  ch. 579; ep. 334) `[M]`. He trained but **never reached Sage Mode**, because his (host) body could not bear
  the natural energy; he made the **cursed seals** as a substitute (ch. 579 `[verify page]`).
- The Sage passes senjutsu **through her fangs**; a trainee whose body cannot bear it **turns into a snake and is
  swallowed** `[verify]` (daddyjim, secondary). **Kabuto succeeded** (ch. 579) `[M]`.
- **Her look:** an albino rat snake "swollen past human scale", yellow rings along the coils, **flesh fused to
  the rock** after ages in the cave, a twin-pointed turban with a red sphere, an orange headpiece, a green orb
  pendant on a chain, a long cigarette holder `[verify]`. In the Boruto anime she appears as an old woman
  through genjutsu `[BA]`.

**Crazy canon.** Failing Sage training here means being **turned to stone** (toads) or **turned into a snake and
eaten** (snakes): the sage-training failure is a body transformation.

**Visual spec.** Cave of white stone `#E9E4D8`, the Sage's body coils (2-block-thick segments, white `#F2EFE7` with
yellow rings `#E6C229` every 3 blocks), half sunk into rock; turban red sphere `#C0392B`, green pendant `#3E9E5C`.
A failed trainee: skin goes white → scales decal over 10 s → body becomes a 1-block-thick snake. Sound: low
hiss + cave drip. Refs: https://daddyjim.com/naruto/character/White-Snake-Sage · https://wiki.sportskeeda.com/naruto/ryuchi-cave-in-naruto

**NOIRM fit.** `com.noirm.senjutsu` already has Sage training (Mount Myōboku-style, toads). Ryūchi Cave is the
**snake** path: a second sage trial whose failure is "become a snake" (a timed debuff: you are a snake mob
for a while, or the run fails). Orochimaru's arc (chapter list in `masters/orochimaru.md`) can send the player
there; success gives the Kabuto-style Snake Sage Mode (§2.3).

### 1.6 Guren and Yukimaru (anime-only)

**What canon says.** All `[A]`, Shippūden "Three-Tails" arc, eps. 89–112 (Wikipedia season 5):
- **Guren**: leader of Orochimaru's subjects, **Crystal Release** (crystallises matter "on a molecular level",
  ep. 97). She makes the other subjects fight to the death (ep. 90) and crystallises survivors (ep. 91).
- **Yukimaru**: an orphan who can **partly control the Three-Tails**. Kabuto feeds him **pills** and puts a
  **chakra-amplifying helmet** on him to draw the beast out (ep. 92); Guren raises Crystal Pillars to harness his
  chakra (ep. 98); he summons and binds the Three-Tails (ep. 99); "Rinji" (Kabuto in disguise) makes him eat
  more pills (ep. 110). Guren seals herself and "Rinji" in a crystal that sinks in the lake (ep. 111).
- A crystallised **camellia** "that will never die as long as Guren lives" (ep. 94).

**Crazy canon.** A child doped with pills and a helmet to remote-control a tailed beast; a woman who turns people
into crystal statues and later herself.

**Visual spec.** Crystal Release: pink-violet crystal `#D59AD8` with white edges `#FFFFFF`, hexagonal prisms; a
person crystallising: feet → head over 2 s, the model tinted `#D59AD8` then replaced by a crystal block shape.
Yukimaru's helmet: a metal cap `#8A8F96` with a blue gem `#3FA7E0`; chakra lines from helmet to the beast in
pale blue `#9AD8F2`. Refs: https://en.wikipedia.org/wiki/Naruto:_Shippuden_season_5

**NOIRM fit.** A **"beast controller" experiment**: a pill + helmet item that lets a non-jinchūriki command a
tailed beast for a short time at a terrible cost (chakra burn, madness), built on `com.noirm.biju`. Crystal
Release is a kekkei genkai the clan system can carry (`bloodlines`), not genetics work itself.

### 1.7 Boruto-era Orochimaru and his lab

**What canon says.** After the war Orochimaru lives under watch, raises Mitsuki, and still runs a lab with clone
vats (B-ep. 73) `[BA]`; he took in the Shin clones (Gaiden) `[M]`; he points Boruto and Sarada to Ryūchi Cave and
the White Snake Sage (Boruto anime, Mitsuki's Will arc) `[BA]`. Kabuto runs his childhood orphanage (Wikipedia
list of characters) `[M epilogue]`. The Boruto-era lab design itself (Amado's Kara labs) belongs to R1.

**NOIRM fit.** A **late-game Orochimaru**: "the reformed scientist" who sells legitimate services (clone growing,
DNA purification) to a successor-tier pupil. Hooks into the existing bond tiers (`masters/orochimaru.md` §2.3).

## 2. Kabuto Yakushi: the man who became a snake (and then a dragon)

### 2.1 Taking in Orochimaru

**What canon says.**
- After Sasuke absorbs Orochimaru and Itachi seals the white snake, Kabuto **takes in Orochimaru's remains**
  (the white snake's flesh) and grafts them onto his **left arm** (ch. 357–358, Wikipedia list of characters;
  Kabuto's arm reveal around ch. 365–366 `[verify]`). Orochimaru's chakra fights him; it spreads.
- By the war Kabuto is **covered in pale scales**, his eyes are **yellow and slit**, ringed by **purple
  markings**, and a **pale snake winds round his waist like a tail**; Sasuke mistakes him for Orochimaru
  (daddyjim; ch. 489–490 `[verify]`). In the war arc he wears a **hooded cloak** (ch. 520 "Secrets of the
  Edotensei", counted) `[M]`.

### 2.2 The DNA he took in, and what each gave

The Wikipedia character list says Kabuto modified his body with DNA from the **Sound Five, Jūgo, Suigetsu and
Karin**, revealed during the Itachi–Sasuke fight (ch. 585, counted). A forum citation of a databook lists only
**Orochimaru, Kimimaro and the Sound Four** `[unsure: databook vs later chapters]`. Both lists:

| Donor | What Kabuto gets | Where shown | Tier |
|---|---|---|---|
| Orochimaru | Snake body, shedding (Orochimaru-style body renewal), snake summons, the white snake form, Edo Tensei knowledge | ch. 357+, 520 | [M] |
| Jūgo | Passive **natural energy absorption** (why Sage Mode works for him) and Sage-Transformation body parts | ch. 579–585 `[verify]` | [M] |
| Kimimaro | **Shikotsumyaku**: bone spikes from the body | ch. 585 `[verify]` | [M] |
| Kidōmaru | Spider silk / **Spider Sticky Gold** binding | ch. 585 `[verify]` | [M] |
| Sakon/Ukon | **Bodies merging**: a second body/heads splitting out of his | ch. 585 `[verify]` | [M] |
| Tayuya | Sound genjutsu (the "Demon Flute" style) `[verify]` | ch. 585 `[verify]` | [M] |
| Jirōbō | **Chakra absorption** by touch / Earth dome | ch. 585 `[verify]` | [M] |
| Suigetsu | **Hydrification** (liquefying the body) | ch. 581–585 `[verify]` | [M]/[unsure] |
| Karin | **Healing** (Uzumaki life force, bite-style healing) | ch. 585 `[verify]` | [M]/[unsure] |

### 2.3 Snake Sage Mode ("Dragon" Sage Mode) and the end

**What canon says.**
- Trained under the White Snake Sage at Ryūchi Cave (ch. 579) `[M]`. In Sage Mode Kabuto grows **four horns**
  (two big ones back from the brow, two smaller ones) `[verify count]`, the **purple pigment around his eyes
  darkens and runs down to his shoulder blades**, and a **brille** (a clear snake eye-scale) covers his eyes;
  he says he has gone from snake to **"dragon"** `[M]` (fan wiki descriptions agree).
- **White Rage Technique** (blinding light + vibration, built from the Sound Four's sound waves/Tayuya + Jūgo's
  energy) `[verify]`; Sage Art: Inorganic Animation (moving the cave's stone).
- **Izanami:** Itachi traps Kabuto in an endless loop that ends only when Kabuto accepts who he is; Itachi uses
  it to make Kabuto release the Edo Tensei (ch. 586 "The Izanami Activated", counted `[verify ±1]`; ch. 589–590)
  `[M]`. Izanami costs the caster an eye (`docs/clans/uchiha.md`: ch. 581, 586–587).
- **After:** Kabuto ends the war in a coma-like loop, is released, and later runs the orphanage where he grew up
  (Boruto) `[M]`/`[B]`.

**Crazy canon.** A doctor who **puts other people's DNA into himself one sample at a time** until he can do
everything they did; he grows a snake's eye-scale and horns and calls himself a dragon; he is beaten by being
trapped in a time loop until he accepts his own name.

**Visual spec.**
| Stage | Spec |
|---|---|
| Stage 1 (arm) | Left forearm scaled: pale `#ECE8DD` with grey scale outlines `#B9B3A6` (2 px diamond pattern), nails black. |
| Stage 2 (body) | Scales spread to neck and half the face; eyes yellow `#E6C229` with black slit; purple ring `#6B3A87` 2 px around each eye; a white snake `#F2EFE7` (1 block long, 0.25 thick) coils round the waist and its head rests on the hip (idle: tongue flick every 4 s). Hooded cloak `#D9D4C7`. |
| Sage Mode | Four horns `#F0EDE6` (two 6 px back from the temples, two 3 px above them), purple pigment `#4E2764` from eyes down the cheeks and neck to the shoulder blades, brille = eyes rendered with a white glossy overlay at 40 %; a snake tail 3 blocks long from the cloak's back `[verify]`. |
| Transformation frames | 0.0 s eyes close; 0.3 s the purple pigment draws down (texture wipe top→bottom over 0.5 s); 0.8 s horns push out (2 frames each); 1.2 s brille glints (white flash on eyes). |
| Sound | Scale rustle (`block.sand.step` soft), horns "crack" (`block.bone_block.break`), hiss. |
| Refs | https://daddyjim.com/naruto/character/Kabuto-Yakushi · https://sportskeeda.com/anime/naruto-why-kabuto-able-use-sage-mode-explained |

**NOIRM fit.** Kabuto is the canon template for a **DNA stacker**: each implanted sample gives *one* signature
ability (not a whole clan), at a growing genetic load, and the body visibly turns more snake-like with every
graft. The existing DNA wave (samples, genetic load, rejection) is the engine; this adds a "Kabuto path" where
implants unlock **one technique each** and a **snake-ification meter** (scales → horns → tail). Ends in a Snake
Sage Mode if the player passes Ryūchi Cave (§1.5). Kabuto as an NPC/boss already exists (`orochimaru/Kabuto`);
his late form is a boss stage. Suggestion `kabuto_dna_stacking`.

## 3. Hashirama-cell creations

NOIRM already has Hashirama cells (survival roll, takeover, wood grain). Canon shows **six different outcomes**
of the same cells: a survivor (Yamato), a graft (Danzō), a half-body (Obito), a face (Madara), an army (White
Zetsu), and a husk (Gedō Mazō).

### 3.1 Yamato and the sixty children

**What canon says.** Orochimaru injected **sixty** abducted children with Hashirama's cells to recreate Wood
Release; **one survived** (Yamato) and Orochimaru believed all had died; Yamato says so to Orochimaru's face in the
Tenchi Bridge arc (vol. 33, ch. 290–299; Wikipedia Orochimaru article cites vol. 14, ch. 121 for the
abductions) `[M]`. The anime's Kakashi Anbu arc shows the boy (code name **Kinoe**) in the lab and Root (eps.
349–361; ep. 351 "Hashirama's Cells"; eps. 352–354 with the Iburi clan) `[A]`. Kabuto later **captures Yamato
and uses his cells to make the White Zetsu army stronger** (ch. 513, counted; ch. 545 "The Immortal Corps") `[M]`.

**Crazy canon.** Fifty-nine dead children in tubes; the survivor is later plugged into a machine as a living
**battery for an army of plant clones**.

**Visual spec.** Yamato plugged in (Kabuto's lab, war arc): his torso and arms sunk into a wall of pale wood
`#D8C6A3`, roots `#8B6A43` spreading from him across the floor; the Zetsu "pods" grow from the roots. Sound: creaking
wood (`block.wood.place` low), slow heartbeat.

**NOIRM fit.** A **"60 children" hideout room** (a lab room with 60 small vats, one empty and broken) as
environmental storytelling in Orochimaru's hideouts; Yamato-as-battery as a war-arc event (free him to stop an
endless Zetsu spawner). The existing `hashiramaBaseSurvival` 0.08 is about canon's 1/60 ≈ 0.017 for a child with no
help; worth knowing for tuning.

### 3.2 Danzō's arm

**What canon says.**
- Danzō's **right arm** is **Shin's harvested arm** (§1.3), studded with **ten Sharingan**, plus Hashirama's
  cells to keep them powered; Orochimaru did the surgery `[M]` (Gaiden + ch. 479). The arm is wrapped in
  **bandages** and locked with **three gold braces** (clamps) that act as a seal, hidden under his robe `[M]`.
- **Hashirama's face** sits on his **right shoulder/upper chest** where the cells were seeded: a pale, raised
  copy of the First Hokage's face `[M]` (ch. 477 `[verify]`).
- **Izanagi** ten times: each eye buys about one minute of reality-rewriting and then **closes for good**;
  Danzō has ten minutes in total (ch. 479 "The Izanagi" p5; `docs/clans/shimura.md`) `[M]`.
- **Shisui's eye** in his right socket (Kotoamatsukami); Hashirama's cells let it recharge faster `[verify]`
  (ch. 479–481) `[M]`.
- **Going wild:** when Danzō's chakra runs too low he can no longer suppress the First's cells; **wood bursts from
  the arm** as a tree, and he **cuts off his own arm** (ch. 480) `[M]`.
- **Death:** Reverse Four Symbols Sealing (draws everything in reach into his corpse) fails to take Sasuke and
  Tobi with him (ch. 481 "The Death of Danzō") `[M]`. His Root agents' **tongue seals** vanish at his death (§9.2).
- Anime: ep. 209 "Danzō's Right Arm"; eps. 211–214 (Danzō vs Sasuke) `[A]`.

**Crazy canon.** Ten red eyes on one arm, **another man's face growing out of your shoulder**, ten one-minute
lives, and an arm that turns into a tree when you get tired.

**Visual spec.**
| Part | Spec |
|---|---|
| Closed arm | Bandage `#D8CFC0` with darker wrap lines `#B4A895`, three gold braces `#C9A23A` (shoulder, mid-upper arm, forearm), each 1 px tall with a dark seal line `#3A2A10`. |
| Open arm | Bandages fall (1 s unroll animation); skin pale `#E8DCC8` with a faint wood grain (reuse `CellsLayer` grain at 30 %); **10 Sharingan** (3×3 px each at skin scale): 4 on the upper arm, 4 on the forearm, 2 near the elbow; red `#C4161C`, tomoe black. |
| Face | A pale `#EFE6D4` relief of Hashirama's face (long hair lines, closed eyes) on the right shoulder/upper chest, 6×7 px on a player skin; slightly raised (a 1 px outer layer). |
| Izanagi use | One eye's lid closes (grey `#8A8580`) and stays closed. The 10 eyes are a visible life counter. |
| Going wild | Wood spikes `#8B6A43` push out of the arm over 3 s, leaves `#6B8E3A` sprout, then a short trunk; the arm is dropped (reuse `SeveredLimbRenderer`). |
| Sound | Eye-close "tick" (`block.wooden_button.click_off`), wood creaks (`block.wood.break` low), braces snapping (`block.chain.break`). |
| Refs | https://daddyjim.com/naruto/character/Danzo-Shimura · https://naruto.fandom.com/wiki/Danzō_Shimura |

**NOIRM fit.** Almost everything exists: Sharingan eye items, Izanagi in the Mangekyō system, Hashirama cells
with takeover, severed limbs. The arm is a **graft** that combines them: a "Sharingan arm" made at the gene lab
from N eye items + Hashirama cells + a donor arm (from a no-rejection body, or a dangerous normal one). Each eye =
one Izanagi charge. Takeover from the cells drives "going wild". Suggestion `danzo_arm`.

### 3.3 Obito's half body

**What canon says.** Crushed under a boulder at Kannabi Bridge (Kakashi Gaiden, ch. 239–244; Obito gives his left
eye to Kakashi, ch. 243 `[M]`), Obito is rebuilt by Madara: the **whole right side** of his body is replaced with
**Hashirama-cell / White Zetsu material** (ch. 601–603 "Obito and Madara", "Alive", "Rehab", counted `[M]`). He says
"only half my body is artificial", tears off the artificial right arm by throwing himself at the wall (ch. 603),
and the **spiral Zetsu (Guruguru)** wraps him like a living suit (ch. 603; the nickname ch. 666, Wikipedia
Obito ref. 4) `[M]`. His right face has **deep ridged scars**. The cells let him **summon wood** and tap the Gedō
Mazō (ch. 604) `[M]`. Unmasked ch. 598–599 `[M]`.

**Crazy canon.** Half a person is a plant; the "mask" Tobi of Part II was partly **a living Zetsu worn as armour**.

**Visual spec.** Right half of the skin texture white `#EDEBE5` with ridged, wavy scar lines `#BFB9AE` (1 px, like
tree rings), the boundary down the face's middle jagged. Guruguru suit: black-and-orange spiral mask `#E07B2A` with
one eye hole (right), a black body suit `#1C1C1C` with a white spiral on the chest, opening at the front like a
pod. Refs: https://daddyjim.com/naruto/manga-chapter/Rehabilitation (daddyjim.com) · https://en.wikipedia.org/wiki/Obito_Uchiha

**NOIRM fit.** A **"rebuilt" downed outcome**: if a player is downed with a crushed/severed side and has
Hashirama cells (or a Zetsu graft), they can come back with a white half body (cosmetic + perks: wood summoning,
no lost limbs on that side). Uses `downed`, `gore`, `HashiramaCells`. Folded into suggestion `danzo_arm`'s
question on donor grafts and `white_zetsu_army`.

### 3.4 Madara: Hashirama's face in his chest, and the Rinnegan

**What canon says.**
- Madara **took Hashirama's flesh** after their last fight (the Valley of the End) and grafted it into himself.
  Decades later, near the end of his life, the Senju (Asura) + Uchiha (Indra) mix **awakened the Rinnegan** and
  restored a blinded eye (ch. 560 Wikipedia; ch. 606; ch. 671 pp6–7; `docs/clans/uchiha.md`) `[M]`.
- In the Kage fight his armour is torn and the Kage see **Hashirama's face on his chest** (left pectoral), "formed
  from the DNA of the First Hokage"; he uses Wood Release (Deep Forest Bloom) that Tsunade recognises (ch. 575 "Will
  of Stone" per secondary source `[verify]`; anime Shippūden season 15) `[M]`. Why a *face* formed is never
  explained `[M]`.
- He keeps two Rinnegan (one given to Nagato, later taken back) and gets the **Rinne Sharingan** on his forehead
  after becoming the Ten-Tails' jinchūriki (ch. 677 "The Infinite Tsukuyomi", counted) `[M]`.

**Crazy canon.** Your rival's face, alive, in your chest; eyes that "evolve" decades after a graft.

**Visual spec.** Face 7×8 px on the left pectoral, pale `#F0E8DA` against skin `#E9CFB4`, eyes closed, long-hair
lines framing it, a thin seam round it `#C7B9A3`. Animation: when Wood Release is used the face's eyes **open**
(1 frame) and the seam glows faint green `#9BD36A`. Refs: https://sportskeeda.com/anime/naruto-why-madara-face-chest-explained

**NOIRM fit.** The canon recipe for `DnaData.rinneganPath()`: **Uchiha blood + Senju cells + time**. A "Senju
graft" (Hashirama cells implanted as a face) that matures over a long time (in-game months) and, if the carrier
has an awakened Sharingan, can **turn the eyes into Rinnegan** at a crisis. Suggestion `madara_graft`.

### 3.5 The White Zetsu army

**What canon says.**
- **Origin (late reveal):** the White Zetsu are **people caught in Kaguya's Infinite Tsukuyomi**, wrapped on the God
  Tree and slowly turned into "Shinju drones"; Black Zetsu pulled them from the Gedō Mazō (ch. 679 "She of the
  Beginning") `[M]`.
- **Madara's version:** he grew an army of **100,000** White Zetsu "using the First Hokage's DNA" (ch. 512 "The Truth
  About Zetsu!!"; ch. 545 "The Immortal Corps") `[M]`, made stronger with Yamato's cells (§3.1).
- **Abilities:** merge into ground and plants; **Spore Technique** (spore clones that leech chakra and bud off the
  victim); **perfect mimicry** of a person's look *and* chakra (ch. 545–550; ep. 260s) `[M]`.
- Zetsu (the Akatsuki member): a **Venus-flytrap** "leaf" collar that closes over the head; the body split into
  **black and white halves** for two personalities (Kishimoto's design note; Wikipedia) `[M]`.

**Crazy canon.** The cute white plant-men are **dreaming human victims**; they can bud off your body and copy you so
well your friends stab the wrong person.

**Visual spec.**
| Part | Spec |
|---|---|
| White Zetsu | Smooth white skin `#F4F3EE`, no clothes, round eyes black dots, grin; a stubby "leaf" crest on the head `#E8E6DE`. |
| Spore | 0.25-block pale puffballs `#F4F3EE` that stick to a target and grow into a small Zetsu over 6 s. |
| Mimicry | The Zetsu model blends into the copied player/NPC skin over 1 s; a tell: eyes stay black dots for 1 frame every 10 s. |
| Zetsu (Akatsuki) | Flytrap leaves `#4E7A3A` with spiky edges, closes over the head (0.5 s); left half black `#151515`, right half white; yellow eyes `#E8D24A`. |
| Sound | Squelch (`entity.slime.squish`), leaf rustle (`block.azalea_leaves.step`). |
| Refs | https://daddyjim.com/naruto/character/Zetsu · https://www.dexerto.com/anime/naruto-black-and-white-zetsu-explained-2182046/ |

**NOIRM fit.** A Zetsu **mob type** (plant mob that hides in the ground, spores, mimicry) using
`com.noirm.world.wild`/encounters; a "Zetsu clone" made from Hashirama cells in the gene lab (a body double or a
spare body); and a world event: "the Immortal Corps" (a wave of mimic Zetsu in a village). Suggestion
`white_zetsu_army`.

### 3.6 Guruguru (Spiral Zetsu)

**What canon says.** A modified White Zetsu with a **spiral face**, taken from the Gedō Mazō, who nursed Obito and
became his **suit** (opening its upper body and wearing a person inside); the early "Tobi" personality was largely
Guruguru (ch. 603; nickname ch. 666; Obito's *Tobi* period) `[M]`. It also briefly acted as the **Ten-Tails' husk
link** (the "artificial human" with Hashirama cells that Madara mentions) `[verify]`.

**NOIRM fit.** A **wearable living suit** (armour item that is a mob): merges into the ground with you, absorbs a hit,
talks. Folded into `white_zetsu_army`.

### 3.7 Gedō Mazō (Demonic Statue of the Outer Path)

**What canon says.** The **husk of the Ten-Tails** left after Hagoromo took its chakra and sealed it on the moon;
Madara summoned it with the Rinnegan; Nagato **linked his body** to it (black receivers buried in his back), which
left him wasted and unable to walk (ch. 448–449; `[M]`). Akatsuki sealed the tailed beasts into it, one eye opening
each time (ch. 255 onward) `[M]`. It can **pull souls** (Outer Path: Samsara of Heavenly Life brings the dead back,
ch. 448–449) `[M]`. With all beasts it becomes the Ten-Tails (ch. 610 "Ten-Tails") `[M]`.

**Visual spec.** A gaunt humanoid about 40 m tall `[verify]`, grey-blue `#6E7480` skin, mouth bound by a gag/cloth,
eyes covered by a band with **nine eye slots** that open one by one (closed `#3B3F48`, open Rinnegan-purple
`#B7A6D9`), hands with long fingers, chains/dragons from its mouth when it seals. Sound: deep groan
(`entity.warden.roar` slowed). Refs: https://wiki.sportskeeda.com/naruto/what-is-the-gedo-statue

**NOIRM fit.** A late-game **boss structure / summon** for `com.noirm.biju` (the beast-sealing machine). Out of
scope for genetics except as the source of White Zetsu and Nagato's rods (§4.5).

## 4. Akatsuki bodies

### 4.1 Kakuzu: the man of five hearts

**What canon says.**
- **Earth Grudge Fear** (Jiongu), a Takigakure forbidden jutsu: his body is held together by **black threads**
  (grey in some colourings) woven through his flesh. They let him detach and throw limbs, stitch wounds, sew
  severed parts back on (he re-attached **Hidan's head** and later gave Deidara new arms), and **rip out other
  people's hearts** to keep as his own (ch. 312 debut; ch. 330–336) `[M]`.
- **Five hearts:** one in his body plus **four spares in animal-like masks sewn onto his back**. Each heart has a
  different chakra nature, so he uses all five: **Fire, Wind, Lightning, Water** in the masks, **Earth** in the body
  (daddyjim; Wikipedia list cites ch. 336) `[M]`. The masks **detach and grow thread bodies** that fight on their
  own, then re-enter him to replace a damaged heart (ch. 334 "The Black Transformation…!!") `[M]`. He fuses the Fire
  and Wind masks for a combined blast `[M]`.
- **The masks' looks** (fan-wiki descriptions `[verify]`): Fire = a monkey-like mask with red lips; Lightning = a
  bull/ox-like mask; Wind = an eagle-style mask whose thread body has four legs and wings; Water = not described
  in our sources.
- **Eyes:** green irises, **red sclerae**, no pupils (daddyjim) `[M colour pages]`. **Age 91**; he **fought the First
  Hokage** and lived (Part II) `[DB]`/`[M]`.
- **Earth Spear:** hardens his skin like stone `[M]`.
- **Death:** Kakashi destroys one heart (ch. 333–334), Asuma's team another; Naruto's Rasenshuriken shreds two at
  once and Kakashi's Raikiri ends the last (ch. 341–342) `[M]`. Anime: ep. 84 "Kakuzu's Abilities"; Shippūden
  eps. 71–90 `[A]`.

**Crazy canon.** He **stole his extra hearts from people he killed**; each heart brings its owner's element; his masks
walk around as separate monsters made of thread; he's 91 and fought Hashirama.

**Visual spec.**
| Part | Spec |
|---|---|
| Base | Tan skin `#B98B5E`, stitch seams at mouth corners (a black X-pattern `#1A1A1A`), red sclera `#A3161A`, green iris `#59B04A`. |
| Threads | 1-px black `#1E1E1E` tendrils, 8–20 of them, writhing out of the stitch seams; when a limb is thrown, a bundle of threads trails between arm and shoulder (a "rope" of 4–6 segments). |
| Masks | Four white porcelain masks `#EDEAE2` on the back (each 4×4 px on a player skin), each with a coloured accent: Fire red `#C0392B`, Lightning blue `#3A6FB0`, Wind pale green `#7FB77E`, Water deep blue `#2E5E8C` `[verify colours]`. |
| Mask monsters | A mask on a 1.5-block body of black threads (humanoid or four-legged for Wind), mask face forward; blasts in the element's colour. |
| Heart theft | Threads plunge into a downed target's chest; a red cube `#8E2A2A` (heart) is pulled back along them over 1.2 s. |
| Sound | Threads = `block.wool.place` fast + `entity.spider.ambient`; heart = muffled heartbeat (two low thumps). |
| Refs | https://daddyjim.com/naruto/character/Kakuzu · https://daddyjim.com/naruto/manga-chapter/The-Black-Transformation |

**NOIRM fit.** A perfect **"steal from the downed" mechanic**: the downed system (`com.noirm.downed`) already
holds a beaten ninja; a Jiongu user can tear out a **heart** (like a DNA sample, but whole). Each heart = one
extra life (absorbs a killing blow) and its owner's chakra nature. Hearts are physical spares that can be shot
out as mask-minions. Costs: desecration (exists), heat, hearts "age". Suggestion `kakuzu_hearts`.

### 4.2 Hidan: Jashin's immortal

**What canon says.**
- Immortality from **Jashinist experiments** (Yugakure) `[M]`; he survives beheading (Kakuzu sews his head back on)
  and being blown apart (ch. 312–338) `[M]`.
- **The ritual** (Curse Technique: Death Controlling Possessed Blood): he **tastes the target's blood**, draws
  **Jashin's symbol** (a triangle in a circle) **with his own blood** on the ground, and while he stands inside it
  his **skin turns black with white skeleton markings**; every wound he gives himself appears on the target (ch.
  325–326; Wikipedia list cites ch. 325) `[M]`. The triangle points down in ch. 313 and up from ch. 322 (a known art
  inconsistency) `[M]`. Afterwards he prays for some time and the skin returns to normal `[verify]`.
- **End:** Shikamaru blows him up and **buries the still-talking pieces** in the Nara forest (ch. 338) `[M]`; he
  is still alive there in Boruto `[verify]`.

**Crazy canon.** A man who stabs himself through the heart to kill you; a talking severed head; a grave where the
body is still alive years later.

**Visual spec.** Ritual skin: full black `#141414` with a white skeleton `#F2F2F2` (skull face, ribs, spine,
limb bones; 1-px lines on the player skin), eyes white. Symbol: a 3×3 block circle with an inscribed triangle in
dark red `#7E1414` on the ground. Animation: blood drawn as he walks in a circle (1.5 s), then the skin "inks" from
the feet up over 0.6 s. Sound: chant (`entity.evoker.prepare_summon` low), heartbeat on each self-hit. Ref:
https://daddyjim.com/naruto/character/Hidan

**NOIRM fit.** A **ritual link** jutsu (damage mirror while in a drawn circle) for an NPC cult boss or a dark path,
built on the existing jutsu system; the immortality is an experiment outcome ("Jashin trial") whose cost is that you
**cannot die but can be dismembered and buried** (a special downed state). Mentioned in suggestion `kakuzu_hearts`
(the Hidan–Kakuzu pair) rather than its own.

### 4.3 Sasori: the human puppet

**What canon says.**
- Sasori turned **himself into a puppet**: everything is wood and mechanism except a **living core** (a cylinder
  holding his heart's flesh) in the **left of his chest**, marked with the kanji **蠍 "scorpion"** (his name). He
  feels no fatigue, hunger or pain and looks fifteen forever (ch. 266 "Sasori Revealed", ch. 268–272) `[M]`.
- **Body parts:** a coiled **cable stinger** where his intestines would be (the "tail"), a **scroll rack** on his
  back, **spinning bladed poles** at his hips (propellers), flame jets in the palms, and a mechanism in the **right
  chest** that spins chakra threads so he can work **over a hundred puppets** (Red Secret Technique: Performance of a
  Hundred Puppets, ch. 270–272) `[M]`. Almost every blade carries poison `[M]`.
- **Human puppets** keep the dead person's **chakra, techniques and kekkei genkai**: his favourite is the **Third
  Kazekage**, who still uses **Iron Sand / Magnet Release** (ch. 267–270 `[verify]`) `[M]`. He had a collection of
  298 (the Third Kazekage was the 298th? `[unsure]`).
- **Hiruko:** the hunched armour-puppet he hid in (scorpion tail, poison) `[M]`.
- **Death:** Chiyo drives his own **"Mother" and "Father"** puppets' blades into the core (ch. 272–275) `[M]`.

**Crazy canon.** Killing people and **keeping their bodies as weapons that still use their bloodline**; replacing
your own body; your parents as puppets that kill you.

**Visual spec.**
| Part | Spec |
|---|---|
| Body | Wood `#C9A27A` with black joint lines `#3A2A1C` at shoulders, elbows, wrists, waist; face human (red hair `#B3362F`, grey-brown eyes). |
| Core | Chest left: a cylinder 3×4 px, metal frame `#8F8676`, a flesh window `#C46A5A`, the kanji 蠍 as a dark glyph. |
| Cables | From the chest: 2–4 thick cables `#4A4A4A`; the stinger tail = a 6-segment cable with a blade tip `#B8BEC4`. |
| Back | Scroll rack (two scrolls) + 5 blades fanning out; hip propeller blades spin at 3 rev/s. |
| Third Kazekage puppet | Tall puppet, Kage robe, a mouth that opens; Iron Sand = dark grey-black particles `#2B2B30` that form spikes and walls. |
| Sound | Clicks and ratchets (`block.dispenser.dispense`, `block.chain.step`), puppet strings faint hum. |
| Refs | https://daddyjim.com/naruto/character/Sasori · https://www.sportskeeda.com/anime/naruto-how-sasori-alive-turned-human-puppet-explained |

**NOIRM fit.** A **puppet path** that is genetics-by-other-means: turn a dead (downed and killed) clan ninja into a
**human puppet companion** that keeps its clan perks/jutsu, operated with chakra threads. Pairs with Edo Tensei
(exists) as the "no-ritual" dark option. The player can also **become a puppet** (an extreme end: no hunger, no
fatigue, no healing, one weak spot). Suggestion `human_puppet`.

### 4.4 Deidara: mouths in the hands

**What canon says.**
- A **forbidden technique stolen from Iwagakure** gave him **mouths in both palms** that chew clay and mix in his
  chakra (Explosion Release = Earth + Lightning) `[M]`. A **large stitched mouth on the left of his chest** is his last
  resort: feeding it clay turns his whole body into a bomb (**C0**), used against Sasuke (ch. 362–363) `[M]`. C4
  Karura (microscopic bombs that break the body from inside) ch. 360 `[M]`.
- A **scope over his left eye** (trained against the Sharingan) `[M]`. After losing both arms (Gaara, then Kamui),
  **Kakuzu stitches arms back on** (wrinkled, dark brown transplant limbs) `[verify]` (daddyjim) `[M]`.

**Crazy canon.** Tongues in the hands; a sewn-shut mouth on the chest that turns you into a nuke.

**Visual spec.** Palm mouth: a 3×2 px slit with lips `#B05A5A`, teeth `#F2EEE6`, tongue `#C7656A` that licks out when
clay is fed (0.3 s); chest mouth 4×3 px under a cross of black stitches `#222222` (left chest). Clay `#F2EFE6`.
C0: stitches pop (0.2 s each), mouth opens, body bloats (scale 1.0 → 1.3 over 1 s), white flash, huge sphere
(reuse `world/Destruction`). Sound: chewing (`entity.generic.eat`), stitch pops (`entity.leash_knot.break`). Ref:
https://daddyjim.com/naruto/character/Deidara

**NOIRM fit.** A clan-graft or forbidden scroll: **palm mouths** let a player "chew" materials into jutsu ammo
(explosive clay from clay balls + chakra). The chest mouth is a one-time self-destruct. Not in the 12 suggestions
(explosion art more than genetics); listed for a later art wave.

### 4.5 Pain and Nagato: bodies run on receivers

**What canon says.**
- **Rinnegan:** Madara **secretly implanted his Rinnegan in Nagato as a child** to be revived later (ch. 605–606;
  Wikipedia Madara ref. vol. 63 ch. 605) `[M]`. Nagato is an **Uzumaki** (huge chakra, long life) `[M]`.
- **The Six Paths of Pain** are **corpses** (Yahiko and five others) controlled by Nagato through **black chakra
  receivers** pierced into them; each body shares the Rinnegan's vision. The Deva Path (Yahiko) has the densest
  piercings (face) for fine control (ch. 372–383 vs Jiraiya; ch. 419–440 Konoha) `[M]`.
- **Nagato's real body:** emaciated, sitting in a **mechanical walker** with **black receivers buried in his
  back**, linked to the **Gedō Mazō**; Hanzō's attack had burned his legs (ch. 443–449) `[M]`. Using Samsara of
  Heavenly Life (reviving the Konoha dead) turns his hair **white** and kills him (ch. 449) `[M]`.
- **Receivers as weapons:** the Pain bodies **pin Naruto with rods** that interfere with his chakra (ch. 430–432
  `[verify]`); Obito puts receivers in the reanimated jinchūriki ("Six Paths of Obito") and Naruto **pulls a
  receiver out of himself** that was controlling the Four-Tails link (vol. 60, ch. 566–575) `[M]`.

**Crazy canon.** Six dead people walking around with **one shared pair of eyes**; a living man **plugged into a
statue** through rods in his spine.

**Visual spec.**
| Part | Spec |
|---|---|
| Receivers (piercings) | Black `#1A1A1A` studs and bars, 1 px; Deva Path: about 6 on the nose bridge and 6 on the ears/cheeks; others in rows down the arms; rods (weapons) 1.5 blocks, black with a flat bulb at the top. |
| Rinnegan | Pale purple `#B7A6D9` iris filling the eye, 4–5 dark rings `#5B4F78`, no pupil. |
| Nagato | Very thin (0.8 width scale), red hair `#B3242C` over one eye, back plugged with 6 thick black rods `#121212` into the walker frame `#5A5550`. |
| Hair white | After the revive: hair texture tween red → white `#EDEDED` over 3 s. |
| Sound | Rod "thunk" (`block.anvil.land` very quiet, pitch 1.8), receiver hum. |
| Refs | https://daddyjim.com/naruto/character/Nagato · https://gamerant.com/naruto-six-paths-of-pain-explained/ |

**NOIRM fit.** **Chakra receivers** turn bodies into remote puppets: a dark path that lets the player control
**corpses or downed enemies** as extra bodies (each a crew-like "path"), seeing through all of them. Pairs with
Edo Tensei and human puppets but is the **live-feed** version. A receiver item is also a **weapon** that pins and
disrupts chakra (existing combat). Suggestion `pain_receivers`.

### 4.6 Konan: the paper body

**What canon says.** Konan can **break her whole body into sheets of paper** and reform it (ch. 373, 449) `[M]`;
paper wings earned her the name "God's Angel" `[M]`. Against Obito she hid **600 billion explosive tags** in a lake
(Paper Person of God, ch. 510) and was killed when he used Izanagi (ch. 510–511) `[M]`. Water weakens paper `[M]`.

**Visual spec.** Body dissolves into 40–80 paper sheets `#EFEAF3` (lavender-white), each a 2D quad; wings = 6 large
paper "feathers" per side. Blue-violet hair `#5E79B8` with a paper flower `#F2E6D8`. Sound: paper flutter
(`item.book.page_turn`).

**NOIRM fit.** An **evasion** (`combat/Evasions`): the body scatters into paper and reforms 3 blocks away; a clan
trait, not genetics. Not a suggestion.

### 4.7 Kisame and Samehada

**What canon says.**
- Hoshigaki: shark-like — **pale green (manga) / blue-grey (anime) skin**, small round white eyes with three curved
  marks under each, **gills on the shoulders**, rows of pointed teeth, blue hair swept up like a fin (daddyjim;
  `docs/clans/hoshigaki.md`) `[M]`. Chakra "of a tailed beast without a tail" (ch. 255) `[M]`.
- **Samehada** is a **living, scaled sword** that shaves flesh and **eats chakra**, and passes it to its wielder `[M]`.
  Kisame **fuses with Samehada** into a **shark-man** form (more fins, gills, breathes in his own Water Prison) vs
  Killer Bee (ch. 470–472) `[M]`. He later **hid inside Samehada** to spy on Bee (ch. 505–507) and Samehada **left him for
  Bee** because it liked Bee's chakra (ch. 506) `[M]`. He kills himself with his own sharks to protect information
  (ch. 508) `[M]`.

**Crazy canon.** A man who **lives inside his sword** and a sword that **changes owners because it prefers the taste**.

**Visual spec.** Skin `#6F8FA6`, gill slits (3 per shoulder, dark `#2E3F4D`); fused form: Samehada's scales
`#3E5D78` cover him, a dorsal fin from the back, webbed hands, tail; Samehada itself: wrapped club with scales and a
mouth with teeth `#EDEDED`. Sound: wet chomp (`entity.generic.eat` + `entity.guardian.attack`).

**NOIRM fit.** A **living weapon bond** for `weapon/MistBlades` (Samehada is one of the Seven Swords): Samehada eats
chakra, can refuse an owner it dislikes (bond score), and lets a high-bond wielder **fuse** into a shark form for a
while. A body-fusion in genetics terms, but its home is the weapons system. Not a suggestion (owner may want it in
the swords wave).

### 4.8 Zetsu

Covered in §3.5 (White Zetsu) and §3.6 (Guruguru). **Black Zetsu** = Kaguya's will in physical form, a black ooze that
**wraps around a host** (it rode on White Zetsu, then on Obito, then on Madara and turned him into Kaguya's vessel,
ch. 662–679) `[M]`. Visual: glossy black `#0D0D0D` with yellow eyes `#E8D24A`, flows over a body like tar in 1 s.

## 5. The Sound Five and the Level-2 atlas

The seal programme is in `masters/orochimaru_research.md` §23; Kaguya-clan bone canon is in `docs/clans/kaguya.md`.
Here: **every Level-2 look**, the body tricks, and the fights.

### 5.1 How a curse mark goes from Level 1 to Level 2 (all bearers)

- **Level 1:** black marks crawl out from the seal over part of the body (flame-like for Sasuke, triangular webbing for
  Jirōbō, geometric patterns for Tayuya); strength and chakra rise (vol. 6–7, ch. 46–63; vol. 21–24) `[M]`.
- **Level 2:** the whole body changes: **skin darkens or turns red/grey**, **sclerae go black with yellow irises**
  (most bearers), **hair grows long**, and each bearer grows **their own monster parts** (Wikipedia/fan wiki
  descriptions agree) `[M]`. The Sound Four learned it from Kimimaro's example; Sasuke learns it in the **coffin**
  (the Sound Four seal him in a barrel and feed their chakra into him; ch. 181–184 `[verify]`) `[M]`.
- **Cost:** after Level 2 the user is drained; the Sound Four could only hold it a short time; the seal eats the
  user's chakra (Jirōbō, Tayuya near collapse) `[M]`.

### 5.2 The atlas

| Bearer | Seal and where | Level 1 | Level 2 look (canon) | Signature body trick | Chapters / episodes |
|---|---|---|---|---|---|
| **Sasuke** | Heaven: three tomoe, left neck/shoulder `[M]` | Black flame marks over the left side and face | **Grey skin**, **long dark blue-grey hair**, black sclera, the Sharingan still red, a **dark cross/star mark on the nose bridge**, and **two huge hand-shaped wings** from the shoulder blades (webbed "fingers") `[M]`; sources disagree on hair colour (grey vs dark blue) `[unsure]` | Flies short distances with the wings; Level-2 Chidori (black lightning) | vol. 24–26, ch. 209–235; Valley of the End ch. 227–233 `[verify]` |
| **Kimimaro** | Earth, base of the throat `[M]` | (not described) | A **dinosaur-like** form: dark grey-brown skin, long hair, **bone spines** on the back, a **long spiked tail**, armoured bone plates `[M]` | Merges with his giant bone drill (Dance of the Clematis: Flower) and the bone forest (Dance of the Seedling Fern) | ch. 199 debut; fight ch. 209–216; dies of illness mid-strike (ch. 215–216 `[verify]`; anime ep. 127) |
| **Sakon/Ukon** | Above one eye of each twin `[M]` | (not described) | **Oni-like**: **red skin**, yellow irises on black sclera, **one long horn each on opposite sides of the forehead**, longer hair, **hardened black plating** on the limbs; some sources say grey skin `[unsure]` | Ukon dissolves into a target's body (§5.3); extra fists out of the shared body | vs Kiba ch. 200–205; deaths ch. 214 (Kankurō), ep. 125 |
| **Kidōmaru** | not stated in our sources | (not described) | **Dark red skin**, **grey, longer hair**, **horns** (forehead, plus small ones on shoulders/elbows by some sources `[unsure]`), and his **third eye opens** on the forehead `[M]` | Six arms, **Spider Sticky Gold** (golden spit that hardens into chakra-blocking metal), Spider War Bow: Terrible Split with a golden arrow; the third eye aims to the centimetre at 50 m `[M]` | vs Neji ch. 191–197 |
| **Tayuya** | Triskelion-like mark at the nape `[verify]` | Geometric patterns | **Dark reddish-brown skin**, longer hair, **horns** (two big ones per daddyjim; "five oddly placed horns" per another source `[unsure]`) `[M]` | Demonic Flute summons three **Doki** (§5.5) | vs Shikamaru ch. 200–208, 212–214 |
| **Jirōbō** | not stated | Triangular marks webbing the body | Mohawk becomes a **shaggy mane past the shoulders**, **reddish-brown skin**, yellow irises/black sclera, **warts** on the face/shoulders; "ten times" stronger `[M]` | Chakra absorption by touch (Earth Prison Dome) `[M]` | vs Chōji ch. 186–190 |
| **Jūgo** | none (he is the source) | Partial: skin darkens, black sclera, pale yellow iris, blades and extra limbs | Full: dark skin, black sclera, a stripe down the brow; limbs become rams, axes, thrusters `[M]` | Sage Transformation; flesh transfer | ch. 348–351; 413–414; 461–462 |
| **Anko** | Heaven, neck | Never transforms; seal pain | — | Orochimaru's chakra remnant inside it (his later revival) | ch. 45–50; 593 |
| **Mizuki** `[A]` | "Animal Cursed Seal" (Orochimaru's experiment) | — | **A tiger-man**: fur, claws, fangs | — | Shippūden filler (Mizuki Tracking arc) `[A]` `[verify eps]` |

### 5.3 Sakon and Ukon: Parasite Demon Demolition

**What canon says.** Two brothers **share one body**: Sakon is active, Ukon sleeps inside him (his head can show from
Sakon's back) and can **come out**, extend extra arms through Sakon, or **separate** (ch. 200–203) `[M]`. With Level 2
they can **break their body down at the cell level and enter an opponent**, then destroy the host **from the inside,
cell by cell** (the Parasite Demon Demolition / "Parasitic Demon Destruction" technique; vs Kiba ch. 203–205) `[M]`.
**Weakness:** while inside, **Ukon feels whatever the host feels**: Kiba **stabs himself** to hurt Ukon and force him
out (ch. 204–205) `[M]`. Rashōmon gate summon (ch. 213) `[M]`.

**Crazy canon.** A brother who lives inside his brother's back and can **melt into your body**; the counter is to stab
yourself.

**Visual spec.** Ukon emerging: a second head pushes out of Sakon's upper back (skin stretches, 0.6 s), then shoulders and
arms; merging into a target: Ukon's body melts into dark red liquid `#7A1E1E` that seeps into the target (1.2 s);
inside, **Ukon's face bulges from the victim's skin** (a 4×4 px face decal on the side or arm) and moves; the victim takes
damage ticks. Sound: wet tearing (`entity.slime.squish` + `block.honey_block.slide`).

**NOIRM fit.** A **parasite** status for combat: an enemy (or a player with this graft) merges into a target and does
damage over time from the inside; the target can **hurt themselves** to deal the same damage to the parasite (a
real choice), or a medic can pull it out (medical system). Good boss gimmick for the existing Sound Four guards
(`orochimaru/SoundFour`). Suggestion `parasite_twin`.

### 5.4 Kimimaro's bones and illness

All bone techniques and their canon numbers are in `docs/clans/kaguya.md`. New here: **the illness**. Kimimaro had a
**wasting disease tied to his bloodline** that healers couldn't treat; Kabuto said there was too little Kaguya data to
cure it (`[M]`/`[A]` `[verify]`). It killed him mid-attack on Gaara (ch. 215–216 `[verify]`; ep. 127). He was meant to
be Orochimaru's next body. Kabuto later carries his DNA (§2.2) and reanimates him for the war (ep. 260; ch. 531) `[M]`.

**NOIRM fit.** A **bloodline illness**: a rare, slow, incurable debuff some strong bloodlines can carry (more power,
shorter life), that only an extreme option fixes (a Hashirama-cell implant, Karin's chakra, or Kabuto's research).
Fits Lineage/bloodline traits. Mentioned in `level2_forms` questions.

### 5.5 Tayuya's Doki

**What canon says.** Three **Doki** ogres summoned with her flute: huge, **bandaged**, each different, controlled by the
melody; with her Level 2 they release **spirit-like worms that eat chakra/soul** `[M]` (ch. 201–208 `[verify]`). One is
wrapped with long hair, one has a pierced mouth, one with a big club; all wear blindfold-like wraps `[verify details]`.

**Visual spec.** 3-block-tall hunched figures, grey-purple skin `#6B5E70`, bandages `#D9CFBF`, wild hair `#2A2028`; the
flute's notes appear as faint white rings `#F2F2F2`. Sound: flute (note block "flute"), low groans.

**NOIRM fit.** A **summon** for a Tayuya-style boss (existing `summon` package), driven by a flute item; the music is a
genjutsu (existing `genjutsu`).

## 6. Transplants

Sharingan/Mangekyō canon (powers, blindness, Izanagi/Izanami costs, Rinnegan origin) is in `docs/clans/uchiha.md`;
Hyūga (Caged Bird, Hyūga Affair) in `docs/clans/hyuga.md`. Built: `dojutsu/MangekyoTransplant`, `medical/EyeSurgery`,
`SharinganEyeItem`. New here: a **ledger of every canon eye swap** and the **strain rules**.

### 6.1 The eye ledger

| Who gets it | Eye | From | How / where | Tier |
|---|---|---|---|---|
| Kakashi | Left Sharingan | Obito (alive, crushed) | Rin transplants it at Kannabi Bridge (ch. 243, Kakashi Gaiden) | [M] |
| Kakashi | Both Mangekyō (Kamui), briefly | Obito's spirit | Obito lends his eye power after death (ch. 688–690, "He of the Sharingan!!") | [M] |
| Danzō | Right eye: Shisui's Sharingan | Shisui | Danzō took it; Shisui gave the other to Itachi (ch. 479–481; ch. 590 `[verify]`) | [M] |
| Danzō | 10 Sharingan on the arm | Uchiha massacre stock via Orochimaru/Shin | §3.2 (ch. 479) | [M] |
| Itachi's crow | Shisui's left eye | Shisui via Itachi | Kotoamatsukami stored in a crow, then given to Naruto (ch. 550 `[verify]`) | [M] |
| Sasuke | Eternal Mangekyō | Itachi | Tobi/Obito transplants Itachi's eyes after the Danzō fight (bandaged, ch. 483–486 `[verify]`); EMS first used in the war (ch. 556–557 `[verify]`) | [M] |
| Nagato | Both Rinnegan | Madara | Implanted secretly when Nagato was a child (ch. 605–606) | [M] |
| Obito | Left Rinnegan | Nagato's body after his death | Took them (ch. 509–510); used vs Konan (ch. 510–511) | [M] |
| Madara | His Rinnegan back | Obito / Black Zetsu | Reclaimed in the last arc (ch. 662–674 `[verify]`) | [M] |
| Ao (Kiri) | Right Byakugan | A Hyūga he killed in a war | Under an eye-patch, protected by **seal earrings**; he can turn it on and off (debut ch. 454) | [M] |
| Kumo | (attempt) Hyūga eyes | Hinata (kidnap attempt) | The Hyūga Affair; Hizashi dies in Hiashi's place; the Caged Bird seals the eyes at death (ch. 102; `hyuga.md`) | [M] |
| Shin | Dozens of Sharingan | Danzō's stock via Orochimaru | §1.3 | [M] |
| Hiruko (film) | Wanted Kakashi's Sharingan | — | §10.1 | [F] |

### 6.2 Strain and side effects (canon)

- A **transplanted Sharingan in a non-Uchiha can't be closed** and **drains far more chakra** (Kakashi; ch. 459 p15)
  `[M]`. Kakashi wears his headband over it; chakra exhaustion after Mangekyō use (ch. 260s) `[M]`.
- **Mangekyō → blindness** with use; the **Eternal Mangekyō** (a close relative's eyes) stops it (`uchiha.md`) `[M]`.
- **Izanagi / Izanami blind the eye used** (ch. 479; 586) `[M]`.
- **Danzō needed Hashirama's cells** to run ten eyes and Shisui's (ch. 479–481) `[M]`; **Shin's body rejects nothing**
  (Gaiden) `[M]`; **Nagato's Uzumaki body** could hold the Rinnegan (implied, `uchiha.md` §design) `[M implied]`.
- **Eyes from the same Uchiha stay linked** (ch. 604; ch. 651) `[M]`.
- **Byakugan transplants** need protection (Ao's earrings, ch. 454+) and the Hyūga branch's eyes are **sealed at death**
  (Caged Bird) `[M]`.

### 6.3 Eye storage

Danzō's Root collected Uchiha eyes after the massacre; some went into his arm, some to Orochimaru for Shin (Gaiden;
daddyjim) `[M]`. The anime's Kakashi Anbu arc shows Root targeting Kakashi's Sharingan (ep. 355 "The Targeted
Sharingan") `[A]`. A claim that Obito stored hundreds of Uchiha eyes was **not found** in our sources `[unsure]`.

**Visual spec (storage).** Glass jars 0.5 block, pale green fluid `#BFE3C0`, one eye floating (red `#C4161C` iris), labels.
Danzō's eye shelf: rows of jars in a dim Root vault. Sound: a soft glass clink.

**NOIRM fit.** NOIRM already has eye items and surgery. Add: **eye strain for non-clan carriers** (can't close; chakra
drain), **compatibility bodies** (Uzumaki/Senju-cell/no-rejection bodies get less strain), **eye jars** (an eye spoils
like a DNA sample unless jarred; reuse the sample jar), and Root **eye vaults** as a raid target. Folded into
`danzo_arm` and `shin_organ_bank`.

## 7. Natural mutations and special genetics

### 7.1 Jūgo's clan

Already in `docs/clans/jugo.md` (natural energy absorption, rage, Sage Transformation forms, ch. 351, 462, 579). New
here: it is the **root of three engineered things** (curse seals, Kabuto's Sage Mode, Mitsuki's Sage Transformation).

### 7.2 Karin: the healing bite

Canon (`docs/clans/uzumaki.md`): anyone who **bites her absorbs her chakra and heals** (ch. 412 p6); she can bite herself to
survive a fatal wound (ch. 663 pp9–10); she refilled Tsunade (ch. 635). **Bite marks** cover her arms, neck and chest;
using it more than once a day is risky and the marks may not heal `[unsure: they come and go between panels]` `[M]`. She
can make an **incomplete version of the Adamantine chains** that strike but can't seal (vs Obito's wood statue, war arc)
`[M]`. Her **Mind's Eye of the Kagura** senses chakra at range `[M]`.

**Visual.** Bite marks: pairs of curved dents (2×1 px each) `#B05A5A` → older ones paler `#D9A7A0`; heal pulse green
`#6CE07A`. **NOIRM fit:** an Uzumaki trait "chakra is medicine" (a crew mate who heals by being bitten), costing her
stamina; the bite marks accumulate as a visible cost. Existing Uzumaki clan; not a suggestion.

### 7.3 Kushina's Adamantine Sealing Chains

Golden-white chakra **chains** from the body (back or chest; sources differ `[unsure]`) that bind and **seal** a tailed
beast or make a barrier; Kushina held the Nine-Tails with them while giving birth / dying (ch. 498–503; `uzumaki.md`)
`[M]`. Chains `#F5D76E` with a white core `#FFFFFF`, links 0.3 block. Existing Uzumaki sealing; not genetics.

### 7.4 Kekkei tōta, kekkei mōra, Indra and Asura

- **Kekkei tōta** = **three** natures at once (only Dust Release: Fire + Earth + Wind); the target is reduced to dust in
  a geometric field (cube, cone, cylinder) of white light (ch. 525 p15) `[M]`. Users: **Mū** (Second Tsuchikage, split
  himself in two to escape, ch. 515–560) and **Ōnoki** `[M]`. Mū's body was **wrapped head to toe in bandages** (only nose
  and violet eyes showing) `[M]`.
- **Kekkei mōra** = an Ōtsutsuki-level class beyond kekkei genkai (Kaguya's All-Killing Ash Bones, Rinne Sharingan,
  Six Paths powers) `[DB4]` `[verify]`.
- **Indra and Asura:** the two sons' chakra is reincarnated in Uchiha/Senju heirs (Madara/Hashirama, Sasuke/Naruto);
  **combining them awakens the Rinnegan** (ch. 670–671 "Naruto and the Sage of Six Paths"; ch. 674 "Sasuke's Rinnegan")
  `[M]`. Madara got there by **grafting Hashirama's cells** (§3.4).
- **Mangekyō, Eternal Mangekyō, Rinne Sharingan**: in `uchiha.md`; the Rinne Sharingan is a **third eye** on the forehead
  (Kaguya, Madara as Ten-Tails jinchūriki, ch. 677) `[M]`: red `#C4161C` with ripple rings and nine tomoe.
- **Canon mixing:** Mei (Lava + Boil from three natures), Kakuzu (five natures from five stolen hearts), Madara (Wood
  from grafted cells), Yamato (Wood from injected cells), Deidara (Explosion = Earth + Lightning by kekkei genkai) `[M]`.

**NOIRM fit.** Bloodlines already fuse natures (`bloodlines.md`). Kekkei tōta is a fusion **tier above** (three natures),
and canon says it **can be taught** (Mū → Ōnoki), so it's a master/scroll path, not a gene. The Indra/Asura Rinnegan is
the genetics capstone: suggestion `madara_graft`.

## 8. Tailed-beast bio-engineering

- **Making a jinchūriki:** a beast is sealed into a person (usually a newborn): Mito → Kushina → Naruto (ch. 440,
  498–503) `[M]`; Minato **split the Nine-Tails** (Yin half sealed in himself with the Reaper Death Seal, Yang half in
  Naruto; ch. 503) `[M]`. Extraction **kills** the host (Gaara, ch. 254–262; revived by Chiyo's life transfer, ch.
  272–280) `[M]`.
- **Kinkaku and Ginkaku** were swallowed by the Nine-Tails, lived **two weeks in its stomach eating its flesh**, and came out
  with its chakra ("pseudo-jinchūriki") (ch. 529 `[verify]`) `[M]`. **Crazy canon**: power by eating a tailed beast from
  the inside.
- **Yagura** (Fourth Mizukage), a perfect jinchūriki of the Three-Tails, was controlled by **Obito's Sharingan genjutsu**,
  which secondary sources call a plot hole since jinchūriki usually resist genjutsu `[M]` `[verify chapter]`.
- **Obito's "Six Paths" jinchūriki:** six reanimated jinchūriki **re-sealed with their beasts** and controlled with chakra
  receivers and Rinnegan (ch. 565–575) `[M]`.
- **Yukimaru** (anime): drug-and-helmet control (§1.6) `[A]`.
- **The Ten-Tails** revived from the Gedō Mazō (ch. 610); **Obito** becomes its jinchūriki (ch. 637–638: **white skin and
  hair, horns on the brow, black rod/staff, a cloak with magatama, black truth-seeking balls** `[M]`); **Madara** becomes its
  jinchūriki (ch. 664–665 `[verify]`): white hair and skin, a single horn-like growth above a temple, magatama on the collar,
  **Rinne Sharingan** on the forehead (ch. 677) `[M]`.
- **The God Tree and the cocoons:** the Ten-Tails' tree form drains chakra (ch. 646 "Divine Tree"); the Infinite Tsukuyomi
  (ch. 677) wraps everyone in **white cocoons hanging from the tree's roots** (ch. 677–678) `[M]`; long exposure turns
  people into White Zetsu (ch. 679) `[M]`.

**Visual spec (cocoons).** White-cream fibrous cocoons `#EFE9DC` 1×2 blocks hanging from pale roots `#D8CDB8`, a faint
red-purple pulse `#9C4D7A` every 3 s (the dream). A trapped player: screen tints, the genjutsu scene system plays a "good
dream". Sound: slow heartbeat + ambient choir (`ambient.cave` + `block.beacon.ambient`).

**NOIRM fit.** `com.noirm.biju` handles beasts; genetics-wise the best new idea is **pseudo-jinchūriki by eating beast
flesh** (Kinkaku/Ginkaku) and **beast-chakra pills** (Yukimaru), and the **cocoon** as a world-event threat (a God Tree
event, R1 overlaps on the God Tree). Mentioned in suggestion `white_zetsu_army` (the cocoon → Zetsu line).

## 9. Root and Konoha's black programs

### 9.1 Torune Aburame's nano-insects
**Rinkaichū**: nano-sized venomous insects that **live on his body**; one touch of his bare skin spreads them and they
**eat the victim's cells** (painful, deadly); he hides in a full suit, mask and gloves (debut ch. 454; vs Obito ch. 475;
Shino vs Torune eps. 316–317) `[M]`/`[A]`. In the anime he can recall them and give an antidote `[A]`. Visual: dark
"freckle" swarms `#2A2A2A` that crawl over his skin in rings when exposed; a victim's skin gets black dot clusters that
spread. **NOIRM fit:** an Aburame **hive species** (rare "nano" species with a touch attack) in `com.noirm.aburame`,
breeding-locked; not a new system.

### 9.2 The Cursed Tongue Eradication Seal
Danzō put a **seal on the tongue** of every Root member: **black lines from the back of the tongue to the tip** (three solid,
two broken `[verify]`); speaking about Root or Danzō **paralyses** them; all seals **vanished when Danzō died** (Sai)
`[M]` (ch. 285–290 Sai arc `[verify]`; ch. 481). Visual: black ink lines `#121212` on a pink tongue; when triggered,
a black flash and the player can't use chat-like actions/jutsu for 3 s. **NOIRM fit:** a **secret-keeping seal** for a
Root faction (players joining Root get it; betrayal triggers it). Political, not genetic.

### 9.3 Fū Yamanaka and Root's body work
Fū uses the Yamanaka mind techniques and a "Cursed Mind Body Switch" doll with blades `[A]`; Obito kills him and Torune and
later uses their bodies (ch. 475) `[M]`. Root's child programmes (children made to kill each other; Sai and his "brother"
Shin, not Uchiha, who died of illness) `[M]`. The anime's **Kakashi Anbu arc** (eps. 349–361) shows Danzō hunting
Orochimaru's lab and the boy Kinoe (Yamato) `[A]`.

## 10. Films, anime and games

### 10.1 Hiruko and the Chimera Technique (*Naruto Shippūden the Movie: The Will of Fire*, 2009) `[F]`

- Hiruko, a missing-nin and **former friend of the three Sannin**, developed the **Chimera Technique**: absorb the **chakra
  and kekkei genkai** of other ninja into his own body (Wikipedia film article) `[F]`.
- He absorbed **four** kekkei genkai users from the Lightning, Earth, Water and Wind lands (Storm, Dark, Steel and Swift
  Release per secondary sources; the victims named as Kari, Pakura, Chūkichi and Toroi `[unsure]`). Steel Release turns his
  flesh to steel `[F]`. **A fifth** needs special conditions (an **annular/solar eclipse**) `[F]`.
- He targets **Kakashi's Sharingan** through a **Puppet Curse** he planted on Kakashi more than ten years earlier; Kakashi had
  Tsunade seal a counter (Kamui) into himself; Naruto rips Kakashi out of Hiruko mid-absorption; Hiruko absorbs Raikiri and a
  Big Ball Rasengan, but **can't absorb the Rasenshuriken** and dies to it `[F]`.
- His followers' summoned **chimera beast** is fought by Teams 8, 10 and Guy `[F]`.

**Crazy canon.** A man who **eats bloodlines** and needs a **solar eclipse** to swallow one more; a curse planted in Kakashi a
decade early.

**Visual spec.** Absorption: the victim's body is pulled **into Hiruko's skin** as a dark swirl `#2B1E2E` with element colours
flaring (Storm cyan `#6FD3E6`, Steel grey `#8E959C`, Swift yellow streaks `#F2D24A`, Dark violet `#4A2B5E`); Hiruko's skin shows
**faint faces/patterns of the absorbed** under it (our design choice) `[verify look against the film]`. Eclipse sky: sun
`#FFF4C2` covered by a black disk with a thin ring `#FFD37A`. Ref: https://en.wikipedia.org/wiki/Naruto_Shippuden_the_Movie:_The_Will_of_Fire

**NOIRM fit.** The DNA system's limit **max four clans** already resembles the Chimera's limit of four. A **Chimera path** = an
extreme implant route: **absorb a downed clan ninja whole** (not a sample), gain their kekkei genkai at full strength
instantly, up to **four**, and a **fifth only during an eclipse event** (a rare world event). Huge cost. Suggestion
`chimera_technique`.

### 10.2 Iburi clan (anime) `[A]`
Bodies that turn **partly or fully into smoke**; their leader Gotta could **enter a person as smoke and control them**; the
clan hid from Konoha; Kakashi meets Yukimi and Kinoe there (eps. 352–354; Kakashi Anbu arc) `[A]`. Existing doc:
`docs/clans/iburi.md`. **NOIRM fit:** an evasion (smoke body) + a possession move; the clan exists in NOIRM.

### 10.3 Mecha-Naruto `[A]`
**Eps. 376–377** (an "extra edition" two-parter, Shippūden season 18): a **mechanical duplicate of Naruto** built by the
Akatsuki to capture the Nine-Tails; Orochimaru reprograms it; Itachi reprograms it again; it destroys itself to stop a
**mechanical Nine-Tails** `[A]`. A **robot copy**, not genetics; a fun anime-only boss, out of scope.

### 10.4 Other anime/film material found
- **Animal Cursed Seal** (Mizuki's tiger form; Orochimaru's experiment) `[A]` (§5.2).
- **Guren's Crystal Release lab war**, Yukimaru (§1.6) `[A]`.
- **Kabuto's reanimation lab** and Kakuzu stitching Deidara's arms (anime war scenes) `[A]`/`[M]`.
- Films *Bonds* (Orochimaru cameo) and *The Lost Tower* add **no new genetics** in our sources `[verify]`. The Ultimate Ninja
  Storm games reuse canon forms (Level 2s, Kabuto Sage Mode) and add no new body science we could find `[G]` `[verify]`.

## 11. Putting it together for NOIRM

### 11.1 Eight ways canon changes a body

| Method | Canon examples | Existing NOIRM piece | What's new |
|---|---|---|---|
| **Cell injection** | Yamato, Madara, Obito, White Zetsu | Hashirama cells (survival, takeover) | Outcome variety: face, half-body, army, battery |
| **Graft (a body part)** | Danzō's arm, Kabuto's arm, Deidara's palms, Kakuzu's stitched limbs | Severed limbs (gore), eye items | Grafted limbs with their own abilities and seals |
| **Transplant (organs)** | Eyes (all), Kakuzu's hearts, Shin's organs | Eye surgery, Mangekyō transplant | Hearts as lives; organ spares; strain rules |
| **Enzyme/seal** | Curse marks (Jūgo enzyme), tongue seal | Curse Mark | The enzyme as an item; Level-2 per-person looks |
| **DNA stacking** | Kabuto, Hiruko's Chimera | DNA samples, genetic load | One ability per sample (Kabuto) or whole bloodline by absorption (Chimera) |
| **Artificial bodies** | Mitsuki, Log, Shin clones, White Zetsu | Gene lab | Clone vats, a grown companion, an organ bank |
| **Mechanical/puppet bodies** | Sasori, human puppets, Pain bodies, Nagato's walker, Mecha-Naruto | Edo Tensei | Puppetisation; receivers; remote bodies |
| **Symbiosis/fusion** | Sakon/Ukon, Kisame + Samehada, Black Zetsu, Guruguru, Torune's insects | Aburame colonies | Parasite status; living suits; weapon fusion |

### 11.2 The suggestions (`suggestions_naruto.json`)

| id | Title | Built mostly on |
|---|---|---|
| `danzo_arm` | The Sharingan Arm (Danzō's graft) | Eyes, Hashirama cells, severed limbs, Izanagi |
| `madara_graft` | The Senju Graft: a face in your chest and the road to the Rinnegan | Hashirama cells, `rinneganPath`, awakening |
| `kakuzu_hearts` | Earth Grudge: steal hearts, wear their masks | Downed, gore, natures |
| `level2_forms` | Curse Mark Level 2: six canon forms | Curse Mark, skin layers |
| `kabuto_dna_stacking` | The Kabuto Path: one ability per DNA sample, until you're a dragon | DNA wave, Ryūchi Cave |
| `human_puppet` | Human Puppets (Sasori's art) | Downed, death, crew, Edo Tensei |
| `parasite_twin` | Parasite Twin (Sakon and Ukon) | Combat status, Sound Four bosses |
| `shin_organ_bank` | Shin's Organ Bank: clones as spare parts | Gene lab, eyes, healing |
| `artificial_human` | Grow an Artificial Human (Mitsuki and Log) | Gene lab, crew |
| `white_zetsu_army` | White Zetsu: spores, mimics and the cocoons | Wild encounters, Hashirama cells, world events |
| `pain_receivers` | Chakra Receivers: control bodies like Pain | Downed, Edo Tensei, crew |
| `chimera_technique` | Hiruko's Chimera Technique (film) | DNA wave, world events |

Left out on purpose (good, but not genetics or not first): Deidara's palm mouths and C0 (an explosion-art wave), Kisame's
Samehada fusion (the Seven Swords wave), Konan's paper body (an evasion), Hidan's ritual (folded into `kakuzu_hearts`
questions), Karin's bite and Kushina's chains (Uzumaki clan work), Torune's nano-insects (Aburame species), Mecha-Naruto
(anime-only robot).

### 11.3 The most surprising canon findings

1. The cute **White Zetsu are human victims** of an ancient Infinite Tsukuyomi, slowly turned into plant drones (ch. 679).
2. **Danzō's arm is Shin's arm**: Orochimaru cut it off a boy whose body rejects nothing, then the boy covered himself in
   Sharingan and used his own clones as organ boxes (*Naruto Gaiden*).
3. **Kinkaku and Ginkaku** got tailed-beast chakra by **living two weeks inside the Nine-Tails' stomach eating its flesh**
   (ch. 529 `[verify]`).
4. **Kakuzu's five elements come from five murdered people's hearts**, each mask walking around as its own thread monster;
   he is 91 and fought Hashirama.
5. **Mitsuki's memory test was run six times**, with an older copy of him (Log) as the examiner (B-ep. 39) `[BA]`.
6. **Hashirama's cells made a face on Madara's chest** and nobody in canon ever explains why (ch. 575 `[verify]`).
7. Orochimaru came back from the dead **out of Anko's curse mark** plus a piece of Kabuto's snake flesh (ch. 593).

## 12. Sources

**Pages read in this session** (Narutopedia blocked the fetcher with HTTP 402; Comic Vine, Sportskeeda and Giant Bomb with
403). Each was read in full or in part; secondary sources are marked.

*Primary-index (Wikipedia, built from the volumes):*
1. https://en.wikipedia.org/wiki/List_of_Naruto_chapters_(Part_I)
2. https://en.wikipedia.org/wiki/List_of_Naruto_chapters_(Part_II,_volumes_28%E2%80%9348)
3. https://en.wikipedia.org/wiki/List_of_Naruto_chapters_(Part_II,_volumes_49%E2%80%9372)
4. https://en.wikipedia.org/wiki/Naruto:_Shippuden_season_5
5. https://en.wikipedia.org/wiki/Naruto:_Shippuden_season_6
6. https://en.wikipedia.org/wiki/Naruto:_Shippuden_season_13
7. https://en.wikipedia.org/wiki/Naruto:_Shippuden_season_18
8. https://en.wikipedia.org/wiki/Naruto:_Shippuden_season_19
9. https://en.wikipedia.org/wiki/Naruto:_Shippuden_season_20
10. https://en.wikipedia.org/wiki/Naruto:_Shippuden_season_21
11. https://en.wikipedia.org/wiki/List_of_Boruto:_Naruto_Next_Generations_episodes
12. https://en.wikipedia.org/wiki/Orochimaru_(Naruto)
13. https://en.wikipedia.org/wiki/List_of_Naruto_characters (Kabuto, Akatsuki sections)
14. https://en.wikipedia.org/wiki/Madara_Uchiha
15. https://en.wikipedia.org/wiki/Obito_Uchiha
16. https://en.wikipedia.org/wiki/Naruto_Shippuden_the_Movie:_The_Will_of_Fire

*Secondary chapter/character summaries (daddyjim.com):*
17–45. Character pages: Kakuzu, Sasori, White Snake Sage, Mu, Kimimaro, Kidōmaru, Tayuya, Jirōbō, Sakon and Ukon, Jūgo,
Karin, Kabuto Yakushi, Danzō Shimura, Madara Uchiha, Obito Uchiha, Yamato, Shin Uchiha, Mitsuki, Hidan, Deidara, Nagato,
Kisame Hoshigaki, Zetsu, Torune Aburame, Fū Yamanaka; chapter pages: ch. 334 "The Black Transformation", ch. 603
"Rehabilitation", ch. 679 "The Incipient" (all under https://daddyjim.com/naruto/…).
46. https://www.viz.com/blog/posts/naruto-seeds-of-war-65 (official publisher blog)

*Web-search aggregates used for cross-checks (about 45 searches; each result page listed was consulted through the
search summary):* CBR (Mitsuki origins), GameRant (Mitsuki's Sage Mode; Six Paths of Pain; Danzō's Izanagi), Anime News
Network (Boruto eps. 22, 23, 39, 73; Shippūden 376–377), TV Tropes (Naruto Gaiden; Sound Village; Obito; Ōtsutsuki),
Sportskeeda (Madara's chest face; Kabuto's Sage Mode; Gedō statue; Sasori; Ryūchi Cave; Yagura; Dust Release), Dexerto
(Zetsu), Looper (Samehada), comicbook.com (Boruto eps. 72–73; Orochimaru's lab), Baidu Baike (Hiruko; Kidōmaru), fan
wikis (narutofanon, boruto.fandom summaries), thetvdb/tvmaze/IMDb episode guides, myanimelist character pages, Moegirl
(Danzō, Obito, Zetsu).

*Repo sources (already page-cited):* `docs/clans/jugo.md`, `kaguya.md`, `uchiha.md`, `hyuga.md`, `senju.md`, `uzumaki.md`,
`hoshigaki.md`, `shimura.md`, `iburi.md`; `docs/masters/orochimaru_research.md`; `docs/WAVE_DNA.md`.

**What a build wave must still verify:** every `[verify]` item, especially the counted chapter numbers (±1), the
Kakuzu mask colours, Tayuya's horn count, Kidōmaru's third eye timing, Kabuto's donor list (databook vs ch. 585), Hiruko's
victims, and the Shin chapters in *Gaiden*. When Narutopedia opens to the fetcher again, its chapter references are the
fastest check.
