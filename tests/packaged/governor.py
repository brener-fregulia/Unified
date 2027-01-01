#!/usr/bin/env python3
"""AT4 resource governor: resource-aware admission for every repository-owned Minecraft launch.

Shared by the acceptance runner (tests/acceptance/runner.py) and the packaged launcher (tests/packaged/mclaunch.py).
The Gradle and mclaunch instance gate (slot files) stays in force underneath as the hard ceiling (`ceiling`: 6 on the
validated desktop since AT4.1, 3 elsewhere); the governor decides *whether a new scenario may start now*, from what
the host actually has free.

    python3 tests/packaged/governor.py          # print this host's telemetry, policy and decision for one client
    python3 tests/packaged/governor.py ceiling  # the instance ceiling for this host (read by the Gradle gate)
    python3 tests/packaged/governor.py hold --owner T --client 1 [--server 1] --root PID
        # admission for one direct Gradle launch: prints ADMITTED, holds the reservation until stdin closes (AT4.1)

A launch started by a holder of a reservation carries UNIFIED_GOVERNOR_RESERVED in its environment and is not
admitted twice (the runner reserves per scenario; Gradle and mclaunch then skip their own admission).

Design (docs/architecture/autonomous-acceptance.md, "AT4 resource governor"):

- **Telemetry** from what Linux already provides, no new packages: CPU topology (os.cpu_count, /proc/stat
  utilization), memory (/proc/meminfo MemAvailable), swap activity (/proc/vmstat pswpin/pswpout), pressure stall
  information (/proc/pressure/{cpu,memory,io}), and GPU busy and VRAM from the kernel driver (amdgpu sysfs:
  gpu_busy_percent, mem_info_vram_used/total). A value that cannot be read is None and is treated conservatively,
  never as unlimited.
- **Reservations**: each admitted scenario holds a reservation file under a flock in
  $XDG_RUNTIME_DIR/unified-governor-<user>/, so every runner and launcher on the machine sees every other's. A dead
  holder's lock is released by the OS; its file is ignored and cleaned.
- **Costs**: per instance kind (client, server), starting from conservative floors and adapted from measured peaks of
  ordinary functional runs (costs.json beside the reservations, bounded: never below the floor, never above 2x).
- **Headroom for the PO**: a fixed share of CPU, RAM, GPU and VRAM is never offered to tests.
- **Hysteresis**: pressure states NORMAL -> HIGH (stop admitting) -> CRITICAL (stop owned processes). Leaving HIGH
  needs every signal below its lower threshold for `calm_seconds`.
- **Host policy**: the PO's desktop may run up to `ceiling` instances, the PO's laptop up to three on mains power;
  other laptops (a battery), CI, non-Linux and unknown hosts stay at one scenario until their capabilities are validated. A manual --jobs only lowers the limit.

Standard library only; development only.
"""

import getpass
import json
import os
import pathlib
import platform
import sys
import tempfile
import threading
import time

try:
    import fcntl  # Linux and macOS; Windows hosts stay sequential and never take reservations
except ImportError:
    fcntl = None

GIB = 1024 ** 3
# Conservative floors per instance (AT4 initial reservations). Raised, never lowered, by measured peaks.
COST_FLOORS = {
    "client": {"cpu": 2.0, "ram": 3.0 * GIB, "gpu": 15.0, "vram": 1.0 * GIB},
    "server": {"cpu": 1.5, "ram": 2.0 * GIB, "gpu": 0.0, "vram": 0.0},
}
COST_CAP = 2.0  # adapted costs stay within [floor, 2 x floor]
# Hosts whose isolation was validated (AT4 2026-12-14). Ceiling 6 approved by the PO (Q-AT4-1, AT4.1 brief
# 2026-12-14): a hard ceiling, not a target; admission decides how many really run. Elsewhere the ceiling stays 3.
VALIDATED_HOSTS = {"desktop-brener": {"ceiling": 6}}
DEFAULT_CEILING = 3
RESERVED_VARIABLE = "UNIFIED_GOVERNOR_RESERVED"
# Test JVM markers, as the instance gate counts them (Gradle TestLimits, mclaunch MARKERS).
TEST_MARKERS = (b"-Dunified.test.instance=", b"-Dfabric.client.gametest")
CI_VARIABLES = ("CI", "GITHUB_ACTIONS")
# Headroom never offered to tests (the PO's foreground use and games).
RESERVE = {"cpu_fraction": 0.30, "cpu_min": 4.0, "ram_fraction": 0.25, "ram_min": 8 * GIB,
           "gpu": 40.0, "vram_fraction": 0.30}
