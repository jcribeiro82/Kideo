#!/bin/sh
# Generates the original Kideo vector art (no external assets; the wordmark uses Fredoka, OFL).
# Two themes: the core (neutral: plain navy/teal, a plain play shield) and the built-in optional "web hero"
# (red/blue with web lines: kids_web_background, kids_logo_web, progress_large_web), see KidsTheme.java.
# Composition: a big round "play" shield is the main element; below it the KIDS lettering with the kid hero
# peeking over it (gripping the panel edge), and PT-PT underneath.
R="$(cd "$(dirname "$0")/../.." && pwd)/smarttubetv/src/stkids/res"
NS='xmlns:android="http://schemas.android.com/apk/res/android"'
mkdir -p $R/drawable $R/mipmap-anydpi-v26 $R/mipmap-nodpi $R/values

# Block font glyphs (10 units high). Outer contours clockwise, holes counter-clockwise (works without fillType on API 21).
KIDS='M0,0h2.2v10h-2.2z M2,4L5.2,0H7.6L3.2,5.5z M3.2,4.6L7.6,10H5.2L2,6z M8.8,0h2.2v10h-2.2z M12.2,0h5L20.2,3v4L17.2,10h-5z M14.4,2.2V7.8H16.6L18.2,6.2V3.8L16.6,2.2z M21.4,0h7v2h-7z M21.4,0h2.2v6h-2.2z M21.4,4h7v2h-7z M26.2,4h2.2v6h-2.2z M21.4,8h7v2h-7z'
PTPT='M0,0h2.2v10h-2.2z M0,0h6.5v6h-6.5z M2.2,2V4H4.3V2z M7.5,0h7v2.2h-7z M9.9,0h2.2v10h-2.2z M15.5,4h4v2.2h-4z M20.5,0h2.2v10h-2.2z M20.5,0h6.5v6h-6.5z M22.7,2V4H24.8V2z M28,0h7v2.2h-7z M30.4,0h2.2v10h-2.2z'

p() { awk "BEGIN { print $1 }"; }

# "Kideo" wordmark (Fredoka Bold outlines, OFL), 10 units high: tools/kids_art/wordmark.py -> kideo_wordmark.txt
WORDMARK="$(dirname "$0")/kideo_wordmark.txt"
KIDEO_W=$(cut -d' ' -f1 "$WORDMARK")
KIDEO=$(cut -d' ' -f2- "$WORDMARK")

# text <path> <x> <y> <scale> <fill> <outline> <outlineWidth>
text() {
    echo "    <group android:translateX=\"$2\" android:translateY=\"$3\" android:scaleX=\"$4\" android:scaleY=\"$4\">"
    echo "        <path android:pathData=\"$1\" android:fillColor=\"$6\" android:strokeColor=\"$6\" android:strokeWidth=\"$7\" android:strokeLineJoin=\"round\" />"
    echo "        <path android:pathData=\"$1\" android:fillColor=\"$5\" />"
    echo "    </group>"
}

# Original kid hero (head center 52,34): visible hair, blue domino mask with round eyes, yellow star, blue suit, dark red cape.
HERO_FILE=$(mktemp)
cat > $HERO_FILE <<'EOF'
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
HERO=$(cat $HERO_FILE)
rm -f $HERO_FILE

# hero <headCenterX> <headCenterY> <scale>: the hero placed so its head center lands on the given point
hero() {
    tx=$(awk "BEGIN { print $1 - 52 * $3 }")
    ty=$(awk "BEGIN { print $2 - 34 * $3 }")
    echo "    <group android:translateX=\"$tx\" android:translateY=\"$ty\" android:scaleX=\"$3\" android:scaleY=\"$3\">"
    echo "$HERO"
    echo "    </group>"
}

# Two red gloves gripping the panel edge: glove <x1> <x2> <y> <r>
gloves() {
    for x in $1 $2; do
        echo "    <path android:pathData=\"M$(awk "BEGIN { print $x - $4 }"),$3 A$4,$4 0 1,1 $(awk "BEGIN { print $x + $4 }"),$3 A$4,$4 0 1,1 $(awk "BEGIN { print $x - $4 }"),$3 Z\" android:fillColor=\"#D32F2F\" android:strokeColor=\"#FFFFFF\" android:strokeWidth=\"$(awk "BEGIN { print $4 * 0.3 }")\" />"
    done
}

