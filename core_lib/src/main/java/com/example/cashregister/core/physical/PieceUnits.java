package com.example.cashregister.core.physical;

import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import com.example.cashregister.core.money.UnitValue;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import org.apache.commons.text.TextStringBuilder;

import java.math.BigInteger;
import java.util.Currency;
import java.util.List;
import java.util.SortedSet;

/**
 * The pieces of one physical currency set, with each piece's value counted in units of the smallest piece, which is
 * what the fewest pieces algorithms work in.
 * <p>
 * Example: FJD's smallest piece is the 5 cent coin, so it is 1 unit, the 10 cent coin is 2 units, the 1 dollar coin
 * is 20 units, and FJD 0.95 is 19 units. For USD the smallest piece is the penny, so units are simply cents.
 * <p>
 * Counting in units is exact because every piece is a multiple of the smallest one (see
 * {@code PhysicalSetConfigParserResult}), and it keeps the tables as small as possible. Pieces are numbered from 0,
 * largest first (the natural order of {@link PhysicalCurrency}), so piece 0 is the largest, and the last piece is
 * always 1 unit.
 */
final class PieceUnits {
    /**
     * The currency of the set, for messages.
     */
    private final Currency currency;
    /**
     * The pieces, largest first.
     */
    private final List<PhysicalCurrency> pieces;
    /**
     * The value of each piece in units, in the same order as {@link #pieces}.
     */
    private final long[] values;
    /**
     * The unit value of the smallest piece, i.e. the size of one unit.
     */
    private final UnitValue smallestUnitValue;

    /**
     * Private constructor; see {@link #create(SortedSet)}.
     */
    private PieceUnits(
            final Currency currency,
            final List<PhysicalCurrency> pieces,
            final long[] values,
            final UnitValue smallestUnitValue) {
        this.currency = currency;
        this.pieces = pieces;
        this.values = values;
        this.smallestUnitValue = smallestUnitValue;
    }

    /**
     * Counts the pieces of a physical currency set in units of its smallest piece.
     *
     * @param physicalSet The physical currency set, largest first; already validated, so it is not empty, and all its
     * values are positive and unique.
     *
     * @return The pieces in units.
     *
     * @throws CreateNotMultipleOfSmallestException When a piece is not a multiple of the smallest piece (data
     * validation normally rejects such a set first; this checks again because the arithmetic depends on it).
     */
    static PieceUnits create(final SortedSet<PhysicalCurrency> physicalSet) {
        final List<PhysicalCurrency> pieces = List.copyOf(physicalSet);
        final Currency currency = pieces.getFirst()
                .getCurrencyValue()
                .getCurrency();
        final UnitValue smallestUnitValue = pieces.getLast()
                .getCurrencyValue()
                .getUnitValue();
        final BigInteger smallestCount = smallestUnitValue.toBigInteger();

        final long[] values = new long[pieces.size()];
        for (int index = 0; index < values.length; index++) {
            final BigInteger unitValue = pieces.get(index)
                    .getCurrencyValue()
                    .getUnitValue()
                    .toBigInteger();
            final BigInteger[] quotientAndRemainder = unitValue.divideAndRemainder(smallestCount);
            if (quotientAndRemainder[1].signum() != 0) {
                final String message = new TextStringBuilder()
                        .appendln("every piece must be a multiple of the smallest piece")
                        .append(" currency => ").appendln(currency)
                        .append(" smallest unit value => ").appendln(smallestUnitValue)
                        .append(" unit value => ").appendln(unitValue)
                        .get();
                throw new CreateNotMultipleOfSmallestException(message);
            }
            values[index] = quotientAndRemainder[0].longValueExact();
        }
        return new PieceUnits(currency, pieces, values, smallestUnitValue);
    }

    /**
     * The currency of the set, e.g. for the message when a table would be too large.
     *
     * @return The currency.
     */
    Currency getCurrency() {
        return this.currency;
    }

    /**
     * The number of pieces in the set; piece numbers go from 0 to one less than this.
     *
     * @return The number of pieces.
     */
    int count() {
        return this.values.length;
    }

    /**
     * A piece of the set.
     *
     * @param index The piece number, 0 being the largest.
     *
     * @return The piece.
     */
    PhysicalCurrency piece(final int index) {
        return this.pieces.get(index);
    }

    /**
     * The largest piece of the set, piece 0; e.g. the remainder table's answer is made up with some number of it.
     *
     * @return The largest piece.
     */
    PhysicalCurrency largestPiece() {
        return this.pieces.getFirst();
    }

    /**
     * The value of a piece, in units.
     *
     * @param index The piece number, 0 being the largest.
     *
     * @return The value in units.
     */
    long value(final int index) {
        return this.values[index];
    }

    /**
     * The value of the largest piece, in units.
     *
     * @return The value in units.
     */
    long largestValue() {
        return this.values[0];
    }

    /**
     * The values of all pieces, in units, largest first.
     *
     * @return A copy of the values.
     */
    long[] values() {
        return this.values.clone();
    }

    /**
     * Converts a currency value into units.
     *
     * @param currencyValue The currency value; a multiple of the smallest piece (checked by
     * {@link PhysicalSetMap#checkRepresentation(CurrencyValue, java.util.function.Supplier)}).
     *
     * @return The value in units; e.g. FJD 0.95 is 19.
     */
    BigInteger toUnits(final CurrencyValue currencyValue) {
        return currencyValue.getUnitValue().divide(this.smallestUnitValue);
    }

    /**
     * Thrown by {@link #create(SortedSet)} when a piece is not a multiple of the smallest piece.
     */
    static final class CreateNotMultipleOfSmallestException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private CreateNotMultipleOfSmallestException(final String message) {
            super(message);
        }
    }
}
