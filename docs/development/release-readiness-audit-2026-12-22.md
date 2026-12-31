# Website and release readiness audit · 2026-12-22

> **Closed 2026-12-23 (PO):** Q-RR1 Inventory Sort deferred; Q-RR2 and Q-RR3
> Inventory Tabs and Shulker Access are REL1 candidates; Q-RR4 Minecraft
> 26.4.1 included, subject to qualification; Q-RR5 the website content was
> corrected (W1, W3, W4, W5 and the pt-BR names). The text below is the audit
> as it was.

**Status: record only.** Requested by the PO brief "Pre-release Technical
Preparation". This audit changes no scope, no design and no website content.
Every "Suggested step" is **[Proposed]**; the
[decisions](#decisions-for-the-po) are the PO's. Audited at `66dd815` plus
the documentation of the same preparation work.

Method: website sources, a fresh production build (`npm ci`, `check`,
`build`, `test`: 3 of 3 tests pass; run on Node 26.15.0, while the project
asks for Node 24), the live site, page captures at 1440, 768 and 500 px
wide, the game's translation files, `verifyDist` contracts, the
[release plan](release-plan.md), the [roadmap](../../ROADMAP.md), the
README and the [QA backlog](../qa/pending-manual-tests.md).

- [Summary](#summary)
- [Contradictions in the release scope](#contradictions-in-the-release-scope)
- [Website](#website)
- [Stale records](#stale-records)
- [Work still required for REL1](#work-still-required-for-rel1)
- [Decisions for the PO](#decisions-for-the-po)

## Summary

The website builds, its links resolve, both languages have every page, and
its layout reflows correctly at the captured widths. Its **content** is
behind the product: Minecraft 26.4, the universal server JAR and Shulker
Access are missing, while Inventory Sort, which no build contains, has a
page. Four records disagree about what REL1 contains. **REL1 is not close to
a candidate**: licensing, three mandatory features, recipe viewers, two
loaders, the 1.21.x ports, R3 and the consolidated QA are all open.

## Contradictions in the release scope

| # | Contradiction | Evidence | Effect |
| --- | --- | --- | --- |
| C1 | **Inventory Sort is mandatory for REL1 and suspended.** It is in the REL1 table, the approved roadmap scope and AC-20. It failed PO acceptance, its redesign is suspended, and it is excluded from every distributed client since SA3.3 | [Release plan §2, AC-20](release-plan.md#2-first-release-scope); roadmap row IS1; `verifyDist` rejects its classes and translations | REL1 cannot pass its own criteria until the redesign is done or the scope changes |
| C2 | **Inventory Tabs is excluded from REL1 and named a REL1 candidate.** Exclusion: release plan §2 and §4.1, AC-6, AGENTS.md, README. Candidate: the roadmap's SA3.2 and SA3.3 entries ("REL1 candidate after full SA validation") | [§4.1](release-plan.md#41-inventory-tabs-becomes-development-only-approved-2026-12-10-superseded-2026-12-23); [roadmap](../../ROADMAP.md) | R3 would remove a feature the PO may want to ship; AC-6 would then have to change |
| C3 | **Shulker Access has no release classification.** It is implemented for singleplayer, Fabric and Paper, but is absent from the REL1 table, the exclusions and the website | Release plan §2; [specification](../qol/specifications/shulker-access-v1.md) | Its page, its QA weight and its fate without Inventory Tabs (its main interface) are undefined |
| C4 | **"Development-only" is not true yet.** Records say Inventory Tabs is Development-only, but R3 is not implemented: the feature is in the client JAR behind the experimental switch | `verifyDist` forbids only `inventorysort`; README's experimental section states it correctly | Readers may believe AC-6 already holds |

## Website

### Content

| # | Area | Finding | Suggested step |
| --- | --- | --- | --- |
| W1 | Supported versions | Downloads (both languages) says "Minecraft Java Edition 26.3 with Fabric" and that universal JARs "await R4 validation". Fabric 26.4 is implemented (MV2.1, 2026-12-12) and the universal **server** JAR exists (R4-S1, 2026-12-14) | Correct the two target sentences in the next website change |
| W2 | Supported versions | No table of game versions, loaders and Paper builds; the lifecycle labels (Current, Supported, Legacy, EOL) are not shown, as their own brief requires | Design it with the release data of UPD1, after the scope decisions |
| W3 | Missing pages | Shulker Access and Inventory Tabs have no page (HTTP 404), consistently with C2 and C3; the game shows no link for a feature without a page, so no in-game link is broken | Follows C2 and C3 |
| W4 | Page without a feature | Inventory Sort has a page that tells players how to use it "on Fabric 26.3 and 26.4". No distributed client contains it. The page exists because the website test requires one page per REL1 table row | Follows C1; until then its text is misleading |
| W5 | Internal status in player text | Unified Search's page ends with "Manual QA is pending and JEI integration is blocked" | Remove from the public text once Q-USR13 is decided |
| W6 | Future features | Light Overlay and Container Access have no page: correct today, required for REL1 (AC-15) | With each feature |
| W7 | Installation | One paragraph: no versions, no required Fabric API or loader version, no link to Fabric, no Windows, Linux or launcher steps, nothing on upgrading from the three old mods, no uninstall note, and only one sentence for the server companions. The README has more | Write the installation guide for REL1 in both languages |
| W8 | Companion | The text names three abilities. The configuration keys, permissions, Paper build qualification and rollback are only in repository documents | Same guide |
| W9 | Specification links | Feature pages link to long English specifications, for Portuguese readers too | Keep for contributors; do not rely on them as player documentation |

### Downloads and changelog

- The Downloads page states there are no official downloads and links no
  file, as the build test enforces. There is no download component yet:
  `releases` holds product, version, date, commit and notes, but **no file,
  size, SHA-256, Minecraft version or loader**. The [UPD1 manifest](release-metadata.md)
  has all of them and should be the single source.
- `releases` separates `server-fabric` and `server-paper`; since R4-S1 the
  main file is one universal `unified-server` JAR, and UPD1 uses that product
  name.
- The version comparison and history templates are untested with real data:
  the only test covers the empty state.
- The public [changelog](../../CHANGELOG.md) is empty by policy, and correct.

### Language

Both languages have the same routes, pages and message keys, and the game's
two translation files have no missing key. Differences are in names. The
Portuguese website does not always use the name the player sees in the game:

| Feature | Website (pt-BR) | Game (pt_br) |
| --- | --- | --- |
| `food_hud` | HUD de Alimentação | HUD de Comida |
| `enhanced_statistics` | Estatísticas Aprimoradas | Estatísticas Avançadas |
| `enhanced_item_tooltip` | Descrição Aprimorada de Itens | Informações Avançadas de Itens |
| `fast_ip_ping` | Ping Rápido por IP | Fast IP Ping |
| `chat_heads`, `keyboard_map` | Cabeças no Chat, Mapa do Teclado | Cabeças no chat, Mapa do teclado |

The website is even inconsistent with itself: the Enhanced Debug page
mentions "Estatísticas Avançadas" and "HUD de Comida", the game's names.
Final names are an open REL1 item, and a test comparing the two catalogs
would then keep them equal.

### Layout

| Width | Pages captured | Result |
| --- | --- | --- |
| 1440 px | Home, features, downloads (pt-BR), Target Info (en-US) | No overflow or overlap in the captures reviewed |
| 768 px | Same | Navigation moves to its own row, two card columns |
| 500 px | Same | One column, readable, navigation in one row |

Headless Firefox does not open windows narrower than 500 px, so **phones at
360–430 px were not checked here**; the stylesheet's last breakpoint is
530 px. The dark theme, other browsers, keyboard use and screen readers were
not checked either. No layout test runs in CI. The two PO review captures
(`website/review/`, 2026-12-11) predate most feature pages.

Two smaller observations:

- Changelog and Credits appear only in the footer.
- There is no social preview metadata (`og:` tags) and no image or video of
  any feature. For a visual mod this is the largest gap for a reader who
  does not know the project, but it is a design decision.

### Brand, credits and licensing

- The logo, palette and drafting-grid hero are **provisional**:
  [BRAND.md](../../website/BRAND.md) is [Proposed] and the site itself says
  the identity awaits approval. No Minecraft trademark or "not affiliated
  with Mojang" notice exists on the site or in the README; Mojang's usage
  guidelines should be read before publication.
- **There is no license file**, and GitHub reports none, although the
  repository is public. The code is therefore "all rights reserved" to
  readers. AC-18, Q-REL2 and [REV-011](technical-review-tr1.md) block
  publication.
- Credits are a placeholder. They must name at least the third-party
  libraries distributed inside the JARs and the font situation (system fonts,
  none redistributed). An inventory belongs to REV-011.

## Stale records

| # | Record | What is out of date |
| --- | --- | --- |
| S1 | Roadmap, historical row 7 (**V1**), and release plan §12 | "Blocked until a stable Paper 26.4 build exists". The 26.4 client and Fabric server were delivered as MV2.1 and MV2.2; only the **Paper 26.4** companion waits |
| S2 | Roadmap and release plan, EULA blockers | "Real-network validation of both server companions … blocked". The PO created the fixtures and AT3.1, SA3 and SA4 ran over real TCP on dedicated Fabric and Paper. What remains: NeoForge, the benchmark (suspended) and the PO's own server. BL-SC1 and release plan §14 carry the same text |
| S3 | Roadmap, row **RV1–RV4** | Updated by this preparation work ([RV1–RV2](../discovery/rm3-recipe-viewers.md)) |
| S4 | Roadmap, "First release scope" | Omits Enhanced Debug, which the release plan lists |
| S5 | README | Names Minecraft 26.3 only; "12 features"; the server companions "one capability", "not yet over a real network", "networking is unverified"; the file name `unified-server-fabric-<version>.jar`. All were true before MV2, SC8–SC9, AT3.1 and R4-S1 |
| S6 | [MV0 census](../discovery/mv0-compatibility.md) | Minecraft **26.4.1** (2026-12-17) is not listed, and "1.21 through 26.4" does not say whether a patch release is included |
| S7 | Paper 26.4 rows | Still correct on 2026-12-22: 71 builds for 26.4 and 12 for 26.4.1, all `ALPHA` |
| S8 | [Website README](../../website/README.md), Settings UX §22 | The latter says "16 feature ids"; the catalog has 18 |

## Work still required for REL1

Grouped by what can start now. No order here is a decision; each item needs
its own brief.

**Needs a PO decision first**

1. License, provenance and credits (AC-18, REV-011).
2. Scope: C1, C2, C3 and the 26.4.1 question.
3. The recipe-viewer contract ([Q-USR13](../discovery/rm3-recipe-viewers.md)), which unblocks RV3 and RV4 (AC-5).
4. Version, maturity and channels (Q-REL1, Q-REL3, Q-REL5) and the production signing key ([Q-UPD7–Q-UPD10](release-metadata.md)).

**Technical work not started or incomplete**

5. Light Overlay and Container Access: no code (AC-20).
6. Inventory Sort: a new specification and implementation, unless C1 changes.
7. NeoForge: a Settings-only adapter exists. Forge: nothing. Both are required "where officially available" (AC-2).
8. MV-Legacy: every 1.21.x target, today one architectural reference (AC-1).
9. R3 build profiles (AC-6) and the universal client JAR (R4).
10. The remaining Shulker Access qualification (SA5).
11. [TR1](technical-review-tr1.md): REV-001 (FastQuit pending saves) first, because it concerns world saving.
12. Reproducibility from the release commit (AC-8) and a Windows packaged run of the final artifacts (AC-11).

**Validation and content**

13. Consolidated PO manual QA, **still pending in full**.
14. The full release matrix and QA1.
15. Website: W1, W4, W7 and the names, then downloads fed by UPD1 (AC-14 to AC-17), and visual approval.

## Decisions for the PO

| Id | Question | Recommendation [Proposed] |
| --- | --- | --- |
| **Q-RR1 [Open]** | Inventory Sort in REL1 (C1): redesign before REL1, or move it after REL1? | Decide before any other REL1 planning; moving it removes the only mandatory feature that failed acceptance |
| **Q-RR2 [Open]** | Inventory Tabs in REL1 (C2, C4): keep the exclusion, or promote it and revise §4.1 and AC-6? | Decide together with Q-RR3, before R3 |
| **Q-RR3 [Open]** | Shulker Access in REL1 (C3), and as what: stable, experimental or excluded? | Add it to the release table explicitly, whatever the answer |
| **Q-RR4 [Open]** | Does "26.4" include Minecraft 26.4.1? | Yes, after a run on 26.4.1; both JEI and Fabric API already publish their 26.4 files as 26.4.1 |
| **Q-RR5 [Open]** | May a small website correction (W1, W4, W5, pt-BR names) go ahead before the visual identity is approved? | Yes: the public site misstates what exists |
