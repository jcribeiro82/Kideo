package com.liskovsoft.smartyoutubetv2.common.kids.voice;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.MediaPlayer;
import android.speech.tts.TextToSpeech;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;

import java.io.File;
import java.util.Locale;

/**
 * SmartTubeKids hero voice: whole pre-generated pt-PT phrases (no concatenation).<br/>
 * Lookup for a phrase key:
 * <ol>
 *     <li>files/voice/&lt;key&gt;__nome.ogg - the same phrase with the child's name inside (per child voice pack)</li>
 *     <li>files/voice/&lt;key&gt;.ogg - generic phrase from the voice pack</li>
 *     <li>assets/voice/&lt;key&gt;.ogg - generic phrase bundled at build time (not committed)</li>
 *     <li>Android text-to-speech with the on-screen text, if a pt-PT voice exists; otherwise silent</li>
 * </ol>
 * The voice pack is made by tools/voice/gen_voice.py (see tools/voice/phrases.txt).
 */
public final class KidsVoice {
    public static final String NAME_SUFFIX = "__nome";
    private static final String DIR = "voice";
    private static final String[] EXTENSIONS = {".ogg", ".mp3"};
    private final Context mContext;
    private final boolean mEnabled;
    private final boolean mHasName;
    @Nullable
    private MediaPlayer mPlayer;
    @Nullable
    private TextToSpeech mTts;
    private boolean mTtsReady;
    @Nullable
    private String mPendingTts;

    public KidsVoice(Context context) {
        mContext = context.getApplicationContext();
        KidsData data = KidsData.instance(context);
        mEnabled = data.isSpeechEnabled();
        mHasName = data.getChildName() != null && !data.getChildName().isEmpty();
    }

    /**
     * @param text what is shown on screen (used by the text-to-speech fallback)
     * @param key phrase key from tools/voice/phrases.txt, may be null
     */
    public void say(@Nullable String text, @Nullable String key) {
        if (!mEnabled) {
            return;
        }

        stop();

        if (key != null) {
            File packDir = new File(mContext.getFilesDir(), DIR);

            for (String ext : EXTENSIONS) { // Ogg Vorbis (smaller) or MP3
                File named = new File(packDir, key + NAME_SUFFIX + ext);
                if (mHasName && named.isFile() && play(named.getAbsolutePath(), null)) {
                    return;
                }
            }
            for (String ext : EXTENSIONS) {
                File generic = new File(packDir, key + ext);
                if (generic.isFile() && play(generic.getAbsolutePath(), null)) {
                    return;
                }
            }
            for (String ext : EXTENSIONS) {
                if (play(null, DIR + "/" + key + ext)) {
                    return;
                }
            }
        }

        speakTts(text);
    }

    public void stop() {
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

    private boolean play(@Nullable String path, @Nullable String asset) {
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
            });
            player.prepare();
            player.start();
            mPlayer = player;
            return true;
        } catch (Exception e) {
            player.release();
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private void speakTts(@Nullable String text) {
        if (text == null) {
            return;
        }

        if (mTts == null) {
            mPendingTts = text;
            mTts = new TextToSpeech(mContext, status -> {
                if (status != TextToSpeech.SUCCESS || mTts == null) {
                    return;
                }
                Locale locale = new Locale("pt", "PT");
                if (mTts.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE) {
                    mTts.setLanguage(locale);
                    mTtsReady = true;
                    if (mPendingTts != null) {
                        mTts.speak(stripEmoji(mPendingTts), TextToSpeech.QUEUE_FLUSH, null);
                        mPendingTts = null;
                    }
                }
            });
            return;
        }

        if (mTtsReady) {
            mTts.speak(stripEmoji(text), TextToSpeech.QUEUE_FLUSH, null);
        } else {
            mPendingTts = text;
        }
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
