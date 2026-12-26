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
    "client/": "client",
    "targets/mc26_3/client/": "client",
    "targets/mc26_4/client/": "client",
    "targets/mc26_3/server/": "server",
    "targets/mc26_4/server/": "server",
    "mods/server/": "server",
    "plugins/paper/": "paper",
    "libs/protocol/": "protocol",
    "libs/core/": "client",
    # UPD2: nested into the client and both server companions.
    "libs/updates/": "client",
    # UPD1: maintainer tool, tested beside the core library it uses; not in dist/.
    "libs/release/": "client",
    "server/common/": "server",
    # R4-S1: assembly-only project of the universal Unified Server JAR, built and verified by the dist workflow.
    "server/universal/": "dist",
    "server/neoforge/": "server",
    "server/forge/": "server",
}

# R1: one client workflow replaces the former qol, optimizations and settings workflows.
BUILD = {"client", "protocol", "server", "paper"}
# Development-only spikes with their own narrow workflows (MDA1a); never triggered by root build files.
SPIKES = {"spike-multiloader", "spike-native-ffm"}
# Packaging guard (R1a): collects and verifies dist/ when a module that ships in it, a shared build file or the guard
# changes.
DIST = {"dist"}
# B0 benchmark tooling: gate tests and result-history validation, no Minecraft.
BENCHMARKS = {"benchmarks"}
ALL = BUILD | SPIKES | DIST | BENCHMARKS | {"ci-triggers", "website"}

