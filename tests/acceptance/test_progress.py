"""AT4.2 observability: plan resolution, progress counters, time accounting, resource waits, history, ETA, live status
records (atomic, stale, abandoned), terminal and non-TTY output, and milestone validation plans. Deterministic: fake
clocks, temporary directories and synthetic processes; no Minecraft is started."""

import io
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import threading
import time
import unittest
from unittest.mock import patch

import progress
import status as status_cli
import validation_plan

HERE = Path(__file__).resolve().parent


class Clock:
    def __init__(self, start=1000.0):
        self.now = start

    def __call__(self):
        return self.now

    def advance(self, seconds):
        self.now += seconds


def instances(case):
    return {"client": 2, "server": 1} if case["kind"] == "lan" else {"client": 1}


def case(case_id, kind="game", **extra):
    return dict({"id": case_id, "kind": kind, "task": ":client:fabric:runGameTestX", "network": "client"}, **extra)


def make_plan(cases, jobs=2, launch="direct", phases=()):
    return progress.build_plan(cases, instances, profile="fast", suites=(), features=["settings"], jobs=jobs,
                               reason="test", launch=launch, preparation={"steps": [], "phases": list(phases)},
                               exclusive_kinds=("portability",))


class Directory(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)


class PlanTest(Directory):
    def test_plan_lists_variants_launches_and_instances_before_anything_runs(self):
        cases = [case("AT1-SETTINGS+optimized", environment="optimized"), case("AT1-SETTINGS", environment="baseline"),
                 case("AT2-SETTINGS+optimized", environment="optimized", tasks=[":a", ":b"], task=None),
                 case("SA3-TCP", kind="lan", roles={"host": ":h", "guest": ":g"}, network="dedicated-tcp")]
        plan = make_plan(cases)
        totals = plan["totals"]
        self.assertEqual(4, totals["scenarios"])
        self.assertEqual({"optimized": 2, "baseline": 1, "default": 1}, totals["environments"])
        self.assertEqual(1 + 1 + 2 + 2, totals["launches"], "restarts and LAN roles are separate launches")
        self.assertEqual(5, totals["client_instances"])
        self.assertEqual(1, totals["server_instances"])
        self.assertEqual(3, totals["max_instances_per_scenario"])
        self.assertEqual("AT1-SETTINGS", plan["scenarios"][0]["case"], "variants share the base case")
        self.assertIn("admission decides", plan["concurrency"]["note"])
        text = "\n".join(progress.plan_text(plan))
        self.assertIn("4 scenario(s)", text)
        self.assertIn("6 Minecraft launch(es)", text)

    def test_launch_counts_by_kind(self):
        self.assertEqual(0, progress.scenario_launches({"kind": "eula-preflight"}))
        self.assertEqual(6, progress.scenario_launches({"kind": "portability"}))
        self.assertEqual(1, progress.scenario_launches({"kind": "client-probe"}))

    def test_runner_plan_option_builds_nothing(self):
        env = dict(os.environ, UNIFIED_ACCEPTANCE_HISTORY=str(self.root / "history.jsonl"))
        done = subprocess.run([sys.executable, str(HERE / "runner.py"), "--profile", "fast", "--feature", "settings",
                               "--plan", "json"], capture_output=True, text=True, env=env, timeout=120)
        self.assertEqual(0, done.returncode, done.stderr)
        data = json.loads(done.stdout)
        self.assertEqual(3, data["plan"]["totals"]["scenarios"])
        self.assertIsNone(data["eta"]["low_seconds"], "no history: unavailable, not invented")
        self.assertFalse((self.root / "history.jsonl").exists(), "a plan preview records nothing")


