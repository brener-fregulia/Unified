#!/usr/bin/env python3
"""Unified client benchmark harness (B0; development only, never in CI runs of the game). Standard library only.

    bench.py fingerprint [--machine ID]                 record the environment (benchmarks/environments/<id>.json)
    bench.py install                                    official installs for B0-B6 under benchmarks/local/instances/
    bench.py fixture [--rebuild]                        world template for workload world-v1 (needs a Gradle run)
    bench.py run --scenarios B0,B3,B5 --repeat 3 --fps unlimited|N [--cold] [--profile] [--campaign NAME]
                 [--no-frames] [--unified-jar PATH]
    bench.py features [--repeat N] [--tasks T,...]      operation latencies from the client game tests' probes
    bench.py compare --a scenario=B3 --b scenario=B5 [--where k=v]... [--metric M] [--phase P]
    bench.py validate [--base-ref REF]                  CSV schema, references and append-only history

Results are appended to benchmarks/results/runs.csv (one row per execution) and measurements.csv (one row per
metric, execution and repetition); bulky raw files (game logs, per-frame MangoHud logs, JFR, GC logs) stay in
benchmarks/local/raw/<run_id>/ and are never committed. Methodology: docs/benchmarks/methodology.md.

Every game launch goes through tests/packaged/mclaunch.py with --benchmark-fps: the launch reserves every test slot
(nothing else may run during a measurement), the FPS override applies to that run only and maxFps:30 is written back
afterwards. Nothing outside benchmarks/local/ is written, except the Gradle run directory of the fixture game test.
"""

import argparse
import csv
import datetime as dt
import hashlib
import json
import math
import os
import pathlib
import platform
import re
import shutil
import signal
import socket
import statistics
import subprocess
import sys
import time
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parent.parent
BENCH = ROOT / "benchmarks"
LOCAL = BENCH / "local"
RESULTS = BENCH / "results"
WORKLOADS = BENCH / "workloads"
sys.path.insert(0, str(ROOT / "tests" / "packaged"))
import mclaunch  # noqa: E402

SCHEMA_VERSION = "1"          # CSV schema of runs.csv / measurements.csv
HARNESS_VERSION = "1.2.0"     # this script's measurement logic (1.1.0, R2.4: --no-frames, --unified-jar, stacks;
                              # 1.2.0, B1: SCENARIO@ARTIFACT, CPU frequency samples)
WORKLOAD = "world-v1"
WORKLOAD_VERSION = "1"
FEATURE_WORKLOAD = "feature-probes-v1"
FEATURE_WORKLOAD_VERSION = "1"
WORLD_NAME = "unified-bench-world-v1"
RENDER_SIZE = (1280, 720)
HEAP = "4G"
RENDER_DISTANCE = 12
SIMULATION_DISTANCE = 12
PHASES = ("static", "rotate", "path", "entities", "newchunks")
PHASE_TICKS = {"static": 400, "rotate": 399, "path": 399, "entities": 380, "newchunks": 399}
STATUSES = ("ok", "failed", "interrupted", "timeout", "profiled", "invalid")

RUN_FIELDS = [
    "run_id", "timestamp_utc", "benchmark_schema_version", "benchmark_version", "machine_id", "environment_id",
    "git_commit", "artifact_sha256", "minecraft_version", "unified_version", "loader", "loader_version", "scenario",
    "workload", "workload_version", "graphics_backend", "display_resolution", "render_resolution", "render_distance",
    "simulation_distance", "fps_cap", "vsync", "java_version", "heap_limit_mib", "power_source", "status", "notes",
    # Additional reproducibility fields (docs/benchmarks/methodology.md §8):
    "campaign", "cache_state", "mod_set", "feature_config", "fixture_id", "git_dirty", "power_profile",
    "world_seed", "fixture_minecraft_version",
]
MEASUREMENT_FIELDS = ["run_id", "repetition", "phase", "metric", "value", "unit", "sample_count", "notes"]
CORRECTION_FIELDS = ["timestamp_utc", "run_id", "field", "old_value", "new_value", "reason"]

# Metric direction for comparisons: +1 higher is better, -1 lower is better, 0 informational.
DIRECTION = [
    (re.compile(r"^render\.fps"), 1), (re.compile(r"^server\.tps$"), 1),
    (re.compile(r"^(render\.frametime|server\.mspt|startup\.|world\.|shutdown\.|gc\.pause|gc\.count|heap\.|"
                r"process\.rss|cpu\.process|jvm\.alloc|feature\.)"), -1),
]

# Startup milestones in the game log (first match wins), measured from the process start.
MILESTONES = {
    "startup.first_log": re.compile(r"."),
    "startup.mods_resolved": re.compile(r"^Loading \d+ mods:"),               # Fabric Loader, after discovery
    "startup.window_created": re.compile(r"^Backend library: "),               # vanilla, render device ready
    "startup.client_ready": re.compile(r"^Starting integrated minecraft server version"),  # end of initial load
}
LOG_LINE = re.compile(r"^\[(\d{13})\] \[([^\]]*)\] \(([^)]*)\) (.*)$")
UNIFIED_INIT = re.compile(r"Unified initialized: components \[.*\] in (\d+) ms")
GC_LINE = re.compile(r"^\[(\d+)ms\] GC\(\d+\) (Pause [A-Za-z ()]+?) (\d+)M->(\d+)M\((\d+)M\) ([\d.,]+)ms")


# ---------------------------------------------------------------------------------------------------- utilities

def now_utc():
    return dt.datetime.now(dt.timezone.utc)


