#!/usr/bin/env python3
"""Builds ideas.json for the genetics questions page (docs/research/genetics/questions/index.html).

Reads the research sessions' suggestion files and adds the orchestrator's curation:
the order, a short name per idea, canon picture searches, heads-up notes, and the
questions dropped because the mod already decided them (canon names and looks).

    python3 docs/research/genetics/questions/build.py [boruto.json] [naruto.json]

Defaults to docs/research/genetics/suggestions_{boruto,naruto}.json; a missing file is skipped.
"""
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
GEN = os.path.dirname(HERE)

# The order ideas appear in, per research file, plus everything the page needs that the research
# files don't carry. Ideas a file has that are not listed here are appended at the end.
CURATION = {
    # --- R1: Boruto-era science -------------------------------------------------------------
    "kawaki_body": {"short": "Kawaki body", "search": ["Kawaki arm transformation", "Kawaki blade arm Boruto", "Kawaki Two Blue Vortex"]},
    "kama_vessel": {"short": "Kāma", "search": ["Boruto Karma seal spreading", "Boruto Karma horn", "Kawaki Karma seal"]},
    "prosthetics": {"short": "Prosthetics", "search": ["Naruto prosthetic arm Boruto", "Kawaki prosthetic arm", "Ao prosthetic Boruto"]},
    "amado_lab": {"short": "Amado", "search": ["Amado Boruto", "Amado Kara scientist lab"]},
    "science_clones": {"short": "Clones", "search": ["Delta Kara Boruto", "Kashin Koji mask", "Amado Akebi"],
                        "drop": ["Canon"],
                        "headsup": "Orochimaru's way, growing a new child, is Mitsuki vat in the Naruto ideas, and Shin's spare-part copies are Organ bank. You can pick all three or just one."},
    "kara_faction": {"short": "Kara", "search": ["Kara Inners Boruto", "Boro transformation Boruto", "Victor Kara Boruto"],
                      "drop": ["Canon name"]},
    "kote_cartridges": {"short": "Kote", "search": ["Boruto Kote gauntlet", "Boruto scientific ninja tool chunin exam"]},
    "shinjutsu_implants": {"short": "Shinjutsu", "search": ["Eida Boruto", "Daemon Boruto", "Shibai Otsutsuki"],
                            "drop": ["Canon"]},
    "chakra_fruit": {"short": "Chakra fruit", "search": ["chakra fruit God Tree", "Momoshiki eats Kinshiki", "Momoshiki palm Rinnegan"],
                      "drop": ["Looks"],
                      "headsup": "You put the Rinnegan on hold. The palm eyes and the third eye here are Rinnegan; a 'yes' lifts the hold for these bosses only."},
    "god_trees": {"short": "God Trees", "search": ["Claw Grime Boruto", "Boruto Two Blue Vortex Shinju", "Jura Shinju Boruto"]},
    "jogan_possession": {"short": "Jōgan", "search": ["Boruto Jogan eye", "Boruto Two Blue Vortex eye", "Momoshiki possesses Boruto"]},
    "nue_summon": {"short": "Nue", "search": ["Nue Boruto Sumire", "Nue Boruto anime"]},
    # --- R2: Naruto-era bodies (builds on what the mod has first) ------------------------------
    "level2_forms": {"short": "Level 2", "search": ["curse mark level 2 Sound Four", "Sasuke curse mark level 2 wings", "Kimimaro curse mark level 2"],
                      "drop": ["Canon look"]},
    "kabuto_dna_stacking": {"short": "Kabuto path", "search": ["Kabuto snake form", "Kabuto sage mode horns", "Kabuto Ryuchi Cave"]},
    "artificial_human": {"short": "Mitsuki vat", "search": ["Mitsuki sage transformation", "Mitsuki clones Orochimaru lab", "Log Mitsuki Boruto"],
                          "headsup": "Three kinds of clone came out of the research: Amado copies a person (Clones), Orochimaru grows a new child (this one), and Shin keeps spare-part copies (Organ bank). You can pick all three or just one."},
    "shin_organ_bank": {"short": "Organ bank", "search": ["Shin Uchiha Sharingan body", "Shin Uchiha clones"]},
    "danzo_arm": {"short": "Danzō arm", "search": ["Danzo Sharingan arm", "Danzo arm Hashirama face", "Danzo arm wood release"]},
    "madara_graft": {"short": "Senju graft", "search": ["Madara Hashirama face chest", "Madara Rinnegan awakening"],
                      "headsup": "You put the Rinnegan on hold. This graft is the canon road to it. 'Build it' lifts the hold for this road only; or pick 'Nobody, cosmetic only' under who wakes it to get the graft without the Rinnegan for now."},
    "white_zetsu_army": {"short": "White Zetsu", "search": ["White Zetsu army", "Infinite Tsukuyomi cocoons God Tree", "Guruguru Obito"],
                          "headsup": "The God Tree cocoons overlap with God Trees in the Boruto ideas; the two can share one late-game tree event."},
    "kakuzu_hearts": {"short": "Kakuzu", "search": ["Kakuzu masks heart", "Kakuzu threads Earth Grudge", "Kakuzu mask monsters"]},
    "human_puppet": {"short": "Puppets", "search": ["Sasori human puppet", "Sasori true form core", "Third Kazekage puppet iron sand"]},
    "parasite_twin": {"short": "Sakon twin", "search": ["Sakon Ukon", "Ukon inside Kiba"]},
    "pain_receivers": {"short": "Receivers", "search": ["Pain chakra receivers", "Nagato walker chakra rods", "Six Paths of Pain"],
                        "headsup": "You put Pain and the Rinnegan on hold. This is Pain's technique without Pain himself; canon needs the Rinnegan, so the suggested answer adds a weak lab version that doesn't."},
    "chimera_technique": {"short": "Chimera", "search": ["Hiruko Will of Fire", "Hiruko chimera Naruto movie"]},
}

