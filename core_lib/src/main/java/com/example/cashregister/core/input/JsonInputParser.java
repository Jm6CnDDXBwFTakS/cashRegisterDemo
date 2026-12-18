package com.example.cashregister.core.input;

import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.physical.PhysicalSetMap;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.ExceptionList;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import com.example.cashregister.core.shared.io.Closing;
import com.example.cashregister.core.shared.io.StrictUtf8Reader;
import com.example.cashregister.core.shared.mappers.ObjectMapperConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.util.Currency;
import java.util.IllformedLocaleException;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Parses JSON input into calculate change args, one per owed and tendered pair, in order. Example:
 * <pre>{@code
 * {"currency": "USD", "inputLocale": "en-US", "owedAndTenderedList": [{"owed": "4.35", "tendered": "5.00"}]}
 * }</pre>
 * The format is {@link CalculateChangeArgs.InputModel}; see the README's JSON file formats section. A pair that
 * cannot be parsed becomes an invalid args, so the other pairs are still calculated; only a problem with the input as
 * a whole, e.g. not JSON or too many rows, fails the parse. The input is read as strict UTF-8 (see
 * {@link StrictUtf8Reader}).
 */
@Component(JsonInputParser.QUALIFIER)
public final class JsonInputParser extends InputStreamParserBase {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER =
            "com.example.cashregister.core.input.JsonInputParser";
    /**
     * See {@link ObjectMapperConfig#jsonObjectMapper()}.
     */
    private final ObjectMapper jsonObjectMapper;
    /**
     * See {@link CashRegisterProperties}; for the input row limit, and the currency and input locale used when the
     * input does not give them.
     */
    private final CashRegisterProperties cashRegisterProperties;
    /**
     * See {@link PhysicalSetMap}; checks that the configured currency, when used, has a physical currency set.
     */
    private final PhysicalSetMap physicalSetMap;

    /**
     * Autowired constructor.
     *
     * @param jsonObjectMapper See {@link ObjectMapperConfig#jsonObjectMapper()}; chosen by
     * {@link ObjectMapperConfig#JSON_OBJECT_MAPPER_QUALIFIER}, which says why.
     * @param cashRegisterProperties See {@link CashRegisterProperties}.
     * @param physicalSetMap See {@link PhysicalSetMap}.
     */
    @Autowired
    private JsonInputParser(
            @Qualifier(ObjectMapperConfig.JSON_OBJECT_MAPPER_QUALIFIER) final ObjectMapper jsonObjectMapper,
            final CashRegisterProperties cashRegisterProperties,
            final PhysicalSetMap physicalSetMap) {
        this.jsonObjectMapper = jsonObjectMapper;
        this.cashRegisterProperties = cashRegisterProperties;
        this.physicalSetMap = physicalSetMap;
    }

    /**
     * Reads the JSON from the stream and parses it; closes the stream.
     * <p>
     * Why through a {@link StrictUtf8Reader}, not the stream itself: given bytes, Jackson detects UTF-16 and UTF-32
     * too, but every other input file is read as strict UTF-8 only, so JSON is too; bytes that are not valid UTF-8,
     * e.g. the byte order mark of a UTF-16 file that has one, fail the read as invalid input.
     *
     * @param inputStream The JSON to parse.
     *
     * @return A list of calculate change args parsed from the input stream.
     *
     * @throws ParseInputStreamNullException When {@code inputStream} is null.
     * @throws ParseInputStreamIOException When the input cannot be read or is not valid input-model JSON: Jackson's
     * {@code readValue} throws a {@link JacksonException}, or closing the stream throws an {@link IOException}.
     * (Jackson 3's {@code JacksonException} is unchecked and does not extend {@code IOException}, so both are
     * caught.)
     * @throws ParseInputStreamInvalidInputException When the JSON is read, but the input model is wrong as a whole,
     * e.g. it has no {@code owedAndTenderedList} or too many rows; the cause says which.
     * @throws ParseInputStreamOtherException When anything else fails, e.g. the configured currency having no
     * physical currency set ({@link PhysicalSetMap.CheckConfiguredCurrencyNoPhysicalSetException}); not the user's
     * fault.
     */
    @Override
    protected List<CalculateChangeArgs> parseImpl(final InputStream inputStream) {
        if (inputStream == null) {
            throw new ParseInputStreamNullException();
        }

        /* Closing, not try-with-resources, which can let a self-suppression error replace a failure; see Closing */
        try {
            return Closing.callThenClose(
                    () -> {
                        final CalculateChangeArgs.InputModel inputModel =
                                this.jsonObjectMapper.readValue(
                                        new StrictUtf8Reader(inputStream),
                                        CalculateChangeArgs.InputModel.class);
                        return this.toArgsList(inputModel);
                    },
                    inputStream::close);
        }
        catch (final IOException | JacksonException exception) {
            throw new ParseInputStreamIOException(exception);
        }
        /* split by cause, so the type alone says whose fault it is; see InvalidInputExceptionBase */
        catch (final InvalidInputExceptionBase exception) {
            throw new ParseInputStreamInvalidInputException(exception);
        }
        catch (final Exception exception) {
            throw new ParseInputStreamOtherException(exception);
        }
    }

