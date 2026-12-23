"""AT4.2 acceptance observability: resolved execution plan, live progress, machine-readable live status, local
historical durations and remaining-time estimates for tests/acceptance/runner.py.

Standard library only; development only. Nothing here starts, admits or stops Minecraft: the runner, the resource
governor and the instance gate keep every guarantee they had. Behaviour, formats and limits:
docs/architecture/autonomous-acceptance.md ("AT4.2") and tests/acceptance/README.md ("Progress and live status").

- **Plan.** `build_plan` lists the resolved scenarios (baseline and optimized variants, Minecraft targets, game
  launches, client and server instances) before anything is built or launched.
- **Tracker.** One per run. Scenario states (pending, waiting, running, done), scenario phases (preparing, startup,
  gameplay, validation, cleanup; slot and gate waits), run phases (distribution, prepare and capture builds,
  scenarios, reporting), verdict counters, wall-clock time separate from cumulative scenario time.
- **Live status.** `status.json` in the run's evidence directory: versioned (`unified.acceptance.status`, version 1),
  rewritten atomically (temporary file and rename) on every change and every HEARTBEAT seconds, with the writer's
  process identity so a reader can tell running, stale, abandoned, interrupted and finished runs apart
  (`classify`).
- **History.** Local JSON lines outside Git (`$XDG_STATE_HOME/unified/acceptance/history.jsonl`), bounded, one sample
  per finished scenario: active duration without resource waits, verdict, case definition hash. Only PASS samples
  estimate durations; other verdicts are kept and labelled.
- **ETA.** A range from a list-scheduling simulation of the pending and running scenarios over the observed
  concurrency, plus remaining preparation; unavailable rather than invented when history is missing.
"""

import hashlib
import json
import math
import os
from pathlib import Path
import platform
import shutil
import sys
import threading
import time

try:
    import fcntl  # history appends are serialized machine-wide on Linux; Windows runs are sequential
except ImportError:
    fcntl = None

SCHEMA = "unified.acceptance.status"
VERSION = 1
HEARTBEAT = 5.0  # seconds between status rewrites while nothing changes
STALE_AFTER = 45.0  # a live writer silent for this long is stale (several missed heartbeats)
VERDICTS = ("PASS", "FAIL", "BLOCKED", "NOT_APPLICABLE", "BLOCKED_RESOURCES", "RESOURCE_INTERRUPTED")
# Scenario phases. The *_WAITS are resource waits: never part of a scenario's expected (active) duration.
SCENARIO_PHASES = ("admission", "slot", "preparing", "gate", "startup", "gameplay", "validation", "cleanup")
RESOURCE_WAITS = ("admission", "slot", "gate")
PHASE_LABELS = {"admission": "waiting for resources", "slot": "waiting for a scenario slot",
                "gate": "waiting for the instance gate", "preparing": "preparing profile",
                "startup": "Minecraft startup", "gameplay": "gameplay", "validation": "evidence validation",
                "cleanup": "cleanup"}
# Run phases, in the order the runner goes through them.
# Preparation phases whose durations feed the ETA before the first scenario starts.
RECORDED_RUN_PHASES = ("distribution", "test-mods", "focus-guard", "prepare-build", "capture-build")
RUN_PHASES = ("planning", "distribution", "test-mods", "focus-guard", "prepare-build", "capture-build", "scenarios",
              "reporting")
# Log lines that end Minecraft's startup: the client's sound engine (every graphical case requires it) or a dedicated
# server's ready line. Until one is seen the scenario is in "startup".
GAMEPLAY_MARKERS = (b"Sound engine started", b"]: Done (", b") Done (")

HISTORY_LIMIT_LINES = 5000
HISTORY_PER_KEY = 30
HISTORY_MAX_AGE = 120 * 86400


# ---------------------------------------------------------------- small helpers

def iso(epoch=None):
    return time.strftime("%Y-%m-%dT%H:%M:%S%z", time.localtime(time.time() if epoch is None else epoch))


def duration(seconds):
    """4s, 3m05s, 1h02m: compact, never fractional."""
    if seconds is None:
        return "?"
    seconds = max(0, int(round(seconds)))
    if seconds < 60:
        return f"{seconds}s"
    if seconds < 3600:
        return f"{seconds // 60}m{seconds % 60:02d}s"
    return f"{seconds // 3600}h{seconds % 3600 // 60:02d}m"


