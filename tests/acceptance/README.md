# Autonomous acceptance (AT1 and AT2)

Run from the repository root with Python 3.10+ and a Java 25 toolchain.
By default the runner uses the existing local Gradle and Minecraft caches.
Use `--online` to allow Gradle resolution and fetching the pinned Mojang
OpenAL native archive when it is missing. The graphical cases require
Linux x64 with a display or Windows x64 with an interactive graphics
session. The PO's KWin default is HDMI-A-1. Use `--window-output none` on
isolated displays and Windows.

```sh
python3 tests/acceptance/runner.py --suite at2
python3 tests/acceptance/runner.py AT1-SETTINGS AT1-SOUND AT2-SETTINGS
python3 tests/acceptance/runner.py --verify-probes --suite at1
python3 -m unittest discover -s tests/acceptance
```

`--suite at2` includes the positive AT1 cases, current-version feature
fixtures and the production-JAR Mod Menu scenario. `--suite ci` selects
a smaller set. The default with no selector retains the AT1 suite. A
restart case reuses its isolated profile and requires a fresh verdict and
framebuffer from each process. Each launch phase's evidence has its own
directory.

The normal command returns nonzero for FAIL or BLOCKED. `--verify-probes`
checks the five expected infrastructure-proof outcomes and leaves their raw
verdicts intact in `results.json` and `junit.xml`. The controlled assertion
and timeout remain FAIL and appear as JUnit failures. When a PO fixture
exists, the EULA probe reports NOT_APPLICABLE for dedicated execution, and
the original missing-fixture proof should be run on a worker where no fixture
exists. No AT1 scenario starts a dedicated server.

Reports and evidence are written to `build/acceptance/run-*/`. Each game runs
in a unique temporary module build directory, which is removed after copying
logs and screenshots. The runner supervises a private Linux process group,
including the single-use Gradle daemon and Minecraft, and terminates
remaining children on timeout, interruption or completion. On Windows
the bootstrap joins a kill-on-close Job Object before starting Gradle.
A per-user Windows mutex serializes runner-managed games across invocations.
Use the runner for Windows acceptance. The standalone Windows Gradle gate
only schedules launches within its own build. `--timeout`
sets the outer deadline in seconds, default 1800. The Gradle gate still limits
instances and writes the 30 FPS cap. Early startup failures and the synthetic
timeout have logs but can lack a framebuffer.

Audio preflight takes the exact platform x64 OpenAL 3.4.3 native from the local
Gradle cache and verifies its archive SHA-1 against the
[Mojang 26.3 launcher metadata](https://piston-meta.mojang.com/v1/packages/a49f7d618fe9028d0a983d6dc24c8194b0e5dfb7/26.3.json). The preflight creates an OpenAL null context and verifies the platform
name, either `No Output` or `OpenAL Soft on No Output`. The test profiles
leave spoken narration off while retaining accessibility subtitles.
Minecraft is pinned to the same extracted library, with
`ALSOFT_DRIVERS=null` and a profile-local config. The runner requires the
game's own confirmation of the null device for PASS. Sound Control enables
accessibility subtitles, observes the accessibility description of a played
event, and independently asserts actual OpenAL gain, looping behavior,
mute and restoration. Output is discarded after mixing. The existing automated Gradle and packaged
launchers also select null audio by default. AT1 performs the native and
in-game device checks for its formal graphical cases.
[OpenAL Soft backend configuration](https://github.com/kcat/openal-soft/blob/master/alsoftrc.sample).

The [AT2 coverage matrix](../../docs/qa/at2-acceptance-coverage.md) records
the per-case results and the fixtures still needed. A passing integrated
case provides evidence for that fixture. Dedicated-server cases remain AT3.

## Hosted CI

The client workflow runs the CI suite under Linux Xvfb with Mesa software
rendering and uploads the JSON, JUnit, log and screenshot evidence. Windows
CI checks the Job Object timeout probe. Dispatch the client workflow
manually to also attempt the Windows graphical smoke. An inaccessible
desktop or unavailable renderer returns BLOCKED. Native preflight prevents
a graphical launch when only audible audio devices are available.

## One-time EULA setup for the PO

1. Read the [Minecraft EULA](https://www.minecraft.net/en-us/eula). Proceed
   only if you agree and authorize the isolated Fabric 26.3 test fixture.
2. In your test runner account, manually create the directory
   `~/.local/share/unified/acceptance/eula/fabric-26.3/` and create the file
   `eula.txt` there with a single `eula=true` entry. Leave any personal
   server or game profile alone. Use the actual path with no symlink.
3. Run `python3 tests/acceptance/runner.py AT1-EULA` to check discovery.
   A valid fixture produces NOT_APPLICABLE because AT1 only checks the
   prerequisite. A missing or unreadable authorization produces BLOCKED.

The runner never writes or copies the EULA file. AT3 will define the isolated
server adapters and authorization scopes for other platforms.
