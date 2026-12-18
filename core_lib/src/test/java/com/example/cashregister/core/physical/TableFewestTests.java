package com.example.cashregister.core.physical;

import com.example.cashregister.core.money.CurrencySumUtils;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import org.apache.commons.collections4.SortedMultiSet;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests {@link TableFewest} (and so {@link RemainderTable} and {@link SmallValueTable}) on made-up non-canonical sets
 * and the UK pre-decimal coin values, all modelled as USD pieces, against brute force.
 * <p>
 * The current real non-canonical set, TJS, is tested through {@link PhysicalConverterFewest} in
 * {@code PhysicalConverterFewestTests}.
 */
public class TableFewestTests {
    /**
     * For 50 random non-canonical sets, every value up to 300 gets exactly the right total, in the true fewest pieces.
     * <p>
     * At most 10,000 random sets are drawn, so a canonical check that wrongly called every set canonical fails the
     * test instead of looping forever; with the fixed seed, 50 non-canonical sets come long before that.
     */
    @Test
    public void fewest_matchesBruteForce_test() {
        final Random random = new Random(FewestPiecesForTests.RANDOM_SEED);
        int nonCanonicalSetsChecked = 0;
        for (int drawn = 0; drawn < 10_000 && nonCanonicalSetsChecked < 50; drawn++) {
            final long[] values = FewestPiecesForTests.randomValues(random);
            if (PearsonCanonicalCheck.isCanonical(values)) {
                continue;
            }
            assertFewestForEveryValue(values, 300);
            nonCanonicalSetsChecked++;
        }
        MatcherAssert.assertThat(nonCanonicalSetsChecked, equalTo(50));
    }

    /**
     * The made-up set {4, 3, 1}: the cheapest pieces for remainder 2 (modulo 4) are 3 + 3, which total 6, so 2 itself
     * is answered by the small value table (1 + 1), while 6 is 3 + 3 (greedy would give 4 + 1 + 1).
     */
    @Test
    public void fewest_smallValue_test() {
        final long[] values = { 4, 3, 1 };
        final TableFewest tableFewest = createTableFewest(values);

        final CurrencyValue twoCents = FewestPiecesForTests.usd(2);
        final SortedMultiSet<PhysicalCurrency> two = tableFewest.fewest(twoCents);
        final CurrencyValue twoTotal = CurrencySumUtils.sumPhysicalCurrency(two);
        MatcherAssert.assertThat(two.size(), equalTo(2));
        MatcherAssert.assertThat(twoTotal, equalTo(twoCents));

        final CurrencyValue sixCents = FewestPiecesForTests.usd(6);
        final SortedMultiSet<PhysicalCurrency> six = tableFewest.fewest(sixCents);
        final CurrencyValue sixTotal = CurrencySumUtils.sumPhysicalCurrency(six);
        MatcherAssert.assertThat(six.size(), equalTo(2));
        MatcherAssert.assertThat(sixTotal, equalTo(sixCents));

        assertFewestForEveryValue(values, 200);
    }

    /**
     * The UK coins before decimalisation (in pence) are the textbook non-canonical set: 48d is 24 + 24, not
     * 30 + 12 + 6.
     */
    @Test
    public void fewest_ukPreDecimal_test() {
        final long[] values = { 30, 24, 12, 6, 3, 1 };
        final TableFewest tableFewest = createTableFewest(values);

        final SortedMultiSet<PhysicalCurrency> fortyEight = tableFewest.fewest(FewestPiecesForTests.usd(48));
        MatcherAssert.assertThat(fortyEight.size(), equalTo(2));
        assertFewestForEveryValue(values, 2_000);
    }

    /**
     * A made-up non-canonical set whose largest piece is 2,000,000 units would need a 2,000,000 entry remainder table.
     */
    @Test
    public void create_CheckTableSizeTooLargeException_test() {
        final PieceUnits units = PieceUnits.create(FewestPiecesForTests.usdSet(2_000_000, 4, 3, 1));
        assertThrows(TableFewest.CheckTableSizeTooLargeException.class, () -> {
            TableFewest.create(units);
        });
    }

    /**
     * Creates the tables for a set of USD pieces.
     */
    private static TableFewest createTableFewest(final long[] values) {
        final PieceUnits units = PieceUnits.create(FewestPiecesForTests.usdSet(values));
        return TableFewest.create(units);
    }

    /**
     * Checks every value from 1 to max against brute force.
     */
    private static void assertFewestForEveryValue(final long[] values, final int max) {
        final TableFewest tableFewest = createTableFewest(values);
        final int[] expectedCounts = FewestPiecesForTests.fewestCountsByBruteForce(values, max);
        for (int value = 1; value <= max; value++) {
            final CurrencyValue currencyValue = FewestPiecesForTests.usd(value);
            final SortedMultiSet<PhysicalCurrency> changeMultiSet = tableFewest.fewest(currencyValue);
            final CurrencyValue changeTotal = CurrencySumUtils.sumPhysicalCurrency(changeMultiSet);

            final String reason = Arrays.toString(values) + " value " + value;
            MatcherAssert.assertThat(reason, changeTotal, equalTo(currencyValue));
            MatcherAssert.assertThat(reason, changeMultiSet.size(), equalTo(expectedCounts[value]));
        }
    }
}