    /**
     * Turns the pairs of an input model into calculate change args, one for each pair and in the same order.
     * <p>
     * A missing currency or input locale falls back to the configured one, read once for the whole input; e.g.
     * {@code {"owedAndTenderedList": [{"owed": "1.00", "tendered": "2.00"}]}} is parsed in USD and en-US with the
     * default settings. A given one is checked (see {@link #currencyOf(String)} and {@link #inputLocaleOf(String)}),
     * and a bad one fails the whole input, as it applies to every pair. A pair that cannot be parsed becomes an
     * intentionally invalid args, see
     * {@link #parseOwedAndTendered(CalculateChangeArgs.InputModel.OwedAndTendered, Currency, Locale)}.
     *
     * @param inputModel The input model to parse; {@code null} for the JSON {@code null}.
     *
     * @return A list of calculate change args.
     *
     * @throws ToArgsListNullException When the input is the JSON {@code null} instead of an object.
     * @throws ToArgsListNoListException When the input has no {@code owedAndTenderedList}, or it is {@code null}; an
     * empty list gives an empty result.
     * @throws ToArgsListTooManyRowsException When the model has more owed and tendered pairs than
     * {@link CashRegisterProperties#getMaxInputRows()}; checked before any pair is parsed.
     * @throws PhysicalSetMap.CheckConfiguredCurrencyNoPhysicalSetException When the input names no currency and the
     * configured one has no physical currency set, e.g. GBP.
     * @throws CurrencyOfBlankException When the input's currency is empty or blank.
     * @throws CurrencyOfUnknownCodeException When the input's currency is not an ISO 4217 code.
     * @throws InputLocaleOfBlankException When the input's input locale is empty or blank.
     * @throws InputLocaleOfIllformedException When the input's input locale is not a well-formed language tag.
     */
    private List<CalculateChangeArgs> toArgsList(final CalculateChangeArgs.InputModel inputModel) {
        if (inputModel == null) {
            throw new ToArgsListNullException();
        }
        final List<CalculateChangeArgs.InputModel.OwedAndTendered> owedAndTenderedList =
                inputModel.getOwedAndTenderedList();
        if (owedAndTenderedList == null) {
            throw new ToArgsListNoListException();
        }
        final BigInteger rows = BigInteger.valueOf(owedAndTenderedList.size());
        final BigInteger maxInputRows = this.cashRegisterProperties.getMaxInputRows();
        if (rows.compareTo(maxInputRows) > 0) {
            throw new ToArgsListTooManyRowsException(rows, maxInputRows);
        }

        final Currency currency = this.currencyOf(inputModel.getCurrency());
        final Locale inputLocale = this.inputLocaleOf(inputModel.getInputLocale());
        return owedAndTenderedList
                .stream()
                .map((final CalculateChangeArgs.InputModel.OwedAndTendered owedAndTendered) -> {
                    return this.parseOwedAndTendered(owedAndTendered, currency, inputLocale);
                })
                .collect(Collectors.toUnmodifiableList())
                ;
    }

    /**
     * Gives the input's currency: the configured one when the input names none, otherwise the one it names.
     * <p>
     * Checked the same way as the configured currency ({@link Currency#getInstance(String)}, which takes upper case
     * codes only), and a blank code is rejected, not read as missing, so a client that sends {@code ""} by mistake
     * learns of it. A named currency is not checked for a physical currency set here: one without, e.g. GBP, fails
     * each pair's calculation instead.
     *
     * @param currencyCode The code from the input, e.g. {@code "EUR"}; {@code null} when absent.
     *
     * @return The currency.
     *
     * @throws CurrencyOfBlankException When {@code currencyCode} is empty or blank.
     * @throws CurrencyOfUnknownCodeException When {@code currencyCode} is not an ISO 4217 code, e.g. {@code "usd"}.
     * @throws PhysicalSetMap.CheckConfiguredCurrencyNoPhysicalSetException When the input names no currency and the
     * configured one has no physical currency set.
     */
    private Currency currencyOf(final String currencyCode) {
        if (currencyCode == null) {
            return this.configuredCurrency();
        }
        if (currencyCode.isBlank()) {
            throw new CurrencyOfBlankException();
        }
        try {
            return Currency.getInstance(currencyCode);
        }
        catch (final IllegalArgumentException exception) {
            throw new CurrencyOfUnknownCodeException(currencyCode, exception);
        }
    }

