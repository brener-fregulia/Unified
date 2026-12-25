#!/usr/bin/env python3
"""Synthetic tests of the development test-instance gate (mclaunch.py; the root build.gradle.kts uses the same lock
files). No Minecraft: every "instance" is a tiny marked Java process that sleeps. Standard library only.

    python3 -I tests/packaged/test_gate.py        (or: python3 -m unittest discover -s tests/packaged -p 'test_*.py')

The gate directory is redirected to a temporary directory (XDG_RUNTIME_DIR), so real reservations are untouched. The
synthetic processes do count against real gates while they run (a few seconds). The tests skip when a real test
instance is running, because the machine-wide count would make their expectations wrong.
"""

import os
import pathlib
import shutil
import signal
import subprocess
import sys
import tempfile
import textwrap
import time
import unittest

HERE = pathlib.Path(__file__).resolve().parent
JAVA = shutil.which("java")
TAG = "gate-selftest"
OFFLINE_UNIFIED_TEST = "937baa501a1632cb84d8198a638dce7a"


def child_env(gate_root):
    env = dict(os.environ)
    env["XDG_RUNTIME_DIR"] = str(gate_root)
    return env


# Runs in a child interpreter: reserve `needed` slots, start a marked sleeping JVM, wait for it, release.
RESERVE_AND_RUN = textwrap.dedent("""
    import subprocess, sys
    sys.path.insert(0, sys.argv[1])
    import mclaunch
    needed, classes, seconds, tag = int(sys.argv[2]), sys.argv[3], sys.argv[4], sys.argv[5]
    slots = mclaunch.acquire_slot(needed, timeout=120)
    try:
        subprocess.run(["java", "-Dunified.test.instance=" + tag, "-cp", classes, "Sleep", seconds], check=True)
    finally:
        slots.release()
""")

# The race the gate had before slot reservation: count, then launch (no lock between the two).
COUNT_THEN_LAUNCH = textwrap.dedent("""
    import subprocess, sys, time
    sys.path.insert(0, sys.argv[1])
    import mclaunch
    classes, seconds, tag = sys.argv[3], sys.argv[4], sys.argv[5]
    while len(mclaunch.test_instances()) + 1 > mclaunch.MAX_INSTANCES:
        time.sleep(0.2)
    subprocess.run(["java", "-Dunified.test.instance=" + tag, "-cp", classes, "Sleep", seconds], check=True)
""")


