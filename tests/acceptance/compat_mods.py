#!/usr/bin/env python3
"""compat_mods.py <group> <minecraft> <folder>: puts the pinned test mods of one compatibility group
(compatibility-mods.json) into a test game's mods folder. Fetches a missing file, checks every SHA-256 and copies
nothing when one differs. Test games only (RV4: the recipe viewers on NeoForge and Forge)."""
import shutil
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import at4  # noqa: E402


def main(group, minecraft, folder):
    paths, problem = at4.compatibility_mods(group, minecraft, online=True)
    if problem:
        print(problem, file=sys.stderr)
        return 1
    for path in paths:
        shutil.copy(path, folder)
        print(f"test mod {path.name}")
    return 0


if __name__ == "__main__":
    sys.exit(main(*sys.argv[1:]))
