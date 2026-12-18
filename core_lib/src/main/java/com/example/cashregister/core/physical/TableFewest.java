package com.example.cashregister.core.physical;

import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import org.apache.commons.collections4.SortedMultiSet;
import org.apache.commons.collections4.multiset.TreeMultiSet;
import org.apache.commons.text.TextStringBuilder;

import java.math.BigInteger;
import java.util.Currency;

/**
 * Finds the fewest pieces for a non-canonical set (see {@link PearsonCanonicalCheck}), e.g. TJS, where taking the
 * largest piece first does not; see {@linkplain com.example.cashregister.core.physical the package description}.
 * <p>
 * In general, finding the fewest pieces is NP-hard, but it can be done with tables whose size depends on the pieces,
 * not on the value converted. Both are built once, when the set loads:
 * <ul>
 *   <li>the {@link RemainderTable}, with the cheapest other pieces for each remainder after dividing by the largest
 *   piece; converting a value is then a lookup plus some number of the largest piece;</li>
 *   <li>the {@link SmallValueTable}, for the few small values the remainder table cannot answer (none for TJS).</li>
 * </ul>
 * Each table is limited to {@link #MAX_TABLE_SIZE} entries, so that a set with very large pieces fails at load with a
 * clear message, instead of using too much memory.
 */
final class TableFewest implements FewestPieces {
    /**
     * The most entries a table may have, about 12 MB for the remainder table; e.g. a non-canonical set whose largest
     * piece is worth more than 1,000,000 times its smallest piece is rejected.
     */
    static final int MAX_TABLE_SIZE = 1_000_000;

    /**
     * The pieces of the set.
     */
    private final PieceUnits units;
    /**
     * See {@link RemainderTable}.
     */
    private final RemainderTable remainderTable;
    /**
     * See {@link SmallValueTable}.
     */
    private final SmallValueTable smallValueTable;

    /**
     * Private constructor; see {@link #create(PieceUnits)}.
     */
    private TableFewest(
            final PieceUnits units,
            final RemainderTable remainderTable,
            final SmallValueTable smallValueTable) {
        this.units = units;
        this.remainderTable = remainderTable;
        this.smallValueTable = smallValueTable;
    }

    /**
     * Builds both tables for a non-canonical set.
     *
     * @param units The pieces of the set.
     *
     * @return The fewest pieces finder for the set.
     *
     * @throws CheckTableSizeTooLargeException When a table would have more than {@link #MAX_TABLE_SIZE} entries.
     */
    static TableFewest create(final PieceUnits units) {
        checkTableSize(units.getCurrency(), "remainder table", units.largestValue());
        final RemainderTable remainderTable = RemainderTable.build(units);

        final long smallValueLimit = remainderTable.smallValueLimit();
        checkTableSize(units.getCurrency(), "small value table", smallValueLimit);
        final SmallValueTable smallValueTable = SmallValueTable.build(units, (int) smallValueLimit);

        return new TableFewest(units, remainderTable, smallValueTable);
    }

    /**
     * Converts a currency value into the fewest pieces: the remainder table's pieces for the value's remainder, then
     * the largest piece for the rest; or, for a small value the remainder table cannot answer, the small value table.
     * <p>
     * Example (TJS): 40 dirams is 20 + 20; 50,040 dirams is a 500 somoni note + 20 + 20.
     *
     * @param currencyValue The currency value; already validated by {@link PhysicalSetMap#checkRepresentation}, so it
     * is positive, in this set's currency, and a multiple of the smallest piece.
     *
     * @return The fewest pieces.
     */
    @Override
    public SortedMultiSet<PhysicalCurrency> fewest(final CurrencyValue currencyValue) {
        final BigInteger value = this.units.toUnits(currencyValue);
        final BigInteger largest = BigInteger.valueOf(this.units.largestValue());
        final int remainder = value.mod(largest)
                .intValueExact();
        final BigInteger remainderTotal = BigInteger.valueOf(this.remainderTable.total(remainder));

        final SortedMultiSet<PhysicalCurrency> changeMultiSet = new TreeMultiSet<>();
        if (remainderTotal.compareTo(value) <= 0) {
            this.remainderTable.addPieces(remainder, changeMultiSet);
            final int largestCount = value.subtract(remainderTotal)
                    .divide(largest)
                    .intValueExact();
            changeMultiSet.add(this.units.largestPiece(), largestCount);
        }
        else {
            this.smallValueTable.addPieces(value.intValueExact(), changeMultiSet);
        }
        return changeMultiSet;
    }

    /**
     * Checks that a table fits in {@link #MAX_TABLE_SIZE} entries.
     *
     * @param currency The currency, for the message.
     * @param tableName The table, for the message.
     * @param size The number of entries.
     *
     * @throws CheckTableSizeTooLargeException When size is more than {@link #MAX_TABLE_SIZE}.
     */
    private static void checkTableSize(final Currency currency, final String tableName, final long size) {
        if (size > MAX_TABLE_SIZE) {
            final String message = new TextStringBuilder()
                    .appendln("non-canonical physical currency set needs a fewest pieces table that is too large")
                    .append(" currency => ").appendln(currency)
                    .append(" table => ").appendln(tableName)
                    .append(" entries => ").appendln(size)
                    .append(" maximum entries => ").appendln(MAX_TABLE_SIZE)
                    .get();
            throw new CheckTableSizeTooLargeException(message);
        }
    }

    /**
     * Thrown by {@link #checkTableSize(Currency, String, long)} when a non-canonical set needs a table larger than
     * {@link #MAX_TABLE_SIZE} entries; the set is rejected when it loads.
     */
    static final class CheckTableSizeTooLargeException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private CheckTableSizeTooLargeException(final String message) {
            super(message);
        }
    }
}
