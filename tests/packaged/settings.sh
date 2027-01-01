#!/usr/bin/env bash
# Packaged-install runtime tests of Unified Settings (MDA1c; development only, never in CI).
#
#   tests/packaged/settings.sh install neoforge|fabric|forge     official installer into tests/packaged/run/settings-<loader>/
#   tests/packaged/settings.sh server neoforge|forge             official server install into tests/packaged/run/server-<loader>/
#   tests/packaged/settings.sh start neoforge [client|legacy|no-kotlin|with-kotlin|with-server]
#   tests/packaged/settings.sh start forge [client|with-mixinextras|with-server]
#   tests/packaged/settings.sh start fabric [client|upgrade|old|legacy|no-kotlin|with-kotlin|no-fabric-api|with-modmenu|preview]
#
# Since R2.4 Unified needs no Kotlin runtime: client, upgrade and no-fabric-api run without Fabric Language Kotlin or
# Kotlin for Forge. no-kotlin is the same as client and also asserts that no Kotlin runtime was present; with-kotlin
# adds FLK / KFF, as another mod could, and Unified must still start (coexistence). old and legacy keep FLK / KFF
# because the former Unified JARs they install required it, so their outcome stays a conflict, not a missing
# dependency.
# neoforge: the universal unified-client JAR from dist/ (R4; the same file as on Fabric) and the NeoForge runtime test
#   mod, which registers a synthetic provider; "legacy" adds the former standalone unified-settings-neoforge JAR from
#   $LEGACY_DIR (NeoForge must refuse: incompatible). The test mod writes unified_settings_neoforge_test-report.txt
#   (see SettingsNeoForgeRuntimeTest).
# forge: the separate Forge JAR and its runtime test mod. with-mixinextras (below Forge 60, where Unified brings its own
#   MixinExtras) adds a mod that nests an older one; Forge must take one copy and Unified must start.
# start forge|neoforge game-<scenario>: a client game scenario on the installed game with the packaged client.
# start fabric game-Sa3Storage|game-Sa2Fabric (BL-SA1, every target): Shulker Access in single player on the installed
#   Fabric game with the packaged client; before 26.1 that game has Fabric's names, which no development run has.
#   CLIENT_JAR=<file> runs another client JAR, such as one from before a fix. Build
#   collectJars :tests:server-runtime:installedMods and :tests:background-window:jar (26.1 to 26.2:
#   :tests:background-window-glfw:jar; before 26.1: :tests:background-window-glfw:fabricNamesJar).
# with-server: Unified Server in the same mods folder, as a player who hosts could have it; Unified must start.
# fabric: Fabric API, the production client JAR from dist/ and the Fabric runtime game test (tests/settings-runtime,
#   scenario Client), plus the fabric-client-gametest-api-v1 module that production Fabric API does not ship (from the
#   Gradle cache).
#   upgrade: also seeds QoL and Optimizations configuration files in the format the former JARs wrote, with
#     non-default choices and unknown keys; they must be read (same "features active" counts) and kept.
#   old: the same seed with the former three-JAR install from $LEGACY_DIR (unified-qol-*.jar,
#     unified-optimizations-*.jar, settings-runtime-*.jar built at 99f0cef): the reference for "upgrade".
#   legacy: the client JAR plus the former unified-qol JAR from $LEGACY_DIR; Fabric must refuse to start (breaks).
#   no-fabric-api: a required dependency left out; Fabric must stop with a dependency message.
#   preview (R3): the preview client from build/preview/ (./gradlew assemblePreview) instead of dist/'s.
#   with-modmenu (FR1.1): Mod Menu added, as a player would; Unified must start and Mod Menu must find its modmenu
#     entry point. Every other Fabric scenario asserts that Mod Menu was not loaded (Unified starts without it).
#
# Both start from an existing config/unified_settings/config.json in today's format, with an unknown key that must
# survive. Every instance is a separate game directory under tests/packaged/run/ (ignored by Git); nothing touches
# ~/.minecraft or a launcher. Installers run headless and accept no licence; clients run offline. On KDE Plasma
# (Wayland) the window goes to UNIFIED_TEST_OUTPUT (or the older GAME_OUTPUT; default HDMI-A-1, a no-op where that
# output does not exist) without focus; none disables that. Gradle runs use -Punified.test.windowOutput the same way.
# MC=26.4 (26.4.1, 26.2, 26.1.2, 26.1.1, 26.1, 1.21.11, 1.21.10, 1.21.9, 1.21.8, 1.21.7, 1.21.6, 1.21.5, 1.21.4, 1.21.3, 1.21.2, 1.21.1, 1.21) runs the NeoForge scenarios on a port target, in an instance of its own;
#   build with -Punified.mc=$MC --no-configuration-cache. The Fabric scenarios other than game-* are 26.3 only.
# Build first: ./gradlew collectJars :tests:settings-neoforge-runtime:jar :tests:settings-runtime:jar
#   :tests:background-window:jar
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../.." && pwd)"
mc="${MC:-26.3}"
# Minecraft 1.21.x runs on Java 21 (UNIFIED_JDK_21, by default the verified copy in run/jdk-21).
case "$mc" in 1.*) JAVA_HOME="${UNIFIED_JDK_21:-$here/run/jdk-21}" ;; esac
java_home="${JAVA_HOME:-/usr/lib/jvm/java-25-openjdk}"
java="$java_home/bin/java"
downloads="$here/run/downloads"
asset_cache="${ASSET_CACHE:-$HOME/.gradle/caches/neoformruntime/assets}"
mkdir -p "$downloads"
client_version="$(sed -n 's/^mod_version=//p' "$root/client/gradle.properties")"
legacy_dir="${LEGACY_DIR:-}"

