"""AT4 resource governor: admission under different capacities, external pressure, missing telemetry, hysteresis,
machine-wide reservations, cost adaptation and cleanup. Synthetic snapshots only; no Minecraft is started."""

import multiprocessing
import pathlib
import sys
import tempfile
import time
import unittest
import unittest.mock

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import governor  # noqa: E402

GIB = governor.GIB
DESKTOP = {"ceiling": 3, "scenarios": None, "reason": "test"}


def no_jvms():
    """No marked test JVMs: admission tests must not count a real acceptance run's games (AT4.2)."""
    return []


def snapshot(**overrides):
    values = {"cpus": 16, "cpu_busy": 1.0, "ram_total": 32 * GIB, "ram_available": 24 * GIB,
              "swap_pages_per_s": 0.0, "psi_cpu": 0.0, "psi_memory": 0.0, "psi_io": 0.0,
              "gpu_busy": 5.0, "vram_used": 1 * GIB, "vram_total": 16 * GIB}
    values.update(overrides)
    return values


def reservation(kind="client", n=1, measured=True):
    return {"instances": {kind: n}, "demand": governor.demand({kind: n}, governor.load_costs(pathlib.Path("/nonexistent"))),
            "measured": measured}


COSTS = {k: dict(v) for k, v in governor.COST_FLOORS.items()}


