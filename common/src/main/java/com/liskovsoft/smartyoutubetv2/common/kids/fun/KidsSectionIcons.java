package com.liskovsoft.smartyoutubetv2.common.kids.fun;


import com.liskovsoft.smartyoutubetv2.common.kids.KidsStrings;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsFonts;
import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsVoice;

import java.util.Locale;

/**
 * SmartTubeKids navigation without reading: each Home row gets a big icon drawn in code (music note, TV, no-words
 * bubble, book, theatre mask, violin, leaf, ABC, ball, star, heart) and the hero says the row's name when the child
 * moves to another row or taps its title ("Canções!", "Desenhos animados!").
 */
public final class KidsSectionIcons {
    public static final int OTHER = 0;
    public static final int SONGS = 1;
    public static final int CARTOONS = 2;
    public static final int NO_WORDS = 3;
    public static final int STORIES = 4;
    public static final int THEATRE = 5;
    public static final int CONCERTS = 6;
    public static final int NATURE = 7;
    public static final int LEARN = 8;
    public static final int MOVE = 9;
    public static final int HIGHLIGHTS = 10;
    public static final int FAVORITES = 11;
    private static final int[] COLORS = {0xFF607D8B, 0xFF8E24AA, 0xFF1E88E5, 0xFF546E7A, 0xFF6D4C41, 0xFFD81B60, 0xFF5D4037,
            0xFF43A047, 0xFFF4511E, 0xFF00897B, 0xFFFFB300, 0xFFE53935};
    private static final String[] KEYS = {"row_mais", "row_cancoes", "row_desenhos", "row_sem_palavras", "row_historias",
            "row_teatro", "row_concertos", "row_natureza", "row_aprender", "row_mexer", "row_destaques", "row_favoritos"};
    private static final String[] PHRASES = {"Mais vídeos!", "Canções!", "Desenhos animados!", "Sem palavras!", "Histórias!",
            "Teatro!", "Concertos!", "Natureza e ciência!", "Vamos aprender!", "Vamos mexer!", "Destaques!", "Os teus favoritos!"};
    @Nullable
    private static KidsVoice sVoice;
    @Nullable
    private static String sLastTitle;
    private static long sLastSpokenMs;
    private static long sQuietUntilMs;

    private KidsSectionIcons() {
    }

    /**
     * Icon type from the row title (seed section names, 'Destaques', 'Favoritos')
     */
    public static int typeOf(Context context, @Nullable String title) {
        if (title == null) {
            return OTHER;
        }
        if (title.equals(KidsStrings.get(context, R.string.kids_highlights))) {
            return HIGHLIGHTS;
        }
        if (title.equals(KidsStrings.get(context, R.string.kids_favorites_row))) {
            return FAVORITES;
        }
        String s = title.toLowerCase(Locale.ROOT);
        if (s.contains("sem di") || s.contains("sem palavras")) {
            return NO_WORDS;
        }
        if (s.contains("clássica") || s.contains("classica") || s.contains("concerto")) {
            return CONCERTS;
        }
        if (s.contains("canç") || s.contains("cantiga") || s.contains("música") || s.contains("musica") || s.contains("embala")) {
            return SONGS;
        }
        if (s.contains("desenhos")) {
            return CARTOONS;
        }
        if (s.contains("contos") || s.contains("hist")) {
            return STORIES;
        }
        if (s.contains("teatro") || s.contains("marioneta")) {
            return THEATRE;
        }
        if (s.contains("ciência") || s.contains("ciencia") || s.contains("natureza") || s.contains("museu")) {
            return NATURE;
        }
        if (s.contains("aprender") || s.contains("letras")) {
            return LEARN;
        }
        if (s.contains("desporto") || s.contains("yoga") || s.contains("movimento")) {
            return MOVE;
        }
        return OTHER;
    }

    public static Drawable drawable(Context context, int type, int sizePx) {
        return new IconDrawable(context, type, sizePx);
    }

    /**
     * Nothing is said for a few seconds (e.g. while the Home appears and the hero greets)
     */
    public static void quietFor(long ms) {
        sQuietUntilMs = SystemClock.uptimeMillis() + ms;
    }

