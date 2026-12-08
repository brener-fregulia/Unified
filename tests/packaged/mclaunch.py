#!/usr/bin/env python3
"""Minimal, isolated Minecraft launcher for the MDA1b production-style spike runs (development only).

It launches a version that an official loader installer wrote into an instance directory, the way the vanilla
launcher does: it merges the `inheritsFrom` chain of version JSONs, applies the library and argument `rules` for
this OS (every launcher feature off), downloads missing vanilla parts (version JSON, client JAR, libraries, asset
index and objects) with SHA-1 checks, and starts the game in offline mode with the instance as game directory.
Nothing outside the instance directory is written, except that asset objects may be hard-linked from a local
cache passed with --asset-cache (read only).

    mclaunch.py --instance DIR --version ID --java JAVA [--asset-cache DIR] [--jvm-arg=ARG]... [--timeout S]
                [--kwin-output OUTPUT]

With --kwin-output (KDE Plasma on Wayland, where a client cannot place its own window), a temporary KWin script is
loaded for the duration of the run: it moves only the windows of this game process to the named output (e.g. a
secondary monitor) and hands keyboard focus straight back to whatever window was active, so a test run does not
interrupt work on the main screen. The script is unloaded afterwards; no KWin or Plasma setting is changed.

Development resource limits (AGENTS.md; the same rules as gradle/test-limits.gradle.kts): the game carries the
-Dunified.test.instance marker; before launching, orphaned test instances (marked, launcher gone) are stopped and the
launch waits while 3 test instances already run on this machine; the instance's options.txt gets maxFps:30
(--uncapped-fps only for an explicitly authorised graphical benchmark). The game is stopped on timeout and on any
interruption of this launcher.

The game's output goes to DIR/launch.log; the exit code is the game's (or 124 on timeout).
Standard library only. Not a product, not a general launcher: no accounts, no auth, no updates.
"""

import argparse
import hashlib
import json
import os
import pathlib
import platform
import shutil
import signal
import subprocess
import sys
import time
import urllib.request

MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
USER_AGENT = "unified-mlspike-launcher"
MAX_INSTANCES = 3
MAX_FPS = 30
MARKER = "-Dunified.test.instance="
MARKERS = (MARKER, "-Dfabric.client.gametest")
LAUNCHERS = ("GradleDaemon", "GradleWorkerMain", "mclaunch.py") + MARKERS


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


def test_instances():
    """This user's running test instances: marked JVMs only, never anything of Prism Launcher."""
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
        if cmd and any(m in cmd for m in MARKERS) and "prismlauncher" not in cmd.lower():
            out.append(int(entry.name))
    return out


def stop_orphans():
    for pid in test_instances():
        parent = parent_of(pid)
        launcher = (cmdline(parent) if parent else None) or ""
        if any(l in launcher for l in LAUNCHERS):
            continue
        print(f"stopping orphaned test instance {pid} (launcher {parent or 'gone'})", flush=True)
        try:
            os.kill(pid, signal.SIGTERM)
            for _ in range(40):
                time.sleep(0.5)
                os.kill(pid, 0)
            os.kill(pid, signal.SIGKILL)
        except ProcessLookupError:
            pass


def acquire_slot(timeout=3600):
    """Stops orphans, then waits until one more instance keeps the machine at MAX_INSTANCES or fewer."""
    if not pathlib.Path("/proc").is_dir():
        print("no /proc: machine-wide test instance limit not checked", flush=True)
        return
    stop_orphans()
    deadline = time.monotonic() + timeout
    announced = False
    while len(test_instances()) + 1 > MAX_INSTANCES:
        if not announced:
            print(f"{len(test_instances())} test instance(s) running (limit {MAX_INSTANCES}); waiting", flush=True)
            announced = True
        if time.monotonic() > deadline:
            raise SystemExit("no test instance slot freed in 60 minutes")
        time.sleep(5)


def cap_fps(instance):
    options = instance / "options.txt"
    lines = options.read_text().splitlines() if options.is_file() else []
    lines = [l for l in lines if not l.startswith("maxFps:")] + [f"maxFps:{MAX_FPS}"]
    options.write_text("\n".join(lines) + "\n")


def fetch(url, dest, sha1=None):
    dest = pathlib.Path(dest)
    if dest.exists() and (sha1 is None or sha1_of(dest) == sha1):
        return dest
    dest.parent.mkdir(parents=True, exist_ok=True)
    tmp = dest.with_name(dest.name + ".part")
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

    def __init__(self, instance, output, pid):
        self.name = f"unified-mlspike-{pid}"
        self.path = instance / "kwin-placement.js"
        self.path.write_text(KWIN_SCRIPT % {"pid": pid, "output": json.dumps(output)})
        self.qdbus(["/Scripting", "org.kde.kwin.Scripting.unloadScript", self.name])
        script_id = self.qdbus(["/Scripting", "org.kde.kwin.Scripting.loadScript", str(self.path), self.name]).strip()
        self.qdbus([f"/Scripting/Script{script_id}", "org.kde.kwin.Script.run"])

    @staticmethod
    def qdbus(args):
        return subprocess.run(["qdbus6", "org.kde.KWin"] + args, check=True, capture_output=True, text=True).stdout

    def close(self):
        self.qdbus(["/Scripting", "org.kde.kwin.Scripting.unloadScript", self.name])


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
    p.add_argument("--uncapped-fps", action="store_true",
                   help="no 30 FPS cap: only for an explicitly authorised graphical performance benchmark")
    a = p.parse_args()

    instance = pathlib.Path(a.instance).resolve()
    version = merged(instance, a.version)
    root = version["root"]
    client_jar = instance / "versions" / version["jar"] / f"{version['jar']}.jar"
    if version["jar"] == root["id"]:
        fetch(root["downloads"]["client"]["url"], client_jar, root["downloads"]["client"]["sha1"])
    classpath = libraries(instance, version) + [str(client_jar)]
    asset_index, linked, downloaded = assets(instance, version, a.asset_cache)
    natives = instance / "natives"
    natives.mkdir(exist_ok=True)
    values = {
        "auth_player_name": a.username, "version_name": a.version, "game_directory": str(instance),
        "assets_root": str(instance / "assets"), "assets_index_name": asset_index,
        "auth_uuid": "00000000000000000000000000000000", "auth_access_token": "0", "clientid": "0",
        "auth_xuid": "0", "user_type": "msa", "version_type": version.get("type", "release"),
        "natives_directory": str(natives), "launcher_name": "unified-mlspike", "launcher_version": "1",
        "classpath": os.pathsep.join(classpath), "classpath_separator": os.pathsep,
        "library_directory": str(instance / "libraries"),
    }
    command = [a.java, MARKER + "packaged"] + a.jvm_arg + expand(version["jvm"], values) + [version["mainClass"]] + expand(version["game"], values)
    (instance / "launch-command.txt").write_text("\n".join(command) + "\n")
    print(f"launching {a.version}: {len(classpath)} class-path entries, assets {asset_index} "
          f"({linked} linked, {downloaded} downloaded)", flush=True)
    if not a.uncapped_fps:
        cap_fps(instance)
    acquire_slot()
    start = time.monotonic()
    with open(instance / "launch.log", "w") as log:
        proc = subprocess.Popen(command, cwd=instance, stdout=log, stderr=subprocess.STDOUT)
        placement = None
        try:
            if a.kwin_output:
                placement = KWinPlacement(instance, a.kwin_output, proc.pid)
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
    print(f"exit {code} after {time.monotonic() - start:.1f} s", flush=True)
    return code


if __name__ == "__main__":
    sys.exit(main())
