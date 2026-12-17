#!/usr/bin/env python3
"""Generate the small built-in compatibility aliases from the old MaterialMap.

The old map lived at
Bukkit-RainyRecipe/src/main/kotlin/top/rainydrm/util/MaterialMap.kt before this
optimisation. It is read from git history (or from --legacy-file) so the full
table is never shipped in the plugin again.

Inputs:
  * old MaterialMap (git revision or explicit file)
  * .tools/lang/<version>.json (from tools/fetch_mojang_lang.py)
  * .tools/api/items-1.20.4.txt (one Spigot 1.20.4 item Material per line)

Outputs:
  * src/main/resources/aliases_zh.yml
  * docs/alias-audit.md
"""
from __future__ import annotations

import argparse
import collections
import json
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LEGACY_PATH = "Bukkit-RainyRecipe/src/main/kotlin/top/rainydrm/util/MaterialMap.kt"
RESOURCE = ROOT / "Bukkit-RainyRecipe/src/main/resources/aliases_zh.yml"
AUDIT = ROOT / "docs/alias-audit.md"

# Material constants that were renamed after the 1.20.4 API used by the old map.
# The resolver picks the first candidate that exists on the running server.
RENAMED = {
    "SCUTE": ["turtle_scute", "scute"],
    "CHAIN": ["iron_chain", "chain"],
}


def load_legacy(path: str | None) -> str:
    if path:
        return Path(path).read_text(encoding="utf-8")
    return subprocess.check_output(
        ["git", "show", f"4cf081c:{LEGACY_PATH}"], cwd=ROOT, text=True, encoding="utf-8"
    )


def parse_legacy(source: str) -> list[tuple[str, str]]:
    # Strip comments so commented-out experiments aren't treated as aliases.
    text = "\n".join(re.sub(r"//.*", "", line) for line in source.splitlines())
    assignments = re.findall(r'biMap\["([^"]+)"\]\s*=\s*Material\.([A-Z0-9_]+)', text)
    # The old HashBiMap put one value per key; later assignments replaced earlier ones.
    final: dict[str, str] = {}
    for name, material in assignments:
        final[name] = material
    return list(final.items())


def quote(value: str) -> str:
    return json.dumps(value, ensure_ascii=False)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--legacy-file")
    parser.add_argument("--lang", default=".tools/lang/1.20.1.json")
    parser.add_argument("--items", default=".tools/api/items-1.20.4.txt")
    args = parser.parse_args()

    legacy = parse_legacy(load_legacy(args.legacy_file))
    lang = json.loads((ROOT / args.lang).read_text(encoding="utf-8"))
    raw_items = (ROOT / args.items).read_bytes()
    try:
        items_text = raw_items.decode("utf-16")
    except UnicodeDecodeError:
        items_text = raw_items.decode("utf-8")
    valid_items = {line.strip().lower() for line in items_text.splitlines() if line.strip()}

    def official_name(material_id: str) -> str | None:
        return lang.get(f"item.minecraft.{material_id}") or lang.get(
            f"block.minecraft.{material_id}"
        )

    # Official Chinese name -> valid item ids on the 1.20.4 API used by the old map.
    by_name: dict[str, set[str]] = collections.defaultdict(set)
    for material_id in valid_items:
        name = official_name(material_id)
        if name is not None:
            by_name[name].add(material_id)

    valid_legacy: list[tuple[str, str]] = []
    excluded_non_items: list[tuple[str, str]] = []
    for name, material in legacy:
        if material.lower() in valid_items:
            valid_legacy.append((name, material))
        else:
            excluded_non_items.append((name, material))

    aliases: dict[str, list[str]] = {}
    official_covered: list[tuple[str, str]] = []
    for name, material in valid_legacy:
        old_id = material.lower()
        if material in RENAMED:
            candidates = RENAMED[material]
        else:
            candidates = [old_id]
        if material in RENAMED:
            needed = True
        else:
            old_official = official_name(old_id)
            needed = old_official != name or by_name.get(name) != {old_id}
        if needed:
            # Last write wins if the old map assigned one Chinese name twice.
            aliases[name] = candidates
        else:
            official_covered.append((name, old_id))

    resource_lines = [
        "# 由 tools/generate_aliases.py 从旧版 MaterialMap 自动生成，请勿手工修改。",
        "# 这里只保存与官方译名不一致、或官方译名无法唯一确定物品的旧名称。",
        "# 值可以是英文 ID，也可以是按优先级排列的 ID 列表（用于适配改名物品）。",
        "aliases:",
    ]
    for name in sorted(aliases, key=lambda n: (aliases[n][0], n)):
        candidates = aliases[name]
        value = candidates[0] if len(candidates) == 1 else "[" + ", ".join(candidates) + "]"
        resource_lines.append(f"  {quote(name)}: {value}")
    RESOURCE.parent.mkdir(parents=True, exist_ok=True)
    RESOURCE.write_text("\n".join(resource_lines) + "\n", encoding="utf-8")

    AUDIT.parent.mkdir(parents=True, exist_ok=True)
    audit = [
        "# 旧中文名兼容审计",
        "",
        "本报告由 `tools/generate_aliases.py` 生成。",
        "",
        f"- 旧 `MaterialMap` 最终生效的名称数：{len(legacy)}",
        f"- 其中指向有效物品（Spigot API 1.20.4 `Material.isItem`）的名称数：{len(valid_legacy)}",
        f"- 已由官方译名直接覆盖、无需写入别名的名称数：{len(official_covered)}",
        f"- 写入 `aliases_zh.yml` 的兼容别名数：{len(aliases)}",
        f"- 旧表中指向非物品、按 P0 要求移除的名称数：{len(excluded_non_items)}",
        "",
        "## 兼容别名",
        "",
        "| 旧中文名 | 英文 ID（按优先级） |",
        "|---|---|",
    ]
    for name in sorted(aliases, key=lambda n: (aliases[n][0], n)):
        audit.append(f"| {name} | {', '.join(aliases[name])} |")
    audit += [
        "",
        "## 旧表中被移除的非物品名称",
        "",
        "这些条目在旧表中映射到 `AIR`、墙上告示牌、作物茎、盆栽、传送门等非物品常量，",
        "原本就无法作为合成原料或产物；按任务书 P0 第 7 条不再保留为物品名称。",
        "",
        "| 旧中文名 | 旧 Material 常量 |",
        "|---|---|",
    ]
    for name, material in sorted(excluded_non_items, key=lambda x: (x[1], x[0])):
        audit.append(f"| {name} | {material} |")
    AUDIT.write_text("\n".join(audit) + "\n", encoding="utf-8")

    print(f"legacy names: {len(legacy)}")
    print(f"valid legacy item names: {len(valid_legacy)}")
    print(f"covered by official translation: {len(official_covered)}")
    print(f"aliases written: {len(aliases)}")
    print(f"excluded non-items: {len(excluded_non_items)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
