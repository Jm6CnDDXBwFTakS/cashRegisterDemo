package com.example.cashregister.core.shared.io;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * An input stream that fails once more than a set number of bytes has been read from it.
 * <p>
 * Why: the input parsers hold a whole input in memory before they parse its rows, so a huge file, or a stream that
 * never ends such as {@code /dev/zero}, would use up memory. Counting the bytes as they are read, instead of asking for
 * a file's size up front, also covers pipes and devices, which have no size.
 * <p>
 * Unlike {@code org.apache.commons.io.input.BoundedInputStream}, which by default quietly ends the stream at the limit
 * (so a parser would see a truncated file as a complete one), this throws {@link ByteLimitExceededException}, so the
 * whole input is rejected.
 * <p>
 * Example: with a limit of 4, reading {@code "1234"} succeeds and then reports the end of the stream, while reading
 * {@code "12345"} throws when the 5th byte arrives.
 * <p>
 * Closing this stream closes the wrapped stream. Mark and reset are not supported, so the count never has to go back.
 */
public final class ByteLimitInputStream extends FilterInputStream {
    /**
     * The most bytes that may be read.
     */
    private final long limit;
    /**
     * What sets the limit, for the error message; e.g. "the cashregister.max-input-bytes property".
     */
    private final String limitSource;
    /**
     * The bytes read so far.
     */
    private long count;

    /**
     * Creates a stream that reads at most {@code limit} bytes from {@code inputStream}, and fails past that.
     *
     * @param inputStream The stream to read from.
     * @param limit The most bytes that may be read; zero or more.
     * @param limitSource What sets the limit, for the error message; e.g. "the cashregister.max-input-bytes property".
     */
    public ByteLimitInputStream(final InputStream inputStream, final long limit, final String limitSource) {
        super(inputStream);
        this.limit = limit;
        this.limitSource = limitSource;
    }

    /**
     * Reads one byte.
     *
     * @return The byte, or -1 at the end of the stream.
     *
     * @throws IOException When the wrapped stream fails, {@link ByteLimitExceededException} when this byte is past
     * the limit, or {@link ReadAfterLimitExceededException} when the bytes read already were.
     */
    @Override
    public int read() throws IOException {
        this.checkNotPastLimit();
        final int read = super.read();
        if (read != -1) {
            this.add(1);
        }
        return read;
    }

    /**
     * Reads up to {@code length} bytes. Asks the wrapped stream for at most one byte past the limit, which is enough to
     * tell that the limit was exceeded, so a huge read does not buffer more than it needs to.
     * <p>
     * The cap is worked out without adding to the remaining count first, since that could overflow: with a limit of
     * {@link Long#MAX_VALUE}, which {@code InputStreamParserBase} uses for "no limit", {@code limit - count + 1} would
     * wrap around to {@link Long#MIN_VALUE}, which cast to an {@code int} is 0, so every read would return 0 bytes:
     * commons-io's line reader would then fail, and {@link InputStream#readAllBytes()} would loop forever. A stream
     * already past the limit, e.g. after a {@link #skip(long)} that threw, throws again: the count is then one past the
     * limit, so the cap would be 0 and the read would return 0 bytes without failing, the same endless loop.
     *
     * @param buffer The buffer to read into.
     * @param offset Where in the buffer to start.
     * @param length The most bytes to read.
     *
     * @return The number of bytes read, or -1 at the end of the stream.
     *
     * @throws IOException When the wrapped stream fails, {@link ByteLimitExceededException} when the bytes read go
     * past the limit, or {@link ReadAfterLimitExceededException} when they already had.
     */
    @Override
    public int read(final byte[] buffer, final int offset, final int length) throws IOException {
        this.checkNotPastLimit();
        /* 0 or more, and no overflow: count is 0 or more and at most limit here */
        final long remaining = this.limit - this.count;
        /* remaining + 1 is only computed when it is at most length, so it fits in an int */
        final int capped = remaining >= length ? length : (int) (remaining + 1);
        final int read = super.read(buffer, offset, capped);
        if (read > 0) {
            this.add(read);
        }
        return read;
    }

