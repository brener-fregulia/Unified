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
import threading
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

# The guard prints a "ready" line as soon as KWin runs it, so the runner knows its output reaches the journal before
# any graphical case is admitted (SA4.1 final qualification: in one session KWin script output silently stopped
# reaching the journal, and a blind guard is not evidence).
FOCUS_SCRIPT = """
var tag = %(tag)s;
print(tag + " ready");
workspace.windowAdded.connect(function (w) { if (w) print(tag + " added pid=" + w.pid + " input=" + w.wantsInput); });
workspace.windowActivated.connect(function (w) { if (w) print(tag + " activated pid=" + w.pid); });
"""
# A one-line script that proves, at a given moment, that KWin still runs scripts and their output still reaches the
# journal. Loaded, read back and unloaded around every graphical case.
CANARY_SCRIPT = "print(%(line)s);\n"
LINE = re.compile(r"(UNIFIED-FOCUS-\S+) (added|activated) pid=(\d+)")
JOURNAL_WAIT = 10.0  # seconds for a script's line to reach the journal


class MonitorUnavailable(Exception):
    """The focus monitor cannot produce evidence now (KWin scripting or the journal path is not working)."""


def parse_focus(lines, tag, pids):
    """{"added": [...], "activated": [...]} for the owned pids, from KWin journal lines."""
    seen = {"added": [], "activated": []}
    for line in lines:
        match = LINE.search(line)
        if match and match.group(1) == tag and int(match.group(3)) in pids:
            seen[match.group(2)].append(int(match.group(3)))
            # Evidence only (SA4.1): a test window KWin counts as wanting input can be activated later.
            if match.group(2) == "added" and line.rstrip().endswith("input=true"):
                seen.setdefault("wants_input", []).append(int(match.group(3)))
    return seen


def guard_registry(env=None):
    """Where runners record the KWin guard scripts they loaded, so a later runner unloads those a killed one left."""
    env = os.environ if env is None else env
    base = env.get("XDG_RUNTIME_DIR") or tempfile.gettempdir()
    return Path(base) / f"unified-focus-guards-{os.getuid() if hasattr(os, 'getuid') else 'user'}"


def _alive(pid):
    try:
        os.kill(pid, 0)
    except ProcessLookupError:
        return False
    except PermissionError:
        return True
    return True


