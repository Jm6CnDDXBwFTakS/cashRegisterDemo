package com.example.cashregister.core.config;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.properties.PropertiesUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.util.Currency;
import java.util.Locale;
import java.util.Properties;

/**
 * The settings of {@code cash_register.properties}: the currency, the input and output locales, and the input limits.
 * Each getter checks its value and gives it typed, e.g. {@link #getOutputLocale()} gives a {@link Locale}.
 * <p>
 * The values are read once, when this bean is created: the file first, then any JVM System property of the same name,
 * e.g. {@code -Dcashregister.currency=EUR}; only a property in the file
 * can be overridden (see {@link PropertiesUtils#getProperties(String)}). After that they belong to this bean: a
 * setter such as {@link #setCurrencyCode(String)} changes this bean only, never a System property, and a System
 * property set later is read only by {@link #reload()}. Why: System properties are shared by the whole JVM, so a
 * setter that wrote them would change every other Spring context in it too, e.g. other test contexts.
 * <p>
 * What this hand-written class does that a plain {@code @ConfigurationProperties} binding would not: the settings
 * change at run time (the REPL sets the currency and locales the user chooses), each new value is checked before it
 * is stored, and readers on parallel threads always see a complete set of values (see
 * {@link CashRegisterPropertiesFile}); a value that cannot be used fails when it is read, with an exception that names
 * the setting (the property itself for the currency and the limits, e.g. "the output locale language tag" for a
 * locale); and {@link #reload()} lets a test change a setting through a System property and read it back.
 * <p>
 * A leaf: its only collaborators are its own nested {@link CashRegisterPropertiesFile} and the
 * {@link PropertiesUtils} that file reads through, and neither depends on any component outside that pair, so any
 * component can depend on it without a cycle. It checks each value on its own, e.g. that a currency code is an ISO
 * 4217 code; whether the configured currency also has a physical currency set is checked where it is used, by
 * {@code PhysicalSetMap.checkConfiguredCurrency}.
 */
@Component(CashRegisterProperties.QUALIFIER)
public final class CashRegisterProperties {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.config.CashRegisterProperties";
    /**
     * The resource name of the {@code cash_register.properties} file.
     */
    public static final String PROPERTIES_RESOURCE_NAME = "/cash_register.properties";
    /**
     * The property name for the configured currency.
     *
     * @see #getCurrency()
     */
    public static final String CURRENCY_PROPERTY_NAME =
            "cashregister.currency";
    /**
     * The property name for the output locale language tag.
     *
     * @see #getOutputLocale()
     */
    public static final String OUTPUT_LOCALE_LANGUAGE_TAG_PROPERTY_NAME =
            "cashregister.output-locale";
    /**
     * The property name for the input locale language tag.
     *
     * @see #getInputLocale()
     */
    public static final String INPUT_LOCALE_LANGUAGE_TAG_PROPERTY_NAME =
            "cashregister.input-locale";
    /**
     * The property name for the largest tendered value accepted, in the currency's minor units.
     *
     * @see #getMaxTenderedUnits()
     */
    public static final String MAX_TENDERED_UNITS_PROPERTY_NAME =
            "cashregister.max-tendered-units";
    /**
     * The largest value {@link #getMaxTenderedUnits()} accepts: {@link Integer#MAX_VALUE}, 2,147,483,647 minor units,
     * e.g. $21,474,836.47 in USD.
     * <p>
     * Why: the change is a multiset of pieces, and a multiset counts each piece with an {@code int}. The most pieces of
     * one kind a change can hold is one piece per minor unit, e.g. the MOST calculator's 1-cent coins, so with a
     * larger limit a large enough change would fail each such row with an int overflow instead of being rejected as
     * too large.
     */
    static final BigInteger MAX_TENDERED_UNITS_UPPER_BOUND = BigInteger.valueOf(Integer.MAX_VALUE);
    /**
     * The property name for the largest input file accepted, in bytes.
     *
     * @see #getMaxInputBytes()
     */
    public static final String MAX_INPUT_BYTES_PROPERTY_NAME =
            "cashregister.max-input-bytes";
    /**
     * The property name for the most rows (owed and tendered pairs) accepted in one input file.
     *
     * @see #getMaxInputRows()
     */
    public static final String MAX_INPUT_ROWS_PROPERTY_NAME =
            "cashregister.max-input-rows";
    /**
     * See {@link CashRegisterPropertiesFile}.
     */
    private final CashRegisterPropertiesFile cashRegisterPropertiesFile;

