#!/usr/bin/env bash
# R0.1 universal-JAR runs (development only; see README.md). Reuses the packaged installs of ../packaged/run.sh.
#
#   universal/run.sh start fabric|neoforge [scenario] [variant]
#
# Scenarios: client (default; the universal client JAR alone), both (client + universal server JAR: integrated-client
# coexistence), no-fabric-api (Fabric: client JAR without Fabric API, must stop at the loader's dependency screen).
# Variant: universal (default) or single (the same content packaged for one loader only, for comparison).
#
# Every artifact is copied from build/ unchanged; its SHA-256 is printed before the copy and checked again inside
# mods/ right before the launch, so the same physical file is what both loaders run. No world is opened; no
# dedicated server is started (EULA); nothing touches ~/.minecraft or a launcher profile.
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
packaged="$here/../packaged"
java_home="${JAVA_HOME:-/usr/lib/jvm/java-25-openjdk}"
java="$java_home/bin/java"
asset_cache="${ASSET_CACHE:-$HOME/.gradle/caches/neoformruntime/assets}"
NEOFORGE=26.3.0.119
FABRIC_LOADER=0.20.1
fabric_api="$packaged/run/downloads/fabric-api-0.166.2+26.3.jar"

client_jar() {
  case "$1" in
    universal) echo "$here/client/build/libs/unified-uspike-client-0.0.0-r01.jar" ;;
    single) echo "$here/client/build/compare/unified-uspike-client-$2-only-0.0.0-r01.jar" ;;
  esac
}
server_jar="$here/server/build/libs/unified-uspike-server-0.0.0-r01.jar"

put() { # put <file> <mods dir>: copy unchanged, check SHA-256 before and after
  local src="$1" dest="$2/$(basename "$1")" before after
  before="$(sha256sum "$src" | cut -d' ' -f1)"
  cp "$src" "$dest"
  after="$(sha256sum "$dest" | cut -d' ' -f1)"
  [ "$before" = "$after" ] || { echo "SHA-256 changed while copying $src" >&2; exit 1; }
  echo "sha256 $after $(basename "$src")"
}

start() {
  local loader="$1" scenario="${2:-client}" variant="${3:-universal}" dir version
  dir="$packaged/run/$loader"
  [ -d "$dir/versions" ] || { echo "run '../packaged/run.sh install $loader' first" >&2; exit 2; }
  rm -rf "$dir/mods" "$dir"/unified_u*-report.txt "$dir/crash-reports"
  mkdir -p "$dir/mods"
  case "$scenario" in
    client|no-fabric-api) put "$(client_jar "$variant" "$loader")" "$dir/mods" ;;
    both) put "$(client_jar "$variant" "$loader")" "$dir/mods"; put "$server_jar" "$dir/mods" ;;
    *) echo "unknown scenario $scenario" >&2; exit 2 ;;
  esac
  case "$loader" in
    neoforge) version="neoforge-$NEOFORGE" ;;
    fabric)
      version="fabric-loader-$FABRIC_LOADER-26.3"
      [ "$scenario" = no-fabric-api ] || cp "$fabric_api" "$dir/mods/"
      ;;
  esac
  # Re-check the exact files the loader will read.
  (cd "$dir/mods" && sha256sum unified-uspike-*.jar | sed 's/^/mods: /')
  local timeout=300 args=(--jvm-arg=-Dunified_uspike.autoExit=true)
  [ "$scenario" = no-fabric-api ] && timeout=90
  local output="${GAME_OUTPUT:-HDMI-A-1}"
  if [ "$output" != none ] && command -v qdbus6 >/dev/null && [ -n "${WAYLAND_DISPLAY:-}" ]; then
    args+=(--kwin-output "$output")
  fi
  local t0 t1
  t0=$(date +%s%N)
  python3 -I "$here/../../../tests/packaged/mclaunch.py" --instance "$dir" --version "$version" --java "$java" \
    --asset-cache "$asset_cache" --timeout "$timeout" "${args[@]}" || true
  t1=$(date +%s%N)
  echo "--- $loader/$scenario/$variant: wall $(( (t1 - t0) / 1000000 )) ms; mods: $(ls "$dir/mods" | tr '\n' ' ')"
  for r in "$dir"/unified_u*-report.txt; do
    [ -f "$r" ] && { echo "### $(basename "$r")"; cat "$r"; }
  done
  ls "$dir"/unified_u*-report.txt >/dev/null 2>&1 || echo "(no spike report)"
}

case "${1:-}" in
  start) start "${2:?loader}" "${3:-client}" "${4:-universal}" ;;
  *) sed -n '2,12p' "$0"; exit 2 ;;
esac
