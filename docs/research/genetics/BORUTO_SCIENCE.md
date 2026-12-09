# Boruto-era science: Kāma, Kawaki, Amado, Kara, the Ōtsutsuki and the God Trees (research R1)

The research half R1 of the genetics wave (`docs/WAVE_GENETICS.md`). It covers the Boruto era only. The Naruto era
(Orochimaru, Kabuto, Hashirama cells, Zetsu, the Sound Five, Mitsuki) is R2's `NARUTO_BODIES.md`. **No game code was
written.** Read one section at a time: `python3 tools/dev/docsec.py docs/research/genetics/BORUTO_SCIENCE.md "Kāma"`.

The 12 build suggestions, each with its questions for the owner, are in `suggestions_boruto.json` next to this file.

## How to read this document

**Evidence tiers** (the order used in `docs/clans/clans_research.md`). Each claim carries a tag:

| Tag | Meaning |
|---|---|
| **[M]** | Manga. *Boruto: Naruto Next Generations* (ch. 1–80, 2016–2023) or *Boruto: Two Blue Vortex* ("TBV", ch. 1–39 as of 2026-12-09). Canon first. |
| **[F]** | *Boruto: Naruto the Movie* (2015). Canon-adjacent. The manga retold it with changes. |
| **[A]** | The anime (*Boruto: Naruto Next Generations*, eps. 1–293). Often adds material ("anime-only"). |
| **[D]** | The official site (naruto-official.com) or a databook. |
| **[R]** | Reported by a secondary source that cites the chapter. Not checked against the page itself. |
| **[?]** | Uncertain: sources disagree, or only one fan source says it. |
| **[mem]** | Background knowledge not confirmed by a source read in this session. Treat it as a lead to check, not a fact. |

Chapter numbers come from the sources listed at the end (mostly chapter-recap journalism that names the chapter).
Where two sources disagree, both versions are given.

**How the research was done (access note).** The Naruto wiki (naruto.fandom.com) and the Boruto wiki
(boruto.fandom.com) refused every automated read (HTTP 402). TV Tropes, Sportskeeda, Soap Central, Wikiwand,
ComicVine and Anime News Network refused too (HTTP 403). A shell fetch of the wiki's API was denied by this session's
permission policy, and no mirror was used to get round that. So the research rests on what could be read:
- Wikipedia, for the films, characters and episode lists;
- about 40 chapter recaps and explainers that name their chapters (ComicBook.com, Screen Rant, CBR, GameRant, Beebom,
  Fiction Horizon, Epicstream, The Geekiary, Kyodai, NuxGameGuides, Anime Explained, ShinobiKage, Bob-Toybox, Republic
  World, Legião dos Heróis);
- MyAnimeList;
- web searches across further pages.

About 60 pages were read in all. **Where this matters:** exact colours and a few chapter numbers. Those carry
[mem] or [?] and are listed in the "Gaps to check" section, so a later session with wiki access, or the owner,
can confirm them.

**Visual specs.** Canon fixes shapes and placement. Exact hex values are **NOIRM proposals** matched to the anime
colour art from memory ([mem]): they are a starting palette, to be checked against references the owner saves in
`refs/` (skill `noirm-reference-reading`). Reference links are for looking only. **Never commit franchise images.**
Sounds are always NOIRM proposals: canon has no sound effects we can use.

**Gore level.** Every body-horror item below is stylised to NOIRM's current gore settings (`com.noirm.gore`, which
has severed limbs, blood splats and marks, all under `GoreSettings`). No extra blood beyond that.

---

## Kāma (Karma): the Ōtsutsuki backup

### What canon says
- **What it is.** Amado calls Kāma marks Ōtsutsuki "data chips" that hold all of a clan member's DNA [M ch. 46, R
  Screen Rant / ComicBook]. Before dying, an Ōtsutsuki can compress itself into this chip and embed it in a strong
  host. Over the years the data **leaks into the host's body** until the host *becomes* the Ōtsutsuki who made it
  [M ch. 46, R]. Fiction Horizon calls it "a compressed replica of their biological data" that rewrites the host's
  genetic makeup [R].
- **Two ways to come back** [M ch. 46, R ComicBook]:
  - (a) the mark: a diamond mark is embedded, then leaks slowly;
  - (b) the emergency way: a dying Ōtsutsuki too weak to make a mark **shrinks itself and crawls into a host**, like
    a parasite. This is how Isshiki took the monk Jigen, **entering through his ear** [M ch. 45–46, R].
- **The rewrite, in stages** (the anime and manga agree on the outline):
  1. Early. The mark sits on a palm: Boruto's right, Kawaki's left [M, R MAL]. Activated, it brings more strength,
     speed and jutsu power, plus **absorbing chakra-based jutsu** through the palm [M, R].
  2. Spread. On activation the pattern runs from the palm up the arm onto the face and chest: on Boruto it reaches
     the right eye; on Kawaki, the left half of the face, chest and arm [R MAL, Fiction Horizon]. A **horn** grows:
     one for Boruto, like Momoshiki's. The eye changes: Boruto's right eye shows a Byakugan-like pattern [M ch. 43;
     R ComicBook "official look" says the Kāma covers *half* the body].
  3. Takeover. The host's genes are replaced and the Ōtsutsuki's personality takes control. The host's personality
     "disappears" and the mark vanishes [R Fiction Horizon, no chapter given].
  4. Progress was described as a percentage: Momoshiki's Kāma in Boruto reached **82 %** before the Code fight, and
     Momoshiki spent the remaining **18 %** reviving Boruto [?, Fiction Horizon only].
- **Space-time.** The palm mark can change into a symbol like the horn pattern and **open a rift anywhere**. At first
  Boruto and Kawaki needed each other to do it [R Fiction Horizon].
- **Limits.** Kāma absorbs only *chakra* jutsu:
  - it can't absorb Boro's black-mist **virus**, because the virus is matter [M ch. 41, R];
  - it can't absorb Code's **Claw Marks**, which are half iron, half chakra [M ch. 72, R];
  - it can't absorb **"natural" eternal flames** (Kashin Koji's), which is how Jigen's body was destroyed [M ch. 47, R].
- **One soul, one body.** When an Ōtsutsuki is reborn through one vessel, **all its other Kāma marks vanish at once**.
  Kawaki's mark vanished the moment Isshiki manifested through Jigen. Amado tested this on purpose and called it a
  safety feature against duplicate personalities. It means a freshly resurrected Ōtsutsuki *can* be killed for good
  [M ch. 47, R ComicBook].
- **Bad vessels.** An unsuitable host usually dies of seizures. A rare survivor gets **"White Kāma"**: no space-time,
  no absorption ("can't receive the soul"), but other Ōtsutsuki traits. This is Code [R Fiction Horizon, Epicstream;
  M ch. 55–60].
- **Kara's vessel program.** MyAnimeList's Kawaki profile (citing the Naruto wiki) says Kawaki was one of **fifteen
  children** grown in **artificial wombs**: the first thirteen died, and he was among the last attempts [?, MAL only].
  Kawaki was bought from an abusive father by Jigen [M, R MAL] and taken to the lab "where he met Amado".
- **Jigen's body decays.** Jigen was a poor host chosen at random [M ch. 46, R]. The body could hold Isshiki's full
  power only briefly. One source says that once Isshiki fully emerged he had about **a day** to live; Baryon Mode then
  drained him to **under ten minutes** [M ch. 52, R ComicBook; the one-day figure is ?].
- **Re-implantation (Amado).** After Isshiki's death Kawaki lost his mark [M ch. 59 era, R]. Amado secretly
  **rebuilt it while replacing Kawaki's right arm** [M ch. 65–66, R Geekiary/ComicBook] as "a Karma that's purely a
  weapon" with Isshiki's techniques but (presumably) no Ōtsutsuki inside [M ch. 65–66, R; "presumably" is ?]. In TBV,
  Kawaki's palm also carries **Akebi's Kāma**: Amado's dead daughter's genetic data and memories [TBV ch. 5, R
  ComicBook; TBV ch. 36, R Nux].
- **Momoshiki in Boruto.** After the Rasengan in the film, the dying Momoshiki brands Boruto [F; A ep. 65; M via the
  WSJ issue cited by Wikipedia]. He possesses him against Boro (ch. 43) and stabs Sasuke's Rinnegan (ch. 54) [M, R
  Wikipedia]. Boruto asks Kawaki to kill him; Kawaki punches a hole through his chest [M ch. 66]. Boruto then comes
  back, revived by Momoshiki's remaining Kāma [M ch. 67, R]. In TBV, activating Kāma gives Momoshiki an "opening", so
  Boruto avoids it [TBV ch. 36, 38, R].

### Crazy canon (keep it)
- A god's whole genome fits in a **tattoo on your palm**, and it **eats you from the inside** over years until you
  *are* him.
- The emergency revival: the god **shrinks to the size of an insect and crawls in through the host's ear**.
- **Fifteen children grown in artificial wombs** for one vessel; thirteen died [?].
- Resurrect through one host and **every other host's mark disappears at the same instant**.
- The failed vessel who survived gets the **white, crippled** version of the curse.
- A dead girl's genome and memories (Akebi) ride along in someone else's palm as a **second Kāma** [TBV].
- Momoshiki revives the boy he is eating, because he needs the body intact.

### Visual spec
- **The mark (dormant).** A small diamond (rhombus) about 4 px on a 16 px palm, black line-work, centred on the palm:
  Boruto right hand, Kawaki left hand. Kawaki's is a fuller diamond; Boruto's has small accent strokes [mem].
  Colour `#141414` lines on skin.
