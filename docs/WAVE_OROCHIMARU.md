# Wave: Orochimaru, the Snake Sannin (NOIRM v0.17 = 0.35.0, protocol 48 only if packets change)

Branch `claude/wave-orochimaru` (2026-12-03). The research and full design is [`masters/orochimaru.md`](masters/orochimaru.md);
the owner's answers are in [`WAVE_MASTERS.md`](WAVE_MASTERS.md) ("The owner's answers to the expanded design" and "The
Sannin: the owner's answers (2026-12-03)"). This doc is the brief as asked, the design as built with its numbers, and
what's left for later.

## What was asked (the orchestrator's brief, from the owner's words)

> "MAKE IT BAD, I want him being creepy. He's always been one of the most interesting characters in Naruto for me, so
> make him look good and feel great in actual gameplay."

- **Presence:** hidden underground labs as new world-gen structures, rare, in remote spots. Kabuto guards the way in.
  Rumours of missing ninja lead there.
- **The Dark Bargain, two doors:** accept the Curse Mark (an endurance trial in the downed state with a Resolve and
  Vitality check; failure costs stats for a while, never your life), or survive his snake trial.
- **12 chapters, no rank gates:** Hidden Shadow Snake Hands, Striking Shadow Snakes, Kusanagi from a seal, Shed Skin
  (an evasion), the Five-Pronged Seal, the Eight Branches, the snake contract (a snake partner; a giant snake late).
- **The Curse Mark:** level 1 (marks spread, boost, chakra erodes), level 2 (a transformation with a heavy cost),
  takeover at low health or high hatred, sealing by Kakashi, Jiraiya or an Uzumaki, and **surprise takeovers while he
  lives in your Mark** (owner: yes).
- **Cell Studies:** trade-offs; DNA hooks (rare samples in his labs, the Hashirama "experiment" offer, his procedure
  raises implant odds).
- **"Hand over a subject"** (owner: yes): bring him a captured rogue; you can refuse. PG but uncomfortable, consequences
  either way.
- **Edo Tensei** (owner: yes): raise a fallen crew mate or a defeated ninja for a while. **Each use permanently lowers
  your max health** (owner: yes). Reputation and heat too.
- **Kabuto as a long-term ally** (owner: yes): a medic-spy crew mate through your choices, who raises implant odds.
- **The three-year rule:** late in the arc he tries Living Corpse Reincarnation: a **mind fight** boss in the
  genjutsu scene system. Win: absorb some of his power. Lose: stats for a while, and he lives in your Mark.
- **The Sound Four** as hideout guards with their own curse marks.
- **Creepy everywhere:** his lines (our own words), the interview remembered and used later, slow intimate phrasing,
  ambient lab horror (PG, inside the existing gore settings).
- **Look:** long straight black hair, very pale skin, purple markings around yellow snake eyes; a long beige tunic,
  dark grey trousers, a thick purple rope tied in a big bow, black arm warmers, bandaged shins. The outfit is wearable.
- **Boss phases** ending in the White Snake true form. **Rivalry:** Leaf villages distrust you; Jiraiya and Tsunade
  refuse you. **Graduation:** title, Kusanagi, the outfit.

## Decisions taken while building

