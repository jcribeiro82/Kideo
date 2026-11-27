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
import java.util.Map;
import java.util.WeakHashMap;

/**
 * SmartTubeKids: a card thumbnail that Glide doesn't deliver within 8 s (seen on fresh installs of Android 5: requests
 * that neither succeed nor fail) is fetched and decoded here, without Glide, into kids_home/thumbs/&lt;id&gt;.jpg and set
 * on the card if it still shows the same video. Every step is logged (KidsPerf "thumb: ...").
 */
final class KidsThumbWatchdog {
    private static final long WAIT_MS = 8_000;
    private static final Handler sHandler = new Handler(Looper.getMainLooper());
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
            dumpThreadsOnce();
            new Thread(() -> fetch(view, videoId, saved, url, width, height), "KidsThumb-" + videoId).start();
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

    private static okhttp3.OkHttpClient sClient;

    /**
     * The app's OkHttp client (same DNS/IPv4 preference and TLS as the channel requests), 5 s connect / 10 s read
     */
    private static synchronized okhttp3.OkHttpClient client() {
        if (sClient == null) {
            sClient = com.liskovsoft.sharedutils.okhttp.OkHttpManager.instance().getClient().newBuilder()
                    .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
                    .readTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                    .build();
        }
        return sClient;
    }

    private static void download(String url, File target) throws Exception {
        target.getParentFile().mkdirs();
        File tmp = new File(target.getPath() + ".part");
        long start = System.currentTimeMillis();
        log("thumb: fetch start %s", url);
        okhttp3.Response response = client().newCall(new okhttp3.Request.Builder().url(url).build()).execute();
        try {
            log("thumb: fetch HTTP %d in %d ms", response.code(), System.currentTimeMillis() - start);
            if (!response.isSuccessful() || response.body() == null) {
                throw new IllegalStateException("HTTP " + response.code());
            }
            InputStream is = response.body().byteStream();
            OutputStream os = new FileOutputStream(tmp);
            long bytes = 0;
            try {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = is.read(buffer)) > 0) {
                    os.write(buffer, 0, read);
                    bytes += read;
                }
            } finally {
                os.close();
                is.close();
            }
            log("thumb: fetch %d bytes", bytes);
            if (!tmp.renameTo(target)) {
                throw new IllegalStateException("rename");
            }
        } finally {
            response.close();
            tmp.delete();
        }
    }

    private static boolean sDumped;

    /**
     * Where Glide's threads are (once): name, state and top frames of the glide/source/disk/pool/OkHttp threads
     */
    private static void dumpThreadsOnce() {
        if (sDumped) {
            return;
        }
        sDumped = true;
        StringBuilder out = new StringBuilder();
        for (Map.Entry<Thread, StackTraceElement[]> entry : Thread.getAllStackTraces().entrySet()) {
            String name = entry.getKey().getName();
            String lower = name.toLowerCase(java.util.Locale.ROOT);
            if (!(lower.contains("glide") || lower.contains("source") || lower.contains("disk") || lower.contains("pool")
                    || lower.contains("okhttp") || lower.contains("kidsthumb"))) {
                continue;
            }
            out.append(" | ").append(name).append(' ').append(entry.getKey().getState());
            StackTraceElement[] stack = entry.getValue();
            for (int i = 0; i < Math.min(4, stack.length); i++) {
                out.append(" < ").append(stack[i].getClassName().replaceAll("^.*\\.", "")).append('.').append(stack[i].getMethodName())
                        .append(':').append(stack[i].getLineNumber());
            }
        }
        KidsPerf.log("thumb: threads%s", out.toString());
    }

    private static void log(String format, Object... args) {
        if (sLogged++ < 40) {
            KidsPerf.log(format, args);
        }
    }
}
