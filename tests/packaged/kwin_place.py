#!/usr/bin/env python3
"""Keeps a development game's windows on one monitor without taking focus (KDE Plasma / KWin only).

    kwin_place.py --marker=ARG --output OUTPUT [--timeout S]

Started by the Gradle test gate (root build.gradle.kts) just before a run task launches a client, when the run asks for
it with -Punified.test.windowOutput=OUTPUT (or the UNIFIED_TEST_OUTPUT environment variable). It waits for the Java
process whose command line contains exactly --marker (the gate's -Dunified.test.instance=<task> argument), then
loads the same temporary per-PID KWin script as mclaunch.py --kwin-output: only that process's windows move to
OUTPUT (for example a secondary monitor, HDMI-A-1) and keyboard focus goes straight back to the window that had it.
The script is unloaded when the game ends, when no game appears within the timeout, or on interruption.

Optional by design: without KWin scripting (no qdbus6, no Wayland or X11 session, another desktop, CI) or with an
OUTPUT the session does not have, it changes nothing and exits 0, so the game opens wherever the desktop puts it. No
KWin, Plasma, display or power setting is changed. Standard library only; development only.
"""

import argparse
import json
import os
import pathlib
import signal
import subprocess
import sys
import tempfile
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import mclaunch  # noqa: E402  (KWIN_SCRIPT, run_kwin_script, qdbus, kwin_available)


def find_game(marker):
    """The newest live Java process whose command line has exactly ``marker``, or None."""
    found = []
    for d in pathlib.Path("/proc").iterdir():
        if not d.name.isdigit():
            continue
        try:
            argv = (d / "cmdline").read_bytes().split(b"\0")
        except OSError:
            continue
        if argv and os.path.basename(argv[0].decode(errors="replace")).startswith("java") \
                and marker.encode() in argv:
            found.append(int(d.name))
    return max(found) if found else None


def alive(pid):
    return pathlib.Path(f"/proc/{pid}").exists()


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    p.add_argument("--marker", required=True)
    p.add_argument("--output", required=True)
    p.add_argument("--timeout", type=float, default=300.0, help="seconds to wait for the game to start")
    args = p.parse_args(argv)
    # The gate stops this helper with SIGTERM; exiting normally runs the finally block that unloads the script.
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(0))
    if args.output in ("", "none"):
        return 0
    if not mclaunch.kwin_available():
        print("kwin_place: KWin scripting unavailable; window placement skipped", flush=True)
        return 0
    deadline = time.monotonic() + args.timeout
    pid = None
    while pid is None and time.monotonic() < deadline:
        pid = find_game(args.marker)
        if pid is None:
            time.sleep(0.25)
    if pid is None:
        print(f"kwin_place: no game with {args.marker} started; nothing placed", flush=True)
        return 0
    name = f"unified-place-{pid}"
    with tempfile.TemporaryDirectory(prefix="unified-kwin-") as tmp:
        script = pathlib.Path(tmp) / "place.js"
        script.write_text(mclaunch.KWIN_SCRIPT % {"pid": pid, "output": json.dumps(args.output),
                                                  "keep_above": "false"})
        try:
            mclaunch.run_kwin_script(script, name)
        except (subprocess.CalledProcessError, OSError) as e:
            print(f"kwin_place: KWin refused the script ({e}); window placement skipped", flush=True)
            return 0
        print(f"kwin_place: game {pid} placed on {args.output}", flush=True)
        try:
            while alive(pid):
                time.sleep(1.0)
        except KeyboardInterrupt:
            pass
        finally:
            subprocess.run(["qdbus6", "org.kde.KWin", "/Scripting", "org.kde.kwin.Scripting.unloadScript", name],
                           capture_output=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
