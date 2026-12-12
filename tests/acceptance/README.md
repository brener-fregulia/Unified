# Autonomous acceptance (AT1)

Run from the repository root with Python 3.10+, Java 25 and a populated
Gradle/Minecraft asset cache. The graphical lane currently requires Linux
x64 and a functioning graphical session. It uses the existing Loom GameTests
and Gradle machine-wide gate. On the PO's KWin desktop the default output
is HDMI-A-1. Use `--window-output none` on an isolated display without KWin.
A Linux CI worker can use an already provisioned virtual display with
a working Minecraft renderer. Windows graphical execution stays BLOCKED
until its native audio and machine-wide launch/cleanup adapters are verified.

```sh
python3 tests/acceptance/runner.py AT1-SETTINGS AT1-SOUND
python3 tests/acceptance/runner.py --verify-probes
python3 tests/acceptance/runner.py --verify-probes AT1-FAILURE AT1-EULA AT1-TIMEOUT
python3 -m unittest discover -s tests/acceptance
```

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
remaining children on timeout, interruption or completion. `--timeout`
sets the outer deadline in seconds, default 1800. The Gradle gate still limits
instances and writes the 30 FPS cap. Early startup failures and the synthetic
timeout have logs but can lack a framebuffer.

Audio preflight takes the exact Linux x64 OpenAL 3.4.3 native from the local
Gradle cache and verifies its archive SHA-1 against the
[Mojang version manifest](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json)
entry for 26.3. The preflight creates an OpenAL context on `No Output`.
Minecraft is pinned to the same extracted library, with
`ALSOFT_DRIVERS=null` and a profile-local config. The runner requires the
game's own confirmation of the null device for PASS. Sound Control enables
accessibility subtitles, observes the accessibility description of a played
event, and independently asserts actual OpenAL gain, looping behavior,
mute and restoration. Output is discarded after mixing. The existing automated Gradle and packaged
launchers also select null audio by default. AT1 performs the native and
in-game device checks for its formal graphical cases.
[OpenAL Soft backend configuration](https://github.com/kcat/openal-soft/blob/master/alsoftrc.sample).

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