- **Activated spread** (frame by frame, about 1.5 s = 30 ticks):
  - t0: the palm diamond brightens. The glow is a NOIRM proposal: Boruto `#5EC8FF` cyan, Kawaki `#E0464B` red per
    MAL's "glows red".
  - t5: thin black lines race up the forearm in parallel angular strands (no curves: Kāma is geometric, unlike the
    Curse Mark's flame dots).
  - t15: the strands pass the shoulder; diamond and triangle cells open along them.
  - t20: they reach the neck and face. Boruto: right cheek to the right eye. Kawaki: left cheek to the left eye.
  - t25: the eye changes. Boruto's right eye gets a white-blue patterned iris; Kawaki's sclera darkens (the sclera
    changes when he uses Sukunahikona [R Geekiary ch. 66]).
  - t30: **horn**. One short, cone-shaped horn on the head, 2×2×4 px, ivory `#EDE6D6`, on the forehead hairline,
    side of the mark [M ch. 43].
- **Size against the body.** At full spread it covers one half of the body (arm, chest half, face half) [R].
- **Space-time gate.** A vertical black ellipse about 2 blocks tall, with a thin white rim `#F2F2F2` and the
  palm-mark symbol drawn in its centre while it opens (6 ticks).
- **Sounds (proposal).** A low glassy chime when the palm activates, a fast dry crackle as the lines spread, a soft
  bone-creak for the horn.
- **Look-only references:** search "Boruto Karma activation manga panel ch 43", "Kawaki karma mark spread".

### NOIRM fit
- **Data:** a new `Kama` sub-object in `ShinobiData`, or in `DnaData`, which already lists lineages. Fields: source
  Ōtsutsuki, progress 0–100 %, kind (true, white or weapon), awakened stage.
- **The progress meter copies `HashiramaCells` takeover.** It already has a 0–100 takeover that grows per minute
  against a hold made from CTL and WIL, staged skin changes at 25/50/75, a death or transformation at 100, and the
  **limiter seal** that pauses it (`LimiterSealItem`). Kāma reuses that skeleton. At 100 % the player is overwritten:
  an Ōtsutsuki boss spawns in their place, or they lose control, and the owner chooses which.
- **The skin layer is like `CurseMarkLayer` and `CellsLayer`.** A Kāma pattern layer that creeps with progress, seen
  by everyone.
- **Absorption** plugs into `JutsuCaster` / `JutsuClash`: a palm-up stance that eats chakra projectiles (not physical
  ones, not "natural" fire), like canon.
- **Gates** reuse `SpaceTimeFx`, `SpaceTimeDraw` and the Hiraishin jump code for the rift.
- **Downed:** canon's "Momoshiki revives Boruto" fits the downed system as a one-time revival that costs progress
  (+18 %).
- **Who:** Kara NPCs, an Ōtsutsuki encounter, and the player only through a rare event (the dying Ōtsutsuki brands
  you) or Amado's lab.

---

## Kawaki's body: the engineered vessel

### What canon says
- **Origin.** Kawaki was bought by Jigen from an abusive father [M, R MAL] and was the vessel candidate who survived
  Kara's program [? MAL "15 children"]. He wears Kara's Roman-numeral tattoo **IX** under his left eye [M; R CBR, MAL].
- **No chakra of his own.** In ch. 52 Kawaki "has no chakra himself". Naruto had been feeding him chakra through
  Kawaki's **prosthetic arm**, and Isshiki used that link to find him and summon him [M ch. 52, R ComicBook].
- **A "scientific ninja tool body".** When Delta reveals her modified eyes and legs, Boruto says "just like Kawaki!"
  [M, R ComicBook 2019], so canon groups Kawaki with Kara's cyborgs. Every Kara member carries Scientific Ninja Tools
  built by Amado, including a **regeneration core** [M ch. 42, R]. Kawaki said the tools are what lets Kara heal.
- **Shape-changing limbs: canon's explanation.** Wikipedia's Kawaki article says he was "heavily modified with
  **microscopic Shinobi-Ware implanted in his body**, giving him the ability to **alter his physiology for combat**"
  [R Wikipedia, which summarises the manga]. So the morphing is **scientific ninja tools at a microscopic level**
  (nanomachine-like). The Kāma powers it with Ōtsutsuki chakra and lets him absorb jutsu. Canon moments:
  - ch. 24 ("Kawaki"): Garo comes for "the vessel", and Kawaki kills him with the Kāma, then passes out [M, R
    Wikipedia chapter list];
  - ch. 39 ("Proof"): his **prosthetic hand breaks off and works again** [M, R Wikipedia];
  - a "transformed arm" punches through Boruto [M ch. 66];
  - Kāma "appendages" grab Amado [TBV ch. 17].

  Treat the forms as **blades, spikes, a giant fist or hammer, bars and claws growing out of the forearm, in black
  Kāma-patterned flesh** [mem for the full catalogue; check panel refs]. The pierce is confirmed [M ch. 66].
- **The vessel batch.** Wikipedia: Kawaki and **13 other children and teenagers** were experimented on and given a Kāma
  mark by Jigen [R Wikipedia]. MAL says 15 children, 13 dead [?]. Either way, Kawaki is the only full success and Code
  the surviving failure.
- **Killing Isshiki.** Kawaki tricks Isshiki with a **Shadow Clone** and finishes him [M ch. 52–55, R Wikipedia].
- **Pain tolerance.** Raised under abuse and Kara experiments; he fights through wounds that stop other people
  [M characterisation, mem].
- **What he lost when Isshiki died.** The mark and every power that came with it [M ch. 59, R ComicBook "the loss of
  his mark"].
- **Amado's rebuild** [M ch. 65–66]:
  - a new right arm;
  - a weaponised Kāma with Isshiki's **Daikokuten** (store things in another space; Jigen's version drew out
    chakra-stealing **rods** and **giant blocks**) and **Sukunahikona** (shrink what he looks at);
  - power "about the same level" as before.

  Code asks whether Amado is making "a second Isshiki" [M ch. 66].
- **Two Blue Vortex.**
  - Ch. 5: Akebi's Kāma is on his palm [R].
  - Ch. 17–18: he demands Amado "draw out all my powers"; first power-up [R ComicBook, Kyodai].
  - **Ch. 35, the attack/defence setting.** Kawaki's body has an **offence/defence split**:
    - day to day: **100 % defence**, so that "even if caught from behind, he will never die";
    - in battle: **85 % attack / 15 % defence**;
    - Kawaki demands **100 % offence**, and Amado agrees, switching "instantaneously".

    The switch is a **Scientific Ninja Tool toad on his body**, which Amado can change remotely. Against Mamushi,
    Kawaki **"overheated" and shut down** mid-fight, and the 15 % defence is what kept him alive [TBV ch. 34–35, R
    ComicBook + Anime Explained, both quote it].
  - Ch. 38: Kawaki holds Naruto and Hinata, unconscious, inside the **Daikokuten** space and visits them there
    [TBV ch. 38, R Nux; single source].
  - Ch. 36: in Kashin Koji's futures, Jura kills Kawaki "in most" of them [R].
- **Look.**
  - Height 157 cm, 183 cm after the time-skip [R MAL].
  - Grey eyes.
  - Bushy black hair with shaved **blond** sides [R MAL]. The hair goes from spiky (ch. 1) to flat with a few
    downward strands after the first power-up (TBV ch. 18), spiky again with the blond sides showing (ch. 24), then
    flat and greasy after the overheat (ch. 36) [R Kyodai].
  - IX tattoo under the left eye; piercings over the right eyebrow; stud earrings [R MAL].
  - Part 1 outfit: green shirt, blue sleeveless vest with a grey-striped collar, dark trousers, studded belt [R MAL].

### Crazy canon (keep it)
- Grown in an artificial womb; one of the last of fifteen tries [?].
- A boy with **no chakra at all**, run on someone else's chakra piped through his **robot arm**.
- A body with a **dial**: 100 % defence means he cannot die from a surprise hit; turn it to 100 % offence and he
  **overheats and shuts down**.
- The dial is a **toad gadget living on his body**, and his scientist can turn it remotely.
- He keeps his adoptive parents, unconscious, **inside a pocket dimension** to protect them.
- The scientist rebuilt a god's curse **without asking**, while fixing his arm.

### Visual spec
- **Base:** the player model. Black hair with shaved blond sides (`#1C1C1E` top, `#C9A65A` sides). IX tattoo, 1×2 px,
  under the left eye, `#2A2A2A`. Right eyebrow piercings: 2 grey pixels `#B8BCC4`.
- **Prosthetic right arm (after ch. 65)** [mem for its look]: matte dark grey `#3A3D42`, thin panel lines `#24262A`,
  cool edge highlights `#7E8794`. It has the Kāma diamond on the palm.
- **Limb weapon forms** (each grows from the forearm in 6 ticks, black flesh `#121214` with faint diamond cells
  `#2E2E33`):
  - **blade**: a single 10 px edge past the fist;
  - **spike cluster**: 3–5 cones around the forearm;
  - **hammer fist**: a fist the size of a block;
  - **rods**: 1×1×12 px black chakra rods thrown from the palm (Daikokuten);
  - **cube**: a 2×2×2-block black cube dropped from above, then grown from tiny (Daikokuten + Sukunahikona).
- **Transformation, frame by frame:**
  - f0: the arm locks;
  - f2: the skin splits along the Kāma lines (no extra blood);
  - f4: black mass pushes out;
  - f6: the final shape;
  - reverting takes 4 ticks with a wet snap.
- **The offence/defence dial:** a small green toad clinging to the back of the shoulder (`#6E9B4A` body,
  `#2D3B21` spots), 3×2×3 px. Its eyes glow `#FF5533` at 100 % offence. Overheat: steam puffs and the toad goes red.
- **Sounds (proposal):** a meat-and-metal creak for limb changes, a rising whine as offence goes up, a falling dead
  click at shutdown.

### NOIRM fit
- **Limb weapons are a stance set** in `combat/` (`CombatMove` JSON under `data/noirm/combat/moves/`): a "Kāma arm"
  substance with blade, hammer and spike moves, like a weapon style without an item.
- **The dial** is a new player value (`BodyMod` sub-object): a slider for attack share against defence share. At
  100 % defence, a hit from behind can't kill you (it puts you into the downed state); at 100 % offence, more damage
  plus an **overheat meter** that ends in a forced shutdown, like canon. That ties into `Downed`.
- **The prosthetic arm** ties into `gore/SeveredLimb`. Losing an arm in NOIRM could, for the first time, have a cure:
  Amado's prosthetic (canon: Kawaki, Naruto, Ao). Today only Hashirama cells regrow limbs (`WAVE_DNA.md`).
- **Daikokuten storage:** a small personal pocket dimension. It could even hold a downed ally safely, like Naruto and
  Hinata.

---

## Amado: the Kara scientist

### What canon says
- **Who he is.** Kara's head of research (an Inner) and the maker of its Scientific Ninja Tools, cyborgs and clones
  [M, R CBR, Epicstream]. Kara's members all carry his tools [R CBR].
- **His daughter.** Akebi died **12 years before** of an illness no doctor could cure [M ch. 75, R ComicBook].
  - He cloned her. The clone had her **voice, looks and memories** but was "a completely different person"; she
    became **Delta** [M ch. 75, R].
  - His real goal in joining Kara was the Ōtsutsuki **power of resurrection**: Kāma, to bring Akebi back [M ch. 75].
  - In TBV he keeps an **Akebi clone body** in his lab and asks Kashin Koji whether any future shows Kawaki
    transferring Akebi's Kāma into it. Koji says no [TBV ch. 36, R Nux, Kyodai].
- **Defection.** He left Kara for Konoha (asylum in exchange for information) around ch. 52–53 [M, R ComicBook TBV
  recaps "sought asylum"]. He is a "full member of the village" by ch. 75 [R].
- **His own body.**
  - He remodelled **his own eyes** with Scientific Ninja Tools: transformation jutsu can't copy complex tech, so no
    impostor can pass as him [M ch. 57, R ComicBook].
  - Code's **limiters** can only be removed by Amado's **voiceprint plus an iris scan** [M ch. 57].
  - He removes them in ch. 71 [M, R].
- **His inventions:**
  - **Delta.** A full cyborg built on Akebi's clone body:
    - modified eyes that **absorb jutsu** "like Momoshiki" and fire an **eye beam that overrides regeneration**;
    - modified legs; limbs that turn into weapons;
    - enhanced strength (one punch made Naruto bleed);
    - **self-destruct** [M, R ComicBook 2019; Epicstream for the beam and self-destruct].
  - **A new Delta, codename "Bronco".** A new model kept in a pod in Konoha, built "to protect the Hidden Leaf",
    with the same power and personality and some visual changes. Shikamaru opens it against Code [M ch. 68, R
    ComicBook].
  - **Kashin Koji.** A **clone of Jiraiya** [M ch. 47]:
    - toad summoning and Sannin techniques;
    - "natural" eternal flames that Kāma can't absorb [M ch. 47];
    - Prescience ("Ten Paths"): he sees **possible futures** in "compulsory updates" at random times [TBV ch. 36].
  - **Eida and Daemon.** Cyborgs frozen in **cryogenic sleep**. Code freed Eida [M ch. 57]. Their powers are
    **Shinjutsu from Shibai Ōtsutsuki's remains**, and Amado gave them unknowingly [M ch. 75, 79; R]. See the
    Shinjutsu section.
  - **Code's limiters** (with Jigen) [M ch. 57].
  - **Kara's regeneration cores** [M ch. 42].
  - **Kawaki's rebuilt arm and weaponised Kāma** [M ch. 65–66].
  - **Kawaki's attack/defence toad** [TBV ch. 35].
  - **Scientific Ninja Tool toads** that change size, over which he has "complete control" [TBV ch. 35].
  - **Pills** that gave Boruto partial control back from Momoshiki [M ch. 66, R Geekiary].
  - A **shutdown code**, a spoken phrase that knocks Kashin Koji out [TBV ch. 35]. (TBV ch. 18: "Amado activated his
    shutdown code and escaped" [R search snippet; ?].)
- **Methods.**
  - He does not ask consent: he rebuilt Kawaki's Kāma without telling him [M ch. 65–66].
  - He calls a forced **ultrasound brain procedure** on the restrained Kashin Koji, to make his future-updates come
    faster, "**parental love**" [TBV ch. 36].
  - He uses jutsu-sealing restraints and a lab.
  - He trades information for safety.
- **Look** [mem]: a thin older man with long grey-black hair tied back, round glasses, stubble and a cigarette, in a
  long coat. TBV adds **striped trousers like Kawaki's** [R Kyodai] and new studded gloves [R Kyodai, speculation on
  what they do].

### Crazy canon (keep it)
- He cloned his dead daughter and got a **stranger with her face and memories**, then turned her into a combat
  cyborg.
- He cloned **Jiraiya**, a dead legend, and gave the clone an off switch spoken as a **code phrase**.
- Kill switches in everything he builds: voice and iris locks, shutdown phrases, a remote-controlled toad on his own
  ally.
- Forced brain ultrasound to make a prophet see further, called **"parental love"**.
- He keeps a **spare body of his daughter** waiting for a soul.

### Visual spec
- **Amado** (NPC; hex proposals):
  - hair `#4A4A52` with grey streaks `#8C8C94`;
  - round glasses with a faint cyan glint `#7FE3FF` when the eye tech "reads" something;
  - a long olive lab coat `#6B6A4A`; striped trousers `#2C2C30` / `#9A9AA0`;
  - a cigarette ember `#FF7A2E`.
- **Delta** [mem]:
  - a woman; long hair `#E7D0A8` (pale gold); a visor or sunglasses over modified eyes;
  - a dark bodysuit `#2A2633` with a cut-out cape;
  - the eye beam is a 1-px-wide line, white core `#FFFFFF` and pink edge `#FF6FB5`, with a 4-tick charge
    (the eyes glow first).
- **"Bronco" pod:** an upright 1×1×2 capsule, white shell `#E8ECEF`, frosted window `#9FD6E8`, vents.
- **Kashin Koji:**
  - a tall man in a long dark cloak and a **tengu-like mask** [mem];
  - his eternal flames are orange-white `#FFD27A` with a red base `#E03A1E`, and burn without smoke.
- **Sounds:** lab hums, a pod hiss, a clipped spoken "shutdown" phrase sound (synthesised, not words).
- **Look-only refs:** "Amado Boruto", "Delta Boruto eye beam", "Kashin Koji mask".

### NOIRM fit
- **Amado as a master** (`master/`) or a lab NPC, a Boruto-era cousin of Orochimaru: the **science** path where
  Orochimaru is the **occult** path. He fits the `orochimaru/` hideout pattern (`Hideouts`, `CellStudies`, `Subject`)
  and the gene lab (`dna/GeneLab*`).
- **His trades** become a menu: prosthetics, regeneration cores, limiters, the dial, Kāma reconstruction, clones.
  Each has a cost (ryo, samples, a favour, a hidden kill switch he keeps).
- **Clones** fit `dna` samples: clone a sampled ninja into an NPC (Delta, Kashin Koji) with the original's techniques
  and **not** their personality.
- **Kill switches** are a world hook. Amado (or a rival scientist) can shut down a modified player once, with a code
  phrase, unless they pay to have it removed.

---

## Kara: Jigen and Isshiki, the Inners and the Outers

### What canon says: structure
- "Kara" is said to mean **husk** or **shell** [R CBR]. It was teased in ch. 14 by the Mujina bandits' leader, and
  appears in ch. 15 in a dream-like meeting space [R CBR].
- **Inners** know the full plan and carry Roman-numeral face tattoos; **Outers** help without knowing it [R CBR,
  Epicstream]. Kawaki is **IX** [M; R].
- All of them carry Amado's Scientific Ninja Tools and a **regeneration core** that must be destroyed to kill them.
  "The bigger the member, the more powerful" [M ch. 42, R ComicBook].

### Jigen and Isshiki
- Isshiki came to Earth as **Kaguya's partner**; she betrayed him and nearly killed him. He shrank, entered Jigen
  through his ear, and slowly absorbed the monk [M ch. 45–46, R Screen Rant].
- **Sukunahikona:** shrinks any non-living thing (and himself) and restores it at will; in his full form, **just by
  looking**. His right eye has a patterned Byakugan-like dōjutsu with **eight crossing spokes and a pupil** [M ch. 47,
  R ComicBook; ? for the spoke detail].
- **Daikokuten:** stores things in a timeless space and draws them out: black **chakra rods** and **giant cubes**
  [M, R ComicBook ch. 66 "villain ties"].
- **Vessel decay:** Jigen's body couldn't hold him [M ch. 46]. Kashin Koji burned it with flames Kāma can't absorb,
  forcing Isshiki out [M ch. 47]. Baryon Mode drained his remaining life [M ch. 52–54].
- **Look** [mem]: Jigen is tall, with tied hair and a monk's robe. As Isshiki in the full form, the hair goes white,
  a horn-like crest grows, and the right eye carries the dōjutsu.

### The Inners
- **Boro** [M ch. 41–43; A ep. 207]:
  - a huge cult-like brute [R Epicstream];
  - his body makes a **black-mist virus** that saps strength, which Kāma can't absorb; his own **blood carries the
    antibodies**, and Team 7 make an antidote from it [M ch. 41];
  - he **regenerates** from a **core he moves around his body with hand signs**, surviving half his body and his head
    blown off [M ch. 41–42];
  - Sarada's Sharingan finds the core and her Chidori destroys it; without it his tools run wild [M ch. 42–43]:
    - manga: an "Akira"-style **mass of swelling flesh**;
    - anime: a **kaiju-sized, octopus-like monster** [A ep. 207].

    Then possessed Boruto disintegrates him [M ch. 43].
  - He also uses Fire, Earth and Water and combines them [R Epicstream].
- **Delta:** see Amado.
- **Victor** [M, R Epicstream]: an elderly ex-shinobi who **regrows severed limbs instantly**, can **grow two giant
  arms**, and uses five natures. He ran a Kara weapons factory [mem]. Killed by Kashin Koji [R CBR].
- **Deepa** [A only, ep. 166 "Kara Actuation" arc]:
  - an anime-original member, an Inner or an "intern" (sources disagree);
  - he takes in **carbon** and bonds it super-densely into armour that turns his skin **black and reflective**, like
    metal or stone;
  - he blocks a katana bare-handed, his fingertips turn into **talons**, and he throws carbon projectiles [R
    ComicBook, Fiction Horizon].
- **Code** [M ch. 55 on]:
  - Isshiki's **White Kāma** vessel, a failed vessel who survived [R Epicstream];
  - Isshiki gave him a dying mission to take his place [R ComicBook];
  - his **limiters**, set by Amado and Jigen, needed Amado's voice and iris to remove; they came off in ch. 71 [M].
    One source says his power "barely increased" [R; ?];
  - **Claw Marks:** see "Claw Marks, Claw Grimes and the God Trees" below;
  - he lost an eye and later a hand [R]. In TBV, **new bone grows from the lost hand** and pulls out Boruto's marker
    pins (or a mechanical hand does: sources differ) [TBV ch. 36];
  - his **prosthetic arm** bursts into flames at the end of TBV ch. 39 [R GameRant].
- **Eida and Daemon:** see Shinjutsu. Code freed them. Daemon is Eida's younger brother and "white knight" [M ch. 59;
  R].
