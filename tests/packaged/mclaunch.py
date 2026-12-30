#!/usr/bin/env python3
"""Minimal, isolated Minecraft launcher for the MDA1b production-style spike runs (development only).

It launches a version that an official loader installer wrote into an instance directory, the way the vanilla
launcher does: it merges the `inheritsFrom` chain of version JSONs, applies the library and argument `rules` for
this OS (every launcher feature off), downloads missing vanilla parts (version JSON, client JAR, libraries, asset
index and objects) with SHA-1 checks, and starts the game in offline mode with the instance as game directory.
Nothing outside the instance directory is written, except that asset objects may be hard-linked from a local
cache passed with --asset-cache (read only).

    mclaunch.py --instance DIR --version ID --java JAVA [--asset-cache DIR] [--jvm-arg=ARG]... [--timeout S]
                [--kwin-output OUTPUT] [--benchmark-fps N|unlimited] [--game-arg=ARG]... [--env K=V]...
                [--wrapper CMD] [--pid-file FILE]

With --kwin-output (KDE Plasma on Wayland, where a client cannot place its own window), a temporary KWin script is
loaded for the duration of the run: it moves only the windows of this game process to the named output (e.g. a
secondary monitor) and hands keyboard focus straight back to whatever window was active, so a test run does not
interrupt work on the main screen. The script is unloaded afterwards; no KWin or Plasma setting is changed.

Development resource limits (AGENTS.md; the same rules and lock files as the Gradle gate in the root
build.gradle.kts): the game carries the -Dunified.test.instance marker. Before launching, orphaned test instances
(marked Java processes whose launcher is gone) are stopped and a machine-wide slot is reserved: slot files under
$XDG_RUNTIME_DIR/unified-test-gate-<user>/ are locked (POSIX locks, released by the kernel when this launcher exits)
under a gate lock, so independent launchers and Gradle builds can never exceed 3 instances together. The instance's
options.txt gets maxFps:30.

Benchmarks (docs/benchmarks/methodology.md): --benchmark-fps N|unlimited is the only way to change the cap. It reserves
every slot (no other test instance may run during a measurement), writes that cap for this run only and puts
maxFps:30 back when the game exits; ordinary launches always write maxFps:30 first, so an override never carries over.
--env, --wrapper, --game-arg and --pid-file exist for the benchmark harness (benchmarks/bench.py).

The game is stopped on timeout and on any interruption of this launcher.

The game's output goes to DIR/launch.log; the exit code is the game's (or 124 on timeout).
Standard library only. Not a product, not a general launcher: no accounts, no auth, no updates.
"""

import argparse
import fcntl
import hashlib
import json
import getpass
import os
import pathlib
import platform
import re
import shutil
import signal
import subprocess
import sys
import threading
import time
import urllib.request
import uuid
import zipfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import governor  # noqa: E402  (AT4 resource governor, shared with the acceptance runner)

MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
USER_AGENT = "unified-mlspike-launcher"
# The hard instance ceiling: 6 on the validated desktop (Q-AT4-1, AT4.1), 3 elsewhere (governor.host_policy).
# UNIFIED_TEST_MAX_INSTANCES can only lower it (the gate tests pin 3).
MAX_INSTANCES = min(governor.host_policy()["ceiling"],
                    int(os.environ.get("UNIFIED_TEST_MAX_INSTANCES") or governor.host_policy()["ceiling"]))
MAX_FPS = 30
UNLIMITED_FPS = 260  # the game's "Unlimited" step of framerateLimit (Options: 10..260)
MARKER = "-Dunified.test.instance="
MARKERS = (MARKER, "-Dfabric.client.gametest")
REAPERS = ("systemd", "init")  # where an orphan is re-parented on this kind of system
GATE_DIR = pathlib.Path(os.environ.get("XDG_RUNTIME_DIR") or "/tmp") / f"unified-test-gate-{getpass.getuser()}"


def cmdline(pid):
    try:
        return pathlib.Path(f"/proc/{pid}/cmdline").read_bytes().replace(b"\0", b" ").decode(errors="replace")
    except OSError:
        return None


