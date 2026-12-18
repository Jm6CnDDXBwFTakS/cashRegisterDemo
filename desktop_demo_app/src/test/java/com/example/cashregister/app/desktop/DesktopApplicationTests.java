package com.example.cashregister.app.desktop;

import com.example.cashregister.core.shared.io.FilesWrapper;
import com.example.cashregister.core.shared.io.NativeEncoding;
import com.example.cashregister.core.shared.test.MainContextCapture;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.awt.Frame;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Smoke test of {@link DesktopApplication#main(String[])}.
 * <p>
 * {@code main} does not return the context it starts, so the test runs it through {@link MainContextCapture}, which
 * keeps the context once it has started; the test then closes it, and disposes of the output frame the run opened.
 * Without that, both would stay until the test JVM ended, e.g. a maximized window over the screen.
 * <p>
 * The test first checks the encoding itself with {@link NativeEncoding#requireUtf8()}, which throws, so on a machine
 * whose encoding is not UTF-8 (e.g. under {@code LANG=C}) it fails with the reason; {@code main} would otherwise call
 * the real {@code System.exit(1)}, which ends the test JVM.
 */
public class DesktopApplicationTests {
    /**
     * Keeps the context {@code main} starts, and closes it after the test.
     */
    private final MainContextCapture mainContextCapture = new MainContextCapture();
    /**
     * The frames that were open before the test, so that only the ones the test opened are disposed of; recorded
     * when the class is created, before each test.
     */
    private final OpenedFrames openedFrames = OpenedFrames.recordExisting();
    /**
     * The temp directory with the input file; deleted after the test.
     */
    private Path newTempDirectory;

    /**
     * Closes the context {@code main} started, if any, disposes of the frames the test opened, on the Swing event
     * dispatch thread, and deletes the temp directory.
     *
     * @throws InterruptedException When interrupted while waiting for the event dispatch thread.
     * @throws InvocationTargetException When disposing of a frame fails.
     */
    @AfterEach
    public void after() throws InterruptedException, InvocationTargetException {
        this.mainContextCapture.close();
        this.openedFrames.disposeNewFrames();
        if (this.newTempDirectory != null) {
            FileUtils.deleteQuietly(this.newTempDirectory.toFile());
        }
    }

    /**
     * Runs the application's main method on a copy of {@code good_input.txt} in a temp directory, passed as {@code
     * --inputFile}: the whole application starts, processes the file and shows the output without an exception, and
     * its context is running afterwards. It is a smoke test only; the processing itself is checked by the other tests.
     * The timeout turns a hang into a failure.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void main_withInputFile_test() throws IOException {
        NativeEncoding.requireUtf8();
        this.newTempDirectory = Files.createTempDirectory(FilesWrapper.TEMP_PREFIX);

        final PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        final Resource resource = resolver.getResource("/com/example/cashregister/app/desktop/input/good_input.txt");
        final Path inputFile = this.newTempDirectory.resolve(resource.getFilename());
        try (final InputStream inputStream = resource.getInputStream();
             final OutputStream outputStream = Files.newOutputStream(inputFile)) {
            IOUtils.copy(inputStream, outputStream);
        }
        final String springBootCommandLineArgument = String.format(
                "--inputFile=%s",
                inputFile.toAbsolutePath().toString());

        assertTimeoutPreemptively(Duration.ofSeconds(60), () -> {
            this.mainContextCapture.runMain(() -> {
                DesktopApplication.main(springBootCommandLineArgument);
            });
        });

        final Optional<ConfigurableApplicationContext> startedContext = this.mainContextCapture.findStartedContext();
        MatcherAssert.assertThat(startedContext.isPresent(), equalTo(true));
        final ConfigurableApplicationContext context = startedContext.get();
        MatcherAssert.assertThat(context.isActive(), equalTo(true));
        final List<Frame> newFrames = this.openedFrames.newFrames();
        MatcherAssert.assertThat(newFrames.isEmpty(), equalTo(false));
    }
}