class TrackerTest(Directory):
    def tracker(self, cases, jobs=2, history=None, extra=None, phases=()):
        self.clock = Clock()
        self.wall = Clock(1.7e9)
        return progress.Tracker(self.root, make_plan(cases, jobs, phases=phases), history=history,
                                source={"commit": "abc"}, profile="fast", extra=extra, clock=self.clock,
                                wall=self.wall, min_interval=0)

    def test_counters_follow_states_and_verdicts(self):
        tracker = self.tracker([case("A"), case("B"), case("C"), case("D")])
        tracker.admitted("A")
        tracker.waiting("B", "GPU 70% busy")
        snap = tracker.snapshot()["progress"]
        self.assertEqual((0, 1, 1, 2), (snap["completed"], snap["running"], snap["waiting"], snap["pending"]))
        tracker.finished("A", {"status": "PASS"})
        tracker.finished("C", {"status": "BLOCKED", "detail": "fixture missing"})
        tracker.admitted("B")
        tracker.finished("B", {"status": "RESOURCE_INTERRUPTED"})
        tracker.finished("D", {"status": "FAIL"})
        snap = tracker.snapshot()["progress"]
        self.assertEqual(4, snap["completed"])
        self.assertEqual(100.0, snap["percent"])
        self.assertEqual({"PASS": 1, "FAIL": 1, "BLOCKED": 1, "RESOURCE_INTERRUPTED": 1},
                         {k: v for k, v in snap["counts"].items() if v})

    def test_wall_time_is_not_the_sum_of_concurrent_scenarios(self):
        tracker = self.tracker([case("A"), case("B")])
        tracker.admitted("A")
        tracker.admitted("B")
        self.clock.advance(100)
        tracker.finished("A", {"status": "PASS"})
        tracker.finished("B", {"status": "PASS"})
        times = tracker.snapshot()["time"]
        self.assertEqual(100.0, times["wall_seconds"])
        self.assertEqual(200.0, times["scenario_seconds"])
        self.assertEqual(2.0, times["parallelism"])

    def test_resource_waits_stay_out_of_active_time_and_phases_are_timed(self):
        tracker = self.tracker([case("A")])
        tracker.waiting("A", "RAM: 2.0 GiB free")
        self.clock.advance(300)
        tracker.admitted("A")
        self.clock.advance(5)
        tracker.scenario_phase("A", "gate")
        self.clock.advance(20)
        tracker.scenario_phase("A", "startup")
        self.clock.advance(15)
        tracker.scenario_phase("A", "gameplay")
        self.clock.advance(40)
        tracker.scenario_phase("A", "validation")
        self.clock.advance(2)
        timing = tracker.finished("A", {"status": "PASS"})
        self.assertEqual({"admission": 300.0, "gate": 20.0}, timing["waits"])
        self.assertEqual(62.0, timing["active_seconds"], "5 preparing + 15 startup + 40 gameplay + 2 validation")
        self.assertEqual({"preparing": 5.0, "startup": 15.0, "gameplay": 40.0, "validation": 2.0}, timing["phases"])
        self.assertEqual(300.0, tracker.snapshot()["time"]["admission_wait_seconds"])

    def test_a_scenario_never_admitted_records_no_duration_sample(self):
        history = progress.History(self.root / "h.jsonl")
        tracker = self.tracker([case("A")], history=history)
        tracker.waiting("A", "pressure HIGH")
        self.clock.advance(1800)
        tracker.finished("A", {"status": "BLOCKED_RESOURCES", "detail": "not admitted"})
        self.assertEqual([], [r for r in history.records if r["kind"] == "scenario"])

    def test_finished_samples_keep_their_verdict(self):
        history = progress.History(self.root / "h.jsonl")
        tracker = self.tracker([case("A"), case("B")], history=history)
        for name, verdict in (("A", "PASS"), ("B", "FAIL")):
            tracker.admitted(name)
            self.clock.advance(30)
            tracker.finished(name, {"status": verdict})
        samples = progress.History(self.root / "h.jsonl").records
        self.assertEqual(["PASS", "FAIL"], [r["status"] for r in samples if r["kind"] == "scenario"])

    def test_close_marks_interruption_and_unrun_scenarios(self):
        tracker = self.tracker([case("A"), case("B"), case("C")])
        tracker.admitted("A")
        tracker.finished("A", {"status": "PASS"})
        tracker.admitted("B")
        tracker.close("interrupted", 130, "interrupted by a signal")
        tracker.close("finished", 0)  # the first close wins
        record = progress.read_status(self.root / "status.json")
        self.assertEqual("interrupted", record["state"])
        self.assertEqual(2, record["verdict"]["not_run"])
        self.assertFalse(record["verdict"]["passed"])
        self.assertEqual(("interrupted", "interrupted by a signal"), progress.classify(record))
        self.assertEqual((1, 0, 1), (record["progress"]["stopped"], record["progress"]["running"],
                                     record["progress"]["pending"]), "the running scenario is stopped, not running")
        self.assertEqual("preparing", record["scenarios"][1]["stopped_in"])
        self.assertIn("stopped 1", progress.summary_line(record))

    def test_run_phases_are_recorded_in_order(self):
        tracker = self.tracker([case("A")])
        with tracker.phase("distribution"):
            self.clock.advance(40)
        tracker.begin_phase("scenarios")
        self.clock.advance(5)
        phases = tracker.snapshot()["phases"]
        self.assertEqual([("planning", None), ("distribution", "done"), ("scenarios", "active")][1:],
                         [(p["name"], p["state"]) for p in phases])
        self.assertEqual(40.0, phases[0]["seconds"])

    def test_status_record_is_versioned_and_carries_identity(self):
        tracker = self.tracker([case("A")], extra=lambda: {"instances_reserved": 1, "test_jvms": 1, "ceiling": 6})
        record = json.loads((self.root / "status.json").read_text())
        self.assertEqual((progress.SCHEMA, progress.VERSION), (record["schema"], record["version"]))
        self.assertEqual(os.getpid(), record["process"]["pid"])
        self.assertEqual("abc", record["run"]["commit"])
        self.assertEqual("running", progress.classify(record, now=self.wall.now)[0])
        self.assertEqual(6, record["resources"]["ceiling"])
        tracker.close("finished", 0)