- **No new packets** (protocol stays 47; the reserved 48 isn't needed): his scenes talk through clickable chat (`/noirm master choose noirm:orochimaru
  …`), the action bar (the breathing minigame), the existing genjutsu scene packet (the mind fight is a scene file),
  vanilla mob effects (the Curse Mark's stages sync to the marked player by themselves, and the client draws the marks
  from them) and entity data (the snake's variant and size).
- **His "interest" is the framework's bond** under his own words (the tiers read stranger → curious → subject →
  specimen → successor in his lines). It falls when you leave him bored for days, and a bored Orochimaru sends Kabuto
  with an unasked-for "dose".
- **Everything about him lives in his apprentice record's flags** (traits, the Mark, hatred, studies, Edo uses,
  Kabuto's trust, the mind fight's result), so it's saved with `ShinobiData` and survives death without new fields.
- **One snake entity with variants** (wild, partner, battle, giant, white) and one Blockbench model; the snake partner
  is the medium tier and stays 10 minutes (the toad keeps the permanent-partner slot).
- **The labs are a code-built structure** (like the sanctuary), so its layout can be built anywhere by
  `/noirm orochimaru hideout` for testing and by the tests.

## The design as built (numbers)

### Presence: the hidden labs (`noirm:snake_hideout`)
- Rare and remote: spacing 56 chunks, separation 28; forests, taiga, swamps, jungles, dark forests and mountains;
  never within 320 blocks of a planned settlement or village. On the surface only a ring of **shed snake skins** and a
  mossy hatch; below, 14 blocks down, torch-dim corridors, a **lab** with glass tanks, **cells** with bars, a cold
  **study** (his desk, the rare-sample chest) and a **snake pit**.
- **Kabuto** stands inside the hatch. **Orochimaru** appears in the study when a player is inside (his `home` is
  `hideout`), any time of day ("he works late").
- **Rumours:** villagers speak of missing ninja ("they all had one thing in common: they were interesting") with the
  distance and direction to the nearest lab.
- **Ambient horror** inside a lab (PG): a slow heartbeat, dripping, a far-off chain, glass ticking, whispers; once in a
  while the lights seem to breathe (a short darkness pulse).

### The Dark Bargain (`"trial": "dark_bargain"`)
1. **The interview** (first talk): three questions with clickable answers, kept as traits: what you fear (losing a
   friend / being weak / being forgotten / the dark), what you want (power / knowledge / revenge / to protect), what
   you'd give up (your name / your home / your friends / nothing). Your nearest crew mate's name is noted. He uses
   all of it in later lines. Then he offers the two doors.
2. **Door A, the Mark:** pick **Heaven** (stronger boost, stronger pull) or **Earth** (tougher, steadier). The trial:
   you fall into the **downed** pose for **40 s** of fever and must **breathe** with the pulse on the action bar
   (sneak inside the window). You need **10 good breaths** (−1 per 40 Vitality, −1 per 40 Resolve; at least 5);
   **4 misses in a row** lose the thread. Pass: Curse Mark level 1 and pupil status. Fail: **−10 % max health and
   damage for 3 days**, never death, and a retry after those 3 days.
3. **Door B, the snake trial:** survive **90 s** in a ring of his snakes (fail below 25 % health: the same 3-day
   weakness, no death), then carry his **sealed scroll** for a day without opening it. Opened: he's delighted
   (interest +2, "curiosity is the only quality I demand") and you feel unlucky for a day; unopened: interest +4.
   Door B starts with no Mark (you can still take it later) and gives the snake contract early.

### The 12 chapters (arcs; no rank, stat or mastery gates)
| # | Arc | Steps (short) | Opens |
|---|---|---|---|
| 1–2 | the trial | interview, a door | student (Curse Mark 1 on door A) |
| 3 | `skin` | story, field: shed your skin 3 times (be hit while it's ready), story | **Shed Skin** (evasion), **Hidden Shadow Snake Hands** |
| 4 | `hands_of_snakes` | drill: snake hands ×5, spar, story (a live snake), sign the snake contract, summon your snake | **Striking Shadow Snakes**, **Summoning: Snake** |
| 5 | `sword_in_throat` | drill: striking snakes ×8, story, choice (swallow the blade or refuse), story | **Kusanagi** |
| 6 | `cells` | field: 3 kills with the Kusanagi, story, **Cell Study 1** (choice of three), wait 1 day | |
| 7 | `five_prongs` | story, field: seal 3 chakra users, spar | **Five-Pronged Seal** |
| 8 | `fear` | story, field: **bring him a captured rogue**, the choice (**hand over** or **free them**), **Cell Study 2** | **Curse Mark level 2** |
| 9 | `hashirama` | story, the **experiment offer** (accept or decline), wait 2 days, story | **Edo Tensei** |
| 10 | `the_dead` | story, field: raise one dead with Edo Tensei, story | **Eight Branches** |
| 11 | `three_years` | story, field: **the mind fight**, story | |
| 12 | `the_result` | drill: Eight Branches ×2, story, choice (his parting), graduation | the giant snake, the title |

Tiers as the framework: chapters 3–5 at student, 6–10 at disciple (bond 30), 11–12 at successor (bond 70).

### The Curse Mark (flags `mark` heaven/earth, `mark_level`, `hatred`, `sealed_until`, `possessed`)
- **Level 1** (`curse/curse_mark`, no hand seals): **60 s**, +15 % damage and speed (both variants), chakra erodes
  **2/s**; recharge **180 s**. The marks spread across your skin (drawn by the client from the effect).
- **Level 2** (`curse/curse_mark_2`, after chapter 8): **30 s**, +40 % damage (Heaven +50 %), +4 armour (Earth also takes 15 % less),
  greyed skin, a chakra-free burst when it starts (knockback ring); then **20 s exhaustion** (−30 % speed, weakness);
  recharge **300 s**. One second of frenzy at the start (your aim is pulled to the nearest creature).
- **Takeover (5 s):** when a hit leaves you under **20 %** health (25 % chance, Heaven 35 %), or when **hatred** is
  over 70 (a kill rolls 15 %). The screen tints, your view is dragged to the nearest creature (allies too) and you
  strike it. Resolve resists: −1 % per 10 mind.
- **Hatred:** +3 per ninja you kill, +10 for executing a yielded or downed foe, +12 for handing over a subject; −8 a
  day.
- **Sealing (the Evil Sealing Method):** Kakashi or Jiraiya offer it on a talk (clickable), and Uzumaki-blooded
  players know it (`fuinjutsu/evil_sealing_method`, on yourself). Sealed **7 days**: no stages, no takeovers, no
  whispers. If he lives in your Mark, Jiraiya's or Kakashi's seal also shuts him out for good.
- **He lives in your Mark** (after losing the mind fight): a whisper now and then in fights (advice, mockery), and
  **1 % per fight** (first hit after 60 s of peace) of a surprise takeover.

### Cell Studies (flags `study_*`; each recoverable after graduation by asking him to undo one)
| Study | Gift | Cost |
|---|---|---|
| Venom Blood | melee attackers are poisoned 3 s | +10 % fire damage taken |
| Slit Pupils | night vision in the dark | −10 % damage in full daylight |
| Flexible Joints | +10 % speed, dodges carry further | −10 % max health |
| Cold Skin | immune to freezing and slowness from cold | merchants charge 5 % more |
| Snake Sense | hostile ninjas within 24 blocks: a hiss and their direction | a faint hiss now and then |
| Shed Healing | slow regeneration out of combat | you get hungry faster |

### DNA hooks (docs/WAVE_DNA.md)
- The study's chest holds rare samples (a sealed clan sample, sometimes Hashirama cells).
- **The Hashirama experiment** (chapter 9, accepted): he hands you Hashirama cells and his **procedure** cuts your
  next implant's rejection chance to **×0.75** (one implant). **Kabuto** in your crew: **×0.85** on every implant.

### Hand over a subject (chapter 8)
Defeat a rogue, carry them (the carry system) to Orochimaru: they're taken into a cell. Then:
- **Hand them over:** the cell door closes; you hear nothing more. Interest +6, **hatred +12**, Leaf villages hostile
  for a day if anyone hears of it (heat +8), the Mark advances (level 2 at once), and he gives you a sealed sample.
- **Free them:** you unlock the cell; they run, and thank you. Interest −2, but he's **amused** (a disobedience note
  he remembers), Kabuto's trust +1.

### Edo Tensei (`forbidden/edo_tensei`)
- Raises the **last ninja you defeated** (remembered: name, look, class; up to 5) or a **fallen crew mate**, as a
  grey-skinned reanimated ally for **10 minutes** at **70 %** of their strength; their body flakes ash and reforms
  once every 20 s when badly hurt. One at a time; **7 in-game days** between uses. A ritual: 3 s still.
- **Cost:** **−6 % max health, for good, every use** (down to −48 %); Leaf villages notice (hostile for a day), heat
  **+15** (fading over 3 days), crew mates nearby lose respect. A raised crew mate you were close to may **break the
  tag** (1 in 5): they say goodbye and turn to ash.

### Kabuto (a lab NPC, then maybe a crew mate)
- At the hatch: a polite medic who "examines" you (pulse, pupils, questions that are too accurate: he names your
  strongest and weakest stats). Refuses Jiraiya's and Tsunade's pupils and fights if they push in.
- **Trust** (flag `kabuto`): +1 freeing the subject, +1 asking about *him* (from chapter 7), +1 a gift of a book, +1
  telling him he isn't a copy (chapter 10). At **3**, he offers to leave with you: a **medic-spy crew mate** (heals,
  +15 % implant odds, reports hunter squads).

### The mind fight (chapter 11: Living Corpse Reincarnation)
A scene in your own mind (`genjutsu/orochimaru_mind`: a pale hall, white coils, many eyes). Three phases, where you
stand:
1. **Rooms:** three waves of **echoes** made from your interview (your fear, your want, your price): 1, 2, then 3.
2. **The Hall:** hold three **pillars** (stand by each, sneaking, 5 s) while his voice comes from many mouths and
   snakes bite.
3. **The Anchor:** the **White Snake** coiled round your Mark: beat it.
- **Win:** you take some of his power: **Snake Sense** for good, +10 XP in every stat, the **Kusanagi upgraded**
  (+3 damage). He's delighted. **Lose** (you'd have gone down): **−15 % max health and damage for 4 days**, and **he
  lives in your Mark**. **Five minutes** without a result: a **partial** (the Mark flares; he keeps a memory of yours).

### The Sound Four (each lab)
Tayuya (flute: a genjutsu scene and slowness every 15 s), Kidōmaru (webs at your feet, kunai volleys), Sakon (splits
into Sakon and Ukon under 50 %), Jirōbō (huge, drains chakra on hits). Each goes **Curse Mark 1** under 50 % health
and **2** under 20 %. To his pupils they're neutral; talking to one starts a test duel (they yield). To anyone else
they're the dungeon.

### Boss: "Orochimaru, the White Snake" (MasterBoss phases)
1. **The Host** (100–70 %): striking snakes, Kusanagi lunges, sheds his skin when hit from behind (once per 8 s),
   speaks calmly.
2. **The Ritual** (70–40 %): a battle snake and two reanimated ninjas answer him; Five-Pronged Seal attempts (a 1 s
   tell); a marked player's Mark pulses (takeover chance).
3. **True Form** (40–10 %): he sinks into the **White Snake** (a giant white snake; hitting it hurts him), poison mist
   clouds, **Eight Branches** strikes from 8 directions with a 1 s tell.
4. **Last Skin** (10 %): he sheds a husk and flees; catch him (one more hit) and he concedes with a smile and a lesson.
- Weak to insects (a swarm stuns him 2 s: the gag) and to cold (+50 % from ice). Returns 7 days after death, grudge 10.

### Rivalry and the price of joining
Rivals: Jiraiya and Tsunade (both ways). His pupils: **Leaf villages** charge **20 %** more and the guards watch you
(a line once a day), **Sound-marked** heat **+10**.

### Graduation
Title **"Disciple of the Snake Sannin"**, the outfit (beige tunic with the purple rope bow and black arm warmers, dark
grey trousers, bandaged shins and sandals), the **Kusanagi**, the snake contract (summons cost −20 %).

## Notes from building (2026-12-09)
- The owner's research brief ([`masters/orochimaru_research.md`](masters/orochimaru_research.md), 220 KB) was used
  for canon checks: Edo Tensei is credited to the Second Hokage (he refined it), the Mark is a seal that a counter-seal
  holds down without erasing it, Heaven and Earth are variants, the Four Black Fogs and Kabuto's later Sage Mode are
  not his. His techniques are the ones the audit confirms (no invented elemental roster in his lines).
- From a full read of its key sections: the Mark is given by a bite and the first ten children marked had one
  survivor (the fever's opening line); sixty children took the Hashirama cells and one survived (chapter 9); the
  Five-Pronged Seal is the Five Elements Seal, which Jiraiya's Unseal lifts (it already does, same effect); the mind
  fight is canon's inner space where the target's will resists; the Eight Branches is his own white serpent form (the
  boss's true form), not a summon; Kabuto's lines lean on his many false names and his search for a self.
- The boss never dies: at 10 % he flees in his last skin, and one more hit makes him concede (no grudge).
- The labs remember themselves (found or built) in `noirm_snake_hideouts` saved data: the Sound Four's day, whether
  Kabuto left, who visited.
- The Curse Mark is drawn on the marked player only (mob effects reach only their own client); the Sound Four show
  theirs as ink bursts and auras.

## Left for later
- Manda as his own creature (the giant snake is the generic giant variant, purple); Rashōmon; Poison Mist as a jutsu.
- Moving his hideout every 20 days (he simply appears in whichever lab you enter).
- The Mangekyō specimen quest, the "dark missions" line from Kabuto, the Anko-like survivor rival, the Ninja War
  alliance offer.
- Curse Mark wings for level 2 (the stage is drawn as a skin change and an aura).
