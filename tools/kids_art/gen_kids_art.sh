#!/bin/sh
# Generates the original SmartTube Kids vector art (no external assets).
R=/c/Users/JoseRibeiro/SmartTubeKids/smarttubetv/src/stkids/res
NS='xmlns:android="http://schemas.android.com/apk/res/android"'
mkdir -p $R/drawable $R/mipmap-anydpi-v26 $R/mipmap-nodpi $R/values

# Block font glyphs (10 units high). Outer contours clockwise, holes counter-clockwise (works without fillType on API 21).
KIDS='M0,0h2.2v10h-2.2z M2,4L5.2,0H7.6L3.2,5.5z M3.2,4.6L7.6,10H5.2L2,6z M8.8,0h2.2v10h-2.2z M12.2,0h5L20.2,3v4L17.2,10h-5z M14.4,2.2V7.8H16.6L18.2,6.2V3.8L16.6,2.2z M21.4,0h7v2h-7z M21.4,0h2.2v6h-2.2z M21.4,4h7v2h-7z M26.2,4h2.2v6h-2.2z M21.4,8h7v2h-7z'
PTPT='M0,0h2.2v10h-2.2z M0,0h6.5v6h-6.5z M2.2,2V4H4.3V2z M7.5,0h7v2.2h-7z M9.9,0h2.2v10h-2.2z M15.5,4h4v2.2h-4z M20.5,0h2.2v10h-2.2z M20.5,0h6.5v6h-6.5z M22.7,2V4H24.8V2z M28,0h7v2.2h-7z M30.4,0h2.2v10h-2.2z'

# text <path> <x> <y> <scale> <fill> <outline> <outlineWidth>
text() {
    echo "    <group android:translateX=\"$2\" android:translateY=\"$3\" android:scaleX=\"$4\" android:scaleY=\"$4\">"
    echo "        <path android:pathData=\"$1\" android:fillColor=\"$6\" android:strokeColor=\"$6\" android:strokeWidth=\"$7\" android:strokeLineJoin=\"round\" />"
    echo "        <path android:pathData=\"$1\" android:fillColor=\"$5\" />"
    echo "    </group>"
}

# Original kid hero: visible hair, blue domino mask with round eyes, yellow star, blue suit, dark red cape.
HEAD_FILE=$(mktemp)
cat > $HEAD_FILE <<'EOF'
        <path android:pathData="M34,60 C35,50 42,45 52,45 C62,45 69,50 70,60 Z" android:fillColor="#8E0000" />
        <path android:pathData="M38,60 C38,50 44,46 52,46 C60,46 66,50 66,60 Z" android:fillColor="#1565C0" />
        <path android:pathData="M46,46 L52,52 L58,46 Z" android:fillColor="#FFCC99" />
        <path android:pathData="M39,34 A13,13 0 1,1 65,34 A13,13 0 1,1 39,34 Z" android:fillColor="#FFCC99" />
        <path android:pathData="M38.6,33 C38.6,22 45,19.5 52,19.5 C59.5,19.5 66,23 65.4,32 C61,27.5 57,26.5 52,27 C47,26.5 43,28.5 38.6,33 Z" android:fillColor="#5D4037" />
        <path android:pathData="M48.5,21 L51,15.5 L53,20 L56.5,16.5 L57,21.5 Z" android:fillColor="#5D4037" />
        <path android:pathData="M39.5,33 C39.5,30 44,29 52,30 C60,29 64.5,30 64.5,33 L64.5,37 C64.5,40 60,41.5 56,40.5 C54,40 53,38.5 52,38.5 C51,38.5 50,40 48,40.5 C44,41.5 39.5,40 39.5,37 Z" android:fillColor="#1565C0" />
        <path android:pathData="M43.1,35 A3.4,3.4 0 1,1 49.9,35 A3.4,3.4 0 1,1 43.1,35 Z M54.1,35 A3.4,3.4 0 1,1 60.9,35 A3.4,3.4 0 1,1 54.1,35 Z" android:fillColor="#FFFFFF" />
        <path android:pathData="M45.6,35.6 A1.7,1.7 0 1,1 49,35.6 A1.7,1.7 0 1,1 45.6,35.6 Z M56.6,35.6 A1.7,1.7 0 1,1 60,35.6 A1.7,1.7 0 1,1 56.6,35.6 Z" android:fillColor="#1A237E" />
        <path android:pathData="M47.4,34.6 A0.6,0.6 0 1,1 48.6,34.6 A0.6,0.6 0 1,1 47.4,34.6 Z M58.4,34.6 A0.6,0.6 0 1,1 59.6,34.6 A0.6,0.6 0 1,1 58.4,34.6 Z" android:fillColor="#FFFFFF" />
        <path android:pathData="M52,28.4 L52.9,30.3 L55,30.5 L53.4,31.9 L53.9,34 L52,32.9 L50.1,34 L50.6,31.9 L49,30.5 L51.1,30.3 Z" android:fillColor="#FFD54F" />
        <path android:pathData="M47.5,43 Q52,47 56.5,43" android:strokeColor="#6D2E12" android:strokeWidth="1.4" android:strokeLineCap="round" />
        <path android:pathData="M42,41.5 A1.6,1.6 0 1,1 45.2,41.5 A1.6,1.6 0 1,1 42,41.5 Z M58.8,41.5 A1.6,1.6 0 1,1 62,41.5 A1.6,1.6 0 1,1 58.8,41.5 Z" android:fillColor="#FF8A80" android:fillAlpha="0.6" />
