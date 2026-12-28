# Third-party notices

**No distributed JAR contains third-party code**, with one exception, and
neither does the website's published output. `verifyDist` checks the JARs.

The exception: Unified Client for **Forge on Minecraft 1.21.9 and earlier**
carries the unmodified official
[MixinExtras](https://github.com/LlamaLad7/MixinExtras) 0.5.5 (MIT,
Copyright (c) 2022-present LlamaLad7), because Forge brings it only since
1.21.10. Its license is in the JAR as `META-INF/LICENSE_MixinExtras`.

What Unified uses:

| Use | Component | License |
| --- | --- | --- |
| Linked at run time, installed by the player | Fabric Loader, Fabric API | Apache-2.0 |
| Linked at run time, installed by the administrator | Paper, Bukkit, CraftBukkit | GPL-3.0 (some authors' parts MIT) |
| Provided by the game or a loader | Mixin, MixinExtras, Gson, SLF4J; Adventure (Paper) | MIT |
| Optional integrations, compiled against and never bundled | Mod Menu, JEI, REI | MIT |
| In this repository only | `gradle/wrapper/gradle-wrapper.jar` | Apache-2.0 |
| Build and test tools, never distributed | Loom, ModDevGradle, paperweight, JUnit, JaCoCo, Svelte, Vite, TypeScript | Their own |

Behavior, never code or assets, was inspired by other mods. Each
[feature specification](docs/qol/product/feature-catalog.md) names its own.

Minecraft is a trademark of Microsoft. Screenshots under `docs/` show
Minecraft's artwork, which belongs to Mojang; the project license does not
cover them.
