# Development completion audit, 2026-12-29

A technical review of what REL1 still needs after every Minecraft version in its range got a build. It
**qualifies nothing**: a development target is not a support claim, and the consolidated PO regression has not
started. The PO accepted this audit and answered §4 the same day; the freeze in §3 is **[Approved 2026-12-29]**.

Evidence: [handoff](pre-rel1-handoff.md#desktop-session-of-2026-12-29),
[compatibility matrix](../discovery/mv0-compatibility.md), [release plan](release-plan.md#3-first-release-acceptance-criteria).

## 1. What exists

| Area | State |
| --- | --- |
| Minecraft 26.1 to 26.4.1 | Fabric, NeoForge and Forge clients build and start |
| Minecraft 1.21 to 1.21.11 | All 12 releases build for Fabric, NeoForge and Forge, except Forge on 1.21.2, which upstream never released |
| Features | Every feature of the [release scope](release-plan.md#2-first-release-scope) is implemented; Inventory Sort stays absent |
| Server companions | Fabric, NeoForge and Forge on the same versions as the client; Paper where a stable build and the needed API exist (26.3, 26.2, 26.1.2, 1.21.11, 1.21.10, 1.21.8, 1.21.7, 1.21.6, 1.21.4; since the decision in §4 also 1.21.3, 1.21.1 and 1.21, without one capability) |
| Shulker Access on Paper | Only 26.3 builds 273, 277 and 278 |
| Recipe viewers | Each official build with the needed API, by version and loader, with its verdict: [ledger](qualification-ledger.md#recipe-viewers) |
| Known product defects | One found and fixed on 2026-12-29 (Forge did not start with both products installed). None open in the scenarios that ran. That is not the same as none existing: see §2 |

## 2. What is missing before release qualification

| Gap | Criterion | Blocked by |
| --- | --- | --- |
| Client scenarios on NeoForge and Forge below 1.21.11 are partial | AC-2, AC-4 | Work: machine time, the driver works on every version |
| No 1.21.x target ran against a real dedicated server, except Paper 1.21.11 | AC-3, AC-12 | PO: EULA fixtures |
| Recipe viewers on NeoForge and Forge, and EMI | AC-5 | Adapters built on 2026-12-29; their scenarios are running ([ledger](qualification-ledger.md)) |
| Windows | AC-11 | Work: hosted or local runs |
| Full applicable matrix from one clean commit | AC-1, AC-2, AC-4 | A frozen commit |
| Rebuild with identical bytes: hosted runner and desktop agree on 26.3, 26.2, 26.1.2, 26.1.1, 26.1, 1.21.10, 1.21.9, 1.21.7, 1.21.5, 1.21.3, 1.21.2 and 1.21.1; two new checkouts on one machine agree on 26.4.1, 1.21.11, 1.21.8, 1.21.6, 1.21.4 and 1.21. 26.4 is missing, and the release candidate itself must be rebuilt | AC-8 | Work |
| Consolidated manual QA | AC-19 | PO, deferred by the PO |
| BL-LIC1, BL-LIC2 | AC-18 | PO |

## 3. Feature freeze for REL1 [Approved 2026-12-29]

From commit `2518c764`, until REL1 (the full text is in the [release plan](release-plan.md#2-first-release-scope)):

- **Accepted:** defect fixes, compatibility work for versions and loaders already in scope, RV4, Paper adapters, tests, packaging,
  documentation, translations and release infrastructure.
- **Not accepted without a new PO decision:** new features, new settings, new dependencies, protocol changes and
  configuration schema changes.
- **Unchanged:** Protocol V1, the benchmark suspension, the Paper build allowlist, Shulker Access's safety scope, and
  Inventory Sort's absence.

The PO revoked an earlier freeze on 2026-12-11; this one is new.

## 4. Decisions of the PO [Approved 2026-12-29]

The questions are kept as asked. Answers: (1) write the EMI adapter for both versions; EMI is not applicable elsewhere.
(2) Offer the Paper JAR without that provider, and advertise only what the server can answer. (3) Keep NeoForge 1.21.2,
labelled beta, naming the tested build 21.2.1-beta. (4) Freeze approved from `2518c764`.

1. EMI is mandatory "where applicable" and has official builds for 1.21.1 and 1.21 only. Write an adapter for those two
   versions, or record EMI as not applicable?
2. Paper 1.21.3 and earlier lack the public API for one Target Info provider. Offer a JAR without that provider, or no JAR?
3. NeoForge for 1.21.2 exists only as a beta. Advertise it with that label, or leave the combination out?
4. Approve the freeze in §3, and from which commit?

## 5. Questions that followed [Open]

- **Q-BETA:** seven other targets also use a NeoForge beta, because upstream had no stable build on 2026-12-29: 1.21.6
  (21.6.20-beta), 1.21.7 (21.7.25-beta), 1.21.9 (21.9.16-beta), 26.1 (26.1.0.19-beta), 26.1.1 (26.1.1.15-beta), 26.4
  (26.4.0.34-beta) and 26.4.1 (26.4.1.5-beta). The decision of 2026-12-29 names 1.21.2 only. Recommendation
  **[Proposed]**: the same beta label for each of them, until a stable NeoForge build exists.
- **Q-REI:** with REI on NeoForge 26.2, 26.3 and 26.4 the menu in which a player chooses Unified's search ends the game,
  a defect of REI, seen on 26.3 in the installed game too ([specification §18.4](../qol/specifications/unified-search-v1.md#184-rei-on-neoforge-one-plugin-object)).
  The Unified settings tell the player to open that menu. Recommendation **[Proposed]**: on those versions the settings say
  that REI's menu does not work yet, and the release notes list REI search on NeoForge there as unavailable, until REI
  publishes a corrected build.