# A GitHub-hosted runner is a disposable virtual machine: nobody's foreground work to protect, and its 4 cores equal
# cpu_min, so the PO's reserve would refuse every launch forever (BL-SC9). Costs, pressure, the one-scenario limit and
# the instance ceiling still apply there. A self-hosted runner may be somebody's desktop and keeps RESERVE.
HOSTED_RESERVE = {"cpu_fraction": 0.0, "cpu_min": 0.0, "ram_fraction": 0.0, "ram_min": 0,
                  "gpu": 0.0, "vram_fraction": 0.0}
# The PO's laptop during unattended work (PO brief 2027-01-01): 12 threads, 22.9 GiB with an integrated GPU whose memory
# is RAM too. Two clients and a server need 10 GiB, and the PO's reserve of 8 GiB left 9.7. Less is kept for a foreground
# nobody uses then; ceiling, costs and pressure limits stay, and on battery the laptop is sequential with the full RESERVE.
LAPTOP_RESERVE = {"cpu_fraction": 0.15, "cpu_min": 2.0, "ram_fraction": 0.20, "ram_min": 5 * GIB,
                  "gpu": 20.0, "vram_fraction": 0.30}
VALIDATED_LAPTOPS = {"laptop-brener": {"ceiling": DEFAULT_CEILING, "reserve": LAPTOP_RESERVE}}
# Pressure thresholds: (enter HIGH, leave HIGH, enter CRITICAL). PSI values are "some avg10" percentages.
THRESHOLDS = {
    "psi_cpu": (60.0, 35.0, None),
    "psi_memory": (10.0, 3.0, 40.0),
    "psi_io": (40.0, 20.0, None),
    "swap_pages_per_s": (2000.0, 200.0, 20000.0),
    "gpu_busy": (90.0, 70.0, None),
}
CRITICAL_MEM_AVAILABLE = 2 * GIB


def state_directory():
    base = pathlib.Path(os.environ.get("XDG_RUNTIME_DIR") or tempfile.gettempdir())
    user = os.environ.get("USER") or getpass.getuser()  # Windows has no os.getuid
    return base / f"unified-governor-{user}"


# ---------------------------------------------------------------- telemetry

def _read(path):
    try:
        return pathlib.Path(path).read_text()
    except OSError:
        return None


def _cpu_times():
    text = _read("/proc/stat")
    if not text:
        return None
    fields = [int(x) for x in text.splitlines()[0].split()[1:]]
    idle = fields[3] + (fields[4] if len(fields) > 4 else 0)
    return sum(fields), idle


def _psi(kind):
    text = _read(f"/proc/pressure/{kind}")
    if not text:
        return None
    for line in text.splitlines():
        if line.startswith("some"):
            for part in line.split():
                if part.startswith("avg10="):
                    return float(part[6:])
    return None


def _meminfo():
    text = _read("/proc/meminfo")
    if not text:
        return None, None
    values = {}
    for line in text.splitlines():
        key, _, rest = line.partition(":")
        values[key] = int(rest.split()[0]) * 1024
    return values.get("MemTotal"), values.get("MemAvailable")