# Big round "play" shield (unit radius 10 at the origin): blue disc, yellow rim, white web lines,
# rounded white play triangle. Our own mark (intentionally not a red rounded rectangle).
# shield <cx> <cy> <radius>
shield() {
    s=$(awk "BEGIN { print $3 / 10 }")
    echo "    <group android:translateX=\"$1\" android:translateY=\"$2\" android:scaleX=\"$s\" android:scaleY=\"$s\">"
    echo '        <path android:pathData="M-10,0 A10,10 0 1,1 10,0 A10,10 0 1,1 -10,0 Z" android:fillColor="#1565C0" android:strokeColor="#FFD54F" android:strokeWidth="1.1" />'
    echo '        <path android:pathData="M0,-9.4 L0,9.4 M-8.1,-4.7 L8.1,4.7 M-8.1,4.7 L8.1,-4.7 M-6.2,0 A6.2,6.2 0 1,1 6.2,0 A6.2,6.2 0 1,1 -6.2,0 Z M-3.4,0 A3.4,3.4 0 1,1 3.4,0 A3.4,3.4 0 1,1 -3.4,0 Z" android:strokeColor="#FFFFFF" android:strokeAlpha="0.45" android:strokeWidth="0.35" />'
    echo '        <path android:pathData="M-2.9,-4.6 L5.1,0 L-2.9,4.6 Z" android:fillColor="#FFFFFF" android:strokeColor="#FFFFFF" android:strokeWidth="1.6" android:strokeLineJoin="round" />'
    echo '    </group>'
}

WEB_DATA='M0,0 L0,-100 M0,0 L71,-71 M0,0 L100,0 M0,0 L71,71 M0,0 L0,100 M0,0 L-71,71 M0,0 L-100,0 M0,0 L-71,-71 M0,-16 Q7,-11 11.3,-11.3 Q11,-6 16,0 Q11,6 11.3,11.3 Q6,11 0,16 Q-6,11 -11.3,11.3 Q-11,6 -16,0 Q-11,-6 -11.3,-11.3 Q-6,-11 0,-16 M0,-34 Q14,-24 24,-24 Q24,-14 34,0 Q24,14 24,24 Q14,24 0,34 Q-14,24 -24,24 Q-24,14 -34,0 Q-24,-14 -24,-24 Q-14,-24 0,-34 M0,-56 Q23,-40 39.6,-39.6 Q40,-23 56,0 Q40,23 39.6,39.6 Q23,40 0,56 Q-23,40 -39.6,39.6 Q-40,23 -56,0 Q-40,-23 -39.6,-39.6 Q-23,-40 0,-56 M0,-80 Q33,-57 56.6,-56.6 Q57,-33 80,0 Q57,33 56.6,56.6 Q33,57 0,80 Q-33,57 -56.6,56.6 Q-57,33 -80,0 Q-57,-33 -56.6,-56.6 Q-33,-57 0,-80'

# web <cx> <cy> <alpha> <strokeWidth> <scale>
web() {
    echo "    <group android:translateX=\"$1\" android:translateY=\"$2\" android:scaleX=\"$5\" android:scaleY=\"$5\">"
    echo "        <path android:strokeColor=\"#FFFFFF\" android:strokeAlpha=\"$3\" android:strokeWidth=\"$4\" android:strokeLineCap=\"round\" android:pathData=\"$WEB_DATA\" />"
    echo "    </group>"
}

