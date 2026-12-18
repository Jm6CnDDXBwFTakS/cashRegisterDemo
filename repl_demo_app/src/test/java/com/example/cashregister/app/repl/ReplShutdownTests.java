package com.example.cashregister.app.repl;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import java.io.BufferedWriter;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

/**
 * Tests of what happens to the REPL's input and output beans when the application stops, e.g. on Control-C, which
 * runs Spring's shutdown hook and so closes the application context.
 *
 * @see ReplIoConfig
 */
public class ReplShutdownTests {
    /**
     * How long closing the context may take; far more than it needs, so only a hang fails the test.
     */
    private static final Duration CLOSE_TIMEOUT = Duration.ofSeconds(10);
    /**
     * How long the test waits for the reader thread to block waiting for input; see {@link #waitUntilBlocked(Thread)}.
     */
    private static final Duration BLOCK_TIMEOUT = Duration.ofSeconds(10);

    /**
     * Closing the context while the REPL waits for input does not wait for that input.
     * <p>
     * This is Control-C in the REPL: the main thread is blocked in {@link Scanner#nextLine()} when the shutdown hook
     * closes the context. If Spring closed the scanner, the close would wait for the lock of the reader beneath the
     * scanner, held by the blocked read, so the application would hang until the user pressed Enter. Here the input is
     * a pipe that only the test writes to, when it releases the reader, so the reader stays blocked until then.
     * <p>
     * Why the release in {@code finally}: if the close does hang, the test fails at the timeout, but the close goes on
     * waiting in its own thread, and then the test JVM could not end promptly either: the context was started by
     * {@link SpringApplicationBuilder}, so Spring Boot's shutdown hook would wait, up to ten minutes, for the hung
     * close to finish, and the build would stall instead of failing. Giving the reader its line lets everything finish:
     * the reader returns, the context is closed (again, which does nothing if it already is, or for the first time if
     * the test failed before closing it), and the test checks that the reader thread has ended, so none is left behind.
     *
     * @throws InterruptedException When the test is interrupted while waiting for the reader.
     */
    @Test
    public void close_whileReadingInput_doesNotWaitForInput_test() throws InterruptedException {
        final ConfigurableApplicationContext context = startContext();
        final Scanner scanner = context.getBean(Scanner.class);
        final Thread reader = new Thread(() -> {
            scanner.nextLine();
        }, "blocked-repl-reader");
        reader.setDaemon(true);
        reader.start();
        final BlockingInputConfig blockingInputConfig = context.getBean(BlockingInputConfig.class);

        try {
            waitUntilBlocked(reader);
            assertTimeoutPreemptively(CLOSE_TIMEOUT, () -> {
                context.close();
            });
        }
        finally {
            blockingInputConfig.releaseReader();
            context.close();
            reader.join(BLOCK_TIMEOUT);
        }
        assertFalse(reader.isAlive(), "the reader thread did not end after it was given its line");
    }

    /**
     * Closing the context flushes the output writer, so text still in its buffer is written, e.g. a last message
     * that was not followed by a flush.
     */
    @Test
    public void close_flushesOutputWriter_test() {
        final ConfigurableApplicationContext context = startContext();
        final ByteArrayOutputStream outputStream;
        /* closed in finally, so a failed write does not leave the context open; the close is also what is tested */
        try {
            final BufferedWriter outputWriter = context.getBean(BufferedWriter.class);
            outputStream = context.getBean(ByteArrayOutputStream.class);
            write(outputWriter, "last words");
        }
        finally {
            context.close();
        }

        final String output = outputStream.toString(StandardCharsets.UTF_8);
        assertEquals("last words", output);
    }

    /**
     * Closing a context made of the real stream beans leaves the JVM's standard input and output open: the JVM owns
     * them, and e.g. anything written while the application shuts down would otherwise be lost.
     * <p>
     * How "open" is checked: {@link System#in} and {@link System#out} are replaced by spies for the test, which the
     * real stream beans then hand out, and neither spy's {@code close()} is called. Why spies rather than checking the
     * real streams afterwards: closing the test JVM's own standard input may do nothing, e.g. when the test runner
     * gives it an empty stream, so such a check could not fail.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void close_leavesStandardStreamsOpen_test() throws IOException {
        final InputStream originalIn = System.in;
        final PrintStream originalOut = System.out;
        final InputStream inSpy = spy(new ByteArrayInputStream(new byte[0]));
        final PrintStream outSpy = spy(new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));
        System.setIn(inSpy);
        System.setOut(outSpy);
        try {
            final AnnotationConfigApplicationContext context =
                    new AnnotationConfigApplicationContext(ReplIoConfig.class);
            /* get the beans, so they are created and so would be closed with the context */
            context.getBean(Scanner.class);
            context.getBean(BufferedWriter.class);