    /**
     * The child moved to another row (or tapped its title): the hero says its name
     */
    public static void onRowSelected(Context context, @Nullable String title, boolean tapped) {
        KidsData data = KidsData.instance(context);
        if (title == null || !data.isKidsBuild() || !data.isSpeechEnabled()) {
            return;
        }
        boolean changed = !title.equals(sLastTitle);
        boolean first = sLastTitle == null;
        sLastTitle = title;
        long now = SystemClock.uptimeMillis();
        if (!tapped && (first || !changed || now < sQuietUntilMs || now - sLastSpokenMs < 1_200)) {
            return;
        }
        sLastSpokenMs = now;
        int type = typeOf(context, title);
        if (sVoice == null) {
            sVoice = new KidsVoice(context);
        }
        sVoice.say(PHRASES[type], KEYS[type]);
    }

    /**
     * Round coloured badge with a white symbol, drawn in code (no emoji font on Android 5)
     */
    private static final class IconDrawable extends Drawable {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mPath = new Path();
        private final RectF mRect = new RectF();
        private final int mType;
        private final int mSize;
        private final android.graphics.Typeface mFont;

        IconDrawable(Context context, int type, int size) {
            mType = type;
            mSize = size;
            mFont = KidsFonts.bold(context);
        }

        @Override
        public int getIntrinsicWidth() {
            return mSize;
        }

