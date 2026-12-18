package com.example.cashregister.core.physical;

import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import org.apache.commons.collections4.SortedMultiSet;
import org.apache.commons.collections4.multiset.TreeMultiSet;
import org.springframework.stereotype.Component;

import java.util.Currency;
import java.util.List;
import java.util.SortedSet;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Converts a currency value into a random mix of physical pieces, e.g. $0.30 as three dimes one time and as a quarter
 * and a nickel the next.
 * <p>
 * The concept: greedy with a random pick. While the largest remaining piece still fits, add a random piece from that
 * piece down to the smallest, which all fit too; then drop the largest and repeat. Why it always ends at exactly zero:
 * every piece of a set is a multiple of its smallest piece (checked when the sets load, see
 * {@link PhysicalSetConfigParserResult}), and so is every value converted (checked by
 * {@link PhysicalSetMap#checkRepresentation(CurrencyValue, java.util.function.Supplier)}).
 *
 * @see PhysicalCurrency
 */
@Component(PhysicalConverterRandom.QUALIFIER)
public final class PhysicalConverterRandom extends PhysicalConverterBase {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.physical.PhysicalConverterRandom";

    /**
     * Creates the one instance; only Spring calls it. It takes no {@link PhysicalSetMap}: Spring sets that in the base
     * class, as for the other converters (see {@link PhysicalConverterBase}).
     */
    private PhysicalConverterRandom() {
    }

    /**
     * Converts the currency value to a random multiset of physical currency; see the class Javadoc for how.
     *
     * @param currencyValue The currency value to convert.
     *
     * @return The multiset of physical currency.
     */
    @Override
    protected SortedMultiSet<PhysicalCurrency> convertToPhysicalCurrencyImpl(final CurrencyValue currencyValue) {
        final Currency currency = currencyValue.getCurrency();
        final SortedSet<PhysicalCurrency> physicalCurrencySet = this.getPhysicalSetMap().get(currency);
        /* largest first, as physical currency sorts */
        final List<PhysicalCurrency> pieces = List.copyOf(physicalCurrencySet);
        final ThreadLocalRandom random = ThreadLocalRandom.current();

        final SortedMultiSet<PhysicalCurrency> changeMultiSet = new TreeMultiSet<>();
        CurrencyValue remaining = currencyValue;
        for (int largest = 0; largest < pieces.size(); largest++) {
            final PhysicalCurrency largestPiece = pieces.get(largest);
            while (remaining.greaterThanOrEqualTo(largestPiece)) {
                final int randomIndex = random.nextInt(largest, pieces.size());
                final PhysicalCurrency piece = pieces.get(randomIndex);
                remaining = remaining.subtract(piece);
                changeMultiSet.add(piece);
            }
        }
        return changeMultiSet;
    }
}
