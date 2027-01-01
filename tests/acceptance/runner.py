#!/usr/bin/env python3
"""Run autonomous acceptance cases through the existing Gradle and Fabric launchers."""

import argparse
import atexit
from contextlib import nullcontext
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
import threading
import time
import urllib.request
import xml.etree.ElementTree as ET
import zipfile

from probe_audio import NULL_DEVICES
import windows
import at4
import progress

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "packaged"))
import governor  # noqa: E402  (AT4 resource governor, shared with tests/packaged/mclaunch.py)

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
# The OpenAL natives each target's Mojang version JSON lists (downloads.libraries): version, then per platform the
# classifier, SHA-1 and file name. 26.3 and 26.4: 2026-12-12; the others (MV2.3): 2026-12-23.
OPENAL_NATIVES = {
    "3.3.3": {"linux": ("linux", "3037360cc4595079bea240af250b6d1a527e0905", "libopenal.so"),
              "win32": ("windows", "cf83862ae95d98496b26915024c7e666d8ab1c8f", "OpenAL.dll")},
    "3.4.1": {"linux": ("linux", "dbff577119266cd4312e4eb9cc2b171407c56360", "libopenal.so"),
              "win32": ("windows", "08e83fdfdf65c80c9877c6fb6cb645d239ed7638", "OpenAL.dll")},
    "3.4.3": {"linux": ("linux", "7daa62f9f7b38b30e8a3d3bc7069e9b2e3cd52f0", "libopenal.so"),
              "win32": ("windows", "097c14cc0c264d64e4200fc319d86f559f8a6931", "OpenAL.dll")},
    "3.4.3-mojang": {"linux": ("linux", "e70db4a54ee98b5f7b4435f864edcfe42e730750", "libopenal.so"),
                     "win32": ("windows", "28cc07fec82a4a9e54d93fb250c3b1eae1746e72", "OpenAL.dll")},
}
OPENAL_VERSIONS = {"1.21": "3.3.3", "1.21.1": "3.3.3", "1.21.2": "3.3.3", "1.21.3": "3.3.3", "1.21.4": "3.3.3", "1.21.5": "3.3.3", "1.21.6": "3.3.3", "1.21.7": "3.3.3", "1.21.8": "3.3.3", "1.21.9": "3.3.3", "1.21.10": "3.3.3", "1.21.11": "3.3.3", "26.1": "3.4.1", "26.1.1": "3.4.1", "26.1.2": "3.4.1", "26.2": "3.4.1", "26.3": "3.4.3",
                   "26.4": "3.4.3-mojang", "26.4.1": "3.4.3-mojang"}
# MV2.3: the Fabric client targets and the data version of each (world_version in the client JAR's version.json).
DEFAULT_TARGET = "26.3"
# Ports with a stable Paper build, the one tests/server-runtime pins; only AT3-PAPER-TCP runs there.
PAPER_PORTS = {"26.2": "135", "26.1.2": "74", "1.21.11": "133", "1.21.10": "130", "1.21.8": "60", "1.21.7": "32",
               "1.21.6": "48", "1.21.4": "232", "1.21.3": "83", "1.21.1": "133", "1.21": "130"}
DATA_VERSIONS = {"1.21": 3953, "1.21.1": 3955, "1.21.2": 4080, "1.21.3": 4082, "1.21.4": 4189, "1.21.5": 4325, "1.21.6": 4435, "1.21.7": 4438, "1.21.8": 4440, "1.21.9": 4554, "1.21.10": 4556, "1.21.11": 4671, "26.1": 4786, "26.1.1": 4788, "26.1.2": 4790, "26.2": 4903, "26.3": 5023, "26.4": 5136,
                 "26.4.1": 5141}
EULA_FIXTURE = Path.home() / ".local/share/unified/acceptance/eula/fabric-26.3"
# AT3: runner-owned bookkeeping outside every fixture (interrupted-run recovery) and the fixture locks.
FIXTURE_STATE = ROOT / "build/acceptance-fixtures"
NETWORKS = ("client", "integrated", "lan", "dedicated-tcp", "server-only")
# MV2.1 artifact integrity: read-only copies of the verified client JARs, made once per run (freeze_client).
FROZEN = {}
# AT4: concurrency is decided by the resource governor (tests/packaged/governor.py): adaptive admission on validated
# hosts under the machine-wide instance ceiling, sequential on laptops, CI, Windows and unknown hosts. Supersedes the
# fixed two-scenario desktop limit of 2026-12-13 (PO direction, AT4 brief).
CI_VARIABLES = ("CI", "GITHUB_ACTIONS")
# Per-run AT4 state shared by the scheduler, launches and the pressure monitor.
RUN = {"visible": False, "guard": None, "fast_options": None, "extra_mods": {}, "stop": threading.Event(),
       "stop_reason": "", "governor": None, "instances_now": 0, "max_instances": 0, "max_scenarios": 0,
       "refusals": 0, "lock": threading.Lock(), "specs": {}, "launch_builds": 0,
       "tracker": None, "console": None, "reporter": None, "ceiling": None,
       # Set when the run itself is interrupted (a signal) while scenarios run in worker threads: every owned launch
       # stops its process group before the runner exits (found by the AT4.2 interruption check, 2026-12-21).
       "abort": threading.Event(), "active_launches": 0}
CURRENT = threading.local()


def track(phase, launch=None):
    """AT4.2: the current scenario entered a phase (startup, gameplay, validation, ...): live progress only."""
    tracker, case_id = RUN.get("tracker"), getattr(CURRENT, "case_id", None)
    if tracker is not None and case_id is not None:
        tracker.scenario_phase(case_id, phase, launch)
ADMISSION_WAIT = 1800  # seconds a scenario may wait for admission before it is reported BLOCKED_RESOURCES
# Kinds that never share the machine: they launch several targets or probe the environment itself.
EXCLUSIVE_KINDS = ("portability", "client-probe", "server-spike", "lan", "eula-preflight", "timeout")
EXCLUSIVE = "exclusive"
# Dedicated servers and LAN listen on network ports; one at a time, whatever the fixture.
SERVER_PORTS = "network:server-ports"


def concurrency_limit(requested=None, env=None, host=None, system=None, battery=None):
    """(jobs, reason): the governor's host policy; a request can only lower it. On a validated desktop `jobs` is the
    instance ceiling and admission decides how many scenarios really start; elsewhere it is 1."""
    if requested is not None and requested < 1:
        raise ValueError("jobs must be at least 1")
    policy = governor.host_policy(env, host, system, battery)
    allowed = policy["scenarios"] or policy["ceiling"]
    jobs = allowed if requested is None else min(requested, allowed)
    return jobs, policy["reason"] + (f", at most {jobs} by request" if requested and jobs < allowed else "")


def slot_directory():
    """Machine-wide scenario slots, beside the instance gate's (one directory per user)."""
    base = Path(os.environ.get("XDG_RUNTIME_DIR") or tempfile.gettempdir())
    user = os.environ.get("USER") or str(os.getuid())
    return base / f"unified-acceptance-slots-{user}"


class ScenarioSlot:
    """Holds one of `limit` machine-wide scenario slots (flock, released by the OS if the runner dies), so several
    runner processes together never exceed the host's concurrency. Waits up to `wait` seconds."""

    def __init__(self, limit, wait=3600, directory=None, poll=1.0):
        self.limit, self.wait, self.poll = limit, wait, poll
        self.directory = directory or slot_directory()
        self.handle = None

    def __enter__(self):
        import fcntl
        self.directory.mkdir(parents=True, exist_ok=True)
        deadline = time.monotonic() + self.wait
        while True:
            for index in range(self.limit):
                handle = (self.directory / f"slot-{index}.lock").open("w")
                try:
                    fcntl.flock(handle, fcntl.LOCK_EX | fcntl.LOCK_NB)
                except BlockingIOError:
                    handle.close()
                    continue
                handle.write(f"{os.getpid()}\n")
                handle.flush()
                self.handle = handle
                return index
            if time.monotonic() >= deadline:
                raise TimeoutError("no acceptance scenario slot became free")
            time.sleep(self.poll)

    def __exit__(self, *exc):
        if self.handle:
            self.handle.close()  # closing releases the lock
            self.handle = None
        return False


def resources(case):
    """What a case holds while it runs; two cases may overlap only when their sets are disjoint."""
    if case["kind"] in EXCLUSIVE_KINDS:
        return {EXCLUSIVE}
    held = {f"gradle-task:{task}" for task in (case.get("tasks") or [case.get("task")]) if task}
    if case.get("fixture"):
        held.add(f"fixture:{case['fixture']}")
    if case.get("network") in ("dedicated-tcp", "lan") or case.get("fixture"):
        held.add(SERVER_PORTS)
    return held


def compatible(case, running):
    """True when case may start beside every case in running."""
    mine = resources(case)
    if EXCLUSIVE in mine and running:
        return False
    for other in running:
        theirs = resources(other)
        if EXCLUSIVE in theirs or mine & theirs:
            return False
    return True


def schedule(cases, jobs, run, on_result, admit=None, admission_wait=ADMISSION_WAIT):
    """Runs cases with at most jobs at once, in order where possible, never overlapping their resources.

    run(case) returns a result; on_result(case, result) is called under a lock as each one ends. Returns the results
    in the cases' order. With jobs == 1 this is the old sequential loop exactly.

    AT4: admit(case, running_count) returns a held reservation (closed when the case ends) or None when resources are
    short now; a refused case waits (dynamic queue) and others that fit may start first. A case refused for longer
    than admission_wait is reported BLOCKED_RESOURCES (it never started), never PASS or FAIL, and is not retried."""
    pending = list(cases)
    running = {}
    results = {}
    lock = threading.Condition()
    stop = threading.Event()
    held = {}
    waiting_since = {}

    def worker(case):
        try:
            result = run(case)
        except BaseException as error:  # a crashed case is a FAIL, never a lost verdict
            result = {"id": case["id"], "status": "FAIL", "detail": f"runner error: {error}"}
        finally:
            if (reservation := held.pop(case["id"], None)) is not None:
                reservation.close()
        with lock:
            results[case["id"]] = result
            del running[case["id"]]
            on_result(case, result)
            if result.get("detail") == "run interrupted":
                stop.set()
            lock.notify_all()

    with lock:
        while pending or running:
            if not stop.is_set():
                for case in list(pending):
                    if len(running) >= jobs:
                        break
                    if compatible(case, running.values()):
                        if admit is not None:
                            reservation = admit(case, len(running))
                            if reservation is None:
                                started = waiting_since.setdefault(case["id"], time.monotonic())
                                if time.monotonic() - started > admission_wait:
                                    pending.remove(case)
                                    result = {"id": case["id"], "status": "BLOCKED_RESOURCES",
                                              "detail": "not admitted within "
                                                        f"{admission_wait} s; not started"}
                                    results[case["id"]] = result
                                    on_result(case, result)
                                continue
                            if reservation is not True:
                                held[case["id"]] = reservation
                        pending.remove(case)
                        running[case["id"]] = case
                        if jobs == 1:
                            lock.release()
                            try:
                                worker(case)
                            finally:
                                lock.acquire()
                        else:
                            threading.Thread(target=worker, args=(case,), daemon=True).start()
                    elif jobs > 1 and not running:
                        break
            elif not running:
                break
            if running or (pending and not stop.is_set()):
                lock.wait(1)
            elif stop.is_set():
                break
    return [results[c["id"]] for c in cases if c["id"] in results]


# SC9.3.1: shared by every launch from this checkout, including other runner processes.
BUILD_LOCK = ROOT / "build" / "acceptance" / "gradle-build.lock"


