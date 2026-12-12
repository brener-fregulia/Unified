#!/usr/bin/env python3
"""MV1 anchor proof driver: one packaged client run of the probe on one Minecraft target and loader.

    python3 tests/acceptance/runner.py --suite mv1 --online

TARGET is a catalog prefix of ../gradle.properties (mc26_4, mc1_21_11); LOADER is fabric or neoforge. The game is
installed with the loader's official installer (headless, no licence accepted) into targets/run/<target>-<loader>/
(ignored by Git), launched by tests/packaged/mclaunch.py (machine-wide gate, maxFps:30, KWin placement, timeout),
offline, with the probe JAR built by `../gradlew -p targets build` as its only mod. Nothing touches ~/.minecraft, a
launcher or a world: the probe works on the title screen and closes the game.

Checks (verdict on the last stdout line; exit 0 PASS, 1 FAIL, 3 BLOCKED):
  * the loader started the probe through its packaged entry point, on the expected Minecraft release;
  * the production configuration service loaded a seeded config/qol_unified/config.json and saved one change while
    keeping unknown fields, an unregistered feature and a sound id the release may not have (contract C4-C6);
  * Sound Control's factor was applied through the volume Mixin (mapping-sensitive: remapped on Fabric 1.21.11);
  * the game used the null OpenAL device (silent), after runner preflight (ALSOFT_DRIVERS=null).
Standard library only.
"""

import argparse
import hashlib
import json
import os
import pathlib
import shutil
import subprocess
import sys
import urllib.request

HERE = pathlib.Path(__file__).resolve().parent
TARGETS = HERE.parent
ROOT = TARGETS.parent
MCLAUNCH = ROOT / "tests/packaged/mclaunch.py"
JDK21 = pathlib.Path.home() / ".cache/unified/jdks/extract"
NULL_DEVICES = ("No Output", "OpenAL Soft on No Output")
SEED = {
    "schemaVersion": 1,
    "futureTopLevel": {"from": "mv1-seed"},
    "features": {
        "sound_control": {"settings": {"event_rules": {
            "minecraft:ui.button.click": {"volume": 40, "muted": False},
            "minecraft:block.future_sound.hit": {"volume": 5, "muted": True, "futureField": 1},
        }}},
        "modern_only_feature": {"enabled": True, "settings": {"size": 7}},
    },
}


class Blocked(Exception):
    pass


def catalog():
    values = {}
    for line in (TARGETS / "gradle.properties").read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line and not line.startswith("#") and "=" in line:
            key, _, value = line.partition("=")
            values[key.strip()] = value.strip()
    return values


def fetch(url, dest, sha1, online):
    if dest.is_file() and hashlib.sha1(dest.read_bytes()).hexdigest() == sha1:
        return dest
    if not online:
        raise Blocked(f"{dest.name} is not cached; rerun with --online to fetch the pinned installer")
    dest.parent.mkdir(parents=True, exist_ok=True)
    request = urllib.request.Request(url, headers={"User-Agent": "unified-mv1-probe"})
    with urllib.request.urlopen(request, timeout=60) as response:
        data = response.read()
    if hashlib.sha1(data).hexdigest() != sha1:
        raise RuntimeError(f"SHA-1 mismatch for {url}")
    dest.write_bytes(data)
    return dest


def java_for(release):
    """The JDK matching the target's Java floor: Temurin 21 for Legacy and the build JDK for modern."""
    if release == "21":
        for home in sorted(JDK21.glob("jdk-21*")):
            if (home / "bin/java").is_file():
                return home / "bin/java"
        raise Blocked("Temurin 21 missing from the isolated JDK cache")
    home = pathlib.Path(os.environ.get("JAVA_HOME", "/usr/lib/jvm/java-25-openjdk"))
    return home / "bin/java"


