package com.messthings.messcollection;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import java.io.IOException;
import java.io.StringReader;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import org.gradle.api.GradleException;

/** Normalized lookup keys only. Maven artifact names retain the caller's spelling. */
final class Versions {
    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    static final String GROUP = "com.github.GTNewHorizons";
    private final Map<String, String> entries = new TreeMap<>();

    static Versions parse(String text, String release) {
        try {
            JsonObject root = JSON.fromJson(text, JsonObject.class);
            if (root == null) throw new GradleException("Empty GTNH manifest");
            String actual = string(root.get("version"), "version");
            if (!actual.equals(release) && !rolling(release)) {
                throw new GradleException("Expected GTNH " + release + ", received " + actual);
            }
            Versions result = new Versions();
            JsonElement schema = root.get("schema_version");
            if (schema != null && !schema.isJsonPrimitive()) {
                throw new GradleException("Invalid GTNH schema_version");
            }
            String format = schema == null ? "1" : schema.getAsString();
            switch (format) {
                case "2" -> result.addGroup(root, "mods", "version_tag");
                case "1" -> {
                    if (root.has("github_mods")) result.addGroup(root, "github_mods", "version");
                    if (root.has("external_mods")) result.addGroup(root, "external_mods", "version");
                }
                default -> throw new GradleException("Unsupported GTNH manifest schema_version " + format);
            }
            return result.checked();
        } catch (JsonParseException | IllegalStateException | UnsupportedOperationException ex) {
            throw new GradleException("Invalid GTNH manifest JSON for " + release, ex);
        }
    }

    static boolean rolling(String name) {
        return name.equals("daily") || name.equals("nightly") || name.equals("experimental");
    }

    private void addGroup(JsonObject root, String group, String field) {
        JsonElement mods = root.get(group);
        if (mods == null || !mods.isJsonObject()) throw new GradleException("Missing manifest object " + group);
        for (var mod : mods.getAsJsonObject().entrySet()) {
            if (!mod.getValue().isJsonObject()) throw new GradleException("Invalid entry " + mod.getKey());
            put(mod.getKey(), string(mod.getValue().getAsJsonObject().get(field), mod.getKey() + "." + field));
        }
    }

    private static String string(JsonElement element, String path) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()
                || element.getAsString().isBlank()) {
            throw new GradleException("Missing or invalid GTNH field " + path);
        }
        return element.getAsString();
    }

    private void put(String name, String tag) {
        String key = name.trim().toLowerCase(Locale.ROOT);
        String version = tag.trim();
        if (key.isEmpty() || version.isEmpty() || key.chars().anyMatch(Character::isISOControl)
                || version.chars().anyMatch(Character::isISOControl) || version.contains(":")
                || version.equalsIgnoreCase("null")) {
            throw new GradleException("Invalid GTNH entry for '" + name + "'");
        }
        if (entries.putIfAbsent(key, version) != null) {
            throw new GradleException("Duplicate GTNH mod ID: " + name);
        }
    }

    private Versions checked() {
        if (entries.isEmpty()) throw new GradleException("GTNH manifest contains no mods");
        return this;
    }

    static Versions fromLock(String text) {
        Versions result = new Versions();
        Properties properties = new Properties() {
            @Override public synchronized Object put(Object key, Object value) {
                result.put((String) key, (String) value);
                return null;
            }
        };
        try {
            properties.load(new StringReader(text));
        } catch (IOException | IllegalArgumentException ex) {
            throw new GradleException("Malformed GTNH version table", ex);
        }
        return result.checked();
    }

    // Properties.store adds a timestamp. Keep lock files sorted and identical across machines.
    String lockText() {
        StringBuilder out = new StringBuilder();
        entries.forEach((key, version) -> {
            for (char c : key.toCharArray()) {
                if ("\\ :=#!".indexOf(c) >= 0) out.append('\\');
                out.append(c);
            }
            out.append('=').append(version.replace("\\", "\\\\")).append('\n');
        });
        return out.toString();
    }

    Map<String, String> all() {
        return Collections.unmodifiableMap(entries);
    }

    String require(String id, String release) {
        String version = entries.get(id.toLowerCase(Locale.ROOT));
        if (version == null) {
            throw new GradleException("No version for '" + id + "' in GTNH " + release
                    + ". Check the manifest ID or update the version table with updateGtnhLock.");
        }
        return version;
    }
}