def prepare_commands(cases, online):
    """One sequential Gradle build per argument set: `prepareAcceptanceLaunch` builds every dependency of the cases'
    launch tasks, so concurrent launches find their outputs up to date. (The former `<task> -x <task>` built nothing:
    Gradle's -x also excludes the dependencies only that task needs, so concurrent launches compiled, SC9.3.1.)"""
    groups = {}
    for case in cases:
        tasks = case.get("tasks") or list(case.get("roles", {}).values()) or ([case["task"]] if case.get("task") else [])
        if case["kind"] in ("game", "lan") and tasks:
            groups.setdefault(tuple(case.get("gradle_args", ())), []).extend(tasks)
    network = () if online else ("--offline",)
    return [gradle_command("--no-daemon", "--no-configuration-cache", *network, "--console=plain", "-q", *args,
                           "-Punified.acceptance.prepareTasks=" + ",".join(dict.fromkeys(tasks)),
                           ":prepareAcceptanceLaunch")
            for args, tasks in groups.items()]


def prepare_builds(cases, online):
    """Runs the prepare builds in sequence. Returns None, or why the run cannot start."""
    for command in prepare_commands(cases, online):
        try:
            done = subprocess.run(lowered(command), cwd=ROOT, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE,
                                  text=True, timeout=1800)
        except (OSError, subprocess.SubprocessError) as error:
            return f"prepare build failed: {error}"
        if done.returncode != 0:
            return "prepare build failed: " + (done.stderr.strip().splitlines() or ["exit " + str(done.returncode)])[-1]
    return None


# AT4.1 direct launch. A capture build runs each launch task once with the test-only agent tests/launch-capture,
# which records the exact command, working directory and environment Gradle starts the game with (classpath, Loom's
# arguments, fixtures, background window, frozen artifacts) and stops before the game runs. Launches then start that
# command themselves: no Gradle process per game. Per-case values Gradle reads while configuring are captured as
# placeholders and substituted at launch; what a task's own setup writes into the run directory (for example the
# settings-runtime options.txt seed) is captured too and copied in before each launch, as Gradle would.
CAPTURE_ROOT = ROOT / "build" / "acceptance" / "launch-capture"
# Read while Gradle configures a launch, set per case: captured as placeholders.
CONFIG_PATHS = ("UNIFIED_ACCEPTANCE_PROFILE", "UNIFIED_ACCEPTANCE_OPENAL", "UNIFIED_ACCEPTANCE_SERVER_DIR")
CONFIG_TEXT = ("UNIFIED_ACCEPTANCE_CASE",)
# Read while Gradle configures a launch, constant per case: part of the capture key.
CONFIG_VALUES = ("UNIFIED_ACCEPTANCE_NETWORK",)


def at4_arguments(case):
    arguments = ["-Punified.test.visible=true"] if RUN["visible"] else []
    mods = list(RUN["extra_mods"].get(case.get("environment"), ()))
    for group in case.get("compat_mods", ()):  # SA3.3: only the cases that name a compatibility group load it
        mods.extend(RUN["extra_mods"].get("compat:" + group, ()))
    if mods:
        arguments.append("-Punified.test.extraMods=" + os.pathsep.join(str(m) for m in mods))
    return arguments


def capture_key(case, task, present):
    """What makes Gradle configure a launch differently: arguments, the task's project, which per-case values are
    set, and the constant ones."""
    project = task.rsplit(":", 1)[0]
    return (tuple(case.get("gradle_args", ())), tuple(at4_arguments(case)), project,
            tuple(name for name in CONFIG_PATHS + CONFIG_TEXT if present.get(name)),
            tuple((name, present.get(name)) for name in CONFIG_VALUES))


def predicted_config(case):
    """The configuration-time variables a game case's launch will carry (run_in_profile and run_fixture_game)."""
    names = {name: "1" for name in ("UNIFIED_ACCEPTANCE_PROFILE", "UNIFIED_ACCEPTANCE_OPENAL",
                                    "UNIFIED_ACCEPTANCE_CASE")}
    if case.get("fixture") and case.get("fixture_role", "profile") != "profile":
        names["UNIFIED_ACCEPTANCE_SERVER_DIR"] = "1"
    for name in CONFIG_VALUES:
        if value := case.get("env", {}).get(name):
            names[name] = value
    return names


def capture_groups(cases):
    groups = {}
    for case in cases:
        if case["kind"] != "game" and not (case["kind"] == "lan" and case.get("fixture")):
            continue
        present = predicted_config(case)
        for task in case.get("tasks") or list(case.get("roles", {}).values()) or ([case["task"]] if case.get("task") else []):
            key = capture_key(case, task, present)
            group = groups.setdefault(key, {"case": case, "present": present, "tasks": []})
            if task not in group["tasks"]:
                group["tasks"].append(task)
    return groups


def capture_launches(cases, online):
    """Runs the capture builds (sequential, after the prepare build). Returns ({(key, task): spec}, builds, notes);
    a launch without a spec falls back to Gradle."""
    specs, notes, builds = {}, [], 0
    shutil.rmtree(CAPTURE_ROOT, ignore_errors=True)
    for index, (key, group) in enumerate(capture_groups(cases).items()):
        directory = CAPTURE_ROOT / f"group-{index}"
        (directory / "profile").mkdir(parents=True)
        placeholders = {"UNIFIED_ACCEPTANCE_PROFILE": str(directory / "profile"),
                        "UNIFIED_ACCEPTANCE_OPENAL": str(directory / "placeholder-openal.so"),
                        "UNIFIED_ACCEPTANCE_SERVER_DIR": str(directory / "placeholder-server"),
                        "UNIFIED_ACCEPTANCE_CASE": f"unified-placeholder-case-{index}"}
        env = game_env(group["case"], directory / "profile", "none")
        for name in CONFIG_PATHS + CONFIG_TEXT:
            env.pop(name, None)
            if group["present"].get(name):
                env[name] = placeholders[name]
        network = () if online else ("--offline",)
        command = gradle_command("--no-daemon", "--no-configuration-cache", *network, "--console=plain", "-q",
                                 *key[0], *key[1], f"-Punified.acceptance.captureDir={directory}", *group["tasks"])
        builds += 1
        try:
            done = subprocess.run(lowered(command), cwd=ROOT, env=env, stdout=subprocess.DEVNULL,
                                  stderr=subprocess.PIPE, text=True, timeout=1800)
            failed = done.returncode != 0 and (done.stderr.strip().splitlines() or [f"exit {done.returncode}"])[-1]
        except (OSError, subprocess.SubprocessError) as error:
            failed = str(error)
        if failed:
            notes.append(f"capture build for {', '.join(group['tasks'])} failed ({failed}): Gradle launches")
            continue
        for task in group["tasks"]:
            file = directory / (task.lstrip(":").replace(":", "_") + ".json")
            if not file.is_file():
                notes.append(f"{task}: no launch captured (not a Loom game task): Gradle launch")
                continue
            captured = json.loads(file.read_text(encoding="utf-8"))
            command = []
            for argument in captured["command"]:
                if argument.startswith("@"):
                    # Loom's per-task argument file is rewritten by the next capture of the same task: keep a copy.
                    copy = directory / ("args-" + file.stem)
                    shutil.copyfile(argument[1:], copy)
                    argument = "@" + str(copy)
                command.append(argument)
            specs[(key, task)] = {
                "command": command, "cwd": captured["cwd"], "seed": str(directory / "profile"),
                "env_set": {k: v for k, v in captured["env"].items() if env.get(k) != v},
                "env_unset": sorted(k for k in env if k not in captured["env"]),
                "placeholders": {name: placeholders[name] for name in CONFIG_PATHS + CONFIG_TEXT
                                 if group["present"].get(name)},
            }
    return specs, builds, notes


def direct_launch(case, task, spec, profile, log, timeout, env):
    """Starts a captured launch without Gradle: placeholders substituted, the task's run-directory seed copied in,
    the instance gate's slots and the KWin placement taken as Gradle's launch actions would (root build.gradle.kts
    BeforeTestLaunch), and the same owned-process supervision as every launch."""
    values = {placeholder: env[name] for name, placeholder in spec["placeholders"].items()}

    def substitute(text):
        for placeholder in sorted(values, key=len, reverse=True):
            text = text.replace(placeholder, values[placeholder])
        return text

    seed = Path(spec["seed"])
    for path in sorted(seed.rglob("*")):
        if path.is_file():
            target = profile / path.relative_to(seed)
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(path, target)
    launch_env = dict(env)
    for name in spec["env_unset"]:
        launch_env.pop(name, None)
    launch_env.update({name: substitute(value) for name, value in spec["env_set"].items()})
    command = [substitute(argument) for argument in spec["command"]]
    import mclaunch  # the instance gate (shared slot files with Gradle); Linux only, never on Windows
    needed = max(1, sum(at4.instances(case).values()))
    track("gate")
    try:
        slots = mclaunch.acquire_slot(needed, timeout=max(1, int(timeout)))
    except SystemExit as error:
        log.write_text(f"instance gate: {error}\n", encoding="utf-8")
        return None, True, True
    placer = None
    output = env.get("UNIFIED_TEST_OUTPUT", "")
    try:
        if output and output != "none" and shutil.which("python3"):
            with (profile / "kwin-place.log").open("wb") as placement:
                placer = subprocess.Popen(["python3", "-I", str(ROOT / "tests/packaged/kwin_place.py"),
                                           f"--marker=-Dunified.test.instance={task}", "--output", output],
                                          stdout=placement, stderr=subprocess.STDOUT)
        return launch(command, log, timeout, launch_env, cwd=Path(substitute(spec["cwd"])), tracked=True)
    finally:
        if placer is not None:
            placer.terminate()
            try:
                placer.wait(timeout=5)
            except subprocess.TimeoutExpired:
                placer.kill()
        slots.release()


def fixture_path(fixture_id):
    """A PO-authorized fixture directory; every fixture sits beside the original Fabric 26.3 one."""
    return EULA_FIXTURE.parent / fixture_id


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


def game_pids(root):
    """Java processes in an owned launch tree (the game and any dedicated server it started)."""
    pids = []
    for pid in governor.owned_tree(root):
        try:
            argv0 = Path(f"/proc/{pid}/cmdline").read_bytes().split(b"\0")[0].decode(errors="replace")
        except OSError:
            continue
        if os.path.basename(argv0).startswith("java"):
            pids.append(pid)
    return pids


class GameplayWatch:
    """AT4.2: reads a launch log as it grows and reports when Minecraft's startup ends (progress.GAMEPLAY_MARKERS)."""

    def __init__(self, log):
        self.log, self.offset, self.tail, self.seen = log, 0, b"", False

    def poll(self):
        if self.seen:
            return False
        try:
            with self.log.open("rb") as source:
                source.seek(self.offset)
                chunk = source.read(4 * 1024 * 1024)
        except OSError:
            return False
        self.offset += len(chunk)
        window = self.tail + chunk
        self.tail = window[-128:]
        self.seen = any(marker in window for marker in progress.GAMEPLAY_MARKERS)
        return self.seen