dist="$root/dist"
module_build() { echo "$root/tests/$1/build"; }
if [ "$mc" != 26.3 ]; then
  dist="$root/build/$mc/dist"
  module_build() { echo "$root/tests/$1/build/$mc"; }
  client_version="$(sed -n "s/^mod_version_${mc//./_}=//p" "$root/client/gradle.properties")"
fi

# Exact artifacts, verified 2026-12-08 (SHA-1 from the publishing repository or Modrinth), as in MDA1b; the NeoForge
# installers of the port targets 2026-12-24 (SHA-1 from maven.neoforged.net).
case "$mc" in
  26.3) NEOFORGE=26.3.0.119; installer_sha1=088eb0a44f7644ad86fd65a35f30e1c9ad27723d ;;
  26.4.1) NEOFORGE=26.4.1.5-beta; installer_sha1=1474923f4050055dd272f631f571e39665410c88 ;;
  26.4) NEOFORGE=26.4.0.34-beta; installer_sha1=b429e2d7a4790ecb6cf586f3a1dd31cd11f8bcb6 ;;
  26.2) NEOFORGE=26.2.0.95; installer_sha1=70f09ae3a331bea6f247a20f08219eda00c15e4b ;;
  26.1.2) NEOFORGE=26.1.2.130; installer_sha1=ed78b45171441ef57036b4dea5b218fcc9dfa8fb ;;
  26.1.1) NEOFORGE=26.1.1.15-beta; installer_sha1=2c1372a6ec59f93937796ac54ac97000d91e272c ;;
  1.21.9) NEOFORGE=21.9.16-beta; installer_sha1=bfa8705ec9ed4d030930aa9bb4630e6fe5868a75 ;;  # 2026-12-28
  1.21.7) NEOFORGE=21.7.25-beta; installer_sha1=71498b259814e46684435456ef6e051719546c19 ;;  # 2026-12-28
  1.21) NEOFORGE=21.0.167; installer_sha1=5c4aa4c2c91ca1c0afe4525171f75300f6675a73 ;;  # 2026-12-29
  1.21.1) NEOFORGE=21.1.269; installer_sha1=39b3e7c8218de489a460a7a2bd9f0709aa3146cf ;;  # 2026-12-29
  1.21.2) NEOFORGE=21.2.1-beta; installer_sha1=9f740d2b3c82ab783d564bfabf064fd54b4aea74 ;;  # 2026-12-29
  1.21.3) NEOFORGE=21.3.100; installer_sha1=0ce447edb1058de2ab674fa91cbad99b39be7cbd ;;  # 2026-12-28
  1.21.4) NEOFORGE=21.4.161; installer_sha1=e8076536b210e05f74b63b2cbd9b163efe16d630 ;;  # 2026-12-28
  1.21.5) NEOFORGE=21.5.101; installer_sha1=1cf208dfb8ccab00225fd982330eea5972ff746a ;;  # 2026-12-28
  1.21.6) NEOFORGE=21.6.20-beta; installer_sha1=fe3bfbf2b58045467a23f5b0aa6d36d7a05596aa ;;  # 2026-12-28
  1.21.8) NEOFORGE=21.8.57; installer_sha1=4d6e8c4c7a878621a979bd6f4b6e485e7a3e5b8a ;;  # 2026-12-28
  1.21.10) NEOFORGE=21.10.64; installer_sha1=fbf109b7ee9b40108ca21ba7d3656a16e10df0f7 ;;  # 2026-12-27
  1.21.11) NEOFORGE=21.11.48; installer_sha1=cbee85d1bfd39bec102e8ce181a9d1b27319eb54 ;;  # 2026-12-26
  26.1) NEOFORGE=26.1.0.19-beta; installer_sha1=7d9f928b8d34fcbb1ea7bad30f6c4849bab4aef7 ;;
  *) echo "unknown target $mc" >&2; exit 2 ;;
