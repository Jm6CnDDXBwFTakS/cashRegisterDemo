package com.example.cashregister.core.physical;

import com.example.cashregister.core.money.CurrencySumUtils;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import org.apache.commons.collections4.SortedMultiSet;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.SortedSet;

import static org.hamcrest.core.Is.is;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Tests of {@link GreedyFewest} with large values, which it converts with one division per kind of piece.
 */
public class GreedyFewestTests {
    /**
     * The made-up, USD-like set {10000, 25, 1}: 2 * 10^13 units is 2 * 10^9 of the largest piece, near the most a
     * multiset can count, found with one division per kind of piece; adding one piece at a time would take
     * 2 * 10^9 steps.
     * <p>
     * The time limit, 10 seconds, is far more than the division needs, so a slow or busy machine, or the JVM warming
     * up, does not fail the test; the value is large enough that one piece at a time would still take far longer.
     */
    @Test
    public void fewest_largeValue_test() {
        final SortedSet<PhysicalCurrency> set = FewestPiecesForTests.usdSet(10_000, 25, 1);
        final GreedyFewest greedyFewest = new GreedyFewest(set);
        final CurrencyValue value = FewestPiecesForTests.usd(20_000_000_000_026L);

        final SortedMultiSet<PhysicalCurrency> pieces = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            return greedyFewest.fewest(value);
        });
        MatcherAssert.assertThat(pieces.getCount(set.first()), is(2_000_000_000));
        MatcherAssert.assertThat(pieces.size(), is(2_000_000_002));
        final CurrencyValue sum = CurrencySumUtils.sumPhysicalCurrency(pieces);
        MatcherAssert.assertThat(sum.getUnitValue(), is(value.getUnitValue()));
    }

    /**
     * A count above {@link Integer#MAX_VALUE}, the most a multiset can count, throws instead of overflowing.
     */
    @Test
    public void fewest_countTooLarge_test() {
        final GreedyFewest greedyFewest = new GreedyFewest(FewestPiecesForTests.usdSet(1));
        final CurrencyValue value = FewestPiecesForTests.usd(Integer.MAX_VALUE + 1L);
        assertThrows(ArithmeticException.class, () -> {
            greedyFewest.fewest(value);
        });
    }
}
