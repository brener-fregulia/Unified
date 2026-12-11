# Engineering knowledge base

Unified documents its engineering decisions, the techniques it uses, the
experiments it ran and what they measured, including the experiments that
did not succeed. These articles are short summaries: the evidence stays in
the original reports, which are linked and never copied or rewritten.
Historical results are kept as recorded.

Established by LA1 (2026-12-11). The RM1 website section "Engineering /
Bastidores Técnicos" presents selected articles in both locales
([release plan §7.1](../development/release-plan.md#71-engineering--bastidores-técnicos-section-approved-2026-12-11)).

## Articles

| Article | Subject | Main kind of evidence |
| --- | --- | --- |
| [Revision caching for the Shulker summary (SC8)](sc8-revision-caching.md) | Whether conditional answers pay off for a small payload; actual serialized byte counts | Serialization measurement, theoretical analysis |
| [From Kotlin to Java (R2.1–R2.4, B1)](kotlin-to-java-migration.md) | Migrating the client to Java, removing the Kotlin runtime, what startup measurements show and do not show | Measured performance, functional tests |
| [Search: Unicode folding and typo tolerance (US0–US2)](search-normalization-and-matching.md) | Diacritic folding that does not break non-Latin scripts, fuzzy-matching policy, aliases | Functional experiments, theoretical analysis |
| [Server companion network safeguards (SC3, SC3.1, SC4.1)](companion-network-safeguards.md) | Admission before decoding, budgets, flood behaviour, Paper adapter cost | Measured performance (simulated load), functional tests |
| [Target Info query discipline (SC8.1, TI-D2)](target-info-query-discipline.md) | When Target Info asks the server, zero-query rules, no phantom requests, refresh classes for future providers | Functional tests, theoretical analysis |
| [Cache invalidation on the client](cache-invalidation.md) | Snapshots, generations, TTLs and denial precedence across Shulker Preview, Target Info and the companion | Functional tests, design |
| [Packaging and distribution](packaging-and-distribution.md) | One client JAR, nested shared libraries, the `verifyDist` guard and its negative tests | Functional tests, artifact inspection |
| [Benchmark practice and what did not work](benchmark-practice.md) | Methodology, reference machines, interrupted and inconclusive campaigns, native code deferred | Measured performance, unverified expectations |

## Kinds of evidence

Every article labels each quantitative statement with one of these kinds.
They are not interchangeable: a serialization count is exact but says
nothing about time; a functional test proves behaviour, not speed.

| Kind | Meaning | Example |
| --- | --- | --- |
| **Measured performance** | A timing, memory, allocation or frame-rate value taken by a benchmark run, with its sample size and verdict | B1 startup comparisons |
| **Serialization measurement** | Exact byte counts from encoding real messages with the production codec; deterministic, no timing | SC8 frame sizes |
| **Functional test result** | A unit, game or runtime test that passed or failed; proves behaviour on the tested inputs only | The integrated-server host answers in singleplayer |
| **Theoretical analysis** | Arithmetic or complexity reasoning from measured or specified inputs | SC8 break-even, search complexity |
| **Unverified expectation** | A belief to be measured later; never presented as a result | Search index build cost |

## Reporting rules

For every quantitative claim, the article gives, where available: the
source commit; the Minecraft and Unified versions; the test method; the
hardware and environment; the sample size; the baseline and the
comparison; and the limitations. When an item is not available, the article
says so instead of guessing.

- No result is invented, and no performance improvement is extrapolated
  beyond what was measured. Verdicts keep the original report's wording
  (*confirmed*, *possible*, *inconclusive*, *not comparable*;
  [B1 §2](../benchmarks/b1-kotlin-free-comparison.md#2-artifacts-and-sample)).
- Historical results are never edited. A correction is a new, dated note
  that links to the original.
- Benchmark campaigns are suspended
  ([policy](../benchmarks/README.md#benchmark-policy-campaigns-suspended-approved-2026-12-10));
  LA1 ran no benchmark. Serialization counts and functional tests are not
  benchmarks.
- Raw data stays where it was recorded: `benchmarks/results/*.csv`
  (append-only), the reports in [docs/benchmarks/](../benchmarks/README.md),
  and the implementation records in the discovery and architecture documents.

## Shared context

Unless an article says otherwise: Minecraft 26.3, Fabric Loader 0.20.1,
Fabric API 0.166.2+26.3, Java 25, and the in-development versions
`26.3.0-alpha.1-SNAPSHOT` (client and both server companions) and
`0.1.0-SNAPSHOT` (protocol and server-common libraries). No version has been
released yet.
