package com.liskovsoft.smartyoutubetv2.common.kids;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsSfx;
import com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroRig;
import com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroView;
import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsScript;
import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsVoice;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * SmartTubeKids full screen hero scenes (landscape). The child can't read: everything is shown by the hero
 * (full body, ~70% of the screen height, centred) and said by the voice; the text is only secondary.
 * <ul>
 *     <li>BREAK: one exercise at a time. Its voice cue starts the matching movement, the cue is repeated halfway;
 *     a big pictogram of the exercise on the left and a progress ring on the right (no seconds counter).
 *     The child can't skip it; the parent (PIN) can.</li>
 *     <li>LIMIT: daily limit / bedtime: the hero waves goodbye (and yawns at bedtime). The parent (PIN) can add time.</li>
 *     <li>BLOCKED: a video that isn't allowed: the hero shrugs, then points at the big back button.</li>
 * </ul>
 */
public class KidsTimeActivity extends Activity {
    public static final String EXTRA_MODE = "kids_time_mode";
    public static final int MODE_LIMIT = 0;
    public static final int MODE_BREAK = 1;
    public static final int MODE_BLOCKED = 2;
    private static final int BLUE = 0xFF0D3C8C;
    private static final int YELLOW = 0xFFFFD54F;
    // Exercises: hero action, voice clip, secondary text
    private static final int[] EXERCISES = {KidsHeroRig.STRETCH_UP, KidsHeroRig.JUMP, KidsHeroRig.TOUCH_TOES, KidsHeroRig.TURN,
            KidsHeroRig.CLAP, KidsHeroRig.SHAKE_ARMS, KidsHeroRig.MARCH};
    private static final String[] CLIPS = {"ex_stretch", "ex_jump", "ex_toes", "ex_turn", "ex_clap", "ex_shake", "ex_march"};
    private static final int[] TEXTS = {R.string.kids_move_stretch, R.string.kids_move_jump, R.string.kids_move_toes,
            R.string.kids_move_turn, R.string.kids_move_clap, R.string.kids_move_shake, R.string.kids_move_march};
    private static final String[] NUMBERS = {"Um!", "Dois!", "Três!"};
    private int mMode;
    private KidsHeroView mHero;
    private KidsHeroView mPictogram;
    private ProgressRing mRing;
    private TextView mTitle;
    private TextView mSubtitle;
    private View mBackButton;
    private KidsVoice mVoice;
    private KidsScript mScript;
    private boolean mBreakDone;
    private final Runnable mGoodbyeLoop = this::goodbyeLoop;
    private final Runnable mRecheck = this::recheckLimit;
    private android.content.BroadcastReceiver mDateReceiver;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mMode = getIntent().getIntExtra(EXTRA_MODE, MODE_LIMIT);
        mVoice = new KidsVoice(this);
        setContentView(buildLayout());