- **Kashin Koji:** see Amado.

### The Outers
- **Ao** [A eps. 182–186; M]:
  - formerly Kirigakure ANBU and the Fifth Mizukage's right hand [R Republic];
  - in the Third War he took a **Byakugan** from a Hyūga he had beaten [R Republic];
  - in the Fourth War he was left nearly dead with his **limbs lost**; Victor and Kashin Koji gave him **prostheses**
    and weapons, and Kara "gave his life meaning" [A ep. 186, R Legião + Republic];
  - in the anime he is a **cyborg** whose prosthetic arm and leg came from Katasuke's research (Katasuke was under
    Ao's genjutsu) [A ep. 182, R Geekiary];
  - killed by Kashin Koji [M, R CBR].
- **Garo**: an Outer whose **arms fire blasts** from built-in tools (manga), a wrestler in the anime [R Epicstream].
  Killed by Kawaki [R CBR].
- **Bug**: an Outer who later becomes the God Tree **Mamushi**'s base [TBV, R Beebom].

### Crazy canon (keep it)
- A cult whose members carry a **heart-like core** that crawls around inside them; kill the core or they keep coming
  back without a head.
- Boro's body **brews a plague** and his blood is the cure. Pull out his core and he **swells into a mountain of
  meat**.
- A god living in a monk, having entered **through his ear**.
- An old man who regrows limbs on the spot and sprouts **two extra giant arms**.
- A retired war hero with a **stolen Byakugan** and a robot arm and leg.
- The failed vessel grows **bone out of his stump** to make a new hand.

