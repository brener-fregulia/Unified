#!/usr/bin/env python3
"""The qualification ledger: one source of truth for what was shown, on which commit and with which artifact.

  ledger.py import RUN...           adds the runner results (results.json or the run folder) of clean checkouts
  ledger.py add --minecraft 1.21.9 --loader forge --state CLIENT_ACCEPTANCE_VERIFIED --commit HASH \\
      --artifact JAR... --evidence TEXT --pass a,b [--fail c] [--blocked d] [--not-applicable e] [--note TEXT]
  ledger.py render [--check]        writes (or compares) the Markdown view

Nothing is inferred: an entry says what one run showed. A run of a dirty checkout is refused, because its commit does
not identify what ran. Results of different commits never add up to the qualification of a final artifact.
"""

import argparse
import datetime
import hashlib
import json
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DATA = ROOT / "docs/development/qualification-ledger.json"
VIEW = ROOT / "docs/development/qualification-ledger.md"
STATES = ("IMPLEMENTED", "BUILD_VERIFIED", "PACKAGED_START_VERIFIED", "CLIENT_ACCEPTANCE_VERIFIED",
          "SERVER_GAME_TEST_VERIFIED", "DEDICATED_TCP_VERIFIED", "TRANSACTION_QUALIFIED",
          "VIEWER_INTEGRATION_QUALIFIED", "BLOCKED", "NOT_APPLICABLE", "MANUAL_QA_PENDING")
SHORT = {"BUILD_VERIFIED": "build", "PACKAGED_START_VERIFIED": "start", "CLIENT_ACCEPTANCE_VERIFIED": "client",
         "SERVER_GAME_TEST_VERIFIED": "server tests", "DEDICATED_TCP_VERIFIED": "TCP",
         "TRANSACTION_QUALIFIED": "transactions", "VIEWER_INTEGRATION_QUALIFIED": "viewers",
         "IMPLEMENTED": "implemented", "BLOCKED": "blocked", "NOT_APPLICABLE": "n/a", "MANUAL_QA_PENDING": "manual"}
LOADERS = ("fabric", "neoforge", "forge", "paper")
VERDICTS = ("PASS", "FAIL", "BLOCKED", "NOT_APPLICABLE")
# BLOCKED_RESOURCES and RESOURCE_INTERRUPTED never tested anything: the machine was busy. They are not evidence.


VIEWERS = ("jei", "rei", "emi")


def version_key(text):
    return [int(part) for part in re.findall(r"\d+", text)]


def loader_of(case):
    for loader in ("neoforge", "forge", "paper"):
        if loader.upper() in case:
            return loader
    return "fabric"


def state_of(result):
    case = result["id"]
    if case.startswith(("RV3-", "RV4-")):
        return "VIEWER_INTEGRATION_QUALIFIED"
    if result.get("network") == "dedicated-tcp":
        # Only the cases that move items over a real connection qualify a transaction.
        return "TRANSACTION_QUALIFIED" if re.match(r"SA(3-TCP|3-STORAGE|34-|4-PAPER-TCP)", case) \
            else "DEDICATED_TCP_VERIFIED"
    return "CLIENT_ACCEPTANCE_VERIFIED"


def entries_of(run):
    """Ledger entries of one runner result: one per Minecraft release, loader and state."""
    path = Path(run)
    path = path / "results.json" if path.is_dir() else path
    data = json.loads(path.read_text(encoding="utf-8"))
    source = data["source"]
    if source.get("dirty"):
        raise ValueError(f"{path.parent.name}: the checkout was dirty, so its commit does not identify the code")
    jars = {}
    for key, jar in source.get("artifacts", {}).items():
        jars.setdefault(key.split(":")[0], {})[jar["file"]] = jar["sha256"]
    grouped = {}
    for result in data["results"]:
        if result["status"] not in VERDICTS or result["id"] == "distribution":
            continue  # a build that did not finish tested nothing
        used = {i["file"]: i["sha256"] for i in result.get("inputs", ()) if i.get("file", "").startswith("unified-")}
        minecraft = source.get("minecraft") or next(
            (m for m in jars for f in used if f in jars[m]), next(iter(jars), "26.3"))
        key = (minecraft, loader_of(result["id"]), state_of(result))
        entry = grouped.setdefault(key, {"artifacts": {}, "results": {v: [] for v in VERDICTS}})
        entry["artifacts"].update(used)
        entry["results"][result["status"]].append(result["id"])
    # The start, so that a rerun of one case is later than the long suite it repeats.
    status = path.parent / "status.json"
    started = json.loads(status.read_text(encoding="utf-8"))["run"]["started_epoch"] if status.exists() \
        else path.stat().st_mtime
    date = datetime.datetime.fromtimestamp(started).strftime("%Y-%m-%d %H:%M")
    return [{"minecraft": m, "loader": l, "state": s, "commit": source["commit"][:12], "date": date,
             "evidence": path.parent.name, "artifacts": dict(sorted(e["artifacts"].items())),
             "results": {v: sorted(ids) for v, ids in e["results"].items() if ids}}
            for (m, l, s), e in grouped.items()]


