"""US0 experiment E3: verify historical pt_BR item names from Mojang's official language files.

Downloads only official, public Mojang assets (version manifest from Loom's cache, then
piston-meta version JSON, asset index and the pt_br language object from
resources.download.minecraft.net) and prints the names of a few items per version.
Nothing is written to disk.

Run: python3 -I historical_names.py
"""
import json
import os
import urllib.request

VERSIONS = ["1.8.9", "1.12.2", "1.13.2", "1.16.5", "1.20.1"]
JSON_KEYS = {"flint_and_steel": "item.minecraft.flint_and_steel", "elytra": "item.minecraft.elytra",
             "stick": "item.minecraft.stick"}
LANG_KEYS = {"flint_and_steel": "item.flintAndSteel.name", "elytra": "item.elytra.name", "stick": "item.stick.name"}


def get(url):
    request = urllib.request.Request(url, headers={"User-Agent": "unified-us0-discovery"})
    return urllib.request.urlopen(request, timeout=30).read()


def main():
    manifest = json.load(open(os.path.expanduser("~/.gradle/caches/fabric-loom/mojang_versions_manifest.json")))
    urls = {v["id"]: v["url"] for v in manifest["versions"]}
    for version in VERSIONS:
        meta = json.loads(get(urls[version]))
        objects = json.loads(get(meta["assetIndex"]["url"]))["objects"]
        for name in ("minecraft/lang/pt_br.json", "minecraft/lang/pt_br.lang", "minecraft/lang/pt_BR.lang"):
            if name not in objects:
                continue
            h = objects[name]["hash"]
            text = get("https://resources.download.minecraft.net/%s/%s" % (h[:2], h)).decode("utf-8")
            if name.endswith(".json"):
                table, keys = json.loads(text), JSON_KEYS
            else:
                table = dict(line.split("=", 1) for line in text.splitlines() if "=" in line)
                keys = LANG_KEYS
            print(version, name, h[:12], {item: table.get(key) for item, key in keys.items()})


if __name__ == "__main__":
    main()
