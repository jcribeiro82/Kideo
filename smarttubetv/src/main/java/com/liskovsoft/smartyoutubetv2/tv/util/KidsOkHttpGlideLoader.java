package com.liskovsoft.smartyoutubetv2.tv.util;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Priority;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.HttpException;
import com.bumptech.glide.load.Options;
import com.bumptech.glide.load.data.DataFetcher;
import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.load.model.ModelLoader;
import com.bumptech.glide.load.model.ModelLoaderFactory;
import com.bumptech.glide.load.model.MultiModelLoaderFactory;
import com.bumptech.glide.util.ContentLengthInputStream;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * SmartTubeKids: Glide fetches http(s) images with the app's OkHttp client (same DNS/IPv4 preference, TLS and proxy
 * setup as every other request) instead of the platform HttpURLConnection, which stalled on fresh installs of
 * Android 5 (thumbnails neither loaded nor failed). Minimal equivalent of Glide's okhttp3-integration.
 */
public final class KidsOkHttpGlideLoader implements ModelLoader<GlideUrl, InputStream> {
    private final Call.Factory mClient;

    private KidsOkHttpGlideLoader(Call.Factory client) {
        mClient = client;
    }

    @Override
    public LoadData<InputStream> buildLoadData(@NonNull GlideUrl model, int width, int height, @NonNull Options options) {
        return new LoadData<>(model, new Fetcher(mClient, model));
    }

    @Override
    public boolean handles(@NonNull GlideUrl url) {
        return true;
    }

    public static final class Factory implements ModelLoaderFactory<GlideUrl, InputStream> {
        private final OkHttpClient mClient;

        public Factory(OkHttpClient client) {
            mClient = client;
        }

        @NonNull
        @Override
        public ModelLoader<GlideUrl, InputStream> build(@NonNull MultiModelLoaderFactory multiFactory) {
            return new KidsOkHttpGlideLoader(mClient);
        }

        @Override
        public void teardown() {
        }
    }

    private static final class Fetcher implements DataFetcher<InputStream> {
        private final Call.Factory mClient;
        private final GlideUrl mUrl;
        @Nullable
        private InputStream mStream;
        @Nullable
        private ResponseBody mBody;
        @Nullable
        private volatile Call mCall;

        Fetcher(Call.Factory client, GlideUrl url) {
            mClient = client;
            mUrl = url;
        }

        @Override
        public void loadData(@NonNull Priority priority, @NonNull DataCallback<? super InputStream> callback) {
            Request.Builder builder = new Request.Builder().url(mUrl.toStringUrl());
            for (Map.Entry<String, String> header : mUrl.getHeaders().entrySet()) {
                builder.addHeader(header.getKey(), header.getValue());
            }
            Call call = mClient.newCall(builder.build());
            mCall = call;
            try {
                Response response = call.execute();
                mBody = response.body();
                if (!response.isSuccessful() || mBody == null) {
                    callback.onLoadFailed(new HttpException(response.message(), response.code()));
                    return;
                }
                mStream = ContentLengthInputStream.obtain(mBody.byteStream(), mBody.contentLength());
                callback.onDataReady(mStream);
            } catch (IOException e) {
                callback.onLoadFailed(e);
            }
        }

        @Override
        public void cleanup() {
            try {
                if (mStream != null) {
                    mStream.close();
                }
            } catch (IOException e) {
                // ignore
            }
            if (mBody != null) {
                mBody.close();
            }
        }

        @Override
        public void cancel() {
            Call call = mCall;
            if (call != null) {
                call.cancel();
            }
        }

        @NonNull
        @Override
        public Class<InputStream> getDataClass() {
            return InputStream.class;
        }

        @NonNull
        @Override
        public DataSource getDataSource() {
            return DataSource.REMOTE;
        }
    }
}
