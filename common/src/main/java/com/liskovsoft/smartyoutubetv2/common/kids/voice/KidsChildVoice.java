package com.liskovsoft.smartyoutubetv2.common.kids.voice;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;

/**
 * The "child" voice effect on the device: a plain Java equivalent of Praat "Change gender" (the PC generator,
 * tools/voice/gen_voice.py, uses Praat through parselmouth):
 * <ol>
 * <li>formant shift: the samples are read as if recorded at rate x formantRatio (all frequencies x ratio);</li>
 * <li>pitch: autocorrelation tracking, pulses, then TD-PSOLA with the new median (Hz) and the pitch range factor
 * (in semitones around the median), duration x formantRatio x durationFactor;</li>
 * <li>resampling back to the original rate (anti-alias FIR + linear interpolation), peak normalisation.</li>
 * </ol>
 * Validated against Praat by tools/voice/validate_child_effect.py (F0 median and spectral centroid).
 * Cost: O(n) apart from the pitch tracking (~1 s per phrase on a 2015 32-bit tablet).
 */
public final class KidsChildVoice {
    public static final double FORMANT_RATIO = 1.22;
    public static final double PITCH_MEDIAN = 270;
    public static final double PITCH_RANGE = 1.5;
    public static final double DURATION = 0.88;
    public static final double PITCH_FLOOR = 75;
    public static final double PITCH_CEILING = 600;
    public static final double PEAK = 0.95;

    private KidsChildVoice() {
    }

    public static float[] process(float[] input, int rate) {
        return process(input, rate, FORMANT_RATIO, PITCH_MEDIAN, PITCH_RANGE, DURATION);
    }

    public static float[] process(float[] input, int rate, double formantRatio, double newMedian, double rangeFactor, double durationFactor) {
        float[] x = input.clone();
        double mean = 0;
        for (float v : x) {
            mean += v;
        }
        mean /= Math.max(1, x.length);
        for (int i = 0; i < x.length; i++) {
            x[i] -= mean;
        }

        // 1. Pitch of the original (the formant shift multiplies it by the same ratio, cancelled below)
        double hop = rate * 0.01;
        double[] f0 = trackPitch(x, rate, hop);
        double median = median(f0);
        if (median <= 0) {
            median = newMedian / formantRatio; // unvoiced only: keep the formant shift
        }

        // 2. Pulses (analysis marks) on the original samples
        int[] marks = new int[x.length / 20 + 16];
        int[] periods = new int[marks.length];
        boolean[] voiced = new boolean[marks.length];
        int count = 0;
        int unvoicedStep = (int) Math.round(rate * 0.01);
        int pos = 0;
        while (pos < x.length && count < marks.length) {
            double f = f0At(f0, pos / hop);
            if (f > 0) {
                int period = (int) Math.round(rate / f);
                int start = Math.max(0, pos - period / 5);
                int end = Math.min(x.length - 1, pos + (count > 0 && voiced[count - 1] ? period / 5 : period));
                int best = pos < x.length ? pos : x.length - 1;
                for (int i = start; i <= end; i++) {
                    if (x[i] > x[best]) {
                        best = i;
                    }
                }
                if (count > 0 && best <= marks[count - 1]) {
                    best = Math.min(x.length - 1, marks[count - 1] + period);
                }
                marks[count] = best;
                periods[count] = period;
                voiced[count] = true;
                count++;
                pos = best + period;
            } else {
                marks[count] = pos;
                periods[count] = unvoicedStep;
                voiced[count] = false;
                count++;
                pos += unvoicedStep;
            }
        }

        // 3. TD-PSOLA in the shifted time base (rate x ratio): duration x ratio x durationFactor in samples
        double stretch = formantRatio * durationFactor;
        int outLength = (int) (x.length * stretch) + 1;
        float[] y = new float[outLength];
        float[] weight = new float[outLength];
        double shiftedRate = rate * formantRatio;
        double s = count > 0 ? marks[0] * stretch : 0;
        int k = 0;
        while (s < outLength && count > 0) {
            double a = s / stretch;
            while (k + 1 < count && Math.abs(marks[k + 1] - a) <= Math.abs(marks[k] - a)) {
                k++;
            }
            int period = periods[k];
            double step;
            if (voiced[k]) {
                double f = f0At(f0, marks[k] / hop);
                if (f <= 0) {
                    f = rate / (double) period;
                }
                double target = newMedian * Math.pow(f / median, rangeFactor);
                target = Math.max(50, Math.min(1000, target));
                step = shiftedRate / target;
            } else {
                step = period;
            }
            int center = (int) Math.round(s);
            int mark = marks[k];
            for (int j = -period; j <= period; j++) {
                int src = mark + j;
                int dst = center + j;
                if (src < 0 || src >= x.length || dst < 0 || dst >= outLength) {
                    continue;
                }
                float w = (float) (0.5 + 0.5 * Math.cos(Math.PI * j / (period + 1)));
                y[dst] += x[src] * w;
                weight[dst] += w;
            }
            s += Math.max(1, step);
        }
        // Overlap gain a quarter (in dB) of the way from none (Praat: raising the pitch adds energy to the voiced parts) and
        // full normalisation: closest to Praat's spectral balance in validate_child_effect.py
        for (int i = 0; i < outLength; i++) {
            if (weight[i] > 1) {
                y[i] /= (float) Math.pow(weight[i], 0.25);
            }
        }

        // 4. Back to the original rate: y is at rate x ratio -> keep every ratio-th sample (low-passed first)
        float[] filtered = formantRatio > 1 ? lowPass(y, 0.5 / formantRatio * 0.92) : y;
        int length = (int) (outLength / formantRatio);
        float[] out = new float[length];
        float peak = 0;
        for (int m = 0; m < length; m++) {
            double p = m * formantRatio;
            int i = (int) p;
            double frac = p - i;
            float a = filtered[Math.min(i, outLength - 1)];
            float b = filtered[Math.min(i + 1, outLength - 1)];
            out[m] = (float) (a + (b - a) * frac);
            peak = Math.max(peak, Math.abs(out[m]));
        }
        if (peak > 0) {
            float gain = (float) (PEAK / peak);
            for (int m = 0; m < length; m++) {
                out[m] *= gain;
            }
        }
        return out;
    }