def _swap_pages():
    text = _read("/proc/vmstat")
    if not text:
        return None
    values = dict(line.split() for line in text.splitlines() if line.startswith(("pswpin", "pswpout")))
    return int(values.get("pswpin", 0)) + int(values.get("pswpout", 0))


def _swap_is_compressed_ram():
    """True when every active swap device is zram: paging there is compressed RAM, not disk I/O, so its rate is no
    pressure signal (memory PSI and MemAvailable still are)."""
    text = _read("/proc/swaps")
    if not text:
        return False
    devices = [line.split()[0] for line in text.splitlines()[1:] if line.strip()]
    return bool(devices) and all(os.path.basename(d).startswith("zram") for d in devices)


def _gpu():
    """(busy %, vram used, vram total, shared) from the first DRM device that reports them (amdgpu); None when unknown.
    An integrated GPU has a small carve-out of its own (often 512 MiB) and takes the rest from system RAM (GTT): when
    the carve-out is below one client's cost the two are one pool, and `shared` makes that memory count as RAM too."""
    for card in sorted(pathlib.Path("/sys/class/drm").glob("card[0-9]")):
        device = card / "device"
        busy = _read(device / "gpu_busy_percent")
        used = _read(device / "mem_info_vram_used")
        total = _read(device / "mem_info_vram_total")
        if busy is not None and total is not None:
            used, total = (int(used) if used else None), int(total)
            gtt_used, gtt_total = _read(device / "mem_info_gtt_used"), _read(device / "mem_info_gtt_total")
            shared = total < COST_FLOORS["client"]["vram"] and None not in (used, gtt_used, gtt_total)
            if shared:
                used, total = used + int(gtt_used), total + int(gtt_total)
            return float(busy), used, total, shared
    return None, None, None, False


def sample(interval=0.5):
    """One telemetry snapshot; every unreadable value is None."""
    first, swap_first = _cpu_times(), _swap_pages()
    time.sleep(interval)
    second, swap_second = _cpu_times(), _swap_pages()
    cpu_busy = None
    if first and second and second[0] > first[0]:
        total, idle = second[0] - first[0], second[1] - first[1]
        cpu_busy = (1.0 - idle / total) * (os.cpu_count() or 1)
    total_ram, available_ram = _meminfo()
    busy, vram_used, vram_total, vram_shared = _gpu()
    swap = None if swap_first is None or swap_second is None else (swap_second - swap_first) / interval
    if swap is not None and _swap_is_compressed_ram():
        swap = None
    return {
        "time": time.time(), "cpus": os.cpu_count(), "cpu_busy": cpu_busy,
        "ram_total": total_ram, "ram_available": available_ram, "swap_pages_per_s": swap,
        "psi_cpu": _psi("cpu"), "psi_memory": _psi("memory"), "psi_io": _psi("io"),
        "gpu_busy": busy, "vram_used": vram_used, "vram_total": vram_total, "vram_shared": vram_shared,
    }


# ---------------------------------------------------------------- host policy

def on_mains():
    """True when a mains adapter reports power."""
    return any((_read(path) or "").strip() == "1" for path in
               pathlib.Path("/sys/class/power_supply").glob("A[CD]*/online"))


