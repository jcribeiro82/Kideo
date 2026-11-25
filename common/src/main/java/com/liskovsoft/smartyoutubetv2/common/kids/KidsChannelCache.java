package com.liskovsoft.smartyoutubetv2.common.kids;

import android.content.Context;
import android.os.SystemClock;

import androidx.annotation.Nullable;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.reactivex.Observable;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;

/**
 * SmartTubeKids: channel pages saved on the disk (filesDir/kids_channels/&lt;channelId&gt;.json), stale-while-revalidate:
 * the saved rows appear at once (with the saved thumbnails, like the Home), then the fresh rows from the network
 * replace them. Without internet the saved page stays. At most 4 rows of 40 videos per channel.
 */
public final class KidsChannelCache {
    private static final String DIR = "kids_channels";
    private static final int MAX_ROWS = 4;
    private static final int MAX_ITEMS = 40;

    private KidsChannelCache() {
    }

    /**
     * @param beforeNetwork runs (main thread) before the first fresh rows, if saved rows were shown (e.g. clear the view)
     */
    public static Observable<List<MediaGroup>> withCache(Context context, String channelId, Observable<List<MediaGroup>> network,
                                                          Runnable beforeNetwork) {
        Context appContext = context.getApplicationContext();
        boolean[] shownSaved = {false};
        boolean[] cleared = {false};
        List<MediaGroup> fresh = Collections.synchronizedList(new ArrayList<>());
        long startMs = SystemClock.elapsedRealtime();

        Observable<List<MediaGroup>> saved = Observable.fromCallable(() -> {
                    List<MediaGroup> rows = load(appContext, channelId);
                    return rows != null ? rows : Collections.<MediaGroup>emptyList();
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .filter(rows -> !rows.isEmpty())
                .doOnNext(rows -> {
                    shownSaved[0] = true;
                    KidsPerf.log("channel page %s: %d saved rows shown in %d ms", channelId, rows.size(),
                            SystemClock.elapsedRealtime() - startMs);
                })
                .onErrorResumeNext(Observable.empty());

        Observable<List<MediaGroup>> networkRows = network
                .observeOn(AndroidSchedulers.mainThread())
                .doOnNext(rows -> {
                    if (shownSaved[0] && !cleared[0]) {
                        cleared[0] = true;
                        beforeNetwork.run();
                    }
                    fresh.addAll(rows);
                })
                .doOnComplete(() -> {
                    KidsPerf.log("channel page %s: network rows in %d ms", channelId, SystemClock.elapsedRealtime() - startMs);
                    List<MediaGroup> copy = new ArrayList<>(fresh);
                    Schedulers.io().scheduleDirect(() -> save(appContext, channelId, copy));
                });

        return Observable.concat(saved, networkRows);
    }

    @Nullable
    private static List<MediaGroup> load(Context context, String channelId) {
        File file = getFile(context, channelId);
        if (!file.exists()) {
            return null;
        }
        KidsHomeCache.init(context); // thumbnails folder
        InputStream is = null;
        try {
            is = new FileInputStream(file);
            JSONObject json = new JSONObject(Helpers.toString(is));
            JSONArray groups = json.getJSONArray("g");
            List<MediaGroup> result = new ArrayList<>();
            for (int i = 0; i < groups.length(); i++) {
                JSONObject group = groups.getJSONObject(i);
                JSONArray items = group.getJSONArray("i");
                List<MediaItem> mediaItems = new ArrayList<>();
                for (int k = 0; k < items.length(); k++) {
                    mediaItems.add(KidsHomeCache.fromJson(items.getJSONObject(k)));
                }
                if (!mediaItems.isEmpty()) {
                    result.add(new KidsChannelGroup(mediaItems, group.optString("t", null), channelId));
                }
            }
            return result;
        } catch (Exception e) {
            return null;
        } finally {
            FileHelpers.closeStream(is);
        }
    }

    private static void save(Context context, String channelId, List<MediaGroup> rows) {
        try {
            JSONArray groups = new JSONArray();
            List<MediaItem> firstItems = null;
            for (MediaGroup row : rows) {
                if (groups.length() >= MAX_ROWS || row == null || row.getMediaItems() == null || row.getMediaItems().isEmpty()) {
                    continue;
                }
                JSONArray items = new JSONArray();
                List<MediaItem> kept = new ArrayList<>();
                for (MediaItem item : row.getMediaItems()) {
                    if (items.length() >= MAX_ITEMS) {
                        break;
                    }
                    if (item != null && item.getVideoId() != null) {
                        items.put(KidsHomeCache.toJson(item));
                        kept.add(item);
                    }
                }
                if (items.length() == 0) {
                    continue;
                }
                JSONObject group = new JSONObject();
                group.putOpt("t", row.getTitle());
                group.put("i", items);
                groups.put(group);
                if (firstItems == null) {
                    firstItems = kept;
                }
            }
            if (groups.length() == 0) {
                return;
            }
            JSONObject json = new JSONObject();
            json.put("time", System.currentTimeMillis());
            json.put("g", groups);
            File file = getFile(context, channelId);
            file.getParentFile().mkdirs();
            File tmp = new File(file.getPath() + ".tmp");
            FileOutputStream os = new FileOutputStream(tmp);
            try {
                os.write(json.toString().getBytes("UTF-8"));
            } finally {
                os.close();
            }
            if (!tmp.renameTo(file)) {
                FileHelpers.delete(file);
                tmp.renameTo(file);
            }
            if (firstItems != null) { // the first row's thumbnails are saved like the Home ones
                KidsHomeCache.backfillThumbnails(context, channelId, firstItems);
            }
        } catch (Exception e) {
            KidsPerf.log("channel page %s: save failed: %s", channelId, e.getMessage());
        }
    }

    public static void clear(Context context) {
        File dir = new File(context.getFilesDir(), DIR);
        FileHelpers.delete(dir);
    }

    private static File getFile(Context context, String channelId) {
        return new File(new File(context.getFilesDir(), DIR), channelId.replaceAll("[^A-Za-z0-9_-]", "_") + ".json");
    }
}
