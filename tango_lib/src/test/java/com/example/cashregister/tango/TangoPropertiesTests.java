package com.example.cashregister.tango;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.math.BigInteger;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.IsNull.nullValue;
import static org.hamcrest.core.StringContains.containsString;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link TangoProperties}: the random change divisor and its reload. Uses the {@link TestConfig} Spring
 * context.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = TestConfig.class)
public class TangoPropertiesTests {
    @Autowired
    private TangoProperties tangoProperties;

    /**
     * Removes the System property overrides and reloads, so the properties bean, which later tests of the shared
     * Spring context reuse, holds only the file values again.
     */
    @AfterEach
    public void after() {
        this.tangoProperties.removeSystemPropertiesOverrides();
    }

    /**
     * The random change divisor is the one {@code tango.properties} configures: 3.
     */
    @Test
    public void getRandomChangeDivisor_test() {
        final BigInteger randomChangeDivisor = this.tangoProperties.getRandomChangeDivisor();
        MatcherAssert.assertThat(randomChangeDivisor, equalTo(BigInteger.valueOf(3)));
    }

    /**
     * A divisor below one, here -1, is rejected with a {@link
     * TangoProperties.RandomChangeDivisorNonPositiveException}.
     */
    @Test
    public void setRandomChangeDivisor_RandomChangeDivisorNonPositiveException_test() {
        assertThrows(TangoProperties.RandomChangeDivisorNonPositiveException.class, () -> {
            this.tangoProperties.setRandomChangeDivisor(- 1);
        });
        MatcherAssert.assertThat(this.tangoProperties.getRandomChangeDivisor(), equalTo(BigInteger.valueOf(3)));
    }

    /**
     * A configured divisor that is not a whole number, e.g. {@code three}, is reported with a
     * {@link TangoProperties.RandomChangeDivisorParseException} that names the property and the value, not with the
     * bare {@link NumberFormatException} of {@link BigInteger}, which is kept as the cause.
     */
    @Test
    public void getRandomChangeDivisor_RandomChangeDivisorParseException_test() {
        System.setProperty(TangoProperties.RANDOM_CHANGE_DIVISOR_PROPERTY_NAME, "three");
        this.tangoProperties.reload();
        final TangoProperties.RandomChangeDivisorParseException exception = assertThrows(
                TangoProperties.RandomChangeDivisorParseException.class, () -> {
                    this.tangoProperties.getRandomChangeDivisor();
                });
        final String message = exception.getMessage();
        MatcherAssert.assertThat(message, containsString(TangoProperties.RANDOM_CHANGE_DIVISOR_PROPERTY_NAME));
        MatcherAssert.assertThat(message, containsString("three"));
        MatcherAssert.assertThat(exception.getCause(), instanceOf(NumberFormatException.class));
    }

    /**
     * Setting 10 returns and stores a divisor of 10: the getter gives it back too. (The return value alone is worked
     * out from the argument, so it would pass even if nothing were stored.)
     */
    @Test
    public void setRandomChangeDivisor_test() {
        final BigInteger expected = BigInteger.valueOf(10);
        final BigInteger actual = this.tangoProperties.setRandomChangeDivisor(10);
        MatcherAssert.assertThat(actual, equalTo(expected));
        MatcherAssert.assertThat(this.tangoProperties.getRandomChangeDivisor(), equalTo(expected));
    }

    /**
     * A configured divisor of zero is rejected with a message that names the property and the value, as a value that
     * is not a whole number is; every TANGO row fails with that message, so it must say what to fix.
     */
    @Test
    public void getRandomChangeDivisor_zero_RandomChangeDivisorNonPositiveException_test() {
        System.setProperty(TangoProperties.RANDOM_CHANGE_DIVISOR_PROPERTY_NAME, "0");
        this.tangoProperties.reload();
        final TangoProperties.RandomChangeDivisorNonPositiveException exception = assertThrows(
                TangoProperties.RandomChangeDivisorNonPositiveException.class, () -> {
                    this.tangoProperties.getRandomChangeDivisor();
                });
        final String message = exception.getMessage();
        MatcherAssert.assertThat(message, containsString(TangoProperties.RANDOM_CHANGE_DIVISOR_PROPERTY_NAME));
        MatcherAssert.assertThat(message, containsString("it is: 0"));
    }

    /**
     * Whitespace around the configured value is ignored: {@code Properties.load} keeps a trailing space, which an
     * editor does not show.
     */
    @Test
    public void getRandomChangeDivisor_whitespace_stripped_test() {
        System.setProperty(TangoProperties.RANDOM_CHANGE_DIVISOR_PROPERTY_NAME, " 5 ");
        this.tangoProperties.reload();
        MatcherAssert.assertThat(this.tangoProperties.getRandomChangeDivisor(), equalTo(BigInteger.valueOf(5)));
    }

    /**
     * The setter changes this bean only, not the JVM System property.
     */
    @Test
    public void setRandomChangeDivisor_doesNotSetSystemProperty_test() {
        this.tangoProperties.setRandomChangeDivisor(7);
        MatcherAssert.assertThat(System.getProperty(TangoProperties.RANDOM_CHANGE_DIVISOR_PROPERTY_NAME), nullValue());
    }

    /**
     * A System property override is read by reload, and a change made since is replaced.
     */
    @Test
    public void reload_readsSystemPropertyOverride_test() {
        this.tangoProperties.setRandomChangeDivisor(7);
        System.setProperty(TangoProperties.RANDOM_CHANGE_DIVISOR_PROPERTY_NAME, "5");
        this.tangoProperties.reload();
        MatcherAssert.assertThat(this.tangoProperties.getRandomChangeDivisor(), equalTo(BigInteger.valueOf(5)));
    }
}
