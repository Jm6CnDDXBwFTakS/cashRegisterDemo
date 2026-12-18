package com.example.cashregister.core.money;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import com.example.cashregister.core.shared.math.BigDecimalUtils;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.text.NumberFormat;
import java.util.Currency;
import java.util.Locale;

/**
 * An amount of money: a currency and a count of its minor units, e.g. {@code $4.35 (USD)} is USD and 435 cents.
 * Immutable.
 * <p>
 * Why whole minor units rather than a {@link BigDecimal} amount: change is counted in pieces, and pieces are whole
 * minor units, so every sum, difference and divisibility check is exact integer arithmetic with no scale or rounding
 * to get wrong. Amounts of different currencies are never mixed: the arithmetic and comparisons throw instead.
 */
@Builder
@Getter
@EqualsAndHashCode
public final class CurrencyValue implements Comparable<CurrencyValue> {
    /**
     * The currency of {@link #INVALID}: {@code XXX}, the ISO 4217 code for "no currency", so it never matches a real
     * amount's currency. Declared before {@link #INVALID}, which needs it during class initialization.
     *
     * @see Currency#getInstance(String)
     */
    public static final Currency INVALID_CURRENCY = Currency.getInstance("XXX");

    /**
     * An invalid currency value: a placeholder for a value a parser could not read, with a unit value of
     * {@link UnitValue#INVALID} and a currency of {@link #INVALID_CURRENCY}. It is never a real
     * amount; the JSON output writes it as {@code null} (see {@code ResultOutput}).
     *
     * @see UnitValue#INVALID
     */
    public static final CurrencyValue INVALID =
            new CurrencyValue(UnitValue.INVALID, INVALID_CURRENCY);

    // Lombok copies a field's Javadoc to the getter and builder method it generates: the @param tag goes to the
    // builder method and the @return tag to the getter (the field itself keeps neither).
    /**
     * The unit value for this currency value.
     *
     * @param unitValue The unit value for this currency value.
     * @return The unit value for this currency value.
     *
     * @see UnitValue
     */
    @lombok.NonNull
    private final UnitValue unitValue;
    /**
     * The currency of the currency value.
     *
     * @param currency The currency of the currency value.
     * @return The currency of the currency value.
     *
     * @see Currency
     */
    @lombok.NonNull
    private final Currency currency;

    /**
     * Starts building a currency value; e.g. {@code CurrencyValue.builder().currencyCode("USD").unitValueAsLong(150)
     * .build()} for $1.50.
     * <p>
     * Written here, rather than left to Lombok's {@code @Builder}, only so it can carry this Javadoc; Lombok skips
     * generating a builder method that already exists.
     *
     * @return A new, empty builder.
     */
    public static CurrencyValueBuilder builder() {
        return new CurrencyValueBuilder();
    }

    /**
     * A zero amount in the currency, e.g. the start of a sum.
     *
     * @param currency The currency to use.
     *
     * @return A currency value with a unit value of zero and with the provided currency.
     */
    public static CurrencyValue getZero(final Currency currency) {
        return CurrencyValue.builder()
                .currency(currency)
                .unitValueAsLong(0)
                .build()
                ;
    }

    /**
     * Compares two amounts of the same currency, e.g. 1.00 USD is less than 2.00 USD; amounts of different currencies
     * have no order, so comparing them throws.
     *
     * @param right The currency value to compare.
     *
     * @return -1 when this currency value is less than the provided value, 0 when this currency value equals the
     * provided value, and 1 when this currency value is greater than the provided value.
     *
     * @throws CompareToNullRightValueException When right is null.
     * @throws CompareToDifferentCurrencyException When this and right have different currencies.
     */
    @Override
    public int compareTo(final CurrencyValue right) {
        if (right == null) {
            throw new CompareToNullRightValueException();
        }
        if (! this.hasSameCurrency(right)) {
            throw new CompareToDifferentCurrencyException();
        }

        return this.getUnitValue().compareTo(right.getUnitValue());
    }