    /**
     * Gives the input's input locale: the configured one when the input names none, otherwise the one it names.
     * <p>
     * Checked the same way as the configured locales and the REST API's {@code outputLocale}: a blank tag is
     * rejected, and {@link Locale.Builder#setLanguageTag(String)} rejects an ill-formed one, e.g. {@code "de_DE"},
     * rather than guessing, as {@link Locale#forLanguageTag(String)} or Jackson's own conversion would.
     *
     * @param languageTag The IETF BCP 47 language tag from the input, e.g. {@code "de-DE"}; {@code null} when absent.
     *
     * @return The input locale.
     *
     * @throws InputLocaleOfBlankException When {@code languageTag} is empty or blank.
     * @throws InputLocaleOfIllformedException When {@code languageTag} is not a well-formed language tag.
     */
    private Locale inputLocaleOf(final String languageTag) {
        if (languageTag == null) {
            return this.cashRegisterProperties.getInputLocale();
        }
        if (languageTag.isBlank()) {
            throw new InputLocaleOfBlankException();
        }
        try {
            return new Locale.Builder()
                    .setLanguageTag(languageTag)
                    .build()
                    ;
        }
        catch (final IllformedLocaleException exception) {
            throw new InputLocaleOfIllformedException(languageTag, exception);
        }
    }

    /**
     * The configured currency, for an input that names none, after checking that it has a physical currency set.
     *
     * @return The configured currency.
     *
     * @throws PhysicalSetMap.CheckConfiguredCurrencyNoPhysicalSetException When it has no physical currency set.
     * @see PhysicalSetMap#checkConfiguredCurrency(Currency)
     */
    private Currency configuredCurrency() {
        final Currency currency = this.cashRegisterProperties.getCurrency();
        this.physicalSetMap.checkConfiguredCurrency(currency);
        return currency;
    }

    /**
     * Parses one owed and tendered pair.
     * <p>
     * A pair that cannot be parsed gives an intentionally invalid args (see
     * {@link CalculateChangeArgs#createIntentionallyInvalidArgs()}) carrying the reasons, instead of failing the
     * whole input; its result then shows these as errors. E.g. {@code {"owed": "abc", "tendered": "2.00"}} gives
     * a {@link ParseOwedAndTenderedOwedException}, caused by the number parser's exception. Both values are tried,
     * so one pair can carry both an owed and a tendered exception. A missing value is parsed as {@code null}, which
     * the currency value builder rejects.
     *
     * @param owedAndTendered The owed and tendered pair; {@code null} for a JSON {@code null} in the list.
     * @param currency The currency of both values.
     * @param inputLocale The locale to read both values in.
     *
     * @return A {@link CalculateChangeArgs} object built from the parameters, or an intentionally invalid one.
     *
     * @see #toArgsList(CalculateChangeArgs.InputModel)
     */
    private CalculateChangeArgs parseOwedAndTendered(
            final CalculateChangeArgs.InputModel.OwedAndTendered owedAndTendered,
            final Currency currency,
            final Locale inputLocale) {
        if (owedAndTendered == null) {
            final CalculateChangeArgs invalidArgs = CalculateChangeArgs.createIntentionallyInvalidArgs();
            invalidArgs.addInputArgsException(new ParseOwedAndTenderedNullException());
            return invalidArgs;
        }

        final List<Throwable> exceptions = new ExceptionList();
        final CurrencyValue owed = parseValue(
                owedAndTendered.getOwed(),
                currency,
                inputLocale,
                exceptions,
                ParseOwedAndTenderedOwedException::new,
                ParseOwedAndTenderedOwedFailureException::new);
        final CurrencyValue tendered = parseValue(
                owedAndTendered.getTendered(),
                currency,
                inputLocale,
                exceptions,
                ParseOwedAndTenderedTenderedException::new,
                ParseOwedAndTenderedTenderedFailureException::new);

        if (! exceptions.isEmpty()) {
            final CalculateChangeArgs invalidArgs = CalculateChangeArgs.createIntentionallyInvalidArgs();
            exceptions.forEach(invalidArgs::addInputArgsException);
            return invalidArgs;
        }
        final CalculateChangeArgs args = CalculateChangeArgs.builder()
                .owed(owed)
                .tendered(tendered)
                .build()
                ;
        return args;
    }

