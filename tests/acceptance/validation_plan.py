#!/usr/bin/env python3
"""Milestone validation plans (AT4.2): several commands, runner invocations included, tracked as one plan.

    P=tests/acceptance/validation_plan.py
    python3 $P create at42 --title "AT4.2 validation"
    python3 $P add at42 unit -- python3 -m unittest discover -s tests/acceptance
    python3 $P add at42 paper-baseline --repeat 5 -- python3 tests/acceptance/runner.py SA4-PAPER-TCP
    python3 $P add at42 fast-264 --after unit -- python3 tests/acceptance/runner.py --profile fast --minecraft 26.4
    python3 $P run at42 [--jobs 2]      # runs pending tasks; resumable; never reruns a completed one
    python3 $P status at42 [--json]     # from any process, while `run` is active or after it ended
    python3 $P retry at42 paper-baseline   # explicitly queue one more attempt of a failed or blocked task
    python3 $P block at42 fast-264 --reason "26.4 fixture missing"
    python3 $P list

Plans live in build/validation/<name>/ (plan.json, one log per attempt), local and outside Git. A task is a command
and a repetition count; `--after` orders tasks (default: none, so `--jobs 1` runs them in the order added). Runner
tasks (tests/acceptance/runner.py) are linked to their run's status.json and results.json, so the plan aggregates
their scenario verdicts and uses their live ETA; other commands are judged by their exit code.

States: pending, running, passed, failed, blocked (BLOCKED, BLOCKED_RESOURCES or RESOURCE_INTERRUPTED without a FAIL,
or marked by hand), interrupted (the plan runner stopped before the attempt ended; resumed by the next `run`). A
passed, failed or blocked attempt is never rerun silently: `retry` adds an attempt on purpose. Milestone progress is
not acceptance-run progress: the plan counts tasks and repetitions, a run counts scenarios, and neither estimates the
remaining implementation work.
"""

import argparse
import contextlib
import json
import os
from pathlib import Path
import shlex
import signal
import subprocess
import sys
import threading
import time

import progress

try:
    import fcntl
except ImportError:  # Windows: one plan runner at a time by convention
    fcntl = None

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
PLANS = ROOT / "build" / "validation"
DONE = ("passed", "failed", "blocked")
FORMAT = "unified.validation.plan"


def plan_dir(name, root=None):
    if not name or "/" in name or name.startswith("."):
        raise ValueError(f"invalid plan name {name!r}")
    return (root or PLANS) / name


@contextlib.contextmanager
def locked(directory):
    """Serializes read-modify-write of plan.json between `run` and concurrent `add`, `retry` or `block`."""
    directory.mkdir(parents=True, exist_ok=True)
    with (directory / "plan.lock").open("w") as handle:
        if fcntl is not None:
            fcntl.flock(handle, fcntl.LOCK_EX)
        yield


def load(directory):
    try:
        data = json.loads((directory / "plan.json").read_text(encoding="utf-8"))
    except FileNotFoundError:
        raise ValueError(f"no validation plan at {directory}") from None
    if data.get("format") != FORMAT:
        raise ValueError(f"{directory / 'plan.json'} is not a validation plan")
    return data


def save(directory, plan):
    plan["updated_epoch"] = round(time.time(), 3)
    plan["updated_at"] = progress.iso(plan["updated_epoch"])
    progress.atomic_write_json(directory / "plan.json", plan)


def is_runner(command):
    paths = [part.replace("\\", "/") for part in command]
    return any(path.endswith("tests/acceptance/runner.py") or path == "runner.py" for path in paths)


def attempt_state(attempt):
    return attempt["state"]