def parent_of(pid):
    try:
        stat = pathlib.Path(f"/proc/{pid}/stat").read_text()
        ppid = int(stat[stat.rindex(")") + 2:].split(" ")[1])
        return ppid if ppid > 1 else None
    except (OSError, ValueError, IndexError):
        return None


def is_java(pid):
    """A Java process: only those are test instances (a shell or grep that mentions the marker is not)."""
    try:
        argv0 = pathlib.Path(f"/proc/{pid}/cmdline").read_bytes().split(b"\0", 1)[0].decode(errors="replace")
    except OSError:
        return False
    return os.path.basename(argv0) in ("java", "javaw")


def test_instances():
    """This user's running test instances: marked Java processes only, never anything of Prism Launcher."""
    out = []
    for entry in pathlib.Path("/proc").iterdir():
        if not entry.name.isdigit() or int(entry.name) == os.getpid():
            continue
        try:
            if entry.stat().st_uid != os.getuid():
                continue
        except OSError:
            continue
        cmd = cmdline(entry.name)
        if cmd and any(m in cmd for m in MARKERS) and "prismlauncher" not in cmd.lower() and is_java(entry.name):
            out.append(int(entry.name))
    return out


def is_orphan(pid):
    """Its launcher is gone: re-parented to init or the user's service manager. Any live parent means it is active,
    whoever launched it (another build, another launcher, a person)."""
    parent = parent_of(pid)
    if parent is None:
        return True
    try:
        comm = pathlib.Path(f"/proc/{parent}/comm").read_text().strip()
    except OSError:
        return True
    return comm in REAPERS


def stop_orphans():
    for pid in test_instances():
        if not is_orphan(pid):
            continue
        print(f"stopping orphaned test instance {pid} (launcher gone)", flush=True)
        try:
            os.kill(pid, signal.SIGTERM)
            for _ in range(40):
                time.sleep(0.5)
                os.kill(pid, 0)
            os.kill(pid, signal.SIGKILL)
        except ProcessLookupError:
            pass


def managed_by(pid, holders):
    """Whether one of pid's ancestors holds a slot (then the slot already counts it)."""
    seen = 0
    while pid and seen < 64:
        if pid in holders:
            return True
        pid = parent_of(pid)
        seen += 1
    return False


# Slots this process holds, by index. POSIX locks belong to the process: probing an owned slot again would succeed,
# and closing that second file would drop the lock, so owned slots are never reopened.
_OWNED = {}
# The acceptance runner reserves slots from several scenario threads (AT4.1 direct launch).
_LOCK = threading.RLock()


class Slots:
    """Slot files locked by this process; the kernel releases them if it dies."""

    def __init__(self, indices):
        self.indices = indices

    def release(self):
        with _LOCK:
            self._release()

    def _release(self):
        for i in self.indices:
            _OWNED.pop(i).close()
        self.indices = []


def try_reserve(needed):
    with _LOCK:
        return _try_reserve(needed)


def _try_reserve(needed):
    """One attempt under the gate lock: the held slots, plus marked instances no slot holder launched (older
    checkouts, Fabric game tests without the marker), plus needed must stay within MAX_INSTANCES."""
    GATE_DIR.mkdir(mode=0o700, parents=True, exist_ok=True)
    with open(GATE_DIR / "gate.lock", "a+") as gate:
        fcntl.lockf(gate, fcntl.LOCK_EX)
        stop_orphans()
        free, holders = [], set()
        for i in range(MAX_INSTANCES):
            if i in _OWNED:
                holders.add(os.getpid())
                continue
            f = open(GATE_DIR / f"slot-{i}.lock", "a+")
            try:
                fcntl.lockf(f, fcntl.LOCK_EX | fcntl.LOCK_NB)
                free.append((i, f))
            except OSError:
                f.seek(0)
                text = f.read().strip()
                if text.isdigit():
                    holders.add(int(text))
                f.close()
        unmanaged = [p for p in test_instances() if not managed_by(p, holders)]
        occupied = MAX_INSTANCES - len(free) + len(unmanaged)
        if occupied + needed <= MAX_INSTANCES:
            mine, rest = free[:needed], free[needed:]
            for _, f in rest:
                f.close()
            for i, f in mine:
                f.seek(0)
                f.truncate()
                f.write(f"{os.getpid()}\n")
                f.flush()
                _OWNED[i] = f
            return Slots([i for i, _ in mine]), occupied
        for _, f in free:
            f.close()
        return None, occupied