class DecideTest(unittest.TestCase):
    def decide(self, snap=None, reserved=(), instances=None, policy=DESKTOP, state="NORMAL", running=0):
        return governor.decide(snap or snapshot(), state, instances or {"client": 1}, list(reserved), COSTS, policy,
                               running)

    def test_an_idle_desktop_admits_up_to_the_ceiling(self):
        self.assertTrue(self.decide()[0])
        self.assertTrue(self.decide(reserved=[reservation(), reservation()])[0])
        ok, why = self.decide(reserved=[reservation(), reservation(), reservation()])
        self.assertFalse(ok)
        self.assertIn("ceiling", why)

    def test_multiplayer_scenarios_count_every_jvm(self):
        ok, why = self.decide(instances={"client": 1, "server": 1}, reserved=[reservation(), reservation()])
        self.assertFalse(ok, "two held plus a client and a server would be four")
        self.assertIn("ceiling", why)
        self.assertTrue(self.decide(instances={"client": 2}, reserved=[reservation()])[0])

    def test_small_capacities_refuse(self):
        self.assertFalse(self.decide(snapshot(cpus=4, cpu_busy=0.5))[0], "4 cores: the PO's reserve takes them")
        ok, why = self.decide(snapshot(ram_total=16 * GIB, ram_available=9 * GIB))
        self.assertFalse(ok)
        self.assertIn("RAM", why)
        ok, why = self.decide(snapshot(vram_total=4 * GIB, vram_used=2.5 * GIB))
        self.assertFalse(ok)
        self.assertIn("VRAM", why)

    HOSTED = {"GITHUB_ACTIONS": "true", "CI": "true", "RUNNER_ENVIRONMENT": "github-hosted"}

    def test_an_integrated_gpu_counts_its_memory_as_ram(self):
        laptop = dict(ram_total=23 * GIB, vram_total=12 * GIB, vram_used=1 * GIB, vram_shared=True)
        ok, why = self.decide(snapshot(ram_available=13 * GIB, **laptop))
        self.assertTrue(ok, why)
        ok, why = self.decide(snapshot(ram_available=11.5 * GIB, **laptop))  # 3 GiB heap fits, its textures do not
        self.assertFalse(ok)
        self.assertIn("RAM", why)

    def test_a_github_hosted_runner_admits_one_scenario_at_a_time(self):
        """BL-SC9: 4 cores minus the PO's 4-core reserve left nothing, so no server game test ever started."""
        policy = governor.host_policy(self.HOSTED, "runnervm", "linux", False)
        runner = snapshot(cpus=4, cpu_busy=0.6, ram_total=16 * GIB, ram_available=13 * GIB,
                          gpu_busy=None, vram_used=None, vram_total=None)
        for wanted in ({"server": 1}, {"client": 1}):
            self.assertTrue(self.decide(runner, instances=wanted, policy=policy)[0])
            self.assertIsNone(governor.impossible(runner, wanted, COSTS, policy))
        self.assertEqual((3, 1), (policy["ceiling"], policy["scenarios"]))
        self.assertFalse(self.decide(runner, instances={"server": 1}, policy=policy, running=1)[0])
        self.assertFalse(self.decide(dict(runner, cpu_busy=3.5), instances={"server": 1}, policy=policy)[0],
                         "a busy runner still waits")
        self.assertFalse(self.decide(runner, instances={"server": 1}, policy=policy, state="HIGH")[0])

    def test_only_github_hosted_runners_drop_the_reserve(self):
        for env in ({}, {"CI": "true"}, {"GITHUB_ACTIONS": "true"},
                    dict(self.HOSTED, RUNNER_ENVIRONMENT="self-hosted")):
            self.assertNotIn("reserve", governor.host_policy(env, "desktop-brener", "linux", False), env)

    def test_impossible_names_a_host_that_is_too_small_not_a_busy_one(self):
        self.assertIn("4 cores", governor.impossible(snapshot(cpus=4), {"server": 1}, COSTS, DESKTOP))
        self.assertIn("RAM", governor.impossible(snapshot(ram_total=9 * GIB), {"client": 1}, COSTS, DESKTOP))
        self.assertIn("ceiling", governor.impossible(snapshot(), {"client": 4}, COSTS, DESKTOP))
        self.assertIsNone(governor.impossible(snapshot(cpu_busy=16.0, ram_available=GIB), {"client": 1}, COSTS, DESKTOP))

    def test_external_workloads_are_protected(self):
        ok, why = self.decide(snapshot(cpu_busy=11.0))
        self.assertFalse(ok, "a game using 11 of 16 cores")
        self.assertIn("CPU", why)
        ok, why = self.decide(snapshot(gpu_busy=60.0))
        self.assertFalse(ok, "GPU busy with the PO's game")
        self.assertIn("GPU", why)
        self.assertFalse(self.decide(state="HIGH")[0])
        self.assertFalse(self.decide(state="CRITICAL")[0])

    def test_starting_reservations_count_before_they_allocate(self):
        snap = snapshot(ram_available=16.5 * GIB)  # reserve 8: 8.5 free, 3 per client
        self.assertTrue(self.decide(snap, [reservation(measured=False)])[0])
        self.assertFalse(self.decide(snap, [reservation(measured=False), reservation(measured=False)])[0])
        self.assertTrue(self.decide(snap, [reservation(), reservation()])[0], "measured ones are in MemAvailable")

    def test_missing_telemetry_is_conservative_never_unlimited(self):
        blind = snapshot(gpu_busy=None, vram_used=None, vram_total=None)
        self.assertTrue(self.decide(blind)[0], "the first graphical instance may start")
        ok, why = self.decide(blind, [reservation()])
        self.assertFalse(ok)
        self.assertIn("GPU telemetry unavailable", why)
        self.assertFalse(self.decide(snapshot(cpu_busy=None), [reservation()])[0])
        self.assertFalse(self.decide(snapshot(ram_available=None), [reservation()])[0])

    def test_unvalidated_hosts_stay_sequential(self):
        policy = governor.host_policy({}, "someone", "linux", False)
        self.assertEqual(1, policy["scenarios"])
        self.assertFalse(self.decide(policy=policy, running=1)[0])
        self.assertEqual(1, governor.host_policy({}, "desktop-brener", "linux", True)["scenarios"], "laptop")
        self.assertEqual(1, governor.host_policy({"CI": "1"}, "desktop-brener", "linux", False)["scenarios"])
        self.assertEqual(1, governor.host_policy({}, "desktop-brener", "win32", False)["scenarios"])
        self.assertIsNone(governor.host_policy({}, "desktop-brener", "linux", False)["scenarios"])