def identity(entry):
    return entry["minecraft"], entry["loader"], entry["state"], entry["evidence"], entry["commit"]


def merge(ledger, entries):
    known = {identity(e): i for i, e in enumerate(ledger["entries"])}
    for entry in entries:
        if identity(entry) in known:
            ledger["entries"][known[identity(entry)]] = entry
        else:
            ledger["entries"].append(entry)
    ledger["entries"].sort(key=lambda e: (version_key(e["minecraft"]), LOADERS.index(e["loader"]),
                                          STATES.index(e["state"]), e["date"], e["evidence"]))
    return ledger


def latest(entries):
    """The last verdict of each scenario. A later failure replaces an earlier pass."""
    verdicts = {}
    for entry in sorted(entries, key=lambda e: e["date"]):
        for verdict, ids in entry["results"].items():
            verdicts.update(dict.fromkeys(ids, verdict))
    return verdicts


def viewer_table(entries):
    """One line for each Minecraft release and viewer: the pinned build of each loader, and its latest verdict."""
    mods = json.loads((ROOT / "tests/acceptance/compatibility-mods.json").read_text(encoding="utf-8"))
    pinned = {(m["minecraft"], m["group"]): m["version"] for m in mods["mods"] if m["id"] == m["group"].split("-")[0]}
    absent = mods.get("not_applicable", {})
    lines = ["## Recipe viewers", "",
             "The pinned official build and the latest verdict of its scenario (native search, input, panels, and the live",
             "search switch where the viewer's API allows one; EMI's does not). *Not run* is no verdict. n/a: no official",
             "build, or one without the API that the integration needs. Loader builds: [compatibility census](../discovery/"
             "mv0-compatibility.md).", "",
             "| Minecraft | Viewer | Fabric | NeoForge | Forge |", "| --- | --- | --- | --- | --- |"]
    for version in sorted({v for v, group in pinned if group.split("-")[0] in VIEWERS}, key=version_key):
        for viewer in VIEWERS:
            cells = []
            for loader in ("fabric", "neoforge", "forge"):
                build = pinned.get((version, viewer if loader == "fabric" else f"{viewer}-{loader}"))
                verdicts = latest([e for e in entries if (e["minecraft"], e["loader"], e["state"])
                                   == (version, loader, "VIEWER_INTEGRATION_QUALIFIED")])
                verdict = next((v for case, v in verdicts.items() if case in (f"RV3-{viewer}".upper(),
                                                                              f"RV4-{viewer}".upper())), "*not run*")
                cells.append("n/a" if build is None or version in absent.get(viewer, {}).get("minecraft", [])
                             else f"{build.split('+')[0]}: {verdict}")
            if set(cells) != {"n/a"}:
                lines.append(f"| {version} | {viewer.upper()} | " + " | ".join(cells) + " |")
    return [*lines, ""]


