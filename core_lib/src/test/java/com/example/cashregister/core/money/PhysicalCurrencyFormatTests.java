package com.example.cashregister.core.money;

import com.example.cashregister.core.physical.FewestPiecesForTests;
import org.apache.commons.collections4.SortedMultiSet;
import org.apache.commons.collections4.multiset.TreeMultiSet;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.SortedSet;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link PhysicalCurrencyFormat#format}.
 */
public class PhysicalCurrencyFormatTests {
    /**
     * Each piece is formatted in the given locale, largest first, with its count, as
     * {@link org.apache.commons.collections4.multiset.AbstractMultiSet#toString()} (the {@code MultiSet} the change is
     * held in) would give for that locale.
     */
    @Test
    public void format_test() {
        final SortedSet<PhysicalCurrency> set = FewestPiecesForTests.usdSet(25, 1);
        final PhysicalCurrency quarter = set.first();
        final PhysicalCurrency penny = set.last();
        final SortedMultiSet<PhysicalCurrency> change = new TreeMultiSet<>();
        change.add(penny, 2);
        change.add(quarter, 1);

        final String formatted = PhysicalCurrencyFormat.format(change, Locale.US);
        MatcherAssert.assertThat(formatted, equalTo("[piece 25 [$0.25 (USD)]:1, piece 1 [$0.01 (USD)]:2]"));
    }

    /**
     * The locale given is the one used, e.g. French: decimal comma, symbol after the number.
     */
    @Test
    public void format_otherLocale_test() {
        final SortedSet<PhysicalCurrency> set = FewestPiecesForTests.usdSet(25);
        final PhysicalCurrency quarter = set.first();
        final SortedMultiSet<PhysicalCurrency> change = new TreeMultiSet<>();
        change.add(quarter, 3);

        final String formatted = PhysicalCurrencyFormat.format(change, Locale.FRANCE);
        final String expected = "[" + quarter.toString(Locale.FRANCE) + ":3]";
        MatcherAssert.assertThat(formatted, equalTo(expected));
        MatcherAssert.assertThat(formatted.contains("0,25"), equalTo(true));
    }

    /**
     * No change is {@code []}.
     */
    @Test
    public void format_empty_test() {
        final String formatted = PhysicalCurrencyFormat.format(new TreeMultiSet<>(), Locale.US);
        MatcherAssert.assertThat(formatted, equalTo("[]"));
    }

    /**
     * A {@code null} change is rejected with a {@code FormatChangeNullException}.
     */
    @Test
    public void format_FormatChangeNullException_test() {
        assertThrows(PhysicalCurrencyFormat.FormatChangeNullException.class, () -> {
            PhysicalCurrencyFormat.format(null, Locale.US);
        });
    }

    /**
     * A {@code null} locale is rejected with a {@code FormatLocaleNullException}.
     */
    @Test
    public void format_FormatLocaleNullException_test() {
        assertThrows(PhysicalCurrencyFormat.FormatLocaleNullException.class, () -> {
            PhysicalCurrencyFormat.format(new TreeMultiSet<>(), null);
        });
    }
}
