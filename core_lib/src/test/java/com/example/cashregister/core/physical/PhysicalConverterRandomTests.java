package com.example.cashregister.core.physical;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.money.CurrencySumUtils;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import com.example.cashregister.core.money.UnitValue;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.SortedMultiSet;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.hamcrest.core.IsEqual.equalTo;

/**
 * Tests of {@link PhysicalConverterRandom}, which splits a value into a random choice of physical pieces.
 * <p>
 * Uses {@link com.example.cashregister.core.TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class PhysicalConverterRandomTests {
    @Autowired
    private PhysicalConverterRandom physicalConverter;

    /**
     * The conversion is random: repeating it for $19.97 soon gives a different set of pieces. Whichever pieces are
     * chosen, 100,000 conversions all add up to exactly 1997 units.
     * <p>
     * The search for a different set is bounded, so a converter that stopped being random fails the test instead of
     * looping forever; 1,000 tries is far more than a random converter needs, since $19.97 has many possible sets.
     */
    @Test
    public void convertToPhysicalCurrency_test() {
        final CurrencyValue currencyValue = CurrencyValue.builder()
                .unitValueAsLong(1997)
                .currencyCode("USD")
                .build()
                ;

        final SortedMultiSet<PhysicalCurrency> firstMultiSet =
                this.physicalConverter.convertToPhysicalCurrency(currencyValue);
        boolean foundDifferentMultiSet = false;
        for (int attempt = 0; attempt < 1_000 && ! foundDifferentMultiSet; attempt++) {
            final SortedMultiSet<PhysicalCurrency> anotherMultiSet = this.physicalConverter
                    .convertToPhysicalCurrency(currencyValue);
            foundDifferentMultiSet = ! CollectionUtils.isEqualCollection(anotherMultiSet, firstMultiSet);
        }
        MatcherAssert.assertThat("no different set of pieces in 1,000 tries", foundDifferentMultiSet, equalTo(true));

        for (int i = 0; i < 100_000; i++) {
            final SortedMultiSet<PhysicalCurrency> changeMultiSet =
                    this.physicalConverter.convertToPhysicalCurrency(currencyValue);
            final CurrencyValue sum = CurrencySumUtils.sumPhysicalCurrency(changeMultiSet);

            MatcherAssert.assertThat(sum.getUnitValue(), equalTo(UnitValue.valueOf(1997)));
        }
    }

    /**
     * FJD has no 1- or 2-cent coins, so its smallest piece is the 5-cent coin, and every other piece is a multiple of
     * it. Random picks must still always add up exactly; e.g. FJD 0.95 is never returned as less.
     */
    @Test
    public void convertToPhysicalCurrency_smallestPieceNotOne_test() {
        final CurrencyValue currencyValue = CurrencyValue.builder()
                .unitValueAsLong(95)
                .currencyCode("FJD")
                .build()
                ;

        for (int i = 0; i < 10_000; i++) {
            final SortedMultiSet<PhysicalCurrency> changeMultiSet =
                    this.physicalConverter.convertToPhysicalCurrency(currencyValue);
            final CurrencyValue sum = CurrencySumUtils.sumPhysicalCurrency(changeMultiSet);

            MatcherAssert.assertThat(sum, equalTo(currencyValue));
        }
    }
}