def acquire_slot(needed=1, timeout=3600):
    """Stops orphans, then waits until needed more instances keep the machine at MAX_INSTANCES or fewer, and holds
    that many slots until release() or exit. needed == MAX_INSTANCES is a benchmark: nothing else may run."""
    if not pathlib.Path("/proc").is_dir():
        print("no /proc: machine-wide test instance limit not checked", flush=True)
        return Slots([])
    if not 1 <= needed <= MAX_INSTANCES:
        raise SystemExit(f"cannot reserve {needed} test instance slots (limit {MAX_INSTANCES})")
    deadline = time.monotonic() + timeout
    announced = False
    while True:
        slots, occupied = try_reserve(needed)
        if slots:
            return slots
        if not announced:
            print(f"{occupied} test instance slot(s) in use (limit {MAX_INSTANCES}, need {needed}); waiting", flush=True)
            announced = True
        if time.monotonic() > deadline:
            raise SystemExit(f"no test instance slot freed in {timeout // 60} minutes")
        time.sleep(2)


def set_fps(instance, fps):
    """Writes maxFps into the instance's options.txt (the only line changed)."""
    options = instance / "options.txt"
    lines = options.read_text().splitlines() if options.is_file() else []
    lines = [l for l in lines if not l.startswith("maxFps:")] + [f"maxFps:{fps}"]
    options.write_text("\n".join(lines) + "\n")


def cap_fps(instance):
    set_fps(instance, MAX_FPS)


def benchmark_fps(value):
    """--benchmark-fps: an integer 10..260 or 'unlimited' (the game's 260 step)."""
    if value == "unlimited":
        return UNLIMITED_FPS
    fps = int(value)
    if not 10 <= fps <= UNLIMITED_FPS:
        raise argparse.ArgumentTypeError("--benchmark-fps must be 10..260 or 'unlimited'")
    return fps


def fetch(url, dest, sha1=None):
    dest = pathlib.Path(dest)
    if dest.exists() and (sha1 is None or sha1_of(dest) == sha1):
        return dest
    dest.parent.mkdir(parents=True, exist_ok=True)
    tmp = dest.with_name(f"{dest.name}.{os.getpid()}.part")  # two first launches may fetch the same library
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=60) as response, open(tmp, "wb") as out:
        shutil.copyfileobj(response, out)
    if sha1 is not None and sha1_of(tmp) != sha1:
        tmp.unlink()
        raise RuntimeError(f"SHA-1 mismatch for {url}")
    tmp.replace(dest)
    return dest


def sha1_of(path):
    h = hashlib.sha1()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def os_name():
    return {"Linux": "linux", "Windows": "windows", "Darwin": "osx"}[platform.system()]


def allowed(rules):
    """Vanilla rule semantics: the last matching rule decides; no rules means allowed. Features are all off."""
    if not rules:
        return True
    result = False
    for rule in rules:
        if "features" in rule:
            matches = False
        else:
            matches = True
            if "os" in rule:
                o = rule["os"]
                if "name" in o and o["name"] != os_name():
                    matches = False
                if "arch" in o and o["arch"] != ("x86" if platform.machine() in ("i386", "i686") else platform.machine()):
                    matches = False
        if matches:
            result = rule["action"] == "allow"
    return result


def load_version(instance, version_id):
    path = instance / "versions" / version_id / f"{version_id}.json"
    if not path.exists():
        manifest = json.loads(fetch(MANIFEST, instance / "versions" / "version_manifest_v2.json").read_text())
        entry = next(v for v in manifest["versions"] if v["id"] == version_id)
        fetch(entry["url"], path, entry.get("sha1"))
    return json.loads(path.read_text())