    /**
     * F0 per hop (0 = unvoiced): normalised cross-correlation on a 2x decimated copy, octave check, median smoothing
     */
    static double[] trackPitch(float[] x, int rate, double hop) {
        int factor = rate >= 16000 ? 2 : 1;
        int r = rate / factor;
        float[] d = factor == 1 ? x : decimate(x, factor);
        int minLag = (int) Math.floor(r / PITCH_CEILING);
        int maxLag = (int) Math.ceil(r / PITCH_FLOOR);
        int window = maxLag; // one floor period, compared with the next one
        int frames = (int) (x.length / hop) + 1;
        double[] f0 = new double[frames];
        double globalEnergy = 0;
        for (float v : d) {
            globalEnergy = Math.max(globalEnergy, Math.abs(v));
        }
        double silence = globalEnergy * 0.03;
        double[] corr = new double[maxLag + 2];
        for (int fr = 0; fr < frames; fr++) {
            int start = (int) (fr * hop / factor) - window / 2;
            if (start < 0 || start + window + maxLag + 1 >= d.length) {
                continue;
            }
            double e0 = 0;
            double amp = 0;
            for (int i = 0; i < window; i++) {
                e0 += d[start + i] * d[start + i];
                amp = Math.max(amp, Math.abs(d[start + i]));
            }
            if (amp < silence || e0 <= 0) {
                continue;
            }
            double best = 0;
            for (int lag = minLag; lag <= maxLag + 1; lag++) {
                double c = 0;
                double e1 = 0;
                for (int i = 0; i < window; i++) {
                    float b = d[start + i + lag];
                    c += d[start + i] * b;
                    e1 += b * b;
                }
                corr[lag] = e1 > 0 ? c / Math.sqrt(e0 * e1) : 0;
                best = Math.max(best, corr[lag]);
            }
            if (best < 0.5) {
                continue;
            }
            // The first local peak close to the best one (avoids picking 2 periods)
            int chosen = -1;
            for (int lag = minLag + 1; lag <= maxLag; lag++) {
                if (corr[lag] >= 0.88 * best && corr[lag] >= corr[lag - 1] && corr[lag] >= corr[lag + 1]) {
                    chosen = lag;
                    break;
                }
            }
            if (chosen < 0) {
                continue;
            }
            double a = corr[chosen - 1];
            double b = corr[chosen];
            double c = corr[chosen + 1];
            double denom = a - 2 * b + c;
            double offset = denom != 0 ? 0.5 * (a - c) / denom : 0;
            f0[fr] = r / (chosen + Math.max(-0.5, Math.min(0.5, offset)));
        }
        // Median smoothing (5 frames) and short gaps filled
        double[] smooth = f0.clone();
        double[] window5 = new double[5];
        for (int i = 0; i < frames; i++) {
            if (f0[i] <= 0) {
                continue;
            }
            int n = 0;
            for (int j = i - 2; j <= i + 2; j++) {
                if (j >= 0 && j < frames && f0[j] > 0) {
                    window5[n++] = f0[j];
                }
            }
            Arrays.sort(window5, 0, n);
            smooth[i] = window5[n / 2];
        }
        for (int i = 1; i + 1 < frames; i++) {
            if (smooth[i] <= 0 && smooth[i - 1] > 0 && smooth[i + 1] > 0) {
                smooth[i] = (smooth[i - 1] + smooth[i + 1]) / 2;
            }
        }
        return smooth;
    }

