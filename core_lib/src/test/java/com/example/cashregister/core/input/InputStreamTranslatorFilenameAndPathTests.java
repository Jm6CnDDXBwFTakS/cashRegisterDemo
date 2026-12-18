package com.example.cashregister.core.input;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.IsNot.not;
import static org.hamcrest.core.StringContains.containsString;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link InputStreamTranslatorFilename} and {@link InputStreamTranslatorPath}: each opens the same temporary
 * file and yields its content, and rejects bad input.
 * <p>
 * Each exception test also checks whether the exception is an {@link InvalidInputExceptionBase}, because that base
 * class, not the concrete class, is what says whose fault the failure is; the check fails if someone moves an
 * exception to the other base class. Example: a {@code null} argument is the calling code's mistake, so not invalid
 * input; a missing file or a directory is the user's choice, so invalid input.
 * <p>
 * Uses {@link com.example.cashregister.core.TestConfig}. The temporary file is created once for the class and deleted at
 * the end.
 */
@SpringBootTest(classes = TestConfig.class)
public class InputStreamTranslatorFilenameAndPathTests {
    private static final String FILE_CONTENT_UUID = UUID.randomUUID().toString();
    private static Path PATH;
    @Autowired
    private InputStreamTranslatorPath inputStreamTranslatorPath;
    @Autowired
    private InputStreamTranslatorFilename inputStreamTranslatorFilename;

    /**
     * Creates the temporary file all the read tests share, with a random UUID as its content so a read of any other
     * file cannot match by chance.
     *
     * @throws IOException Not expected; the tests fail to run if it is thrown.
     */
    @BeforeAll
    public static void beforeClass() throws IOException {
        PATH = Files.createTempFile("prefix", "suffix");
        Files.writeString(PATH, FILE_CONTENT_UUID, StandardCharsets.UTF_8);
    }

    /**
     * Deletes the shared temporary file.
     *
     * @throws IOException Not expected; the tests fail to clean up if it is thrown.
     */
    @AfterAll
    public static void afterClass() throws IOException {
        Files.deleteIfExists(PATH);
    }