class LaptopTest(unittest.TestCase):
    """PO brief 2027-01-01: the PO's laptop admits by resources on mains power, up to three instances."""

    def test_only_on_mains_power_and_only_that_laptop(self):
        policy = governor.host_policy({}, "laptop-brener", "linux", True, True)
        self.assertEqual((3, None), (policy["ceiling"], policy["scenarios"]))
        for host, mains in (("laptop-brener", False), ("other-laptop", True)):
            other = governor.host_policy({}, host, "linux", True, mains)
            self.assertEqual((3, 1), (other["ceiling"], other["scenarios"]), host)
            self.assertNotIn("reserve", other, host)

    def test_two_clients_and_a_server_fit_and_pressure_still_refuses(self):
        policy = governor.host_policy({}, "laptop-brener", "linux", True, True)
        wanted = {"client": 2, "server": 1}
        idle = snapshot(cpus=12, cpu_busy=0.5, ram_total=22.9 * GIB, ram_available=17.5 * GIB, gpu_busy=3.0,
                        vram_total=12 * GIB, vram_used=GIB, vram_shared=True)
        self.assertTrue(governor.decide(idle, "NORMAL", wanted, [], COSTS, policy)[0])
        self.assertFalse(governor.decide(idle, "HIGH", wanted, [], COSTS, policy)[0])
        self.assertFalse(governor.decide(dict(idle, ram_available=14 * GIB), "NORMAL", wanted, [], COSTS, policy)[0])


class SixInstanceCeilingTest(unittest.TestCase):
    """AT4.1, Q-AT4-1: a hard ceiling of six on the validated desktop only; admission still decides."""
    SIX = {"ceiling": 6, "scenarios": None, "reason": "test"}

    def test_the_validated_desktop_has_ceiling_six_and_other_hosts_three(self):
        self.assertEqual(6, governor.host_policy({}, "desktop-brener", "linux", False)["ceiling"])
        for env, host, system, battery in (({}, "other", "linux", False), ({"CI": "1"}, "desktop-brener", "linux",
                                           False), ({}, "desktop-brener", "linux", True),
                                           ({}, "desktop-brener", "win32", False)):
            self.assertEqual(3, governor.host_policy(env, host, system, battery)["ceiling"])

    def test_six_is_a_ceiling_not_a_target(self):
        big = snapshot(cpus=64, ram_total=256 * GIB, ram_available=240 * GIB, vram_total=64 * GIB)
        held = [reservation("client", 1) for _ in range(3)] + [reservation("server", 1) for _ in range(2)]
        self.assertTrue(governor.decide(big, "NORMAL", {"client": 1}, held, COSTS, self.SIX)[0])
        ok, why = governor.decide(big, "NORMAL", {"server": 1}, held + [reservation("client", 1)], COSTS, self.SIX)
        self.assertFalse(ok)
        self.assertIn("ceiling 6", why)
        # The PO's 32 GiB desktop with a game of their own running: far fewer than six are admitted.
        busy = snapshot(ram_available=10 * GIB)
        self.assertFalse(governor.decide(busy, "NORMAL", {"client": 1}, [], COSTS, self.SIX)[0])

    def test_the_gpu_reserve_allows_at_most_four_clients(self):
        """15 % per client against the 60 % the PO's 40 % reserve leaves: a fifth graphical client is refused even
        below the ceiling (AT4.1 finding)."""
        big = snapshot(cpus=64, ram_total=256 * GIB, ram_available=240 * GIB, vram_total=64 * GIB)
        held = [reservation("client", 1) for _ in range(4)]
        ok, why = governor.decide(big, "NORMAL", {"client": 1}, held, COSTS, self.SIX)
        self.assertFalse(ok)
        self.assertIn("GPU", why)
        self.assertTrue(governor.decide(big, "NORMAL", {"server": 1}, held, COSTS, self.SIX)[0])

    def test_a_dedicated_scenario_holds_two_of_the_six(self):
        big = snapshot(cpus=64, ram_total=256 * GIB, ram_available=240 * GIB, vram_total=64 * GIB)
        held = [reservation("client", 1), reservation("client", 1), reservation("server", 1),
                reservation("server", 1)]
        ok, why = governor.decide(big, "NORMAL", {"client": 1, "server": 1}, held, COSTS, self.SIX)
        self.assertTrue(ok, why)
        ok, why = governor.decide(big, "NORMAL", {"client": 1, "server": 1}, held + [reservation("server", 1)],
                                  COSTS, self.SIX)
        self.assertFalse(ok)
        self.assertIn("ceiling", why)

    def test_unreserved_test_jvms_count_against_the_ceiling(self):
        big = snapshot(cpus=64, ram_total=256 * GIB, ram_available=240 * GIB, vram_total=64 * GIB,
                       unreserved_jvms=5)
        ok, why = governor.decide(big, "NORMAL", {"client": 1, "server": 1}, [], COSTS, self.SIX)
        self.assertFalse(ok)
        self.assertIn("ceiling", why)

    def test_jvms_below_a_reservation_root_are_not_counted_twice(self):
        parents = {101: 100, 102: 101, 201: 200, 301: 1}
        reserved = [{"root": 100, "instances": {"client": 1}}, {"pid": 200, "instances": {"client": 1}}]
        self.assertEqual([301], governor.unreserved_test_jvms(reserved, [102, 201, 301], parents.get))


