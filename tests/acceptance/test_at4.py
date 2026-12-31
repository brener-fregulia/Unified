"""AT4 regressions: instance accounting, focus evidence, optimization-mod verification and Fast selection."""

import json
from pathlib import Path
import tempfile
import unittest
from unittest import mock

import at4
import runner


class At4Test(unittest.TestCase):
    def test_every_minecraft_jvm_is_counted(self):
        self.assertEqual({"client": 1}, at4.instances({"kind": "game", "task": ":c:runGameTestShulkerpreview"}))
        self.assertEqual({"client": 1, "server": 1}, at4.instances(
            {"kind": "game", "task": ":t:runGameTestFabricDedicated", "network": "dedicated-tcp"}))
        self.assertEqual({"client": 1, "server": 1}, at4.instances({"kind": "game", "task": ":t:runGameTestPaper"}))
        self.assertEqual({"client": 1}, at4.instances({"kind": "game", "task": ":t:x", "network": "integrated"}),
                         "the integrated server runs inside the client JVM")
        self.assertEqual({"client": 2}, at4.instances({"kind": "lan"}), "LAN host and guest")
        self.assertEqual({"client": 2, "server": 1}, at4.instances(
            {"kind": "lan", "network": "dedicated-tcp", "roles": {"host": "a", "guest": "b"}}))
        self.assertEqual({"server": 1}, at4.instances({"kind": "server-spike"}))
        self.assertEqual({}, at4.instances({"kind": "eula-preflight"}))

    def test_focus_evidence_records_test_windows_that_want_input(self):
        tag = "UNIFIED-FOCUS-1-2"
        seen = at4.parse_focus([f"{tag} added pid=10 input=false", f"{tag} added pid=11 input=true",
                                f"{tag} added pid=99 input=true"], tag, {10, 11})
        self.assertEqual([10, 11], seen["added"])
        self.assertEqual([11], seen["wants_input"], "evidence only: owned windows KWin may still activate")

    def test_focus_evidence_needs_the_window_seen_and_never_activated(self):
        tag = "UNIFIED-FOCUS-1-2"
        lines = [f"{tag} added pid=10", f"{tag} activated pid=99", "UNIFIED-FOCUS-other added pid=10"]
        seen = at4.parse_focus(lines, tag, {10})
        self.assertEqual({"added": [10], "activated": []}, seen)
        self.assertTrue(at4.focus_verdict(seen, [10])[0])
        stolen = at4.parse_focus(lines + [f"{tag} activated pid=10"], tag, {10})
        self.assertFalse(at4.focus_verdict(stolen, [10])[0], "a test window took focus")
        self.assertFalse(at4.focus_verdict({"added": [], "activated": []}, [10])[0], "unverified is not a pass")
        self.assertFalse(at4.focus_verdict(None, [10])[0], "unreadable evidence is not a pass")

    def test_focus_outcome_separates_violations_from_an_unavailable_monitor(self):
        seen = {"added": [10], "activated": []}
        self.assertEqual(("PASS", "ok"), at4.focus_outcome("PASS", "ok", seen, [10], None))
        stolen = {"added": [10], "activated": [10]}
        for problem in (None, "KWin script output no longer reaches the user journal"):
            status, detail = at4.focus_outcome("PASS", "ok", stolen, [10], problem)
            self.assertEqual("FAIL", status, "a verified activation fails even if the monitor is lost afterwards")
            self.assertIn("took focus", detail)
        status, detail = at4.focus_outcome("PASS", "ok", {"added": [], "activated": []}, [10], "lost")
        self.assertEqual("BLOCKED", status, "an unavailable monitor is never a PASS and never a product FAIL")
        self.assertIn("not verified", detail)
        self.assertEqual("BLOCKED", at4.focus_outcome("PASS", "ok", None, [10], None)[0], "unreadable journal")
        self.assertEqual("FAIL", at4.focus_outcome("FAIL", "in game", seen, [10], "lost")[0],
                         "an in-game failure stays a failure")
        self.assertEqual("FAIL", at4.focus_outcome("PASS", "ok", {"added": [], "activated": []}, [10], None)[0],
                         "a working monitor that never saw the window: unverified")
        self.assertEqual("FAIL", at4.focus_outcome("PASS", "ok", {"added": [], "activated": []}, [], None)[0],
                         "a graphical case without a recorded game process is not verified")

    def test_locked_session_admits_no_window(self):
        with tempfile.TemporaryDirectory() as tmp:
            def guard(run):
                return at4.FocusGuard(Path(tmp), registry=Path(tmp) / "registry", run=run)

            self.assertIn("locked", guard(lambda *a, **k: mock.Mock(stdout="true\n")).locked())
            self.assertIsNone(guard(lambda *a, **k: mock.Mock(stdout="false\n")).locked())
            self.assertIsNone(guard(mock.Mock(side_effect=FileNotFoundError())).locked(), "no lock service")

    def test_focus_guard_proves_its_output_reaches_the_journal(self):
        class FakeDesktop:
            """KWin scripting and the journal, in memory: scripts print their literal lines when run."""

            def __init__(self, deliver=True):
                self.deliver = deliver
                self.loaded = {}
                self.started = set()
                self.journal = []
                self.unloaded = []

            def __call__(self, argv, check=False, **kwargs):
                out = ""
                if argv[0] == "qdbus6":
                    method = argv[3]
                    if method.endswith("loadScript") and not method.endswith("unloadScript"):
                        self.loaded[argv[5]] = Path(argv[4]).read_text(encoding="utf-8")
                        out = str(len(self.loaded))
                    elif method.endswith("unloadScript"):
                        self.unloaded.append(argv[4])
                        self.loaded.pop(argv[4], None)
                        self.started.discard(argv[4])
                    elif method.endswith("isScriptLoaded"):
                        out = "true" if argv[4] in self.loaded else "false"
                    elif method.endswith("Scripting.start") and self.deliver:
                        for name in [n for n in self.loaded if n not in self.started]:
                            self.started.add(name)
                            self._print(self.loaded[name])
                elif argv[0] == "journalctl":
                    pattern = argv[argv.index("-g") + 1].replace("\\", "")
                    out = "\n".join(line for line in self.journal if pattern in line)
                return mock.Mock(stdout=out, returncode=0)

            def _print(self, script):
                for literal in __import__("re").findall(r'print\(("[^"]*")(?: \+ "([^"]*)")?\)', script):
                    self.journal.append(json.loads(literal[0]) + literal[1])
                tag = __import__("re").search(r'var tag = ("[^"]*")', script)
                if tag:
                    self.journal.append(json.loads(tag.group(1)) + " ready")

        with tempfile.TemporaryDirectory() as tmp, mock.patch.object(at4, "JOURNAL_WAIT", 0.3), \
                mock.patch.object(at4.time, "sleep"):
            tmp = Path(tmp)
            desktop = FakeDesktop()
            guard = at4.FocusGuard(tmp, registry=tmp / "registry", run=desktop)
            guard.start()
            self.assertTrue((tmp / "registry" / guard.name).is_file(), "recorded for a later runner to reap")
            self.assertIsNone(guard.verify(), "a canary's line reached the journal")
            self.assertEqual([guard.name], [n for n in desktop.loaded], "the canary was unloaded again")
            self.assertEqual(2, sum(1 for line in desktop.journal if " ready" in line or " canary " in line),
                             "Scripting.start ran the new canary once and the running guard not again")
            desktop.deliver = False
            self.assertIn("no longer reaches", guard.verify(), "silent KWin output is detected")
            desktop.loaded.pop(guard.name)
            self.assertIn("no longer loaded", guard.verify())
            guard.stop()
            self.assertFalse((tmp / "registry" / guard.name).exists())

            blind = FakeDesktop(deliver=False)
            silent = at4.FocusGuard(tmp, registry=tmp / "registry", run=blind)
            with self.assertRaises(at4.MonitorUnavailable):
                silent.start()
            self.assertNotIn(silent.name, blind.loaded, "a guard that cannot report is unloaded at once")
            self.assertFalse((tmp / "registry" / silent.name).exists())

    @unittest.skipUnless(at4.sys.platform == "linux", "KWin focus guard: a Linux desktop only")
    def test_stale_guards_of_dead_runners_are_unloaded_and_live_ones_kept(self):
        with tempfile.TemporaryDirectory() as tmp:
            registry = Path(tmp) / "registry"
            registry.mkdir()
            (registry / "unified-focus-dead").write_text("999999999", encoding="utf-8")
            (registry / "unified-focus-live").write_text(str(at4.os.getpid()), encoding="utf-8")
            calls = []
            guard = at4.FocusGuard(Path(tmp), registry=registry,
                                   run=lambda argv, **kw: calls.append(argv) or mock.Mock(stdout=""))
            self.assertEqual(["unified-focus-dead"], guard.reap_stale())
            self.assertIn("unified-focus-dead", [a[-1] for a in calls if a[3].endswith("unloadScript")])
            self.assertTrue((registry / "unified-focus-live").exists(), "another live runner's guard is untouched")

    def test_focus_isolation_is_required_on_a_desktop_but_not_in_ci(self):
        self.assertTrue(at4.FocusGuard.needed({"WAYLAND_DISPLAY": "wayland-1"}) or not at4.sys.platform == "linux")
        self.assertFalse(at4.FocusGuard.needed({"WAYLAND_DISPLAY": "wayland-1", "CI": "true"}))
        self.assertIsNone(at4.FocusGuard.problem({"CI": "true"}))
        with mock.patch.object(at4.shutil, "which", return_value=None), mock.patch.object(at4.sys, "platform",
                                                                                          "linux"):
            self.assertIn("unavailable", at4.FocusGuard.problem({"WAYLAND_DISPLAY": "wayland-1"}))

    def test_optimization_mods_are_verified_and_never_substituted(self):
        with tempfile.TemporaryDirectory() as directory:
            cache = Path(directory)
            good = cache / "good.jar"
            good.write_bytes(b"pinned")
            manifest = {"mods": [{"minecraft": "26.3", "file": "good.jar", "url": "https://invalid/",
                                  "sha256": at4.sha256(good)}]}
            paths, problem = at4.optimization_mods("26.3", cache=cache, manifest=manifest)
            self.assertEqual(([good], None), (paths, problem))
            good.write_bytes(b"tampered")
            paths, problem = at4.optimization_mods("26.3", cache=cache, manifest=manifest)
            self.assertEqual([], paths)
            self.assertIn("SHA-256 differs", problem)
            good.unlink()
            paths, problem = at4.optimization_mods("26.3", cache=cache, manifest=manifest)
            self.assertIn("--online", problem, "offline: no download, no substitute")
            self.assertEqual(([], "no optimization mods pinned for Minecraft 1.21.11"),
                             at4.optimization_mods("1.21.11", cache=cache, manifest=manifest))

    def test_compatibility_groups_load_only_their_verified_mods(self):
        with tempfile.TemporaryDirectory() as directory:
            cache = Path(directory)
            ipn = cache / "ipn.jar"
            ipn.write_bytes(b"ipn")
            other = cache / "other.jar"
            other.write_bytes(b"other")
            manifest = {"mods": [
                {"group": "ipn", "minecraft": "26.3", "file": "ipn.jar", "url": "https://invalid/",
                 "sha256": at4.sha256(ipn)},
                {"group": "other", "minecraft": "26.3", "file": "other.jar", "url": "https://invalid/",
                 "sha256": at4.sha256(other)}]}
            self.assertEqual(([ipn], None), at4.compatibility_mods("ipn", "26.3", cache=cache, manifest=manifest))
            paths, problem = at4.compatibility_mods("missing", "26.3", cache=cache, manifest=manifest)
            self.assertEqual([], paths)
            self.assertIn("unknown compatibility group", problem)
            ipn.write_bytes(b"tampered")
            paths, problem = at4.compatibility_mods("ipn", "26.3", cache=cache, manifest=manifest)
            self.assertEqual([], paths)
            self.assertIn("SHA-256 differs", problem)

    def test_a_viewer_without_an_official_build_is_not_applicable(self):
        self.assertIn("no official EMI", at4.not_applicable("emi", "26.3"))
        self.assertIsNone(at4.not_applicable("emi", "1.21.1"), "1.21.1 has one")
        self.assertIsNone(at4.not_applicable("jei", "1.21.9"), "not recorded: stays BLOCKED")
        self.assertIn("no advanced search API", at4.not_applicable("jei", "26.1.1"))
        manifest = json.loads(at4.COMPAT_MANIFEST.read_text(encoding="utf-8"))
        for group, record in manifest["not_applicable"].items():
            pinned = {m["minecraft"] for m in manifest["mods"] if m["group"] == group}
            self.assertFalse(pinned & set(record["minecraft"]), group)

    def test_compatibility_manifest_is_pinned_for_both_targets(self):
        manifest = json.loads(at4.COMPAT_MANIFEST.read_text(encoding="utf-8"))
        for minecraft in ("26.3", "26.4"):
            ids = {m["id"] for m in manifest["mods"] if m["group"] == "ipn" and m["minecraft"] == minecraft}
            self.assertEqual({"inventoryprofilesnext", "libipn", "fabric-language-kotlin"}, ids, minecraft)
            viewers = {group: {m["id"] for m in manifest["mods"] if m["group"] == group and m["minecraft"] == minecraft}
                       for group in ("jei", "rei")}
            self.assertEqual({"jei": {"jei", "mezzconfig"}, "rei": {"rei", "architectury-api", "cloth-config"}}, viewers)
        for entry in manifest["mods"]:
            self.assertEqual(64, len(entry["sha256"]))
            self.assertEqual(128, len(entry["sha512"]))
            self.assertTrue(entry["url"].startswith("https://cdn.modrinth.com/"))
            self.assertIn(entry["minecraft"], entry["game_versions"])

    def test_pinned_manifest_is_complete(self):
        manifest = at4.load_mods()
        for entry in manifest["mods"]:
            self.assertEqual(64, len(entry["sha256"]))
            self.assertTrue(entry["url"].startswith("https://cdn.modrinth.com/"))
            self.assertIn(entry["minecraft"], entry["game_versions"])
        self.assertEqual(set(runner.DATA_VERSIONS), {m["minecraft"] for m in manifest["mods"]})

    def test_fast_selection_by_feature_and_changed_paths(self):
        manifest = json.loads((at4.HERE / "cases.json").read_text(encoding="utf-8"))
        ids = {case["id"] for case in manifest["cases"]}
        for feature in manifest["fast"]["features"].values():
            self.assertTrue(set(feature["cases"]) <= ids)
        names, cases = at4.fast_selection(manifest, ["shulker_preview"])
        self.assertEqual(["shulker_preview"], names)
        self.assertEqual(["AT2-SHULKER", "AT1-SETTINGS"], cases, "feature cases, then the regressions")
        names, _ = at4.fast_selection(
            manifest, changed=["client/common/src/main/java/unified/qol/feature/mousetweaks/X.java"])
        self.assertEqual(["mouse_tweaks"], names)
        names, _ = at4.fast_selection(manifest)
        self.assertEqual(set(manifest["fast"]["features"]), set(names), "no selection: every feature")
        with self.assertRaises(ValueError):
            at4.fast_selection(manifest, ["nope"])

    def test_fast_is_not_a_release_profile(self):
        self.assertEqual((), runner.PROFILES["fast"], "Fast selects its own cases, never a formal suite")
        self.assertNotIn("fast", runner.PROFILES["release"])

    def test_tick_health_and_startup_counts(self):
        with tempfile.TemporaryDirectory() as directory:
            log = Path(directory) / "launch.log"
            log.write_text("Created window using SDL video driver: x11\n"
                           "Using graphics backend OpenGL, using drivers: 4.6 Mesa\n"
                           "Starting integrated minecraft server version 26.3\n"
                           + "Can't keep up! Is the server overloaded? Running 2500ms or 50 ticks behind\n" * 3)
            info = at4.log_diagnostics([log])
        self.assertEqual(1, info["client_windows"])
        self.assertEqual(1, info["integrated_servers"])
        self.assertEqual(3, info["tick_overload_warnings"])
        self.assertTrue(info["sustained_overload"])
        self.assertEqual(50, info["max_ticks_behind"])
        self.assertEqual(["OpenGL: 4.6 Mesa"], info["graphics_backends"])

    def test_fast_options_lower_view_distances_but_keep_the_cap(self):
        text = at4.options_text(5023, {"renderDistance": 2, "simulationDistance": 5})
        self.assertIn("maxFps:30\n", text)
        self.assertIn("renderDistance:2\n", text)
        self.assertNotIn("renderDistance", at4.options_text(5023))



