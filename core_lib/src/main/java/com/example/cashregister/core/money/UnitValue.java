package com.example.cashregister.core.money;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.EqualsAndHashCode;
import org.apache.commons.text.TextStringBuilder;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Currency;

/**
 * The count of a currency's minor units in a {@link CurrencyValue}, e.g. 435 for 4.35 USD (cents), 900 for 900 JPY,
 * 1235 for 1.235 KWD (fils). Never negative, except for the {@link #INVALID} placeholder. Immutable.
 * <p>
 * Why a value type that wraps a {@link BigInteger}, rather than a subclass of it: a subclass inherits every
 * {@code BigInteger} method, and their results are plain {@code BigInteger}s, so {@code unitValue.subtract(other)}
 * would lose the type and could be negative without anyone noticing. Here the arithmetic a count of minor units needs
 * is all there is, and each result is a unit value again, checked by the same rule as the factories: e.g.
 * {@code valueOf(100).subtract(valueOf(250))} throws {@link SubtractNegativeDifferenceException} instead of giving
 * -150. The wrapped number is exact and unbounded; {@link #toBigInteger()} gives it for other arithmetic, e.g. counting
 * pieces.
 * <p>
 * The factories add what a plain {@code BigInteger} lacks: they reject negative counts, and
 * {@link #valueOf(Currency, BigDecimal)} turns an amount into a count by the currency's minor unit, rejecting an amount
 * with too many decimals, e.g. 1.005 USD.
 * <p>
 * In JSON a unit value is a plain number, e.g. {@code "unitValue" : 25} in a physical currency set file; see
 * {@link #valueOf(BigInteger)} and {@link #toBigInteger()}.
 */
@EqualsAndHashCode
public final class UnitValue implements Comparable<UnitValue> {
    /**
     * The unit value of the {@link CurrencyValue#INVALID} placeholder: {@link Long#MIN_VALUE}, which no real count can
     * equal, since the factories reject negative values. The one unit value made without the non-negative check; see
     * {@link #UnitValue(BigInteger)}.
     */
    public static final UnitValue INVALID = new UnitValue(BigInteger.valueOf(Long.MIN_VALUE));

    /**
     * The count of minor units.
     */
    private final BigInteger value;

    /**
     * Wraps a count without checking it.
     * <p>
     * The one path that does not check the non-negative rule, so it stays private: every factory and every arithmetic
     * method checks its result first, and {@link #INVALID} is the one value made without that check, on purpose.
     *
     * @param value The count of minor units.
     */
    private UnitValue(final BigInteger value) {
        this.value = value;
    }

    /**
     * Creates a unit value from a count of minor units, e.g. {@code valueOf(435)} for 4.35 USD.
     *
     * @param longValue The count; not negative.
     *
     * @return The unit value.
     *
     * @throws ValueOfLongNegativeException When longValue is less than zero.
     */
    public static UnitValue valueOf(final long longValue) {
        if (longValue < 0) {
            throw new ValueOfLongNegativeException();
        }
        final BigInteger bigInteger = BigInteger.valueOf(longValue);
        return new UnitValue(bigInteger);
    }

    /**
     * Creates a unit value from a count of minor units, for counts beyond {@code long}.
     * <p>
     * Also the Jackson creator that reads a unit value from JSON, e.g. {@code "unitValue" : 25} in a physical currency
     * set file. A negative value in a file is rejected while the file is read, so the parser reports the file as one
     * it could not read (see {@code PhysicalSetConfigParser}); a zero value is read, and rejected by the data
     * validation of {@code PhysicalSetConfigParserResult}, which wants every piece positive.
     *
     * @param bigInteger The count; not negative.
     *
     * @return The unit value.
     *
     * @throws ValueOfBigIntegerNullException When bigInteger is null.
     * @throws ValueOfBigIntegerNegativeException When bigInteger is negative.
     */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    static UnitValue valueOf(final BigInteger bigInteger) {
        if (bigInteger == null) {
            throw new ValueOfBigIntegerNullException();
        }
        if (bigInteger.signum() < 0) {
            throw new ValueOfBigIntegerNegativeException();
        }
        return new UnitValue(bigInteger);
    }

