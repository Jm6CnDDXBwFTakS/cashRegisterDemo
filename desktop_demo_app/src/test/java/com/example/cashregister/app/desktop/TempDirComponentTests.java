package com.example.cashregister.app.desktop;

import com.example.cashregister.core.shared.io.FilesWrapper;
import org.apache.commons.io.FileUtils;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.hamcrest.core.Is.is;

/**
 * Tests of {@link TempDirComponent}, on a component of the test's own, not the shared Spring bean, whose directory
 * other tests write into; no Spring context is needed.
 * <p>
 * Why this test exists, besides checking the deletion: otherwise {@code deleteDirectories} runs only when a context
 * holding the bean closes, e.g. the main context that {@code DesktopApplicationTests} closes, or the test contexts
 * that Spring's shutdown hook closes at the end of the test JVM. This test checks the deletion directly, on directories
 * it creates, without depending on another test or on the order of shutdown.
 */
public class TempDirComponentTests {
    /**
     * The directories the test creates; deleted after each test in case an assertion failed first.
     */
    private Path tempDir;
    /**
     * See {@link #tempDir}.
     */
    private Path otherDir;

    /**
     * Deletes the test's directories, if they are still there.
     */
    @AfterEach
    public void after() {
        if (this.tempDir != null) {
            FileUtils.deleteQuietly(this.tempDir.toFile());
        }
        if (this.otherDir != null) {
            FileUtils.deleteQuietly(this.otherDir.toFile());
        }
    }

    /**
     * {@code deleteDirectories} deletes the component's temp directory, with a file in it, and a directory handed to
     * {@code deleteAtShutdown}, e.g. that of the sample input files; until then both are kept.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void deleteDirectories_deletesTempDirAndDirectoriesToDelete_test() throws IOException {
        /* a mock, since FilesWrapper's constructor is not public; it hands out a real, new directory */
        this.tempDir = Files.createTempDirectory(FilesWrapper.TEMP_PREFIX);
        final FilesWrapper filesWrapper = Mockito.mock(FilesWrapper.class);
        Mockito.doReturn(this.tempDir)
                .when(filesWrapper)
                .createTempDir()
                ;
        final TempDirComponent tempDirComponent = new TempDirComponent(filesWrapper);
        MatcherAssert.assertThat(tempDirComponent.getTempDir(), is(this.tempDir));
        Files.writeString(this.tempDir.resolve("output.txt"), "output", StandardCharsets.UTF_8);
        this.otherDir = Files.createTempDirectory(FilesWrapper.TEMP_PREFIX);
        Files.writeString(this.otherDir.resolve("good_input.txt"), "1.00,2.00", StandardCharsets.UTF_8);

        tempDirComponent.deleteAtShutdown(this.otherDir);
        MatcherAssert.assertThat(Files.isDirectory(this.tempDir), is(true));
        MatcherAssert.assertThat(Files.isDirectory(this.otherDir), is(true));

        tempDirComponent.deleteDirectories();
        MatcherAssert.assertThat(Files.exists(this.tempDir), is(false));
        MatcherAssert.assertThat(Files.exists(this.otherDir), is(false));
    }
}
