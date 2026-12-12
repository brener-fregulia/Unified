#!/usr/bin/env python3
"""Run AT1 acceptance cases through the existing Gradle and Fabric launchers."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import platform
import re
import shutil
import signal
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
import zipfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
OPENAL_VERSION = "3.4.3"
LINUX_OPENAL_SHA1 = "7daa62f9f7b38b30e8a3d3bc7069e9b2e3cd52f0"
EULA_FIXTURE = Path.home() / ".local/share/unified/acceptance/eula/fabric-26.3"


def live_group(group):
    """List live processes belonging to this runner's private Linux session."""
    members = []
    for path in Path("/proc").glob("[0-9]*/stat"):
        try:
            fields = path.read_text().rsplit(")", 1)[1].split()
            if fields[0] not in ("Z", "X") and int(fields[2]) == group and int(fields[3]) == group:
                members.append(int(path.parent.name))
        except (OSError, ValueError, IndexError):
            continue
    return members


def stop_group(process):
    for sig in (signal.SIGTERM, signal.SIGKILL):
        if not live_group(process.pid):
            break
        try:
            os.killpg(process.pid, sig)
        except ProcessLookupError:
            break
        deadline = time.monotonic() + 3
        while live_group(process.pid) and time.monotonic() < deadline:
            process.poll()
            time.sleep(0.05)
    process.wait(timeout=3)
    return not live_group(process.pid)


def launch(command, log, timeout, env):
    with log.open("wb") as output:
        process = subprocess.Popen(command, cwd=ROOT, env=env, stdout=output,
                                   stderr=subprocess.STDOUT, start_new_session=True)
        timed_out = False
        try:
            process.wait(timeout=timeout)
        except subprocess.TimeoutExpired:
            timed_out = True
        finally:
            cleaned = stop_group(process)
    return process.returncode, timed_out, cleaned