def merged(instance, version_id):
    chain = []
    data = load_version(instance, version_id)
    chain.append(data)
    while "inheritsFrom" in data:
        data = load_version(instance, data["inheritsFrom"])
        chain.append(data)
    root = chain[-1]
    result = {"id": version_id, "root": root, "libraries": [], "jvm": [], "game": []}
    for data in reversed(chain):  # parent first, child appended (the vanilla launcher's order)
        result["libraries"] += data.get("libraries", [])
        args = data.get("arguments", {})
        result["jvm"] += args.get("jvm", [])
        result["game"] += args.get("game", [])
        for key in ("mainClass", "assetIndex", "assets", "type"):
            if key in data:
                result[key] = data[key]
    result["jar"] = chain[0].get("jar", root["id"])
    return result


def maven_path(name):
    parts = name.split(":")
    group, artifact, version = parts[0], parts[1], parts[2]
    classifier = parts[3] if len(parts) > 3 else None
    ext = "jar"
    if "@" in version:
        version, ext = version.split("@")
    file = f"{artifact}-{version}" + (f"-{classifier}" if classifier else "") + f".{ext}"
    return f"{group.replace('.', '/')}/{artifact}/{version}/{file}"


def libraries(instance, version):
    paths, seen = [], {}
    for lib in version["libraries"]:
        if not allowed(lib.get("rules")):
            continue
        artifact = lib.get("downloads", {}).get("artifact")
        if artifact:
            rel, url, sha1 = artifact["path"], artifact.get("url"), artifact.get("sha1")
        else:
            rel, url, sha1 = maven_path(lib["name"]), None, lib.get("sha1")
            if lib.get("url"):
                url = lib["url"].rstrip("/") + "/" + rel
        dest = instance / "libraries" / rel
        if url:
            fetch(url, dest, sha1)
        elif not dest.exists():
            raise RuntimeError(f"library {lib['name']} missing and has no URL")
        # A later entry (child version) with the same group:artifact:classifier replaces an earlier one.
        parts = lib["name"].split(":")
        key = ":".join(parts[:2] + parts[3:])
        if key in seen:
            paths[seen[key]] = None
        seen[key] = len(paths)
        paths.append(str(dest))
    return [p for p in paths if p]


def assets(instance, version, cache):
    index = version["assetIndex"]
    root = instance / "assets"
    index_path = fetch(index["url"], root / "indexes" / f"{index['id']}.json", index.get("sha1"))
    objects = json.loads(index_path.read_text())["objects"]
    linked = downloaded = 0
    for obj in objects.values():
        h = obj["hash"]
        rel = pathlib.Path("objects") / h[:2] / h
        dest = root / rel
        if dest.exists():
            continue
        dest.parent.mkdir(parents=True, exist_ok=True)
        if cache and (pathlib.Path(cache) / rel).exists():
            try:
                os.link(pathlib.Path(cache) / rel, dest)
            except OSError:
                shutil.copy2(pathlib.Path(cache) / rel, dest)
            linked += 1
        else:
            fetch(f"https://resources.download.minecraft.net/{h[:2]}/{h}", dest, h)
            downloaded += 1
    return index["id"], linked, downloaded


KWIN_SCRIPT = """
var targetPid = %(pid)d;
var outputName = %(output)s;
var keepAbove = %(keep_above)s;
var previous = workspace.activeWindow;
function findOutput() {
    var outputs = workspace.screens;
    for (var i = 0; i < outputs.length; i++) { if (outputs[i].name === outputName) return outputs[i]; }
    return null;
}
function isGame(w) { return w && w.pid === targetPid; }
function giveFocusBack() { if (previous && !isGame(previous)) workspace.activeWindow = previous; }
function handle(w) {
    if (!isGame(w)) return;
    var output = findOutput();
    if (output) workspace.sendClientToScreen(w, output);
    if (keepAbove) w.keepAbove = true;
    giveFocusBack();
}
workspace.windowAdded.connect(handle);
workspace.windowActivated.connect(function (w) {
    if (isGame(w)) giveFocusBack(); else if (w) previous = w;
});
var existing = workspace.windowList();
for (var i = 0; i < existing.length; i++) handle(existing[i]);
"""