### Visual spec
- **Kara cloak** [mem]: long, dark (`#1B1A21`), high collar, a pale rim `#D8D4CC`, the Roman numeral on the face in
  black.
- **Regeneration core:** a fist-sized glowing node under the skin, pulsing `#C8FF5A` (proposal), that slides under
  the skin between hits; seen only with Sharingan or Byakugan (`ByakuganVision` / `EyeEffects`).
- **Boro's black mist:** a slow, low cloud `#1E1B22` with greenish flecks `#4F6B3A`. On contact a "virus" status:
  weakness, chakra regen down.
- **Boro's runaway form:** the model swells over 3 s to 3× height. Extra limbs bud from the back like octopus arms
  (8 tentacles, each 6 segments, spring-driven like `client/snake` and the `CreatureRig` tails). The skin colour of
  the base model is kept; stretched seams `#8E3B3B` are drawn as lines, not blood.
- **Victor's extra arms:** two 1.5× arms burst from the shoulder blades (6 ticks), grey-brown `#7A6A5A`.
- **Deepa's carbon skin:** a glossy black `#111114` overlay with a blue-white specular `#9DB4D6`. The fingertips
  become 3-px talons.
- **Code's Claw Marks:** see "Claw Marks, Claw Grimes and the God Trees".
- **Sounds:** core heartbeat (low thump at 72 bpm, faster when hurt); mist hiss; meat-swell groans; carbon
  clink-crackle.

### NOIRM fit
- **Kara as a world faction** (`add-encounter` skill): Inner squads with cores, cloaks and numerals. The core is a
  **weak spot** the Byakugan and Sharingan can see (`ThreatSense`, `XRayScanner` already exist).
- **Boro** is an ideal **body-horror boss** with phases (`MasterBoss` / `OrochimaruBoss` patterns): mist and regen,
  then core hunting, then runaway form.
- **Ao** is the model for "a ninja with a stolen eye plus prosthetics", which `EyeSurgery` and `MangekyoTransplant`
  can express. A Byakugan transplant onto a non-Hyūga is canon here.
- **Victor's limb regrowth** works like the Hashirama cells' limb regrowth (`WAVE_DNA.md`), and adds giant arms.

---

## Scientific Ninja Tools

### What canon says
- **The Kote** (gauntlet) [M ch. 1–4; F; A eps. 55–62]:
  - Katasuke's gauntlet holds **pre-written jutsu on scroll cartridges** and fires them **without the wearer's own
    chakra** [R ComicBook];
  - Katasuke asks Naruto to allow it in the Chūnin Exams and is refused [M ch. 1];
  - Boruto **cheats** with it: water and lightning against the Senka triplets (ep. 57), Purple Lightning against
    Shinki (ep. 61);
  - Naruto disqualifies him [M ch. 4; A eps. 55, 61; F];
  - it is **useless against Momoshiki** [A ep. 62].

  In the film, Katasuke's tool **restores Momoshiki's chakra** by accident [F, R Wikipedia].
- **USB scroll.** Katasuke found a way to **upload digital data into an ink-and-paper scroll**; Konohamaru uses one
  [M, R ComicBook 2017].
- **Naruto's prosthetic arm** (anime): a prototype that **absorbs and neutralises jutsu but can't fire them back**.
  The idea came from Momoshiki's palm eyes [A ep. 181, R ComicBook 2021]. (Naruto's original replacement arm is the
  Hashirama-cell bandaged arm from the end of *Naruto*; that is R2's side.) **Sasuke** never took a prosthetic: he
  stays one-armed [mem].
- **Kara's tools:**
  - regeneration cores [M ch. 42];
  - Boro's virus generators [M ch. 41];
  - Delta's eye absorbers and beams [M];
  - Garo's arm cannons [M, R];
  - Ao's prosthetics and stolen-eye integration [A eps. 182–186];
  - Amado's eye upgrades [M ch. 57];
  - toads [TBV ch. 35].
- **Mecha-Naruto.** Two different things share the name, and neither is confirmed by the sources read here:
  - a **Naruto-shaped robot** in a Boruto anime filler episode (the Hidden Leaf science arc) [mem; ?];
  - the robot "Mecha-Naruto" ("Mechanical Naruto") from the *Naruto* anime filler era [mem; ?].

  Either way it is **anime-only** and low priority. See "Gaps to check".
- **Sumire joins the Scientific Ninja Weapons Team** to work with Nue [A ep. 103].

### Crazy canon (keep it)
- **Jutsu on a cartridge**: anyone can throw a nature they never trained, until they're caught.
- **Digital data written into a paper scroll.**
- A prosthetic arm that **eats jutsu**, copied from a god's eyes.
- The scientist's gadget **revives the god** it was meant to kill.

### Visual spec
- **Kote:**
  - a forearm gauntlet, steel-grey `#7C838C` with a black grip `#202226`;
  - a cylindrical **cartridge chamber** on top (2×2×3 px) that rotates;
  - **scroll cartridges** are tiny rolled scrolls with a coloured band per nature: fire `#E0502A`, water `#3B8DE0`,
    lightning `#A98BFF` (Boruto's "Purple Lightning"), wind `#7ED67E`, earth `#B08A4E`.
- **Firing**, frame by frame:
  - f0: the chamber clicks round;
  - f2: the band colour flashes on the knuckles;
  - f3: the jutsu leaves the fist;
  - f5: the spent cartridge ejects as a smoking paper curl.
- **Sounds:** mechanical click-click; puff of paper; a slight digital chirp.
- **Prosthetic arm:** a white-and-grey segmented arm (`#E6E8EA` / `#8E949A`) with a palm intake ring (a blue glow
  `#6FD3FF` when it absorbs).

### NOIRM fit
- **The Kote is an item**: a gauntlet plus cartridge items made at a new **tool bench** (`workshop`-like UI,
  `WorkshopScreen` exists). A cartridge stores one jutsu definition from `data/noirm/jutsu/` and casts it chakra-free
  through the existing behaviours (`JutsuBehaviors`).
- **Canon drawback built in:** in an exam or spar (`mission/Exams`), using it is **cheating**. If seen, you are
  disqualified and lose respect, as Boruto was.
- **Prosthetic arm:** an Amado-made or Katasuke-made limb for players who lost an arm (`gore/SeveredLimb`), with a
  palm absorb-block.

---

## Shinjutsu and Ōtsutsuki genetics

### What canon says
- **Evolution through chakra fruit.** An Ōtsutsuki plants a God Tree. When it absorbs all life on a planet it forms a
  **chakra fruit**: "colossal energy and genetic information". **Eating fruits makes them evolve** [M ch. 75, R
  ComicBook]. Momoshiki and Kinshiki wanted a fruit for immortality [F, R Wikipedia].
- **Shibai Ōtsutsuki** [M ch. 75]: ate many fruits over millennia, cheated death through repeated Kāma rebirths, and
  evolved past having a body: **godhood** [R ComicBook].
- **Shinjutsu.** "Godly techniques" that Shibai manifested. Amado unknowingly gave them to his cyborgs through
  **Shibai's remains**:
  - Eida: Charm and Omnipotence; Senrigan sight;
  - Daemon: a rebound;
  - Code: some sources say his Claw Marks too.

  [M ch. 75, 79; R; the Code link is ?]
- **Eida** [M ch. 57, 75, 79]:
  - **Charm**: almost anyone who sees her falls for her, **except Ōtsutsuki and blood relatives** [M ch. 58, R
    Wikipedia]. Sarada and Sumire are also unaffected [R];
  - **Senrigan**: sees and hears anything, anywhere, in the present or the past within her lifetime [R];
  - **Omnipotence**, the top Shinjutsu, "the will to make anything real": it rewrites the memories of everyone
    linked by chakra to fit a new reality. She can't control it; it makes her subconscious wishes come true [M
    ch. 79, R ComicBook];
  - in ch. 79 she **swaps Boruto's and Kawaki's lives**, so the world remembers Kawaki as Naruto's son and Boruto as
    the traitor [M ch. 79];
  - **immune:** Boruto, Kawaki, Eida, Daemon (the rewrite) and Sarada, Sumire (the Charm) [M ch. 79]. Still active in
    TBV ch. 1 [R].