def prepare_audio(profile, evidence, env):
    gradle_home = Path(env.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
    name = f"lwjgl-openal-{OPENAL_VERSION}-natives-linux.jar"
    cache = gradle_home / "caches/modules-2/files-2.1/org.lwjgl/lwjgl-openal"
    native_jar = cache / OPENAL_VERSION / LINUX_OPENAL_SHA1 / name
    if not native_jar.is_file() or hashlib.sha1(native_jar.read_bytes()).hexdigest() != LINUX_OPENAL_SHA1:
        return "official Minecraft 26.3 Linux x64 OpenAL native archive missing or mismatched"
    native = profile / "libopenal.so"
    with zipfile.ZipFile(native_jar) as archive:
        native.write_bytes(archive.read("linux/x64/org/lwjgl/openal/libopenal.so"))
    config = profile / "alsoft.conf"
    config.write_text("drivers = null\n", encoding="utf-8")
    env.update(ALSOFT_DRIVERS="null", ALSOFT_CONF=str(config), ALSOFT_LOGLEVEL="3",
               UNIFIED_ACCEPTANCE_OPENAL=str(native))
    code, timed_out, cleaned = launch(
        [sys.executable, str(HERE / "probe_audio.py"), str(native)],
        evidence / "audio.log", 10, env)
    if code or timed_out or not cleaned:
        return "OpenAL null-output context preflight failed"
    return None


def copy_evidence(profile, evidence):
    for name in ("verdict.txt", "production-jar.txt", "kwin-place.log"):
        path = profile / name
        if path.is_file():
            shutil.copyfile(path, evidence / name)
    for directory, patterns in {
        "screenshots": ("*.png",),
        "logs": ("*.log", "*.txt"),
        "crash-reports": ("*.txt",),
    }.items():
        source = profile / directory
        for pattern in patterns:
            for path in sorted(source.rglob(pattern)):
                if path.is_file() and path.resolve().is_relative_to(source.resolve()):
                    target = evidence / directory / path.relative_to(source)
                    target.parent.mkdir(parents=True, exist_ok=True)
                    shutil.copyfile(path, target)


def resolve_game_result(case, code, timed_out, cleaned, evidence):
    if not cleaned:
        return "FAIL", "launcher process group did not stop"
    if timed_out:
        return "FAIL", "launcher timed out"
    log = (evidence / "launch.log").read_text(encoding="utf-8", errors="replace")
    verdict = evidence / "verdict.txt"
    if not verdict.is_file():
        return "FAIL", f"missing in-game verdict (exit {code})"
    record = re.fullmatch(rf"{re.escape(case['id'])} (PASS|FAIL|BLOCKED)(?: ([^\r\n]+))?\n",
                          verdict.read_text(encoding="utf-8"))
    if not record:
        return "FAIL", "invalid in-game verdict"
    status, detail = record.groups()
    if status == "BLOCKED":
        return status, detail or "in-game prerequisite unavailable"
    if status == "FAIL":
        reason = "controlled assertion failed" if "AT1 controlled assertion" in log else "game assertion failed"
        return status, reason
    if code:
        return "FAIL", f"game reported completion but launcher exited {code}"
    if "OpenAL initialized on device No Output" not in log:
        return "BLOCKED", "game did not confirm the null-output sound device"
    if not any((evidence / "screenshots").rglob("*acceptance-complete*.png")):
        return "FAIL", "completion screenshot missing"
    return "PASS", "completed in-game assertions and captured framebuffer"


def run_game(case, evidence, timeout, output):
    if sys.platform != "linux" or platform.machine() not in ("x86_64", "AMD64"):
        return "BLOCKED", "verified OpenAL and machine-wide game gate currently require Linux x64"
    if not Path("/proc/self/stat").is_file():
        return "BLOCKED", "Linux process inspection and the machine-wide gate require /proc"
    if not (os.environ.get("DISPLAY") or os.environ.get("WAYLAND_DISPLAY")):
        return "BLOCKED", "graphical session or isolated display required"
    profile_parent = ROOT / case["module"] / "build"
    profile_parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="run-gametest-acceptance-", dir=profile_parent) as temporary:
        profile = Path(temporary)
        env = os.environ.copy()
        for key in ("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS", "JAVA_OPTS", "GRADLE_OPTS",
                    "ALSOFT_LOGFILE"):
            env.pop(key, None)
        env.update(UNIFIED_ACCEPTANCE_CASE=case["id"], UNIFIED_ACCEPTANCE_PROFILE=str(profile),
                   UNIFIED_TEST_OUTPUT=output)
        try:
            if problem := prepare_audio(profile, evidence, env):
                return "BLOCKED", problem
        except (OSError, zipfile.BadZipFile, KeyError) as error:
            return "BLOCKED", f"OpenAL preflight unavailable: {error}"
        (profile / "options.txt").write_text("version:5023\nmaxFps:30\nshowSubtitles:true\n", encoding="utf-8")
        command = [str(ROOT / "gradlew"), "--no-daemon", "--no-configuration-cache", "--offline",
                   "--console=plain", case["task"]]
        try:
            code, timed_out, cleaned = launch(command, evidence / "launch.log", timeout, env)
        finally:
            copy_evidence(profile, evidence)
        return resolve_game_result(case, code, timed_out, cleaned, evidence)


def eula_preflight():
    file = EULA_FIXTURE / "eula.txt"
    if file.resolve() != file:
        return "BLOCKED", "symlinks in the isolated EULA fixture are unsupported"
    try:
        values = [line.strip().partition("=")[2].strip()
                  for line in file.read_text(encoding="utf-8").splitlines()
                  if re.match(r"^eula\s*=", line.strip())]
    except (OSError, UnicodeError):
        values = []
    if values != ["true"]:
        return "BLOCKED", "missing PO-accepted eula.txt in the isolated Fabric 26.3 fixture"
    return "NOT_APPLICABLE", "fixture preflight passed; dedicated execution is outside AT1"


def timeout_probe(evidence):
    if sys.platform != "linux":
        return "BLOCKED", "Linux process group proof unavailable"
    # A launcher and a descendant both outlive the deadline without supervision.
    child = "import time; time.sleep(60)"
    parent = ("import os, subprocess, sys, time; "
              f"p = subprocess.Popen([sys.executable, '-c', {child!r}]); "
              "print(f'parent={os.getpid()} child={p.pid}', flush=True); time.sleep(60)")
    log = evidence / "launch.log"
    _, timed_out, cleaned = launch([sys.executable, "-c", parent], log, 2, os.environ)
    if timed_out and cleaned and re.search(r"parent=\d+ child=\d+", log.read_text()):
        return "FAIL", "controlled timeout; launcher and descendant stopped"
    return "FAIL", "timeout/descendant cleanup proof failed"