class HistoryAndEtaTest(Directory):
    def history_with(self, durations, case_id="A", status="PASS", **overrides):
        history = progress.History(self.root / "h.jsonl")
        base = {"kind": "scenario", "case": case_id, "minecraft": "26.3", "environment": None, "instances": "c1s0",
                "profile_class": "fast", "launch": "direct", "definition": None}
        base.update(overrides)
        history.append([dict(base, status=status, active=d) for d in durations])
        return history

    def query(self, **overrides):
        return dict({"case": "A", "minecraft": "26.3", "environment": None, "instances": "c1s0",
                     "profile_class": "fast", "launch": "direct", "definition": None}, **overrides)

    def test_estimates_use_only_successful_comparable_samples(self):
        history = self.history_with([60, 62, 58, 61, 59])
        history.append([{"kind": "scenario", "case": "A", "minecraft": "26.3", "instances": "c1s0",
                         "status": "FAIL", "active": 900}])
        estimate = history.scenario_estimate(self.query())
        self.assertEqual(60, estimate["typical"])
        self.assertLess(estimate["high"], 70, "the 900 s failure is not a duration sample")
        self.assertIsNone(history.scenario_estimate(self.query(case="B")), "first-time scenario")
        self.assertIsNone(history.scenario_estimate(self.query(minecraft="26.4")))

    def test_outliers_are_dropped_and_ranges_never_collapse(self):
        estimate = progress.spread([60, 61, 59, 62, 60, 600])
        self.assertLess(estimate["high"], 100)
        single = progress.spread([100])
        self.assertLess(single["low"], 100)
        self.assertGreater(single["high"], 100)

    def test_changed_definition_and_other_environments_lower_confidence(self):
        history = self.history_with([60, 61, 62], definition="old", environment="optimized")
        self.assertEqual("low", history.scenario_estimate(self.query(definition="new",
                                                                     environment="optimized"))["confidence"])
        self.assertEqual("low", history.scenario_estimate(self.query(definition="old"))["confidence"],
                         "only another environment's samples")
        self.assertEqual("high", history.scenario_estimate(self.query(definition="old",
                                                                      environment="optimized"))["confidence"])

    def test_imported_samples_never_reach_high_confidence(self):
        history = self.history_with([60] * 5, imported=True, definition=None)
        self.assertEqual("medium", history.scenario_estimate(self.query(definition="x"))["confidence"])

    def test_stale_records_and_torn_lines_are_ignored(self):
        path = self.root / "h.jsonl"
        old = {"v": 1, "kind": "scenario", "case": "A", "minecraft": "26.3", "instances": "c1s0", "status": "PASS",
               "active": 10, "at": time.time() - progress.HISTORY_MAX_AGE - 10}
        path.write_text(json.dumps(old) + "\n{\"torn\n")
        self.assertEqual([], progress.History(path).records)

    def test_history_is_bounded(self):
        history = progress.History(self.root / "h.jsonl")
        with patch.object(progress, "HISTORY_LIMIT_LINES", 50), patch.object(progress, "HISTORY_PER_KEY", 10):
            for _ in range(6):
                history.append([{"kind": "scenario", "case": "A", "minecraft": "26.3", "instances": "c1s0",
                                 "status": "PASS", "active": 1}] * 10)
        self.assertLessEqual(len((self.root / "h.jsonl").read_text().splitlines()), 50)

    def test_eta_without_history_is_unavailable(self):
        eta = progress.estimate_remaining([], [{"id": "A", "estimate": None}, {"id": "B", "estimate": None}],
                                          {"optimistic": 2, "pessimistic": 1, "observed": True})
        self.assertIsNone(eta["low_seconds"])
        self.assertEqual("none", eta["confidence"])
        self.assertIn("2 of 2", eta["basis"])
        self.assertIn("unavailable", progress.eta_text(eta))

    def test_eta_accounts_for_parallel_execution(self):
        e = {"low": 50, "typical": 60, "high": 70, "samples": 5, "confidence": "high"}
        pending = [{"id": c, "estimate": e} for c in "ABCD"]
        sequential = progress.estimate_remaining([], pending, {"optimistic": 1, "pessimistic": 1, "observed": True})
        parallel = progress.estimate_remaining([], pending, {"optimistic": 4, "pessimistic": 2, "observed": True})
        self.assertEqual((200, 280), (sequential["low_seconds"], sequential["high_seconds"]))
        self.assertEqual((50, 140), (parallel["low_seconds"], parallel["high_seconds"]))
        self.assertEqual("high", parallel["confidence"])

    def test_running_scenarios_count_their_elapsed_time(self):
        e = {"low": 50, "typical": 60, "high": 70, "samples": 5, "confidence": "high"}
        eta = progress.estimate_remaining([{"estimate": e, "elapsed": 40}], [],
                                          {"optimistic": 1, "pessimistic": 1, "observed": True})
        self.assertEqual((10, 30), (eta["low_seconds"], eta["high_seconds"]))
        overrun = progress.estimate_remaining([{"estimate": e, "elapsed": 500}], [],
                                              {"optimistic": 1, "pessimistic": 1, "observed": True})
        self.assertEqual(0, overrun["low_seconds"])
        self.assertEqual("low", overrun["confidence"])

    def test_some_unknown_scenarios_lower_confidence_and_blocked_admission_is_separate(self):
        e = {"low": 50, "typical": 60, "high": 70, "samples": 5, "confidence": "high"}
        eta = progress.estimate_remaining([], [{"id": "A", "estimate": e}, {"id": "B", "estimate": e},
                                               {"id": "C", "estimate": None}],
                                          {"optimistic": 1, "pessimistic": 1, "observed": True}, blocked=True)
        self.assertEqual("low", eta["confidence"])
        self.assertEqual(["C"], eta["unknown_scenarios"])
        self.assertEqual("unknown", eta["resource_wait"])
        self.assertIn("unknown resource wait", progress.eta_text(eta))

    def test_exclusive_scenarios_hold_every_worker(self):
        self.assertEqual(20, progress.simulate(2, [], [(10, False), (10, False), (10, True)]))
        self.assertEqual(30, progress.simulate(2, [], [(10, False), (10, True), (10, False)]))

    def test_tracker_eta_uses_history_and_updates_as_scenarios_run(self):
        history = self.history_with([60, 62, 58, 61, 59], case_id="A", definition=None)
        history.append([dict(r, case="B") for r in history.records])
        clock = Clock()
        tracker = progress.Tracker(self.root, make_plan([case("A"), case("B")], jobs=1), history=history,
                                   profile="fast", clock=clock, min_interval=0)
        first = tracker.eta(clock())
        self.assertIsNotNone(first["low_seconds"])
        tracker.admitted("A")
        clock.advance(55)
        later = tracker.eta(clock())
        self.assertLess(later["high_seconds"], first["high_seconds"])
        tracker.close("finished", 0)


