#!/bin/sh
# Renders the app's synthesised sound effects (same code) to build/sfx-preview/*.wav. Needs a JDK.
cd "$(dirname "$0")/../.."
OUT=build/sfx-preview
mkdir -p "$OUT/classes"
javac -d "$OUT/classes" common/src/main/java/com/liskovsoft/smartyoutubetv2/common/kids/fun/KidsSfxSynth.java tools/sfx_preview/SfxPreview.java &&
java -Djava.awt.headless=true -cp "$OUT/classes" SfxPreview "$OUT"
