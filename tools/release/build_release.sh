#!/usr/bin/env bash
# Kideo release build -> dist/:
#   Kideo_<version>_universal.apk   (the one APK published: 32/64-bit ARM and x86; version: gradle.properties kideoVersion)
#   io.github.jcribeiro82.kideo.country.pt-pt-<v>.zip, ...pt-pt-names-<n>-<v>.zip (names library in parts within the
#   import limits), ...en-gb-<v>.zip   (pack assets)
#   SHA256SUMS.txt
#
# Needs keystore.properties in the repository root (never committed, see .gitignore):
#   storeFile=C:/Users/me/keys/kideo.jks
#   storePassword=...
#   keyAlias=kideo
#   keyPassword=...
# Create the keystore once (keep it and the passwords safe: updates must be signed with the same key):
#   keytool -genkeypair -v -keystore kideo.jks -alias kideo -keyalg RSA -keysize 4096 -validity 10000
#
# Usage: tools/release/build_release.sh [--abis] [--no-packs] [--no-voice]
#   --abis      also copy the per-ABI APKs (armeabi-v7a, arm64-v8a, x86) to dist/ (local use, not attached to releases)
#   --no-packs  skip the country packs
#   --no-voice  build the packs without audio (quick check; a real release has the voice)
# The generic clips inside the APK: python tools/voice/gen_voice.py --bundle (needs internet; see README).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
# APK base name (one place: gradle.properties kidsApkBaseName)
BASE="$(sed -n 's/^kidsApkBaseName=//p' "$ROOT/gradle.properties" | tr -d '\r')"
BASE="${BASE:-Kideo}"
ABIS=0
PACKS=1
VOICE=""
for arg in "$@"; do
    case "$arg" in
        --abis) ABIS=1 ;;
        --no-packs) PACKS=0 ;;
        --no-voice) VOICE="--no-voice" ;;
        *) echo "unknown option: $arg" >&2; exit 2 ;;
    esac
done
cd "$ROOT"

if [ ! -f keystore.properties ]; then
    echo "keystore.properties is missing (see the header of this script)" >&2
    exit 1
fi

if ! ls smarttubetv/src/stkids/assets/voice/*.ogg >/dev/null 2>&1; then
    echo "warning: no voice clips in smarttubetv/src/stkids/assets/voice (run: python tools/voice/gen_voice.py --bundle)" >&2
fi

BUILD="$ROOT/.tools/build.sh"
if [ ! -x "$BUILD" ]; then
    BUILD="$ROOT/gradlew"
fi
"$BUILD" :smarttubetv:assembleStkidsRelease

OUT="$ROOT/smarttubetv/build/outputs/apk/stkids/release"
DIST="$ROOT/dist"
mkdir -p "$DIST"
ARCHES="universal"
if [ "$ABIS" = 1 ]; then
    ARCHES="universal armeabi-v7a arm64-v8a x86"
fi
for arch in $ARCHES; do
    found=0
    for apk in "$OUT"/"$BASE"_[0-9]*_"$arch".apk; do
        [ -f "$apk" ] || continue
        cp "$apk" "$DIST/"
        found=1
    done
    if [ "$found" = 0 ]; then
        echo "missing the $arch APK in $OUT" >&2
        exit 1
    fi
done

# Signature check (apksigner from the SDK build-tools, if found)
APKSIGNER="$(ls -d "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$ROOT/.tools/android-sdk}}"/build-tools/*/apksigner* 2>/dev/null | tail -1 || true)"
if [ -n "$APKSIGNER" ]; then
    for apk in "$DIST"/"$BASE"_[0-9]*_*.apk; do
        "$APKSIGNER" verify "$apk" && echo "signed: $(basename "$apk")"
    done
fi

# Country packs (pt-PT with its names library and Home snapshot, en-GB)
if [ "$PACKS" = 1 ]; then
    python tools/packs/strings_from_res.py common/src/main/res/values-pt-rPT/kids_strings.xml packs/pt-PT/strings.json
    python tools/packs/build_pack.py packs/pt-PT --out "$DIST" --names packs/pt-PT/names.txt --snapshot $VOICE
    python tools/packs/build_pack.py packs/en-GB --out "$DIST" --snapshot $VOICE
fi

cd "$DIST"
sha256sum "$BASE"_[0-9]*_universal.apk $(ls io.github.jcribeiro82.kideo.*.zip 2>/dev/null) > SHA256SUMS.txt
cat SHA256SUMS.txt
echo "Done: $DIST - attach the universal APK, the pack zips and SHA256SUMS.txt to the GitHub release (notes: CHANGELOG.md)"
