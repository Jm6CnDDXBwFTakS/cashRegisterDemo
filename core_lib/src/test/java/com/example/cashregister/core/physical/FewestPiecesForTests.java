package com.example.cashregister.core.physical;

import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import java.util.Random;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Helpers for the fewest pieces tests: made-up sets of USD pieces, random sets, and brute force, i.e. plain dynamic
 * programming over every value, which is slow but obviously correct.
 */
public final class FewestPiecesForTests {
    /**
     * Fixed, so that a failure can be reproduced.
     */
    static final long RANDOM_SEED = 42;

    private FewestPiecesForTests() {
    }

    /**
     * A set of USD pieces with the given unit values (cents), e.g. {@code usdSet(4, 3, 1)}.
     *
     * @param unitValues The unit values of the pieces, in cents.
     *
     * @return The set, sorted as {@link PhysicalCurrency} sorts.
     */
    public static SortedSet<PhysicalCurrency> usdSet(final long... unitValues) {
        final SortedSet<PhysicalCurrency> physicalSet = new TreeSet<>();
        for (final long unitValue : unitValues) {
            final PhysicalCurrency piece = PhysicalCurrency.builder()
                    .currencyValue(usd(unitValue))
                    .name("piece " + unitValue)
                    .build()
                    ;
            physicalSet.add(piece);
        }
        return physicalSet;
    }

    /**
     * A USD value in cents.
     *
     * @param unitValue The value, in cents.
     *
     * @return The value as a {@link CurrencyValue}.
     */
    public static CurrencyValue usd(final long unitValue) {
        return CurrencyValue.builder()
                .unitValueAsLong(unitValue)
                .currencyCode("USD")
                .build()
                ;
    }

    /**
     * A random set of 2 to 6 distinct values from 1 to 60, largest first, always including 1.
     *
     * @param random The source of randomness; seed it, e.g. with {@link #RANDOM_SEED}, to reproduce a failure.
     *
     * @return The unit values, largest first.
     */
    static long[] randomValues(final Random random) {
        final int size = 2 + random.nextInt(5);
        final SortedSet<Long> valueSet = new TreeSet<>();
        valueSet.add(1L);
        while (valueSet.size() < size) {
            valueSet.add(2L + random.nextInt(59));
        }
        return valueSet
                .reversed()
                .stream()
                .mapToLong((final Long value) -> {
                    return value;
                })
                .toArray()
                ;
    }

    /**
     * The true fewest pieces for every value from 0 to max, by dynamic programming.
     *
     * @param values The unit values of the pieces.
     * @param max The largest value to count for.
     *
     * @return The fewest piece count at each index from 0 to {@code max}; a value that no pieces can make holds
     *         {@link Integer#MAX_VALUE}.
     */
    static int[] fewestCountsByBruteForce(final long[] values, final int max) {
        final int[] fewestCounts = new int[max + 1];
        for (int value = 1; value <= max; value++) {
            fewestCounts[value] = Integer.MAX_VALUE;
            for (final long pieceValue : values) {
                if (pieceValue <= value) {
                    final int countOfRest = fewestCounts[value - (int) pieceValue];
                    /* a rest that no pieces can make cannot be made with this piece either; skipping it also keeps
                        MAX_VALUE + 1 from overflowing to MIN_VALUE, e.g. pieces {5, 2} at value 3, whose rest 1 has
                        MAX_VALUE */
                    if (countOfRest != Integer.MAX_VALUE) {
                        fewestCounts[value] = Math.min(fewestCounts[value], countOfRest + 1);
                    }
                }
            }
        }
        return fewestCounts;
    }
}
