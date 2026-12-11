# Unified website identity

**[Proposed, RM1 visual review]** The mark combines two outer uprights and
a central vertical piece on a shared axis. The outline remains recognizable
in a favicon. Rounded outer corners pair with straight, chamfered internal
edges. The hero repeats that geometry over a CSS drafting grid.

| Token | Light | Dark |
| --- | --- | --- |
| Page | `#f6f8f5` | `#101b19` |
| Surface | `#ffffff` | `#182724` |
| Text | `#142724` | `#ecf6ee` |
| Secondary text | `#415951` | `#b5c9bf` |
| Outline | `#c7d7cc` | `#405951` |
| Links and primary controls | `#176442` | `#97f5b6` |
| Hero and logo plate | `#10282a` | `#10282a` |

System sans-serif carries navigation and reading text. System monospace marks
evidence labels and identifiers. Cards use a 12 px radius and the desktop
content measure is 1120 px. Layout reflows at 790 px and 530 px. System color
scheme is the default, with explicit light and dark overrides.

The [primary SVG](public/brand/unified.svg) was drawn from original geometric
paths for RM1 using Codex. It serves as the favicon and the hero source.
The [64 px](public/brand/unified-64.png) and [512 px](public/brand/unified-512.png)
exports were rendered from that SVG with the local `rsvg-convert` utility.
The site uses system fonts without redistributing font files. The drafting
grid and other shapes are CSS, with no third-party image sources. The
project's licensing and broader provenance review remain open before REL1.

## PO review

- [Desktop, English, light theme](review/desktop-en.png)
- [Mobile, Portuguese, dark theme](review/mobile-pt.png)
