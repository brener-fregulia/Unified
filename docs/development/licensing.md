# Licensing recommendation (Q-REL2)

Status: **[Proposed]**, 2026-12-23 (TR1.1). The PO prefers Apache-2.0 for
Unified's original code. No `LICENSE` is installed and nothing is published
until the PO approves this. It is an engineering analysis of upstream texts,
**not legal advice**; the points marked ⚖ deserve a lawyer if the risk
matters. It builds on the inventory in [REV-011](technical-review-tr1.md#rev-011).

## 1. Recommendation

**All original source code: Apache-2.0. Every JAR that contains the Paper
part: distributed as a whole under GPL-3.0-only, with its source.**

| Module | Source license | Why |
| --- | --- | --- |
| `libs/protocol`, `libs/core`, `libs/release` | Apache-2.0 | Plain Java, no GPL dependency |
| `server/common` (transaction engine) | Apache-2.0 | Uses only Minecraft and `libs/protocol`; no Bukkit or Paper type |
| `client/common`, `client/fabric`, `client/neoforge`, `targets/` | Apache-2.0 | Loaders and APIs are Apache-2.0, MIT or LGPL-2.1, provided at run time |
| `mods/server` (Fabric companion) | Apache-2.0 | Same |
| `plugins/paper`, `plugins/paper-shulker` | Apache-2.0 | Our own text; GPL-3.0 accepts Apache-2.0 code. The *binary* is covered below |
| `tests/`, `benchmarks/`, `website/`, `docs/` | Apache-2.0 | Except the third-party material in §5 |

| Distributed artifact | License of the download | Must accompany it |
| --- | --- | --- |
| `unified-client-<v>.jar` | **Apache-2.0** | `META-INF/LICENSE`, `NOTICE` |
| `unified-server-<v>-fabric.jar` | **Apache-2.0** | `META-INF/LICENSE`, `NOTICE` |
| `unified-server-<v>-paper.jar` | **GPL-3.0-only** as a whole; Unified's files also Apache-2.0 | Both license texts, `NOTICE`, link to the exact source |
| `unified-server-<v>.jar` (universal) | **GPL-3.0-only** as a whole; Unified's files also Apache-2.0 | Same |
| `unified-protocol`, `unified-server-common` (nested JARs) | Apache-2.0 | Own `META-INF/LICENSE` |
| Website | Apache-2.0 | Svelte's MIT notice |

If the PO prefers no GPL label on the Fabric download, publish the two
platform JARs instead of the universal one. Both are already built. The
universal JAR stays my recommendation: administrators get one file, and the
Fabric-only JAR remains available under Apache-2.0.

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
| **Bundled** in a JAR | None from third parties; only Unified's own nested JARs | — |
| **Bundled** in the website | Svelte runtime (MIT) | Keep its copyright and permission notice |
| **In the repository** | `gradle-wrapper.jar` (Apache-2.0, carries its own license) | Keep as is |
| **Provided at run time, linked** | Fabric Loader and API (Apache-2.0); NeoForge (LGPL-2.1); Mixin, MixinExtras (MIT); Gson, SLF4J from the game | None while not redistributed. LGPL permits linking from any license |
| **Provided at run time, linked** | **Paper (GPL-3.0)**, Adventure (MIT) | §2 |
| **Provided at run time, linked** | **Minecraft** (proprietary) | §6 |
| **Compile-only, optional** | Mod Menu, JEI, REI (MIT), JSpecify (Apache-2.0) | None: no code of theirs is copied |
| **Build and test tools** | Loom, ModDevGradle, paperweight (LGPL-2.1), JUnit and JaCoCo (EPL-2.0), npm packages | None: not distributed |
| **Test fixtures** | Sodium, Entity Culling, Inventory Profiles Next and others | Downloaded for tests; **never** redistributed |

## 5. Notices, attribution and source

To do **after** approval, in one change with its `verifyDist` contract:

- `LICENSE` (Apache-2.0) at the root; `NOTICE` with the product name, the
  copyright holder the PO wants shown, and the line of §6. Apache-2.0 §4
  makes redistributors keep both.
- `LICENSE` and `NOTICE` inside every JAR; for the Paper and universal JARs also
  the GPL-3.0 text and a sentence such as *"This JAR as a whole is distributed
  under GPL-3.0-only. Unified's own files are also available under
  Apache-2.0. Source: `<repository>/tree/<tag>`"*.
- **Source for the GPL downloads** (GPL-3.0 §6d): next to every download, a clear
  link to the exact source and build scripts of that version, kept available
  as long as the download is. A public repository with an immutable tag meets
  it; **a private or rewritten one does not**.
- `license` in `fabric.mod.json` and `neoforge.mods.toml`. On sites that accept
  one license: Apache-2.0 for the client, GPL-3.0-only for the server.
- Svelte's notice on the website.
- **Exclude from the grant:** screenshots under `docs/` that show Minecraft's
  art. They are Mojang's, not ours to license. Unified's name and logo are not
  granted by Apache-2.0 either (its §6).

**Authorship.** The history has one human author, so no other contributor must
agree. Many commits are co-authored by an AI assistant; how far copyright
covers that text varies by country ⚖. It does not change the recommendation.

## 6. Minecraft

> I could not open the two official pages from here (the site did not
> answer, 2026-12-23). The points below come from search extracts of
> [the EULA][eula] and [the usage guidelines][usage]. **The PO should read both
> before publication.**

- Mods may be shared if they are original and contain no substantial part of
  Mojang's code or content; the game combined with a mod (a "modded version")
  may not be distributed. Unified ships only its own classes. Never publish a
  patched server or the remapped Paper bundle.
- Mods may not be sold. Apache-2.0 and the GPL do allow selling Unified's code,
  so the licenses do not enforce this; Mojang's terms bind on their own.
- State on every download page and the website that Unified is not an official
  Minecraft product and not approved by or associated with Mojang or
  Microsoft, and do not make its branding look official.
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

## 8. Decisions for the PO

| Id | Question | Recommendation [Proposed] |
| --- | --- | --- |
| **Q-LIC1 [Open]** | Apache-2.0 for all source code | Yes |
| **Q-LIC2 [Open]** | Paper and universal server JARs conveyed as a whole under GPL-3.0-only, client and Fabric-only JARs under Apache-2.0 | Yes |
| **Q-LIC3 [Open]** | Keep the universal server JAR as the main server download despite its GPL label | Yes, with the Fabric-only JAR beside it |
| **Q-LIC4 [Open]** | Copyright holder name in `NOTICE` | PO's choice |
| **Q-LIC5 [Open]** | Legal review of the ⚖ points before REL1 | PO's choice |

[paper]: https://github.com/PaperMC/Paper/blob/main/LICENSE.md
[bukkit]: https://github.com/Bukkit/Bukkit/blob/master/LICENCE.txt
[faq]: https://www.gnu.org/licenses/gpl-faq.html#GPLAndPlugins
[list]: https://www.gnu.org/licenses/license-list.html#apache2
[asf]: https://www.apache.org/licenses/GPL-compatibility.html
[eula]: https://www.minecraft.net/en-us/eula
[usage]: https://www.minecraft.net/en-us/usage-guidelines