FILES = [
    ("Boruto", "Boruto-era science", "suggestions_boruto.json"),
    ("Naruto", "Naruto-era bodies", "suggestions_naruto.json"),
]

REC = re.compile(r"\s*\(Recommended\)\s*$")


def clean_question(q, ident):
    opts = []
    for o in q["options"]:
        label = o["label"]
        opts.append({"label": REC.sub("", label).strip(), "description": o.get("description", ""),
                     "rec": bool(REC.search(label))})
    return {"id": ident, "header": q.get("header", ""), "question": q["question"], "options": opts}


def main(argv):
    paths = argv[1:] or [os.path.join(GEN, f) for _, _, f in FILES]
    ideas, eras = [], []
    for (era, era_title, _), path in zip(FILES, paths):
        if not os.path.exists(path):
            print("skip (missing):", path)
            continue
        data = json.load(open(path, encoding="utf-8"))["suggestions"]
        order = {k: i for i, k in enumerate(CURATION)}
        data.sort(key=lambda s: order.get(s["id"], 10_000))
        eras.append({"id": era, "title": era_title})
        for s in data:
            cur = CURATION.get(s["id"], {})
            drop = set(cur.get("drop", []))
            qs = [clean_question(q, f"{s['id']}__{q.get('header') or i}")
                  for i, q in enumerate(s["questions"]) if q.get("header") not in drop]
            # Question ids must be unique and db-path safe.
            seen = set()
            for i, q in enumerate(qs):
                base = re.sub(r"[^A-Za-z0-9_.-]+", "-", q["id"]).strip("-")
                ident = base
                while ident in seen:
                    ident = f"{base}-{i}"
                seen.add(ident)
                q["id"] = ident
            if len(qs) < 5:
                print(f"WARNING: {s['id']} has only {len(qs)} questions after dropping")
            ideas.append({
                "id": s["id"], "era": era, "short": cur.get("short") or s["title"].split(":")[0][:14],
                "title": s["title"], "pitch": s.get("pitch", ""), "canon": s.get("canon", ""),
                "tier": s.get("tier", ""), "crazy": s.get("crazy_canon", []), "visuals": s.get("visuals", ""),
                "fits": s.get("fits", []), "search": cur.get("search") or [s["title"].split(":")[0] + " Naruto"],
                "headsup": cur.get("headsup", ""), "questions": qs,
            })
    for n, idea in enumerate(ideas, 1):
        idea["n"] = n
    out = {"eras": eras, "ideas": ideas}
    dest = os.path.join(HERE, "ideas.json")
    with open(dest, "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, separators=(",", ":"))
    total = sum(len(i["questions"]) for i in ideas)
    print(f"{len(ideas)} ideas, {total} questions (+{len(ideas)} build-it picks) -> {dest} ({os.path.getsize(dest)//1024} KB)")


if __name__ == "__main__":
    main(sys.argv)
