# Universal JAR spike (R0.1)

Development-only experiment for the
[R0.1 universal-JAR discovery](../../../docs/discovery/universal-jar-feasibility.md):
can **one physical JAR** be the Unified client on Fabric and NeoForge, and
one other JAR the server companion on Fabric, NeoForge and Paper? Java only
(no Kotlin), mod ids `unified_uspike` (client) and `unified_userver`
(server), never product ids, never in `dist/`, never in the PO's own
instances or server. It never opens a world on the client. Since R4-S0 the server JAR runs on
dedicated servers only through the acceptance runner
(`python3 tests/acceptance/runner.py --suite r4-s0`, driver `dedicated.py`),
inside the PO's EULA fixtures; the Minecraft EULA is never accepted
automatically.

| Project | Compiled against | Purpose |
| --- | --- | --- |
| `shared` | JDK only | Plain library nested once in each JAR (`META-INF/jars/`), standing in for `libs/protocol`: report file, Mixin verifier (Java port of MDA1b), a one-copy probe |
| `client-common` | Loom, client-only vanilla 26.3 | Shared client code (`UniversalClient`), the `ClientPlatform` seam, two harmless shared Mixins and the config plugin |
| `client-fabric` | Fabric Loader + Fabric API | `ClientModInitializer` adapter and one Fabric-only Mixin |
| `client-neoforge` | NeoForge (ModDevGradle) | `@Mod(dist = CLIENT)` adapter and one NeoForge-only Mixin |
| `client` | (assembly only) | `universalJar`: the one client JAR with both descriptors; `fabricOnlyJar` / `neoforgeOnlyJar`: the same content split per loader, for comparison only |
| `server-common` | Loom, server-only vanilla 26.3 | Platform-neutral `ServerCore` (no Minecraft class) and one harmless server Mixin (`MinecraftServer#stopServer`) |
| `server-fabric` | Fabric Loader + Fabric API | `ModInitializer` + server lifecycle events |
| `server-neoforge` | NeoForge | `@Mod` (both dists) + server lifecycle events |
| `server-paper` | `paper-api` only | `JavaPlugin` + `PluginLoader` that extracts the nested shared JAR onto the plugin class path |
| `server` | (assembly only) | `universalJar`: the one server JAR with `fabric.mod.json`, `META-INF/neoforge.mods.toml` and `paper-plugin.yml` |

The assemblies take only the classes of each adapter, fail on any duplicate
entry and are reproducible (fixed timestamps and order): building twice
gives the same SHA-256.

## Commands

From the repository root:

```bash
./gradlew -p spikes/multiloader :universal:client:universalJar :universal:server:universalJar
spikes/multiloader/universal/check-archives.sh   # packaging guard + negative tests, size, SHA-256
```

Since R1a the archive checks are the repository
[packaging guard](../../../docs/development/packaging-guard.md): the
`verifyUniversalJar` task of `client` and `server` passes each JAR's
universal contract (descriptors, entry points, loader-only Mixin
configurations, one nested library, no server code in the client, no
client code or client Mixins in the server, provenance from the parts'
main outputs) to `gradle/verification/ArchiveVerifier.java`, and
`verifyUniversalJarNegative` checks that broken copies are rejected.

Game runs reuse the packaged installs of `../packaged/run.sh` (run
`../packaged/run.sh install fabric|neoforge` once):

```bash
spikes/multiloader/universal/run.sh start fabric           # universal client JAR + Fabric API
spikes/multiloader/universal/run.sh start neoforge         # the same JAR, nothing else
spikes/multiloader/universal/run.sh start fabric both      # client + server JARs (integrated-client coexistence)
spikes/multiloader/universal/run.sh start fabric no-fabric-api   # must stop at Fabric's dependency check
spikes/multiloader/universal/run.sh start neoforge client single # per-loader comparison JAR
```

`run.sh` copies each JAR unchanged, prints its SHA-256 before the copy and
re-checks it inside `mods/` before the launch. The client closes itself 60
ticks after the title screen and the reports
(`packaged/run/<loader>/unified_uspike-report.txt`,
`unified_userver-report.txt`) record the loader, adapter, class loader and
module of every part, the Mixin verdict, and the shared-library identity.

## Dedicated servers (not run)

No `eula.txt` exists in any spike directory, so no dedicated server was
started. Reproduction steps are in the discovery (§10); they need the PO to
accept the EULA in a fresh, spike-only directory.
