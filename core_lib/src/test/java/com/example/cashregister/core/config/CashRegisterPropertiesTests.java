package com.example.cashregister.core.config;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.physical.PhysicalSetMap;
import com.example.cashregister.core.shared.properties.SystemPropertyOverride;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigInteger;
import java.util.Currency;
import java.util.Locale;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsNull.nullValue;
import static org.hamcrest.core.StringContains.containsString;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link CashRegisterProperties}: the limits, currency and locales, including bad values and the
 * setters.
 * Runs in the Spring context from {@link TestConfig}; System property overrides are removed after each test.
 */
@SpringBootTest(classes = TestConfig.class)
public class CashRegisterPropertiesTests {
    /**
     * A currency code that no {@link Currency} can have: ISO 4217 codes are three letters, this one is ten. A fixed
     * code, rather than a random one checked against {@link Currency#getAvailableCurrencies()}, needs no retry loop.
     */
    private static final String BAD_CURRENCY_CODE = "NOCURRENCY";
    /**
     * A language tag that is not well-formed: a BCP 47 subtag has at most 8 letters, this one has 30. Fixed, for the
     * same reason as {@link #BAD_CURRENCY_CODE}.
     */
    private static final String BAD_LANGUAGE_TAG = "abcdefghijklmnopqrstuvwxyzabcd";

    @Autowired
    private CashRegisterProperties cashRegisterProperties;
    @Autowired
    private CashRegisterProperties.CashRegisterPropertiesFile cashRegisterPropertiesFile;

    /**
     * Removes the System property overrides a test set, so later tests see the {@code cash_register.properties}
     * defaults.
     */
    @AfterEach
    public void after() {
        this.cashRegisterPropertiesFile.removeSystemPropertiesOverrides();
    }

    /**
     * The default limit in {@code cash_register.properties} (core_lib/src/main/resources; the tests have no copy of
     * their own), 10,000,000 minor units.
     */
    @Test
    public void getMaxTenderedUnits_test() {
        final BigInteger maxTenderedUnits = this.cashRegisterProperties.getMaxTenderedUnits();
        MatcherAssert.assertThat(maxTenderedUnits, equalTo(BigInteger.valueOf(10_000_000L)));
    }

