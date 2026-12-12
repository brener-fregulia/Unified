"""Regressions for result classification and AT1 evidence requirements."""

import tempfile
from pathlib import Path
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET

import runner


class RunnerTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.evidence = Path(directory.name)
        self.case = {"id": "AT1-SETTINGS"}
        (self.evidence / "launch.log").write_text("OpenAL initialized on device No Output\n")

    def result(self, *, code=0, timed_out=False, cleaned=True):
        return runner.resolve_game_result(self.case, code, timed_out, cleaned, self.evidence)[0]

    def verdict(self, status):
        (self.evidence / "verdict.txt").write_text(status + "\n")

    def test_zero_exit_without_verdict_is_failure(self):
        self.assertEqual("FAIL", self.result())

    def test_completion_requires_framebuffer_normal_exit_and_silent_device(self):
        self.verdict("AT1-SETTINGS PASS")
        self.assertEqual("FAIL", self.result())
        screenshots = self.evidence / "screenshots"
        screenshots.mkdir()
        (screenshots / "0000_acceptance-complete.png").touch()
        self.assertEqual("PASS", self.result())
        (self.evidence / "launch.log").write_text("OpenAL initialized on device OpenAL Soft on No Output\n")
        self.assertEqual("PASS", self.result())
        self.assertEqual("FAIL", self.result(code=1))
        self.assertEqual("FAIL", self.result(timed_out=True))
        self.assertEqual("FAIL", self.result(cleaned=False))
        (self.evidence / "launch.log").write_text("Sound engine started\n")
        self.assertEqual("BLOCKED", self.result())

    def test_blocked_and_foreign_signals_never_pass(self):
        self.verdict("AT1-SETTINGS BLOCKED no audio")
        self.assertEqual("BLOCKED", self.result(code=1))
        self.verdict("AT1-SOUND PASS")
        self.assertEqual("FAIL", self.result())

    def test_eula_requires_one_explicit_true_and_never_creates_a_file(self):
        with patch.object(runner, "EULA_FIXTURE", self.evidence.resolve()):
            path = self.evidence / "eula.txt"
            self.assertEqual("BLOCKED", runner.eula_preflight()[0])
            self.assertFalse(path.exists())
            with patch.object(Path, "read_text", return_value="eula=false\neula=true\n"):
                self.assertEqual("BLOCKED", runner.eula_preflight()[0])
            with patch.object(Path, "read_text", return_value="eula=true\n"):
                self.assertEqual("NOT_APPLICABLE", runner.eula_preflight()[0])
            self.assertFalse(path.exists())

    def test_junit_keeps_failure_and_blocked_verdicts(self):
        statuses = ("PASS", "FAIL", "BLOCKED", "NOT_APPLICABLE")
        runner.write_reports(self.evidence, [
            {"id": status, "status": status, "seconds": 0, "detail": status, "evidence": []}
            for status in statuses
        ])
        root = ET.parse(self.evidence / "junit.xml").getroot()
        self.assertEqual("1", root.get("failures"))
        self.assertEqual("2", root.get("skipped"))
        self.assertEqual(["BLOCKED", "NOT_APPLICABLE"], [e.get("type") for e in root.findall(".//skipped")])


    def test_renderer_startup_failure_is_blocked(self):
        (self.evidence / "launch.log").write_text("Failed to create window\n")
        self.assertEqual("BLOCKED", self.result(code=1))

    def test_windows_native_graphics_failure_is_blocked_only_during_startup(self):
        error = ("No context is current or a function that is not available in the current context\n"
                 "at com.mojang.renderpearl.backend.opengl.GlBackend.createDevice\n")
        log = self.evidence / "launch.log"
        with patch.object(runner.sys, "platform", "win32"):
            log.write_text(error)
            self.assertEqual("BLOCKED", self.result(code=1))
            log.write_text("Using graphics backend OpenGL\n" + error)
            self.assertEqual("FAIL", self.result(code=1))

    def test_restart_requires_its_own_completion_and_preserves_config(self):
        profile = self.evidence / "profile"
        profile.mkdir()
        evidence = self.evidence / "evidence"
        evidence.mkdir()
        case = {"id": "AT2-RESTART", "tasks": ["first", "second"]}

        def launch(command, log, timeout, env):
            log.write_text("OpenAL initialized on device No Output\n")
            if command[-1] == "first":
                (profile / "config.json").write_text("kept")
                (profile / "verdict.txt").write_text("AT2-RESTART PASS\n")
                screenshots = profile / "screenshots"
                screenshots.mkdir()
                (screenshots / "acceptance-complete.png").touch()
            else:
                self.assertEqual("kept", (profile / "config.json").read_text())
                self.assertFalse((profile / "verdict.txt").exists())
                self.assertFalse((profile / "screenshots").exists())
            return 0, False, True

        with patch.object(runner, "launch", side_effect=launch):
            status, reason = runner.run_phases(case, evidence, profile, 30, {}, False)
        self.assertEqual("FAIL", status)
        self.assertIn("second", reason)
        self.assertTrue((evidence / "phase-1/screenshots/acceptance-complete.png").exists())


