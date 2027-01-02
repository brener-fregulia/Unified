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
| Known product defects | One found and fixed on 2026-12-29 (Forge did not start with both products installed). Another, found on 2026-12-30, was resolved on 2027-01-01: Shulker Access refused every storage on installed Fabric games of 1.21 to 1.21.11 ([BL-SA1](technical-backlog.md#a15-shulker-access-on-installed-fabric-games-before-261)); nothing was moved or lost. **One is open since 2027-01-01:** BL-SA3, Inventory Tabs can stay hidden until the container is opened again ([backlog](technical-backlog.md)); its correction waits for the PO |

## 2. What is missing before release qualification

| Gap | Criterion | Blocked by |
| --- | --- | --- |
| BL-SA3, a product defect in Inventory Tabs; BL-SA1 was resolved on 2027-01-01 | AC-19 | PO: approval of the correction ([backlog](technical-backlog.md)) |
| Client scenarios on NeoForge and Forge: 20 of 37 suites complete, 439 of 796 scenarios on 2026-12-30 ([what is left](pre-rel1-handoff.md#desktop-session-of-2026-12-30-qualification-continued)) | AC-2, AC-4 | Work: machine time, the driver works on every version |
| Real dedicated servers: Fabric and Paper have fixtures on every target and are being run since 2026-12-30 ([ledger](qualification-ledger.md)); NeoForge and Forge ran on 26.3 only | AC-3, AC-12 | Fabric and Paper: machine time. NeoForge and Forge: PO, EULA fixtures ([list and command](../../tests/acceptance/README.md)) |
| Recipe viewers: only REI on Fabric 26.1, 26.1.1 and 26.4 and JEI on Fabric 26.4 have no verdict; every other combination passed at least once ([ledger](qualification-ledger.md#recipe-viewers)) | AC-5 | Work: machine time |
| Windows: hosted machines have no usable OpenGL, so the graphical cases are BLOCKED there | AC-11 | PO: a Windows machine with a GPU |
| Full applicable matrix from one clean commit | AC-1, AC-2, AC-4 | A frozen commit |
| Rebuild with identical bytes: hosted runner and desktop agree on every target except 26.4, whose hosted job publishes no hashes and which two builds on the desktop show (26.3 at `acdf6b4e`, the others at `1ad6454f`). The release candidate itself must be rebuilt | AC-8 | Work |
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

## 5. Questions that followed [Approved 2026-12-30]

Both were asked on 2026-12-29 and answered by the PO on 2026-12-30.

- **Q-BETA.** Seven more targets use a NeoForge beta because upstream has no stable build for them (checked again on
  2026-12-30): 1.21.6 (21.6.20-beta), 1.21.7 (21.7.25-beta), 1.21.9 (21.9.16-beta), 26.1 (26.1.0.19-beta), 26.1.1
  (26.1.1.15-beta), 26.4 (26.4.0.34-beta) and 26.4.1 (26.4.1.5-beta). **Answer:** they stay under the policy of 1.21.2.
  Each is qualified on exactly that build, and the documentation and the JAR's own description call the compatibility
  beta. Unified as a whole is not a beta because of them. The NeoForge descriptor gets that sentence from the pinned
  version, so it goes away when a stable build is pinned.
- **Q-REI.** With REI 26.2.820, 26.3.825 or 26.4.827 on NeoForge, the menu in which a player chooses Unified's search ends
  the game, a defect of REI. **Answer:** Unified offers nothing there and says why, never sends the player into that menu,
  and leaves REI and its configuration alone. **Implemented** 2026-12-30, with the evidence for each combination in the
  [specification §18.4](../qol/specifications/unified-search-v1.md#184-rei-on-neoforge-one-plugin-object). A new REI build
  must be checked before it is pinned.

## 6. Qualification of one candidate [Approved 2026-12-31]

The [ledger](qualification-ledger.md) adds up passes from many commits. They show that each target can pass, not that one
candidate does. The PO approved this plan on 2026-12-31. **Nothing of it has started, and REL1 is not qualified.**

**Operating rules.** The approval includes the operational clarifications of the PO's previous brief. The PO confirmed on
2027-01-01 that they are exactly those of the brief of 2026-12-30. The ones that apply to this plan:

- Passes added up over several commits are not the qualification of a candidate.
- These are separate levels, and none stands in for another: server game tests, the start of a packaged server, negotiation
  over TCP, the checks of one server capability, and transactions with several players.
- Where the distributed file is what must be shown, the distributed file runs. A development launch does not replace it.
- A beta loader target is qualified on its exact pinned build and is called beta.
- Reports give absolute counts with their denominators.
- Only the PO accepts the EULA. The Paper build allowlist and every transaction check stay as they are.
- One Minecraft JVM by default on the desktop, more only when the governor admits them. The PO's use of the desktop comes first.
- The matrix does not start while a known product defect still needs a change in shared code. BL-SA1 was such
  a defect, resolved on 2027-01-01. **BL-SA3 is one**: its correction changes the client and waits for the PO ([backlog](technical-backlog.md)).

**Before the commit is frozen**

1. Every client scenario has passed at least once on every loader and target, and no failure is open.
2. The dedicated cases have passed at least once on every target with a fixture; the PO has created the NeoForge and Forge
   fixtures or has decided that those servers are not advertised.
3. The pinned builds were checked once more: REI (Q-REI), and NeoForge beta builds (Q-BETA).
4. Hosted CI is green on the commit.

**On the frozen commit**, from new checkouts, with no change to the product in between. A product fix starts a new
candidate; a fix of a test alone repeats that test on every target it covers, against the same JARs.

| Step | Cases |
| --- | --- |
| 1. Build every target twice, on the desktop and hosted; compare the bytes; `verifyDist` | 19 targets |
| 2. `runner.py --profile release --minecraft <version>` (Fabric, dedicated servers, network) | 19 targets |
| 3. Client scenarios on the installed games | NeoForge 22 on 19 targets (418, 1.21 from the development launch only), Forge 21 on 18 targets (378) |
| 4. Recipe viewers | Each combination the [ledger](qualification-ledger.md) lists |
| 5. Windows with a GPU, and the consolidated manual QA | PO |

**Time.** Step 3 had an average of 119 seconds for each scenario on 2026-12-30 (63 passes, median 65 seconds, waiting for
free processor time included). At that average its 796 scenarios take about 26 hours one after another on the desktop.
Steps 2 and 4 have no complete measurement yet.

**Still blocking publication whatever the result:** BL-LIC1, BL-LIC2 and the production signing key (PO).
