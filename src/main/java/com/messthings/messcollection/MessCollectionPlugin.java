package com.messthings.messcollection;

import java.nio.file.Path;
import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.jvm.tasks.Jar;

public final class MessCollectionPlugin implements Plugin<Project> {
    @Override
    public void apply(Project project) {
        var providers = project.getProviders();
        Path root = project.getRootDir().toPath();
        boolean offline = project.getGradle().getStartParameter().isOffline();
        String url = providers.gradleProperty("messCollection.baseUrl").getOrElse(ManifestStore.DEFAULT_URL);
        var release = providers.gradleProperty("messCollection.gtnhVersion")
                .orElse(providers.gradleProperty("elytra.manifest.version"));
        var extension = new MessCollectionExtension(root, url, offline, release.getOrNull());
        project.getExtensions().add("messCollection", extension);
        if (project.getExtensions().findByName("elytraModpackVersion") == null) {
            project.getExtensions().add("elytraModpackVersion", extension);
        }

        var update = project.getTasks().register("updateGtnhLock", UpdateGtnhLock.class, task -> {
            task.setGroup("GTNH");
            task.setDescription("Export a validated GTNH manifest to build/messcollection/<version>.properties");
            task.getRootDirectory().set(root.toFile());
            task.getBaseUrl().set(url);
            task.getOffline().set(offline);
        });

        project.afterEvaluate(p -> {
            String version = extension.getGtnhVersion();
            var target = providers.gradleProperty("messCollection.updateVersion");
            update.configure(task -> task.getRelease().set(target.getOrElse(version == null ? "" : version)));
            if (extension.getAttachManifestVersionToJar()) {
                if (version == null || version.isBlank()) throw new GradleException("Missing messCollection.gtnhVersion");
                p.getTasks().withType(Jar.class).matching(task -> task.getName().equals("jar")).configureEach(jar ->
                        jar.getArchiveVersion().set(p.getVersion() + "+" + version));
            }
        });
    }
}