    /**
     * Autowired constructor.
     *
     * @param cashRegisterPropertiesFile See {@link CashRegisterPropertiesFile}.
     */
    @Autowired
    private CashRegisterProperties(final CashRegisterPropertiesFile cashRegisterPropertiesFile) {
        this.cashRegisterPropertiesFile = cashRegisterPropertiesFile;
    }

    /**
     * Removes any JVM System property overrides of the {@code cash_register.properties} values, then reloads, so
     * this bean holds the file's values only. Tests use it to undo what an earlier test set.
     *
     * @see CashRegisterPropertiesFile#removeSystemPropertiesOverrides()
     */
    public void removeSystemPropertiesOverrides() {
        this.cashRegisterPropertiesFile.removeSystemPropertiesOverrides();
    }

    /**
     * Reads the values again as at startup, from the file and any System property overrides, replacing all values
     * set since. Example: a test sets {@code System.setProperty(MAX_INPUT_ROWS_PROPERTY_NAME, "3")}, then calls this,
     * and {@link #getMaxInputRows()} returns 3.
     *
     * @see CashRegisterPropertiesFile#reload()
     */
    public void reload() {
        this.cashRegisterPropertiesFile.reload();
    }

    /**
     * The configured currency, e.g. USD; used where the input names no currency, e.g. Tango input files.
     * <p>
     * Only the code is checked here. A caller that uses the currency for input should also check that it has a
     * physical currency set, with {@code PhysicalSetMap.checkConfiguredCurrency}, so a currency such as GBP,
     * a valid code without a set, fails as a configuration error rather than as invalid input of every row.
     *
     * @return The configured currency.
     *
     * @throws CurrencyOfInvalidCodeException When {@link Currency#getInstance(String)} rejects the configured code.
     * @see Currency#getInstance(String)
     */
    public Currency getCurrency() {
        final String currencyCode = this.cashRegisterPropertiesFile.getCurrencyCode();
        return this.currencyOf(currencyCode);
    }

    /**
     * Checks a currency code and gives its currency; shared by {@link #getCurrency()} and
     * {@link #setCurrencyCode(String)}, so a value is checked the same way whether it was configured or set.
     *
     * @param currencyCode The ISO 4217 currency code, e.g. {@code USD}; {@code null} when the property is missing.
     *
     * @return The currency.
     *
     * @throws CurrencyOfInvalidCodeException When {@link Currency#getInstance(String)} rejects the code.
     */
    private Currency currencyOf(final String currencyCode) {
        try {
            return Currency.getInstance(currencyCode);
        }
        catch (final Exception exception) {
            throw new CurrencyOfInvalidCodeException(currencyCode, exception);
        }
    }

    /**
     * Sets the configured currency, after checking it; an invalid code is rejected and the setting is left as it was.
     * <p>
     * Why check first, and not store, check, and put the previous value back on failure: a calculation running at the
     * same time, e.g. a parallel one, could read the bad value in between and fail; and two setters at once could put
     * back a stale value over each other's change. The same holds for the other setters of this class.
     *
     * @param currencyCode The ISO 4217 currency code, e.g. {@code EUR}.
     *
     * @return The currency, as {@link #getCurrency()} returns it until it is set again or the settings are reloaded
     * (see {@link #reload()} and {@link #removeSystemPropertiesOverrides()}).
     *
     * @throws CurrencyOfInvalidCodeException When {@link Currency#getInstance(String)} rejects the code.
     * @see #getCurrency()
     */
    public Currency setCurrencyCode(final String currencyCode) {
        final Currency currency = this.currencyOf(currencyCode);
        this.cashRegisterPropertiesFile.setCurrencyCode(currencyCode);
        return currency;
    }

