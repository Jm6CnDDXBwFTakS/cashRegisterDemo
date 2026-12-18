package com.example.cashregister.core.physical;

import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import org.apache.commons.collections4.SortedMultiSet;

import java.util.SortedSet;

/**
 * Finds the fewest pieces of physical currency for a value, for one physical currency set. {@link PhysicalSetMap}
 * creates one for each set when it loads, with {@link #create(SortedSet)}, and caches it;
 * {@link PhysicalConverterFewest} uses it.
 * <p>
 * There are two kinds, chosen by whether the set is <i>canonical</i> (see {@link PearsonCanonicalCheck}, and
 * {@linkplain com.example.cashregister.core.physical the package description} for why it matters):
 * <ul>
 *   <li>{@link GreedyFewest}, for a canonical set, e.g. USD: always take the largest piece that fits.</li>
 *   <li>{@link TableFewest}, for a non-canonical set, e.g. TJS: look the answer up in tables built at load.</li>
 * </ul>
 */
sealed interface FewestPieces permits GreedyFewest, TableFewest {
    /**
     * Creates the fewest pieces finder for a physical currency set: tests whether it is canonical, and builds the
     * tables if it is not.
     *
     * @param physicalSet The physical currency set, largest first; already validated.
     *
     * @return {@link GreedyFewest} for a canonical set; {@link TableFewest} for a non-canonical set.
     *
     * @throws PieceUnits.CreateNotMultipleOfSmallestException When a piece is not a multiple of the smallest piece.
     * @throws TableFewest.CheckTableSizeTooLargeException When the set is non-canonical and a table would be too large.
     */
    static FewestPieces create(final SortedSet<PhysicalCurrency> physicalSet) {
        final PieceUnits units = PieceUnits.create(physicalSet);
        final long[] values = units.values();
        if (PearsonCanonicalCheck.isCanonical(values)) {
            return new GreedyFewest(physicalSet);
        }
        return TableFewest.create(units);
    }

    /**
     * Converts a currency value into the fewest pieces of this set.
     *
     * @param currencyValue The currency value; already validated by
     * {@link PhysicalSetMap#checkRepresentation(CurrencyValue, java.util.function.Supplier)}, so it is positive, in
     * this set's currency, and a multiple of the smallest piece.
     *
     * @return The fewest pieces.
     */
    SortedMultiSet<PhysicalCurrency> fewest(final CurrencyValue currencyValue);
}