def duration_range(low, high):
    """"6-9 min", "40s-1m10s": a range, rounded so it never looks more precise than it is."""
    if low is None or high is None:
        return "?"
    if high >= 600:
        lo, hi = int(low // 60), int(math.ceil(high / 60))
        return f"{lo}-{hi} min" if lo != hi else f"~{hi} min"
    return f"{duration(low)}-{duration(high)}" if duration(low) != duration(high) else f"~{duration(high)}"


def atomic_write_json(path, data):
    """Readers see the old file or the new one, never a partial write: temporary file in the same directory, flushed
    and synced, then renamed over the target."""
    path = Path(path)
    temporary = path.with_name(f".{path.name}.{os.getpid()}.{threading.get_ident()}.tmp")
    with temporary.open("w", encoding="utf-8") as output:
        json.dump(data, output, indent=1, default=str)
        output.write("\n")
        output.flush()
        os.fsync(output.fileno())
    for attempt in range(20):
        try:
            os.replace(temporary, path)
            return
        except PermissionError:
            # Windows refuses to replace a file another process has open (a reader): retry briefly.
            if sys.platform != "win32" or attempt == 19:
                raise
            time.sleep(0.05)


def _boot_id():
    try:
        return Path("/proc/sys/kernel/random/boot_id").read_text().strip()
    except OSError:
        return None


def _start_ticks(pid):
    """The process's start time in clock ticks since boot (/proc/<pid>/stat field 22): with the boot id, identifies
    a process even after its PID is reused."""
    try:
        return int(Path(f"/proc/{pid}/stat").read_text().rsplit(")", 1)[1].split()[19])
    except (OSError, ValueError, IndexError):
        return None


def process_identity(pid=None):
    pid = os.getpid() if pid is None else pid
    return {"pid": pid, "host": platform.node(), "boot_id": _boot_id(), "start_ticks": _start_ticks(pid)}


def _windows_alive(pid):
    """Windows: os.kill(pid, 0) would send CTRL_C_EVENT, so ask the kernel for the process's exit code instead."""
    import ctypes
    kernel32 = ctypes.windll.kernel32
    handle = kernel32.OpenProcess(0x1000, False, pid)  # PROCESS_QUERY_LIMITED_INFORMATION
    if not handle:
        return kernel32.GetLastError() == 5  # ERROR_ACCESS_DENIED: the process exists
    try:
        code = ctypes.c_ulong()
        return bool(kernel32.GetExitCodeProcess(handle, ctypes.byref(code))) and code.value == 259  # STILL_ACTIVE
    finally:
        kernel32.CloseHandle(handle)


def process_alive(identity):
    """True only if the very process that wrote the status still runs (same host, boot and start time)."""
    if not identity or identity.get("host") != platform.node():
        return None  # another machine: unknown, never assumed alive
    pid = identity.get("pid")
    if not isinstance(pid, int) or pid <= 0:
        return False
    if identity.get("boot_id") and identity["boot_id"] != _boot_id():
        return False
    if identity.get("start_ticks") is not None and Path("/proc").is_dir():
        return _start_ticks(pid) == identity["start_ticks"]
    if sys.platform == "win32":
        return _windows_alive(pid)
    try:
        os.kill(pid, 0)
    except ProcessLookupError:
        return False
    except PermissionError:
        return True
    return True


def classify(status, now=None, alive=process_alive, stale_after=STALE_AFTER):
    """(state, reason) for a status record read from disk.

    finished / interrupted / failed: the writer recorded its end. running: the writer is alive and its heartbeat is
    recent. stale: the writer is alive but has not updated the record for longer than stale_after (hung or
    suspended); never reported as healthy. abandoned: the record says running but its writer is gone (killed, crashed,
    machine rebooted)."""
    now = time.time() if now is None else now
    declared = status.get("state")
    if declared in ("finished", "interrupted", "failed", "planned"):
        return declared, status.get("verdict", {}).get("summary", declared) if declared != "planned" else "plan only"
    if declared not in ("running", "starting"):
        return "unknown", f"unrecognised state {declared!r}"
    live = alive(status.get("process"))
    age = now - status.get("updated_epoch", 0)
    if live is False:
        return "abandoned", f"writer process {status.get('process', {}).get('pid')} is gone; last update " \
                            f"{duration(age)} ago"
    if live is None:
        return "stale" if age > stale_after else "running", "writer on another host or boot; liveness unknown"
    if age > stale_after:
        return "stale", f"writer alive but silent for {duration(age)}"
    return "running", f"heartbeat {duration(age)} ago"


def read_status(path):
    """The parsed status record, or raises ValueError for a missing or unreadable one."""
    try:
        data = json.loads(Path(path).read_text(encoding="utf-8"))
    except FileNotFoundError:
        raise ValueError(f"no status record at {path}") from None
    except (OSError, ValueError) as error:
        raise ValueError(f"unreadable status record {path}: {error}") from None
    if data.get("schema") != SCHEMA:
        raise ValueError(f"{path} is not a {SCHEMA} record")
    if data.get("version", 0) > VERSION:
        raise ValueError(f"{path} uses status version {data['version']}; this reader knows {VERSION}")
    return data


# ---------------------------------------------------------------- plan

def base_id(case_id):
    return case_id.split("+", 1)[0]


def scenario_launches(case):
    """Minecraft process launches the runner starts for one scenario (a multi-phase case restarts the game; a LAN or
    two-client case launches one game per role; portability runs six packaged games). A dedicated server started by
    the game task is an instance, not a separate launch."""
    kind = case["kind"]
    if kind in ("eula-preflight", "timeout"):
        return 0
    if kind == "portability":
        return 6
    if kind in ("client-probe", "server-spike"):
        return 1
    if kind == "lan":
        return len(case.get("roles") or ("host", "guest"))
    return len(case.get("tasks") or [case.get("task")])


def scenario_minecraft(case):
    return "+".join(case["targets"]) if case["kind"] == "portability" else case.get("minecraft", "26.3")


def instance_label(counts):
    parts = [f"{counts[k]} {k}" for k in ("client", "server") if counts.get(k)]
    return " + ".join(parts) or "no game"


def build_plan(selected, instances, *, profile, suites, features, jobs, reason, launch, preparation,
               repetitions=1, definitions=None, exclusive_kinds=()):
    """The resolved execution plan: what this invocation will run, before anything is built or launched."""
    scenarios = []
    for index, case in enumerate(selected):
        counts = instances(case)
        scenarios.append({
            "index": index, "id": case["id"], "case": base_id(case["id"]),
            "environment": case.get("environment"), "kind": case["kind"],
            "network": case.get("network", "client"), "minecraft": scenario_minecraft(case),
            "server": case.get("server"), "fixture": case.get("fixture"),
            "instances": counts, "launches": scenario_launches(case),
            "definition": (definitions or {}).get(base_id(case["id"])),
            "exclusive": case["kind"] in exclusive_kinds,
        })
    environments = {}
    for scenario in scenarios:
        environments[scenario["environment"] or "default"] = environments.get(scenario["environment"] or "default",
                                                                               0) + 1
    return {
        "profile": profile, "suites": list(suites), "features": list(features),
        "minecraft": sorted({s["minecraft"] for s in scenarios}),
        "repetitions": repetitions, "launch": launch,
        "scenarios": scenarios,
        "totals": {"scenarios": len(scenarios), "environments": environments,
                   "launches": sum(s["launches"] for s in scenarios),
                   "client_instances": sum(s["instances"].get("client", 0) for s in scenarios),
                   "server_instances": sum(s["instances"].get("server", 0) for s in scenarios),
                   "max_instances_per_scenario": max([sum(s["instances"].values()) for s in scenarios] or [0])},
        "concurrency": {"limit": jobs, "reason": reason,
                        "note": "a ceiling, not a target: resource admission decides how many really run"},
        "preparation": preparation,
    }


def definition_hash(case):
    """A short hash of a manifest case's definition (without per-run values): a changed scenario starts a new
    duration history."""
    stable = {k: v for k, v in case.items() if k not in ("references", "description", "gradle_args")}
    return hashlib.sha256(json.dumps(stable, sort_keys=True, default=str).encode()).hexdigest()[:12]


def plan_text(plan, estimates=None, limit=40):
    """Human-readable plan lines (printed by the runner before any build or launch)."""
    totals = plan["totals"]
    envs = ", ".join(f"{n} {name}" for name, n in sorted(totals["environments"].items()))
    head = [f"Plan: {totals['scenarios']} scenario(s) ({envs}), {plan['repetitions']} repetition; "
            f"{totals['launches']} Minecraft launch(es), {totals['client_instances']} client and "
            f"{totals['server_instances']} server instance(s) in total, at most "
            f"{totals['max_instances_per_scenario']} JVM(s) per scenario",
            f"  Profile: {plan['profile'] or 'cases'}" + (f", suites {', '.join(plan['suites'])}" if plan["suites"]
                                                           else "")
            + f"; Minecraft {', '.join(plan['minecraft']) or '-'}"
            + (f"; features {', '.join(plan['features'])}" if plan["features"] else ""),
            f"  Concurrency: up to {plan['concurrency']['limit']} scenario(s) ({plan['concurrency']['reason']}); "
            "admission decides",
            "  Preparation: " + (", ".join(plan["preparation"].get("steps", [])) or "none")]
    rows = []
    for scenario in plan["scenarios"][:limit]:
        estimate = (estimates or {}).get(scenario["id"])
        expected = (f"expected {duration_range(estimate['low'], estimate['high'])} "
                    f"({estimate['samples']} sample(s), {estimate['confidence']})") if estimate \
            else "no comparable history"
        rows.append(f"    {scenario['id']:<34} {scenario['minecraft']:<9} {scenario['network']:<13} "
                    f"{instance_label(scenario['instances']):<20} {scenario['launches']} launch(es)  {expected}")
    if len(plan["scenarios"]) > limit:
        rows.append(f"    ... and {len(plan['scenarios']) - limit} more (see status.json)")
    return head + ["  Scenarios:"] + rows


# ---------------------------------------------------------------- history

def history_path(env=None):
    env = os.environ if env is None else env
    if env.get("UNIFIED_ACCEPTANCE_HISTORY"):
        return Path(env["UNIFIED_ACCEPTANCE_HISTORY"])
    state = Path(env.get("XDG_STATE_HOME") or Path.home() / ".local/state")
    return state / "unified" / "acceptance" / "history.jsonl"


def sample_key(sample):
    return (sample.get("case"), sample.get("minecraft"), sample.get("environment"), sample.get("instances"),
            sample.get("profile_class"), sample.get("launch"))


def instances_code(counts):
    return f"c{counts.get('client', 0)}s{counts.get('server', 0)}"


def profile_class(profile):
    """Fast runs use their own view options and test mods; every other selection runs the plain environment."""
    return "fast" if profile == "fast" else "full"


class History:
    """Local, bounded duration history. Appends are serialized machine-wide with a lock file; the file is compacted
    (latest HISTORY_PER_KEY samples per key, none older than HISTORY_MAX_AGE) once it exceeds HISTORY_LIMIT_LINES."""

    def __init__(self, path=None, now=time.time):
        self.path = Path(path) if path else history_path()
        self.now = now
        self.records = []
        self.load()

    def load(self):
        self.records = []
        try:
            lines = self.path.read_text(encoding="utf-8").splitlines()
        except OSError:
            return
        cutoff = self.now() - HISTORY_MAX_AGE
        for line in lines:
            try:
                record = json.loads(line)
            except ValueError:
                continue  # a torn line from a crashed writer: ignored, never fatal
            if isinstance(record, dict) and record.get("v") == 1 and record.get("at", 0) >= cutoff:
                self.records.append(record)

    def append(self, records):
        records = [dict(r, v=1, at=r.get("at", self.now())) for r in records]
        if not records:
            return
        try:
            self.path.parent.mkdir(parents=True, exist_ok=True)
            with (self.path.parent / (self.path.name + ".lock")).open("w") as lock:
                if fcntl is not None:
                    fcntl.flock(lock, fcntl.LOCK_EX)
                with self.path.open("a", encoding="utf-8") as output:
                    for record in records:
                        output.write(json.dumps(record, sort_keys=True) + "\n")
                self.records.extend(records)
                try:
                    count = sum(1 for _ in self.path.open("rb"))
                except OSError:
                    count = 0
                if count > HISTORY_LIMIT_LINES:
                    self._compact()
        except OSError as error:  # history is a convenience: a read-only home never fails a run
            print(f"Progress: duration history not written ({error})", file=sys.stderr, flush=True)

    def _compact(self):
        self.load()
        groups = {}
        for record in self.records:
            groups.setdefault((record.get("kind"), sample_key(record) if record.get("kind") == "scenario"
                               else (record.get("phase"), record.get("minecraft"))), []).append(record)
        kept = sorted((r for group in groups.values() for r in group[-HISTORY_PER_KEY:]), key=lambda r: r["at"])
        temporary = self.path.with_name(f".{self.path.name}.{os.getpid()}.tmp")
        temporary.write_text("".join(json.dumps(r, sort_keys=True) + "\n" for r in kept), encoding="utf-8")
        os.replace(temporary, self.path)
        self.records = kept

    def imported_runs(self):
        return {r.get("run") for r in self.records if r.get("imported")}

    # -- estimates

    def scenario_estimate(self, query):
        """{"low", "typical", "high", "samples", "confidence", "match"} from successful comparable samples, or None.

        Levels, best first: exact (case, Minecraft, environment, instances, profile class, launch mode, unchanged
        definition); then any profile class or launch mode; then any environment or a changed definition (low
        confidence). Failed, blocked and interrupted attempts never estimate a duration."""
        passed = [r for r in self.records if r.get("kind") == "scenario" and r.get("status") == "PASS"
                  and r.get("case") == query["case"] and r.get("minecraft") == query["minecraft"]
                  and r.get("instances") == query["instances"] and isinstance(r.get("active"), (int, float))]
        if not passed:
            return None
        definition = query.get("definition")

        def same_definition(r):
            return definition is None or r.get("definition") in (None, definition)
        levels = (
            ("exact", lambda r: r.get("environment") == query.get("environment")
             and r.get("profile_class") == query.get("profile_class") and r.get("launch") == query.get("launch")
             and same_definition(r) and r.get("definition") is not None),
            ("comparable", lambda r: r.get("environment") == query.get("environment") and same_definition(r)),
            ("related", lambda r: True),
        )
        for name, accept in levels:
            chosen = [r["active"] for r in passed if accept(r)][-HISTORY_PER_KEY:]
            if chosen:
                estimate = spread(chosen)
                imported = any(r.get("imported") for r in passed if accept(r))
                if name == "exact" and estimate["samples"] >= 3:
                    confidence = "high"
                elif name in ("exact", "comparable"):
                    confidence = "medium"
                else:
                    confidence = "low"
                if imported and confidence == "high":
                    confidence = "medium"
                return dict(estimate, confidence=confidence, match=name)
        return None

    def phase_estimate(self, phase, minecraft):
        values = [r["seconds"] for r in self.records if r.get("kind") == "run-phase" and r.get("phase") == phase
                  and r.get("minecraft") == minecraft and isinstance(r.get("seconds"), (int, float))]
        return spread(values[-HISTORY_PER_KEY:]) if values else None

    def typical_concurrency(self):
        """Median peak concurrent scenarios of earlier multi-scenario runs on this machine, or None."""
        peaks = sorted(r["peak_scenarios"] for r in self.records if r.get("kind") == "run"
                       and r.get("host") == platform.node() and r.get("scenarios", 0) > 1
                       and r.get("peak_scenarios"))[-HISTORY_PER_KEY:]
        return peaks[len(peaks) // 2] if peaks else None


def spread(values):
    """A robust range from duration samples: the median as typical, a lower and an upper bound. Outliers (beyond 3x
    or below a third of the median) are dropped once there are enough samples to tell."""
    values = sorted(values)
    median = values[len(values) // 2]
    if len(values) >= 5:
        trimmed = [v for v in values if median / 3 <= v <= median * 3]
        values = trimmed or values
        median = values[len(values) // 2]
    n = len(values)
    if n == 1:
        low, high = values[0] * 0.8, values[0] * 1.3
    elif n < 5:
        low, high = values[0] * 0.9, values[-1] * 1.15
    else:
        low, high = values[int(0.2 * (n - 1))], values[int(math.ceil(0.9 * (n - 1)))]
    return {"low": round(low, 1), "typical": round(median, 1), "high": round(max(high, median), 1), "samples": n}


# ---------------------------------------------------------------- ETA

CONFIDENCE_ORDER = ("none", "low", "medium", "high")


def _weaker(a, b):
    return a if CONFIDENCE_ORDER.index(a) < CONFIDENCE_ORDER.index(b) else b


def simulate(workers, running, pending):
    """Makespan of list scheduling in order: running = remaining seconds of started scenarios, pending = [(seconds,
    exclusive)]. An exclusive scenario waits for every worker and holds them all, as the runner's scheduler does."""
    workers = max(1, workers, len(running))
    free = sorted(list(running) + [0.0] * (workers - len(running)))
    for seconds, exclusive in pending:
        if exclusive:
            start = max(free)
            free = [start + seconds] * workers
        else:
            free.sort()
            free[0] += seconds
    return max(free) if free else 0.0


def estimate_remaining(running, pending, concurrency, preparation=None, blocked=False):
    """The remaining-time estimate.

    running: [{"estimate": {...} or None, "elapsed": active seconds}]; pending: [{"estimate": ..., "exclusive":
    bool}]; concurrency: {"optimistic": n, "pessimistic": m, "observed": bool}; preparation: {"low", "high", "known":
    bool} still to come before scenarios start; blocked: no scenario can start now for resource reasons.

    Returns {"low_seconds", "high_seconds", "confidence", "basis", "resource_wait", ...}; low/high are None when the
    history does not support an estimate (never invented)."""
    result = {"low_seconds": None, "high_seconds": None, "confidence": "none", "basis": "",
              "resource_wait": "unknown" if blocked else "none", "unknown_scenarios": []}
    if not running and not pending and not (preparation and preparation.get("high")):
        result.update(low_seconds=0.0, high_seconds=0.0, confidence="high", basis="nothing left to run")
        return result
    items = [dict(r, started=True) for r in running] + [dict(p, started=False) for p in pending]
    known = [i["estimate"] for i in items if i.get("estimate")]
    unknown = [i for i in items if not i.get("estimate")]
    result["unknown_scenarios"] = [i.get("id") for i in unknown if i.get("id")]
    if items and (not known or len(unknown) * 2 > len(items)):
        result["basis"] = (f"no comparable successful history for {len(unknown)} of {len(items)} remaining "
                           "scenario(s)")
        return result
    confidence = "high"
    for estimate in known:
        confidence = _weaker(confidence, estimate["confidence"])
    fallback = None
    if unknown:
        typicals = sorted(e["typical"] for e in known)
        fallback = {"low": typicals[0], "typical": typicals[len(typicals) // 2], "high": typicals[-1] * 1.5}
        confidence = "low"
    low_running, high_running, low_pending, high_pending = [], [], [], []
    for item in items:
        estimate = item.get("estimate") or fallback
        if item["started"]:
            elapsed = item.get("elapsed", 0.0)
            if elapsed > estimate["high"]:
                # Running longer than any comparable success: it may end any moment or hang until its timeout.
                low_running.append(0.0)
                high_running.append(max(30.0, 0.25 * estimate["typical"]))
                confidence = "low"
            else:
                low_running.append(max(0.0, estimate["low"] - elapsed))
                high_running.append(max(0.0, estimate["high"] - elapsed))
        else:
            low_pending.append((estimate["low"], item.get("exclusive", False)))
            high_pending.append((estimate["high"], item.get("exclusive", False)))
    low = simulate(concurrency["optimistic"], low_running, low_pending)
    high = simulate(concurrency["pessimistic"], high_running, high_pending)
    basis = [f"{len(known)} scenario(s) with history"]
    if unknown:
        basis.append(f"{len(unknown)} without (estimated from the others)")
    basis.append(f"concurrency {concurrency['pessimistic']}-{concurrency['optimistic']}"
                 + ("" if concurrency.get("observed") else " (not yet observed)"))
    if not concurrency.get("observed"):
        confidence = _weaker(confidence, "medium")
    if preparation:
        low += preparation.get("low", 0.0)
        high += preparation.get("high", 0.0)
        if not preparation.get("known", True):
            confidence = "low"
            basis.append("preparation time partly unknown")
    if blocked:
        basis.append("assumes resources become available now; the extra resource wait is unknown")
    result.update(low_seconds=round(low, 1), high_seconds=round(max(low, high), 1), confidence=confidence,
                  basis="; ".join(basis))
    return result


# ---------------------------------------------------------------- tracker

class Tracker:
    """Live run state. Every method is thread-safe; every change rewrites status.json atomically (at most once per
    `min_interval`), and a heartbeat thread rewrites it every HEARTBEAT seconds so readers can detect a dead or hung
    writer. `extra` returns live resource values (instances, pressure, admission refusals) from the runner."""

    def __init__(self, directory, plan, *, history=None, source=None, argv=None, profile=None, extra=None,
                 artifacts=None, clock=time.monotonic, wall=time.time, link=None, min_interval=0.5):
        self.directory = Path(directory) if directory else None
        self.path = self.directory / "status.json" if self.directory else None
        self.plan = plan
        self.history = history
        self.source = source or {}
        self.argv = list(argv or sys.argv)
        self.profile = profile
        self.extra = extra or (lambda: {})
        self.artifacts = artifacts if artifacts is not None else {}
        self.clock, self.wall = clock, wall
        self.lock = threading.RLock()
        self.started = clock()
        self.started_epoch = wall()
        self.identity = process_identity()
        self.state = "running"
        self.run_phase = None
        self.run_phase_started = None
        self.run_phases = []  # [{"name", "seconds", "state"}] completed ones
        self.verdict = None
        self.first_scenario_start = None
        self.peak_running = 0
        self.min_interval = min_interval
        self.last_write = 0.0
        self.stop_heartbeat = threading.Event()
        self.listeners = []
        self.link = link
        self.scenarios = {}
        for scenario in plan["scenarios"]:
            self.scenarios[scenario["id"]] = {
                "id": scenario["id"], "index": scenario["index"], "state": "pending", "phase": None,
                "phase_started": None, "phases": {}, "admitted": None, "finished": None, "wait_started": None,
                "waiting_reason": None, "verdict": None, "detail": None, "launch": None, "stopped_in": None,
                "estimate": None, "exclusive": scenario.get("exclusive", False),
            }
        self.write(force=True)
        if link:
            try:
                atomic_write_json(link, {"evidence": str(self.directory), "status": str(self.path),
                                         "pid": os.getpid()})
            except OSError:
                pass

    # -- run phases

    def phase(self, name):
        """Context manager: one run phase (distribution, prepare build, ...)."""
        tracker = self

        class _Phase:
            def __enter__(self):
                tracker.begin_phase(name)
                return self

            def __exit__(self, kind, value, trace):
                tracker.end_phase("failed" if kind and not issubclass(kind, KeyboardInterrupt) else
                                  "interrupted" if kind else "done")
                return False
        return _Phase()

    def begin_phase(self, name):
        with self.lock:
            self._close_run_phase("done")
            self.run_phase, self.run_phase_started = name, self.clock()
        self.write(force=True)

    def end_phase(self, state="done"):
        with self.lock:
            self._close_run_phase(state)
        self.write(force=True)

    def _close_run_phase(self, state):
        if self.run_phase is None:
            return
        seconds = self.clock() - self.run_phase_started
        self.run_phases.append({"name": self.run_phase, "seconds": round(seconds, 1), "state": state})
        if self.history is not None and state == "done" and self.run_phase in RECORDED_RUN_PHASES:
            self.history.append([{"kind": "run-phase", "phase": self.run_phase, "seconds": round(seconds, 1),
                                  "minecraft": "+".join(self.plan["minecraft"]), "host": platform.node()}])
        self.run_phase, self.run_phase_started = None, None

    # -- scenarios

    def _scenario_phase(self, record, phase, now):
        if record["phase"] is not None and record["phase_started"] is not None:
            record["phases"][record["phase"]] = record["phases"].get(record["phase"], 0.0) + now - record[
                "phase_started"]
        record["phase"], record["phase_started"] = phase, (now if phase else None)

    def waiting(self, case_id, reason):
        """Resource admission refused the scenario for now (WAITING_RESOURCES)."""
        with self.lock:
            record = self.scenarios[case_id]
            changed = record["state"] != "waiting" or record["waiting_reason"] != reason
            if record["state"] == "pending":
                record["state"], record["wait_started"] = "waiting", self.clock()
                self._scenario_phase(record, "admission", self.clock())
            record["waiting_reason"] = reason
        if changed:
            self.write()

    def admitted(self, case_id):
        with self.lock:
            record = self.scenarios[case_id]
            now = self.clock()
            if record["state"] == "waiting":
                self._scenario_phase(record, None, now)
            record["state"], record["admitted"], record["waiting_reason"] = "running", now, None
            self._scenario_phase(record, "preparing", now)
            if self.first_scenario_start is None:
                self.first_scenario_start = now
            self.peak_running = max(self.peak_running, sum(r["state"] == "running" for r in self.scenarios.values()))
        self.write(force=True)

    def scenario_phase(self, case_id, phase, launch=None):
        if case_id not in self.scenarios:
            return
        with self.lock:
            record = self.scenarios[case_id]
            if record["state"] != "running" or record["phase"] == phase and launch is None:
                return
            self._scenario_phase(record, phase, self.clock())
            if launch is not None:
                record["launch"] = launch
        self.write()

    def finished(self, case_id, result):
        """Records the verdict and returns the scenario's timing (added to its results.json entry)."""
        with self.lock:
            record = self.scenarios[case_id]
            now = self.clock()
            self._scenario_phase(record, None, now)
            record.update(state="done", finished=now, verdict=result["status"], detail=result.get("detail"))
            timing = self._timing(record, now)
        if self.history is not None and record["admitted"] is not None:
            scenario = self.plan["scenarios"][record["index"]]
            self.history.append([dict(self.query(scenario), kind="scenario", id=case_id, status=result["status"],
                                      active=timing["active_seconds"], waits=timing["waits"],
                                      phases=timing["phases"], run=self.directory.name if self.directory else None,
                                      commit=self.source.get("commit"), host=platform.node())])
        self.write(force=True)
        return timing

    def _timing(self, record, now):
        phases = dict(record["phases"])
        if record["phase"] and record["phase_started"] is not None:
            phases[record["phase"]] = phases.get(record["phase"], 0.0) + now - record["phase_started"]
        waits = {k: round(phases.pop(k), 1) for k in RESOURCE_WAITS if k in phases}
        active = 0.0 if record["admitted"] is None else (record["finished"] or now) - record["admitted"] - sum(
            v for k, v in waits.items() if k != "admission")
        return {"active_seconds": round(max(0.0, active), 1), "waits": waits,
                "phases": {k: round(v, 1) for k, v in phases.items()}}

    def query(self, scenario):
        return {"case": scenario["case"], "minecraft": scenario["minecraft"], "environment": scenario["environment"],
                "instances": instances_code(scenario["instances"]), "profile_class": profile_class(self.profile),
                "launch": self.plan.get("launch"), "definition": scenario.get("definition")}

    def estimates(self):
        """Per scenario estimates from history (computed once; history does not change meaningfully mid-run)."""
        if self.history is None:
            return {}
        out = {}
        for scenario in self.plan["scenarios"]:
            record = self.scenarios[scenario["id"]]
            if record["estimate"] is None:
                record["estimate"] = self.history.scenario_estimate(self.query(scenario)) or False
            if record["estimate"]:
                out[scenario["id"]] = record["estimate"]
        return out

    # -- snapshot and output

    def eta(self, now, extra=None):
        estimates = self.estimates()
        running, pending, waiting = [], [], 0
        for record in self.scenarios.values():
            if record["state"] == "running":
                running.append({"id": record["id"], "estimate": estimates.get(record["id"]),
                                "elapsed": self._timing(record, now)["active_seconds"]})
            elif record["state"] in ("pending", "waiting"):
                pending.append({"id": record["id"], "estimate": estimates.get(record["id"]),
                                "exclusive": record["exclusive"]})
                waiting += record["state"] == "waiting"
        limit = max(1, self.plan["concurrency"]["limit"])
        observed = self.first_scenario_start is not None and (self.peak_running > 1 or not pending
                                                              or now - self.first_scenario_start > 120)
        if self.first_scenario_start is not None:
            span = max(1.0, now - self.first_scenario_start)
            busy = sum(self._timing(r, now)["active_seconds"] for r in self.scenarios.values()
                       if r["admitted"] is not None)
            average = max(1, min(limit, int(busy / span)))
            optimistic = max(1, min(limit, max(self.peak_running, average)))
            pessimistic = max(1, min(optimistic, average))
        else:
            prior = self.history.typical_concurrency() if self.history is not None else None
            optimistic = max(1, min(limit, prior or limit, max(1, len(pending))))
            pessimistic = 1
        preparation = None
        if self.first_scenario_start is None:
            steps = [p for p in self.plan["preparation"].get("phases", []) if p not in
                     {done["name"] for done in self.run_phases}]
            low = high = 0.0
            known = True
            for step in steps:
                estimate = self.history.phase_estimate(step, "+".join(self.plan["minecraft"])) \
                    if self.history is not None else None
                if estimate is None:
                    known = False
                    continue
                elapsed = now - self.run_phase_started if step == self.run_phase else 0.0
                low += max(0.0, estimate["low"] - elapsed)
                high += max(0.0, estimate["high"] - elapsed)
            preparation = {"low": low, "high": high, "known": known} if steps else None
        extra = self.extra() if extra is None else extra
        blocked = bool(waiting) and not running or extra.get("pressure") in ("HIGH", "CRITICAL")
        return estimate_remaining(running, pending,
                                  {"optimistic": optimistic, "pessimistic": pessimistic, "observed": observed},
                                  preparation, blocked)

    def snapshot(self):
        with self.lock:
            now, epoch = self.clock(), self.wall()
            counts = {v: 0 for v in VERDICTS}
            scenarios = []
            states = {"pending": 0, "waiting": 0, "running": 0, "done": 0, "stopped": 0}
            scenario_seconds = admission_seconds = 0.0
            for record in sorted(self.scenarios.values(), key=lambda r: r["index"]):
                states[record["state"]] += 1
                if record["verdict"]:
                    counts[record["verdict"]] = counts.get(record["verdict"], 0) + 1
                timing = self._timing(record, now)
                scenario_seconds += timing["active_seconds"]
                admission_seconds += timing["waits"].get("admission", 0.0)
                entry = {"id": record["id"], "state": record["state"], "phase": record["phase"],
                         "phase_seconds": round(now - record["phase_started"], 1) if record["phase_started"] else None,
                         "launch": record["launch"], "verdict": record["verdict"], "detail": record["detail"],
                         "active_seconds": timing["active_seconds"], "waits": timing["waits"],
                         "phases": timing["phases"], "waiting_reason": record["waiting_reason"],
                         "expected": record["estimate"] or None, "stopped_in": record["stopped_in"]}
                scenarios.append(entry)
            total = len(self.scenarios)
            run_phases = list(self.run_phases)
            if self.run_phase:
                run_phases.append({"name": self.run_phase, "seconds": round(now - self.run_phase_started, 1),
                                   "state": "active"})
            wall = now - self.started
            extra = self.extra()
            eta = self.eta(now, extra) if self.state in ("running", "starting") else None
            return {
                "schema": SCHEMA, "version": VERSION,
                "run": {"id": self.directory.name if self.directory else None,
                        "evidence": str(self.directory) if self.directory else None, "argv": self.argv,
                        "profile": self.profile, "commit": self.source.get("commit"),
                        "dirty": self.source.get("dirty"), "started_at": iso(self.started_epoch),
                        "started_epoch": round(self.started_epoch, 3),
                        "validation_task": os.environ.get("UNIFIED_VALIDATION_TASK")},
                "process": self.identity, "heartbeat_seconds": HEARTBEAT,
                "updated_at": iso(epoch), "updated_epoch": round(epoch, 3),
                "state": self.state, "phase": self.run_phase, "phases": run_phases,
                "plan": self.plan,
                "progress": {"total": total, "completed": states["done"], "running": states["running"],
                             "waiting": states["waiting"], "pending": states["pending"],
                             "stopped": states["stopped"],
                             "percent": round(100.0 * states["done"] / total, 1) if total else 100.0,
                             "counts": counts},
                "scenarios": scenarios,
                "resources": extra,
                "time": {"wall_seconds": round(wall, 1), "scenario_seconds": round(scenario_seconds, 1),
                         "admission_wait_seconds": round(admission_seconds, 1),
                         "parallelism": round(scenario_seconds / max(1.0, now - self.first_scenario_start), 2)
                         if self.first_scenario_start is not None else None},
                "eta": eta,
                "artifacts": self.artifacts,
                "verdict": self.verdict,
            }

    def write(self, force=False):
        if self.path is None:
            return None
        with self.lock:
            now = self.clock()
            if not force and now - self.last_write < self.min_interval:
                return None
            self.last_write = now
            snap = self.snapshot()
            try:
                atomic_write_json(self.path, snap)
            except OSError as error:
                print(f"Progress: status.json not written ({error})", file=sys.stderr, flush=True)
        for listener in list(self.listeners):
            listener(snap)
        return snap

    def start_heartbeat(self, interval=HEARTBEAT):
        def beat():
            while not self.stop_heartbeat.wait(interval):
                self.write(force=True)
        threading.Thread(target=beat, name="acceptance-status-heartbeat", daemon=True).start()

    def close(self, state, exit_code=None, summary=None):
        """Final record: finished, interrupted or failed. Idempotent; the first call wins."""
        with self.lock:
            if self.state not in ("running", "starting"):
                return
            self._close_run_phase("done" if state == "finished" else state)
            for record in self.scenarios.values():
                if record["state"] in ("running", "waiting"):
                    # Running or waiting when the run ended: stopped, never left looking active.
                    record["stopped_in"] = record["phase"]
                    self._scenario_phase(record, None, self.clock())
                    record["state"] = "stopped"
            snap_counts = {v: sum(r["verdict"] == v for r in self.scenarios.values()) for v in VERDICTS}
            not_run = sum(r["state"] != "done" for r in self.scenarios.values())
            self.state = state
            self.verdict = {"exit_code": exit_code, "counts": snap_counts, "not_run": not_run,
                            "passed": exit_code == 0,
                            "summary": summary or f"{state}: " + ", ".join(
                                f"{n} {v}" for v, n in snap_counts.items() if n) + (f", {not_run} not run"
                                                                                    if not_run else "")}
            self.stop_heartbeat.set()
            peak = self.peak_running
        if self.history is not None and state == "finished" and len(self.scenarios) > 1 and peak:
            self.history.append([{"kind": "run", "peak_scenarios": peak, "scenarios": len(self.scenarios),
                                  "host": platform.node(), "profile": self.profile}])
        self.write(force=True)


# ---------------------------------------------------------------- terminal output

STATE_MARK = {"running": "RUN ", "waiting": "WAIT", "pending": "    ", "done": "DONE", "stopped": "STOP"}


def counts_text(counts):
    short = {"PASS": "PASS", "FAIL": "FAIL", "BLOCKED": "BLOCKED", "BLOCKED_RESOURCES": "BLOCKED_RES",
             "RESOURCE_INTERRUPTED": "INTERRUPTED", "NOT_APPLICABLE": "N/A"}
    always = ("PASS", "FAIL", "BLOCKED", "RESOURCE_INTERRUPTED")
    return " ".join(f"{short[v]} {counts.get(v, 0)}" for v in VERDICTS if v in always or counts.get(v))


def eta_text(eta):
    if eta is None:
        return ""
    if eta.get("low_seconds") is None:
        return "ETA unavailable (" + eta.get("basis", "no history") + ")"
    text = f"ETA {duration_range(eta['low_seconds'], eta['high_seconds'])} ({eta['confidence']})"
    if eta.get("resource_wait") == "unknown":
        text += " + unknown resource wait"
    return text


def summary_line(snap):
    """One line for logs and CI: progress, verdicts, activity, time and ETA."""
    p = snap["progress"]
    r = snap.get("resources") or {}
    parts = [f"{p['completed']}/{p['total']} done ({p['percent']:.0f}%)", counts_text(p["counts"]),
             f"running {p['running']}", f"waiting {p['waiting']}", f"pending {p['pending']}"]
    if p.get("stopped"):
        parts.append(f"stopped {p['stopped']}")
    parts += [f"elapsed {duration(snap['time']['wall_seconds'])}"]
    if snap["time"].get("scenario_seconds"):
        parts.append(f"scenario time {duration(snap['time']['scenario_seconds'])}")
    if snap.get("eta"):
        parts.append(eta_text(snap["eta"]))
    parts.append(f"phase {snap['phase'] or snap['state']}")
    if r.get("instances_reserved") is not None:
        parts.append(f"JVMs {r.get('test_jvms', r['instances_reserved'])} live/"
                     f"{r['instances_reserved']} reserved (ceiling {r.get('ceiling', '?')})")
    return "[progress] " + " | ".join(parts)


def _fit(text, width):
    return text if len(text) <= width else text[:max(0, width - 1)] + "~"


def render_block(snap, width, max_rows=8):
    """The live TTY block, adapted to the terminal width. Running scenarios show their phase and duration; waiting
    ones show why; the header separates gameplay from resource waits at a glance."""
    width = max(30, width - 1)
    p = snap["progress"]
    r = snap.get("resources") or {}
    head = (f"Acceptance {p['completed']}/{p['total']} ({p['percent']:.0f}%) | elapsed "
            f"{duration(snap['time']['wall_seconds'])} | {eta_text(snap.get('eta')) or snap['state']}")
    activity = (f"  {counts_text(p['counts'])} | running {p['running']} waiting {p['waiting']} pending "
                f"{p['pending']} | phase {snap['phase'] or snap['state']}")
    if r.get("instances_reserved") is not None:
        activity += f" | JVMs {r.get('test_jvms', '?')}/{r.get('ceiling', '?')}"
    if r.get("pressure") and r["pressure"] != "NORMAL":
        activity += f" | pressure {r['pressure']}"
    lines = [_fit(head, width), _fit(activity, width)]
    active = [s for s in snap["scenarios"] if s["state"] in ("running", "waiting")]
    active.sort(key=lambda s: (s["state"] != "running", s["id"]))
    name_width = min(34, max([len(s["id"]) for s in active] or [10]))
    for s in active[:max_rows]:
        if s["state"] == "running":
            label = PHASE_LABELS.get(s["phase"], s["phase"] or "running")
            detail = f"{label} {duration(s['phase_seconds'])}"
            if s.get("launch"):
                detail += f" (launch {s['launch']})"
            total = f" | {duration(s['active_seconds'])} total"
            if s.get("expected"):
                total += f" of ~{duration(s['expected']['typical'])}"
            line = f"  RUN  {s['id']:<{name_width}} {detail}{total}"
        else:
            line = (f"  WAIT {s['id']:<{name_width}} resources {duration(s['phase_seconds'])}: "
                    f"{s['waiting_reason'] or ''}")
        lines.append(_fit(line, width))
    if len(active) > max_rows:
        lines.append(f"  ... {len(active) - max_rows} more active")
    return lines


class LiveConsole:
    """Replaces sys.stdout on an interactive terminal: ordinary output scrolls above a status block that is redrawn
    in place (at most every `interval` seconds, and after each output line). Only whole lines are written, under one
    lock, so lines from scenario threads never interleave with the block."""

    def __init__(self, stream, tracker, interval=1.0, size=shutil.get_terminal_size):
        self.stream, self.tracker, self.interval, self.size = stream, tracker, interval, size
        self.lock = threading.RLock()
        self.buffer = ""
        self.drawn = 0
        self.snap = None
        self.done = threading.Event()
        self.encoding = getattr(stream, "encoding", "utf-8")

    def _clear(self):
        if self.drawn:
            self.stream.write("\r\x1b[2K" + "\x1b[1A\x1b[2K" * (self.drawn - 1))
            self.drawn = 0

    def _draw(self):
        if self.snap is None or self.done.is_set():
            return
        lines = render_block(self.snap, self.size().columns)
        self.stream.write("\n".join(lines))
        self.drawn = len(lines)
        self.stream.flush()

    def write(self, text):
        with self.lock:
            self.buffer += text
            if "\n" not in self.buffer:
                return len(text)
            complete, self.buffer = self.buffer.rsplit("\n", 1)
            self._clear()
            self.stream.write(complete + "\n")
            self._draw()
        return len(text)

    def flush(self):
        with self.lock:
            self.stream.flush()

    def isatty(self):
        return True

    def fileno(self):
        return self.stream.fileno()

    def update(self, snap):
        with self.lock:
            self.snap = snap

    def start(self):
        def loop():
            while not self.done.wait(self.interval):
                with self.lock:
                    self.snap = self.tracker.snapshot()
                    self._clear()
                    self._draw()
        threading.Thread(target=loop, name="acceptance-live-console", daemon=True).start()

    def stop(self):
        with self.lock:
            self.done.set()
            self._clear()
            if self.buffer:
                self.stream.write(self.buffer + "\n")
                self.buffer = ""
            self.stream.flush()


class LineReporter:
    """Non-interactive output (redirected logs, hosted CI): one summary line every `interval` seconds, no redraws."""

    def __init__(self, tracker, interval=60.0, out=None):
        self.tracker, self.interval = tracker, interval
        self.out = out
        self.done = threading.Event()

    def start(self):
        def loop():
            while not self.done.wait(self.interval):
                print(summary_line(self.tracker.snapshot()), file=self.out or sys.stdout, flush=True)
        threading.Thread(target=loop, name="acceptance-progress-lines", daemon=True).start()

    def stop(self):
        self.done.set()


def progress_mode(requested, stream=None, env=None):
    """live (redrawn block), lines (periodic lines) or off. auto: live on an interactive terminal outside CI with a
    capable TERM, lines otherwise."""
    env = os.environ if env is None else env
    if requested != "auto":
        return requested
    stream = stream or sys.stdout
    interactive = hasattr(stream, "isatty") and stream.isatty()
    if sys.platform == "win32":
        return "lines"  # not every Windows console interprets the cursor sequences the live block uses
    if not interactive or env.get("TERM", "dumb") == "dumb" or any(env.get(v) for v in ("CI", "GITHUB_ACTIONS")):
        return "lines"
    return "live"
