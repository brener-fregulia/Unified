#!/usr/bin/env bash
# Static checks of the two universal spike JARs (R0.1, extended by R1a): runs the repository packaging guard
# (gradle/verification/ArchiveVerifier.java) with each JAR's contract, then its negative tests on disposable copies,
# and prints size, class count and SHA-256. Exits non-zero on a failed check.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
"$here/../../../gradlew" -q -p "$here/.." :universal:client:verifyUniversalJarNegative :universal:server:verifyUniversalJarNegative
for jar in "$here/client/build/libs/unified-uspike-client-0.0.0-r01.jar" "$here/server/build/libs/unified-uspike-server-0.0.0-r01.jar"; do
  echo "== $(basename "$jar"): $(stat -c %s "$jar") bytes, $(unzip -Z1 "$jar" | grep -c '\.class$') classes, sha256 $(sha256sum "$jar" | cut -d' ' -f1)"
done
