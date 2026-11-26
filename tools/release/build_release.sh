#!/usr/bin/env bash
# SmartTube Kids PT-PT release build: signed stkids release APKs (armeabi-v7a, arm64-v8a, x86, universal) in dist/.
#
# Needs keystore.properties in the repository root (never committed, see .gitignore):
#   storeFile=C:/Users/me/keys/smarttubekids.jks
#   storePassword=...
#   keyAlias=smarttubekids
#   keyPassword=...
# Create the keystore once (keep it and the passwords safe: updates must be signed with the same key):
#   keytool -genkeypair -v -keystore smarttubekids.jks -alias smarttubekids -keyalg RSA -keysize 4096 -validity 10000
#
# Usage: tools/release/build_release.sh [kids release number, default 1]
#   -> dist/SmartTube_Kids_PT-PT_<version>-kids.<n>_{armeabi-v7a,arm64-v8a,x86,universal}.apk + SHA256SUMS.txt
# Packs (tools/packs/build_pack.py) are built separately and attached to the GitHub release as assets.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
RELEASE="${1:-1}"
cd "$ROOT"

if [ ! -f keystore.properties ]; then
    echo "keystore.properties is missing (see the header of this script)" >&2
    exit 1
fi

# The generic voice clips go inside the APK (generated, not committed): python tools/voice/gen_voice.py --bundle
if ! ls smarttubetv/src/stkids/assets/voice/*.ogg >/dev/null 2>&1; then
    echo "warning: no voice clips in smarttubetv/src/stkids/assets/voice (the hero will be silent)" >&2
fi

BUILD="$ROOT/.tools/build.sh"
if [ ! -x "$BUILD" ]; then
    BUILD="$ROOT/gradlew"
fi
"$BUILD" :smarttubetv:assembleStkidsRelease -PkidsRelease="$RELEASE"

OUT="$ROOT/smarttubetv/build/outputs/apk/stkids/release"
mkdir -p "$ROOT/dist"
count=0
for arch in armeabi-v7a arm64-v8a x86 universal; do
    for apk in "$OUT"/SmartTube_Kids_PT-PT_*-kids."$RELEASE"_"$arch".apk; do
        [ -f "$apk" ] || continue
        cp "$apk" "$ROOT/dist/"
        count=$((count + 1))
    done
done
if [ "$count" -lt 4 ]; then
    echo "expected 4 APKs, found $count in $OUT" >&2
    exit 1
fi

# Signature check (apksigner from the SDK build-tools, if found)
APKSIGNER="$(ls -d "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/nonexistent}}"/build-tools/*/apksigner* 2>/dev/null | tail -1 || true)"
cd "$ROOT/dist"
for apk in SmartTube_Kids_PT-PT_*-kids."$RELEASE"_*.apk; do
    if [ -n "$APKSIGNER" ]; then
        "$APKSIGNER" verify "$apk" && echo "signed: $apk"
    fi
done
sha256sum SmartTube_Kids_PT-PT_*-kids."$RELEASE"_*.apk > SHA256SUMS.txt
ls -l SmartTube_Kids_PT-PT_*-kids."$RELEASE"_*.apk
echo "Done: $ROOT/dist (attach the APKs, SHA256SUMS.txt and the packs to the GitHub release)"
