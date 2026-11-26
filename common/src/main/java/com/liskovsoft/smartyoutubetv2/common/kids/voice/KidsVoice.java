package com.liskovsoft.smartyoutubetv2.common.kids.voice;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;

import java.io.File;
import java.util.HashMap;
import java.util.Locale;

/**
 * SmartTubeKids hero voice: whole pre-generated phrases of the active language (no concatenation).<br/>
 * Lookup for a phrase key:
 * <ol>
 *     <li>files/voice/&lt;key&gt;__nome.ogg - the same phrase with the child's name inside (per child voice pack)</li>
 *     <li>files/voice/&lt;key&gt;.ogg - generic phrase from the voice pack</li>
 *     <li>assets/voice/&lt;key&gt;.ogg - generic phrase bundled at build time (not committed)</li>
 *     <li>Android text-to-speech with the on-screen text, if a voice of the exact language variant exists
 *     (pt-PT, en-GB...); otherwise silent</li>
 * </ol>
 * {@link Listener} tells when the phrase really starts and ends (clip playback, TTS utterance), so the hero's
 * movement can start with the voice and the next step waits for its end. Without voice (off, no clip, no TTS)
 * a timer based on the text length stands in. Every call gets exactly one onStart and one onDone, unless
 * {@link #stop()} cancels it.
 * The voice pack is made by tools/voice/gen_voice.py (see tools/voice/phrases.txt).
 */
public final class KidsVoice {
    public static final String NAME_SUFFIX = "__nome";
    private static final String DIR = "voice";
    private static final String[] EXTENSIONS = {".ogg", ".mp3", ".wav"};
    private final Context mContext;
    private final boolean mEnabled;
    private final boolean mSystemVoice;
    private final boolean mHasName;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    @Nullable
    private MediaPlayer mPlayer;
    @Nullable
    private TextToSpeech mTts;
    private boolean mTtsReady;
    private boolean mTtsUnavailable;
    @Nullable
    private String mPendingTts;
    @Nullable
    private Call mPendingTtsCall;
    private int mGeneration;

    public interface Listener {
        void onStart();

        void onDone();
    }

    /**
     * One phrase: start/done reported once, only while it's still the current phrase
     */
    private final class Call {
        final int generation;
        @Nullable
        final Listener listener;
        final long fallbackMs;
        boolean started;
        boolean done;

        Call(@Nullable Listener listener, String text) {
            this.generation = ++mGeneration;
            this.listener = listener;
            this.fallbackMs = estimateMs(text);
        }

        void start() {
            mHandler.post(() -> {
                if (started || generation != mGeneration) {
                    return;
                }
                started = true;
                if (listener != null) {
                    listener.onStart();
                }
            });
        }

        void done() {
            mHandler.post(() -> {
                if (done || generation != mGeneration) {
                    return;
                }
                if (!started) {
                    started = true;
                    if (listener != null) {
                        listener.onStart();
                    }
                }
                done = true;
                if (listener != null) {
                    listener.onDone();
                }
            });
        }

        /**
         * Safety net: done after this time even if the player/TTS never reports
         */
        void doneAfter(long ms) {
            mHandler.postDelayed(this::done, ms);
        }
    }

    public KidsVoice(Context context) {
        mContext = context.getApplicationContext();
        KidsData data = KidsData.instance(context);
        mEnabled = data.isSpeechEnabled();
        mSystemVoice = data.isSystemVoiceEnabled();
        mHasName = data.getChildName() != null && !data.getChildName().isEmpty();
    }

    /**
     * @param text what is shown on screen (used by the text-to-speech fallback)
     * @param key phrase key from tools/voice/phrases.txt, may be null
     */
    public void say(@Nullable String text, @Nullable String key) {
        say(text, key, null);
    }

    public void say(@Nullable String text, @Nullable String key, @Nullable Listener listener) {
        stop();
        Call call = new Call(listener, text);

        if (!mEnabled) { // silent: the timer stands in for the phrase
            call.start();
            call.doneAfter(call.fallbackMs);
            return;
        }

        if (key != null) {
            File packDir = new File(mContext.getFilesDir(), DIR);

            for (String ext : EXTENSIONS) { // Ogg Vorbis (smaller) or MP3
                File named = new File(packDir, key + NAME_SUFFIX + ext);
                if (mHasName && named.isFile() && play(named.getAbsolutePath(), null, call)) {
                    return;
                }
            }
            boolean builtinLanguage = com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.country(mContext) == null;
            for (String ext : EXTENSIONS) {
                File generic = new File(packDir, key + ext);
                if (builtinLanguage && generic.isFile() && play(generic.getAbsolutePath(), null, call)) {
                    return;
                }
            }
            for (File dir : com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.voiceDirs(mContext)) { // hero/country packs
                for (String ext : EXTENSIONS) {
                    File clip = new File(dir, key + ext);
                    if (clip.isFile() && play(clip.getAbsolutePath(), null, call)) {
                        return;
                    }
                }
            }
            for (String ext : EXTENSIONS) {
                if (builtinLanguage && play(null, DIR + "/" + key + ext, call)) {
                    return;
                }
            }
            com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf.log("voice: missing clip %s", key);
        }

        if (!mSystemVoice) { // no Android voice unless the parent wants it: silent, the timer stands in
            call.start();
            call.doneAfter(call.fallbackMs);
            return;
        }

        speakTts(text, call);
    }