class StatusRecordTest(Directory):
    def record(self, **overrides):
        base = {"schema": progress.SCHEMA, "version": 1, "state": "running", "updated_epoch": time.time(),
                "process": progress.process_identity()}
        base.update(overrides)
        return base

    def test_live_writer_with_fresh_heartbeat_is_running(self):
        self.assertEqual("running", progress.classify(self.record())[0])

    def test_silent_live_writer_is_stale_never_healthy(self):
        state, reason = progress.classify(self.record(updated_epoch=time.time() - 600))
        self.assertEqual("stale", state)
        self.assertIn("silent", reason)

    @unittest.skipUnless(sys.platform == "linux", "liveness by /proc start time and POSIX replace semantics")
    def test_dead_writer_is_abandoned(self):
        child = subprocess.Popen([sys.executable, "-c", "pass"])
        identity = progress.process_identity(child.pid)
        child.wait()
        self.assertEqual("abandoned", progress.classify(self.record(process=identity))[0])

    @unittest.skipUnless(sys.platform == "linux", "liveness by /proc start time and POSIX replace semantics")
    def test_a_reused_pid_is_not_the_writer(self):
        identity = dict(progress.process_identity(), start_ticks=1)
        self.assertEqual("abandoned", progress.classify(self.record(process=identity))[0])

    def test_finished_records_report_their_verdict(self):
        record = self.record(state="finished", verdict={"summary": "finished: 3 PASS"})
        self.assertEqual(("finished", "finished: 3 PASS"), progress.classify(record))

    def test_missing_foreign_and_newer_records_are_refused(self):
        with self.assertRaisesRegex(ValueError, "no status record"):
            progress.read_status(self.root / "status.json")
        (self.root / "status.json").write_text('{"schema": "other"}')
        with self.assertRaisesRegex(ValueError, "not a"):
            progress.read_status(self.root / "status.json")
        (self.root / "status.json").write_text(json.dumps({"schema": progress.SCHEMA, "version": 99}))
        with self.assertRaisesRegex(ValueError, "version 99"):
            progress.read_status(self.root / "status.json")

    @unittest.skipUnless(sys.platform == "linux", "liveness by /proc start time and POSIX replace semantics")
    def test_concurrent_readers_never_see_partial_json(self):
        path = self.root / "status.json"
        progress.atomic_write_json(path, {"n": 0, "pad": "x" * 100000})
        stop = threading.Event()
        errors = []

        def writer():
            n = 0
            while not stop.is_set():
                n += 1
                progress.atomic_write_json(path, {"n": n, "pad": "x" * 100000})

        thread = threading.Thread(target=writer)
        thread.start()
        try:
            for _ in range(300):
                try:
                    json.loads(path.read_text())
                except ValueError as error:
                    errors.append(error)
        finally:
            stop.set()
            thread.join()
        self.assertEqual([], errors)
        self.assertEqual([], list(self.root.glob(".*.tmp")), "no temporary files left behind")

    def test_status_cli_inspects_without_touching_the_run(self):
        run = self.root / "run-test"
        run.mkdir()
        clock = Clock()
        tracker = progress.Tracker(run, make_plan([case("A"), case("B")]), clock=clock, min_interval=0)
        tracker.admitted("A")
        before = (run / "status.json").read_bytes()
        out = io.StringIO()
        with patch.object(status_cli, "EVIDENCE", self.root), patch("sys.stdout", out):
            code = status_cli.main(["show", "run-test", "--json"])
        self.assertEqual(3, code, "running")
        self.assertEqual("running", json.loads(out.getvalue())["classification"]["state"])
        self.assertEqual(before, (run / "status.json").read_bytes(), "reading changes nothing")
        tracker.finished("A", {"status": "PASS"})
        tracker.close("finished", 1)
        with patch.object(status_cli, "EVIDENCE", self.root), patch("sys.stdout", io.StringIO()):
            self.assertEqual(1, status_cli.main(["show", "run-test"]))
            self.assertEqual(2, status_cli.main(["show", "run-missing"]))

    def test_history_import_reads_earlier_results_once(self):
        run = self.root / "run-old"
        run.mkdir()
        (run / "results.json").write_text(json.dumps({"profile": "fast", "source": {}, "results": [
            {"id": "AT1-SETTINGS+optimized", "status": "PASS", "seconds": 21.0, "environment": "optimized",
             "diagnostics": {"instances": {"client": 1}, "launchers": ["direct"]}}]}))
        history = progress.History(self.root / "h.jsonl")
        self.assertEqual(1, status_cli.import_results([self.root], history))
        self.assertEqual(0, status_cli.import_results([self.root], history), "each run once")
        estimate = history.scenario_estimate({"case": "AT1-SETTINGS", "minecraft": "26.3",
                                              "environment": "optimized", "instances": "c1s0",
                                              "profile_class": "fast", "launch": "direct", "definition": "d"})
        self.assertEqual(21.0, estimate["typical"])


