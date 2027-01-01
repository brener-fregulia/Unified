"""Regressions for result classification and AT1 evidence requirements."""

import tempfile
import time
from pathlib import Path
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET

import json
import runner


class RunnerTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.evidence = Path(directory.name)
        self.case = {"id": "AT1-SETTINGS"}
        (self.evidence / "launch.log").write_text("OpenAL initialized on device No Output\n")

    def test_failed_build_never_freezes_old_distribution(self):
        with patch.object(runner.subprocess, "run") as build, patch.object(runner, "freeze_artifacts") as freeze:
            build.return_value.returncode = 1
            source = {}
            with self.assertRaisesRegex(RuntimeError, "build failed"):
                runner.verified_inputs(self.evidence, "26.4", False, source)
            self.assertIn("-Punified.mc=26.4", source["builds"]["26.4"]["command"])
            self.assertFalse(source["builds"]["26.4"]["verified"])
            freeze.assert_not_called()

    def test_bad_frozen_copy_stops_before_launch(self):
        dist = self.evidence / "dist"
        (dist / "server").mkdir(parents=True)
        (dist / "unified-client-26.3.0.jar").write_bytes(b"client")
        (dist / "server/unified-server-26.3.0.jar").write_bytes(b"server")
        with patch.object(runner, "ROOT", self.evidence), patch.object(runner, "FROZEN", {}), \
                patch.object(runner.subprocess, "run") as build, patch.object(runner.shutil, "copyfile") as copy:
            build.return_value.returncode = 0
            copy.side_effect = lambda src, dst: dst.write_bytes(b"wrong")
            with self.assertRaisesRegex(RuntimeError, "mismatch"):
                runner.verified_inputs(self.evidence, "26.3", False, {})

    def result(self, *, code=0, timed_out=False, cleaned=True):
        return runner.resolve_game_result(self.case, code, timed_out, cleaned, self.evidence)[0]

    def verdict(self, status):
        (self.evidence / "verdict.txt").write_text(status + "\n")

    def test_chat_heads_reference_requires_exact_target_and_verified_bytes(self):
        profile = self.evidence / "profile"
        with patch.object(runner.urllib.request, "urlopen") as download:
            self.assertIn("no Chat Heads reference", runner.chat_heads_reference("unknown", profile, self.evidence))
            download.assert_not_called()
            download.return_value.__enter__.return_value.read.return_value = b"unexpected"
            for target in ("26.3", "26.4"):
                self.assertIn("SHA-512 mismatch", runner.chat_heads_reference(target, profile, self.evidence))
                self.assertTrue(download.call_args.args[0].full_url.endswith(f"-fabric-{target}.jar"))
            self.assertFalse((profile / "mods").exists())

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

        def launch(command, log, timeout, env, **options):  # options: tracked (AT4.2 live phases)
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

    def test_26_4_game_needs_verified_jar_even_after_successful_game(self):
        case = dict(self.case, minecraft="26.4", task="test")
        profile = self.evidence / "profile"
        profile.mkdir()
        (profile / "verdict.txt").write_text("AT1-SETTINGS PASS\n")
        (profile / "screenshots").mkdir()
        (profile / "screenshots/acceptance-complete.png").touch()
        with patch.object(runner, "launch", return_value=(0, False, True)):
            status, detail = runner.run_phases(case, self.evidence, profile, 30, {}, False)
        self.assertEqual("FAIL", status)
        self.assertIn("production archive", detail)

    def test_portability_detects_a_read_only_rewrite_even_when_json_is_equal(self):
        case = {"targets": ["26.3", "26.4"], "id": "MV2-CONFIG", "module": "tests/settings-runtime"}
        def launch(target, phase, profile, *args):
            for path in (profile / "config").glob("*/config.json"):
                data = runner.json.loads(path.read_bytes())
                if target["env"]["UNIFIED_CONFIG_STEP"] == "write":
                    if path.parent.name == "unified_settings":
                        data["last_feature"] = "food_hud"
                        data.setdefault("opening_behavior", "home")
                        data["last_feature_by_module"] = {"qol_unified": "food_hud"}
                    else:
                        feature = "zoom" if path.parent.name == "qol_unified" else "fast_ip_ping"
                        data["features"][feature]["enabled"] = True
                    path.write_text(runner.json.dumps(data))
                else:
                    path.write_bytes(path.read_bytes() + b"\n")
            return "PASS", "test"
        def jars(phase):
            version = phase.name.split("-")[1]
            return [{"file": f"unified-client-{version}.0.jar", "dist_match": True}]
        for version, folder in (("26.3", "dist"), ("26.4", "build/26.4/dist")):
            (self.evidence / folder).mkdir(parents=True)
            (self.evidence / folder / f"unified-client-{version}.0.jar").write_bytes(version.encode())
        self.addCleanup(runner.FROZEN.clear)
        with patch.object(runner, "ROOT", self.evidence), patch.object(runner, "graphical_blocker", return_value=None), \
                patch.object(runner, "run_in_profile", side_effect=launch), patch.object(runner, "read_inputs", side_effect=jars):
            evidence = self.evidence / "run" / "MV2-CONFIG"  # as the runner lays it out: run/<case>
            evidence.mkdir(parents=True)
            status, detail = runner.run_portability(case, evidence, 30, "none", False)
        self.assertEqual("FAIL", status)
        self.assertIn("2-26.4-read: unexpected rewrite", detail)


    def test_every_production_jar_of_a_target_is_frozen_and_selected(self):
        """MV2.2: client and server companion JARs are frozen for every runtime run, on 26.3 as on 26.4."""
        for name in ("unified-client-26.3.0.jar", "server/unified-server-26.3.0-fabric.jar",
                     "server/unified-server-26.3.0-paper.jar", "server/unified-server-26.3.0.jar"):
            (self.evidence / "dist" / name).parent.mkdir(parents=True, exist_ok=True)
            (self.evidence / "dist" / name).write_bytes(name.encode())
        (self.evidence / "build/26.4/dist/server").mkdir(parents=True)
        (self.evidence / "build/26.4/dist/unified-client-26.4.0.jar").write_bytes(b"c")
        (self.evidence / "build/26.4/dist/server/unified-server-26.4.0-fabric.jar").write_bytes(b"s")
        self.addCleanup(runner.FROZEN.clear)
        self.addCleanup(runner.SERVER_ARTIFACT.update, mode="universal")
        run = self.evidence / "run"
        run.mkdir()
        with patch.object(runner, "ROOT", self.evidence):
            runner.SERVER_ARTIFACT["mode"] = "fallback"
            args = runner.freeze_artifacts(run, "26.3")
            self.assertEqual(["clientJar", "serverJar", "paperJar"],
                             [a.split("=")[0].rsplit(".", 1)[1] for a in args])
            self.assertTrue(all(not Path(a.split("=", 1)[1]).stat().st_mode & 0o222 for a in args), "read-only")
            self.assertEqual(3, len({a.split("=", 1)[1] for a in args}))
            args = runner.freeze_artifacts(run, "26.4")
            self.assertEqual(2, len(args), "no Paper companion for 26.4")
            inputs = [{"file": "unified-server-26.4.0-fabric.jar", "dist_match": False},
                      {"file": "unified-client-26.4.0.jar", "dist_match": True},
                      {"file": "LuckPerms.jar", "dist_match": None}]
            self.assertEqual(["unified-server-26.4.0-fabric.jar"], runner.frozen_mismatches(inputs))

    def test_the_universal_server_jar_serves_fabric_and_paper_from_one_frozen_copy(self):
        """R4-S1: by default both companion roles load the same read-only copy of unified-server-<v>.jar."""
        for name in ("unified-client-26.3.0.jar", "server/unified-server-26.3.0-fabric.jar",
                     "server/unified-server-26.3.0-paper.jar", "server/unified-server-26.3.0.jar"):
            (self.evidence / "dist" / name).parent.mkdir(parents=True, exist_ok=True)
            (self.evidence / "dist" / name).write_bytes(name.encode())
        self.addCleanup(runner.FROZEN.clear)
        run = self.evidence / "run"
        run.mkdir()
        with patch.object(runner, "ROOT", self.evidence):
            args = runner.freeze_artifacts(run, "26.3")
        paths = {a.split("=")[0].rsplit(".", 1)[1]: a.split("=", 1)[1] for a in args}
        self.assertEqual(paths["serverJar"], paths["paperJar"])
        self.assertEqual("unified-server-26.3.0.jar", Path(paths["serverJar"]).name)

    def test_a_26_3_case_ported_to_26_4_uses_the_26_4_fixture_and_server(self):
        case = {"id": "AT3-FABRIC-TCP", "kind": "game", "fixture": "fabric-26.3", "server": "fabric-process-26.3",
                "offline_inputs": ["tests/server-runtime/build/fabric-server/26.3-0.20.1/server.jar"]}
        ported = runner.port_case(case, "26.4")
        self.assertEqual(("fabric-26.4", "fabric-process-26.4", "26.4"),
                         (ported["fixture"], ported["server"], ported["minecraft"]))
        self.assertEqual(["tests/server-runtime/build/26.4/fabric-server/26.4-0.20.1/server.jar"], ported["offline_inputs"])
        self.assertIn("-Punified.mc=26.4", ported["gradle_args"])
        self.assertEqual("fabric-26.3", case["fixture"], "the manifest case is unchanged")

    def test_every_other_target_has_its_servers(self):
        manifest = runner.json.loads((runner.HERE / "cases.json").read_text())
        cases = [c for c in manifest["cases"] if c["id"] in ("AT3-FABRIC-TCP", "AT3-FABRIC-MULTIPLAYER", "SA3-TCP",
                                                             "AT3-NEOFORGE-TCP", "AT3-FORGE-TCP")]
        self.assertEqual(5, len(cases))
        for target in runner.DATA_VERSIONS:
            for case in cases:
                if (case["id"], target) == ("AT3-FORGE-TCP", "1.21.2"):
                    continue  # Forge has no release for it
                ported = case if target == "26.3" else runner.port_case(case, target)
                self.assertEqual(target, manifest["fixtures"][ported["fixture"]]["minecraft"])
                self.assertEqual("implemented", manifest["server_adapters"][ported["server"]]["status"])

    def test_paper_runs_on_the_ports_with_a_stable_build(self):
        manifest = runner.json.loads((runner.HERE / "cases.json").read_text())
        case = next(c for c in manifest["cases"] if c["id"] == "AT3-PAPER-TCP")
        for target, build in runner.PAPER_PORTS.items():
            ported = runner.port_case(case, target)
            self.assertIn(ported["fixture"], manifest["fixtures"])
            self.assertIn(ported["server"], manifest["server_adapters"])
            self.assertEqual([f"tests/server-runtime/build/{target}/paper/paper-{target}-{build}.jar",
                              f"tests/server-runtime/build/{target}/paper-cache/{target}-{build}/versions"],
                             ported["offline_inputs"])

    def test_a_patch_release_is_its_own_target(self):
        """MV2.3: 26.4.1 never reads the 26.4 distribution, fixture or server."""
        case = {"id": "X", "kind": "game", "fixture": "fabric-26.3",
                "offline_inputs": ["tests/server-runtime/build/fabric-server/26.3-0.20.1/server.jar"]}
        ported = runner.port_case(case, "26.4.1")
        self.assertEqual("fabric-26.4.1", ported["fixture"])
        self.assertEqual(["tests/server-runtime/build/26.4.1/fabric-server/26.4.1-0.20.1/server.jar"],
                         ported["offline_inputs"])
        self.assertEqual(runner.ROOT / "build/26.4.1/dist", runner.distribution("26.4.1"))
        for name, target in (("unified-client-26.4.1.0-alpha.1-SNAPSHOT.jar", "26.4.1"),
                             ("unified-client-26.4.1.0.jar", "26.4.1"), ("unified-client-26.4.0.jar", "26.4"),
                             ("unified-client-26.4.1-alpha.1.jar", "26.4"), ("unified-server-26.3.0-paper.jar", "26.3"),
                             ("sodium.jar", None)):
            self.assertEqual(target, runner.artifact_target(name), name)

    def test_games_load_a_read_only_per_run_copy_and_a_rebuild_cannot_match_it(self):
        """MV2.1: the verified JAR is frozen once per run; later dist/ changes never pass as the tested bytes."""
        (self.evidence / "build/26.4/dist").mkdir(parents=True)
        dist = self.evidence / "build/26.4/dist/unified-client-26.4.0-alpha.1-SNAPSHOT.jar"
        dist.write_bytes(b"verified")
        self.addCleanup(runner.FROZEN.clear)
        run = self.evidence / "run"
        run.mkdir()
        with patch.object(runner, "ROOT", self.evidence):
            frozen = runner.freeze_client(run, "26.4")
            self.assertIs(frozen, runner.freeze_client(run, "26.4"), "one copy per run")
            copy = Path(frozen["path"])
            self.assertEqual(b"verified", copy.read_bytes())
            self.assertFalse(copy.stat().st_mode & 0o222, "read-only")
            self.assertEqual(runner.hashlib.sha256(b"verified").hexdigest(), frozen["sha256"])
            dist.write_bytes(b"rebuilt while the run was going")
            phase = run / "phase"
            phase.mkdir()
            (phase / "production-jar.txt").write_text(
                runner.hashlib.sha256(b"rebuilt while the run was going").hexdigest() + "  " + dist.name + "\n")
            self.assertEqual([False], [i["dist_match"] for i in runner.read_inputs(phase)])
            (phase / "production-jar.txt").write_text(frozen["sha256"] + "  " + dist.name + "\n")
            self.assertEqual([True], [i["dist_match"] for i in runner.read_inputs(phase)])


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
            if profile == "fast":
                continue  # AT4: Fast selects feature cases from cases.json "fast"; never a formal gate
            selected = {c["id"] for c in manifest["cases"] if set(suites) & set(c["suites"])}
            # Development spikes (R4-S0, MV1) and the SA1 prototype are evidence for a discovery or specification,
            # not formal acceptance.
            formal = {c["id"] for c in manifest["cases"] if c["kind"] not in ("server-spike", "client-probe", "portability")
                      and (c["expected"] == "PASS" or "at3" in c["suites"]) and "sa1" not in c["suites"]}
            # Q-R4S1-3: the release profile adds the production universal-server cases (r4-s1).
            if profile == "release":
                formal |= {c["id"] for c in manifest["cases"] if "r4-s1" in c["suites"]}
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

    def test_spike_cases_stay_outside_every_profile_and_r4s1_is_release_only(self):
        manifest = runner.json.loads((runner.HERE / "cases.json").read_text())
        spikes = [c for c in manifest["cases"] if c["kind"] == "server-spike"]
        self.assertTrue(spikes)
        for case in spikes:
            self.assertIn(case["suites"], (["r4-s0"], ["r4-s1"]), case["id"])
            self.assertTrue((runner.ROOT / case["script"]).is_file(), case["id"])
        for suites in runner.PROFILES.values():
            self.assertNotIn("r4-s0", suites)
        # Q-R4S1-3: the production universal-server checks run in the release profile only.
        self.assertIn("r4-s1", runner.PROFILES["release"])
        self.assertNotIn("r4-s1", runner.PROFILES["acceptance"])

    def test_manifest_cases_reference_known_fixtures_and_adapters(self):
        manifest = runner.json.loads((runner.HERE / "cases.json").read_text())
        for case in manifest["cases"]:
            if case.get("fixture"):
                self.assertIn(case["fixture"], manifest["fixtures"], case["id"])
                self.assertEqual("implemented", manifest["server_adapters"][case["server"]]["status"], case["id"])
                self.assertEqual("server-only" if case["kind"] == "server-spike" else "dedicated-tcp",
                                 case["network"], case["id"])
            self.assertIn(case.get("network", "client"), runner.NETWORKS, case["id"])


