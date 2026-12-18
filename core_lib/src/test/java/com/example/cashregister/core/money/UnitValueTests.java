package com.example.cashregister.core.money;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Currency;

import static com.example.cashregister.core.CurrencyConstantsForTests.USD_CURRENCY;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.lessThan;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link UnitValue}: creation and validation, e.g. {@code 20.05} USD becomes 2005 minor units, its
 * arithmetic, and its JSON form.
 */
public class UnitValueTests {
    /**
     * A currency with no fixed minor unit, e.g. XXX ("no currency"), whose fraction digits are -1, is counted in whole
     * units: 5 is 5 units, and 5.5 has a fractional part. Moving the decimal point by -1 would read 5 as half a unit.
     */
    @Test
    public void valueOf_noFixedMinorUnit_wholeUnits_test() {
        final Currency noCurrency = Currency.getInstance("XXX");
        MatcherAssert.assertThat(UnitValue.fractionDigitsOf(noCurrency), equalTo(0));
        final UnitValue unitValue = UnitValue.valueOf(noCurrency, new BigDecimal("5"));
        MatcherAssert.assertThat(unitValue, equalTo(UnitValue.valueOf(5)));
        assertThrows(UnitValue.ValueOfBigDecimalTooManyDecimalsException.class, () -> {
            UnitValue.valueOf(noCurrency, new BigDecimal("5.5"));
        });
    }

    /**
     * A null currency is rejected with {@link UnitValue.ValueOfCurrencyNullException}.
     */
    @Test
    public void valueOf_ValueOfCurrencyNullException_test() {
        assertThrows(UnitValue.ValueOfCurrencyNullException.class, () -> {
            UnitValue.valueOf(null, BigDecimal.ONE);
        });
    }

    /**
     * A null {@link BigDecimal} amount is rejected with {@link UnitValue.ValueOfBigDecimalNullException}.
     */
    @Test
    public void valueOf_ValueOfBigDecimalNullException_test() {
        assertThrows(UnitValue.ValueOfBigDecimalNullException.class, () -> {
            UnitValue.valueOf(USD_CURRENCY, (BigDecimal) null);
        });
    }

    /**
     * A negative amount, e.g. -1, is rejected with {@link UnitValue.ValueOfBigDecimalNegativeException}.
     */
    @Test
    public void valueOf_ValueOfBigDecimalNegativeException_test() {
        assertThrows(UnitValue.ValueOfBigDecimalNegativeException.class, () -> {
            UnitValue.valueOf(USD_CURRENCY, BigDecimal.ONE.negate());
        });
    }

    /**
     * A negative {@link BigInteger} unit value is rejected with {@link UnitValue.ValueOfBigIntegerNegativeException}.
     */
    @Test
    public void valueOf_ValueOfBigIntegerNegativeException_test() {
        assertThrows(UnitValue.ValueOfBigIntegerNegativeException.class, () -> {
            UnitValue.valueOf(BigInteger.ONE.negate());
        });
    }

    /**
     * A null {@link BigInteger} unit value is rejected with {@link UnitValue.ValueOfBigIntegerNullException}.
     */
    @Test
    public void valueOf_ValueOfBigIntegerNullException_test() {
        assertThrows(UnitValue.ValueOfBigIntegerNullException.class, () -> {
            UnitValue.valueOf((BigInteger) null);
        });
    }

    /**
     * An amount with more decimals than the currency has, e.g. {@code 12.345} USD, is rejected because a fractional
     * minor unit would remain.
     */
    @Test
    public void valueOf_ValueOfBigDecimalTooManyDecimalsException_test() {
        assertThrows(UnitValue.ValueOfBigDecimalTooManyDecimalsException.class, () -> {
            UnitValue.valueOf(USD_CURRENCY, new BigDecimal("12.345"));
        });
    }

    /**
     * Zero is zero and non-positive; one is neither.
     */
    @Test
    public void isZero_isNonPositive_test() {
        final UnitValue zero = UnitValue.valueOf(0);
        final UnitValue one = UnitValue.valueOf(1);

        MatcherAssert.assertThat(zero.isZero(), equalTo(true));
        MatcherAssert.assertThat(zero.isNonPositive(), equalTo(true));
        MatcherAssert.assertThat(one.isZero(), equalTo(false));
        MatcherAssert.assertThat(one.isNonPositive(), equalTo(false));
    }

