#!/usr/bin/env python3
"""Checks the `paths` filters of every workflow in .github/workflows against a trigger matrix.

Run from anywhere: `python3 .github/scripts/check_workflow_triggers.py`. Standard library only; needs `git` on PATH
for the repository-wide checks. Exits 1 on the first failed expectation set (all failures are printed).

It reproduces GitHub's documented path-filter semantics, which is all the workflows use:
  * `*` matches any characters except `/`; `**` matches any characters including `/`; `**/` also matches nothing
    (so `**/*.md` matches `README.md`); `?` matches one character except `/`.
  * Patterns are evaluated in order and the last pattern that matches a file decides: a `!` pattern excludes it.
  * A workflow runs when at least one changed file is included. A changed file set is what GitHub diffs for the
    event: for a push, every file changed between the previous and the new head (all pushed commits together); for
    a pull request, the three-dot diff. A deleted file counts by its old path; a rename counts both paths.
Other glob features (`[]`, `+`, braces) are rejected so the checker never silently disagrees with GitHub.

Workflows are parsed with a small line reader, not a YAML library, so it only accepts the layout the repository
uses: `on:` with `push:` (`branches: [main]`, `paths:`), `pull_request:` (`paths:`) and `workflow_dispatch:`.
"""

import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
WORKFLOWS = ROOT / ".github" / "workflows"

# Gradle modules and the workflow that builds each (owner). Used for the repository-wide checks.
MODULE_OWNERS = {
    "mods/qol/": "qol",
    "mods/optimizations/": "optimizations",
    "mods/server/": "server",
    "plugins/paper/": "paper",
    "libs/settings/": "settings",
    "libs/protocol/": "protocol",
}

BUILD = {"qol", "optimizations", "settings", "protocol", "server", "paper"}
# Development-only spikes with their own narrow workflows (MDA1a); never triggered by root build files.
SPIKES = {"spike-multiloader", "spike-native-ffm"}
# Packaging guard (R1a): collects and verifies dist/ when a module that ships in it, a shared build file or the guard
# changes.
DIST = {"dist"}
ALL = BUILD | SPIKES | DIST | {"ci-triggers"}

