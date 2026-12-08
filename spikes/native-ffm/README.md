# Native bridge spike (MDA0): Java 25 FFM ↔ C ABI ↔ Rust

A disposable, development-only experiment for the
[MDA0 discovery](../../docs/discovery/multiloader-rust-first.md#8-native-bridge-spike-results).
It is not part of `settings.gradle.kts`, any production JAR or `dist/`,
needs no Minecraft, Fabric or NeoForge, and adds no dependency. Since MDA1a
its own narrow workflow, `.github/workflows/spike-native-ffm.yml`, runs the
Rust tests on Linux and Windows (MSVC) and the Java tests on Linux when this
directory changes.

| Path | Content |
| --- | --- |
| `abi/unified_spike.h` | The C ABI contract, version 1: status codes, opaque context, small and batched operations, last error |
| `rust/` | The contract in Rust (`cdylib` + `rlib`, edition 2024, no dependencies, `panic = "unwind"` + `catch_unwind`), with unit tests |
| `c/unified_spike.c` | A C reference implementation of the same ABI, so the Java side can be validated without a Rust toolchain |
| `java/src/` | `NativeBridge` (FFM binding, ownership, thread confinement, failure policy), `JvmReference` (oracle and baseline), `SpikeTests`, `SpikeBenchmark` |
| `java/layer/LayerProbe.java` | Loads the bridge as an automatic named module in a child `ModuleLayer`, as NeoForge's FML 12 loads mods, to test native access |
| `run.sh` | Builds and runs everything under `build/` (ignored by Git) |

## Requirements

- JDK 25 (default `JAVA_HOME=/usr/lib/jvm/java-25-openjdk`; any JDK ≥ 22
  works, e.g. `JAVA_HOME=/usr/lib/jvm/java-27-temurin`).
- For `rust`: a Rust toolchain (`cargo`). On the development desktop it is
  installed per user since MDA1a (2026-12-08: rustup 1.29.3, stable
  `rustc 1.100.1`, host `x86_64-unknown-linux-gnu`, profile `minimal`, in
  `~/.rustup` and `~/.cargo`; no shell profile was changed, so prefix
  commands with `PATH="$HOME/.cargo/bin:$PATH"`). `rust/Cargo.lock` is
  committed (no dependencies; it pins nothing but the crate itself).
- For `c`: `clang` (or `CC=gcc`).

## Commands

```sh
spikes/native-ffm/run.sh test rust     # cargo test + Java FFM tests against the Rust library
spikes/native-ffm/run.sh test c        # the same Java tests against the C reference library
spikes/native-ffm/run.sh bench c       # benchmark, FORKS=5 JVM forks by default
spikes/native-ffm/run.sh layers c      # native access of a module in a child ModuleLayer
```

`test` runs three JVMs: with `--enable-native-access=ALL-UNNAMED` (all tests),
with `--illegal-native-access=deny` (the bridge must report `Unavailable`), and
without any flag (the JDK warning must appear and everything still works).

Results and conclusions are recorded in the discovery
([§8](../../docs/discovery/multiloader-rust-first.md#8-native-bridge-spike-results),
MDA1a Rust results in
[§19.9](../../docs/discovery/multiloader-rust-first.md#199-rust-ffm-results)), not here.