# rounded panel <x> <y> <w> <h> <r> <fill> <strokeWidth>
panel() {
    awk -v x=$1 -v y=$2 -v w=$3 -v h=$4 -v r=$5 -v f="$6" -v sw=$7 'BEGIN {
        printf "    <path android:pathData=\"M%s,%s h%s a%s,%s 0 0 1 %s,%s v%s a%s,%s 0 0 1 -%s,%s h-%s a%s,%s 0 0 1 -%s,-%s v-%s a%s,%s 0 0 1 %s,-%s z\" android:fillColor=\"%s\" android:strokeColor=\"#FFFFFF\" android:strokeWidth=\"%s\" />\n",
            x + r, y, w - 2 * r, r, r, r, r, h - 2 * r, r, r, r, r, w - 2 * r, r, r, r, r, h - 2 * r, r, r, r, r, f, sw }'
}

# The mark: blue web disc (shield) with a big white rounded "play" triangle that has KIDS inside,
# and the hero peeking over the shield rim (drawn first, so the disc hides the body).
# mark <cx> <cy> <discRadius> [web]   (proportions designed for r = 27; "web" adds the web lines on the disc)
mark() {
    f=$(awk "BEGIN { print $3 / 27 }")
    style=${4:-plain}
    p() { awk "BEGIN { print $1 }"; }
    hero $(p "$1 + 18 * $f") $(p "$2 - 20 * $f") $(p "0.38 * $f")
    # disc: yellow rim; blue with web lines (web hero) or teal and plain (core)
    s=$(p "$3 / 10")
    echo "    <group android:translateX=\"$1\" android:translateY=\"$2\" android:scaleX=\"$s\" android:scaleY=\"$s\">"
    if [ "$style" = web ]; then DISC='#1565C0'; else DISC='#00897B'; fi
    echo "        <path android:pathData=\"M-10,0 A10,10 0 1,1 10,0 A10,10 0 1,1 -10,0 Z\" android:fillColor=\"$DISC\" android:strokeColor=\"#FFD54F\" android:strokeWidth=\"0.9\" />"
    [ "$style" = web ] && echo '        <path android:pathData="M0,-9.5 L0,9.5 M-8.2,-4.75 L8.2,4.75 M-8.2,4.75 L8.2,-4.75 M-6.5,0 A6.5,6.5 0 1,1 6.5,0 A6.5,6.5 0 1,1 -6.5,0 Z M-3.5,0 A3.5,3.5 0 1,1 3.5,0 A3.5,3.5 0 1,1 -3.5,0 Z" android:strokeColor="#FFFFFF" android:strokeAlpha="0.4" android:strokeWidth="0.3" />'
    echo '    </group>'
    gloves $(p "$1 + 12 * $f") $(p "$1 + 23 * $f") $(p "$2 - 19 * $f") $(p "1.8 * $f")
    # big rounded play triangle (red outline, white fill), relative vertices (-18,-26) (28,0) (-18,26)
    echo "    <group android:translateX=\"$1\" android:translateY=\"$2\" android:scaleX=\"$f\" android:scaleY=\"$f\">"
    if [ "$style" = web ]; then TRI='#B71C1C'; else TRI='#E65100'; fi
    echo "        <path android:pathData=\"M-18,-26 L28,0 L-18,26 Z\" android:fillColor=\"$TRI\" android:strokeColor=\"$TRI\" android:strokeWidth=\"5\" android:strokeLineJoin=\"round\" />"
    echo '        <path android:pathData="M-18,-26 L28,0 L-18,26 Z" android:fillColor="#FFFFFF" android:strokeColor="#FFFFFF" android:strokeWidth="2.4" android:strokeLineJoin="round" />'
    echo '    </group>'
    # KIDS fitted inside the triangle (blue letters, red outline)
    if [ "$style" = web ]; then
        text "$KIDS" $(p "$1 - 15 * $f") $(p "$2 - 5.75 * $f") $(p "1.155 * $f") '#1565C0' '#B71C1C' 0.9
    fi # plain: no lettering (unreadable at launcher/title size); the wordmark goes beside the shield
}

