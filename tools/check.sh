#!/usr/bin/env bash
# Run from any directory. The release build and lint use the Gradle wrapper.
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
pkg=com.shuknuk.earthlight
javac -d "$tmp" app/src/main/java/com/shuknuk/earthlight/{CountryMask,EarthField,Celestial}.java tests/*.java
for test in CountryMaskTest EarthFieldTest CelestialTest; do
    java -ea -cp "$tmp" "$pkg.$test"
done
if command -v glslangValidator >/dev/null; then
    glslangValidator -l app/src/main/assets/marvelous/globe.{vert,frag}
fi
./gradlew :app:assembleRelease :app:lintRelease
python3 tools/check_assets.py app/build/outputs/apk/release/app-release-unsigned.apk