def launch(command, log, timeout, env, cwd=ROOT, tracked=False):
    """Runs an owned launch in its own session (one process group, one scheduler autogroup) at lowered priority, and
    watches it: peak memory and CPU time of the tree, its game PIDs (for the focus check) and the run's critical
    pressure signal, on which only this owned group is stopped (AT4). A tracked launch (a game, not a preflight)
    reports its startup, gameplay and cleanup phases to the live progress (AT4.2)."""
    stats = getattr(CURRENT, "stats", None)
    with log.open("wb") as output:
        if sys.platform == "win32":
            return windows.launch(command, output, timeout, env, ROOT)
        niced = ["nice", "-n", "10", *command] if shutil.which("nice") else command
        process = subprocess.Popen(niced, cwd=cwd, env=env, stdout=output,
                                   stderr=subprocess.STDOUT, start_new_session=True)
        try:
            # The new session is its own autogroup: lower the whole group's CPU weight (owned processes only).
            Path(f"/proc/{process.pid}/autogroup").write_text("10")
        except OSError:
            pass
        timed_out = False
        deadline = time.monotonic() + timeout
        started = time.monotonic()
        watch = GameplayWatch(log) if tracked else None
        if watch:
            track("startup")
        with RUN["lock"]:
            RUN["active_launches"] += 1
        try:
            while True:
                try:
                    process.wait(timeout=2)
                    break
                except subprocess.TimeoutExpired:
                    pass
                if watch and watch.poll():
                    track("gameplay")
                if stats is not None:
                    rss, cpu = governor.tree_usage(process.pid)
                    stats["peak_rss"] = max(stats.get("peak_rss", 0), rss)
                    stats["cpu_seconds"] = max(stats.get("cpu_seconds", 0.0), stats.get("cpu_base", 0.0) + cpu)
                    stats.setdefault("pids", set()).update(game_pids(process.pid))
                    stats["wall"] = stats.get("wall_base", 0.0) + time.monotonic() - started
                    reservation = getattr(CURRENT, "reservation", None)
                    if reservation is not None and not reservation.record.get("measured") \
                            and rss >= 0.5 * reservation.record["demand"]["ram"]:
                        reservation.mark_measured()
                if RUN["abort"].is_set():
                    if stats is not None:
                        stats["aborted"] = True
                    break
                if RUN["stop"].is_set():
                    if stats is not None:
                        stats["interrupted"] = RUN["stop_reason"]
                    break
                if time.monotonic() >= deadline:
                    timed_out = True
                    break
        finally:
            if watch:
                track("cleanup")
            try:
                cleaned = stop_group(process)
            finally:
                with RUN["lock"]:
                    RUN["active_launches"] -= 1
            if stats is not None:
                stats["cpu_base"] = stats.get("cpu_seconds", 0.0)
                stats["wall_base"] = stats.get("wall", 0.0)
    return process.returncode, timed_out, cleaned


def prepare_audio(profile, evidence, env, online=False):
    version = OPENAL_VERSIONS[env.get("UNIFIED_ACCEPTANCE_MC") or DEFAULT_TARGET]
    classifier, checksum, filename = OPENAL_NATIVES[version][sys.platform]
    gradle_home = Path(env.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
    name = f"lwjgl-openal-{version}-natives-{classifier}.jar"
    cache = gradle_home / "caches/modules-2/files-2.1/org.lwjgl/lwjgl-openal"
    native_jar = cache / version / checksum / name
    if not native_jar.is_file() and online:
        native_jar = profile / name
        url = f"https://libraries.minecraft.net/org/lwjgl/lwjgl-openal/{version}/{name}"
        with urllib.request.urlopen(url, timeout=30) as source:
            native_jar.write_bytes(source.read(8 * 1024 * 1024))
    if not native_jar.is_file() or hashlib.sha1(native_jar.read_bytes()).hexdigest() != checksum:
        return f"official LWJGL {version} {classifier} x64 OpenAL native archive missing or mismatched"
    native = profile / filename
    with zipfile.ZipFile(native_jar) as archive:
        native.write_bytes(archive.read(f"{classifier}/x64/org/lwjgl/openal/{filename}"))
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
    for name in ("verdict.txt", "production-jar.txt", "production-jars.txt", "kwin-place.log", "bug-ti-01.txt"):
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
        if any(message in log for message in ("Failed to initialize SDL", "Failed to initialize GLFW",
                                              "Failed to create window",
                                              "No available video device", "No suitable graphics device")):
            return "BLOCKED", "Minecraft could not initialize the configured graphical session"
        if (sys.platform == "win32" and "Using graphics backend" not in log
                and "No context is current or a function that is not available" in log
                and "renderpearl.backend.opengl.GlBackend.createDevice" in log):
            return "BLOCKED", "Windows renderer could not provide the OpenGL context required by Minecraft"
        if "No cached version" in log and "available for offline mode" in log:
            return "BLOCKED", "required Gradle dependency unavailable in the offline fixture cache"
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
    if not any(line.endswith(f"OpenAL initialized on device {device}")
               for line in log.splitlines() for device in NULL_DEVICES):
        return "BLOCKED", "game did not confirm the null-output sound device"
    if not any((evidence / "screenshots").rglob("*acceptance-complete*.png")):
        return "FAIL", "completion screenshot missing"
    return "PASS", "completed in-game assertions and captured framebuffer"


def graphical_blocker():
    if sys.platform not in OPENAL_NATIVES[OPENAL_VERSIONS[DEFAULT_TARGET]] or platform.machine().lower() not in ("x86_64", "amd64"):
        return "verified audio target requires Linux or Windows x64"
    if sys.platform == "linux":
        if not Path("/proc/self/stat").is_file():
            return "Linux process inspection and the machine-wide gate require /proc"
        if not (os.environ.get("DISPLAY") or os.environ.get("WAYLAND_DISPLAY")):
            return "graphical session or isolated display required"
    if sys.platform == "win32" and not windows.interactive_desktop():
        return "Windows graphical tests require an interactive desktop"
    return None


def input_blocker(case, online, adapters):
    """Unimplemented server adapters and inputs that an offline run cannot fetch are prerequisites, never failures."""
    adapter = case.get("server")
    if adapter:
        definition = adapters.get(adapter)
        if not definition:
            return f"unknown server adapter {adapter}"
        if definition.get("status") != "implemented":
            return f"server adapter {adapter} is {definition.get('status', 'undefined')}, not implemented"
    if case.get("requires_online") and not online:
        return case["requires_online"]
    for relative in case.get("offline_inputs", ()):
        if relative.startswith("tests/packaged/run/server-") and not (ROOT / relative).is_dir():
            return f"{relative} is missing: install the official server once (tests/packaged/settings.sh server)"
    if not online:
        for relative in case.get("offline_inputs", ()):
            path = ROOT / relative
            if not path.exists() or (path.is_dir() and not any(path.iterdir())):
                return f"{relative} is not cached; rerun with --online to fetch the pinned input"
    return None


def game_env(case, profile, output):
    env = os.environ.copy()
    for key in ("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS", "JAVA_OPTS", "GRADLE_OPTS",
                "ALSOFT_LOGFILE"):
        env.pop(key, None)
    env.update(UNIFIED_ACCEPTANCE_CASE=case["id"], UNIFIED_ACCEPTANCE_PROFILE=str(profile),
               UNIFIED_TEST_OUTPUT="none" if sys.platform == "win32" else output)
    env["UNIFIED_ACCEPTANCE_MC"] = case.get("minecraft", "26.3")
    # The runner holds this scenario's governor reservation: Gradle and mclaunch must not admit it again (AT4.1).
    env[governor.RESERVED_VARIABLE] = case["id"]
    env.update(case.get("env", {}))
    return env


def run_in_profile(case, evidence, profile, timeout, output, online, extra_env=None, phases=None):
    env = game_env(case, profile, output)
    env.update(extra_env or {})
    try:
        if problem := prepare_audio(profile, evidence, env, online):
            return "BLOCKED", problem
    except (OSError, zipfile.BadZipFile, KeyError) as error:
        return "BLOCKED", f"OpenAL preflight unavailable: {error}"
    data_version = DATA_VERSIONS[env["UNIFIED_ACCEPTANCE_MC"]]
    # AT4 Fast profile: lightweight view options unless the case needs its own (cases.json "fast_options").
    fast = None if RUN["fast_options"] is None else {**RUN["fast_options"], **case.get("fast_options", {})}
    (profile / "options.txt").write_text(at4.options_text(data_version, fast), encoding="utf-8")
    slot = windows.graphical_slot(timeout) if sys.platform == "win32" else nullcontext()
    with slot:
        return run_phases(case, evidence, profile, timeout, env, online, phases)


def chat_heads_reference(minecraft, profile, evidence):
    """CH2 uses only an exact Modrinth release inside the runner's disposable game directory."""
    pin = json.loads((HERE / "chat-heads.json").read_text(encoding="utf-8")).get(minecraft)
    if not pin:
        return f"no Chat Heads reference for {minecraft}"
    try:
        request = urllib.request.Request(pin["url"], headers={"User-Agent": "Unified-CH2-acceptance"})
        with urllib.request.urlopen(request, timeout=60) as source:
            data = source.read()
        if hashlib.sha512(data).hexdigest() != pin["sha512"]:
            return "Chat Heads SHA-512 mismatch"
        jar = profile / "mods" / pin["filename"]
        jar.parent.mkdir(exist_ok=True)
        jar.write_bytes(data)
        jar.chmod(0o444)
        (evidence / "chat-heads.json").write_text(json.dumps(pin, indent=2), encoding="utf-8")
    except OSError as error:
        return f"Chat Heads reference unavailable: {error}"
    return None


def run_game(case, evidence, timeout, output, online=False, adapters=None):
    fixture = case.get("fixture")
    if fixture and (problem := fixture_preflight(fixture_path(fixture), fixture)):
        return "BLOCKED", problem
    if problem := graphical_blocker() or input_blocker(case, online, adapters or {}):
        return "BLOCKED", problem
    if case.get("fixture"):
        return with_fixture(case, evidence, lambda directory: run_fixture_game(
            case, evidence, directory, timeout, output, online))
    profile_parent = ROOT / case["module"] / "build"
    profile_parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="run-gametest-acceptance-", dir=profile_parent) as temporary:
        if case.get("chat_heads_reference"):
            if not online:
                return "BLOCKED", "CH2 requires --online to fetch the pinned reference in the disposable profile"
            if problem := chat_heads_reference(case.get("minecraft", "26.3"), Path(temporary), evidence):
                return "BLOCKED", problem
        return run_in_profile(case, evidence, Path(temporary), timeout, output, online)


def run_fixture_game(case, evidence, directory, timeout, output, online):
    if case.get("fixture_role", "profile") == "profile":
        # Fabric's in-process dedicated server reads eula.txt from the game directory: the fixture is the profile.
        return run_in_profile(case, evidence, directory, timeout, output, online)
    profile_parent = ROOT / case["module"] / "build"
    profile_parent.mkdir(parents=True, exist_ok=True)
    try:
        with tempfile.TemporaryDirectory(prefix="run-gametest-acceptance-", dir=profile_parent) as temporary:
            return run_in_profile(case, evidence, Path(temporary), timeout, output, online,
                                  {"UNIFIED_ACCEPTANCE_SERVER_DIR": str(directory)})
    finally:
        logs = directory / "logs"
        for path in sorted(logs.glob("*.log")) if logs.is_dir() and not logs.is_symlink() else ():
            target = evidence / "server-logs" / path.name
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(path, target)


def run_server_spike(case, evidence, timeout, online=False, adapters=None):
    """R4-S0: a development spike's dedicated server alone in an authorized fixture (no client, no graphics)."""
    if problem := fixture_preflight(fixture_path(case["fixture"]), case["fixture"]):
        return "BLOCKED", problem
    if problem := input_blocker(case, online, adapters or {}):
        return "BLOCKED", problem

    def body(directory):
        try:
            completed = subprocess.run(
                [sys.executable, str(ROOT / case["script"]), case["platform"], "--dir", str(directory),
                 "--evidence", str(evidence), "--timeout", str(min(timeout, 900))],
                capture_output=True, text=True, timeout=timeout + 300)
        except subprocess.TimeoutExpired:
            return "FAIL", "spike driver timed out"
        finally:
            logs = directory / "logs"
            for path in sorted(logs.glob("*.log")) if logs.is_dir() and not logs.is_symlink() else ():
                target = evidence / "server-logs" / path.name
                target.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(path, target)
        (evidence / "driver.log").write_text(completed.stdout + completed.stderr, encoding="utf-8")
        lines = completed.stdout.strip().splitlines()
        detail = lines[-1] if lines else f"driver exit {completed.returncode}"
        return {0: "PASS", 3: "BLOCKED"}.get(completed.returncode, "FAIL"), detail

    return with_fixture(case, evidence, body)