    /**
     * The configured input locale, which decides how input numbers are read, e.g. {@code de-DE} reads
     * {@code 1.234,56} as 1234.56; used where the input names no locale, e.g. Tango input files.
     *
     * @return The configured input locale.
     *
     * @throws InputLocaleOfBlankLanguageTagException When the configured tag is missing, empty, or only whitespace.
     * @throws InputLocaleOfMalformedLanguageTagException When {@link #buildLocale(String)} fails.
     * @see #buildLocale(String)
     */
    public Locale getInputLocale() {
        final String languageTag = this.cashRegisterPropertiesFile.getInputLocaleLanguageTag();
        return this.inputLocaleOf(languageTag);
    }

    /**
     * Checks an input locale's language tag and gives its locale; shared by {@link #getInputLocale()} and
     * {@link #setInputLocaleLanguageTag(String)}.
     * <p>
     * Why blank is checked here: {@link Locale.Builder#setLanguageTag(String)} fails on {@code ""} with an
     * {@code IllformedLocaleException} ("Empty subtag") and on {@code null} with a {@link NullPointerException}.
     * Without this check, the catch below would report either as a malformed tag
     * ({@link InputLocaleOfMalformedLanguageTagException}), which misleads when the property is missing or empty;
     * this check reports it as blank instead ({@link InputLocaleOfBlankLanguageTagException}).
     *
     * @param languageTag The IETF BCP 47 language tag, e.g. {@code en-US}; {@code null} when the property is missing.
     *
     * @return The input locale.
     *
     * @throws InputLocaleOfBlankLanguageTagException When the tag is {@code null}, empty, or only whitespace.
     * @throws InputLocaleOfMalformedLanguageTagException When {@link #buildLocale(String)} fails.
     */
    private Locale inputLocaleOf(final String languageTag) {
        if (StringUtils.isBlank(languageTag)) {
            throw new InputLocaleOfBlankLanguageTagException();
        }
        try {
            return this.buildLocale(languageTag);
        }
        catch (final Exception exception) {
            throw new InputLocaleOfMalformedLanguageTagException(exception);
        }
    }

    /**
     * Sets the configured input locale, after checking it; see {@link #setCurrencyCode(String)} for why it is checked
     * before it is stored.
     *
     * @param languageTag The IETF BCP 47 language tag, e.g. {@code en-US}.
     *
     * @return The input locale, as {@link #getInputLocale()} returns it until it is set again or the settings are
     * reloaded (see {@link #reload()} and {@link #removeSystemPropertiesOverrides()}).
     *
     * @throws InputLocaleOfBlankLanguageTagException When the tag is {@code null}, empty, or only whitespace; the
     * setting is left as it was.
     * @throws InputLocaleOfMalformedLanguageTagException When the tag is not well-formed; the setting is left as it
     * was.
     * @see #buildLocale(String)
     */
    public Locale setInputLocaleLanguageTag(final String languageTag) {
        final Locale inputLocale = this.inputLocaleOf(languageTag);
        this.cashRegisterPropertiesFile.setInputLocaleLanguageTag(languageTag);
        return inputLocale;
    }

    /**
     * The configured output locale, which decides how amounts are written, e.g. {@code de-DE} writes five euros as
     * {@code 5,00 € (EUR)}.
     *
     * @return The configured output locale.
     *
     * @throws OutputLocaleOfBlankLanguageTagException When the configured tag is missing, empty, or only whitespace.
     * @throws OutputLocaleOfMalformedLanguageTagException When {@link #buildLocale(String)} fails.
     */
    public Locale getOutputLocale() {
        final String languageTag = this.cashRegisterPropertiesFile.getOutputLocaleLanguageTag();
        return this.outputLocaleOf(languageTag);
    }

    /**
     * Per {@link #inputLocaleOf(String)}, but for output locale.
     *
     * @param languageTag The IETF BCP 47 language tag, e.g. {@code fr-FR}; {@code null} when the property is missing.
     *
     * @return The output locale.
     *
     * @throws OutputLocaleOfBlankLanguageTagException When the tag is {@code null}, empty, or only whitespace.
     * @throws OutputLocaleOfMalformedLanguageTagException When {@link #buildLocale(String)} fails.
     */
    private Locale outputLocaleOf(final String languageTag) {
        if (StringUtils.isBlank(languageTag)) {
            throw new OutputLocaleOfBlankLanguageTagException();
        }
        try {
            return this.buildLocale(languageTag);
        }
        catch (final Exception exception) {
            throw new OutputLocaleOfMalformedLanguageTagException(exception);
        }
    }