    private static double f0At(double[] f0, double frame) {
        int i = (int) Math.round(frame);
        return i >= 0 && i < f0.length ? f0[i] : 0;
    }

    static double median(double[] f0) {
        double[] voiced = new double[f0.length];
        int n = 0;
        for (double v : f0) {
            if (v > 0) {
                voiced[n++] = v;
            }
        }
        if (n == 0) {
            return 0;
        }
        Arrays.sort(voiced, 0, n);
        return voiced[n / 2];
    }

    private static float[] decimate(float[] x, int factor) {
        float[] filtered = lowPass(x, 0.5 / factor * 0.9);
        float[] out = new float[x.length / factor];
        for (int i = 0; i < out.length; i++) {
            out[i] = filtered[i * factor];
        }
        return out;
    }

    /**
     * Windowed-sinc FIR low pass (Blackman, 63 taps); cutoff in cycles per sample
     */
    static float[] lowPass(float[] x, double cutoff) {
        int taps = 63;
        int half = taps / 2;
        float[] h = new float[taps];
        double sum = 0;
        for (int i = 0; i < taps; i++) {
            int n = i - half;
            double sinc = n == 0 ? 2 * cutoff : Math.sin(2 * Math.PI * cutoff * n) / (Math.PI * n);
            double w = 0.42 - 0.5 * Math.cos(2 * Math.PI * i / (taps - 1)) + 0.08 * Math.cos(4 * Math.PI * i / (taps - 1));
            h[i] = (float) (sinc * w);
            sum += h[i];
        }
        for (int i = 0; i < taps; i++) {
            h[i] /= sum;
        }
        float[] out = new float[x.length];
        for (int i = 0; i < x.length; i++) {
            float acc = 0;
            int from = Math.max(0, i - half);
            int to = Math.min(x.length - 1, i + half);
            for (int j = from; j <= to; j++) {
                acc += x[j] * h[j - i + half];
            }
            out[i] = acc;
        }
        return out;
    }

    // ---- 16-bit mono WAV ----

    public static byte[] toWav(float[] samples, int rate) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(44 + samples.length * 2);
        int dataSize = samples.length * 2;
        writeAscii(out, "RIFF");
        writeInt(out, 36 + dataSize);
        writeAscii(out, "WAVE");
        writeAscii(out, "fmt ");
        writeInt(out, 16);
        writeShort(out, 1);
        writeShort(out, 1);
        writeInt(out, rate);
        writeInt(out, rate * 2);
        writeShort(out, 2);
        writeShort(out, 16);
        writeAscii(out, "data");
        writeInt(out, dataSize);
        for (float v : samples) {
            int s = (int) Math.round(Math.max(-1, Math.min(1, v)) * 32767);
            writeShort(out, s);
        }
        return out.toByteArray();
    }

    /**
     * @return {samples, rate} of a 16-bit PCM WAV (mono or the first channel)
     */
    public static Object[] fromWav(byte[] wav) {
        int pos = 12;
        int channels = 1;
        int rate = 24000;
        int bits = 16;
        while (pos + 8 <= wav.length) {
            String id = new String(wav, pos, 4);
            int size = readInt(wav, pos + 4);
            if ("fmt ".equals(id)) {
                channels = readShort(wav, pos + 10);
                rate = readInt(wav, pos + 12);
                bits = readShort(wav, pos + 22);
            } else if ("data".equals(id)) {
                if (bits != 16) {
                    throw new IllegalArgumentException("16-bit WAV only");
                }
                int frames = Math.min(size, wav.length - pos - 8) / (2 * channels);
                float[] samples = new float[frames];
                for (int i = 0; i < frames; i++) {
                    samples[i] = (short) readShort(wav, pos + 8 + i * 2 * channels) / 32768f;
                }
                return new Object[] {samples, rate};
            }
            pos += 8 + size + (size & 1);
        }
        throw new IllegalArgumentException("no WAV data");
    }

    private static void writeAscii(ByteArrayOutputStream out, String s) {
        for (int i = 0; i < s.length(); i++) {
            out.write(s.charAt(i));
        }
    }

    private static void writeInt(ByteArrayOutputStream out, int v) {
        out.write(v);
        out.write(v >> 8);
        out.write(v >> 16);
        out.write(v >> 24);
    }

    private static void writeShort(ByteArrayOutputStream out, int v) {
        out.write(v);
        out.write(v >> 8);
    }

    private static int readInt(byte[] b, int p) {
        return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8) | ((b[p + 2] & 0xFF) << 16) | ((b[p + 3] & 0xFF) << 24);
    }

    private static int readShort(byte[] b, int p) {
        return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8);
    }
}
