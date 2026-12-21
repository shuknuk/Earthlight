#!/usr/bin/env bash
# Assemble a single APK that updates the side-by-side build on this machine.
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
export PATH="$sdk/build-tools/${BUILD_TOOLS:-36.0.0}:$PATH"
platform="$sdk/platforms/${ANDROID_PLATFORM:-android-37.0}/android.jar"
key="$HOME/.android/debug.keystore"
test -f "$key" || { echo "Missing Android debug keystore" >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
if [[ $# -eq 0 ]]; then
    PIXEL_LOCAL_BUILD=1 python3 build_unified_v2.py
    apktool b --no-crunch unified2_local -o "$tmp/base.apk"
else
    cp "$1" "$tmp/base.apk"
fi
badging=$(aapt dump badging "$tmp/base.apk")
[[ "$badging" == "package: name='com.pixel.livewallpapers.unified.test'"* ]] || exit 1
version=$(sed -n "1s/.*versionName='\([0-9.]*\)'.*/\1/p" <<< "$badging")
test -n "$version"
out="../PixelLiveWallpapers_1-5_v${version}.apk"
mkdir "$tmp/classes" "$tmp/dex"
javac --release 8 -cp "$platform" -d "$tmp/classes" picker_src/com/pixel/livewallpapers/unified/*.java
d8 --lib "$platform" --min-api 29 --output "$tmp/dex" "$tmp"/classes/com/pixel/livewallpapers/unified/*.class
mv "$tmp/dex/classes.dex" "$tmp/classes13.dex"
zip -qj "$tmp/base.apk" "$tmp/classes13.dex"
zipalign -P 16 4 "$tmp/base.apk" "$tmp/aligned.apk"
apksigner sign --ks "$key" --ks-pass pass:android --v4-signing-enabled false \
    --out "$tmp/signed.apk" "$tmp/aligned.apk"
apksigner verify "$tmp/signed.apk"
zipalign -c -P 16 4 "$tmp/signed.apk"
python3 verify_wallpapers.py "$tmp/signed.apk"
mv "$tmp/signed.apk" "$out"
echo "Built $out"