    /**
     * Parses one value of a pair, the owed or the tendered, adding the reason it cannot be parsed to the list.
     * <p>
     * Why the exceptions come as factories: owed and tendered are parsed the same way, but each has its own exception
     * class, so the result says which value was wrong; and each reason is split by cause, a value the user wrote
     * wrongly (invalid input) or a failure that is not theirs (see {@link InvalidInputExceptionBase}).
     *
     * @param amount The amount as written, e.g. {@code "4.35"}; {@code null} when the pair has none.
     * @param currency The currency of the value.
     * @param inputLocale The locale to read the amount in.
     * @param exceptions Where the reason is added.
     * @param invalidInputException Wraps an invalid input reason, e.g. in a {@link ParseOwedAndTenderedOwedException}
     * for the owed value.
     * @param failureException Wraps any other failure, e.g. in a {@link ParseOwedAndTenderedOwedFailureException} for
     * the owed value.
     *
     * @return The value; {@code null} when it cannot be parsed.
     */
    private static CurrencyValue parseValue(
            final String amount,
            final Currency currency,
            final Locale inputLocale,
            final List<Throwable> exceptions,
            final Function<Throwable, InvalidInputExceptionBase> invalidInputException,
            final Function<Throwable, CashRegisterExceptionBase> failureException) {
        try {
            return CurrencyValue.builder()
                    .currencyAndBigDecimalString(currency, amount, inputLocale)
                    .build()
                    ;
        }
        catch (final InvalidInputExceptionBase exception) {
            exceptions.add(invalidInputException.apply(exception));
        }
        catch (final RuntimeException exception) {
            exceptions.add(failureException.apply(exception));
        }
        return null;
    }

