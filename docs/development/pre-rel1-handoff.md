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
| 9 | NeoForge, universal client, Forge, 1.21.x | In progress | See below |

## Package 9: state

The desktop's work in progress (`origin/wip/package9-neoforge`, `c15240e`) was
merged with package 8. That branch keeps the original history. Nothing here is
a support claim.

| Part | State | Evidence |
| --- | --- | --- |
| NeoForge client 26.3 and universal client JAR | Done in development tests | [Record](../qa/r4-neoforge-client.md) |
| NeoForge client on 26.4.1, 26.4, 26.2, 26.1.2, 26.1.1, 26.1 | Packaged start and focused game scenarios pass; not the full set | [Record](../qa/r4-neoforge-client.md#2-other-minecraft-26x-targets) |
| NeoForge server, universal server with NeoForge | 26.3 passes the server game tests; a real dedicated run needs an accepted EULA. Other 26.x versions only build | [Record](../architecture/unified-server-companion.md#26-sc94-unified-server-neoforge-adapter-2026-12-24) |
| Forge client | 26.4.1, 26.4, 26.3, 26.2, 26.1.2 and 26.1 pass one packaged start each; no game scenarios, not in `dist/` | [Record](../qa/r4-neoforge-client.md#3-forge-client-first-evidence) |
| Forge server | Not started | — |
| 1.21.x | Not started | — |

## Waiting for the PO

- EULA fixtures for dedicated servers: NeoForge 26.3 first, then 26.4.1, 26.2,
  26.1.2, 26.1.1 and 26.1.
- BL-LIC1 and BL-LIC2 before any publication ([licensing](licensing.md)).
- At release preparation: production signing keys and immutable GitHub releases.
- Q-UPD6 [Open].
- The consolidated manual regression ([backlog](../qa/pending-manual-tests.md)).

Paper 26.4 and 26.4.1 stay blocked while only ALPHA builds exist (checked
2026-12-23).
