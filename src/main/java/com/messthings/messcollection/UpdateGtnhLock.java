package com.messthings.messcollection;

import org.gradle.api.DefaultTask;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.DisableCachingByDefault;

@DisableCachingByDefault(because = "Explicit synchronization with the upstream release manifest")
public abstract class UpdateGtnhLock extends DefaultTask {
    @Internal public abstract DirectoryProperty getRootDirectory();
    @Input public abstract Property<String> getRelease();
    @Input public abstract Property<String> getBaseUrl();
    @Input public abstract Property<Boolean> getOffline();

    @TaskAction
    public void update() {
        var store = new ManifestStore(getRootDirectory().get().getAsFile().toPath(),
                getRelease().get(), getBaseUrl().get(), getOffline().get());
        getLogger().lifecycle("Wrote GTNH version table: {}", store.updateLock());
    }
}