def write_reports(directory, results):
    (directory / "results.json").write_text(
        json.dumps({"schema": 1, "results": results}, indent=2) + "\n", encoding="utf-8")
    suite = ET.Element("testsuite", name="Unified acceptance", tests=str(len(results)),
                       failures=str(sum(r["status"] == "FAIL" for r in results)),
                       skipped=str(sum(r["status"] in ("BLOCKED", "NOT_APPLICABLE") for r in results)))
    for result in results:
        case = ET.SubElement(suite, "testcase", classname="unified.acceptance", name=result["id"],
                             time=str(result["seconds"]))
        if result["status"] == "FAIL":
            ET.SubElement(case, "failure", message=result["detail"])
        elif result["status"] != "PASS":
            ET.SubElement(case, "skipped", type=result["status"], message=result["detail"])
        ET.SubElement(case, "system-out").text = "\n".join([result["status"], *result["evidence"]])
    ET.ElementTree(suite).write(directory / "junit.xml", encoding="utf-8", xml_declaration=True)


def proof_matches(case, result):
    if case["expected"] != result["status"]:
        return False
    if case["id"] == "AT1-FAILURE":
        return result["detail"] == "controlled assertion failed" and any(
            "acceptance-failure" in path and path.endswith(".png") for path in result["evidence"])
    if case["id"] == "AT1-TIMEOUT":
        return result["detail"] == "controlled timeout; launcher and descendant stopped"
    return True


def main():
    cases = json.loads((HERE / "cases.json").read_text(encoding="utf-8"))["cases"]
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cases", nargs="*", metavar="CASE")
    parser.add_argument("--timeout", type=int, default=1800, help="whole Gradle invocation limit, in seconds")
    parser.add_argument("--window-output", default=os.environ.get("UNIFIED_TEST_OUTPUT", "HDMI-A-1"))
    parser.add_argument("--verify-probes", action="store_true",
                        help="exit zero on expected probe outcomes without changing case verdicts")
    args = parser.parse_args()
    by_id = {case["id"]: case for case in cases}
    if args.timeout <= 0 or any(case not in by_id for case in args.cases):
        parser.error("provide a positive timeout and IDs listed in cases.json")
    selected = [by_id[case] for case in dict.fromkeys(args.cases)] if args.cases else cases
    parent = ROOT / "build/acceptance"
    parent.mkdir(parents=True, exist_ok=True)
    directory = Path(tempfile.mkdtemp(prefix="run-", dir=parent))
    print(f"Evidence directory: {directory}", flush=True)
    results = []
    for case in selected:
        evidence = directory / case["id"]
        evidence.mkdir()
        start = time.monotonic()
        try:
            if case["kind"] == "game":
                status, detail = run_game(case, evidence, args.timeout, args.window_output)
            elif case["kind"] == "eula-preflight":
                status, detail = eula_preflight()
            else:
                status, detail = timeout_probe(evidence)
        except KeyboardInterrupt:
            status, detail = "FAIL", "run interrupted"
        except (OSError, subprocess.SubprocessError) as error:
            status, detail = "FAIL", str(error)
        result = {"id": case["id"], "status": status, "detail": detail,
                  "seconds": round(time.monotonic() - start, 3),
                  "references": case["references"], "os": platform.system(),
                  "evidence": sorted(p.relative_to(directory).as_posix() for p in evidence.rglob("*") if p.is_file())}
        result["matches_expected"] = proof_matches(case, result)
        results.append(result)
        write_reports(directory, results)
        print(f"{case['id']} {status} - {detail}", flush=True)
        if detail == "run interrupted":
            return 130
    if args.verify_probes:
        return 0 if all(r["matches_expected"] for r in results) else 1
    return 0 if all(r["status"] in ("PASS", "NOT_APPLICABLE") for r in results) else 1


def interrupt(signum, frame):
    raise KeyboardInterrupt


if __name__ == "__main__":
    signal.signal(signal.SIGTERM, interrupt)
    sys.exit(main())
