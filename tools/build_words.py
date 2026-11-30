"""Kelime listesini app/src/main/assets/words.json dosyasına yazar.

Kullanım: python tools/build_words.py
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from words_academic import ACADEMIC  # noqa: E402
from words_academic2 import ACADEMIC2  # noqa: E402
from words_academic3 import ACADEMIC3  # noqa: E402
from words_other import PHRASAL, SCIENCE  # noqa: E402
try:
    from words_more import PHRASAL2, SCIENCE2  # noqa: E402
except ImportError:
    PHRASAL2, SCIENCE2 = [], []

out = []
seen = set()
for cat, rows in (("academic", ACADEMIC + ACADEMIC2 + ACADEMIC3), ("phrasal", PHRASAL + PHRASAL2),
                  ("science", SCIENCE + SCIENCE2)):
    for r in rows:
        w, ipa, pos, tr, syn, ex, ex_tr, f, img = r
        key = w.lower()
        if key in seen:
            raise SystemExit("tekrar eden kelime: " + w)
        seen.add(key)
        synonyms = [s.strip() for s in syn.split(",") if s.strip() and s.strip() != "—"]
        out.append({"w": w, "ipa": ipa, "pos": pos, "tr": tr, "syn": synonyms, "ex": ex,
                    "exTr": ex_tr, "cat": cat, "f": f, "img": img})

dest = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "words.json")
with open(dest, "w", encoding="utf-8") as fh:
    json.dump(out, fh, ensure_ascii=False, indent=1)
print(f"{len(out)} kelime yazıldı -> {os.path.normpath(dest)}")
