package com.liskovsoft.smartyoutubetv2.common.kids.fun;

import java.util.Random;

/**
 * SmartTubeKids sound effects, synthesised (plain Java: unit tested and rendered to WAV by tools/sfx_preview).
 * No audio files and no third-party sounds. All results are 16-bit mono PCM normalised to ~0.9-0.95 of full scale.
 */
public final class KidsSfxSynth {
    private KidsSfxSynth() {
    }

    /**
     * A hand clap: 3-4 very short noise transients spread over ~10-30 ms (the palms touch in several places), band-passed
     * around 1.2-2 kHz with some body around 500-700 Hz, then a short room tail (~120 ms). Each variant (seed) moves the
     * timings and filters a little, so repeated claps don't sound identical.
     */
    public static short[] clap(int sampleRate, long seed) {
        Random random = new Random(seed);
        int n = (int) (sampleRate * 0.20);
        double[] excitation = new double[n];

        int bursts = 3 + random.nextInt(2);
        double offset = 0;
        double lastStart = 0;
        for (int b = 0; b < bursts; b++) {
            double gain = b == 0 ? 1.0 : 0.6 + random.nextDouble() * 0.4;
            double tau = 0.0018 + random.nextDouble() * 0.0012; // 1.8-3 ms
            int start = (int) (offset * sampleRate);
            for (int i = 0; i < (int) (tau * 8 * sampleRate) && start + i < n; i++) {
                double t = (double) i / sampleRate;
                double attack = Math.min(1, t / 0.0003);
                excitation[start + i] += gain * attack * Math.exp(-t / tau) * (random.nextDouble() * 2 - 1);
            }
            lastStart = offset;
            offset += 0.006 + random.nextDouble() * 0.006; // next contact 6-12 ms later
        }
        // Room tail after the last contact
        int tailStart = (int) (lastStart * sampleRate);
        double tailTau = 0.030 + random.nextDouble() * 0.015;
        for (int i = tailStart; i < n; i++) {
            double t = (double) (i - tailStart) / sampleRate;
            excitation[i] += 0.28 * Math.exp(-t / tailTau) * (random.nextDouble() * 2 - 1);
        }

        double[] bright = bandPass(excitation, sampleRate, 1300 + random.nextDouble() * 700, 1.1);
        double[] body = bandPass(excitation, sampleRate, 500 + random.nextDouble() * 200, 1.6);
        double[] mix = new double[n];
        for (int i = 0; i < n; i++) {
            mix[i] = bright[i] + 0.55 * body[i];
        }
        return normalise(fadeOut(mix, sampleRate, 0.02), 0.95);
    }

    /**
     * A balloon "POP": a bright noise crack (1.5 ms attack, ~50 ms) over a short low falling thump
     */
    public static short[] pop(int sampleRate) {
        int n = (int) (sampleRate * 0.09);
        double[] noise = new double[n];
        Random random = new Random(7);
        for (int i = 0; i < n; i++) {
            double t = (double) i / sampleRate;
            noise[i] = (random.nextDouble() * 2 - 1) * Math.min(1, t / 0.0015) * Math.exp(-t / 0.012);
        }
        double[] crack = bandPass(noise, sampleRate, 2500, 0.7);
        double[] mix = new double[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / sampleRate;
            phase += 2 * Math.PI * Math.max(140, 320 - 1500 * t) / sampleRate; // small tablet speakers: no deep bass
            double thump = Math.sin(phase) * Math.min(1, t / 0.002) * Math.exp(-t / 0.025);
            mix[i] = crack[i] * 2.2 + 0.35 * thump;
        }
        return normalise(fadeOut(mix, sampleRate, 0.01), 0.95);
    }

    /**
     * Right answer: two bell-like notes going up (G5 -> C6), soft attack, ringing decay
     */
    public static short[] correct(int sampleRate) {
        return bells(sampleRate, new double[] {784, 1047}, 0.12, 0.45, 0.9);
    }

    /**
     * Confetti: a sparkling bell arpeggio (C6 E6 G6 C7) with tiny glitter ticks
     */
    public static short[] confetti(int sampleRate) {
        short[] bells = bells(sampleRate, new double[] {1047, 1319, 1568, 2093}, 0.065, 0.45, 0.85);
        Random random = new Random(3);
        double[] mix = new double[bells.length];
        for (int i = 0; i < mix.length; i++) {
            mix[i] = bells[i] / (double) Short.MAX_VALUE;
        }
        double[] ticks = new double[mix.length];
        for (int k = 0; k < 14; k++) { // glitter: very short high ticks at random times
            int start = (int) (random.nextDouble() * (mix.length - sampleRate * 0.01));
            for (int i = 0; i < sampleRate * 0.006 && start + i < mix.length; i++) {
                double t = (double) i / sampleRate;
                ticks[start + i] += (random.nextDouble() * 2 - 1) * Math.exp(-t / 0.0012);
            }
        }
        double[] glitter = bandPass(ticks, sampleRate, 6000, 1.5);
        for (int i = 0; i < mix.length; i++) {
            mix[i] += 0.25 * glitter[i];
        }
        return normalise(mix, 0.9);
    }

