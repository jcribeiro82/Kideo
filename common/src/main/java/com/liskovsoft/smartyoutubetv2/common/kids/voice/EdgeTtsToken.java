package com.liskovsoft.smartyoutubetv2.common.kids.voice;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Sec-MS-GEC v2 token of the Microsoft Edge read-aloud service, ported from edge-tts 7.3 (drm.py,
 * generate_sec_ms_gec_v2): "&lt;CS64 16 hex&gt;-&lt;SHA-256 64 hex&gt;" of the Windows file time (rounded down to
 * 5 minutes) + the trusted client token. Plain Java, unit tested against edge-tts outputs.<br/>
 * Unofficial endpoint: it may change at any time (then update the constants from a newer edge-tts).
 */
public final class EdgeTtsToken {
    public static final String TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4";
    public static final String CHROMIUM_FULL_VERSION = "143.0.3650.75";
    public static final String SEC_MS_GEC_VERSION = "2-" + CHROMIUM_FULL_VERSION;
    private static final long WIN_EPOCH = 11644473600L;
    private static final long M = 0xFFFFFFFFL;

    private static final long CS64_ADJUSTMENT0 = 0xF2F90B1AL;
    private static final long CS64_ADJUSTMENT1 = 0xB1A0000L;
    private static final long[][] CS64_COEFFICIENTS = {{0xE82E91B1L, 0xB32700D0L}, {0x44DE24C6L, 0x88DFF51DL}, {0x3BEB65BCL, 0x29514038L},
            {0xC89C5933L, 0xB328CBDFL}, {0x8D1EC211L, 0xD405B4D5L}, {0x314EF5D5L, 0x26E55F3CL}, {0xE92491B1L, 0x607801C6L},
            {0xF0A5B9D5L, 0x82B2C1FBL}, {0x6064CF3L, 0xFA51A3DAL}, {0xDA79FA60L, 0x207CC464L}, {0xBED20560L, 0x3C3C74F3L},
            {0x89F9C9F8L, 0xD2D14B61L}, {0x35FA38C6L, 0xBB04A2C1L}, {0xCB49E3C6L, 0xC5626167L}};
    private static final long CS64_FACTOR = 0x82893933L;
    private static final long SHA256_ADJUSTMENT = 0xC9DC06A7L;
    private static final long[] K = {0x428A2F98L, 0x71374491L, 0xB5C0FBCFL, 0xE9B5DBA5L, 0x3956C25BL, 0x59F111F1L, 0x923F82A4L,
            0xAB1C5ED5L, 0xD807AA98L, 0x12835B01L, 0x243185BEL, 0x550C7DC3L, 0x72BE5D74L, 0x80DEB1FEL, 0x9BDC06A7L, 0xC19BF174L,
            0xE49B69C1L, 0xEFBE4786L, 0xFC19DC6L, 0x240CA1CCL, 0x2DE92C6FL, 0x4A7484AAL, 0x5CB0A9DCL, 0x76F988DAL, 0x983E5152L,
            0xA831C66DL, 0xB00327C8L, 0xBF597FC7L, 0xC6E00BF3L, 0xD5A79147L, 0x6CA6351L, 0x14292967L, 0x27B70A85L, 0x2E1B2138L,
            0x4D2C6DFCL, 0x53380D13L, 0x650A7354L, 0x766A0ABBL, 0x81C2C92EL, 0x92722C85L, 0xA2BFE8A1L, 0xA81A664BL, 0xC24B8B70L,
            0xC76C51A3L, 0xD192E819L, 0xD6990624L, 0xF40E3585L, 0x106AA070L, 0x19A4C116L, 0x1E376C08L, 0x2748774CL, 0x34B0BCB5L,
            0x391C0CB3L, 0x4ED8AA4AL, 0x5B9CCA4FL, 0x682E6FF3L, 0x748F82EEL, 0x78A5636FL, 0x84C87814L, 0x8CC70208L, 0x90BEFFFAL,
            0xA4506CEBL, 0xBEF9A3F7L, 0xC67178F2L};
    private static final long[] SHA256_INITIAL = {0x6A09E667L, 0xBB67AE85L, 0x3C6EF372L, 0xA54FF53AL, 0x510E527FL, 0x9B05688CL,
            0x1F83D9ABL, 0x5BE0CD19L};
    private static final long[] SHA256_SCHEDULE = {0xEB24BF9EL, 0x1558691FL, 0xA0C09EE2L, 0xCFA32BAL, 0xA622EE8CL, 0xD1DD9491L,
            0xC0DD25A0L, 0xF9E70AB6L, 0xF0C31573L, 0x7058CE4EL, 0x7188E606L, 0xE5AB33L, 0xD258B060L, 0x72766564L};
    private static final long SHA256_SIGMA0_ADJUSTMENT = 0x59C0B80L;
    private static final long SHA256_SIGMA1_ADJUSTMENT = 0xB92C0L;
    private static final long[] SHA256_STATE = {0xFD9FBEA2L, 0x91243CE7L, 0xBE499094L, 0xCD2E1E0AL, 0x6C006F49L, 0x4BD35ABL,
            0xFEB0A7E4L, 0x3EFFBD2L};

