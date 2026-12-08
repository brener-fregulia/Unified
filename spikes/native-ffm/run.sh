#!/usr/bin/env bash
# MDA0 native bridge spike runner (development-only; see README.md).
#
#   ./run.sh test  [rust|c]    build the library and run the Java FFM tests
#   ./run.sh bench [rust|c]    build the library and run the benchmark (FORKS forks, default 5)
#
# Everything is written under build/ next to this script. Nothing is installed.
# JAVA_HOME defaults to the Java 25 JDK Minecraft 26.3 uses.
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
action="${1:-test}"
impl="${2:-rust}"
out="$here/build"
java_home="${JAVA_HOME:-/usr/lib/jvm/java-25-openjdk}"
java="$java_home/bin/java"
mkdir -p "$out/classes" "$out/c"

case "$impl" in
  rust)
    if ! command -v cargo >/dev/null; then
      echo "cargo not found: install a Rust toolchain or run with 'c' (see README.md)" >&2
      exit 2
    fi
    (cd "$here/rust" && CARGO_TARGET_DIR="$out/rust" cargo test --release && CARGO_TARGET_DIR="$out/rust" cargo build --release)
    lib="$out/rust/release/libunified_native_spike.so"
    ;;
  c)
    cc="${CC:-clang}"
    "$cc" -std=c11 -O2 -fPIC -shared -fvisibility=hidden -Wall -Wextra -Werror \
      -I"$here/abi" "$here/c/unified_spike.c" -o "$out/c/libunified_spike_c.so"
    lib="$out/c/libunified_spike_c.so"
    ;;
  *) echo "unknown implementation: $impl" >&2; exit 2 ;;
esac

"$java_home/bin/javac" --release 25 -Xlint:all,-restricted -Werror -d "$out/classes" \
  $(find "$here/java/src" -name '*.java')

"$java" -version 2>&1 | head -1
case "$action" in
  test)
    "$java" --enable-native-access=ALL-UNNAMED -cp "$out/classes" unified.spike.nativeffm.SpikeTests "$lib" "$impl"
    echo "--- denied native access (--illegal-native-access=deny)"
    "$java" --illegal-native-access=deny -cp "$out/classes" unified.spike.nativeffm.SpikeTests "$lib" denied
    echo "--- no flag (JDK default): warning expected on stderr"
    "$java" -cp "$out/classes" unified.spike.nativeffm.SpikeTests "$lib" "$impl" 2>&1 | grep -E 'WARNING: A restricted|passed'
    ;;
  bench)
    forks="${FORKS:-5}"
    files=()
    for i in $(seq 1 "$forks"); do
      f="$out/bench-$impl-$i.tsv"
      "$java" -Xms1g -Xmx1g --enable-native-access=ALL-UNNAMED -cp "$out/classes" \
        unified.spike.nativeffm.SpikeBenchmark fork "$lib" "$f"
      files+=("$f")
      echo "fork $i/$forks done" >&2
    done
    "$java" -cp "$out/classes" unified.spike.nativeffm.SpikeBenchmark aggregate "${files[@]}"
    ;;
  layers)
    # The bridge as an automatic named module in a child ModuleLayer (NeoForge FML 12 style) versus the class path.
    printf 'Automatic-Module-Name: unified.spike\n' > "$out/manifest.txt"
    "$java_home/bin/jar" --create --file "$out/unified-spike.jar" --manifest "$out/manifest.txt" -C "$out/classes" .
    mkdir -p "$out/probe"
    "$java_home/bin/javac" --release 25 -d "$out/probe" "$here/java/layer/LayerProbe.java"
    probe() {
      echo "--- $*"
      "$java" "${@:1:$#-1}" -cp "$out/probe" LayerProbe "$out/unified-spike.jar" "$lib" "${@: -1}" 2>&1 \
        | grep -E '^module|WARNING: java.lang.foreign' || true
    }
    probe --illegal-native-access=deny --enable-native-access=ALL-UNNAMED plain
    probe --illegal-native-access=deny --enable-native-access=ALL-UNNAMED,unified.spike plain
    probe --illegal-native-access=deny --enable-native-access=ALL-UNNAMED controller
    probe --enable-native-access=ALL-UNNAMED plain
    echo "--- deny, controller, launcher WITHOUT native access itself"
    "$java" --illegal-native-access=deny -cp "$out/probe" LayerProbe "$out/unified-spike.jar" "$lib" controller 2>&1 \
      | grep -E '^module|Exception' | head -2 || true
    ;;
  *) echo "unknown action: $action" >&2; exit 2 ;;
esac