def run_portability(case, evidence, timeout, output, online):
    """Carry only Unified config between independent packaged games. Never open an existing profile."""
    if problem := graphical_blocker():
        return "BLOCKED", problem
    unknown = {"future": {"value": 7}}
    foreign = {"future_feature": {"enabled": True, "settings": {"size": 3}}}
    sound = {"event_rules": {"minecraft:block.future_sound.hit": {"volume": 5, "muted": True, "future": 8}},
             "future_setting": "keep"}
    seeds = {
        "qol_unified": {"features": {**foreign, "sound_control": {"settings": sound}, "zoom": {"enabled": False}}},
        "unified_optimizations": {"features": {**foreign, "fast_ip_ping": {"enabled": False}}},
        "unified_settings": {"last_module": "qol_unified", "last_feature": "zoom"},
    }
    # The QoL file starts at its current schema (2 since ED2.1): migrating an older one keeps a backup, which is
    # AT2-CONFIG's subject, and a migration is no longer an unchanged file.
    schema = {"qol_unified": 2}
    data = {key: (json.dumps({"schemaVersion": schema.get(key, 1), **unknown, **values}) + "\n").encode()
            for key, values in seeds.items()}
    (ROOT / case["module"] / "build").mkdir(parents=True, exist_ok=True)
    deadline = time.monotonic() + timeout
    base, port = case["targets"]
    steps = [(base, "write"), (port, "read"), (port, "write"), (base, "read"), (port, "newer"), (base, "newer")]
    for index, (version, mode) in enumerate(steps, 1):
        phase = evidence / f"{index}-{version}-{mode}"
        phase.mkdir()
        if mode == "newer" and version == port:
            data = {key: json.dumps({**json.loads(raw), "schemaVersion": 99}).encode() for key, raw in data.items()}
        with tempfile.TemporaryDirectory(prefix="run-gametest-portability-", dir=ROOT / case["module"] / "build") as tmp:
            profile = Path(tmp)
            files = {key: profile / "config" / key / "config.json" for key in data}
            for key, path in files.items():
                path.parent.mkdir(parents=True)
                path.write_bytes(data[key])
                (phase / f"{key}-before.json").write_bytes(data[key])
            before = {key: path.stat().st_mtime_ns for key, path in files.items()}
            jar = freeze_client(evidence.parent, version)["path"]
            target = dict(case, minecraft=version,
                          gradle_args=[f"-Punified.mc={version}", f"-Punified.acceptance.clientJar={jar}"],
                          env={"UNIFIED_CONFIG_STEP": mode, "UNIFIED_CONFIG_PORT": port})
            status, detail = run_in_profile(target, phase, profile, deadline - time.monotonic(), output, online)
            if status != "PASS":
                return status, f"{phase.name}: {detail}"
            if not any(i["dist_match"] and i["file"].startswith(f"unified-client-{version}.")
                       for i in read_inputs(phase)):
                return "FAIL", f"{phase.name}: loaded JAR differs from verified distribution"
            enabled = index <= 2
            for key, path in files.items():
                raw = path.read_bytes()
                (phase / f"{key}-after.json").write_bytes(raw)
                if mode != "write" and (raw != data[key] or path.stat().st_mtime_ns != before[key]):
                    return "FAIL", f"{phase.name}: unexpected rewrite of {key}"
                if set(path.parent.iterdir()) != {path}:
                    return "FAIL", f"{phase.name}: unexpected backup or temporary file for {key}"
                expected = json.loads(data[key])
                if key == "unified_settings":
                    expected["last_feature"] = "food_hud" if enabled else "zoom"
                    if mode == "write":
                        # Documented Settings behaviour: a write stores the current opening behaviour when the key
                        # is missing (unified-settings-integration.md, file format); nothing else may change.
                        expected.setdefault("opening_behavior", "home")
                        # The page memory per module (same document, §31.2) follows the selection.
                        expected.setdefault("last_feature_by_module", {})["qol_unified"] = expected["last_feature"]
                else:
                    feature = "zoom" if key == "qol_unified" else "fast_ip_ping"
                    expected["features"][feature]["enabled"] = enabled
                if json.loads(raw) != expected:
                    return "FAIL", f"{phase.name}: {key} differs beyond the requested override"
                data[key] = raw
    return "PASS", "both packaged targets preserved unknown data, unchanged files and newer schemas"


def run_client_probe(case, evidence, timeout, output, online=False):
    """MV1: a development probe on an anchor Minecraft target and loader, as a packaged client (no world)."""
    if problem := graphical_blocker():
        return "BLOCKED", problem
    env = game_env(case, evidence, output)
    with tempfile.TemporaryDirectory(prefix="client-probe-", dir=evidence) as temporary:
        try:
            if problem := prepare_audio(Path(temporary), evidence, env, online):
                return "BLOCKED", problem
        except (OSError, zipfile.BadZipFile, KeyError) as error:
            return "BLOCKED", f"OpenAL preflight unavailable: {error}"
        command = [sys.executable, "-I", str(ROOT / case["script"]), case["target"], case["loader"],
                   "--evidence", str(evidence), "--timeout", str(min(timeout, 900)), "--kwin-output", output]
        if online:
            command.append("--online")
        log = evidence / "driver.log"
        code, timed_out, cleaned = launch(command, log, timeout + 2400, env, tracked=True)
        if not cleaned or timed_out:
            return "FAIL", "probe driver timed out" if timed_out else "probe process group did not stop"
    lines = log.read_text(encoding="utf-8", errors="replace").strip().splitlines()
    detail = lines[-1] if lines else f"driver exit {code}"
    detail = detail.split(" ", 1)[1] if detail.split(" ", 1)[0] in ("PASS", "FAIL", "BLOCKED") else detail
    return {0: "PASS", 3: "BLOCKED"}.get(code, "FAIL"), detail


def fixture_preflight(directory, label):
    """BLOCKED unless the PO placed exactly one eula=true in a real (non-symlink) fixture directory."""
    file = directory / "eula.txt"
    if directory.is_symlink() or (directory.exists() and directory.resolve() != directory):
        return f"symlinks in the isolated EULA fixture {label} are unsupported"
    if not directory.is_dir():
        return f"missing PO-authorized fixture {label} ({directory})"
    if file.is_symlink() or file.resolve() != file:
        return f"symlinks in the isolated EULA fixture {label} are unsupported"
    try:
        values = [line.strip().partition("=")[2].strip()
                  for line in file.read_text(encoding="utf-8").splitlines()
                  if re.match(r"^eula\s*=", line.strip())]
    except (OSError, UnicodeError):
        values = []
    if values != ["true"]:
        return f"missing PO-accepted eula.txt in the isolated fixture {label}"
    return None


def remove_entries(directory, keep):
    """Removes the fixture's top-level entries a run created; eula.txt and pre-existing entries stay."""
    for entry in directory.iterdir():
        if entry.name in keep or entry.name == "eula.txt":
            continue
        if entry.is_dir() and not entry.is_symlink():
            shutil.rmtree(entry)
        else:
            entry.unlink()


def with_fixture(case, evidence, body):
    """Runs body(directory) inside an authorized fixture: locked, recovered, cleaned and EULA-integrity checked."""
    fixture_id = case["fixture"]
    directory = fixture_path(fixture_id)
    if problem := fixture_preflight(directory, fixture_id):
        return "BLOCKED", problem
    if sys.platform != "linux":
        return "BLOCKED", "AT3 dedicated fixtures are validated on Linux runners only"
    import fcntl
    FIXTURE_STATE.mkdir(parents=True, exist_ok=True)
    state = FIXTURE_STATE / f"{fixture_id}.json"
    with (FIXTURE_STATE / f"{fixture_id}.lock").open("w") as lock:
        try:
            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError:
            return "BLOCKED", f"fixture {fixture_id} is in use by another acceptance run"
        if state.is_file():
            # An interrupted run: remove only what it created, never eula.txt or what was there before it.
            remove_entries(directory, set(json.loads(state.read_text(encoding="utf-8"))["preexisting"]))
            state.unlink()
        preexisting = sorted(entry.name for entry in directory.iterdir())
        eula = hashlib.sha256((directory / "eula.txt").read_bytes()).hexdigest()
        state.write_text(json.dumps({"case": case["id"], "preexisting": preexisting}), encoding="utf-8")
        (evidence / "fixture.json").write_text(json.dumps(
            {"fixture": fixture_id, "path": str(directory), "eula_sha256": eula, "preexisting": preexisting},
            indent=2) + "\n", encoding="utf-8")
        try:
            status, detail = body(directory)
        finally:
            remove_entries(directory, set(preexisting))
            state.unlink(missing_ok=True)
        after = (directory / "eula.txt").read_bytes() if (directory / "eula.txt").is_file() else b""
        if hashlib.sha256(after).hexdigest() != eula:
            return "FAIL", f"eula.txt in fixture {fixture_id} changed during the run"
        return status, detail


def run_lan(case, evidence, timeout, output, online=False, adapters=None, server_dir=None):
    """Two Unified Client processes. The dedicated variant also owns the server fixture for both roles."""
    if case.get("fixture") and server_dir is None:
        fixture = case["fixture"]
        if problem := fixture_preflight(fixture_path(fixture), fixture):
            return "BLOCKED", problem
        return with_fixture(case, evidence, lambda directory: run_lan(
            case, evidence, timeout, output, online, adapters, directory))
    if problem := graphical_blocker() or input_blocker(case, online, adapters or {}):
        return "BLOCKED", problem
    if sys.platform == "win32":
        return "BLOCKED", "the Windows runner serializes graphical games; LAN needs two at once"
    import threading
    profile_parent = ROOT / case["module"] / "build"
    profile_parent.mkdir(parents=True, exist_ok=True)
    outcomes = {}
    # SA4.1: each role thread watches its own launch (game PIDs for the focus check, resource interruption) and its
    # findings join the case's; thread-local stats would otherwise leave a two-client case without focus evidence.
    case_stats = getattr(CURRENT, "stats", None)
    merge_lock = threading.Lock()
    with tempfile.TemporaryDirectory(prefix="run-acceptance-lan-", dir=profile_parent) as shared:
        case_id = getattr(CURRENT, "case_id", None)

        def role(name, task):
            CURRENT.stats = {} if case_stats is not None else None
            CURRENT.case_id = case_id
            try:
                run_role(name, task)
            finally:
                if case_stats is not None:
                    with merge_lock:
                        case_stats.setdefault("pids", set()).update(CURRENT.stats.get("pids", ()))
                        case_stats["peak_rss"] = case_stats.get("peak_rss", 0) + CURRENT.stats.get("peak_rss", 0)
                        case_stats["cpu_seconds"] = (case_stats.get("cpu_seconds", 0.0)
                                                     + CURRENT.stats.get("cpu_seconds", 0.0))
                        case_stats["wall"] = max(case_stats.get("wall", 0.0), CURRENT.stats.get("wall", 0.0))
                        if CURRENT.stats.get("interrupted"):
                            case_stats["interrupted"] = CURRENT.stats["interrupted"]

        def run_role(name, task):
            phase = evidence / name
            phase.mkdir()
            with tempfile.TemporaryDirectory(prefix=f"run-gametest-acceptance-{name}-", dir=profile_parent) as tmp:
                try:
                    env = {"UNIFIED_ACCEPTANCE_SHARED": shared}
                    if server_dir is not None:
                        env["UNIFIED_ACCEPTANCE_SERVER_DIR"] = str(server_dir)
                    outcomes[name] = run_in_profile(case, phase, Path(tmp), timeout, output, online, env, [task])
                except (OSError, subprocess.SubprocessError) as error:
                    outcomes[name] = ("FAIL", str(error))
                if outcomes[name][0] != "PASS":
                    Path(shared, "failed").touch()
        threads = [threading.Thread(target=role, args=(name, task)) for name, task in case["roles"].items()]
        for index, thread in enumerate(threads):
            if index:
                time.sleep(5)  # the host publishes first; the guest waits for its port file either way
            thread.start()
        for thread in threads:
            thread.join()
    for status in ("FAIL", "BLOCKED"):
        for name in case["roles"]:
            if outcomes.get(name, ("FAIL", "no result"))[0] == status:
                return status, f"{name}: {outcomes[name][1]}"
    return "PASS", "host and guest completed their in-game assertions"


