# Build profiles and feature maturity (R3)

Which build may contain which feature. Direction **[Approved]** (Q-R6,
Q-R10; release classification of 2026-12-23 in the
[release plan §4](release-plan.md#4-build-profiles-and-maturity-r3)).
Implemented 2026-12-23. Points marked **(default)** are engineering choices
the PO may change.

## Three separate things

| Question | Answered by | Example |
| --- | --- | --- |
| Which builds may contain the code? | Maturity and build profile (this page) | Inventory Tabs is EXPERIMENTAL: in every build |
| What still has to be proved? | Release status ([release plan §4.0](release-plan.md#40-release-classification-approved-2026-12-23-po)) | Inventory Tabs is a REL1 candidate, not qualified |
| How finished is a published version? | Release channel ([release metadata](release-metadata.md)) | `26.3.0-alpha.1` is on the alpha channel |

A production build can be an alpha, and being in a production build never
qualifies a feature.

## What each profile contains

| Maturity | Development | Preview | Production | Runs when |
| --- | --- | --- | --- | --- |
| STABLE | Yes | Yes | Yes | Its own switch is on |
| EXPERIMENTAL | Yes | Yes | Yes | The experimental preference and its own switch are on |
| PREVIEW | Yes | Yes | No | As EXPERIMENTAL |
| INTERNAL | Yes | No | No | Its own switch is on |
| Suspended (Inventory Sort) | Test fixtures only | No | No | Never in the client |

No feature is PREVIEW or INTERNAL today; Inventory Tabs is the only
EXPERIMENTAL one.

## How exclusion works

1. **Physically.** Each maturity has its own source set in `client/fabric`:
   `src/main` (STABLE, EXPERIMENTAL), `src/preview` (PREVIEW),
   `src/devFixtures` (INTERNAL and samples), `src/suspended`. `main` cannot
   compile against the others.
2. **At registration.** The client looks up the preview and development
   entrypoints only in those builds, and `Features` refuses to start with a
   feature whose maturity does not belong there.
3. **When packaging.** `verifyDist` rejects a production client with a
   preview class, a class that names one, a preview entrypoint, Mixin
   configuration or asset, a `+preview` version or the wrong profile marker
   ([packaging guard](packaging-guard.md)).

The marker `assets/unified_client/build-profile.txt` holds one word. A
missing or unknown marker means production, the strictest profile.

A preview feature brings its Mixins in
`src/preview/resources/unified_client.preview.mixins.json` (added to the
descriptor when the file exists) and its texts and images under
`assets/unified_preview/`.

## Commands

| Command | Result |
| --- | --- |
| `./gradlew build` or `collectJars` | Production JARs in `dist/`, verified |
| `./gradlew assemblePreview` | `build/preview/unified-client-<version>-preview.jar` (`build/<target>/preview` for another Minecraft target), verified |

- The preview client is the production JAR, unchanged, plus the preview
  source set. Its version ends in `+preview` and its name is "Unified
  (Preview)". It never checks for updates.
- No property selects a profile, so a forgotten setting cannot distribute
  unfinished work. Nothing publishes either build.
- The server companions have only a production build until one of them has a
  preview feature **(default)**.

## Preferences across profiles

Configuration files keep the entries of features a build does not contain,
unchanged. A preview tester who returns to production loses no choice, and
production cannot start the feature by editing the file.

## Changing a feature's maturity

Only the PO promotes a feature. In one commit: move the code to its source
set, change `maturity()`, and update the release plan and the
[feature catalog](../qol/product/feature-catalog.md). A stored choice is
never overwritten.

## Evidence (2026-12-23)

- `BuildProfileTest`: the table above, the marker and the refusal at start.
- `ConfigurationServiceTest`: a suspended feature's settings survive a save.
- Packaging: 78 negative scenarios, 25a to 25f for this page.
- Fabric 26.3 packaged install: the production and the preview JAR both
  start and pass the settings runtime test
  (`tests/packaged/settings.sh start fabric client|preview`). The first run
  found that the preview JAR did not declare its nested libraries; the
  verifier now checks that in every JAR (21c).
