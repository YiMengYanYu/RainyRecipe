#!/usr/bin/env python3
"""Ad-hoc analysis used while designing aliases_zh.yml."""
import collections
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
src = (ROOT / "Bukkit-RainyRecipe/src/main/kotlin/top/rainydrm/util/MaterialMap.kt").read_text(encoding="utf-8")
lines = [re.sub(r"//.*", "", line) for line in src.splitlines()]
pairs = re.findall(r'biMap\["([^"]+)"\]\s*=\s*Material\.([A-Z0-9_]+)', "\n".join(lines))
print("raw assignments", len(pairs))
final = {}
for name, mat in pairs:
    if name in final:
        print("duplicate legacy name:", name, final[name], "->", mat)
    final[name] = mat
pairs = list(final.items())
print("entries", len(pairs), "unique names", len(set(n for n, _ in pairs)), "unique mats", len(set(m for _, m in pairs)))

valid_text = (ROOT / ".tools/api/items-1.20.4.txt").read_bytes().decode("utf-16")
valid_items = set(line.strip().lower() for line in valid_text.splitlines() if line.strip())
invalid = [(n, m) for n, m in pairs if m.lower() not in valid_items]
print("legacy mappings to non-items in 1.20.4:", len(invalid))
for x in invalid:
    print("  NONITEM", x)
pairs = [(n, m) for n, m in pairs if m.lower() in valid_items]

lang = json.loads((ROOT / ".tools/lang/1.20.1.json").read_text(encoding="utf-8"))
byname = collections.defaultdict(list)
for k, v in lang.items():
    if k.startswith(("item.minecraft.", "block.minecraft.")):
        mid = k.split(".", 2)[2]
        byname[v].append((k.split(".")[0], mid))

mismatch = 0
missing = 0
same = 0
examples = []
for name, mat in pairs:
    mid = mat.lower()
    val = lang.get("item.minecraft." + mid) or lang.get("block.minecraft." + mid)
    if val is None:
        missing += 1
        examples.append(("MISSING", name, mat))
    elif val != name:
        mismatch += 1
        examples.append(("DIFF", name, mat, val))
    else:
        same += 1
print("same", same, "diff", mismatch, "missing", missing)
print("sample diff:")
for x in examples[:50]:
    print(x)
print("sample missing:")
for x in [x for x in examples if x[0] == "MISSING"][:60]:
    print(x)
print("byname old names ambiguous:", sum(1 for name, _ in pairs if len(byname.get(name, [])) > 1))
print("\nofficial duplicate names:")
for name, refs in sorted(byname.items(), key=lambda kv: -len(kv[1])):
    if len(refs) > 1:
        print(len(refs), name, [mid for _, mid in refs][:8])
