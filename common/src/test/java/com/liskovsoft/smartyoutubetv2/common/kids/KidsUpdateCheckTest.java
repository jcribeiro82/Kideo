package com.liskovsoft.smartyoutubetv2.common.kids;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class KidsUpdateCheckTest {
    @Test
    public void comparesKidsVersions() {
        assertTrue(KidsUpdateCheck.compare("32.83-kids.2", "32.83-kids.1") > 0);
        assertTrue(KidsUpdateCheck.compare("32.84-kids.1", "32.83-kids.9") > 0);
        assertTrue(KidsUpdateCheck.compare("32.83", "32.83-kids.1") < 0);
        assertEquals(0, KidsUpdateCheck.compare("v32.83-kids.1", "32.83-kids.1"));
        assertTrue(KidsUpdateCheck.compare("33.0-kids.1", "32.83-kids.1") > 0);
        assertTrue(KidsUpdateCheck.compare("1.0.1", "1.0.0") > 0); // Kideo versions
        assertTrue(KidsUpdateCheck.compare("1.10.0", "1.9.3") > 0);
        assertEquals(0, KidsUpdateCheck.compare("v1.0.0", "1.0.0"));
    }

    @Test
    public void parsesTheLatestRelease() {
        String json = "{\"tag_name\":\"v32.83-kids.2\",\"html_url\":\"https://github.com/" + KidsUpdateCheck.REPO
                + "/releases/tag/v32.83-kids.2\",\"draft\":false,\"prerelease\":false,\"assets\":[{},{}]}";
        String[] release = KidsUpdateCheck.parseRelease(json);
        assertEquals("32.83-kids.2", release[0]);
        assertEquals("2", release[2]);
        assertNull(KidsUpdateCheck.parseRelease(json.replace("\"prerelease\":false", "\"prerelease\":true")));
        assertNull(KidsUpdateCheck.parseRelease(json.replace("https://github.com/", "https://evil.example/")));
        assertNull(KidsUpdateCheck.parseRelease("{\"message\":\"Not Found\"}"));
    }
}
