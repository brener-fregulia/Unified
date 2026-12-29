"""The qualification ledger: clean runs only, latest verdict wins, and the Markdown view follows its JSON."""

import json
import tempfile
import unittest
from pathlib import Path

import ledger


def run(folder, name, started, results, dirty=False, commit="a" * 40):
    path = Path(folder) / name
    path.mkdir()
    (path / "status.json").write_text(json.dumps({"run": {"started_epoch": started}}))
    jar = {"file": "unified-client-1.21.3.0-fabric.jar", "sha256": "0" * 64}
    (path / "results.json").write_text(json.dumps({
        "source": {"commit": commit, "dirty": dirty, "minecraft": "1.21.3", "artifacts": {"1.21.3": jar}},
        "results": [{"id": case, "status": status, "network": network, "inputs": [jar]}
                    for case, status, network in results]}))
    return path


class LedgerTest(unittest.TestCase):
    def test_a_dirty_checkout_is_no_evidence(self):
        with tempfile.TemporaryDirectory() as folder, self.assertRaisesRegex(ValueError, "dirty"):
            ledger.entries_of(run(folder, "run-a", 1, [("AT2-CHAT", "PASS", "client")], dirty=True))

    def test_states_follow_what_the_case_really_does(self):
        with tempfile.TemporaryDirectory() as folder:
            entries = ledger.entries_of(run(folder, "run-a", 1, [
                ("AT2-CHAT", "PASS", "client"), ("RV3-REI", "PASS", "client"), ("SA3-TCP", "PASS", "dedicated-tcp"),
                ("AT3-PAPER-TCP", "PASS", "dedicated-tcp"), ("AT2-ZOOM", "BLOCKED_RESOURCES", "client"),
                ("distribution", "FAIL", "client")]))
        self.assertEqual({("fabric", "CLIENT_ACCEPTANCE_VERIFIED"), ("fabric", "VIEWER_INTEGRATION_QUALIFIED"),
                          ("fabric", "TRANSACTION_QUALIFIED"), ("paper", "DEDICATED_TCP_VERIFIED")},
                         {(e["loader"], e["state"]) for e in entries})
        cases = {c for e in entries for ids in e["results"].values() for c in ids}
        self.assertFalse({"AT2-ZOOM", "distribution"} & cases, "neither tested anything")

    def test_the_viewer_table_names_what_was_not_run_and_what_does_not_exist(self):
        entry = {"minecraft": "1.21.1", "loader": "neoforge", "state": "VIEWER_INTEGRATION_QUALIFIED", "date": "1",
                 "results": {"PASS": ["RV4-EMI"]}}
        table = ledger.viewer_table([entry])
        emi = next(line for line in table if line.startswith("| 1.21.1 | EMI"))
        self.assertRegex(emi, r"\| 1\.1\.24: \*not run\* \| 1\.1\.24: PASS \| n/a \|$")
        self.assertFalse([line for line in table if line.startswith("| 26.3 | EMI")])

    def test_the_latest_verdict_wins_in_both_directions(self):
        with tempfile.TemporaryDirectory() as folder:
            runs = [run(folder, "run-a", 1_800_000_000, [("AT2-CHAT", "FAIL", "client"), ("AT2-TABS", "PASS", "client")]),
                    run(folder, "run-b", 1_800_000_600, [("AT2-CHAT", "PASS", "client"), ("AT2-TABS", "FAIL", "client")])]
            data = ledger.merge({"notes": [], "entries": []}, [e for r in reversed(runs) for e in ledger.entries_of(r)])
        self.assertEqual({"AT2-CHAT": "PASS", "AT2-TABS": "FAIL"}, ledger.latest(data["entries"]))
        self.assertIn("**FAIL AT2-TABS**", ledger.render(data))
        self.assertEqual(2, len(ledger.merge(data, data["entries"][:1])["entries"]), "importing again adds nothing")

    def test_the_view_is_what_the_data_renders(self):
        self.assertEqual(ledger.VIEW.read_text(encoding="utf-8"), ledger.render(ledger.load()),
                         "run tests/acceptance/ledger.py render")


if __name__ == "__main__":
    unittest.main()