class KWinPlacement:
    """Loads a per-run KWin script (D-Bus, qdbus6) that keeps the game on one output without taking focus."""

    def __init__(self, instance, output, pid, keep_above=False):
        self.name = f"unified-mlspike-{pid}"
        self.path = instance / "kwin-placement.js"
        self.path.write_text(KWIN_SCRIPT % {"pid": pid, "output": json.dumps(output),
                                            "keep_above": json.dumps(keep_above)})
        run_kwin_script(self.path, self.name)

    def close(self):
        qdbus(["/Scripting", "org.kde.kwin.Scripting.unloadScript", self.name])


def qdbus(args):
    return subprocess.run(["qdbus6", "org.kde.KWin"] + args, check=True, capture_output=True, text=True).stdout


def run_kwin_script(path, name):
    """Loads and runs a KWin script. KWin numbers a script by its script list's current length, which shrinks on
    every unload, so a new script can get the number of one still loaded and /Scripting/Script<id>.run would run that
    other script (Verified on this desktop, SA4.1 2026-12-20). Scripting.start runs every loaded script not yet
    started, and nothing twice, so it always runs this one."""
    qdbus(["/Scripting", "org.kde.kwin.Scripting.unloadScript", name])
    script_id = qdbus(["/Scripting", "org.kde.kwin.Scripting.loadScript", str(path), name]).strip()
    if not script_id.lstrip("-").isdigit() or int(script_id) < 0:
        raise subprocess.CalledProcessError(1, ["qdbus6", "loadScript", name], output=script_id)
    qdbus(["/Scripting", "org.kde.kwin.Scripting.start"])


def kwin_available():
    return bool(shutil.which("qdbus6")) and bool(os.environ.get("WAYLAND_DISPLAY") or os.environ.get("DISPLAY"))


def kwin_close(instance, pid):
    """Asks KWin to close the game's windows, as a person clicking the close button would (the game then stops
    normally and saves). Returns False when KWin scripting is unavailable."""
    if not kwin_available():
        return False
    path = instance / "kwin-close.js"
    path.write_text("var ws = workspace.windowList();\n"
                    f"for (var i = 0; i < ws.length; i++) {{ if (ws[i].pid === {int(pid)}) ws[i].closeWindow(); }}\n")
    name = f"unified-mlspike-close-{pid}"
    try:
        run_kwin_script(path, name)
        qdbus(["/Scripting", "org.kde.kwin.Scripting.unloadScript", name])
        return True
    except (subprocess.CalledProcessError, OSError):
        return False


def expand(args, values):
    out = []
    for arg in args:
        if isinstance(arg, dict):
            if not allowed(arg.get("rules")):
                continue
            arg = arg["value"]
        for a in arg if isinstance(arg, list) else [arg]:
            for key, value in values.items():
                a = a.replace("${" + key + "}", value)
            out.append(a)
    return out


BACKGROUND_MOD = pathlib.Path(__file__).resolve().parents[2] / "tests/background-window/build/libs/background-window-0.0.0.jar"


def desktop_session(env):
    """A real user's desktop (focus to protect): a display, not CI."""
    return sys.platform == "linux" and not env.get("CI") and not env.get("GITHUB_ACTIONS") and bool(
        env.get("WAYLAND_DISPLAY") or env.get("DISPLAY"))


def carries_background_window(instance):
    """NeoForge and Forge cannot add a mod from the command line: true if a JAR in mods/ declares (NeoForge in its
    descriptor, Forge in its manifest) and contains the background-window Mixin (its injections are required, so the
    game stops at start-up if they do not apply)."""
    config = "unified_test_background.mixins.json"
    for jar in sorted((instance / "mods").glob("*.jar")):
        with zipfile.ZipFile(jar) as z:
            names = set(z.namelist())
            declared = "".join(z.read(name).decode("utf-8") for name, marker in (
                ("META-INF/neoforge.mods.toml", "META-INF/neoforge.mods.toml"),
                ("META-INF/MANIFEST.MF", "META-INF/mods.toml")) if name in names and marker in names)
            if (config in names and config in declared.replace("\r\n ", "")
                    and "unified/test/background/BackgroundWindow.class" in names
                    and all("unified/test/background/mixin/" + mixin + ".class" in names
                            for mixin in json.loads(z.read(config))["client"])):
                return True
    return False


