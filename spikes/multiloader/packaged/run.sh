#!/usr/bin/env bash
# MDA1b production-style runs of the multi-loader spike (development only; see ../README.md).
#
#   packaged/run.sh install neoforge|fabric     official installer into packaged/run/<loader>/ (headless)
#   packaged/run.sh start neoforge|fabric [scenario]
#
# Scenarios: normal (default), selftest (deliberately broken Mixins must be detected), no-kotlin (the Kotlin
# runtime mod is left out: the loader must refuse with a dependency message), flk-latest (Fabric only: the newest
# Fabric Language Kotlin instead of the pinned one).
#
# Every instance is a separate game directory under packaged/run/ (ignored by Git); nothing touches ~/.minecraft
# or any launcher. On KDE Plasma (Wayland) the game window is kept on GAME_OUTPUT (default HDMI-A-1, the
# secondary monitor of the development desktop) and never keeps keyboard focus. Installers run headless and accept no licence. Clients run in offline mode, close themselves on
# the title screen and never open a world. Build the JARs first: ../../gradlew -p spikes/multiloader build
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
spike="$(dirname "$here")"
java_home="${JAVA_HOME:-/usr/lib/jvm/java-25-openjdk}"
java="$java_home/bin/java"
downloads="$here/run/downloads"
asset_cache="${ASSET_CACHE:-$HOME/.gradle/caches/neoformruntime/assets}"
mkdir -p "$downloads"

# Exact artifacts, verified 2026-12-08 (SHA-1 from the publishing repository or Modrinth).
NEOFORGE=26.3.0.119
NEOFORGE_INSTALLER="https://maven.neoforged.net/releases/net/neoforged/neoforge/$NEOFORGE/neoforge-$NEOFORGE-installer.jar|088eb0a44f7644ad86fd65a35f30e1c9ad27723d"
KFF="https://cdn.modrinth.com/data/ordsPcFz/versions/sGsRJU5e/kotlinforforge-6.5.0-all.jar|8867046d743652ffa9511af1476628b11727e440"
FABRIC_INSTALLER="https://maven.fabricmc.net/net/fabricmc/fabric-installer/1.1.2/fabric-installer-1.1.2.jar|74685b5a0178c4dabd4be741a276d35c59b5ec96"
FABRIC_LOADER=0.20.1
FABRIC_API="https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.166.2+26.3/fabric-api-0.166.2+26.3.jar|65636253571429971f25f5619692e6c1a6362028"
FLK="https://maven.fabricmc.net/net/fabricmc/fabric-language-kotlin/1.14.2+kotlin.2.4.21/fabric-language-kotlin-1.14.2+kotlin.2.4.21.jar|f1d4ab6ecd54d9782521333a87eb50724ecb03e0"
FLK_LATEST="https://cdn.modrinth.com/data/Ha28R6CL/versions/5gm6MHc3/fabric-language-kotlin-1.14.4%2Bkotlin.2.5.0.jar|0f6486d270a42d8004139b593fee2367756a3b2b"

get() { # get "url|sha1" -> prints the local path
  local url="${1%|*}" sha1="${1#*|}" file
  file="$downloads/$(basename "${url//%2B/+}")"
  if [ ! -f "$file" ] || [ "$(sha1sum "$file" | cut -d' ' -f1)" != "$sha1" ]; then
    curl -sSfL -A unified-mlspike -o "$file.part" "$url"
    [ "$(sha1sum "$file.part" | cut -d' ' -f1)" = "$sha1" ] || { echo "SHA-1 mismatch: $url" >&2; rm -f "$file.part"; exit 1; }
    mv "$file.part" "$file"
  fi
  echo "$file"
}

instance() { echo "$here/run/$1"; }

install() {
  local loader="$1" dir; dir="$(instance "$loader")"
  mkdir -p "$dir"
  # Both installers expect a launcher profile file in the target directory; an empty one is enough.
  [ -f "$dir/launcher_profiles.json" ] || echo '{"profiles":{}}' > "$dir/launcher_profiles.json"
  case "$loader" in
    neoforge) (cd "$downloads" && "$java" -jar "$(get "$NEOFORGE_INSTALLER")" --install-client "$dir") ;;
    fabric) "$java" -jar "$(get "$FABRIC_INSTALLER")" client -dir "$dir" -mcversion 26.3 -loader "$FABRIC_LOADER" -noprofile ;;
    *) echo "unknown loader $loader" >&2; exit 2 ;;
  esac
  printf 'onboardAccessibility:false\n' > "$dir/options.txt"
}