def host_policy(env=None, host=None, system=None, battery=None, mains=None):
    """{"ceiling": instances, "scenarios": max concurrent scenarios or None for adaptive, "reason": text}, plus
    "reserve" where the host does not keep the PO's RESERVE (GitHub-hosted runners, the PO's laptop on mains power)."""
    env = os.environ if env is None else env
    host = (platform.node() if host is None else host).split(".")[0]
    system = sys.platform if system is None else system
    if battery is None:
        battery = any(pathlib.Path("/sys/class/power_supply").glob("BAT*"))
    if env.get("GITHUB_ACTIONS") == "true" and env.get("RUNNER_ENVIRONMENT") == "github-hosted":
        return {"ceiling": DEFAULT_CEILING, "scenarios": 1, "reserve": HOSTED_RESERVE,
                "reason": "GitHub-hosted runner: sequential, no foreground reserve"}
    if any(env.get(name) for name in CI_VARIABLES):
        return {"ceiling": DEFAULT_CEILING, "scenarios": 1, "reason": "CI: sequential"}
    if system != "linux":
        return {"ceiling": DEFAULT_CEILING, "scenarios": 1, "reason": f"{system}: sequential (governor validated on Linux only)"}
    laptop = VALIDATED_LAPTOPS.get(host) if battery else None
    if laptop and (on_mains() if mains is None else mains):
        return {"ceiling": laptop["ceiling"], "scenarios": None, "reserve": laptop["reserve"],
                "reason": f"host {host}: laptop on mains power, adaptive admission up to {laptop['ceiling']} instances"}
    if battery:
        return {"ceiling": DEFAULT_CEILING, "scenarios": 1, "reason": f"host {host}: laptop, sequential until validated"}
    known = VALIDATED_HOSTS.get(host)
    if not known:
        return {"ceiling": DEFAULT_CEILING, "scenarios": 1, "reason": f"host {host}: not validated, sequential"}
    return {"ceiling": known["ceiling"], "scenarios": None,
            "reason": f"host {host}: adaptive admission up to {known['ceiling']} instances"}


# ---------------------------------------------------------------- pressure

class Pressure:
    """NORMAL / HIGH / CRITICAL with hysteresis: HIGH is left only after every signal stayed below its lower
    threshold for calm_seconds."""

    def __init__(self, calm_seconds=10.0):
        self.state = "NORMAL"
        self.calm_seconds = calm_seconds
        self.calm_since = None
        self.reasons = []

    def update(self, snapshot, now=None):
        now = time.monotonic() if now is None else now
        high, calm, critical = [], True, []
        for key, (enter, leave, crit) in THRESHOLDS.items():
            value = snapshot.get(key)
            if value is None:
                continue
            if crit is not None and value >= crit:
                critical.append(f"{key}={value:.0f}")
            if value >= enter:
                high.append(f"{key}={value:.0f}")
            if value > leave:
                calm = False
        available = snapshot.get("ram_available")
        if available is not None and available < CRITICAL_MEM_AVAILABLE:
            critical.append(f"ram_available={available / GIB:.1f}GiB")
        if critical:
            self.state, self.reasons, self.calm_since = "CRITICAL", critical, None
        elif high:
            self.state, self.reasons, self.calm_since = "HIGH", high, None
        elif self.state != "NORMAL":
            if not calm:
                self.calm_since = None
            elif self.calm_since is None:
                self.calm_since = now
            elif now - self.calm_since >= self.calm_seconds:
                self.state, self.reasons, self.calm_since = "NORMAL", [], None
        return self.state


# ---------------------------------------------------------------- costs and reservations

def load_costs(directory=None):
    path = (directory or state_directory()) / "costs.json"
    costs = {kind: dict(values) for kind, values in COST_FLOORS.items()}
    try:
        measured = json.loads(path.read_text())
    except (OSError, ValueError):
        return costs
    for kind, values in measured.items():
        for key, value in values.items():
            if kind in costs and key in costs[kind] and isinstance(value, (int, float)):
                floor = COST_FLOORS[kind][key]
                costs[kind][key] = min(max(value, floor), floor * COST_CAP) if floor else 0.0
    return costs


def record_measurement(kind, measured, directory=None):
    """Raises the stored cost of `kind` toward a measured peak (bounded by load_costs). Measurements come from ordinary
    functional runs; this is bookkeeping for admission, not a benchmark."""
    directory = directory or state_directory()
    directory.mkdir(parents=True, exist_ok=True)
    path = directory / "costs.json"
    with open(directory / "costs.lock", "w") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        try:
            stored = json.loads(path.read_text())
        except (OSError, ValueError):
            stored = {}
        entry = stored.setdefault(kind, {})
        for key, value in measured.items():
            if value is None:
                continue
            previous = entry.get(key)
            # Peaks rise at once and decay slowly (0.8 / 0.2), so one light run cannot shrink a reservation.
            entry[key] = value if previous is None or value > previous else 0.8 * previous + 0.2 * value
        tmp = path.with_suffix(".tmp")
        tmp.write_text(json.dumps(stored, indent=1))
        tmp.replace(path)


