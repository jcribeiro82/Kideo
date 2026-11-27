package com.liskovsoft.smartyoutubetv2.tv.util;

import android.content.Context;

import com.bumptech.glide.GlideBuilder;
import com.bumptech.glide.annotation.GlideModule;
import com.bumptech.glide.load.engine.cache.InternalCacheDiskCacheFactory;
import com.bumptech.glide.module.AppGlideModule;

/**
 * https://bumptech.github.io/glide/doc/configuration.html#disk-cache<br/>
 * https://stackoverflow.com/questions/46108915/how-to-increase-the-cache-size-in-glide-android
 */
@GlideModule
public class GlideCachingModule extends AppGlideModule {
    private final static long CACHE_SIZE = 10 * 1024 * 1024; // 10 MB
    private final static long KIDS_CACHE_SIZE = 150 * 1024 * 1024; // 150 MB

    @Override
    public void applyOptions(Context context, GlideBuilder builder) {
        //if (MyApplication.from(context).isTest())
        //    return; // NOTE: StatFs will crash on robolectric.

        // Limit cache size
        // SmartTubeKids: bigger thumbnail cache (the same channels are browsed again and again)
        boolean kids = context.getResources().getBoolean(com.liskovsoft.smartyoutubetv2.tv.R.bool.kids_build);
        builder.setDiskCache(new InternalCacheDiskCacheFactory(context, kids ? KIDS_CACHE_SIZE : CACHE_SIZE));

        // SmartTubeKids: small memory caches on 1 GB devices (the disk cache keeps the thumbnails anyway):
        // ~1.5 screens of bitmaps in memory and 1 screen of reusable bitmaps (defaults are 2 and 4 screens)
        if (kids) {
            com.bumptech.glide.load.engine.cache.MemorySizeCalculator calculator =
                    new com.bumptech.glide.load.engine.cache.MemorySizeCalculator.Builder(context)
                            .setMemoryCacheScreens(1.5f)
                            .setBitmapPoolScreens(1f)
                            .build();
            builder.setMemoryCache(new com.bumptech.glide.load.engine.cache.LruResourceCache(calculator.getMemoryCacheSize()));
            builder.setBitmapPool(new com.bumptech.glide.load.engine.bitmap_recycle.LruBitmapPool(calculator.getBitmapPoolSize()));
        }
    }

    /**
     * SmartTubeKids: images over the app's OkHttp client (see KidsOkHttpGlideLoader); upstream keeps Glide's default
     */
    @Override
    public void registerComponents(@androidx.annotation.NonNull Context context, @androidx.annotation.NonNull com.bumptech.glide.Glide glide,
                                   @androidx.annotation.NonNull com.bumptech.glide.Registry registry) {
        if (context.getResources().getBoolean(com.liskovsoft.smartyoutubetv2.tv.R.bool.kids_build)) {
            registry.replace(com.bumptech.glide.load.model.GlideUrl.class, java.io.InputStream.class,
                    new KidsOkHttpGlideLoader.Factory(com.liskovsoft.sharedutils.okhttp.OkHttpManager.instance().getClient()));
        }
    }
}