esac
NEOFORGE_INSTALLER="https://maven.neoforged.net/releases/net/neoforged/neoforge/$NEOFORGE/neoforge-$NEOFORGE-installer.jar|$installer_sha1"
KFF="https://cdn.modrinth.com/data/ordsPcFz/versions/sGsRJU5e/kotlinforforge-6.5.0-all.jar|8867046d743652ffa9511af1476628b11727e440"
# Forge: official installers 2026-12-24 (SHA-1 from maven.minecraftforge.net).
case "$mc" in
  26.4.1) FORGE=68.0.2; forge_sha1=1e1a6a7159dced5e46e30978bef68146f879f7c2 ;;
  26.4) FORGE=67.0.8; forge_sha1=a294978a627da62d5bc939ec24c8943c71003ca2 ;;
  26.3) FORGE=66.1.13; forge_sha1=c388121002abbcef5603ff505f298af04082e484 ;;
  26.2) FORGE=65.1.10; forge_sha1=c2cc966ee031a135d66815a6dbcd57ac1620fcdf ;;
  26.1.2) FORGE=64.1.8; forge_sha1=22f324eda3c0252fc322ec1c04ee152a6705ccbe ;;
  26.1.1) FORGE=63.0.2; forge_sha1=e62ae992c27bb98989fbabc70eb627b840bcd168 ;;
  1.21.9) FORGE=59.0.5; forge_sha1=fb3387dce1ef5a71d99fd46653388fc068c46388 ;;  # 2026-12-28
  1.21.7) FORGE=57.0.3; forge_sha1=ee3f98d48df31ca7462bdbc6d09bc1d23273a45a ;;  # 2026-12-28
  1.21) FORGE=51.0.33; forge_sha1=5249b3c3ca3d9a2cb8a8d321e3eef67ca64af85f ;;  # 2026-12-29
  1.21.1) FORGE=52.1.22; forge_sha1=7747e17b19d2ec3524b5c47c10ba3e8703377773 ;;  # 2026-12-29
  1.21.3) FORGE=53.1.16; forge_sha1=85c7016e39cb2d5149f8fc1600c149caf7abb047 ;;  # 2026-12-28
  1.21.4) FORGE=54.1.22; forge_sha1=c445499201106cd56123029315a8e53228ea677b ;;  # 2026-12-28
  1.21.5) FORGE=55.1.18; forge_sha1=f96f6aac412bb752de40ffeb7289e346c9ef8cd7 ;;  # 2026-12-28
  1.21.6) FORGE=56.0.9; forge_sha1=85c544e401730e643ec96585fcf012422e90dd62 ;;  # 2026-12-28
  1.21.8) FORGE=58.1.26; forge_sha1=0b6c40f8a434391511df081bdc9def4451223a83 ;;  # 2026-12-28
  1.21.10) FORGE=60.1.18; forge_sha1=95051482e9e500fc28a20a22c302e569b44d9d82 ;;  # 2026-12-27
  1.21.11) FORGE=61.2.6; forge_sha1=fb64edda26b4bb58b6d2aac5c874c23f78db17e3 ;;  # 2026-12-26
  26.1) FORGE=62.0.9; forge_sha1=c056b14c0f11226a0b6a03ed5e27452310353404 ;;
esac
FORGE_INSTALLER="https://maven.minecraftforge.net/net/minecraftforge/forge/$mc-${FORGE:-none}/forge-$mc-${FORGE:-none}-installer.jar|${forge_sha1:-}"
FABRIC_INSTALLER="https://maven.fabricmc.net/net/fabricmc/fabric-installer/1.1.2/fabric-installer-1.1.2.jar|74685b5a0178c4dabd4be741a276d35c59b5ec96"
FABRIC_LOADER=0.20.1
FABRIC_API="https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.166.2+26.3/fabric-api-0.166.2+26.3.jar|65636253571429971f25f5619692e6c1a6362028"
FABRIC_GAMETEST=6.0.12+131f8d475d  # the module version of FABRIC_API
FLK="https://maven.fabricmc.net/net/fabricmc/fabric-language-kotlin/1.14.2+kotlin.2.4.21/fabric-language-kotlin-1.14.2+kotlin.2.4.21.jar|f1d4ab6ecd54d9782521333a87eb50724ecb03e0"
# Verified 2026-12-11: newest Mod Menu release for 26.3 on Modrinth; SHA-1 equal on Modrinth and TerraformersMC's Maven.
MODMENU="https://maven.terraformersmc.com/releases/com/terraformersmc/modmenu/21.0.3/modmenu-21.0.3.jar|fbab367242194b331a0b143e668a4bd6a0e30278"