        @Override
        public int getIntrinsicHeight() {
            return mSize;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            float s = Math.min(getBounds().width(), getBounds().height());
            float cx = getBounds().left + s / 2;
            float cy = getBounds().top + s / 2;
            float r = s / 2;
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(COLORS[mType]);
            canvas.drawCircle(cx, cy, r, mPaint);
            mPaint.setColor(0xFFFFFFFF);
            float u = r / 10; // drawing unit

            switch (mType) {
                case SONGS: // two beamed notes
                    canvas.drawCircle(cx - 3.5f * u, cy + 3.5f * u, 2.2f * u, mPaint);
                    canvas.drawCircle(cx + 3.5f * u, cy + 2.5f * u, 2.2f * u, mPaint);
                    canvas.drawRect(cx - 2f * u, cy - 5 * u, cx - 1f * u, cy + 3.5f * u, mPaint);
                    canvas.drawRect(cx + 5f * u, cy - 6 * u, cx + 6f * u, cy + 2.5f * u, mPaint);
                    poly(canvas, cx - 2f * u, cy - 5 * u, cx + 6 * u, cy - 6 * u, cx + 6 * u, cy - 4 * u, cx - 2f * u, cy - 3 * u);
                    break;
                case CARTOONS: // TV with antenna
                    stroke(1.2f * u);
                    canvas.drawLine(cx - 3 * u, cy - 7 * u, cx, cy - 4 * u, mPaint);
                    canvas.drawLine(cx + 3 * u, cy - 7 * u, cx, cy - 4 * u, mPaint);
                    fill();
                    mRect.set(cx - 6.5f * u, cy - 4 * u, cx + 6.5f * u, cy + 5.5f * u);
                    canvas.drawRoundRect(mRect, 1.5f * u, 1.5f * u, mPaint);
                    mPaint.setColor(COLORS[mType]);
                    mRect.set(cx - 5 * u, cy - 2.7f * u, cx + 3 * u, cy + 4.2f * u);
                    canvas.drawRoundRect(mRect, u, u, mPaint);
                    break;
                case NO_WORDS: // speech bubble, crossed out
                    mRect.set(cx - 6 * u, cy - 5 * u, cx + 6 * u, cy + 3 * u);
                    canvas.drawRoundRect(mRect, 3 * u, 3 * u, mPaint);
                    poly(canvas, cx - 3 * u, cy + 2 * u, cx - 4 * u, cy + 6 * u, cx, cy + 2.5f * u);
                    mPaint.setColor(0xFFE53935);
                    stroke(1.6f * u);
                    canvas.drawLine(cx - 6.5f * u, cy + 5 * u, cx + 6.5f * u, cy - 6 * u, mPaint);
                    break;
                case STORIES: // open book
                    poly(canvas, cx - 7 * u, cy - 4 * u, cx - 0.5f * u, cy - 2.5f * u, cx - 0.5f * u, cy + 5 * u, cx - 7 * u, cy + 3.5f * u);
                    poly(canvas, cx + 7 * u, cy - 4 * u, cx + 0.5f * u, cy - 2.5f * u, cx + 0.5f * u, cy + 5 * u, cx + 7 * u, cy + 3.5f * u);
                    break;
                case THEATRE: // smiling mask
                    canvas.drawCircle(cx, cy, 6 * u, mPaint);
                    mPaint.setColor(COLORS[mType]);
                    canvas.drawCircle(cx - 2.3f * u, cy - 1.5f * u, 1.2f * u, mPaint);
                    canvas.drawCircle(cx + 2.3f * u, cy - 1.5f * u, 1.2f * u, mPaint);
                    stroke(1.1f * u);
                    mRect.set(cx - 3 * u, cy - 1 * u, cx + 3 * u, cy + 3.5f * u);
                    canvas.drawArc(mRect, 20, 140, false, mPaint);
                    break;
                case CONCERTS: // violin
                    canvas.drawOval(new RectF(cx - 3.5f * u, cy - 1 * u, cx + 3.5f * u, cy + 6 * u), mPaint);
                    canvas.drawOval(new RectF(cx - 2.8f * u, cy - 4.5f * u, cx + 2.8f * u, cy + 1 * u), mPaint);
                    stroke(1.2f * u);
                    canvas.drawLine(cx, cy - 4 * u, cx + 3 * u, cy - 8 * u, mPaint);
                    canvas.drawLine(cx - 6 * u, cy + 6 * u, cx + 6 * u, cy - 5 * u, mPaint); // bow
                    break;
                case NATURE: // leaf
                    poly(canvas, cx - 5 * u, cy + 5 * u, cx - 6 * u, cy - 2 * u, cx, cy - 6.5f * u, cx + 6 * u, cy - 6 * u,
                            cx + 5 * u, cy + 1 * u, cx - 1 * u, cy + 5.5f * u);
                    mPaint.setColor(COLORS[mType]);
                    stroke(0.8f * u);
                    canvas.drawLine(cx - 5 * u, cy + 5 * u, cx + 4 * u, cy - 4.5f * u, mPaint);
                    break;
                case LEARN: // ABC
                    mPaint.setTypeface(mFont);
                    mPaint.setTextAlign(Paint.Align.CENTER);
                    mPaint.setTextSize(6.5f * u);
                    canvas.drawText("ABC", cx, cy + 2.3f * u, mPaint);
                    break;
                case MOVE: // ball
                    canvas.drawCircle(cx, cy, 6 * u, mPaint);
                    mPaint.setColor(COLORS[mType]);
                    stroke(0.9f * u);
                    canvas.drawLine(cx - 6 * u, cy, cx + 6 * u, cy, mPaint);
                    mRect.set(cx - 3 * u, cy - 6 * u, cx + 3 * u, cy + 6 * u);
                    canvas.drawOval(mRect, mPaint);
                    break;
                case HIGHLIGHTS: // star
                    star(canvas, cx, cy, 7 * u);
                    break;
                case FAVORITES: // heart
                    float w = 12 * u;
                    float left = cx - w / 2;
                    float top = cy - w * 0.42f;
                    mPath.reset();
                    mPath.moveTo(cx, top + w * 0.25f);
                    mPath.cubicTo(cx, top, left, top, left, top + w * 0.3f);
                    mPath.cubicTo(left, top + w * 0.55f, cx - w * 0.1f, top + w * 0.7f, cx, top + w * 0.88f);
                    mPath.cubicTo(cx + w * 0.1f, top + w * 0.7f, left + w, top + w * 0.55f, left + w, top + w * 0.3f);
                    mPath.cubicTo(left + w, top, cx, top, cx, top + w * 0.25f);
                    canvas.drawPath(mPath, mPaint);
                    break;
                default: // play
                    poly(canvas, cx - 3 * u, cy - 5 * u, cx + 5.5f * u, cy, cx - 3 * u, cy + 5 * u);
                    break;
            }
            fill();
        }

        private void stroke(float width) {
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeWidth(width);
            mPaint.setStrokeCap(Paint.Cap.ROUND);
        }

        private void fill() {
            mPaint.setStyle(Paint.Style.FILL);
        }

        private void poly(Canvas canvas, float... xy) {
            fill();
            mPath.reset();
            mPath.moveTo(xy[0], xy[1]);
            for (int i = 2; i < xy.length; i += 2) {
                mPath.lineTo(xy[i], xy[i + 1]);
            }
            mPath.close();
            canvas.drawPath(mPath, mPaint);
        }

        private void star(Canvas canvas, float cx, float cy, float r) {
            mPath.reset();
            for (int i = 0; i < 10; i++) {
                double a = -Math.PI / 2 + Math.PI * i / 5;
                float k = i % 2 == 0 ? 1 : 0.45f;
                float x = cx + (float) Math.cos(a) * r * k;
                float y = cy + (float) Math.sin(a) * r * k;
                if (i == 0) {
                    mPath.moveTo(x, y);
                } else {
                    mPath.lineTo(x, y);
                }
            }
            mPath.close();
            canvas.drawPath(mPath, mPaint);
        }

        @Override
        public void setAlpha(int alpha) {
            mPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            mPaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
