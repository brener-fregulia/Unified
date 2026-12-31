# Unified website (RM1)

**[Approved 2026-12-11, RM1 brief]** The official pre-release website uses Svelte,
Vite and TypeScript. The production build renders each page to HTML at build
time. GitHub Pages serves those files directly. Svelte has no browser runtime
on the site. A small TypeScript enhancement handles theme and locale preference.

## Routing contract for RM2

Production origin: `https://brener-fregulia.github.io`. Base: `/Unified/`.
Set `SITE_BASE=/` at build time for a domain root, or use another absolute
path with a trailing slash. Each public route ends in a slash.

| Destination | Path relative to base |
| --- | --- |
| Home | `{locale}/` |
| Catalog | `{locale}/features/` |
| Feature documentation | `{locale}/features/{feature_id}/` |
| General documentation | `{locale}/docs/` |
| Engineering | `{locale}/engineering/` |
| Engineering article | `{locale}/engineering/{article_id}/` |
| Downloads, changelog, credits | `{locale}/downloads/`, `{locale}/changelog/`, `{locale}/credits/` |

Map Minecraft `pt_br` to `pt-BR`, and `en_us` and unsupported languages
to `en-US`. Use catalog identifiers verbatim. For example,
`https://brener-fregulia.github.io/Unified/pt-BR/features/target_info/`
reaches the Portuguese Target Info page directly. The base entry selects the last
explicit locale when storage is available and otherwise English. Explicit
URLs always win. The language selector links to the equivalent route, and
unknown URLs use the Pages `404.html` with localized recovery links.

## Content and build

`src/compat.ts` holds the table of Minecraft versions and loaders and the
known limitations. A test compares the table with the
[qualification ledger](../docs/development/qualification-ledger.json); update
the limitations by hand when a defect or restriction changes.

Shared typed records hold identifiers, scope, locale-independent facts,
source links and future release references. Localized prose lives next to
its record. Summaries link to the owning specifications and the engineering
evidence in `docs/`. Future official history records use real release
versions, dates and commit hashes, added in a follow-up commit after REL1.
Public history begins empty.

Use Node 24. Run `npm ci`, `npm run check`, `npm run build` and
`npm test` in this directory. Run `npm run preview` to serve the result.
The production build writes Pages files to `dist/`.

The website uses Svelte 5, Vite 8 and TypeScript 6 with the official Svelte
Vite plugin, Svelte checker and Node 24 type definitions. npm locks all
dependencies. The Vite client build emits the HTML shell, CSS and browser
enhancement. The separate SSR build supplies route markup to the prerender
script. The deploy artifact contains only the generated public site.

## Deployment

Use [Settings → Pages](https://github.com/brener-fregulia/Unified/settings/pages)
with **GitHub Actions** as the publishing source. Under Settings →
Environments → `github-pages`, restrict deployments to the `main` branch.
The [website workflow](../.github/workflows/website.yml) builds on relevant
pushes and PRs. Its deployment job requires a public repository, the
canonical repository name and a `main` push or manual dispatch. It has
Pages write and OIDC permissions only. The build uses repository read access.
If activating Pages later, run the website workflow from `main` after
selecting GitHub Actions as the source.

For the project site use the default base. Changing both the Pages domain
configuration and repository Actions variable `SITE_BASE` is a separate
deployment operation. Use `/` for a domain root.

References: [Vite static deployment](https://vite.dev/guide/static-deploy),
[Vite pre-rendering](https://vite.dev/guide/ssr#pre-rendering-ssg), and
[GitHub Pages publishing source](https://docs.github.com/en/pages/getting-started-with-github-pages/configuring-a-publishing-source-for-your-github-pages-site).