def task_state(task):
    if task.get("blocked"):
        return "blocked"
    states = [attempt_state(a) for a in task["attempts"]]
    if "running" in states:
        return "running"
    # The latest attempt of each repetition decides (a retried repetition replaces its earlier verdict).
    latest = {}
    for attempt in task["attempts"]:
        latest[attempt["rep"]] = attempt["state"]
    finals = list(latest.values())
    if "failed" in finals:
        return "failed"
    if "blocked" in finals:
        return "blocked"
    if len([s for s in finals if s == "passed"]) >= task["repeat"]:
        return "passed"
    if "interrupted" in finals:
        return "interrupted"
    return "pending"


def next_rep(task):
    """The next repetition to run, or None. Completed repetitions are never repeated; an interrupted one resumes."""
    latest = {}
    for attempt in task["attempts"]:
        latest[attempt["rep"]] = attempt["state"]
    if task.get("blocked") or any(s in ("failed", "blocked") for s in latest.values()) \
            or "running" in latest.values():
        return None
    for rep in range(1, task["repeat"] + 1):
        if latest.get(rep) in (None, "interrupted", "queued"):
            return rep
    return None


def ready(plan, task):
    """(ready, reason) for a task's next repetition."""
    if next_rep(task) is None:
        return False, "nothing to run"
    by_id = {t["id"]: t for t in plan["tasks"]}
    for dependency in task.get("after", []):
        state = task_state(by_id[dependency]) if dependency in by_id else "missing"
        if state != "passed":
            return False, f"after {dependency} ({state})"
    return True, ""


def recover(plan, alive=progress.process_alive):
    """Attempts left running by a plan runner that no longer exists become interrupted (their child is stopped by
    its own runner's signal handling or already gone); a later `run` resumes them."""
    runner = plan.get("runner")
    if runner and alive(runner.get("process")) is not False:
        return []
    changed = []
    for task in plan["tasks"]:
        for attempt in task["attempts"]:
            if attempt["state"] == "running":
                attempt.update(state="interrupted", ended_epoch=round(time.time(), 3),
                               detail="plan runner stopped before the attempt ended")
                changed.append(f"{task['id']}#{attempt['rep']}")
    return changed


# ---------------------------------------------------------------- linked acceptance runs

def run_status(attempt):
    """The linked runner status record (live or final), or None."""
    path = attempt.get("status")
    if not path:
        link = attempt.get("link")
        try:
            path = json.loads(Path(link).read_text(encoding="utf-8")).get("status") if link else None
        except (OSError, ValueError):
            return None
        if path:
            attempt["status"] = path
    if not path:
        return None
    try:
        return progress.read_status(path)
    except ValueError:
        return None


def judge(command, code, status):
    """(state, detail, counts) for a finished attempt."""
    counts = (status or {}).get("progress", {}).get("counts") if status else None
    if code in (130, -signal.SIGINT, -signal.SIGTERM, 143):
        return "interrupted", f"exit {code}", counts
    if code == 0:
        return "passed", "exit 0", counts
    if counts:
        if counts.get("FAIL"):
            return "failed", f"exit {code}: {counts['FAIL']} FAIL", counts
        blocked = sum(counts.get(k, 0) for k in ("BLOCKED", "BLOCKED_RESOURCES", "RESOURCE_INTERRUPTED"))
        if blocked:
            return "blocked", f"exit {code}: {blocked} blocked or resource-limited scenario(s), no FAIL", counts
    return "failed", f"exit {code}", counts


# ---------------------------------------------------------------- estimates

def runner_preview(command, cwd=ROOT, timeout=120):
    """The runner's own plan estimate for a task that has not run yet (runner.py ... --plan json)."""
    try:
        done = subprocess.run([*command, "--plan", "json"], cwd=cwd, capture_output=True, text=True, timeout=timeout)
        data = json.loads(done.stdout)
    except (OSError, subprocess.SubprocessError, ValueError):
        return None
    eta = data.get("eta") or {}
    return {"low": eta.get("low_seconds"), "high": eta.get("high_seconds"), "confidence": eta.get("confidence"),
            "scenarios": data.get("plan", {}).get("totals", {}).get("scenarios"), "source": "runner plan"}