class OutputTest(Directory):
    def snapshot(self, width_ids=("AT2-ZOOM+optimized",)):
        clock = Clock()
        tracker = progress.Tracker(self.root, make_plan([case(i) for i in (*width_ids, "WAITER", "LATER")]),
                                   clock=clock, min_interval=0,
                                   extra=lambda: {"instances_reserved": 1, "test_jvms": 1, "ceiling": 6,
                                                  "pressure": "NORMAL"})
        tracker.admitted(width_ids[0])
        tracker.scenario_phase(width_ids[0], "gameplay")
        tracker.waiting("WAITER", "GPU 75% busy: the PO's 40% headroom would be used")
        clock.advance(65)
        return tracker.snapshot()

    def test_block_separates_gameplay_from_resource_waits_and_fits_the_width(self):
        snap = self.snapshot()
        for width in (200, 80, 50):
            lines = progress.render_block(snap, width)
            self.assertTrue(all(len(line) < width for line in lines), lines)
        lines = progress.render_block(snap, 200)
        self.assertIn("0/3", lines[0])
        self.assertTrue(any(line.startswith("  RUN  AT2-ZOOM+optimized") and "gameplay 1m05s" in line
                            for line in lines))
        self.assertTrue(any(line.startswith("  WAIT WAITER") and "GPU 75% busy" in line for line in lines))

    def test_summary_line_for_logs(self):
        line = progress.summary_line(self.snapshot())
        self.assertTrue(line.startswith("[progress] 0/3 done (0%)"))
        for part in ("PASS 0", "FAIL 0", "BLOCKED 0", "INTERRUPTED 0", "running 1", "waiting 1", "pending 1",
                     "JVMs 1 live/1 reserved (ceiling 6)"):
            self.assertIn(part, line)
        self.assertNotIn("\x1b", line)

    def test_live_console_redraws_only_whole_lines(self):
        stream = io.StringIO()
        console = progress.LiveConsole(stream, None, size=lambda: os.terminal_size((80, 24)))
        console.update(self.snapshot())
        console.write("partial ")
        self.assertEqual("", stream.getvalue(), "no half line reaches the terminal")
        console.write("line\n")
        out = stream.getvalue()
        self.assertIn("partial line\n", out)
        self.assertIn("Acceptance 0/3", out)
        console.write("next\n")
        self.assertIn("\x1b[1A\x1b[2K", stream.getvalue(), "the previous block is erased before output")
        console.stop()

    @unittest.skipUnless(sys.platform == "linux", "liveness by /proc start time and POSIX replace semantics")
    def test_mode_selection(self):
        class Tty(io.StringIO):
            def isatty(self):
                return True
        self.assertEqual("live", progress.progress_mode("auto", Tty(), {"TERM": "xterm"}))
        self.assertEqual("lines", progress.progress_mode("auto", io.StringIO(), {"TERM": "xterm"}))
        self.assertEqual("lines", progress.progress_mode("auto", Tty(), {"TERM": "xterm", "CI": "true"}))
        self.assertEqual("lines", progress.progress_mode("auto", Tty(), {"TERM": "dumb"}))
        self.assertEqual("off", progress.progress_mode("off", Tty(), {}))

    def test_line_reporter_prints_periodically(self):
        out = io.StringIO()
        tracker = progress.Tracker(self.root, make_plan([case("A")]), min_interval=0)
        reporter = progress.LineReporter(tracker, interval=0.05, out=out)
        reporter.start()
        time.sleep(0.3)
        reporter.stop()
        lines = [line for line in out.getvalue().splitlines() if line]
        self.assertGreaterEqual(len(lines), 2)
        self.assertTrue(all(line.startswith("[progress] 0/1 done") for line in lines))


