package com.example.cashregister.core.physical;

import com.example.cashregister.core.CurrencyConstantsForTests;
import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.money.CurrencySumUtils;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import com.example.cashregister.core.money.UnitValue;
import org.apache.commons.collections4.SortedMultiSet;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Currency;
import java.util.SortedSet;

import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.hamcrest.collection.IsEmptyCollection.empty;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests {@link PhysicalConverterFewest}, which converts a value to the fewest physical pieces.
 */
@SpringBootTest(classes = TestConfig.class)
public class PhysicalConverterFewestTests {
    @Autowired
    private PhysicalConverterFewest physicalConverter;

    @Autowired
    private PhysicalSetMap physicalSetMap;

    /**
     * 18641 cents of USD converts to 10 pieces that add up to 18641, in every one of 1000 repeated conversions.
     */
    @Test
    public void convertToPhysicalCurrency_test() {
        final CurrencyValue currencyValue = CurrencyValue.builder()
                .unitValueAsLong(18641)
                .currencyCode("USD")
                .build()
                ;

        for (int i = 0; i < 1_000; i++) {
            final SortedMultiSet<PhysicalCurrency> physicalCurrencyMultiSet = this.physicalConverter
                    .convertToPhysicalCurrency(currencyValue);
            final CurrencyValue sum = CurrencySumUtils.sumPhysicalCurrency(physicalCurrencyMultiSet);

            MatcherAssert.assertThat(physicalCurrencyMultiSet, hasSize(10));
            MatcherAssert.assertThat(sum.getUnitValue(), equalTo(UnitValue.valueOf(18641)));
        }
    }

    /**
     * A zero value converts to no physical currency (exact change).
     */
    @Test
    public void convertToPhysicalCurrency_zero_test() {
        final CurrencyValue zero = CurrencyValue.getZero(CurrencyConstantsForTests.USD_CURRENCY);
        MatcherAssert.assertThat(this.physicalConverter.convertToPhysicalCurrency(zero), empty());
    }

    /**
     * A null value is still rejected by
     * {@link PhysicalSetMap#checkRepresentation(CurrencyValue, java.util.function.Supplier)}.
     */
    @Test
    public void convertToPhysicalCurrency_null_test() {
        assertThrows(PhysicalSetMap.CheckRepresentationNullCurrencyValueException.class, () -> {
            this.physicalConverter.convertToPhysicalCurrency(null);
        });
    }

    /**
     * TJS is non-canonical: 40 dirams is two 20 diram coins, not 25 + 10 + 5.
     */
    @Test
    public void convertToPhysicalCurrency_tjsFortyDirams_test() {
        final CurrencyValue fortyDirams = tjs(40);
        final SortedMultiSet<PhysicalCurrency> changeMultiSet = this.physicalConverter.convertToPhysicalCurrency(fortyDirams);

        MatcherAssert.assertThat(changeMultiSet, hasSize(2));
        MatcherAssert.assertThat(changeMultiSet.uniqueSet(), hasSize(1));
        final PhysicalCurrency piece = changeMultiSet.iterator().next();
        MatcherAssert.assertThat(piece.getCurrencyValue(), equalTo(tjs(20)));
    }

    /**
     * Every TJS value up to 300 somoni (30,000 dirams) uses the true fewest pieces, checked against plain dynamic
     * programming. The base class also checks that every result adds up.
     */
    @Test
    public void convertToPhysicalCurrency_tjsMatchesBruteForce_test() {
        final int max = 30_000;
        final SortedSet<PhysicalCurrency> physicalSet = this.physicalSetMap.get(Currency.getInstance("TJS"));
        final int[] fewestCounts = new int[max + 1];
        for (int value = 1; value <= max; value++) {
            fewestCounts[value] = Integer.MAX_VALUE;
            for (final PhysicalCurrency piece : physicalSet) {
                final int pieceValue = piece.getCurrencyValue()
                        .getUnitValue()
                        .toBigInteger()
                        .intValueExact();
                if (pieceValue <= value) {
                    final int count = fewestCounts[value - pieceValue] + 1;
                    fewestCounts[value] = Math.min(fewestCounts[value], count);
                }
            }
        }

        for (int value = 1; value <= max; value++) {
            final SortedMultiSet<PhysicalCurrency> changeMultiSet = this.physicalConverter.convertToPhysicalCurrency(tjs(value));
            MatcherAssert.assertThat("value " + value, changeMultiSet, hasSize(fewestCounts[value]));
        }
    }

    /**
     * TJS is the non-canonical fixture for the TJS tests above, so they exercise the {@link TableFewest} path of
     * {@link PhysicalConverterFewest}; if TJS were ever canonical, they would only test the {@link GreedyFewest} path.
     */
    @Test
    public void getFewestPieces_tjsUsesTables_test() {
        final FewestPieces tjsFewestPieces = this.physicalSetMap.getFewestPieces(Currency.getInstance("TJS"));
        MatcherAssert.assertThat(tjsFewestPieces, instanceOf(TableFewest.class));
    }

    /**
     * A TJS value in dirams.
     */
    private static CurrencyValue tjs(final long dirams) {
        return CurrencyValue.builder()
                .unitValueAsLong(dirams)
                .currencyCode("TJS")
                .build()
                ;
    }
}
