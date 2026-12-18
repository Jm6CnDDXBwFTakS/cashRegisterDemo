package com.example.cashregister.app.repl;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.hamcrest.core.StringContains.containsString;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link ReplRetry} with attempts that fail in a set way; its everyday use, around the prompts, is tested over
 * scripted input, e.g. by {@code ReplRunnerBadInputTests}.
 */
@SpringBootTest(classes = ReplRetryTests.InputConfig.class)
public class ReplRetryTests {
    /**
     * The retry under test.
     */
    @Autowired
    private ReplRetry replRetry;

    /**
     * The console the attempts read from, and the retry writes the errors to.
     */
    @Autowired
    private ReplInputOutput replInputOutput;

    /**
     * What the retry wrote.
     */
    @Autowired
    private ByteArrayOutputStream outputStream;

    /**
     * A failure in an attempt that read no input is thrown, not retried: running it again would fail the same way,
     * forever.
     */
    @Test
    public void runOnce_failureWithoutInputIsThrown_test() {
        assertThrows(MockAttemptException.class, () -> {
            this.replRetry.runOnce(() -> {
                throw new MockAttemptException();
            });
        });
    }

    /**
     * An exception without a message is reported by its class name, and the attempt, which read input, is run again:
     * the second attempt reads {@code /exit}, which leaves the retry.
     */
    @Test
    public void runUntilSucceeded_reportsClassNameWhenNoMessage_test() {
        assertThrows(ReplInputOutput.CheckExitException.class, () -> {
            this.replRetry.runUntilSucceeded(() -> {
                final String line = this.replInputOutput.readLine();
                if ("bad".equals(line)) {
                    throw new MockAttemptException();
                }
            });
        });
        final String output = this.outputStream.toString(StandardCharsets.UTF_8);
        MatcherAssert.assertThat(output, containsString(" E: MockAttemptException"));
    }

    /**
     * Spring configuration of this test: {@link TestConfig}, with an input of scripted lines and the output kept in
     * memory. A plain class rather than a {@code @Configuration}, for the reason given in {@code ReplRunnerTestsBase}.
     */
    @Import({TestConfig.class, ReplRunnerTestsBase.InMemoryOutputConfig.class})
    static class InputConfig {
        /**
         * The input: one line which the failing attempt rejects, then {@code /exit}.
         *
         * @return The input stream.
         */
        @Bean
        @Primary
        @Qualifier(ReplIoConfig.INPUT_STREAM_QUALIFIER)
        InputStream inputStream() {
            final byte[] bytes = "bad\n/exit\n".getBytes(StandardCharsets.UTF_8);
            return new ByteArrayInputStream(bytes);
        }
    }

    /**
     * Thrown by the failing attempts.
     */
    private static final class MockAttemptException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