class HoldTest(unittest.TestCase):
    """governor.py hold: admission for a direct Gradle launch, released when the launcher's pipe closes."""

    def test_hold_admits_holds_and_releases(self):
        import io
        with tempfile.TemporaryDirectory() as directory:
            original = governor.Governor.__init__

            def local(self, policy=None, directory_=None, sampler=None, calm_seconds=10.0, jvms=None):
                original(self, {"ceiling": 6, "scenarios": None, "reason": "test"}, pathlib.Path(directory),
                         lambda: snapshot(), calm_seconds, no_jvms)
            governor.Governor.__init__ = local
            try:
                out = io.StringIO()
                seen = []

                class Input:
                    def read(self):
                        seen.extend(governor.live_reservations(pathlib.Path(directory)))
                        return ""
                self.assertEqual(0, governor.hold("gradle :x", {"client": 1}, 4242, out=out, stdin=Input()))
            finally:
                governor.Governor.__init__ = original
            self.assertIn("ADMITTED", out.getvalue())
            self.assertEqual(1, len(seen))
            self.assertEqual(4242, seen[0]["root"])
            self.assertEqual([], governor.live_reservations(pathlib.Path(directory)), "released on end of input")

    def test_hold_reports_blocked_resources_when_never_admitted(self):
        import io
        with tempfile.TemporaryDirectory() as directory:
            original = governor.Governor.__init__

            def full(self, policy=None, directory_=None, sampler=None, calm_seconds=10.0, jvms=None):
                original(self, {"ceiling": 6, "scenarios": None, "reason": "test"}, pathlib.Path(directory),
                         lambda: snapshot(ram_available=1 * GIB), calm_seconds, no_jvms)
            governor.Governor.__init__ = full
            try:
                out = io.StringIO()
                self.assertEqual(4, governor.hold("gradle :x", {"client": 1}, 1, wait=0, out=out))
            finally:
                governor.Governor.__init__ = original
            self.assertIn("BLOCKED_RESOURCES", out.getvalue())

    def test_hold_refuses_at_once_on_a_host_that_can_never_admit(self):
        import io
        import os
        with tempfile.TemporaryDirectory() as directory:
            original = governor.Governor.__init__

            def small(self, policy=None, directory_=None, sampler=None, calm_seconds=10.0, jvms=None):
                original(self, DESKTOP, pathlib.Path(directory), lambda: snapshot(cpus=4), calm_seconds, no_jvms)
            governor.Governor.__init__ = small
            try:
                out, start = io.StringIO(), time.monotonic()
                self.assertEqual(4, governor.hold("gradle :x", {"server": 1}, os.getpid(), wait=60, out=out))
            finally:
                governor.Governor.__init__ = original
            self.assertLess(time.monotonic() - start, 5)
            self.assertIn("can never admit", out.getvalue())

    def test_a_waiting_hold_ends_when_its_launcher_is_gone(self):
        import io
        import subprocess
        gone = subprocess.Popen([sys.executable, "-c", "pass"])
        gone.wait()
        with tempfile.TemporaryDirectory() as directory:
            original = governor.Governor.__init__

            def full(self, policy=None, directory_=None, sampler=None, calm_seconds=10.0, jvms=None):
                original(self, {"ceiling": 6, "scenarios": None, "reason": "test"}, pathlib.Path(directory),
                         lambda: snapshot(ram_available=1 * GIB), calm_seconds, no_jvms)
            governor.Governor.__init__ = full
            try:
                self.assertEqual(5, governor.hold("gradle :x", {"client": 1}, gone.pid, wait=60, out=io.StringIO()))
            finally:
                governor.Governor.__init__ = original

    def test_ceiling_command(self):
        import contextlib
        import io
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            governor.main(["ceiling"])
        self.assertIn(out.getvalue().strip(), ("3", "6"))