    /**
     * Wrong answer: a soft, friendly "uh-oh" (E5 -> C5, marimba-like, with harmonics small speakers can play), never harsh
     */
    public static short[] wrong(int sampleRate) {
        double[] freqs = {659, 523};
        double step = 0.17;
        int n = (int) (sampleRate * (step * freqs.length + 0.25));
        double[] mix = new double[n];
        for (int k = 0; k < freqs.length; k++) {
            int start = (int) (sampleRate * step * k);
            for (int i = 0; start + i < n; i++) {
                double t = (double) i / sampleRate;
                double env = Math.min(1, t / 0.008) * Math.exp(-t / 0.13);
                double w = 2 * Math.PI * freqs[k] * t;
                mix[start + i] += env * (Math.sin(w) + 0.35 * Math.sin(2 * w) * Math.exp(-t / 0.08) + 0.15 * Math.sin(4 * w) * Math.exp(-t / 0.03));
            }
        }
        return normalise(fadeOut(mix, sampleRate, 0.03), 0.85);
    }

    /**
     * Bell notes one after another: partials 1, 2, 3 and a slightly inharmonic 4.2 for the shimmer
     */
    private static short[] bells(int sampleRate, double[] freqs, double step, double ring, double peak) {
        int n = (int) (sampleRate * (step * freqs.length + ring));
        double[] mix = new double[n];
        double[] partials = {1, 2, 3, 4.2};
        double[] gains = {1, 0.45, 0.2, 0.12};
        double[] decays = {ring / 2.5, ring / 4, ring / 6, ring / 9};
        for (int k = 0; k < freqs.length; k++) {
            int start = (int) (sampleRate * step * k);
            for (int i = 0; start + i < n; i++) {
                double t = (double) i / sampleRate;
                double attack = Math.min(1, t / 0.003);
                double value = 0;
                for (int p = 0; p < partials.length; p++) {
                    value += gains[p] * Math.exp(-t / decays[p]) * Math.sin(2 * Math.PI * freqs[k] * partials[p] * t);
                }
                mix[start + i] += attack * value;
            }
        }
        return normalise(fadeOut(mix, sampleRate, 0.04), peak);
    }

    /**
     * RBJ biquad band-pass (constant 0 dB peak gain)
     */
    static double[] bandPass(double[] in, int sampleRate, double centre, double q) {
        double w0 = 2 * Math.PI * centre / sampleRate;
        double alpha = Math.sin(w0) / (2 * q);
        double a0 = 1 + alpha;
        double b0 = alpha / a0;
        double b2 = -alpha / a0;
        double a1 = -2 * Math.cos(w0) / a0;
        double a2 = (1 - alpha) / a0;
        double[] out = new double[in.length];
        double x1 = 0;
        double x2 = 0;
        double y1 = 0;
        double y2 = 0;
        for (int i = 0; i < in.length; i++) {
            double y = b0 * in[i] + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1;
            x1 = in[i];
            y2 = y1;
            y1 = y;
            out[i] = y;
        }
        return out;
    }

    private static double[] fadeOut(double[] mix, int sampleRate, double seconds) {
        int len = Math.min(mix.length, (int) (sampleRate * seconds));
        for (int i = 0; i < len; i++) {
            mix[mix.length - 1 - i] *= (double) i / len;
        }
        return mix;
    }

    static short[] normalise(double[] mix, double peak) {
        double max = 0;
        for (double v : mix) {
            max = Math.max(max, Math.abs(v));
        }
        short[] pcm = new short[mix.length];
        if (max == 0) {
            return pcm;
        }
        for (int i = 0; i < mix.length; i++) {
            pcm[i] = (short) Math.round(mix[i] / max * peak * Short.MAX_VALUE);
        }
        return pcm;
    }

    private static short[] normalise(short[] pcm, double peak) {
        double[] mix = new double[pcm.length];
        for (int i = 0; i < pcm.length; i++) {
            mix[i] = pcm[i];
        }
        return normalise(mix, peak);
    }
}