start() {
  local loader="$1" scenario="${2:-normal}" dir version; dir="$(instance "$loader")"
  [ -d "$dir/versions" ] || { echo "run 'install $loader' first" >&2; exit 2; }
  rm -rf "$dir/mods" "$dir/unified_mlspike-report.txt" "$dir/crash-reports"
  mkdir -p "$dir/mods"
  local jvm=(-Dunified_mlspike.autoExit=true)
  case "$loader" in
    neoforge)
      version="neoforge-$NEOFORGE"
      cp "$spike"/neoforge/build/libs/neoforge-*.jar "$dir/mods/"
      [ "$scenario" = no-kotlin ] || cp "$(get "$KFF")" "$dir/mods/"
      # Unified Settings seam demo: a preferences file in today's (Fabric) format, plus a key from a future version
      # that must survive a write.
      mkdir -p "$dir/config/unified_settings"
      printf '{\n  "schemaVersion": 1,\n  "opening_behavior": "last_feature",\n  "last_module": "qol_unified",\n  "last_feature": "zoom",\n  "experimental_features_enabled": true,\n  "x_future_key": "kept"\n}\n' \
        > "$dir/config/unified_settings/config.json"
      ;;
    fabric)
      version="fabric-loader-$FABRIC_LOADER-26.3"
      cp "$spike"/fabric/build/libs/fabric-*.jar "$dir/mods/"
      cp "$(get "$FABRIC_API")" "$dir/mods/"
      case "$scenario" in
        no-kotlin) ;;
        flk-latest) cp "$(get "$FLK_LATEST")" "$dir/mods/" ;;
        *) cp "$(get "$FLK")" "$dir/mods/" ;;
      esac
      ;;
  esac
  [ "$scenario" = selftest ] && jvm+=(-Dunified_mlspike.mixinSelfTest=true)
  local timeout=300
  [ "$scenario" = no-kotlin ] && timeout=90  # the loader shows its error screen and waits; the timeout closes it
  local args=()
  for a in "${jvm[@]}"; do args+=("--jvm-arg=$a"); done
  # KDE Plasma on Wayland: keep the game window on the secondary monitor without taking focus (GAME_OUTPUT=none
  # disables it; any other value names the output, see `kscreen-doctor -o`).
  local output="${GAME_OUTPUT:-HDMI-A-1}"
  if [ "$output" != none ] && command -v qdbus6 >/dev/null && [ -n "${WAYLAND_DISPLAY:-}" ]; then
    args+=(--kwin-output "$output")
  fi
  python3 -I "$here/../../../tests/packaged/mclaunch.py" --instance "$dir" --version "$version" --java "$java" \
    --asset-cache "$asset_cache" --timeout "$timeout" "${args[@]}" || true
  echo "--- $loader/$scenario: mods: $(ls "$dir/mods" | tr '\n' ' ')"
  if [ -f "$dir/unified_mlspike-report.txt" ]; then cat "$dir/unified_mlspike-report.txt"; else echo "(no spike report)"; fi
}

case "${1:-}" in
  install) install "${2:?loader}" ;;
  start) start "${2:?loader}" "${3:-normal}" ;;
  *) sed -n '2,12p' "$0"; exit 2 ;;
esac
