package com.liskovsoft.smartyoutubetv2.tv.presenter;

import android.annotation.TargetApi;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.os.Build.VERSION;
import android.util.Pair;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.RelativeLayout;
import android.widget.TextView;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.leanback.widget.Presenter;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsFavorites;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsFonts;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsManager;
import com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsHeartView;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.utils.ClickbaitRemover;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.presenter.base.LongClickPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.GridFragmentHelper;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.complexcardview.ComplexImageCardView;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

/*
 * A CardPresenter is used to generate Views and bind Objects to them on demand.
 * It contains an Image CardView
 */
public class VideoCardPresenter extends LongClickPresenter {
    private static final String TAG = VideoCardPresenter.class.getSimpleName();
    private int mDefaultBackgroundColor = -1;
    private int mDefaultTextColor = -1;
    private int mSelectedBackgroundColor = -1;
    private int mSelectedTextColor = -1;
    private int mCardPreviewType;
    private int mThumbQuality;
    private int mWidth;
    private int mHeight;

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent) {
        Context context = parent.getContext();

        mDefaultBackgroundColor =
            ContextCompat.getColor(context, Helpers.getThemeAttr(context, R.attr.cardDefaultBackground));
        mDefaultTextColor =
                ContextCompat.getColor(context, R.color.card_default_text);
        mSelectedBackgroundColor =
                ContextCompat.getColor(context, Helpers.getThemeAttr(context, R.attr.cardSelectedBackground));
        mSelectedTextColor =
                ContextCompat.getColor(context, R.color.card_selected_text_grey);

        mCardPreviewType = getCardPreviewType(context);
        mThumbQuality = getThumbQuality(context);

        boolean isCardMultilineTitleEnabled = isCardMultilineTitleEnabled(context);
        boolean isCardMultilineSubtitleEnabled = isCardMultilineSubtitleEnabled(context);
        boolean isCardTextAutoScrollEnabled = isCardTextAutoScrollEnabled(context);
        float cardTextScrollSpeed = getCardTextScrollSpeed(context);

        updateDimensions(context);

        ComplexImageCardView cardView = new ComplexImageCardView(context) {
            @Override
            public void setSelected(boolean selected) {
                updateCardBackgroundColor(this, selected);
                super.setSelected(selected);
            }
        };

        cardView.setTitleLinesNum(isCardMultilineTitleEnabled ? 2 : 1);
        cardView.setContentLinesNum(isCardMultilineSubtitleEnabled ? 2 : 1);
        cardView.enableTextAutoScroll(isCardTextAutoScrollEnabled);
        cardView.setTextScrollSpeed(cardTextScrollSpeed);
        cardView.setFocusable(true);
        cardView.setFocusableInTouchMode(true);
        cardView.enableBadge(isBadgeEnabled());
        cardView.enableTitle(isTitleEnabled());
        cardView.enableContent(isContentEnabled());
        cardView.setBackgroundColor(mDefaultBackgroundColor); // background is temporarily visible during animations
        //if (VERSION.SDK_INT >= 23 && MainUIData.instance(context).isUiTweakEnabled(MainUIData.UI_TWEAK_ROUNDED_CORNERS)) {
        //    cardView.setForeground(ContextCompat.getDrawable(context, R.drawable.lb_card_outline));
        //}
        updateCardBackgroundColor(cardView, false);
        if (KidsManager.isKidsUiEnabled() && VERSION.SDK_INT >= 21) { // SmartTubeKids: rounded cards
            roundCorners(cardView, 16 * context.getResources().getDisplayMetrics().density);
        }
        if (KidsManager.isKidsUiEnabled()) { // SmartTubeKids: Fredoka card titles
            TextView title = cardView.findViewById(R.id.title_text);
            if (title != null) {
                title.setTypeface(KidsFonts.semiBold(context));
            }
        }
        if (KidsFavorites.isEnabled(context)) { // SmartTubeKids: heart for the child's 'Favoritos'
            addKidsHeart(cardView);
        }
        return new ViewHolder(cardView);
    }

    private static final String KIDS_HEART_TAG = "kids_heart";

    private static void addKidsHeart(ComplexImageCardView cardView) {
        View wrapper = cardView.findViewById(R.id.main_image_wrapper);
        if (!(wrapper instanceof RelativeLayout)) {
            return;
        }
        float density = cardView.getResources().getDisplayMetrics().density;
        KidsHeartView heart = new KidsHeartView(cardView.getContext());
        heart.setTag(KIDS_HEART_TAG);
        RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams((int) (42 * density), (int) (42 * density));
        params.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        params.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
        params.setMargins(0, (int) (6 * density), (int) (6 * density), 0);
        ((RelativeLayout) wrapper).addView(heart, params);
    }

    private static void bindKidsHeart(ComplexImageCardView cardView, Video video) {
        View heart = cardView.findViewWithTag(KIDS_HEART_TAG);
        if (heart instanceof KidsHeartView) {
            boolean visible = video.hasVideo() && KidsFavorites.isEnabled(cardView.getContext());
            heart.setVisibility(visible ? View.VISIBLE : View.GONE);
            ((KidsHeartView) heart).setVideo(visible ? video : null);
        }
    }

    @TargetApi(21)
    private static void roundCorners(View view, float radius) {
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        view.setClipToOutline(true);
    }

    private void updateCardBackgroundColor(ComplexImageCardView view, boolean selected) {
        int backgroundColor = selected ? mSelectedBackgroundColor : mDefaultBackgroundColor;
        int textColor = selected ? mSelectedTextColor : mDefaultTextColor;

        // Both background colors should be set because the view's
        // background is temporarily visible during animations.
        // NOTE: has visual bug with rounded corners
        //view.setBackgroundColor(backgroundColor);

        View infoField = view.findViewById(R.id.info_field);
        if (infoField != null) {
            infoField.setBackgroundColor(backgroundColor);
        }

        TextView titleText = view.findViewById(R.id.title_text);
        if (titleText != null) {
            titleText.setTextColor(textColor);
        }
        TextView contentText = view.findViewById(R.id.content_text);
        if (contentText != null) {
            contentText.setTextColor(textColor);
        }
    }

    @Override
    public void onBindViewHolder(Presenter.ViewHolder viewHolder, Object item) {
        super.onBindViewHolder(viewHolder, item);

        Video video = (Video) item;

        ComplexImageCardView cardView = (ComplexImageCardView) viewHolder.view;
        Context context = cardView.getContext();

        cardView.setTitleText(video.getTitle());
        cardView.setContentText(video.getSecondTitle());
        // Count progress that very close to zero. E.g. when user closed video immediately.
        cardView.setProgress(video.percentWatched > 0 && video.percentWatched < 1 ? 1 : Math.round(video.percentWatched));
        cardView.setBadgeText(
                video.hasNewContent ? context.getString(R.string.badge_new_content) :
                video.isLive ? context.getString(R.string.badge_live) :
                video.isShorts ? context.getString(R.string.header_shorts).toUpperCase() :
                video.badge
        );
        cardView.setBadgeColor(video.hasNewContent || video.isLive || video.isUpcoming ?
                ContextCompat.getColor(context, R.color.dark_red) : ContextCompat.getColor(context, R.color.black));

        if (mCardPreviewType != MainUIData.CARD_PREVIEW_DISABLED) {
            cardView.setPreview(video);
            cardView.setMute(mCardPreviewType == MainUIData.CARD_PREVIEW_MUTED);
        }

        cardView.setMainImageDimensions(mWidth, mHeight);
        bindKidsHeart(cardView, video); // SmartTubeKids

        if (context instanceof Activity && ((Activity) context).isDestroyed()) {
            // Glide.with(context): IllegalArgumentException: You cannot start a load for a destroyed activity
            return;
        }

        Object thumbModel = ClickbaitRemover.updateThumbnail(video, mThumbQuality);
        if (KidsManager.isKidsUiEnabled()) { // SmartTubeKids: the saved thumbnail file if any, else the URL
            java.io.File saved = video.videoId != null
                    ? new java.io.File(new java.io.File(new java.io.File(context.getFilesDir(), "kids_home"), "thumbs"), video.videoId + ".jpg") : null;
            String decision;
            if (saved != null && saved.length() > 0) {
                thumbModel = saved;
                decision = "local";
            } else if (thumbModel instanceof String && ((String) thumbModel).startsWith("/")) { // a saved path that is gone
                thumbModel = video.videoId != null ? "https://i.ytimg.com/vi/" + video.videoId + "/hqdefault.jpg" : null;
                decision = "url (file gone)";
            } else {
                if (thumbModel == null && video.videoId != null) {
                    thumbModel = "https://i.ytimg.com/vi/" + video.videoId + "/hqdefault.jpg";
                }
                decision = thumbModel != null ? "url" : "skip";
            }
            if (sKidsThumbDecisions++ < 20) {
                com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf.log("thumb: %s %s %s", video.videoId, decision, thumbModel);
            }
            if (video.videoId != null && saved != null) { // no Glide result in 8 s: loaded without Glide
                KidsThumbWatchdog.watch(cardView.getMainImageView(), video.videoId, saved,
                        "https://i.ytimg.com/vi/" + video.videoId + "/hqdefault.jpg", mWidth, mHeight);
            }
        }

        Glide.with(context)
                //.asBitmap() // disable animation (webp, gif)
                .load(thumbModel)
                //.placeholder(mDefaultCardImage)
                .apply(ViewUtil.glideOptions())
                // improve image compression on low end devices
                .override(mWidth, mHeight)
                // com.liskovsoft.smartyoutubetv2.tv.util.CacheGlideModule
                // Cache makes app crashing on old android versions
                // SmartTubeKids: keep the downloaded thumbnails (DATA, no re-encoding) on Android 5 too
                .diskCacheStrategy(VERSION.SDK_INT > 21 ? DiskCacheStrategy.ALL :
                        KidsManager.isKidsUiEnabled() ? DiskCacheStrategy.DATA : DiskCacheStrategy.NONE)
                .listener(mErrorListener)
                .error(
                    // Updated thumbnail url not found
                    Glide.with(context)
                        .load(video.cardImageUrl) // always working
                        //.placeholder(mDefaultCardImage)
                        .apply(ViewUtil.glideOptions())
                        .listener(mErrorListener)
                        .error(R.drawable.card_placeholder) // R.color.lb_grey
                )
                .into(cardView.getMainImageView());
    }

    @Override
    public void onUnbindViewHolder(Presenter.ViewHolder viewHolder) {
        super.onUnbindViewHolder(viewHolder);

        ComplexImageCardView cardView = (ComplexImageCardView) viewHolder.view;

        // Remove references to images so that the garbage collector can free up memory.
        cardView.setBadgeImage(null);
        cardView.setMainImage(null);

        // Cleanup Glide resources. https://chatgpt.com/share/682120c5-e428-8010-b848-371b2dec0cd5
        Glide.with(cardView.getContext().getApplicationContext()).clear(cardView.getMainImageView());
    }

    private void updateDimensions(Context context) {
        Pair<Integer, Integer> dimens = getCardDimensPx(context);

        mWidth = dimens.first;
        mHeight = dimens.second;
    }
    
    protected Pair<Integer, Integer> getCardDimensPx(Context context) {
        return GridFragmentHelper.getCardDimensPx(context, R.dimen.card_width, R.dimen.card_height, MainUIData.instance(context).getVideoGridScale());
    }

    protected boolean isCardTextAutoScrollEnabled(Context context) {
        if (com.liskovsoft.smartyoutubetv2.common.kids.KidsManager.isKidsUiEnabled()) {
            return false; // kids: the title always starts at its beginning (multiline, no scrolling)
        }
        return MainUIData.instance(context).isCardTextAutoScrollEnabled();
    }

    protected int getCardPreviewType(Context context) {
        return MainUIData.instance(context).getCardPreviewType();
    }

    protected boolean isCardMultilineTitleEnabled(Context context) {
        return MainUIData.instance(context).isCardMultilineTitleEnabled();
    }

    protected boolean isCardMultilineSubtitleEnabled(Context context) {
        return MainUIData.instance(context).isCardMultilineSubtitleEnabled();
    }

    protected float getCardTextScrollSpeed(Context context) {
        return MainUIData.instance(context).getCardTextScrollSpeed();
    }

    protected int getThumbQuality(Context context) {
        return MainUIData.instance(context).getThumbQuality();
    }

    protected boolean isContentEnabled() {
        return !KidsManager.isKidsUiEnabled(); // SmartTubeKids: thumbnail + title only
    }

    protected boolean isTitleEnabled() {
        return true;
    }

    protected boolean isBadgeEnabled() {
        return true;
    }

    private static int sKidsThumbFailures;
    private static int sKidsThumbDecisions;
    private static int sKidsThumbReady;
    private final RequestListener<Drawable> mErrorListener = new RequestListener<Drawable>() {
        @Override
        public boolean onLoadFailed(@Nullable GlideException e, Object model, Target<Drawable> target, boolean isFirstResource) {
            Log.e(TAG, "Glide load failed: " + e);
            if (KidsManager.isKidsUiEnabled() && sKidsThumbFailures++ < 20) { // SmartTubeKids: why a card has no picture
                Throwable cause = e != null && !e.getRootCauses().isEmpty() ? e.getRootCauses().get(0) : e;
                com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf.log("thumb: failed %s (%s)", model, cause);
            }
            return false;
        }

        @Override
        public boolean onResourceReady(Drawable resource, Object model, Target<Drawable> target, DataSource dataSource, boolean isFirstResource) {
            if (target instanceof com.bumptech.glide.request.target.ViewTarget
                    && ((com.bumptech.glide.request.target.ViewTarget<?, ?>) target).getView() instanceof android.widget.ImageView) {
                KidsThumbWatchdog.done((android.widget.ImageView) ((com.bumptech.glide.request.target.ViewTarget<?, ?>) target).getView());
            }
            if (KidsManager.isKidsUiEnabled() && sKidsThumbReady++ < 5) {
                com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf.log("thumb: ready %s (%s, %dx%d)", model, dataSource,
                        resource.getIntrinsicWidth(), resource.getIntrinsicHeight());
            }
            return false;
        }
    };

    private final RequestListener<Bitmap> mErrorListener2 = new RequestListener<Bitmap>() {
        @Override
        public boolean onLoadFailed(@Nullable GlideException e, Object model, Target<Bitmap> target, boolean isFirstResource) {
            Log.e(TAG, "Glide load failed: " + e);
            return false;
        }

        @Override
        public boolean onResourceReady(Bitmap resource, Object model, Target<Bitmap> target, DataSource dataSource, boolean isFirstResource) {
            return false;
        }
    };
}