    /**
     * Thrown by {@link #parseImpl(InputStream)} when the stream is {@code null}.
     */
    public static final class ParseInputStreamNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ParseInputStreamNullException() {
            super("input stream must not be null");
        }
    }

    /**
     * Thrown by {@link #parseImpl(InputStream)} when the input cannot be read as an input model, e.g. it is not JSON,
     * or it is larger than the byte limit.
     * <p>
     * Accepted imprecision: Jackson's {@code InvalidDefinitionException}, which means the input model class itself is
     * wrong (a programming error), is a {@link JacksonException} too, so it also counts as invalid input; it cannot
     * happen with the current model. Likewise, a failure to close the stream counts as invalid input, whether
     * Jackson's own close at the end of the read reports it (a {@link JacksonException}) or this parser's close does
     * (an {@link IOException}).
     */
    public static final class ParseInputStreamIOException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        ParseInputStreamIOException(final Throwable cause) {
            super("could not map value to input model", cause);
        }
    }

    /**
     * Thrown by {@link #parseImpl(InputStream)} when the JSON is read but the input model is wrong as a whole; the
     * cause says how, e.g. {@link ToArgsListNoListException}.
     */
    public static final class ParseInputStreamInvalidInputException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        ParseInputStreamInvalidInputException(final Throwable cause) {
            super("the input model is not valid", cause);
        }
    }

    /**
     * Thrown by {@link #parseImpl(InputStream)} when the parse fails for a reason that is not invalid input, e.g. the
     * configured currency has no physical currency set.
     */
    public static final class ParseInputStreamOtherException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ParseInputStreamOtherException(final Throwable cause) {
            super("could not parse input model", cause);
        }
    }

    /**
     * Thrown by {@link #toArgsList(CalculateChangeArgs.InputModel)} when the input is the JSON {@code null}.
     */
    static final class ToArgsListNullException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        ToArgsListNullException() {
            super("the input is null, not an input model object");
        }
    }

    /**
     * Thrown by {@link #toArgsList(CalculateChangeArgs.InputModel)} when the input has no {@code owedAndTenderedList}.
     */
    static final class ToArgsListNoListException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        ToArgsListNoListException() {
            super("the input has no owedAndTenderedList");
        }
    }

    /**
     * Thrown by {@link #toArgsList(CalculateChangeArgs.InputModel)} when the input has more pairs than
     * {@link CashRegisterProperties#getMaxInputRows()}.
     */
    static final class ToArgsListTooManyRowsException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        ToArgsListTooManyRowsException(final BigInteger rows, final BigInteger maxInputRows) {
            super("the input has " + rows + " owed and tendered pairs; the most allowed is " + maxInputRows
                    + "; see the " + CashRegisterProperties.MAX_INPUT_ROWS_PROPERTY_NAME + " property");
        }
    }

    /**
     * Thrown by {@link #currencyOf(String)} when the input's {@code currency} is given but empty or blank. Invalid
     * input: the input can leave it out to use the configured currency.
     */
    static final class CurrencyOfBlankException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        CurrencyOfBlankException() {
            super("the input's currency must not be blank; leave it out to use the configured one");
        }
    }

    /**
     * Thrown by {@link #currencyOf(String)} when the input's {@code currency} is not an ISO 4217 currency code, e.g.
     * {@code "XYZ"} or {@code "usd"}. Invalid input.
     */
    static final class CurrencyOfUnknownCodeException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        CurrencyOfUnknownCodeException(final String currencyCode, final IllegalArgumentException cause) {
            super("the input's currency is not an ISO 4217 currency code, e.g. USD: " + currencyCode, cause);
        }
    }

    /**
     * Thrown by {@link #inputLocaleOf(String)} when the input's {@code inputLocale} is given but empty or blank.
     * Invalid input: the input can leave it out to use the configured input locale.
     */
    static final class InputLocaleOfBlankException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        InputLocaleOfBlankException() {
            super("the input's inputLocale must not be blank; leave it out to use the configured one");
        }
    }

    /**
     * Thrown by {@link #inputLocaleOf(String)} when the input's {@code inputLocale} is not a well-formed IETF BCP 47
     * language tag, e.g. {@code "de_DE"}. Invalid input.
     */
    static final class InputLocaleOfIllformedException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        InputLocaleOfIllformedException(final String languageTag, final IllformedLocaleException cause) {
            super("the input's inputLocale is not a well-formed IETF BCP 47 language tag, e.g. en-US: " + languageTag,
                    cause);
        }
    }

    /**
     * Recorded by {@link #parseOwedAndTendered(CalculateChangeArgs.InputModel.OwedAndTendered, Currency, Locale)}
     * when a pair is the JSON {@code null}.
     */
    static final class ParseOwedAndTenderedNullException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        ParseOwedAndTenderedNullException() {
            super("the owed and tendered pair is null");
        }
    }

    /**
     * Recorded by {@link #parseOwedAndTendered(CalculateChangeArgs.InputModel.OwedAndTendered, Currency, Locale)}
     * when the owed value is not a valid amount, e.g. {@code "abc"}.
     */
    static final class ParseOwedAndTenderedOwedException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        ParseOwedAndTenderedOwedException(final Throwable cause) {
            super("could not parse the owed value", cause);
        }
    }

    /**
     * Recorded by {@link #parseOwedAndTendered(CalculateChangeArgs.InputModel.OwedAndTendered, Currency, Locale)}
     * when the owed value could not be parsed for a reason that is not invalid input: a programming error, e.g. a
     * {@code null} currency or locale reaching the parse. The parser always passes both, so this guards against a bug,
     * not a bad amount. The invalid input counterpart is {@link ParseOwedAndTenderedOwedException}.
     */
    static final class ParseOwedAndTenderedOwedFailureException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ParseOwedAndTenderedOwedFailureException(final Throwable cause) {
            super("failed to parse the owed value", cause);
        }
    }

    /**
     * Recorded by {@link #parseOwedAndTendered(CalculateChangeArgs.InputModel.OwedAndTendered, Currency, Locale)}
     * when the tendered value is not a valid amount, e.g. {@code "abc"}.
     */
    static final class ParseOwedAndTenderedTenderedException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        ParseOwedAndTenderedTenderedException(final Throwable cause) {
            super("could not parse the tendered value", cause);
        }
    }

    /**
     * Recorded by {@link #parseOwedAndTendered(CalculateChangeArgs.InputModel.OwedAndTendered, Currency, Locale)}
     * when the tendered value could not be parsed for a reason that is not invalid input; see
     * {@link ParseOwedAndTenderedOwedFailureException}.
     */
    static final class ParseOwedAndTenderedTenderedFailureException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ParseOwedAndTenderedTenderedFailureException(final Throwable cause) {
            super("failed to parse the tendered value", cause);
        }
    }
}
