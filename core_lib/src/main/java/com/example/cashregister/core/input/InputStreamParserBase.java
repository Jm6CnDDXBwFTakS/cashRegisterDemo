package com.example.cashregister.core.input;

import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.shared.io.ByteLimitInputStream;
import com.example.cashregister.core.shared.io.Closing;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.InputStream;
import java.math.BigInteger;

/**
 * The base of the parsers that read an {@link InputStream}, e.g. {@link JsonInputParser}.
 * <p>
 * The stream is limited to {@link CashRegisterProperties#getMaxInputBytes()} bytes (see {@link #limit(InputStream)}),
 * so every stream parser, e.g. the JSON and the Tango one, rejects a too-large input the same way.
 *
 * @see InputParserBase
 */
public abstract class InputStreamParserBase extends InputParserBase<InputStream> {
    /**
     * See {@link CashRegisterProperties}; for the input byte limit.
     */
    @Autowired
    private CashRegisterProperties cashRegisterProperties;

    /**
     * Creates the base part of a subclass; only subclasses call it.
     */
    protected InputStreamParserBase() {
    }

    /**
     * Wraps the stream in a {@link ByteLimitInputStream}, so reading more than
     * {@link CashRegisterProperties#getMaxInputBytes()} bytes fails with an {@link java.io.IOException}, which the
     * parser reports as a failure to read its input. Closing the wrapper closes the stream.
     * <p>
     * Example (default limit, 1 MiB): a 2 MiB file fails after about 1 MiB has been read, without reading the rest.
     * <p>
     * If the limit setting cannot be read, e.g. it is not a whole number, the stream is closed before the failure is
     * thrown: {@code parseImpl}, which would close it, never runs, and the caller only handed the stream on, so
     * nothing else would.
     *
     * @param inputStream The stream to parse; may be null, which is passed on for the parser to report.
     *
     * @return The limited stream, or null when {@code inputStream} is null.
     *
     * @throws RuntimeException When the limit setting cannot be read, see
     * {@link CashRegisterProperties#getMaxInputBytes()}; not invalid input. Rethrown after the stream is closed, as is
     * an {@link Error}.
     */
    @Override
    protected final InputStream limit(final InputStream inputStream) {
        if (inputStream == null) {
            return null;
        }
        /* all of it is inside the try, so a failure anywhere, even building the wrapper, closes the stream */
        try {
            final BigInteger maxInputBytes = this.cashRegisterProperties.getMaxInputBytes();
            /* a limit above Long.MAX_VALUE bytes is no limit at all, so clamp it instead of failing */
            final BigInteger longMaxValue = BigInteger.valueOf(Long.MAX_VALUE);
            final long limit = maxInputBytes
                    .min(longMaxValue)
                    .longValue();
            final String limitSource = "the " + CashRegisterProperties.MAX_INPUT_BYTES_PROPERTY_NAME + " property";
            return new ByteLimitInputStream(inputStream, limit, limitSource);
        }
        /* Throwable and a plain rethrow, as in Closing; a close failure is kept as suppressed by this failure, e.g.
            the limit setting cannot be read and close() throws too, so the caller gets the setting's failure */
        catch (final Throwable failure) {
            Closing.closeAfterFailure(inputStream::close, failure);
            throw failure;
        }
    }
}