            context.close();
        }
        finally {
            System.setIn(originalIn);
            System.setOut(originalOut);
        }

        verify(inSpy, never()).close();
        verify(outSpy, never()).close();
    }

    /**
     * Starts a context of the REPL beans, with the input and output replaced per {@link BlockingInputConfig}.
     *
     * @return The started context; the caller closes it.
     */
    private static ConfigurableApplicationContext startContext() {
        return new SpringApplicationBuilder(BlockingInputConfig.class)
                .web(WebApplicationType.NONE)
                .run()
                ;
    }

    /**
     * Waits until the thread is blocked waiting for input. {@link PipedInputStream#read()} waits in a loop of
     * one-second {@code wait} calls, so the thread shows as {@link Thread.State#TIMED_WAITING} once it is there.
     * <p>
     * Bounded, so a reader that never gets there fails the test instead of hanging the build: e.g. one whose
     * {@code nextLine()} threw, so it ended, or one still starting after {@link #BLOCK_TIMEOUT}.
     *
     * @param thread The reader thread.
     *
     * @throws InterruptedException When interrupted while waiting.
     */
    private static void waitUntilBlocked(final Thread thread) throws InterruptedException {
        final long deadline = System.nanoTime() + BLOCK_TIMEOUT.toNanos();
        while (thread.getState() != Thread.State.TIMED_WAITING) {
            if (! thread.isAlive()) {
                fail("the reader thread ended before it blocked waiting for input");
            }
            if (System.nanoTime() - deadline > 0) {
                fail("the reader thread did not block waiting for input within " + BLOCK_TIMEOUT);
            }
            Thread.sleep(10);
        }
    }

    /**
     * Writes text to the writer, without flushing it.
     *
     * @param writer The writer.
     * @param text The text.
     */
    private static void write(final BufferedWriter writer, final String text) {
        try {
            writer.write(text);
        }
        catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /**
     * Replaces the standard input with a pipe written to only by {@link #releaseReader()}, so a read blocks until the
     * test releases it, and the standard output with an in-memory stream, so the test can read the output; each by the
     * same qualifier as the real bean, and {@code @Primary}, so it is injected instead (see
     * {@code ReplRunnerTestsBase}).
     * <p>
     * A plain class rather than a {@code @Configuration}, so {@link TestConfig}'s scan of this package does not add it
     * to other tests' contexts.
     */
    @Import(TestConfig.class)
    static class BlockingInputConfig {
        /**
         * The write end of the pipe; written to only by {@link #releaseReader()}.
         */
        private final PipedOutputStream pipeWriter = new PipedOutputStream();

        /**
         * Replaces {@link ReplIoConfig#inputStream()} with the read end of a pipe written to only by
         * {@link #releaseReader()}.
         * <p>
         * Not closed with the context ({@code destroyMethod = ""}), as the real {@link System#in} bean is not: a
         * {@link PipedInputStream} closed from the reading side does not wake a reader already waiting in it, which
         * goes on polling every second, and the test's later write to release it fails with "Pipe closed", so the
         * reader thread would be left running until the JVM ends.
         *
         * @return The read end of the pipe.
         *
         * @throws IOException When the pipe cannot be connected.
         */
        @Bean(destroyMethod = "")
        @Primary
        @Qualifier(ReplIoConfig.INPUT_STREAM_QUALIFIER)
        InputStream inputStream() throws IOException {
            return new PipedInputStream(this.pipeWriter);
        }

        /**
         * Replaces {@link ReplIoConfig#outputStream()} with an in-memory stream, so the test can read the output.
         *
         * @return An in-memory output stream.
         */
        @Bean
        @Primary
        @Qualifier(ReplIoConfig.OUTPUT_STREAM_QUALIFIER)
        ByteArrayOutputStream outputStream() {
            return new ByteArrayOutputStream();
        }

        /**
         * Writes one line into the pipe, so a reader blocked on it gets its line and returns.
         *
         * @throws UncheckedIOException When the line cannot be written, e.g. because the pipe was closed; the reader
         * would then stay blocked, so the test must fail rather than go on.
         */
        void releaseReader() {
            try {
                this.pipeWriter.write('\n');
                this.pipeWriter.flush();
            }
            catch (final IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
    }
}
