import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsChildVoice;

import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * Desktop runner of the app's child voice effect (KidsChildVoice): in.wav -> out.wav (16-bit mono).
 * Used by validate_child_effect.py to compare it with Praat "Change gender".
 */
public class ChildEffectCli {
    public static void main(String[] args) throws Exception {
        Object[] wav = KidsChildVoice.fromWav(Files.readAllBytes(Paths.get(args[0])));
        float[] samples = (float[]) wav[0];
        int rate = (Integer) wav[1];
        long start = System.nanoTime();
        float[] out = KidsChildVoice.process(samples, rate);
        long ms = (System.nanoTime() - start) / 1_000_000;
        Files.write(Paths.get(args[1]), KidsChildVoice.toWav(out, rate));
        System.out.println("java_ms=" + ms + " in_s=" + samples.length / (double) rate + " out_s=" + out.length / (double) rate);
    }
}