class RunnerIntegrationTest(Directory):
    """The runner's hooks: log markers, phase routing and the real scheduler driving the tracker."""

    def test_gameplay_marker_is_found_even_across_reads(self):
        import runner
        log = self.root / "launch.log"
        log.write_bytes(b"[main/INFO] Loading Minecraft\n[Render thread/INFO] Sound engine sta")
        watch = runner.GameplayWatch(log)
        self.assertFalse(watch.poll(), "startup still in progress")
        with log.open("ab") as output:
            output.write(b"rted\n")
        self.assertTrue(watch.poll())
        server = self.root / "server.log"
        server.write_bytes(b"[Server thread/INFO]: Done (3.2s)! For help, type \"help\"\n")
        self.assertTrue(runner.GameplayWatch(server).poll())
        self.assertFalse(runner.GameplayWatch(self.root / "missing.log").poll())

    def test_track_routes_phases_of_the_current_scenario_only(self):
        import runner
        tracker = progress.Tracker(self.root, make_plan([case("A")]), min_interval=0)
        tracker.admitted("A")
        with patch.dict(runner.RUN, {"tracker": tracker}):
            runner.CURRENT.case_id = None
            runner.track("gameplay")
            self.assertEqual("preparing", tracker.snapshot()["scenarios"][0]["phase"], "no scenario on this thread")
            runner.CURRENT.case_id = "A"
            runner.track("startup", "1/2")
            scenario = tracker.snapshot()["scenarios"][0]
            self.assertEqual(("startup", "1/2"), (scenario["phase"], scenario["launch"]))
        runner.CURRENT.case_id = None

    def test_scheduler_waits_are_visible_and_final_counters_exact(self):
        import runner
        cases = [case("A"), case("B"), case("C")]
        tracker = progress.Tracker(self.root, make_plan(cases, jobs=2), min_interval=0)
        refusals = {"B": 2}
        seen_waiting = []

        def admit(item, running):
            if refusals.get(item["id"], 0) > 0:
                refusals[item["id"]] -= 1
                tracker.waiting(item["id"], "GPU busy")
                seen_waiting.append(tracker.snapshot()["progress"]["waiting"])
                return None
            tracker.admitted(item["id"])
            return True

        def run(item):
            time.sleep(0.05)
            return {"id": item["id"], "status": {"A": "PASS", "B": "PASS", "C": "BLOCKED"}[item["id"]],
                    "detail": "x"}

        runner.schedule(cases, 2, run, lambda item, result: tracker.finished(item["id"], result), admit)
        snap = tracker.snapshot()
        self.assertIn(1, seen_waiting, "a refused scenario is shown as waiting, not running")
        self.assertEqual(3, snap["progress"]["completed"])
        self.assertEqual((2, 1), (snap["progress"]["counts"]["PASS"], snap["progress"]["counts"]["BLOCKED"]))
        b = next(s for s in snap["scenarios"] if s["id"] == "B")
        self.assertIn("admission", b["waits"])
        tracker.close("finished", 1)