    /**
     * The number of decimals of a currency's minor unit: how far the decimal point moves between an amount and its
     * unit value, e.g. 2 for USD (1.00 USD is 100 cents), 0 for JPY, 3 for KWD.
     * <p>
     * Why not {@link Currency#getDefaultFractionDigits()} as is: it is -1 for a currency with no fixed minor unit,
     * e.g. {@code XXX} ("no currency") or {@code XAU} (gold), and moving the decimal point by -1 moves it the other
     * way, so 5 units would be written as 50 and the input 5 read as half a unit. Such a currency has no smaller unit
     * than the whole one, so it is counted in whole units: 0 decimals.
     *
     * @param currency The currency, e.g. USD.
     *
     * @return The number of decimals; 0 or more.
     */
    static int fractionDigitsOf(final Currency currency) {
        final int defaultFractionDigits = currency.getDefaultFractionDigits();
        return Math.max(0, defaultFractionDigits);
    }

    /**
     * Creates a unit value from an amount, by the currency's minor unit, e.g. USD and 4.35 give 435; JPY and 900 give
     * 900.
     *
     * @param currency The currency, which says how far to move the decimal point; see
     * {@link #fractionDigitsOf(Currency)}.
     * @param bigDecimal The amount; not negative.
     *
     * @return The unit value.
     *
     * @throws ValueOfCurrencyNullException When currency is null.
     * @throws ValueOfBigDecimalNullException When bigDecimal is null.
     * @throws ValueOfBigDecimalNegativeException When bigDecimal is negative.
     * @throws ValueOfBigDecimalTooManyDecimalsException When bigDecimal has more decimals than the currency's minor
     * unit, e.g. 1.005 USD.
     */
    static UnitValue valueOf(final Currency currency, final BigDecimal bigDecimal) {
        if (currency == null) {
            throw new ValueOfCurrencyNullException();
        }
        if (bigDecimal == null) {
            throw new ValueOfBigDecimalNullException();
        }
        if (bigDecimal.compareTo(BigDecimal.ZERO) < 0) {
            throw new ValueOfBigDecimalNegativeException();
        }

        final int fractionDigits = fractionDigitsOf(currency);
        final BigDecimal bigDecimalUnitValue = bigDecimal.movePointRight(fractionDigits);
        try {
            final BigInteger bigInteger = bigDecimalUnitValue.toBigIntegerExact();
            return new UnitValue(bigInteger);
        }
        catch (final ArithmeticException arithmeticException) {
            final String message = new TextStringBuilder()
                    .appendln("fractional part remains during UnitValue conversion")
                    .append(" Currency => ").appendln(currency)
                    .append(" Currency fraction digits => ").appendln(fractionDigits)
                    .append(" BigDecimal value => ").appendln(bigDecimal)
                    .get();
            throw new ValueOfBigDecimalTooManyDecimalsException(message, arithmeticException);
        }
    }

    /**
     * The count as a {@link BigInteger}, for arithmetic this class does not offer, e.g. dividing by a piece's value to
     * count pieces. Also what Jackson writes for a unit value: the plain number, e.g. {@code 25}.
     *
     * @return The count of minor units.
     */
    @JsonValue
    public BigInteger toBigInteger() {
        return this.value;
    }

    /**
     * Whether this value is zero, e.g. the change for exact payment, which needs no pieces.
     *
     * @return {@code true} when this value is zero; otherwise, {@code false}.
     */
    public boolean isZero() {
        return this.value.signum() == 0;
    }

    /**
     * Whether this value is above zero, e.g. for a piece's value, which must be.
     *
     * @return {@code true} when this value is positive; otherwise, {@code false}.
     */
    public boolean isPositive() {
        return this.value.signum() > 0;
    }

    /**
     * Whether this value is zero or below.
     *
     * @return {@code true} when this value is zero or negative; otherwise, {@code false}.
     */
    public boolean isNonPositive() {
        return ! this.isPositive();
    }

    /**
     * Adds a unit value, e.g. 100 plus 25 is 125.
     *
     * @param addend The unit value to add.
     *
     * @return The sum.
     *
     * @throws ValueOfBigIntegerNegativeException When the sum is negative, which only {@link #INVALID} can cause.
     */
    UnitValue add(final UnitValue addend) {
        final BigInteger sum = this.value.add(addend.value);
        return valueOf(sum);
    }

    /**
     * Subtracts a unit value, e.g. 100 minus 25 is 75.
     *
     * @param subtrahend The unit value to subtract.
     *
     * @return The difference.
     *
     * @throws SubtractNegativeDifferenceException When the difference would be negative, e.g. 100 minus 250; a unit
     * value is a count, and there is no negative count of coins.
     */
    UnitValue subtract(final UnitValue subtrahend) {
        final BigInteger difference = this.value.subtract(subtrahend.value);
        if (difference.signum() < 0) {
            throw new SubtractNegativeDifferenceException(this, subtrahend);
        }
        return new UnitValue(difference);
    }