get() { # get "url|sha1" -> prints the local path
  local url="${1%|*}" sha1="${1#*|}" file
  file="$downloads/$(basename "${url//%2B/+}")"
  if [ ! -f "$file" ] || [ "$(sha1sum "$file" | cut -d' ' -f1)" != "$sha1" ]; then
    curl -sSfL -A unified-tests -o "$file.part" "$url"
    [ "$(sha1sum "$file.part" | cut -d' ' -f1)" = "$sha1" ] || { echo "SHA-1 mismatch: $url" >&2; rm -f "$file.part"; exit 1; }
    mv "$file.part" "$file"
  fi
  echo "$file"
}

one() { # one <glob>: the single file matching, or fail
  local files=($1)
  [ ${#files[@]} -eq 1 ] && [ -f "${files[0]}" ] || { echo "expected one file for $1, found ${#files[@]}" >&2; exit 2; }
  echo "${files[0]}"
}

instance() { if [ "$mc" = 26.3 ]; then echo "$here/run/settings-$1"; else echo "$here/run/settings-$1-$mc"; fi; }

install() {
  local loader="$1" dir; dir="$(instance "$loader")"
  mkdir -p "$dir"
  [ -f "$dir/launcher_profiles.json" ] || echo '{"profiles":{}}' > "$dir/launcher_profiles.json"
  case "$loader" in
    neoforge) (cd "$downloads" && "$java" -jar "$(get "$NEOFORGE_INSTALLER")" --install-client "$dir") ;;
    forge) (cd "$downloads" && "$java" -jar "$(get "$FORGE_INSTALLER")" --installClient "$dir") ;;
    fabric) "$java" -jar "$(get "$FABRIC_INSTALLER")" client -dir "$dir" -mcversion "$mc" -loader "$FABRIC_LOADER" -noprofile ;;
    *) echo "unknown loader $loader" >&2; exit 2 ;;
  esac
}

install_server() { # for :tests:server-runtime's NeoForgeDedicated and ForgeDedicated; never starts a server
  local dir="$here/run/server-$1"; [ "$mc" = 26.3 ] || dir+="-$mc"
  mkdir -p "$dir"; cd "$dir"
  case "$1" in
    neoforge) "$java" -jar "$(get "$NEOFORGE_INSTALLER")" --install-server . ;;
    forge) "$java" -jar "$(get "$FORGE_INSTALLER")" --installServer . ;;
    *) echo "unknown loader $1" >&2; exit 2 ;;
  esac
}

seed() { # seed <dir>: fresh options and an existing Settings configuration
  local dir="$1"
  rm -rf "$dir/mods" "$dir/crash-reports" "$dir/config/unified_settings" "$dir/unified_settings_neoforge_test-report.txt"
  mkdir -p "$dir/mods" "$dir/config/unified_settings"
  printf '{\n  "schemaVersion": 1,\n  "opening_behavior": "last_feature",\n  "last_module": "%s",\n  "last_feature": "%s",\n  "experimental_features_enabled": true,\n  "x_future_key": "kept"\n}\n' \
    "$2" "$3" > "$dir/config/unified_settings/config.json"
}

dns_agent() { # Fast IP Ping counts reverse lookups with a resolver that a Java agent brings in before the game starts
  agent="$root/client/fabric/build$port/test-libs/dnsprobe.jar"
  [ -f "$agent" ] || { echo "build :client:fabric:dnsprobeJar for this target first" >&2; exit 2; }
}

# As the Gradle runs: the test module's network synchronizer gives up on a busy computer before 26.1.
sync=(); case "$mc" in 1.*) sync=(--jvm-arg=-Dfabric.client.gametest.disableNetworkSynchronizer=true) ;; esac

