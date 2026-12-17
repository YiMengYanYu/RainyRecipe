#!/usr/bin/env python3
"""Build the bundled, offline Chinese language pack from official Mojang data.

For every Mojang release version >= 1.20.1 this script fetches
minecraft/lang/zh_cn.json (SHA-1 verified) and merges all versions into one
compact gzip bundle:

  * base: the complete item/block translation map of the oldest version;
  * versions: the release version markers, in ascending semantic order;
  * overrides: per-version deltas (changed/added keys, and null for removed keys).

Only item.minecraft.* / block.minecraft.* string keys are kept. At runtime the
plugin selects the newest version marker <= the server's Minecraft version and
applies just those deltas, so identical translations are stored only once.
"""
from __future__ import annotations

import argparse
import collections
import gzip
import hashlib
import json
import re
import sys
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CACHE = ROOT / ".tools" / "lang"
OUTPUT = ROOT / "Bukkit-RainyRecipe" / "src" / "main" / "resources" / "lang" / "zh_cn_versions.json.gz"
UA = "RainyRecipe-BuildTools/1.0 (offline language pack builder)"
MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"


def get_json(url: str):
    request = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(request, timeout=60) as response:
        return json.load(response)


def get_bytes(url: str) -> bytes:
    request = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(request, timeout=120) as response:
        return response.read()


def version_key(version: str) -> tuple[int, ...]:
    numbers = []
    for part in version.split(".")[:3]:
        match = re.match(r"^\d+", part)
        numbers.append(int(match.group(0)) if match else 0)
    return tuple(numbers)


def load_release_versions(manifest: dict) -> list[str]:
    releases = [
        entry["id"]
        for entry in manifest["versions"]
        if entry.get("type") == "release" and version_key(entry["id"]) >= (1, 20, 1)
    ]
    return sorted(set(releases), key=version_key)


def load_zh_cn(version: str, manifest: dict) -> dict:
    target = CACHE / f"{version}.json"
    if target.exists():
        return json.loads(target.read_text(encoding="utf-8"))
    entry = next((item for item in manifest["versions"] if item["id"] == version), None)
    if entry is None:
        raise SystemExit(f"version {version} is missing from Mojang manifest")
    version_json = get_json(entry["url"])
    asset_index = get_json(version_json["assetIndex"]["url"])
    obj = asset_index["objects"]["minecraft/lang/zh_cn.json"]
    digest = obj["hash"]
    data = get_bytes(f"https://resources.download.minecraft.net/{digest[:2]}/{digest}")
    actual = hashlib.sha1(data).hexdigest()
    if actual != digest or len(data) != obj["size"]:
        raise SystemExit(f"hash/size mismatch for zh_cn.json of {version}")
    CACHE.mkdir(parents=True, exist_ok=True)
    target.write_bytes(data)
    return json.loads(data.decode("utf-8"))


def relevant_translations(raw: dict) -> dict[str, str]:
    result = {}
    for key, value in raw.items():
        if not key.startswith(("item.minecraft.", "block.minecraft.")):
            continue
        if isinstance(value, str):
            result[key] = value
    return result


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", default=str(OUTPUT))
    args = parser.parse_args()

    manifest = get_json(MANIFEST_URL)
    versions = load_release_versions(manifest)
    if not versions:
        raise SystemExit("no release versions found")

    base: dict[str, str] = {}
    effective: dict[str, str] = {}
    overrides: dict[str, dict[str, str | None]] = {}
    file_hashes: dict[str, str] = {}

    for index, version in enumerate(versions):
        path = CACHE / f"{version}.json"
        if path.exists():
            file_hashes[version] = hashlib.sha1(path.read_bytes()).hexdigest()
        raw = load_zh_cn(version, manifest)
        current = relevant_translations(raw)
        if index == 0:
            base = dict(sorted(current.items()))
            effective = dict(current)
            file_hashes.setdefault(version, hashlib.sha1(json.dumps(raw).encode()).hexdigest())
            continue
        delta: dict[str, str | None] = {}
        for key, value in current.items():
            if effective.get(key) != value:
                delta[key] = value
        for key in effective:
            if key not in current:
                delta[key] = None
        if delta:
            overrides[version] = dict(sorted(delta.items()))
        effective = dict(current)
        file_hashes.setdefault(version, hashlib.sha1(json.dumps(raw).encode()).hexdigest())

    bundle = {
        "schema": 1,
        "source": "Mojang official zh_cn.json (all release versions >= 1.20.1)",
        "baseVersion": versions[0],
        "versions": versions,
        "base": base,
        "overrides": overrides,
    }
    raw_json = json.dumps(bundle, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    with output.open("wb") as handle:
        with gzip.GzipFile(filename="", mode="wb", fileobj=handle, mtime=0, compresslevel=9) as gz:
            gz.write(raw_json)

    groups: dict[str, list[str]] = collections.defaultdict(list)
    for version, digest in file_hashes.items():
        groups[digest].append(version)
    print(f"release versions: {len(versions)} ({versions[0]} .. {versions[-1]})")
    print(f"distinct official zh_cn files: {len(groups)}")
    for digest, members in groups.items():
        print(f"  {digest[:12]} x{len(members)}: {', '.join(members)}" if len(members) > 1
              else f"  {digest[:12]}: {members[0]}")
    print(f"base translations: {len(base)}")
    print(f"override versions: {len(overrides)} ({', '.join(overrides) or 'none; all versions share the same translations'})")
    print(f"bundle: {output} ({output.stat().st_size} bytes gzip, {len(raw_json)} bytes json)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
