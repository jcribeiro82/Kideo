package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.browse;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.graphics.Typeface;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.leanback.widget.SearchOrbView;
import androidx.leanback.widget.SearchOrbView.Colors;
import androidx.leanback.widget.TitleView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.target.SimpleTarget;
import com.bumptech.glide.request.transition.Transition;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.locale.LocaleUtility;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AccountSelectionPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.AccountSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.LanguageSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsFonts;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsManager;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.AccountChangeListener;
import com.liskovsoft.smartyoutubetv2.common.prefs.common.DataChangeBase.OnDataChange;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.mod.leanback.playerglue.tooltips.TooltipCompatHandler;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.search.LongClickSearchOrbView;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.time.DateTimeView;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import java.util.Locale;

import static androidx.leanback.widget.TitleViewAdapter.BRANDING_VIEW_VISIBLE;
import static androidx.leanback.widget.TitleViewAdapter.FULL_VIEW_VISIBLE;
import static androidx.leanback.widget.TitleViewAdapter.SEARCH_VIEW_VISIBLE;

/**
 * View that supports dpad navigation between children<br/>
 * NOTE: You should set android:nextFocusLeft and android:nextFocusRight<br/>
 * https://stackoverflow.com/questions/38169378/use-multiple-orb-buttons-or-other-buttons-in-the-leanbacks-title-view<br/>
 * https://stackoverflow.com/questions/40802470/add-button-to-browsefragment
 */
public class NavigateTitleView extends TitleView implements OnDataChange, AccountChangeListener {
    private LongClickSearchOrbView mAccountView;
    private SearchOrbView mLanguageView;
    private SearchOrbView mExitPip;
    private TextView mPipTitle;
    private TextView mKidsGreeting;
    private View mKidsAlbum;
    private int mSearchVisibility = View.INVISIBLE;
    private int mBrandingVisibility = View.INVISIBLE;
    private DateTimeView mGlobalClock;
    private DateTimeView mGlobalDate;
    private SearchOrbView mSearchOrbView;
    private boolean mInitDone;
    private int mFlags = FULL_VIEW_VISIBLE;
    private int mIconWidth;
    private int mIconHeight;
    private boolean mIsSearchOrbEnabled;
    private boolean mIsAccountViewEnabled;
    private boolean mIsLanguageViewEnabled;
    private boolean mIsGlobalClockEnabled;

    public NavigateTitleView(Context context) {
        super(context);
    }

