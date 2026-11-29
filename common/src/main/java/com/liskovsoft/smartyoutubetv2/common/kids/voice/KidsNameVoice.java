package com.liskovsoft.smartyoutubetv2.common.kids.voice;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf;
import com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.List;

/**
 * The phrases with the child's and the hero's names, made on the device (no PC needed):
 * <ol>
 * <li>the active country pack's names library (names/&lt;name&gt;/, pre-made for the common names, default hero), or</li>
 * <li>Microsoft Edge read-aloud TTS (internet, the pack's voice) + the child effect on the device
 * ({@link KidsChildVoice}) -> files/voice/&lt;key&gt;__nome.wav.</li>
 * </ol>
 * Only the ~30 named phrases are made; the generic clips come with the app/pack. Offline or refused: the named
 * phrases fall back to the generic clips and the generation is retried at the next start.
 */
public final class KidsNameVoice {
    private static final String DIR = "voice";
    private static final String STATE = "names.json";
    private static final String DEFAULT_VOICE = "pt-PT-DuarteNeural";
    private static volatile boolean sRunning;

    public interface Listener {
        void onProgress(int done, int total);

        /**
         * @param error null = all clips made
         */
        void onFinished(int made, @Nullable String error);
    }

    private KidsNameVoice() {
    }

    public static boolean isRunning() {
        return sRunning;
    }

    /**
     * Are the named clips made for the current names (and complete)?
     */
    public static boolean isReady(Context context) {
        JSONObject state = readState(context);
        return state != null && state.optBoolean("complete") && signature(context).equals(state.optString("signature"));
    }

    /**
     * At the app start: retry quietly (no UI) when the names changed or the last run didn't finish
     */
    public static void retryIfNeeded(Context context) {
        KidsData data = KidsData.instance(context);
        if ((data.getChildName().isEmpty() && !packNeedsVoice(context)) || isReady(context) || sRunning) {
            return;
        }
        if (readState(context) == null && hasImportedNamedClips(context)) {
            return; // a voice pack made on a PC (voz.zip): never replaced automatically
        }
        Context appContext = context.getApplicationContext();
        new Thread(() -> generate(appContext, null), "KidsNameVoice").start();
    }

    private static boolean hasImportedNamedClips(Context context) {
        String[] files = new File(context.getFilesDir(), DIR).list();
        for (int i = 0; files != null && i < files.length; i++) {
            if (files[i].contains(KidsVoice.NAME_SUFFIX + ".")) {
                return true;
            }
        }
        return false;
    }

    private static String signature(Context context) {
        KidsData data = KidsData.instance(context);
        return data.getChildNameSay() + "|" + data.getHeroNameSay() + "|" + voiceConfig(context)[0] + "|"
                + PackManager.getActiveId(context, "country");
    }

    /**
     * {voice, rate, pitch, effect} of the active country pack (default: pt-PT Duarte, child effect)
     */
    private static String[] voiceConfig(Context context) {
        PackManager.Pack country = PackManager.country(context);
        if (country == null) {
            return new String[] {DEFAULT_VOICE, "+0%", "+0Hz", "child"};
        }
        String voice = country.manifest.generator.get("voice");
        String rate = country.manifest.generator.get("rate");
        String pitch = country.manifest.generator.get("pitch");
        String effect = country.manifest.generator.get("effect");
        return new String[] {voice != null ? voice : DEFAULT_VOICE, rate != null ? rate : "+0%", pitch != null ? pitch : "+0Hz",
                effect != null ? effect : "child"};
    }

    @Nullable
    private static String phraseList(Context context) {
        PackManager.Pack country = PackManager.country(context);
        if (country != null && country.manifest.phrases != null) {
            return country.readText(country.manifest.phrases);
        }
        InputStream is = null;
        try {
            is = context.getAssets().open("kids/phrases.txt"); // copied from tools/voice/phrases.txt at build time
            return Helpers.toString(is);
        } catch (Exception e) {
            return null;
        } finally {
            FileHelpers.closeStream(is);
        }
    }