def install(target, loader, pins, instance, online):
    minecraft = pins[f"{target}.minecraft"]
    downloads = TARGETS / "run/downloads"
    if loader == "fabric":
        version = f"fabric-loader-{pins[f'{target}.fabric_loader']}-{minecraft}"
    else:
        version = f"neoforge-{pins[f'{target}.neoforge']}"
    if (instance / "versions" / version / f"{version}.json").is_file():
        return version
    if not online:
        raise Blocked(f"{target}/{loader} is not installed; rerun with --online to run the official installer")
    instance.mkdir(parents=True, exist_ok=True)
    (instance / "launcher_profiles.json").write_text('{"profiles":{}}\n', encoding="utf-8")
    java = java_for("25")
    if loader == "fabric":
        v = pins["fabric_installer"]
        jar = fetch(f"https://maven.fabricmc.net/net/fabricmc/fabric-installer/{v}/fabric-installer-{v}.jar",
                    downloads / f"fabric-installer-{v}.jar", pins["fabric_installer_sha1"], online)
        command = [str(java), "-jar", str(jar), "client", "-dir", str(instance), "-mcversion", minecraft,
                   "-loader", pins[f"{target}.fabric_loader"], "-noprofile"]
    else:
        v = pins[f"{target}.neoforge"]
        jar = fetch(f"https://maven.neoforged.net/releases/net/neoforged/neoforge/{v}/neoforge-{v}-installer.jar",
                    downloads / f"neoforge-{v}-installer.jar", pins[f"{target}.neoforge_installer_sha1"], online)
        command = [str(java), "-jar", str(jar), "--install-client", str(instance)]
    log = instance / "install.log"
    with log.open("w", encoding="utf-8") as out:
        code = subprocess.run(command, cwd=downloads, stdout=out, stderr=subprocess.STDOUT, timeout=1800).returncode
    if code or not (instance / "versions" / version / f"{version}.json").is_file():
        raise RuntimeError(f"official {loader} installer failed (exit {code}); see {log}")
    return version


def probe_jar(target, loader):
    libs = TARGETS / target / loader / "build/libs"
    jars = [p for p in sorted(libs.glob("unified-mv1probe-*.jar")) if not p.name.endswith("-sources.jar")]
    if len(jars) != 1:
        raise Blocked(f"build the probe first (../gradlew -p targets build): found {[p.name for p in jars]}")
    return jars[0]


def check_config(path):
    document = json.loads(path.read_text(encoding="utf-8"))
    rules = document["features"]["sound_control"]["settings"]["event_rules"]
    problems = []
    if document.get("futureTopLevel") != {"from": "mv1-seed"}:
        problems.append("unknown top-level field lost")
    if document["features"].get("modern_only_feature") != SEED["features"]["modern_only_feature"]:
        problems.append("unregistered feature's settings lost")
    for sound, rule in SEED["features"]["sound_control"]["settings"]["event_rules"].items():
        if rules.get(sound) != rule:
            problems.append(f"seeded rule changed or lost: {sound}")
    if rules.get("minecraft:ui.toast.in") != {"volume": 70, "muted": False}:
        problems.append("saved rule missing")
    return problems


