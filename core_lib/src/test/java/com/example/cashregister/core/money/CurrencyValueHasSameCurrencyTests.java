package com.example.cashregister.core.money;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static com.example.cashregister.core.CurrencyValueConstantsForTests.EUR_ONE_CENT_COIN_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_NICKEL_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static com.example.cashregister.core.PhysicalConstantsForTests.EUR_ONE_CENT_COIN_PHYSICAL;
import static com.example.cashregister.core.PhysicalConstantsForTests.USD_PENNY_PHYSICAL;
import static org.hamcrest.core.IsEqual.equalTo;

/**
 * Tests of {@code CurrencyValue#hasSameCurrency}, for both {@link CurrencyValue} and {@link PhysicalCurrency}
 * arguments.
 */
@SpringBootTest(classes = TestConfig.class)
public class CurrencyValueHasSameCurrencyTests {
    /**
     * A US penny has the same currency as a US nickel, but not as null or as a euro cent.
     */
    @Test
    public void hasSameCurrency_currencyValue_test() {
        boolean shouldBeTrue1 = USD_PENNY_VALUE.hasSameCurrency(USD_NICKEL_VALUE);
        boolean shouldBeFalse1 = USD_PENNY_VALUE.hasSameCurrency((CurrencyValue) null);
        boolean shouldBeFalse2 = USD_PENNY_VALUE.hasSameCurrency(EUR_ONE_CENT_COIN_VALUE);

        MatcherAssert.assertThat(shouldBeTrue1, equalTo(true));
        MatcherAssert.assertThat(shouldBeFalse1, equalTo(false));
        MatcherAssert.assertThat(shouldBeFalse2, equalTo(false));
    }

    /**
     * A US penny value has the same currency as a physical US penny, but not as null or as a physical euro cent.
     */
    @Test
    public void hasSameCurrency_physicalCurrency_test() {
        boolean shouldBeTrue1 = USD_PENNY_VALUE.hasSameCurrency(USD_PENNY_PHYSICAL);
        boolean shouldBeFalse1 = USD_PENNY_VALUE.hasSameCurrency((PhysicalCurrency) null);
        boolean shouldBeFalse2 = USD_PENNY_VALUE.hasSameCurrency(EUR_ONE_CENT_COIN_PHYSICAL);

        MatcherAssert.assertThat(shouldBeTrue1, equalTo(true));
        MatcherAssert.assertThat(shouldBeFalse1, equalTo(false));
        MatcherAssert.assertThat(shouldBeFalse2, equalTo(false));
    }
}