def run_phases(case, evidence, profile, timeout, env, online, phases=None):
    phases = phases or case.get("tasks") or [case["task"]]
    deadline = time.monotonic() + timeout
    for index, task in enumerate(phases, 1):
        if case.get("chat_heads_reference") and task == ":client:fabric:runGameTestChatheadsrestore":
            # CH2: the previous client has exited. Keep the profile and its saved preference for a clean restart.
            pin = json.loads((evidence / "chat-heads.json").read_text(encoding="utf-8"))
            (profile / "mods" / pin["filename"]).rename(profile / pin["filename"])
        phase = evidence if len(phases) == 1 else evidence / f"phase-{index}"
        phase.mkdir(exist_ok=True)
        remaining = deadline - time.monotonic()
        if remaining <= 0:
            return "FAIL", f"{task}: case timed out before launch"
        spec = RUN["specs"].get((capture_key(case, task, env), task))
        stats = getattr(CURRENT, "stats", None)
        if stats is not None:
            stats.setdefault("launchers", []).append("direct" if spec else "gradle")
        track("preparing", f"{index}/{len(phases)}" if len(phases) > 1 else None)
        try:
            if spec:
                code, timed_out, cleaned = direct_launch(case, task, spec, profile, phase / "launch.log", remaining,
                                                         env)
            else:
                code, timed_out, cleaned = launch(launch_command(case, task, online), phase / "launch.log",
                                                  remaining, env, tracked=True)
        finally:
            track("validation")
            copy_evidence(profile, phase)
        stats = getattr(CURRENT, "stats", None)
        if RUN["abort"].is_set():
            return "FAIL", "run interrupted"
        if stats is not None and stats.get("interrupted"):
            return "RESOURCE_INTERRUPTED", f"resource-interrupted: {stats['interrupted']}; owned processes stopped"
        status, detail = resolve_game_result(case, code, timed_out, cleaned, phase)
        if rebuilt := rebuilt_tasks(phase / "launch.log"):
            # Serialized by the build lock, so never concurrent; but the prepare build should have made it up to date.
            (phase / "rebuilt-tasks.txt").write_text("\n".join(rebuilt) + "\n", encoding="utf-8")
            print(f"{case['id']}: the launch rebuilt {len(rebuilt)} task(s) under the build lock: "
                  f"{', '.join(rebuilt[:4])}", flush=True)
        if status != "PASS":
            return status, detail if len(phases) == 1 else f"{task}: {detail}"
        target = case.get("minecraft", DEFAULT_TARGET)
        if target != DEFAULT_TARGET and case.get("client_mod", True) and not any(
                item["dist_match"] and artifact_target(item["file"]) == target
                for item in read_inputs(phase)):
            return "FAIL", f"{task}: {target} production archive missing or different from build/{target}/dist"
        if mismatched := frozen_mismatches(read_inputs(phase)):
            return "FAIL", f"{task}: loaded bytes differ from this run's frozen copy: {', '.join(mismatched)}"
        if index < len(phases):
            # Retain saved settings/worlds for the restart, but require fresh verdict and screenshots.
            (profile / "verdict.txt").unlink()
            shutil.rmtree(profile / "screenshots")
    return "PASS", detail if len(phases) == 1 else f"{len(phases)} launch phases passed"


def launch_command(case, task, online):
    """A launch: the shared build lock serializes the Gradle work of concurrent launches until each game starts."""
    network = () if online else ("--offline",)
    at4_args = at4_arguments(case)
    return gradle_command("--no-daemon", "--no-configuration-cache", *network, "--console=plain",
                          *case.get("gradle_args", ()), *at4_args, f"-Punified.acceptance.buildLock={BUILD_LOCK}",
                          task)


def rebuilt_tasks(log):
    """Tasks a launch executed that write shared build outputs (it held the build lock; recorded as evidence)."""
    pattern = re.compile(r"^> Task (\S+:(?:compile\w*Java|adapt\w+|stage\w+Adapters|jar|processResources))$")
    try:
        lines = log.read_text(encoding="utf-8", errors="replace").splitlines()
    except OSError:
        return []
    return [match.group(1) for line in lines if (match := pattern.match(line.strip()))]


def artifact_target(name):
    """The Minecraft target of a distributed JAR: its version is <minecraft>.<revision>[-prerelease] (versioning.md)."""
    match = re.search(r"-(\d+(?:\.\d+)+)\.\d+(?:-|\.jar$)", name)
    return match.group(1) if match else None


def excluded(case):
    """Why a case cannot exist on its target, from its own "not_applicable" record, or None. The reason names the case
    that makes the same checks there."""
    record = case.get("not_applicable", {})
    return record.get("reason") if case.get("minecraft", "26.3") in record.get("minecraft", ()) else None


def port_case(case, target):
    """A 26.3 case run on another target: its target property and that target's fixture, server adapter and inputs."""
    ported = dict(case, minecraft=target, gradle_args=[*case.get("gradle_args", []), f"-Punified.mc={target}"])
    for key in ("fixture", "server"):
        if case.get(key):
            ported[key] = case[key].replace("26.3-273", f"{target}-{PAPER_PORTS.get(target)}").replace("26.3", target)
    if case.get("offline_inputs"):
        ported["offline_inputs"] = [
            path.replace("/build/fabric-server/26.3-0.20.1/", f"/build/{target}/fabric-server/{target}-0.20.1/")
            .replace("run/server-neoforge/", f"run/server-neoforge-{target}/")
            .replace("run/server-forge/", f"run/server-forge-{target}/")
            .replace("/build/paper", f"/build/{target}/paper").replace("26.3-273", f"{target}-{PAPER_PORTS.get(target)}")
            for path in case["offline_inputs"]
        ]
    return ported


def gradle_command(*args):
    if sys.platform == "win32":
        return [os.environ.get("COMSPEC", "cmd.exe"), "/d", "/c", "gradlew.bat", *args]
    return [str(ROOT / "gradlew"), *args]


def lowered(command):
    """Build work the runner starts outside a launch (prepare and capture builds) also yields to the PO (AT4.1)."""
    return ["nice", "-n", "10", *command] if sys.platform != "win32" and shutil.which("nice") else command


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


def fixture_status(fixture_id):
    problem = fixture_preflight(fixture_path(fixture_id), fixture_id)
    return {"path": str(fixture_path(fixture_id)), "status": "BLOCKED" if problem else "AUTHORIZED",
            "detail": problem or "eula.txt with one eula=true entry, placed by the PO"}


def distribution(minecraft):
    """The verified distribution directory of a Fabric client target."""
    return ROOT / ("dist" if minecraft == DEFAULT_TARGET else f"build/{minecraft}/dist")


def verified_inputs(directory, minecraft, online, source, client_only=False):
    """Build and pin the selected distribution before any launch preparation."""
    command = gradle_command("--no-configuration-cache", *([] if online else ["--offline"]),
                             f"-Punified.mc={minecraft}", "collectJars", "verifyDist")
    log = directory / f"distribution-{minecraft}.log"
    build = {"command": command, "log": log.name, "verified": False}
    source.setdefault("builds", {})[minecraft] = build
    with log.open("wb") as output:
        result = subprocess.run(lowered(command), cwd=ROOT, stdout=output, stderr=subprocess.STDOUT, timeout=1800)
    build["exit"] = result.returncode
    if result.returncode:
        raise RuntimeError(f"distribution build failed, see {log}")
    root = distribution(minecraft)
    hashes = {p.relative_to(root).as_posix(): hashlib.sha256(p.read_bytes()).hexdigest()
              for p in root.rglob("*.jar")}
    build["sha256"] = hashes
    if client_only:
        freeze_client(directory, minecraft)
        args = []
    else:
        args = freeze_artifacts(directory, minecraft)
        if not any(arg.startswith("-Punified.acceptance.serverJar=") for arg in args):
            raise RuntimeError(f"missing verified server for {minecraft}")
        if (minecraft == DEFAULT_TARGET or minecraft in PAPER_PORTS) and not any(arg.startswith("-Punified.acceptance.paperJar=") for arg in args):
            raise RuntimeError(f"missing verified Paper artifact for {minecraft}")
    for key, entry in FROZEN.items():
        if key != minecraft and not key.startswith(minecraft + ":"):
            continue
        path = ("" if key == minecraft else "server/") + entry["file"]
        if hashes.get(path) != entry["sha256"] or hashlib.sha256(Path(entry["path"]).read_bytes()).hexdigest() != hashes[path]:
            raise RuntimeError(f"frozen distribution mismatch: {path}")
    build["verified"] = True
    return args


def freeze_client(directory, minecraft):
    """Copies the target's verified client JAR into this run, read-only, once; games load only that copy."""
    if minecraft in FROZEN:
        return FROZEN[minecraft]
    # MV-Legacy: an obfuscated target has one client JAR per loader; these cases run on Fabric.
    loader = "-fabric" if minecraft.startswith("1.") else ""
    jars = sorted(distribution(minecraft).glob(f"unified-client-{minecraft}.*{loader}.jar"))
    if len(jars) != 1:
        raise FileNotFoundError(f"expected one verified unified-client-{minecraft} JAR in {distribution(minecraft)}; "
                                f"build and verify it first (collectJars)")
    target = directory / "artifacts" / minecraft / jars[0].name
    target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(jars[0], target)
    target.chmod(0o444)
    FROZEN[minecraft] = {"file": jars[0].name, "path": str(target),
                         "sha256": hashlib.sha256(target.read_bytes()).hexdigest()}
    return FROZEN[minecraft]


# MV2.2: games of every runtime case load read-only per-run copies, never build outputs (PO decision 2026-12-12).
# role: (folder inside the distribution, file pattern, Gradle property the build reads)
ARTIFACTS = {
    "client": ("", "unified-client-{mc}.*.jar", "unified.acceptance.clientJar"),
    "server-fabric": ("server", "unified-server-{mc}.*-fabric.jar", "unified.acceptance.serverJar"),
    "server-paper": ("server", "unified-server-{mc}.*-paper.jar", "unified.acceptance.paperJar"),
}


# R4-S1: the universal Unified Server JAR serves both companion roles (Fabric and Paper) with one frozen copy, so
# every companion case on a target loads the same physical bytes. "fallback" selects the loader-specific JARs.
UNIVERSAL_SERVER = ("server", "unified-server-{mc}.*.jar")
SERVER_ARTIFACT = {"mode": "universal"}


def freeze_artifacts(directory, minecraft):
    """Freezes every production JAR the target's distribution holds; returns the Gradle arguments that select them."""
    args = [f"-P{ARTIFACTS['client'][2]}={freeze_client(directory, minecraft)['path']}"]
    for role in ("server-fabric", "server-paper"):
        folder, pattern, prop = ARTIFACTS[role]
        # MV-Legacy: no universal JAR exists for an obfuscated target; its only JARs are the loader-specific ones.
        mode = "fallback" if minecraft.startswith("1.") else SERVER_ARTIFACT["mode"]
        if mode == "universal":
            folder, pattern = UNIVERSAL_SERVER
        jars = sorted(j for j in (distribution(minecraft) / folder).glob(pattern.format(mc=minecraft))
                      if role == "client" or mode == "fallback"
                      or not re.search(r"-(fabric|paper|neoforge|forge)\.jar$", j.name))
        if not jars:
            continue  # e.g. no Paper companion for 26.4: its cases are never selected
        if len(jars) != 1:
            raise FileNotFoundError(f"expected one verified {pattern.format(mc=minecraft)} in "
                                    f"{distribution(minecraft) / folder}; rebuild it (collectJars)")
        key = f"{minecraft}:{jars[0].name}"
        if key not in FROZEN:
            target = directory / "artifacts" / minecraft / jars[0].name
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(jars[0], target)
            target.chmod(0o444)
            FROZEN[key] = {"file": jars[0].name, "path": str(target),
                           "sha256": hashlib.sha256(target.read_bytes()).hexdigest()}
        args.append(f"-P{prop}={FROZEN[key]['path']}")
    return args


