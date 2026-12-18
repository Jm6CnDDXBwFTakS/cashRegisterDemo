package com.example.cashregister.core.physical;

import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import org.apache.commons.collections4.SortedMultiSet;
import org.springframework.stereotype.Component;

import java.util.Currency;

/**
 * Converts a currency value into the fewest pieces possible, e.g. 0.65 USD as two quarters, a dime and a nickel.
 * <p>
 * The work is done by the {@link FewestPieces} that {@link PhysicalSetMap} created and cached for the currency's set
 * at load: largest piece first for a canonical set, or precomputed tables for a non-canonical set, e.g. TJS; see
 * {@linkplain com.example.cashregister.core.physical the package description} for why.
 *
 * @see FewestPieces
 */
@Component(PhysicalConverterFewest.QUALIFIER)
public final class PhysicalConverterFewest extends PhysicalConverterBase {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.physical.PhysicalConverterFewest";

    /**
     * Creates the one instance; only Spring calls it.
     */
    private PhysicalConverterFewest() {
    }

    /**
     * Converts the currency value to the fewest possible pieces of physical currency, with the cached
     * {@link FewestPieces} for its set.
     *
     * @param currencyValue The currency value to convert.
     *
     * @return The multiset of physical currency.
     */
    @Override
    protected SortedMultiSet<PhysicalCurrency> convertToPhysicalCurrencyImpl(final CurrencyValue currencyValue) {
        final Currency currency = currencyValue.getCurrency();
        final FewestPieces fewestPieces = this.getPhysicalSetMap().getFewestPieces(currency);
        return fewestPieces.fewest(currencyValue);
    }
}
