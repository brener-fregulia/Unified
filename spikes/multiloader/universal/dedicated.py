#!/usr/bin/env python3
"""R4-S0: run the universal server spike JAR, byte for byte, on a dedicated server in an authorized fixture.

Called by tests/acceptance/runner.py (kind "server-spike"), which owns the fixture: it checks the PO's eula.txt,
locks the fixture, removes what the run created and fails the case if eula.txt changed. This script never writes
eula.txt, never uses an EULA system property and never touches a directory it was not given.

Exit status: 0 PASS, 3 BLOCKED (missing prerequisite), anything else FAIL. The last line printed is the detail.
"""
import argparse
import hashlib
import os
import socket
import subprocess
import sys
import threading
import time
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "tests" / "packaged"))
import mclaunch  # noqa: E402  (the machine-wide test instance gate)

SPIKE = ROOT / "spikes" / "multiloader"
JAR = SPIKE / "universal" / "server" / "build" / "libs" / "unified-uspike-server-0.0.0-r01.jar"
FABRIC_INSTALL = ROOT / "tests" / "server-runtime" / "build" / "fabric-server" / "26.3-0.20.1"
FABRIC_API = SPIKE / "packaged" / "run" / "downloads" / "fabric-api-0.166.2+26.3.jar"
NEOFORGE_INSTALL = SPIKE / "packaged" / "run" / "server-neoforge-install"
NEOFORGE_VERSION = "26.3.0.119"
PAPER_JAR = ROOT / "tests" / "server-runtime" / "build" / "paper" / "paper-26.3-273.jar"
PAPER_CACHE = ROOT / "tests" / "server-runtime" / "build" / "paper-cache" / "26.3-273"
REPORT = "unified_userver-report.txt"


class Blocked(Exception):
    pass