    /**
     * Subtracts the subtrahend from this currency value and returns the result in a new currency value object.
     *
     * @param subtrahend The subtrahend to subtract.
     *
     * @return The difference of this minus the subtrahend.
     *
     * @throws SubtractCurrencyValueNullSubtrahendException When subtrahend is null.
     * @throws SubtractCurrencyValueDifferentCurrencyException When subtrahend and this have a different currency.
     * @throws UnitValue.SubtractNegativeDifferenceException When the difference is negative, e.g. 1.00 minus 2.00.
     */
    public CurrencyValue subtract(final CurrencyValue subtrahend) {
        if (subtrahend == null) {
            throw new SubtractCurrencyValueNullSubtrahendException();
        }
        if (! this.hasSameCurrency(subtrahend)) {
            throw new SubtractCurrencyValueDifferentCurrencyException();
        }
        final UnitValue difference = this.getUnitValue().subtract(subtrahend.getUnitValue());
        final CurrencyValue currencyValue = CurrencyValue.builder()
                .unitValue(difference)
                .currency(this.currency)
                .build()
                ;
        return currencyValue;
    }

    /**
     * Subtracts a piece's value from this currency value, e.g. 0.65 USD minus a quarter is 0.40 USD.
     *
     * @param subtrahend The piece to subtract.
     *
     * @return The difference of this minus the subtrahend.
     *
     * @throws SubtractPhysicalCurrencyNullSubtrahendException When subtrahend is null.
     * @throws SubtractCurrencyValueDifferentCurrencyException When subtrahend and this have a different currency.
     * @throws UnitValue.SubtractNegativeDifferenceException When the difference is negative, e.g. 0.10 minus a quarter.
     */
    public CurrencyValue subtract(final PhysicalCurrency subtrahend) {
        if (subtrahend == null) {
            throw new SubtractPhysicalCurrencyNullSubtrahendException();
        }
        final CurrencyValue subtrahendValue = subtrahend.getCurrencyValue();
        return this.subtract(subtrahendValue);
    }

    /**
     * Checks if this is less than the provided value.
     *
     * @param right The value to compare.
     *
     * @return {@code true}, if this is less than right; otherwise, {@code false}.
     *
     * @throws CompareToNullRightValueException When right is null.
     * @throws CompareToDifferentCurrencyException When this and right have different currencies.
     */
    public boolean lessThan(final CurrencyValue right) {
        return this.compareTo(right) < 0;
    }

    /**
     * Checks if this is greater than or equal to the provided value.
     *
     * @param right The value to compare.
     *
     * @return {@code true}, if this is greater than or equal to right; otherwise, {@code false}.
     *
     * @throws CompareToNullRightValueException When right is null.
     * @throws CompareToDifferentCurrencyException When this and right have different currencies.
     */
    public boolean greaterThanOrEqualTo(final CurrencyValue right) {
        return this.compareTo(right) >= 0;
    }

    /**
     * Checks if this is greater than or equal to the provided value.
     *
     * @param right The value to compare.
     *
     * @return {@code true}, if this is greater than or equal to right; otherwise, {@code false}.
     *
     * @throws GreaterThanOrEqualToPhysicalCurrencyNullRightException When right is null.
     * @throws CompareToDifferentCurrencyException When right has a different currency.
     */
    public boolean greaterThanOrEqualTo(final PhysicalCurrency right) {
        if (right == null) {
            throw new GreaterThanOrEqualToPhysicalCurrencyNullRightException();
        }
        final CurrencyValue rightValue = right.getCurrencyValue();
        return this.greaterThanOrEqualTo(rightValue);
    }

    /**
     * Checks if this and right have the same currency.
     *
     * @param right The value to compare; may be {@code null}.
     *
     * @return {@code true}, if this and right have the same currency; otherwise, {@code false}, also when right is
     * {@code null}.
     */
    public boolean hasSameCurrency(final CurrencyValue right) {
        if (right == null) {
            return false;
        }
        return this.getCurrency().equals(right.getCurrency());
    }