- **Daemon** [M ch. 59 on; A ep. 288]: a child-looking cyborg. **Any attack on him rebounds onto the attacker**: a
  guard who tries to cut off his head loses his own [R ComicBook]. Epicstream says it "returns an attack by touch"
  [R].
- **Momoshiki and Kinshiki** [F; A eps. ~58–65; M ch. 4–10]:
  - Momoshiki: a pale, androgynous man with a Byakugan and a **Rinnegan in each palm**, which absorb ninjutsu and fire
    it back [F, R Wikipedia]. He has "no jutsu of his own" and must absorb others' [A, R ComicBook].
  - Kinshiki: his huge companion, the "fuel".
  - When cornered, Momoshiki **turns Kinshiki into a chakra fruit or pill and eats him**:
    - film: a "makeshift **red pill**";
    - anime: a fruit.

    He gains a **third Rinnegan on his forehead**; the anime form is **covered in black**. He grows to Kinshiki's
    size and keeps his speed [F; A eps. 64–65; R Wikipedia, ComicBook].
  - The film's design differs (it is often described with redder skin) from the anime and manga [R ComicBook 2018].
  - He brands Boruto as he dies [A ep. 65].
- **Urashiki** [A only, Time Slip arc, ~eps. 128–136]:
  - a chakra **fishing rod** whose line and hook pierce defences and pull a target's chakra into his **gourd**; he
    then copies their techniques;
  - Byakugan and Rinnegan;
  - he uses the relic **Karasuki** to go back in time and steal Kurama from young Naruto;
  - destroyed by the Parent and Child Rasengan [R search summaries; ?].
- **Kaguya** (Naruto era, R2's side). In the Boruto frame she is Isshiki's partner who betrayed him and planted
  Earth's tree [M ch. 45–46].
- **Horns as evolution markers.** Ōtsutsuki show horns as they grow in power:
  - Kaguya's are two horns hidden in her hair;
  - Momoshiki has one horn on each side of the brow, Kinshiki two big ones;
  - Isshiki shows a crest;
  - **Kāma hosts grow one** at the takeover stage;
  - the Ten-Tails-born **Jura** carries the Ōtsutsuki look.

  [M/F, pattern from the designs; mem for counts]

### Crazy canon (keep it)
- A god species that **eats planets**, condensed into a fruit, and **evolves by digestion**.
- Momoshiki **turns his own partner into a pill and swallows him**, then grows a third eye on his forehead.
- A god's corpse is **lab material**: Amado puts slices of Shibai into children, and one of them can **rewrite
  everyone's memories** without meaning to.
- A boy you can't hurt, because whatever you do to him **happens to you instead**.
- A time-travelling god who **fishes for chakra** with a rod and stores it in a gourd.

### Visual spec
- **Ōtsutsuki base:**
  - skin `#F3EEE8`, hair `#F5F5F2`;
  - eyes: Byakugan white-violet `#E9E6F5` with pale veins;
  - Rinnegan: concentric rings in lavender `#B59BD9` on `#E5DDF2`;
  - horns: ivory `#ECE5D4`;
  - robes: white `#F4F1EA` with black accents.
- **Palm Rinnegan:** a ringed eye 3×3 px on each palm. It opens when absorbing: lids part over 4 ticks, rings glow.
- **Kinshiki to fruit, then Momoshiki** (anime, frame by frame, about 2 s):
  - f0: Kinshiki kneels;
  - f5: his body glows and **shrinks** into a red-orange fruit or pill (`#D8422E` with gold seams `#F2C14E`), the
    size of a fist;
  - f15: Momoshiki eats it;
  - f20: black patterned skin crawls over him (`#151318` with violet lines `#7B5BB6`);
  - f30: the **third eye** opens on the forehead (Rinnegan);
  - f40: he grows to 1.6× size; his hair spikes.
- **Charm:** a faint pink haze `#FFB3D9` around Eida's model, and hearts as a tiny particle (stylised).
  **Omnipotence:** a world-wide white flash with a page-turn sound; NPC memories change.
- **Daemon's rebound:** the hit's VFX mirrors onto the attacker with a glassy chime and a white outline flash on
  Daemon.
- **Urashiki's rod:** a pale chakra line `#BFE9FF` with a hook. The gourd is a tan `#C9A56B` bottle at the hip.

### NOIRM fit
- **Chakra fruit is an endgame item:** a God Tree boss drops it, or a world event grows it. Eating it is a permanent
  evolution step (stat jump, horn cosmetic, a Shinjutsu slot) with huge heat in the living world.
- **Shibai's remains** are a rare lab loot (`dna/DnaLoot`, `hidden_lab` tables): a **Shinjutsu implant** through the
  gene lab (`LabProcedure`), with extreme rejection odds and canon-flavoured powers. Candidates: Charm (NPC
  aggression drops), Rebound (a reflect window), Senrigan (a world map scan).
- **Palm absorption** reuses the Kāma absorb code.
- **Omnipotence** is too big for a player power. Keep it as a story event ("the world forgets"): rival or village
  memory rewrites through `living/` (`WorldHistory`, `Rivals`).

---

## Claw Marks, Claw Grimes and the God Trees (Two Blue Vortex)

### What canon says
- **Claw Marks** [M ch. 55–72; TBV]:
  - Code's marks are made of **iron from his own blood mixed with chakra**: half matter, half chakra, so Kāma can't
    absorb them;
  - only **Sukunahikona** (shrinking them) neutralises them [M ch. 72, R];
  - he can **travel through** them [M].
- **The Ten-Tails cut up.** Freed from his limiters (ch. 71), Code covers the Ten-Tails in marks and cuts it into
  pieces that take **humanoid form** and travel through the marks: "Smaller and More Useful" [M ch. 72, R].
- **Claw Grimes:** pale, tree-like humanoid monsters born from the marks [M; TBV]. A Claw Grime **absorbs a person**.
  The victim falls unconscious and is **encased in a tree, face frozen in the bark** [TBV, R Beebom, ShinobiKage].
- **Thorn Soul Bulbs (Togedama)** carry the victim's essence. When one matures and is **harvested**, a new
  **humanoid God Tree** is born: it looks like the victim and carries their chakra and abilities, but it is a
  separate, self-aware being [TBV ch. 12–18, R Beebom, ScreenRant, Bob-Toybox].
  - Knock a God Tree out and it **drops its bulb**.
  - A bulb **rots** if the tree isn't revived quickly.
  - Bulbs **revive dead trees** and are the key to **rescuing the victims** (Hidari's bulb for Sasuke; beating Ryū for
    Shinki) [TBV ch. 12, 14–15, R].
- **The God Trees** [TBV]:

  | Tree | Made from | Its target | Notes |
  |---|---|---|---|
  | **Jura** | the Ten-Tails itself, no human base [ch. 14] | Naruto (Beebom adds Himawari) | Leader. Matched and cancelled Himawari's Tailed Beast Bomb [ch. 11]. Kashin Koji: Jura kills Boruto in nearly all timelines [ch. 13]. Wants **knowledge**. Cooks food with Shikamaru in one of Koji's visions [ch. 36]. |
  | **Hidari** | Sasuke | Sarada | Hooded cloak, dark hair, a Sharingan-like left eye [R ShinobiKage]. Killed in ch. 12, reborn from his bulb. Holds Sarada in the hideout with Code [ch. 38–39]. |
  | **Matsuri** | Moegi | Konohamaru | Wood Release. Treats Konohamaru almost romantically [R Beebom]. |
  | **Ryū** | Shinki | Gaara's family | Born from a bulb Matsuri harvested [ch. 14–18; sources differ]. Presumed Magnet Release. |
  | **Mamushi** | Bug (Kara Outer) | Eida | Attacks Konoha [ch. 29]. Dies of "burning out his life" through instinct and desire [ch. 34–35]. |

- **What they want.** Each devours the people its source holds dearest: "connected to their chakra sources"
  [TBV ch. 14, R]. Devouring gives knowledge; **until that is done they cannot kill the planet** [TBV ch. 14].
  The trees lean on curiosity, and some suppress their hunger [R Beebom].
- **Powers** [R Beebom]:
  - strength, flight, fast regeneration;
  - eyes at birth (some say Rinnegan; ?);
  - control of claw marks;
  - Tailed Beast Ball;
  - **Wood Release from Ten-Tails cells**;
  - their source's techniques, with limits.

### Crazy canon (keep it)
- The Ten-Tails is **diced into people**.
- A monster eats your friend, **grows your friend's face on a tree**, and a **seed** from it hatches a perfect,
  living copy who **wants to eat the person your friend loved most**.
- The copy has a **soul-seed** you can steal, and it rots if left alone.
- Rescue means stealing the seed back.
- A god-tree that wants to **understand humans** and cooks with the enemy's strategist.
- One of them **burned himself out** chasing his own desire.

### Visual spec
- **Claw Mark:** a slashed glyph on any surface, three to five parallel jagged claw strokes about 1 block long,
  rust-black `#3A1F1A` with a dull red inner glow `#A33A2C` (iron plus chakra). Spawning: strokes rake in left to
  right over 3 ticks. Travel: the user sinks in and pops out of another mark (6 ticks).
- **Claw Grime:** a 2.5-block, thin, pale humanoid of bark and bone:
  - bark white `#DCD6C8` with grey cracks `#8A8478`;
  - **no face**, only a claw-mark slash where a face would be, `#2A1714`;
  - long fingers that end in root tips;
  - it walks hunched and twitchy (procedural gait from the `noirm-entity-animation` skill).
- **Victim tree:** a 3-block pale tree with the **victim's face relief in the trunk** (the same skin as the victim,
  flattened, eyes closed), roots spread 3 blocks.