def frozen_mismatches(inputs):
    """Inputs that are one of this run's frozen JARs by name but were not loaded with its bytes."""
    frozen = {entry["file"] for entry in FROZEN.values()}
    return [item["file"] for item in inputs if item["file"] in frozen and not item["dist_match"]]


def read_inputs(evidence):
    probe = evidence / "artifact.json"
    if probe.is_file():
        artifact = json.loads(probe.read_text(encoding="utf-8"))
        return [{"sha256": artifact["sha256"], "role": "client-probe", "file": artifact["jar"], "dist_match": None}]
    inputs = []
    for path in sorted(evidence.rglob("production-jars.txt")):
        for line in path.read_text(encoding="utf-8").splitlines():
            parts = line.split("  ")
            if len(parts) == 3:
                inputs.append({"sha256": parts[0], "role": parts[1], "file": parts[2]})
    for path in sorted(evidence.rglob("production-jar.txt")):
        for line in path.read_text(encoding="utf-8").splitlines():
            digest, _, name = line.partition("  ")
            inputs.append({"sha256": digest, "role": "fabric-mod", "file": name})
    frozen = {entry["file"]: entry["sha256"] for entry in FROZEN.values()}
    for item in inputs:
        if item["file"] in frozen:
            # The run's frozen copy is the reference: the bytes verified when the run started.
            item["dist_match"] = frozen[item["file"]] == item["sha256"]
            continue
        target = artifact_target(item["file"])
        root = distribution(target if target in DATA_VERSIONS else DEFAULT_TARGET)
        dist = next(iter(sorted(root.rglob(item["file"]))), None)
        item["dist_match"] = (hashlib.sha256(dist.read_bytes()).hexdigest() == item["sha256"]) if dist else None
    return inputs


def timeout_probe(evidence):
    if sys.platform not in ("linux", "win32"):
        return "BLOCKED", "process supervisor unavailable on this platform"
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


def write_reports(directory, results, fixtures=None, source=None, profile=None, run=None):
    networks = {network: {status: sum(r["status"] == status and r.get("network", "client") == network
                                       for r in results) for status in STATUSES}
                for network in NETWORKS if any(r.get("network", "client") == network for r in results)}
    (directory / "results.json").write_text(json.dumps(
        {"schema": 2, "source": source or {}, "profile": profile, "fixtures": fixtures or {}, "networks": networks,
         "run": run or {}, "results": results}, indent=2, default=str) + "\n",
        encoding="utf-8")
    suite = ET.Element("testsuite", name="Unified acceptance", tests=str(len(results)),
                       failures=str(sum(r["status"] == "FAIL" for r in results)),
                       skipped=str(sum(r["status"] not in ("PASS", "FAIL") for r in results)))
    for result in results:
        case = ET.SubElement(suite, "testcase", classname=f"unified.acceptance.{result.get('network', 'client')}",
                             name=result["id"],
                             time=str(result.get("seconds", 0)))
        if result["status"] == "FAIL":
            ET.SubElement(case, "failure", message=result["detail"])
        elif result["status"] != "PASS":
            ET.SubElement(case, "skipped", type=result["status"], message=result["detail"])
        ET.SubElement(case, "system-out").text = "\n".join([result["status"], *result.get("evidence", [])])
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


SOFTWARE_RENDERERS = ("llvmpipe", "softpipe", "swrast", "lavapipe", "microsoft basic render", "swiftshader")
# Q-R4S1-3 [Approved 2026-12-14]: the release profile also runs the universal server checks (r4-s1).
PROFILES = {"acceptance": ("at2", "at3"), "release": ("at2", "at3", "r4-s1"), "fast": ()}
# AT4.1 resource verdicts (PO, 2026-12-14): WAITING_RESOURCES is the live state while a case awaits admission (printed,
# never a final verdict); BLOCKED_RESOURCES: the admission deadline expired before the case started;
# RESOURCE_INTERRUPTED: the case started and its owned processes were stopped under critical pressure. None is a PASS
# or a product FAIL, none is rerun automatically, and the run exits non-zero. The functional timeout starts only after
# admission.
STATUSES = ("PASS", "FAIL", "BLOCKED", "NOT_APPLICABLE", "BLOCKED_RESOURCES", "RESOURCE_INTERRUPTED")


def read_renderers(evidence):
    """Graphics devices Minecraft reported in this case's launch logs; software rasterizers are flagged."""
    devices = []
    for log in sorted(evidence.rglob("launch.log")):
        for line in log.read_text(encoding="utf-8", errors="replace").splitlines():
            marker = "Using graphics device: "
            if marker in line:
                device = line.split(marker, 1)[1].strip()
                devices.append({"device": device,
                                "software": any(name in device.lower() for name in SOFTWARE_RENDERERS)})
    return devices


def source_state():
    """Commit and working-tree state for traceability; None values when git is unavailable."""
    def git(*args):
        try:
            return subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True, check=True).stdout.strip()
        except (OSError, subprocess.CalledProcessError):
            return None
    status = git("status", "--porcelain", "--untracked-files=no")
    return {"commit": git("rev-parse", "HEAD"), "dirty": None if status is None else bool(status)}


