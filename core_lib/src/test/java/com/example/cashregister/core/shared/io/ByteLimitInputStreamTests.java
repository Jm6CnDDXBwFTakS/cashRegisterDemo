package com.example.cashregister.core.shared.io;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

/**
 * Tests of {@link ByteLimitInputStream}, mostly with a limit of 4 bytes; one test uses {@link Long#MAX_VALUE}.
 */
public class ByteLimitInputStreamTests {
    private static final String LIMIT_SOURCE = "the test limit";

    private static ByteLimitInputStream limited(final String text) {
        final byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        return new ByteLimitInputStream(new ByteArrayInputStream(bytes), 4, LIMIT_SOURCE);
    }

    /**
     * Exactly the limit is read in full.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void readAllBytes_atLimit_test() throws IOException {
        try (final ByteLimitInputStream inputStream = limited("1234")) {
            final String read = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
            MatcherAssert.assertThat(read, equalTo("1234"));
        }
    }

    /**
     * One byte past the limit fails, and the message names the limit and what sets it.
     */
    @Test
    public void readAllBytes_overLimit_test() {
        final ByteLimitInputStream inputStream = limited("12345");
        final ByteLimitInputStream.ByteLimitExceededException exception = assertThrows(
                ByteLimitInputStream.ByteLimitExceededException.class, () -> {
                    inputStream.readAllBytes();
                });
        MatcherAssert.assertThat(exception.getMessage(),
                equalTo("the input is larger than the limit of 4 bytes; see the test limit"));
    }

    /**
     * Reading one byte at a time counts too: the 5th byte fails, and the end of a short stream is reported normally.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void read_singleBytes_test() throws IOException {
        final ByteLimitInputStream inputStream = limited("12345");
        for (int i = 0; i < 4; i++) {
            inputStream.read();
        }
        assertThrows(ByteLimitInputStream.ByteLimitExceededException.class, () -> {
            inputStream.read();
        });
        final ByteLimitInputStream shortStream = limited("1");
        MatcherAssert.assertThat(shortStream.read(), equalTo((int) '1'));
        MatcherAssert.assertThat(shortStream.read(), equalTo(-1));
    }

    /**
     * A big read asks the wrapped stream for at most one byte past the limit: with a limit of 4, a read of 100 bytes
     * asks for 5, enough to tell that the limit was exceeded, so a huge read does not buffer more than it needs to.
     * The wrapped stream is a spy, so the length it was asked for can be checked; the results alone would not show
     * it, since 100 bytes asked for would give the same answers. The results are checked too: exactly the limit
     * reads in full, and more fails.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void read_capped_test() throws IOException {
        final ByteLimitInputStream inputStream = limited("1234");
        final byte[] buffer = new byte[100];
        MatcherAssert.assertThat(inputStream.read(buffer, 0, 100), equalTo(4));
        MatcherAssert.assertThat(inputStream.read(buffer, 0, 100), equalTo(-1));

        final byte[] overBytes = "123456789".getBytes(StandardCharsets.UTF_8);
        final InputStream wrapped = spy(new ByteArrayInputStream(overBytes));
        final ByteLimitInputStream overStream = new ByteLimitInputStream(wrapped, 4, LIMIT_SOURCE);
        assertThrows(ByteLimitInputStream.ByteLimitExceededException.class, () -> {
            overStream.read(buffer, 0, 100);
        });
        verify(wrapped).read(buffer, 0, 5);
    }

    /**
     * A limit of {@link Long#MAX_VALUE}, the "no limit" of {@code InputStreamParserBase}, reads everything. Working
     * out the cap as {@code limit - count + 1} overflowed there, so every read returned 0 bytes and
     * {@code readAllBytes} never returned; {@code assertTimeoutPreemptively} turns such a hang into a failure.
     */
    @Test
    public void readAllBytes_maxLimit_test() {
        final byte[] bytes = "1.00,2.00\n".getBytes(StandardCharsets.UTF_8);
        final ByteLimitInputStream inputStream =
                new ByteLimitInputStream(new ByteArrayInputStream(bytes), Long.MAX_VALUE, LIMIT_SOURCE);
        final byte[] read = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            return inputStream.readAllBytes();
        });
        MatcherAssert.assertThat(read, equalTo(bytes));
    }

    /**
     * Once past the limit, e.g. after a skip that threw, every read and skip throws
     * {@link ByteLimitInputStream.ReadAfterLimitExceededException} without taking more bytes from the wrapped stream; a
     * bulk read would otherwise ask it for 0 bytes and return 0 without failing, so {@code readAllBytes} would loop
     * forever. The skip itself asks for at most one byte past the limit, 5 of the 6, and the wrapped stream, a spy, is
     * checked to have been asked for nothing more.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void read_afterLimitExceeded_throwsAgain_test() throws IOException {
        final byte[] bytes = "1234567890".getBytes(StandardCharsets.UTF_8);
        final InputStream wrapped = spy(new ByteArrayInputStream(bytes));
        final ByteLimitInputStream inputStream = new ByteLimitInputStream(wrapped, 4, LIMIT_SOURCE);
        assertThrows(ByteLimitInputStream.ByteLimitExceededException.class, () -> {
            inputStream.skip(6);
        });
        verify(wrapped).skip(5);
        final byte[] buffer = new byte[10];
        assertThrows(ByteLimitInputStream.ReadAfterLimitExceededException.class, () -> {
            inputStream.read(buffer, 0, 10);
        });
        assertThrows(ByteLimitInputStream.ReadAfterLimitExceededException.class, () -> {
            inputStream.read();
        });
        assertThrows(ByteLimitInputStream.ReadAfterLimitExceededException.class, () -> {
            inputStream.skip(1);
        });
        verifyNoMoreInteractions(wrapped);
    }

    /**
     * Skipped bytes count towards the limit.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void skip_counts_test() throws IOException {
        final ByteLimitInputStream inputStream = limited("12345");
        MatcherAssert.assertThat(inputStream.skip(3), equalTo(3L));
        inputStream.read();
        assertThrows(ByteLimitInputStream.ByteLimitExceededException.class, () -> {
            inputStream.skip(1);
        });
    }

    /**
     * Mark and reset are not supported, so the count cannot be rewound.
     */
    @Test
    public void markAndReset_notSupported_test() {
        final ByteLimitInputStream inputStream = limited("1234");
        MatcherAssert.assertThat(inputStream.markSupported(), equalTo(false));
        inputStream.mark(10);
        assertThrows(ByteLimitInputStream.ResetNotSupportedException.class, () -> {
            inputStream.reset();
        });
    }

    /**
     * Closing the limited stream closes the wrapped one.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void close_closesWrapped_test() throws IOException {
        final InputStream wrapped = spy(new ByteArrayInputStream(new byte[0]));
        final ByteLimitInputStream inputStream = new ByteLimitInputStream(wrapped, 4, LIMIT_SOURCE);
        inputStream.close();
        verify(wrapped).close();
    }
}
