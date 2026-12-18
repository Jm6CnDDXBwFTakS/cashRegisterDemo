package com.example.cashregister.tango;

import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.input.InputStreamParserBase;
import com.example.cashregister.core.input.JsonInputParser;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.physical.PhysicalSetMap;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import com.example.cashregister.core.shared.io.Closing;
import com.example.cashregister.core.shared.io.StrictUtf8Reader;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Parses the Tango text format: one row per line, owed then tendered, separated by a comma, e.g. {@code 2.12,3.00} for
 * owed 2.12 and tendered 3.00. The file names no currency or locale, so the configured ones are used
 * ({@link CashRegisterProperties#getCurrency()} and {@link CashRegisterProperties#getInputLocale()}).
 * <p>
 * A bad line, e.g. a blank one, {@code abc,3.00} or {@code 2.12}, does not stop the file: it becomes intentionally
 * invalid args that hold the reason, so that row gets an error result and the other lines are still calculated. Only
 * a problem with the input as a whole, e.g. too many lines, or with the configuration, e.g. a configured currency
 * with no physical set, throws.
 */
@Component(TangoInputParser.QUALIFIER)
public final class TangoInputParser extends InputStreamParserBase {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.tango.TangoInputParser";
    /**
     * The separator between the owed and the tendered value on a line, as a regular expression for
     * {@link String#split(String, int)}; a comma, e.g. {@code 2.13,3.00}.
     * <p>
     * A line is split before its values are read in the input locale, so the format cannot be used with an input
     * locale whose decimal separator is a comma: with de-DE, {@code 2,13,3,00} is four values, and is rejected, and
     * {@code 2,3} is read as owed 2 and tendered 3.
     */
    private static final String TOKEN_SEPARATOR = ",";
    /**
     * The {@link String#split(String, int)} limit that keeps trailing empty values, so {@code 1.00,2.00,} is rejected
     * rather than read as two values. The default limit, 0, keeps leading and middle empty values ({@code ,2.00} and
     * {@code 1.00,,2.00} are rejected either way) but drops trailing ones.
     */
    private static final int KEEP_EMPTY_VALUES = -1;
    /**
     * The number of values a line must hold: owed, then tendered.
     */
    private static final int VALUES_PER_LINE = 2;
    /**
     * See {@link CashRegisterProperties}.
     */
    private final CashRegisterProperties cashRegisterProperties;
    /**
     * See {@link PhysicalSetMap}; checks that the configured currency has a physical currency set.
     */
    private final PhysicalSetMap physicalSetMap;

    /**
     * Autowired constructor.
     *
     * @param cashRegisterProperties See {@link CashRegisterProperties}.
     * @param physicalSetMap See {@link PhysicalSetMap}.
     */
    @Autowired
    private TangoInputParser(
            final CashRegisterProperties cashRegisterProperties,
            final PhysicalSetMap physicalSetMap) {
        this.cashRegisterProperties = cashRegisterProperties;
        this.physicalSetMap = physicalSetMap;
    }

    /**
     * Parses the input stream into a list of calculate change args, and closes the input stream.
     * <p>
     * Why close it here: the stream usually comes from
     * {@link com.example.cashregister.core.input.InputStreamTranslatorPath}, which opens the input file, and nothing
     * else closes it; {@link IOUtils#readLines(Reader)} reads to the end but leaves the stream open. (The JSON parser,
     * {@link JsonInputParser}, closes its stream the same way.)
     * <p>
     * The input is read as strict UTF-8 (see {@link StrictUtf8Reader}), so bytes that are not valid UTF-8, e.g. an
     * accented letter in a file saved as ISO 8859-1, or the byte order mark of a UTF-16 file that has one, fail the
     * read as invalid input; a leading UTF-8 byte order mark, which some editors write, is skipped.
     *
     * @param inputStream The input stream to parse; closed when this returns or throws.
     *
     * @return The list of calculate change args.
     *
     * @throws ReadLinesFromInputStreamException When reading the lines fails with an I/O exception; the cause is the
     * {@link UncheckedIOException} that {@link IOUtils#readLines(Reader)} wraps it in. E.g. when the input is larger
     * than {@link CashRegisterProperties#getMaxInputBytes()} (see {@link InputStreamParserBase}), or is not valid
     * UTF-8. Invalid input.
     * @throws ReadLinesFromInputStreamCloseException When closing the stream fails after the input was read; not the
     * user's fault.
     * @throws ReadLinesFromInputStreamFailureException When reading throws anything else; not the user's fault.
     * @throws ParseImplTooManyLinesException When the input has more lines than
     * {@link CashRegisterProperties#getMaxInputRows()}; checked before any line is parsed.
     * @see #processLine(String, Currency, Locale)
     */
    @Override
    protected List<CalculateChangeArgs> parseImpl(final InputStream inputStream) {
        final List<String> lines;
        /* Closing, not try-with-resources, which can let a self-suppression error replace a failure; see Closing */
        try {
            lines = Closing.callThenClose(
                    () -> {
                        return IOUtils.readLines(new StrictUtf8Reader(inputStream));
                    },
                    inputStream::close);
        }
        /*
         * Split by cause. IOUtils.readLines reports read failures as UncheckedIOException, so the only checked
         * IOException here comes from closing the stream after the input was read: not about the input.
         */
        catch (final IOException exception) {
            throw new ReadLinesFromInputStreamCloseException(exception);
        }
        catch (final UncheckedIOException exception) {
            throw new ReadLinesFromInputStreamException(exception);
        }
        catch (final Exception exception) {
            throw new ReadLinesFromInputStreamFailureException(exception);
        }
        final BigInteger lineCount = BigInteger.valueOf(lines.size());
        final BigInteger maxInputRows = this.cashRegisterProperties.getMaxInputRows();
        if (lineCount.compareTo(maxInputRows) > 0) {
            throw new ParseImplTooManyLinesException(lineCount, maxInputRows);
        }
        /* read once, so every line is parsed with the same settings, even if they are changed meanwhile */
        final Currency currency = this.cashRegisterProperties.getCurrency();
        this.physicalSetMap.checkConfiguredCurrency(currency);
        final Locale inputLocale = this.cashRegisterProperties.getInputLocale();
        final List<CalculateChangeArgs> calculateChangeArgs = lines
                .stream()
                .map((final String line) -> {
                    return this.processLine(line, currency, inputLocale);
                })
                .collect(Collectors.toUnmodifiableList())
                ;
        return calculateChangeArgs;
    }

    /**
     * Splits a line into owed and tendered values and returns a calculate change args object based on those values.
     * <p>
     * The line must hold exactly two values. Why not just take the first two: a comma is also a grouping separator in
     * en-US and a decimal mark in e.g. de-DE, so a line such as {@code 1,234.00,2,000.00} has more than two values, and
     * reading only the first two, owed 1.00 and tendered 234.00, would give wrong change without any error. An empty
     * value, as in {@code 1.00,,2.00}, counts too, so that line is rejected rather than read as {@code 1.00,2.00}.
     *
     * @param line The line to parse.
     * @param currency The currency of the values, from {@link CashRegisterProperties#getCurrency()}.
     * @param inputLocale The locale the values are written in, from {@link CashRegisterProperties#getInputLocale()};
     * e.g. with en-US the line {@code 2.13,3.00} is owed 2.13 and tendered 3.00.
     *
     * @return The calculate change args; intentionally invalid ones, holding the reason, for a bad line.
     */
    private CalculateChangeArgs processLine(final String line, final Currency currency, final Locale inputLocale) {
        final CalculateChangeArgs intentionallyInvalidArgs = CalculateChangeArgs.createIntentionallyInvalidArgs();

        if (StringUtils.isBlank(line)) {
            intentionallyInvalidArgs.addInputArgsException(new BlankLineForInputException());
            return intentionallyInvalidArgs;
        }

        final String[] values = line.split(TOKEN_SEPARATOR, KEEP_EMPTY_VALUES);
        if (values.length != VALUES_PER_LINE) {
            intentionallyInvalidArgs.addInputArgsException(new TokenizeOwedAndTenderedLineException(values.length));
            return intentionallyInvalidArgs;
        }
        final String owedString = values[0];
        final String tenderedString = values[1];

        final Collection<Throwable> valueExceptions = new ArrayList<>();
        final CurrencyValue owed = buildValue(currency, owedString, inputLocale, OwedCurrencyValueBuildException::new,
                OwedCurrencyValueBuildFailureException::new, valueExceptions);
        final CurrencyValue tendered = buildValue(currency, tenderedString, inputLocale,
                TenderedCurrencyValueBuildException::new, TenderedCurrencyValueBuildFailureException::new,
                valueExceptions);

        if (CollectionUtils.isNotEmpty(valueExceptions)) {
            valueExceptions.forEach(intentionallyInvalidArgs::addInputArgsException);
            return intentionallyInvalidArgs;
        }

        final CalculateChangeArgs args = CalculateChangeArgs.builder()
                .owed(owed)
                .tendered(tendered)
                .build()
                ;
        return args;
    }

    /**
     * Builds one value of a line, owed or tendered; on failure, adds the wrapped failure to {@code valueExceptions} and
     * returns null, so the other value is still tried and the row reports both problems at once.
     * <p>
     * Why exception factories rather than one shared exception class: each value keeps its own exception classes, so
     * a message such as "could not build tendered currency value" says which value was wrong. The call for owed passes
     * {@code OwedCurrencyValueBuildException::new} and {@code OwedCurrencyValueBuildFailureException::new}.
     *
     * @param currency The currency of the value.
     * @param valueString The value as written on the line, e.g. {@code 2.13}.
     * @param inputLocale The locale the value is written in.
     * @param invalidInputFactory Wraps an {@link InvalidInputExceptionBase}: a value the user wrote wrongly.
     * @param failureFactory Wraps any other exception: a failure that is not the user's fault.
     * @param valueExceptions Collects the wrapped failure, if any.
     *
     * @return The value; null when it could not be built.
     */
    private static CurrencyValue buildValue(final Currency currency, final String valueString,
            final Locale inputLocale, final Function<Throwable, Throwable> invalidInputFactory,
            final Function<Throwable, Throwable> failureFactory, final Collection<Throwable> valueExceptions) {
        try {
            final CurrencyValue value = CurrencyValue.builder()
                    .currencyAndBigDecimalString(currency, valueString, inputLocale)
                    .build()
                    ;
            return value;
        }
        /* split by cause: a value the user wrote wrongly, or a failure that is not the user's fault */
        catch (final InvalidInputExceptionBase exception) {
            final Throwable invalidInputException = invalidInputFactory.apply(exception);
            valueExceptions.add(invalidInputException);
        }
        catch (final Exception exception) {
            final Throwable failureException = failureFactory.apply(exception);
            valueExceptions.add(failureException);
        }
        return null;
    }

    /**
     * Thrown by {@link #parseImpl(InputStream)} when reading the lines fails with an I/O exception, e.g. input larger
     * than {@link CashRegisterProperties#getMaxInputBytes()}, or bytes that are not valid UTF-8; invalid input. The
     * cause is the {@link UncheckedIOException} that {@link IOUtils#readLines(Reader)} wraps the I/O exception in.
     */
    static final class ReadLinesFromInputStreamException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        ReadLinesFromInputStreamException(final Throwable throwable) {
            super("could not read lines from input stream", throwable);
        }
    }

    /**
     * Thrown by {@link #parseImpl(InputStream)} when the input was read but closing the stream failed. Not about the
     * input, so not invalid input.
     */
    static final class ReadLinesFromInputStreamCloseException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ReadLinesFromInputStreamCloseException(final Throwable throwable) {
            super("failed to close the input stream", throwable);
        }
    }

    /**
     * Thrown by {@link #parseImpl(InputStream)} when reading fails with something other than an I/O exception, i.e.
     * not because of the input. The invalid input counterpart is {@link ReadLinesFromInputStreamException}.
     */
    static final class ReadLinesFromInputStreamFailureException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ReadLinesFromInputStreamFailureException(final Throwable throwable) {
            super("failed to read lines from input stream", throwable);
        }
    }

    /**
     * Thrown by {@link #parseImpl(InputStream)} when the input has more lines than
     * {@link CashRegisterProperties#getMaxInputRows()}.
     */
    static final class ParseImplTooManyLinesException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        ParseImplTooManyLinesException(final BigInteger lineCount, final BigInteger maxInputRows) {
            super("the input has " + lineCount + " lines; the most allowed is " + maxInputRows + "; see the "
                    + CashRegisterProperties.MAX_INPUT_ROWS_PROPERTY_NAME + " property");
        }
    }

    /**
     * Recorded by {@link #processLine(String, Currency, Locale)} on the args of a blank line.
     */
    static final class BlankLineForInputException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        BlankLineForInputException() {
            super("blank line in input");
        }
    }

    /**
     * Recorded by {@link #processLine(String, Currency, Locale)} on the args of a line that does not hold exactly two
     * values, e.g. {@code 2.13} or {@code 1.00,,2.00}.
     */
    static final class TokenizeOwedAndTenderedLineException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        TokenizeOwedAndTenderedLineException(final int valueCount) {
            super("a line must hold exactly two comma-separated values, owed and tendered, e.g. 2.13,3.00; this line "
                    + "holds " + valueCount);
        }
    }

    /**
     * Recorded by {@link #processLine(String, Currency, Locale)} on the args of a line whose owed value is not a valid
     * amount, e.g. {@code abc}.
     */
    static final class OwedCurrencyValueBuildException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        OwedCurrencyValueBuildException(final Throwable cause) {
            super("could not build owed currency value", cause);
        }
    }

    /**
     * Recorded by {@link #processLine(String, Currency, Locale)} on the args of a line whose owed value could not be
     * built for a reason that is not the user's fault, e.g. a bug in core_lib's parsing. The invalid input counterpart
     * is {@link OwedCurrencyValueBuildException}.
     */
    static final class OwedCurrencyValueBuildFailureException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        OwedCurrencyValueBuildFailureException(final Throwable cause) {
            super("failed to build owed currency value", cause);
        }
    }

    /**
     * Recorded by {@link #processLine(String, Currency, Locale)} on the args of a line whose tendered value is not a
     * valid amount, e.g. empty, as in {@code 1.00,}.
     */
    static final class TenderedCurrencyValueBuildException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        TenderedCurrencyValueBuildException(final Throwable cause) {
            super("could not build tendered currency value", cause);
        }
    }

    /**
     * Recorded by {@link #processLine(String, Currency, Locale)} on the args of a line whose tendered value could not
     * be built for a reason that is not the user's fault, e.g. a bug in core_lib's parsing. The invalid input
     * counterpart is {@link TenderedCurrencyValueBuildException}.
     */
    static final class TenderedCurrencyValueBuildFailureException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        TenderedCurrencyValueBuildFailureException(final Throwable cause) {
            super("failed to build tendered currency value", cause);
        }
    }
}