class FocusGuard:
    """A KWin script (loaded once per run through D-Bus, unloaded at the end) that records which windows are added
    and activated. After each case, the case's own game PIDs must have been added and never activated. The guard
    proves it works: its own "ready" line at start, and a canary script before and after every graphical case. Changes
    no KWin, Plasma or input setting; reads the user's journal, where KWin prints script output."""

    def __init__(self, directory, registry=None, run=subprocess.run):
        self.tag = f"UNIFIED-FOCUS-{os.getpid()}-{int(time.time())}"
        self.name = self.tag.lower()
        self.directory = directory
        self.path = directory / "focus-guard.js"
        self.path.write_text(FOCUS_SCRIPT % {"tag": json.dumps(self.tag)}, encoding="utf-8")
        self.registry = registry or guard_registry()
        self.run = run
        self.loaded = False
        self.canaries = 0
        self.lock = threading.Lock()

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

    def _qdbus(self, *args, check=True):
        return self.run(["qdbus6", "org.kde.KWin", *args], check=check, capture_output=True, text=True,
                        timeout=20).stdout.strip()

    def _load(self, path, name):
        self._qdbus("/Scripting", "org.kde.kwin.Scripting.unloadScript", name, check=False)
        script = self._qdbus("/Scripting", "org.kde.kwin.Scripting.loadScript", str(path), name)
        if not script.lstrip("-").isdigit() or int(script) < 0:
            raise MonitorUnavailable(f"KWin refused to load {name} ({script!r})")
        # Not /Scripting/Script<id>.run: KWin reuses ids after unloads, so that path can name another loaded script
        # and this one never runs (Verified 2026-12-20; it blocked SA4.1 Fast cases while placement scripts came and
        # went). Scripting.start runs every loaded script not yet started, nothing twice (mclaunch.run_kwin_script).
        self._qdbus("/Scripting", "org.kde.kwin.Scripting.start")

    def _unload(self, name):
        try:
            self._qdbus("/Scripting", "org.kde.kwin.Scripting.unloadScript", name, check=False)
        except (OSError, subprocess.SubprocessError):
            pass

    def journal(self, since, pattern):
        """Journal lines matching `pattern` since the epoch time `since`, or None when the journal cannot be read."""
        try:
            return self.run(["journalctl", "--user", "--since", f"@{int(since) - 1}", "-o", "cat", "--no-pager", "-g",
                             pattern], capture_output=True, text=True, timeout=20).stdout.splitlines()
        except (OSError, subprocess.SubprocessError):
            return None

    def _wait_line(self, line, since, timeout=JOURNAL_WAIT):
        deadline = time.monotonic() + timeout
        while True:
            lines = self.journal(since, re.escape(line))
            if lines and any(line in entry for entry in lines):
                return True
            if time.monotonic() >= deadline:
                return False
            time.sleep(0.25)

    def reap_stale(self):
        """Unloads the guard scripts that runners which no longer exist left loaded (killed before they cleaned up);
        never another live runner's guard. Returns the names unloaded."""
        reaped = []
        if not self.registry.is_dir():
            return reaped
        for entry in self.registry.iterdir():
            try:
                pid = int(entry.read_text(encoding="utf-8").strip())
            except (OSError, ValueError):
                pid = -1
            if pid > 0 and _alive(pid):
                continue
            self._unload(entry.name)
            entry.unlink(missing_ok=True)
            reaped.append(entry.name)
        return reaped

    def start(self):
        """Loads the guard and waits for its ready line. Raises MonitorUnavailable (the guard unloaded again) when
        KWin will not run it or its output never reaches the journal."""
        for name in self.reap_stale():
            print(f"Focus guard: unloaded a stale guard left by a finished runner ({name})", flush=True)
        self.registry.mkdir(parents=True, exist_ok=True)
        (self.registry / self.name).write_text(str(os.getpid()), encoding="utf-8")
        since = time.time()
        try:
            self._load(self.path, self.name)
            self.loaded = True
            if not self._wait_line(f"{self.tag} ready", since):
                raise MonitorUnavailable("KWin ran the focus guard but its output never reached the user journal")
        except MonitorUnavailable:
            self.stop()
            raise
        except (OSError, subprocess.SubprocessError) as error:
            self.stop()
            raise MonitorUnavailable(f"the focus guard could not be loaded ({error})") from error

    def verify(self):
        """None while the monitor works now: the guard is still loaded and a fresh canary script's line reaches the
        journal. Otherwise why not. Thread-safe; each call loads and unloads one short-lived canary script."""
        if not self.loaded:
            return "the focus guard is not loaded"
        try:
            loaded = self._qdbus("/Scripting", "org.kde.kwin.Scripting.isScriptLoaded", self.name, check=False)
        except (OSError, subprocess.SubprocessError) as error:
            return f"KWin scripting did not answer ({error})"
        if loaded != "true":
            return "the focus guard is no longer loaded in KWin"
        with self.lock:
            self.canaries += 1
            number = self.canaries
        line = f"{self.tag} canary {number}"
        name = f"{self.name}-canary-{number}"
        path = self.directory / f"focus-canary-{number}.js"
        path.write_text(CANARY_SCRIPT % {"line": json.dumps(line)}, encoding="utf-8")
        since = time.time()
        try:
            self._load(path, name)
            seen = self._wait_line(line, since)
        except (MonitorUnavailable, OSError, subprocess.SubprocessError) as error:
            return f"KWin would not run a canary script ({error})"
        finally:
            self._unload(name)
            path.unlink(missing_ok=True)
        return None if seen else "KWin script output no longer reaches the user journal"

    def locked(self):
        """Why no test window can open now, or None. Behind a lock screen KWin never makes a new window visible, and
        GLFW then waits for that without end (Minecraft before 26.3; seen 2026-12-28 with AT3-LAN)."""
        try:
            active = self.run(["qdbus6", "org.freedesktop.ScreenSaver", "/ScreenSaver",
                               "org.freedesktop.ScreenSaver.GetActive"], check=False, capture_output=True, text=True,
                              timeout=20).stdout.strip()
        except (OSError, subprocess.SubprocessError):
            return None  # no such service: nothing locks this session
        return "the desktop session is locked, so a new window never becomes visible" if active == "true" else None

    def stop(self):
        if self.loaded:
            self._unload(self.name)
            self.loaded = False
        try:
            (self.registry / self.name).unlink(missing_ok=True)
        except OSError:
            pass

    def check(self, pids, since):
        """{"added": [...], "activated": [...], "lines": n} for pids since the epoch time `since`, or None."""
        time.sleep(0.5)  # journald delivery
        lines = self.journal(since, self.tag)
        if lines is None:
            return None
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