    /**
     * Per {@link #setInputLocaleLanguageTag(String)}, but for output locale.
     *
     * @param languageTag The IETF BCP 47 language tag, e.g. {@code fr-FR}.
     *
     * @return The output locale, as {@link #getOutputLocale()} returns it until it is set again or the settings are
     * reloaded (see {@link #reload()} and {@link #removeSystemPropertiesOverrides()}).
     *
     * @throws OutputLocaleOfBlankLanguageTagException When the tag is {@code null}, empty, or only whitespace; the
     * setting is left as it was.
     * @throws OutputLocaleOfMalformedLanguageTagException When the tag is not well-formed; the setting is left as it
     * was.
     * @see #buildLocale(String)
     * @see #setInputLocaleLanguageTag(String)
     */
    public Locale setOutputLocaleLanguageTag(final String languageTag) {
        final Locale outputLocale = this.outputLocaleOf(languageTag);
        this.cashRegisterPropertiesFile.setOutputLocaleLanguageTag(languageTag);
        return outputLocale;
    }

    /**
     * Builds a locale from a language tag, rejecting a malformed tag; unlike {@link Locale#forLanguageTag(String)},
     * which quietly ignores what it cannot parse.
     *
     * @param languageTag The IETF BCP 47 language tag, e.g. {@code en-US}.
     *
     * @return The locale.
     */
    private Locale buildLocale(final String languageTag) {
        final Locale.Builder builder = new Locale.Builder();
        builder.setLanguageTag(languageTag);
        final Locale locale = builder.build();
        return locale;
    }

    /**
     * The largest tendered value accepted, in the currency's minor units (cents for USD, yen for JPY), checked by
     * {@code CalculateChangeArgsValidator}.
     * <p>
     * Why: the work, the memory and the output of a calculation grow with the change. Without a limit, a single short
     * input line such as {@code 1.00,1000000000000.00} would keep the random calculator, which picks one piece at a
     * time, busy for minutes. The change is at most the tendered value, so limiting the tendered value limits the
     * change too, and with it the number of pieces. Together with {@link #getMaxInputRows()} it bounds a whole input:
     * with the defaults, the random calculator's worst case, 10,000 rows of $99,999.99 change, takes about half a
     * second (see the README's Configuration section).
     * <p>
     * Example: the default, {@code 10000000}, is $100,000.00 in USD, ¥10,000,000 in JPY, and 10,000.000 KD in KWD
     * (3 minor digits).
     *
     * @return The configured limit; positive.
     *
     * @throws PositiveWholeNumberParseException When the configured value is missing or is not a whole number.
     * @throws PositiveWholeNumberNonPositiveException When the configured value is zero or negative.
     * @throws GetMaxTenderedUnitsTooLargeException When the configured value is above
     * {@link #MAX_TENDERED_UNITS_UPPER_BOUND}.
     */
    public BigInteger getMaxTenderedUnits() {
        final String value = this.cashRegisterPropertiesFile.getMaxTenderedUnitsValue();
        final BigInteger maxTenderedUnits = positiveWholeNumber(MAX_TENDERED_UNITS_PROPERTY_NAME, value);
        if (maxTenderedUnits.compareTo(MAX_TENDERED_UNITS_UPPER_BOUND) > 0) {
            throw new GetMaxTenderedUnitsTooLargeException(value);
        }
        return maxTenderedUnits;
    }

    /**
     * The largest input file accepted, in bytes; checked while the file is read (see
     * {@code InputStreamParserBase}), so a larger file is rejected after this many bytes, without reading the rest.
     * <p>
     * Why: an input file is read into memory in full before its rows are parsed, so without a limit a large file, or
     * a never-ending stream such as {@code /dev/zero}, would use up memory. Checking the bytes read, rather than the
     * file's size up front, also covers streams that have no size, such as pipes and devices.
     * <p>
     * Example: the default, {@code 1048576} (1 MiB), holds about 87,000 rows like {@code 10.00,20.00}, which is 12
     * bytes with its newline.
     *
     * @return The configured limit; positive.
     *
     * @throws PositiveWholeNumberParseException When the configured value is missing or is not a whole number.
     * @throws PositiveWholeNumberNonPositiveException When the configured value is zero or negative.
     */
    public BigInteger getMaxInputBytes() {
        final String value = this.cashRegisterPropertiesFile.getMaxInputBytesValue();
        return positiveWholeNumber(MAX_INPUT_BYTES_PROPERTY_NAME, value);
    }

