package com.example.cashregister.core.input;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.UnitValue;
import com.example.cashregister.core.physical.PhysicalSetMap;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import com.example.cashregister.core.shared.io.ByteLimitInputStream;
import com.example.cashregister.core.shared.math.BigDecimalUtils;
import com.example.cashregister.core.shared.properties.SystemPropertyOverride;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Currency;
import java.util.List;

import static org.hamcrest.collection.ArrayMatching.arrayContaining;
import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.hamcrest.collection.IsEmptyCollection.empty;
import static org.hamcrest.collection.IsIterableContainingInOrder.contains;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.IsNot.not;
import static org.hamcrest.core.IsSame.sameInstance;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

/**
 * Tests {@link JsonInputParser}, which parses the JSON input model into
 * {@link CalculateChangeArgs}: bad pairs, defaults from the settings, and the row and byte limits.
 */
@SpringBootTest(classes = TestConfig.class)
public class JsonInputParserTests {
    @Autowired
    private JsonInputParser jsonInputParser;
    @Autowired
    private CashRegisterProperties cashRegisterProperties;

    /**
     * Removes the limit overrides the tests set.
     */
    @AfterEach
    public void after() {
        this.cashRegisterProperties.removeSystemPropertiesOverrides();
    }

    /**
     * A null input stream is rejected with {@link JsonInputParser.ParseInputStreamNullException}.
     */
    @Test
    public void parse_ParseInputStreamNullException_test() {
        assertThrows(JsonInputParser.ParseInputStreamNullException.class, () -> {
            this.jsonInputParser.parse(null);
        });
    }

    /**
     * An empty stream fails with {@link JsonInputParser.ParseInputStreamIOException}: Jackson finds no content to map.
     * Closing the stream first changes nothing, since closing a {@link ByteArrayInputStream} has no effect, so it is
     * the 0 bytes, not the close, that make the read fail.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void parse_closedStream_ParseInputStreamIOException_test() throws IOException {
        assertThrows(JsonInputParser.ParseInputStreamIOException.class, () -> {
            final InputStream inputStream = new ByteArrayInputStream(new byte[0]);
            inputStream.close();
            this.jsonInputParser.parse(inputStream);
        });
    }

    /**
     * USD has 2 decimals, so neither the fixture's owed {@code "3.501"} nor its tendered {@code "1.001"} can be parsed;
     * that pair becomes an intentionally invalid args carrying both reasons, instead of failing the whole input.
     */
    @Test
    public void parse_unparseablePair_invalidArgs_test() {
        final InputStream inputStream = this.getClass().getResourceAsStream(
                "/com/example/cashregister/core/input/input_sets/non_parsable_input_model.json");
        final List<CalculateChangeArgs> argsList = this.jsonInputParser.parse(inputStream);
        MatcherAssert.assertThat(argsList, hasSize(1));
        MatcherAssert.assertThat(exceptionClasses(argsList.get(0)), contains(
                CalculateChangeArgs.IntentionallyInvalidArgsException.class,
                JsonInputParser.ParseOwedAndTenderedOwedException.class,
                JsonInputParser.ParseOwedAndTenderedTenderedException.class));
    }

    /**
     * Bad pairs become intentionally invalid args, in their place, and the good pair is still parsed: a JSON null, an
     * unparseable owed value (its cause is the number parser's exception), and a missing tendered value.
     */
    @Test
    public void parse_badPairs_keepOrder_test() {
        final List<CalculateChangeArgs> argsList = this.jsonInputParser.parse(json("""
                {"currency": "USD", "inputLocale": "en-US", "owedAndTenderedList": [
                    null,
                    {"owed": "abc", "tendered": "2.00"},
                    {"owed": "1.00"},
                    {"owed": "1.00", "tendered": "2.00"}
                ]}"""));
        MatcherAssert.assertThat(argsList, hasSize(4));
        MatcherAssert.assertThat(exceptionClasses(argsList.get(0)), contains(
                CalculateChangeArgs.IntentionallyInvalidArgsException.class,
                JsonInputParser.ParseOwedAndTenderedNullException.class));
        MatcherAssert.assertThat(exceptionClasses(argsList.get(1)), contains(
                CalculateChangeArgs.IntentionallyInvalidArgsException.class,
                JsonInputParser.ParseOwedAndTenderedOwedException.class));
        MatcherAssert.assertThat(
                argsList.get(1).getInputArgsExceptionList().get(1).getCause(),
                instanceOf(BigDecimalUtils.ValueOfNotParseableException.class));
        MatcherAssert.assertThat(exceptionClasses(argsList.get(2)), contains(
                CalculateChangeArgs.IntentionallyInvalidArgsException.class,
                JsonInputParser.ParseOwedAndTenderedTenderedException.class));
        MatcherAssert.assertThat(argsList.get(3).getInputArgsExceptionList(), empty());
        MatcherAssert.assertThat(argsList.get(3).getTendered().getUnitValue(), equalTo(UnitValue.valueOf(200)));
    }

