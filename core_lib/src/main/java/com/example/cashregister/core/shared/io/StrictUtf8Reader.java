package com.example.cashregister.core.shared.io;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;

/**
 * Reads a stream of bytes as strict UTF-8: bytes that are not valid UTF-8 fail the read, and a leading UTF-8 byte order
 * mark is skipped. Every input file reads its text through this class: Tango and JSON input, the physical currency
 * set files, and the properties files ({@code cash_register.properties}, {@code tango.properties}). The REPL's typed
 * input does not; it is decoded by the console, or by its scanner.
 * <p>
 * Why strict: the usual decoders, e.g. {@link InputStreamReader} given just a charset, replace bytes they cannot decode
 * with U+FFFD, so a file in another encoding, e.g. ISO 8859-1 or Windows-1252, would be read without any error and fail
 * later, or worse, not at all, with a confusing value. Here, e.g. the ISO 8859-1 byte {@code 0xE9} ({@code é}), which
 * is not valid UTF-8 on its own, fails the read with a {@link MalformedInputException}, which the Tango and JSON
 * parsers report as invalid input; in a physical set or properties file it is a load failure, not the user's fault.
 * <p>
 * Why UTF-8 only, also for JSON: Jackson, given bytes, detects UTF-16 and UTF-32 too, so a JSON file in UTF-16 would be
 * read correctly where a Tango file in UTF-16 would not, and the desktop window, which shows input files as UTF-8,
 * would show it garbled. One encoding for every input file keeps them alike. A UTF-16 file with a byte order mark, as
 * e.g. Windows Notepad writes it, starts with {@code FE FF} or {@code FF FE}, never valid in UTF-8, so its read fails;
 * one without a mark has a NUL byte beside each ASCII character, which is valid UTF-8, so if its text is plain ASCII
 * it fails later instead, when its text is parsed, e.g. JSON on the NUL character. Other characters fail the read or
 * not depending on their bytes: {@code é} or {@code €} gives bytes that are not valid UTF-8, while {@code ł}, or
 * Cyrillic, gives bytes that are, so such a file too fails only when its text is parsed.
 * <p>
 * Why skip the byte order mark: some editors, e.g. Windows Notepad, start a UTF-8 file with one, U+FEFF. Kept, it would
 * be a character at the start of the text that is neither whitespace nor part of a value, e.g. Jackson fails on it when
 * reading from a {@link Reader}, and a first Tango line of the mark then {@code 2.12,3.00} would not parse as a number.
 * <p>
 * The mark is checked at the first read, not when this reader is created, so creating one reads nothing and throws
 * nothing; every failure surfaces from a read, where the parsers already handle read failures. That is also why this
 * is not commons-io's {@code BOMInputStream}: its builder reads the first bytes when it creates the stream, and throws
 * a checked {@link IOException} if that fails, which the Tango and physical set parsers would take for a failure to
 * close the stream.
 */
public final class StrictUtf8Reader extends Reader {
    /**
     * The byte order mark, U+FEFF, as decoded from UTF-8.
     */
    static final char BYTE_ORDER_MARK = '\uFEFF';
    /**
     * Decodes the stream, failing on bytes that are not valid UTF-8.
     */
    private final Reader decodingReader;
    /**
     * Whether no characters have been read yet, so a byte order mark may still come.
     */
    private boolean isAtStart = true;

    /**
     * Creates a reader over the stream; reads nothing yet.
     *
     * @param inputStream The bytes to read; closed when this reader is closed.
     */
    public StrictUtf8Reader(final InputStream inputStream) {
        final CharsetDecoder decoder = StandardCharsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                ;
        this.decodingReader = new InputStreamReader(inputStream, decoder);
    }

    /**
     * Reads characters into part of an array, as {@link Reader#read(char[], int, int)} does, skipping a byte order mark
     * at the very start. {@link Reader#read()} and {@link Reader#skip(long)} come through here too.
     *
     * @param buffer Where the characters go.
     * @param offset Where in the buffer to start.
     * @param length The most characters to read.
     *
     * @return The number of characters read, or {@code -1} at the end of the stream.
     *
     * @throws IOException When reading fails, e.g. a {@link MalformedInputException} for bytes that are not valid
     * UTF-8.
     */
    @Override
    public int read(final char[] buffer, final int offset, final int length) throws IOException {
        if (! this.isAtStart || length == 0) {
            return this.decodingReader.read(buffer, offset, length);
        }
        this.isAtStart = false;
        final int count = this.decodingReader.read(buffer, offset, length);
        if (count <= 0 || buffer[offset] != BYTE_ORDER_MARK) {
            return count;
        }
        if (count == 1) {
            /* only the mark was read; a read must return at least one character before the end, so read on */
            return this.decodingReader.read(buffer, offset, length);
        }
        final int countWithoutMark = count - 1;
        System.arraycopy(buffer, offset + 1, buffer, offset, countWithoutMark);
        return countWithoutMark;
    }

    /**
     * Closes the stream beneath.
     *
     * @throws IOException When closing the stream fails.
     */
    @Override
    public void close() throws IOException {
        this.decodingReader.close();
    }
}
