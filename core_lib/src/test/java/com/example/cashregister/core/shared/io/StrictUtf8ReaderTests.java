package com.example.cashregister.core.shared.io;

import org.apache.commons.io.IOUtils;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

/**
 * Tests of {@link StrictUtf8Reader}: strict decoding, and the byte order mark skipped only at the very start. Plain
 * unit tests: the class needs no Spring context.
 */
public class StrictUtf8ReaderTests {
    /**
     * Valid UTF-8, including characters of more than one byte, reads as it was written.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void read_validUtf8_test() throws IOException {
        MatcherAssert.assertThat(readAll("1 234,56 €"), equalTo("1 234,56 €"));
    }

    /**
     * A leading byte order mark is skipped, whether more text follows it or not.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void read_leadingByteOrderMark_skipped_test() throws IOException {
        MatcherAssert.assertThat(readAll(StrictUtf8Reader.BYTE_ORDER_MARK + "2.12,3.00"), equalTo("2.12,3.00"));
        MatcherAssert.assertThat(readAll(String.valueOf(StrictUtf8Reader.BYTE_ORDER_MARK)), equalTo(""));
    }

    /**
     * A byte order mark later in the text is a character like any other: only the very start can hold the mark.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void read_laterByteOrderMark_kept_test() throws IOException {
        final String text = "a" + StrictUtf8Reader.BYTE_ORDER_MARK + "b";
        MatcherAssert.assertThat(readAll(text), equalTo(text));
    }

    /**
     * An empty stream reads as the end at once.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void read_empty_test() throws IOException {
        MatcherAssert.assertThat(readAll(""), equalTo(""));
    }

    /**
     * A read of no characters at the start reads nothing and keeps the start, so a mark after it is still skipped; and
     * the one-character {@link java.io.Reader#read()} goes through the same check.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void read_zeroLengthThenSingleCharacter_test() throws IOException {
        try (final StrictUtf8Reader reader = new StrictUtf8Reader(stream(StrictUtf8Reader.BYTE_ORDER_MARK + "x"))) {
            MatcherAssert.assertThat(reader.read(new char[1], 0, 0), equalTo(0));
            MatcherAssert.assertThat(reader.read(), equalTo((int) 'x'));
            MatcherAssert.assertThat(reader.read(), equalTo(-1));
        }
    }

    /**
     * Bytes that are not valid UTF-8 fail the read, rather than being replaced with U+FFFD: here {@code 0xE9}, an
     * {@code é} in ISO 8859-1.
     */
    @Test
    public void read_invalidUtf8_MalformedInputException_test() {
        final byte[] bytes = { 'c', 'a', 'f', (byte) 0xE9 };
        assertThrows(MalformedInputException.class, () -> {
            try (final StrictUtf8Reader reader = new StrictUtf8Reader(new ByteArrayInputStream(bytes))) {
                IOUtils.toString(reader);
            }
        });
    }

    /**
     * Closing the reader closes the stream beneath.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void close_closesStream_test() throws IOException {
        final InputStream inputStream = spy(stream("x"));
        new StrictUtf8Reader(inputStream).close();
        verify(inputStream).close();
    }

    /**
     * Reads the text, written as UTF-8, back through a reader.
     *
     * @param text The text to write and read.
     *
     * @return The text as read.
     *
     * @throws IOException When reading fails.
     */
    private static String readAll(final String text) throws IOException {
        try (final StrictUtf8Reader reader = new StrictUtf8Reader(stream(text))) {
            return IOUtils.toString(reader);
        }
    }

    /**
     * The text as a stream of UTF-8 bytes.
     *
     * @param text The text.
     *
     * @return The stream.
     */
    private static InputStream stream(final String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }
}
