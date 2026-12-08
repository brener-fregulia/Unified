#!/usr/bin/env bash
# Packaged-install runtime tests of Unified Settings (MDA1c; development only, never in CI).
#
#   tests/packaged/settings.sh install neoforge|fabric     official installer into tests/packaged/run/settings-<loader>/
#   tests/packaged/settings.sh start neoforge [nested|duplicate|no-kotlin]
#   tests/packaged/settings.sh start fabric [both|no-kotlin]
#
# neoforge: Kotlin for Forge 6.5.0 and the NeoForge runtime test mod, which nests unified-settings-neoforge with
#   JarJar as a NeoForge Unified mod will; "duplicate" also puts a second, standalone copy in mods/ (NeoForge must load
#   one); "no-kotlin" leaves Kotlin for Forge out (NeoForge must refuse with a dependency message). The test mod
#   writes unified_settings_neoforge_test-report.txt (see SettingsNeoForgeRuntimeTest).
# fabric: Fabric API, Fabric Language Kotlin, the production QoL and Optimizations JARs (Settings nested in both)
#   and the existing Fabric runtime game test (tests/settings-runtime, scenario Both), plus the
#   fabric-client-gametest-api-v1 module that production Fabric API does not ship (from the Gradle cache).
#
# Both start from an existing config/unified_settings/config.json in today's format, with an unknown key that must
# survive. Every instance is a separate game directory under tests/packaged/run/ (ignored by Git); nothing touches
# ~/.minecraft or a launcher. Installers run headless and accept no licence; clients run offline. On KDE Plasma
# (Wayland) the window goes to GAME_OUTPUT (default HDMI-A-1) without focus; GAME_OUTPUT=none disables that.
# Build first: ./gradlew :tests:settings-neoforge-runtime:jar :mods:qol:jar :mods:optimizations:jar \
#   :tests:settings-runtime:jar
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../.." && pwd)"
java_home="${JAVA_HOME:-/usr/lib/jvm/java-25-openjdk}"
java="$java_home/bin/java"
downloads="$here/run/downloads"
asset_cache="${ASSET_CACHE:-$HOME/.gradle/caches/neoformruntime/assets}"
mkdir -p "$downloads"
settings_version="$(sed -n 's/^mod_version=//p' "$root/libs/settings/gradle.properties")"

# Exact artifacts, verified 2026-12-08 (SHA-1 from the publishing repository or Modrinth), as in MDA1b.
NEOFORGE=26.3.0.119
NEOFORGE_INSTALLER="https://maven.neoforged.net/releases/net/neoforged/neoforge/$NEOFORGE/neoforge-$NEOFORGE-installer.jar|088eb0a44f7644ad86fd65a35f30e1c9ad27723d"
KFF="https://cdn.modrinth.com/data/ordsPcFz/versions/sGsRJU5e/kotlinforforge-6.5.0-all.jar|8867046d743652ffa9511af1476628b11727e440"
FABRIC_INSTALLER="https://maven.fabricmc.net/net/fabricmc/fabric-installer/1.1.2/fabric-installer-1.1.2.jar|74685b5a0178c4dabd4be741a276d35c59b5ec96"
FABRIC_LOADER=0.20.1
FABRIC_API="https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.166.2+26.3/fabric-api-0.166.2+26.3.jar|65636253571429971f25f5619692e6c1a6362028"
FLK="https://maven.fabricmc.net/net/fabricmc/fabric-language-kotlin/1.14.2+kotlin.2.4.21/fabric-language-kotlin-1.14.2+kotlin.2.4.21.jar|f1d4ab6ecd54d9782521333a87eb50724ecb03e0"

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

instance() { echo "$here/run/settings-$1"; }

install() {
  local loader="$1" dir; dir="$(instance "$loader")"
  mkdir -p "$dir"
  [ -f "$dir/launcher_profiles.json" ] || echo '{"profiles":{}}' > "$dir/launcher_profiles.json"
  case "$loader" in
    neoforge) (cd "$downloads" && "$java" -jar "$(get "$NEOFORGE_INSTALLER")" --install-client "$dir") ;;
    fabric) "$java" -jar "$(get "$FABRIC_INSTALLER")" client -dir "$dir" -mcversion 26.3 -loader "$FABRIC_LOADER" -noprofile ;;
    *) echo "unknown loader $loader" >&2; exit 2 ;;
  esac
}

seed() { # seed <dir>: fresh options and an existing Settings configuration
  local dir="$1"
  rm -rf "$dir/mods" "$dir/crash-reports" "$dir/config/unified_settings" "$dir/unified_settings_neoforge_test-report.txt"
  mkdir -p "$dir/mods" "$dir/config/unified_settings"
  printf '{\n  "schemaVersion": 1,\n  "opening_behavior": "last_feature",\n  "last_module": "%s",\n  "last_feature": "%s",\n  "experimental_features_enabled": true,\n  "x_future_key": "kept"\n}\n' \
    "$2" "$3" > "$dir/config/unified_settings/config.json"
}