def demand(instances, costs):
    total = {"cpu": 0.0, "ram": 0.0, "gpu": 0.0, "vram": 0.0}
    for kind, count in instances.items():
        for key in total:
            total[key] += costs[kind][key] * count
    return total


def live_reservations(directory=None):
    """Reservations whose holder still has its lock; stale files are removed."""
    directory = directory or state_directory()
    found = []
    for path in sorted(directory.glob("res-*.json")) if directory.is_dir() else ():
        try:
            handle = path.open("r")
        except OSError:
            continue
        try:
            fcntl.flock(handle, fcntl.LOCK_SH | fcntl.LOCK_NB)
        except BlockingIOError:
            try:
                found.append(json.loads(path.read_text()))
            except (OSError, ValueError):
                pass
        else:
            fcntl.flock(handle, fcntl.LOCK_UN)
            try:
                path.unlink()
            except OSError:
                pass
        finally:
            handle.close()
    return found


def impossible(snapshot, instances, costs, policy):
    """Why this host can never admit `instances`, even when idle, or None. Waiting would only end in a timeout."""
    want = sum(instances.values())
    if want > policy["ceiling"]:
        return f"{want} instances needed, the host's ceiling is {policy['ceiling']}"
    need, share = demand(instances, costs), policy.get("reserve", RESERVE)
    cpus, total = snapshot.get("cpus"), snapshot.get("ram_total")
    if cpus is not None:
        most = cpus - max(share["cpu_min"], cpus * share["cpu_fraction"])
        if most < need["cpu"]:
            return f"CPU: this host has {cpus} cores, {most:.1f} after the reserve, {need['cpu']:.1f} needed"
    if total is not None:
        most = total - max(share["ram_min"], total * share["ram_fraction"])
        if most < need["ram"]:
            return (f"RAM: this host has {total / GIB:.1f} GiB, {most / GIB:.1f} after the reserve, "
                    f"{need['ram'] / GIB:.1f} needed")
    return None


