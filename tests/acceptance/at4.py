"""AT4 support for the acceptance runner: focus guard, optimization mods, Fast profile selection, tick health and
instance accounting. Standard library only; development only. Behaviour and limits:
docs/architecture/autonomous-acceptance.md ("AT4") and tests/acceptance/README.md ("Fast Acceptance")."""

import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import time
import urllib.request

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
MODS_MANIFEST = HERE / "optimization-mods.json"
# SA3.3: test-only compatibility mods (InventoryProfilesNext), loaded only by the cases that name their group.
COMPAT_MANIFEST = HERE / "compatibility-mods.json"
MOD_CACHE = Path(os.environ.get("UNIFIED_TEST_MOD_CACHE") or Path.home() / ".cache/unified/test-mods")
CI_VARIABLES = ("CI", "GITHUB_ACTIONS")


# ---------------------------------------------------------------- instance accounting

def instances(case):
    """Minecraft JVMs a case runs at once: {"client": n, "server": m}. Empty for cases that start no game."""
    kind = case["kind"]
    if kind in ("eula-preflight", "timeout"):
        return {}
    if kind == "server-spike":
        return {"server": 1}
    if kind == "lan":
        counts = {"client": len(case.get("roles") or ("host", "guest"))}
        if case.get("network") == "dedicated-tcp":
            counts["server"] = 1
        return counts
    if kind in ("portability", "client-probe"):
        return {"client": 1}
    tasks = " ".join(case.get("tasks") or [case.get("task") or ""])
    separate_server = case.get("network") == "dedicated-tcp" or "Dedicated" in tasks or "Paper" in tasks
    return {"client": 1, "server": 1} if separate_server else {"client": 1}


# ---------------------------------------------------------------- focus guard

FOCUS_SCRIPT = """
var tag = %(tag)s;
workspace.windowAdded.connect(function (w) { if (w) print(tag + " added pid=" + w.pid); });
workspace.windowActivated.connect(function (w) { if (w) print(tag + " activated pid=" + w.pid); });
"""
LINE = re.compile(r"(UNIFIED-FOCUS-\S+) (added|activated) pid=(\d+)")


def parse_focus(lines, tag, pids):
    """{"added": [...], "activated": [...]} for the owned pids, from KWin journal lines."""
    seen = {"added": [], "activated": []}
    for line in lines:
        match = LINE.search(line)
        if match and match.group(1) == tag and int(match.group(3)) in pids:
            seen[match.group(2)].append(int(match.group(3)))
    return seen


class FocusGuard:
    """A KWin script (loaded once per run through D-Bus, unloaded at the end) that records which windows are added
    and activated. After each case, the case's own game PIDs must have been added and never activated. Changes no
    KWin, Plasma or input setting; reads the user's journal, where KWin prints script output."""

    def __init__(self, directory):
        self.tag = f"UNIFIED-FOCUS-{os.getpid()}-{int(time.time())}"
        self.name = self.tag.lower()
        self.path = directory / "focus-guard.js"
        self.path.write_text(FOCUS_SCRIPT % {"tag": json.dumps(self.tag)}, encoding="utf-8")
        self.loaded = False

    @staticmethod
    def problem(env=None):
        """Why focus isolation cannot be verified here, or None. CI and sessions without a desktop have no PO to
        protect: None with no guard. A Linux desktop without KWin scripting or a readable journal cannot be verified."""
        env = os.environ if env is None else env
        if any(env.get(name) for name in CI_VARIABLES):
            return None
        if sys.platform != "linux":
            return f"{sys.platform}: background focus isolation is validated on Linux/KWin only"
        if not (env.get("WAYLAND_DISPLAY") or env.get("DISPLAY")):
            return None
        if not shutil.which("qdbus6") or not shutil.which("journalctl"):
            return "KWin scripting (qdbus6) or the user journal (journalctl) is unavailable"
        return None

    @staticmethod
    def needed(env=None):
        env = os.environ if env is None else env
        return (sys.platform == "linux" and not any(env.get(n) for n in CI_VARIABLES)
                and bool(env.get("WAYLAND_DISPLAY") or env.get("DISPLAY")))

    def start(self):
        def qdbus(*args):
            return subprocess.run(["qdbus6", "org.kde.KWin", *args], check=True, capture_output=True,
                                  text=True).stdout.strip()
        qdbus("/Scripting", "org.kde.kwin.Scripting.unloadScript", self.name)
        script = qdbus("/Scripting", "org.kde.kwin.Scripting.loadScript", str(self.path), self.name)
        qdbus(f"/Scripting/Script{script}", "org.kde.kwin.Script.run")
        self.loaded = True

    def stop(self):
        if self.loaded:
            subprocess.run(["qdbus6", "org.kde.KWin", "/Scripting", "org.kde.kwin.Scripting.unloadScript",
                            self.name], capture_output=True)
            self.loaded = False

    def check(self, pids, since):
        """{"added": [...], "activated": [...], "lines": n} for pids since the epoch time `since`."""
        time.sleep(0.5)  # journald delivery
        try:
            out = subprocess.run(["journalctl", "--user", "--since", f"@{int(since) - 1}", "-o", "cat",
                                  "--no-pager", "-g", self.tag], capture_output=True, text=True, timeout=20).stdout
        except (OSError, subprocess.SubprocessError):
            return None
        lines = out.splitlines()
        seen = parse_focus(lines, self.tag, set(pids))
        seen["lines"] = len(lines)
        return seen


