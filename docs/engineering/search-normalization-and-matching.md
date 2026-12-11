# Search: Unicode folding and typo tolerance (US0–US2)

**Problem.** Players type `elitros` for `Élitros` and `diamnod` for
`diamond`. Folding away accents is easy. Folding them without breaking
Japanese, Hindi or Thai, and tolerating typos without flooding short
queries with noise, is not.

## Evidence

| Item | Value |
| --- | --- |
| Kind | **Functional experiments** (outputs and match counts on real names); **theoretical analysis** (complexity). **No timing measured.** |
| Source commit | Experiments E1–E3 in [`spikes/unified-search-us0/`](../../spikes/unified-search-us0/README.md), recorded in `5d4a867` |
| Versions | Minecraft 26.3 language files; pt_BR history from official 1.8.9–1.20.1 files |
| Method | E1: the production fold compiled unchanged, compared with a candidate rule, on samples and on all 1,658 item names in 17 languages. E2: four fuzzy policies on 27 queries against those names (pt_BR plus English). E3: the official pt_BR files across versions |
| Sample | 1,658 names × 17 languages (E1); 27 queries (E2); 5 versions (E3) |
| Baseline | The production `SearchText.fold` (E1); strict substring matching (E2) |
| Original record | [US0 discovery §9–§13](../discovery/unified-search-item-discovery.md#9-unicode-normalization-experiment-e1); specification [unified-search-v1](../qol/specifications/unified-search-v1.md) |

## Unicode folding (E1, functional)

The old fold removed every combining mark after NFD decomposition. This
also removed marks that Japanese, Hindi and Thai need: `ダイヤモンド`
became `タイヤモント`, and `हीरा` became `हर`.

The adopted rule ([specification §5](../qol/specifications/unified-search-v1.md), approved 2026-12-10):
1. NFD.
2. Remove only the combining-diacritics blocks (U+0300–036F, U+1AB0–1AFF, U+1DC0–1DFF, U+20D0–20FF, U+FE20–FE2F).
3. Collapse whitespace.
4. NFC recomposition.
5. Lower-case with `Locale.ROOT`.

| Result | Old fold | New rule |
| --- | --- | --- |
| Hindi names that became equal after folding | 8 | 0 |
| Japanese, Thai | damaged | unchanged |
| Latin, Greek, Cyrillic folding | works | works |
| pt_BR names that became equal | 1 (`Maça` mace = `Maçã` apple) | 1, accepted; exact unfolded matches rank first |

**Limitations kept on purpose:**
- `ı` stays distinct from `i`.
- `ł`, `ß`, ligatures and full-width forms are not folded (no NFKC, so `²` stays distinct from `2`).
- `ς` is not mapped to `σ`.

No claim of universal language correctness is made. Displayed text is never
changed: folded keys are stored next to the originals.

## Typo tolerance (E2, functional)

| Policy | Outcome on the corpus |
| --- | --- |
| Levenshtein, conservative | Missed every transposition (`elyrta`, `diamnod`, `swrod`, `totme`) |
| OSA (adjacent transpositions), conservative | Found all of them; the adopted choice |
| OSA with prefix fuzzy | Added noise while typing (`elytr` → powered rail) |
| OSA, loose bounds | Flooded short queries (`cat` → 30, `maca` → 160 results) |

The adopted policy:
- Edit bound by length: no fuzzy for 3 letters or fewer, 1 edit for 4–7, 2 for 8 or more.
- Whole-token comparison only.
- Fuzzy matching runs only when strict matching finds nothing; otherwise `maca` would add 20 maps and `copper` would add hoppers.
- Fuzzy matches always rank below strict ones.

The thresholds come from these cases. They were not tuned for speed.

## Historical names (E3, functional)

`isqueiro` was the official pt_BR name of Flint and Steel in 1.8.9 and had
been replaced by 1.12.2. It is still the pt_PT name. Aliases therefore
carry a category, and historical ones carry a mandatory source (version and
file), checked by a validation test.

## Cost (Theoretical analysis, Unverified expectation)

- Index build: O(entries × fields × length), once per generation.
- Strict query: substring tests over prepared strings.
- Fuzzy fallback: banded dynamic programming with early exit.
- Nothing is built before the first search.

These are expectations from [US0 §13](../discovery/unified-search-item-discovery.md#13-performance-analysis-without-measurement).
**None has been measured** (campaigns suspended).