def decide(snapshot, pressure_state, instances, reserved, costs, policy, running_scenarios=0):
    """(admit, reason) for a new scenario needing `instances` ({"client": n, "server": m}) given the live
    reservations of every runner. Pure: unit-tested with synthetic snapshots."""
    if pressure_state != "NORMAL":
        return False, f"pressure {pressure_state}"
    want = sum(instances.values())
    # Every Minecraft JVM counts: reserved instances, plus marked test JVMs no reservation covers (a direct launch
    # from an older checkout, a person's game test run without admission).
    held = sum(sum(r["instances"].values()) for r in reserved) + snapshot.get("unreserved_jvms", 0)
    if held + want > policy["ceiling"]:
        return False, f"instance ceiling {policy['ceiling']} ({held} held)"
    if policy["scenarios"] is not None and running_scenarios >= policy["scenarios"]:
        return False, f"host allows {policy['scenarios']} scenario(s)"
    need = demand(instances, costs)
    share = policy.get("reserve", RESERVE)
    committed = {"cpu": 0.0, "ram": 0.0, "gpu": 0.0, "vram": 0.0}
    for r in reserved:
        for key, value in r["demand"].items():
            committed[key] += value
    # CPU: measured busy cores include running tests; count whichever is larger, their reservation or the load.
    cpus = snapshot.get("cpus")
    busy = snapshot.get("cpu_busy")
    if cpus is None or busy is None:
        if held:
            return False, "CPU telemetry unavailable: one scenario at a time"
    else:
        reserve = max(share["cpu_min"], cpus * share["cpu_fraction"])
        free = cpus - reserve - max(busy, committed["cpu"])
        if free < need["cpu"]:
            return False, f"CPU: {free:.1f} cores free after the PO's reserve, {need['cpu']:.1f} needed"
    total, available = snapshot.get("ram_total"), snapshot.get("ram_available")
    if total is None or available is None:
        if held:
            return False, "memory telemetry unavailable: one scenario at a time"
    else:
        reserve = max(share["ram_min"], total * share["ram_fraction"])
        # Reserved instances still starting have not allocated yet: subtract what their reservation exceeds.
        kinds = ("ram", "vram") if snapshot.get("vram_shared") else ("ram",)  # an integrated GPU's memory is RAM
        starting = sum(r["demand"][k] for r in reserved if not r.get("measured") for k in kinds)
        free, wanted = available - reserve - starting, sum(need[k] for k in kinds)
        if free < wanted:
            return False, f"RAM: {free / GIB:.1f} GiB free after the PO's reserve, {wanted / GIB:.1f} needed"
    if need["gpu"] or need["vram"]:
        gpu, vram_used, vram_total = snapshot.get("gpu_busy"), snapshot.get("vram_used"), snapshot.get("vram_total")
        clients_held = sum(r["instances"].get("client", 0) for r in reserved)
        if gpu is None or vram_total is None or vram_used is None:
            if clients_held:
                return False, "GPU telemetry unavailable: one graphical instance at a time"
        else:
            if 100.0 - share["gpu"] - max(gpu, committed["gpu"]) < need["gpu"]:
                return False, f"GPU {gpu:.0f}% busy: the PO's {share['gpu']:.0f}% headroom would be used"
            free = vram_total * (1 - share["vram_fraction"]) - vram_used - sum(
                r["demand"]["vram"] for r in reserved if not r.get("measured"))
            if free < need["vram"]:
                return False, f"VRAM: {free / GIB:.1f} GiB free after the reserve, {need['vram'] / GIB:.1f} needed"
    return True, "admitted"


class Reservation:
    """A held admission. Keep it for the scenario's lifetime; closing (or the process dying) releases it."""

    def __init__(self, path, handle, record):
        self.path, self.handle, self.record = path, handle, record

    def mark_measured(self):
        self.record["measured"] = True
        self.path.write_text(json.dumps(self.record))

    def close(self):
        if self.handle:
            try:
                self.path.unlink()
            except OSError:
                pass
            self.handle.close()
            self.handle = None


class Governor:
    def __init__(self, policy=None, directory=None, sampler=sample, calm_seconds=10.0, jvms=None):
        self.policy = policy or host_policy()
        self.directory = directory or state_directory()
        self.sampler = sampler
        # The machine's marked test JVMs (None: scan /proc, as every real admission does). Unit tests pass a fixed list
        # so their verdicts do not depend on whether a real acceptance run happens to be holding JVMs (AT4.2).
        self.jvms = jvms
        self.pressure = Pressure(calm_seconds)
        self.last = None

    def observe(self):
        self.last = self.sampler()
        self.pressure.update(self.last)
        return self.last

    def try_admit(self, owner, instances, running_scenarios=0, root=None):
        """A Reservation, or (None, reason). Decided under the machine-wide governor lock."""
        self.directory.mkdir(parents=True, exist_ok=True)
        with open(self.directory / "governor.lock", "w") as lock:
            fcntl.flock(lock, fcntl.LOCK_EX)
            snapshot = self.observe()
            reserved = live_reservations(self.directory)
            jvms = None if self.jvms is None else list(self.jvms())
            snapshot["unreserved_jvms"] = len(unreserved_test_jvms(reserved, jvms))
            costs = load_costs(self.directory)
            ok, reason = decide(snapshot, self.pressure.state, instances, reserved, costs, self.policy,
                                running_scenarios)
            if not ok:
                return None, reason
            # root: the process whose descendants this reservation covers (the holder, or a Gradle build).
            record = {"owner": owner, "pid": os.getpid(), "root": root or os.getpid(), "instances": instances,
                      "demand": demand(instances, costs), "since": time.time(), "measured": False}
            path = self.directory / f"res-{os.getpid()}-{time.monotonic_ns()}.json"
            handle = path.open("w")
            fcntl.flock(handle, fcntl.LOCK_EX)  # held for the reservation's life; readers probe with LOCK_SH|NB
            handle.write(json.dumps(record))
            handle.flush()
            return Reservation(path, handle, record), reason