    /**
     * Blocking (call on a background thread).
     */
    public static synchronized void generate(Context context, @Nullable Listener listener) {
        sRunning = true;
        int made = 0;
        String error = null;
        try {
            KidsData data = KidsData.instance(context);
            String phrasesText = phraseList(context);
            if (phrasesText == null) {
                throw new IllegalStateException("no phrase list");
            }
            List<KidsNamePhrases.Phrase> all = KidsNamePhrases.parse(phrasesText);
            List<KidsNamePhrases.Phrase> named = data.getChildName().isEmpty() ? new java.util.ArrayList<KidsNamePhrases.Phrase>()
                    : KidsNamePhrases.named(all);
            File dir = new File(context.getFilesDir(), DIR);
            dir.mkdirs();
            String signature = signature(context);
            writeState(context, signature, false, 0);
            String[] config = voiceConfig(context);
            EdgeTtsClient client = null;

            // 0. A country pack without its generic clips (e.g. a pack bundled without audio): made once, in its folder
            List<KidsNamePhrases.Phrase> generic = missingGeneric(context, all);
            int total = generic.size() + named.size();
            File packVoice = genericDir(context);
            for (KidsNamePhrases.Phrase phrase : generic) {
                if (client == null) {
                    client = new EdgeTtsClient();
                }
                String text = KidsNamePhrases.spoken(phrase.generic, data.getChildNameSay(), data.getHeroNameSay());
                write(new File(packVoice, phrase.key + ".wav"), synthesize(context, client, text, config));
                made++;
                if (listener != null) {
                    listener.onProgress(made, total);
                }
            }

            // 1. The pack's names library (default hero only: the clips say the default hero's name)
            File library = libraryFor(context, data);
            for (int i = 0; i < named.size(); i++) {
                KidsNamePhrases.Phrase phrase = named.get(i);
                File libraryClip = library != null ? findClip(library, phrase.key + KidsVoice.NAME_SUFFIX) : null;
                deleteNamed(dir, phrase.key);
                if (libraryClip != null) {
                    String name = libraryClip.getName();
                    copy(libraryClip, new File(dir, phrase.key + KidsVoice.NAME_SUFFIX + name.substring(name.lastIndexOf('.'))));
                } else {
                    // 2. Online voice + child effect on the device
                    if (client == null) {
                        client = new EdgeTtsClient();
                    }
                    String text = KidsNamePhrases.spoken(phrase.named, data.getChildNameSay(), data.getHeroNameSay());
                    write(new File(dir, phrase.key + KidsVoice.NAME_SUFFIX + ".wav"), synthesize(context, client, text, config));
                }
                made++;
                if (listener != null) {
                    listener.onProgress(made, total);
                }
            }
            writeState(context, signature, true, made);
            KidsPerf.log("voice: named clips made %d (library=%s)", made, library != null);
        } catch (Exception e) {
            error = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            KidsPerf.log("voice: named clips stopped after %d: %s", made, error);
        } finally {
            sRunning = false;
        }
        if (listener != null) {
            listener.onFinished(made, error);
        }
    }

    private static byte[] synthesize(Context context, EdgeTtsClient client, String text, String[] config) throws Exception {
        byte[] mp3 = client.synthesize(text, config[0], config[1], config[2]);
        Object[] pcm = decodeMp3(context, mp3);
        float[] samples = (float[]) pcm[0];
        int rate = (Integer) pcm[1];
        if (!"none".equals(config[3])) {
            samples = KidsChildVoice.process(samples, rate);
        }
        return KidsChildVoice.toWav(samples, rate);
    }

    /**
     * The active country pack's clip folder (null = built-in language: its clips come with the app)
     */
    @Nullable
    private static File genericDir(Context context) {
        PackManager.Pack country = PackManager.country(context);
        if (country == null) {
            return null;
        }
        String clips = country.manifest.voice.get(country.manifest.locale);
        File dir = country.file(clips != null ? clips : "voice/");
        dir.mkdirs();
        return dir;
    }

    private static List<KidsNamePhrases.Phrase> missingGeneric(Context context, List<KidsNamePhrases.Phrase> all) {
        List<KidsNamePhrases.Phrase> missing = new java.util.ArrayList<>();
        File dir = genericDir(context);
        if (dir == null) {
            return missing;
        }
        for (KidsNamePhrases.Phrase phrase : all) {
            if (!phrase.generic.isEmpty() && findClip(dir, phrase.key) == null) {
                missing.add(phrase);
            }
        }
        return missing;
    }

    /**
     * The active country pack has no (or not all) generic clips: "Preparar a voz" makes them
     */
    public static boolean packNeedsVoice(Context context) {
        File dir = genericDir(context);
        String[] files = dir != null ? dir.list() : null;
        return dir != null && (files == null || files.length == 0);
    }

    /**
     * names/&lt;normalised name&gt;/ of the active country pack, when the hero is the pack's default
     */
    @Nullable
    private static File libraryFor(Context context, KidsData data) {
        if (!data.isDefaultHeroName()) {
            return null;
        }
        String name = KidsNamePhrases.normalise(data.getChildNameSay());
        PackManager.Pack country = PackManager.country(context);
        if (country != null) {
            File dir = new File(country.file("names"), name);
            if (dir.isDirectory()) {
                return dir;
            }
        }
        // Names packs (the library in parts, e.g. ...pt-pt.names-1): any installed one of the active language
        String locale = country != null ? country.manifest.locale : "pt-PT";
        for (PackManager.Pack pack : PackManager.list(context, "country")) {
            if (locale.equals(pack.manifest.locale) && PackManager.isNamesPack(pack)) {
                File dir = new File(pack.file("names"), name);
                if (dir.isDirectory()) {
                    return dir;
                }
            }
        }
        return null;
    }

