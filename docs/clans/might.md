# Might (and the Lee line) · Tier A

_Clan research (A tier). Source tags and NOIRM numbers: [`_overview.md`](_overview.md). Tiers and balance rules: [`balance.md`](balance.md). Index: [`README.md`](README.md). What is built: [`../CLANS.md`](../CLANS.md)._


## 1. Canon facts
- **The Eight Gates** are tenketsu that limit chakra flow; normally the body uses at most 20% of its
  potential (ch. 52, 85). Opening them gives more strength and speed at the body's expense (fatigue,
  torn muscles, broken bones, ch. 84, 87); **the eighth kills** the user. Likened to kinjutsu.
- **Gate effects** (ch. 84, 507, 512; DB3 p224): 1 Opening (Front Lotus) · 2 Healing (strength,
  recovers exhaustion) · 3 Life (red skin, Reverse Lotus) · 4 Pain (speed; muscles tear) · 5 Limit
  (strength; limbs fracture after) · 6 View (all abilities up, Morning Peacock: punches so fast they
  burn the air) · 7 Wonder (blue sweat aura, Daytime Tiger; afterwards muscle fibres rupture) · 8 Death
  (heart at maximum, ~100× normal power, red "Steam of Blood", Evening Elephant and Night Guy).
- **Who.** Might Duy needed 20 years to open all eight (ch. 668); Guy learned from him; Lee opened five
  at 13 (Kakashi called it impossible by hard work alone), six in Part II (ch. 669), all eight as an
  adult (B-ep. 70 `[anime-only]`); Metal Lee opens the first subconsciously (B-ep. 70). Kakashi can open
  the first. Guy needed six gates against a 30% Kisame clone (ch. 258 p11) and seven against Kisame
  (ch. 506 p13). Night Guy nearly killed Madara; Naruto saved Guy with Six Paths Yang power, but Guy
  ended up in a wheelchair (ch. 670–700 `[unverified chapters]`).
- **Rock Lee** can't use ninjutsu or genjutsu at all; his clan (the **Lee clan**, with Metal Lee) is
  separate from the Might family, which canon doesn't call a clan.

## 2. Databook profile
Guy 3/5/3/3/5/5/5/2.5 (31.5); Lee ninjutsu 0.5 and genjutsu 0.5–1 with taijutsu 5.

## 3–4. Costs and progression
Each gate is learned with a master and brutal training; costs scale from fatigue to death. No
inheritance: it's a lineage of teaching.

## 5. Game-changer mechanics `[ours]`
Existing: taijutsu training ×4, Gate mastery, born with the Gate of Opening, no ninjutsu. Add a full
gate ladder (gates need **Guy-type master** NPC approval and a trial each):

| Gate | Trial (examples) | While open | Afterwards |
|---|---|---|---|
| 1 Opening | born | +15% damage, Front Lotus | tired: −20% speed 10 s |
| 2 Healing | 500 hits on a dummy in one session | +20% damage, +50% stamina regen, removes exhaustion | — |
| 3 Life | survive 3 min vs a stronger sparring ninja | +30% speed, Reverse Lotus, red skin | 2 damage |
| 4 Pain | run 5 km with leg weights | +40% speed, 0.5 health/s burn | muscles torn: −20% speed 60 s |
| 5 Limit | TAI 60 | +60% damage | fractures: −2 max health until you sleep |
| 6 View | TAI 80, Resolve 80 | ×2 damage, Morning Peacock (fire-punch barrage), water around you is pushed back | −4 max health until you sleep |
| 7 Wonder | defeat a class-S enemy with gates only | ×3 damage, Daytime Tiger (air-cannon fist, 30 blocks) | 60 s of Weakness III, touch hurts |
| 8 Death | your master teaches it at the end of the Might line quest | 30 s: ×10 damage and speed, Evening Elephant, Night Guy (one dash strike: 200 damage) | **you die** when it ends, unless a Six Paths Yang healer (rare ally) saves you; then you live with −40% speed for 7 in-game days |

Plus: **leg weights** (item: −20% speed, taijutsu XP ×1.5; dropping them gives +40% speed for 30 s);
**Eternal Rival**: name a rival; each duel (win or lose) gives Resolve and XP ×2 that day; and the **Lee
line**: a Lee-clan member has ninjutsu locked forever but starts with gate 2 and trains taijutsu ×5.

## Sources
ch. 52, 84, 85, 87, 258, 506, 507, 512, 667–669; DB3 p224; B-ep. 70 `[anime-only]`; Narutopedia:
*Eight Gates*, *Might Guy*, *Rock Lee*, *Lee Clan*.

---

## Part II, Bold reading: Might · a youth that burns the heavens

**The maximal reading**
- **Gate 8 = about 100× normal power, beyond the Five Kage** `[canon statement]`. Madara, after Night
  Guy, said no one had ever matched Guy in taijutsu (ch. 670 `[unverified page]`) `[canon]`, and Night
  Guy bent space itself as it travelled `[canon, unverified page]`.
- **Lee can't use ninjutsu at all, and became a Kage-level fighter anyway** `[canon]` → effort alone can
  break a bloodline's ceiling `[our interpretation]`. Duy took 20 years for all eight (ch. 668) `[canon]`.

**Bold mechanics `[our interpretation]`**
1. **Gate stacking for the team:** a Might at gate 6+ gives crew within 12 blocks +20% damage
   ("Youth is contagious").
2. **Morning Peacock** sets the area on fire; **Daytime Tiger** is a 30-block air-cannon that knocks down
   trees and walls; **Evening Elephant** is five steps of vacuum punches that hold a boss in place.
3. **Hard work breaks blood:** a Might or Lee who beats an S-tier clan member in a 1v1 (no gates
   above 7) gets a permanent +5 TAI and +5 SPD once per clan.

**Ultimate form: Night Guy** (Part I's gate 8, made world-scale)
- **Payoff:** one kick dash through **80 blocks** that bends space around it (a visible warp trail),
  dealing 500 damage to the target and 100 to everything along the path; it ignores Susanoo, shields and
  intangibility.
- **Cost:** death, or crippled for 7 days if a Six Paths Yang healer saves you (Part I).

## Clan revision (v0.36.1)

**A notable family** (Might Duy, Guy; the Lee name is not a clan, book §80). Taijutsu XP ×2 (was ×4), `max_stamina 80`, `start_willpower 3`, `gate_mastery 0.25`, ninjutsu −30%, the **Leaf Hurricane** and the Gate of Opening (Guy teaches), the **leg warmers** heirloom, weight 8.