def focus_verdict(seen, pids):
    """(ok, detail) for a case's focus evidence."""
    if seen is None:
        return False, "focus evidence unreadable (journalctl)"
    if not pids:
        return True, "no game window owned by this case"
    if seen["activated"]:
        return False, f"a test window took focus (pid {sorted(set(seen['activated']))})"
    if not seen["added"]:
        return False, "the guard never saw this case's game window; focus isolation not verified"
    return True, f"{len(set(seen['added']))} test window(s) mapped, never activated"


# ---------------------------------------------------------------- optimization mods

def load_mods():
    return json.loads(MODS_MANIFEST.read_text(encoding="utf-8"))


def sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as source:
        for chunk in iter(lambda: source.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def compatibility_mods(group, minecraft, online=False, cache=None, manifest=None):
    """(paths, problem): the verified JARs of one compatibility group (SA3.3) for one target, fetched and checked
    exactly like the optimization mods."""
    manifest = manifest or json.loads(COMPAT_MANIFEST.read_text(encoding="utf-8"))
    entries = [m for m in manifest["mods"] if m["group"] == group]
    if not entries:
        return [], f"unknown compatibility group {group}"
    return optimization_mods(minecraft, online, cache, {"mods": entries}, f"{group} compatibility")


def optimization_mods(minecraft, online=False, cache=None, manifest=None, kind="optimization"):
    """(paths, problem): the verified optimization-mod JARs for one target. Missing files are fetched only when
    online; a mismatch is never used, and nothing is substituted."""
    cache = cache or MOD_CACHE
    manifest = manifest or load_mods()
    entries = [m for m in manifest["mods"] if m["minecraft"] == minecraft]
    if not entries:
        return [], f"no {kind} mods pinned for Minecraft {minecraft}"
    paths = []
    for entry in entries:
        path = cache / entry["file"]
        if not path.is_file():
            if not online:
                return [], f"{entry['file']} is not cached; rerun with --online to fetch the pinned mod"
            cache.mkdir(parents=True, exist_ok=True)
            with tempfile.NamedTemporaryFile(dir=cache, delete=False) as part:
                with urllib.request.urlopen(urllib.request.Request(
                        entry["url"], headers={"User-Agent": "unified-test-infra"}), timeout=60) as source:
                    shutil.copyfileobj(source, part)
            Path(part.name).replace(path)
        if sha256(path) != entry["sha256"]:
            return [], f"{entry['file']}: SHA-256 differs from the {kind} mod manifest; not used"
        paths.append(path)
    return paths, None


# ---------------------------------------------------------------- Fast profile

def fast_selection(manifest, features=(), changed=None):
    """(feature names, case IDs) for the Fast profile: the features named, or those whose paths match the changed
    files, or every feature; plus the regressions every Fast run carries."""
    fast = manifest["fast"]
    names = list(features)
    if changed:
        for name, feature in fast["features"].items():
            if any(path.startswith(prefix) for path in changed for prefix in feature.get("paths", ())):
                names.append(name)
    if not names:
        names = list(fast["features"])
    unknown = [name for name in names if name not in fast["features"]]
    if unknown:
        raise ValueError(f"unknown Fast feature(s): {', '.join(unknown)}")
    ids = []
    for name in dict.fromkeys(names):
        ids.extend(fast["features"][name]["cases"])
    ids.extend(fast.get("regressions", ()))
    return list(dict.fromkeys(names)), list(dict.fromkeys(ids))


def changed_files():
    """Files changed against origin/main plus the working tree (for --changed)."""
    def git(*args):
        try:
            return subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True,
                                  check=True).stdout.split()
        except (OSError, subprocess.CalledProcessError):
            return []
    return sorted(set(git("diff", "--name-only", "origin/main...HEAD") + git("diff", "--name-only", "HEAD")))


def options_text(data_version, fast_options=None):
    lines = [f"version:{data_version}", "maxFps:30", "showSubtitles:true", "narrator:0"]
    for key, value in (fast_options or {}).items():
        lines.append(f"{key}:{value}")
    return "\n".join(lines) + "\n"


# ---------------------------------------------------------------- tick health and startup counts

OVERLOAD = re.compile(r"Can't keep up! Is the server overloaded\? Running (\d+)ms or (\d+) ticks behind")
STARTS = ("Created window using SDL video driver", "Starting integrated minecraft server",
          "Starting Minecraft server on")
BACKEND = re.compile(r"Using graphics backend (\S+), using drivers: (.+)$")


def log_diagnostics(logs):
    """Tick health, game and server starts and graphics backends from a case's launch logs."""
    overloads, behind, starts, backends = 0, 0, {s: 0 for s in STARTS}, []
    for log in logs:
        try:
            text = Path(log).read_text(encoding="utf-8", errors="replace")
        except OSError:
            continue
        for line in text.splitlines():
            if match := OVERLOAD.search(line):
                overloads += 1
                behind = max(behind, int(match.group(2)))
            for marker in STARTS:
                if marker in line:
                    starts[marker] += 1
            if match := BACKEND.search(line):
                backends.append(f"{match.group(1)}: {match.group(2).strip()}")
    return {"tick_overload_warnings": overloads, "max_ticks_behind": behind,
            "sustained_overload": overloads >= 3,
            "client_windows": starts[STARTS[0]], "integrated_servers": starts[STARTS[1]],
            "dedicated_servers": starts[STARTS[2]], "graphics_backends": sorted(set(backends))}
