#!/usr/bin/env bash
# Analisis statis: temuan lama ada di config/detekt/baseline.xml, temuan baru menggagalkan CI.
set -euo pipefail
cd "$(dirname "$0")/.."
version=1.23.8
sha=2ce2ff952e150baf28a29cda70a363b0340b3e81a55f43e51ec5edffc3d066c1
jar="build/detekt/detekt-cli-$version-all.jar"
mkdir -p "$(dirname "$jar")"
[ -f "$jar" ] || curl -fsSL --retry 3 -o "$jar" \
  "https://github.com/detekt/detekt/releases/download/v$version/detekt-cli-$version-all.jar"
echo "$sha  $jar" | sha256sum -c -
java -jar "$jar" --input app/src/main/java -c config/detekt/detekt.yml \
  --build-upon-default-config --baseline config/detekt/baseline.xml "$@"
