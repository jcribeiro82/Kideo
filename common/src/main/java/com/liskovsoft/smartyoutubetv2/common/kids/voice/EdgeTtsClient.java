package com.liskovsoft.smartyoutubetv2.common.kids.voice;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;

/**
 * Microsoft Edge read-aloud TTS over its websocket (the protocol of edge-tts 7.3): one phrase -> MP3 bytes
 * (audio-24khz-48kbitrate-mono-mp3). Plain Java + OkHttp 3.12 (works on Android 5.0, TLS 1.2).<br/>
 * Unofficial endpoint used by the Edge browser: it can stop working at any time; callers keep text-only phrases then.
 */
public final class EdgeTtsClient {
    private static final String WSS_URL = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1?TrustedClientToken="
            + EdgeTtsToken.TRUSTED_CLIENT_TOKEN;
    private static final String MAJOR = EdgeTtsToken.CHROMIUM_FULL_VERSION.substring(0, EdgeTtsToken.CHROMIUM_FULL_VERSION.indexOf('.'));
    private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/"
            + MAJOR + ".0.0.0 Safari/537.36 Edg/" + MAJOR + ".0.0.0";
    private static final long TIMEOUT_S = 30;
    private static volatile long sClockSkewSeconds;
    private final OkHttpClient mClient;

    public EdgeTtsClient() {
        mClient = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(TIMEOUT_S, TimeUnit.SECONDS)
                .build();
    }

    /**
     * Blocking.
     * @param voice e.g. pt-PT-DuarteNeural
     * @param rate e.g. +0%
     * @param pitch e.g. +0Hz
     * @return MP3 bytes
     * @throws IOException when offline or the service refuses
     */
    public byte[] synthesize(String text, String voice, String rate, String pitch) throws IOException {
        try {
            return synthesizeOnce(text, voice, rate, pitch);
        } catch (SkewException e) {
            return synthesizeOnce(text, voice, rate, pitch); // the clock was corrected from the server Date
        }
    }

    private static final class SkewException extends IOException {
        SkewException() {
            super("clock skew");
        }
    }

    private byte[] synthesizeOnce(String text, String voice, String rate, String pitch) throws IOException {
        long now = System.currentTimeMillis() / 1000 + sClockSkewSeconds;
        String url = WSS_URL + "&ConnectionId=" + uuid() + "&Sec-MS-GEC=" + EdgeTtsToken.generate(now)
                + "&Sec-MS-GEC-Version=" + EdgeTtsToken.SEC_MS_GEC_VERSION;
        Request request = new Request.Builder()
                .url(url.replace("wss://", "https://"))
                .header("Pragma", "no-cache")
                .header("Cache-Control", "no-cache")
                .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", "muid=" + muid() + ";")
                .build();

        final ByteArrayOutputStream audio = new ByteArrayOutputStream();
        final CountDownLatch done = new CountDownLatch(1);
        final String[] error = new String[1];
        final boolean[] skew = new boolean[1];
        WebSocket socket = mClient.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(WebSocket webSocket, Response response) {
                String date = date();
                webSocket.send("X-Timestamp:" + date + "\r\nContent-Type:application/json; charset=utf-8\r\nPath:speech.config\r\n\r\n"
                        + "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{\"sentenceBoundaryEnabled\":\"true\","
                        + "\"wordBoundaryEnabled\":\"false\"},\"outputFormat\":\"audio-24khz-48kbitrate-mono-mp3\"}}}}\r\n");
                webSocket.send("X-RequestId:" + uuid() + "\r\nContent-Type:application/ssml+xml\r\nX-Timestamp:" + date + "Z\r\n"
                        + "Path:ssml\r\n\r\n" + ssml(text, voice, rate, pitch));
            }

            @Override
            public void onMessage(WebSocket webSocket, String text) {
                if (text.contains("Path:turn.end")) {
                    webSocket.close(1000, null);
                    done.countDown();
                }
            }

            @Override
            public void onMessage(WebSocket webSocket, ByteString bytes) {
                byte[] data = bytes.toByteArray();
                if (data.length < 2) {
                    return;
                }
                int headerLength = ((data[0] & 0xFF) << 8) | (data[1] & 0xFF);
                if (headerLength + 2 > data.length) {
                    return;
                }
                String headers = new String(data, 0, Math.min(data.length, headerLength + 2));
                if (headers.contains("Path:audio") && headers.contains("Content-Type:audio/mpeg")) {
                    synchronized (audio) {
                        audio.write(data, headerLength + 2, data.length - headerLength - 2);
                    }
                }
            }

            @Override
            public void onFailure(WebSocket webSocket, Throwable t, Response response) {
                if (response != null && response.code() == 403) {
                    String serverDate = response.header("Date");
                    if (serverDate != null) {
                        try {
                            SimpleDateFormat format = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US);
                            long server = format.parse(serverDate).getTime() / 1000;
                            sClockSkewSeconds += server - (System.currentTimeMillis() / 1000 + sClockSkewSeconds);
                            skew[0] = true;
                        } catch (Exception e) {
                            // no correction
                        }
                    }
                }
                error[0] = (response != null ? "HTTP " + response.code() + " " : "") + t.getClass().getSimpleName();
                done.countDown();
            }
        });

        try {
            if (!done.await(TIMEOUT_S, TimeUnit.SECONDS)) {
                socket.cancel();
                throw new IOException("timeout");
            }
        } catch (InterruptedException e) {
            socket.cancel();
            throw new IOException("interrupted");
        }
        if (skew[0]) {
            throw new SkewException();
        }
        if (error[0] != null) {
            throw new IOException(error[0]);
        }
        synchronized (audio) {
            if (audio.size() == 0) {
                throw new IOException("no audio");
            }
            return audio.toByteArray();
        }
    }

    static String ssml(String text, String voice, String rate, String pitch) {
        String escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        StringBuilder clean = new StringBuilder();
        for (char c : escaped.toCharArray()) {
            clean.append((c <= 8) || (c >= 11 && c <= 12) || (c >= 14 && c <= 31) ? ' ' : c);
        }
        return "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='en-US'><voice name='" + voice + "'>"
                + "<prosody pitch='" + pitch + "' rate='" + rate + "' volume='+0%'>" + clean + "</prosody></voice></speak>";
    }

    private static String date() {
        SimpleDateFormat format = new SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date());
    }

    private static String uuid() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static String muid() {
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        StringBuilder result = new StringBuilder();
        for (byte b : bytes) {
            result.append(String.format(Locale.ROOT, "%02X", b));
        }
        return result.toString();
    }
}
