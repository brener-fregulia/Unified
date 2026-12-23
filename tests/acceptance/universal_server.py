#!/usr/bin/env python3
"""R4-S1: the universal Unified Server production JAR on dedicated servers (Q-U2, Q-U6).

Called by tests/acceptance/runner.py (kind "server-spike", suite r4-s1), which owns the PO's EULA fixture: it checks
eula.txt, locks the fixture, removes what the run created and fails the case if eula.txt changed. This script never
writes eula.txt, never uses an EULA system property and never touches a directory it was not given.

The JAR is the verified distribution file (dist/server/unified-server-<mc>.*.jar, built by collectJars), copied
read-only into the evidence once; servers load that copy (Fabric through fabric.addMods, Paper from a byte-identical
copy in plugins/), and its SHA-256 is checked before and after.

  fabric-26.3, fabric-26.4  one start: own adapter only (class-load log), companion enabled, clean shutdown.
  paper-26.3                Q-U6 sequence in one fixture: cold start, warm start (no write), truncated and same-size
                            corrupt cache repair, tampered nested library rejected before any cache change, an
                            artifact not validated on Paper refused (the 26.4 JAR, when built), class-loader
                            isolation and clean shutdown on every start.

Exit status: 0 PASS, 3 BLOCKED (missing prerequisite), anything else FAIL. The last line printed is the detail.
"""
import argparse
import glob
import hashlib
import os
import re
import shutil
import socket
import subprocess
import sys
import threading
import time
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tests" / "packaged"))
import mclaunch  # noqa: E402  (the machine-wide test instance gate)

RUNTIME = ROOT / "tests" / "server-runtime" / "build"
FABRIC = {
    "26.3": {"install": RUNTIME / "fabric-server" / "26.3-0.20.1", "api": "0.166.2+26.3",
             "dist": ROOT / "dist" / "server"},
    "26.4": {"install": RUNTIME / "26.4" / "fabric-server" / "26.4-0.20.1", "api": "0.169.3+26.4",
             "dist": ROOT / "build" / "26.4" / "dist" / "server"},
}
PAPER_JAR = RUNTIME / "paper" / "paper-26.3-273.jar"
PAPER_CACHE = RUNTIME / "paper-cache" / "26.3-273"
LIBRARIES = "META-INF/unified/server-libraries.txt"
DATA = "UnifiedServer"
REPORT = "r4s1-report.txt"


class Blocked(Exception):
    pass


