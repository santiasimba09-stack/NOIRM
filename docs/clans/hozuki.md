# Hōzuki (鬼灯) · Tier B+

_Clan research (B tier). Source tags and NOIRM numbers: [`_overview.md`](_overview.md). Tiers and balance rules: [`balance.md`](balance.md). Index: [`README.md`](README.md). What is built: [`../CLANS.md`](../CLANS.md)._


## 1. Canon facts
- Kiri clan. **Hydrification**: any part of the body becomes liquid, often automatically, so blows pass
  through; used to sneak in, to **pump water into muscles** for strength (ch. 348 p15), to shoot water
  from the fingers (ch. 556 p9). They must stay hydrated (water bottles, ch. 347 p12; ch. 523 p14);
  **very vulnerable to Lightning** (ch. 463 p10); knocked out, they turn to jelly (ch. 414 p15); sealed
  in a container they can't escape.
- **Mangetsu** mastered all seven swords of the Swordsmen of the Mist; **Gengetsu** was the Second
  Mizukage (water, fire, lightning, earth, yin, yang; steam-clam genjutsu); **Suigetsu** uses water jutsu
  without seals (B-ep. 74).

## 5. Game-changer mechanics `[ours]`
1. **Hydration meter** (0–100): drains 1/min, faster in deserts; refill by drinking or standing in water.
   The liquid body (existing 75% near water) instead uses hydration: dodge chance = hydration × 0.75%.
2. **Muscle pump:** spend 20 hydration for 10 s of ×1.5 melee and a bulked arm.
3. **Water gun** (existing) costs hydration, not chakra.
4. **Swordsman heir:** Hōzuki learn any Seven-Swords-style heavy blade at double speed.
5. **Cost:** lightning ×2 damage and **stops the liquid body for 5 s**; at 0 hydration you're dry
   (−4 health, no liquid body).

## Sources
ch. 347, 348, 414, 463, 523, 556; B-ep. 74; Narutopedia: *Hōzuki Clan*, *Hydrification Technique*,
*Mangetsu Hōzuki*, *Gengetsu Hōzuki*, *Suigetsu Hōzuki*.

---

## Part II, Bold reading: Hōzuki · the second coming of the demon

**The maximal reading:** "**Second Coming of the Demon**" (Mangetsu, Suigetsu) `[canon statement]`;
Gengetsu was the **Second Mizukage** `[canon]`; **鬼灯 "demon lantern"** `[name meaning]`. **Ultimate:
Great Water Arm / Ocean Body.** Become a 10-block water giant for 30 s: blows pass through entirely,
your fists are tidal waves. Cost: all hydration; lightning instantly ends it and stuns you 5 s.

## Clan revision (v0.36.1)

Power type **bloodline** (the book calls Hydrification a technique, §35, but the game treats it as a kekkei genkai that can sleep in a half-blood), home Mist. **Lightning breaks hydrification** (book §35: Suigetsu is vulnerable when electrified): `lightning_weakness 0.5` = +50% lightning damage and 5 s without the liquid body; a lightning hit is never washed through. The clan ties to the **Seven Ninja Swordsmen**: Mangetsu mastered all seven blades, Gengetsu was the Second Mizukage; members are taught the Blade Dance style.