# Simplified Portuguese flag (3:2): green 2/5 (hoist), red 3/5, yellow sphere with a red/white shield on the border.
# flag <x> <y> <height>
flag() {
    echo "    <group android:translateX=\"$1\" android:translateY=\"$2\" android:scaleX=\"$(p "$3 / 20")\" android:scaleY=\"$(p "$3 / 20")\">"
    echo '        <path android:pathData="M-1,-1h32v22h-32z" android:fillColor="#FFFFFF" />'
    echo '        <path android:pathData="M0,0h12v20h-12z" android:fillColor="#006600" />'
    echo '        <path android:pathData="M12,0h18v20h-18z" android:fillColor="#FF0000" />'
    echo '        <path android:pathData="M6.5,10 A5.5,5.5 0 1,1 17.5,10 A5.5,5.5 0 1,1 6.5,10 Z" android:fillColor="#FFDD00" />'
    echo '        <path android:pathData="M8.2,10 A3.8,3.8 0 1,1 15.8,10 A3.8,3.8 0 1,1 8.2,10 Z" android:fillColor="#FF0000" />'
    echo '        <path android:pathData="M9.6,7.6 h4.8 v3.4 a2.4,2.4 0 0 1 -4.8,0 z" android:fillColor="#FFFFFF" />'
    echo '        <path android:pathData="M11.4,8.5 h1.2 v1.2 h-1.2 z M11.4,10.5 h1.2 v1.2 h-1.2 z M10.3,9.5 h1 v1 h-1 z M12.7,9.5 h1 v1 h-1 z" android:fillColor="#0033A0" />'
    echo '    </group>'
}

# Icon content (108x108, adaptive safe zone = circle r33 around 54,54)
icon_content() {
    mark 54 54 27
}

header() {
    echo '<?xml version="1.0" encoding="utf-8"?>'
    echo '<!-- Kideo: original artwork, generated by tools/kids_art/gen_kids_art.sh (not affiliated with any third-party brand or character) -->'
    echo "<vector $NS android:width=\"$1dp\" android:height=\"$2dp\" android:viewportWidth=\"$1\" android:viewportHeight=\"$2\">"
}

# Adaptive background
{
    header 108 108
    echo '    <path android:pathData="M0,0h108v108h-108z" android:fillColor="#1F6F8B" />'
    echo '</vector>'
} > $R/drawable/kids_icon_background.xml

# Adaptive foreground
{
    header 108 108
    icon_content
    echo '</vector>'
} > $R/drawable/kids_icon_foreground.xml

# Legacy icon (API 21-25): rounded square with everything, content scaled up to fill
{
    header 108 108
    echo '    <path android:pathData="M20,2 h68 a18,18 0 0 1 18,18 v68 a18,18 0 0 1 -18,18 h-68 a18,18 0 0 1 -18,-18 v-68 a18,18 0 0 1 18,-18 z" android:fillColor="#1F6F8B" />'
    echo '    <group android:pivotX="54" android:pivotY="54" android:scaleX="1.3" android:scaleY="1.3">'
    icon_content
    echo '    </group>'
    echo '</vector>'
} > $R/drawable/kids_icon_legacy.xml

# Leanback banner 320x180: the mark left, PT-PT big on the right
{
    header 320 180
    echo '    <path android:pathData="M0,0h320v180h-320z" android:fillColor="#1F6F8B" />'
    mark 90 94 70
    text "$KIDEO" $(p "240 - $KIDEO_W * 3.6 / 2") 72 3.6 '#FFFFFF' '#12355B' 0.8
    echo '</vector>'
} > $R/drawable/kids_banner.xml

# Browse badge (title) 240x100, transparent: the mark left, the Kideo wordmark right; KidsTheme adds the country badge below it
for style in plain web; do
    out=kids_logo; [ $style = web ] && out=kids_logo_web
    {
        header 240 100
        mark 50 54 44 $style
        # the wordmark beside the shield (the country badge - flag + code - is drawn below it at runtime, KidsTheme)
        text "$KIDEO" 100 16 3.4 '#FFFFFF' '#12355B' 0.7
        echo '</vector>'
    } > $R/drawable/$out.xml
done

# Core background (window, Leanback default): a plain navy-to-teal gradient (shape drawable, fine on API 21)
cat > $R/drawable/kids_theme_background.xml <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<!-- Kideo: neutral core background (the web hero uses kids_web_background) -->
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <gradient android:angle="315" android:startColor="#12355B" android:endColor="#1F6F8B" android:type="linear" />
</shape>
EOF