    /**
     * Skips bytes; skipped bytes count towards the limit, the same as read ones. Like {@link #read(byte[], int, int)},
     * it asks the wrapped stream to skip at most one byte past the limit, so a skip of e.g. a gigabyte stops just past
     * the limit instead of moving through the whole wrapped stream first.
     *
     * @param n The most bytes to skip.
     *
     * @return The number of bytes skipped.
     *
     * @throws IOException When the wrapped stream fails, {@link ByteLimitExceededException} when the bytes skipped
     * go past the limit, or {@link ReadAfterLimitExceededException} when the bytes read already were.
     */
    @Override
    public long skip(final long n) throws IOException {
        this.checkNotPastLimit();
        /* 0 or more: count is at most limit here */
        final long remaining = this.limit - this.count;
        /* remaining + 1 is only computed when remaining is less than n, so it does not overflow */
        final long capped = remaining >= n ? n : remaining + 1;
        final long skipped = super.skip(capped);
        this.add(skipped);
        return skipped;
    }

    /**
     * Fails a read or skip of a stream that already went past the limit, e.g. after a {@link #skip(long)} that threw,
     * so no read or skip takes more bytes from the wrapped stream once the limit was exceeded; all three throw the same
     * {@link ReadAfterLimitExceededException}.
     *
     * @throws ReadAfterLimitExceededException When the bytes read or skipped already went past the limit.
     */
    private void checkNotPastLimit() throws ReadAfterLimitExceededException {
        if (this.count > this.limit) {
            throw new ReadAfterLimitExceededException(this.limit, this.limitSource);
        }
    }

    /**
     * Mark and reset are not supported.
     *
     * @return False.
     */
    @Override
    public boolean markSupported() {
        return false;
    }

    /**
     * Does nothing, since mark and reset are not supported.
     *
     * @param readLimit Ignored.
     */
    @Override
    public void mark(final int readLimit) {
        /* not supported; see markSupported() */
    }

    /**
     * Always fails, since mark and reset are not supported.
     *
     * @throws IOException Always.
     */
    @Override
    public void reset() throws IOException {
        throw new ResetNotSupportedException();
    }

    /**
     * Adds bytes read or skipped to the count, and fails once the count is past the limit.
     *
     * @param bytes The bytes read or skipped.
     *
     * @throws ByteLimitExceededException When the count is past the limit.
     */
    private void add(final long bytes) throws ByteLimitExceededException {
        this.count += bytes;
        if (this.count > this.limit) {
            throw new ByteLimitExceededException(this.limit, this.limitSource);
        }
    }

    /**
     * Thrown by {@link #checkNotPastLimit()} when a stream that already went past the limit is read or skipped again,
     * e.g. after a {@link #skip(long)} that threw {@link ByteLimitExceededException}. An {@link IOException}, as
     * {@link ByteLimitExceededException} explains.
     */
    public static final class ReadAfterLimitExceededException extends IOException {
        private static final long serialVersionUID = 1L;

        ReadAfterLimitExceededException(final long limit, final String limitSource) {
            super("the input already went past the limit of " + limit + " bytes; see " + limitSource);
        }
    }

    /**
     * Thrown by the read and skip methods when more bytes are read than the limit allows.
     * <p>
     * An {@link IOException}, not a {@link com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase}
     * like the project's other exceptions: {@link java.io.InputStream#read()} may only throw {@link IOException}, and
     * callers that already handle read failures then report it the same way. The parsers that read this stream wrap it
     * in their own project exceptions.
     */
    public static final class ByteLimitExceededException extends IOException {
        private static final long serialVersionUID = 1L;

        ByteLimitExceededException(final long limit, final String limitSource) {
            super("the input is larger than the limit of " + limit + " bytes; see " + limitSource);
        }
    }

    /**
     * Thrown by {@link #reset()} always, since mark and reset are not supported. An {@link IOException}, as
     * {@link ByteLimitExceededException} explains.
     */
    public static final class ResetNotSupportedException extends IOException {
        private static final long serialVersionUID = 1L;

        ResetNotSupportedException() {
            super("mark and reset are not supported");
        }
    }
}
