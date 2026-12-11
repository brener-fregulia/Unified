# Packaging and distribution

**Decisions.**
- One client JAR (`unified_client`, since R1) replaces three mods.
- Server companions ship separately (`dist/server/`).
- Shared libraries are **nested**, never flattened: the protocol since SC1, and the vanilla-only companion core `unified_server_common` since SC8. When the client and Unified Server Fabric are installed together, Fabric Loader keeps one copy.
- An explicit, executable contract checks every distributed JAR.

## Evidence

| Item | Value |
| --- | --- |
| Kind | **Functional test results** (packaging guard, negative tests, runtime tests) and **artifact inspection**; no performance measurement |
| Source commits | Guard R1a (`gradle/verification/ArchiveVerifier.java`, contracts in the root `build.gradle.kts`); latest contract change SC8 `9a127f4` |
| Versions | Unified `26.3.0-alpha.1-SNAPSHOT`; Fabric Loader 0.20.1 |
| Method | `./gradlew collectJars` runs `verifyDist` on `dist/`; `verifyDistNegative` copies `dist/`, breaks one rule per scenario and requires a rejection; `tests/server-runtime` loads the production JARs in a real client |
| Original records | [Packaging guard](../development/packaging-guard.md), [universal JAR feasibility (R0.1)](../discovery/universal-jar-feasibility.md), [architecture §14.1](../architecture/unified-server-companion.md#141-architecture-one-shared-core-two-hosts) |

## What the guard proves (Functional)

- **Provenance.** Every JAR contains exactly what its production source
  sets produce: no test, game-test, fixture or benchmark class.
- **Structure.** Descriptors, entry points and Mixin configurations are
  consistent; the expected nested JARs, and only those, are present.
- **Runtime boundaries.** No Kotlin runtime reference (since R2.3–R2.4),
  and no client classes in server JARs.
- **Negative tests.** Each scenario breaks one rule and must be rejected.
  The `dist` scenarios grew from 20 (R1a) to 29 (R1) and 36 (FR1.1)
  ([totals](../development/packaging-guard.md)).
- **Runtime check.** With the client and Unified Server Fabric installed
  together, the runtime test counts **one** protocol copy and, since SC8,
  **one** `unified_server_common` copy.

## Artifact facts (artifact inspection)

| Artifact | Size | Note |
| --- | --- | --- |
| Client R2.2 / R2.3 / R2.4 | 880,926 / 834,704 / 834,677 B | Kotlin removed in R2.3; byte-identical rebuilds ([B1 §2](../benchmarks/b1-kotlin-free-comparison.md#2-artifacts-and-sample)) |
| Nested `unified-server-common` (SC8 build) | 9,915 B | Byte-identical (same CRC) inside the client and Unified Server Fabric |
| Nested `unified-protocol` (SC8 build) | 128,697 B | Byte-identical in both |

The nested sizes were read on 2026-12-11 from the SC8 `dist/` artifacts
(client SHA-256 `480fa67b…`, built from `55bdc8e`).

## Decisions and what they cost

- **Nested, not flattened.** Flattening a library into two mods would put
  two copies of the same classes on one class path. Nesting relies on
  Fabric Loader's de-duplication, which is why `server/common` declares its
  own mod id instead of a generated one.
- **SC8 removed a Mixin.** The trial spawner's cooldown is now read through
  a public record copy, so the server companion has no Mixin configuration
  left. The guard now forbids one from reappearing.
- **Paper bundles the protocol unpacked** and never the Minecraft-based
  core: Paper does not read nested JARs.
- **Not done:** universal client-plus-server JARs. R0.1 studied them and
  their direction is recorded in its discovery; R4 decides the layout.

## Limitations

- The guard proves archive structure, not that Mixins apply at run time.
  That is covered by game tests.
- No real-network or Paper-server runtime validation yet (EULA blocked;
  see [safeguards](companion-network-safeguards.md)).
