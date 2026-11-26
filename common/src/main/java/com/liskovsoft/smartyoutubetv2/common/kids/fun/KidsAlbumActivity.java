package com.liskovsoft.smartyoutubetv2.common.kids.fun;


import com.liskovsoft.smartyoutubetv2.common.kids.KidsStrings;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.TextView;

import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsFonts;
import com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroRig;
import com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroView;
import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsScript;
import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsVoice;

/**
 * SmartTubeKids sticker album (opened by the child from the big album icon on the Home bar): the earned stickers in
 * colour, the next ones as faint discs, and the hero (full body) cheering next to them. No streaks, nothing to lose.
 */
public class KidsAlbumActivity extends Activity {
    private KidsVoice mVoice;
    private KidsScript mScript;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mVoice = new KidsVoice(this);

        FrameLayout root = new FrameLayout(this);
        int bg = getResources().getIdentifier("kids_web_background", "drawable", getPackageName());
        if (bg != 0) {
            root.setBackgroundResource(bg);
        } else {
            root.setBackgroundColor(0xFF0D3C8C);
        }

        int screenW = getResources().getDisplayMetrics().widthPixels;
        int screenH = getResources().getDisplayMetrics().heightPixels;

        // The hero on the left
        KidsHeroView hero = new KidsHeroView(this);
        root.addView(hero, new FrameLayout.LayoutParams((int) (screenW * 0.28f), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));

        // The album: 6 x 4 stickers
        int earned = KidsStickers.getCount(this);
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(6);
        int cell = Math.min((int) (screenW * 0.66f / 6), (int) (screenH * 0.82f / 4));
        int margin = cell / 14;
        for (int i = 0; i < KidsStickers.COUNT; i++) {
            View sticker = KidsStickers.create(this, i, i < earned);
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = cell - 2 * margin;
            params.height = cell - 2 * margin;
            params.setMargins(margin, margin, margin, margin);
            grid.addView(sticker, params);
            if (i == earned - 1) { // the newest one bounces
                sticker.setScaleX(0.6f);
                sticker.setScaleY(0.6f);
                sticker.animate().scaleX(1f).scaleY(1f).setStartDelay(400).setDuration(500).start();
            }
        }
        FrameLayout.LayoutParams gridParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL | Gravity.END);
        gridParams.rightMargin = (int) (screenW * 0.03f);
        root.addView(grid, gridParams);

        // Count (secondary) and a big back button (top-left)
        TextView count = new TextView(this);
        count.setText(earned + " / " + KidsStickers.COUNT);
        count.setTextColor(0xFFFFD54F);
        count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        count.setTypeface(KidsFonts.bold(this));
        FrameLayout.LayoutParams countParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        countParams.setMargins(0, (int) (8 * getResources().getDisplayMetrics().density), (int) (screenW * 0.04f), 0);
        root.addView(count, countParams);

        ImageView back = new ImageView(this);
        int icon = getResources().getIdentifier("kids_back_button", "drawable", getPackageName());
        if (icon != 0) {
            back.setImageResource(icon);
        } else {
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(Color.RED);
            back.setBackground(circle);
        }
        back.setContentDescription(KidsStrings.get(this, R.string.kids_back));
        back.setOnClickListener(v -> finish());
        int size = (int) (64 * getResources().getDisplayMetrics().density);
        FrameLayout.LayoutParams backParams = new FrameLayout.LayoutParams(size, size, Gravity.TOP | Gravity.START);
        backParams.setMargins(size / 4, size / 4, 0, 0);
        root.addView(back, backParams);

        setContentView(root);

        String text = KidsStrings.get(this, R.string.kids_album);
        mScript = new KidsScript(mVoice, hero);
        mScript.say(text, "album", () -> hero.play(earned > 0 ? KidsHeroRig.CHEER : KidsHeroRig.WAVE_BYE), 2_500)
                .run(() -> hero.play(KidsHeroRig.IDLE));
        hero.postDelayed(mScript::start, 400);
    }

    @Override
    protected void onDestroy() {
        if (mScript != null) {
            mScript.cancel();
        }
        mVoice.release();
        super.onDestroy();
    }
}