def sha256(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def free_port():
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


def properties(directory):
    (directory / "server.properties").write_text("\n".join([
        "online-mode=false", "server-ip=127.0.0.1", f"server-port={free_port()}", "enable-query=false",
        "enable-rcon=false", "white-list=false", "level-type=minecraft\\:flat", "generate-structures=false",
        "spawn-protection=0", "view-distance=2", "simulation-distance=2", ""]), encoding="utf-8")


def java():
    return os.environ.get("JAVA_HOME") and str(Path(os.environ["JAVA_HOME"]) / "bin" / "java") or "java"


def universal_jar(minecraft):
    jars = sorted(j for j in FABRIC[minecraft]["dist"].glob(f"unified-server-{minecraft}.*.jar")
                  if not re.search(r"-(fabric|paper|neoforge|forge)\.jar$", j.name))
    if len(jars) != 1:
        raise Blocked(f"expected one verified unified-server-{minecraft}.*.jar in "
                      f"{FABRIC[minecraft]['dist'].relative_to(ROOT)} (./gradlew collectJars"
                      f"{' -Punified.mc=26.4 --no-configuration-cache' if minecraft == '26.4' else ''})")
    return jars[0]


def freeze(jar, evidence):
    target = evidence / "artifact" / jar.name
    target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(jar, target)
    target.chmod(0o444)
    return target


def run_server(command, directory, evidence, label, timeout):
    """Starts the server, waits for "Done (", stops it with "stop"; returns (console lines, exit code)."""
    slots = mclaunch.acquire_slot(1)
    lines = []
    log = (evidence / f"{label}-console.log").open("w", encoding="utf-8")
    try:
        process = subprocess.Popen(command, cwd=directory, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                   stderr=subprocess.STDOUT, text=True, start_new_session=True)
        done = threading.Event()

        def pump():
            for line in process.stdout:
                lines.append(line.rstrip("\n"))
                log.write(line)
                log.flush()
                if "Done (" in line:
                    done.set()

        reader = threading.Thread(target=pump, daemon=True)
        reader.start()
        deadline = time.monotonic() + timeout
        while not done.is_set() and process.poll() is None and time.monotonic() < deadline:
            time.sleep(0.5)
        started = done.is_set()
        if process.poll() is None:
            if started:
                time.sleep(2)
            process.stdin.write("stop\n")
            process.stdin.flush()
            try:
                process.wait(120)
            except subprocess.TimeoutExpired:
                process.terminate()
                try:
                    process.wait(30)
                except subprocess.TimeoutExpired:
                    process.kill()
                    process.wait()
                raise AssertionError(f"{label} did not stop within 120 s after 'stop'")
        reader.join(10)
        if not started:
            raise AssertionError(f"{label} never reached 'Done (' (exit {process.returncode})")
        return lines, process.returncode
    finally:
        log.close()
        slots.release()


def loaded_classes(path):
    """class name -> source, from -Xlog:class+load."""
    classes = {}
    if path.is_file():
        for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
            m = re.search(r"\]\s(\S+) source: (.*)$", line)
            if m:
                classes[m.group(1)] = m.group(2)
    return classes


def unified_errors(lines):
    bad = []
    for line in lines:
        low = line.lower()
        if "unified" in low and ("exception" in low or "error" in low) and "refusing to load" not in low:
            bad.append(line.strip()[:200])
    return bad


# ---- Fabric ----

def fabric(minecraft, directory, evidence, timeout, report):
    install = FABRIC[minecraft]["install"]
    api = next(iter(glob.glob(str(Path.home() / ".gradle/caches/modules-2/files-2.1/net.fabricmc.fabric-api/fabric-api"
                                  / FABRIC[minecraft]["api"] / "*" / f"fabric-api-{FABRIC[minecraft]['api']}.jar"))), None)
    for path in (install / "fabric-server-launch.jar", install / "server.jar"):
        if not path.is_file():
            raise Blocked(f"missing {path.relative_to(ROOT)} (run an AT3 Fabric dedicated case for {minecraft} once)")
    if api is None:
        raise Blocked(f"Fabric API {FABRIC[minecraft]['api']} is not in the Gradle cache (build :mods:server once)")
    jar = freeze(universal_jar(minecraft), evidence)
    report["jar"] = jar.name
    report["jar.sha256"] = sha256(jar)
    properties(directory)
    classlog = evidence / "fabric-class-load.log"
    command = [java(), "-Xmx1G", f"-Dunified.test.instance=r4s1-fabric-{minecraft}", "-Duser.language=en",
               "-Duser.country=US", f"-Xlog:class+load=info:file={classlog}",
               f"-Dfabric.gameJarPath={install / 'server.jar'}", f"-DbundlerRepoDir={install / 'bundler'}",
               f"-Dfabric.addMods={jar}{os.pathsep}{api}",
               "-jar", str(install / "fabric-server-launch.jar"), "nogui"]
    lines, code = run_server(command, directory, evidence, "fabric", timeout)
    problems = []
    enabled = [l for l in lines if "Unified Server Fabric" in l and " enabled: protocol 1" in l]
    report["fabric.startup"] = enabled[0].split("]: ", 1)[-1] if enabled else ""
    if not enabled:
        problems.append("no 'Unified Server Fabric ... enabled' line")
    classes = loaded_classes(classlog)
    foreign = sorted(c for c in classes if c.startswith(("unified.server.paper.", "org.bukkit.", "io.papermc.")))
    report["fabric.adapter_loaded"] = str("unified.server.UnifiedServerFabric" in classes).lower()
    report["fabric.paper_classes_loaded"] = ",".join(foreign) or "none"
    if "unified.server.UnifiedServerFabric" not in classes:
        problems.append("the Fabric adapter was not loaded")
    if foreign:
        problems.append(f"Paper classes loaded on Fabric: {foreign[:5]}")
    if (directory / "plugins" / DATA).exists():
        problems.append("a Paper data folder appeared on Fabric")
    report["fabric.exit"] = str(code)
    if code != 0:
        problems.append(f"Fabric exit code {code}")
    problems += [f"log: {l}" for l in unified_errors(lines)]
    if sha256(jar) != report["jar.sha256"]:
        problems.append("the JAR changed during the run")
    return problems


# ---- Paper ----

def tampered_copy(jar, target):
    """The same JAR with one byte of the nested protocol library flipped; the integrity manifest is unchanged."""
    with zipfile.ZipFile(jar) as src, zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as out:
        for info in src.infolist():
            data = src.read(info)
            if info.filename.startswith("META-INF/jars/unified-protocol-"):
                data = bytearray(data)
                data[len(data) // 2] ^= 0x01
                data = bytes(data)
            out.writestr(info, data)


def paper_start(label, plugin_jar, directory, evidence, timeout, report):
    plugins = directory / "plugins"
    plugins.mkdir(exist_ok=True)
    for old in plugins.glob("unified-server-*.jar"):
        old.unlink()
    copy = plugins / plugin_jar.name
    shutil.copyfile(plugin_jar, copy)
    if sha256(copy) != sha256(plugin_jar):
        raise AssertionError("plugin copy differs from its source")
    properties(directory)
    PAPER_CACHE.mkdir(parents=True, exist_ok=True)
    classlog = evidence / f"{label}-class-load.log"
    command = [java(), "-Xmx1G", "-Dunified.test.instance=r4s1-paper", "-Duser.language=en", "-Duser.country=US",
               f"-Xlog:class+load=info:file={classlog}", f"-DbundlerRepoDir={PAPER_CACHE}",
               "-jar", str(PAPER_JAR), "--nogui"]
    lines, code = run_server(command, directory, evidence, label, timeout)
    copy_sha = sha256(copy)
    copy.unlink()
    return {"lines": lines, "exit": code, "classes": loaded_classes(classlog), "copy_changed": copy_sha != sha256(plugin_jar)}


def cache_files(directory):
    cache = directory / "plugins" / DATA / "libraries"
    return sorted(p for p in cache.glob("*.jar")) if cache.is_dir() else []


def stat_key(path):
    st = path.stat()
    return (st.st_ino, st.st_mtime_ns, st.st_size)


def paper_libraries(jar):
    """The libraries the integrity manifest lists for Paper: name -> (SHA-256, length)."""
    with zipfile.ZipFile(jar) as archive:
        lines = [l.split() for l in archive.read(LIBRARIES).decode().splitlines() if l.strip() and l[0] != "#"]
    return {name: (digest, int(length)) for digest, length, name, platforms in lines
            if "paper" in platforms.split(",")}


def cache_problems(label, directory, libraries):
    """The cache holds exactly one verified copy of each library listed for Paper, and nothing else."""
    held = sorted((sha256(p), p.stat().st_size) for p in cache_files(directory))
    if held != sorted(libraries.values()):
        return [f"{label}: cache holds {[p.name for p in cache_files(directory)]}, "
                f"expected one verified copy of each of {sorted(libraries)}"]
    return []


def enabled(run):
    return any("Unified Server Paper" in l and " enabled: protocol 1" in l for l in run["lines"])


def check_isolation(label, run, cached, problems, report):
    classes = run["classes"]
    for forbidden in ("net.fabricmc.", "net.neoforged.", "net.minecraftforge.", "org.spongepowered.asm.",
                      "unified.server.common.", "unified.server.UnifiedServerFabric", "unified.server.FabricDiagnostics",
                      "unified.server.CompanionPayload", "unified.server.FabricAdminCommand", "unified.server.EraCommands"):
        hits = sorted(c for c in classes if c.startswith(forbidden))
        if hits:
            problems.append(f"{label}: {forbidden}* loaded on Paper: {hits[:3]}")
    endpoint = classes.get("unified.protocol.server.CompanionEndpoint", "")
    report[f"{label}.protocol_source"] = endpoint
    if cached and cached.name not in endpoint:
        problems.append(f"{label}: protocol classes not loaded from the verified cache ({endpoint!r})")
    plugin = classes.get("unified.server.paper.UnifiedServerPaper", "")
    report[f"{label}.plugin_source"] = plugin


def check_clean(label, run, problems, report):
    report[f"{label}.exit"] = str(run["exit"])
    if run["exit"] != 0:
        problems.append(f"{label}: exit code {run['exit']}")
    if run["copy_changed"]:
        problems.append(f"{label}: the plugin JAR changed during the run")
    problems += [f"{label}: log: {l}" for l in unified_errors(run["lines"])]


def paper(directory, evidence, timeout, report):
    if not PAPER_JAR.is_file():
        raise Blocked(f"missing {PAPER_JAR.relative_to(ROOT)} (run an AT3 Paper case with --online once)")
    jar = freeze(universal_jar("26.3"), evidence)
    report["jar"] = jar.name
    report["jar.sha256"] = sha256(jar)
    libraries = paper_libraries(jar)
    report["paper.libraries"] = " ".join(sorted(libraries))
    name = next(n for n in libraries if n.startswith("unified-protocol-"))
    digest = libraries[name][0]
    problems = []

    # 1. Cold start: one verified extraction of each library listed for Paper, and of no other.
    run = paper_start("cold", jar, directory, evidence, timeout, report)
    files = cache_files(directory)
    report["cold.cache"] = " ".join(f"{p.name}:{sha256(p)}" for p in files)
    if not enabled(run):
        problems.append("cold: companion not enabled")
    for library in libraries:
        if not any("extracted and verified" in l and library in l for l in run["lines"]):
            problems.append(f"cold: no verified extraction of {library} logged")
    wrong = cache_problems("cold", directory, libraries)
    problems += wrong
    cached = None if wrong else next(p for p in files if p.name.startswith("unified-protocol-"))
    check_isolation("cold", run, cached, problems, report)
    check_clean("cold", run, problems, report)
    if cached is None:
        return problems

    # 2. Warm start: reused, never rewritten.
    before = {p.name: stat_key(p) for p in cache_files(directory)}
    run = paper_start("warm", jar, directory, evidence, timeout, report)
    after = {p.name: stat_key(p) for p in cache_files(directory)}
    report["warm.unchanged"] = str(after == before).lower()
    if not enabled(run):
        problems.append("warm: companion not enabled")
    if not any("reused from the verified cache" in l for l in run["lines"]):
        problems.append("warm: reuse not logged")
    if any("extracted and verified" in l for l in run["lines"]) or after != before:
        problems.append("warm: the cache was written")
    check_isolation("warm", run, cached, problems, report)
    check_clean("warm", run, problems, report)

    # 3. Truncated cache, then 4. same-size corruption: repaired atomically before use.
    for label, corrupt in (("truncated", lambda b: b[: len(b) // 3]),
                           ("samesize", lambda b: b[:100] + bytes([b[100] ^ 0xFF]) + b[101:])):
        cached.write_bytes(corrupt(cached.read_bytes()))
        run = paper_start(label, jar, directory, evidence, timeout, report)
        report[f"{label}.repaired_sha256"] = sha256(cached)
        if not any("cached copy is corrupt" in l for l in run["lines"]):
            problems.append(f"{label}: corruption not detected")
        problems += cache_problems(label, directory, libraries)
        if not enabled(run):
            problems.append(f"{label}: companion not enabled after repair")
        check_isolation(label, run, cached, problems, report)
        check_clean(label, run, problems, report)

    # 5. Tampered nested library: rejected before the cache changes; Paper does not enable the plugin.
    tampered = evidence / "artifact" / f"tampered-{jar.name}"
    tampered_copy(jar, tampered)
    before = stat_key(cached)
    run = paper_start("tampered", tampered, directory, evidence, timeout, report)
    refusal = [l for l in run["lines"] if "library integrity check failed" in l]
    report["tampered.refusal"] = refusal[0].strip()[:300] if refusal else ""
    if not refusal:
        problems.append("tampered: no integrity refusal logged")
    if enabled(run) or "unified.server.paper.UnifiedServerPaper" in run["classes"]:
        problems.append("tampered: the plugin was loaded")
    if stat_key(cached) != before or sha256(cached) != digest:
        problems.append("tampered: the cache changed")
    report["tampered.exit"] = str(run["exit"])
    if run["exit"] != 0:
        problems.append(f"tampered: exit code {run['exit']}")

    # 6. An artifact not validated on Paper (the 26.4 universal JAR) is refused before any library work.
    try:
        unvalidated = freeze(universal_jar("26.4"), evidence)
    except Blocked:
        unvalidated = None
        report["unvalidated"] = "not built (26.4 universal JAR absent); skipped"
    if unvalidated is not None:
        run = paper_start("unvalidated", unvalidated, directory, evidence, timeout, report)
        refusal = [l for l in run["lines"] if "not validated on Paper" in l]
        report["unvalidated.refusal"] = refusal[0].strip()[:300] if refusal else ""
        if not refusal or enabled(run):
            problems.append("unvalidated: the 26.4 artifact was not refused on Paper 26.3")
        if run["exit"] != 0:
            problems.append(f"unvalidated: exit code {run['exit']}")

    # 7. Back to the real JAR: the cache is still valid and reused.
    before = stat_key(cached)
    run = paper_start("final", jar, directory, evidence, timeout, report)
    if not enabled(run) or not any("reused from the verified cache" in l for l in run["lines"]):
        problems.append("final: verified cache not reused")
    if stat_key(cached) != before:
        problems.append("final: the cache was written")
    check_isolation("final", run, cached, problems, report)
    check_clean("final", run, problems, report)
    report["cache.files"] = ",".join(p.name for p in cache_files(directory))
    leftovers = [p.name for p in (directory / "plugins" / DATA / "libraries").glob(".*.tmp")]
    if leftovers:
        problems.append(f"temporary files left: {leftovers}")
    if sha256(jar) != report["jar.sha256"]:
        problems.append("the JAR changed during the run")
    return problems


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("platform", choices=("fabric-26.3", "fabric-26.4", "paper-26.3"))
    parser.add_argument("--dir", type=Path, required=True, help="the authorized fixture (owned by the runner)")
    parser.add_argument("--evidence", type=Path, required=True)
    parser.add_argument("--timeout", type=int, default=600)
    args = parser.parse_args()
    args.evidence.mkdir(parents=True, exist_ok=True)
    report = {"platform": args.platform}
    try:
        if args.platform.startswith("fabric"):
            problems = fabric(args.platform.split("-")[1], args.dir, args.evidence, args.timeout, report)
        else:
            problems = paper(args.dir, args.evidence, args.timeout, report)
        report["verdict"] = "FAIL" if problems else "PASS"
        (args.evidence / REPORT).write_text("".join(f"{k}={v}\n" for k, v in report.items()), encoding="utf-8")
        if problems:
            print("; ".join(problems))
            return 1
        print(f"{args.platform}: universal JAR {report['jar']} sha256 {report['jar.sha256'][:12]} PASS")
        return 0
    except Blocked as e:
        print(e)
        return 3
    except AssertionError as e:
        (args.evidence / REPORT).write_text("".join(f"{k}={v}\n" for k, v in report.items()), encoding="utf-8")
        print(e)
        return 1


if __name__ == "__main__":
    sys.exit(main())