class OtherSystemsTest(unittest.TestCase):
    def test_the_runner_can_create_a_governor_without_posix_calls(self):
        """Windows has no os.getuid, sets USERNAME instead of USER and no XDG_RUNTIME_DIR (hosted run, 2026-12-29)."""
        environment = {"USERNAME": "tester", "LOGNAME": "tester"}
        getuid = governor.os.__dict__.get("getuid")
        try:
            if getuid:
                del governor.os.getuid
            with unittest.mock.patch.dict(governor.os.environ, environment, clear=True):
                created = governor.Governor({"ceiling": 3, "scenarios": 1})
        finally:
            if getuid:
                governor.os.getuid = getuid
        self.assertEqual("unified-governor-tester", created.directory.name)


class PressureTest(unittest.TestCase):
    def test_hysteresis(self):
        p = governor.Pressure(calm_seconds=10)
        self.assertEqual("NORMAL", p.update(snapshot(), now=0))
        self.assertEqual("HIGH", p.update(snapshot(psi_cpu=70.0), now=1))
        self.assertEqual("HIGH", p.update(snapshot(psi_cpu=50.0), now=2), "between thresholds: stays HIGH")
        self.assertEqual("HIGH", p.update(snapshot(psi_cpu=10.0), now=3), "calm, but not for long enough")
        self.assertEqual("HIGH", p.update(snapshot(psi_cpu=10.0), now=12))
        self.assertEqual("NORMAL", p.update(snapshot(psi_cpu=10.0), now=14))

    def test_critical(self):
        p = governor.Pressure()
        self.assertEqual("CRITICAL", p.update(snapshot(psi_memory=50.0)))
        self.assertEqual("CRITICAL", governor.Pressure().update(snapshot(ram_available=1 * GIB)))
        self.assertEqual("NORMAL", governor.Pressure().update(snapshot(psi_memory=None, gpu_busy=None)),
                         "missing pressure signals alone raise nothing")


def _hold(directory, ready, release):
    g = governor.Governor(DESKTOP, pathlib.Path(directory), sampler=snapshot, jvms=no_jvms)
    res, _ = g.try_admit("other-runner", {"client": 1, "server": 1})
    ready.set()
    release.wait(10)
    res.close()


