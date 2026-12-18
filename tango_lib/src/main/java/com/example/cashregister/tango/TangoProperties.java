package com.example.cashregister.tango;

import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.properties.PropertiesUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.util.Properties;

/**
 * The settings in {@code tango.properties}, overridable by System properties of the same name; read and held as in
 * {@link CashRegisterProperties}.
 */
@Component(TangoProperties.QUALIFIER)
public final class TangoProperties {
    /**
     * The resource name for the {@code tango.properties} file.
     */
    public static final String PROPERTIES_RESOURCE_NAME = "/tango.properties";
    /**
     * The property name for the configured random change divisor.
     *
     * @see #getRandomChangeDivisor()
     */
    public static final String RANDOM_CHANGE_DIVISOR_PROPERTY_NAME =
            "cashregister.tango.random-change-divisor";

    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.tango.TangoProperties";

    /**
     * See {@link TangoPropertiesFile}.
     */
    private final TangoPropertiesFile tangoPropertiesFile;

    /**
     * Autowired constructor.
     *
     * @param tangoPropertiesFile See {@link TangoPropertiesFile}.
     */
    @Autowired
    private TangoProperties(final TangoPropertiesFile tangoPropertiesFile) {
        this.tangoPropertiesFile = tangoPropertiesFile;
    }

    /**
     * Removes any JVM System property overrides of the {@code tango.properties} values, then reloads, so this bean
     * holds the file's values only. Tests use it to undo what an earlier test set.
     */
    public void removeSystemPropertiesOverrides() {
        this.tangoPropertiesFile.removeSystemPropertiesOverrides();
    }

    /**
     * Reads the values again as at startup, from the file and any System property overrides, replacing all values
     * set since.
     */
    public void reload() {
        this.tangoPropertiesFile.reload();
    }

    /**
     * Returns the random change divisor of {@link TangoChangeCalculator}, 3 by default. Parsed on each call, so a value
     * set by {@link #setRandomChangeDivisor(BigInteger)} or {@link #reload()} applies at once.
     *
     * @return The divisor; positive.
     *
     * @throws RandomChangeDivisorParseException When the configured value is missing or is not a whole number, e.g.
     * {@code three}.
     * @throws RandomChangeDivisorNonPositiveException When the random change divisor is non-positive.
     */
    public BigInteger getRandomChangeDivisor() {
        final String value = this.tangoPropertiesFile.getRandomChangeDivisorValue();
        return randomChangeDivisorOf(value);
    }

    /**
     * Sets the configured random change divisor for this application, after checking it; a non-positive divisor is
     * rejected and the setting is left as it was.
     * <p>
     * Why check first, and not store, check, and put the previous value back on failure: a TANGO calculation
     * running at the same time could read the bad value in between and fail; and two setters at once could put back a
     * stale value over each other's change.
     *
     * @param randomChangeDivisor The random change divisor.
     *
     * @return The divisor, as {@link #getRandomChangeDivisor()} returns it until it is set again or the settings are
     * reloaded (see {@link #reload()} and {@link #removeSystemPropertiesOverrides()}).
     *
     * @throws RandomChangeDivisorNonPositiveException When the divisor is zero or negative.
     * @throws NullPointerException When {@code randomChangeDivisor} is {@code null}; a programming error.
     * @see #getRandomChangeDivisor()
     */
    public BigInteger setRandomChangeDivisor(final BigInteger randomChangeDivisor) {
        final String value = randomChangeDivisor.toString();
        final BigInteger checked = randomChangeDivisorOf(value);
        this.tangoPropertiesFile.setRandomChangeDivisorValue(value);
        return checked;
    }

    /**
     * Per {@link #setRandomChangeDivisor(BigInteger)}, for a {@code long}, e.g. {@code setRandomChangeDivisor(7)}.
     *
     * @param randomChangeDivisor The random change divisor.
     *
     * @return Per {@link #setRandomChangeDivisor(BigInteger)}.
     *
     * @throws RandomChangeDivisorNonPositiveException When the divisor is zero or negative.
     * @see #getRandomChangeDivisor()
     * @see #setRandomChangeDivisor(BigInteger)
     */
    public BigInteger setRandomChangeDivisor(final long randomChangeDivisor) {
        final BigInteger bigInteger = BigInteger.valueOf(randomChangeDivisor);
        return this.setRandomChangeDivisor(bigInteger);
    }