def offline_uuid(name):
    """The id an offline server gives ``name``. Never the nil UUID: vanilla sends a nil sender's chat as system chat."""
    digest = hashlib.md5(b"OfflinePlayer:" + name.encode(), usedforsecurity=False).digest()
    return uuid.UUID(bytes=digest, version=3).hex


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--instance", required=True)
    p.add_argument("--version", required=True)
    p.add_argument("--java", required=True)
    p.add_argument("--asset-cache")
    p.add_argument("--jvm-arg", action="append", default=[])
    p.add_argument("--timeout", type=int, default=600)
    p.add_argument("--username", default="MlSpike")
    p.add_argument("--kwin-output", help="KDE Wayland output name to keep the game window on, without focus")
    p.add_argument("--benchmark-fps", type=benchmark_fps, metavar="N|unlimited",
                   help="authorised benchmarks only: this FPS cap for this run, every test slot reserved, "
                        "maxFps:30 restored afterwards")
    p.add_argument("--keep-above", action="store_true", help="with --kwin-output: keep the window above others")
    p.add_argument("--game-arg", action="append", default=[], help="extra game argument (e.g. --quickPlaySingleplayer)")
    p.add_argument("--env", action="append", default=[], metavar="K=V", help="extra environment for the game")
    p.add_argument("--wrapper", help="command prefix for the game (e.g. mangohud)")
    p.add_argument("--pid-file", help="write the game's pid here once it starts")
    p.add_argument("--visible", action="store_true",
                   help="debugging only: let the game window take focus (no AT4 background isolation)")
    p.add_argument("--background-mod", default=str(BACKGROUND_MOD),
                   help="the test-only background-window mod JAR (Fabric; built by :tests:background-window:jar)")
    a = p.parse_args()

    instance = pathlib.Path(a.instance).resolve()
    version = merged(instance, a.version)
    root = version["root"]
    client_jar = instance / "versions" / version["jar"] / f"{version['jar']}.jar"
    if version["jar"] == root["id"]:
        fetch(root["downloads"]["client"]["url"], client_jar, root["downloads"]["client"]["sha1"])
    if any("${version_name}.jar" in str(argument) for argument in version["jvm"]) and version["jar"] != a.version:
        # As the official launcher: an inherited game JAR also gets the version's own name, by which FML ignores it.
        named = instance / "versions" / a.version / f"{a.version}.jar"
        if not named.exists():
            shutil.copyfile(client_jar, named)
        client_jar = named
    classpath = libraries(instance, version) + [str(client_jar)]
    asset_index, linked, downloaded = assets(instance, version, a.asset_cache)
    natives = instance / "natives"
    natives.mkdir(exist_ok=True)
    values = {
        "auth_player_name": a.username, "version_name": a.version, "game_directory": str(instance),
        "assets_root": str(instance / "assets"), "assets_index_name": asset_index,
        "auth_uuid": offline_uuid(a.username), "auth_access_token": "0", "clientid": "0",
        "auth_xuid": "0", "user_type": "msa", "version_type": version.get("type", "release"),
        "natives_directory": str(natives), "launcher_name": "unified-mlspike", "launcher_version": "1",
        "classpath": os.pathsep.join(classpath), "classpath_separator": os.pathsep,
        "library_directory": str(instance / "libraries"),
    }
    command = [a.java, MARKER + "packaged"] + a.jvm_arg + expand(version["jvm"], values) + [version["mainClass"]] + expand(version["game"], values) + a.game_arg
    if a.wrapper:
        command = a.wrapper.split() + command
    env = dict(os.environ)
    for kv in a.env:
        key, _, value = kv.partition("=")
        env[key] = value
    env["ALSOFT_DRIVERS"] = "null"
    if not a.visible:
        # AT4 background execution (the Gradle runs' rules, root build.gradle.kts backgroundWindow).
        fabric = "fabricmc" in version["mainClass"]
        mod = pathlib.Path(a.background_mod)
        isolated = mod.is_file() if fabric else carries_background_window(instance)
        if isolated:
            env.update(SDL_WINDOW_ACTIVATE_WHEN_SHOWN="0", SDL_WINDOW_ACTIVATE_WHEN_RAISED="0",
                       SDL_VIDEO_DRIVER="x11", SDL_VIDEO_FORCE_EGL="1")
            if re.match(r"(neoforge-21\.|1\.21|fabric-loader-.*-1\.21)", a.version):
                # Before 26.1 Minecraft opens its window through GLFW, which follows the session type.
                env["XDG_SESSION_TYPE"] = "x11"
                env.pop("WAYLAND_DISPLAY", None)
            env.pop("XDG_ACTIVATION_TOKEN", None)
            env.pop("DESKTOP_STARTUP_ID", None)
            add = [arg for arg in command if arg.startswith("-Dfabric.addMods=")]
            if not fabric:
                pass  # already among the instance's mods
            elif add:
                command[command.index(add[0])] = add[0] + os.pathsep + str(mod)
            else:
                command.insert(2, f"-Dfabric.addMods={mod}")
        elif desktop_session(env):
            print("mclaunch: no background focus isolation ("
                  f"{'missing ' + str(mod) if fabric else 'no mod in mods/ carries the background-window Mixin'}); "
                  "refusing to open a window that could take focus. Use --visible to debug.", flush=True)
            return 3
    if shutil.which("nice"):
        command = ["nice", "-n", "10"] + command
    (instance / "launch-command.txt").write_text("\n".join(command) + "\n")
    print(f"launching {a.version}: {len(classpath)} class-path entries, assets {asset_index} "
          f"({linked} linked, {downloaded} downloaded)", flush=True)
    # AT4: resource admission first (machine-wide, shared with the acceptance runner), then the instance gate.
    reservation = None
    if sys.platform == "linux" and not a.benchmark_fps and not os.environ.get(governor.RESERVED_VARIABLE):
        gov = governor.Governor()
        deadline = time.monotonic() + 1800
        last = None
        while reservation is None:
            reservation, why = gov.try_admit("mclaunch", {"client": 1})
            if reservation is None:
                never = governor.impossible(gov.last, {"client": 1}, governor.load_costs(gov.directory), gov.policy)
                if never:
                    print(f"mclaunch: BLOCKED_RESOURCES: this host can never admit it, not started ({never})", flush=True)
                    return 4
                if time.monotonic() > deadline:
                    print(f"mclaunch: BLOCKED_RESOURCES: not admitted within 30 minutes, not started ({why})", flush=True)
                    return 4
                if why != last:
                    print(f"mclaunch: WAITING_RESOURCES ({why})", flush=True)
                    last = why
                time.sleep(2)
    # A benchmark reserves every slot: no other test instance may run during a measurement.
    slots = acquire_slot(MAX_INSTANCES if a.benchmark_fps else 1)
    set_fps(instance, a.benchmark_fps or MAX_FPS)
    if a.benchmark_fps:
        print(f"benchmark run: maxFps:{a.benchmark_fps} for this run only", flush=True)
    start = time.monotonic()
    with open(instance / "launch.log", "w") as log:
        proc = subprocess.Popen(command, cwd=instance, stdout=log, stderr=subprocess.STDOUT, env=env,
                                start_new_session=True)
        if reservation:
            governor.follow(reservation, os.getpid())
        try:
            pathlib.Path(f"/proc/{proc.pid}/autogroup").write_text("10")  # owned session only
        except OSError:
            pass
        if a.pid_file:
            pathlib.Path(a.pid_file).write_text(f"{proc.pid}\n")
        placement = None
        try:
            if a.kwin_output:
                placement = KWinPlacement(instance, a.kwin_output, proc.pid, a.keep_above)
            code = proc.wait(timeout=a.timeout)
        except subprocess.TimeoutExpired:
            proc.terminate()
            try:
                proc.wait(timeout=30)
            except subprocess.TimeoutExpired:
                proc.kill()
            code = 124
        finally:
            if proc.poll() is None:  # interrupted: never leave the game running
                proc.terminate()
                try:
                    proc.wait(timeout=30)
                except subprocess.TimeoutExpired:
                    proc.kill()
            if placement:
                placement.close()
            if a.benchmark_fps:
                cap_fps(instance)  # the override never outlives the run
            slots.release()
            if reservation:
                reservation.close()
    print(f"exit {code} after {time.monotonic() - start:.1f} s", flush=True)
    return code


if __name__ == "__main__":
    sys.exit(main())