def iso(t):
    return t.astimezone(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.%fZ")[:-4] + "Z"


def sh(cmd, check=False, **kw):
    try:
        return subprocess.run(cmd, capture_output=True, text=True, check=check, **kw).stdout
    except (OSError, subprocess.CalledProcessError):
        return ""


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def tree_hash(root):
    """SHA-256 over relative paths and contents, in sorted order (fixture identity)."""
    h = hashlib.sha256()
    for p in sorted(x for x in pathlib.Path(root).rglob("*") if x.is_file()):
        h.update(str(p.relative_to(root)).encode() + b"\0")
        h.update(sha256(p).encode())
    return h.hexdigest()


def read_file(path, default=None):
    try:
        return pathlib.Path(path).read_text().strip()
    except OSError:
        return default


def percentile(sorted_values, p):
    """Nearest-rank percentile (p in 0..100) of an already sorted list."""
    if not sorted_values:
        return None
    k = max(1, math.ceil(p / 100 * len(sorted_values)))
    return sorted_values[min(k, len(sorted_values)) - 1]


def load_scenarios():
    return json.loads((BENCH / "scenarios.json").read_text())


def git(*args):
    return sh(["git", "-C", str(ROOT), *args]).strip()


def download(url, sha1, dest_dir):
    dest = pathlib.Path(dest_dir) / pathlib.Path(url.replace("%2B", "+")).name
    if not dest.exists() or mclaunch.sha1_of(dest) != sha1:
        mclaunch.fetch(url, dest, sha1)
    return dest


# ---------------------------------------------------------------------------------------------------- environment

def hwmon(name, sensor):
    for d in pathlib.Path("/sys/class/hwmon").glob("hwmon*"):
        if read_file(d / "name") == name:
            v = read_file(d / sensor)
            return int(v) / 1000 if v and v.lstrip("-").isdigit() else None
    return None


def power_source():
    for d in pathlib.Path("/sys/class/power_supply").glob("*"):
        if read_file(d / "type") == "Mains":
            return "ac" if read_file(d / "online") == "1" else "battery"
    return "unavailable"


def volatile_state():
    """Things that change between runs (recorded per run, not in the environment fingerprint)."""
    load1 = os.getloadavg()[0]
    return {
        "power_source": power_source(),
        "battery_percent": read_file(next(iter(pathlib.Path("/sys/class/power_supply").glob("BAT*/capacity")), "")),
        "cpu_governor": read_file("/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor", "unavailable"),
        "power_profile": sh(["powerprofilesctl", "get"]).strip() or "unavailable",
        "loadavg_1m": load1,
        "cpu_temp_c": hwmon("k10temp", "temp1_input"),
        "gpu_temp_c": hwmon("amdgpu", "temp1_input"),
        "cpu_mhz": cpu_mhz(),
    }


def cpu_mhz():
    """Mean current frequency over all logical CPUs (/proc/cpuinfo), or None (B1)."""
    values = [float(v) for v in re.findall(r"^cpu MHz\s*:\s*([\d.]+)", read_file("/proc/cpuinfo", "") or "", re.M)]
    return sum(values) / len(values) if values else None


def java_info(java):
    out = sh([java, "-XshowSettings:properties", "-version"], check=False) + subprocess.run(
        [java, "-XshowSettings:properties", "-version"], capture_output=True, text=True).stderr
    props = dict(re.findall(r"^\s+(java\.vendor|java\.runtime\.version|java\.vm\.name|java\.home) = (.*)$", out, re.M))
    return {"vendor": props.get("java.vendor", "unavailable"), "version": props.get("java.runtime.version",
            "unavailable"), "vm": props.get("java.vm.name", "unavailable"), "home": props.get("java.home", "")}


def fingerprint(machine, java):
    """Read-only inspection of the benchmark environment. Machine-specific identifiers (host name, serial numbers,
    machine-id, user names) are never recorded: the machine is identified by its reference profile name."""
    cpu = sh(["lscpu"], env={**os.environ, "LC_ALL": "C"})
    lscpu = dict(re.findall(r"^([^:]+):\s+(.*)$", cpu, re.M))
    glx = sh(["glxinfo", "-B"])
    vk = sh(["vulkaninfo", "--summary"])
    mem_kib = int(re.search(r"MemTotal:\s+(\d+)", read_file("/proc/meminfo", "")).group(1))
    os_release = dict(re.findall(r'^(\w+)="?([^"\n]*)"?$', read_file("/etc/os-release", ""), re.M))
    disks = [l.split(None, 3) for l in sh(["lsblk", "-d", "-n", "-o", "NAME,ROTA,TRAN,MODEL"]).splitlines()]
    outputs = re.findall(r"Output: \d+ (\S+).*?Modes:.*?(\d+x\d+@[\d.]+)\*", re.sub(r"\x1b\[[0-9;]*m", "",
                         sh(["kscreen-doctor", "-o"])), re.S)
    j = java_info(java)
    env = {
        "machine_id": machine,
        "cpu": {"model": lscpu.get("Model name", "unavailable"),
                "cores": int(lscpu.get("Core(s) per socket", 0)) * int(lscpu.get("Socket(s)", 1)),
                "threads": int(lscpu.get("CPU(s)", 0)), "max_mhz": lscpu.get("CPU max MHz", "unavailable")},
        "gpu": {"renderer": (re.search(r"OpenGL renderer string: (.*)", glx) or [None, "unavailable"])[1],
                "opengl": (re.search(r"OpenGL core profile version string: (.*)", glx) or [None, "unavailable"])[1],
                "vulkan_api": (re.search(r"apiVersion\s+=\s+(\S+)", vk) or [None, "unavailable"])[1],
                "vulkan_driver": (re.search(r"driverInfo\s+=\s+(.*)", vk) or [None, "unavailable"])[1],
                "vulkan_device": (re.search(r"deviceName\s+=\s+(.*)", vk) or [None, "unavailable"])[1],
                "dedicated_vram_mib": int(read_file(next(iter(pathlib.Path("/sys/class/drm").glob(
                    "card*/device/mem_info_vram_total")), ""), "0") or 0) // (1 << 20) or "unavailable"},
        "memory": {"total_gib": round(mem_kib / (1 << 20), 1),
                   "topology": "unavailable (needs root: dmidecode)", "speed": "unavailable (needs root: dmidecode)"},
        "storage": [{"device": d[0], "type": ("hdd" if d[1] == "1" else "ssd"), "transport": d[2] if len(d) > 2
                     else "", "model": d[3] if len(d) > 3 else ""} for d in disks if d and not d[0].startswith(
                     ("zram", "loop"))],
        "os": {"name": os_release.get("PRETTY_NAME", "unavailable"), "kernel": platform.release(),
               "session": os.environ.get("XDG_SESSION_TYPE", "unavailable"),
               "desktop": os.environ.get("XDG_CURRENT_DESKTOP", "unavailable")},
        "display": {"outputs": [{"name": n, "mode": m} for n, m in outputs] or "unavailable"},
        "java": {"vendor": j["vendor"], "version": j["version"], "vm": j["vm"]},
        "tools": {"mangohud": sh(["mangohud", "--version"]).strip() or "unavailable",
                  "mesa": (re.search(r"Mesa ([\d.]+\S*)", glx) or [None, "unavailable"])[1]},
    }
    canonical = json.dumps(env, sort_keys=True, separators=(",", ":"))
    env_id = machine + "-" + hashlib.sha256(canonical.encode()).hexdigest()[:10]
    path = BENCH / "environments" / f"{env_id}.json"
    if not path.exists():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps({"environment_id": env_id, "recorded_utc": iso(now_utc()), **env}, indent=2) + "\n")
    return env_id, env


# ---------------------------------------------------------------------------------------------------- installs

def instance_dir(scenario):
    return LOCAL / "instances" / scenario


def base_dir(loader):
    return LOCAL / "instances" / f"_{loader}"


def install(args):
    cfg = load_scenarios()
    mc = cfg["minecraft_version"]
    downloads = LOCAL / "downloads"
    downloads.mkdir(parents=True, exist_ok=True)
    vanilla = base_dir("vanilla")
    vanilla.mkdir(parents=True, exist_ok=True)
    version = mclaunch.merged(vanilla, mc)
    root = version["root"]
    mclaunch.fetch(root["downloads"]["client"]["url"], vanilla / "versions" / mc / f"{mc}.jar",
                   root["downloads"]["client"]["sha1"])
    mclaunch.libraries(vanilla, version)
    cache = args.asset_cache if args.asset_cache and pathlib.Path(args.asset_cache).is_dir() else None
    index, linked, fetched = mclaunch.assets(vanilla, version, cache)
    print(f"vanilla {mc}: assets {index} ({linked} linked, {fetched} downloaded)")
    fabric = base_dir("fabric")
    if not (fabric / "versions" / f"fabric-loader-{cfg['artifacts']['fabric_loader']['version']}-{mc}").is_dir():
        shutil.rmtree(fabric, ignore_errors=True)
        subprocess.run(["cp", "-al", str(vanilla), str(fabric)], check=True)
        (fabric / "launcher_profiles.json").write_text('{"profiles":{}}\n')
        installer = download(cfg["artifacts"]["fabric_installer"]["url"], cfg["artifacts"]["fabric_installer"]["sha1"],
                             downloads)
        subprocess.run([args.java, "-jar", str(installer), "client", "-dir", str(fabric), "-mcversion", mc, "-loader",
                        cfg["artifacts"]["fabric_loader"]["version"], "-noprofile"], check=True)
    for key in ("fabric_api", "fabric_language_kotlin"):
        a = cfg["artifacts"][key]
        download(a["url"], a["sha1"], downloads)
    for name, sc in cfg["scenarios"].items():
        target = instance_dir(name)
        if not target.is_dir():
            # Hard links share the read-only install (libraries, assets, versions); each game directory is its own.
            subprocess.run(["cp", "-al", str(base_dir(sc["loader"])), str(target)], check=True)
        print(f"{name}: {target}")


def version_id(cfg, sc):
    mc = cfg["minecraft_version"]
    return mc if sc["loader"] == "vanilla" else f"fabric-loader-{cfg['artifacts']['fabric_loader']['version']}-{mc}"


UNIFIED_JAR_OVERRIDE = None  # run --unified-jar: measure that artifact instead of dist/ (e.g. a saved earlier build)


ARTIFACTS = LOCAL / "artifacts"  # saved Unified builds: artifacts/<sha256>/unified-client-*.jar (B1; never committed)


def load_builds():
    return json.loads((BENCH / "unified-builds.json").read_text())["builds"]


def resolve_artifact(ref, scenario, sc):
    """SCENARIO@REF (B1): REF is a milestone of unified-builds.json (R2.2) or a SHA-256 prefix. The JAR comes from
    benchmarks/local/artifacts/<sha256>/, is verified by hash, and must suit the scenario's mods."""
    builds = load_builds()
    hits = [h for h, b in builds.items() if b["milestone"] == ref or h.startswith(ref.lower())]
    if len(hits) != 1:
        raise SystemExit(f"{scenario}@{ref}: {len(hits)} registered builds match (benchmarks/unified-builds.json)")
    digest = hits[0]
    jars = sorted((ARTIFACTS / digest).glob("unified-client-*.jar"))
    if len(jars) != 1 or sha256(jars[0]) != digest:
        raise SystemExit(f"{scenario}@{ref}: no verified JAR in {ARTIFACTS / digest}")
    if "unified" not in sc["mods"]:
        raise SystemExit(f"{scenario}@{ref}: scenario has no Unified mod")
    if "fabric-language-kotlin" in builds[digest]["requires"] and "fabric_language_kotlin" not in sc["mods"]:
        raise SystemExit(f"{scenario}@{ref}: build {builds[digest]['milestone']} needs Fabric Language Kotlin")
    return str(jars[0])


def unified_jar():
    if UNIFIED_JAR_OVERRIDE:
        jar = pathlib.Path(UNIFIED_JAR_OVERRIDE)
        if not jar.is_file() or not jar.name.startswith("unified-client-"):
            raise SystemExit(f"--unified-jar must name a unified-client-*.jar: {jar}")
        return jar
    jars = sorted((ROOT / "dist").glob("unified-client-*.jar"))
    if len(jars) != 1:
        raise SystemExit("expected exactly one dist/unified-client-*.jar: run ./gradlew collectJars first")
    return jars[0]


# ---------------------------------------------------------------------------------------------------- fixture

def fixture_template():
    return LOCAL / "fixtures" / WORKLOAD


def fixture_props():
    text = read_file(fixture_template() / "fixture.properties", "") or ""
    return dict(l.split("=", 1) for l in text.splitlines() if "=" in l)


def fixture(args):
    out = fixture_template()
    if out.is_dir() and not args.rebuild:
        print(f"fixture exists: {out} ({read_file(out / 'fixture_id')})")
        return
    produced = ROOT / "client/fabric/build/run-gametest-benchfixture/unified-bench-fixture"
    if args.rebuild or not produced.is_dir():
        subprocess.run([str(ROOT / "gradlew"), "-p", str(ROOT), ":client:fabric:runGameTestBenchfixture"], check=True)
    props = dict(l.split("=", 1) for l in (produced / "fixture.properties").read_text().splitlines() if "=" in l)
    shutil.rmtree(out, ignore_errors=True)
    world = out / WORLD_NAME
    shutil.copytree(produced / "world", world)
    pack = world / "datapacks" / "ubench"
    shutil.copytree(WORKLOADS / WORKLOAD / "datapack", pack)
    camera_y = str(int(props["origin_surface_y"]) + 20)
    for f in pack.rglob("*.mcfunction"):
        f.write_text(f.read_text().replace("@CAMERA_Y@", camera_y))
    # 144 still pigs in a 12 x 12 grid, 6..28 blocks south-east of the camera, standing on the surface.
    lines = ["# Generated by bench.py (workload world-v1): 144 still, silent, invulnerable pigs."]
    for x in range(6, 30, 2):
        for z in range(6, 30, 2):
            lines.append(f"execute positioned {x}.5 0 {z}.5 positioned over motion_blocking run summon minecraft:pig "
                         "~ ~ ~ {NoAI:1b,Silent:1b,Invulnerable:1b,PersistenceRequired:1b,Tags:[\"ubench\"]}")
    (pack / "data/ubench/function/summon.mcfunction").write_text("\n".join(lines) + "\n")
    (out / "fixture.properties").write_text((produced / "fixture.properties").read_text() + f"camera_y={camera_y}\n")
    fid = tree_hash(world)[:16]
    (out / "fixture_id").write_text(fid + "\n")
    print(f"fixture {fid}: {world}")


# ---------------------------------------------------------------------------------------------------- one run

OPTIONS = """version:5023
onboardAccessibility:false
tutorialStep:none
joinedFirstServer:true
skipMultiplayerWarning:true
pauseOnLostFocus:false
narrator:0
soundCategory_master:0.0
fullscreen:false
enableVsync:false
renderDistance:{rd}
simulationDistance:{sd}
preferredGraphicsBackend:"opengl"
inactivityFpsLimit:"minimized"
guiScale:0
realmsNotifications:false
"""

MANGOHUD = """no_display
output_folder={out}
log_interval=0
control=unified-bench-%p
fps_limit=0
vsync=1
gl_vsync=0
gpu_stats
cpu_stats
cpu_temp
gpu_temp
gpu_core_clock
vram
ram
procmem
"""


def unified_configs(game, mode, cfg):
    shutil.rmtree(game / "config", ignore_errors=True)
    if mode in (None, "default"):
        return
    on = mode == "all-enabled"
    feats = cfg["unified_features"]
    for module in ("qol_unified", "unified_optimizations"):
        d = game / "config" / module
        d.mkdir(parents=True)
        body = {"schemaVersion": 1, "features": {f: {"enabled": on} for f in feats[module]}}
        (d / "config.json").write_text(json.dumps(body, indent=2) + "\n")
    d = game / "config" / "unified_settings"
    d.mkdir(parents=True)
    (d / "config.json").write_text(json.dumps({"schemaVersion": 1, "experimental_features_enabled": on}, indent=2)
                                   + "\n")


def prepare_game(name, sc, cfg, cold):
    game = instance_dir(name)
    if not game.is_dir():
        raise SystemExit(f"no instance for {name}: run 'bench.py install'")
    for d in ("mods", "saves", "logs", "crash-reports", "debug", "screenshots"):
        shutil.rmtree(game / d, ignore_errors=True)
    for f in ("launch.log", "options.txt", "servers.dat", "usercache.json"):
        (game / f).unlink(missing_ok=True)
    if cold:
        shutil.rmtree(game / "shader-cache", ignore_errors=True)
    (game / "mods").mkdir()
    mods = {}
    for m in sc["mods"]:
        if m == "unified":
            jar = unified_jar()
            mods["unified_client"] = jar.name.removeprefix("unified-client-").removesuffix(".jar")
        else:
            a = cfg["artifacts"][m]
            jar = download(a["url"], a["sha1"], LOCAL / "downloads")
            mods[m] = a["version"]
        shutil.copy2(jar, game / "mods" / jar.name)
    unified_configs(game, sc["unified_config"], cfg)
    template = fixture_template() / WORLD_NAME
    if not template.is_dir():
        raise SystemExit("no world fixture: run 'bench.py fixture'")
    shutil.copytree(template, game / "saves" / WORLD_NAME)
    (game / "options.txt").write_text(OPTIONS.format(rd=RENDER_DISTANCE, sd=SIMULATION_DISTANCE))
    return game, mods


class LogTail:
    def __init__(self, path):
        self.path, self.pos, self.buf = path, 0, ""

    def lines(self):
        try:
            with open(self.path, errors="replace") as f:
                f.seek(self.pos)
                data = f.read()
                self.pos = f.tell()
        except OSError:
            return []
        self.buf += data
        *complete, self.buf = self.buf.split("\n")
        return complete


class MangoControl:
    """MangoHud's control socket (option control=unified-bench-%p): start/stop per-frame logging per phase."""

    def __init__(self, pid):
        self.name, self.sock = f"\0unified-bench-{pid}", None

    def connect(self, deadline_s=30):
        end = time.monotonic() + deadline_s
        while time.monotonic() < end:
            try:
                s = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
                s.connect(self.name)
                s.settimeout(0.5)
                try:
                    s.recv(4096)  # greeting
                except socket.timeout:
                    pass
                self.sock = s
                return True
            except OSError:
                time.sleep(0.2)
        return False

    def logging(self, on):
        if not self.sock:
            return False
        self.sock.sendall(b":logging=1;" if on else b":logging=0;")
        if on:
            return True
        self.sock.settimeout(10)
        data = b""
        try:
            while b"LoggingFinished" not in data:
                chunk = self.sock.recv(4096)
                if not chunk:
                    break
                data += chunk
        except socket.timeout:
            return False
        return True


def proc_cpu_seconds(pid):
    try:
        stat = pathlib.Path(f"/proc/{pid}/stat").read_text()
        fields = stat[stat.rindex(")") + 2:].split()
        return (int(fields[11]) + int(fields[12])) / os.sysconf("SC_CLK_TCK")
    except (OSError, ValueError, IndexError):
        return None


def proc_status_mib(pid, key):
    m = re.search(rf"^{key}:\s+(\d+) kB", read_file(f"/proc/{pid}/status", "") or "", re.M)
    return int(m.group(1)) / 1024 if m else None


def proc_start_epoch_ms(pid):
    stat = pathlib.Path(f"/proc/{pid}/stat").read_text()
    start_ticks = int(stat[stat.rindex(")") + 2:].split()[19])
    btime = int(re.search(r"^btime (\d+)", pathlib.Path("/proc/stat").read_text(), re.M).group(1))
    return (btime + start_ticks / os.sysconf("SC_CLK_TCK")) * 1000


def run_one(name, cfg, opts, rep, campaign, env_id, env, cold):
    sc = cfg["scenarios"][name]
    started = now_utc()
    run_id = f"{started.strftime('%Y%m%dT%H%M%SZ')}-{opts.machine}-{name}-{WORKLOAD}"
    raw = LOCAL / "raw" / run_id
    raw.mkdir(parents=True)
    game, mods = prepare_game(name, sc, cfg, cold)
    before = volatile_state()
    fps = mclaunch.benchmark_fps(opts.fps)
    mango_conf = raw / "mangohud.conf"
    if not opts.no_frames:
        mango_conf.write_text(MANGOHUD.format(out=raw / "mangohud"))
        (raw / "mangohud").mkdir()
    jvm = [f"-Xms{HEAP}", f"-Xmx{HEAP}", f"-Dlog4j.configurationFile={WORKLOADS / 'log4j2-bench.xml'}",
           f"-Xlog:gc:file={raw / 'gc.log'}:uptimemillis"]
    pid_file = raw / "game.pid"
    cmd = [sys.executable, "-I", str(ROOT / "tests/packaged/mclaunch.py"), "--instance", str(game), "--version",
           version_id(cfg, sc), "--java", opts.java, "--username", "UnifiedBench", "--timeout", str(opts.timeout),
           "--benchmark-fps", str(opts.fps), "--pid-file", str(pid_file),
           "--env", f"MESA_SHADER_CACHE_DIR={game / 'shader-cache'}",
           "--game-arg=--quickPlaySingleplayer", f"--game-arg={WORLD_NAME}",
           f"--game-arg=--width", f"--game-arg={RENDER_SIZE[0]}", "--game-arg=--height", f"--game-arg={RENDER_SIZE[1]}"]
    if not opts.no_frames:
        cmd[cmd.index("--pid-file"):cmd.index("--pid-file")] = [
            "--wrapper", "mangohud", "--env", f"MANGOHUD_CONFIGFILE={mango_conf}", "--env", "MANGOHUD_DLSYM=1"]
    cmd += [f"--jvm-arg={a}" for a in jvm]
    if opts.kwin_output and mclaunch.kwin_available():
        cmd += ["--kwin-output", opts.kwin_output, "--keep-above"]
    env_vars = {k: v for k, v in os.environ.items() if k not in ("MANGOHUD_CONFIG", "MANGOHUD", "LD_PRELOAD")}
    print(f"[{name} r{rep}{' cold' if cold else ''}] {run_id}", flush=True)
    launcher = subprocess.Popen(cmd, stdout=open(raw / "mclaunch.out", "w"), stderr=subprocess.STDOUT, env=env_vars)
    events, marks, samples = {}, {}, {}
    phase_cpu, phase_rss, notes = {}, {}, []
    status, pid, tail, mango = "ok", None, None, None
    if opts.no_frames:
        notes.append("--no-frames: no MangoHud, so no frame-time or FPS metrics (BL-B6); startup, memory, GC and CPU "
                     "metrics as usual")
    mile = dict(MILESTONES)
    jfr = raw / "bench.jfr"
    close_at = exit_at = None
    try:
        deadline = time.monotonic() + opts.timeout
        while launcher.poll() is None:
            if time.monotonic() > deadline:
                status = "timeout"
                break
            if pid is None and pid_file.exists():
                pid = int(pid_file.read_text())
                start_ms = proc_start_epoch_ms(pid)
                tail = LogTail(game / "launch.log")
                mango = None if opts.no_frames else MangoControl(pid)
            if tail is None:
                time.sleep(0.05)
                continue
            for line in tail.lines():
                m = LOG_LINE.match(line)
                if not m:
                    continue
                t, msg = int(m.group(1)), m.group(4)
                for key, rx in list(mile.items()):
                    if rx.search(msg):
                        events[key] = t
                        del mile[key]
                u = UNIFIED_INIT.search(msg)
                if u:
                    samples["startup.unified_component_init"] = float(u.group(1))
                if "[CHAT] ubench " in msg:
                    word = msg.split("[CHAT] ubench ", 1)[1].strip()
                    marks[word] = t
                    if word == "ready":
                        events["world.ready"] = t
                        samples["jvm.classes_loaded_ready"] = loaded_classes(pid)
                        start_jfr(pid, opts, jfr)
                        if mango and not mango.connect():
                            notes.append("MangoHud control socket unavailable: no frame data")
                    elif word.startswith("begin "):
                        ph = word[6:]
                        phase_cpu[ph] = [proc_cpu_seconds(pid)]
                        if mango:
                            mango.logging(True)
                    elif word.startswith("end "):
                        ph = word[4:]
                        if mango:
                            mango.logging(False)
                        phase_cpu.setdefault(ph, [None]).append(proc_cpu_seconds(pid))
                        phase_rss[ph] = proc_status_mib(pid, "VmRSS")
                        if mango:
                            collect_mangohud(raw, ph)
                    elif word == "done":
                        samples["process.rss_peak"] = proc_status_mib(pid, "VmHWM")
                        stop_jfr(pid, jfr)
                        close_at = time.time() * 1000
                        if not mclaunch.kwin_close(game, pid):
                            notes.append("window close unavailable (no KWin): SIGTERM")
                            os.kill(pid, signal.SIGTERM)
            if close_at and pid and not pathlib.Path(f"/proc/{pid}").exists() and exit_at is None:
                exit_at = time.time() * 1000
            time.sleep(0.02)
        if close_at and exit_at is None:
            exit_at = time.time() * 1000
    except KeyboardInterrupt:
        status = "interrupted"
        raise
    finally:
        if launcher.poll() is None:
            launcher.send_signal(signal.SIGINT)  # mclaunch stops the game on interruption
            try:
                launcher.wait(timeout=60)
            except subprocess.TimeoutExpired:
                launcher.kill()
        code = launcher.wait()
        after = volatile_state()
        if status == "ok" and ("done" not in marks or code not in (0,)):
            status = "failed" if code != 124 else "timeout"
            notes.append(f"launcher exit {code}; markers seen: {sorted(marks)}")
        shutil.copy2(game / "launch.log", raw / "launch.log") if (game / "launch.log").exists() else None
        rows = analyze(raw, start_ms if pid else None, events, marks, samples, phase_cpu, phase_rss, close_at,
                       exit_at, before, after, jfr)
        if opts.profile and status == "ok":
            status = "profiled"
        unified = mods.get("unified_client", "")
        run = {
            "run_id": run_id, "timestamp_utc": iso(started), "benchmark_schema_version": SCHEMA_VERSION,
            "benchmark_version": HARNESS_VERSION, "machine_id": opts.machine, "environment_id": env_id,
            "git_commit": git("rev-parse", "HEAD"), "artifact_sha256": sha256(unified_jar()) if unified else "",
            "minecraft_version": cfg["minecraft_version"], "unified_version": unified, "loader": sc["loader"],
            "loader_version": "" if sc["loader"] == "vanilla" else cfg["artifacts"]["fabric_loader"]["version"],
            "scenario": name, "workload": WORKLOAD, "workload_version": WORKLOAD_VERSION,
            "graphics_backend": detect_backend(raw / "launch.log"),
            "display_resolution": display_mode(env), "render_resolution": f"{RENDER_SIZE[0]}x{RENDER_SIZE[1]}",
            "render_distance": RENDER_DISTANCE, "simulation_distance": SIMULATION_DISTANCE,
            "fps_cap": "unlimited" if fps == mclaunch.UNLIMITED_FPS else fps, "vsync": "off",
            "java_version": env["java"]["version"], "heap_limit_mib": 4096, "power_source": before["power_source"],
            "status": status, "notes": "; ".join([f"stack={sc.get('stack', '')}"] + artifact_note(unified) + notes), "campaign": campaign,
            "cache_state": "cold" if cold else "warm", "mod_set": ";".join(f"{k}={v}" for k, v in sorted(mods.items())),
            "feature_config": sc["unified_config"] or "", "fixture_id": read_file(fixture_template() / "fixture_id"),
            "git_dirty": "yes" if git("status", "--porcelain", "--", "client", "libs") else "no",
            "power_profile": f"{before['power_profile']}/{before['cpu_governor']}",
            "world_seed": fixture_props().get("seed", ""),
            "fixture_minecraft_version": fixture_props().get("minecraft", ""),
        }
        append_csv(RESULTS / "runs.csv", RUN_FIELDS, [run])
        append_csv(RESULTS / "measurements.csv", MEASUREMENT_FIELDS,
                   [{"run_id": run_id, "repetition": 1, **r} for r in rows])
        print(f"  -> {status}; {len(rows)} measurements; raw files in {raw}", flush=True)
    return status


def artifact_note(unified):
    """Which registered Unified build a run measured (B1), e.g. 'unified=R2.2 dd87fdffd4c9 kotlin-classes'."""
    if not unified:
        return []
    digest = sha256(unified_jar())
    b = load_builds().get(digest)
    return [f"unified={b['milestone']} {digest[:12]} {b['kind']}" if b else f"unified=unregistered {digest[:12]}"]


def display_mode(env):
    outs = env.get("display", {}).get("outputs")
    return outs[0]["mode"].split("@")[0] if isinstance(outs, list) and outs else "unavailable"


def detect_backend(log):
    text = read_file(log, "") or ""
    m = re.search(r"Backend library: (.*)", text)
    gl = re.search(r"(OpenGL|Vulkan)", m.group(1)) if m else None
    return gl.group(1).lower() if gl else ("opengl" if "GL" in (m.group(1) if m else "") else "unavailable")


def loaded_classes(pid):
    """HotSpot performance counters: classes currently loaded (loaded - unloaded), or None (R2.4)."""
    text = sh(["jcmd", str(pid), "PerfCounter.print"]) or ""
    counters = dict(re.findall(r"^(java\.cls\.(?:loaded|unloaded)Classes)=(\d+)$", text, re.M))
    if "java.cls.loadedClasses" not in counters:
        return None
    return int(counters["java.cls.loadedClasses"]) - int(counters.get("java.cls.unloadedClasses", 0))


def start_jfr(pid, opts, jfr):
    settings = WORKLOADS / ("profile.jfc" if opts.profile else "bench.jfc")
    sh(["jcmd", str(pid), "JFR.start", "name=ubench", f"settings={settings}", f"filename={jfr}"])


def stop_jfr(pid, jfr):
    sh(["jcmd", str(pid), "JFR.stop", "name=ubench", f"filename={jfr}"])


def collect_mangohud(raw, phase):
    out = raw / "mangohud"
    logs = sorted((p for p in out.glob("*.csv") if not p.name.endswith("_summary.csv") and not
                   p.name.startswith("phase-")), key=lambda p: p.stat().st_mtime)
    if logs:
        logs[-1].rename(out / f"phase-{phase}.csv")
    for s in out.glob("*_summary.csv"):
        s.unlink()


# ---------------------------------------------------------------------------------------------------- analysis

def mangohud_frames(path):
    rows = []
    with open(path, newline="") as f:
        lines = f.read().splitlines()
    try:
        start = next(i for i, l in enumerate(lines) if l.startswith("fps,frametime"))
    except StopIteration:
        return rows
    for r in csv.DictReader(lines[start:]):
        try:
            rows.append({k: float(v) for k, v in r.items() if v not in (None, "")})
        except ValueError:
            continue
    return rows


def frame_metrics(frames):
    ft = sorted(r["frametime"] for r in frames if r.get("frametime", 0) > 0)
    if not ft:
        return []
    n, total = len(ft), sum(ft)
    worst = ft[-max(1, n // 100):]  # the slowest 1 % of frames
    out = [
        ("render.frames", n, "count"),
        ("render.fps_avg", 1000 * n / total, "fps"),
        ("render.fps_median", 1000 / statistics.median(ft), "fps"),
        ("render.fps_1pct_low", 1000 / statistics.fmean(worst), "fps"),
        ("render.frametime_p50", percentile(ft, 50), "ms"),
        ("render.frametime_p95", percentile(ft, 95), "ms"),
        ("render.frametime_p99", percentile(ft, 99), "ms"),
        ("render.frametime_p999", percentile(ft, 99.9), "ms"),
        ("render.frametime_max", ft[-1], "ms"),
        ("render.frametime_stdev", statistics.pstdev(ft), "ms"),
    ]
    for key, metric, unit, fn in (("gpu_load", "gpu.load_avg", "%", statistics.fmean),
                                  ("cpu_load", "cpu.system_load_avg", "%", statistics.fmean),
                                  ("gpu_vram_used", "gpu.vram_used_max", "MiB", max),
                                  ("gpu_core_clock", "gpu.core_clock_avg", "MHz", statistics.fmean),
                                  ("cpu_temp", "env.cpu_temp_max", "C", max),
                                  ("gpu_temp", "env.gpu_temp_max", "C", max)):
        vals = [r[key] for r in frames if key in r]
        if vals and not (key.endswith("temp") and max(vals) <= 0):
            v = fn(vals) * (1024 if key == "gpu_vram_used" else 1)
            out.append((metric, v, unit))
    return out


def gc_events(path, start_ms):
    out = []
    for line in (read_file(path, "") or "").splitlines():
        m = GC_LINE.match(line)
        if m:
            out.append({"t": start_ms + int(m.group(1)), "kind": m.group(2), "after_mib": int(m.group(4)),
                        "pause_ms": float(m.group(6).replace(",", "."))})  # JVM locale may use ","
    return out


def iso_duration_ms(text):
    """JFR prints durations as ISO-8601 (PT0.024052902S, PT1M2.5S)."""
    m = re.fullmatch(r"PT(?:(\d+)H)?(?:(\d+)M)?(?:([\d.]+)S)?", text or "")
    if not m:
        return None
    h, mi, sec = (float(x) if x else 0.0 for x in m.groups())
    return (h * 3600 + mi * 60 + sec) * 1000


def jfr_events(path):
    if not pathlib.Path(path).exists() or not shutil.which("jfr"):
        return []
    text = sh(["jfr", "print", "--json", "--events",
               "minecraft.ServerTickTime,jdk.ThreadAllocationStatistics,jdk.CPULoad", str(path)])
    try:
        events = json.loads(text)["recording"]["events"]
    except (ValueError, KeyError):
        return []
    out = []
    for e in events:
        v = e.get("values", {})
        stamp = v.get("startTime", "")
        m = re.match(r"(.*T\d\d:\d\d:\d\d)(\.\d+)?(.*)$", stamp)
        if not m:
            continue
        frac = (m.group(2) or ".0")[:7]
        t = dt.datetime.fromisoformat(m.group(1) + frac + (m.group(3) or "")).timestamp() * 1000
        out.append({"type": e["type"], "t": t, "v": v})
    return out


def analyze(raw, start_ms, events, marks, samples, phase_cpu, phase_rss, close_at, exit_at, before, after, jfr):
    rows = []

    def add(phase, metric, value, unit, n=1, note=""):
        if value is None or (isinstance(value, float) and not math.isfinite(value)):
            return
        rows.append({"phase": phase, "metric": metric, "value": round(value, 4) if isinstance(value, float) else value,
                     "unit": unit, "sample_count": n, "notes": note})

    add("run", "env.cpu_mhz_start", before.get("cpu_mhz"), "MHz", note="mean of all logical CPUs, /proc/cpuinfo")
    add("run", "env.cpu_mhz_end", after.get("cpu_mhz"), "MHz", note="mean of all logical CPUs, /proc/cpuinfo")
    for key in ("loadavg_1m", "cpu_temp_c", "gpu_temp_c"):
        add("run", f"env.{key.removesuffix('_c')}_start", before.get(key), "C" if key.endswith("_c") else "load")
        add("run", f"env.{key.removesuffix('_c')}_end", after.get(key), "C" if key.endswith("_c") else "load")
    if start_ms is None:
        return rows
    for key, t in events.items():
        if key.startswith("startup.") or key == "world.ready":
            add("startup", key if key != "world.ready" else "world.ready", t - start_ms, "ms",
                note="from process start")
    if "startup.client_ready" in events and "world.ready" in events:
        add("world", "world.load", events["world.ready"] - events["startup.client_ready"], "ms",
            note="integrated server start to player in world")
    if "startup.unified_component_init" in samples:
        add("startup", "startup.unified_component_init", samples["startup.unified_component_init"], "ms",
            note="self-reported by Unified")
    if close_at and exit_at:
        add("shutdown", "shutdown.close_to_exit", exit_at - close_at, "ms", note="window close to process exit")
    add("run", "process.rss_peak", samples.get("process.rss_peak"), "MiB", note="VmHWM before closing")
    add("startup", "jvm.classes_loaded_ready", samples.get("jvm.classes_loaded_ready"), "count",
        note="java.cls.loadedClasses - unloadedClasses (jcmd PerfCounter.print) when the world is ready")
    gcs = gc_events(raw / "gc.log", start_ms)
    jfr_ev = jfr_events(jfr)
    windows = {"startup": (start_ms, events.get("startup.client_ready") or events.get("world.ready"))}
    for ph in PHASES:
        if f"begin {ph}" in marks and f"end {ph}" in marks:
            windows[ph] = (marks[f"begin {ph}"], marks[f"end {ph}"])
    for ph, (a, b) in windows.items():
        if not a or not b or b <= a:
            continue
        g = [e for e in gcs if a <= e["t"] < b]
        pauses = [e["pause_ms"] for e in g]
        add(ph, "gc.count", len(g), "count")
        add(ph, "gc.pause_total", sum(pauses), "ms", len(pauses))
        if pauses:
            add(ph, "gc.pause_max", max(pauses), "ms", len(pauses))
            add(ph, "heap.after_gc_max", max(e["after_mib"] for e in g), "MiB", len(g))
        if ph == "startup":
            continue
        secs = (b - a) / 1000
        add(ph, "phase.duration", secs * 1000, "ms")
        add(ph, "server.tps", PHASE_TICKS[ph] / secs, "ticks/s", note="workload ticks / wall time between markers")
        cpu = phase_cpu.get(ph, [])
        if len(cpu) == 2 and None not in cpu:
            add(ph, "cpu.process_cores", (cpu[1] - cpu[0]) / secs, "cores", note="(utime+stime) / wall time")
        add(ph, "process.rss", phase_rss.get(ph), "MiB", note="VmRSS at phase end")
        ticks = [iso_duration_ms(e["v"].get("averageTickDuration")) for e in jfr_ev
                 if e["type"] == "minecraft.ServerTickTime" and a <= e["t"] < b]
        ticks = [x for x in ticks if x is not None]
        if ticks:
            s = sorted(ticks)
            add(ph, "server.mspt_avg", statistics.fmean(s), "ms", len(s), "JFR per-second averages")
            add(ph, "server.mspt_p95", percentile(s, 95), "ms", len(s), "JFR per-second averages")
            add(ph, "server.mspt_max", s[-1], "ms", len(s), "JFR per-second averages")
        alloc = {}
        for e in jfr_ev:
            if e["type"] == "jdk.ThreadAllocationStatistics" and a - 1500 <= e["t"] <= b + 1500:
                tid = (e["v"].get("thread") or {}).get("javaThreadId")
                alloc.setdefault(tid, []).append((e["t"], e["v"]["allocated"]))
        total = 0
        for series in alloc.values():
            inside = [x for x in series if a <= x[0] <= b]
            if len(inside) >= 2:
                total += inside[-1][1] - inside[0][1]
        if total > 0:
            add(ph, "jvm.alloc_rate", total / (1 << 20) / secs, "MiB/s", len(alloc),
                "JFR ThreadAllocationStatistics, threads alive across the phase")
        frames_csv = raw / "mangohud" / f"phase-{ph}.csv"
        if frames_csv.exists():
            for metric, value, unit in frame_metrics(mangohud_frames(frames_csv)):
                add(ph, metric, value, unit, note="MangoHud per-frame log")
    return rows


# ---------------------------------------------------------------------------------------------------- CSV storage

def append_csv(path, fields, rows):
    new = not path.exists() or path.stat().st_size == 0
    path.parent.mkdir(parents=True, exist_ok=True)
    with open(path, "a", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=fields, lineterminator="\n")
        if new:
            w.writeheader()
        for r in rows:
            w.writerow({k: r.get(k, "") for k in fields})


def read_csv(path):
    if not path.exists():
        return []
    with open(path, newline="", encoding="utf-8") as f:
        return list(csv.DictReader(f))


def load_runs():
    runs = {r["run_id"]: r for r in read_csv(RESULTS / "runs.csv")}
    for c in read_csv(RESULTS / "corrections.csv"):  # explicit, dated corrections; the original rows stay
        if c["run_id"] in runs and c["field"] in RUN_FIELDS:
            runs[c["run_id"]][c["field"]] = c["new_value"]
    return runs


# ---------------------------------------------------------------------------------------------------- run campaign

def run(args):
    global UNIFIED_JAR_OVERRIDE
    cfg = load_scenarios()
    names = [s.strip() for s in args.scenarios.split(",") if s.strip()]
    jars = {}  # B1: SCENARIO@ARTIFACT entries measure a registered saved build; the scenario id stays SCENARIO
    for n in names:
        scenario, _, ref = n.partition("@")
        if scenario not in cfg["scenarios"]:
            raise SystemExit(f"unknown scenario {scenario}")
        if ref:
            jars[n] = resolve_artifact(ref, scenario, cfg["scenarios"][scenario])
        elif "unified" in cfg["scenarios"][scenario]["mods"]:
            jars[n] = UNIFIED_JAR_OVERRIDE or str(unified_jar())
    env_id, env = fingerprint(args.machine, args.java)
    campaign = args.campaign or f"{now_utc().strftime('%Y%m%d')}-{args.machine}-{WORKLOAD}"
    print(f"environment {env_id}; campaign {campaign}; fps cap {args.fps}", flush=True)
    rounds = []
    if args.cold:
        rounds.append(("cold", names))
    for r in range(args.repeat):
        k = r % len(names)  # rotate the order each round so no configuration is always first
        rounds.append(("warm", names[k:] + names[:k]))
    results = []
    for i, (kind, order) in enumerate(rounds):
        for n in order:
            UNIFIED_JAR_OVERRIDE = jars.get(n, UNIFIED_JAR_OVERRIDE)
            results.append((n, kind, run_one(n.partition("@")[0], cfg, args, i, campaign, env_id, env, kind == "cold")))
            time.sleep(args.pause)
    print("\n".join(f"{n} {k}: {s}" for n, k, s in results))


# ---------------------------------------------------------------------------------------------------- features

PROBES = {
    # Existing game-test probes (client/fabric devFixtures); names and units as logged.
    "runGameTestEnhancedstats": [
        (re.compile(r"\[enhancedstats\] performance: 3,000 rows prepared in ([\d.]+) ms; sort by value ([\d.]+) ms; "
                    r"search ([\d.]+) ms; reading the real counter \((\d+) rows\) ([\d.]+) ms"),
         [(1, "feature.enhanced_statistics.prepare_3000_rows", "ms"),
          (2, "feature.enhanced_statistics.sort_by_value_3000_rows", "ms"),
          (3, "feature.enhanced_statistics.search_3000_rows", "ms"),
          (5, "feature.enhanced_statistics.read_counter", "ms")]),
    ],
    "runGameTestInventorysearch": [
        (re.compile(r"\[inventorysearch\] performance, (\d+) slots: cold index median ([\d.]+) µs \(best ([\d.]+) µs\); "
                    r"unchanged per-tick refresh ([\d.]+) µs; query \(fold \+ match\) ([\d.]+) µs"),
         [(2, "feature.inventory_search.index_cold_median", "us"),
          (3, "feature.inventory_search.index_cold_best", "us"),
          (4, "feature.inventory_search.unchanged_tick_refresh", "us"),
          (5, "feature.inventory_search.query_fold_match", "us")]),
    ],
    "runGameTestInventorytabs": [
        (re.compile(r"\[inventorytabs\] (\d+) switches, mean ([\d.]+) ticks from click to the new screen"),
         [(2, "feature.inventory_tabs.switch_ticks", "ticks")]),
    ],    # Focused Settings probe (R2.3; BL-B5 Settings part): its own scenario, medians of repeated real operations.
    "runGameTestSettingsbench": [
        (re.compile(r"\[settings\] performance: preferences load median ([\d.]+) µs; preferences write median "
                    r"([\d.]+) µs; workspace open median ([\d.]+) µs; navigation median ([\d.]+) µs; search median "
                    r"([\d.]+) µs; apply median ([\d.]+) µs"),
         [(1, "feature.settings.preferences_load", "us"),
          (2, "feature.settings.preferences_write", "us"),
          (3, "feature.settings.workspace_open", "us"),
          (4, "feature.settings.navigation", "us"),
          (5, "feature.settings.search", "us"),
          (6, "feature.settings.apply", "us")]),
    ],
}


def features(args):
    env_id, env = fingerprint(args.machine, args.java)
    campaign = args.campaign or f"{now_utc().strftime('%Y%m%d')}-{args.machine}-{FEATURE_WORKLOAD}"
    tasks = args.tasks.split(",") if args.tasks else list(PROBES)
    unknown = [t for t in tasks if t not in PROBES]
    if unknown:
        sys.exit(f"unknown probe task(s) {', '.join(unknown)}; known: {', '.join(PROBES)}")
    for task in tasks:
        probes = PROBES[task]
        for rep in range(1, args.repeat + 1):
            started = now_utc()
            run_id = f"{started.strftime('%Y%m%dT%H%M%SZ')}-{args.machine}-dev-{FEATURE_WORKLOAD}-{task}"
            proc = subprocess.run([str(ROOT / "gradlew"), "-p", str(ROOT), f":client:fabric:{task}", "--rerun"],
                                  capture_output=True, text=True)
            text = proc.stdout + proc.stderr
            raw = LOCAL / "raw" / run_id
            raw.mkdir(parents=True, exist_ok=True)
            (raw / "gradle.log").write_text(text)
            rows = []
            for rx, fields in probes:
                m = rx.search(text)
                if not m:
                    continue
                for group, metric, unit in fields:
                    value = float(m.group(group))
                    rows.append({"run_id": run_id, "repetition": rep, "phase": "operation", "metric": metric,
                                 "value": value, "unit": unit, "sample_count": 1, "notes": f"game test {task} probe"})
            status = "ok" if proc.returncode == 0 and rows else "failed"
            # R2.4: which Kotlin runtime the development client loaded, from Fabric's own mod list in the log.
            flk = re.search(r"^\s+- fabric-language-kotlin (\S+)", text, re.M)
            mod_set = "development classpath;" + (f"fabric_language_kotlin={flk.group(1)}" if flk
                                                   else "no Kotlin runtime")
            append_csv(RESULTS / "runs.csv", RUN_FIELDS, [{
                "run_id": run_id, "timestamp_utc": iso(started), "benchmark_schema_version": SCHEMA_VERSION,
                "benchmark_version": HARNESS_VERSION, "machine_id": args.machine, "environment_id": env_id,
                "git_commit": git("rev-parse", "HEAD"), "artifact_sha256": "", "minecraft_version": "26.3",
                "unified_version": "dev", "loader": "fabric-dev", "loader_version": "0.20.1", "scenario": "dev-gametest",
                "workload": FEATURE_WORKLOAD, "workload_version": FEATURE_WORKLOAD_VERSION,
                "graphics_backend": "opengl", "display_resolution": display_mode(env), "render_resolution": "",
                "render_distance": "", "simulation_distance": "", "fps_cap": 30, "vsync": "",
                "java_version": env["java"]["version"], "heap_limit_mib": "", "power_source": power_source(),
                "status": status, "notes": f"Loom development run {task} (30 FPS cap, single run)",
                "campaign": campaign, "cache_state": "warm", "mod_set": mod_set,
                "feature_config": "game-test seed", "fixture_id": "", "git_dirty": "yes" if git(
                    "status", "--porcelain", "--", "client", "libs") else "no",
                "power_profile": f"{volatile_state()['power_profile']}/{volatile_state()['cpu_governor']}"}])
            append_csv(RESULTS / "measurements.csv", MEASUREMENT_FIELDS, rows)
            print(f"{task} #{rep}: {status} ({len(rows)} measurements)", flush=True)


# ---------------------------------------------------------------------------------------------------- compare

CONTEXT = ["machine_id", "environment_id", "minecraft_version", "workload", "workload_version", "graphics_backend",
           "render_resolution", "render_distance", "simulation_distance", "fps_cap", "java_version", "fixture_id",
           "cache_state", "power_source", "power_profile"]


def parse_filters(items):
    out = {}
    for item in items or []:
        key, _, value = item.partition("=")
        out.setdefault(key, set()).update(value.split(","))
    return out


def matches(run, filters):
    return all(run.get(k, "") in v for k, v in filters.items())


def direction(metric):
    for rx, d in DIRECTION:
        if rx.search(metric):
            return d
    return 0


def compare(args):
    runs = load_runs()
    meas = read_csv(RESULTS / "measurements.csv")
    where, fa, fb = parse_filters(args.where), parse_filters(args.a), parse_filters(args.b)
    ok = {"ok", "profiled"} if args.include_profiled else {"ok"}
    side = {}
    for label, f in (("A", fa), ("B", fb)):
        side[label] = {rid: r for rid, r in runs.items() if r["status"] in ok and matches(r, where) and matches(r, f)}
    if not side["A"] or not side["B"]:
        raise SystemExit(f"no runs: A={len(side['A'])} B={len(side['B'])}")
    differing = [k for k in CONTEXT if {r[k] for r in side["A"].values()} != {r[k] for r in side["B"].values()}
                 and k not in fa and k not in fb]
    values = {}
    for m in meas:
        for label in ("A", "B"):
            if m["run_id"] in side[label]:
                if args.metric and not re.search(args.metric, m["metric"]):
                    continue
                if args.phase and m["phase"] != args.phase:
                    continue
                key = (m["phase"], m["metric"], m["unit"])
                values.setdefault(key, {"A": {}, "B": {}})[label].setdefault(m["run_id"], []).append(float(m["value"]))
    print(f"A: {len(side['A'])} runs {dict((k, sorted(v)) for k, v in fa.items())}   "
          f"B: {len(side['B'])} runs {dict((k, sorted(v)) for k, v in fb.items())}")
    if differing:
        print("NOT DIRECTLY COMPARABLE, context differs in: " + ", ".join(
            f"{k} (A={sorted({r[k] for r in side['A'].values()})}, B={sorted({r[k] for r in side['B'].values()})})"
            for k in differing))
    header = f"{'phase':<10} {'metric':<44} {'unit':<7} {'nA':>3} {'meanA':>10} {'sdA':>8} {'nB':>3} {'meanB':>10} " \
             f"{'sdB':>8} {'diff':>10} {'diff%':>8}  verdict"
    print(header)
    print("-" * len(header))
    for (phase, metric, unit), sides in sorted(values.items()):
        a = [statistics.fmean(v) for v in sides["A"].values()]  # one value per run (repetitions averaged)
        b = [statistics.fmean(v) for v in sides["B"].values()]
        if not a or not b:
            continue
        ma, mb = statistics.fmean(a), statistics.fmean(b)
        sa = statistics.stdev(a) if len(a) > 1 else float("nan")
        sb = statistics.stdev(b) if len(b) > 1 else float("nan")
        diff = mb - ma
        pct = diff / ma * 100 if ma else float("nan")
        verdict = verdict_for(metric, a, b, diff, differing)
        print(f"{phase:<10} {metric:<44} {unit:<7} {len(a):>3} {ma:>10.3f} {sa:>8.3f} {len(b):>3} {mb:>10.3f} "
              f"{sb:>8.3f} {diff:>+10.3f} {pct:>+7.2f}%  {verdict}")


def verdict_for(metric, a, b, diff, differing):
    if differing:
        return "not comparable"
    if len(a) < 3 or len(b) < 3:
        return "inconclusive (n<3)"
    se = math.sqrt(statistics.variance(a) / len(a) + statistics.variance(b) / len(b))
    if se == 0 or abs(diff) <= 2 * se:
        return "inconclusive (within noise)"
    d = direction(metric)
    if d == 0:
        return "different"
    return "improvement" if diff * d > 0 else "possible regression"


# ---------------------------------------------------------------------------------------------------- validate

def validate(args):
    errors = []
    files = {"runs.csv": RUN_FIELDS, "measurements.csv": MEASUREMENT_FIELDS, "corrections.csv": CORRECTION_FIELDS}
    data = {}
    for name, fields in files.items():
        path = RESULTS / name
        if not path.exists():
            errors.append(f"{name}: missing")
            continue
        raw = path.read_bytes()
        try:
            raw.decode("utf-8")
        except UnicodeDecodeError:
            errors.append(f"{name}: not UTF-8")
        with open(path, newline="", encoding="utf-8") as f:
            reader = csv.reader(f)
            header = next(reader, [])
            if header != fields:
                errors.append(f"{name}: header {header} != {fields}")
            rows = list(reader)
        for i, r in enumerate(rows, 2):
            if len(r) != len(fields):
                errors.append(f"{name}:{i}: {len(r)} fields, expected {len(fields)}")
        data[name] = [dict(zip(fields, r)) for r in rows]
        if args.base_ref:
            old = subprocess.run(["git", "-C", str(ROOT), "show", f"{args.base_ref}:benchmarks/results/{name}"],
                                 capture_output=True)
            if old.returncode == 0 and not raw.startswith(old.stdout):
                errors.append(f"{name}: history rewritten since {args.base_ref} (results are append-only; record "
                              "corrections in corrections.csv)")
    runs = data.get("runs.csv", [])
    ids = [r["run_id"] for r in runs]
    for dup in {i for i in ids if ids.count(i) > 1}:
        errors.append(f"runs.csv: duplicate run_id {dup}")
    known = set(ids)
    for r in runs:
        try:
            dt.datetime.strptime(r["timestamp_utc"], "%Y-%m-%dT%H:%M:%S.%fZ")
        except ValueError:
            errors.append(f"runs.csv: {r['run_id']}: timestamp_utc not ISO 8601 UTC")
        if r["status"] not in STATUSES:
            errors.append(f"runs.csv: {r['run_id']}: status {r['status']!r}")
        if r["benchmark_schema_version"] != SCHEMA_VERSION:
            errors.append(f"runs.csv: {r['run_id']}: schema {r['benchmark_schema_version']}")
    units = {}
    for i, m in enumerate(data.get("measurements.csv", []), 2):
        if m["run_id"] not in known:
            errors.append(f"measurements.csv:{i}: unknown run_id {m['run_id']}")
        try:
            v = float(m["value"])
            if not math.isfinite(v):
                raise ValueError
        except ValueError:
            errors.append(f"measurements.csv:{i}: value {m['value']!r} is not a finite number (unavailable metrics "
                          "are omitted, never zero or empty)")
        if not re.fullmatch(r"[a-z0-9_]+(\.[a-z0-9_]+)+", m["metric"]):
            errors.append(f"measurements.csv:{i}: metric name {m['metric']!r}")
        units.setdefault(m["metric"], set()).add(m["unit"])
    for metric, u in units.items():
        if len(u) > 1:
            errors.append(f"measurements.csv: metric {metric} has several units {sorted(u)}")
    for c in data.get("corrections.csv", []):
        if c["run_id"] not in known:
            errors.append(f"corrections.csv: unknown run_id {c['run_id']}")
        if not c["reason"].strip():
            errors.append(f"corrections.csv: {c['run_id']}: a correction needs a reason")
    for p in sorted((BENCH / "environments").glob("*.json")) + sorted((BENCH / "profiles").glob("*.json")):
        try:
            json.loads(p.read_text())
        except ValueError as e:
            errors.append(f"{p.relative_to(ROOT)}: {e}")
    known_envs = {p.stem for p in (BENCH / "environments").glob("*.json")}
    known_machines = {p.stem for p in (BENCH / "profiles").glob("*.json")}
    for r in runs:
        if r["environment_id"] not in known_envs:
            errors.append(f"runs.csv: {r['run_id']}: environment {r['environment_id']} has no JSON")
        if r["machine_id"] not in known_machines:
            errors.append(f"runs.csv: {r['run_id']}: machine {r['machine_id']} has no profile")
    print("\n".join(errors) if errors else f"ok: {len(runs)} runs, {len(data.get('measurements.csv', []))} "
          "measurements")
    return 1 if errors else 0


# ---------------------------------------------------------------------------------------------------- CLI

def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--machine", default="mobile-reference", help="reference machine profile (benchmarks/profiles)")
    p.add_argument("--java", default=shutil.which("java") or "java")
    sub = p.add_subparsers(dest="cmd", required=True)
    sub.add_parser("fingerprint")
    i = sub.add_parser("install")
    i.add_argument("--asset-cache", default=str(pathlib.Path.home() / ".gradle/caches/fabric-loom/assets"))
    f = sub.add_parser("fixture")
    f.add_argument("--rebuild", action="store_true")
    r = sub.add_parser("run")
    r.add_argument("--scenarios", default="B0,B1,B2,B3,B4,B5,B6")
    r.add_argument("--repeat", type=int, default=3)
    r.add_argument("--fps", default="unlimited", help="benchmark FPS cap: 10..260 or 'unlimited' (explicit opt-in)")
    r.add_argument("--cold", action="store_true", help="first a cold round (fresh shader cache) not counted as warm")
    r.add_argument("--profile", action="store_true", help="JFR method sampling (results marked 'profiled')")
    r.add_argument("--campaign")
    r.add_argument("--timeout", type=int, default=900)
    r.add_argument("--pause", type=float, default=20, help="seconds between runs (cool-down)")
    r.add_argument("--kwin-output", default="eDP-1", help="KDE output for the game window ('' to disable)")
    r.add_argument("--no-frames", action="store_true",
                   help="run without MangoHud (not installed): no frame metrics, the rest as usual (BL-B6)")
    r.add_argument("--unified-jar", help="measure this unified-client-*.jar instead of dist/ (its SHA-256 is recorded)")
    fe = sub.add_parser("features")
    fe.add_argument("--repeat", type=int, default=3)
    fe.add_argument("--campaign")
    fe.add_argument("--tasks", help="comma-separated probe tasks (default: all), e.g. runGameTestSettingsbench")
    c = sub.add_parser("compare")
    c.add_argument("--a", action="append", required=True, metavar="FIELD=VALUE[,VALUE]")
    c.add_argument("--b", action="append", required=True, metavar="FIELD=VALUE[,VALUE]")
    c.add_argument("--where", action="append", metavar="FIELD=VALUE[,VALUE]",
                   help="filter both sides (machine_id, minecraft_version, git_commit, unified_version, workload, "
                        "scenario, graphics_backend, fps_cap, ...)")
    c.add_argument("--metric", help="regular expression on metric names")
    c.add_argument("--phase")
    c.add_argument("--include-profiled", action="store_true")
    v = sub.add_parser("validate")
    v.add_argument("--base-ref", help="git ref whose CSV rows must be an unchanged prefix (append-only check)")
    a = p.parse_args()
    if a.cmd == "fingerprint":
        env_id, env = fingerprint(a.machine, a.java)
        print(env_id)
        print(json.dumps({**env, "volatile": volatile_state()}, indent=2))
    elif a.cmd == "install":
        install(a)
    elif a.cmd == "fixture":
        fixture(a)
    elif a.cmd == "run":
        global UNIFIED_JAR_OVERRIDE
        UNIFIED_JAR_OVERRIDE = a.unified_jar
        run(a)
    elif a.cmd == "features":
        features(a)
    elif a.cmd == "compare":
        compare(a)
    elif a.cmd == "validate":
        return validate(a)
    return 0


if __name__ == "__main__":
    sys.exit(main())
