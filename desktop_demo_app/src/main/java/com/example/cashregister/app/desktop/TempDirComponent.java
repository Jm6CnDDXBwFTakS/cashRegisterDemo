package com.example.cashregister.app.desktop;

import com.example.cashregister.core.shared.io.FilesWrapper;
import jakarta.annotation.PreDestroy;
import lombok.AccessLevel;
import lombok.Getter;
import org.apache.commons.io.FileUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Spring component which creates and holds on to a reference to a temp directory, and deletes it, and any directory
 * handed to {@link #deleteAtShutdown(Path)}, when the application shuts down.
 * <p>
 * Why at shutdown, not when a run ends: the output frame shows the paths of these files, and the user may open them
 * while the frame is up, so they must last until the application is closed (closing the frame exits the JVM, and
 * Spring's shutdown hook then closes the context, which calls {@link #deleteDirectories()}).
 */
@Component(TempDirComponent.QUALIFIER)
@Getter(AccessLevel.PACKAGE)
class TempDirComponent {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.app.desktop.TempDirComponent";

    /**
     * The temp directory.
     *
     * @return The temp directory (Lombok copies this tag to the generated getter).
     */
    private final Path tempDir;

    /**
     * Other directories to delete at shutdown, e.g. the one the sample input files are copied to; see
     * {@link #deleteAtShutdown(Path)}. A concurrent queue, since a run may add to it while the shutdown hook reads it.
     */
    @Getter(AccessLevel.NONE)
    private final Queue<Path> directoriesToDelete = new ConcurrentLinkedQueue<>();

    /**
     * Autowired constructor. Package-private so a test can create one of its own and call
     * {@link #deleteDirectories()} on it, without deleting the directory of the shared bean.
     *
     * @param filesWrapper See {@link FilesWrapper}; used to create {@link #tempDir}.
     */
    @Autowired
    TempDirComponent(final FilesWrapper filesWrapper) {
        this.tempDir = filesWrapper.createTempDir();
    }

    /**
     * Has a directory deleted, with its contents, when the application shuts down, together with {@link #tempDir};
     * e.g. the directory of the sample input files, one of which the output frame shows.
     *
     * @param directory The directory to delete at shutdown.
     *
     * @throws NullPointerException When {@code directory} is {@code null}; a programming error.
     */
    void deleteAtShutdown(final Path directory) {
        this.directoriesToDelete.add(directory);
    }

    /**
     * Deletes the temp directory, and the directories handed to {@link #deleteAtShutdown(Path)}, when the application
     * is shutting down. Quietly: a file that cannot be deleted, e.g. one open in another program on Windows, is left,
     * rather than failing the shutdown.
     */
    @PreDestroy
    void deleteDirectories() {
        FileUtils.deleteQuietly(this.tempDir.toFile());
        this.directoriesToDelete.forEach((final Path directory) -> {
            FileUtils.deleteQuietly(directory.toFile());
        });
    }
}
