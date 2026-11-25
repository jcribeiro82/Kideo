#!/bin/sh
# Renders the hero poses (same rig/painter code as the app) to build/hero-snapshots/*.png. Needs a JDK.
cd "$(dirname "$0")/../.."
SRC=common/src/main/java/com/liskovsoft/smartyoutubetv2/common/kids/hero
OUT=build/hero-snapshots
mkdir -p "$OUT/classes"
javac -d "$OUT/classes" "$SRC/KidsHeroRig.java" "$SRC/KidsHeroPainter.java" tools/hero_snapshots/HeroSnapshots.java &&
java -Djava.awt.headless=true -cp "$OUT/classes" HeroSnapshots "$OUT"
