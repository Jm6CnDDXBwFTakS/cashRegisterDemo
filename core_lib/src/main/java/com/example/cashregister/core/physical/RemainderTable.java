package com.example.cashregister.core.physical;

import com.example.cashregister.core.money.PhysicalCurrency;
import org.apache.commons.collections4.SortedMultiSet;

import java.util.Arrays;
import java.util.PriorityQueue;

/**
 * The main table for converting values into the fewest pieces of a non-canonical set (see {@link TableFewest}).
 * <p>
 * <b>The idea.</b> Any way of making a value V is some number of the largest piece L, plus some other pieces with a
 * total T. Using k other pieces costs k + (V - T) / L pieces in all, which equals (V + w) / L, where w = k L - T is the
 * sum of (L - piece) over the other pieces. So the fewest pieces for V come from the other pieces with the smallest w,
 * among those whose total T has the same remainder as V when divided by L (and with T no more than V; see
 * {@link #smallValueLimit()}).
 * <p>
 * Only the remainder of T matters, so this table has one entry per remainder, 0 to L - 1, holding the cheapest other
 * pieces for that remainder. It is built with Dijkstra's shortest-path search: each remainder is a node, and adding a
 * piece p (other than the largest) moves from remainder r to (r + p) mod L at a cost of L - p. Ties in cost go to the
 * smaller total, so that more small values can use the table. Building it takes about L &times; n steps for n pieces;
 * e.g. TJS: L = 50,000 units (the 500 somoni note), 16 pieces, a few milliseconds.
 * <p>
 * Example (TJS, in dirams): the entry for remainder 40 is 20 + 20, so 40 is 20 + 20, and 50,040 is a 500 somoni note
 * + 20 + 20.
 */
final class RemainderTable {
    /**
     * Marks the start of every path: remainder 0, made of no pieces.
     */
    private static final int NO_PIECE = -1;

    /**
     * The pieces of the set.
     */
    private final PieceUnits units;
    /**
     * For each remainder, the total of its cheapest other pieces.
     */
    private final long[] totals;
    /**
     * For each remainder, the number of the last piece on its cheapest path; the path continues at the remainder
     * before that piece was added. {@link #NO_PIECE} for remainder 0.
     */
    private final int[] lastPieces;

    /**
     * Private constructor; see {@link #build(PieceUnits)}.
     */
    private RemainderTable(final PieceUnits units, final long[] totals, final int[] lastPieces) {
        this.units = units;
        this.totals = totals;
        this.lastPieces = lastPieces;
    }

    /**
     * Builds the table.
     *
     * @param units The pieces of a non-canonical set; the largest must be small enough for an {@code int} sized table
     * (checked by {@link TableFewest#create(PieceUnits)}).
     *
     * @return The table.
     */
    static RemainderTable build(final PieceUnits units) {
        /* L of the class comment: the largest piece's value in units, and so the number of remainders */
        final int largest = (int) units.largestValue();
        final long[] totals = new long[largest];
        final int[] lastPieces = new int[largest];
        final long[] costs = new long[largest];
        final boolean[] finished = new boolean[largest];
        Arrays.fill(costs, Long.MAX_VALUE);
        costs[0] = 0;
        totals[0] = 0;
        lastPieces[0] = NO_PIECE;

        final PriorityQueue<QueueEntry> queue = new PriorityQueue<>();
        queue.add(new QueueEntry(0, 0, 0));
        while (! queue.isEmpty()) {
            final QueueEntry entry = queue.poll();
            final int remainder = entry.remainder();
            if (finished[remainder]) {
                continue;
            }
            finished[remainder] = true;

            for (int pieceIndex = 1; pieceIndex < units.count(); pieceIndex++) {
                final long pieceValue = units.value(pieceIndex);
                final int nextRemainder = (int) ((remainder + pieceValue) % largest);
                final long nextCost = costs[remainder] + (largest - pieceValue);
                final long nextTotal = totals[remainder] + pieceValue;
                final boolean cheaper = nextCost < costs[nextRemainder];
                final boolean sameCostSmallerTotal = nextCost == costs[nextRemainder]
                        && nextTotal < totals[nextRemainder];
                if (! finished[nextRemainder] && (cheaper || sameCostSmallerTotal)) {
                    costs[nextRemainder] = nextCost;
                    totals[nextRemainder] = nextTotal;
                    lastPieces[nextRemainder] = pieceIndex;
                    queue.add(new QueueEntry(nextCost, nextTotal, nextRemainder));
                }
            }
        }
        return new RemainderTable(units, totals, lastPieces);
    }

    /**
     * The total of the cheapest other pieces for a remainder.
     *
     * @param remainder The remainder, 0 to L - 1.
     *
     * @return The total, in units; e.g. TJS, remainder 40: 40 (20 + 20).
     */
    long total(final int remainder) {
        return this.totals[remainder];
    }

    /**
     * Adds the cheapest other pieces for a remainder, by walking its path back to remainder 0.
     *
     * @param remainder The remainder, 0 to L - 1.
     * @param changeMultiSet The multiset to add the pieces to; e.g. TJS, remainder 40: two 20 diram coins.
     */
    void addPieces(final int remainder, final SortedMultiSet<PhysicalCurrency> changeMultiSet) {
        int currentRemainder = remainder;
        while (this.lastPieces[currentRemainder] != NO_PIECE) {
            final int pieceIndex = this.lastPieces[currentRemainder];
            changeMultiSet.add(this.units.piece(pieceIndex));
            final long previousRemainder = currentRemainder - this.units.value(pieceIndex);
            currentRemainder = (int) Math.floorMod(previousRemainder, this.units.largestValue());
        }
    }

    /**
     * The values below which some values cannot use this table: a value V can only use its remainder's entry when that
     * entry's total is no more than V. That fails only when the cheapest pieces for a remainder add up to more than L.
     * E.g. for the made-up set {4, 3, 1} (not a real currency), the cheapest pieces for remainder 2 are 3 + 3 (total
     * 6), which can make 6, 10, 14, ..., but not 2. {@link SmallValueTable} covers the values below this limit.
     *
     * @return The limit, in units; 0 when every value can use this table, as for TJS.
     */
    long smallValueLimit() {
        long limit = 0;
        for (int remainder = 0; remainder < this.totals.length; remainder++) {
            if (this.totals[remainder] > remainder) {
                limit = Math.max(limit, this.totals[remainder]);
            }
        }
        return limit;
    }

    /**
     * An entry in the Dijkstra search queue, ordered by cost, then by total.
     *
     * @param cost The sum of (L - piece) over the pieces so far.
     * @param total The total of the pieces so far.
     * @param remainder The remainder reached.
     */
    private record QueueEntry(long cost, long total, int remainder) implements Comparable<QueueEntry> {
        /**
         * Orders entries by cost, the lowest first, then by total, so the queue hands out the cheapest way to reach a
         * remainder first; e.g. an entry of cost 3 comes before one of cost 5, whatever their totals.
         *
         * @param other The entry to compare with.
         *
         * @return Negative when this entry comes first, zero when both cost and total are equal, positive otherwise.
         */
        @Override
        public int compareTo(final QueueEntry other) {
            final int byCost = Long.compare(this.cost, other.cost);
            return byCost != 0
                    ? byCost
                    : Long.compare(this.total, other.total);
        }
    }
}
