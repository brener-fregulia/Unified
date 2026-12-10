#!/usr/bin/env python3
"""Checks kwin_place.py's optional behaviour without KWin: it never fails a run and never places anything.

    python3 -I tests/packaged/test_kwin_place.py
"""
import os
import pathlib
import subprocess
import sys

HERE = pathlib.Path(__file__).resolve().parent
SCRIPT = HERE / "kwin_place.py"


def run(args, env):
    return subprocess.run([sys.executable, "-I", str(SCRIPT)] + args, env=env, capture_output=True, text=True,
                          timeout=30)


def main():
    bare = {"PATH": "/nonexistent"}  # no qdbus6, no Wayland or X11 session: KWin unavailable
    r = run(["--marker=-Dunified.test.instance=:nothing", "--output", "HDMI-A-1", "--timeout", "1"], bare)
    assert r.returncode == 0 and "unavailable" in r.stdout, r
    r = run(["--marker=-Dunified.test.instance=:nothing", "--output", "none"], bare)
    assert r.returncode == 0 and r.stdout == "", r
    env = dict(os.environ)
    if env.get("WAYLAND_DISPLAY") or env.get("DISPLAY"):
        # A live session: no matching game appears, so nothing is placed and it ends after the timeout.
        r = run(["--marker=-Dunified.test.instance=:no-such-task", "--output", "HDMI-A-1", "--timeout", "1"], env)
        assert r.returncode == 0 and ("no game" in r.stdout or "unavailable" in r.stdout), r
    print("kwin_place: 3 checks passed")


if __name__ == "__main__":
    main()