class ProfileTest(unittest.TestCase):
    def test_renderers_are_recorded_and_software_rasterizers_flagged(self):
        with tempfile.TemporaryDirectory() as name:
            evidence = Path(name)
            (evidence / "host").mkdir()
            (evidence / "launch.log").write_text(
                "[Render thread/INFO] (Minecraft) Using graphics device: AMD Radeon RX 9070 (radeonsi) (AMD)\n")
            (evidence / "host" / "launch.log").write_text(
                "[Render thread/INFO] (Minecraft) Using graphics device: llvmpipe (LLVM 20.1.2, 256 bits) (Mesa)\n")
            self.assertEqual({"AMD": False, "llvmpipe": True},
                             {r["device"].split()[0]: r["software"] for r in runner.read_renderers(evidence)})

    def test_profiles_cover_every_formal_acceptance_case_but_no_probe(self):
        manifest = runner.json.loads((runner.HERE / "cases.json").read_text())
        for profile, suites in runner.PROFILES.items():
            selected = {c["id"] for c in manifest["cases"] if set(suites) & set(c["suites"])}
            # Development spikes (R4-S0 and MV1) are evidence for a discovery, not formal acceptance.
            formal = {c["id"] for c in manifest["cases"] if c["kind"] not in ("server-spike", "client-probe")
                      and (c["expected"] == "PASS" or "at3" in c["suites"])}
            self.assertEqual(formal - {"AT1-FAILURE", "AT1-EULA", "AT1-TIMEOUT"}, selected, profile)

    def test_release_profile_refuses_an_uncommitted_tree(self):
        with patch.object(runner, "source_state", return_value={"commit": "abc", "dirty": True}), \
                patch.object(runner.sys, "argv", ["runner.py", "--profile", "release"]), \
                self.assertRaises(SystemExit) as stop:
            runner.main()
        self.assertEqual(2, stop.exception.code)