    /**
     * A USD amount converts to minor units (cents) however many decimals it is written with, as long as no fraction of
     * a cent remains: two decimals convert directly ({@code 20.05} is 2005), fewer are padded ({@code 20.1} is 2010,
     * {@code 20} and {@code 20.} are 2000), and trailing zeroes beyond two decimals do not matter ({@code 20.05000} is
     * 2005, {@code 20.000000} is 2000).
     *
     * @param amount The USD amount, as written.
     * @param expectedUnitValue The expected number of cents.
     */
    @ParameterizedTest
    @CsvSource({
            "20.05, 2005",
            "20.05000, 2005",
            "20.1, 2010",
            "20, 2000",
            "20.000000, 2000",
            "20., 2000",
    })
    public void valueOf_usd_test(final String amount, final long expectedUnitValue) {
        final UnitValue unitValue = UnitValue.valueOf(USD_CURRENCY, new BigDecimal(amount));

        MatcherAssert.assertThat(unitValue, equalTo(UnitValue.valueOf(expectedUnitValue)));
    }

    /**
     * A negative {@code long} unit value, e.g. -1, is rejected with {@link UnitValue.ValueOfLongNegativeException}.
     */
    @Test
    public void valueOf_ValueOfLongNegativeException_test() {
        assertThrows(UnitValue.ValueOfLongNegativeException.class, () -> {
            UnitValue.valueOf(- 1);
        });
    }

    /**
     * The arithmetic keeps the type: 100 + 25 is 125, 100 - 25 is 75, 25 * 3 is 75; 65 / 25 is 2 whole times; 30 is
     * a multiple of 5 and 32 is not.
     */
    @Test
    public void arithmetic_test() {
        final UnitValue hundred = UnitValue.valueOf(100);
        final UnitValue quarter = UnitValue.valueOf(25);
        final UnitValue nickel = UnitValue.valueOf(5);

        MatcherAssert.assertThat(hundred.add(quarter), equalTo(UnitValue.valueOf(125)));
        MatcherAssert.assertThat(hundred.subtract(quarter), equalTo(UnitValue.valueOf(75)));
        MatcherAssert.assertThat(quarter.multiply(3), equalTo(UnitValue.valueOf(75)));
        MatcherAssert.assertThat(UnitValue.valueOf(65).divide(quarter), equalTo(BigInteger.TWO));
        MatcherAssert.assertThat(UnitValue.valueOf(30).isMultipleOf(nickel), equalTo(true));
        MatcherAssert.assertThat(UnitValue.valueOf(32).isMultipleOf(nickel), equalTo(false));
    }

    /**
     * A difference below zero is rejected with {@link UnitValue.SubtractNegativeDifferenceException}, whose message
     * shows the subtraction: there is no negative count of coins.
     */
    @Test
    public void subtract_SubtractNegativeDifferenceException_test() {
        final UnitValue.SubtractNegativeDifferenceException exception = assertThrows(
                UnitValue.SubtractNegativeDifferenceException.class, () -> {
                    UnitValue.valueOf(100).subtract(UnitValue.valueOf(250));
                });
        MatcherAssert.assertThat(exception.getMessage(), equalTo("the difference must not be negative: 100 - 250"));
    }

    /**
     * Unit values order by count, and write themselves as their digits, e.g. {@code "435"}.
     */
    @Test
    public void compareTo_toString_test() {
        final UnitValue quarter = UnitValue.valueOf(25);
        final UnitValue hundred = UnitValue.valueOf(100);

        MatcherAssert.assertThat(quarter.compareTo(hundred), lessThan(0));
        MatcherAssert.assertThat(hundred.compareTo(quarter), greaterThan(0));
        MatcherAssert.assertThat(quarter.compareTo(UnitValue.valueOf(25)), equalTo(0));
        MatcherAssert.assertThat(UnitValue.valueOf(435).toString(), equalTo("435"));
    }

    /**
     * In JSON a unit value is a plain number both ways: {@code 25} reads as 25 and 25 writes as {@code 25}; a negative
     * number cannot be read, since no negative unit value can be made.
     */
    @Test
    public void json_plainNumber_test() {
        final JsonMapper jsonMapper = JsonMapper.builder()
                .build()
                ;

        final UnitValue read = jsonMapper.readValue("25", UnitValue.class);
        final String written = jsonMapper.writeValueAsString(UnitValue.valueOf(25));

        MatcherAssert.assertThat(read, equalTo(UnitValue.valueOf(25)));
        MatcherAssert.assertThat(written, equalTo("25"));
        assertThrows(RuntimeException.class, () -> {
            jsonMapper.readValue("-5", UnitValue.class);
        });
    }
}
