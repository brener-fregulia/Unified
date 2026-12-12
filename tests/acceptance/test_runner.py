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
        with patch.object(runner, "EULA_FIXTURE", self.evidence):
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