    /**
     * Without a currency and an input locale, the configured ones are used, as for text input: here EUR and fr-FR.
     */
    @Test
    public void parse_noCurrencyOrLocale_usesSettings_test() {
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.CURRENCY_PROPERTY_NAME, "EUR", this.cashRegisterProperties::reload);
             final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.INPUT_LOCALE_LANGUAGE_TAG_PROPERTY_NAME,
                "fr-FR",
                this.cashRegisterProperties::reload)) {
            final List<CalculateChangeArgs> argsList = this.jsonInputParser.parse(json("""
                    {"owedAndTenderedList": [{"owed": "3,00", "tendered": "5,50"}]}"""));
            final CurrencyValue tendered = argsList.get(0).getTendered();
            MatcherAssert.assertThat(tendered.getCurrency(), equalTo(Currency.getInstance("EUR")));
            MatcherAssert.assertThat(tendered.getUnitValue(), equalTo(UnitValue.valueOf(550)));
        }
    }

    /**
     * A currency and input locale given in the input win over the configured ones, here USD and en-US.
     */
    @Test
    public void parse_givenCurrencyAndLocale_winOverSettings_test() {
        final List<CalculateChangeArgs> argsList = this.jsonInputParser.parse(json("""
                {"currency": "JPY", "inputLocale": "de-DE", "owedAndTenderedList": [
                    {"owed": "1.000", "tendered": "2.000"}
                ]}"""));
        final CurrencyValue tendered = argsList.get(0).getTendered();
        MatcherAssert.assertThat(tendered.getCurrency(), equalTo(Currency.getInstance("JPY")));
        MatcherAssert.assertThat(tendered.getUnitValue(), equalTo(UnitValue.valueOf(2000)));
    }

    /**
     * An empty list is no error; it gives no results.
     */
    @Test
    public void parse_emptyList_test() {
        final List<CalculateChangeArgs> argsList = this.jsonInputParser.parse(json("""
                {"owedAndTenderedList": []}"""));
        MatcherAssert.assertThat(argsList, empty());
    }

    /**
     * Without a list there is nothing to calculate; reported as invalid input, not as a {@link NullPointerException}.
     */
    @Test
    public void parse_ToArgsListNoListException_test() {
        final JsonInputParser.ParseInputStreamInvalidInputException exception = assertThrows(
                JsonInputParser.ParseInputStreamInvalidInputException.class, () -> {
                    this.jsonInputParser.parse(json("""
                            {"currency": "USD", "inputLocale": "en-US"}"""));
                });
        MatcherAssert.assertThat(exception.getCause(),
                instanceOf(JsonInputParser.ToArgsListNoListException.class));
    }

    /**
     * The JSON {@code null} is not an input model; reported as invalid input, not as a {@link NullPointerException}.
     */
    @Test
    public void parse_ToArgsListNullException_test() {
        final JsonInputParser.ParseInputStreamInvalidInputException exception = assertThrows(
                JsonInputParser.ParseInputStreamInvalidInputException.class, () -> {
                    this.jsonInputParser.parse(json("null"));
                });
        MatcherAssert.assertThat(exception.getCause(),
                instanceOf(JsonInputParser.ToArgsListNullException.class));
    }

    /**
     * A currency given but blank is rejected for the whole input, not read as missing: the client may have meant one.
     */
    @Test
    public void parse_blankCurrency_CurrencyOfBlankException_test() {
        assertWholeInputRejected("""
                {"currency": " ", "owedAndTenderedList": [{"owed": "1.00", "tendered": "2.00"}]}""",
                JsonInputParser.CurrencyOfBlankException.class);
    }

    /**
     * A currency that is not an ISO 4217 code, here a lower case one, is rejected for the whole input, as
     * {@link Currency#getInstance(String)} rejects it.
     */
    @Test
    public void parse_unknownCurrency_CurrencyOfUnknownCodeException_test() {
        assertWholeInputRejected("""
                {"currency": "usd", "owedAndTenderedList": [{"owed": "1.00", "tendered": "2.00"}]}""",
                JsonInputParser.CurrencyOfUnknownCodeException.class);
    }

    /**
     * An input locale given but empty is rejected for the whole input, not read as the root locale, as Jackson's own
     * conversion would.
     */
    @Test
    public void parse_blankInputLocale_InputLocaleOfBlankException_test() {
        assertWholeInputRejected("""
                {"inputLocale": "", "owedAndTenderedList": [{"owed": "1.00", "tendered": "2.00"}]}""",
                JsonInputParser.InputLocaleOfBlankException.class);
    }

    /**
     * An input locale that is not a well-formed language tag, here {@code de_DE} with an underscore, is rejected for
     * the whole input, not read as de-DE, as Jackson's own conversion would.
     */
    @Test
    public void parse_illformedInputLocale_InputLocaleOfIllformedException_test() {
        assertWholeInputRejected("""
                {"inputLocale": "de_DE", "owedAndTenderedList": [{"owed": "1,00", "tendered": "2,00"}]}""",
                JsonInputParser.InputLocaleOfIllformedException.class);
    }

    /**
     * Asserts that the JSON fails as a whole, as invalid input, for the given reason.
     *
     * @param json The JSON text.
     * @param causeClass The expected reason, the cause of the parse's exception.
     */
    private void assertWholeInputRejected(
            final String json,
            final Class<? extends InvalidInputExceptionBase> causeClass) {
        final JsonInputParser.ParseInputStreamInvalidInputException exception = assertThrows(
                JsonInputParser.ParseInputStreamInvalidInputException.class, () -> {
                    this.jsonInputParser.parse(json(json));
                });
        MatcherAssert.assertThat(exception.getCause(), instanceOf(causeClass));
    }

    /**
     * A UTF-16 file with a byte order mark is rejected as invalid input, although Jackson, given the bytes, would
     * detect and read it: the input is read as strict UTF-8, and the mark Java's UTF-16 encoder writes, {@code FE FF},
     * is never valid UTF-8.
     */
    @Test
    public void parse_utf16_ParseInputStreamIOException_test() {
        final byte[] utf16 = """
                {"owedAndTenderedList": [{"owed": "1.00", "tendered": "2.00"}]}""".getBytes(StandardCharsets.UTF_16);
        final JsonInputParser.ParseInputStreamIOException exception = assertThrows(
                JsonInputParser.ParseInputStreamIOException.class, () -> {
                    this.jsonInputParser.parse(new ByteArrayInputStream(utf16));
                });
        MatcherAssert.assertThat(ExceptionUtils.getRootCause(exception), instanceOf(MalformedInputException.class));
    }

    /**
     * A UTF-8 byte order mark at the start, as e.g. Windows Notepad writes it, is skipped, so the JSON still parses.
     */
    @Test
    public void parse_utf8ByteOrderMark_ignored_test() {
        final List<CalculateChangeArgs> argsList = this.jsonInputParser.parse(json("\uFEFF" + """
                {"owedAndTenderedList": [{"owed": "1.00", "tendered": "2.00"}]}"""));
        MatcherAssert.assertThat(argsList, hasSize(1));
        MatcherAssert.assertThat(argsList.get(0).getTendered().getUnitValue(), equalTo(UnitValue.valueOf(200)));
    }

    /**
     * The given JSON as a stream.
     *
     * @param json The JSON text.
     *
     * @return The stream.
     */
    private static InputStream json(final String json) {
        return new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * The classes of the exceptions of some args, in order, for matching.
     *
     * @param args The args.
     *
     * @return The classes.
     */
    private static List<Class<?>> exceptionClasses(final CalculateChangeArgs args) {
        return args.getInputArgsExceptionList()
                .stream()
                .<Class<?>>map((final Throwable throwable) -> {
                    return throwable.getClass();
                })
                .toList()
                ;
    }

    /**
     * A JSON input model with the given number of owed and tendered pairs.
     *
     * @param rows The number of pairs.
     *
     * @return The JSON, as a stream.
     */
    private static InputStream inputModel(final int rows) {
        final String pair = "{\"owed\": \"4.33\", \"tendered\": \"5.00\"}";
        final String pairs = String.join(",", Collections.nCopies(rows, pair));
        final String json = "{\"currency\": \"USD\", \"inputLocale\": \"en-US\", \"owedAndTenderedList\": ["
                + pairs + "]}";
        return new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Exactly the row limit is parsed.
     */
    @Test
    public void parse_atRowLimit_test() {
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.MAX_INPUT_ROWS_PROPERTY_NAME, "3", this.cashRegisterProperties::reload)) {
            final List<CalculateChangeArgs> argsList = this.jsonInputParser.parse(inputModel(3));
            MatcherAssert.assertThat(argsList, hasSize(3));
        }
    }

    /**
     * One pair over the row limit rejects the whole input.
     */
    @Test
    public void parse_ToArgsListTooManyRowsException_test() {
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.MAX_INPUT_ROWS_PROPERTY_NAME, "3", this.cashRegisterProperties::reload)) {
            final JsonInputParser.ParseInputStreamInvalidInputException exception = assertThrows(
                    JsonInputParser.ParseInputStreamInvalidInputException.class, () -> {
                        this.jsonInputParser.parse(inputModel(4));
                    });
            MatcherAssert.assertThat(exception.getCause(),
                    instanceOf(JsonInputParser.ToArgsListTooManyRowsException.class));
        }
    }

    /**
     * Input over the byte limit fails while it is read, as a read failure caused by
     * {@link ByteLimitInputStream.ByteLimitExceededException}.
     */
    @Test
    public void parse_overByteLimit_test() {
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.MAX_INPUT_BYTES_PROPERTY_NAME, "50", this.cashRegisterProperties::reload)) {
            final JsonInputParser.ParseInputStreamIOException exception = assertThrows(
                    JsonInputParser.ParseInputStreamIOException.class, () -> {
                        this.jsonInputParser.parse(inputModel(3));
                    });
            final Throwable rootCause = ExceptionUtils.getRootCause(exception);
            MatcherAssert.assertThat(rootCause, instanceOf(ByteLimitInputStream.ByteLimitExceededException.class));
        }
    }

    /**
     * A byte limit setting that is not a whole number fails before the stream is parsed; the stream is closed anyway,
     * since {@code parseImpl}, which would close it, never runs. The failure is a configuration error, not invalid
     * input.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void parse_badByteLimitSetting_closesStream_test() throws IOException {
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.MAX_INPUT_BYTES_PROPERTY_NAME, "abc", this.cashRegisterProperties::reload)) {
            final InputStream inputStream = spy(inputModel(1));
            final CashRegisterProperties.PositiveWholeNumberParseException exception = assertThrows(
                    CashRegisterProperties.PositiveWholeNumberParseException.class, () -> {
                        this.jsonInputParser.parse(inputStream);
                    });
            MatcherAssert.assertThat(exception, not(instanceOf(InvalidInputExceptionBase.class)));
            verify(inputStream).close();
        }
    }

    /**
     * When the stream also fails to close after a bad byte limit setting, the setting's failure is still the one
     * thrown, with the close failure added to it as suppressed, as try-with-resources does.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void parse_badByteLimitSettingAndCloseFails_suppressed_test() throws IOException {
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.MAX_INPUT_BYTES_PROPERTY_NAME, "abc", this.cashRegisterProperties::reload)) {
            final InputStream inputStream = spy(inputModel(1));
            final IOException closeFailure = new IOException("close failed");
            doThrow(closeFailure).when(inputStream).close();
            final CashRegisterProperties.PositiveWholeNumberParseException exception = assertThrows(
                    CashRegisterProperties.PositiveWholeNumberParseException.class, () -> {
                        this.jsonInputParser.parse(inputStream);
                    });
            MatcherAssert.assertThat(exception.getSuppressed(), arrayContaining(sameInstance(closeFailure)));
        }
    }

    /**
     * A configured currency with no physical currency set (GBP) is a configuration error, not invalid input, even
     * though the input relies on it by naming no currency.
     */
    @Test
    public void parse_configuredCurrencyWithoutSet_ParseInputStreamOtherException_test() {
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.CURRENCY_PROPERTY_NAME, "GBP", this.cashRegisterProperties::reload)) {
            final JsonInputParser.ParseInputStreamOtherException exception = assertThrows(
                    JsonInputParser.ParseInputStreamOtherException.class,
                    () -> {
                        this.jsonInputParser.parse(json("""
                                {"owedAndTenderedList": [{"owed": "1.00", "tendered": "2.00"}]}"""));
                    });
            MatcherAssert.assertThat(
                    exception.getCause(),
                    instanceOf(PhysicalSetMap.CheckConfiguredCurrencyNoPhysicalSetException.class));
        }
    }
}