# ---------------------------------------------------------------- test JVM accounting

def test_jvms():
    """This user's marked test JVMs (never Prism Launcher or an unmarked game)."""
    found = []
    me = os.getuid() if hasattr(os, "getuid") else None
    for entry in pathlib.Path("/proc").glob("[0-9]*"):
        try:
            if me is not None and entry.stat().st_uid != me:
                continue
            argv = (entry / "cmdline").read_bytes()
        except OSError:
            continue
        words = argv.split(b"\0")
        if words and os.path.basename(words[0]).startswith(b"java") and b"prismlauncher" not in argv.lower() \
                and any(marker in argv for marker in TEST_MARKERS):
            found.append(int(entry.name))
    return found


def _parent(pid):
    try:
        return int(pathlib.Path(f"/proc/{pid}/stat").read_text().rsplit(")", 1)[1].split()[1])
    except (OSError, ValueError, IndexError):
        return None


def unreserved_test_jvms(reserved, jvms=None, parent=_parent):
    """Marked test JVMs that descend from no reservation's root."""
    roots = {r.get("root", r.get("pid")) for r in reserved}
    out = []
    for pid in test_jvms() if jvms is None else jvms:
        node, depth = pid, 0
        while node and node not in roots and depth < 64:
            node, depth = parent(node), depth + 1
        if node not in roots:
            out.append(pid)
    return out


def hold(owner, instances, root, wait=1800, out=sys.stdout, stdin=sys.stdin):
    """CLI admission for one launch: wait for a reservation, print ADMITTED, hold it until stdin closes. A launch this
    host can never admit is refused at once instead of waiting (BL-SC9)."""
    policy = host_policy()
    if fcntl is None:
        print("ADMITTED (no reservations on this platform)", file=out, flush=True)
        return 0
    gov = Governor(policy)
    deadline = time.monotonic() + wait
    last = None
    while True:
        running = len(live_reservations(gov.directory))
        reservation, why = gov.try_admit(owner, instances, running, root=root)
        if reservation is not None:
            break
        never = impossible(gov.last, instances, load_costs(gov.directory), gov.policy)
        if never:
            print(f"BLOCKED_RESOURCES this host can never admit it ({never})", file=out, flush=True)
            return 4
        if time.monotonic() > deadline:
            print(f"BLOCKED_RESOURCES not admitted within {wait // 60} minutes ({why})", file=out, flush=True)
            return 4
        if not _alive(root):
            return 5  # the launcher is gone: nothing to admit
        if why != last:
            print(f"WAITING {why}", file=out, flush=True)
            last = why
        time.sleep(2)
    print(f"ADMITTED {reason_text(policy)}", file=out, flush=True)
    follow(reservation, root)
    try:
        stdin.read()  # until the launcher closes the pipe or dies
    finally:
        reservation.close()
    return 0


def follow(reservation, root, poll=2.0):
    """Marks the reservation measured once the games below `root` hold half of an instance's memory floor, as the
    acceptance runner does for its own. Until then a game is still starting, and its whole demand is kept free besides
    what it uses; without the mark that would last until it ends and count its memory twice. The floor, not the learned
    demand: that one also holds the runner's Gradle process (5.3 GiB, where a game alone holds about 2)."""
    enough = 0.5 * sum(COST_FLOORS[kind]["ram"] * count for kind, count in reservation.record["instances"].items())

    def watch():
        while reservation.handle:
            time.sleep(poll)
            if reservation.handle and games_rss(root) >= enough:
                reservation.mark_measured()
                return
    thread = threading.Thread(target=watch, daemon=True)
    thread.start()
    return thread


