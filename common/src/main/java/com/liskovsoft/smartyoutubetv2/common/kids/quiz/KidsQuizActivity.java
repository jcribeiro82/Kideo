package com.liskovsoft.smartyoutubetv2.common.kids.quiz;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsStrings;
import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsPhraseBook;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsFonts;
import com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroRig;
import com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroView;
import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsScript;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsManager;
import com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsSfx;
import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsVoice;

import java.util.Random;

/**
 * SmartTubeKids learning challenge screen (landscape, built in code, no bitmaps).<br/>
 * Right answer: celebration, then the video starts. Wrong answer: "Tenta outra vez!", hint after 2 tries,
 * answer shown after 3 tries and the video starts anyway. Back cancels the video.
 */
public class KidsQuizActivity extends Activity {
    private static final int BLUE = 0xFF0D3C8C;
    private static final int BUTTON = 0xFFFFFFFF;
    private static final int INK = 0xFF1A237E;
    private static final int YELLOW = 0xFFFFD54F;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private KidsQuestion mQuestion;
    private KidsData mData;
    private final View[] mButtons = new View[3];
    private FrameLayout mVisual;
    private TextView mFeedback;
    private KidsHeroView mHero;
    private KidsVoice mVoice;
    private KidsScript mScript;
    private View mAnswersRow;
    @androidx.annotation.Nullable
    private KidsShapeView mCountView;
    private int mTries;
    private boolean mDone;
    private boolean mResultSent;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mData = KidsData.instance(this);
        String demo = com.liskovsoft.smartyoutubetv2.common.kids.KidsDemo.quizCategory(); // screenshots (debug builds)
        mQuestion = demo != null ? KidsQuestion.create(demo, 5, false, new Random(), KidsQuestion.content(this))
                : KidsQuestion.create(mData, new Random(), KidsQuestion.content(this));

        setContentView(buildLayout());
        showVisual(false);