# (description, changed files, workflows expected to run). Paths are real repository paths.
MATRIX = [
    ("README.md only", ["README.md"], set()),
    ("AGENTS.md only", ["AGENTS.md"], set()),
    ("docs Markdown only", ["docs/architecture/monorepo.md", "docs/qa/pending-manual-tests.md",
                            "docs/development/technical-backlog.md", "docs/benchmarks/unified-server-paper-sc4-1.md",
                            "docs/qol/specifications/target-info-v1.md", "docs/discovery/unified-server-companion.md"],
     set()),
    ("docs benchmark data (JSON under docs/)", ["docs/benchmarks/data/unified-server-paper-sc4-1-adapter.json"], set()),
    ("mods/qol/README.md only", ["mods/qol/README.md"], set()),
    ("every module changelog", ["mods/qol/CHANGELOG.md", "mods/optimizations/CHANGELOG.md",
                                "mods/server/CHANGELOG.md", "plugins/paper/CHANGELOG.md",
                                "libs/settings/CHANGELOG.md"], set()),
    ("spike README", ["spikes/unified-settings-nesting/README.md"], set()),
    ("spike (separate Gradle build, not in the root build)", ["spikes/unified-settings-nesting/build.gradle.kts"],
     set()),
    ("multi-loader spike source", ["spikes/multiloader/common/src/main/kotlin/unified/mlspike/SpikeCommon.kt"],
     {"spike-multiloader"}),
    ("multi-loader spike build script", ["spikes/multiloader/neoforge/build.gradle.kts"], {"spike-multiloader"}),
    ("multi-loader spike README", ["spikes/multiloader/README.md"], set()),
    ("native spike Rust source", ["spikes/native-ffm/rust/src/lib.rs"], {"spike-native-ffm"}),
    ("native spike C reference and runner", ["spikes/native-ffm/c/unified_spike.c", "spikes/native-ffm/run.sh"],
     {"spike-native-ffm"}),
    ("native spike README", ["spikes/native-ffm/README.md"], set()),
    ("spike-multiloader.yml", [".github/workflows/spike-multiloader.yml"], {"spike-multiloader", "ci-triggers"}),
    ("packaging guard (R1a verifier)", ["gradle/verification/ArchiveVerifier.java"],
     BUILD | DIST | {"spike-multiloader"}),
    ("packaging guard negative tests", ["gradle/verification/ArchiveVerifierTest.java"],
     BUILD | DIST | {"spike-multiloader"}),
    ("dist.yml", [".github/workflows/dist.yml"], {"dist", "ci-triggers"}),
    ("Settings NeoForge adapter does not change dist/",
     ["libs/settings/neoforge/src/main/java/unified/settings/neoforge/UnifiedSettingsNeoForge.java"], {"settings"}),
    ("universal spike build script", ["spikes/multiloader/universal/client/build.gradle.kts"], {"spike-multiloader"}),
    ("spike-native-ffm.yml", [".github/workflows/spike-native-ffm.yml"], {"spike-native-ffm", "ci-triggers"}),
    ("QoL source", ["mods/qol/src/main/java/unified/qol/QolUnifiedClient.java"], {"qol", "dist"}),
    ("QoL source + docs + changelog", ["mods/qol/src/main/java/unified/qol/QolUnifiedClient.java", "docs/README.md",
                                       "mods/qol/CHANGELOG.md"], {"qol", "dist"}),
    ("QoL source deleted (old path)", ["mods/qol/src/main/java/unified/qol/Removed.java"], {"qol", "dist"}),
    ("QoL rename into docs (both paths)", ["mods/qol/src/main/resources/old.json", "docs/old.json"], {"qol", "dist"}),
    ("rename between Markdown files", ["mods/qol/README.md", "docs/qol/README.md"], set()),
    ("QoL fabric.mod.json", ["mods/qol/src/main/resources/fabric.mod.json"], {"qol", "dist"}),
    ("QoL Mixin configuration", ["mods/qol/src/main/resources/qol_unified.mixins.json"], {"qol", "dist"}),
    ("QoL translation", ["mods/qol/src/main/resources/assets/qol_unified/lang/pt_br.json"], {"qol", "dist"}),
    ("QoL texture", ["mods/qol/src/main/resources/assets/qol_unified/textures/gui/sprites/food_hud/saturation_1.png"], {"qol", "dist"}),
    ("QoL unit test", ["mods/qol/src/test/java/unified/qol/core/CoreRuntimeTest.java"], {"qol", "dist"}),
    ("QoL module properties", ["mods/qol/gradle.properties"], {"qol", "dist"}),
    ("QoL build script", ["mods/qol/build.gradle.kts"], {"qol", "dist"}),
    ("Optimizations source", ["mods/optimizations/src/main/java/unified/optimizations/OptimizationsPaths.java"],
     {"optimizations", "dist"}),
    ("Settings common source", ["libs/settings/common/src/main/kotlin/unified/settings/ui/SettingsEntry.kt"],
     {"settings", "qol", "optimizations", "dist"}),
    ("Settings Fabric adapter", ["libs/settings/fabric/src/main/kotlin/unified/settings/UnifiedSettingsClient.kt"],
     {"settings", "qol", "optimizations", "dist"}),
    ("Settings Fabric build script", ["libs/settings/fabric/build.gradle.kts"], {"settings", "qol", "optimizations", "dist"}),
    ("Settings NeoForge adapter (no Fabric consumer)",
     ["libs/settings/neoforge/src/main/java/unified/settings/neoforge/UnifiedSettingsNeoForge.java"], {"settings"}),
    ("Settings NeoForge build script and metadata", ["libs/settings/neoforge/build.gradle.kts",
     "libs/settings/neoforge/src/main/resources/META-INF/neoforge.mods.toml"], {"settings"}),
    ("Settings NeoForge runtime tests",
     ["tests/settings-neoforge-runtime/src/main/java/unified/settings/neoforgetest/SettingsNeoForgeRuntimeTest.java"],
     {"settings"}),
    ("packaged-install test runner (local only)", ["tests/packaged/settings.sh", "tests/packaged/mclaunch.py"], set()),
    ("Settings version (read by both mods)", ["libs/settings/gradle.properties"],
     {"settings", "qol", "optimizations", "dist"}),
    ("Protocol source", ["libs/protocol/src/main/java/unified/protocol/Capabilities.java"],
     {"protocol", "qol", "server", "paper", "dist"}),
    ("Protocol test vectors (.txt resource)", ["libs/protocol/src/test/resources/unified/protocol/vectors-v1.txt"],
     {"protocol", "qol", "server", "paper", "dist"}),
    ("Fabric Server source", ["mods/server/src/main/java/unified/server/CompanionPayload.java"], {"server", "dist"}),
    ("Paper source", ["plugins/paper/src/main/java/unified/server/paper/PaperCompanion.java"], {"paper", "dist"}),
    ("Paper paper-plugin.yml", ["plugins/paper/src/main/resources/paper-plugin.yml"], {"paper", "dist"}),
    ("Settings runtime tests", ["tests/settings-runtime/src/main/java/unified/settings/runtimetest/SettingsRuntimeGameTest.java"],
     {"settings", "qol", "optimizations"}),
    ("Server runtime tests", ["tests/server-runtime/src/main/java/unified/server/runtimetest/PaperScenario.java"],
     {"server", "paper", "qol"}),
    ("Server runtime tests build script", ["tests/server-runtime/build.gradle.kts"], {"server", "paper", "qol"}),
    ("root build.gradle.kts", ["build.gradle.kts"], BUILD | DIST),
    ("settings.gradle.kts", ["settings.gradle.kts"], BUILD | DIST),
    ("root gradle.properties", ["gradle.properties"], BUILD | DIST),
    ("Gradle wrapper", ["gradle/wrapper/gradle-wrapper.properties", "gradlew", "gradlew.bat"], BUILD | DIST),
    ("Gradle wrapper JAR deleted", ["gradle/wrapper/gradle-wrapper.jar"], BUILD | DIST),
    ("qol.yml", [".github/workflows/qol.yml"], {"qol", "ci-triggers"}),
    ("paper.yml", [".github/workflows/paper.yml"], {"paper", "ci-triggers"}),
    ("trigger checker", [".github/scripts/check_workflow_triggers.py"], {"ci-triggers"}),
    ("multi-module commit", ["mods/optimizations/src/main/java/unified/optimizations/OptimizationsPaths.java", "plugins/paper/src/main/java/unified/server/paper/PaperCompanion.java",
                             "README.md"], {"optimizations", "paper", "dist"}),
    ("unrelated root files", [".gitignore", ".gitattributes"], set()),
]

