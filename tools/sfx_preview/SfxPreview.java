import com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsSfxSynth;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.io.File;

/**
 * SmartTube Kids PT-PT - writes the app's synthesised sound effects (same code as the app) to WAV files, to listen
 * to them on a computer:  sh tools/sfx_preview/run.sh   ->  build/sfx-preview/*.wav
 */
public class SfxPreview {
    private static final int RATE = 22050;

    public static void main(String[] args) throws Exception {
        File dir = new File(args.length > 0 ? args[0] : "build/sfx-preview");
        dir.mkdirs();
        write(new File(dir, "pop.wav"), KidsSfxSynth.pop(RATE));
        write(new File(dir, "confetti.wav"), KidsSfxSynth.confetti(RATE));
        write(new File(dir, "correct.wav"), KidsSfxSynth.correct(RATE));
        write(new File(dir, "wrong.wav"), KidsSfxSynth.wrong(RATE));
        for (int v = 0; v < 4; v++) {
            write(new File(dir, "clap_" + v + ".wav"), KidsSfxSynth.clap(RATE, 1_004 + v)); // the app's 4 variants
        }
        // Clapping as in the break: the 4 variants in a row, 0.7 s apart
        short[][] claps = new short[4][];
        int period = (int) (RATE * 0.7);
        short[] sequence = new short[period * 8];
        for (int v = 0; v < 4; v++) {
            claps[v] = KidsSfxSynth.clap(RATE, 1_004 + v);
        }
        for (int k = 0; k < 8; k++) {
            short[] clap = claps[k % 4];
            System.arraycopy(clap, 0, sequence, k * period, Math.min(clap.length, sequence.length - k * period));
        }
        write(new File(dir, "clapping.wav"), sequence);
        System.out.println("written to " + dir.getAbsolutePath());
    }

    private static void write(File file, short[] pcm) throws Exception {
        byte[] bytes = new byte[pcm.length * 2];
        for (int i = 0; i < pcm.length; i++) {
            bytes[2 * i] = (byte) pcm[i];
            bytes[2 * i + 1] = (byte) (pcm[i] >> 8);
        }
        AudioFormat format = new AudioFormat(RATE, 16, 1, true, false);
        AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(bytes), format, pcm.length),
                AudioFileFormat.Type.WAVE, file);
    }
}