@unittest.skipUnless(JAVA and pathlib.Path("/proc").is_dir(), "needs java and /proc")
class GateTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        sys.path.insert(0, str(HERE))
        os.environ["UNIFIED_TEST_MAX_INSTANCES"] = "3"  # the scenarios below are written for a ceiling of 3
        import mclaunch
        cls.m = mclaunch
        if mclaunch.test_instances():
            raise unittest.SkipTest("a real test instance is running")
        cls.tmp = pathlib.Path(tempfile.mkdtemp(prefix="unified-gate-test-"))
        (cls.tmp / "Sleep.java").write_text(
            "public class Sleep { public static void main(String[] a) throws Exception {"
            " Thread.sleep((long) (Double.parseDouble(a[0]) * 1000)); } }\n")
        (cls.tmp / "LockProbe.java").write_text(textwrap.dedent("""
            import java.nio.channels.FileChannel;
            import java.nio.file.*;
            public class LockProbe { public static void main(String[] a) throws Exception {
                try (FileChannel c = FileChannel.open(Path.of(a[0]), StandardOpenOption.WRITE)) {
                    System.out.println(c.tryLock() == null ? "held" : "free"); } } }
            """))
        subprocess.run(["javac", "-d", str(cls.tmp), str(cls.tmp / "Sleep.java"), str(cls.tmp / "LockProbe.java")],
                       check=True)
        cls.gate_root = cls.tmp / "runtime"
        cls.gate_root.mkdir()

    @classmethod
    def tearDownClass(cls):
        shutil.rmtree(cls.tmp, ignore_errors=True)

    def setUp(self):
        self.m.GATE_DIR = self.gate_root / "unified-test-gate-selftest"
        self.procs = []

    def tearDown(self):
        for p in self.procs:
            if p.poll() is None:
                p.kill()
                p.wait()
        for pid in self.mine():
            try:
                os.kill(pid, signal.SIGKILL)
            except ProcessLookupError:
                pass

    def mine(self):
        return [p for p in self.m.test_instances() if TAG in (self.m.cmdline(p) or "")]

    def spawn(self, script, *args):
        p = subprocess.Popen([sys.executable, "-I", "-c", script, str(HERE), *map(str, args)],
                             env=child_env(self.gate_root), stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)
        self.procs.append(p)
        return p

    def watch_peak(self, until_done, limit_s=90):
        peak, end = 0, time.monotonic() + limit_s
        while time.monotonic() < end and any(p.poll() is None for p in until_done):
            peak = max(peak, len(self.mine()))
            time.sleep(0.05)
        return peak

    def test_concurrent_launchers_never_exceed_the_limit(self):
        launchers = [self.spawn(RESERVE_AND_RUN, 1, self.tmp, 2, f"{TAG}-{i}") for i in range(6)]
        peak = self.watch_peak(launchers)
        for p in launchers:
            self.assertEqual(0, p.wait(timeout=120), p.stderr.read().decode())
        self.assertLessEqual(peak, self.m.MAX_INSTANCES)
        self.assertGreaterEqual(peak, 2, "the launchers should have overlapped")

    @unittest.skipIf(os.environ.get("CI"), "timing demonstration; local only (a busy runner may not overlap)")
    def test_count_then_launch_race_is_what_the_slots_prevent(self):
        """Documents the defect of the former gate: without a reservation, simultaneous launchers overshoot."""
        launchers = [self.spawn(COUNT_THEN_LAUNCH, 1, self.tmp, 3, f"{TAG}-race-{i}") for i in range(6)]
        peak = self.watch_peak(launchers)
        for p in launchers:
            p.wait(timeout=120)
        print(f"\n  count-then-launch peak: {peak} instances (limit {self.m.MAX_INSTANCES})", file=sys.stderr)
        self.assertGreater(peak, self.m.MAX_INSTANCES)

    def test_benchmark_reservation_is_exclusive(self):
        holder, _ = self.m.try_reserve(1)
        self.assertIsNotNone(holder)
        try:
            blocked, occupied = self.m.try_reserve(self.m.MAX_INSTANCES)
            self.assertIsNone(blocked, "a benchmark must not start while another instance holds a slot")
            self.assertEqual(1, occupied)
        finally:
            holder.release()
        bench, _ = self.m.try_reserve(self.m.MAX_INSTANCES)
        self.assertIsNotNone(bench)
        try:
            self.assertIsNone(self.m.try_reserve(1)[0], "nothing may start during a benchmark")
        finally:
            bench.release()

    def test_unmanaged_marked_instances_count(self):
        """A marked JVM that no slot holder launched (an older checkout) still takes a place."""
        p = subprocess.Popen([JAVA, f"-Dunified.test.instance={TAG}-unmanaged", "-cp", str(self.tmp), "Sleep", "20"])
        self.procs.append(p)
        self.wait_until(lambda: p.pid in self.m.test_instances())
        slots, occupied = self.m.try_reserve(self.m.MAX_INSTANCES)
        self.assertIsNone(slots)
        self.assertEqual(1, occupied)

    def test_java_locks_see_python_reservations(self):
        """Gradle (FileChannel) and mclaunch.py (lockf) use the same POSIX locks."""
        slots, _ = self.m.try_reserve(1)
        try:
            held = sorted(self.m.GATE_DIR.glob("slot-*.lock"))
            states = [subprocess.run([JAVA, "-cp", str(self.tmp), "LockProbe", str(f)], capture_output=True,
                                     text=True, check=True).stdout.strip() for f in held]
            self.assertEqual(1, states.count("held"), states)
        finally:
            slots.release()

    def test_live_launcher_is_never_an_orphan_and_shells_are_not_instances(self):
        # A sleeping JVM launched by a shell that stays alive: active, whatever the launcher is.
        shell = subprocess.Popen(["sh", "-c", f"{JAVA} -Dunified.test.instance={TAG}-child -cp {self.tmp} Sleep 30; "
                                  f": -Dunified.test.instance={TAG}-shell"])
        self.procs.append(shell)
        self.wait_until(lambda: len(self.mine()) == 1)
        (child,) = self.mine()
        self.assertNotIn(shell.pid, self.m.test_instances(), "a shell mentioning the marker is not an instance")
        self.assertFalse(self.m.is_orphan(child))
        self.m.stop_orphans()
        self.assertIn(child, self.m.test_instances(), "an active test must survive stop_orphans")

    def test_instance_whose_launcher_died_is_stopped_if_reparented_to_init(self):
        launcher = subprocess.Popen(["sh", "-c", f"{JAVA} -Dunified.test.instance={TAG}-orphan -cp {self.tmp} "
                                     "Sleep 60 & echo $!; wait"], stdout=subprocess.PIPE, text=True)
        self.procs.append(launcher)
        child = int(launcher.stdout.readline())
        self.wait_until(lambda: child in self.m.test_instances())
        launcher.kill()
        launcher.wait()
        self.wait_until(lambda: self.m.parent_of(child) != launcher.pid)
        parent = self.m.parent_of(child)
        comm = pathlib.Path(f"/proc/{parent}/comm").read_text().strip() if parent else "init"
        if comm not in self.m.REAPERS:
            self.skipTest(f"orphans are re-parented to a sub-reaper ({comm}) here; the gate leaves those alone")
        self.assertTrue(self.m.is_orphan(child))
        self.m.stop_orphans()
        self.assertNotIn(child, self.m.test_instances())

    def test_fps_override_never_outlives_a_run(self):
        instance = self.tmp / "fps"
        instance.mkdir()
        (instance / "options.txt").write_text("renderDistance:12\nmaxFps:260\n")
        self.m.cap_fps(instance)  # an ordinary launch after a benchmark
        self.assertEqual(["renderDistance:12", "maxFps:30"], (instance / "options.txt").read_text().splitlines())
        self.assertEqual(260, self.m.benchmark_fps("unlimited"))
        self.assertEqual(60, self.m.benchmark_fps("60"))
        for bad in ("0", "261", "abc"):
            with self.assertRaises((ValueError, Exception)):
                self.m.benchmark_fps(bad)

    def test_offline_uuid(self):
        # Java: UUID.nameUUIDFromBytes("OfflinePlayer:UnifiedTest"), what an integrated server also derives.
        self.assertEqual(self.m.offline_uuid("UnifiedTest"), OFFLINE_UNIFIED_TEST)

    @staticmethod
    def wait_until(condition, limit_s=30):
        end = time.monotonic() + limit_s
        while time.monotonic() < end:
            if condition():
                return
            time.sleep(0.05)
        raise AssertionError("condition not reached")


if __name__ == "__main__":
    unittest.main(verbosity=2)