# forge_game <scenario>: one shared client game test (unified.qol.dev.CoreGameTest, or OptimizationsGameTest for
# fastipping and fastquit) on the packaged Forge game (every target; Forge has no 1.21.2), from client/forge/src/gameTest. Build :tests:neoforge-gametest:contents, then -p client/forge jar gameTestJar.
forge_game() {
  local scenario="$1" base dir code=0 entry=unified.qol.dev.CoreGameTest property=qol_unified.dev.scenario probe=()
  local port=; [ "$mc" = 26.3 ] || port="/$mc"
  base="$(instance forge)"
  case "$scenario" in fastipping|fastquit)
    entry=unified.optimizations.gametest.OptimizationsGameTest property=unified_optimizations.test.scenario ;;
  # RV4: viewers-jei (1.21.1, the only official Forge build with the search API) and viewers-none.
  viewers-*) entry=unified.viewers.ViewersGameTest property=unified.viewers.run ;; esac
  if [ "$scenario" = fastipping ]; then dns_agent; probe=("--jvm-arg=-javaagent:$agent"); fi
  case "$mc" in 26.4.1|26.4|26.3|26.2|26.1.2|26.1.1|26.1|1.21.11|1.21.10|1.21.9|1.21.8|1.21.7|1.21.6|1.21.5|1.21.4|1.21.3|1.21.1|1.21) ;; *) echo "no Forge game scenarios for Minecraft $mc" >&2; exit 2 ;; esac
  [ -d "$base/versions" ] || { echo "run 'install forge' first" >&2; exit 2; }
  dir="$here/run/run-gametest-forge${port:+-$mc}/run-gametest-${scenario%restart}"
  case "$scenario" in *restart) ;; *) rm -rf "$dir" ;; esac
  rm -rf "$dir/evidence"; mkdir -p "$dir/mods" "$dir/config" "$dir/evidence"
  for d in versions libraries; do ln -sfn "$base/$d" "$dir/$d"; done
  printf 'onboardAccessibility:false\nshowSubtitles:true\n' > "$dir/options.txt"
  printf 'earlyWindowControl = false\nversionCheck = false\n' > "$dir/config/fml.toml"
  rm -f "$dir"/mods/*.jar
  cp "$(one "$root/client/forge/build$port/test-libs/forge-gametest-*.jar")" \
    "$(one "$root/client/forge/build$port/libs/unified-client-*-forge.jar")" "$dir/mods/" || return 1 # never launch without them
  # The case name tells the viewer scenario what to expect; the official JARs are pinned test mods.
  local case="FORGE-$scenario"
  case "$scenario" in
    viewers-none) case=RV3-NONE ;;
    viewers-*) case="RV4-$(tr '[:lower:]' '[:upper:]' <<< "${scenario#viewers-}")"
      python3 "$root/tests/acceptance/compat_mods.py" "${scenario#viewers-}-forge" "$mc" "$dir/mods" || return 1 ;; esac
  python3 -I "$here/mclaunch.py" --instance "$dir" --version "$mc-forge-$FORGE" --java "$java" --username UnifiedTest \
    --asset-cache "$asset_cache" --timeout 600 --kwin-output "${UNIFIED_TEST_OUTPUT:-HDMI-A-1}" \
    --env ALSOFT_DRIVERS=null --env "UNIFIED_ACCEPTANCE_PROFILE=$dir/evidence" --env CI=true \
    --jvm-arg=-Dfabric.client.gametest=true "--jvm-arg=-Dunified.test.entry=$entry" "${probe[@]}" "${sync[@]}" \
    "--jvm-arg=-D$property=$scenario" "--jvm-arg=-Dunified.acceptance.case=$case" || code=$?
  cat "$dir/evidence/verdict.txt" 2>/dev/null || echo "(no verdict)"
  [ "$code" = 0 ] && grep -qx "$case PASS" "$dir/evidence/verdict.txt"
}

# neoforge_game <scenario>: the same scenarios on the installed NeoForge game with the packaged client. Some mods name
# lambdas of the installed game that the development game does not have (Architectury, so REI, on 1.21.11). Build
# collectJars :tests:neoforge-gametest:jar :client:fabric:dnsprobeJar. The 1.21 game needs a newer MixinExtras: not here.
neoforge_game() {
  local scenario="$1" base dir code=0 entry=unified.qol.dev.CoreGameTest property=qol_unified.dev.scenario value probe=()
  local port= suffix=; [ "$mc" = 26.3 ] || port="/$mc"
  case "$mc" in 1.21) echo "the packaged NeoForge game scenarios do not cover 1.21" >&2; exit 2 ;; 1.*) suffix=-neoforge ;; esac
  base="$(instance neoforge)"; value="$scenario"
  case "$scenario" in
    fastipping|fastquit) entry=unified.optimizations.gametest.OptimizationsGameTest property=unified_optimizations.test.scenario ;;
    viewers-*) entry=unified.viewers.ViewersGameTest property=unified.viewers.run value=viewers ;; esac
  if [ "$scenario" = fastipping ]; then dns_agent; probe=("--jvm-arg=-javaagent:$agent"); fi
  [ -d "$base/versions" ] || { echo "run 'install neoforge' first" >&2; exit 2; }
  dir="$here/run/run-gametest-neoforge${port:+-$mc}/run-gametest-${scenario%restart}"
  case "$scenario" in *restart) ;; *) rm -rf "$dir" ;; esac
  rm -rf "$dir/evidence"; mkdir -p "$dir/mods" "$dir/config" "$dir/evidence"
  for d in versions libraries; do ln -sfn "$base/$d" "$dir/$d"; done
  printf 'onboardAccessibility:false\nshowSubtitles:true\n' > "$dir/options.txt"
  printf 'earlyWindowControl = false\nversionCheck = false\n' > "$dir/config/fml.toml"
  rm -f "$dir"/mods/*.jar
  cp "$(one "$(module_build neoforge-gametest)/libs/neoforge-gametest-*.jar")" \
    "$(one "$dist/unified-client-*$suffix.jar")" "$dir/mods/" || return 1
  local case="NEOFORGE-$scenario"
  case "$scenario" in
    viewers-none) case=RV3-NONE ;;
    viewers-*) case="RV4-$(tr '[:lower:]' '[:upper:]' <<< "${scenario#viewers-}")"
      printf 'showLoadWarnings = false\n' > "$dir/config/neoforge-client.toml" # as in the development viewer runs
      python3 "$root/tests/acceptance/compat_mods.py" "${scenario#viewers-}-neoforge" "$mc" "$dir/mods" || return 1 ;; esac
  python3 -I "$here/mclaunch.py" --instance "$dir" --version "neoforge-$NEOFORGE" --java "$java" --username UnifiedTest \
    --asset-cache "$asset_cache" --timeout 600 --kwin-output "${UNIFIED_TEST_OUTPUT:-HDMI-A-1}" \
    --env ALSOFT_DRIVERS=null --env "UNIFIED_ACCEPTANCE_PROFILE=$dir/evidence" --env CI=true \
    --jvm-arg=-Dfabric.client.gametest=true "--jvm-arg=-Dunified.test.entry=$entry" "${probe[@]}" "${sync[@]}" \
    "--jvm-arg=-D$property=$value" "--jvm-arg=-Dunified.acceptance.case=$case" || code=$?
  cat "$dir/evidence/verdict.txt" 2>/dev/null || echo "(no verdict)"
  [ "$code" = 0 ] && grep -qx "$case PASS" "$dir/evidence/verdict.txt"
}

# fabric_game <scenario>: a tests/server-runtime scenario (ServerRuntimeGameTest) in single player on the installed game.
fabric_game() {
  local scenario="$1" base dir code=0 window=background-window window_dir= window_mod suffix=
  case "$scenario" in Sa3Storage|Sa2Fabric) ;; *) echo "unknown Fabric game scenario $scenario" >&2; exit 2 ;; esac
  case "$mc" in 1.*) suffix=-fabric window=background-window-glfw window_dir=fabric-names ;; 26.1*|26.2) window=background-window-glfw ;; esac
  base="$(instance fabric)"
  [ -d "$base/versions/fabric-loader-$FABRIC_LOADER-$mc" ] || { echo "run 'install fabric' first" >&2; exit 2; }
  dir="$here/run/run-gametest-fabric-$mc/run-gametest-$scenario"
  rm -rf "$dir"; mkdir -p "$dir/mods"
  for d in versions libraries; do ln -sfn "$base/$d" "$dir/$d"; done
  printf 'onboardAccessibility:false\nshowSubtitles:true\n' > "$dir/options.txt"
  cp "${CLIENT_JAR:-$(one "$dist/unified-client-*$suffix.jar")}" "$(module_build server-runtime)"/installed-mods/*.jar "$dir/mods/" || return 1
  window_mod="$(one "$root/tests/$window/build/${window_dir:-libs}/$window-*.jar")" || return 1 # never a window that could take focus
  (cd "$dir/mods" && sha256sum -- *.jar)
  python3 -I "$here/mclaunch.py" --instance "$dir" --version "fabric-loader-$FABRIC_LOADER-$mc" --java "$java" \
    --username UnifiedTest --asset-cache "$asset_cache" --timeout 300 --kwin-output "${UNIFIED_TEST_OUTPUT:-HDMI-A-1}" \
    --background-mod "$window_mod" --jvm-arg=-Djava.awt.headless=true "${sync[@]}" \
    --jvm-arg=-Dfabric.client.gametest --jvm-arg=-Dfabric.client.gametest.modid=unified_server_runtime_test \
    "--jvm-arg=-Dunified_server.test.scenario=$scenario" || code=$?
  grep -hE 'SA2 .* FAIL |storage token|failed checks' "$dir/logs/latest.log" | cut -c1-240 | head -8 || true
  echo "--- checks passed: $(grep -cE 'SA2 .* PASS ' "$dir/logs/latest.log")"
  [ "$code" = 0 ] && grep -qF "[server-runtime] $scenario passed" "$dir/logs/latest.log"
}

start() {
  local loader="$1" scenario="$2" dir version timeout=300; dir="$(instance "$loader")"
  case "$loader/$scenario" in forge/game-*) forge_game "${scenario#game-}"; return ;;
    neoforge/game-*) neoforge_game "${scenario#game-}"; return ;;
    fabric/game-*) fabric_game "${scenario#game-}"; return ;; esac
  [ -d "$dir/versions" ] || { echo "run 'install $loader' first" >&2; exit 2; }
  local suffix=; case "$mc" in 1.*) suffix="-$loader" ;; esac  # no universal JAR where Minecraft is obfuscated
  local client_jar="$dist/unified-client-*$suffix.jar" expected="$client_version"
  if [ "$scenario" = preview ]; then client_jar="$root/build/preview/unified-client-*-preview.jar"; expected+="+preview"; fi
  local jvm=("-Dunified_client.test.version=$expected")
  case "$scenario" in old|legacy) [ -d "$legacy_dir" ] || { echo "set LEGACY_DIR to the former JARs" >&2; exit 2; } ;; esac
  case "$loader" in
    neoforge)
      version="neoforge-$NEOFORGE"
      seed "$dir" unified_settings_neoforge_test alpha
      printf 'onboardAccessibility:false\n' > "$dir/options.txt"
      # The early loading window is not the game's own: the test window's focus rule does not cover it.
      printf 'earlyWindowControl = false\nversionCheck = false\n' > "$dir/config/fml.toml"
      cp "$(one "$(module_build settings-neoforge-runtime)/libs/settings-neoforge-runtime-*.jar")" \
        "$(one "$client_jar")" "$dir/mods/"
      [ "$scenario" = legacy ] && cp "$(one "$legacy_dir/unified-settings-neoforge-*.jar")" "$dir/mods/"
      case "$scenario" in with-kotlin|legacy) cp "$(get "$KFF")" "$dir/mods/" ;; esac
      [ "$scenario" != with-server ] || cp "$(one "$dist/server/unified-server-*-neoforge.jar")" "$dir/mods/"
      ;;
    forge) # the separate Forge JAR of client/forge (ForgeGradle build of its own)
      version="$mc-forge-$FORGE"
      rm -f "$dir/unified_settings_forge_test-report.txt"
      seed "$dir" unified_settings_forge_test alpha
      printf 'onboardAccessibility:false\n' > "$dir/options.txt"
      printf 'earlyWindowControl = false\nversionCheck = false\n' > "$dir/config/fml.toml"
      cp "$(one "$root/client/forge/build$([ "$mc" = 26.3 ] || echo "/$mc")/libs/settings-forge-runtime-*.jar")" \
        "$(one "$root/client/forge/build$([ "$mc" = 26.3 ] || echo "/$mc")/libs/unified-client-*-forge.jar")" "$dir/mods/"
      [ "$scenario" != with-server ] || cp "$(one "$dist/forge/unified-server-*-forge.jar")" "$dir/mods/"
      [ "$scenario" != with-mixinextras ] || python3 -I "$here/neighbour_mod.py" "$dir/mods"
      ;;
    fabric)
      version="fabric-loader-$FABRIC_LOADER-26.3"
      seed "$dir" qol_unified zoom
      rm -rf "$dir/config/qol_unified" "$dir/config/unified_optimizations"
      if [ "$scenario" = upgrade ] || [ "$scenario" = old ]; then
        mkdir -p "$dir/config/qol_unified" "$dir/config/unified_optimizations"
        printf '{\n  "schemaVersion": 1,\n  "features": {\n    "zoom": {"enabled": false},\n    "chat_heads": {"enabled": false},\n    "food_hud": {"enabled": true}\n  },\n  "x_upgrade_key": "kept"\n}\n' \
          > "$dir/config/qol_unified/config.json"
        printf '{\n  "schemaVersion": 1,\n  "features": {\n    "fast_quit": {"enabled": false}\n  },\n  "x_upgrade_key": "kept"\n}\n' \
          > "$dir/config/unified_optimizations/config.json"
      fi
      # As tests/settings-runtime seeds it: the former QoL key bound to K, to test its migration.
      printf 'version:5023\nkey_key.qol_unified.open_settings:key.keyboard.k\nonboardAccessibility:false\n' > "$dir/options.txt"
      rm -rf "$dir/saves"
      if [ "$scenario" = old ]; then
        cp "$(one "$legacy_dir/unified-qol-*.jar")" "$(one "$legacy_dir/unified-optimizations-*.jar")" \
          "$(one "$legacy_dir/settings-runtime-*.jar")" "$dir/mods/"
        jvm+=(-Dunified_settings.test.scenario=Both
          -Dunified_settings.test.libraryVersion="$(unzip -p "$(one "$legacy_dir/unified-settings-[0-9]*.jar")" fabric.mod.json \
            | sed -n 's/.*"version" *: *"\([^"]*\)".*/\1/p' | head -n 1)")
      else
        cp "$(one "$client_jar")" "$(one "$root/tests/settings-runtime/build/libs/settings-runtime-*.jar")" "$dir/mods/"
        jvm+=(-Dunified_settings.test.scenario=Client)
        [ "$scenario" = legacy ] && cp "$(one "$legacy_dir/unified-qol-*.jar")" "$dir/mods/"
      fi
      [ "$scenario" = no-fabric-api ] || cp "$(get "$FABRIC_API")" "$dir/mods/"
      local gametest; gametest="$(one "$HOME/.gradle/caches/modules-2/files-2.1/net.fabricmc.fabric-api/fabric-client-gametest-api-v1/$FABRIC_GAMETEST/*/fabric-client-gametest-api-v1-$FABRIC_GAMETEST.jar")" || return 1
      cp "$gametest" "$dir/mods/"
      case "$scenario" in with-kotlin|old|legacy) cp "$(get "$FLK")" "$dir/mods/" ;; esac
      rm -f "$dir/config/modmenu.json"
      if [ "$scenario" = with-modmenu ]; then
        cp "$(get "$MODMENU")" "$dir/mods/"
        printf '{\n  "update_checker": false\n}\n' > "$dir/config/modmenu.json"  # no network from the test
      fi
      jvm+=(-Dfabric.client.gametest -Dfabric.client.gametest.modid=unified_settings_runtime_test)
      ;;
    *) echo "unknown loader $loader" >&2; exit 2 ;;
  esac
  case "$scenario" in no-fabric-api|legacy) timeout=90 ;; esac  # the loader's error screen waits
  local args=()
  for a in "${jvm[@]}"; do args+=("--jvm-arg=$a"); done
  local output="${UNIFIED_TEST_OUTPUT:-${GAME_OUTPUT:-HDMI-A-1}}"
  if [ "$output" != none ] && command -v qdbus6 >/dev/null && [ -n "${WAYLAND_DISPLAY:-}" ]; then
    args+=(--kwin-output "$output")
  fi
  local code=0
  python3 -I "$here/mclaunch.py" --instance "$dir" --version "$version" --java "$java" --username UnifiedTest \
    --asset-cache "$asset_cache" --timeout "$timeout" "${args[@]}" || code=$?
  echo "--- $loader/$scenario: mods: $(ls "$dir/mods" | tr '\n' ' ')"
  echo "--- config after the run:"
  for f in "$dir"/config/unified_settings/config.json "$dir"/config/qol_unified/config.json \
    "$dir"/config/unified_optimizations/config.json; do [ -f "$f" ] && { echo "# ${f#$dir/}"; cat "$f"; }; done
  grep -hE 'features active|optimizations active|Unified initialized|Incompatible mods|is incompatible with|requires|Remove the old' \
    "$dir/logs/latest.log" 2>/dev/null | cut -c1-240 | head -8
  case "$loader/$scenario" in
    fabric/no-fabric-api)
      grep -hE 'fabric-api|Install fabric' "$dir/logs/latest.log" | head -3
      [ "$code" = 124 ] && grep -qE "requires .*fabric-api|Install fabric-api" "$dir/logs/latest.log" ;;
    fabric/legacy)
      grep -hiE 'incompatib|breaks' "$dir/logs/latest.log" | head -5
      [ "$code" = 124 ] && grep -qi 'incompatible' "$dir/logs/latest.log" \
        && ! grep -q 'Unified initialized' "$dir/logs/latest.log" ;;
    neoforge/legacy)
      grep -hiE 'incompatible|Remove the old' "$dir/logs/latest.log" | head -5
      [ ! -f "$dir/unified_settings_neoforge_test-report.txt" ] && grep -qi 'incompatible' "$dir/logs/latest.log" ;;
    neoforge/*)
      local report="$dir/unified_settings_neoforge_test-report.txt" kff=false
      cat "$report" 2>/dev/null || echo "(no report)"
      [ "$scenario" = with-kotlin ] && kff=true
      [ "$code" = 0 ] && grep -qx 'verdict=PASS' "$report" && grep -qx 'shutdown=clean' "$report" \
        && grep -qx "kff.loaded=$kff" "$report" && grep -qx "kotlin.present=$kff" "$report" ;;
    forge/*)
      local report="$dir/unified_settings_forge_test-report.txt"
      cat "$report" 2>/dev/null || echo "(no report)"
      [ "$code" = 0 ] && grep -qx 'verdict=PASS' "$report" && grep -qx 'shutdown=clean' "$report" ;;
    fabric/*)
      grep -h 'settings-runtime\]' "$dir/logs/latest.log" || true
      local kotlin_mods; kotlin_mods="$(grep -cE '^\s+(- |\|-- )(fabric-language-kotlin|org_jetbrains_kotlin)' "$dir/logs/latest.log" || true)"
      echo "--- Kotlin mods loaded: $kotlin_mods"
      [ "$code" = 0 ] && grep -qE '\[settings-runtime\] (Both|Client) passed' "$dir/logs/latest.log" || return 1
      local modmenu; modmenu="$(grep -cE '^\s+(- |\|-- )modmenu ' "$dir/logs/latest.log" || true)"
      echo "--- Mod Menu loaded: $modmenu"
      if [ "$scenario" = with-modmenu ]; then
        [ "$modmenu" = 1 ] && ! grep -qiE 'modmenu.*(error|exception)|unified_client.*modmenu.*fail' "$dir/logs/latest.log" \
          || return 1
      else
        [ "$modmenu" = 0 ] || return 1
      fi
      case "$scenario" in
        with-kotlin|old) [ "$kotlin_mods" -gt 0 ] ;;
        *) [ "$kotlin_mods" = 0 ] && ! ls "$dir/mods" | grep -qi kotlin ;;
      esac ;;
  esac
}

[ "$mc" = 26.3 ] || [ "${2:-}" != fabric ] || [ "$1" = install ] || [[ "${3:-}" == game-* ]] || { echo "the Fabric scenarios are 26.3 only" >&2; exit 2; }
case "${1:-}" in
  install) install "${2:?loader}" ;;
  server) install_server "${2:?loader}" ;;
  start)
    if start "${2:?loader}" "${3:-client}"; then echo "RESULT PASS"; else echo "RESULT FAIL"; exit 1; fi ;;
  *) sed -n '2,30p' "$0"; exit 2 ;;
esac