def main():
    manifest = json.loads((HERE / "cases.json").read_text(encoding="utf-8"))
    cases = manifest["cases"]
    adapters = manifest.get("server_adapters", {})
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cases", nargs="*", metavar="CASE")
    parser.add_argument("--suite", choices=("at1", "at2", "at3", "at3-ci", "ci", "r4-s0", "r4-s1", "mv1", "sa1", "sa2", "ch2", "rv3"), help="select a manifest suite")
    parser.add_argument("--minecraft", choices=tuple(DATA_VERSIONS), help="Fabric client acceptance target")
    parser.add_argument("--profile", choices=tuple(PROFILES),
                        help="validation profile: fast (AT4: feature scenarios and regressions, optimized and "
                             "baseline environments; not release qualification), acceptance (every AT2 and AT3 "
                             "case) or release (also needs a clean commit)")
    parser.add_argument("--feature", action="append", default=[],
                        help="Fast profile: a feature from cases.json fast.features (repeatable)")
    parser.add_argument("--changed", action="store_true",
                        help="Fast profile: select the features whose paths the current changes touch")
    parser.add_argument("--visible", action="store_true",
                        help="debugging only: let test windows take focus normally (no background isolation)")
    parser.add_argument("--launch", choices=("auto", "direct", "gradle"), default="auto",
                        help="AT4.1: start captured game launches without a Gradle process per launch (direct; the "
                             "default for --profile fast on Linux) or through Gradle (the default otherwise)")
    parser.add_argument("--online", action="store_true", help="allow dependency resolution and native bootstrap")
    parser.add_argument("--server-artifact", choices=("universal", "fallback"), default="universal",
                        help="companion cases load the universal Unified Server JAR (default) or the loader-specific "
                             "fallback JARs (R4-S1)")
    parser.add_argument("--timeout", type=int, default=1800, help="whole Gradle invocation limit, in seconds")
    parser.add_argument("--window-output", default=os.environ.get("UNIFIED_TEST_OUTPUT", "HDMI-A-1"))
    parser.add_argument("--jobs", type=int, default=None,
                        help="lower the concurrent scenario limit (default: the resource governor decides; "
                             "never above its policy or admission)")
    parser.add_argument("--verify-probes", action="store_true",
                        help="exit zero on expected probe outcomes without changing case verdicts")
    parser.add_argument("--progress", choices=("auto", "live", "lines", "off"), default="auto",
                        help="AT4.2 progress output: live (a status block redrawn on an interactive terminal), lines "
                             "(a summary line every --progress-interval seconds: logs and CI) or off; auto picks "
                             "live on a terminal and lines otherwise. status.json is written in every mode")
    parser.add_argument("--progress-interval", type=float, default=60.0,
                        help="seconds between progress lines in lines mode (default 60)")
    parser.add_argument("--plan", nargs="?", const="text", choices=("text", "json"),
                        help="print the resolved execution plan and its estimate, then exit without building or "
                             "launching anything")
    args = parser.parse_args()
    by_id = {case["id"]: case for case in cases}
    if args.timeout <= 0 or any(case not in by_id for case in args.cases):
        parser.error("provide a positive timeout and IDs listed in cases.json")
    if sum(map(bool, (args.cases, args.suite, args.profile))) > 1:
        parser.error("select cases, a suite or a profile")
    if (args.feature or args.changed) and args.profile != "fast":
        parser.error("--feature and --changed select Fast profile cases")
    if args.profile and args.verify_probes:
        parser.error("probes are verified by case ID, not inside a profile")
    source = source_state()
    if args.profile == "release" and source["dirty"] is not False:
        parser.error("the release profile needs a committed, clean working tree for traceability")
    SERVER_ARTIFACT["mode"] = args.server_artifact
    suites = PROFILES[args.profile] if args.profile else (args.suite or "at1",)
    selected = ([by_id[case] for case in dict.fromkeys(args.cases)] if args.cases else
                [case for case in cases if set(suites) & set(case["suites"])])
    fast_features = []
    if args.profile == "fast":
        try:
            fast_features, ids = at4.fast_selection(manifest, args.feature,
                                                    at4.changed_files() if args.changed else None)
        except ValueError as error:
            parser.error(str(error))
        fast = manifest["fast"]
        selected = []
        for case_id in ids:
            case = by_id[case_id]
            if case_id not in fast.get("baseline_only", ()):
                selected.append(dict(case, id=f"{case_id}+optimized", environment="optimized"))
            if case_id in fast.get("baseline", ()) or case_id in fast.get("baseline_only", ()):
                selected.append(dict(case, environment="baseline"))
        RUN["fast_options"] = dict(fast.get("options", {}))
    if args.minecraft == "26.3" and any(c["kind"] in ("portability", "client-probe") for c in selected):
        parser.error("multi-version cases select their own targets")
    if args.minecraft not in (None, DEFAULT_TARGET):
        # MV2.2: client, integrated, LAN and Fabric dedicated cases, and one Paper case where Paper has a stable build.
        if args.profile not in (None, "fast") or args.suite not in (None, "at1", "at2", "at3", "rv3"):
            parser.error(f"{args.minecraft} runs the at1, at2, at3 and rv3 suites or listed cases")
        if not args.cases and not args.profile and args.suite in (None, "at1"):
            selected = [c for c in selected if "at2" in c["suites"]]
        # Any other case served by a Paper (AT3-PAPER*, SA32-PAPER, ...), NeoForge or Forge process is outside a port.
        def default_only(c):
            if c["id"] == "AT3-PAPER-TCP" and args.minecraft in PAPER_PORTS or c["id"] == "AT3-NEOFORGE-TCP" \
                    or c["id"] == "AT3-FORGE-TCP" and args.minecraft != "1.21.2":  # Forge has no release for it
                return False
            return c["id"].startswith("AT3-PAPER") or str(c.get("server", "")).startswith(("paper-", "neoforge-", "forge-"))
        selected = [c for c in selected if args.cases or not default_only(c)]
        if any(c["kind"] not in ("game", "lan") or default_only(c) for c in selected):
            parser.error(f"case outside the {args.minecraft} port (NeoForge and Forge servers run AT3-NEOFORGE-TCP and AT3-FORGE-TCP, Paper AT3-PAPER-TCP on {', '.join(PAPER_PORTS)}; multi-version cases select "
                         "their own targets)")
        source["minecraft"] = args.minecraft
        selected = [port_case(c, args.minecraft) for c in selected]
    games = any(c["kind"] in ("game", "lan") for c in selected)
    portability = any(c["kind"] == "portability" for c in selected)
    minecraft = args.minecraft or "26.3"
    try:
        jobs, reason = concurrency_limit(args.jobs)
    except ValueError as error:
        parser.error(str(error))
    direct = args.launch == "direct" or (args.launch == "auto" and args.profile == "fast")
    plan = execution_plan(selected, args, suites, fast_features, jobs, reason, direct and sys.platform == "linux",
                          games, portability, manifest)
    if args.plan:
        preview = progress.Tracker(None, plan, history=progress.History(), source=source, profile=args.profile)
        if args.plan == "json":
            print(json.dumps({"plan": plan, "estimates": preview.estimates(),
                              "eta": preview.eta(time.monotonic(), {})}, indent=1, default=str))
        else:
            for line in progress.plan_text(plan, preview.estimates()):
                print(line)
            print("  " + progress.eta_text(preview.eta(time.monotonic(), {})))
        return 0
    parent = ROOT / "build/acceptance"
    parent.mkdir(parents=True, exist_ok=True)
    directory = Path(tempfile.mkdtemp(prefix="run-", dir=parent))
    print(f"Evidence directory: {directory}", flush=True)
    source["artifacts"] = FROZEN  # filled as targets are frozen; written with every report
    RUN["ceiling"] = governor.host_policy()["ceiling"]
    tracker = start_progress(directory, plan, source, args)
    try:
        with tracker.phase("distribution"):
            if games:
                frozen_args = verified_inputs(directory, minecraft, args.online, source)
            if portability:
                for version in sorted({t for c in selected for t in c.get("targets", ())}):
                    if version not in FROZEN:
                        verified_inputs(directory, version, args.online, source, client_only=True)
    except (OSError, RuntimeError, subprocess.SubprocessError) as error:
        write_reports(directory, [{"id": "distribution", "status": "FAIL", "detail": str(error)}],
                      source=source, profile=args.profile)
        finish_progress("failed", 2, f"distribution failed: {error}")
        parser.error(str(error))
    if games:
        for entry in FROZEN.values():
            print(f"Frozen {entry['file']} {entry['sha256']}", flush=True)
        selected = [dict(c, gradle_args=[*c.get("gradle_args", []), *frozen_args])
                    if c["kind"] in ("game", "lan") else c for c in selected]
    RUN["visible"] = args.visible
    at4_blocked = {}
    mods_phase = any(c.get("environment") == "optimized" or c.get("compat_mods") for c in selected)
    if mods_phase:
        tracker.begin_phase("test-mods")
    if any(c.get("environment") == "optimized" for c in selected):
        mods, problem = at4.optimization_mods(args.minecraft or "26.3", args.online)
        if problem:
            at4_blocked["optimized"] = f"optimization mods unavailable: {problem}"
        else:
            RUN["extra_mods"]["optimized"] = mods
            print(f"Optimization mods ({args.minecraft or '26.3'}): " + ", ".join(m.name for m in mods), flush=True)
    inapplicable = {}
    for group in dict.fromkeys(g for c in selected for g in c.get("compat_mods", ())):
        if reason := at4.not_applicable(group, args.minecraft or "26.3"):
            inapplicable[group] = reason
            continue
        mods, problem = at4.compatibility_mods(group, args.minecraft or "26.3", args.online)
        if problem:
            at4_blocked["compat:" + group] = f"compatibility mods unavailable: {problem}"
        else:
            RUN["extra_mods"]["compat:" + group] = mods
            print(f"Compatibility mods {group} ({args.minecraft or '26.3'}): " + ", ".join(m.name for m in mods),
                  flush=True)
    if mods_phase:
        tracker.end_phase()
    graphical = [c for c in selected if at4.instances(c).get("client")]
    if graphical and not args.visible and at4.FocusGuard.needed():
        tracker.begin_phase("focus-guard")
        if problem := at4.FocusGuard.problem():
            at4_blocked["graphical"] = f"background focus isolation cannot be verified: {problem} (--visible to debug)"
        else:
            RUN["guard"] = at4.FocusGuard(directory)
            try:
                RUN["guard"].start()
                # Every exit path unloads it (a failed prepare build exits early): a KWin script left loaded by a
                # finished runner kept printing and silenced the guards loaded after it (SA3.2, 2026-12-17).
                atexit.register(RUN["guard"].stop)
                print("Background execution: test windows are not focusable; focus guard active", flush=True)
            except at4.MonitorUnavailable as error:
                RUN["guard"] = None
                at4_blocked["graphical"] = (f"focus monitor unavailable: {error}; graphical cases are not admitted "
                                            "(--visible to debug)")
            except (OSError, subprocess.CalledProcessError) as error:
                RUN["guard"] = None
                at4_blocked["graphical"] = f"focus guard could not start ({error}); --visible to debug"
        tracker.end_phase()
    elif args.visible:
        print("Visible debugging mode: test windows may take focus", flush=True)
    print(f"Source: {source['commit']} ({'dirty' if source['dirty'] else 'clean'})"
          + (f", profile {args.profile}" if args.profile else ""), flush=True)
    results = []
    fixtures = {fixture: fixture_status(fixture) for fixture in sorted(manifest.get("fixtures", {}))
                if any(case.get("fixture") == fixture for case in selected)}
    for fixture, state in fixtures.items():
        print(f"Fixture {fixture}: {state['status']} - {state['detail']}", flush=True)
    BUILD_LOCK.parent.mkdir(parents=True, exist_ok=True)
    if needs_prepare_build(selected, jobs):
        with tracker.phase("prepare-build"):
            problem = prepare_builds(selected, args.online)
        if problem:
            # SC9.3.1: a broken build is reported, never hidden behind a sequential fallback.
            print(f"Prepare build failed, no scenario started: {problem}", flush=True)
            finish_progress("failed", 1, f"prepare build failed: {problem}")
            sys.exit(1)
    if direct and sys.platform == "linux":
        captured_at = time.monotonic()
        with tracker.phase("capture-build"):
            RUN["specs"], RUN["launch_builds"], notes = capture_launches(selected, args.online)
        for note in notes:
            print(f"Launch capture: {note}", flush=True)
        print(f"Launch: direct for {len(RUN['specs'])} captured launch task(s), {RUN['launch_builds']} capture "
              f"build(s) in {time.monotonic() - captured_at:.1f} s", flush=True)
    else:
        print("Launch: through Gradle (one Gradle process per game launch)", flush=True)
    print(f"Concurrency: up to {jobs} ({reason})", flush=True)
    report_lock = threading.Lock()
    RUN["governor"] = governor.Governor(governor.host_policy())
    RUN["reservations"] = {}
    monitor_done = threading.Event()
    run_started = time.monotonic()

    def monitor():
        """Critical pressure stops owned scenarios (and nothing else); NORMAL again lets the queue continue."""
        while not monitor_done.wait(2):
            with RUN["lock"]:
                RUN["governor"].observe()
                state = RUN["governor"].pressure.state
                reasons = ", ".join(RUN["governor"].pressure.reasons)
            if state == "CRITICAL" and not RUN["stop"].is_set():
                RUN["stop_reason"] = f"critical host pressure ({reasons})"
                RUN["stop"].set()
                print(f"Resource governor: {RUN['stop_reason']}; stopping owned scenarios", flush=True)
            elif state == "NORMAL" and RUN["stop"].is_set():
                RUN["stop"].clear()
                print("Resource governor: pressure normal again", flush=True)

    if sys.platform == "linux":
        threading.Thread(target=monitor, daemon=True).start()
    last_refusal = {}

    def admit(case, running_count):
        wanted = at4.instances(case)
        if not wanted or sys.platform != "linux":
            tracker.admitted(case["id"])
            return True
        with RUN["lock"]:
            reservation, why = RUN["governor"].try_admit(case["id"], wanted, running_count)
        if reservation is None:
            RUN["refusals"] += 1
            tracker.waiting(case["id"], why)
            if last_refusal.get(case["id"]) != why:
                last_refusal[case["id"]] = why
                print(f"{case['id']}: WAITING_RESOURCES ({why})", flush=True)
            return None
        tracker.admitted(case["id"])
        RUN["reservations"][case["id"]] = reservation
        with RUN["lock"]:
            RUN["instances_now"] += sum(wanted.values())
            RUN["max_instances"] = max(RUN["max_instances"], RUN["instances_now"])
            RUN["scenarios_now"] = RUN.get("scenarios_now", 0) + 1
            RUN["max_scenarios"] = max(RUN["max_scenarios"], RUN["scenarios_now"])
        return reservation

    slot_limit = jobs if sys.platform == "linux" else 1

    def run_case(case):
        evidence = directory / case["id"]
        evidence.mkdir()
        CURRENT.case_id = case["id"]
        if sys.platform == "linux":
            track("slot")
            with ScenarioSlot(slot_limit):
                track("preparing")
                return run_case_in_slot(case, evidence)
        return run_case_in_slot(case, evidence)

    def run_case_in_slot(case, evidence):
        start = time.monotonic()
        epoch = time.time()
        CURRENT.stats = {}
        CURRENT.reservation = RUN["reservations"].get(case["id"])
        try:
            missing = excluded(case) or next(
                (inapplicable[g] for g in case.get("compat_mods", ()) if g in inapplicable), None)
            blocked = at4_blocked.get(case.get("environment")) or next(
                (at4_blocked["compat:" + g] for g in case.get("compat_mods", ()) if "compat:" + g in at4_blocked),
                None) or (at4_blocked.get("graphical") if at4.instances(case).get("client") else None)
            if not blocked and not args.visible and RUN["guard"] and (
                    case.get("loader") == "neoforge" or "NEOFORGE" in case["id"]) and case.get("network") != "dedicated-tcp":
                blocked = "background focus isolation is implemented for Fabric only (AT4); --visible to debug"
            if not blocked and RUN["guard"] and at4.instances(case).get("client"):
                # SA4.1: no graphical case starts unless the focus monitor demonstrably works right now.
                if problem := RUN["guard"].locked() or RUN["guard"].verify():
                    blocked = f"focus monitor unavailable before the case ({problem}); not started"
            if missing:
                status, detail = "NOT_APPLICABLE", missing
            elif blocked:
                status, detail = "BLOCKED", blocked
            elif case["kind"] == "game":
                status, detail = run_game(case, evidence, args.timeout, args.window_output, args.online, adapters)
            elif case["kind"] == "lan":
                status, detail = run_lan(case, evidence, args.timeout, args.window_output, args.online, adapters)
            elif case["kind"] == "server-spike":
                status, detail = run_server_spike(case, evidence, args.timeout, args.online, adapters)
            elif case["kind"] == "portability":
                status, detail = run_portability(case, evidence, args.timeout, args.window_output, args.online)
            elif case["kind"] == "client-probe":
                status, detail = run_client_probe(case, evidence, args.timeout, args.window_output, args.online)
            elif case["kind"] == "eula-preflight":
                status, detail = eula_preflight()
            elif case["kind"] == "timeout":
                status, detail = timeout_probe(evidence)
            else:
                raise ValueError(f"unknown case kind {case['kind']}")
        except KeyboardInterrupt:
            status, detail = "FAIL", "run interrupted"
        except windows.PrerequisiteError as error:
            status, detail = "BLOCKED", str(error)
        except (OSError, subprocess.SubprocessError) as error:
            status, detail = "FAIL", str(error)
        stats = CURRENT.stats
        track("validation")
        diagnostics = at4.log_diagnostics(sorted(evidence.rglob("launch.log")))
        diagnostics.update(instances=at4.instances(case), peak_rss_mib=round(stats.get("peak_rss", 0) / 2 ** 20),
                           cpu_seconds=round(stats.get("cpu_seconds", 0.0), 1),
                           launch_seconds=round(stats.get("wall", 0.0), 1),
                           launchers=stats.get("launchers", []))
        focus = None
        started = status not in ("BLOCKED", "BLOCKED_RESOURCES", "NOT_APPLICABLE")
        if RUN["guard"] and started and at4.instances(case).get("client"):
            # SA4.1: the evidence counts only if the monitor still works after the case (a fresh canary).
            pids = sorted(stats.get("pids", ()))
            seen = RUN["guard"].check(pids, epoch) if pids else {"added": [], "activated": [], "lines": 0}
            problem = RUN["guard"].verify()
            ok, focus_detail = at4.focus_verdict(seen, pids)
            focus = {"ok": ok and not problem and bool(pids), "detail": focus_detail, "pids": pids,
                     "monitor": problem or "working before and after the case"}
            (evidence / "focus.txt").write_text(json.dumps(dict(focus, seen=seen), indent=1) + "\n",
                                                encoding="utf-8")
            status, detail = at4.focus_outcome(status, detail, seen, pids, problem)
        if stats.get("peak_rss") and at4.instances(case) == {"client": 1} and stats.get("wall"):
            governor.record_measurement("client", {"ram": stats["peak_rss"],
                                                   "cpu": stats.get("cpu_seconds", 0.0) / stats["wall"]})
        if (reservation := RUN["reservations"].pop(case["id"], None)) is not None:
            with RUN["lock"]:
                RUN["instances_now"] -= sum(reservation.record["instances"].values())
                RUN["scenarios_now"] -= 1
        result = {"id": case["id"], "status": status, "detail": detail,
                  "environment": case.get("environment"), "focus": focus, "diagnostics": diagnostics,
                  "seconds": round(time.monotonic() - start, 3),
                  "references": case["references"], "os": platform.system(),
                  "network": case.get("network", "client"), "fixture": case.get("fixture"),
                  "server": case.get("server"), "inputs": read_inputs(evidence),
                  "renderers": read_renderers(evidence),
                  "evidence": sorted(p.relative_to(directory).as_posix() for p in evidence.rglob("*") if p.is_file())}
        result["matches_expected"] = proof_matches(case, result)
        return result

    def run_info():
        return {"governor_policy": RUN["governor"].policy, "max_concurrent_scenarios": RUN["max_scenarios"],
                "max_concurrent_instances": RUN["max_instances"], "admission_refusals": RUN["refusals"],
                "wall_seconds": round(time.monotonic() - run_started, 1), "visible": args.visible,
                "focus_guard": bool(RUN["guard"]), "fast_features": fast_features,
                "optimization_mods": [m.name for m in RUN["extra_mods"].get("optimized", [])],
                "fast_options": RUN["fast_options"], "capture_builds": RUN["launch_builds"],
                "captured_launch_tasks": len(RUN["specs"])}

    def finished(case, result):
        result.setdefault("network", case.get("network", "client"))
        result.setdefault("seconds", 0)
        result.setdefault("evidence", [])
        result.setdefault("renderers", [])
        result.setdefault("matches_expected", False)
        result["timing"] = tracker.finished(case["id"], result)
        with report_lock:
            results.append(result)
            write_reports(directory, sorted(results, key=lambda r: order[r["id"]]), fixtures, source, args.profile,
                          run_info())
        print(f"{case['id']} [{result['network']}] {result['status']} - {result['detail']}", flush=True)
        if any(renderer["software"] for renderer in result["renderers"]):
            print(f"  note: software renderer ({result['renderers'][0]['device']})", flush=True)

    order = {case["id"]: index for index, case in enumerate(selected)}
    tracker.begin_phase("scenarios")
    try:
        schedule(selected, jobs, run_case, finished, admit)
    except BaseException:
        stop_owned_launches()
        raise
    finally:
        monitor_done.set()
        if RUN["guard"]:
            RUN["guard"].stop()
    tracker.begin_phase("reporting")
    results.sort(key=lambda r: order[r["id"]])
    info = run_info()
    snap = tracker.snapshot()
    # wall_seconds (AT4) covers the scenario phase; invocation_wall_seconds also covers builds and preparation.
    info.update(invocation_wall_seconds=snap["time"]["wall_seconds"], scenario_seconds=snap["time"]["scenario_seconds"],
                admission_wait_seconds=snap["time"]["admission_wait_seconds"],
                phases=snap["phases"], status=str(tracker.path))
    write_reports(directory, results, fixtures, source, args.profile, info)
    print(f"Run: {info['wall_seconds']} s, at most {info['max_concurrent_scenarios']} scenario(s) and "
          f"{info['max_concurrent_instances']} instance(s) at once, {info['admission_refusals']} admission wait(s)",
          flush=True)
    if any(r["detail"] == "run interrupted" for r in results):
        finish_progress("interrupted", 130)
        return 130
    for network in NETWORKS:
        counts = [r["status"] for r in results if r["network"] == network]
        if counts:
            print(f"{network}: " + ", ".join(f"{counts.count(s)} {s}" for s in STATUSES if counts.count(s)
                                             or s in ("PASS", "FAIL", "BLOCKED", "NOT_APPLICABLE")), flush=True)
    if args.verify_probes:
        code = 0 if all(r["matches_expected"] for r in results) else 1
    else:
        code = 0 if all(r["status"] in ("PASS", "NOT_APPLICABLE") for r in results) else 1
    finish_progress("finished", code)
    print(f"Run time: {progress.duration(snap['time']['wall_seconds'])} wall, "
          f"{progress.duration(snap['time']['scenario_seconds'])} cumulative scenario time, "
          f"{progress.duration(snap['time']['admission_wait_seconds'])} cumulative resource wait (scenarios wait "
          "concurrently); "
          f"status: {tracker.path}", flush=True)
    return code


