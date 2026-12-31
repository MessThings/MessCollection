package com.messthings.messcollection;

import static org.junit.Assert.*;
import org.gradle.api.GradleException;
import org.junit.Test;

public class VersionsTest {
    @Test public void oldManifestAndPropertiesRoundTrip() {
        var versions = Versions.parse("""
                {"version":"2.9.0","github_mods":{"GT5-Unofficial":{"version":"5.09.54.265"}},
                 "external_mods":{"BiblioCraft: Woods":{"version":"1.0 Edition"}}}
                """, "2.9.0");
        assertEquals("5.09.54.265", versions.require("GT5-Unofficial", "2.9.0"));
        assertEquals("bibliocraft\\:\\ woods=1.0 Edition\ngt5-unofficial=5.09.54.265\n", versions.lockText());
        assertEquals(versions.all(), Versions.fromLock(versions.lockText()).all());
    }

    @Test public void rejectsBrokenTables() {
        for (String invalid : new String[]{"", "test=", "TEST=x\ntest=y", "x=\\u0000", "y=null"}) {
            assertThrows(GradleException.class, () -> Versions.fromLock(invalid));
        }
    }

    @Test public void reportsMissingMod() {
        var versions = Versions.fromLock("abc=1");
        var error = assertThrows(GradleException.class, () -> versions.require("Example", "2.9.0"));
        assertTrue(error.getMessage().contains("Example"));
        assertTrue(error.getMessage().contains("2.9.0"));
    }

    @Test public void rejectsMetadataOnlyAndInvalidManifests() {
        for (String json : new String[]{
                "<html>error</html>", "null", "{\"version\":\"2.9.0\"}",
                "{\"schema_version\":3,\"version\":\"2.9.0\",\"mods\":{}}",
                "{\"schema_version\":2,\"version\":\"2.9.0\",\"mods\":{}}",
                "{\"schema_version\":2,\"version\":\"2.9.0\",\"mods\":{\"a\":{\"version\":\"1\"}}}",
                "{\"version\":\"2.8.4\",\"github_mods\":{\"a\":{\"version\":\"1\"}}}"}) {
            assertThrows(json, GradleException.class, () -> Versions.parse(json, "2.9.0"));
        }
    }

    @Test public void rejectsRelativePaths() {
        assertThrows(GradleException.class,
                () -> new ManifestStore(java.nio.file.Path.of("."), "../bad", "https://example.invalid", true));
    }
}