    /**
     * Checks if this and right have the same currency.
     *
     * @param right The piece to compare; may be {@code null}.
     *
     * @return {@code true}, if this and right have the same currency; otherwise, {@code false}, also when right is
     * {@code null}.
     */
    public boolean hasSameCurrency(final PhysicalCurrency right) {
        if (right == null) {
            return false;
        }
        return this.hasSameCurrency(right.getCurrencyValue());
    }

    /**
     * Checks if this is evenly divisible by the divisor.
     *
     * @param divisor The divisor to check.
     *
     * @return {@code true}, if this is evenly divisible by the divisor; otherwise, {@code false}.
     *
     * @throws IsDivisibleByBigIntegerNullDivisorException When divisor is null.
     */
    public boolean isDivisibleBy(final BigInteger divisor) {
        if (divisor == null) {
            throw new IsDivisibleByBigIntegerNullDivisorException();
        }
        final BigInteger unitValue = this.getUnitValue().toBigInteger();
        final BigInteger remainder = unitValue.remainder(divisor);
        return remainder.signum() == 0;
    }

    /**
     * Checks if this is evenly divisible by the divisor.
     *
     * @param divisor The divisor to check.
     *
     * @return {@code true}, if this is evenly divisible by the divisor; otherwise, {@code false}.
     *
     * @throws IsDivisibleByCurrencyValueNullDivisorException When divisor is null.
     * @throws IsDivisibleByCurrencyValueDifferentCurrencyException When this and divisor have different currencies.
     */
    public boolean isDivisibleBy(final CurrencyValue divisor) {
        if (divisor == null) {
            throw new IsDivisibleByCurrencyValueNullDivisorException();
        }
        if (! this.hasSameCurrency(divisor)) {
            throw new IsDivisibleByCurrencyValueDifferentCurrencyException();
        }
        return this.getUnitValue().isMultipleOf(divisor.getUnitValue());
    }

    /**
     * Checks if this is evenly divisible by the divisor.
     *
     * @param divisor The divisor to check.
     *
     * @return {@code true}, if this is evenly divisible by the divisor; otherwise, {@code false}.
     *
     * @throws IsDivisibleByPhysicalCurrencyNullDivisorException When divisor is null.
     * @throws IsDivisibleByCurrencyValueDifferentCurrencyException When this and divisor have different currencies.
     */
    public boolean isDivisibleBy(final PhysicalCurrency divisor) {
        if (divisor == null) {
            throw new IsDivisibleByPhysicalCurrencyNullDivisorException();
        }
        final CurrencyValue divisorValue = divisor.getCurrencyValue();
        return this.isDivisibleBy(divisorValue);
    }

    /**
     * Adds the addend to this value and returns the results in a new currency value object.
     *
     * @param addend The addend.
     *
     * @return The sum of this and addend.
     *
     * @throws AddCurrencyValueNullAddendException When addend is null.
     * @throws AddCurrencyValueDifferentCurrencyException When this and addend have different currencies.
     */
    CurrencyValue add(final CurrencyValue addend) {
        if (addend == null) {
            throw new AddCurrencyValueNullAddendException();
        }
        if (! this.hasSameCurrency(addend)) {
            throw new AddCurrencyValueDifferentCurrencyException();
        }
        final UnitValue sum = this.getUnitValue().add(addend.getUnitValue());
        final CurrencyValue currencyValue = CurrencyValue.builder()
                .unitValue(sum)
                .currency(this.currency)
                .build()
                ;
        return currencyValue;
    }

    /**
     * Formats this value in the JVM's default format locale, e.g. {@code "$0.01 (USD)"} on a JVM whose default locale
     * is en-US. For debuggers, log statements, and test-framework messages only; application code calls
     * {@link #toString(Locale)} (see {@link NoArgToStringCheck}).
     * <p>
     * Why not {@code CashRegisterProperties.getOutputLocale}: a value is not a Spring bean, so it could only find
     * the settings through a static lookup, which may find the wrong Spring context (see
     * {@code CalculateChangeResultsWriter.Factory}). The JVM default needs no context and is what a debugger user
     * expects.
     *
     * @return This value formatted in the JVM's default format locale.
     *
     * @see Locale#getDefault(Locale.Category)
     */
    @Override
    public String toString() {
        NoArgToStringCheck.check(CurrencyValue.class);
        final Locale locale = Locale.getDefault(Locale.Category.FORMAT);
        return this.toString(locale);
    }

