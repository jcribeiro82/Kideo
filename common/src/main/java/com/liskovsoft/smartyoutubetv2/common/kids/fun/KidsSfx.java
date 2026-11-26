package com.liskovsoft.smartyoutubetv2.common.kids.fun;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * SmartTubeKids tiny sound effects, synthesised in code (no audio files, no third-party sounds).<br/>
 * Each effect is a short 16-bit mono PCM buffer (≤ 0.5 s, ≤ 22 KB) played by a static {@link AudioTrack}.
 * Buffers and tracks are made lazily on a background thread, so the UI thread never waits.
 * Parent toggle: "Sons" ({@link KidsData#isSoundsEnabled()}); the hero voice has its own toggle.
 */
public final class KidsSfx {
    public static final int POP = 0;
    public static final int CONFETTI = 1;
    public static final int CORRECT = 2;
    public static final int WRONG = 3;
    public static final int CLAP = 4;
    private static final int CLAP_VARIANTS = 4; // tracks 4..7: each clap sounds a little different
    private static int sClapIndex;
    private static final int SAMPLE_RATE = 22050;
    private static final AudioTrack[] sTracks = new AudioTrack[4 + CLAP_VARIANTS];
    private static ExecutorService sExecutor;

    private KidsSfx() {
    }

    public static void play(Context context, int sound) {
        if (context == null || sound < 0 || sound > CLAP) {
            return;
        }
        if (sound == CLAP) {
            sound = CLAP + (sClapIndex++ % CLAP_VARIANTS);
        }

        KidsData data = KidsData.instance(context);

        if (!data.isKidsBuild() || !data.isSoundsEnabled()) {
            return;
        }

        if (sExecutor == null) {
            sExecutor = Executors.newSingleThreadExecutor();
        }

        int track = sound;
        sExecutor.execute(() -> playInt(track));
    }

    /**
     * Frees the audio tracks (memory pressure / app in the background); they are rebuilt on the next sound
     */
    public static void release() {
        if (sExecutor == null) {
            return;
        }
        sExecutor.execute(() -> {
            for (int i = 0; i < sTracks.length; i++) {
                if (sTracks[i] != null) {
                    try {
                        sTracks[i].release();
                    } catch (Exception e) {
                        // ignore
                    }
                    sTracks[i] = null;
                }
            }
        });
    }

    /**
     * Builds the tracks in the background before they are needed (the first play of a fresh static track can be
     * silent on some Android 5 devices). Call when a screen with sounds opens.
     */
    public static void warmUp(Context context) {
        if (context == null) {
            return;
        }
        KidsData data = KidsData.instance(context);
        if (!data.isKidsBuild() || !data.isSoundsEnabled()) {
            return;
        }
        if (sExecutor == null) {
            sExecutor = Executors.newSingleThreadExecutor();
        }
        sExecutor.execute(() -> {
            for (int i = 0; i < sTracks.length; i++) {
                prepare(i);
            }
        });
    }

    private static AudioTrack prepare(int sound) {
        AudioTrack track = sTracks[sound];
        if (track != null) {
            return track;
        }
        try {
            short[] pcm = synth(sound);
            // Static tracks shorter than the minimum buffer can fail or stay silent: pad with silence
            int minBytes = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (minBytes > 0 && pcm.length * 2 < minBytes) {
                short[] padded = new short[(minBytes + 1) / 2];
                System.arraycopy(pcm, 0, padded, 0, pcm.length);
                pcm = padded;
            }
            track = new AudioTrack(AudioManager.STREAM_MUSIC, SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, pcm.length * 2, AudioTrack.MODE_STATIC);
            int written = track.write(pcm, 0, pcm.length);
            if (track.getState() != AudioTrack.STATE_INITIALIZED || written <= 0) {
                track.release();
                com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf.log("sound %d: AudioTrack not ready (%d)", sound, written);
                return null;
            }
            track.setStereoVolume(AudioTrack.getMaxVolume(), AudioTrack.getMaxVolume());
            sTracks[sound] = track;
            return track;
        } catch (Exception e) {
            com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf.log("sound %d: %s", sound, e.getMessage());
            return null;
        }
    }

    private static void playInt(int sound) {
        try {
            boolean fresh = sTracks[sound] == null;
            AudioTrack track = prepare(sound);
            if (track == null) {
                return;
            }
            if (!fresh) {
                track.stop();
                track.reloadStaticData();
            }
            track.play();
        } catch (Exception e) {
            // no sound is fine
        }
    }

    /**
     * Synthesised in code (KidsSfxSynth; tools/sfx_preview renders them to WAV for listening)
     */
    private static short[] synth(int sound) {
        switch (sound) {
            case POP:
                return KidsSfxSynth.pop(SAMPLE_RATE);
            case CONFETTI:
                return KidsSfxSynth.confetti(SAMPLE_RATE);
            case CORRECT:
                return KidsSfxSynth.correct(SAMPLE_RATE);
            case WRONG:
                return KidsSfxSynth.wrong(SAMPLE_RATE);
            default: // CLAP variants
                return KidsSfxSynth.clap(SAMPLE_RATE, 1_000 + sound);
        }
    }
}