EOF
# Round "play" shield held in the other hand: blue disc with a yellow rim, white web lines and a rounded white play triangle
# (our own mark, intentionally not a red rounded rectangle)
cat >> $HEAD_FILE <<'EOF'
        <path android:pathData="M42,50 L34.5,45" android:strokeColor="#1565C0" android:strokeWidth="5" android:strokeLineCap="round" />
        <path android:pathData="M22.5,42 A8.5,8.5 0 1,1 39.5,42 A8.5,8.5 0 1,1 22.5,42 Z" android:fillColor="#1565C0" android:strokeColor="#FFD54F" android:strokeWidth="1.6" />
        <path android:pathData="M31,34.2 L31,49.8 M24.2,38.1 L37.8,45.9 M24.2,45.9 L37.8,38.1 M26,42 A5,5 0 1,1 36,42 A5,5 0 1,1 26,42 Z" android:strokeColor="#FFFFFF" android:strokeAlpha="0.55" android:strokeWidth="0.6" />
        <path android:pathData="M28.4,38.1 L35.8,42 L28.4,45.9 Z" android:fillColor="#FFFFFF" android:strokeColor="#FFFFFF" android:strokeWidth="1.4" android:strokeLineJoin="round" />
EOF
HEAD=$(cat $HEAD_FILE)

# Raised arm shooting a web line
ARM_FILE=$(mktemp)
cat > $ARM_FILE <<'EOF'
        <path android:pathData="M78,30 L95,11" android:strokeColor="#FFFFFF" android:strokeWidth="1.4" android:strokeLineCap="round" />
        <path android:pathData="M92,11 L98,11 M95,8 L95,14 M92.8,8.8 L97.2,13.2 M97.2,8.8 L92.8,13.2" android:strokeColor="#FFFFFF" android:strokeWidth="0.9" android:strokeLineCap="round" />
        <path android:pathData="M63,50 L75,34" android:strokeColor="#1565C0" android:strokeWidth="6" android:strokeLineCap="round" />
        <path android:pathData="M72.5,31 A4.2,4.2 0 1,1 80.9,31 A4.2,4.2 0 1,1 72.5,31 Z" android:fillColor="#D32F2F" android:strokeColor="#FFFFFF" android:strokeWidth="0.8" />
EOF
ARM=$(cat $ARM_FILE)

WEB_DATA='M0,0 L0,-100 M0,0 L71,-71 M0,0 L100,0 M0,0 L71,71 M0,0 L0,100 M0,0 L-71,71 M0,0 L-100,0 M0,0 L-71,-71 M0,-16 Q7,-11 11.3,-11.3 Q11,-6 16,0 Q11,6 11.3,11.3 Q6,11 0,16 Q-6,11 -11.3,11.3 Q-11,6 -16,0 Q-11,-6 -11.3,-11.3 Q-6,-11 0,-16 M0,-34 Q14,-24 24,-24 Q24,-14 34,0 Q24,14 24,24 Q14,24 0,34 Q-14,24 -24,24 Q-24,14 -34,0 Q-24,-14 -24,-24 Q-14,-24 0,-34 M0,-56 Q23,-40 39.6,-39.6 Q40,-23 56,0 Q40,23 39.6,39.6 Q23,40 0,56 Q-23,40 -39.6,39.6 Q-40,23 -56,0 Q-40,-23 -39.6,-39.6 Q-23,-40 0,-56 M0,-80 Q33,-57 56.6,-56.6 Q57,-33 80,0 Q57,33 56.6,56.6 Q33,57 0,80 Q-33,57 -56.6,56.6 Q-57,33 -80,0 Q-57,-33 -56.6,-56.6 Q-33,-57 0,-80'

# web <cx> <cy> <alpha> <strokeWidth> <scale>
web() {
    echo "    <group android:translateX=\"$1\" android:translateY=\"$2\" android:scaleX=\"$5\" android:scaleY=\"$5\">"
    echo "        <path android:strokeColor=\"#FFFFFF\" android:strokeAlpha=\"$3\" android:strokeWidth=\"$4\" android:strokeLineCap=\"round\" android:pathData=\"$WEB_DATA\" />"
    echo "    </group>"
}

lockup_icon() {
    echo '    <path android:pathData="M29,52 h50 a7,7 0 0 1 7,7 v21 a7,7 0 0 1 -7,7 h-50 a7,7 0 0 1 -7,-7 v-21 a7,7 0 0 1 7,-7 z" android:fillColor="#1565C0" android:strokeColor="#FFFFFF" android:strokeWidth="1.5" />'
    text "$KIDS" 27.7 55 1.85 '#FFFFFF' '#B71C1C' 1.1
    text "$PTPT" 39.1 76 0.85 '#FFFFFF' '#0D47A1' 0.8
}

