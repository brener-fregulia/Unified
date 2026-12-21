#!/usr/bin/env python3
"""Inspect acceptance runs from another process without touching them (AT4.2). Reads only status.json files and the
local duration history; never signals, locks or launches anything.

    python3 tests/acceptance/status.py                     # runs that are running, stale or abandoned, and the latest
    python3 tests/acceptance/status.py show [RUN]           # one run (default: the most recent); RUN is a run-xxxx
                                                            # name, an evidence directory or a status.json path
    python3 tests/acceptance/status.py show RUN --json      # the record plus its classification, for agents
    python3 tests/acceptance/status.py watch [RUN]          # print a summary line every --interval seconds until it ends
    python3 tests/acceptance/status.py history import [DIR ...]   # seed local history from earlier results.json
    python3 tests/acceptance/status.py history show [CASE]  # what the history knows

Exit codes of show/watch: 0 finished with a passing verdict, 1 finished otherwise, 2 no such run, 3 running, 4 stale,
5 abandoned or interrupted. Format: docs/architecture/autonomous-acceptance.md ("AT4.2").
"""

import argparse
import json
from pathlib import Path
import sys
import time

import progress

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
EVIDENCE = ROOT / "build" / "acceptance"
EXIT = {"finished": 1, "running": 3, "stale": 4, "abandoned": 5, "interrupted": 5, "failed": 1, "unknown": 2,
        "planned": 0}


def status_files(root=None):
    root = root or EVIDENCE
    files = [p for p in root.glob("run-*/status.json")] if root.is_dir() else []
    return sorted(files, key=lambda p: p.stat().st_mtime, reverse=True)


def resolve(run, root=None):
    root = root or EVIDENCE
    if run is None:
        files = status_files(root)
        if not files:
            raise ValueError(f"no acceptance status records under {root}")
        return files[0]
    path = Path(run)
    if path.is_file():
        return path
    if path.is_dir():
        return path / "status.json"
    return root / run / "status.json"


def describe(status, state, reason):
    """Human-readable view of one record."""
    lines = [f"{status['run']['id']}: {state.upper()} ({reason})",
             f"  started {status['run']['started_at']}, updated {status['updated_at']}, pid "
             f"{status['process']['pid']}, commit {str(status['run'].get('commit'))[:10]}"
             + (" (dirty)" if status["run"].get("dirty") else ""),
             "  " + progress.summary_line(status).replace("[progress] ", "")]
    if status.get("verdict"):
        lines.append(f"  verdict: {status['verdict']['summary']} (exit {status['verdict']['exit_code']})")
    for scenario in status["scenarios"]:
        if scenario["state"] == "running":
            lines.append(f"  RUN  {scenario['id']}: {progress.PHASE_LABELS.get(scenario['phase'], scenario['phase'])}"
                         f" {progress.duration(scenario['phase_seconds'])}, "
                         f"{progress.duration(scenario['active_seconds'])} active")
        elif scenario["state"] == "waiting":
            lines.append(f"  WAIT {scenario['id']}: {scenario['waiting_reason']} "
                         f"({progress.duration(scenario['phase_seconds'])})")
    for scenario in status["scenarios"]:
        if scenario["state"] == "stopped":
            lines.append(f"  STOP {scenario['id']}: stopped while "
                         f"{progress.PHASE_LABELS.get(scenario.get('stopped_in'), 'running')}, no verdict")
    done = [s for s in status["scenarios"] if s["state"] == "done"]
    for scenario in done:
        waits = sum(scenario["waits"].values())
        lines.append(f"  DONE {scenario['id']}: {scenario['verdict']} in {progress.duration(scenario['active_seconds'])}"
                     + (f" (+{progress.duration(waits)} waiting)" if waits >= 1 else ""))
    if state in ("stale", "abandoned"):
        lines.append("  This record is not a healthy running process: do not wait on it. Check `ps` for the "
                     "runner and its games before starting another run.")
    return lines


def show(args):
    try:
        path = resolve(args.run)
        status = progress.read_status(path)
    except ValueError as error:
        print(error, file=sys.stderr)
        return 2
    state, reason = progress.classify(status)
    if args.json:
        print(json.dumps({"classification": {"state": state, "reason": reason, "path": str(path)},
                          "status": status}, indent=1))
    else:
        print("\n".join(describe(status, state, reason)))
    if state == "finished":
        return 0 if (status.get("verdict") or {}).get("passed") else 1
    return EXIT.get(state, 2)