SUPPORTED = re.compile(r"^!?[A-Za-z0-9_./*?-]+$")


def glob_to_regex(pattern):
    if not SUPPORTED.match(pattern):
        raise ValueError(f"unsupported path-filter syntax: {pattern!r}")
    out, i = [], 0
    while i < len(pattern):
        if pattern.startswith("**/", i):
            out.append("(?:.*/)?")
            i += 3
        elif pattern.startswith("**", i):
            out.append(".*")
            i += 2
        elif pattern[i] == "*":
            out.append("[^/]*")
            i += 1
        elif pattern[i] == "?":
            out.append("[^/]")
            i += 1
        else:
            out.append(re.escape(pattern[i]))
            i += 1
    return re.compile("".join(out) + r"\Z")


def included(patterns, path):
    result = False
    for pattern in patterns:
        negated = pattern.startswith("!")
        if glob_to_regex(pattern[1:] if negated else pattern).match(path):
            result = not negated
    return result


def parse_triggers(path):
    """Returns {event: [paths]} for push and pull_request, plus checks the expected layout."""
    lines = path.read_text(encoding="utf-8").splitlines()
    start = lines.index("on:")
    events, event, key = {}, None, None
    for line in lines[start + 1:]:
        if line and not line.startswith(" "):
            break
        if re.match(r"^  [a-z_]+:", line):
            event = line.strip().rstrip(":")
            events[event] = {}
        elif re.match(r"^    [a-z_]+:", line):
            key, _, value = line.strip().partition(":")
            events[event][key] = [] if not value.strip() else value.strip()
        elif re.match(r"^      - ", line):
            item = line.strip()[2:].strip()
            if not (item.startswith("'") and item.endswith("'")):
                raise ValueError(f"{path.name}: quote every path pattern: {item}")
            events[event][key].append(item[1:-1])
        elif line.strip():
            raise ValueError(f"{path.name}: unexpected line under on: {line!r}")
    errors = []
    if set(events) != {"push", "pull_request", "workflow_dispatch"}:
        errors.append(f"{path.name}: events are {sorted(events)}, expected push, pull_request, workflow_dispatch")
    push, pr = events.get("push", {}), events.get("pull_request", {})
    if push.get("branches") != "[main]":
        errors.append(f"{path.name}: push must be limited to branches: [main]")
    if push.get("paths") != pr.get("paths"):
        errors.append(f"{path.name}: push and pull_request paths differ")
    patterns = push.get("paths") or []
    if not patterns or patterns[0].startswith("!"):
        errors.append(f"{path.name}: paths must start with an inclusion pattern")
    for p in patterns:
        glob_to_regex(p.lstrip("!"))
    return patterns, errors