    public NavigateTitleView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public NavigateTitleView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        // findViewById is null in constructor. Init mAccountView later.
    }

    @Override
    public View focusSearch(View focused, int direction) {
        View nextFoundFocusableViewInLayout = null;

        // Only concerned about focusing left and right at the moment
        if (direction == View.FOCUS_LEFT || direction == View.FOCUS_RIGHT) {

            // Try to find the next focusable item in this layout for the supplied direction
            int nextFoundFocusableViewInLayoutId = -1;
            switch(direction) {
                case View.FOCUS_LEFT :
                    nextFoundFocusableViewInLayoutId = focused.getNextFocusLeftId();
                    break;
                case View.FOCUS_RIGHT :
                    nextFoundFocusableViewInLayoutId = focused.getNextFocusRightId();
                    break;
            }

            // View id for next focus direction found....get the View
            if (nextFoundFocusableViewInLayoutId != -1) {
                nextFoundFocusableViewInLayout = findViewById(nextFoundFocusableViewInLayoutId);
            }
        }

        //  Return the found View in the layout if it's focusable
        if (nextFoundFocusableViewInLayout != null && nextFoundFocusableViewInLayout != focused && nextFoundFocusableViewInLayout.isFocusable()) {
            if (nextFoundFocusableViewInLayout.getVisibility() == View.VISIBLE) {
                return nextFoundFocusableViewInLayout;
            } else {
                return focusSearch(nextFoundFocusableViewInLayout, direction);
            }
        } else {
            // No focusable view found in layout...propagate to super (should invoke the BrowseFrameLayout.OnFocusSearchListener
            return super.focusSearch(focused, direction);
        }
    }

    @Override
    protected boolean onRequestFocusInDescendants(int direction, Rect previouslyFocusedRect) {
        // Gives focus to the SearchOrb first....if not...default to normal descendant focus search
        return getSearchAffordanceView().requestFocus() || super.onRequestFocusInDescendants(direction, previouslyFocusedRect);
    }

    @Override
    public void updateComponentsVisibility(int flags) {
        // Fix for: Fatal Exception: java.lang.IllegalStateException
        // Fragment has not been attached yet.
        // Inside: super.updateComponentsVisibility(flags);
        if (getWindowToken() == null) {
            return;
        }

        super.updateComponentsVisibility(flags);

        init();

        mFlags = flags;

        mSearchVisibility = (flags & SEARCH_VIEW_VISIBLE) == SEARCH_VIEW_VISIBLE
                ? View.VISIBLE : View.INVISIBLE;

        mBrandingVisibility = (flags & BRANDING_VIEW_VISIBLE) == BRANDING_VIEW_VISIBLE
                ? View.VISIBLE : View.INVISIBLE;

        if (mIsSearchOrbEnabled) {
            mSearchOrbView.setVisibility(View.GONE);
        }

        if (mIsAccountViewEnabled) {
            mAccountView.setVisibility(mSearchVisibility);
        }

        if (mIsLanguageViewEnabled) {
            mLanguageView.setVisibility(mSearchVisibility);
        }

        if (mExitPip != null && (PlaybackPresenter.instance(getContext()).isRunningInBackground() || mSearchVisibility != View.VISIBLE)) {
            mExitPip.setVisibility(mSearchVisibility);
            mPipTitle.setVisibility(mSearchVisibility);
        }

        if (mIsGlobalClockEnabled) {
            mGlobalClock.setVisibility(mBrandingVisibility);
        }

        if (mIsGlobalClockEnabled) {
            mGlobalDate.setVisibility(mBrandingVisibility);
        }

        kidsEnforceButtons();
    }

    /**
     * SmartTubeKids: no account/language/exit-PiP orbs and no search orb (when search is off) in the bar, applied on
     * every visibility update and layout (not via the saved settings, which the upstream code re-applies)
     */
    private void kidsEnforceButtons() {
        if (!KidsManager.isKidsUiEnabled()) {
            return;
        }
        hide(mAccountView);
        hide(mLanguageView);
        if (mExitPip != null && !PlaybackPresenter.instance(getContext()).isRunningInBackground()) {
            hide(mExitPip);
            hide(mPipTitle);
        }
        if (com.liskovsoft.smartyoutubetv2.common.kids.KidsData.instance(getContext()).getSearchMode()
                == com.liskovsoft.smartyoutubetv2.common.kids.KidsData.SEARCH_HIDDEN) {
            hide(mSearchOrbView);
        }
        if (mKidsGreeting != null && mGlobalClock != null && getWidth() > 0 && !kidsClockFits()) {
            hide(mGlobalClock);
            hide(mGlobalDate);
        }
    }

    /**
     * The clock fits right of the centred greeting and left of the logo (measured, not toggled)
     */
    private boolean kidsClockFits() {
        CharSequence text = mKidsGreeting.getText();
        float greeting = text != null ? mKidsGreeting.getPaint().measureText(text.toString()) : 0;
        greeting = Math.min(greeting, getResources().getDisplayMetrics().widthPixels * 0.4f);
        mGlobalClock.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        int clock = mGlobalClock.getMeasuredWidth();
        View badge = findViewById(R.id.title_badge);
        int logo = badge != null ? badge.getWidth() : 0;
        float gap = 24 * getResources().getDisplayMetrics().density;
        float available = getWidth() / 2f - greeting / 2f - logo - gap;
        return clock <= available;
    }

    private static void hide(@androidx.annotation.Nullable View view) {
        if (view != null && view.getVisibility() != View.GONE) {
            view.setVisibility(View.GONE);
        }
    }

    private boolean mKidsDumped;

    /**
     * Debug log of the bar's views (KidsPerf "titlebar: ..."), once per start
     */
    private void kidsDumpTitleBar() {
        if (mKidsDumped || getWidth() == 0) {
            return;
        }
        mKidsDumped = true;
        StringBuilder out = new StringBuilder();
        dump(this, 0, out);
        com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf.log("titlebar: %s", out.toString());
    }

    private static void dump(View view, int depth, StringBuilder out) {
        String id;
        try {
            id = view.getId() != View.NO_ID ? view.getResources().getResourceEntryName(view.getId()) : "-";
        } catch (Exception e) {
            id = "?";
        }
        int[] xy = new int[2];
        view.getLocationOnScreen(xy);
        out.append(" | ").append(depth).append(':').append(view.getClass().getSimpleName()).append('#').append(id)
                .append(view.getVisibility() == View.VISIBLE ? " V" : view.getVisibility() == View.GONE ? " G" : " I")
                .append(" @").append(xy[0]).append(',').append(xy[1]).append(' ').append(view.getWidth()).append('x').append(view.getHeight());
        if (view instanceof android.view.ViewGroup && depth < 3) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                dump(group.getChildAt(i), depth + 1, out);
            }
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (KidsManager.isKidsUiEnabled()) {
            kidsEnforceButtons();
            post(this::kidsDumpTitleBar);
        }
    }

    private void init() {
        if (mInitDone) {
            return;
        }

        MediaServiceManager.instance().addAccountListener(this);

        setupButtons();

        MainUIData mainUIData = MainUIData.instance(getContext());
        mainUIData.setOnChange(this);

        mInitDone = true;
    }

    private void setupButtons() {
        MainUIData mainUIData = MainUIData.instance(getContext());

        mSearchOrbView = findViewById(R.id.title_orb);

        mAccountView = findViewById(R.id.account_orb);
        mAccountView.setOnOrbClickedListener(v -> AccountSelectionPresenter.instance(getContext()).nextAccountOrDialog());
        mAccountView.setOnOrbLongClickedListener(v -> {
            AccountSettingsPresenter.instance(getContext()).show();
            return true;
        });
        TooltipCompatHandler.setTooltipText(mAccountView, getContext().getString(R.string.settings_accounts));

        mLanguageView = findViewById(R.id.language_orb);
        mLanguageView.setOnOrbClickedListener(v -> LanguageSettingsPresenter.instance(getContext()).show());
        TooltipCompatHandler.setTooltipText(mLanguageView, getContext().getString(R.string.settings_language_country));

        mExitPip = findViewById(R.id.exit_pip);
        mPipTitle = findViewById(R.id.pip_title);
        mExitPip.setOnOrbClickedListener(v -> ViewManager.instance(getContext()).startView(PlaybackView.class));
        ViewUtil.enableMarquee(mPipTitle);
        ViewUtil.setTextScrollSpeed(mPipTitle, mainUIData.getCardTextScrollSpeed());
        TooltipCompatHandler.setTooltipText(mExitPip, getContext().getString(R.string.return_to_background_video));

        mGlobalClock = findViewById(R.id.global_time);
        mGlobalClock.showDate(false);

        mGlobalDate = findViewById(R.id.global_date);
        mGlobalDate.showTime(false);
        mGlobalDate.showDate(true);

        if (KidsManager.isKidsUiEnabled() && mKidsAlbum == null) { // SmartTubeKids: hidden parent entry (long-press on the logo/title); once
            // Touch: a 3-second hold (a quick long-press does nothing); remote/keyboard: the normal long-press
            final Runnable holdDone = () -> KidsManager.openParentSettings(getContext());
            final boolean[] touched = {false};
            View.OnTouchListener hold = (v, event) -> {
                switch (event.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        touched[0] = true;
                        v.removeCallbacks(holdDone);
                        v.postDelayed(holdDone, 3_000);
                        break;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        v.removeCallbacks(holdDone);
                        break;
                }
                return false;
            };
            View.OnLongClickListener openParentSettings = v -> {
                if (!touched[0]) {
                    KidsManager.openParentSettings(getContext());
                }
                touched[0] = false;
                return true;
            };
            setOnLongClickListener(openParentSettings);
            setOnTouchListener(hold);

            // Persistent greeting at the top of the Home ('Boa tarde, José!')
            mKidsGreeting = new TextView(getContext());
            mKidsGreeting.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
            mKidsGreeting.setSingleLine(true);
            mKidsGreeting.setEllipsize(android.text.TextUtils.TruncateAt.END);
            mKidsGreeting.setGravity(Gravity.CENTER);
            mKidsGreeting.setIncludeFontPadding(false);
            mKidsGreeting.setTypeface(KidsFonts.fun(getContext())); // Luckiest Guy (kids build assets)
            mKidsGreeting.setTextColor(0xFFFFD54F);
            mKidsGreeting.setShadowLayer(4, 0, 2, 0xAA000000);
            mKidsGreeting.setText(KidsManager.getGreeting(getContext()));
            // Centred in the bar, never wider than 40% of the screen (ellipsized); the clock steps aside if they meet
            mKidsGreeting.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.4f));
            addView(mKidsGreeting, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT, Gravity.CENTER));
            mKidsGreeting.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> post(this::kidsAvoidOverlaps));

            // Big sticker album button (left; the logo with 'PT-PT' is on the right): the child opens the album without reading
            android.widget.ImageView album = new android.widget.ImageView(getContext());
            int albumSize = (int) (52 * getResources().getDisplayMetrics().density);
            album.setImageDrawable(com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsSectionIcons.drawable(getContext(),
                    com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsSectionIcons.HIGHLIGHTS, albumSize));
            album.setContentDescription(getContext().getString(R.string.kids_album));
            album.setFocusable(false);
            album.setOnClickListener(v -> com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsStickers.openAlbum(getContext()));
            LayoutParams albumParams = new LayoutParams(albumSize, albumSize, Gravity.START | Gravity.CENTER_VERTICAL);
            albumParams.leftMargin = (int) (16 * getResources().getDisplayMetrics().density);
            addView(album, albumParams);
            mKidsAlbum = album;
            for (int id : new int[] {R.id.title_badge, R.id.title_text}) {
                View view = findViewById(id);
                if (view != null) {
                    view.setOnLongClickListener(openParentSettings);
                    view.setOnTouchListener(hold);
                }
            }
        }

        updateButtonsVisibility();
    }

    private void updateButtonsVisibility() {
        MainUIData mainUIData = MainUIData.instance(getContext());

        mIsSearchOrbEnabled = !mainUIData.isTopButtonEnabled(MainUIData.TOP_BUTTON_SEARCH);
        mIsAccountViewEnabled = mainUIData.isTopButtonEnabled(MainUIData.TOP_BUTTON_BROWSE_ACCOUNTS);
        mIsLanguageViewEnabled = mainUIData.isTopButtonEnabled(MainUIData.TOP_BUTTON_CHANGE_LANGUAGE);
        mIsGlobalClockEnabled = GeneralData.instance(getContext()).isGlobalClockEnabled();

        mSearchOrbView.setVisibility(mIsSearchOrbEnabled ? View.VISIBLE : View.GONE);
        mAccountView.setVisibility(mIsAccountViewEnabled ? View.VISIBLE : View.GONE);
        mLanguageView.setVisibility(mIsLanguageViewEnabled ? View.VISIBLE : View.GONE);
        mGlobalClock.setVisibility(mIsGlobalClockEnabled ? View.VISIBLE : View.GONE);
        mGlobalDate.setVisibility(mIsGlobalClockEnabled ? View.VISIBLE : View.GONE);

        if (KidsManager.isKidsUiEnabled()) { // SmartTubeKids: no adult buttons in the bar, whatever the saved settings
            kidsEnforceButtons();
            post(this::kidsAvoidOverlaps);
        }

        Utils.postDelayed(this::updateAccountIcon, 1_000); // give a time to engine to fetch an updated icon url
        //updateAccountIcon();
        updateLanguageIcon();
    }

    /**
     * SmartTubeKids: the album button goes right of the search orb (if shown); the clock hides if the greeting reaches it
     */
    private void kidsAvoidOverlaps() {
        if (mKidsAlbum != null) {
            float gap = 8 * getResources().getDisplayMetrics().density;
            boolean orb = mSearchOrbView != null && mSearchOrbView.getVisibility() == View.VISIBLE && mSearchOrbView.getWidth() > 0;
            mKidsAlbum.setTranslationX(orb ? mSearchOrbView.getRight() + gap - mKidsAlbum.getLeft() : 0);
        }
        kidsEnforceButtons(); // the clock hides when it can't fit beside the greeting
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);

        if (visibility == View.VISIBLE && mKidsGreeting != null) { // SmartTubeKids: the greeting follows the time of day
            mKidsGreeting.setText(KidsManager.getGreeting(getContext()));
        }

        if (visibility == View.VISIBLE) { // scroll grid up, scroll grid down
            applyPipParameters();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);

        if (hasWindowFocus) { // pip window closed, dialog closed
            applyPipParameters();
        }
    }

    @Override
    public void onAccountChanged(Account account) {
        updateAccountIcon();
    }

    private void applyPipParameters() {
        if (mExitPip != null) {
            int newVisibility = PlaybackPresenter.instance(getContext()).isRunningInBackground() ? mSearchVisibility : View.INVISIBLE;
            mExitPip.setVisibility(newVisibility);
            mPipTitle.setVisibility(newVisibility);

            if (newVisibility == View.VISIBLE) {
                Video video = PlaybackPresenter.instance(getContext()).getVideo();
                mPipTitle.setText(video != null ? String.format("%s - %s", video.getTitle(), video.getAuthor()) : "");
            }
        }
    }

    private void updateAccountIcon() {
        if (!mIsAccountViewEnabled) {
            return;
        }

        Account current = MediaServiceManager.instance().getSelectedAccount();

        if (current != null && current.getAvatarImageUrl() != null) {
            loadIcon(mAccountView, current.getAvatarImageUrl(), false);
            String accountName = current.getName() != null ? current.getName() : current.getEmail();
            //TooltipCompatHandler.setTooltipText(mAccountView, Utils.updateTooltip(getContext(), accountName));
            TooltipCompatHandler.setTooltipText(mAccountView, accountName);
        } else {
            Colors orbColors = mAccountView.getOrbColors();
            mAccountView.setOrbColors(new Colors(orbColors.color, orbColors.brightColor, ContextCompat.getColor(getContext(), R.color.orb_icon_color)));
            mAccountView.setOrbIcon(ContextCompat.getDrawable(getContext(), R.drawable.browse_title_account));
            TooltipCompatHandler.setTooltipText(mAccountView, getContext().getString(R.string.dialog_account_none));
        }
    }

    private void updateLanguageIcon() {
        if (!mIsLanguageViewEnabled) {
            return;
        }

        // Use delay to fix icon initialization on app boot
        Utils.postDelayed(() -> {
            Locale locale = LocaleUtility.getCurrentLocale(getContext());
            loadIcon(mLanguageView, Utils.getCountryFlagUrl(locale.getCountry()), true); // flag server could be down
            TooltipCompatHandler.setTooltipText(mLanguageView, String.format("%s (%s)", locale.getDisplayCountry(), locale.getDisplayLanguage()));
        }, 100);
    }

    private void loadIcon(SearchOrbView view, String url, boolean useCache) {
        if (view == null) {
            return;
        }

        // The view with GONE visibility has zero width and height
        if (view.getWidth() <= 0 || view.getHeight() <= 0) {
            Utils.postDelayed(() -> loadIcon(view, url, useCache), 500);
            return;
        }

        Context context = view.getContext();

        if (context instanceof Activity && !Utils.checkActivity((Activity) context)) {
            return;
        }

        // Size of the view might increase after icon change (bug on some firmwares). So, it's better to cache initial values.
        if (mIconWidth == 0 || mIconHeight == 0) {
            mIconWidth = view.getWidth();
            mIconHeight = view.getHeight();
        }

        try {
            loadIcon(context, view, url, mIconWidth, mIconHeight, useCache);
        } catch (ExceptionInInitializerError e) {
            // Glide Kivi error
            e.printStackTrace();
        }
    }

    private static void loadIcon(Context context, SearchOrbView view, String url, int iconWidth, int iconHeight, boolean useCache) {
        Glide.with(context)
                .load(url)
                .apply(ViewUtil.glideOptions())
                .diskCacheStrategy(useCache ? DiskCacheStrategy.ALL : DiskCacheStrategy.NONE)
                .circleCrop() // resize image
                .into(new SimpleTarget<Drawable>(iconWidth, iconHeight) {
                    @Override
                    public void onResourceReady(@NonNull Drawable resource, @Nullable Transition<? super Drawable> transition) {
                        Colors orbColors = view.getOrbColors();
                        view.setOrbColors(new Colors(orbColors.color, orbColors.brightColor, Color.TRANSPARENT));
                        view.setOrbIcon(resource);
                    }
                });
    }

    @Override
    public void onDataChange() {
        try {
            updateButtonsVisibility();
            updateComponentsVisibility(mFlags);
        } catch (IllegalStateException e) {
            // Fragment BrowseFragment has not been attached yet.
            e.printStackTrace();
        }
    }
}
