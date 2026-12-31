package com.messthings.messcollection;

import java.util.Map;
import org.gradle.api.Plugin;
import org.gradle.api.initialization.Settings;

public final class CatalogPlugin implements Plugin<Settings> {
    @Override
    public void apply(Settings settings) {
        settings.getExtensions().add("messCollection", new Catalogs(settings));
    }

    public static final class Catalogs {
        private final Settings settings;
        Catalogs(Settings settings) { this.settings = settings; }

        // Explicit aliases keep case-sensitive artifact IDs intact even with schema 2 manifests.
        public void catalog(String name, String release, Map<String, String> artifacts) {
            String url = settings.getProviders().gradleProperty("messCollection.baseUrl")
                    .getOrElse(ManifestStore.DEFAULT_URL);
            var versions = new ManifestStore(settings.getRootDir().toPath(), release, url,
                    settings.getGradle().getStartParameter().isOffline()).resolve(false);
            settings.getDependencyResolutionManagement().getVersionCatalogs().create(name, catalog ->
                    artifacts.forEach((alias, artifact) -> {
                        catalog.version(alias, versions.require(artifact, release));
                        catalog.library(alias, Versions.GROUP, artifact).versionRef(alias);
                    }));
        }
    }
}