- **Thorn Soul Bulb (Togedama):** a fist-sized thorny bulb, green-white `#C9D8B0` with dark thorns `#3C4A2A`, pulsing
  softly. Rotting: it browns to `#6A5233` over a timer.
- **Humanoid God Tree:** the victim's player-skin colours, but desaturated toward bark-white (lerp 35 % to
  `#E6E0D2`). Thin bark seams on the cheeks and hands; pale irises. Jura: tall (1.2×), pale, ethereal, long hair; his
  whole body is "more Claw Grime than human" [R ScreenRant caption].
- **Birth from the bulb** (frame by frame, 3 s):
  - f0: the bulb splits;
  - f10: a root-bundle stands up;
  - f25: the roots knot into a humanoid;
  - f45: bark smooths into skin;
  - f60: the eyes open.
- **Sounds:** wood creaks, sap drips, a hollow whistle in the grimes' breath, a seed-pod crack.

### NOIRM fit
- **NOIRM already has "turn into a tree".** Hashirama-cell takeover at 100 % makes you a tree where you stood
  (`HashiramaCells`), and Wood Release has tree blocks and renderers (`WoodReleaseBlock`, `WoodReleaseRenderers`).
  A **Claw Grime absorption** can reuse the tree outcome: a downed player who is not carried away in time is
  "absorbed" and becomes a victim tree.
- **The God Tree enemy copies a real NPC or player.** `NinjaLook`, `SparringNinja` and `NpcJutsuSets` can clone a
  ninja's look and jutsu set. Desaturate the skin and add bark seams, and it **hunts the victim's crew mates, rival
  or clan** (`ally/`, `living/rival/`, the Lineage API) as canon's "the people they loved".
- **The bulb is a loot item and a quest:** return it to the victim tree (with a medic or sealer) to free them, or let
  it rot.
- **Code's Claw Marks:** a placeable mark used for teleport travel (`SpaceTimeFx`), immune to Kāma absorption, like
  canon.

---

## Boruto's Jōgan and Ōtsutsuki-ization

### What canon says
- **The Jōgan in the anime** [A]:
  - Boruto's **right eye** "turns white";
  - it **detects hostility**, sees chakra points and dimensional barriers, and **generates portals**;
  - in ep. 13 a light from his right eye teleports him and Sumire into another dimension [A ep. 13, R Wikipedia];
  - it is mostly shown in anime-only arcs [R ComicBook 2025].
- **In the manga** the Jōgan is **never named**. TBV ch. 29 shows a **Byakugan** in his right eye. In the Kāma state
  (from TBV ch. 36), **Momoshiki's Byakugan** sits where the lost eye was [R ComicBook 2025, Kyodai]. The writers
  call it "borrowing Momoshiki's power" [R; ?]. So for NOIRM: **[A] Jōgan, [M] a borrowed Byakugan.**
- **Kāma states** [M ch. 43, 54, 66–67]:
  - partial: the mark on the right half of the face, plus a **single horn**, plus the eye;
  - **full possession**: Momoshiki in control, Boruto with no memory afterwards [M ch. 43, A ep. 208].

  "Borushiki" (Boruto possessed) [M ch. 54–66].
- **TBV changes:**
  - Kāma use is limited because it gives Momoshiki an opening [TBV ch. 36, 38];
  - Boruto **lost his right eye** (Kawaki slashed it) [TBV, R Anime Explained ch. 35];
  - he **flies** and uses **Flying-Raijin-style teleport to chakra pins** [TBV ch. 35–36];
  - his signature attack is **Rasengan Uzuhiko** [TBV ch. 39 and earlier];
  - he carries a sword and slashes Code's face [TBV ch. 38];
  - his Ōtsutsuki presence can be sensed by Kawaki, so he suppresses it [TBV ch. 36];
  - one of Kashin Koji's futures shows "Borushiki with a fully formed horn" [TBV ch. 36].

### Crazy canon (keep it)
- A boy wearing a dead god's eye **in the empty socket** where his own eye was cut out.
- The more power he takes, the more the god **wakes up behind his eyes**.
- He dies with a hole in his chest and is **revived by the god inside him** (ch. 67).

### Visual spec
- **Jōgan (anime):** a **white-blue** iris (`#EAF6FF`, outer ring `#7FC6F0`) with a **star-like geometric pupil**;
  thin cyan lines `#56C2FF` radiate over the right eye socket while it's active [mem]. Portal: an oval of space-ripple
  with a blue edge `#4FB0FF`.
- **Kāma Boruto:** the black lines on the right side of the face, the **single horn** on the right forehead (ivory),
  the right eye in the Byakugan or Jōgan look.
- **TBV Boruto:**
  - longer, darker-gold hair `#D8B44A` hanging over the right eye;
  - a dark cloak `#22242A`;
  - a scar or empty socket on the right eye (stylised: a closed lid with a vertical scar `#7A3E3E`);
  - a sword on the back.
- **Sounds:** a thin rising tone as the Jōgan opens; a deeper second voice (Momoshiki) layered at possession.

### NOIRM fit
- **Eyes:** a Jōgan **kekkei mōra**-style eye in `dojutsu/EyeData` (like Byakugan): a hostility sense (it exists as
  `ThreatSense`), chakra-point view (`ByakuganVision`) and portal sight. It could arise from a Kāma host or an
  Ōtsutsuki-Hyūga-Uzumaki lineage (`Lineage.hasBlood`). **Canon-strict option:** anime-only, so tie it to the Kāma.
- **Possession, like the Curse Mark takeover:** `CurseMark` and `MindFight` already do a "something takes you over"
  fight scene. A Momoshiki possession reuses `MindFight` (genjutsu scene boss) when Kāma progress passes a threshold.
- **Eye loss and replacement:** the gore system plus `EyeSurgery` (a lost eye refitted with an Ōtsutsuki eye).

---

## Anime-only genetic creations

### What canon says
- **Nue and Sumire Kakei** [A eps. 11–15, 49, 100–103]:
  - a Danzō-era Root **fail-safe** built around Sumire;
  - shadowy figures need people's **negative chakra** to awaken Nue [A ep. 11];
  - Sumire drains chakra from people; Nue is released; Boruto's eye teleports them away; Boruto defeats Nue
    [A eps. 13–14];
  - the **Gozu Tennō** technique is "no longer inside her body" [A ep. 15];
  - she is an **orphan** [A ep. 12];
  - Nue returns later, starts **losing control** (ep. 102), then **saves Boruto against her orders** (ep. 103);
  - Sumire joins the Scientific Ninja Weapons Team "to synergise with Nue" [A ep. 103].
  - From search summaries (unread wiki pages):
    - the Gozu Tennō seal was built with **Hashirama cells** [?];
    - Nue was engineered as a **suicide device** that would detonate [?];
    - its form is a **chimera**: a **monkey head with big fangs and a white mane, a tanuki body, tiger legs, a white
      snake for a tail, glowing yellow eyes** [?, matches the Japanese yōkai nue];
    - it grows with the chakra it absorbs [?];
    - it refused to explode because it saw Sumire **as a parent** [?];
    - it lives **sealed in her left hand** [?].
  - The Kakei name: the brief's "Kakō clan" was not found in any source; Sumire's family name is **Kakei** [R].
- **Deepa's carbon skin** (ep. 166) and **Ao's cyborg body** (eps. 182–186): see the Kara section.
- **Urashiki** (Time Slip arc): see Shinjutsu.

### Crazy canon (keep it)
- A schoolgirl carrying a **bomb-beast fed on people's bad feelings**, sealed with a dead Hokage's cells.
- The bomb **loved its keeper** and refused to go off.

### Visual spec
- **Nue** (follows the yōkai, which canon follows):
  - **small form**, cat-sized, cute: a round tanuki body, grey-brown `#8A7766`, a cream belly `#E8DCC6`, a white mane
    tuft;
  - **grown form**, 3 blocks long:
    - monkey head with fangs; white mane `#F2F0EA`; glowing yellow eyes `#FFD23F`;
    - tanuki-brown body `#6E5A48`; tiger legs, orange `#D8842E` with black stripes `#1E1A16`;
    - a **white snake tail** `#ECEAE4` with a snake head;
  - **growth** (5 ticks per stage): smoke puff, size step, a roar.
- **Sounds:** a chittering cat-monkey call; at full size, a layered roar with a snake hiss from the tail.