    @Nullable
    private static File findClip(File dir, String base) {
        for (String ext : new String[] {".ogg", ".mp3", ".wav"}) {
            File file = new File(dir, base + ext);
            if (file.isFile()) {
                return file;
            }
        }
        return null;
    }

    private static void deleteNamed(File dir, String key) {
        for (String ext : new String[] {".ogg", ".mp3", ".wav"}) {
            FileHelpers.delete(new File(dir, key + KidsVoice.NAME_SUFFIX + ext));
        }
    }

    @Nullable
    private static JSONObject readState(Context context) {
        File file = new File(new File(context.getFilesDir(), DIR), STATE);
        if (!file.isFile()) {
            return null;
        }
        InputStream is = null;
        try {
            is = new FileInputStream(file);
            return new JSONObject(Helpers.toString(is));
        } catch (Exception e) {
            return null;
        } finally {
            FileHelpers.closeStream(is);
        }
    }

    private static void writeState(Context context, String signature, boolean complete, int count) throws Exception {
        JSONObject state = new JSONObject();
        state.put("signature", signature);
        state.put("complete", complete);
        state.put("count", count);
        state.put("created", System.currentTimeMillis() / 1000);
        write(new File(new File(context.getFilesDir(), DIR), STATE), state.toString().getBytes("UTF-8"));
    }

    private static void write(File file, byte[] data) throws Exception {
        File tmp = new File(file.getPath() + ".tmp");
        OutputStream os = new FileOutputStream(tmp);
        try {
            os.write(data);
        } finally {
            os.close();
        }
        if (!tmp.renameTo(file)) {
            FileHelpers.delete(file);
            tmp.renameTo(file);
        }
    }

    private static void copy(File from, File to) throws Exception {
        InputStream is = new FileInputStream(from);
        try {
            byte[] data = new byte[(int) from.length()];
            int offset = 0;
            int read;
            while (offset < data.length && (read = is.read(data, offset, data.length - offset)) > 0) {
                offset += read;
            }
            write(to, data);
        } finally {
            FileHelpers.closeStream(is);
        }
    }

    /**
     * MP3 -> mono float PCM with the platform decoder (MediaCodec, API 16+)
     * @return {samples, rate}
     */
    private static Object[] decodeMp3(Context context, byte[] mp3) throws Exception {
        File tmp = new File(context.getCacheDir(), "kids_tts.mp3");
        write(tmp, mp3);
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        try {
            extractor.setDataSource(tmp.getPath());
            MediaFormat format = extractor.getTrackFormat(0);
            extractor.selectTrack(0);
            int rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            int channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            codec.configure(format, null, null, 0);
            codec.start();
            ByteBuffer[] inputs = codec.getInputBuffers();
            ByteBuffer[] outputs = codec.getOutputBuffers();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            java.io.ByteArrayOutputStream pcm = new java.io.ByteArrayOutputStream();
            boolean inputDone = false;
            boolean outputDone = false;
            long deadline = System.currentTimeMillis() + 20_000;
            while (!outputDone && System.currentTimeMillis() < deadline) {
                if (!inputDone) {
                    int in = codec.dequeueInputBuffer(10_000);
                    if (in >= 0) {
                        int size = extractor.readSampleData(inputs[in], 0);
                        if (size < 0) {
                            codec.queueInputBuffer(in, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(in, 0, size, extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                    }
                }
                int out = codec.dequeueOutputBuffer(info, 10_000);
                if (out >= 0) {
                    ByteBuffer buffer = outputs[out];
                    byte[] chunk = new byte[info.size];
                    buffer.position(info.offset);
                    buffer.get(chunk);
                    buffer.clear();
                    pcm.write(chunk);
                    codec.releaseOutputBuffer(out, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                } else if (out == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED) {
                    outputs = codec.getOutputBuffers();
                } else if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat outFormat = codec.getOutputFormat();
                    rate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    channels = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                }
            }
            byte[] bytes = pcm.toByteArray();
            int frames = bytes.length / (2 * channels);
            float[] samples = new float[frames];
            for (int i = 0; i < frames; i++) {
                int p = i * 2 * channels;
                samples[i] = (short) ((bytes[p] & 0xFF) | (bytes[p + 1] << 8)) / 32768f;
            }
            return new Object[] {samples, rate};
        } finally {
            if (codec != null) {
                try {
                    codec.stop();
                } catch (Exception e) {
                    // ignore
                }
                codec.release();
            }
            extractor.release();
            FileHelpers.delete(tmp);
        }
    }
}
