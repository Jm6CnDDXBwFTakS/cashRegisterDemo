package com.example.cashregister.core.physical;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.hamcrest.core.IsEqual.equalTo;

/**
 * Tests {@link PearsonCanonicalCheck} against brute force.
 */
public class PearsonCanonicalCheckTests {
    /**
     * Agrees with brute force on random sets: greedy is compared with the true fewest for every value up to the two
     * largest pieces added together, which is enough (Kozen and Zaks: if greedy ever fails, it first fails below that).
     */
    @Test
    public void isCanonical_matchesBruteForce_test() {
        final Random random = new Random(FewestPiecesForTests.RANDOM_SEED);
        for (int trial = 0; trial < 2_000; trial++) {
            final long[] values = FewestPiecesForTests.randomValues(random);
            final boolean expected = isCanonicalByBruteForce(values);
            final boolean actual = PearsonCanonicalCheck.isCanonical(values);
            final String reason = Arrays.toString(values);
            MatcherAssert.assertThat(reason, actual, equalTo(expected));
        }
    }

    /**
     * USD's values are canonical; the made-up set {4, 3, 1} is not (6 is 3 + 3, not 4 + 1 + 1).
     */
    @Test
    public void isCanonical_examples_test() {
        final long[] usd = { 10000, 5000, 2000, 1000, 500, 100, 25, 10, 5, 1 };
        MatcherAssert.assertThat(PearsonCanonicalCheck.isCanonical(usd), equalTo(true));

        final long[] fourThreeOne = { 4, 3, 1 };
        MatcherAssert.assertThat(PearsonCanonicalCheck.isCanonical(fourThreeOne), equalTo(false));
    }

    /**
     * Brute force canonical check; see {@link #isCanonical_matchesBruteForce_test()}.
     */
    private static boolean isCanonicalByBruteForce(final long[] values) {
        final int limit = (int) (values[0] + values[1]);
        final int[] fewestCounts = FewestPiecesForTests.fewestCountsByBruteForce(values, limit);
        for (int value = 1; value <= limit; value++) {
            long rest = value;
            int greedyCount = 0;
            for (final long pieceValue : values) {
                greedyCount += (int) (rest / pieceValue);
                rest = rest % pieceValue;
            }
            if (greedyCount != fewestCounts[value]) {
                return false;
            }
        }
        return true;
    }
}
