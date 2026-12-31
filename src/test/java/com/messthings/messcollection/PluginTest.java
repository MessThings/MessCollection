package com.messthings.messcollection;

import static org.junit.Assert.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.gradle.testkit.runner.GradleRunner;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class PluginTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private GradleRunner runner(String... args) {
        return GradleRunner.create().withPluginClasspath().withProjectDir(temp.getRoot()).withArguments(args);
    }

    private void file(String path, String content) throws IOException {
        Path dest = temp.getRoot().toPath().resolve(path);
        Files.createDirectories(dest.getParent());
        Files.writeString(dest, content);
    }

    @Test public void catalogGroovyMigrationAndJarSuffix() throws IOException {
        file("build/messcollection/2.9.0.properties", "gt5-unofficial=5.09.54.265\n");
        file("settings.gradle", """
                plugins { id 'com.messthings.messcollection.settings' }
                rootProject.name = 'example'
                messCollection.catalog('pack', '2.9.0', [gregtech:'GT5-Unofficial'])
                """);
        file("build.gradle", """
                plugins {
                    id 'com.messthings.messcollection'
                    id 'java'
                }
                version = '1.2'
                configurations { probe { canBeResolved = false } }
                apply from: 'dependencies.gradle'
                def dependency = configurations.probe.dependencies.iterator().next()
                assert dependency.version == '5.09.54.265'
                assert dependency.artifacts.iterator().next().classifier == 'dev'
                assert pack.versions.gregtech.get() == '5.09.54.265'
                assert pack.gregtech.get().module.name == 'GT5-Unofficial'
                assert messCollection['GT5-Unofficial'] == '5.09.54.265'
                assert messCollection.gtnhDev('GT5-Unofficial') == 'com.github.GTNewHorizons:GT5-Unofficial:5.09.54.265:dev'
                assert messCollection.coordinate('gt5-unofficial', 'Alias', null) == 'com.github.GTNewHorizons:Alias:5.09.54.265'
                """);
        file("dependencies.gradle", """
                dependencies {
                    elytraModpackVersion {
                        gtnhVersion = '2.9.0'
                        manifestNoCache = false
                        attachManifestVersionToJar = true
                    }
                    probe(gtnhDev('GT5-Unofficial'))
                }
                String gtnhDev(String name) { return elytraModpackVersion.gtnh(name, 'dev') }
                """);
        var runner = runner("--offline", "--configuration-cache", "jar");
        runner.build();
        assertTrue(Files.exists(temp.getRoot().toPath().resolve("build/libs/example-1.2+2.9.0.jar")));
        assertTrue(runner.build().getOutput().contains("Reusing configuration cache"));
        file("build/messcollection/2.9.0.properties", "gt5-unofficial=changed\n");
        assertTrue(runner.buildAndFail().getOutput().contains("changed"));
    }

    @Test public void updateDifferentVersionFromOfflineCache() throws IOException {
        file("settings.gradle", "rootProject.name = 'lock-test'");
        file("build.gradle", """
                plugins { id 'base'; id 'com.messthings.messcollection' }
                messCollection { gtnhVersion = '2.8.4' }
                """);
        file("build/messcollection/2.9.0.json", """
                {"version":"2.9.0","schema_version":2,"mods":{"abc":{"version_tag":"42"}}}
                """);
        runner("--offline", "--configuration-cache", "-PmessCollection.updateVersion=2.9.0", "updateGtnhLock").build();
        assertEquals("abc=42\n", Files.readString(temp.getRoot().toPath().resolve("build/messcollection/2.9.0.properties")));
        Path root = temp.getRoot().toPath();
        assertFalse(Files.exists(root.resolve("gradle/gtnh")));
        assertFalse(Files.exists(root.resolve(".gradle/messcollection")));
        runner("--offline", "clean").build();
        assertFalse(Files.exists(root.resolve("build/messcollection")));
    }
}