def sha256(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def free_port():
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


def properties(directory, port):
    (directory / "server.properties").write_text("\n".join([
        "online-mode=false", "server-ip=127.0.0.1", f"server-port={port}", "enable-query=false",
        "enable-rcon=false", "white-list=false", "level-type=minecraft\\:flat", "generate-structures=false",
        "spawn-protection=0", "view-distance=2", "simulation-distance=2", ""]), encoding="utf-8")


def java():
    return os.environ.get("JAVA_HOME") and str(Path(os.environ["JAVA_HOME"]) / "bin" / "java") or "java"


def run_server(command, directory, evidence, label, timeout):
    """Starts the server, waits for "Done (", stops it with "stop" and returns the console lines."""
    slots = mclaunch.acquire_slot(1)
    lines = []
    log = (evidence / "server-console.log").open("w", encoding="utf-8")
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
                time.sleep(3)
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


def read_report(path):
    if not path.is_file():
        raise AssertionError(f"no report at {path}")
    return dict(line.split("=", 1) for line in path.read_text(encoding="utf-8").splitlines() if "=" in line)


def expect(report, key, value, problems):
    if report.get(key) != value:
        problems.append(f"{key}={report.get(key)!r}, expected {value!r}")


def check_common(report, platform, problems):
    expect(report, "platform", platform, problems)
    expect(report, "environment", "server", problems)
    expect(report, "adapters.initialized", platform, problems)
    expect(report, "shutdown", "clean", problems)
    if not report.get("describe.server", "").startswith(f"platform={platform};minecraft=26.3;levels="):
        problems.append(f"describe.server={report.get('describe.server')!r}")


def check_log(lines, problems):
    for line in lines:
        lowered = line.lower()
        if ("unified_userver" in lowered or "uspike" in lowered or "unifieduserverspike" in lowered) and (
                "error" in lowered or "exception" in lowered or "warn" in lowered):
            problems.append("log: " + line.strip()[:200])


def fabric(directory, evidence, timeout):
    for path in (FABRIC_INSTALL / "fabric-server-launch.jar", FABRIC_INSTALL / "server.jar", FABRIC_API):
        if not path.is_file():
            raise Blocked(f"missing {path.relative_to(ROOT)} (run :tests:server-runtime:installFabricServer and "
                          "spikes/multiloader/packaged/run.sh downloads once, online)")
    properties(directory, free_port())
    command = [java(), "-Xmx1G", "-Dunified.test.instance=r4s0-fabric", "-Duser.language=en", "-Duser.country=US",
               f"-Dfabric.gameJarPath={FABRIC_INSTALL / 'server.jar'}",
               f"-DbundlerRepoDir={FABRIC_INSTALL / 'bundler'}",
               f"-Dfabric.addMods={JAR}{os.pathsep}{FABRIC_API}",
               "-jar", str(FABRIC_INSTALL / "fabric-server-launch.jar"), "nogui"]
    lines, _ = run_server(command, directory, evidence, "Fabric", timeout)
    report = read_report(directory / REPORT)
    problems = []
    check_common(report, "fabric", problems)
    expect(report, "adapter", "unified.uspike.server.fabric.UniversalServerFabric", problems)
    expect(report, "mixin.verify.verdict", "PASS", problems)
    expect(report, "mixin.behavior.stop_server_calls", "1", problems)
    check_log(lines, problems)
    return report, problems


def neoforge_command():
    """run.sh's arguments with the install's relative library paths made absolute, so the fixture can be the cwd."""
    args = NEOFORGE_INSTALL / "libraries" / "net" / "neoforged" / "neoforge" / NEOFORGE_VERSION / "unix_args.txt"
    if not args.is_file():
        raise Blocked(f"missing {args.relative_to(ROOT)} (java -jar neoforge-{NEOFORGE_VERSION}-installer.jar "
                      f"--install-server {NEOFORGE_INSTALL.relative_to(ROOT)}, online)")
    libraries = str(NEOFORGE_INSTALL / "libraries")
    tokens = []
    for token in args.read_text(encoding="utf-8").split():
        token = token.replace("-DlibraryDirectory=libraries", f"-DlibraryDirectory={libraries}")
        token = os.pathsep.join(libraries + part[len("libraries"):] if part.startswith("libraries/") else part
                                for part in token.split(os.pathsep))
        tokens.append(token)
    return tokens


def neoforge(directory, evidence, timeout):
    command = [java(), "-Xmx1G", "-Dunified.test.instance=r4s0-neoforge", "-Duser.language=en",
               "-Duser.country=US", *neoforge_command(), "nogui"]
    mods = directory / "mods"
    mods.mkdir()
    copy = mods / JAR.name
    copy.write_bytes(JAR.read_bytes())
    properties(directory, free_port())
    lines, _ = run_server(command, directory, evidence, "NeoForge", timeout)
    report = read_report(directory / REPORT)
    problems = []
    check_common(report, "neoforge", problems)
    expect(report, "adapter", "unified.uspike.server.neoforge.UniversalServerNeoForge", problems)
    expect(report, "mixin.verify.verdict", "PASS", problems)
    expect(report, "mixin.behavior.stop_server_calls", "1", problems)
    if sha256(copy) != sha256(JAR):
        problems.append("the mod JAR changed during the run")
    if any("plugin.yml" in line or "bukkit" in line.lower() for line in lines):
        problems.append("NeoForge flagged the JAR as a Bukkit plugin")
    check_log(lines, problems)
    return report, problems


def paper(directory, evidence, timeout):
    if not PAPER_JAR.is_file():
        raise Blocked(f"missing {PAPER_JAR.relative_to(ROOT)} (run an AT3 Paper case with --online once)")
    plugins = directory / "plugins"
    plugins.mkdir()
    copy = plugins / JAR.name
    copy.write_bytes(JAR.read_bytes())
    if sha256(copy) != sha256(JAR):
        raise AssertionError("plugin copy differs from the built JAR")
    properties(directory, free_port())
    PAPER_CACHE.mkdir(parents=True, exist_ok=True)
    command = [java(), "-Xmx1G", "-Dunified.test.instance=r4s0-paper", "-Duser.language=en", "-Duser.country=US",
               f"-DbundlerRepoDir={PAPER_CACHE}", "-jar", str(PAPER_JAR), "--nogui"]
    lines, _ = run_server(command, directory, evidence, "Paper", timeout)
    data = plugins / "UnifiedUServerSpike"
    report = read_report(data / REPORT)
    problems = []
    check_common(report, "paper", problems)
    expect(report, "adapter", "unified.uspike.server.paper.UniversalServerPaper", problems)
    for key, value in (("isolation.plugin_sees_shared", "true"), ("isolation.server_sees_shared", "false"),
                       ("isolation.server_sees_plugin", "false"), ("isolation.fabric_loader_present", "false"),
                       ("isolation.neoforge_present", "false"), ("isolation.mixin_present", "false")):
        expect(report, key, value, problems)
    if "mixin.verify.verdict" in report:
        problems.append("Mixin verification ran on Paper")
    # PluginLoader extraction: one library, byte-identical to the JAR's single nested entry, loaded from there.
    with zipfile.ZipFile(JAR) as archive:
        nested = [n for n in archive.namelist() if n.startswith("META-INF/jars/") and n.endswith(".jar")]
        if len(nested) != 1:
            problems.append(f"nested libraries in the JAR: {nested}")
        nested_sha = hashlib.sha256(archive.read(nested[0])).hexdigest() if nested else None
    extracted = sorted((data / "libraries").glob("*.jar")) if (data / "libraries").is_dir() else []
    if len(extracted) != 1:
        problems.append(f"extracted libraries: {[p.name for p in extracted]}")
    else:
        report["r4s0.extracted"] = f"{extracted[0].name} {sha256(extracted[0])}"
        if sha256(extracted[0]) != nested_sha:
            problems.append("extracted library differs from the nested entry")
        expect(report, "shared.code_source", extracted[0].name, problems)
    report["r4s0.nested_sha256"] = nested_sha or ""
    if sha256(copy) != sha256(JAR):
        problems.append("the plugin JAR changed during the run")
    check_log(lines, problems)
    if any("remap" in line.lower() and "uspike" in line.lower() for line in lines):
        report["r4s0.paper_remapped"] = "true"
    return report, problems


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("platform", choices=("fabric", "neoforge", "paper"))
    parser.add_argument("--dir", type=Path, required=True, help="the authorized fixture (owned by the runner)")
    parser.add_argument("--evidence", type=Path, required=True)
    parser.add_argument("--timeout", type=int, default=600)
    args = parser.parse_args()
    args.evidence.mkdir(parents=True, exist_ok=True)
    try:
        if not JAR.is_file():
            raise Blocked(f"missing {JAR.relative_to(ROOT)} (./gradlew -p spikes/multiloader :universal:server:universalJar)")
        before = sha256(JAR)
        run = {"fabric": fabric, "neoforge": neoforge, "paper": paper}[args.platform]
        report, problems = run(args.dir, args.evidence, args.timeout)
        report["r4s0.jar_sha256"] = before
        if sha256(JAR) != before:
            problems.append("the built JAR changed during the run")
        (args.evidence / REPORT).write_text("".join(f"{k}={v}\n" for k, v in report.items()), encoding="utf-8")
        if problems:
            print("; ".join(problems))
            return 1
        print(f"{args.platform}: universal server JAR {before[:12]} ran on its own adapter, clean shutdown")
        return 0
    except Blocked as e:
        print(e)
        return 3
    except AssertionError as e:
        print(e)
        return 1


if __name__ == "__main__":
    sys.exit(main())
