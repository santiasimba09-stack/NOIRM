# The Sharingan wave (E2: awakening and insight) · 0.54.0 · protocol 69

Built from the owner's answers in "NOIRM: Sharingan and Byakugan research" (questions 25-86, 255-265, 370-378). The
Byakugan half of the old E2 (growth, Far Sight ×2.5, Sun's Eye) moves to the Hyūga wave (E4), so this one stays about
one eye. The number is the question it answers.

## The awakening
- **The routes stay** (25): near death, a comrade falls, a long hard fight, pressure. **New: the kind one** (26): a
  blow you take from someone who was after a crew mate, or a crew mate within 4 blocks at under 40% health while you
  fight their attacker, fills the pressure (+20, once every 3 s); full pressure on such a blow opens the eyes ("protect").
- **Blood** (31): an implanted Uchiha lineage counts as Uchiha blood. No one else awakens one. Standing doesn't matter (32).
- **Blur, "crazy good"** (27): from 75 pressure the world slips out of focus in pulses: a post shader (radial blur, the
  image splitting in two, colours drifting apart, the edges closing in with the heartbeat). At 100 it never quite clears.
- **The moment** (38, 39): 1.5 s. The camera cuts to your face, eyes shut, everything grey; they open on the beat; the
  tomoe spin, and the world snaps back sharp behind a red ring that runs out from the centre. Others see a red flash.
- **The pop-up** (30): a card with the eye key. Until you have pressed it once, the eyes close by themselves after 10 s
  and the card comes back at the next fight.
- **Timing shock** (28, 29): 2 minutes after every new tomoe the parry and perfect-dodge windows are 20% tighter. An
  icon with the time left; only time spent with the eyes open counts it down twice as fast.
- **Only in a fight** (37), never lost (34), no dream route (40).

## Tomoe 2 and 3: a moment, not only XP
35: "get creative with this, because you can't really get any real emotional moments in Minecraft". XP stays 300 and
1,200 (36). With the XP full the eyes **wait for a moment**; each tomoe needs one, and the third a different one from
the second. A moment that comes too early still gives +60 XP.

| Moment | What happened |
|---|---|
| **Loss** | A crew mate, another player or your own tamed animal dies in front of you |
| **Payback** | You beat the one who last killed or downed you (or one of their name) |
| **Last stand** | You win against someone at least your equal after falling under 20% health in that fight |
| **Untouched** | Five foreseen or perfect answers in a row in one fight without being hit |
| **Shield** | The enemy of a crew mate who was under 30% health falls to you |
| **Eye to eye** | You beat someone whose own Sharingan was open |

## The tomoe tree (41-56)
Three branches of three, and a fourth rank with the Mangekyō. Points: 1 at the first tomoe, 2 more at the second, 3 more
at the third (6, 45), 1 at the Mangekyō. A rank needs as many tomoe as its number. The rest come from fights: one point
per 900 Sharingan XP past the third tomoe (44). An implanted eye gets half, rounded up (56). One reset; it belongs to the
Naka Shrine (46), which comes with the Mangekyō wave, so until then only `/noirm eyes tree reset`.

| | Insight | Hypnosis | Body |
|---|---|---|---|
| 1 | Seals read from 24 blocks, not 16 | Sharingan genjutsu +4 blocks (50) | +10% speed, eyes open (47) |
| 2 | Warnings 0.3 s earlier (49) | It lasts 40% longer and costs 25% less | Dodge and parry windows +1 tick (40 ms, 48) |
| 3 | Every watch counts double | It takes a second target near the first | Mirror strike: +30% and half the wait |
| 4 | Kekkei genkai take half the watching | It needs no roll against anyone weaker | Perception +25% |

## The insight kit (57-68), eyes open
- **Seals** (57-59): a caster's jutsu shows over their head as they weave, in its nature's colour. 16 blocks.
- **Chakra** (62): every ninja burns with a flame of their own chakra colour, seen through walls at 12 blocks or less.
- **What is off** (63-66): someone held in a genjutsu, a disguise, someone hidden:
  a mark over them (2 tomoe). Shadow and wood clones fool the eyes, as in the manga; a Mangekyō sees a wood clone. Hidden
  Mist blinds them.
- **Lips** (60, 61): what ninjas out of earshot say shows as text over them (16-40 blocks, in sight); a squad hunting
  you gives away how many they are and who they want.
- No enemy health (68); the name precognition stays (67).

## Copying (69-85)
- **The ledger** (69): everything the eyes have seen: what, from whom, which day, how many watches; Eyes screen.
- **Quality** (76, 77, 79): 1 tomoe copies taijutsu, 3 tomoe jutsu. One watch copies at ★1, three make it ★2.
  Photographic Memory (85): one watch is enough for ★2.
- **The canon rule** (70, 71): without the nature a jutsu is only *seen*; it becomes yours the moment you gain it.
- **Kekkei genkai** (72): 12 watches, and every nature it is made of. **Clan secrets** (73): 5 watches; ninjas of that
  clan who see you learn it turn on you (83).
- **Taijutsu** (74, 75): with the eyes open, watching a style learns it ×5 faster, and a move that is thrown at you is
  kept in the ledger; a Garou fighter learns it at the first sight.
- **From players** (84): `eyes.copyPlayers` in the config, on. **1,000 jutsu** (81): titles in the ledger at 10, 25, 50
  and 100, the last is "Copy Ninja of a Thousand Jutsu".

## Mirror strike (86)
2 tomoe: after a perfect parry or a just-frame one, your next attack within 1.5 s is **their** last move, thrown before
they recover. 15 chakra, every 10 s. A ghost of them in red moves a beat ahead of you.

## The Eyes screen (sneak + the eye key, or its own key, which starts unbound)
Your eye drawn big and turning, with its strain; the tree; the ledger; the moments you have had and still can. 371: an
option hides the eye icons.

## Not in this wave
Your own version of a mastered copy (82: the workshop can't start from an existing jutsu yet), Mangekyō patterns and the shrine (E3), genjutsu duels (E3), Byakugan growth (E4).

## As built
- Code: `dojutsu/EyeGrowth` (saved state), `TomoeMoments`, `TomoeTree`, `CopyLedger`, `Insight`, `EyePackets`;
  `combat/MirrorStrike`; client `client/eyes/` (`SharinganBlur`, `AwakeningScene`, `InsightView`, `EyesScreen`,
  `IrisArt`, `ClientGrowth`) and the shader `shaders/program/sharingan_blur.fsh`. Tests: `TomoeGameTests`.
- **The resolve awakening** (near death) opens the first tomoe as before; with open eyes it is a Last Stand if the XP is
  full, and +150 XP if not. It no longer hands out a tomoe by itself.
- A death in front of you is a Loss when the eyes wait for a moment, and the old +150 XP when they don't.
- Old saves: jutsu copied before this wave stay, with the imitation affinity; eyes that were open skip the key card.
- The close-up measures where the head is drawn, because a fighting stance bends the body.
- To see it: `/noirm sharingan pressure 100`, `/noirm eyes awaken`, `/noirm eyes moment last_stand`, `/noirm eyes shock 0`.
