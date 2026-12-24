# Handoff: continuous pre-REL1 brief of 2026-12-23

State on 2026-12-24. The PO resumed package 9 on the laptop. Starting HEAD of
the brief: `ecb0159`; of the laptop session: `357fdde`.

| # | Package | State | Commit |
| --- | --- | --- | --- |
| 1 | SA5 and release scope | Done | `e05ec2a` |
| 2 | Licensing | Done | `0cb6310` |
| 3 | Light Overlay | Done | `d42bd89` |
| 4 | Container Access | Done | `4f317af` |
| 5 | UPD2 update notification | Done | `bf5b1be`, `3bb3e73` |
| 6 | Configuration import and export | Done | `84bc81c` |
| 7 | R3 build profiles | Done | `14755e6` |
| 8 | Minecraft 26.x on Fabric | Done ([evidence](../qa/mv2-3-modern-client.md)) | `bc15e7f` (26.4.1) and the commit that adds this file (26.2, 26.1.2, 26.1.1, 26.1) |
| 9 | NeoForge, universal client, Forge, 1.21.x | In progress: NeoForge done in development tests, Forge client started, 1.21.x not started | See below |

## Package 9: state

The desktop's work in progress (`origin/wip/package9-neoforge`, `c15240e`) was
merged with package 8. That branch keeps the original history. Nothing here is
a support claim.

| Part | State | Evidence |
| --- | --- | --- |
| NeoForge client 26.3 and universal client JAR | Done in development tests | [Record](../qa/r4-neoforge-client.md) |
| NeoForge client on 26.4.1, 26.4, 26.2, 26.1.2, 26.1.1, 26.1 | Packaged start and focused game scenarios pass; not the full set | [Record](../qa/r4-neoforge-client.md#2-other-minecraft-26x-targets) |
| NeoForge server, universal server with NeoForge | All seven 26.x versions pass the server game tests; a real dedicated run needs an accepted EULA | [Record](../architecture/unified-server-companion.md#26-sc94-unified-server-neoforge-adapter-2026-12-24) |
| Forge client | All seven 26.x versions pass a packaged start; not in `dist/` | [Record](../qa/r4-neoforge-client.md#3-forge-client-first-evidence) |
| Shared game scenarios on Forge 26.3 | Seven scenarios pass on the production JAR; **Inventory Search and Chat Heads fail**; the others not run | [Record](../qa/r4-neoforge-client.md#game-scenarios-on-forge-263) |
| Forge server | Not started | — |
| 1.21.x | Not started; static distance to 1.21.11 measured | [Table](../architecture/multi-version-client.md#distance-to-12111-2026-12-24) |

Package 9 commits on `main`: `9d30ccb` (universal client), `789f6d3` (NeoForge
ports), `3323bad` and `0ad93c0` (Forge), `d741633` and `118c6d2`
(NeoForge server), `e3c7cd5` (Forge scenarios).

### Laptop session of 2026-12-24

- The session allowed two Minecraft JVMs. `SA3-TCP` needs three and is
  **deferred** with its criteria unchanged.
- The PO's locked session does not show new windows, so graphical runs used a
  private headless KWin ([record](../qa/r4-neoforge-client.md)).
- `BUSY` failures in server tests were load, not regressions: the per-tick time
  budget uses real time. Repeat them with nothing else running.
- Enhanced Debug passes on Fabric 26.4 after its Mixin change (`ED-DEBUG`).
- Do not build two Minecraft targets, or the default one beside a `-Punified.mc`
  one, in one checkout at the same time. Gradle then deletes the other target's
  classes and still reports success.

### Next steps

1. Investigate the two Forge failures, then run the remaining scenarios: build
   `:tests:neoforge-gametest:contents`, then
   `./gradlew -p client/forge jar gameTestJar`, then
   `tests/packaged/settings.sh start forge game-<scenario>` after `install forge`.
   A development launch is needed for `main` and the restart scenarios.
2. Accept the EULA in a NeoForge 26.3 fixture (PO only), then run the companion
   over TCP.
3. Run `SA3-TCP` on the desktop.
4. Decide where the Forge JAR belongs in `dist/` and `verifyDist`.
5. Forge server, then 1.21.11.

## Waiting for the PO

- EULA fixtures for dedicated servers: NeoForge 26.3 first, then 26.4.1, 26.2,
  26.1.2, 26.1.1 and 26.1.
- BL-LIC1 and BL-LIC2 before any publication ([licensing](licensing.md)).
- At release preparation: production signing keys and immutable GitHub releases.
- Q-UPD6 [Open].
- The consolidated manual regression ([backlog](../qa/pending-manual-tests.md)).

Paper 26.4 and 26.4.1 stay blocked while only ALPHA builds exist (checked
2026-12-23).
