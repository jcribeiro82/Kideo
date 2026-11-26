#!/bin/sh
# Renders the counting hands 0-10 (same painter as the app) to tools/hero_snapshots/fingers_contact_sheet.png. Needs a JDK.
cd "$(dirname "$0")/../.."
OUT=build/finger-sheet
mkdir -p "$OUT/classes"
javac -d "$OUT/classes" common/src/main/java/com/liskovsoft/smartyoutubetv2/common/kids/quiz/KidsHandPainter.java tools/hero_snapshots/FingerSheet.java &&
java -Djava.awt.headless=true -cp "$OUT/classes" FingerSheet tools/hero_snapshots/fingers_contact_sheet.png