class ValidationPlanTest(Directory):
    def setUp(self):
        super().setUp()
        patcher = patch.object(validation_plan, "PLANS", self.root / "plans")
        patcher.start()
        self.addCleanup(patcher.stop)
        fast = patch.object(validation_plan.PlanRunner, "poll", 0.05)
        fast.start()
        self.addCleanup(fast.stop)
        self.quiet = patch("sys.stdout", io.StringIO())
        self.quiet.start()
        self.addCleanup(self.quiet.stop)

    def cli(self, *argv):
        return validation_plan.main(list(argv))

    def plan(self):
        return validation_plan.load(validation_plan.plan_dir("m"))

    def py(self, code):
        return ["--", sys.executable, "-c", code]

    def test_repeated_tasks_run_consecutively_and_aggregate(self):
        self.cli("create", "m", "--title", "milestone")
        self.cli("add", "m", "unit", *self.py("pass"))
        self.cli("add", "m", "paper", "--repeat", "3", *self.py("pass"))
        self.assertEqual(0, self.cli("run", "m", "--interval", "999"))
        plan = self.plan()
        self.assertEqual(["passed", "passed"], [validation_plan.task_state(t) for t in plan["tasks"]])
        self.assertEqual([1, 2, 3], [a["rep"] for a in plan["tasks"][1]["attempts"]])
        info = validation_plan.summary(plan)
        self.assertEqual({"total": 4, "done": 4}, info["repetitions"])
        self.assertEqual(0, info["eta"]["high_seconds"])

    def test_completed_tasks_are_never_rerun_and_new_tasks_are_picked_up(self):
        self.cli("create", "m")
        marker = self.root / "count"
        self.cli("add", "m", "once", *self.py(f"open({str(marker)!r}, 'a').write('x')"))
        self.cli("run", "m")
        self.cli("add", "m", "later", *self.py("pass"))
        self.cli("run", "m")
        self.cli("run", "m")
        self.assertEqual("x", marker.read_text(), "the completed task ran once")
        self.assertEqual("passed", validation_plan.task_state(self.plan()["tasks"][1]))

    def test_failures_are_kept_and_retry_is_explicit(self):
        self.cli("create", "m")
        flag = self.root / "ok"
        self.cli("add", "m", "flaky", *self.py(f"import os,sys; sys.exit(0 if os.path.exists({str(flag)!r}) else 1)"))
        self.cli("add", "m", "after", "--after", "flaky", *self.py("pass"))
        self.assertEqual(1, self.cli("run", "m"))
        plan = self.plan()
        self.assertEqual(["failed", "pending"], [validation_plan.task_state(t) for t in plan["tasks"]])
        self.assertEqual((False, "after flaky (failed)"), validation_plan.ready(plan, plan["tasks"][1]))
        self.cli("run", "m")
        self.assertEqual(1, len(self.plan()["tasks"][0]["attempts"]), "no silent rerun")
        flag.touch()
        self.cli("retry", "m", "flaky")
        self.assertEqual(0, self.cli("run", "m"))
        plan = self.plan()
        self.assertEqual(["passed", "passed"], [validation_plan.task_state(t) for t in plan["tasks"]])
        self.assertEqual(["failed", "passed"], [a["state"] for a in plan["tasks"][0]["attempts"]])

    @unittest.skipUnless(sys.platform == "linux", "liveness by /proc start time and POSIX replace semantics")
    def test_interrupted_attempts_resume_without_duplicating_completed_ones(self):
        self.cli("create", "m")
        self.cli("add", "m", "task", "--repeat", "3", *self.py("pass"))
        directory = validation_plan.plan_dir("m")
        plan = self.plan()
        task = plan["tasks"][0]
        task["attempts"] = [{"rep": 1, "state": "passed", "started_epoch": 1.0, "ended_epoch": 2.0},
                            {"rep": 2, "state": "running", "started_epoch": 3.0}]
        gone = subprocess.Popen([sys.executable, "-c", "pass"])
        identity = progress.process_identity(gone.pid)
        gone.wait()
        plan["runner"] = {"process": identity}
        validation_plan.save(directory, plan)
        self.assertEqual("abandoned", validation_plan.runner_state(self.plan())[0])
        self.assertEqual(0, self.cli("run", "m"))
        attempts = self.plan()["tasks"][0]["attempts"]
        self.assertEqual([(1, "passed"), (2, "interrupted"), (2, "passed"), (3, "passed")],
                         [(a["rep"], a["state"]) for a in attempts])

    def test_blocked_runner_verdicts_and_manual_blocks(self):
        status = {"progress": {"counts": {"PASS": 2, "BLOCKED_RESOURCES": 1}}}
        self.assertEqual("blocked", validation_plan.judge(["runner.py"], 1, status)[0])
        status["progress"]["counts"]["FAIL"] = 1
        self.assertEqual("failed", validation_plan.judge(["runner.py"], 1, status)[0])
        self.assertEqual("interrupted", validation_plan.judge(["x"], 130, None)[0])
        self.cli("create", "m")
        self.cli("add", "m", "needs-fixture", *self.py("pass"))
        self.cli("block", "m", "needs-fixture", "--reason", "PO fixture missing")
        self.cli("run", "m")
        task = self.plan()["tasks"][0]
        self.assertEqual("blocked", validation_plan.task_state(task))
        self.assertEqual([], task["attempts"])

    def test_runner_tasks_link_their_status_and_counts(self):
        self.cli("create", "m")
        fake_runner = self.root / "tests/acceptance/runner.py"
        fake_runner.parent.mkdir(parents=True)
        evidence = self.root / "run-x"
        evidence.mkdir()
        fake_runner.write_text(
            "import json, os, sys\n"
            f"sys.path.insert(0, {str(HERE)!r})\n"
            "import progress\n"
            f"t = progress.Tracker({str(evidence)!r}, {{'scenarios': [{{'id': 'A', 'index': 0}}, "
            "{'id': 'B', 'index': 1}], 'minecraft': ['26.3'], 'concurrency': {'limit': 1}, 'preparation': {}}, "
            "link=os.environ['UNIFIED_VALIDATION_LINK'], min_interval=0)\n"
            "for c, v in (('A', 'PASS'), ('B', 'FAIL')):\n"
            "    t.admitted(c); t.finished(c, {'status': v})\n"
            "t.close('finished', 1)\n"
            "sys.exit(1)\n")
        self.cli("add", "m", "fast", "--no-preview", "--", sys.executable, str(fake_runner))
        self.assertEqual(1, self.cli("run", "m"))
        plan = self.plan()
        attempt = plan["tasks"][0]["attempts"][0]
        self.assertEqual("failed", attempt["state"])
        self.assertEqual(str(evidence), attempt["evidence"])
        counts = validation_plan.summary(plan)["scenario_counts"]
        self.assertEqual((1, 1), (counts["PASS"], counts["FAIL"]))

    def test_the_runner_is_recognised_with_either_path_separator(self):
        self.assertTrue(validation_plan.is_runner(["python", r"D:\a\Unified\tests\acceptance\runner.py"]))
        self.assertTrue(validation_plan.is_runner(["python3", "tests/acceptance/runner.py"]))
        self.assertFalse(validation_plan.is_runner(["python3", "tests/other/runner_check.py"]))

    def test_eta_lists_unknown_tasks_instead_of_guessing(self):
        self.cli("create", "m")
        self.cli("add", "m", "done", *self.py("pass"))
        self.cli("run", "m")
        self.cli("add", "m", "new", *self.py("pass"))
        plan = self.plan()
        eta = validation_plan.plan_eta(plan)
        self.assertEqual(["new"], eta["unknown_tasks"])
        self.assertFalse(eta["complete"])
        self.assertIn("remaining unknown", "\n".join(validation_plan.describe(plan)))
        plan["tasks"][0]["repeat"] = 2  # one more repetition of a task with a passed one: estimated from it
        self.assertNotIn("done", validation_plan.plan_eta(plan)["unknown_tasks"])

    def test_parallel_jobs_run_independent_tasks_together(self):
        self.cli("create", "m", "--jobs", "2")
        stamps = self.root / "stamps"
        stamps.mkdir()
        code = ("import time, pathlib, sys; p = pathlib.Path(sys.argv[1]); p.write_text(str(time.time())); "
                "time.sleep(1.5)")
        for name in ("a", "b"):
            self.cli("add", "m", name, "--", sys.executable, "-c", code, str(stamps / name))
        started = time.monotonic()
        self.assertEqual(0, self.cli("run", "m"))
        self.assertLess(time.monotonic() - started, 5.5, "both ran at once")
        a, b = (float((stamps / n).read_text()) for n in ("a", "b"))
        self.assertLess(abs(a - b), 1.4)


if __name__ == "__main__":
    unittest.main()
