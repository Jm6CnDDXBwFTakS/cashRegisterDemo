package com.example.cashregister.core.physical;

import com.example.cashregister.core.money.PhysicalCurrency;
import org.apache.commons.collections4.SortedMultiSet;

/**
 * The second table for converting values into the fewest pieces of a non-canonical set (see {@link TableFewest}): it
 * covers the few small values that cannot use the {@link RemainderTable}, i.e. those below
 * {@link RemainderTable#smallValueLimit()}.
 * <p>
 * It is built by plain dynamic programming: the fewest pieces for a value v are one piece p plus the fewest pieces for
 * v - p, for the best p. That is fine here because the limit is small; for TJS and most sets it is 0, and the table is
 * empty.
 * <p>
 * Example: for the made-up set {4, 3, 1} (not a real currency), the limit is 6, so this table covers 0 to 5; e.g. 2
 * is 1 + 1.
 */
final class SmallValueTable {
    /**
     * The pieces of the set.
     */
    private final PieceUnits units;
    /**
     * For each value, the number of the last piece of its fewest pieces; the rest are the fewest pieces for the value
     * minus that piece.
     */
    private final int[] lastPieces;

    /**
     * Private constructor; see {@link #build(PieceUnits, int)}.
     */
    private SmallValueTable(final PieceUnits units, final int[] lastPieces) {
        this.units = units;
        this.lastPieces = lastPieces;
    }

    /**
     * Builds the table.
     *
     * @param units The pieces of the set; the last is 1 unit, so every value can be made.
     * @param limit The table covers the values 0 to limit - 1.
     *
     * @return The table.
     */
    static SmallValueTable build(final PieceUnits units, final int limit) {
        final int[] fewestCounts = new int[limit];
        final int[] lastPieces = new int[limit];
        for (int value = 1; value < limit; value++) {
            fewestCounts[value] = Integer.MAX_VALUE;
            for (int pieceIndex = 0; pieceIndex < units.count(); pieceIndex++) {
                final long pieceValue = units.value(pieceIndex);
                if (pieceValue <= value) {
                    final int count = fewestCounts[value - (int) pieceValue] + 1;
                    if (count < fewestCounts[value]) {
                        fewestCounts[value] = count;
                        lastPieces[value] = pieceIndex;
                    }
                }
            }
        }
        return new SmallValueTable(units, lastPieces);
    }

    /**
     * Adds the fewest pieces for a small value.
     *
     * @param value The value, in units, below the limit.
     * @param changeMultiSet The multiset to add the pieces to; e.g. {4, 3, 1}, 2: two 1s.
     */
    void addPieces(final int value, final SortedMultiSet<PhysicalCurrency> changeMultiSet) {
        int currentValue = value;
        while (currentValue > 0) {
            final int pieceIndex = this.lastPieces[currentValue];
            changeMultiSet.add(this.units.piece(pieceIndex));
            currentValue -= (int) this.units.value(pieceIndex);
        }
    }
}
