#!/usr/bin/env python3
"""A NeoForge or Forge client on a real dedicated server with Unified Server (development only, 26.3).

    python3 -I tests/packaged/dedicated.py <neoforge|forge> <fabric|neoforge|forge|paper>...      client, then servers

Each server runs from its official install in the PO's EULA fixture (tests/acceptance/README.md), with the server JAR from
dist/, on loopback. The client runs the companiontcp scenario twice over one connection each. The client and the server
hold one test instance slot each, admitted together. Needs: collectJars; the server install (settings.sh server <loader>,
or an AT3 Fabric or Paper 277 case with --online); for a Forge client also settings.sh install forge and -p client/forge jar gameTestJar.
"""

import os
import pathlib
import re
import shutil
import signal
import socket
import subprocess
import sys
import threading
import time

HERE = pathlib.Path(__file__).resolve().parent
ROOT = HERE.parent.parent
sys.path[:0] = [str(HERE), str(ROOT / "tests/acceptance")]
import gated  # noqa: E402
import governor  # noqa: E402
import mclaunch  # noqa: E402
import runner  # noqa: E402

CLIENTS = {
    "forge": [str(HERE / "settings.sh"), "start", "forge", "game-companiontcp"],
    "neoforge": [str(ROOT / "gradlew"), "--max-workers=4", ":tests:neoforge-gametest:runGameTestCompaniontcp"],
}


def one(folder, pattern):
    files = sorted(folder.glob(pattern))
    if len(files) != 1:
        sys.exit(f"expected one {pattern} in {folder}, found {len(files)}")
    return files[0]


def server_command(loader, directory):
    java = [str(pathlib.Path(os.environ["JAVA_HOME"]) / "bin/java"), "-Xmx1G", f"-Dunified.test.instance={loader}-server",
            "-Duser.language=en", "-Duser.country=US"]
    version = re.search(r"^mod_version=(.*)$", (ROOT / "mods/server/gradle.properties").read_text(), re.M)[1]
    universal = ROOT / f"dist/server/unified-server-{version}.jar"
    if loader == "fabric":
        install = ROOT / "tests/server-runtime/build/fabric-server/26.3-0.20.1"
        api = one(HERE / "run/downloads", "fabric-api-*.jar")
        return java + [f"-Dfabric.gameJarPath={install / 'server.jar'}", f"-DbundlerRepoDir={install / 'bundler'}",
                       f"-Dfabric.addMods={universal}{os.pathsep}{api}", "-jar",
                       str(install / "fabric-server-launch.jar"), "nogui"]
    if loader == "paper":
        (directory / "plugins").mkdir()
        shutil.copy2(universal, directory / "plugins")
        build = ROOT / "tests/server-runtime/build"
        return java + [f"-DbundlerRepoDir={build / 'paper-cache/26.3-277'}", "-jar",
                       str(build / "paper/paper-26.3-277.jar"), "--nogui"]
    install = HERE / f"run/server-{loader}"
    (directory / "mods").mkdir()
    shutil.copy2(universal if loader == "neoforge" else ROOT / f"dist/forge/unified-server-{version}-forge.jar",
                 directory / "mods")
    if loader == "forge":
        (directory / "libraries").symlink_to(install / "libraries")  # its shim JAR reads the working directory
    arguments = next(install.glob("libraries/**/unix_args.txt")).read_text()
    arguments = re.sub(r"(^|[\s:=])libraries(?=[/\s])", rf"\1{install}/libraries", arguments, flags=re.M)
    (directory / "args.txt").write_text(arguments.replace("-jar forge-", f"-jar {install}/forge-"))
    return java + [f"@{directory / 'args.txt'}", "nogui"]


def visit(client, loader, directory, evidence):
    with socket.socket() as probe:
        probe.bind(("127.0.0.1", 0))
        port = probe.getsockname()[1]
    (directory / "server.properties").write_text(
        f"online-mode=false\nserver-ip=127.0.0.1\nserver-port={port}\nlevel-type=minecraft\\:flat\n"
        "generate-structures=false\nspawn-monsters=false\nview-distance=4\nsimulation-distance=4\nmax-players=4\n"
        "white-list=false\nenable-rcon=false\nenable-query=false\n")
    lines = []
    server = subprocess.Popen(server_command(loader, directory), cwd=directory, stdin=subprocess.PIPE,
                              stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)

    def read():
        with (evidence / "server.log").open("w") as log:
            for line in server.stdout:
                line = re.sub(r"\x1b\[[0-9;]*m", "", line)  # Paper colours its console
                log.write(line)
                log.flush()
                lines.append(line)

    reader = threading.Thread(target=read, daemon=True)
    reader.start()
    game = None
    try:
        deadline = time.monotonic() + 180
        while not any("Done (" in line for line in lines):
            if server.poll() is not None or time.monotonic() > deadline:
                return "FAIL", "the server did not start"
            time.sleep(0.5)
        with (evidence / "client.log").open("w") as log:
            game = subprocess.Popen(CLIENTS[client], cwd=ROOT, stdout=log, stderr=subprocess.STDOUT,
                                    env=dict(os.environ, UNIFIED_TEST_SERVER_PORT=str(port),
                                             **{governor.RESERVED_VARIABLE: "dedicated"}), start_new_session=True)
            deadline = time.monotonic() + 600
            while game.poll() is None and time.monotonic() < deadline:
                time.sleep(3)
                joined = [name[1] for line in lines if (name := re.search(r"(\w+) joined the game", line))]
                if joined:
                    print(f"unified player {joined[-1]}", file=server.stdin, flush=True)
        if game.poll() is None:
            return "FAIL", "the client did not finish"
        if game.returncode:
            return "FAIL", f"the client's scenario failed (exit {game.returncode})"
        if len(joined) != 2 or f"{joined[-1]}: negotiated Unified session" not in "".join(lines):
            return "FAIL", "the server never saw a negotiated session"
        return "PASS", "two visits negotiated, seen from both sides"
    finally:
        if game and game.poll() is None:
            os.killpg(game.pid, signal.SIGTERM)
            game.wait(60)
        if server.poll() is None:
            try:
                print("stop", file=server.stdin, flush=True)
                server.wait(60)
            except (OSError, subprocess.TimeoutExpired):
                server.kill()
        server.wait()
        reader.join(10)


def main(client, *servers):
    failed = False
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(143))  # still stops the games and cleans the fixture
    for loader in servers:
        name = f"{client.upper()}-CLIENT-{loader.upper()}-SERVER"
        evidence = HERE / f"run/dedicated/{name}"
        shutil.rmtree(evidence, ignore_errors=True)
        evidence.mkdir(parents=True)
        reservation = gated.admitted({"client": 1, "server": 1})
        slot = mclaunch.acquire_slot(1)
        try:
            status, detail = runner.with_fixture({"id": name, "fixture": f"{loader}-26.3"}, evidence,
                                                 lambda directory: visit(client, loader, directory, evidence))
        finally:
            slot.release()
            reservation.close()
        print(f"{name} {status} - {detail}", flush=True)
        failed |= status != "PASS"
    return int(failed)


if __name__ == "__main__":
    if len(sys.argv) < 3 or sys.argv[1] not in CLIENTS or set(sys.argv[2:]) - {"fabric", "neoforge", "forge", "paper"}:
        sys.exit(__doc__)
    sys.exit(main(*sys.argv[1:]))
