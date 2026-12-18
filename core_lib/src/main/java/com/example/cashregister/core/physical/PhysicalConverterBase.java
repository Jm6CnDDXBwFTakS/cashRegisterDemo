package com.example.cashregister.core.physical;

import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.money.CurrencySumUtils;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import com.example.cashregister.core.money.PhysicalCurrencyFormat;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import lombok.AccessLevel;
import lombok.Getter;
import org.apache.commons.collections4.MultiSetUtils;
import org.apache.commons.collections4.SortedMultiSet;
import org.apache.commons.text.TextStringBuilder;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Locale;

/**
 * The base of the converters, which turn a currency value into coins and notes, e.g. 0.65 USD into two quarters, a
 * dime and a nickel ({@link PhysicalConverterFewest}), 65 pennies ({@link PhysicalConverterMost}), or a random mix
 * ({@link PhysicalConverterRandom}).
 * <p>
 * The base checks the value before a subclass converts it, and checks the subclass's answer after. Its helpers are
 * fields set by Spring, so subclasses need no constructor parameters; the same reason as {@code InputParserBase}'s
 * validator.
 */
public abstract class PhysicalConverterBase {
    /**
     * The coins and notes of each currency, for the subclasses to choose from.
     *
     * @return The physical set map (Lombok copies this tag to the generated getter).
     */
    @Autowired
    @Getter(AccessLevel.PROTECTED)
    private PhysicalSetMap physicalSetMap;

    /**
     * The settings of this Spring context; the output locale formats the values in the total-mismatch message.
     */
    @Autowired
    private CashRegisterProperties cashRegisterProperties;

    /**
     * Creates the base part of a subclass; only subclasses call it.
     */
    protected PhysicalConverterBase() {
    }

    /**
     * Converts the provided currency value into a physical currency representation.
     * <p>
     * A zero currency value (exact change: the tendered value equals the owed value) is represented by no physical
     * currency at all, so an empty multiset is returned after checking that the currency itself is available. This is
     * handled here, before {@link PhysicalSetMap#checkRepresentation(CurrencyValue, java.util.function.Supplier)},
     * because that check requires a positive value (a zero value cannot be made of positive denominations, but it
     * needs none). Negative values are still rejected by that check.
     * <p>
     * Example: owed $1.00, tendered $1.00, so the difference is $0.00 and the change is {@code []}.
     * <p>
     * The result of {@link #convertToPhysicalCurrencyImpl(CurrencyValue)} is checked before it is returned: its pieces
     * must add up to exactly the currency value. This is a safety net that applies to every converter, so that a
     * converter bug shows up as an error instead of as wrong change; e.g. a converter which returned a single nickel
     * for $0.06 fails here instead of short-changing the customer by $0.01.
     *
     * @param currencyValue The currency value to convert.
     *
     * @return The multiset of physical currency; empty for a zero currency value.
     *
     * @throws ConvertToPhysicalCurrencyTotalMismatchException When the converted pieces do not add up to the currency
     * value.
     * @see PhysicalSetMap#checkRepresentation(CurrencyValue, java.util.function.Supplier)
     */
    public final SortedMultiSet<PhysicalCurrency> convertToPhysicalCurrency(final CurrencyValue currencyValue) {
        if (currencyValue != null && currencyValue.getUnitValue().isZero()) {
            this.physicalSetMap.checkRepresentation(currencyValue.getCurrency());
            return MultiSetUtils.emptySortedMultiSet();
        }
        this.physicalSetMap.checkRepresentation(currencyValue, this.cashRegisterProperties::getOutputLocale);

        final SortedMultiSet<PhysicalCurrency> changeMultiSet = this.convertToPhysicalCurrencyImpl(currencyValue);
        final CurrencyValue changeTotal = changeMultiSet.isEmpty()
                ? CurrencyValue.getZero(currencyValue.getCurrency())
                : CurrencySumUtils.sumPhysicalCurrency(changeMultiSet);
        if (! changeTotal.equals(currencyValue)) {
            /* the values are written in the configured output locale */
            final Locale outputLocale = this.cashRegisterProperties.getOutputLocale();
            final String message = new TextStringBuilder()
                    .appendln("converted physical currency does not add up to the currency value")
                    .append(" converter => ").appendln(this.getClass().getName())
                    .append(" currencyValue => ").appendln(currencyValue.toString(outputLocale))
                    .append(" changeTotal => ").appendln(changeTotal.toString(outputLocale))
                    .append(" changeMultiSet => ").appendln(PhysicalCurrencyFormat.format(changeMultiSet, outputLocale))
                    .get();
            throw new ConvertToPhysicalCurrencyTotalMismatchException(message);
        }
        return changeMultiSet;
    }

    /**
     * Converts a value the base has checked: positive (zero is handled by
     * {@link #convertToPhysicalCurrency(CurrencyValue)}) and a multiple of the currency's smallest piece.
     *
     * @param currencyValue The currency value to convert.
     *
     * @return The multiset of physical currency, whose pieces must add up to exactly the currency value (checked by
     * {@link #convertToPhysicalCurrency(CurrencyValue)}).
     */
    protected abstract SortedMultiSet<PhysicalCurrency> convertToPhysicalCurrencyImpl(
            final CurrencyValue currencyValue);

    /**
     * Thrown by {@link #convertToPhysicalCurrency(CurrencyValue)} when the pieces a converter chose do not add up to
     * the value: a bug in that converter, caught before it gives wrong change.
     */
    public static final class ConvertToPhysicalCurrencyTotalMismatchException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private ConvertToPhysicalCurrencyTotalMismatchException(final String message) {
            super(message);
        }
    }
}
