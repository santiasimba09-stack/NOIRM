# Wave: clan revision (NOIRM v0.18 clan revision = v0.36.1)

Branch `claude/wave-clan-revision`. Protocol 49 unchanged (no packet changes). Source: the owner's clan research book,
[`clans/clans_research.md`](clans/clans_research.md) (216 KB; read a section at a time with `tools/dev/docsec.py`).
Renumbered 0.36.1: merges **after** the Bloodlines wave (0.36.0), and wires `power_type` and `clan_relations.json` into it (CLANS.md "Power types and relations in Bloodlines").

## The brief (orchestrator, summarised)

A quick, focused data and canon pass, not a new system:

1. Classify every clan by power type (book §57): bloodline, hiden, partnership, family.
2. Turn the family-level names (Hatake, Sarutobi, Shimura, Hoshigaki, Kazekage household, Yotsuki, Might) into
   **notable families**: lighter perks, a signature style or heirloom, rarer rolls. Old saves keep their clan.
3. Fix canon details with a real mechanic each (Hōzuki, Iburi, Kaguya, Yuki, Jūgo, Uzumaki, Hyūga, Akimichi, Kurama,
   Chinoike, Kamizuru, Fūma, Ino–Shika–Chō).
4. Add the book's confirmed clans: Tsuchigumo, Kedōin, Funato, Izuno, Wasabi, Wagarashi, Hagoromo. Ōtsutsuki is never rollable.
5. Home villages and a relationships file (`data/noirm/clan_relations.json`).
6. Don't stereotype personalities: talent biases stay light.

Scope rule: clan data, clan docs, perks and lang only. The creator UI and the clan roll code are untouched (odds only).

## What was built

| Clan | Type · home · source | Change (mechanic) |
|---|---|---|
| Hōzuki | bloodline · mist · manga | `lightning_weakness 0.5`: +50% lightning damage, and a lightning hit stops the liquid body for 5 s (a lightning hit is never washed through). Blade Dance style (the Seven Swordsmen; Mangetsu, Gengetsu in the docs). |
| Iburi | bloodline · leaf · anime | `wind_weakness 0.5`: +50% wind damage, a wind hit scatters the smoke body for 5 s. `dark_home 0.5`: +0.5 HP/s out of the sky's sight. |
| Kaguya | bloodline · mist · manga | `illness 0.05`: each minute a 5% chance of a 30 s flare (weakness, slowness, hunger). Docs: not related to Kaguya Ōtsutsuki. |
| Yuki | bloodline · mist · databook | `inheritance: maternal` (for Bloodlines), `crew_respect −0.1` (feared). |
| Jūgo's kin (unnamed clan) | bloodline · unknown · manga | Id `jugo` kept. `nature_surge 0.35`: below 35% health, a 35% chance per hit of a 10 s surge (Strength II, Resistance, Speed, and nausea: uncontrolled). 60 s cooldown. |
| Uzumaki | bloodline · uzushio · manga | Text: the diaspora since Uzushio fell; vitality and sealing already built. Kin of the Senju (relations). |
| Hyūga | bloodline · leaf · manga | **Houses** rolled once at birth (`houses` in the file): main 30% (`crew_respect +0.15`, `gentle_fist +0.15`), branch 70% (`caged_bird`: no blindness or darkness takes hold; `xp_taijutsu +0.25`; `crew_respect −0.1`, the main house holds the seal). Old saves roll at the next login. |
| Akimichi | hiden · leaf · manga | Three clan jutsu: Spinach (×1.3 damage 30 s, hunger after), Curry (×1.6 for 20 s, then weakness, slowness, −25% health), Chili (×2.2 for 15 s, then heavy weakness, slowness, −60% health). A new mode field `crash`. Old saves learn them at login. |
| Kurama | bloodline · leaf · anime | `second_self 0.3`: below 35% health, a 30% chance per hit: everyone within 10 blocks is blinded and slowed 5 s, the user reels and loses 30% chakra. 60 s cooldown. |
| Chinoike | bloodline · wandering · novel | Grudge: +15% damage to the Uchiha. |
| Kamizuru | partnership · stone · anime | Rivals of the Aburame (+5% both ways). |
| Fūma | hiden · rice · anime | Home and text (Land of Rice Paddies, Orochimaru's network); the old "kin of the Uchiha" line is gone. |
| Nara, Yamanaka, Akimichi | hiden · leaf · manga | **Ino–Shika–Chō**: each partner clan on your side within 16 blocks adds +10% damage dealt and −5% damage taken. |
| Hatake, Sarutobi, Shimura, Hoshigaki, Kazekage household, Yotsuki, Might, Kurogane | family | Lighter perks, a style each (Blade Dance, Monkey, Shadow, Mountain, Wind Step, Strong Fist, Leaf Hurricane, Iaidō), heirlooms (tantō, Root robe, shark cloak, sand gourd, leg warmers, katana), weights 6–15. The Kazekage household lost Magnet Release as a clan trait (new characters roll wind). |
| New: Tsuchigumo, Kedōin, Funato, Izuno, Wasabi, Wagarashi, Hagoromo | see CLANS.md | Light perks from existing keys, weights 3–10. |

Rivals: Senju–Uchiha, Aburame–Kamizuru, Wasabi–Wagarashi (+5%). Kin: Senju–Uzumaki (no combat effect).

## Decisions taken without the owner (questions in the report)

- Hōzuki counts as **bloodline** (Bloodlines treats Hydrification as a kekkei genkai that can sleep in a half-blood; the book calls it a technique, §35: a question for the owner). Kurama as **bloodline** too.
- Homes that the "Leaf: the rest" rule would get wrong were set to the canon place: Uzumaki `uzushio`, Chinoike
  `wandering`, Jūgo `unknown`, Kazekage `sand`, Yotsuki `cloud`, Kurogane `iron`, Hoshigaki `mist`.
- Funato, Wasabi, Wagarashi and Hagoromo are **family** type (named clans without a clan-wide power).
- Talent biases: personality talents capped at ×1.5, others at ×2.
- NPC Hyūga don't roll houses (players only); the client doesn't see house perks (server-side, no packet).

## Deferred

- `home` isn't used by world gen yet (village NPC clans could read it).
- Kin and `inheritance` have no combat effect: the Bloodlines wave uses them.
