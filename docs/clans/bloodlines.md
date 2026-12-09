# Bloodlines: canon research behind the half-blood specials and nature biases (v0.36.0)

What canon says about mixed clans and clan natures, and how each fact became a game piece
(built in `data/noirm/bloodlines/rules.json`, docs/WAVE_UNIQUE.md Part A). Sources: the manga and anime,
the official databooks (natures), Boruto for the next generation. NOIRM only borrows ideas: no text is copied.

## Mixed blood in canon
- **Kekkei genkai are inherited, and can skip or sleep.** Not every Uchiha awakens the Sharingan, and it can wake
  late, in a crisis (Sasuke against Haku, Obito saving Kakashi). → the second clan's kekkei genkai is **dormant**
  and a crisis (NOIRM's near-death awakening) wakes it; each crisis that doesn't makes the next likelier.
- **Mixed children take after either side.** Boruto (Uzumaki + Hyūga) has no Byakugan but a unique eye; his sister
  Himawari awakens the Byakugan. Sarada (Uchiha + Haruno) has the Sharingan. → each perk comes from one parent at
  random, so two children of the same pair differ.
- **Senju and Uzumaki are related** (both from Asura's line) and intermarried: Hashirama married Mito Uzumaki; their
  granddaughter Tsunade is famous for vitality, healing and a long, youthful life. → special **Blood of the First**
  (health regen, max health, medical power, less strain). Rare pair (two great clans).
- **Hōzuki and Uzumaki** met in Team Taka (Suigetsu, Karin); the owner asked for "water plus sealing". No canon child,
  so it is a light special: **Tide Seal** (sealing power, a little water dodge, chakra regen).
- **Uchiha and Senju** are the founders' feud (Madara and Hashirama, Indra and Asura's reincarnations). A child of
  both is possible but very rare. Its special, **The Brothers' Truce**, is deliberately mild (combination affinity,
  resolve, less strain). **Never Indra or Asura chakra, never the Rinnegan**: that stays reincarnation-only (a later wave).
  The DNA wave's `Genome.rinneganPath` hook now also sees a born second clan, but nothing is built on it.
- **Hyūga and Uzumaki** (Naruto and Hinata's children) → **Sunflower Eyes** (perception, sensing, chakra regen).
- **Ino-Shika-Chō**: the Nara, Yamanaka and Akimichi have fought as a trio for generations. → any two of them get
  **Ino-Shika-Chō** (control, crew respect, plus a small trio-flavoured bonus).
- **The Seven Swordsmen of the Mist** include Hōzuki (Mangetsu, Suigetsu) and a Hoshigaki (Kisame). → **Blood of the
  Swordsmen** (melee damage, water dodge, stamina). It ties into Part B's swordsmen bosses.
- **Rival or very powerful pairs** (Senju + Uchiha, Uchiha + Hyūga, Uzumaki + Senju, Uchiha + Uzumaki): canon
  shows these as feuds or as lines everyone watches. → kept only 4-8 % of the times they are rolled; both clans
  distrust the child (crew mates of either clan warm up at half speed) and hunters notice (+20 heat).

## Natures by clan (databooks and fights)
| Clan | Canon | NOIRM bias (weights; the rest share 10) |
|---|---|---|
| Uchiha | Fire is the clan's coming-of-age art (Great Fireball); Sasuke adds Lightning | Fire 80, Lightning 12 |
| Hōzuki, Hoshigaki | Suigetsu, Mangetsu, Kisame: Water | Water 92 |
| Senju | Hashirama Earth + Water (Wood), Tobirama Water | Earth 42, Water 42 |
| Uzumaki | Naruto Wind | Wind 40, Water 25, Fire 10 |
| Yuki | Haku's Ice = Wind + Water | Water 45, Wind 45 |
| Kazekage line | Temari Wind, Gaara Earth (sand), Rasa magnet | Wind 40, Earth 42 |
| Sarutobi | Hiruzen Fire/Earth, Asuma and Konohamaru Wind | Fire 45, Wind 30, Earth 15 |
| Hatake | Kakashi Lightning (Chidori, Raikiri) | Lightning 70 |
| Yotsuki | A, Killer B, Darui: Lightning | Lightning 85 |
| Nara, Akimichi | Shikamaru Fire/Earth; Chōji Earth | Earth 40-45, Fire 20-30 |
| Shimura | Danzō Wind | Wind 72 |
| Fūma, Iburi | Fire / Wind; Iburi smoke = Fire | as listed in rules.json |
| Others | no clear canon | from the clan's own natures in its JSON |

**Two natures, very rarely fused (Mei Terumī):** Mei has both Lava and Boil from three born natures. In NOIRM,
born natures (natural affinity or more) can fuse in a crisis into their release (6 % plus 4 % per crisis, Dust ×0.35).
The long Fusion Trial stays the reliable, earned way.