    /**
     * Multiplies by a count, e.g. a quarter's 25 times 3 quarters is 75.
     *
     * @param count How many times to take this value; not negative.
     *
     * @return The product.
     *
     * @throws ValueOfBigIntegerNegativeException When count is negative.
     */
    UnitValue multiply(final long count) {
        final BigInteger countBigInteger = BigInteger.valueOf(count);
        final BigInteger product = this.value.multiply(countBigInteger);
        return valueOf(product);
    }

    /**
     * How many whole times a divisor fits into this value, e.g. 65 divided by 25 is 2; the remainder is dropped.
     *
     * @param divisor The value to divide by, e.g. a piece's value; positive.
     *
     * @return The quotient, a plain count, not an amount.
     *
     * @throws ArithmeticException When divisor is zero.
     */
    public BigInteger divide(final UnitValue divisor) {
        return this.value.divide(divisor.value);
    }

    /**
     * Whether this value is a whole multiple of a divisor, e.g. 30 is a multiple of 5 and 32 is not.
     *
     * @param divisor The divisor; positive.
     *
     * @return {@code true} when the division leaves no remainder; otherwise, {@code false}.
     *
     * @throws ArithmeticException When divisor is zero.
     */
    public boolean isMultipleOf(final UnitValue divisor) {
        final BigInteger remainder = this.value.remainder(divisor.value);
        return remainder.signum() == 0;
    }

    /**
     * Compares the counts, e.g. 25 is less than 100.
     *
     * @param other The unit value to compare with.
     *
     * @return A negative number, zero, or a positive number as this value is less than, equal to, or greater than
     * other.
     */
    @Override
    public int compareTo(final UnitValue other) {
        return this.value.compareTo(other.value);
    }

    /**
     * The count in decimal digits, e.g. {@code "435"}, as {@link BigInteger#toString()} writes it; used in messages.
     *
     * @return The count as text.
     */
    @Override
    public String toString() {
        return this.value.toString();
    }

    /**
     * Thrown by {@link #valueOf(long)} when the value is negative.
     */
    public static final class ValueOfLongNegativeException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ValueOfLongNegativeException() {
            super("value must be non-negative");
        }
    }

    /**
     * Thrown by {@link #valueOf(BigInteger)} when the value is {@code null}.
     */
    public static final class ValueOfBigIntegerNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ValueOfBigIntegerNullException() {
            super("bigInteger must not be null");
        }
    }

    /**
     * Thrown by {@link #valueOf(BigInteger)} when the value is negative, e.g. {@code "unitValue" : -5} in a physical
     * currency set file.
     */
    public static final class ValueOfBigIntegerNegativeException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ValueOfBigIntegerNegativeException() {
            super("bigInteger must be non-negative");
        }
    }

    /**
     * Thrown by {@link #valueOf(Currency, BigDecimal)} when the currency is {@code null}.
     */
    public static final class ValueOfCurrencyNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ValueOfCurrencyNullException() {
            super("currency must not be null");
        }
    }

    /**
     * Thrown by {@link #valueOf(Currency, BigDecimal)} when the amount is {@code null}.
     */
    public static final class ValueOfBigDecimalNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ValueOfBigDecimalNullException() {
            super("bigDecimal must not be null");
        }
    }

    /**
     * Thrown by {@link #valueOf(Currency, BigDecimal)} when the amount is negative, e.g. a user typed {@code -1.00}.
     */
    public static final class ValueOfBigDecimalNegativeException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        ValueOfBigDecimalNegativeException() {
            super("bigDecimal must be non-negative");
        }
    }

    /**
     * Thrown by {@link #valueOf(Currency, BigDecimal)} when the amount has more decimals than the currency's minor
     * unit, e.g. 1.005 USD.
     */
    public static final class ValueOfBigDecimalTooManyDecimalsException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        ValueOfBigDecimalTooManyDecimalsException(final String message, final Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * Thrown by {@link #subtract(UnitValue)} when the difference would be negative, e.g. 100 minus 250. Not invalid
     * input: the validator rejects a tendered value below the owed value before any change is calculated, so this
     * means a programming error.
     */
    public static final class SubtractNegativeDifferenceException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        SubtractNegativeDifferenceException(final UnitValue minuend, final UnitValue subtrahend) {
            super("the difference must not be negative: " + minuend + " - " + subtrahend);
        }
    }
}