    /**
     * A System property override replaces the file's limit.
     */
    @Test
    public void getMaxTenderedUnits_override_test() {
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.MAX_TENDERED_UNITS_PROPERTY_NAME, "500", this.cashRegisterProperties::reload)) {
            final BigInteger maxTenderedUnits = this.cashRegisterProperties.getMaxTenderedUnits();
            MatcherAssert.assertThat(maxTenderedUnits, equalTo(BigInteger.valueOf(500L)));
        }
    }

    /**
     * A limit that is not a whole number, e.g. "1.5", is rejected.
     */
    @Test
    public void getMaxTenderedUnits_PositiveWholeNumberParseException_test() {
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.MAX_TENDERED_UNITS_PROPERTY_NAME, "1.5", this.cashRegisterProperties::reload)) {
            assertThrows(CashRegisterProperties.PositiveWholeNumberParseException.class, () -> {
                this.cashRegisterProperties.getMaxTenderedUnits();
            });
        }
    }

    /**
     * A limit above {@code Integer.MAX_VALUE} is rejected, since a change that large could need more pieces of one kind
     * than a multiset can count; the limit itself is accepted. The message names the property and the value.
     */
    @Test
    public void getMaxTenderedUnits_GetMaxTenderedUnitsTooLargeException_test() {
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.MAX_TENDERED_UNITS_PROPERTY_NAME,
                "2147483647",
                this.cashRegisterProperties::reload)) {
            MatcherAssert.assertThat(
                    this.cashRegisterProperties.getMaxTenderedUnits(),
                    equalTo(BigInteger.valueOf(Integer.MAX_VALUE)));
        }

        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.MAX_TENDERED_UNITS_PROPERTY_NAME,
                "2147483648",
                this.cashRegisterProperties::reload)) {
            final CashRegisterProperties.GetMaxTenderedUnitsTooLargeException exception = assertThrows(
                    CashRegisterProperties.GetMaxTenderedUnitsTooLargeException.class, () -> {
                        this.cashRegisterProperties.getMaxTenderedUnits();
                    });
            MatcherAssert.assertThat(
                    exception.getMessage(),
                    containsString(CashRegisterProperties.MAX_TENDERED_UNITS_PROPERTY_NAME + "=2147483648"));
        }
    }

    /**
     * Whitespace around a value is stripped, whether the value comes from the file or from a System property override:
     * {@code Properties.load} keeps the whitespace after a value in the file, which an editor does not show. The test
     * uses overrides, so {@code "EUR "} and {@code "500\t"} (a tab) are read as EUR and 500.
     */
    @Test
    public void getters_valueWithWhitespace_stripped_test() {
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.CURRENCY_PROPERTY_NAME, "EUR ", this.cashRegisterProperties::reload);
             final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.MAX_INPUT_ROWS_PROPERTY_NAME, "500\t", this.cashRegisterProperties::reload)) {
            MatcherAssert.assertThat(this.cashRegisterProperties.getCurrency(), equalTo(Currency.getInstance("EUR")));
            MatcherAssert.assertThat(this.cashRegisterProperties.getMaxInputRows(), equalTo(BigInteger.valueOf(500L)));
        }
    }

    /**
     * A zero limit is rejected, since it would reject every input.
     */
    @Test
    public void getMaxTenderedUnits_PositiveWholeNumberNonPositiveException_test() {
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.MAX_TENDERED_UNITS_PROPERTY_NAME, "0", this.cashRegisterProperties::reload)) {
            assertThrows(CashRegisterProperties.PositiveWholeNumberNonPositiveException.class, () -> {
                this.cashRegisterProperties.getMaxTenderedUnits();
            });
        }
    }

    /**
     * The setters change this bean only, not the JVM System properties.
     */
    @Test
    public void setters_doNotSetSystemProperties_test() {
        this.cashRegisterProperties.setCurrencyCode("EUR");
        this.cashRegisterProperties.setInputLocaleLanguageTag("fr-FR");
        this.cashRegisterProperties.setOutputLocaleLanguageTag("de-DE");
        MatcherAssert.assertThat(this.cashRegisterProperties.getOutputLocale(), equalTo(Locale.GERMANY));
        MatcherAssert.assertThat(System.getProperty(CashRegisterProperties.CURRENCY_PROPERTY_NAME), nullValue());
        MatcherAssert.assertThat(System.getProperty(CashRegisterProperties.INPUT_LOCALE_LANGUAGE_TAG_PROPERTY_NAME), nullValue());
        MatcherAssert.assertThat(System.getProperty(CashRegisterProperties.OUTPUT_LOCALE_LANGUAGE_TAG_PROPERTY_NAME), nullValue());
    }

    /**
     * Without reload, a System property set after startup is not read.
     */
    @Test
    public void systemPropertySetLater_notReadUntilReload_test() {
        /* no reload on set, which is what this test checks; the override still clears the property afterwards */
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.MAX_TENDERED_UNITS_PROPERTY_NAME, "500", () -> {
                })) {
            MatcherAssert.assertThat(
                    this.cashRegisterProperties.getMaxTenderedUnits(),
                    equalTo(BigInteger.valueOf(10_000_000L)));
        }
    }

    /**
     * The default input limits in {@code cash_register.properties} (core_lib/src/main/resources): 1 MiB and 10,000
     * rows.
     */
    @Test
    public void getMaxInputBytesAndRows_test() {
        final BigInteger maxInputBytes = this.cashRegisterProperties.getMaxInputBytes();
        final BigInteger maxInputRows = this.cashRegisterProperties.getMaxInputRows();
        MatcherAssert.assertThat(maxInputBytes, equalTo(BigInteger.valueOf(1_048_576L)));
        MatcherAssert.assertThat(maxInputRows, equalTo(BigInteger.valueOf(10_000L)));
    }

    /**
     * The currency is the one {@code cash_register.properties} (core_lib/src/main/resources) configures: USD.
     */
    @Test
    public void getCurrency_test() {
        final Currency currency = this.cashRegisterProperties.getCurrency();
        MatcherAssert.assertThat(currency, equalTo(Currency.getInstance("USD")));
    }

    /**
     * A valid currency code without a physical currency set, e.g. {@link CurrencyValue#INVALID_CURRENCY} (XXX), is
     * accepted here: this class checks the code only, and {@link PhysicalSetMap#checkConfiguredCurrency(Currency)}
     * checks the set where the currency is used.
     */
    @Test
    public void getCurrency_validCodeWithoutPhysicalSet_test() {
        final String currencyCode = CurrencyValue.INVALID_CURRENCY.toString();
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.CURRENCY_PROPERTY_NAME, currencyCode, this.cashRegisterProperties::reload)) {
            MatcherAssert.assertThat(
                    this.cashRegisterProperties.getCurrency(),
                    equalTo(CurrencyValue.INVALID_CURRENCY));
        }
    }

    /**
     * A currency code that no {@link Currency} has is rejected with
     * {@link CashRegisterProperties.CurrencyOfInvalidCodeException}, whose message names the code and the
     * property.
     */
    @Test
    public void getCurrency_CurrencyOfInvalidCodeException_test() {
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.CURRENCY_PROPERTY_NAME,
                BAD_CURRENCY_CODE,
                this.cashRegisterProperties::reload)) {
            final CashRegisterProperties.CurrencyOfInvalidCodeException exception = assertThrows(
                    CashRegisterProperties.CurrencyOfInvalidCodeException.class, () -> {
                        this.cashRegisterProperties.getCurrency();
                    });
            MatcherAssert.assertThat(exception.getMessage(), containsString(BAD_CURRENCY_CODE));
            MatcherAssert.assertThat(
                    exception.getMessage(),
                    containsString(CashRegisterProperties.CURRENCY_PROPERTY_NAME));
        }
    }

    /**
     * Setting a bad currency code throws
     * {@link CashRegisterProperties.CurrencyOfInvalidCodeException} and leaves both the current currency and the
     * stored property value unchanged.
     */
    @Test
    public void setCurrencyCode_CurrencyOfInvalidCodeException_test() {
        assertThrows(CashRegisterProperties.CurrencyOfInvalidCodeException.class, () -> {
            final String badCurrencyCode = BAD_CURRENCY_CODE;
            final Currency beforeTestCurrency = this.cashRegisterProperties.getCurrency();
            final String beforeTestPropertyValue = this.cashRegisterPropertiesFile.getCurrencyCode();
            try {
                this.cashRegisterProperties.setCurrencyCode(badCurrencyCode);
            }
            catch (final CashRegisterProperties.CurrencyOfInvalidCodeException exception) {
                final Currency afterExceptionCurrency = this.cashRegisterProperties.getCurrency();
                final String afterExceptionPropertyValue = this.cashRegisterPropertiesFile.getCurrencyCode();
                MatcherAssert.assertThat(beforeTestCurrency, equalTo(afterExceptionCurrency));
                MatcherAssert.assertThat(beforeTestPropertyValue, equalTo(afterExceptionPropertyValue));
                throw exception;
            }
        });
    }

    /**
     * The output locale is the one {@code cash_register.properties} (core_lib/src/main/resources) configures: en-US.
     */
    @Test
    public void getOutputLocale_test() {
        final Locale locale = this.cashRegisterProperties.getOutputLocale();
        MatcherAssert.assertThat(locale, equalTo(Locale.US));
    }

    /**
     * The input locale is the one {@code cash_register.properties} (core_lib/src/main/resources) configures: en-US.
     */
    @Test
    public void getInputLocale_test() {
        final Locale locale = this.cashRegisterProperties.getInputLocale();
        MatcherAssert.assertThat(locale, equalTo(Locale.US));
    }

    /**
     * Setting a bad input language tag throws {@link CashRegisterProperties.InputLocaleOfMalformedLanguageTagException}
     * and leaves both the input locale and the stored property value unchanged.
     */
    @Test
    public void setInputLocaleLanguageTag_InputLocaleOfMalformedLanguageTagException_test() {
        assertThrows(CashRegisterProperties.InputLocaleOfMalformedLanguageTagException.class, () -> {
            final String badLanguageTag = BAD_LANGUAGE_TAG;
            final Locale beforeTestInputLocale = this.cashRegisterProperties.getInputLocale();
            final String beforeTestPropertyValue = this.cashRegisterPropertiesFile.getInputLocaleLanguageTag();

            try {
                this.cashRegisterProperties.setInputLocaleLanguageTag(badLanguageTag);
            }
            catch (final CashRegisterProperties.InputLocaleOfMalformedLanguageTagException exception) {
                final Locale afterExceptionInputLocale = this.cashRegisterProperties.getInputLocale();
                final String afterExceptionPropertyValue = this.cashRegisterPropertiesFile.getInputLocaleLanguageTag();
                MatcherAssert.assertThat(beforeTestInputLocale, equalTo(afterExceptionInputLocale));
                MatcherAssert.assertThat(beforeTestPropertyValue, equalTo(afterExceptionPropertyValue));
                throw exception;
            }
        });
    }

    /**
     * Setting a bad output language tag throws
     * {@link CashRegisterProperties.OutputLocaleOfMalformedLanguageTagException} and leaves both the output locale and
     * the stored property value unchanged.
     */
    @Test
    public void setOutputLocaleLanguageTag_OutputLocaleOfMalformedLanguageTagException_test() {
        assertThrows(CashRegisterProperties.OutputLocaleOfMalformedLanguageTagException.class, () -> {
            final String badLanguageTag = BAD_LANGUAGE_TAG;
            final Locale beforeTestOutputLocale = this.cashRegisterProperties.getOutputLocale();
            final String beforeTestPropertyValue = this.cashRegisterPropertiesFile.getOutputLocaleLanguageTag();

            try {
                this.cashRegisterProperties.setOutputLocaleLanguageTag(badLanguageTag);
            }
            catch (final CashRegisterProperties.OutputLocaleOfMalformedLanguageTagException exception) {
                final Locale afterExceptionOutputLocale = this.cashRegisterProperties.getOutputLocale();
                final String afterExceptionPropertyValue = this.cashRegisterPropertiesFile.getOutputLocaleLanguageTag();
                MatcherAssert.assertThat(beforeTestOutputLocale, equalTo(afterExceptionOutputLocale));
                MatcherAssert.assertThat(beforeTestPropertyValue, equalTo(afterExceptionPropertyValue));
                throw exception;
            }
        });
    }

    /**
     * A {@code null}, empty, or whitespace input language tag is rejected with
     * {@link CashRegisterProperties.InputLocaleOfBlankLanguageTagException}, and the stored value is unchanged; without
     * the check, {@link Locale.Builder} would still fail ("Empty subtag" for an empty tag, "Invalid subtag" for a space
     * or a tab, a {@link NullPointerException} for {@code null}), but the failure would be reported as a malformed tag
     * ({@link CashRegisterProperties.InputLocaleOfMalformedLanguageTagException}) rather than a blank or missing one.
     *
     * @param languageTag The blank tag.
     */
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    public void setInputLocaleLanguageTag_blank_InputLocaleOfBlankLanguageTagException_test(final String languageTag) {
        final String beforeTestPropertyValue = this.cashRegisterPropertiesFile.getInputLocaleLanguageTag();

        assertThrows(CashRegisterProperties.InputLocaleOfBlankLanguageTagException.class, () -> {
            this.cashRegisterProperties.setInputLocaleLanguageTag(languageTag);
        });

        final String afterExceptionPropertyValue = this.cashRegisterPropertiesFile.getInputLocaleLanguageTag();
        MatcherAssert.assertThat(afterExceptionPropertyValue, equalTo(beforeTestPropertyValue));
    }

    /**
     * Per {@link #setInputLocaleLanguageTag_blank_InputLocaleOfBlankLanguageTagException_test(String)}, for the output
     * locale.
     *
     * @param languageTag The blank tag.
     */
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    public void setOutputLocaleLanguageTag_blank_OutputLocaleOfBlankLanguageTagException_test(
            final String languageTag) {
        final String beforeTestPropertyValue = this.cashRegisterPropertiesFile.getOutputLocaleLanguageTag();

        assertThrows(CashRegisterProperties.OutputLocaleOfBlankLanguageTagException.class, () -> {
            this.cashRegisterProperties.setOutputLocaleLanguageTag(languageTag);
        });

        final String afterExceptionPropertyValue = this.cashRegisterPropertiesFile.getOutputLocaleLanguageTag();
        MatcherAssert.assertThat(afterExceptionPropertyValue, equalTo(beforeTestPropertyValue));
    }

    /**
     * Setting a currency code returns the matching {@link Currency}; e.g. {@code "EUR"} gives the euro.
     */
    @Test
    public void setCurrencyCode_test() {
        final String currencyCode1 = "USD";
        final String currencyCode2 = "EUR";
        final Currency expected1 = Currency.getInstance(currencyCode1);
        final Currency expected2 = Currency.getInstance(currencyCode2);
        final Currency actual1 = this.cashRegisterProperties.setCurrencyCode(currencyCode1);
        final Currency actual2 = this.cashRegisterProperties.setCurrencyCode(currencyCode2);
        MatcherAssert.assertThat(actual1, equalTo(expected1));
        MatcherAssert.assertThat(actual2, equalTo(expected2));
    }

    /**
     * Setting an input language tag returns the matching {@link Locale}; e.g. {@code "en-US"} and the Hebrew tag with
     * calendar and time zone extensions.
     */
    @Test
    public void setInputLocaleLanguageTag_test() {
        final String tag1 = "en-US";
        final String tag2 = "he-IL-u-ca-hebrew-tz-jeruslm";
        final Locale expected1 = Locale.forLanguageTag(tag1);
        final Locale expected2 = Locale.forLanguageTag(tag2);
        final Locale actual1 = this.cashRegisterProperties.setInputLocaleLanguageTag(tag1);
        final Locale actual2 = this.cashRegisterProperties.setInputLocaleLanguageTag(tag2);
        MatcherAssert.assertThat(actual1, equalTo(expected1));
        MatcherAssert.assertThat(actual2, equalTo(expected2));
    }

    /**
     * Setting an output language tag returns the matching {@link Locale}; e.g. {@code "en-US"} and the Hebrew tag with
     * calendar and time zone extensions.
     */
    @Test
    public void setOutputLocaleLanguageTag_test() {
        final String tag1 = "en-US";
        final String tag2 = "he-IL-u-ca-hebrew-tz-jeruslm";
        final Locale expected1 = Locale.forLanguageTag(tag1);
        final Locale expected2 = Locale.forLanguageTag(tag2);
        final Locale actual1 = this.cashRegisterProperties.setOutputLocaleLanguageTag(tag1);
        final Locale actual2 = this.cashRegisterProperties.setOutputLocaleLanguageTag(tag2);
        MatcherAssert.assertThat(actual1, equalTo(expected1));
        MatcherAssert.assertThat(actual2, equalTo(expected2));
    }
}
