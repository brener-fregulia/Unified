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
        self.assertEqual({"server": 1}, at4.instances({"kind": "server-spike"}))
        self.assertEqual({}, at4.instances({"kind": "eula-preflight"}))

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

    def test_pinned_manifest_is_complete(self):
        manifest = at4.load_mods()
        for entry in manifest["mods"]:
            self.assertEqual(64, len(entry["sha256"]))
            self.assertTrue(entry["url"].startswith("https://cdn.modrinth.com/"))
            self.assertIn(entry["minecraft"], entry["game_versions"])
        self.assertEqual({"26.3", "26.4"}, {m["minecraft"] for m in manifest["mods"]})

    def test_fast_selection_by_feature_and_changed_paths(self):
        manifest = json.loads((at4.HERE / "cases.json").read_text(encoding="utf-8"))
        ids = {case["id"] for case in manifest["cases"]}
        for feature in manifest["fast"]["features"].values():
            self.assertTrue(set(feature["cases"]) <= ids)
        names, cases = at4.fast_selection(manifest, ["shulker_preview"])
        self.assertEqual(["shulker_preview"], names)
        self.assertEqual(["AT2-SHULKER", "AT1-SETTINGS"], cases, "feature cases, then the regressions")
        names, _ = at4.fast_selection(
            manifest, changed=["client/fabric/src/main/java/unified/qol/feature/mousetweaks/X.java"])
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


if __name__ == "__main__":
    unittest.main()
