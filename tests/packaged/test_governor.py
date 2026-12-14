"""AT4 resource governor: admission under different capacities, external pressure, missing telemetry, hysteresis,
machine-wide reservations, cost adaptation and cleanup. Synthetic snapshots only; no Minecraft is started."""

import multiprocessing
import pathlib
import sys
import tempfile
import time
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import governor  # noqa: E402

GIB = governor.GIB
DESKTOP = {"ceiling": 3, "scenarios": None, "reason": "test"}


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
    g = governor.Governor(DESKTOP, pathlib.Path(directory), sampler=snapshot)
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
            g = governor.Governor(DESKTOP, pathlib.Path(directory), sampler=snapshot)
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