    /**
     * Parses and checks a random change divisor; shared by {@link #getRandomChangeDivisor()} and
     * {@link #setRandomChangeDivisor(BigInteger)}.
     * <p>
     * Why wrap the parse failure: {@link BigInteger#BigInteger(String)} throws a bare {@link NumberFormatException},
     * e.g. {@code For input string: "three"}, which names neither the property nor the project; every TANGO row would
     * fail with just that. The project exception names the property, as {@link CashRegisterProperties} does for its
     * limits.
     * <p>
     * The value is stripped first, as {@code CashRegisterProperties} strips its values: {@code Properties.load} keeps
     * the whitespace after a value, so {@code cashregister.tango.random-change-divisor=3 } would not be a whole number.
     *
     * @param value The value, e.g. {@code 3}; {@code null} when the property is missing.
     *
     * @return The divisor; positive.
     *
     * @throws RandomChangeDivisorParseException When the value is missing or is not a whole number.
     * @throws RandomChangeDivisorNonPositiveException When the value is zero or negative.
     */
    private static BigInteger randomChangeDivisorOf(final String value) {
        final String strippedValue = StringUtils.strip(value);
        final BigInteger bigInteger;
        try {
            bigInteger = new BigInteger(strippedValue);
        }
        catch (final RuntimeException exception) {
            /* NumberFormatException for text such as "three", NullPointerException for a missing property */
            throw new RandomChangeDivisorParseException(value, exception);
        }
        if (bigInteger.compareTo(BigInteger.ZERO) <= 0) {
            throw new RandomChangeDivisorNonPositiveException(value);
        }
        return bigInteger;
    }

    /**
     * A helper class which handles getting, setting, and overriding the {@code String} properties available in the
     * {@code tango.properties} file, and the associated JVM system properties.
     */
    @Component(TangoPropertiesFile.QUALIFIER)
    static final class TangoPropertiesFile {
        /**
         * Spring qualifier.
         */
        static final String QUALIFIER = "com.example.cashregister.tango.TangoProperties.TangoPropertiesFile";
        /**
         * See {@link PropertiesUtils}.
         */
        private final PropertiesUtils propertiesUtils;
        /**
         * The current values; never changed in place, only replaced as a whole, so readers need no lock (see
         * {@code CashRegisterProperties.CashRegisterPropertiesFile}).
         */
        private volatile Properties properties;

        /**
         * Autowired constructor. Reads the values here, so the bean always holds a complete set.
         *
         * @param propertiesUtils See {@link PropertiesUtils}.
         */
        @Autowired
        private TangoPropertiesFile(final PropertiesUtils propertiesUtils) {
            this.propertiesUtils = propertiesUtils;
            this.reload();
        }

        /**
         * Reads the values from the file and any System property overrides, replacing all values.
         *
         * @see PropertiesUtils#getProperties(String)
         */
        private synchronized void reload() {
            this.properties = this.propertiesUtils.getProperties(PROPERTIES_RESOURCE_NAME);
        }

        /**
         * Removes any JVM System property overrides for the properties available in the {@code tango.properties}
         * file, then reloads.
         */
        private synchronized void removeSystemPropertiesOverrides() {
            this.propertiesUtils.removeSystemPropertiesOverrides(PROPERTIES_RESOURCE_NAME);
            this.reload();
        }

        /**
         * The current values, read without a lock: {@link #setRandomChangeDivisorValue(String)} replaces the object
         * rather than changing it, so a reader always sees one complete set.
         *
         * @return The {@link Properties} object; not to be changed.
         */
        private Properties getProperties() {
            return this.properties;
        }

        /**
         * Returns the random change divisor as configured, unchecked; see
         * {@link TangoProperties#getRandomChangeDivisor()}.
         *
         * @return The value as text, e.g. {@code 3}; {@code null} when the property is missing.
         */
        private String getRandomChangeDivisorValue() {
            return this.getProperties().getProperty(RANDOM_CHANGE_DIVISOR_PROPERTY_NAME);
        }

        /**
         * Sets the random change divisor, in this bean only, by replacing the values with a changed copy.
         *
         * @param randomChangeDivisor The divisor as text, already checked by the caller.
         */
        private synchronized void setRandomChangeDivisorValue(final String randomChangeDivisor) {
            final Properties copy = new Properties();
            copy.putAll(this.properties);
            copy.setProperty(RANDOM_CHANGE_DIVISOR_PROPERTY_NAME, randomChangeDivisor);
            this.properties = copy;
        }
    }

    /**
     * Thrown by {@link #randomChangeDivisorOf(String)} when the divisor is missing or not a whole number; a
     * configuration error, so not an invalid input exception.
     */
    static final class RandomChangeDivisorParseException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        RandomChangeDivisorParseException(final String value, final Throwable cause) {
            super("the " + RANDOM_CHANGE_DIVISOR_PROPERTY_NAME + " property must be a whole number; it is: " + value,
                    cause);
        }
    }

    /**
     * Thrown by {@link #randomChangeDivisorOf(String)} when the divisor is zero or negative.
     */
    static final class RandomChangeDivisorNonPositiveException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        RandomChangeDivisorNonPositiveException(final String value) {
            super("the " + RANDOM_CHANGE_DIVISOR_PROPERTY_NAME + " property must be positive; it is: " + value);
        }
    }
}