    /**
     * Formats this value in the locale, with the currency's symbol and its code.
     * <p>
     * The locale decides the symbol and where it goes, the decimal mark, and digit grouping; the currency decides how
     * many decimals are shown, its ISO 4217 minor unit. Examples in en-US: {@code "$1,234.56 (USD)"},
     * {@code "¥900 (JPY)"}, {@code "KWD1.235 (KWD)"}; in de-DE: {@code "1,235 KWD (KWD)"}.
     * <p>
     * Why the decimals are set here: {@link NumberFormat#getCurrencyInstance(Locale)} sets the formatter up for the
     * locale's own currency, e.g. USD with 2 decimals for en-US, and {@link NumberFormat#setCurrency(Currency)} then
     * swaps the symbol but not the decimals. Without this, JPY would be written {@code "¥900.00"}, and KWD would be
     * rounded to 2 decimals, so 5 fils (0.005 KWD) would be written {@code "KWD0.00"}, which the input parser would
     * read back as a different value. Java itself formats this way when the locale names the currency, e.g.
     * {@code en-US-u-cu-jpy}. A currency without a fixed minor unit ({@link Currency#getDefaultFractionDigits()} is -1,
     * e.g. {@code XXX}) is written in whole units, with no decimals, as {@link UnitValue#fractionDigitsOf(Currency)}
     * counts it.
     *
     * @param locale The locale to format in.
     *
     * @return This value formatted in the locale.
     */
    public String toString(final Locale locale) {
        final NumberFormat numberFormat = NumberFormat.getCurrencyInstance(locale);
        numberFormat.setCurrency(this.getCurrency());

        final int fractionDigits = UnitValue.fractionDigitsOf(this.getCurrency());
        numberFormat.setMinimumFractionDigits(fractionDigits);
        numberFormat.setMaximumFractionDigits(fractionDigits);
        final BigInteger unitValue = this.getUnitValue().toBigInteger();
        final BigDecimal unitBigDecimal = new BigDecimal(unitValue);
        final BigDecimal bigDecimal = unitBigDecimal.movePointLeft(fractionDigits);
        final String currencyString = numberFormat.format(bigDecimal);

        final String message = String.format(
                "%s (%s)",
                currencyString,
                this.getCurrency());
        return message;
    }