def main():
    p = argparse.ArgumentParser()
    p.add_argument("target")
    p.add_argument("loader", choices=("fabric", "neoforge"))
    p.add_argument("--evidence", required=True)
    p.add_argument("--timeout", type=int, default=600)
    p.add_argument("--online", action="store_true")
    p.add_argument("--kwin-output", default=os.environ.get("UNIFIED_TEST_OUTPUT", "HDMI-A-1"))
    args = p.parse_args()
    evidence = pathlib.Path(args.evidence)
    evidence.mkdir(parents=True, exist_ok=True)
    if os.environ.get("ALSOFT_DRIVERS") != "null" or not os.environ.get("UNIFIED_ACCEPTANCE_OPENAL"):
        print("BLOCKED run through the acceptance runner for silent audio preflight")
        return 3
    pins = catalog()
    if f"{args.target}.minecraft" not in pins:
        p.error(f"unknown target {args.target}")
    minecraft = pins[f"{args.target}.minecraft"]
    instance = TARGETS / "run" / f"{args.target}-{args.loader}"
    try:
        jar = probe_jar(args.target, args.loader)
        version = install(args.target, args.loader, pins, instance, args.online)
        for name in ("mods", "config", "crash-reports", "logs", "screenshots"):
            shutil.rmtree(instance / name, ignore_errors=True)
        for name in ("unified_mv1probe-report.txt", "launch.log"):
            (instance / name).unlink(missing_ok=True)
        (instance / "mods").mkdir()
        shutil.copyfile(jar, instance / "mods" / jar.name)
        config = instance / "config/qol_unified/config.json"
        config.parent.mkdir(parents=True)
        config.write_text(json.dumps(SEED, indent=2) + "\n", encoding="utf-8")
        shutil.copyfile(config, evidence / "config-seed.json")
        (instance / "options.txt").write_text(
            "maxFps:30\nshowSubtitles:true\nnarrator:0\nonboardAccessibility:false\n", encoding="utf-8")
        java = java_for(pins[f"{args.target}.java"])
        sha = hashlib.sha256(jar.read_bytes()).hexdigest()
        (evidence / "artifact.json").write_text(json.dumps({
            "target": args.target, "loader": args.loader, "minecraft": minecraft, "launch_version": version,
            "jar": jar.name, "sha256": sha, "java": str(java)}, indent=2) + "\n", encoding="utf-8")
        cache = TARGETS / "run" / f"{args.target}-fabric" / "assets"
        if args.loader == "fabric" or not cache.is_dir():
            cache = pathlib.Path.home() / ".gradle/caches/fabric-loom/assets"
        command = [sys.executable, "-I", str(MCLAUNCH), "--instance", str(instance), "--version", version,
                   "--java", str(java), "--timeout", str(args.timeout),
                   "--jvm-arg=-Dunified_mv1probe.autoExit=true",
                   "--asset-cache", str(cache)]
        if args.kwin_output and args.kwin_output != "none":
            command += ["--kwin-output", args.kwin_output]
        launched = subprocess.run(command, capture_output=True, text=True, timeout=args.timeout + 600)
        (evidence / "mclaunch.log").write_text(launched.stdout + launched.stderr, encoding="utf-8")
        for name in ("launch.log", "unified_mv1probe-report.txt", "kwin-place.log"):
            if (instance / name).is_file():
                shutil.copyfile(instance / name, evidence / name)
        if config.is_file():
            shutil.copyfile(config, evidence / "config-after.json")
        for crash in sorted((instance / "crash-reports").glob("*.txt")) if (instance / "crash-reports").is_dir() else ():
            shutil.copyfile(crash, evidence / crash.name)
        report_file = instance / "unified_mv1probe-report.txt"
        if not report_file.is_file():
            print(f"FAIL no probe report (launcher exit {launched.returncode})")
            return 1
        report = dict(line.split("=", 1) for line in report_file.read_text(encoding="utf-8").splitlines() if "=" in line)
        problems = []
        screenshots = list((instance / "screenshots").glob("*.png"))
        if len(screenshots) == 1 and screenshots[0].stat().st_size:
            shutil.copyfile(screenshots[0], evidence / "title.png")
        else:
            problems.append("missing or ambiguous title screenshot")
        if report.get("java", "").split(".")[0] != pins[f"{args.target}.java"]:
            problems.append(f"unexpected Java runtime {report.get('java')}")
        loader_key = "fabric_loader" if args.loader == "fabric" else "neoforge"
        if report.get("loader") != f"{args.loader} {pins[f'{args.target}.{loader_key}']}":
            problems.append(f"unexpected loader {report.get('loader')}")
        if report.get("result") != "PASS":
            problems.append(f"probe result {report.get('result')} ({report.get('error', 'see report')})")
        if report.get("minecraft") != minecraft:
            problems.append(f"Minecraft {report.get('minecraft')}, expected {minecraft}")
        if not report.get("entry", "").startswith(args.loader + ":"):
            problems.append(f"entry point {report.get('entry')}")
        problems += check_config(config)
        if launched.returncode:
            problems.append(f"launcher exit {launched.returncode}")
        log = (instance / "launch.log").read_text(encoding="utf-8", errors="replace")
        silent = any(line.endswith(f"OpenAL initialized on device {d}") for line in log.splitlines()
                     for d in NULL_DEVICES)
        if problems:
            print("FAIL " + "; ".join(problems))
            return 1
        if not silent:
            print("BLOCKED game did not confirm the null-output sound device")
            return 3
        print(f"PASS {args.loader} {minecraft} on Java {report.get('java')}: entry {report.get('entry')}, "
              f"config {report.get('config.load')}/{report.get('config.save')}, sound factor "
              f"{report.get('sound.with_rule')}/{report.get('sound.vanilla')}, jar {sha[:12]}")
        return 0
    except Blocked as blocked:
        print(f"BLOCKED {blocked}")
        return 3


if __name__ == "__main__":
    sys.exit(main())