def games_rss(root):
    """Resident memory of the marked test JVMs below `root`; a Gradle daemon and its workers do not count."""
    page, rss = os.sysconf("SC_PAGE_SIZE"), 0
    for pid in set(test_jvms()) & set(owned_tree(root)):
        rss += int((_read(f"/proc/{pid}/statm") or "0 0").split()[1]) * page
    return rss


def _alive(pid):
    try:
        os.kill(pid, 0)
    except ProcessLookupError:
        return False
    except OSError:
        return True
    return True


def reason_text(policy):
    return policy["reason"]


# ---------------------------------------------------------------- owned process measurement and priority

def owned_tree(root_pid):
    """root_pid and its descendants (Linux /proc)."""
    children = {}
    for d in pathlib.Path("/proc").iterdir():
        if not d.name.isdigit():
            continue
        stat = _read(d / "stat")
        if not stat:
            continue
        ppid = int(stat.rsplit(")", 1)[1].split()[1])
        children.setdefault(ppid, []).append(int(d.name))
    out, stack = [], [root_pid]
    while stack:
        pid = stack.pop()
        out.append(pid)
        stack.extend(children.get(pid, ()))
    return out


def tree_usage(root_pid):
    """(rss bytes, cpu seconds) of an owned process tree."""
    rss = cpu = 0
    tick = os.sysconf("SC_CLK_TCK")
    page = os.sysconf("SC_PAGE_SIZE")
    for pid in owned_tree(root_pid):
        stat = _read(f"/proc/{pid}/stat")
        statm = _read(f"/proc/{pid}/statm")
        if not stat or not statm:
            continue
        fields = stat.rsplit(")", 1)[1].split()
        cpu += (int(fields[11]) + int(fields[12])) / tick
        rss += int(statm.split()[1]) * page
    return rss, cpu


def lower_priority_in_child():
    """preexec_fn for an owned launch (after start_new_session): the new session is its own scheduler autogroup;
    lowering that group's weight and this process's niceness makes the PO's foreground work win contention. Only the
    launched tree is affected; children inherit it. Failure is harmless (the launch proceeds at normal priority)."""
    try:
        os.nice(10)
    except OSError:
        pass
    try:
        pathlib.Path("/proc/self/autogroup").write_text("10")
    except OSError:
        pass


def main(argv=None):
    argv = sys.argv[1:] if argv is None else argv
    if argv[:1] == ["ceiling"]:
        print(host_policy()["ceiling"])
        return 0
    if argv[:1] == ["hold"]:
        import argparse
        parser = argparse.ArgumentParser(prog="governor.py hold")
        parser.add_argument("--owner", required=True)
        parser.add_argument("--client", type=int, default=0)
        parser.add_argument("--server", type=int, default=0)
        parser.add_argument("--root", type=int, default=os.getppid())
        parser.add_argument("--wait", type=int, default=1800)
        a = parser.parse_args(argv[1:])
        wanted = {kind: n for kind, n in (("client", a.client), ("server", a.server)) if n}
        return hold(a.owner, wanted or {"client": 1}, a.root, a.wait)
    governor = Governor()
    snapshot = governor.observe()
    print(json.dumps({"policy": governor.policy, "pressure": governor.pressure.state, "snapshot": snapshot,
                      "costs": load_costs(), "reservations": live_reservations()}, indent=1, default=str))
    reservation, reason = governor.try_admit("probe", {"client": 1})
    print(f"one client now: {'admitted' if reservation else 'refused'} ({reason})")
    if reservation:
        reservation.close()
    return 0


if __name__ == "__main__":
    sys.exit(main())
