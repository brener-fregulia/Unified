# Licensing (Q-REL2)

Status: direction **[Approved 2026-12-23, PO]**; sources verified and texts
installed the same day. **Two items block publication** (§8), not development.
This is an engineering analysis of upstream texts, **not legal advice**; the
points marked ⚖ deserve a lawyer if the risk matters. It builds on the inventory in [REV-011](technical-review-tr1.md#rev-011).

## 1. Licensing by module and artifact

**All original source code: Apache-2.0. Every JAR that contains the Paper
part: distributed as a whole under GPL-3.0-only, with its source.**

| Module | Source license | Why |
| --- | --- | --- |
| `libs/protocol`, `libs/core`, `libs/updates`, `libs/release` | Apache-2.0 | Plain Java, no GPL dependency |
| `server/common` (transaction engine) | Apache-2.0 | Uses only Minecraft and `libs/protocol`; no Bukkit or Paper type |
| `client/common`, `client/fabric`, `client/neoforge`, `targets/` | Apache-2.0 | Loaders and APIs are Apache-2.0, MIT or LGPL-2.1, provided at run time |
| `mods/server` (Fabric companion) | Apache-2.0 | Same |
| `plugins/paper`, `plugins/paper-shulker` | Apache-2.0 | Our own text; GPL-3.0 accepts Apache-2.0 code. The *binary* is covered below |
| `tests/`, `benchmarks/`, `website/`, `docs/` | Apache-2.0 | Except the third-party material in §5 |

| Distributed artifact | License of the download | Inside it |
| --- | --- | --- |
| `unified-client-<v>.jar` | **Apache-2.0** | `META-INF/LICENSE`, `META-INF/NOTICE` |
| `unified-server-<v>-fabric.jar` | **Apache-2.0** | `META-INF/LICENSE`, `META-INF/NOTICE` |
| `unified-server-<v>-paper.jar` | **GPL-3.0-only** as a whole; Unified's files also Apache-2.0 | `META-INF/LICENSE` (GPL-3.0), `LICENSE-APACHE-2.0`, `NOTICE` with the source link |
| `unified-server-<v>.jar` (universal) | **GPL-3.0-only** as a whole; Unified's files also Apache-2.0 | Same |
| `unified-protocol`, `unified-server-common` (nested JARs) | Apache-2.0 | Own `META-INF/LICENSE` |
| Website | Apache-2.0 | No third-party code: pages are prerendered and Vite's polyfill is off |

The universal JAR is the main server download; the Fabric-only JAR stays
available under Apache-2.0, and the Paper-only JAR as a fallback.

## 2. Why the Paper binaries differ

- **Paper is GPL version 3**, inherited from Bukkit and CraftBukkit; some
  authors' parts are MIT ([Paper LICENSE][paper]). It names version 3
  without "or later", hence *GPL-3.0-only*.
- **The Free Software Foundation's reading:** when a program dynamically links
  plug-ins that call each other and share data structures, both form one
  combined program, and the plug-in must be under the GPL or a compatible
  free license *and be distributed with source in a GPL-compliant way*
  ([GPL FAQ, GPLAndPlugins][faq]). Courts have not settled this for Bukkit
  plugins ⚖. Paper publishes no exception for plugins that I could find.
- **Unified is on the strong side of that argument.** `plugins/paper` calls the
  Paper API; `plugins/paper-shulker` also uses CraftBukkit and
  `net.minecraft.server` classes. That these are **compile-only and absent
  from the JAR does not settle it**: the question is whether the works
  combine, not whether files were copied.
- **The universal JAR is one file.** The FAQ regards modules in one executable
  as combined; GPL-3.0 §5 excepts only an aggregate of independent works. The
  Fabric and Paper halves never run together, so an aggregate is arguable, but
  they share the protocol and engine. The careful answer covers the whole.
- **The API's own license is GPL-3.0 too** ([Bukkit][bukkit]), so a plugin
  without internals would not escape the question.

## 3. Direction of compatibility

Apache-2.0 code may go **into** a GPL-3.0 work; GPL-3.0 code may **not** go
into an Apache-2.0 work ([Apache][asf], [FSF][list]). Apache-2.0 is not
compatible with GPL-2.0. Consequences:

1. Applying Apache-2.0 to our own files and conveying the Paper binaries under
   GPL-3.0 is allowed. Labelling those binaries *only* Apache-2.0 is the part
   that would be risky.
2. **Never copy Paper, Spigot or CraftBukkit code** (or a patch derived from
   it) into any module, `server/common` least of all: it would pull the client
   JAR under the GPL.
3. Keep Bukkit and Paper types out of `server/common` and `libs/`. This is
   true today and `verifyDist` checks the packaged side.
4. Contributions: accept them under Apache-2.0 (its §5 already says so by
   default).

## 4. Dependencies by how they are used

| Use | Dependencies | Obligation |
| --- | --- | --- |
| **Bundled** in a JAR | **MixinExtras 0.5.5** (MIT) in the client's Forge JARs for Minecraft 1.21.9 and earlier 1.21.x [Approved 2026-12-28, PO]: those Forge versions do not bring it. Nothing else from third parties; the rest is Unified's own nested JARs | License text and notice in [THIRD_PARTY_NOTICES.md](../../THIRD_PARTY_NOTICES.md) and in the JAR |
| **Bundled** in the website | None (Svelte only renders the pages at build time) | — |
| **In the repository** | `gradle-wrapper.jar` (Apache-2.0, carries its own license) | Keep as is |
| **Provided at run time, linked** | Fabric Loader and API (Apache-2.0); NeoForge (LGPL-2.1); Mixin, MixinExtras (MIT); Gson, SLF4J from the game | None while not redistributed. LGPL permits linking from any license |
| **Provided at run time, linked** | **Paper (GPL-3.0)**, Adventure (MIT) | §2 |
| **Provided at run time, linked** | **Minecraft** (proprietary) | §6 |
| **Compile-only, optional** | Mod Menu, JEI, REI (MIT), JSpecify (Apache-2.0; on Minecraft before 1.21.11 as a dependency of the build only [Approved 2026-12-28, PO]) | None: no code of theirs is copied |
| **Build and test tools** | Loom, ModDevGradle, paperweight (LGPL-2.1), JUnit and JaCoCo (EPL-2.0), npm packages | None: not distributed |
| **Test fixtures** | Sodium, Entity Culling, Inventory Profiles Next and others | Downloaded for tests; **never** redistributed |

## 5. Notices, attribution and source

Installed on 2026-12-23. `verifyDist` compares every text in every JAR byte
for byte, and negative tests 24L1, 24L2 and U1L cover a missing or altered one.

- Root: [`LICENSE`](../../LICENSE), [`NOTICE`](../../NOTICE),
  [`THIRD_PARTY_NOTICES.md`](../../THIRD_PARTY_NOTICES.md). The texts packed into
  JARs are in `gradle/licensing/`.
- `license` in every `fabric.mod.json` and `neoforge.mods.toml`; the universal
  JAR's Fabric descriptor says `GPL-3.0-only`. `paper-plugin.yml` has no such
  field, so the notice carries it.
- **At publication:** on sites that accept one license, Apache-2.0 for the
  client and GPL-3.0-only for the server.
- **Source for the GPL downloads** (GPL-3.0 §6d): next to every download, a clear
  link to the exact source and build scripts of that version, kept available
  as long as the download is. A public repository with an immutable tag meets
  it; **a private or rewritten one does not**.
- **Exclude from the grant:** screenshots under `docs/` that show Minecraft's
  art. They are Mojang's, not ours to license. Unified's name and logo are not
  granted by Apache-2.0 either (its §6).

**Authorship.** The history has one human author, so no other contributor must
agree. Many commits are co-authored by an AI assistant; how far copyright
covers that text varies by country ⚖. It does not change the recommendation.

## 6. Minecraft

> Verified 2026-12-23 in full from the Internet Archive's copies
> ([EULA, 2026-12-17][eula-copy]; [guidelines, 2026-12-22][usage-copy]), because
> minecraft.net did not answer from here. Mojang may change both; read them
> again at publication.

- **Mods may be distributed.** A mod is something original without *"a
  substantial part of our copyrightable code or content"*. *"You may not
  distribute any Modded Versions of our game or software."* Unified ships only
  its own classes. Never publish a patched server or the remapped Paper bundle.
- **No selling.** Mods belong to their author, *"as long as you don't sell them
  for money / try to make money from them"*. Apache-2.0 and the GPL allow
  selling the code, so the licenses do not enforce this; Mojang's terms bind on
  their own ⚖.
- **Disclaimer.** The guidelines ask for *"NOT AN OFFICIAL MINECRAFT [PRODUCT].
  NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT"* on the product,
  listing and website. It is in every JAR's notice, the README and the footer
  of every website page. Listings need it at publication.
- **Name and contact.** "Minecraft" may appear in a description or a secondary
  title, not as the dominant name, and its logo never. Commercial use, which
  the guidelines define to include free sharing, must also say who the
  publisher is and give a contact that is not a chat or forum link.
- **Residual risk that no choice of ours removes** ⚖: Paper combines GPL code
  with proprietary Minecraft, and the GPL has no exception for that. Unified
  can grant such permission for its own files (Apache-2.0 already does) but
  not on behalf of Bukkit's or Paper's authors. Every Paper plugin shares
  this position.

## 7. Alternatives considered

| Alternative | Result |
| --- | --- |
| Apache-2.0 everywhere, Paper binaries included | Common among plugins, simplest; ignores the FSF reading for an adapter that uses internals. Acceptable only if the PO accepts that risk |
| GPL-3.0 everywhere | Consistent, but puts the client and Fabric mod under a license that conflicts with linking Minecraft unless an exception is added, for no benefit |
| Different source license for the two Paper modules | Possible, but it stops code moving from them to the shared engine and adds nothing: their Apache-2.0 text is already usable in a GPL binary |
| Drop the Paper internals | Removes Shulker Access from Paper and still leaves the GPL API |

## 8. Decisions and publication blockers

| Id | Decision |
| --- | --- |
| **Q-LIC1 [Approved 2026-12-23, PO]** | Apache-2.0 for all original source code |
| **Q-LIC2 [Approved 2026-12-23, PO]** | Paper and universal server JARs GPL-3.0-only as a whole; client and Fabric-only JARs Apache-2.0 |
| **Q-LIC3 [Approved 2026-12-23, PO]** | The universal JAR stays the main server download, with fallbacks beside it |
| **Q-LIC4 [Approved 2026-12-23, PO]** | Copyright holder: Brener Renan Duemes Fregulia |

| Blocker for REL1 | What resolves it |
| --- | --- |
| **BL-LIC1 (Q-LIC5 [Open])** ⚖ The GPL has no exception for linking proprietary Minecraft (§6). It affects the Paper and universal JARs, like every Paper plugin | A lawyer's opinion, or the PO accepting the risk in writing here. The client and Fabric-only JARs do not depend on it |
| **BL-LIC2 [Open]** Publisher contact required by the usage guidelines | The PO chooses a contact address to show |

[paper]: https://github.com/PaperMC/Paper/blob/main/LICENSE.md
[bukkit]: https://github.com/Bukkit/Bukkit/blob/master/LICENCE.txt
[faq]: https://www.gnu.org/licenses/gpl-faq.html#GPLAndPlugins
[list]: https://www.gnu.org/licenses/license-list.html#apache2
[asf]: https://www.apache.org/licenses/GPL-compatibility.html
[eula]: https://www.minecraft.net/en-us/eula
[usage]: https://www.minecraft.net/en-us/usage-guidelines
[eula-copy]: https://web.archive.org/web/20261217041235/https://www.minecraft.net/en-us/eula
[usage-copy]: https://web.archive.org/web/20261222212633/https://www.minecraft.net/en-us/usage-guidelines