header() {
    echo '<?xml version="1.0" encoding="utf-8"?>'
    echo '<!-- SmartTube Kids: original artwork, generated (not affiliated with any third-party brand or character) -->'
    echo "<vector $NS android:width=\"$1dp\" android:height=\"$2dp\" android:viewportWidth=\"$1\" android:viewportHeight=\"$2\">"
}

# Adaptive background
{
    header 108 108
    echo '    <path android:pathData="M0,0h108v108h-108z" android:fillColor="#D32F2F" />'
    web 54 34 0.45 1.4 1
    echo '</vector>'
} > $R/drawable/kids_icon_background.xml

# Adaptive foreground (hero + lockup inside the safe zone)
{
    header 108 108
    echo "    <group>"; echo "$ARM"; echo "$HEAD"; echo "    </group>"
    lockup_icon
    echo '</vector>'
} > $R/drawable/kids_icon_foreground.xml

# Legacy icon (API 21-25): rounded square with everything
{
    header 108 108
    echo '    <path android:pathData="M20,2 h68 a18,18 0 0 1 18,18 v68 a18,18 0 0 1 -18,18 h-68 a18,18 0 0 1 -18,-18 v-68 a18,18 0 0 1 18,-18 z" android:fillColor="#D32F2F" />'
    echo '    <group android:pivotX="54" android:pivotY="54" android:scaleX="1.12" android:scaleY="1.12" android:translateY="-1">'
    web 54 34 0.45 1.4 0.62
    echo "$ARM"; echo "$HEAD"
    lockup_icon
    echo '    </group>'
    echo '</vector>'
} > $R/drawable/kids_icon_legacy.xml

# Leanback banner 320x180
{
    header 320 180
    echo '    <path android:pathData="M0,0h320v180h-320z" android:fillColor="#D32F2F" />'
    web 80 70 0.4 2 1.8
    echo '    <group android:translateX="-14" android:translateY="10" android:scaleX="1.75" android:scaleY="1.75">'
    echo "$ARM"; echo "$HEAD"
    echo '    </group>'
    echo '    <path android:pathData="M180,34 h115 a12,12 0 0 1 12,12 v74 a12,12 0 0 1 -12,12 h-115 a12,12 0 0 1 -12,-12 v-74 a12,12 0 0 1 12,-12 z" android:fillColor="#1565C0" android:strokeColor="#FFFFFF" android:strokeWidth="3" />'
    text "$KIDS" 179 46 4.2 '#FFFFFF' '#B71C1C' 0.9
    text "$PTPT" 202.5 101 2.0 '#FFFFFF' '#0D47A1' 0.8
    echo '</vector>'
} > $R/drawable/kids_banner.xml

# Browse badge (title) 240x90, transparent background
{
    header 240 90
    echo '    <group android:translateX="-36" android:translateY="-10" android:scaleX="1.5" android:scaleY="1.5">'
    echo "$HEAD"
    echo '    </group>'
    echo '    <path android:pathData="M96,4 h126 a12,12 0 0 1 12,12 v58 a12,12 0 0 1 -12,12 h-126 a12,12 0 0 1 -12,-12 v-58 a12,12 0 0 1 12,-12 z" android:fillColor="#D32F2F" android:strokeColor="#FFFFFF" android:strokeWidth="2.5" />'
    text "$KIDS" 102 10 4.0 '#FFFFFF' '#0D47A1' 0.9
    text "$PTPT" 125.5 60 1.9 '#FFFFFF' '#B71C1C' 0.8
    echo '</vector>'
} > $R/drawable/kids_logo.xml

# Browse background (window + Leanback default background): deep blue, a large web top-right and a smaller one bottom-left
{
    header 640 400
    echo '    <path android:pathData="M0,0h640v400h-640z" android:fillColor="#0D3C8C" />'
    web 640 0 0.28 0.9 4.2
    web 0 400 0.22 1.5 2.0
    echo '</vector>'
} > $R/drawable/kids_web_background.xml

# Adaptive icon wrappers (API 26+)
for name in app_icon app_icon_alt; do
    {
        echo '<?xml version="1.0" encoding="utf-8"?>'
        echo "<adaptive-icon $NS>"
        echo '    <background android:drawable="@drawable/kids_icon_background" />'
        echo '    <foreground android:drawable="@drawable/kids_icon_foreground" />'
        echo '</adaptive-icon>'
    } > $R/mipmap-anydpi-v26/$name.xml
done

rm -f $HEAD_FILE $ARM_FILE
echo done

# Legacy launcher icon, Leanback banner and Browse logo override the upstream PNGs (same names, stkids flavor only)
cp $R/drawable/kids_icon_legacy.xml $R/mipmap-nodpi/app_icon.xml
cp $R/drawable/kids_icon_legacy.xml $R/mipmap-nodpi/app_icon_alt.xml
cp $R/drawable/kids_banner.xml $R/mipmap-nodpi/app_banner.xml
cp $R/drawable/kids_logo.xml $R/mipmap-nodpi/app_logo.xml
echo copied