def triggered(filters, files):
    return {name for name, patterns in filters.items() if any(included(patterns, f) for f in files)}


# Self-tests of the matcher itself, from GitHub's filter pattern cheat sheet and its ordering rule.
SEMANTICS = [
    (["mods/qol/**", "!**/*.md"], "mods/qol/README.md", False),
    (["mods/qol/**", "!**/*.md"], "mods/qol/src/main/resources/a.json", True),
    (["!**/*.md", "mods/qol/**"], "mods/qol/README.md", True),  # a later inclusion wins over an earlier exclusion
    (["**/*.md"], "README.md", True),  # `**/` matches zero directories
    (["gradle/**"], "gradle/wrapper/gradle-wrapper.jar", True),
    (["mods/*"], "mods/qol/build.gradle.kts", False),  # `*` does not cross `/`
    (["gradlew"], "gradlew.bat", False),
]


def main():
    filters, failures = {}, []
    for patterns, path, expected in SEMANTICS:
        if included(patterns, path) != expected:
            failures.append(f"matcher: {patterns} on {path} should be {expected}")
    for wf in sorted(WORKFLOWS.glob("*.yml")):
        patterns, errors = parse_triggers(wf)
        filters[wf.stem] = patterns
        failures += errors
        if not included(patterns, f".github/workflows/{wf.name}"):
            failures.append(f"{wf.name}: does not watch its own file")
    if set(filters) != ALL:
        failures.append(f"workflows are {sorted(filters)}, the matrix expects {sorted(ALL)}")

    for description, files, expected in MATRIX:
        actual = triggered(filters, files)
        status = "ok  " if actual == expected else "FAIL"
        print(f"{status} {description}: {', '.join(sorted(actual)) or '(none)'}")
        if actual != expected:
            failures.append(f"{description}: expected {sorted(expected)}, got {sorted(actual)}")

    # Repository-wide checks on the real tracked files.
    tracked = subprocess.run(["git", "ls-files"], cwd=ROOT, check=True, capture_output=True,
                             text=True).stdout.splitlines()
    for f in tracked:
        runs = triggered(filters, [f])
        if f.endswith(".md") and runs:
            failures.append(f"Markdown file {f} triggers {sorted(runs)}")
        for root, owner in MODULE_OWNERS.items():
            if f.startswith(root) and not f.endswith(".md") and owner not in runs:
                failures.append(f"{f} does not trigger its module workflow {owner}")
    print(f"checked {len(tracked)} tracked files against {len(filters)} workflows")

    for failure in failures:
        print(f"error: {failure}", file=sys.stderr)
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
