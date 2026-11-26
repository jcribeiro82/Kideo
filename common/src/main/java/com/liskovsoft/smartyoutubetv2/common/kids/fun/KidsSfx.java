package com.liskovsoft.smartyoutubetv2.common.kids.fun;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;

import java.util.Random;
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
    private static final int SAMPLE_RATE = 22050;
    private static final AudioTrack[] sTracks = new AudioTrack[5];
    private static ExecutorService sExecutor;

    private KidsSfx() {
    }

    public static void play(Context context, int sound) {
        if (context == null || sound < 0 || sound >= sTracks.length) {
            return;
        }

        KidsData data = KidsData.instance(context);

        if (!data.isKidsBuild() || !data.isSoundsEnabled()) {
            return;
        }

        if (sExecutor == null) {
            sExecutor = Executors.newSingleThreadExecutor();
        }

        sExecutor.execute(() -> playInt(sound));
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

    private static short[] synth(int sound) {
        switch (sound) {
            case POP:
                return pop();
            case CONFETTI:
                return notes(new double[]{1047, 1319, 1568, 2093}, 0.075, 0.18); // C6 E6 G6 C7, a bright "tada"
            case CORRECT:
                return notes(new double[]{659, 880}, 0.11, 0.16); // E5 -> A5 "ding ding"
            case WRONG:
                return wrong();
            case CLAP:
                return clap();
            default:
                return new short[0];
        }
    }

    /**
     * A soft balloon "pop": noise burst + a quick falling tone, ~70 ms
     */
    /**
     * A clear balloon "POP": a bright noise crack (sharp attack, ~50 ms) over a short low thump, normalised loud
     */
    private static short[] pop() {
        int n = (int) (SAMPLE_RATE * 0.09);
        double[] mix = new double[n];
        Random random = new Random(7);
        double last = 0;
        double phase = 0;
        double peak = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / SAMPLE_RATE;
            double attack = Math.min(1, t / 0.0015); // 1.5 ms
            double noise = random.nextDouble() * 2 - 1;
            double bright = noise - 0.7 * last; // emphasise the highs: a "crack", not a hiss
            last = noise;
            double crack = bright * Math.exp(-t / 0.012) * (t < 0.05 ? 1 : 0.2);
            phase += 2 * Math.PI * (160 - 900 * t) / SAMPLE_RATE; // low thump, falling
            double thump = Math.sin(phase) * Math.exp(-t / 0.025);
            mix[i] = attack * (0.85 * crack + 0.55 * thump);
            peak = Math.max(peak, Math.abs(mix[i]));
        }
        short[] pcm = new short[n];
        for (int i = 0; i < n; i++) {
            pcm[i] = (short) (mix[i] / peak * 0.95 * Short.MAX_VALUE);
        }
        return pcm;
    }

    /**
     * A hand clap: two very short noise bursts (the second one softer), ~90 ms
     */
    private static short[] clap() {
        int n = (int) (SAMPLE_RATE * 0.09);
        short[] pcm = new short[n];
        Random random = new Random(11);
        double last = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / SAMPLE_RATE;
            double env = Math.exp(-t * 90) + (t > 0.012 ? 0.6 * Math.exp(-(t - 0.012) * 60) : 0);
            double noise = random.nextDouble() * 2 - 1;
            double high = noise - last; // brighter, more "clappy"
            last = noise;
            pcm[i] = (short) (Math.max(-1, Math.min(1, high * env * 0.7)) * Short.MAX_VALUE);
        }
        return pcm;
    }

    /**
     * Gentle "boing" downwards (not scary), ~250 ms
     */
    private static short[] wrong() {
        int n = (int) (SAMPLE_RATE * 0.25);
        short[] pcm = new short[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / n;
            double freq = 260 - 110 * t + 12 * Math.sin(t * 40);
            phase += 2 * Math.PI * freq / SAMPLE_RATE;
            double env = Math.min(1, t * 30) * (1 - t);
            pcm[i] = (short) (Math.sin(phase) * env * 0.45 * Short.MAX_VALUE);
        }
        return pcm;
    }

    /**
     * Notes one after another (each one rings on), with a soft overtone
     */
    private static short[] notes(double[] freqs, double step, double tail) {
        int n = (int) (SAMPLE_RATE * (step * freqs.length + tail));
        double[] mix = new double[n];
        for (int k = 0; k < freqs.length; k++) {
            int start = (int) (SAMPLE_RATE * step * k);
            int len = (int) (SAMPLE_RATE * (step + tail));
            for (int i = 0; i < len && start + i < n; i++) {
                double t = (double) i / SAMPLE_RATE;
                double env = Math.min(1, t * 200) * Math.exp(-t * 14);
                double w = 2 * Math.PI * freqs[k] * t;
                mix[start + i] += (Math.sin(w) + 0.3 * Math.sin(2 * w)) * env;
            }
        }
        short[] pcm = new short[n];
        for (int i = 0; i < n; i++) {
            pcm[i] = (short) (Math.max(-1, Math.min(1, mix[i] * 0.35)) * Short.MAX_VALUE);
        }
        return pcm;
    }
}
