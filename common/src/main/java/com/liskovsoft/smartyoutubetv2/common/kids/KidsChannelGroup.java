package com.liskovsoft.smartyoutubetv2.common.kids;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;

import java.util.List;

/**
 * SmartTubeKids: a kids Home row: latest videos of one allowed channel (row title = channel name) or the highlights row.
 */
final class KidsChannelGroup implements MediaGroup {
    private final List<MediaItem> mItems;
    private final String mTitle;
    private final String mChannelId;

    KidsChannelGroup(List<MediaItem> items, String title, String channelId) {
        mItems = items;
        mTitle = title;
        mChannelId = channelId;
    }

    @Override
    public int getType() {
        return MediaGroup.TYPE_HOME;
    }

    @Override
    public List<MediaItem> getMediaItems() {
        return mItems;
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
