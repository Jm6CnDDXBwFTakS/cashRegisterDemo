package com.example.cashregister.core.physical;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Arrays;

/**
 * Tests whether a physical currency set is <i>canonical</i>: whether always taking the largest piece that fits (the
 * "greedy" method) gives the fewest pieces for every value.
 * <p>
 * Most real currencies are canonical, e.g. USD and EUR; TJS is not. See
 * {@linkplain com.example.cashregister.core.physical the package description} for the TJS example and for what is
 * done with the answer.
 * <p>
 * This is Pearson's test (D. Pearson, "A polynomial-time algorithm for the change-making problem", Operations Research
 * Letters 33, 2005). If greedy fails for some value, the smallest such value is one of O(n<sup>2</sup>) candidates for
 * n pieces, so the test does not depend on how large the pieces are. For each pair of pieces i &lt;= j (largest first,
 * numbered from 0, i &gt;= 1), the candidate is: the greedy pieces for (piece i-1) - 1, without any piece smaller than
 * piece j, plus one more piece j. The set is non-canonical exactly when greedy needs more pieces than the candidate for
 * the candidate's total.
 * <p>
 * Example: for the made-up set {4, 3, 1} (not a real currency) and i = j = 1 (piece 3): greedy for 4 - 1 = 3 is
 * one 3; one more 3 makes 3 + 3, total 6. Greedy for 6 is 4 + 1 + 1 (3 pieces), more than 3 + 3 (2 pieces), so
 * {4, 3, 1} is non-canonical.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class PearsonCanonicalCheck {
    /**
     * Tests whether a set is canonical.
     *
     * @param values The piece values, largest first, the last being 1 (see {@link PieceUnits}).
     *
     * @return {@code true}, if the set is canonical; otherwise, {@code false}.
     */
    static boolean isCanonical(final long[] values) {
        for (int i = 1; i < values.length; i++) {
            final long[] greedyBelowLarger = greedyCounts(values, values[i - 1] - 1);
            for (int j = i; j < values.length; j++) {
                final long[] candidate = Arrays.copyOf(greedyBelowLarger, values.length);
                Arrays.fill(candidate, j + 1, values.length, 0);
                candidate[j]++;

                final long candidateTotal = total(values, candidate);
                final long[] greedyForCandidate = greedyCounts(values, candidateTotal);
                if (countPieces(greedyForCandidate) > countPieces(candidate)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * The greedy (largest piece first) counts for a value.
     *
     * @param values The piece values, largest first.
     * @param value The value.
     *
     * @return The count of each piece, in the same order as values; e.g. for {4, 3, 1} and 6, {1, 0, 2}.
     */
    private static long[] greedyCounts(final long[] values, final long value) {
        final long[] counts = new long[values.length];
        long rest = value;
        for (int index = 0; index < values.length; index++) {
            counts[index] = rest / values[index];
            rest = rest % values[index];
        }
        return counts;
    }

    /**
     * The total value of some pieces.
     *
     * @param values The piece values.
     * @param counts The count of each piece.
     *
     * @return The total; e.g. for {4, 3, 1} and {0, 2, 0}, 6.
     */
    private static long total(final long[] values, final long[] counts) {
        long total = 0;
        for (int index = 0; index < values.length; index++) {
            final long piecesTotal = Math.multiplyExact(counts[index], values[index]);
            total = Math.addExact(total, piecesTotal);
        }
        return total;
    }

    /**
     * The number of pieces.
     *
     * @param counts The count of each piece.
     *
     * @return The number of pieces; e.g. for {1, 0, 2}, 3.
     */
    private static long countPieces(final long[] counts) {
        long total = 0;
        for (final long count : counts) {
            total += count;
        }
        return total;
    }
}