        if (mMode == MODE_BREAK) {
            startBreak();
        } else if (mMode == MODE_BLOCKED) {
            startBlocked();
        } else {
            startGoodbye();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mMode == MODE_LIMIT) {
            recheckLimit(); // e.g. the tablet was left on this screen overnight
            registerDateReceiver();
        }
    }

    @Override
    protected void onPause() {
        mHero.removeCallbacks(mRecheck);
        if (mDateReceiver != null) {
            try {
                unregisterReceiver(mDateReceiver);
            } catch (Exception e) {
                // not registered
            }
            mDateReceiver = null;
        }
        super.onPause();
    }

    /**
     * The goodbye screen closes itself as soon as the limit isn't reached any more: a new day (the counters reset at
     * local midnight, extra time included), the parent gave time, or bedtime is over. Checked on resume, every minute,
     * right after midnight and when the date, time or time zone changes.
     */
    private void recheckLimit() {
        mHero.removeCallbacks(mRecheck);
        if (mMode != MODE_LIMIT || isFinishing() || KidsDemo.isActive()) {
            return;
        }
        if (!KidsScreenTime.isTimeOver(KidsData.instance(this))) {
            KidsPerf.log("screen time: limit no longer reached (%s), back to the Home", KidsData.today());
            finish();
            try {
                com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager.instance(this)
                        .startView(com.liskovsoft.smartyoutubetv2.common.app.views.BrowseView.class);
            } catch (Exception e) {
                // the Home is behind anyway
            }
            return;
        }
        java.util.Calendar midnight = java.util.Calendar.getInstance();
        midnight.add(java.util.Calendar.DAY_OF_MONTH, 1);
        midnight.set(java.util.Calendar.HOUR_OF_DAY, 0);
        midnight.set(java.util.Calendar.MINUTE, 0);
        midnight.set(java.util.Calendar.SECOND, 2);
        long untilMidnight = midnight.getTimeInMillis() - System.currentTimeMillis();
        mHero.postDelayed(mRecheck, Math.max(1_000, Math.min(60_000, untilMidnight)));
    }

    private void registerDateReceiver() {
        if (mDateReceiver != null) {
            return;
        }
        mDateReceiver = new android.content.BroadcastReceiver() {
            @Override
            public void onReceive(android.content.Context context, android.content.Intent intent) {
                recheckLimit();
            }
        };
        android.content.IntentFilter filter = new android.content.IntentFilter();
        filter.addAction(android.content.Intent.ACTION_DATE_CHANGED);
        filter.addAction(android.content.Intent.ACTION_TIME_CHANGED);
        filter.addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(mDateReceiver, filter);
    }

    @Override
    protected void onDestroy() {
        if (mScript != null) {
            mScript.cancel();
        }
        mHero.removeCallbacks(mGoodbyeLoop);
        if (mRing != null) {
            mRing.stop();
        }
        mVoice.release();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (mMode == MODE_BLOCKED) {
            super.onBackPressed();
        }
        // The child can't leave the break and goodbye screens. Parents use the button (PIN).
    }

    private FrameLayout buildLayout() {
        FrameLayout root = new FrameLayout(this);
        int bg = getResources().getIdentifier("kids_web_background", "drawable", getPackageName());
        if (bg != 0) {
            root.setBackgroundResource(bg);
        } else {
            root.setBackgroundColor(BLUE);
        }

        int screenW = getResources().getDisplayMetrics().widthPixels;
        int screenH = getResources().getDisplayMetrics().heightPixels;

        // The hero: full height (the figure itself is ~70% of the screen), centred
        mHero = new KidsHeroView(this);
        int heroGravity = mMode == MODE_BLOCKED ? Gravity.START | Gravity.CENTER_VERTICAL : Gravity.CENTER;
        FrameLayout.LayoutParams heroParams = new FrameLayout.LayoutParams((int) (screenW * 0.5f), ViewGroup.LayoutParams.MATCH_PARENT, heroGravity);
        if (mMode == MODE_BLOCKED) {
            heroParams.leftMargin = (int) (screenW * 0.08f);
        }
        root.addView(mHero, heroParams);
        mHero.setOnClapListener(() -> KidsSfx.play(this, KidsSfx.CLAP));

        // Secondary texts (small, top and bottom)
        mTitle = text("", 26, Color.WHITE);
        mTitle.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams titleParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        titleParams.topMargin = dp(10);
        root.addView(mTitle, titleParams);
        mSubtitle = text("", 22, YELLOW);
        mSubtitle.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams subtitleParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        subtitleParams.bottomMargin = dp(10);
        root.addView(mSubtitle, subtitleParams);

        int badge = (int) (screenH * 0.34f);
        if (mMode == MODE_BREAK) {
            // Big pictogram of the current exercise (left) and the progress ring (right)
            FrameLayout picto = new FrameLayout(this);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(0xFF1E88E5);
            circle.setStroke(dp(4), Color.WHITE);
            picto.setBackground(circle);
            mPictogram = new KidsHeroView(this);
            mPictogram.setPictogram(KidsHeroRig.IDLE);
            int pad = badge / 9;
            picto.setPadding(pad, pad, pad, pad);
            picto.addView(mPictogram, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            FrameLayout.LayoutParams pictoParams = new FrameLayout.LayoutParams(badge, badge, Gravity.START | Gravity.CENTER_VERTICAL);
            pictoParams.leftMargin = dp(28);
            root.addView(picto, pictoParams);

            mRing = new ProgressRing(this);
            FrameLayout.LayoutParams ringParams = new FrameLayout.LayoutParams(badge, badge, Gravity.END | Gravity.CENTER_VERTICAL);
            ringParams.rightMargin = dp(28);
            root.addView(mRing, ringParams);
        }

        if (mMode == MODE_BLOCKED) {
            // Big round "back" button (arrow, no text needed)
            ImageView back = new ImageView(this);
            int icon = getResources().getIdentifier("kids_back_button", "drawable", getPackageName());
            if (icon != 0) {
                back.setImageResource(icon);
            } else {
                GradientDrawable circle = new GradientDrawable();
                circle.setShape(GradientDrawable.OVAL);
                circle.setColor(0xFFD32F2F);
                back.setBackground(circle);
            }
            back.setScaleType(ImageView.ScaleType.FIT_CENTER);
            back.setContentDescription(KidsStrings.get(this, R.string.kids_back));
            back.setOnClickListener(v -> finish());
            back.setFocusable(true);
            int size = (int) (screenH * 0.36f);
            FrameLayout.LayoutParams backParams = new FrameLayout.LayoutParams(size, size, Gravity.END | Gravity.CENTER_VERTICAL);
            backParams.rightMargin = (int) (screenW * 0.1f);
            root.addView(back, backParams);
            mBackButton = back;
            back.requestFocus();
        } else {
            // Small parent button (PIN)
            TextView parents = text(KidsStrings.get(this, R.string.kids_parents_button), 18, Color.WHITE);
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
        }

        return root;
    }

    // Goodbye (daily limit / bedtime)

    private void startGoodbye() {
        boolean bedtime = KidsDemo.bedtime() != null ? KidsDemo.bedtime() : KidsScreenTime.isBedtime(KidsData.instance(this));
        String text = KidsManager.withName(this, getString(bedtime ? R.string.kids_bedtime_goodbye : R.string.kids_time_over));
        mTitle.setText(text);
        mSubtitle.setText(bedtime ? "" : KidsStrings.get(this, R.string.kids_time_over_sub));
        mScript = new KidsScript(mVoice, mHero);
        if (bedtime) {
            mScript.run(() -> mHero.play(KidsHeroRig.YAWN)).pause(1_500);
        }
        mScript.say(text, bedtime ? "bedtime" : "time_over", () -> mHero.play(KidsHeroRig.WAVE_BYE), 2_500)
                .onFinished(() -> mHero.postDelayed(mGoodbyeLoop, 2_000))
                .start();
    }

    /**
     * Keeps waving (and yawning at bedtime), quietly
     */
    private void goodbyeLoop() {
        boolean bedtime = KidsDemo.bedtime() != null ? KidsDemo.bedtime() : KidsScreenTime.isBedtime(KidsData.instance(this));
        mHero.play(bedtime && mHero.getAction() == KidsHeroRig.WAVE_BYE ? KidsHeroRig.YAWN : KidsHeroRig.WAVE_BYE);
        mHero.postDelayed(mGoodbyeLoop, 4_000);
    }

    // Blocked video

    private void startBlocked() {
        String text = KidsStrings.get(this, R.string.kids_blocked);
        String back = KidsStrings.get(this, R.string.kids_blocked_back);
        mTitle.setText(text);
        mScript = new KidsScript(mVoice, mHero);
        mScript.say(text, "blocked", () -> mHero.play(KidsHeroRig.SHRUG), 2_200)
                .say(back, "blocked_back", () -> {
                    mHero.pointAt(mBackButton);
                    wiggle(mBackButton);
                }, 1_500)
                .start();
    }

    // Movement break

    private void startBreak() {
        int durationSec = Math.max(20, KidsData.instance(this).getBreakDurationSec());
        int count = Math.max(2, Math.min(EXERCISES.length, Math.round((durationSec - 6) / 10f)));
        long exerciseMs = Math.max(8_000, Math.min(12_000, (durationSec - 6) * 1_000L / count));

        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < EXERCISES.length; i++) {
            order.add(i);
        }
        Collections.shuffle(order);
        if (KidsDemo.exercise() >= 0 && KidsDemo.exercise() < EXERCISES.length) { // screenshots: this exercise first
            order.remove(Integer.valueOf(KidsDemo.exercise()));
            order.add(0, KidsDemo.exercise());
        }

        String intro = KidsManager.withName(this, KidsStrings.get(this, R.string.kids_break_title));
        mTitle.setText(intro);
        mScript = new KidsScript(mVoice, mHero);
        mScript.say(intro, "break_start", () -> mHero.play(KidsHeroRig.SHAKE_ARMS), 2_500);

        for (int n = 0; n < count; n++) {
            int i = order.get(n);
            int action = EXERCISES[i];
            String cue = getString(TEXTS[i]);
            mScript.run(() -> {
                mPictogram.setPictogram(action);
                mSubtitle.setText(cue);
                mHero.play(KidsHeroRig.IDLE);
            });
            if (action == KidsHeroRig.JUMP) {
                // "Salta!" then one jump on each number, twice
                for (int round = 0; round < 2; round++) {
                    mScript.say(cue, CLIPS[i], null, 900);
                    for (int k = 0; k < 3; k++) {
                        mScript.say(NUMBERS[k], "n_" + (k + 1), mHero::jumpOnce, (long) (KidsHeroRig.JUMP_ONCE_SEC * 1000) + 150);
                    }
                }
            } else {
                mScript.say(cue, CLIPS[i], () -> mHero.play(action), exerciseMs / 2)
                        .say(cue, CLIPS[i], null, exerciseMs / 2); // the cue again halfway, the movement goes on
            }
        }

        String end = KidsManager.withName(this, KidsStrings.get(this, R.string.kids_break_end));
        mScript.run(() -> {
            mPictogram.setPictogram(KidsHeroRig.CHEER);
            mSubtitle.setText("");
            mTitle.setText(end);
        })
                .say(end, "break_end", () -> mHero.play(KidsHeroRig.CHEER), 2_000)
                .onFinished(this::finishBreak);

        mRing.start(4_000 + count * exerciseMs);
        mScript.start();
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
                KidsStrings.get(this, R.string.kids_time_add_15), o -> unlock(() -> data.addExtraMsToday(15 * 60_000L), dialog)));
        dialog.appendSingleButton(com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem.from(
                KidsStrings.get(this, R.string.kids_time_add_30), o -> unlock(() -> data.addExtraMsToday(30 * 60_000L), dialog)));
        dialog.appendSingleButton(com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem.from(
                KidsStrings.get(this, R.string.kids_time_unlock_day), o -> unlock(data::setUnlimitedToday, dialog)));
        dialog.showDialog(KidsStrings.get(this, R.string.kids_time));
    }

    private void unlock(Runnable action,
                        com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter dialog) {
        action.run();
        dialog.closeDialog();
        finish();
    }

    private static void wiggle(View view) {
        if (view == null) {
            return;
        }
        view.animate().scaleX(1.15f).scaleY(1.15f).setDuration(200).withEndAction(() ->
                view.animate().scaleX(1f).scaleY(1f).setDuration(200).start()).start();
    }

    private TextView text(String value, int sizeSp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTypeface(KidsFonts.bold(this));
        view.setShadowLayer(3, 0, 2, 0x99000000);
        return view;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    /**
     * Big ring that fills up during the break (instead of a seconds counter)
     */
    private static final class ProgressRing extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();
        private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path mStar = new android.graphics.Path();
        private float mProgress;
        private ValueAnimator mAnimator;

        ProgressRing(Context context) {
            super(context);
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeCap(Paint.Cap.ROUND);
        }

        void start(long durationMs) {
            stop();
            mAnimator = ValueAnimator.ofFloat(0, 1);
            mAnimator.setDuration(durationMs);
            mAnimator.setInterpolator(new LinearInterpolator());
            mAnimator.addUpdateListener(a -> {
                mProgress = (float) a.getAnimatedValue();
                invalidate();
            });
            mAnimator.start();
        }

        void stop() {
            if (mAnimator != null) {
                mAnimator.cancel();
                mAnimator = null;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float stroke = getWidth() * 0.12f;
            mRect.set(stroke, stroke, getWidth() - stroke, getHeight() - stroke);
            mPaint.setStrokeWidth(stroke);
            mPaint.setColor(0x55FFFFFF);
            canvas.drawOval(mRect, mPaint);
            mPaint.setColor(YELLOW);
            canvas.drawArc(mRect, -90, 360 * mProgress, false, mPaint);
            // A star in the middle that grows as the ring fills
            Paint fill = mFill;
            fill.setColor(YELLOW);
            float r = getWidth() * (0.12f + 0.14f * mProgress);
            android.graphics.Path star = mStar;
            star.reset();
            for (int i = 0; i < 10; i++) {
                double a = -Math.PI / 2 + Math.PI * i / 5;
                float k = i % 2 == 0 ? 1 : 0.45f;
                float x = getWidth() / 2f + (float) Math.cos(a) * r * k;
                float y = getHeight() / 2f + (float) Math.sin(a) * r * k;
                if (i == 0) {
                    star.moveTo(x, y);
                } else {
                    star.lineTo(x, y);
                }
            }
            star.close();
            canvas.drawPath(star, fill);
        }
    }
}