    /**
     * The most rows (owed and tendered pairs) accepted in one input file; checked after the file is read and before
     * any row is parsed, so a file with more rows is rejected as a whole.
     * <p>
     * Why: every row gives one result, and the output grows with the number of rows: about 110 bytes of change output
     * per successful row, and about 1.25 KB of error details per failed row. The byte limit alone still allowed about
     * 500,000 two-byte rows, whose error details would be over 600 MB; a file of 1,000,000 rows would run the Tango
     * demo out of memory.
     * <p>
     * Example: the default, {@code 10000}, keeps the output under about 13 MB.
     *
     * @return The configured limit; positive.
     *
     * @throws PositiveWholeNumberParseException When the configured value is missing or is not a whole number.
     * @throws PositiveWholeNumberNonPositiveException When the configured value is zero or negative.
     */
    public BigInteger getMaxInputRows() {
        final String value = this.cashRegisterPropertiesFile.getMaxInputRowsValue();
        return positiveWholeNumber(MAX_INPUT_ROWS_PROPERTY_NAME, value);
    }

    /**
     * Parses a limit property: a positive whole number such as {@code 10000}.
     *
     * @param propertyName The property's name, for the error messages.
     * @param value The property's value; null when the property is missing.
     *
     * @return The parsed value; positive.
     *
     * @throws PositiveWholeNumberParseException When the value is missing or is not a whole number, e.g. "1.5".
     * @throws PositiveWholeNumberNonPositiveException When the value is zero or negative, which would reject every
     * input.
     */
    private static BigInteger positiveWholeNumber(final String propertyName, final String value) {
        final BigInteger number;
        try {
            number = new BigInteger(value);
        }
        catch (final RuntimeException runtimeException) {
            /* NumberFormatException for text such as "abc", NullPointerException for a missing property */
            throw new PositiveWholeNumberParseException(propertyName, value, runtimeException);
        }
        if (number.signum() <= 0) {
            throw new PositiveWholeNumberNonPositiveException(propertyName, value);
        }
        return number;
    }

    /**
     * Holds the text values of the {@code cash_register.properties} file, with their JVM System property
     * overrides, as read when this bean was created or last reloaded; the setters change this copy only.
     * <p>
     * Thread safety: the values are an immutable snapshot that is replaced as a whole ("copy on write"), so a reader,
     * e.g. one of the parallel change calculations, always sees a complete set of values without locking; the writers
     * are synchronized, so two changes at once do not lose one of them.
     */
    @Component(CashRegisterPropertiesFile.QUALIFIER)
    static class CashRegisterPropertiesFile {
        /**
         * Spring qualifier.
         */
        static final String QUALIFIER =
                "com.example.cashregister.core.config.CashRegisterProperties.CashRegisterPropertiesFile";
        /**
         * Reads the file and its System property overrides; see {@link PropertiesUtils}.
         */
        private final PropertiesUtils propertiesUtils;
        /**
         * The current values; never changed in place, only replaced, see the class comment.
         */
        private volatile Properties properties;

        /**
         * Autowired constructor. Reads the values here, so the bean always holds a complete set.
         *
         * @param propertiesUtils See {@link PropertiesUtils}.
         */
        @Autowired
        CashRegisterPropertiesFile(final PropertiesUtils propertiesUtils) {
            this.propertiesUtils = propertiesUtils;
            this.reload();
        }

        /**
         * Reads the values from the file and any System property overrides, replacing all values.
         *
         * @see PropertiesUtils#getProperties(String)
         */
        synchronized void reload() {
            this.properties = this.propertiesUtils.getProperties(PROPERTIES_RESOURCE_NAME);
        }

        /**
         * Removes any JVM System property overrides of the {@code cash_register.properties} values, then reloads.
         */
        synchronized void removeSystemPropertiesOverrides() {
            this.propertiesUtils.removeSystemPropertiesOverrides(PROPERTIES_RESOURCE_NAME);
            this.reload();
        }

