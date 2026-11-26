package com.liskovsoft.smartyoutubetv2.common.kids.voice;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Reference values: edge_tts.drm.generate_sec_ms_gec_v2(ts) from edge-tts 7.3.1
 */
public class EdgeTtsTokenTest {
    @Test
    public void matchesEdgeTts() {
        assertEquals("2CD23A2CA0B2595A-F3C846C370E05F9CC83ACC5F995C5F5D87A4D0F14CE8936A0F902E64099E38A2",
                EdgeTtsToken.generate(1700000000L));
        assertEquals("24EE474FA0DB8F77-AE01272FFDE8428131DE3D7B0070B3BB9C0A694B7ABDDEA9674EA3B4F5B2838F",
                EdgeTtsToken.generate(1764150000L));
        assertEquals("99E54519B490BE5C-E162DB0977FBDCB9B86DD8148BF1BCDC3C0303176CE39852A42B415935C20654",
                EdgeTtsToken.generate(1800000123L));
    }
}
