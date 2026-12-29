#!/usr/bin/env python3
"""A Forge mod that does nothing but carry another MixinExtras, as many mods do (test only, never distributed).

Below Forge 60 Unified's Forge JAR nests MixinExtras itself. Beside this mod Forge has two copies to choose from; it must
take one of them, the newer, and Unified must start and work:

    MC=1.21.1 bash tests/packaged/settings.sh start forge with-mixinextras
"""
import hashlib
import json
import pathlib
import sys
import urllib.request
import zipfile

VERSION = "0.4.1"  # Maven Central, checked 2026-12-29
URL = f"https://repo1.maven.org/maven2/io/github/llamalad7/mixinextras-forge/{VERSION}/mixinextras-forge-{VERSION}.jar"
SHA256 = "9d48cb0a40299d283248fdad8b02c6d175c45b27f9bec48ef63d7ee8a4ee3066"
MODS_TOML = """modLoader="lowcodefml"
loaderVersion="[1,)"
license="Test fixture"
[[mods]]
modId="mixinextras_neighbour"
version="1.0.0"
displayName="MixinExtras neighbour (test)"
"""


def main(folder: pathlib.Path) -> None:
    request = urllib.request.Request(URL, headers={"User-Agent": "unified-tests"})
    with urllib.request.urlopen(request, timeout=60) as response:
        library = response.read()
    if hashlib.sha256(library).hexdigest() != SHA256:
        raise SystemExit(f"unexpected bytes from {URL}")
    path = f"META-INF/jarjar/mixinextras-forge-{VERSION}.jar"
    metadata = {"jars": [{"identifier": {"group": "io.github.llamalad7", "artifact": "mixinextras-forge"},
                          "version": {"range": f"[{VERSION},)", "artifactVersion": VERSION},
                          "path": path, "isObfuscated": False}]}
    folder.mkdir(parents=True, exist_ok=True)
    target = folder / "mixinextras-neighbour.jar"
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as jar:
        jar.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\n\r\n")
        jar.writestr("META-INF/mods.toml", MODS_TOML)
        # Without it Forge stops at its own warning screen (broken resources).
        jar.writestr("pack.mcmeta", '{"pack": {"pack_format": 34, "description": "Test fixture"}}')
        jar.writestr("META-INF/jarjar/metadata.json", json.dumps(metadata, indent=2))
        jar.writestr(path, library)
    print(target)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("usage: neighbour_mod.py <folder>")
    main(pathlib.Path(sys.argv[1]))