# Web hero background: deep blue, a large web top-right and a smaller one bottom-left
{
    header 640 400
    echo '    <path android:pathData="M0,0h640v400h-640z" android:fillColor="#0D3C8C" />'
    web 640 0 0.28 0.9 4.2
    web 0 400 0.22 1.5 2.0
    echo '</vector>'
} > $R/drawable/kids_web_background.xml

# Loader (replaces the spinning circle, hero big: ~60% of the drawable height): the hero swinging on a web line (AnimatedVectorDrawable, API 21+)
for style in plain web; do
    out=kids_loader_vector; [ $style = web ] && out=kids_loader_web_vector
    {
        header 120 120
        if [ $style = web ]; then
            echo '    <path android:pathData="M36,2 Q60,8 84,2" android:strokeColor="#FFFFFF" android:strokeAlpha="0.6" android:strokeWidth="1.5" android:strokeLineCap="round" />'
            echo '    <group android:name="swing" android:pivotX="60" android:pivotY="3" android:rotation="-15">'
            echo '        <path android:pathData="M60,3 L60,42" android:strokeColor="#FFFFFF" android:strokeWidth="1.8" android:strokeLineCap="round" />'
        else
            echo '    <group android:name="swing" android:pivotX="60" android:pivotY="118" android:rotation="-15">'
        fi
        hero 60 68 1.6
        [ $style = web ] && gloves 60 60 42 3.5 # the hands on the web line
        echo '    </group>'
        echo '</vector>'
    } > $R/drawable/$out.xml
done

mkdir -p $R/animator
cat > $R/animator/kids_loader_swing.xml <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<!-- Kideo loader: back and forth swing (~0.7 s per side) -->
<objectAnimator xmlns:android="http://schemas.android.com/apk/res/android"
    android:propertyName="rotation"
    android:valueType="floatType"
    android:valueFrom="-15"
    android:valueTo="15"
    android:duration="700"
    android:repeatCount="infinite"
    android:repeatMode="reverse"
    android:interpolator="@android:interpolator/accelerate_decelerate" />
EOF

# Overrides the spinner used by ProgressBarManager (Home/Channel loading and player buffering)
cat > $R/drawable/progress_large_holo.xml <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<!-- Kideo: original animated loader (the hero rocking) -->
<animated-vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:drawable="@drawable/kids_loader_vector">
    <target android:name="swing" android:animation="@animator/kids_loader_swing" />
</animated-vector>
EOF
cat > $R/drawable/progress_large_web.xml <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<!-- Kideo: web hero loader (the hero swinging on a web line) -->
<animated-vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:drawable="@drawable/kids_loader_web_vector">
    <target android:name="swing" android:animation="@animator/kids_loader_swing" />
</animated-vector>
EOF

# Standalone hero (quiz, celebrations): viewport around the character
{
    header 44 52
    hero 22 21 1
    echo '</vector>'
} > $R/drawable/kids_hero.xml

# Launch screen (first frame on a cold start, before any theme is known): plain background + the mark + PT-PT
{
    header 640 400
    echo '    <path android:pathData="M0,0h640v400h-640z" android:fillColor="#12355B" />'
    mark 320 180 105
    text "$KIDEO" $(p "320 - $KIDEO_W * 3.4 / 2") 300 3.4 '#FFFFFF' '#12355B' 0.8
    echo '</vector>'
} > $R/drawable/kids_splash.xml

# Mini flag (parent settings title)
{
    header 30 20
    flag 0 0 20
    echo '</vector>'
} > $R/drawable/kids_flag_pt.xml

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

# Legacy launcher icon, Leanback banner and Browse logo override the upstream PNGs (same names, stkids flavor only)
cp $R/drawable/kids_icon_legacy.xml $R/mipmap-nodpi/app_icon.xml
cp $R/drawable/kids_icon_legacy.xml $R/mipmap-nodpi/app_icon_alt.xml
cp $R/drawable/kids_banner.xml $R/mipmap-nodpi/app_banner.xml
cp $R/drawable/kids_logo.xml $R/mipmap-nodpi/app_logo.xml
echo done
