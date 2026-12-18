package com.example.cashregister.core.money;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static com.example.cashregister.core.CurrencyValueConstantsForTests.EUR_ONE_CENT_COIN_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_NICKEL_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static com.example.cashregister.core.PhysicalConstantsForTests.EUR_ONE_CENT_COIN_PHYSICAL;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests {@code CurrencyValue.subtract}, for another {@link CurrencyValue} and for a {@link PhysicalCurrency}.
 */
@SpringBootTest(classes = TestConfig.class)
public class CurrencyValueSubtractTests {
    /**
     * Subtracting a penny from a nickel leaves 4 cents of the same currency.
     */
    @Test
    public void subtractCurrencyValue_test() {
        final CurrencyValue difference = USD_NICKEL_VALUE.subtract(USD_PENNY_VALUE);
        final CurrencyValue expected = CurrencyValue.builder()
                .currency(USD_NICKEL_VALUE.getCurrency())
                .unitValueAsLong(4)
                .build()
                ;

        MatcherAssert.assertThat(difference, equalTo(expected));
    }

    /**
     * Subtracting a null {@link CurrencyValue} fails with
     * {@link CurrencyValue.SubtractCurrencyValueNullSubtrahendException}.
     */
    @Test
    public void subtract_currencyValue_SubtractCurrencyValueNullSubtrahendException_test() {
        assertThrows(CurrencyValue.SubtractCurrencyValueNullSubtrahendException.class, () -> {
            USD_NICKEL_VALUE.subtract((CurrencyValue) null);
        });
    }

    /**
     * Subtracting a {@link CurrencyValue} of another currency (euro cents from US dollars) fails with
     * {@link CurrencyValue.SubtractCurrencyValueDifferentCurrencyException}.
     */
    @Test
    public void subtract_currencyValue_SubtractCurrencyValueDifferentCurrencyException_test() {
        assertThrows(CurrencyValue.SubtractCurrencyValueDifferentCurrencyException.class, () -> {
            USD_NICKEL_VALUE.subtract(EUR_ONE_CENT_COIN_VALUE);
        });
    }

    /**
     * Subtracting a null {@link PhysicalCurrency} fails with
     * {@link CurrencyValue.SubtractPhysicalCurrencyNullSubtrahendException}.
     */
    @Test
    public void subtract_physicalCurrency_SubtractPhysicalCurrencyNullSubtrahendException_test() {
        assertThrows(CurrencyValue.SubtractPhysicalCurrencyNullSubtrahendException.class, () -> {
            USD_NICKEL_VALUE.subtract((PhysicalCurrency) null);
        });
    }

    /**
     * Subtracting a {@link PhysicalCurrency} of another currency (a euro cent coin from US dollars) fails with
     * {@link CurrencyValue.SubtractCurrencyValueDifferentCurrencyException}, as for a currency value.
     */
    @Test
    public void subtract_physicalCurrency_SubtractCurrencyValueDifferentCurrencyException_test() {
        assertThrows(CurrencyValue.SubtractCurrencyValueDifferentCurrencyException.class, () -> {
            USD_NICKEL_VALUE.subtract(EUR_ONE_CENT_COIN_PHYSICAL);
        });
    }
}