    private EdgeTtsToken() {
    }

    /**
     * @param unixSeconds current time (corrected by the server Date if the clock is off)
     */
    public static String generate(long unixSeconds) {
        long ticks = unixSeconds + WIN_EPOCH;
        ticks -= ticks % 300;
        String text = ticks + "0000000" + TRUSTED_CLIENT_TOKEN; // * 10^7 (100 ns units)
        byte[] data = text.getBytes(Charset.forName("US-ASCII"));
        long[] digest = sha256(data);
        byte[] digestBytes = new byte[32];
        StringBuilder sha = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            for (int b = 0; b < 4; b++) {
                digestBytes[i * 4 + b] = (byte) (digest[i] >>> (24 - 8 * b));
            }
            sha.append(String.format(Locale.ROOT, "%08X", digest[i]));
        }
        long[] cs = cs64(data, digestBytes);
        StringBuilder cs64 = new StringBuilder();
        for (long word : cs) { // little endian bytes
            for (int b = 0; b < 4; b++) {
                cs64.append(String.format(Locale.ROOT, "%02X", (word >>> (8 * b)) & 0xFF));
            }
        }
        return cs64 + "-" + sha;
    }

    private static long rotr(long x, int n) {
        return ((x >>> n) | (x << (32 - n))) & M;
    }

    private static long sigma0(long x) {
        return rotr(x, 7) ^ rotr(x, 18) ^ (x >>> 3);
    }

    private static long sigma1(long x) {
        return rotr(x, 17) ^ rotr(x, 19) ^ (x >>> 10);
    }

    private static long[] rounds(long[] state, long[] w, int first, long[] constants) {
        long a = state[0], b = state[1], c = state[2], d = state[3], e = state[4], f = state[5], g = state[6], h = state[7];
        for (int i = first; i < 64; i++) {
            long t1 = (h + (rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25)) + (g ^ (e & (f ^ g))) + constants[i] + w[i]) & M;
            long t2 = ((rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22)) + ((a & b) | (c & (a | b)))) & M;
            h = g;
            g = f;
            f = e;
            e = (d + t1) & M;
            d = c;
            c = b;
            b = a;
            a = (t1 + t2) & M;
        }
        return new long[] {a, b, c, d, e, f, g, h};
    }

    private static void expand(long[] w, int first) {
        for (int i = first; i < 64; i++) {
            w[i] = (sigma1(w[i - 2]) + w[i - 7] + sigma0(w[i - 15]) + w[i - 16]) & M;
        }
    }

    private static long be(byte[] data, int offset, int count) {
        long value = 0;
        for (int i = 0; i < count; i++) {
            value = (value << 8) | (data[offset + i] & 0xFF);
        }
        return value;
    }

    private static long[] init(byte[] data) {
        long[] w = new long[64];
        w[14] = be(data, 0, 3);
        w[15] = be(data, 3, 4);
        for (int i = 16; i < 30; i++) {
            long value = SHA256_SCHEDULE[i - 16];
            if (i - 2 >= 14) {
                value += i == 16 ? (sigma1(w[i - 2]) ^ SHA256_SIGMA1_ADJUSTMENT) : sigma1(w[i - 2]);
            }
            if (i - 7 >= 14) {
                value += w[i - 7];
            }
            if (i - 15 >= 14) {
                value += i == 29 ? (sigma0(w[i - 15]) ^ SHA256_SIGMA0_ADJUSTMENT) : sigma0(w[i - 15]);
            }
            w[i] = value & M;
        }
        w[30] = (sigma1(w[28]) + w[23] + sigma0(w[15]) + w[14] + SHA256_ADJUSTMENT - K[14]) & M;
        expand(w, 31);
        long[] blockConstants = K.clone();
        blockConstants[14] = SHA256_ADJUSTMENT;
        long[] working = rounds(SHA256_STATE, w, 14, blockConstants);
        long[] result = new long[8];
        for (int i = 0; i < 8; i++) {
            result[i] = (SHA256_INITIAL[i] + working[i]) & M;
        }
        return result;
    }

    private static long[] sha256(byte[] data) {
        long length = 57 + data.length;
        int pad = (int) (((55 - length) % 64 + 64) % 64);
        byte[] padded = new byte[data.length - 7 + 1 + pad + 8];
        System.arraycopy(data, 7, padded, 0, data.length - 7);
        padded[data.length - 7] = (byte) 0x80;
        long bits = length * 8;
        for (int i = 0; i < 8; i++) {
            padded[padded.length - 1 - i] = (byte) (bits >>> (8 * i));
        }
        long[] state = init(data);
        for (int offset = 0; offset < padded.length; offset += 64) {
            long[] w = new long[64];
            for (int i = 0; i < 16; i++) {
                w[i] = be(padded, offset + i * 4, 4);
            }
            expand(w, 16);
            long[] working = rounds(state, w, 0, K);
            for (int i = 0; i < 8; i++) {
                state[i] = (state[i] + working[i]) & M;
            }
        }
        return state;
    }

    private static long rol16(long value) {
        value &= M;
        return ((value << 16) | (value >>> 16)) & M;
    }

    private static long mul(long a, long b) {
        return (a * b) & M; // both < 2^32: the low 32 bits of the product are exact in 64 bits
    }

    private static long[] cs64(byte[] data, byte[] digest) {
        long keyA = (le(digest, 0) | 1);
        long keyB = (le(digest, 4) | 1);
        long[] factors = {mul(keyA, CS64_FACTOR), mul(keyB, CS64_FACTOR)};
        List<Long> terms = new ArrayList<>();
        List<Long> offsets = new ArrayList<>();
        for (int i = 0; i < CS64_COEFFICIENTS.length; i++) {
            terms.add(mul(CS64_COEFFICIENTS[i][0], factors[i % 2]));
            offsets.add(CS64_COEFFICIENTS[i][1]);
        }
        byte[] prefixed = new byte[data.length + 1];
        System.arraycopy(data, 0, prefixed, 1, data.length);
        int wordCount = (prefixed.length + 3) / 4;
        if (wordCount % 2 != 0) {
            wordCount++;
        }
        byte[] padded = new byte[wordCount * 4];
        System.arraycopy(prefixed, 0, padded, 0, prefixed.length);
        for (int i = 0; i < wordCount; i++) {
            long word = le(padded, i * 4);
            long term = mul(word, i % 2 == 0 ? keyA : keyB);
            long offset = mul(rol16(word), i % 2 == 0 ? 0xEF0569FBL : 0xC31713DBL);
            if (i == 0) {
                term = (term + mul(CS64_ADJUSTMENT0, factors[0])) & M;
                offset = (offset + CS64_ADJUSTMENT1) & M;
            }
            terms.add(term);
            offsets.add(offset);
        }
        long swapAcc = 0, swapLast = 0, state = 0, acc = 0;
        for (int i = 0; i < terms.size(); i += 2) {
            long x = terms.get(i);
            long y = terms.get(i + 1);
            long t = rol16((offsets.get(i) + x) & M);
            long q = mul(t, 0x76F50F34L);
            swapAcc = (swapAcc + ((mul(rol16(q), 0xC3EFEA97L) + q) & M));
            t = rol16((offsets.get(i + 1) + y) & M);
            q = mul(t, 0x1881CE3CL);
            swapLast = (mul(rol16(q), 0x35BD1EC9L) + q) & M;
            swapAcc = (swapAcc + swapLast) & M;

            state = (mul(state, keyA) + x) & M;
            state = mul(rol16(state), 0xCF98B111L);
            state = mul(rol16(state), 0x87085B9FL);
            state = mul(rol16(state), 0x12CEB96DL);
            state = mul(rol16(state), 0x257E1D83L);
            acc += state;
            t = (mul(state, keyB) + y) & M;
            t = mul(rol16(t), 0xA27416F5L);
            t = mul(rol16(t), 0xD38396FFL);
            state = mul(rol16(mul(rol16(t), 0x7C932B89L)), 0xBFA49F69L);
            acc = (acc + state) & M;
        }
        return new long[] {(swapLast ^ state) & M, (swapAcc ^ acc) & M};
    }

    private static long le(byte[] data, int offset) {
        return (data[offset] & 0xFFL) | ((data[offset + 1] & 0xFFL) << 8) | ((data[offset + 2] & 0xFFL) << 16)
                | ((data[offset + 3] & 0xFFL) << 24);
    }
}
