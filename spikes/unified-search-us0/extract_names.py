"""US0 experiment input: item display names from the local Minecraft 26.3 assets (Loom cache).

Reads only files already on this machine (no network): the item list from
assets/minecraft/items/*.json in Loom's minecraft-client.jar, en_us from the same jar,
and the other languages from Loom's asset index. Writes build/names.tsv
(id, then one column per language). The output is Mojang data: it is generated
locally and never committed (build/ is git-ignored).

Name key rule (approximation, stated in the discovery): item.minecraft.<id> if it
exists, else block.minecraft.<id>. Items whose name comes from components
(potions, banners with patterns, ...) keep their base name.

Run: python3 -I extract_names.py [--loom ~/.gradle/caches/fabric-loom]
"""
import argparse
import json
import os
import sys
import zipfile

LANGS = ["en_us", "pt_br", "pt_pt", "es_es", "de_de", "fr_fr", "ru_ru", "el_gr", "tr_tr",
         "ja_jp", "zh_cn", "ko_kr", "ar_sa", "he_il", "hi_in", "th_th", "vi_vn"]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--loom", default=os.path.expanduser("~/.gradle/caches/fabric-loom"))
    parser.add_argument("--version", default="26.3")
    args = parser.parse_args()
    jar = zipfile.ZipFile(os.path.join(args.loom, args.version, "minecraft-client.jar"))
    ids = sorted(n[len("assets/minecraft/items/"):-len(".json")] for n in jar.namelist()
                 if n.startswith("assets/minecraft/items/") and n.endswith(".json"))
    indexes = sorted(f for f in os.listdir(os.path.join(args.loom, "assets", "indexes"))
                     if f.startswith(args.version + "-"))
    objects = json.load(open(os.path.join(args.loom, "assets", "indexes", indexes[-1])))["objects"]
    tables = {}
    for lang in LANGS:
        if lang == "en_us":
            tables[lang] = json.loads(jar.read("assets/minecraft/lang/en_us.json"))
            continue
        entry = objects.get("minecraft/lang/%s.json" % lang)
        if entry is None:
            print("missing language", lang, file=sys.stderr)
            continue
        h = entry["hash"]
        tables[lang] = json.load(open(os.path.join(args.loom, "assets", "objects", h[:2], h), encoding="utf-8"))
    langs = [l for l in LANGS if l in tables]
    os.makedirs("build", exist_ok=True)
    missing = 0
    with open("build/names.tsv", "w", encoding="utf-8") as out:
        out.write("id\t" + "\t".join(langs) + "\n")
        for item in ids:
            key = "item.minecraft." + item
            if key not in tables["en_us"]:
                key = "block.minecraft." + item
            if key not in tables["en_us"]:
                missing += 1
                continue
            row = ["minecraft:" + item] + [tables[l].get(key, tables["en_us"][key]).replace("\t", " ") for l in langs]
            out.write("\t".join(row) + "\n")
    print("items %d, without a base name key %d, languages %s" % (len(ids), missing, ",".join(langs)))


if __name__ == "__main__":
    main()
