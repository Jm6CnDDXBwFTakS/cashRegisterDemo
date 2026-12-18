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
 * Tests {@code CurrencyValue.lessThan}.
 */
@SpringBootTest(classes = TestConfig.class)
public class CurrencyValueLessThanTests {
    /**
     * A penny is less than a nickel, a nickel is not less than a penny, and a penny is not less than a penny.
     */
    @Test
    public void lessThanCurrencyValue_test() {
        boolean shouldBeTrue1 = USD_PENNY_VALUE.lessThan(USD_NICKEL_VALUE);
        boolean shouldBeFalse1 = USD_NICKEL_VALUE.lessThan(USD_PENNY_VALUE);
        boolean shouldBeFalse2 = USD_PENNY_VALUE.lessThan(USD_PENNY_VALUE);

        MatcherAssert.assertThat(shouldBeTrue1, equalTo(true));
        MatcherAssert.assertThat(shouldBeFalse1, equalTo(false));
        MatcherAssert.assertThat(shouldBeFalse2, equalTo(false));
    }

    /**
     * A null value on the right fails with {@link CurrencyValue.CompareToNullRightValueException}.
     */
    @Test
    public void lessThan_currencyValue_CompareToNullRightValueException_test() {
        assertThrows(CurrencyValue.CompareToNullRightValueException.class, () -> {
            USD_NICKEL_VALUE.lessThan(null);
        });
    }
}