### NOIRM fit
- **Nue is a summon** (`summon/`, like `Toad`): bonded to one player through a **seal in the hand**. It **grows** by
  feeding on negative chakra (enemies' fear or damage taken nearby), and has an **"overload"** ending: a self-destruct
  it can refuse if its bond with you is high. It uses the creature pipeline (`noirm-entity-design` →
  `noirm-entity-textures` → `noirm-entity-animation`).
- **Engineered with Hashirama cells:** a recipe link to `HashiramaCells`.

---

## What the Boruto era says about genetics and chakra

### What canon says
- **Ōtsutsuki genes are data.** The Kāma is DNA you can store, carry, move and **rebuild** (Amado). Resurrection is a
  data copy, and a copy is erased when another copy wakes [M ch. 46–47, 65–66].
- **Chakra fruit = genes plus energy.** Evolution is **eating** genetic information [M ch. 75].
- **Cloning keeps the body and memories but not the self.** Akebi's clone became Delta, "a completely different
  person" [M ch. 75]. Kashin Koji is Jiraiya's clone with his techniques [M ch. 47].
- **Cells carry powers across species.** Shibai's remains gave cyborg children godly Shinjutsu [M ch. 75, 79]. The
  Divine Trees inherit their victims' chakra and techniques, and Wood Release from **Ten-Tails cells** [TBV, R].
- **Inheritance still matters, and mixes.** Boruto (Uzumaki × Hyūga) got no Byakugan by birth but an eye of his own
  (anime) and a borrowed Ōtsutsuki eye (manga). Himawari has the Byakugan and later Kurama's chakra [TBV ch. 11].
  This matches NOIRM's bloodline rules (`docs/clans/bloodlines.md`).
- **Bodies can be tuned like machines.** Kawaki's attack/defence dial, regeneration cores, limiters, kill switches
  [M ch. 42, 57; TBV ch. 35].
- **Without chakra, science fills in.** Kawaki has "no chakra himself" [M ch. 52]. The Kote and cartridges give jutsu
  to anyone [M ch. 1–4].

### Crazy canon (keep it)
- Genetics as **file copies**: back up a god, restore a god, delete the spare copies.
- A clone is **a stranger in your daughter's body**.

### NOIRM fit
- This is the theme that ties the wave together. NOIRM's DNA system already treats blood as **samples with purity and
  expression**. The Boruto era adds:
  - **data** (Kāma: copy, rebuild, progress);
  - **machines** (tools, dials, cores, limiters, kill switches);
  - **digestion** (chakra fruit).
- The DNA system's rejection, genetic load and expression numbers (`Genome`, `LabProcedure`) are the natural place to
  hang implant risks for Shinjutsu, Kāma and cyborg parts.

---

## How the Boruto science fits NOIRM

| Canon piece | Existing NOIRM code to reuse | New piece needed |
|---|---|---|
| Kāma progress and takeover | `dna/HashiramaCells` takeover meter, `LimiterSealItem`, `client/CurseMarkLayer`, `client/CellsLayer` | `Kama` data, pattern layer, Ōtsutsuki overwrite outcome |
| Kāma absorption and gates | `jutsu/JutsuClash`, `JutsuCaster`, `client/SpaceTimeFx`, `hiraishin/` | absorb stance, rift travel |
| Kawaki's limb weapons | `combat/CombatMove` JSON, `StyleSystem`, `gore/` | a body-weapon move set |
| Attack/defence dial | `downed/Downed`, `combat/ChakraArmour` | `BodyMod` dial and overheat |
| Prosthetics | `gore/SeveredLimb`, `medical/EyeSurgery` | a prosthetic limb item with modules |
| Amado | `master/`, `orochimaru/Hideouts`, `CellStudies`, `dna/GeneLab*`, `BlackMarket` | the Amado NPC and his lab menu |
| Kara members and cores | `entity/SparringNinja`, `encounters`, `dojutsu/ThreatSense`, `XRayScanner`, `MasterBoss` | the Kara faction, the core weak point, the Boro boss |
| Kote and cartridges | `jutsu/JutsuDefinition`, `client/WorkshopScreen`, `mission/Exams` | gauntlet, cartridge items, tool bench |
| Shinjutsu implants | `dna/LabProcedure`, `Genome`, `DnaLoot` | Shibai remains, three Shinjutsu |
| Chakra fruit evolution | `entity/TailedBeast`, `living/` heat | the fruit item, evolution steps, horns |
| Claw Marks, Grimes, God Trees | `HashiramaCells` tree death, `WoodReleaseBlock`, `NinjaLook`, `Lineage`, `ally/`, `rival/` | grime and tree-clone entities, bulb item |
| Jōgan and possession | `dojutsu/EyeData`, `ByakuganVision`, `ThreatSense`, `orochimaru/MindFight` | the Jōgan eye, the Momoshiki takeover |
| Nue | `summon/Summons`, the creature pipeline | Nue summon with growth and bond |

---

## Chapter and episode map

From Wikipedia's chapter and episode lists. Chapter titles are useful for finding a scene. The TBV titles came from
a summary of the page, so treat them as [?] until checked.

| Vol. (JP date) | Chapters |
|---|---|
| 6 (2018-10) | 20 Scientific Ninja Tools · 21 How You Use It · 22 Fierce Battle Conclusion! · 23 Karma |
| 7 (2019-02) | 24 Kawaki · 25 Resonance · 26 A Present · 27 Breakdown in Negotiations!! |
| 8 (2019-06) | 28 Flowers · 29 Shadow Doppelganger Jutsu · 30 Face-to-Face!! · 31 Monsters!! |
| 9 (2019-10) | 32 Owed Debts · 33 Exceeding the Limits!! · 34 Training!! · 35 Up to You (Naruto beats Delta by overloading her absorption) |
| 10 (2020-01) | 36 Surprise Attack · 37 United Front!! · 38 He's Bad News (Jigen forces Kawaki's Kāma on; Boruto's answers) · 39 Proof (Naruto sealed in a coffin; Kawaki's hand breaks off) |
| 11 (2020-05) | 40 The Invisible Jutsu · 41 The New Team Seven · 42 Regeneration · 43 Manifestation!! |
| 12 (2020-09) | 44 Amado (asks the Hokage for protection) · 45 Defection · 46 True Identity · 47 Predestined Fate |
| 13 (2021-01) | 48 Time Limit!! · 49 Prepared · 50 Potential Value · 51 Sacrifice |
| 14 (2021-04) | 52 Baryon Mode · 53 That's Reality · 54 Bro · 55 Legacy (Code's White Kāma; Isshiki's spirit visits him) |
| 15 (2021-09) | 56 Code · 57 Eida · 58 The Right Job for Idiots and Bastards (Amado offers a new Kāma; Kawaki refuses) · 59 Knight |
| 16 (2022-01) | 60 Place to Belong · 61 Madness (Boruto shows Momoshiki's Byakugan in the right eye) · 62 Run-in · 63 Ask No Questions (Daemon's reflection tested) |
| 17 (2022-05) | 64 Control · 65 Karma Power · 66 Do-or-Die · 67 Rift |
| 18 (2022-09) | 68 Scar · 69 Captives · 70 From the Bottom of My Heart · 71 Hindrance (Daemon defeats Code) |
| 19 (2023-02) | 72 Smaller and More Useful · 73 A Special Mission · 74 Baptism by Fire · 75 The Domain of Gods |
| 20 (2023-06) | 76 A Girls' Sanctuary · 77 Time Drawing Near · 78 Super Idiot · 79 Omnipotence · 80 What Dad Would Do! |
| TBV 1–4 | 1 Boruto · 2 Tree · 3 Uzuhiko · 4 The Awakening · 5 Target · 6 Three Years · 7 The Whereabouts of the Sun · 8 It Doesn't Matter · 9 Nine Tails · 10 Kernel · 11 True Power · 12 Thorn Soul Bulb · 13 Prescience · 14 Duty · 15 A Vibrant Life · 16 The Singularity of Fate |
| TBV 5–9 | 17 Wild Beast Cubs · 18 Only Babble in Your Sleep · 19 Konohamaru-chan · 20 Because of Love · 21 Mangekyo Sharingan · 22 Jura · 23 The Strong · 24 Kawaki Uzumaki · 25 Those Girls · 26 Those Like-Minded · 27 Bet Your Life On It · 28 New Powers · 29 Pest Control · 30 All Them Nuisances · 31 Shut Up · 32 Dancing with the Devil · 33 Shattering Futures · 34 Used to It · 35 Cute · 36 Parental Love |
| TBV, not yet collected | 37 Trust · 38 Follow Your Heart · 39 Slaughter Him (2026-11-19) · 40 due 2026-12-20 |