class ParallelAcceptanceTest(unittest.TestCase):
    """PO decision 2026-12-13: at most two concurrent scenarios on desktop-brener, sequential elsewhere."""

    def game(self, case_id, task, fixture=None, network="client"):
        return {"id": case_id, "kind": "game", "task": task, "fixture": fixture, "network": network}

    def test_prepare_builds_the_launch_dependencies_never_excludes_them(self):
        """SC9.3.1: `task -x task` excluded the task's own dependencies, so launches compiled concurrently."""
        settings = self.game("AT2-SETTINGS", ":client:fabric:runGameTestSettings")
        settings["tasks"] = [":client:fabric:runGameTestSettings", ":client:fabric:runGameTestSettingsrestart"]
        host = self.game("AT3-INTEGRATED-HOST", ":tests:server-runtime:runGameTestQolOnly")
        ported = [dict(c, gradle_args=["-Punified.mc=26.4"]) for c in (settings, host)]
        commands = runner.prepare_commands(ported + [self.game("AT2-CHAT", ":client:fabric:runGameTestChatheads")],
                                           online=False)
        self.assertEqual(2, len(commands), "one prepare per argument set")
        for command in commands:
            self.assertNotIn("-x", command)
            self.assertEqual(":prepareAcceptanceLaunch", command[-1])
            self.assertIn("--offline", command)
        tasks = next(c for c in commands if "-Punified.mc=26.4" in c)
        self.assertIn("-Punified.acceptance.prepareTasks=:client:fabric:runGameTestSettings,"
                      ":client:fabric:runGameTestSettingsrestart,:tests:server-runtime:runGameTestQolOnly", tasks)

    def test_every_launch_shares_the_build_lock(self):
        one = runner.launch_command(self.game("A", ":a:run"), ":a:run", online=False)
        two = runner.launch_command(dict(self.game("B", ":b:run"), gradle_args=["-Punified.mc=26.4"]), ":b:run",
                                    online=True)
        lock = f"-Punified.acceptance.buildLock={runner.BUILD_LOCK}"
        self.assertIn(lock, one)
        self.assertIn(lock, two)
        self.assertEqual(":b:run", two[-1])
        self.assertNotIn("--offline", two)

    def test_launch_rebuilds_are_recorded(self):
        with tempfile.TemporaryDirectory() as directory:
            log = Path(directory) / "launch.log"
            log.write_text("> Task :libs:protocol:compileJava UP-TO-DATE\n> Task :client:fabric:adaptMain\n"
                           "> Task :client:fabric:compileJava\n> Task :client:fabric:configureLaunch\n"
                           "> Task :server:common:jar\n> Task :client:fabric:runGameTestSettings\n")
            self.assertEqual([":client:fabric:adaptMain", ":client:fabric:compileJava", ":server:common:jar"],
                             runner.rebuilt_tasks(log))
            self.assertEqual([], runner.rebuilt_tasks(Path(directory) / "missing.log"))

    def test_an_excluded_case_names_its_replacement(self):
        cases = {c["id"]: c for c in json.loads((runner.ROOT / "tests/acceptance/cases.json").read_text())["cases"]}
        for case in (c for c in cases.values() if "not_applicable" in c):
            for target in case["not_applicable"]["minecraft"]:
                reason = runner.excluded(runner.port_case(case, target))
                replacement = next(other for other in cases if other != case["id"] and other in reason)
                self.assertIsNone(runner.excluded(runner.port_case(cases[replacement], target)))
            self.assertIsNone(runner.excluded(runner.port_case(case, "1.21.2")))
            self.assertIsNone(runner.excluded(case), "26.3")

    def test_concurrency_limit_follows_the_governor_policy(self):
        """AT4: the validated desktop's limit is the instance ceiling (admission decides); every other host stays
        sequential; a request only lowers it."""
        # Q-AT4-1 (AT4.1): ceiling 6 on the validated desktop; admission decides how many really run.
        self.assertEqual(6, runner.concurrency_limit(None, {}, "desktop-brener", "linux", False)[0])
        self.assertEqual(6, runner.concurrency_limit(None, {}, "desktop-brener.local", "linux", False)[0])
        self.assertEqual(1, runner.concurrency_limit(1, {}, "desktop-brener", "linux", False)[0])
        self.assertEqual(5, runner.concurrency_limit(5, {}, "desktop-brener", "linux", False)[0])
        self.assertEqual(6, runner.concurrency_limit(9, {}, "desktop-brener", "linux", False)[0], "never above")
        self.assertEqual(1, runner.concurrency_limit(None, {}, "desktop-brener", "linux", True)[0], "a laptop")
        self.assertEqual(1, runner.concurrency_limit(None, {}, "laptop", "linux", False)[0])
        self.assertEqual(1, runner.concurrency_limit(2, {"CI": "true"}, "desktop-brener", "linux", False)[0])
        self.assertEqual(1, runner.concurrency_limit(2, {"GITHUB_ACTIONS": "true"}, "desktop-brener", "linux",
                                                     False)[0])
        self.assertEqual(1, runner.concurrency_limit(2, {}, "desktop-brener", "win32", False)[0])
        with self.assertRaises(ValueError):
            runner.concurrency_limit(0, {}, "desktop-brener", "linux", False)

    def test_admission_refusals_wait_and_others_start_first(self):
        """AT4 dynamic queue: a refused case waits while an admitted one runs; a case never admitted is reported
        BLOCKED_RESOURCES (never started), not PASS or FAIL; reservations are closed when each case ends."""
        import threading
        closed, order = [], []

        class Token:
            def __init__(self, name):
                self.name = name

            def close(self):
                closed.append(self.name)

        tries = {"A": 0}

        def admit(case, running):
            if case["id"] == "A":
                tries["A"] += 1
                return Token("A") if tries["A"] > 3 else None
            if case["id"] == "NEVER":
                return None
            return Token(case["id"])

        def run(case):
            order.append(case["id"])
            return {"id": case["id"], "status": "PASS", "detail": "ok"}

        cases = [self.game("A", ":a"), self.game("B", ":b"), self.game("NEVER", ":n")]
        results = runner.schedule(cases, 2, run, lambda c, r: None, admit, admission_wait=2)
        self.assertEqual("B", order[0], "B started while A waited")
        self.assertEqual({"A": "PASS", "B": "PASS", "NEVER": "BLOCKED_RESOURCES"},
                         {r["id"]: r["status"] for r in results})
        self.assertEqual({"A", "B"}, set(closed))

    @unittest.skipUnless(__import__("sys").platform == "linux", "owned process groups are Linux-only")
    def test_critical_pressure_interrupts_only_the_owned_launch(self):
        import os
        import sys
        import threading
        runner.CURRENT.stats = {}
        runner.RUN["stop_reason"] = "critical host pressure (test)"
        timer = threading.Timer(0.5, runner.RUN["stop"].set)
        timer.start()
        try:
            log = Path(tempfile.mkdtemp()) / "interrupted.log"
            code, timed_out, cleaned = runner.launch(
                [sys.executable, "-c", "import time; time.sleep(60)"], log, 30, dict(os.environ))
        finally:
            runner.RUN["stop"].clear()
            timer.cancel()
        self.assertTrue(cleaned, "the owned process group was stopped")
        self.assertFalse(timed_out)
        self.assertEqual("critical host pressure (test)", runner.CURRENT.stats["interrupted"])
        runner.CURRENT.stats = None

    @unittest.skipUnless(runner.sys.platform == "linux", "process groups; on Windows the job ends with the runner "
                         "(KILL_ON_JOB_CLOSE, checked by AT1-TIMEOUT)")
    def test_an_interrupted_run_stops_launches_running_in_worker_threads(self):
        """AT4.2 finding: a signal reaches the main thread; owned games in worker threads must still be stopped
        before the runner exits, never left running."""
        import os
        import sys
        import threading
        log = Path(tempfile.mkdtemp()) / "worker.log"
        outcome = {}

        def worker():
            runner.CURRENT.stats = {}
            outcome["launch"] = runner.launch([sys.executable, "-c", "import time; time.sleep(60)"], log, 30,
                                              dict(os.environ))
            outcome["stats"] = runner.CURRENT.stats
        thread = threading.Thread(target=worker, daemon=True)
        thread.start()
        deadline = time.monotonic() + 10
        while runner.RUN["active_launches"] == 0 and time.monotonic() < deadline:
            time.sleep(0.05)
        try:
            started = time.monotonic()
            runner.stop_owned_launches(wait=20)
            self.assertLess(time.monotonic() - started, 15)
            thread.join(10)
        finally:
            runner.RUN["abort"].clear()
        self.assertEqual(0, runner.RUN["active_launches"])
        code, timed_out, cleaned = outcome["launch"]
        self.assertTrue(cleaned, "the owned process group was stopped")
        self.assertTrue(outcome["stats"]["aborted"])

    def test_fixtures_ports_and_exclusive_kinds_never_overlap(self):
        target = self.game("AT2-TARGET", ":client:fabric:runGameTestTargetinfo")
        chat = self.game("AT2-CHAT", ":client:fabric:runGameTestChatheads")
        fabric = self.game("AT3-FABRIC-TCP", ":t:fabric", "fabric-26.3", "dedicated-tcp")
        fabric2 = self.game("AT3-FABRIC-VANILLA", ":t:vanilla", "fabric-26.3", "dedicated-tcp")
        paper = self.game("AT3-PAPER-TCP", ":t:paper", "paper-26.3", "dedicated-tcp")
        lan = {"id": "AT3-LAN", "kind": "lan", "network": "lan"}
        self.assertTrue(runner.compatible(chat, [target]))
        self.assertTrue(runner.compatible(fabric, [target]), "a client scenario beside one dedicated server")
        self.assertFalse(runner.compatible(fabric2, [fabric]), "never the same fixture twice")
        self.assertFalse(runner.compatible(paper, [fabric]), "one server on the network ports at a time")
        self.assertFalse(runner.compatible(lan, [target]))
        self.assertFalse(runner.compatible(target, [lan]))
        self.assertFalse(runner.compatible(dict(target, id="AT2-TARGET-2"), [target]), "same Gradle task")
        self.assertTrue(runner.compatible(lan, []))

    def test_schedule_respects_the_limit_and_isolation(self):
        import threading
        import time as clock
        lock = threading.Lock()
        live, peak, overlaps = set(), [0], []
        cases = [self.game("A", ":a"), self.game("B", ":b"), self.game("F1", ":f1", "fabric-26.3", "dedicated-tcp"),
                 self.game("F2", ":f2", "fabric-26.3", "dedicated-tcp"), self.game("C", ":c")]

        def run(case):
            with lock:
                for other in live:
                    if not runner.compatible(case, [o for o in cases if o["id"] == other]):
                        overlaps.append((case["id"], other))
                live.add(case["id"])
                peak[0] = max(peak[0], len(live))
            clock.sleep(0.05)
            with lock:
                live.discard(case["id"])
            return {"id": case["id"], "status": "PASS", "detail": "ok"}

        done = []
        results = runner.schedule(cases, 2, run, lambda case, result: done.append(case["id"]))
        self.assertEqual(["A", "B", "F1", "F2", "C"], [r["id"] for r in results], "report order is the case order")
        self.assertEqual(5, len(done))
        self.assertLessEqual(peak[0], 2)
        self.assertEqual([], overlaps)
        peak[0] = 0
        runner.schedule(cases, 1, run, lambda case, result: None)
        self.assertEqual(1, peak[0], "sequential fallback")

    def test_a_crashed_case_still_gets_a_verdict(self):
        def run(case):
            raise RuntimeError("boom")
        results = runner.schedule([self.game("A", ":a"), self.game("B", ":b")], 2, run, lambda c, r: None)
        self.assertEqual(["FAIL", "FAIL"], [r["status"] for r in results])

    @unittest.skipUnless(runner.sys.platform == "linux", "flock; the runner takes scenario slots on Linux only")
    def test_scenario_slots_are_machine_wide_and_released(self):
        with tempfile.TemporaryDirectory() as directory:
            slots = Path(directory)
            with runner.ScenarioSlot(2, directory=slots) as first, runner.ScenarioSlot(2, directory=slots) as second:
                self.assertEqual({0, 1}, {first, second})
                with self.assertRaises(TimeoutError):
                    with runner.ScenarioSlot(2, wait=0, directory=slots, poll=0.01):
                        pass
            with runner.ScenarioSlot(2, wait=0, directory=slots) as again:
                self.assertEqual(0, again, "released on exit")
