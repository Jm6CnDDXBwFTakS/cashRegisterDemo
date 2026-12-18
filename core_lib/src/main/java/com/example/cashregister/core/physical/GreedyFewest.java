package com.example.cashregister.core.physical;

import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import org.apache.commons.collections4.SortedMultiSet;
import org.apache.commons.collections4.multiset.TreeMultiSet;

import java.math.BigInteger;
import java.util.SortedSet;

/**
 * Finds the fewest pieces for a canonical set (see {@link PearsonCanonicalCheck}) by always taking the largest piece
 * that fits, which is what "canonical" means. E.g. USD $0.41 is a quarter, a dime, a nickel, and a penny.
 */
final class GreedyFewest implements FewestPieces {
    /**
     * The physical currency set, largest first.
     */
    private final SortedSet<PhysicalCurrency> physicalSet;

    /**
     * Creates the finder for one set; {@link FewestPieces#create(SortedSet)} calls it once it has found the set
     * canonical.
     *
     * @param physicalSet The physical currency set, largest first; canonical.
     */
    GreedyFewest(final SortedSet<PhysicalCurrency> physicalSet) {
        this.physicalSet = physicalSet;
    }

    /**
     * Converts the currency value into pieces, largest piece first.
     * <p>
     * Each piece's whole count is found with one division, instead of adding one piece at a time, so the work depends
     * on the number of kinds of piece, not on the value: e.g. USD $1,234.56 is {@code 123456 / 10000 = 12} hundred
     * dollar bills, then the remainder, {@code 3456}, goes to the next piece. Adding one piece at a time would take
     * about 10^10 steps for $10^12 in hundred dollar bills.
     *
     * @param currencyValue The currency value to convert.
     *
     * @return The fewest pieces.
     *
     * @throws ArithmeticException When a piece's count does not fit in an {@code int}, the most a multiset can count;
     * the calculator reports it as a failed result. The value limit checked in
     * {@code CalculateChangeArgsValidator} keeps counts far below that.
     */
    @Override
    public SortedMultiSet<PhysicalCurrency> fewest(final CurrencyValue currencyValue) {
        final SortedMultiSet<PhysicalCurrency> changeMultiSet = new TreeMultiSet<>();
        BigInteger remaining = currencyValue.getUnitValue().toBigInteger();
        /* physical currency sorts from largest value to smallest value */
        for (final PhysicalCurrency piece : this.physicalSet) {
            final BigInteger pieceValue = piece.getCurrencyValue()
                    .getUnitValue()
                    .toBigInteger();
            final BigInteger[] countAndRemainder = remaining.divideAndRemainder(pieceValue);
            final int count = countAndRemainder[0].intValueExact();
            changeMultiSet.add(piece, count);
            remaining = countAndRemainder[1];
        }
        return changeMultiSet;
    }
}