def render(ledger):
    entries = ledger["entries"]
    versions = sorted({e["minecraft"] for e in entries}, key=version_key)
    lines = ["# Qualification ledger", "",
             "What was shown, on which commit and with which artifact. Generated from",
             "[qualification-ledger.json](qualification-ledger.json) by `tests/acceptance/ledger.py render`; do not edit",
             "this page by hand.", "",
             "**This is not a support claim.** Development completion, automated evidence, manual QA and publication are",
             "separate. Evidence of different commits does not add up to the qualification of a final artifact: that needs",
             "one frozen candidate commit and the full applicable matrix on it.", "", *ledger["notes"], "",
             "## Summary", "",
             "Each cell counts scenarios whose latest verdict is PASS. Failures are named.", "",
             "| Minecraft | Fabric | NeoForge | Forge | Paper |", "| --- | --- | --- | --- | --- |"]
    for version in versions:
        cells = []
        for loader in LOADERS:
            parts = []
            for state in STATES:
                own = [e for e in entries if (e["minecraft"], e["loader"], e["state"]) == (version, loader, state)]
                if not own:
                    continue
                verdicts = latest(own)
                passed = sum(v == "PASS" for v in verdicts.values())
                text = f"{SHORT[state]} {passed}" if passed else ""
                failed = sorted(c for c, v in verdicts.items() if v == "FAIL")
                blocked = sum(v == "BLOCKED" for v in verdicts.values())
                inapplicable = sum(v == "NOT_APPLICABLE" for v in verdicts.values())
                extra = ([f"**FAIL {', '.join(failed)}**"] if failed else []) + ([f"{blocked} blocked"] if blocked else []) \
                    + ([f"{inapplicable} n/a"] if inapplicable else [])
                parts.append(" ".join(filter(None, [text or SHORT[state], f"({'; '.join(extra)})" if extra else ""])))
            cells.append("<br>".join(parts) or "—")
        lines.append(f"| {version} | " + " | ".join(cells) + " |")
    lines += ["", *viewer_table(entries)]
    lines += ["## Evidence", "",
              "`run-…` is a runner folder on the desktop (`build/acceptance/`). Artifacts are SHA-256 prefixes; the JSON",
              "file has them in full.", ""]
    for version in versions:
        lines += [f"### {version}", "", "| Loader | State | Verdicts | Commit | Artifacts | Evidence |",
                  "| --- | --- | --- | --- | --- | --- |"]
        for e in (e for e in entries if e["minecraft"] == version):
            verdicts = "; ".join(f"{v}: {', '.join(ids)}" for v, ids in e["results"].items())
            jars = ", ".join(f"`{sha[:12]}`" for sha in e["artifacts"].values()) or "—"
            note = f". {e['note']}" if e.get("note") else ""
            lines.append(f"| {e['loader']} | {e['state']} | {verdicts} | `{e['commit'][:8]}` | {jars} | "
                         f"{e['evidence']}, {e['date']}{note} |")
        lines.append("")
    return "\n".join(lines).rstrip("\n") + "\n"


def load():
    return json.loads(DATA.read_text(encoding="utf-8")) if DATA.exists() else {"schema": 1, "notes": [], "entries": []}


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("import").add_argument("runs", nargs="+")
    add = commands.add_parser("add")
    add.add_argument("--minecraft", required=True)
    add.add_argument("--loader", required=True, choices=LOADERS)
    add.add_argument("--state", required=True, choices=STATES)
    add.add_argument("--commit", required=True)
    add.add_argument("--artifact", nargs="*", default=[])
    add.add_argument("--evidence", required=True)
    add.add_argument("--note")
    for verdict in VERDICTS:
        add.add_argument("--" + verdict.lower().replace("_", "-"), dest=verdict, default="")
    commands.add_parser("render").add_argument("--check", action="store_true")
    args = parser.parse_args(argv)
    ledger = load()
    if args.command == "render" and args.check:
        if VIEW.read_text(encoding="utf-8") != render(ledger):
            print("qualification-ledger.md is not what its JSON renders: run ledger.py render", file=sys.stderr)
            return 1
        return 0
    if args.command == "import":
        for run in args.runs:
            try:
                merge(ledger, entries_of(run))
            except ValueError as problem:
                print(f"skipped {problem}", file=sys.stderr)
    elif args.command == "add":
        commit = subprocess.run(["git", "rev-parse", "--verify", args.commit + "^{commit}"], cwd=ROOT, check=True,
                                capture_output=True, text=True).stdout.strip()
        results = {v: sorted(filter(None, getattr(args, v).split(","))) for v in VERDICTS}
        entry = {"minecraft": args.minecraft, "loader": args.loader, "state": args.state, "commit": commit[:12],
                 "date": datetime.datetime.now().strftime("%Y-%m-%d %H:%M"), "evidence": args.evidence,
                 "artifacts": {Path(j).name: hashlib.sha256(Path(j).read_bytes()).hexdigest() for j in args.artifact},
                 "results": {v: ids for v, ids in results.items() if ids}}
        if args.note:
            entry["note"] = args.note
        merge(ledger, [entry])
    DATA.write_text(json.dumps(ledger, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
    VIEW.write_text(render(ledger), encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
