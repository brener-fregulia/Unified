# Handoff: continuous pre-REL1 brief of 2026-12-23

State on 2026-12-23. The PO asked for a **pause after package 8**; package 9
continues only when the PO says so. Starting HEAD: `ecb0159`.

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
| 9 | NeoForge, universal client, Forge, 1.21.x | Started, **not in `main`** | Local reference `refs/wip/package9-neoforge` on the PO's desktop |

## Package 9: where it stopped

The local reference holds the complete NeoForge client for 26.3, one universal
client JAR for Fabric and NeoForge, and a test module that runs the Fabric game
scenarios on NeoForge. Nothing of it is a support claim.

- **Pass on NeoForge 26.3:** 21 scenarios, among them the core, restart, newer
  and corrupt configuration, Target Info, Unified Search, Light Overlay,
  Container Access, Inventory Tabs and Fast Quit.
- **Corrected, not run again:** item tooltip (NeoForge writes the damage line
  itself), the Options button after a window resize, creative search, Keyboard
  Map, Enhanced Debug and Fast IP Ping (test harness).
- `verifyDist` and its negative tests passed with the universal JAR before the
  last two product corrections; the packaged NeoForge start was not run.
- **Next:** rerun those scenarios, the packaged start, port onto `main` with
  Fabric regressions; then other 26.x targets, the NeoForge server, Forge and
  1.21.11.

## Waiting for the PO

- EULA fixtures for dedicated servers: 26.4.1, 26.2, 26.1.2, 26.1.1 and 26.1.
- BL-LIC1 and BL-LIC2 before any publication ([licensing](licensing.md)).
- At release preparation: production signing keys and immutable GitHub releases.
- Q-UPD6 [Open].
- The consolidated manual regression ([backlog](../qa/pending-manual-tests.md)).

Paper 26.4 and 26.4.1 stay blocked while only ALPHA builds exist (checked
2026-12-23).
