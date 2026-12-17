#!/usr/bin/env python3
"""Fetch Mojang's official zh_cn.json for one or more Minecraft versions.

The cache layout mirrors .tools/lang/<version>.json so the aliases generator
and the smoke-test preparation script can run without touching the plugin's
own cache.
"""
from __future__ import annotations

import hashlib
import json
import sys
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CACHE = ROOT / ".tools" / "lang"
UA = "RainyRecipe-BuildTools/1.0 (offline build cache)"


def get_json(url: str):
    request = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(request, timeout=60) as response:
        return json.load(response)


def get_bytes(url: str) -> bytes:
    request = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(request, timeout=120) as response:
        return response.read()


def fetch(version: str) -> Path:
    target = CACHE / f"{version}.json"
    if target.exists():
        json.loads(target.read_text(encoding="utf-8"))
        return target
    manifest = get_json("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")
    entry = next((v for v in manifest["versions"] if v["id"] == version), None)
    if entry is None:
        raise SystemExit(f"version {version} not found in Mojang manifest")
    version_json = get_json(entry["url"])
    asset_index = get_json(version_json["assetIndex"]["url"])
    obj = asset_index["objects"]["minecraft/lang/zh_cn.json"]
    digest = obj["hash"]
    url = f"https://resources.download.minecraft.net/{digest[:2]}/{digest}"
    data = get_bytes(url)
    actual = hashlib.sha1(data).hexdigest()
    if actual != digest or len(data) != obj["size"]:
        raise SystemExit(f"hash/size mismatch for {version}: {actual} != {digest}")
    CACHE.mkdir(parents=True, exist_ok=True)
    target.write_bytes(data)
    print(f"fetched {version}: {len(data)} bytes, sha1={digest}")
    return target


if __name__ == "__main__":
    versions = sys.argv[1:] or ["1.20.1", "1.20.4", "1.21.11", "26.4"]
    for version in versions:
        print(fetch(version))
