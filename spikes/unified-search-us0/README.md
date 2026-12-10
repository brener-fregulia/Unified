# Spike: Unified Search US0 experiments

Disposable, isolated experiments for the
[US0 discovery](../../docs/discovery/unified-search-item-discovery.md)
(2026-12-10). Not part of the Gradle build, not shipped, not run by CI.
**Correctness only: no timing is measured or printed** (benchmark
campaigns are suspended, see the
[benchmark policy](../../docs/benchmarks/README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10)).

Inputs are read from the local Loom cache (Minecraft 26.3 assets) and, for
E3, from Mojang's public asset servers. Generated data goes to `build/`
(git-ignored) and is never committed: it contains Mojang translations.

| Experiment | Question | Files |
| --- | --- | --- |
| E1 | What does Search Core's fold do to real item names in 17 languages, and does a narrower mark rule keep meaningful distinctions? | `extract_names.py`, `FoldProbe.java` |
| E2 | Which bounded edit-distance policy finds intended items for realistic typos without flooding results? | `FuzzyProbe.java` (uses E1's data and candidate fold) |
| E3 | Were `isqueiro` / `pederneira` official pt_BR names, and when? | `historical_names.py` |

## Running

Requires JDK 25 and Python 3; nothing is installed.

```sh
cd spikes/unified-search-us0
python3 -I extract_names.py                       # build/names.tsv from the Loom cache
JSPECIFY=$(ls ~/.gradle/caches/modules-2/files-2.1/org.jspecify/jspecify/1.0.0/*/jspecify-1.0.0.jar)
javac -d build/classes -cp "$JSPECIFY" ../../client/fabric/src/main/java/unified/qol/search/SearchText.java FoldProbe.java FuzzyProbe.java
java -cp build/classes FoldProbe                  # E1 (production SearchText compiled unchanged)
java -cp build/classes FuzzyProbe                 # E2 (pt_br active; pass a TSV path and language to change)
python3 -I historical_names.py                    # E3 (downloads official pt_BR files)
```

## Results (2026-12-10, JDK 25.0.5.1, assets index 26.3-34)

E1 — items 1,658; distinct names becoming equal after folding:

| Language | Production fold | Candidate fold |
| --- | --- | --- |
| pt_br, pt_pt | 1 (`Maça` = `Maçã`) | 1 |
| hi_in | 8 (e.g. `काँच` glass = `कैंची` shears) | 0 |
| en_us, es_es, de_de, fr_fr, ru_ru, el_gr, tr_tr, ja_jp, zh_cn, ko_kr, ar_sa, he_il, th_th, vi_vn | 0 | 0 |

Production fold samples: `ダイヤモンド` → `タイヤモント`, `हीरा` → `हर`, Thai
vowels removed; the query `タイヤ` matches 16 item names under production
folding and 0 under the candidate.

E2 — see the discovery §11 table. OSA with bounds 0/1/2 and fuzzy only as a
fallback finds every intended typo case; Levenshtein misses transpositions;
prefix-fuzzy and looser bounds add noise.

E3 — pt_BR `item.flintAndSteel.name` = `Isqueiro` in 1.8.9; `Pederneira`
in 1.12.2, 1.13.2, 1.16.5, 1.20.1 (and 26.3). Elytra = `Élitros` since it
exists.