        /**
         * The current values, read without a lock: {@link #setValue(String, String)} replaces the object rather than
         * changing it, so a reader always sees one complete set.
         *
         * @return The {@link Properties} object; not to be changed, see {@link #setValue(String, String)}.
         */
        private Properties getProperties() {
            return this.properties;
        }

        /**
         * Gets one value, without the whitespace around it.
         * <p>
         * Why strip: {@link Properties#load(java.io.Reader)} drops the whitespace before a value but keeps the
         * whitespace after it, which an editor does not show, so {@code cashregister.currency=USD } (a trailing space)
         * would be rejected as an unknown currency, and {@code cashregister.max-input-rows=10000 } as not a whole
         * number.
         *
         * @param name The property name.
         *
         * @return The value, stripped; null when the property is missing.
         */
        private String getValue(final String name) {
            final String value = this.getProperties().getProperty(name);
            return StringUtils.strip(value);
        }

        /**
         * Replaces the values with a copy holding one changed value.
         *
         * @param name The property name.
         * @param value The new value.
         */
        private synchronized void setValue(final String name, final String value) {
            final Properties copy = new Properties();
            copy.putAll(this.properties);
            copy.setProperty(name, value);
            this.properties = copy;
        }

        /**
         * The configured currency code, unchecked; {@link CashRegisterProperties#getCurrency()} checks it.
         *
         * @return The currency code, e.g. {@code USD}; null when the property is missing.
         */
        String getCurrencyCode() {
            return this.getValue(CURRENCY_PROPERTY_NAME);
        }

        /**
         * Sets the configured currency code, in this bean only: the file is not changed, so a reload gives back the
         * file's value.
         *
         * @param currencyCode The currency code, already checked by
         * {@link CashRegisterProperties#setCurrencyCode(String)}, e.g. {@code EUR}.
         */
        void setCurrencyCode(final String currencyCode) {
            this.setValue(CURRENCY_PROPERTY_NAME, currencyCode);
        }

        /**
         * The configured input language tag, unchecked; {@link CashRegisterProperties#getInputLocale()} checks it.
         *
         * @return The language tag, e.g. {@code en-US}; null when the property is missing.
         */
        String getInputLocaleLanguageTag() {
            return this.getValue(INPUT_LOCALE_LANGUAGE_TAG_PROPERTY_NAME);
        }

        /**
         * Per {@link #setCurrencyCode(String)}, but for the input language tag.
         *
         * @param languageTag The language tag, already checked by
         * {@link CashRegisterProperties#setInputLocaleLanguageTag(String)}, e.g. {@code de-DE}.
         */
        void setInputLocaleLanguageTag(final String languageTag) {
            this.setValue(INPUT_LOCALE_LANGUAGE_TAG_PROPERTY_NAME, languageTag);
        }

        /**
         * Per {@link #getInputLocaleLanguageTag()}, but for output language tag.
         *
         * @return Per {@link #getInputLocaleLanguageTag()}, but for output language tag.
         */
        String getOutputLocaleLanguageTag() {
            return this.getValue(OUTPUT_LOCALE_LANGUAGE_TAG_PROPERTY_NAME);
        }

        /**
         * Per {@link #setInputLocaleLanguageTag(String)}, but for output language tag.
         *
         * @param languageTag Per {@link #setInputLocaleLanguageTag(String)}, but for output language tag.
         */
        void setOutputLocaleLanguageTag(final String languageTag) {
            this.setValue(OUTPUT_LOCALE_LANGUAGE_TAG_PROPERTY_NAME, languageTag);
        }

        /**
         * Gets the max tendered units value, from the {@code cash_register.properties} file or its JVM System
         * property override.
         *
         * @return The max tendered units value, as text; null when the property is missing.
         */
        String getMaxTenderedUnitsValue() {
            return this.getValue(MAX_TENDERED_UNITS_PROPERTY_NAME);
        }

        /**
         * Per {@link #getMaxTenderedUnitsValue()}, but for the max input bytes.
         *
         * @return The max input bytes value, as text; null when the property is missing.
         */
        String getMaxInputBytesValue() {
            return this.getValue(MAX_INPUT_BYTES_PROPERTY_NAME);
        }