def stop_owned_launches(wait=60.0):
    """The run is being interrupted while scenarios may run in worker threads: every owned launch stops its own
    process group (launch() then stops it as on a timeout), and the runner waits, bounded, until none is left. Only
    processes this runner started are touched."""
    RUN["abort"].set()
    deadline = time.monotonic() + wait
    while RUN["active_launches"] > 0 and time.monotonic() < deadline:
        time.sleep(0.2)
    if RUN["active_launches"] > 0:
        print(f"Interrupted: {RUN['active_launches']} owned launch(es) still stopping", flush=True)


def needs_prepare_build(selected, jobs):
    return jobs > 1 and sum(1 for c in selected if c["kind"] not in EXCLUSIVE_KINDS) > 1


def execution_plan(selected, args, suites, features, jobs, reason, direct, games, portability, manifest):
    """AT4.2: what this invocation will build and run, resolved before anything is built or launched."""
    steps, phases = [], []
    if games:
        steps.append(f"distribution build and verifyDist for {args.minecraft or '26.3'}")
        phases.append("distribution")
    if portability:
        steps.append("client distributions for " + " and ".join(
            sorted({t for c in selected for t in c.get("targets", ())})))
        if "distribution" not in phases:
            phases.append("distribution")
    if any(c.get("environment") == "optimized" for c in selected):
        steps.append("pinned optimization mods")
    groups = sorted({g for c in selected for g in c.get("compat_mods", ())})
    if groups:
        steps.append("compatibility mods " + ", ".join(groups))
    if any(c.get("environment") == "optimized" or c.get("compat_mods") for c in selected):
        phases.append("test-mods")
    if any(at4.instances(c).get("client") for c in selected) and not args.visible and at4.FocusGuard.needed():
        steps.append("focus guard")
        phases.append("focus-guard")
    if needs_prepare_build(selected, jobs):
        configurations = len({tuple(c.get("gradle_args", ())) for c in selected if c["kind"] in ("game", "lan")})
        steps.append(f"prepare build ({configurations} Gradle configuration(s))")
        phases.append("prepare-build")
    if direct:
        captures = len(capture_groups(selected))
        steps.append(f"{captures} launch capture build(s)")
        phases.append("capture-build")
    definitions = {case["id"]: progress.definition_hash(case) for case in manifest["cases"]}
    return progress.build_plan(
        selected, at4.instances, profile=args.profile, suites=suites if (args.profile or args.suite) else (),
        features=features, jobs=jobs, reason=reason, launch="direct" if direct else "gradle",
        preparation={"steps": steps, "phases": phases}, definitions=definitions, exclusive_kinds=EXCLUSIVE_KINDS)


def live_resources():
    """Live resource values for the status record: reservations, live marked test JVMs (sampled at most every two
    seconds), the ceiling, pressure and admission refusals. Reads only; never takes the governor lock."""
    cache = RUN.setdefault("resource_cache", {"at": float("-inf"), "jvms": None})
    if sys.platform == "linux" and time.monotonic() - cache["at"] > 2:
        cache["at"] = time.monotonic()
        try:
            cache["jvms"] = len(governor.test_jvms())
        except OSError:
            cache["jvms"] = None
    gov = RUN.get("governor")
    return {"instances_reserved": RUN["instances_now"], "scenarios_admitted": RUN.get("scenarios_now", 0),
            "test_jvms": cache["jvms"], "ceiling": RUN.get("ceiling"),
            "max_instances": RUN["max_instances"], "max_scenarios": RUN["max_scenarios"],
            "admission_refusals": RUN["refusals"],
            "pressure": gov.pressure.state if gov else None,
            "pressure_reasons": list(gov.pressure.reasons) if gov else [],
            "stop_reason": RUN["stop_reason"] or None}


def start_progress(directory, plan, source, args):
    """Creates the run's tracker (status.json), prints the plan and starts the chosen progress output."""
    tracker = progress.Tracker(directory, plan, history=progress.History(), source=source, profile=args.profile,
                               extra=live_resources, artifacts=FROZEN,
                               link=os.environ.get("UNIFIED_VALIDATION_LINK"))
    RUN["tracker"] = tracker
    for line in progress.plan_text(plan, tracker.estimates()):
        print(line, flush=True)
    print("  " + progress.eta_text(tracker.eta(time.monotonic())), flush=True)
    print(f"Live status: {tracker.path} (python3 tests/acceptance/status.py show {directory.name})", flush=True)
    tracker.start_heartbeat()
    mode = progress.progress_mode(args.progress)
    if mode == "live":
        RUN["console"] = progress.LiveConsole(sys.stdout, tracker)
        tracker.listeners.append(RUN["console"].update)
        sys.stdout = RUN["console"]
        RUN["console"].start()
    elif mode == "lines":
        RUN["reporter"] = progress.LineReporter(tracker, max(1.0, args.progress_interval))
        RUN["reporter"].start()
    atexit.register(finish_progress, "failed", None, "runner exited without a final verdict")
    return tracker


def finish_progress(state, code, summary=None):
    """Writes the final status record (first call wins) and restores plain output."""
    if RUN.get("finished"):
        return
    RUN["finished"] = True
    tracker = RUN.get("tracker")
    RUN.setdefault("resource_cache", {})["at"] = float("-inf")  # the final record counts live JVMs afresh
    if tracker is not None:
        tracker.close(state, code, summary)
    if RUN.get("console") is not None:
        RUN["console"].stop()
        sys.stdout = RUN["console"].stream
        RUN["console"] = None
    if RUN.get("reporter") is not None:
        RUN["reporter"].stop()
        RUN["reporter"] = None
    if tracker is not None and state != "planned":
        snap = tracker.snapshot()
        print(progress.summary_line(snap).replace("[progress]", "[final]", 1), flush=True)


def interrupt(signum, frame):
    raise KeyboardInterrupt


if __name__ == "__main__":
    signal.signal(signal.SIGTERM, interrupt)
    if hasattr(signal, "SIGHUP"):
        signal.signal(signal.SIGHUP, interrupt)  # a closed terminal still unloads the focus guard (SA4.1)
    try:
        sys.exit(main())
    except KeyboardInterrupt:
        finish_progress("interrupted", 130, "interrupted by a signal")
        raise
