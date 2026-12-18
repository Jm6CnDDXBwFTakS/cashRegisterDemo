package com.example.cashregister.core.money;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static com.example.cashregister.core.CurrencyConstantsForTests.EUR_CURRENCY;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_NICKEL_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link CurrencyValue#compareTo(CurrencyValue)}.
 */
@SpringBootTest(classes = TestConfig.class)
public class CurrencyValueCompareToTests {
    /**
     * Two pennies compare as 0, a nickel to a penny as 1, and a penny to a nickel as -1.
     */
    @Test
    public void compareTo_test() {
        final CurrencyValue penny1 = USD_PENNY_VALUE;
        final CurrencyValue penny2 = USD_PENNY_VALUE;
        final CurrencyValue nickel = USD_NICKEL_VALUE;

        final int shouldBeZero = penny1.compareTo(penny2);
        final int shouldBeOne = nickel.compareTo(penny1);
        final int shouldBeNegativeOne = penny1.compareTo(nickel);

        MatcherAssert.assertThat(shouldBeZero, equalTo(0));
        MatcherAssert.assertThat(shouldBeOne, equalTo(1));
        MatcherAssert.assertThat(shouldBeNegativeOne, equalTo(- 1));
    }

    /**
     * Comparing to null is rejected with a {@link CurrencyValue.CompareToNullRightValueException}.
     */
    @Test
    public void compareTo_CompareToNullRightValueException_test() {
        assertThrows(CurrencyValue.CompareToNullRightValueException.class, () -> {
            final CurrencyValue penny = USD_PENNY_VALUE;
            penny.compareTo(null);
        });
    }

    /**
     * Comparing a US penny to a euro cent is rejected with a {@link
     * CurrencyValue.CompareToDifferentCurrencyException}.
     */
    @Test
    public void compareTo_CompareToDifferentCurrencyException_test() {
        assertThrows(CurrencyValue.CompareToDifferentCurrencyException.class, () -> {
            final CurrencyValue usdPenny = USD_PENNY_VALUE;
            final CurrencyValue eurPenny = CurrencyValue.builder()
                    .currency(EUR_CURRENCY)
                    .unitValueAsLong(1)
                    .build()
                    ;
            usdPenny.compareTo(eurPenny);
        });
    }
}