def watch(args):
    try:
        path = resolve(args.run)
    except ValueError as error:
        print(error, file=sys.stderr)
        return 2
    while True:
        try:
            status = progress.read_status(path)
        except ValueError as error:
            print(error, file=sys.stderr)
            return 2
        state, reason = progress.classify(status)
        print(f"{time.strftime('%H:%M:%S')} {state}: " + progress.summary_line(status).replace("[progress] ", ""),
              flush=True)
        if state not in ("running",):
            print(f"{state}: {reason}", flush=True)
            if state == "finished":
                return 0 if (status.get("verdict") or {}).get("passed") else 1
            return EXIT.get(state, 2)
        time.sleep(args.interval)


def overview(args):
    files = status_files()
    if not files:
        print(f"No acceptance status records under {EVIDENCE}")
        return 2
    shown = 0
    for path in files[:args.limit]:
        try:
            status = progress.read_status(path)
        except ValueError:
            continue
        state, reason = progress.classify(status)
        if state in ("running", "stale", "abandoned") or shown == 0:
            print("\n".join(describe(status, state, reason)[:3]))
            shown += 1
    return 0


def import_results(directories, history):
    """Seeds the history from earlier results.json files (before AT4.2 there was no history). Imported samples have
    no definition hash and are marked imported: they never reach high confidence. Each run is imported once."""
    seen = history.imported_runs() | {r.get("run") for r in history.records}
    added = []
    for directory in directories:
        for results in sorted(Path(directory).glob("run-*/results.json")):
            run = results.parent.name
            if run in seen:
                continue
            try:
                data = json.loads(results.read_text(encoding="utf-8"))
            except (OSError, ValueError):
                continue
            minecraft = (data.get("source") or {}).get("minecraft") or "26.3"
            at = results.stat().st_mtime
            for result in data.get("results", []):
                instances = (result.get("diagnostics") or {}).get("instances")
                if not isinstance(result.get("seconds"), (int, float)) or instances is None or not result.get("id"):
                    continue
                launchers = set((result.get("diagnostics") or {}).get("launchers") or [])
                added.append({"kind": "scenario", "case": progress.base_id(result["id"]), "id": result["id"],
                              "minecraft": minecraft if result["id"] != "MV21-PORTABILITY" else "26.3+26.4",
                              "environment": result.get("environment"),
                              "instances": progress.instances_code(instances),
                              "profile_class": progress.profile_class(data.get("profile")),
                              "launch": "direct" if launchers == {"direct"} else "gradle",
                              "definition": None, "status": result.get("status"),
                              "active": result["seconds"], "waits": {}, "phases": {}, "run": run,
                              "imported": True, "at": at})
            seen.add(run)
    history.append(added)
    return len(added)


def history_command(args):
    history = progress.History()
    if args.action == "import":
        count = import_results(args.paths or [EVIDENCE], history)
        print(f"Imported {count} scenario sample(s) into {history.path}")
        return 0
    rows = {}
    for record in history.records:
        if record.get("kind") != "scenario" or (args.paths and record.get("case") not in args.paths):
            continue
        key = progress.sample_key(record)
        rows.setdefault(key, []).append(record)
    print(f"History: {history.path} ({len(history.records)} record(s))")
    for key, records in sorted(rows.items(), key=lambda item: [str(v) for v in item[0]]):
        passed = [r["active"] for r in records if r.get("status") == "PASS"]
        other = len(records) - len(passed)
        estimate = progress.spread(passed) if passed else None
        label = " ".join(str(v) for v in key if v is not None)
        print(f"  {label}: {len(passed)} PASS"
              + (f" (typical {progress.duration(estimate['typical'])}, range "
                 f"{progress.duration_range(estimate['low'], estimate['high'])})" if estimate else "")
              + (f", {other} other verdict(s) not used for estimates" if other else ""))
    return 0


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command")
    show_parser = commands.add_parser("show", help="one run's status")
    show_parser.add_argument("run", nargs="?")
    show_parser.add_argument("--json", action="store_true")
    watch_parser = commands.add_parser("watch", help="follow one run until it ends")
    watch_parser.add_argument("run", nargs="?")
    watch_parser.add_argument("--interval", type=float, default=30.0)
    history_parser = commands.add_parser("history", help="local duration history")
    history_parser.add_argument("action", choices=("import", "show"))
    history_parser.add_argument("paths", nargs="*")
    parser.add_argument("--limit", type=int, default=20, help=argparse.SUPPRESS)
    args = parser.parse_args(argv)
    if args.command == "show":
        return show(args)
    if args.command == "watch":
        return watch(args)
    if args.command == "history":
        return history_command(args)
    return overview(args)


if __name__ == "__main__":
    sys.exit(main())
