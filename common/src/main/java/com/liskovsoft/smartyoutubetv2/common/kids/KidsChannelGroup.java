package com.liskovsoft.smartyoutubetv2.common.kids;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;

import java.util.List;

/**
 * SmartTubeKids: a Home row with the latest videos of one allowed channel (row title = channel name).
 */
final class KidsChannelGroup implements MediaGroup {
    private final MediaGroup mGroup;
    private final String mTitle;
    private final String mChannelId;

    KidsChannelGroup(MediaGroup group, String title, String channelId) {
        mGroup = group;
        mTitle = title;
        mChannelId = channelId;
    }

    @Override
    public int getType() {
        return MediaGroup.TYPE_HOME;
    }

    @Override
    public List<MediaItem> getMediaItems() {
        return mGroup.getMediaItems();
    }

    @Override
    public String getTitle() {
        if (mTitle != null) {
            return mTitle;
        }

        List<MediaItem> items = getMediaItems();

        return items != null && !items.isEmpty() ? items.get(0).getAuthor() : null;
    }

    @Override
    public String getChannelId() {
        return mChannelId;
    }

    @Override
    public String getParams() {
        return null;
    }

    @Override
    public String getReloadPageKey() {
        return null;
    }

    @Override
    public String getNextPageKey() {
        return null;
    }

    @Override
    public String getChannelUrl() {
        return null;
    }

    @Override
    public boolean isEmpty() {
        List<MediaItem> items = getMediaItems();
        return items == null || items.isEmpty();
    }
}
