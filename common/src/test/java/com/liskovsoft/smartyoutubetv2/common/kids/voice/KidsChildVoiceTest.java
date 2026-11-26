package com.liskovsoft.smartyoutubetv2.common.kids.voice;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * The child effect on a synthetic adult vowel (120 Hz pulses through two resonances). The comparison with Praat on
 * real speech is tools/voice/validate_child_effect.py.
 */
public class KidsChildVoiceTest {
    private static final int RATE = 24000;

    private static float[] vowel(double f0, double seconds) {
        int n = (int) (RATE * seconds);
        float[] out = new float[n];
        double phase = 0;
        double[] y1 = new double[3];
        double[] y2 = new double[3];
        for (int i = 0; i < n; i++) {
            phase += f0 * (1 + 0.03 * Math.sin(2 * Math.PI * 3 * i / RATE)) / RATE;
            double pulse = 0;
            if (phase >= 1) {
                phase -= 1;
                pulse = 1;
            }
            // two resonators (formants ~700 Hz and ~1200 Hz)
            double v1 = resonate(y1, pulse, 700, 0.97);
            double v2 = resonate(y2, v1, 1200, 0.96);
            out[i] = (float) (v2 * 0.02);
        }
        return out;
    }

    private static double resonate(double[] y, double x, double freq, double r) {
        double w = 2 * Math.PI * freq / RATE;
        double v = x + 2 * r * Math.cos(w) * y[0] - r * r * y[1];
        y[1] = y[0];
        y[0] = v;
        return v;
    }

    @Test
    public void raisesPitchShortensAndNormalises() {
        float[] input = vowel(120, 1.5);
        double inMedian = KidsChildVoice.median(KidsChildVoice.trackPitch(input, RATE, RATE * 0.01));
        assertEquals(120, inMedian, 6);

        float[] output = KidsChildVoice.process(input, RATE);
        double outMedian = KidsChildVoice.median(KidsChildVoice.trackPitch(output, RATE, RATE * 0.01));
        assertEquals(KidsChildVoice.PITCH_MEDIAN, outMedian, KidsChildVoice.PITCH_MEDIAN * 0.08);
        assertEquals(input.length * KidsChildVoice.DURATION, output.length, input.length * 0.01);

        float peak = 0;
        for (float v : output) {
            peak = Math.max(peak, Math.abs(v));
        }
        assertEquals(KidsChildVoice.PEAK, peak, 0.001);
    }

    @Test
    public void wavRoundTrip() {
        float[] samples = {0f, 0.5f, -0.5f, 0.25f};
        Object[] back = KidsChildVoice.fromWav(KidsChildVoice.toWav(samples, 22050));
        float[] read = (float[]) back[0];
        assertEquals(22050, (int) (Integer) back[1]);
        assertEquals(4, read.length);
        assertTrue(Math.abs(read[1] - 0.5f) < 0.001);
        assertTrue(Math.abs(read[2] + 0.5f) < 0.001);
    }
}
