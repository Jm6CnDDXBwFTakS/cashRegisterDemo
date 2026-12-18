package com.example.cashregister.core.money;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_NICKEL_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests {@code CurrencyValue.greaterThanOrEqualTo}, for another {@link CurrencyValue} and for a
 * {@link PhysicalCurrency}.
 */
@SpringBootTest(classes = TestConfig.class)
public class CurrencyValueGreaterThanOrEqualToTests {
    /**
     * A nickel is at least a penny, a penny is at least a penny (equal counts), and a penny is not at least a nickel.
     */
    @Test
    public void greaterThanOrEqualTo_currencyValue_test() {
        boolean shouldBeTrue1 = USD_NICKEL_VALUE.greaterThanOrEqualTo(USD_PENNY_VALUE);
        boolean shouldBeTrue2 = USD_PENNY_VALUE.greaterThanOrEqualTo(USD_PENNY_VALUE);
        boolean shouldBeFalse1 = USD_PENNY_VALUE.greaterThanOrEqualTo(USD_NICKEL_VALUE);

        MatcherAssert.assertThat(shouldBeTrue1, equalTo(true));
        MatcherAssert.assertThat(shouldBeTrue2, equalTo(true));
        MatcherAssert.assertThat(shouldBeFalse1, equalTo(false));
    }

    /**
     * A null {@link CurrencyValue} on the right fails with
     * {@link CurrencyValue.CompareToNullRightValueException}.
     */
    @Test
    public void greaterThanOrEqualTo_currencyValue_CompareToNullRightValueException_test() {
        assertThrows(CurrencyValue.CompareToNullRightValueException.class, () -> {
            USD_NICKEL_VALUE.greaterThanOrEqualTo((CurrencyValue) null);
        });
    }

    /**
     * A null {@link PhysicalCurrency} on the right fails with
     * {@link CurrencyValue.GreaterThanOrEqualToPhysicalCurrencyNullRightException}.
     */
    @Test
    public void greaterThanOrEqualTo_currencyValue_GreaterThanOrEqualToPhysicalCurrencyNullRightException_test() {
        assertThrows(CurrencyValue.GreaterThanOrEqualToPhysicalCurrencyNullRightException.class, () -> {
            USD_NICKEL_VALUE.greaterThanOrEqualTo((PhysicalCurrency) null);
        });
    }
}