        /**
         * Per {@link #getMaxTenderedUnitsValue()}, but for the max input rows.
         *
         * @return The max input rows value, as text; null when the property is missing.
         */
        String getMaxInputRowsValue() {
            return this.getValue(MAX_INPUT_ROWS_PROPERTY_NAME);
        }
    }

    /**
     * Thrown by {@link #currencyOf(String)}, so by {@link #getCurrency()} and {@link #setCurrencyCode(String)}, when
     * the code is not an ISO 4217 currency code, e.g. {@code "XYZ"}.
     */
    public static final class CurrencyOfInvalidCodeException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        CurrencyOfInvalidCodeException(final String currencyCode, final Throwable cause) {
            super(
                    "not an ISO 4217 currency code, e.g. USD: " + currencyCode + "; see " + CURRENCY_PROPERTY_NAME,
                    cause);
        }
    }

    /**
     * Thrown by {@link #inputLocaleOf(String)}, so by {@link #getInputLocale()} and
     * {@link #setInputLocaleLanguageTag(String)}, when the input locale's language tag is {@code null}, empty, or only
     * whitespace, e.g. an empty {@link #INPUT_LOCALE_LANGUAGE_TAG_PROPERTY_NAME} line in the properties file.
     */
    public static final class InputLocaleOfBlankLanguageTagException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        InputLocaleOfBlankLanguageTagException() {
            super("the input locale language tag must not be blank, e.g. en-US");
        }
    }

    /**
     * Thrown by {@link #inputLocaleOf(String)}, so by {@link #getInputLocale()} and
     * {@link #setInputLocaleLanguageTag(String)}, when the input locale's language tag is not a well-formed IETF BCP 47
     * tag, e.g. {@code "not a tag!"}; the cause says why.
     */
    public static final class InputLocaleOfMalformedLanguageTagException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        InputLocaleOfMalformedLanguageTagException(final Throwable cause) {
            super("the input locale language tag is not well-formed, e.g. en-US", cause);
        }
    }

    /**
     * Thrown by {@link #outputLocaleOf(String)}, so by {@link #getOutputLocale()} and
     * {@link #setOutputLocaleLanguageTag(String)}, when the output locale's language tag is {@code null}, empty, or
     * only whitespace.
     */
    public static final class OutputLocaleOfBlankLanguageTagException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        OutputLocaleOfBlankLanguageTagException() {
            super("the output locale language tag must not be blank, e.g. en-US");
        }
    }

    /**
     * Thrown by {@link #outputLocaleOf(String)}, so by {@link #getOutputLocale()} and
     * {@link #setOutputLocaleLanguageTag(String)}, when the output locale's language tag is not a well-formed IETF BCP
     * 47 tag, e.g. {@code "not a tag!"}; the cause says why.
     */
    public static final class OutputLocaleOfMalformedLanguageTagException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        OutputLocaleOfMalformedLanguageTagException(final Throwable cause) {
            super("the output locale language tag is not well-formed, e.g. en-US", cause);
        }
    }

    /**
     * Thrown by {@link #getMaxTenderedUnits()} when the limit is above {@link #MAX_TENDERED_UNITS_UPPER_BOUND}.
     */
    public static final class GetMaxTenderedUnitsTooLargeException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        GetMaxTenderedUnitsTooLargeException(final String value) {
            super("the property must be at most " + MAX_TENDERED_UNITS_UPPER_BOUND + ": "
                    + MAX_TENDERED_UNITS_PROPERTY_NAME + "=" + value);
        }
    }

    /**
     * Thrown by {@link #positiveWholeNumber(String, String)}, so by the limit getters, e.g. {@link #getMaxInputRows()},
     * when the limit property is missing or is not a whole number, e.g. {@code 1.5}.
     */
    public static final class PositiveWholeNumberParseException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        PositiveWholeNumberParseException(final String propertyName, final String value, final Throwable cause) {
            super("the property must be a whole number: " + propertyName + "=" + value, cause);
        }
    }

    /**
     * Thrown by {@link #positiveWholeNumber(String, String)}, so by the limit getters, e.g. {@link #getMaxInputRows()},
     * when the limit property is zero or negative.
     */
    public static final class PositiveWholeNumberNonPositiveException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        PositiveWholeNumberNonPositiveException(final String propertyName, final String value) {
            super("the property must be positive: " + propertyName + "=" + value);
        }
    }
}
