package com.liskovsoft.smartyoutubetv2.common.kids.packs;

import org.junit.Test;

import java.io.File;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Parts of a names library (build_pack.py splits it to stay within the import limits) are recognised by their id
 */
public class NamesPackTest {
    private static PackManager.Pack pack(String id) {
        PackManifest m = PackManifest.parse("{\"format\":1,\"type\":\"country\",\"id\":\"" + id + "\",\"version\":1,\"name\":\"n\","
                + "\"author\":\"a\",\"licence\":\"CC-BY-4.0\",\"locale\":\"pt-PT\",\"displayName\":\"d\"}");
        return new PackManager.Pack(m, new File("."));
    }

    @Test
    public void namesParts() {
        assertTrue(PackManager.isNamesPack(pack("io.github.jcribeiro82.kideo.country.pt-pt.names")));
        assertTrue(PackManager.isNamesPack(pack("io.github.jcribeiro82.kideo.country.pt-pt.names-3")));
        assertFalse(PackManager.isNamesPack(pack("io.github.jcribeiro82.kideo.country.pt-pt")));
        assertFalse(PackManager.isNamesPack(pack("org.example.country.names-of-places")));
    }
}