        mVoice = new KidsVoice(this);
        mHandler.postDelayed(this::intro, 300);
    }

    @Override
    protected void onDestroy() {
        mHandler.removeCallbacksAndMessages(null);
        if (mScript != null) {
            mScript.cancel();
        }
        if (mVoice != null) {
            mVoice.release();
        }
        sendResult(false); // closed without finishing (back etc): no video
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        sendResult(false);
        super.onBackPressed();
    }

    private View buildLayout() {
        FrameLayout root = new FrameLayout(this);
        int bg = getResources().getIdentifier("kids_web_background", "drawable", getPackageName());
        if (bg != 0) {
            root.setBackgroundResource(bg);
        } else {
            root.setBackgroundColor(BLUE);
        }

        // Left: the hero, full body (~70% of the screen height): points, counts, cheers
        int heroWidth = (int) (getResources().getDisplayMetrics().widthPixels * 0.32f);
        mHero = new KidsHeroView(this);
        root.addView(mHero, new FrameLayout.LayoutParams(heroWidth, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(8), dp(8), dp(16), dp(8));
        FrameLayout.LayoutParams columnParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        columnParams.leftMargin = heroWidth;
        root.addView(column, columnParams);

        // Top: the question (secondary: the voice says it)
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        column.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView prompt = text(mQuestion.prompt, 28, Color.WHITE);
        prompt.setGravity(Gravity.CENTER_VERTICAL);
        prompt.setPadding(dp(16), 0, dp(16), 0);
        top.addView(prompt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView sticker = text(KidsStrings.get(this, com.liskovsoft.smartyoutubetv2.common.R.string.kids_quiz_videos_today, mData.getVideosToday()), 20, YELLOW);
        top.addView(sticker, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Middle: what to count / look at
        mVisual = new FrameLayout(this);
        column.addView(mVisual, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        // Feedback line
        mFeedback = text("", 26, YELLOW);
        mFeedback.setGravity(Gravity.CENTER);
        column.addView(mFeedback, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Bottom: 3 big answers
        LinearLayout answers = new LinearLayout(this);
        answers.setOrientation(LinearLayout.HORIZONTAL);
        column.addView(answers, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150)));
        mAnswersRow = answers;

        for (int i = 0; i < 3; i++) {
            View button = createAnswer(i);
            final int index = i;
            button.setOnClickListener(v -> onAnswer(index));
            button.setFocusable(true);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            params.setMargins(dp(10), dp(6), dp(10), dp(6));
            answers.addView(button, params);
            mButtons[i] = button;
        }

        mButtons[0].requestFocus();

        return root;
    }

    private View createAnswer(int i) {
        FrameLayout button = new FrameLayout(this);
        button.setBackground(rounded(BUTTON, dp(24)));
        int pad = dp(8);
        button.setPadding(pad, pad, pad, pad);

        View content;
        switch (mQuestion.optionType) {
            case KidsQuestion.OPTION_COLOR:
                View swatch = new View(this);
                GradientDrawable circle = new GradientDrawable();
                circle.setShape(GradientDrawable.OVAL);
                circle.setColor(mQuestion.optionValues[i]);
                circle.setStroke(dp(3), INK);
                swatch.setBackground(circle);
                button.addView(swatch, new FrameLayout.LayoutParams(dp(110), dp(110), Gravity.CENTER));
                return button;
            case KidsQuestion.OPTION_HAND:
                content = new KidsHandView(this, mQuestion.optionValues[i]);
                break;
            case KidsQuestion.OPTION_DOMINO:
                content = new KidsDominoView(this, mQuestion.optionValues[i], -1);
                break;
            case KidsQuestion.OPTION_OBJECTS:
                content = new KidsShapeView(this, mQuestion.optionObject, mQuestion.optionValues[i]);
                break;
            case KidsQuestion.OPTION_SHAPE:
                content = new KidsShapeView(this, mQuestion.optionValues[i], 1);
                break;
            case KidsQuestion.OPTION_ANIMAL:
                content = new KidsAnimalView(this, mQuestion.optionValues[i]);
                break;
            case KidsQuestion.OPTION_SILHOUETTE:
                content = new KidsShapeView(this, mQuestion.optionValues[i], 1).setSilhouette(true);
                break;
            case KidsQuestion.OPTION_SIZED:
                content = new KidsShapeView(this, mQuestion.optionObject, 1).setObjectScale(mQuestion.optionValues[i] / 100f);
                break;
            case KidsQuestion.OPTION_TEXT:
            default:
                boolean longText = mQuestion.optionTexts[i].length() > 3;
                TextView label = text(mQuestion.optionTexts[i], longText ? 28 : 64, INK);
                label.setGravity(Gravity.CENTER);
                content = label;
                break;
        }

        button.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return button;
    }

    private void showVisual(boolean reinforcement) {
        mVisual.removeAllViews();
        View view;

        if (reinforcement) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER);
            TextView number = text(mQuestion.reinforceFingers + " =", 56, Color.WHITE);
            row.addView(number);
            int width = mQuestion.reinforceFingers > 5 ? dp(300) : dp(160);
            int handHeight = (int) (getResources().getDisplayMetrics().heightPixels * 0.4f);
            width = (int) (handHeight * (mQuestion.reinforceFingers > 5 ? 1.75f : 0.8f));
            row.addView(new KidsHandView(this, mQuestion.reinforceFingers), new LinearLayout.LayoutParams(width, handHeight));
            view = row;
        } else {
            switch (mQuestion.visual) {
                case KidsQuestion.VISUAL_TEXT:
                    TextView emoji = text(mQuestion.visualText, mQuestion.visualText.length() > 20 ? 44 : 64, Color.WHITE);
                    emoji.setGravity(Gravity.CENTER);
                    view = emoji;
                    break;
                case KidsQuestion.VISUAL_HAND:
                    view = new KidsHandView(this, mQuestion.visualA);
                    break;
                case KidsQuestion.VISUAL_OBJECTS:
                    mCountView = new KidsShapeView(this, mQuestion.visualB, mQuestion.visualA);
                    view = mCountView;
                    break;
                case KidsQuestion.VISUAL_DOMINO_HALF:
                    view = new KidsDominoView(this, mQuestion.visualA, -1);
                    break;
                case KidsQuestion.VISUAL_DOMINO_TILE:
                    view = new KidsDominoView(this, mQuestion.visualA, mQuestion.visualB);
                    break;
                default:
                    return;
            }
        }

        int height = view instanceof KidsHandView ? (int) (getResources().getDisplayMetrics().heightPixels * 0.45f)
                : ViewGroup.LayoutParams.MATCH_PARENT; // the counting hand: big (45% of the screen)
        mVisual.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height, Gravity.CENTER));
    }

    /**
     * The question: the voice asks while the hero points at what to look at (the picture, or the answers).
     * Optionally (parents) the hero counts the objects first.
     */
    private void intro() {
        mScript = new KidsScript(mVoice, mHero);
        mScript.say(mQuestion.prompt, mQuestion.clip, this::pointAtQuestion, 600);
        if (mData.isQuizDemoEnabled() && canCountTogether()) {
            addCountTogether(mScript);
        }
        mScript.run(() -> mHero.play(KidsHeroRig.IDLE)).start();
    }

    /**
     * Counting questions: the hero points at each object in turn while the voice counts
     */
    private boolean canCountTogether() {
        return mCountView != null && mQuestion.clip != null && mQuestion.clip.startsWith("q_quantos_")
                && mQuestion.visualA >= 1 && mQuestion.visualA <= 20;
    }

    private void addCountTogether(KidsScript script) {
        String together = getString(com.liskovsoft.smartyoutubetv2.common.R.string.kids_count_together);
        script.say(together, "q_conta_comigo", () -> mHero.play(KidsHeroRig.IDLE), 300);
        for (int i = 0; i < mQuestion.visualA; i++) {
            final int index = i;
            script.say(NUMBER_WORDS[i + 1], "n_" + (i + 1), () -> {
                mCountView.setHighlight(index);
                float[] c = mCountView.getObjectCenter(index);
                mHero.pointAt(mCountView, c[0], c[1]);
            }, 750);
        }
        script.run(() -> mCountView.setHighlight(-1));
        script.say(mQuestion.prompt, mQuestion.clip, () -> mHero.pointAt(mAnswersRow), 400);
    }

    private void pointAtQuestion() {
        View visual = mVisual.getChildCount() > 0 ? mVisual : null;
        mHero.pointAt(visual != null ? visual : mAnswersRow);
    }

    private void onAnswer(int index) {
        if (mDone) {
            return;
        }

        if (mScript != null) {
            mScript.cancel(); // the child answered: the hero stops talking
        }
        if (mCountView != null) {
            mCountView.setHighlight(-1);
        }

        if (index == mQuestion.correct) {
            mDone = true;
            celebrate();
            return;
        }

        mTries++;
        KidsSfx.play(this, KidsSfx.WRONG);
        shake(mButtons[index]);

        mScript = new KidsScript(mVoice, mHero);

        if (mTries >= 3) { // never block: show the answer and continue
            mDone = true;
            mData.onQuizResult(false); // adaptive difficulty: a missed question
            mButtons[mQuestion.correct].setBackground(rounded(YELLOW, dp(24)));
            mFeedback.setText("É este!");
            mScript.say("É este!", "r_e_este", () -> mHero.pointAt(mButtons[mQuestion.correct]), 1_800)
                    .onFinished(this::finishPassed)
                    .start();
            return;
        }

        // Kind "no": the hero shakes his head, then shows again (counts with the child, or points and repeats)
        sLastRetry = pick(RETRY_COUNT, sLastRetry);
        String retry = KidsManager.withName(this, KidsPhraseBook.template(this, "r_tenta_" + (sLastRetry + 1)));
        mFeedback.setText(retry);
        mScript.say(retry, "r_tenta_" + (sLastRetry + 1), () -> mHero.play(KidsHeroRig.SHAKE_HEAD), 1_200);
        if (canCountTogether()) {
            addCountTogether(mScript);
        } else {
            mScript.say(mQuestion.prompt, mQuestion.clip, this::pointAtQuestion, 600);
        }
        if (mTries >= 2) { // hint: the right answer wiggles and the hero points at it
            mScript.run(() -> {
                wiggle(mButtons[mQuestion.correct]);
                mHero.pointAt(mButtons[mQuestion.correct]);
            });
        }
        mScript.start();
    }

    private void celebrate() {
        KidsSfx.play(this, KidsSfx.CORRECT);
        if (mTries == 0) {
            mData.onQuizResult(true); // adaptive difficulty: right on the first try
        }
        mButtons[mQuestion.correct].setBackground(rounded(YELLOW, dp(24)));
        sLastPraise = pick(PRAISE_COUNT, sLastPraise);
        String praise = KidsManager.withName(this, KidsPhraseBook.template(this, "p_praise_" + (sLastPraise + 1)));
        mFeedback.setText(praise);
        mFeedback.setTypeface(KidsFonts.fun(this));

        long delay = 1_300;
        if (mQuestion.reinforceFingers > 0) { // link the number with fingers
            mHandler.postDelayed(() -> showVisual(true), 600);
            delay = 2_600;
        }

        // A new sticker for the album flies in (one per completed challenge)
        int sticker = com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsStickers.earn(this);
        if (sticker >= 0) {
            showNewSticker(sticker);
            com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsChatter.onStickerEarned();
            delay = Math.max(delay, 2_200);
        }

        // The hero jumps and cheers while the voice praises; the video starts after the praise
        mScript = new KidsScript(mVoice, mHero);
        mScript.say(praise, "p_praise_" + (sLastPraise + 1), () -> mHero.play(KidsHeroRig.CHEER), delay)
                .onFinished(this::finishPassed)
                .start();
    }

    private void showNewSticker(int index) {
        ViewGroup content = findViewById(android.R.id.content);
        if (content == null) {
            return;
        }
        int size = (int) (getResources().getDisplayMetrics().heightPixels * 0.34f);
        View sticker = com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsStickers.create(this, index, true);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(size, size, Gravity.CENTER);
        content.addView(sticker, params);
        sticker.setScaleX(0);
        sticker.setScaleY(0);
        sticker.setRotation(-30);
        sticker.animate().scaleX(1).scaleY(1).rotation(0).setStartDelay(500).setDuration(450).start();
        KidsSfx.play(this, KidsSfx.CONFETTI);
    }

    private static final String[] NUMBER_WORDS = {"Zero!", "Um!", "Dois!", "Três!", "Quatro!", "Cinco!", "Seis!", "Sete!",
            "Oito!", "Nove!", "Dez!", "Onze!", "Doze!", "Treze!", "Catorze!", "Quinze!", "Dezasseis!", "Dezassete!",
            "Dezoito!", "Dezanove!", "Vinte!"};

    // Variants (same order as p_praise_N / r_tenta_N in tools/voice/phrases.txt), never the same twice in a row
    private static final int PRAISE_COUNT = 5; // p_praise_1..5 in the phrase list
    private static final int RETRY_COUNT = 5; // r_tenta_1..5
    private static int sLastPraise = -1;
    private static int sLastRetry = -1;

    private static int pick(int size, int previous) {
        int index;
        do {
            index = new Random().nextInt(size);
        } while (size > 1 && index == previous);
        return index;
    }

    private void finishPassed() {
        sendResult(true);
        finish();
    }

    private void sendResult(boolean passed) {
        if (mResultSent) {
            return;
        }

        mResultSent = true;
        KidsQuiz.onFinished(passed);
    }

    private void shake(View view) {
        if (!mData.isFunAnimationsEnabled()) {
            return;
        }
        view.animate().translationX(dp(10)).setDuration(60).withEndAction(() ->
                view.animate().translationX(-dp(10)).setDuration(60).withEndAction(() ->
                        view.animate().translationX(0).setDuration(60).start()).start()).start();
    }

    private void wiggle(View view) {
        view.animate().rotation(6).scaleX(1.06f).scaleY(1.06f).setDuration(120).withEndAction(() ->
                view.animate().rotation(-6).setDuration(120).withEndAction(() ->
                        view.animate().rotation(0).scaleX(1f).scaleY(1f).setDuration(120).start()).start()).start();
    }

    private TextView text(String value, int sizeSp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTypeface(KidsFonts.bold(this));
        return view;
    }

    private Drawable rounded(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        drawable.setStroke(dp(3), INK);
        return drawable;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
