# Kakashi, the Copy Ninja (masters wave, part 1)

Research notes in our own words (no canon quotes, nothing copied), and how each note became a game piece. Data:
`data/noirm/masters/kakashi.json`. Rules: `com.noirm.master` (`Apprentices`, `BellTest`, `MasterBoss`,
`MasterRoaming`, `NinkenPack`). Brief: [`../WAVE_MASTERS.md`](../WAVE_MASTERS.md).

## Canon anchors (manga first)
| Canon | In NOIRM |
|---|---|
| Visits the memorial stone every morning; always late, with silly excuses | Appears beside a memorial stone (Leaf-style villages' training grounds) from sunrise, 400–2000 ticks late; first talk of the day may bring one of 5 excuses |
| The bell test: two bells, three students; the real lesson is teamwork and not abandoning a friend | `"trial": "bell"`: solo fails by design; a teammate's hit (clone, crew mate, hound) passes, or giving your bell to a teammate passes |
| Taught tree climbing; water walking came with it | Arc *Chakra in Your Feet*: our existing drills (crouch-climb trees, water walking) |
| Chidori: speed first, then the thrust; weakness: tunnel vision, solved by the Sharingan | Arcs *Speed First* → *One Thousand Birds*; the dash now gets **countered** by a guard, parry or dodge when the caster has no Sharingan active |
| Raikiri is a refined Chidori | Arc *The Lightning Blade*: `raiton/raikiri` (dash_strike, rank S) |
| Lightning Release: Shadow Clone (the clone discharges when struck) | `raiton/lightning_clone`: one clone that bursts into lightning when popped |
| Earth tricks (Headhunter) | Arc *An Earth Trick* → `doton/headhunter` |
| Ninken summoning: tracking and the pin-down ambush | `hound/ninken_pack`: a temporary pack (4) that tracks your target and roots it on each bite; reuses the hound tech, never touches your own hound |
| Taught nature training with shadow clones (the Rasenshuriken method) | Arc *Nature, His Way* (leaf drill with clones) → the `nature_insight` perk; clones speed up every drill step |
| Copy Ninja: over a thousand copied techniques | Arc *The Copy Eye* (needs Sharingan stage 2) → perk `copy_mastery`: copying works at two tomoe |
| Kamui with the Mangekyō | Arc *Bending Space* (needs a Mangekyō) → `mangekyo/kamui` |
| His father's white chakra sabre | Graduation gift `white_chakra_sabre` (a tantō that channels lightning) |
| Reads a cheesy novel series | `joke_novel`: a gift he loves (PG, our own book) |

## The apprenticeship
- Bond: stranger → acquaintance (10, needed for the bell test) → student (30, passing the test) → disciple (70) →
  successor (150, graduation).
- 12 arcs; 10 needed to graduate (copy and Kamui are extras for Sharingan users). Each arc mixes drills, world tasks,
  errands, waits of 1–3 in-game days and spars that get harder per finished arc.
- After every spar he names a habit (guards, clean hits, jutsu, dodges) and sets homework for 3 days.
- Graduation: title "Disciple of Kakashi", the Copy Ninja outfit (headband with mask, vest, trousers, sandals), the
  white chakra sabre and his letter of recommendation.

## As a boss (legend tier)
Hit him twice within 10 s outside a spar. Speed/taijutsu/vitality 300, Chidori, Raikiri, Lightning Clone, Headhunter,
substitution logs (25%), the ninken pack at half health, a boss bar. Run 48 blocks or go down and he lets you go.
Killed: gone 5 days; his killer gets no lessons for 15 days (5 + 10).

## Open for later
- Pattern memory (combat wave) can replace the spar counts as the master's eye (`Apprentices.habitSource`).
- He hunting a grudge-holder; the rival disciple; the Kage recommendation (the master letter is its placeholder).
