#!/usr/bin/env bash
# Static checks of the two universal spike JARs (R0.1): entries, duplicates, foreign classes, client classes in the
# server JAR, descriptors, nested library, size and SHA-256. Prints a summary; exits non-zero on a failed check.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
fail=0
for jar in "$here/client/build/libs/unified-uspike-client-0.0.0-r01.jar" "$here/server/build/libs/unified-uspike-server-0.0.0-r01.jar"; do
  name="$(basename "$jar")"
  entries="$(unzip -Z1 "$jar")"
  echo "== $name: $(stat -c %s "$jar") bytes, $(grep -c '\.class$' <<<"$entries") classes, sha256 $(sha256sum "$jar" | cut -d' ' -f1)"
  dups="$(sort <<<"$entries" | uniq -d)"; [ -z "$dups" ] || { echo "FAIL duplicate entries: $dups"; fail=1; }
  foreign="$(grep -E '^(net/minecraft|com/mojang|net/fabricmc|net/neoforged|org/bukkit|io/papermc|kotlin|org/spongepowered)/' <<<"$entries" || true)"
  [ -z "$foreign" ] || { echo "FAIL platform classes copied in: $foreign"; fail=1; }
  echo "   descriptors: $(grep -E '^(fabric\.mod\.json|paper-plugin\.yml|plugin\.yml|META-INF/neoforge\.mods\.toml|META-INF/jarjar/metadata\.json|META-INF/mods\.toml)$' <<<"$entries" | tr '\n' ' ')"
  echo "   nested: $(grep '^META-INF/jars/.' <<<"$entries" | tr '\n' ' ')"
  echo "   mixin configs: $(grep -E '\.mixins\.json$' <<<"$entries" | tr '\n' ' ')"
done
server="$here/server/build/libs/unified-uspike-server-0.0.0-r01.jar"
# No class of the server JAR may reference a client-only Minecraft class.
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
unzip -q "$server" -d "$tmp"
if grep -rlaE 'net/minecraft/client/|com/mojang/blaze3d/' "$tmp" --include='*.class'; then
  echo "FAIL server JAR references client classes"; fail=1
else
  echo "server JAR: no reference to net/minecraft/client or com/mojang/blaze3d"
fi
[ ! -e "$tmp/plugin.yml" ] || { echo "FAIL plugin.yml present (NeoForge would flag the JAR as a Bukkit plugin)"; fail=1; }
exit $fail
