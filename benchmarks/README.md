# Benchmarks (client)

Reproducible client performance measurements, development only. Method, metrics, FPS policy and result format:
[docs/benchmarks/methodology.md](../docs/benchmarks/methodology.md). First baseline:
[docs/benchmarks/b0-mobile-reference-baseline.md](../docs/benchmarks/b0-mobile-reference-baseline.md).

```sh
./gradlew collectJars                                   # the Unified JAR under test (dist/)
python3 -I benchmarks/bench.py fingerprint              # record the environment (read-only)
python3 -I benchmarks/bench.py install                  # B0-B6 official installs in benchmarks/local/instances/
python3 -I benchmarks/bench.py fixture                  # world template (runs :client:fabric:runGameTestBenchfixture)
python3 -I benchmarks/bench.py run --scenarios B0,B3,B4,B5,B6 --cold --repeat 3 --fps unlimited   # startup + rendering
python3 -I benchmarks/bench.py run --scenarios B3,B5 --repeat 3 --fps 30                         # fixed frame target
python3 -I benchmarks/bench.py features --repeat 3      # feature operation probes (development game tests)
python3 -I benchmarks/bench.py compare --where campaign=<c> --where cache_state=warm --a scenario=B3 --b scenario=B5
python3 -I benchmarks/bench.py validate                 # CSV schema, references, append-only history
```

`--machine <profile>` selects the reference machine (default `mobile-reference`, `profiles/`). `--fps` is the explicit
benchmark FPS override (10..260 or `unlimited`); ordinary tests stay at 30 FPS.

| Path | Content | Committed |
| --- | --- | --- |
| `bench.py` | Harness (standard library only) | yes |
| `scenarios.json` | B0–B6: artifacts, mods, Unified configuration | yes |
| `workloads/` | `world-v1` data pack, log4j and JFR settings | yes |
| `profiles/`, `environments/` | Machine profiles and environment fingerprints (JSON) | yes |
| `results/runs.csv`, `measurements.csv`, `corrections.csv` | Append-only history | yes |
| `local/` | Instances, fixture template, raw logs, JFR, per-frame MangoHud logs | never |
