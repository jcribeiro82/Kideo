package com.liskovsoft.smartyoutubetv2.common.prefs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.liskovsoft.smartyoutubetv2.common.prefs.AllowedChannelData.Entry;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/**
 * SmartTubeKids: allow-list parsing and channel name matching, checked against real data
 * (Canal Panda Portugal RSS feed, VEVO/Topic owner names seen in player responses).
 */
public class AllowedChannelDataTest {
    @Test
    public void testNameNormalization() {
        // RSS author vs seed name
        assertEquals(AllowedChannelData.normalize("Canal Panda Portugal"), AllowedChannelData.normalize("Canal Panda Portugal "));
        // VEVO / Topic owners of the music videos
        String panda = AllowedChannelData.normalize("Panda e os Caricas");
        assertEquals(panda, AllowedChannelData.normalize("PandaEOsCaricasVEVO"));
        assertEquals(panda, AllowedChannelData.normalize("Panda e Os Caricas - Topic"));
        String sonia = AllowedChannelData.normalize("Sónia Araújo (VEVO)");
        assertEquals(sonia, AllowedChannelData.normalize("SoniaAraujoVEVO"));
        assertEquals(sonia, AllowedChannelData.normalize("Sónia Araújo - Topic"));
        assertEquals(AllowedChannelData.normalize("Xana Toc Toc"), AllowedChannelData.normalize("XanaTocTocVEVO"));
        assertEquals(AllowedChannelData.normalize("RTP zigzag"), AllowedChannelData.normalize("RTP Zig Zag"));
        // Different channels stay different
        assertNotEquals(panda, AllowedChannelData.normalize("Canal Panda Portugal"));
        // Short names aren't stripped to nothing
        assertEquals("vevo", AllowedChannelData.normalize("VEVO"));
    }

    @Test
    public void testParseFormats() {
        List<Entry> entries = AllowedChannelData.parseText(
                "# comment UC8FVkqHpH3z7aDMgfE78sNw\n" +
                "UC8FVkqHpH3z7aDMgfE78sNw | Canal Panda Portugal | notes\n" +
                "UCrRCYfAdzBO3ViaOseB9dJw,UCvw-R-r3p6Hc-yj1qyoPslQ | Panda e os Caricas | music\n" +
                "- UCC6wGz6GgAPuEs8vO_dRwVA | Cartoon Network Portugal | 7+\n" +
                "https://www.youtube.com/channel/UCdFnXETzOn-BQT_ZtQE1nTw\n" +
                "UCF8C_W8v0_n6VdCLjmHsOSA # Xana Toc Toc\n" +
                "@handle_not_supported\n");

        assertEquals(5, entries.size());
        assertEquals("UC8FVkqHpH3z7aDMgfE78sNw", entries.get(0).channelId);
        assertEquals("Canal Panda Portugal", entries.get(0).channelName);
        assertTrue(entries.get(0).enabled);
        assertEquals("UCrRCYfAdzBO3ViaOseB9dJw", entries.get(1).channelId);
        assertEquals(1, entries.get(1).aliases.size());
        assertEquals("UCvw-R-r3p6Hc-yj1qyoPslQ", entries.get(1).aliases.get(0));
        assertFalse(entries.get(2).enabled);
        assertEquals("UCdFnXETzOn-BQT_ZtQE1nTw", entries.get(3).channelId);
        assertEquals("Xana Toc Toc", entries.get(4).channelName);
    }

    @Test
    public void testSeedFile() throws Exception {
        File seed = new File("../allowlist/pt-PT.txt");
        if (!seed.exists()) {
            return; // run from another working dir
        }

        List<Entry> entries = AllowedChannelData.parseText(new String(Files.readAllBytes(seed.toPath()), StandardCharsets.UTF_8));

        int enabled = 0;
        int disabled = 0;
        for (Entry entry : entries) {
            if (entry.enabled) {
                enabled++;
            } else {
                disabled++;
            }
            assertTrue(entry.channelId.startsWith("UC") && entry.channelId.length() == 24);
        }

        assertTrue(enabled >= 15);
        assertTrue(disabled >= 2);

        // Sections from the '# Header' lines
        java.util.Set<String> sections = new java.util.LinkedHashSet<>();
        for (Entry entry : entries) {
            if (entry.enabled && entry.section != null) {
                sections.add(entry.section);
            }
        }
        System.out.println("Sections: " + sections);
        assertTrue(sections.contains("Os preferidos"));
        assertTrue(sections.contains("Sem diálogos"));

        // Section per channel (as in allowlist/pt-PT.txt)
        assertEquals("Sem diálogos", sectionOf(entries, "UCS7H8U-n5mINVJjJsaRtGHg")); // Ovelha Choné
        assertEquals("Sem diálogos", sectionOf(entries, "UCM88mtSE0zRTn5ae4EbYcuw")); // Pingu
        assertEquals("Os preferidos", sectionOf(entries, "UC-iwuPfB8boTPZb_oaYsO9A")); // Bolinha de Música
        assertEquals("Os preferidos", sectionOf(entries, "UC8ieEH3F6TR2DrJXa00_V_A")); // Simão Super Coelho
        assertEquals("Os preferidos", sectionOf(entries, "UCDRuuoE6g0MYYxI0WqCACpA")); // Disney Music PT
        assertEquals("Os preferidos", sectionOf(entries, "UCrRCYfAdzBO3ViaOseB9dJw")); // Panda e os Caricas (with alias)
    }

    private static String sectionOf(List<Entry> entries, String channelId) {
        for (Entry entry : entries) {
            if (entry.channelId.equals(channelId)) {
                return entry.section;
            }
        }
        return null;
    }

    @Test
    public void testSections() {
        List<Entry> entries = AllowedChannelData.parseText(
                "# Title\n# Format line\n\n" +
                "# Canções e cantigas\n" +
                "UC8FVkqHpH3z7aDMgfE78sNw | A | notes\n" +
                "# a comment\n# second line\n" +
                "- UCC6wGz6GgAPuEs8vO_dRwVA | B | 7+\n\n" +
                "# ===== Added =====\n\n" +
                "# Sem diálogos (servem em qualquer língua), canais oficiais\n" +
                "UCdFnXETzOn-BQT_ZtQE1nTw | C | sem diálogos\n");

        assertEquals("Canções e cantigas", entries.get(0).section);
        assertEquals("Canções e cantigas", entries.get(1).section); // multi-line comment isn't a header
        assertEquals("Sem diálogos", entries.get(2).section);
        assertTrue(entries.get(2).wordless);
    }
}