def focus_outcome(status, detail, seen, pids, monitor_problem):
    """The case's (status, detail) once its focus evidence is in (SA4.1 final qualification).

    - A window seen activated is a verified violation: FAIL, whatever else happened.
    - A monitor that stopped working (the canary after the case failed, or the journal is unreadable) proves nothing:
      a case that passed in game becomes BLOCKED (focus isolation not verified), never PASS; an in-game FAIL stays FAIL.
    - A working monitor that never saw the case's window, or a graphical case with no game process recorded, is
      unverified: FAIL, as before.
    - Otherwise the in-game verdict stands."""
    if seen is not None and seen.get("activated"):
        return "FAIL", f"focus isolation: a test window took focus (pid {sorted(set(seen['activated']))})"
    if monitor_problem or seen is None:
        why = monitor_problem or "focus evidence unreadable (journalctl)"
        if status == "PASS":
            return "BLOCKED", (f"focus monitor unavailable during the case ({why}); in-game verdict PASS, "
                               "focus isolation not verified")
        return status, f"{detail} [focus monitor unavailable: {why}]"
    if not pids:
        if status == "PASS":
            return "FAIL", "focus isolation: no game process was recorded for this graphical case; not verified"
        return status, detail
    ok, focus_detail = focus_verdict(seen, pids)
    if not ok and status == "PASS":
        return "FAIL", f"focus isolation: {focus_detail}"
    return status, detail


# ---------------------------------------------------------------- optimization mods

def load_mods():
    return json.loads(MODS_MANIFEST.read_text(encoding="utf-8"))


def sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as source:
        for chunk in iter(lambda: source.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def not_applicable(group, minecraft, manifest=None):
    """Why a compatibility group cannot exist for a target (checked upstream and recorded in the manifest), or None. A
    group that is merely not pinned stays BLOCKED."""
    manifest = manifest or json.loads(COMPAT_MANIFEST.read_text(encoding="utf-8"))
    record = manifest.get("not_applicable", {}).get(group, {})
    return record.get("reason") if minecraft in record.get("minecraft", ()) else None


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
# Before 26.3 the window is a GLFW one and the client logs only its LWJGL backend; since then it logs both lines.
GLFW_WINDOW = "Backend library: LWJGL"
STARTS = ("Created window using SDL video driver", "Starting integrated minecraft server",
          "Starting Minecraft server on")
BACKEND = re.compile(r"Using graphics backend (\S+), using drivers: (.+)$")


def log_diagnostics(logs):
    """Tick health, game and server starts and graphics backends from a case's launch logs."""
    overloads, behind, starts, backends, glfw = 0, 0, {s: 0 for s in STARTS}, [], 0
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
            glfw += GLFW_WINDOW in line
    return {"tick_overload_warnings": overloads, "max_ticks_behind": behind,
            "sustained_overload": overloads >= 3,
            "client_windows": starts[STARTS[0]] or glfw, "integrated_servers": starts[STARTS[1]],
            "dedicated_servers": starts[STARTS[2]], "graphics_backends": sorted(set(backends))}