    /**
     * A blank filename, i.e. empty or only whitespace such as a space or a tab, is rejected with a
     * {@code TranslateImplFilenameIsBlankException} (invalid input) before any file is looked up.
     *
     * @param filename The blank filename.
     */
    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = {" ", "\t"})
    public void translate_blankFilename_TranslateImplFilenameIsBlankException_test(final String filename) {
        final InputStreamTranslatorFilename.TranslateImplFilenameIsBlankException exception = assertThrows(
                InputStreamTranslatorFilename.TranslateImplFilenameIsBlankException.class, () -> {
                    this.inputStreamTranslatorFilename.translate(filename);
                });
        MatcherAssert.assertThat(exception, instanceOf(InvalidInputExceptionBase.class));
    }

    /**
     * A {@code null} filename is a programming error, rejected with a {@code TranslateImplFilenameNullException},
     * which is not invalid input.
     */
    @Test
    public void translate_nullFilename_TranslateImplFilenameNullException_test() {
        final InputStreamTranslatorFilename.TranslateImplFilenameNullException exception = assertThrows(
                InputStreamTranslatorFilename.TranslateImplFilenameNullException.class, () -> {
                    this.inputStreamTranslatorFilename.translate(null);
                });
        MatcherAssert.assertThat(exception, not(instanceOf(InvalidInputExceptionBase.class)));
    }

    /**
     * A {@link Path} to the temporary file yields a stream of its content.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void translatePath_test() throws IOException {
        final InputStream inputStream = this.inputStreamTranslatorPath.translate(PATH);
        final String uuid = readAndClose(inputStream);
        MatcherAssert.assertThat(uuid, equalTo(FILE_CONTENT_UUID));
    }

    /**
     * The absolute filename of the temporary file yields a stream of its content.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void translateFilename_test() throws IOException {
        final InputStream inputStream = this.inputStreamTranslatorFilename.translate(PATH.toAbsolutePath().toString());
        final String uuid = readAndClose(inputStream);
        MatcherAssert.assertThat(uuid, equalTo(FILE_CONTENT_UUID));
    }

    /**
     * Reads a translated stream to the end as UTF-8, then closes it, so no test leaves the shared file open.
     *
     * @param inputStream The stream.
     *
     * @return Its content.
     *
     * @throws IOException When reading or closing fails.
     */
    private static String readAndClose(final InputStream inputStream) throws IOException {
        try (inputStream) {
            final byte[] content = inputStream.readAllBytes();
            return new String(content, StandardCharsets.UTF_8);
        }
    }

    /**
     * A {@code null} {@link Path} is a programming error, rejected with a {@code TranslateImplPathNullException},
     * which is not invalid input.
     */
    @Test
    public void translatePath_TranslateImplPathNullException_test() {
        final InputStreamTranslatorPath.TranslateImplPathNullException exception = assertThrows(
                InputStreamTranslatorPath.TranslateImplPathNullException.class, () -> {
                    this.inputStreamTranslatorPath.translate(null);
                });
        MatcherAssert.assertThat(exception, not(instanceOf(InvalidInputExceptionBase.class)));
    }

    /**
     * A missing file is still passed to Files.newInputStream, which fails with a NoSuchFileException naming the file;
     * that is the cause, and the failure is invalid input.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void translatePath_missingFile_TranslateImplNewInputStreamException_test() throws IOException {
        final Path directory = Files.createTempDirectory("prefix");
        try {
            final Path missing = directory.resolve("missing.txt");
            final InputStreamTranslatorPath.TranslateImplNewInputStreamException exception = assertThrows(
                    InputStreamTranslatorPath.TranslateImplNewInputStreamException.class, () -> {
                        this.inputStreamTranslatorPath.translate(missing);
                    });
            MatcherAssert.assertThat(exception, instanceOf(InvalidInputExceptionBase.class));
            MatcherAssert.assertThat(exception.getCause(), instanceOf(NoSuchFileException.class));
        }
        finally {
            Files.deleteIfExists(directory);
        }
    }

    /**
     * A directory is refused before it is opened, as invalid input.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void translatePath_directory_TranslateImplNotRegularFileException_test() throws IOException {
        final Path directory = Files.createTempDirectory("prefix");
        try {
            final InputStreamTranslatorPath.TranslateImplNotRegularFileException exception = assertThrows(
                    InputStreamTranslatorPath.TranslateImplNotRegularFileException.class, () -> {
                        this.inputStreamTranslatorPath.translate(directory);
                    });
            MatcherAssert.assertThat(exception, instanceOf(InvalidInputExceptionBase.class));
            MatcherAssert.assertThat(exception.getMessage(), containsString(directory.toAbsolutePath().toString()));
        }
        finally {
            Files.deleteIfExists(directory);
        }
    }

    /**
     * A named pipe is refused before it is opened, as invalid input; opening it would block until something writes to
     * it. Skipped where {@code mkfifo} is not available, e.g. on Windows.
     * <p>
     * The translation runs on a thread of its own, waited for at most 10 seconds, so a missing check fails the test
     * instead of hanging the build. Why not {@code @Timeout}: a thread blocked opening a pipe does not respond to being
     * interrupted, so it would stay blocked after the test failed, and the pipe and its directory would be left
     * behind. Here the test opens the pipe for writing instead, which lets the blocked open finish, so the thread
     * ends and the files are deleted.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void translatePath_namedPipe_TranslateImplNotRegularFileException_test() throws Exception {
        final Path directory = Files.createTempDirectory("prefix");
        final Path pipe = directory.resolve("pipe");
        try {
            final boolean created = makeNamedPipe(pipe);
            Assumptions.assumeTrue(created, "mkfifo is not available");
            final CompletableFuture<Throwable> thrown = new CompletableFuture<>();
            final Thread translator = Thread
                    .ofPlatform()
                    .daemon()
                    .start(() -> {
                        try {
                            this.inputStreamTranslatorPath.translate(pipe);
                            thrown.complete(null);
                        }
                        catch (final Throwable throwable) {
                            thrown.complete(throwable);
                        }
                    })
                    ;
            final Throwable throwable;
            try {
                throwable = thrown.get(10, TimeUnit.SECONDS);
            }
            catch (final TimeoutException timeoutException) {
                releaseBlockedOpen(pipe, translator);
                throw new AssertionError("the named pipe was opened instead of refused", timeoutException);
            }
            MatcherAssert.assertThat(
                    throwable,
                    instanceOf(InputStreamTranslatorPath.TranslateImplNotRegularFileException.class));
            MatcherAssert.assertThat(throwable, instanceOf(InvalidInputExceptionBase.class));
        }
        finally {
            Files.deleteIfExists(pipe);
            Files.deleteIfExists(directory);
        }
    }

    /**
     * Lets a thread blocked opening a named pipe for reading go on, by opening the pipe for writing and closing it at
     * once, so the reader sees the end of the input; then waits for the thread to end.
     *
     * @param pipe The named pipe.
     * @param blockedThread The thread blocked opening it.
     *
     * @throws IOException When opening the pipe fails.
     * @throws InterruptedException When the wait is interrupted.
     */
    private static void releaseBlockedOpen(final Path pipe, final Thread blockedThread)
            throws IOException, InterruptedException {
        try (final OutputStream writer = Files.newOutputStream(pipe)) {
            writer.flush();
        }
        blockedThread.join(Duration.ofSeconds(10));
    }

    /**
     * Creates a named pipe with the {@code mkfifo} command, as Java has no API for it.
     *
     * @param pipe Where to create it.
     *
     * @return Whether it was created.
     */
    private static boolean makeNamedPipe(final Path pipe) throws InterruptedException {
        try {
            final Process process = new ProcessBuilder("mkfifo", pipe.toString())
                    .redirectErrorStream(true)
                    .start()
                    ;
            return process.waitFor() == 0 && Files.exists(pipe);
        }
        catch (final IOException _) {
            return false;
        }
    }

    /**
     * A filename that is not a valid path, here with a NUL character, is invalid input, not the JDK's unwrapped
     * {@link java.nio.file.InvalidPathException}.
     */
    @Test
    public void translate_nulCharacter_TranslateImplFilenameInvalidPathException_test() {
        final InputStreamTranslatorFilename.TranslateImplFilenameInvalidPathException exception = assertThrows(
                InputStreamTranslatorFilename.TranslateImplFilenameInvalidPathException.class, () -> {
                    this.inputStreamTranslatorFilename.translate("a\u0000b");
                });
        MatcherAssert.assertThat(exception, instanceOf(InvalidInputExceptionBase.class));
    }
}
