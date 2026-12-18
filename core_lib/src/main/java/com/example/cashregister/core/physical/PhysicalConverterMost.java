package com.example.cashregister.core.physical;

import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import com.example.cashregister.core.money.UnitValue;
import org.apache.commons.collections4.SortedMultiSet;
import org.apache.commons.collections4.multiset.TreeMultiSet;
import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.util.Currency;
import java.util.SortedSet;

/**
 * Converts a currency value into the most pieces possible: all of the smallest piece, e.g. 0.65 USD as 65 pennies.
 */
@Component(PhysicalConverterMost.QUALIFIER)
public final class PhysicalConverterMost extends PhysicalConverterBase {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.physical.PhysicalConverterMost";

    /**
     * Creates the one instance; only Spring calls it.
     */
    private PhysicalConverterMost() {
    }

    /**
     * Converts the currency value to the most possible pieces of physical currency: all of the smallest piece.
     * <p>
     * The count is found with one division, instead of adding one piece at a time, so the work does not depend on the
     * value: e.g. USD $12.34 is {@code 1234 / 1 = 1234} pennies. Adding one piece at a time would take about 10^14
     * steps for $10^12 in pennies.
     *
     * @param currencyValue The currency value to convert.
     *
     * @return The multiset of physical currency.
     *
     * @throws ArithmeticException When the count does not fit in an {@code int}, the most a multiset can count; the
     * calculator reports it as a failed result. The value limit checked in {@code CalculateChangeArgsValidator} keeps
     * counts within that.
     */
    @Override
    protected SortedMultiSet<PhysicalCurrency> convertToPhysicalCurrencyImpl(final CurrencyValue currencyValue) {
        final SortedMultiSet<PhysicalCurrency> changeMultiSet = new TreeMultiSet<>();
        final Currency currency = currencyValue.getCurrency();

        final SortedSet<PhysicalCurrency> physicalSet = this.getPhysicalSetMap().get(currency);
        /* the last piece in the set is the smallest value */
        final PhysicalCurrency smallestPhysicalCurrency = physicalSet.last();

        /* exact: PhysicalSetMap.checkRepresentation checked that the value is a multiple of the
            smallest piece, i.e. that the pieces can make it at all */
        final UnitValue smallestValue = smallestPhysicalCurrency
                .getCurrencyValue()
                .getUnitValue();
        final BigInteger quotient = currencyValue.getUnitValue().divide(smallestValue);
        final int count = quotient.intValueExact();
        changeMultiSet.add(smallestPhysicalCurrency, count);
        return changeMultiSet;
    }
}