    public void stop() {
        mGeneration++; // pending callbacks of the previous phrase are dropped
        mHandler.removeCallbacksAndMessages(null);
        mPendingTts = null;
        mPendingTtsCall = null;
        if (mPlayer != null) {
            try {
                mPlayer.release();
            } catch (Exception e) {
                // ignore
            }
            mPlayer = null;
        }
        if (mTts != null && mTtsReady) {
            mTts.stop();
        }
    }

    public void release() {
        stop();
        if (mTts != null) {
            mTts.shutdown();
            mTts = null;
        }
    }

    private boolean play(@Nullable String path, @Nullable String asset, Call call) {
        MediaPlayer player = new MediaPlayer();
        try {
            if (path != null) {
                player.setDataSource(path);
            } else {
                AssetFileDescriptor afd = mContext.getAssets().openFd(asset);
                player.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
            }
            player.setOnCompletionListener(mp -> {
                mp.release();
                if (mPlayer == mp) {
                    mPlayer = null;
                }
                call.done();
            });
            player.setOnErrorListener((mp, what, extra) -> {
                call.done();
                return false;
            });
            player.prepare();
            player.start();
            mPlayer = player;
            call.start();
            int duration = player.getDuration();
            call.doneAfter((duration > 0 ? duration : call.fallbackMs) + 1_500);
            return true;
        } catch (Exception e) {
            player.release();
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private void speakTts(@Nullable String text, Call call) {
        if (text == null || mTtsUnavailable) {
            call.start();
            call.doneAfter(call.fallbackMs);
            return;
        }

        call.doneAfter(call.fallbackMs * 2 + 3_000); // safety net

        if (mTts == null) {
            mPendingTts = text;
            mPendingTtsCall = call;
            mTts = new TextToSpeech(mContext, status -> {
                Locale locale = voiceLocale(mContext);
                // Only a voice of the exact variant (LANG_COUNTRY_AVAILABLE or better): never pt-BR for pt-PT, nor the default
                if (status != TextToSpeech.SUCCESS || mTts == null || mTts.isLanguageAvailable(locale) < TextToSpeech.LANG_COUNTRY_AVAILABLE
                        || mTts.setLanguage(locale) < TextToSpeech.LANG_COUNTRY_AVAILABLE || !isVoiceOf(mTts, locale)) {
                    com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf.log("voice: no %s system voice, staying silent", locale);
                    mTtsUnavailable = true; // no voice of that variant: timers from now on
                    Call pending = mPendingTtsCall;
                    mPendingTtsCall = null;
                    if (pending != null) {
                        pending.start();
                        pending.doneAfter(pending.fallbackMs);
                    }
                    return;
                }
                mTts.setLanguage(locale);
                mTts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override
                    public void onStart(String utteranceId) {
                        Call current = findCall(utteranceId);
                        if (current != null) {
                            current.start();
                        }
                    }

                    @Override
                    public void onDone(String utteranceId) {
                        Call current = findCall(utteranceId);
                        if (current != null) {
                            current.done();
                        }
                    }

                    @Override
                    public void onError(String utteranceId) {
                        onDone(utteranceId);
                    }
                });
                mTtsReady = true;
                if (mPendingTts != null && mPendingTtsCall != null) {
                    speakNow(mPendingTts, mPendingTtsCall);
                    mPendingTts = null;
                    mPendingTtsCall = null;
                }
            });
            return;
        }

        if (mTtsReady) {
            speakNow(text, call);
        } else {
            mPendingTts = text;
            mPendingTtsCall = call;
        }
    }

    private final HashMap<String, Call> mUtterances = new HashMap<>();

    @Nullable
    private synchronized Call findCall(String utteranceId) {
        return mUtterances.remove(utteranceId);
    }

    @SuppressWarnings("deprecation")
    private synchronized void speakNow(String text, Call call) {
        String id = "kids_" + call.generation;
        mUtterances.clear();
        mUtterances.put(id, call);
        HashMap<String, String> params = new HashMap<>();
        params.put(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, id);
        if (mTts == null || mTts.speak(stripEmoji(text), TextToSpeech.QUEUE_FLUSH, params) != TextToSpeech.SUCCESS) {
            call.start();
            call.doneAfter(call.fallbackMs);
        }
    }

    /**
     * The active language: the country pack's locale, else pt-PT (built-in)
     */
    private static Locale voiceLocale(Context context) {
        com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.Pack country =
                com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.country(context);
        String tag = country != null ? country.manifest.locale : "pt-PT";
        int dash = tag.indexOf('-');
        return dash > 0 ? new Locale(tag.substring(0, dash), tag.substring(dash + 1)) : new Locale(tag);
    }

    @SuppressWarnings("deprecation")
    private static boolean isVoiceOf(TextToSpeech tts, Locale wanted) {
        try {
            Locale current = android.os.Build.VERSION.SDK_INT >= 21 && tts.getVoice() != null ? tts.getVoice().getLocale() : tts.getLanguage();
            return current != null && wanted.getLanguage().equals(current.getLanguage())
                    && (wanted.getCountry().isEmpty() || wanted.getCountry().equalsIgnoreCase(current.getCountry()));
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Roughly how long a phrase takes when spoken (used without voice)
     */
    static long estimateMs(@Nullable String text) {
        int length = text != null ? text.length() : 0;
        return Math.max(1_000, Math.min(5_000, 500 + 65L * length));
    }

    private static String stripEmoji(String text) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!Character.isSurrogate(c) && Character.getType(c) != Character.OTHER_SYMBOL) {
                result.append(c);
            }
        }
        return result.toString().trim();
    }
}
