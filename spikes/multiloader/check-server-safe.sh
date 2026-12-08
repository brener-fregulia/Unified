#!/usr/bin/env bash
# Static dedicated-server check for the MDA1a spike (no server is started, so no EULA is involved): the classes a
# dedicated server loads (side-independent entry points, platform, shared common code) must not reference
# net/minecraft/client or loader client APIs. Run after `../../gradlew -p spikes/multiloader build`.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
javap="${JAVA_HOME:-/usr/lib/jvm/java-25-openjdk}/bin/javap"
status=0
for loader in fabric neoforge; do
  jar=$(ls "$here/$loader"/build/libs/*.jar)
  case "$loader" in
    fabric) entry="unified.mlspike.fabric.MlSpikeFabric unified.mlspike.fabric.FabricPlatform" ;;
    neoforge) entry="unified.mlspike.neoforge.MlSpikeNeoForge unified.mlspike.neoforge.NeoForgePlatform" ;;
  esac
  for cls in $entry unified.mlspike.SpikeCommon unified.mlspike.SpikePlatform unified.mlspike.plain.FeatureFlags; do
    refs=$("$javap" -v -cp "$jar" "$cls" | grep -oE 'net/minecraft/client/[A-Za-z/$]+|net/fabricmc/fabric/api/client[A-Za-z/$.]*|net/neoforged/neoforge/client/[A-Za-z/$]+' | sort -u || true)
    if [ -n "$refs" ]; then echo "FAIL $loader $cls -> $refs"; status=1; else echo "ok   $loader $cls"; fi
  done
done
exit $status
