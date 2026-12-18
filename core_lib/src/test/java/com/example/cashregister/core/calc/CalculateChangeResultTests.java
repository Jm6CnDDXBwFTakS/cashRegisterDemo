package com.example.cashregister.core.calc;

import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import com.example.cashregister.core.physical.FewestPiecesForTests;
import org.apache.commons.collections4.SortedMultiSet;
import org.apache.commons.collections4.multiset.TreeMultiSet;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.SortedSet;

import static org.hamcrest.core.Is.is;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Tests of {@link CalculateChangeResult#successful}, which copies the change it is given.
 */
public class CalculateChangeResultTests {
    /**
     * A billion pennies, one multiset entry, are copied at once: copied piece by piece, this would take many seconds.
     * <p>
     * The time limit, 10 seconds, is far more than the fast way needs, so a slow or busy machine, or the JVM warming
     * up, does not fail the test, while the slow way would still take far longer.
     * <p>
     * The input args are {@code null}: the copy does not use them.
     */
    @Test
    public void successful_multiSetCopiedByEntry_test() {
        final SortedSet<PhysicalCurrency> set = FewestPiecesForTests.usdSet(1);
        final PhysicalCurrency penny = set.first();
        final SortedMultiSet<PhysicalCurrency> change = new TreeMultiSet<>();
        change.add(penny, 1_000_000_000);
        final CurrencyValue changeValue = FewestPiecesForTests.usd(1_000_000_000L);

        final CalculateChangeResult result = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            return CalculateChangeResult.successful(null, changeValue, ChangeCalculatorMost.NAME, change);
        });
        MatcherAssert.assertThat(result.getOutputChangeMultiSet().getCount(penny), is(1_000_000_000));
    }

    /**
     * A collection which is not a multiset, e.g. a list of pieces, is copied piece by piece, with the same counts.
     */
    @Test
    public void successful_listCopied_test() {
        final SortedSet<PhysicalCurrency> set = FewestPiecesForTests.usdSet(25, 1);
        final PhysicalCurrency quarter = set.first();
        final PhysicalCurrency penny = set.last();
        final List<PhysicalCurrency> change = List.of(quarter, penny, penny);
        final CurrencyValue changeValue = FewestPiecesForTests.usd(27L);

        final CalculateChangeResult result =
                CalculateChangeResult.successful(null, changeValue, ChangeCalculatorFewest.NAME, change);
        final SortedMultiSet<PhysicalCurrency> copy = result.getOutputChangeMultiSet();
        MatcherAssert.assertThat(copy.getCount(quarter), is(1));
        MatcherAssert.assertThat(copy.getCount(penny), is(2));
        MatcherAssert.assertThat(copy.size(), is(3));
    }
}