**Anime episodes:**
- Time Slip and Urashiki: 123 Urashiki Returns · 128 Urashiki's Target · 135 The Last Battle, Urashiki (2019);
- Vessel and Kara: 157 Kara's Footprints · 181 The Vessel · 182 Ao · 183 The Hand · 184 Puppets · 186 How You Use It
  (Ao's flashback) · 187 Karma · 197 Delta · 198 Monsters · 203–206 · 207 Regeneration (Boro) · 208 Momoshiki's
  Manifestation · 212 Amado's Defection · 213 True Identity · 214 Predestined Fate · 216 Sacrifice;
- Code: 287 Claw Marks, 288 (Daemon);
- the end of Part I: 293 Farewell (2023-03-26).

**TBV, also from Wikipedia:**
- Jura shoots Boruto; Momoshiki heals him with the Kāma and Boruto takes his power;
- Kawaki fights Jura to a draw;
- Kawaki sends Naruto and Hinata to another dimension (Daikokuten).

[R Wikipedia]

## Gaps to check (with wiki access or the owner's eyes)

1. **Kawaki's limb forms:** the exact named technique on the wiki and the panels (blade, spike, hammer, bars) with
   chapters. Here only ch. 66 (piercing arm) and TBV ch. 17 (appendage) are sourced.
2. **The "fifteen children, thirteen died" vessel count:** MAL only, credited to the Naruto wiki.
3. **Exact colours:**
   - Kāma glow (Kawaki red per MAL; Boruto's glow);
   - Code's hair and his white Kāma;
   - Eida's and Daemon's hair and eyes;
   - Delta's look;
   - the God Trees' looks, and Jura's hair and horns.

   All the hex values in this doc are proposals.
4. **Ōtsutsuki horn counts** per character.
5. **Mecha-Naruto:** which series and episode, if it is worth building at all.
6. **Nue's details** (the Hashirama-cell seal, the suicide device, the left-hand seal): search summaries only.
7. **The Kāma 82 %/18 % figures** (Fiction Horizon only) and the "one day to live" for Isshiki.
8. **The God Trees' eyes** (Rinnegan for all, or a Sharingan for Hidari), and whether Ryū debuts in ch. 14 or 18.
9. **TBV ch. 37** (not covered) and **ch. 40** (2026-12-20, after this research).
10. **Isshiki's dōjutsu** detail (eight spokes) and Kawaki's official dōjutsu name ("Kokugan"?, single fan source).

---

## Sources

Read in this session (about 60 pages; the dates are the article dates). Look-only for images.

**Wikipedia**
- https://en.wikipedia.org/wiki/Momoshiki_Otsutsuki
- https://en.wikipedia.org/wiki/Boruto:_Naruto_the_Movie
- https://en.wikipedia.org/wiki/Boruto:_Naruto_Next_Generations_episodes_1%E2%80%9352
- https://en.wikipedia.org/wiki/Boruto:_Naruto_Next_Generations_episodes_53%E2%80%93104
- https://en.wikipedia.org/wiki/Kawaki , https://en.wikipedia.org/wiki/Boruto , https://en.wikipedia.org/wiki/Boruto_Uzumaki , https://en.wikipedia.org/wiki/List_of_Boruto_chapters (via search and read agents)

**ComicBook.com** (chapter recaps)
- ch. 41 Boro mist: https://comicbook.com/anime/news/boruto-manga-41-boro-black-mist-jutsu-explained-virus
- ch. 42 healing: https://comicbook.com/anime/news/boruto-manga-42-boro-kara-healing-powers-explained-scientific-ninja-tools/ and https://comicbook.com/anime/news/boruto-naruto-how-kawaki-and-kara-regenerate-manga-42
- ch. 43 Momoshiki form: https://comicbook.com/anime/news/boruto-new-form-momoshiki-otsutsuki-vessel-powers-manga-chapter-43/ and https://comicbook.com/anime/news/naruto-boruto-new-form-karma-momoshiki-manga-official-look
- ch. 46 Kāma revival: https://comicbook.com/anime/news/naruto-boruto-manga-otsutsuki-death-revive-secret-karma
- ch. 47 killing an Ōtsutsuki: https://comicbook.com/anime/news/naruto-boruto-how-kill-otsutsuki-explained-karma-resurrection-manga-47
- ch. 47 Isshiki eye: https://comicbook.com/anime/news/boruto-isshiki-otsutsuki-new-powers-eye-jutsu-byakugan
- ch. 52 Isshiki finds Kawaki: https://comicbook.com/anime/news/boruto-naruto-how-isshiki-found-kawaki-explained-spoilers-manga
- ch. 56 swap plan: https://comicbook.com/anime/news/boruto-56-spoilers-kawaki-plan-code-vessel-resurrection
- ch. 57 Amado's eyes: https://comicbook.com/anime/news/boruto-57-spoilers-amado-eyes-scientific-ninja-tool-powers/
- ch. 59 Daemon: https://comicbook.com/anime/news/naruto-boruto-villain-daemon
- ch. 65 weapon Kāma: https://comicbook.com/anime/news/boruto-kawaki-new-karma-weapon-powers-manga-65
- ch. 66:
  - https://comicbook.com/anime/news/naruto-boruto-66-kawaki-new-karma-powers-spoilers-manga
  - https://comicbook.com/anime/news/naruto-why-boruto-isnt-not-dead-manga-66
  - https://comicbook.com/anime/news/naruto-boruto-manga-spoilers-kawaki-villain-ties
  - https://comicbook.com/anime/amp/news/boruto-naruto-manga-spoilers-kawaki-new-karma-form-tease/
- ch. 68 Bronco: https://comicbook.com/anime/news/naruto-boruto-delta-new-model-manga-spoilers-cliffhanger
- ch. 75:
  - https://comicbook.com/anime/news/naruto-boruto-delta-secret-identity-revealed-amado-daughter-akebi
  - https://comicbook.com/anime/news/naruto-boruto-manga-75-spoilers-what-happens-when-otsutsuki-evolve/
- ch. 79 Omnipotence:
  - https://comicbook.com/anime/news/naruto-boruto-eida-power-ominpotence-explained/
  - https://comicbook.com/anime/news/naruto-boruto-sarada-eida-omnipotence-immunity
- Delta debut: https://comicbook.com/anime/news/naruto-introduces-first-cybernetic-villain
- Eida and Daemon designs: https://comicbook.com/anime/news/naruto-boruto-eida-daemon-anime-designs
- TBV ch. 5: https://comicbook.com/anime/news/naruto-boruto-two-blue-vortex-manga-5-major-kawaki-revelation
- TBV ch. 17: https://comicbook.com/anime/news/boruto-two-blue-vortex-manga-spoilers-kawaki-transformation
- TBV ch. 35: https://comicbook.com/anime/news/naruto-gives-kawaki-an-upgrade-but-theres-a-twist/
- Jōgan canon: https://comicbook.com/anime/feature/boruto-two-blue-vortex-byakugan-jogan-canon-problem
- Anime:
  - Boro final form, ep. 207: https://comicbook.com/anime/news/naruto-boruto-boro-final-form-anime-207-spoilers
  - Karma powers, ep. 208: https://comicbook.com/anime/news/boruto-anime-karma-powers-explained-otsutsuki-208-spoilers
  - ep. 208 preview: https://comicbook.com/anime/news/naruto-anime-preview-208-spoilers-boruto-byakugan
  - Deepa: https://comicbook.com/anime/news/boruto-naruto-spoilers-deepa-secret-jutsu-explained-anime
  - Momoshiki's new form: https://comicbook.com/anime/news/boruto-naruto-momoshiki-new-form-anime
  - Momoshiki–Kinshiki fusion: https://comicbook.com/anime/news/boruto-momoshiki-kinshiki-fusion-anime-movie-design-changes
  - USB scroll: https://comicbook.com/anime/news/boruto-naruto-next-generations-ninja-weapon-usb-scroll
  - ninja tools: https://comicbook.com/anime/news/boruto-naruto-ninja-tools-power-anime
  - prosthetic arm: https://comicbook.com/anime/news/boruto-naruto-prosthetic-arm-scientific-ninja-weapon-kawaki-vessel-arc-anime/

**Screen Rant**
- https://screenrant.com/boruto-naruto-jigen-identity-reveal-karma-explained/
- https://screenrant.com/boruto-two-blue-vortex-jura-identity-reveal-huge-disappointment/
- https://screenrant.com/boruto-two-blue-vortex-shinju-weakness-jura-strongest-villains/
- https://screenrant.com/boruto-two-blue-vortex-villains-divine-trees-truth-origin/

**Other secondary sources**
- Beebom: https://beebom.com/boruto-two-blue-vortex-human-god-trees-explained/
- ShinobiKage: https://www.shinobikage.com/articles/boruto-terrifying-god-tree-clones-two-blue-vortex-explained
- Bob-Toybox: https://bob-toybox.com/en/boruto-two-blue-voltex-4/
- Fiction Horizon:
  - https://fictionhorizon.com/heres-what-the-mark-on-borutos-hand-is-explained/
  - https://fictionhorizon.com/who-is-deepa-in-boruto/
- CBR: https://www.cbr.com/boruto-kara-unknown-facts/
- Epicstream:
  - https://epicstream.com/article/boruto-inner-kara-members-ranked
  - https://epicstream.com/article/who-are-the-members-of-kara-in-boruto
- The Geekiary:
  - https://thegeekiary.com/?p=104643 (ch. 66)
  - https://thegeekiary.com/?p=91130 (ep. 182)
- Republic World: https://www.republicworld.com/world-news/borutos-latest-flashback-episode-reveals-why-ao-joined-kara
- Legião dos Heróis: https://www.legiaodosherois.com.br/2021/boruto-explicacao-ao-kara.html
- TBV recaps:
  - Anime Explained: https://www.animeexplained.com/spoilers/boruto-two-blue-vortex-chapter-35-spoilers/
  - NuxGameGuides:
    - https://nuxgameguides.com/entertainment/boruto-two-blue-vortex-chapter-36-spoilers-release-date-and-recap/
    - https://nuxgameguides.com/entertainment/boruto-two-blue-vortex-chapter-38-spoilers-release-date-and-recap/
  - Kyodai: https://kyodai.ghost.io/two-blue-vortex-chapter-36-review/
  - GameRant: https://gamerant.com/boruto-two-blue-vortex-chapter-39-strongest-duo/
- MyAnimeList (Kawaki): https://myanimelist.net/character/149826
- Official TBV page (look-only): https://naruto-official.com/en/special/tbv

**Tried but refused automated access** (for a later session with access):
- naruto.fandom.com (Kāma, Kawaki, Amado, Delta, Koji Kashin, Eida, Daemon, Kara, Boro, Deepa, Garo, Code, Isshiki,
  Ao, Victor, Scientific Ninja Tool, Kote, Mecha-Naruto, Shinjutsu, Shibai, Omnipotence, Senrigan, Ōtsutsuki Clan,
  Chakra Fruit, Momoshiki, Kinshiki, Urashiki, Jōgan, Boruto, Jura, Hidari, Claw Grime, Sumire, Nue): 402;
- boruto.fandom.com: 402;
- tvtropes.org: 403;
- sportskeeda.com: 403;
- soapcentral.com: 403;
- wikiwand: 403;
- comicvine: 403;
- animenewsnetwork.com: 403.
