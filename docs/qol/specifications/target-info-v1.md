
## BUG-TI-02: entity title fallback [Approved 2026-12-16, PO brief]

A non-player entity's title is its custom name when that name has visible text.
An absent, empty or whitespace-only custom name falls back to the localized
entity-type name (`EntityType.getDescription()`, vanilla translation; no catalog
of our own). Players, dropped items and blocks keep their existing titles.
Client-only: no server request, protocol change or setting.

Verified: vanilla `Entity.getName()` returns an empty custom name as-is, so the
title was blank (reproduced in-game before the fix). Not confirmed: that the
Paper 26.3 server sends empty custom names for unnamed tameables; the PO's
server was not reachable by the agent, so only the fallback is verified.