# (description, changed files, workflows expected to run). Paths are real repository paths.
MATRIX = [
    ("website source and lockfile", ["website/src/Page.svelte", "website/package-lock.json"], {"website"}),
    ("website documentation", ["website/README.md"], {"website"}),
    ("website catalog scope source", ["docs/development/release-plan.md"], {"website"}),
    ("website workflow", [".github/workflows/website.yml"], {"website", "ci-triggers"}),
    ("README.md only", ["README.md"], set()),
    ("AGENTS.md only", ["AGENTS.md"], set()),
    ("root roadmap and public changelog", ["ROADMAP.md", "CHANGELOG.md"], set()),
    ("docs Markdown only", ["docs/architecture/monorepo.md", "docs/qa/pending-manual-tests.md",
                            "docs/development/technical-backlog.md", "docs/benchmarks/unified-server-paper-sc4-1.md",
                            "docs/qol/specifications/target-info-v1.md", "docs/discovery/unified-server-companion.md"],
     set()),
    ("docs benchmark data (JSON under docs/)", ["docs/benchmarks/data/unified-server-paper-sc4-1-adapter.json"], set()),
    ("client README and history", ["client/README.md", "client/history/qol-CHANGELOG.md"], set()),
    ("every changelog", ["client/CHANGELOG.md", "client/history/optimizations-CHANGELOG.md",
                         "client/history/settings-CHANGELOG.md", "mods/server/CHANGELOG.md",
                         "plugins/paper/CHANGELOG.md"], set()),
    ("spike README", ["spikes/unified-settings-nesting/README.md"], set()),
    ("Unified Search US0 experiments (standalone, no Gradle)", ["spikes/unified-search-us0/FoldProbe.java",
                                                                "spikes/unified-search-us0/extract_names.py"], set()),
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
    ("NeoForge client adapter, in the universal client JAR",
     ["client/neoforge/src/main/java/unified/client/neoforge/UnifiedClientNeoForge.java"], {"client", "dist"}),
    ("universal spike build script", ["spikes/multiloader/universal/client/build.gradle.kts"], {"spike-multiloader"}),
    ("spike-native-ffm.yml", [".github/workflows/spike-native-ffm.yml"], {"spike-native-ffm", "ci-triggers"}),
    ("QoL source", ["client/common/src/main/java/unified/qol/QolUnifiedClient.java"], {"client", "dist"}),
    ("QoL source + docs + changelog", ["client/common/src/main/java/unified/qol/QolUnifiedClient.java",
                                       "docs/README.md", "client/CHANGELOG.md"], {"client", "dist"}),
    ("QoL source deleted (old path)", ["client/common/src/main/java/unified/qol/Removed.java"], {"client", "dist"}),
    ("client rename into docs (both paths)", ["client/fabric/src/main/resources/old.json", "docs/old.json"], {"client", "dist"}),
    ("rename between Markdown files", ["client/README.md", "docs/client/README.md"], set()),
    ("client fabric.mod.json", ["client/fabric/src/main/resources/fabric.mod.json"], {"client", "dist"}),
    ("QoL Mixin configuration", ["client/common/src/main/resources/qol_unified.mixins.json"], {"client", "dist"}),
    ("QoL translation", ["client/common/src/main/resources/assets/qol_unified/lang/pt_br.json"], {"client", "dist", "website"}),
    ("QoL texture", ["client/common/src/main/resources/assets/qol_unified/textures/gui/sprites/food_hud/saturation_1.png"],
     {"client", "dist"}),
    ("QoL unit test", ["client/fabric/src/test/java/unified/qol/core/CoreRuntimeTest.java"], {"client", "dist"}),
    ("QoL development fixture", ["client/fabric/src/devFixtures/java/unified/qol/dev/CoreGameTest.java"], {"client", "dist"}),
    ("port adapter tasks and 26.4 client patches", ["targets/adapters.gradle.kts",
     "targets/mc26_4/client/client-common-src-main-java.patch"], {"client"}),
    ("26.3 client adapter class", ["targets/mc26_3/client/java/unified/qol/core/era/EraGui.java"], {"client", "dist"}),
    ("26.3 server adapter class", ["targets/mc26_3/server/java/unified/server/EraPermissions.java"], {"server", "dist"}),
    ("26.1 client adapter class", ["targets/mc26_1/client/java/unified/qol/core/era/EraTabs.java"], {"client"}),
    ("1.21.11 name table", ["targets/mc1_21_11/names.txt", "targets/legacy.gradle.kts"], {"client"}),
    ("1.21.11 Forge server adapter", ["targets/mc1_21_11/server/forge-java/unified/server/forge/EraMods.java"], {"server"}),
    ("26.2 companion core adapter, nested in both products",
     ["targets/mc26_2/server/common-java/unified/server/common/era/ContainerSlots.java"], {"client", "server"}),
    ("26.4 companion core adapter", ["targets/mc26_4/server/common-java/unified/server/common/era/EraCommands.java"], {"client", "server"}),
    ("client version", ["client/gradle.properties"], {"client", "dist"}),
    ("client Fabric build script", ["client/fabric/build.gradle.kts"], {"client", "dist"}),
    ("Optimizations source", ["client/common/src/main/java/unified/optimizations/OptimizationsPaths.java"], {"client", "dist"}),
    ("Optimizations game test", ["client/fabric/src/gametest/java/unified/optimizations/gametest/OptimizationsGameTest.java"],
     {"client", "dist"}),
    ("Settings source (common)", ["client/common/src/main/java/unified/settings/ui/SettingsEntry.java"], {"client", "dist"}),
    ("client bootstrap (common)", ["client/common/src/main/java/unified/client/ClientBootstrap.java"], {"client", "dist"}),
    ("client common build script", ["client/common/build.gradle.kts"], {"client", "dist"}),
    ("Fabric adapter", ["client/fabric/src/main/java/unified/client/fabric/UnifiedClientFabric.java"], {"client", "dist"}),
    ("NeoForge client build script and metadata", ["client/neoforge/build.gradle.kts",
     "client/neoforge/src/main/resources/META-INF/neoforge.mods.toml"], {"client", "dist"}),
    ("NeoForge client game tests", ["tests/neoforge-gametest/build.gradle.kts"], {"client"}),
    ("universal client assembly", ["client/universal/build.gradle.kts"], {"client", "dist"}),
    ("Settings NeoForge runtime tests",
     ["tests/settings-neoforge-runtime/src/main/java/unified/settings/neoforgetest/SettingsNeoForgeRuntimeTest.java"],
     {"client"}),
    ("packaged-install Settings script (local only)", ["tests/packaged/settings.sh"], set()),
    ("packaged launcher and its gate tests", ["tests/packaged/mclaunch.py", "tests/packaged/test_gate.py"],
     {"benchmarks"}),
    ("benchmark harness", ["benchmarks/bench.py"], {"benchmarks"}),
    ("benchmark results (CSV) and profiles (JSON)", ["benchmarks/results/runs.csv",
     "benchmarks/profiles/mobile-reference.json"], {"benchmarks"}),
    ("benchmark README", ["benchmarks/README.md"], set()),
    ("benchmarks.yml", [".github/workflows/benchmarks.yml"], {"benchmarks", "ci-triggers"}),
    ("Unified Core source (MV1; its version rules are also in the update library, UPD2)",
     ["libs/core/src/main/java/unified/core/version/UnifiedVersion.java"], {"client", "dist", "server", "paper"}),
    ("Update check (UPD2)", ["libs/updates/src/main/java/unified/update/UpdateChecker.java"],
     {"client", "dist", "server", "paper"}),
    ("Trusted release keys (UPD1, UPD2)", ["libs/release/keys/trusted-keys.txt"], {"client", "dist"}),
    ("Release metadata tool (UPD1, never distributed)",
     ["libs/release/src/main/java/unified/release/ReleaseTool.java"], {"client"}),
    ("Protocol source", ["libs/protocol/src/main/java/unified/protocol/Capabilities.java"],
     {"protocol", "client", "server", "paper", "dist"}),
    ("Protocol test vectors (.txt resource)", ["libs/protocol/src/test/resources/unified/protocol/vectors-v1.txt"],
     {"protocol", "client", "server", "paper", "dist"}),
    ("Fabric Server source", ["mods/server/src/main/java/unified/server/UnifiedServerFabric.java"], {"server", "dist"}),
    # SA4: the Paper plugin bundles server/common's Shulker engine, so paper.yml builds on its changes too.
    ("Server common source (SC8)", ["server/common/src/main/java/unified/server/common/CompanionServer.java"],
     {"server", "client", "dist", "paper"}),
    ("Paper source", ["plugins/paper/src/main/java/unified/server/paper/PaperCompanion.java"], {"paper", "dist"}),
    # SA4: the Paper Shulker Access adapter is built and tested by paper.yml and bundled into dist/.
    ("Paper Shulker Access adapter (SA4)", ["plugins/paper-shulker/src/main/java/unified/server/paper/shulker/PaperMenus.java"],
     {"paper", "dist"}),
    ("NeoForge server adapter, in the universal server JAR",
     ["server/neoforge/src/main/java/unified/server/neoforge/UnifiedServerNeoForge.java"], {"server", "dist"}),
    ("Forge server adapter",
     ["server/forge/src/main/java/unified/server/forge/UnifiedServerForge.java"], {"server", "dist"}),
    ("Universal server assembly (R4-S1)", ["server/universal/build.gradle.kts",
                                           "server/universal/src/main/resources/paper-plugin.yml"], {"dist"}),
    ("Paper paper-plugin.yml", ["plugins/paper/src/main/resources/paper-plugin.yml"], {"paper", "dist"}),
    ("Acceptance runner and manifest", ["tests/acceptance/runner.py", "tests/acceptance/cases.json"], {"client"}),
    # BL-SC9: the governor admits server.yml's game launches, so a change to it must run them.
    ("AT4 resource governor", ["tests/packaged/governor.py"], {"client", "server"}),
    ("AT4 resource governor tests", ["tests/packaged/test_governor.py"], {"client"}),
    ("AT4 test-only background-window mod", ["tests/background-window/build.gradle.kts"], {"client"}),
    ("AT4.1 test-only launch-capture agent", ["tests/launch-capture/build.gradle.kts",
                                              "tests/launch-capture/src/main/java/unified/test/capture/LaunchCapture.java"],
     {"client"}),
    ("AT4 runner support and optimization-mod manifest", ["tests/acceptance/at4.py",
                                                          "tests/acceptance/optimization-mods.json"], {"client"}),
    ("Acceptance documentation", ["tests/acceptance/README.md"], set()),
    ("Settings runtime tests", ["tests/settings-runtime/src/main/java/unified/settings/runtimetest/SettingsRuntimeGameTest.java"],
     {"client"}),
    ("Server runtime tests", ["tests/server-runtime/src/main/java/unified/server/runtimetest/PaperScenario.java"],
     {"server", "paper", "client"}),
    ("Server runtime tests build script", ["tests/server-runtime/build.gradle.kts"], {"server", "paper", "client"}),
    ("server-only change does not build the client", ["mods/server/src/main/java/unified/server/UnifiedServerFabric.java"],
     {"server", "dist"}),
    ("root build.gradle.kts", ["build.gradle.kts"], BUILD | DIST),
    ("settings.gradle.kts", ["settings.gradle.kts"], BUILD | DIST),
    ("root gradle.properties (also read by the multi-loader spike)", ["gradle.properties"],
     BUILD | DIST | {"spike-multiloader"}),
    ("Gradle wrapper", ["gradle/wrapper/gradle-wrapper.properties", "gradlew", "gradlew.bat"], BUILD | DIST),
    ("Gradle wrapper JAR deleted", ["gradle/wrapper/gradle-wrapper.jar"], BUILD | DIST),
    ("client.yml", [".github/workflows/client.yml"], {"client", "ci-triggers"}),
    ("paper.yml", [".github/workflows/paper.yml"], {"paper", "ci-triggers"}),
    ("trigger checker", [".github/scripts/check_workflow_triggers.py"], {"ci-triggers"}),
    ("multi-module commit", ["client/common/src/main/java/unified/optimizations/OptimizationsPaths.java",
                             "plugins/paper/src/main/java/unified/server/paper/PaperCompanion.java", "README.md"],
     {"client", "paper", "dist"}),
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


# Local-first validation [PO direction 2026-12-12]: pushes run the Quick profile (compilation, unit tests, static
# checks, packaging). A job that launches graphical or runtime acceptance (a virtual display, the acceptance runner
# beyond its unit tests, a client game test) runs only on workflow_dispatch. Headless server GameTests
# (runGameTestServer) need no display or EULA fixture and stay on push.
ACCEPTANCE_MARKERS = ("xvfb-run", "tests/acceptance/runner.py", "runGameTestClient", "runGameTestCompanion",
                      "runGameTestPaper", "runGameTestLan", "runClientGameTest")
DISPATCH_ONLY = "    if: github.event_name == 'workflow_dispatch'"


def acceptance_gating(path):
    """Errors for jobs that launch acceptance scenarios without being limited to workflow_dispatch."""
    lines = path.read_text(encoding="utf-8").splitlines()
    if "jobs:" not in lines:
        return [f"{path.name}: no jobs: section"]
    jobs, name = {}, None
    for line in lines[lines.index("jobs:") + 1:]:
        if re.match(r"^  [A-Za-z0-9_-]+:\s*$", line):
            name = line.strip().rstrip(":")
            jobs[name] = []
        elif name and (line.startswith("    ") or not line.strip()):
            jobs[name].append(line)
        elif line.strip():
            name = None
    errors = []
    for job, body in jobs.items():
        launches = any(marker in line for line in body for marker in ACCEPTANCE_MARKERS)
        if launches and DISPATCH_ONLY not in body:
            errors.append(f"{path.name}: job {job} runs acceptance scenarios but is not limited to workflow_dispatch")
    return errors


def triggered(filters, files):
    return {name for name, patterns in filters.items() if any(included(patterns, f) for f in files)}


# Self-tests of the matcher itself, from GitHub's filter pattern cheat sheet and its ordering rule.
SEMANTICS = [
    (["client/**", "!**/*.md"], "client/README.md", False),
    (["client/**", "!**/*.md"], "client/fabric/src/main/resources/a.json", True),
    (["!**/*.md", "client/**"], "client/README.md", True),  # a later inclusion wins over an earlier exclusion
    (["**/*.md"], "README.md", True),  # `**/` matches zero directories
    (["gradle/**"], "gradle/wrapper/gradle-wrapper.jar", True),
    (["mods/*"], "mods/server/build.gradle.kts", False),  # `*` does not cross `/`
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
        failures += acceptance_gating(wf)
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
        website_input = f.startswith("website/") or f == "docs/development/release-plan.md"
        if f.endswith(".md") and runs - ({"website"} if website_input else set()):
            failures.append(f"Markdown file {f} triggers {sorted(runs)}")
        if f.startswith("website/") and runs != {"website"}:
            failures.append(f"Website file {f} should trigger only website, got {sorted(runs)}")
        for root, owner in MODULE_OWNERS.items():
            if f.startswith(root) and not f.endswith(".md") and owner not in runs:
                failures.append(f"{f} does not trigger its module workflow {owner}")
    print(f"checked {len(tracked)} tracked files against {len(filters)} workflows")

    for failure in failures:
        print(f"error: {failure}", file=sys.stderr)
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