class ReservationTest(unittest.TestCase):
    def test_reservations_are_machine_wide_and_released_on_exit(self):
        with tempfile.TemporaryDirectory() as directory:
            ready, release = multiprocessing.Event(), multiprocessing.Event()
            other = multiprocessing.Process(target=_hold, args=(directory, ready, release))
            other.start()
            self.assertTrue(ready.wait(10))
            g = governor.Governor(DESKTOP, pathlib.Path(directory), sampler=snapshot, jvms=no_jvms)
            first, _ = g.try_admit("me", {"client": 1})
            self.assertIsNotNone(first, "1 + 2 instances fit the ceiling of 3")
            refused, why = g.try_admit("me-again", {"client": 1})
            self.assertIsNone(refused)
            self.assertIn("ceiling", why)
            release.set()
            other.join(10)
            again, _ = g.try_admit("me-again", {"client": 1})
            self.assertIsNotNone(again, "the other runner's reservation went with it")
            first.close()
            again.close()
            self.assertEqual([], governor.live_reservations(pathlib.Path(directory)))

    def test_injected_test_jvms_still_count_against_the_ceiling(self):
        """The unit-test hook only fixes what the scan sees; unreserved JVMs are still counted (AT4.2)."""
        with tempfile.TemporaryDirectory() as directory:
            g = governor.Governor(DESKTOP, pathlib.Path(directory), sampler=snapshot, jvms=lambda: [999991, 999992])
            first, _ = g.try_admit("me", {"client": 1})
            self.assertIsNotNone(first, "two unreserved JVMs plus one client fit the ceiling of 3")
            refused, why = g.try_admit("me-again", {"client": 1})
            self.assertIsNone(refused)
            self.assertIn("ceiling 3 (3 held)", why)
            first.close()

    def test_a_launch_is_measured_once_its_game_holds_half_of_its_demand(self):
        with tempfile.TemporaryDirectory() as directory:
            g = governor.Governor(DESKTOP, pathlib.Path(directory), sampler=snapshot, jvms=no_jvms)
            held, _ = g.try_admit("me", {"client": 1})
            used = [0.2 * held.record["demand"]["ram"]]
            with unittest.mock.patch.object(governor, "games_rss", lambda root: used[0]):
                thread = governor.follow(held, 1, poll=0.01)
                time.sleep(0.1)
                self.assertFalse(governor.live_reservations(pathlib.Path(directory))[0]["measured"], "still starting")
                used[0] = 0.6 * held.record["demand"]["ram"]
                thread.join(5)
            self.assertTrue(governor.live_reservations(pathlib.Path(directory))[0]["measured"])
            held.close()

    def test_a_closed_reservation_is_not_written_again(self):
        with tempfile.TemporaryDirectory() as directory:
            g = governor.Governor(DESKTOP, pathlib.Path(directory), sampler=snapshot, jvms=no_jvms)
            held, _ = g.try_admit("me", {"client": 1})
            with unittest.mock.patch.object(governor, "games_rss", lambda root: 1e12):
                thread = governor.follow(held, 1, poll=0.05)
                held.close()
                thread.join(5)
            self.assertEqual([], list(pathlib.Path(directory).glob("res-*.json")))

    def test_a_killed_holder_leaves_no_live_reservation(self):
        with tempfile.TemporaryDirectory() as directory:
            ready, release = multiprocessing.Event(), multiprocessing.Event()
            other = multiprocessing.Process(target=_hold, args=(directory, ready, release))
            other.start()
            self.assertTrue(ready.wait(10))
            self.assertEqual(1, len(governor.live_reservations(pathlib.Path(directory))))
            other.kill()
            other.join(10)
            self.assertEqual([], governor.live_reservations(pathlib.Path(directory)), "lock released by the OS")
            self.assertEqual([], list(pathlib.Path(directory).glob("res-*.json")), "stale file cleaned")


class CostTest(unittest.TestCase):
    def test_measured_costs_are_bounded(self):
        with tempfile.TemporaryDirectory() as directory:
            d = pathlib.Path(directory)
            governor.record_measurement("client", {"ram": 1 * GIB, "cpu": 0.5}, d)
            self.assertEqual(governor.COST_FLOORS["client"]["ram"], governor.load_costs(d)["client"]["ram"],
                             "never below the conservative floor")
            governor.record_measurement("client", {"ram": 20 * GIB}, d)
            self.assertEqual(2 * governor.COST_FLOORS["client"]["ram"], governor.load_costs(d)["client"]["ram"],
                             "never above twice the floor")
            governor.record_measurement("client", {"ram": 4 * GIB}, d)
            self.assertGreater(governor.load_costs(d)["client"]["ram"], 4 * GIB, "peaks decay slowly")


class TelemetryTest(unittest.TestCase):
    def test_this_host_reports_or_omits_each_value(self):
        snap = governor.sample(0.05)
        for key in ("cpus", "cpu_busy", "ram_total", "ram_available", "psi_cpu", "gpu_busy", "vram_total"):
            self.assertIn(key, snap)
        self.assertGreater(snap["cpus"], 0)


if __name__ == "__main__":
    unittest.main()