    /**
     * Thrown by {@link #compareTo(CurrencyValue)} when right is {@code null}.
     */
    public static final class CompareToNullRightValueException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private CompareToNullRightValueException() {
            super("the right parameter to the `compareTo` method must not be null");
        }
    }

    /**
     * Thrown by {@link #compareTo(CurrencyValue)} when the two values have different currencies.
     */
    public static final class CompareToDifferentCurrencyException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private CompareToDifferentCurrencyException() {
            super("to be compared, the currency of the provided instances must match");
        }
    }

    /**
     * Thrown by {@link #subtract(CurrencyValue)} when the subtrahend is {@code null}.
     */
    public static final class SubtractCurrencyValueNullSubtrahendException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        SubtractCurrencyValueNullSubtrahendException() {
            super("subtrahend must not be null");
        }
    }

    /**
     * Thrown by {@link #subtract(CurrencyValue)} when the two values have different currencies.
     */
    public static final class SubtractCurrencyValueDifferentCurrencyException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        SubtractCurrencyValueDifferentCurrencyException() {
            super("minuend and subtrahend must be same currency");
        }
    }

    /**
     * Thrown by {@link #subtract(PhysicalCurrency)} when the subtrahend is {@code null}.
     */
    static final class SubtractPhysicalCurrencyNullSubtrahendException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        SubtractPhysicalCurrencyNullSubtrahendException() {
            super("subtrahend must not be null");
        }
    }

    /**
     * Thrown by {@link #greaterThanOrEqualTo(PhysicalCurrency)} when right is {@code null}.
     */
    static final class GreaterThanOrEqualToPhysicalCurrencyNullRightException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        GreaterThanOrEqualToPhysicalCurrencyNullRightException() {
            super("right PhysicalCurrency must not be null");
        }
    }

    /**
     * Thrown by {@link #isDivisibleBy(BigInteger)} when the divisor is {@code null}.
     */
    public static final class IsDivisibleByBigIntegerNullDivisorException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        IsDivisibleByBigIntegerNullDivisorException() {
            super("divisor must not be null");
        }
    }

    /**
     * Thrown by {@link #isDivisibleBy(CurrencyValue)} when the divisor is {@code null}.
     */
    public static final class IsDivisibleByCurrencyValueNullDivisorException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        IsDivisibleByCurrencyValueNullDivisorException() {
            super("divisor must not be null");
        }
    }

    /**
     * Thrown by {@link #isDivisibleBy(CurrencyValue)} when the two values have different currencies.
     */
    public static final class IsDivisibleByCurrencyValueDifferentCurrencyException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        IsDivisibleByCurrencyValueDifferentCurrencyException() {
            super("dividend and divisor must be same currency");
        }
    }

    /**
     * Thrown by {@link #isDivisibleBy(PhysicalCurrency)} when the divisor is {@code null}.
     */
    public static final class IsDivisibleByPhysicalCurrencyNullDivisorException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        IsDivisibleByPhysicalCurrencyNullDivisorException() {
            super("divisor must not be null");
        }
    }

    /**
     * Thrown by {@link #add(CurrencyValue)} when the addend is {@code null}.
     */
    static final class AddCurrencyValueNullAddendException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        AddCurrencyValueNullAddendException() {
            super("addend parameter must not be null");
        }
    }

    /**
     * Thrown by {@link #add(CurrencyValue)} when the two values have different currencies.
     */
    static final class AddCurrencyValueDifferentCurrencyException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        AddCurrencyValueDifferentCurrencyException() {
            super("addends must be same currency");
        }
    }

    //region Lombok `@Builder` overrides

    /**
     * Builds {@link CurrencyValue}; Lombok's {@code @Builder} generates the field-setting methods
     * ({@code unitValue(...)}, {@code currency(...)}) into this class, next to the helpers declared here.
     */
    public static final class CurrencyValueBuilder {
        /**
         * Creates an empty builder; use {@link CurrencyValue#builder()}.
         */
        CurrencyValueBuilder() {
        }

        /**
         * Builds the currency value from the values set on this builder.
         * <p>
         * Written here, rather than left to Lombok's {@code @Builder}, only so it can carry this Javadoc.
         *
         * @return The new currency value.
         *
         * @throws NullPointerException When the unit value or the currency was not set (both are {@code @NonNull}).
         */
        public CurrencyValue build() {
            return new CurrencyValue(this.unitValue, this.currency);
        }

        /**
         * Sets the unit value from a count of minor units, e.g. {@code 150} for 1.50 USD.
         *
         * @param unitValueAsLong The count of minor units; not negative.
         *
         * @return this builder.
         *
         * @see UnitValue#valueOf(long)
         */
        public CurrencyValueBuilder unitValueAsLong(final long unitValueAsLong) {
            final UnitValue unitValue = UnitValue.valueOf(unitValueAsLong);
            return this.unitValue(unitValue);
        }

        /**
         * Sets the unit value from a count of minor units, for counts beyond {@code long}.
         *
         * @param unitValueAsBigInteger The count of minor units; not negative.
         *
         * @return this builder.
         *
         * @see UnitValue#valueOf(BigInteger)
         */
        public CurrencyValueBuilder unitValueAsBigInteger(final BigInteger unitValueAsBigInteger) {
            final UnitValue unitValue = UnitValue.valueOf(unitValueAsBigInteger);
            return this.unitValue(unitValue);
        }

        /**
         * Sets the currency from its ISO 4217 code, e.g. {@code "USD"}.
         *
         * @param currencyCode The ISO 4217 currency code.
         *
         * @return this builder.
         *
         * @see Currency#getInstance(String)
         */
        public CurrencyValueBuilder currencyCode(final String currencyCode) {
            final Currency currency = Currency.getInstance(currencyCode);
            return this.currency(currency);
        }

        /**
         * Sets the currency and the unit value from an amount, e.g. USD and {@code 1.50} give 150 cents.
         *
         * @param currency The currency, which says how many decimals the amount may have.
         * @param bigDecimal The amount, e.g. {@code 1.50}.
         *
         * @return this builder.
         *
         * @see UnitValue#valueOf(Currency, BigDecimal)
         */
        public CurrencyValueBuilder currencyAndBigDecimal(final Currency currency, final BigDecimal bigDecimal) {
            final UnitValue unitValue = UnitValue.valueOf(currency, bigDecimal);
            return this
                    .currency(currency)
                    .unitValue(unitValue)
                    ;
        }

        /**
         * Sets the currency and the unit value from an amount as the user typed it, read in the locale, e.g.
         * {@code "1,50"} in de-DE gives 150 cents of EUR.
         *
         * @param currency The currency.
         * @param bigDecimalString The amount as typed, e.g. {@code "1.50"}.
         * @param locale The locale to read the amount in; see {@link BigDecimalUtils#valueOf(String, Locale)}.
         *
         * @return this builder.
         *
         * @throws CurrencyAndBigDecimalStringNullCurrencyException When currency is null.
         * @throws CurrencyAndBigDecimalStringBlankBigDecimalException When bigDecimalString is null, empty, or
         * whitespace.
         * @throws CurrencyAndBigDecimalStringNullLocaleException When locale is null.
         * @see #currencyAndBigDecimal(Currency, BigDecimal)
         */
        public CurrencyValueBuilder currencyAndBigDecimalString(
                final Currency currency,
                final String bigDecimalString,
                final Locale locale) {
            if (currency == null) {
                throw new CurrencyAndBigDecimalStringNullCurrencyException();
            }
            if (StringUtils.isBlank(bigDecimalString)) {
                throw new CurrencyAndBigDecimalStringBlankBigDecimalException();
            }
            if (locale == null) {
                throw new CurrencyAndBigDecimalStringNullLocaleException();
            }
            final BigDecimal bigDecimal = BigDecimalUtils.valueOf(bigDecimalString, locale);
            return this.currencyAndBigDecimal(currency, bigDecimal);
        }

        /**
         * Thrown by {@link #currencyAndBigDecimalString(Currency, String, Locale)} when the currency is {@code null}.
         */
        public static final class CurrencyAndBigDecimalStringNullCurrencyException extends CashRegisterExceptionBase {
            private static final long serialVersionUID = 1L;

            CurrencyAndBigDecimalStringNullCurrencyException() {
                super("currency must not be null");
            }
        }

        /**
         * Thrown by {@link #currencyAndBigDecimalString(Currency, String, Locale)} when the amount is {@code null},
         * empty, or whitespace.
         * <p>
         * Accepted imprecision: {@code null} counts as invalid input too, although {@code null} passed by code is a
         * programming error elsewhere (see {@link InvalidInputExceptionBase}). Here it usually comes from the user: a
         * JSON pair without {@code "owed"} reaches this method as {@code null}.
         */
        public static final class CurrencyAndBigDecimalStringBlankBigDecimalException
                extends InvalidInputExceptionBase {
            private static final long serialVersionUID = 1L;

            CurrencyAndBigDecimalStringBlankBigDecimalException() {
                super("bigDecimalString must not be null, empty, or whitespace");
            }
        }

        /**
         * Thrown by {@link #currencyAndBigDecimalString(Currency, String, Locale)} when the locale is {@code null}.
         */
        public static final class CurrencyAndBigDecimalStringNullLocaleException extends CashRegisterExceptionBase {
            private static final long serialVersionUID = 1L;

            CurrencyAndBigDecimalStringNullLocaleException() {
                super("locale must not be null");
            }
        }
    }

    //endregion
}
