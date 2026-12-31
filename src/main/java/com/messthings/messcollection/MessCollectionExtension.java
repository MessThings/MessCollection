package com.messthings.messcollection;

import java.nio.file.Path;
import java.util.Map;
import org.gradle.api.GradleException;

public final class MessCollectionExtension {
    private final Path root;
    private final String baseUrl;
    private final boolean offline;
    private String gtnhVersion;
    private boolean manifestNoCache;
    private boolean attachManifestVersionToJar;
    private Versions versions;

    MessCollectionExtension(Path root, String baseUrl, boolean offline, String version) {
        this.root = root;
        this.baseUrl = baseUrl;
        this.offline = offline;
        this.gtnhVersion = version;
    }

    public String getGtnhVersion() { return gtnhVersion; }
    public void setGtnhVersion(String value) {
        checkMutable();
        gtnhVersion = value;
    }

    public boolean getManifestNoCache() { return manifestNoCache; }
    public void setManifestNoCache(boolean value) {
        checkMutable();
        manifestNoCache = value;
    }

    public boolean getAttachManifestVersionToJar() { return attachManifestVersionToJar; }
    public void setAttachManifestVersionToJar(boolean value) { attachManifestVersionToJar = value; }

    private void checkMutable() {
        if (versions != null) throw new GradleException("Configure MessCollection before looking up GTNH versions");
    }

    private Versions versions() {
        if (versions == null) {
            versions = new ManifestStore(root, gtnhVersion, baseUrl, offline).resolve(manifestNoCache);
        }
        return versions;
    }

    public String get(String id) { return versions().require(id, gtnhVersion); }
    public String getAt(String id) { return get(id); }
    public Map<String, String> getModVersions() { return versions().all(); }

    public String gtnh(String name) { return gtnh(name, null); }
    public String gtnh(String name, String classifier) {
        return coordinate(name, name, classifier);
    }
    public String gtnhDev(String name) { return gtnh(name, "dev"); }
    public String gtnhdev(String name) { return gtnhDev(name); }

    public String coordinate(String id, String artifact, String classifier) {
        return Versions.GROUP + ":" + artifact + ":" + get(id)
                + (classifier == null || classifier.isBlank() ? "" : ":" + classifier);
    }
}
