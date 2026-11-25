package com.liskovsoft.smartyoutubetv2.common.kids;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsVoice;

/**
 * SmartTubeKids full screen messages with the hero (landscape):
 * <ul>
 *     <li>LIMIT: daily limit / bedtime reached. Stays on screen; the parent (PIN) can add 15/30 min or unlock the day.</li>
 *     <li>BREAK: movement break (stretch, jump, touch toes) for a few seconds, then the video starts.
 *     The child can't skip it; the parent (PIN) can.</li>
 * </ul>
 */
public class KidsTimeActivity extends Activity {
    public static final String EXTRA_MODE = "kids_time_mode";
    public static final int MODE_LIMIT = 0;
    public static final int MODE_BREAK = 1;
    private static final int BLUE = 0xFF0D3C8C;
    private static final int YELLOW = 0xFFFFD54F;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private int mMode;
    private ImageView mHero;
    private TextView mTitle;
    private TextView mSubtitle;
    private ValueAnimator mAnimator;
    private int mSecondsLeft;
    private boolean mBreakDone;
    private KidsVoice mVoice;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mMode = getIntent().getIntExtra(EXTRA_MODE, MODE_LIMIT);
        mVoice = new KidsVoice(this);
        setContentView(buildLayout());

        if (mMode == MODE_BREAK) {
            startBreak();
        } else {
            startGoodbye();
        }
    }

    @Override
    protected void onDestroy() {
        mHandler.removeCallbacksAndMessages(null);
        if (mAnimator != null) {
            mAnimator.cancel();
        }
        mVoice.release();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        // The child can't leave these screens. Parents use the button (PIN).
    }

    private FrameLayout buildLayout() {
        FrameLayout root = new FrameLayout(this);
        int bg = getResources().getIdentifier("kids_web_background", "drawable", getPackageName());
        if (bg != 0) {
            root.setBackgroundResource(bg);
        } else {
            root.setBackgroundColor(BLUE);
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        root.addView(row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Hero: at least a quarter of the screen height
        mHero = new ImageView(this);
        int hero = getResources().getIdentifier("kids_hero", "drawable", getPackageName());
        if (hero != 0) {
            mHero.setImageResource(hero);
        }
        mHero.setScaleType(ImageView.ScaleType.FIT_CENTER);
        row.addView(mHero, new LinearLayout.LayoutParams(dp(220), dp(260)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(24), 0, dp(24), 0);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        mTitle = text("", 40, Color.WHITE);
        texts.addView(mTitle);
        mSubtitle = text("", 28, YELLOW);
        texts.addView(mSubtitle);

        // Small parent button (PIN)
        TextView parents = text(getString(R.string.kids_parents_button), 18, Color.WHITE);
        GradientDrawable bgButton = new GradientDrawable();
        bgButton.setColor(0x55000000);
        bgButton.setCornerRadius(dp(18));
        parents.setBackground(bgButton);
        parents.setPadding(dp(16), dp(8), dp(16), dp(8));
        parents.setOnClickListener(v -> KidsManager.checkParentPin(this, this::onParentUnlocked));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END);
        params.setMargins(dp(16), dp(16), dp(16), dp(16));
        root.addView(parents, params);

        return root;
    }

    private void startGoodbye() {
        String title = KidsManager.withName(this, getString(R.string.kids_time_over));
        mTitle.setText(title);
        mSubtitle.setText(R.string.kids_time_over_sub);
        mVoice.say(title, "time_over");
        animateHero(new float[] {0, -12, 12, -12, 0}, 1_600, true); // waving
    }

    private void startBreak() {
        mSecondsLeft = Math.max(10, KidsData.instance(this).getBreakDurationSec());
        mTitle.setText(KidsManager.withName(this, getString(R.string.kids_break_title)));
        mVoice.say(mTitle.getText().toString(), "break_start");
        nextMove(0);
        mHandler.post(this::countdown);
    }

    private void countdown() {
        if (mSecondsLeft <= 0) {
            finishBreak();
            return;
        }
        mSecondsLeft--;
        mHandler.postDelayed(this::countdown, 1_000);
    }

    /**
     * Stretch arms, jump, touch toes... every 8 s
     */
    private void nextMove(int index) {
        if (mBreakDone) {
            return;
        }

        int[] moves = {R.string.kids_move_stretch, R.string.kids_move_jump, R.string.kids_move_toes, R.string.kids_move_turn};
        String[] clips = {"move_stretch", "move_jump", "move_toes", "move_turn"};
        int move = index % moves.length;
        mSubtitle.setText(moves[move]);
        mVoice.say(getString(moves[move]), clips[move]);

        if (mAnimator != null) {
            mAnimator.cancel();
        }
        mHero.setScaleX(1f);
        mHero.setScaleY(1f);
        mHero.setTranslationY(0);
        mHero.setRotation(0);

        switch (move) {
            case 0: // stretch: grow tall
                mAnimator = ValueAnimator.ofFloat(1f, 1.18f);
                mAnimator.addUpdateListener(a -> {
                    float v = (float) a.getAnimatedValue();
                    mHero.setScaleY(v);
                    mHero.setScaleX(2f - v);
                });
                break;
            case 1: // jump
                mAnimator = ValueAnimator.ofFloat(0, -dp(60));
                mAnimator.addUpdateListener(a -> mHero.setTranslationY((float) a.getAnimatedValue()));
                break;
            case 2: // touch toes: bend down
                mAnimator = ValueAnimator.ofFloat(1f, 0.8f);
                mAnimator.addUpdateListener(a -> {
                    float v = (float) a.getAnimatedValue();
                    mHero.setScaleY(v);
                    mHero.setTranslationY((1f - v) * dp(130));
                });
                break;
            default: // turn around
                animateHero(new float[] {0, 20, -20, 0}, 1_200, false);
                mHandler.postDelayed(() -> nextMove(index + 1), 8_000);
                return;
        }

        mAnimator.setDuration(600);
        mAnimator.setRepeatMode(ValueAnimator.REVERSE);
        mAnimator.setRepeatCount(ValueAnimator.INFINITE);
        mAnimator.start();
        mHandler.postDelayed(() -> nextMove(index + 1), 8_000);
    }

    private void animateHero(float[] rotations, long duration, boolean infinite) {
        if (mAnimator != null) {
            mAnimator.cancel();
        }
        mAnimator = ValueAnimator.ofFloat(rotations);
        mAnimator.setInterpolator(new LinearInterpolator());
        mAnimator.setDuration(duration);
        mAnimator.setRepeatCount(infinite ? ValueAnimator.INFINITE : 3);
        mAnimator.addUpdateListener(a -> mHero.setRotation((float) a.getAnimatedValue()));
        mAnimator.start();
    }

    private void finishBreak() {
        if (mBreakDone) {
            return;
        }
        mBreakDone = true;
        finish();
        KidsScreenTime.onBreakFinished(getApplicationContext());
    }

    private void onParentUnlocked() {
        if (mMode == MODE_BREAK) {
            finishBreak();
            return;
        }

        com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter dialog =
                com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter.instance(this);
        KidsData data = KidsData.instance(this);
        dialog.appendSingleButton(com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem.from(
                getString(R.string.kids_time_add_15), o -> unlock(() -> data.addExtraMsToday(15 * 60_000L), dialog)));
        dialog.appendSingleButton(com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem.from(
                getString(R.string.kids_time_add_30), o -> unlock(() -> data.addExtraMsToday(30 * 60_000L), dialog)));
        dialog.appendSingleButton(com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem.from(
                getString(R.string.kids_time_unlock_day), o -> unlock(data::setUnlimitedToday, dialog)));
        dialog.showDialog(getString(R.string.kids_time));
    }

    private void unlock(Runnable action,
                        com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter dialog) {
        action.run();
        dialog.closeDialog();
        finish();
    }

    private TextView text(String value, int sizeSp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setShadowLayer(3, 0, 2, 0x99000000);
        return view;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
