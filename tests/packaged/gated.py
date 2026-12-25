#!/usr/bin/env python3
"""Runs one command that starts Minecraft test JVMs under the machine-wide test limits (AGENTS.md).

    python3 -I tests/packaged/gated.py [--client N] [--server N] [--timeout S] -- command...

For launches outside the root build and mclaunch.py, such as ForgeGradle's game-test server: it waits for the resource
governor's admission and the instance slots both of those use, holds them while the command runs, and stops what the
command started on a timeout or interruption. Standard library only; development only.
"""

import argparse
import os
import pathlib
import signal
import subprocess
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import governor  # noqa: E402
import mclaunch  # noqa: E402


def admitted(instances, wait=1800):
    gov = governor.Governor()
    deadline, last = time.monotonic() + wait, None
    while True:
        reservation, why = gov.try_admit("gated", instances)
        if reservation is not None:
            return reservation
        if time.monotonic() > deadline:
            sys.exit(f"gated: BLOCKED_RESOURCES: not admitted, not started ({why})")
        if why != last:
            print(f"gated: WAITING_RESOURCES ({why})", flush=True)
            last = why
        time.sleep(2)


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--client", type=int, default=0)
    p.add_argument("--server", type=int, default=0)
    p.add_argument("--timeout", type=float, default=1200)
    p.add_argument("command", nargs="+")
    a = p.parse_args()
    if a.client + a.server < 1:
        p.error("name at least one --client or --server")
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(143))
    instances = {kind: n for kind, n in (("client", a.client), ("server", a.server)) if n}
    reservation = admitted(instances)
    slots = mclaunch.acquire_slot(a.client + a.server)
    env = dict(os.environ, **{governor.RESERVED_VARIABLE: "gated"})
    proc = subprocess.Popen(a.command, env=env, start_new_session=True)
    try:
        return proc.wait(timeout=a.timeout)
    except subprocess.TimeoutExpired:
        print(f"gated: timeout after {a.timeout:.0f} s", flush=True)
        return 124
    finally:
        if proc.poll() is None:
            os.killpg(proc.pid, signal.SIGTERM)
            try:
                proc.wait(timeout=30)
            except subprocess.TimeoutExpired:
                os.killpg(proc.pid, signal.SIGKILL)
        slots.release()
        reservation.close()


if __name__ == "__main__":
    sys.exit(main())