def repetition_estimate(task, now=None):
    """Remaining (low, high) seconds of one more repetition, from this task's own passed attempts, else its cached
    runner preview; None when unknown."""
    times = [a["ended_epoch"] - a["started_epoch"] for a in task["attempts"]
             if a["state"] == "passed" and a.get("ended_epoch") and a.get("started_epoch")]
    if times:
        estimate = progress.spread(times)
        return estimate["low"], estimate["high"], "previous repetitions"
    preview = task.get("preview")
    if preview and preview.get("low") is not None:
        return preview["low"], preview["high"], "runner plan"
    return None


def plan_eta(plan, now=None):
    """Remaining validation time: running attempts (their run's live ETA, or own history minus elapsed) and pending
    repetitions, over the plan's job count. Unknown tasks are listed, never guessed."""
    now = time.time() if now is None else now
    running_low, running_high, pending_low, pending_high, unknown = [], [], [], [], []
    for task in plan["tasks"]:
        state = task_state(task)
        if state in DONE:
            continue
        remaining_reps = task["repeat"] - sum(1 for a in latest_attempts(task) if a["state"] == "passed")
        for attempt in task["attempts"]:
            if attempt["state"] != "running":
                continue
            remaining_reps -= 1
            status = run_status(attempt)
            eta = (status or {}).get("eta") or {}
            if eta.get("low_seconds") is not None:
                running_low.append(eta["low_seconds"])
                running_high.append(eta["high_seconds"])
                continue
            estimate = repetition_estimate(task)
            if estimate:
                elapsed = now - attempt["started_epoch"]
                running_low.append(max(0.0, estimate[0] - elapsed))
                running_high.append(max(0.0, estimate[1] - elapsed))
            else:
                unknown.append(task["id"])
        if remaining_reps > 0 and not task.get("blocked"):
            estimate = repetition_estimate(task)
            if estimate:
                pending_low.extend([(estimate[0], False)] * remaining_reps)
                pending_high.extend([(estimate[1], False)] * remaining_reps)
            else:
                unknown.append(task["id"])
    jobs = max(1, plan.get("jobs", 1))
    low = progress.simulate(jobs, running_low, pending_low)
    high = progress.simulate(1 if jobs == 1 else max(1, jobs // 2), running_high, pending_high)
    return {"low_seconds": round(low, 1), "high_seconds": round(max(low, high), 1),
            "unknown_tasks": sorted(set(unknown)),
            "complete": not unknown}


def latest_attempts(task):
    latest = {}
    for attempt in task["attempts"]:
        latest[attempt["rep"]] = attempt
    return list(latest.values())


def summary(plan, now=None):
    now = time.time() if now is None else now
    states = [task_state(t) for t in plan["tasks"]]
    counts = {v: 0 for v in progress.VERDICTS}
    for task in plan["tasks"]:
        for attempt in latest_attempts(task):
            status = run_status(attempt) if attempt.get("link") or attempt.get("status") else None
            for verdict, number in ((status or {}).get("progress", {}).get("counts") or attempt.get("counts")
                                    or {}).items():
                counts[verdict] = counts.get(verdict, 0) + number
    starts = [a["started_epoch"] for t in plan["tasks"] for a in t["attempts"] if a.get("started_epoch")]
    ends = [a.get("ended_epoch") or now for t in plan["tasks"] for a in t["attempts"] if a.get("started_epoch")]
    busy = sum((a.get("ended_epoch") or now) - a["started_epoch"] for t in plan["tasks"] for a in t["attempts"]
               if a.get("started_epoch"))
    reps_total = sum(t["repeat"] for t in plan["tasks"])
    reps_done = sum(1 for t in plan["tasks"] for a in latest_attempts(t) if a["state"] in DONE)
    return {"tasks": len(states), "passed": states.count("passed"), "failed": states.count("failed"),
            "blocked": states.count("blocked"), "running": states.count("running"),
            "pending": states.count("pending") + states.count("interrupted"),
            "repetitions": {"total": reps_total, "done": reps_done},
            "scenario_counts": counts,
            "elapsed_seconds": round(max(ends) - min(starts), 1) if starts else 0.0,
            "task_seconds": round(busy, 1), "eta": plan_eta(plan, now)}


def runner_state(plan):
    runner = plan.get("runner")
    if not runner:
        return "idle", "no plan runner has started"
    if runner.get("ended_epoch"):
        return "idle", f"last run ended {progress.iso(runner['ended_epoch'])}"
    record = {"state": "running", "process": runner.get("process"), "updated_epoch": plan.get("updated_epoch", 0)}
    return progress.classify(record)


def describe(plan, now=None):
    now = time.time() if now is None else now
    info = summary(plan, now)
    state, reason = runner_state(plan)
    eta = info["eta"]
    if eta["complete"]:
        remaining = f"remaining {progress.duration_range(eta['low_seconds'], eta['high_seconds'])}"
    else:
        remaining = (f"remaining unknown ({len(eta['unknown_tasks'])} task(s) without an estimate: "
                     f"{', '.join(eta['unknown_tasks'])}; the known part is "
                     f"{progress.duration_range(eta['low_seconds'], eta['high_seconds'])})")
    lines = [f"Validation plan {plan['name']}" + (f" ({plan['title']})" if plan.get("title") else "")
             + f": runner {state} ({reason})",
             f"  tasks {info['passed'] + info['failed'] + info['blocked']}/{info['tasks']} done (passed "
             f"{info['passed']}, failed {info['failed']}, blocked {info['blocked']}) | running {info['running']} | "
             f"pending {info['pending']} | repetitions {info['repetitions']['done']}/{info['repetitions']['total']}",
             f"  elapsed {progress.duration(info['elapsed_seconds'])} wall, "
             f"{progress.duration(info['task_seconds'])} task time | {remaining}",
             "  scenarios (runner tasks): " + progress.counts_text(info["scenario_counts"])]
    for task in plan["tasks"]:
        state = task_state(task)
        done = sum(1 for a in latest_attempts(task) if a["state"] in DONE)
        line = f"  [{state:<11}] {task['id']:<20} {done}/{task['repeat']}"
        running = [a for a in task["attempts"] if a["state"] == "running"]
        for attempt in running:
            status = run_status(attempt)
            line += f"  rep {attempt['rep']} running {progress.duration(now - attempt['started_epoch'])}"
            if status:
                line += f" ({status['run']['id']}: {status['progress']['completed']}/{status['progress']['total']} " \
                        f"scenarios, {progress.eta_text(status.get('eta')) or status['state']})"
        if not running:
            last = task["attempts"][-1] if task["attempts"] else None
            if last and last.get("detail"):
                line += f"  {last['detail']}"
            if task.get("blocked"):
                line += f"  blocked: {task['blocked']}"
            elif state in ("pending", "interrupted"):
                ok, why = ready(plan, task)
                estimate = repetition_estimate(task)
                line += ("  ready" if ok else f"  waiting: {why}") + (
                    f", ~{progress.duration_range(estimate[0], estimate[1])} per repetition" if estimate else "")
        lines.append(line)
        lines.append(f"      $ {shlex.join(task['command'])}")
    return lines


# ---------------------------------------------------------------- commands

def cmd_create(args):
    directory = plan_dir(args.name)
    with locked(directory):
        if (directory / "plan.json").exists():
            print(f"plan {args.name} already exists: {directory}", file=sys.stderr)
            return 1
        save(directory, {"format": FORMAT, "version": 1, "name": args.name, "title": args.title,
                         "created_at": progress.iso(), "jobs": args.jobs, "tasks": []})
    print(f"Created validation plan {args.name}: {directory / 'plan.json'}")
    return 0


def cmd_add(args):
    directory = plan_dir(args.name)
    command = args.argv
    if not command:
        print("give the task's command after --", file=sys.stderr)
        return 1
    with locked(directory):
        plan = load(directory)
        if any(t["id"] == args.task for t in plan["tasks"]):
            print(f"task {args.task} already exists in {args.name}", file=sys.stderr)
            return 1
        unknown = [d for d in args.after if d not in {t["id"] for t in plan["tasks"]}]
        if unknown:
            print(f"unknown --after task(s): {', '.join(unknown)}", file=sys.stderr)
            return 1
        task = {"id": args.task, "command": command, "repeat": args.repeat, "after": args.after,
                "note": args.note, "added_at": progress.iso(), "runner": is_runner(command), "attempts": []}
        plan["tasks"].append(task)
        save(directory, plan)
    if task["runner"] and not args.no_preview:
        preview = runner_preview(command)
        with locked(directory):
            plan = load(directory)
            for stored in plan["tasks"]:
                if stored["id"] == args.task:
                    stored["preview"] = preview
            save(directory, plan)
    print(f"Added {args.task} ({args.repeat} repetition(s)) to {args.name}")
    return 0


def cmd_retry(args):
    directory = plan_dir(args.name)
    with locked(directory):
        plan = load(directory)
        task = next((t for t in plan["tasks"] if t["id"] == args.task), None)
        if task is None:
            print(f"no task {args.task}", file=sys.stderr)
            return 1
        latest = {a["rep"]: a for a in task["attempts"]}
        again = [rep for rep, a in latest.items() if a["state"] in ("failed", "blocked", "interrupted")]
        if not again and not task.get("blocked"):
            print(f"{args.task} has no failed, blocked or interrupted repetition to retry", file=sys.stderr)
            return 1
        for rep in again:
            task["attempts"].append({"rep": rep, "state": "queued", "detail": "retry requested",
                                     "queued_at": progress.iso()})
        task.pop("blocked", None)
        save(directory, plan)
    print(f"Queued {len(again) or 'the blocked'} repetition(s) of {args.task} again")
    return 0


def cmd_block(args):
    directory = plan_dir(args.name)
    with locked(directory):
        plan = load(directory)
        task = next((t for t in plan["tasks"] if t["id"] == args.task), None)
        if task is None:
            print(f"no task {args.task}", file=sys.stderr)
            return 1
        task["blocked"] = args.reason
        save(directory, plan)
    print(f"Marked {args.task} blocked: {args.reason}")
    return 0


def cmd_status(args):
    directory = plan_dir(args.name)
    try:
        plan = load(directory)
    except ValueError as error:
        print(error, file=sys.stderr)
        return 2
    if args.json:
        state, reason = runner_state(plan)
        print(json.dumps({"runner": {"state": state, "reason": reason}, "summary": summary(plan), "plan": plan},
                         indent=1, default=str))
    else:
        print("\n".join(describe(plan)))
    states = [task_state(t) for t in plan["tasks"]]
    if states and all(s == "passed" for s in states):
        return 0
    return 1 if any(s in ("failed", "blocked") for s in states) else 3


def cmd_list(args):
    for path in sorted(PLANS.glob("*/plan.json")) if PLANS.is_dir() else ():
        try:
            plan = load(path.parent)
        except ValueError:
            continue
        print(describe(plan)[0])
        print(describe(plan)[1])
    return 0


class PlanRunner:
    """Runs a plan's pending repetitions, at most `jobs` at once, re-reading plan.json between steps so tasks added
    meanwhile are picked up. Child commands run in their own session with output to a per-attempt log; a signal
    stops them gracefully (the acceptance runner then stops its own games and writes its verdict)."""

    poll = 1.0  # seconds between checks of the running children

    def __init__(self, directory, jobs, interval):
        self.directory, self.jobs, self.interval = directory, jobs, interval
        self.children = {}  # (task, rep) -> Popen
        self.stopping = False

    def update(self, change):
        with locked(self.directory):
            plan = load(self.directory)
            result = change(plan)
            plan.setdefault("runner", {})["process"] = progress.process_identity()
            save(self.directory, plan)
        return result

    def start(self, plan, task, rep):
        attempts = task["attempts"]
        queued = next((a for a in attempts if a["rep"] == rep and a["state"] == "queued"), None)
        number = sum(1 for a in attempts if a["rep"] == rep and a["state"] != "queued") + 1
        stem = f"{task['id']}-{rep}-{number}"
        log = self.directory / f"{stem}.log"
        link = self.directory / f"{stem}.link.json"
        link.unlink(missing_ok=True)
        attempt = {"rep": rep, "attempt": number, "state": "running", "started_epoch": round(time.time(), 3),
                   "started_at": progress.iso(), "log": str(log), "link": str(link) if task["runner"] else None}
        if queued:
            attempts.remove(queued)
        attempts.append(attempt)
        env = dict(os.environ, UNIFIED_VALIDATION_TASK=f"{plan['name']}/{task['id']}#{rep}")
        if task["runner"]:
            env["UNIFIED_VALIDATION_LINK"] = str(link)  # the runner writes its evidence and status paths here
        with log.open("wb") as output:
            child = subprocess.Popen(task["command"], cwd=ROOT, env=env, stdout=output, stderr=subprocess.STDOUT,
                                     stdin=subprocess.DEVNULL, start_new_session=sys.platform != "win32")
        self.children[(task["id"], rep)] = child
        attempt["pid"] = child.pid
        print(f"{progress.iso()} start {task['id']} rep {rep}/{task['repeat']} (attempt {number}): log {log}",
              flush=True)

    def reap(self, plan):
        for key, child in list(self.children.items()):
            code = child.poll()
            if code is None:
                continue
            del self.children[key]
            task = next(t for t in plan["tasks"] if t["id"] == key[0])
            attempt = next(a for a in reversed(task["attempts"]) if a["rep"] == key[1] and a["state"] == "running")
            status = run_status(attempt) if task["runner"] else None
            state, detail, counts = judge(task["command"], code, status)
            if self.stopping and state != "passed":
                state, detail = "interrupted", f"stopped by the plan runner (exit {code})"
            attempt.update(state=state, detail=detail, exit=code, counts=counts,
                           ended_epoch=round(time.time(), 3), ended_at=progress.iso())
            if status:
                attempt["evidence"] = status["run"]["evidence"]
            print(f"{progress.iso()} end   {key[0]} rep {key[1]}: {state.upper()} ({detail}) after "
                  f"{progress.duration(attempt['ended_epoch'] - attempt['started_epoch'])}", flush=True)

    def schedule(self, plan):
        if self.stopping:
            return
        for task in plan["tasks"]:
            if len(self.children) >= self.jobs:
                return
            if any(key[0] == task["id"] for key in self.children):
                continue  # repetitions of one task run consecutively
            ok, _ = ready(plan, task)
            if ok:
                self.start(plan, task, next_rep(task))

    def stop_children(self, grace=180):
        self.stopping = True
        for child in self.children.values():
            with contextlib.suppress(ProcessLookupError, PermissionError):
                if sys.platform == "win32":
                    child.terminate()
                else:
                    os.killpg(child.pid, signal.SIGTERM)
        deadline = time.monotonic() + grace
        while any(c.poll() is None for c in self.children.values()) and time.monotonic() < deadline:
            time.sleep(1)
        for child in self.children.values():
            if child.poll() is None:  # last resort: only processes this plan runner started
                with contextlib.suppress(ProcessLookupError, PermissionError):
                    os.killpg(child.pid, signal.SIGKILL) if sys.platform != "win32" else child.kill()
                child.wait()

    def run(self):
        resumed = self.update(recover)
        for item in resumed:
            print(f"Resuming interrupted attempt {item} (its plan runner had stopped)", flush=True)
        self.update(lambda plan: plan.setdefault("runner", {}).update(started_at=progress.iso(), ended_epoch=None,
                                                                      jobs=self.jobs) or plan.update(jobs=self.jobs))
        heartbeat = threading.Event()

        def beat():
            while not heartbeat.wait(progress.HEARTBEAT):
                self.update(lambda plan: None)
        threading.Thread(target=beat, daemon=True).start()
        last_report = time.monotonic()
        try:
            while True:
                plan = self.update(lambda plan: (self.reap(plan), self.schedule(plan), plan)[2])
                if not self.children:
                    break
                if time.monotonic() - last_report >= self.interval:
                    last_report = time.monotonic()
                    print("\n".join(describe(plan)[:4]), flush=True)
                time.sleep(self.poll)
        except KeyboardInterrupt:
            print("Plan runner interrupted: stopping its running tasks gracefully", flush=True)
            self.stop_children()
            self.update(lambda plan: self.reap(plan))
            raise
        finally:
            heartbeat.set()
            self.update(lambda plan: plan["runner"].update(ended_epoch=round(time.time(), 3)))
        plan = load(self.directory)
        print("\n".join(describe(plan)), flush=True)
        states = [task_state(t) for t in plan["tasks"]]
        return 0 if states and all(s == "passed" for s in states) else 1


def cmd_run(args):
    directory = plan_dir(args.name)
    try:
        plan = load(directory)
    except ValueError as error:
        print(error, file=sys.stderr)
        return 2
    with (directory / "run.lock").open("w") as handle:
        if fcntl is not None:
            try:
                fcntl.flock(handle, fcntl.LOCK_EX | fcntl.LOCK_NB)
            except BlockingIOError:
                print(f"plan {args.name} is already being run by another process", file=sys.stderr)
                return 1
        return PlanRunner(directory, args.jobs or plan.get("jobs", 1), args.interval).run()


def interrupt(signum, frame):
    raise KeyboardInterrupt


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command", required=True)
    p = commands.add_parser("create")
    p.add_argument("name")
    p.add_argument("--title")
    p.add_argument("--jobs", type=int, default=1, help="tasks run at once by `run` (default 1, sequential)")
    p = commands.add_parser("add")
    p.add_argument("name")
    p.add_argument("task")
    p.add_argument("--repeat", type=int, default=1)
    p.add_argument("--after", action="append", default=[], help="run only after this task passed (repeatable)")
    p.add_argument("--note")
    p.add_argument("--no-preview", action="store_true", help="do not ask the runner for its plan estimate")
    p.epilog = "Give the task's command after --."
    p = commands.add_parser("run")
    p.add_argument("name")
    p.add_argument("--jobs", type=int)
    p.add_argument("--interval", type=float, default=300.0, help="seconds between plan summaries (default 300)")
    p = commands.add_parser("status")
    p.add_argument("name")
    p.add_argument("--json", action="store_true")
    p = commands.add_parser("retry")
    p.add_argument("name")
    p.add_argument("task")
    p = commands.add_parser("block")
    p.add_argument("name")
    p.add_argument("task")
    p.add_argument("--reason", required=True)
    commands.add_parser("list")
    argv = list(sys.argv[1:] if argv is None else argv)
    command = []
    if "--" in argv:  # everything after the first -- is the task's command, options included
        command = argv[argv.index("--") + 1:]
        argv = argv[:argv.index("--")]
    args = parser.parse_args(argv)
    args.argv = command
    if getattr(args, "repeat", 1) < 1 or (getattr(args, "jobs", None) or 1) < 1:
        parser.error("--repeat and --jobs must be at least 1")
    return {"create": cmd_create, "add": cmd_add, "run": cmd_run, "status": cmd_status, "retry": cmd_retry,
            "block": cmd_block, "list": cmd_list}[args.command](args)


if __name__ == "__main__":
    signal.signal(signal.SIGTERM, interrupt)
    if hasattr(signal, "SIGHUP"):
        signal.signal(signal.SIGHUP, interrupt)
    try:
        sys.exit(main())
    except ValueError as error:
        print(error, file=sys.stderr)
        sys.exit(2)