class FixtureTest(unittest.TestCase):
    """AT3: authorized fixtures block, lock, clean only run-created entries and never write eula.txt."""

    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name).resolve()
        self.fixture = self.root / "eula" / "fabric-26.3"
        self.evidence = self.root / "evidence"
        self.evidence.mkdir()
        for name, value in (("EULA_FIXTURE", self.fixture), ("FIXTURE_STATE", self.root / "state")):
            patcher = patch.object(runner, name, value)
            patcher.start()
            self.addCleanup(patcher.stop)
        self.case = {"id": "AT3-FABRIC-TCP", "fixture": "fabric-26.3"}

    def authorize(self, text="eula=true\n"):
        self.fixture.mkdir(parents=True)
        (self.fixture / "eula.txt").write_text(text)

    def test_missing_fixture_blocks_without_creating_it(self):
        status, detail = runner.with_fixture(self.case, self.evidence, lambda d: ("PASS", "ran"))
        self.assertEqual("BLOCKED", status)
        self.assertIn("missing PO-authorized fixture", detail)
        self.assertFalse(self.fixture.exists())

    def test_unaccepted_or_symlinked_eula_blocks(self):
        self.authorize("eula=false\n")
        self.assertEqual("BLOCKED", runner.with_fixture(self.case, self.evidence, lambda d: ("PASS", ""))[0])
        (self.fixture / "eula.txt").unlink()
        real = self.root / "elsewhere.txt"
        real.write_text("eula=true\n")
        (self.fixture / "eula.txt").symlink_to(real)
        self.assertEqual("BLOCKED", runner.with_fixture(self.case, self.evidence, lambda d: ("PASS", ""))[0])

    @unittest.skipUnless(runner.sys.platform == "linux", "AT3 fixtures run on Linux; elsewhere they are BLOCKED")
    def test_run_state_is_removed_and_eula_kept(self):
        self.authorize()
        (self.fixture / "notes").mkdir()

        def body(directory):
            (directory / "world").mkdir()
            (directory / "world" / "level.dat").write_text("x")
            (directory / "options.txt").write_text("maxFps:30\n")
            return "PASS", "ran"

        self.assertEqual(("PASS", "ran"), runner.with_fixture(self.case, self.evidence, body))
        self.assertEqual(["eula.txt", "notes"], sorted(p.name for p in self.fixture.iterdir()))
        self.assertEqual("eula=true\n", (self.fixture / "eula.txt").read_text())
        self.assertTrue((self.evidence / "fixture.json").is_file())

    @unittest.skipUnless(runner.sys.platform == "linux", "AT3 fixtures run on Linux; elsewhere they are BLOCKED")
    def test_changed_eula_fails_and_failure_still_cleans(self):
        self.authorize()

        def body(directory):
            (directory / "server.properties").write_text("")
            (directory / "eula.txt").write_text("eula=true\n#touched\n")
            return "PASS", "ran"

        self.assertEqual("FAIL", runner.with_fixture(self.case, self.evidence, body)[0])
        self.assertFalse((self.fixture / "server.properties").exists())

    @unittest.skipUnless(runner.sys.platform == "linux", "AT3 fixtures run on Linux; elsewhere they are BLOCKED")
    def test_interrupted_run_is_recovered_from_runner_state(self):
        self.authorize()
        (self.fixture / "world").mkdir()
        state = self.root / "state"
        state.mkdir()
        (state / "fabric-26.3.json").write_text('{"case": "x", "preexisting": ["eula.txt"]}')
        seen = []
        runner.with_fixture(self.case, self.evidence, lambda d: (seen.append(sorted(p.name for p in d.iterdir())),
                                                                  ("PASS", ""))[1])
        self.assertEqual([["eula.txt"]], seen)

    def test_authorized_fixture_is_blocked_off_linux_and_left_untouched(self):
        self.authorize()
        with patch.object(runner.sys, "platform", "win32"):
            status, detail = runner.with_fixture(self.case, self.evidence, lambda d: ("PASS", "ran"))
        self.assertEqual("BLOCKED", status)
        self.assertIn("Linux", detail)
        self.assertEqual(["eula.txt"], [p.name for p in self.fixture.iterdir()])

    def test_planned_adapters_and_offline_inputs_block(self):
        adapters = {"neoforge-dedicated": {"status": "planned"}, "ok": {"status": "implemented"}}
        self.assertIn("planned", runner.input_blocker({"server": "neoforge-dedicated"}, True, adapters))
        self.assertIn("unknown", runner.input_blocker({"server": "nope"}, True, adapters))
        self.assertIsNone(runner.input_blocker({"server": "ok"}, True, adapters))
        case = {"offline_inputs": ["build/definitely-missing-at3-input.jar"], "requires_online": None}
        self.assertIn("--online", runner.input_blocker(case, False, adapters))
        self.assertIsNone(runner.input_blocker(case, True, adapters))
        self.assertIn("libraries", runner.input_blocker({"requires_online": "libraries"}, False, adapters))

    def test_network_results_are_reported_separately(self):
        runner.write_reports(self.evidence, [
            {"id": "A", "status": "PASS", "seconds": 0, "detail": "", "evidence": [], "network": "integrated"},
            {"id": "B", "status": "BLOCKED", "seconds": 0, "detail": "", "evidence": [], "network": "dedicated-tcp"},
            {"id": "C", "status": "PASS", "seconds": 0, "detail": "", "evidence": [], "network": "lan"},
        ], {"fabric-26.3": {"status": "BLOCKED"}})
        report = runner.json.loads((self.evidence / "results.json").read_text())
        self.assertEqual(1, report["networks"]["dedicated-tcp"]["BLOCKED"])
        self.assertEqual(0, report["networks"]["integrated"]["BLOCKED"])
        root = ET.parse(self.evidence / "junit.xml").getroot()
        self.assertEqual({"unified.acceptance.integrated", "unified.acceptance.dedicated-tcp",
                          "unified.acceptance.lan"}, {c.get("classname") for c in root.iter("testcase")})

    def test_mv1_is_exactly_the_isolated_anchor_matrix(self):
        manifest = runner.json.loads((runner.HERE / "cases.json").read_text())
        probes = [c for c in manifest["cases"] if "mv1" in c["suites"] or c["kind"] == "client-probe"]
        self.assertCountEqual([(t, l) for t in ("mc26_4", "mc1_21_11") for l in ("fabric", "neoforge")],
                              [(c["target"], c["loader"]) for c in probes])
        for case in probes:
            self.assertEqual("client-probe", case["kind"])
            self.assertEqual(["mv1"], case["suites"])
            self.assertTrue((runner.ROOT / case["script"]).is_file())

    def test_spike_cases_stay_outside_every_profile(self):
        manifest = runner.json.loads((runner.HERE / "cases.json").read_text())
        spikes = [c for c in manifest["cases"] if c["kind"] == "server-spike"]
        self.assertTrue(spikes)
        for case in spikes:
            self.assertEqual(["r4-s0"], case["suites"], case["id"])
            self.assertTrue((runner.ROOT / case["script"]).is_file(), case["id"])
        for suites in runner.PROFILES.values():
            self.assertNotIn("r4-s0", suites)

    def test_manifest_cases_reference_known_fixtures_and_adapters(self):
        manifest = runner.json.loads((runner.HERE / "cases.json").read_text())
        for case in manifest["cases"]:
            if case.get("fixture"):
                self.assertIn(case["fixture"], manifest["fixtures"], case["id"])
                self.assertEqual("implemented", manifest["server_adapters"][case["server"]]["status"], case["id"])
                self.assertEqual("server-only" if case["kind"] == "server-spike" else "dedicated-tcp",
                                 case["network"], case["id"])
            self.assertIn(case.get("network", "client"), runner.NETWORKS, case["id"])
