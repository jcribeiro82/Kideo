package com.liskovsoft.smartyoutubetv2.common.kids.quiz;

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
    private ImageView mHero;
    private KidsVoice mVoice;
    private int mTries;
    private boolean mDone;
    private boolean mResultSent;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mData = KidsData.instance(this);
        mQuestion = KidsQuestion.create(mData, new Random());

        setContentView(buildLayout());
        showVisual(false);

        mVoice = new KidsVoice(this);
        mHandler.postDelayed(() -> mVoice.say(mQuestion.prompt, mQuestion.clip), 300);
    }

    @Override
    protected void onDestroy() {
        mHandler.removeCallbacksAndMessages(null);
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

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(16), dp(8), dp(16), dp(8));
        root.addView(column, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Top: hero (>= 120 dp) + question
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        column.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mHero = new ImageView(this);
        int hero = getResources().getIdentifier("kids_hero", "drawable", getPackageName());
        if (hero != 0) {
            mHero.setImageResource(hero);
        }
        mHero.setScaleType(ImageView.ScaleType.FIT_CENTER);
        top.addView(mHero, new LinearLayout.LayoutParams(dp(110), dp(130)));

        TextView prompt = text(mQuestion.prompt, 34, Color.WHITE);
        prompt.setGravity(Gravity.CENTER_VERTICAL);
        prompt.setPadding(dp(16), 0, dp(16), 0);
        top.addView(prompt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView sticker = text("Vídeos hoje: " + mData.getVideosToday(), 20, YELLOW);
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
            row.addView(new KidsHandView(this, mQuestion.reinforceFingers), new LinearLayout.LayoutParams(width, dp(190)));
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
                    view = new KidsShapeView(this, mQuestion.visualB, mQuestion.visualA);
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

        mVisual.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
    }

    private void onAnswer(int index) {
        if (mDone) {
            return;
        }

        if (index == mQuestion.correct) {
            mDone = true;
            celebrate();
            return;
        }

        mTries++;
        KidsSfx.play(this, KidsSfx.WRONG);
        shake(mButtons[index]);

        if (mTries >= 3) { // never block: show the answer and continue
            mDone = true;
            mButtons[mQuestion.correct].setBackground(rounded(YELLOW, dp(24)));
            mFeedback.setText("É este!");
            mVoice.say("É este!", "r_e_este");
            mHandler.postDelayed(this::finishPassed, 2_000);
            return;
        }

        sLastRetry = pick(RETRY.length, sLastRetry);
        mFeedback.setText(RETRY[sLastRetry]);
        mVoice.say(RETRY[sLastRetry], "r_tenta_" + (sLastRetry + 1));

        if (mTries >= 2) { // hint: the right answer wiggles
            wiggle(mButtons[mQuestion.correct]);
        }
    }

    private void celebrate() {
        KidsSfx.play(this, KidsSfx.CORRECT);
        mButtons[mQuestion.correct].setBackground(rounded(YELLOW, dp(24)));
        sLastPraise = pick(PRAISE.length, sLastPraise);
        String praise = KidsManager.withName(this, PRAISE[sLastPraise]);
        mFeedback.setText(praise);
        mVoice.say(praise, "p_praise_" + (sLastPraise + 1));

        if (mData.isFunAnimationsEnabled()) {
            mHero.animate().scaleX(1.25f).scaleY(1.25f).translationY(-dp(12)).setDuration(250)
                    .withEndAction(() -> mHero.animate().scaleX(1f).scaleY(1f).translationY(0).setDuration(250).start())
                    .start();
        }

        long delay = 1_300;
        if (mQuestion.reinforceFingers > 0) { // link the number with fingers
            mHandler.postDelayed(() -> showVisual(true), 600);
            delay = 2_600;
        }

        mHandler.postDelayed(this::finishPassed, delay);
    }

    // Variants (same order as p_praise_N / r_tenta_N in tools/voice/phrases.txt), never the same twice in a row
    private static final String[] PRAISE = {"Boa, {name}!", "Muito bem, {name}!", "Conseguiste, {name}!",
            "És um campeão, {name}!", "Fantástico, {name}!"};
    private static final String[] RETRY = {"Opa! Tenta outra vez!", "Ui! Quase! Tenta outra vez!", "Oh, oh! Tenta outra vez!",
            "Ai, ai! Não foi desta! Tenta outra vez!", "Hmm... quase! Tenta outra vez!"};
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
        view.setTypeface(Typeface.DEFAULT_BOLD);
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