class DirectLaunchTest(unittest.TestCase):
    """AT4.1: captured launches started without Gradle, with the guarantees of a Gradle launch."""

    def setUp(self):
        self.saved = dict(runner.RUN)
        runner.RUN.update(visible=False, extra_mods={"optimized": [Path("/m/sodium.jar")]}, specs={})

    def tearDown(self):
        runner.RUN.clear()
        runner.RUN.update(self.saved)

    def test_capture_groups_split_by_project_environment_and_configuration(self):
        cases = [
            {"id": "A+optimized", "kind": "game", "task": ":client:fabric:runGameTestShulkerpreview",
             "environment": "optimized"},
            {"id": "A", "kind": "game", "task": ":client:fabric:runGameTestShulkerpreview", "environment": "baseline"},
            {"id": "B", "kind": "game", "task": ":tests:settings-runtime:runGameTestClient",
             "environment": "optimized"},
            {"id": "C", "kind": "game", "tasks": [":client:fabric:runGameTestMain", ":client:fabric:runGameTestRestart"],
             "environment": "optimized"},
            {"id": "D", "kind": "game", "task": ":tests:server-runtime:runGameTestFabricDedicated",
             "fixture": "fabric-26.3", "fixture_role": "server", "env": {"UNIFIED_ACCEPTANCE_NETWORK": "dedicated"}},
            {"id": "L", "kind": "lan"},
        ]
        groups = runner.capture_groups(cases)
        tasks = sorted(tuple(g["tasks"]) for g in groups.values())
        self.assertEqual(4, len(groups), "Fabric optimized and baseline, settings-runtime, the fixture case")
        self.assertIn((":client:fabric:runGameTestShulkerpreview", ":client:fabric:runGameTestMain",
                       ":client:fabric:runGameTestRestart"), tasks)
        dedicated = next(k for k, g in groups.items() if g["case"]["id"] == "D")
        self.assertIn("UNIFIED_ACCEPTANCE_SERVER_DIR", dedicated[3])
        self.assertIn(("UNIFIED_ACCEPTANCE_NETWORK", "dedicated"), dedicated[4])

    def test_the_launch_key_matches_the_captured_key(self):
        case = {"id": "D", "kind": "game", "task": ":t:runGameTestFabricDedicated", "fixture": "f",
                "fixture_role": "server", "env": {"UNIFIED_ACCEPTANCE_NETWORK": "dedicated"}}
        env = {"UNIFIED_ACCEPTANCE_PROFILE": "/p", "UNIFIED_ACCEPTANCE_CASE": "D", "UNIFIED_ACCEPTANCE_OPENAL": "/o",
               "UNIFIED_ACCEPTANCE_SERVER_DIR": "/s", "UNIFIED_ACCEPTANCE_NETWORK": "dedicated"}
        self.assertEqual(next(iter(runner.capture_groups([case]))), runner.capture_key(case, case["task"], env))
        env.pop("UNIFIED_ACCEPTANCE_SERVER_DIR")
        self.assertNotEqual(next(iter(runner.capture_groups([case]))), runner.capture_key(case, case["task"], env),
                            "a launch configured differently never reuses the capture")

    def test_direct_launch_substitutes_seeds_and_keeps_the_gate_and_placement(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            seed = root / "capture" / "profile"
            seed.mkdir(parents=True)
            (seed / "options.txt").write_text("seeded\n")
            profile = root / "real-profile"
            profile.mkdir()
            spec = {"command": ["java", "-Dunified.acceptance.case=PH-CASE", f"-Dx={seed}/config", "Main"],
                    "cwd": str(seed), "seed": str(seed),
                    "env_set": {"SDL_VIDEO_DRIVER": "x11", "UNIFIED_ACCEPTANCE_PROFILE": str(seed)},
                    "env_unset": ["XDG_ACTIVATION_TOKEN"],
                    "placeholders": {"UNIFIED_ACCEPTANCE_PROFILE": str(seed), "UNIFIED_ACCEPTANCE_CASE": "PH-CASE"}}
            env = {"UNIFIED_ACCEPTANCE_PROFILE": str(profile), "UNIFIED_ACCEPTANCE_CASE": "AT1-SETTINGS",
                   "XDG_ACTIVATION_TOKEN": "t", "UNIFIED_TEST_OUTPUT": "none"}
            slots = mock.Mock()
            fake_gate = mock.Mock(acquire_slot=mock.Mock(return_value=slots))
            with mock.patch.dict("sys.modules", mclaunch=fake_gate), \
                    mock.patch.object(runner, "launch", return_value=(0, False, True)) as launch:
                result = runner.direct_launch({"id": "AT1-SETTINGS", "kind": "game", "task": ":t:x"}, ":t:x", spec,
                                              profile, root / "launch.log", 60, env)
            self.assertEqual((0, False, True), result)
            command, _, _, launch_env = launch.call_args.args
            self.assertEqual(["java", "-Dunified.acceptance.case=AT1-SETTINGS", f"-Dx={profile}/config", "Main"],
                             command)
            self.assertEqual(profile, launch.call_args.kwargs["cwd"])
            self.assertEqual(str(profile), launch_env["UNIFIED_ACCEPTANCE_PROFILE"])
            self.assertEqual("x11", launch_env["SDL_VIDEO_DRIVER"])
            self.assertNotIn("XDG_ACTIVATION_TOKEN", launch_env)
            self.assertEqual("seeded\n", (profile / "options.txt").read_text(), "the task's own seed, as Gradle")
            fake_gate.acquire_slot.assert_called_once_with(1, timeout=60)
            slots.release.assert_called_once()

    def test_launches_carry_the_runner_reservation(self):
        env = runner.game_env({"id": "X"}, Path("/p"), "none")
        self.assertEqual("X", env["UNIFIED_GOVERNOR_RESERVED"], "Gradle and mclaunch must not admit it again")


if __name__ == "__main__":
    unittest.main()