start() {
  local loader="$1" scenario="$2" dir version timeout=300; dir="$(instance "$loader")"
  [ -d "$dir/versions" ] || { echo "run 'install $loader' first" >&2; exit 2; }
  local jvm=("-Dunified_settings.test.libraryVersion=$settings_version")
  case "$loader" in
    neoforge)
      version="neoforge-$NEOFORGE"
      seed "$dir" unified_settings_neoforge_test alpha
      printf 'onboardAccessibility:false\n' > "$dir/options.txt"
      cp "$(one "$root/tests/settings-neoforge-runtime/build/libs/settings-neoforge-runtime-*.jar")" "$dir/mods/"
      [ "$scenario" = duplicate ] && cp "$(one "$root/libs/settings/neoforge/build/libs/unified-settings-neoforge-*.jar")" "$dir/mods/"
      [ "$scenario" = no-kotlin ] || cp "$(get "$KFF")" "$dir/mods/"
      ;;
    fabric)
      version="fabric-loader-$FABRIC_LOADER-26.3"
      seed "$dir" qol_unified zoom
      # As tests/settings-runtime seeds it: the former QoL key bound to K, to test its migration.
      printf 'version:5023\nkey_key.qol_unified.open_settings:key.keyboard.k\nonboardAccessibility:false\n' > "$dir/options.txt"
      rm -rf "$dir/saves"
      cp "$(one "$root/mods/qol/build/libs/unified-qol-*.jar")" "$(one "$root/mods/optimizations/build/libs/unified-optimizations-*.jar")" \
        "$(one "$root/tests/settings-runtime/build/libs/settings-runtime-*.jar")" "$(get "$FABRIC_API")" "$dir/mods/"
      cp "$(one "$HOME/.gradle/caches/modules-2/files-2.1/net.fabricmc.fabric-api/fabric-client-gametest-api-v1/*/*/fabric-client-gametest-api-v1-*[0-9a-f].jar")" "$dir/mods/"
      [ "$scenario" = no-kotlin ] || cp "$(get "$FLK")" "$dir/mods/"
      jvm+=(-Dfabric.client.gametest -Dfabric.client.gametest.modid=unified_settings_runtime_test
        -Dunified_settings.test.scenario=Both)
      ;;
    *) echo "unknown loader $loader" >&2; exit 2 ;;
  esac
  [ "$scenario" = no-kotlin ] && timeout=90  # the loader's error screen waits; the timeout closes it
  local args=()
  for a in "${jvm[@]}"; do args+=("--jvm-arg=$a"); done
  local output="${GAME_OUTPUT:-HDMI-A-1}"
  if [ "$output" != none ] && command -v qdbus6 >/dev/null && [ -n "${WAYLAND_DISPLAY:-}" ]; then
    args+=(--kwin-output "$output")
  fi
  local code=0
  python3 -I "$here/mclaunch.py" --instance "$dir" --version "$version" --java "$java" --username UnifiedTest \
    --asset-cache "$asset_cache" --timeout "$timeout" "${args[@]}" || code=$?
  echo "--- $loader/$scenario: mods: $(ls "$dir/mods" | tr '\n' ' ')"
  echo "--- config after the run:"; cat "$dir/config/unified_settings/config.json"
  case "$loader/$scenario" in
    */no-kotlin)
      grep -hE 'requires (kotlinforforge|version .* of fabric-language-kotlin)|Install fabric-language-kotlin' \
        "$dir/logs/latest.log" | head -3
      [ "$code" = 124 ] ;;
    neoforge/*)
      cat "$dir/unified_settings_neoforge_test-report.txt" 2>/dev/null || echo "(no report)"
      [ "$code" = 0 ] && grep -qx 'verdict=PASS' "$dir/unified_settings_neoforge_test-report.txt" \
        && grep -qx 'shutdown=clean' "$dir/unified_settings_neoforge_test-report.txt" ;;
    fabric/*)
      grep -h 'settings-runtime\]' "$dir/logs/latest.log" || true
      [ "$code" = 0 ] && grep -q '\[settings-runtime\] Both passed' "$dir/logs/latest.log" ;;
  esac
}

case "${1:-}" in
  install) install "${2:?loader}" ;;
  start)
    if start "${2:?loader}" "${3:-$([ "${2}" = fabric ] && echo both || echo nested)}"; then echo "RESULT PASS"; else echo "RESULT FAIL"; exit 1; fi ;;
  *) sed -n '2,22p' "$0"; exit 2 ;;
esac
