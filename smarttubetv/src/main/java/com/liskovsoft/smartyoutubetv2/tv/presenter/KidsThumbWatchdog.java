package com.liskovsoft.smartyoutubetv2.tv.presenter;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * SmartTubeKids: a card thumbnail that Glide doesn't deliver within 8 s (seen on fresh installs of Android 5: requests
 * that neither succeed nor fail) is fetched and decoded here, without Glide, into kids_home/thumbs/&lt;id&gt;.jpg and set
 * on the card if it still shows the same video. Every step is logged (KidsPerf "thumb: ...").
 */
final class KidsThumbWatchdog {
    private static final long WAIT_MS = 8_000;
    private static final Handler sHandler = new Handler(Looper.getMainLooper());
    private static final ExecutorService sFetch = Executors.newFixedThreadPool(2);
    // card image view -> the video it should show (until Glide delivers)
    private static final Map<ImageView, String> sPending = new WeakHashMap<>();
    private static int sLogged;

    private KidsThumbWatchdog() {
    }

    /**
     * A Glide load for this card starts now
     */
    static void watch(ImageView view, String videoId, File saved, String url, int width, int height) {
        synchronized (sPending) {
            sPending.put(view, videoId);
        }
        sHandler.postDelayed(() -> {
            synchronized (sPending) {
                if (!videoId.equals(sPending.get(view))) {
                    return; // delivered, failed or the card shows another video now
                }
            }
            log("thumb: %s no Glide result in %d s, loading without Glide", videoId, WAIT_MS / 1000);
            sFetch.execute(() -> fetch(view, videoId, saved, url, width, height));
        }, WAIT_MS);
    }

    /**
     * Glide delivered (or failed) for this view
     */
    static void done(ImageView view) {
        synchronized (sPending) {
            sPending.remove(view);
        }
    }

    private static void fetch(ImageView view, String videoId, File saved, String url, int width, int height) {
        long start = System.currentTimeMillis();
        try {
            if (saved.length() == 0) {
                download(url, saved);
            }
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(saved.getPath(), bounds);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 1;
            while (width > 0 && bounds.outWidth / (options.inSampleSize * 2) >= width) {
                options.inSampleSize *= 2;
            }
            Bitmap bitmap = BitmapFactory.decodeFile(saved.getPath(), options);
            log("thumb: %s fallback %s in %d ms", videoId, bitmap != null ? "ok" : "no image", System.currentTimeMillis() - start);
            if (bitmap == null) {
                return;
            }
            sHandler.post(() -> {
                synchronized (sPending) {
                    if (!videoId.equals(sPending.get(view))) {
                        return; // recycled for another video meanwhile
                    }
                    sPending.remove(view);
                }
                view.setImageBitmap(bitmap);
            });
        } catch (Exception e) {
            log("thumb: %s fallback failed %s", videoId, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private static void download(String url, File target) throws Exception {
        target.getParentFile().mkdirs();
        File tmp = new File(target.getPath() + ".part");
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(15_000);
        try {
            if (connection.getResponseCode() != 200) {
                throw new IllegalStateException("HTTP " + connection.getResponseCode());
            }
            InputStream is = connection.getInputStream();
            OutputStream os = new FileOutputStream(tmp);
            try {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = is.read(buffer)) > 0) {
                    os.write(buffer, 0, read);
                }
            } finally {
                os.close();
                is.close();
            }
            if (!tmp.renameTo(target)) {
                throw new IllegalStateException("rename");
            }
        } finally {
            connection.disconnect();
            tmp.delete();
        }
    }

    private static void log(String format, Object... args) {
        if (sLogged++ < 40) {
            KidsPerf.log(format, args);
        }
    }
}
